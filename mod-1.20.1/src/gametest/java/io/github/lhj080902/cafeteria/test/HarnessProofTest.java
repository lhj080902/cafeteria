package io.github.lhj080902.cafeteria.test;

import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.mixin.ChatScreenAccessor;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.MixinEnvironment;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Properties;
import java.util.Set;

/**
 * 임시 검사: 1.20.1 로 옮긴 클라이언트 게임 테스트 도구(Fabric API 의 fabric-client-gametest-api-v1 4.1.1)가 1.20.1 에서 실제로 동작하는지 본다.
 * 실제 테스트(CafeteriaClientGameTest, ServerResourcePackTest)를 1.20.1 로 옮기면 이 파일을 지운다.
 * 다섯 가지를 차례로 보고, 하나라도 어긋나면 AssertionError 로 실패한다. 모두 통과하면 마지막에 "CAFETERIA HARNESS: OK" 를 남긴다.
 */
public class HarnessProofTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		// 믹스인 엄격 검사(-PstrictMixins)는 믹스인 대상 클래스를 불러올 때 걸린다. 아직 불리지 않은 대상까지 모두 미리 불러와서 모든 믹스인이 검사되게 한다.
		context.runOnClient(minecraft -> MixinEnvironment.getCurrentEnvironment().audit());

		if (Boolean.getBoolean("mixin.debug.countInjections")) {
			CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 믹스인 엄격 검사 켜짐");
		}

		titleScreenshot(context);
		singleplayer(context);
		dedicatedServer(context);
		resizedScreenshot(context);
		CafeteriaClient.LOGGER.info("CAFETERIA HARNESS: OK");
	}

	/** ① 제목 화면의 스크린샷이 한 가지 색이 아니다 (화면을 실제로 읽어 왔다). */
	private static void titleScreenshot(ClientGameTestContext context) {
		context.waitForScreen(TitleScreen.class);
		BufferedImage image = readImage(context.takeScreenshot("harness-title"));
		int colors = colorCount(image);
		check(colors > 1, "① 제목 화면 스크린샷이 한 가지 색입니다 (" + image.getWidth() + "x" + image.getHeight() + ")");
		log("① 제목 화면 스크린샷 " + image.getWidth() + "x" + image.getHeight() + ", 색 " + colors + "가지");
	}

	/**
	 * ② 싱글 월드를 만들어 들어가서 지형이 그려진 뒤 20틱을 기다리면 월드 시간이 20 이상 늘었다.
	 * 시간은 통합 서버의 월드에서 잰다. 클라이언트 월드의 시간은 서버가 20틱마다 보내는 시간으로 덮이고, 들어간 뒤 처음 덮일 때 1틱 뒤로 갈 수 있다.
	 * ③ 같은 월드에서 T 키로 채팅창이 열리고, 친 글자가 입력칸에 들어간다.
	 */
	private static void singleplayer(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getClientWorld().waitForChunksRender();
			long serverBefore = world.getServer().computeOnServer(server -> server.overworld().getGameTime());
			long clientBefore = context.computeOnClient(minecraft -> minecraft.level.getGameTime());
			context.waitTicks(20);
			long serverAfter = world.getServer().computeOnServer(server -> server.overworld().getGameTime());
			long clientAfter = context.computeOnClient(minecraft -> minecraft.level.getGameTime());
			check(serverAfter - serverBefore >= 20, "② 20틱을 기다렸는데 월드 시간이 " + (serverAfter - serverBefore) + " 늘었습니다");
			log("② 싱글 월드 20틱 뒤 월드 시간 " + serverBefore + " -> " + serverAfter + " (클라이언트 " + clientBefore + " -> " + clientAfter + ")");

			context.getInput().pressKey(GLFW.GLFW_KEY_T);
			context.waitForScreen(ChatScreen.class);
			context.getInput().typeChars("cafeteria");
			String typed = context.computeOnClient(minecraft -> ((ChatScreenAccessor) minecraft.screen).cafeteria$input().getValue());
			check("cafeteria".equals(typed), "③ 채팅 입력칸의 글자가 다릅니다: " + typed);
			log("③ T 키로 채팅창이 열리고 입력칸에 \"" + typed + "\"");
			context.setScreen(() -> null);
		}
	}

	/** ④ 같은 JVM 에 전용 서버를 띄워 들어가면 서버의 플레이어가 1명이다. */
	private static void dedicatedServer(ClientGameTestContext context) {
		try (TestDedicatedServerContext server = context.worldBuilder().createServer(new Properties())) {
			try (TestServerConnection connection = server.connect()) {
				connection.getClientWorld().waitForChunksRender();
				int players = server.computeOnServer(s -> s.getPlayerCount());
				check(players == 1, "④ 전용 서버의 플레이어 수가 " + players + " 입니다");
				log("④ 같은 JVM 의 전용 서버에 들어감, 플레이어 " + players + "명");
			}
		}
	}

	/** ⑤ 창 크기를 800x600 으로 바꾸면 스크린샷도 800x600 이고, 바뀐 크기로 그린 화면이 담긴다. */
	private static void resizedScreenshot(ClientGameTestContext context) {
		context.getInput().resizeWindow(800, 600);
		// 크기를 바꾸면 메인 화면 버퍼가 새로 만들어져 비워진다. 스크린샷은 그 버퍼에 지난 프레임이 그린 것을 읽으므로 (4.1.1 과 같다)
		// 한 틱을 기다려 바뀐 크기로 한 프레임을 그리게 한다. 기다리지 않으면 스크린샷이 검은색 한 가지다.
		context.waitTick();
		BufferedImage image = readImage(context.takeScreenshot("harness-resized"));
		int colors = colorCount(image);
		check(image.getWidth() == 800 && image.getHeight() == 600, "⑤ 창 크기를 바꾼 뒤의 스크린샷이 " + image.getWidth() + "x" + image.getHeight() + " 입니다");
		check(colors > 1, "⑤ 창 크기를 바꾼 뒤의 스크린샷이 한 가지 색입니다");
		log("⑤ 창 크기를 바꾼 뒤 스크린샷 " + image.getWidth() + "x" + image.getHeight() + ", 색 " + colors + "가지");
	}

	private static int colorCount(BufferedImage image) {
		Set<Integer> colors = new HashSet<>();

		for (int y = 0; y < image.getHeight(); y++) {
			for (int x = 0; x < image.getWidth(); x++) {
				colors.add(image.getRGB(x, y));
			}
		}

		return colors.size();
	}

	private static BufferedImage readImage(Path file) {
		try {
			BufferedImage image = ImageIO.read(file.toFile());
			check(image != null, "스크린샷을 그림으로 읽을 수 없습니다: " + file);
			return image;
		} catch (IOException e) {
			throw new AssertionError("스크린샷을 읽을 수 없습니다: " + file, e);
		}
	}

	private static void log(String message) {
		CafeteriaClient.LOGGER.info("CAFETERIA HARNESS: " + message);
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}
}
