package io.github.lhj080902.cafeteria.itemlooks;

import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * 조준하거나 달리거나 칼을 넣으면 서버가 아이템의 번호를 바꿔 다른 모습이 된다. 그 모습들은 이름의 뒷말만 다르다.
 * 그래서 기본 모습 하나만 골라도 나머지 상태는 바꾼 쪽의 같은 상태로 이어 준다.
 */
final class LookStates {
	/** 뒷말들. 한 줄에 있는 것은 같은 상태다. */
	private static final List<List<String>> STATES = List.of(List.of("aiming"), List.of("sprinting"), List.of("off", "cased", "case"), List.of("close"), List.of("reeling"));

	private LookStates() {
	}

	/**
	 * @param name   아이템의 원래 모습
	 * @param looks  바꿔 둔 것 (원래 → 바꾼)
	 * @param exists 지금 팩에 있는 이름인지
	 * @return 대신 보일 모습의 이름. 바꾸지 않았거나 그 상태의 짝이 없으면 null
	 */
	static String target(String name, Map<String, String> looks, Predicate<String> exists) {
		String chosen = looks.get(name);

		if (chosen != null) {
			return chosen;
		}

		for (List<String> state : STATES) {
			for (String word : state) {
				if (name.endsWith(word)) {
					String base = name.substring(0, name.length() - word.length());
					String target = looks.get(base.endsWith("_") ? base.substring(0, base.length() - 1) : base);
					return target == null ? null : pair(target, word, state, exists);
				}
			}
		}

		return null;
	}

	/** 바꾼 쪽의 같은 상태. 같은 말로 부르는 것이 먼저다. */
	private static String pair(String target, String word, List<String> state, Predicate<String> exists) {
		for (String candidate : List.of(target + "_" + word, target + word)) {
			if (exists.test(candidate)) {
				return candidate;
			}
		}

		for (String other : state) {
			for (String candidate : List.of(target + "_" + other, target + other)) {
				if (exists.test(candidate)) {
					return candidate;
				}
			}
		}

		return null;
	}
}
