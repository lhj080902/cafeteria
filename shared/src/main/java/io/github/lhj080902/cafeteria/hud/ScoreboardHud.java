package io.github.lhj080902.cafeteria.hud;

import io.github.lhj080902.cafeteria.compat.Canvas;
import io.github.lhj080902.cafeteria.compat.Sidebar;
import io.github.lhj080902.cafeteria.module.setting.BooleanSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.Objective;

/** 화면 오른쪽의 스코어보드(사이드바). 제목과 점수 줄 전체를 한 덩어리로 옮기고 크기를 바꾼다. */
public class ScoreboardHud extends VanillaHudElement {
	/** 바닐라의 줄 높이. 한 번에 보여 주는 줄 수는 Sidebar 가 안다. */
	private static final int LINE_HEIGHT = 9;
	private static final int SAMPLE_LINES = 3;

	/** 켜면 바닐라가 스코어보드를 그리지 않는다 (GuiMixin). */
	public final BooleanSetting hidden = add(new BooleanSetting("hidden", false));

	public ScoreboardHud() {
		super("scoreboard");
	}

	@Override
	public boolean isHidden() {
		return isSwitchedOn() && hidden.get();
	}

	/**
	 * 믹스인이 바닐라가 사이드바를 그리기 직전에 부른다. 돌려주는 값의 뜻은 {@link VanillaHudElement#begin} 과 같다.
	 * 상자는 점수 목록을 걸러서 정렬해야 나오므로(바닐라도 그리면서 한 번 한다) 여기서 바로 구하지 않고 식으로 넘긴다.
	 */
	public boolean begin(Canvas canvas, Objective objective) {
		int screenWidth = canvas.width();
		int screenHeight = canvas.height();
		return begin(canvas, () -> box(Minecraft.getInstance().font, objective, screenWidth, screenHeight));
	}

	/** 바닐라가 사이드바를 그리는 상자 {x, y, 너비, 높이}. 어떤 줄을 보여 주고 너비가 얼마인지는 판마다 다르다 (Sidebar). */
	public static int[] box(Font font, Objective objective, int screenWidth, int screenHeight) {
		int[] content = Sidebar.content(font, objective);
		return layout(content[0], content[1], screenWidth, screenHeight);
	}

	/** 내용 너비와 줄 수로 상자를 구한다. 오른쪽 끝에서 1픽셀 떨어져 있고, 세로는 화면 가운데보다 조금 아래에 맞춰진다. */
	private static int[] layout(int width, int lines, int screenWidth, int screenHeight) {
		int bottom = screenHeight / 2 + lines * LINE_HEIGHT / 3;
		return new int[] {screenWidth - width - 5, bottom - lines * LINE_HEIGHT - LINE_HEIGHT - 1, width + 4, lines * LINE_HEIGHT + LINE_HEIGHT + 1};
	}

	private static Component sampleTitle() {
		return Component.translatable("cafeteria.hud.sample.scoreboard");
	}

	private static Component sampleName(int line) {
		return Component.translatable("cafeteria.hud.sample.scoreboard_line", line + 1);
	}

	private static String sampleScore(int line) {
		return String.valueOf(SAMPLE_LINES - line);
	}

	private static int sampleWidth(Font font) {
		int width = font.width(sampleTitle());

		for (int line = 0; line < SAMPLE_LINES; line++) {
			width = Math.max(width, font.width(sampleName(line)) + font.width(": ") + font.width(sampleScore(line)));
		}

		return width;
	}

	@Override
	protected int[] sampleBox(Minecraft minecraft, int screenWidth, int screenHeight) {
		return layout(sampleWidth(minecraft.font), SAMPLE_LINES, screenWidth, screenHeight);
	}

	@Override
	protected void drawSample(Canvas canvas, Minecraft minecraft) {
		Font font = minecraft.font;
		int width = sampleWidth(font);
		int[] box = layout(width, SAMPLE_LINES, canvas.width(), canvas.height());
		int left = box[0];
		int right = box[0] + box[2];
		int top = box[1];
		int bottom = box[1] + box[3];
		int textLeft = left + 2;
		Component title = sampleTitle();
		canvas.fill(left, top, right, top + LINE_HEIGHT, minecraft.options.getBackgroundColor(0.4F));
		canvas.fill(left, top + LINE_HEIGHT, right, bottom, minecraft.options.getBackgroundColor(0.3F));
		canvas.text(font, title, textLeft + width / 2 - font.width(title) / 2, top + 1, 0xFFFFFFFF, false);

		for (int line = 0; line < SAMPLE_LINES; line++) {
			int y = bottom - (SAMPLE_LINES - line) * LINE_HEIGHT;
			String score = sampleScore(line);
			canvas.text(font, sampleName(line), textLeft, y, 0xFFFFFFFF, false);
			canvas.text(font, score, right - font.width(score), y, 0xFFFF5555, false);
		}
	}
}
