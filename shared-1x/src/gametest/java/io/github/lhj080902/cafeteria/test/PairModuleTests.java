package io.github.lhj080902.cafeteria.test;

import com.google.gson.JsonObject;
import io.github.lhj080902.cafeteria.MasterSwitch;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.fastpack.FastPack;
import io.github.lhj080902.cafeteria.module.Module;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Map;

import static io.github.lhj080902.cafeteria.test.ChatTests.*;
import static io.github.lhj080902.cafeteria.test.Checks.*;
import static io.github.lhj080902.cafeteria.test.PairChatTests.*;
import static io.github.lhj080902.cafeteria.test.PairHelpers.*;

/**
 * 1.20.1 과 1.21.4 가 함께 쓰는 게임 테스트: 설정 파일, 전체 스위치, 실행 표지, 키 겹침 등 모듈 전반.
 * 네 판이 같은 것은 shared 의 ModuleTests 에, 26.x 는 shared-26 의 같은 이름 클래스에 있다.
 * 판마다 있는 CafeteriaClientGameTest.runTest 가 그 판의 차례대로 부른다.
 */
final class PairModuleTests {
	private PairModuleTests() {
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
			ChatComponent chat = minecraft.gui.getChat();
			chat.clearMessages(false);

			for (int i = 1; i <= 150; i++) {
				chat.addMessage(Component.literal("전체 스위치 채움 " + i));
			}

			chat.addMessage(Component.literal("전체 스위치 찾을 줄"));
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
			MasterSwitch.set(minecraft, false);
		});
		BufferedImage off = readImage(context.takeScreenshot("master-switch-off"));
		int drawn = differentPixels(context, on, without, fps);
		int left = differentPixels(context, off, without, fps);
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
		context.runOnClient(minecraft -> minecraft.gui.getChat().addMessage(Component.literal("전체 스위치를 끈 뒤의 줄")));
		List<String> kept = chatMessages(context);
		check(kept.size() == 152 && chatLineTexts(context).size() == 152, "꺼 둔 동안 채팅이 왔더니 지난 채팅이 잘렸습니다: 기록 " + kept.size() + "개, 줄 " + chatLineTexts(context).size() + "개");
		check(kept.get(0).equals("전체 스위치를 끈 뒤의 줄"), "전체 스위치를 껐는데 채팅 시간이 붙었습니다: " + kept.get(0));

		// 꺼 둔 동안에도 모듈마다의 스위치는 저장된 값을 바꾼다. 동작은 전체 스위치를 켤 때 따라간다.
		context.runOnClient(minecraft -> Modules.FPS.toggle());
		check(!Modules.FPS.isSwitchedOn() && !Modules.FPS.isEnabled(), "꺼 둔 동안 FPS 의 저장된 켜짐 값을 끄지 못했습니다");
		context.runOnClient(minecraft -> Modules.FPS.toggle());
		check(Modules.FPS.isSwitchedOn() && !Modules.FPS.isEnabled(), "꺼 둔 동안 FPS 를 켰더니 저장된 값이 바뀌지 않았거나 바로 동작합니다");

		context.runOnClient(minecraft -> {
			MasterSwitch.set(minecraft, true);
			minecraft.gui.getChat().clearMessages(false);
		});

		for (Module module : Modules.ALL) {
			check(module.isEnabled() == module.isSwitchedOn() && module.toJson().equals(saved.get(module.id())), "전체 스위치를 다시 켰는데 " + module.id() + " 가 끄기 전과 다릅니다");
		}

		context.waitTicks(3);
	}
}
