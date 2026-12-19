package io.github.lhj080902.cafeteria.compat;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/**
 * 누르는 일을 스스로 정하는 바닐라 버튼 (1.20.1, 1.21.4). 판마다 인수가 다른 누르기·그리기를 한 모양의 갈고리로 넘긴다.
 * Button 이라 바닐라와 Fabric 게임 테스트가 보통 버튼으로 찾고 누른다.
 */
public abstract class BaseButton extends Button {
	/** 그리는 중인 프레임의 틱 값. 기본 그림(바닐라)에 그대로 넘긴다. */
	private float partial;

	protected BaseButton(int x, int y, int width, int height, Component message) {
		super(x, y, width, height, message, button -> {
		}, DEFAULT_NARRATION);
	}

	@Override
	public final void onPress() {
		press();
	}

	/** 버튼을 눌렀다 (마우스, Enter·Space). */
	protected abstract void press();

	@Override
	protected final void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		partial = partialTick;
		drawButton(Canvas.of(graphics), mouseX, mouseY);
	}

	/** 버튼을 그린다. 기본: 바닐라 버튼 (바탕 그림과 가운데 글자. Cafeteria 화면에서는 PanelWidgetMixin 이 바탕을 평평하게 바꾼다). */
	protected void drawButton(Canvas canvas, int mouseX, int mouseY) {
		super.renderWidget(canvas.raw(), mouseX, mouseY, partial);
	}
}
