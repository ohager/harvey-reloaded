package harvey.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Random;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import harvey.AskLimit;
import harvey.Database;
import harvey.FakeChain;
import harvey.Faq;
import harvey.Jokes;
import harvey.Message;
import harvey.chain.StakingInfo;
import harvey.chain.SwapInfo;
import harvey.service.WalletService;

class InfoCommandsTest {

	private static final Map<String, String> VALUES = Map.of("mindeposit", "5", "confirmations", "4", "minutes", "16",
			"withdrawfee", "0.5", "admin", "<@1>");

	@TempDir
	Path dir;

	private final FakeReply reply = new FakeReply();
	private WalletService wallet;
	private Faq faq;
	private String rated;

	@BeforeEach
	void open() throws Exception {
		Database db = new Database(dir.toString());
		wallet = new WalletService(db, Map.of("TRT", new FakeChain(db, "TRT")), 5);
		faq = Faq.load(null, VALUES);
	}

	private Commands create(String inviteLink, Faq.Rater rater, int questions) {
		PlatformInfo platform = new PlatformInfo("Discord", "Harvey#1234", inviteLink, false, "hint");
		Properties conf = new Properties();
		return new Commands(InfoCommands.create(platform, wallet, new SwapInfo(conf), new StakingInfo(conf), faq, rater, null,
				new AskLimit(questions, () -> Instant.EPOCH), new Jokes(new Random(1))));
	}

	private Message ask(Commands commands, String text) throws Exception {
		reply.here.clear();
		assertTrue(commands.handle(FakeReply.request(text), reply), text);
		return reply.here.get(0);
	}

	private CompletableFuture<Faq.Rating> rate(String question, Map<String, String> topics) {
		rated = question;
		return CompletableFuture.completedFuture(new Faq.Rating(Map.of("tip", 1.0), "en"));
	}

	@Test
	void showsTheFeesOfEachCoin() throws Exception {
		Message fees = ask(create(null, null, 5), "fees");
		assertTrue(fees.text().contains("0.5% withdrawal fee"), fees.text());
		assertTrue(fees.text().contains("\n• **TRT:** 0.01 TRT"), fees.text());
	}

	@Test
	void showsTheTermsOfThePlatform() throws Exception {
		String terms = ask(create(null, null, 5), "terms").text();
		assertTrue(terms.contains("(Harvey#1234)") && terms.contains("your Discord account"), terms);
		assertFalse(terms.contains("Cloudflare"));
		assertTrue(terms.contains("I count your messages for `!honour`, but never store what you write"), terms);
		assertTrue(ask(create(null, this::rate, 5), "terms").text().contains("Cloudflare"));
	}

	@Test
	void invitesOnlyWithALink() throws Exception {
		assertFalse(create(null, null, 5).getNames().contains("invite"));
		assertTrue(ask(create("https://x.io/i", null, 5), "invite").text().contains("https://x.io/i"));
	}

	@Test
	void tellsJokes() throws Exception {
		Commands commands = create(null, null, 5);
		// the same random numbers draw the same jokes
		Jokes expected = new Jokes(new Random(1));
		assertEquals(Message.text(expected.tell("en")), ask(commands, "joke"));
		assertEquals(Message.text(expected.tell("de")), ask(commands, "joke de"));
		assertEquals(Message.text(expected.tell("en")), ask(commands, "joke klingon"));
	}

	@Test
	void needNoAccount() {
		Commands commands = create("https://x.io/i", null, 5);
		for (String name : commands.getNames())
			assertFalse(commands.needsAccount(name), name);
	}

	@Test
	void theHelpFitsIntoDiscord() throws Exception {
		Message help = ask(create("https://x.io/i", null, 5), "help here");
		for (Message.Field field : help.fields())
			assertTrue(field.text().length() <= 1024, field.name());
	}

	@Test
	void answersQuestions() throws Exception {
		Commands commands = create(null, this::rate, 5);
		Message answer = ask(commands, "ask how do i tip <@111> please");
		assertEquals(faq.reply("tip", null, null).join().text(), answer.text());
		assertEquals("💸 How do I tip someone?", answer.title());
		assertEquals("how do i tip someone please", rated);
	}

	@Test
	void usesTheLocalSearchAboveTheLimit() throws Exception {
		Commands commands = create(null, this::rate, 1);
		ask(commands, "ask how do i tip");
		rated = null;
		Message answer = ask(commands, "ask how do i tip");
		assertEquals(null, rated);
		assertEquals("⏳ Daily limit", answer.fields().get(0).name());
	}
}
