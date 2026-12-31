package harvey.telegram;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import harvey.telegram.AccountAge.Entry;

class AccountAgeTest {

	private static long at(String day) {
		return Instant.parse(day + "T00:00:00Z").toEpochMilli();
	}

	private static Entry entry(long id, String day) {
		return new Entry(id, LocalDate.parse(day));
	}

	/** IDs are not given out in order, so one new account with a low ID counts more than old ones with a high ID */
	@Test
	void refusesInDoubt() {
		AccountAge age = new AccountAge(List.of(entry(10, "2020-01-01"), entry(20, "2026-01-01"), entry(30, "2025-01-01"),
				entry(40, "2026-06-01")));
		assertTrue(age.isCreatedBefore(19, at("2025-06-01")));
		assertFalse(age.isCreatedBefore(20, at("2025-06-01")));
		assertFalse(age.isCreatedBefore(29, at("2025-06-01")));
		assertTrue(age.isCreatedBefore(29, at("2026-03-01")));
	}

	@Test
	void refusesIdsAboveAllKnownOnes() {
		AccountAge age = new AccountAge(List.of(entry(10, "2020-01-01"), entry(20, "2021-01-01")));
		assertTrue(age.isCreatedBefore(20, at("2030-01-01")));
		assertFalse(age.isCreatedBefore(21, at("2030-01-01")));
	}

	@Test
	void hasRealData() {
		AccountAge age = AccountAge.load();
		long time = at("2025-12-31");
		assertTrue(age.isCreatedBefore(7944928679L, time));
		for (long id : new long[] { 7944928680L, 8000000000L, 9999999999L })
			assertFalse(age.isCreatedBefore(id, time), String.valueOf(id));
		assertEquals(235, age.size());
	}
}
