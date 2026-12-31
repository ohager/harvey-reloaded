package harvey;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SimulatorTest {
	private final Simulator app = new Simulator();

	@Test
	void newSessionStartsFreshWithoutChangingOtherTabs() throws Exception {
		var simulator = new Simulator(new java.util.Random() {
			@Override public int nextInt(int bound) { return 0; }
		});
		var input = new Simulator.Input("Mia", "/joke mining", "", true);
		String first = simulator.respond(input, "tab1").text();
		assertEquals(first, simulator.respond(input, "tab2").text());
		assertNotEquals(first, simulator.respond(input, "tab1").text());
		assertEquals(first, simulator.respond(input, "reset").text());
		assertNotEquals(first, simulator.respond(input, "tab2").text());
	}

	@Test
	void ignoresOtherBotsAndDoesNotMentionAnyoneInUsageHints() throws Exception {
		assertEquals("", app.respond(new Simulator.Input("Mia", "/joke@OtherBot de", "", true)).text());
		for(boolean telegram : new boolean[]{true, false}) {
			String prefix = telegram ? "/" : "!";
			String usage = app.respond(new Simulator.Input("Mia", prefix + "roastme @Alex", "", telegram)).text();
			assertTrue(usage.startsWith("Use "), usage);
			assertFalse(usage.contains("@"));
			assertTrue(app.respond(new Simulator.Input("Mia", prefix + "joke roastme", "", telegram))
					.text().contains(prefix + "roastme"));
		}
	}

	@Test
	void recognizesReplyAndInlineTopics() throws Exception {
		assertEquals("mining", app.respond(new Simulator.Input("Luca", "/joke@HarveyBot de auto", "HDD", true)).topic());
		assertEquals("smart", app.respond(new Simulator.Input("Mia", "!joke auto SmartC", "HDD", false)).topic());
		assertEquals("Zufall", app.respond(new Simulator.Input("Mia", "/joke auto", "", true)).topic());
		assertEquals("", app.respond(new Simulator.Input("Mia", "/joke mining auto HDD", "", true)).topic());
		assertEquals("", app.respond(new Simulator.Input("Mia", "!joke help auto", "SC", false)).topic());
	}

	@Test
	void anonymousGroupAdminCanRoastButCannotAccessBalances() throws Exception {
		var roast = app.respond(new Simulator.Input("Anonym", "/roastme de", "", true));
		assertTrue(roast.text().startsWith("someone "), roast.text());
		assertTrue(roast.diagnostic().contains("Kein Konto nötig"));
		var balance = app.respond(new Simulator.Input("Anonym", "/bal", "", true));
		assertTrue(balance.text().contains("Remain Anonymous"));
		assertTrue(balance.diagnostic().contains("Abgelehnt"));
		assertThrows(IllegalArgumentException.class,
				() -> app.respond(new Simulator.Input("Anonym", "/roastme", "", true, true)));
		assertThrows(IllegalArgumentException.class,
				() -> app.respond(new Simulator.Input("Anonym", "!roastme", "", false)));
	}

	@Test
	void ignoresBotsAndUsesOnlyDemoBalances() throws Exception {
		for(boolean telegram : new boolean[]{true, false}) {
			String prefix = telegram ? "/" : "!";
			assertTrue(app.respond(new Simulator.Input("Harvey", prefix + "joke", "", telegram)).text().isEmpty());
			var balance = app.respond(new Simulator.Input("Mia", prefix + "bal", "", telegram, true));
			assertTrue(balance.text().contains("1000"), balance.text());
			assertTrue(balance.diagnostic().contains("Konto erforderlich"));
			assertTrue(app.respond(new Simulator.Input("Mia", prefix + "roastme", "", telegram, true))
					.text().startsWith("@Mia "));
		}
	}

	@Test
	void usesCallerAndOffersWalletHelp() throws Exception {
		assertTrue(app.respond(new Simulator.Input("Alex", "!roastme de", "", false)).text().startsWith("@Alex "));
		assertTrue(app.respond(new Simulator.Input("Mia", "/help", "", true)).privateText().contains("/roastme"));
		assertTrue(app.respond(new Simulator.Input("Mia", "/withdraw", "", true)).text().contains("incomplete command"));
	}

	private String tg(String user, String text) throws Exception {
		var answer = app.respond(new Simulator.Input(user, text, "", true));
		return answer.text() + answer.privateText();
	}

	private String admin(String text) throws Exception {
		return app.respond(new Simulator.Input("Admin", text, "", false, true)).text();
	}

	@Test
	void localInformationAndMarketFixtures() throws Exception {
		assertEquals("mining", app.respond(new Simulator.Input("Mia", "/ask mining", "", true)).topic());
		assertTrue(tg("Mia", "/ask jokes").contains("/roastme"));
		assertTrue(tg("Mia", "/swap 10 SIGNA for TRT").contains("TRT"));
		assertTrue(tg("Mia", "/staking 1000 TRT").contains("TRT"));
		assertTrue(tg("Mia", "/terms").contains("terms"));
		assertTrue(tg("Mia", "/fees").contains("0.5%"));
		assertTrue(tg("Mia", "/start").contains("/deposit"));
		assertTrue(tg("Mia", "/rain 30 SIGNA").isEmpty());
		assertTrue(admin("!invite").contains("example.invalid"));
	}

	@Test
	void booksTipsAndWithdrawalsInOneSessionOnly() throws Exception {
		assertTrue(tg("Mia", "/tip 10 SIGNA @Luca").contains("@Luca"));
		assertTrue(tg("Luca", "/bal here").contains("1010"));
		assertTrue(tg("Luca", "/history").contains("from @Mia"));
		assertTrue(tg("Mia", "/tip 1 SIGNA @Unknown").contains("Nobody"));
		assertTrue(tg("Mia", "/withdraw S-REAL 5").contains("DEMO"));
		assertTrue(tg("Mia", "/withdraw DEMO 10").contains("9.94"));
		assertTrue(tg("Mia", "/balance here").contains("980"));
		assertTrue(tg("Mia", "/deposit").contains("Testkonto"));
		tg("Mia", "~deposit 100 SIGNA");
		assertTrue(tg("Mia", "/bal here").contains("1080"));
		assertTrue(app.respond(new Simulator.Input("Mia","/bal here","",true), "fresh").text().contains("1000"));
		assertTrue(app.respond(new Simulator.Input("Mia","!bal here","",false)).text().contains("1000"));
	}

	@Test
	void replyTipsAndAnonymousAccessMatchTelegram() throws Exception {
		var reply = new Simulator.Input("Mia", "/tip 2 SIGNA", "Hallo", true, false, "Alex");
		assertTrue(app.respond(reply).text().contains("@Alex"));
		assertTrue(tg("Alex", "/bal here").contains("1002"));
		assertTrue(tg("Anonym", "/tip 10 SIGNA @Alex").contains("Remain Anonymous"));
		assertTrue(tg("Anonym", "/ask jokes").contains("/joke"));
		assertTrue(tg("Anonym", "/help").contains("/fees"));
		assertTrue(app.respond(new Simulator.Input("Luca", "/bal", "", true)).privateText().contains("1000"));
		assertTrue(tg("Luca", "/withdraw DEMO 0").contains("Auszahlung"));
		assertFalse(tg("Luca", "/bal here").contains("SIGNA"));
	}

	@Test
	void evictsOldSessionsAndKeepsOtherTabsRunningAfterShutdown() throws Exception {
		admin("!shutdown");
		for(int i = 1; i <= 12; i++)
			assertTrue(app.respond(new Simulator.Input("Mia", "/bal here", "", true), "tab" + i).text().contains("1000"));
		assertTrue(tg("Mia", "/bal here").contains("1000"));
	}

	@Test
	void dropPaysOnceAndRefundsTheRest() throws Exception {
		var drop = app.respond(new Simulator.Input("Mia","/drop 30 SIGNA 2","",true));
		assertNotNull(drop.drop(), drop.text());
		String click = "~claim " + drop.drop();
		assertTrue(tg("Mia", click).contains("own drop"));
		assertTrue(tg("Luca", click).contains("You got"));
		assertTrue(tg("Luca", click).contains("already"));
		assertTrue(tg("Luca", "/bal here").contains("1015"));
		var expired = app.respond(new Simulator.Input("Mia", "~advance", "", true));
		assertTrue(expired.updates().getFirst().text().contains("went back"));
		assertFalse(expired.updates().getFirst().open());
		assertTrue(expired.now() >= drop.updates().getFirst().expires());
		assertTrue(tg("Mia", "/bal here").contains("985"));
		assertTrue(tg("Alex", click).contains("over"));
	}

	@Test
	void discordPermissionsRainAndDemoAdmin() throws Exception {
		assertTrue(app.respond(new Simulator.Input("Mia","!rain 30 SIGNA 100","",false)).text().contains("raining"));
		assertTrue(app.respond(new Simulator.Input("Gast","~welcome","",false)).text().contains("BOOKED"));
		assertTrue(app.respond(new Simulator.Input("Mia","!shutdown","",false,true)).text().contains("yeah"));
		assertTrue(app.respond(new Simulator.Input("Admin","!shutdown","",false)).text().contains("yeah"));
		for(String command : java.util.List.of("!total","!userbal 1","!height","!topusers SIGNA 3","!excess",
				"!excessfix","!give 1 5 SIGNA","!bot !bal")) {
			var result = admin(command);
			assertTrue(!result.isBlank() && !result.contains("Testfehler"), command + result);
		}
		var dump = app.respond(new Simulator.Input("Admin","!dump","",false,true));
		assertNotNull(dump.archive(), dump.text());
		assertTrue(admin("!shutdown").contains("shutting down"));
		assertTrue(admin("!bal").isBlank());
	}

	private Simulator.Answer send(String user, String text, boolean tg) throws Exception {
		return app.respond(new Simulator.Input(user, text, "", tg));
	}

	private DemoSession.Balance balance(String user, boolean tg) throws Exception {
		return send("Mia", "~sync", tg).balances().stream().filter(b -> b.user().equals(user)).findFirst().orElseThrow();
	}

	@Test
	void tokenWithdrawalRequiresNativeFeeAndCreditsTreasury() throws Exception {
		tg("Gast", "~deposit 10 TRT");
		assertTrue(tg("Gast", "/withdraw DEMO 10 TRT").contains("0.01 SIGNA"));
		assertEquals("10", balance("Gast", true).trt());
		assertEquals("2000", balance("Harvey", false).trt());
		tg("Gast", "~deposit 0.01 SIGNA");
		assertTrue(tg("Gast", "/withdraw DEMO 10 TRT").contains("9.95 TRT"));
		assertEquals(new DemoSession.Balance("Gast", "0", "0"), balance("Gast", true));
		assertEquals("2000.05", balance("Harvey", false).trt());
	}

	@Test
	void fractionalFeeRoundsOnceAndPreservesExcess() throws Exception {
		String before = admin("!excess");
		assertTrue(tg("Mia", "/withdraw DEMO 1.000002 SIGNA").contains("0.98500199"));
		assertEquals("1000.00500001", balance("Harvey", false).signa());
		tg("Mia", "/withdraw DEMO 10 TRT");
		assertEquals(before, admin("!excess"));
	}

	@Test
	void tipRejectsMailAndUnclearRecipientsWithoutPartialPayment() throws Exception {
		for(boolean telegram : new boolean[]{true, false}) {
			send("Mia", (telegram ? "/" : "!") + "tip 5 SIGNA test@Luca.com", telegram);
			assertEquals("1000", balance("Luca", telegram).signa());
		}
		tg("Mia", "/tip 5 SIGNA @Harvey");
		tg("Mia", "/tip 5 SIGNA @Alex @Harvey");
		for(String author : java.util.List.of("Harvey", "Anonym"))
			app.respond(new Simulator.Input("Mia", "/tip 5 SIGNA", "Hi", true, false, author));
		assertEquals("1000", balance("Mia", true).signa());
	}

	@Test
	void dropUpdatesOriginalUntilLastClaimAndStaysInItsRoom() throws Exception {
		var start = send("Mia", "/drop 10 SIGNA 2", true);
		String click = "~claim " + start.drop();
		assertTrue(start.updates().getFirst().open());
		assertFalse(start.updates().getFirst().text().contains("<t:"));
		assertTrue(send("Luca", click, false).updates().isEmpty());
		var first = send("Luca", click, true);
		assertNull(first.drop());
		assertTrue(first.updates().getFirst().text().contains("1 of 2 left"));
		assertFalse(first.text().contains("1 of 2 left"));
		var last = send("Alex", click, true).updates().getFirst();
		assertEquals(start.drop(), last.id());
		assertFalse(last.open());
		assertFalse(tg("Alex", "/history").contains("<t:"));
	}

	@Test
	void adminDiagnosticsAndBadInput() throws Exception {
		for(String command : java.util.List.of("!total", "!bot !bal", "!shutdown"))
			assertTrue(send("Mia", command, false).diagnostic().contains("Abgelehnt"));
		assertTrue(admin("!give").contains("!give USER"));
		assertTrue(tg("Gast", "~deposit abc SIGNA").contains("Betrag"));
		assertEquals("0", balance("Gast", true).signa());
	}

	@Test
	void simulatedEventsDoNotCountAsRainActivity() throws Exception {
		for(String event : java.util.List.of("~advance", "~welcome", "~deposit 1 TRT", "~claim missing", "~sync"))
			send("Gast", event, false);
		var rain = send("Mia", "!rain 10 SIGNA 2", false);
		assertTrue(rain.text().contains("@Alex"), rain.text());
		assertFalse(rain.text().contains("@Gast"));
	}
}
