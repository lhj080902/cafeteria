package io.github.lhj080902.cafeteria.gui;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.config.ConfigManager;
import io.github.lhj080902.cafeteria.module.MacroModule;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/**
 * 매크로 편집 화면. 한 줄에 매크로 하나: [키] [보낼 채팅·명령어] [삭제].
 * 키 버튼을 누른 뒤 아무 키나 누르면 그 키로 정해지고, Esc 를 누르면 키가 비워진다. 줄이 화면보다 많으면 휠로 내린다.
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
			text.setResponder(value -> macro.text = value);
			addRenderableWidget(text);
			addRenderableWidget(Button.builder(Component.translatable("cafeteria.macro.delete"), button -> {
				macros().remove(index);
				listening = -1;
				rebuildWidgets();
			}).bounds(left + KEY_WIDTH + TEXT_WIDTH + GAP * 2, y, DELETE_WIDTH, 20).build());
		}

		int buttonY = height - 28;
		Button add = addRenderableWidget(Button.builder(Component.translatable("cafeteria.macro.add"), button -> {
			macros().add(new MacroModule.Macro(GLFW.GLFW_KEY_UNKNOWN, ""));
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

		int key = macros().get(index).key;
		return key == GLFW.GLFW_KEY_UNKNOWN ? Component.translatable("cafeteria.macro.no_key") : InputConstants.Type.KEYSYM.getOrCreate(key).getDisplayName();
	}

	/** 줄의 키 버튼을 누른 것처럼 키를 기다리게 한다 (게임 테스트용). */
	public void listen(int index) {
		listening = index;
		rebuildWidgets();
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (listening >= 0 && listening < macros().size()) {
			macros().get(listening).key = keyCode == GLFW.GLFW_KEY_ESCAPE ? GLFW.GLFW_KEY_UNKNOWN : keyCode;
			listening = -1;
			rebuildWidgets();
			return true;
		}

		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		int next = Mth.clamp(firstRow - (int) Math.signum(scrollY), 0, Math.max(0, macros().size() - visibleRows()));

		if (next != firstRow) {
			firstRow = next;
			rebuildWidgets();
		}

		return true;
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		graphics.drawCenteredString(font, title, width / 2, 12, 0xFFFFFFFF);
		graphics.drawCenteredString(font, Component.translatable("cafeteria.macro.help"), width / 2, 24, 0xFFA0A0A0);

		if (macros().isEmpty()) {
			graphics.drawCenteredString(font, Component.translatable("cafeteria.macro.empty"), width / 2, TOP + 6, 0xFF808080);
		}
	}

	@Override
	public void onClose() {
		ConfigManager.save();
		minecraft.setScreen(parent);
	}
}
