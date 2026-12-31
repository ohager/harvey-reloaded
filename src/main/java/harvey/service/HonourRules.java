package harvey.service;

import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The settings for !honour.
 *
 * @param tokenCommunities where a confirmed honour brings a token
 * @param confirmations how many users have to confirm it
 * @param days how long it can be confirmed
 * @param pauseDays until the same user can be honoured again
 * @param minDays in the community, to honour and to confirm
 * @param minMessages in the community, to honour and to confirm
 * @param minAccountDays age of the account, only to confirm
 */
public record HonourRules(String ticker, Set<String> tokenCommunities, int confirmations, int days, int pauseDays,
		int minDays, int minMessages, int minAccountDays) {

	/** What a user can start in 24 hours */
	public static final int MAX_STARTS = 3;
	public static final int MAX_REASON = 200;

	public static HonourRules read(Properties conf) {
		Set<String> communities = Stream.of("mainServer", "t.mainGroup").map(name -> conf.getProperty(name, "").trim())
				.filter(id -> !id.isEmpty()).collect(Collectors.toUnmodifiableSet());
		return new HonourRules(conf.getProperty("honour.ticker", "HONOUR").trim().toUpperCase(Locale.ENGLISH), communities,
				read(conf, "honour.confirmations", 5, 1), read(conf, "honour.days", 3, 1), read(conf, "honour.pauseDays", 30, 0),
				read(conf, "honour.minDays", 14, 0), read(conf, "honour.minMessages", 50, 0),
				read(conf, "honour.minAccountDays", 365, 0));
	}

	private static int read(Properties conf, String name, int defaultValue, int min) {
		String value = conf.getProperty(name, String.valueOf(defaultValue)).trim();
		try {
			int number = Integer.parseInt(value);
			if(number >= min)
				return number;
		}
		catch (NumberFormatException e) {
			// explained below
		}
		throw new IllegalArgumentException(name + " must be a number from " + min + " on, not '" + value + "'");
	}
}
