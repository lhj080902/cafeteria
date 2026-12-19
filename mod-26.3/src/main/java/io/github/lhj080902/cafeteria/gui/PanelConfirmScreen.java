package io.github.lhj080902.cafeteria.gui;

import io.github.lhj080902.cafeteria.compat.Canvas;
import it.unimi.dsi.fastutil.booleans.BooleanConsumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/** 목록 화면과 같은 바탕과 버튼을 입힌 확인 화면. 글과 버튼의 자리, 동작은 바닐라 그대로다. */
class PanelConfirmScreen extends ConfirmScreen implements PanelStyled {
	/** 글과 버튼을 감싸는 바탕의 여백. 위는 강조선이 있어 조금 더 둔다. */
	private static final int MARGIN = 8;
	private static final int TOP_MARGIN = 10;

	PanelConfirmScreen(BooleanConsumer callback, Component title, Component message, Component yes) {
		super(callback, title, message, yes, CommonComponents.GUI_CANCEL);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractBackground(graphics, mouseX, mouseY, partialTick);
		CafeteriaScreen.renderPanel(Canvas.of(graphics), layout.getX() - MARGIN, layout.getY() - TOP_MARGIN, layout.getWidth() + MARGIN * 2, layout.getHeight() + TOP_MARGIN + MARGIN);
	}
}
