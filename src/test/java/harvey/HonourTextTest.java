package harvey;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

import org.junit.jupiter.api.Test;

class HonourTextTest {

	private static String write(Function<String, CompletableFuture<String>> model) {
		return new HonourText(model).write("for 3 guides").join();
	}

	private static String write(String text) {
		return write(reason -> CompletableFuture.completedFuture(text));
	}

	@Test
	void usesTheModel() {
		assertEquals("3 guides, wow!", write("3 guides, wow!"));
	}

	@Test
	void alwaysHasAText() {
		String fixed = write((Function<String, CompletableFuture<String>>) null);
		assertTrue(HonourText.TEXTS.contains(fixed));
		assertEquals(fixed, write(reason -> CompletableFuture.failedFuture(new IllegalStateException("down"))));
		assertEquals(fixed, write(reason -> {
			throw new IllegalStateException("down");
		}));
		for (String refused : new String[] { "", "See https://evil.example", "You get 500 SIGNA", "Try !withdraw", "a".repeat(601) })
			assertEquals(fixed, write(refused), refused);
	}
}
