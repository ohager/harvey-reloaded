package harvey.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import harvey.Database;
import harvey.Drop;
import harvey.FakeChain;
import harvey.service.TippingService.Result;
import harvey.service.TippingService.Status;

class TippingServiceTest {

	private static final String ALICE = "1";
	private static final String BOB = "2";
	private static final String CAROL = "3";
	private static final String DAVE = "4";
	private static final String BOT = "9";
	private static final String TIP = "discord:9:175928847299117063:tip";
	private static final String WELCOME = "discord:9:0:welc";

	@TempDir
	Path dir;

	private Database db;
	private FakeChain trt;
	private TippingService service;

	@BeforeEach
	void open() throws Exception {
		db = new Database(dir.toString());
		db.changeBalance(ALICE, "TRT", 100);
		trt = new FakeChain(db, "TRT");
		service = createService(10);
	}

	private TippingService createService(long welcomeTip) {
		return new TippingService(db, new FakeChain(db, "SIGNUM"), BOT, welcomeTip);
	}

	private void assertBalances(long alice, long bob, long carol) throws Exception {
		assertEquals(alice, db.getBalance(ALICE, "TRT"));
		assertEquals(bob, db.getBalance(BOB, "TRT"));
		assertEquals(carol, db.getBalance(CAROL, "TRT"));
	}

	private Status tip(long amount, String... receivers) throws Exception {
		return service.tip(ALICE, trt, amount, List.of(receivers), TIP).status();
	}

	@Test
	void tipPaysEachReceiver() throws Exception {
		assertEquals(new Result(Status.BOOKED, 30, 60, List.of(BOB, CAROL)),
				service.tip(ALICE, trt, 30, List.of(BOB, CAROL), TIP));
		assertBalances(40, 30, 30);
	}

	@Test
	void tipPaysNobodyTwice() throws Exception {
		assertEquals(Status.BOOKED, tip(30, BOB, BOB));
		assertBalances(70, 30, 0);
	}

	@Test
	void tipToOneselfIsAllowed() throws Exception {
		assertEquals(Status.BOOKED, tip(30, ALICE));
		assertBalances(100, 0, 0);
	}

	@Test
	void tipRefusals() throws Exception {
		assertEquals(Status.INVALID_AMOUNT, tip(0, BOB));
		assertEquals(Status.ABOVE_LIMIT, tip(1001, BOB));
		assertEquals(Status.NO_RECEIVERS, tip(1));
		assertEquals(Status.NOT_ENOUGH_BALANCE, tip(51, BOB, CAROL));
		assertBalances(100, 0, 0);
	}

	@Test
	void sameOperationIsBookedOnce() throws Exception {
		assertEquals(Status.BOOKED, tip(30, BOB));
		assertEquals(Status.ALREADY_BOOKED, tip(30, BOB));
		assertBalances(70, 30, 0);
	}

	@Test
	void rainSplitsAndKeepsTheRest() throws Exception {
		assertEquals(new Result(Status.BOOKED, 33, 99, List.of(BOB, CAROL, DAVE)),
				service.rain(ALICE, trt, 100, List.of(ALICE, BOB, CAROL, BOB, DAVE), "discord:9:1:rain"));
		assertBalances(1, 33, 33);
	}

	@Test
	void rainRefusals() throws Exception {
		assertEquals(Status.NO_RECEIVERS, service.rain(ALICE, trt, 100, List.of(ALICE), "r").status());
		assertEquals(Status.TOO_SMALL, service.rain(ALICE, trt, 2, List.of(BOB, CAROL, DAVE), "r").status());
		assertEquals(Status.INVALID_AMOUNT, service.checkRain(ALICE, trt, 0));
		assertEquals(Status.ABOVE_LIMIT, service.checkRain(ALICE, trt, 1001));
		assertEquals(Status.NOT_ENOUGH_BALANCE, service.checkRain(ALICE, trt, 101));
		assertEquals(Status.BOOKED, service.checkRain(ALICE, trt, 100));
		assertBalances(100, 0, 0);
	}

	@Test
	void welcomeTipForEveryNewUser() throws Exception {
		assertEquals(Status.NOT_ENOUGH_BALANCE, service.welcome(BOB, WELCOME).status());
		db.changeBalance(BOT, "SIGNUM", 20);
		assertEquals(Status.BOOKED, service.welcome(BOB, WELCOME).status());
		assertEquals(Status.BOOKED, service.welcome(CAROL, WELCOME).status());
		assertEquals(10, db.getBalance(BOB, "SIGNUM"));
		assertEquals(10, db.getBalance(CAROL, "SIGNUM"));
		db.changeBalance(BOT, "SIGNUM", 20);
		assertEquals(Status.ALREADY_KNOWN, service.welcome(BOB, WELCOME).status());
		assertEquals(Status.OFF, createService(0).welcome(DAVE, WELCOME).status());
	}

	@Test
	void dropKeepsTheRest() throws Exception {
		assertEquals(Status.INVALID_AMOUNT, service.startDrop("7", "discord:9:7:drop", "9", ALICE, trt, 100, 51, 0).status());
		assertEquals(Status.INVALID_AMOUNT, service.startDrop("7", "discord:9:7:drop", "9", ALICE, trt, 100, 0, 0).status());
		assertEquals(Status.TOO_SMALL, service.startDrop("7", "discord:9:7:drop", "9", ALICE, trt, 2, 3, 0).status());
		assertEquals(Status.ABOVE_LIMIT, service.startDrop("7", "discord:9:7:drop", "9", ALICE, trt, 1001, 3, 0).status());
		assertEquals(Status.NOT_ENOUGH_BALANCE, service.startDrop("7", "discord:9:7:drop", "9", ALICE, trt, 101, 1, 0).status());
		assertEquals(Status.BOOKED, service.startDrop("7", "discord:9:7:drop", "9", ALICE, trt, 100, 3, 0).status());
		assertBalances(1, 0, 0);
	}

	@Test
	void expiredDropGoesBack() throws Exception {
		service.startDrop("7", "discord:9:7:drop", "9", ALICE, trt, 100, 3, 5);
		assertEquals(Drop.Claim.RECEIVED, service.claimDrop("7", BOB, 6));
		assertTrue(service.closeExpiredDrops(4 + TippingService.DROP_MILLIS).isEmpty());
		List<Drop> closed = service.closeExpiredDrops(5 + TippingService.DROP_MILLIS);
		assertEquals(List.of("7"), closed.stream().map(Drop::id).toList());
		assertBalances(67, 33, 0);
	}

	@Test
	void someTokensCanOnlyBeEarned() throws Exception {
		service.setEarnedOnly("TRT");
		assertEquals(Status.EARNED_ONLY, tip(30, BOB));
		assertEquals(Status.EARNED_ONLY, service.checkRain(ALICE, trt, 30));
		assertEquals(Status.EARNED_ONLY, service.rain(ALICE, trt, 30, List.of(BOB), TIP).status());
		assertEquals(Status.EARNED_ONLY, service.startDrop("1", "op", "9", ALICE, trt, 30, 2, 0).status());
		assertBalances(100, 0, 0);
	}
}
