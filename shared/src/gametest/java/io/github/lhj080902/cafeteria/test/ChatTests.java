package io.github.lhj080902.cafeteria.test;

import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.config.ConfigManager;
import io.github.lhj080902.cafeteria.gui.CafeteriaScreen;
import io.github.lhj080902.cafeteria.gui.ChatSearchBar;
import io.github.lhj080902.cafeteria.module.KoreanChatModule;
import io.github.lhj080902.cafeteria.gui.HudEditScreen;
import io.github.lhj080902.cafeteria.gui.ModuleSettingsScreen;
import io.github.lhj080902.cafeteria.hud.HudElement;
import io.github.lhj080902.cafeteria.module.MentionModule;
import io.github.lhj080902.cafeteria.module.ChatAnimationModule;
import io.github.lhj080902.cafeteria.util.HangulComposer;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.social.PlayerSocialManager;
import net.minecraft.network.chat.Component;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import io.github.lhj080902.cafeteria.compat.Game;
import io.github.lhj080902.cafeteria.compat.Keys;

import static io.github.lhj080902.cafeteria.test.Checks.*;
import static io.github.lhj080902.cafeteria.test.HudTests.*;
import static io.github.lhj080902.cafeteria.test.Inputs.*;
import static io.github.lhj080902.cafeteria.test.PairHelpers.*;
import static io.github.lhj080902.cafeteria.test.ScreenTests.*;

/**
 * 네 판이 함께 쓰는 게임 테스트: 채팅, 채팅 검색, 한글 입력, 멘션 알림.
 * 판마다 있는 CafeteriaClientGameTest.runTest 가 그 판의 차례대로 부른다.
 */
final class ChatTests {
	private ChatTests() {
	}

	/** 채팅창에 쌓인 메시지를 최근 것부터 글자로 돌려준다. (필드 이름이 환경마다 달라서 형식으로 찾는다.) */
	static List<String> chatMessages(ClientGameTestContext context) {
		return context.computeOnClient(PairHelpers::readChat);
	}

	/** 채팅 시간: 채팅창에 올라오는 메시지 왼쪽에 시각이 붙는다. */
	static void testChatTime(ClientGameTestContext context) {
		check(Modules.CHAT_TIME.isEnabled(), "채팅 시간은 기본으로 켜져 있어야 합니다");
		LocalTime time = LocalTime.of(14, 5, 9);
		check(Modules.CHAT_TIME.formatTime(time).equals("14:05"), "기본 시간 형식이 다릅니다: " + Modules.CHAT_TIME.formatTime(time));
		context.runOnClient(minecraft -> Modules.CHAT_TIME.format.set("hms24"));
		check(Modules.CHAT_TIME.formatTime(time).equals("14:05:09"), "초 포함 형식이 다릅니다: " + Modules.CHAT_TIME.formatTime(time));
		context.runOnClient(minecraft -> Modules.CHAT_TIME.format.set("hm12"));
		String twelveHour = context.computeOnClient(minecraft -> Modules.CHAT_TIME.formatTime(time));
		boolean korean = context.computeOnClient(minecraft -> minecraft.getLanguageManager().getSelected().startsWith("ko"));
		check(twelveHour.equals(korean ? "오후 2:05" : "2:05 PM"), "오전/오후 형식이 다릅니다: " + twelveHour);
		check(context.computeOnClient(minecraft -> Modules.CHAT_TIME.withTime(Component.literal("안녕"), time).getString()).equals("[" + twelveHour + "] 안녕"),
			"시간을 붙인 메시지가 예상과 다릅니다");
		context.runOnClient(minecraft -> Modules.CHAT_TIME.format.reset());

		context.runOnClient(minecraft -> {
			Game.chat().clearMessages(false);
			Game.chatMessage(Component.literal("<Steve> 카페테리아 채팅 시간 테스트"));
			Modules.CHAT_TIME.brackets.set(false);
			Game.chatMessage(Component.literal("<Alex> 대괄호 없이"));
			Modules.CHAT_TIME.brackets.reset();
			Modules.CHAT_TIME.setEnabled(false);
			Game.chatMessage(Component.literal("<Steve> 시간 표시를 끈 메시지"));
			Modules.CHAT_TIME.setEnabled(true);
		});
		List<String> messages = chatMessages(context);
		check(messages.size() == 3, "채팅 메시지 수가 다릅니다: " + messages);
		check(messages.get(2).matches("\\[\\d\\d:\\d\\d] <Steve> 카페테리아 채팅 시간 테스트"), "채팅에 시간이 붙지 않았습니다: " + messages.get(2));
		check(messages.get(1).matches("\\d\\d:\\d\\d <Alex> 대괄호 없이"), "대괄호를 끈 형식이 다릅니다: " + messages.get(1));
		check(messages.get(0).equals("<Steve> 시간 표시를 끈 메시지"), "모듈을 껐는데 시간이 붙었습니다: " + messages.get(0));
		context.waitTicks(3);
		context.takeScreenshot("chat-time");
		context.runOnClient(minecraft -> Game.chat().clearMessages(false));
	}

	/** 무한 채팅: 바닐라의 100줄 제한을 넘겨도 예전 채팅이 지워지지 않는다. */
	static void testInfiniteChat(ClientGameTestContext context) {
		check(Modules.INFINITE_CHAT.isEnabled(), "무한 채팅은 기본으로 켜져 있어야 합니다");
		context.runOnClient(minecraft -> {
			Game.chat().clearMessages(false);

			for (int i = 1; i <= 250; i++) {
				Game.chatMessage(Component.literal("무한 채팅 " + i + "번째 줄"));
			}
		});
		List<String> kept = chatMessages(context);
		check(kept.size() == 250, "250줄을 넣었는데 " + kept.size() + "줄만 남았습니다");
		check(kept.get(249).endsWith("무한 채팅 1번째 줄"), "가장 오래된 채팅이 지워졌습니다: " + kept.get(249));

		// 채팅창을 열고 맨 위로 올리면 첫 줄까지 보인다.
		context.setScreen(() -> chatScreen(""));
		context.runOnClient(minecraft -> Game.chat().scrollChat(100000));
		context.waitTicks(3);
		context.takeScreenshot("infinite-chat-scrolled-to-top");
		context.setScreen(() -> null);

		// 모듈을 끄면 다음 메시지부터 바닐라처럼 100줄만 남는다.
		context.runOnClient(minecraft -> {
			Modules.INFINITE_CHAT.setEnabled(false);
			Game.chatMessage(Component.literal("무한 채팅을 끈 뒤의 줄"));
			Modules.INFINITE_CHAT.setEnabled(true);
		});
		check(chatMessages(context).size() == 100, "모듈을 껐는데 100줄로 줄지 않았습니다: " + chatMessages(context).size());
		context.runOnClient(minecraft -> Game.chat().clearMessages(false));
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

	/**
	 * 한글 채팅: 글자 하나를 칠 때 입력칸의 "내용이 바뀜" 알림은 한 번만, 바뀐 뒤의 내용으로 간다.
	 * 조합 중인 글자를 지우고 다시 넣는 두 단계로 알리면, 키 한 번에 첫 알림만 받는 화면(Xaero 웨이포인트 이름칸)은 지운 직후의 내용을 저장한다.
	 */
	static void testKoreanSingleChange(ClientGameTestContext context, TestInput input) {
		Modules.KOREAN_CHAT.setKorean(true);
		List<String> changes = new java.util.concurrent.CopyOnWriteArrayList<>();
		context.setScreen(() -> chatScreen(""));
		context.runOnClient(minecraft -> {
			for (var child : Game.screen().children()) {
				if (child instanceof net.minecraft.client.gui.components.EditBox box) {
					box.setResponder(changes::add);
				}
			}
		});
		input.typeChars("gksrmf");
		input.pressKey(Keys.BACKSPACE);
		check(changes.equals(List.of("ㅎ", "하", "한", "한ㄱ", "한그", "한글", "한그")), "글자 하나를 칠 때 입력칸 변경 알림이 한 번씩, 바뀐 뒤의 내용으로 가지 않았습니다: " + changes);
		context.setScreen(() -> null);
		context.waitFor(minecraft -> Game.screen() == null);
		Modules.KOREAN_CHAT.setKorean(false);
	}

	/**
	 * 한글 채팅: 입력칸을 직접 만든 다른 모드의 화면에서는 윈도우 입력기에 맡기고(입력기를 켬),
	 * 게임 중·바닐라 화면·Cafeteria 화면·EditBox 에 글을 쓰는 중에는 Cafeteria 가 조합한다(입력기를 끔).
	 * 입력기를 실제로 켜고 끄는 것은 Windows 에서만 일어나서, 여기서는 어느 쪽으로 판단하는지만 본다.
	 */
	static void testKoreanImeScreens(ClientGameTestContext context) {
		String wrong = context.computeOnClient(minecraft -> {
			StringBuilder result = new StringBuilder();
			net.minecraft.client.gui.components.EditBox box = new net.minecraft.client.gui.components.EditBox(minecraft.font, 0, 0, 100, 20, Component.empty());
			CustomFieldScreen custom = new CustomFieldScreen();

			if (KoreanChatModule.usesWindowsIme(null)) {
				result.append("게임 중, ");
			}

			if (KoreanChatModule.usesWindowsIme(chatScreen(""))) {
				result.append("채팅창, ");
			}

			if (KoreanChatModule.usesWindowsIme(new InventoryScreen(minecraft.player))) {
				result.append("인벤토리, ");
			}

			if (KoreanChatModule.usesWindowsIme(new CafeteriaScreen(null))) {
				result.append("Cafeteria 설정, ");
			}

			custom.setFocused(custom.field);

			if (!KoreanChatModule.usesWindowsIme(custom)) {
				result.append("다른 모드가 직접 만든 입력칸에 글을 쓰는 중, ");
			}

			custom.setFocused(box);

			if (KoreanChatModule.usesWindowsIme(custom)) {
				result.append("다른 모드 화면의 EditBox 에 글을 쓰는 중, ");
			}

			// 목록 안의 입력칸(Cloth Config 설정처럼 목록 → 줄 → EditBox 로 초점이 이어지는 경우).
			EditBoxHolder holder = new EditBoxHolder(box);
			custom.setFocused(holder);
			holder.setFocused(box);

			if (KoreanChatModule.usesWindowsIme(custom)) {
				result.append("다른 모드 화면의 목록 안 EditBox 에 글을 쓰는 중, ");
			}

			return result.toString();
		});
		check(wrong.isEmpty(), "윈도우 입력기에 맡길 화면인지를 잘못 판단했습니다: " + wrong);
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

	/** 채팅 입력줄의 글자. */
	static String chatInput(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> {
			for (var child : Game.screen().children()) {
				if (child instanceof net.minecraft.client.gui.components.EditBox box) {
					return box.getValue();
				}
			}

			return null;
		});
	}

	/** 검색칸에 text 를 넣고 찾을 때까지 기다린다. */
	static void search(ClientGameTestContext context, String text) {
		context.runOnClient(minecraft -> searchBar(minecraft).setValue(text));
		waitForSearch(context);
	}

	/** 검색칸의 글자로 찾을 때까지 기다린다 (글자를 치다 멈춘 뒤에 찾는다). */
	static void waitForSearch(ClientGameTestContext context) {
		context.waitFor(minecraft -> Modules.CHAT_SEARCH.query().equals(searchBar(minecraft).getValue()));
	}

	/** 열린 화면의 채팅 검색칸. 없으면 null. */
	static ChatSearchBar searchBar(Minecraft minecraft) {
		if (Game.screen() != null) {
			for (var child : Game.screen().children()) {
				if (child instanceof ChatSearchBar bar) {
					return bar;
				}
			}
		}

		return null;
	}

	/** 열린 채팅의 검색칸 왼쪽 위 (화면 좌표). */
	static int[] barPosition(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> new int[] {searchBar(minecraft).left(), searchBar(minecraft).top()});
	}

	/** 검색칸 오른쪽의 개수 글자. 검색 중이 아니면 빈 글자. */
	static String searchCount(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> {
			Component count = Modules.CHAT_SEARCH.countText();
			return count == null ? "" : count.getString();
		});
	}

	/** 열린 채팅 화면의 채팅 입력칸. (필드 이름이 환경마다 달라서 형식으로 찾는다.) */
	static net.minecraft.client.gui.components.EditBox chatInputBox(Minecraft minecraft) {
		return (net.minecraft.client.gui.components.EditBox) fieldOfType(Game.screen(), net.minecraft.client.gui.components.EditBox.class);
	}

	/**
	 * 오른쪽 Shift 배치 화면의 채팅 검색칸 (1.9.1): 채팅 검색이 켜져 있으면 채팅을 열었을 때의 자리에 예시가 보이고, 다른 HUD 처럼 옮긴다
	 * (끌기, 방향키, 박스 선택, Ctrl+A, Shift 맞춤). 크기는 바꿀 수 없고(꼭짓점 손잡이·휠 없음), Delete 로 꺼지지 않고, 우클릭하면 채팅 검색 설정이 열리며,
	 * R·전체 위치 초기화로 기본 자리에 간다. GUI 높이 300 에서는 기본 자리가 배치 화면의 버튼 줄에 걸리는데, 검색칸은 버튼 밖으로 잡을 곳이 남으므로
	 * 버튼이 먼저 눌리고 검색칸은 버튼 밖으로 나온 끝을 잡는다. 버튼 밖에 잡을 곳이 없는 작은 요소는 반대로 버튼보다 먼저 잡힌다.
	 */
	static void testChatSearchInHudEditor(ClientGameTestContext context, TestInput input) {
		check(Modules.CHAT_SEARCH.isEnabled(), "채팅 검색이 켜져 있어야 합니다");
		context.runOnClient(minecraft -> {
			Modules.CHAT_SEARCH.resetPosition();

			// 다른 요소와 겹치거나 그 가장자리에 붙지 않게, 옮길 수 없는 채팅창만 남긴다.
			for (HudElement element : Modules.HUD) {
				element.setEnabled(element == Modules.CHAT);
			}
		});
		context.setScreen(() -> new HudEditScreen(null));
		context.waitTicks(3);
		int[] home = chatSearchPosition(context);
		int[] box = {home[0], home[1], ChatSearchBar.WIDTH, ChatSearchBar.HEIGHT};
		BufferedImage editing = readImage(context.takeScreenshot("hud-edit-chat-search"));

		// 1) 검색칸을 끌면 끈 만큼 옮겨진다 (채팅을 열지 않아도). 손잡이가 아닌 글자 칸 자리를 잡아도 된다.
		//    아래 단계들은 배치 화면의 버튼 줄(안내문 아래)에 닿지 않는 높이에서 움직인다. 버튼과 겹치는 경우는 맨 끝에서 따로 본다.
		dragAt(context, home[0] + 60, home[1] + 6, 30, 20);
		int[] moved = chatSearchPosition(context);
		check(moved[0] == home[0] + 30 && moved[1] == home[1] + 20,
			"배치 화면에서 채팅 검색칸을 끌었는데 끈 만큼 옮겨지지 않았습니다: " + Arrays.toString(home) + " → " + Arrays.toString(moved));
		check(selection(context).equals(Set.of(Modules.CHAT_SEARCH_BAR)), "끈 채팅 검색칸만 선택돼야 합니다: " + names(selection(context)));
		check(Modules.CHAT_SEARCH_BAR.name().getString().equals(Modules.CHAT_SEARCH.name().getString()), "배치 화면의 채팅 검색칸 이름이 채팅 검색과 다릅니다");
		context.takeScreenshot("hud-edit-chat-search-moved");

		// 2) 방향키로 1픽셀, Shift 와 함께 누르면 10픽셀 옮긴다.
		input.pressKey(Keys.RIGHT);
		input.holdShift();
		Inputs.pressKeyWithModifiers(context, input, Keys.DOWN);
		input.releaseShift();
		int[] nudged = chatSearchPosition(context);
		check(nudged[0] == moved[0] + 1 && nudged[1] == moved[1] + 10, "방향키로 채팅 검색칸이 옮겨지지 않았습니다: " + Arrays.toString(moved) + " → " + Arrays.toString(nudged));

		// 3) 크기는 바뀌지 않는다: 휠을 굴려도 그대로이고, 꼭짓점 자리를 끌면 크기 대신 자리가 옮겨진다 (꼭짓점 손잡이가 없다).
		HudElement bar = Modules.CHAT_SEARCH_BAR;
		context.runOnClient(minecraft -> Inputs.mouseScrolled(Game.screen(), nudged[0] + 60, nudged[1] + 6, 1));
		check(Arrays.equals(chatSearchPosition(context), nudged) && near(bar.scale.get(), 1.0), "휠을 굴렸더니 채팅 검색칸이 움직이거나 크기가 바뀌었습니다: "
			+ Arrays.toString(chatSearchPosition(context)) + ", " + bar.scale.get());
		dragAt(context, nudged[0] + ChatSearchBar.WIDTH - 1, nudged[1] + ChatSearchBar.HEIGHT - 1, 10, 10);
		int[] cornerMoved = chatSearchPosition(context);
		check(cornerMoved[0] == nudged[0] + 10 && cornerMoved[1] == nudged[1] + 10, "채팅 검색칸의 꼭짓점 자리를 끌었는데 자리가 옮겨지지 않았습니다: "
			+ Arrays.toString(nudged) + " → " + Arrays.toString(cornerMoved));
		check(near(bar.scale.get(), 1.0) && context.computeOnClient(minecraft -> bar.width(minecraft) == ChatSearchBar.WIDTH && bar.height(minecraft) == ChatSearchBar.HEIGHT),
			"채팅 검색칸의 크기가 바뀌었습니다: " + bar.scale.get());

		// 4) Delete 를 눌러도 꺼지지 않는다 (채팅창처럼). 끄는 것은 설정에서 한다.
		input.pressKey(Keys.DELETE);
		check(Modules.CHAT_SEARCH.isEnabled() && Arrays.equals(chatSearchPosition(context), cornerMoved), "배치 화면에서 Delete 를 눌렀더니 채팅 검색이 꺼지거나 검색칸이 움직였습니다");

		// 5) Ctrl+A 와 박스 선택에 들어간다. 고르고 R 을 누르면 기본 자리로 돌아간다.
		input.holdControl();
		Inputs.pressKeyWithModifiers(context, input, TestKeys.A);
		input.releaseControl();
		check(selection(context).equals(Set.of(Modules.CHAT_SEARCH_BAR)), "Ctrl+A 로 채팅 검색칸이 선택되지 않았습니다: " + names(selection(context)));
		double boxX = cornerMoved[0] - 20;
		double boxY = cornerMoved[1] + 2;
		context.runOnClient(minecraft -> {
			// 빈 곳을 눌렀다 떼면 선택이 풀리고, 빈 곳에서 검색칸까지 끌면 박스에 닿은 검색칸이 선택된다.
			Inputs.mouseClicked(Game.screen(), boxX, boxY, Keys.MOUSE_LEFT);
			Inputs.mouseReleased(Game.screen(), boxX, boxY, Keys.MOUSE_LEFT);
		});
		check(selection(context).isEmpty(), "빈 곳을 눌렀는데 선택이 풀리지 않았습니다: " + names(selection(context)));
		dragAt(context, boxX, boxY, 30, 6);
		check(selection(context).equals(Set.of(Modules.CHAT_SEARCH_BAR)), "박스 선택에 채팅 검색칸이 들어가지 않았습니다: " + names(selection(context)));
		input.pressKey(Keys.R);
		check(Arrays.equals(chatSearchPosition(context), home), "R 을 눌렀는데 채팅 검색칸이 기본 자리로 돌아가지 않았습니다: " + Arrays.toString(chatSearchPosition(context)) + " (기대 " + Arrays.toString(home) + ")");

		// 6) Shift 를 누른 채 끌면 화면 가장자리에 붙는다 (왼쪽 끝에서 3픽셀 떨어진 자리 → 왼쪽 끝).
		input.holdShift();
		dragAt(context, home[0] + 60, home[1] + 6, 3 - home[0], 20);
		input.releaseShift();
		int[] snapped = chatSearchPosition(context);
		check(snapped[0] == 0 && snapped[1] == home[1] + 20, "Shift 를 누른 채 끌었는데 채팅 검색칸이 화면 왼쪽 끝에 붙지 않았습니다: " + Arrays.toString(snapped));
		input.pressKey(Keys.R);

		// 7) 우클릭 메뉴의 [설정] 으로 채팅 검색 설정 화면이 열린다 (크기가 있는 HUD 설정이 아니라). 닫으면 배치 화면으로 돌아온다.
		//    채팅 검색칸은 HUD 의 앞뒤 차례와 상관이 없으므로 메뉴에 차례 줄이 없다.
		rightClickAt(context, home[0] + 60, home[1] + 6);
		List<String> menu = shownWidgets(context);
		check(menu.contains(translated(context, "cafeteria.hud_edit.menu.settings")) && !menu.contains(translated(context, "cafeteria.hud_edit.menu.front"))
			&& !menu.contains(translated(context, "cafeteria.hud_edit.menu.back")), "채팅 검색칸의 메뉴에 앞뒤 차례 줄이 있거나 [설정] 이 없습니다: " + menu);
		context.clickScreenButton("cafeteria.hud_edit.menu.settings");
		context.waitForScreen(ModuleSettingsScreen.class);
		String title = context.computeOnClient(minecraft -> Game.screen().getTitle().getString());
		check(title.equals(Modules.CHAT_SEARCH.name().getString()), "채팅 검색칸을 우클릭해서 연 설정이 채팅 검색 설정이 아닙니다: " + title);
		context.clickScreenButton("gui.done");
		context.waitForScreen(HudEditScreen.class);

		// 8) 채팅 검색을 끄면 배치 화면에 나오지 않는다 (그 자리를 끌어도 잡히지 않는다).
		context.runOnClient(minecraft -> Modules.CHAT_SEARCH.setEnabled(false));
		dragAt(context, home[0] + 60, home[1] + 6, 30, 20);
		context.runOnClient(minecraft -> Modules.CHAT_SEARCH.setEnabled(true));
		check(Arrays.equals(chatSearchPosition(context), home), "채팅 검색을 껐는데 배치 화면에서 검색칸이 잡혔습니다: " + Arrays.toString(chatSearchPosition(context)));

		// 9) 옮긴 자리는 저장되고, 채팅을 열면 검색칸이 그 자리에 있다.
		dragAt(context, home[0] + 60, home[1] + 6, 30, 20);
		int[] placed = chatSearchPosition(context);
		check(placed[0] == home[0] + 30 && placed[1] == home[1] + 20, "채팅 검색칸을 다시 끌었는데 옮겨지지 않았습니다: " + Arrays.toString(placed));
		context.clickScreenButton("gui.done");
		context.waitFor(minecraft -> Game.screen() == null);
		context.runOnClient(minecraft -> {
			Modules.CHAT_SEARCH.resetPosition();
			ConfigManager.load();
		});
		check(Arrays.equals(chatSearchPosition(context), placed), "배치 화면에서 옮긴 채팅 검색칸 자리가 저장되지 않았습니다: " + Arrays.toString(chatSearchPosition(context)));
		context.setScreen(() -> chatScreen(""));
		check(Arrays.equals(barPosition(context), placed), "채팅을 열었는데 검색칸이 배치 화면에서 옮긴 자리에 있지 않습니다: " + Arrays.toString(barPosition(context)));
		context.setScreen(() -> null);
		context.waitFor(minecraft -> Game.screen() == null);

		// 10) 설정 화면의 "전체 위치 초기화"는 채팅 검색칸도 기본 자리로 돌린다.
		context.setScreen(() -> new CafeteriaScreen(new HudEditScreen(null)));
		context.clickScreenButton("cafeteria.screen.reset_all");
		context.waitForScreen(ConfirmScreen.class);
		context.clickScreenButton("cafeteria.screen.reset_all.confirm");
		context.waitForScreen(CafeteriaScreen.class);
		check(Arrays.equals(chatSearchPosition(context), home), "전체 위치 초기화를 눌렀는데 채팅 검색칸이 기본 자리가 아닙니다: " + Arrays.toString(chatSearchPosition(context)));
		context.setScreen(() -> null);
		context.waitFor(minecraft -> Game.screen() == null);
		context.waitTicks(3);

		// 11) 예시는 배치 화면에서만 보인다: 손잡이 점(회색)이 배치 화면에는 있고 평소 게임 화면의 같은 자리에는 없다.
		BufferedImage plain = readImage(context.takeScreenshot("chat-search-no-preview"));
		int previewGrip = gripPixels(context, editing, box);
		int plainGrip = gripPixels(context, plain, box);
		check(previewGrip >= 40 && plainGrip < 10, "채팅 검색칸 예시가 배치 화면에서만 보여야 합니다 (손잡이 점): 배치 화면 " + previewGrip + "픽셀, 평소 " + plainGrip + "픽셀");

		// 12) GUI 높이 300 (1440x900 같은 화면)에서는 기본 자리가 배치 화면의 [설정]·[완료] 버튼 줄에 걸린다.
		//     검색칸은 버튼 막대 밖(오른쪽)으로 나와 잡을 곳이 남으므로, 버튼이 검색칸 위에 그려지고 먼저 눌린다. 검색칸은 버튼 밖으로 나온 오른쪽 끝을 잡아 옮긴다.
		int[] window = context.computeOnClient(minecraft -> new int[] {minecraft.getWindow().getWidth(), minecraft.getWindow().getHeight(), (int) minecraft.getWindow().getGuiScale()});
		input.resizeWindow(window[0], 300 * window[2]);
		context.waitTicks(2);
		int guiHeight = context.computeOnClient(minecraft -> minecraft.getWindow().getGuiScaledHeight());
		check(guiHeight == 300, "GUI 높이를 300 으로 바꾸지 못했습니다: " + guiHeight);
		context.setScreen(() -> new HudEditScreen(null));
		context.waitTicks(3);
		int[] tall = chatSearchPosition(context);
		int[] settings = buttonBox(context, "cafeteria.hud_edit.settings");
		int[] done = buttonBox(context, "gui.done");
		check(barOverlaps(tall, settings) && barOverlaps(tall, done), "GUI 높이 300 에서 채팅 검색칸 기본 자리가 버튼과 겹치지 않습니다 (이 검사의 전제): 검색칸 "
			+ Arrays.toString(tall) + ", [설정] " + Arrays.toString(settings) + ", [완료] " + Arrays.toString(done));
		context.takeScreenshot("hud-edit-chat-search-buttons");
		clickAt(context, settings[0] + settings[2] / 2.0, settings[1] + settings[3] / 2.0);
		check(context.computeOnClient(minecraft -> Game.screen() instanceof CafeteriaScreen), "채팅 검색칸이 걸친 [설정] 버튼을 눌렀는데 설정 화면이 열리지 않았습니다");
		context.setScreen(() -> new HudEditScreen(null));
		clickAt(context, done[0] + done[2] / 2.0, done[1] + done[3] / 2.0);
		check(context.computeOnClient(minecraft -> Game.screen() == null), "채팅 검색칸이 걸친 [완료] 버튼을 눌렀는데 배치 화면이 닫히지 않았습니다");
		context.setScreen(() -> new HudEditScreen(null));
		double endX = tall[0] + ChatSearchBar.WIDTH - 6;
		check(endX >= Math.max(settings[0] + settings[2], done[0] + done[2]), "채팅 검색칸의 오른쪽 끝이 버튼 밖으로 나오지 않았습니다: " + endX);
		dragAt(context, endX, tall[1] + 6, 0, 40);
		check(Arrays.equals(chatSearchPosition(context), new int[] {tall[0], tall[1] + 40}), "버튼 밖으로 나온 채팅 검색칸 끝을 잡아 끌었는데 옮겨지지 않았습니다: "
			+ Arrays.toString(tall) + " → " + Arrays.toString(chatSearchPosition(context)));
		context.runOnClient(minecraft -> Modules.CHAT_SEARCH.resetPosition());

		//     반대로 [설정] 버튼 위에 다 올라간 작은 요소(FPS)는 버튼 밖에 잡을 곳이 없어서 버튼 위에 그리고 버튼보다 먼저 잡는다 (다시 옮길 수 있게).
		//     기본 자리의 검색칸과도 겹치지만, 검색칸보다 위에 있는 FPS 가 잡힌다.
		context.runOnClient(minecraft -> {
			Modules.FPS.setEnabled(true);
			Modules.FPS.setPosition(minecraft, settings[0] + 10, settings[1] + 3, Game.screen().width, Game.screen().height);
		});
		int[] onButton = position(context, Modules.FPS);
		check(context.computeOnClient(minecraft -> onButton[0] >= settings[0] && onButton[0] + Modules.FPS.width(minecraft) <= settings[0] + settings[2]
			&& onButton[1] >= settings[1] && onButton[1] + Modules.FPS.height(minecraft) <= settings[1] + settings[3]),
			"FPS 를 [설정] 버튼 위에 다 올려놓지 못했습니다 (이 검사의 전제): FPS " + Arrays.toString(onButton) + ", [설정] " + Arrays.toString(settings));
		context.takeScreenshot("hud-edit-element-over-button");
		dragAt(context, onButton[0] + 3, onButton[1] + 3, 0, 60);
		check(context.computeOnClient(minecraft -> Game.screen() instanceof HudEditScreen), "버튼 위에 올려 둔 FPS 를 눌렀는데 [설정] 버튼이 눌렸습니다");
		// FPS 숫자의 자릿수가 바뀌면 상자 폭이 바뀌어 가로 자리가 1~2픽셀 움직일 수 있다. 끈 쪽(세로)은 정확히 본다.
		int[] dropped = position(context, Modules.FPS);
		check(Math.abs(dropped[0] - onButton[0]) <= 3 && dropped[1] == onButton[1] + 60, "버튼 위에 올려 둔 FPS 를 끌었는데 옮겨지지 않았습니다: "
			+ Arrays.toString(onButton) + " → " + Arrays.toString(dropped));
		context.runOnClient(minecraft -> {
			Modules.FPS.resetPosition();
			Modules.FPS.setEnabled(false);
		});
		context.setScreen(() -> null);
		context.waitFor(minecraft -> Game.screen() == null);
		input.resizeWindow(window[0], window[1]);
		context.waitTicks(2);
		check(context.computeOnClient(minecraft -> minecraft.getWindow().getWidth() == window[0] && minecraft.getWindow().getHeight() == window[1]),
			"창 크기를 되돌리지 못했습니다");

		context.runOnClient(minecraft -> {
			for (HudElement element : Modules.HUD) {
				element.setEnabled(defaultHudEnabled(element));
			}

			ConfigManager.save();
		});
	}

	/** (왼쪽, 위) 에 놓인 채팅 검색칸이 상자 [왼쪽, 위, 폭, 높이] 와 겹치는지. */
	static boolean barOverlaps(int[] bar, int[] box) {
		return bar[0] < box[0] + box[2] && bar[0] + ChatSearchBar.WIDTH > box[0] && bar[1] < box[1] + box[3] && bar[1] + ChatSearchBar.HEIGHT > box[1];
	}

	/** 채팅 애니메이션: 새 줄이 들어오면 채팅창이 한 줄 아래에서 올라오고, 잠시 뒤 제자리다. */
	static void testChatAnimation(ClientGameTestContext context) {
		check(ChatAnimationModule.offsetAt(0, 9.0) == 9.0F && ChatAnimationModule.offsetAt(ChatAnimationModule.DURATION_MS, 9.0) == 0.0F
			&& ChatAnimationModule.offsetAt(ChatAnimationModule.DURATION_MS / 2, 9.0) > 0.0F, "채팅 애니메이션 거리 계산이 다릅니다");
		float start = context.computeOnClient(minecraft -> {
			Modules.CHAT_ANIMATION.setEnabled(true);
			Game.chatMessage(Component.literal("채팅 애니메이션 테스트"));
			return Modules.CHAT_ANIMATION.offset(9.0);
		});
		check(start > 0.0F, "새 채팅이 들어왔는데 애니메이션이 시작되지 않았습니다");
		context.waitTicks(10);
		float end = context.computeOnClient(minecraft -> Modules.CHAT_ANIMATION.offset(9.0));
		check(end == 0.0F, "채팅 애니메이션이 끝나지 않았습니다: " + end);
		// 채팅을 위로 올려 보는 중에는 새 채팅이 와도 밀어 올리지 않는다 (흔들리지 않게).
		context.setScreen(() -> chatScreen(""));
		context.runOnClient(minecraft -> {
			for (int i = 0; i < 40; i++) {
				Game.chatMessage(Component.literal("채팅 줄 " + i));
			}
		});
		context.waitTicks(10);
		float scrolled = context.computeOnClient(minecraft -> {
			Game.chat().scrollChat(5);
			Game.chatMessage(Component.literal("올려 보는 중에 온 채팅"));
			return Modules.CHAT_ANIMATION.offset(9.0);
		});
		check(scrolled == 0.0F, "채팅을 올려 보는 중인데 새 채팅에 채팅창이 움직였습니다: " + scrolled);
		context.setScreen(() -> null);
		context.runOnClient(minecraft -> {
			Modules.CHAT_ANIMATION.setEnabled(false);
			Game.chat().clearMessages(false);
		});
	}

	/** 월드에서 나가기 직전에 채팅 한 줄과 보낸 채팅 기록 한 줄을 남긴다. 나간 뒤에 testChatKeptAfterLeaving 이 확인한다. */
	static void prepareChatKeptAfterLeaving(ClientGameTestContext context) {
		check(Modules.INFINITE_CHAT.isEnabled(), "무한 채팅이 켜져 있어야 합니다");
		context.runOnClient(minecraft -> {
			Game.chatMessage(Component.literal("나가기 전의 채팅"));
			Game.chat().addRecentChat("나가기 전에 보낸 채팅");
		});
	}

	/** 무한 채팅: 월드(서버)에서 나가도 채팅과 보낸 채팅 기록이 지워지지 않고, 맨 아래에 구분선이 붙는다. */
	static void testChatKeptAfterLeaving(ClientGameTestContext context) {
		List<String> messages = chatMessages(context);
		check(messages.size() >= 2, "나간 뒤 채팅이 지워졌습니다: " + messages);
		String separator = context.computeOnClient(minecraft -> Component.translatable("cafeteria.chat.disconnected").getString());
		check(messages.get(0).contains(separator), "나간 자리에 구분선이 없습니다: " + messages.get(0));
		check(messages.get(1).endsWith("나가기 전의 채팅"), "나가기 전의 채팅이 남지 않았습니다: " + messages);
		List<String> sent = context.computeOnClient(minecraft -> List.copyOf(Game.chat().getRecentChat()));
		check(!sent.isEmpty() && sent.get(sent.size() - 1).equals("나가기 전에 보낸 채팅"), "보낸 채팅 기록이 지워졌습니다: " + sent);
		context.runOnClient(minecraft -> Game.chat().clearMessages(false));
	}

	/**
	 * HUD 는 채팅보다 앞에 그려져야 한다: 채팅 글자로 꽉 찬 자리에 HUD 를 올려놓고,
	 * HUD 글자색이 그대로 보이는지, 채팅의 흰 글자가 HUD 위로 비치지 않는지 픽셀로 확인한다.
	 */
	static void testHudAboveChat(ClientGameTestContext context) {
		context.runOnClient(minecraft -> {
			Game.chat().clearMessages(false);

			// 흰색 꽉 찬 글자로 채팅창을 덮는다.
			for (int i = 0; i < 8; i++) {
				Game.chatMessage(Component.literal("\u2588".repeat(30)));
			}

			int width = minecraft.getWindow().getGuiScaledWidth();
			int height = minecraft.getWindow().getGuiScaledHeight();
			Modules.FPS.textColor.set(0xFF55FF55);
			Modules.FPS.shadow.set(false);
			Modules.FPS.setPosition(minecraft, 60, height - 80, width, height);
		});
		context.waitTicks(3);
		// FPS 상자의 폭은 글자의 자릿수를 따라 바뀌고, 위치는 (화면 − 폭)에 대한 비율이라 폭이 바뀌면 x 도 옮겨 간다.
		// FPS 는 틱에서만 바뀌므로 잴 자리는 스크린샷 바로 앞에서 틱 없이 잰다 (스크린샷도 틱 없이 한 프레임을 그린다. 26.3 은 그린 뒤 픽셀을 받는 동안 틱이 지나가지만
		// 그 프레임은 이미 그렸다). 끝의 값은 그때의 FPS (로그용).
		int[] area = context.computeOnClient(minecraft -> {
			int width = minecraft.getWindow().getGuiScaledWidth();
			int height = minecraft.getWindow().getGuiScaledHeight();
			int scale = (int) minecraft.getWindow().getGuiScale();
			return new int[] {
				Modules.FPS.x(minecraft, width) * scale, Modules.FPS.y(minecraft, height) * scale,
				Modules.FPS.width(minecraft) * scale, Modules.FPS.height(minecraft) * scale, minecraft.getFps()
			};
		});
		BufferedImage image = readImage(context.takeScreenshot("hud-above-chat"));
		int hudText = 0;
		int chatWhite = 0;

		for (int y = area[1]; y < area[1] + area[3]; y++) {
			for (int x = area[0]; x < area[0] + area[2]; x++) {
				int rgb = image.getRGB(x, y);
				int red = rgb >> 16 & 0xFF;
				int green = rgb >> 8 & 0xFF;
				int blue = rgb & 0xFF;

				// HUD 글자색(연두색)에 가까운 픽셀. 글꼴 가장자리는 배경과 섞여서 정확히 같은 색은 아니다.
				if (green > 170 && red < 150 && blue < 150) {
					hudText++;
				} else if (red > 235 && green > 235 && blue > 235) {
					chatWhite++;
				}
			}
		}

		// 채팅 글자가 실제로 그 자리를 덮고 있었는지도 확인한다 (HUD 바로 왼쪽은 흰 글자가 그대로 보여야 한다).
		int besideHud = 0;

		for (int y = area[1]; y < area[1] + area[3]; y++) {
			for (int x = area[0] - 40; x < area[0] - 4; x++) {
				int rgb = image.getRGB(x, y);

				if ((rgb >> 16 & 0xFF) > 235 && (rgb >> 8 & 0xFF) > 235 && (rgb & 0xFF) > 235) {
					besideHud++;
				}
			}
		}

		context.runOnClient(minecraft -> {
			Modules.FPS.textColor.reset();
			Modules.FPS.shadow.reset();
			Modules.FPS.resetPosition();
			Game.chat().clearMessages(false);
		});
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 채팅 위의 HUD — HUD 글자 {}픽셀, HUD 위로 비친 채팅 {}픽셀, HUD 옆 채팅 {}픽셀 (잴 때 {} FPS)", hudText, chatWhite, besideHud, area[4]);
		check(besideHud > 200, "채팅 글자가 HUD 자리 주변을 덮지 않아서 비교할 수 없습니다: " + besideHud);
		check(hudText > 40, "HUD 글자가 채팅에 가려졌습니다: " + hudText + "픽셀");
		check(chatWhite == 0, "채팅 글자가 HUD 위에 그려졌습니다: " + chatWhite + "픽셀");
	}

	/** 채팅창을 비우고 표시 색(aqua) 꽉 찬 글자 한 메시지를 넣는다. 채팅은 10초 뒤에 흐려지므로 잴 때마다 새로 넣는다. */
	static void showChatMarker(ClientGameTestContext context, int characters) {
		context.runOnClient(minecraft -> {
			Game.chat().clearMessages(false);
			Game.chatMessage(Component.literal("█".repeat(characters)).withStyle(style -> style
				.withColor(net.minecraft.ChatFormatting.AQUA)
				.withClickEvent(suggestCommand("/cafeteria-test"))));
		});
		context.waitTicks(3);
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

	/** 서버 명령어로 보낸 줄에 10틱이 지나도 멘션 알림이 울리지 않는지 본다. 줄이 오지 않아서 조용했던 것이 아닌지는 채팅창에 올라온 닉네임으로 확인한다. */
	static void expectQuietLine(ClientGameTestContext context, TestServerContext server, String command, String name, String message) {
		int before = Modules.MENTION.dings();
		context.runOnClient(minecraft -> Game.chat().clearMessages(false));
		server.runCommand(command);
		context.waitTicks(10);
		check(linesNaming(context, name) == 1, message + " (서버 줄이 10틱 안에 오지 않아서 검사할 수 없습니다): " + chatMessages(context));
		check(Modules.MENTION.dings() == before, message + ": 울린 횟수 " + before + " → " + Modules.MENTION.dings());
	}

	/** 채팅창에 올라온 줄 가운데 그 닉네임이 든 줄의 수. */
	static long linesNaming(ClientGameTestContext context, String name) {
		return chatMessages(context).stream().filter(line -> line.contains(name)).count();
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
