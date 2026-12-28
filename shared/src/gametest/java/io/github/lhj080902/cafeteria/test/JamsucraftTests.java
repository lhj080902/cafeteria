package io.github.lhj080902.cafeteria.test;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.MasterSwitch;
import io.github.lhj080902.cafeteria.compat.Game;
import io.github.lhj080902.cafeteria.compat.Keys;
import io.github.lhj080902.cafeteria.jamsucraft.Jamsucraft;
import io.github.lhj080902.cafeteria.jamsucraft.Safe;
import io.github.lhj080902.cafeteria.jamsucraft.core.Jamsu;
import io.github.lhj080902.cafeteria.jamsucraft.core.State;
import io.github.lhj080902.cafeteria.jamsucraft.gui.WaitScreen;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.multiplayer.ServerData;

import static io.github.lhj080902.cafeteria.test.Checks.*;
import static io.github.lhj080902.cafeteria.test.PairHelpers.*;
import static io.github.lhj080902.cafeteria.test.ScreenTests.*;

/**
 * 네 판이 함께 쓰는 게임 테스트: 내장한 잠수크래프트 연동. 진짜 사이트 대신 이 PC 의 가짜 사이트(Cloud)에 연결한다.
 * 통신과 판단은 단위 테스트(shared/src/test)가 보고, 여기서는 게임과 닿는 곳(버튼, 화면, 접속 붙잡기, 나온 것 알아채기)을 본다.
 */
final class JamsucraftTests {
	private static final String SID = "s1";
	private static final String NAME = "Cafeteria test";

	private JamsucraftTests() {
	}

	/** 월드 안에서: Esc 메뉴의 버튼과 여는 키. 전체 스위치를 꺼도 있다. 연결하기 전이라 여는 화면은 연결 화면이다. */
	static void testJamsucraftInGame(ClientGameTestContext context, TestInput input) {
		KeyMapping open = context.computeOnClient(minecraft -> Arrays.stream(minecraft.options.keyMappings)
			.filter(mapping -> mapping.getName().equals("key.jamsucraft.open")).findFirst().orElseThrow());
		check(context.computeOnClient(minecraft -> open.isUnbound()), "잠수크래프트 키는 기본으로 정해지지 않아야 합니다");
		int key = freeKey(context);
		context.runOnClient(minecraft -> {
			MasterSwitch.set(false);
			open.setKey(Keys.keyboard(key));
			KeyMapping.resetMapping();
		});

		try {
			openPauseMenu(context);
			context.clickScreenButton("jamsucraft.open.off");
			context.waitTicks(2);
			checkScreen(context, "LinkScreen", "Esc 메뉴의 잠수크래프트 버튼을 눌렀을 때");
			input.pressKey(Keys.ESCAPE);
			context.waitTicks(2);
			check(onScreen(context, PauseScreen.class), "Esc 메뉴에서 연 잠수크래프트 화면을 닫았는데 Esc 메뉴로 돌아오지 않았습니다");
			context.setScreen(() -> null);
			context.waitTicks(2);
			input.pressKey(key);
			context.waitTicks(2);
			checkScreen(context, "LinkScreen", "잠수크래프트 키를 눌렀을 때");
		} finally {
			context.runOnClient(minecraft -> {
				MasterSwitch.set(true);
				open.setKey(InputConstants.UNKNOWN);
				KeyMapping.resetMapping();
			});
			context.setScreen(() -> null);
		}

		context.waitFor(minecraft -> Game.screen() == null);
		checkNoErrors();
	}

	/**
	 * 월드 밖에서: 연결하기 전에는 통신하지 않고, 코드로 연결하면 목록이 나오고, 잠수 중인 서버에 들어가면 잠수가 끊길 때까지 접속을 붙잡는다.
	 * 전체 스위치를 끈 채로 붙잡는 것을 본다.
	 */
	static void testJamsucraft(ClientGameTestContext context, TestInput input, Function<String, ServerData> serverData) {
		try (Cloud cloud = new Cloud(); Door door = new Door()) {
			cloud.address = door.address();
			cloud.account = context.computeOnClient(minecraft -> minecraft.getUser().getProfileId().toString());
			start(context, cloud);

			context.setScreen(() -> new JoinMultiplayerScreen(new TitleScreen()));
			context.waitTicks(2);
			context.takeScreenshot("jamsucraft-server-list");
			context.clickScreenButton("jamsucraft.open.off");
			context.waitTicks(2);
			checkScreen(context, "LinkScreen", "서버 목록의 잠수크래프트 버튼을 눌렀을 때");
			checkFits(context, input, "link");
			check(cloud.got.isEmpty(), "계정을 연결하기 전에 통신했습니다: " + cloud.got);

			link(context, cloud);
			JsonObject claim = cloud.body("POST /api/link/claim");
			check(claim.get("code").getAsString().equals("ABCD1234") && claim.get("client").getAsString().equals("game"), "연결 요청이 다릅니다: " + claim.keySet());
			checkScreen(context, "ServersScreen", "연결했을 때");
			checkFits(context, input, "servers");
			context.clickScreenButton("jamsucraft.tab.account");
			context.waitTicks(2);
			checkScreen(context, "AccountScreen", "[계정] 을 눌렀을 때");
			checkFits(context, input, "account");
			context.clickScreenButton("jamsucraft.close");
			context.waitTicks(2);
			String label = translated(context, "jamsucraft.open.on", 1);
			check(onScreen(context, JoinMultiplayerScreen.class) && context.computeOnClient(minecraft -> visibleWidgets(minecraft).keySet().stream()
				.filter(name -> name.endsWith(" " + label)).count()) == 1, "서버 목록의 버튼에 켜 둔 잠수 수가 하나로 나오지 않습니다");

			context.runOnClient(minecraft -> MasterSwitch.set(false));

			try {
				// 취소하면 서버에 들어가지 않는다.
				join(context, serverData, cloud.address);
				cloud.await(context, () -> cloud.count("POST /api/servers/" + SID + "/stop") == 1, "잠수를 끊으라는 요청");
				check(cloud.body("POST /api/servers/" + SID + "/stop").get("take").getAsBoolean(), "이어받는다고 알리지 않고 잠수를 끊었습니다");
				context.waitTicks(10);
				check(onScreen(context, WaitScreen.class), "잠수가 끊기기를 기다리는 화면이 아닙니다: " + screenName(context));
				checkFits(context, input, "wait");
				context.clickScreenButton("jamsucraft.cancel");
				context.waitTicks(5);
				check(onScreen(context, JoinMultiplayerScreen.class) && door.knocks.get() == 0, "기다리다 취소했는데 서버 목록이 아니거나 서버에 접속했습니다: "
					+ screenName(context) + ", " + door.knocks);

				// 다시 들어가면 붙잡고 있다가, 잠수가 끊기면 이어서 접속한다.
				join(context, serverData, cloud.address);
				cloud.await(context, () -> cloud.count("POST /api/servers/" + SID + "/stop") == 2, "잠수를 끊으라는 둘째 요청");
				context.waitTicks(10);
				check(onScreen(context, WaitScreen.class) && door.knocks.get() == 0, "잠수가 끊기기 전에 접속했습니다: " + screenName(context) + ", " + door.knocks);
				cloud.turn(false);
				cloud.await(context, () -> door.knocks.get() > 0, "잠수가 끊긴 뒤의 접속");
				context.waitFor(minecraft -> Game.screen() instanceof DisconnectedScreen, 1200);
			} finally {
				context.runOnClient(minecraft -> MasterSwitch.set(true));
			}
		} catch (IOException e) {
			throw new AssertionError("가짜 사이트를 켜지 못했습니다", e);
		} finally {
			finish(context);
		}
	}

	/**
	 * 진짜 전용 서버에 들어가고 나온다 (ServerResourcePackTest 의 마지막 실행이 부른다. 다른 검사에서는 전용 서버를 켜지 않는다):
	 * 잠수를 이어받고, 플레이 중임을 알리고, 나오면 잠수를 다시 켜고, 다른 곳에서 잠수를 켜면 게임이 서버에서 나온다.
	 *
	 * @param leaving 게임이 스스로 서버에서 나가기를 기다리는 일을 감싼다 (1.x 의 게임 테스트 API 때문: shared-1x 의 PairHelpers.leavingByItself)
	 */
	static void testPlaying(ClientGameTestContext context, int port, Function<String, ServerData> serverData, Consumer<Runnable> leaving) {
		try (Cloud cloud = new Cloud()) {
			cloud.address = "localhost:" + port;
			cloud.account = context.computeOnClient(minecraft -> minecraft.getUser().getProfileId().toString());
			cloud.stopsAtOnce = true;
			start(context, cloud);
			context.setScreen(() -> new JoinMultiplayerScreen(new TitleScreen()));
			context.waitTicks(2);
			context.clickScreenButton("jamsucraft.open.off");
			context.waitTicks(2);
			link(context, cloud);

			join(context, serverData, cloud.address);
			context.waitFor(minecraft -> minecraft.level != null && minecraft.player != null && Game.screen() == null, 2400);
			cloud.await(context, () -> cloud.playing(SID), "플레이 중이라는 알림");
			check(cloud.count("POST /api/servers/" + SID + "/stop") == 1, "들어가면서 잠수를 한 번 끊어야 합니다: " + cloud.got);

			context.runOnClient(minecraft -> {
				Game.disconnect();
				Game.setScreen(new TitleScreen());
			});
			cloud.await(context, () -> cloud.count("POST /api/servers/" + SID + "/start") == 1, "나온 뒤 잠수를 다시 켜라는 요청");
			check(cloud.body("POST /api/servers/" + SID + "/start").get("restore").getAsBoolean() && !cloud.playing(SID), "나온 것을 알리지 않았거나 다시 켜는 요청이 다릅니다");

			join(context, serverData, cloud.address);
			context.waitFor(minecraft -> minecraft.level != null && minecraft.player != null && Game.screen() == null, 2400);
			cloud.await(context, () -> cloud.playing(SID), "다시 들어간 뒤의 플레이 중 알림");
			cloud.takeover();
			leaving.accept(() -> context.waitFor(minecraft -> minecraft.level == null && Game.screen() instanceof JoinMultiplayerScreen, 1200));
			CafeteriaClient.LOGGER.info("PACKTEST 잠수크래프트: 들어가기, 나오기, 넘겨주기");
		} catch (IOException e) {
			throw new AssertionError("가짜 사이트를 켜지 못했습니다", e);
		} finally {
			finish(context);
		}
	}

	private static void start(ClientGameTestContext context, Cloud cloud) throws IOException {
		Path file = Files.createTempDirectory("cafeteria-jamsucraft").resolve("mod.json");
		context.runOnClient(minecraft -> Jamsucraft.start(new Jamsu.Config(cloud.uri(), file, "test", "test", "Linux")));
	}

	/** 처음 값(연결하지 않은 진짜 사이트)으로 되돌린다. */
	private static void finish(ClientGameTestContext context) {
		context.runOnClient(minecraft -> Jamsucraft.start());
		context.setScreen(TitleScreen::new);
		context.waitTicks(2);
		checkNoErrors();
	}

	/** 연결 화면에서 코드를 적고 [연결] 을 눌러 목록이 올 때까지 기다린다. */
	private static void link(ClientGameTestContext context, Cloud cloud) {
		context.runOnClient(minecraft -> firstEditBox(minecraft).setValue("abcd-1234"));
		check(context.computeOnClient(minecraft -> firstEditBox(minecraft).getValue()).equals("ABCD-1234"), "코드가 대문자로 바뀌지 않았습니다");
		context.clickScreenButton("jamsucraft.link.yes");
		cloud.await(context, () -> Jamsucraft.jamsu().state().link() == State.Link.ONLINE && !Jamsucraft.jamsu().state().servers().isEmpty(), "연결된 뒤의 목록");
		context.waitTicks(5);
	}

	private static void join(ClientGameTestContext context, Function<String, ServerData> serverData, String address) {
		context.runOnClient(minecraft -> Game.connect(serverData.apply(address)));
	}

	/** 화면을 두 크기로 찍고, 위젯이 화면 안에 있고 서로 겹치지 않는지 본다. */
	private static void checkFits(ClientGameTestContext context, TestInput input, String name) {
		for (int[] size : new int[][] {{427, 240}, {320, 180}}) {
			withGuiSize(context, input, size[0], size[1], () -> {
				String where = "jamsucraft-" + name + "-" + size[0] + "x" + size[1];
				context.takeScreenshot(where);
				Map<String, int[]> widgets = context.computeOnClient(ScreenTests::visibleWidgets);
				check(!widgets.isEmpty(), where + ": 위젯이 없습니다");
				List<Map.Entry<String, int[]>> all = List.copyOf(widgets.entrySet());

				for (int i = 0; i < all.size(); i++) {
					int[] box = all.get(i).getValue();
					check(box[0] >= 0 && box[1] >= 0 && box[0] + box[2] <= size[0] && box[1] + box[3] <= size[1],
						where + ": 화면 밖으로 나갔습니다: " + all.get(i).getKey() + " " + Arrays.toString(box));

					for (int j = 0; j < i; j++) {
						check(!overlaps(box, all.get(j).getValue()), where + ": 겹칩니다: " + all.get(i).getKey() + ", " + all.get(j).getKey());
					}
				}
			});
		}
	}

	/** 화면 클래스는 그 꾸러미 안에서만 보여서 이름으로 견준다 (모드의 클래스 이름은 배포판에서도 그대로다). */
	private static void checkScreen(ClientGameTestContext context, String expected, String when) {
		check(screenName(context).equals(expected), when + " 화면이 " + expected + " 이(가) 아닙니다: " + screenName(context));
	}

	private static String screenName(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> Game.screen() == null ? "없음" : Game.screen().getClass().getSimpleName());
	}

	/** 연동 코드의 오류는 게임을 끄지 않고 삼켜지므로 (Safe) 따로 본다. */
	private static void checkNoErrors() {
		check(Safe.failed().isEmpty(), "잠수크래프트 연동에서 오류가 났습니다 (로그 참고): " + Safe.failed());
	}

	/** 접속하면 바로 끊는 서버. 몇 번 접속했는지 센다. */
	private static final class Door implements AutoCloseable {
		private final ServerSocket socket = new ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"));
		final AtomicInteger knocks = new AtomicInteger();

		Door() throws IOException {
			Thread thread = new Thread(() -> {
				while (!socket.isClosed()) {
					try {
						socket.accept().close();
						knocks.incrementAndGet();
					} catch (IOException e) {
						return;
					}
				}
			}, "cafeteria-test-door");
			thread.setDaemon(true);
			thread.start();
		}

		String address() {
			return "127.0.0.1:" + socket.getLocalPort();
		}

		@Override
		public void close() throws IOException {
			socket.close();
		}
	}

	/** 가짜 사이트. 서버 하나가 목록에 있고 잠수가 켜져 있다. */
	private static final class Cloud implements AutoCloseable {
		private record Got(String line, String body) {
			@Override
			public String toString() {
				return line;
			}
		}

		private final HttpServer http = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
		private final ExecutorService threads = Executors.newCachedThreadPool(task -> {
			Thread thread = new Thread(task, "cafeteria-test-cloud");
			thread.setDaemon(true);
			return thread;
		});
		final List<Got> got = new CopyOnWriteArrayList<>();
		private final List<HttpExchange> streams = new CopyOnWriteArrayList<>();
		volatile String address;
		volatile String account;
		/** 끊으라고 하면 바로 끊는다. 아니면 turn(false) 를 부를 때까지 켜져 있다 */
		volatile boolean stopsAtOnce;
		private volatile boolean on = true;

		Cloud() throws IOException {
			http.setExecutor(threads);
			http.createContext("/", this::answer);
			http.start();
			threads.execute(this::beat);
		}

		URI uri() {
			return URI.create("http://127.0.0.1:" + http.getAddress().getPort());
		}

		private void answer(HttpExchange exchange) throws IOException {
			String line = exchange.getRequestMethod() + " " + exchange.getRequestURI().getPath();
			got.add(new Got(line, new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)));

			if (line.equals("GET /api/events")) {
				exchange.getResponseHeaders().set("Content-Type", "text/event-stream; charset=utf-8");
				exchange.sendResponseHeaders(200, 0);
				write(exchange, "event: hello\ndata: " + hello() + "\n\n");
				streams.add(exchange);
				return;
			}

			JsonObject body = new JsonObject();

			if (line.equals("POST /api/link/claim")) {
				body.addProperty("token", "test-token");
				body.add("member", member());
			}

			byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
			exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
			exchange.sendResponseHeaders(200, bytes.length);
			exchange.getResponseBody().write(bytes);
			exchange.close();

			if (line.endsWith("/start")) {
				turn(true);
			} else if (line.endsWith("/stop") && stopsAtOnce) {
				turn(false);
			}
		}

		/** 잠수를 켜거나 끄고 알린다. */
		void turn(boolean value) {
			on = value;
			JsonObject event = new JsonObject();
			event.addProperty("sid", SID);
			event.addProperty("on", on);
			event.add("status", status());
			send("status", event);
		}

		/** 다른 곳에서 잠수를 켰다: 이 게임은 나가야 한다. */
		void takeover() {
			JsonObject event = new JsonObject();
			event.addProperty("sid", SID);
			send("takeover", event);
		}

		private void send(String name, JsonObject data) {
			sendRaw("event: " + name + "\ndata: " + data + "\n\n");
		}

		/** 끊긴 연결은 목록에서 뺀다. */
		private void sendRaw(String text) {
			for (HttpExchange stream : streams) {
				try {
					write(stream, text);
				} catch (IOException e) {
					streams.remove(stream);
				}
			}
		}

		/** 연동은 40초 동안 조용하면 끊고 다시 붙으므로 진짜 사이트처럼 신호를 보낸다. */
		private void beat() {
			try {
				while (true) {
					Thread.sleep(10_000);
					sendRaw(":\n\n");
				}
			} catch (InterruptedException e) {
				// 닫혔다
			}
		}

		private static synchronized void write(HttpExchange stream, String text) throws IOException {
			stream.getResponseBody().write(text.getBytes(StandardCharsets.UTF_8));
			stream.getResponseBody().flush();
		}

		private static JsonObject member() {
			JsonObject member = new JsonObject();
			member.addProperty("id", "m1");
			member.addProperty("name", "tester");
			return member;
		}

		private JsonObject status() {
			JsonObject status = new JsonObject();
			status.addProperty("state", on ? "ONLINE" : "STOPPED");
			status.addProperty("message", "");
			return status;
		}

		private JsonObject hello() {
			JsonObject license = new JsonObject();
			license.addProperty("active", true);
			license.addProperty("forever", true);
			license.addProperty("limit", 1);
			JsonObject owner = new JsonObject();
			owner.addProperty("uuid", account);
			owner.addProperty("name", "Player");
			JsonArray accounts = new JsonArray();
			accounts.add(owner);
			JsonObject server = new JsonObject();
			server.addProperty("id", SID);
			server.addProperty("name", NAME);
			server.addProperty("address", address);
			server.addProperty("account", account);
			server.addProperty("on", on);
			server.add("status", status());
			JsonArray servers = new JsonArray();
			servers.add(server);
			JsonObject hello = new JsonObject();
			hello.addProperty("serverTime", System.currentTimeMillis());
			hello.add("member", member());
			hello.add("license", license);
			hello.add("accounts", accounts);
			hello.add("servers", servers);
			hello.add("presence", new JsonArray());
			return hello;
		}

		int count(String line) {
			return (int) got.stream().filter(request -> request.line.equals(line)).count();
		}

		/** 그 요청의 마지막 본문. */
		JsonObject body(String line) {
			return JsonParser.parseString(got.stream().filter(request -> request.line.equals(line)).reduce((first, second) -> second).orElseThrow().body).getAsJsonObject();
		}

		/** 게임이 마지막으로 알린 자리가 그 서버인지. */
		boolean playing(String sid) {
			if (count("POST /api/presence") == 0) {
				return false;
			}

			JsonObject told = body("POST /api/presence");
			return told.has("playing") && !told.get("playing").isJsonNull() && told.get("playing").getAsString().equals(sid);
		}

		/** 시계로 30초까지 기다린다 (연동은 틱이 아니라 시계로 재고, 게임 테스트의 틱은 시계보다 빠를 수 있다). */
		void await(ClientGameTestContext context, BooleanSupplier done, String what) {
			long end = System.nanoTime() + 30_000_000_000L;

			while (!context.computeOnClient(minecraft -> done.getAsBoolean())) {
				check(System.nanoTime() < end, what + " 이(가) 오지 않았습니다. 받은 요청: " + got + ", 화면 " + screenName(context));
				pauseTestThread(50);
				context.waitTick();
			}
		}

		@Override
		public void close() {
			http.stop(0);
			threads.shutdownNow();
		}
	}
}
