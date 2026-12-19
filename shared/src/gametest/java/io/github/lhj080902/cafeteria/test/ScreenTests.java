package io.github.lhj080902.cafeteria.test;

import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.gui.CafeteriaScreen;
import io.github.lhj080902.cafeteria.gui.HudEditScreen;
import io.github.lhj080902.cafeteria.module.MacroModule;
import io.github.lhj080902.cafeteria.module.Module;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.PauseScreen;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static io.github.lhj080902.cafeteria.test.Checks.*;

/**
 * 네 판이 함께 쓰는 게임 테스트: Cafeteria 메뉴·세부 설정·매크로·색 화면과 바닐라 화면.
 * 판마다 있는 CafeteriaClientGameTest.runTest 가 그 판의 차례대로 부른다.
 */
final class ScreenTests {
	private ScreenTests() {
	}

	/**
	 * 스크린샷 왼쪽 가장자리 아래쪽 영역의 평균 밝기와 선명도(옆 픽셀과의 밝기 차이 평균)를 잰다.
	 * 메뉴 배경이 얼마나 어두워졌는지, 흐려졌는지를 숫자로 비교하는 데 쓴다.
	 */
	static double[] brightnessAndSharpness(Path screenshot) {
		BufferedImage image = readImage(screenshot);
		// 모드 설정 화면의 패널이 가리지 않는 왼쪽 가장자리만 본다.
		int fromX = 4;
		int toX = 40;
		int fromY = image.getHeight() * 55 / 100;
		int toY = image.getHeight() * 90 / 100;
		double brightness = 0.0;
		double sharpness = 0.0;
		int count = 0;

		for (int y = fromY; y < toY; y++) {
			for (int x = fromX; x < toX; x++) {
				double here = luminance(image.getRGB(x, y));
				brightness += here;
				sharpness += Math.abs(here - luminance(image.getRGB(x + 1, y)));
				count++;
			}
		}

		return new double[] {brightness / count, sharpness / count};
	}

	/** options.txt 에서 이름이 name 인 줄의 값. 없으면 null. */
	static String optionsValue(ClientGameTestContext context, String name) {
		Path file = context.computeOnClient(minecraft -> minecraft.gameDirectory.toPath().resolve("options.txt"));

		try {
			for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
				if (line.startsWith(name + ":")) {
					return line.substring(name.length() + 1);
				}
			}
		} catch (java.io.IOException e) {
			throw new AssertionError("options.txt 를 읽지 못했습니다", e);
		}

		return null;
	}

	static void openPauseMenu(ClientGameTestContext context) {
		context.setScreen(() -> new PauseScreen(true));
		context.waitTicks(2);
	}

	/** 다른 프로그램(xclip)이 클립보드에서 그림을 꺼낼 수 있는지 확인한다. xclip 이 없는 환경(Windows 등)에서는 건너뛴다. */
	static void checkClipboardFromOutside(BufferedImage expected) {
		Path output;

		try {
			output = Files.createTempFile("cafeteria-clipboard", ".png");
			Process process = new ProcessBuilder("xclip", "-selection", "clipboard", "-t", "image/png", "-o")
				.redirectOutput(output.toFile()).redirectError(ProcessBuilder.Redirect.DISCARD).start();

			if (!process.waitFor(20, java.util.concurrent.TimeUnit.SECONDS) || process.exitValue() != 0) {
				process.destroyForcibly();
				throw new AssertionError("다른 프로그램이 클립보드에서 그림을 꺼내지 못했습니다");
			}
		} catch (java.io.IOException e) {
			CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: xclip 이 없어 게임 밖에서의 클립보드 확인은 건너뜁니다");
			return;
		} catch (InterruptedException e) {
			throw new AssertionError(e);
		}

		BufferedImage pasted = readImage(output);
		check(pasted != null && pasted.getWidth() == expected.getWidth() && pasted.getHeight() == expected.getHeight(),
			"다른 프로그램이 꺼낸 그림의 크기가 다릅니다");
		check((pasted.getRGB(pasted.getWidth() / 2, pasted.getHeight() / 3) | 0xFF000000) == (expected.getRGB(expected.getWidth() / 2, expected.getHeight() / 3) | 0xFF000000),
			"다른 프로그램이 꺼낸 그림의 내용이 다릅니다");
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 게임 밖 프로그램(xclip)에서 클립보드 그림 확인 완료 ({}x{})", pasted.getWidth(), pasted.getHeight());
	}

	/** 메뉴 키를 누르면 HUD 배치 화면이 먼저 열리고, [설정]을 눌러야 모듈 목록이 열린다. */
	static void openSettingsWithMenuKey(ClientGameTestContext context, TestInput input) {
		input.pressKey(CafeteriaClient.menuKey);
		context.waitForScreen(HudEditScreen.class);
		context.clickScreenButton("cafeteria.hud_edit.settings");
		context.waitForScreen(CafeteriaScreen.class);
	}

	/** 저장된 cafeteria.json 에서 그 모듈의 설정값. */
	static com.google.gson.JsonElement savedSetting(Module module, String setting) {
		Path file = FabricLoader.getInstance().getConfigDir().resolve("cafeteria.json");

		try {
			return com.google.gson.JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("modules").getAsJsonObject(module.id()).getAsJsonObject("settings").get(setting);
		} catch (java.io.IOException e) {
			throw new AssertionError("설정 파일을 읽을 수 없습니다: " + file, e);
		}
	}

	/** 매크로 목록을 이 매크로들로 바꾼다. */
	static void setMacros(ClientGameTestContext context, MacroModule.Macro... macros) {
		context.runOnClient(minecraft -> {
			Modules.MACRO.macros().clear();
			Modules.MACRO.macros().addAll(List.of(macros));
		});
	}

	/** 히트박스 키의 저장 이름 (정하지 않았으면 key.keyboard.unknown). */
	static String hitboxKeyName(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> CafeteriaClient.hitboxKey.saveString());
	}

	static void clearHitboxKey(ClientGameTestContext context) {
		context.runOnClient(minecraft -> {
			CafeteriaClient.hitboxKey.setKey(InputConstants.UNKNOWN);
			net.minecraft.client.KeyMapping.resetMapping();
			minecraft.options.save();
		});
	}

	/** 바닐라 툴팁 테두리(어두운 바탕 위의 반투명한 보라색)처럼 보이는 픽셀 수: 파랑이 빨강보다 뚜렷이 크고 초록은 거의 없다. */
	static int tooltipFramePixels(BufferedImage image) {
		int count = 0;

		for (int y = 0; y < image.getHeight(); y++) {
			for (int x = 0; x < image.getWidth(); x++) {
				int rgb = image.getRGB(x, y);
				int red = rgb >> 16 & 0xFF;
				int green = rgb >> 8 & 0xFF;
				int blue = rgb & 0xFF;

				if (blue >= 40 && green <= 15 && blue >= red + 20) {
					count++;
				}
			}
		}

		return count;
	}
}
