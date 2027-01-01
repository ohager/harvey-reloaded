package harvey;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import java.util.concurrent.CompletionException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;

class TextModelTest {

	private HttpServer server;
	private TextModel model;
	private String answer = "{\"result\":{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":\" Hallo! \"}}]},\"success\":true}";
	private String path;
	private JsonObject body;

	@BeforeEach
	void start() throws Exception {
		server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
		server.createContext("/", exchange -> {
			path = exchange.getRequestURI().getPath();
			body = JsonParser.parseString(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
			byte[] bytes = answer.getBytes(StandardCharsets.UTF_8);
			exchange.sendResponseHeaders(200, bytes.length);
			exchange.getResponseBody().write(bytes);
			exchange.close();
		});
		server.start();
		model = new TextModel("http://" + server.getAddress().getAddress().getHostAddress() + ":" + server.getAddress().getPort(),
				"account1", "cf_secret", "@cf/google/gemma");
	}

	@AfterEach
	void stop() {
		server.stop(0);
	}

	@Test
	void writesFromTheFacts() {
		assertEquals("Hallo!", model.write("was ist <@123> signum?", "Signum is a blockchain.").join());
		assertEquals("/accounts/account1/ai/run/@cf/google/gemma", path);
		JsonArray messages = body.getAsJsonArray("messages");
		assertEquals("system", messages.get(0).getAsJsonObject().get("role").getAsString());
		assertTrue(messages.get(0).getAsJsonObject().get("content").getAsString().contains("Signum is a blockchain."));
		// what the user wrote must never get into the instructions
		assertFalse(messages.get(0).getAsJsonObject().get("content").getAsString().contains("was ist"));
		assertEquals("was ist someone signum?", messages.get(1).getAsJsonObject().get("content").getAsString());
	}

	@Test
	void writesForAnHonour() {
		assertEquals("Hallo!", model.writeHonour("for the guide").join());
		JsonArray messages = body.getAsJsonArray("messages");
		assertFalse(messages.get(0).getAsJsonObject().get("content").getAsString().contains("for the guide"));
		assertEquals("for the guide", messages.get(1).getAsJsonObject().get("content").getAsString());
	}

	@Test
	void understandsTheOlderFormat() {
		answer = "{\"result\":{\"response\":\"Hallo!\"},\"success\":true}";
		assertEquals("Hallo!", model.write("a", "b").join());
	}

	@Test
	void refusesAnUnfinishedAnswer() {
		answer = answer.replace("\"stop\"", "\"length\"");
		assertThrows(CompletionException.class, () -> model.write("a", "b").join());
		answer = "{\"result\":{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":null}}]}}";
		assertThrows(CompletionException.class, () -> model.write("a", "b").join());
	}

	@Test
	void isOffWithoutAModel() {
		Properties conf = new Properties();
		conf.setProperty("ai.accountId", "account1");
		conf.setProperty("ai.apiToken", "cf_secret");
		assertNull(TextModel.create(conf));
		conf.setProperty("ai.textModel", "@cf/google/gemma-4-26b-a4b-it");
		assertTrue(TextModel.create(conf) != null);
		conf.remove("ai.apiToken");
		assertNull(TextModel.create(conf));
	}
}
