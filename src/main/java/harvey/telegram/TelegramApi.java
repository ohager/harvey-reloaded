package harvey.telegram;

import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

/** The few calls to Telegram that we need. */
interface TelegramApi {

	/**
	 * @param replyTo the message that is answered, or null
	 * @param buttonData null for no button
	 * @return the number of the new message
	 */
	int send(String chat, Integer replyTo, String html, String buttonText, String buttonData) throws TelegramApiException;

	/** @param html shown below the picture, up to 1024 characters */
	void sendGif(String chat, Integer replyTo, String html, byte[] gif) throws TelegramApiException;

	/** @param buttonData null to remove the button */
	void edit(String chat, int message, String html, String buttonText, String buttonData) throws TelegramApiException;

	/** @param text shown only to the user that clicked, up to 200 characters, null for nothing */
	void answerClick(String clickId, String text) throws TelegramApiException;

	void typing(String chat) throws TelegramApiException;

	/** @return the current username, empty if there is none, null if the user is not in this chat */
	String getUsername(long chat, long user) throws TelegramApiException;

	boolean isAdmin(long chat, long user) throws TelegramApiException;
}
