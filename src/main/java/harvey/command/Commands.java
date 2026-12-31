package harvey.command;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import harvey.Message;

/** The commands of one platform. */
public class Commands {

	private static final String ADMIN = "🔧 Admin";

	private record Group(String title, List<String> commands) {
	}

	/** The order in the help */
	private static final List<Group> GROUPS = List.of(
			new Group("💰 Your coins", List.of("bal", "deposit", "withdraw", "history", "fees")),
			new Group("🎁 Share", List.of("tip", "drop", "rain", "honour")),
			new Group("🌱 Signum", List.of("ask", "swap", "staking", "joke")),
			new Group("🤖 About me", List.of("help", "terms", "invite")),
			new Group("📌 Other", List.of()));

	private final List<Command> commands;
	private final Map<String, Command> byName = new LinkedHashMap<>();

	/** The command help is added here. */
	public Commands(List<Command> commands) {
		this.commands = new ArrayList<>(commands);
		this.commands.add(Command.forEveryone(new Command.Help("!help [here]",
				"this list, with `here` in the channel"), this::showHelp, "help"));
		for (Command command : this.commands) {
			for (String name : command.names()) {
				if(byName.put(name, command) != null)
					throw new IllegalArgumentException("there are two commands with the name " + name);
			}
		}
	}

	public Set<String> getNames() {
		return Collections.unmodifiableSet(byName.keySet());
	}

	/** @return false for a command that works without knowing who asks */
	public boolean needsAccount(String name) {
		return byName.get(name).needsAccount();
	}

	/** @return false if there is no such command */
	public boolean handle(Request request, Reply reply) throws Exception {
		Command command = byName.get(request.command().toLowerCase(Locale.ENGLISH));
		if(command == null)
			return false;
		if(command.isAdminOnly() && !(request.isAdmin() && request.isPrivate()))
			reply.here(Message.text(request.mention() + " yeah, right"));
		else
			command.execute(request, reply);
		return true;
	}

	private void showHelp(Request request, Reply reply) {
		Message message = Message.of("🤖 How can I help you?", null);
		Set<Command> left = new LinkedHashSet<>(commands);
		left.removeIf(command -> command.help() == null || command.isAdminOnly());
		for (Group group : GROUPS) {
			List<Command> found = group.commands.isEmpty() ? List.copyOf(left)
					: group.commands.stream().map(byName::get).filter(left::contains).toList();
			left.removeAll(found);
			message = addToHelp(message, group.title, found);
		}
		if(request.isAdmin() && request.isPrivate())
			message = addToHelp(message, ADMIN, commands.stream().filter(command -> command.isAdminOnly() && command.help() != null).toList());
		message = message.withFooter("[Brackets] are optional. TICKER is a coin like SIGNA or TRT.");
		if(request.isPrivate() || isHere(request)) {
			reply.here(message);
			return;
		}
		reply.privately(message).thenAccept(sent -> reply.here(Message.text(request.mention()
				+ (sent ? " check the DM I just sent you." : " I could not send you a private message, try `!help here`."))));
	}

	private static Message addToHelp(Message message, String title, List<Command> commands) {
		if(commands.isEmpty())
			return message;
		return message.withField(title, commands.stream().map(command -> {
			String[] syntax = command.help().syntax().split(" ", 2);
			return "**" + syntax[0] + "**" + (syntax.length > 1 ? " `" + syntax[1] + "`" : "") + ": " + command.help().text();
		}).collect(Collectors.joining("\n")), false);
	}

	static boolean isHere(Request request) {
		return !request.args().isEmpty() && request.args().get(0).equals("here");
	}
}
