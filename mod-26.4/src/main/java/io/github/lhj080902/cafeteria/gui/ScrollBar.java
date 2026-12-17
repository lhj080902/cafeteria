package io.github.lhj080902.cafeteria.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** 패널 오른쪽 여백의 세로 스크롤 막대. 막대를 끌거나 막대 밖의 길을 누르면 그리로 간다. 스크롤의 단위(픽셀, 줄)는 화면이 정한다. */
final class ScrollBar {
	private static final int WIDTH = 5;
	/** 누를 수 있는 폭: 패널의 오른쪽 여백 전부. */
	private static final int GRAB_WIDTH = 8;
	private static final int MIN_HEIGHT = 12;

	private int right;
	private int top;
	private int bottom;
	private double visible;
	private double max;
	/** 막대를 끌고 있으면 커서에서 막대 위 끝까지의 거리, 아니면 NaN. */
	private double grab = Double.NaN;

	/** 막대가 다니는 길(오른쪽 끝, 위, 아래)과, 한 번에 보이는 양과 끝까지 굴린 스크롤을 정한다. */
	ScrollBar place(int right, int top, int bottom, double visible, double max) {
		this.right = right;
		this.top = top;
		this.bottom = bottom;
		this.visible = visible;
		this.max = max;
		return this;
	}

	/** 막대 {x, y, 폭, 높이}. 굴릴 것이 있을 때만 뜻이 있다. */
	int[] thumb(double scroll) {
		int track = bottom - top;
		int height = Math.max(MIN_HEIGHT, (int) (track * visible / (visible + max)));
		return new int[] {right - WIDTH - 1, top + (int) Math.round((track - height) * scroll / max), WIDTH, height};
	}

	void render(GuiGraphicsExtractor graphics, double scroll) {
		if (max <= 0) {
			return;
		}

		int[] thumb = thumb(scroll);
		graphics.fill(thumb[0], top, thumb[0] + WIDTH, bottom, 0x40FFFFFF);
		graphics.fill(thumb[0], thumb[1], thumb[0] + WIDTH, thumb[1] + thumb[3], CafeteriaScreen.ACCENT);
	}

	/** 막대의 길을 눌렀으면 끌기를 시작하고 참. 막대를 누르면 누른 곳을 잡고, 막대 밖을 누르면 막대의 가운데가 커서로 온다. */
	boolean press(double mouseX, double mouseY, double scroll) {
		if (max <= 0 || mouseX < right - GRAB_WIDTH || mouseX >= right || mouseY < top || mouseY >= bottom) {
			return false;
		}

		int[] thumb = thumb(scroll);
		grab = mouseY >= thumb[1] && mouseY < thumb[1] + thumb[3] ? mouseY - thumb[1] : thumb[3] / 2.0;
		return true;
	}

	boolean dragging() {
		return !Double.isNaN(grab);
	}

	/** 끌고 있는 커서가 mouseY 에 있을 때의 스크롤 (양 끝을 넘을 수 있다). */
	double scrollAt(double mouseY) {
		return (mouseY - grab - top) * max / (bottom - top - thumb(0)[3]);
	}

	void release() {
		grab = Double.NaN;
	}
}
