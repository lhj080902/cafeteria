package io.github.lhj080902.cafeteria.gui;

import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.compat.Canvas;
import io.github.lhj080902.cafeteria.compat.Click;
import io.github.lhj080902.cafeteria.compat.KeyPress;
import io.github.lhj080902.cafeteria.compat.Keys;
import io.github.lhj080902.cafeteria.compat.Widgets;
import io.github.lhj080902.cafeteria.module.MacroModule;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * 매크로 편집 화면. 한 줄에 매크로 하나: [키] [보낼 채팅·명령어] [삭제] (삭제는 한 번 더 눌러야 한다).
 * 키 버튼을 누른 뒤 키를 누르면 그 키로 정해진다. Ctrl·Shift·Alt 를 누른 채 누르면 조작 키처럼 조합(예: Ctrl + F)으로 정해진다.
 * 키 대신 마우스 가운데·엄지 버튼을 눌러도 그 버튼으로 정해진다. 왼쪽·오른쪽 클릭은 기다리기를 그만두고 평소처럼 누른다. Esc 를 누르면 키가 비워진다.
 * 다른 매크로나 게임의 키와 겹치면 세부 설정의 키 버튼처럼 표시한다 (ModuleSettingsScreen#conflicting).
 * 슬래시(/)로 시작하는 줄은 채팅창처럼 명령어 자동완성이 뜬다 (Tab 으로 고르기, 서버에 접속해 있을 때).
 * 매크로 편집 키(기본 오른쪽 Ctrl)로 게임 중 바로 연다.
 */
public class MacroScreen extends PanelScreen {
	private static final int KEY_WIDTH = 90;
	private static final int DELETE_WIDTH = 44;
	private static final int CELL_GAP = 4;

	/** 줄마다의 키 버튼. */
	private final List<Button> keyButtons = new ArrayList<>();
	/** 키를 기다리는 줄 (없으면 -1). */
	private int listening = -1;
	/** 지금 글자를 치고 있는 입력칸의 명령어 자동완성 (게임 밖이거나 입력칸이 없으면 null). */
	private CommandSuggestions suggestions;
	private EditBox suggestionsFor;

	public MacroScreen(Screen parent) {
		super(parent, Component.translatable("cafeteria.macro.title"));
	}

	private List<MacroModule.Macro> macros() {
		return Modules.MACRO.macros();
	}

	@Override
	protected Component description() {
		return Component.translatable("cafeteria.macro.help");
	}

	@Override
	protected void initBody(int left, int width) {
		suggestions = null;
		suggestionsFor = null;
		keyButtons.clear();

		for (int i = 0; i < macros().size(); i++) {
			MacroModule.Macro macro = macros().get(i);
			int index = i;
			keyButtons.add(addToBody(i, Button.builder(Component.empty(), button -> listen(index)).bounds(left, 0, KEY_WIDTH, 20).build()));
			EditBox text = new EditBox(font, left + KEY_WIDTH + CELL_GAP, 0, width - KEY_WIDTH - DELETE_WIDTH - CELL_GAP * 2, 20, Component.translatable("cafeteria.macro.text"));
			text.setMaxLength(MacroModule.MAX_LENGTH);
			text.setValue(macro.text);
			text.setHint(Component.translatable("cafeteria.macro.hint").withStyle(ChatFormatting.DARK_GRAY));
			text.setResponder(value -> {
				macro.text = value;
				// 키가 겹치는 줄의 툴팁에 이 글이 나온다.
				refreshKeys();

				if (suggestions != null && suggestionsFor == text) {
					suggestions.updateCommandInfo();
				}
			});
			addToBody(i, text);
			addToBody(i, new ConfirmButton(left + width - DELETE_WIDTH, 0, DELETE_WIDTH, 20, Component.translatable("cafeteria.macro.delete"), Component.translatable("cafeteria.macro.delete_again"), () -> {
				macros().remove(index);
				listening = -1;
				rebuildWidgets();
			}));
		}

		refreshKeys();
	}

	@Override
	protected void initFixed(int left, int right, int titleY, int footerY) {
		Button add = addRenderableWidget(Button.builder(Component.translatable("cafeteria.macro.add"), button -> {
			macros().add(new MacroModule.Macro(Keys.UNKNOWN, ""));
			listening = macros().size() - 1;
			rebuildWidgets();
			scrollTo(listening * ROW);
		}).bounds(left, footerY, 110, 20).build());
		add.active = macros().size() < MacroModule.MAX_MACROS;
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose()).bounds(right - 80, footerY, 80, 20).build());
	}

	/** 줄마다 키 버튼의 글자와 툴팁을 지금 키에 맞춘다. */
	private void refreshKeys() {
		for (int i = 0; i < keyButtons.size(); i++) {
			MacroModule.Macro macro = macros().get(i);
			List<Component> others = List.of();
			Component shown;

			if (i == listening) {
				shown = Component.literal("> ").append(Component.translatable("cafeteria.macro.press_key")).append(" <").withStyle(ChatFormatting.YELLOW);
			} else if (macro.key == Keys.UNKNOWN) {
				shown = Component.translatable("cafeteria.macro.no_key");
			} else {
				others = Modules.MACRO.conflictsOf(macro);
				shown = others.isEmpty() ? macro.keyName() : ModuleSettingsScreen.conflicting(macro.keyName());
			}

			keyButtons.get(i).setMessage(shown);
			keyButtons.get(i).setTooltip(others.isEmpty() ? null : Tooltip.create(Component.translatable("controls.keybinds.duplicateKeybinds", ComponentUtils.formatList(others, Component.literal(", ")))));
		}
	}

	/** 그 줄이 키를 기다리게 한다. */
	public void listen(int index) {
		listening = index;
		refreshKeys();
	}

	/** 그 줄의 키 버튼 (게임 테스트용). */
	public Button keyButton(int index) {
		return keyButtons.get(index);
	}

	/** 기다리던 줄의 키를 정한다. */
	private void setKey(int key, boolean mouse, int modifiers) {
		MacroModule.Macro macro = macros().get(listening);
		macro.key = key;
		macro.mouse = mouse;
		macro.modifiers = modifiers;
		listen(-1);
	}

	/** 글자를 치는 입력칸이 바뀌면 그 칸에 명령어 자동완성을 새로 붙인다. 명령어 목록은 서버에서 오므로 접속해 있을 때만. */
	private void followFocus() {
		EditBox focused = getFocused() instanceof EditBox box && Widgets.visible(box) ? box : null;

		if (focused == suggestionsFor) {
			return;
		}

		suggestionsFor = focused;
		suggestions = null;

		if (focused != null && minecraft.player != null && minecraft.getConnection() != null) {
			suggestions = new CommandSuggestions(minecraft, this, focused, font, false, false, 0, 7, false, 0xE6141414);
			suggestions.setAllowSuggestions(true);
			suggestions.updateCommandInfo();
		}
	}

	/** 지금 입력칸의 명령어 자동완성 (게임 테스트용). */
	public CommandSuggestions suggestions() {
		followFocus();
		return suggestions;
	}

	/** lines 줄짜리 자동완성의 위 끝: 치고 있는 칸 바로 아래, 자리가 없으면 바로 위 (CommandSuggestionsMixin 이 묻는다). */
	public int suggestionsTop(EditBox box, int lines) {
		int below = box.getY() + box.getHeight() + 2;
		return below + lines * 12 <= height ? below : box.getY() - 1 - lines * 12;
	}

	/** 떠 있는 자동완성 목록은 줄을 따라 움직이지 않으므로 닫는다. 다시 치면 새 자리에 뜬다. */
	@Override
	protected void scrollTo(double value) {
		super.scrollTo(value);

		if (suggestions != null) {
			suggestions.hide();
		}
	}

	@Override
	protected boolean keyDown(KeyPress key) {
		followFocus();

		if (listening >= 0) {
			int keyCode = key.code();

			// Ctrl·Shift·Alt 만 누른 동안은 조합의 나머지 키를 기다린다.
			if (!MacroModule.isModifierKey(keyCode)) {
				boolean clear = key.isEscape();
				// 설정 파일(GLFW 값)에 적을 수 없는 키(26.x 의 한/영 LANG1 등)는 1.21.4 에서 이름 없는 키가 왔을 때처럼 키 없음이 된다.
				setKey(clear || !Keys.savable(keyCode, false) ? Keys.UNKNOWN : keyCode, false, clear ? 0 : MacroModule.currentModifiers(key.modifiers()));
			}

			return true;
		}

		if (suggestions != null && Widgets.suggestionsKeyPressed(suggestions, key)) {
			return true;
		}

		return super.keyDown(key);
	}

	@Override
	protected boolean mouseDown(Click click) {
		if (listening >= 0) {
			if (MacroModule.isMacroMouseButton(click.button())) {
				setKey(click.button(), true, MacroModule.currentModifiers(0));
				return true;
			}

			// 왼쪽·오른쪽 클릭은 키로 정하지 않고 기다리기를 그만둔다. 그래야 글자칸을 누르고 친 글자가 키가 되지 않는다.
			listen(-1);
		}

		if (suggestions != null && Widgets.suggestionsClicked(suggestions, click)) {
			return true;
		}

		return super.mouseDown(click);
	}

	@Override
	protected boolean wheel(double mouseX, double mouseY, double amount) {
		if (suggestions != null && suggestions.mouseScrolled(amount)) {
			return true;
		}

		return super.wheel(mouseX, mouseY, amount);
	}

	@Override
	protected void draw(Canvas canvas, int mouseX, int mouseY, float partial) {
		super.draw(canvas, mouseX, mouseY, partial);

		if (macros().isEmpty()) {
			canvas.centeredText(font, Component.translatable("cafeteria.macro.empty"), width / 2, rowY(0) + 6, 0xFF808080);
		}

		followFocus();

		if (suggestions != null) {
			// 목록이 덮은 줄의 글자가 비치지 않게 채팅창처럼 앞으로 당겨 그린다 (그림자 있는 글자는 바탕보다 조금 앞에 그려진다).
			// 26.x 는 그린 차례대로 쌓이므로 당기지 않아도 위에 그려진다 (Canvas#raise 가 아무것도 하지 않는다).
			canvas.push();
			canvas.raise(200.0F);
			Widgets.drawSuggestions(suggestions, canvas, mouseX, mouseY);
			canvas.pop();
		}
	}
}
