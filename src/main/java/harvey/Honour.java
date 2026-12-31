package harvey;

import java.util.List;

/**
 * Somebody did something great, and the community confirms it.
 *
 * @param id of the message with the command
 * @param message the message with the button, null if not sent yet
 * @param ended time in milliseconds, 0 while it is open
 * @param expires time in milliseconds after which it cannot be confirmed anymore
 * @param needed how many users have to confirm it
 * @param hasToken true if the receiver got a token for it
 * @param confirmations users that confirmed it, in the order of their clicks
 */
public record Honour(String id, String community, String channel, String message, String giver, String receiver,
		String reason, long started, long ended, long expires, int needed, State state, boolean hasToken,
		List<String> confirmations) {

	public enum State {
		OPEN, CONFIRMED,
		/** not enough users confirmed it in time */
		ENDED
	}

	public boolean isOpen() {
		return state == State.OPEN;
	}
}
