package harvey.telegram;

import java.util.Set;

/** Render the anonymous sender with the same mention rules as the Telegram client. */
public final class TelegramPreview {
	private TelegramPreview() {}

	public static String render(String text, String mention, String name, Set<String> commands) {
		var markup = new TelegramMarkup(commands, id -> name);
		return markup.toPlain(text.replace(mention, name == null ? markup.toHtml(mention) : "@" + name));
	}
}
