package harvey.command;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import harvey.AskLimit;
import harvey.Chain;
import harvey.Faq;
import harvey.Jokes;
import harvey.Message;
import harvey.chain.StakingInfo;
import harvey.chain.SwapInfo;
import harvey.command.Command.Help;
import harvey.service.WalletService;

/** Commands that only show something, and nothing about the user. */
public class InfoCommands {

	private static final Logger log = LoggerFactory.getLogger(InfoCommands.class);

	/**
	 * @param rater understands free questions, null if it is not configured
	 * @param writer writes the answers, null if it is not configured
	 */
	public static List<Command> create(PlatformInfo platform, WalletService wallet, SwapInfo swap, StakingInfo staking,
			Faq faq, Faq.Rater rater, Faq.Writer writer, AskLimit askLimit, Jokes jokes) {
		List<Command> commands = new ArrayList<>(List.of(
				Command.forEveryone(new Help("!ask [QUESTION]", "anything about Signum and me, in your own words"),
						(request, reply) -> ask(request, reply, faq, rater, writer, askLimit), "ask"),
				Command.forEveryone(new Help("!swap", "token prices, and where to swap"),
						(request, reply) -> show(request, reply, "📈 Token prices", swap::answer), "swap"),
				Command.forEveryone(new Help("!staking [AMOUNT] [TICKER]", "what staking brings"),
						(request, reply) -> show(request, reply, "🌾 Staking", staking::answer), "staking"),
				Command.forEveryone(new Help("!fees", "what a withdrawal costs"),
						(request, reply) -> showFees(request, reply, wallet), "fees"),
				Command.forEveryone(new Help("!terms", "my terms and conditions"),
						(request, reply) -> reply.here(getTerms(platform, rater != null)), "terms")));
		commands.addAll(1, jokeCommands(jokes));
		if(platform.inviteLink() != null)
			commands.add(Command.forEveryone(new Help("!invite", "get me on your own server"),
					(request, reply) -> reply.here(Message.of("👋 Invite me to your server",
							"[Click or tap here](" + platform.inviteLink() + "). If that doesn't work, please try this instead: "
							+ platform.inviteLink()).withFooter("You need to be a server administrator to add me.")), "invite"));
		return commands;
	}

	public static List<Command> jokeCommands(Jokes jokes) {
		return List.of(
				Command.forEveryone(new Help("!joke [LANGUAGE] [TOPIC]", "reply with `!joke auto`, see `!joke help` for topics"),
						(request, reply) -> reply.here(Message.text(jokes.choose(request.room(), request.args(), request.replyText()))),
						"joke"),
				Command.forEveryone(new Help("!roastme [LANGUAGE]", "a roast addressed to you, visible in this chat"),
						(request, reply) -> reply.here(Message.text(jokes.roastMe(request.room(), request.args(), request.mention()))), "roastme"));
	}

	/** @param answer gets the command split at spaces, like !swap 10 TRT */
	private static void show(Request request, Reply reply, String title, Function<String[], String> answer) {
		List<String> words = new ArrayList<>(List.of("!" + request.command()));
		words.addAll(request.args());
		reply.here(Message.of(title, answer.apply(words.toArray(new String[0]))));
	}

	private static void showFees(Request request, Reply reply, WalletService wallet) {
		StringBuilder text = new StringBuilder("• **Tips and deposits:** free\n• **Withdrawals:** " + wallet.getWithdrawFeePercent()
				+ "% withdrawal fee, plus the network fee\n\n**Network fee for each coin**");
		for (Chain chain : wallet.getChains())
			text.append("\n• **").append(chain.getTickerDisplay()).append(":** ").append(chain.getFeeText());
		reply.here(Message.of("🧾 Fees", text.toString()));
	}

	private static Message getTerms(PlatformInfo platform, boolean usesAi) {
		return Message.of("📜 My terms and conditions",
				"Everything I do is **for fun only**.\n\n"
				+ "• **Small amounts:** your balance is for sending and receiving tips, not for storing coins\n"
				+ "• **Final:** nothing can be reverted\n"
				+ "• **Extra safe:** consider Two-Factor authentication for your " + platform.name() + " account\n"
				+ (usesAi ? "• **Privacy:** your questions to `!ask` are sent to Cloudflare to find and write the answer, and the reason of an honour to celebrate it, without your name\n" : "")
				+ "• **Activity:** I count your messages for `!honour`, but never store what you write. The reason of an honour is stored\n"
				+ "\n⚠️ **Beware of impersonators asking for a deposit.** I never send you a deposit message if you don't ask."
				+ " Always check my name (" + platform.botName() + ") and my BOT badge.")
				.withFooter("Only keep a balance here that will not hurt you if there is a hack or any other catastrophic event."
						+ " I might not be able to refund you if something goes terribly wrong.");
	}

	private static void ask(Request request, Reply reply, Faq faq, Faq.Rater rater, Faq.Writer writer, AskLimit askLimit) {
		String question = Faq.withoutMentions(request.rawText()).trim();
		AskLimit.Result limit = rater != null && faq.isFreeQuestion(question)
				? askLimit.use(request.user()) : new AskLimit.Result(false, null);
		if(limit.allowed())
			reply.typing();
		faq.reply(question, limit.allowed() ? rater : null, writer).thenAccept(answer -> {
			if(!question.isEmpty() && answer.topic() == null)
				log.info("no clear FAQ answer for: {}", question.replaceAll("\\s+", " "));
			Message message = Message.of(answer.title(), answer.text());
			if(limit.note() != null)
				message = message.withField("⏳ Daily limit", limit.note(), false);
			if(answer.generated())
				message = message.withFooter("Written by AI, the original is in !ask " + answer.topic());
			reply.here(message);
		}).exceptionally(e -> {
			log.error("!ask failed", e);
			return null;
		});
	}
}
