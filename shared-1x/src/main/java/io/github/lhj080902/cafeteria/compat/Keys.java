package io.github.lhj080902.cafeteria.compat;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

/**
 * 키 번호와 키 읽기 (1.20.1, 1.21.4). 이 판의 키 번호는 GLFW 키 코드, 마우스 버튼은 GLFW 버튼 번호(왼쪽 0)다.
 * 공통 코드는 키 번호를 숫자로 쓰지 않고 이것으로만 쓴다 (26.x 는 SDL 번호다). 설정 파일에는 언제나 GLFW 값을 적는다.
 */
public final class Keys {
	public static final int UNKNOWN = GLFW.GLFW_KEY_UNKNOWN;
	public static final int ESCAPE = GLFW.GLFW_KEY_ESCAPE;
	public static final int ENTER = GLFW.GLFW_KEY_ENTER;
	public static final int KEYPAD_ENTER = GLFW.GLFW_KEY_KP_ENTER;
	public static final int LEFT = GLFW.GLFW_KEY_LEFT;
	public static final int RIGHT = GLFW.GLFW_KEY_RIGHT;
	public static final int UP = GLFW.GLFW_KEY_UP;
	public static final int DOWN = GLFW.GLFW_KEY_DOWN;
	public static final int TAB = GLFW.GLFW_KEY_TAB;
	public static final int SPACE = GLFW.GLFW_KEY_SPACE;
	public static final int DELETE = GLFW.GLFW_KEY_DELETE;
	public static final int PAGE_UP = GLFW.GLFW_KEY_PAGE_UP;
	public static final int PAGE_DOWN = GLFW.GLFW_KEY_PAGE_DOWN;
	public static final int BACKSPACE = GLFW.GLFW_KEY_BACKSPACE;
	public static final int C = GLFW.GLFW_KEY_C;
	public static final int F = GLFW.GLFW_KEY_F;
	public static final int G = GLFW.GLFW_KEY_G;
	public static final int H = GLFW.GLFW_KEY_H;
	public static final int R = GLFW.GLFW_KEY_R;
	public static final int Y = GLFW.GLFW_KEY_Y;
	public static final int Z = GLFW.GLFW_KEY_Z;
	public static final int LEFT_SHIFT = GLFW.GLFW_KEY_LEFT_SHIFT;
	public static final int RIGHT_SHIFT = GLFW.GLFW_KEY_RIGHT_SHIFT;
	public static final int LEFT_CONTROL = GLFW.GLFW_KEY_LEFT_CONTROL;
	public static final int RIGHT_CONTROL = GLFW.GLFW_KEY_RIGHT_CONTROL;
	public static final int LEFT_ALT = GLFW.GLFW_KEY_LEFT_ALT;
	public static final int RIGHT_ALT = GLFW.GLFW_KEY_RIGHT_ALT;
	public static final int MOUSE_LEFT = GLFW.GLFW_MOUSE_BUTTON_LEFT;
	public static final int MOUSE_RIGHT = GLFW.GLFW_MOUSE_BUTTON_RIGHT;
	public static final int MOUSE_MIDDLE = GLFW.GLFW_MOUSE_BUTTON_MIDDLE;
	/** 엄지 버튼 등 넷째부터 여덟째 버튼. */
	public static final int MOUSE_4 = GLFW.GLFW_MOUSE_BUTTON_4;
	public static final int MOUSE_8 = GLFW.GLFW_MOUSE_BUTTON_8;
	/** 키·버튼 입력의 동작. */
	public static final int PRESS = GLFW.GLFW_PRESS;
	public static final int REPEAT = GLFW.GLFW_REPEAT;
	/** 함께 누른 Ctrl·Shift·Alt 의 비트. 설정 파일(매크로의 조합 키)에도 이 GLFW 비트로 적는다. */
	public static final int MOD_SHIFT = GLFW.GLFW_MOD_SHIFT;
	public static final int MOD_CONTROL = GLFW.GLFW_MOD_CONTROL;
	public static final int MOD_ALT = GLFW.GLFW_MOD_ALT;
	/** 다른 키와 겹치는 키를 [ ] 로 감쌀 때의 색. 이 판의 바닐라 조작 설정과 같다 (1.x 는 빨강). */
	public static final ChatFormatting CONFLICT = ChatFormatting.RED;

	private Keys() {
	}

	public static InputConstants.Key keyboard(int code) {
		return InputConstants.Type.KEYSYM.getOrCreate(code);
	}

	public static InputConstants.Key mouse(int button) {
		return InputConstants.Type.MOUSE.getOrCreate(button);
	}

	/** 이 키 설정에 지금 연결된 키. */
	public static InputConstants.Key bound(KeyMapping mapping) {
		return KeyBindingHelper.getBoundKeyOf(mapping);
	}

	/** 이 입력(key)으로 이 키 설정의 키가 눌린 것인지. 키 없음(값이 음수)인 키 설정은 맞지 않는다. */
	public static boolean matches(KeyMapping mapping, InputConstants.Key key) {
		InputConstants.Key bound = bound(mapping);
		return bound.equals(key) && bound.getValue() >= 0;
	}

	/** 열린 화면과 상관없이 이 키 설정에 연결된 키가 지금 눌려 있는지. */
	public static boolean isDown(KeyMapping mapping) {
		InputConstants.Key key = bound(mapping);
		long window = Minecraft.getInstance().getWindow().getWindow();

		if (key.getValue() < 0) {
			return false;
		}

		return switch (key.getType()) {
			case KEYSYM -> InputConstants.isKeyDown(window, key.getValue());
			case MOUSE -> GLFW.glfwGetMouseButton(window, key.getValue()) == GLFW.GLFW_PRESS;
			// 스캔 코드로만 지정된 키는 직접 읽을 방법이 없어 바닐라 상태를 따른다.
			case SCANCODE -> mapping.isDown();
		};
	}

	/** F3 과 함께 누를 때만 일하는 바닐라의 디버그 키인지. 1.x 의 디버그 키는 조작 설정의 키가 아니므로 언제나 거짓이다. */
	public static boolean isDebugCombo(KeyMapping mapping) {
		return false;
	}

	/** 한/영 키가 이름 없는 키(GLFW_KEY_UNKNOWN)의 스캔코드로만 오는 자판의 그 키인지 (0x72, 0xF2 와 확장 키 표시가 붙은 값). */
	public static boolean isHangulKey(InputConstants.Key key) {
		int scanCode = key.getValue();
		return key.getType() == InputConstants.Type.SCANCODE && (scanCode == 0x72 || scanCode == 0xF2 || scanCode == 0x172 || scanCode == 0x1F2);
	}

	/** 매크로로 쓸 수 없는 마우스 버튼(왼쪽·오른쪽, 못 읽은 버튼)을 매크로가 어떤 키로 둘지. 1.x 는 그 번호를 그대로 둔다 (키보드 키로 읽힌다). */
	public static int unusableMouseKey(int button) {
		return button;
	}

	/** 이 키를 설정 파일(GLFW 값)에 적을 수 있는지. 1.x 의 키 번호는 GLFW 값이라 언제나 적을 수 있다. */
	public static boolean savable(int code, boolean mouse) {
		return true;
	}

	/** 설정 파일에 적을 키 값. 파일의 값은 언제나 GLFW 값이라서 1.x 는 그대로다. */
	public static int toSaved(int code, boolean mouse) {
		return code;
	}

	/** 설정 파일의 키 값(GLFW)을 이 판의 키 번호로. 1.x 는 그대로다. */
	public static int fromSaved(int saved, boolean mouse) {
		return saved;
	}

	/** 조작 설정 화면의 Cafeteria Client 묶음을 만든다. 1.x 의 묶음은 키 설정에 적는 이름(key.categories.cafeteria)이라서 미리 만들 것이 없다. */
	public static void registerCategory() {
	}

	/** 키 설정을 만들어 조작 설정의 Cafeteria Client 묶음에 넣는다. */
	public static KeyMapping register(String name, int code) {
		return KeyBindingHelper.registerKeyBinding(new KeyMapping(name, InputConstants.Type.KEYSYM, code, "key.categories.cafeteria"));
	}
}
