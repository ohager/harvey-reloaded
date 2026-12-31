package harvey;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.function.Consumer;

/** A local treasury backed only by the current session's in-memory ledger. */
final class DemoChain implements Chain {
	private final Database db;
	private final String ticker;
	private final Consumer<String> notice;
	private final DemoChain signa;
	private long reserves;

	DemoChain(Database db, String ticker, Consumer<String> notice, DemoChain nativeCoin) {
		signa = nativeCoin == null ? this : nativeCoin;
		this.db = db;
		this.ticker = ticker;
		this.notice = notice;
		reserves = parse("5");
	}

	public String getTicker() { return ticker; }
	public String getTickerDisplay() { return ticker.equals("SIGNUM") ? "SIGNA" : ticker; }
	public String getSymbol() { return null; }
	public String getFeeText() { return "0.01 SIGNA (Demo)"; }
	public long getMaxTip() { return parse("1000"); }
	public long getHeight() { return 1_000_000; }
	public long getSignaPrice() { return 0; }
	public double getUSDPrice() { return 0; }
	public boolean isTestnet() { return false; }
	public long getWalletBalance() { return reserves; }
	public String format(long amount) { return BigDecimal.valueOf(amount, 8).stripTrailingZeros().toPlainString(); }

	public long parse(String amount) {
		if(!amount.matches("-?[0-9]{1,11}([.][0-9]{1,8})?")) throw new IllegalArgumentException("Invalid demo amount");
		return new BigDecimal(amount).movePointRight(8).longValueExact();
	}

	public long getBalance(String user) {
		try { return db.getBalance(user, ticker); }
		catch(Exception e) { throw new IllegalStateException(e); }
	}

	public Message getDepositMessage(String user) {
		return Message.of("Demo · Deposit " + getTickerDisplay(), "Keine echte Adresse. Testkonto " + user
				+ " · Für eine Gutschrift links „Einzahlung“ wählen.");
	}

	void deposit(String user, String amount) throws Exception {
		long value = parse(amount);
		if(value <= 0 || value > parse("100000")) throw new IllegalArgumentException("Invalid demo deposit");
		db.book("demo-" + UUID.randomUUID(), new Database.Booking(user, ticker, value));
		reserves += value;
	}

	public void withdraw(String user, String address, String amount, int fee) throws Exception {
		if(!address.equalsIgnoreCase("DEMO")) throw new IllegalArgumentException("Use DEMO as the simulated destination.");
		long balance = getBalance(user);
		long value = amount == null ? balance : parse(amount);
		if(value > balance || value > reserves) throw new IllegalArgumentException("Insufficient demo funds");
		if(value <= 0 || fee < 0 || fee >= 1000) throw new IllegalArgumentException("Invalid amount or fee");
		long network = parse("0.01");
		long admin = value / 1000 * fee + value % 1000 * fee / 1000;
		long net = value - admin - (this == signa ? network : 0);
		if(net <= 0) throw new IllegalArgumentException("Amount too small for demo fees");
		var bookings = new java.util.ArrayList<Database.Booking>();
		bookings.add(new Database.Booking(user, ticker, -value));
		if(admin > 0) bookings.add(new Database.Booking("9", ticker, admin));
		if(this != signa) {
			if(signa.getBalance(user) < network || signa.reserves < network)
				throw new IllegalArgumentException("Für die Netzwerkgebühr fehlen 0.01 SIGNA.");
			bookings.add(new Database.Booking(user, signa.ticker, -network));
		}
		db.book("demo-" + UUID.randomUUID(), bookings.toArray(Database.Booking[]::new));
		reserves -= net;
		signa.reserves -= network;
		notice.accept("Simulierte Auszahlung an DEMO: " + format(net) + " " + getTickerDisplay()
				+ " · Gebühren " + format(admin) + " " + getTickerDisplay() + " + 0.01 SIGNA");
	}
}
