package io.github.lhj080902.cafeteria.gui;

import com.google.gson.JsonObject;
import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.KeyState;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.compat.Canvas;
import io.github.lhj080902.cafeteria.compat.KeyPress;
import io.github.lhj080902.cafeteria.config.ConfigManager;
import io.github.lhj080902.cafeteria.hud.HudElement;
import io.github.lhj080902.cafeteria.hud.VanillaHudElement;
import io.github.lhj080902.cafeteria.util.MathUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import com.mojang.blaze3d.platform.InputConstants;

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
 *   <li>휠: 크기 조절 (10% 단위). 오른쪽 클릭: 그 요소의 설정 열기.</li>
 *   <li>Delete: 선택한 요소를 끈다 ([+ 추가]나 설정의 HUD 탭에서 다시 켠다). 채팅창은 끄지 않는다.</li>
 *   <li>[+ 추가]: 꺼진 요소의 이름을 펼치고, 고른 것을 켜서 화면 가운데에 놓는다. 모두 켜져 있으면 버튼이 없다.</li>
 *   <li>Ctrl+Z: 되돌리기, Ctrl+Y 나 Ctrl+Shift+Z: 다시 하기 (EditHistory). 다른 화면으로 가면 비운다.</li>
 *   <li>H: 위쪽의 조작법을 펴고 접는다. 처음에는 펴져 있다가 5초 뒤 한 줄로 접힌다.</li>
 *   <li>R: 선택한 요소만 기본 위치로 (요소 하나는 우클릭 설정 화면의 "위치 초기화"로도). 크기는 그대로 둔다.
 *       모든 요소를 한꺼번에 되돌리는 "전체 위치 초기화"는 실수로 누르지 않도록 [설정] 안(CafeteriaScreen)에 확인을 거쳐 둔다.</li>
 *   <li>옮길 수 없는 요소(채팅): 눌렀다 떼면 그것만 선택된다. 다른 요소와 함께 선택되지 않고, 박스 선택·Ctrl+A·Ctrl+클릭에 들어가지 않는다.
 *       그 위에서 끌면 빈 곳처럼 박스 선택이 된다.</li>
 *   <li>채팅 검색칸: 채팅 검색이 켜져 있으면 채팅을 열었을 때의 자리에 나와서 다른 요소처럼 옮긴다. 크기는 바꿀 수 없고(손잡이·휠 없음),
 *       Delete 로 끄지 않으며, 우클릭하면 채팅 검색 설정을 연다.</li>
 *   <li>위쪽 버튼과 겹친 요소: 버튼 밖으로 잡을 곳(가로·세로 GRAB_SIZE 이상)이 남으면 버튼 아래에 깔리고, 겹친 자리는 버튼이 먼저 눌린다
 *       (채팅 검색칸은 GUI 높이 300 안팎에서 기본 자리가 버튼 줄에 걸린다). 잡을 곳이 남지 않으면 버튼 위에 그리고 먼저 잡는다
 *       (버튼에 가려 다시 옮길 수 없게 되지 않도록, 1.6.1).</li>
 * </ul>
 */
public class HudEditScreen extends Screen {
	/** 이 거리(픽셀) 안으로 들어오면 안내선에 붙는다. */
	private static final int SNAP_DISTANCE = 6;
	private static final int NO_GUIDE = Integer.MIN_VALUE;
	private static final int BOX_FILL = 0x33F2A65A;
	/** 안내문의 위쪽 좌표. 화면 맨 위 가운데는 보스바 자리라서 그 아래에 둔다. */
	private static final int HINT_TOP = 22;
	/** 버튼 줄의 위쪽 좌표: 세 줄짜리 안내문 상자 바로 아래. */
	private static final int BUTTONS_TOP = HINT_TOP + 5 + 3 * 11 + 3;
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
	/** 처음에 조작법을 펴 두는 시간과, 방금 한 일을 알리는 시간 (틱). */
	private static final int HINT_TICKS = 100;
	private static final int NOTICE_TICKS = 60;
	/** 숨긴 요소를 어둡게 덮는 색. */
	private static final int HIDDEN_COVER = 0xA0000000;
	/** [+ 추가] 목록: 한 열의 최대 줄 수, 칸의 최대 폭과 높이, 칸 사이, 테두리 안쪽 여백, 화면 끝과의 틈. */
	private static final int OPTION_ROWS = 5;
	private static final int OPTION_WIDTH = 100;
	private static final int OPTION_HEIGHT = 16;
	private static final int OPTION_GAP = 2;
	private static final int OPTIONS_PADDING = 6;
	private static final int OPTIONS_MARGIN = 4;

	private final Screen parent;
	/** 위쪽 버튼들: [설정], [완료], [+ 추가]. */
	private List<Button> buttons = List.of();
	private Button addButton;
	/** 펼친 [+ 추가] 목록의 칸들 (접혀 있으면 비어 있다)과 그 바탕 {x, y, 폭, 높이}. */
	private final List<Button> options = new ArrayList<>();
	private int[] optionsPanel;
	private final EditHistory history = new EditHistory();
	/** 이 화면에서 지난 틱 수. 아래 둘은 이 값이 될 때까지 조작법을 펴 두고, 알림을 보여 준다. */
	private int ticks;
	private int hintUntil = HINT_TICKS;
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
		// 버튼은 화면 아래(핫바·체력)를 가리지 않도록 위쪽 안내문 바로 아래에 둔다.
		// [설정]·[완료]는 가운데에. 요소 하나의 위치 초기화는 그 요소를 우클릭해서 여는 설정 화면 안에 있다 (R 키로도 된다).
		int y = BUTTONS_TOP;
		Button settingsButton = addRenderableWidget(Button.builder(Component.translatable("cafeteria.hud_edit.settings"), button -> minecraft.gui.setScreen(new CafeteriaScreen(this)))
			.bounds(width / 2 - 84, y, 100, 20).build());
		Button doneButton = addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose())
			.bounds(width / 2 + 20, y, 64, 20).build());
		// 키보드로 열면 첫 위젯에 초점이 가므로 [설정]을 먼저 넣는다.
		addButton = addRenderableWidget(Button.builder(Component.translatable("cafeteria.hud_edit.add"), button -> toggleOptions())
			.bounds(width / 2 - 148, y, 60, 20).build());
		buttons = List.of(settingsButton, doneButton, addButton);
		options.clear();
		showButtons(true);
	}

	/** 위쪽 버튼을 보이거나 감춘다. [+ 추가]는 꺼진 요소가 있을 때만 보인다. */
	private void showButtons(boolean shown) {
		buttons.forEach(button -> button.visible = shown);
		addButton.visible = shown && Modules.HUD.stream().anyMatch(element -> !element.isSwitchedOn());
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
		closeOptions();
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
	 * 선택한 요소를 끈다 (지우는 것이 아니라 꺼짐으로 바꾼다. [+ 추가]나 설정의 HUD 탭에서 다시 켤 수 있다).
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

	/** 위쪽 안내 자리에 지금 보이는 글: 방금 한 일의 알림, 조작법 세 줄, 또는 접힌 한 줄. */
	public List<Component> hintLines() {
		if (ticks < noticeUntil) {
			return List.of(notice);
		}

		if (ticks >= hintUntil) {
			return List.of(Component.translatable("cafeteria.hud_edit.hint_folded"));
		}

		return List.of(
			Component.translatable("cafeteria.hud_edit.hint"),
			Component.translatable("cafeteria.hud_edit.hint2"),
			Component.translatable("cafeteria.hud_edit.hint3"));
	}

	/** H: 조작법을 펴거나 접는다. 알림이 떠 있으면 알림을 치우고 편다. 직접 편 조작법은 저절로 접히지 않는다. */
	private void toggleHint() {
		hintUntil = ticks < noticeUntil || ticks >= hintUntil ? Integer.MAX_VALUE : 0;
		noticeUntil = 0;
	}

	/** [+ 추가]: 꺼진 요소의 이름을 버튼 줄 아래에 펼친다. 낮은 화면에서는 줄을 줄이고 열을 늘려서 화면 안에 둔다. 펼쳐져 있으면 접는다. */
	private void toggleOptions() {
		if (!options.isEmpty()) {
			closeOptions();
			return;
		}

		List<HudElement> off = Modules.HUD.stream().filter(element -> !element.isSwitchedOn()).toList();
		int top = BUTTONS_TOP + 24;
		int inset = OPTIONS_PADDING * 2 - OPTION_GAP;
		int rows = MathUtil.clamp((height - OPTIONS_MARGIN - top - inset) / (OPTION_HEIGHT + OPTION_GAP), 1, OPTION_ROWS);
		int columns = (off.size() + rows - 1) / rows;
		int stepX = Math.min(OPTION_WIDTH + OPTION_GAP, (width - OPTIONS_MARGIN * 2 - inset) / columns);
		int stepY = OPTION_HEIGHT + OPTION_GAP;
		int panelWidth = columns * stepX + inset;
		int left = MathUtil.clamp(addButton.getX(), OPTIONS_MARGIN, Math.max(OPTIONS_MARGIN, width - OPTIONS_MARGIN - panelWidth));
		optionsPanel = new int[] {left, top, panelWidth, (off.size() + columns - 1) / columns * stepY + inset};

		for (int i = 0; i < off.size(); i++) {
			HudElement element = off.get(i);
			options.add(addRenderableWidget(Button.builder(element.name(), button -> addElement(element))
				.bounds(left + OPTIONS_PADDING + i % columns * stepX, top + OPTIONS_PADDING + i / columns * stepY, stepX - OPTION_GAP, OPTION_HEIGHT).build()));
		}
	}

	private void closeOptions() {
		if (options.contains(getFocused())) {
			setFocused(null);
		}

		options.forEach(this::removeWidget);
		options.clear();
	}

	/** 목록에서 고른 요소를 켜고 그것만 선택한다. 바닐라가 그리는 요소와 채팅은 제자리에, 나머지는 바로 끌 수 있게 화면 가운데에 놓는다. */
	private void addElement(HudElement element) {
		Map<HudElement, JsonObject> before = EditHistory.capture(List.of(element));
		element.setEnabled(true);

		if (!element.underlay()) {
			element.setPosition(minecraft, (width - element.width(minecraft)) / 2.0, (height - element.height(minecraft)) / 2.0, width, height);
		}

		selectOnly(element);
		history.push(before, null, ticks);
		ConfigManager.save();
		closeOptions();
	}

	/** 목록에서 고른 버튼은 누르는 동안 화면에서 빠지므로 초점을 받지 않는다 (바닐라는 누른 위젯에 초점을 준다). */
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
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		// 게임 화면 위에 놓일 위치를 그대로 볼 수 있도록 배경을 흐리거나 어둡게 하지 않는다.
		if (minecraft.level == null) {
			super.extractBackground(graphics, mouseX, mouseY, partialTick);
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		// 끌거나 크기를 바꾸거나 박스로 고르는 동안에는 버튼을 숨겨서 아래 요소가 보이게 한다.
		boolean busy = dragging != null || resizing != null || boxSelecting;
		// 버튼은 아래에서 요소 사이에 직접 그린다. 위젯을 그리는 Screen.extractRenderState 가 요소보다 먼저 그리지 않도록 그동안만 숨긴다.
		showButtons(false);
		options.forEach(option -> option.visible = false);
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		showButtons(!busy);
		options.forEach(option -> option.visible = true);
		selection.removeIf(element -> !element.isSwitchedOn());
		List<HudElement> elements = enabledElements();
		Canvas canvas = new Canvas(graphics);
		// 목록을 펼친 동안 마우스는 그 목록의 것이다.
		boolean pointing = !busy && options.isEmpty();
		// 안내, 요소, 버튼, 손잡이·이름표, 목록 순서로 그린다. 26.3 은 겹치는 것을 그린 차례대로 위에 쌓으므로 깊이를 따로 주지 않는다.
		renderHint(graphics);

		// 버튼 밖에 잡을 곳이 남는 요소는 버튼 아래에, 남지 않는 요소는 버튼 위에 그린다. 누를 때의 차례와 같다 (elementAt).
		for (HudElement element : elements) {
			if (!aboveButtons(element)) {
				renderElement(graphics, canvas, element, pointing && reachable(element, mouseX, mouseY));
			}
		}

		buttons.forEach(button -> button.extractRenderState(graphics, mouseX, mouseY, partialTick));

		for (HudElement element : elements) {
			if (aboveButtons(element)) {
				renderElement(graphics, canvas, element, pointing && reachable(element, mouseX, mouseY));
			}
		}

		// 손잡이는 다른 요소에 가리지 않게 요소를 모두 그린 뒤에 그린다.
		Handle hovered = pointing ? handleAt(mouseX, mouseY) : null;

		for (HudElement element : elements) {
			boolean pointed = pointing && (reachable(element, mouseX, mouseY) || hovered != null && hovered.element() == element);

			if (element == resizing || resizing == null && (selection.contains(element) || pointed)) {
				renderHandles(graphics, element, hovered);
			}
		}

		if (dragging != null) {
			if (guideX != NO_GUIDE) {
				int x = Math.min(guideX, width - 1);
				graphics.fill(x, 0, x + 1, height, CafeteriaScreen.ACCENT);
			}

			if (guideY != NO_GUIDE) {
				int y = Math.min(guideY, height - 1);
				graphics.fill(0, y, width, y + 1, CafeteriaScreen.ACCENT);
			}
		}

		if (boxSelecting) {
			int[] box = box();
			graphics.fill(box[0], box[1], box[2], box[3], BOX_FILL);
			graphics.outline(box[0], box[1], Math.max(1, box[2] - box[0]), Math.max(1, box[3] - box[1]), CafeteriaScreen.ACCENT);
		}

		// 크기를 바꾸는 동안에는 여러 개를 선택했더라도 잡은 요소의 크기를 보여 준다.
		if (!selection.isEmpty()) {
			renderInfo(graphics, resizing != null ? Set.of(resizing) : selection);
		}

		// 마우스 아래의 요소는 고르지 않아도 이름을 보여 준다. 겹쳐 있으면 누를 때 잡히는 것 하나만.
		HudElement under = hovered != null ? hovered.element() : pointing ? elementAt(mouseX, mouseY) : null;

		if (under != null && !selection.contains(under)) {
			renderInfo(graphics, Set.of(under));
		}

		if (!options.isEmpty()) {
			CafeteriaScreen.renderPanel(Canvas.of(graphics), optionsPanel[0], optionsPanel[1], optionsPanel[2], optionsPanel[3]);
			options.forEach(option -> option.extractRenderState(graphics, mouseX, mouseY, partialTick));
		}
	}

	/** 요소와 그 테두리 (선택: 강조색, 마우스를 올림: 흰색, 그 밖: 반투명 흰색). */
	private void renderElement(GuiGraphicsExtractor graphics, Canvas canvas, HudElement element, boolean pointed) {
		element.render(canvas, minecraft);
		int x = element.x(minecraft, width);
		int y = element.y(minecraft, height);

		if (element.isHidden()) {
			graphics.fill(x, y, x + element.width(minecraft), y + element.height(minecraft), HIDDEN_COVER);
		}

		int color = selection.contains(element) ? CafeteriaScreen.ACCENT : pointed ? 0xFFFFFFFF : 0x80FFFFFF;
		graphics.outline(x - 1, y - 1, element.width(minecraft) + 2, element.height(minecraft) + 2, color);
	}

	private void renderHandles(GuiGraphicsExtractor graphics, HudElement element, Handle hovered) {
		for (int[] corner : corners(element)) {
			int left = handleLeft(element, corner[0]);
			int top = handleTop(element, corner[1]);
			boolean active = element == resizing ? corner[0] == resizeDirectionX && corner[1] == resizeDirectionY
				: hovered != null && hovered.element() == element && hovered.directionX() == corner[0] && hovered.directionY() == corner[1];
			graphics.fill(left, top, left + HANDLE_SIZE, top + HANDLE_SIZE, 0xFF000000);
			graphics.fill(left + 1, top + 1, left + HANDLE_SIZE - 1, top + HANDLE_SIZE - 1, active ? CafeteriaScreen.ACCENT : 0xFFFFFFFF);
		}
	}

	private void renderHint(GuiGraphicsExtractor graphics) {
		List<Component> lines = hintLines();
		int hintWidth = 0;

		for (Component line : lines) {
			hintWidth = Math.max(hintWidth, font.width(line));
		}

		graphics.fill(width / 2 - hintWidth / 2 - 6, HINT_TOP, width / 2 + hintWidth / 2 + 6, HINT_TOP + 5 + lines.size() * 11, 0xA0000000);

		for (int i = 0; i < lines.size(); i++) {
			graphics.centeredText(font, lines.get(i), width / 2, HINT_TOP + 4 + i * 11, i == 0 ? 0xFFFFFFFF : 0xFFC0C0C0);
		}
	}

	/**
	 * 요소(여러 개면 전체를 감싸는 영역) 바로 위에 정보를 보여 준다. 자리가 없으면 아래에 보여 준다.
	 * 하나면 이름·좌표·크기(숨긴 요소면 숨김도), 여러 개면 선택한 개수.
	 */
	private void renderInfo(GuiGraphicsExtractor graphics, Collection<HudElement> shown) {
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
		int infoY = top - 13 >= 0 ? top - 13 : bottom + 2;
		graphics.fill(infoX, infoY, infoX + infoWidth, infoY + 11, 0xE0000000);
		graphics.text(font, info, infoX + 3, infoY + 2, CafeteriaScreen.ACCENT, false);
	}

	/** 켜져 있는 요소들. 아래에 그려지는 것부터. */
	private List<HudElement> enabledElements() {
		List<HudElement> elements = new ArrayList<>();

		// 넓은 요소를 먼저 넣어 아래에 깐다. 그 위에 놓인 요소가 가려지거나 클릭을 빼앗기지 않는다.
		// 맨 아래는 옮길 수 없는 채팅, 그 위가 타이틀·스코어보드·보스바, 그 위가 채팅 검색칸(켜져 있을 때), 맨 위가 나머지다.
		// 채팅 검색칸은 GUI 높이 240 안팎에서 기본 자리가 보스바 예시와 겹치는데, 옮기려고 찾는 쪽은 검색칸이라 보스바 위에 둔다.
		// 나머지(FPS 같은 작은 요소)보다는 아래에 둔다. 넓은 검색칸이 위에 있으면 그 밑에 들어간 작은 요소를 잡을 수 없지만, 반대면 둘 다 잡힌다.
		for (int layer = 0; layer < 3; layer++) {
			if (layer == 2 && Modules.CHAT_SEARCH_BAR.isSwitchedOn()) {
				elements.add(Modules.CHAT_SEARCH_BAR);
			}

			for (HudElement element : Modules.HUD) {
				if (element.isSwitchedOn() && layer(element) == layer) {
					elements.add(element);
				}
			}
		}

		return elements;
	}

	/** 편집 화면에서 요소가 놓이는 층 (0 이 맨 아래). */
	private static int layer(HudElement element) {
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

		if (onButton(mouseX, mouseY)) {
			return null;
		}

		for (int i = elements.size() - 1; i >= 0; i--) {
			if (contains(elements.get(i), mouseX, mouseY)) {
				return elements.get(i);
			}
		}

		return null;
	}

	/** 보이는 버튼 위인지 (끌거나 박스로 고르는 동안에는 버튼이 숨어서 아니다). */
	private boolean onButton(double mouseX, double mouseY) {
		return buttons.stream().anyMatch(button -> button.isMouseOver(mouseX, mouseY));
	}

	/** 그 자리에서 이 요소를 잡을 수 있는지: 요소 안이고, 요소를 덮은 버튼 위가 아니다. 마우스를 올렸을 때의 흰 테두리와 손잡이도 이것으로 정한다. */
	private boolean reachable(HudElement element, double mouseX, double mouseY) {
		return contains(element, mouseX, mouseY) && (aboveButtons(element) || !onButton(mouseX, mouseY));
	}

	/**
	 * 버튼 위에 그리고 버튼보다 먼저 잡는 요소인지: 보이는 버튼의 자리(모두를 감싸는 네모)와 겹치는데, 그 밖으로 잡을 곳
	 * (가로·세로 GRAB_SIZE 이상)이 남지 않는다. 그런 요소가 버튼 아래에 깔리면 다시 옮길 수 없다.
	 * 버튼 밖으로 잡을 곳이 남는 요소는 버튼 아래에 깔리고, 겹친 자리는 버튼이 먼저 눌린다.
	 */
	private boolean aboveButtons(HudElement element) {
		int boxLeft = Integer.MAX_VALUE;
		int boxTop = Integer.MAX_VALUE;
		int boxRight = Integer.MIN_VALUE;
		int boxBottom = Integer.MIN_VALUE;

		for (Button button : buttons) {
			if (button.visible) {
				boxLeft = Math.min(boxLeft, button.getX());
				boxTop = Math.min(boxTop, button.getY());
				boxRight = Math.max(boxRight, button.getRight());
				boxBottom = Math.max(boxBottom, button.getBottom());
			}
		}

		int left = element.x(minecraft, width);
		int top = element.y(minecraft, height);
		int right = left + element.width(minecraft);
		int bottom = top + element.height(minecraft);

		// 보이는 버튼이 없으면 네모가 뒤집혀 있어서 무엇과도 겹치지 않는다.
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
		return drawn != null || elementAt(mouseX, mouseY) != null || onButton(mouseX, mouseY) ? drawn : handleAt(mouseX, mouseY, HANDLE_MARGIN);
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
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		double mouseX = event.x();
		double mouseY = event.y();
		int button = event.button();
		// macOS 에서는 Cmd (1.21.4 의 Screen.hasControlDown 과 같다).
		boolean ctrl = event.hasControlDownWithQuirk();
		menuKeyArmed = false;

		if (!options.isEmpty()) {
			// 펼친 목록 밖을 누르면 목록만 닫는다. 그 자리의 버튼이나 요소까지 눌리지 않는다.
			if (mouseX >= optionsPanel[0] && mouseX < optionsPanel[0] + optionsPanel[2] && mouseY >= optionsPanel[1] && mouseY < optionsPanel[1] + optionsPanel[3]) {
				super.mouseClicked(event, doubleClick);
			} else {
				closeOptions();
			}

			return true;
		}

		// 손잡이와 요소를 버튼보다 먼저 잡는다. 다만 버튼 밖에 잡을 곳이 남는 요소는 버튼 아래에 깔려서 겹친 자리는 버튼이 먼저다 (elementAt).
		boolean onHud = (button == InputConstants.MOUSE_BUTTON_LEFT && handleAt(mouseX, mouseY) != null) || elementAt(mouseX, mouseY) != null;

		if (!onHud && super.mouseClicked(event, doubleClick)) {
			return true;
		}

		if (button == InputConstants.MOUSE_BUTTON_LEFT) {
			// 손잡이는 요소 가장자리에 걸쳐 있어서, 이동이나 박스 선택보다 먼저 확인한다.
			Handle handle = handleAt(mouseX, mouseY);

			if (handle != null) {
				startResize(handle, mouseX, mouseY);
				return true;
			}
		}

		HudElement element = elementAt(mouseX, mouseY);

		if (button == InputConstants.MOUSE_BUTTON_LEFT) {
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

		if (button == InputConstants.MOUSE_BUTTON_RIGHT && element != null) {
			selectOnly(element);
			minecraft.gui.setScreen(new ModuleSettingsScreen(this, element.settingsModule()));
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
	public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
		double mouseX = event.x();
		double mouseY = event.y();

		if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) {
			return super.mouseDragged(event, dragX, dragY);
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
			return super.mouseDragged(event, dragX, dragY);
		}

		double x = mouseX - grabOffsetX;
		double y = mouseY - grabOffsetY;
		guideX = NO_GUIDE;
		guideY = NO_GUIDE;

		// 26.3 의 끌기 이벤트는 누른 때의 조합 키를 싣고 있어서, 끄는 도중에 Shift 를 바꿔도 따라가도록 지금 상태를 직접 본다.
		if (minecraft.hasShiftDown()) {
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
	public boolean mouseReleased(MouseButtonEvent event) {
		boolean left = event.button() == InputConstants.MOUSE_BUTTON_LEFT;

		if (left && resizing != null) {
			resizing = null;
			history.push(beforeDrag, null, ticks);
			return true;
		}

		if (left && boxSelecting) {
			if (clickSelect != null && !boxMoved) {
				selectOnly(clickSelect);
			}

			boxSelecting = false;
			clickSelect = null;
			boxBase.clear();
			return true;
		}

		if (left && dragging != null) {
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

		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		menuKeyArmed = false;
		// 끄는 동안의 휠은 끌고 있는 요소의 크기를 바꾼다 (되돌리기에는 끌기와 한 단계다).
		HudElement hovered = dragging != null ? dragging : elementAt(mouseX, mouseY);

		if (hovered == null || scrollY == 0.0 || resizing != null || boxSelecting || !options.isEmpty()) {
			return false;
		}

		// 선택한 묶음 위에서 굴리면 묶음 전체의 크기를, 그 밖의 요소 위에서 굴리면 그 요소만 바꾼다.
		if (!selection.contains(hovered)) {
			selectOnly(hovered);
		}

		Map<HudElement, JsonObject> before = EditHistory.capture(selection);

		for (HudElement element : selection) {
			if (element.resizable()) {
				element.rescale(minecraft, element.scale.get() + Math.signum(scrollY) * 0.1, width, height);
			}
		}

		if (dragging == null) {
			history.push(before, List.of("scale", selection()), ticks);
		}

		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int keyCode = event.key();

		// 메뉴 키(오른쪽 Shift)는 맞춤과 10칸씩의 Shift 이기도 하므로, 누를 때가 아니라 다른 것을 하지 않고 뗄 때 닫는다 (keyReleased).
		if (CafeteriaClient.menuKey.matches(event)) {
			if (KeyState.closesMenu(this, new KeyPress(event))) {
				menuKeyArmed = dragging == null && resizing == null && !boxSelecting;
			}

			return true;
		}

		menuKeyArmed = false;

		if (!options.isEmpty()) {
			if (keyCode == InputConstants.KEY_ESCAPE) {
				closeOptions();
				return true;
			}

			// 펼친 목록에서는 방향키와 Tab 이 칸을 옮긴다.
			return super.keyPressed(event);
		}

		if (keyCode == InputConstants.KEY_H) {
			toggleHint();
			return true;
		}

		if (event.hasControlDownWithQuirk() && (keyCode == InputConstants.KEY_Z || keyCode == InputConstants.KEY_Y)) {
			if (dragging == null && resizing == null && !boxSelecting) {
				restored(keyCode == InputConstants.KEY_Y || event.hasShiftDown() ? history.redo() : history.undo());
			}

			return true;
		}

		if (event.isSelectAll()) {
			selection.clear();

			for (HudElement element : enabledElements()) {
				if (element.movable()) {
					selection.add(element);
				}
			}

			return true;
		}

		if (!selection.isEmpty() && dragging == null && resizing == null) {
			if (keyCode == InputConstants.KEY_R) {
				resetPositions();
				return true;
			}

			if (keyCode == InputConstants.KEY_DELETE) {
				removeSelected();
				return true;
			}

			int step = event.hasShiftDown() ? 10 : 1;
			int deltaX = keyCode == InputConstants.KEY_LEFT ? -step : keyCode == InputConstants.KEY_RIGHT ? step : 0;
			int deltaY = keyCode == InputConstants.KEY_UP ? -step : keyCode == InputConstants.KEY_DOWN ? step : 0;

			if (deltaX != 0 || deltaY != 0) {
				Map<HudElement, JsonObject> before = EditHistory.capture(selection);
				moveFrom(positions(), deltaX, deltaY);
				history.push(before, List.of("move", selection()), ticks);
				return true;
			}
		}

		return super.keyPressed(event);
	}

	@Override
	public boolean keyReleased(KeyEvent event) {
		if (menuKeyArmed && CafeteriaClient.menuKey.matches(event)) {
			onClose();
			return true;
		}

		return super.keyReleased(event);
	}

	@Override
	public void onClose() {
		ConfigManager.save();
		minecraft.gui.setScreen(parent);
	}

	/** Esc 메뉴에서 열었으면 그 메뉴처럼 싱글플레이 월드를 멈춰 둔다. 게임에서 메뉴 키로 열었으면 멈추지 않는다. */
	@Override
	public boolean isPauseScreen() {
		return parent != null && parent.isPauseScreen();
	}
}
