package io.github.lhj080902.cafeteria.test;

import com.mojang.authlib.GameProfile;
import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.config.ConfigManager;
import io.github.lhj080902.cafeteria.gui.ChatSearchBar;
import io.github.lhj080902.cafeteria.module.KoreanChatModule;
import io.github.lhj080902.cafeteria.gui.HudEditScreen;
import io.github.lhj080902.cafeteria.gui.ModuleSettingsScreen;
import io.github.lhj080902.cafeteria.hud.HudElement;
import io.github.lhj080902.cafeteria.module.MentionModule;
import io.github.lhj080902.cafeteria.module.ModuleAction;
import com.mojang.blaze3d.platform.InputConstants;
import io.github.lhj080902.cafeteria.util.ImeControl;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.util.Util;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MessageSignature;
import net.minecraft.network.chat.Style;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.ChatVisiblity;
import org.lwjgl.sdl.SDLScancode;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static io.github.lhj080902.cafeteria.test.ChatTests.*;
import static io.github.lhj080902.cafeteria.test.Checks.*;
import static io.github.lhj080902.cafeteria.test.HudTests.*;
import static io.github.lhj080902.cafeteria.test.Inputs.*;
import static io.github.lhj080902.cafeteria.test.PairHelpers.*;
import static io.github.lhj080902.cafeteria.test.ScreenTests.*;
import static io.github.lhj080902.cafeteria.test.TreeHelpers.*;

/**
 * 26.3 과 26.4 가 함께 쓰는 게임 테스트: 채팅, 채팅 검색, 한글 입력, 멘션 알림.
 * 네 판이 같은 것은 shared 의 ChatTests 에, 1.x 는 shared-1x 의 같은 이름 클래스에 있다.
 * 판마다 있는 CafeteriaClientGameTest.runTest 가 그 판의 차례대로 부른다.
 */
final class PairChatTests {
	private PairChatTests() {
	}

	/** 한글 채팅: 채팅창에서 한/영 키로 바꾸고 영문 자판으로 치면 한글이 들어간다. 지우기는 조합 중인 글자를 한 단계씩 되돌린다. */
	static void testKoreanChat(ClientGameTestContext context, TestInput input) {
		check(Modules.KOREAN_CHAT.isEnabled() && !Modules.KOREAN_CHAT.isKorean(), "한글 채팅은 켜져 있고 영문에서 시작해야 합니다");
		context.setScreen(() -> new ChatScreen("", false));
		input.pressKey(InputConstants.KEY_RALT);
		check(Modules.KOREAN_CHAT.isKorean(), "오른쪽 Alt 로 한글로 바뀌지 않았습니다");
		input.typeChars("dkssudgktpdy");
		check(chatInput(context).equals("안녕하세요"), "한글로 친 채팅이 다릅니다: " + chatInput(context));
		input.pressKey(InputConstants.KEY_BACKSPACE);
		check(chatInput(context).equals("안녕하세ㅇ"), "지우기가 조합 중인 글자를 되돌리지 않았습니다: " + chatInput(context));
		input.typeChars(" 1");
		context.takeScreenshot("korean-chat");

		// 실제 키보드처럼 글자마다 "키 눌림" 다음 "글자 입력"이 와도 조합된다 (키 눌림이 조합을 끊으면 ㅇㅏㄴ 처럼 낱자로 나온다).
		context.runOnClient(minecraft -> {
			for (var child : minecraft.gui.screen().children()) {
				if (child instanceof net.minecraft.client.gui.components.EditBox box) {
					box.setValue("");
				}
			}
		});

		for (char key : "dkssud".toCharArray()) {
			input.pressKey(InputConstants.KEY_A + (key - 'a'));
			input.typeChar(key);
		}

		check(chatInput(context).equals("안녕"), "키 눌림과 글자 입력이 함께 오면 조합이 끊깁니다: " + chatInput(context));
		// 26.3 의 쌍자음은 글자의 대소문자로 정한다 (Caps Lock 이 켜져 있으면 반대로). SDL 은 한 프레임에 쌓인 키를 모두 처리한 뒤에 이벤트를 넘기므로
		// 그 순간의 Shift 상태는 글자를 친 때와 다를 수 있다. 대문자는 쌍자음, Shift 를 누른 채 소문자가 와도 예사소리.
		// TestInput 은 Caps Lock 을 켤 수 없어서(SDL 키 상태) Caps Lock 이 꺼진 경우만 본다.
		input.typeChars(" Rk");
		input.holdShift();
		input.typeChars("r");
		input.releaseShift();
		input.typeChars("k");
		check(chatInput(context).equals("안녕 까가"), "쌍자음이 글자의 대소문자가 아니라 지금의 Shift 상태로 정해집니다: " + chatInput(context));
		context.runOnClient(minecraft -> {
			for (var child : minecraft.gui.screen().children()) {
				if (child instanceof net.minecraft.client.gui.components.EditBox box) {
					box.setValue("안녕");
				}
			}
		});
		// 한/영 키(SDL 이 LANG1 로 보내는 경우)로도 바뀐다.
		input.pressKey(SDLScancode.SDL_SCANCODE_LANG1);
		check(!Modules.KOREAN_CHAT.isKorean(), "한/영 키(LANG1)로 영문으로 바뀌지 않았습니다");
		input.pressKey(SDLScancode.SDL_SCANCODE_LANG1);
		check(Modules.KOREAN_CHAT.isKorean(), "한/영 키(LANG1)로 한글로 바뀌지 않았습니다");
		context.runOnClient(minecraft -> {
			for (var child : minecraft.gui.screen().children()) {
				if (child instanceof net.minecraft.client.gui.components.EditBox box) {
					box.setValue("안녕하세ㅇ 1");
				}
			}
		});
		input.pressKey(InputConstants.KEY_RALT);
		check(!Modules.KOREAN_CHAT.isKorean(), "오른쪽 Alt 로 영문으로 바뀌지 않았습니다");
		input.typeChars("ab");
		check(chatInput(context).equals("안녕하세ㅇ 1ab"), "영문으로 바꾼 뒤의 채팅이 다릅니다: " + chatInput(context));
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);

		// 채팅창이 닫혀 있어도(게임 중) 한/영 키가 먹는다. 한글 상태여도 움직임 키는 그대로 먹는다.
		input.pressKey(InputConstants.KEY_RALT);
		check(Modules.KOREAN_CHAT.isKorean(), "게임 중에 오른쪽 Alt 로 한글로 바뀌지 않았습니다");
		input.holdKey(options -> options.keyUp);
		context.waitTicks(2);
		boolean moving = context.computeOnClient(minecraft -> minecraft.options.keyUp.isDown());
		input.releaseKey(options -> options.keyUp);
		check(moving, "한글 상태에서 앞으로 가기 키가 먹지 않았습니다");
		input.pressKey(InputConstants.KEY_RALT);
		check(!Modules.KOREAN_CHAT.isKorean(), "게임 중에 오른쪽 Alt 로 영문으로 바뀌지 않았습니다");
	}

	/**
	 * 한/영 전환 키: 채팅에서 오른쪽 Alt 를 누르면 한글 채팅이 바뀌고, 한/영 키(SDL LANG1)를 누르면 다시 바뀐다.
	 * (Windows 의 한/영 키가 보내는 0xE072 를 LANG1 로 바꾸는 곳(SDLEventHandlerMixin)은 TestInput 으로 낼 수 없어서 여기서 보지 않는다.)
	 */
	static void testHangulToggleKeys(ClientGameTestContext context, TestInput input) {
		context.setScreen(() -> new ChatScreen("", false));
		context.waitTicks(2);
		boolean before = context.computeOnClient(minecraft -> Modules.KOREAN_CHAT.isKorean());
		input.pressKey(InputConstants.KEY_RALT);
		boolean afterAlt = context.computeOnClient(minecraft -> Modules.KOREAN_CHAT.isKorean());
		input.pressKey(SDLScancode.SDL_SCANCODE_LANG1);
		boolean afterLang = context.computeOnClient(minecraft -> Modules.KOREAN_CHAT.isKorean());
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		context.runOnClient(minecraft -> Modules.KOREAN_CHAT.setKorean(before));
		check(afterAlt != before, "채팅에서 오른쪽 Alt 를 눌렀는데 한글 채팅이 바뀌지 않았습니다: " + before + " → " + afterAlt);
		check(afterLang == before, "채팅에서 한/영 키(LANG1)를 눌렀는데 한글 채팅이 다시 바뀌지 않았습니다: " + afterAlt + " → " + afterLang);
	}

	/**
	 * 한글 채팅의 입력기 다시 걸기: 채팅을 열어 입력칸에 초점이 가면 26.3 은 TextInputManager.startTextInput 으로 글자 입력을 시작하면서
	 * 윈도우 입력기를 다시 붙인다. 그 직후에 Cafeteria 가 원하는 입력기 상태를 다시 거는 곳(TextInputManagerMixin)이 불려야 한다.
	 * 입력기를 실제로 켜고 끄는 것은 Windows 에서만 일어나서, 여기서는 다시 걸기를 요청한 횟수가 늘었는지만 본다.
	 */
	static void testImeHookOnTextInput(ClientGameTestContext context) {
		int before = context.computeOnClient(minecraft -> ImeControl.reapplyRequests());
		context.setScreen(() -> new ChatScreen("", false));
		context.waitTicks(2);
		int after = context.computeOnClient(minecraft -> ImeControl.reapplyRequests());
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		check(after > before, "채팅을 열어 글자 입력이 시작됐는데 입력기 다시 걸기가 불리지 않았습니다: " + before + " → " + after);
	}

	/**
	 * 한글 채팅 + Xaero's Minimap: 웨이포인트 추가 화면의 이름칸에 한글로 친 이름이 웨이포인트에 그대로 들어간다.
	 * Xaero 는 키 한 번에 입력칸 변경 알림을 첫 번째 것만 받아 저장할 이름을 고친다 (GuiAddWaypoint.postType).
	 * Xaero 의 클래스는 난독화되지 않아 이름으로 찾는다.
	 */
	static void testKoreanXaeroWaypoint(ClientGameTestContext context, TestInput input) {
		KeyMapping key = context.computeOnClient(minecraft -> Arrays.stream(minecraft.options.keyMappings).filter(mapping -> mapping.getName().equals("gui.xaero_new_waypoint")).findFirst().orElse(null));
		check(key != null, "Xaero 의 웨이포인트 추가 키를 찾지 못했습니다");
		input.pressKey(options -> key);
		context.waitFor(minecraft -> minecraft.gui.screen() != null && minecraft.gui.screen().getClass().getName().equals("xaero.common.gui.GuiAddWaypoint"), 100);
		check(!context.computeOnClient(minecraft -> KoreanChatModule.usesWindowsIme(minecraft.gui.screen())), "Xaero 웨이포인트 이름칸(EditBox)에 쓰는 중인데 윈도우 입력기에 맡기려 합니다");
		Modules.KOREAN_CHAT.setKorean(true);
		// 이름칸을 비운다 (Ctrl+A, 지우기). Xaero 의 키 처리를 거치므로 저장될 이름도 함께 비워진다.
		input.holdControl();
		pressKeyWithModifiers(context, InputConstants.KEY_A);
		input.releaseControl();
		input.pressKey(InputConstants.KEY_BACKSPACE);
		input.typeChars("gksrmf");
		String[] names = context.computeOnClient(minecraft -> {
			try {
				Object screen = minecraft.gui.screen();
				java.lang.reflect.Field field = screen.getClass().getDeclaredField("nameTextField");
				field.setAccessible(true);
				java.lang.reflect.Method current = screen.getClass().getDeclaredMethod("getCurrent");
				current.setAccessible(true);
				Object form = current.invoke(screen);
				java.lang.reflect.Field name = form.getClass().getDeclaredField("name");
				name.setAccessible(true);
				return new String[] {((net.minecraft.client.gui.components.EditBox) field.get(screen)).getValue(), (String) name.get(form)};
			} catch (ReflectiveOperationException e) {
				throw new AssertionError("Xaero 웨이포인트 화면의 이름을 읽지 못했습니다", e);
			}
		});
		context.takeScreenshot("korean-xaero-waypoint");
		check(names[0].equals("한글"), "Xaero 웨이포인트 이름칸에 한글이 들어가지 않았습니다: " + names[0]);
		check(names[1].equals("한글"), "Xaero 웨이포인트에 저장될 이름이 이름칸과 다릅니다: 이름칸 " + names[0] + ", 저장될 이름 " + names[1]);
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		Modules.KOREAN_CHAT.setKorean(false);
	}

	/**
	 * 채팅 복사: 채팅창에서 메시지를 Ctrl+좌클릭하면 그 메시지 하나(줄바꿈된 줄 전부)의 글자가 시간 없이 클립보드에 들어간다.
	 * 서버가 아이콘으로 쓰는 개인 영역 글자(U+E000~U+F8FF)와 보이지 않는 글자(U+200B 등)는 빼고 넣는다.
	 * Ctrl 없이 누르거나 모듈이 꺼져 있으면 복사하지 않는다.
	 */
	static void testChatCopy(ClientGameTestContext context, TestInput input) {
		check(Modules.CHAT_COPY.isEnabled() && Modules.CHAT_TIME.isEnabled(), "채팅 복사와 채팅 시간은 기본으로 켜져 있어야 합니다");
		String longMessage = "<Steve> " + "줄이 넘어가는 긴 채팅 복사 검사".repeat(8);
		context.runOnClient(minecraft -> {
			minecraft.gui.hud.getChat().clearMessages(false);
			minecraft.gui.hud.getChat().addClientSystemMessage(Component.literal("<Alex> 위의 메시지"));
			minecraft.gui.hud.getChat().addClientSystemMessage(Component.literal(longMessage));
			minecraft.gui.hud.getChat().addClientSystemMessage(Component.literal(" Imtlol: <​ 안녕"));
			minecraft.keyboardHandler.setClipboard("복사 전");
		});
		context.setScreen(() -> new ChatScreen("", false));
		context.runOnClient(minecraft -> minecraft.gui.hud.getChat().resetChatScroll());
		context.waitTicks(2);
		// 줄 번호는 아래에서부터 0: 0 은 아이콘 메시지, 1 ~ longLines 는 긴 메시지(1 이 마지막 줄), longLines + 1 은 맨 위 메시지.
		int longLines = context.computeOnClient(minecraft -> chatLineCount(minecraft)) - 2;
		check(longLines >= 2, "긴 메시지가 줄바꿈되지 않아 검사할 수 없습니다: " + longLines + "줄");
		clickChatLine(context, input, longLines, false);
		check(clipboard(context).equals("복사 전"), "Ctrl 없이 눌렀는데 복사됐습니다: " + clipboard(context));
		clickChatLine(context, input, longLines, true);
		check(clipboard(context).equals(longMessage), "긴 메시지의 첫 줄을 Ctrl+클릭했는데 메시지 전체가 시간 없이 복사되지 않았습니다: " + clipboard(context));
		context.takeScreenshot("chat-copy");
		context.runOnClient(minecraft -> minecraft.keyboardHandler.setClipboard("복사 전"));
		clickChatLine(context, input, 1, true);
		check(clipboard(context).equals(longMessage), "긴 메시지의 마지막 줄을 Ctrl+클릭했는데 메시지 전체가 복사되지 않았습니다: " + clipboard(context));
		clickChatLine(context, input, 0, true);
		check(clipboard(context).equals("Imtlol: < 안녕"), "아이콘 글자와 보이지 않는 글자를 빼고 복사하지 않았습니다: " + clipboard(context));
		clickChatLine(context, input, longLines + 1, true);
		check(clipboard(context).equals("<Alex> 위의 메시지"), "맨 위 메시지를 Ctrl+클릭했는데 다른 글자가 복사됐습니다: " + clipboard(context));
		context.runOnClient(minecraft -> {
			Modules.CHAT_COPY.setEnabled(false);
			minecraft.keyboardHandler.setClipboard("복사 전");
		});
		clickChatLine(context, input, 0, true);
		check(clipboard(context).equals("복사 전"), "채팅 복사를 껐는데 복사됐습니다: " + clipboard(context));
		context.runOnClient(minecraft -> Modules.CHAT_COPY.setEnabled(true));
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		context.runOnClient(minecraft -> minecraft.gui.hud.getChat().clearMessages(false));
	}

	/** 열린 채팅창에서 아래에서부터 line 번째 줄(줄바꿈된 줄 단위)의 왼쪽을 누른다. control 이면 Ctrl 을 누른 채로. */
	static void clickChatLine(ClientGameTestContext context, TestInput input, int line, boolean control) {
		if (control) {
			input.holdControl();
		}

		context.runOnClient(minecraft -> {
			double scale = chatScale(minecraft);
			int lineHeight = (int) (9.0 * (minecraft.options.chatLineSpacing().get() + 1.0));
			double y = minecraft.getWindow().getGuiScaledHeight() - 40.0 - (line + 0.5) * scale * lineHeight;
			minecraft.gui.screen().mouseClicked(mouse(20.0 * scale, y, InputConstants.MOUSE_BUTTON_LEFT, heldModifiers(minecraft)), false);
		});

		if (control) {
			input.releaseControl();
		}
	}

	/** 채팅창에 보이는 줄(줄바꿈된 줄 단위)의 수. */
	static int chatLineCount(Minecraft minecraft) {
		try {
			for (Field field : ChatComponent.class.getDeclaredFields()) {
				if (!List.class.isAssignableFrom(field.getType())) {
					continue;
				}

				field.setAccessible(true);
				List<?> list = (List<?>) field.get(minecraft.gui.hud.getChat());

				if (!list.isEmpty() && list.get(0) instanceof GuiMessage.Line) {
					return list.size();
				}
			}
		} catch (IllegalAccessException e) {
			throw new AssertionError("채팅 줄을 읽을 수 없습니다", e);
		}

		throw new AssertionError("채팅 줄 목록을 찾지 못했습니다");
	}

	/**
	 * 채팅 검색: 채팅 검색 키(기본 Y)로 채팅을 열면 초점이 검색칸에 있고, 채팅창은 검색어와 맞는 메시지만 보여 준다 (맞는 부분은 노란색 밑줄).
	 * 검색 기록은 이번 실행 동안 채팅창에 들어온 메시지라서, 바닐라 채팅 기록에서 밀려나거나 채팅을 비워 사라진 메시지도 찾는다.
	 * 검색칸에 초점이 있으면 Enter·↑·↓·Tab 은 막는다. 채팅을 닫으면 검색이 풀리고, 손잡이로 옮긴 검색칸 자리는 저장된다.
	 */
	static void testChatSearch(ClientGameTestContext context, TestInput input) {
		check(Modules.CHAT_SEARCH.isEnabled(), "채팅 검색은 기본으로 켜져 있어야 합니다");
		check(CafeteriaClient.chatSearchKey.getDefaultKey().getValue() == InputConstants.KEY_Y
			&& KeyMappingHelper.getBoundKeyOf(CafeteriaClient.chatSearchKey).getValue() == InputConstants.KEY_Y, "채팅 검색 키의 기본은 Y 여야 합니다");

		// 같은 키를 쓰는 다른 키 설정이 있으면 그 화면도 같이 열릴 수 있다 (Xaero's Minimap 의 미니맵 설정 키도 기본이 Y). 이 검사 동안에는 비워 둔다.
		Map<KeyMapping, InputConstants.Key> conflicts = context.computeOnClient(minecraft -> {
			Map<KeyMapping, InputConstants.Key> found = new java.util.HashMap<>();

			for (KeyMapping other : minecraft.options.keyMappings) {
				if (other != CafeteriaClient.chatSearchKey && !other.isUnbound() && other.same(CafeteriaClient.chatSearchKey)) {
					CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 키 겹침 {} ↔ {} (채팅 검색 검사 동안 비움)", CafeteriaClient.chatSearchKey.getName(), other.getName());
					found.put(other, KeyMappingHelper.getBoundKeyOf(other));
					other.setKey(InputConstants.UNKNOWN);
				}
			}

			KeyMapping.resetMapping();
			return found;
		});

		// 무한 채팅을 끄면 채팅 기록은 바닐라처럼 100개만 남아 맨 처음 메시지가 밀려나고, 나머지도 채팅창을 비우면 사라진다. 검색 기록에는 모두 남는다.
		// 서명된 메시지(체리)는 아래에서 서버가 지운 것처럼 지운다. 채팅창을 비워 바닐라 채팅 기록에 없는 메시지라도 검색 기록에서는 빠져야 한다.
		byte[] signatureBytes = new byte[256];
		Arrays.fill(signatureBytes, (byte) 7);
		MessageSignature signature = new MessageSignature(signatureBytes);
		int[] prepared = context.computeOnClient(minecraft -> {
			ChatComponent chat = minecraft.gui.hud.getChat();
			Modules.INFINITE_CHAT.setEnabled(false);
			chat.clearMessages(false);
			chat.addClientSystemMessage(Component.literal("<Alex> 사과 먹자"));

			for (int i = 1; i <= 150; i++) {
				chat.addClientSystemMessage(Component.literal("채팅 검색 채움 " + i));
			}

			chat.addClientSystemMessage(Component.literal("<Steve> 바나나"));
			chat.addClientSystemMessage(Component.literal("<Alex> 사과 또 APPLE"));
			chat.addPlayerMessage(Component.literal("<Alex> 체리 지울 것"), signature, GuiMessageTag.system());
			boolean pushedOut = readChat(minecraft).stream().noneMatch(message -> message.endsWith("사과 먹자"));
			chat.clearMessages(false);
			// 검색 전부터 채팅창에 있던 줄. 검색을 풀면 이 줄 객체가 그대로 돌아와야 한다 (채팅 기록 전체를 다시 줄바꿈하지 않는다).
			chat.addClientSystemMessage(Component.literal("<Steve> 안녕"));
			chat.addClientSystemMessage(Component.literal("<Alex> 반가워"));
			// 보낸 채팅 기록: 채팅을 열 때 기록 수를 세어 두므로(↑ 로 넘기는 시작점) 열기 전에 넣는다.
			chat.addRecentChat("채팅 검색 중의 보낸 기록");
			return new int[] {pushedOut ? 1 : 0, chat.getRecentChat().size()};
		});
		check(prepared[0] == 1, "무한 채팅을 껐는데 맨 처음 메시지가 채팅 기록(100개)에서 밀려나지 않았습니다");

		// 게임 중에 채팅 검색 키를 누르면 채팅이 열리고 초점은 검색칸에 있다. 친 글자는 검색칸에만 들어가고, 채팅창은 검색어와 맞는 메시지만 보여 준다.
		input.pressKey(CafeteriaClient.chatSearchKey);
		context.waitForScreen(ChatScreen.class);
		check(context.computeOnClient(minecraft -> minecraft.gui.screen().getFocused() instanceof ChatSearchBar), "채팅 검색 키로 연 채팅에서 초점이 검색칸에 있지 않습니다");
		// 검색칸은 바닐라 위젯(채팅 입력칸) 뒤에 붙는다. 앞에 붙으면 첫 입력칸을 채팅 입력칸으로 보는 다른 모드와 검사가 검색칸을 집는다.
		check(context.computeOnClient(minecraft -> {
			List<? extends net.minecraft.client.gui.components.events.GuiEventListener> children = minecraft.gui.screen().children();
			int chatBox = children.indexOf(chatInputBox(minecraft));
			return chatBox >= 0 && chatBox < children.indexOf(searchBar(minecraft));
		}), "검색칸이 채팅 입력칸보다 앞에 붙었습니다 (바닐라 위젯 순서가 바뀌었습니다)");
		List<GuiMessage.Line> beforeSearch = chatLineObjects(context);
		check(beforeSearch.size() == 2, "검색 전 채팅 줄이 다릅니다: " + chatLineTexts(context));
		input.typeChars("사과");
		String typed = context.computeOnClient(minecraft -> searchBar(minecraft).getValue());
		check(typed.equals("사과") && chatInput(context).isEmpty(), "검색칸에 친 글자가 다른 곳에 들어갔습니다: 검색칸 '" + typed + "', 채팅 입력칸 '" + chatInput(context) + "'");
		waitForSearch(context);
		List<String> lines = chatLineTexts(context);
		check(lines.size() == 2 && lines.stream().allMatch(line -> line.contains("사과")), "'사과'로 걸러 보인 채팅이 다릅니다 (채팅창에서 사라진 메시지까지 2개): " + lines);
		check(Modules.CHAT_SEARCH.matchCount() == 2 && searchCount(context).equals(countLabel(context, 2)), "검색칸의 개수 글자가 다릅니다: " + searchCount(context));

		// 검색칸에 초점이 있으면 Enter·↑·↓·Tab 은 막는다: 채팅 입력칸에 쓰던 글이 보내지거나 바뀌지 않고, 채팅이 닫히지 않고, 초점도 그대로다.
		String draft = "보내면 안 되는 글";
		context.runOnClient(minecraft -> chatInputBox(minecraft).setValue(draft));
		check(chatInput(context).equals(draft) && context.computeOnClient(minecraft -> minecraft.gui.screen().getFocused() instanceof ChatSearchBar),
			"채팅 입력칸에 글을 넣지 못했거나 초점이 검색칸에서 옮겨졌습니다: '" + chatInput(context) + "'");
		int recent = prepared[1];
		input.pressKey(InputConstants.KEY_RETURN);
		input.pressKey(InputConstants.KEY_NUMPADENTER);
		check(context.computeOnClient(minecraft -> minecraft.gui.screen() instanceof ChatScreen), "검색칸에서 Enter 를 누르니 채팅이 닫혔습니다");
		check(chatInput(context).equals(draft) && context.computeOnClient(minecraft -> minecraft.gui.hud.getChat().getRecentChat().size()) == recent,
			"검색칸에서 Enter 를 누르니 채팅 입력칸의 글이 보내졌습니다: 입력칸 '" + chatInput(context) + "'");
		input.pressKey(InputConstants.KEY_UP);
		check(chatInput(context).equals(draft), "검색칸에서 ↑ 를 누르니 보낸 채팅 기록이 입력칸에 들어왔습니다: " + chatInput(context));
		input.pressKey(InputConstants.KEY_DOWN);
		input.pressKey(InputConstants.KEY_TAB);
		check(context.computeOnClient(minecraft -> minecraft.gui.screen().getFocused() instanceof ChatSearchBar), "검색칸에서 ↓ 나 Tab 을 누르니 초점이 검색칸에서 옮겨졌습니다");
		context.runOnClient(minecraft -> chatInputBox(minecraft).setValue(""));

		// 검색칸에 초점이 있을 때 채팅 입력칸을 누르면 입력칸으로, 검색칸을 누르면 다시 검색칸으로 초점이 옮겨진다 (실제 마우스 입력으로).
		int screenHeight = context.computeOnClient(minecraft -> minecraft.getWindow().getGuiScaledHeight());
		clickWithMouse(context, input, 40, screenHeight - 6);
		check(context.computeOnClient(minecraft -> minecraft.gui.screen().getFocused() instanceof net.minecraft.client.gui.components.EditBox box && !(box instanceof ChatSearchBar)),
			"검색칸에 초점이 있을 때 채팅 입력칸을 눌렀는데 초점이 입력칸으로 옮겨지지 않았습니다");
		int[] field = context.computeOnClient(minecraft -> new int[] {searchBar(minecraft).getX() + 10, searchBar(minecraft).getY() + 4});
		clickWithMouse(context, input, field[0], field[1]);
		check(context.computeOnClient(minecraft -> minecraft.gui.screen().getFocused() instanceof ChatSearchBar), "검색칸을 눌렀는데 초점이 검색칸으로 오지 않았습니다");

		// 대소문자는 가리지 않는다.
		search(context, "apple");
		lines = chatLineTexts(context);
		check(lines.size() == 1 && lines.get(0).contains("APPLE"), "대소문자를 가리지 않고 찾지 않았습니다 (apple): " + lines);

		// 검색어를 바꿔 걸러 표시를 다시 만들 때는 채팅 애니메이션이 돌지 않는다 (새 채팅이 아니다).
		context.runOnClient(minecraft -> Modules.CHAT_ANIMATION.setEnabled(true));
		context.waitTicks(10);
		float slide = context.computeOnClient(minecraft -> {
			searchBar(minecraft).setValue("사과");
			Modules.CHAT_SEARCH.setQuery(minecraft.gui.hud.getChat(), "사과");
			return Modules.CHAT_ANIMATION.offset(9.0);
		});
		context.runOnClient(minecraft -> Modules.CHAT_ANIMATION.setEnabled(false));
		check(slide == 0.0F, "검색어를 바꿨는데 채팅 애니메이션이 돌았습니다: " + slide);

		// 검색 중에 온 채팅은 검색어와 맞을 때만 보인다.
		context.runOnClient(minecraft -> minecraft.gui.hud.getChat().addClientSystemMessage(Component.literal("<Steve> 포도")));
		lines = chatLineTexts(context);
		check(lines.size() == 2, "검색 중에 온, 검색어와 맞지 않는 채팅이 보였습니다: " + lines);
		context.runOnClient(minecraft -> minecraft.gui.hud.getChat().addClientSystemMessage(Component.literal("<Alex> 사과 하나 더")));
		lines = chatLineTexts(context);
		check(lines.size() == 3 && lines.get(0).contains("사과 하나 더") && searchCount(context).equals(countLabel(context, 3)), "검색 중에 온, 검색어와 맞는 채팅이 보이지 않았습니다: " + lines + " / " + searchCount(context));

		// 맞는 부분은 노란색 밑줄로 보인다: 채팅 자리에 노란 픽셀이 있고, 그중 한 가로줄은 "사과" 폭만큼 이어진다 (밑줄).
		context.waitTicks(2);
		Path shot = context.takeScreenshot("chat-search");
		int[] yellow = yellowPixels(readImage(shot), context.computeOnClient(minecraft -> chatLinesArea(minecraft, 3)));
		int underline = context.computeOnClient(minecraft -> (int) (minecraft.font.width("사과") * chatScale(minecraft) * minecraft.getWindow().getGuiScale() * 0.8));
		check(yellow[0] > 0 && yellow[1] >= underline, "검색어와 맞는 부분이 노란색 밑줄로 보이지 않습니다: 노란 픽셀 " + yellow[0] + ", 가장 긴 가로줄 " + yellow[1] + " (밑줄이면 " + underline + " 이상)");

		// 서버가 지운 메시지는 검색 결과에서도 빠진다. 채팅창을 비워 바닐라 채팅 기록에는 없는 메시지도 서명으로 찾아 뺀다.
		search(context, "체리");
		check(chatLineTexts(context).size() == 1 && searchCount(context).equals(countLabel(context, 1)), "서명된 메시지를 찾지 못했습니다: " + chatLineTexts(context));
		context.runOnClient(minecraft -> minecraft.gui.hud.getChat().deleteMessage(signature));
		String none = context.computeOnClient(minecraft -> Component.translatable("cafeteria.chat_search.none").getString());
		check(chatLineTexts(context).isEmpty() && searchCount(context).equals(none), "서버가 지운 메시지가 검색 결과에 남았습니다: " + chatLineTexts(context) + " / " + searchCount(context));
		search(context, "사과");
		check(chatLineTexts(context).size() == 3, "검색어를 다시 '사과'로 바꿨는데 결과가 다릅니다: " + chatLineTexts(context));

		// 기본 자리: 오른쪽 끝을 채팅창 배경의 오른쪽 끝에 맞추고, 채팅창이 가장 높을 때(초점 높이)의 위 끝 바로 위.
		// 둘 다 바닐라 render 의 계산이다. 배경은 배율을 곱한 좌표에서 오른쪽으로 4 옮겨, 줄 너비(채팅 배율을 곱하기 전의 폭 ÷ 글자 배율, 올림)보다 4 + 4 넓게 칠한다.
		// 이 검사의 화면(427x240)에서는 채팅창(폭 320)이 검색칸보다 넓고 화면 안에 있어서, 왼쪽 여백이나 화면 끝에 맞춰 자르지 않는다.
		int[] start = barPosition(context);
		double[] chatEdges = context.computeOnClient(minecraft -> {
			double scale = chatScale(minecraft);
			int lineHeight = (int) (9.0 * (minecraft.options.chatLineSpacing().get() + 1.0));
			int lineCount = ChatComponent.getHeight(minecraft.options.chatHeightFocused().get()) / lineHeight;
			int lineWidth = Mth.ceil(ChatComponent.getWidth(minecraft.options.chatWidth().get()) / minecraft.options.chatScale().get().floatValue());
			return new double[] {
				(Math.floor((minecraft.getWindow().getGuiScaledHeight() - 40) / scale) - lineCount * lineHeight) * scale,
				(4 + lineWidth + 4 + 4) * (float) scale
			};
		});
		double chatTop = chatEdges[0];
		int chatRight = (int) Math.floor(chatEdges[1]);
		check(start[0] + ChatSearchBar.WIDTH == chatRight && start[1] + ChatSearchBar.HEIGHT <= chatTop && start[1] + ChatSearchBar.HEIGHT >= chatTop - 3,
			"검색칸의 기본 자리가 채팅창 배경의 오른쪽 끝에 맞춘, 채팅창 위 끝 바로 위가 아닙니다: " + Arrays.toString(start) + " (채팅창 위 끝 " + chatTop + ", 오른쪽 끝 " + chatRight + ")");

		// 기본 배치에서 검색칸은 켜져 있는 HUD 요소와 겹치지 않는다 (FPS·CPS·핑은 기본으로 켜져 있고 왼쪽 위에 있다). 앞선 검사들이 HUD 를 기본 위치·크기·켜짐으로 되돌려 둔다.
		// 편집 화면처럼 비어 있는 요소(갑옷, 포션 등)도 예시 내용의 크기로 잰다. Xaero's Minimap 이 함께 있으면 HUD 기본 위치가 미니맵 아래로 내려간 배치로 본다 (CI 의 xaero 작업).
		check(Modules.FPS.isEnabled() && Modules.CPS.isEnabled() && Modules.PING.isEnabled(), "FPS·CPS·핑 HUD 는 기본으로 켜져 있어야 합니다");
		List<String> covered = context.computeOnClient(minecraft -> {
			int width = minecraft.getWindow().getGuiScaledWidth();
			int height = minecraft.getWindow().getGuiScaledHeight();
			boolean editing = HudElement.isEditing();
			List<String> found = new ArrayList<>();
			HudElement.setEditing(true);

			try {
				for (HudElement element : Modules.HUD) {
					if (!element.isEnabled()) {
						continue;
					}

					int x = element.x(minecraft, width);
					int y = element.y(minecraft, height);
					int overlapWidth = Math.min(start[0] + ChatSearchBar.WIDTH, x + element.width(minecraft)) - Math.max(start[0], x);
					int overlapHeight = Math.min(start[1] + ChatSearchBar.HEIGHT, y + element.height(minecraft)) - Math.max(start[1], y);

					if (overlapWidth > 0 && overlapHeight > 0) {
						found.add(element.id() + " " + overlapWidth + "x" + overlapHeight);
					}
				}
			} finally {
				HudElement.setEditing(editing);
			}

			return found;
		});
		// 보스바만은 겹친다. 바닐라가 화면 위쪽 가운데(y 3~17)에 너비 182로 그리는 자리라서, 화면이 낮으면 초점 높이 채팅창의 위 끝 바로 위가 그 줄이다.
		// 이 검사의 화면(427x240)에서는 177x10 이고, 다른 크기로 겹치면 실패한다.
		covered.remove("bossbar 177x10");
		check(covered.isEmpty(), "기본 자리의 검색칸이 켜져 있는 HUD 요소와 겹칩니다 (요소와 겹친 크기): " + covered + " / 검색칸 " + Arrays.toString(start));

		// 손잡이를 끌면 검색칸이 끈 만큼 옮겨진다.
		double grabX = start[0] + ChatSearchBar.HANDLE_WIDTH / 2.0;
		double grabY = start[1] + ChatSearchBar.HEIGHT / 2.0;
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(grabX, grabY, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseDragged(mouse(grabX + 20, grabY + 15, InputConstants.MOUSE_BUTTON_LEFT), 20, 15);
			minecraft.gui.screen().mouseDragged(mouse(grabX + 40, grabY + 30, InputConstants.MOUSE_BUTTON_LEFT), 20, 15);
			minecraft.gui.screen().mouseReleased(mouse(grabX + 40, grabY + 30, InputConstants.MOUSE_BUTTON_LEFT));
		});
		int[] moved = barPosition(context);
		check(moved[0] == start[0] + 40 && moved[1] == start[1] + 30, "손잡이를 끈 만큼 검색칸이 옮겨지지 않았습니다: " + Arrays.toString(start) + " → " + Arrays.toString(moved));

		// 옮긴 자리는 설정에 저장돼 다시 읽어도 같다. 창 크기가 바뀌어 검색칸을 다시 만들어도 검색어와 걸러 표시는 그대로다.
		context.runOnClient(minecraft -> {
			ConfigManager.save();
			Modules.CHAT_SEARCH.resetPosition();
			ConfigManager.load();
			minecraft.gui.screen().resize(minecraft.getWindow().getGuiScaledWidth(), minecraft.getWindow().getGuiScaledHeight());
		});
		check(Arrays.equals(barPosition(context), moved), "저장한 검색칸 자리를 다시 읽지 못했습니다: " + Arrays.toString(barPosition(context)) + " (기대 " + Arrays.toString(moved) + ")");
		String kept = context.computeOnClient(minecraft -> searchBar(minecraft).getValue());
		check(kept.equals("사과") && Modules.CHAT_SEARCH.query().equals("사과") && chatLineTexts(context).size() == 3,
			"창 크기가 바뀐 뒤 검색어나 걸러 표시가 그대로가 아닙니다: '" + kept + "', " + chatLineTexts(context));
		// 창 크기가 바뀌기 전에 검색칸에 초점이 있었으면 (손잡이를 눌렀다) 다시 만든 검색칸에도 초점이 있다. 바닐라는 채팅 입력칸에 준다.
		check(context.computeOnClient(minecraft -> minecraft.gui.screen().getFocused() instanceof ChatSearchBar), "창 크기가 바뀐 뒤 검색칸의 초점이 채팅 입력칸으로 옮겨졌습니다");

		// 모듈 설정의 "위치 초기화" 동작을 하면 기본 자리로 돌아간다.
		String resetLabel = context.computeOnClient(minecraft -> {
			ModuleAction reset = Modules.CHAT_SEARCH.actions().stream().filter(action -> action.id().equals("chat_search_reset_position")).findFirst().orElse(null);

			if (reset == null) {
				return null;
			}

			reset.run().run();
			minecraft.gui.screen().resize(minecraft.getWindow().getGuiScaledWidth(), minecraft.getWindow().getGuiScaledHeight());
			return reset.label().getString();
		});
		check(resetLabel != null && !resetLabel.equals("cafeteria.action.chat_search_reset_position"), "채팅 검색 설정에 번역된 \"위치 초기화\" 동작이 없습니다: " + resetLabel);
		check(Arrays.equals(barPosition(context), start), "위치 초기화 뒤 검색칸이 기본 자리로 돌아가지 않았습니다: " + Arrays.toString(barPosition(context)) + " (기대 " + Arrays.toString(start) + ")");

		// 채팅을 닫으면 검색이 풀리고, 채팅창은 원래대로 돌아온다: 검색 전의 줄은 같은 줄 객체 그대로, 그 아래에 검색 중에 온 채팅이 온 순서대로.
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		check(!Modules.CHAT_SEARCH.filtering() && Modules.CHAT_SEARCH.query().isEmpty(), "채팅을 닫았는데 검색이 풀리지 않았습니다: '" + Modules.CHAT_SEARCH.query() + "'");
		List<String> restored = chatLineTexts(context);
		List<GuiMessage.Line> restoredLines = chatLineObjects(context);
		check(restored.size() == 4 && restored.get(0).contains("<Alex> 사과 하나 더") && restored.get(1).contains("<Steve> 포도")
				&& sameLines(restoredLines.subList(2, 4), beforeSearch),
			"채팅을 닫은 뒤 채팅창이 원래대로(검색 전 줄 그대로, 그 아래에 검색 중에 온 채팅) 돌아오지 않았습니다: " + restored);

		// 검색을 푼 채팅에는 노란 강조가 남지 않는다. 다시 연 채팅의 검색칸은 비어 있다.
		context.setScreen(() -> new ChatScreen("", false));
		context.waitTicks(2);
		check(context.computeOnClient(minecraft -> searchBar(minecraft) != null && searchBar(minecraft).getValue().isEmpty()), "다시 연 채팅의 검색칸이 없거나 비어 있지 않습니다");
		Path cleared = context.takeScreenshot("chat-search-cleared");
		int[] clearedYellow = yellowPixels(readImage(cleared), context.computeOnClient(minecraft -> chatLinesArea(minecraft, 3)));
		check(clearedYellow[0] == 0, "검색을 풀었는데 채팅에 노란 강조가 남았습니다: " + clearedYellow[0] + "픽셀");

		// 모듈을 끄면 채팅에 검색칸이 없고, 채팅 검색 키를 눌러도 아무 일도 없다.
		// 채팅이 열린 채로 끄고 창 크기가 바뀌어 채팅 화면을 다시 만들면 검색칸이 빠지고, 그 자리도 채팅 글자의 클릭과 툴팁을 더는 가로채지 않는다.
		int[] lastBar = barPosition(context);
		context.runOnClient(minecraft -> {
			Modules.CHAT_SEARCH.setEnabled(false);
			minecraft.gui.screen().resize(minecraft.getWindow().getGuiScaledWidth(), minecraft.getWindow().getGuiScaledHeight());
		});
		check(context.computeOnClient(minecraft -> searchBar(minecraft) == null && !Modules.CHAT_SEARCH.covers(lastBar[0] + ChatSearchBar.HANDLE_WIDTH + 10, lastBar[1] + ChatSearchBar.HEIGHT / 2.0)),
			"채팅이 열린 채로 채팅 검색을 끄고 채팅 화면을 다시 만들었는데 검색칸이나 그 자리가 남았습니다");
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		context.setScreen(() -> new ChatScreen("", false));
		check(context.computeOnClient(minecraft -> searchBar(minecraft) == null), "채팅 검색을 껐는데 채팅에 검색칸이 있습니다");
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		input.pressKey(CafeteriaClient.chatSearchKey);
		context.waitTicks(2);
		check(context.computeOnClient(minecraft -> minecraft.gui.screen() == null), "채팅 검색을 껐는데 채팅 검색 키로 화면이 열렸습니다");
		context.runOnClient(minecraft -> Modules.CHAT_SEARCH.setEnabled(true));

		// 아래의 "검색칸이 가린 글자" 검사에 쓸 메시지: 글자에 클릭(명령어 넣기)과 마우스 올림 툴팁이 달려 있다. 26.3 의 바닐라는 마우스 아래에서 그런 글자만 찾는다.
		// 채팅창(폭 320)보다 길어서 두 줄로 나뉘고, 첫 줄은 명령어 자동 완성 목록의 오른쪽(x 200)까지 이어진다.
		String coveredCommand = "/cafeteria-covered";
		context.runOnClient(minecraft -> minecraft.gui.hud.getChat().addClientSystemMessage(Component.literal("█".repeat(60)).withStyle(style -> style
			.withClickEvent(new ClickEvent.SuggestCommand(coveredCommand))
			.withHoverEvent(new HoverEvent.ShowText(Component.literal("가린 글자의 툴팁"))))));

		// 바닐라 채팅 키(T)로 열면 초점은 채팅 입력칸이다. 모듈을 껐다 켜도 검색 기록은 남아 있다.
		input.pressKey(options -> options.keyChat);
		context.waitForScreen(ChatScreen.class);
		check(context.computeOnClient(minecraft -> searchBar(minecraft) != null
			&& minecraft.gui.screen().getFocused() instanceof net.minecraft.client.gui.components.EditBox box && !(box instanceof ChatSearchBar)), "바닐라 채팅 키로 연 채팅에서 초점이 채팅 입력칸에 있지 않습니다");
		List<GuiMessage.Line> beforeSecond = chatLineObjects(context);
		List<String> beforeSecondTexts = chatLineTexts(context);
		search(context, "사과 먹자");
		check(chatLineTexts(context).size() == 1, "모듈을 껐다 켰더니 검색 기록이 지워졌습니다: " + chatLineTexts(context));

		// 검색하는 동안 채팅이 오지 않았으면, 검색어를 지울 때 검색 전의 줄 객체가 같은 수만큼 그대로 돌아온다. 지울 때는 기다리지 않는다.
		context.runOnClient(minecraft -> searchBar(minecraft).setValue(""));
		check(sameLines(chatLineObjects(context), beforeSecond), "검색어를 지웠는데 검색 전의 채팅 줄이 그대로 돌아오지 않았습니다: " + chatLineTexts(context) + " (검색 전 " + beforeSecondTexts + ")");

		// 명령어 자동 완성 목록이 떠 있으면, 목록이 검색칸을 덮은 자리의 클릭은 목록이 받는다 (목록이 검색칸보다 위에 그려진다).
		// 검색칸을 자동 완성 목록의 맨 아래 줄(채팅 입력칸 바로 위)과 겹치게 옮기고, 겹친 자리를 실제 마우스로 누른다.
		int[] gui = context.computeOnClient(minecraft -> new int[] {minecraft.getWindow().getGuiScaledWidth(), minecraft.getWindow().getGuiScaledHeight()});
		// 26.3 의 채팅 화면은 다시 만들 때(resize) 입력칸의 글을 그대로 두되 자동 완성 목록은 띄우지 않는다 (글을 고칠 때만 띄운다).
		// 1.21.4 는 다시 만들면서 글을 다시 넣어 목록이 떴다. 그래서 화면을 다시 만들어 검색칸을 옮긴 뒤에 "/" 를 넣는다.
		context.runOnClient(minecraft -> {
			Modules.CHAT_SEARCH.setPosition(2, gui[1] - 27, gui[0], gui[1]);
			minecraft.gui.screen().resize(gui[0], gui[1]);
			chatInputBox(minecraft).setValue("/");
		});
		context.waitFor(minecraft -> ((net.minecraft.client.gui.components.CommandSuggestions) fieldOfType(minecraft.gui.screen(), net.minecraft.client.gui.components.CommandSuggestions.class)).isVisible());
		check(barPosition(context)[1] == gui[1] - 27, "검색칸을 자동 완성 목록 자리로 옮기지 못했습니다: " + Arrays.toString(barPosition(context)));
		clickWithMouse(context, input, 30, gui[1] - 21);
		String suggested = chatInput(context);
		check(suggested.startsWith("/") && suggested.length() > 1 && context.computeOnClient(minecraft -> !(minecraft.gui.screen().getFocused() instanceof ChatSearchBar)),
			"명령어 자동 완성 목록이 검색칸을 덮은 자리를 눌렀는데 목록이 받지 않았습니다: 입력칸 '" + suggested + "'");

		// 검색칸이 가린 채팅 줄의 글자는 클릭과 마우스 올림 툴팁을 받지 않는다.
		// 26.3 의 채팅 화면에는 1.21.4 의 getComponentStyleAt(마우스 아래 글자를 찾는 메서드)이 없어서, 바닐라가 실제로 글자를 찾는 두 길로 잰다:
		// 클릭은 실제 마우스로 눌러 글자의 명령어 넣기가 입력칸에 들어오는지, 툴팁은 화면을 그 마우스 자리로 그려 바닐라가 툴팁 글자를 찾는지 본다.
		// 명령어 자동 완성 목록이 떠 있으면 검색칸이 클릭을 먼저 받지 않으므로(바닐라 순서), 그때도 가린 글자의 클릭이 걸리지 않는지 따로 본다.
		double[] onText = context.computeOnClient(minecraft -> {
			chatInputBox(minecraft).setValue("");

			for (int y = gui[1] - 15; y > 0; y--) {
				if (clickableStyleAt(minecraft, 200, y) != null) {
					return new double[] {200, y};
				}
			}

			return null;
		});
		check(onText != null, "채팅 줄의 글자 자리를 찾지 못했습니다");
		clickWithMouse(context, input, onText[0], onText[1]);
		check(chatInput(context).equals(coveredCommand) && context.computeOnClient(minecraft -> !Modules.CHAT_SEARCH.covers(onText[0], onText[1]) && hoveredStyleAt(minecraft, onText[0], onText[1]) != null),
			"가리지 않은 채팅 글자가 클릭이나 마우스 올림 툴팁을 받지 않습니다 (재는 방법이 맞지 않습니다): 입력칸 '" + chatInput(context) + "'");
		context.runOnClient(minecraft -> {
			chatInputBox(minecraft).setValue("");
			Modules.CHAT_SEARCH.setPosition(onText[0] - 18, onText[1] - 5, gui[0], gui[1]);
			minecraft.gui.screen().resize(gui[0], gui[1]);
		});
		clickWithMouse(context, input, onText[0], onText[1]);
		check(context.computeOnClient(minecraft -> Modules.CHAT_SEARCH.covers(onText[0], onText[1]) && hoveredStyleAt(minecraft, onText[0], onText[1]) == null) && chatInput(context).isEmpty(),
			"검색칸이 가린 채팅 줄의 글자가 클릭과 마우스 올림 툴팁을 받습니다: 입력칸 '" + chatInput(context) + "'");
		context.runOnClient(minecraft -> chatInputBox(minecraft).setValue("/"));
		context.waitFor(minecraft -> ((net.minecraft.client.gui.components.CommandSuggestions) fieldOfType(minecraft.gui.screen(), net.minecraft.client.gui.components.CommandSuggestions.class)).isVisible());
		clickWithMouse(context, input, onText[0], onText[1]);
		check(chatInput(context).equals("/"), "명령어 자동 완성 목록이 떠 있을 때 검색칸이 가린 채팅 줄의 글자가 클릭을 받았습니다 (또는 목록이 받았습니다): 입력칸 '" + chatInput(context) + "'");
		context.runOnClient(minecraft -> {
			chatInputBox(minecraft).setValue("");
			Modules.CHAT_SEARCH.resetPosition();
			minecraft.gui.screen().resize(gui[0], gui[1]);
		});

		// 검색하는 동안 바닐라가 표시 줄을 다시 만들었으면(채팅 배율 변경 등), 검색을 풀 때 채팅 기록으로 처음부터 다시 만든다 (검색 중에 온 채팅까지).
		search(context, "사과");
		context.runOnClient(minecraft -> {
			minecraft.gui.hud.getChat().rescaleChat();
			minecraft.gui.hud.getChat().addClientSystemMessage(Component.literal("<Steve> 수박"));
		});
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		List<String> rebuilt = chatLineTexts(context);
		check(rebuilt.size() == beforeSecondTexts.size() + 1 && rebuilt.get(0).contains("<Steve> 수박") && rebuilt.subList(1, rebuilt.size()).equals(beforeSecondTexts),
			"검색 중에 표시 줄을 다시 만든 뒤 검색을 풀었는데 채팅창이 채팅 기록대로 돌아오지 않았습니다: " + rebuilt + " (검색 전 " + beforeSecondTexts + ")");

		// 채팅 기록에 남아 있는 메시지를 서버가 지우면 바닐라는 그 자리를 "지워진 메시지" 표시로 바꾸고 표시 줄을 다시 만든다 (받은 지 60틱이 지난 메시지만 바로 지운다).
		// 검색 중이면 그 다시 만들기를 검색 결과로 채워서 지운 메시지가 빠지고 표시도 보이지 않는다. 검색을 풀면 바닐라처럼 표시가 보인다.
		byte[] laterBytes = new byte[256];
		Arrays.fill(laterBytes, (byte) 9);
		MessageSignature later = new MessageSignature(laterBytes);
		int addedAt = context.computeOnClient(minecraft -> {
			minecraft.gui.hud.getChat().addPlayerMessage(Component.literal("<Steve> 딸기 지울 것"), later, GuiMessageTag.system());
			return minecraft.gui.hud.getGuiTicks();
		});
		context.waitFor(minecraft -> minecraft.gui.hud.getGuiTicks() >= addedAt + 60);
		context.setScreen(() -> new ChatScreen("", false));
		search(context, "딸기");
		check(chatLineTexts(context).size() == 1 && searchCount(context).equals(countLabel(context, 1)), "채팅 기록에 있는 서명된 메시지를 찾지 못했습니다: " + chatLineTexts(context));
		context.runOnClient(minecraft -> minecraft.gui.hud.getChat().deleteMessage(later));
		check(chatLineTexts(context).isEmpty() && searchCount(context).equals(none),
			"서버가 지운, 채팅 기록에 있던 메시지가 검색 결과에 남았거나 지워진 메시지 표시가 보입니다: " + chatLineTexts(context) + " / " + searchCount(context));
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		String marker = context.computeOnClient(minecraft -> Component.translatable("chat.deleted_marker").getString());
		List<String> afterDelete = chatLineTexts(context);
		check(!afterDelete.isEmpty() && afterDelete.get(0).equals(marker) && afterDelete.stream().noneMatch(line -> line.contains("딸기")),
			"검색을 풀었는데 지운 메시지 자리에 바닐라의 지워진 메시지 표시가 없습니다: " + afterDelete);

		context.runOnClient(minecraft -> {
			conflicts.forEach(KeyMapping::setKey);
			KeyMapping.resetMapping();
			Modules.INFINITE_CHAT.setEnabled(true);
			ConfigManager.save();
			minecraft.gui.hud.getChat().clearMessages(false);
		});
	}

	/**
	 * 검색칸에 글자를 이어 치는 동안에는 찾지 않고, 3틱(0.15초) 멈추면 친 것을 한 번에 찾는다 (글자마다 찾으면 기록이 많을 때 칠 때마다 멈칫한다).
	 * Enter 를 치거나 다 지우면 기다리지 않는다. 기다리는 중에 창 크기가 바뀌면 친 글자로 이어서 찾고, 채팅을 닫으면 찾지 않는다.
	 */
	static void testChatSearchTyping(ClientGameTestContext context, TestInput input) {
		context.runOnClient(minecraft -> {
			ChatComponent chat = minecraft.gui.hud.getChat();
			chat.clearMessages(false);
			chat.addClientSystemMessage(Component.literal("<Alex> typing one"));
			chat.addClientSystemMessage(Component.literal("<Steve> typing two"));
		});
		context.setScreen(() -> new ChatScreen("", false));
		context.runOnClient(minecraft -> minecraft.gui.screen().setFocused(searchBar(minecraft)));

		for (char letter : "typing".toCharArray()) {
			input.typeChar(letter);
			context.waitTick();
			check(Modules.CHAT_SEARCH.query().isEmpty(), "글자를 이어 치는 중에 찾았습니다: '" + Modules.CHAT_SEARCH.query() + "'");
		}

		context.waitTicks(3);
		check(Modules.CHAT_SEARCH.query().equals("typing") && chatLineTexts(context).size() == 2 && searchCount(context).equals(countLabel(context, 2)),
			"글자를 치다 멈췄는데 친 것을 찾지 않았습니다: '" + Modules.CHAT_SEARCH.query() + "', " + chatLineTexts(context) + " / " + searchCount(context));

		// Enter 를 누르면 멈추기를 기다리지 않고 바로 찾는다 (누르기는 1틱이다).
		input.typeChars(" one");
		input.pressKey(InputConstants.KEY_RETURN);
		check(Modules.CHAT_SEARCH.query().equals("typing one") && chatLineTexts(context).size() == 1 && context.computeOnClient(minecraft -> minecraft.gui.screen() instanceof ChatScreen),
			"검색칸에서 Enter 를 눌렀는데 바로 찾지 않았습니다: '" + Modules.CHAT_SEARCH.query() + "', " + chatLineTexts(context));

		// 다 지우면 바로 풀린다.
		pressWithControl(context, input, InputConstants.KEY_A);
		input.pressKey(InputConstants.KEY_BACKSPACE);
		check(!Modules.CHAT_SEARCH.filtering() && chatLineTexts(context).size() == 2, "검색칸을 다 지웠는데 바로 풀리지 않았습니다: '" + Modules.CHAT_SEARCH.query() + "', " + chatLineTexts(context));

		// 기다리는 중에 창 크기가 바뀌어도 친 글자는 남고, 멈추면 찾는다.
		input.typeChars("two");
		context.runOnClient(minecraft -> minecraft.gui.screen().resize(minecraft.getWindow().getGuiScaledWidth(), minecraft.getWindow().getGuiScaledHeight()));
		String kept = context.computeOnClient(minecraft -> searchBar(minecraft).getValue());
		check(kept.equals("two"), "찾기를 기다리는 중에 창 크기가 바뀌니 친 글자가 없어졌습니다: '" + kept + "'");
		context.waitTicks(4);
		check(Modules.CHAT_SEARCH.query().equals("two") && chatLineTexts(context).size() == 1, "창 크기가 바뀐 뒤 친 글자로 찾지 않았습니다: '" + Modules.CHAT_SEARCH.query() + "', " + chatLineTexts(context));

		// 기다리는 중에 채팅을 닫으면 찾지 않는다.
		input.typeChars("x");
		context.setScreen(() -> null);
		context.waitTicks(5);
		check(!Modules.CHAT_SEARCH.filtering() && Modules.CHAT_SEARCH.query().isEmpty() && chatLineTexts(context).size() == 2,
			"채팅을 닫은 뒤에 찾았습니다: '" + Modules.CHAT_SEARCH.query() + "', " + chatLineTexts(context));
		context.runOnClient(minecraft -> minecraft.gui.hud.getChat().clearMessages(false));
	}

	/**
	 * 열린 채팅 화면이 화면 좌표 (x, y) 를 눌렀을 때 찾는 누를 수 있는 글자 모양. 없으면 null.
	 * 바닐라 ChatScreen.mouseClicked 와 같은 계산이다: 화면의 표시 방식(형식으로 찾는다)으로 ChatComponent.captureClickableText 에 ClickableStyleFinder 를 넘긴다.
	 * (26.3 에는 1.21.4 의 getComponentStyleAt 이 없다. 클릭 동작이나 끼워 넣을 글이 없는 글자는 찾지 않는다.)
	 */
	static Style clickableStyleAt(Minecraft minecraft, double x, double y) {
		ActiveTextCollector.ClickableStyleFinder finder = new ActiveTextCollector.ClickableStyleFinder(minecraft.font, (int) x, (int) y);
		ChatComponent.DisplayMode mode = (ChatComponent.DisplayMode) fieldOfType(minecraft.gui.screen(), ChatComponent.DisplayMode.class);
		minecraft.gui.hud.getChat().captureClickableText(finder, minecraft.getWindow().getGuiScaledHeight(), minecraft.gui.hud.getGuiTicks(), mode);
		return finder.result();
	}

	/** 채팅창에 보이는 줄(줄바꿈된 줄 단위). 맨 아래 줄부터. (필드는 형식으로 찾는다.) */
	static List<GuiMessage.Line> chatLines(Minecraft minecraft) {
		List<GuiMessage.Line> result = new ArrayList<>();

		try {
			for (Field field : ChatComponent.class.getDeclaredFields()) {
				if (!List.class.isAssignableFrom(field.getType())) {
					continue;
				}

				field.setAccessible(true);

				for (Object entry : (List<?>) field.get(minecraft.gui.hud.getChat())) {
					if (entry instanceof GuiMessage.Line line) {
						result.add(line);
					}
				}
			}
		} catch (IllegalAccessException e) {
			throw new AssertionError("채팅 줄을 읽을 수 없습니다", e);
		}

		return result;
	}

	static List<GuiMessage.Line> chatLineObjects(ClientGameTestContext context) {
		return context.computeOnClient(PairChatTests::chatLines);
	}

	/** 채팅창에 보이는 줄의 글자. 맨 아래 줄부터. */
	static List<String> chatLineTexts(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> {
			List<String> result = new ArrayList<>();

			for (GuiMessage.Line line : chatLines(minecraft)) {
				StringBuilder text = new StringBuilder();
				line.content().accept((index, style, codePoint) -> {
					text.appendCodePoint(codePoint);
					return true;
				});
				result.add(text.toString());
			}

			return result;
		});
	}

	/** 채팅창이 쓰는 글자 배율 (바닐라 ChatComponent.getScale 에 Cafeteria 의 채팅 배율을 곱한 값). 26.3 에서는 private 이라 불러서 읽는다 (난독화가 없어 이름으로 찾는다). */
	static double chatScale(Minecraft minecraft) {
		return (double) callChat(minecraft, "getScale");
	}

	/** 채팅창의 폭 (바닐라 ChatComponent.getWidth 에 Cafeteria 의 채팅 배율을 곱한 값). */
	static int chatWidth(Minecraft minecraft) {
		return (int) callChat(minecraft, "getWidth");
	}

	static Object callChat(Minecraft minecraft, String name) {
		try {
			Method method = ChatComponent.class.getDeclaredMethod(name);
			method.setAccessible(true);
			return method.invoke(minecraft.gui.hud.getChat());
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("채팅창의 " + name + " 을 부를 수 없습니다", e);
		}
	}

	/** 채팅창 맨 아래 lines 줄이 차지하는 스크린샷 픽셀 범위 {왼쪽, 위, 오른쪽, 아래}. */
	static int[] chatLinesArea(Minecraft minecraft, int lines) {
		double scale = chatScale(minecraft);
		double guiScale = minecraft.getWindow().getGuiScale();
		int lineHeight = (int) (9.0 * (minecraft.options.chatLineSpacing().get() + 1.0));
		double bottom = Math.floor((minecraft.getWindow().getGuiScaledHeight() - 40) / scale) * scale;
		double top = bottom - lines * lineHeight * scale;
		return new int[] {0, (int) Math.ceil(top * guiScale), (int) ((chatWidth(minecraft) + 12) * guiScale), (int) Math.floor(bottom * guiScale)};
	}

	/** 채팅 시간을 붙인 긴 메시지: 넘어간 줄은 시간 아래가 아니라 본문 첫 글자 아래(시간 폭만큼 띄움)에서 시작한다. */
	static void testChatIndent(ClientGameTestContext context) {
		List<String> lines = context.computeOnClient(minecraft -> {
			minecraft.gui.hud.getChat().clearMessages(false);
			minecraft.gui.hud.getChat().addClientSystemMessage(Component.literal("긴 채팅 줄바꿈 들여쓰기 확인 ".repeat(12).strip()));
			List<String> result = new ArrayList<>();

			try {
				for (Field field : ChatComponent.class.getDeclaredFields()) {
					if (!List.class.isAssignableFrom(field.getType())) {
						continue;
					}

					field.setAccessible(true);
					List<?> list = (List<?>) field.get(minecraft.gui.hud.getChat());

					if (!list.isEmpty() && list.get(0) instanceof GuiMessage.Line) {
						for (Object item : list) {
							StringBuilder text = new StringBuilder();
							((GuiMessage.Line) item).content().accept((index, style, codePoint) -> {
								text.appendCodePoint(codePoint);
								return true;
							});
							result.add(text.toString());
						}
					}
				}
			} catch (ReflectiveOperationException e) {
				throw new AssertionError(e);
			}

			return result;
		});
		check(lines.size() >= 2, "긴 채팅이 줄바꿈되지 않았습니다: " + lines);
		// 화면에 보이는 줄 목록은 새 줄이 앞에 온다: 마지막 원소가 첫 줄.
		String first = lines.get(lines.size() - 1);
		String second = lines.get(lines.size() - 2);
		check(first.matches("\\[\\d\\d:\\d\\d] .*"), "첫 줄에 시간이 없습니다: " + first);
		check(second.startsWith("    ") && !second.startsWith("["), "넘어간 줄이 들여 쓰이지 않았습니다: '" + second + "'");
		context.takeScreenshot("chat-indent");
		context.runOnClient(minecraft -> minecraft.gui.hud.getChat().clearMessages(false));
	}

	/** 채팅창을 비우고 메시지 하나를 넣은 뒤, 그 메시지가 채팅창에서 몇 줄로 나뉘었는지 돌려준다. (필드는 형식으로 찾는다.) */
	static int chatLines(ClientGameTestContext context, String text) {
		return context.computeOnClient(minecraft -> {
			ChatComponent chat = minecraft.gui.hud.getChat();
			chat.clearMessages(false);
			chat.addClientSystemMessage(Component.literal(text));
			return countChatLines(chat);
		});
	}

	static int countChatLines(ChatComponent chat) {
		int lines = 0;

		try {
			for (Field field : ChatComponent.class.getDeclaredFields()) {
				if (!List.class.isAssignableFrom(field.getType())) {
					continue;
				}

				field.setAccessible(true);

				for (Object entry : (List<?>) field.get(chat)) {
					if (entry instanceof GuiMessage.Line) {
						lines++;
					}
				}
			}
		} catch (IllegalAccessException e) {
			throw new AssertionError("채팅 줄을 읽을 수 없습니다", e);
		}

		return lines;
	}

	/** 채팅의 (x, y) 자리를 누르면 걸리는 글자에 달린 클릭 명령(명령어 넣기). 없으면 null. */
	static String chatClickValueAt(ClientGameTestContext context, double x, double y) {
		return context.computeOnClient(minecraft -> clickableStyleAt(minecraft, x, y) instanceof Style style
			&& style.getClickEvent() instanceof ClickEvent.SuggestCommand(String command) ? command : null);
	}

	/**
	 * 채팅 배율: 글자·줄 간격·폭·높이가 같은 비율로 바뀌고(한 줄에 들어가는 글자 수는 그대로), 왼쪽 아래는 제자리에 있다.
	 * 편집 화면에서 채팅은 옮길 수 없고 혼자서만 선택된다.
	 */
	static void testChatScale(ClientGameTestContext context, TestInput input) {
		check(Modules.CHAT.isEnabled() && exactly(Modules.CHAT.scale.get(), 1.0), "채팅 요소는 기본으로 켜져 있고 100%여야 합니다");
		int width = context.computeOnClient(minecraft -> minecraft.getWindow().getGuiScaledWidth());
		int height = context.computeOnClient(minecraft -> minecraft.getWindow().getGuiScaledHeight());
		int chatBottom = height - 40;
		context.runOnClient(minecraft -> {
			minecraft.gui.hud.getChat().clearMessages(false);

			for (HudElement element : Modules.HUD) {
				element.setEnabled(element == Modules.CHAT);
			}
		});
		context.waitTicks(3);
		check(markerBounds(context, "chat-none")[0] == 0, "배경에 표시 색과 같은 픽셀이 있어서 잴 수 없습니다");

		// 1) 기본 상태(100%)는 요소를 끈 것(바닐라 그대로)과 같다.
		context.runOnClient(minecraft -> Modules.CHAT.setEnabled(false));
		showChatMarker(context, 10);
		double[] vanilla = markerBounds(context, "chat-vanilla");
		check(vanilla[0] > 100, "채팅 글자가 화면에 보이지 않습니다: " + describe(vanilla));
		context.runOnClient(minecraft -> Modules.CHAT.setEnabled(true));
		showChatMarker(context, 10);
		double[] normal = markerBounds(context, "chat-default");
		check(java.util.Arrays.equals(normal, vanilla), "기본 상태의 채팅이 바닐라와 다르게 그려졌습니다: " + describe(vanilla) + " → " + describe(normal));
		check(inside(normal, elementBox(context, Modules.CHAT)), "채팅 글자가 채팅 요소 상자 밖에 있습니다: " + describe(normal) + " / 상자 " + java.util.Arrays.toString(elementBox(context, Modules.CHAT)));

		// 2) 200%: 글자의 너비·높이가 두 배가 되고, 채팅창의 왼쪽 아래(0, 화면 높이 - 40)를 기준으로 커진다.
		context.runOnClient(minecraft -> Modules.CHAT.scale.set(2.0));
		context.waitTicks(3);
		showChatMarker(context, 10);
		double[] doubled = markerBounds(context, "chat-double");
		check(Math.abs((doubled[3] - doubled[1]) - (normal[3] - normal[1]) * 2) <= 2 && Math.abs((doubled[4] - doubled[2]) - (normal[4] - normal[2]) * 2) <= 2,
			"채팅 글자가 두 배가 되지 않았습니다: " + describe(normal) + " → " + describe(doubled));
		check(Math.abs(doubled[1] - normal[1] * 2) <= 2 && Math.abs((chatBottom - doubled[4]) - (chatBottom - normal[4]) * 2) <= 2,
			"채팅이 왼쪽 아래를 기준으로 커지지 않았습니다: " + describe(normal) + " → " + describe(doubled));
		check(inside(doubled, elementBox(context, Modules.CHAT)), "키운 채팅 글자가 채팅 요소 상자 밖에 있습니다: " + describe(doubled));

		// 3) 채팅을 열었을 때 글자 위에서 클릭이 맞는 자리에 걸린다 (화면 좌표를 채팅 좌표로 바꾸는 쪽도 같은 배율을 쓴다).
		context.setScreen(() -> new ChatScreen("", false));
		context.waitTicks(3);
		double[] focused = markerBounds(context, "chat-double-open");
		check(focused[0] > 100, "채팅을 열었는데 글자가 보이지 않습니다");
		String clicked = chatClickValueAt(context, (focused[1] + focused[3]) / 2, (focused[2] + focused[4]) / 2);
		check("/cafeteria-test".equals(clicked), "키운 채팅에서 글자 위의 클릭이 걸리지 않습니다: " + clicked);
		check(chatClickValueAt(context, (focused[1] + focused[3]) / 2, focused[2] - 30) == null, "글자가 없는 곳에서 클릭이 걸렸습니다");
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);

		// 4) 한 줄에 들어가는 글자 수는 그대로다: 여러 줄로 나뉘는 긴 메시지가 125%에서도 같은 줄 수로, 1.25배 크기로 보인다.
		context.runOnClient(minecraft -> Modules.CHAT.scale.set(1.0));
		context.waitTicks(3);
		showChatMarker(context, 110);
		double[] wrapped = markerBounds(context, "chat-wrapped");
		check(wrapped[4] - wrapped[2] > (normal[4] - normal[2]) * 2, "긴 메시지가 여러 줄로 나뉘지 않아서 비교할 수 없습니다: " + describe(wrapped));
		context.runOnClient(minecraft -> Modules.CHAT.scale.set(1.25));
		context.waitTicks(3);
		showChatMarker(context, 110);
		double[] wrappedLarger = markerBounds(context, "chat-wrapped-125");
		check(Math.abs((wrappedLarger[4] - wrappedLarger[2]) - (wrapped[4] - wrapped[2]) * 1.25) <= 3 && Math.abs((wrappedLarger[3] - wrappedLarger[1]) - (wrapped[3] - wrapped[1]) * 1.25) <= 3,
			"배율을 바꾸니 줄바꿈이 달라졌습니다: " + describe(wrapped) + " → " + describe(wrappedLarger));

		// 4-1) 줄바꿈 폭은 배율과 상관없이 100%일 때와 정확히 같다: 그 폭에 꼭 맞는 메시지는 어떤 배율에서도 한 줄이고, 1픽셀 넘는 메시지는 두 줄이다.
		//      (배율을 곱한 폭은 정수로 내림되므로 그 값을 다시 나누면 1~2픽셀 좁아진다. 그러면 꼭 맞는 메시지가 두 줄로 나뉜다.)
		boolean chatTime = Modules.CHAT_TIME.isEnabled();
		context.runOnClient(minecraft -> Modules.CHAT_TIME.setEnabled(false));
		int wrapWidth = context.computeOnClient(minecraft -> Mth.floor(ChatComponent.getWidth(minecraft.options.chatWidth().get()) / minecraft.options.chatScale().get()));
		String fits = textOfWidth(context, wrapWidth);
		String overflows = textOfWidth(context, wrapWidth + 1);

		for (double factor : new double[] {1.0, 0.53, 0.77, 1.37, 1.99}) {
			context.runOnClient(minecraft -> Modules.CHAT.scale.set(factor));
			context.waitTicks(3);
			int fitLines = chatLines(context, fits);
			int overflowLines = chatLines(context, overflows);
			check(fitLines == 1 && overflowLines == 2,
				"배율 " + factor + " 에서 줄바꿈 폭이 100%일 때(" + wrapWidth + ")와 다릅니다: 꼭 맞는 메시지 " + fitLines + "줄, 1픽셀 넘는 메시지 " + overflowLines + "줄");
		}

		context.runOnClient(minecraft -> {
			Modules.CHAT_TIME.setEnabled(chatTime);
			minecraft.gui.hud.getChat().clearMessages(false);
		});

		// 5) 요소를 끄면 배율이 남아 있어도 바닐라 그대로다.
		context.runOnClient(minecraft -> {
			Modules.CHAT.scale.set(2.0);
			Modules.CHAT.setEnabled(false);
		});
		context.waitTicks(3);
		showChatMarker(context, 10);
		double[] disabled = markerBounds(context, "chat-disabled");
		check(java.util.Arrays.equals(disabled, vanilla), "채팅 요소를 껐는데 바닐라와 다릅니다: " + describe(vanilla) + " → " + describe(disabled));

		// 6) 편집 화면: 채팅은 혼자서만 선택되고 옮길 수 없다.
		context.runOnClient(minecraft -> {
			Modules.CHAT.scale.reset();
			minecraft.gui.hud.getChat().clearMessages(false);

			for (HudElement element : Modules.HUD) {
				element.setEnabled(element == Modules.CHAT || element == Modules.FPS || element == Modules.CPS);
			}

			// 채팅 검색칸도 켜져 있으면 배치 화면에 나와서 Ctrl+A 와 박스 선택에 들어간다. 이 검사 동안 끈다.
			Modules.CHAT_SEARCH.setEnabled(false);
		});
		context.setScreen(() -> new HudEditScreen(null));
		context.runOnClient(minecraft -> {
			Modules.FPS.setPosition(minecraft, width - 70, 20, width, height);
			Modules.CPS.setPosition(minecraft, width - 70, 50, width, height);
		});
		context.waitTicks(3);
		int[] chatBox = elementBox(context, Modules.CHAT);
		check(chatBox[0] == 0 && chatBox[1] + chatBox[3] == chatBottom && chatBox[2] > 100 && chatBox[3] > 30, "채팅 요소 상자가 채팅창 자리가 아닙니다: " + java.util.Arrays.toString(chatBox));
		check(chatBox[0] + chatBox[2] < width - 75, "이 검사는 채팅창이 FPS·CPS 를 놓은 자리와 겹치지 않아야 합니다: " + java.util.Arrays.toString(chatBox));
		double insideX = chatBox[2] / 2.0;
		double insideY = chatBox[1] + chatBox[3] / 2.0;

		input.holdControl();
		pressKeyWithModifiers(context, InputConstants.KEY_A);
		input.releaseControl();
		check(selection(context).equals(Set.of(Modules.FPS, Modules.CPS)), "Ctrl+A 에 채팅이 들어갔거나 다른 요소가 빠졌습니다: " + names(selection(context)));

		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(width - 2, 2, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseDragged(mouse(1, chatBottom - 2, InputConstants.MOUSE_BUTTON_LEFT), 0, 0);
			minecraft.gui.screen().mouseReleased(mouse(1, chatBottom - 2, InputConstants.MOUSE_BUTTON_LEFT));
		});
		check(selection(context).equals(Set.of(Modules.FPS, Modules.CPS)), "화면 전체를 박스로 골랐는데 선택이 다릅니다: " + names(selection(context)));

		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(insideX, insideY, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseReleased(mouse(insideX, insideY, InputConstants.MOUSE_BUTTON_LEFT));
		});
		check(selection(context).equals(Set.of(Modules.CHAT)), "채팅창 안을 눌렀는데 채팅만 선택되지 않았습니다: " + names(selection(context)));
		context.takeScreenshot("hud-edit-chat-selected");

		// 채팅을 고른 채로 방향키를 누르거나 채팅창 안에서 끌어도 아무것도 움직이지 않는다.
		// FPS 상자의 폭은 글자의 자릿수를 따라 바뀌고 그려지는 x 도 따라 움직이므로 (testHudEditor 2), 아래에서 FPS·CPS 자리를 비교할 때까지 틱을 보내지 않는다
		// (pressKey 는 떼고 나서 한 틱을 보내므로 holdKey·releaseKey 로 누른다).
		int[] fpsBefore = position(context, Modules.FPS);
		int[] cpsBefore = position(context, Modules.CPS);
		input.holdKey(InputConstants.KEY_RIGHT);
		input.releaseKey(InputConstants.KEY_RIGHT);
		check(selection(context).equals(Set.of(Modules.CHAT)), "방향키를 눌렀더니 채팅 선택이 풀렸습니다");
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(insideX, insideY, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseDragged(mouse(insideX + 40, insideY - 20, InputConstants.MOUSE_BUTTON_LEFT), 0, 0);
			minecraft.gui.screen().mouseReleased(mouse(insideX + 40, insideY - 20, InputConstants.MOUSE_BUTTON_LEFT));
		});
		check(java.util.Arrays.equals(elementBox(context, Modules.CHAT), chatBox), "채팅창이 움직였습니다: " + java.util.Arrays.toString(elementBox(context, Modules.CHAT)));
		check(java.util.Arrays.equals(position(context, Modules.FPS), fpsBefore) && java.util.Arrays.equals(position(context, Modules.CPS), cpsBefore), "채팅을 끌었는데 다른 요소가 움직였습니다");
		check(!selection(context).contains(Modules.CHAT), "채팅창 안에서 끌어 박스 선택을 했는데 채팅이 선택에 남았습니다: " + names(selection(context)));

		// Ctrl+클릭으로는 채팅이 선택에 섞이지 않는다.
		// FPS 는 지금 자리를 누른다: 놓은 뒤로 틱이 지나서 그사이 FPS 의 자릿수가 바뀌었으면 (width - 70, 20) 에서 몇 픽셀 움직였을 수 있다 (testHudEditor 2).
		int[] fpsAt = position(context, Modules.FPS);
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(fpsAt[0] + 3, fpsAt[1] + 3, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseReleased(mouse(fpsAt[0] + 3, fpsAt[1] + 3, InputConstants.MOUSE_BUTTON_LEFT));
		});
		check(selection(context).equals(Set.of(Modules.FPS)), "FPS 를 눌렀는데 선택이 다릅니다: " + names(selection(context)));
		input.holdControl();
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(insideX, insideY, InputConstants.MOUSE_BUTTON_LEFT, heldModifiers(minecraft)), false);
			minecraft.gui.screen().mouseReleased(mouse(insideX, insideY, InputConstants.MOUSE_BUTTON_LEFT, heldModifiers(minecraft)));
		});
		input.releaseControl();
		check(selection(context).equals(Set.of(Modules.FPS)), "Ctrl+클릭으로 채팅이 선택에 섞였습니다: " + names(selection(context)));

		// 채팅을 고른 뒤 다른 요소를 Ctrl+클릭하면 채팅은 선택에서 빠진다.
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(insideX, insideY, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseReleased(mouse(insideX, insideY, InputConstants.MOUSE_BUTTON_LEFT));
		});
		input.holdControl();
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(width - 67, 53, InputConstants.MOUSE_BUTTON_LEFT, heldModifiers(minecraft)), false);
			minecraft.gui.screen().mouseReleased(mouse(width - 67, 53, InputConstants.MOUSE_BUTTON_LEFT, heldModifiers(minecraft)));
		});
		input.releaseControl();
		check(selection(context).equals(Set.of(Modules.CPS)), "채팅과 다른 요소가 함께 선택됐습니다: " + names(selection(context)));

		// 채팅창 자리에 놓인 다른 요소는 채팅보다 위에 있다: 눌러서 고르고 끌 수 있고, 휠도 채팅이 아니라 그 요소에 걸린다.
		context.runOnClient(minecraft -> {
			Modules.SCOREBOARD.setEnabled(true);
			Modules.SCOREBOARD.setPosition(minecraft, chatBox[0] + 4, chatBox[1] + 4, width, height);
		});
		context.waitTicks(3);
		int[] boardBox = elementBox(context, Modules.SCOREBOARD);
		check(boardBox[0] >= chatBox[0] && boardBox[1] >= chatBox[1] && boardBox[0] + boardBox[2] + 12 <= chatBox[0] + chatBox[2] && boardBox[1] + boardBox[3] + 6 <= chatBox[1] + chatBox[3],
			"이 검사는 스코어보드 예시가 채팅창 안에 들어가야 합니다: " + java.util.Arrays.toString(boardBox) + " / 채팅 " + java.util.Arrays.toString(chatBox));
		double boardX = boardBox[0] + boardBox[2] / 2.0;
		double boardY = boardBox[1] + boardBox[3] / 2.0;
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(boardX, boardY, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseDragged(mouse(boardX + 12, boardY + 6, InputConstants.MOUSE_BUTTON_LEFT), 0, 0);
			minecraft.gui.screen().mouseReleased(mouse(boardX + 12, boardY + 6, InputConstants.MOUSE_BUTTON_LEFT));
		});
		int[] draggedBoard = elementBox(context, Modules.SCOREBOARD);
		check(selection(context).equals(Set.of(Modules.SCOREBOARD)), "채팅창 자리에 놓인 스코어보드를 눌렀는데 그것이 선택되지 않았습니다: " + names(selection(context)));
		check(Math.abs(draggedBoard[0] - boardBox[0] - 12) <= 1 && Math.abs(draggedBoard[1] - boardBox[1] - 6) <= 1,
			"채팅창 자리에 놓인 스코어보드가 끌리지 않았습니다: " + java.util.Arrays.toString(boardBox) + " → " + java.util.Arrays.toString(draggedBoard));
		context.runOnClient(minecraft -> minecraft.gui.screen().mouseScrolled(boardX + 12, boardY + 6, 0, 1));
		check(Math.abs(Modules.SCOREBOARD.scale.get() - 1.1) < 0.02 && exactly(Modules.CHAT.scale.get(), 1.0),
			"채팅창 자리에 놓인 스코어보드 위에서 휠을 굴렸는데 크기가 다릅니다: 스코어보드 " + Modules.SCOREBOARD.scale.get() + ", 채팅 " + Modules.CHAT.scale.get());
		context.takeScreenshot("hud-edit-scoreboard-over-chat");
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(width - 67, 23, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseReleased(mouse(width - 67, 23, InputConstants.MOUSE_BUTTON_LEFT));
			Modules.SCOREBOARD.resetPosition();
			Modules.SCOREBOARD.scale.reset();
			Modules.SCOREBOARD.setEnabled(false);
		});

		// 오른쪽 위 손잡이를 끌면 왼쪽 아래를 기준으로 커지고, 채팅만 선택된다.
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(chatBox[0] + chatBox[2], chatBox[1], InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseDragged(mouse(chatBox[2] * 1.2, chatBox[1] - chatBox[3] * 0.2, InputConstants.MOUSE_BUTTON_LEFT), 0, 0);
		});
		check(context.computeOnClient(minecraft -> ((HudEditScreen) minecraft.gui.screen()).isResizing()), "채팅의 오른쪽 위 손잡이가 잡히지 않았습니다");
		context.runOnClient(minecraft -> minecraft.gui.screen().mouseReleased(mouse(chatBox[2] * 1.2, chatBox[1] - chatBox[3] * 0.2, InputConstants.MOUSE_BUTTON_LEFT)));
		int[] resized = elementBox(context, Modules.CHAT);
		check(Math.abs(Modules.CHAT.scale.get() - 1.2) < 0.02, "채팅이 꼭짓점을 끈 만큼 커지지 않았습니다: " + Modules.CHAT.scale.get());
		check(resized[0] == 0 && resized[1] + resized[3] == chatBottom, "채팅을 키웠는데 왼쪽 아래가 움직였습니다: " + java.util.Arrays.toString(resized));
		check(selection(context).equals(Set.of(Modules.CHAT)), "채팅 손잡이를 끌었는데 채팅만 선택되지 않았습니다: " + names(selection(context)));
		// 왼쪽 위에는 손잡이가 없다: 그 자리를 눌러도 크기 조절이 시작되지 않는다.
		context.runOnClient(minecraft -> minecraft.gui.screen().mouseClicked(mouse(resized[0], resized[1], InputConstants.MOUSE_BUTTON_LEFT), false));
		check(!context.computeOnClient(minecraft -> ((HudEditScreen) minecraft.gui.screen()).isResizing()), "채팅의 왼쪽 위에서 크기 조절이 시작됐습니다");
		context.runOnClient(minecraft -> minecraft.gui.screen().mouseReleased(mouse(resized[0], resized[1], InputConstants.MOUSE_BUTTON_LEFT)));

		// 휠도 채팅 배율을 바꾸고, 위치 초기화는 채팅을 건드리지 않는다.
		context.runOnClient(minecraft -> minecraft.gui.screen().mouseScrolled(insideX, insideY, 0, 1));
		check(Math.abs(Modules.CHAT.scale.get() - 1.3) < 0.02, "휠로 채팅 배율이 바뀌지 않았습니다: " + Modules.CHAT.scale.get());
		clickResetAll(context);
		int[] afterReset = elementBox(context, Modules.CHAT);
		check(Math.abs(Modules.CHAT.scale.get() - 1.3) < 0.02 && afterReset[0] == 0 && afterReset[1] + afterReset[3] == chatBottom, "위치 초기화가 채팅을 건드렸습니다");
		context.clickScreenButton("gui.done");
		context.waitFor(minecraft -> minecraft.gui.screen() == null);

		context.runOnClient(minecraft -> {
			Modules.CHAT.scale.reset();
			minecraft.gui.hud.getChat().clearMessages(false);

			for (HudElement element : Modules.HUD) {
				element.setEnabled(defaultHudEnabled(element));
			}

			Modules.CHAT_SEARCH.setEnabled(true);
		});
		context.waitTicks(3);
	}

	/** 채팅 크기 슬라이더를 끄는 동안에는 채팅을 다시 줄바꿈하지 않고, 놓으면 한 번만 한다 (무한 채팅이 만 개쯤 쌓이면 한 번에 0.1초가 걸린다). */
	static void testChatScaleSlider(ClientGameTestContext context, TestInput input) {
		context.runOnClient(minecraft -> {
			minecraft.gui.hud.getChat().clearMessages(false);
			minecraft.gui.hud.getChat().addClientSystemMessage(Component.literal("크기 슬라이더"));
		});
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.CHAT));
		context.waitTicks(3);
		// 창 좌표의 슬라이더 {왼쪽, 세로 가운데, 폭}
		double[] slider = context.computeOnClient(minecraft -> {
			double scale = (double) minecraft.getWindow().getScreenWidth() / minecraft.getWindow().getGuiScaledWidth();

			for (var child : minecraft.gui.screen().children()) {
				if (child instanceof net.minecraft.client.gui.components.AbstractSliderButton found) {
					return new double[] {found.getX() * scale, (found.getY() + found.getHeight() / 2.0) * scale, found.getWidth() * scale};
				}
			}

			throw new AssertionError("채팅의 설정 화면에 크기 슬라이더가 없습니다");
		});
		GuiMessage.Line before = chatLineObjects(context).get(0);
		double scaleBefore = Modules.CHAT.scale.get();
		input.setCursorPos(slider[0] + slider[2] * 0.4, slider[1]);
		input.holdMouse(InputConstants.MOUSE_BUTTON_LEFT);

		for (int i = 1; i <= 10; i++) {
			input.setCursorPos(slider[0] + slider[2] * (0.4 + i * 0.03), slider[1]);
			context.waitTick();
			check(chatLineObjects(context).get(0) == before, "크기 슬라이더를 끄는 중에 채팅을 다시 줄바꿈했습니다 (" + i + "번째 움직임)");
		}

		check(Math.abs(Modules.CHAT.scale.get() - scaleBefore) > 0.1, "크기 슬라이더가 움직이지 않아 이 검사가 뜻이 없습니다: " + scaleBefore + " → " + Modules.CHAT.scale.get());
		input.releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(2);
		GuiMessage.Line after = chatLineObjects(context).get(0);
		check(after != before, "크기 슬라이더를 놓았는데 채팅을 새 크기로 다시 줄바꿈하지 않았습니다");
		context.waitTicks(3);
		check(chatLineObjects(context).get(0) == after, "크기 슬라이더를 놓은 뒤 채팅을 여러 번 다시 줄바꿈했습니다");
		context.setScreen(() -> null);
		context.runOnClient(minecraft -> {
			Modules.CHAT.scale.reset();
			minecraft.gui.hud.getChat().clearMessages(false);
		});
		context.waitTicks(3);
	}

	/**
	 * 멘션 알림: 채팅에 내 닉네임이 낱말로 나오면 종소리 두 음을 낸다. 내가 보낸 메시지, 액션바, 바닐라 안내 줄, 화면에 보이지 않는 줄, 방금 울린 직후에는 울리지 않는다.
	 * CI 에는 소리 장치가 없어서 소리가 실제로 났는지는 볼 수 없다. 모듈이 소리를 내려고 한 횟수와 그때의 음량을 본다.
	 * "서버 줄"은 서버에서 tellraw 로 보내서 실제 패킷으로 받는 줄이다.
	 */
	static void testMention(ClientGameTestContext context, TestInput input, TestServerContext server) {
		MentionModule mention = Modules.MENTION;
		String me = context.computeOnClient(minecraft -> minecraft.getUser().getName());
		UUID myId = context.computeOnClient(minecraft -> minecraft.getUser().getProfileId());
		String called = "tellraw @a {\"text\":\"Other: hey " + me + "\"}";
		int dingsAtStart = mention.dings();
		int notesAtStart = mention.notes();

		// 기본값은 새로 만든 모듈에서 본다. 설정 파일에는 음량과 "서버 메시지도 확인"이 이 순서로 들어간다.
		MentionModule fresh = new MentionModule();
		check(!fresh.isEnabled() && exactly(fresh.volume.get(), 30.0) && fresh.system.get(), "멘션 알림의 기본값이 다릅니다: " + fresh.toJson());
		check(List.copyOf(fresh.toJson().getAsJsonObject("settings").keySet()).equals(List.of("mention_volume", "mention_system")), "멘션 알림의 설정 목록이 다릅니다: " + fresh.toJson());
		check(mention.toJson().equals(fresh.toJson()), "앞 검사가 멘션 알림을 기본 상태가 아닌 채로 두고 끝났습니다: " + mention.toJson());

		// 낱말 경계: 닉네임 앞뒤에 닉네임에 쓰는 글자(영문, 숫자, 밑줄)가 붙어 있으면 다른 낱말이다. 대소문자는 가리지 않는다.
		for (String text : List.of("x" + me, me + "x", me + "_2", "9" + me)) {
			check(!MentionModule.mentions(text, me), "닉네임이 다른 낱말의 일부인데 불린 것으로 봤습니다: " + text);
		}

		for (String text : List.of(me, me.toUpperCase(Locale.ROOT), me.toLowerCase(Locale.ROOT), "@" + me, me + "님", "(" + me + ")", "hi " + me + ", yo", "x" + me + " " + me)) {
			check(MentionModule.mentions(text, me), "닉네임이 낱말로 나왔는데 불린 것으로 보지 않았습니다: " + text);
		}

		check(!MentionModule.mentions("hi " + me, ""), "닉네임이 비어 있는데 불린 것으로 봤습니다");

		// 꺼져 있으면 닉네임이 나와도 울리지 않는다.
		expectQuietLine(context, server, called, me, "모듈이 꺼져 있는데 울렸습니다");

		// 켜면 울린다. 첫 음은 바로 내고, 둘째 음은 조금 뒤에 첫 음과 같은 음량으로 낸다 (그 사이에 음량 설정을 바꿔도).
		context.runOnClient(minecraft -> mention.setEnabled(true));
		server.runCommand(called);
		awaitDing(context, dingsAtStart, "모듈을 켰는데 닉네임이 든 서버 줄에 울리지 않았습니다");
		check(mention.notes() == notesAtStart + 1 && Math.abs(mention.lastVolume() - 0.3F) < 0.001F,
			"울린 직후에는 기본 음량(30%)으로 첫 음만 나 있어야 합니다: 음 " + (mention.notes() - notesAtStart) + "개, 음량 " + mention.lastVolume());
		context.runOnClient(minecraft -> mention.volume.set(50.0));
		context.waitTicks(MentionModule.SECOND_NOTE_TICKS + 1);
		check(mention.notes() == notesAtStart + 2 && Math.abs(mention.lastVolume() - 0.3F) < 0.001F,
			"둘째 음이 나지 않았거나 첫 음과 음량이 다릅니다: 음 " + (mention.notes() - notesAtStart) + "개, 음량 " + mention.lastVolume());
		context.waitTicks(MentionModule.COOLDOWN_TICKS + 1);
		expectDing(context, () -> server.runCommand(called), "두 번째로 닉네임이 불렸는데 울리지 않았습니다");
		check(Math.abs(mention.lastVolume() - 0.5F) < 0.001F, "음량을 50% 로 바꿨는데 그 음량으로 울리지 않았습니다: " + mention.lastVolume());
		context.runOnClient(minecraft -> mention.volume.reset());

		// 줄의 글자는 화면에 그려지는 대로 읽는다. 그릴 때는 글 속의 § 와 그 뒤 한 글자가 (색 코드가 아니어도) 빠진다.
		// 색 코드가 붙은 닉네임: 닉네임만 남는다 (색 코드를 떼지 않으면 "f닉네임" 으로 보여서 다른 낱말이 된다).
		expectDing(context, () -> server.runCommand("tellraw @a {\"text\":\"\\u00a7f" + me + "\\u00a77: hi\"}"), "색 코드가 붙은 닉네임에 울리지 않았습니다");
		// 옛 방식으로 적은 16진 색(§x 와, § 를 하나씩 붙인 숫자 여섯 개)이 붙은 닉네임: §x 도 빠져서 닉네임만 남는다.
		expectDing(context, () -> server.runCommand("tellraw @a {\"text\":\"\\u00a7x\\u00a7f\\u00a7f\\u00a70\\u00a70\\u00a70\\u00a70" + me + ": hi\"}"), "16진 색 코드가 붙은 닉네임에 울리지 않았습니다");
		// § 바로 뒤에 닉네임을 적은 줄: 닉네임의 첫 글자가 § 와 함께 빠져서 화면에는 닉네임이 없다.
		expectQuietLine(context, server, "tellraw @a {\"text\":\"hey \\u00a7" + me + "\"}", me, "§ 가 닉네임의 첫 글자를 삼켜서 화면에는 닉네임이 없는 줄에 울렸습니다");

		// 닉네임이 든 줄이 한꺼번에 와도 한 번만 울린다. 다시 울리기까지의 시간이 지나면 또 울린다.
		context.runOnClient(minecraft -> minecraft.gui.hud.getChat().clearMessages(false));
		expectDing(context, () -> server.runOnServer(minecraftServer -> {
			minecraftServer.getCommands().performPrefixedCommand(minecraftServer.createCommandSourceStack(), called);
			minecraftServer.getCommands().performPrefixedCommand(minecraftServer.createCommandSourceStack(), called);
		}), "닉네임이 든 줄이 연달아 둘 왔을 때 한 번 울리지 않았습니다");
		check(linesNaming(context, me) == 2, "연달아 보낸 두 줄이 다 오지 않아서 검사할 수 없습니다: " + chatMessages(context));
		expectDing(context, () -> server.runCommand(called), "다시 울리기까지의 시간이 지났는데 울리지 않았습니다");

		// 바닐라의 안내 줄(접속, 사망, 발전 과제, 관리자에게 보이는 명령어 결과)은 닉네임이 있어도 울리지 않는다. 번역 키로 온 줄이라도 채팅 형식이면 울린다.
		for (String notice : List.of(
			"{\"translate\":\"multiplayer.player.joined\",\"with\":[\"" + me + "\"]}",
			"{\"translate\":\"death.attack.player\",\"with\":[\"" + me + "\",\"Other\"]}",
			"{\"translate\":\"chat.type.advancement.task\",\"with\":[\"" + me + "\",\"Stone Age\"]}",
			"{\"translate\":\"chat.type.admin\",\"with\":[\"Other\",\"gave " + me + " an item\"]}")) {
			expectQuietLine(context, server, "tellraw @a " + notice, me, "바닐라 안내 줄에 울렸습니다 " + notice);
		}

		expectDing(context, () -> server.runCommand("tellraw @a {\"translate\":\"chat.type.text\",\"with\":[\"Other\",\"hey " + me + "\"]}"), "채팅 형식(chat.type.text)으로 온 서버 줄에 울리지 않았습니다");

		// 액션바(핫바 위에 뜨는 줄)는 채팅이 아니다. 26.3 은 액션바를 handleOverlay 로 받고, handleSystemMessage 의 둘째 값은 서버에서 온 줄인지다
		// (이 아래에서 채팅창에 넣는 줄은 서버가 보낸 줄로 넣는다).
		expectQuiet(() -> context.runOnClient(minecraft -> minecraft.gui.chatListener().handleOverlay(Component.literal(me))), "액션바에 뜨는 줄에 울렸습니다");

		// 내가 한 채팅: 돌아온 줄에 내 닉네임이 있지만(줄 앞의 "<닉네임>" 과 내용) 보낸 사람이 나라서 울리지 않는다.
		int beforeOwnChat = mention.dings();
		context.runOnClient(minecraft -> {
			minecraft.gui.hud.getChat().clearMessages(false);
			minecraft.player.connection.sendChat("hello " + me);
		});
		context.waitTicks(20);
		check(chatMessages(context).stream().anyMatch(line -> line.endsWith("<" + me + "> hello " + me)), "보낸 채팅이 20틱 안에 돌아오지 않아서 검사할 수 없습니다: " + chatMessages(context));
		check(mention.dings() == beforeOwnChat, "내가 한 채팅에 울렸습니다: 울린 횟수 " + beforeOwnChat + " → " + mention.dings());
		// 내 채팅이 돌아왔으므로 "보낸 직후"는 거기서 끝났다. 이어서 오는 서버 줄은 다른 사람의 것이다.
		expectDing(context, () -> server.runCommand(called), "내 채팅이 돌아온 뒤에 온 서버 줄에 울리지 않았습니다");

		// 보낸 직후 규칙 (채팅을 서버 메시지로 바꿔 보내는 서버): 무언가를 보낸 뒤 처음 오는 닉네임 줄 하나만 내 것으로 본다.
		context.runOnClient(minecraft -> mention.onSent());
		expectQuietLine(context, server, called, me, "내가 보낸 직후에 온 첫 서버 줄에 울렸습니다");
		expectDing(context, () -> server.runCommand(called), "내가 보낸 직후에 온 둘째 서버 줄에 울리지 않았습니다");
		// 보낸 지 오래됐으면 내 것으로 보지 않는다.
		context.runOnClient(minecraft -> mention.onSent());
		context.waitTicks(MentionModule.OWN_ECHO_TICKS + 1);
		expectDing(context, () -> server.runCommand(called), "보낸 지 한참 지나서 온 서버 줄에 울리지 않았습니다");

		// 실제로 채팅이나 명령어를 보내도 같다 (보내기 이벤트가 모듈에 이어져 있다). 보낸 그 자리에서 닉네임 줄을 받게 해서, 돌아오는 내 채팅보다 먼저 오게 한다.
		// 뒤따라 오는 줄(돌아온 내 채팅, /list 의 결과)에도 내 닉네임이 있지만 내가 보낸 사람이거나 명령어 결과라서 울리지 않는다.
		for (String sent : List.of("hello", "/list")) {
			int beforeSent = mention.dings();
			context.runOnClient(minecraft -> {
				minecraft.gui.hud.getChat().clearMessages(false);

				if (sent.startsWith("/")) {
					minecraft.player.connection.sendCommand(sent.substring(1));
				} else {
					minecraft.player.connection.sendChat(sent);
				}

				minecraft.gui.chatListener().handleSystemMessage(Component.literal("Other: hey " + me), true);
			});
			context.waitTicks(20);
			check(linesNaming(context, me) == 2, "\"" + sent + "\" 을 보낸 뒤 따라오는 줄이 20틱 안에 오지 않아서 검사할 수 없습니다: " + chatMessages(context));
			check(mention.dings() == beforeSent, "\"" + sent + "\" 을 보낸 직후에 온 닉네임 줄이나 뒤따라 온 줄에 울렸습니다: 울린 횟수 " + beforeSent + " → " + mention.dings());
			expectDing(context, () -> server.runCommand(called), "\"" + sent + "\" 을 보낸 뒤 둘째로 온 닉네임 줄에 울리지 않았습니다");
		}

		// 보낸 사람을 아는 채팅 (모듈의 처리 함수를 바로 부른다): 다른 사람이 내 닉네임을 부르면 울리고, 부르지 않았거나 보낸 사람이 나면 울리지 않는다.
		GameProfile other = new GameProfile(UUID.randomUUID(), "Other");
		Component calling = Component.literal("<Other> hey " + me);
		expectDing(context, () -> context.runOnClient(minecraft -> mention.onPlayerChat(calling, other)), "다른 사람이 닉네임을 불렀는데 울리지 않았습니다");
		expectQuiet(() -> context.runOnClient(minecraft -> mention.onPlayerChat(Component.literal("<Other> hello"), other)), "닉네임이 없는 채팅에 울렸습니다");
		expectQuiet(() -> context.runOnClient(minecraft -> mention.onPlayerChat(Component.literal("<" + me + "> hey " + me), new GameProfile(myId, me))), "보낸 사람이 나인 채팅에 울렸습니다");
		// 보낸 사람 없이 온 채팅은 서버 메시지처럼 다룬다.
		expectDing(context, () -> context.runOnClient(minecraft -> mention.onPlayerChat(calling, null)), "보낸 사람 없이 온 채팅에 울리지 않았습니다");

		// "서버 메시지도 확인"을 끄면 보낸 사람을 아는 채팅에만 울린다.
		context.runOnClient(minecraft -> mention.system.set(false));
		expectQuietLine(context, server, called, me, "\"서버 메시지도 확인\"을 껐는데 서버 줄에 울렸습니다");
		expectQuiet(() -> context.runOnClient(minecraft -> mention.onPlayerChat(calling, null)), "\"서버 메시지도 확인\"을 껐는데 보낸 사람 없이 온 채팅에 울렸습니다");
		expectDing(context, () -> context.runOnClient(minecraft -> mention.onPlayerChat(calling, other)), "\"서버 메시지도 확인\"을 껐더니 다른 사람의 채팅에도 울리지 않습니다");
		context.runOnClient(minecraft -> mention.system.reset());

		// 숨긴 사람의 줄: 바닐라는 시스템 메시지에 처음 나오는 "<이름>" 이 숨기거나 차단한 사람이면 그 줄을 채팅창에 올리지 않는다
		// (채팅 설정 "일치하는 이름 숨기기"가 켜져 있을 때). 올라오지 않은 줄에는 울리지 않는다.
		UUID hiddenId = UUID.randomUUID();
		Component fromHidden = Component.literal("<Hidden> hey " + me);
		boolean hideMatchedNames = context.computeOnClient(minecraft -> minecraft.options.hideMatchedNames().get());
		context.runOnClient(minecraft -> {
			minecraft.getPlayerSocialManager().addPlayer(new PlayerInfo(new GameProfile(hiddenId, "Hidden"), false));
			minecraft.getPlayerSocialManager().hidePlayer(hiddenId);
			minecraft.options.hideMatchedNames().set(true);
			minecraft.gui.hud.getChat().clearMessages(false);
		});
		expectQuiet(() -> context.runOnClient(minecraft -> minecraft.gui.chatListener().handleSystemMessage(fromHidden, true)), "바닐라가 채팅창에 올리지 않는 숨긴 사람의 줄에 울렸습니다");
		check(linesNaming(context, me) == 0, "바닐라가 숨긴 사람의 줄을 채팅창에 올려서 검사할 수 없습니다: " + chatMessages(context));
		// 보낸 사람 없이 오는 채팅 패킷(서버의 /say)은 바닐라가 이름을 보지 않고 올린다. 같은 글이라도 채팅창에 올라오고, 울린다.
		expectDing(context, () -> server.runCommand("say <Hidden> hey " + me), "보낸 사람 없이 온 채팅은 바닐라가 숨기지 않는데 울리지 않았습니다");
		check(linesNaming(context, me) == 1, "숨긴 사람의 이름을 적어 /say 로 한 말이 채팅창에 올라오지 않았습니다: " + chatMessages(context));
		// "일치하는 이름 숨기기"를 끄면 바닐라가 숨긴 사람의 줄도 올리고, 울린다.
		context.runOnClient(minecraft -> minecraft.options.hideMatchedNames().set(false));
		expectDing(context, () -> context.runOnClient(minecraft -> minecraft.gui.chatListener().handleSystemMessage(fromHidden, true)), "\"일치하는 이름 숨기기\"를 껐는데 숨긴 사람의 줄에 울리지 않았습니다");
		check(linesNaming(context, me) == 2, "\"일치하는 이름 숨기기\"를 껐는데 숨긴 사람의 줄이 채팅창에 올라오지 않았습니다: " + chatMessages(context));
		// 되돌린다: 설정, 숨김, 그리고 소셜 관리자가 기억한 이름.
		context.runOnClient(minecraft -> {
			minecraft.options.hideMatchedNames().set(hideMatchedNames);
			minecraft.getPlayerSocialManager().showPlayer(hiddenId);
			forgetDiscoveredName(minecraft.getPlayerSocialManager(), "Hidden");
		});
		check(context.computeOnClient(minecraft -> !minecraft.getPlayerSocialManager().isHidden(hiddenId) && minecraft.getPlayerSocialManager().getDiscoveredUUID("Hidden").equals(Util.NIL_UUID)),
			"숨긴 사람 검사가 소셜 관리자에 남긴 것을 지우지 못했습니다");

		// 채팅 설정이 "숨김"이면 채팅창이 그려지지 않는다. 보이지 않는 줄에는 서버 줄에도, 다른 사람의 채팅에도 울리지 않는다.
		// 설정은 클라이언트 작업 하나 안에서 바꿨다가 되돌린다. 저장하지 않으므로 서버에는 알려지지 않는다.
		int beforeHiddenChat = mention.dings();
		List<Integer> heardWhileHidden = context.computeOnClient(minecraft -> {
			ChatVisiblity visibility = minecraft.options.chatVisibility().get();
			minecraft.options.chatVisibility().set(ChatVisiblity.HIDDEN);
			minecraft.gui.chatListener().handleSystemMessage(Component.literal("Other: hey " + me), true);
			int afterServerLine = mention.dings();
			mention.onPlayerChat(calling, other);
			minecraft.options.chatVisibility().set(visibility);
			return List.of(afterServerLine, mention.dings());
		});
		check(heardWhileHidden.get(0) == beforeHiddenChat, "채팅을 숨겨 뒀는데 서버 줄에 울렸습니다: 울린 횟수 " + beforeHiddenChat + " → " + heardWhileHidden.get(0));
		check(heardWhileHidden.get(1).equals(heardWhileHidden.get(0)), "채팅을 숨겨 뒀는데 다른 사람의 채팅에 울렸습니다: 울린 횟수 " + heardWhileHidden.get(0) + " → " + heardWhileHidden.get(1));

		// 서버가 /say 로 한 말: 보낸 사람 없는 채팅 패킷으로 와서 서버 메시지처럼 다룬다. 채팅 설정이 되돌아와 있으니 채팅창에 올라오고, 울린다.
		context.runOnClient(minecraft -> minecraft.gui.hud.getChat().clearMessages(false));
		expectDing(context, () -> server.runCommand("say hey " + me), "서버가 /say 로 한 말에 울리지 않았습니다");
		check(linesNaming(context, me) == 1, "서버가 /say 로 한 말이 채팅창에 올라오지 않았습니다: " + chatMessages(context));

		// 꺼져 있는 동안에도 다시 울리기까지의 시간은 흐른다: 울린 직후에 껐다가 그 시간이 지나서 켜면 바로 울린다.
		int beforeOff = mention.dings();
		server.runCommand(called);
		awaitDing(context, beforeOff, "모듈을 끄기 전의 서버 줄에 울리지 않았습니다");
		context.runOnClient(minecraft -> mention.setEnabled(false));
		context.waitTicks(MentionModule.COOLDOWN_TICKS + 1);
		context.runOnClient(minecraft -> mention.setEnabled(true));
		expectDing(context, () -> server.runCommand(called), "모듈을 꺼 둔 동안 다시 울리기까지의 시간이 흐르지 않았습니다");

		int dings = mention.dings() - dingsAtStart;
		int notes = mention.notes() - notesAtStart;
		check(notes == dings * 2, "한 번 울릴 때마다 두 음을 내야 합니다: " + dings + "번 울리고 음 " + notes + "개");

		// 설정 화면: 음량과 "서버 메시지도 확인". 커서는 구석으로 치워 둔다.
		context.runOnClient(minecraft -> minecraft.gui.hud.getChat().clearMessages(false));
		input.setCursorPos(2, 2);
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.MENTION));
		context.takeScreenshot("settings-mention");
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);

		context.runOnClient(minecraft -> {
			mention.resetSettings();
			mention.setEnabled(false);
		});
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 멘션 알림 — 닉네임 {} 으로 검사했습니다. {}번 울리고 음 {}개를 냈습니다", me, dings, notes);
	}
}
