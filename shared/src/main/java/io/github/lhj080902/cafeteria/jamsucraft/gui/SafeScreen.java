package io.github.lhj080902.cafeteria.jamsucraft.gui;

import io.github.lhj080902.cafeteria.compat.BaseScreen;
import io.github.lhj080902.cafeteria.compat.Canvas;
import io.github.lhj080902.cafeteria.compat.Click;
import io.github.lhj080902.cafeteria.compat.KeyPress;
import io.github.lhj080902.cafeteria.gui.PanelStyled;
import io.github.lhj080902.cafeteria.jamsucraft.Safe;
import net.minecraft.network.chat.Component;

/** 오류가 나도 게임이 꺼지지 않는 화면: {@link BaseScreen} 의 갈고리를 {@link Safe} 로 감싸 다른 이름의 갈고리로 넘긴다 */
abstract class SafeScreen extends BaseScreen implements PanelStyled {
	protected SafeScreen(Component title) {
		super(title);
	}

	@Override
	protected final void drawBackground(Canvas canvas, int mouseX, int mouseY, float partial) {
		super.drawBackground(canvas, mouseX, mouseY, partial);
		Safe.run("화면 배경", () -> drawPanel(canvas));
	}

	@Override
	protected final void draw(Canvas canvas, int mouseX, int mouseY, float partial) {
		Safe.run("화면 그리기", () -> drawAll(canvas, mouseX, mouseY, partial));
	}

	@Override
	protected final boolean mouseDown(Click click) {
		return Safe.get("화면 누르기", () -> pressed(click), false);
	}

	@Override
	protected final boolean mouseDrag(Click click, double dragX, double dragY) {
		return Safe.get("화면 끌기", () -> dragged(click, dragX, dragY), false);
	}

	@Override
	protected final boolean mouseUp(Click click) {
		return Safe.get("화면 떼기", () -> released(click), false);
	}

	@Override
	protected final boolean wheel(double x, double y, double amount) {
		return Safe.get("화면 휠", () -> wheeled(amount), false);
	}

	@Override
	protected final boolean keyDown(KeyPress key) {
		return Safe.get("화면 키", () -> typed(key), false);
	}

	/** 첫 위젯에 저절로 초점을 주지 않는다: 소식이 올 때마다 위젯을 다시 만들어서 초점이 튄다 */
	@Override
	protected final boolean focusesFirstWidget() {
		return false;
	}

	/** 배경 위, 위젯 아래에 까는 바탕 */
	protected abstract void drawPanel(Canvas canvas);

	/** 화면. 기본: 위젯 */
	protected void drawAll(Canvas canvas, int mouseX, int mouseY, float partial) {
		super.draw(canvas, mouseX, mouseY, partial);
	}

	protected boolean pressed(Click click) {
		return super.mouseDown(click);
	}

	protected boolean dragged(Click click, double dragX, double dragY) {
		return super.mouseDrag(click, dragX, dragY);
	}

	protected boolean released(Click click) {
		return super.mouseUp(click);
	}

	/** amount 는 세로로 굴린 양 (위로 굴리면 양수). 우리 위젯에는 휠을 쓰는 것이 없다 */
	protected boolean wheeled(double amount) {
		return false;
	}

	protected boolean typed(KeyPress key) {
		return super.keyDown(key);
	}
}
