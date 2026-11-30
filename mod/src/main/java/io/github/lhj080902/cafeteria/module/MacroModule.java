package io.github.lhj080902.cafeteria.module;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.github.lhj080902.cafeteria.gui.MacroScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * 매크로. 키 하나에 채팅이나 명령어를 묶어 두고, 게임 중(열린 화면이 없을 때) 그 키를 누르면 보낸다.
 * 슬래시(/)로 시작하면 명령어, 아니면 채팅이다. 목록은 설정 화면의 "매크로 편집"(MacroScreen)에서 고친다.
 * 키 입력은 KeyboardHandlerMixin 이 바닐라 키 설정과 상관없이 직접 넘겨 주므로, 다른 키 설정과 같은 키를 써도 보낸다.
 */
public class MacroModule extends Module {
	public static final int MAX_MACROS = 20;
	/** 채팅과 명령어의 최대 길이 (바닐라와 같다). */
	public static final int MAX_LENGTH = 256;

	/** key 는 GLFW 키 번호, 정하지 않았으면 GLFW_KEY_UNKNOWN. */
	public static final class Macro {
		public int key;
		public String text;

		public Macro(int key, String text) {
			this.key = key;
			this.text = text;
		}
	}

	private final List<Macro> macros = new ArrayList<>();

	public MacroModule() {
		super("macro", true);
	}

	public List<Macro> macros() {
		return macros;
	}

	@Override
	public List<ModuleAction> actions() {
		return List.of(new ModuleAction("macro_edit", () -> Minecraft.getInstance().setScreen(new MacroScreen(Minecraft.getInstance().screen))));
	}

	@Override
	public Component status() {
		return Component.translatable("cafeteria.macro.count", macros.size());
	}

	/** 키를 눌렀다 (KeyboardHandlerMixin 이 부른다). 게임 중이면 그 키에 묶인 매크로를 모두 보낸다. */
	public void onKeyPressed(Minecraft minecraft, int keyCode) {
		if (!isEnabled() || keyCode == GLFW.GLFW_KEY_UNKNOWN || minecraft.player == null || minecraft.screen != null) {
			return;
		}

		for (Macro macro : List.copyOf(macros)) {
			if (macro.key == keyCode) {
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
			int code = key != null && key.isJsonPrimitive() && key.getAsJsonPrimitive().isNumber() ? key.getAsInt() : GLFW.GLFW_KEY_UNKNOWN;
			String value = text != null && text.isJsonPrimitive() ? text.getAsString() : "";
			macros.add(new Macro(code, value.length() > MAX_LENGTH ? value.substring(0, MAX_LENGTH) : value));
		}
	}
}
