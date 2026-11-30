package io.github.lhj080902.cafeteria.gui;

import io.github.lhj080902.cafeteria.module.setting.ColorSetting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 사용자 지정 색상 고르기. 빨강·초록·파랑·투명도 슬라이더, 16진수 입력(#RRGGBB 또는 #AARRGGBB), 기본 색상표 중 무엇으로든 정한다.
 * [완료]를 누르면 설정에 넣고, [취소]나 Esc 면 원래 색 그대로 돌아간다.
 */
public class ColorPickerScreen extends Screen {
	private static final int SLIDER_WIDTH = 200;
	private static final int SWATCH = 14;

	private final Screen parent;
	private final ColorSetting setting;
	/** 고르는 중인 색 (ARGB). */
	private int color;
	private final List<ChannelSlider> sliders = new ArrayList<>();
	private EditBox hex;
	/** 16진수 입력창을 코드에서 고치는 동안에는 입력창의 응답을 무시한다. */
	private boolean updatingHex;

	public ColorPickerScreen(Screen parent, ColorSetting setting) {
		super(setting.label());
		this.parent = parent;
		this.setting = setting;
		this.color = setting.get();
	}

	/** 고르는 중인 색 (게임 테스트용). */
	public int color() {
		return color;
	}

	@Override
	protected void init() {
		sliders.clear();
		int left = width / 2 - SLIDER_WIDTH / 2;
		int top = 50;
		String[] channels = {"red", "green", "blue", "alpha"};
		int[] shifts = {16, 8, 0, 24};

		for (int i = 0; i < channels.length; i++) {
			ChannelSlider slider = new ChannelSlider(left, top + i * 24, Component.translatable("cafeteria.color." + channels[i]), shifts[i]);
			sliders.add(slider);
			addRenderableWidget(slider);
		}

		int y = top + channels.length * 24 + 4;
		hex = new EditBox(font, left, y, SLIDER_WIDTH, 20, Component.translatable("cafeteria.color.hex"));
		hex.setMaxLength(9);
		hex.setValue(String.format("#%08X", color));
		hex.setResponder(this::onHexTyped);
		addRenderableWidget(hex);

		y += 28;
		int paletteWidth = ColorSetting.PALETTE.length * (SWATCH + 2) - 2;

		for (int i = 0; i < ColorSetting.PALETTE.length; i++) {
			int swatch = ColorSetting.PALETTE[i];
			addRenderableWidget(new SwatchButton(width / 2 - paletteWidth / 2 + i * (SWATCH + 2), y, swatch));
		}

		int buttonY = Math.min(height - 26, y + SWATCH + 14);
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> {
			setting.set(color);
			minecraft.setScreen(parent);
		}).bounds(width / 2 - 104, buttonY, 100, 20).build());
		addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, button -> onClose()).bounds(width / 2 + 4, buttonY, 100, 20).build());
	}

	/** 16진수 입력: #RRGGBB 면 불투명, #AARRGGBB 면 투명도까지. 형식이 맞을 때만 반영한다. */
	private void onHexTyped(String value) {
		if (updatingHex) {
			return;
		}

		Integer parsed = parseHex(value);

		if (parsed != null) {
			color = parsed;

			for (ChannelSlider slider : sliders) {
				slider.sync();
			}
		}
	}

	/** "#RRGGBB" 또는 "#AARRGGBB" (앞의 #은 없어도 된다) 를 ARGB 로. 형식이 틀리면 null. */
	public static Integer parseHex(String value) {
		String text = value.strip();

		if (text.startsWith("#")) {
			text = text.substring(1);
		}

		if (!text.matches("[0-9a-fA-F]{6}|[0-9a-fA-F]{8}")) {
			return null;
		}

		long parsed = Long.parseLong(text, 16);
		return text.length() == 6 ? (int) (0xFF000000L | parsed) : (int) parsed;
	}

	private void setColor(int value) {
		color = value;

		for (ChannelSlider slider : sliders) {
			slider.sync();
		}

		updatingHex = true;
		hex.setValue(String.format("#%08X", color));
		updatingHex = false;
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		graphics.drawCenteredString(font, title, width / 2, 14, 0xFFFFFFFF);
		// 미리보기: 투명도가 보이도록 체크무늬 위에 그린다.
		int x = width / 2 - 20;
		int y = 28;
		graphics.fill(x - 1, y - 1, x + 41, y + 17, 0xFF000000);

		for (int i = 0; i < 8; i++) {
			for (int j = 0; j < 4; j++) {
				graphics.fill(x + i * 5, y + j * 4, x + i * 5 + 5, y + j * 4 + 4, (i + j) % 2 == 0 ? 0xFFFFFFFF : 0xFFBBBBBB);
			}
		}

		graphics.fill(x, y, x + 40, y + 16, color);
	}

	@Override
	public void onClose() {
		minecraft.setScreen(parent);
	}

	/** 한 채널(0~255) 슬라이더. shift 는 ARGB 안에서 그 채널의 비트 위치. */
	private class ChannelSlider extends AbstractSliderButton {
		private final Component name;
		private final int shift;

		ChannelSlider(int x, int y, Component name, int shift) {
			super(x, y, SLIDER_WIDTH, 20, Component.empty(), (color >>> shift & 0xFF) / 255.0);
			this.name = name;
			this.shift = shift;
			updateMessage();
		}

		void sync() {
			value = (color >>> shift & 0xFF) / 255.0;
			updateMessage();
		}

		@Override
		protected void updateMessage() {
			setMessage(Component.empty().append(name).append(": " + (int) Math.round(value * 255.0)));
		}

		@Override
		protected void applyValue() {
			int channel = (int) Math.round(value * 255.0);
			int next = (color & ~(0xFF << shift)) | (channel << shift);
			color = next;
			updatingHex = true;
			hex.setValue(String.format("#%08X", color));
			updatingHex = false;
		}
	}

	/** 기본 색상표의 한 칸. 누르면 그 색(투명도는 지금 값 유지)으로 바꾼다. */
	private class SwatchButton extends Button {
		private final int swatch;

		SwatchButton(int x, int y, int swatch) {
			super(x, y, SWATCH, SWATCH, Component.empty(), button -> {
			}, DEFAULT_NARRATION);
			this.swatch = swatch;
		}

		@Override
		public void onPress() {
			setColor((color & 0xFF000000) | (swatch & 0xFFFFFF));
		}

		@Override
		protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
			graphics.fill(getX() - 1, getY() - 1, getX() + width + 1, getY() + height + 1, isHovered() ? 0xFFFFFFFF : 0xFF000000);
			graphics.fill(getX(), getY(), getX() + width, getY() + height, swatch | 0xFF000000);
		}
	}
}
