package harvey;

import java.io.FileInputStream;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import harvey.chain.SignumChain;
import harvey.chain.SignumTestnetChain;
import harvey.chain.StakingInfo;
import harvey.chain.SwapInfo;
import harvey.command.AdminCommands;
import harvey.command.Command;
import harvey.command.Commands;
import harvey.command.Drops;
import harvey.command.HonourCommands;
import harvey.command.Honours;
import harvey.command.InfoCommands;
import harvey.command.PlatformInfo;
import harvey.command.TippingCommands;
import harvey.command.WalletCommands;
import harvey.discord.DiscordBot;
import harvey.discord.DiscordButtonBoard;
import harvey.discord.DiscordDropBoard;
import harvey.discord.DiscordMembers;
import harvey.discord.DiscordMessenger;
import harvey.service.AdminService;
import harvey.service.HonourRules;
import harvey.service.HonourService;
import harvey.service.TippingService;
import harvey.service.WalletService;
import harvey.telegram.TelegramBot;
import net.dv8tion.jda.api.JDA;

/** Reads the settings, connects everything and starts it. */
public class Main {

	public static final String CONFIG_FILE = "config.properties";

	private static final Logger log = LoggerFactory.getLogger(Main.class);
	/** What fits into a Discord message */
	private static final int MAX_TRACE = 1800;

	public static void main(String[] args) {
		try {
			start();
		}
		catch (Throwable e) {
			// other threads may already run and would keep a half started bot alive
			e.printStackTrace();
			System.exit(1);
		}
	}

	private static void start() throws Exception {
		// Make sure we will use EN
		Locale.setDefault(Locale.ENGLISH);

		Properties conf = new Properties();
		try (FileInputStream input = new FileInputStream(CONFIG_FILE)) {
			conf.load(input);
		}
		String admin = conf.getProperty("admin");
		Path databaseFolder = Path.of(conf.getProperty("dbpath", "db"));
		int withdrawFee = Integer.parseInt(conf.getProperty("withdrawFee", "5"));

		Monitor monitor = Monitor.create(conf);
		Database db = new Database(databaseFolder.toString());

		// needed by the chains, which start to listen at once
		DiscordBot discord = new DiscordBot(conf.getProperty("token"), admin, conf.getProperty("mainServer"));
		JDA jda = discord.getJda();
		TelegramBot telegram = TelegramBot.create(conf, db);
		Messenger messenger = new MessageRouter(new DiscordMessenger(jda), telegram == null ? null : telegram.getMessenger());
		String discordId = jda.getSelfUser().getId();
		String botId = getBotId(conf, () -> discordId);

		Map<String, Chain> chains = new LinkedHashMap<>();
		SignumChain signum = new SignumChain(conf, db, messenger, botId, monitor::addNotice);
		chains.put(signum.getTicker(), signum);
		for (Chain token : signum.getTokenChains())
			chains.put(token.getTicker(), token);
		List<Chain> signumChains = new ArrayList<>(chains.values());
		SignumTestnetChain testnet = new SignumTestnetChain(signum, conf, db, messenger, botId);
		chains.put(testnet.getTicker(), testnet);
		log.info("List of coins: {}", chains.keySet());

		WalletService wallet = new WalletService(db, chains, withdrawFee);
		// welcome tips and the excess belong to the account that !bot uses, only the fees may go to another one
		TippingService tipping = new TippingService(db, signum, discordId, Long.parseLong(conf.getProperty("welcomeTip", "0")));
		AdminService adminService = new AdminService(db, wallet, discordId, databaseFolder);
		Drops drops = new Drops(tipping, wallet, System::currentTimeMillis);
		DiscordButtonBoard discordBoard = new DiscordButtonBoard(jda);
		drops.addBoard("", new DiscordDropBoard(discordBoard));
		if(telegram != null)
			drops.addBoard("t:", telegram.getDropBoard());

		TextModel textModel = TextModel.create(conf);
		HonourRules honourRules = HonourRules.read(conf);
		Chain honourToken = chains.get(honourRules.ticker());
		if(honourToken == null)
			log.warn("{} is not in SIGNUM.tokens, !honour works without a token", honourRules.ticker());
		else {
			tipping.setEarnedOnly(honourToken.getTicker());
			adminService.setEarnedOnly(honourToken.getTicker());
		}
		// the tokens are paid by the same account as the welcome tips
		HonourService honourService = new HonourService(db, honourRules, honourToken, discordId, monitor::addNotice);
		honourService.addMembers("", new DiscordMembers(jda));
		String honourRole = conf.getProperty("honour.role", "").trim();
		Honours honours = new Honours(honourService, honourRules, System::currentTimeMillis,
				honour -> discord.giveRole(honour, honourRole, monitor::addNotice),
				new HonourText(textModel == null ? null : textModel::writeHonour)::write);
		honours.addBoard("", discordBoard);
		if(telegram != null) {
			honourService.addMembers("t.", telegram.getMembers());
			honours.addBoard("t:", telegram.getButtonBoard());
		}

		BiConsumer<String, Exception> errors = (where, e) -> reportError(where, e, monitor, messenger, admin);

		SwapInfo swapInfo = new SwapInfo(conf);
		StakingInfo stakingInfo = new StakingInfo(conf);
		Clef clef = Clef.create(conf);
		AskLimit askLimit = new AskLimit(Integer.parseInt(conf.getProperty("ai.maxPerUser", "20").trim()), Instant::now);
		Jokes jokes = new Jokes(new SecureRandom());

		PlatformInfo platform = new PlatformInfo("Discord", jda.getSelfUser().getName() + "#" + jda.getSelfUser().getDiscriminator(),
				conf.getProperty("inviteLink"), false, "Please allow direct messages from members of this server, then try again.");
		List<Command> commands = new ArrayList<>(WalletCommands.create(platform, wallet));
		commands.addAll(TippingCommands.create(tipping, wallet, drops, discord, System::currentTimeMillis));
		commands.addAll(InfoCommands.create(platform, wallet, swapInfo, stakingInfo, loadFaq(conf, withdrawFee, "<@" + admin + ">"),
				clef, textModel, askLimit, jokes));
		commands.addAll(HonourCommands.create(honours, honourService, honourRules));
		commands.addAll(AdminCommands.create(adminService, wallet, () -> System.exit(0), discord::getUserName));
		discord.start(new Commands(commands), drops, honours, honourService, tipping, wallet, errors);

		HealthChecks.addTo(monitor, conf, db, jda, signum, signumChains);
		if(telegram != null) {
			PlatformInfo telegramInfo = telegram.getInfo();
			List<Command> telegramCommands = new ArrayList<>(WalletCommands.create(telegramInfo, wallet));
			telegramCommands.addAll(TippingCommands.create(tipping, wallet, drops, null, System::currentTimeMillis));
			String telegramAdmin = conf.getProperty("t.admin", "").trim();
			telegramCommands.addAll(InfoCommands.create(telegramInfo, wallet, swapInfo, stakingInfo,
					loadFaq(conf, withdrawFee, telegramAdmin.isEmpty() ? "the operator of this bot" : telegramAdmin),
					clef, textModel, askLimit, jokes));
			telegramCommands.addAll(HonourCommands.create(honours, honourService, honourRules));
			telegram.start(new Commands(telegramCommands), drops, honours, honourService, errors);
			monitor.addCheck("Telegram connection", 10, telegram::findConnectionProblem);
		}
		monitor.start();

		// also returns the rest of drops that expired while the bot was down
		Executors.newSingleThreadScheduledExecutor().scheduleWithFixedDelay(() -> {
			drops.closeExpired();
			honours.endExpired();
		}, 1, 1, TimeUnit.MINUTES);
		// on its own, because it waits for the node
		Executors.newSingleThreadScheduledExecutor().scheduleWithFixedDelay(honourService::refill, 0, 1, TimeUnit.MINUTES);
		monitor.reportStart(db);
		// deploy/harvey.sh waits for this line
		log.info("Harvey {} is running", Main.class.getPackage().getImplementationVersion());
	}

	/** @param admin how users can contact the operator */
	private static Faq loadFaq(Properties conf, int withdrawFee, String admin) throws Exception {
		int confirmations = Integer.parseInt(SignumChain.getSetting(conf, "nconfs", "1"));
		return Faq.load(conf.getProperty("faq.file"), Map.of(
				"mindeposit", SignumChain.getSetting(conf, "mindeposit", "5"),
				"confirmations", String.valueOf(confirmations),
				// there is a block every 4 minutes
				"minutes", String.valueOf(4 * confirmations),
				"withdrawfee", String.valueOf(withdrawFee / 10f),
				"admin", admin));
	}

	/** @return the account that gets the fees */
	static String getBotId(Properties conf, Supplier<String> discordId) {
		String botId = conf.getProperty("botId");
		return botId == null || botId.isEmpty() ? discordId.get() : botId;
	}

	private static void reportError(String where, Exception e, Monitor monitor, Messenger messenger, String admin) {
		log.error("{} failed", where, e);
		monitor.reportError(where, e);
		String trace = Monitor.stackTrace(e);
		messenger.send(admin, Message.text("```" + trace.substring(0, Math.min(MAX_TRACE, trace.length())) + "```"));
	}
}
