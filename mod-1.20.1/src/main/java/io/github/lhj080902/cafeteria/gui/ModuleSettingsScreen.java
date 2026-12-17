package io.github.lhj080902.cafeteria.gui;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.lhj080902.cafeteria.KeyState;
import io.github.lhj080902.cafeteria.config.ConfigManager;
import io.github.lhj080902.cafeteria.module.MacroModule;
import io.github.lhj080902.cafeteria.module.Module;
import io.github.lhj080902.cafeteria.module.ModuleAction;
import io.github.lhj080902.cafeteria.module.setting.BooleanSetting;
import io.github.lhj080902.cafeteria.module.setting.ColorSetting;
import io.github.lhj080902.cafeteria.module.setting.ModeSetting;
import io.github.lhj080902.cafeteria.module.setting.NumberSetting;
import io.github.lhj080902.cafeteria.module.setting.Setting;
import io.github.lhj080902.cafeteria.module.setting.TextSetting;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;
import org.lwjgl.glfw.GLFW;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

/**
 * 모듈 하나의 세부 설정 화면. 설정 종류에 맞는 위젯(버튼·슬라이더·글자칸)을 두 칸(좁으면 한 칸)으로 놓는다.
 * 기본값과 다른 설정은 칸 오른쪽에 그 값만 되돌리는 [R] 버튼이 보인다.
 * 키가 있는 모듈은 맨 앞 칸에 키 버튼을 둔다: 누르고 새 키를 누르면 조작 설정의 그 키가 바뀐다 (같은 키 설정이라 어느 쪽에서 바꿔도 같다).
 * Esc 는 키 없음, 마우스는 가운데·엄지 버튼만 (왼쪽·오른쪽 클릭은 기다리기를 그만두고 평소처럼 누른다). 다른 키 설정과 겹치면 바닐라 조작 설정처럼 빨갛게 표시한다.
 */
public class ModuleSettingsScreen extends PanelScreen {
	/** 키 칸의 이름 (settingWidget, resetButton 에 설정 id 대신 준다). */
	public static final String KEY = "key";
	/** 되돌리기 버튼의 폭과 그 왼쪽의 틈. 버튼이 없을 때도 비워 둬서, 값을 바꿔도 위젯이 움직이지 않는다. */
	private static final int RESET_WIDTH = 16;
	private static final int RESET_GAP = 2;
	/** 칸이 이보다 좁아지면 두 칸 대신 한 칸으로 놓는다 (위젯이 150 은 되게). */
	private static final int MIN_CELL_WIDTH = 150 + RESET_GAP + RESET_WIDTH;

	/** 칸 하나: 값을 바꾸는 위젯과, 기본값과 다를 때만 보이는 되돌리기 버튼. */
	private record Cell(AbstractWidget widget, Button reset, BooleanSupplier isDefault) {
	}

	private final Module module;
	private final Map<String, Cell> cells = new HashMap<>();
	/** 상태 글을 적는 줄. */
	private int statusRow;
	private CycleButton<Boolean> enabledButton;
	/** 키 버튼. 키가 없는 모듈이면 null. */
	private Button keyButton;
	/** 키 버튼을 눌러서 새 키를 기다리는 중인지. */
	private boolean listening;

	public ModuleSettingsScreen(Screen parent, Module module) {
		super(parent, module.name());
		this.module = module;
	}

	@Override
	protected Component description() {
		return module.description();
	}

	@Override
	protected void initBody(int left, int width) {
		KeyMapping key = module.keyMapping();
		int columns = (width - GAP) / 2 >= MIN_CELL_WIDTH ? 2 : 1;
		int cellWidth = (width - GAP * (columns - 1)) / columns;
		int widgetWidth = cellWidth - RESET_GAP - RESET_WIDTH;
		int cell = 0;
		cells.clear();
		keyButton = null;

		// 키가 있는 모듈은 맨 앞 칸이 키 버튼이고, 설정은 그다음 칸부터 놓는다.
		if (key != null) {
			keyButton = Button.builder(Component.empty(), button -> {
				listening = true;
				refreshKeyButton();
			}).bounds(left, 0, widgetWidth, 20).build();
			Component defaultKey = key.getDefaultKey().equals(InputConstants.UNKNOWN) ? Component.translatable("cafeteria.macro.no_key") : key.getDefaultKey().getDisplayName();
			addCell(KEY, 0, keyButton, defaultKey, key::isDefault, () -> setKey(key, key.getDefaultKey()));
			refreshKeyButton();
			cell++;
		}

		for (Setting<?> setting : module.settings()) {
			// 설명 번역이 있는 설정은 마우스를 올리면 설명이 뜬다.
			String description = "cafeteria.setting." + setting.id() + ".desc";
			Tooltip tooltip = I18n.exists(description) ? Tooltip.create(Component.translatable(description)) : null;
			AbstractWidget widget = createWidget(setting, left + cell % columns * (cellWidth + GAP), widgetWidth, tooltip);
			addCell(setting.id(), cell / columns, widget, setting.defaultText(), setting::isDefault, setting::reset);
			cell++;
		}

		// 설정 아래에 모듈의 동작 버튼, 그 아래에 상태 한 줄. 저마다 새 줄에서 시작한다.
		int row = (cell + columns - 1) / columns;
		cell = 0;

		for (ModuleAction action : module.actions()) {
			addToBody(row + cell / columns, Button.builder(action.label(), button -> {
				action.run().run();
				// 동작이 설정값을 바꿨을 수 있으므로(예: 시계 기본 형식) 위젯을 다시 만든다. 다른 화면으로 넘어갔으면 그대로 둔다.
				if (minecraft.screen == this) {
					rebuildWidgets();
				}
			}).bounds(left + cell % columns * (cellWidth + GAP), 0, cellWidth, 20).build());
			cell++;
		}

		statusRow = row + (cell + columns - 1) / columns;

		if (module.status() != null) {
			useRow(statusRow);
		}
	}

	/** 위젯과 그 오른쪽의 되돌리기 버튼을 row 번째 줄에 놓는다. 버튼은 reset 을 하고 화면을 다시 만든다. */
	private void addCell(String id, int row, AbstractWidget widget, Component defaultText, BooleanSupplier isDefault, Runnable reset) {
		Button button = Button.builder(Component.literal("R"), pressed -> {
			reset.run();
			rebuildWidgets();
			// 누른 버튼은 사라지므로 초점은 되돌린 위젯이 받는다.
			setFocused(settingWidget(id));
		}).bounds(widget.getX() + widget.getWidth() + RESET_GAP, 0, RESET_WIDTH, 20)
			.tooltip(Tooltip.create(Component.translatable("cafeteria.screen.reset_value", defaultText))).build();
		cells.put(id, new Cell(addToBody(row, widget), addToBody(row, button), isDefault));
	}

	/** 제목 줄 오른쪽에 [이 기능: 켜짐/꺼짐], 아래 줄에 [기본값으로] (한 번 더 눌러야 한다) 와 [완료]. */
	@Override
	protected void initFixed(int left, int right, int titleY, int footerY) {
		Component enabled = Component.translatable("cafeteria.screen.module_enabled");
		int enabledWidth = font.width(enabled) + font.width(": ") + Math.max(font.width(CommonComponents.OPTION_ON), font.width(CommonComponents.OPTION_OFF)) + 12;
		enabledButton = addRenderableWidget(CycleButton.onOffBuilder(module.isSwitchedOn())
			.create(right - enabledWidth, titleY, enabledWidth, 16, enabled, (button, value) -> {
				module.setEnabled(value);
				ConfigManager.save();
				// 키 겹침 표시는 모듈이 켜져 있는지에 따라 달라질 수 있다 (KeyState#overlapAllowed).
				refreshKeyButton();
			}));
		addRenderableWidget(new ConfirmButton(left, footerY, 110, 20, Component.translatable("cafeteria.screen.reset"), Component.translatable("cafeteria.screen.reset_again"), () -> {
			module.resetSettings();
			// 키도 이 화면의 설정이라 함께 기본으로 되돌린다.
			if (module.keyMapping() != null) {
				setKey(module.keyMapping(), module.keyMapping().getDefaultKey());
			}

			rebuildWidgets();
		}));
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose())
			.bounds(right - 80, footerY, 80, 20).build());
	}

	@Override
	protected int titleWidth() {
		return super.titleWidth() - enabledButton.getWidth() - GAP;
	}

	/** 키 버튼의 글자와 툴팁을 지금 키에 맞춘다: "키: Y", 기다리는 중이면 "키: > 키·버튼 입력 <", 겹치면 빨간 "[ Y ]" 와 겹친 키 설정 이름. */
	private void refreshKeyButton() {
		KeyMapping key = module.keyMapping();

		if (keyButton == null || key == null) {
			return;
		}

		Component shown;
		MutableComponent others = Component.empty();
		boolean conflict = false;

		if (listening) {
			shown = Component.literal("> ").append(Component.translatable("cafeteria.macro.press_key")).append(" <").withStyle(ChatFormatting.YELLOW);
		} else if (key.isUnbound()) {
			shown = Component.translatable("cafeteria.macro.no_key");
		} else {
			// 바닐라 조작 설정(KeyBindsList)과 같은 기준: 같은 키를 쓰는 다른 키 설정. 프리룩·핫바 빠른 변경은 둘 다 켜져 있을 때만 (KeyState#overlapAllowed).
			for (KeyMapping other : minecraft.options.keyMappings) {
				if (other != key && key.same(other) && !KeyState.overlapAllowed(key, other)) {
					if (conflict) {
						others.append(", ");
					}

					conflict = true;
					others.append(Component.translatable(other.getName()));
				}
			}

			shown = conflict ? conflicting(key.getTranslatedKeyMessage()) : key.getTranslatedKeyMessage();
		}

		keyButton.setMessage(Component.translatable("cafeteria.screen.key", shown));
		keyButton.setTooltip(conflict ? Tooltip.create(Component.translatable("controls.keybinds.duplicateKeybinds", others)) : null);
	}

	/** 다른 것과 겹치는 키의 글자: 바닐라 조작 설정처럼 빨간 [ ] 로 감싼다. */
	static Component conflicting(Component key) {
		return Component.literal("[ ").append(key.copy().withStyle(ChatFormatting.WHITE)).append(" ]").withStyle(ChatFormatting.RED);
	}

	/** 키를 바꾸고 바닐라 키 표와 options.txt 에 바로 반영한다 (조작 설정 화면이 하는 것과 같다). */
	private void setKey(KeyMapping key, InputConstants.Key value) {
		key.setKey(value);
		KeyMapping.resetMapping();
		minecraft.options.save();
		listening = false;
		refreshKeyButton();
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (listening && module.keyMapping() != null) {
			setKey(module.keyMapping(), keyCode == GLFW.GLFW_KEY_ESCAPE ? InputConstants.UNKNOWN : InputConstants.getKey(keyCode, scanCode));
			return true;
		}

		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (listening && module.keyMapping() != null) {
			if (MacroModule.isMacroMouseButton(button)) {
				setKey(module.keyMapping(), InputConstants.Type.MOUSE.getOrCreate(button));
				return true;
			}

			// 왼쪽·오른쪽 클릭은 키로 정하지 않고 기다리기를 그만둔다. 누른 곳은 평소처럼 눌린다 (키 버튼이면 다시 기다린다).
			listening = false;
			refreshKeyButton();
		}

		return super.mouseClicked(mouseX, mouseY, button);
	}

	/**
	 * 설정 종류에 맞는 위젯을 만든다. tooltip 은 그 설정의 설명이고 없으면 null 이다.
	 * 바닐라 CycleButton 은 값이 바뀔 때마다 툴팁을 만들 때 받은 함수로 다시 정한다. 그래서 켜고 끄는 버튼과 선택지 버튼의 설명은
	 * setTooltip 이 아니라 그 함수로 넘긴다 (setTooltip 으로 달면 처음 누르는 순간 사라진다).
	 */
	private AbstractWidget createWidget(Setting<?> setting, int x, int width, Tooltip tooltip) {
		// 이 판의 게임에 없는 기능의 설정: "이름: 1.20.1 에서는 쓸 수 없음" 을 누를 수 없는 회색 버튼으로 보인다. 값은 바꾸지 않는다.
		if (setting.unavailable()) {
			Button button = Button.builder(CommonComponents.optionNameValue(setting.label(), Component.translatable("cafeteria.unavailable")), pressed -> {
			}).bounds(x, 0, width, 20).tooltip(tooltip).build();
			button.active = false;
			return button;
		}

		if (setting instanceof BooleanSetting toggle) {
			return CycleButton.onOffBuilder(toggle.get())
				.withTooltip(value -> tooltip)
				.create(x, 0, width, 20, setting.label(), (button, value) -> toggle.set(value));
		}

		if (setting instanceof ModeSetting mode) {
			return CycleButton.<String>builder(value -> Component.translatable("cafeteria.mode." + value))
				.withValues(mode.options())
				.withInitialValue(mode.get())
				.withTooltip(value -> tooltip)
				.create(x, 0, width, 20, setting.label(), (button, value) -> mode.set(value));
		}

		if (setting instanceof NumberSetting number) {
			NumberSlider slider = new NumberSlider(x, width, number);
			slider.setTooltip(tooltip);
			return slider;
		}

		if (setting instanceof TextSetting text) {
			EditBox box = new EditBox(font, x, 0, width, 20, setting.label());
			box.setMaxLength(text.maxLength());
			box.setValue(text.get());
			box.setHint(setting.label().copy().withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
			box.setResponder(text::set);
			box.setTooltip(tooltip);
			return box;
		}

		if (setting instanceof ColorSetting color) {
			ColorButton button = new ColorButton(x, width, color);
			button.setTooltip(tooltip);
			return button;
		}

		throw new IllegalStateException("위젯이 없는 설정 종류: " + setting.getClass().getName());
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		for (Cell cell : cells.values()) {
			cell.reset().visible = cell.widget().visible && !cell.isDefault().getAsBoolean();
		}

		super.render(graphics, mouseX, mouseY, partialTick);
		// 상태는 버튼을 누른 결과로 바뀔 수 있으므로 그릴 때마다 다시 구한다.
		Component status = module.status();
		int y = rowY(statusRow);

		if (status != null && y >= 0) {
			int[] panel = panelBounds();
			List<FormattedCharSequence> lines = font.split(status, panel[2] - PADDING * 2);

			for (int i = 0; i < Math.min(2, lines.size()); i++) {
				graphics.drawString(font, lines.get(i), panel[0] + PADDING, y + 3 + i * 10, 0xFF9A9A9A, false);
			}
		}
	}

	/** 모듈을 켜고 끄는 버튼 (게임 테스트용). */
	public CycleButton<Boolean> enabledButton() {
		return enabledButton;
	}

	/** 그 설정(또는 KEY)의 위젯. 없으면 null. */
	public AbstractWidget settingWidget(String id) {
		Cell cell = cells.get(id);
		return cell == null ? null : cell.widget();
	}

	/** 그 설정(또는 KEY)의 되돌리기 버튼. 기본값이면 보이지 않는다. (게임 테스트용) */
	public Button resetButton(String id) {
		return cells.get(id).reset();
	}

	/**
	 * 숫자 설정의 슬라이더. 이름은 왼쪽, 값은 오른쪽에 적고 막대는 그 아래에 따로 그려서 손잡이가 글자를 가리지 않는다.
	 * 휠 한 칸과 좌우 방향키 한 번에 한 단위, Shift 를 누른 방향키로 열 단위 움직인다.
	 */
	private class NumberSlider extends AbstractSliderButton {
		/** 바닐라가 마우스 위치를 값으로 바꿀 때 쓰는 양쪽 여백 (손잡이 폭의 절반). */
		private static final int BAR_MARGIN = 4;

		private final NumberSetting setting;

		NumberSlider(int x, int width, NumberSetting setting) {
			super(x, 0, width, 20, Component.empty(), (setting.get() - setting.min()) / (setting.max() - setting.min()));
			this.setting = setting;
			updateMessage();
		}

		@Override
		public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
			graphics.fill(getX(), getY(), getX() + width, getY() + height, isHoveredOrFocused() ? 0xFF3A3A3A : 0xFF2A2A2A);
			int valueX = getX() + width - 6 - font.width(setting.format());
			graphics.drawString(font, CafeteriaScreen.ellipsize(font, setting.label().getString(), valueX - getX() - 10), getX() + 6, getY() + 3, 0xFFFFFFFF);
			graphics.drawString(font, setting.format(), valueX, getY() + 3, 0xFFFFFFFF);

			int left = getX() + BAR_MARGIN;
			int handle = left + (int) Math.round(value * (width - BAR_MARGIN * 2));
			graphics.fill(left, getY() + 15, left + width - BAR_MARGIN * 2, getY() + 17, 0xFF555555);
			graphics.fill(left, getY() + 15, handle, getY() + 17, CafeteriaScreen.ACCENT);
			graphics.fill(handle - 2, getY() + 13, handle + 2, getY() + 19, 0xFFFFFFFF);
		}

		@Override
		public boolean mouseScrolled(double mouseX, double mouseY, double scrollY) {
			move((int) Math.signum(scrollY));
			return true;
		}

		@Override
		public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
			if (keyCode == GLFW.GLFW_KEY_LEFT || keyCode == GLFW.GLFW_KEY_RIGHT) {
				move((keyCode == GLFW.GLFW_KEY_RIGHT ? 1 : -1) * (hasShiftDown() ? 10 : 1));
				return true;
			}

			return super.keyPressed(keyCode, scanCode, modifiers);
		}

		private void move(int steps) {
			setting.set(setting.get() + steps * setting.step());
			value = (setting.get() - setting.min()) / (setting.max() - setting.min());
			updateMessage();
		}

		@Override
		protected void updateMessage() {
			setMessage(Component.empty().append(setting.label()).append(": " + setting.format()));
		}

		@Override
		protected void applyValue() {
			setting.set(setting.min() + value * (setting.max() - setting.min()));
		}
	}

	/** 누르면 사용자 지정 색상 화면(ColorPickerScreen)을 여는 버튼. 오른쪽에 현재 색을 네모로 보여 준다. */
	private static class ColorButton extends AbstractButton {
		private final ColorSetting setting;

		ColorButton(int x, int width, ColorSetting setting) {
			super(x, 0, width, 20, setting.label());
			this.setting = setting;
		}

		@Override
		public void onPress() {
			net.minecraft.client.Minecraft minecraft = net.minecraft.client.Minecraft.getInstance();
			minecraft.setScreen(new ColorPickerScreen(minecraft.screen, setting));
		}

		@Override
		protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
			super.renderWidget(graphics, mouseX, mouseY, partialTick);
			int x = getX() + getWidth() - 16;
			int y = getY() + 5;
			graphics.fill(x - 1, y - 1, x + 11, y + 11, 0xFF000000);
			graphics.fill(x, y, x + 10, y + 10, setting.get() | 0xFF000000);
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
			defaultButtonNarrationText(output);
		}
	}
}
