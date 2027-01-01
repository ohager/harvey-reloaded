package harvey.command;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import harvey.Honour;
import harvey.Message;
import harvey.command.Command.Help;
import harvey.service.HonourRules;
import harvey.service.HonourService;
import harvey.service.HonourService.Result;
import harvey.service.HonourService.Status;

/** The command to honour users that did something great. */
public class HonourCommands {

	private static final Logger log = LoggerFactory.getLogger(HonourCommands.class);
	private static final String EXAMPLE = "\n`!honour @user for the great guide`";
	private static final int MOST_HONOURED = 10;

	private final Honours honours;
	private final HonourService service;
	private final HonourRules rules;

	private HonourCommands(Honours honours, HonourService service, HonourRules rules) {
		this.honours = honours;
		this.service = service;
		this.rules = rules;
	}

	public static List<Command> create(Honours honours, HonourService service, HonourRules rules) {
		HonourCommands commands = new HonourCommands(honours, service, rules);
		return List.of(Command.of(new Help("!honour @user REASON", "praise someone, the others confirm it"), commands::honour,
				"honour", "honor"));
	}

	private static void answer(Request request, Reply reply, String text) {
		reply.here(Message.text(request.mention() + " " + text));
	}

	private void honour(Request request, Reply reply) throws Exception {
		if(request.isPrivate()) {
			reply.here(Message.text("You cannot honour someone with a DM, use an open channel"));
			return;
		}
		if(!rules.tokenCommunities().contains(request.community()))
			// to find the ID for t.mainGroup
			log.info("no tokens for honours in community {}", request.community());
		if(!request.unclear().isEmpty()) {
			answer(request, reply, "I don't know who this is: " + String.join(", ", request.unclear())
					+ "\nPlease reply to a message of this user instead.");
			return;
		}
		// in a reply the author of the other message is mentioned, but not named in the text
		if(request.rawText().trim().equalsIgnoreCase("top")) {
			showMostHonoured(request, reply);
			return;
		}
		if(request.mentioned().isEmpty()) {
			if(request.args().isEmpty())
				showCount(request, reply);
			else
				answer(request, reply, "who is it? Try something like:" + EXAMPLE);
			return;
		}
		String reason = Honours.clean(request.rawText());
		if(request.mentioned().stream().distinct().count() > 1)
			answer(request, reply, "please honour one person at a time:" + EXAMPLE);
		else if(reason.isEmpty())
			answer(request, reply, "please tell us why:" + EXAMPLE);
		else if(reason.length() > HonourRules.MAX_REASON)
			answer(request, reply, "this is a bit long, " + HonourRules.MAX_REASON + " characters are the maximum.");
		else {
			Result result = honours.start(request.messageId(), request.operationId("honour"), request.community(), request.room(),
					request.user(), request.mentioned().get(0), reason);
			if(result.status() != Status.DONE)
				answer(request, reply, explain(result, request.mentioned().get(0)));
		}
	}

	private static String explain(Result result, String receiver) {
		Honour open = result.honour();
		return switch (result.status()) {
			case YOURSELF -> "nice try, but others have to honour you.";
			case BOT -> "bots only do their job. Honour a human!";
			case BLIND -> "I have to be an admin of this group for that, because I count how active people are.";
			case NOT_YET -> "not yet: you need " + Honours.describeMissing(result) + " here.";
			case ALREADY_OPEN -> "somebody was faster: <@" + open.giver() + "> already honours <@" + receiver
					+ ">, please confirm it there. It ends <t:" + open.expires() / 1000 + ":R>.";
			case TOO_EARLY -> "<@" + receiver + "> was honoured not long ago. This is possible again from <t:"
					+ result.possibleFrom() / 1000 + ":d> on.";
			case TOO_MANY -> "you can honour " + HonourRules.MAX_STARTS + " people a day, please continue tomorrow.";
			default -> "this is not possible.";
		};
	}

	private void showCount(Request request, Reply reply) throws Exception {
		answer(request, reply, "you were honoured " + Honours.count(service.count(request.community(), request.user()), "time")
				+ " here.\nDid someone do something great? Write `!honour @user for the great guide`, and "
				+ Honours.count(rules.confirmations(), "other") + " have to agree. See `!honour top` for the most honoured.");
	}

	private void showMostHonoured(Request request, Reply reply) throws Exception {
		Map<String, Integer> users = service.getMostHonoured(request.community(), MOST_HONOURED);
		if(users.isEmpty()) {
			reply.here(Message.text("Nobody yet, be the first to honour someone."));
			return;
		}
		List<String> names = List.copyOf(users.keySet());
		reply.here(Message.of("🏆 Most honoured here", names.stream()
				.map(user -> names.indexOf(user) + 1 + ". <@" + user + ">: " + users.get(user)).collect(Collectors.joining("\n"))));
	}
}
