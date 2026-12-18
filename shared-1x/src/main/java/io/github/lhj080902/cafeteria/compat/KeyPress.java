package io.github.lhj080902.cafeteria.compat;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;

/**
 * 키를 누르거나 뗀 한 번 (1.20.1, 1.21.4). 바닐라가 따로 넘기는 키 코드(GLFW)·스캔 코드·조합 키를 한데 묶는다.
 * 26.x 는 바닐라의 KeyEvent 를 감싼다. 키 번호는 숫자로 견주지 않고 Keys 의 이름과 견준다.
 */
public final class KeyPress {
	final int keyCode;
	final int scanCode;
	final int modifiers;

	public KeyPress(int keyCode, int scanCode, int modifiers) {
		this.keyCode = keyCode;
		this.scanCode = scanCode;
		this.modifiers = modifiers;
	}

	/** 키 번호 (Keys 와 같은 번호). */
	public int code() {
		return keyCode;
	}

	/** 바닐라 키 표의 키 (InputConstants.getKey). */
	public InputConstants.Key key() {
		return InputConstants.getKey(keyCode, scanCode);
	}

	public boolean is(int code) {
		return keyCode == code;
	}

	public boolean isEscape() {
		return keyCode == Keys.ESCAPE;
	}

	/** Enter 나 숫자판 Enter. */
	public boolean isEnter() {
		return keyCode == Keys.ENTER || keyCode == Keys.KEYPAD_ENTER;
	}

	/** Shift 를 누르고 있는지. 1.x 는 지금의 키 상태를 본다 (바닐라 Screen.hasShiftDown). 26.x 는 이벤트에 실린 조합 키다. */
	public boolean shift() {
		return Screen.hasShiftDown();
	}

	/** Ctrl(macOS 는 Cmd)을 누르고 있는지. 1.x 는 지금의 키 상태를 본다 (바닐라 Screen.hasControlDown). 26.x 는 이벤트에 실린 조합 키다. */
	public boolean control() {
		return Screen.hasControlDown();
	}

	/** 전체 선택(Ctrl+A, macOS 는 Cmd+A)인지 (바닐라 Screen.isSelectAll). */
	public boolean selectAll() {
		return Screen.isSelectAll(keyCode);
	}

	/** 함께 누른 Ctrl·Shift·Alt 의 GLFW 비트 (Keys.MOD_*). 1.x 는 바닐라가 넘긴 값 그대로다. */
	public int modifiers() {
		return modifiers;
	}

	/** 이 키 설정의 키를 누른 것인지 (KeyMapping.matches). */
	public boolean matches(KeyMapping mapping) {
		return mapping.matches(keyCode, scanCode);
	}
}
