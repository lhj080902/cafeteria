package io.github.lhj080902.cafeteria.compat;

import net.minecraft.client.input.MouseButtonEvent;

/**
 * 마우스 버튼을 누르거나 끌거나 뗀 한 번 (26.3, 26.4). 바닐라의 MouseButtonEvent 와, 누를 때 넘어오는 두 번 누르기 여부를 감싼다.
 * 버튼 번호는 SDL 번호(왼쪽 1, 가운데 2, 오른쪽 3)다. 공통 코드의 화면과 위젯은 이것으로 마우스 입력을 받는다 (BaseScreen, BaseWidget).
 */
public final class Click {
	final MouseButtonEvent event;
	/** 두 번 누르기인지. 누를 때만 뜻이 있고, 끌기와 떼기는 거짓이다. */
	final boolean doubleClick;

	public Click(MouseButtonEvent event, boolean doubleClick) {
		this.event = event;
		this.doubleClick = doubleClick;
	}

	public double x() {
		return event.x();
	}

	public double y() {
		return event.y();
	}

	/** 버튼 번호. 숫자로 견주지 않고 Keys.MOUSE_* 와 견준다 (1.x 는 왼쪽이 0 이다). */
	public int button() {
		return event.button();
	}

	public boolean isLeft() {
		return event.button() == Keys.MOUSE_LEFT;
	}

	public boolean isRight() {
		return event.button() == Keys.MOUSE_RIGHT;
	}

	/** Ctrl(macOS 는 Cmd)을 누르고 있었는지: 이벤트에 실린 조합 키 (hasControlDownWithQuirk). 1.x 는 지금의 키 상태를 본다. */
	public boolean control() {
		return event.hasControlDownWithQuirk();
	}
}
