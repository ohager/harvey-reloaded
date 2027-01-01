package harvey.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import harvey.Chain;
import harvey.Database;
import harvey.FakeChain;
import harvey.Honour;
import harvey.service.HonourService.Result;
import harvey.service.HonourService.Status;

class HonourServiceTest {

	private static final long DAY = 24 * 60 * 60_000L;
	private static final String ROOM = "8";
	private static final HonourRules RULES = new HonourRules("HONOUR", Set.of(ROOM), 5, 3, 30, 14, 5, 365);

	private static class FakeMembers implements Members {
		final Map<String, Long> joined = new HashMap<>();
		final Map<String, Long> created = new HashMap<>();
		boolean seesAll = true;

		@Override
		public Long getJoined(String community, String user) {
			return joined.get(user);
		}

		@Override
		public boolean isAccountCreatedBefore(String user, long time) {
			return created.getOrDefault(user, 0L) <= time;
		}

		@Override
		public boolean isBot(String community, String user) {
			return user.equals("bot");
		}

		@Override
		public boolean seesAllMessages(String community) {
			return seesAll;
		}
	}

	@TempDir
	Path dir;

	private final FakeMembers discord = new FakeMembers();
	private final FakeMembers telegram = new FakeMembers();
	private final List<String> notices = new ArrayList<>();
	private long now = 1000 * DAY;
	private int nextId = 1;
	private Database db;
	private HonourService service;

	@BeforeEach
	void open() throws Exception {
		db = new Database(dir.toString());
		db.changeBalance("bot", "HONOUR", 10);
		service = create(new FakeChain(db, "HONOUR"));
		for (int user = 1; user <= 9; user++)
			addMember(String.valueOf(user), ROOM, 14, 5);
	}

	private HonourService create(Chain token) {
		HonourService service = new HonourService(db, RULES, token, "bot", notices::add);
		service.addMembers("", discord);
		service.addMembers("t.", telegram);
		return service;
	}

	private void addMember(String user, String community, int days, int messages) {
		service.seen(user, community, false, now - days * DAY);
		for (int i = messages; i > 0; i--)
			service.seen(user, community, true, now - i * 60_000);
	}

	private Result start(String giver, String receiver) throws Exception {
		return start(ROOM, giver, receiver);
	}

	private Result start(String community, String giver, String receiver) throws Exception {
		String id = "h" + nextId++;
		return service.start(id, "op:" + id, community, "9", giver, receiver, "great guide", now);
	}

	private Honour started(String giver, String receiver) throws Exception {
		Result result = start(giver, receiver);
		assertEquals(Status.DONE, result.status());
		return result.honour();
	}

	private Result confirm(Honour honour, String... users) throws Exception {
		Result result = null;
		for (String user : users)
			result = service.confirm(honour.id(), user, now);
		return result;
	}

	@Test
	void startsWithTheRules() throws Exception {
		Honour honour = started("1", "2");
		assertEquals(new Honour("h1", ROOM, "9", null, "1", "2", "great guide", now, 0, now + 3 * DAY, 5, Honour.State.OPEN, false,
				List.of()), honour);
	}

	@Test
	void refusesYourselfAndBots() throws Exception {
		assertEquals(Status.YOURSELF, start("1", "1").status());
		assertEquals(Status.BOT, start("1", "bot").status());
	}

	@Test
	void needsToSeeTheMessages() throws Exception {
		telegram.seesAll = false;
		assertEquals(Status.BLIND, start("t.1", "t.2").status());
	}

	@Test
	void needsTimeAndMessages() throws Exception {
		addMember("20", ROOM, 13, 5);
		addMember("21", ROOM, 14, 4);
		assertEquals(new Result(Status.NOT_YET, null, 1, 0, 0), start("20", "2"));
		assertEquals(new Result(Status.NOT_YET, null, 0, 1, 0), start("21", "2"));
		assertEquals(new Result(Status.NOT_YET, null, 14, 5, 0), start("22", "2"));
	}

	@Test
	void prefersTheTimeOfJoining() throws Exception {
		addMember("20", ROOM, 1, 5);
		discord.joined.put("20", now - 14 * DAY);
		assertEquals(Status.DONE, start("20", "2").status());
		discord.joined.put("1", now - 13 * DAY);
		assertEquals(1, start("1", "3").missingDays());
	}

	@Test
	void aNewcomerCanBeHonoured() throws Exception {
		assertEquals(Status.DONE, start("1", "99").status());
	}

	@Test
	void onlyOneIsOpenForAUser() throws Exception {
		Honour first = started("1", "2");
		assertEquals(new Result(Status.ALREADY_OPEN, first, 0, 0, 0), start("3", "2"));
	}

	@Test
	void onlyOnceAMonth() throws Exception {
		confirm(started("1", "2"), "3", "4", "5", "6", "7");
		long confirmed = now;
		now += 29 * DAY;
		assertEquals(new Result(Status.TOO_EARLY, null, 0, 0, confirmed + 30 * DAY), start("3", "2"));
		addMember("3", "7", 14, 5);
		assertEquals(Status.DONE, start("7", "3", "2").status());
		now += DAY;
		assertEquals(Status.DONE, start("3", "2").status());
	}

	@Test
	void mayTryAgainAfterOneThatEnded() throws Exception {
		Honour honour = started("1", "2");
		assertEquals(List.of(), service.endExpired(now + 3 * DAY - 1));
		now += 3 * DAY;
		assertEquals(Status.OVER, confirm(honour, "3").status());
		assertEquals(List.of(honour.id()), service.endExpired(now).stream().map(Honour::id).toList());
		assertEquals(Honour.State.ENDED, service.get(honour.id()).state());
		assertEquals(Status.DONE, start("1", "2").status());
	}

	/** Otherwise nobody would update the message of the old one */
	@Test
	void leavesTheEndOfAnOldOneToEndExpired() throws Exception {
		Honour old = started("1", "2");
		now += 3 * DAY;
		Honour next = started("3", "2");
		assertEquals(next, start("4", "2").honour());
		assertEquals(List.of(old.id()), service.endExpired(now).stream().map(Honour::id).toList());
	}

	@Test
	void nobodyStartsMoreThanThreeADay() throws Exception {
		for (String receiver : new String[] { "2", "3", "4" })
			started("1", receiver);
		assertEquals(Status.TOO_MANY, start("1", "5").status());
		assertEquals(Status.DONE, start("2", "5").status());
		now += DAY;
		assertEquals(Status.DONE, start("1", "6").status());
	}

	@Test
	void explainsWhoCannotConfirm() throws Exception {
		Honour honour = started("1", "2");
		assertEquals(Status.INVOLVED, confirm(honour, "1").status());
		assertEquals(Status.INVOLVED, confirm(honour, "2").status());
		assertEquals(Status.NOT_YET, confirm(honour, "99").status());
		assertEquals(Status.DONE, confirm(honour, "3").status());
		assertEquals(Status.ALREADY_CONFIRMED, confirm(honour, "3").status());
		assertEquals(Status.OVER, service.confirm("unknown", "3", now).status());
		assertEquals(List.of("3"), service.get(honour.id()).confirmations());
	}

	@Test
	void onlyOldAccountsConfirm() throws Exception {
		discord.created.put("1", now);
		discord.created.put("3", now - 364 * DAY);
		discord.created.put("4", now - 365 * DAY);
		Honour honour = started("1", "2");
		assertEquals(Status.ACCOUNT_TOO_NEW, confirm(honour, "3").status());
		assertEquals(Status.DONE, confirm(honour, "4").status());
	}

	@Test
	void theFifthConfirmationPaysTheToken() throws Exception {
		Honour honour = started("1", "2");
		assertEquals(Status.DONE, confirm(honour, "3", "4", "5", "6").status());
		Result last = confirm(honour, "7");
		assertEquals(Status.CONFIRMED, last.status());
		assertTrue(last.honour().hasToken());
		assertEquals(1, db.getBalance("2", "HONOUR"));
		assertEquals(Status.OVER, confirm(honour, "8").status());
		assertEquals(List.of(), notices);
	}

	@Test
	void noTokenInOtherCommunities() throws Exception {
		for (int user = 1; user <= 9; user++)
			addMember(String.valueOf(user), "7", 14, 5);
		Result last = confirm(start("7", "1", "2").honour(), "3", "4", "5", "6", "7");
		assertEquals(Status.CONFIRMED, last.status());
		assertFalse(last.honour().hasToken());
		assertEquals(List.of(), notices);
	}

	@Test
	void worksWithoutAToken() throws Exception {
		service = create(null);
		Result last = confirm(started("1", "2"), "3", "4", "5", "6", "7");
		assertEquals(Status.CONFIRMED, last.status());
		assertFalse(last.honour().hasToken());
		assertEquals(List.of(), notices);
	}

	@Test
	void tellsTheOperatorAboutAnEmptyStock() throws Exception {
		db.changeBalance("bot", "HONOUR", -10);
		Result last = confirm(started("1", "2"), "3", "4", "5", "6", "7");
		assertEquals(Status.CONFIRMED, last.status());
		assertEquals(1, notices.size());
		assertTrue(notices.get(0).contains("!bot !deposit HONOUR"), notices.get(0));
	}

	@Test
	void usesTheTokensIssuedByTheBot() throws Exception {
		FakeChain token = new FakeChain(db, "HONOUR");
		service = create(token);
		service.refill();
		assertEquals(10, db.getBalance("bot", "HONOUR"));
		token.issued = 1000;
		service.refill();
		service.refill();
		// also after a restart
		create(token).refill();
		assertEquals(1010, db.getBalance("bot", "HONOUR"));
		token.issued = 1500;
		service.refill();
		assertEquals(1510, db.getBalance("bot", "HONOUR"));
	}

	@Test
	void refillNeverThrows() throws Exception {
		create(null).refill();
		FakeChain token = new FakeChain(db, "HONOUR") {
			@Override
			public long getIssued() throws Exception {
				throw new Exception("no node");
			}
		};
		create(token).refill();
		assertEquals(10, db.getBalance("bot", "HONOUR"));
	}

	@Test
	void warnsOnceIfTheStockIsLow() throws Exception {
		db.changeBalance("bot", "HONOUR", 11);
		confirm(started("1", "2"), "3", "4", "5", "6", "7");
		assertEquals(List.of(), notices);
		confirm(started("1", "3"), "2", "4", "5", "6", "7");
		assertEquals(1, notices.size());
		assertTrue(notices.get(0).contains("19 HONOUR"), notices.get(0));
		confirm(started("1", "4"), "2", "3", "5", "6", "7");
		assertEquals(1, notices.size());
	}

	@Test
	void theAgeOfAccountsCanBeIgnored() throws Exception {
		service = new HonourService(db, new HonourRules("HONOUR", Set.of(ROOM), 5, 3, 30, 14, 5, 0), null, "bot", notices::add);
		service.addMembers("", discord);
		// like an account on Telegram whose age is unknown
		discord.created.put("3", Long.MAX_VALUE);
		assertEquals(Status.DONE, confirm(started("1", "2"), "3").status());
	}
}
