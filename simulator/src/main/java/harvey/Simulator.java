package harvey;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.random.RandomGenerator;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import harvey.command.Commands;
import harvey.command.Request;
import harvey.telegram.TelegramAccess;
import harvey.telegram.TelegramPreview;

/** Local-only test harness. Never starts Main or reads config.properties. */
public class Simulator {
	private static final String HOST = "127.0.0.1:8787";
	private final RandomGenerator random;
	private final LinkedHashMap<String, DemoSession> sessions = new LinkedHashMap<>(16, .75f, true);

	Simulator() { this(RandomGenerator.getDefault()); }
	Simulator(RandomGenerator random) { this.random = random; }

	record Input(String user, String text, String context, boolean telegram, boolean direct, String author) {
		Input(String user, String text, String context, boolean telegram, boolean direct) {
			this(user, text, context, telegram, direct, "");
		}
		Input(String user, String text, String context, boolean telegram) {
			this(user, text, context, telegram, false);
		}
	}
	record Answer(String text, String topic, String diagnostic, String drop, String archive, String privateText,
			long now, List<DemoSession.Balance> balances, List<DemoSession.Card> updates) {}
	private record Result(String text, String topic, String diagnostic) {}

	Answer respond(Input input) throws Exception { return respond(input, ""); }

	synchronized Answer respond(Input input, String session) throws Exception {
		if(!sessions.containsKey(session)) {
			if(sessions.size() >= 12) {
				sessions.pollFirstEntry().getValue().close();
			}
			sessions.put(session, new DemoSession(new Jokes(random)));
		}
		var state = sessions.get(session);
		state.begin();
		var result = dispatch(input, state);
		String dm = format(String.join("\n", state.privateOutput), input.telegram, input.telegram ? state.telegram : state.discord);
		return new Answer(result.text, result.topic, result.diagnostic, state.dropId, state.archive, dm,
				state.now(), state.balances(input.telegram), List.copyOf(state.updates.values()));
	}

	private Result dispatch(Input input, DemoSession state) throws Exception {
		var jokes = state.jokes;
		if(input.text.equals("~sync")) return new Result("", "", "");
		if(state.stopped) return new Result("", "", "Demo gestoppt · Zurücksetzen zum Neustart");
		boolean tg = input.telegram;
		String prefix = tg ? "/" : "!";
		String line = input.text.strip();
		boolean anonymous = input.user.equals("Anonym");
		boolean admin = !tg && input.user.equals("Admin");
		if(anonymous && (!tg || input.direct) || tg && input.user.equals("Admin"))
			throw new IllegalArgumentException("Invalid simulated role");
		if(TelegramAccess.ignoreSender(anonymous || input.user.equals("Harvey"), anonymous))
			return new Result("", "", "Bot-Nachricht ignoriert");
		String id = anonymous ? "-100123" : DemoSession.USERS.get(input.user);
		if(id == null) throw new IllegalArgumentException("Unknown user");
		if(tg) id = "t." + id;
		if(!tg && !input.direct && !line.startsWith("~") && !line.isEmpty()) {
			state.activity.addFirst(id);
			if(state.activity.size() > 1000) state.activity.removeLast();
		}
		var commands = tg ? state.telegram : state.discord;
		String room = prefix + (input.direct ? id : "group");
		String diagnostic = (tg ? "Telegram" : "Discord") + " · " + (input.direct ? "Privat" : "Gruppe")
				+ " · " + input.user;
		if(line.startsWith("~")) {
			String[] action = line.split("\\s+");
			if(action[0].equals("~advance")) {
				state.offset += 3_601_000;
				state.drops.closeExpired();
				state.output.add("Testzeit +1 Stunde");
			} else if(anonymous) return new Result("", "", "Kein persönliches Testkonto");
			else if(action[0].equals("~claim") && action.length == 2) {
				Drop drop = state.tipping.getDrop(action[1]);
				if(drop == null || !drop.channel().equals(room)) return new Result("", "", "Falscher Chat für diesen Drop");
				state.output.add(state.drops.click(action[1], id, action[1]));
			} else if(action[0].equals("~deposit") && action.length == 3 && state.coins.containsKey(action[2])) {
				try {
					state.coins.get(action[2]).deposit(id, action[1]);
				} catch(IllegalArgumentException | ArithmeticException e) {
					return new Result("Betrag über 0 bis 100000 mit maximal 8 Nachkommastellen eingeben.", "", "Ungültige Einzahlung");
				}
				state.output.add("Testeinzahlung +" + action[1] + " " + action[2]);
			} else if(action[0].equals("~welcome") && !tg) {
				state.output.add("Welcome tip · " + state.tipping.welcome(id, "discord:1:" + (++state.sequence) + ":welc").status());
			} else return new Result("", "", "Ungültige Testaktion · Beispiel ~deposit 100 SIGNA");
			return render(state, commands, input, "", diagnostic + " · Simulation");
		}
		if(!line.startsWith(prefix)) return new Result("", "", "Kein Befehl");
		if(!tg && line.matches("(?s)!bot\\s+!.*")) {
			if(!admin || !input.direct) return new Result("@" + input.user + " yeah, right", "", diagnostic + " · Abgelehnt · Nur Admin im Privatchat");
			line = line.replaceFirst("^!bot\\s+", "");
			id = "9";
		}
		String[] words = line.substring(1).split("\\s+");
		String name = words[0].toLowerCase(Locale.ROOT);
		if(tg) {
			if(name.contains("@") && !name.endsWith("@harveybot"))
				return new Result("", "", "Befehl für einen anderen Bot ignoriert");
			name = name.replaceFirst("@harveybot$", "");
			if(name.equals("start")) name = "help";
		}
		if(!commands.getNames().contains(name))
			return new Result("", "", "Unbekannt · " + prefix + "help");
		diagnostic += commands.needsAccount(name) ? " · Konto erforderlich" : " · Kein Konto nötig";
		String rejection = tg ? TelegramAccess.rejection(commands, name, anonymous) : null;
		if(rejection != null) return new Result(rejection, "", diagnostic + " · Abgelehnt");
		List<String> args = Arrays.asList(words).subList(1, words.length);
		var mentioned = new ArrayList<String>();
		var unclear = new ArrayList<String>();
		String raw = String.join(" ", args);
		var matches = java.util.regex.Pattern.compile("(?<!\\S)@\\S+").matcher(raw);
		String masked = matches.replaceAll(m -> {
			String key = DemoSession.USERS.keySet().stream().filter(k -> k.equalsIgnoreCase(m.group().substring(1)))
					.findFirst().orElse(null);
			if(key == null || tg && (key.equals("Admin") || key.equals("Harvey"))) {
				unclear.add(m.group());
				return "<@0>";
			}
			String receiver = (tg ? "t." : "") + DemoSession.USERS.get(key);
			mentioned.add(receiver);
			return "<@" + receiver + ">";
		});
		if(tg && !input.direct && mentioned.isEmpty() && unclear.isEmpty() && !input.author.isBlank()) {
			if(!DemoSession.USERS.containsKey(input.author) || input.author.equals("Harvey") || input.author.equals("Admin"))
				unclear.add(input.author);
			else mentioned.add("t." + DemoSession.USERS.get(input.author));
		}
		long seq = ++state.sequence;
		String message = (tg ? "t:" : "d:") + seq;
		String operation = tg ? "t:1:" + state.now()/1000 + ":" + seq
				: "discord:1:" + (((state.now() - 1420070400000L) << 22) + seq);
		var request = new Request(id, room, room, input.direct, admin, message, operation, name, args,
				masked, mentioned, unclear, input.context);
		try {
			commands.handle(anonymous && name.equals("help") ? request.withArgs(List.of("here")) : request, state);
		} catch(Exception error) {
			return new Result("Testfehler · " + error.getMessage(), "", diagnostic + " · Fehler");
		}
		var restricted = state.restricted.get(name);
		if(restricted != null && (!admin || !input.direct))
			return render(state, commands, input, "", diagnostic + " · Abgelehnt · Nur Admin im Privatchat");
		if(restricted != null && state.output.isEmpty() && state.privateOutput.isEmpty() && restricted.help() != null)
			return new Result("Verwendung · " + restricted.help().syntax(), "", diagnostic + " · Eingabe prüfen");
		String topic = "";
		if(name.equals("joke")) {
			int index = jokes.topicIndex(args);
			if(index < args.size() && args.get(index).equalsIgnoreCase("auto")) {
				topic = jokes.autoTopic(args, index, input.context);
				if(topic.isEmpty()) topic = "Zufall";
			}
		} else if(name.equals("ask")) {
			String found = state.faq.findTopic(Faq.withoutMentions(masked).trim());
			topic = found == null ? "FAQ · " + (args.isEmpty() ? "Übersicht" : "kein eindeutiger Treffer") : found;
		}
		return render(state, commands, input, topic, diagnostic + (state.stopped ? " · Demo gestoppt" : " · Ausgeführt"));
	}

	private static Result render(DemoSession state, Commands commands, Input input, String topic, String diagnostic) {
		return new Result(format(String.join("\n", state.output), input.telegram, commands), topic, diagnostic);
	}

	static String format(String text, boolean telegram, Commands commands) {
		text = java.util.regex.Pattern.compile("<t:([0-9]{1,11}):([Rd])>").matcher(text).replaceAll(match -> {
			var date = java.time.Instant.ofEpochSecond(Long.parseLong(match.group(1))).atZone(java.time.ZoneOffset.UTC);
			return java.time.format.DateTimeFormatter.ofPattern(match.group(2).equals("d")
					? "dd.MM.yyyy" : "dd.MM.yyyy HH:mm:ss 'UTC'").format(date);
		});
		for(var user : DemoSession.USERS.entrySet()) {
			text = text.replace("<@" + user.getValue() + ">", "@" + user.getKey())
					.replace("<@t." + user.getValue() + ">", "@" + user.getKey());
		}
		if(telegram) text = TelegramPreview.render(text, "<@t.-100123>", null, commands.getNames());
		return text;
	}

	private static void send(HttpExchange exchange, int status, String type, String value) throws IOException {
		byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().set("Content-Type", type + "; charset=utf-8");
		exchange.getResponseHeaders().set("Cache-Control", "no-store");
		exchange.getResponseHeaders().set("Content-Security-Policy",
				"default-src 'self'; script-src 'self' 'unsafe-inline'; style-src 'self' 'unsafe-inline'; frame-ancestors 'none'");
		exchange.sendResponseHeaders(status, bytes.length);
		exchange.getResponseBody().write(bytes);
	}

	public static void main(String[] args) throws Exception {
		var app = new Simulator();
		String page;
		try(var stream = Simulator.class.getResourceAsStream("/simulator.html")) {
			page = new String(stream.readAllBytes(), StandardCharsets.UTF_8)
					.replace("__LANGUAGES__", new com.google.gson.Gson().toJson(Jokes.LANGUAGES));
		}
		var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 8787), 0);
		server.createContext("/", exchange -> {
			try(exchange) {
				String path = exchange.getRequestURI().getPath();
				String origin = exchange.getRequestHeaders().getFirst("Origin");
				if(!HOST.equals(exchange.getRequestHeaders().getFirst("Host")) ||
						origin != null && !origin.equals("http://" + HOST)) {
					exchange.sendResponseHeaders(403, -1);
				} else if(path.equals("/") && exchange.getRequestMethod().equals("GET")) {
					send(exchange, 200, "text/html", page);
				} else if(path.equals("/chat") && exchange.getRequestMethod().equals("POST")
						&& "application/json".equals(exchange.getRequestHeaders().getFirst("Content-Type"))) {
					Answer answer;
					try {
						byte[] body = exchange.getRequestBody().readNBytes(32769);
						if(body.length > 32768) throw new IllegalArgumentException();
						JsonObject data = JsonParser.parseString(new String(body, StandardCharsets.UTF_8)).getAsJsonObject();
						answer = app.respond(new Input(data.get("user").getAsString(), data.get("text").getAsString(),
								data.get("context").getAsString(), data.get("telegram").getAsBoolean(),
								data.has("direct") && data.get("direct").getAsBoolean(), data.has("author") ? data.get("author").getAsString() : ""),
								data.has("session") ? UUID.fromString(data.get("session").getAsString()).toString() : "");
					} catch(Exception e) {
						e.printStackTrace();
						exchange.sendResponseHeaders(400, -1);
						return;
					}
					send(exchange, 200, "application/json", new com.google.gson.Gson().toJson(answer));
				} else exchange.sendResponseHeaders(404, -1);
			}
		});
		server.start();
		System.out.println("Harvey Simulator: http://" + HOST + " (Ctrl+C to stop)");
	}
}
