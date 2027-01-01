package harvey;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * All balances and records of the bot.
 *
 * Values are always bound as statement parameters, never concatenated into the
 * SQL: deposit memos and user names are chosen by strangers. Methods are
 * synchronized because Discord, Telegram, and the chain timers share this object.
 */
public class Database {

	/** A change of one balance. */
	public static class Booking {
		public final String user;
		public final String ticker;
		public final long amount;

		public Booking(String user, String ticker, long amount) {
			this.user = user;
			this.ticker = ticker;
			this.amount = amount;
		}
	}

	/** A withdrawal that is booked, but not yet final on the blockchain. */
	public static class Withdrawal {
		public final String txid;
		public final String user;
		public final String signedTx;
		/** Signum time after which no block can include the transaction */
		public final long expires;

		Withdrawal(String txid, String user, String signedTx, long expires) {
			this.txid = txid;
			this.user = user;
			this.signedTx = signedTx;
			this.expires = expires;
		}
	}

	private static final String PENDING = "PENDING";
	private static final String CONFIRMED = "CONFIRMED";
	private static final String REFUNDED = "REFUNDED";

	/** Holds the coins of open drops, so that they still count as owed */
	private static final String DROP_USER = "DROP";

	private static final int MAX_NAME = 256;
	/** Writing a lot at once does not make anybody more active */
	private static final long ACTIVITY_PAUSE_MILLIS = 60_000;

	private Connection conn;
	
	private Logger log = LoggerFactory.getLogger(Database.class);

	public Database(String path) throws Exception {
		conn = DriverManager.getConnection("jdbc:h2:" + path + "/db", "bot", "");

		String createBalances = "CREATE TABLE IF NOT EXISTS balances " 
				+ "  (user            VARCHAR(64),"
				+ "   ticker          VARCHAR(10),"
				+ "   balance         LONG)";

		String createTransactions = "CREATE TABLE IF NOT EXISTS transactions " 
				+ "  (user            VARCHAR(64),"
				+ "   ticker          VARCHAR(10),"
				+ "   amount          LONG,"
				+ "   txid            VARCHAR(64))";
		String alterTransactions = "ALTER TABLE transactions ALTER COLUMN txid VARCHAR(256)";

		String createAddresses = "CREATE TABLE IF NOT EXISTS addresses " 
				+ "  (user            VARCHAR(64),"
				+ "   ticker          VARCHAR(10),"
				+ "   address         VARCHAR(128))";
		
		String createMisc = "CREATE TABLE IF NOT EXISTS misc " 
				+ "  (name            VARCHAR(64),"
				+ "   value         VARCHAR(128))";

		String createWithdrawals = "CREATE TABLE IF NOT EXISTS withdrawals "
				+ "  (txid            VARCHAR(64) PRIMARY KEY,"
				+ "   chain           VARCHAR(16),"
				+ "   user            VARCHAR(64),"
				+ "   signedtx        VARCHAR(10000),"
				+ "   expires         LONG,"
				+ "   status          VARCHAR(16))";

		String createDrops = "CREATE TABLE IF NOT EXISTS drops "
				+ "  (id              VARCHAR(32) PRIMARY KEY,"
				+ "   channel         VARCHAR(32),"
				+ "   message         VARCHAR(32),"
				+ "   sender          VARCHAR(64),"
				+ "   ticker          VARCHAR(10),"
				+ "   amount          LONG,"
				+ "   shares          INT,"
				+ "   expires         LONG,"
				+ "   isopen          BOOLEAN,"
				+ "   txid            VARCHAR(256))";

		String createDropClaims = "CREATE TABLE IF NOT EXISTS dropclaims "
				+ "  (dropid          VARCHAR(32),"
				+ "   user            VARCHAR(64),"
				+ "   place           INT,"
				+ "   PRIMARY KEY (dropid, user))";

		String createTelegramUsers = "CREATE TABLE IF NOT EXISTS telegramusers "
				+ "  (id              VARCHAR(64) PRIMARY KEY,"
				+ "   username        VARCHAR(64),"
				+ "   name            VARCHAR(256))";

		String createHonours = "CREATE TABLE IF NOT EXISTS honours "
				+ "  (id              VARCHAR(64) PRIMARY KEY,"
				+ "   txid            VARCHAR(256),"
				+ "   community       VARCHAR(32),"
				+ "   channel         VARCHAR(32),"
				+ "   message         VARCHAR(32),"
				+ "   giver           VARCHAR(64),"
				+ "   receiver        VARCHAR(64),"
				+ "   reason          VARCHAR(200),"
				+ "   started         LONG,"
				+ "   ended           LONG,"
				+ "   expires         LONG,"
				+ "   needed          INT,"
				+ "   state           VARCHAR(16),"
				+ "   hastoken        BOOLEAN)";

		String createHonourConfirmations = "CREATE TABLE IF NOT EXISTS honourconfirmations "
				+ "  (honourid        VARCHAR(64),"
				+ "   user            VARCHAR(64),"
				+ "   place           INT,"
				+ "   PRIMARY KEY (honourid, user))";

		// only numbers, never what somebody wrote
		String createActivity = "CREATE TABLE IF NOT EXISTS activity "
				+ "  (user            VARCHAR(64),"
				+ "   community       VARCHAR(32),"
				+ "   firstseen       LONG,"
				+ "   messages        INT,"
				+ "   lastcounted     LONG,"
				+ "   PRIMARY KEY (user, community))";

		try (Statement stmt = conn.createStatement()) {
			// write commits out immediately instead of up to half a second later
			stmt.execute("SET WRITE_DELAY 0");
			stmt.execute(createWithdrawals);
			stmt.execute(createBalances);
			stmt.execute(createTransactions);
			stmt.execute(alterTransactions);
			stmt.execute(createAddresses);
			stmt.execute(createMisc);
			stmt.execute(createDrops);
			stmt.execute(createDropClaims);
			stmt.execute(createTelegramUsers);
			stmt.execute(createHonours);
			stmt.execute(createHonourConfirmations);
			stmt.execute(createActivity);
			stmt.execute("CREATE INDEX IF NOT EXISTS transactions_txid ON transactions(txid)");
		}
		
//		String maintenance = "DELETE FROM addresses WHERE ticker='BTC'";
//		String maintenance = "DELETE FROM balances WHERE ticker='ETH'";
//		stmt.execute(maintenance);
//		maintenance = "DELETE FROM balances WHERE ticker='WEENUS'";
//		stmt.execute(maintenance);
				
		// old databases have only room for 6 characters
		for (String table : new String[] { "balances", "transactions", "addresses" }) {
			if(queryFirst(false, res -> true, "SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_NAME=?"
					+ " AND COLUMN_NAME='TICKER' AND CHARACTER_MAXIMUM_LENGTH<10", table.toUpperCase()))
				update("ALTER TABLE " + table + " ALTER COLUMN ticker VARCHAR(10)");
		}

		if(!queryFirst(false, res -> true, "SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS"
				+ " WHERE TABLE_NAME='TRANSACTIONS' AND COLUMN_NAME='ID'")) {
			// numbers the existing rows in the order they were added, which an update would change
			update("ALTER TABLE transactions ADD COLUMN id IDENTITY");
		}

		if(!queryFirst(false, res -> true, "SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS"
				+ " WHERE TABLE_NAME='DROPS' AND COLUMN_NAME='TXID'"))
			update("ALTER TABLE drops ADD COLUMN txid VARCHAR(256)");

		renameTicker(path, "BURST", "SIGNUM");

		log.info("initialized");
	}
	
	private interface RowReader<T> {
		T read(ResultSet res) throws SQLException;
	}

	private PreparedStatement prepare(String sql, Object... params) throws SQLException {
		PreparedStatement ps = conn.prepareStatement(sql);
		for (int i = 0; i < params.length; i++) {
			ps.setObject(i + 1, params[i]);
		}
		return ps;
	}

	private <T> List<T> query(RowReader<T> reader, String sql, Object... params) throws SQLException {
		try (PreparedStatement ps = prepare(sql, params); ResultSet res = ps.executeQuery()) {
			List<T> rows = new ArrayList<>();
			while(res.next()) {
				rows.add(reader.read(res));
			}
			return rows;
		}
	}

	/** @return the first row or the given default if there are no rows */
	private <T> T queryFirst(T defaultValue, RowReader<T> reader, String sql, Object... params) throws SQLException {
		List<T> rows = query(reader, sql, params);
		return rows.isEmpty() ? defaultValue : rows.get(0);
	}

	private int update(String sql, Object... params) throws SQLException {
		try (PreparedStatement ps = prepare(sql, params)) {
			return ps.executeUpdate();
		}
	}

	private interface Work {
		void run() throws Exception;
	}

	/** Runs the given work completely or, if it throws, not at all. */
	private void atomically(Work work) throws Exception {
		conn.setAutoCommit(false);
		try {
			work.run();
			conn.commit();
		}
		catch (Exception e) {
			conn.rollback();
			throw e;
		}
		finally {
			conn.setAutoCommit(true);
		}
	}

	/**
	 * Moves all records of a coin to a new ticker, including the names of its
	 * liquidity pools. Does nothing if there are no records with the old ticker.
	 */
	private void renameTicker(String path, String from, String to) throws Exception {
		if(countRows(from) == 0)
			return;
		if(countRows(to) > 0)
			throw new Exception("the database has records for both " + from + " and " + to
					+ ", please restore a backup or merge them by hand");

		String backup = path + "/before-rename-" + System.currentTimeMillis() + ".zip";
		log.info("renaming {} to {}, backup in {}", from, to, backup);
		update("BACKUP TO " + quote(backup));

		long rows = countRows(from);
		long balance = getBalanceTotal(from);
		atomically(() -> {
			for (String table : new String[] { "balances", "transactions", "addresses" }) {
				update("UPDATE " + table + " SET ticker=? WHERE ticker=?", to, from);
			}
			update("UPDATE withdrawals SET chain=? WHERE chain=?", to, from);
			for (String table : new String[] { "balances", "transactions" }) {
				update("UPDATE " + table + " SET user=REPLACE(user, ?, ?) WHERE user LIKE 'LP-%'",
						"-" + from, "-" + to);
			}
			if(countRows(from) != 0 || countRows(to) != rows || getBalanceTotal(to) != balance)
				throw new Exception("renaming " + from + " to " + to + " failed, nothing was changed");
		});
		log.info("renamed {} records", rows);
	}

	private long countRows(String ticker) throws SQLException {
		return queryFirst(0L, res -> res.getLong(1),
				"SELECT (SELECT COUNT(*) FROM balances WHERE ticker=?)"
				+ " + (SELECT COUNT(*) FROM transactions WHERE ticker=?)"
				+ " + (SELECT COUNT(*) FROM addresses WHERE ticker=?)"
				+ " + (SELECT COUNT(*) FROM withdrawals WHERE chain=?)", ticker, ticker, ticker, ticker);
	}

	private void book(Booking booking, String txid) throws SQLException {
		// makes sure there is a row to update
		getBalance(booking.user, booking.ticker);
		update("UPDATE balances SET balance=balance+? WHERE user=? AND ticker=?",
				booking.amount, booking.user, booking.ticker);
		update("INSERT INTO transactions (user, ticker, txid, amount) VALUES(?, ?, ?, ?)",
				booking.user, booking.ticker, txid, booking.amount);
	}

	/** Must run inside {@link #atomically}, so that a balance that is too low undoes everything. */
	private void bookAll(String txid, List<Booking> bookings) throws Exception {
		for (Booking booking : bookings) {
			book(booking, txid);
			if(booking.amount < 0 && getBalance(booking.user, booking.ticker) < 0)
				throw new Exception("not enough balance");
		}
	}

	/** Changes balances and records why. If anything fails, nothing is changed. */
	public synchronized void book(String txid, Booking... bookings) throws Exception {
		atomically(() -> bookAll(txid, Arrays.asList(bookings)));
		for (Booking booking : bookings)
			log.info("{} {} balance changed by {}, {}", booking.user, booking.ticker, booking.amount, txid);
	}

	/**
	 * Books what was issued of a token since the last time, so that nothing is booked twice.
	 *
	 * @param issued all that was ever issued
	 * @return what was added to the balance of the user
	 */
	public synchronized long bookIssued(String user, String ticker, long issued) throws Exception {
		String name = "issued." + ticker;
		String booked = getMisc(name);
		long added = issued - (booked == null ? 0 : Long.parseLong(booked));
		if(added <= 0)
			return 0;
		atomically(() -> {
			bookAll(name + "." + issued, Arrays.asList(new Booking(user, ticker, added)));
			setMisc(name, String.valueOf(issued));
		});
		return added;
	}

	/**
	 * Moves coins from one user to others. If anything fails, nothing is changed.
	 *
	 * @return false if the sender does not have enough balance
	 */
	public synchronized boolean transfer(String sender, String ticker, String txid, long amountEach,
			Collection<String> receivers) throws Exception {
		if(amountEach <= 0)
			throw new IllegalArgumentException("invalid amount " + amountEach);
		long total = Math.multiplyExact(amountEach, (long) receivers.size());
		if(getBalance(sender, ticker) < total)
			return false;

		List<Booking> bookings = new ArrayList<>();
		bookings.add(new Booking(sender, ticker, -total));
		for (String receiver : receivers)
			bookings.add(new Booking(receiver, ticker, amountEach));
		book(txid, bookings.toArray(new Booking[0]));
		return true;
	}

	public static class Transaction {
		public final String ticker;
		public final long amount;
		public final String txid;

		Transaction(String ticker, long amount, String txid) {
			this.ticker = ticker;
			this.amount = amount;
			this.txid = txid;
		}
	}

	/** @return what changed the balances of the user, the latest first */
	public synchronized List<Transaction> getTransactions(String user, int limit) throws SQLException {
		return query(res -> new Transaction(res.getString(1), res.getLong(2), res.getString(3)),
				"SELECT ticker, amount, txid FROM transactions WHERE user=? AND amount<>0 ORDER BY id DESC LIMIT ?", user, limit);
	}

	/** @return the user that paid for a transaction, null if unknown */
	public synchronized String getSender(String txid) throws SQLException {
		return queryFirst(null, res -> res.getString(1), "SELECT user FROM transactions WHERE txid=? AND amount<0 ORDER BY id", txid);
	}

	/**
	 * Books a signed transaction before it is broadcast. Either everything is
	 * stored or, if a balance is too low, nothing.
	 *
	 * @param chain ticker of the chain the transaction is for
	 */
	public synchronized void startWithdrawal(String chain, String user, String txid, String signedTx,
			long expires, List<Booking> bookings) throws Exception {
		atomically(() -> {
			update("INSERT INTO withdrawals (txid, chain, user, signedtx, expires, status) VALUES(?, ?, ?, ?, ?, ?)",
					txid, chain, user, signedTx, expires, PENDING);
			bookAll(txid, bookings);
		});
		// must survive a power loss, because the coins are sent next
		update("CHECKPOINT SYNC");
	}

	/**
	 * Books a signed transaction that sends a deposit back. The deposit is recorded
	 * in the same step, so that it is neither credited nor sent back again.
	 */
	public synchronized void startRefund(String chain, String name, String txid, String signedTx, long expires,
			String ticker, String depositId) throws Exception {
		if(isTransactionRecorded(ticker, depositId))
			throw new Exception("deposit " + depositId + " is already settled");
		atomically(() -> {
			update("INSERT INTO withdrawals (txid, chain, user, signedtx, expires, status) VALUES(?, ?, ?, ?, ?, ?)",
					txid, chain, name, signedTx, expires, PENDING);
			book(new Booking(name, ticker, 0), depositId);
		});
		update("CHECKPOINT SYNC");
	}

	/** @return the coins a deposit memo was made for, empty if it is unknown */
	public synchronized List<String> getAddressTickers(String address) throws SQLException {
		return query(res -> res.getString(1), "SELECT ticker FROM addresses WHERE address=?", address);
	}

	/** @return what the user paid, including fees, for each withdrawal that is not final yet */
	public synchronized List<Long> getOpenWithdrawalAmounts(String user, String ticker) throws SQLException {
		List<Long> amounts = new ArrayList<>();
		for (String txid : query(res -> res.getString(1),
				"SELECT txid FROM withdrawals WHERE user=? AND status=?", user, PENDING)) {
			long amount = queryFirst(0L, res -> -res.getLong(1),
					"SELECT SUM(amount) FROM transactions WHERE txid=? AND user=? AND ticker=?", txid, user, ticker);
			if(amount > 0)
				amounts.add(amount);
		}
		return amounts;
	}

	public synchronized List<Withdrawal> getOpenWithdrawals(String chain) throws SQLException {
		return query(res -> new Withdrawal(res.getString(1), res.getString(2), res.getString(3), res.getLong(4)),
				"SELECT txid, user, signedtx, expires FROM withdrawals WHERE chain=? AND status=?", chain, PENDING);
	}

	private boolean closeWithdrawal(String txid, String status) throws SQLException {
		return update("UPDATE withdrawals SET status=? WHERE txid=? AND status=?", status, txid, PENDING) == 1;
	}

	/** @return false if the withdrawal was not open */
	public synchronized boolean confirmWithdrawal(String txid) throws SQLException {
		return closeWithdrawal(txid, CONFIRMED);
	}

	/**
	 * Reverses all bookings of a withdrawal that can no longer reach the blockchain.
	 *
	 * @return false if the withdrawal was not open
	 */
	public synchronized boolean refundWithdrawal(String txid) throws Exception {
		boolean[] refunded = { false };
		atomically(() -> {
			if(!closeWithdrawal(txid, REFUNDED))
				return;
			List<Booking> bookings = query(
					res -> new Booking(res.getString(1), res.getString(2), -res.getLong(3)),
					"SELECT user, ticker, amount FROM transactions WHERE txid=?", txid);
			for (Booking booking : bookings) {
				book(booking, "refund:" + txid);
			}
			refunded[0] = true;
		});
		return refunded[0];
	}

	/**
	 * Takes the coins from the sender and keeps them until they are claimed or the drop is closed.
	 *
	 * @param operationId what the bookings are called
	 * @return false if the sender does not have enough balance
	 */
	public synchronized boolean startDrop(String id, String operationId, String channel, String sender, String ticker, long amountEach,
			int shares, long expires) throws Exception {
		if(amountEach <= 0 || shares <= 0)
			throw new IllegalArgumentException("invalid drop of " + shares + " x " + amountEach);
		long total = Math.multiplyExact(amountEach, (long) shares);
		if(getBalance(sender, ticker) < total)
			return false;
		atomically(() -> {
			update("INSERT INTO drops (id, txid, channel, sender, ticker, amount, shares, expires, isopen)"
					+ " VALUES(?, ?, ?, ?, ?, ?, ?, ?, TRUE)", id, operationId, channel, sender, ticker, amountEach, shares, expires);
			bookAll(operationId, Arrays.asList(
					new Booking(sender, ticker, -total), new Booking(DROP_USER, ticker, total)));
		});
		log.info("{} drops {} x {} {}, {}", sender, shares, amountEach, ticker, id);
		return true;
	}

	private String getDropTxid(String id) throws SQLException {
		// drops from before the column was added have none
		return queryFirst(null, res -> res.getString(1) != null ? res.getString(1)
				: "discord:" + res.getString(2) + ":" + id + ":drop", "SELECT txid, channel FROM drops WHERE id=?", id);
	}

	/** @param message the message with the button */
	public synchronized void setDropMessage(String id, String message) throws SQLException {
		update("UPDATE drops SET message=? WHERE id=?", message, id);
	}

	/** @return null if there is no such drop */
	public synchronized Drop getDrop(String id) throws SQLException {
		List<String> receivers = query(res -> res.getString(1),
				"SELECT user FROM dropclaims WHERE dropid=? ORDER BY place", id);
		return queryFirst(null, res -> new Drop(id, res.getString(1), res.getString(2), res.getString(3), res.getString(4),
				res.getLong(5), res.getInt(6), res.getLong(7), res.getBoolean(8), receivers),
				"SELECT channel, message, sender, ticker, amount, shares, expires, isopen FROM drops WHERE id=?", id);
	}

	/** Gives the user a share, but only one and not from an own drop. */
	public synchronized Drop.Claim claimDrop(String id, String user, long now) throws Exception {
		Drop drop = getDrop(id);
		if(drop != null && drop.receivers().contains(user))
			return Drop.Claim.ALREADY_RECEIVED;
		if(drop == null || !drop.isOpen() || now >= drop.expires())
			return Drop.Claim.OVER;
		if(drop.sender().equals(user))
			return Drop.Claim.OWN_DROP;

		int place = drop.receivers().size() + 1;
		atomically(() -> {
			update("INSERT INTO dropclaims (dropid, user, place) VALUES(?, ?, ?)", id, user, place);
			bookAll(getDropTxid(id), Arrays.asList(
					new Booking(DROP_USER, drop.ticker(), -drop.amountEach()), new Booking(user, drop.ticker(), drop.amountEach())));
			if(place == drop.shares())
				update("UPDATE drops SET isopen=FALSE WHERE id=?", id);
		});
		log.info("{} got {} {} from drop {}", user, drop.amountEach(), drop.ticker(), id);
		return Drop.Claim.RECEIVED;
	}

	/**
	 * Ends a drop and gives the rest back to the sender.
	 *
	 * @return false if it was not open
	 */
	public synchronized boolean closeDrop(String id) throws Exception {
		Drop drop = getDrop(id);
		if(drop == null || !drop.isOpen())
			return false;
		long rest = drop.amountEach() * (drop.shares() - drop.receivers().size());
		atomically(() -> {
			update("UPDATE drops SET isopen=FALSE WHERE id=?", id);
			bookAll(getDropTxid(id) + "back", Arrays.asList(
					new Booking(DROP_USER, drop.ticker(), -rest), new Booking(drop.sender(), drop.ticker(), rest)));
		});
		log.info("drop {} closed, {} {} went back to {}", id, rest, drop.ticker(), drop.sender());
		return true;
	}

	public synchronized List<String> getExpiredDrops(long now) throws SQLException {
		return query(res -> res.getString(1), "SELECT id FROM drops WHERE isopen AND expires<=? ORDER BY expires", now);
	}

	/** @param operationId what the booking of the token is called */
	public synchronized void startHonour(String id, String operationId, String community, String channel, String giver,
			String receiver, String reason, long now, long expires, int needed) throws SQLException {
		update("INSERT INTO honours (id, txid, community, channel, giver, receiver, reason, started, ended, expires, needed,"
				+ " state, hastoken) VALUES(?, ?, ?, ?, ?, ?, ?, ?, 0, ?, ?, ?, FALSE)", id, operationId, community, channel, giver,
				receiver, reason, now, expires, needed, Honour.State.OPEN.name());
		log.info("{} honours {}, {}", giver, receiver, id);
	}

	/** @param message the message with the button */
	public synchronized void setHonourMessage(String id, String message) throws SQLException {
		update("UPDATE honours SET message=? WHERE id=?", message, id);
	}

	/** @return null if there is no such honour */
	public synchronized Honour getHonour(String id) throws SQLException {
		List<String> confirmations = query(res -> res.getString(1),
				"SELECT user FROM honourconfirmations WHERE honourid=? ORDER BY place", id);
		return queryFirst(null, res -> new Honour(id, res.getString(1), res.getString(2), res.getString(3), res.getString(4),
				res.getString(5), res.getString(6), res.getLong(7), res.getLong(8), res.getLong(9), res.getInt(10),
				Honour.State.valueOf(res.getString(11)), res.getBoolean(12), confirmations),
				"SELECT community, channel, message, giver, receiver, reason, started, ended, expires, needed, state, hastoken"
				+ " FROM honours WHERE id=?", id);
	}

	/** @return the latest that was not ended yet, null if there is none */
	public synchronized Honour findOpenHonour(String community, String receiver) throws SQLException {
		String id = queryFirst(null, res -> res.getString(1),
				"SELECT id FROM honours WHERE community=? AND receiver=? AND state='OPEN' ORDER BY started DESC", community, receiver);
		return id == null ? null : getHonour(id);
	}

	/** @return when the user was honoured the last time, 0 if never */
	public synchronized long getLastHonoured(String community, String receiver) throws SQLException {
		return queryFirst(0L, res -> res.getLong(1),
				"SELECT MAX(ended) FROM honours WHERE community=? AND receiver=? AND state='CONFIRMED'", community, receiver);
	}

	public synchronized int countStartedHonours(String giver, long since) throws SQLException {
		return queryFirst(0, res -> res.getInt(1), "SELECT COUNT(*) FROM honours WHERE giver=? AND started>=?", giver, since);
	}

	/**
	 * Adds a confirmation. The last one that is needed also books the token, if the payer has enough.
	 *
	 * @param ticker null for no token
	 * @return false if it is over, or if the user already confirmed it
	 */
	public synchronized boolean confirmHonour(String id, String user, long now, String payer, String ticker, long amount)
			throws Exception {
		Honour honour = getHonour(id);
		if(honour == null || !honour.isOpen() || now >= honour.expires() || honour.confirmations().contains(user))
			return false;

		int place = honour.confirmations().size() + 1;
		boolean isLast = place >= honour.needed();
		boolean hasToken = isLast && ticker != null && getBalance(payer, ticker) >= amount;
		atomically(() -> {
			update("INSERT INTO honourconfirmations (honourid, user, place) VALUES(?, ?, ?)", id, user, place);
			if(isLast)
				update("UPDATE honours SET state='CONFIRMED', ended=?, hastoken=? WHERE id=?", now, hasToken, id);
			if(hasToken) {
				String txid = queryFirst(null, res -> res.getString(1), "SELECT txid FROM honours WHERE id=?", id);
				bookAll(txid, Arrays.asList(new Booking(payer, ticker, -amount), new Booking(honour.receiver(), ticker, amount)));
			}
		});
		log.info("{} confirmed honour {}, {} of {}{}", user, id, place, honour.needed(), hasToken ? ", with token" : "");
		return true;
	}

	/** @return false if it was not open */
	public synchronized boolean endHonour(String id, long now) throws SQLException {
		return update("UPDATE honours SET state='ENDED', ended=? WHERE id=? AND state='OPEN'", now, id) > 0;
	}

	/** For one that nobody could see */
	public synchronized void deleteHonour(String id) throws Exception {
		atomically(() -> {
			update("DELETE FROM honourconfirmations WHERE honourid=?", id);
			update("DELETE FROM honours WHERE id=?", id);
		});
	}

	public synchronized List<String> getExpiredHonours(long now) throws SQLException {
		return query(res -> res.getString(1), "SELECT id FROM honours WHERE state='OPEN' AND expires<=? ORDER BY expires", now);
	}

	/** @return how often the user was honoured, only what was confirmed */
	public synchronized int countHonours(String community, String receiver) throws SQLException {
		return queryFirst(0, res -> res.getInt(1),
				"SELECT COUNT(*) FROM honours WHERE community=? AND receiver=? AND state='CONFIRMED'", community, receiver);
	}

	/** @return how often each user was honoured, the most first, then who got there first */
	public synchronized Map<String, Integer> getMostHonoured(String community, int limit) throws SQLException {
		Map<String, Integer> users = new LinkedHashMap<>();
		query(res -> users.put(res.getString(1), res.getInt(2)), "SELECT receiver, COUNT(*) FROM honours"
				+ " WHERE community=? AND state='CONFIRMED' GROUP BY receiver ORDER BY COUNT(*) DESC, MAX(ended) LIMIT ?",
				community, limit);
		return users;
	}

	/** @param messages how many were counted, at most one a minute */
	public record Activity(long firstSeen, int messages) {
	}

	/** @param isMessage false if the user did something else, which is not counted */
	public synchronized void addActivity(String user, String community, boolean isMessage, long time) throws SQLException {
		long last = queryFirst(-1L, res -> res.getLong(1), "SELECT lastcounted FROM activity WHERE user=? AND community=?",
				user, community);
		if(last < 0)
			update("INSERT INTO activity (user, community, firstseen, messages, lastcounted) VALUES(?, ?, ?, ?, ?)",
					user, community, time, isMessage ? 1 : 0, isMessage ? time : 0);
		else if(isMessage && time - last >= ACTIVITY_PAUSE_MILLIS)
			update("UPDATE activity SET messages=messages+1, lastcounted=? WHERE user=? AND community=?", time, user, community);
	}

	/** @return null if we never saw the user there */
	public synchronized Activity getActivity(String user, String community) throws SQLException {
		return queryFirst(null, res -> new Activity(res.getLong(1), res.getInt(2)),
				"SELECT firstseen, messages FROM activity WHERE user=? AND community=?", user, community);
	}

	public synchronized long getBalanceTotal(String ticker) throws SQLException {
		return queryFirst(0L, res -> res.getLong(1),
				"SELECT SUM(balance) FROM balances WHERE ticker=?", ticker);
	}

	public synchronized boolean hasRecord(String user, String ticker) throws SQLException {
		return queryFirst(false, res -> true,
					"SELECT balance FROM balances WHERE user=? AND ticker=?", user, ticker)
				|| queryFirst(false, res -> true,
					"SELECT address FROM addresses WHERE user=? AND ticker=?", user, ticker);
	}

	public synchronized String getMisc(String name) throws SQLException {
		return queryFirst(null, res -> res.getString(1),
				"SELECT value FROM misc WHERE name=?", name);
	}

	/** @return all values with a name that starts with the prefix, by the rest of the name */
	public synchronized Map<String, String> getMiscValues(String prefix) throws SQLException {
		Map<String, String> values = new LinkedHashMap<>();
		query(res -> values.put(res.getString(1).substring(prefix.length()), res.getString(2)),
				"SELECT name, value FROM misc WHERE name LIKE ? ORDER BY name", prefix + "%");
		return values;
	}

	public synchronized void setMisc(String name, String value) throws SQLException {
		String previousValue = getMisc(name);
		if(previousValue!=null && previousValue.equals(value)) {
			// no need to update
			return;
		}

		if(update("UPDATE misc SET value=? WHERE name=?", value, name) == 0)
			update("INSERT INTO misc (name, value) VALUES(?, ?)", name, value);

		log.info("set misc {} {}", name, value);
	}

	/**
	 * Remembers how a Telegram user is called now.
	 *
	 * @param username may be null, belongs to nobody else from now on
	 */
	public synchronized void setTelegramUser(String id, String username, String name) throws Exception {
		String shortName = name.substring(0, Math.min(MAX_NAME, name.length()));
		atomically(() -> {
			if(username != null)
				update("UPDATE telegramusers SET username=NULL WHERE LOWER(username)=LOWER(?) AND id<>?", username, id);
			update("MERGE INTO telegramusers (id, username, name) KEY(id) VALUES(?, ?, ?)", id, username, shortName);
		});
	}

	/** @return the ID of the last user we saw with this username, null if there is none */
	public synchronized String findTelegramUser(String username) throws SQLException {
		return queryFirst(null, res -> res.getString(1), "SELECT id FROM telegramusers WHERE LOWER(username)=LOWER(?)", username);
	}

	/** @return null if we never saw this user */
	public synchronized String getTelegramName(String id) throws SQLException {
		return queryFirst(null, res -> res.getString(1), "SELECT name FROM telegramusers WHERE id=?", id);
	}

	public synchronized long getBalance(String user, String ticker) throws SQLException {
		Long balance = queryFirst(null, res -> res.getLong(1),
				"SELECT balance FROM balances WHERE user=? AND ticker=?", user, ticker);
		if(balance == null) {
			// add the user to the database, so that we can UPDATE the balance later
			update("INSERT INTO balances (user, ticker, balance) VALUES(?, ?, 0)", user, ticker);
			return 0;
		}
		return balance;
	}

	public synchronized List<String> getTopAccounts(String ticker, int naccounts) throws SQLException {
		return query(res -> res.getString(1),
				"SELECT user FROM balances WHERE ticker=? ORDER BY balance DESC LIMIT ?", ticker, naccounts);
	}

	public synchronized long getBalanceFromHistory(String user, String ticker) throws SQLException {
		return queryFirst(0L, res -> res.getLong(1),
				"SELECT SUM(amount) FROM transactions WHERE user=? AND ticker=?", user, ticker);
	}

	public synchronized String getAddress(String user, String ticker) throws SQLException {
		return queryFirst(null, res -> res.getString(1),
				"SELECT address FROM addresses WHERE user=? AND ticker=?", user, ticker);
	}

	public synchronized String getUser(String address, String ticker) {
		try {
			return queryFirst(null, res -> res.getString(1),
					"SELECT user FROM addresses WHERE address=? AND ticker=?", address, ticker);
		}
		catch (Exception e) {
			e.printStackTrace();
			log.error(e.getMessage());
		}
		return null;
	}

	public synchronized void setAddress(String user, String ticker, String address) throws SQLException {
		update("INSERT INTO addresses (user, ticker, address) VALUES(?, ?, ?)", user, ticker, address);

		log.info("new deposit address {} {} to user {}", address, ticker, user);
	}

	public synchronized List<String> getAddresses(String ticker){
		try {
			return query(res -> res.getString(1), "SELECT address FROM addresses WHERE ticker=?", ticker);
		} catch (SQLException e) {
			e.printStackTrace();
			log.error(e.getMessage());
		}
		return new ArrayList<>();
	}

	/**
	 * Update the balance of the given user by the given delta
	 * 
	 * @param user
	 * @param ticker
	 * @param delta amount to update the balance (can be negative)
	 * @return false if the balance could not be changed
	 */
	public synchronized boolean changeBalance(String user, String ticker, long delta) {
		try {
			// makes sure there is a row to update
			getBalance(user, ticker);
			update("UPDATE balances SET balance=balance+? WHERE user=? AND ticker=?", delta, user, ticker);
			log.info("{} {} balance changed by {}", user, ticker, delta);
			return true;
		}
		catch (Exception e) {
			e.printStackTrace();
			log.error(e.getMessage());
		}
		return false;
	}

	/**
	 * Record in the database a deposit (negative amount is withdraw)
	 * 
	 * @param ticker
	 * @param txid
	 * @param amount
	 * @return false if the transaction could not be recorded
	 */
	public synchronized boolean recordTransaction(String user, String ticker, String txid, long amount) {
		try {
			update("INSERT INTO transactions (user, ticker, txid, amount) VALUES(?, ?, ?, ?)",
					user, ticker, txid, amount);
			return true;
		} catch (SQLException e) {
			e.printStackTrace();
			log.error(e.getMessage());
		}
		return false;
	}

	/**
	 * @param ticker
	 * @param txid
	 * @return true if the given txid was already recorded on the database, or if
	 * we could not read from the database
	 */
	public synchronized boolean isTransactionRecorded(String ticker, String txid) {
		try {
			return queryFirst(false, res -> true,
					"SELECT txid FROM transactions WHERE ticker=? AND txid=?", ticker, txid);
		}
		catch (Exception e) {
			e.printStackTrace();
			log.error(e.getMessage());
		}
		// by default return true so we don't allow a double spend
		return true;
	}

	/**
	 * Dumps the current database contents to the given file
	 * @param file
	 * @throws SQLException
	 */
	public synchronized void dump(String file, String fileZip) throws SQLException {
		try (Statement stmt = conn.createStatement()) {
			stmt.execute("SCRIPT TO " + quote(file));
			stmt.execute("BACKUP TO " + quote(fileZip));
		}
	}

	private static String quote(String text) {
		return "'" + text.replace("'", "''") + "'";
	}
}
