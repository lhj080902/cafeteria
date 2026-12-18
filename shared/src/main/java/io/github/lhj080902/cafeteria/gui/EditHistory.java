package io.github.lhj080902.cafeteria.gui;

import com.google.gson.JsonObject;
import io.github.lhj080902.cafeteria.hud.HudElement;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** HUD 배치 화면의 되돌리기와 다시 하기. 한 단계는 조작 하나가 바꾼 요소들의 바꾸기 전 상태(자리, 크기, 켜짐)다. */
final class EditHistory {
	private static final int MAX_STEPS = 50;
	/** 방향키와 휠은 이 시간(틱) 안에 이어서 쓰면 한 단계다. 키를 누르고 있을 때 되풀이가 시작되는 시간(윈도우 기본 0.5초)보다 길다. */
	private static final int MERGE_TICKS = 15;

	private final Deque<Map<HudElement, JsonObject>> undo = new ArrayDeque<>();
	private final Deque<Map<HudElement, JsonObject>> redo = new ArrayDeque<>();
	private Object lastKind;
	private int lastTick;

	/** 요소들의 지금 상태. 조작하기 전에 찍어 두었다가 push 에 넘긴다. */
	static Map<HudElement, JsonObject> capture(Collection<HudElement> elements) {
		Map<HudElement, JsonObject> states = new LinkedHashMap<>();
		elements.forEach(element -> states.put(element, element.toJson()));
		return states;
	}

	/**
	 * 조작 하나를 한 단계로 적는다.
	 *
	 * @param before 조작하기 전에 capture 로 찍은 상태
	 * @param kind 곧바로 이어지면 앞 단계에 합칠 조작의 종류 (같은 요소들의 방향키, 휠). 합치지 않는 조작은 null
	 * @return 바뀐 것이 있어서 적었는지
	 */
	boolean push(Map<HudElement, JsonObject> before, Object kind, int tick) {
		if (before.equals(capture(before.keySet()))) {
			return false;
		}

		if (kind == null || !kind.equals(lastKind) || tick - lastTick > MERGE_TICKS) {
			undo.push(before);

			if (undo.size() > MAX_STEPS) {
				undo.removeLast();
			}
		}

		redo.clear();
		lastKind = kind;
		lastTick = tick;
		return true;
	}

	/** 한 단계 되돌리고 바뀐 요소들을 돌려준다. 되돌릴 것이 없으면 비어 있다. */
	Set<HudElement> undo() {
		return restore(undo, redo);
	}

	Set<HudElement> redo() {
		return restore(redo, undo);
	}

	private Set<HudElement> restore(Deque<Map<HudElement, JsonObject>> from, Deque<Map<HudElement, JsonObject>> to) {
		lastKind = null;

		while (!from.isEmpty()) {
			Map<HudElement, JsonObject> target = from.pop();
			Map<HudElement, JsonObject> current = capture(target.keySet());

			// 방향키로 갔다가 제자리로 온 단계처럼 지금과 같은 단계는 건너뛴다.
			if (!target.equals(current)) {
				to.push(current);
				target.forEach(HudElement::fromJson);
				return target.keySet();
			}
		}

		return Set.of();
	}

	void clear() {
		undo.clear();
		redo.clear();
		lastKind = null;
	}
}
