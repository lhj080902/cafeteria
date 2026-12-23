package io.github.lhj080902.cafeteria.module.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import net.minecraft.network.chat.Component;

import java.util.Locale;

public class NumberSetting extends Setting<Double> {
	private final double min;
	private final double max;
	private final double step;
	private final String suffix;

	public NumberSetting(String id, double defaultValue, double min, double max, double step, String suffix) {
		super(id, defaultValue);
		this.min = min;
		this.max = max;
		this.step = step;
		this.suffix = suffix;
	}

	public double min() {
		return min;
	}

	public double max() {
		return max;
	}

	/** 값이 움직이는 한 단위. */
	public double step() {
		return step;
	}

	public float asFloat() {
		return get().floatValue();
	}

	@Override
	protected Double sanitize(Double value) {
		if (value == null || value.isNaN()) {
			return defaultValue();
		}

		double snapped = min + Math.round((value - min) / step) * step;
		return Math.max(min, Math.min(max, snapped));
	}

	public String format() {
		return format(get());
	}

	@Override
	public Component defaultText() {
		return Component.literal(format(defaultValue()));
	}

	/** 값을 설정 화면에 보이는 모양으로. */
	protected String format(double value) {
		// 단위가 1 보다 작은 % 는 배율이다 (크기: 1.0 이 100%).
		if (step < 1.0 && suffix.equals("%")) {
			return Math.round(value * 100.0) + suffix;
		}

		// 단위가 0.1 보다 작으면(체력바 높이의 0.05) 소수 둘째 자리까지 보여 준다.
		String number = step >= 1.0 ? String.valueOf(Math.round(value)) : String.format(Locale.ROOT, step < 0.1 ? "%.2f" : "%.1f", value);
		return number + suffix;
	}

	@Override
	public JsonElement toJson() {
		return new JsonPrimitive(get());
	}

	@Override
	public void fromJson(JsonElement json) {
		if (json.isJsonPrimitive() && json.getAsJsonPrimitive().isNumber()) {
			set(json.getAsDouble());
		}
	}
}
