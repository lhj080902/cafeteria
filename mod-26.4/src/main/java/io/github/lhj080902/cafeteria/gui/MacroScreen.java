package io.github.lhj080902.cafeteria.gui;

import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.config.ConfigManager;
import io.github.lhj080902.cafeteria.module.MacroModule;
import io.github.lhj080902.cafeteria.util.KeyCodes;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import com.mojang.blaze3d.platform.InputConstants;

import java.util.List;

/**
 * 매크로 편집 화면. 한 줄에 매크로 하나: [키] [보낼 채팅·명령어] [삭제].
 * 키 버튼을 누른 뒤 키를 누르면 그 키로 정해진다. Ctrl·Shift·Alt 를 누른 채 누르면 조작 키처럼 조합(예: Ctrl + F)으로 정해진다.
 * 키 대신 마우스 가운데·엄지 버튼을 눌러도 그 버튼으로 정해진다.
 * 슬래시(/)로 시작하는 줄은 채팅창처럼 명령어 자동완성이 뜬다 (Tab 으로 고르기, 서버에 접속해 있을 때).
 * Esc 를 누르면 키가 비워진다. 줄이 화면보다 많으면 휠로 내린다. 매크로 편집 키(기본 오른쪽 Ctrl)로 게임 중 바로 연다.
 */
public class MacroScreen extends Screen {
	private static final int ROW = 24;
	private static final int TOP = 40;
	private static final int KEY_WIDTH = 90;
	private static final int TEXT_WIDTH = 220;
	private static final int DELETE_WIDTH = 40;
	private static final int GAP = 4;

	private final Screen parent;
	/** 키를 기다리는 줄 (없으면 -1). */
	private int listening = -1;
	/** 맨 위에 보이는 줄. */
	private int firstRow;
	/** 지금 글자를 치고 있는 입력칸의 명령어 자동완성 (게임 밖이거나 입력칸이 없으면 null). */
	private CommandSuggestions suggestions;
	private EditBox suggestionsFor;

	public MacroScreen(Screen parent) {
		super(Component.translatable("cafeteria.macro.title"));
		this.parent = parent;
	}

	private List<MacroModule.Macro> macros() {
		return Modules.MACRO.macros();
	}

	/** 화면에 한 번에 보이는 줄 수. */
	private int visibleRows() {
		return Math.max(1, (height - TOP - 40) / ROW);
	}

	@Override
	protected void init() {
		suggestions = null;
		suggestionsFor = null;
		firstRow = Mth.clamp(firstRow, 0, Math.max(0, macros().size() - visibleRows()));
		int left = (width - (KEY_WIDTH + TEXT_WIDTH + DELETE_WIDTH + GAP * 2)) / 2;

		for (int i = firstRow; i < Math.min(macros().size(), firstRow + visibleRows()); i++) {
			MacroModule.Macro macro = macros().get(i);
			int y = TOP + (i - firstRow) * ROW;
			int index = i;
			addRenderableWidget(Button.builder(keyLabel(index), button -> {
				listening = index;
				rebuildWidgets();
			}).bounds(left, y, KEY_WIDTH, 20).build());
			EditBox text = new EditBox(font, left + KEY_WIDTH + GAP, y, TEXT_WIDTH, 20, Component.translatable("cafeteria.macro.text"));
			text.setMaxLength(MacroModule.MAX_LENGTH);
			text.setValue(macro.text);
			text.setHint(Component.translatable("cafeteria.macro.hint").withStyle(ChatFormatting.DARK_GRAY));
			text.setResponder(value -> {
				macro.text = value;

				if (suggestions != null && suggestionsFor == text) {
					suggestions.updateCommandInfo();
				}
			});
			addRenderableWidget(text);
			addRenderableWidget(Button.builder(Component.translatable("cafeteria.macro.delete"), button -> {
				macros().remove(index);
				listening = -1;
				rebuildWidgets();
			}).bounds(left + KEY_WIDTH + TEXT_WIDTH + GAP * 2, y, DELETE_WIDTH, 20).build());
		}

		int buttonY = height - 28;
		Button add = addRenderableWidget(Button.builder(Component.translatable("cafeteria.macro.add"), button -> {
			macros().add(new MacroModule.Macro(InputConstants.UNKNOWN.getValue(), ""));
			firstRow = Math.max(0, macros().size() - visibleRows());
			listening = macros().size() - 1;
			rebuildWidgets();
		}).bounds(width / 2 - 104, buttonY, 100, 20).build());
		add.active = macros().size() < MacroModule.MAX_MACROS;
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose()).bounds(width / 2 + 4, buttonY, 100, 20).build());
	}

	private Component keyLabel(int index) {
		if (index == listening) {
			return Component.literal("> ").append(Component.translatable("cafeteria.macro.press_key")).append(" <").withStyle(ChatFormatting.YELLOW);
		}

		MacroModule.Macro macro = macros().get(index);
		return macro.key == InputConstants.UNKNOWN.getValue() ? Component.translatable("cafeteria.macro.no_key") : macro.keyName();
	}

	/** 줄의 키 버튼을 누른 것처럼 키를 기다리게 한다 (게임 테스트용). */
	public void listen(int index) {
		listening = index;
		rebuildWidgets();
	}

	/** 글자를 치는 입력칸이 바뀌면 그 칸에 명령어 자동완성을 새로 붙인다. 명령어 목록은 서버에서 오므로 접속해 있을 때만. */
	private void followFocus() {
		EditBox focused = getFocused() instanceof EditBox box ? box : null;

		if (focused == suggestionsFor) {
			return;
		}

		suggestionsFor = focused;
		suggestions = null;

		if (focused != null && minecraft.player != null && minecraft.getConnection() != null) {
			suggestions = new CommandSuggestions(minecraft, this, focused, font, false, false, 0, 7, false, Integer.MIN_VALUE);
			suggestions.setAllowSuggestions(true);
			suggestions.updateCommandInfo();
		}
	}

	/** 지금 입력칸의 명령어 자동완성 (게임 테스트용). */
	public CommandSuggestions suggestions() {
		followFocus();
		return suggestions;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		followFocus();

		if (listening < 0 && suggestions != null && suggestions.keyPressed(event)) {
			return true;
		}

		if (listening >= 0 && listening < macros().size()) {
			int keyCode = event.key();

			// Ctrl·Shift·Alt 만 누른 동안은 조합의 나머지 키를 기다린다.
			if (MacroModule.isModifierKey(keyCode)) {
				return true;
			}

			MacroModule.Macro macro = macros().get(listening);
			boolean clear = keyCode == InputConstants.KEY_ESCAPE;
			// 설정 파일(GLFW 값)에 적을 수 없는 키(예: 한/영 LANG1)는 1.21.4 에서 이름 없는 키가 왔을 때처럼 키 없음이 된다.
			macro.key = clear || !KeyCodes.hasGlfw(keyCode, false) ? InputConstants.UNKNOWN.getValue() : keyCode;
			macro.mouse = false;
			macro.modifiers = clear ? 0 : MacroModule.currentModifiers(KeyCodes.glfwModifiers(event.modifiers()));
			listening = -1;
			rebuildWidgets();
			return true;
		}

		return super.keyPressed(event);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		// 키를 기다리는 중에 가운데·엄지 버튼을 누르면 그 버튼으로 정한다 (왼쪽·오른쪽은 평소처럼 화면의 버튼을 누른다).
		if (listening >= 0 && listening < macros().size() && MacroModule.isMacroMouseButton(event.button())) {
			MacroModule.Macro macro = macros().get(listening);
			macro.key = event.button();
			macro.mouse = true;
			macro.modifiers = MacroModule.currentModifiers(0);
			listening = -1;
			rebuildWidgets();
			return true;
		}

		if (suggestions != null && suggestions.mouseClicked(event)) {
			return true;
		}

		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (suggestions != null && suggestions.mouseScrolled(scrollY)) {
			return true;
		}

		int next = Mth.clamp(firstRow - (int) Math.signum(scrollY), 0, Math.max(0, macros().size() - visibleRows()));

		if (next != firstRow) {
			firstRow = next;
			rebuildWidgets();
		}

		return true;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		graphics.centeredText(font, title, width / 2, 12, 0xFFFFFFFF);
		graphics.centeredText(font, Component.translatable("cafeteria.macro.help"), width / 2, 24, 0xFFA0A0A0);

		if (macros().isEmpty()) {
			graphics.centeredText(font, Component.translatable("cafeteria.macro.empty"), width / 2, TOP + 6, 0xFF808080);
		}

		followFocus();

		if (suggestions != null) {
			suggestions.extractRenderState(graphics, mouseX, mouseY);
		}
	}

	@Override
	public void onClose() {
		ConfigManager.save();
		minecraft.gui.setScreen(parent);
	}
}
