package harvey.telegram;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.telegram.telegrambots.meta.api.objects.Update;

import harvey.Database;
import harvey.Jokes;
import harvey.command.Commands;
import harvey.command.InfoCommands;
import harvey.command.PlatformInfo;

class TelegramJokeTest {
	@Test
	void anonymousAdminCanRequestARoastWithoutAnAccountOrGroupMention() throws Exception {
		var db = new Database("mem:anonymousRoast");
		var api = new FakeApi();
		try(var sender = Executors.newSingleThreadScheduledExecutor()) {
			var messenger = new TelegramMessenger(api, new TelegramMarkup(Set.of("roastme"), id -> null), sender);
			var commands = new Commands(InfoCommands.jokeCommands(new Jokes(new Random(42))));
			var handler = new TelegramUpdates(db, api, messenger, commands, null, null, null, new TipReceivers(db, api::getUsername),
					"HarveyBot", "555", (where, error) -> { throw new AssertionError(where, error); },
					() -> Instant.ofEpochSecond(1462015105));
			var message = Updates.message(-100123, Updates.user(1087968824, "GroupAnonymousBot", true), "/roastme de");
			message.setSenderChat(message.getChat());
			var update = new Update();
			update.setUpdateId(1);
			update.setMessage(message);
			handler.handle(update);
			sender.submit(() -> {}).get(5, TimeUnit.SECONDS);
			assertEquals(1, api.sent.size());
			assertTrue(api.sent.getFirst().startsWith("-100123 >7: someone "), api.sent.toString());
		}
	}

	@Test
	void replySelectsSameJokeAsExplicitTopic() throws Exception {
		var db = new Database("mem:telegramJokes");
		var api = new FakeApi();
		var platform = new PlatformInfo("Telegram", "HarveyBot", null, true, "");
		try(var sender = Executors.newSingleThreadScheduledExecutor()) {
			var messenger = new TelegramMessenger(api, new TelegramMarkup(Set.of("joke"), id -> null), sender);
			int number = 0;
			for(String command : new String[]{"/joke auto", "/joke mining", "/joke@HarveyBot de auto", "/joke de mining"}) {
				var commands = new Commands(InfoCommands.create(platform, null, null, null, null, null, null, null,
						new Jokes(new Random(42))));
				var handler = new TelegramUpdates(db, api, messenger, commands, null, null, null, new TipReceivers(db, api::getUsername),
						"HarveyBot", "555", (where, error) -> { throw new AssertionError(where, error); },
						() -> Instant.ofEpochSecond(1462015105));
				var message = Updates.message(-100123, Updates.user(1, "alice", false), command);
				if(command.endsWith("auto")) {
					var original = Updates.message(-100123, Updates.user(2, "bob", false), "Neue Festplatten für den Mining Pool");
					original.setMessageId(6);
					message.setReplyToMessage(original);
				}
				var update = new Update();
				update.setUpdateId(++number);
				update.setMessage(message);
				handler.handle(update);
				sender.submit(() -> {}).get(5, TimeUnit.SECONDS);
			}
			assertEquals(4, api.sent.size());
			assertTrue(api.sent.get(0).startsWith("-100123 >7: "));
			assertEquals(api.sent.get(1), api.sent.get(0));
			assertEquals(api.sent.get(3), api.sent.get(2));
		}
	}
}
