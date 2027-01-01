package harvey.telegram;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import harvey.MessageRouter;
import harvey.service.Members;

/** What Telegram tells about its users, which is not much. A community is a group. */
class TelegramMembers implements Members {

	private static final Logger log = LoggerFactory.getLogger(TelegramMembers.class);

	private final TelegramApi api;
	private final long botId;
	private final AccountAge age;

	TelegramMembers(TelegramApi api, long botId, AccountAge age) {
		this.api = api;
		this.botId = botId;
		this.age = age;
	}

	@Override
	public Long getJoined(String community, String user) {
		return null;
	}

	@Override
	public boolean isAccountCreatedBefore(String user, long time) {
		return age.isCreatedBefore(Long.parseLong(user.substring(MessageRouter.TELEGRAM_PREFIX.length())), time);
	}

	/** They are never among the mentioned users, see {@link TipReceivers} */
	@Override
	public boolean isBot(String community, String user) {
		return false;
	}

	@Override
	public boolean seesAllMessages(String community) {
		try {
			return api.isAdmin(Long.parseLong(community), botId);
		}
		catch (TelegramApiException e) {
			log.warn("could not check if I am an admin of chat {}: {}", community, e.getMessage());
			return false;
		}
	}
}
