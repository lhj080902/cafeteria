package io.github.lhj080902.cafeteria.compat;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/**
 * Cafeteria 위젯의 바탕들 (26.4). 판마다 이름과 인수가 다른 바닐라 위젯의 그리기·입력 메서드를 한 모양의 갈고리로 넘긴다.
 * 그 바닐라 메서드들은 final 이고, 갈고리의 기본 동작(super)은 바닐라 그대로다.
 * 26.4 의 그리기 메서드는 커서 위치를 받지 않으므로 그리기 객체에서 읽어 넘긴다.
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
		protected final void extractContents(GuiGraphicsExtractor graphics) {
			drawButton(Canvas.of(graphics), graphics.mouseX(), graphics.mouseY());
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
		public final void extractWidgetRenderState(GuiGraphicsExtractor graphics) {
			drawSlider(Canvas.of(graphics), graphics.mouseX(), graphics.mouseY());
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
}
