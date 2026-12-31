package harvey;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import harvey.chain.DemoPools;
import harvey.command.*;
import harvey.service.*;

/** One tab, one isolated H2 memory database. Only generated IDs enter the JDBC URL. */
final class DemoSession implements DropBoard, Reply, AutoCloseable {
	static final Map<String,String> USERS = Map.of("Mia","1", "Luca","2", "Alex","3", "Admin","4", "Harvey","9", "Gast","5");
	private final String path = "mem:sim" + UUID.randomUUID();
	private final Database db;
	final Jokes jokes;
	final Commands telegram, discord;
	final Drops drops;
	final TippingService tipping;
	final Faq faq;
	final Map<String,DemoChain> coins = new LinkedHashMap<>();
	final List<String> output = new ArrayList<>();
	final List<String> privateOutput = new ArrayList<>();
	final Map<String,Command> restricted = new HashMap<>();
	record Card(String id, String text, long expires, boolean open) {}
	final Map<String,Card> updates = new LinkedHashMap<>();
	final Deque<String> activity = new ArrayDeque<>(List.of("3", "2"));
	boolean stopped;
	long offset, sequence;
	String dropId, archive;

	DemoSession(Jokes jokes) throws Exception {
		this.jokes = jokes;
		db = new Database(path);
		try {
			for(String ticker : List.of("SIGNUM", "TRT")) {
				var coin = new DemoChain(db, ticker, privateOutput::add, coins.get("SIGNA"));
				coins.put(coin.getTickerDisplay(), coin);
				for(String id : List.of("1","2","3","4","9","t.1","t.2","t.3"))
					coin.deposit(id, ticker.equals("SIGNUM") ? "1000" : "2000");
			}
			var chains = new LinkedHashMap<String,Chain>();
			coins.values().forEach(c -> chains.put(c.getTicker(), c));
			var wallet = new WalletService(db, chains, 5);
			var signa = coins.get("SIGNA");
			tipping = new TippingService(db, signa, "9", signa.parse("1"));
			drops = new Drops(tipping, wallet, this::now);
			drops.addBoard("", this);
			faq = Faq.load(null, Map.of("mindeposit","5","confirmations","1","minutes","4","withdrawfee","0.5","admin","@Admin"));
			telegram = register(true, wallet);
			discord = register(false, wallet);
		} catch(Exception e) {
			close();
			throw e;
		}
	}

	long now() { return System.currentTimeMillis() + offset; }

	private Commands register(boolean tg, WalletService wallet) {
		var platform = tg ? new PlatformInfo("Telegram", "HarveyBot", null, true, "Use /start")
				: new PlatformInfo("Discord", "Harvey", "https://example.invalid/demo", false, "Enable direct messages");
		var all = new ArrayList<>(WalletCommands.create(platform, wallet));
		all.addAll(TippingCommands.create(tipping, wallet, drops,
				tg ? null : (room, count) -> activity.stream().limit(count).toList(), this::now));
		var info = InfoCommands.create(platform, wallet, DemoPools.swap(), DemoPools.staking(), faq, null, null, null, jokes);
		for(Command command : info)
			if(command.needsAccount()) throw new IllegalStateException("Unexpected account requirement " + command.names());
		all.addAll(info);
		if(!tg) {
			var admin = new AdminService(db, wallet, "9", Path.of(".")) {
				// H2 BACKUP TO requires disk storage. Stream only this memory database instead.
				@Override public Path dump() { return Path.of("demo.sql.zip"); }
			};
			all.addAll(AdminCommands.create(admin, wallet, () -> stopped = true, DemoSession::displayName));
		}
		for(var command : all)
			if(command.isAdminOnly()) for(String name : command.names()) restricted.put(name, command);
		return new Commands(all);
	}

	static String displayName(String id) {
		for(var user : USERS.entrySet())
			if(id.equals(user.getValue()) || id.equals("t." + user.getValue())) return user.getKey();
		return id;
	}

	void begin() {
		output.clear();
		privateOutput.clear();
		updates.clear();
		archive = null;
		dropId = null;
		drops.closeExpired();
	}

	public CompletableFuture<String> show(Drop drop, Message message) {
		dropId = drop.id();
		update(drop, message);
		return CompletableFuture.completedFuture(drop.id());
	}

	public void update(Drop drop, Message message) {
		var lines = new ArrayList<String>();
		append(message, lines);
		boolean tg = drop.channel().startsWith("/");
		String text = Simulator.format(String.join("\n", lines), tg, tg ? telegram : discord);
		updates.put(drop.id(), new Card(drop.id(), text, drop.expires(), drop.isOpen()));
	}

	record Balance(String user, String signa, String trt) {}

	List<Balance> balances(boolean tg) throws Exception {
		var rows = new ArrayList<Balance>();
		for(String user : List.of("Mia", "Luca", "Alex", "Gast", "Admin", "Harvey")) {
			if(tg && (user.equals("Admin") || user.equals("Harvey"))) continue;
			String id = (tg ? "t." : "") + USERS.get(user);
			rows.add(new Balance(user, balance(id, coins.get("SIGNA")), balance(id, coins.get("TRT"))));
		}
		return rows;
	}

	private String balance(String id, DemoChain coin) throws Exception {
		return db.hasRecord(id, coin.getTicker()) ? coin.format(coin.getBalance(id)) : "0";
	}

	public void here(Message message) { append(message, output); }

	private static void append(Message message, List<String> output) {
		if(message.title() != null) output.add(message.title());
		if(message.text() != null) output.add(message.text());
		for(var field : message.fields()) output.add(field.name() + "\n" + field.text());
		if(message.footer() != null) output.add(message.footer());
	}

	public CompletableFuture<Boolean> privately(Message message) {
		append(message, privateOutput);
		return CompletableFuture.completedFuture(true);
	}
	public void typing() {}

	private java.sql.Connection connection() throws Exception {
		return DriverManager.getConnection("jdbc:h2:" + path + "/db", "bot", "");
	}

	public void file(Path ignored) {
		var bytes = new ByteArrayOutputStream();
		try(var zip = new ZipOutputStream(bytes); var conn = connection(); var stmt = conn.createStatement();
				var rows = stmt.executeQuery("SCRIPT NOPASSWORDS")) {
			zip.putNextEntry(new ZipEntry("demo.sql"));
			while(rows.next()) zip.write((rows.getString(1) + "\n").getBytes(StandardCharsets.UTF_8));
		} catch(Exception e) { throw new IllegalStateException(e); }
		archive = Base64.getEncoder().encodeToString(bytes.toByteArray());
		output.add("Demo-Datenbank · SQL-Export als ZIP");
	}

	public void close() throws Exception {
		try(var conn = connection(); var stmt = conn.createStatement()) { stmt.execute("SHUTDOWN"); }
	}
}
