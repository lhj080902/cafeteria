package io.github.lhj080902.cafeteria.util;

import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.sdl.SDLScancode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;

/**
 * 설정 파일(cafeteria.json)의 GLFW 키 값과 26.3 의 키 값(키보드는 SDL 스캔코드, 마우스는 SDL 버튼 번호)을 서로 바꾼다.
 *
 * <p>설정 파일에는 1.21.4 와 같은 GLFW 코드를 적는다. 그래서 같은 파일을 1.21.4 와 26.3 사이에서 어느 쪽으로 옮겨도 같은 키다.
 * 바꿀 때는 키 이름(key.keyboard.*, key.mouse.*)을 거친다. GLFW 코드와 이름은 아래 표(1.21.4 InputConstants 의 이름 표를
 * 숫자 그대로 옮겨 적은 것)로, 이름과 26.3 값은 26.3 의 InputConstants 로 잇는다. 이름은 같은데 실제 키가 다른 키는
 * SAME_PHYSICAL_KEY 로 따로 잇는다. 이어 놓은 표는 클래스를 불러올 때 한 번 만든다.
 * 조합 키(Shift·Ctrl·Alt)는 메모리에서도 파일과 같은 GLFW 비트(GLFW_MOD_*)로 둔다. 26.3 이벤트의 조합 키는 glfwModifiers 로 바꾼다.
 */
public final class KeyCodes {
	/** 1.21.4(GLFW)의 "키 없음". 파일에 적는 값이다. 26.3 메모리의 키 없음은 InputConstants.UNKNOWN (값 0) 이다. */
	public static final int GLFW_UNKNOWN = -1;
	/** 조합 키 비트 (GLFW 값). InputConstants.MOD_* 는 SDL 마스크라서 값이 다르다. */
	public static final int GLFW_MOD_SHIFT = 1;
	public static final int GLFW_MOD_CONTROL = 2;
	public static final int GLFW_MOD_ALT = 4;

	// 게임 없이 도는 단위 테스트에서도 불러올 수 있게, CafeteriaClient 를 거치지 않고 같은 이름의 로거를 쓴다.
	private static final Logger LOGGER = LoggerFactory.getLogger("Cafeteria");

	/** 1.21.4 InputConstants$Type 의 키보드 이름 표 (addKey 121 줄, 숫자 그대로). GLFW 코드 → 이름. */
	static final Map<Integer, String> GLFW_KEYBOARD = Map.ofEntries(
		Map.entry(-1, "key.keyboard.unknown"),
		Map.entry(48, "key.keyboard.0"),
		Map.entry(49, "key.keyboard.1"),
		Map.entry(50, "key.keyboard.2"),
		Map.entry(51, "key.keyboard.3"),
		Map.entry(52, "key.keyboard.4"),
		Map.entry(53, "key.keyboard.5"),
		Map.entry(54, "key.keyboard.6"),
		Map.entry(55, "key.keyboard.7"),
		Map.entry(56, "key.keyboard.8"),
		Map.entry(57, "key.keyboard.9"),
		Map.entry(65, "key.keyboard.a"),
		Map.entry(66, "key.keyboard.b"),
		Map.entry(67, "key.keyboard.c"),
		Map.entry(68, "key.keyboard.d"),
		Map.entry(69, "key.keyboard.e"),
		Map.entry(70, "key.keyboard.f"),
		Map.entry(71, "key.keyboard.g"),
		Map.entry(72, "key.keyboard.h"),
		Map.entry(73, "key.keyboard.i"),
		Map.entry(74, "key.keyboard.j"),
		Map.entry(75, "key.keyboard.k"),
		Map.entry(76, "key.keyboard.l"),
		Map.entry(77, "key.keyboard.m"),
		Map.entry(78, "key.keyboard.n"),
		Map.entry(79, "key.keyboard.o"),
		Map.entry(80, "key.keyboard.p"),
		Map.entry(81, "key.keyboard.q"),
		Map.entry(82, "key.keyboard.r"),
		Map.entry(83, "key.keyboard.s"),
		Map.entry(84, "key.keyboard.t"),
		Map.entry(85, "key.keyboard.u"),
		Map.entry(86, "key.keyboard.v"),
		Map.entry(87, "key.keyboard.w"),
		Map.entry(88, "key.keyboard.x"),
		Map.entry(89, "key.keyboard.y"),
		Map.entry(90, "key.keyboard.z"),
		Map.entry(290, "key.keyboard.f1"),
		Map.entry(291, "key.keyboard.f2"),
		Map.entry(292, "key.keyboard.f3"),
		Map.entry(293, "key.keyboard.f4"),
		Map.entry(294, "key.keyboard.f5"),
		Map.entry(295, "key.keyboard.f6"),
		Map.entry(296, "key.keyboard.f7"),
		Map.entry(297, "key.keyboard.f8"),
		Map.entry(298, "key.keyboard.f9"),
		Map.entry(299, "key.keyboard.f10"),
		Map.entry(300, "key.keyboard.f11"),
		Map.entry(301, "key.keyboard.f12"),
		Map.entry(302, "key.keyboard.f13"),
		Map.entry(303, "key.keyboard.f14"),
		Map.entry(304, "key.keyboard.f15"),
		Map.entry(305, "key.keyboard.f16"),
		Map.entry(306, "key.keyboard.f17"),
		Map.entry(307, "key.keyboard.f18"),
		Map.entry(308, "key.keyboard.f19"),
		Map.entry(309, "key.keyboard.f20"),
		Map.entry(310, "key.keyboard.f21"),
		Map.entry(311, "key.keyboard.f22"),
		Map.entry(312, "key.keyboard.f23"),
		Map.entry(313, "key.keyboard.f24"),
		Map.entry(314, "key.keyboard.f25"),
		Map.entry(282, "key.keyboard.num.lock"),
		Map.entry(320, "key.keyboard.keypad.0"),
		Map.entry(321, "key.keyboard.keypad.1"),
		Map.entry(322, "key.keyboard.keypad.2"),
		Map.entry(323, "key.keyboard.keypad.3"),
		Map.entry(324, "key.keyboard.keypad.4"),
		Map.entry(325, "key.keyboard.keypad.5"),
		Map.entry(326, "key.keyboard.keypad.6"),
		Map.entry(327, "key.keyboard.keypad.7"),
		Map.entry(328, "key.keyboard.keypad.8"),
		Map.entry(329, "key.keyboard.keypad.9"),
		Map.entry(334, "key.keyboard.keypad.add"),
		Map.entry(330, "key.keyboard.keypad.decimal"),
		Map.entry(335, "key.keyboard.keypad.enter"),
		Map.entry(336, "key.keyboard.keypad.equal"),
		Map.entry(332, "key.keyboard.keypad.multiply"),
		Map.entry(331, "key.keyboard.keypad.divide"),
		Map.entry(333, "key.keyboard.keypad.subtract"),
		Map.entry(264, "key.keyboard.down"),
		Map.entry(263, "key.keyboard.left"),
		Map.entry(262, "key.keyboard.right"),
		Map.entry(265, "key.keyboard.up"),
		Map.entry(39, "key.keyboard.apostrophe"),
		Map.entry(92, "key.keyboard.backslash"),
		Map.entry(44, "key.keyboard.comma"),
		Map.entry(61, "key.keyboard.equal"),
		Map.entry(96, "key.keyboard.grave.accent"),
		Map.entry(91, "key.keyboard.left.bracket"),
		Map.entry(45, "key.keyboard.minus"),
		Map.entry(46, "key.keyboard.period"),
		Map.entry(93, "key.keyboard.right.bracket"),
		Map.entry(59, "key.keyboard.semicolon"),
		Map.entry(47, "key.keyboard.slash"),
		Map.entry(32, "key.keyboard.space"),
		Map.entry(258, "key.keyboard.tab"),
		Map.entry(342, "key.keyboard.left.alt"),
		Map.entry(341, "key.keyboard.left.control"),
		Map.entry(340, "key.keyboard.left.shift"),
		Map.entry(343, "key.keyboard.left.win"),
		Map.entry(346, "key.keyboard.right.alt"),
		Map.entry(345, "key.keyboard.right.control"),
		Map.entry(344, "key.keyboard.right.shift"),
		Map.entry(347, "key.keyboard.right.win"),
		Map.entry(257, "key.keyboard.enter"),
		Map.entry(256, "key.keyboard.escape"),
		Map.entry(259, "key.keyboard.backspace"),
		Map.entry(261, "key.keyboard.delete"),
		Map.entry(269, "key.keyboard.end"),
		Map.entry(268, "key.keyboard.home"),
		Map.entry(260, "key.keyboard.insert"),
		Map.entry(267, "key.keyboard.page.down"),
		Map.entry(266, "key.keyboard.page.up"),
		Map.entry(280, "key.keyboard.caps.lock"),
		Map.entry(284, "key.keyboard.pause"),
		Map.entry(281, "key.keyboard.scroll.lock"),
		Map.entry(348, "key.keyboard.menu"),
		Map.entry(283, "key.keyboard.print.screen"),
		Map.entry(161, "key.keyboard.world.1"),
		Map.entry(162, "key.keyboard.world.2")
	);

	/** 1.21.4 InputConstants$Type 의 마우스 이름 표 (addKey 8 줄, 숫자 그대로). GLFW 버튼 번호 → 이름. */
	static final Map<Integer, String> GLFW_MOUSE = Map.ofEntries(
		Map.entry(0, "key.mouse.left"),
		Map.entry(1, "key.mouse.right"),
		Map.entry(2, "key.mouse.middle"),
		Map.entry(3, "key.mouse.4"),
		Map.entry(4, "key.mouse.5"),
		Map.entry(5, "key.mouse.6"),
		Map.entry(6, "key.mouse.7"),
		Map.entry(7, "key.mouse.8")
	);

	/**
	 * 이름이 아니라 실제 키로 잇는 키보드 키 (GLFW 코드 → 26.3 값). 이름 표보다 먼저 본다.
	 * 1.21.4 의 숫자패드 점(keypad.decimal)과 메뉴 키(menu)는 이름대로 이으면 26.3 의 다른 키(SDL KP_DECIMAL 220, MENU 118)가 된다.
	 * 실제 키보드의 그 두 키는 SDL 이 KP_PERIOD(99), APPLICATION(101)으로 보낸다.
	 * 알려진 한계: Windows 에서 ISO 키보드의 \| 키는 GLFW 가 world.2(162)로 보냈는데, SDL 은 NONUSBACKSLASH(100)로 보내고
	 * 26.3 의 world.2 는 NONUSHASH(50)다. 100 은 이미 world.1(161)과 이어져 있어서 162 는 이름대로 둔다.
	 */
	private static final Map<Integer, Integer> SAME_PHYSICAL_KEY = Map.of(
		330, SDLScancode.SDL_SCANCODE_KP_PERIOD,
		348, SDLScancode.SDL_SCANCODE_APPLICATION
	);

	private static final Codes KEYBOARD_CODES = Codes.of(GLFW_KEYBOARD, InputConstants.Type.KEYBOARD, SAME_PHYSICAL_KEY);
	private static final Codes MOUSE_CODES = Codes.of(GLFW_MOUSE, InputConstants.Type.MOUSE, Map.of());

	private KeyCodes() {
	}

	/** 파일의 GLFW 값 → 26.3 값. 정하지 않은 키(-1)와 26.3 에 없는 키는 키 없음(InputConstants.UNKNOWN)이다. */
	public static int fromGlfw(int glfw, boolean mouse) {
		if (glfw == GLFW_UNKNOWN) {
			return InputConstants.UNKNOWN.getValue();
		}

		Integer code = codes(mouse).byGlfw().get(glfw);

		if (code == null) {
			LOGGER.warn("[매크로] 26.3 에 없는 키라서 키 없음으로 읽습니다: GLFW {}", glfw);
			return InputConstants.UNKNOWN.getValue();
		}

		return code;
	}

	/** 26.3 값 → 파일에 적을 GLFW 값. 1.21.4 이름 표에 없는 키는 GLFW_UNKNOWN(-1). 키 없음(UNKNOWN)도 -1 이 된다. */
	public static int toGlfw(int code, boolean mouse) {
		return codes(mouse).byCode().getOrDefault(code, GLFW_UNKNOWN);
	}

	/** 이 26.3 키가 1.21.4(GLFW) 이름 표에 있는지. 없으면 파일에 적을 수 없다. */
	public static boolean hasGlfw(int code, boolean mouse) {
		return codes(mouse).byCode().containsKey(code);
	}

	/** 26.3 이벤트의 조합 키(SDL 마스크, 왼쪽·오른쪽 키가 따로 있다) → GLFW 비트. Shift·Ctrl·Alt 만 본다. */
	public static int glfwModifiers(int sdlModifiers) {
		int glfw = 0;

		if ((sdlModifiers & InputConstants.MOD_SHIFT) != 0) {
			glfw |= GLFW_MOD_SHIFT;
		}

		if ((sdlModifiers & InputConstants.MOD_CONTROL) != 0) {
			glfw |= GLFW_MOD_CONTROL;
		}

		if ((sdlModifiers & InputConstants.MOD_ALT) != 0) {
			glfw |= GLFW_MOD_ALT;
		}

		return glfw;
	}

	private static Codes codes(boolean mouse) {
		return mouse ? MOUSE_CODES : KEYBOARD_CODES;
	}

	/** 26.3 에서 이 이름을 가진 키. 26.3 에 없는 이름이거나 종류가 다르면 null. */
	private static InputConstants.Key find(String name, InputConstants.Type type) {
		try {
			InputConstants.Key key = InputConstants.getKey(name);
			return key.getType() == type ? key : null;
		} catch (IllegalArgumentException e) {
			// 26.3 표에 없는 이름. 예를 들어 key.keyboard.f25 는 뒤가 숫자가 아니라서 NumberFormatException 이 난다.
			return null;
		}
	}

	/**
	 * 한 종류(키보드 또는 마우스)의 표. byGlfw 는 GLFW 코드 → 26.3 값, byCode 는 26.3 값 → GLFW 코드.
	 * 찾을 때마다 바닐라 getOrCreate 로 이름을 구하면 표에 없는 값마다 바닐라의 키 목록에 키가 새로 생기고,
	 * 키보드 1~3 은 숫자 키 1~3 의 이름을 덮어쓴다. 그래서 이름 표의 이름만 한 번 찾아 만들어 둔다.
	 */
	private record Codes(Map<Integer, Integer> byGlfw, Map<Integer, Integer> byCode) {
		static Codes of(Map<Integer, String> table, InputConstants.Type type, Map<Integer, Integer> samePhysicalKey) {
			Map<Integer, Integer> byGlfw = new HashMap<>();
			Map<Integer, Integer> byCode = new HashMap<>();

			table.forEach((glfw, name) -> {
				InputConstants.Key key = find(name, type);

				if (key != null) {
					byGlfw.put(glfw, key.getValue());
					byCode.put(key.getValue(), glfw);
				}
			});

			// 읽을 때는 실제 키가 이름보다 먼저다. 이름으로 이은 26.3 키(예: SDL KP_DECIMAL 220)도 저장하면 그대로 같은 GLFW 코드가 된다.
			samePhysicalKey.forEach((glfw, code) -> {
				byGlfw.put(glfw, code);
				byCode.put(code, glfw);
			});

			return new Codes(Map.copyOf(byGlfw), Map.copyOf(byCode));
		}
	}
}
