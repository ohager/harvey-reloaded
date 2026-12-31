package harvey.service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import harvey.Chain;
import harvey.Database;
import harvey.Drop;

/** The rules for coins that users give to each other. */
public class TippingService {

	public static final int MAX_DROP_SHARES = 50;
	public static final long DROP_MILLIS = 60 * 60_000;

	public enum Status {
		BOOKED, INVALID_AMOUNT, ABOVE_LIMIT, NO_RECEIVERS, TOO_SMALL, NOT_ENOUGH_BALANCE, ALREADY_BOOKED,
		/** no welcome tip for users we have seen before */
		ALREADY_KNOWN,
		/** a token that users cannot give to each other */
		EARNED_ONLY,
		/** there are no welcome tips */
		OFF
	}

	/** @param total what the sender paid */
	public record Result(Status status, long amountEach, long total, List<String> receivers) {

		private static Result failed(Status status) {
			return new Result(status, 0, 0, List.of());
		}
	}

	private final Database db;
	private final Chain signum;
	private final String botId;
	private final long welcomeTip;
	private volatile String earnedOnly;

	/** @param botId pays the welcome tips */
	public TippingService(Database db, Chain signum, String botId, long welcomeTip) {
		this.db = db;
		this.signum = signum;
		this.botId = botId;
		this.welcomeTip = welcomeTip;
	}

	/** @param ticker a token that users can only earn, and not give to each other */
	public void setEarnedOnly(String ticker) {
		earnedOnly = ticker;
	}

	/** @param operationId must be unique, a second tip with the same one is refused */
	public synchronized Result tip(String sender, Chain chain, long amountEach, Collection<String> receivers,
			String operationId) throws Exception {
		Status problem = checkAmount(chain, amountEach);
		if(problem != null)
			return Result.failed(problem);
		return pay(sender, chain, amountEach, new LinkedHashSet<>(receivers), operationId);
	}

	/** @return BOOKED if the sender could pay it, to be asked before the active users are searched */
	public Status checkRain(String sender, Chain chain, long total) throws Exception {
		Status problem = checkAmount(chain, total);
		if(problem != null)
			return problem;
		return db.getBalance(sender, chain.getTicker()) < total ? Status.NOT_ENOUGH_BALANCE : Status.BOOKED;
	}

	/** Splits the amount among the active users, what cannot be divided stays with the sender. */
	public synchronized Result rain(String sender, Chain chain, long total, Collection<String> activeUsers,
			String operationId) throws Exception {
		Status problem = checkAmount(chain, total);
		if(problem != null)
			return Result.failed(problem);
		Set<String> receivers = new LinkedHashSet<>(activeUsers);
		receivers.remove(sender);
		if(receivers.isEmpty())
			return Result.failed(Status.NO_RECEIVERS);
		if(total < receivers.size())
			return Result.failed(Status.TOO_SMALL);
		return pay(sender, chain, total / receivers.size(), receivers, operationId);
	}

	/** @param operationId is the same for all new users of a server, so it does not show if this was booked before */
	public synchronized Result welcome(String user, String operationId) throws Exception {
		if(welcomeTip <= 0)
			return Result.failed(Status.OFF);
		if(db.getBalance(botId, signum.getTicker()) < welcomeTip)
			return Result.failed(Status.NOT_ENOUGH_BALANCE);
		if(db.hasRecord(user, signum.getTicker()))
			return Result.failed(Status.ALREADY_KNOWN);
		return book(botId, signum, welcomeTip, List.of(user), operationId);
	}

	/** @param shares how many users can get something, what cannot be divided stays with the sender */
	public synchronized Result startDrop(String id, String operationId, String channel, String sender, Chain chain, long total,
			int shares, long now) throws Exception {
		if(shares < 1 || shares > MAX_DROP_SHARES)
			return Result.failed(Status.INVALID_AMOUNT);
		Status problem = checkAmount(chain, total);
		if(problem != null)
			return Result.failed(problem);
		long amountEach = total / shares;
		if(amountEach == 0)
			return Result.failed(Status.TOO_SMALL);
		if(db.getDrop(id) != null)
			return Result.failed(Status.ALREADY_BOOKED);
		if(!db.startDrop(id, operationId, channel, sender, chain.getTicker(), amountEach, shares, now + DROP_MILLIS))
			return Result.failed(Status.NOT_ENOUGH_BALANCE);
		return new Result(Status.BOOKED, amountEach, amountEach * shares, List.of());
	}

	public Drop.Claim claimDrop(String id, String user, long now) throws Exception {
		return db.claimDrop(id, user, now);
	}

	/** @return null if there is no such drop */
	public Drop getDrop(String id) throws Exception {
		return db.getDrop(id);
	}

	public void setDropMessage(String id, String message) throws Exception {
		db.setDropMessage(id, message);
	}

	/** @return false if it was not open */
	public boolean closeDrop(String id) throws Exception {
		return db.closeDrop(id);
	}

	/** @return the drops that were closed */
	public List<Drop> closeExpiredDrops(long now) throws Exception {
		List<Drop> closed = new ArrayList<>();
		for (String id : db.getExpiredDrops(now)) {
			if(db.closeDrop(id))
				closed.add(db.getDrop(id));
		}
		return closed;
	}

	private Status checkAmount(Chain chain, long amount) {
		if(chain.getTicker().equals(earnedOnly))
			return Status.EARNED_ONLY;
		if(amount <= 0)
			return Status.INVALID_AMOUNT;
		return amount > chain.getMaxTip() ? Status.ABOVE_LIMIT : null;
	}

	private Result pay(String sender, Chain chain, long amountEach, Set<String> receivers, String operationId) throws Exception {
		if(receivers.isEmpty())
			return Result.failed(Status.NO_RECEIVERS);
		if(db.isTransactionRecorded(chain.getTicker(), operationId))
			return Result.failed(Status.ALREADY_BOOKED);
		return book(sender, chain, amountEach, List.copyOf(receivers), operationId);
	}

	private Result book(String sender, Chain chain, long amountEach, List<String> receivers, String operationId) throws Exception {
		if(!db.transfer(sender, chain.getTicker(), operationId, amountEach, receivers))
			return Result.failed(Status.NOT_ENOUGH_BALANCE);
		return new Result(Status.BOOKED, amountEach, amountEach * receivers.size(), receivers);
	}
}
