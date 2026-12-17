package io.github.lhj080902.cafeteria.module;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.github.lhj080902.cafeteria.MasterSwitch;
import io.github.lhj080902.cafeteria.module.setting.Setting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 켜고 끌 수 있는 기능 하나(프리룩, 줌, 히트박스 ...). */
public abstract class Module {
	private final String id;
	private final boolean defaultEnabled;
	private final List<Setting<?>> settings = new ArrayList<>();
	private boolean enabled;

	protected Module(String id, boolean defaultEnabled) {
		this.id = id;
		this.defaultEnabled = defaultEnabled;
		this.enabled = defaultEnabled;
	}

	protected <S extends Setting<?>> S add(S setting) {
		settings.add(setting);
		return setting;
	}

	public String id() {
		return id;
	}

	public Component name() {
		return Component.translatable("cafeteria.module." + id);
	}

	public Component description() {
		return Component.translatable("cafeteria.module." + id + ".desc");
	}

	public List<Setting<?>> settings() {
		return Collections.unmodifiableList(settings);
	}

	/** 지금 동작하는지: 켜 두었고 전체 스위치(MasterSwitch)도 켜져 있다. 기능을 할지 말지는 이것을 본다. */
	public boolean isEnabled() {
		return isSwitchedOn() && MasterSwitch.isOn();
	}

	/** 사용자가 켜 두었는지 (저장되는 값). 전체 스위치와 상관없다. 켜짐을 보여 주고 바꾸는 화면은 이것을 본다. */
	public boolean isSwitchedOn() {
		return enabled;
	}

	public void setEnabled(boolean enabled) {
		this.enabled = enabled;
	}

	public void toggle() {
		setEnabled(!enabled);
	}

	/**
	 * 지금은 쓸 수 없게 잠긴 모듈이면 그 까닭의 번역 키, 아니면 null.
	 * 메뉴 카드에는 이 키를, 카드에 마우스를 올린 툴팁에는 "<키>.desc" 를 보여 준다. 잠금은 저장된 켜짐 값과 설정을 바꾸지 않는다.
	 */
	public String lockedReason() {
		return null;
	}

	public final boolean isLocked() {
		return lockedReason() != null;
	}

	/** 설정 화면에서 설정 아래에 버튼으로 보여 줄 동작. */
	public List<ModuleAction> actions() {
		return List.of();
	}

	/** 이 모듈의 키 (조작 설정에도 있는 키 설정). 있으면 모드 설정 화면 맨 앞 칸에 키 버튼이 나온다. 없으면 null. */
	public KeyMapping keyMapping() {
		return null;
	}

	/** 키를 눌러야만 일하는 모듈인지. 켜져 있는데 키가 비어 있으면 목록의 카드에 "키 없음"을 적는다. */
	public boolean needsKey() {
		return false;
	}

	/** 설정 화면 아래쪽에 보여 줄 한 줄. 없으면 null. */
	public Component status() {
		return null;
	}

	/** 클라이언트 틱마다(초당 20번) 호출된다. */
	public void tick(Minecraft minecraft) {
	}

	public void resetSettings() {
		settings.forEach(Setting::reset);
	}

	public JsonObject toJson() {
		JsonObject json = new JsonObject();
		json.addProperty("enabled", enabled);
		JsonObject values = new JsonObject();

		for (Setting<?> setting : settings) {
			values.add(setting.id(), setting.toJson());
		}

		json.add("settings", values);
		return json;
	}

	public void fromJson(JsonObject json) {
		JsonElement enabledJson = json.get("enabled");
		enabled = enabledJson != null && enabledJson.isJsonPrimitive() && enabledJson.getAsJsonPrimitive().isBoolean()
			? enabledJson.getAsBoolean()
			: defaultEnabled;
		JsonElement values = json.get("settings");

		if (values != null && values.isJsonObject()) {
			for (Setting<?> setting : settings) {
				JsonElement value = values.getAsJsonObject().get(setting.id());

				if (value != null) {
					setting.fromJson(value);
				}
			}
		}
	}
}
