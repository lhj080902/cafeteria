package io.github.lhj080902.cafeteria.itemlooks;

import java.util.HashMap;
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
					String target = looks.get(without(name, word));
					return target == null ? null : pair(target, word, state, exists);
				}
			}
		}

		return null;
	}

	/**
	 * 아이템 하나의 모습을 정하거나 되돌린 다음의 목록. 칼을 넣은 채로 정해도 뽑은 모습까지 바뀌게 기본 모습에 적는다.
	 *
	 * @param from 들고 있는 아이템의 원래 모습
	 * @param to   바꿀 모습. null 이거나 원래 모습이면 되돌린다
	 */
	static Map<String, String> change(Map<String, String> looks, String from, String to, Predicate<String> exists) {
		String base = base(from, exists);
		Map<String, String> changed = new HashMap<>(looks);
		changed.keySet().removeIf(name -> base(name, exists).equals(base));

		if (to == null || to.equals(from)) {
			return changed;
		}

		String target = base(to, exists);

		if (base.equals(from) || target.equals(base)) {
			changed.put(from, to);
			return changed;
		}

		changed.put(base, target);
		String shown = target(from, changed, exists);

		// 짝이 없거나 다른 상태의 모습을 골랐다. 들고 있는 것은 고른 그대로 보여야 한다.
		if (shown == null || !to.equals(target) && !to.equals(shown)) {
			changed.put(from, to);
		}

		return changed;
	}

	/** 이름에서 상태를 뗀 기본 모습. 상태가 아니거나 기본 모습이 팩에 없으면 이름 그대로. */
	private static String base(String name, Predicate<String> exists) {
		return STATES.stream().flatMap(List::stream).filter(name::endsWith).map(word -> without(name, word)).filter(exists).findFirst().orElse(name);
	}

	private static String without(String name, String word) {
		String base = name.substring(0, name.length() - word.length());
		return base.endsWith("_") ? base.substring(0, base.length() - 1) : base;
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
