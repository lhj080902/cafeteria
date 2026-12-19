package io.github.lhj080902.cafeteria.gui;

import io.github.lhj080902.cafeteria.compat.BaseWidget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

/** 켜고 끄는 스위치. 메시지("이름: 켜짐")는 내레이션과 게임 테스트가 읽는 글이다. */
public class SwitchButton extends BaseWidget.Pressable {
	private static final Component ON = Component.translatable("cafeteria.screen.on");
	private static final Component OFF = Component.translatable("cafeteria.screen.off");

	private final Component label;
	private final Consumer<Boolean> onChange;
	private boolean on;

	/** label 은 내레이션에 쓰는 이름이다 (비면 켜짐·꺼짐만). 누를 때마다 켜짐이 바뀌고 onChange 가 새 값을 받는다. */
	public SwitchButton(int x, int y, Component label, boolean on, Consumer<Boolean> onChange) {
		super(x, y, width(Minecraft.getInstance().font), 20, message(label, on));
		this.label = label;
		this.onChange = onChange;
		this.on = on;
	}

	/** 켜짐·꺼짐 글자 가운데 긴 것 + 틈 4 + 바탕 24. */
	public static int width(Font font) {
		return Math.max(font.width(ON), font.width(OFF)) + 4 + 24;
	}

	public static Component stateText(boolean on) {
		return on ? ON : OFF;
	}

	private static Component message(Component label, boolean on) {
		return label.getString().isEmpty() ? stateText(on) : Component.empty().append(label).append(": ").append(stateText(on));
	}

	public boolean on() {
		return on;
	}

	/** 움직임 없이 바꾼다 (onChange 는 부르지 않는다). */
	public void set(boolean on) {
		this.on = on;
		setMessage(message(label, on));
	}

	@Override
	protected void press() {
		on = !on;
		setMessage(message(label, on));
		onChange.accept(on);
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		defaultButtonNarrationText(output);
	}
}
