package io.github.lhj080902.cafeteria.gui;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.lhj080902.cafeteria.module.setting.ColorSetting;
import io.github.lhj080902.cafeteria.util.MathUtil;
import net.minecraft.client.InputType;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * 사용자 지정 색상 고르기 (그림판·포토샵의 색 고르기와 같은 방식).
 * <ul>
 *   <li>왼쪽 위 가로 막대: 색상(빨강 → 노랑 → 초록 → 하늘 → 파랑 → 보라 → 빨강).</li>
 *   <li>그 아래 큰 네모: 왼쪽으로 갈수록 연하게(하얗게), 오른쪽으로 갈수록 진하게, 아래로 갈수록 어둡게(까맣게).</li>
 *   <li>오른쪽: 색 코드(#RRGGBB)와 원래 색·고른 색, 그 아래 기본 색상표.</li>
 * </ul>
 * 색을 쓰는 곳이 모두 불투명하게 그리므로 불투명도는 고르지 않고, 저장하는 값의 알파는 늘 FF 다.
 * [완료]나 Enter 를 누르면 설정에 넣고, [취소]나 Esc 면 원래 색 그대로 돌아간다. 코드가 틀린 동안은 빨갛게 보이고 [완료]할 수 없다.
 */
public class ColorPickerScreen extends PanelScreen {
	private static final int BAR = 12;
	private static final int MAX_SQUARE = 120;
	private static final int HEX_WIDTH = 80;
	private static final int PREVIEW_WIDTH = 24;
	private static final int SWATCH = 16;
	private static final int SWATCH_GAP = 6;
	private static final int SWATCH_COLUMNS = 6;

	private final ColorSetting setting;
	/** 색상(0~1), 진하기(0~1), 밝기(0~1). 이 셋으로 색을 만든다. */
	private float hue;
	private float saturation;
	private float brightness;
	/** 코드·색상표로 정한 색은 그대로 돌려준다 (색상·진하기·밝기로 바꿨다 되돌리면 1 씩 어긋날 수 있다). 막대·네모를 만지면 비운다. */
	private Integer exact;
	private EditBox hex;
	private Button done;
	/** 코드 입력칸을 코드에서 고치는 동안에는 입력칸의 응답을 무시한다. */
	private boolean updatingHex;
	/** 마우스로 끌고 있는 곳: 0 없음, 1 색상 막대, 2 큰 네모. */
	private int dragging;
	/** 색상 막대의 왼쪽 위 (큰 네모는 그 아래). */
	private int pickX;
	private int pickY;
	private int square;

	/** 지금 초점을 키보드(Tab, 방향키)로 옮겼는지. 26.4 는 Enter 를 누르는 순간 마지막 입력을 키보드로 바꾸므로 Enter 때 물으면 늘 참이다. */
	private boolean focusedByKey;

	public ColorPickerScreen(Screen parent, ColorSetting setting) {
		super(parent, setting.label());
		this.setting = setting;
		setColor(setting.get());
	}

	@Override
	protected Component description() {
		return Component.translatable("cafeteria.setting." + setting.id() + ".desc");
	}

	/** 고르는 중인 색 (ARGB, 게임 테스트용). */
	public int color() {
		return exact != null ? exact : 0xFF000000 | Mth.hsvToRgb(hue, saturation, brightness);
	}

	private void setColor(int rgb) {
		exact = 0xFF000000 | rgb;
		float[] hsv = rgbToHsv(rgb);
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

	private int squareY() {
		return pickY + BAR + GAP;
	}

	/** 큰 네모의 화면 위치와 크기 (게임 테스트용): x, y, 한 변. */
	public int[] squareBounds() {
		return new int[] {pickX, squareY(), square};
	}

	/** 색상 막대의 화면 위치와 크기 (게임 테스트용): x, y, 폭, 높이. */
	public int[] hueBarBounds() {
		return new int[] {pickX, pickY, square, BAR};
	}

	private int codeX() {
		return pickX + square + GAP * 2;
	}

	/** 왼쪽에 색상 막대와 큰 네모, 오른쪽에 코드와 색상표. 낮은 화면에서는 네모가 작아질 뿐 굴러가지 않는다. */
	@Override
	protected void initBody(int left, int width) {
		pickX = left;
		pickY = rowY(0);
		square = Math.min(MAX_SQUARE, bodyHeight() - BAR - GAP);
		hex = new EditBox(font, codeX(), pickY, HEX_WIDTH, 20, Component.translatable("cafeteria.color.hex"));
		hex.setMaxLength(9);
		hex.setValue(code());
		hex.setResponder(this::onHexTyped);
		addRenderableWidget(hex);

		for (int i = 0; i < ColorSetting.PALETTE.length; i++) {
			addRenderableWidget(new SwatchButton(codeX() + i % SWATCH_COLUMNS * (SWATCH + SWATCH_GAP), pickY + 28 + i / SWATCH_COLUMNS * (SWATCH + SWATCH_GAP), ColorSetting.PALETTE[i]));
		}
	}

	@Override
	protected void initFixed(int left, int right, int titleY, int footerY) {
		addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, button -> onClose()).bounds(left, footerY, 80, 20).build());
		done = addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> finish()).bounds(right - 80, footerY, 80, 20).build());
	}

	private void finish() {
		setting.set(color());
		onClose();
	}

	private String code() {
		return String.format("#%06X", color() & 0xFFFFFF);
	}

	private void onHexTyped(String value) {
		if (updatingHex) {
			return;
		}

		Integer parsed = parseHex(value);

		if (parsed != null) {
			setColor(parsed);
		}

		showValid(parsed != null);
	}

	/** 틀린 코드는 빨갛게 보이고 [완료]할 수 없다. */
	private void showValid(boolean valid) {
		hex.setTextColor(valid ? 0xFFE0E0E0 : 0xFFFF5555);
		done.active = valid;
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
		hex.setValue(code());
		updatingHex = false;
		showValid(true);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		double mouseX = event.x();
		double mouseY = event.y();

		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			if (inside(mouseX, mouseY, pickX, pickY, square, BAR)) {
				dragging = 1;
			} else if (inside(mouseX, mouseY, pickX, squareY(), square, square)) {
				dragging = 2;
			}

			if (dragging != 0) {
				setFocused(null);
				pick(mouseX, mouseY);
				return true;
			}
		}

		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
		if (dragging != 0) {
			pick(event.x(), event.y());
			return true;
		}

		return super.mouseDragged(event, dragX, dragY);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		dragging = 0;
		return super.mouseReleased(event);
	}

	@Override
	public void setFocused(GuiEventListener listener) {
		super.setFocused(listener);
		focusedByKey = minecraft.getLastInputType().isKeyboard();
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		// Enter 는 [완료]다. 키보드로 다른 버튼까지 간 다음이면 그 버튼을 누른다.
		if ((event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) && !(getFocused() instanceof Button && focusedByKey)) {
			if (done.active) {
				// 마우스로 고르다 Enter 로 마친 것이면 돌아간 화면이 첫 버튼에 초점을 두지 않게 한다 (초점은 다음 Enter 를 받는다).
				if (!focusedByKey) {
					minecraft.setLastInputType(InputType.MOUSE);
				}

				finish();
			}

			return true;
		}

		return super.keyPressed(event);
	}

	private static boolean inside(double x, double y, int left, int top, int w, int h) {
		return x >= left && x < left + w && y >= top && y < top + h;
	}

	/** 끌고 있는 곳에 맞춰 색을 바꾼다. 막대·네모 밖으로 끌어도 끝값에 머문다. */
	private void pick(double mouseX, double mouseY) {
		exact = null;
		float x = (float) MathUtil.clamp((mouseX - pickX) / (square - 1), 0.0, 1.0);

		if (dragging == 1) {
			hue = Math.min(x, 0.999F);
		} else {
			saturation = x;
			brightness = 1.0F - (float) MathUtil.clamp((mouseY - squareY()) / (square - 1), 0.0, 1.0);
		}

		syncHex();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		int top = squareY();

		// 색상 막대: 한 줄씩 색상을 바꿔 가며 그린다.
		for (int i = 0; i < square; i++) {
			graphics.fill(pickX + i, pickY, pickX + i + 1, pickY + BAR, 0xFF000000 | Mth.hsvToRgb((float) i / square, 1.0F, 1.0F));
		}

		// 큰 네모: 세로 줄마다 위(밝음)에서 아래(검정)로 이어지는 색. 왼쪽은 하얗게, 오른쪽은 진하게.
		for (int i = 0; i < square; i++) {
			graphics.fillGradient(pickX + i, top, pickX + i + 1, top + square, 0xFF000000 | Mth.hsvToRgb(hue, (float) i / (square - 1), 1.0F), 0xFF000000);
		}

		// 지금 고른 곳 표시.
		graphics.outline(pickX + Math.round(hue * (square - 1)) - 1, pickY - 1, 3, BAR + 2, 0xFFFFFFFF);
		graphics.outline(pickX + Math.round(saturation * (square - 1)) - 2, top + Math.round((1.0F - brightness) * (square - 1)) - 2, 5, 5, brightness > 0.5F ? 0xFF000000 : 0xFFFFFFFF);

		// 원래 색(왼쪽)과 고른 색(오른쪽).
		int previewX = codeX() + HEX_WIDTH + GAP;
		graphics.fill(previewX, pickY, previewX + PREVIEW_WIDTH, pickY + 20, 0xFF000000 | setting.get());
		graphics.fill(previewX + PREVIEW_WIDTH, pickY, previewX + PREVIEW_WIDTH * 2, pickY + 20, color());
	}

	/** 기본 색상표의 한 칸. 누르면 그 색으로 바꾼다. */
	private class SwatchButton extends Button {
		private final int swatch;

		SwatchButton(int x, int y, int swatch) {
			super(x, y, SWATCH, SWATCH, Component.empty(), button -> {
			}, DEFAULT_NARRATION);
			this.swatch = swatch;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			setColor(swatch);
			syncHex();
		}

		@Override
		protected void extractContents(GuiGraphicsExtractor graphics) {
			graphics.fill(getX(), getY(), getX() + width, getY() + height, isHighlighted() ? 0xFFFFFFFF : 0xFF000000);
			graphics.fill(getX() + 1, getY() + 1, getX() + width - 1, getY() + height - 1, swatch);
		}
	}
}
