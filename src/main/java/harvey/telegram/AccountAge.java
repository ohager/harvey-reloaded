package harvey.telegram;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

/**
 * Estimates from the ID of an account if it is old. Telegram does not tell its age, and the IDs are not given out
 * strictly in order. In doubt an account is not old.
 */
class AccountAge {

	private static final String FILE = "/telegram-ids.txt";

	/** An account of which we know when it was created */
	record Entry(long id, LocalDate created) {
	}

	private final List<Entry> known;
	private final long highest;

	AccountAge(List<Entry> known) {
		this.known = known;
		highest = known.stream().mapToLong(Entry::id).max().orElse(0);
	}

	static AccountAge load() {
		try (InputStream input = AccountAge.class.getResourceAsStream(FILE)) {
			if(input == null)
				throw new IllegalStateException(FILE + " is missing");
			return new AccountAge(new String(input.readAllBytes(), StandardCharsets.UTF_8).lines()
					.filter(line -> !line.isBlank() && !line.startsWith("#")).map(line -> {
						String[] parts = line.trim().split("\\s+");
						return new Entry(Long.parseLong(parts[0]), LocalDate.parse(parts[1]));
					}).toList());
		}
		catch (IOException e) {
			throw new IllegalStateException("could not read " + FILE, e);
		}
	}

	int size() {
		return known.size();
	}

	/** @return true if no account that was created later is known to have such a low ID */
	boolean isCreatedBefore(long id, long time) {
		return id <= highest && known.stream()
				.filter(entry -> entry.created.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() > time)
				.allMatch(entry -> id < entry.id);
	}
}
