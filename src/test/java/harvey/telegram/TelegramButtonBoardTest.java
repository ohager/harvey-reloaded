package harvey.telegram;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import harvey.Message;
import harvey.command.ButtonPost;

class TelegramButtonBoardTest {

	private final FakeApi api = new FakeApi();
	private final ScheduledExecutorService sender = Executors.newSingleThreadScheduledExecutor();
	private final TelegramMarkup markup = new TelegramMarkup(Set.of("bal"), id -> null);
	private final TelegramButtonBoard board = new TelegramButtonBoard(new TelegramMessenger(api, markup, sender), api, markup, sender);

	@AfterEach
	void stop() {
		sender.shutdownNow();
	}

	private static ButtonPost post(String kind, String message) {
		return new ButtonPost("t:-1:7", "-1", message, 1, true, "Click", kind + ":t:-1:7");
	}

	@Test
	void answersTheCommandWithAButton() {
		assertEquals("100", board.show(post("honour", null), Message.text("new")).join());
		assertEquals(List.of("-1 >7: new [honour:t:-1:7]"), api.sent);
	}

	private void waitForMessage() throws Exception {
		long end = System.currentTimeMillis() + 5000;
		while(api.sent.isEmpty() && System.currentTimeMillis() < end)
			Thread.sleep(10);
	}

	@Test
	void celebratesBelowTheHonour() throws Exception {
		board.celebrate(post("honour", "100"), "t.5", Message.text("great"), new byte[3]);
		waitForMessage();
		assertEquals(List.of("-1 >100: great (GIF 3)"), api.sent);
	}

	@Test
	void celebratesWithoutAGifIfItIsRefused() throws Exception {
		api.problems.add(FakeApi.error(400, null));
		board.celebrate(post("honour", "100"), "t.5", Message.text("great"), new byte[3]);
		waitForMessage();
		assertEquals(List.of("-1 >100: great"), api.sent);
	}

	@Test
	void keepsPostsWithTheSameIdApart() throws Exception {
		board.update(post("drop", "100"), Message.text("a drop"));
		board.update(post("honour", "101"), Message.text("an honour"));
		long end = System.currentTimeMillis() + 5000;
		while(api.edits.size() < 2 && System.currentTimeMillis() < end)
			Thread.sleep(10);
		assertEquals(List.of("-1 100: a drop [drop:t:-1:7]", "-1 101: an honour [honour:t:-1:7]"), api.edits);
	}
}
