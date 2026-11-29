package io.github.lhj080902.cafeteria.test;

import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.fastpack.FastPack;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;

import java.nio.file.Files;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 서버 리소스팩 테스트 (선택 실행).
 *
 * <p>리소스팩을 요구하는 전용 서버를 띄워서 접속 → 나가기 → 재접속을 되풀이하고, 그때마다 리소스를 다시 읽은 횟수와
 * 걸린 시간을 로그에 남긴다. 무엇을 단정할지는 게임을 켰을 때의 상태로 정한다:
 * <ul>
 *   <li>내장 FastPack 이 동작 중이면 단계마다 다시 읽은 횟수와 팩이 적용돼 있는지를 단정한다.</li>
 *   <li>독립 FastPack 모드가 함께 있어 내장 쪽이 잠겨 있으면 바닐라 동작(들어가면 적용, 나가면 내림)을 단정한다.</li>
 *   <li>그 밖에는(내장 FastPack 을 끄고 서버 리소스팩을 다루는 다른 모드와의 호환성을 볼 때) 지금까지처럼 기록만 남긴다.</li>
 * </ul>
 *
 * <p>리소스팩 주소를 시스템 속성으로 줬을 때만 실행된다. 팩은 tools/pack_server.py 로 내보낸다.
 * <pre>
 *   -Dcafeteria.test.packUrl=http://127.0.0.1:포트/pack.zip -Dcafeteria.test.packSha1=해시
 *   [-Dcafeteria.test.serverPort=포트] [-Dcafeteria.test.sameServerOnly=true]
 *   [-Dcafeteria.test.expectKept=true] [-Dcafeteria.test.startOnly=true]
 * </pre>
 */
public class ServerResourcePackTest implements FabricClientGameTest {
	private static final String URL_PROPERTY = "cafeteria.test.packUrl";
	private static final String SHA1_PROPERTY = "cafeteria.test.packSha1";
	private static final String PORT_PROPERTY = "cafeteria.test.serverPort";
	/** true 면 "같은 서버 재접속" 단계만 하고 끝낸다 (서버에 있다가 게임을 끈 상황을 만들 때 쓴다) */
	private static final String SAME_SERVER_ONLY_PROPERTY = "cafeteria.test.sameServerOnly";
	/** true 면 지난 실행에서 남겨 둔 팩이 게임을 켤 때 이미 불려 있어야 한다 (내장 FastPack 이 동작 중일 때만 본다) */
	private static final String EXPECT_KEPT_PROPERTY = "cafeteria.test.expectKept";
	/** true 면 게임 시작 직후의 상태만 검사하고 끝낸다. 서버를 띄우지 않는다. */
	private static final String START_ONLY_PROPERTY = "cafeteria.test.startOnly";
	/** tools/pack_server.py 가 만든 팩이 바꿔 놓는 번역. 이 값이 보이면 팩이 적용된 것이다. */
	private static final String MARKER_KEY = "menu.singleplayer";
	private static final String MARKER_VALUE = "CAFETERIA PACK TEST";
	/** 설정에 저장해 둔 팩 목록에 끼워 넣을, 실제로는 없는 팩 이름. 바닐라가 완료에서 리소스를 다시 읽을 상황을 만든다. */
	private static final String MISSING_PACK = "cafeteria-test-missing-pack";
	private static final int TIMEOUT_TICKS = 20 * 180;
	private static final int ROUNDS = 3;

	/** 무엇을 단정할지. 게임을 켰을 때의 상태로 한 번 정한다. */
	private enum Mode {
		BUILT_IN("내장 FastPack"),
		LOCKED("잠김"),
		RECORD_ONLY("기록만");

		private final String label;

		Mode(String label) {
			this.label = label;
		}
	}

	/** 한 단계가 끝난 뒤 맞아야 하는 것: 그 단계에서 리소스를 다시 읽은 횟수와 팩이 적용돼 있는지. reloads 가 음수면 횟수는 보지 않는다. */
	private record Expected(int reloads, boolean orMore, boolean applied) {
		static Expected exactly(int reloads, boolean applied) {
			return new Expected(reloads, false, applied);
		}

		static Expected atLeast(int reloads, boolean applied) {
			return new Expected(reloads, true, applied);
		}

		static Expected appliedOnly(boolean applied) {
			return new Expected(-1, false, applied);
		}

		/** 로그와 실패 메시지에 쓰는 글: "다시 읽기 1번 이상, 팩 적용됨". */
		String describe() {
			String count = reloads < 0 ? "" : "다시 읽기 " + reloads + "번" + (orMore ? " 이상" : "") + ", ";
			return count + (applied ? "팩 적용됨" : "팩 적용 안 됨");
		}
	}

	/** 이 테스트가 요청됐는지. 요청됐으면 기본 테스트는 건너뛴다. */
	static boolean requested() {
		return System.getProperty(URL_PROPERTY) != null;
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!requested()) {
			return;
		}

		Mode mode = FastPack.standalonePresent() ? Mode.LOCKED : FastPack.rejoin() ? Mode.BUILT_IN : Mode.RECORD_ONLY;
		boolean expectKept = Boolean.getBoolean(EXPECT_KEPT_PROPERTY);
		// 어느 방식으로 돌았는지 남긴다. 단정할 생각으로 돌렸는데 기록만 남기고 통과하는 일을 로그에서 가려낼 수 있게.
		CafeteriaClient.LOGGER.info("PACKTEST 방식: {}", mode.label);

		AtomicInteger reloads = new AtomicInteger();
		context.runOnClient(minecraft -> ((ReloadableResourceManager) minecraft.getResourceManager())
			.registerReloadListener((ResourceManagerReloadListener) manager -> reloads.incrementAndGet()));

		Properties properties = new Properties();
		properties.setProperty("resource-pack", System.getProperty(URL_PROPERTY));
		properties.setProperty("resource-pack-sha1", System.getProperty(SHA1_PROPERTY, ""));
		properties.setProperty("require-resource-pack", "true");

		if (System.getProperty(PORT_PROPERTY) != null) {
			properties.setProperty("server-port", System.getProperty(PORT_PROPERTY));
		}

		// 0) 게임 시작 직후. 지난 실행에서 남겨 둔 팩은 "게임을 다시 켜도 유지"가 동작할 때만 미리 불려 있다. 잠겨 있으면 기록 파일이 있어도 불러오지 않는다.
		Expected atStart = switch (mode) {
			case BUILT_IN -> Expected.appliedOnly(expectKept);
			case LOCKED -> Expected.appliedOnly(false);
			case RECORD_ONLY -> null;
		};
		// 게임이 다 켜진 것을 FastPack 이 알아채고 미리 불러오기 표지를 지울 틈을 준다.
		step(context, "게임 시작 직후", reloads, () -> context.waitTicks(2), atStart);

		if (mode == Mode.BUILT_IN && Files.exists(FabricLoader.getInstance().getConfigDir().resolve("cafeteria-fastpack-loading"))) {
			throw new AssertionError("게임 시작 직후: 게임이 다 켜졌는데 미리 불러오기 표지 파일(config/cafeteria-fastpack-loading)이 남아 있습니다");
		}

		if (Boolean.getBoolean(START_ONLY_PROPERTY)) {
			CafeteriaClient.LOGGER.info("PACKTEST 완료");
			return;
		}

		// 1) 같은 서버에 접속 → 나가기 → 재접속을 되풀이한다.
		try (TestDedicatedServerContext server = context.worldBuilder().createServer(properties)) {
			int port = server.computeOnServer(MinecraftServer::getPort);

			if (mode == Mode.BUILT_IN) {
				sameServerWithFastPack(context, port, reloads, expectKept);
			} else {
				for (int round = 1; round <= ROUNDS; round++) {
					plainVisit(context, port, "같은 서버 " + round + "번째", reloads, mode);
				}
			}
		}

		if (Boolean.getBoolean(SAME_SERVER_ONLY_PROPERTY)) {
			CafeteriaClient.LOGGER.info("PACKTEST 완료");
			return;
		}

		// 2) 같은 팩을 쓰는 다른 서버(다른 포트)로 간다.
		if (System.getProperty(PORT_PROPERTY) != null) {
			properties.setProperty("server-port", String.valueOf(Integer.parseInt(System.getProperty(PORT_PROPERTY)) + 1));
		}

		try (TestDedicatedServerContext server = context.worldBuilder().createServer(properties)) {
			int port = server.computeOnServer(MinecraftServer::getPort);

			if (mode == Mode.BUILT_IN) {
				// 남겨 둔 팩을 정리하는 다시 읽기와 새 서버의 팩을 올리는 다시 읽기가 따로 돌 수도, 하나로 합쳐질 수도 있어서 "1번 이상"으로 본다.
				visit(context, port, "다른 서버", reloads, Expected.atLeast(1, true), Expected.exactly(0, true));
			} else {
				plainVisit(context, port, "다른 서버", reloads, mode);
			}
		}

		// 3) 싱글 월드에 들어간다. 서버 리소스팩이 싱글 월드까지 따라오면 안 된다.
		int before = reloads.get();
		long started = System.nanoTime();

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			context.waitTicks(5);
			context.waitFor(minecraft -> minecraft.getOverlay() == null, TIMEOUT_TICKS);
			context.waitTicks(20);
			finishStep(context, "싱글 월드 진입", reloads, before, started, Expected.appliedOnly(false));
		}

		CafeteriaClient.LOGGER.info("PACKTEST 완료");
	}

	/** 내장 FastPack 이 동작 중일 때의 같은 서버 단계: 접속, 나가기, 변경 없는 완료, 재접속, 껐다 켜기. */
	private static void sameServerWithFastPack(ClientGameTestContext context, int port, AtomicInteger reloads, boolean expectKept) {
		// 처음 들어갈 때 팩을 올리느라 한 번 다시 읽는다. 지난 실행에서 남겨 둔 팩을 게임을 켤 때 미리 불러왔으면 그것도 없다. 나갈 때는 팩을 남겨 둔다.
		visit(context, port, "같은 서버 1번째", reloads, Expected.exactly(expectKept ? 0 : 1, true), Expected.exactly(0, true));

		// 변경 없는 완료 (사용자가 실제로 겪던 상황): 팩을 남겨 둔 채 타이틀 화면에서 리소스팩 화면을 열어 아무것도 바꾸지 않고 완료를 누른다.
		step(context, "변경 없는 완료", reloads, () -> doneWithoutChanges(context), Expected.exactly(0, true));

		for (int round = 2; round <= ROUNDS; round++) {
			visit(context, port, "같은 서버 " + round + "번째", reloads, Expected.exactly(0, true), Expected.exactly(0, true));
		}

		// 껐다 켜기: 접속한 채로 모듈을 끄면 나갈 때 바닐라가 팩을 내린다. 다시 켜고 들어가면 팩이 없으므로, 같은 팩이라고 건너뛰지 말고 올려야 한다.
		step(context, "껐다 켜기: 접속", reloads, () -> join(context, port), Expected.exactly(0, true));
		context.runOnClient(minecraft -> Modules.FASTPACK.setEnabled(false));
		context.waitTicks(5);

		try {
			step(context, "껐다 켜기: 끄고 나가기", reloads, () -> leave(context), Expected.appliedOnly(false));
		} finally {
			context.runOnClient(minecraft -> Modules.FASTPACK.setEnabled(true));
		}

		context.waitTicks(5);
		visit(context, port, "껐다 켜기: 켜고 재접속", reloads, Expected.exactly(1, true), Expected.exactly(0, true));
	}

	/**
	 * 타이틀 화면에서 리소스팩 화면을 열어 아무것도 바꾸지 않고 완료를 누른다.
	 * 그 전에 바닐라라면 리소스를 다시 읽을 상황(설정에 저장해 둔 팩 목록과 선택된 팩 목록이 다름)을 만들어 둔다. 그래야 다시 읽지 않은 것이 FastPack 덕분임을 알 수 있다.
	 */
	private static void doneWithoutChanges(ClientGameTestContext context) {
		context.runOnClient(minecraft -> minecraft.options.resourcePacks.add(MISSING_PACK));
		CafeteriaClientGameTest.openPackScreen(context);
		List<List<String>> compared = CafeteriaClientGameTest.packListsVanillaCompares(context);

		if (compared.get(0).equals(compared.get(1))) {
			throw new AssertionError("변경 없는 완료: 바닐라가 리소스를 다시 읽을 상황이 아니라서 검사할 수 없습니다: " + compared);
		}

		// 월드 밖에서는 화면을 닫으면 타이틀 화면으로 돌아간다.
		CafeteriaClientGameTest.clickDoneOnPackScreen(context);
	}

	/**
	 * 내장 FastPack 이 동작하지 않을 때의 방문: 들어가면 팩이 적용돼 있어야 한다.
	 * 잠겨 있으면 나온 뒤에 팩이 내려가 있어야 하고(바닐라 동작), 그 밖에는 나온 뒤의 상태를 기록만 한다 (팩을 남겨 두는 다른 모드가 있을 수 있다).
	 */
	private static void plainVisit(ClientGameTestContext context, int port, String name, AtomicInteger reloads, Mode mode) {
		visit(context, port, name, reloads, Expected.appliedOnly(true), mode == Mode.LOCKED ? Expected.appliedOnly(false) : null);
	}

	/** 서버에 들어갔다가 나온다. 들어간 뒤와 나온 뒤에 각각 기록을 남기고 단정한다. */
	private static void visit(ClientGameTestContext context, int port, String name, AtomicInteger reloads, Expected afterJoin, Expected afterLeave) {
		step(context, name + " 접속", reloads, () -> join(context, port), afterJoin);
		step(context, name + " 나가기", reloads, () -> leave(context), afterLeave);
	}

	/** 단계 하나를 실행하고 기록을 남긴 뒤 단정한다 (finishStep). */
	private static void step(ClientGameTestContext context, String name, AtomicInteger reloads, Runnable action, Expected expected) {
		int before = reloads.get();
		long started = System.nanoTime();
		action.run();
		finishStep(context, name, reloads, before, started, expected);
	}

	/**
	 * 단계가 끝난 뒤: 기록을 남기고, 그 단계에서 리소스를 다시 읽은 횟수와 팩 적용 여부가 기대와 같은지 본다.
	 * expected 가 null 이면 기록만 남긴다.
	 */
	private static void finishStep(ClientGameTestContext context, String name, AtomicInteger reloads, int reloadsBefore, long startedNanos, Expected expected) {
		int reloaded = reloads.get() - reloadsBefore;
		boolean applied = packApplied(context);
		CafeteriaClient.LOGGER.info("PACKTEST {} | 리소스 다시 읽은 횟수(누적)={} | 팩 적용됨={} | 걸린 시간(ms)={} | 이 단계에서 다시 읽은 횟수={} | 기대: {}",
			name, reloads.get(), applied, (System.nanoTime() - startedNanos) / 1_000_000L, reloaded, expected == null ? "없음 (기록만)" : expected.describe());

		if (expected == null) {
			return;
		}

		if (expected.reloads() >= 0 && (expected.orMore() ? reloaded < expected.reloads() : reloaded != expected.reloads())) {
			throw new AssertionError(name + ": 리소스를 다시 읽은 횟수가 기대와 다릅니다 (기대 " + expected.reloads() + "번" + (expected.orMore() ? " 이상" : "") + ", 실제 " + reloaded + "번)");
		}

		if (applied != expected.applied()) {
			throw new AssertionError(name + ": 서버 리소스팩 적용 여부가 기대와 다릅니다 (기대 " + (expected.applied() ? "적용됨" : "적용 안 됨") + ", 실제 " + (applied ? "적용됨" : "적용 안 됨")
				+ ", 이 단계에서 리소스를 다시 읽은 횟수 " + reloaded + "번)");
		}
	}

	private static boolean packApplied(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> MARKER_VALUE.equals(I18n.get(MARKER_KEY)));
	}

	/** 서버 리소스팩을 묻지 않고 받도록 설정한 서버 항목으로 접속하고, 월드에 들어갈 때까지 기다린다. */
	private static void join(ClientGameTestContext context, int port) {
		String address = "localhost:" + port;
		context.runOnClient(minecraft -> {
			ServerData server = new ServerData("Cafeteria pack test", address, ServerData.Type.OTHER);
			server.setResourcePackStatus(ServerData.ServerPackStatus.ENABLED);
			ConnectScreen.startConnecting(minecraft.screen, minecraft, ServerAddress.parseString(address), server, false, null);
		});
		context.waitFor(minecraft -> minecraft.level != null && minecraft.player != null && minecraft.getOverlay() == null && minecraft.screen == null, TIMEOUT_TICKS);
		context.waitTicks(20);
		// 리소스 다시 읽기가 잇달아 두 번 요청되면 둘째는 첫째가 끝난 다음 틱에 시작한다. 그 사이에 위 조건이 맞아 버렸을 수 있으므로 한 번 더 기다린다.
		context.waitFor(minecraft -> minecraft.getOverlay() == null, TIMEOUT_TICKS);
		context.waitTicks(5);
	}

	private static void leave(ClientGameTestContext context) {
		context.runOnClient(minecraft -> {
			minecraft.level.disconnect();
			minecraft.disconnect();
		});
		context.waitFor(minecraft -> minecraft.level == null, TIMEOUT_TICKS);
		context.setScreen(TitleScreen::new);
		// 팩을 내리느라 리소스를 다시 읽는 경우 그것이 끝날 때까지 기다린다.
		context.waitTicks(5);
		context.waitFor(minecraft -> minecraft.getOverlay() == null, TIMEOUT_TICKS);
		context.waitTicks(20);
	}
}
