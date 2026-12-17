package io.github.lhj080902.cafeteria.gui;

import io.github.lhj080902.cafeteria.KeyState;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/** 한 번 더 눌러야 일하는 버튼. 처음 누르면 3초 동안 글자가 바뀌고, 그동안 다시 누르면 일한다. PanelScreen 이 틱을 센다. */
class ConfirmButton extends Button.Plain {
	private static final int CONFIRM_TICKS = 60;

	private final Component label;
	private final Component again;
	private final Runnable action;
	/** 다시 누르기를 기다리는 남은 틱. 0 이면 기다리지 않는다. */
	private int ticksLeft;

	ConfirmButton(int x, int y, int width, int height, Component label, Component again, Runnable action) {
		super(x, y, width, height, label, button -> {
		}, DEFAULT_NARRATION);
		this.label = label;
		this.again = again;
		this.action = action;
	}

	@Override
	public void onPress(InputWithModifiers input) {
		if (ticksLeft == 0) {
			ticksLeft = CONFIRM_TICKS;
			setMessage(again);
			return;
		}

		ticksLeft = 0;
		setMessage(label);
		action.run();
	}

	/** 누르고 있어서 되풀이된 Enter·스페이스는 다시 누른 것이 아니다. */
	@Override
	public boolean keyPressed(KeyEvent event) {
		return !KeyState.repeating() && super.keyPressed(event);
	}

	void tick() {
		if (ticksLeft > 0 && --ticksLeft == 0) {
			setMessage(label);
		}
	}
}
