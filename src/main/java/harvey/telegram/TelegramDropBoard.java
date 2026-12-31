package harvey.telegram;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ScheduledExecutorService;

import harvey.Drop;
import harvey.Message;
import harvey.command.DropBoard;
import harvey.command.Drops;

/** Shows drops on Telegram. */
class TelegramDropBoard implements DropBoard {

	static final long PAUSE_MILLIS = TelegramButtonBoard.PAUSE_MILLIS;

	private final TelegramButtonBoard board;

	TelegramDropBoard(TelegramButtonBoard board) {
		this.board = board;
	}

	TelegramDropBoard(TelegramMessenger messenger, TelegramApi api, TelegramMarkup markup, ScheduledExecutorService sender) {
		this(new TelegramButtonBoard(messenger, api, markup, sender));
	}

	@Override
	public CompletableFuture<String> show(Drop drop, Message message) {
		return board.show(Drops.toPost(drop), message);
	}

	@Override
	public void update(Drop drop, Message message) {
		board.update(Drops.toPost(drop), message);
	}
}
