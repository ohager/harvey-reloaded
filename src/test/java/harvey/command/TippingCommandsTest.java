package harvey.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import harvey.Database;
import harvey.Drop;
import harvey.FakeChain;
import harvey.Message;
import harvey.service.TippingService;
import harvey.service.WalletService;

class TippingCommandsTest {

	@TempDir
	Path dir;

	private final FakeReply reply = new FakeReply();
	private final List<String> searches = new ArrayList<>();
	private List<String> active = List.of("1", "2", "3");
	private long now = 1_000_000;
	private int nextMessage = 77;
	private Database db;
	private WalletService wallet;
	private TippingService tipping;
	private Drops drops;
	private Commands commands;

	@BeforeEach
	void open() throws Exception {
		db = new Database(dir.toString());
		db.changeBalance("1", "TRT", 100);
		FakeChain trt = new FakeChain(db, "TRT");
		wallet = new WalletService(db, Map.of("TRT", trt), 5);
		tipping = new TippingService(db, trt, "9", 0);
		drops = new Drops(tipping, wallet, () -> now);
		drops.addBoard("", new DropBoard() {
			public CompletableFuture<String> show(Drop drop, Message message) {
				return CompletableFuture.completedFuture("m1");
			}

			public void update(Drop drop, Message message) {
			}
		});
		commands = create((room, messages) -> {
			searches.add(room + " " + messages);
			return active;
		});
	}

	private Commands create(ActiveUsers activeUsers) {
		return new Commands(TippingCommands.create(tipping, wallet, drops, activeUsers, () -> now));
	}

	private String handle(String text, String... mentioned) throws Exception {
		reply.here.clear();
		Request request = FakeReply.request(text, false, false, List.of(mentioned), List.of());
		String messageId = String.valueOf(nextMessage++);
		assertTrue(commands.handle(new Request(request.user(), request.community(), request.room(), false, false, messageId,
				"discord:9:" + messageId, request.command(), request.args(), request.rawText(), request.mentioned(), List.of()), reply));
		return reply.here.isEmpty() ? null : reply.here.get(0).text();
	}

	@Test
	void tipsTheMentionedUsers() throws Exception {
		assertEquals("<@1> has tipped **30 TRT** <@2> <@3>", handle("tip 30 trt @a @b", "2", "3"));
		assertEquals("💸 New tip!", reply.here.get(0).title());
		assertEquals(40, db.getBalance("1", "TRT"));
	}

	@Test
	void needAnAccount() {
		for (String name : new String[] { "tip", "rain", "drop" })
			assertTrue(commands.needsAccount(name), name);
	}

	@Test
	void explainsWrongTips() throws Exception {
		assertTrue(handle("tip 30 TRT").contains("invalid tip command"));
		assertEquals("<@1> you need to mention the members you want to tip", handle("tip 30 TRT bob"));
		assertEquals("<@1> invalid ticker\n`NOPE`", handle("tip 30 NOPE @a", "2"));
		assertEquals("<@1> invalid amount\n`x`", handle("tip x TRT @a", "2"));
		assertEquals("<@1> you are trying to tip too much TRT", handle("tip 1001 TRT @a", "2"));
		assertEquals("<@1> you don't have enough balance", handle("tip 101 TRT @a", "2"));
		reply.here.clear();
		commands.handle(FakeReply.privateRequest("tip 30 TRT @a"), reply);
		assertEquals("You cannot tip with a DM, use an open channel", reply.text());
		assertEquals(100, db.getBalance("1", "TRT"));
	}

	@Test
	void tipsNobodyIfOneReceiverIsUnclear() throws Exception {
		commands.handle(FakeReply.request("tip 30 TRT @a @bob", false, false, List.of("2"), List.of("@bob")), reply);
		assertTrue(reply.text().contains("@bob"), reply.text());
		assertEquals(100, db.getBalance("1", "TRT"));
	}

	@Test
	void rainsOnActiveUsers() throws Exception {
		handle("rain 100 TRT 200");
		assertEquals(List.of("9 200"), searches);
		assertEquals(50, db.getBalance("2", "TRT"));
		assertEquals("<@1> checking past 200 messages...", reply.here.get(0).text());
		assertEquals("🌧️ It is raining TRT!", reply.here.get(1).title());
		assertEquals("<@2> <@3> ", reply.here.get(2).text());
	}

	/** What cannot be divided stays with the sender, but would only look like a mistake */
	@Test
	void showsTheAmountThatWasEntered() throws Exception {
		handle("rain 15 TRT");
		assertEquals("<@1> made rain **15 TRT**, **7 TRT** for each of the 2 members listed below"
				+ " (active in the past 100 messages)", reply.here.get(1).text());
		assertEquals(86, db.getBalance("1", "TRT"));
		now += 60_000;
		active = List.of("2");
		handle("rain 15 TRT");
		assertEquals("<@1> made rain **15 TRT** for the member listed below (active in the past 100 messages)",
				reply.here.get(1).text());
	}

	@Test
	void explainsWrongRain() throws Exception {
		assertTrue(handle("rain 100").contains("invalid rain command"));
		assertEquals("<@1> `0` is not a valid number", handle("rain 100 TRT 0"));
		assertEquals("<@1> maximum is 1000 past messages", handle("rain 100 TRT 1001"));
		assertEquals("<@1> you don't have enough balance", handle("rain 101 TRT"));
		assertEquals(List.of(), searches);
		handle("rain 1 TRT");
		assertEquals("<@1> this is not enough for 2 users", reply.here.get(1).text());
		now += 60_000;
		active = List.of("1");
		handle("rain 100 TRT");
		assertEquals("<@1> no one qualified.", reply.here.get(1).text());
	}

	@Test
	void waitsAMinuteBetweenRains() throws Exception {
		handle("rain 10 TRT");
		now += 59_000;
		assertEquals("<@1> give me a minute and try again.", handle("rain 10 TRT"));
		now += 1_000;
		handle("rain 10 TRT");
		assertEquals(80, db.getBalance("1", "TRT"));
	}

	@Test
	void thereIsNoRainWithoutPastMessages() {
		assertFalse(create(null).getNames().contains("rain"));
	}

	@Test
	void startsADrop() throws Exception {
		assertEquals(null, handle("drop 100 TRT 3"));
		assertEquals("m1", db.getDrop("77").message());
		assertEquals(1, db.getBalance("1", "TRT"));
	}

	@Test
	void explainsWrongDrops() throws Exception {
		for (String text : new String[] { "drop 100 TRT", "drop 100 TRT 0", "drop 100 TRT 51", "drop 100 TRT x", "drop 1 TRT 2 3" })
			assertTrue(handle(text).contains("invalid drop command"), text);
		assertEquals("<@1> this is not enough for 5 users", handle("drop 2 TRT 5"));
		assertEquals("<@1> you are trying to drop too much TRT", handle("drop 1001 TRT 5"));
		assertEquals("<@1> you don't have enough balance", handle("drop 105 TRT 5"));
	}
}
