package io.github.lhj080902.cafeteria.module;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.gui.MacroScreen;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * 매크로. 키 하나에 채팅이나 명령어를 묶어 두고, 게임 중(열린 화면이 없을 때) 그 키를 누르면 보낸다.
 * 슬래시(/)로 시작하면 명령어, 아니면 채팅이다. 목록은 설정 화면의 "매크로 편집"(MacroScreen)에서 고친다.
 * 키 입력은 KeyboardHandlerMixin 이, 마우스 버튼(가운데·엄지 버튼)은 MouseHandlerMixin 이 바닐라 키 설정과 상관없이 직접 넘겨 주므로,
 * 다른 키 설정과 같은 키를 써도 보낸다.
 */
public class MacroModule extends Module {
	public static final int MAX_MACROS = 20;
	/** 채팅과 명령어의 최대 길이 (바닐라와 같다). */
	public static final int MAX_LENGTH = 256;

	/** 조합 키로 보는 수정 키: Ctrl, Shift, Alt. */
	public static final int MODIFIER_MASK = GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SHIFT | GLFW.GLFW_MOD_ALT;

	/**
	 * key 는 GLFW 키 번호(정하지 않았으면 GLFW_KEY_UNKNOWN), mouse 가 참이면 GLFW 마우스 버튼 번호다.
	 * modifiers 는 함께 누를 Ctrl·Shift·Alt (GLFW_MOD_* 비트).
	 */
	public static final class Macro {
		public int key;
		public boolean mouse;
		public int modifiers;
		public String text;

		public Macro(int key, String text) {
			this(key, 0, text);
		}

		public Macro(int key, int modifiers, String text) {
			this(key, false, modifiers, text);
		}

		public Macro(int key, boolean mouse, int modifiers, String text) {
			this.key = key;
			this.mouse = mouse && isMacroMouseButton(key);
			this.modifiers = modifiers & MODIFIER_MASK;
			this.text = text;
		}

		/** Ctrl + Shift + F 처럼 보여 줄 이름. */
		public Component keyName() {
			MutableComponent name = Component.empty();

			if ((modifiers & GLFW.GLFW_MOD_CONTROL) != 0) {
				name.append("Ctrl + ");
			}

			if ((modifiers & GLFW.GLFW_MOD_SHIFT) != 0) {
				name.append("Shift + ");
			}

			if ((modifiers & GLFW.GLFW_MOD_ALT) != 0) {
				name.append("Alt + ");
			}

			return name.append(inputKey().getDisplayName());
		}

		private InputConstants.Key inputKey() {
			return (mouse ? InputConstants.Type.MOUSE : InputConstants.Type.KEYSYM).getOrCreate(key);
		}
	}

	/** 매크로로 쓸 수 있는 마우스 버튼: 가운데(2)와 엄지 버튼 등(3~7). 왼쪽·오른쪽 버튼은 공격·사용과 겹쳐서 쓰지 않는다. */
	public static boolean isMacroMouseButton(int button) {
		return button >= GLFW.GLFW_MOUSE_BUTTON_MIDDLE && button <= GLFW.GLFW_MOUSE_BUTTON_LAST;
	}

	/** 수정 키(Ctrl·Shift·Alt) 자체인지. 이 키들은 조합의 일부라서 혼자서는 매크로 키가 되지 않는다. */
	public static boolean isModifierKey(int keyCode) {
		return keyCode == GLFW.GLFW_KEY_LEFT_CONTROL || keyCode == GLFW.GLFW_KEY_RIGHT_CONTROL
			|| keyCode == GLFW.GLFW_KEY_LEFT_SHIFT || keyCode == GLFW.GLFW_KEY_RIGHT_SHIFT
			|| keyCode == GLFW.GLFW_KEY_LEFT_ALT || keyCode == GLFW.GLFW_KEY_RIGHT_ALT;
	}

	/**
	 * 지금 눌린 Ctrl·Shift·Alt. 키 이벤트의 modifiers 에 더해, 그 정보가 비어 오는 경우(다른 모드가 키 이벤트를 다시 보낼 때 등)를
	 * 위해 키가 눌려 있는지도 직접 본다.
	 */
	public static int currentModifiers(int modifiers) {
		int result = modifiers & MODIFIER_MASK;

		if (Screen.hasControlDown()) {
			result |= GLFW.GLFW_MOD_CONTROL;
		}

		if (Screen.hasShiftDown()) {
			result |= GLFW.GLFW_MOD_SHIFT;
		}

		if (Screen.hasAltDown()) {
			result |= GLFW.GLFW_MOD_ALT;
		}

		return result;
	}

	private final List<Macro> macros = new ArrayList<>();

	public MacroModule() {
		super("macro", true);
	}

	/** 모드 설정 화면의 키 버튼이 바꾸는 키. */
	@Override
	public KeyMapping keyMapping() {
		return CafeteriaClient.macroKey;
	}

	public List<Macro> macros() {
		return macros;
	}

	/** 이 매크로와 함께 눌리는 것들의 이름: 키와 조합이 같은 다른 매크로, 그리고 조합 없이 쓴 키라면 같은 키를 쓰는 조작 설정의 키. */
	public List<Component> conflictsOf(Macro macro) {
		List<Component> others = new ArrayList<>();

		if (macro.key == GLFW.GLFW_KEY_UNKNOWN) {
			return others;
		}

		for (Macro other : macros) {
			if (other != macro && other.key == macro.key && other.mouse == macro.mouse && other.modifiers == macro.modifiers) {
				others.add(Component.translatable("cafeteria.macro.other", other.text));
			}
		}

		if (macro.modifiers == 0) {
			for (KeyMapping mapping : Minecraft.getInstance().options.keyMappings) {
				if (KeyBindingHelper.getBoundKeyOf(mapping).equals(macro.inputKey())) {
					others.add(Component.translatable(mapping.getName()));
				}
			}
		}

		return others;
	}

	@Override
	public List<ModuleAction> actions() {
		return List.of(new ModuleAction("macro_edit", () -> Minecraft.getInstance().setScreen(new MacroScreen(Minecraft.getInstance().screen))));
	}

	@Override
	public Component status() {
		return Component.translatable("cafeteria.macro.count", macros.size());
	}

	/** 키를 눌렀다 (KeyboardHandlerMixin 이 부른다). 게임 중이면 그 키와 Ctrl·Shift·Alt 조합이 정확히 맞는 매크로를 모두 보낸다. */
	public void onKeyPressed(Minecraft minecraft, int keyCode, int modifiers) {
		if (!isEnabled() || keyCode == GLFW.GLFW_KEY_UNKNOWN || isModifierKey(keyCode) || minecraft.player == null || minecraft.screen != null) {
			return;
		}

		int held = currentModifiers(modifiers);

		for (Macro macro : List.copyOf(macros)) {
			if (!macro.mouse && macro.key == keyCode && macro.modifiers == held) {
				send(minecraft, macro.text);
			}
		}
	}

	/** 마우스 버튼을 눌렀다 (MouseHandlerMixin 이 부른다). 게임 중이면 그 버튼과 Ctrl·Shift·Alt 조합이 맞는 매크로를 모두 보낸다. */
	public void onMousePressed(Minecraft minecraft, int button, int modifiers) {
		if (!isEnabled() || !isMacroMouseButton(button) || minecraft.player == null || minecraft.screen != null) {
			return;
		}

		int held = currentModifiers(modifiers);

		for (Macro macro : List.copyOf(macros)) {
			if (macro.mouse && macro.key == button && macro.modifiers == held) {
				send(minecraft, macro.text);
			}
		}
	}

	/** 채팅 또는 명령어 하나를 보낸다. 빈 글자는 보내지 않는다. */
	public static void send(Minecraft minecraft, String text) {
		String message = text == null ? "" : text.strip();

		if (message.isEmpty() || minecraft.player == null) {
			return;
		}

		if (message.length() > MAX_LENGTH) {
			message = message.substring(0, MAX_LENGTH);
		}

		if (message.startsWith("/")) {
			minecraft.player.connection.sendCommand(message.substring(1));
		} else {
			minecraft.player.connection.sendChat(message);
		}
	}

	@Override
	public JsonObject toJson() {
		JsonObject json = super.toJson();
		JsonArray list = new JsonArray();

		for (Macro macro : macros) {
			JsonObject entry = new JsonObject();
			entry.addProperty("key", macro.key);

			if (macro.mouse) {
				entry.addProperty("mouse", true);
			}

			entry.addProperty("modifiers", macro.modifiers);
			entry.addProperty("text", macro.text);
			list.add(entry);
		}

		json.add("macros", list);
		return json;
	}

	@Override
	public void fromJson(JsonObject json) {
		super.fromJson(json);
		macros.clear();
		JsonElement list = json.get("macros");

		if (list == null || !list.isJsonArray()) {
			return;
		}

		for (JsonElement element : list.getAsJsonArray()) {
			if (macros.size() >= MAX_MACROS || !element.isJsonObject()) {
				continue;
			}

			JsonObject entry = element.getAsJsonObject();
			JsonElement key = entry.get("key");
			JsonElement text = entry.get("text");
			JsonElement mods = entry.get("modifiers");
			int modifiers = mods != null && mods.isJsonPrimitive() && mods.getAsJsonPrimitive().isNumber() ? mods.getAsInt() : 0;
			int code = key != null && key.isJsonPrimitive() && key.getAsJsonPrimitive().isNumber() ? key.getAsInt() : GLFW.GLFW_KEY_UNKNOWN;
			JsonElement mouse = entry.get("mouse");
			boolean isMouse = mouse != null && mouse.isJsonPrimitive() && mouse.getAsJsonPrimitive().isBoolean() && mouse.getAsBoolean();
			String value = text != null && text.isJsonPrimitive() ? text.getAsString() : "";
			macros.add(new Macro(code, isMouse, modifiers, value.length() > MAX_LENGTH ? value.substring(0, MAX_LENGTH) : value));
		}
	}
}
