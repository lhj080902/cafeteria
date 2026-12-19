package io.github.lhj080902.cafeteria.gui;

import io.github.lhj080902.cafeteria.KeyState;
import io.github.lhj080902.cafeteria.compat.BaseScreen;
import io.github.lhj080902.cafeteria.compat.Canvas;
import io.github.lhj080902.cafeteria.compat.Click;
import io.github.lhj080902.cafeteria.compat.Game;
import io.github.lhj080902.cafeteria.compat.KeyPress;
import io.github.lhj080902.cafeteria.compat.Widgets;
import io.github.lhj080902.cafeteria.config.ConfigManager;
import io.github.lhj080902.cafeteria.util.MathUtil;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 세부·매크로·색 화면의 공통 틀. 목록 화면과 같은 짙은 바탕에 위에서부터 제목, 줄바꿈한 설명, 줄로 나눈 본문, 아래에 고정된 버튼 줄이 있다.
 * 본문이 길면 줄 단위로 굴러간다. 보이지 않는 줄의 위젯은 감춰 두므로(Widgets.setVisible) 그려지지도 눌리지도 않는다.
 */
public abstract class PanelScreen extends BaseScreen implements PanelStyled {
	protected static final int PADDING = 8;
	protected static final int GAP = 8;
	/** 본문 한 줄: 높이 20 인 위젯과 틈. */
	protected static final int ROW = 24;
	private static final int MAX_WIDTH = 360;
	private static final int MAX_HEIGHT = 260;
	private static final int DESCRIPTION_TOP = 27;
	private static final int DESCRIPTION_LINE = 10;
	private static final int FOOTER = 30;

	protected final Screen parent;
	/** 본문의 위젯과 그 줄 번호. */
	private final Map<AbstractWidget, Integer> body = new LinkedHashMap<>();
	private final ScrollBar scrollBar = new ScrollBar();
	private List<FormattedCharSequence> descriptionLines = List.of();
	private int panelX;
	private int panelY;
	private int panelWidth;
	private int panelHeight;
	private int visibleRows;
	private int rows;
	private double scroll;

	protected PanelScreen(Screen parent, Component title) {
		super(title);
		this.parent = parent;
	}

	/** 제목 아래에 줄바꿈해서 적는 설명. */
	protected abstract Component description();

	/** 본문을 만든다: 위젯은 addToBody 로, 글만 있는 줄은 useRow 로 자리를 잡는다. */
	protected abstract void initBody(int left, int width);

	/** 굴러가지 않는 버튼(제목 줄의 오른쪽, 아래 줄)을 만든다. */
	protected abstract void initFixed(int left, int right, int titleY, int footerY);

	@Override
	protected void init() {
		panelWidth = Math.min(width - 24, MAX_WIDTH);
		descriptionLines = font.split(description(), panelWidth - PADDING * 2);
		int header = DESCRIPTION_TOP + descriptionLines.size() * DESCRIPTION_LINE + 4;
		visibleRows = Math.max(1, (Math.min(height - 12, MAX_HEIGHT) - header - FOOTER) / ROW);
		panelHeight = header + visibleRows * ROW + FOOTER;
		panelX = (width - panelWidth) / 2;
		panelY = (height - panelHeight) / 2;
		body.clear();
		rows = 0;
		initBody(panelX + PADDING, panelWidth - PADDING * 2);
		initFixed(panelX + PADDING, panelX + panelWidth - PADDING, panelY + 7, panelY + panelHeight - FOOTER + 5);
		scrollTo(scroll);
	}

	/** 위젯을 본문의 row 번째 줄에 놓는다. 세로 위치는 스크롤에 맞춰 이 화면이 정한다. */
	protected <T extends AbstractWidget> T addToBody(int row, T widget) {
		body.put(widget, row);
		useRow(row);
		return addRenderableWidget(widget);
	}

	/** row 번째 줄까지 본문에 넣는다. */
	protected void useRow(int row) {
		rows = Math.max(rows, row + 1);
	}

	/** 그 줄의 위 끝. 보이지 않는 줄이면 -1. */
	protected int rowY(int row) {
		int shown = row - firstRow();
		return shown >= 0 && shown < visibleRows ? bodyTop() + shown * ROW : -1;
	}

	private int bodyTop() {
		return panelY + panelHeight - FOOTER - visibleRows * ROW;
	}

	/** 한 번에 보이는 본문의 높이. */
	protected int bodyHeight() {
		return visibleRows * ROW;
	}

	private int firstRow() {
		return (int) Math.round(scroll);
	}

	/** 맨 위에 보일 줄을 정하고 (양 끝을 넘지 않는다) 위젯을 그에 맞춰 옮긴다. 초점이 있던 위젯이 굴러 나가면 보이지 않는 채로 키를 받지 않게 초점을 푼다. */
	protected void scrollTo(double value) {
		scroll = MathUtil.clamp(value, 0.0, Math.max(0, rows - visibleRows));
		body.forEach((widget, row) -> {
			int y = rowY(row);
			Widgets.setVisible(widget, y >= 0);
			widget.setY(y);
		});

		if (getFocused() instanceof AbstractWidget focused && !Widgets.visible(focused)) {
			setFocused(null);
		}
	}

	/** 패널 {x, y, 폭, 높이}. */
	public int[] panelBounds() {
		return new int[] {panelX, panelY, panelWidth, panelHeight};
	}

	/** (검사 먼저 쓰기의 빈 구현) 본문이 보이는 곳 {x, y, 폭, 높이}. */
	public int[] bodyBounds() {
		return new int[] {panelX, bodyTop(), panelWidth, bodyHeight()};
	}

	/** (검사 먼저 쓰기의 빈 구현) 본문에 놓인 위젯인지. */
	public boolean inBody(AbstractWidget widget) {
		return body.containsKey(widget);
	}

	/** (검사 먼저 쓰기의 빈 구현) 본문 전체의 높이. */
	public int contentHeight() {
		return rows * ROW;
	}

	/** (검사 먼저 쓰기의 빈 구현) 스크롤 막대 {x, y, 폭, 높이}. */
	public int[] scrollThumb() {
		return scrollBar().thumb(scroll);
	}

	@Override
	protected void drawBackground(Canvas canvas, int mouseX, int mouseY, float partial) {
		super.drawBackground(canvas, mouseX, mouseY, partial);
		CafeteriaScreen.renderPanel(canvas, panelX, panelY, panelWidth, panelHeight);
	}

	@Override
	protected void draw(Canvas canvas, int mouseX, int mouseY, float partial) {
		super.draw(canvas, mouseX, mouseY, partial);
		canvas.text(font, CafeteriaScreen.ellipsize(font, title.getString(), titleWidth()), panelX + PADDING, panelY + 11, 0xFFFFFFFF);

		for (int i = 0; i < descriptionLines.size(); i++) {
			canvas.text(font, descriptionLines.get(i), panelX + PADDING, panelY + DESCRIPTION_TOP + i * DESCRIPTION_LINE, Palette.DIM_TEXT, false);
		}

		scrollBar().render(canvas, scroll);
	}

	/** 제목이 쓸 수 있는 폭. 제목 줄 오른쪽에 버튼을 둔 화면은 그만큼 줄인다. */
	protected int titleWidth() {
		return panelWidth - PADDING * 2;
	}

	private ScrollBar scrollBar() {
		return scrollBar.place(panelX + panelWidth, bodyTop(), panelY + panelHeight - FOOTER, visibleRows, Math.max(0, rows - visibleRows));
	}

	@Override
	public void tick() {
		for (GuiEventListener child : children()) {
			if (child instanceof ConfirmButton button) {
				button.tick();
			}
		}
	}

	/**
	 * 누른 버튼이 화면을 다시 만들었으면 그 버튼은 이제 없으므로 초점을 받지 않는다 (바닐라는 누른 위젯에 초점을 준다).
	 * 키보드로 옮긴 초점이 끝줄에 닿으면 한 줄 더 굴린다. 감춰 둔 위젯은 초점을 받지 못해서, 다음 줄이 보여야 Tab 이 이어진다.
	 */
	@Override
	public void setFocused(GuiEventListener listener) {
		super.setFocused(children().contains(listener) ? listener : null);
		Integer row = body.get(listener);

		if (row != null && minecraft.getLastInputType().isKeyboard()) {
			int margin = visibleRows > 2 ? 1 : 0;
			scrollTo(MathUtil.clamp(firstRow(), row - visibleRows + 1 + margin, row - margin));
		}
	}

	@Override
	protected boolean keyDown(KeyPress key) {
		if (KeyState.closesMenu(this, key)) {
			ConfigManager.save();
			Game.setScreen(null);
			return true;
		}

		return super.keyDown(key);
	}

	/** 빈 곳을 누르면 초점을 푼다. 바닐라는 그대로 두는데, 글자칸에 초점이 남으면 메뉴 키로 닫히지 않는다 (KeyState#closesMenu). */
	@Override
	protected boolean mouseDown(Click click) {
		if (getChildAt(click.x(), click.y()).isEmpty()) {
			setFocused(null);
		}

		if (click.isLeft() && scrollBar().press(click.x(), click.y(), scroll)) {
			scrollTo(scrollBar.scrollAt(click.y()));
			return true;
		}

		return super.mouseDown(click);
	}

	@Override
	protected boolean mouseDrag(Click click, double dragX, double dragY) {
		if (scrollBar.dragging()) {
			scrollTo(scrollBar.scrollAt(click.y()));
			return true;
		}

		return super.mouseDrag(click, dragX, dragY);
	}

	@Override
	protected boolean mouseUp(Click click) {
		scrollBar.release();
		return super.mouseUp(click);
	}

	/**
	 * 본문이 넘치면 휠은 화면을 굴린다. 굴리다가 커서 아래의 값이 바뀌지 않게, 다 보일 때만 본문의 위젯이 휠을 받는다.
	 * 제목 줄의 스위치는 휠을 받지 않는다 (바닐라의 CycleButton 은 휠로도 바뀐다).
	 */
	@Override
	protected boolean wheel(double mouseX, double mouseY, double amount) {
		if (rows > visibleRows) {
			scrollTo(scroll - amount);
			return true;
		}

		for (AbstractWidget widget : body.keySet()) {
			if (widget.isMouseOver(mouseX, mouseY)) {
				return passWheel(widget, mouseX, mouseY, amount);
			}
		}

		return false;
	}

	@Override
	public void onClose() {
		ConfigManager.save();
		Game.setScreen(parent);
	}

	/** Esc 메뉴에서 열었으면 그 메뉴처럼 싱글플레이 월드를 멈춰 둔다. 게임에서 메뉴 키로 열었으면 멈추지 않는다. */
	@Override
	public boolean isPauseScreen() {
		return parent != null && parent.isPauseScreen();
	}
}
