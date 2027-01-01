package harvey.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import harvey.Chain;
import harvey.Database;
import harvey.Database.Activity;
import harvey.Honour;

/** The rules for users that honour each other. */
public class HonourService {

	public static final long DAY_MILLIS = 24 * 60 * 60_000L;
	/** The operator is warned if fewer tokens are left */
	private static final int LOW_STOCK = 20;

	private static final Logger log = LoggerFactory.getLogger(HonourService.class);

	public enum Status {
		DONE,
		/** this was the last confirmation */
		CONFIRMED,
		YOURSELF, BOT,
		/** we cannot count the messages there */
		BLIND,
		/** not enough days or messages in the community */
		NOT_YET, ACCOUNT_TOO_NEW,
		/** there is an open one for the same user */
		ALREADY_OPEN,
		/** the user was honoured not long ago */
		TOO_EARLY,
		/** the giver started too many */
		TOO_MANY, ALREADY_CONFIRMED,
		/** the giver and the receiver cannot confirm it */
		INVOLVED, OVER
	}

	/**
	 * @param honour null if there is none
	 * @param missingDays and missingMessages for NOT_YET
	 * @param possibleFrom time in milliseconds for TOO_EARLY
	 */
	public record Result(Status status, Honour honour, long missingDays, int missingMessages, long possibleFrom) {

		private static Result of(Status status, Honour honour) {
			return new Result(status, honour, 0, 0, 0);
		}
	}

	private final Database db;
	private final HonourRules rules;
	private final Chain token;
	private final String botId;
	private final Consumer<String> operator;
	private final Map<String, Members> members = new LinkedHashMap<>();

	/**
	 * @param token null if there is none
	 * @param botId pays the tokens
	 * @param operator is told if there are few or no tokens left
	 */
	public HonourService(Database db, HonourRules rules, Chain token, String botId, Consumer<String> operator) {
		this.db = db;
		this.rules = rules;
		this.token = token;
		this.botId = botId;
		this.operator = operator;
	}

	/** @param userPrefix for users whose ID starts with it, the longest one wins */
	public synchronized void addMembers(String userPrefix, Members platform) {
		members.put(userPrefix, platform);
	}

	private synchronized Members findMembers(String user) {
		String best = null;
		for (String prefix : members.keySet()) {
			if(user.startsWith(prefix) && (best == null || prefix.length() > best.length()))
				best = prefix;
		}
		return members.get(best);
	}

	/**
	 * Remembers that a user is active. Never throws, because this must not stop anything else.
	 *
	 * @param isMessage false for commands and clicks, which are not counted
	 */
	public void seen(String user, String community, boolean isMessage, long time) {
		try {
			db.addActivity(user, community, isMessage, time);
		}
		catch (Exception e) {
			log.error("could not count the activity of {}", user, e);
		}
	}

	/**
	 * @param operationId what the booking of the token is called
	 * @return DONE with the new honour, or why it is not possible
	 */
	public Result start(String id, String operationId, String community, String channel, String giver, String receiver,
			String reason, long now) throws Exception {
		if(giver.equals(receiver))
			return Result.of(Status.YOURSELF, null);
		Members platform = findMembers(giver);
		if(platform.isBot(community, receiver))
			return Result.of(Status.BOT, null);
		if(!platform.seesAllMessages(community))
			return Result.of(Status.BLIND, null);
		Result notYet = checkActivity(community, giver, null, now);
		return notYet != null ? notYet : startChecked(id, operationId, community, channel, giver, receiver, reason, now);
	}

	/** One after the other, so that two commands at once cannot get around the limits */
	private synchronized Result startChecked(String id, String operationId, String community, String channel, String giver,
			String receiver, String reason, long now) throws Exception {
		Honour open = db.findOpenHonour(community, receiver);
		// one that has expired is ended soon by endExpired, which also updates its message
		if(open != null && now < open.expires())
			return Result.of(Status.ALREADY_OPEN, open);
		long last = db.getLastHonoured(community, receiver);
		long possibleFrom = last + rules.pauseDays() * DAY_MILLIS;
		if(last > 0 && now < possibleFrom)
			return new Result(Status.TOO_EARLY, null, 0, 0, possibleFrom);
		if(db.countStartedHonours(giver, now - DAY_MILLIS + 1) >= HonourRules.MAX_STARTS)
			return Result.of(Status.TOO_MANY, null);
		db.startHonour(id, operationId, community, channel, giver, receiver, reason, now, now + rules.days() * DAY_MILLIS,
				rules.confirmations());
		return Result.of(Status.DONE, db.getHonour(id));
	}

	/** @return null if the user was active enough */
	private Result checkActivity(String community, String user, Honour honour, long now) throws Exception {
		Activity activity = db.getActivity(user, community);
		Long joined = findMembers(user).getJoined(community, user);
		long since = joined != null ? joined : activity != null ? activity.firstSeen() : now;
		long missingMillis = since + rules.minDays() * DAY_MILLIS - now;
		long missingDays = missingMillis <= 0 ? 0 : (missingMillis + DAY_MILLIS - 1) / DAY_MILLIS;
		int missingMessages = Math.max(0, rules.minMessages() - (activity == null ? 0 : activity.messages()));
		return missingDays == 0 && missingMessages == 0 ? null
				: new Result(Status.NOT_YET, honour, missingDays, missingMessages, 0);
	}

	public Result confirm(String id, String user, long now) throws Exception {
		Honour honour = db.getHonour(id);
		if(honour == null || !honour.isOpen() || now >= honour.expires())
			return Result.of(Status.OVER, honour);
		if(user.equals(honour.giver()) || user.equals(honour.receiver()))
			return Result.of(Status.INVOLVED, honour);
		if(honour.confirmations().contains(user))
			return Result.of(Status.ALREADY_CONFIRMED, honour);
		Result notYet = checkActivity(honour.community(), user, honour, now);
		if(notYet != null)
			return notYet;
		if(rules.minAccountDays() > 0 && !findMembers(user).isAccountCreatedBefore(user, now - rules.minAccountDays() * DAY_MILLIS))
			return Result.of(Status.ACCOUNT_TOO_NEW, honour);

		boolean isPaid = token != null && rules.tokenCommunities().contains(honour.community());
		boolean isCounted = isPaid ? confirmWithToken(id, user, now) : db.confirmHonour(id, user, now, botId, null, 0);
		honour = db.getHonour(id);
		if(!isCounted)
			// others were faster, or the same user clicked twice
			return Result.of(honour != null && honour.confirmations().contains(user) ? Status.ALREADY_CONFIRMED : Status.OVER, honour);
		if(honour.confirmations().indexOf(user) + 1 < honour.needed())
			return Result.of(Status.DONE, honour);
		if(isPaid && !honour.hasToken())
			operator.accept("There is no " + token.getTicker() + " left for users who are honoured, " + honour.receiver()
					+ " got none. " + howToFill());
		return Result.of(Status.CONFIRMED, honour);
	}

	/** One after the other, so that the warning about the stock is neither lost nor repeated */
	private synchronized boolean confirmWithToken(String id, String user, long now) throws Exception {
		long before = db.getBalance(botId, token.getTicker());
		boolean isCounted = db.confirmHonour(id, user, now, botId, token.getTicker(), token.parse("1"));
		long left = db.getBalance(botId, token.getTicker());
		long low = token.parse(String.valueOf(LOW_STOCK));
		if(before >= low && left < low)
			operator.accept("Only " + token.format(left) + " " + token.getTicker() + " left for users who are honoured. " + howToFill());
		return isCounted;
	}

	private String howToFill() {
		return "Mint more if the token belongs to the wallet of the bot, otherwise see !bot !deposit " + token.getTicker();
	}

	/** Adds tokens that the wallet of the bot has issued to the stock. Never throws, to be called regularly. */
	public void refill() {
		if(token == null)
			return;
		try {
			long added = db.bookIssued(botId, token.getTicker(), token.getIssued());
			if(added > 0)
				log.info("added {} {} to the stock for honours", token.format(added), token.getTicker());
		}
		catch (Exception e) {
			log.warn("could not check how many {} were issued: {}", token.getTicker(), e.toString());
		}
	}

	/** @return those that were not confirmed in time */
	public List<Honour> endExpired(long now) throws Exception {
		List<Honour> ended = new ArrayList<>();
		for (String id : db.getExpiredHonours(now)) {
			if(db.endHonour(id, now))
				ended.add(db.getHonour(id));
		}
		return ended;
	}

	/** @return null if there is no such honour */
	public Honour get(String id) throws Exception {
		return db.getHonour(id);
	}

	/** @param message the message with the button */
	public void setMessage(String id, String message) throws Exception {
		db.setHonourMessage(id, message);
	}

	/** For one that could not be shown */
	public void delete(String id) throws Exception {
		db.deleteHonour(id);
	}

	/** @return how often the user was honoured there */
	public int count(String community, String user) throws Exception {
		return db.countHonours(community, user);
	}

	/** @return how often each user was honoured, the most first */
	public Map<String, Integer> getMostHonoured(String community, int limit) throws Exception {
		return db.getMostHonoured(community, limit);
	}
}
