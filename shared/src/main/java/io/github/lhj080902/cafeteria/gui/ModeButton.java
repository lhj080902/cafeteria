package io.github.lhj080902.cafeteria.gui;

import io.github.lhj080902.cafeteria.compat.BaseWidget;
import io.github.lhj080902.cafeteria.compat.Canvas;
import io.github.lhj080902.cafeteria.compat.Game;
import io.github.lhj080902.cafeteria.compat.Widgets;
import io.github.lhj080902.cafeteria.module.setting.ModeSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * 선택지 설정의 버튼: "◀ 값 ▶". 누르면(Enter·Space 도) 다음 값, 왼쪽 BACK_WIDTH 를 누르거나 Shift 를 누른 채 누르면 앞 값이다.
 * 메시지("이름: 값")는 내레이션과 게임 테스트가 읽는 글이고, 그림은 값과 양쪽 화살표다.
 * 누른 자리는 위젯이 판마다 다른 바닐라 클릭 메서드로 받지 않고, 화면이 누르기 전에 aim 으로 알려 준다.
 */
public class ModeButton extends BaseWidget.Pressable {
	/** 앞 값으로 가는 왼쪽 자리의 폭. */
	public static final int BACK_WIDTH = 16;

	private final ModeSetting setting;
	private final Runnable onChange;
	/** 곧 올 press 가 앞 값으로 가는지 (aim 이 정하고 press 가 쓴다). */
	private boolean back;

	public ModeButton(int x, int y, int width, ModeSetting setting, Runnable onChange) {
		super(x, y, width, 20, message(setting));
		this.setting = setting;
		this.onChange = onChange;
	}

	private static Component message(ModeSetting setting) {
		return CommonComponents.optionNameValue(setting.label(), valueText(setting.get()));
	}

	private static Component valueText(String value) {
		return Component.translatable("cafeteria.mode." + value);
	}

	/** 마우스로 누르기 직전에 화면이 부른다: 누른 자리가 왼쪽 BACK_WIDTH 안이면 앞 값으로 간다 (이 버튼을 누르지 않은 클릭이면 Double.MAX_VALUE). */
	public void aim(double mouseX) {
		back = mouseX < getX() + BACK_WIDTH;
	}

	@Override
	protected void press() {
		step(back || Game.shiftDown() ? -1 : 1);
		back = false;
	}

	private void step(int direction) {
		List<String> options = setting.options();
		int index = Math.max(0, options.indexOf(setting.get()));
		setting.set(options.get(Math.floorMod(index + direction, options.size())));
		setMessage(message(setting));
		onChange.run();
	}

	@Override
	protected void drawButton(Canvas canvas, int mouseX, int mouseY) {
		Font font = Minecraft.getInstance().font;
		int x = getX();
		int y = getY();
		canvas.fill(x, y, x + width, y + height, Widgets.highlighted(this) ? Palette.CARD_HOVER : Palette.CARD);
		// 커서가 앞 값 자리에 있으면 왼쪽 화살표를 강조색으로.
		boolean onBack = mouseX >= x && mouseX < x + BACK_WIDTH && mouseY >= y && mouseY < y + height;
		canvas.text(font, "◀", x + 5, y + 6, onBack ? Palette.ACCENT : Palette.DIM_TEXT, false);
		canvas.text(font, "▶", x + width - 5 - font.width("▶"), y + 6, !onBack && Widgets.highlighted(this) ? Palette.ACCENT : Palette.DIM_TEXT, false);
		String value = CafeteriaScreen.ellipsize(font, valueText(setting.get()).getString(), width - BACK_WIDTH * 2);
		canvas.text(font, value, x + (width - font.width(value)) / 2, y + 6, 0xFFFFFFFF);
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		defaultButtonNarrationText(output);
	}
}
