package harvey;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DatabaseHonourTest {

	private static final long END = 10_000;

	@TempDir
	Path dir;

	private Database db;

	@BeforeEach
	void open() throws Exception {
		db = new Database(dir.toString());
		db.changeBalance("bot", "HONOUR", 10);
	}

	private void start(String id, String receiver, int needed) throws Exception {
		db.startHonour(id, "op:" + id, "8", "9", "1", receiver, "great guide", 1000, END, needed);
	}

	private boolean confirm(String id, String user, long now) throws Exception {
		return db.confirmHonour(id, user, now, "bot", "HONOUR", 1);
	}

	@Test
	void paysOnceWithTheLastConfirmation() throws Exception {
		start("a", "2", 2);
		assertTrue(confirm("a", "3", 2000));
		assertEquals(0, db.getBalance("2", "HONOUR"));
		assertEquals(Honour.State.OPEN, db.getHonour("a").state());
		assertTrue(confirm("a", "4", 3000));
		assertFalse(confirm("a", "5", 3001));
		assertEquals(1, db.getBalance("2", "HONOUR"));
		assertEquals(9, db.getBalance("bot", "HONOUR"));
		assertEquals(new Honour("a", "8", "9", null, "1", "2", "great guide", 1000, 3000, END, 2, Honour.State.CONFIRMED, true,
				List.of("3", "4")), db.getHonour("a"));
		assertEquals("op:a", db.getTransactions("2", 5).get(0).txid);
	}

	@Test
	void twoThreadsOnTheLastPlacePayOnce() throws Exception {
		start("a", "2", 1);
		ExecutorService threads = Executors.newFixedThreadPool(2);
		try {
			List<Callable<Boolean>> clicks = List.of(() -> confirm("a", "3", 2000), () -> confirm("a", "4", 2000));
			int counted = 0;
			for (Future<Boolean> click : threads.invokeAll(clicks))
				counted += click.get() ? 1 : 0;
			assertEquals(1, counted);
		}
		finally {
			threads.shutdownNow();
		}
		assertEquals(1, db.getBalance("2", "HONOUR"));
	}

	@Test
	void confirmsWithoutStock() throws Exception {
		db.changeBalance("bot", "HONOUR", -10);
		start("a", "2", 1);
		assertTrue(confirm("a", "3", 2000));
		assertEquals(Honour.State.CONFIRMED, db.getHonour("a").state());
		assertFalse(db.getHonour("a").hasToken());
		assertEquals(0, db.getBalance("2", "HONOUR"));
		assertEquals(0, db.getBalance("bot", "HONOUR"));
	}

	@Test
	void confirmsWithoutAToken() throws Exception {
		start("a", "2", 1);
		assertTrue(db.confirmHonour("a", "3", 2000, "bot", null, 0));
		assertFalse(db.getHonour("a").hasToken());
		assertEquals(10, db.getBalance("bot", "HONOUR"));
	}

	@Test
	void countsEachUserOnce() throws Exception {
		start("a", "2", 2);
		assertTrue(confirm("a", "3", 2000));
		assertFalse(confirm("a", "3", 2001));
		assertEquals(List.of("3"), db.getHonour("a").confirmations());
	}

	@Test
	void refusesAfterTheEnd() throws Exception {
		start("a", "2", 1);
		assertFalse(confirm("a", "3", END));
		assertTrue(db.endHonour("a", END));
		assertFalse(db.endHonour("a", END));
		assertFalse(confirm("a", "3", 2000));
		assertFalse(confirm("unknown", "3", 2000));
		assertEquals(Honour.State.ENDED, db.getHonour("a").state());
		assertEquals(0, db.getBalance("2", "HONOUR"));
	}

	@Test
	void findsWhatIsOver() throws Exception {
		start("a", "2", 1);
		start("b", "3", 1);
		confirm("b", "4", 2000);
		assertEquals(List.of(), db.getExpiredHonours(END - 1));
		assertEquals(List.of("a"), db.getExpiredHonours(END));
	}

	@Test
	void findsTheOpenOne() throws Exception {
		assertNull(db.findOpenHonour("8", "2"));
		start("a", "2", 1);
		assertEquals("a", db.findOpenHonour("8", "2").id());
		assertNull(db.findOpenHonour("7", "2"));
		assertNull(db.findOpenHonour("8", "1"));
		confirm("a", "3", 2000);
		assertNull(db.findOpenHonour("8", "2"));
		assertEquals(2000, db.getLastHonoured("8", "2"));
		assertEquals(0, db.getLastHonoured("7", "2"));
	}

	@Test
	void countsOnlyConfirmedInThisCommunity() throws Exception {
		start("a", "2", 1);
		start("b", "2", 1);
		db.startHonour("c", "op:c", "7", "9", "1", "2", "x", 1000, END, 1);
		confirm("a", "3", 2000);
		confirm("c", "3", 2000);
		assertEquals(1, db.countHonours("8", "2"));
		assertEquals(3, db.countStartedHonours("1", 1000));
		assertEquals(0, db.countStartedHonours("1", 1001));
		assertEquals(0, db.countStartedHonours("2", 0));
	}

	@Test
	void sortsTheMostHonoured() throws Exception {
		String[] receivers = { "5", "6", "7", "7" };
		for (int i = 0; i < receivers.length; i++) {
			start("h" + i, receivers[i], 1);
			confirm("h" + i, "3", 2000 + i);
		}
		assertEquals("{7=2, 5=1, 6=1}", db.getMostHonoured("8", 10).toString());
		assertEquals("{7=2, 5=1}", db.getMostHonoured("8", 2).toString());
		assertEquals("{}", db.getMostHonoured("7", 10).toString());
	}

	@Test
	void canBeDeleted() throws Exception {
		start("a", "2", 1);
		db.deleteHonour("a");
		assertNull(db.getHonour("a"));
		assertEquals(0, db.countStartedHonours("1", 0));
	}

	@Test
	void keepsDataAfterRestart() throws Exception {
		start("a", "2", 2);
		confirm("a", "3", 2000);
		db.setHonourMessage("a", "m1");
		db.addActivity("3", "8", true, 5000);
		db = new Database(dir.toString());
		assertEquals(List.of("3"), db.getHonour("a").confirmations());
		assertEquals("m1", db.getHonour("a").message());
		assertEquals(new Database.Activity(5000, 1), db.getActivity("3", "8"));
	}

	@Test
	void countsOneMessageAMinute() throws Exception {
		for (long time : new long[] { 0, 59_000, 60_000 })
			db.addActivity("3", "8", true, 1_000_000 + time);
		db.addActivity("3", "7", true, 1_000_000);
		assertEquals(new Database.Activity(1_000_000, 2), db.getActivity("3", "8"));
		assertEquals(new Database.Activity(1_000_000, 1), db.getActivity("3", "7"));
		assertNull(db.getActivity("4", "8"));
	}

	@Test
	void commandsOnlyMarkAsSeen() throws Exception {
		db.addActivity("3", "8", false, 1_000_000);
		assertEquals(new Database.Activity(1_000_000, 0), db.getActivity("3", "8"));
		db.addActivity("3", "8", true, 1_000_001);
		assertEquals(new Database.Activity(1_000_000, 1), db.getActivity("3", "8"));
	}
}
