package io.github.lhj080902.cafeteria.gui;

import io.github.lhj080902.cafeteria.KeyState;
import io.github.lhj080902.cafeteria.compat.BaseScreen;
import io.github.lhj080902.cafeteria.compat.Canvas;
import io.github.lhj080902.cafeteria.compat.Click;
import io.github.lhj080902.cafeteria.compat.Game;
import io.github.lhj080902.cafeteria.compat.KeyPress;
import io.github.lhj080902.cafeteria.compat.Keys;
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
 * 세부·매크로·색 화면의 공통 틀. 목록 화면과 같은 짙은 바탕에 위에서부터 제목, 줄바꿈한 설명, 본문, 아래에 고정된 버튼 줄이 있다.
 * 본문의 자리는 12px 단위(UNIT)로 잡고, 본문이 길면 픽셀 단위로 미끄러지며 굴러간다 (휠 한 칸 24px, Motion.SCROLL 동안).
 * 본문의 위젯은 본문 안에서만 그려지고 눌린다: 본문에 조금이라도 걸친 위젯은 보이고(잘려서 그려진다), 다 벗어난 위젯은 감춘다(Widgets.setVisible).
 * 열릴 때 패널은 6px 아래에서 Motion.OPEN 동안 올라온다. 위젯의 자리도 같이 옮기므로 올라오는 중에도 보이는 곳을 누르면 된다.
 * 한 프레임 안에서는 패널, 위젯, 본문이 같은 자리(shift)와 같은 스크롤(shown)로 그려진다.
 */
public abstract class PanelScreen extends BaseScreen implements PanelStyled {
	protected static final int PADDING = 8;
	protected static final int GAP = 8;
	/** 본문의 자리 단위. */
	protected static final int UNIT = 12;
	/** 본문 한 줄 (두 단위): 높이 20 인 위젯과 틈. 매크로·색 화면이 줄 단위로 쓴다. 휠 한 칸도 이만큼이다. */
	protected static final int ROW = UNIT * 2;
	/** 열릴 때 패널이 올라오는 거리. */
	private static final int SLIDE = 6;
	private static final int DESCRIPTION_TOP = 27;
	private static final int DESCRIPTION_LINE = 10;
	private static final int FOOTER = 30;

	protected final Screen parent;
	/** 본문의 위젯과 그 위 끝 (본문 맨 위에서 잰 픽셀). */
	private final Map<AbstractWidget, Integer> body = new LinkedHashMap<>();
	private final ScrollBar scrollBar = new ScrollBar();
	private List<FormattedCharSequence> descriptionLines = List.of();
	private int panelX;
	private int panelY;
	private int panelWidth;
	private int panelHeight;
	/** 한 번에 보이는 본문의 높이 (ROW 의 배수라서 매크로·색 화면은 줄 단위 그대로다). */
	private int bodyHeight;
	/** 본문 전체의 높이. */
	private int contentHeight;
	/** 스크롤(픽셀): 가려는 자리, 그리고 미끄러지기 시작한 자리와 시각. shown 은 지금 그리는 자리 (layoutBody 가 정한다). */
	private double scroll;
	private double shown;
	private double scrollFrom;
	private long scrollStarted = Motion.NEVER;
	/** 열린 시각. 처음 init 에서만 정하고, 다시 만들 때(창 크기, GUI 배율, 기본값으로)는 올라오지 않는다. */
	private long opened = Motion.NEVER;
	private boolean openedOnce;
	/** 패널과 위젯이 지금 제자리에서 내려가 있는 거리 (올라오는 중에만 0 이 아니다). */
	private int shift;
	/** draw 안에서 그리는 중인지. 1.x 는 바닐라가 draw 안에서 배경(drawBackground)을 그린다. */
	private boolean drawing;
	/** 이번 프레임의 자리를 배경에서 이미 정했는지 (26.x 는 배경을 draw 앞에 따로 그린다). */
	private boolean followed;

	protected PanelScreen(Screen parent, Component title) {
		super(title);
		this.parent = parent;
	}

	/** 제목 아래에 줄바꿈해서 적는 설명. */
	protected abstract Component description();

	/** 본문을 만든다: 위젯은 addToBody·addToBodyAt 으로, 위젯이 없는 자리는 useRow·useHeight 로 잡는다. */
	protected abstract void initBody(int left, int width);

	/** 굴러가지 않는 버튼(제목 줄의 오른쪽, 아래 줄)을 만든다. */
	protected abstract void initFixed(int left, int right, int titleY, int footerY);

	/** 패널 폭의 상한. */
	protected int maxPanelWidth() {
		return 360;
	}

	/** 패널 높이의 상한. */
	protected int maxPanelHeight() {
		return 260;
	}

	@Override
	protected void init() {
		opened = openedOnce ? Motion.NEVER : Motion.now();
		openedOnce = true;
		shift = slide();
		panelWidth = Math.min(width - 24, maxPanelWidth());
		descriptionLines = font.split(description(), panelWidth - PADDING * 2);
		int header = DESCRIPTION_TOP + descriptionLines.size() * DESCRIPTION_LINE + 4;
		bodyHeight = Math.max(1, (Math.min(height - 12, maxPanelHeight()) - header - FOOTER) / ROW) * ROW;
		panelHeight = header + bodyHeight + FOOTER;
		panelX = (width - panelWidth) / 2;
		panelY = (height - panelHeight) / 2;
		body.clear();
		contentHeight = 0;
		initBody(panelX + PADDING, panelWidth - PADDING * 2);
		initFixed(panelX + PADDING, panelX + panelWidth - PADDING, top() + 7, top() + panelHeight - FOOTER + 5);
		jumpTo(scroll);
	}

	/** 위젯을 본문의 row 번째 줄(ROW 단위)에 놓는다. 세로 위치는 스크롤에 맞춰 이 화면이 정한다. */
	protected <T extends AbstractWidget> T addToBody(int row, T widget) {
		useRow(row);
		return addToBodyAt(row * 2, widget);
	}

	/** 위젯을 본문의 unit 번째 단위(UNIT)에 놓는다. */
	protected <T extends AbstractWidget> T addToBodyAt(int unit, T widget) {
		return addToBodyAt(unit, 0, widget);
	}

	/** 위젯을 본문의 unit 번째 단위에서 dy 픽셀 아래에 놓는다 (줄 안에서 가운데에 맞출 때). */
	protected <T extends AbstractWidget> T addToBodyAt(int unit, int dy, T widget) {
		int top = unit * UNIT + dy;
		body.put(widget, top);
		useHeight(top + widget.getHeight());
		return addWidget(widget);
	}

	/** row 번째 줄까지 본문에 넣는다. */
	protected void useRow(int row) {
		useHeight((row + 1) * ROW);
	}

	/** 본문을 적어도 이 높이(픽셀)로 한다. */
	protected void useHeight(int height) {
		contentHeight = Math.max(contentHeight, height);
	}

	/** 본문 맨 위에서 top 픽셀 아래인 자리의 지금 화면 y. */
	protected int bodyY(int top) {
		return bodyTop() + top - (int) Math.round(shown);
	}

	/** unit 번째 단위의 위 끝 (지금 스크롤에서). */
	protected int unitY(int unit) {
		return bodyY(unit * UNIT);
	}

	/** row 번째 줄의 위 끝 (지금 스크롤에서). */
	protected int rowY(int row) {
		return unitY(row * 2);
	}

	/** 패널의 위 끝 (올라오는 중이면 그만큼 아래). */
	private int top() {
		return panelY + shift;
	}

	private int bodyTop() {
		return top() + panelHeight - FOOTER - bodyHeight;
	}

	/** 한 번에 보이는 본문의 높이. */
	protected int bodyHeight() {
		return bodyHeight;
	}

	private double maxScroll() {
		return Math.max(0, contentHeight - bodyHeight);
	}

	/** 지금 그리는 스크롤 (미끄러지는 중이면 그 사이). */
	private double shownScroll() {
		return scrollFrom + (scroll - scrollFrom) * Motion.progress(scrollStarted, Motion.SCROLL);
	}

	/**
	 * 스크롤(픽셀)을 정한다 (양 끝을 넘지 않는다). 지금 그리는 자리에서 그곳까지 Motion.SCROLL 동안 미끄러진다.
	 * 초점이 있던 위젯이 굴러 나가면 보이지 않는 채로 키를 받지 않게 초점을 푼다.
	 */
	protected void scrollTo(double value) {
		double target = MathUtil.clamp(value, 0.0, maxScroll());

		if (target != scroll) {
			scrollFrom = shownScroll();
			scroll = target;
			scrollStarted = Motion.now();
		}

		layoutBody();

		if (getFocused() instanceof AbstractWidget focused && body.containsKey(focused) && !inside(bodyTop() + body.get(focused) - (int) Math.round(scroll), focused.getHeight())) {
			setFocused(null);
		}
	}

	/** 미끄러지지 않고 바로 그 스크롤로 (막대를 끌 때, 화면을 다시 만들 때). */
	private void jumpTo(double value) {
		scrollTo(value);
		scrollFrom = scroll;
		scrollStarted = Motion.NEVER;
		layoutBody();
	}

	/** 본문의 위젯을 지금 스크롤 자리로 옮긴다. 본문에 걸쳤거나 굴러가 닿을 자리가 본문에 걸치면 보인다 (Tab 이 이어지게). */
	private void layoutBody() {
		shown = shownScroll();
		int shownTop = bodyTop() - (int) Math.round(shown);
		int targetTop = bodyTop() - (int) Math.round(scroll);
		body.forEach((widget, top) -> {
			widget.setY(shownTop + top);
			Widgets.setVisible(widget, (inside(shownTop + top, widget.getHeight()) || inside(targetTop + top, widget.getHeight())) && shownInBody(widget));
		});
	}

	/** 위 끝이 y 이고 높이가 h 인 것이 본문에 걸치는지. */
	private boolean inside(int y, int h) {
		return y < bodyTop() + bodyHeight && y + h > bodyTop();
	}

	/** 본문 자리 안인지 (본문의 위젯은 이 안에서만 눌리고 마우스 올림을 받는다). */
	private boolean insideBody(double x, double y) {
		return x >= panelX && x < panelX + panelWidth && y >= bodyTop() && y < bodyTop() + bodyHeight;
	}

	/** 본문의 위젯이 지금 보일 자격이 있는지 (자리와 상관없이). 기본은 늘. 기본값일 때 숨기는 [R] 같은 것이 재정의한다. */
	protected boolean shownInBody(AbstractWidget widget) {
		return true;
	}

	/** 열릴 때 패널이 아래에서 올라오는 거리 (지금 시각). */
	private int slide() {
		return Motion.lerp(SLIDE, 0, Motion.progress(opened, Motion.OPEN));
	}

	/** 올라오는 패널을 따라 본문 밖의 위젯(제목 줄, 아래 버튼 줄 등)과 화면이 따로 둔 자리(moved)를 옮긴다. 본문의 위젯은 layoutBody 가 놓는다. */
	private void follow() {
		int slide = slide();

		if (slide != shift) {
			int dy = slide - shift;
			shift = slide;

			for (GuiEventListener child : children()) {
				if (child instanceof AbstractWidget widget && !body.containsKey(widget)) {
					widget.setY(widget.getY() + dy);
				}
			}

			moved(dy);
		}
	}

	/** 패널이 올라오며 dy 만큼 옮겨졌다. 위젯이 아닌 것의 자리를 init 에서 정해 둔 화면이 그 자리를 같이 옮긴다. */
	protected void moved(int dy) {
	}

	/** 패널 {x, y, 폭, 높이}. */
	public int[] panelBounds() {
		return new int[] {panelX, top(), panelWidth, panelHeight};
	}

	/** 본문이 보이는 곳 {x, y, 폭, 높이}. */
	public int[] bodyBounds() {
		return new int[] {panelX, bodyTop(), panelWidth, bodyHeight};
	}

	/** 본문에 놓인 위젯인지. */
	public boolean inBody(AbstractWidget widget) {
		return body.containsKey(widget);
	}

	/** 본문 전체의 높이. */
	public int contentHeight() {
		return contentHeight;
	}

	/** 스크롤 막대 {x, y, 폭, 높이}. */
	public int[] scrollThumb() {
		return scrollBar().thumb(shown);
	}

	/** 26.x 는 배경을 draw 앞에 따로 그리므로 이번 프레임의 자리를 여기서 정한다 (1.x 는 draw 안에서 불린다). */
	@Override
	protected void drawBackground(Canvas canvas, int mouseX, int mouseY, float partial) {
		if (!drawing) {
			follow();
			layoutBody();
			followed = true;
		}

		super.drawBackground(canvas, mouseX, mouseY, partial);
		CafeteriaScreen.renderPanel(canvas, panelX, top(), panelWidth, panelHeight);
	}

	@Override
	protected void draw(Canvas canvas, int mouseX, int mouseY, float partial) {
		if (!followed) {
			follow();
			layoutBody();
		}

		followed = false;
		drawing = true;
		super.draw(canvas, mouseX, mouseY, partial);
		drawing = false;

		// 본문: 본문 자리로 잘라 그린다. 본문 밖의 커서는 본문의 위젯에 닿지 않는다.
		boolean over = insideBody(mouseX, mouseY);
		int bodyMouseX = over ? mouseX : -1;
		int bodyMouseY = over ? mouseY : -1;
		canvas.clip(panelX, bodyTop(), panelX + panelWidth, bodyTop() + bodyHeight);
		drawBody(canvas, bodyMouseX, bodyMouseY, partial);

		for (AbstractWidget widget : body.keySet()) {
			if (Widgets.visible(widget)) {
				Widgets.draw(widget, canvas, bodyMouseX, bodyMouseY, partial);
			}
		}

		canvas.endClip();
		canvas.text(font, CafeteriaScreen.ellipsize(font, title.getString(), titleWidth()), panelX + PADDING, top() + 11, 0xFFFFFFFF);

		for (int i = 0; i < descriptionLines.size(); i++) {
			canvas.text(font, descriptionLines.get(i), panelX + PADDING, top() + DESCRIPTION_TOP + i * DESCRIPTION_LINE, Palette.DIM_TEXT, false);
		}

		scrollBar().render(canvas, shown);
	}

	/** 본문의 위젯 밑에 그릴 것 (본문 자리로 잘린다). mouseX·mouseY 는 커서가 본문 밖이면 -1. */
	protected void drawBody(Canvas canvas, int mouseX, int mouseY, float partial) {
	}

	/** 제목이 쓸 수 있는 폭. 제목 줄 오른쪽에 버튼을 둔 화면은 그만큼 줄인다. */
	protected int titleWidth() {
		return panelWidth - PADDING * 2;
	}

	private ScrollBar scrollBar() {
		return scrollBar.place(panelX + panelWidth, bodyTop(), bodyTop() + bodyHeight, bodyHeight, maxScroll());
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
	 * 키보드로 본문의 위젯에 초점을 옮기면 그 위젯이 다 보이게 (위아래로 한 줄씩 더) 굴린다. 감춘 위젯은 초점을 받지 못해서, 다음 것이 본문에 걸쳐야 Tab 이 이어진다.
	 */
	@Override
	public void setFocused(GuiEventListener listener) {
		super.setFocused(children().contains(listener) ? listener : null);

		if (listener instanceof AbstractWidget widget && body.containsKey(widget) && minecraft.getLastInputType().isKeyboard()) {
			int top = body.get(widget);
			int margin = Math.max(0, Math.min(ROW, (bodyHeight - widget.getHeight()) / 2));
			scrollTo(MathUtil.clamp(scroll, top + widget.getHeight() + margin - bodyHeight, top - margin));
		}
	}

	/**
	 * Tab 은 본문 밖으로 굴러 나가 감춘 위젯도 차례대로 지나간다 (바닐라는 감춘 위젯을 건너뛴다). 초점을 받은 위젯은 setFocused 가 보이게 굴린다.
	 * 줄 안에서 부품이 아래쪽에 있으면(글자 설정의 글자칸) 앞 부품을 따라 구른 자리에서 아직 안 보일 수 있어서다.
	 */
	@Override
	protected boolean keyDown(KeyPress key) {
		if (KeyState.closesMenu(this, key)) {
			ConfigManager.save();
			Game.setScreen(null);
			return true;
		}

		if (!key.is(Keys.TAB)) {
			return super.keyDown(key);
		}

		for (AbstractWidget widget : body.keySet()) {
			if (shownInBody(widget)) {
				Widgets.setVisible(widget, true);
			}
		}

		try {
			return super.keyDown(key);
		} finally {
			layoutBody();
		}
	}

	/**
	 * 본문 밖을 누르면 본문의 위젯은 (잘려서 안 보이는 부분이 그 자리에 있어도) 눌리지 않는다.
	 * 빈 곳을 누르면 초점을 푼다. 바닐라는 그대로 두는데, 글자칸에 초점이 남으면 메뉴 키로 닫히지 않는다 (KeyState#closesMenu).
	 */
	@Override
	protected boolean mouseDown(Click click) {
		List<AbstractWidget> hidden = new java.util.ArrayList<>();

		if (!insideBody(click.x(), click.y())) {
			for (AbstractWidget widget : body.keySet()) {
				if (Widgets.visible(widget)) {
					Widgets.setVisible(widget, false);
					hidden.add(widget);
				}
			}
		}

		try {
			if (getChildAt(click.x(), click.y()).isEmpty()) {
				setFocused(null);
			}

			if (click.isLeft() && scrollBar().press(click.x(), click.y(), shown)) {
				jumpTo(scrollBar.scrollAt(click.y()));
				return true;
			}

			return super.mouseDown(click);
		} finally {
			for (AbstractWidget widget : hidden) {
				Widgets.setVisible(widget, true);
			}
		}
	}

	@Override
	protected boolean mouseDrag(Click click, double dragX, double dragY) {
		if (scrollBar.dragging()) {
			jumpTo(scrollBar.scrollAt(click.y()));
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
	 * 본문이 넘치면 휠은 화면을 굴린다 (한 칸 ROW). 굴리다가 커서 아래의 값이 바뀌지 않게, 다 보일 때만 본문의 위젯이 휠을 받는다.
	 * 제목 줄의 스위치는 휠을 받지 않는다.
	 */
	@Override
	protected boolean wheel(double mouseX, double mouseY, double amount) {
		if (maxScroll() > 0) {
			scrollTo(scroll - amount * ROW);
			return true;
		}

		for (AbstractWidget widget : body.keySet()) {
			if (Widgets.visible(widget) && widget.isMouseOver(mouseX, mouseY)) {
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
