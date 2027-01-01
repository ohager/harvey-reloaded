package harvey.discord;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import javax.annotation.Nonnull;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import harvey.Honour;
import harvey.command.ActiveUsers;
import harvey.command.Commands;
import harvey.command.Drops;
import harvey.command.Honours;
import harvey.command.Request;
import harvey.service.HonourService;
import harvey.service.TippingService;
import harvey.service.TippingService.Result;
import harvey.service.WalletService;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.entities.ChannelType;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.MessageType;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.entities.TextChannel;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.events.guild.member.GuildMemberJoinEvent;
import net.dv8tion.jda.api.events.interaction.ButtonClickEvent;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.exceptions.ErrorResponseException;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.requests.ErrorResponse;
import net.dv8tion.jda.api.requests.GatewayIntent;
import net.dv8tion.jda.api.utils.MemberCachePolicy;

/** Translates between Discord and the shared commands. */
public class DiscordBot extends ListenerAdapter implements ActiveUsers {

	private static final Logger log = LoggerFactory.getLogger(DiscordBot.class);

	private final JDA jda;
	private final String admin;
	private final String mainServer;

	private BiConsumer<String, Exception> errors;
	private TippingService tipping;
	private WalletService wallet;
	private Drops drops;
	private Honours honours;
	private HonourService honourService;
	/** null until everything is ready */
	private volatile Commands commands;

	/** @param mainServer the server with welcome tips */
	public DiscordBot(String token, String admin, String mainServer) throws Exception {
		this.admin = admin;
		this.mainServer = mainServer;
		jda = JDABuilder.createDefault(token,
				GatewayIntent.GUILD_MESSAGES,
				GatewayIntent.GUILD_MEMBERS,
				GatewayIntent.DIRECT_MESSAGES)
				.setAutoReconnect(true)
				.setMemberCachePolicy(MemberCachePolicy.ALL)
				.addEventListeners(this)
				.setLargeThreshold(50)
				.build();
	}

	public JDA getJda() {
		return jda;
	}

	/**
	 * Everything that arrives before is ignored.
	 *
	 * @param errors is told where something unexpected happened
	 */
	public void start(Commands commands, Drops drops, Honours honours, HonourService honourService, TippingService tipping,
			WalletService wallet, BiConsumer<String, Exception> errors) {
		this.errors = errors;
		this.drops = drops;
		this.honours = honours;
		this.honourService = honourService;
		this.tipping = tipping;
		this.wallet = wallet;
		this.commands = commands;
	}

	@Override
	public void onMessageReceived(@Nonnull MessageReceivedEvent event) {
		boolean isPrivate = event.isFromType(ChannelType.PRIVATE);
		log.debug("[{}] ({}): {}", isPrivate ? "PM" : event.getGuild().getName(), event.getAuthor().getId(),
				event.getMessage().getContentDisplay());

		if(event.getAuthor().isBot() || commands == null)
			return;
		DiscordCommand command = DiscordCommand.parse(event.getMessage().getContentDisplay(), event.getMessage().getContentRaw());
		MessageType type = event.getMessage().getType();
		if(!isPrivate && !event.isWebhookMessage() && (type == MessageType.DEFAULT || type == MessageType.INLINE_REPLY))
			honourService.seen(event.getAuthor().getId(), event.getGuild().getId(), command == null, System.currentTimeMillis());
		if(command == null)
			return;

		DiscordReply reply = new DiscordReply(event);
		try {
			boolean isAdmin = event.getAuthor().getId().equals(admin);
			if(command.isAsBot() && !(isAdmin && isPrivate)) {
				reply.here(harvey.Message.text(event.getAuthor().getAsMention() + " yeah, right"));
				return;
			}
			String user = command.isAsBot() ? jda.getSelfUser().getId() : event.getAuthor().getId();
			String room = event.getChannel().getId();
			List<String> mentioned = isPrivate ? List.of()
					: DiscordCommand.findNamed(event.getMessage().getMentionedMembers().stream().map(Member::getId).toList(),
							event.getMessage().getContentRaw());
			commands.handle(new Request(user, isPrivate ? room : event.getGuild().getId(), room, isPrivate, isAdmin,
					event.getMessageId(), "discord:" + room + ":" + event.getMessageId(), command.name(), command.args(),
					command.rawText(), mentioned, List.of(),
					command.name().equalsIgnoreCase("joke") && event.getMessage().getReferencedMessage() != null
							? event.getMessage().getReferencedMessage().getContentRaw() : ""), reply);
		}
		catch (Exception e) {
			errors.accept("command !" + command.name(), e);
		}
	}

	@Override
	public void onButtonClick(@Nonnull ButtonClickEvent event) {
		String button = event.getComponentId();
		boolean isHonour = button.startsWith(Honours.BUTTON);
		if(!isHonour && !button.startsWith(Drops.BUTTON) || event.getUser().isBot() || commands == null)
			return;
		// Discord wants an answer within 3 seconds
		event.deferEdit().queue(null, error -> log.warn("could not confirm a click: {}", error.toString()));
		String user = event.getUser().getId();
		String answer = isHonour ? honours.click(button.substring(Honours.BUTTON.length()), user, event.getMessageId())
				: drops.click(button.substring(Drops.BUTTON.length()), user, event.getMessageId());
		event.getHook().sendMessage(answer).setEphemeral(true).queue(null,
				error -> log.warn("could not answer a click: {}", error.toString()));
	}

	/**
	 * Shows on the main server that somebody was honoured. Never throws.
	 *
	 * @param role the ID of the role, empty for none
	 * @param operator is told if it does not work
	 */
	public void giveRole(Honour honour, String role, Consumer<String> operator) {
		if(role.isEmpty() || !honour.community().equals(mainServer))
			return;
		Consumer<Throwable> failed = error -> {
			if(error instanceof ErrorResponseException response && response.getErrorResponse() == ErrorResponse.UNKNOWN_MEMBER)
				log.info("no role for {}, not on the server anymore", honour.receiver());
			else {
				log.warn("could not give {} the role {}: {}", honour.receiver(), role, error.toString());
				operator.accept("I could not give " + honour.receiver() + " the role from honour.role: " + error.getMessage()
						+ ". I need the permission Manage Roles, and my own role must be above this one. Please give it by hand.");
			}
		};
		try {
			Guild guild = jda.getGuildById(mainServer);
			Role found = guild == null ? null : guild.getRoleById(role);
			if(found == null)
				throw new IllegalArgumentException("there is no role " + role + " on the main server");
			guild.addRoleToMember(honour.receiver(), found).queue(done -> log.info("{} got the role {}", honour.receiver(), role), failed);
		}
		catch (RuntimeException e) {
			failed.accept(e);
		}
	}

	@Override
	public void onGuildMemberJoin(@Nonnull GuildMemberJoinEvent event) {
		Guild guild = event.getGuild();
		if(event.getMember().getUser().isBot() || !guild.getId().equals(mainServer) || commands == null)
			return;
		try {
			TextChannel channel = guild.getDefaultChannel();
			Result result = tipping.welcome(event.getMember().getId(), "discord:" + channel.getId() + ":0:welc");
			String mention = event.getMember().getAsMention();
			switch (result.status()) {
				case BOOKED -> channel.sendMessage("Welcome " + mention + ", you just got **"
						+ wallet.formatAmount(wallet.findChain("SIGNA").getTicker(), result.amountEach())
						+ "**! Check your balance with the `!bal` command.").queue();
				case ALREADY_KNOWN -> channel.sendMessage("Welcome " + mention + "! We met once, didn't we?").queue();
				case NOT_ENOUGH_BALANCE -> new DiscordMessenger(jda).send(admin, harvey.Message.text(
						"I'm out of balance for welcome tips, fill the bot's account with SIGNA"));
				default -> {
				}
			}
		}
		catch (Exception e) {
			errors.accept("welcome tip", e);
		}
	}

	@Override
	public List<String> find(String room, int messages) throws Exception {
		TextChannel channel = jda.getTextChannelById(room);
		if(channel == null)
			throw new Exception("cannot read the messages of channel " + room);
		Set<String> users = new LinkedHashSet<>();
		channel.getIterableHistory().stream().limit(messages).map(Message::getAuthor).filter(author -> !author.isBot())
				.forEach(author -> users.add(author.getId()));
		// only users that still exist can receive something
		List<String> existing = new ArrayList<>();
		for (String user : users) {
			try {
				existing.add(jda.retrieveUserById(user).complete().getId());
			}
			catch (RuntimeException e) {
				log.warn("cannot get user {}: {}", user, e.getMessage());
			}
		}
		return existing;
	}

	/** @return the name for the operator, like harvey#1234 */
	public String getUserName(String id) {
		try {
			User user = jda.retrieveUserById(id).complete();
			return user.getAsTag();
		}
		catch (RuntimeException e) {
			// also for accounts that are not from Discord
			return "null-user";
		}
	}

	/** @param isAsBot true if the operator wants to use the account of the bot */
	record DiscordCommand(boolean isAsBot, String name, List<String> args, String rawText) {

		/**
		 * @param mentioned as Discord reports them, with the author of the message that is replied to
		 * @param raw the text with the IDs of the users
		 * @return who is named in the text, or if nobody is, the author of the other message
		 */
		static List<String> findNamed(List<String> mentioned, String raw) {
			List<String> named = mentioned.stream().filter(user -> raw.contains("<@" + user + ">") || raw.contains("<@!" + user + ">"))
					.toList();
			return named.isEmpty() ? mentioned : named;
		}

		/**
		 * @param text with the names of mentioned users
		 * @param raw with their IDs
		 * @return null if this is no command
		 */
		static DiscordCommand parse(String text, String raw) {
			boolean isAsBot = text.matches("(?s)!bot\\s+!.*");
			if(isAsBot)
				text = text.replaceFirst("!bot\\s+", "");
			if(!text.matches("(?s)!\\S.*"))
				return null;
			String[] words = text.substring(1).split("\\s+");
			return new DiscordCommand(isAsBot, words[0], Arrays.asList(words).subList(1, words.length),
					raw.replaceFirst("^(!bot\\s+)?!\\S+\\s*", ""));
		}
	}
}
