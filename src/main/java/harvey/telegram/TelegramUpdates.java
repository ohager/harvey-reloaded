package harvey.telegram;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.telegram.telegrambots.meta.api.objects.CallbackQuery;
import org.telegram.telegrambots.meta.api.objects.Message;
import org.telegram.telegrambots.meta.api.objects.MessageEntity;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.User;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import harvey.Database;
import harvey.MessageRouter;
import harvey.command.Commands;
import harvey.command.Drops;
import harvey.command.Honours;
import harvey.command.Request;
import harvey.service.HonourService;

/** Turns what Telegram sends into requests, each at most once. */
class TelegramUpdates {

	/** The ID of the bot follows, because each one has its own numbers */
	private static final String LAST_UPDATE = "telegram.lastUpdate:";
	/** After a week without updates Telegram continues with a random number. It repeats updates for a day at most. */
	private static final Duration NUMBERS_VALID = Duration.ofDays(6);
	/** Nobody expects that something happens long after the command, for example if the bot was down */
	private static final Duration MAX_AGE = Duration.ofMinutes(10);
	private static final Pattern COMMAND = Pattern.compile("/(?<name>\\w+)(?:@(?<bot>\\w+))?(?:\\s+(?<rest>.*))?", Pattern.DOTALL);

	private static final Logger log = LoggerFactory.getLogger(TelegramUpdates.class);

	private final Database db;
	private final TelegramApi api;
	private final TelegramMessenger messenger;
	private final Commands commands;
	private final Drops drops;
	private final Honours honours;
	private final HonourService honourService;
	private final TipReceivers receivers;
	private final String botName;
	private final String lastUpdateName;
	private final BiConsumer<String, Exception> errors;
	private final Supplier<Instant> clock;

	/**
	 * @param honourService counts who is active, null if that is not needed
	 * @param errors is told where something unexpected happened
	 */
	TelegramUpdates(Database db, TelegramApi api, TelegramMessenger messenger, Commands commands, Drops drops,
			Honours honours, HonourService honourService, TipReceivers receivers, String botName, String botId,
			BiConsumer<String, Exception> errors, Supplier<Instant> clock) {
		this.db = db;
		this.api = api;
		this.messenger = messenger;
		this.commands = commands;
		this.drops = drops;
		this.honours = honours;
		this.honourService = honourService;
		this.receivers = receivers;
		this.botName = botName;
		lastUpdateName = LAST_UPDATE + botId;
		this.errors = errors;
		this.clock = clock;
	}

	/** Never throws. */
	void handle(Update update) {
		String where = "Telegram update";
		try {
			if(update.getCallbackQuery() != null) {
				click(update.getCallbackQuery());
				return;
			}
			Message message = update.getMessage();
			if(message == null || message.getFrom() == null)
				return;
			// anonymous admins write as the group, with a bot of Telegram as sender. Nobody knows who they are
			boolean isAnonymous = message.getFrom().getIsBot() && message.getSenderChat() != null;
			if(TelegramAccess.ignoreSender(message.getFrom().getIsBot(), isAnonymous))
				return;
			String user = isAnonymous ? MessageRouter.TELEGRAM_PREFIX + message.getSenderChat().getId() : remember(message.getFrom());
			if(!isAnonymous && !message.isUserMessage())
				seen(user, message.getChatId(), TipReceivers.hasContent(message)
						&& !(message.hasText() && message.getText().startsWith("/")), message.getDate() * 1000L);
			if(!message.hasText())
				return;
			Matcher command = COMMAND.matcher(message.getText());
			if(!command.matches() || command.group("bot") != null && !command.group("bot").equalsIgnoreCase(botName))
				return;
			String name = command.group("name").toLowerCase(Locale.ENGLISH);
			if(name.equals("start"))
				name = "help";
			if(!commands.getNames().contains(name))
				return;
			where = "Telegram command /" + name;
			if(isOld(message) || !isNew(update.getUpdateId()))
				return;
			boolean isPrivate = message.isUserMessage();
			TelegramReply reply = new TelegramReply(api, messenger, message.getChatId().toString(),
					isPrivate ? null : message.getMessageId(), user);
			String rejection = TelegramAccess.rejection(commands, name, isAnonymous);
			if(rejection != null) {
				reply.here(harvey.Message.text(rejection));
				return;
			}
			Request request = createRequest(message, user, name, command, isPrivate);
			// there is no private chat with them
			commands.handle(isAnonymous && name.equals("help") ? request.withArgs(List.of("here")) : request, reply);
		}
		catch (Exception e) {
			errors.accept(where, e);
		}
	}

	private void click(CallbackQuery click) throws Exception {
		if(click.getFrom().getIsBot())
			return;
		String answer = null;
		String data = click.getData() == null ? "" : click.getData();
		// only for messages of this chat, nobody else can see them
		String here = click.getMessage() == null ? null : "t:" + click.getMessage().getChatId() + ":";
		if(here != null && data.startsWith(Drops.BUTTON + here))
			answer = messenger.toPlain(drops.click(data.substring(Drops.BUTTON.length()), remember(click.getFrom()),
					click.getMessage().getMessageId().toString()));
		else if(here != null && data.startsWith(Honours.BUTTON + here)) {
			String user = remember(click.getFrom());
			seen(user, click.getMessage().getChatId(), false, clock.get().toEpochMilli());
			answer = messenger.toPlain(honours.click(data.substring(Honours.BUTTON.length()), user,
					click.getMessage().getMessageId().toString()));
		}
		try {
			api.answerClick(click.getId(), answer);
		}
		catch (TelegramApiException e) {
			// Telegram refuses it if the click is too old
			log.warn("could not answer a click: {}", e.getMessage());
		}
	}

	private void seen(String user, long chat, boolean isMessage, long time) {
		if(honourService != null)
			honourService.seen(user, String.valueOf(chat), isMessage, time);
	}

	private String remember(User from) throws Exception {
		String user = MessageRouter.TELEGRAM_PREFIX + from.getId();
		String name = from.getFirstName() + (from.getLastName() == null ? "" : " " + from.getLastName());
		db.setTelegramUser(user, from.getUserName(), name);
		return user;
	}

	private boolean isOld(Message message) {
		boolean isOld = Instant.ofEpochSecond(message.getDate()).plus(MAX_AGE).isBefore(clock.get());
		if(isOld)
			log.info("ignoring an old command in chat {}", message.getChatId());
		return isOld;
	}

	/** Stores the number before the command runs, so that a crash can lose a command but never repeat it. */
	private boolean isNew(int number) throws Exception {
		long now = clock.get().getEpochSecond();
		String last = db.getMisc(lastUpdateName);
		if(last != null) {
			String[] parts = last.split(":");
			if(number <= Long.parseLong(parts[0]) && now - Long.parseLong(parts[1]) < NUMBERS_VALID.toSeconds()) {
				log.info("ignoring the repeated update {}", number);
				return false;
			}
		}
		db.setMisc(lastUpdateName, number + ":" + now);
		return true;
	}

	private Request createRequest(Message message, String user, String name, Matcher command, boolean isPrivate) {
		String chat = message.getChatId().toString();
		String rest = command.group("rest") == null ? "" : command.group("rest").trim();
		TipReceivers.Result found = isPrivate ? new TipReceivers.Result(List.of(), List.of()) : receivers.find(message);
		return new Request(user, chat, chat, isPrivate, false, "t:" + chat + ":" + message.getMessageId(),
				"t:" + chat + ":" + message.getDate() + ":" + message.getMessageId(), name,
				rest.isEmpty() ? List.of() : List.of(rest.split("\\s+")), hideNames(message, command), found.users(), found.unclear(),
				name.equals("joke") && message.getReplyToMessage() != null && message.getReplyToMessage().hasText()
						? message.getReplyToMessage().getText() : "");
	}

	/** @return the text after the command with &lt;@0> instead of names */
	private static String hideNames(Message message, Matcher command) {
		if(command.group("rest") == null)
			return "";
		int start = command.start("rest");
		StringBuilder text = new StringBuilder(command.group("rest"));
		if(message.getEntities() != null)
			message.getEntities().stream()
					.filter(entity -> entity.getType().endsWith("mention") && entity.getOffset() >= start)
					.sorted(Comparator.comparing(MessageEntity::getOffset).reversed())
					.forEach(entity -> text.replace(entity.getOffset() - start, entity.getOffset() - start + entity.getLength(), "<@0>"));
		return text.toString().trim();
	}
}
