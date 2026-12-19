package io.github.lhj080902.cafeteria.hud;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

/**
 * HUD 요소의 앞뒤 순서 (HudElement#layer). layer 가 작은 것이 뒤(먼저 그린다)이고, 같으면 넘겨받은 차례 그대로다.
 * 옮길 수 없는 요소(채팅)는 늘 맨 뒤다: 넓은 채팅이 다른 요소를 덮으면 그 요소를 잡을 수 없다.
 * 배치 화면(HudEditScreen)이 고르고 그리는 차례와 게임 화면(HudRenderer)이 그리는 차례가 이것을 따른다.
 */
public final class HudOrder {
	/** 어느 요소의 layer 가 바뀔 때마다 오른다 (HudRenderer 가 차례를 다시 정할 때를 안다). */
	private static int version;

	private HudOrder() {
	}

	public static int version() {
		return version;
	}

	static void changed() {
		version++;
	}

	/** 뒤의 것부터 늘어놓은 새 목록. */
	public static List<HudElement> sorted(Collection<? extends HudElement> elements) {
		List<HudElement> sorted = new ArrayList<>(elements);
		sorted.sort(Comparator.comparingInt(element -> element.movable() ? element.layer() : Integer.MIN_VALUE));
		return sorted;
	}

	/**
	 * 고른 요소(옮길 수 있는 것)를 맨 앞으로 가져온다. 고른 것끼리의 차례는 그대로다.
	 * @param order 지금 차례 (sorted 의 결과, 뒤의 것부터)
	 * @return 바꿨는지 (이미 맨 앞이면 false)
	 */
	public static boolean toFront(Collection<HudElement> selection, List<HudElement> order) {
		List<HudElement> movable = order.stream().filter(HudElement::movable).toList();
		List<HudElement> chosen = movable.stream().filter(selection::contains).toList();

		if (chosen.isEmpty() || movable.subList(movable.size() - chosen.size(), movable.size()).equals(chosen)) {
			return false;
		}

		int next = movable.stream().mapToInt(HudElement::layer).max().getAsInt();

		for (HudElement element : chosen) {
			element.setLayer(++next);
		}

		return true;
	}

	/** 고른 요소(옮길 수 있는 것)를 맨 뒤로 보낸다 (옮길 수 없는 요소의 바로 앞). 고른 것끼리의 차례는 그대로다. 이미 맨 뒤면 false. */
	public static boolean toBack(Collection<HudElement> selection, List<HudElement> order) {
		List<HudElement> movable = order.stream().filter(HudElement::movable).toList();
		List<HudElement> chosen = movable.stream().filter(selection::contains).toList();

		if (chosen.isEmpty() || movable.subList(0, chosen.size()).equals(chosen)) {
			return false;
		}

		int next = movable.stream().mapToInt(HudElement::layer).min().getAsInt();

		for (int i = chosen.size() - 1; i >= 0; i--) {
			chosen.get(i).setLayer(--next);
		}

		return true;
	}
}
