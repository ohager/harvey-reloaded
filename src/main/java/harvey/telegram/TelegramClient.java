package harvey.telegram;

import java.io.ByteArrayInputStream;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.telegram.telegrambots.bots.TelegramLongPollingBot;
import org.telegram.telegrambots.meta.api.methods.ActionType;
import org.telegram.telegrambots.meta.api.methods.AnswerCallbackQuery;
import org.telegram.telegrambots.meta.api.methods.ParseMode;
import org.telegram.telegrambots.meta.api.methods.groupadministration.GetChatMember;
import org.telegram.telegrambots.meta.api.methods.send.SendAnimation;
import org.telegram.telegrambots.meta.api.methods.send.SendChatAction;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.methods.updates.GetUpdates;
import org.telegram.telegrambots.meta.api.methods.updatingmessages.EditMessageText;
import org.telegram.telegrambots.meta.api.objects.ChatMember;
import org.telegram.telegrambots.meta.api.objects.InputFile;
import org.telegram.telegrambots.meta.api.objects.Message;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.meta.exceptions.TelegramApiRequestException;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

/** The connection to Telegram. */
class TelegramClient extends TelegramLongPollingBot implements TelegramApi {

	private static final int POLL_SECONDS = 50;
	private static final ObjectMapper JSON = new ObjectMapper();
	private static final Logger log = LoggerFactory.getLogger(TelegramClient.class);

	private final String username;
	private final String token;
	private boolean isWebhookRemoved;

	TelegramClient(String username, String token) {
		this.username = username;
		this.token = token;
	}

	@Override
	public String getBotUsername() {
		return username;
	}

	@Override
	public String getBotToken() {
		return token;
	}

	/** Not used, see {@link TelegramPolling} */
	@Override
	public void onUpdateReceived(Update update) {
		throw new UnsupportedOperationException();
	}

	/** Waits until there are some, but not for ever. Only for a single thread. */
	List<Update> getUpdates(int offset) throws TelegramApiException {
		if(!isWebhookRemoved) {
			// otherwise Telegram refuses to answer
			clearWebhook();
			isWebhookRemoved = true;
		}
		SafeGetUpdates request = new SafeGetUpdates();
		request.setOffset(offset);
		request.setTimeout(POLL_SECONDS);
		request.setAllowedUpdates(List.of("message", "callback_query"));
		return execute(request);
	}

	/** Skips the content of updates that cannot be read, instead of failing for all of them. */
	static class SafeGetUpdates extends GetUpdates {

		@Override
		public ArrayList<Update> deserializeResponse(String answer) throws TelegramApiRequestException {
			JsonNode result = withoutFileSizes(answer).path("result");
			if(!result.isArray())
				return super.deserializeResponse(answer);
			ArrayList<Update> updates = new ArrayList<>();
			for (JsonNode node : result) {
				Update update;
				try {
					update = JSON.treeToValue(node, Update.class);
				}
				catch (JsonProcessingException e) {
					log.warn("skipping update {}: {}", node.path("update_id"), e.getOriginalMessage());
					update = new Update();
					update.setUpdateId(node.path("update_id").intValue());
				}
				updates.add(update);
			}
			return updates;
		}
	}

	/** The library cannot read sizes above 2 GB, and we don't need them. */
	private static JsonNode withoutFileSizes(String answer) throws TelegramApiRequestException {
		try {
			JsonNode root = JSON.readTree(answer);
			for (JsonNode parent : root.findParents("file_size"))
				((ObjectNode) parent).remove("file_size");
			return root;
		}
		catch (JsonProcessingException e) {
			throw new TelegramApiRequestException("Unable to deserialize response", e);
		}
	}

	private static InlineKeyboardMarkup createButton(String text, String data) {
		if(data == null)
			return null;
		InlineKeyboardButton button = new InlineKeyboardButton(text);
		button.setCallbackData(data);
		return new InlineKeyboardMarkup(List.of(List.of(button)));
	}

	static SendMessage createMessage(String chat, Integer replyTo, String html, String buttonText, String buttonData) {
		SendMessage message = new SendMessage(chat, html) {
			@Override
			public Message deserializeResponse(String answer) throws TelegramApiRequestException {
				return super.deserializeResponse(withoutFileSizes(answer).toString());
			}
		};
		message.setParseMode(ParseMode.HTML);
		message.setDisableWebPagePreview(true);
		message.setReplyToMessageId(replyTo);
		if(replyTo != null)
			message.setAllowSendingWithoutReply(true);
		message.setReplyMarkup(createButton(buttonText, buttonData));
		return message;
	}

	@Override
	public int send(String chat, Integer replyTo, String html, String buttonText, String buttonData) throws TelegramApiException {
		return execute(createMessage(chat, replyTo, html, buttonText, buttonData)).getMessageId();
	}

	@Override
	public void sendGif(String chat, Integer replyTo, String html, byte[] gif) throws TelegramApiException {
		SendAnimation message = new SendAnimation(chat, new InputFile(new ByteArrayInputStream(gif), "honour.gif"));
		message.setCaption(html);
		message.setParseMode(ParseMode.HTML);
		message.setReplyToMessageId(replyTo);
		if(replyTo != null)
			message.setAllowSendingWithoutReply(true);
		execute(message);
	}

	static EditMessageText createEdit(String chat, int message, String html, String buttonText, String buttonData) {
		EditMessageText edit = new EditMessageText(html) {
			@Override
			public Serializable deserializeResponse(String answer) throws TelegramApiRequestException {
				return super.deserializeResponse(withoutFileSizes(answer).toString());
			}
		};
		edit.setChatId(chat);
		edit.setMessageId(message);
		edit.setParseMode(ParseMode.HTML);
		edit.setDisableWebPagePreview(true);
		edit.setReplyMarkup(createButton(buttonText, buttonData));
		return edit;
	}

	@Override
	public void edit(String chat, int message, String html, String buttonText, String buttonData) throws TelegramApiException {
		execute(createEdit(chat, message, html, buttonText, buttonData));
	}

	@Override
	public void answerClick(String clickId, String text) throws TelegramApiException {
		AnswerCallbackQuery answer = new AnswerCallbackQuery(clickId);
		answer.setText(text);
		execute(answer);
	}

	@Override
	public void typing(String chat) throws TelegramApiException {
		SendChatAction action = new SendChatAction();
		action.setChatId(chat);
		action.setAction(ActionType.TYPING);
		execute(action);
	}

	@Override
	public String getUsername(long chat, long user) throws TelegramApiException {
		ChatMember member = execute(new GetChatMember(String.valueOf(chat), user));
		if(member.getStatus().equals("left") || member.getStatus().equals("kicked"))
			return null;
		String name = member.getUser().getUserName();
		return name == null ? "" : name;
	}

	@Override
	public boolean isAdmin(long chat, long user) throws TelegramApiException {
		String status = execute(new GetChatMember(String.valueOf(chat), user)).getStatus();
		return status.equals("creator") || status.equals("administrator");
	}
}
