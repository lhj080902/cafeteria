package io.github.lhj080902.cafeteria.module.setting;

import com.google.gson.JsonElement;
import net.minecraft.network.chat.Component;

/** 모듈 하나가 가지는 설정값 하나. 값은 config/cafeteria.json 에 저장된다. */
public abstract class Setting<T> {
	private final String id;
	private final T defaultValue;
	private T value;
	private boolean unavailable;

	protected Setting(String id, T defaultValue) {
		this.id = id;
		this.defaultValue = defaultValue;
		this.value = defaultValue;
	}

	public String id() {
		return id;
	}

	public T get() {
		return value;
	}

	public void set(T value) {
		this.value = sanitize(value);
	}

	public void reset() {
		this.value = defaultValue;
	}

	public T defaultValue() {
		return defaultValue;
	}

	public boolean isDefault() {
		return value.equals(defaultValue);
	}

	/** 기본값을 설정 화면에 보이는 모양으로 (예: "켜짐", "4.0x", "#FFFFFF"). */
	public abstract Component defaultText();

	/** 범위를 벗어난 값이 들어오면 허용 범위로 보정한다. */
	protected T sanitize(T value) {
		return value == null ? defaultValue : value;
	}

	public Component label() {
		return Component.translatable("cafeteria.setting." + id);
	}

	/**
	 * 이 판의 게임에 없는 기능이라 쓸 수 없는 설정으로 표시한다 (지금은 1.20.1 의 메뉴 흐림만, Features.MENU_BLUR).
	 * 1.20.1 의 설정 화면에서는 누를 수 없는 회색 버튼으로 보인다.
	 * 값은 설정 파일에 그대로 읽고 쓴다 (다른 판에서 쓰던 설정을 가져왔다가 돌려보내도 값이 남는다).
	 */
	public void markUnavailable() {
		unavailable = true;
	}

	public boolean unavailable() {
		return unavailable;
	}

	public abstract JsonElement toJson();

	/** 형식이 맞지 않는 값은 무시하고 현재 값을 유지한다. */
	public abstract void fromJson(JsonElement json);
}
