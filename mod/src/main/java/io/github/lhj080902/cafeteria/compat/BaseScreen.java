package io.github.lhj080902.cafeteria.compat;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;

/**
 * Cafeteria 화면의 바탕 (1.21.4). 판마다 이름과 인수가 다른 바닐라 화면의 그리기·입력 메서드를 한 모양의 갈고리로 넘긴다.
 * 공통 코드의 화면은 바닐라 메서드 대신 갈고리를 재정의하고, 갈고리의 기본 동작(super)은 바닐라 그대로다.
 * 그 바닐라 메서드들은 final 이라 공통 코드가 판마다 다른 이름을 재정의하는 일이 없다.
 * <p>
 * 그리기: drawBackground 가 배경을, draw 가 위젯과 그 위의 것을 그린다. 배경은 draw 의 위젯보다 먼저 그려지지만,
 * draw 안에서 super.draw 앞에 한 일이 배경보다 먼저인지는 판마다 다르다 (1.x 는 super.draw 가 배경을 그리고, 26.x 는 바닐라가 따로 먼저 그린다).
 * 그래서 super.draw 앞에서는 그리지 않고 위젯의 상태만 바꾼다.
 */
public abstract class BaseScreen extends Screen {
	/** 처리 중인 휠의 가로 값. 갈고리(wheel)는 세로 값만 받으므로, 바닐라에 넘길 때 이 값을 함께 준다. */
	private double wheelX;

	protected BaseScreen(Component title) {
		super(title);
	}

	@Override
	public final void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		drawBackground(Canvas.of(graphics), mouseX, mouseY, partialTick);
	}

	@Override
	public final void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		draw(Canvas.of(graphics), mouseX, mouseY, partialTick);
	}

	/** 배경. 기본: 바닐라 배경 (월드 위에서는 흐림과 어둡게, 월드 밖에서는 파노라마). */
	protected void drawBackground(Canvas canvas, int mouseX, int mouseY, float partial) {
		super.renderBackground(canvas.raw(), mouseX, mouseY, partial);
	}

	/** 화면. 기본: 바닐라 (1.21.4 는 배경(drawBackground)을 그린 뒤 위젯). 재정의하면 super.draw 를 먼저 부르고 그 위에 그린다. */
	protected void draw(Canvas canvas, int mouseX, int mouseY, float partial) {
		super.render(canvas.raw(), mouseX, mouseY, partial);
	}

	@Override
	public final boolean mouseClicked(double mouseX, double mouseY, int button) {
		return mouseDown(new Click(mouseX, mouseY, button));
	}

	@Override
	public final boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
		return mouseDrag(new Click(mouseX, mouseY, button), dragX, dragY);
	}

	@Override
	public final boolean mouseReleased(double mouseX, double mouseY, int button) {
		return mouseUp(new Click(mouseX, mouseY, button));
	}

	@Override
	public final boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		wheelX = scrollX;
		return wheel(mouseX, mouseY, scrollY);
	}

	@Override
	public final boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		return keyDown(new KeyPress(keyCode, scanCode, modifiers));
	}

	@Override
	public final boolean keyReleased(int keyCode, int scanCode, int modifiers) {
		return keyUp(new KeyPress(keyCode, scanCode, modifiers));
	}

	/** 마우스 버튼을 눌렀다. 기본: 바닐라 (그 자리의 위젯이 받고 초점을 얻는다). */
	protected boolean mouseDown(Click click) {
		return super.mouseClicked(click.x(), click.y(), click.button());
	}

	/** 누른 채 끈다. dragX, dragY 는 지난번부터 움직인 거리. 기본: 바닐라. */
	protected boolean mouseDrag(Click click, double dragX, double dragY) {
		return super.mouseDragged(click.x(), click.y(), click.button(), dragX, dragY);
	}

	/** 마우스 버튼을 뗐다. 기본: 바닐라. */
	protected boolean mouseUp(Click click) {
		return super.mouseReleased(click.x(), click.y(), click.button());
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
		return super.keyPressed(key.keyCode, key.scanCode, key.modifiers);
	}

	/** 키를 뗐다. 기본: 바닐라. */
	protected boolean keyUp(KeyPress key) {
		return super.keyReleased(key.keyCode, key.scanCode, key.modifiers);
	}

	/** 이번 프레임에 커서 곁에 띄울 툴팁. draw 안에서 부른다. */
	protected final void tooltip(Canvas canvas, List<FormattedCharSequence> lines, int mouseX, int mouseY) {
		setTooltipForNextRenderPass(lines);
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
