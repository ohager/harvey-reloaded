package harvey.telegram;

import java.time.Instant;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.function.BiConsumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import harvey.Database;
import harvey.Messenger;
import harvey.command.ButtonBoard;
import harvey.command.Commands;
import harvey.command.DropBoard;
import harvey.command.Drops;
import harvey.command.Honours;
import harvey.command.PlatformInfo;
import harvey.service.HonourService;
import harvey.service.Members;

/** Harvey on Telegram. */
public class TelegramBot {

	/** Written with a slash in messages. All others, like !rain, are only on Discord */
	private static final Set<String> COMMANDS = Set.of("deposit", "bal", "balance", "tip", "drop", "withdraw", "ask", "joke", "roastme", "history",
			"swap", "staking", "fees", "terms", "help", "honour", "honor");

	private static final Logger log = LoggerFactory.getLogger(TelegramBot.class);

	private final Database db;
	private final String username;
	private final TelegramClient client;
	private final TelegramMessenger messenger;
	private final TelegramButtonBoard buttonBoard;
	private final String botId;
	private volatile TelegramPolling polling;

	private TelegramBot(String username, String token, Database db) {
		this.db = db;
		this.username = username;
		// a token is like ID:SECRET
		botId = token.split(":")[0];
		client = new TelegramClient(username, token);
		TelegramMarkup markup = new TelegramMarkup(COMMANDS, this::findName);
		ScheduledExecutorService sender = Executors.newSingleThreadScheduledExecutor(work -> {
			Thread thread = new Thread(work, "Telegram sender");
			thread.setDaemon(true);
			return thread;
		});
		messenger = new TelegramMessenger(client, markup, sender);
		buttonBoard = new TelegramButtonBoard(messenger, client, markup, sender);
	}

	/** @return null if Telegram is not set up */
	public static TelegramBot create(Properties conf, Database db) {
		String token = conf.getProperty("t.token", "").trim();
		if(token.isEmpty())
			return null;
		String username = conf.getProperty("t.username", "").trim().replaceFirst("^@", "");
		if(username.isEmpty())
			throw new IllegalArgumentException("t.username is needed for t.token");
		return new TelegramBot(username, token, db);
	}

	private String findName(String user) {
		try {
			return db.getTelegramName(user);
		}
		catch (Exception e) {
			log.warn("could not read the name of {}: {}", user, e.getMessage());
			return null;
		}
	}

	public Messenger getMessenger() {
		return messenger;
	}

	public DropBoard getDropBoard() {
		return new TelegramDropBoard(buttonBoard);
	}

	public ButtonBoard getButtonBoard() {
		return buttonBoard;
	}

	public Members getMembers() {
		return new TelegramMembers(client, Long.parseLong(botId), AccountAge.load());
	}

	public PlatformInfo getInfo() {
		return new PlatformInfo("Telegram", "@" + username, null, true,
				"Please [open our private chat](https://t.me/" + username + "?start=hi), press Start and try again.");
	}

	/**
	 * Starts to listen in the background, and tries again if Telegram is not available.
	 *
	 * @param errors is told where something unexpected happened
	 */
	public void start(Commands commands, Drops drops, Honours honours, HonourService honourService,
			BiConsumer<String, Exception> errors) {
		TelegramUpdates updates = new TelegramUpdates(db, client, messenger, commands, drops, honours, honourService,
				new TipReceivers(db, client::getUsername), username, botId, errors, Instant::now);
		polling = new TelegramPolling(client::getUpdates, updates::handle, Instant::now);
		new Thread(polling, "Telegram updates").start();
		log.info("listening on Telegram as @{}", username);
	}

	/** @return null if all is fine */
	public String findConnectionProblem() {
		return polling == null ? "The Telegram bot was not started." : polling.findProblem();
	}
}
