package harvey.telegram;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.telegram.telegrambots.meta.api.objects.Message;
import org.telegram.telegrambots.meta.api.objects.MessageEntity;
import org.telegram.telegrambots.meta.api.objects.User;

import harvey.Database;
import harvey.MessageRouter;

/** Finds out who gets a tip. Rather asks again than pays the wrong person. */
class TipReceivers {

	/** Sends the posts of a channel to its group */
	private static final long CHANNEL_POSTS = 777000;

	private static final Pattern NAME = Pattern.compile("(?<!\\S)@\\S+");

	private static final Logger log = LoggerFactory.getLogger(TipReceivers.class);

	interface Members {
		/** @return the current username, empty if there is none, null if the user is not in this chat */
		String getUsername(long chat, long user) throws Exception;
	}

	/** @param unclear names that could not be assigned to a user */
	record Result(List<String> users, List<String> unclear) {
	}

	private final Database db;
	private final Members members;

	TipReceivers(Database db, Members members) {
		this.db = db;
		this.members = members;
	}

	/** @return the mentioned users, or without a mention the author of the message that is replied to */
	Result find(Message message) {
		Result result = new Result(new ArrayList<>(), new ArrayList<>());
		if(message.getEntities() != null) {
			for (MessageEntity entity : message.getEntities()) {
				String text = message.getText().substring(entity.getOffset(), entity.getOffset() + entity.getLength());
				if(entity.getType().equals("text_mention"))
					add(entity.getUser(), text, result);
				else if(entity.getType().equals("mention"))
					addName(message.getChatId(), text, result);
			}
		}
		addUnknownNames(message, result);
		Message original = message.getReplyToMessage();
		if(result.users.isEmpty() && result.unclear.isEmpty() && original != null && original.getFrom() != null
				&& hasContent(original))
			add(original.getFrom(), original.getFrom().getFirstName(), result);
		return result;
	}

	/** Telegram does not mark names that cannot exist, but somebody was meant by them. */
	private static void addUnknownNames(Message message, Result result) {
		Matcher name = NAME.matcher(message.getText());
		while(name.find()) {
			int start = name.start();
			if(message.getEntities() == null || message.getEntities().stream().noneMatch(entity ->
					entity.getOffset() <= start && start < entity.getOffset() + entity.getLength()))
				result.unclear.add(name.group());
		}
	}

	/** In groups with topics, each message seems to be a reply to the notice that the topic was created. */
	static boolean hasContent(Message message) {
		return message.hasText() || message.getCaption() != null || message.hasPhoto() || message.hasSticker()
				|| message.hasVoice() || message.hasVideo() || message.hasVideoNote() || message.hasAudio()
				|| message.hasDocument() || message.hasAnimation() || message.hasPoll() || message.hasLocation();
	}

	private static void add(User user, String name, Result result) {
		if(user == null || Boolean.TRUE.equals(user.getIsBot()) || user.getId() == CHANNEL_POSTS)
			result.unclear.add(name);
		else
			result.users.add(MessageRouter.TELEGRAM_PREFIX + user.getId());
	}

	private void addName(long chat, String mention, Result result) {
		String name = mention.substring(1);
		try {
			String user = db.findTelegramUser(name);
			// names can move to other people without us seeing it
			if(user != null && name.equalsIgnoreCase(members.getUsername(chat,
					Long.parseLong(user.substring(MessageRouter.TELEGRAM_PREFIX.length()))))) {
				result.users.add(user);
				return;
			}
		}
		catch (Exception e) {
			log.warn("could not check the name {}: {}", name, e.getMessage());
		}
		result.unclear.add(mention);
	}
}
