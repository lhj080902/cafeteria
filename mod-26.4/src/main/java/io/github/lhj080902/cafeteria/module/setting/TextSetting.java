package io.github.lhj080902.cafeteria.module.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import net.minecraft.network.chat.Component;

/** 글자 설정 (예: 시계 형식). 설정 화면에는 입력칸으로 나온다. */
public class TextSetting extends Setting<String> {
	private final int maxLength;

	public TextSetting(String id, String defaultValue, int maxLength) {
		super(id, defaultValue);
		this.maxLength = maxLength;
	}

	public int maxLength() {
		return maxLength;
	}

	@Override
	protected String sanitize(String value) {
		if (value == null) {
			return defaultValue();
		}

		return value.length() > maxLength ? value.substring(0, maxLength) : value;
	}

	@Override
	public Component defaultText() {
		return Component.literal(defaultValue());
	}

	@Override
	public JsonElement toJson() {
		return new JsonPrimitive(get());
	}

	@Override
	public void fromJson(JsonElement json) {
		if (json.isJsonPrimitive() && json.getAsJsonPrimitive().isString()) {
			set(json.getAsString());
		}
	}
}
