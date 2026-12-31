package harvey.discord;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;

import org.junit.jupiter.api.Test;

class DiscordMembersTest {

	private static long at(String time) {
		return Instant.parse(time).toEpochMilli();
	}

	/** The example in the documentation of Discord, from 2016-04-30 11:18:25.796 */
	@Test
	void readsTheAgeOfAnAccountFromItsId() {
		assertTrue(DiscordMembers.isCreatedBefore("175928847299117063", at("2016-04-30T11:18:26Z")));
		assertFalse(DiscordMembers.isCreatedBefore("175928847299117063", at("2016-04-30T11:18:25Z")));
		assertFalse(DiscordMembers.isCreatedBefore("harvey", at("2026-01-01T00:00:00Z")));
	}
}
