package io.github.lhj080902.cafeteria.test;

import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.fastpack.FastPack;
import io.github.lhj080902.cafeteria.fastpack.FastPackServer;
import io.github.lhj080902.cafeteria.fastpack.ServerPackOrder;
import io.github.lhj080902.cafeteria.gui.Motion;
import io.github.lhj080902.cafeteria.pack.PackLoading;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.Overlay;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.packs.PackSelectionModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.server.DownloadedPackSource;
import net.minecraft.client.resources.server.PackReloadConfig;
import net.minecraft.client.resources.server.ServerPackManager;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundResourcePackPushPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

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
 * <p>리소스팩 주소를 시스템 속성으로 줬을 때만 실행된다. 팩은 shared/tools/pack_server.py 로 내보낸다.
 * <pre>
 *   -Dcafeteria.test.packUrl=http://127.0.0.1:포트/pack.zip -Dcafeteria.test.packSha1=해시
 *   [-Dcafeteria.test.serverPort=포트] [-Dcafeteria.test.sameServerOnly=true]
 *   [-Dcafeteria.test.expectKept=true] [-Dcafeteria.test.startOnly=true]
 *   [-Dcafeteria.test.changedPackUrl=주소 -Dcafeteria.test.changedPackSha1=해시]   (pack_server.py --marker "CAFETERIA PACK TEST 2")
 *   [-Dcafeteria.test.brokenPackUrl=주소 -Dcafeteria.test.brokenPackSha1=해시]     (pack_server.py --broken)
 *   [-Dcafeteria.test.order=true]   ("서버 팩 순서 변경 허용"만 검사하고 끝낸다. 내장 FastPack 이 동작 중이어야 한다)
 * </pre>
 */
public class ServerResourcePackTest implements FabricClientGameTest {
	private static final String URL_PROPERTY = "cafeteria.test.packUrl";
	private static final String SHA1_PROPERTY = "cafeteria.test.packSha1";
	/** 같은 서버가 팩을 바꾼 상황에 쓸, 내용이 다른 팩. 줬을 때만 그 단계를 한다 (내장 FastPack 이 동작 중일 때). */
	private static final String CHANGED_URL_PROPERTY = "cafeteria.test.changedPackUrl";
	private static final String CHANGED_SHA1_PROPERTY = "cafeteria.test.changedPackSha1";
	/** 게임이 팩으로 읽지 못하는 파일. 줬을 때만 그 단계를 한다 (내장 FastPack 이 동작 중일 때). */
	private static final String BROKEN_URL_PROPERTY = "cafeteria.test.brokenPackUrl";
	private static final String BROKEN_SHA1_PROPERTY = "cafeteria.test.brokenPackSha1";
	private static final String PORT_PROPERTY = "cafeteria.test.serverPort";
	/** true 면 "같은 서버 재접속" 단계만 하고 끝낸다 (서버에 있다가 게임을 끈 상황을 만들 때 쓴다) */
	private static final String SAME_SERVER_ONLY_PROPERTY = "cafeteria.test.sameServerOnly";
	/** true 면 지난 실행에서 남겨 둔 팩이 게임을 켤 때 이미 불려 있어야 한다 (내장 FastPack 이 동작 중일 때만 본다) */
	private static final String EXPECT_KEPT_PROPERTY = "cafeteria.test.expectKept";
	/** true 면 게임 시작 직후의 상태만 검사하고 끝낸다. 서버를 띄우지 않는다. */
	private static final String START_ONLY_PROPERTY = "cafeteria.test.startOnly";
	/** true 면 "서버 팩 순서 변경 허용"만 검사하고 끝낸다 (serverPackOrder). 내장 FastPack 이 동작 중이 아니면 실패한다. */
	private static final String ORDER_PROPERTY = "cafeteria.test.order";
	/** shared/tools/pack_server.py 가 만든 팩이 바꿔 놓는 번역. 이 값이 보이면 팩이 적용된 것이다. */
	private static final String MARKER_KEY = "menu.singleplayer";
	private static final String MARKER_VALUE = "CAFETERIA PACK TEST";
	/** 내용이 바뀐 팩이 같은 번역을 바꿔 놓는 값. 처음 팩과 달라서 어느 팩이 적용돼 있는지 가려낼 수 있다. */
	private static final String CHANGED_MARKER_VALUE = "CAFETERIA PACK TEST 2";
	/** 싱글 월드의 폴더에 넣는 팩(resources.zip)이 같은 번역을 바꿔 놓는 값. */
	private static final String WORLD_MARKER_VALUE = "CAFETERIA WORLD PACK TEST";
	/**
	 * 테스트 서버가 보내는 팩의 id. 팩이 달라져도 같은 id 를 쓴다 (서버가 주소와 id 는 그대로 두고 팩 내용만 바꾼 상황).
	 * 정해 주지 않으면 서버가 팩 주소에서 id 를 만들면서 켤 때마다 경고를 남기고, 받은 팩의 저장 경로(downloads/팩 id/해시)가 팩 주소에 묶인다.
	 */
	private static final String PACK_ID = "5f1c2a7e-3b4d-4c6e-9a8f-0d1e2f3a4b5c";
	/** 같은 팩 파일을 다른 id 로 보낼 때 쓰는 id. */
	private static final String OTHER_PACK_ID = "c4b3a2f1-e0d9-4f8a-9e6c-4d3b7e2a1c5f";
	/** 다른 서버에 들어간 뒤 남겨 둔 팩을 정리하기 전에 기다리는 틱 수 (DownloadedPackSourceMixin 의 RELOAD_GRACE_TICKS). */
	private static final int RELOAD_GRACE_TICKS = 40;
	/** 설정에 저장해 둔 팩 목록에 끼워 넣을, 실제로는 없는 팩 이름. 바닐라가 완료에서 리소스를 다시 읽을 상황을 만든다. */
	private static final String MISSING_PACK = "cafeteria-test-missing-pack";
	/**
	 * 서버 팩 순서 검사가 리소스팩 폴더에 만드는 내 팩. 서버 팩과 같은 번역을 다른 글로 바꿔 놓아서,
	 * 그 번역이 어느 글로 보이는지로 서버 팩과 내 팩 가운데 어느 쪽이 위에 있는지(이기는 쪽)를 가려낸다.
	 */
	private static final String ORDER_PACK = "cafeteria-order-test";
	private static final String ORDER_PACK_ID = "file/" + ORDER_PACK;
	private static final String ORDER_MARKER_VALUE = "CAFETERIA ORDER TEST";
	/** 내용이 없는 팩. 리소스팩 화면에서 켰다가 끄는 데만 쓴다. */
	private static final String ORDER_OTHER_PACK = "cafeteria-order-test-other";
	private static final String ORDER_OTHER_PACK_ID = "file/" + ORDER_OTHER_PACK;
	/** 서버 팩보다 위에 둔 내 팩을 적어 두는 기억 파일 (설정 폴더). */
	private static final String ORDER_FILE = "cafeteria-server-pack-order.json";
	private static final String SERVER_WINS = "서버 팩";
	private static final String MINE_WINS = "내 팩";
	private static final int TIMEOUT_TICKS = 20 * 180;
	/** 멈춤을 가려내는 기다림(waitOrFail)의 제한. 리소스를 한 번 다시 읽는 데는 몇 초면 된다. */
	private static final int STUCK_TIMEOUT_TICKS = 20 * 60;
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
		// 게임 테스트는 화면의 움직임을 끈 채로 돈다 (움직임은 testMotion 만 켜고 잰다).
		Motion.setEnabled(false);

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

		String packUrl = System.getProperty(URL_PROPERTY);
		String packSha1 = System.getProperty(SHA1_PROPERTY, "");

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

		if (Boolean.getBoolean(ORDER_PROPERTY)) {
			if (mode != Mode.BUILT_IN) {
				throw new AssertionError("서버 팩 순서 검사(cafeteria.test.order)는 내장 FastPack 이 동작 중일 때만 할 수 있습니다: " + mode.label);
			}

			serverPackOrder(context, packUrl, packSha1, reloads);

			// 마지막 실행의 맨 끝이라 마지막 서버 팩 기록이 바뀌어도 된다. 전용 서버를 켜는 작업이 여기뿐이라 잠수크래프트 연동도 여기서 본다.
			try (TestDedicatedServerContext server = context.worldBuilder().createServer(serverProperties(null, null, false, 1))) {
				JamsucraftTests.testPlaying(context, server.computeOnServer(MinecraftServer::getPort), address -> new ServerData("Cafeteria pack test", address, ServerData.Type.OTHER), Runnable::run);
			}

			CafeteriaClient.LOGGER.info("PACKTEST 완료");
			return;
		}

		// 1) 같은 서버에 접속 → 나가기 → 재접속을 되풀이한다.
		try (TestDedicatedServerContext server = context.worldBuilder().createServer(serverProperties(packUrl, packSha1, true, 0))) {
			int port = server.computeOnServer(MinecraftServer::getPort);

			if (mode == Mode.BUILT_IN) {
				sameServerWithFastPack(context, port, reloads, expectKept);
			} else {
				for (int round = 1; round <= ROUNDS; round++) {
					plainVisit(context, port, "같은 서버 " + round + "번째", reloads, mode);
				}
			}
		}

		// 여기까지 오면 팩을 남겨 둔 상태다. 아래 두 단계는 같은 주소의 서버를 설정만 바꿔 다시 띄워서 보고, 끝나면 처음 팩을 남겨 둔 상태로 돌아온다.
		if (mode == Mode.BUILT_IN) {
			declinedPacks(context, packUrl, packSha1, reloads);
			otherPacksFromSameServer(context, packUrl, packSha1, reloads);
		}

		if (Boolean.getBoolean(SAME_SERVER_ONLY_PROPERTY)) {
			CafeteriaClient.LOGGER.info("PACKTEST 완료");
			return;
		}

		// 2) 다른 서버(다른 포트)로 간다.
		if (mode == Mode.BUILT_IN) {
			otherServersWithFastPack(context, packUrl, packSha1, reloads);
		} else {
			try (TestDedicatedServerContext server = context.worldBuilder().createServer(serverProperties(packUrl, packSha1, true, 1))) {
				plainVisit(context, server.computeOnServer(MinecraftServer::getPort), "다른 서버", reloads, mode);
			}
		}

		// 3) 싱글 월드에 들어간다. 서버 리소스팩이 싱글 월드까지 따라오면 안 된다.
		int before = reloads.get();
		long started = System.nanoTime();
		TestWorldSave save;

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			save = world.getWorldSave();
			context.waitTicks(5);
			context.waitFor(minecraft -> minecraft.gui.overlay() == null, TIMEOUT_TICKS);
			context.waitTicks(20);
			finishStep(context, "싱글 월드 진입", reloads, before, started, Expected.appliedOnly(false));
		}

		// 4) 같은 월드에 리소스팩을 넣고(resources.zip), 서버 팩을 남겨 둔 채로 다시 연다.
		if (mode == Mode.BUILT_IN) {
			worldWithBundledPack(context, save, packUrl, packSha1, reloads);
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
	 * 내장 FastPack 이 동작 중일 때 다른 서버로 가는 단계. 남겨 둔 팩은 새 서버가 무엇을 보내는지 본 다음에 정리하므로, 어느 경우에도 리소스를 두 번 다시 읽지 않는다.
	 * 처음 팩을 포트 +0 서버의 것으로 남겨 둔 상태에서 시작하고, 그 상태로 돌아와 끝난다.
	 */
	private static void otherServersWithFastPack(ClientGameTestContext context, String packUrl, String packSha1, AtomicInteger reloads) {
		// 새 서버가 같은 팩 파일을 보내면 다시 읽을 것이 없다.
		try (TestDedicatedServerContext server = context.worldBuilder().createServer(serverProperties(packUrl, packSha1, true, 1))) {
			visit(context, server.computeOnServer(MinecraftServer::getPort), "다른 서버(같은 팩)", reloads, Expected.exactly(0, true), Expected.exactly(0, true));
		}

		// 서버가 팩 id 만 바꿔서 보내면 파일을 다른 폴더에 새로 받는다. 그래도 내용이 같은 파일이므로 다시 읽지 않는다.
		Properties otherId = serverProperties(packUrl, packSha1, true, 1);
		otherId.setProperty("resource-pack-id", OTHER_PACK_ID);

		try (TestDedicatedServerContext server = context.worldBuilder().createServer(otherId)) {
			visit(context, server.computeOnServer(MinecraftServer::getPort), "id 만 다른 같은 팩", reloads, Expected.exactly(0, true), Expected.exactly(0, true));
		}

		String changedUrl = System.getProperty(CHANGED_URL_PROPERTY);
		String changedSha1 = System.getProperty(CHANGED_SHA1_PROPERTY, "");

		if (changedUrl != null) {
			// 새 서버가 다른 팩을 보내면 남겨 둔 팩을 내리는 일과 새 팩을 올리는 일을 한 번에 한다.
			try (TestDedicatedServerContext server = context.worldBuilder().createServer(serverProperties(changedUrl, changedSha1, true, 0))) {
				int port = server.computeOnServer(MinecraftServer::getPort);
				step(context, "다른 서버(다른 팩) 접속", reloads, () -> join(context, port), Expected.exactly(1, false));
				requireChangedPack(context, "다른 서버(다른 팩) 접속", true);
				step(context, "다른 서버(다른 팩) 나가기", reloads, () -> leave(context), Expected.exactly(0, false));
				requireChangedPack(context, "다른 서버(다른 팩) 나가기", true);
			}

			// 다른 서버에 들어가지 못하고 쫓겨나면 아무것도 바뀌지 않는다: 앞 서버의 팩이 그대로 남고, 돌아가면 다시 읽지 않는다.
			Properties whitelisted = serverProperties(null, null, false, 1);
			whitelisted.setProperty("white-list", "true");

			try (TestDedicatedServerContext server = context.worldBuilder().createServer(whitelisted)) {
				int port = server.computeOnServer(MinecraftServer::getPort);
				// 26.x 의 게임 테스트 API 는 서버를 켤 때 이 플레이어를 화이트리스트에 넣어 준다. 그대로 두면 쫓겨나지 않는다.
				server.runOnServer(minecraftServer -> minecraftServer.getPlayerList().getWhiteList().clear());
				step(context, "다른 서버(들어가지 못함)", reloads, () -> {
					startJoining(context, port, ServerData.ServerPackStatus.ENABLED);
					waitOrFail(context, "다른 서버(들어가지 못함)", "접속 끊김 화면", minecraft -> minecraft.gui.screen() instanceof DisconnectedScreen);
					context.waitTicks(RELOAD_GRACE_TICKS + 20);
				}, Expected.exactly(0, false));
				requireChangedPack(context, "다른 서버(들어가지 못함)", true);
				requireRecord("다른 서버(들어가지 못함)", true);
				context.setScreen(TitleScreen::new);
			}

			try (TestDedicatedServerContext server = context.worldBuilder().createServer(serverProperties(changedUrl, changedSha1, true, 0))) {
				visit(context, server.computeOnServer(MinecraftServer::getPort), "들어가지 못한 뒤 앞 서버", reloads, Expected.exactly(0, false), Expected.exactly(0, false));
				requireChangedPack(context, "들어가지 못한 뒤 앞 서버", true);
			}

			otherServerWithoutPack(context, reloads);
		}

		// 처음 팩을 다시 남겨 둔다.
		try (TestDedicatedServerContext server = context.worldBuilder().createServer(serverProperties(packUrl, packSha1, true, 0))) {
			visit(context, server.computeOnServer(MinecraftServer::getPort), "다른 서버 뒤 처음 팩", reloads, Expected.exactly(changedUrl == null ? 0 : 1, true), Expected.exactly(0, true));
		}

		if (changedUrl != null) {
			packPushedInOtherWorld(context, packUrl, packSha1, changedUrl, changedSha1, reloads);
			packPushedWhileDropping(context, packUrl, packSha1, changedUrl, changedSha1, reloads);
		}

		joiningBeforeConnectionOpens(context);
	}

	/** 바뀐 팩을 남겨 둔 채 팩을 보내지 않는 서버에 들어간다: 서버가 팩을 보낼 틈을 준 뒤에 남겨 둔 팩을 내린다. */
	private static void otherServerWithoutPack(ClientGameTestContext context, AtomicInteger reloads) {
		String name = "다른 서버(팩 없음) 접속";

		try (TestDedicatedServerContext server = context.worldBuilder().createServer(serverProperties(null, null, false, 1))) {
			int port = server.computeOnServer(MinecraftServer::getPort);

			step(context, name, reloads, () -> {
				startJoining(context, port, ServerData.ServerPackStatus.ENABLED);
				waitOrFail(context, name, "남겨 둔 팩을 내리는 리소스 다시 읽기의 시작", minecraft -> minecraft.gui.overlay() != null);
				int ticks = context.computeOnClient(minecraft -> minecraft.player == null ? -1 : minecraft.player.tickCount);

				// 월드에 들어온 뒤에 팩을 보내는 서버(플러그인)가 많다. 너무 일찍 내리면 그 팩을 올리느라 또 읽게 된다.
				if (ticks < RELOAD_GRACE_TICKS - 2) {
					throw new AssertionError(name + ": 서버가 팩을 보낼 틈을 주지 않고 남겨 둔 팩을 내리기 시작했습니다 (월드에 들어온 지 " + ticks + "틱)");
				}

				waitUntilJoined(context);
			}, Expected.exactly(1, false));
			requireChangedPack(context, name, false);
			requireRecord(name, false);
			step(context, "다른 서버(팩 없음) 나가기", reloads, () -> leave(context), Expected.exactly(0, false));
		}
	}

	/**
	 * 처음 팩을 남겨 둔 채 다른 서버에 들어갔는데, 그 서버가 월드에 들어온 뒤에 팩을 보내고 받겠느냐고 묻는다 (플러그인이 팩을 보내는 흔한 방식).
	 * 물음에 답하는 동안에는 아무리 오래 걸려도 남겨 둔 팩을 내리지 않고, "예"를 누르면 한 번만 다시 읽는다.
	 */
	private static void packPushedInOtherWorld(ClientGameTestContext context, String packUrl, String packSha1, String changedUrl, String changedSha1, AtomicInteger reloads) {
		String name = "다른 서버(월드에서 물음)";

		try (TestDedicatedServerContext server = context.worldBuilder().createServer(serverProperties(null, null, false, 1))) {
			int port = server.computeOnServer(MinecraftServer::getPort);

			step(context, name + " 접속", reloads, () -> {
				startJoining(context, port, ServerData.ServerPackStatus.PROMPT);
				waitOrFail(context, name, "월드에 들어옴", minecraft -> minecraft.player != null);
				server.runOnServer(minecraftServer -> minecraftServer.getPlayerList().getPlayers().forEach(player -> player.connection.send(
					new ClientboundResourcePackPushPacket(UUID.fromString(PACK_ID), changedUrl, changedSha1, false, Optional.empty()))));
				waitOrFail(context, name, "서버 리소스팩을 받겠느냐는 물음", minecraft -> minecraft.gui.screen() instanceof ConfirmScreen);
				int before = reloads.get();
				context.waitTicks(RELOAD_GRACE_TICKS + 20);

				if (reloads.get() != before || context.computeOnClient(minecraft -> minecraft.gui.overlay() != null)) {
					throw new AssertionError(name + ": 서버 리소스팩을 받겠느냐고 묻는 동안에 남겨 둔 팩을 내리느라 리소스를 다시 읽었습니다");
				}

				context.clickScreenButton("gui.yes");
				waitOrFail(context, name, "새 팩을 올리는 리소스 다시 읽기의 시작", minecraft -> minecraft.gui.overlay() != null);
				waitUntilJoined(context);
				context.waitTicks(RELOAD_GRACE_TICKS + 20);
			}, Expected.exactly(1, false));
			requireChangedPack(context, name + " 접속", true);
			step(context, name + " 나가기", reloads, () -> leave(context), Expected.exactly(0, false));
		}

		// 처음 팩을 다시 남겨 둔다.
		try (TestDedicatedServerContext server = context.worldBuilder().createServer(serverProperties(packUrl, packSha1, true, 0))) {
			visit(context, server.computeOnServer(MinecraftServer::getPort), "월드에서 물은 뒤 처음 팩", reloads, Expected.exactly(1, true), Expected.exactly(0, true));
		}
	}

	/**
	 * 처음 팩을 남겨 둔 채 다른 서버에 들어가서 남겨 둔 팩을 내리느라 리소스를 다시 읽고 있는데, 그제야 서버가 팩을 보낸다 (로그인을 마쳐야 팩을 보내는 서버 등).
	 * 바닐라는 새 팩의 다시 읽기를 뒤로 밀어 두고, 앞의 다시 읽기가 끝날 때 새 팩도 적용됐다고 본다. 그때 적으면 앞의 다시 읽기에 걸린 시간이 새 팩의 것으로 남아서,
	 * 적용에 오래 걸리는 팩도 게임을 켤 때마다 미리 불러오게 된다. 기록은 새 팩이 정말로 올라간 다음에, 그 팩을 올리는 데 걸린 시간으로 남아야 한다.
	 */
	private static void packPushedWhileDropping(ClientGameTestContext context, String packUrl, String packSha1, String changedUrl, String changedSha1, AtomicInteger reloads) {
		String name = "다른 서버(내리는 중에 팩이 옴)";
		// 새 팩의 적용이 맡겨지기 전에 앞의 다시 읽기가 끝나 버리지 않게 붙들어 둔다 (준비 단계는 게임 스레드가 아니라 작업 스레드에서 돈다).
		CountDownLatch requested = new CountDownLatch(1);
		context.runOnClient(minecraft -> ((ReloadableResourceManager) minecraft.getResourceManager()).registerReloadListener(new SimplePreparableReloadListener<Boolean>() {
			@Override
			protected Boolean prepare(ResourceManager manager, ProfilerFiller profiler) {
				try {
					return requested.await(60, TimeUnit.SECONDS);
				} catch (InterruptedException e) {
					throw new IllegalStateException(e);
				}
			}

			@Override
			protected void apply(Boolean released, ResourceManager manager, ProfilerFiller profiler) {
			}
		}));

		try (TestDedicatedServerContext server = context.worldBuilder().createServer(serverProperties(null, null, false, 1))) {
			int port = server.computeOnServer(MinecraftServer::getPort);

			step(context, name + " 접속", reloads, () -> {
				startJoining(context, port, ServerData.ServerPackStatus.ENABLED);
				waitOrFail(context, name, "남겨 둔 팩을 내리는 리소스 다시 읽기의 시작", minecraft -> minecraft.gui.overlay() != null);
				Overlay dropping = context.computeOnClient(minecraft -> minecraft.gui.overlay());
				server.runOnServer(minecraftServer -> minecraftServer.getPlayerList().getPlayers().forEach(player -> player.connection.send(
					new ClientboundResourcePackPushPacket(UUID.fromString(PACK_ID), changedUrl, changedSha1, false, Optional.empty()))));
				waitOrFail(context, name, "새 팩의 적용이 맡겨짐", ServerResourcePackTest::packRequested);
				requested.countDown();
				waitOrFail(context, name, "남겨 둔 팩을 내리는 리소스 다시 읽기의 끝", minecraft -> minecraft.gui.overlay() != dropping);
				requireRecord(name + ": 아직 새 팩이 올라가지 않음", false);
				waitUntilJoined(context);
			}, Expected.exactly(2, false));
			requireChangedPack(context, name + " 접속", true);
			requireRecord(name + " 접속", true);
			requireRecordedSeconds(name + " 접속");
			step(context, name + " 나가기", reloads, () -> leave(context), Expected.exactly(0, false));
		}

		// 처음 팩을 다시 남겨 둔다.
		try (TestDedicatedServerContext server = context.worldBuilder().createServer(serverProperties(packUrl, packSha1, true, 0))) {
			visit(context, server.computeOnServer(MinecraftServer::getPort), "내리는 중에 팩이 온 뒤 처음 팩", reloads, Expected.exactly(1, true), Expected.exactly(0, true));
		}
	}

	/**
	 * 바닐라는 연결이 맺어지자마자 서버에 들어간다고 알리는데, 네트워크 스레드는 그보다 조금 늦게 "연결이 열렸다"고 적기도 한다. 그 사이의 연결은 isConnected() 가 거짓이다.
	 * 그것을 끊긴 연결로 보면 남겨 둔 팩을 내리는 일이 취소되어, 팩을 보내지 않는 다른 서버에서 앞 서버의 팩이 계속 보인다.
	 */
	private static void joiningBeforeConnectionOpens(ClientGameTestContext context) {
		String name = "다른 서버(연결이 열리는 중)";

		if (context.computeOnClient(minecraft -> FastPack.keptServer()) == null) {
			throw new AssertionError(name + ": 남겨 둔 팩이 없어서 검사할 수 없습니다");
		}

		context.runOnClient(minecraft -> FastPackServer.connecting("cafeteria-test-other-server", 25565, false));
		DownloadedPackSource source = context.computeOnClient(Minecraft::getDownloadedPackSource);
		// 실제로도 게임 스레드가 아닌 접속용 스레드에서 부른다.
		source.configureForServerControl(new Connection(PacketFlow.CLIENTBOUND), ServerPackManager.PackPromptStatus.PENDING);
		context.waitTicks(3);
		boolean deferred = context.computeOnClient(minecraft -> {
			try {
				Field field = DownloadedPackSource.class.getDeclaredField("cafeteria$reloadDeferred");
				field.setAccessible(true);
				return field.getBoolean(minecraft.getDownloadedPackSource());
			} catch (ReflectiveOperationException e) {
				throw new AssertionError(e);
			}
		});
		CafeteriaClient.LOGGER.info("PACKTEST {} | 남겨 둔 팩의 정리를 미뤄 둔 채로 있음={} | 기대: 그대로", name, deferred);

		if (!deferred) {
			throw new AssertionError(name + ": 아직 열리는 중인 연결을 끊긴 것으로 보고 남겨 둔 팩의 정리를 취소했습니다");
		}
	}

	/**
	 * "서버 팩 순서 변경 허용" (cafeteria.test.order). 서버 팩과 같은 번역을 바꾸는 내 팩을 켜 두고, 리소스팩 화면이 하는 대로 서버 팩을 옮겨 가며
	 * 그 번역이 어느 쪽 글로 보이는지(이기는 쪽)와 리소스를 다시 읽은 횟수를 본다.
	 * 리소스팩 화면을 띄우는 대신 그 화면이 쓰는 모델(PackSelectionModel)을 화면과 같은 순서로 만들어서 다룬다 (onPackScreen).
	 * 끝나면 내 팩, 기억 파일, 바꾼 설정을 되돌려 놓는다.
	 */
	private static void serverPackOrder(ClientGameTestContext context, String packUrl, String packSha1, AtomicInteger reloads) {
		Path packFolder = context.computeOnClient(Minecraft::getResourcePackDirectory);
		Path memory = FabricLoader.getInstance().getConfigDir().resolve(ORDER_FILE);

		// 준비: FastPack 의 설정을 기본으로(스위치 꺼짐) 두고, 지난 실행이 도중에 실패해서 남긴 것이 있으면 치우고, 내 팩 둘을 만든다.
		context.runOnClient(minecraft -> {
			Modules.FASTPACK.resetSettings();
			Modules.FASTPACK.setEnabled(true);
		});

		try {
			Files.deleteIfExists(memory);
			deleteFolder(packFolder.resolve(ORDER_PACK));
			deleteFolder(packFolder.resolve(ORDER_OTHER_PACK));
			writePack(packFolder.resolve(ORDER_PACK), true);
			writePack(packFolder.resolve(ORDER_OTHER_PACK), false);
		} catch (IOException e) {
			throw new AssertionError("서버 팩 순서 검사에 쓸 리소스팩을 만들 수 없습니다: " + packFolder, e);
		}

		// 1) 내 팩을 켜고 다시 읽는다. 아직 서버 팩이 없으므로 내 팩의 글이 보인다 (이것이 보여야 아래의 "이기는 쪽"이 뜻을 갖는다).
		orderStep(context, "1 내 팩 켜기", reloads, () -> {
			boolean added = context.computeOnClient(minecraft -> {
				PackRepository repository = minecraft.getResourcePackRepository();
				repository.reload();
				boolean selected = repository.addPack(ORDER_PACK_ID);
				minecraft.options.updateResourcePacks(repository);
				return selected;
			});

			if (!added) {
				throw new AssertionError("1 내 팩 켜기: 테스트용 리소스팩(" + ORDER_PACK_ID + ")을 켤 수 없습니다");
			}

			waitForReload(context);
		}, 1, false, MINE_WINS);

		try (TestDedicatedServerContext server = context.worldBuilder().createServer(serverProperties(packUrl, packSha1, true, 0))) {
			int port = server.computeOnServer(MinecraftServer::getPort);

			// 스위치가 꺼져 있으면 바닐라 그대로다: 서버 팩이 맨 위로 들어와서 이긴다. 서버 팩 항목은 자리가 고정돼 있고, 바로 아래의 내 팩은 그 위로 올릴 수 없다.
			orderStep(context, "1 접속 (스위치 꺼짐)", reloads, () -> join(context, port), 1, false, SERVER_WINS);
			requireMovable(context, "1 접속 (스위치 꺼짐)", false);

			// 2) 스위치를 켜면 서버 팩 항목의 고정이 풀린다. 서버 팩을 내 팩 아래로 옮기고 완료를 누르면, 설정에 저장하는 팩 목록은 그대로인데도 다시 읽고 내 팩이 이긴다.
			context.runOnClient(minecraft -> Modules.FASTPACK.serverOrder.set(true));
			requireMovable(context, "2 스위치 켬", true);
			List<String> savedBefore = context.computeOnClient(minecraft -> List.copyOf(minecraft.options.resourcePacks));
			orderStep(context, "2 서버 팩을 내 팩 아래로 옮기고 완료", reloads, () -> onPackScreen(context, model -> moveServerPack(model, false)), 1, false, MINE_WINS);
			List<String> savedAfter = context.computeOnClient(minecraft -> List.copyOf(minecraft.options.resourcePacks));
			// 완료를 누르면 바닐라가 설정 파일(options.txt)도 바로 쓴다.
			String optionsFile = new String(readFile(context.computeOnClient(minecraft -> minecraft.gameDirectory.toPath().resolve("options.txt"))), StandardCharsets.UTF_8);
			CafeteriaClient.LOGGER.info("PACKTEST 순서 2 설정에 저장하는 팩 목록 | 완료 전={} | 완료 뒤={}", savedBefore, savedAfter);

			if (!savedAfter.equals(savedBefore) || savedAfter.stream().anyMatch(id -> id.startsWith("server/")) || optionsFile.contains("\"server/")) {
				throw new AssertionError("2: 서버 팩 자리만 바꿨는데 설정에 저장하는 팩 목록이 바뀌었거나 서버 팩이 들어갔습니다: " + savedBefore + " → " + savedAfter);
			}

			requireMemory("2 서버 팩을 내 팩 아래로 옮기고 완료", memory, List.of(ORDER_PACK_ID));

			// 3) 나갔다가 같은 서버에 다시 들어온다. 팩을 남겨 두므로 다시 읽지 않고, 순서도 그대로다.
			orderStep(context, "3 나가기 (팩 유지)", reloads, () -> leave(context), 0, false, MINE_WINS);
			orderStep(context, "3 같은 서버 재접속 (팩 유지)", reloads, () -> join(context, port), 0, false, MINE_WINS);

			// 4) "서버 재접속 때 유지"를 끄고 나갔다가 들어온다. 바닐라가 팩을 내렸다가 새 id 로 다시 올린다. 새로 들어온 서버 팩도 기억해 둔 자리로 간다.
			String oldServerPack = serverPackId(context);
			context.runOnClient(minecraft -> Modules.FASTPACK.rejoin.set(false));
			context.waitTicks(5);

			try {
				orderStep(context, "4 팩 유지를 끄고 나가기", reloads, () -> leave(context), 1, true, MINE_WINS);
				orderStep(context, "4 재접속 (새 서버 팩)", reloads, () -> join(context, port), 1, true, MINE_WINS);
			} finally {
				context.runOnClient(minecraft -> Modules.FASTPACK.rejoin.set(true));
			}

			context.waitTicks(5);
			String newServerPack = serverPackId(context);
			CafeteriaClient.LOGGER.info("PACKTEST 순서 4 서버 팩 id | 전={} | 뒤={}", oldServerPack, newServerPack);

			if (oldServerPack == null || newServerPack == null || oldServerPack.equals(newServerPack)) {
				throw new AssertionError("4: 서버 팩이 새 id 로 다시 들어오지 않아서 \"새로 들어온 서버 팩\"을 검사하지 못했습니다: " + oldServerPack + " → " + newServerPack);
			}

			// 5) 아무것도 바꾸지 않고 완료를 누르면 다시 읽지 않고, 기억 파일도 다시 쓰지 않는다.
			byte[] written = readFile(memory);
			long writtenAt = modifiedAt(memory);
			orderStep(context, "5 바꾼 것 없이 완료", reloads, () -> onPackScreen(context, model -> { }), 0, false, MINE_WINS);

			if (!Arrays.equals(written, readFile(memory)) || writtenAt != modifiedAt(memory)) {
				throw new AssertionError("5: 바꾼 것 없이 완료를 눌렀는데 기억 파일을 다시 썼습니다");
			}

			// 5-2) 서버 팩을 다시 맨 위로 올리고 완료: 다시 읽고 서버 팩이 이긴다. "위에 둔 팩이 없다"가 기억된다.
			orderStep(context, "5-2 서버 팩을 맨 위로 올리고 완료", reloads, () -> onPackScreen(context, model -> moveServerPack(model, true)), 1, false, SERVER_WINS);
			requireMemory("5-2 서버 팩을 맨 위로 올리고 완료", memory, List.of());

			// 5-3) 서버 팩을 내린 다음 다른 팩을 켰다가 끄고 완료. 화면은 팩을 켜고 끌 때마다 고른 팩을 저장소에 알리므로, 기억은 완료보다 먼저 바뀐다.
			// 완료 순간에 바뀐 것만 보면 "바뀐 것 없음"이 돼서 다시 읽지 않는다. 한 번은 다시 읽어야 하고 내 팩이 이겨야 한다.
			orderStep(context, "5-3 서버 팩을 내리고 다른 팩을 켰다 끄고 완료", reloads, () -> onPackScreen(context, model -> {
				moveServerPack(model, false);
				packEntry(model.getUnselected(), ORDER_OTHER_PACK_ID).select();
				packEntry(model.getSelected(), ORDER_OTHER_PACK_ID).unselect();
			}), 1, false, MINE_WINS);
			requireMemory("5-3 서버 팩을 내리고 다른 팩을 켰다 끄고 완료", memory, List.of(ORDER_PACK_ID));

			// 6) 서버 팩이 내 팩 아래에 있는 채로 스위치를 끈다. 화면에서 다시 고정된다 (서버 팩 바로 위의 내 팩을 그 아래로 내릴 수 없다).
			context.runOnClient(minecraft -> Modules.FASTPACK.serverOrder.set(false));
			PackRows afterOff = packRows(context, "6 스위치 끔");

			if (afterOff.mine() < 0 || afterOff.server() != afterOff.mine() + 1 || !afterOff.serverFixed() || afterOff.mineCanMoveDown()) {
				throw new AssertionError("6 스위치 끔: 서버 팩이 내 팩 바로 아래에 고정돼 있어야 합니다: " + afterOff);
			}

			// 리소스팩 화면을 열어 그대로 완료를 누른다. 화면은 저장소를 다시 읽기 전의 순서(서버 팩이 아래)를 보여 주고 그 순서를 저장소에 다시 써넣지만,
			// 저장소의 목록에서는 서버 팩이 맨 위로 돌아가 있어야 한다. 리소스는 아직 다시 읽지 않는다 (다음에 다시 읽을 때 반영된다).
			List<List<String>> shown = new java.util.ArrayList<>();
			orderStep(context, "6 스위치 끔: 화면을 열고 그대로 완료", reloads, () -> shown.add(onPackScreen(context, model -> { })), 0, false, MINE_WINS);
			List<String> selected = context.computeOnClient(minecraft -> minecraft.getResourcePackRepository().getSelectedPacks().stream().map(Pack::getId).toList());
			CafeteriaClient.LOGGER.info("PACKTEST 순서 6 스위치 끔: 화면을 열고 그대로 완료 | 화면에 보인 순서(위에서 아래)={} | 저장소의 고른 팩(아래에서 위)={}", shown.get(0), selected);

			if (shown.get(0).indexOf(ORDER_PACK_ID) != 0 || !shown.get(0).get(1).startsWith("server/")) {
				throw new AssertionError("6: 화면이 저장소를 다시 읽기 전의 순서(내 팩 아래에 서버 팩)를 보여 주는 상황이 아니라서 검사할 수 없습니다: " + shown.get(0));
			}

			if (!selected.get(selected.size() - 1).startsWith("server/") || !selected.contains(ORDER_PACK_ID)) {
				throw new AssertionError("6: 스위치를 끄고 완료를 눌렀는데 저장소의 목록에서 서버 팩이 맨 위로 돌아가지 않았습니다: " + selected);
			}

			// 스위치를 꺼도 기억은 남겨 둔다.
			requireMemory("6 스위치 끔: 화면을 열고 그대로 완료", memory, List.of(ORDER_PACK_ID));

			orderStep(context, "6 스위치 끔: 리소스 다시 읽기", reloads, () -> {
				context.runOnClient(minecraft -> minecraft.reloadResourcePacks());
				waitForReload(context);
			}, 1, false, SERVER_WINS);
			requireMovable(context, "6 스위치 끔: 리소스 다시 읽기", false);

			leave(context);
		}

		// 7) 정리: 내 팩을 끄고, 설정을 기본으로 돌리고, 기억 파일과 만든 팩을 지운다.
		boolean removed = context.computeOnClient(minecraft -> {
			PackRepository repository = minecraft.getResourcePackRepository();
			boolean wasSelected = repository.removePack(ORDER_PACK_ID);
			minecraft.options.updateResourcePacks(repository);
			Modules.FASTPACK.resetSettings();
			return wasSelected;
		});
		waitForReload(context);
		List<String> savedAtEnd = context.computeOnClient(minecraft -> List.copyOf(minecraft.options.resourcePacks));

		try {
			Files.deleteIfExists(memory);
			deleteFolder(packFolder.resolve(ORDER_PACK));
			deleteFolder(packFolder.resolve(ORDER_OTHER_PACK));
		} catch (IOException e) {
			throw new AssertionError("서버 팩 순서 검사에 쓴 파일을 지울 수 없습니다", e);
		}

		CafeteriaClient.LOGGER.info("PACKTEST 순서 7 정리 | 내 팩을 껐음={} | 설정에 저장하는 팩 목록={}", removed, savedAtEnd);

		if (!removed || savedAtEnd.contains(ORDER_PACK_ID) || savedAtEnd.contains(ORDER_OTHER_PACK_ID) || savedAtEnd.stream().anyMatch(id -> id.startsWith("server/"))) {
			throw new AssertionError("7 정리: 설정에 저장하는 팩 목록이 처음으로 돌아오지 않았습니다: " + savedAtEnd);
		}
	}

	/** 리소스팩 화면의 "선택된 팩" 목록(위에서 아래)에서 본 서버 팩과 내 팩: 몇 번째 줄인지(없으면 -1)와, 화면이 옮기게 해 주는지. */
	private record PackRows(List<String> ids, int server, int mine, boolean serverFixed, boolean serverCanMoveDown, boolean mineCanMoveUp, boolean mineCanMoveDown) {
	}

	/** 지금 고른 팩으로 리소스팩 화면의 목록을 만들어 보고 기록한다. 화면과 달리 저장소를 다시 읽지 않으므로 아무것도 바꾸지 않는다. */
	private static PackRows packRows(ClientGameTestContext context, String name) {
		PackRows rows = context.computeOnClient(minecraft -> {
			PackSelectionModel model = new PackSelectionModel(entry -> { }, pack -> null, minecraft.getResourcePackRepository(), repository -> { });
			List<PackSelectionModel.Entry> entries = model.getSelected().toList();
			int server = -1;
			int mine = -1;

			for (int i = 0; i < entries.size(); i++) {
				if (server < 0 && entries.get(i).getPackSource() == PackSource.SERVER) {
					server = i;
				} else if (entries.get(i).getId().equals(ORDER_PACK_ID)) {
					mine = i;
				}
			}

			return new PackRows(entries.stream().map(PackSelectionModel.Entry::getId).toList(), server, mine,
				server >= 0 && entries.get(server).isFixedPosition(), server >= 0 && entries.get(server).canMoveDown(),
				mine >= 0 && entries.get(mine).canMoveUp(), mine >= 0 && entries.get(mine).canMoveDown());
		});
		CafeteriaClient.LOGGER.info("PACKTEST 순서 {} | 화면의 선택된 팩(위에서 아래)={} | 서버 팩 자리 고정={} | 서버 팩을 내릴 수 있음={} | 내 팩을 올릴 수 있음={} | 내 팩을 내릴 수 있음={}",
			name, rows.ids(), rows.serverFixed(), rows.serverCanMoveDown(), rows.mineCanMoveUp(), rows.mineCanMoveDown());
		return rows;
	}

	/**
	 * 서버 팩이 맨 위에, 내 팩이 그 바로 아래에 있을 때 스위치가 실제로 바꾸는 두 값을 단정한다:
	 * 서버 팩 항목의 자리 고정(풀려야 마우스로 옮길 수 있다)과, 바로 아래 내 팩을 그 위로 올릴 수 있는지.
	 * 서버 팩 항목을 "내릴 수 있음"은 바닐라에서도 참이라서 (바로 아래 항목이 고정인지만 본다. 키보드로는 바닐라에서도 내려간다) 기록만 한다.
	 */
	private static void requireMovable(ClientGameTestContext context, String name, boolean movable) {
		PackRows rows = packRows(context, name);

		if (rows.server() < 0 || rows.mine() != rows.server() + 1) {
			throw new AssertionError(name + ": 서버 팩 바로 아래에 내 팩이 있는 상황이 아니라서 검사할 수 없습니다: " + rows);
		}

		if (rows.serverFixed() == movable || rows.mineCanMoveUp() != movable) {
			throw new AssertionError(name + ": 서버 팩을 옮길 수 있는지가 기대와 다릅니다 (기대 " + (movable ? "옮길 수 있음" : "고정") + "): " + rows);
		}
	}

	/** 기억 파일이 있고 그 내용이 기대와 같은지를 기록하고 단정한다. */
	private static void requireMemory(String name, Path memory, List<String> expected) {
		boolean exists = Files.isRegularFile(memory);
		List<String> remembered = ServerPackOrder.load(memory.getParent());
		CafeteriaClient.LOGGER.info("PACKTEST 순서 {} | 기억 파일 있음={} | 서버 팩보다 위에 둔 팩={} | 기대: {}", name, exists, remembered, expected);

		if (!exists || !remembered.equals(expected)) {
			throw new AssertionError(name + ": 기억 파일(config/" + ORDER_FILE + ")이 기대와 다릅니다 (기대 " + expected + ", 실제 " + (exists ? remembered.toString() : "파일 없음") + ")");
		}
	}

	private static byte[] readFile(Path file) {
		try {
			return Files.readAllBytes(file);
		} catch (IOException e) {
			throw new AssertionError("파일을 읽을 수 없습니다: " + file, e);
		}
	}

	private static long modifiedAt(Path file) {
		try {
			return Files.getLastModifiedTime(file).toMillis();
		} catch (IOException e) {
			throw new AssertionError("파일을 읽을 수 없습니다: " + file, e);
		}
	}

	/** 지금 고른 팩 가운데 서버 팩의 id. 없으면 null. */
	private static String serverPackId(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> minecraft.getResourcePackRepository().getSelectedPacks().stream()
			.filter(pack -> pack.getPackSource() == PackSource.SERVER).map(Pack::getId).findFirst().orElse(null));
	}

	/**
	 * 리소스팩 화면에서 하는 일을 화면 없이 한다: 화면처럼 모델을 만들고(지금 고른 팩을 복사한 다음 저장소를 다시 읽는다), changes 로 목록을 바꾸고, 완료를 누른다.
	 * 완료 처리는 바닐라의 설정 화면이 넘기는 것과 같다 (고른 팩을 설정에 적용). 리소스를 다시 읽기 시작했으면 끝날 때까지 기다린다.
	 * 돌려주는 값은 완료를 누르는 순간 화면에 보이는 선택된 팩의 id (위에서 아래).
	 */
	private static List<String> onPackScreen(ClientGameTestContext context, Consumer<PackSelectionModel> changes) {
		List<String> shown = context.computeOnClient(minecraft -> {
			PackSelectionModel model = new PackSelectionModel(entry -> { }, pack -> null, minecraft.getResourcePackRepository(), minecraft.options::updateResourcePacks);
			model.findNewPacks();
			changes.accept(model);
			List<String> rows = model.getSelected().map(PackSelectionModel.Entry::getId).toList();
			model.commit();
			return rows;
		});
		waitForReload(context);
		return shown;
	}

	/** 화면의 선택된 팩 목록에서 서버 팩을 한 칸 올리거나 내린다. 화면이 허락하지 않으면 실패한다. */
	private static void moveServerPack(PackSelectionModel model, boolean up) {
		PackSelectionModel.Entry server = model.getSelected().filter(entry -> entry.getPackSource() == PackSource.SERVER).findFirst()
			.orElseThrow(() -> new AssertionError("리소스팩 화면의 선택된 팩에 서버 팩이 없습니다"));

		if (up ? !server.canMoveUp() : !server.canMoveDown()) {
			throw new AssertionError("리소스팩 화면에서 서버 팩을 " + (up ? "올릴" : "내릴") + " 수 없습니다");
		}

		if (up) {
			server.moveUp();
		} else {
			server.moveDown();
		}
	}

	private static PackSelectionModel.Entry packEntry(Stream<PackSelectionModel.Entry> entries, String id) {
		return entries.filter(entry -> entry.getId().equals(id)).findFirst()
			.orElseThrow(() -> new AssertionError("리소스팩 화면에 그 팩이 없습니다: " + id));
	}

	/**
	 * 서버 팩 순서 검사의 한 단계: 실행한 뒤 이기는 쪽(서버 팩과 내 팩이 함께 바꾸는 번역이 어느 쪽 글로 보이는지)과 그 단계에서 리소스를 다시 읽은 횟수를 기록하고 단정한다.
	 * orMore 가 true 면 expectedReloads 번 이상이면 된다.
	 */
	private static void orderStep(ClientGameTestContext context, String name, AtomicInteger reloads, Runnable action, int expectedReloads, boolean orMore, String expectedWinner) {
		int before = reloads.get();
		action.run();
		int reloaded = reloads.get() - before;
		String shown = context.computeOnClient(minecraft -> I18n.get(MARKER_KEY));
		String winner = MARKER_VALUE.equals(shown) ? SERVER_WINS : ORDER_MARKER_VALUE.equals(shown) ? MINE_WINS : "어느 쪽도 아님 (" + shown + ")";
		CafeteriaClient.LOGGER.info("PACKTEST 순서 {} | 이기는 쪽={} | 이 단계에서 다시 읽은 횟수={} | 기대: {}, 다시 읽기 {}번{}",
			name, winner, reloaded, expectedWinner, expectedReloads, orMore ? " 이상" : "");

		if (orMore ? reloaded < expectedReloads : reloaded != expectedReloads) {
			throw new AssertionError(name + ": 리소스를 다시 읽은 횟수가 기대와 다릅니다 (기대 " + expectedReloads + "번" + (orMore ? " 이상" : "") + ", 실제 " + reloaded + "번)");
		}

		if (!winner.equals(expectedWinner)) {
			throw new AssertionError(name + ": 이기는 쪽이 기대와 다릅니다 (기대 " + expectedWinner + ", 실제 " + winner + ", 이 단계에서 리소스를 다시 읽은 횟수 " + reloaded + "번)");
		}
	}

	/** 리소스 다시 읽기가 시작됐으면 끝날 때까지 기다린다. */
	private static void waitForReload(ClientGameTestContext context) {
		context.waitTicks(20);
		context.waitFor(minecraft -> minecraft.gui.overlay() == null, TIMEOUT_TICKS);
		context.waitTicks(5);
	}

	/** 폴더로 된 리소스팩을 만든다. withMarker 면 서버 팩과 같은 번역을 다른 글로 바꿔 놓는다. */
	private static void writePack(Path folder, boolean withMarker) throws IOException {
		Files.createDirectories(folder);
		Files.writeString(folder.resolve("pack.mcmeta"), "{\"pack\":{\"pack_format\":46,\"description\":\"Cafeteria order test\"}}", StandardCharsets.UTF_8);

		if (withMarker) {
			Path lang = folder.resolve("assets").resolve("minecraft").resolve("lang");
			Files.createDirectories(lang);
			Files.writeString(lang.resolve("en_us.json"), "{\"" + MARKER_KEY + "\":\"" + ORDER_MARKER_VALUE + "\"}", StandardCharsets.UTF_8);
		}
	}

	private static void deleteFolder(Path folder) throws IOException {
		if (!Files.exists(folder)) {
			return;
		}

		try (Stream<Path> files = Files.walk(folder)) {
			for (Path file : files.sorted(Comparator.reverseOrder()).toList()) {
				Files.delete(file);
			}
		}
	}

	/**
	 * 테스트 서버의 설정. 포트를 시스템 속성으로 줬으면 거기에 portOffset 을 더한 포트를 쓴다 (0 이면 같은 서버, 1 이면 다른 서버).
	 * required 가 true 면 팩을 받지 않는 접속을 서버가 끊는다. packUrl 이 null 이면 리소스팩 설정을 넣지 않는다.
	 */
	private static Properties serverProperties(String packUrl, String packSha1, boolean required, int portOffset) {
		Properties properties = new Properties();

		// packUrl 이 null 이면 리소스팩을 보내지 않는 서버다.
		if (packUrl != null) {
			properties.setProperty("resource-pack", packUrl);
			properties.setProperty("resource-pack-sha1", packSha1);
			properties.setProperty("resource-pack-id", PACK_ID);
			properties.setProperty("require-resource-pack", String.valueOf(required));
		}

		if (System.getProperty(PORT_PROPERTY) != null) {
			properties.setProperty("server-port", String.valueOf(Integer.parseInt(System.getProperty(PORT_PROPERTY)) + portOffset));
		}

		return properties;
	}

	/**
	 * 거절: 팩을 남겨 둔 서버의 리소스팩을 사용자가 받지 않기로 하면, 남겨 둔 팩도 내려가고 기록도 지워져야 한다 (바닐라라면 팩이 없는 상태다).
	 * 서버 목록에서 "사용 안 함"으로 해 둔 경우와, 받겠느냐는 물음에 "아니요"를 고른 경우를 따로 본다. 어느 쪽이든 다시 허용하면 팩이 새로 올라가고 기록도 다시 생긴다.
	 * 팩이 필수인 서버는 거절하면 들어갈 수 없으므로, 같은 주소에 팩이 필수가 아닌 서버를 띄워서 본다.
	 * 그보다 먼저, 월드에 들어와 있는 동안 서버가 필수 팩을 보내서 물음에서 "연결 끊기"를 고르는 경우를 본다 (requiredPackDeclinedInWorld).
	 */
	private static void declinedPacks(ClientGameTestContext context, String packUrl, String packSha1, AtomicInteger reloads) {
		requiredPackDeclinedInWorld(context, packUrl, packSha1, reloads);

		try (TestDedicatedServerContext server = context.worldBuilder().createServer(serverProperties(packUrl, packSha1, false, 0))) {
			int port = server.computeOnServer(MinecraftServer::getPort);

			// 위에서 내려간 팩을 다시 올려서, 아래 단계들이 지금까지처럼 팩을 남겨 둔 상태에서 시작하게 한다.
			visit(context, port, "거절(필수 팩 끊기) 뒤 다시 허용", reloads, Expected.exactly(1, true), Expected.exactly(0, true));
			requireRecord("거절(필수 팩 끊기) 뒤 다시 허용", true);

			// 남겨 둔 팩을 내리느라 한 번 다시 읽는다. 서버가 보내는 팩은 받지 않으므로 그 뒤로는 다시 읽지 않는다.
			step(context, "거절(사용 안 함): 접속", reloads, () -> join(context, port, ServerData.ServerPackStatus.DISABLED), Expected.exactly(1, false));
			requireRecord("거절(사용 안 함): 접속", false);
			step(context, "거절(사용 안 함): 나가기", reloads, () -> leave(context), Expected.exactly(0, false));
			visit(context, port, "거절(사용 안 함) 뒤 다시 허용", reloads, Expected.exactly(1, true), Expected.exactly(0, true));
			requireRecord("거절(사용 안 함) 뒤 다시 허용", true);

			step(context, "거절(물음에 아니요): 접속", reloads, () -> join(context, port, ServerData.ServerPackStatus.PROMPT), Expected.exactly(1, false));
			requireRecord("거절(물음에 아니요): 접속", false);
			step(context, "거절(물음에 아니요): 나가기", reloads, () -> leave(context), Expected.exactly(0, false));
			visit(context, port, "거절(물음에 아니요) 뒤 다시 허용", reloads, Expected.exactly(1, true), Expected.exactly(0, true));
			requireRecord("거절(물음에 아니요) 뒤 다시 허용", true);
		}

		optionalPackDeclinedInWorld(context, packUrl, packSha1, reloads);

		// 위에서 내려간 팩을 다시 올려서, 다음 단계들이 지금까지처럼 팩을 남겨 둔 상태에서 시작하게 한다.
		try (TestDedicatedServerContext server = context.worldBuilder().createServer(serverProperties(packUrl, packSha1, true, 0))) {
			int port = server.computeOnServer(MinecraftServer::getPort);
			visit(context, port, "거절(월드에서 아니요) 뒤 다시 허용", reloads, Expected.exactly(1, true), Expected.exactly(0, true));
			requireRecord("거절(월드에서 아니요) 뒤 다시 허용", true);
		}
	}

	/**
	 * 필수 팩 끊기: 팩을 남겨 둔 서버에 들어와 있는데 서버가 필수 팩을 보내고(플러그인이 접속 뒤에 보내는 경우), 사용자가 물음에서 "연결 끊기"를 고른다.
	 * 바닐라는 거절을 처리한 바로 다음에 접속을 끊고, 다음 틱이 그것을 처리하면서 게임 스레드에 밀려 있던 작업을 모두 버린다.
	 * 남겨 둔 팩을 내리는 다시 읽기를 거절한 그 자리에서 시작하면 그 작업들이 같이 버려져서 로딩 화면이 끝나지 않을 수 있다.
	 * 그래서 그 자리에서는 시작하지 않고(declineRequiredPack 이 단정한다), 접속 끊김 처리가 끝난 틱의 끝에서 한 번 다시 읽어야 한다.
	 * 리소스팩을 보내지 않는 서버를 같은 주소에 띄워서 남겨 둔 팩이 그대로인 채로 월드에 들어간 다음, 서버 쪽에서 팩을 보낸다
	 * (서버 설정에 적은 팩은 월드에 들어가기 전에 오는데, 그때의 접속 끊김 처리는 작업을 버리지 않는다).
	 */
	private static void requiredPackDeclinedInWorld(ClientGameTestContext context, String packUrl, String packSha1, AtomicInteger reloads) {
		try (TestDedicatedServerContext server = context.worldBuilder().createServer(serverProperties(null, null, false, 0))) {
			int port = server.computeOnServer(MinecraftServer::getPort);

			// 서버가 팩을 보내지 않으므로 물음 없이 들어가고, 남겨 둔 팩도 그대로다.
			step(context, "거절(필수 팩 끊기): 접속", reloads, () -> {
				startJoining(context, port, ServerData.ServerPackStatus.PROMPT);
				waitUntilJoined(context);
			}, Expected.exactly(0, true));
			requireRecord("거절(필수 팩 끊기): 접속", true);
			// 남겨 둔 팩을 내리느라 한 번 다시 읽는다. 기록도 지워져서 게임을 다시 켜도 그 팩이 돌아오지 않는다.
			step(context, "거절(필수 팩 끊기): 끊기", reloads, () -> declineRequiredPack(context, server, packUrl, packSha1), Expected.exactly(1, false));
			requireRecord("거절(필수 팩 끊기): 끊기", false);
			context.setScreen(TitleScreen::new);
		}
	}

	/**
	 * 월드에서 아니요: 팩을 남겨 둔 서버에 들어와 있는데 서버가 필수가 아닌 팩을 보내고, 사용자가 물음에서 "아니요"를 고른다.
	 * 서버(플러그인)가 거절한 사람을 조금 뒤에 내보낼 수 있으므로, 남겨 둔 팩을 내리는 다시 읽기는 바로 시작하지 않고 잠깐(2초) 기다린 다음 한 번 한다.
	 * 기다리는 동안 다시 읽지 않는 것과, 그 뒤에 정확히 한 번 다시 읽고 기록이 지워지는 것을 본다.
	 */
	private static void optionalPackDeclinedInWorld(ClientGameTestContext context, String packUrl, String packSha1, AtomicInteger reloads) {
		String name = "거절(월드에서 아니요): 아니요";

		try (TestDedicatedServerContext server = context.worldBuilder().createServer(serverProperties(null, null, false, 0))) {
			int port = server.computeOnServer(MinecraftServer::getPort);

			step(context, "거절(월드에서 아니요): 접속", reloads, () -> {
				startJoining(context, port, ServerData.ServerPackStatus.PROMPT);
				waitUntilJoined(context);
			}, Expected.exactly(0, true));
			requireRecord("거절(월드에서 아니요): 접속", true);
			step(context, name, reloads, () -> {
				server.runOnServer(minecraftServer -> minecraftServer.getPlayerList().getPlayers().forEach(player -> player.connection.send(
					new ClientboundResourcePackPushPacket(UUID.fromString(PACK_ID), packUrl, packSha1, false, Optional.empty()))));
				waitOrFail(context, name, "서버 리소스팩을 받겠느냐는 물음", minecraft -> minecraft.gui.screen() instanceof ConfirmScreen);
				context.clickScreenButton("gui.no");
				int before = reloads.get();

				// 처음 1초는 다시 읽지 않아야 한다 (기다리는 시간은 2초).
				for (int i = 0; i < 20; i++) {
					context.waitTick();

					if (reloads.get() != before || context.computeOnClient(minecraft -> minecraft.gui.overlay() != null)) {
						throw new AssertionError(name + ": 월드에 들어와 있는 채로 거절했는데 기다리지 않고 리소스를 다시 읽기 시작했습니다 (" + (i + 1) + "틱 뒤)");
					}
				}

				waitOrFail(context, name, "미뤄 둔 리소스 다시 읽기의 시작", minecraft -> minecraft.gui.overlay() != null);
				waitOrFail(context, name, "리소스 다시 읽기의 끝 (로딩 화면이 걷힘)", minecraft -> minecraft.gui.overlay() == null);
				context.waitTicks(20);
			}, Expected.exactly(1, false));
			requireRecord(name, false);
			step(context, "거절(월드에서 아니요): 나가기", reloads, () -> leave(context), Expected.exactly(0, false));
		}
	}

	/** 서버가 필수 팩을 보내게 하고, 받겠느냐는 물음에서 "연결 끊기"를 누른 다음, 접속이 끊기고 리소스 다시 읽기가 끝날 때까지 기다린다. */
	private static void declineRequiredPack(ClientGameTestContext context, TestDedicatedServerContext server, String packUrl, String packSha1) {
		String name = "거절(필수 팩 끊기): 끊기";
		server.runOnServer(minecraftServer -> minecraftServer.getPlayerList().getPlayers().forEach(player -> player.connection.send(
			new ClientboundResourcePackPushPacket(UUID.fromString(PACK_ID), packUrl, packSha1, true, Optional.empty()))));
		waitOrFail(context, name, "서버 리소스팩을 받겠느냐는 물음", minecraft -> minecraft.gui.screen() instanceof ConfirmScreen);
		context.clickScreenButton("menu.disconnect");

		// 실제 게임에서 클릭은 프레임 끝의 입력 처리에서 일어나고, 다음 프레임이 밀려 있는 작업을 다 돌린 다음에 틱이 온다.
		// 테스트의 작업은 그 사이(밀린 작업을 돌린 뒤, 틱 바로 앞)에 끼어들기 때문에, 클릭 뒤에 밀린 작업을 직접 돌려서 같은 순서로 만든다.
		// 그러지 않으면 바닐라가 클릭에서 예약한 서버 팩 관리 작업이 틱의 접속 끊김 처리에 버려지고, 그 뒤로는 서버 팩을 받지 못한다 (실제 게임에는 없는 순서다).
		boolean reloadedAtOnce = context.computeOnClient(minecraft -> {
			if (minecraft.gui.overlay() != null) {
				return true;
			}

			minecraft.managedBlock(() -> minecraft.getPendingTasksCount() == 0);
			return false;
		});

		if (reloadedAtOnce) {
			throw new AssertionError(name + ": \"연결 끊기\"를 누른 그 자리에서 리소스를 다시 읽기 시작했습니다. 바로 뒤의 접속 끊김 처리가 다시 읽기의 작업을 버릴 수 있습니다");
		}

		waitOrFail(context, name, "접속 끊김 화면", minecraft -> minecraft.gui.screen() instanceof DisconnectedScreen && minecraft.level == null);
		context.waitTicks(5);
		waitOrFail(context, name, "리소스 다시 읽기의 끝 (로딩 화면이 걷힘)", minecraft -> minecraft.gui.overlay() == null);
		context.waitTicks(20);
	}

	/**
	 * 조건이 맞을 때까지 기다린다. 시간 안에 맞지 않으면 어느 단계에서 무엇을 기다리다 멈췄는지를 로그에 남기고 실패한다.
	 * 리소스 다시 읽기가 끝나지 못하는 종류의 문제는 기다리다 멈춘 모습으로 나타나므로, 로그만 보고도 어디였는지 알 수 있어야 한다.
	 */
	private static void waitOrFail(ClientGameTestContext context, String name, String waitingFor, Predicate<Minecraft> condition) {
		try {
			context.waitFor(condition, STUCK_TIMEOUT_TICKS);
		} catch (AssertionError e) {
			CafeteriaClient.LOGGER.error("PACKTEST 실패: {} | 기다린 것: {} | {}틱 안에 오지 않았습니다", name, waitingFor, STUCK_TIMEOUT_TICKS);
			throw new AssertionError(name + ": 기다린 것(" + waitingFor + ")이 " + STUCK_TIMEOUT_TICKS + "틱 안에 오지 않았습니다", e);
		}
	}

	/**
	 * 리소스팩이 든 싱글 월드(월드 폴더의 resourcepacks/resources.zip)를 서버 팩을 남겨 둔 채로 연다.
	 * 바닐라는 월드를 열기 전에 월드의 팩을 올리느라 리소스를 한 번 다시 읽는다. 남겨 둔 서버 팩은 그 한 번에 같이 내려가야 한다.
	 * 남겨 둔 팩을 내리느라 따로 다시 읽기 시작하면 바닐라의 다시 읽기가 그 뒤로 밀리고, 밀린 다시 읽기는 월드를 여는 동안에 시작되면 끝나지 못해서 게임이 멈춘다
	 * (멈추지 않더라도 두 번 다시 읽는다). 그래서 월드에 들어가기까지 다시 읽은 횟수가 정확히 한 번인지를 본다.
	 * 끝나면 월드에 넣은 팩을 지운다.
	 */
	private static void worldWithBundledPack(ClientGameTestContext context, TestWorldSave save, String packUrl, String packSha1, AtomicInteger reloads) {
		// 26.3 은 월드의 팩을 월드 폴더 안 resourcepacks/resources.zip 에서 읽는다 (1.21.4 는 월드 폴더의 resources.zip). 바닐라가 읽는 자리를 그대로 쓴다.
		Path worldPack = save.getSaveDirectory().resolve(LevelResource.MAP_RESOURCE_FILE.id());

		try {
			writeWorldPack(worldPack);
		} catch (IOException e) {
			throw new AssertionError("월드에 넣을 리소스팩을 만들 수 없습니다: " + worldPack, e);
		}

		try {
			// 앞 단계의 싱글 월드가 남겨 둔 팩을 정리했으므로, 서버에 한 번 드나들어 다시 남겨 둔다.
			try (TestDedicatedServerContext server = context.worldBuilder().createServer(serverProperties(packUrl, packSha1, true, 0))) {
				int port = server.computeOnServer(MinecraftServer::getPort);

				visit(context, port, "월드 팩: 서버 팩 남기기", reloads, Expected.exactly(1, true), Expected.exactly(0, true));
				requireRecord("월드 팩: 서버 팩 남기기", true);
			}

			int before = reloads.get();
			long started = System.nanoTime();
			TestSingleplayerContext world = openWorld(context, save, "월드 팩: 진입");
			waitOrFail(context, "월드 팩: 진입", "리소스 다시 읽기의 끝 (로딩 화면이 걷힘)", minecraft -> minecraft.gui.overlay() == null);
			context.waitTicks(20);
			// 뒤로 밀린 다시 읽기가 있었다면 월드에 들어온 뒤에 시작한다. 그것까지 세도록 한 번 더 기다린다.
			waitOrFail(context, "월드 팩: 진입", "밀려 있던 리소스 다시 읽기의 끝", minecraft -> minecraft.gui.overlay() == null);
			context.waitTicks(5);
			finishStep(context, "월드 팩: 진입", reloads, before, started, Expected.exactly(1, false));
			requireWorldPack(context, "월드 팩: 진입", true);
			requireRecord("월드 팩: 진입", false);

			// 월드에서 나오면 바닐라가 월드의 팩을 내리느라 한 번 다시 읽는다. 어느 서버의 것도 아닌 팩이라 남겨 두지 않는다.
			before = reloads.get();
			started = System.nanoTime();
			world.close();
			context.waitTicks(5);
			waitOrFail(context, "월드 팩: 나가기", "리소스 다시 읽기의 끝 (로딩 화면이 걷힘)", minecraft -> minecraft.gui.overlay() == null);
			context.waitTicks(20);
			finishStep(context, "월드 팩: 나가기", reloads, before, started, Expected.exactly(1, false));
			requireWorldPack(context, "월드 팩: 나가기", false);
		} finally {
			try {
				Files.deleteIfExists(worldPack);
			} catch (IOException ignored) {
			}
		}
	}

	/**
	 * 저장해 둔 월드를 연다. 열리지 않으면 무엇이 멈췄는지를 로그에 남기고 프로세스를 끝낸다.
	 * 게임 스레드가 월드를 여는 반복문 안에 멈춰 있으면 테스트가 실패해도 게임이 꺼지지 않아서, 그대로 두면 작업이 제한 시간까지 매달려 있게 된다.
	 */
	private static TestSingleplayerContext openWorld(ClientGameTestContext context, TestWorldSave save, String name) {
		try {
			return save.open();
		} catch (AssertionError e) {
			CafeteriaClient.LOGGER.error("PACKTEST 실패: {} | 월드가 시간 안에 열리지 않았습니다. 게임이 월드를 여는 도중에 멈춘 것으로 보고 프로세스를 끝냅니다", name, e);
			System.out.flush();
			System.err.flush();
			Runtime.getRuntime().halt(1);
			throw e;
		}
	}

	/** 월드 폴더에 넣을 작은 리소스팩(zip)을 만든다. 서버 팩과 같은 번역을 다른 글로 바꿔 놓아서, 적용돼 있는지를 그 글로 가려낸다. */
	private static void writeWorldPack(Path file) throws IOException {
		Files.createDirectories(file.getParent());

		try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(file))) {
			zip.putNextEntry(new ZipEntry("pack.mcmeta"));
			zip.write("{\"pack\":{\"pack_format\":46,\"description\":\"Cafeteria world pack test\"}}".getBytes(StandardCharsets.UTF_8));
			zip.closeEntry();
			zip.putNextEntry(new ZipEntry("assets/minecraft/lang/en_us.json"));
			zip.write(("{\"" + MARKER_KEY + "\":\"" + WORLD_MARKER_VALUE + "\"}").getBytes(StandardCharsets.UTF_8));
			zip.closeEntry();
		}
	}

	/** 월드에 든 팩이 적용돼 있는지를 기록하고 단정한다. finishStep 이 보는 것은 서버 팩이다. */
	private static void requireWorldPack(ClientGameTestContext context, String name, boolean expected) {
		boolean applied = context.computeOnClient(minecraft -> WORLD_MARKER_VALUE.equals(I18n.get(MARKER_KEY)));
		CafeteriaClient.LOGGER.info("PACKTEST {} | 월드 팩 적용됨={} | 기대: {}", name, applied, expected ? "적용됨" : "적용 안 됨");

		if (applied != expected) {
			throw new AssertionError(name + ": 월드에 든 리소스팩의 적용 여부가 기대와 다릅니다 (기대 " + (expected ? "적용됨" : "적용 안 됨") + ", 실제 " + (applied ? "적용됨" : "적용 안 됨") + ")");
		}
	}

	/**
	 * 같은 서버(같은 주소, 같은 팩 id)가 다른 팩을 보내는 경우. 그 팩의 주소를 시스템 속성으로 준 것만 한다.
	 * <ul>
	 *   <li>내용이 바뀐 팩: 남겨 둔 예전 팩 대신 새 팩이 올라가야 한다.</li>
	 *   <li>깨진 팩: 바닐라는 그 요청을 버리고 팩 없이 다시 읽는다. 올라간 적 없는 그 팩을 다음 접속에서 "이미 적용돼 있다"며 건너뛰면 안 되고, 기록에 남겨도 안 된다.</li>
	 * </ul>
	 * 끝나면 처음 팩을 보내는 서버에 한 번 드나들어 처음 팩을 남겨 둔 상태로 돌아온다 (다음 단계와 다음 실행이 그 상태에서 이어진다).
	 */
	private static void otherPacksFromSameServer(ClientGameTestContext context, String packUrl, String packSha1, AtomicInteger reloads) {
		String changedUrl = System.getProperty(CHANGED_URL_PROPERTY);
		String brokenUrl = System.getProperty(BROKEN_URL_PROPERTY);

		if (changedUrl == null && brokenUrl == null) {
			return;
		}

		if (changedUrl != null) {
			try (TestDedicatedServerContext server = context.worldBuilder().createServer(serverProperties(changedUrl, System.getProperty(CHANGED_SHA1_PROPERTY, ""), true, 0))) {
				int port = server.computeOnServer(MinecraftServer::getPort);

				step(context, "바뀐 팩: 접속", reloads, () -> join(context, port), Expected.atLeast(1, false));
				requireChangedPack(context, "바뀐 팩: 접속", true);
				step(context, "바뀐 팩: 나가기", reloads, () -> leave(context), Expected.exactly(0, false));
				requireChangedPack(context, "바뀐 팩: 나가기", true);
			}
		}

		if (brokenUrl != null) {
			try (TestDedicatedServerContext server = context.worldBuilder().createServer(serverProperties(brokenUrl, System.getProperty(BROKEN_SHA1_PROPERTY, ""), true, 0))) {
				int port = server.computeOnServer(MinecraftServer::getPort);

				// 바닐라가 깨진 팩의 요청을 버리고 팩 없이 다시 읽는다. 남겨 둔 팩도 이때 내려간다.
				step(context, "깨진 팩 1번째: 접속", reloads, () -> join(context, port), Expected.exactly(1, false));
				requireChangedPack(context, "깨진 팩 1번째: 접속", false);
				requireRecord("깨진 팩 1번째: 접속", false);
				step(context, "깨진 팩 1번째: 나가기", reloads, () -> leave(context), Expected.exactly(0, false));
				// 다시 들어가면 바닐라는 또 올려 보려고 한 번 다시 읽는다. 0번이면 올라간 적 없는 팩을 "이미 적용돼 있다"며 건너뛴 것이다.
				step(context, "깨진 팩 2번째: 접속", reloads, () -> join(context, port), Expected.exactly(1, false));
				requireRecord("깨진 팩 2번째: 접속", false);
				step(context, "깨진 팩 2번째: 나가기", reloads, () -> leave(context), Expected.exactly(0, false));
			}
		}

		try (TestDedicatedServerContext server = context.worldBuilder().createServer(serverProperties(packUrl, packSha1, true, 0))) {
			int port = server.computeOnServer(MinecraftServer::getPort);

			visit(context, port, "처음 팩으로 돌아옴", reloads, Expected.exactly(1, true), Expected.exactly(0, true));
			requireRecord("처음 팩으로 돌아옴", true);
		}
	}

	/** 내용이 바뀐 팩이 적용돼 있는지를 기록하고 단정한다. finishStep 이 보는 것은 처음 팩이다. */
	private static void requireChangedPack(ClientGameTestContext context, String name, boolean expected) {
		boolean applied = context.computeOnClient(minecraft -> CHANGED_MARKER_VALUE.equals(I18n.get(MARKER_KEY)));
		CafeteriaClient.LOGGER.info("PACKTEST {} | 바뀐 팩 적용됨={} | 기대: {}", name, applied, expected ? "적용됨" : "적용 안 됨");

		if (applied != expected) {
			throw new AssertionError(name + ": 내용이 바뀐 서버 리소스팩의 적용 여부가 기대와 다릅니다 (기대 " + (expected ? "적용됨" : "적용 안 됨") + ", 실제 " + (applied ? "적용됨" : "적용 안 됨") + ")");
		}
	}

	/**
	 * "마지막 서버 팩" 기록 파일이 있는지를 기록하고 단정한다. 기록은 "게임을 다시 켜도 유지"가 동작할 때만 쓰이므로 그때만 본다.
	 * 기록이 남아 있으면 다음에 게임을 켤 때 그 팩이 미리 불려 온다.
	 */
	private static void requireRecord(String name, boolean expected) {
		if (!FastPack.restart()) {
			return;
		}

		boolean exists = Files.exists(FabricLoader.getInstance().getConfigDir().resolve("fastpack-lastpack.properties"));
		CafeteriaClient.LOGGER.info("PACKTEST {} | 마지막 서버 팩 기록 있음={} | 기대: {}", name, exists, expected ? "있음" : "없음");

		if (exists != expected) {
			throw new AssertionError(name + ": 마지막 서버 팩 기록 파일(config/fastpack-lastpack.properties)이 기대와 다릅니다 (기대 " + (expected ? "있음" : "없음") + ", 실제 " + (exists ? "있음" : "없음") + ")");
		}
	}

	/** 적어 둔 "적용에 걸린 시간"이 방금 끝난 다시 읽기(그 팩을 올린 것)에 걸린 시간인지. 게임을 켤 때 이 값을 보고 미리 불러올지 정한다. */
	private static void requireRecordedSeconds(String name) {
		if (!FastPack.restart()) {
			return;
		}

		String recorded = new String(readFile(FabricLoader.getInstance().getConfigDir().resolve("cafeteria-fastpack-seconds")), StandardCharsets.UTF_8);
		String last = String.format(Locale.ROOT, "%.1f", PackLoading.lastSeconds());
		CafeteriaClient.LOGGER.info("PACKTEST {} | 적어 둔 적용 시간={}초 | 기대: {}초", name, recorded, last);

		if (!recorded.equals(last)) {
			throw new AssertionError(name + ": 적어 둔 적용 시간이 그 팩을 올리는 데 걸린 시간이 아닙니다 (기대 " + last + "초, 실제 " + recorded + "초)");
		}
	}

	/**
	 * 타이틀 화면에서 리소스팩 화면을 열어 아무것도 바꾸지 않고 완료를 누른다.
	 * 그 전에 바닐라라면 리소스를 다시 읽을 상황(설정에 저장해 둔 팩 목록과 선택된 팩 목록이 다름)을 만들어 둔다. 그래야 다시 읽지 않은 것이 FastPack 덕분임을 알 수 있다.
	 */
	private static void doneWithoutChanges(ClientGameTestContext context) {
		context.runOnClient(minecraft -> minecraft.options.resourcePacks.add(MISSING_PACK));
		FastPackTests.openPackScreen(context);
		List<List<String>> compared = PairFastPackTests.packListsVanillaCompares(context);

		if (compared.get(0).equals(compared.get(1))) {
			throw new AssertionError("변경 없는 완료: 바닐라가 리소스를 다시 읽을 상황이 아니라서 검사할 수 없습니다: " + compared);
		}

		// 월드 밖에서는 화면을 닫으면 타이틀 화면으로 돌아간다.
		FastPackTests.clickDoneOnPackScreen(context);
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

	/** 바닐라에 맡긴 서버 팩의 적용이 아직 끝나지 않았는지. */
	private static boolean packRequested(Minecraft minecraft) {
		try {
			for (Field field : DownloadedPackSource.class.getDeclaredFields()) {
				if (field.getType() == PackReloadConfig.Callbacks.class) {
					field.setAccessible(true);
					return field.get(minecraft.getDownloadedPackSource()) != null;
				}
			}
		} catch (IllegalAccessException e) {
			throw new AssertionError(e);
		}

		throw new AssertionError("DownloadedPackSource 에 맡겨진 적용이 들어가는 필드가 없습니다");
	}

	/** 서버 리소스팩을 묻지 않고 받도록 설정한 서버 항목으로 접속하고, 월드에 들어갈 때까지 기다린다. */
	private static void join(ClientGameTestContext context, int port) {
		join(context, port, ServerData.ServerPackStatus.ENABLED);
	}

	/**
	 * 서버 항목의 "서버 리소스팩" 설정을 status 로 두고 접속해서, 월드에 들어갈 때까지 기다린다.
	 * PROMPT 면 서버가 팩을 보낼 때 받겠느냐는 물음이 뜬다. 거기서 "아니요"를 고른다.
	 */
	private static void join(ClientGameTestContext context, int port, ServerData.ServerPackStatus status) {
		startJoining(context, port, status);

		if (status == ServerData.ServerPackStatus.PROMPT) {
			context.waitFor(minecraft -> minecraft.gui.screen() instanceof ConfirmScreen, TIMEOUT_TICKS);
			boolean reloading = context.computeOnClient(minecraft -> minecraft.gui.overlay() != null);
			context.clickScreenButton("gui.no");

			// 거절한 그 자리에서 리소스를 다시 읽기 시작하면 안 된다 (남겨 둔 팩을 내리는 다시 읽기는 틱의 끝에서 시작한다).
			// 필수 팩이었다면 바닐라가 바로 뒤에 접속을 끊고, 그 처리가 다시 읽기의 작업을 버릴 수 있다. 같은 틱 안이라 클릭 직후의 상태를 그대로 본다.
			if (!reloading && context.computeOnClient(minecraft -> minecraft.gui.overlay() != null)) {
				throw new AssertionError("서버 리소스팩을 받겠느냐는 물음에 \"아니요\"를 누른 그 자리에서 리소스를 다시 읽기 시작했습니다");
			}
		}

		waitUntilJoined(context);
	}

	/** 서버 항목의 "서버 리소스팩" 설정을 status 로 두고 접속을 시작한다. */
	private static void startJoining(ClientGameTestContext context, int port, ServerData.ServerPackStatus status) {
		String address = "localhost:" + port;
		context.runOnClient(minecraft -> {
			ServerData server = new ServerData("Cafeteria pack test", address, ServerData.Type.OTHER);
			server.setResourcePackStatus(status);
			ConnectScreen.startConnecting(minecraft.gui.screen(), minecraft, ServerAddress.parseString(address), server, false, null);
		});
	}

	/** 월드에 들어가고, 그 사이에 시작된 리소스 다시 읽기가 끝날 때까지 기다린다. */
	private static void waitUntilJoined(ClientGameTestContext context) {
		context.waitFor(minecraft -> minecraft.level != null && minecraft.player != null && minecraft.gui.overlay() == null && minecraft.gui.screen() == null, TIMEOUT_TICKS);
		context.waitTicks(20);
		// 리소스 다시 읽기가 잇달아 두 번 요청되면 둘째는 첫째가 끝난 다음 틱에 시작한다. 그 사이에 위 조건이 맞아 버렸을 수 있으므로 한 번 더 기다린다.
		context.waitFor(minecraft -> minecraft.gui.overlay() == null, TIMEOUT_TICKS);
		context.waitTicks(5);
	}

	private static void leave(ClientGameTestContext context) {
		context.runOnClient(minecraft -> {
			minecraft.level.disconnect(ClientLevel.DEFAULT_QUIT_MESSAGE);
			minecraft.disconnectWithProgressScreen();
		});
		context.waitFor(minecraft -> minecraft.level == null, TIMEOUT_TICKS);
		context.setScreen(TitleScreen::new);
		// 팩을 내리느라 리소스를 다시 읽는 경우 그것이 끝날 때까지 기다린다.
		context.waitTicks(5);
		context.waitFor(minecraft -> minecraft.gui.overlay() == null, TIMEOUT_TICKS);
		context.waitTicks(20);
	}
}
