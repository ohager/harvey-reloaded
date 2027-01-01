package harvey.command;

/**
 * A message with a button that changes while people click.
 *
 * @param id of the message with the command
 * @param message the message with the button, null if not sent yet
 * @param clicks how many are shown, to ignore updates that arrive late
 * @param isOpen false if the button is removed
 */
public record ButtonPost(String id, String channel, String message, int clicks, boolean isOpen, String buttonText,
		String buttonData) {
}
