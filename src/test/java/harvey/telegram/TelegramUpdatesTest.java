package harvey.telegram;

import static harvey.telegram.Updates.message;
import static harvey.telegram.Updates.user;
import static harvey.telegram.Updates.withMention;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.telegram.telegrambots.meta.api.objects.CallbackQuery;
import org.telegram.telegrambots.meta.api.objects.Message;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.User;

import harvey.Database;
import harvey.FakeChain;
import harvey.command.Command;
import harvey.command.Commands;
import harvey.command.Drops;
import harvey.command.Honours;
import harvey.command.Request;
import harvey.service.HonourRules;
import harvey.service.HonourService;
import harvey.service.TippingService;
import harvey.service.WalletService;

class TelegramUpdatesTest {

	private static final long GROUP = -100123;
	private static final String DROP = "t:-100123:7";
	private static final long HONOURED = 1798700000000L;
	private static final User ALICE = user(1, "alice", false);

	@TempDir
	Path dir;

	private final FakeApi api = new FakeApi();
	private final ScheduledExecutorService sender = Executors.newSingleThreadScheduledExecutor();
	private final TelegramMessenger messenger = new TelegramMessenger(api, new TelegramMarkup(Set.of("bal"), id -> null), sender);
	private final List<Request> requests = new ArrayList<>();
	private final List<String> errors = new ArrayList<>();
	private Instant now = Instant.ofEpochSecond(1462015105);
	private Database db;
	private Drops drops;
	private Honours honours;
	private HonourService honourService;
	private TelegramUpdates updates;
	private int nextUpdate = 1000;

	@BeforeEach
	void open() throws Exception {
		db = new Database(dir.toString());
		db.changeBalance("t.1", "TRT", 100);
		FakeChain trt = new FakeChain(db, "TRT");
		drops = new Drops(new TippingService(db, trt, "9", 0), new WalletService(db, Map.of("TRT", trt), 5), () -> 1000);
		drops.addBoard("t:", new TelegramDropBoard(messenger, api, new TelegramMarkup(Set.of("bal"), id -> null), sender));
		assertEquals(TippingService.Status.BOOKED,
				drops.start(DROP, "t:-100123:1:7:drop", "-100123", "t.1", trt, 40, 2).status());
		HonourRules rules = new HonourRules("HONOUR", Set.of("-100123"), 1, 3, 30, 0, 1, 365);
		honourService = new HonourService(db, rules, null, "9", text -> {
		});
		honourService.addMembers("t.", new TelegramMembers(api, 555, AccountAge.load()));
		honours = new Honours(honourService, rules, () -> HONOURED, honour -> {
		}, reason -> java.util.concurrent.CompletableFuture.completedFuture("Great!"));
		honours.addBoard("t:", new TelegramButtonBoard(messenger, api, new TelegramMarkup(Set.of("bal"), id -> null), sender));
		updates = create();
	}

	@AfterEach
	void stop() {
		sender.shutdownNow();
	}

	private TelegramUpdates create() {
		return create("555");
	}

	private TelegramUpdates create(String botId) {
		Commands commands = new Commands(List.of(
				Command.of(null, (request, reply) -> requests.add(request), "bal", "tip", "ask"),
				Command.forEveryone(null, (request, reply) -> requests.add(request), "joke"),
				Command.of(null, (request, reply) -> {
					requests.add(request);
					throw new IllegalStateException("broken");
				}, "fail")));
		return new TelegramUpdates(db, api, messenger, commands, drops, honours, honourService, new TipReceivers(db, api::getUsername), "HarveyBot", botId,
				(where, e) -> errors.add(where + ": " + e.getMessage()), () -> now);
	}

	private void handle(int number, Message message) {
		Update update = new Update();
		update.setUpdateId(number);
		update.setMessage(message);
		updates.handle(update);
	}

	private void handle(Message message) {
		handle(nextUpdate++, message);
	}

	private void assertRequests(int count) {
		assertEquals(count, requests.size());
	}

	@Test
	void findsCommandsForThisBot() {
		for (String text : new String[] { "/bal", "/bal@HarveyBot", "/BAL@harveybot here" })
			handle(message(GROUP, ALICE, text));
		assertRequests(3);
		assertEquals(List.of("here"), requests.get(2).args());
	}

	@Test
	void ignoresEverythingElse() {
		for (String text : new String[] { "/bal@OtherBot", "bal", "hello /bal", "/", "/unknown", null })
			handle(message(GROUP, ALICE, text));
		handle(message(GROUP, user(5, "bot", true), "/bal"));
		handle(message(GROUP, null, "/bal"));
		Update edited = new Update();
		edited.setUpdateId(nextUpdate++);
		edited.setEditedMessage(message(GROUP, ALICE, "/bal"));
		updates.handle(edited);
		assertRequests(0);
		assertEquals(List.of(), errors);
	}

	/** Telegram sends messages of anonymous admins like this */
	private static Message anonymous(String text) {
		Message message = message(GROUP, user(1087968824, "GroupAnonymousBot", true), text);
		message.setSenderChat(message.getChat());
		return message;
	}

	@Test
	void answersAnonymousAdminsIfNoAccountIsNeeded() throws Exception {
		handle(anonymous("/joke@HarveyBot de"));
		assertRequests(1);
		assertEquals("t." + GROUP, requests.get(0).user());
		assertEquals(List.of("de"), requests.get(0).args());
		assertNull(db.findTelegramUser("GroupAnonymousBot"));
	}

	@Test
	void showsTheHelpToAnonymousAdminsInTheGroup() throws Exception {
		handle(anonymous("/help"));
		sender.submit(() -> {}).get();
		assertEquals(2, api.sent.size());
		assertEquals(GROUP + " >7: <b>🤖 How can I help you?</b>", api.sent.get(1).split("\n")[0]);
	}

	@Test
	void explainsWhyAnonymousAdminsHaveNoAccount() throws Exception {
		handle(anonymous("/tip 10 TRT"));
		handle(anonymous("/bal"));
		sender.submit(() -> {}).get();
		assertRequests(0);
		assertEquals(3, api.sent.size());
		assertTrue(api.sent.get(1).startsWith(GROUP + " >7: ") && api.sent.get(1).contains("Remain Anonymous"), api.sent.get(1));
		handle(anonymous("hello"));
		handle(anonymous("/bal@OtherBot"));
		sender.submit(() -> {}).get();
		assertEquals(3, api.sent.size());
	}

	@Test
	void startShowsTheHelp() throws Exception {
		handle(message(1, ALICE, "/start hi"));
		sender.submit(() -> {}).get();
		assertEquals("1: <b>🤖 How can I help you?</b>", api.sent.get(1).split("\n")[0]);
	}

	@Test
	void sameUpdateRunsOnce() {
		handle(5, message(GROUP, ALICE, "/bal"));
		handle(5, message(GROUP, ALICE, "/bal"));
		updates = create();
		handle(5, message(GROUP, ALICE, "/bal"));
		assertRequests(1);
	}

	@Test
	void anotherBotHasItsOwnNumbers() {
		handle(1000, message(GROUP, ALICE, "/bal"));
		updates = create("666");
		handle(5, message(GROUP, ALICE, "/bal"));
		assertRequests(2);
	}

	@Test
	void storedBeforeItRuns() {
		handle(5, message(GROUP, ALICE, "/fail"));
		handle(5, message(GROUP, ALICE, "/fail"));
		assertRequests(1);
		assertEquals(List.of("Telegram command /fail: broken"), errors);
	}

	private Message bal() {
		Message message = message(GROUP, ALICE, "/bal");
		message.setDate((int) now.getEpochSecond());
		return message;
	}

	@Test
	void lowerNumbersAfterAQuietWeek() {
		handle(1000, bal());
		now = now.plus(Duration.ofHours(1));
		handle(5, bal());
		assertRequests(1);
		now = now.plus(Duration.ofDays(7));
		handle(5, bal());
		assertRequests(2);
	}

	@Test
	void oldCommandsAreIgnored() {
		Message message = bal();
		now = now.plus(Duration.ofMinutes(9));
		handle(message);
		assertRequests(1);
		now = now.plus(Duration.ofMinutes(2));
		handle(message);
		assertRequests(1);
	}

	@Test
	void describesATip() throws Exception {
		Message message = withMention(message(GROUP, ALICE, "/tip 10 TRT Bob"), "Bob", user(2, null, false));
		handle(message);
		Request request = requests.get(0);
		assertEquals("t.1", request.user());
		assertEquals("t:-100123:1462015105:7:tip", request.operationId("tip"));
		assertEquals("t:-100123:7", request.messageId());
		assertEquals("-100123", request.room());
		assertEquals(List.of("t.2"), request.mentioned());
		assertEquals(List.of("10", "TRT", "Bob"), request.args());
		assertEquals("t.1", db.findTelegramUser("alice"));
		assertEquals(false, request.isAdmin() || request.isPrivate());
	}

	@Test
	void keepsNamesOutOfQuestions() {
		Message message = withMention(message(1, ALICE, "/ask does @bob know Carol C?"), "@bob", null);
		handle(withMention(message, "Carol C", user(3, null, false)));
		assertEquals("does <@0> know <@0>?", requests.get(0).rawText());
		assertEquals(true, requests.get(0).isPrivate());
	}

	@Test
	void learnsNamesFromEachMessage() throws Exception {
		handle(message(GROUP, user(3, "carol", false), "hello"));
		assertEquals("t.3", db.findTelegramUser("carol"));
		assertEquals("Name3", db.getTelegramName("t.3"));
		assertNull(db.findTelegramUser("alice"));
	}

	private void click(User user, long chat, String data) {
		CallbackQuery click = new CallbackQuery();
		click.setId("c");
		click.setFrom(user);
		click.setMessage(message(chat, user(9, "HarveyBot", true), "Drop!"));
		click.setData(data);
		Update update = new Update();
		update.setUpdateId(nextUpdate++);
		update.setCallbackQuery(click);
		updates.handle(update);
	}

	@Test
	void aClickGivesOneShare() throws Exception {
		User bob = user(2, "bob", false);
		click(bob, GROUP, "drop:" + DROP);
		click(bob, GROUP, "drop:" + DROP);
		assertEquals(List.of("c: You got 20 TRT! Check it with /bal, or tip someone.",
				"c: You already got your share of this drop."), api.answers);
		assertEquals(20, db.getBalance("t.2", "TRT"));
		assertEquals("Name2", db.getTelegramName("t.2"));
	}

	@Test
	void ignoresClicksThatDoNotBelongToTheDrop() throws Exception {
		click(user(5, "bot", true), GROUP, "drop:" + DROP);
		assertEquals(List.of(), api.answers);
		User bob = user(2, "bob", false);
		click(bob, GROUP, "other");
		click(bob, 2, "drop:" + DROP);
		click(bob, GROUP, "drop:175928847299117063");
		assertEquals(List.of("c: null", "c: null", "c: null"), api.answers);
		assertEquals(0, db.getBalance("t.2", "TRT"));
	}

	private Integer countMessages(int user) throws Exception {
		Database.Activity activity = db.getActivity("t." + user, String.valueOf(GROUP));
		return activity == null ? null : activity.messages();
	}

	@Test
	void countsMessagesInGroups() throws Exception {
		handle(message(GROUP, ALICE, "hello"));
		assertEquals(new Database.Activity(1462015105000L, 1), db.getActivity("t.1", "-100123"));
		Message photo = message(GROUP, user(2, "bob", false), null);
		photo.setCaption("look");
		handle(photo);
		assertEquals(1, countMessages(2));
	}

	@Test
	void doesNotCountEverything() throws Exception {
		handle(message(GROUP, ALICE, "/bal"));
		handle(message(GROUP, user(2, "bob", false), "/unknown@OtherBot"));
		// like the notice that somebody joined
		handle(message(GROUP, user(3, "carol", false), null));
		assertEquals(List.of(0, 0, 0), List.of(countMessages(1), countMessages(2), countMessages(3)));
		handle(message(4, user(4, "dave", false), "a private message"));
		assertNull(db.getActivity("t.4", "4"));
		handle(anonymous("hello"));
		assertNull(db.getActivity("t." + GROUP, "-100123"));
	}

	private void startHonour() throws Exception {
		handle(message(GROUP, ALICE, "hello"));
		handle(message(GROUP, user(3, "carol", false), "hello"));
		assertEquals(HonourService.Status.DONE,
				honours.start(DROP, "op", "-100123", "-100123", "t.1", "t.2", "guide").status());
	}

	@Test
	void confirmsAnHonourWithAClick() throws Exception {
		startHonour();
		click(user(2, "bob", false), GROUP, "honour:" + DROP);
		click(user(3, "carol", false), GROUP, "honour:" + DROP);
		assertEquals(List.of("c: This one is about you, or from you. Let the others decide.",
				"c: Thanks, that was the last one needed!"), api.answers);
		assertEquals(List.of("t.3"), honourService.get(DROP).confirmations());
		// a click only shows that somebody is there
		assertEquals(0, countMessages(2));
	}

	@Test
	void ignoresClicksThatDoNotBelongToTheHonour() throws Exception {
		startHonour();
		click(user(3, "carol", false), 3, "honour:" + DROP);
		click(user(3, "carol", false), GROUP - 1, "honour:" + DROP);
		assertEquals(List.of("c: null", "c: null"), api.answers);
		assertEquals(List.of(), honourService.get(DROP).confirmations());
	}

	@Test
	void needsToBeAnAdminToHonour() throws Exception {
		TelegramMembers members = new TelegramMembers(api, 555, AccountAge.load());
		assertTrue(members.seesAllMessages("-100123"));
		api.isAdmin = false;
		assertEquals(false, members.seesAllMessages("-100123"));
		api.isAdmin = true;
		api.problems.add(FakeApi.error(500, null));
		assertEquals(false, members.seesAllMessages("-100123"));
	}
}
