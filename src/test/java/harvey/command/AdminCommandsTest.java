package harvey.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import harvey.Database;
import harvey.FakeChain;
import harvey.Message;
import harvey.service.AdminService;
import harvey.service.WalletService;

class AdminCommandsTest {

	@TempDir
	Path dir;

	private final FakeReply reply = new FakeReply();
	private Database db;
	private AdminService admin;
	private FakeChain trt;
	private Commands commands;
	private boolean isShutDown;

	@BeforeEach
	void open() throws Exception {
		db = new Database(dir.toString());
		db.changeBalance("2", "TRT", 100);
		trt = new FakeChain(db, "TRT");
		WalletService wallet = new WalletService(db, Map.of("TRT", trt), 5);
		admin = new AdminService(db, wallet, "9", dir);
		commands = new Commands(AdminCommands.create(admin, wallet,
				() -> isShutDown = true, user -> "name of " + user));
	}

	private Message handle(String text) throws Exception {
		reply.here.clear();
		assertTrue(commands.handle(FakeReply.request(text, true, true, List.of(), List.of()), reply));
		return reply.here.isEmpty() ? null : reply.here.get(0);
	}

	@Test
	void isOnlyForTheAdmin() throws Exception {
		for (String name : commands.getNames()) {
			if(name.equals("help"))
				continue;
			reply.here.clear();
			commands.handle(FakeReply.privateRequest(name), reply);
			assertEquals("<@1> yeah, right", reply.text(), name);
		}
	}

	@Test
	void changesABalance() throws Exception {
		assertEquals("give request processed", handle("give 2 -30 trt").text());
		assertEquals(70, db.getBalance("2", "TRT"));
	}

	@Test
	void refusesToGiveWhatIsEarned() throws Exception {
		admin.setEarnedOnly("TRT");
		String answer = handle("give 2 30 trt").text();
		assertEquals(true, answer.startsWith("TRT can only be earned"), answer);
		assertEquals(100, db.getBalance("2", "TRT"));
	}

	@Test
	void showsBalances() throws Exception {
		trt.walletBalance = 130;
		assertEquals("100", handle("total").fields().get(0).text());
		assertEquals("30", handle("excess").fields().get(0).text());
		assertEquals("7, bal: 130", handle("height").fields().get(0).text());
		assertEquals("100; 0", handle("userbal 2").fields().get(0).text());
		assertEquals("2 name of 2 100", handle("topusers TRT 5").fields().get(0).text());
	}

	@Test
	void booksTheExcess() throws Exception {
		trt.walletBalance = 130;
		assertEquals("30", handle("excessfix").fields().get(0).text());
		assertEquals(30, db.getBalance("9", "TRT"));
	}

	@Test
	void sendsADump() throws Exception {
		handle("dump");
		assertEquals(1, reply.files.size());
	}

	@Test
	void shutsDown() throws Exception {
		handle("shutdown");
		assertTrue(isShutDown);
	}
}
