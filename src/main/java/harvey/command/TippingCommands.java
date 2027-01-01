package harvey.command;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.LongSupplier;

import harvey.Chain;
import harvey.Message;
import harvey.command.Command.Help;
import harvey.service.TippingService;
import harvey.service.TippingService.Result;
import harvey.service.TippingService.Status;
import harvey.service.WalletService;

/** Commands to give coins to other users. */
public class TippingCommands {

	private static final String FOOTER = "Check your !balance or call for !help.";
	private static final long RAIN_PAUSE_MILLIS = 60_000;
	private static final int MAX_MESSAGES = 1000;
	/** Mentions in a single message */
	private static final int MAX_TEXT = 1800;

	private final TippingService tipping;
	private final WalletService wallet;
	private final Drops drops;
	private final ActiveUsers activeUsers;
	private final LongSupplier clock;
	private final Map<String, Long> lastRains = new HashMap<>();

	private TippingCommands(TippingService tipping, WalletService wallet, Drops drops, ActiveUsers activeUsers, LongSupplier clock) {
		this.tipping = tipping;
		this.wallet = wallet;
		this.drops = drops;
		this.activeUsers = activeUsers;
		this.clock = clock;
	}

	/**
	 * @param drops null if there are no drops on this platform
	 * @param activeUsers null if there is no rain on this platform
	 * @param clock time in milliseconds
	 */
	public static List<Command> create(TippingService tipping, WalletService wallet, Drops drops, ActiveUsers activeUsers,
			LongSupplier clock) {
		TippingCommands commands = new TippingCommands(tipping, wallet, drops, activeUsers, clock);
		List<Command> all = new ArrayList<>();
		all.add(Command.of(new Help("!tip AMOUNT TICKER @user1 [@user2 ...]",
				"everyone you mention gets this amount"), commands::tip, "tip"));
		if(activeUsers != null)
			all.add(Command.of(new Help("!rain AMOUNT TICKER [MESSAGES]", "split among those who wrote recently"), commands::rain, "rain"));
		if(drops != null)
			all.add(Command.of(new Help("!drop AMOUNT TICKER USERS", "split among the first who click"), commands::drop, "drop"));
		return all;
	}

	private static void answer(Request request, Reply reply, String text) {
		reply.here(Message.text(request.mention() + " " + text));
	}

	private static void explain(Request request, Reply reply, Status status, String action, String ticker) {
		answer(request, reply, switch (status) {
			case ABOVE_LIMIT -> "you are trying to " + action + " too much " + ticker;
			case NOT_ENOUGH_BALANCE -> "you don't have enough balance";
			case ALREADY_BOOKED -> "this was already done.";
			default -> "this is not possible.";
		});
	}

	/** @return 0 if it is not valid, the user knows that then */
	private long parseAmount(Request request, Reply reply, Chain chain) {
		long amount = wallet.parseAmount(chain, request.args().get(0));
		if(amount == 0)
			answer(request, reply, "invalid amount\n`" + request.args().get(0) + "`");
		return amount;
	}

	private void tip(Request request, Reply reply) throws Exception {
		if(request.isPrivate()) {
			reply.here(Message.text("You cannot tip with a DM, use an open channel"));
			return;
		}
		List<String> args = request.args();
		boolean isForNobody = request.mentioned().isEmpty() && request.unclear().isEmpty();
		if(args.size() < 2 || args.size() < 3 && isForNobody) {
			answer(request, reply, "invalid tip command, try something like:\n`!tip 10 SIGNA @user`");
			return;
		}
		Chain chain = WalletCommands.findChain(args.get(1), wallet, request, reply);
		if(chain == null)
			return;
		long amount = parseAmount(request, reply, chain);
		if(amount == 0)
			return;
		if(!request.unclear().isEmpty()) {
			answer(request, reply, "I don't know who this is: " + String.join(", ", request.unclear())
					+ "\nNobody got a tip. Please reply to a message of this user instead.");
			return;
		}
		String ticker = args.get(1).toUpperCase(Locale.ENGLISH);
		Result result = tipping.tip(request.user(), chain, amount, request.mentioned(), request.operationId("tip"));
		if(result.status() == Status.NO_RECEIVERS) {
			answer(request, reply, "you need to mention the members you want to tip");
			return;
		}
		if(result.status() != Status.BOOKED) {
			explain(request, reply, result.status(), "tip", ticker);
			return;
		}
		String text = request.mention() + " has tipped **" + chain.format(result.amountEach()) + " " + ticker + "**";
		for (String receiver : result.receivers())
			text += " <@" + receiver + ">";
		reply.here(Message.of("💸 New tip!", text).withFooter(FOOTER));
	}

	private void rain(Request request, Reply reply) throws Exception {
		if(request.isPrivate()) {
			reply.here(Message.text("You cannot make it rain with a DM, use an open channel"));
			return;
		}
		List<String> args = request.args();
		if(args.size() < 2) {
			answer(request, reply, "invalid rain command, try something like\n`!rain 50 TRT 200`");
			return;
		}
		Chain chain = WalletCommands.findChain(args.get(1), wallet, request, reply);
		if(chain == null)
			return;
		long amount = parseAmount(request, reply, chain);
		if(amount == 0)
			return;

		int messages = 100;
		try {
			if(args.size() > 2)
				messages = Integer.parseInt(args.get(2));
		}
		catch (NumberFormatException e) {
			// not a number, for example a comment
		}
		if(messages <= 0) {
			answer(request, reply, "`" + args.get(2) + "` is not a valid number");
			return;
		}
		if(messages > MAX_MESSAGES) {
			answer(request, reply, "maximum is " + MAX_MESSAGES + " past messages");
			return;
		}
		Status status = tipping.checkRain(request.user(), chain, amount);
		if(status != Status.BOOKED) {
			explain(request, reply, status, "tip", args.get(1).toUpperCase(Locale.ENGLISH));
			return;
		}
		if(!mayRain(request.community())) {
			answer(request, reply, "give me a minute and try again.");
			return;
		}
		answer(request, reply, "checking past " + messages + " messages...");
		reply.typing();

		Set<String> active = new LinkedHashSet<>(activeUsers.find(request.room(), messages));
		active.remove(request.user());
		Result result = tipping.rain(request.user(), chain, amount, active, request.operationId("rain"));
		if(result.status() == Status.NO_RECEIVERS) {
			answer(request, reply, "no one qualified.");
			return;
		}
		if(result.status() == Status.TOO_SMALL) {
			answer(request, reply, "this is not enough for " + active.size() + " users");
			return;
		}
		if(result.status() != Status.BOOKED) {
			explain(request, reply, result.status(), "tip", chain.getTickerDisplay());
			return;
		}
		int count = result.receivers().size();
		reply.here(Message.of("🌧️ It is raining " + chain.getTickerDisplay() + "!", request.mention() + " made rain **"
				+ chain.format(amount) + " " + chain.getTickerDisplay() + "**" + (count == 1 ? " for the member"
						: ", **" + chain.format(result.amountEach()) + " " + chain.getTickerDisplay() + "** for each of the " + count + " members")
				+ " listed below (active in the past " + messages + " messages)").withFooter(FOOTER));

		String mentions = "";
		for (String receiver : result.receivers()) {
			mentions += "<@" + receiver + "> ";
			if(mentions.length() > MAX_TEXT) {
				reply.here(Message.text(mentions));
				mentions = "";
			}
		}
		if(!mentions.isEmpty())
			reply.here(Message.text(mentions));
	}

	private synchronized boolean mayRain(String community) {
		long now = clock.getAsLong();
		Long last = lastRains.get(community);
		if(last != null && now - last < RAIN_PAUSE_MILLIS)
			return false;
		lastRains.put(community, now);
		return true;
	}

	private void drop(Request request, Reply reply) throws Exception {
		if(request.isPrivate()) {
			reply.here(Message.text("You cannot drop with a DM, use an open channel"));
			return;
		}
		List<String> args = request.args();
		int shares = 0;
		try {
			shares = Integer.parseInt(args.get(2));
		}
		catch (RuntimeException e) {
			// explained below
		}
		if(args.size() != 3 || shares < 1 || shares > TippingService.MAX_DROP_SHARES) {
			answer(request, reply, "invalid drop command, for 5 users try something like\n`!drop 100 TRT 5`\nThe maximum is "
					+ TippingService.MAX_DROP_SHARES + " users.");
			return;
		}
		Chain chain = WalletCommands.findChain(args.get(1), wallet, request, reply);
		if(chain == null)
			return;
		long amount = parseAmount(request, reply, chain);
		if(amount == 0)
			return;
		Status status = drops.start(request.messageId(), request.operationId("drop"), request.room(), request.user(), chain,
				amount, shares).status();
		if(status == Status.TOO_SMALL)
			answer(request, reply, "this is not enough for " + shares + " users");
		else if(status != Status.BOOKED)
			explain(request, reply, status, "drop", chain.getTickerDisplay());
	}
}
