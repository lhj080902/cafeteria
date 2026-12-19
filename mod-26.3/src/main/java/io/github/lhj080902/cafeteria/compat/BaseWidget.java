package io.github.lhj080902.cafeteria.compat;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Cafeteria 위젯의 바탕들 (26.3). 판마다 이름과 인수가 다른 바닐라 위젯의 그리기·입력 메서드를 한 모양의 갈고리로 넘긴다.
 * 그 바닐라 메서드들은 final 이고, 갈고리의 기본 동작(super)은 바닐라 그대로다.
 */
public final class BaseWidget {
	private BaseWidget() {
	}

	/** 누르면 일하는 위젯 (AbstractButton). 기본 그림은 바닐라 버튼이다. */
	public abstract static class Pressable extends AbstractButton {
		protected Pressable(int x, int y, int width, int height, Component message) {
			super(x, y, width, height, message);
		}

		@Override
		public final void onPress(InputWithModifiers input) {
			press();
		}

		/** 눌렀다 (마우스, Enter·Space). */
		protected abstract void press();

		@Override
		protected final void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
			drawButton(Canvas.of(graphics), mouseX, mouseY);
		}

		/** 위젯을 그린다. 기본: 바닐라 버튼 (바탕 그림과 가운데 글자, Button.Plain 과 같다). */
		protected void drawButton(Canvas canvas, int mouseX, int mouseY) {
			GuiGraphicsExtractor graphics = canvas.raw();
			extractDefaultSprite(graphics);
			extractDefaultLabel(graphics.textRendererForWidget(this, GuiGraphicsExtractor.HoveredTextEffects.NONE));
		}
	}

	/** 그림을 스스로 그리는 슬라이더 (AbstractSliderButton). 끌기와 값 바꾸기는 바닐라 그대로다. */
	public abstract static class Slider extends AbstractSliderButton {
		protected Slider(int x, int y, int width, int height, Component message, double value) {
			super(x, y, width, height, message, value);
		}

		@Override
		public final void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
			drawSlider(Canvas.of(graphics), mouseX, mouseY);
			// 커서 모양은 바닐라 슬라이더의 그리기가 정하는데, 그것을 대신하므로 여기서 정한다.
			handleCursor(graphics);
		}

		/** 슬라이더를 그린다 (바닐라 그림 대신). */
		protected abstract void drawSlider(Canvas canvas, int mouseX, int mouseY);

		@Override
		public final boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
			return wheel(mouseX, mouseY, scrollY);
		}

		/** 커서 아래에서 휠을 굴렸다. amount 는 세로로 굴린 양 (위로 굴리면 양수). */
		protected abstract boolean wheel(double mouseX, double mouseY, double amount);

		@Override
		public final boolean keyPressed(KeyEvent event) {
			return keyDown(new KeyPress(event));
		}

		/** 초점이 있을 때 키를 눌렀다. 기본: 바닐라. */
		protected boolean keyDown(KeyPress key) {
			return super.keyPressed(key.event);
		}
	}

	/** 글자를 치는 칸 (EditBox). 글자 입력은 바닐라 그대로고, 누르기·끌기·떼기와 그리기를 한 모양의 갈고리로 넘긴다. */
	public abstract static class TextBox extends EditBox {
		/** 그리는 중인 프레임의 틱 값. 기본 그림(바닐라)에 그대로 넘긴다. */
		private float partial;

		protected TextBox(Font font, int x, int y, int width, int height, Component message) {
			super(font, x, y, width, height, message);
		}

		@Override
		public final void onClick(MouseButtonEvent event, boolean doubleClick) {
			click(new Click(event, doubleClick));
		}

		/** 칸을 왼쪽 클릭했다 (isMouseOver 안). 기본: 바닐라 (누른 자리로 커서를 옮기고, 두 번 누르면 낱말을 고른다. 글자 칸 오른쪽 밖은 글자 칸 끝으로 본다). */
		protected void click(Click click) {
			super.onClick(click.event, click.doubleClick);
		}

		@Override
		protected final void onDrag(MouseButtonEvent event, double dragX, double dragY) {
			drag(new Click(event, false), dragX, dragY);
		}

		/** 칸을 누른 채 끈다. 기본: 바닐라 (끈 만큼 글자를 고른다). */
		protected void drag(Click click, double dragX, double dragY) {
			super.onDrag(click.event, dragX, dragY);
		}

		@Override
		public final void onRelease(MouseButtonEvent event) {
			release(new Click(event, false));
		}

		/** 칸을 누르던 왼쪽 버튼을 뗐다. 기본: 바닐라. */
		protected void release(Click click) {
			super.onRelease(click.event);
		}

		@Override
		public final void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
			partial = partialTick;
			drawBox(Canvas.of(graphics), mouseX, mouseY);
		}

		/** 칸을 그린다. 기본: 바닐라 (글자, 커서, 안내 글). */
		protected void drawBox(Canvas canvas, int mouseX, int mouseY) {
			super.extractWidgetRenderState(canvas.raw(), mouseX, mouseY, partial);
		}
	}
}
