package harvey.discord;

import java.util.concurrent.CompletableFuture;

import harvey.Drop;
import harvey.Message;
import harvey.command.DropBoard;
import harvey.command.Drops;

/** Shows drops on Discord. */
public class DiscordDropBoard implements DropBoard {

	private final DiscordButtonBoard board;

	public DiscordDropBoard(DiscordButtonBoard board) {
		this.board = board;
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
