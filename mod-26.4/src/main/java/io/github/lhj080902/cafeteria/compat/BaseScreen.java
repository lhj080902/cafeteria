package io.github.lhj080902.cafeteria.compat;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;

/**
 * Cafeteria 화면의 바탕 (26.4). 판마다 이름과 인수가 다른 바닐라 화면의 그리기·입력 메서드를 한 모양의 갈고리로 넘긴다.
 * 공통 코드의 화면은 바닐라 메서드 대신 갈고리를 재정의하고, 갈고리의 기본 동작(super)은 바닐라 그대로다.
 * 그 바닐라 메서드들은 final 이라 공통 코드가 판마다 다른 이름을 재정의하는 일이 없다.
 * <p>
 * 그리기: drawBackground 가 배경을, draw 가 위젯과 그 위의 것을 그린다. 배경은 draw 의 위젯보다 먼저 그려지지만,
 * draw 안에서 super.draw 앞에 한 일이 배경보다 먼저인지는 판마다 다르다 (1.x 는 super.draw 가 배경을 그리고, 26.x 는 바닐라가 따로 먼저 그린다).
 * 그래서 super.draw 앞에서는 그리지 않고 위젯의 상태만 바꾼다.
 * <p>
 * 26.4 의 바닐라는 그리기 메서드에 커서 위치와 틱 값을 넘기지 않으므로 그리기 객체에서 읽어 갈고리에 넘긴다.
 * partial 은 26.3 의 화면이 받던 것과 같은 값(지난 프레임 뒤에 지난 틱 수)이고 위치 보간 값이 아니다.
 */
public abstract class BaseScreen extends Screen {
	/** 처리 중인 휠의 가로 값. 갈고리(wheel)는 세로 값만 받으므로, 바닐라에 넘길 때 이 값을 함께 준다. */
	private double wheelX;

	protected BaseScreen(Component title) {
		super(title);
	}

	@Override
	public final void extractBackground(GuiGraphicsExtractor graphics) {
		drawBackground(Canvas.of(graphics), graphics.mouseX(), graphics.mouseY(), graphics.partialTicks());
	}

	@Override
	public final void extractRenderState(GuiGraphicsExtractor graphics) {
		draw(Canvas.of(graphics), graphics.mouseX(), graphics.mouseY(), graphics.partialTicks());
	}

	/** 배경. 기본: 바닐라 배경 (월드 위에서는 흐림과 어둡게, 월드 밖에서는 파노라마). 26.x 의 바닐라는 draw 보다 먼저 따로 부른다. */
	protected void drawBackground(Canvas canvas, int mouseX, int mouseY, float partial) {
		super.extractBackground(canvas.raw());
	}

	/** 화면. 기본: 바닐라 (위젯). 재정의하면 super.draw 를 먼저 부르고 그 위에 그린다. */
	protected void draw(Canvas canvas, int mouseX, int mouseY, float partial) {
		super.extractRenderState(canvas.raw());
	}

	@Override
	public final boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		return mouseDown(new Click(event, doubleClick));
	}

	@Override
	public final boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
		return mouseDrag(new Click(event, false), dragX, dragY);
	}

	@Override
	public final boolean mouseReleased(MouseButtonEvent event) {
		return mouseUp(new Click(event, false));
	}

	@Override
	public final boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		wheelX = scrollX;
		return wheel(mouseX, mouseY, scrollY);
	}

	@Override
	public final boolean keyPressed(KeyEvent event) {
		return keyDown(new KeyPress(event));
	}

	@Override
	public final boolean keyReleased(KeyEvent event) {
		return keyUp(new KeyPress(event));
	}

	/** 마우스 버튼을 눌렀다. 기본: 바닐라 (그 자리의 위젯이 받고 초점을 얻는다). */
	protected boolean mouseDown(Click click) {
		return super.mouseClicked(click.event, click.doubleClick);
	}

	/** 누른 채 끈다. dragX, dragY 는 지난번부터 움직인 거리. 기본: 바닐라. */
	protected boolean mouseDrag(Click click, double dragX, double dragY) {
		return super.mouseDragged(click.event, dragX, dragY);
	}

	/** 마우스 버튼을 뗐다. 기본: 바닐라. */
	protected boolean mouseUp(Click click) {
		return super.mouseReleased(click.event);
	}

	/** 휠. amount 는 세로로 굴린 양 (위로 굴리면 양수). 기본: 바닐라 (커서 아래의 위젯이 받는다). */
	protected boolean wheel(double mouseX, double mouseY, double amount) {
		return super.mouseScrolled(mouseX, mouseY, wheelX, amount);
	}

	/** 지금 처리 중인 휠을 위젯에 넘긴다 (가로 값도 바닐라가 넘긴 그대로). wheel 안에서만 부른다. */
	protected final boolean passWheel(GuiEventListener listener, double mouseX, double mouseY, double amount) {
		return listener.mouseScrolled(mouseX, mouseY, wheelX, amount);
	}

	/** 키를 눌렀다 (누르고 있어서 되풀이된 것도). 기본: 바닐라 (Esc 로 닫기, Tab·방향키로 초점 옮기기, 초점이 있는 위젯에 넘기기). */
	protected boolean keyDown(KeyPress key) {
		return super.keyPressed(key.event);
	}

	/** 키를 뗐다. 기본: 바닐라. */
	protected boolean keyUp(KeyPress key) {
		return super.keyReleased(key.event);
	}

	/** 이번 프레임에 커서 곁에 띄울 툴팁. draw 안에서 부른다. */
	protected final void tooltip(Canvas canvas, List<FormattedCharSequence> lines, int mouseX, int mouseY) {
		canvas.raw().setTooltipForNextFrame(lines, mouseX, mouseY);
	}

	@Override
	protected final void setInitialFocus() {
		if (focusesFirstWidget()) {
			super.setInitialFocus();
		}
	}

	/** 키보드를 쓰던 사람이 화면을 열면 바닐라처럼 첫 위젯에 초점을 줄지. 기본: 준다. */
	protected boolean focusesFirstWidget() {
		return true;
	}
}
