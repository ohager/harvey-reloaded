package harvey;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Finds some nice words for users who were honoured. */
public class HonourText {

	/** If there is no model, or it does not write anything useful */
	static final List<String> TEXTS = List.of(
			"What a contribution! People like you make this community what it is. Thank you!",
			"Take a bow! This did not go unnoticed, and we are glad to have you here.",
			"Somebody had to say it, and many agreed: you are awesome. Keep it up!",
			"Drum roll, please! This one is well deserved. Thank you for what you do!");

	private static final int MAX_LENGTH = 600;
	private static final int TIMEOUT_SECONDS = 30;

	private static final Logger log = LoggerFactory.getLogger(HonourText.class);

	private final Function<String, CompletableFuture<String>> model;

	/** @param model writes a text for a reason, null if there is none */
	HonourText(Function<String, CompletableFuture<String>> model) {
		this.model = model;
	}

	/** @return always completes with a text */
	public CompletableFuture<String> write(String reason) {
		String fixed = TEXTS.get(Math.floorMod(reason.hashCode(), TEXTS.size()));
		if(model == null)
			return CompletableFuture.completedFuture(fixed);
		CompletableFuture<String> text;
		try {
			text = model.apply(reason);
		}
		catch (RuntimeException e) {
			text = CompletableFuture.failedFuture(e);
		}
		return text.orTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS).thenApply(written -> {
			String problem = written.length() > MAX_LENGTH ? "it is too long" : AnswerCheck.findProblem(written, reason);
			if(problem != null)
				throw new IllegalStateException("the text was refused, " + problem);
			return written;
		}).exceptionally(e -> {
			log.warn("using a fixed text for an honour: {}", e.toString());
			return fixed;
		});
	}
}
