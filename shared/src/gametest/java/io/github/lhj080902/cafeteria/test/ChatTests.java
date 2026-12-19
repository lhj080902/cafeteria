package io.github.lhj080902.cafeteria.test;

import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.gui.ChatSearchBar;
import io.github.lhj080902.cafeteria.module.MentionModule;
import io.github.lhj080902.cafeteria.util.HangulComposer;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.social.PlayerSocialManager;
import net.minecraft.network.chat.Component;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;

import static io.github.lhj080902.cafeteria.test.Checks.*;

/**
 * 네 판이 함께 쓰는 게임 테스트: 채팅, 채팅 검색, 한글 입력, 멘션 알림.
 * 판마다 있는 CafeteriaClientGameTest.runTest 가 그 판의 차례대로 부른다.
 */
final class ChatTests {
	private ChatTests() {
	}

	/** 한글 조합기: 영문 자판 글자를 두벌식으로 조합한다 (순수 계산). */
	static void testHangulComposer() {
		String[][] cases = {
			{"dkssudgktpdy", "안녕하세요"}, {"rkskek", "가나다"}, {"dhk", "와"}, {"ekfr", "닭"}, {"ekfrdl", "닭이"},
			{"dlfrdj", "읽어"}, {"Rkrdl", "깍이"}, {"tkfkd", "사랑"}, {"ghkdlxld", "화이팅"}, {"rr", "ㄱㄱ"}, {"kk", "ㅏㅏ"}, {"QOrl", "뺴기"}, {"Qkrl", "빠기"}
		};

		for (String[] each : cases) {
			HangulComposer composer = new HangulComposer();
			StringBuilder text = new StringBuilder();

			for (char key : each[0].toCharArray()) {
				HangulComposer.Edit edit = composer.type(key);
				text.setLength(text.length() - edit.delete());
				text.append(edit.insert());
			}

			check(text.toString().equals(each[1]), "한글 조합이 다릅니다: " + each[0] + " → " + text + " (기대 " + each[1] + ")");
		}

		// 지우기는 조합 중인 글자를 한 단계씩 되돌린다: 닭 → 달 → 다 → ㄷ → (없음)
		HangulComposer composer = new HangulComposer();
		StringBuilder text = new StringBuilder();

		for (char key : "ekfr".toCharArray()) {
			HangulComposer.Edit edit = composer.type(key);
			text.setLength(text.length() - edit.delete());
			text.append(edit.insert());
		}

		for (String expected : new String[] {"달", "다", "ㄷ", ""}) {
			HangulComposer.Edit edit = composer.backspace();
			text.setLength(text.length() - edit.delete());
			text.append(edit.insert());
			check(text.toString().equals(expected), "한글 지우기가 다릅니다: " + text + " (기대 " + expected + ")");
		}

		check(composer.backspace() == null && HangulComposer.jamo('1') == 0, "조합이 끝난 뒤의 지우기나 숫자를 조합기가 받았습니다");
	}

	/** 다른 모드처럼 입력칸을 EditBox 없이 직접 만든 화면. */
	static final class CustomFieldScreen extends net.minecraft.client.gui.screens.Screen {
		final net.minecraft.client.gui.components.events.GuiEventListener field = new net.minecraft.client.gui.components.events.GuiEventListener() {
			private boolean focused;

			@Override
			public void setFocused(boolean focused) {
				this.focused = focused;
			}

			@Override
			public boolean isFocused() {
				return focused;
			}
		};

		CustomFieldScreen() {
			super(Component.literal("직접 만든 입력칸"));
		}
	}

	/** EditBox 하나를 담은 목록 (초점이 목록을 거쳐 EditBox 로 이어진다). */
	static final class EditBoxHolder extends net.minecraft.client.gui.components.events.AbstractContainerEventHandler {
		private final net.minecraft.client.gui.components.EditBox box;

		EditBoxHolder(net.minecraft.client.gui.components.EditBox box) {
			this.box = box;
		}

		@Override
		public List<? extends net.minecraft.client.gui.components.events.GuiEventListener> children() {
			return List.of(box);
		}
	}

	/** 검색칸 오른쪽의 개수 글자. 검색 중이 아니면 빈 글자. */
	static String searchCount(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> {
			Component count = Modules.CHAT_SEARCH.countText();
			return count == null ? "" : count.getString();
		});
	}

	/** (왼쪽, 위) 에 놓인 채팅 검색칸이 상자 [왼쪽, 위, 폭, 높이] 와 겹치는지. */
	static boolean barOverlaps(int[] bar, int[] box) {
		return bar[0] < box[0] + box[2] && bar[0] + ChatSearchBar.WIDTH > box[0] && bar[1] < box[1] + box[3] && bar[1] + ChatSearchBar.HEIGHT > box[1];
	}

	/** 멘션 알림이 울린 횟수가 before 에서 하나 늘 때까지 기다린다 (최대 40틱). */
	static void awaitDing(ClientGameTestContext context, int before, String message) {
		for (int tick = 0; tick < 40 && Modules.MENTION.dings() == before; tick++) {
			context.waitTick();
		}

		check(Modules.MENTION.dings() == before + 1, message + ": 울린 횟수 " + before + " → " + Modules.MENTION.dings());
	}

	/**
	 * trigger 가 멘션 알림을 한 번 울리는지 본다. 그 뒤 다시 울리기까지의 시간을 넘겨 기다려서, 다음 검사가 그 시간 때문에 조용한 일이 없게 한다.
	 * 기다리는 동안 더 울려도 안 된다.
	 */
	static void expectDing(ClientGameTestContext context, Runnable trigger, String message) {
		int before = Modules.MENTION.dings();
		trigger.run();
		awaitDing(context, before, message);
		context.waitTicks(MentionModule.COOLDOWN_TICKS + 1);
		check(Modules.MENTION.dings() == before + 1, message + " (한 번만 울려야 합니다): 울린 횟수 " + before + " → " + Modules.MENTION.dings());
	}

	/** trigger 가 멘션 알림을 울리지 않는지 본다. 모듈이 줄을 그 자리에서 처리하는 trigger 에만 쓴다 (패킷으로 오는 줄은 expectQuietLine). */
	static void expectQuiet(Runnable trigger, String message) {
		int before = Modules.MENTION.dings();
		trigger.run();
		check(Modules.MENTION.dings() == before, message + ": 울린 횟수 " + before + " → " + Modules.MENTION.dings());
	}

	/** 소셜 관리자가 기억한 이름 하나를 지운다. 지우는 함수가 없어서 이름과 UUID 를 짝지어 둔 표를 형식(Map)으로 찾는다. */
	static void forgetDiscoveredName(PlayerSocialManager social, String name) {
		try {
			for (Field field : PlayerSocialManager.class.getDeclaredFields()) {
				if (Map.class.isAssignableFrom(field.getType())) {
					field.setAccessible(true);
					((Map<?, ?>) field.get(social)).remove(name);
				}
			}
		} catch (IllegalAccessException e) {
			throw new AssertionError("소셜 관리자가 기억한 이름을 지울 수 없습니다", e);
		}
	}
}
