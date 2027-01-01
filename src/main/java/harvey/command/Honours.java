package harvey.command;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import harvey.Honour;
import harvey.Message;
import harvey.service.HonourRules;
import harvey.service.HonourService;
import harvey.service.HonourService.Result;
import harvey.service.HonourService.Status;

/** Connects the rules for !honour with the messages that show it. */
public class Honours {

	/** Data of the button, the ID of the honour follows */
	public static final String BUTTON = "honour:";
	public static final String BUTTON_TEXT = "👏 I agree";

	private static final Logger log = LoggerFactory.getLogger(Honours.class);

	private final HonourService service;
	private final HonourRules rules;
	private final LongSupplier clock;
	private final Consumer<Honour> onConfirmed;
	private final Function<String, CompletableFuture<String>> honourText;
	private final byte[] gif;
	private final Map<String, ButtonBoard> boards = new LinkedHashMap<>();

	/**
	 * @param clock time in milliseconds
	 * @param onConfirmed is called once for each honour that enough users confirmed
	 * @param honourText writes some nice words about a reason
	 */
	public Honours(HonourService service, HonourRules rules, LongSupplier clock, Consumer<Honour> onConfirmed,
			Function<String, CompletableFuture<String>> honourText) {
		this.service = service;
		this.rules = rules;
		this.clock = clock;
		this.onConfirmed = onConfirmed;
		this.honourText = honourText;
		try (InputStream input = Honours.class.getResourceAsStream("/honour.gif")) {
			gif = input.readAllBytes();
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** @param idPrefix honours whose ID starts with it are shown there, the longest one wins */
	public synchronized void addBoard(String idPrefix, ButtonBoard board) {
		boards.put(idPrefix, board);
	}

	private synchronized ButtonBoard findBoard(String id) {
		String best = null;
		for (String prefix : boards.keySet()) {
			if(id.startsWith(prefix) && (best == null || prefix.length() > best.length()))
				best = prefix;
		}
		return boards.get(best);
	}

	/** @return the reason without anything that would change how our message looks, or mention somebody */
	static String clean(String reason) {
		return reason.replaceAll("<[@#][^>]*>", " ").replaceAll("[*`\\[\\]<>|~@]", "").replaceAll("\\s+", " ").trim();
	}

	/** @param reason see {@link #clean(String)} */
	public Result start(String id, String operationId, String community, String channel, String giver, String receiver,
			String reason) throws Exception {
		Result result = service.start(id, operationId, community, channel, giver, receiver, reason, clock.getAsLong());
		if(result.status() != Status.DONE)
			return result;
		try {
			findBoard(id).show(toPost(result.honour()), describe(result.honour())).whenComplete((message, error) -> {
				if(error != null)
					delete(id, error);
				else
					setMessage(id, message);
			});
		}
		catch (RuntimeException e) {
			// for example if we may not write in this channel
			delete(id, e);
		}
		return result;
	}

	private void setMessage(String id, String message) {
		try {
			service.setMessage(id, message);
		}
		catch (Exception e) {
			log.error("could not store the message of honour {}", id, e);
		}
	}

	private void delete(String id, Throwable reason) {
		log.warn("honour {} could not be shown: {}", id, reason.toString());
		try {
			service.delete(id);
		}
		catch (Exception e) {
			log.error("could not delete honour {}", id, e);
		}
	}

	/**
	 * Confirms it for this user. Never throws.
	 *
	 * @param messageId the message with the button
	 * @return the answer for this user only
	 */
	public String click(String id, String user, String messageId) {
		try {
			Result result = service.confirm(id, user, clock.getAsLong());
			Honour honour = result.honour();
			if(honour != null && honour.message() == null) {
				// clicked before we knew the message
				service.setMessage(id, messageId);
				honour = service.get(id);
			}
			if(result.status() == Status.DONE || result.status() == Status.CONFIRMED)
				update(honour);
			if(result.status() == Status.CONFIRMED) {
				reportConfirmed(honour);
				celebrate(honour);
			}
			return answer(result, honour);
		}
		catch (Exception e) {
			log.error("could not handle a click for honour {}", id, e);
			return "Something went wrong, please try again.";
		}
	}

	private void reportConfirmed(Honour honour) {
		try {
			onConfirmed.accept(honour);
		}
		catch (RuntimeException e) {
			log.error("could not finish honour {}", honour.id(), e);
		}
	}

	/** A message of its own, because nobody is notified if the old one changes. Never throws. */
	private void celebrate(Honour honour) {
		try {
			honourText.apply(honour.reason()).thenAccept(text -> showCelebration(honour, text)).exceptionally(e -> {
				log.error("could not celebrate honour {}", honour.id(), e);
				return null;
			});
		}
		catch (RuntimeException e) {
			log.error("could not celebrate honour {}", honour.id(), e);
		}
	}

	private void showCelebration(Honour honour, String text) {
		int times;
		try {
			times = service.count(honour.community(), honour.receiver());
		}
		catch (Exception e) {
			throw new IllegalStateException(e);
		}
		String receiver = "<@" + honour.receiver() + ">";
		Message message = Message.of("🏆 A round of applause!", "👏 " + receiver + " 👏\n\n" + clean(text) + "\n\n<@" + honour.giver()
				+ "> said: \"" + honour.reason() + "\"\n" + describeConfirmed(honour))
				.withFooter((honour.hasToken() ? "+1 " + rules.ticker() + ", " : "") + "honoured " + count(times, "time") + " here");
		findBoard(honour.id()).celebrate(toPost(honour), honour.receiver(), message, gif);
	}

	private static String describeConfirmed(Honour honour) {
		return honour.confirmations().isEmpty() ? "" : "Confirmed by "
				+ honour.confirmations().stream().map(user -> "<@" + user + ">").collect(Collectors.joining(" "));
	}

	private String answer(Result result, Honour honour) {
		return switch (result.status()) {
			case DONE -> "Thanks! " + honour.confirmations().size() + " of " + honour.needed() + ".";
			case CONFIRMED -> "Thanks, that was the last one needed!";
			case ALREADY_CONFIRMED -> "You already confirmed this.";
			case INVOLVED -> "This one is about you, or from you. Let the others decide.";
			case NOT_YET -> "Not yet: you need " + describeMissing(result) + " here.";
			case ACCOUNT_TOO_NEW -> "Your account has to be " + describeAge(rules.minAccountDays()) + " old to confirm.";
			default -> "Too late, this is over.";
		};
	}

	/** @return like "3 more days and 1 more message" */
	static String describeMissing(Result result) {
		String days = result.missingDays() == 0 ? "" : result.missingDays() + " more " + (result.missingDays() == 1 ? "day" : "days");
		String messages = result.missingMessages() == 0 ? ""
				: result.missingMessages() + " more " + (result.missingMessages() == 1 ? "message" : "messages");
		return days + (days.isEmpty() || messages.isEmpty() ? "" : " and ") + messages;
	}

	static String describeAge(int days) {
		return "at least " + (days == 365 ? "a year" : count(days, "day"));
	}

	static String count(long number, String word) {
		return number + " " + word + (number == 1 ? "" : "s");
	}

	/** Ends old ones, also those that expired while the bot was down. Never throws. */
	public void endExpired() {
		try {
			for (Honour honour : service.endExpired(clock.getAsLong()))
				update(honour);
		}
		catch (Exception e) {
			log.error("could not end old honours, trying again in a minute", e);
		}
	}

	private static ButtonPost toPost(Honour honour) {
		return new ButtonPost(honour.id(), honour.channel(), honour.message(), honour.confirmations().size(), honour.isOpen(),
				BUTTON_TEXT, BUTTON + honour.id());
	}

	private void update(Honour honour) {
		ButtonBoard board = findBoard(honour.id());
		if(board == null || honour.message() == null)
			return;
		try {
			board.update(toPost(honour), describe(honour));
		}
		catch (Exception e) {
			log.warn("could not update honour {}: {}", honour.id(), e.toString());
		}
	}

	private Message describe(Honour honour) throws Exception {
		String giver = "<@" + honour.giver() + ">";
		String receiver = "<@" + honour.receiver() + ">";
		String reason = "\"" + honour.reason() + "\"";
		String confirmed = describeConfirmed(honour);
		String counted = honour.confirmations().size() + " of " + honour.needed();
		return switch (honour.state()) {
			case OPEN -> Message.of("🏆 Honour for someone great!", giver + " honours " + receiver + ": " + reason + "\n\n"
					+ (confirmed.isEmpty() ? "" : confirmed + "\n") + counted + ", ends <t:" + honour.expires() / 1000 + ":R>");
			case CONFIRMED -> Message.of("🏆 Honour confirmed!", receiver
					+ (honour.hasToken() ? " earned **1 " + rules.ticker() + "** and" : "") + " was honoured "
					+ count(service.count(honour.community(), honour.receiver()), "time") + " here.\n"
					+ giver + " said: " + reason + "\n\n" + confirmed);
			case ENDED -> Message.of("🏆 Honour ended", giver + " honoured " + receiver + ": " + reason + "\n\n"
					+ counted + ". Not enough people confirmed it in time.");
		};
	}
}
