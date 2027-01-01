package harvey.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import harvey.Chain;
import harvey.Database;
import harvey.FakeChain;
import harvey.Honour;
import harvey.Message;
import harvey.service.HonourRules;
import harvey.service.HonourService;

class HonoursTest {

	private static final long DAY = HonourService.DAY_MILLIS;
	private static final long START = 1000 * DAY;
	private static final HonourRules RULES = new HonourRules("HONOUR", Set.of("8"), 3, 3, 30, 14, 5, 365);

	static class Board implements ButtonBoard {
		CompletableFuture<String> shown = CompletableFuture.completedFuture("m1");
		final List<ButtonPost> posts = new ArrayList<>();
		final List<Message> messages = new ArrayList<>();

		@Override
		public CompletableFuture<String> show(ButtonPost post, Message message) {
			posts.add(post);
			messages.add(message);
			return shown;
		}

		@Override
		public void update(ButtonPost post, Message message) {
			posts.add(post);
			messages.add(message);
		}

		final List<String> celebrated = new ArrayList<>();
		Message celebration;
		RuntimeException problem;

		@Override
		public void celebrate(ButtonPost post, String user, Message message, byte[] gif) {
			celebrated.add(post.id() + " " + post.channel() + " " + user + " " + new String(gif, 0, 3));
			celebration = message;
			if(problem != null)
				throw problem;
		}

		ButtonPost lastPost() {
			return posts.get(posts.size() - 1);
		}

		Message last() {
			return messages.get(messages.size() - 1);
		}
	}

	@TempDir
	Path dir;

	private final Board discord = new Board();
	private final Board telegram = new Board();
	private final List<Honour> confirmed = new ArrayList<>();
	private CompletableFuture<String> honourText = CompletableFuture.completedFuture("You **rock**, <@5>!");
	private long now = START;
	private Database db;
	private HonourService service;
	private Honours honours;

	@BeforeEach
	void open() throws Exception {
		db = new Database(dir.toString());
		db.changeBalance("bot", "HONOUR", 10);
		create(new FakeChain(db, "HONOUR"));
		for (String user : new String[] { "1", "3", "4", "5", "6" })
			addMember(user, 14, 5);
	}

	private void create(Chain token) {
		service = new HonourService(db, RULES, token, "bot", text -> {
		});
		service.addMembers("", new FakeMembers());
		honours = new Honours(service, RULES, () -> now, honour -> {
			confirmed.add(honour);
			throw new IllegalStateException("no role");
		}, reason -> honourText);
		honours.addBoard("", discord);
		honours.addBoard("t:", telegram);
	}

	private void addMember(String user, int days, int messages) {
		service.seen(user, "8", false, START - days * DAY);
		for (int i = messages; i > 0; i--)
			service.seen(user, "8", true, START - i * 60_000);
	}

	private void start(String id, String receiver) throws Exception {
		assertEquals(HonourService.Status.DONE,
				honours.start(id, "op:" + id, "8", "9", "1", receiver, "for the great guide").status());
	}

	@Test
	void showsTheHonourWithAButton() throws Exception {
		start("77", "2");
		assertEquals(new ButtonPost("77", "9", null, 0, true, "👏 I agree", "honour:77"), discord.lastPost());
		assertEquals("🏆 Honour for someone great!", discord.last().title());
		assertEquals("<@1> honours <@2>: \"for the great guide\"\n\n0 of 3, ends <t:" + (START + 3 * DAY) / 1000 + ":R>",
				discord.last().text());
		assertEquals("m1", service.get("77").message());
	}

	@Test
	void answersEachClick() throws Exception {
		start("77", "2");
		assertEquals("Thanks! 1 of 3.", honours.click("77", "3", "m1"));
		assertEquals("You already confirmed this.", honours.click("77", "3", "m1"));
		for (String involved : new String[] { "1", "2" })
			assertEquals("This one is about you, or from you. Let the others decide.", honours.click("77", involved, "m1"));
		assertEquals(2, discord.posts.size());
		assertTrue(discord.last().text().contains("Confirmed by <@3>\n1 of 3, ends"), discord.last().text());
		honours.click("77", "4", "m1");
		assertEquals("Thanks, that was the last one needed!", honours.click("77", "5", "m1"));
		assertEquals("Too late, this is over.", honours.click("77", "6", "m1"));
		assertEquals("Too late, this is over.", honours.click("unknown", "6", "m1"));
	}

	@Test
	void tellsWhatIsMissing() throws Exception {
		start("77", "2");
		addMember("20", 11, 3);
		addMember("21", 13, 5);
		addMember("22", 14, 4);
		addMember("new", 14, 5);
		assertEquals("Not yet: you need 3 more days and 2 more messages here.", honours.click("77", "20", "m1"));
		assertEquals("Not yet: you need 1 more day here.", honours.click("77", "21", "m1"));
		assertEquals("Not yet: you need 1 more message here.", honours.click("77", "22", "m1"));
		assertEquals("Your account has to be at least a year old to confirm.", honours.click("77", "new", "m1"));
		assertEquals("at least 100 days", Honours.describeAge(100));
		assertEquals("at least 1 day", Honours.describeAge(1));
	}

	private void confirmAll(String id) {
		for (String user : new String[] { "3", "4", "5" })
			honours.click(id, user, "m1");
	}

	@Test
	void showsTheConfirmedHonour() throws Exception {
		start("77", "2");
		confirmAll("77");
		assertEquals("🏆 Honour confirmed!", discord.last().title());
		assertEquals("<@2> earned **1 HONOUR** and was honoured 1 time here.\n<@1> said: \"for the great guide\"\n\n"
				+ "Confirmed by <@3> <@4> <@5>", discord.last().text());
		assertFalse(discord.lastPost().isOpen());
		assertEquals(3, discord.lastPost().clicks());
		// also if giving the role fails
		assertEquals(List.of("77"), confirmed.stream().map(Honour::id).toList());
	}

	@Test
	void celebratesOnce() throws Exception {
		start("77", "2");
		honours.click("77", "3", "m1");
		honours.click("77", "4", "m1");
		assertEquals(List.of(), discord.celebrated);
		honours.click("77", "5", "m1");
		honours.click("77", "6", "m1");
		assertEquals(List.of("77 9 2 GIF"), discord.celebrated);
		// markup and mentions of the model are removed
		assertEquals("👏 <@2> 👏\n\nYou rock, !\n\n<@1> said: \"for the great guide\"\nConfirmed by <@3> <@4> <@5>",
				discord.celebration.text());
		assertEquals("+1 HONOUR, honoured 1 time here", discord.celebration.footer());
	}

	@Test
	void doesNotWaitForTheText() throws Exception {
		honourText = new CompletableFuture<>();
		start("77", "2");
		confirmAll("77");
		assertEquals("🏆 Honour confirmed!", discord.last().title());
		assertEquals(List.of(), discord.celebrated);
		honourText.complete("Great!");
		assertEquals(1, discord.celebrated.size());
	}

	@Test
	void aFailedCelebrationChangesNothing() throws Exception {
		discord.problem = new IllegalStateException("not allowed");
		start("77", "2");
		honours.click("77", "3", "m1");
		honours.click("77", "4", "m1");
		assertEquals("Thanks, that was the last one needed!", honours.click("77", "5", "m1"));
		assertEquals(1, db.getBalance("2", "HONOUR"));
	}

	@Test
	void countsTheTimes() throws Exception {
		start("77", "2");
		confirmAll("77");
		now += 30 * DAY;
		start("78", "2");
		confirmAll("78");
		assertTrue(discord.last().text().contains("was honoured 2 times here"), discord.last().text());
	}

	@Test
	void withoutToken() throws Exception {
		create(null);
		start("77", "2");
		confirmAll("77");
		assertTrue(discord.last().text().startsWith("<@2> was honoured 1 time here."), discord.last().text());
	}

	@Test
	void deletesItIfItCannotBeShown() throws Exception {
		discord.shown = CompletableFuture.failedFuture(new IllegalStateException("not allowed"));
		start("77", "2");
		assertNull(service.get("77"));
		discord.shown = CompletableFuture.completedFuture("m2");
		start("78", "2");
	}

	@Test
	void learnsTheMessageFromAnEarlyClick() throws Exception {
		discord.shown = new CompletableFuture<>();
		start("77", "2");
		honours.click("77", "3", "m7");
		assertEquals("m7", service.get("77").message());
		assertEquals("m7", discord.lastPost().message());
	}

	@Test
	void endsAfterDowntime() throws Exception {
		start("77", "2");
		start("t:1:2", "7");
		now += 5 * DAY;
		honours.endExpired();
		for (Board board : new Board[] { discord, telegram }) {
			assertEquals(2, board.posts.size());
			assertEquals("🏆 Honour ended", board.last().title());
			assertTrue(board.last().text().endsWith("Not enough people confirmed it in time."), board.last().text());
			assertFalse(board.lastPost().isOpen());
		}
		honours.endExpired();
		assertEquals(2, discord.posts.size());
	}

	@Test
	void cleansTheReason() {
		assertEquals("hi x(http://a.b) c", Honours.clean("**hi** <@5> [x](http://a.b)\n`c`"));
		assertEquals("a b", Honours.clean(" ~~a~~ ||<b>|| "));
		assertEquals("", Honours.clean("<@0>"));
		// removing the stars must not make a name out of it
		assertEquals("(ben great", Honours.clean("(@*ben* great"));
	}
}
