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
import org.lwjgl.glfw.GLFW;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 모듈 하나의 세부 설정 화면. 설정 종류에 맞는 바닐라 위젯(버튼·슬라이더)을 두 줄로 배치한다.
 * 키가 있는 모듈은 맨 앞 칸에 키 버튼을 둔다: 누르고 새 키를 누르면 조작 설정의 그 키가 바뀐다 (같은 키 설정이라 어느 쪽에서 바꿔도 같다).
 * Esc 는 키 없음, 마우스는 가운데·엄지 버튼만 (왼쪽·오른쪽 클릭은 기다리기를 그만두고 평소처럼 누른다). 다른 키 설정과 겹치면 바닐라 조작 설정처럼 빨갛게 표시한다.
 */
public class ModuleSettingsScreen extends Screen {
	private static final int WIDGET_WIDTH = 150;
	private static final int ACTION_WIDTH = 200;
	private static final int GAP = 8;
	private static final int ROW = 24;
	private static final int TOP = 52;

	private final Screen parent;
	private final Module module;
	private final Map<String, AbstractWidget> settingWidgets = new HashMap<>();
	private int statusY;
	private CycleButton<Boolean> enabledButton;
	/** 키 버튼. 키가 없는 모듈이면 null. */
	private Button keyButton;
	/** 키 버튼을 눌러서 새 키를 기다리는 중인지. */
	private boolean listening;

	public ModuleSettingsScreen(Screen parent, Module module) {
		super(module.name());
		this.parent = parent;
		this.module = module;
	}

	@Override
	protected void init() {
		List<Setting<?>> settings = module.settings();
		KeyMapping key = module.keyMapping();
		// 키가 있는 모듈은 맨 앞 칸이 키 버튼이고, 설정은 그다음 칸부터 놓는다.
		int first = key != null ? 1 : 0;
		int cells = first + settings.size();
		int columns = cells > 1 ? 2 : 1;
		int left = (width - (columns * WIDGET_WIDTH + (columns - 1) * GAP)) / 2;
		settingWidgets.clear();
		keyButton = null;

		if (key != null) {
			keyButton = addRenderableWidget(Button.builder(Component.empty(), button -> {
				listening = true;
				refreshKeyButton();
			}).bounds(left, TOP, WIDGET_WIDTH, 20).build());
			refreshKeyButton();
		}

		for (int i = 0; i < settings.size(); i++) {
			Setting<?> setting = settings.get(i);
			int cell = first + i;
			// 설명 번역이 있는 설정은 마우스를 올리면 설명이 뜬다.
			String description = "cafeteria.setting." + setting.id() + ".desc";
			Tooltip tooltip = I18n.exists(description) ? Tooltip.create(Component.translatable(description)) : null;
			AbstractWidget widget = createWidget(setting, left + cell % columns * (WIDGET_WIDTH + GAP), TOP + cell / columns * ROW, tooltip);
			settingWidgets.put(setting.id(), widget);
			addRenderableWidget(widget);
		}

		int rows = (cells + columns - 1) / columns;
		// 설정 아래에 차례로: 모듈의 동작 버튼을 한 줄에 하나씩 가운데에, 상태 한 줄, 그리고 "기본값으로"·"완료".
		int y = TOP + rows * ROW;

		// 동작 버튼이 많으면(시계의 기본 형식 등) 설정처럼 두 줄로 놓아 화면 아래로 넘치지 않게 한다.
		List<ModuleAction> actions = module.actions();
		int actionColumns = actions.size() > 2 ? 2 : 1;
		int actionWidth = actionColumns == 2 ? WIDGET_WIDTH : ACTION_WIDTH;
		int actionLeft = (width - (actionColumns * actionWidth + (actionColumns - 1) * GAP)) / 2;

		for (int index = 0; index < actions.size(); index++) {
			ModuleAction action = actions.get(index);
			int actionX = actionLeft + index % actionColumns * (actionWidth + GAP);
			int actionY = y + index / actionColumns * ROW;
			addRenderableWidget(Button.builder(action.label(), button -> {
				action.run().run();
				// 동작이 설정값을 바꿨을 수 있으므로(예: 시계 기본 형식) 위젯을 다시 만든다. 다른 화면으로 넘어갔으면 그대로 둔다.
				if (minecraft.screen == this) {
					rebuildWidgets();
				}
			}).bounds(actionX, actionY, actionWidth, 20).build());
		}

		y += (actions.size() + actionColumns - 1) / actionColumns * ROW;

		statusY = y;

		// 상태 줄이 있는 모듈은 그 한 줄만큼 아래 버튼을 내린다.
		if (module.status() != null) {
			y += 12;
		}

		int buttonY = Math.min(height - 26, y + 12);
		// 아래 줄: [사용: 켜짐/꺼짐] [기본값으로] [완료]. 설정 화면 안에서도 모듈을 켜고 끌 수 있다.
		enabledButton = addRenderableWidget(CycleButton.onOffBuilder(module.isEnabled())
			.create(width / 2 - 150 - GAP, buttonY, 100, 20, Component.translatable("cafeteria.screen.module_enabled"), (button, value) -> {
				module.setEnabled(value);
				ConfigManager.save();
				// 키 겹침 표시는 모듈이 켜져 있는지에 따라 달라질 수 있다 (KeyState#overlapAllowed).
				refreshKeyButton();
			}));
		addRenderableWidget(Button.builder(Component.translatable("cafeteria.screen.reset"), button -> {
			module.resetSettings();
			// 키도 이 화면의 설정이라 함께 기본으로 되돌린다.
			if (module.keyMapping() != null) {
				setKey(module.keyMapping(), module.keyMapping().getDefaultKey());
			}

			rebuildWidgets();
		}).bounds(width / 2 - 50, buttonY, 100, 20).build());
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose())
			.bounds(width / 2 + 50 + GAP, buttonY, 100, 20).build());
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

			shown = conflict
				? Component.literal("[ ").append(key.getTranslatedKeyMessage().copy().withStyle(ChatFormatting.WHITE)).append(" ]").withStyle(ChatFormatting.RED)
				: key.getTranslatedKeyMessage();
		}

		keyButton.setMessage(Component.translatable("cafeteria.screen.key", shown));
		keyButton.setTooltip(conflict ? Tooltip.create(Component.translatable("controls.keybinds.duplicateKeybinds", others)) : null);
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
	private AbstractWidget createWidget(Setting<?> setting, int x, int y, Tooltip tooltip) {
		// 이 판의 게임에 없는 기능의 설정: "이름: 1.20.1 에서는 쓸 수 없음" 을 누를 수 없는 회색 버튼으로 보인다. 값은 바꾸지 않는다.
		if (setting.unavailable()) {
			Button button = Button.builder(CommonComponents.optionNameValue(setting.label(), Component.translatable("cafeteria.unavailable")), pressed -> {
			}).bounds(x, y, WIDGET_WIDTH, 20).tooltip(tooltip).build();
			button.active = false;
			return button;
		}

		if (setting instanceof BooleanSetting toggle) {
			return CycleButton.onOffBuilder(toggle.get())
				.withTooltip(value -> tooltip)
				.create(x, y, WIDGET_WIDTH, 20, setting.label(), (button, value) -> toggle.set(value));
		}

		if (setting instanceof ModeSetting mode) {
			return CycleButton.<String>builder(value -> Component.translatable("cafeteria.mode." + value))
				.withValues(mode.options())
				.withInitialValue(mode.get())
				.withTooltip(value -> tooltip)
				.create(x, y, WIDGET_WIDTH, 20, setting.label(), (button, value) -> mode.set(value));
		}

		if (setting instanceof NumberSetting number) {
			NumberSlider slider = new NumberSlider(x, y, number);
			slider.setTooltip(tooltip);
			return slider;
		}

		if (setting instanceof TextSetting text) {
			EditBox box = new EditBox(font, x, y, WIDGET_WIDTH, 20, setting.label());
			box.setMaxLength(text.maxLength());
			box.setValue(text.get());
			box.setHint(setting.label().copy().withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
			box.setResponder(text::set);
			box.setTooltip(tooltip);
			return box;
		}

		if (setting instanceof ColorSetting color) {
			ColorButton button = new ColorButton(x, y, color);
			button.setTooltip(tooltip);
			return button;
		}

		throw new IllegalStateException("위젯이 없는 설정 종류: " + setting.getClass().getName());
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		// 1.20.1 의 Screen.render 는 위젯만 그리고 배경은 그리지 않는다. 1.21.4 처럼 배경을 먼저 그린다.
		renderBackground(graphics);
		super.render(graphics, mouseX, mouseY, partialTick);
		graphics.drawCenteredString(font, title, width / 2, 18, 0xFFFFFFFF);
		graphics.drawCenteredString(font, module.description(), width / 2, 32, 0xFFA0A0A0);
		// 상태는 버튼을 누른 결과로 바뀔 수 있으므로 그릴 때마다 다시 구한다.
		Component status = module.status();

		if (status != null) {
			graphics.drawCenteredString(font, status, width / 2, statusY, 0xFFA0A0A0);
		}
	}

	/** 모듈을 켜고 끄는 버튼 (게임 테스트용). */
	public CycleButton<Boolean> enabledButton() {
		return enabledButton;
	}

	/** 그 설정의 위젯. 없으면 null. (게임 테스트용) */
	public AbstractWidget settingWidget(String settingId) {
		return settingWidgets.get(settingId);
	}

	@Override
	public void onClose() {
		ConfigManager.save();
		minecraft.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private static class NumberSlider extends AbstractSliderButton {
		private final NumberSetting setting;

		NumberSlider(int x, int y, NumberSetting setting) {
			super(x, y, WIDGET_WIDTH, 20, Component.empty(), (setting.get() - setting.min()) / (setting.max() - setting.min()));
			this.setting = setting;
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

		ColorButton(int x, int y, ColorSetting setting) {
			super(x, y, WIDGET_WIDTH, 20, setting.label());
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
