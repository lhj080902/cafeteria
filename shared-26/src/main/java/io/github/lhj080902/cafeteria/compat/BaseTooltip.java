package io.github.lhj080902.cafeteria.compat;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;

/** 툴팁에 넣는 그림 (26.3, 26.4). 바닐라의 높이·그리기 함수를 height 와 draw 로 넘긴다. */
public interface BaseTooltip extends ClientTooltipComponent {
	/** 그림의 높이. */
	int height();

	/** 왼쪽 위가 (x, y) 인 자리에 그림을 그린다. */
	void draw(Canvas canvas, Font font, int x, int y);

	@Override
	default int getHeight(Font font) {
		return height();
	}

	@Override
	default void extractImage(Font font, int x, int y, int width, int height, GuiGraphicsExtractor graphics) {
		draw(new Canvas(graphics), font, x, y);
	}
}
