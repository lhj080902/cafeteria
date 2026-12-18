package io.github.lhj080902.cafeteria.compat;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;

/**
 * 툴팁에 넣는 그림 (1.20.1, 1.21.4). 판마다 이름과 인수가 다른 바닐라의 높이·그리기 함수를 height 와 draw 로 넘긴다.
 * 두 판의 함수를 모두 적어 둔다. 그 판의 바닐라에 없는 쪽은 아무도 부르지 않는다.
 */
public interface BaseTooltip extends ClientTooltipComponent {
	/** 그림의 높이. */
	int height();

	/** 왼쪽 위가 (x, y) 인 자리에 그림을 그린다. */
	void draw(Canvas canvas, Font font, int x, int y);

	/** 1.21.4 의 높이. */
	default int getHeight(Font font) {
		return height();
	}

	/** 1.20.1 의 높이. */
	default int getHeight() {
		return height();
	}

	/** 1.21.4 의 그리기. */
	default void renderImage(Font font, int x, int y, int width, int height, GuiGraphics graphics) {
		draw(new Canvas(graphics), font, x, y);
	}

	/** 1.20.1 의 그리기. */
	default void renderImage(Font font, int x, int y, GuiGraphics graphics) {
		draw(new Canvas(graphics), font, x, y);
	}
}
