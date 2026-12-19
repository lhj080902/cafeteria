package io.github.lhj080902.cafeteria.compat;

import net.minecraft.client.gui.screens.Screen;

/**
 * 마우스 버튼을 누르거나 끌거나 뗀 한 번 (1.20.1, 1.21.4). 바닐라가 따로 넘기는 위치와 버튼 번호(GLFW, 왼쪽 0)를 한데 묶는다.
 * 26.x 는 바닐라의 MouseButtonEvent 를 감싼다. 공통 코드의 화면과 위젯은 이것으로 마우스 입력을 받는다 (BaseScreen, BaseWidget).
 */
public final class Click {
	private final double x;
	private final double y;
	private final int button;

	public Click(double x, double y, int button) {
		this.x = x;
		this.y = y;
		this.button = button;
	}

	public double x() {
		return x;
	}

	public double y() {
		return y;
	}

	/** 버튼 번호. 숫자로 견주지 않고 Keys.MOUSE_* 와 견준다 (26.x 는 왼쪽이 1 이다). */
	public int button() {
		return button;
	}

	public boolean isLeft() {
		return button == Keys.MOUSE_LEFT;
	}

	public boolean isRight() {
		return button == Keys.MOUSE_RIGHT;
	}

	/** Ctrl(macOS 는 Cmd)을 누르고 있는지. 1.x 는 지금의 키 상태를 본다 (바닐라 Screen.hasControlDown). 26.x 는 이벤트에 실린 조합 키다. */
	public boolean control() {
		return Screen.hasControlDown();
	}
}
