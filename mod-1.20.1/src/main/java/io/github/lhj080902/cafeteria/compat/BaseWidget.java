package io.github.lhj080902.cafeteria.compat;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

/**
 * Cafeteria 위젯의 바탕들 (1.20.1). 판마다 이름과 인수가 다른 바닐라 위젯의 그리기·입력 메서드를 한 모양의 갈고리로 넘긴다.
 * 그 바닐라 메서드들은 final 이고, 갈고리의 기본 동작(super)은 바닐라 그대로다.
 */
public final class BaseWidget {
	private BaseWidget() {
	}

	/** 누르면 일하는 위젯 (AbstractButton). 기본 그림은 바닐라 버튼이다. */
	public abstract static class Pressable extends AbstractButton {
		/** 그리는 중인 프레임의 틱 값. 기본 그림(바닐라)에 그대로 넘긴다. */
		private float partial;

		protected Pressable(int x, int y, int width, int height, Component message) {
			super(x, y, width, height, message);
		}

		@Override
		public final void onPress() {
			press();
		}

		/** 눌렀다 (마우스, Enter·Space). */
		protected abstract void press();

		@Override
		protected final void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
			partial = partialTick;
			drawButton(Canvas.of(graphics), mouseX, mouseY);
		}

		/** 위젯을 그린다. 기본: 바닐라 버튼 (바탕 그림과 가운데 글자). */
		protected void drawButton(Canvas canvas, int mouseX, int mouseY) {
			super.renderWidget(canvas.raw(), mouseX, mouseY, partial);
		}
	}

	/** 그림을 스스로 그리는 슬라이더 (AbstractSliderButton). 끌기와 값 바꾸기는 바닐라 그대로다. */
	public abstract static class Slider extends AbstractSliderButton {
		protected Slider(int x, int y, int width, int height, Component message, double value) {
			super(x, y, width, height, message, value);
		}

		@Override
		public final void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
			drawSlider(Canvas.of(graphics), mouseX, mouseY);
		}

		/** 슬라이더를 그린다 (바닐라 그림 대신). */
		protected abstract void drawSlider(Canvas canvas, int mouseX, int mouseY);

		/** 1.20.1 의 휠은 세로 값 하나만 넘긴다. */
		@Override
		public final boolean mouseScrolled(double mouseX, double mouseY, double delta) {
			return wheel(mouseX, mouseY, delta);
		}

		/** 커서 아래에서 휠을 굴렸다. amount 는 세로로 굴린 양 (위로 굴리면 양수). */
		protected abstract boolean wheel(double mouseX, double mouseY, double amount);

		@Override
		public final boolean keyPressed(int keyCode, int scanCode, int modifiers) {
			return keyDown(new KeyPress(keyCode, scanCode, modifiers));
		}

		/** 초점이 있을 때 키를 눌렀다. 기본: 바닐라. */
		protected boolean keyDown(KeyPress key) {
			return super.keyPressed(key.keyCode, key.scanCode, key.modifiers);
		}
	}

	/** 글자를 치는 칸 (EditBox). 글자 입력은 바닐라 그대로고, 누르기·끌기·떼기와 그리기를 한 모양의 갈고리로 넘긴다. */
	public abstract static class TextBox extends EditBox {
		/** 그리는 중인 프레임의 틱 값. 기본 그림(바닐라)에 그대로 넘긴다. */
		private float partial;

		protected TextBox(Font font, int x, int y, int width, int height, Component message) {
			super(font, x, y, width, height, message);
		}

		/** 1.20.1 의 위젯은 누른 곳을 isMouseOver 가 아니라 이 메서드(위젯의 네모)로 본다. 1.21.4 처럼 isMouseOver 로 본다 (isMouseOver 를 넓힌 칸은 넓힌 곳을 눌러도 받는다). */
		@Override
		protected final boolean clicked(double mouseX, double mouseY) {
			return isMouseOver(mouseX, mouseY);
		}

		@Override
		public final void onClick(double mouseX, double mouseY) {
			click(new Click(mouseX, mouseY, Keys.MOUSE_LEFT));
		}

		/**
		 * 칸을 왼쪽 클릭했다 (isMouseOver 안). 기본: 바닐라 (누른 자리로 커서를 옮긴다).
		 * 글자 칸 오른쪽 밖을 누른 것은 26.x 의 EditBox 처럼 글자 칸 끝을 누른 것으로 본다. 1.20.1 의 위젯에는 getRight 가 없다.
		 */
		protected void click(Click click) {
			super.onClick(Math.min(click.x(), getX() + getWidth() - 1), click.y());
		}

		@Override
		protected final void onDrag(double mouseX, double mouseY, double dragX, double dragY) {
			drag(new Click(mouseX, mouseY, Keys.MOUSE_LEFT), dragX, dragY);
		}

		/** 칸을 누른 채 끈다. 기본: 바닐라 (1.20.1 의 EditBox 는 아무것도 하지 않는다). */
		protected void drag(Click click, double dragX, double dragY) {
			super.onDrag(click.x(), click.y(), dragX, dragY);
		}

		@Override
		public final void onRelease(double mouseX, double mouseY) {
			release(new Click(mouseX, mouseY, Keys.MOUSE_LEFT));
		}

		/** 칸을 누르던 왼쪽 버튼을 뗐다. 기본: 바닐라. */
		protected void release(Click click) {
			super.onRelease(click.x(), click.y());
		}

		@Override
		public final void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
			partial = partialTick;
			drawBox(Canvas.of(graphics), mouseX, mouseY);
		}

		/** 칸을 그린다. 기본: 바닐라 (글자, 커서, 안내 글). */
		protected void drawBox(Canvas canvas, int mouseX, int mouseY) {
			super.renderWidget(canvas.raw(), mouseX, mouseY, partial);
		}
	}
}
