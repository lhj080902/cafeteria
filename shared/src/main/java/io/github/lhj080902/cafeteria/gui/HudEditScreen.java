package io.github.lhj080902.cafeteria.gui;

import com.google.gson.JsonObject;
import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.KeyState;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.compat.BaseScreen;
import io.github.lhj080902.cafeteria.compat.Canvas;
import io.github.lhj080902.cafeteria.compat.Click;
import io.github.lhj080902.cafeteria.compat.Game;
import io.github.lhj080902.cafeteria.compat.KeyPress;
import io.github.lhj080902.cafeteria.compat.Keys;
import io.github.lhj080902.cafeteria.compat.Widgets;
import io.github.lhj080902.cafeteria.config.ConfigManager;
import io.github.lhj080902.cafeteria.hud.HudElement;
import io.github.lhj080902.cafeteria.hud.HudOrder;
import io.github.lhj080902.cafeteria.hud.VanillaHudElement;
import io.github.lhj080902.cafeteria.module.Module;
import io.github.lhj080902.cafeteria.util.MathUtil;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * HUD 배치 화면. 오른쪽 Shift 를 누르면 가장 먼저 열리고, 아래의 [설정] 버튼으로 모듈 목록(CafeteriaScreen)에 들어간다.
 * <ul>
 *   <li>끌기: 이동. Shift 를 누른 채 끌면 화면 가장자리·가운데, 다른 요소의 가장자리·가운데에 맞춰 붙는다.</li>
 *   <li>빈 곳을 끌기: 박스를 그려서 닿은 요소를 한꺼번에 선택. 선택한 요소들은 함께 움직인다.</li>
 *   <li>Ctrl+클릭: 선택에 추가/해제. Ctrl+A: 전체 선택.</li>
 *   <li>방향키: 선택한 요소를 1픽셀씩 이동 (Shift 와 함께 누르면 10픽셀).</li>
 *   <li>꼭짓점 손잡이를 끌기: 크기 조절 (1% 단위). 반대쪽 꼭짓점은 제자리에 있다. 손잡이는 그려진 네모보다 조금 넓게 잡힌다.</li>
 *   <li>휠: 크기 조절 (10% 단위). 오른쪽 클릭: 그 자리에 메뉴 ([설정], [맨 앞으로 가져오기], [맨 뒤로 보내기]).</li>
 *   <li>Delete: 선택한 요소를 끈다 ([설정]의 HUD 탭에서 다시 켠다. 끈 바로 뒤에는 Ctrl+Z 로도). 채팅창은 끄지 않는다.</li>
 *   <li>PageUp·PageDown: 선택한 요소를 맨 앞으로 가져오거나 맨 뒤로 보낸다 (HudElement#layer, HudOrder). 겹친 자리는 앞의 것이 잡히고,
 *       게임 화면도 같은 차례로 그린다. 옮길 수 없는 요소(채팅)는 늘 맨 뒤다.</li>
 *   <li>Ctrl+Z: 되돌리기, Ctrl+Y 나 Ctrl+Shift+Z: 다시 하기 (EditHistory). 다른 화면으로 가면 비운다.</li>
 *   <li>H 나 [조작법]: 조작법 판을 열고 닫는다. 판이 열린 동안에는 클릭·H·Esc 가 판만 닫고, 다른 키는 받지 않는다.</li>
 *   <li>R: 선택한 요소만 기본 위치로 (요소 하나는 우클릭 설정 화면의 "위치 초기화"로도). 크기는 그대로 둔다.
 *       모든 요소를 한꺼번에 되돌리는 "전체 위치 초기화"는 실수로 누르지 않도록 [설정] 안(CafeteriaScreen)에 확인을 거쳐 둔다.</li>
 *   <li>옮길 수 없는 요소(채팅): 눌렀다 떼면 그것만 선택된다. 다른 요소와 함께 선택되지 않고, 박스 선택·Ctrl+A·Ctrl+클릭에 들어가지 않는다.
 *       그 위에서 끌면 빈 곳처럼 박스 선택이 된다.</li>
 *   <li>채팅 검색칸: 채팅 검색이 켜져 있으면 채팅을 열었을 때의 자리에 나와서 다른 요소처럼 옮긴다. 크기는 바꿀 수 없고(손잡이·휠 없음),
 *       Delete 로 끄지 않으며, 우클릭하면 채팅 검색 설정을 연다.</li>
 *   <li>위쪽 버튼 막대와 겹친 요소: 막대 밖으로 잡을 곳(가로·세로 GRAB_SIZE 이상)이 남으면 버튼 아래에 깔리고, 겹친 자리는 버튼이 먼저 눌린다
 *       (채팅 검색칸은 GUI 높이 300 안팎에서 기본 자리가 버튼 줄에 걸린다). 잡을 곳이 남지 않으면 버튼 위에 그리고 먼저 잡는다
 *       (버튼에 가려 다시 옮길 수 없게 되지 않도록, 1.6.1).</li>
 * </ul>
 */
public class HudEditScreen extends BaseScreen implements PanelStyled {
	/** 이 거리(픽셀) 안으로 들어오면 안내선에 붙는다. */
	private static final int SNAP_DISTANCE = 6;
	private static final int NO_GUIDE = Integer.MIN_VALUE;
	private static final int BOX_FILL = 0x33F2A65A;
	/** 알림의 위쪽 좌표. 화면 맨 위 가운데는 보스바 자리라서 그 아래에 둔다. */
	private static final int NOTICE_TOP = 22;
	/** 버튼 줄의 위쪽 좌표 (2.5.0 까지 세 줄짜리 안내문 아래였던 자리 그대로). */
	private static final int BUTTONS_TOP = 63;
	/**
	 * 버튼 막대: 버튼의 폭(셋이 같다), 버튼 사이, 버튼 둘레의 여백. 막대는 불투명해서 밑에 깔린 요소가 비치지 않는다.
	 * 막대(폭 208)가 채팅 검색칸(폭 205)을 다 덮지 않게 좁게 둔다: GUI 427×300·480×300 (1440×900 등)에서 기본 자리의 검색칸이
	 * 막대 밖으로 6px 넘게 나와야 버튼이 먼저 눌린다 (덮이면 검색칸이 버튼 위에 그려져 [조작법]·[완료] 를 가린다).
	 */
	private static final int BUTTON_WIDTH = 64;
	private static final int BUTTON_GAP = 4;
	private static final int BAR_PADDING = 4;
	private static final int BAR_COLOR = 0xFF141414;
	/** 우클릭 메뉴의 줄 높이와 판의 안쪽 여백. */
	private static final int MENU_ROW = 16;
	private static final int MENU_PADDING = 3;
	/** 조작법 판의 줄 (번역 키 cafeteria.hud_edit.help.<이름>, 키 칸은 .key). 닫기 줄의 키는 지금 묶인 메뉴 키의 이름이다. */
	private static final String[] HELP_ROWS = {"move", "resize", "nudge", "settings", "reset", "remove", "undo", "select", "select_all", "order", "close"};
	/** 꼭짓점 손잡이의 한 변(픽셀). 테두리의 꼭짓점을 가운데에 두고 그린다. */
	private static final int HANDLE_SIZE = 5;
	/** 손잡이는 그려진 네모보다 사방으로 이만큼 넓게 잡힌다. 요소나 버튼 위에서는 그려진 네모만 잡힌다 (handleAt). */
	private static final int HANDLE_MARGIN = 2;
	/** 꼭짓점의 방향 (가로, 세로). -1 은 왼쪽·위, 1 은 오른쪽·아래. */
	private static final int[][] CORNERS = {{-1, -1}, {1, -1}, {-1, 1}, {1, 1}};
	/** 옮길 수 없는 요소는 왼쪽 아래가 고정이라 오른쪽 위 손잡이만 있다. */
	private static final int[][] TOP_RIGHT_CORNER = {{1, -1}};
	/** 크기를 바꿀 수 없는 요소(채팅 검색칸)에는 손잡이가 없다. */
	private static final int[][] NO_CORNERS = {};
	/** 버튼과 겹친 요소를 버튼 밖에서 잡을 수 있다고 보는, 버튼 밖으로 나온 곳의 가로·세로 최소 크기. */
	private static final int GRAB_SIZE = 6;
	/** 방금 한 일을 알리는 시간 (틱). */
	private static final int NOTICE_TICKS = 60;
	/** 앞뒤 층 사이의 깊이. 요소 안의 아이템 그림은 바탕보다 230 남짓 앞에 그려지므로 그보다 크게 띄운다 (1.x. 26.x 는 깊이를 쓰지 않는다: Canvas#raise). */
	private static final float LAYER = 300.0F;
	/** 숨긴 요소를 어둡게 덮는 색. */
	private static final int HIDDEN_COVER = 0xA0000000;
	private final Screen parent;
	/** 위쪽 버튼들: [설정], [완료], [+ 추가]. */
	private List<Button> buttons = List.of();
	/** 펼친 [+ 추가] 목록의 칸들 (접혀 있으면 비어 있다)과 그 바탕 {x, y, 폭, 높이}. */
	/** 우클릭 메뉴의 줄과 그 판 (x, y, 폭, 높이), 연 때 (Motion). 닫혀 있으면 줄이 없다. */
	private final List<Button> menu = new ArrayList<>();
	private int[] menuPanel;
	private long menuOpened;
	/** 조작법 판이 열려 있는지와 연 때 (Motion). */
	private boolean helpShown;
	private long helpOpened;
	private final EditHistory history = new EditHistory();
	/** 이 화면에서 지난 틱 수. 아래 둘은 이 값이 될 때까지 조작법을 펴 두고, 알림을 보여 준다. */
	private int ticks;
	private int noticeUntil;
	private Component notice;
	/** 선택한 요소들 (선택한 순서). */
	private final Set<HudElement> selection = new LinkedHashSet<>();

	/** 마우스로 잡고 끄는 요소. 선택한 다른 요소들도 같은 만큼 함께 움직인다. */
	private HudElement dragging;
	private double grabOffsetX;
	private double grabOffsetY;
	/** 끌기 시작한 순간의 선택 요소 위치. 이동량은 항상 이 위치를 기준으로 계산한다. */
	private final Map<HudElement, int[]> dragStart = new LinkedHashMap<>();
	/** 끌기나 크기 조절을 시작한 마우스 자리와 그때의 요소 상태. 놓으면 되돌리기 한 단계가 된다. */
	private double pressX;
	private double pressY;
	private Map<HudElement, JsonObject> beforeDrag = Map.of();
	/** 누른 자리에서 한 칸 넘게 움직였는지. */
	private boolean dragMoved;
	/** 여러 개 선택한 상태에서 그중 하나를 끌지 않고 눌렀다 떼면 그 요소만 선택한다. */
	private boolean collapseOnRelease;

	/** 꼭짓점 손잡이를 잡고 크기를 바꾸는 요소. */
	private HudElement resizing;
	/** 크기를 바꾸는 동안 제자리에 있는 반대쪽 꼭짓점. */
	private int resizeFixedX;
	private int resizeFixedY;
	/** 고정된 꼭짓점에서 잡은 꼭짓점 쪽으로의 방향 (1 또는 -1). */
	private int resizeDirectionX;
	private int resizeDirectionY;
	/** 누른 순간 마우스와 꼭짓점이 어긋난 만큼. 끄는 동안 이만큼을 빼서 손잡이가 튀지 않게 한다. */
	private double resizeGrabX;
	private double resizeGrabY;

	/** 박스 선택 중인지와 박스의 두 모서리. */
	private boolean boxSelecting;
	private double boxStartX;
	private double boxStartY;
	private double boxEndX;
	private double boxEndY;
	/** 박스 선택을 시작한 뒤 마우스를 움직였는지. */
	private boolean boxMoved;
	/** 옮길 수 없는 요소(채팅) 위에서 눌렀을 때 그 요소. 끌지 않고 떼면 이것만 선택한다. */
	private HudElement clickSelect;
	/** Ctrl 을 누른 채 박스를 그리기 시작했을 때 이미 선택돼 있던 요소들. */
	private final Set<HudElement> boxBase = new LinkedHashSet<>();

	/** 이 화면에서 메뉴 키를 누르고 아직 다른 것을 하지 않았는지. 이때 떼면 닫는다. */
	private boolean menuKeyArmed;

	/** 지금 붙어 있는 안내선의 위치. 없으면 NO_GUIDE. */
	private int guideX = NO_GUIDE;
	private int guideY = NO_GUIDE;

	public HudEditScreen(Screen parent) {
		super(Component.translatable("cafeteria.hud_edit.title"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		// 이 화면이 떠 있는 동안에는 비어 있는 요소(콤보, 갑옷 등)도 예시 내용으로 보여서 위치를 잡을 수 있다.
		HudElement.setEditing(true);
		// 버튼은 화면 아래(핫바·체력)를 가리지 않도록 위쪽에 [설정]·[조작법]·[완료] 를 가운데로 모아 둔다.
		// 요소 하나의 설정은 그 요소의 우클릭 메뉴에, 위치 초기화는 그 설정 화면과 R 키에 있다. 꺼 둔 요소는 [설정] 의 HUD 탭에서 켠다.
		int left = (width - BUTTON_WIDTH * 3 - BUTTON_GAP * 2) / 2;
		// 키보드로 열면 첫 위젯에 초점이 가므로 [설정]을 먼저 넣는다.
		Button settingsButton = addRenderableWidget(Button.builder(Component.translatable("cafeteria.hud_edit.settings"), button -> Game.setScreen(new CafeteriaScreen(this)))
			.bounds(left, BUTTONS_TOP, BUTTON_WIDTH, 20).build());
		Button helpButton = addRenderableWidget(Button.builder(Component.translatable("cafeteria.hud_edit.help"), button -> toggleHelp())
			.bounds(left + BUTTON_WIDTH + BUTTON_GAP, BUTTONS_TOP, BUTTON_WIDTH, 20).build());
		Button doneButton = addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose())
			.bounds(left + (BUTTON_WIDTH + BUTTON_GAP) * 2, BUTTONS_TOP, BUTTON_WIDTH, 20).build());
		buttons = List.of(settingsButton, helpButton, doneButton);
		menu.clear();
		showButtons(true);
	}

	/** 위쪽 버튼을 보이거나 감춘다. */
	private void showButtons(boolean shown) {
		buttons.forEach(button -> Widgets.setVisible(button, shown));
	}

	@Override
	public void tick() {
		ticks++;
	}

	@Override
	public void removed() {
		HudElement.setEditing(false);
		dragging = null;
		resizing = null;
		boxSelecting = false;
		clickSelect = null;
		menuKeyArmed = false;
		noticeUntil = 0;
		helpShown = false;
		closeMenu();
		// 세부 설정이나 목록에서 바꾼 것까지 되돌리지 않도록 비운다.
		history.clear();
	}

	/** 선택한 요소만 기본 위치로 되돌린다. */
	private void resetPositions() {
		Map<HudElement, JsonObject> before = EditHistory.capture(selection);
		selection.forEach(HudElement::resetPosition);

		if (history.push(before, null, ticks)) {
			showNotice(Component.translatable("cafeteria.hud_edit.position_reset"));
		}
	}

	/**
	 * 선택한 요소를 끈다 (지우는 것이 아니라 꺼짐으로 바꾼다. 설정의 HUD 탭에서 다시 켤 수 있다).
	 * 채팅창은 끄면 배율만 100% 로 돌아가고 채팅은 그대로라 뜻이 없어서 끄지 않는다. 채팅 검색칸은 기능이라 설정에서 끈다.
	 */
	private void removeSelected() {
		Map<HudElement, JsonObject> before = EditHistory.capture(selection);
		List<HudElement> removed = selection.stream().filter(HudElement::removable).toList();
		removed.forEach(element -> element.setEnabled(false));
		selection.clear();

		if (history.push(before, null, ticks)) {
			HudElement first = removed.get(0);
			// 바닐라가 그리는 요소는 꺼도 사라지지 않고 바닐라 자리로 돌아간다.
			showNotice(removed.size() > 1 ? Component.translatable("cafeteria.hud_edit.removed_count", removed.size())
				: Component.translatable(first instanceof VanillaHudElement ? "cafeteria.hud_edit.removed_vanilla" : "cafeteria.hud_edit.removed", first.name()));
		}

		ConfigManager.save();
	}

	/** 되돌리거나 다시 한 요소들을 선택해서 무엇이 바뀌었는지 보이게 한다. */
	private void restored(Set<HudElement> changed) {
		if (changed.isEmpty()) {
			return;
		}

		noticeUntil = 0;
		selection.clear();
		changed.stream().filter(HudElement::isSwitchedOn).forEach(selection::add);
		ConfigManager.save();
	}

	private void showNotice(Component text) {
		notice = text;
		noticeUntil = ticks + NOTICE_TICKS;
	}

	/** 위쪽 가운데에 지금 뜬 알림: 방금 한 일 (없으면 비어 있다). */
	public List<Component> noticeLines() {
		return ticks < noticeUntil ? List.of(notice) : List.of();
	}

	/** 조작법 판이 열려 있는지. */
	public boolean helpShown() {
		return helpShown;
	}

	/** H 나 [조작법]: 조작법 판을 열거나 닫는다. 열 때는 위에서 아래로 펼친다 (Motion.UNFOLD). */
	public void toggleHelp() {
		helpShown = !helpShown;
		helpOpened = Motion.now();
		closeMenu();
	}

	/** 다 펼친 조작법 판의 자리 (x, y, 폭, 높이). 화면 가운데에 둔다. */
	public int[] helpBounds() {
		int actionWidth = 0;

		for (String row : HELP_ROWS) {
			actionWidth = Math.max(actionWidth, font.width(Component.translatable("cafeteria.hud_edit.help." + row)));
		}

		int panelWidth = Math.max(font.width(Component.translatable("cafeteria.hud_edit.help")) + 16, 8 + helpKeyWidth() + 12 + actionWidth + 8);
		int panelHeight = 28 + HELP_ROWS.length * 11;
		return new int[] {(width - panelWidth) / 2, Math.max(0, (height - panelHeight) / 2), panelWidth, panelHeight};
	}

	private int helpKeyWidth() {
		int keyWidth = 0;

		for (String row : HELP_ROWS) {
			keyWidth = Math.max(keyWidth, font.width(helpKey(row)));
		}

		return keyWidth;
	}

	private static Component helpKey(String row) {
		return row.equals("close") ? CafeteriaClient.menuKey.getTranslatedKeyMessage() : Component.translatable("cafeteria.hud_edit.help." + row + ".key");
	}

	/** 요소를 우클릭한 자리에 메뉴를 연다: [설정] (요소에 설정이 있으면), [맨 앞으로 가져오기], [맨 뒤로 보내기]. 화면 밖으로 나가지 않게 안으로 민다. */
	private void openMenu(HudElement element, double mouseX, double mouseY) {
		closeMenu();
		List<Component> texts = new ArrayList<>();
		List<Runnable> actions = new ArrayList<>();
		Module settings = element.settingsModule();

		if (settings != null) {
			texts.add(Component.translatable("cafeteria.hud_edit.menu.settings"));
			actions.add(() -> Game.setScreen(new ModuleSettingsScreen(this, settings)));
		}

		// 옮길 수 없는 요소(채팅창)는 늘 맨 뒤라서 앞뒤 차례를 바꿀 수 없고, 채팅 검색칸은 게임에서 채팅 화면이 그려서 HUD 의 앞뒤 차례와
		// 상관이 없다 (차례도 저장하지 않는다). 그 둘의 메뉴에 차례 줄을 보이면 눌러도 아무 일이 없다.
		if (element.movable() && element != Modules.CHAT_SEARCH_BAR) {
			texts.add(Component.translatable("cafeteria.hud_edit.menu.front"));
			actions.add(() -> changeOrder(true));
			texts.add(Component.translatable("cafeteria.hud_edit.menu.back"));
			actions.add(() -> changeOrder(false));
		}

		if (texts.isEmpty()) {
			return;
		}

		int rowWidth = 0;

		for (Component text : texts) {
			rowWidth = Math.max(rowWidth, font.width(text) + 16);
		}

		int panelWidth = rowWidth + MENU_PADDING * 2;
		int panelHeight = texts.size() * MENU_ROW + MENU_PADDING * 2;
		int left = MathUtil.clamp((int) mouseX, 0, Math.max(0, width - panelWidth));
		int top = MathUtil.clamp((int) mouseY, 0, Math.max(0, height - panelHeight));
		menuPanel = new int[] {left, top, panelWidth, panelHeight};
		menuOpened = Motion.now();

		for (int i = 0; i < texts.size(); i++) {
			Runnable action = actions.get(i);
			menu.add(addRenderableWidget(Button.builder(texts.get(i), button -> {
				closeMenu();
				action.run();
			}).bounds(left + MENU_PADDING, top + MENU_PADDING + i * MENU_ROW, rowWidth, MENU_ROW).build()));
		}
	}

	private void closeMenu() {
		if (menu.contains(getFocused())) {
			setFocused(null);
		}

		menu.forEach(this::removeWidget);
		menu.clear();
	}

	/** PageUp·PageDown 과 메뉴: 선택한 요소를 맨 앞으로 가져오거나 맨 뒤로 보낸다. 선택한 것끼리의 차례는 그대로다. 이미 그 자리면 아무 일도 없다. */
	private void changeOrder(boolean front) {
		Map<HudElement, JsonObject> before = EditHistory.capture(selection);
		boolean changed = front ? HudOrder.toFront(selection, enabledElements()) : HudOrder.toBack(selection, enabledElements());

		if (changed && history.push(before, null, ticks)) {
			showNotice(Component.translatable(front ? "cafeteria.hud_edit.to_front" : "cafeteria.hud_edit.to_back"));
			ConfigManager.save();
		}
	}

	/** 메뉴에서 고른 버튼은 누르는 동안 화면에서 빠지므로 초점을 받지 않는다 (바닐라는 누른 위젯에 초점을 준다). */
	@Override
	public void setFocused(GuiEventListener listener) {
		super.setFocused(children().contains(listener) ? listener : null);
	}

	/** 선택을 모두 푼다. */
	public void clearSelection() {
		selection.clear();
	}

	/** 지금 선택돼 있는 요소들 (선택한 순서). */
	public List<HudElement> selection() {
		return List.copyOf(selection);
	}

	/** 꼭짓점 손잡이를 끄는 중인지. */
	public boolean isResizing() {
		return resizing != null;
	}

	/**
	 * 꼭짓점을 끈 거리로 배율을 구한다. 거리는 고정된 반대쪽 꼭짓점에서 잰 것이고 끄는 방향이 양수다.
	 * 가로·세로 중 더 많이 끈 쪽을 따르고(비율 유지), 화면 여유(room)와 설정 범위를 넘지 않는다. 결과는 1% 단위.
	 */
	public static double resizeScale(double distanceX, double distanceY, int baseWidth, int baseHeight, double roomX, double roomY, double min, double max) {
		int baseX = Math.max(1, baseWidth);
		int baseY = Math.max(1, baseHeight);
		double wanted = Math.round(Math.max(distanceX / baseX, distanceY / baseY) * 100.0) / 100.0;
		// 여유는 1% 단위로 내려서, 반올림 때문에 화면 밖으로 1픽셀 나가는 일이 없게 한다.
		double room = Math.floor(Math.min(roomX / baseX, roomY / baseY) * 100.0 + 1.0e-9) / 100.0;
		return Math.max(min, Math.min(max, Math.min(wanted, room)));
	}

	@Override
	protected void drawBackground(Canvas canvas, int mouseX, int mouseY, float partial) {
		// 게임 화면 위에 놓일 위치를 그대로 볼 수 있도록 배경을 흐리거나 어둡게 하지 않는다.
		if (minecraft.level == null) {
			super.drawBackground(canvas, mouseX, mouseY, partial);
		}
	}

	@Override
	protected void draw(Canvas canvas, int mouseX, int mouseY, float partial) {
		// 끌거나 크기를 바꾸거나 박스로 고르는 동안에는 버튼을 숨겨서 아래 요소가 보이게 한다.
		boolean busy = dragging != null || resizing != null || boxSelecting;
		// 버튼은 아래에서 요소 사이에 직접 그린다. 위젯을 그리는 super.draw 가 요소보다 먼저 그리지 않도록 그동안만 숨긴다.
		showButtons(false);
		menu.forEach(row -> Widgets.setVisible(row, false));
		super.draw(canvas, mouseX, mouseY, partial);
		showButtons(!busy);
		menu.forEach(row -> Widgets.setVisible(row, true));
		selection.removeIf(element -> !element.isSwitchedOn());
		List<HudElement> elements = enabledElements();
		// 메뉴나 조작법 판이 열린 동안 마우스는 그것의 것이다.
		boolean pointing = !busy && menu.isEmpty() && !helpShown;
		// 알림, 요소, 버튼 막대, 손잡이·이름표, 메뉴, 조작법 판 순서로 그린다. 1.x 는 층마다 앞으로 당긴다: 같은 깊이에 그리면 그림자 있는 글자와 아이템이 나중에 그린 바탕을 뚫고 나온다.
		// 26.x 는 겹치는 것을 그린 차례대로 위에 쌓으므로 당기지 않는다 (Canvas#raise).
		canvas.push();
		renderNotice(canvas);
		canvas.raise(1.0F);

		// 버튼 밖에 잡을 곳이 남는 요소는 버튼 아래에, 남지 않는 요소는 버튼 위에 그린다. 누를 때의 차례와 같다 (elementAt).
		for (HudElement element : elements) {
			if (!aboveButtons(element)) {
				renderElement(canvas, element, pointing && reachable(element, mouseX, mouseY));
			}
		}

		canvas.raise(LAYER);
		int[] bar = bar();

		if (bar != null) {
			canvas.fill(bar[0], bar[1], bar[2], bar[3], BAR_COLOR);
		}

		// 조작법 판에 덮인 버튼은 마우스를 올려도 밝아지지 않는다.
		buttons.forEach(button -> Widgets.draw(button, canvas, helpShown ? -1 : mouseX, helpShown ? -1 : mouseY, partial));
		canvas.raise(1.0F);

		for (HudElement element : elements) {
			if (aboveButtons(element)) {
				renderElement(canvas, element, pointing && reachable(element, mouseX, mouseY));
			}
		}

		canvas.raise(LAYER);
		// 손잡이는 다른 요소에 가리지 않게 요소를 모두 그린 뒤에 그린다.
		Handle hovered = pointing ? handleAt(mouseX, mouseY) : null;

		for (HudElement element : elements) {
			boolean pointed = pointing && (reachable(element, mouseX, mouseY) || hovered != null && hovered.element() == element);

			if (element == resizing || resizing == null && (selection.contains(element) || pointed)) {
				renderHandles(canvas, element, hovered);
			}
		}

		if (dragging != null) {
			if (guideX != NO_GUIDE) {
				int x = Math.min(guideX, width - 1);
				canvas.fill(x, 0, x + 1, height, Palette.ACCENT);
			}

			if (guideY != NO_GUIDE) {
				int y = Math.min(guideY, height - 1);
				canvas.fill(0, y, width, y + 1, Palette.ACCENT);
			}
		}

		if (boxSelecting) {
			int[] box = box();
			canvas.fill(box[0], box[1], box[2], box[3], BOX_FILL);
			canvas.outline(box[0], box[1], Math.max(1, box[2] - box[0]), Math.max(1, box[3] - box[1]), Palette.ACCENT);
		}

		// 크기를 바꾸는 동안에는 여러 개를 선택했더라도 잡은 요소의 크기를 보여 준다.
		if (!selection.isEmpty()) {
			renderInfo(canvas, resizing != null ? Set.of(resizing) : selection);
		}

		// 마우스 아래의 요소는 고르지 않아도 이름을 보여 준다. 겹쳐 있으면 누를 때 잡히는 것 하나만.
		HudElement under = hovered != null ? hovered.element() : pointing ? elementAt(mouseX, mouseY) : null;

		if (under != null && !selection.contains(under)) {
			renderInfo(canvas, Set.of(under));
		}

		if (!menu.isEmpty()) {
			canvas.raise(1.0F);
			renderMenu(canvas, mouseX, mouseY, partial);
		}

		if (helpShown) {
			canvas.raise(1.0F);
			renderHelp(canvas);
		}

		canvas.pop();
	}

	/** 요소와 그 테두리 (선택: 강조색, 마우스를 올림: 흰색, 그 밖: 반투명 흰색). */
	private void renderElement(Canvas canvas, HudElement element, boolean pointed) {
		element.render(canvas, minecraft);
		int x = element.x(minecraft, width);
		int y = element.y(minecraft, height);

		if (element.isHidden()) {
			// 뒤이어 그리는 요소가 이 덮개에 가리지 않도록 당긴 깊이는 그대로 둔다.
			canvas.raise(1.0F);
			canvas.fill(x, y, x + element.width(minecraft), y + element.height(minecraft), HIDDEN_COVER);
		}

		int color = selection.contains(element) ? Palette.ACCENT : pointed ? 0xFFFFFFFF : 0x80FFFFFF;
		canvas.outline(x - 1, y - 1, element.width(minecraft) + 2, element.height(minecraft) + 2, color);
	}

	private void renderHandles(Canvas canvas, HudElement element, Handle hovered) {
		for (int[] corner : corners(element)) {
			int left = handleLeft(element, corner[0]);
			int top = handleTop(element, corner[1]);
			boolean active = element == resizing ? corner[0] == resizeDirectionX && corner[1] == resizeDirectionY
				: hovered != null && hovered.element() == element && hovered.directionX() == corner[0] && hovered.directionY() == corner[1];
			canvas.fill(left, top, left + HANDLE_SIZE, top + HANDLE_SIZE, 0xFF000000);
			canvas.fill(left + 1, top + 1, left + HANDLE_SIZE - 1, top + HANDLE_SIZE - 1, active ? Palette.ACCENT : 0xFFFFFFFF);
		}
	}

	/** 방금 한 일의 알림을 위쪽 가운데에 한 줄로 보여 준다. */
	private void renderNotice(Canvas canvas) {
		for (Component line : noticeLines()) {
			int half = font.width(line) / 2 + 6;
			canvas.fill(width / 2 - half, NOTICE_TOP, width / 2 + half, NOTICE_TOP + 16, 0xA0000000);
			canvas.centeredText(font, line, width / 2, NOTICE_TOP + 4, 0xFFFFFFFF);
		}
	}

	/** 우클릭 메뉴: 위에서 아래로 펼쳐진다 (Motion.UNFOLD). 다 보이지 않는 줄은 그리지 않는다. */
	private void renderMenu(Canvas canvas, int mouseX, int mouseY, float partial) {
		int shown = Motion.lerp(0, menuPanel[3], Motion.progress(menuOpened, Motion.UNFOLD));
		CafeteriaScreen.renderPanel(canvas, menuPanel[0], menuPanel[1], menuPanel[2], Math.max(2, shown));

		for (Button row : menu) {
			if (Widgets.bottom(row) - menuPanel[1] <= shown) {
				Widgets.draw(row, canvas, mouseX, mouseY, partial);
			}
		}
	}

	/** 조작법 판: 화면을 어둡게 덮고 가운데에 키(주황)와 하는 일(흰색)을 줄마다 보여 준다. 열 때는 위에서 아래로 펼쳐지고, 다 보이지 않는 줄은 그리지 않는다. */
	private void renderHelp(Canvas canvas) {
		int[] panel = helpBounds();
		int shown = Motion.lerp(0, panel[3], Motion.progress(helpOpened, Motion.UNFOLD));
		canvas.fill(0, 0, width, height, Palette.SHADE);
		CafeteriaScreen.renderPanel(canvas, panel[0], panel[1], panel[2], Math.max(2, shown));

		if (shown >= 18) {
			canvas.centeredText(font, Component.translatable("cafeteria.hud_edit.help"), panel[0] + panel[2] / 2, panel[1] + 8, 0xFFFFFFFF);
		}

		int actionX = panel[0] + 8 + helpKeyWidth() + 12;

		for (int i = 0; i < HELP_ROWS.length; i++) {
			int y = panel[1] + 22 + i * 11;

			if (y + 11 - panel[1] > shown) {
				break;
			}

			canvas.text(font, helpKey(HELP_ROWS[i]), panel[0] + 8, y + 1, Palette.ACCENT, false);
			canvas.text(font, Component.translatable("cafeteria.hud_edit.help." + HELP_ROWS[i]), actionX, y + 1, 0xFFFFFFFF, false);
		}
	}

	/**
	 * 요소(여러 개면 전체를 감싸는 영역) 바로 위에 정보를 보여 준다. 자리가 없으면 아래에 보여 준다.
	 * 하나면 이름·좌표·크기(숨긴 요소면 숨김도), 여러 개면 선택한 개수.
	 */
	private void renderInfo(Canvas canvas, Collection<HudElement> shown) {
		int left = Integer.MAX_VALUE;
		int top = Integer.MAX_VALUE;
		int bottom = Integer.MIN_VALUE;

		for (HudElement element : shown) {
			left = Math.min(left, element.x(minecraft, width));
			top = Math.min(top, element.y(minecraft, height));
			bottom = Math.max(bottom, element.y(minecraft, height) + element.height(minecraft));
		}

		String info;

		if (shown.size() == 1) {
			HudElement only = shown.iterator().next();
			info = only.name().getString() + "  " + left + ", " + top + (only.resizable() ? "  " + Math.round(only.scale.get() * 100.0) + "%" : "")
				+ (only.isHidden() ? "  " + Component.translatable("cafeteria.hud_edit.hidden").getString() : "");
		} else {
			info = Component.translatable("cafeteria.hud_edit.selected_count", shown.size()).getString();
		}

		int infoWidth = font.width(info) + 6;
		int infoX = Math.max(0, Math.min(left - 1, width - infoWidth));
		// 위에 자리가 없거나 위쪽 버튼 막대에 걸리면 아래에 보여 준다 (아래에도 자리가 없으면 위에).
		boolean above = top - 13 >= 0 && !overlapsBar(infoX, top - 13, infoWidth, 11);
		int infoY = above || bottom + 13 > height ? Math.max(0, top - 13) : bottom + 2;
		canvas.fill(infoX, infoY, infoX + infoWidth, infoY + 11, 0xE0000000);
		canvas.text(font, info, infoX + 3, infoY + 2, Palette.ACCENT, false);
	}

	/** 켜져 있는 요소들. 아래에 그려지는 것부터: 앞뒤 순서(HudElement#layer)대로, 같으면 아래의 층 차례로. */
	private List<HudElement> enabledElements() {
		List<HudElement> elements = new ArrayList<>();

		// 넓은 요소를 먼저 넣어 아래에 깐다. 그 위에 놓인 요소가 가려지거나 클릭을 빼앗기지 않는다.
		// 맨 아래는 옮길 수 없는 채팅, 그 위가 타이틀·스코어보드·보스바, 그 위가 채팅 검색칸(켜져 있을 때), 맨 위가 나머지다.
		// 채팅 검색칸은 GUI 높이 240 안팎에서 기본 자리가 보스바 예시와 겹치는데, 옮기려고 찾는 쪽은 검색칸이라 보스바 위에 둔다.
		// 나머지(FPS 같은 작은 요소)보다는 아래에 둔다. 넓은 검색칸이 위에 있으면 그 밑에 들어간 작은 요소를 잡을 수 없지만, 반대면 둘 다 잡힌다.
		for (int tier = 0; tier < 3; tier++) {
			if (tier == 2 && Modules.CHAT_SEARCH_BAR.isSwitchedOn()) {
				elements.add(Modules.CHAT_SEARCH_BAR);
			}

			for (HudElement element : Modules.HUD) {
				if (element.isSwitchedOn() && tier(element) == tier) {
					elements.add(element);
				}
			}
		}

		return HudOrder.sorted(elements);
	}

	/** 편집 화면에서 요소가 놓이는 층 (0 이 맨 아래). 앞뒤 순서를 바꾸지 않은 요소들은 이 차례로 쌓인다. */
	private static int tier(HudElement element) {
		if (!element.movable()) {
			return 0;
		}

		return element.underlay() ? 1 : 2;
	}

	private boolean contains(HudElement element, double mouseX, double mouseY) {
		int x = element.x(minecraft, width);
		int y = element.y(minecraft, height);
		return mouseX >= x && mouseX < x + element.width(minecraft) && mouseY >= y && mouseY < y + element.height(minecraft);
	}

	/**
	 * 그 자리를 누르면 잡히는 요소. 그려진 차례대로 위에서부터 찾는다: 버튼 위의 요소(aboveButtons), 버튼, 나머지 요소.
	 * 버튼이 먼저 눌리는 자리면 null.
	 */
	private HudElement elementAt(double mouseX, double mouseY) {
		List<HudElement> elements = enabledElements();

		for (int i = elements.size() - 1; i >= 0; i--) {
			if (aboveButtons(elements.get(i)) && contains(elements.get(i), mouseX, mouseY)) {
				return elements.get(i);
			}
		}

		if (onBar(mouseX, mouseY)) {
			return null;
		}

		for (int i = elements.size() - 1; i >= 0; i--) {
			if (contains(elements.get(i), mouseX, mouseY)) {
				return elements.get(i);
			}
		}

		return null;
	}

	/** 버튼 막대 위인지 (끌거나 박스로 고르는 동안에는 버튼이 숨어서 막대도 없다). */
	private boolean onBar(double mouseX, double mouseY) {
		int[] bar = bar();
		return bar != null && mouseX >= bar[0] && mouseX < bar[2] && mouseY >= bar[1] && mouseY < bar[3];
	}

	private boolean overlapsBar(int x, int y, int width, int height) {
		int[] bar = bar();
		return bar != null && x < bar[2] && x + width > bar[0] && y < bar[3] && y + height > bar[1];
	}

	/** 보이는 버튼을 감싸는 막대 (왼쪽, 위, 오른쪽, 아래). 버튼이 숨어 있으면 null. */
	private int[] bar() {
		int left = Integer.MAX_VALUE;
		int top = Integer.MAX_VALUE;
		int right = Integer.MIN_VALUE;
		int bottom = Integer.MIN_VALUE;

		for (Button button : buttons) {
			if (Widgets.visible(button)) {
				left = Math.min(left, button.getX());
				top = Math.min(top, button.getY());
				right = Math.max(right, Widgets.right(button));
				bottom = Math.max(bottom, Widgets.bottom(button));
			}
		}

		return left > right ? null : new int[] {left - BAR_PADDING, top - BAR_PADDING, right + BAR_PADDING, bottom + BAR_PADDING};
	}

	/** 그 자리에서 이 요소를 잡을 수 있는지: 요소 안이고, 요소를 덮은 버튼 막대 위가 아니다. 마우스를 올렸을 때의 흰 테두리와 손잡이도 이것으로 정한다. */
	private boolean reachable(HudElement element, double mouseX, double mouseY) {
		return contains(element, mouseX, mouseY) && (aboveButtons(element) || !onBar(mouseX, mouseY));
	}

	/**
	 * 버튼 위에 그리고 버튼보다 먼저 잡는 요소인지: 버튼 막대(bar)와 겹치는데, 그 밖으로 잡을 곳
	 * (가로·세로 GRAB_SIZE 이상)이 남지 않는다. 그런 요소가 버튼 아래에 깔리면 다시 옮길 수 없다.
	 * 버튼 밖으로 잡을 곳이 남는 요소는 버튼 아래에 깔리고, 겹친 자리는 버튼이 먼저 눌린다.
	 */
	private boolean aboveButtons(HudElement element) {
		int[] bar = bar();

		// 보이는 버튼이 없으면 막대도 없어서 무엇과도 겹치지 않는다.
		if (bar == null) {
			return false;
		}

		int boxLeft = bar[0];
		int boxTop = bar[1];
		int boxRight = bar[2];
		int boxBottom = bar[3];
		int left = element.x(minecraft, width);
		int top = element.y(minecraft, height);
		int right = left + element.width(minecraft);
		int bottom = top + element.height(minecraft);

		if (right <= boxLeft || left >= boxRight || bottom <= boxTop || top >= boxBottom) {
			return false;
		}

		// 버튼 자리 왼쪽·오른쪽으로 나온 곳은 요소의 높이만큼, 위·아래로 나온 곳은 요소의 폭만큼 이어진다.
		boolean besides = (boxLeft - left >= GRAB_SIZE || right - boxRight >= GRAB_SIZE) && bottom - top >= GRAB_SIZE;
		boolean aboveOrBelow = (boxTop - top >= GRAB_SIZE || bottom - boxBottom >= GRAB_SIZE) && right - left >= GRAB_SIZE;
		return !besides && !aboveOrBelow;
	}

	private void selectOnly(HudElement element) {
		selection.clear();
		selection.add(element);
	}

	/** 꼭짓점 손잡이 하나: 어느 요소의 어느 쪽 꼭짓점인지. */
	private record Handle(HudElement element, int directionX, int directionY) {
	}

	private static int[][] corners(HudElement element) {
		if (!element.resizable()) {
			return NO_CORNERS;
		}

		return element.movable() ? CORNERS : TOP_RIGHT_CORNER;
	}

	/** 손잡이 네모의 왼쪽 좌표. 테두리(요소보다 1픽셀 바깥)의 꼭짓점이 네모 가운데에 온다. */
	private int handleLeft(HudElement element, int directionX) {
		int x = element.x(minecraft, width);
		return (directionX > 0 ? x + element.width(minecraft) : x - 1) - HANDLE_SIZE / 2;
	}

	private int handleTop(HudElement element, int directionY) {
		int y = element.y(minecraft, height);
		return (directionY > 0 ? y + element.height(minecraft) : y - 1) - HANDLE_SIZE / 2;
	}

	/**
	 * 마우스로 잡히는 손잡이. 그려진 네모 안이 먼저고, 아니면 그 둘레(HANDLE_MARGIN)까지 본다.
	 * 둘레에 요소나 버튼이 있으면 그것이 먼저다. 그래야 작은 요소를 옮기거나 옆에 붙은 요소를 잡을 수 있다.
	 */
	private Handle handleAt(double mouseX, double mouseY) {
		Handle drawn = handleAt(mouseX, mouseY, 0);
		return drawn != null || elementAt(mouseX, mouseY) != null || onBar(mouseX, mouseY) ? drawn : handleAt(mouseX, mouseY, HANDLE_MARGIN);
	}

	/** 그려진 네모에서 margin 안에 있는 손잡이. 선택한 요소의 손잡이가 먼저고, 그다음은 위에 그려진 요소 순서다. */
	private Handle handleAt(double mouseX, double mouseY, int margin) {
		List<HudElement> elements = enabledElements();

		for (boolean selected : new boolean[] {true, false}) {
			for (int i = elements.size() - 1; i >= 0; i--) {
				HudElement element = elements.get(i);

				if (selection.contains(element) != selected) {
					continue;
				}

				for (int[] corner : corners(element)) {
					int left = handleLeft(element, corner[0]);
					int top = handleTop(element, corner[1]);

					if (mouseX >= left - margin && mouseX < left + HANDLE_SIZE + margin && mouseY >= top - margin && mouseY < top + HANDLE_SIZE + margin) {
						return new Handle(element, corner[0], corner[1]);
					}
				}
			}
		}

		return null;
	}

	@Override
	protected boolean mouseDown(Click click) {
		double mouseX = click.x();
		double mouseY = click.y();
		// macOS 에서는 Cmd.
		boolean ctrl = click.control();
		menuKeyArmed = false;

		if (helpShown) {
			// 조작법 판이 열린 동안에는 어디를 눌러도 판만 닫는다 ([조작법] 을 다시 누른 것도).
			helpShown = false;
			return true;
		}

		if (!menu.isEmpty()) {
			// 메뉴 밖을 누르면 메뉴만 닫는다. 그 자리의 버튼이나 요소까지 눌리지 않는다.
			if (mouseX >= menuPanel[0] && mouseX < menuPanel[0] + menuPanel[2] && mouseY >= menuPanel[1] && mouseY < menuPanel[1] + menuPanel[3]) {
				// 메뉴는 버튼 막대 위에 겹쳐 뜰 수 있다. children() 에서 막대의 버튼이 메뉴의 줄보다 앞이라, 누르는 동안만 숨겨서 메뉴의 줄이 받게 한다.
				boolean shown = Widgets.visible(buttons.get(0));
				showButtons(false);

				try {
					super.mouseDown(click);
				} finally {
					showButtons(shown);
				}
			} else {
				closeMenu();
			}

			return true;
		}

		// 손잡이와 요소를 버튼보다 먼저 잡는다. 다만 버튼 밖에 잡을 곳이 남는 요소는 버튼 아래에 깔려서 겹친 자리는 버튼이 먼저다 (elementAt).
		boolean onHud = (click.isLeft() && handleAt(mouseX, mouseY) != null) || elementAt(mouseX, mouseY) != null;

		if (!onHud && super.mouseDown(click)) {
			return true;
		}

		// 버튼 사이와 둘레의 막대는 눌러도 아무 일도 없다 (밑에 깔린 요소를 잡거나 박스 선택을 시작하지 않는다).
		if (!onHud && onBar(mouseX, mouseY)) {
			return true;
		}

		if (click.isLeft()) {
			// 손잡이는 요소 가장자리에 걸쳐 있어서, 이동이나 박스 선택보다 먼저 확인한다.
			Handle handle = handleAt(mouseX, mouseY);

			if (handle != null) {
				startResize(handle, mouseX, mouseY);
				return true;
			}
		}

		HudElement element = elementAt(mouseX, mouseY);

		if (click.isLeft()) {
			if (element == null || !element.movable()) {
				// 옮길 수 없는 요소(채팅)는 끌 수 없다. 그 위에서 끌면 빈 곳처럼 박스 선택이 되고, 끌지 않고 떼면 그 요소만 선택한다.
				startBoxSelection(mouseX, mouseY, ctrl);
				clickSelect = element != null && !ctrl ? element : null;
				return true;
			}

			collapseOnRelease = false;

			if (ctrl) {
				// Ctrl+클릭: 선택에 넣거나 뺀다. 뺀 요소는 끌지 않는다.
				if (selection.remove(element)) {
					return true;
				}

				// 옮길 수 없는 요소는 다른 요소와 함께 선택되지 않는다.
				selection.removeIf(other -> !other.movable());
				selection.add(element);
			} else if (selection.contains(element)) {
				collapseOnRelease = selection.size() > 1;
			} else {
				selectOnly(element);
			}

			startDrag(element, mouseX, mouseY);
			return true;
		}

		if (click.isRight() && element != null) {
			// 고른 묶음 안의 요소를 우클릭하면 묶음은 그대로 두고, 메뉴의 앞뒤 순서는 묶음 전체에 한다.
			if (!selection.contains(element)) {
				selectOnly(element);
			}

			openMenu(element, mouseX, mouseY);
			return true;
		}

		return false;
	}

	/** 손잡이를 잡는다. 선택 밖의 요소면 그것만 선택하고, 선택 안의 요소면 선택은 그대로 두고 그 요소만 바꾼다. */
	private void startResize(Handle handle, double mouseX, double mouseY) {
		HudElement element = handle.element();

		if (!selection.contains(element)) {
			selectOnly(element);
		}

		int left = element.x(minecraft, width);
		int top = element.y(minecraft, height);
		int right = left + element.width(minecraft);
		int bottom = top + element.height(minecraft);
		resizing = element;
		resizeDirectionX = handle.directionX();
		resizeDirectionY = handle.directionY();
		resizeFixedX = resizeDirectionX > 0 ? left : right;
		resizeFixedY = resizeDirectionY > 0 ? top : bottom;
		resizeGrabX = mouseX - (resizeDirectionX > 0 ? right : left);
		resizeGrabY = mouseY - (resizeDirectionY > 0 ? bottom : top);
		press(mouseX, mouseY, List.of(element));
	}

	/** 끌기나 크기 조절을 시작한다. 바뀔 요소들의 지금 상태를 찍어 둔다. */
	private void press(double mouseX, double mouseY, Collection<HudElement> elements) {
		pressX = mouseX;
		pressY = mouseY;
		dragMoved = false;
		beforeDrag = EditHistory.capture(elements);
	}

	/** 잡은 꼭짓점이 마우스를 따라오도록 크기를 바꾸고, 반대쪽 꼭짓점이 제자리에 있게 위치를 맞춘다. */
	private void resizeTo(double mouseX, double mouseY) {
		double distanceX = (mouseX - resizeGrabX - resizeFixedX) * resizeDirectionX;
		double distanceY = (mouseY - resizeGrabY - resizeFixedY) * resizeDirectionY;
		double roomX = resizeDirectionX > 0 ? width - resizeFixedX : resizeFixedX;
		double roomY = resizeDirectionY > 0 ? height - resizeFixedY : resizeFixedY;
		resizing.scale.set(resizeScale(distanceX, distanceY, resizing.baseWidth(minecraft), resizing.baseHeight(minecraft),
			roomX, roomY, resizing.scale.min(), resizing.scale.max()));
		int x = resizeDirectionX > 0 ? resizeFixedX : resizeFixedX - resizing.width(minecraft);
		int y = resizeDirectionY > 0 ? resizeFixedY : resizeFixedY - resizing.height(minecraft);
		resizing.setPosition(minecraft, x, y, width, height);
	}

	private void startBoxSelection(double mouseX, double mouseY, boolean ctrl) {
		if (!ctrl) {
			selection.clear();
		}

		selection.removeIf(element -> !element.movable());
		boxMoved = false;
		clickSelect = null;
		boxBase.clear();
		boxBase.addAll(selection);
		boxSelecting = true;
		boxStartX = mouseX;
		boxStartY = mouseY;
		boxEndX = mouseX;
		boxEndY = mouseY;
	}

	private void startDrag(HudElement element, double mouseX, double mouseY) {
		dragging = element;
		grabOffsetX = mouseX - element.x(minecraft, width);
		grabOffsetY = mouseY - element.y(minecraft, height);
		dragStart.clear();
		dragStart.putAll(positions());
		press(mouseX, mouseY, selection);
	}

	/** 선택한 요소들의 현재 위치. */
	private Map<HudElement, int[]> positions() {
		Map<HudElement, int[]> positions = new LinkedHashMap<>();

		for (HudElement element : selection) {
			positions.put(element, new int[] {element.x(minecraft, width), element.y(minecraft, height)});
		}

		return positions;
	}

	/** 박스의 왼쪽·위·오른쪽·아래 좌표. */
	private int[] box() {
		return new int[] {
			Mth.floor(Math.min(boxStartX, boxEndX)), Mth.floor(Math.min(boxStartY, boxEndY)),
			Mth.ceil(Math.max(boxStartX, boxEndX)), Mth.ceil(Math.max(boxStartY, boxEndY))
		};
	}

	/** 박스에 조금이라도 닿은 요소를 선택한다. 옮길 수 없는 요소(채팅)는 넣지 않는다. */
	private void updateBoxSelection() {
		int[] box = box();
		selection.clear();
		selection.addAll(boxBase);

		for (HudElement element : enabledElements()) {
			int x = element.x(minecraft, width);
			int y = element.y(minecraft, height);

			if (element.movable() && x < box[2] && x + element.width(minecraft) > box[0] && y < box[3] && y + element.height(minecraft) > box[1]) {
				selection.add(element);
			}
		}
	}

	@Override
	protected boolean mouseDrag(Click click, double dragX, double dragY) {
		double mouseX = click.x();
		double mouseY = click.y();

		if (!click.isLeft()) {
			return super.mouseDrag(click, dragX, dragY);
		}

		if (resizing != null || dragging != null) {
			// 누르면서 손이 조금 흔들린 것은 끌기가 아니다. 바닐라 요소는 제자리에 다시 놓기만 해도 바닐라 자리를 떠난다.
			if (!dragMoved && Math.abs(mouseX - pressX) < 1.0 && Math.abs(mouseY - pressY) < 1.0) {
				return true;
			}

			dragMoved = true;
		}

		if (resizing != null) {
			resizeTo(mouseX, mouseY);
			return true;
		}

		if (boxSelecting) {
			boxMoved = true;
			boxEndX = mouseX;
			boxEndY = mouseY;
			updateBoxSelection();
			return true;
		}

		if (dragging == null) {
			return super.mouseDrag(click, dragX, dragY);
		}

		double x = mouseX - grabOffsetX;
		double y = mouseY - grabOffsetY;
		guideX = NO_GUIDE;
		guideY = NO_GUIDE;

		// 끄는 도중에 Shift 를 바꿔도 따라가도록 지금 상태를 본다 (26.x 의 끌기 이벤트는 누른 때의 조합 키를 싣고 있다).
		if (Game.shiftDown()) {
			x = snap(x, dragging.width(minecraft), true);
			y = snap(y, dragging.height(minecraft), false);
		}

		int[] origin = dragStart.get(dragging);
		moveFrom(dragStart, (int) Math.round(x) - origin[0], (int) Math.round(y) - origin[1]);
		return true;
	}

	/**
	 * 요소들을 기준 위치에서 (deltaX, deltaY) 만큼 옮긴다.
	 * 묶음 전체가 화면 안에 머물도록 이동량을 줄여서, 가장자리에 닿아도 요소 사이의 간격이 유지된다.
	 */
	private void moveFrom(Map<HudElement, int[]> origins, int deltaX, int deltaY) {
		int minX = Integer.MIN_VALUE;
		int maxX = Integer.MAX_VALUE;
		int minY = Integer.MIN_VALUE;
		int maxY = Integer.MAX_VALUE;

		for (Map.Entry<HudElement, int[]> entry : origins.entrySet()) {
			HudElement element = entry.getKey();
			int[] origin = entry.getValue();
			minX = Math.max(minX, -origin[0]);
			maxX = Math.min(maxX, width - element.width(minecraft) - origin[0]);
			minY = Math.max(minY, -origin[1]);
			maxY = Math.min(maxY, height - element.height(minecraft) - origin[1]);
		}

		// 화면보다 큰 요소가 섞여 있으면 범위가 뒤집힐 수 있다. 그럴 때는 왼쪽·위쪽 기준을 따른다.
		int limitedX = Math.max(minX, Math.min(deltaX, maxX));
		int limitedY = Math.max(minY, Math.min(deltaY, maxY));

		for (Map.Entry<HudElement, int[]> entry : origins.entrySet()) {
			HudElement element = entry.getKey();
			int x = entry.getValue()[0] + limitedX;
			int y = entry.getValue()[1] + limitedY;

			// 화면 끝에서 더 미는 방향키처럼 자리가 그대로면 건드리지 않는다 (되돌리기에 빈 단계가 생기지 않게).
			if (x != element.x(minecraft, width) || y != element.y(minecraft, height)) {
				element.setPosition(minecraft, x, y, width, height);
			}
		}
	}

	/**
	 * 요소의 왼쪽·가운데·오른쪽(세로 방향이면 위·가운데·아래)이 안내선 근처에 오면 그 선에 붙인 위치를 돌려준다.
	 * 안내선: 화면의 양 끝과 가운데, 함께 움직이지 않는 다른 요소의 양 끝과 가운데.
	 */
	private double snap(double position, int size, boolean horizontal) {
		List<Double> lines = new ArrayList<>();
		int screenSize = horizontal ? width : height;
		lines.add(0.0);
		lines.add(screenSize / 2.0);
		lines.add((double) screenSize);

		for (HudElement other : enabledElements()) {
			if (selection.contains(other)) {
				continue;
			}

			int start = horizontal ? other.x(minecraft, width) : other.y(minecraft, height);
			int otherSize = horizontal ? other.width(minecraft) : other.height(minecraft);
			lines.add((double) start);
			lines.add(start + otherSize / 2.0);
			lines.add((double) (start + otherSize));
		}

		double closest = SNAP_DISTANCE + 1.0;
		double snapped = position;
		int guide = NO_GUIDE;

		for (double line : lines) {
			for (double offset : new double[] {0.0, size / 2.0, size}) {
				double distance = Math.abs(position + offset - line);

				if (distance < closest) {
					closest = distance;
					snapped = line - offset;
					guide = (int) Math.round(line);
				}
			}
		}

		if (horizontal) {
			guideX = guide;
		} else {
			guideY = guide;
		}

		return snapped;
	}

	@Override
	protected boolean mouseUp(Click click) {
		if (click.isLeft() && resizing != null) {
			resizing = null;
			history.push(beforeDrag, null, ticks);
			return true;
		}

		if (click.isLeft() && boxSelecting) {
			if (clickSelect != null && !boxMoved) {
				selectOnly(clickSelect);
			}

			boxSelecting = false;
			clickSelect = null;
			boxBase.clear();
			return true;
		}

		if (click.isLeft() && dragging != null) {
			if (!dragMoved && collapseOnRelease) {
				selectOnly(dragging);
			}

			dragging = null;
			dragStart.clear();
			guideX = NO_GUIDE;
			guideY = NO_GUIDE;
			history.push(beforeDrag, null, ticks);
			return true;
		}

		return super.mouseUp(click);
	}

	@Override
	protected boolean wheel(double mouseX, double mouseY, double amount) {
		menuKeyArmed = false;
		// 끄는 동안의 휠은 끌고 있는 요소의 크기를 바꾼다 (되돌리기에는 끌기와 한 단계다).
		HudElement hovered = dragging != null ? dragging : elementAt(mouseX, mouseY);

		if (hovered == null || amount == 0.0 || resizing != null || boxSelecting || !menu.isEmpty() || helpShown) {
			return false;
		}

		// 선택한 묶음 위에서 굴리면 묶음 전체의 크기를, 그 밖의 요소 위에서 굴리면 그 요소만 바꾼다.
		if (!selection.contains(hovered)) {
			selectOnly(hovered);
		}

		Map<HudElement, JsonObject> before = EditHistory.capture(selection);

		for (HudElement element : selection) {
			if (element.resizable()) {
				element.rescale(minecraft, element.scale.get() + Math.signum(amount) * 0.1, width, height);
			}
		}

		if (dragging == null) {
			history.push(before, List.of("scale", selection()), ticks);
		}

		return true;
	}

	@Override
	protected boolean keyDown(KeyPress key) {
		// 메뉴 키(오른쪽 Shift)는 맞춤과 10칸씩의 Shift 이기도 하므로, 누를 때가 아니라 다른 것을 하지 않고 뗄 때 닫는다 (keyUp).
		if (key.matches(CafeteriaClient.menuKey)) {
			if (KeyState.closesMenu(this, key)) {
				menuKeyArmed = dragging == null && resizing == null && !boxSelecting;
			}

			return true;
		}

		menuKeyArmed = false;

		if (helpShown) {
			// 조작법 판이 열린 동안에는 H 와 Esc 가 판만 닫고, 다른 키는 배치를 바꾸지 않도록 받지 않는다.
			if (key.is(Keys.H) || key.isEscape()) {
				helpShown = false;
			}

			return true;
		}

		if (!menu.isEmpty()) {
			// 메뉴가 열려 있으면 Esc 는 메뉴만 닫는다. 다른 키는 메뉴를 닫고 평소처럼 일한다.
			closeMenu();

			if (key.isEscape()) {
				return true;
			}
		}

		if (key.is(Keys.H)) {
			// 끌거나 크기를 바꾸거나 네모로 고르는 도중에는 열지 않는다 (판이 열려도 끌기가 이어졌다).
			if (dragging == null && resizing == null && !boxSelecting) {
				toggleHelp();
			}

			return true;
		}

		if (key.control() && (key.is(Keys.Z) || key.is(Keys.Y))) {
			if (dragging == null && resizing == null && !boxSelecting) {
				restored(key.is(Keys.Y) || key.shift() ? history.redo() : history.undo());
			}

			return true;
		}

		if (key.selectAll()) {
			selection.clear();

			for (HudElement element : enabledElements()) {
				if (element.movable()) {
					selection.add(element);
				}
			}

			return true;
		}

		if (!selection.isEmpty() && dragging == null && resizing == null) {
			if (key.is(Keys.R)) {
				resetPositions();
				return true;
			}

			if (key.is(Keys.DELETE)) {
				removeSelected();
				return true;
			}

			if (key.is(Keys.PAGE_UP) || key.is(Keys.PAGE_DOWN)) {
				changeOrder(key.is(Keys.PAGE_UP));
				return true;
			}

			int step = key.shift() ? 10 : 1;
			int deltaX = key.is(Keys.LEFT) ? -step : key.is(Keys.RIGHT) ? step : 0;
			int deltaY = key.is(Keys.UP) ? -step : key.is(Keys.DOWN) ? step : 0;

			if (deltaX != 0 || deltaY != 0) {
				Map<HudElement, JsonObject> before = EditHistory.capture(selection);
				moveFrom(positions(), deltaX, deltaY);
				history.push(before, List.of("move", selection()), ticks);
				return true;
			}
		}

		return super.keyDown(key);
	}

	@Override
	protected boolean keyUp(KeyPress key) {
		if (menuKeyArmed && key.matches(CafeteriaClient.menuKey)) {
			onClose();
			return true;
		}

		return super.keyUp(key);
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
