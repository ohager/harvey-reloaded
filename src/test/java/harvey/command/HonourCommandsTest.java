package harvey.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import harvey.Database;
import harvey.FakeChain;
import harvey.service.HonourRules;
import harvey.service.HonourService;

class HonourCommandsTest {

	private static final long DAY = HonourService.DAY_MILLIS;
	private static final long START = 1000 * DAY;
	private static final HonourRules RULES = new HonourRules("HONOUR", Set.of("8"), 2, 3, 30, 14, 5, 365);

	@TempDir
	Path dir;

	private final FakeReply reply = new FakeReply();
	private final FakeMembers members = new FakeMembers();
	private final HonoursTest.Board board = new HonoursTest.Board();
	private long now = START;
	private int nextMessage = 77;
	private HonourService service;
	private Honours honours;
	private Commands commands;

	@BeforeEach
	void open() throws Exception {
		Database db = new Database(dir.toString());
		db.changeBalance("bot", "HONOUR", 10);
		service = new HonourService(db, RULES, new FakeChain(db, "HONOUR"), "bot", text -> {
		});
		service.addMembers("", members);
		honours = new Honours(service, RULES, () -> now, honour -> {
		}, reason -> java.util.concurrent.CompletableFuture.completedFuture("Great!"));
		honours.addBoard("", board);
		commands = new Commands(HonourCommands.create(honours, service, RULES));
		for (String user : new String[] { "1", "3", "4", "5" })
			addMember(user, 14, 5);
	}

	private void addMember(String user, int days, int messages) {
		service.seen(user, "8", false, START - days * DAY);
		for (int i = messages; i > 0; i--)
			service.seen(user, "8", true, START - i * 60_000);
	}

	private String handle(String user, String text, List<String> mentioned, List<String> unclear) throws Exception {
		reply.here.clear();
		Request request = FakeReply.request(text, false, false, mentioned, unclear);
		String id = String.valueOf(nextMessage++);
		assertTrue(commands.handle(new Request(user, "8", "9", false, false, id, "discord:9:" + id, request.command(), request.args(),
				request.rawText(), mentioned, unclear), reply));
		return reply.here.isEmpty() ? null : reply.text();
	}

	private String handle(String text, String... mentioned) throws Exception {
		return handle("1", text, List.of(mentioned), List.of());
	}

	@Test
	void startsAnHonour() throws Exception {
		assertEquals(null, handle("honour <@2> for the **great** guide", "2"));
		assertTrue(board.last().text().startsWith("<@1> honours <@2>: \"for the great guide\""), board.last().text());
		assertEquals("77", board.lastPost().id());
	}

	@Test
	void knowsTheOtherSpelling() throws Exception {
		assertEquals(null, handle("honor <@2> x", "2"));
		assertEquals(1, board.posts.size());
	}

	/** Like a reply on Telegram, where nobody is mentioned in the text */
	@Test
	void takesTheWholeTextAsReason() throws Exception {
		assertEquals(null, handle("honour top guide", "2"));
		assertTrue(board.last().text().contains("\"top guide\""), board.last().text());
	}

	@Test
	void onlyWorksInRooms() throws Exception {
		commands.handle(FakeReply.privateRequest("honour"), reply);
		assertEquals("You cannot honour someone with a DM, use an open channel", reply.text());
	}

	@Test
	void showsYourCount() throws Exception {
		String text = handle("honour");
		assertTrue(text.startsWith("<@1> you were honoured 0 times here."), text);
		assertTrue(text.contains("`!honour @user for the great guide`") && text.contains("2 others"), text);
	}

	@Test
	void showsTheMostHonoured() throws Exception {
		assertEquals("Nobody yet, be the first to honour someone.", handle("honour top"));
		handle("honour <@2> x", "2");
		honours.click("78", "3", "m1");
		honours.click("78", "4", "m1");
		assertEquals("1. <@2>: 1", handle("honour TOP"));
		assertEquals("🏆 Most honoured here", reply.here.get(0).title());
	}

	@Test
	void explainsWrongCommands() throws Exception {
		String example = "\n`!honour @user for the great guide`";
		assertEquals("<@1> please tell us why:" + example, handle("honour <@2>", "2"));
		assertEquals("<@1> please tell us why:" + example, handle("honour <@2> **", "2"));
		assertEquals("<@1> please honour one person at a time:" + example, handle("honour <@2> <@3> x", "2", "3"));
		assertEquals("<@1> who is it? Try something like:" + example, handle("honour the guide"));
		assertEquals("<@1> this is a bit long, 200 characters are the maximum.", handle("honour <@2> " + "x".repeat(201), "2"));
		assertEquals(null, handle("honour <@2> " + "x".repeat(200), "2"));
		assertEquals(1, board.posts.size());
	}

	@Test
	void asksWhoIsMeant() throws Exception {
		assertEquals("<@1> I don't know who this is: @bob\nPlease reply to a message of this user instead.",
				handle("1", "honour @bob x", List.of(), List.of("@bob")));
		assertEquals(List.of(), board.posts);
	}

	@Test
	void explainsWhatIsNotPossible() throws Exception {
		assertEquals("<@1> nice try, but others have to honour you.", handle("honour <@1> x", "1"));
		assertEquals("<@1> bots only do their job. Honour a human!", handle("honour <@bot> x", "bot"));
		addMember("20", 13, 4);
		assertEquals("<@20> not yet: you need 1 more day and 1 more message here.", handle("20", "honour <@2> x", List.of("2"), List.of()));
		members.seesAll = false;
		assertEquals("<@1> I have to be an admin of this group for that, because I count how active people are.",
				handle("honour <@2> x", "2"));
	}

	@Test
	void explainsWhenItIsPossible() throws Exception {
		handle("honour <@2> x", "2");
		assertEquals("<@3> somebody was faster: <@1> already honours <@2>, please confirm it there. It ends <t:"
				+ (START + 3 * DAY) / 1000 + ":R>.", handle("3", "honour <@2> x", List.of("2"), List.of()));
		honours.click("77", "3", "m1");
		honours.click("77", "4", "m1");
		assertEquals("<@1> <@2> was honoured not long ago. This is possible again from <t:" + (START + 30 * DAY) / 1000 + ":d> on.",
				handle("honour <@2> x", "2"));
		handle("honour <@6> x", "6");
		handle("honour <@7> x", "7");
		assertEquals("<@1> you can honour 3 people a day, please continue tomorrow.", handle("honour <@8> x", "8"));
	}

	/** In a reply the author of the other message is mentioned, although the text does not name anybody */
	@Test
	void showsTheMostHonouredAlsoInAReply() throws Exception {
		assertEquals("Nobody yet, be the first to honour someone.", handle("honour top", "2"));
		assertEquals(List.of(), board.posts);
	}
}
