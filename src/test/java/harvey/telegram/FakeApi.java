package harvey.telegram;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;

import org.telegram.telegrambots.meta.api.objects.ApiResponse;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.meta.exceptions.TelegramApiRequestException;

/** Records what would be sent to Telegram. */
class FakeApi implements TelegramApi {

	final List<String> sent = Collections.synchronizedList(new ArrayList<>());
	final List<String> edits = Collections.synchronizedList(new ArrayList<>());
	final List<Long> editTimes = Collections.synchronizedList(new ArrayList<>());
	final List<String> answers = Collections.synchronizedList(new ArrayList<>());
	/** Thrown by the next calls */
	final Deque<TelegramApiException> problems = new ArrayDeque<>();
	int nextMessage = 100;
	/** How long the next edit takes */
	volatile long slowEditMillis;

	static TelegramApiException error(int code, Integer retryAfter) {
		try {
			ApiResponse<?> response = new com.fasterxml.jackson.databind.ObjectMapper().readValue("{\"ok\":false,\"error_code\":"
					+ code + ",\"description\":\"no\"" + (retryAfter == null ? "" : ",\"parameters\":{\"retry_after\":" + retryAfter + "}")
					+ "}", ApiResponse.class);
			return new TelegramApiRequestException("no", response);
		}
		catch (java.io.IOException e) {
			throw new IllegalStateException(e);
		}
	}

	private synchronized void fail() throws TelegramApiException {
		if(!problems.isEmpty())
			throw problems.poll();
	}

	@Override
	public synchronized int send(String chat, Integer replyTo, String html, String buttonText, String buttonData) throws TelegramApiException {
		fail();
		sent.add(chat + (replyTo == null ? "" : " >" + replyTo) + ": " + html + (buttonData == null ? "" : " [" + buttonData + "]"));
		return nextMessage++;
	}

	@Override
	public synchronized void sendGif(String chat, Integer replyTo, String html, byte[] gif) throws TelegramApiException {
		fail();
		sent.add(chat + (replyTo == null ? "" : " >" + replyTo) + ": " + html + " (GIF " + gif.length + ")");
	}

	@Override
	public void edit(String chat, int message, String html, String buttonText, String buttonData) throws TelegramApiException {
		fail();
		java.util.concurrent.locks.LockSupport.parkNanos(slowEditMillis * 1_000_000);
		slowEditMillis = 0;
		editTimes.add(System.nanoTime() / 1_000_000);
		edits.add(chat + " " + message + ": " + html + (buttonData == null ? "" : " [" + buttonData + "]"));
	}

	@Override
	public void answerClick(String clickId, String text) {
		answers.add(clickId + ": " + text);
	}

	@Override
	public void typing(String chat) {
	}

	@Override
	public String getUsername(long chat, long user) {
		return null;
	}

	boolean isAdmin = true;

	@Override
	public boolean isAdmin(long chat, long user) throws TelegramApiException {
		fail();
		return isAdmin;
	}
}
