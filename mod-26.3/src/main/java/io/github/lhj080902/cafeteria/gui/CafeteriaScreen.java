package io.github.lhj080902.cafeteria.gui;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.config.ConfigManager;
import io.github.lhj080902.cafeteria.hud.HudElement;
import io.github.lhj080902.cafeteria.module.Module;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

/**
 * 모듈 목록(설정) 화면. 오른쪽 Shift 로 여는 HUD 배치 화면의 [설정] 버튼으로 들어온다.
 * 스위치를 누르면 켜고 끄고, 카드를 누르면 세부 설정으로 들어간다. 위쪽 탭으로 묶음을 고르고,
 * 아래쪽에는 실수로 누르지 않도록 확인을 거치는 "전체 위치 초기화"가 있다.
 * 오른쪽 위 검색칸에 글자를 넣으면 탭과 상관없이 이름·설명·설정 이름에 그 글자가 들어간 모듈만 보인다.
 */
public class CafeteriaScreen extends Screen {
	public static final int ACCENT = 0xFFF2A65A;

	private static final int MAX_PANEL_WIDTH = 520;
	/** 제목 줄과 탭 줄을 합친 높이. 탭은 제목 아래 TAB_TOP 에서 TAB_HEIGHT 만큼. */
	private static final int HEADER = 48;
	private static final int TAB_TOP = 26;
	private static final int TAB_HEIGHT = 16;
	private static final int TAB_PADDING = 8;
	private static final int FOOTER = 30;
	private static final int PADDING = 8;
	private static final int CARD_HEIGHT = 35;
	private static final int GAP = 4;
	private static final int COLUMNS = 3;
	private static final int SWITCH_WIDTH = 24;
	private static final int SWITCH_HEIGHT = 12;

	private static final int SECTION_TITLE = 13;
	private static final int SECTION_GAP = 8;

	/** 카드 하나의 배치. top 은 목록 내용의 맨 위를 0으로 한 세로 위치. */
	private record Card(Module module, int column, int top) {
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

		/** 이 탭에 들어가는 모듈 (전체는 null). */
		public List<? extends Module> modules() {
			return switch (this) {
				case ALL -> null;
				case COMBAT -> List.of(Modules.FREELOOK, Modules.ZOOM, Modules.HITBOX, Modules.HEALTH_BAR, Modules.TAB_PING, Modules.KEEP_SPRINT, Modules.HOTBAR_CYCLE, Modules.ELYTRA_SWAP);
				case VISUAL -> List.of(Modules.FULLBRIGHT, Modules.LOW_FIRE, Modules.NO_FOG, Modules.MENU_BACKGROUND, Modules.NO_TUTORIAL, Modules.CONTAINER_PREVIEW, Modules.SCREENSHOT, Modules.RAIN);
				case CHAT -> List.of(Modules.CHAT_TIME, Modules.INFINITE_CHAT, Modules.CHAT_COPY, Modules.CHAT_SEARCH, Modules.MENTION, Modules.CHAT_ANIMATION, Modules.KOREAN_CHAT, Modules.MACRO);
				case HUD -> Modules.HUD;
				case MISC -> List.of(Modules.FASTPACK, Modules.BACKGROUND_SAVER, Modules.SERVER_LIST, Modules.SATURATION);
			};
		}
	}

	private final Screen parent;
	private final List<Card> cards = new ArrayList<>();
	private final List<SectionTitle> sectionTitles = new ArrayList<>();
	private int contentHeight;
	private int panelX;
	private int panelY;
	private int panelWidth;
	private int panelHeight;
	private int cardWidth;
	private double scroll;
	private Tab tab = Tab.ALL;
	/** 검색어 (비어 있으면 탭대로). 다시 열어도 남지 않는다. */
	private String query = "";
	private EditBox search;

	public CafeteriaScreen(Screen parent) {
		super(Component.translatable("cafeteria.screen.title"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		layout();
		// 양옆에 게임 화면이 조금은 보이게 남긴다 (깨끗한 메뉴 배경 검사도 왼쪽 가장자리를 본다).
		panelWidth = Math.min(MAX_PANEL_WIDTH, width - 48);
		panelHeight = Math.min(height - 12, HEADER + PADDING * 2 + contentHeight + FOOTER);
		panelX = (width - panelWidth) / 2;
		panelY = (height - panelHeight) / 2;
		cardWidth = (panelWidth - PADDING * 2 - GAP * (COLUMNS - 1)) / COLUMNS;
		// 검색칸: 제목 줄 오른쪽. 글자를 칠 때마다 목록만 다시 늘어놓는다 (검색칸이 다시 만들어지지 않게).
		int searchWidth = Math.min(160, panelWidth / 2 - PADDING);
		search = new EditBox(font, panelX + panelWidth - PADDING - searchWidth, panelY + 7, searchWidth, 16, Component.translatable("cafeteria.screen.search"));
		search.setHint(Component.translatable("cafeteria.screen.search").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
		search.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("cafeteria.screen.hint")));
		search.setValue(query);
		search.setResponder(value -> {
			query = value;
			scroll = 0;
			layout();
		});
		addRenderableWidget(search);
		int buttonY = panelY + panelHeight - FOOTER + 5;
		addRenderableWidget(Button.builder(Component.translatable("cafeteria.screen.reset_all"), button -> confirmResetAll())
			.bounds(panelX + PADDING, buttonY, 120, 20).build());
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose())
			.bounds(panelX + panelWidth - PADDING - 80, buttonY, 80, 20).build());
		scroll = Mth.clamp(scroll, 0.0, maxScroll());
	}

	/** 모든 HUD 위치를 기본으로 되돌릴지 한 번 더 묻는다. 크기는 그대로 둔다. */
	private void confirmResetAll() {
		minecraft.gui.setScreen(new ConfirmScreen(confirmed -> {
			if (confirmed) {
				Modules.HUD.forEach(HudElement::resetPosition);
				// 채팅 검색칸도 배치 화면에서 옮기므로 함께 되돌린다.
				Modules.CHAT_SEARCH_BAR.resetPosition();
				ConfigManager.save();
			}

			minecraft.gui.setScreen(this);
		}, Component.translatable("cafeteria.screen.reset_all.title"), Component.translatable("cafeteria.screen.reset_all.message"),
			Component.translatable("cafeteria.screen.reset_all.confirm"), CommonComponents.GUI_CANCEL));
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
			cards.add(new Card(modules.get(i), i % COLUMNS, cardsTop + i / COLUMNS * (CARD_HEIGHT + GAP)));
		}

		int rows = (modules.size() + COLUMNS - 1) / COLUMNS;
		return cardsTop + rows * (CARD_HEIGHT + GAP) - GAP;
	}

	/** 검색: 모듈 이름, 설명, 설정 이름 중 하나에 검색어가 들어가면 (대소문자 무시, 띄어쓰기 무시). */
	public static boolean matches(Module module, String query) {
		String needle = normalize(query);

		if (needle.isEmpty()) {
			return true;
		}

		if (normalize(module.name().getString()).contains(needle) || normalize(module.description().getString()).contains(needle) || module.id().contains(needle)) {
			return true;
		}

		for (var setting : module.settings()) {
			if (normalize(setting.label().getString()).contains(needle)) {
				return true;
			}
		}

		return false;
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

	/** 탭을 바꾸고 목록을 맨 위로 올린다. */
	public void selectTab(Tab tab) {
		// 탭을 누르면 검색은 지운다 (검색 중에는 탭과 상관없이 결과만 보이므로).
		this.query = "";
		this.tab = tab;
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

	public int listBottom() {
		return panelY + panelHeight - FOOTER;
	}

	private double maxScroll() {
		return Math.max(0, contentHeight + PADDING * 2 - (listBottom() - listTop()));
	}

	/** 목록 내용 기준 세로 위치를 화면 좌표로 바꾼다. */
	private int contentY(int top) {
		return listTop() + PADDING + top - (int) scroll;
	}

	public int cardX(int index) {
		return panelX + PADDING + cards.get(index).column() * (cardWidth + GAP);
	}

	public int cardY(int index) {
		return contentY(cards.get(index).top());
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractBackground(graphics, mouseX, mouseY, partialTick);
		graphics.fill(panelX, panelY, panelX + panelWidth, panelY + panelHeight, 0xE6141414);
		graphics.fill(panelX, panelY, panelX + panelWidth, panelY + 2, ACCENT);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		graphics.text(font, title, panelX + PADDING, panelY + 12, 0xFFFFFFFF);
		renderTabs(graphics, mouseX, mouseY);

		if (!query.isBlank() && cards.isEmpty()) {
			graphics.centeredText(font, Component.translatable("cafeteria.screen.search_empty"), panelX + panelWidth / 2, listTop() + PADDING + 4, 0xFF8A8A8A);
		}
		graphics.enableScissor(panelX, listTop(), panelX + panelWidth, listBottom());
		boolean mouseInList = mouseY >= listTop() && mouseY < listBottom();

		for (SectionTitle section : sectionTitles) {
			graphics.text(font, section.title(), panelX + PADDING + 2, contentY(section.top()) + 2, ACCENT, false);
		}

		for (int i = 0; i < cards.size(); i++) {
			int x = cardX(i);
			int y = cardY(i);
			boolean hovered = mouseInList && mouseX >= x && mouseX < x + cardWidth && mouseY >= y && mouseY < y + CARD_HEIGHT;
			Module module = cards.get(i).module();
			renderCard(graphics, module, x, y, hovered);

			// 잠긴 카드에는 왜 잠겼고 어떻게 풀 수 있는지를 툴팁으로 알려 준다.
			if (hovered && module.isLocked()) {
				graphics.setTooltipForNextFrame(font.split(Component.translatable(module.lockedReason() + ".desc"), 200), mouseX, mouseY);
			}
		}

		graphics.disableScissor();
		renderScrollBar(graphics);
	}

	/** 제목 아래의 탭 줄. 고른 탭은 강조색 밑줄과 흰 글자, 마우스를 올린 탭은 밝은 바탕. */
	private void renderTabs(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		int y = panelY + TAB_TOP;
		graphics.fill(panelX + PADDING, y + TAB_HEIGHT, panelX + panelWidth - PADDING, y + TAB_HEIGHT + 1, 0xFF333333);

		for (int i = 0; i < Tab.values().length; i++) {
			Tab each = Tab.values()[i];
			int[] bounds = tabBounds(i);
			boolean selected = each == tab;
			boolean hovered = mouseX >= bounds[0] && mouseX < bounds[0] + bounds[1] && mouseY >= y && mouseY < y + TAB_HEIGHT;

			if (selected || hovered) {
				graphics.fill(bounds[0], y, bounds[0] + bounds[1], y + TAB_HEIGHT, selected ? 0xFF2A2A2A : 0xFF222222);
			}

			if (selected) {
				graphics.fill(bounds[0], y + TAB_HEIGHT - 1, bounds[0] + bounds[1], y + TAB_HEIGHT + 1, ACCENT);
			}

			graphics.text(font, each.title(), bounds[0] + TAB_PADDING, y + 4, selected ? 0xFFFFFFFF : hovered ? 0xFFCCCCCC : 0xFF8A8A8A, false);
		}
	}

	/** 목록이 화면보다 길 때 오른쪽에 현재 위치를 보여 주는 막대. */
	private void renderScrollBar(GuiGraphicsExtractor graphics) {
		double max = maxScroll();

		if (max <= 0) {
			return;
		}

		int trackHeight = listBottom() - listTop() - 4;
		int barHeight = Math.max(12, (int) (trackHeight * trackHeight / (trackHeight + max)));
		int barY = listTop() + 2 + (int) ((trackHeight - barHeight) * scroll / max);
		int x = panelX + panelWidth - 4;
		graphics.fill(x, listTop() + 2, x + 2, listTop() + 2 + trackHeight, 0x40FFFFFF);
		graphics.fill(x, barY, x + 2, barY + barHeight, ACCENT);
	}

	private void renderCard(GuiGraphicsExtractor graphics, Module module, int x, int y, boolean hovered) {
		graphics.fill(x, y, x + cardWidth, y + CARD_HEIGHT, hovered ? 0xFF3A3A3A : 0xFF2A2A2A);
		boolean locked = module.isLocked();
		// 잠긴 모듈은 저장된 켜짐 값과 상관없이 꺼진 모양으로 그린다.
		boolean on = module.isEnabled() && !locked;

		if (on) {
			graphics.fill(x, y, x + 2, y + CARD_HEIGHT, ACCENT);
		}

		graphics.text(font, module.name(), x + 8, y + 7, locked ? 0xFF8A8A8A : 0xFFFFFFFF);

		if (locked) {
			// 설명 자리에 잠긴 까닭을 적는다. 설정을 열 수 없으므로 "설정 ›" 표시는 없다.
			String reason = ellipsize(Component.translatable(module.lockedReason()).getString(), cardWidth - 16);
			graphics.text(font, reason, x + 8, y + 22, 0xFF9A9A9A, false);
		} else {
			Component settingsHint = Component.translatable("cafeteria.screen.settings");
			int hintWidth = font.width(settingsHint);
			String description = ellipsize(module.description().getString(), cardWidth - 16 - hintWidth - 6);
			graphics.text(font, description, x + 8, y + 22, 0xFF9A9A9A, false);
			graphics.text(font, settingsHint, x + cardWidth - 8 - hintWidth, y + 22, hovered ? ACCENT : 0xFF6E6E6E, false);
		}

		int switchX = switchX(x);
		int switchY = y + 6;
		graphics.fill(switchX, switchY, switchX + SWITCH_WIDTH, switchY + SWITCH_HEIGHT, on ? ACCENT : 0xFF555555);
		int knobX = on ? switchX + SWITCH_WIDTH - 11 : switchX + 1;
		graphics.fill(knobX, switchY + 1, knobX + 10, switchY + SWITCH_HEIGHT - 1, 0xFFFFFFFF);
	}

	/** 폭을 넘는 글자는 잘라 내고 끝에 말줄임표를 붙인다. */
	private String ellipsize(String text, int maxWidth) {
		if (font.width(text) <= maxWidth) {
			return text;
		}

		return font.plainSubstrByWidth(text, maxWidth - font.width("…")) + "…";
	}

	private int switchX(int cardX) {
		return cardX + cardWidth - 8 - SWITCH_WIDTH;
	}

	/** index 번째 카드에 있는 켜기/끄기 스위치의 가운데 X 좌표. */
	public int switchCenterX(int index) {
		return switchX(cardX(index)) + SWITCH_WIDTH / 2;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (super.mouseClicked(event, doubleClick)) {
			return true;
		}

		double mouseX = event.x();
		double mouseY = event.y();
		int button = event.button();

		if (button == InputConstants.MOUSE_BUTTON_LEFT && mouseY >= panelY + TAB_TOP && mouseY < panelY + TAB_TOP + TAB_HEIGHT) {
			for (int i = 0; i < Tab.values().length; i++) {
				int[] bounds = tabBounds(i);

				if (mouseX >= bounds[0] && mouseX < bounds[0] + bounds[1]) {
					minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
					selectTab(Tab.values()[i]);
					return true;
				}
			}
		}

		if ((button != InputConstants.MOUSE_BUTTON_LEFT && button != InputConstants.MOUSE_BUTTON_RIGHT) || mouseY < listTop() || mouseY >= listBottom()) {
			return false;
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

			// 스위치 주변(카드 오른쪽 위)을 왼쪽 클릭하면 켜고 끄기, 그 밖의 곳이나 오른쪽 클릭은 세부 설정.
			boolean onSwitch = mouseX >= switchX(x) - 4 && mouseY < y + 6 + SWITCH_HEIGHT + 4;
			minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));

			if (button == InputConstants.MOUSE_BUTTON_LEFT && (onSwitch || !hasDetails(module))) {
				module.toggle();
				ConfigManager.save();
			} else if (hasDetails(module)) {
				minecraft.gui.setScreen(new ModuleSettingsScreen(this, module));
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
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		scroll = Mth.clamp(scroll - scrollY * 16.0, 0.0, maxScroll());
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		// 메뉴를 연 키를 다시 누르면 배치 화면까지 모두 닫는다.
		if (CafeteriaClient.menuKey != null && CafeteriaClient.menuKey.matches(event)) {
			ConfigManager.save();
			minecraft.gui.setScreen(null);
			return true;
		}

		return super.keyPressed(event);
	}

	@Override
	public void onClose() {
		ConfigManager.save();
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
