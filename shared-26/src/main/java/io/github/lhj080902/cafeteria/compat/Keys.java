package io.github.lhj080902.cafeteria.compat;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.util.KeyCodes;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.lwjgl.sdl.SDLMouse;
import org.lwjgl.sdl.SDLScancode;

import java.util.Arrays;

/**
 * 키 번호와 키 읽기 (26.3, 26.4). 이 판의 키 번호는 SDL 스캔코드(KeyEvent.key()), 마우스 버튼은 SDL 버튼 번호(왼쪽 1, 가운데 2, 오른쪽 3)다.
 * 공통 코드는 키 번호를 숫자로 쓰지 않고 이것으로만 쓴다. 설정 파일에는 1.21.4 와 같은 GLFW 값을 적는다 (toSaved, fromSaved).
 */
public final class Keys {
	/** 키 없음 (InputConstants.UNKNOWN 의 번호). */
	public static final int UNKNOWN = SDLScancode.SDL_SCANCODE_UNKNOWN;
	public static final int ESCAPE = InputConstants.KEY_ESCAPE;
	public static final int ENTER = InputConstants.KEY_RETURN;
	public static final int KEYPAD_ENTER = InputConstants.KEY_NUMPADENTER;
	public static final int LEFT = InputConstants.KEY_LEFT;
	public static final int RIGHT = InputConstants.KEY_RIGHT;
	public static final int UP = InputConstants.KEY_UP;
	public static final int DOWN = InputConstants.KEY_DOWN;
	public static final int TAB = InputConstants.KEY_TAB;
	public static final int SPACE = InputConstants.KEY_SPACE;
	public static final int DELETE = InputConstants.KEY_DELETE;
	public static final int PAGE_UP = InputConstants.KEY_PAGEUP;
	public static final int PAGE_DOWN = InputConstants.KEY_PAGEDOWN;
	public static final int BACKSPACE = InputConstants.KEY_BACKSPACE;
	public static final int C = InputConstants.KEY_C;
	public static final int F = InputConstants.KEY_F;
	public static final int G = InputConstants.KEY_G;
	public static final int H = InputConstants.KEY_H;
	public static final int R = InputConstants.KEY_R;
	public static final int Y = InputConstants.KEY_Y;
	public static final int Z = InputConstants.KEY_Z;
	public static final int LEFT_SHIFT = InputConstants.KEY_LSHIFT;
	public static final int RIGHT_SHIFT = InputConstants.KEY_RSHIFT;
	public static final int LEFT_CONTROL = InputConstants.KEY_LCONTROL;
	public static final int RIGHT_CONTROL = InputConstants.KEY_RCONTROL;
	public static final int LEFT_ALT = InputConstants.KEY_LALT;
	public static final int RIGHT_ALT = InputConstants.KEY_RALT;
	public static final int MOUSE_LEFT = InputConstants.MOUSE_BUTTON_LEFT;
	public static final int MOUSE_RIGHT = InputConstants.MOUSE_BUTTON_RIGHT;
	public static final int MOUSE_MIDDLE = InputConstants.MOUSE_BUTTON_MIDDLE;
	/** 엄지 버튼 등 넷째부터 여덟째 버튼. */
	public static final int MOUSE_4 = InputConstants.MOUSE_BUTTON_4;
	public static final int MOUSE_8 = InputConstants.MOUSE_BUTTON_8;
	/** 키·버튼 입력의 동작. */
	public static final int PRESS = InputConstants.PRESS;
	public static final int REPEAT = InputConstants.REPEAT;
	/** 함께 누른 Ctrl·Shift·Alt 의 비트. 이 판의 SDL 마스크가 아니라 설정 파일(매크로의 조합 키)과 같은 GLFW 비트다. */
	public static final int MOD_SHIFT = KeyCodes.GLFW_MOD_SHIFT;
	public static final int MOD_CONTROL = KeyCodes.GLFW_MOD_CONTROL;
	public static final int MOD_ALT = KeyCodes.GLFW_MOD_ALT;
	/** 다른 키와 겹치는 키를 [ ] 로 감쌀 때의 색. 이 판의 바닐라 조작 설정과 같다 (26.x 는 노랑, 그 안의 키 이름은 흰색). */
	public static final ChatFormatting CONFLICT = ChatFormatting.YELLOW;

	/** 조작 설정 화면의 Cafeteria Client 묶음. 화면에 보이는 이름은 번역 키 key.category.cafeteria.main. registerCategory 가 만든다. */
	private static KeyMapping.Category category;

	private Keys() {
	}

	public static InputConstants.Key keyboard(int code) {
		return InputConstants.Type.KEYBOARD.getOrCreate(code);
	}

	public static InputConstants.Key mouse(int button) {
		return InputConstants.Type.MOUSE.getOrCreate(button);
	}

	/** 이 키 설정에 지금 연결된 키. */
	public static InputConstants.Key bound(KeyMapping mapping) {
		return KeyMappingHelper.getBoundKeyOf(mapping);
	}

	/** 이 입력(key)으로 이 키 설정의 키가 눌린 것인지. 키 없음(InputConstants.UNKNOWN)인 키 설정은 맞지 않는다. */
	public static boolean matches(KeyMapping mapping, InputConstants.Key key) {
		InputConstants.Key bound = bound(mapping);
		return bound.equals(key) && !bound.equals(InputConstants.UNKNOWN);
	}

	/** 열린 화면과 상관없이 이 키 설정에 연결된 키가 지금 눌려 있는지. */
	public static boolean isDown(KeyMapping mapping) {
		InputConstants.Key key = bound(mapping);

		if (key.equals(InputConstants.UNKNOWN)) {
			return false;
		}

		return switch (key.getType()) {
			case KEYBOARD -> InputConstants.isKeyDown(key.getValue());
			// SDL 버튼 상태 비트: 버튼 n 은 1 << (n - 1)
			case MOUSE -> (SDLMouse.SDL_GetMouseState(null, null) & (1 << (key.getValue() - 1))) != 0;
		};
	}

	/** F3 과 함께 누를 때만 일하는 바닐라의 디버그 키(F3+B 히트박스 등)인지. 26.x 에서는 조작 설정의 키지만, 키가 같아도 함께 눌리지 않으므로 겹침이 아니다. */
	public static boolean isDebugCombo(KeyMapping mapping) {
		return Arrays.asList(Minecraft.getInstance().options.debugKeys).contains(mapping);
	}

	/**
	 * SDL 이 한/영 키로 보내는 LANG1 인지. SDL 이 이름 없는 키로 넘기는 확장 0xF2(원래 값 0xE072)는 SDLEventHandlerMixin 이 LANG1 로 바꿔 넘긴다.
	 * 1.x(GLFW)는 한/영 키가 이름 없는 키의 스캔코드(0x72, 0xF2 와 확장 키 표시가 붙은 값)로만 오는 자판이 있어서 그것을 본다.
	 */
	public static boolean isHangulKey(InputConstants.Key key) {
		return key.equals(keyboard(SDLScancode.SDL_SCANCODE_LANG1));
	}

	/** 매크로로 쓸 수 없는 마우스 버튼(왼쪽·오른쪽, 못 읽은 버튼)을 매크로가 어떤 키로 둘지. 26.x 는 키 없음으로 둔다 (그대로 두면 버튼 번호가 키보드 키로 읽힌다). */
	public static int unusableMouseKey(int button) {
		return InputConstants.UNKNOWN.getValue();
	}

	/** 이 키를 설정 파일(GLFW 값)에 적을 수 있는지. 1.21.4 에 없는 키(예: 한/영 LANG1)는 적을 수 없다. */
	public static boolean savable(int code, boolean mouse) {
		return KeyCodes.hasGlfw(code, mouse);
	}

	/** 설정 파일에 적을 키 값: 1.21.4 와 같은 GLFW 값. 키 없음과 1.21.4 에 없는 키는 -1 이다. */
	public static int toSaved(int code, boolean mouse) {
		return KeyCodes.toGlfw(code, mouse);
	}

	/** 설정 파일의 키 값(GLFW)을 이 판의 키 번호로. 키 없음(-1)과 이 판에 없는 키는 키 없음(InputConstants.UNKNOWN)이다. */
	public static int fromSaved(int saved, boolean mouse) {
		return KeyCodes.fromGlfw(saved, mouse);
	}

	/**
	 * 조작 설정 화면의 Cafeteria Client 묶음을 만든다. CafeteriaClient 가 처음 쓰일 때 한 번 부른다.
	 * 26.x 의 묶음은 만든 차례대로 화면에 놓여서, 묶음을 만드는 때는 예전(CafeteriaClient 의 static 필드)과 같아야 한다.
	 */
	public static void registerCategory() {
		category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(CafeteriaClient.MOD_ID, "main"));
	}

	/** 키 설정을 만들어 조작 설정의 Cafeteria Client 묶음에 넣는다. */
	public static KeyMapping register(String name, int code) {
		return KeyMappingHelper.registerKeyMapping(new KeyMapping(name, InputConstants.Type.KEYBOARD, code, category));
	}
}
