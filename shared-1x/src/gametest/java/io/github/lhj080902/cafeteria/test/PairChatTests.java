package io.github.lhj080902.cafeteria.test;

import com.mojang.authlib.GameProfile;
import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.gui.ModuleSettingsScreen;
import io.github.lhj080902.cafeteria.module.MentionModule;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.Util;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.ChatVisiblity;
import org.lwjgl.glfw.GLFW;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import static io.github.lhj080902.cafeteria.test.ChatTests.*;
import static io.github.lhj080902.cafeteria.test.Checks.*;

/**
 * 1.20.1 과 1.21.4 가 함께 쓰는 게임 테스트: 한글 채팅, 채팅 복사, 채팅 검색 입력, 채팅 들여쓰기와 크기 슬라이더, 멘션 알림.
 * 네 판이 같은 것은 shared 의 ChatTests 에, 26.x 는 shared-26 의 같은 이름 클래스에 있다.
 * 판마다 있는 CafeteriaClientGameTest.runTest 가 그 판의 차례대로 부른다.
 */
final class PairChatTests {
	private PairChatTests() {
	}

	/** 한글 채팅: 채팅창에서 한/영 키로 바꾸고 영문 자판으로 치면 한글이 들어간다. 지우기는 조합 중인 글자를 한 단계씩 되돌린다. */
	static void testKoreanChat(ClientGameTestContext context, TestInput input) {
		check(Modules.KOREAN_CHAT.isEnabled() && !Modules.KOREAN_CHAT.isKorean(), "한글 채팅은 켜져 있고 영문에서 시작해야 합니다");
		context.setScreen(() -> new ChatScreen(""));
		input.pressKey(GLFW.GLFW_KEY_RIGHT_ALT);
		check(Modules.KOREAN_CHAT.isKorean(), "오른쪽 Alt 로 한글로 바뀌지 않았습니다");
		input.typeChars("dkssudgktpdy");
		check(chatInput(context).equals("안녕하세요"), "한글로 친 채팅이 다릅니다: " + chatInput(context));
		input.pressKey(GLFW.GLFW_KEY_BACKSPACE);
		check(chatInput(context).equals("안녕하세ㅇ"), "지우기가 조합 중인 글자를 되돌리지 않았습니다: " + chatInput(context));
		input.typeChars(" 1");
		context.takeScreenshot("korean-chat");

		// 실제 키보드처럼 글자마다 "키 눌림" 다음 "글자 입력"이 와도 조합된다 (키 눌림이 조합을 끊으면 ㅇㅏㄴ 처럼 낱자로 나온다).
		context.runOnClient(minecraft -> {
			for (var child : minecraft.screen.children()) {
				if (child instanceof net.minecraft.client.gui.components.EditBox box) {
					box.setValue("");
				}
			}
		});

		for (char key : "dkssud".toCharArray()) {
			input.pressKey(GLFW.GLFW_KEY_A + (key - 'a'));
			input.typeChar(key);
		}

		check(chatInput(context).equals("안녕"), "키 눌림과 글자 입력이 함께 오면 조합이 끊깁니다: " + chatInput(context));
		// 쌍자음은 Shift 로만: Caps Lock 처럼 Shift 없이 대문자가 와도 예사소리, Shift 를 누르고 소문자가 와도 쌍자음.
		input.typeChars(" Rk");
		input.holdShift();
		input.typeChars("r");
		input.releaseShift();
		input.typeChars("k");
		check(chatInput(context).equals("안녕 가까"), "쌍자음이 Shift 가 아니라 대소문자로 정해집니다: " + chatInput(context));
		context.runOnClient(minecraft -> {
			for (var child : minecraft.screen.children()) {
				if (child instanceof net.minecraft.client.gui.components.EditBox box) {
					box.setValue("안녕");
				}
			}
		});
		// 한/영 키(스캔코드로만 오는 경우)로도 바뀐다.
		input.pressKey(InputConstants.Type.SCANCODE.getOrCreate(0xF2));
		check(!Modules.KOREAN_CHAT.isKorean(), "한/영 키(스캔코드)로 영문으로 바뀌지 않았습니다");
		input.pressKey(InputConstants.Type.SCANCODE.getOrCreate(0xF2));
		check(Modules.KOREAN_CHAT.isKorean(), "한/영 키(스캔코드)로 한글로 바뀌지 않았습니다");
		context.runOnClient(minecraft -> {
			for (var child : minecraft.screen.children()) {
				if (child instanceof net.minecraft.client.gui.components.EditBox box) {
					box.setValue("안녕하세ㅇ 1");
				}
			}
		});
		input.pressKey(GLFW.GLFW_KEY_RIGHT_ALT);
		check(!Modules.KOREAN_CHAT.isKorean(), "오른쪽 Alt 로 영문으로 바뀌지 않았습니다");
		input.typeChars("ab");
		check(chatInput(context).equals("안녕하세ㅇ 1ab"), "영문으로 바꾼 뒤의 채팅이 다릅니다: " + chatInput(context));
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.screen == null);

		// 채팅창이 닫혀 있어도(게임 중) 한/영 키가 먹는다. 한글 상태여도 움직임 키는 그대로 먹는다.
		input.pressKey(GLFW.GLFW_KEY_RIGHT_ALT);
		check(Modules.KOREAN_CHAT.isKorean(), "게임 중에 오른쪽 Alt 로 한글로 바뀌지 않았습니다");
		input.holdKey(options -> options.keyUp);
		context.waitTicks(2);
		boolean moving = context.computeOnClient(minecraft -> minecraft.options.keyUp.isDown());
		input.releaseKey(options -> options.keyUp);
		check(moving, "한글 상태에서 앞으로 가기 키가 먹지 않았습니다");
		input.pressKey(GLFW.GLFW_KEY_RIGHT_ALT);
		check(!Modules.KOREAN_CHAT.isKorean(), "게임 중에 오른쪽 Alt 로 영문으로 바뀌지 않았습니다");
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
			minecraft.gui.getChat().clearMessages(false);
			minecraft.gui.getChat().addMessage(Component.literal("<Alex> 위의 메시지"));
			minecraft.gui.getChat().addMessage(Component.literal(longMessage));
			minecraft.gui.getChat().addMessage(Component.literal(" Imtlol: <​ 안녕"));
			minecraft.keyboardHandler.setClipboard("복사 전");
		});
		context.setScreen(() -> new ChatScreen(""));
		context.runOnClient(minecraft -> minecraft.gui.getChat().resetChatScroll());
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
		context.waitFor(minecraft -> minecraft.screen == null);
		context.runOnClient(minecraft -> minecraft.gui.getChat().clearMessages(false));
	}

	/** 열린 채팅창에서 아래에서부터 line 번째 줄(줄바꿈된 줄 단위)의 왼쪽을 누른다. control 이면 Ctrl 을 누른 채로. */
	static void clickChatLine(ClientGameTestContext context, TestInput input, int line, boolean control) {
		if (control) {
			input.holdControl();
		}

		context.runOnClient(minecraft -> {
			ChatComponent chat = minecraft.gui.getChat();
			double scale = chat.getScale();
			int lineHeight = (int) (9.0 * (minecraft.options.chatLineSpacing().get() + 1.0));
			double y = minecraft.getWindow().getGuiScaledHeight() - 40.0 - (line + 0.5) * scale * lineHeight;
			minecraft.screen.mouseClicked(20.0 * scale, y, 0);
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
				List<?> list = (List<?>) field.get(minecraft.gui.getChat());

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
	 * 검색칸에 글자를 이어 치는 동안에는 찾지 않고, 3틱(0.15초) 멈추면 친 것을 한 번에 찾는다 (글자마다 찾으면 기록이 많을 때 칠 때마다 멈칫한다).
	 * Enter 를 치거나 다 지우면 기다리지 않는다. 기다리는 중에 창 크기가 바뀌면 친 글자로 이어서 찾고, 채팅을 닫으면 찾지 않는다.
	 */
	static void testChatSearchTyping(ClientGameTestContext context, TestInput input) {
		context.runOnClient(minecraft -> {
			ChatComponent chat = minecraft.gui.getChat();
			chat.clearMessages(false);
			chat.addMessage(Component.literal("<Alex> typing one"));
			chat.addMessage(Component.literal("<Steve> typing two"));
		});
		context.setScreen(() -> new ChatScreen(""));
		context.runOnClient(minecraft -> minecraft.screen.setFocused(searchBar(minecraft)));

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
		input.pressKey(GLFW.GLFW_KEY_ENTER);
		check(Modules.CHAT_SEARCH.query().equals("typing one") && chatLineTexts(context).size() == 1 && context.computeOnClient(minecraft -> minecraft.screen instanceof ChatScreen),
			"검색칸에서 Enter 를 눌렀는데 바로 찾지 않았습니다: '" + Modules.CHAT_SEARCH.query() + "', " + chatLineTexts(context));

		// 다 지우면 바로 풀린다.
		input.holdControl();
		input.pressKey(GLFW.GLFW_KEY_A);
		input.releaseControl();
		input.pressKey(GLFW.GLFW_KEY_BACKSPACE);
		check(!Modules.CHAT_SEARCH.filtering() && chatLineTexts(context).size() == 2, "검색칸을 다 지웠는데 바로 풀리지 않았습니다: '" + Modules.CHAT_SEARCH.query() + "', " + chatLineTexts(context));

		// 기다리는 중에 창 크기가 바뀌어도 친 글자는 남고, 멈추면 찾는다.
		input.typeChars("two");
		context.runOnClient(minecraft -> minecraft.screen.resize(minecraft, minecraft.getWindow().getGuiScaledWidth(), minecraft.getWindow().getGuiScaledHeight()));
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
		context.runOnClient(minecraft -> minecraft.gui.getChat().clearMessages(false));
	}

	/** 채팅 화면이 화면 좌표 (x, y) 의 채팅 글자 모양을 찾는 메서드(바닐라 getComponentStyleAt)의 결과. 글자가 없으면 null. (이름이 환경마다 달라서 형식으로 찾는다.) */
	static net.minecraft.network.chat.Style componentStyleAt(net.minecraft.client.gui.screens.Screen screen, double x, double y) {
		for (Method method : ChatScreen.class.getDeclaredMethods()) {
			if (method.getReturnType() == net.minecraft.network.chat.Style.class && Arrays.equals(method.getParameterTypes(), new Class<?>[] {double.class, double.class})) {
				try {
					method.setAccessible(true);
					return (net.minecraft.network.chat.Style) method.invoke(screen, x, y);
				} catch (ReflectiveOperationException e) {
					throw new AssertionError("채팅 글자 모양을 찾지 못했습니다", e);
				}
			}
		}

		throw new AssertionError("채팅 화면에서 글자 모양을 찾는 메서드를 찾지 못했습니다");
	}

	/** 채팅창에 보이는 줄(줄바꿈된 줄 단위). 맨 아래 줄부터. (필드 이름이 환경마다 달라서 형식으로 찾는다.) */
	static List<GuiMessage.Line> chatLines(Minecraft minecraft) {
		List<GuiMessage.Line> result = new ArrayList<>();

		try {
			for (Field field : ChatComponent.class.getDeclaredFields()) {
				if (!List.class.isAssignableFrom(field.getType())) {
					continue;
				}

				field.setAccessible(true);

				for (Object entry : (List<?>) field.get(minecraft.gui.getChat())) {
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

	/** 채팅창 맨 아래 lines 줄이 차지하는 스크린샷 픽셀 범위 {왼쪽, 위, 오른쪽, 아래}. */
	static int[] chatLinesArea(Minecraft minecraft, int lines) {
		ChatComponent chat = minecraft.gui.getChat();
		double scale = chat.getScale();
		double guiScale = minecraft.getWindow().getGuiScale();
		int lineHeight = (int) (9.0 * (minecraft.options.chatLineSpacing().get() + 1.0));
		double bottom = Math.floor((minecraft.getWindow().getGuiScaledHeight() - 40) / scale) * scale;
		double top = bottom - lines * lineHeight * scale;
		return new int[] {0, (int) Math.ceil(top * guiScale), (int) ((chat.getWidth() + 12) * guiScale), (int) Math.floor(bottom * guiScale)};
	}

	/** 채팅 시간을 붙인 긴 메시지: 넘어간 줄은 시간 아래가 아니라 본문 첫 글자 아래(시간 폭만큼 띄움)에서 시작한다. */
	static void testChatIndent(ClientGameTestContext context) {
		List<String> lines = context.computeOnClient(minecraft -> {
			minecraft.gui.getChat().clearMessages(false);
			minecraft.gui.getChat().addMessage(Component.literal("긴 채팅 줄바꿈 들여쓰기 확인 ".repeat(12).strip()));
			List<String> result = new ArrayList<>();

			try {
				for (Field field : ChatComponent.class.getDeclaredFields()) {
					if (!List.class.isAssignableFrom(field.getType())) {
						continue;
					}

					field.setAccessible(true);
					List<?> list = (List<?>) field.get(minecraft.gui.getChat());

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
		context.runOnClient(minecraft -> minecraft.gui.getChat().clearMessages(false));
	}

	/** 채팅창을 비우고 메시지 하나를 넣은 뒤, 그 메시지가 채팅창에서 몇 줄로 나뉘었는지 돌려준다. (필드 이름이 환경마다 달라서 형식으로 찾는다.) */
	static int chatLines(ClientGameTestContext context, String text) {
		return context.computeOnClient(minecraft -> {
			ChatComponent chat = minecraft.gui.getChat();
			chat.clearMessages(false);
			chat.addMessage(Component.literal(text));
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

	/** 채팅의 (x, y) 자리에 있는 글자에 달린 클릭 명령. 없으면 null. 메서드 이름이 환경마다 달라서 형식(Style 을 돌려주고 double 두 개를 받는)으로 찾는다. */
	static String chatClickValueAt(ClientGameTestContext context, double x, double y) {
		try {
			return context.computeOnClient(minecraft -> {
				for (Method method : ChatComponent.class.getDeclaredMethods()) {
					if (method.getReturnType() == net.minecraft.network.chat.Style.class && java.util.Arrays.equals(method.getParameterTypes(), new Class<?>[] {double.class, double.class})) {
						method.setAccessible(true);
						net.minecraft.network.chat.Style style = (net.minecraft.network.chat.Style) method.invoke(minecraft.gui.getChat(), x, y);
						return style == null || style.getClickEvent() == null ? null : style.getClickEvent().getValue();
					}
				}

				throw new AssertionError("채팅에서 글자 스타일을 찾는 메서드가 없습니다");
			});
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("채팅에서 글자 스타일을 읽을 수 없습니다", e);
		}
	}

	/** 채팅 크기 슬라이더를 끄는 동안에는 채팅을 다시 줄바꿈하지 않고, 놓으면 한 번만 한다 (무한 채팅이 만 개쯤 쌓이면 한 번에 0.1초가 걸린다). */
	static void testChatScaleSlider(ClientGameTestContext context, TestInput input) {
		context.runOnClient(minecraft -> {
			minecraft.gui.getChat().clearMessages(false);
			minecraft.gui.getChat().addMessage(Component.literal("크기 슬라이더"));
		});
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.CHAT));
		context.waitTicks(3);
		// 창 좌표의 슬라이더 {왼쪽, 세로 가운데, 폭}
		double[] slider = context.computeOnClient(minecraft -> {
			double scale = (double) minecraft.getWindow().getScreenWidth() / minecraft.getWindow().getGuiScaledWidth();

			for (var child : minecraft.screen.children()) {
				if (child instanceof net.minecraft.client.gui.components.AbstractSliderButton found) {
					return new double[] {found.getX() * scale, (found.getY() + found.getHeight() / 2.0) * scale, found.getWidth() * scale};
				}
			}

			throw new AssertionError("채팅의 설정 화면에 크기 슬라이더가 없습니다");
		});
		GuiMessage.Line before = chatLineObjects(context).get(0);
		double scaleBefore = Modules.CHAT.scale.get();
		input.setCursorPos(slider[0] + slider[2] * 0.4, slider[1]);
		input.holdMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);

		for (int i = 1; i <= 10; i++) {
			input.setCursorPos(slider[0] + slider[2] * (0.4 + i * 0.03), slider[1]);
			context.waitTick();
			check(chatLineObjects(context).get(0) == before, "크기 슬라이더를 끄는 중에 채팅을 다시 줄바꿈했습니다 (" + i + "번째 움직임)");
		}

		check(Math.abs(Modules.CHAT.scale.get() - scaleBefore) > 0.1, "크기 슬라이더가 움직이지 않아 이 검사가 뜻이 없습니다: " + scaleBefore + " → " + Modules.CHAT.scale.get());
		input.releaseMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		context.waitTicks(2);
		GuiMessage.Line after = chatLineObjects(context).get(0);
		check(after != before, "크기 슬라이더를 놓았는데 채팅을 새 크기로 다시 줄바꿈하지 않았습니다");
		context.waitTicks(3);
		check(chatLineObjects(context).get(0) == after, "크기 슬라이더를 놓은 뒤 채팅을 여러 번 다시 줄바꿈했습니다");
		context.setScreen(() -> null);
		context.runOnClient(minecraft -> {
			Modules.CHAT.scale.reset();
			minecraft.gui.getChat().clearMessages(false);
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
		context.runOnClient(minecraft -> minecraft.gui.getChat().clearMessages(false));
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

		// 액션바(핫바 위에 뜨는 줄)는 채팅이 아니다.
		expectQuiet(() -> context.runOnClient(minecraft -> minecraft.getChatListener().handleSystemMessage(Component.literal(me), true)), "액션바에 뜨는 줄에 울렸습니다");

		// 내가 한 채팅: 돌아온 줄에 내 닉네임이 있지만(줄 앞의 "<닉네임>" 과 내용) 보낸 사람이 나라서 울리지 않는다.
		int beforeOwnChat = mention.dings();
		context.runOnClient(minecraft -> {
			minecraft.gui.getChat().clearMessages(false);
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
				minecraft.gui.getChat().clearMessages(false);

				if (sent.startsWith("/")) {
					minecraft.player.connection.sendCommand(sent.substring(1));
				} else {
					minecraft.player.connection.sendChat(sent);
				}

				minecraft.getChatListener().handleSystemMessage(Component.literal("Other: hey " + me), false);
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
			minecraft.gui.getChat().clearMessages(false);
		});
		expectQuiet(() -> context.runOnClient(minecraft -> minecraft.getChatListener().handleSystemMessage(fromHidden, false)), "바닐라가 채팅창에 올리지 않는 숨긴 사람의 줄에 울렸습니다");
		check(linesNaming(context, me) == 0, "바닐라가 숨긴 사람의 줄을 채팅창에 올려서 검사할 수 없습니다: " + chatMessages(context));
		// 보낸 사람 없이 오는 채팅 패킷(서버의 /say)은 바닐라가 이름을 보지 않고 올린다. 같은 글이라도 채팅창에 올라오고, 울린다.
		expectDing(context, () -> server.runCommand("say <Hidden> hey " + me), "보낸 사람 없이 온 채팅은 바닐라가 숨기지 않는데 울리지 않았습니다");
		check(linesNaming(context, me) == 1, "숨긴 사람의 이름을 적어 /say 로 한 말이 채팅창에 올라오지 않았습니다: " + chatMessages(context));
		// "일치하는 이름 숨기기"를 끄면 바닐라가 숨긴 사람의 줄도 올리고, 울린다.
		context.runOnClient(minecraft -> minecraft.options.hideMatchedNames().set(false));
		expectDing(context, () -> context.runOnClient(minecraft -> minecraft.getChatListener().handleSystemMessage(fromHidden, false)), "\"일치하는 이름 숨기기\"를 껐는데 숨긴 사람의 줄에 울리지 않았습니다");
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
			minecraft.getChatListener().handleSystemMessage(Component.literal("Other: hey " + me), false);
			int afterServerLine = mention.dings();
			mention.onPlayerChat(calling, other);
			minecraft.options.chatVisibility().set(visibility);
			return List.of(afterServerLine, mention.dings());
		});
		check(heardWhileHidden.get(0) == beforeHiddenChat, "채팅을 숨겨 뒀는데 서버 줄에 울렸습니다: 울린 횟수 " + beforeHiddenChat + " → " + heardWhileHidden.get(0));
		check(heardWhileHidden.get(1).equals(heardWhileHidden.get(0)), "채팅을 숨겨 뒀는데 다른 사람의 채팅에 울렸습니다: 울린 횟수 " + heardWhileHidden.get(0) + " → " + heardWhileHidden.get(1));

		// 서버가 /say 로 한 말: 보낸 사람 없는 채팅 패킷으로 와서 서버 메시지처럼 다룬다. 채팅 설정이 되돌아와 있으니 채팅창에 올라오고, 울린다.
		context.runOnClient(minecraft -> minecraft.gui.getChat().clearMessages(false));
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
		context.runOnClient(minecraft -> minecraft.gui.getChat().clearMessages(false));
		input.setCursorPos(2, 2);
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.MENTION));
		context.takeScreenshot("settings-mention");
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.screen == null);

		context.runOnClient(minecraft -> {
			mention.resetSettings();
			mention.setEnabled(false);
		});
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 멘션 알림 — 닉네임 {} 으로 검사했습니다. {}번 울리고 음 {}개를 냈습니다", me, dings, notes);
	}
}
