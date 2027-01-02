package io.github.lhj080902.cafeteria.test;

import com.google.gson.JsonObject;
import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.MasterSwitch;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.config.ConfigManager;
import io.github.lhj080902.cafeteria.gui.CafeteriaScreen;
import io.github.lhj080902.cafeteria.gui.HudEditScreen;
import io.github.lhj080902.cafeteria.gui.ModuleSettingsScreen;
import io.github.lhj080902.cafeteria.gui.Motion;
import io.github.lhj080902.cafeteria.gui.Palette;
import io.github.lhj080902.cafeteria.gui.PanelScreen;
import io.github.lhj080902.cafeteria.gui.PauseButtons;
import io.github.lhj080902.cafeteria.gui.SwitchButton;
import io.github.lhj080902.cafeteria.hud.HudElement;
import io.github.lhj080902.cafeteria.module.MacroModule;
import io.github.lhj080902.cafeteria.module.Module;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.components.AbstractButton;
import io.github.lhj080902.cafeteria.gui.ColorPickerScreen;
import io.github.lhj080902.cafeteria.gui.MacroScreen;
import io.github.lhj080902.cafeteria.module.setting.BooleanSetting;
import io.github.lhj080902.cafeteria.module.setting.ColorSetting;
import io.github.lhj080902.cafeteria.module.setting.HoldSetting;
import io.github.lhj080902.cafeteria.module.setting.NumberSetting;
import io.github.lhj080902.cafeteria.module.setting.Setting;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.network.chat.Component;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import io.github.lhj080902.cafeteria.compat.Game;
import io.github.lhj080902.cafeteria.compat.Keys;
import io.github.lhj080902.cafeteria.compat.Widgets;

import static io.github.lhj080902.cafeteria.test.ChatTests.*;
import static io.github.lhj080902.cafeteria.test.Checks.*;
import static io.github.lhj080902.cafeteria.test.HudTests.*;
import static io.github.lhj080902.cafeteria.test.Inputs.*;
import static io.github.lhj080902.cafeteria.test.PairHelpers.*;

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

	/** 실제 마우스 입력처럼(바닐라 마우스 처리와 Fabric 화면 이벤트를 거쳐) 화면 좌표 (x, y) 를 왼쪽 버튼으로 누른다. */
	static void clickWithMouse(ClientGameTestContext context, TestInput input, double x, double y) {
		double[] window = context.computeOnClient(minecraft -> new double[] {
			x * minecraft.getWindow().getScreenWidth() / minecraft.getWindow().getGuiScaledWidth(),
			y * minecraft.getWindow().getScreenHeight() / minecraft.getWindow().getGuiScaledHeight()
		});
		input.setCursorPos(window[0], window[1]);
		input.pressMouse(Keys.MOUSE_LEFT);
	}

	/** 열린 화면에서 글자가 그 번역 키인 버튼의 [왼쪽, 위, 폭, 높이]. */
	static int[] buttonBox(ClientGameTestContext context, String translationKey) {
		int[] found = context.computeOnClient(minecraft -> {
			String text = Component.translatable(translationKey).getString();

			for (var child : Game.screen().children()) {
				if (child instanceof AbstractButton button && button.getMessage().getString().equals(text)) {
					return new int[] {button.getX(), button.getY(), button.getWidth(), button.getHeight()};
				}
			}

			return null;
		});
		check(found != null, "버튼을 찾지 못했습니다: " + translationKey);
		return found;
	}

	/** 위젯 툴팁의 글자 (공백 없이). */
	static String tooltipText(Minecraft minecraft, AbstractWidget widget) {
		StringBuilder text = new StringBuilder();

		for (var line : tooltipOf(widget).toCharSequence(minecraft)) {
			line.accept((index, style, codePoint) -> {
				text.appendCodePoint(codePoint);
				return true;
			});
		}

		return text.toString().replaceAll("\\s", "");
	}

	/** 열린 화면에서 글자가 label 로 시작하는 위젯 (설정 화면의 키 버튼). 없으면 null. */
	static AbstractWidget keyButton(Minecraft minecraft, String label) {
		if (Game.screen() != null) {
			for (var child : Game.screen().children()) {
				if (child instanceof AbstractWidget widget && widget.getMessage().getString().startsWith(label)) {
					return widget;
				}
			}
		}

		return null;
	}

	static String keyButtonText(ClientGameTestContext context, String label) {
		return context.computeOnClient(minecraft -> {
			AbstractWidget button = keyButton(minecraft, label);
			return button == null ? null : button.getMessage().getString();
		});
	}

	static boolean keyButtonHasTooltip(ClientGameTestContext context, String label) {
		return context.computeOnClient(minecraft -> {
			AbstractWidget button = keyButton(minecraft, label);
			return button != null && tooltipOf(button) != null;
		});
	}

	/** 키 버튼을 마우스로 누른다 (화면이 클릭을 받아 버튼에 넘긴다). */
	static void clickKeyButton(ClientGameTestContext context, String label) {
		int[] point = context.computeOnClient(minecraft -> {
			AbstractWidget button = keyButton(minecraft, label);
			return button == null ? null : new int[] {button.getX() + 5, button.getY() + 5};
		});
		check(point != null, "키 버튼이 없습니다");
		context.runOnClient(minecraft -> {
			Inputs.mouseClicked(Game.screen(), point[0], point[1], Keys.MOUSE_LEFT);
			Inputs.mouseReleased(Game.screen(), point[0], point[1], Keys.MOUSE_LEFT);
		});
	}

	/** 어느 키 설정도 쓰지 않는 글자 키 하나. */
	static int freeKey(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> {
			for (int candidate : new int[] {TestKeys.K, TestKeys.J, TestKeys.N, TestKeys.O, TestKeys.I, Keys.H, TestKeys.V}) {
				InputConstants.Key key = Keys.keyboard(candidate);
				boolean used = false;

				for (KeyMapping mapping : minecraft.options.keyMappings) {
					used |= Keys.bound(mapping).equals(key);
				}

				if (!used) {
					return candidate;
				}
			}

			throw new AssertionError("비어 있는 키를 찾지 못했습니다");
		});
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

	/** 매크로: 편집 화면에서 키를 정하고, 게임 중 그 키를 누르면 채팅이 보내진다. 화면이 열려 있으면 보내지 않는다. */
	static void testMacro(ClientGameTestContext context, TestInput input) {
		check(Modules.MACRO.isEnabled() && Modules.MACRO.macros().isEmpty(), "매크로는 켜져 있고 비어 있어야 합니다");
		context.setScreen(() -> new MacroScreen(null));
		context.clickScreenButton("cafeteria.macro.add");
		input.pressKey(TestKeys.F8);
		context.runOnClient(minecraft -> Modules.MACRO.macros().get(0).text = "카페테리아 매크로 테스트");
		check(Modules.MACRO.macros().size() == 1 && Modules.MACRO.macros().get(0).key == TestKeys.F8, "매크로 키가 F8 로 정해지지 않았습니다");
		// 매크로 입력칸에서도 한글 채팅으로 칠 수 있다.
		context.runOnClient(minecraft -> {
			for (var child : Game.screen().children()) {
				if (child instanceof net.minecraft.client.gui.components.EditBox box) {
					box.setValue("");
					Game.screen().setFocused(box);
				}
			}

			Modules.KOREAN_CHAT.setKorean(true);
		});

		for (char key : "/rkdk".toCharArray()) {
			if (key != '/') {
				input.pressKey(TestKeys.A + (key - 'a'));
			}

			input.typeChar(key);
		}

		check(Modules.MACRO.macros().get(0).text.equals("/가아"), "매크로 입력칸에서 한글이 조합되지 않았습니다: " + Modules.MACRO.macros().get(0).text);

		// 명령어 자동완성: "/hel" 을 치면 /help 가 제안되고 Tab 으로 채워진다 (테스트 월드의 플레이어는 관리자가 아니라 누구나 쓰는 명령어로 본다).
		context.runOnClient(minecraft -> {
			Modules.KOREAN_CHAT.setKorean(false);

			for (var child : Game.screen().children()) {
				if (child instanceof net.minecraft.client.gui.components.EditBox box) {
					box.setValue("/hel");
				}
			}
		});
		context.waitTicks(5);
		check(context.computeOnClient(minecraft -> ((MacroScreen) Game.screen()).suggestions() != null), "매크로 입력칸에 명령어 자동완성이 붙지 않았습니다");
		context.runOnClient(minecraft -> ((MacroScreen) Game.screen()).suggestions().showSuggestions(false));
		context.waitTicks(5);
		context.takeScreenshot("macro-command-suggestions");
		input.pressKey(Keys.TAB);
		context.waitTicks(2);
		String completed = Modules.MACRO.macros().get(0).text;
		check(completed.equals("/help"), "Tab 으로 명령어가 채워지지 않았습니다: " + completed);
		context.takeScreenshot("macro-screen");
		context.runOnClient(minecraft -> {
			Modules.KOREAN_CHAT.setKorean(false);
			Modules.MACRO.macros().get(0).text = "카페테리아 매크로 테스트";
		});
		// 화면이 열려 있을 때 누른 키는 매크로를 보내지 않는다 (위에서 키를 정하려고 누른 F8 포함).
		context.clickScreenButton("gui.done");
		context.waitFor(minecraft -> Game.screen() == null);
		context.runOnClient(minecraft -> Game.chat().clearMessages(false));
		input.pressKey(TestKeys.F8);
		context.waitTicks(10);
		List<String> messages = chatMessages(context);
		check(messages.stream().anyMatch(line -> line.contains("카페테리아 매크로 테스트")), "매크로 키를 눌렀는데 채팅이 보내지지 않았습니다: " + messages);

		// 매크로 편집 키로 편집 화면이 바로 열린다.
		input.pressKey(CafeteriaClient.macroKey);
		context.waitForScreen(MacroScreen.class);

		// 조합 키: Ctrl + F8 로 정하면 F8 만 눌러서는 보내지 않고 Ctrl 과 함께 눌러야 보낸다.
		context.runOnClient(minecraft -> ((MacroScreen) Game.screen()).listen(0));
		input.holdControl();
		input.pressKey(TestKeys.F8);
		input.releaseControl();
		check(Modules.MACRO.macros().get(0).key == TestKeys.F8 && Modules.MACRO.macros().get(0).modifiers == Keys.MOD_CONTROL,
			"매크로 키가 Ctrl + F8 로 정해지지 않았습니다: " + Modules.MACRO.macros().get(0).key + " / " + Modules.MACRO.macros().get(0).modifiers);
		context.takeScreenshot("macro-combo");
		context.clickScreenButton("gui.done");
		context.waitFor(minecraft -> Game.screen() == null);
		context.runOnClient(minecraft -> Game.chat().clearMessages(false));
		input.pressKey(TestKeys.F8);
		context.waitTicks(10);
		check(chatMessages(context).stream().noneMatch(line -> line.contains("카페테리아 매크로 테스트")), "Ctrl 없이 F8 만 눌렀는데 조합 매크로가 보내졌습니다");
		input.holdControl();
		input.pressKey(TestKeys.F8);
		input.releaseControl();
		context.waitTicks(10);
		check(chatMessages(context).stream().anyMatch(line -> line.contains("카페테리아 매크로 테스트")), "Ctrl + F8 을 눌렀는데 조합 매크로가 보내지지 않았습니다");

		// 마우스 엄지 버튼(GLFW 버튼 3)도 매크로 키가 된다. 저장했다 다시 읽어도 마우스 버튼으로 남고, 같은 번호의 키보드 키로는 보내지 않는다.
		context.setScreen(() -> new MacroScreen(null));
		context.runOnClient(minecraft -> ((MacroScreen) Game.screen()).listen(0));
		input.pressMouse(Keys.MOUSE_4);
		check(Modules.MACRO.macros().get(0).mouse && Modules.MACRO.macros().get(0).key == Keys.MOUSE_4 && Modules.MACRO.macros().get(0).modifiers == 0,
			"매크로 키가 마우스 엄지 버튼으로 정해지지 않았습니다: " + Modules.MACRO.macros().get(0).key + " / " + Modules.MACRO.macros().get(0).mouse);
		context.takeScreenshot("macro-mouse");
		context.runOnClient(minecraft -> Modules.MACRO.fromJson(Modules.MACRO.toJson()));
		check(Modules.MACRO.macros().get(0).mouse && Modules.MACRO.macros().get(0).key == Keys.MOUSE_4, "마우스 버튼 매크로가 저장 후 다시 읽을 때 바뀌었습니다");
		context.setScreen(() -> null);
		context.waitFor(minecraft -> Game.screen() == null);
		context.runOnClient(minecraft -> Game.chat().clearMessages(false));
		context.runOnClient(minecraft -> Modules.MACRO.onKeyPressed(minecraft, Keys.MOUSE_4, 0));
		context.waitTicks(10);
		check(chatMessages(context).stream().noneMatch(line -> line.contains("카페테리아 매크로 테스트")), "마우스 버튼 매크로가 같은 번호의 키보드 키로 보내졌습니다");
		input.pressMouse(Keys.MOUSE_4);
		context.waitTicks(10);
		check(chatMessages(context).stream().anyMatch(line -> line.contains("카페테리아 매크로 테스트")), "마우스 엄지 버튼을 눌렀는데 매크로가 보내지지 않았습니다");
		context.runOnClient(minecraft -> {
			Modules.MACRO.macros().clear();
			Game.chat().clearMessages(false);
		});
	}

	/**
	 * Esc 메뉴의 [Cafeteria]: 메뉴 키를 몰라도 배치 화면으로 들어가는 길이고, 닫으면 Esc 메뉴로 돌아온다. 전체 스위치를 꺼도 있다.
	 * [게임으로 돌아가기] 오른쪽의 정사각형이고, 그 바로 아래가 [서버 목록] 이다 (묶음 아래에 두면 맨 아래의 [저장하고 나가기]·[연결 끊기] 를 누르려다 잘못
	 * 눌렀다). 글자가 C 와 S 뿐이라 마우스를 올리면 이름이 나온다. 둘 다 다른 버튼이나 왼쪽 위의 HUD 를 덮지 않는다.
	 */
	static void testPauseButtons(ClientGameTestContext context, TestInput input) {
		String servers = "cafeteria.server_list.button.short";
		String cafeteria = "cafeteria.pause.button.short";
		HudElement[] corner = {Modules.FPS, Modules.CPS, Modules.PING};
		context.runOnClient(minecraft -> {
			for (HudElement element : corner) {
				element.resetPosition();
				element.scale.reset();
			}
		});

		for (int[] size : new int[][] {{427, 240}, {320, 240}, {480, 270}, {640, 360}, {320, 180}}) {
			withGuiSize(context, input, size[0], size[1], () -> {
				openPauseMenu(context);
				context.takeScreenshot("pause-buttons-" + size[0] + "x" + size[1]);
				int[] first = buttonBox(context, cafeteria);
				int[] second = buttonBox(context, servers);
				int[] back = buttonBox(context, "menu.returnToGame");
				String where = "GUI " + size[0] + "x" + size[1] + " 의 Esc 메뉴: Cafeteria " + Arrays.toString(first) + ", 서버 목록 " + Arrays.toString(second)
					+ ", 게임으로 돌아가기 " + Arrays.toString(back);
				check(Arrays.equals(first, new int[] {back[0] + back[2] + 4, back[1], 20, 20}) && Arrays.equals(second, new int[] {first[0], first[1] + 24, 20, 20})
					&& first[0] + 20 <= size[0], where);
				context.computeOnClient(ScreenTests::visibleWidgets).forEach((name, box) -> {
					if (!Arrays.equals(box, first) && !Arrays.equals(box, second)) {
						check(!overlaps(box, first) && !overlaps(box, second), where + " 이(가) 다른 버튼과 겹칩니다: " + name + " " + Arrays.toString(box));
					}
				});

				for (HudElement element : corner) {
					int[] box = elementBox(context, element);
					check(!overlaps(box, first) && !overlaps(box, second), where + " 이(가) 왼쪽 위 HUD 를 덮습니다: " + element.id() + " " + Arrays.toString(box));
				}
			});
		}

		openPauseMenu(context);

		for (String key : new String[] {"cafeteria.pause.button", "cafeteria.server_list.button"}) {
			String tooltip = context.computeOnClient(minecraft -> {
				String text = Component.translatable(key + ".short").getString();
				return tooltipText(minecraft, (AbstractWidget) Game.screen().children().stream()
					.filter(child -> child instanceof AbstractWidget widget && widget.getMessage().getString().equals(text)).findFirst().orElseThrow());
			});
			check(tooltip.equals(translated(context, key).replace(" ", "")), key + " 버튼에 마우스를 올리면 이름이 나와야 합니다: " + tooltip);
		}

		// 누르면 배치 화면이 열리고, [완료]로도 Esc 로도 Esc 메뉴로 돌아온다.
		for (boolean escape : new boolean[] {false, true}) {
			openPauseMenu(context);
			int[] box = buttonBox(context, cafeteria);
			clickAt(context, box[0] + box[2] / 2.0, box[1] + box[3] / 2.0);
			check(onScreen(context, HudEditScreen.class), "Esc 메뉴의 Cafeteria 버튼을 눌렀는데 배치 화면이 열리지 않았습니다");

			if (escape) {
				input.pressKey(Keys.ESCAPE);
			} else {
				context.clickScreenButton("gui.done");
			}

			context.waitTick();
			check(onScreen(context, PauseScreen.class) && hasButton(context, cafeteria), "Esc 메뉴에서 연 배치 화면을 닫았는데 Esc 메뉴로 돌아오지 않았습니다 (" + (escape ? "Esc" : "완료") + ")");
		}

		// 서버 목록이 꺼져 있으면(전체 스위치를 꺼도 그렇다) 그 버튼만 없고, [Cafeteria] 는 그대로 [게임으로 돌아가기] 오른쪽이다. 묶음 아래에는 아무것도 없다.
		int width = guiSize(context)[0];

		for (boolean master : new boolean[] {false, true}) {
			context.runOnClient(minecraft -> {
				Modules.SERVER_LIST.setEnabled(!master);
				MasterSwitch.set(master);
			});
			openPauseMenu(context);
			boolean listed = hasButton(context, servers);
			int[] alone = buttonBox(context, cafeteria);
			int[] back = buttonBox(context, "menu.returnToGame");
			int quit = buttonBox(context, "menu.returnToMenu")[1];
			List<String> below = context.computeOnClient(ScreenTests::visibleWidgets).entrySet().stream().filter(entry -> entry.getValue()[1] > quit).map(Map.Entry::getKey).toList();
			context.runOnClient(minecraft -> {
				Modules.SERVER_LIST.setEnabled(true);
				MasterSwitch.set(true);
			});
			check(!listed && below.isEmpty() && Arrays.equals(alone, new int[] {back[0] + back[2] + 4, back[1], 20, 20}),
				(master ? "서버 목록을" : "전체 스위치를") + " 껐을 때의 Esc 메뉴가 다릅니다: 서버 목록 " + listed + ", Cafeteria " + Arrays.toString(alone)
					+ ", 게임으로 돌아가기 " + Arrays.toString(back) + ", 저장하고 나가기 아래의 버튼 " + below);
		}

		// 버튼 없이 멈추기만 하는 화면(F3+Esc)에는 넣지 않는다.
		context.setScreen(() -> new PauseScreen(false));
		context.waitTicks(2);
		check(!hasButton(context, servers) && !hasButton(context, cafeteria), "F3+Esc 로 멈춘 화면에 버튼이 있습니다");

		// 다른 모드의 버튼이 있을 때. [게임으로 돌아가기] 가 없으면 묶음 맨 윗줄의 오른쪽이다. Mod Menu 의 "모드" 버튼은 줄이지 않는다.
		openPauseMenu(context);
		int center = width / 2 - 102;
		int[] mods = {center, 80, 204, 20};
		int[] quit = {center, 128, 204, 20};
		checkPauseRow(context, "Mod Menu", List.of(mods, quit, new int[] {2, 200, 60, 20}), mods, new int[] {center + 208, 80, 20, 20}, new int[] {center + 208, 104, 20, 20});
		// 정사각형 자리에 다른 버튼이 있으면 한 칸 더 오른쪽이다. [서버 목록] 은 늘 [Cafeteria] 바로 아래이고, 거기가 막혔으면 빈자리를 찾는다.
		int[] icon = {center + 208, 80, 20, 20};
		checkPauseRow(context, "오른쪽 첫 자리의 다른 버튼", List.of(icon, mods, quit), icon, new int[] {center + 232, 80, 20, 20}, new int[] {center + 232, 104, 20, 20});
		checkPauseRow(context, "[Cafeteria] 아래의 다른 버튼", List.of(mods, quit, new int[] {center + 208, 104, 20, 20}), mods, new int[] {center + 208, 80, 20, 20}, new int[] {center + 232, 80, 20, 20});
		// 그 줄이 다 찼으면 아랫줄이다.
		checkPauseRow(context, "꽉 찬 첫 줄", List.of(icon, mods, quit, new int[] {center + 232, 80, 20, 20}, new int[] {center - 24, 80, 20, 20}), icon,
			new int[] {center + 208, 104, 20, 20}, new int[] {center + 208, 128, 20, 20});
		context.setScreen(() -> null);
		context.waitFor(minecraft -> Game.screen() == null);
	}

	/** Esc 메뉴에서 연 화면들 뒤에서는 싱글플레이 월드가 그 메뉴처럼 멈춰 있고, 게임에서 메뉴 키로 연 화면들 뒤에서는 움직인다. */
	static void testScreensPauseGame(ClientGameTestContext context) {
		for (boolean paused : new boolean[] {true, false}) {
			if (paused) {
				openPauseMenu(context);
				context.clickScreenButton("cafeteria.pause.button.short");
			} else {
				context.setScreen(() -> new HudEditScreen(null));
			}

			checkPaused(context, HudEditScreen.class, paused);
			context.clickScreenButton("cafeteria.hud_edit.settings");
			checkPaused(context, CafeteriaScreen.class, paused);
			context.setScreen(() -> new ModuleSettingsScreen(Game.screen(), Modules.CHAT_TIME));
			checkPaused(context, ModuleSettingsScreen.class, paused);
			context.setScreen(() -> new ColorPickerScreen(Game.screen(), Modules.CHAT_TIME.color));
			checkPaused(context, ColorPickerScreen.class, paused);
			context.setScreen(() -> null);
			context.waitTicks(2);
		}
	}

	static void checkPaused(ClientGameTestContext context, Class<?> screen, boolean paused) {
		context.waitTicks(2);
		check(onScreen(context, screen) && context.computeOnClient(Minecraft::isPaused) == paused, (paused ? "Esc 메뉴에서" : "게임에서") + " 연 " + screen.getSimpleName() + " 뒤의 월드가 " + (paused ? "멈춰 있지 않습니다" : "멈춰 있습니다")
			+ ": " + context.computeOnClient(minecraft -> String.valueOf(Game.screen())));
	}

	/** Esc 메뉴에 이 자리의 버튼들(첫째는 Mod Menu 의 "모드")만 있을 때, "모드" 버튼과 새로 붙는 [Cafeteria]·[서버 목록] 의 자리를 본다. */
	static void checkPauseRow(ClientGameTestContext context, String what, List<int[]> given, int[]... expected) {
		int[][] boxes = context.computeOnClient(minecraft -> {
			List<AbstractWidget> buttons = new ArrayList<>();

			for (int[] box : given) {
				Component text = buttons.isEmpty() ? Component.translatable("modmenu.title").append(" (42)") : Component.literal("버튼 " + buttons.size());
				buttons.add(net.minecraft.client.gui.components.Button.builder(text, button -> {}).bounds(box[0], box[1], box[2], box[3]).build());
			}

			PauseButtons.add((PauseScreen) Game.screen(), buttons);
			List<AbstractWidget> shown = new ArrayList<>(List.of(buttons.get(0)));
			shown.addAll(buttons.subList(given.size(), buttons.size()));
			return shown.stream().map(widget -> new int[] {widget.getX(), widget.getY(), widget.getWidth(), widget.getHeight()}).toArray(int[][]::new);
		});
		check(Arrays.deepEquals(boxes, expected), what + " 이(가) 있을 때의 버튼 자리가 다릅니다: " + Arrays.deepToString(boxes) + " (기대 " + Arrays.deepToString(expected) + ")");
	}

	static void openPauseMenu(ClientGameTestContext context) {
		context.setScreen(() -> new PauseScreen(true));
		context.waitTicks(2);
	}

	/** 열린 화면에 글자가 그 번역 키인 버튼이 있는지. */
	static boolean hasButton(ClientGameTestContext context, String translationKey) {
		return context.computeOnClient(minecraft -> {
			String text = Component.translatable(translationKey).getString();
			return Game.screen().children().stream().anyMatch(child -> child instanceof AbstractButton button && button.getMessage().getString().equals(text));
		});
	}

	/** 세부 설정 화면의 [사용] 버튼으로 모듈을 켜고 끄고, 색 버튼은 사용자 지정 색상 화면을 연다 (16진수 입력, 취소, 완료). */
	static void testSettingsToggleAndColor(ClientGameTestContext context, TestInput input) {
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.CHAT_TIME));
		context.runOnClient(minecraft -> Inputs.press(((ModuleSettingsScreen) Game.screen()).enabledButton()));
		check(!Modules.CHAT_TIME.isEnabled(), "설정 화면의 [사용] 버튼으로 모듈이 꺼지지 않았습니다");
		context.runOnClient(minecraft -> Inputs.press(((ModuleSettingsScreen) Game.screen()).enabledButton()));
		check(Modules.CHAT_TIME.isEnabled(), "설정 화면의 [사용] 버튼으로 모듈이 다시 켜지지 않았습니다");
		// 제목 줄의 [사용] 은 목록 카드와 같은 공통 스위치이고, 글(내레이션)은 "이 기능: 켜짐" 그대로다.
		String[] enabled = context.computeOnClient(minecraft -> {
			AbstractWidget button = ((ModuleSettingsScreen) Game.screen()).enabledButton();
			return new String[] {String.valueOf(button instanceof SwitchButton), button.getMessage().getString(),
				Component.translatable("cafeteria.screen.module_enabled").getString() + ": " + SwitchButton.stateText(true).getString()};
		});
		check(enabled[0].equals("true"), "세부 화면 제목 줄의 [사용] 이 공통 스위치(SwitchButton)가 아닙니다");
		check(enabled[1].equals(enabled[2]), "세부 화면 제목 줄의 [사용] 의 글이 \"" + enabled[2] + "\" 이(가) 아닙니다: " + enabled[1]);
		context.takeScreenshot("settings-enabled-button");

		int before = Modules.CHAT_TIME.color.get();
		context.runOnClient(minecraft -> Inputs.press(((AbstractButton) ((ModuleSettingsScreen) Game.screen()).settingWidget(Modules.CHAT_TIME.color.id()))));
		context.waitForScreen(ColorPickerScreen.class);
		check(ColorPickerScreen.parseHex("#123456") == 0xFF123456 && ColorPickerScreen.parseHex("80ABCDEF") == 0x80ABCDEF && ColorPickerScreen.parseHex("#12345") == null,
			"16진수 색 읽기가 다릅니다");
		context.runOnClient(minecraft -> {
			for (var child : Game.screen().children()) {
				if (child instanceof net.minecraft.client.gui.components.EditBox box) {
					box.setValue("#3A7BD5");
				}
			}
		});
		check(context.computeOnClient(minecraft -> ((ColorPickerScreen) Game.screen()).color()) == 0xFF3A7BD5, "16진수로 입력한 색이 반영되지 않았습니다");
		// 큰 네모의 왼쪽 위는 흰색, 아래쪽은 검정. 색상 막대를 누르면 색상이 바뀐다.
		int[] picked = context.computeOnClient(minecraft -> {
			ColorPickerScreen picker = (ColorPickerScreen) Game.screen();
			int[] square = picker.squareBounds();
			Inputs.mouseClicked(picker, square[0], square[1], Keys.MOUSE_LEFT);
			Inputs.mouseReleased(picker, square[0], square[1], Keys.MOUSE_LEFT);
			int white = picker.color();
			Inputs.mouseClicked(picker, square[0] + square[2] - 1, square[1] + square[2] - 1, Keys.MOUSE_LEFT);
			Inputs.mouseReleased(picker, square[0] + square[2] - 1, square[1] + square[2] - 1, Keys.MOUSE_LEFT);
			int black = picker.color();
			Inputs.mouseClicked(picker, square[0] + square[2] - 1, square[1], Keys.MOUSE_LEFT);
			Inputs.mouseReleased(picker, square[0] + square[2] - 1, square[1], Keys.MOUSE_LEFT);
			int[] hueBar = picker.hueBarBounds();
			Inputs.mouseClicked(picker, hueBar[0] + 1, hueBar[1] + hueBar[3] / 2, Keys.MOUSE_LEFT);
			Inputs.mouseReleased(picker, hueBar[0] + 1, hueBar[1] + hueBar[3] / 2, Keys.MOUSE_LEFT);
			int red = picker.color();
			Inputs.mouseClicked(picker, hueBar[0] + hueBar[2] / 3, hueBar[1] + hueBar[3] / 2, Keys.MOUSE_LEFT);
			Inputs.mouseReleased(picker, hueBar[0] + hueBar[2] / 3, hueBar[1] + hueBar[3] / 2, Keys.MOUSE_LEFT);
			int green = picker.color();
			return new int[] {white, black, red, green};
		});
		check((picked[0] & 0xFFFFFF) == 0xFFFFFF && (picked[1] & 0xFFFFFF) == 0, "큰 네모의 흰색·검정 끝이 다릅니다: " + Integer.toHexString(picked[0]) + ", " + Integer.toHexString(picked[1]));
		check((picked[2] >> 16 & 0xFF) > 200 && (picked[2] >> 8 & 0xFF) < 40 && (picked[3] >> 8 & 0xFF) > 200 && (picked[3] >> 16 & 0xFF) < 60,
			"색상 막대로 빨강·초록이 고르지지 않습니다: " + Integer.toHexString(picked[2]) + ", " + Integer.toHexString(picked[3]));
		context.takeScreenshot("color-picker");
		context.clickScreenButton("gui.cancel");
		context.waitForScreen(ModuleSettingsScreen.class);
		check(Modules.CHAT_TIME.color.get() == before, "취소했는데 색이 바뀌었습니다");
		context.runOnClient(minecraft -> Inputs.press(((AbstractButton) ((ModuleSettingsScreen) Game.screen()).settingWidget(Modules.CHAT_TIME.color.id()))));
		context.waitForScreen(ColorPickerScreen.class);
		context.runOnClient(minecraft -> {
			for (var child : Game.screen().children()) {
				if (child instanceof net.minecraft.client.gui.components.EditBox box) {
					box.setValue("#3A7BD5");
				}
			}
		});
		context.clickScreenButton("gui.done");
		context.waitForScreen(ModuleSettingsScreen.class);
		check(Modules.CHAT_TIME.color.get() == 0xFF3A7BD5, "완료했는데 사용자 지정 색이 들어가지 않았습니다: " + Integer.toHexString(Modules.CHAT_TIME.color.get()));
		context.runOnClient(minecraft -> Modules.CHAT_TIME.color.reset());
		context.setScreen(() -> null);
		context.waitFor(minecraft -> Game.screen() == null);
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

	/** 설정 화면의 "전체 위치 초기화": 확인 창에서 취소하면 그대로, 초기화를 누르면 모든 HUD 가 기본 위치로 간다. */
	static void testResetAllConfirm(ClientGameTestContext context) {
		int[] home = position(context, Modules.FPS);
		context.runOnClient(minecraft -> Modules.FPS.setPosition(minecraft, 120, 80, minecraft.getWindow().getGuiScaledWidth(), minecraft.getWindow().getGuiScaledHeight()));
		context.setScreen(() -> new CafeteriaScreen(new HudEditScreen(null)));
		context.clickScreenButton("cafeteria.screen.reset_all");
		context.waitForScreen(ConfirmScreen.class);
		context.getInput().setCursorPos(2, 2);
		BufferedImage confirm = readImage(context.takeScreenshot("menu-reset-all-confirm"));

		for (String language : new String[] {"ko_kr", "en_us"}) {
			String message = translations(language).get("cafeteria.screen.reset_all.message").getAsString();
			int messageWidth = context.computeOnClient(minecraft -> minecraft.font.width(message));
			check(messageWidth <= 310, "확인 화면의 글이 바탕보다 넓습니다 (버튼 줄 310): " + language + " " + messageWidth);
		}

		int[] yes = buttonBox(context, "cafeteria.screen.reset_all.confirm");
		// 두 버튼 사이와 버튼 위: 목록 화면과 같은 짙은 바탕이고, 버튼도 같은 모양이다.
		int between = rgbAt(context, confirm, yes[0] + yes[2] + 5, yes[1] + 10);
		int over = rgbAt(context, confirm, yes[0] + 2, yes[1] - 6);
		check((between >> 16 & 0xFF) <= 0x14 + 26 && (between >> 8 & 0xFF) <= 0x14 + 26 && (between & 0xFF) <= 0x14 + 26 && near(between, over, 26), "확인 화면에 짙은 바탕이 없습니다: " + Integer.toHexString(between) + ", " + Integer.toHexString(over));
		check(near(rgbAt(context, confirm, yes[0], yes[1]), 0x2A2A2A, 2), "확인 화면의 버튼이 Cafeteria 모양이 아닙니다: " + Integer.toHexString(rgbAt(context, confirm, yes[0], yes[1])));
		// 옮긴 자리는 취소하기 바로 전에 잰다. FPS 상자의 폭은 글자의 자릿수를 따라 바뀌고 그려지는 x 도 따라 움직이므로 (testHudEditor 2),
		// 취소한 뒤의 자리와 틱을 보내지 않고 비교한다 (checkArrowMove 처럼). 26.3 의 takeScreenshot 은 찍는 동안 틱을 보내서 옮기자마자 재면 그 사이에 FPS 가 바뀔 수 있다.
		int[] moved = position(context, Modules.FPS);
		check(moved[0] != home[0] || moved[1] != home[1], "FPS 를 옮기지 못했습니다");
		context.clickScreenButton("gui.cancel");
		context.waitForScreen(CafeteriaScreen.class);
		check(Arrays.equals(position(context, Modules.FPS), moved), "확인 창에서 취소했는데 위치가 초기화됐습니다");
		context.clickScreenButton("cafeteria.screen.reset_all");
		context.waitForScreen(ConfirmScreen.class);
		context.clickScreenButton("cafeteria.screen.reset_all.confirm");
		context.waitForScreen(CafeteriaScreen.class);
		check(Arrays.equals(position(context, Modules.FPS), home), "확인 창에서 초기화를 눌렀는데 FPS 가 기본 위치가 아닙니다");
		context.setScreen(() -> null);
		context.waitFor(minecraft -> Game.screen() == null);
	}

	/** 메뉴 키를 누르면 HUD 배치 화면이 먼저 열리고, [설정]을 눌러야 모듈 목록이 열린다. */
	static void openSettingsWithMenuKey(ClientGameTestContext context, TestInput input) {
		input.pressKey(CafeteriaClient.menuKey);
		context.waitForScreen(HudEditScreen.class);
		context.clickScreenButton("cafeteria.hud_edit.settings");
		context.waitForScreen(CafeteriaScreen.class);
	}

	static void testScreens(ClientGameTestContext context, TestInput input) {
		input.pressKey(CafeteriaClient.menuKey);
		context.waitForScreen(HudEditScreen.class);
		context.takeScreenshot("menu-layout-first");
		// 배치 화면의 버튼은 화면 아래(핫바·체력)를 가리지 않도록 위쪽 절반에 있어야 한다.
		int[] settingsButton = context.computeOnClient(minecraft -> {
			String label = Component.translatable("cafeteria.hud_edit.settings").getString();

			for (var child : Game.screen().children()) {
				if (child instanceof net.minecraft.client.gui.components.Button button && button.getMessage().getString().equals(label)) {
					return new int[] {button.getY(), button.getHeight(), Game.screen().height};
				}
			}

			return null;
		});
		check(settingsButton != null && settingsButton[0] + settingsButton[1] < settingsButton[2] / 2, "배치 화면의 [설정] 버튼이 화면 아래쪽에 있습니다: " + Arrays.toString(settingsButton));
		context.clickScreenButton("cafeteria.hud_edit.settings");
		context.waitForScreen(CafeteriaScreen.class);
		context.takeScreenshot("menu-english");
		// 설정 화면의 [완료]는 배치 화면으로 돌아가고, 메뉴 키는 어느 화면에서든 전부 닫는다.
		context.clickScreenButton("gui.done");
		context.waitForScreen(HudEditScreen.class);
		context.clickScreenButton("cafeteria.hud_edit.settings");
		context.waitForScreen(CafeteriaScreen.class);
		input.pressKey(CafeteriaClient.menuKey);
		context.waitFor(minecraft -> Game.screen() == null);
		input.pressKey(CafeteriaClient.menuKey);
		context.waitForScreen(HudEditScreen.class);
		input.pressKey(CafeteriaClient.menuKey);
		context.waitFor(minecraft -> Game.screen() == null);

		// 주 사용 언어인 한국어로 바꿔서 글자가 깨지거나 넘치지 않는지 확인한다.
		context.runOnClient(minecraft -> {
			minecraft.options.languageCode = "ko_kr";
			minecraft.getLanguageManager().setSelected("ko_kr");
			minecraft.reloadResourcePacks();
		});
		context.waitTicks(5);
		context.waitFor(minecraft -> !Game.hasOverlay(), 2400);
		context.waitTicks(10);

		// 한국어 번역 파일이 깨지면 바닐라는 경고만 남기고 파일 전체를 건너뛰어 모든 글자가 영어로 나온다 (1.8.3 에서 실제로 있었다).
		String[] translated = context.computeOnClient(minecraft -> new String[] {
			net.minecraft.client.resources.language.I18n.get("cafeteria.screen.tab.combat"),
			net.minecraft.client.resources.language.I18n.get("cafeteria.setting.zoom_speed.desc"),
			net.minecraft.client.resources.language.I18n.get("cafeteria.module.tab_ping")
		});
		check(translated[0].equals("전투") && translated[1].contains("부드러운 전환") && translated[2].equals("탭 핑 숫자"),
			"한국어 번역 파일을 읽지 못했습니다 (파일 문법 오류?): " + Arrays.toString(translated));
		openSettingsWithMenuKey(context, input);
		context.takeScreenshot("menu");

		// 목록이 화면보다 길므로 아래로 굴려서 마지막 카드(리치)까지 보이는지 확인한다.
		int last = Modules.ALL.size() - 1;
		int before = context.computeOnClient(minecraft -> ((CafeteriaScreen) Game.screen()).cardY(last));
		context.runOnClient(minecraft -> Inputs.mouseScrolled(Game.screen(), 100, 100, -50));
		int after = context.computeOnClient(minecraft -> ((CafeteriaScreen) Game.screen()).cardY(last));
		int listTop = context.computeOnClient(minecraft -> ((CafeteriaScreen) Game.screen()).listTop());
		int listBottom = context.computeOnClient(minecraft -> ((CafeteriaScreen) Game.screen()).listBottom());
		check(after < before && after + 35 <= listBottom, "메뉴를 끝까지 내려도 마지막 카드가 보이지 않습니다: " + before + " → " + after);
		context.takeScreenshot("menu-scrolled");
		context.runOnClient(minecraft -> Inputs.mouseScrolled(Game.screen(), 100, 100, 50));

		// 기능 묶음의 끝은 위 두 장 어디에도 찍히지 않는다. 기능 묶음의 마지막 카드가 목록 맨 아래에 닿을 만큼만 내려서 찍는다.
		// 내릴 거리를 그 카드의 위치에서 구하므로 카드가 늘어도 따라간다.
		int lastFeature = Modules.FEATURES.size() - 1;
		int hidden = context.computeOnClient(minecraft -> ((CafeteriaScreen) Game.screen()).cardY(lastFeature));
		context.runOnClient(minecraft -> Inputs.mouseScrolled(Game.screen(), 100, 100, -(hidden + 35 - listBottom) / (double) CafeteriaScreen.WHEEL_STEP));
		int shown = context.computeOnClient(minecraft -> ((CafeteriaScreen) Game.screen()).cardY(lastFeature));
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 메뉴 — 기능 묶음 마지막 카드의 세로 위치 {} → {} (목록 {}~{})", hidden, shown, listTop, listBottom);
		check(hidden + 35 > listBottom && shown >= listTop && shown + 35 <= listBottom, "기능 묶음의 마지막 카드가 목록 안에 들어오지 않습니다: " + hidden + " → " + shown);
		context.takeScreenshot("menu-features-end");
		context.runOnClient(minecraft -> Inputs.mouseScrolled(Game.screen(), 100, 100, 50));

		// 탭: 누르면 그 묶음의 모듈만 보이고, "전체"로 돌아오면 모든 모듈이 보인다.
		for (CafeteriaScreen.Tab tab : CafeteriaScreen.Tab.values()) {
			int[] center = context.computeOnClient(minecraft -> ((CafeteriaScreen) Game.screen()).tabCenter(tab.ordinal()));
			context.runOnClient(minecraft -> Inputs.mouseClicked(Game.screen(), center[0], center[1], Keys.MOUSE_LEFT));
			check(context.computeOnClient(minecraft -> ((CafeteriaScreen) Game.screen()).tab()) == tab, tab + " 탭을 눌렀는데 바뀌지 않았습니다");
			int expected = tab.modules() == null ? Modules.ALL.size() : tab.modules().size();
			int count = context.computeOnClient(minecraft -> ((CafeteriaScreen) Game.screen()).cardCount());
			check(count == expected, tab + " 탭의 카드 수가 다릅니다: " + count + " (기대 " + expected + ")");

			if (tab.modules() != null) {
				Module first = context.computeOnClient(minecraft -> ((CafeteriaScreen) Game.screen()).cardModule(0));
				check(first == tab.modules().get(0), tab + " 탭의 첫 카드가 다릅니다: " + first.id());
			}

			if (tab == CafeteriaScreen.Tab.COMBAT) {
				context.takeScreenshot("menu-tab-combat");
			}
		}

		// 모든 모듈은 "전체" 말고도 꼭 한 탭에 들어 있다.
		for (Module module : Modules.ALL) {
			long tabs = Arrays.stream(CafeteriaScreen.Tab.values()).filter(tab -> tab.modules() != null && tab.modules().contains(module)).count();
			check(tabs == 1, module.id() + " 가 탭 " + tabs + "개에 들어 있습니다");
		}

		// 검색: 이름·설명·설정 이름에 검색어가 들어간 모듈만 보이고, 지우면 다시 탭대로다.
		int[] found = context.computeOnClient(minecraft -> {
			CafeteriaScreen screen = (CafeteriaScreen) Game.screen();
			screen.setQuery("핑 숫자");
			int foodCount = screen.cardCount();
			boolean food = foodCount > 0 && screen.cardModule(0) == Modules.TAB_PING;
			screen.setQuery("전환 속도");
			boolean zoom = screen.cardCount() > 0 && screen.cardModule(0) == Modules.ZOOM;
			screen.setQuery("없는기능이름xyz");
			int none = screen.cardCount();
			return new int[] {foodCount, food ? 1 : 0, zoom ? 1 : 0, none};
		});
		check(found[0] == 1 && found[1] == 1, "\"핑 숫자\" 검색 결과가 다릅니다: " + found[0]);
		check(found[2] == 1, "설정 이름(전환 속도)으로 줌이 검색되지 않았습니다");
		check(found[3] == 0, "없는 이름인데 검색 결과가 나왔습니다");
		context.runOnClient(minecraft -> ((CafeteriaScreen) Game.screen()).setQuery("핑"));
		context.takeScreenshot("menu-search");
		context.runOnClient(minecraft -> ((CafeteriaScreen) Game.screen()).setQuery(""));
		int[] allTab = context.computeOnClient(minecraft -> ((CafeteriaScreen) Game.screen()).tabCenter(0));
		context.runOnClient(minecraft -> Inputs.mouseClicked(Game.screen(), allTab[0], allTab[1], Keys.MOUSE_LEFT));
		check(context.computeOnClient(minecraft -> ((CafeteriaScreen) Game.screen()).tab()) == CafeteriaScreen.Tab.ALL, "전체 탭으로 돌아오지 않았습니다");

		// 첫 번째 카드(프리룩)의 위치와 스위치 위치
		int[] card = context.computeOnClient(minecraft -> {
			CafeteriaScreen screen = (CafeteriaScreen) Game.screen();
			return new int[] {screen.cardX(0), screen.cardY(0), screen.switchCenterX(0)};
		});
		int switchX = card[2];
		int switchY = card[1] + 12;

		context.runOnClient(minecraft -> Inputs.mouseClicked(Game.screen(), switchX, switchY, Keys.MOUSE_LEFT));
		check(!Modules.FREELOOK.isEnabled(), "스위치를 눌러도 프리룩이 꺼지지 않았습니다");
		context.runOnClient(minecraft -> Inputs.mouseClicked(Game.screen(), switchX, switchY, Keys.MOUSE_LEFT));
		check(Modules.FREELOOK.isEnabled(), "스위치를 다시 눌러도 프리룩이 켜지지 않았습니다");

		context.runOnClient(minecraft -> Inputs.mouseClicked(Game.screen(), card[0] + 20, card[1] + 28, Keys.MOUSE_LEFT));
		context.waitForScreen(ModuleSettingsScreen.class);
		context.takeScreenshot("settings-freelook");
		context.clickScreenButton("gui.done");
		context.waitForScreen(CafeteriaScreen.class);

		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.ZOOM));
		context.takeScreenshot("settings-zoom");
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.HITBOX));
		context.takeScreenshot("settings-hitbox");
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.KEYSTROKES));
		context.takeScreenshot("settings-keystrokes");
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.NO_FOG));
		context.takeScreenshot("settings-no-fog");
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.HEALTH_BAR));
		context.takeScreenshot("settings-health-bar");

		context.setScreen(() -> null);
		context.waitFor(minecraft -> Game.screen() == null);
	}

	/** openMenuAt 이 돌려준 카드의 "설정 ›" 자리에서 그 글자 색(흐린 글자, 0x9A9A9A)인 픽셀 수. 커서가 카드 위에 있으면 강조색이 되므로 먼저 치운다. */
	static int hintPixels(ClientGameTestContext context, int[] card) {
		context.getInput().setCursorPos(2, 2);
		int right = context.computeOnClient(minecraft -> ((CafeteriaScreen) Game.screen()).cardWidth()) + card[0] - 8;
		int width = context.computeOnClient(minecraft -> minecraft.font.width(Component.translatable("cafeteria.screen.settings")));
		return pixelsOf(context, readImage(context.takeScreenshot("menu-card-hint")), new int[] {right - width, card[1] + 22, width, 9}, 0x9A9A9A);
	}

	/** 카드의 스위치 왼쪽에 켜짐(강조색)·꺼짐(회색) 글자가 있다. 전체 스위치를 끄면 카드가 흐려지지만 글자와 스위치는 저장된 값 그대로다. */
	static void testCardStateText(ClientGameTestContext context, TestInput input) {
		int[] card = openMenuAt(context, Modules.FREELOOK);
		input.setCursorPos(2, 2);
		int width = context.computeOnClient(minecraft -> Math.max(minecraft.font.width(Component.translatable("cafeteria.screen.on")), minecraft.font.width(Component.translatable("cafeteria.screen.off"))));
		int[] text = {card[2] - SwitchButton.TRACK_WIDTH / 2 - SwitchButton.TEXT_GAP - width, card[1] + 7, width, 9};
		BufferedImage on = readImage(context.takeScreenshot("menu-card-on"));
		context.runOnClient(minecraft -> Modules.FREELOOK.setEnabled(false));
		BufferedImage off = readImage(context.takeScreenshot("menu-card-off"));
		context.runOnClient(minecraft -> {
			Modules.FREELOOK.setEnabled(true);
			MasterSwitch.set(false);
		});
		BufferedImage master = readImage(context.takeScreenshot("menu-card-master-off"));
		context.runOnClient(minecraft -> MasterSwitch.set(true));
		context.setScreen(() -> null);

		int accent = Palette.ACCENT & 0xFFFFFF;
		check(pixelsOf(context, on, text, accent) > 20 && pixelsOf(context, on, text, 0x8A8A8A) == 0, "켜진 카드의 스위치 옆에 켜짐 글자가 없습니다: " + pixelsOf(context, on, text, accent) + "픽셀");
		check(pixelsOf(context, off, text, 0x8A8A8A) > 20 && pixelsOf(context, off, text, accent) == 0, "꺼진 카드의 스위치 옆에 꺼짐 글자가 없습니다: " + pixelsOf(context, off, text, 0x8A8A8A) + "픽셀");
		int plain = rgbAt(context, on, card[0] + 5, card[1] + 3);
		int dimmed = rgbAt(context, master, card[0] + 5, card[1] + 3);
		check((dimmed & 0xFF) <= (plain & 0xFF) - 8, "전체 스위치를 껐는데 카드가 흐려지지 않았습니다: " + Integer.toHexString(plain) + " → " + Integer.toHexString(dimmed));
		check(pixelsOf(context, master, text, dimmed) == pixelsOf(context, on, text, plain),
			"전체 스위치를 껐더니 카드의 켜짐 글자가 달라졌습니다: 바탕 " + pixelsOf(context, on, text, plain) + " → " + pixelsOf(context, master, text, dimmed) + "픽셀");
		int track = rgbAt(context, master, card[2] - 8, card[1] + 12);
		check((track >> 16 & 0xFF) > (track & 0xFF) + 30, "전체 스위치를 껐더니 켜진 스위치의 강조색이 사라졌습니다: " + Integer.toHexString(track));
	}

	/** 카드의 둘째 줄에 설명이 다 보이면 툴팁이 없고, 잘렸거나 "키 없음"에 자리를 내줬으면 커서를 올렸을 때 설명 전체가 나온다. 잠긴 카드는 잠긴 까닭이 나온다. */
	static void testCardTooltip(ClientGameTestContext context, TestInput input) {
		openMenuAt(context, Modules.FREELOOK);
		String noKey = context.computeOnClient(minecraft -> Component.translatable("cafeteria.macro.no_key").getString());
		List<String> cut = new ArrayList<>();

		for (int i = 0; i < Modules.ALL.size(); i++) {
			int index = i;
			Module module = Modules.ALL.get(i);
			String[] shown = context.computeOnClient(minecraft -> {
				CafeteriaScreen screen = (CafeteriaScreen) Game.screen();
				Component tooltip = screen.cardTooltip(index);
				return new String[] {screen.cardNote(index), tooltip == null ? null : tooltip.getString(), module.description().getString(), module.isLocked() ? Component.translatable(module.lockedReason() + ".desc").getString() : null};
			});

			if (shown[3] != null) {
				check(shown[3].equals(shown[1]), "잠긴 " + module.id() + " 카드의 툴팁이 잠긴 까닭이 아닙니다: " + shown[1]);
			} else if (shown[0].equals(shown[2])) {
				check(shown[1] == null, module.id() + " 카드는 설명이 다 보이는데 툴팁이 있습니다: " + shown[1]);
			} else if (shown[0].equals(noKey)) {
				check(shown[2].equals(shown[1]), "\"" + noKey + "\" 이 적힌 " + module.id() + " 카드의 툴팁이 설명이 아닙니다: " + shown[1]);
			} else {
				cut.add(module.id());
				check(shown[0].endsWith("…") && shown[2].equals(shown[1]), module.id() + " 카드는 설명이 잘렸는데(" + shown[0] + ") 툴팁이 설명 전체가 아닙니다: " + shown[1]);
			}
		}

		check(!cut.isEmpty() && cut.size() < Modules.ALL.size(), "설명이 잘린 카드와 다 보이는 카드가 둘 다 있어야 합니다 (이 검사의 전제): " + cut);
		Module first = Modules.ALL.stream().filter(module -> module.id().equals(cut.get(0))).findFirst().orElseThrow();
		int[] card = openMenuAt(context, first);
		input.setCursorPos(2, 2);
		context.waitTicks(2);
		int plain = tooltipFramePixels(readImage(context.takeScreenshot("menu-card-no-tooltip")));
		int scale = context.computeOnClient(minecraft -> (int) minecraft.getWindow().getGuiScale());
		input.setCursorPos((card[0] + 60) * scale, (card[1] + 26) * scale);
		context.waitTicks(2);
		int hovered = tooltipFramePixels(readImage(context.takeScreenshot("menu-card-tooltip")));
		check(hovered >= plain + 300, "설명이 잘린 " + first.id() + " 카드에 커서를 올렸는데 툴팁이 뜨지 않았습니다: " + plain + " → " + hovered + "픽셀");
		input.setCursorPos(2, 2);
		context.setScreen(() -> null);
	}

	/** 설정 이름으로만 찾은 카드는 둘째 줄에 어느 설정인지 적는다. 이름이나 설명으로 찾은 카드는 설명 그대로다. */
	static void testCardMatchedSetting(ClientGameTestContext context) {
		openMenuAt(context, Modules.FREELOOK);
		String[] notes = context.computeOnClient(minecraft -> {
			CafeteriaScreen screen = (CafeteriaScreen) Game.screen();
			screen.setQuery("전환 속도");
			String setting = screen.cardModule(0).id() + " " + screen.cardNote(0);
			screen.setQuery("줌");
			int zoom = 0;

			while (screen.cardModule(zoom) != Modules.ZOOM) {
				zoom++;
			}

			return new String[] {setting, screen.cardNote(zoom), Modules.ZOOM.description().getString()};
		});
		check(notes[0].equals("zoom 설정: 전환 속도"), "\"전환 속도\" 로 찾은 줌 카드에 걸린 설정이 적히지 않았습니다: " + notes[0]);
		check(notes[2].startsWith(notes[1].replace("…", "")), "이름으로 찾은 줌 카드의 둘째 줄이 설명이 아닙니다: " + notes[1]);
		check(CafeteriaScreen.matchedSetting(Modules.ZOOM, "전환속도") == Modules.ZOOM.speed && CafeteriaScreen.matchedSetting(Modules.ZOOM, "줌") == null
			&& CafeteriaScreen.matchedSetting(Modules.ZOOM, "없는글자xyz") == null && CafeteriaScreen.matchedSetting(Modules.ZOOM, "") == null, "걸린 설정을 잘못 골랐습니다");
		context.setScreen(() -> null);
	}

	/**
	 * 제목 옆의 전체 스위치는 카드와 같은 모양의 스위치(SwitchButton)다. 누르면 전체 스위치가 꺼지고 파일에도 남는다. 다시 누르면 켜진다.
	 * 내레이션과 테스트가 읽는 글은 "Cafeteria: 켜짐" 그대로이고, 스위치 바탕의 가운데는 켜지면 강조색, 꺼지면 꺼진 스위치 색이다
	 * (손잡이는 바탕의 왼쪽 끝이나 오른쪽 끝에 있어 가운데를 덮지 않는다). 제목을 감추는 좁은 패널(폭 360 미만)에서는 스위치 왼쪽에 "Cafeteria" 를 적는다.
	 */
	static void testMasterSwitchButton(ClientGameTestContext context) {
		openMenuAt(context, Modules.FREELOOK);
		context.getInput().setCursorPos(2, 2);
		check(context.computeOnClient(minecraft -> {
			SwitchButton master = ((CafeteriaScreen) Game.screen()).masterSwitch();
			return master != null && Game.screen().children().contains(master);
		}), "전체 스위치가 화면에 있는 스위치(SwitchButton)가 아닙니다");
		int[] center = context.computeOnClient(minecraft -> ((CafeteriaScreen) Game.screen()).masterSwitchCenter());

		for (boolean on : new boolean[] {false, true}) {
			clickAt(context, center[0], center[1]);
			check(MasterSwitch.isOn() == on, "전체 스위치를 눌렀는데 " + (on ? "켜지지" : "꺼지지") + " 않았습니다");
			String text = "Cafeteria: " + (on ? "켜짐" : "꺼짐");
			String[] shown = context.computeOnClient(minecraft -> {
				SwitchButton master = ((CafeteriaScreen) Game.screen()).masterSwitch();
				return new String[] {master.getMessage().getString(), String.valueOf(master.on())};
			});
			check(shown[0].equals(text) && shown[1].equals(String.valueOf(on)), "전체 스위치의 글이 \"" + shown[0] + "\", 켜짐 " + shown[1] + " 입니다 (기대 \"" + text + "\")");
			int[] track = context.computeOnClient(minecraft -> {
				SwitchButton master = ((CafeteriaScreen) Game.screen()).masterSwitch();
				return new int[] {master.getX() + master.getWidth() - 12, master.getY() + master.getHeight() / 2};
			});
			int color = rgbAt(context, readImage(context.takeScreenshot("menu-master-" + (on ? "on" : "off"))), track[0], track[1]);
			int expected = (on ? Palette.ACCENT : Palette.SWITCH_OFF) & 0xFFFFFF;
			check(near(color, expected, 4), "전체 스위치 바탕의 가운데가 " + Integer.toHexString(color) + " 입니다 (기대 " + Integer.toHexString(expected) + ")");

			try {
				JsonObject root = com.google.gson.JsonParser.parseString(Files.readString(FabricLoader.getInstance().getConfigDir().resolve("cafeteria.json"), StandardCharsets.UTF_8)).getAsJsonObject();
				check(root.get("enabled").getAsBoolean() == on, "전체 스위치를 눌렀는데 설정 파일의 값이 그대로입니다: " + root.get("enabled"));
			} catch (java.io.IOException e) {
				throw new AssertionError("설정 파일을 읽을 수 없습니다", e);
			}
		}

		context.setScreen(() -> null);
		withGuiSize(context, context.getInput(), 320, 240, () -> {
			openMenuAt(context, Modules.FREELOOK);
			context.getInput().setCursorPos(2, 2);
			// 패널 왼쪽 안쪽(첫 카드의 왼쪽 끝)부터 스위치 왼쪽 끝까지.
			int[] label = context.computeOnClient(minecraft -> {
				CafeteriaScreen screen = (CafeteriaScreen) Game.screen();
				SwitchButton master = screen.masterSwitch();
				return new int[] {screen.cardX(0), master.getY(), master.getX() - screen.cardX(0), master.getHeight()};
			});
			int white = whitePixels(context, readImage(context.takeScreenshot("menu-master-narrow")), label);
			check(white > 20, "패널이 좁은데 전체 스위치 왼쪽에 \"Cafeteria\" 가 없습니다: " + Arrays.toString(label) + " 의 흰 픽셀 " + white);
			context.setScreen(() -> null);
		});
	}

	/** 패널의 크기와 [완료] 의 자리는 어느 탭에서도, 검색 중에도 같다. 검색하는 동안에는 탭을 강조하지 않는다. */
	static void testMenuPanelSize(ClientGameTestContext context) {
		openMenuAt(context, Modules.FREELOOK);
		int[] done = buttonBox(context, "gui.done");
		int[] list = menuList(context);

		for (CafeteriaScreen.Tab tab : CafeteriaScreen.Tab.values()) {
			context.runOnClient(minecraft -> ((CafeteriaScreen) Game.screen()).selectTab(tab));
			check(Arrays.equals(buttonBox(context, "gui.done"), done) && Arrays.equals(menuList(context), list), tab + " 탭에서 패널 크기가 달라졌습니다: [완료] " + Arrays.toString(done) + " → " + Arrays.toString(buttonBox(context, "gui.done")));
			check(tabUnderline(context) > 0, tab + " 탭을 골랐는데 강조된 탭이 없습니다");
		}

		context.runOnClient(minecraft -> ((CafeteriaScreen) Game.screen()).setQuery("표시"));
		check(Arrays.equals(buttonBox(context, "gui.done"), done) && Arrays.equals(menuList(context), list), "검색했더니 패널 크기가 달라졌습니다");
		check(tabUnderline(context) == 0, "검색 중인데 탭이 강조돼 있습니다: " + tabUnderline(context) + "픽셀");
		context.runOnClient(minecraft -> ((CafeteriaScreen) Game.screen()).setQuery(""));
		check(tabUnderline(context) > 0, "검색을 지웠는데 강조된 탭이 없습니다");
		context.setScreen(() -> null);
	}

	/** 카드 목록이 보이는 곳의 {위, 아래}. */
	static int[] menuList(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> new int[] {((CafeteriaScreen) Game.screen()).listTop(), ((CafeteriaScreen) Game.screen()).listBottom()});
	}

	/** 탭 줄의 밑줄 자리에서 강조색인 픽셀 수. */
	static int tabUnderline(ClientGameTestContext context) {
		int y = context.computeOnClient(minecraft -> ((CafeteriaScreen) Game.screen()).tabCenter(0)[1]) + 7;
		int width = context.computeOnClient(minecraft -> Game.screen().width);
		return pixelsOf(context, readImage(context.takeScreenshot("menu-tab-underline")), new int[] {0, y, width, 2}, Palette.ACCENT & 0xFFFFFF);
	}

	/**
	 * 목록 화면의 움직임. 게임 테스트는 움직임을 끈 채로 돌고 이 검사만 켠다. 누른 바로 뒤의 시각에서 시계를 멈춰 (PairHelpers.screenshotAt) 찍는다:
	 * +20 ms 는 움직이는 중이고(움직임은 120~150 ms), +250 ms 는 끝난 뒤다. 시각은 누른 것과 같은 클라이언트 작업 안에서 읽으므로 화면이 적어 둔 시각과
	 * 몇 ms 안에서 같고, 그림은 멈춘 시계로만 정해지므로 CI 의 느린 프레임에 흔들리지 않는다. 움직임을 끈 그림과 견주는 곳은 불투명한 카드와 밑줄만 본다.
	 * - 목록을 열면(세부 화면에서 돌아올 때도) 패널 위 끝이 제자리보다 6픽셀 안에서 아래였다가 제자리로 오고, 전체 스위치도 패널과 같이 움직인다.
	 * - 카드 스위치를 누르면 손잡이가 양 끝 사이에 있다가 끝 자리로 가고, 끝난 그림은 움직임을 끈 그림과 같다. 손잡이가 움직이는 중에 다른 카드의 스위치를 누르면 그 카드도 바뀐다.
	 * - 탭을 바꾸면 밑줄 한 줄이 두 탭 사이에 있다가 새 탭 아래(움직임을 끈 그림과 같은 자리)로 간다.
	 */
	static void testMotion(ClientGameTestContext context, TestInput input) {
		CafeteriaScreen.forgetPlace();
		input.setCursorPos(2, 2);
		boolean freelook = context.computeOnClient(minecraft -> Modules.FREELOOK.isSwitchedOn());
		boolean zoom = context.computeOnClient(minecraft -> Modules.ZOOM.isSwitchedOn());
		int[] cards = {Modules.ALL.indexOf(Modules.FREELOOK), Modules.ALL.indexOf(Modules.ZOOM)};
		// 움직임을 끈 제자리: 패널 위 끝, 전체 스위치 바탕의 가운데 X, 탭 밑줄의 줄과 첫 탭 아래의 밑줄.
		context.setScreen(() -> new CafeteriaScreen(null));
		int[] rest = context.computeOnClient(minecraft -> {
			CafeteriaScreen screen = (CafeteriaScreen) Game.screen();
			SwitchButton master = screen.masterSwitch();
			return new int[] {master.getX() + master.getWidth() - 12, screen.tabCenter(0)[1] + 7};
		});
		BufferedImage restImage = readImage(context.takeScreenshot("motion-rest"));
		int restTop = panelTop(context, restImage);
		int[] firstTab = accentSpan(context, restImage, rest[1]);
		check(restTop > 0 && firstTab[2] > 0, "움직임을 끈 목록에서 패널 위쪽 강조선(" + restTop + ")이나 첫 탭의 밑줄(" + Arrays.toString(firstTab) + ")을 찾지 못했습니다");
		// 세부 화면의 제자리: 패널 위 끝, 제목 줄 스위치(켜 둔다) 바탕의 가운데 X, [완료] 의 y.
		context.runOnClient(minecraft -> Modules.ZOOM.setEnabled(true));
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.ZOOM));
		int detailTop = panelTop(context, readImage(context.takeScreenshot("motion-detail-rest")));
		int detailSwitchX = context.computeOnClient(minecraft -> {
			AbstractWidget enabled = ((ModuleSettingsScreen) Game.screen()).enabledButton();
			return enabled.getX() + enabled.getWidth() - SwitchButton.TRACK_WIDTH / 2;
		});
		int detailDoneY = buttonBox(context, "gui.done")[1];
		check(detailTop > 0, "움직임을 끈 세부 화면에서 패널 위쪽 강조선을 찾지 못했습니다");
		context.runOnClient(minecraft -> Modules.ZOOM.setEnabled(zoom));
		context.setScreen(() -> null);
		context.runOnClient(minecraft -> Motion.setEnabled(true));

		try {
			long opened = context.computeOnClient(minecraft -> {
				Game.setScreen(new CafeteriaScreen(null));
				return Motion.now();
			});
			checkOpening(context, "열 때", "motion-open", opened, restTop, rest[0]);

			context.runOnClient(minecraft -> Game.setScreen(new ModuleSettingsScreen(Game.screen(), Modules.FREELOOK)));
			long back = context.computeOnClient(minecraft -> {
				Game.screen().onClose();
				return Motion.now();
			});
			check(onScreen(context, CafeteriaScreen.class), "세부 화면을 닫았는데 목록으로 돌아오지 않았습니다");
			checkOpening(context, "세부 화면에서 돌아올 때", "motion-back", back, restTop, rest[0]);

			// 카드 스위치: 프리룩을 누르고, 그 손잡이가 움직이는 동안(같은 작업 안에서) 줌도 누른다. 시각은 카드마다 누른 바로 뒤에 읽는다:
			// 줌을 누르는 일(설정 저장, 화면 다시 놓기)이 오래 걸리면 줌을 누른 뒤의 시각으로는 프리룩의 손잡이가 이미 끝에 가 있다.
			context.waitFor(minecraft -> Motion.now() >= back + 250);
			long[] switched = context.computeOnClient(minecraft -> {
				CafeteriaScreen screen = (CafeteriaScreen) Game.screen();
				long[] at = new long[cards.length];

				for (int i = 0; i < cards.length; i++) {
					Inputs.mouseClicked(screen, screen.switchCenterX(cards[i]), screen.cardY(cards[i]) + 12, Keys.MOUSE_LEFT);
					Inputs.mouseReleased(screen, screen.switchCenterX(cards[i]), screen.cardY(cards[i]) + 12, Keys.MOUSE_LEFT);
					at[i] = Motion.now();
				}

				return at;
			});
			check(switched[1] - switched[0] < Motion.SWITCH, "프리룩을 누르고 줌을 누르기까지 " + (switched[1] - switched[0]) + " ms 가 걸려서 손잡이가 움직이는 중에 누른 것을 잴 수 없습니다 ("
				+ Motion.SWITCH + " ms 안이어야 합니다)");
			boolean[] now = context.computeOnClient(minecraft -> new boolean[] {Modules.FREELOOK.isSwitchedOn(), Modules.ZOOM.isSwitchedOn()});
			check(now[0] != freelook && now[1] != zoom, "프리룩의 손잡이가 움직이는 중에 누른 줌 카드가 바뀌지 않았습니다: 프리룩 " + freelook + " → " + now[0] + ", 줌 " + zoom + " → " + now[1]);
			BufferedImage[] moving = new BufferedImage[cards.length];

			for (int i = 0; i < cards.length; i++) {
				moving[i] = readImage(screenshotAt(context, "motion-switch-early-" + i, switched[i] + 20));
			}

			BufferedImage settled = readImage(screenshotAt(context, "motion-switch-late", switched[1] + 250));
			context.runOnClient(minecraft -> Motion.setEnabled(false));
			BufferedImage still = readImage(context.takeScreenshot("motion-switch-off"));
			context.runOnClient(minecraft -> Motion.setEnabled(true));
			// 카드 {왼쪽, 위, 폭, 높이} 와 스위치 바탕의 {왼쪽, 위}. 시계를 되돌린 뒤라 패널은 제자리다.
			int[][] boxes = context.computeOnClient(minecraft -> {
				CafeteriaScreen screen = (CafeteriaScreen) Game.screen();
				int[][] found = new int[cards.length][];

				for (int i = 0; i < cards.length; i++) {
					found[i] = new int[] {screen.cardX(cards[i]), screen.cardY(cards[i]), screen.cardWidth(), 35, screen.switchCenterX(cards[i]) - 12, screen.cardY(cards[i]) + 6};
				}

				return found;
			});

			for (int i = 0; i < cards.length; i++) {
				Module module = Modules.ALL.get(cards[i]);
				int[] box = boxes[i];
				boolean on = now[i];
				int early = knobLeft(context, moving[i], box[4], box[5]);
				int late = knobLeft(context, settled, box[4], box[5]);
				check(early > box[4] + 1 && early < box[4] + 13, module.id() + " 카드의 스위치를 누른 직후 손잡이(왼쪽 끝 " + early + ")가 양 끝(" + (box[4] + 1) + ", " + (box[4] + 13) + ") 사이에 있지 않습니다");
				check(late == box[4] + (on ? 13 : 1), module.id() + " 카드의 스위치를 누르고 0.25초 뒤 손잡이(왼쪽 끝 " + late + ")가 " + (on ? "켜짐" : "꺼짐") + " 자리에 있지 않습니다");
				int changed = mismatchedPixels(context, settled, still, box);
				check(changed == 0, module.id() + " 카드의 스위치를 누르고 0.25초 뒤의 그림이 움직임을 끈 그림과 " + changed + "픽셀 다릅니다");
			}

			// 탭 밑줄: "전체" 에서 "전투" 로.
			int[][] tabs = context.computeOnClient(minecraft -> new int[][] {((CafeteriaScreen) Game.screen()).tabCenter(0), ((CafeteriaScreen) Game.screen()).tabCenter(1)});
			long tabbed = context.computeOnClient(minecraft -> {
				Inputs.mouseClicked(Game.screen(), tabs[1][0], tabs[1][1], Keys.MOUSE_LEFT);
				Inputs.mouseReleased(Game.screen(), tabs[1][0], tabs[1][1], Keys.MOUSE_LEFT);
				return Motion.now();
			});
			check(context.computeOnClient(minecraft -> ((CafeteriaScreen) Game.screen()).tab()) == CafeteriaScreen.Tab.COMBAT, "둘째 탭을 눌렀는데 전투 탭이 아닙니다");
			int[] middle = accentSpan(context, readImage(screenshotAt(context, "motion-tab-early", tabbed + 20)), rest[1]);
			int[] end = accentSpan(context, readImage(screenshotAt(context, "motion-tab-late", tabbed + 250)), rest[1]);
			context.runOnClient(minecraft -> Motion.setEnabled(false));
			int[] newTab = accentSpan(context, readImage(context.takeScreenshot("motion-tab-off")), rest[1]);
			double center = (middle[0] + middle[1] + 1) / 2.0;
			check(middle[2] == middle[1] - middle[0] + 1 && middle[2] <= Math.max(firstTab[2], newTab[2]) + 1,
				"탭을 바꾼 직후 밑줄이 한 줄이 아닙니다: " + Arrays.toString(middle) + " (첫 탭 " + Arrays.toString(firstTab) + ", 새 탭 " + Arrays.toString(newTab) + ")");
			check(center > tabs[0][0] + 1 && center < tabs[1][0] - 1, "탭을 바꾼 직후 밑줄의 가운데(" + center + ")가 두 탭의 가운데(" + tabs[0][0] + ", " + tabs[1][0] + ") 사이에 있지 않습니다");
			check(Arrays.equals(end, newTab), "탭을 바꾸고 0.25초 뒤 밑줄 " + Arrays.toString(end) + " 이 움직임을 끈 그림의 밑줄 " + Arrays.toString(newTab) + " 과 다릅니다");
			context.runOnClient(minecraft -> Motion.setEnabled(true));

			// 전체 스위치의 손잡이도 카드처럼 움직인다. 끈 것은 바로 다시 켠다.
			int[] master = context.computeOnClient(minecraft -> {
				SwitchButton button = ((CafeteriaScreen) Game.screen()).masterSwitch();
				return new int[] {button.getX() + button.getWidth() - SwitchButton.TRACK_WIDTH, button.getY() + (button.getHeight() - SwitchButton.TRACK_HEIGHT) / 2};
			});
			long flipped = context.computeOnClient(minecraft -> {
				Inputs.press(((CafeteriaScreen) Game.screen()).masterSwitch());
				return Motion.now();
			});

			try {
				int early = knobLeft(context, readImage(screenshotAt(context, "motion-master-early", flipped + 20)), master[0], master[1]);
				int late = knobLeft(context, readImage(screenshotAt(context, "motion-master-late", flipped + 250)), master[0], master[1]);
				check(early > master[0] + 1 && early < master[0] + 13 && late == master[0] + 1,
					"전체 스위치를 끈 직후 손잡이(왼쪽 끝 " + early + ")가 양 끝(" + (master[0] + 1) + ", " + (master[0] + 13) + ") 사이에 있지 않거나 0.25초 뒤(" + late + ")에 꺼짐 자리가 아닙니다");
			} finally {
				context.runOnClient(minecraft -> Inputs.press(((CafeteriaScreen) Game.screen()).masterSwitch()));
			}

			check(context.computeOnClient(minecraft -> MasterSwitch.isOn()), "전체 스위치를 다시 켜지 못했습니다");

			// 목록의 휠 한 칸: 새 자리로 미끄러진다. 처음부터 다시 연 "전체" 탭에서 잰다 (열 때의 움직임은 끈 채로 연다).
			context.runOnClient(minecraft -> Motion.setEnabled(false));
			CafeteriaScreen.forgetPlace();
			context.setScreen(() -> new CafeteriaScreen(null));
			context.runOnClient(minecraft -> Motion.setEnabled(true));
			waitOpened(context);
			int[] list = menuList(context);
			int listX = context.computeOnClient(minecraft -> Game.screen().width / 2);
			checkWheelSlide(context, "목록", "motion-list-wheel", minecraft -> ((CafeteriaScreen) Game.screen()).scrollBar(), listX, (list[0] + list[1]) / 2.0);

			// 세부 화면 (2.5.1): 열 때 패널이 6픽셀 아래에서 올라오고, 제목 줄의 스위치도 같이 움직인다.
			context.runOnClient(minecraft -> Modules.ZOOM.setEnabled(true));
			long detail = context.computeOnClient(minecraft -> {
				Game.setScreen(new ModuleSettingsScreen(null, Modules.ZOOM));
				return Motion.now();
			});
			checkOpening(context, "세부 화면을 열 때", "motion-detail-open", detail, detailTop, detailSwitchX);
			checkRowSwitchMotion(context, detail);

			// 패널이 올라오는 중에 [완료] 를 누르면 닫힌다 (입력은 움직임을 기다리지 않는다).
			int[] closing = context.computeOnClient(minecraft -> {
				Game.setScreen(new ModuleSettingsScreen(null, Modules.ZOOM));
				String done = Component.translatable("gui.done").getString();

				for (var child : Game.screen().children()) {
					if (child instanceof AbstractButton button && button.getMessage().getString().equals(done)) {
						int y = button.getY();
						Inputs.mouseClicked(Game.screen(), button.getX() + 5, y + 5, Keys.MOUSE_LEFT);
						return new int[] {y, Game.screen() == null ? 1 : 0};
					}
				}

				return new int[] {-1, 0};
			});
			check(closing[0] > detailDoneY, "열자마자 [완료] 가 제자리(" + detailDoneY + ")에 있습니다: " + closing[0] + " (패널이 올라오는 중이어야 합니다)");
			check(closing[1] == 1, "세부 화면이 올라오는 중에 [완료] 를 눌렀는데 닫히지 않았습니다");

			// 움직이는 중에 GUI 배율을 바꾸면 다음 그림의 패널은 제자리다 (바뀐 크기로 다시 놓으면서 움직임을 끝낸다).
			int option = context.computeOnClient(minecraft -> minecraft.options.guiScale().get());
			int other = context.computeOnClient(minecraft -> (int) minecraft.getWindow().getGuiScale()) == 2 ? 3 : 2;
			long rescaled = context.computeOnClient(minecraft -> {
				Game.setScreen(new ModuleSettingsScreen(null, Modules.ZOOM));
				setGuiScale(minecraft, other);
				return Motion.now();
			});

			try {
				int early = panelTop(context, readImage(screenshotAt(context, "motion-detail-rescaled-early", rescaled + 20)));
				int late = panelTop(context, readImage(screenshotAt(context, "motion-detail-rescaled-late", rescaled + 250)));
				check(early > 0 && early == late, "움직이는 중에 GUI 배율을 바꿨는데 다음 그림의 패널(위 끝 " + early + ")이 제자리(" + late + ")가 아닙니다");
			} finally {
				context.runOnClient(minecraft -> setGuiScale(minecraft, option));
			}

			// 세부 화면의 휠 한 칸: 넘치는 본문(체력바)이 새 자리로 미끄러진다.
			context.runOnClient(minecraft -> Motion.setEnabled(false));
			context.setScreen(() -> new ModuleSettingsScreen(null, Modules.HEALTH_BAR));
			context.runOnClient(minecraft -> Motion.setEnabled(true));
			waitOpened(context);
			int[] body = context.computeOnClient(minecraft -> ((PanelScreen) Game.screen()).bodyBounds());
			checkWheelSlide(context, "세부 화면", "motion-detail-wheel", minecraft -> ((PanelScreen) Game.screen()).scrollThumb(), body[0] + body[2] / 2.0, body[1] + body[3] / 2.0);
			HudTests.checkHelpUnfold(context, input);
		} finally {
			context.runOnClient(minecraft -> Motion.setEnabled(false));
		}

		context.setScreen(() -> null);
		context.runOnClient(minecraft -> {
			Modules.FREELOOK.setEnabled(freelook);
			Modules.ZOOM.setEnabled(zoom);
			ConfigManager.save();
		});
		CafeteriaScreen.forgetPlace();
	}

	/**
	 * 열린 화면을 휠로 아래로 한 칸 굴린 직후(+20 ms)와 0.25초 뒤의 스크롤 막대 위 끝을 본다 (thumb 은 굴리기 전의 막대 {x, y, 폭, 높이}).
	 * 막대는 처음 자리와 끝 자리 사이에 있다가 끝 자리로 간다.
	 */
	static void checkWheelSlide(ClientGameTestContext context, String what, String name, java.util.function.Function<Minecraft, int[]> thumb, double x, double y) {
		int[] before = context.computeOnClient(thumb::apply);
		long wheeled = context.computeOnClient(minecraft -> {
			Inputs.mouseScrolled(Game.screen(), x, y, -1);
			return Motion.now();
		});
		int early = accentBelow(context, readImage(screenshotAt(context, name + "-early", wheeled + 20)), before[0] + 2, before[1]);
		int late = accentBelow(context, readImage(screenshotAt(context, name + "-late", wheeled + 250)), before[0] + 2, before[1]);
		check(late > before[1] && early > before[1] && early < late,
			what + ": 휠 한 칸을 굴린 직후 스크롤 막대(위 끝 " + early + ")가 처음 자리(" + before[1] + ")와 끝 자리(" + late + ") 사이에 있지 않습니다");
	}

	/**
	 * 열린 세부 화면(줌, at 에 열었다)의 설정 줄 스위치(부드러운 줌)는 카드와 같은 규칙으로 움직인다: 누른 직후 손잡이가 양 끝 사이에 있고,
	 * 0.25초 뒤에는 끝 자리이며 움직임을 끈 그림과 같다. 바꾼 값은 되돌린다.
	 */
	static void checkRowSwitchMotion(ClientGameTestContext context, long at) {
		context.waitFor(minecraft -> Motion.now() >= at + 250);
		String id = Modules.ZOOM.smooth.id();
		boolean before = context.computeOnClient(minecraft -> Modules.ZOOM.smooth.get());
		// 스위치 바탕의 {왼쪽, 위} 와 위젯 {x, y, 폭, 높이}.
		int[] track = context.computeOnClient(minecraft -> {
			AbstractWidget widget = ((ModuleSettingsScreen) Game.screen()).settingWidget(id);
			return new int[] {Widgets.right(widget) - SwitchButton.TRACK_WIDTH, widget.getY() + (widget.getHeight() - SwitchButton.TRACK_HEIGHT) / 2,
				widget.getX(), widget.getY(), widget.getWidth(), widget.getHeight()};
		});
		long pressed = context.computeOnClient(minecraft -> {
			Inputs.mouseClicked(Game.screen(), track[0] + 12, track[1] + 6, Keys.MOUSE_LEFT);
			Inputs.mouseReleased(Game.screen(), track[0] + 12, track[1] + 6, Keys.MOUSE_LEFT);
			return Motion.now();
		});

		try {
			check(context.computeOnClient(minecraft -> Modules.ZOOM.smooth.get()) != before, "세부 화면에서 설정 줄의 스위치를 눌렀는데 값이 바뀌지 않았습니다");
			BufferedImage early = readImage(screenshotAt(context, "motion-row-switch-early", pressed + 20));
			BufferedImage late = readImage(screenshotAt(context, "motion-row-switch-late", pressed + 250));
			context.runOnClient(minecraft -> Motion.setEnabled(false));
			BufferedImage still = readImage(context.takeScreenshot("motion-row-switch-off"));
			context.runOnClient(minecraft -> Motion.setEnabled(true));
			int earlyKnob = knobLeft(context, early, track[0], track[1]);
			int lateKnob = knobLeft(context, late, track[0], track[1]);
			check(earlyKnob > track[0] + 1 && earlyKnob < track[0] + 13, "설정 줄의 스위치를 누른 직후 손잡이(왼쪽 끝 " + earlyKnob + ")가 양 끝(" + (track[0] + 1) + ", " + (track[0] + 13) + ") 사이에 있지 않습니다");
			check(lateKnob == track[0] + (before ? 1 : 13), "설정 줄의 스위치를 누르고 0.25초 뒤 손잡이(왼쪽 끝 " + lateKnob + ")가 끝 자리에 있지 않습니다");
			int changed = mismatchedPixels(context, late, still, new int[] {track[2], track[3], track[4], track[5]});
			check(changed == 0, "설정 줄의 스위치를 누르고 0.25초 뒤의 그림이 움직임을 끈 그림과 " + changed + "픽셀 다릅니다");
		} finally {
			context.runOnClient(minecraft -> Modules.ZOOM.smooth.set(before));
		}
	}

	/**
	 * 움직임을 끈 채로 연 화면도 연 시각은 적어 두므로, 움직임을 켠 직후에는 남은 올라오기가 그려진다 (게임에서는 움직임이 늘 켜져 있다).
	 * 휠의 미끄러짐만 재려면 그것이 끝날 때까지 기다린다.
	 */
	static void waitOpened(ClientGameTestContext context) {
		long now = context.computeOnClient(minecraft -> Motion.now());
		context.waitFor(minecraft -> Motion.now() >= now + Motion.OPEN + 50);
	}

	/** 목록이 열린 시각 at 에서 +20 ms 와 +250 ms 의 패널 위 끝과 전체 스위치 바탕의 위 끝 (switchX 줄에서 처음 강조색인 곳)을 본다. */
	static void checkOpening(ClientGameTestContext context, String what, String name, long at, int restTop, int switchX) {
		BufferedImage early = readImage(screenshotAt(context, name + "-early", at + 20));
		BufferedImage late = readImage(screenshotAt(context, name + "-late", at + 250));
		int earlyTop = panelTop(context, early);
		int lateTop = panelTop(context, late);
		check(earlyTop > restTop && earlyTop <= restTop + 6 && lateTop == restTop,
			what + " 패널 위 끝이 직후 " + earlyTop + ", 0.25초 뒤 " + lateTop + " 입니다 (제자리 " + restTop + ". 직후에는 6픽셀 안에서 아래여야 합니다)");
		int earlySwitch = accentBelow(context, early, switchX, earlyTop + 2);
		int lateSwitch = accentBelow(context, late, switchX, lateTop + 2);
		check(lateSwitch > 0 && earlySwitch - lateSwitch == earlyTop - lateTop,
			what + " 전체 스위치가 패널과 함께 움직이지 않았습니다: 스위치 위 끝 " + earlySwitch + " → " + lateSwitch + ", 패널 위 끝 " + earlyTop + " → " + lateTop);
	}

	/** 스크린샷에서 패널 위쪽 강조선의 GUI y: 화면 가운데 절반의 90% 넘게 강조색인 첫 줄. 없으면 -1. */
	static int panelTop(ClientGameTestContext context, BufferedImage image) {
		int scale = context.computeOnClient(minecraft -> (int) minecraft.getWindow().getGuiScale());
		int width = image.getWidth() / scale;

		for (int y = 0; y < image.getHeight() / scale; y++) {
			int accent = 0;

			for (int x = width / 4; x < width * 3 / 4; x++) {
				if (near(image.getRGB(x * scale, y * scale), Palette.ACCENT, 4)) {
					accent++;
				}
			}

			if (accent * 10 >= (width * 3 / 4 - width / 4) * 9) {
				return y;
			}
		}

		return -1;
	}

	/** GUI 좌표 x 줄을 from 부터 내려가며 처음 강조색인 GUI y. 없으면 -1. */
	static int accentBelow(ClientGameTestContext context, BufferedImage image, int x, int from) {
		int scale = context.computeOnClient(minecraft -> (int) minecraft.getWindow().getGuiScale());

		for (int y = Math.max(0, from); y < image.getHeight() / scale; y++) {
			if (near(image.getRGB(x * scale, y * scale), Palette.ACCENT, 4)) {
				return y;
			}
		}

		return -1;
	}

	/** GUI 좌표 y 줄에서 강조색인 픽셀의 {가장 왼쪽 x, 가장 오른쪽 x, 개수} (GUI 픽셀 단위). 없으면 {-1, -1, 0}. */
	static int[] accentSpan(ClientGameTestContext context, BufferedImage image, int y) {
		int scale = context.computeOnClient(minecraft -> (int) minecraft.getWindow().getGuiScale());
		int[] span = {-1, -1, 0};

		for (int x = 0; x < image.getWidth() / scale; x++) {
			if (near(image.getRGB(x * scale, y * scale), Palette.ACCENT, 4)) {
				span[0] = span[0] < 0 ? x : span[0];
				span[1] = x;
				span[2]++;
			}
		}

		return span;
	}

	/** 스위치 바탕(왼쪽 위 trackX, trackY)의 가운데 줄에서 처음 흰 픽셀의 GUI x: 손잡이의 왼쪽 끝 (꺼짐 trackX + 1, 켜짐 trackX + 13). 없으면 -1. */
	static int knobLeft(ClientGameTestContext context, BufferedImage image, int trackX, int trackY) {
		int scale = context.computeOnClient(minecraft -> (int) minecraft.getWindow().getGuiScale());

		for (int x = trackX; x < trackX + 24; x++) {
			if (near(image.getRGB(x * scale, (trackY + 6) * scale), 0xFFFFFF, 8)) {
				return x;
			}
		}

		return -1;
	}

	/** 두 스크린샷의 GUI 좌표 상자 {x, y, 폭, 높이} 안에서 채널 차이가 8 을 넘는 픽셀 수. */
	static int mismatchedPixels(ClientGameTestContext context, BufferedImage first, BufferedImage second, int[] box) {
		int scale = context.computeOnClient(minecraft -> (int) minecraft.getWindow().getGuiScale());
		int count = 0;

		for (int y = Math.max(0, box[1] * scale); y < Math.min(first.getHeight(), (box[1] + box[3]) * scale); y++) {
			for (int x = Math.max(0, box[0] * scale); x < Math.min(first.getWidth(), (box[0] + box[2]) * scale); x++) {
				if (!near(first.getRGB(x, y), second.getRGB(x, y), 8)) {
					count++;
				}
			}
		}

		return count;
	}

	/** 목록 화면은 게임이 켜져 있는 동안 고른 탭과 스크롤을 기억한다. 검색어는 남지 않고, 검색하느라 바뀐 스크롤도 기억하지 않는다. */
	static void testMenuPlace(ClientGameTestContext context) {
		CafeteriaScreen.forgetPlace();
		context.setScreen(() -> new HudEditScreen(null));
		context.clickScreenButton("cafeteria.hud_edit.settings");
		context.waitForScreen(CafeteriaScreen.class);
		context.runOnClient(minecraft -> {
			((CafeteriaScreen) Game.screen()).selectTab(CafeteriaScreen.Tab.HUD);
			Inputs.mouseScrolled(Game.screen(), 100, 100, -2);
		});
		double scroll = context.computeOnClient(minecraft -> ((CafeteriaScreen) Game.screen()).scroll());
		check(scroll > 0, "HUD 탭이 스크롤되지 않습니다 (이 검사의 전제)");

		for (boolean search : new boolean[] {false, true}) {
			if (search) {
				context.runOnClient(minecraft -> {
					((CafeteriaScreen) Game.screen()).setQuery("표시");
					Inputs.mouseScrolled(Game.screen(), 100, 100, -1);
				});
			}

			context.clickScreenButton("gui.done");
			context.waitForScreen(HudEditScreen.class);
			context.clickScreenButton("cafeteria.hud_edit.settings");
			context.waitForScreen(CafeteriaScreen.class);
			String place = context.computeOnClient(minecraft -> {
				CafeteriaScreen screen = (CafeteriaScreen) Game.screen();
				return screen.tab() + " " + screen.scroll() + " " + screen.cardCount();
			});
			check(place.equals("HUD " + scroll + " " + Modules.HUD.size()), (search ? "검색하고 나갔다 " : "배치 화면에 다녀와 ") + "다시 열었더니 탭, 스크롤, 카드 수가 다릅니다: " + place + " (기대 HUD " + scroll + " " + Modules.HUD.size() + ")");
		}

		context.setScreen(() -> null);
		CafeteriaScreen.forgetPlace();
		context.setScreen(() -> new CafeteriaScreen(null));
		check(context.computeOnClient(minecraft -> ((CafeteriaScreen) Game.screen()).tab() == CafeteriaScreen.Tab.ALL && ((CafeteriaScreen) Game.screen()).scroll() == 0), "기억한 자리를 지웠는데 전체 탭 맨 위가 아닙니다");

		// 검색하는 동안 창을 키워서 목록이 짧아졌어도, 검색을 지웠을 때 목록의 끝을 넘어가 있지 않다.
		TestInput input = context.getInput();
		withGuiSize(context, input, 320, 180, () -> {
			context.runOnClient(minecraft -> {
				Inputs.mouseScrolled(Game.screen(), 100, 100, -100);
				((CafeteriaScreen) Game.screen()).setQuery("표시");
			});
			input.resizeWindow(640, 360);
			context.waitTicks(2);
			double[] places = context.computeOnClient(minecraft -> {
				CafeteriaScreen screen = (CafeteriaScreen) Game.screen();
				screen.setQuery("");
				double cleared = screen.scroll();
				Inputs.mouseScrolled(screen, 100, 100, 0);
				return new double[] {cleared, screen.scroll()};
			});
			check(places[0] == places[1] && places[0] > 0, "창을 키운 뒤에 검색을 지웠더니 목록이 끝을 넘어갔습니다: " + places[0] + " (끝 " + places[1] + ")");
		});
		CafeteriaScreen.forgetPlace();
		context.setScreen(() -> null);
	}

	/** 열린 화면의 첫 글자칸. */
	static net.minecraft.client.gui.components.EditBox firstEditBox(Minecraft minecraft) {
		for (var child : Game.screen().children()) {
			if (child instanceof net.minecraft.client.gui.components.EditBox box) {
				return box;
			}
		}

		throw new AssertionError("화면에 글자칸이 없습니다: " + Game.screen());
	}

	static boolean onScreen(ClientGameTestContext context, Class<?> type) {
		return context.computeOnClient(minecraft -> type.isInstance(Game.screen()));
	}

	static boolean inGame(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> Game.screen() == null);
	}

	/**
	 * 메뉴 키(오른쪽 Shift)는 어느 Cafeteria 화면에서든 게임으로 돌아간다. 글자칸에 초점이 있으면 글자를 치는 중이므로(Shift+ㅂ = ㅃ) 닫지 않고,
	 * 세부 화면이 키를 기다리는 중이면 그 키로 정한다. 색 화면은 [취소]처럼 고르던 색을 버린다.
	 */
	static void testMenuKeyCloses(ClientGameTestContext context, TestInput input) {
		context.setScreen(() -> new CafeteriaScreen(null));
		context.runOnClient(minecraft -> {
			Game.screen().setFocused(firstEditBox(minecraft));
			Modules.KOREAN_CHAT.setKorean(true);
		});
		input.holdKey(CafeteriaClient.menuKey);
		input.pressKey(TestKeys.Q);
		input.typeChar('Q');
		input.releaseKey(CafeteriaClient.menuKey);
		context.waitTick();
		context.runOnClient(minecraft -> Modules.KOREAN_CHAT.setKorean(false));
		check(onScreen(context, CafeteriaScreen.class), "검색칸에 ㅃ 를 치려고 오른쪽 Shift 를 눌렀더니 메뉴가 닫혔습니다");
		String typed = context.computeOnClient(minecraft -> firstEditBox(minecraft).getValue());
		check(typed.equals("ㅃ"), "검색칸에 오른쪽 Shift 와 ㅂ 으로 ㅃ 를 치지 못했습니다: " + typed);

		// 글자를 치다가 카드의 스위치, 탭, 빈 곳을 누르면 더는 치는 중이 아니다 (위젯이 아니어서 바닐라는 초점을 검색칸에 그대로 둔다).
		for (String place : new String[] {"스위치", "탭", "빈 곳"}) {
			int[] card = openMenuAt(context, Modules.INFINITE_CHAT);
			clickEditBox(context);
			input.pressKey(CafeteriaClient.menuKey);
			check(onScreen(context, CafeteriaScreen.class), "검색칸을 누른 바로 뒤에 메뉴 키를 눌렀더니 목록이 닫혔습니다");
			int[] point = switch (place) {
				case "스위치" -> new int[] {card[2], card[1] + 12};
				case "탭" -> context.computeOnClient(minecraft -> ((CafeteriaScreen) Game.screen()).tabCenter(0));
				default -> new int[] {card[0] - 3, card[1] + 12};
			};
			clickAt(context, point[0], point[1]);
			input.pressKey(CafeteriaClient.menuKey);
			check(inGame(context), "검색칸을 쓰다가 목록의 다른 곳(" + place + ")을 눌렀는데 메뉴 키로 닫히지 않습니다");
		}

		context.runOnClient(minecraft -> Modules.INFINITE_CHAT.setEnabled(true));

		// 방향키로 값을 바꾸고 Esc 로 돌아온 목록. 바닐라는 키보드를 쓰던 사람의 초점을 첫 위젯(검색칸)에 둔다.
		context.setScreen(() -> new ModuleSettingsScreen(new CafeteriaScreen(null), Modules.ZOOM));
		context.runOnClient(minecraft -> Game.screen().setFocused(((ModuleSettingsScreen) Game.screen()).settingWidget(Modules.ZOOM.speed.id())));
		input.pressKey(Keys.RIGHT);
		input.pressKey(Keys.ESCAPE);
		context.waitForScreen(CafeteriaScreen.class);
		input.pressKey(CafeteriaClient.menuKey);
		check(inGame(context), "방향키로 값을 바꾸고 목록으로 돌아왔더니 메뉴 키로 닫히지 않습니다");
		context.runOnClient(minecraft -> Modules.ZOOM.speed.reset());

		// 세부 화면: 카드에서 들어왔어도 바로 게임으로 돌아가고, 바꾼 값은 저장된다.
		context.setScreen(() -> new ModuleSettingsScreen(new CafeteriaScreen(null), Modules.ZOOM));
		double changed = Modules.ZOOM.factor.get() == 5.0 ? 6.0 : 5.0;
		context.runOnClient(minecraft -> Modules.ZOOM.factor.set(changed));
		input.pressKey(CafeteriaClient.menuKey);
		check(inGame(context), "세부 화면이 메뉴 키로 닫히지 않습니다: " + context.computeOnClient(minecraft -> String.valueOf(Game.screen())));
		check(savedSetting(Modules.ZOOM, Modules.ZOOM.factor.id()).getAsDouble() == changed, "메뉴 키로 닫았더니 바꾼 값이 저장되지 않았습니다");
		context.runOnClient(minecraft -> {
			Modules.ZOOM.factor.reset();
			ConfigManager.save();
		});

		// 키를 기다리는 중이면 닫는 키가 아니라 정하는 키다.
		String label = context.computeOnClient(minecraft -> Component.translatable("cafeteria.screen.key", "").getString());
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.CHAT_SEARCH));
		clickKeyButton(context, label);
		input.pressKey(CafeteriaClient.menuKey);
		check(onScreen(context, ModuleSettingsScreen.class) && Keys.bound(CafeteriaClient.chatSearchKey).equals(Keys.bound(CafeteriaClient.menuKey)),
			"키를 기다리는 중에 누른 메뉴 키로 키가 정해지지 않았습니다: " + Keys.bound(CafeteriaClient.chatSearchKey).getName());
		context.runOnClient(minecraft -> {
			CafeteriaClient.chatSearchKey.setKey(CafeteriaClient.chatSearchKey.getDefaultKey());
			KeyMapping.resetMapping();
			minecraft.options.save();
		});

		// 색 화면: 코드를 치다가 네모에서 색을 고르면 닫는 키다. 고르던 색은 버린다.
		int color = Modules.CHAT_TIME.color.get();
		context.setScreen(() -> new ColorPickerScreen(new ModuleSettingsScreen(null, Modules.CHAT_TIME), Modules.CHAT_TIME.color));
		clickEditBox(context);
		input.pressKey(CafeteriaClient.menuKey);
		check(onScreen(context, ColorPickerScreen.class), "색 코드를 치는 중에 메뉴 키를 눌렀더니 화면이 닫혔습니다");
		int[] square = context.computeOnClient(minecraft -> ((ColorPickerScreen) Game.screen()).squareBounds());
		clickAt(context, square[0] + square[2] / 2.0, square[1] + square[2] / 2.0);
		input.pressKey(CafeteriaClient.menuKey);
		check(inGame(context), "색 화면이 메뉴 키로 닫히지 않습니다: " + context.computeOnClient(minecraft -> String.valueOf(Game.screen())));
		check(Modules.CHAT_TIME.color.get() == color, "색 화면을 메뉴 키로 닫았더니 고르던 색이 들어갔습니다");

		// 매크로 화면: 글자칸에 초점이 있으면 글자, 빈 곳을 누르거나 그 글자칸이 굴러 나가면 닫는 키. 쓰던 글은 저장된다.
		context.runOnClient(minecraft -> {
			for (int i = 0; i < 12; i++) {
				Modules.MACRO.macros().add(new MacroModule.Macro(TestKeys.F8, "메뉴 키 검사 " + i));
			}
		});

		for (boolean wheel : new boolean[] {false, true}) {
			context.setScreen(() -> new MacroScreen(null));
			clickEditBox(context);
			input.pressKey(CafeteriaClient.menuKey);
			check(onScreen(context, MacroScreen.class), "매크로 글을 치는 중에 메뉴 키를 눌렀더니 화면이 닫혔습니다");
			int[] panel = context.computeOnClient(minecraft -> ((MacroScreen) Game.screen()).panelBounds());

			if (wheel) {
				context.runOnClient(minecraft -> Inputs.mouseScrolled(Game.screen(), panel[0] + panel[2] / 2.0, panel[1] + panel[3] / 2.0, -12));
			} else {
				clickAt(context, panel[0] + 4, panel[1] + 4);
			}

			input.pressKey(CafeteriaClient.menuKey);
			check(inGame(context), "매크로 글을 치다가 " + (wheel ? "목록을 굴렸는데" : "빈 곳을 눌렀는데") + " 메뉴 키로 닫히지 않습니다: " + context.computeOnClient(minecraft -> String.valueOf(Game.screen())));
		}

		context.runOnClient(minecraft -> {
			Modules.MACRO.macros().clear();
			ConfigManager.save();
		});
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

	/** 열린 화면에서 보이는 위젯들의 {왼쪽, 위, 폭, 높이} 와 글자. */
	static Map<String, int[]> visibleWidgets(Minecraft minecraft) {
		Map<String, int[]> boxes = new java.util.LinkedHashMap<>();

		for (var child : Game.screen().children()) {
			if (child instanceof AbstractWidget widget && Widgets.visible(widget)) {
				boxes.put(boxes.size() + " " + widget.getMessage().getString(), new int[] {widget.getX(), widget.getY(), widget.getWidth(), widget.getHeight()});
			}
		}

		return boxes;
	}

	/** 세부 화면의 패널 {왼쪽, 위, 폭, 높이}. 폭은 360 까지, 높이는 260 까지이고 화면 가운데에 있다. */
	static int[] settingsPanel(Minecraft minecraft) {
		PanelScreen screen = (PanelScreen) Game.screen();
		return screen.panelBounds();
	}

	/**
	 * 열려 있는 패널 화면이 GUI size 안에 있고, 보이는 위젯이 모두 패널 안에 있으며 서로 겹치지 않는지 본다. 본문의 위젯은 본문 안에 보이는 부분만 본다
	 * (본문 끝에 걸친 줄은 잘려 그려지고 본문 밖은 눌리지 않는다). 패널 폭은 min(GUI 폭 - 24, 상한) 이고 높이는 상한을 넘지 않는다:
	 * 세부 화면은 420·300, 매크로·색 화면은 360·260 이다. 세부 화면은 한 줄에 설정 하나다 (checkOneSettingPerRow). 패널 {왼쪽, 위, 폭, 높이} 를 돌려준다.
	 */
	static int[] checkPanelLayout(ClientGameTestContext context, String where, int[] size) {
		check(onScreen(context, PanelScreen.class), where + ": 공통 패널을 쓰는 화면이 아닙니다: " + context.computeOnClient(minecraft -> String.valueOf(Game.screen())));
		int[] panel = context.computeOnClient(ScreenTests::settingsPanel);
		check(panel[0] >= 0 && panel[1] >= 0 && panel[0] + panel[2] <= size[0] && panel[1] + panel[3] <= size[1], where + ": 패널이 화면 밖으로 나갔습니다 " + Arrays.toString(panel));
		boolean detail = onScreen(context, ModuleSettingsScreen.class);
		int maxWidth = detail ? 420 : 360;
		int maxHeight = detail ? 300 : 260;
		check(panel[2] == Math.min(size[0] - 24, maxWidth) && panel[3] <= Math.max(Math.min(size[1] - 12, maxHeight), 0),
			where + ": 패널 크기가 다릅니다 " + Arrays.toString(panel) + " (폭은 min(GUI 폭 - 24, " + maxWidth + "), 높이는 " + maxHeight + " 까지)");
		List<Map.Entry<String, int[]>> boxes = List.copyOf(context.computeOnClient(ScreenTests::panelWidgets).entrySet());

		for (int i = 0; i < boxes.size(); i++) {
			int[] box = boxes.get(i).getValue();
			check(box[0] >= panel[0] && box[1] >= panel[1] && box[0] + box[2] <= panel[0] + panel[2] && box[1] + box[3] <= panel[1] + panel[3],
				where + ": \"" + boxes.get(i).getKey() + "\" 이(가) 패널 " + Arrays.toString(panel) + " 밖에 있습니다 " + Arrays.toString(box));

			for (int j = 0; j < i; j++) {
				check(!overlaps(box, boxes.get(j).getValue()), where + ": \"" + boxes.get(i).getKey() + "\" 와 \"" + boxes.get(j).getKey() + "\" 이(가) 겹칩니다 "
					+ Arrays.toString(box) + " " + Arrays.toString(boxes.get(j).getValue()));
			}
		}

		if (detail) {
			checkOneSettingPerRow(context, where);
		}

		return panel;
	}

	/** 열린 패널 화면에서 보이는 위젯들의 {왼쪽, 위, 폭, 높이} 와 글자. 본문의 위젯은 본문 안에 보이는 부분만 (다 가려진 것은 뺀다). */
	static Map<String, int[]> panelWidgets(Minecraft minecraft) {
		PanelScreen screen = (PanelScreen) Game.screen();
		int[] body = screen.bodyBounds();
		Map<String, int[]> boxes = new java.util.LinkedHashMap<>();

		for (var child : screen.children()) {
			if (child instanceof AbstractWidget widget && Widgets.visible(widget)) {
				int top = widget.getY();
				int bottom = widget.getY() + widget.getHeight();

				if (screen.inBody(widget)) {
					top = Math.max(top, body[1]);
					bottom = Math.min(bottom, body[1] + body[3]);
				}

				if (bottom > top) {
					boxes.put(boxes.size() + " " + widget.getMessage().getString(), new int[] {widget.getX(), top, widget.getWidth(), bottom - top});
				}
			}
		}

		return boxes;
	}

	/**
	 * 열린 세부 화면은 한 줄에 설정 하나다: 설정마다 줄이 있고 줄끼리 겹치지 않으며 (두 칸으로 나란히 놓이지 않는다), 설정의 부품은 제 줄 안에 있고
	 * 오른쪽 끝이 오른쪽 열의 끝(controlRight)이다.
	 */
	static void checkOneSettingPerRow(ClientGameTestContext context, String where) {
		List<String> problems = context.computeOnClient(minecraft -> {
			ModuleSettingsScreen screen = (ModuleSettingsScreen) Game.screen();
			Module module = moduleOf(screen);
			List<String> ids = new ArrayList<>();
			List<String> found = new ArrayList<>();

			if (module.keyMapping() != null) {
				ids.add(ModuleSettingsScreen.KEY);
			}

			module.settings().forEach(setting -> ids.add(setting.id()));
			List<int[]> rows = new ArrayList<>();

			for (String id : ids) {
				int[] row = screen.rowBounds(id);
				AbstractWidget widget = screen.settingWidget(id);

				if (row == null || widget == null) {
					found.add(id + ": 줄이 없습니다");
					continue;
				}

				for (int i = 0; i < rows.size(); i++) {
					if (row[1] < rows.get(i)[1] + rows.get(i)[3] && rows.get(i)[1] < row[1] + row[3]) {
						found.add(id + ": 줄 " + Arrays.toString(row) + " 이 " + ids.get(i) + " 의 줄 " + Arrays.toString(rows.get(i)) + " 과 겹칩니다");
					}
				}

				if (widget.getY() < row[1] || widget.getY() + widget.getHeight() > row[1] + row[3] || Widgets.right(widget) != screen.controlRight()) {
					found.add(id + ": 부품 " + Arrays.toString(new int[] {widget.getX(), widget.getY(), widget.getWidth(), widget.getHeight()}) + " 이 줄 " + Arrays.toString(row)
						+ " 밖에 있거나 오른쪽 끝이 " + screen.controlRight() + " 가 아닙니다");
				}

				rows.add(row);
			}

			return found;
		});
		check(problems.isEmpty(), where + ": 한 줄에 설정 하나가 아닙니다: " + problems);
	}

	/** 세부 화면이 보여 주는 모듈 (게임 테스트는 형식으로 찾는다: 배포 환경에서는 필드 이름이 난독화돼 있다). */
	static Module moduleOf(ModuleSettingsScreen screen) {
		for (Class<?> type = screen.getClass(); type != null; type = type.getSuperclass()) {
			for (java.lang.reflect.Field field : type.getDeclaredFields()) {
				if (Module.class.isAssignableFrom(field.getType())) {
					try {
						field.setAccessible(true);
						return (Module) field.get(screen);
					} catch (IllegalAccessException e) {
						throw new AssertionError(e);
					}
				}
			}
		}

		throw new AssertionError("세부 화면에서 모듈을 찾지 못했습니다");
	}

	/**
	 * 설정이 있는 모든 모듈의 세부 화면이 좁은 화면에서도 온전하다: 보이는 위젯은 모두 패널 안에 있고 서로 겹치지 않으며,
	 * 아래 줄의 [기본값으로]·[완료] 와 제목 옆의 [사용] 이 늘 보인다.
	 */
	static void testSettingsPanelLayout(ClientGameTestContext context, TestInput input) {
		for (int[] size : new int[][] {{640, 360}, {480, 270}, {427, 240}, {320, 240}, {320, 180}}) {
			withGuiSize(context, input, size[0], size[1], () -> {
				for (Module module : Modules.ALL) {
					if (module.settings().isEmpty() && module.actions().isEmpty() && module.keyMapping() == null) {
						continue;
					}

					context.setScreen(() -> new ModuleSettingsScreen(null, module));
					String where = "GUI " + size[0] + "x" + size[1] + " " + module.id();
					int[] panel = checkPanelLayout(context, where, size);
					int[] reset = buttonBox(context, "cafeteria.screen.reset");
					int[] done = buttonBox(context, "gui.done");
					int enabled = context.computeOnClient(minecraft -> ((ModuleSettingsScreen) Game.screen()).enabledButton().getY());
					check(reset[1] == done[1] && reset[1] > panel[1] + panel[3] - 30 && enabled < panel[1] + 24, where + ": 아래 줄이나 제목 줄의 자리가 다릅니다: [기본값으로] " + reset[1]
						+ ", [완료] " + done[1] + ", [사용] " + enabled + ", 패널 " + Arrays.toString(panel));
				}
			});
		}

		context.setScreen(() -> null);
	}

	/** 세부 화면은 목록과 같은 짙은 바탕을 깐다. 뒤의 HUD·하트·핫바 글자가 비쳐서 읽기 어렵지 않다: 글이 없는 곳은 어디나 어둡다. */
	static void testSettingsPanelBackdrop(ClientGameTestContext context) {
		context.getInput().setCursorPos(2, 2);

		for (Module module : List.of(Modules.CLOCK, Modules.ZOOM, Modules.HEALTH_BAR, Modules.HITBOX)) {
			context.setScreen(() -> new ModuleSettingsScreen(null, module));
			BufferedImage image = readImage(context.takeScreenshot("settings-panel-" + module.id()));
			int scale = context.computeOnClient(minecraft -> (int) minecraft.getWindow().getGuiScale());
			int[] panel = context.computeOnClient(ScreenTests::settingsPanel);
			int[] done = buttonBox(context, "gui.done");
			// 아래 줄에서 [완료] 왼쪽의 빈 곳: 바닐라 화면에서는 핫바와 하트가 그대로 보이던 자리다.
			int[] reset = buttonBox(context, "cafeteria.screen.reset");
			int brightest = 0;

			for (int y = done[1] * scale; y < (done[1] + done[3]) * scale; y++) {
				for (int x = (reset[0] + reset[2] + 2) * scale; x < (done[0] - 2) * scale; x++) {
					int rgb = image.getRGB(x, y);
					brightest = Math.max(brightest, Math.max(rgb >> 16 & 0xFF, Math.max(rgb >> 8 & 0xFF, rgb & 0xFF)));
				}
			}

			check(brightest <= 0x14 + 26, module.id() + " 세부 화면의 바탕 뒤가 비칩니다: 가장 밝은 값 " + brightest + " (패널 " + Arrays.toString(panel) + ")");
			int accent = rgbAt(context, image, panel[0] + panel[2] / 2, panel[1]);
			check(accent == (Palette.ACCENT & 0xFFFFFF), module.id() + " 세부 화면 위쪽에 강조선이 없습니다: " + Integer.toHexString(accent));
		}

		context.setScreen(() -> null);
	}

	/** 낮은 화면에서는 가운데가 줄 단위로 굴러간다. 끝까지 내리면 마지막 설정이 보이고, 가려진 위젯은 눌리지 않는다. */
	static void testSettingsPanelScroll(ClientGameTestContext context, TestInput input) {
		withGuiSize(context, input, 320, 180, () -> {
			Module module = Modules.HEALTH_BAR;
			context.setScreen(() -> new ModuleSettingsScreen(null, module));
			String first = module.settings().get(0).id();
			String last = module.settings().get(module.settings().size() - 1).id();
			check(widgetVisible(context, first) && !widgetVisible(context, last), "낮은 화면인데 첫 설정이 안 보이거나 마지막 설정까지 보입니다");
			int[] panel = context.computeOnClient(ScreenTests::settingsPanel);
			// 휠 한 칸은 24px 이다 (움직임을 끈 검사에서는 바로 그 자리).
			int firstTop = context.computeOnClient(minecraft -> ((ModuleSettingsScreen) Game.screen()).rowBounds(first)[1]);
			context.runOnClient(minecraft -> Inputs.mouseScrolled(Game.screen(), panel[0] + panel[2] / 2.0, panel[1] + panel[3] / 2.0, -1));
			int notched = context.computeOnClient(minecraft -> ((ModuleSettingsScreen) Game.screen()).rowBounds(first)[1]);
			check(notched == firstTop - 24, "휠 한 칸에 본문이 24px 움직이지 않았습니다: " + firstTop + " → " + notched);
			context.runOnClient(minecraft -> Inputs.mouseScrolled(Game.screen(), panel[0] + panel[2] / 2.0, panel[1] + panel[3] / 2.0, -50));
			context.takeScreenshot("settings-panel-scrolled");
			check(!widgetVisible(context, first) && widgetVisible(context, last), "끝까지 굴렸는데 마지막 설정이 보이지 않습니다");

			// 휠은 화면을 굴릴 뿐 커서 아래의 설정값을 바꾸지 않는다.
			check(module.settings().stream().allMatch(setting -> setting.get().equals(setting.defaultValue())), "화면을 굴렸더니 설정값이 바뀌었습니다");

			// 가려진 위젯의 자리를 눌러도 값이 바뀌지 않는다.
			// 누를 자리가 제목 줄의 스위치처럼 본문 밖의 다른 위젯 위면 그 위젯이 눌리므로, 그런 자리는 고르지 않는다.
			Setting<?> hidden = module.settings().stream().filter(setting -> setting instanceof BooleanSetting && !widgetVisible(context, setting.id())
				&& context.computeOnClient(minecraft -> {
					ModuleSettingsScreen screen = (ModuleSettingsScreen) Game.screen();
					AbstractWidget widget = screen.settingWidget(setting.id());
					return screen.children().stream().noneMatch(child -> child instanceof AbstractWidget other && !screen.inBody(other) && Widgets.visible(other)
						&& other.isMouseOver(widget.getX() + 4, widget.getY() + 4));
				})).findFirst().orElseThrow();
			Object value = hidden.get();
			int[] at = context.computeOnClient(minecraft -> {
				AbstractWidget widget = ((ModuleSettingsScreen) Game.screen()).settingWidget(hidden.id());
				return new int[] {widget.getX() + 4, widget.getY() + 4};
			});
			clickAt(context, at[0], at[1]);
			check(hidden.get().equals(value), "가려진 설정(" + hidden.id() + ")이 눌렸습니다");

			// 초점이 있던 슬라이더도 굴러 나가면 방향키를 받지 않는다.
			NumberSetting slider = (NumberSetting) module.settings().stream().filter(setting -> setting instanceof NumberSetting).findFirst().orElseThrow();
			context.setScreen(() -> new ModuleSettingsScreen(null, module));

			for (int i = 0; i < 20 && !widgetVisible(context, slider.id()); i++) {
				context.runOnClient(minecraft -> Inputs.mouseScrolled(Game.screen(), panel[0] + panel[2] / 2.0, panel[1] + panel[3] / 2.0, -1));
			}

			context.runOnClient(minecraft -> {
				Game.screen().setFocused(((ModuleSettingsScreen) Game.screen()).settingWidget(slider.id()));
				Inputs.mouseScrolled(Game.screen(), panel[0] + panel[2] / 2.0, panel[1] + panel[3] / 2.0, -50);
			});

			if (widgetVisible(context, slider.id())) {
				context.runOnClient(minecraft -> Inputs.mouseScrolled(Game.screen(), panel[0] + panel[2] / 2.0, panel[1] + panel[3] / 2.0, 50));
			}

			check(!widgetVisible(context, slider.id()), "슬라이더가 굴러 나가지 않았습니다 (이 검사의 전제)");
			input.pressKey(Keys.RIGHT);
			check(slider.get().equals(slider.defaultValue()), "굴러 나간 슬라이더가 방향키에 바뀌었습니다: " + slider.id() + " " + slider.get());
			context.setScreen(() -> null);
		});
	}

	/**
	 * 세부 화면은 한 줄에 설정 하나다: 줄의 왼쪽 위에 이름(흰 글자), 그 아래에 설명(흐린 글자). 설명이 한 줄이면 줄 높이 24, 두 줄이면 36 이고
	 * (글자 설정은 그 아래에 글자칸 줄 24 가 붙는다), 두 줄을 넘는 설명은 … 로 끝나며 그 줄에 커서를 올리면 전체 설명이 툴팁으로 뜬다.
	 * 키가 있는 기능은 맨 위가 키 줄이고 키 버튼은 오른쪽 열에 있다. 동작 버튼은 설정 아래의 가는 선 뒤에 글자 폭대로 놓이고 상태 글은 그 아래다.
	 * 구분선은 하나 이하이고 본문 끝에 빈 줄이 없다. 선택지 버튼은 누르면 다음 값, 왼쪽 16px 을 누르면 앞 값이다.
	 */
	static void testDetailRows(ClientGameTestContext context, TestInput input) {
		input.setCursorPos(2, 2);

		for (Module module : List.of(Modules.FASTPACK, Modules.CLOCK, Modules.ZOOM, Modules.HITBOX)) {
			context.setScreen(() -> new ModuleSettingsScreen(null, module));
			context.waitTicks(2);
			String where = module.id() + " 세부 화면";
			List<String> problems = context.computeOnClient(minecraft -> {
				ModuleSettingsScreen screen = (ModuleSettingsScreen) Game.screen();
				List<String> found = new ArrayList<>();
				int[] body = screen.bodyBounds();
				List<String> ids = new ArrayList<>();

				if (module.keyMapping() != null) {
					ids.add(ModuleSettingsScreen.KEY);
				}

				module.settings().forEach(setting -> ids.add(setting.id()));
				int bottom = body[1];

				for (int i = 0; i < ids.size(); i++) {
					String id = ids.get(i);
					int[] row = screen.rowBounds(id);
					List<String> text = screen.rowText(id);

					if (row == null || text == null || text.size() < 2) {
						found.add(id + ": 줄이나 이름·설명이 없습니다 " + text);
						continue;
					}

					boolean textRow = module.settings().stream().anyMatch(setting -> setting.id().equals(id) && setting instanceof io.github.lhj080902.cafeteria.module.setting.TextSetting);
					int expected = (text.size() >= 3 ? 36 : 24) + (textRow ? 24 : 0);

					if (row[3] != expected || text.size() > 3) {
						found.add(id + ": 줄 높이 " + row[3] + " (기대 " + expected + ", 설명 " + (text.size() - 1) + "줄)");
					}

					if (i == 0 && row[1] != body[1]) {
						found.add(id + ": 첫 줄이 본문 맨 위(" + body[1] + ")가 아닙니다: " + row[1]);
					}

					String tooltip = screen.rowTooltip(id);

					if (text.get(text.size() - 1).endsWith("…") != (tooltip != null)) {
						found.add(id + ": 잘린 설명과 툴팁이 맞지 않습니다: " + text + " / " + tooltip);
					}

					bottom = Math.max(bottom, row[1] + row[3]);
				}

				// 키 줄은 맨 위이고 키 버튼은 오른쪽 열 끝에 있다.
				if (module.keyMapping() != null && (!ids.get(0).equals(ModuleSettingsScreen.KEY) || Widgets.right(screen.settingWidget(ModuleSettingsScreen.KEY)) != screen.controlRight())) {
					found.add("키 줄이 맨 위가 아니거나 키 버튼이 오른쪽 열에 없습니다");
				}

				int separators = screen.separators();

				if (separators > 1 || (!module.actions().isEmpty() && !ids.isEmpty()) != (separators == 1)) {
					found.add("구분선 " + separators + "개 (설정과 동작이 다 있을 때만 하나)");
				}

				// 동작 버튼: 구분선 아래, 설정 줄들 아래에 글자 폭대로 (본문 폭보다 좁게) 놓인다. 같은 줄에 여럿이 흘러 놓일 수 있다.
				int rowsBottom = bottom;

				for (var child : screen.children()) {
					if (child instanceof AbstractWidget widget && screen.inBody(widget) && module.actions().stream().anyMatch(action -> action.label().getString().equals(widget.getMessage().getString()))) {
						if (separators == 1 && widget.getY() <= screen.separatorY() || widget.getWidth() >= body[2] - 16 || widget.getY() < rowsBottom) {
							found.add("동작 버튼 \"" + widget.getMessage().getString() + "\" 이 구분선 아래에 글자 폭대로 놓이지 않았습니다 " + widget.getY() + "/" + widget.getWidth());
						}

						bottom = Math.max(bottom, Widgets.bottom(widget));
					}
				}

				if (module.status() != null) {
					if (screen.statusY() < bottom) {
						found.add("상태 글(" + screen.statusY() + ")이 동작 위에 있습니다 (" + bottom + ")");
					}

					bottom = screen.statusY() + 9;
				}

				// 본문 끝에 빈 줄이 없다: 내용의 끝이 마지막 것(상태 글은 첫 줄)의 아래 끝에서 반 단위(12px) 안이다.
				int end = body[1] + screen.contentHeight();

				if (end - bottom >= 12 || end < bottom) {
					found.add("본문 끝(" + end + ")이 마지막 것의 아래 끝(" + bottom + ")과 맞지 않습니다");
				}

				return found;
			});
			check(problems.isEmpty(), where + ": " + problems);
			checkOneSettingPerRow(context, where);

			// 첫 줄의 이름은 흰 글자, 설명은 흐린 글자로 그려진다.
			String firstId = context.computeOnClient(minecraft -> module.keyMapping() != null ? ModuleSettingsScreen.KEY : module.settings().get(0).id());
			int[] row = context.computeOnClient(minecraft -> ((ModuleSettingsScreen) Game.screen()).rowBounds(firstId));
			BufferedImage image = readImage(context.takeScreenshot("detail-rows-" + module.id()));
			int white = countPixels(context, image, new int[] {row[0], row[1], 60, 11}, rgb -> near(rgb, 0xFFFFFF, 8));
			int dim = countPixels(context, image, new int[] {row[0], row[1] + 11, 60, 10}, rgb -> near(rgb, Palette.DIM_TEXT & 0xFFFFFF, 8));
			check(white >= 10 && dim >= 10, where + ": 첫 줄에 흰 이름(" + white + "픽셀)이나 흐린 설명(" + dim + "픽셀)이 없습니다");
		}

		// 툴팁: 시계 형식의 잘린 설명 줄에 커서를 올리면 전체 설명이 뜬다.
		String full = context.computeOnClient(minecraft -> net.minecraft.client.resources.language.I18n.get("cafeteria.setting.clock_format.desc"));
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.CLOCK));
		check(full.equals(context.computeOnClient(minecraft -> ((ModuleSettingsScreen) Game.screen()).rowTooltip(Modules.CLOCK.format.id()))), "시계 형식 줄의 툴팁이 전체 설명이 아닙니다");

		// 선택지 버튼: 누르면 다음 값, 왼쪽 16px 을 누르면 앞 값. 글은 "이름: 값".
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.HITBOX));
		List<String> options = Modules.HITBOX.target.options();
		String before = Modules.HITBOX.target.get();
		String next = options.get((options.indexOf(before) + 1) % options.size());
		context.runOnClient(minecraft -> Inputs.press((AbstractButton) ((ModuleSettingsScreen) Game.screen()).settingWidget(Modules.HITBOX.target.id())));
		check(Modules.HITBOX.target.get().equals(next), "선택지 버튼을 눌렀는데 다음 값이 아닙니다: " + Modules.HITBOX.target.get());
		String message = context.computeOnClient(minecraft -> ((ModuleSettingsScreen) Game.screen()).settingWidget(Modules.HITBOX.target.id()).getMessage().getString());
		String expectedMessage = context.computeOnClient(minecraft -> Modules.HITBOX.target.label().getString() + ": " + Component.translatable("cafeteria.mode." + next).getString());
		check(message.equals(expectedMessage), "선택지 버튼의 글이 \"이름: 값\" 이 아닙니다: " + message);
		int[] mode = context.computeOnClient(minecraft -> {
			AbstractWidget widget = ((ModuleSettingsScreen) Game.screen()).settingWidget(Modules.HITBOX.target.id());
			return new int[] {widget.getX(), widget.getY(), widget.getWidth(), widget.getHeight()};
		});
		clickAt(context, mode[0] + 6, mode[1] + mode[3] / 2.0);
		check(Modules.HITBOX.target.get().equals(before), "선택지 버튼의 왼쪽을 눌렀는데 앞 값이 아닙니다: " + Modules.HITBOX.target.get());
		context.runOnClient(minecraft -> Modules.HITBOX.target.reset());
		context.setScreen(() -> null);
	}

	/** 낮은 화면(GUI 320×180)에서 Tab 으로 초점을 옮기면 본문이 따라 굴러서, 초점이 간 부품이 늘 본문 안에 다 보인다. 마지막 부품까지 간다. */
	static void testDetailFocusScroll(ClientGameTestContext context, TestInput input) {
		withGuiSize(context, input, 320, 180, () -> {
			context.setScreen(() -> new ModuleSettingsScreen(null, Modules.CLOCK));
			context.waitTicks(2);
			AbstractWidget last = context.computeOnClient(minecraft -> {
				ModuleSettingsScreen screen = (ModuleSettingsScreen) Game.screen();
				// 본문의 마지막 부품 (기본값이라 숨은 [R] 은 초점을 받지 않으므로 뺀다).
				List<AbstractWidget> resets = Modules.CLOCK.settings().stream().map(setting -> (AbstractWidget) screen.resetButton(setting.id())).toList();
				AbstractWidget found = null;

				for (var child : screen.children()) {
					if (child instanceof AbstractWidget widget && screen.inBody(widget) && widget.active && !resets.contains(widget)) {
						found = widget;
					}
				}

				return found;
			});
			boolean reached = false;

			for (int i = 0; i < 40 && !reached; i++) {
				input.pressKey(Keys.TAB);
				context.waitTicks(1);
				String problem = context.computeOnClient(minecraft -> {
					ModuleSettingsScreen screen = (ModuleSettingsScreen) Game.screen();

					if (!(screen.getFocused() instanceof AbstractWidget focused) || !screen.inBody(focused)) {
						return null;
					}

					int[] body = screen.bodyBounds();
					return focused.getY() >= body[1] && Widgets.bottom(focused) <= body[1] + body[3] ? null
						: "\"" + focused.getMessage().getString() + "\" " + focused.getY() + "~" + Widgets.bottom(focused) + " 이 본문 " + Arrays.toString(body) + " 밖에 있습니다";
				});
				check(problem == null, "Tab 으로 옮긴 초점의 부품이 다 보이지 않습니다: " + problem);
				reached = context.computeOnClient(minecraft -> Game.screen().getFocused() == last);
			}

			check(reached, "Tab 으로 마지막 부품(" + last.getMessage().getString() + ")까지 가지 못했습니다");
			context.setScreen(() -> null);
		});
	}

	static boolean widgetVisible(ClientGameTestContext context, String setting) {
		return context.computeOnClient(minecraft -> Widgets.visible(((ModuleSettingsScreen) Game.screen()).settingWidget(setting)));
	}

	/** 열린 세부 화면에서 그 설정의 [R] 버튼이 보이는지. 값이 바뀐 줄에만 보인다. */
	static boolean resetShown(ClientGameTestContext context, Setting<?> setting) {
		return context.computeOnClient(minecraft -> Widgets.visible(((ModuleSettingsScreen) Game.screen()).resetButton(setting.id())));
	}

	/** 기본값과 다른 설정의 줄에만 [R] 이 있고 누르면 그 값만 돌아간다. [기본값으로]는 3초 안에 한 번 더 눌러야 모두 되돌린다. */
	static void testSettingReset(ClientGameTestContext context) {
		boolean smooth = Modules.ZOOM.smooth.defaultValue();
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.ZOOM));
		context.waitTicks(2);

		for (Setting<?> setting : Modules.ZOOM.settings()) {
			check(!resetShown(context, setting), "기본값인 설정(" + setting.id() + ")에 되돌리기 버튼이 있습니다");
		}

		context.runOnClient(minecraft -> {
			Modules.ZOOM.factor.set(7.0);
			Modules.ZOOM.smooth.set(!smooth);
		});
		context.waitTicks(2);
		check(resetShown(context, Modules.ZOOM.factor) && resetShown(context, Modules.ZOOM.smooth) && !resetShown(context, Modules.ZOOM.speed),
			"바꾼 설정의 줄에만 되돌리기 버튼이 있어야 합니다");
		context.takeScreenshot("settings-reset-buttons");
		// [R] 은 부품 바로 왼쪽에, 부품과 같은 높이에 있다 (슬라이더도 스위치도).
		for (Setting<?> setting : List.of(Modules.ZOOM.factor, Modules.ZOOM.smooth)) {
			int[] placed = context.computeOnClient(minecraft -> {
				ModuleSettingsScreen screen = (ModuleSettingsScreen) Game.screen();
				AbstractWidget control = screen.settingWidget(setting.id());
				AbstractWidget reset = screen.resetButton(setting.id());
				return new int[] {Widgets.right(reset), control.getX(), reset.getY() + reset.getHeight() / 2, control.getY() + control.getHeight() / 2};
			});
			check(placed[0] + 2 == placed[1] && placed[2] == placed[3], setting.id() + " 의 되돌리기 버튼이 부품 바로 왼쪽에 있지 않습니다: 버튼 오른쪽 끝 " + placed[0] + ", 부품 왼쪽 끝 "
				+ placed[1] + ", 가운데 높이 " + placed[2] + " / " + placed[3]);
		}

		String tooltip = context.computeOnClient(minecraft -> tooltipText(minecraft, ((ModuleSettingsScreen) Game.screen()).resetButton(Modules.ZOOM.factor.id())));
		String wanted = context.computeOnClient(minecraft -> Component.translatable("cafeteria.screen.reset_value", "4.0x").getString());
		check(tooltip.equals(wanted.replace(" ", "")), "되돌리기 버튼의 툴팁이 \"" + wanted + "\" 이(가) 아닙니다: " + tooltip);
		int[] button = context.computeOnClient(minecraft -> {
			var reset = ((ModuleSettingsScreen) Game.screen()).resetButton(Modules.ZOOM.factor.id());
			return new int[] {reset.getX() + 4, reset.getY() + 4};
		});
		clickAt(context, button[0], button[1]);
		context.waitTicks(2);
		check(Modules.ZOOM.factor.get() == 4.0 && Modules.ZOOM.smooth.get() == !smooth, "되돌리기 버튼이 그 값만 되돌리지 않았습니다: " + Modules.ZOOM.factor.get() + ", " + Modules.ZOOM.smooth.get());
		check(!resetShown(context, Modules.ZOOM.factor), "되돌린 설정에 되돌리기 버튼이 남아 있습니다");
		String shown = context.computeOnClient(minecraft -> ((ModuleSettingsScreen) Game.screen()).settingWidget(Modules.ZOOM.factor.id()).getMessage().getString());
		check(shown.endsWith("4.0x"), "되돌린 값이 슬라이더에 보이지 않습니다: " + shown);
		check(context.computeOnClient(minecraft -> Game.screen().getFocused() == null || Game.screen().children().contains(Game.screen().getFocused())), "되돌린 뒤 초점이 화면에 없는 위젯에 남아 있습니다");

		// 키도 같은 버튼으로 되돌린다. 키보드로 눌러도 되고, 그러면 초점은 그 키 버튼으로 간다.
		check(!context.computeOnClient(minecraft -> Widgets.visible(((ModuleSettingsScreen) Game.screen()).resetButton(ModuleSettingsScreen.KEY))), "기본 키인데 되돌리기 버튼이 있습니다");
		context.runOnClient(minecraft -> CafeteriaClient.zoomKey.setKey(Keys.keyboard(TestKeys.F9)));
		context.waitTicks(2);
		check(context.computeOnClient(minecraft -> Widgets.visible(((ModuleSettingsScreen) Game.screen()).resetButton(ModuleSettingsScreen.KEY))), "키를 바꿨는데 되돌리기 버튼이 없습니다");
		context.runOnClient(minecraft -> Game.screen().setFocused(((ModuleSettingsScreen) Game.screen()).resetButton(ModuleSettingsScreen.KEY)));
		context.getInput().pressKey(Keys.ENTER);
		context.waitTicks(2);
		check(CafeteriaClient.zoomKey.isDefault(), "되돌리기 버튼이 키를 되돌리지 않았습니다: " + CafeteriaClient.zoomKey.saveString());
		check(context.computeOnClient(minecraft -> Game.screen().getFocused() != null && Game.screen().getFocused() == ((ModuleSettingsScreen) Game.screen()).settingWidget(ModuleSettingsScreen.KEY)), "키보드로 키를 되돌린 뒤 초점이 키 버튼에 있지 않습니다");

		context.clickScreenButton("cafeteria.screen.reset");
		check(Modules.ZOOM.smooth.get() == !smooth, "기본값으로를 한 번만 눌렀는데 값이 돌아갔습니다");
		buttonBox(context, "cafeteria.screen.reset_again");
		context.waitTicks(61);
		buttonBox(context, "cafeteria.screen.reset");
		check(Modules.ZOOM.smooth.get() == !smooth, "기본값으로를 한 번만 누르고 기다렸는데 값이 돌아갔습니다");
		context.clickScreenButton("cafeteria.screen.reset");
		context.waitTicks(40);
		context.clickScreenButton("cafeteria.screen.reset_again");
		check(Modules.ZOOM.smooth.get() == smooth, "기본값으로를 두 번 눌렀는데 값이 돌아가지 않았습니다");
		buttonBox(context, "cafeteria.screen.reset");
		context.setScreen(() -> null);
	}

	/** 콤보와 리치, 맞은 거리의 유지 시간 슬라이더: 왼쪽 끝은 0.5초, 오른쪽 끝은 무기한이고 그 바로 앞이 10초다. 무기한은 저장했다가 읽어도 무기한이다. */
	static void testHoldSliders(ClientGameTestContext context, TestInput input) {
		checkHoldSlider(context, input, Modules.COMBO, Modules.COMBO.hold);
		checkHoldSlider(context, input, Modules.REACH, Modules.REACH.hold);
		checkHoldSlider(context, input, Modules.REACH_TAKEN, Modules.REACH_TAKEN.hold);
	}

	static void checkHoldSlider(ClientGameTestContext context, TestInput input, HudElement element, HoldSetting hold) {
		String forever = translated(context, "cafeteria.hold_time.forever");
		context.setScreen(() -> new ModuleSettingsScreen(null, element));
		context.waitTicks(2);
		checkHoldText(context, element, hold, translated(context, "cafeteria.hold_time.seconds", "3.0"), "처음");
		int[] slider = context.computeOnClient(minecraft -> {
			AbstractWidget widget = ((ModuleSettingsScreen) Game.screen()).settingWidget(hold.id());
			return new int[] {widget.getX(), widget.getY() + widget.getHeight() / 2, widget.getWidth()};
		});
		clickAt(context, slider[0] + slider[2] - 1, slider[1]);
		checkHoldText(context, element, hold, forever, "오른쪽 끝을 눌렀을 때");
		context.takeScreenshot("settings-" + element.id() + "-forever");
		input.pressKey(Keys.LEFT);
		checkHoldText(context, element, hold, translated(context, "cafeteria.hold_time.seconds", "10.0"), "무기한에서 왼쪽 방향키를 눌렀을 때");
		clickAt(context, slider[0], slider[1]);
		checkHoldText(context, element, hold, translated(context, "cafeteria.hold_time.seconds", "0.5"), "왼쪽 끝을 눌렀을 때");
		context.setScreen(() -> null);

		String read = context.computeOnClient(minecraft -> {
			hold.set(hold.max());
			JsonObject saved = element.toJson();
			hold.reset();
			element.fromJson(saved);
			String text = hold.format();
			hold.reset();
			return text;
		});
		check(read.equals(forever), "무기한으로 저장한 유지 시간이 다시 읽을 때 바뀌었습니다 (" + element.id() + "): " + read);
	}

	/** 열린 세부 화면의 유지 시간 슬라이더에 적힌 값. */
	static void checkHoldText(ClientGameTestContext context, HudElement element, HoldSetting hold, String expected, String when) {
		String shown = context.computeOnClient(minecraft -> {
			AbstractWidget widget = ((ModuleSettingsScreen) Game.screen()).settingWidget(hold.id());
			return widget == null ? "슬라이더가 없음" : widget.getMessage().getString();
		});
		check(shown.endsWith(": " + expected), element.id() + " 의 유지 시간 슬라이더가 다릅니다 (" + when + "): " + shown + " (기대 " + expected + ")");
	}

	/** 모든 설정에 무엇이 달라지는지 적은 설명이 두 언어에 있고, 두 번역 파일의 키는 같다. 설명이 없는 설정에는 툴팁이 달리지 않는다. */
	static void testSettingDescriptions(ClientGameTestContext context) {
		JsonObject korean = translations("ko_kr");
		JsonObject english = translations("en_us");
		check(korean.keySet().equals(english.keySet()), "두 번역 파일의 키가 다릅니다");
		List<String> missing = new ArrayList<>();

		for (Module module : Modules.ALL) {
			for (Setting<?> setting : module.settings()) {
				String key = "cafeteria.setting." + setting.id() + ".desc";

				if (!korean.has(key) && !missing.contains(setting.id())) {
					missing.add(setting.id());
				}
			}
		}

		check(missing.isEmpty(), "설명이 없는 설정이 " + missing.size() + "개 있습니다: " + missing);
		Module plain = new Module("gametest_plain", false) {
			{
				add(new NumberSetting("gametest_plain_number", 1.0, 0.0, 10.0, 1.0, ""));
			}
		};
		context.setScreen(() -> new ModuleSettingsScreen(null, plain));
		check(context.computeOnClient(minecraft -> tooltipOf(((ModuleSettingsScreen) Game.screen()).settingWidget("gametest_plain_number")) == null), "설명 번역이 없는 설정에 툴팁이 달려 있습니다");
		context.setScreen(() -> null);
	}

	/** 열려 있는 모듈 목록("전체" 탭)에서 그 모듈의 카드 둘째 줄에 보이는 글. */
	static String cardNote(ClientGameTestContext context, Module module) {
		return context.computeOnClient(minecraft -> ((CafeteriaScreen) Game.screen()).cardNote(Modules.ALL.indexOf(module)));
	}

	/** 매크로 목록을 이 매크로들로 바꾼다. */
	static void setMacros(ClientGameTestContext context, MacroModule.Macro... macros) {
		context.runOnClient(minecraft -> {
			Modules.MACRO.macros().clear();
			Modules.MACRO.macros().addAll(List.of(macros));
		});
	}

	/** 열려 있는 매크로 화면에서 보이는 줄의 글. */
	static List<String> shownMacros(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> {
			List<String> shown = new ArrayList<>();

			for (var child : Game.screen().children()) {
				if (child instanceof net.minecraft.client.gui.components.EditBox box && Widgets.visible(box)) {
					shown.add(box.getValue());
				}
			}

			return shown;
		});
	}

	/** 명령어 자동완성은 치고 있는 줄 바로 아래에, 아래에 자리가 없으면 바로 위에 뜬다. 치고 있는 글을 가리지 않는다. */
	static void testMacroSuggestions(ClientGameTestContext context, TestInput input) {
		withGuiSize(context, input, 320, 180, () -> {
			setMacros(context, new MacroModule.Macro(TestKeys.F6, ""), new MacroModule.Macro(TestKeys.F7, ""), new MacroModule.Macro(TestKeys.F8, ""));
			context.setScreen(() -> new MacroScreen(null));
			input.setCursorPos(2, 2);

			for (int row : new int[] {0, 2}) {
				int[] box = context.computeOnClient(minecraft -> {
					List<net.minecraft.client.gui.components.EditBox> boxes = new ArrayList<>();

					for (var child : Game.screen().children()) {
						if (child instanceof net.minecraft.client.gui.components.EditBox edit) {
							boxes.add(edit);
						}
					}

					var edit = boxes.get(row);
					edit.setValue("/");
					Game.screen().setFocused(edit);
					return new int[] {edit.getX(), edit.getY(), edit.getWidth(), edit.getHeight()};
				});
				context.waitTicks(5);
				context.runOnClient(minecraft -> ((MacroScreen) Game.screen()).suggestions().showSuggestions(false));
				context.waitTicks(5);
				BufferedImage image = readImage(context.takeScreenshot("macro-suggestions-row-" + row));
				// 목록의 글자는 고른 첫 줄이 노란색(0xFFFF00), 나머지가 회색(0xAAAAAA)이다. 첫째 줄의 목록은 아래로, 셋째 줄의 목록은 위로 펼쳐진다.
				// 쳐 둔 "/" 도 회색이라 그 오른쪽만 본다.
				java.util.function.IntPredicate yellow = rgb -> near(rgb, 0xFFFF00, 3);
				int shown = countPixels(context, image, row == 0 ? new int[] {box[0], box[1] + 20, box[2], 16} : new int[] {box[0], box[1] - 7 * 12 - 4, box[2], 16}, yellow);
				int covered = countPixels(context, image, new int[] {box[0] + 12, box[1] + 3, box[2] - 15, 14}, yellow.or(rgb -> near(rgb, 0xAAAAAA, 3)));
				check(shown >= 10 && covered == 0, (row + 1) + "째 줄의 자동완성이 그 줄 바로 " + (row == 0 ? "아래" : "위") + "에 있지 않습니다: 고른 제안 " + shown + "픽셀, 글자칸을 가린 글자 " + covered + "픽셀");
				// 목록에 덮인 옆 줄의 안내 글자(0x555555)와 글자칸의 테두리(밝은 회색)가 목록을 뚫고 보이지 않는다.
				int hint = countPixels(context, image, new int[] {box[0], row == 0 ? box[1] + 22 : box[1] - 7 * 12 - 1, box[2] - 6, 7 * 12}, rgb -> near(rgb, 0x555555, 3));
				int border = image.getRGB(box[0] + box[2] - 12, row == 0 ? box[1] + 24 : box[1] - 24) & 0xFF;
				check(hint == 0 && border < 0x30, (row + 1) + "째 줄의 자동완성에 덮인 줄이 비쳐 보입니다: 안내 글자 " + hint + "픽셀, 테두리 밝기 " + border);
			}

			context.setScreen(() -> null);
		});
		setMacros(context);
	}

	/** 색 화면도 같은 패널을 쓴다: 어느 크기에서도 위젯·색상 막대·큰 네모가 패널 안에 있고 겹치지 않는다. 쓰이지 않는 불투명도는 고르지 않고 코드는 여섯 자리다. */
	static void testColorPanel(ClientGameTestContext context, TestInput input) {
		ColorSetting color = Modules.CHAT_TIME.color;

		for (int[] size : new int[][] {{640, 360}, {427, 240}, {320, 240}, {320, 180}}) {
			withGuiSize(context, input, size[0], size[1], () -> {
				String where = "GUI " + size[0] + "x" + size[1] + " 색 화면";
				context.setScreen(() -> new ColorPickerScreen(null, color));
				int[] panel = checkPanelLayout(context, where, size);
				int[][] areas = context.computeOnClient(minecraft -> {
					ColorPickerScreen screen = (ColorPickerScreen) Game.screen();
					int[] square = screen.squareBounds();
					return new int[][] {{square[0], square[1], square[2], square[2]}, screen.hueBarBounds()};
				});

				for (int[] area : areas) {
					check(area[0] >= panel[0] && area[1] >= panel[1] && area[0] + area[2] <= panel[0] + panel[2] && area[1] + area[3] <= panel[1] + panel[3] - 30,
						where + ": 고르는 곳 " + Arrays.toString(area) + " 이 패널 " + Arrays.toString(panel) + " 의 본문 밖에 있습니다");
					context.computeOnClient(ScreenTests::visibleWidgets).forEach((name, box) -> check(!overlaps(area, box), where + ": 고르는 곳 " + Arrays.toString(area) + " 과 \"" + name + "\" 이(가) 겹칩니다 " + Arrays.toString(box)));
				}

				check(!overlaps(areas[0], areas[1]) && areas[0][2] >= 60, where + ": 큰 네모가 색상 막대와 겹치거나 너무 작습니다: " + Arrays.toString(areas[0]) + " " + Arrays.toString(areas[1]));
				input.setCursorPos(2, 2);
				context.takeScreenshot("color-panel-" + size[0] + "x" + size[1]);
				context.setScreen(() -> null);
			});
		}

		// 예전에 저장한 반투명 값도 열린다. 고르지 않고 취소하면 그 값 그대로다. 완료하면 화면에 보이던 대로 불투명이다.
		context.runOnClient(minecraft -> color.set(0x80FF0000));
		context.setScreen(() -> new ColorPickerScreen(null, color));
		String code = context.computeOnClient(minecraft -> firstEditBox(minecraft).getValue());
		check(code.equals("#FF0000"), "색 코드가 여섯 자리(#FF0000)가 아닙니다: " + code);
		context.clickScreenButton("gui.cancel");
		check(color.get() == 0x80FF0000, "고르지 않고 취소했는데 저장된 값이 바뀌었습니다: " + Integer.toHexString(color.get()));
		context.setScreen(() -> new ColorPickerScreen(null, color));
		context.clickScreenButton("gui.done");
		check(color.get() == 0xFFFF0000 && color.toJson().getAsString().equals("#FFFF0000"), "완료했는데 값이 불투명한 여덟 자리가 아닙니다: " + color.toJson());
		context.runOnClient(minecraft -> color.reset());
	}

	/** 틀린 색 코드는 빨갛고 그동안은 [완료]도 Enter 도 듣지 않는다. 맞는 코드에서 Enter 는 [완료]다. 키보드로 고른 버튼에서는 Enter 가 그 버튼을 누른다. */
	static void testColorCode(ClientGameTestContext context, TestInput input) {
		ColorSetting color = Modules.CHAT_TIME.color;
		int before = color.get();
		context.setScreen(() -> new ColorPickerScreen(null, color));
		input.setCursorPos(2, 2);

		for (String wrong : new String[] {"#12", "", "#GGGGGG", "#3A7BD55"}) {
			context.runOnClient(minecraft -> {
				firstEditBox(minecraft).setValue(wrong);
				Game.screen().setFocused(firstEditBox(minecraft));
			});
			input.pressKey(Keys.ENTER);
			check(onScreen(context, ColorPickerScreen.class), "틀린 코드 \"" + wrong + "\" 에서 Enter 를 눌렀는데 화면이 닫혔습니다");
			check(!context.computeOnClient(minecraft -> buttonActive(minecraft, "gui.done")), "틀린 코드 \"" + wrong + "\" 인데 [완료]를 누를 수 있습니다");
		}

		context.runOnClient(minecraft -> firstEditBox(minecraft).setValue("#12"));
		context.waitTick();
		int[] box = context.computeOnClient(minecraft -> new int[] {firstEditBox(minecraft).getX(), firstEditBox(minecraft).getY(), 24, 20});
		java.util.function.IntPredicate red = rgb -> (rgb >> 16) > 200 && (rgb >> 8 & 0xFF) < 130 && (rgb & 0xFF) < 130;
		int wrongRed = countPixels(context, readImage(context.takeScreenshot("color-code-wrong")), box, red);
		context.runOnClient(minecraft -> firstEditBox(minecraft).setValue("#3A7BD5"));
		context.waitTick();
		int rightRed = countPixels(context, readImage(context.takeScreenshot("color-code-right")), box, red);
		check(wrongRed >= 10 && rightRed == 0, "틀린 코드만 빨갛게 보여야 합니다: 틀린 코드 " + wrongRed + "픽셀, 맞는 코드 " + rightRed + "픽셀");
		check(context.computeOnClient(minecraft -> buttonActive(minecraft, "gui.done")), "맞는 코드인데 [완료]를 누를 수 없습니다");
		input.pressKey(Keys.ENTER);
		check(inGame(context) && color.get() == 0xFF3A7BD5, "맞는 코드에서 Enter 가 [완료]가 아닙니다: " + Integer.toHexString(color.get()));
		context.runOnClient(minecraft -> color.set(before));

		// 틀린 코드를 치다가 네모를 누르면 고른 색의 코드로 바뀌고 다시 [완료]할 수 있다. 색상표를 마우스로 누른 뒤의 Enter 도 [완료]다.
		context.setScreen(() -> new ColorPickerScreen(null, color));
		int[] square = context.computeOnClient(minecraft -> {
			firstEditBox(minecraft).setValue("#12");
			return ((ColorPickerScreen) Game.screen()).squareBounds();
		});
		clickAt(context, square[0] + 1, square[1] + square[2] - 1);
		check(context.computeOnClient(minecraft -> buttonActive(minecraft, "gui.done") && ColorPickerScreen.parseHex(firstEditBox(minecraft).getValue()) != null), "네모에서 색을 골랐는데 틀린 코드가 남아 있습니다");
		int[] swatch = context.computeOnClient(minecraft -> {
			for (var child : Game.screen().children()) {
				if (child instanceof AbstractButton button && button.getMessage().getString().isEmpty()) {
					return new int[] {button.getX() + 3, button.getY() + 3};
				}
			}

			throw new AssertionError("색상표가 없습니다");
		});
		clickAt(context, swatch[0], swatch[1]);
		context.runOnClient(minecraft -> minecraft.setLastInputType(net.minecraft.client.InputType.MOUSE));
		input.pressKey(Keys.ENTER);
		check(inGame(context) && color.get() == ColorSetting.PALETTE[0], "색상표를 누른 뒤 Enter 가 [완료]가 아닙니다: " + Integer.toHexString(color.get()));
		context.runOnClient(minecraft -> color.set(before));

		// Tab 으로 [취소]까지 가서 Enter 를 누르면 취소다.
		context.setScreen(() -> new ColorPickerScreen(null, color));
		context.runOnClient(minecraft -> firstEditBox(minecraft).setValue("#3A7BD5"));
		String cancel = context.computeOnClient(minecraft -> Component.translatable("gui.cancel").getString());

		for (int i = 0; i < 30 && !context.computeOnClient(minecraft -> Game.screen().getFocused() instanceof AbstractButton button && button.getMessage().getString().equals(cancel)); i++) {
			input.pressKey(Keys.TAB);
		}

		input.pressKey(Keys.ENTER);
		check(inGame(context) && color.get() == before, "Tab 으로 고른 [취소]에서 Enter 를 눌렀는데 취소되지 않았습니다: " + Integer.toHexString(color.get()));
	}

	/** 누르고 있어서 되풀이된 Enter 는 새로 누른 것이 아니다: 키 버튼을 누른 Enter 가 그대로 키가 되지 않는다 (모듈의 키, 매크로의 키). */
	static void testHeldEnterKey(ClientGameTestContext context, TestInput input) {
		check(hitboxKeyName(context).equals("key.keyboard.unknown"), "히트박스 키가 이미 정해져 있어 이 검사가 뜻이 없습니다: " + hitboxKeyName(context));
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.HITBOX));
		holdEnterOn(context, input, minecraft -> ((ModuleSettingsScreen) Game.screen()).settingWidget(ModuleSettingsScreen.KEY));
		String held = hitboxKeyName(context);
		input.pressKey(TestKeys.F9);
		String pressed = hitboxKeyName(context);
		clearHitboxKey(context);

		setMacros(context, new MacroModule.Macro(TestKeys.F8, "하나"));
		context.setScreen(() -> new MacroScreen(null));
		holdEnterOn(context, input, minecraft -> ((MacroScreen) Game.screen()).keyButton(0));
		int heldMacro = Modules.MACRO.macros().get(0).key;
		input.pressKey(TestKeys.F7);
		int pressedMacro = Modules.MACRO.macros().get(0).key;
		context.setScreen(() -> null);
		setMacros(context);
		check(held.equals("key.keyboard.unknown") && heldMacro == TestKeys.F8, "키 버튼을 누른 Enter 를 누르고 있었더니 키가 정해졌습니다: 모듈 " + held + ", 매크로 " + heldMacro);
		check(pressed.equals("key.keyboard.f9") && pressedMacro == TestKeys.F7, "키를 기다리는 중에 새로 누른 F9, F7 이 키가 되지 않았습니다: 모듈 " + pressed + ", 매크로 " + pressedMacro);
	}

	/** 앞 화면에서 누르던 Enter 는 새로 열린 화면이나 돌아간 화면에서 아무 일도 하지 않는다 (세부 화면의 색 버튼 → 색 화면, 색 화면의 [완료] → 세부 화면). */
	static void testHeldEnterScreens(ClientGameTestContext context, TestInput input) {
		ColorSetting color = Modules.HITBOX.color;
		int before = color.get();
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.HITBOX));
		holdEnterOn(context, input, minecraft -> ((ModuleSettingsScreen) Game.screen()).settingWidget(color.id()));
		boolean stayed = onScreen(context, ColorPickerScreen.class);

		context.setScreen(() -> new ColorPickerScreen(new ModuleSettingsScreen(null, Modules.HITBOX), color));
		holdEnterOn(context, input, ScreenTests::firstEditBox);
		String keyText = context.computeOnClient(minecraft -> Game.screen() instanceof ModuleSettingsScreen settings ? settings.settingWidget(ModuleSettingsScreen.KEY).getMessage().getString() : "다른 화면");
		String noKey = context.computeOnClient(minecraft -> Component.translatable("cafeteria.macro.no_key").getString());
		context.setScreen(() -> null);
		clearHitboxKey(context);
		context.runOnClient(minecraft -> {
			color.set(before);
			minecraft.setLastInputType(net.minecraft.client.InputType.MOUSE);
		});
		check(stayed && keyText.endsWith(noKey), "누르고 있던 Enter 가 바뀐 화면에서도 일했습니다: 색 버튼에서 누르고 있으면 색 화면에 머무름 " + stayed + ", [완료]에서 누르고 있은 뒤의 키 버튼: " + keyText);
	}

	/** 목록 화면에서도 누르고 있는 Enter 는 한 번 누른 것이다: 위치를 모두 되돌릴지 묻는 화면에 저절로 답하지 않고, 전체 스위치가 켜졌다 꺼졌다 하지 않는다. */
	static void testHeldEnterMenu(ClientGameTestContext context, TestInput input) {
		context.setScreen(() -> new CafeteriaScreen(null));
		int[] reset = buttonBox(context, "cafeteria.screen.reset_all");
		holdEnterOn(context, input, minecraft -> widgetAt(minecraft, reset[0] + 5, reset[1] + 5));
		boolean asking = onScreen(context, ConfirmScreen.class);

		context.setScreen(() -> new CafeteriaScreen(null));
		int[] master = context.computeOnClient(minecraft -> ((CafeteriaScreen) Game.screen()).masterSwitchCenter());
		holdEnterOn(context, input, minecraft -> widgetAt(minecraft, master[0], master[1]));
		boolean off = !MasterSwitch.isOn();
		context.setScreen(() -> null);
		context.runOnClient(minecraft -> {
			MasterSwitch.set(true);
			minecraft.setLastInputType(net.minecraft.client.InputType.MOUSE);
			ConfigManager.save();
		});
		check(asking && off, "누르고 있던 Enter 를 여러 번 누른 것으로 봤습니다: 위치 초기화를 묻는 화면이 남아 있음 " + asking + ", 전체 스위치가 꺼진 채로 있음 " + off);
	}

	/** 마우스로 고른 색을 Enter 로 마치면 돌아간 화면은 초점을 어디에도 두지 않는다. 초점을 두면 목록이 움직이고, 다음 Enter 가 그 버튼을 누른다. */
	static void testColorEnterFocus(ClientGameTestContext context, TestInput input) {
		ColorSetting color = Modules.HITBOX.color;
		int before = color.get();
		context.runOnClient(minecraft -> minecraft.setLastInputType(net.minecraft.client.InputType.MOUSE));
		context.setScreen(() -> new ColorPickerScreen(new ModuleSettingsScreen(null, Modules.HITBOX), color));
		int[] square = context.computeOnClient(minecraft -> ((ColorPickerScreen) Game.screen()).squareBounds());
		clickAt(context, square[0] + 1, square[1] + 1);
		input.pressKey(Keys.ENTER);
		boolean back = onScreen(context, ModuleSettingsScreen.class);
		boolean focused = context.computeOnClient(minecraft -> Game.screen() != null && Game.screen().getFocused() != null);
		context.setScreen(() -> null);
		context.runOnClient(minecraft -> color.set(before));
		check(back && !focused, "마우스로 색을 고르고 Enter 를 누르면 초점 없이 세부 화면으로 돌아와야 합니다: 세부 화면 " + back + ", 초점 " + focused);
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

	/** 열려 있는 화면에서 그 글자의 버튼을 누를 수 있는지. */
	static boolean buttonActive(Minecraft minecraft, String translationKey) {
		String text = Component.translatable(translationKey).getString();

		for (var child : Game.screen().children()) {
			if (child instanceof AbstractButton button && button.getMessage().getString().equals(text)) {
				return button.active;
			}
		}

		throw new AssertionError("버튼이 없습니다: " + text);
	}

	/**
	 * 메뉴를 열고 그 모듈의 카드가 목록 안에 다 보이도록 굴린다. 돌려주는 값은 카드의 왼쪽 X, 위 Y, 스위치 가운데 X.
	 * 카드 높이는 35픽셀이다. "전체" 탭이라 카드 순서는 Modules.ALL 과 같다.
	 */
	static int[] openMenuAt(ClientGameTestContext context, Module module) {
		int index = Modules.ALL.indexOf(module);
		CafeteriaScreen.forgetPlace();
		context.setScreen(() -> new CafeteriaScreen(null));
		int listTop = context.computeOnClient(minecraft -> ((CafeteriaScreen) Game.screen()).listTop());
		int listBottom = context.computeOnClient(minecraft -> ((CafeteriaScreen) Game.screen()).listBottom());
		int hidden = context.computeOnClient(minecraft -> ((CafeteriaScreen) Game.screen()).cardY(index));

		if (hidden + 35 > listBottom) {
			context.runOnClient(minecraft -> Inputs.mouseScrolled(Game.screen(), 100, 100, -(hidden + 35 - listBottom) / (double) CafeteriaScreen.WHEEL_STEP));
		}

		int[] card = context.computeOnClient(minecraft -> {
			CafeteriaScreen screen = (CafeteriaScreen) Game.screen();
			return new int[] {screen.cardX(index), screen.cardY(index), screen.switchCenterX(index)};
		});
		check(card[1] >= listTop && card[1] + 35 <= listBottom, "메뉴를 굴려도 " + module.id() + " 카드가 목록 안에 들어오지 않습니다: " + Arrays.toString(card));
		return card;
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
