package io.github.lhj080902.cafeteria.test;

import com.google.gson.JsonObject;
import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.MasterSwitch;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.config.ConfigManager;
import io.github.lhj080902.cafeteria.fastpack.FastPack;
import io.github.lhj080902.cafeteria.gui.HudEditScreen;
import io.github.lhj080902.cafeteria.gui.ModuleSettingsScreen;
import io.github.lhj080902.cafeteria.hud.ClickTracker;
import io.github.lhj080902.cafeteria.hud.HudElement;
import io.github.lhj080902.cafeteria.module.Module;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static io.github.lhj080902.cafeteria.test.ChatTests.*;
import static io.github.lhj080902.cafeteria.test.Checks.*;
import static io.github.lhj080902.cafeteria.test.ModuleTests.*;
import static io.github.lhj080902.cafeteria.test.PairChatTests.*;
import static io.github.lhj080902.cafeteria.test.PairHelpers.*;

/**
 * 26.3 과 26.4 가 함께 쓰는 게임 테스트: 실제 우클릭 입력, 전체 스위치, 설정 파일.
 * 네 판이 같은 것은 shared 의 ModuleTests 에, 1.x 는 shared-1x 의 같은 이름 클래스에 있다.
 * 판마다 있는 CafeteriaClientGameTest.runTest 가 그 판의 차례대로 부른다.
 */
final class PairModuleTests {
	private PairModuleTests() {
	}

	/**
	 * 실제 마우스 우클릭: 화면에 직접 부르지 않고 TestInput 으로 창에 누른다. 26.3 의 버튼 번호는 SDL 값(오른쪽 3)이라 1.21.4 의 GLFW 번호(오른쪽 1)가
	 * 남아 있으면 다른 버튼으로 읽힌다. HUD 배치 화면에서 요소를 우클릭하면 그 요소의 메뉴가 뜨고 [세부 설정] 으로 설정 화면이 열리고 (testHudEditor 의 8번과 같은 결과),
	 * 게임 중에 누른 우클릭은 CPS 의 오른쪽으로만 센다.
	 */
	static void testRightClickRealInput(ClientGameTestContext context, TestInput input) {
		List<HudElement> wasEnabled = context.computeOnClient(minecraft -> Modules.HUD.stream().filter(HudElement::isEnabled).toList());
		context.runOnClient(minecraft -> {
			Modules.FPS.setEnabled(true);
			Modules.FPS.resetPosition();
		});
		context.setScreen(() -> new HudEditScreen(null));
		context.waitTicks(2);
		// FPS 요소의 가운데. 창 픽셀 = GUI 좌표 × GUI 배율.
		double[] center = context.computeOnClient(minecraft -> {
			int width = minecraft.getWindow().getGuiScaledWidth();
			int height = minecraft.getWindow().getGuiScaledHeight();
			double scale = minecraft.getWindow().getGuiScale();
			return new double[] {(Modules.FPS.x(minecraft, width) + Modules.FPS.width(minecraft) / 2.0) * scale, (Modules.FPS.y(minecraft, height) + Modules.FPS.height(minecraft) / 2.0) * scale};
		});
		input.setCursorPos(center[0], center[1]);
		input.pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		context.waitTicks(1);
		context.clickScreenButton("cafeteria.hud_edit.menu.settings");
		context.waitForScreen(ModuleSettingsScreen.class);
		check(context.computeOnClient(minecraft -> fieldOfType(minecraft.gui.screen(), Module.class) == Modules.FPS), "FPS 요소를 실제 마우스로 우클릭했는데 FPS 의 설정 화면이 열리지 않았습니다");
		context.clickScreenButton("gui.done");
		context.waitForScreen(HudEditScreen.class);
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		context.runOnClient(minecraft -> Modules.HUD.forEach(element -> element.setEnabled(wasEnabled.contains(element))));

		// 게임 중 우클릭 다섯 번 (1초 안에). 앞에서 센 클릭이 1초 창에서 빠진 뒤에 누른다.
		// 고개를 들어 하늘을 보고 누른다: 앞에 선 주민이나 블록을 누르면 상호작용이 일어나 뒤 검사의 장면이 바뀔 수 있다.
		context.waitFor(minecraft -> ClickTracker.cps(ClickTracker.LEFT) == 0 && ClickTracker.cps(ClickTracker.RIGHT) == 0, 100);
		int leftBefore = context.computeOnClient(minecraft -> ClickTracker.cps(ClickTracker.LEFT));
		float pitch = context.computeOnClient(minecraft -> {
			float before = minecraft.player.getXRot();
			minecraft.player.setXRot(-90.0F);
			return before;
		});

		for (int i = 0; i < 5; i++) {
			input.pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		}

		int[] cps = context.computeOnClient(minecraft -> new int[] {ClickTracker.cps(ClickTracker.RIGHT), ClickTracker.cps(ClickTracker.LEFT)});
		context.runOnClient(minecraft -> minecraft.player.setXRot(pitch));
		check(cps[0] == 5, "게임 중 실제 마우스로 우클릭을 다섯 번 눌렀는데 오른쪽 CPS 가 5 가 아닙니다: " + cps[0]);
		check(cps[1] == leftBefore, "우클릭을 눌렀는데 왼쪽 CPS 가 바뀌었습니다: " + leftBefore + " → " + cps[1]);
	}

	/**
	 * 전체 스위치를 끄면 모든 모듈이 꺼진 것처럼 동작하고, 모듈마다 저장된 켜짐 값과 설정은 그대로다. 다시 켜면 끄기 전과 같다.
	 * 채팅 검색 중이었으면 검색이 풀린다. 무한 채팅의 보관 한도만은 그대로라서, 꺼 둔 동안 채팅이 와도 지난 채팅이 100개로 잘리지 않는다.
	 */
	static void testMasterSwitch(ClientGameTestContext context) {
		check(MasterSwitch.isOn(), "전체 스위치는 기본으로 켜져 있어야 합니다");
		Map<String, JsonObject> saved = context.computeOnClient(minecraft -> {
			Map<String, JsonObject> values = new java.util.HashMap<>();
			Modules.ALL.forEach(module -> values.put(module.id(), module.toJson()));
			return values;
		});
		context.runOnClient(minecraft -> {
			ChatComponent chat = minecraft.gui.hud.getChat();
			chat.clearMessages(false);

			for (int i = 1; i <= 150; i++) {
				chat.addClientSystemMessage(Component.literal("전체 스위치 채움 " + i));
			}

			chat.addClientSystemMessage(Component.literal("전체 스위치 찾을 줄"));
			Modules.CHAT_SEARCH.setQuery(chat, "찾을 줄");
		});
		check(Modules.CHAT_SEARCH.filtering() && chatLineTexts(context).size() == 1, "채팅 검색이 맞는 줄만 보여 주지 않습니다: " + chatLineTexts(context).size() + "줄");

		// 같은 틱에 찍은 세 장: 켰을 때, FPS 표시만 껐을 때, 전체 스위치를 껐을 때.
		int[] fps = elementBox(context, Modules.FPS);
		BufferedImage on = readImage(context.takeScreenshot("master-switch-on"));
		context.runOnClient(minecraft -> Modules.FPS.setEnabled(false));
		BufferedImage without = readImage(context.takeScreenshot("master-switch-no-fps"));
		context.runOnClient(minecraft -> {
			Modules.FPS.setEnabled(true);
			MasterSwitch.set(false);
		});
		BufferedImage off = readImage(context.takeScreenshot("master-switch-off"));
		// 하늘은 낮으로 바꾼 뒤에도 몇 초 동안 조금씩 밝아진다 (사진 사이에 색 하나에 1~2). 그만한 차이는 세지 않는다.
		int drawn = changedPixels(context, on, without, fps);
		int left = changedPixels(context, off, without, fps);
		check(drawn > 50 && left == 0, "전체 스위치를 껐는데 FPS 표시가 화면에 남았습니다: 켰을 때 " + drawn + "픽셀, 껐을 때 " + left + "픽셀");
		context.waitTicks(3);

		List<String> working = Modules.ALL.stream().filter(Module::isEnabled).map(Module::id).toList();
		check(working.isEmpty(), "전체 스위치를 껐는데 동작하는 모듈이 있습니다: " + working);
		check(!FastPack.active(), "전체 스위치를 껐는데 FastPack 이 동작합니다");

		for (Module module : Modules.ALL) {
			check(module.toJson().equals(saved.get(module.id())), "전체 스위치를 껐더니 " + module.id() + " 의 저장 값이 바뀌었습니다: " + saved.get(module.id()) + " → " + module.toJson());
			check(module.isSwitchedOn() == saved.get(module.id()).get("enabled").getAsBoolean(), module.id() + " 의 켜짐 값이 저장 값과 다릅니다");
		}

		check(!Modules.CHAT_SEARCH_BAR.isEnabled() && Modules.CHAT_SEARCH_BAR.isSwitchedOn(), "채팅 검색칸 자리의 켜짐이 채팅 검색 모듈과 다릅니다");
		check(!Modules.CHAT_SEARCH.filtering() && Modules.CHAT_SEARCH.query().isEmpty(), "전체 스위치를 껐는데 채팅 검색이 풀리지 않았습니다: " + Modules.CHAT_SEARCH.query());
		check(chatLineTexts(context).size() == 151, "검색을 푼 채팅창의 줄 수가 다릅니다 (기대 151): " + chatLineTexts(context).size());
		context.runOnClient(minecraft -> minecraft.gui.hud.getChat().addClientSystemMessage(Component.literal("전체 스위치를 끈 뒤의 줄")));
		List<String> kept = chatMessages(context);
		check(kept.size() == 152 && chatLineTexts(context).size() == 152, "꺼 둔 동안 채팅이 왔더니 지난 채팅이 잘렸습니다: 기록 " + kept.size() + "개, 줄 " + chatLineTexts(context).size() + "개");
		check(kept.get(0).equals("전체 스위치를 끈 뒤의 줄"), "전체 스위치를 껐는데 채팅 시간이 붙었습니다: " + kept.get(0));

		// 꺼 둔 동안에도 모듈마다의 스위치는 저장된 값을 바꾼다. 동작은 전체 스위치를 켤 때 따라간다.
		context.runOnClient(minecraft -> Modules.FPS.toggle());
		check(!Modules.FPS.isSwitchedOn() && !Modules.FPS.isEnabled(), "꺼 둔 동안 FPS 의 저장된 켜짐 값을 끄지 못했습니다");
		context.runOnClient(minecraft -> Modules.FPS.toggle());
		check(Modules.FPS.isSwitchedOn() && !Modules.FPS.isEnabled(), "꺼 둔 동안 FPS 를 켰더니 저장된 값이 바뀌지 않았거나 바로 동작합니다");

		context.runOnClient(minecraft -> {
			MasterSwitch.set(true);
			minecraft.gui.hud.getChat().clearMessages(false);
		});

		for (Module module : Modules.ALL) {
			check(module.isEnabled() == module.isSwitchedOn() && module.toJson().equals(saved.get(module.id())), "전체 스위치를 다시 켰는데 " + module.id() + " 가 끄기 전과 다릅니다");
		}

		context.waitTicks(3);
	}

	static void testConfig(ClientGameTestContext context) {
		context.runOnClient(minecraft -> {
			Modules.ZOOM.factor.set(6.0);
			Modules.HITBOX.color.set(0xFF55FF55);
			Modules.CPS.setEnabled(false);
			Modules.FPS.setPosition(minecraft, 100, 50, 400, 200);
			ConfigManager.save();

			Modules.ZOOM.factor.set(4.0);
			Modules.HITBOX.color.set(0xFFFFFFFF);
			Modules.CPS.setEnabled(true);
			Modules.FPS.resetPosition();
			ConfigManager.load();
		});
		check(near(Modules.ZOOM.factor.get(), 6.0), "저장한 줌 배율을 다시 읽지 못했습니다");
		check(Modules.HITBOX.color.get() == 0xFF55FF55, "저장한 히트박스 색상을 다시 읽지 못했습니다");
		check(!Modules.CPS.isEnabled(), "저장한 모듈 켜짐 상태를 다시 읽지 못했습니다");
		int x = context.computeOnClient(minecraft -> Modules.FPS.x(minecraft, 400));
		check(Math.abs(x - 100) <= 1, "저장한 HUD 위치를 다시 읽지 못했습니다: " + x);

		Path file = FabricLoader.getInstance().getConfigDir().resolve("cafeteria.json");
		String json;

		try {
			json = Files.readString(file, StandardCharsets.UTF_8);
		} catch (Exception e) {
			throw new AssertionError("설정 파일을 읽을 수 없습니다: " + file, e);
		}

		check(json.contains("\"zoom_factor\": 6.0") && json.contains("#FF55FF55"), "설정 파일 내용이 예상과 다릅니다");

		// 바닐라 HUD 요소: 옮긴 상태와 자리, 1% 단위 크기가 저장되고 다시 읽힌다.
		context.runOnClient(minecraft -> {
			Modules.TITLE.setPosition(minecraft, 30, 40, 400, 200);
			Modules.CHAT.scale.set(1.37);
			ConfigManager.save();

			Modules.TITLE.resetPosition();
			Modules.CHAT.scale.reset();
			ConfigManager.load();
		});
		check(Modules.TITLE.isMoved(), "타이틀을 옮긴 상태를 다시 읽지 못했습니다");
		int titleX = context.computeOnClient(minecraft -> Modules.TITLE.x(minecraft, 400));
		int titleY = context.computeOnClient(minecraft -> Modules.TITLE.y(minecraft, 200));
		check(Math.abs(titleX - 30) <= 1 && Math.abs(titleY - 40) <= 1, "저장한 타이틀 위치를 다시 읽지 못했습니다: " + titleX + ", " + titleY);
		check(exactly(Modules.CHAT.scale.get(), 1.37), "저장한 채팅 배율(1% 단위)을 다시 읽지 못했습니다: " + Modules.CHAT.scale.get());

		// 1.3.0 까지의 설정 파일(새 요소 항목이 없고 크기가 10% 단위)도 그대로 읽히고, 새 요소는 기본 상태로 남는다.
		try {
			context.runOnClient(minecraft -> {
				Modules.TITLE.resetPosition();
				Modules.CHAT.scale.reset();
				Modules.FPS.scale.reset();
				Files.writeString(file, "{\"modules\":{\"fps\":{\"enabled\":true,\"settings\":{\"scale\":1.3},\"x\":0.25,\"y\":0.5}}}", StandardCharsets.UTF_8);
				ConfigManager.load();
			});
		} catch (java.io.IOException e) {
			throw new AssertionError("설정 파일을 쓸 수 없습니다: " + file, e);
		}

		check(exactly(Modules.FPS.scale.get(), 1.3), "예전 설정 파일의 크기를 읽지 못했습니다: " + Modules.FPS.scale.get());
		int oldX = context.computeOnClient(minecraft -> Modules.FPS.x(minecraft, 400) * 4 - (400 - Modules.FPS.width(minecraft)));
		check(Math.abs(oldX) <= 4, "예전 설정 파일의 HUD 위치를 읽지 못했습니다");
		check(!Modules.TITLE.isMoved() && Modules.TITLE.isEnabled() && exactly(Modules.TITLE.scale.get(), 1.0), "예전 설정 파일을 읽은 뒤 타이틀 요소가 기본 상태가 아닙니다");
		check(Modules.CHAT.isEnabled() && exactly(Modules.CHAT.scale.get(), 1.0), "예전 설정 파일을 읽은 뒤 채팅 요소가 기본 상태가 아닙니다");
		context.runOnClient(minecraft -> Modules.FPS.scale.reset());

		// 깨진 설정 파일이 있어도 게임이 죽지 않고 현재 값을 유지해야 한다.
		try {
			context.runOnClient(minecraft -> {
				Files.writeString(file, "{ 이건 JSON 이 아님", StandardCharsets.UTF_8);
				ConfigManager.load();
				Files.delete(file);
			});
		} catch (java.io.IOException e) {
			throw new AssertionError("설정 파일을 쓸 수 없습니다: " + file, e);
		}

		check(near(Modules.ZOOM.factor.get(), 6.0), "깨진 설정 파일을 읽은 뒤 값이 바뀌었습니다");

		// 설정 파일이 없는 지금은 load 가 아무 값도 바꾸지 않으므로 다른 스레드에서 불러 봐도 된다.
		checkWaitsForConfigLock("ensureLoaded", ConfigManager::ensureLoaded);
		checkWaitsForConfigLock("load", ConfigManager::load);
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 설정 읽기 잠금 — 다른 스레드의 ensureLoaded·load 가 기다렸다가 끝났습니다");
	}
}
