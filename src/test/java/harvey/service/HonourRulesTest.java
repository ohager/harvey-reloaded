package harvey.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Properties;
import java.util.Set;

import org.junit.jupiter.api.Test;

class HonourRulesTest {

	private static Properties conf(String... settings) {
		Properties conf = new Properties();
		for (int i = 0; i < settings.length; i += 2)
			conf.setProperty(settings[i], settings[i + 1]);
		return conf;
	}

	@Test
	void hasDefaults() {
		assertEquals(new HonourRules("HONOUR", Set.of("5"), 5, 3, 30, 14, 50, 365), HonourRules.read(conf("mainServer", "5")));
		assertEquals(Set.of(), HonourRules.read(conf()).tokenCommunities());
	}

	@Test
	void readsAllSettings() {
		assertEquals(new HonourRules("TEST", Set.of("5", "-100"), 2, 4, 10, 0, 1, 0), HonourRules.read(conf("mainServer", " 5 ",
				"t.mainGroup", "-100 ", "honour.ticker", "test", "honour.confirmations", "2", "honour.days", "4", "honour.pauseDays", "10",
				"honour.minDays", "0", "honour.minMessages", "1", "honour.minAccountDays", "0")));
	}

	@Test
	void namesAWrongSetting() {
		for (String[] wrong : new String[][] { { "honour.days", "x" }, { "honour.days", "0" }, { "honour.confirmations", "0" },
				{ "honour.minMessages", "-1" } }) {
			String message = assertThrows(IllegalArgumentException.class, () -> HonourRules.read(conf(wrong))).getMessage();
			assertTrue(message.contains(wrong[0]) && message.contains(wrong[1]), message);
		}
	}
}
