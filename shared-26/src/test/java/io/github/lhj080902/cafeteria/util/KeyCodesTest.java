package io.github.lhj080902.cafeteria.util;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.lhj080902.cafeteria.compat.Keys;
import org.junit.jupiter.api.Test;
import org.lwjgl.sdl.SDLScancode;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 설정 파일의 GLFW 키 값(1.21.4 형식)과 26.3(SDL) 키 값 사이의 변환.
 * 게임을 띄우지 않고 그 판(26.3, 26.4)의 InputConstants 이름 표만 쓴다. 기대값은 1.21.4·26.3 의 InputConstants 를 보고 손으로 옮겨 적었다 (26.4 의 값도 같다).
 */
class KeyCodesTest {
	@Test
	void keyboardFromGlfw() {
		// {GLFW, 26.3}: A, Esc, 오른쪽 Ctrl, 왼쪽 Alt, 오른쪽 Alt, F1, F12, F13, F24, F25(26.3 에 없음), 0, 1, Enter, 숫자패드 Enter,
		// 정하지 않음(-1), 이름 없는 코드 500
		int[][] keyboard = {{65, 4}, {256, 41}, {345, 228}, {342, 226}, {346, 230}, {290, 58}, {301, 69}, {302, 104},
			{313, 115}, {314, 0}, {48, 39}, {49, 30}, {257, 40}, {335, 88}, {-1, 0}, {500, 0}};

		for (int[] pair : keyboard) {
			assertEquals(pair[1], KeyCodes.fromGlfw(pair[0], false), "GLFW 키 " + pair[0]);
		}
	}

	@Test
	void mouseFromGlfw() {
		// {GLFW, 26.3}: 왼쪽, 오른쪽, 가운데, 엄지(key.mouse.4), key.mouse.8, 정하지 않음(-1), 이름 없는 버튼 8
		int[][] mouse = {{0, 1}, {1, 3}, {2, 2}, {3, 4}, {7, 8}, {-1, 0}, {8, 0}};

		for (int[] pair : mouse) {
			assertEquals(pair[1], KeyCodes.fromGlfw(pair[0], true), "GLFW 마우스 버튼 " + pair[0]);
		}
	}

	/** 1.21.4 의 addKey 129 줄(키보드 121, 마우스 8)이 모두 옮겨졌다. */
	@Test
	void tablesHaveAll1214Keys() {
		assertEquals(121, KeyCodes.GLFW_KEYBOARD.size());
		assertEquals(8, KeyCodes.GLFW_MOUSE.size());
	}

	/** 26.3 에서 읽은 키를 다시 저장하면 1.21.4 가 쓰던 값 그대로다 (키 없음과 F25 를 뺀 키보드 119 개, 마우스 8 개). */
	@Test
	void roundTripForEveryNamedKey() {
		assertEquals(119, roundTrip(KeyCodes.GLFW_KEYBOARD, false));
		assertEquals(8, roundTrip(KeyCodes.GLFW_MOUSE, true));
	}

	/** 표의 키마다 읽었다가 다시 저장한 값이 처음 값과 같은지 보고, 확인한 키 수를 돌려준다. */
	private static int roundTrip(Map<Integer, String> table, boolean mouse) {
		int checked = 0;

		for (Map.Entry<Integer, String> entry : table.entrySet()) {
			if (entry.getValue().equals("key.keyboard.unknown") || entry.getValue().equals("key.keyboard.f25")) {
				continue;
			}

			assertEquals(entry.getKey(), KeyCodes.toGlfw(KeyCodes.fromGlfw(entry.getKey(), mouse), mouse), entry.getValue());
			checked++;
		}

		return checked;
	}

	/**
	 * 공통 코드가 설정 파일의 키를 읽고 쓰는 길(compat 의 Keys.fromSaved, toSaved)로 표의 GLFW 값을 읽었다가 다시 저장해도 그대로다.
	 * 26.x 에 없는 F25 만 키 없음(-1)으로 저장된다.
	 */
	@Test
	void savedKeysRoundTripThroughKeys() {
		for (Map.Entry<Integer, String> entry : KeyCodes.GLFW_KEYBOARD.entrySet()) {
			int saved = entry.getKey();
			int expected = entry.getValue().equals("key.keyboard.f25") ? KeyCodes.GLFW_UNKNOWN : saved;
			assertEquals(expected, Keys.toSaved(Keys.fromSaved(saved, false), false), entry.getValue());
		}

		for (int saved : KeyCodes.GLFW_MOUSE.keySet()) {
			assertEquals(saved, Keys.toSaved(Keys.fromSaved(saved, true), true), "GLFW 마우스 버튼 " + saved);
		}

		// 매크로의 "키 없음" 비교에 쓰는 상수(컴파일할 때 박힌다)가 게임의 키 없음 값과 같다.
		assertEquals(InputConstants.UNKNOWN.getValue(), Keys.UNKNOWN);
	}

	@Test
	void onlyF25IsMissingIn263() {
		Set<String> missing = new HashSet<>();
		collectMissing(KeyCodes.GLFW_KEYBOARD, false, missing);
		collectMissing(KeyCodes.GLFW_MOUSE, true, missing);
		assertEquals(Set.of("key.keyboard.f25"), missing);
	}

	private static void collectMissing(Map<Integer, String> table, boolean mouse, Set<String> missing) {
		for (Map.Entry<Integer, String> entry : table.entrySet()) {
			if (!entry.getValue().equals("key.keyboard.unknown") && KeyCodes.fromGlfw(entry.getKey(), mouse) == InputConstants.UNKNOWN.getValue()) {
				missing.add(entry.getValue());
			}
		}
	}

	/** 26.3 에만 있는 키(한/영 LANG1)는 파일에 적을 수 없다. */
	@Test
	void keyWithoutGlfwName() {
		assertEquals(-1, KeyCodes.toGlfw(SDLScancode.SDL_SCANCODE_LANG1, false));   // 144
		assertFalse(KeyCodes.hasGlfw(SDLScancode.SDL_SCANCODE_LANG1, false));
	}

	/**
	 * 숫자패드 점과 메뉴 키는 이름이 아니라 실제 키로 잇는다. 26.3 에서 같은 이름의 키(keypad.decimal 220, menu 118)는
	 * 실제 키보드의 그 키가 아니다. 그 키는 SDL 이 KP_PERIOD(99), APPLICATION(101)으로 보낸다.
	 */
	@Test
	void samePhysicalKey() {
		// 읽기
		assertEquals(SDLScancode.SDL_SCANCODE_KP_PERIOD, KeyCodes.fromGlfw(330, false));
		assertEquals(SDLScancode.SDL_SCANCODE_APPLICATION, KeyCodes.fromGlfw(348, false));
		// 저장
		assertEquals(330, KeyCodes.toGlfw(SDLScancode.SDL_SCANCODE_KP_PERIOD, false));
		assertEquals(348, KeyCodes.toGlfw(SDLScancode.SDL_SCANCODE_APPLICATION, false));
		assertTrue(KeyCodes.hasGlfw(SDLScancode.SDL_SCANCODE_KP_PERIOD, false));
		assertTrue(KeyCodes.hasGlfw(SDLScancode.SDL_SCANCODE_APPLICATION, false));
		// 같은 이름의 26.3 키도 이름대로 저장된다.
		assertEquals(330, KeyCodes.toGlfw(SDLScancode.SDL_SCANCODE_KP_DECIMAL, false));
		assertEquals(348, KeyCodes.toGlfw(SDLScancode.SDL_SCANCODE_MENU, false));
	}

	/**
	 * 이름 표에 없는 26.3 값을 찾아도 바닐라의 키 목록은 바뀌지 않는다.
	 * 키보드 1~3 은 SDL 이 보내지 않는 값인데, 바닐라 getOrCreate 로 만들면 그 이름(key.keyboard.1 등)이 숫자 키 1~3 의 이름을 덮어쓴다.
	 */
	@Test
	void lookupsDoNotChangeVanillaKeys() {
		boolean has = KeyCodes.hasGlfw(1, false);
		int glfw = KeyCodes.toGlfw(1, false);

		assertEquals(InputConstants.KEY_1, InputConstants.getKey("key.keyboard.1").getValue(), "바닐라의 숫자 1 키");
		assertEquals(InputConstants.KEY_1, KeyCodes.fromGlfw(49, false), "파일의 숫자 1 키");
		assertFalse(has);
		assertEquals(KeyCodes.GLFW_UNKNOWN, glfw);
	}

	@Test
	void glfwModifiersFromSdl() {
		assertEquals(3, KeyCodes.glfwModifiers(InputConstants.MOD_CONTROL | InputConstants.MOD_SHIFT));
		assertEquals(4, KeyCodes.glfwModifiers(InputConstants.MOD_ALT));
		assertEquals(2, KeyCodes.glfwModifiers(0x40));   // 왼쪽 Ctrl 비트 하나만
		assertEquals(0, KeyCodes.glfwModifiers(InputConstants.MOD_SUPER | InputConstants.MOD_CAPS_LOCK | InputConstants.MOD_NUM_LOCK));
	}

	/**
	 * Review Focus 1: 1.21.4 가 만든 cafeteria.json 의 매크로 키를 26.3 이 읽고(fromGlfw), 26.3 이 저장한 값(toGlfw)을 1.21.4 가 다시 읽는다.
	 * 조합 키(F8+Ctrl 의 2, 1+Ctrl+Shift 의 3)는 메모리와 파일 모두 GLFW 비트라서 바꾸지 않는다.
	 */
	@Test
	void macroKeysBothDirections() {
		// {파일의 GLFW 값, 마우스(1)/키보드(0), 26.3 메모리 값, 26.3 이 저장하는 GLFW 값}
		int[][] macros = {
			{297, 0, InputConstants.KEY_F8, 297},
			{345, 0, InputConstants.KEY_RCONTROL, 345},
			{49, 0, InputConstants.KEY_1, 49},
			{3, 1, InputConstants.MOUSE_BUTTON_4, 3},
			{314, 0, 0, -1},   // F25: 26.3 에 없어서 키 없음
			{500, 0, 0, -1},   // 이름 없는 코드
			{-1, 0, 0, -1},    // 정하지 않음
		};

		for (int[] macro : macros) {
			boolean mouse = macro[1] == 1;
			assertEquals(macro[2], KeyCodes.fromGlfw(macro[0], mouse), "읽기: GLFW " + macro[0]);
			assertEquals(macro[3], KeyCodes.toGlfw(macro[2], mouse), "저장: 26.3 값 " + macro[2]);
		}
	}
}
