package io.github.lhj080902.cafeteria.itemlooks;

import java.util.ArrayList;
import java.util.List;

/** 아이템의 모습을 고르는 번호: 바닐라의 custom_model_data 에서 색을 뺀 것. 서버는 보통 floats 의 첫 칸 하나만 쓴다. */
public record LookNumbers(List<Float> floats, List<Boolean> flags, List<String> strings) {
	public static final LookNumbers NONE = new LookNumbers(List.of(), List.of(), List.of());

	LookNumbers withFloat(int index, float value) {
		return new LookNumbers(with(floats, index, value, 0.0F), flags, strings);
	}

	LookNumbers withFlag(int index, boolean value) {
		return new LookNumbers(floats, with(flags, index, value, false), strings);
	}

	LookNumbers withString(int index, String value) {
		return new LookNumbers(floats, flags, with(strings, index, value, ""));
	}

	/** 모자란 앞자리는 filler 로 채운다. */
	private static <T> List<T> with(List<T> values, int index, T value, T filler) {
		List<T> changed = new ArrayList<>(values);

		while (changed.size() <= index) {
			changed.add(filler);
		}

		changed.set(index, value);
		return List.copyOf(changed);
	}
}
