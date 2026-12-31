package io.github.lhj080902.cafeteria.gui;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.lhj080902.cafeteria.KeyState;
import io.github.lhj080902.cafeteria.compat.BaseWidget;
import io.github.lhj080902.cafeteria.compat.Canvas;
import io.github.lhj080902.cafeteria.compat.Click;
import io.github.lhj080902.cafeteria.compat.Game;
import io.github.lhj080902.cafeteria.compat.KeyPress;
import io.github.lhj080902.cafeteria.compat.Keys;
import io.github.lhj080902.cafeteria.compat.Widgets;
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
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

/**
 * 모듈 하나의 세부 설정 화면. 한 줄에 설정 하나: 왼쪽에 이름(흰 글자)과 설명(흐린 글자, 두 줄까지), 오른쪽 열 끝에 값을 바꾸는 부품.
 * 부품: 켜고 끄는 것은 스위치, 선택지는 "◀ 값 ▶"(ModeButton), 숫자는 슬라이더, 색은 색 칸, 글자는 둘째 줄 전체 폭의 글자칸.
 * 기본값과 다른 설정은 부품 바로 왼쪽에 그 값만 되돌리는 [R] 버튼이 보인다 (글자 설정은 첫 줄 오른쪽 끝).
 * 두 줄을 넘는 설명은 둘째 줄을 … 로 끝내고, 그 줄에 커서를 올리면 전체 설명이 툴팁으로 뜬다.
 * 키가 있는 모듈은 맨 위가 키 줄이다: 버튼을 누르고 새 키를 누르면 조작 설정의 그 키가 바뀐다 (같은 키 설정이라 어느 쪽에서 바꿔도 같다).
 * Esc 는 키 없음, 마우스는 가운데·엄지 버튼만 (왼쪽·오른쪽 클릭은 기다리기를 그만두고 평소처럼 누른다).
 * 다른 키 설정과 겹치면 그 판의 바닐라 조작 설정과 같은 모양([ ] 로 감싸고 1.x 는 빨강, 26.x 는 노랑. 그 안의 키 이름은 흰색)으로 표시한다.
 * 겹침의 기준은 1.21.4 와 같아서 26.x 바닐라와 달리 두 키가 다 기본값이어도 겹침이고(두 모듈을 다 켜면 기본 키끼리 실제로 부딪친다),
 * F3 과 함께 누르는 디버그 키(26.x)는 겹침이 아니다 (refreshKeyButton).
 * 설정 아래에는 가는 선 뒤에 모듈의 동작 버튼이 글자 폭대로 흘러 놓이고, 그 아래에 상태 글이 두 줄까지 있다.
 */
public class ModuleSettingsScreen extends PanelScreen {
	/** 키 줄의 이름 (settingWidget, resetButton, rowBounds 에 설정 id 대신 준다). */
	public static final String KEY = "key";
	/** 되돌리기 버튼의 폭과 부품 사이의 틈. */
	private static final int RESET_WIDTH = 16;
	private static final int RESET_GAP = 2;
	/** 오른쪽 열(값을 바꾸는 부품)의 폭. 스위치는 제 폭이고 오른쪽 끝을 맞춘다. */
	private static final int CONTROL_WIDTH = 110;
	/** 줄 높이: 설명이 한 줄이면 24, 두 줄이면 36. 글자 설정은 글자칸 줄(24)이 더 붙는다. */
	private static final int SHORT_ROW = 24;
	private static final int TALL_ROW = 36;
	/** 동작 버튼: 글자 양옆의 여백과 버튼 사이의 틈. */
	private static final int ACTION_PADDING = 8;
	private static final int ACTION_GAP = 4;
	private static final int SEPARATOR_COLOR = 0x33FFFFFF;

	/** 설정 줄 하나. top·height 는 본문 맨 위에서 잰 픽셀이고, 툴팁은 설명을 잘랐을 때만 있다. */
	private record Row(String name, List<String> description, String tooltip, int top, int height, AbstractWidget widget, Button reset, BooleanSupplier isDefault) {
	}

	private final Module module;
	private final Map<String, Row> rows = new LinkedHashMap<>();
	private int left;
	private int controlRight;
	/** 동작 위 구분선의 자리 (본문 맨 위에서). 없으면 -1. */
	private int separatorTop = -1;
	/** 상태 글 첫 줄의 자리 (본문 맨 위에서). */
	private int statusTop;
	private SwitchButton enabledButton;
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
	protected int maxPanelWidth() {
		return 420;
	}

	@Override
	protected int maxPanelHeight() {
		return 300;
	}

	@Override
	protected void initBody(int left, int width) {
		this.left = left;
		controlRight = left + width;
		rows.clear();
		keyButton = null;
		separatorTop = -1;
		int top = 0;
		KeyMapping key = module.keyMapping();

		// 키가 있는 모듈은 맨 위가 키 줄이다.
		if (key != null) {
			keyButton = Button.builder(Component.empty(), button -> {
				listening = true;
				refreshKeyButton();
			}).bounds(0, 0, CONTROL_WIDTH, 20).build();
			Component defaultKey = key.getDefaultKey().equals(InputConstants.UNKNOWN) ? Component.translatable("cafeteria.macro.no_key") : key.getDefaultKey().getDisplayName();
			top = addRow(KEY, Component.translatable("cafeteria.screen.key_row"), Component.translatable("cafeteria.screen.key_row.desc"), top, keyButton, false,
				defaultKey, key::isDefault, () -> setKey(key, key.getDefaultKey()));
			refreshKeyButton();
		}

		for (Setting<?> setting : module.settings()) {
			boolean text = setting instanceof TextSetting && !setting.unavailable();
			top = addRow(setting.id(), setting.label(), Component.translatable("cafeteria.setting." + setting.id() + ".desc"), top, createWidget(setting, width), text,
				setting.defaultText(), setting::isDefault, setting::reset);
		}

		// 동작 버튼: 설정이 위에 있으면 가는 선 뒤에, 글자 폭대로 왼쪽부터 흘려 놓는다.
		List<ModuleAction> actions = module.actions();

		if (!actions.isEmpty()) {
			if (top > 0) {
				separatorTop = top + 5;
				top += UNIT;
			}

			int x = left;
			Component again = Component.translatable("cafeteria.screen.reset_again");

			for (ModuleAction action : actions) {
				int textWidth = Math.max(font.width(action.label()), action.confirm() ? font.width(again) : 0);
				int buttonWidth = Math.min(width, textWidth + ACTION_PADDING * 2);

				if (x > left && x + buttonWidth > controlRight) {
					x = left;
					top += ROW;
				}

				Runnable press = () -> {
					action.run().run();
					// 동작이 설정값을 바꿨을 수 있으므로(예: 시계 기본 형식) 위젯을 다시 만든다. 다른 화면으로 넘어갔으면 그대로 둔다.
					if (Game.screen() == this) {
						rebuildWidgets();
					}
				};
				addToBodyAt(0, top, action.confirm()
					? new ConfirmButton(x, 0, buttonWidth, 20, action.label(), again, press)
					: Button.builder(action.label(), button -> press.run()).bounds(x, 0, buttonWidth, 20).build());
				x += buttonWidth + ACTION_GAP;
			}

			top += ROW;
		}

		// 상태 글: 지금 줄 수(두 줄까지)만큼 자리를 잡는다. 버튼을 누르면 화면을 다시 만들므로 그때 다시 잰다.
		statusTop = top + 1;
		Component status = module.status();

		if (status != null) {
			useHeight(statusTop + Math.min(2, font.split(status, width).size()) * 10);
		}
	}

	/**
	 * 설정 줄 하나를 top 에 놓고 다음 줄의 top 을 돌려준다. below 면 부품(글자칸)이 이름·설명 아래의 둘째 줄에 전체 폭으로 놓이고 [R] 은 첫 줄 오른쪽 끝이다.
	 * 아니면 부품은 오른쪽 열 끝에 줄의 세로 가운데로, [R] 은 부품 바로 왼쪽이다. [R] 은 reset 을 하고 화면을 다시 만든다.
	 */
	private int addRow(String id, Component name, Component description, int top, AbstractWidget widget, boolean below, Component defaultText, BooleanSupplier isDefault, Runnable reset) {
		int textWidth = (below ? controlRight - RESET_WIDTH : controlRight - CONTROL_WIDTH - RESET_WIDTH - RESET_GAP) - GAP - left;
		List<String> lines = new ArrayList<>();
		font.split(description, textWidth).forEach(line -> lines.add(plain(line)));
		String tooltip = null;

		if (lines.size() > 2) {
			tooltip = description.getString();
			lines.set(1, font.plainSubstrByWidth(lines.get(1), textWidth - font.width("…")).stripTrailing() + "…");
			lines.subList(2, lines.size()).clear();
		}

		int textHeight = lines.size() >= 2 ? TALL_ROW : SHORT_ROW;
		int height = textHeight + (below ? SHORT_ROW : 0);
		int controlTop = below ? top + textHeight : top + (textHeight - widget.getHeight()) / 2;
		widget.setX(below ? left : controlRight - widget.getWidth());
		int resetX = below ? controlRight - RESET_WIDTH : widget.getX() - RESET_GAP - RESET_WIDTH;
		Button button = Button.builder(Component.literal("R"), pressed -> {
			reset.run();
			rebuildWidgets();
			// 누른 버튼은 사라지므로 초점은 되돌린 위젯이 받는다.
			setFocused(settingWidget(id));
		}).bounds(resetX, 0, RESET_WIDTH, 20).tooltip(Tooltip.create(Component.translatable("cafeteria.screen.reset_value", defaultText))).build();
		addToBodyAt(0, controlTop, widget);
		addToBodyAt(0, below ? top + 2 : controlTop, button);
		useHeight(top + height);
		rows.put(id, new Row(CafeteriaScreen.ellipsize(font, name.getString(), textWidth), lines, tooltip, top, height, widget, button, isDefault));
		return top + height;
	}

	/** 글자 조각의 글 (모양은 버린다). */
	private static String plain(FormattedCharSequence line) {
		StringBuilder text = new StringBuilder();
		line.accept((index, style, codePoint) -> {
			text.appendCodePoint(codePoint);
			return true;
		});
		return text.toString();
	}

	/** [R] 은 그 설정이 기본값과 다를 때만 보인다. */
	@Override
	protected boolean shownInBody(AbstractWidget widget) {
		for (Row row : rows.values()) {
			if (row.reset() == widget) {
				return !row.isDefault().getAsBoolean();
			}
		}

		return true;
	}

	/** 제목 줄 오른쪽에 이 기능을 켜고 끄는 스위치, 아래 줄에 [기본값으로] (한 번 더 눌러야 한다) 와 [완료]. */
	@Override
	protected void initFixed(int left, int right, int titleY, int footerY) {
		enabledButton = addRenderableWidget(new SwitchButton(0, titleY - 2, Component.translatable("cafeteria.screen.module_enabled"), module.isSwitchedOn(), value -> {
			module.setEnabled(value);
			ConfigManager.save();
			// 키 겹침 표시는 모듈이 켜져 있는지에 따라 달라질 수 있다 (KeyState#overlapAllowed).
			refreshKeyButton();
		}));
		enabledButton.setX(right - enabledButton.getWidth());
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

	/** 키 버튼의 글자와 툴팁을 지금 키에 맞춘다: "키: Y", 기다리는 중이면 "키: > 키·버튼 입력 <", 겹치면 "[ Y ]" (conflicting) 와 겹친 키 설정 이름. */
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
			// 1.21.4 바닐라 조작 설정(KeyBindsList)과 같은 기준: 같은 키를 쓰는 다른 키 설정의 이름을 모두 적는다.
			// 프리룩·핫바 빠른 변경은 둘 다 켜져 있을 때만 (KeyState#overlapAllowed), F3 과 함께 누르는 디버그 키(26.x)는 빼고 (Keys#isDebugCombo).
			for (KeyMapping other : minecraft.options.keyMappings) {
				if (other != key && key.same(other) && !KeyState.overlapAllowed(key, other) && !Keys.isDebugCombo(other)) {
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

	/** 다른 것과 겹치는 키의 글자: 그 판의 바닐라 조작 설정처럼 [ ] 로 감싼다 (1.x 는 빨강, 26.x 는 노랑. Keys.CONFLICT). */
	static Component conflicting(Component key) {
		return Component.literal("[ ").append(key.copy().withStyle(ChatFormatting.WHITE)).append(" ]").withStyle(Keys.CONFLICT);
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
	protected boolean keyDown(KeyPress key) {
		if (listening && module.keyMapping() != null) {
			setKey(module.keyMapping(), key.isEscape() ? InputConstants.UNKNOWN : key.key());
			return true;
		}

		return super.keyDown(key);
	}

	@Override
	protected boolean mouseDown(Click click) {
		// 선택지 버튼은 누른 자리(왼쪽 16px 이면 앞 값)를 누르기 전에 알려 준다. 본문 밖(잘려 안 보이는 부분)은 눌리지 않으므로 알리지 않는다.
		int[] body = bodyBounds();
		boolean inBody = click.y() >= body[1] && click.y() < body[1] + body[3];

		for (GuiEventListener child : children()) {
			if (child instanceof ModeButton mode) {
				mode.aim(inBody && Widgets.visible(mode) && click.x() >= mode.getX() && click.x() < mode.getX() + mode.getWidth()
					&& click.y() >= mode.getY() && click.y() < mode.getY() + mode.getHeight() ? click.x() : Double.MAX_VALUE);
			}
		}

		if (listening && module.keyMapping() != null) {
			if (MacroModule.isMacroMouseButton(click.button())) {
				setKey(module.keyMapping(), Keys.mouse(click.button()));
				return true;
			}

			// 왼쪽·오른쪽 클릭은 키로 정하지 않고 기다리기를 그만둔다. 누른 곳은 평소처럼 눌린다 (키 버튼이면 다시 기다린다).
			listening = false;
			refreshKeyButton();
		}

		return super.mouseDown(click);
	}

	/**
	 * 설정 종류에 맞는 부품을 만든다 (자리는 addRow 가 정한다). width 는 본문 폭이고 글자칸만 쓴다.
	 * 설명은 줄에 적혀 있으므로 부품에는 툴팁을 달지 않는다.
	 */
	private AbstractWidget createWidget(Setting<?> setting, int width) {
		// 이 판의 게임에 없는 기능의 설정 (1.20.1 의 메뉴 흐림, Setting#unavailable): 누를 수 없는 칸에 "1.20.1 에서는 쓸 수 없음". 값은 바꾸지 않는다.
		if (setting.unavailable()) {
			BaseWidget.Pressable unavailable = new BaseWidget.Pressable(0, 0, CONTROL_WIDTH, 20,
				CommonComponents.optionNameValue(setting.label(), Component.translatable("cafeteria.unavailable"))) {
				@Override
				protected void press() {
				}

				@Override
				protected void drawButton(Canvas canvas, int mouseX, int mouseY) {
					canvas.fill(getX(), getY(), getX() + getWidth(), getY() + getHeight(), Palette.CARD);
					String text = CafeteriaScreen.ellipsize(font, Component.translatable("cafeteria.unavailable").getString(), getWidth() - 8);
					canvas.text(font, text, getX() + (getWidth() - font.width(text)) / 2, getY() + 6, Palette.DIM_TEXT, false);
				}

				@Override
				protected void updateWidgetNarration(NarrationElementOutput output) {
					defaultButtonNarrationText(output);
				}
			};
			unavailable.active = false;
			return unavailable;
		}

		if (setting instanceof BooleanSetting toggle) {
			return new SwitchButton(0, 0, setting.label(), toggle.get(), toggle::set);
		}

		if (setting instanceof ModeSetting mode) {
			return new ModeButton(0, 0, CONTROL_WIDTH, mode, () -> {
			});
		}

		if (setting instanceof NumberSetting number) {
			return new NumberSlider(0, CONTROL_WIDTH, number);
		}

		if (setting instanceof TextSetting text) {
			EditBox box = new EditBox(font, 0, 0, width, 20, setting.label());
			box.setMaxLength(text.maxLength());
			box.setValue(text.get());
			box.setHint(setting.label().copy().withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
			box.setResponder(text::set);
			return box;
		}

		if (setting instanceof ColorSetting color) {
			return new ColorButton(0, CONTROL_WIDTH, color);
		}

		throw new IllegalStateException("위젯이 없는 설정 종류: " + setting.getClass().getName());
	}

	/** 줄의 바탕(커서가 올라간 줄), 이름과 설명, 동작 위의 가는 선, 상태 글. 잘린 설명은 그 줄에 커서를 올리면 전체가 툴팁으로 뜬다. */
	@Override
	protected void drawBody(Canvas canvas, int mouseX, int mouseY, float partial) {
		for (Row row : rows.values()) {
			int y = bodyY(row.top());

			if (mouseX >= left - 4 && mouseX < controlRight + 4 && mouseY >= y && mouseY < y + row.height()) {
				canvas.fill(left - 4, y, controlRight + 4, y + row.height(), Palette.ROW_HOVER);

				if (row.tooltip() != null && !row.widget().isMouseOver(mouseX, mouseY)) {
					tooltip(canvas, font.split(Component.literal(row.tooltip()), 240), mouseX, mouseY);
				}
			}

			canvas.text(font, row.name(), left, y + 3, 0xFFFFFFFF);

			for (int i = 0; i < row.description().size(); i++) {
				canvas.text(font, row.description().get(i), left, y + 13 + i * 10, Palette.DIM_TEXT, false);
			}
		}

		if (separatorTop >= 0) {
			canvas.fill(left, bodyY(separatorTop), controlRight, bodyY(separatorTop) + 1, SEPARATOR_COLOR);
		}

		// 상태는 버튼을 누른 결과로 바뀔 수 있으므로 그릴 때마다 다시 구한다.
		Component status = module.status();

		if (status != null) {
			List<FormattedCharSequence> lines = font.split(status, controlRight - left);

			for (int i = 0; i < Math.min(2, lines.size()); i++) {
				canvas.text(font, lines.get(i), left, bodyY(statusTop) + i * 10, Palette.DIM_TEXT, false);
			}
		}
	}

	/** 모듈을 켜고 끄는 스위치 (게임 테스트용). */
	public SwitchButton enabledButton() {
		return enabledButton;
	}

	/** 그 설정(또는 KEY)의 부품. 없으면 null. */
	public AbstractWidget settingWidget(String id) {
		Row row = rows.get(id);
		return row == null ? null : row.widget();
	}

	/** 그 설정(또는 KEY)의 되돌리기 버튼. 기본값이면 보이지 않는다. (게임 테스트용) */
	public Button resetButton(String id) {
		return rows.get(id).reset();
	}

	/** 그 설정(또는 KEY) 줄 {x, y, 폭, 높이} (지금 스크롤에서). 없으면 null. (게임 테스트용) */
	public int[] rowBounds(String id) {
		Row row = rows.get(id);
		return row == null ? null : new int[] {left, bodyY(row.top()), controlRight - left, row.height()};
	}

	/** 오른쪽 열의 끝 x. 모든 부품의 오른쪽 끝이다. (게임 테스트용) */
	public int controlRight() {
		return controlRight;
	}

	/** 그 줄에 적은 이름과 설명 줄들. 없으면 null. (게임 테스트용) */
	public List<String> rowText(String id) {
		Row row = rows.get(id);

		if (row == null) {
			return null;
		}

		List<String> text = new ArrayList<>();
		text.add(row.name());
		text.addAll(row.description());
		return text;
	}

	/** 그 줄에 커서를 올리면 뜨는 툴팁의 글 (설명을 잘랐을 때만). (게임 테스트용) */
	public String rowTooltip(String id) {
		Row row = rows.get(id);
		return row == null ? null : row.tooltip();
	}

	/** 그린 구분선 수. (게임 테스트용) */
	public int separators() {
		return separatorTop >= 0 ? 1 : 0;
	}

	/** 동작 위 구분선의 y. 없으면 -1. (게임 테스트용) */
	public int separatorY() {
		return separatorTop >= 0 ? bodyY(separatorTop) : -1;
	}

	/** 상태 글 첫 줄의 y. 상태가 없으면 -1. (게임 테스트용) */
	public int statusY() {
		return module.status() != null ? bodyY(statusTop) : -1;
	}

	/**
	 * 숫자 설정의 슬라이더. 값을 위에 적고 막대는 그 아래에 따로 그려서 손잡이가 글자를 가리지 않는다 (이름은 줄에 적는다).
	 * 휠 한 칸과 좌우 방향키 한 번에 한 단위, Shift 를 누른 방향키로 열 단위 움직인다.
	 */
	private class NumberSlider extends BaseWidget.Slider {
		/** 바닐라가 마우스 위치를 값으로 바꿀 때 쓰는 양쪽 여백 (손잡이 폭의 절반). */
		private static final int BAR_MARGIN = 4;

		private final NumberSetting setting;

		NumberSlider(int x, int width, NumberSetting setting) {
			super(x, 0, width, 20, Component.empty(), (setting.get() - setting.min()) / (setting.max() - setting.min()));
			this.setting = setting;
			updateMessage();
		}

		@Override
		protected void drawSlider(Canvas canvas, int mouseX, int mouseY) {
			canvas.fill(getX(), getY(), getX() + width, getY() + height, Widgets.highlighted(this) ? Palette.CARD_HOVER : Palette.CARD);
			// 이름은 줄에 적혀 있으므로 값만 가운데에.
			canvas.text(font, setting.format(), getX() + (width - font.width(setting.format())) / 2, getY() + 3, 0xFFFFFFFF);

			int left = getX() + BAR_MARGIN;
			int handle = left + (int) Math.round(value * (width - BAR_MARGIN * 2));
			canvas.fill(left, getY() + 15, left + width - BAR_MARGIN * 2, getY() + 17, Palette.SWITCH_OFF);
			canvas.fill(left, getY() + 15, handle, getY() + 17, Palette.ACCENT);
			canvas.fill(handle - 2, getY() + 13, handle + 2, getY() + 19, 0xFFFFFFFF);
		}

		@Override
		protected boolean wheel(double mouseX, double mouseY, double amount) {
			move((int) Math.signum(amount));
			return true;
		}

		@Override
		protected boolean keyDown(KeyPress key) {
			if (key.is(Keys.LEFT) || key.is(Keys.RIGHT)) {
				move((key.is(Keys.RIGHT) ? 1 : -1) * (key.shift() ? 10 : 1));
				return true;
			}

			return super.keyDown(key);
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

	/** 누르면 사용자 지정 색상 화면(ColorPickerScreen)을 여는 칸. 왼쪽에 #RRGGBB, 오른쪽에 현재 색을 네모로 보여 준다. */
	private static class ColorButton extends BaseWidget.Pressable {
		private final ColorSetting setting;

		ColorButton(int x, int width, ColorSetting setting) {
			super(x, 0, width, 20, setting.label());
			this.setting = setting;
		}

		@Override
		protected void press() {
			Game.setScreen(new ColorPickerScreen(Game.screen(), setting));
		}

		@Override
		protected void drawButton(Canvas canvas, int mouseX, int mouseY) {
			canvas.fill(getX(), getY(), getX() + getWidth(), getY() + getHeight(), Widgets.highlighted(this) ? Palette.CARD_HOVER : Palette.CARD);
			canvas.text(Minecraft.getInstance().font, String.format("#%06X", setting.get() & 0xFFFFFF), getX() + 6, getY() + 6, 0xFFFFFFFF);
			int x = getX() + getWidth() - 16;
			int y = getY() + 5;
			canvas.fill(x - 1, y - 1, x + 11, y + 11, 0xFF000000);
			canvas.fill(x, y, x + 10, y + 10, setting.get() | 0xFF000000);
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
			defaultButtonNarrationText(output);
		}
	}
}
