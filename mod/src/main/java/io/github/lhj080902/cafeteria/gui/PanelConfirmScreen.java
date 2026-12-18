package io.github.lhj080902.cafeteria.gui;

import io.github.lhj080902.cafeteria.compat.Canvas;
import io.github.lhj080902.cafeteria.util.MathUtil;
import it.unimi.dsi.fastutil.booleans.BooleanConsumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/** 목록 화면과 같은 바탕과 버튼을 입힌 확인 화면. 글과 버튼의 자리, 동작은 바닐라 그대로다. */
class PanelConfirmScreen extends ConfirmScreen implements PanelStyled {
	/** 바닐라 버튼 줄(310)의 양옆에 여백을 더한 폭. */
	private static final int WIDTH = 326;

	private final Component message;
	private int buttonY;

	PanelConfirmScreen(BooleanConsumer callback, Component title, Component message, Component yes) {
		super(callback, title, message, yes, CommonComponents.GUI_CANCEL);
		this.message = message;
	}

	@Override
	protected void addButtons(int y) {
		super.addButtons(y);
		buttonY = y;
	}

	@Override
	public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.renderBackground(graphics, mouseX, mouseY, partialTick);
		// 바닐라가 제목을 놓는 높이 (ConfirmScreen#titleTop). 글은 바닐라와 같은 폭에서 줄을 바꾼다.
		int titleY = MathUtil.clamp((height - font.split(message, this.width - 50).size() * 9) / 2 - 29, 10, 80);
		int panelWidth = Math.min(WIDTH, this.width);
		CafeteriaScreen.renderPanel(Canvas.of(graphics), (this.width - panelWidth) / 2, titleY - 10, panelWidth, buttonY + 28 - titleY + 10);
	}
}
