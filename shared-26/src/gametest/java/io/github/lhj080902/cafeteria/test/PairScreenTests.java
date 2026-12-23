package io.github.lhj080902.cafeteria.test;

import io.github.lhj080902.cafeteria.util.KeyCodes;
import com.google.gson.JsonObject;
import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.gui.CafeteriaScreen;
import io.github.lhj080902.cafeteria.gui.ChatSearchBar;
import io.github.lhj080902.cafeteria.gui.ModuleSettingsScreen;
import io.github.lhj080902.cafeteria.gui.Palette;
import io.github.lhj080902.cafeteria.module.MacroModule;
import io.github.lhj080902.cafeteria.module.Module;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.components.AbstractButton;
import io.github.lhj080902.cafeteria.gui.MacroScreen;
import io.github.lhj080902.cafeteria.module.ScreenshotModule;
import io.github.lhj080902.cafeteria.util.ScreenshotClipboard;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.repository.PackRepository;
import org.lwjgl.sdl.SDLScancode;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static io.github.lhj080902.cafeteria.test.ChatTests.*;
import static io.github.lhj080902.cafeteria.test.Checks.*;
import static io.github.lhj080902.cafeteria.test.Inputs.*;
import static io.github.lhj080902.cafeteria.test.PairHelpers.*;
import static io.github.lhj080902.cafeteria.test.PairWorldTests.*;
import static io.github.lhj080902.cafeteria.test.ScreenTests.*;
import static io.github.lhj080902.cafeteria.test.TreeHelpers.*;

/**
 * 26.3 과 26.4 가 함께 쓰는 게임 테스트: Cafeteria 메뉴·세부 설정·매크로 화면과 바닐라 화면.
 * 네 판이 같은 것은 shared 의 ScreenTests 에, 1.x 는 shared-1x 의 같은 이름 클래스에 있다.
 * 판마다 있는 CafeteriaClientGameTest.runTest 가 그 판의 차례대로 부른다.
 */
final class PairScreenTests {
	private PairScreenTests() {
	}

	/**
	 * 깨끗한 메뉴 배경: ESC 메뉴와 모드 설정을 열어도 뒤 화면이 흐려지거나 검게 가려지지 않아야 한다.
	 * 모듈을 끄면 바닐라처럼 흐려진다.
	 */
	static void testMenuBackground(ClientGameTestContext context) {
		check(Modules.MENU_BACKGROUND.isEnabled(), "깨끗한 메뉴 배경은 기본으로 켜져 있어야 합니다");
		// HUD 와 채팅이 비교 영역에 끼어들지 않게 잠시 숨긴다 (F1 과 같은 상태).
		context.runOnClient(minecraft -> hideHud(minecraft, true));
		context.waitTicks(3);
		double[] game = brightnessAndSharpness(context.takeScreenshot("background-game"));

		context.setScreen(() -> new PauseScreen(true));
		context.waitTicks(3);
		double[] pause = brightnessAndSharpness(context.takeScreenshot("background-pause-clean"));
		context.setScreen(() -> new CafeteriaScreen(null));
		context.waitTicks(3);
		double[] menu = brightnessAndSharpness(context.takeScreenshot("background-menu-clean"));

		// 어둡게 0% 면 게임 화면과 똑같이 보인다.
		context.runOnClient(minecraft -> Modules.MENU_BACKGROUND.dim.set(0.0));
		context.waitTicks(3);
		double[] noDim = brightnessAndSharpness(context.takeScreenshot("background-menu-no-dim"));
		context.runOnClient(minecraft -> Modules.MENU_BACKGROUND.dim.reset());

		// 모듈을 끄면 바닐라 배경(흐림 + 어둡게)으로 돌아간다.
		context.runOnClient(minecraft -> Modules.MENU_BACKGROUND.setEnabled(false));
		context.setScreen(() -> new PauseScreen(true));
		context.waitTicks(3);
		double[] vanilla = brightnessAndSharpness(context.takeScreenshot("background-pause-vanilla"));
		context.runOnClient(minecraft -> {
			Modules.MENU_BACKGROUND.setEnabled(true);
			hideHud(minecraft, false);
		});
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);

		CafeteriaClient.LOGGER.info(
			"CAFETERIA GAMETEST: 배경 밝기/선명도 — 게임 {}/{}, ESC {}/{}, 모드 설정 {}/{}, 어둡게 0% {}/{}, 바닐라 ESC {}/{}",
			round(game[0]), round(game[1]), round(pause[0]), round(pause[1]), round(menu[0]), round(menu[1]),
			round(noDim[0]), round(noDim[1]), round(vanilla[0]), round(vanilla[1]));

		check(game[0] > 40.0 && game[1] > 1.0, "비교할 게임 화면이 너무 어둡거나 밋밋합니다: " + game[0] + ", " + game[1]);

		for (double[] clean : List.of(pause, menu)) {
			// 기본값(어둡게 25%)이면 밝기가 75% 로 줄 뿐이고 흐려지지는 않는다.
			check(clean[0] > game[0] * 0.70 && clean[0] < game[0] * 0.80, "메뉴 배경 밝기가 예상(75%)과 다릅니다: " + game[0] + " → " + clean[0]);
			check(clean[1] > game[1] * 0.70, "메뉴 배경이 흐려졌습니다: 선명도 " + game[1] + " → " + clean[1]);
		}

		check(Math.abs(noDim[0] - game[0]) < game[0] * 0.02 && Math.abs(noDim[1] - game[1]) < game[1] * 0.05,
			"어둡게 0% 인데 게임 화면과 다릅니다: " + game[0] + "/" + game[1] + " → " + noDim[0] + "/" + noDim[1]);
		check(vanilla[1] < pause[1] * 0.6, "모듈을 껐는데 바닐라 흐림 효과가 돌아오지 않았습니다: 선명도 " + pause[1] + " → " + vanilla[1]);
	}

	/**
	 * 모드 설정 화면의 키 버튼 (1.9.1): 누르고 새 키를 누르면 조작 설정의 그 키가 바뀌고(같은 값, options.txt 에 저장), Esc 는 키 없음,
	 * 마우스 가운데·엄지 버튼도 된다. 다른 키 설정과 겹치면 26.3 바닐라 조작 설정과 같은 노란 [ ] (키 이름은 흰색) 와 툴팁. "기본값으로"는 키도 되돌린다.
	 * 키가 있는 다른 모듈(줌·프리룩·풀브라이트·히트박스·매크로·핫바 빠른 변경·겉날개 스왑)에도 같은 버튼이 있고, 키가 없는 모듈에는 없다.
	 */
	static void testModuleKeyButton(ClientGameTestContext context, TestInput input) {
		KeyMapping key = CafeteriaClient.chatSearchKey;
		String label = context.computeOnClient(minecraft -> Component.translatable("cafeteria.screen.key", "").getString());
		String pressKey = context.computeOnClient(minecraft -> Component.translatable("cafeteria.macro.press_key").getString());
		String noKey = context.computeOnClient(minecraft -> Component.translatable("cafeteria.macro.no_key").getString());
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.CHAT_SEARCH));
		check(keyButtonText(context, label) != null, "채팅 검색 설정 화면에 키 버튼이 없습니다");

		// 1) 지금 키가 보인다. 다른 키 설정과 겹치면(Xaero's Minimap 의 미니맵 설정 키도 기본이 Y) 노란 [ Y ] 이고 툴팁이 붙는다.
		check(keyButtonText(context, label).equals(expectedKeyText(context, key, label)),
			"키 버튼 글자가 다릅니다: " + keyButtonText(context, label) + " (기대 " + expectedKeyText(context, key, label) + ")");
		check(keyButtonHasTooltip(context, label) == expectedKeyText(context, key, label).startsWith(label + "[ "), "키가 겹칠 때만 키 버튼에 툴팁이 있어야 합니다");

		// 2) 버튼을 누르면 키를 기다린다. 아무도 쓰지 않는 키를 누르면 그 키로 바뀌고, 조작 설정(options.txt)에도 저장된다. 설정 화면은 그대로다.
		int free = freeKey(context);
		InputConstants.Key freeKey = InputConstants.Type.KEYBOARD.getOrCreate(free);
		clickKeyButton(context, label);
		String waiting = keyButtonText(context, label);
		check(waiting.equals(label + "> " + pressKey + " <"), "키 버튼을 눌렀는데 키를 기다리지 않습니다: " + waiting);
		input.pressKey(free);
		check(KeyMappingHelper.getBoundKeyOf(key).equals(freeKey), "키 버튼으로 채팅 검색 키가 바뀌지 않았습니다: " + KeyMappingHelper.getBoundKeyOf(key).getName());
		check(context.computeOnClient(minecraft -> minecraft.gui.screen() instanceof ModuleSettingsScreen), "키를 정했는데 설정 화면이 닫혔습니다");
		check(keyButtonText(context, label).equals(expectedKeyText(context, key, label)), "바꾼 키가 버튼에 보이지 않습니다: " + keyButtonText(context, label));
		String saved = optionsValue(context, "key_" + key.getName());
		check(freeKey.getName().equals(saved), "바꾼 키가 options.txt 에 저장되지 않았습니다: " + saved + " (기대 " + freeKey.getName() + ")");

		// 기다리는 중에 빈 곳을 왼쪽 클릭하면 기다리기를 그만두고 키는 그대로다.
		clickKeyButton(context, label);
		check(keyButtonText(context, label).equals(waiting), "키 버튼을 다시 눌렀는데 키를 기다리지 않습니다: " + keyButtonText(context, label));
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(4, 4, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseReleased(mouse(4, 4, InputConstants.MOUSE_BUTTON_LEFT));
		});
		check(KeyMappingHelper.getBoundKeyOf(key).equals(freeKey) && keyButtonText(context, label).equals(expectedKeyText(context, key, label)),
			"키를 기다리는 중에 빈 곳을 눌렀는데 기다리기가 끝나지 않았거나 키가 바뀌었습니다: " + keyButtonText(context, label));

		// 3) 바꾼 키로 게임 중에 채팅 검색이 열린다.
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		input.pressKey(free);
		context.waitForScreen(ChatScreen.class);
		check(context.computeOnClient(minecraft -> minecraft.gui.screen().getFocused() instanceof ChatSearchBar), "바꾼 키로 연 채팅에서 초점이 검색칸에 있지 않습니다");
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);

		// 4) 키를 기다리는 중에 Esc 를 누르면 키 없음이 된다 (설정 화면은 닫히지 않는다). 마우스 엄지 버튼도 키로 정할 수 있다.
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.CHAT_SEARCH));
		clickKeyButton(context, label);
		input.pressKey(InputConstants.KEY_ESCAPE);
		check(context.computeOnClient(minecraft -> minecraft.gui.screen() instanceof ModuleSettingsScreen), "키를 기다리는 중에 Esc 를 눌렀더니 설정 화면이 닫혔습니다");
		check(key.isUnbound() && keyButtonText(context, label).equals(label + noKey), "Esc 로 키 없음이 되지 않았습니다: " + keyButtonText(context, label));
		clickKeyButton(context, label);
		context.runOnClient(minecraft -> minecraft.gui.screen().mouseClicked(mouse(4, 4, InputConstants.MOUSE_BUTTON_4), false));
		InputConstants.Key thumb = InputConstants.Type.MOUSE.getOrCreate(InputConstants.MOUSE_BUTTON_4);
		check(KeyMappingHelper.getBoundKeyOf(key).equals(thumb), "마우스 엄지 버튼으로 키가 정해지지 않았습니다: " + KeyMappingHelper.getBoundKeyOf(key).getName());

		// 5) 다른 키 설정이 쓰는 키(인벤토리 열기)로 정하면 노란 [ ] 로 겹침을 알리고 툴팁이 붙는다.
		InputConstants.Key inventory = context.computeOnClient(minecraft -> KeyMappingHelper.getBoundKeyOf(minecraft.options.keyInventory));
		clickKeyButton(context, label);
		input.pressKey(inventory.getValue());
		String conflict = keyButtonText(context, label);
		check(KeyMappingHelper.getBoundKeyOf(key).equals(inventory) && conflict.equals(label + "[ " + inventory.getDisplayName().getString() + " ]") && keyButtonHasTooltip(context, label),
			"다른 키 설정과 겹치는데 [ ] 표시나 툴팁이 없습니다: " + conflict);
		// 겹침의 모양은 26.3 바닐라 조작 설정(KeyBindsList.KeyEntry#updateChangeButtonMessage)과 같다: [ ] 는 노랑, 그 안의 키 이름은 흰색.
		String colors = keyButtonColors(context, label);
		String vanillaColors = "[ =yellow|" + inventory.getDisplayName().getString() + "=white| ]=yellow";
		check(colors.equals(vanillaColors), "키 겹침 표시의 색이 26.3 바닐라 조작 설정과 다릅니다: " + colors + " (기대 " + vanillaColors + ")");
		String tooltip = context.computeOnClient(minecraft -> {
			StringBuilder text = new StringBuilder();

			for (var line : tooltipOf(keyButton(minecraft, label)).toCharSequence(minecraft)) {
				line.accept((index, style, codePoint) -> {
					text.appendCodePoint(codePoint);
					return true;
				});
			}

			return text.toString().replaceAll("\\s", "");
		});
		String inventoryName = context.computeOnClient(minecraft -> Component.translatable(minecraft.options.keyInventory.getName()).getString().replaceAll("\\s", ""));
		check(tooltip.contains(inventoryName), "겹침 툴팁에 겹친 키 설정 이름(" + inventoryName + ")이 없습니다: " + tooltip);
		context.takeScreenshot("module-settings-key-conflict");

		// 6) "기본값으로"는 키도 기본(Y)으로 되돌린다.
		context.clickScreenButton("cafeteria.screen.reset");
		context.clickScreenButton("cafeteria.screen.reset_again");
		check(KeyMappingHelper.getBoundKeyOf(key).equals(key.getDefaultKey()), "기본값으로를 눌렀는데 키가 기본으로 돌아가지 않았습니다: " + KeyMappingHelper.getBoundKeyOf(key).getName());
		check(keyButtonText(context, label).equals(expectedKeyText(context, key, label)), "기본 키로 돌아간 버튼 글자가 다릅니다: " + keyButtonText(context, label));
		context.takeScreenshot("module-settings-key");
		context.clickScreenButton("gui.done");
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		check(key.getDefaultKey().getName().equals(optionsValue(context, "key_" + key.getName())), "기본 키가 options.txt 에 저장되지 않았습니다");

		// 7) 키가 있는 다른 모듈에도 그 모듈의 키 버튼이 있고, 키가 없는 모듈에는 없다.
		Map<Module, KeyMapping> keyed = new java.util.LinkedHashMap<>();
		keyed.put(Modules.ZOOM, CafeteriaClient.zoomKey);
		keyed.put(Modules.FREELOOK, CafeteriaClient.freelookKey);
		keyed.put(Modules.FULLBRIGHT, CafeteriaClient.fullbrightKey);
		keyed.put(Modules.HITBOX, CafeteriaClient.hitboxKey);
		keyed.put(Modules.MACRO, CafeteriaClient.macroKey);
		keyed.put(Modules.HOTBAR_CYCLE, CafeteriaClient.hotbarCycleKey);
		keyed.put(Modules.ELYTRA_SWAP, CafeteriaClient.elytraSwapKey);

		for (Map.Entry<Module, KeyMapping> entry : keyed.entrySet()) {
			context.setScreen(() -> new ModuleSettingsScreen(null, entry.getKey()));
			String shown = keyButtonText(context, label);
			String want = expectedKeyText(context, entry.getValue(), label);
			check(want.equals(shown), entry.getKey().id() + " 설정 화면의 키 버튼이 다릅니다: " + shown + " (기대 " + want + ")");
		}

		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.NO_FOG));
		check(keyButtonText(context, label) == null, "키가 없는 모듈(안개 제거)의 설정 화면에 키 버튼이 있습니다");
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
	}

	/**
	 * 키 버튼 글자에서 label 뒤 부분을 같은 색끼리 묶은 것: "글자=색" 을 | 로 잇는다 (색은 TextColor#serialize, 색이 없으면 none).
	 * 예: 노란 [ ] 안에 흰 E 면 "[ =yellow|E=white| ]=yellow".
	 */
	static String keyButtonColors(ClientGameTestContext context, String label) {
		return context.computeOnClient(minecraft -> {
			StringBuilder runs = new StringBuilder();
			String[] color = {null};
			int[] skip = {label.codePointCount(0, label.length())};
			keyButton(minecraft, label).getMessage().getVisualOrderText().accept((index, style, codePoint) -> {
				if (skip[0] > 0) {
					skip[0]--;
					return true;
				}

				String now = style.getColor() == null ? "none" : style.getColor().serialize();

				if (!now.equals(color[0])) {
					if (color[0] != null) {
						runs.append('=').append(color[0]).append('|');
					}

					color[0] = now;
				}

				runs.appendCodePoint(codePoint);
				return true;
			});

			if (color[0] != null) {
				runs.append('=').append(color[0]);
			}

			return runs.toString();
		});
	}

	/** 그 키 설정이 키 버튼에 보일 글자: 키 이름, 키 없음, 다른 키 설정과 겹치면 [ 키 이름 ]. */
	static String expectedKeyText(ClientGameTestContext context, KeyMapping mapping, String label) {
		return context.computeOnClient(minecraft -> {
			if (mapping.isUnbound()) {
				return label + Component.translatable("cafeteria.macro.no_key").getString();
			}

			String name = mapping.getTranslatedKeyMessage().getString();

			for (KeyMapping other : minecraft.options.keyMappings) {
				// 프리룩과 핫바 빠른 변경은 일부러 같은 키를 쓰므로 두 모듈이 다 켜져 있을 때만 겹침이다 (testFreelookHotbarCycleKeyConflict).
				boolean pair = mapping == CafeteriaClient.freelookKey && other == CafeteriaClient.hotbarCycleKey
					|| mapping == CafeteriaClient.hotbarCycleKey && other == CafeteriaClient.freelookKey;
				// 줌의 기본 키는 크리에이티브의 "핫바 저장" 키와 같다. 이 쌍은 알리지 않는다 (testKeyWarnings).
				boolean zoom = mapping == CafeteriaClient.zoomKey && other == minecraft.options.keySaveHotbarActivator;
				// F3 과 함께 누르는 디버그 키들은 줌의 C 와 같아도 겹침이 아니다.
				boolean debug = Arrays.asList(minecraft.options.debugKeys).contains(other);

				if (other != mapping && other.same(mapping) && !zoom && !debug && (!pair || Modules.FREELOOK.isEnabled() && Modules.HOTBAR_CYCLE.isEnabled())) {
					return label + "[ " + name + " ]";
				}
			}

			return label + name;
		});
	}

	/**
	 * 1.21.4 에서 저장한 매크로: 설정 파일의 키는 GLFW 값이다. 읽으면 26.3 키(SDL)로 바뀌고, 26.3 에 없는 키와 매크로로 쓸 수 없는 마우스 버튼(왼쪽·오른쪽)은
	 * 키 없음이 된다. 숫자패드 점(GLFW 330)은 이름이 같은 SDL KP_DECIMAL 이 아니라 실제 키 KP_PERIOD 로 읽는다.
	 * 다시 저장하면 같은 GLFW 값(키 없음은 -1)으로 적히고 조합 키는 그대로다.
	 */
	static void testMacroKeyFile(ClientGameTestContext context) {
		JsonObject saved = context.computeOnClient(minecraft -> Modules.MACRO.toJson());
		// F8 + Ctrl, 오른쪽 Ctrl, 1 + Ctrl + Shift, 마우스 엄지(GLFW 3), F25(26.3 에 없음), 없는 키 500, 키 없음, 마우스 왼쪽(GLFW 0)·오른쪽(GLFW 1), 숫자패드 점.
		String file = "[{\"key\":297,\"modifiers\":2,\"text\":\"a\"},{\"key\":345,\"text\":\"b\"},{\"key\":49,\"modifiers\":3,\"text\":\"c\"},"
			+ "{\"key\":3,\"mouse\":true,\"text\":\"d\"},{\"key\":314,\"text\":\"e\"},{\"key\":500,\"text\":\"f\"},{\"key\":-1,\"text\":\"g\"},"
			+ "{\"key\":0,\"mouse\":true,\"text\":\"h\"},{\"key\":1,\"mouse\":true,\"text\":\"i\"},{\"key\":330,\"text\":\"j\"}]";
		JsonObject json = saved.deepCopy();
		json.add("macros", com.google.gson.JsonParser.parseString(file));
		int unknown = InputConstants.UNKNOWN.getValue();
		int control = KeyCodes.GLFW_MOD_CONTROL;
		int controlShift = KeyCodes.GLFW_MOD_CONTROL | KeyCodes.GLFW_MOD_SHIFT;
		// 메모리에 둘 값: {키, 마우스(1/0), 조합 키}.
		int[][] expected = {
			{InputConstants.KEY_F8, 0, control}, {InputConstants.KEY_RCONTROL, 0, 0}, {InputConstants.KEY_1, 0, controlShift}, {InputConstants.MOUSE_BUTTON_4, 1, 0},
			{unknown, 0, 0}, {unknown, 0, 0}, {unknown, 0, 0}, {unknown, 0, 0}, {unknown, 0, 0}, {SDLScancode.SDL_SCANCODE_KP_PERIOD, 0, 0}
		};
		// 다시 저장할 값: {키, 조합 키}. mouse 항목은 넷째(마우스 엄지)에만 있다.
		int[][] written = {{297, control}, {345, 0}, {49, controlShift}, {3, 0}, {-1, 0}, {-1, 0}, {-1, 0}, {-1, 0}, {-1, 0}, {330, 0}};
		String texts = "abcdefghij";

		try {
			List<String> memory = context.computeOnClient(minecraft -> {
				Modules.MACRO.fromJson(json);
				return Modules.MACRO.macros().stream().map(macro -> macro.key + "/" + (macro.mouse ? 1 : 0) + "/" + macro.modifiers + "/" + macro.text).toList();
			});
			List<String> expectedMemory = new ArrayList<>();

			for (int i = 0; i < expected.length; i++) {
				expectedMemory.add(expected[i][0] + "/" + expected[i][1] + "/" + expected[i][2] + "/" + texts.charAt(i));
			}

			check(memory.equals(expectedMemory), "1.21.4 매크로 파일을 읽은 키가 다릅니다 (키/마우스/조합 키/글): " + memory + " (기대 " + expectedMemory + ")");

			com.google.gson.JsonArray list = context.computeOnClient(minecraft -> Modules.MACRO.toJson().getAsJsonArray("macros"));
			List<String> saveFile = new ArrayList<>();
			List<String> expectedFile = new ArrayList<>();

			for (int i = 0; i < list.size(); i++) {
				JsonObject entry = list.get(i).getAsJsonObject();
				saveFile.add(entry.get("key").getAsInt() + "/" + entry.get("modifiers").getAsInt() + "/" + entry.has("mouse") + "/" + entry.get("text").getAsString());
			}

			for (int i = 0; i < written.length; i++) {
				expectedFile.add(written[i][0] + "/" + written[i][1] + "/" + (i == 3) + "/" + texts.charAt(i));
			}

			check(saveFile.equals(expectedFile), "매크로를 다시 저장한 파일이 1.21.4 형식과 다릅니다 (키/조합 키/mouse 항목/글): " + saveFile + " (기대 " + expectedFile + ")");
		} finally {
			context.runOnClient(minecraft -> Modules.MACRO.fromJson(saved));
		}
	}

	/**
	 * 게임 중 서버 목록: Esc 메뉴에 [서버 목록] 버튼(글자는 S)이 있고 (자리는 testPauseButtons), 누르면 Esc 메뉴로 돌아오는 서버 목록이 열린다.
	 * 고른 서버로 바꿔 접속하는 믹스인이 붙었는지도 본다 (실제로 접속하면 테스트 월드에서 나가므로 접속은 하지 않는다).
	 */
	static void testServerList(ClientGameTestContext context) {
		check(Modules.SERVER_LIST.isEnabled(), "게임 중 서버 목록은 기본으로 켜져 있어야 합니다");
		openPauseMenu(context);
		context.clickScreenButton("cafeteria.server_list.button.short");
		context.waitForScreen(net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen.class);
		context.takeScreenshot("pause-server-list-open");
		boolean mixed = java.util.Arrays.stream(net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen.class.getDeclaredMethods())
			.anyMatch(method -> method.getName().contains("cafeteria$switchServer"));
		check(mixed, "서버 목록에서 바꿔 접속하는 믹스인이 붙지 않았습니다");
		context.clickScreenButton("gui.back");
		context.waitForScreen(PauseScreen.class);
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
	}

	/**
	 * 스크린샷 도구: F2 로 찍으면 채팅 안내에 [복사] 버튼이 붙고, 버튼(명령어)을 실행하면 그 그림이 클립보드에 들어간다.
	 * 클립보드는 게임 밖 프로그램(xclip)으로도 읽어서 실제로 다른 프로그램에 붙여 넣을 수 있는 상태인지 확인한다.
	 */
	static void testScreenshotCopy(ClientGameTestContext context, TestInput input) {
		check(Modules.SCREENSHOT.isEnabled(), "스크린샷 도구는 기본으로 켜져 있어야 합니다");
		String copyLabel = context.computeOnClient(minecraft -> Component.translatable("cafeteria.screenshot.copy").getString());
		context.runOnClient(minecraft -> minecraft.gui.hud.getChat().clearMessages(false));

		input.pressKey(InputConstants.KEY_F2);
		context.waitFor(minecraft -> readChat(minecraft).stream().anyMatch(message -> message.contains(copyLabel)), 400);
		String notice = chatMessages(context).get(0);
		java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("\\d{4}-\\d\\d-\\d\\d_\\d\\d\\.\\d\\d\\.\\d\\d(_\\d+)?\\.png").matcher(notice);
		check(matcher.find(), "스크린샷 안내에서 파일 이름을 찾을 수 없습니다: " + notice);
		String fileName = matcher.group();
		Path file = context.computeOnClient(minecraft -> minecraft.gameDirectory.toPath().resolve("screenshots").resolve(fileName));
		check(Files.isRegularFile(file), "스크린샷 파일이 없습니다: " + file);
		check(ScreenshotClipboard.lastCopied() == null, "자동 복사를 켜지 않았는데 이미 복사됐습니다");
		context.setScreen(() -> new ChatScreen("", false));
		context.waitTicks(3);
		context.takeScreenshot("screenshot-copy-button");
		context.setScreen(() -> null);

		// [복사] 버튼이 실행하는 명령어를 그대로 실행한다. 26.3 에서 글자의 명령어 실행(RunCommand)은 sendUnattendedCommand 로 보낸다.
		// 클라이언트 명령어가 받지 않으면 바닐라가 서버에 보내기 전에 확인 창(명령어를 알 수 없음)을 연다.
		boolean handled = context.computeOnClient(minecraft -> {
			minecraft.player.connection.sendUnattendedCommand(ScreenshotModule.COPY_COMMAND + fileName, null);
			return minecraft.gui.screen() == null;
		});
		check(handled, "복사 명령어가 실행되지 않았습니다");
		context.waitFor(minecraft -> file.equals(ScreenshotClipboard.lastCopied()), 400);
		BufferedImage saved = readImage(file);
		BufferedImage copied = clipboardImage();
		check(copied != null && copied.getWidth() == saved.getWidth() && copied.getHeight() == saved.getHeight(),
			"클립보드의 그림이 스크린샷과 다릅니다: " + (copied == null ? "없음" : copied.getWidth() + "x" + copied.getHeight()));
		check(copied.getRGB(copied.getWidth() / 2, copied.getHeight() / 3) == (saved.getRGB(saved.getWidth() / 2, saved.getHeight() / 3) | 0xFF000000),
			"클립보드 그림의 내용이 스크린샷과 다릅니다");
		checkClipboardFromOutside(saved);

		// 스크린샷 폴더 밖의 파일이나 없는 파일은 복사하지 않는다.
		context.runOnClient(minecraft -> {
			minecraft.gui.hud.getChat().clearMessages(false);
			minecraft.player.connection.sendUnattendedCommand(ScreenshotModule.COPY_COMMAND + "../options.txt", null);
			minecraft.player.connection.sendUnattendedCommand(ScreenshotModule.COPY_COMMAND + "없는파일.png", null);
		});
		context.waitTicks(5);
		check(chatMessages(context).size() == 2 && file.equals(ScreenshotClipboard.lastCopied()), "잘못된 파일 이름을 거르지 못했습니다: " + chatMessages(context));

		// "찍으면 자동 복사"를 켜면 누르지 않아도 새 스크린샷이 클립보드에 들어간다.
		context.runOnClient(minecraft -> Modules.SCREENSHOT.autoCopy.set(true));
		// 파일 이름이 초 단위라서, 같은 이름이 되지 않게 1초 넘게 기다렸다가 찍는다.
		context.waitTicks(30);
		input.pressKey(InputConstants.KEY_F2);
		// 복사가 끝난 것만 보고 채팅을 비우면, 바닐라가 클라이언트 작업으로 미뤄 넣는 "[복사]" 안내가 비운 뒤에 들어와서
		// 아래 "모듈을 끄면" 검사가 그것을 읽는다 (26.3 Sodium 작업에서 한 번). 안내가 들어온 것까지 보고 비운다.
		context.waitFor(minecraft -> ScreenshotClipboard.lastCopied() != null && !file.equals(ScreenshotClipboard.lastCopied())
			&& readChat(minecraft).stream().anyMatch(message -> message.contains(copyLabel)), 400);
		context.runOnClient(minecraft -> {
			Modules.SCREENSHOT.autoCopy.reset();
			minecraft.gui.hud.getChat().clearMessages(false);
		});

		// 모듈을 끄면 바닐라 안내 그대로다.
		context.runOnClient(minecraft -> Modules.SCREENSHOT.setEnabled(false));
		context.waitTicks(30);
		input.pressKey(InputConstants.KEY_F2);
		context.waitFor(minecraft -> !readChat(minecraft).isEmpty(), 400);
		check(!chatMessages(context).get(0).contains(copyLabel), "모듈을 껐는데 [복사] 버튼이 붙었습니다");
		context.runOnClient(minecraft -> {
			Modules.SCREENSHOT.setEnabled(true);
			minecraft.gui.hud.getChat().clearMessages(false);
		});
	}

	/** 켜고 끄기는 카드의 스위치(와 그 옆의 켜짐·꺼짐 글자)만 받는다. 설정이 없는 카드에는 "설정 ›" 이 없고, 몸통을 눌러도 아무 일이 없다. */
	static void testCardSwitchOnly(ClientGameTestContext context) {
		int[] card = openMenuAt(context, Modules.INFINITE_CHAT);
		check(hintPixels(context, card) == 0, "설정이 없는 무한 채팅 카드에 \"설정 ›\" 이 있습니다: " + hintPixels(context, card) + "픽셀");
		boolean on = Modules.INFINITE_CHAT.isSwitchedOn();

		for (int button : new int[] {InputConstants.MOUSE_BUTTON_LEFT, InputConstants.MOUSE_BUTTON_RIGHT}) {
			context.runOnClient(minecraft -> minecraft.gui.screen().mouseClicked(mouse(card[0] + 20, card[1] + 28, button), false));
			check(Modules.INFINITE_CHAT.isSwitchedOn() == on, "설정이 없는 카드의 몸통을 눌렀는데 켜짐이 바뀌었습니다 (마우스 버튼 " + button + ")");
			check(context.computeOnClient(minecraft -> minecraft.gui.screen() instanceof CafeteriaScreen), "설정이 없는 카드의 몸통을 눌렀는데 화면이 바뀌었습니다 (마우스 버튼 " + button + ")");
		}

		clickAt(context, card[2], card[1] + 12);
		check(Modules.INFINITE_CHAT.isSwitchedOn() != on, "무한 채팅 카드의 스위치를 눌러도 그대로입니다");
		clickAt(context, card[2], card[1] + 12);
		check(Modules.INFINITE_CHAT.isSwitchedOn() == on, "무한 채팅 카드의 스위치를 다시 눌러도 그대로입니다");

		int[] freelook = openMenuAt(context, Modules.FREELOOK);
		check(hintPixels(context, freelook) > 20, "설정이 있는 프리룩 카드에 \"설정 ›\" 이 없습니다: " + hintPixels(context, freelook) + "픽셀");
		context.setScreen(() -> null);
	}

	/**
	 * 칸 수는 카드 폭이 160 이상인 가장 많은 칸(3, 2, 1)이고 패널은 600 까지 넓어진다: GUI 폭 640 은 세 칸(카드 폭 189), 480·427 은 두 칸, 320 은 한 칸.
	 * 어느 폭에서도 카드 이름이 잘리지 않고 스위치와 겹치지 않는다. 켜짐·꺼짐 글자는 자리가 있을 때만 적는다.
	 * 제목 줄의 전체 스위치와 검색칸도 겹치지 않는다.
	 */
	static void testMenuColumns(ClientGameTestContext context, TestInput input) {
		int[] width640 = {-1};

		for (int[] size : new int[][] {{640, 360, 3}, {480, 270, 2}, {427, 240, 2}, {320, 240, 1}}) {
			withGuiSize(context, input, size[0], size[1], () -> {
				openMenuAt(context, Modules.FREELOOK);
				String at = "GUI 폭 " + size[0] + ": ";
				context.takeScreenshot("menu-width-" + size[0]);
				int[] layout = context.computeOnClient(minecraft -> new int[] {((CafeteriaScreen) minecraft.gui.screen()).columns(), ((CafeteriaScreen) minecraft.gui.screen()).cardWidth()});
				check(layout[0] == size[2], at + "카드가 " + layout[0] + "칸입니다 (기대 " + size[2] + "칸)");

				if (size[0] == 640) {
					width640[0] = layout[1];
				}

				List<String> problems = context.computeOnClient(minecraft -> {
					CafeteriaScreen screen = (CafeteriaScreen) minecraft.gui.screen();
					List<String> found = new ArrayList<>();

					for (int i = 0; i < screen.cardCount(); i++) {
						Module module = screen.cardModule(i);
						int nameRight = screen.cardX(i) + 8 + minecraft.font.width(screen.cardName(i));
						int switchLeft = screen.switchCenterX(i) - 12;

						if (nameRight > switchLeft - 2 || !screen.cardName(i).equals(module.name().getString())) {
							found.add(module.id() + " \"" + screen.cardName(i) + "\" " + nameRight + "/" + switchLeft);
						}
					}

					return found;
				});
				check(problems.isEmpty(), at + "이름이 잘리거나 스위치와 겹치는 카드: " + problems);
				int[] master = context.computeOnClient(minecraft -> {
					int[] center = ((CafeteriaScreen) minecraft.gui.screen()).masterSwitchCenter();
					int[] bounds = new int[3];

					for (var child : minecraft.gui.screen().children()) {
						if (child instanceof AbstractButton button && button.isMouseOver(center[0], center[1])) {
							bounds[0] = button.getX();
							bounds[1] = button.getX() + button.getWidth();
						} else if (child instanceof net.minecraft.client.gui.components.EditBox box) {
							bounds[2] = box.getX();
						}
					}

					return bounds;
				});
				check(master[0] > 0 && master[1] > master[0] && master[1] <= master[2] - 2, at + "전체 스위치 버튼이 없거나 검색칸과 겹칩니다: " + Arrays.toString(master));
				context.setScreen(() -> null);
			});
		}

		// 칸 수를 다 본 뒤에 본다 (패널 폭이 그대로면 칸 수가 먼저 틀린다).
		check(width640[0] == 189, "GUI 폭 640 에서 카드 폭이 " + width640[0] + " 입니다 (기대 189)");
	}

	/** 휠 한 칸에 카드 한 줄이 움직이고, 스크롤 막대를 끌면 그만큼 움직이며 양 끝에서 멈춘다. 목록 밖의 카드는 그리지 않는다. Ctrl+F 는 검색칸으로 간다. */
	static void testMenuScrolling(ClientGameTestContext context, TestInput input) {
		CafeteriaScreen.forgetPlace();
		context.setScreen(() -> new CafeteriaScreen(null));
		int first = context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).cardY(0));
		context.runOnClient(minecraft -> minecraft.gui.screen().mouseScrolled(100, 100, 0, -1));
		check(context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).cardY(0)) == first - 39 && CafeteriaScreen.WHEEL_STEP == 39, "휠 한 칸에 카드 한 줄(39)이 움직이지 않았습니다");
		context.takeScreenshot("menu-scroll-bar");
		int[] drawn = context.computeOnClient(minecraft -> {
			CafeteriaScreen screen = (CafeteriaScreen) minecraft.gui.screen();
			int visible = 0;

			for (int i = 0; i < screen.cardCount(); i++) {
				visible += screen.cardY(i) + 35 > screen.listTop() && screen.cardY(i) < screen.listBottom() ? 1 : 0;
			}

			return new int[] {screen.renderedCards(), visible, screen.cardCount()};
		});
		check(drawn[0] == drawn[1] && drawn[1] < drawn[2], "목록 밖의 카드도 그렸습니다: 그린 카드 " + drawn[0] + ", 보이는 카드 " + drawn[1] + ", 모든 카드 " + drawn[2]);

		// 막대: 누를 수 있는 폭은 8, 누른 채 끌면 막대가 커서를 그대로 따라온다.
		int[] bar = context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).scrollBar());
		check(bar[2] >= 5 && bar[3] >= 12, "스크롤 막대가 너무 작습니다: " + Arrays.toString(bar));
		dragAt(context, bar[0] + 2, bar[1] + bar[3] / 2.0, 0, 20);
		int[] moved = context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).scrollBar());
		check(Math.abs(moved[1] - bar[1] - 20) <= 1, "스크롤 막대를 20 만큼 끌었는데 막대가 " + (moved[1] - bar[1]) + " 만큼 움직였습니다");
		dragAt(context, moved[0] + 2, moved[1] + 4, 0, 500);
		int last = Modules.ALL.size() - 1;
		int[] end = context.computeOnClient(minecraft -> new int[] {((CafeteriaScreen) minecraft.gui.screen()).cardY(last) + 35, ((CafeteriaScreen) minecraft.gui.screen()).listBottom()});
		check(end[0] <= end[1] && end[0] >= end[1] - 10, "스크롤 막대를 끝까지 내렸는데 마지막 카드가 목록 아래 끝에 있지 않습니다: " + Arrays.toString(end));
		int[] low = context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).scrollBar());
		dragAt(context, low[0] + 2, low[1] + 4, 0, -500);
		check(context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).scroll()) == 0, "스크롤 막대를 맨 위로 끌었는데 맨 위가 아닙니다");
		// 막대를 놓은 뒤의 끌기는 목록을 움직이지 않는다.
		context.runOnClient(minecraft -> minecraft.gui.screen().mouseDragged(mouse(low[0] + 2, low[1], InputConstants.MOUSE_BUTTON_LEFT), 0, 30));
		check(context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).scroll()) == 0, "스크롤 막대를 놓았는데 목록이 따라 움직입니다");
		// 막대 밖의 길(트랙)을 누르면 막대가 그 자리로 온다.
		clickAt(context, low[0] + 2, low[1]);
		check(context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).scroll()) > 0, "스크롤 막대의 길을 눌렀는데 움직이지 않았습니다");

		pressWithControl(context, input, InputConstants.KEY_F);
		check(context.computeOnClient(minecraft -> minecraft.gui.screen().getFocused() instanceof net.minecraft.client.gui.components.EditBox), "Ctrl+F 를 눌렀는데 검색칸에 초점이 가지 않았습니다");
		input.typeChars("zoom");
		check(context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).cardModule(0)) == Modules.ZOOM, "Ctrl+F 뒤에 친 글자가 검색칸에 들어가지 않았습니다");
		context.setScreen(() -> null);
		CafeteriaScreen.forgetPlace();
	}

	/**
	 * 줌의 기본 키(C)는 크리에이티브에서만 쓰는 바닐라 "핫바 저장" 키와 같다. 처음부터 겹쳤다고 보이지 않게 이 쌍은 알리지 않는다 (다른 키와 겹치면 알린다: testModuleKeyButton).
	 * 키가 있어야 일하는 모듈(겉날개 스왑, 줌 등)이 켜져 있는데 키가 없으면 카드에 노란 "키 없음".
	 */
	static void testKeyWarnings(ClientGameTestContext context) {
		String label = context.computeOnClient(minecraft -> Component.translatable("cafeteria.screen.key", "").getString());
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.ZOOM));
		check(context.computeOnClient(minecraft -> minecraft.options.keySaveHotbarActivator.same(CafeteriaClient.zoomKey)), "줌과 핫바 저장의 기본 키가 같지 않아 이 검사가 뜻이 없습니다");
		check(keyButtonText(context, label).equals(label + "C"), "줌 키가 핫바 저장과 겹친다고 나옵니다: " + keyButtonText(context, label));

		// F3 과 함께 누를 때만 일하는 디버그 키(F3+B 히트박스 등)와도 겹치지 않는다.
		InputConstants.Key combo = debugComboKey(context);
		context.runOnClient(minecraft -> CafeteriaClient.zoomKey.setKey(combo));
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.ZOOM));
		String rebound = keyButtonText(context, label);
		context.runOnClient(minecraft -> CafeteriaClient.zoomKey.setKey(CafeteriaClient.zoomKey.getDefaultKey()));
		check(rebound.equals(label + combo.getDisplayName().getString()), "줌을 F3 과 함께 누르는 키로 바꾸면 겹친다고 나옵니다: " + rebound);

		String noKey = context.computeOnClient(minecraft -> Component.translatable("cafeteria.macro.no_key").getString());
		check(Modules.ELYTRA_SWAP.isSwitchedOn() && CafeteriaClient.elytraSwapKey.isUnbound(), "겉날개 스왑은 기본으로 켜져 있고 키가 없어야 합니다");
		context.getInput().setCursorPos(2, 2);
		int[] card = openMenuAt(context, Modules.ELYTRA_SWAP);
		String note = cardNote(context, Modules.ELYTRA_SWAP);
		check(note.equals(noKey), "키가 없어 일하지 않는 겉날개 스왑의 카드에 \"" + noKey + "\" 이(가) 없습니다: " + note);
		int yellow = pixelsOf(context, readImage(context.takeScreenshot("menu-no-key")), new int[] {card[0] + 8, card[1] + 21, 60, 10}, 0xFFFF55);
		check(yellow > 20, "\"" + noKey + "\" 이(가) 노란색이 아닙니다: " + yellow + "픽셀");

		// 카드의 스위치로 끄면 바로 설명으로 바뀌고, 다시 켜면 다시 나온다. 키를 정해도 설명이 나온다.
		String description = context.computeOnClient(minecraft -> Modules.ELYTRA_SWAP.description().getString());
		clickAt(context, card[2], card[1] + 12);
		String off = cardNote(context, Modules.ELYTRA_SWAP);
		clickAt(context, card[2], card[1] + 12);
		check(Modules.ELYTRA_SWAP.isSwitchedOn() && cardNote(context, Modules.ELYTRA_SWAP).equals(noKey), "카드의 스위치로 겉날개 스왑을 다시 켰는데 \"" + noKey + "\" 이(가) 나오지 않습니다: " + cardNote(context, Modules.ELYTRA_SWAP));
		context.runOnClient(minecraft -> CafeteriaClient.elytraSwapKey.setKey(InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_F9)));
		openMenuAt(context, Modules.ELYTRA_SWAP);
		String keyed = cardNote(context, Modules.ELYTRA_SWAP);
		context.runOnClient(minecraft -> CafeteriaClient.elytraSwapKey.setKey(InputConstants.UNKNOWN));
		check(description.startsWith(keyed.replace("…", "")) && description.startsWith(off.replace("…", "")), "키가 있거나 꺼진 겉날개 스왑의 카드에 설명이 없습니다: " + keyed + " / " + off);

		// 키를 누르는 동안 일하는 줌도 키를 비우면 같다. 켜져 있기만 하면 일하는 히트박스는 키가 없어도 설명 그대로다.
		boolean hitbox = Modules.HITBOX.isSwitchedOn();
		context.runOnClient(minecraft -> {
			CafeteriaClient.zoomKey.setKey(InputConstants.UNKNOWN);
			Modules.HITBOX.setEnabled(true);
		});
		openMenuAt(context, Modules.ZOOM);
		String zoomNote = cardNote(context, Modules.ZOOM);
		String hitboxNote = cardNote(context, Modules.HITBOX);
		context.runOnClient(minecraft -> {
			CafeteriaClient.zoomKey.setKey(CafeteriaClient.zoomKey.getDefaultKey());
			Modules.HITBOX.setEnabled(hitbox);
		});
		check(zoomNote.equals(noKey) && !hitboxNote.equals(noKey) && CafeteriaClient.hitboxKey.isUnbound(), "키를 비운 줌의 카드에는 \"" + noKey + "\", 키가 없는 히트박스의 카드에는 설명이 있어야 합니다: " + zoomNote + " / " + hitboxNote);
		context.setScreen(() -> null);
	}

	/** F3 과 함께 누르는 디버그 키만 쓰는 키 하나. 보통은 B(히트박스)고, 다른 모드가 쓰면(Xaero's Minimap 의 새 웨이포인트) 다른 키다. */
	static InputConstants.Key debugComboKey(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> {
			List<KeyMapping> combos = Arrays.asList(minecraft.options.debugKeys);

			for (KeyMapping combo : combos) {
				InputConstants.Key key = KeyMappingHelper.getBoundKeyOf(combo);

				if (Arrays.stream(minecraft.options.keyMappings).allMatch(mapping -> combos.contains(mapping) || !KeyMappingHelper.getBoundKeyOf(mapping).equals(key))) {
					return key;
				}
			}

			throw new AssertionError("F3 과 함께 누르는 디버그 키만 쓰는 키가 없습니다");
		});
	}

	/** 매크로 화면도 세부 화면과 같은 패널을 쓴다: 어느 크기에서도 위젯과 도움말이 패널 안에 있고, 줄이 넘치면 스크롤 막대로 마지막 줄까지 간다. */
	static void testMacroPanel(ClientGameTestContext context, TestInput input) {
		MacroModule.Macro[] macros = new MacroModule.Macro[MacroModule.MAX_MACROS];
		Arrays.setAll(macros, i -> new MacroModule.Macro(InputConstants.UNKNOWN.getValue(), "매크로 " + (i + 1)));

		for (int[] size : new int[][] {{640, 360}, {427, 240}, {320, 240}, {320, 180}}) {
			withGuiSize(context, input, size[0], size[1], () -> {
				String where = "GUI " + size[0] + "x" + size[1] + " 매크로 화면";
				setMacros(context);
				context.setScreen(() -> new MacroScreen(null));
				checkPanelLayout(context, where + " (빈 목록)", size);
				setMacros(context, macros);
				context.setScreen(() -> new MacroScreen(null));
				int[] panel = checkPanelLayout(context, where, size);
				buttonBox(context, "cafeteria.macro.add");
				buttonBox(context, "gui.done");
				check(shownMacros(context).contains("매크로 1") && !shownMacros(context).contains("매크로 20"), where + ": 처음 보이는 줄이 다릅니다: " + shownMacros(context));
				input.setCursorPos(2, 2);
				BufferedImage image = readImage(context.takeScreenshot("macro-panel-" + size[0] + "x" + size[1]));
				int[] row = context.computeOnClient(minecraft -> new int[] {firstEditBox(minecraft).getY()});
				int bar = rgbAt(context, image, panel[0] + panel[2] - 4, row[0] + 2);
				check(near(bar, Palette.ACCENT & 0xFFFFFF, 2), where + ": 줄이 넘치는데 스크롤 막대가 없습니다: " + Integer.toHexString(bar));
				context.runOnClient(minecraft -> minecraft.gui.screen().mouseScrolled(panel[0] + panel[2] / 2.0, panel[1] + panel[3] / 2.0, 0, -50));
				check(shownMacros(context).contains("매크로 20"), where + ": 끝까지 굴렸는데 마지막 매크로가 보이지 않습니다: " + shownMacros(context));
				context.setScreen(() -> null);
			});
		}

		setMacros(context);
	}

	/** 같은 키를 쓰는 매크로와, 조합 없이 쓴 게임 키는 노란 "[ 키 ]" 로 보이고 툴팁이 상대를 알려 준다. */
	static void testMacroConflicts(ClientGameTestContext context) {
		InputConstants.Key combo = debugComboKey(context);
		setMacros(context, new MacroModule.Macro(InputConstants.KEY_F8, "/spawn"), new MacroModule.Macro(InputConstants.KEY_F8, "안녕"),
			new MacroModule.Macro(InputConstants.KEY_F8, KeyCodes.GLFW_MOD_CONTROL, "조합"), new MacroModule.Macro(InputConstants.KEY_E, "가방"),
			new MacroModule.Macro(InputConstants.KEY_E, KeyCodes.GLFW_MOD_ALT, "조합 가방"), new MacroModule.Macro(InputConstants.UNKNOWN.getValue(), "없음 1"), new MacroModule.Macro(InputConstants.UNKNOWN.getValue(), "없음 2"), new MacroModule.Macro(combo.getValue(), "비행"), new MacroModule.Macro(InputConstants.KEY_F3, "정보"));
		context.setScreen(() -> new MacroScreen(null));
		context.getInput().setCursorPos(2, 2);
		context.takeScreenshot("macro-conflicts");
		String[][] keys = context.computeOnClient(minecraft -> {
			String[][] found = new String[Modules.MACRO.macros().size()][];

			for (int i = 0; i < found.length; i++) {
				var button = ((MacroScreen) minecraft.gui.screen()).keyButton(i);
				found[i] = new String[] {button.getMessage().getString(), tooltipOf(button) == null ? "" : tooltipText(minecraft, button)};
			}

			return found;
		});
		String inventory = context.computeOnClient(minecraft -> Component.translatable(minecraft.options.keyInventory.getName()).getString().replace(" ", ""));
		check(keys[0][0].equals("[ F8 ]") && keys[0][1].contains("안녕") && !keys[0][1].contains("/spawn"), "첫 매크로의 겹침 표시가 다릅니다: " + Arrays.toString(keys[0]));
		check(keys[1][0].equals("[ F8 ]") && keys[1][1].contains("/spawn") && !keys[1][1].contains("안녕"), "둘째 매크로의 겹침 표시가 다릅니다: " + Arrays.toString(keys[1]));
		check(keys[2][0].equals("Ctrl + F8") && keys[2][1].isEmpty(), "조합이 다른 매크로가 겹친다고 나옵니다: " + Arrays.toString(keys[2]));
		check(keys[3][0].equals("[ E ]") && keys[3][1].contains(inventory), "게임 키(" + inventory + ")와 겹치는 매크로의 표시가 다릅니다: " + Arrays.toString(keys[3]));
		check(keys[4][0].equals("Alt + E") && keys[4][1].isEmpty(), "게임 키와 조합으로 쓴 매크로가 겹친다고 나옵니다: " + Arrays.toString(keys[4]));
		check(!keys[5][0].contains("[") && keys[5][1].isEmpty() && !keys[6][0].contains("["), "키가 없는 매크로끼리 겹친다고 나옵니다: " + Arrays.toString(keys[5]));
		// 26.x 의 디버그 키(F3+B 히트박스 등)는 F3 과 함께 누를 때만 일하므로 겹치지 않는다. F3 자체는 겹친다.
		check(keys[7][0].equals(combo.getDisplayName().getString()) && keys[7][1].isEmpty(), "F3 과 함께 누르는 키를 쓰는 매크로가 겹친다고 나옵니다: " + Arrays.toString(keys[7]));
		check(keys[8][0].equals("[ F3 ]") && !keys[8][1].isEmpty(), "F3 을 쓰는 매크로에 겹침 표시가 없습니다: " + Arrays.toString(keys[8]));

		// 상대의 글을 고치면 툴팁도 따라 바뀐다.
		context.runOnClient(minecraft -> firstEditBox(minecraft).setValue("/home"));
		String tooltip = context.computeOnClient(minecraft -> tooltipText(minecraft, ((MacroScreen) minecraft.gui.screen()).keyButton(1)));
		check(tooltip.contains("/home"), "상대 매크로의 글을 바꿨는데 툴팁이 그대로입니다: " + tooltip);
		context.setScreen(() -> null);
		setMacros(context);
	}

	/** [삭제]는 3초 안에 한 번 더 눌러야 지운다. 키를 기다리는 중에 글자칸을 누르면 기다리기를 그만두므로 치는 글자가 키가 되지 않는다. */
	static void testMacroEditing(ClientGameTestContext context, TestInput input) {
		setMacros(context, new MacroModule.Macro(InputConstants.KEY_F8, "하나"), new MacroModule.Macro(InputConstants.KEY_F9, "둘"));
		context.setScreen(() -> new MacroScreen(null));
		int[] delete = buttonBox(context, "cafeteria.macro.delete");
		clickAt(context, delete[0] + 5, delete[1] + 5);
		check(Modules.MACRO.macros().size() == 2, "삭제를 한 번만 눌렀는데 매크로가 지워졌습니다");
		int[] again = buttonBox(context, "cafeteria.macro.delete_again");
		check(Arrays.equals(delete, again), "삭제를 누르자 버튼의 자리가 바뀌었습니다: " + Arrays.toString(delete) + " → " + Arrays.toString(again));
		context.takeScreenshot("macro-delete-again");
		context.waitTicks(61);
		check(Arrays.equals(buttonBox(context, "cafeteria.macro.delete"), delete) && Modules.MACRO.macros().size() == 2, "삭제를 한 번 누르고 기다렸는데 처음으로 돌아오지 않았습니다");

		// 키보드로 누른 채로 있어서 되풀이된 Enter 는 다시 누른 것이 아니다.
		context.runOnClient(minecraft -> minecraft.gui.screen().setFocused(minecraft.gui.screen().getChildAt(delete[0] + 5, delete[1] + 5).orElseThrow()));
		input.holdKey(InputConstants.KEY_RETURN);
		repeatKey(context, InputConstants.KEY_RETURN);
		repeatKey(context, InputConstants.KEY_RETURN);
		input.releaseKey(InputConstants.KEY_RETURN);
		check(Modules.MACRO.macros().size() == 2 && buttonBox(context, "cafeteria.macro.delete_again") != null, "삭제에서 Enter 를 누르고만 있었는데 매크로가 지워졌습니다");
		context.waitTicks(61);
		clickAt(context, delete[0] + 5, delete[1] + 5);
		clickAt(context, delete[0] + 5, delete[1] + 5);
		check(Modules.MACRO.macros().size() == 1 && Modules.MACRO.macros().get(0).text.equals("둘"), "삭제를 두 번 눌렀는데 그 매크로만 지워지지 않았습니다: " + Modules.MACRO.macros().size());
		check(shownMacros(context).equals(List.of("둘")), "지운 뒤 보이는 줄이 다릅니다: " + shownMacros(context));

		// [매크로 추가] 뒤에 키를 누르지 않고 글부터 쳐도 된다.
		context.clickScreenButton("cafeteria.macro.add");
		int[] box = context.computeOnClient(minecraft -> {
			net.minecraft.client.gui.components.EditBox last = null;

			for (var child : minecraft.gui.screen().children()) {
				if (child instanceof net.minecraft.client.gui.components.EditBox edit) {
					last = edit;
				}
			}

			return new int[] {last.getX(), last.getY()};
		});
		clickAt(context, box[0] + 10, box[1] + 10);
		input.pressKey(InputConstants.KEY_B);
		input.typeChar('b');
		MacroModule.Macro added = Modules.MACRO.macros().get(1);
		check(added.key == InputConstants.UNKNOWN.getValue() && added.text.equals("b"), "글자칸을 누르고 쳤는데 친 글자가 키가 됐습니다: 키 " + added.key + ", 글 \"" + added.text + "\"");
		context.setScreen(() -> null);
		setMacros(context);
	}

	/** 새 버튼 모양은 Cafeteria 화면에만 있다. 바닐라 화면(설정)의 버튼은 리소스의 그림 그대로다. */
	static void testVanillaButtonsUnchanged(ClientGameTestContext context) {
		context.getInput().setCursorPos(2, 2);
		context.setScreen(() -> new net.minecraft.client.gui.screens.options.OptionsScreen(null, Minecraft.getInstance().options));
		int[] vanilla = buttonBox(context, "gui.done");
		BufferedImage options = readImage(context.takeScreenshot("vanilla-options"));
		// 이 그림은 회색조 PNG 라 ImageIO 로 읽으면 감마가 바뀐다 (AAAAAA → D5D5D5). 게임이 쓰는 NativeImage 로 읽는다.
		int[] sprite = context.computeOnClient(minecraft -> {
			try (var stream = minecraft.getResourceManager().open(net.minecraft.resources.Identifier.withDefaultNamespace("textures/gui/sprites/widget/button.png"));
				var image = com.mojang.blaze3d.platform.NativeImage.read(stream)) {
				return new int[] {image.getPixel(0, 0), image.getPixel(1, 1), image.getPixel(2, 2)};
			} catch (java.io.IOException e) {
				throw new AssertionError("바닐라 버튼 그림을 읽을 수 없습니다", e);
			}
		});

		for (int i = 0; i < 3; i++) {
			int expected = sprite[i] & 0xFFFFFF;
			int actual = rgbAt(context, options, vanilla[0] + i, vanilla[1] + i);
			check(near(actual, expected, 2), "바닐라 화면의 버튼 모양이 달라졌습니다 (" + i + "): " + Integer.toHexString(actual) + " (그림 " + Integer.toHexString(expected) + ")");
		}

		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.ZOOM));
		int[] done = buttonBox(context, "gui.done");
		BufferedImage panel = readImage(context.takeScreenshot("settings-panel-buttons"));
		int corner = rgbAt(context, panel, done[0], done[1]);
		check(near(corner, 0x2A2A2A, 2), "세부 화면의 버튼이 Cafeteria 모양이 아닙니다: " + Integer.toHexString(corner));
		context.setScreen(() -> null);
	}

	/**
	 * Sodium 의 비디오 설정: 리소스팩이 설정 이름을 그림 글자 하나나 빈 글로 바꿔 두어도 화면이 열린다 (서버 리소스팩이 그렇게 한다).
	 * Sodium 은 화면을 열 때 이름으로 검색 색인을 만드는데, 글자가 없는 이름에서 예외를 던지면 반쯤 만들어진 화면이 남고 그것을 그리다가 게임이 꺼진다.
	 */
	static void testSodiumVideoSettings(ClientGameTestContext context) {
		String name = "cafeteria-option-names";
		Path pack = context.computeOnClient(minecraft -> minecraft.getResourcePackDirectory().resolve(name));
		List<Path> files = List.of(pack.resolve("pack.mcmeta"), pack.resolve("assets/minecraft/lang/en_us.json"), pack.resolve("assets/minecraft/lang/ko_kr.json"));
		// 그림 글자, 밑줄, 빈칸, 빈 글. 넷 다 Sodium 의 설정 이름이고, 검색할 글자가 하나도 없다. Sodium 은 이 차례로 색인에 넣는다 (서버 팩이 쓰는 그림 글자가 먼저다).
		String names = "{\"options.guiScale\":\"\\uF5C1\",\"options.attackIndicator\":\"__\",\"options.cutoutLeaves\":\" \",\"options.particles\":\"\"}";

		try {
			Files.createDirectories(files.getLast().getParent());
			Files.writeString(files.get(0), "{\"pack\":{\"pack_format\":46,\"description\":\"Cafeteria option name test\"}}");
			Files.writeString(files.get(1), names);
			Files.writeString(files.get(2), names);
			usePack(context, "file/" + name, true);

			context.setScreen(() -> new OptionsScreen(null, Minecraft.getInstance().options));
			context.clickScreenButton("options.video");
			context.waitTicks(3);
			String screen = context.computeOnClient(minecraft -> minecraft.gui.screen().getClass().getName());
			check(screen.equals("net.caffeinemc.mods.sodium.client.gui.VideoSettingsScreen"), "비디오 설정을 눌렀는데 Sodium 의 화면이 아닙니다: " + screen);
			context.takeScreenshot("sodium-video-settings");

			// 검색에서 빠지는 것은 그 이름들뿐이다. 글자가 있는 이름은 그대로 찾아진다.
			int found = context.computeOnClient(minecraft -> sodiumSearch(Component.translatable("options.fullscreen").getString()));
			check(found > 0, "Sodium 의 비디오 설정에서 전체 화면을 검색했는데 나오지 않습니다");
			context.setScreen(() -> null);
			usePack(context, "file/" + name, false);

			for (Path file : files) {
				Files.delete(file);
			}
		} catch (IOException e) {
			throw new AssertionError("테스트용 리소스팩을 쓰거나 지울 수 없습니다: " + pack, e);
		}
	}

	/** 리소스팩을 켜거나 끄고 리소스를 다 읽을 때까지 기다린다. */
	private static void usePack(ClientGameTestContext context, String id, boolean on) {
		CompletableFuture<Void> done = context.computeOnClient(minecraft -> {
			PackRepository repository = minecraft.getResourcePackRepository();
			repository.reload();
			check(on ? repository.addPack(id) : repository.removePack(id), "테스트용 리소스팩을 " + (on ? "켤" : "끌") + " 수 없습니다: " + repository.getAvailableIds());
			return minecraft.reloadResourcePacks();
		});
		context.waitFor(minecraft -> done.isDone() && minecraft.gui.overlay() == null, 2400);
	}

	/** Sodium 의 검색칸이 찾는 것과 같은 길로 찾아서 몇 개가 나오는지. Sodium 은 컴파일할 때 없으므로 이름으로 부른다. */
	private static int sodiumSearch(String query) {
		try {
			Object config = Class.forName("net.caffeinemc.mods.sodium.client.config.ConfigManager").getField("CONFIG").get(null);
			Object session = config.getClass().getMethod("startSearchQuery").invoke(config);
			// 받은 것은 색인의 공개되지 않은 안쪽 클래스라서 인터페이스의 메서드로 부른다.
			return ((List<?>) Class.forName("net.caffeinemc.mods.sodium.client.config.search.SearchQuerySession").getMethod("getSearchResults", String.class).invoke(session, query)).size();
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("Sodium 의 설정 검색을 부를 수 없습니다", e);
		}
	}
}
