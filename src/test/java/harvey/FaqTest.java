package harvey;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;

class FaqTest {

	private static final String TEXT = "A comment\n## a: comment\n\n# Harvey\n\n## deposit: How do I deposit?\n= add coins\nUse `!deposit`.\nThe minimum is {mindeposit}.\n"
			+ "\n## safe: Is it safe?\r\nMostly.\r\n### de: Ist es sicher?\r\nMeistens.\r\n+ deposit\r\n";

	private static final Map<String, String> VALUES = Map.of("mindeposit", "5", "confirmations", "4", "minutes", "16",
			"withdrawfee", "0.5", "admin", "<@1>");

	/** Only for measuring. Do not adjust the search or the file to these, or the result means nothing. */
	static final String[] NEW_QUESTIONS = { "build: i'm a python developer, can i do something with signum", "build: wo gibt es tutorials für entwickler",
				"build: my startup idea needs a blockchain, where do i begin", "build: gibt es eine testumgebung", "build: wie schreibe ich einen smart contract",
				"binance: binance when", "binance: kommt signa mal auf eine große börse wie binance", "mining: is it still worth mining signa",
				"mining: ich habe 20 tb festplatten rumliegen, kann ich damit minen", "mining: what is commitment", "wallets: how do i get a signa address",
				"wallets: brauche ich eine wallet", "wallets: is there a wallet for windows", "nft: kann ich meine bilder als nft verkaufen", "nft: do nfts exist on signum",
				"exchanges: how to sell my signa for usd", "exchanges: warum ist bitmart weg", "exchanges: kann ich signa mit euro kaufen",
				"swap: where can i trade tokens", "swap: was ist trt wert", "special: tell me the story of burstcoin", "special: was sind die vorteile von signum",
				"new: i just joined the server, what is going on here", "new: wofür ist harvey da",
				"deposit: send coins to the bot", "deposit: wie lade ich mein konto auf", "waiting: deposit pending for hours", "waiting: wann kommt meine einzahlung an",
				"memo: i put the wrong text in the memo", "memo: einzahlung ohne memo gemacht", "withdraw: how can i get my signa out of harvey", "withdraw: ich will alles abheben",
				"fees: is there a fee for withdrawing", "fees: kostet tippen was", "tip: how to tip multiple people", "tip: wie schicke ich einem freund signa",
				"rain: what is rain", "rain: ich möchte coins verlosen", "balance: how many trt do i own", "balance: wie ist mein kontostand",
				"staking: what do i earn if i stake", "staking: wo kann ich meine token staken", "safe: is harvey trustworthy", "safe: was passiert wenn harvey gehackt wird",
				"help: i need to talk to a human", "help: transaktion hängt, wer hilft mir" };

	private final Faq faq = new Faq(TEXT, Map.of("mindeposit", "5 SIGNA"));

	@Test
	void listsTheQuestions() {
		assertEquals("💬 Ask me anything", faq.answer("").title());
		String text = faq.answer("").text();
		assertTrue(text.contains("\n**Harvey:** `deposit` · `safe`\n"), text);
		assertTrue(text.contains("`!ask deposit`"), text);
		assertFalse(text.contains("comment"), text);
	}

	@Test
	void answersAQuestion() {
		assertEquals(new Faq.Reply("deposit", "How do I deposit?", "Use `!deposit`.\nThe minimum is 5 SIGNA.", false), faq.answer(" Deposit "));
		assertEquals(new Faq.Reply("safe", "Is it safe?", "Mostly.\n\n🔗 Related: `!ask deposit`", false), faq.answer("safe"));
	}

	private static final Faq LONG = new Faq("# 🌱 Signum\n## a: 🏷️ What is it?\n= about a\nShort.\n- one\n---\nLong 42.\n+ b\n## b: 🌱 And b?\nOnly this.", Map.of());

	@Test
	void showsTheLongTextOnlyIfAsked() {
		assertEquals(new Faq.Reply("a", "🏷️ What is it?", "Short.\n• one\n\n📖 More: `!ask a more`\n🔗 Related: `!ask b`", false), LONG.answer("a"));
		for (String input : new String[] { "a more", " A  More ", "a mehr" }) {
			assertEquals(new Faq.Reply("a", "🏷️ What is it?", "Long 42.\n\n🔗 Related: `!ask b`", false), LONG.answer(input), input);
			assertFalse(LONG.isFreeQuestion(input));
		}
		assertEquals(LONG.answer("b"), LONG.answer("b more"));
	}

	/** Always takes the version with this number, or the last one */
	private static Random always(int version) {
		return new Random() {
			@Override
			public int nextInt(int bound) {
				return Math.min(version, bound - 1);
			}
		};
	}

	private static final String VERSIONS = "# Fun\n## a: Why?\nOne.\n***\nTwo.\n***\nThree.\n### de: Warum?\nEins.\n***\nZwei.";

	@Test
	void picksOneOfTheVersions() {
		String[] english = { "One.", "Two.", "Three.", "Three." };
		String[] german = { "Eins.", "Zwei.", "Zwei.", "Zwei." };
		for (int i = 0; i < english.length; i++) {
			assertEquals(english[i], new Faq(VERSIONS, Map.of(), always(i)).answer("a").text());
			assertEquals(german[i], new Faq(VERSIONS, Map.of(), always(i)).reply("hm", rater(Map.of("a", 1.0), "de"), null).join().text());
		}
	}

	@Test
	void neverShowsTheSameVersionTwiceInARow() {
		Faq versions = new Faq(VERSIONS, Map.of(), new Random(1));
		Set<String> seen = new HashSet<>();
		for (boolean isRated : new boolean[] { false, true }) {
			String last = "";
			for (int i = 0; i < 50; i++) {
				String text = isRated ? versions.reply("hm", rater(Map.of("a", 1.0), "en"), null).join().text() : versions.answer("a").text();
				assertFalse(text.equals(last), text);
				seen.add(text);
				last = text;
			}
		}
		assertEquals(Set.of("One.", "Two.", "Three."), seen);
	}

	@Test
	void theFunTopicsHaveSeveralVersionsWithTheWarnings() throws Exception {
		for (String topic : new String[] { "binance", "moon", "lambo", "dead" }) {
			for (String language : new String[] { "en", "de" }) {
				Set<String> texts = new HashSet<>();
				for (int i = 0; i < 3; i++)
					texts.add(Faq.load(null, VALUES, always(i)).reply("hm", rater(Map.of(topic, 1.0), language), null).join().text());
				assertEquals(3, texts.size(), topic + " " + language);
				for (String text : texts) {
					if(topic.equals("moon"))
						assertTrue(text.contains(language.equals("en") ? "obody knows" : "iemand weiß"), text);
					if(topic.equals("lambo"))
						assertTrue(text.contains("⚠️"), text);
				}
			}
		}
	}

	@Test
	void writesWithAllFacts() {
		Faq.Reply reply = LONG.reply("hm", rater(Map.of("a", 1.0), "de"), (question, facts) -> {
			assertEquals("What is it?\nShort.\n- one\nLong 42.", facts);
			return CompletableFuture.completedFuture("Kurz:\n- 42");
		}).join();
		// the title is not in the language of the answer
		assertEquals(new Faq.Reply("a", null, "Kurz:\n• 42\n\n📖 Mehr: `!ask a more`\n🔗 Mehr dazu: `!ask b`", true), reply);
	}

	@Test
	void doesNotUseEmojisForTheSearch() {
		assertEquals(Map.of("a", "What is it? about a", "b", "And b?"), LONG.getTopics());
	}

	@Test
	void findsWordsInTheQuestion() {
		assertEquals(faq.answer("deposit"), faq.answer("how do i deposit"));
	}

	@Test
	void showsTheListIfNothingFits() {
		assertEquals(faq.answer(""), faq.answer("lambo"));
	}

	private Faq.Reply ask(String question, Map<String, Double> rating) {
		return faq.reply(question, rater(rating, "en"), null).join();
	}

	private static Faq.Rater rater(Map<String, Double> rating, String language) {
		return (text, topics) -> CompletableFuture.completedFuture(new Faq.Rating(rating, language));
	}

	private Faq.Reply askWriter(String topic, String language, Faq.Writer writer) {
		return faq.reply("hm", rater(Map.of(topic, 1.0), language), writer).join();
	}

	@Test
	void writesTheAnswer() {
		Faq.Reply reply = askWriter("deposit", "de", (question, facts) -> {
			assertEquals("hm", question);
			assertTrue(facts.contains("How do I deposit?") && facts.contains("The minimum is 5 SIGNA."), facts);
			return CompletableFuture.completedFuture("Nimm `!deposit`, mindestens 5 SIGNA.");
		});
		assertEquals(new Faq.Reply("deposit", null, "Nimm `!deposit`, mindestens 5 SIGNA.", true), reply);
	}

	@Test
	void showsTheOriginalIfTheWrittenAnswerIsNotFine() {
		Faq.Reply original = faq.answer("deposit");
		assertEquals(original, askWriter("deposit", "de", (question, facts) -> CompletableFuture.completedFuture("Nimm https://evil.com")));
		assertEquals(original, askWriter("deposit", "de", (question, facts) -> CompletableFuture.failedFuture(new Exception("offline"))));
		assertEquals(original, askWriter("deposit", "de", (question, facts) -> { throw new IllegalStateException("broken"); }));
	}

	@Test
	void neverRewritesATranslatedTopic() {
		Faq.Writer writer = (question, facts) -> { throw new AssertionError("asked for " + facts); };
		assertEquals(new Faq.Reply("safe", "Ist es sicher?", "Meistens.\n\n🔗 Mehr dazu: `!ask deposit`", false), askWriter("safe", "de", writer));
		assertEquals(faq.answer("safe"), askWriter("safe", "en", writer));
		assertEquals(faq.answer("safe"), askWriter("safe", "other", writer));
		assertFalse(faq.answer("safe").text().contains("Meistens"));
	}

	@Test
	void noticesShortGermanQuestions() {
		for (String question : new String[] { "wann binance?", "Wo wallet", "ist das safe" })
			assertTrue(faq.reply(question, rater(Map.of("safe", 1.0), "en"), null).join().text().contains("Meistens"), question);
		for (String question : new String[] { "when binance", "was my deposit lost", "is it safe", "what does wann mean" })
			assertFalse(faq.reply(question, rater(Map.of("safe", 1.0), "en"), null).join().text().contains("Meistens"), question);
	}

	@Test
	void knowsWhatNeedsARating() {
		assertTrue(faq.isFreeQuestion("how do i deposit"));
		assertFalse(faq.isFreeQuestion(" Deposit "));
		assertFalse(faq.isFreeQuestion(" "));
	}

	@Test
	void topicsAboutMoneyAreNeverRewritten() throws Exception {
		for (int version = 0; version < 3; version++) {
			Faq included = Faq.load(null, VALUES, always(version));
			for (String topic : "deposit waiting memo withdraw fees safe help binance moon lambo dead wallets".split(" ")) {
				Faq.Reply reply = included.reply("hm", rater(Map.of(topic, 1.0), "de"),
						(question, facts) -> { throw new AssertionError(topic); }).join();
				// each call shows another version
				String english = included.answer(topic).text();
				assertFalse(reply.generated());
				assertTrue(reply.text().length() > 100 && !reply.text().equals(english), topic);
				assertNull(AnswerCheck.findProblem(reply.text().replace("Mehr dazu", ""), english), topic);
			}
		}
	}

	@Test
	void describesTheTopics() {
		assertEquals(Map.of("deposit", "How do I deposit? add coins", "safe", "Is it safe?"), faq.getTopics());
		assertFalse(faq.answer("deposit").text().contains("add coins"));
	}

	@Test
	void usesTheRating() {
		assertEquals(faq.answer("safe"), ask("how do i deposit", Map.of("safe", 0.9, "deposit", 0.1, "none", 0.0)));
	}

	@Test
	void suggestsTopicsIfTheRatingIsNotClear() {
		Faq.Reply reply = ask("hm", Map.of("safe", 0.45, "deposit", 0.35, "none", 0.2));
		assertNull(reply.topic());
		assertEquals(Faq.UNCLEAR, reply.title());
		assertTrue(reply.text().indexOf("**safe**") < reply.text().indexOf("**deposit**"), reply.text());
		assertFalse(ask("hm", Map.of("safe", 0.5, "deposit", 0.01, "none", 0.49)).text().contains("**deposit**"));
	}

	@Test
	void showsTheListIfNoTopicFits() {
		assertEquals(faq.answer(""), ask("how do i deposit", Map.of("safe", 0.03, "deposit", 0.02, "none", 0.95)));
		assertEquals(faq.answer(""), ask("how do i deposit", Map.of("safe", 0.15, "deposit", 0.05, "none", 0.8)));
	}

	@Test
	void ignoresUnknownTopicsInTheRating() {
		assertEquals("safe", ask("hm", Map.of("safe", 0.7, "other", 0.9)).topic());
	}

	@Test
	void doesNotAskForATopicOrTheList() {
		Faq.Rater rater = (text, topics) -> { throw new AssertionError("asked for " + text); };
		assertEquals("safe", faq.reply(" Safe ", rater, null).join().topic());
		assertEquals(faq.answer(""), faq.reply("", rater, null).join());
	}

	@Test
	void searchesLocallyWithoutARating() {
		Faq.Reply local = faq.answer("deposit");
		assertEquals(local, faq.reply("how do i deposit", null, null).join());
		assertEquals(local, faq.reply("how do i deposit", (text, topics) -> CompletableFuture.failedFuture(new Exception("offline")), null).join());
		assertEquals(local, faq.reply("how do i deposit", (text, topics) -> { throw new IllegalStateException("broken"); }, null).join());
	}

	@Test
	void readsTheQuestionWithoutMentions() {
		assertEquals("can someone tip someone in someone?", Faq.withoutMentions("can <@!123456> tip <@&99> in <#77>?"));
		assertEquals("a < b and c > d", Faq.withoutMentions("a < b and c > d"));
	}

	@Test
	void refusesABrokenFile() {
		assertThrows(IllegalArgumentException.class, () -> new Faq("no questions", Map.of()));
		assertThrows(IllegalArgumentException.class, () -> new Faq("# G\n## a: Question?\n{typo}", Map.of()));
		assertThrows(IllegalArgumentException.class, () -> new Faq("# G\n## a: One?\nx\n## a: Two?\ny", Map.of()));
		assertThrows(IllegalArgumentException.class, () -> new Faq("# G\n## a: One?\nx\n+ typo", Map.of()));
	}

	@Test
	void theIncludedFileWorks() throws Exception {
		Faq included = Faq.load(null, VALUES);
		assertTrue(included.answer("").text().length() < 800);
		assertTrue(included.answer("deposit").text().contains("memo"));
	}

	@Test
	void findsHowToHonourSomeone() throws Exception {
		Faq included = Faq.load(null, VALUES);
		for (String question : new String[] { "how can I praise someone", "wie kann ich jemanden ehren", "what is the honour token",
				"was bedeutet die rolle honoured member" })
			assertEquals("honour", included.findTopic(question), question);
	}

	@Test
	void findsJokeInstructionsInBothLanguages() throws Exception {
		Faq included = Faq.load(null, VALUES);
		for(String question : new String[] { "tell me a joke", "How do I get a joke?", "How does joke auto work?",
				"Which joke languages are supported?", "How can I get roasted?", "Erzähl mir einen Witz",
				"Wie funktioniert joke auto?", "Welche Sprachen unterstützt joke?" })
			assertEquals("jokes", included.findTopic(question), question);
		assertTrue(included.answer("jokes").text().contains("!roastme"));
	}

	@Test
	void jokeExamplesDoNotDivertUnrelatedQuestions() throws Exception {
		Faq included = Faq.load(null, VALUES);
		for(String question : List.of("auto payment", "auto translate", "auto sync", "auto login", "languages",
				"Welche Sprachen werden unterstützt?", "wie funktioniert auto", "what programming languages are supported"))
			assertNull(included.findTopic(question), question);
		assertAll(
				() -> assertEquals("help", included.findTopic("why does auto not work")),
				() -> assertEquals("help", included.findTopic("wallet support")),
				() -> assertEquals("help", included.findTopic("what languages does smartc support")),
				() -> assertEquals("help", included.findTopic("which languages are supported")),
				() -> assertEquals("wallets", included.findTopic("supported wallets")),
				() -> assertEquals("tokenomics", included.findTopic("auto token")),
				() -> assertNull(included.findTopic("where is the community")),
				() -> assertNull(included.findTopic("wo ist die community")),
				() -> assertNull(included.findTopic("welche Coins werden unterstützt")),
				() -> assertEquals("tokenomics", included.findTopic("welche Token werden unterstützt")));
	}

	@Test
	void questionsAboutAliasesHaveTheirOwnText() throws Exception {
		Faq included = Faq.load(null, VALUES);
		for (String question : new String[] { "aliases", "alias", "sns", "was sind aliases?", "what is an alias", "wo kann ich einen alias kaufen?",
				"how do i sell my alias", "was ist das signum name system" })
			assertEquals("aliases", included.findTopic(question), question);
		assertTrue(included.answer("aliases more").text().contains("https://www.signumswap.com/alias/marketplace"));
	}

	@Test
	void hasFunWithTheUsualQuestions() throws Exception {
		Faq included = Faq.load(null, VALUES);
		for (String line : new String[] { "moon: when moon", "moon: wen moon?", "moon: to the moon", "moon: when pump", "moon: why is the price so low",
				"moon: price prediction", "moon: wann mond", "moon: wann steigt der kurs", "moon: will signa go up", "lambo: when lambo", "lambo: wen lambo",
				"lambo: will i get rich", "lambo: wann werde ich reich", "dead: is signum dead", "dead: dead project?", "dead: ist signum tot",
				"binance: when binance", "binance: wann coinbase", "swap: token price", "swap: was kostet trt", "mining: is mining profitable" }) {
			String[] parts = line.split(": ", 2);
			assertEquals(parts[0], included.findTopic(parts[1]), parts[1]);
		}
	}

	private static double measure(String name, String... lines) throws Exception {
		Faq included = Faq.load(null, VALUES);
		int right = 0;
		int wrong = 0;
		for (String line : lines) {
			String[] question = line.split(": ", 2);
			String topic = included.findTopic(question[1]);
			if(question[0].equals(topic))
				right++;
			else {
				wrong += topic == null ? 0 : 1;
				System.out.println(name + " " + question[1] + " -> " + topic + " not " + question[0]
						+ (included.answer(question[1]).text().contains("**" + question[0] + "**: ") && topic == null ? " (suggested)" : ""));
			}
		}
		System.out.println(name + " " + right + " of " + lines.length + " right, " + wrong + " wrong topic");
		return (double) right / lines.length;
	}

	/** Used to adjust the search. */
	@Test
	void understandsQuestionsInEnglishAndGerman() throws Exception {
		assertTrue(measure("known", "build: ich habe ein idee fuer eine killer app - wo soll ich anfangen?", "build: i want to write a smart contract",
				"build: gibt es ein javascript sdk", "binance: when binance", "binance: wann kommen wir endlich auf binance", "binance: wen binance sir",
				"mining: wie kann ich minen", "mining: can i mine with my old hard drives", "wallets: welche wallets gibt es", "wallets: is there an app for my iphone",
				"nft: was ist mit nfts", "exchanges: an welchen exchanges gibt es signa", "exchanges: wie kann ich signa traden", "swap: wie swappe ich token",
				"special: was macht signum so speziell", "new: neu hier?", "new: hi, i'm new here", "new: was kann harvey eigentlich",
				"deposit: how can i deposit some signa?", "waiting: wo bleibt meine einzahlung", "waiting: my deposit has not arrived yet", "memo: forgott my memo",
				"withdraw: how to withdrawl my coins", "fees: wie hoch ist die gebühr", "tip: how do i send a tip to a friend", "rain: wie mache ich regen",
				"balance: how much signa do i have", "staking: lohnt sich staken", "safe: ist mein geld hier sicher", "help: der bot funktioniert nicht",
				"build: hey, i am a developer and would like to create something with signum, what do i need?",
				"build: ich kann java, wie baue ich damit etwas für signum", "build: which programming language is used for contracts",
				"build: wo finde ich die api dokumentation", "build: hab da so eine app im kopf, womit fange ich am besten an",
				"binance: why are we not listed on binance or coinbase", "binance: binance wann??", "mining: what hardware do i need for mining",
				"mining: verbraucht mining viel strom", "mining: how do i join a pool to mine", "wallets: ich suche eine wallet für mein android handy",
				"wallets: is phoenix still supported", "wallets: how do i create a signum account", "nft: where can i sell my art as an nft",
				"exchanges: where can i buy signa", "exchanges: auf welcher börse kann man signa kaufen", "exchanges: what happened with bittrex",
				"swap: ich möchte signa in trt umtauschen", "special: why should i use signum instead of ethereum", "special: ist signum umweltfreundlich",
				"new: what is this bot good for", "new: bin ganz neu, was muss ich tun",
				"deposit: wie bekomme ich signa auf mein harvey konto",
				"waiting: sent 50 signa an hour ago and still nothing", "waiting: wie viele bestätigungen braucht eine einzahlung", "memo: i did not include the message with my payment",
				"withdraw: wie bekomme ich mein geld wieder raus", "withdraw: i want to move everything to my own wallet", "fees: does tipping cost anything",
				"tip: wie kann ich jemandem was spendieren", "rain: how can i give coins to the whole channel", "balance: zeig mir mein guthaben",
				"staking: how much can i earn with staking trt", "staking: wie viel zinsen gibt es auf trt", "safe: what if harvey gets hacked",
				"help: an wen kann ich mich wenden", "help: something is broken, whom do i ask",
				"build: can you recommend tools for writing dapps", "build: ich will eine webseite mit signum verbinden, wie geht das",
				"build: got a cool idea for a game on the blockchain, how to start", "build: how do i test my contract", "build: brauche hilfe beim programmieren eines smart contracts",
				"binance: will signa ever be on binance", "binance: warum sind wir nicht bei binance gelistet", "mining: how much disk space do i need to mine signa",
				"mining: welcher mining pool ist gut", "mining: how does plotting work", "wallets: best wallet for beginners", "wallets: gibt es eine app fürs iphone",
				"wallets: where can i download the xt wallet", "nft: kann man auf signum nfts kaufen", "nft: how to create an nft",
				"exchanges: is signa on azbit", "exchanges: wo kann ich meine signa verkaufen", "exchanges: why did poloniex delist signa",
				"swap: how to get trt", "swap: was ist signumswap", "special: how is signum different from bitcoin", "special: seit wann gibt es signum",
				"new: kannst du mir harvey erklären", "new: total newbie here, what are the first steps",
				"deposit: how to load my balance", "deposit: an welche adresse muss ich einzahlen",
				"waiting: why does the deposit take so long", "waiting: meine einzahlung ist noch nicht da", "memo: habe die nachricht bei der überweisung vergessen",
				"memo: do i get a refund if the memo was wrong", "withdraw: signa auszahlen auf meine wallet", "withdraw: how can i cash out",
				"fees: was kostet eine auszahlung", "tip: i want to reward a nice person", "rain: how does a drop work", "balance: where can i see my past transactions",
				"staking: wie funktioniert staking", "safe: kann man harvey vertrauen", "help: wer ist hier der admin", "help: the bot does not react, what now") >= 0.8);
	}

	/** Only for measuring. Do not adjust the search or the file to these, or the result means nothing. */
	@Test
	void understandsQuestionsItWasNotAdjustedTo() throws Exception {
		assertTrue(measure("new", NEW_QUESTIONS) >= 0.6);
	}

	@Test
	void doesNotAnswerOtherThings() throws Exception {
		Faq included = Faq.load(null, VALUES);
		for (String text : new String[] { "what is the weather tomorrow", "wer wird weltmeister", "how tall are giraffes", "???",
				"wie spät ist es", "best pizza in town" })
			assertNull(included.findTopic(text), text);
	}

	@Test
	void longTopicsHaveAShortAnswerWithTheWarnings() throws Exception {
		Faq included = Faq.load(null, VALUES);
		for (String topic : "special ideas tokenomics aliases build".split(" ")) {
			assertTrue(included.answer(topic).text().contains("`!ask " + topic + " more`"), topic);
			assertNull(AnswerCheck.findProblem(included.answer(topic).text().replace(" more`", "`"),
					included.answer(topic + " more").text() + " `!ask " + topic + "`"), topic);
		}
		assertTrue(included.answer("aliases").text().contains("anybody can take the name"));
		assertTrue(included.answer("tokenomics").text().contains("regulated by law"));
	}

	@Test
	void everyAnswerIsEasyToRead() throws Exception {
		for (int version = 0; version < 3; version++) {
			Faq included = Faq.load(null, VALUES, always(version));
			for (String topic : "new special ideas tokenomics aliases wallets exchanges binance moon lambo dead swap staking mining nft build deposit waiting memo withdraw fees tip rain balance safe jokes help"
					.split(" ")) {
				assertEquals(topic, included.findTopic(topic));
				for (String language : new String[] { "en", "de" }) {
					Faq.Reply reply = included.reply("hm", rater(Map.of(topic, 1.0), language), null).join();
					assertTrue(reply.title().codePointAt(0) > 0x2000, "no emoji: " + reply.title());
					assertEquals(1, reply.title().codePoints().filter(c -> c > 0x2000 && c != 0xFE0F).count(), reply.title());
					String visible = reply.text().replaceAll("\\]\\([^)]*\\)", "]");
					assertTrue(visible.length() <= 750, topic + " is too long: " + visible.length());
					for (String line : reply.text().split("\n"))
						assertFalse(line.startsWith("- ") || line.contains("__"), line);
				}
				// Discord allows 4096 characters
				assertTrue(included.answer(topic + " more").text().length() < 4000, topic);
			}
		}
	}
}
