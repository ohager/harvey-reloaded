package harvey.service;

/** What only the platform knows about its users. Times are in milliseconds. */
public interface Members {

	/** @return when the user joined, null if the platform does not tell */
	Long getJoined(String community, String user);

	/** @return false if in doubt */
	boolean isAccountCreatedBefore(String user, long time);

	boolean isBot(String community, String user);

	/** @return false if we cannot count the messages of the users */
	boolean seesAllMessages(String community);
}
