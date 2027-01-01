package harvey.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import harvey.Database;
import harvey.FakeChain;
import harvey.service.AdminService.UserBalance;

class AdminServiceTest {

	@TempDir
	Path dir;

	private Database db;
	private FakeChain trt;
	private AdminService admin;

	@BeforeEach
	void open() throws Exception {
		db = new Database(dir.toString());
		trt = new FakeChain(db, "TRT");
		admin = new AdminService(db, new WalletService(db, Map.of("TRT", trt), 5), "9", dir);
		admin.give("1", trt, 100, "discord:1:2:give");
	}

	@Test
	void changesBalanceAndHistoryAlike() throws Exception {
		admin.give("1", trt, -30, "discord:1:3:give");
		assertEquals(List.of(new UserBalance(trt, 70, 70)), admin.getUserBalances("1"));
	}

	@Test
	void neverMakesABalanceNegative() throws Exception {
		assertThrows(Exception.class, () -> admin.give("1", trt, -101, "discord:1:3:give"));
		assertEquals(List.of(new UserBalance(trt, 100, 100)), admin.getUserBalances("1"));
	}

	@Test
	void onlyTakesATokenThatIsEarned() throws Exception {
		admin.setEarnedOnly("TRT");
		assertFalse(admin.give("1", trt, 1, "discord:1:3:give"));
		assertEquals(100, db.getBalance("1", "TRT"));
		assertTrue(admin.give("1", trt, -30, "discord:1:4:give"));
		assertEquals(70, db.getBalance("1", "TRT"));
	}

	@Test
	void movesTheExcessToTheBotAccount() throws Exception {
		trt.walletBalance = 130;
		assertEquals(Map.of(trt, 100L), admin.getTotals());
		assertEquals(Map.of(trt, 30L), admin.getExcess());
		assertEquals(Map.of(trt, 30L), admin.fixExcess("discord:1:4:fix"));
		assertEquals(Map.of(trt, 0L), admin.getExcess());
		assertEquals(30, db.getBalance("9", "TRT"));
	}

	@Test
	void showsTheHighestBalancesFirst() throws Exception {
		admin.give("2", trt, 300, "a");
		admin.give("3", trt, 200, "b");
		assertEquals(List.of(Map.entry("2", 300L), Map.entry("3", 200L)), List.copyOf(admin.getTopUsers("TRT", 2).entrySet()));
	}

	@Test
	void dumpsTheDatabase() throws Exception {
		Path dump = admin.dump();
		assertTrue(dump.toString().endsWith(".zip") && Files.size(dump) > 0);
	}
}
