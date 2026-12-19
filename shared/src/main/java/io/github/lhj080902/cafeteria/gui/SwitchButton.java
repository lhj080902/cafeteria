package io.github.lhj080902.cafeteria.gui;

import io.github.lhj080902.cafeteria.compat.BaseWidget;
import io.github.lhj080902.cafeteria.compat.Canvas;
import io.github.lhj080902.cafeteria.compat.Widgets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

/**
 * 켜고 끄는 스위치: 왼쪽에 켜짐·꺼짐 글자, 오른쪽에 바탕과 손잡이. 버튼이라 키보드 초점, Enter·Space, 내레이션이 된다.
 * 메시지("이름: 켜짐")는 내레이션과 게임 테스트가 읽는 글이고 그리지 않는다. 누르면 손잡이가 SWITCH 동안 미끄러진다.
 * 목록의 카드는 위젯이 아니지만 같은 그림(draw)을 쓴다.
 */
public class SwitchButton extends BaseWidget.Pressable {
	public static final int TRACK_WIDTH = 24;
	public static final int TRACK_HEIGHT = 12;
	/** 켜짐·꺼짐 글자와 바탕 사이의 틈. */
	public static final int TEXT_GAP = 4;
	private static final int KNOB_SIZE = 10;
	/** 위젯 높이. 바탕은 세로 가운데에 있다 (다른 버튼과 같은 줄에 놓이게). */
	private static final int HEIGHT = 20;
	private static final Component ON = Component.translatable("cafeteria.screen.on");
	private static final Component OFF = Component.translatable("cafeteria.screen.off");

	private final Component label;
	private final Consumer<Boolean> onChange;
	private boolean on;
	/** 마지막으로 누른 시각 (Motion.NEVER: 움직이지 않는다). */
	private long changedAt = Motion.NEVER;

	/** label 은 내레이션에 쓰는 이름이다 (비면 켜짐·꺼짐만). 누를 때마다 켜짐이 바뀌고 onChange 가 새 값을 받는다. */
	public SwitchButton(int x, int y, Component label, boolean on, Consumer<Boolean> onChange) {
		super(x, y, width(Minecraft.getInstance().font), HEIGHT, message(label, on));
		this.label = label;
		this.onChange = onChange;
		this.on = on;
	}

	/** 켜짐·꺼짐 글자 가운데 긴 것 + 틈 + 바탕. */
	public static int width(Font font) {
		return Math.max(font.width(ON), font.width(OFF)) + TEXT_GAP + TRACK_WIDTH;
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
		changedAt = Motion.NEVER;
		setMessage(message(label, on));
	}

	@Override
	protected void press() {
		on = !on;
		changedAt = Motion.now();
		setMessage(message(label, on));
		onChange.accept(on);
	}

	@Override
	protected void drawButton(Canvas canvas, int mouseX, int mouseY) {
		int right = getX() + getWidth();
		int top = getY() + (getHeight() - TRACK_HEIGHT) / 2;
		draw(canvas, Minecraft.getInstance().font, right, top, on, Motion.progress(changedAt, Motion.SWITCH));

		// 키보드 초점(과 마우스 올림)은 바탕 둘레의 흰 테로 보인다 (바로 바뀐다).
		if (Widgets.highlighted(this)) {
			canvas.outline(right - TRACK_WIDTH - 1, top - 1, TRACK_WIDTH + 2, TRACK_HEIGHT + 2, 0xFFFFFFFF);
		}
	}

	/**
	 * 스위치 그림: x 가 right 에서 끝나고 y 에서 시작하는 24×12 바탕, 흰 10×10 손잡이, 바탕 왼쪽 4px 에 켜짐(강조색)·꺼짐(회색) 글자.
	 * t 는 마지막으로 바뀐 뒤의 진행(Motion.progress)이고, 1 이면 끝난 그림이다. 움직이는 동안 손잡이는 미끄러지고 바탕색은 섞여 바뀐다. 글자는 바로 바뀐다.
	 */
	public static void draw(Canvas canvas, Font font, int right, int y, boolean on, float t) {
		Component state = stateText(on);
		canvas.text(font, state, right - TRACK_WIDTH - TEXT_GAP - font.width(state), y + 2, on ? Palette.ACCENT : Palette.OFF_TEXT, false);
		drawTrack(canvas, right, y, on, t);
	}

	/** 글자 없이 바탕과 손잡이만 (draw 와 같은 자리). 글자를 적을 자리가 없는 카드가 쓴다. */
	public static void drawTrack(Canvas canvas, int right, int y, boolean on, float t) {
		// 꺼짐 0 ~ 켜짐 1 사이의 자리. 바뀐 직후에는 앞 상태의 끝에서 출발한다.
		float position = on ? t : 1 - t;
		int left = right - TRACK_WIDTH;
		canvas.fill(left, y, right, y + TRACK_HEIGHT, Motion.mixColor(Palette.SWITCH_OFF, Palette.ACCENT, position));
		int knob = left + 1 + Motion.lerp(0, TRACK_WIDTH - KNOB_SIZE - 2, position);
		canvas.fill(knob, y + 1, knob + KNOB_SIZE, y + 1 + KNOB_SIZE, 0xFFFFFFFF);
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		defaultButtonNarrationText(output);
	}
}
