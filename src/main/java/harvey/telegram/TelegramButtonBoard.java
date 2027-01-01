package harvey.telegram;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.meta.exceptions.TelegramApiRequestException;

import harvey.Message;
import harvey.command.ButtonBoard;
import harvey.command.ButtonPost;

/** Shows messages with a button on Telegram. Many clicks are shown together, because edits are limited. */
class TelegramButtonBoard implements ButtonBoard {

	/** Between two edits of a message, Telegram accepts about 20 messages a minute in a group */
	static final long PAUSE_MILLIS = 4000;
	private static final int MAX_TRIES = 5;

	private static final Logger log = LoggerFactory.getLogger(TelegramButtonBoard.class);

	private static class State {
		ButtonPost post;
		Message message;
		boolean isScheduled;
		long lastEdit;
		int problems;
	}

	private final TelegramMessenger messenger;
	private final TelegramApi api;
	private final TelegramMarkup markup;
	private final ScheduledExecutorService sender;
	/** By the data of the button, because a drop and an honour can have the same ID */
	private final Map<String, State> states = new HashMap<>();

	TelegramButtonBoard(TelegramMessenger messenger, TelegramApi api, TelegramMarkup markup, ScheduledExecutorService sender) {
		this.messenger = messenger;
		this.api = api;
		this.markup = markup;
		this.sender = sender;
	}

	@Override
	public CompletableFuture<String> show(ButtonPost post, Message message) {
		// the ID is t:CHAT:MESSAGE
		Integer command = Integer.valueOf(post.id().substring(post.id().lastIndexOf(':') + 1));
		return messenger.sendTo(post.channel(), command, message, post.buttonText(), post.buttonData())
				.thenApply(String::valueOf);
	}

	@Override
	public void celebrate(ButtonPost post, String user, Message message, byte[] gif) {
		// the mention in the text notifies the user
		Integer honour = post.message() == null ? null : Integer.valueOf(post.message());
		sender.execute(() -> {
			try {
				api.sendGif(post.channel(), honour, markup.render(message).get(0), gif);
			}
			catch (TelegramApiRequestException e) {
				// refused, for example because pictures are not allowed there
				log.warn("celebrating {} without a picture: {}", post.buttonData(), e.toString());
				messenger.sendTo(post.channel(), honour, message, null, null);
			}
			catch (TelegramApiException | RuntimeException e) {
				// maybe it was sent, so never twice
				log.warn("could not celebrate {}: {}", post.buttonData(), e.toString());
			}
		});
	}

	@Override
	public synchronized void update(ButtonPost post, Message message) {
		State state = states.computeIfAbsent(post.buttonData(), id -> new State());
		// clicks and the end can arrive in another order
		if(state.post != null && (!state.post.isOpen() || state.post.clicks() > post.clicks() && post.isOpen()))
			return;
		state.post = post;
		state.message = message;
		schedule(state, state.lastEdit + PAUSE_MILLIS - now());
	}

	private static long now() {
		return System.nanoTime() / 1_000_000;
	}

	private synchronized void schedule(State state, long millis) {
		if(state.isScheduled)
			return;
		state.isScheduled = true;
		sender.schedule(() -> edit(state), state.lastEdit == 0 ? 0 : Math.max(0, millis), TimeUnit.MILLISECONDS);
	}

	private void edit(State state) {
		ButtonPost post;
		Message message;
		synchronized(this) {
			post = state.post;
			message = state.message;
		}
		long pause = 0;
		try {
			api.edit(post.channel(), Integer.parseInt(post.message()), markup.render(message).get(0),
					post.isOpen() ? post.buttonText() : null, post.isOpen() ? post.buttonData() : null);
		}
		catch (TelegramApiException e) {
			if(++state.problems < MAX_TRIES)
				pause = TelegramMessenger.getPause(e, state.problems);
			if(pause == 0)
				log.warn("could not update {}: {}", post.buttonData(), e.getMessage());
		}
		catch (RuntimeException e) {
			log.warn("could not update {}: {}", post.buttonData(), e.toString());
		}
		finish(state, post, pause);
	}

	/** @param retrySeconds 0 if the edit does not have to be repeated */
	private synchronized void finish(State state, ButtonPost shown, long retrySeconds) {
		// the pause starts now, because an edit can take a while
		state.isScheduled = false;
		state.lastEdit = now();
		if(retrySeconds > 0) {
			schedule(state, TimeUnit.SECONDS.toMillis(retrySeconds));
			return;
		}
		state.problems = 0;
		if(state.post != shown)
			// changed in the meantime
			schedule(state, PAUSE_MILLIS);
		else if(!shown.isOpen())
			states.remove(shown.buttonData());
	}
}
