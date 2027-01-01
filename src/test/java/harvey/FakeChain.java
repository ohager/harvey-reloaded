package harvey;

import java.util.ArrayList;
import java.util.List;

/** A coin without a blockchain. One coin is one unit. */
public class FakeChain implements Chain {

	public final List<String> withdrawals = new ArrayList<>();
	public final List<String> pending = new ArrayList<>();
	public long walletBalance;
	public String withdrawError;

	private final Database db;
	private final String ticker;

	public FakeChain(Database db, String ticker) {
		this.db = db;
		this.ticker = ticker;
	}

	@Override
	public String getTicker() {
		return ticker;
	}

	@Override
	public String getTickerDisplay() {
		return ticker.equals("SIGNUM") ? "SIGNA" : ticker;
	}

	@Override
	public String getSymbol() {
		return null;
	}

	@Override
	public String getFeeText() {
		return "0.01 " + ticker;
	}

	@Override
	public long getMaxTip() {
		return 1000;
	}

	@Override
	public Message getDepositMessage(String user) {
		return Message.of("Deposit instructions", "memo of " + user);
	}

	@Override
	public long getBalance(String user) {
		try {
			return db.getBalance(user, ticker);
		}
		catch (Exception e) {
			throw new IllegalStateException(e);
		}
	}

	@Override
	public List<String> getPending(String user) {
		return pending;
	}

	@Override
	public long getWalletBalance() {
		return walletBalance;
	}

	@Override
	public long getHeight() {
		return 7;
	}

	@Override
	public long getSignaPrice() {
		return 0;
	}

	@Override
	public double getUSDPrice() {
		return 0;
	}

	@Override
	public String format(long amount) {
		return String.valueOf(amount);
	}

	@Override
	public long parse(String amount) {
		return Long.parseLong(amount);
	}

	@Override
	public void withdraw(String user, String userAddress, String amount, int withdrawFee) throws Exception {
		if(withdrawError != null)
			throw new Exception(withdrawError);
		withdrawals.add(user + " " + userAddress + " " + amount + " " + withdrawFee);
	}

	@Override
	public boolean isTestnet() {
		return false;
	}

	/** what the wallet has issued */
	public long issued;

	@Override
	public long getIssued() throws Exception {
		return issued;
	}
}
