package io.github.lhj080902.cafeteria.gui;

import io.github.lhj080902.cafeteria.KeyState;
import io.github.lhj080902.cafeteria.config.ConfigManager;
import io.github.lhj080902.cafeteria.module.setting.ColorSetting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * 사용자 지정 색상 고르기 (그림판·포토샵의 색 고르기와 같은 방식).
 * <ul>
 *   <li>위쪽 가로 막대: 색상(빨강 → 노랑 → 초록 → 하늘 → 파랑 → 보라 → 빨강).</li>
 *   <li>가운데 큰 네모: 왼쪽으로 갈수록 연하게(하얗게), 오른쪽으로 갈수록 진하게, 아래로 갈수록 어둡게(까맣게).</li>
 *   <li>오른쪽 세로 막대: 불투명도 (위가 불투명, 아래가 투명).</li>
 *   <li>16진수 입력(#RRGGBB 또는 #AARRGGBB)과 기본 색상표로도 고를 수 있다.</li>
 * </ul>
 * [완료]를 누르면 설정에 넣고, [취소]나 Esc 면 원래 색 그대로 돌아간다.
 */
public class ColorPickerScreen extends Screen {
	private static final int SQUARE = 120;
	private static final int BAR = 12;
	private static final int GAP = 8;
	private static final int SWATCH = 14;

	private final Screen parent;
	private final ColorSetting setting;
	/** 색상(0~1), 진하기(0~1), 밝기(0~1), 불투명도(0~255). 이 넷으로 색을 만든다. */
	private float hue;
	private float saturation;
	private float brightness;
	private int alpha;
	/** 16진수·색상표로 정한 색은 그대로 돌려준다 (색상·진하기·밝기로 바꿨다 되돌리면 1 씩 어긋날 수 있다). 막대·네모를 만지면 비운다. */
	private Integer exact;
	private EditBox hex;
	/** 16진수 입력창을 코드에서 고치는 동안에는 입력창의 응답을 무시한다. */
	private boolean updatingHex;
	/** 마우스로 끌고 있는 곳: 0 없음, 1 색상 막대, 2 큰 네모, 3 불투명도 막대. */
	private int dragging;

	public ColorPickerScreen(Screen parent, ColorSetting setting) {
		super(setting.label());
		this.parent = parent;
		this.setting = setting;
		setFromArgb(setting.get());
	}

	/** 고르는 중인 색 (ARGB, 게임 테스트용). */
	public int color() {
		if (exact != null) {
			return exact;
		}

		return (alpha << 24) | (Mth.hsvToRgb(hue, saturation, brightness) & 0xFFFFFF);
	}

	private void setFromArgb(int argb) {
		exact = argb;
		alpha = argb >>> 24;
		float[] hsv = rgbToHsv(argb);
		// 무채색(회색·흰색·검정)은 색상이 정해지지 않으므로 지금 색상을 그대로 둔다.
		if (hsv[1] > 0.0F && hsv[2] > 0.0F) {
			hue = hsv[0];
		}

		saturation = hsv[1];
		brightness = hsv[2];
	}

	private static float[] rgbToHsv(int argb) {
		float r = (argb >> 16 & 0xFF) / 255.0F;
		float g = (argb >> 8 & 0xFF) / 255.0F;
		float b = (argb & 0xFF) / 255.0F;
		float max = Math.max(r, Math.max(g, b));
		float min = Math.min(r, Math.min(g, b));
		float delta = max - min;
		float h = 0.0F;

		if (delta > 0.0F) {
			if (max == r) {
				h = ((g - b) / delta) / 6.0F;
			} else if (max == g) {
				h = ((b - r) / delta + 2.0F) / 6.0F;
			} else {
				h = ((r - g) / delta + 4.0F) / 6.0F;
			}

			if (h < 0.0F) {
				h += 1.0F;
			}
		}

		return new float[] {h, max == 0.0F ? 0.0F : delta / max, max};
	}

	// 배치: 가운데에 [큰 네모][불투명도 막대], 그 위에 색상 막대.
	private int squareX() {
		return width / 2 - (SQUARE + GAP + BAR) / 2;
	}

	private int hueY() {
		return 30;
	}

	private int squareY() {
		return hueY() + BAR + GAP;
	}

	private int alphaX() {
		return squareX() + SQUARE + GAP;
	}

	/** 큰 네모의 화면 위치와 크기 (게임 테스트용): x, y, 한 변. */
	public int[] squareBounds() {
		return new int[] {squareX(), squareY(), SQUARE};
	}

	/** 색상 막대의 화면 위치와 크기 (게임 테스트용): x, y, 폭, 높이. */
	public int[] hueBarBounds() {
		return new int[] {squareX(), hueY(), SQUARE, BAR};
	}

	@Override
	protected void init() {
		int y = squareY() + SQUARE + GAP;
		hex = new EditBox(font, squareX(), y, SQUARE + GAP + BAR, 20, Component.translatable("cafeteria.color.hex"));
		hex.setMaxLength(9);
		hex.setResponder(this::onHexTyped);
		addRenderableWidget(hex);
		syncHex();

		y += 26;
		int paletteWidth = ColorSetting.PALETTE.length * (SWATCH + 2) - 2;

		for (int i = 0; i < ColorSetting.PALETTE.length; i++) {
			addRenderableWidget(new SwatchButton(width / 2 - paletteWidth / 2 + i * (SWATCH + 2), y, ColorSetting.PALETTE[i]));
		}

		int buttonY = Math.min(height - 24, y + SWATCH + 8);
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> {
			setting.set(color());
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
			setFromArgb(parsed);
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

	private void syncHex() {
		updatingHex = true;
		hex.setValue(String.format("#%08X", color()));
		updatingHex = false;
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (button == 0) {
			if (inside(mouseX, mouseY, squareX(), hueY(), SQUARE, BAR)) {
				dragging = 1;
			} else if (inside(mouseX, mouseY, squareX(), squareY(), SQUARE, SQUARE)) {
				dragging = 2;
			} else if (inside(mouseX, mouseY, alphaX(), squareY(), BAR, SQUARE)) {
				dragging = 3;
			}

			if (dragging != 0) {
				pick(mouseX, mouseY);
				return true;
			}
		}

		return super.mouseClicked(mouseX, mouseY, button);
	}

	@Override
	public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
		if (dragging != 0) {
			pick(mouseX, mouseY);
			return true;
		}

		return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
	}

	@Override
	public boolean mouseReleased(double mouseX, double mouseY, int button) {
		dragging = 0;
		return super.mouseReleased(mouseX, mouseY, button);
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		// 메뉴 키는 [취소]와 같다: 고르던 색은 버리고 게임으로 돌아간다. 앞의 세부 화면에서 바꾼 값은 저장한다.
		if (KeyState.closesMenu(this, keyCode, scanCode)) {
			ConfigManager.save();
			minecraft.setScreen(null);
			return true;
		}

		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	private static boolean inside(double x, double y, int left, int top, int w, int h) {
		return x >= left && x < left + w && y >= top && y < top + h;
	}

	/** 끌고 있는 곳에 맞춰 색을 바꾼다. 막대·네모 밖으로 끌어도 끝값에 머문다. */
	private void pick(double mouseX, double mouseY) {
		exact = null;
		float x = (float) Mth.clamp((mouseX - squareX()) / (SQUARE - 1), 0.0, 1.0);
		float y = (float) Mth.clamp((mouseY - squareY()) / (SQUARE - 1), 0.0, 1.0);

		switch (dragging) {
			case 1 -> hue = Math.min(x, 0.999F);
			case 2 -> {
				saturation = x;
				brightness = 1.0F - y;
			}
			case 3 -> alpha = Math.round((1.0F - y) * 255.0F);
			default -> {
				return;
			}
		}

		syncHex();
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		graphics.drawCenteredString(font, title, width / 2, 10, 0xFFFFFFFF);
		int sx = squareX();
		int sy = squareY();

		// 색상 막대: 한 줄씩 색상을 바꿔 가며 그린다.
		for (int i = 0; i < SQUARE; i++) {
			graphics.fill(sx + i, hueY(), sx + i + 1, hueY() + BAR, 0xFF000000 | Mth.hsvToRgb((float) i / SQUARE, 1.0F, 1.0F));
		}

		// 큰 네모: 세로 줄마다 위(밝음)에서 아래(검정)로 이어지는 색. 왼쪽은 하얗게, 오른쪽은 진하게.
		for (int i = 0; i < SQUARE; i++) {
			int top = 0xFF000000 | Mth.hsvToRgb(hue, (float) i / (SQUARE - 1), 1.0F);
			graphics.fillGradient(sx + i, sy, sx + i + 1, sy + SQUARE, top, 0xFF000000);
		}

		// 불투명도 막대: 체크무늬 위에 위(불투명)에서 아래(투명)로.
		int ax = alphaX();
		drawChecker(graphics, ax, sy, BAR, SQUARE);
		int rgb = Mth.hsvToRgb(hue, saturation, brightness) & 0xFFFFFF;
		graphics.fillGradient(ax, sy, ax + BAR, sy + SQUARE, 0xFF000000 | rgb, rgb);

		// 지금 고른 곳 표시.
		int hx = sx + Math.round(hue * (SQUARE - 1));
		graphics.renderOutline(hx - 1, hueY() - 1, 3, BAR + 2, 0xFFFFFFFF);
		int px = sx + Math.round(saturation * (SQUARE - 1));
		int py = sy + Math.round((1.0F - brightness) * (SQUARE - 1));
		graphics.renderOutline(px - 2, py - 2, 5, 5, brightness > 0.5F ? 0xFF000000 : 0xFFFFFFFF);
		int ay = sy + Math.round((1.0F - alpha / 255.0F) * (SQUARE - 1));
		graphics.renderOutline(ax - 1, ay - 1, BAR + 2, 3, 0xFFFFFFFF);

		// 미리보기: 원래 색(왼쪽)과 고른 색(오른쪽).
		int previewX = ax + BAR + GAP;
		drawChecker(graphics, previewX, sy, 24, 32);
		graphics.fill(previewX, sy, previewX + 24, sy + 16, setting.get());
		graphics.fill(previewX, sy + 16, previewX + 24, sy + 32, color());
		graphics.renderOutline(previewX - 1, sy - 1, 26, 34, 0xFF000000);
	}

	private static void drawChecker(GuiGraphics graphics, int x, int y, int w, int h) {
		for (int i = 0; i < w; i += 4) {
			for (int j = 0; j < h; j += 4) {
				graphics.fill(x + i, y + j, Math.min(x + w, x + i + 4), Math.min(y + h, y + j + 4), ((i + j) / 4) % 2 == 0 ? 0xFFFFFFFF : 0xFFBBBBBB);
			}
		}
	}

	@Override
	public void onClose() {
		minecraft.setScreen(parent);
	}

	/** 기본 색상표의 한 칸. 누르면 그 색(불투명도는 지금 값 유지)으로 바꾼다. */
	private class SwatchButton extends Button {
		private final int swatch;

		SwatchButton(int x, int y, int swatch) {
			super(x, y, SWATCH, SWATCH, Component.empty(), button -> {
			}, DEFAULT_NARRATION);
			this.swatch = swatch;
		}

		@Override
		public void onPress() {
			setFromArgb((ColorPickerScreen.this.alpha << 24) | (swatch & 0xFFFFFF));
			syncHex();
		}

		@Override
		protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
			graphics.fill(getX() - 1, getY() - 1, getX() + width + 1, getY() + height + 1, isHovered() ? 0xFFFFFFFF : 0xFF000000);
			graphics.fill(getX(), getY(), getX() + width, getY() + height, swatch | 0xFF000000);
		}
	}
}
