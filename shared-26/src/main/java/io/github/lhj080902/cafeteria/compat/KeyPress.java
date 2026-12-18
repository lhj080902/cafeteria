package io.github.lhj080902.cafeteria.compat;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.lhj080902.cafeteria.util.KeyCodes;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.input.KeyEvent;

/**
 * 키를 누르거나 뗀 한 번 (26.3, 26.4). 바닐라의 KeyEvent 를 감싼다. 키 번호는 SDL 스캔코드(KeyEvent.key())이고,
 * 숫자로 견주지 않고 Keys 의 이름과 견준다.
 */
public final class KeyPress {
	final KeyEvent event;

	public KeyPress(KeyEvent event) {
		this.event = event;
	}

	/** 키 번호 (Keys 와 같은 번호). */
	public int code() {
		return event.key();
	}

	/** 바닐라 키 표의 키 (InputConstants.getKey). */
	public InputConstants.Key key() {
		return InputConstants.getKey(event);
	}

	public boolean is(int code) {
		return event.key() == code;
	}

	public boolean isEscape() {
		return event.isEscape();
	}

	/** Enter 나 숫자판 Enter. */
	public boolean isEnter() {
		return event.key() == Keys.ENTER || event.key() == Keys.KEYPAD_ENTER;
	}

	/** Shift 를 누르고 있었는지: 이벤트에 실린 조합 키. 1.x 는 지금의 키 상태를 본다. */
	public boolean shift() {
		return event.hasShiftDown();
	}

	/** Ctrl(macOS 는 Cmd)을 누르고 있었는지: 이벤트에 실린 조합 키 (hasControlDownWithQuirk). 1.x 는 지금의 키 상태를 본다. */
	public boolean control() {
		return event.hasControlDownWithQuirk();
	}

	/** 전체 선택(Ctrl+A, macOS 는 Cmd+A)인지 (KeyEvent.isSelectAll). */
	public boolean selectAll() {
		return event.isSelectAll();
	}

	/** 함께 누른 Ctrl·Shift·Alt 의 GLFW 비트 (Keys.MOD_*). 이벤트의 SDL 마스크를 바꾼다. */
	public int modifiers() {
		return KeyCodes.glfwModifiers(event.modifiers());
	}

	/** 이 키 설정의 키를 누른 것인지 (KeyMapping.matches). */
	public boolean matches(KeyMapping mapping) {
		return mapping.matches(event);
	}
}
