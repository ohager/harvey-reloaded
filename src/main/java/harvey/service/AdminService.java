package harvey.service;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import harvey.Chain;
import harvey.Database;
import harvey.Database.Booking;

/** For the operator only, the caller has to check that. */
public class AdminService {

	/** @param fromHistory the sum of all transactions, should be the same as the balance */
	public record UserBalance(Chain chain, long balance, long fromHistory) {
	}

	private final Database db;
	private final WalletService wallet;
	private final String botId;
	private final Path databaseFolder;
	private volatile String earnedOnly;

	public AdminService(Database db, WalletService wallet, String botId, Path databaseFolder) {
		this.db = db;
		this.wallet = wallet;
		this.botId = botId;
		this.databaseFolder = databaseFolder;
	}

	/** @param ticker a token that users can only earn, so that it cannot be given to them */
	public void setEarnedOnly(String ticker) {
		earnedOnly = ticker;
	}

	/**
	 * @param delta may be negative, but not more than the user has
	 * @return false if the token can only be earned. It can still be taken, to correct mistakes
	 */
	public boolean give(String user, Chain chain, long delta, String operationId) throws Exception {
		if(delta > 0 && chain.getTicker().equals(earnedOnly))
			return false;
		db.book(operationId, new Booking(user, chain.getTicker(), delta));
		return true;
	}

	public List<UserBalance> getUserBalances(String user) throws Exception {
		List<UserBalance> balances = new ArrayList<>();
		for (Chain chain : wallet.getChains())
			balances.add(new UserBalance(chain, db.getBalance(user, chain.getTicker()),
					db.getBalanceFromHistory(user, chain.getTicker())));
		return balances;
	}

	/** @return what all users own */
	public Map<Chain, Long> getTotals() throws Exception {
		Map<Chain, Long> totals = new LinkedHashMap<>();
		for (Chain chain : wallet.getChains())
			totals.put(chain, db.getBalanceTotal(chain.getTicker()));
		return totals;
	}

	/** @return what the wallets hold more than the users own */
	public Map<Chain, Long> getExcess() throws Exception {
		Map<Chain, Long> excess = getTotals();
		excess.replaceAll((chain, total) -> chain.getWalletBalance() - total);
		return excess;
	}

	/** Books the excess to the account of the bot. */
	public Map<Chain, Long> fixExcess(String operationId) throws Exception {
		Map<Chain, Long> excess = getExcess();
		for (Map.Entry<Chain, Long> entry : excess.entrySet())
			db.book(operationId, new Booking(botId, entry.getKey().getTicker(), entry.getValue()));
		return excess;
	}

	/** @return the balances of the users with most coins, the highest first */
	public Map<String, Long> getTopUsers(String ticker, int count) throws Exception {
		Map<String, Long> users = new LinkedHashMap<>();
		for (String user : db.getTopAccounts(ticker, count))
			users.put(user, db.getBalance(user, ticker));
		return users;
	}

	/** @return a zip file with the whole database */
	public Path dump() throws Exception {
		String file = databaseFolder.resolve(System.currentTimeMillis() + ".sql").toString();
		db.dump(file, file + ".zip");
		return Path.of(file + ".zip");
	}
}
