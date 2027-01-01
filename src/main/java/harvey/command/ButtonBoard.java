package harvey.command;

import java.util.concurrent.CompletableFuture;

import harvey.Message;

/** Shows messages with a button on a platform. */
public interface ButtonBoard {

	/** @return completes with the ID of the message, or fails if it could not be shown */
	CompletableFuture<String> show(ButtonPost post, Message message);

	/** Shows the new state, without the button if it is over. Never throws. */
	void update(ButtonPost post, Message message);

	/**
	 * Shows a new message with a picture in the same channel, without waiting for it.
	 *
	 * @param user the only one who is notified
	 */
	void celebrate(ButtonPost post, String user, Message message, byte[] gif);
}
