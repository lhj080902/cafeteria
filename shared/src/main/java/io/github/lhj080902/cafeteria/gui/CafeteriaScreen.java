package io.github.lhj080902.cafeteria.gui;

import io.github.lhj080902.cafeteria.KeyState;
import io.github.lhj080902.cafeteria.MasterSwitch;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.compat.BaseScreen;
import io.github.lhj080902.cafeteria.compat.Canvas;
import io.github.lhj080902.cafeteria.compat.Click;
import io.github.lhj080902.cafeteria.compat.Game;
import io.github.lhj080902.cafeteria.compat.KeyPress;
import io.github.lhj080902.cafeteria.compat.Keys;
import io.github.lhj080902.cafeteria.compat.Sounds;
import io.github.lhj080902.cafeteria.compat.Widgets;
import io.github.lhj080902.cafeteria.config.ConfigManager;
import io.github.lhj080902.cafeteria.hud.HudElement;
import io.github.lhj080902.cafeteria.module.Module;
import io.github.lhj080902.cafeteria.util.MathUtil;
import io.github.lhj080902.cafeteria.module.setting.Setting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 모듈 목록(설정) 화면. 오른쪽 Shift 로 여는 HUD 배치 화면의 [설정] 버튼으로 들어온다.
 * 제목 옆의 스위치는 전체 스위치(MasterSwitch)다. 카드의 스위치를 누르면 그 모듈을 켜고 끄고, 카드를 누르면 세부 설정으로 들어간다.
 * 위쪽 탭으로 묶음을 고르고, 아래쪽에는 실수로 누르지 않도록 확인을 거치는 "전체 위치 초기화"가 있다.
 * 오른쪽 위 검색칸에 글자를 넣으면 탭과 상관없이 이름·설명·설정 이름에 그 글자가 들어간 모듈만 보인다.
 * 움직임(Motion): 화면에 들어올 때 패널이 아래에서 올라오고, 카드 스위치의 손잡이가 미끄러지고, 탭 밑줄이 새 탭으로 옮겨 가고, 휠로 굴린 목록이 미끄러진다.
 */
public class CafeteriaScreen extends BaseScreen implements PanelStyled {
	private static final int MAX_PANEL_WIDTH = 600;
	private static final int MAX_PANEL_HEIGHT = 300;
	/** 제목 줄과 탭 줄을 합친 높이. 탭은 제목 아래 TAB_TOP 에서 TAB_HEIGHT 만큼. */
	private static final int HEADER = 48;
	private static final int TAB_TOP = 26;
	private static final int TAB_HEIGHT = 16;
	private static final int TAB_PADDING = 8;
	private static final int FOOTER = 30;
	private static final int PADDING = 8;
	private static final int CARD_HEIGHT = 35;
	private static final int GAP = 4;
	/** 휠 한 칸에 움직이는 거리: 카드 한 줄. */
	public static final int WHEEL_STEP = CARD_HEIGHT + GAP;
	/** 카드 폭이 이보다 좁아지지 않는 가장 많은 칸 수(3, 2, 1)로 늘어놓는다. */
	private static final int MIN_CARD_WIDTH = 160;
	/** 카드 이름과 그 뒤(켜짐·꺼짐 글자나 스위치) 사이의 틈. */
	private static final int STATE_GAP = 3;
	/** 패널이 이보다 좁으면 제목 대신 전체 스위치의 이름("Cafeteria")만 적는다 (검색칸과 겹치지 않게). */
	private static final int TITLE_MIN_WIDTH = 360;
	/** 화면에 들어올 때 패널이 이만큼 아래에서 올라온다. */
	private static final int OPEN_OFFSET = 6;
	private static final Component MASTER_LABEL = Component.translatable("cafeteria.screen.master");

	private static final int SECTION_TITLE = 13;
	private static final int SECTION_GAP = 8;

	/**
	 * 카드 하나의 배치와 글. top 은 목록 내용의 맨 위를 0으로 한 세로 위치. name 과 note(둘째 줄)는 폭에 맞춰 자른 글이고,
	 * tooltip 은 커서를 올렸을 때 나올 글이다 (다 보이면 null). stateShown 은 스위치 옆에 켜짐·꺼짐 글자를 적을 자리가 있는지,
	 * noKey 는 note 가 설명 대신 "키 없음"인지 (노랗게 적는다).
	 */
	private record Card(Module module, int column, int top, String name, boolean stateShown, String note, boolean noKey, Component tooltip) {
	}

	private record SectionTitle(Component title, int top) {
	}

	/** 위쪽 탭. "전체"는 기능·HUD 묶음 제목과 함께 모든 모듈을 보여 준다. */
	public enum Tab {
		ALL("all"),
		COMBAT("combat"),
		VISUAL("visual"),
		CHAT("chat"),
		HUD("hud"),
		MISC("misc");

		private final String id;

		Tab(String id) {
			this.id = id;
		}

		public Component title() {
			return Component.translatable("cafeteria.screen.tab." + id);
		}

		/** 이 탭에 들어가는 모듈 (전체는 null). 그 판에 없는 모듈(1.20.1 의 겉날개 스왑, Modules.ELYTRA_SWAP 이 null)은 빠진다. */
		public List<? extends Module> modules() {
			return switch (this) {
				case ALL -> null;
				case COMBAT -> Modules.present(Modules.FREELOOK, Modules.ZOOM, Modules.HITBOX, Modules.HEALTH_BAR, Modules.TAB_PING, Modules.KEEP_SPRINT, Modules.HOTBAR_CYCLE, Modules.ELYTRA_SWAP);
				case VISUAL -> List.of(Modules.FULLBRIGHT, Modules.LOW_FIRE, Modules.NO_FOG, Modules.MENU_BACKGROUND, Modules.NO_TUTORIAL, Modules.CONTAINER_PREVIEW, Modules.SCREENSHOT, Modules.RAIN);
				case CHAT -> List.of(Modules.CHAT_TIME, Modules.INFINITE_CHAT, Modules.CHAT_COPY, Modules.CHAT_SEARCH, Modules.MENTION, Modules.CHAT_ANIMATION, Modules.KOREAN_CHAT, Modules.MACRO);
				case HUD -> Modules.HUD;
				case MISC -> Modules.present(Modules.FASTPACK, Modules.CHUNK_MEMORY, Modules.ITEM_MODELS, Modules.ITEM_LOOKS, Modules.BACKGROUND_SAVER, Modules.SERVER_LIST);
			};
		}
	}

	/** 마지막으로 보던 탭과 스크롤. 게임이 켜져 있는 동안 기억한다 (배치 화면과 오가며 맞출 때 자리를 잃지 않게). */
	private static Tab lastTab = Tab.ALL;
	private static double lastScroll;

	private final Screen parent;
	private final List<Card> cards = new ArrayList<>();
	private final List<SectionTitle> sectionTitles = new ArrayList<>();
	private int contentHeight;
	private int panelX;
	/** 패널의 위 끝. 화면에 들어온 직후에는 제자리(restY)보다 아래이고, 그리기 전에 animate 가 위젯과 함께 옮긴다. */
	private int panelY;
	private int restY;
	private int panelWidth;
	private int panelHeight;
	private int columns;
	private int cardWidth;
	/** 스크롤의 목표 (휠·막대가 정한 값, 다음에 열 때 기억하는 값). */
	private double scroll = lastScroll;
	/** 그리고 누르는 스크롤. 휠로 굴리면 scrollFrom 에서 scroll 로 SCROLL 동안 미끄러지고, 그 밖에는 scroll 과 같다. */
	private double shownScroll = lastScroll;
	private double scrollFrom = lastScroll;
	private long scrolledAt = Motion.NEVER;
	private final ScrollBar scrollBar = new ScrollBar();
	/** 지난 프레임에 그린 카드 수 (게임 테스트용). */
	private int renderedCards;
	private Tab tab = lastTab;
	/** 검색어 (비어 있으면 탭대로). 다시 열어도 남지 않는다. */
	private String query = "";
	private EditBox search;
	private SwitchButton masterSwitch;
	/** 화면에 들어왔다 (added). 그 뒤 처음 init 에서 패널이 올라오기 시작한다. */
	private boolean opening;
	private long openedAt = Motion.NEVER;
	/** 탭 밑줄이 옮겨 가기 시작한 자리(왼쪽 X, 폭)와 시각. */
	private int underlineFromX;
	private int underlineFromWidth;
	private long tabChangedAt = Motion.NEVER;
	/** 카드의 스위치를 누른 시각 (모듈마다). 누를 때만 바뀐다. */
	private final Map<Module, Long> switchedAt = new HashMap<>();
	/** 지난번 init 의 화면 크기. 창 크기나 GUI 배율이 바뀌어 init 이 다시 불리면 남은 움직임을 버린다. */
	private int laidOutWidth = -1;
	private int laidOutHeight = -1;

	public CafeteriaScreen(Screen parent) {
		super(Component.translatable("cafeteria.screen.title"));
		this.parent = parent;
	}

	/** 화면에 들어올 때마다(세부 화면이나 확인 화면에서 돌아올 때도) 패널이 올라온다. 탭을 바꾸거나 창 크기가 바뀌어 init 이 다시 불릴 때는 아니다. */
	@Override
	public void added() {
		super.added();
		opening = true;
	}

	@Override
	protected void init() {
		// 양옆에 게임 화면이 조금은 보이게 남긴다 (깨끗한 메뉴 배경 검사도 왼쪽 가장자리를 본다).
		panelWidth = Math.min(MAX_PANEL_WIDTH, width - 48);
		// 카드 폭이 MIN_CARD_WIDTH 이상인 가장 많은 칸 (그래도 모자라면 한 칸).
		columns = cardWidth(3) >= MIN_CARD_WIDTH ? 3 : cardWidth(2) >= MIN_CARD_WIDTH ? 2 : 1;
		cardWidth = cardWidth(columns);
		layout();
		// 높이는 내용과 상관없이 정한다. 탭을 바꾸거나 검색해도 [완료] 가 제자리에 있다.
		panelHeight = Math.min(height - 12, MAX_PANEL_HEIGHT);
		panelX = (width - panelWidth) / 2;
		restY = (height - panelHeight) / 2;
		// 위젯은 제자리에 만들고, 올라오는 중이면 animate 가 함께 내린다.
		panelY = restY;
		// 검색칸: 제목 줄 오른쪽. 글자를 칠 때마다 목록만 다시 늘어놓는다 (검색칸이 다시 만들어지지 않게).
		int searchWidth = Math.min(160, panelWidth / 2 - PADDING);
		search = new EditBox(font, panelX + panelWidth - PADDING - searchWidth, panelY + 7, searchWidth, 16, Component.translatable("cafeteria.screen.search"));
		search.setHint(Component.translatable("cafeteria.screen.search").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
		search.setTooltip(Tooltip.create(Component.translatable("cafeteria.screen.hint")));
		search.setValue(query);
		search.setResponder(value -> {
			query = value;
			layout();
			// 검색 결과는 맨 위부터, 검색을 지우면 찾기 전에 보던 자리로.
			scrollTo(value.isBlank() ? lastScroll : 0);
		});
		addRenderableWidget(search);
		// 전체 스위치: 제목(좁은 패널에서는 "Cafeteria") 오른쪽. 켜짐·꺼짐 글자가 제목과 같은 줄에 오게 둔다.
		masterSwitch = addRenderableWidget(new SwitchButton(panelX + PADDING + font.width(titleShown() ? title : MASTER_LABEL) + 8, panelY + 6, MASTER_LABEL, MasterSwitch.isOn(), on -> {
			MasterSwitch.set(on);
			ConfigManager.save();
		}));
		masterSwitch.setTooltip(Tooltip.create(Component.translatable("cafeteria.screen.master.desc")));
		int buttonY = panelY + panelHeight - FOOTER + 5;
		addRenderableWidget(Button.builder(Component.translatable("cafeteria.screen.reset_all"), button -> confirmResetAll())
			.bounds(panelX + PADDING, buttonY, 120, 20).build());
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose())
			.bounds(panelX + panelWidth - PADDING - 80, buttonY, 80, 20).build());
		scrollTo(scroll);

		if (width != laidOutWidth || height != laidOutHeight) {
			// 창 크기나 GUI 배율이 바뀌었다: 남은 움직임 없이 새 자리에 바로 그린다 (스크롤은 위 scrollTo 가 이미 멈췄다).
			openedAt = Motion.NEVER;
			tabChangedAt = Motion.NEVER;
			switchedAt.clear();
		}

		if (opening) {
			opening = false;
			openedAt = Motion.now();
		}

		laidOutWidth = width;
		laidOutHeight = height;
		animate();
	}

	/**
	 * 이번 프레임의 자리: 올라오는 패널의 높이(위젯도 같은 만큼 옮겨서 누르는 자리가 그림과 같다)와 미끄러지는 스크롤.
	 * 그리기 전(drawBackground 의 맨 앞, 모든 판에서 위젯과 목록보다 먼저 불린다)과 init 의 끝에서 부른다.
	 */
	private void animate() {
		int y = restY + Motion.lerp(OPEN_OFFSET, 0, Motion.progress(openedAt, Motion.OPEN));

		if (y != panelY) {
			int shift = y - panelY;
			panelY = y;
			List<? extends GuiEventListener> children = children();

			for (int i = 0; i < children.size(); i++) {
				if (children.get(i) instanceof AbstractWidget widget) {
					widget.setY(widget.getY() + shift);
				}
			}
		}

		updateShownScroll();

		// 전체 스위치는 화면 밖에서 바뀔 수도 있다 (예전 글자 버튼처럼 누를 때 지금 값을 뒤집게 맞춰 둔다).
		if (masterSwitch.on() != MasterSwitch.isOn()) {
			masterSwitch.set(MasterSwitch.isOn());
		}
	}

	/** 바닐라는 키보드를 쓰던 사람의 초점을 첫 위젯에 둔다(1.20.1 은 두지 않는다). 여기서는 검색칸이라, 초점이 있으면 메뉴 키로 닫히지 않는다 (KeyState#closesMenu). */
	@Override
	protected boolean focusesFirstWidget() {
		return false;
	}

	private int cardWidth(int columns) {
		return (panelWidth - PADDING * 2 - GAP * (columns - 1)) / columns;
	}

	/** 목록을 그 자리로 바로 옮긴다 (양 끝을 넘지 않는다. 미끄러지던 것도 멈춘다). 검색 중이 아니면 다음에 열 때를 위해 기억한다. */
	private void scrollTo(double value) {
		scroll = MathUtil.clamp(value, 0.0, maxScroll());
		scrollFrom = scroll;
		shownScroll = scroll;
		scrolledAt = Motion.NEVER;

		if (query.isBlank()) {
			lastScroll = scroll;
		}
	}

	/** 휠: 목표는 바로 바뀌고(다음 칸은 새 목표에서 센다), 그림은 지금 보이는 자리에서 새 목표로 SCROLL 동안 미끄러진다. */
	private void slideTo(double value) {
		double from = shownScroll;
		scrollTo(value);
		scrollFrom = from;
		scrolledAt = Motion.now();
		updateShownScroll();
	}

	/** 보이는 스크롤: 미끄러지는 동안은 scrollFrom 과 목표 사이, 끝나면(움직임을 껐으면 바로) 목표 그대로. */
	private void updateShownScroll() {
		float t = Motion.progress(scrolledAt, Motion.SCROLL);
		shownScroll = t >= 1 ? scroll : scrollFrom + (scroll - scrollFrom) * t;
	}

	/** 기억해 둔 탭과 스크롤을 버린다 (게임 테스트용). */
	public static void forgetPlace() {
		lastTab = Tab.ALL;
		lastScroll = 0;
	}

	private boolean titleShown() {
		return panelWidth >= TITLE_MIN_WIDTH;
	}

	/** 전체 스위치 (게임 테스트용). */
	public SwitchButton masterSwitch() {
		return masterSwitch;
	}

	/** 전체 스위치 버튼의 가운데 화면 좌표 (게임 테스트용). */
	public int[] masterSwitchCenter() {
		return new int[] {masterSwitch.getX() + masterSwitch.getWidth() / 2, masterSwitch.getY() + masterSwitch.getHeight() / 2};
	}

	/** 모든 HUD 위치를 기본으로 되돌릴지 한 번 더 묻는다. 크기는 그대로 둔다. */
	private void confirmResetAll() {
		Game.setScreen(new PanelConfirmScreen(confirmed -> {
			if (confirmed) {
				Modules.HUD.forEach(HudElement::resetPosition);
				// 채팅 검색칸도 배치 화면에서 옮기므로 함께 되돌린다.
				Modules.CHAT_SEARCH_BAR.resetPosition();
				ConfigManager.save();
			}

			Game.setScreen(this);
		}, Component.translatable("cafeteria.screen.reset_all.title"), Component.translatable("cafeteria.screen.reset_all.message"),
			Component.translatable("cafeteria.screen.reset_all.confirm")));
	}

	/**
	 * 묶음 제목과 카드의 세로 위치를 계산한다.
	 * "전체" 탭의 카드 순서는 Modules.ALL 과 같고, 다른 탭은 그 탭의 모듈만 제목 없이 늘어놓는다.
	 */
	private void layout() {
		cards.clear();
		sectionTitles.clear();

		if (!query.isBlank()) {
			List<Module> found = new ArrayList<>();

			for (Module module : Modules.ALL) {
				if (matches(module, query)) {
					found.add(module);
				}
			}

			contentHeight = found.isEmpty() ? SECTION_TITLE : addSection(null, found, 0);
			return;
		}

		List<? extends Module> modules = tab.modules();

		if (modules == null) {
			int bottom = addSection(Component.translatable("cafeteria.screen.section.features"), Modules.FEATURES, 0);
			contentHeight = addSection(Component.translatable("cafeteria.screen.section.hud"), Modules.HUD, bottom + SECTION_GAP);
		} else {
			contentHeight = addSection(null, modules, 0);
		}
	}

	/** 제목(null 이면 없음)과 카드들을 top 부터 놓고, 마지막 카드의 아래 위치를 돌려준다. */
	private int addSection(Component title, List<? extends Module> modules, int top) {
		int cardsTop = top;

		if (title != null) {
			sectionTitles.add(new SectionTitle(title, top));
			cardsTop += SECTION_TITLE;
		}

		for (int i = 0; i < modules.size(); i++) {
			cards.add(card(modules.get(i), i % columns, cardsTop + i / columns * (CARD_HEIGHT + GAP)));
		}

		int rows = (modules.size() + columns - 1) / columns;
		return cardsTop + rows * (CARD_HEIGHT + GAP) - GAP;
	}

	/** 카드에 적을 글을 폭에 맞춰 만든다. 이름이 먼저라서, 이름과 켜짐·꺼짐 글자가 함께 들어가지 않으면 글자를 뺀다. */
	private Card card(Module module, int column, int top) {
		String fullName = module.name().getString();
		String description = module.description().getString();
		int nameWidth = cardWidth - 16 - SwitchButton.TRACK_WIDTH - STATE_GAP;
		int stateWidth = Math.max(font.width(SwitchButton.stateText(true)), font.width(SwitchButton.stateText(false)));
		String name = ellipsize(font, fullName, nameWidth);
		// 켜짐·꺼짐 글자는 스위치 바탕의 TEXT_GAP 왼쪽에 붙고, 이름과는 STATE_GAP 만큼 떨어진다.
		boolean stateShown = font.width(fullName) <= nameWidth - stateWidth - SwitchButton.TEXT_GAP;

		if (module.isLocked()) {
			// 설명 자리에 잠긴 까닭을 적고, 어떻게 풀 수 있는지는 툴팁으로 알려 준다.
			return new Card(module, column, top, name, stateShown, ellipsize(font, Component.translatable(module.lockedReason()).getString(), cardWidth - 16), false, Component.translatable(module.lockedReason() + ".desc"));
		}

		Setting<?> matched = matchedSetting(module, query);
		boolean noKey = matched == null && module.needsKey() && module.isSwitchedOn() && module.keyMapping().isUnbound();
		String text = matched != null ? Component.translatable("cafeteria.screen.matched_setting", matched.label()).getString()
			: noKey ? Component.translatable("cafeteria.macro.no_key").getString() : description;
		String note = ellipsize(font, text, cardWidth - 16 - (hasDetails(module) ? font.width(Component.translatable("cafeteria.screen.settings")) + 6 : 0));
		Component tooltip = null;

		if (!name.equals(fullName)) {
			tooltip = Component.literal(fullName + "\n" + description);
		} else if (!note.equals(description)) {
			tooltip = module.description();
		}

		return new Card(module, column, top, name, stateShown, note, noKey, tooltip);
	}

	/** 검색: 모듈 이름, 설명, 설정 이름 중 하나에 검색어가 들어가면 (대소문자 무시, 띄어쓰기 무시). */
	public static boolean matches(Module module, String query) {
		return matchesModule(module, normalize(query)) || matchedSetting(module, query) != null;
	}

	/** 이름이나 설명에는 없고 설정 이름에만 검색어가 있으면 그 설정, 아니면 null. */
	public static Setting<?> matchedSetting(Module module, String query) {
		String needle = normalize(query);

		if (matchesModule(module, needle)) {
			return null;
		}

		for (Setting<?> setting : module.settings()) {
			if (normalize(setting.label().getString()).contains(needle)) {
				return setting;
			}
		}

		return null;
	}

	private static boolean matchesModule(Module module, String needle) {
		return normalize(module.name().getString()).contains(needle) || normalize(module.description().getString()).contains(needle) || module.id().contains(needle);
	}

	private static String normalize(String text) {
		return text.toLowerCase(java.util.Locale.ROOT).replace(" ", "");
	}

	/** 검색어를 넣는다 (게임 테스트용, 검색칸에 친 것과 같다). */
	public void setQuery(String value) {
		search.setValue(value);
	}

	/** 지금 고른 탭. */
	public Tab tab() {
		return tab;
	}

	/** 탭을 바꾸고 목록을 맨 위로 올린다. 밑줄은 지금 보이는 자리에서 새 탭으로 TAB 동안 옮겨 간다 (검색 중이라 밑줄이 없었으면 바로 새 탭 아래). */
	public void selectTab(Tab tab) {
		if (query.isBlank()) {
			int[] from = tabBounds(this.tab.ordinal());
			float t = Motion.progress(tabChangedAt, Motion.TAB);
			int left = Motion.lerp(underlineFromX, from[0], t);
			underlineFromWidth = Motion.lerp(underlineFromX + underlineFromWidth, from[0] + from[1], t) - left;
			underlineFromX = left;
			tabChangedAt = Motion.now();
		} else {
			tabChangedAt = Motion.NEVER;
		}

		// 탭을 누르면 검색은 지운다 (검색 중에는 탭과 상관없이 결과만 보이므로).
		this.query = "";
		this.tab = tab;
		lastTab = tab;
		scroll = 0;
		rebuildWidgets();
	}

	/** 카드 목록이 보이는 영역의 위·아래 화면 좌표. */
	public int listTop() {
		return panelY + HEADER;
	}

	/** index 번째 탭의 왼쪽 X 와 폭. */
	private int[] tabBounds(int index) {
		int x = panelX + PADDING;

		for (int i = 0; i < index; i++) {
			x += font.width(Tab.values()[i].title()) + TAB_PADDING * 2 + 2;
		}

		return new int[] {x, font.width(Tab.values()[index].title()) + TAB_PADDING * 2};
	}

	/** index 번째 탭의 가운데 화면 좌표 (게임 테스트용). */
	public int[] tabCenter(int index) {
		int[] bounds = tabBounds(index);
		return new int[] {bounds[0] + bounds[1] / 2, panelY + TAB_TOP + TAB_HEIGHT / 2};
	}

	/** 지금 탭에 보이는 카드 수. */
	public int cardCount() {
		return cards.size();
	}

	/** index 번째 카드의 모듈. */
	public Module cardModule(int index) {
		return cards.get(index).module();
	}

	/** 카드에 보이는 이름 (게임 테스트용). */
	public String cardName(int index) {
		return cards.get(index).name();
	}

	/** 카드의 둘째 줄에 보이는 글 (게임 테스트용). */
	public String cardNote(int index) {
		return cards.get(index).note();
	}

	/** 카드에 커서를 올리면 나오는 글. 카드에 다 보이면 null (게임 테스트용). */
	public Component cardTooltip(int index) {
		return cards.get(index).tooltip();
	}

	public int cardWidth() {
		return cardWidth;
	}

	/** 카드를 몇 칸으로 늘어놓았는지 (게임 테스트용). */
	public int columns() {
		return columns;
	}

	/** 스크롤의 목표 (휠로 굴려 미끄러지는 중에도 다 간 값). */
	public double scroll() {
		return scroll;
	}

	public int renderedCards() {
		return renderedCards;
	}

	public int listBottom() {
		return panelY + panelHeight - FOOTER;
	}

	private double maxScroll() {
		return Math.max(0, contentHeight + PADDING * 2 - (listBottom() - listTop()));
	}

	/** 목록 내용 기준 세로 위치를 화면 좌표로 바꾼다 (보이는 스크롤로. 누르는 자리도 그림과 같다). */
	private int contentY(int top) {
		return listTop() + PADDING + top - (int) Math.round(shownScroll);
	}

	public int cardX(int index) {
		return panelX + PADDING + cards.get(index).column() * (cardWidth + GAP);
	}

	public int cardY(int index) {
		return contentY(cards.get(index).top());
	}

	/** 모든 판에서 위젯과 목록보다 먼저 불린다: 이번 프레임의 자리를 여기서 정한다 (animate). */
	@Override
	protected void drawBackground(Canvas canvas, int mouseX, int mouseY, float partial) {
		animate();
		super.drawBackground(canvas, mouseX, mouseY, partial);
		renderPanel(canvas, panelX, panelY, panelWidth, panelHeight);
	}

	/** Cafeteria 화면들이 함께 쓰는 짙은 바탕과 위쪽 강조선. */
	public static void renderPanel(Canvas canvas, int x, int y, int width, int height) {
		canvas.fill(x, y, x + width, y + height, Palette.PANEL);
		canvas.fill(x, y, x + width, y + 2, Palette.ACCENT);
	}

	@Override
	protected void draw(Canvas canvas, int mouseX, int mouseY, float partial) {
		super.draw(canvas, mouseX, mouseY, partial);
		// 넓은 패널에는 제목, 제목을 뺀 좁은 패널에는 전체 스위치의 이름을 스위치 왼쪽에 적는다.
		canvas.text(font, titleShown() ? title : MASTER_LABEL, panelX + PADDING, panelY + 12, 0xFFFFFFFF);
		renderTabs(canvas, mouseX, mouseY);

		if (!query.isBlank() && cards.isEmpty()) {
			canvas.centeredText(font, Component.translatable("cafeteria.screen.search_empty"), panelX + panelWidth / 2, listTop() + PADDING + 4, Palette.OFF_TEXT);
		}
		canvas.clip(panelX, listTop(), panelX + panelWidth, listBottom());
		boolean mouseInList = mouseY >= listTop() && mouseY < listBottom();

		for (SectionTitle section : sectionTitles) {
			canvas.text(font, section.title(), panelX + PADDING + 2, contentY(section.top()) + 2, Palette.ACCENT, false);
		}

		renderedCards = 0;

		for (int i = 0; i < cards.size(); i++) {
			int x = cardX(i);
			int y = cardY(i);

			// 목록 밖으로 나간 카드는 잘려서 보이지 않으므로 그리지 않는다.
			if (y + CARD_HEIGHT <= listTop() || y >= listBottom()) {
				continue;
			}

			renderedCards++;
			boolean hovered = mouseInList && mouseX >= x && mouseX < x + cardWidth && mouseY >= y && mouseY < y + CARD_HEIGHT;
			Card card = cards.get(i);
			renderCard(canvas, card, x, y, hovered);

			if (hovered && card.tooltip() != null) {
				tooltip(canvas, font.split(card.tooltip(), 200), mouseX, mouseY);
			}
		}

		canvas.endClip();
		bar().render(canvas, shownScroll);
	}

	/**
	 * 제목 아래의 탭 줄. 고른 탭은 강조색 밑줄과 흰 글자, 마우스를 올린 탭은 밝은 바탕. 검색 중에는 결과가 탭과 상관없으므로 강조하지 않는다.
	 * 탭을 바꾸면 글자와 바탕은 바로 바뀌고 밑줄만 앞 탭의 자리·폭에서 TAB 동안 옮겨 간다.
	 */
	private void renderTabs(Canvas canvas, int mouseX, int mouseY) {
		int y = panelY + TAB_TOP;
		canvas.fill(panelX + PADDING, y + TAB_HEIGHT, panelX + panelWidth - PADDING, y + TAB_HEIGHT + 1, 0xFF333333);
		int selectedX = 0;
		int selectedWidth = 0;

		for (int i = 0; i < Tab.values().length; i++) {
			Tab each = Tab.values()[i];
			int[] bounds = tabBounds(i);
			boolean selected = each == tab && query.isBlank();
			boolean hovered = mouseX >= bounds[0] && mouseX < bounds[0] + bounds[1] && mouseY >= y && mouseY < y + TAB_HEIGHT;

			if (selected || hovered) {
				canvas.fill(bounds[0], y, bounds[0] + bounds[1], y + TAB_HEIGHT, selected ? Palette.CARD : 0xFF222222);
			}

			if (selected) {
				selectedX = bounds[0];
				selectedWidth = bounds[1];
			}

			canvas.text(font, each.title(), bounds[0] + TAB_PADDING, y + 4, selected ? 0xFFFFFFFF : hovered ? 0xFFCCCCCC : Palette.OFF_TEXT, false);
		}

		if (selectedWidth > 0) {
			float t = Motion.progress(tabChangedAt, Motion.TAB);
			int left = Motion.lerp(underlineFromX, selectedX, t);
			int right = Motion.lerp(underlineFromX + underlineFromWidth, selectedX + selectedWidth, t);
			canvas.fill(left, y + TAB_HEIGHT - 1, right, y + TAB_HEIGHT + 1, Palette.ACCENT);
		}
	}

	private ScrollBar bar() {
		return scrollBar.place(panelX + panelWidth, listTop() + 2, listBottom() - 2, listBottom() - listTop() - 4, maxScroll());
	}

	/** 스크롤 막대 {x, y, 폭, 높이} (게임 테스트용). 목록이 화면보다 길 때만 뜻이 있다. */
	public int[] scrollBar() {
		return bar().thumb(shownScroll);
	}

	private void renderCard(Canvas canvas, Card card, int x, int y, boolean hovered) {
		Module module = card.module();
		canvas.fill(x, y, x + cardWidth, y + CARD_HEIGHT, hovered ? Palette.CARD_HOVER : Palette.CARD);
		boolean locked = module.isLocked();
		// 잠긴 모듈은 저장된 켜짐 값과 상관없이 꺼진 모양으로 그린다.
		boolean on = module.isSwitchedOn() && !locked;

		if (on) {
			canvas.fill(x, y, x + 2, y + CARD_HEIGHT, Palette.ACCENT);
		}

		canvas.text(font, card.name(), x + 8, y + 7, locked ? Palette.OFF_TEXT : 0xFFFFFFFF);
		canvas.text(font, card.note(), x + 8, y + 22, card.noKey() ? 0xFFFFFF55 : Palette.DIM_TEXT, false);

		if (!locked && hasDetails(module)) {
			Component settingsHint = Component.translatable("cafeteria.screen.settings");
			canvas.text(font, settingsHint, x + cardWidth - 8 - font.width(settingsHint), y + 22, hovered ? Palette.ACCENT : Palette.DIM_TEXT, false);
		}

		// 스위치는 전체 스위치와 같은 그림이다. 누른 카드는 손잡이가 SWITCH 동안 미끄러진다.
		Long pressed = switchedAt.get(module);
		float t = pressed == null ? 1 : Motion.progress(pressed, Motion.SWITCH);
		int right = switchX(x) + SwitchButton.TRACK_WIDTH;

		if (card.stateShown()) {
			SwitchButton.draw(canvas, font, right, y + 6, on, t);
		} else {
			SwitchButton.drawTrack(canvas, right, y + 6, on, t);
		}

		// 전체 스위치가 꺼져 있으면 카드를 흐리게 덮는다. 켜짐·꺼짐은 저장된 값 그대로 보인다.
		if (!MasterSwitch.isOn()) {
			canvas.fill(x, y, x + cardWidth, y + CARD_HEIGHT, 0x80141414);
		}
	}

	/** 폭을 넘는 글자는 잘라 내고 끝에 말줄임표를 붙인다. */
	static String ellipsize(Font font, String text, int maxWidth) {
		if (font.width(text) <= maxWidth) {
			return text;
		}

		return font.plainSubstrByWidth(text, maxWidth - font.width("…")) + "…";
	}

	private int switchX(int cardX) {
		return cardX + cardWidth - 8 - SwitchButton.TRACK_WIDTH;
	}

	/** index 번째 카드에 있는 켜기/끄기 스위치의 가운데 X 좌표. */
	public int switchCenterX(int index) {
		return switchX(cardX(index)) + SwitchButton.TRACK_WIDTH / 2;
	}

	/** 카드, 탭, 빈 곳은 위젯이 아니다. 누르면 검색칸의 초점을 푼다 (PanelScreen 과 같다). */
	@Override
	protected boolean mouseDown(Click click) {
		double mouseX = click.x();
		double mouseY = click.y();

		if (getChildAt(mouseX, mouseY).isEmpty()) {
			setFocused(null);
		}

		if (super.mouseDown(click)) {
			return true;
		}

		if (click.isLeft() && mouseY >= panelY + TAB_TOP && mouseY < panelY + TAB_TOP + TAB_HEIGHT) {
			for (int i = 0; i < Tab.values().length; i++) {
				int[] bounds = tabBounds(i);

				if (mouseX >= bounds[0] && mouseX < bounds[0] + bounds[1]) {
					minecraft.getSoundManager().play(Sounds.buttonClick());
					selectTab(Tab.values()[i]);
					return true;
				}
			}
		}

		if ((!click.isLeft() && !click.isRight()) || mouseY < listTop() || mouseY >= listBottom()) {
			return false;
		}

		if (click.isLeft() && bar().press(mouseX, mouseY, shownScroll)) {
			scrollTo(scrollBar.scrollAt(mouseY));
			return true;
		}

		for (int i = 0; i < cards.size(); i++) {
			int x = cardX(i);
			int y = cardY(i);

			if (mouseX < x || mouseX >= x + cardWidth || mouseY < y || mouseY >= y + CARD_HEIGHT) {
				continue;
			}

			Module module = cards.get(i).module();

			// 잠긴 모듈은 켜고 끌 수도, 설정을 열 수도 없다.
			if (module.isLocked()) {
				return true;
			}

			// 스위치와 그 옆의 켜짐·꺼짐 글자(카드 오른쪽 위)를 왼쪽 클릭하면 켜고 끄기, 그 밖의 곳이나 오른쪽 클릭은 세부 설정.
			int stateWidth = cards.get(i).stateShown() ? font.width(SwitchButton.stateText(module.isSwitchedOn())) + SwitchButton.TEXT_GAP : 0;

			if (click.isLeft() && mouseX >= switchX(x) - stateWidth - 4 && mouseY < y + 6 + SwitchButton.TRACK_HEIGHT + 4) {
				minecraft.getSoundManager().play(Sounds.buttonClick());
				module.toggle();
				ConfigManager.save();
				// 켜져 있을 때만 적는 글("키 없음")이 있다.
				layout();
				switchedAt.put(module, Motion.now());
			} else if (hasDetails(module)) {
				minecraft.getSoundManager().play(Sounds.buttonClick());
				Game.setScreen(new ModuleSettingsScreen(this, module));
			}

			return true;
		}

		return false;
	}

	/** 세부 설정 화면이 있는 모듈인지 (설정, 동작 버튼, 키 버튼 중 하나라도 있으면). */
	private static boolean hasDetails(Module module) {
		return !module.settings().isEmpty() || !module.actions().isEmpty() || module.keyMapping() != null;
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

	@Override
	protected boolean wheel(double mouseX, double mouseY, double amount) {
		slideTo(scroll - amount * WHEEL_STEP);
		return true;
	}

	@Override
	protected boolean keyDown(KeyPress key) {
		// 메뉴를 연 키를 다시 누르면 배치 화면까지 모두 닫는다.
		if (KeyState.closesMenu(this, key)) {
			ConfigManager.save();
			Game.setScreen(null);
			return true;
		}

		// Ctrl+F: 검색칸으로 간다. 이미 친 글자는 골라 둬서 바로 새로 칠 수 있다.
		if (key.is(Keys.F) && key.control()) {
			setFocused(search);
			Widgets.moveCursorToEnd(search);
			search.setHighlightPos(0);
			return true;
		}

		return super.keyDown(key);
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
