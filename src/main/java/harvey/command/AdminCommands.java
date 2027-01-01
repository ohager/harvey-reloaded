package harvey.command;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

import harvey.Chain;
import harvey.Message;
import harvey.chain.SignumChain;
import harvey.command.Command.Action;
import harvey.command.Command.Help;
import harvey.service.AdminService;
import harvey.service.AdminService.UserBalance;
import harvey.service.WalletService;

/** Commands for the operator, {@link Commands} refuses them for everybody else. */
public class AdminCommands {

	private final AdminService admin;
	private final WalletService wallet;
	private final Function<String, String> userNames;

	private AdminCommands(AdminService admin, WalletService wallet, Function<String, String> userNames) {
		this.admin = admin;
		this.wallet = wallet;
		this.userNames = userNames;
	}

	/** @param userNames finds the name for an ID */
	public static List<Command> create(AdminService admin, WalletService wallet, Runnable shutdown,
			Function<String, String> userNames) {
		AdminCommands commands = new AdminCommands(admin, wallet, userNames);
		return List.of(
				create("!shutdown", "shuts down the bot", (request, reply) -> {
					reply.here(Message.text(request.mention() + " shutting down sir"));
					shutdown.run();
				}, "shutdown"),
				create("!dump", "dumps the current database and attach as a message",
						(request, reply) -> reply.file(admin.dump()), "dump"),
				create("!total", "shows the users total balance", (request, reply) -> reply.here(commands.show(
						"Total balance of all users", admin.getTotals(), "Use !excess to check the bot wallet excess balances.")), "total"),
				create("!userbal ID", "shows the balance for the given user id of every chain", commands::showUser, "userbal"),
				create("!topusers TICKER [N]", "shows the balance for top 10 (or the given N) accounts of every chain",
						commands::showTopUsers, "topusers"),
				create("!height", "shows the block height for all chains", commands::showHeight, "height"),
				create("!excess", "shows the bot wallet excess balance", (request, reply) -> reply.here(commands.show(
						"Bot wallet excess (profit) balance", admin.getExcess(), "Use !total to check the users total balances.")), "excess"),
				create("!excessfix", "fixes any occasional excess using the bot account", (request, reply) -> reply.here(commands.show(
						"All wallet balances fixed with the following transfer", admin.fixExcess(request.operationId("fix")),
						"Use !bot !balance to check the bot balances.")), "excessfix"),
				create("!give USER DELTA TICKER", "changes the balance for the given user by the given delta (long format)",
						commands::give, "give"));
	}

	private static Command create(String syntax, String text, Action action, String name) {
		return Command.forAdmin(new Help(syntax, text), action, name);
	}

	private Message show(String title, Map<Chain, Long> amounts, String footer) {
		Message message = Message.of(title, null);
		for (Map.Entry<Chain, Long> entry : amounts.entrySet())
			message = message.withField(entry.getKey().getTicker(), entry.getKey().format(entry.getValue()), false);
		return message.withFooter(footer);
	}

	private void give(Request request, Reply reply) throws Exception {
		List<String> args = request.args();
		if(args.size() != 3)
			return;
		Chain chain = WalletCommands.findChain(args.get(2), wallet, request, reply);
		if(chain == null)
			return;
		boolean isDone = admin.give(args.get(0), chain, chain.parse(args.get(1)), request.operationId("give"));
		reply.here(Message.text(isDone ? "give request processed"
				: chain.getTicker() + " can only be earned with `!honour`. To correct a mistake, you can only take some with a negative amount."));
	}

	private void showUser(Request request, Reply reply) throws Exception {
		if(request.args().size() != 1)
			return;
		String user = request.args().get(0);
		Message message = Message.of("Balances for user ID: " + user, null);
		for (UserBalance balance : admin.getUserBalances(user))
			message = message.withField(balance.chain().getTickerDisplay(), balance.chain().format(balance.balance()) + "; "
					+ balance.chain().format(balance.fromHistory()), false);
		reply.here(message.withFooter("Balance in the database and balance from the transaction history."));
	}

	private void showTopUsers(Request request, Reply reply) throws Exception {
		List<String> args = request.args();
		String ticker = SignumChain.toTicker(args.isEmpty() ? SignumChain.TICKER_SIGNUM : args.get(0));
		int count = args.size() > 1 ? Integer.parseInt(args.get(1)) : 10;
		reply.typing();
		Chain chain = wallet.findChain(ticker);
		Message message = Message.of("Top balances " + ticker, null);
		for (Map.Entry<String, Long> entry : admin.getTopUsers(ticker, count).entrySet())
			message = message.withField(chain != null ? chain.getTickerDisplay() : ticker, entry.getKey() + " "
					+ userNames.apply(entry.getKey()) + " "
					+ (chain != null ? chain.format(entry.getValue()) : String.valueOf(entry.getValue())), false);
		reply.here(message);
	}

	private void showHeight(Request request, Reply reply) {
		Message message = Message.of("Block height", null);
		for (Chain chain : wallet.getChains())
			message = message.withField(chain.getTicker(), chain.getHeight() + ", bal: " + chain.format(chain.getWalletBalance()), false);
		reply.here(message.withFooter("Use !total to check the bot wallet excess balances."));
	}
}
