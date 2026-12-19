package io.github.lhj080902.cafeteria.util;

import io.github.lhj080902.cafeteria.CafeteriaClient;
import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.Method;

/**
 * SoupVisuals(모드 id soupapi)와 함께 쓸 때 겹치는 곳에서 Cafeteria 가 양보하기 위한 확인.
 * SoupVisuals 는 우리와 같은 바닐라 자리(히트박스 그리기, 메뉴 배경 등)에 기능을 넣는데, Cafeteria 가 먼저 처리해 버리면
 * SoupVisuals 쪽 기능이 보이지 않는다. 그 모드의 클래스는 컴파일할 때 없으므로 이름으로 찾고, 실패하면 "없는 것"으로 본다.
 */
public final class SoupCompat {
	private static final boolean PRESENT = FabricLoader.getInstance().isModLoaded("soupapi");
	private static final String HITBOXES = "padej.soup.implement.features.modules.visuals.Hitboxes";

	private static Method hitboxesInstance;
	private static Method hitboxesEnabled;
	private static boolean broken;

	private SoupCompat() {
	}

	public static boolean present() {
		return PRESENT;
	}

	/** SoupVisuals 의 히트박스 모듈이 켜져 있는지. 켜져 있으면 Cafeteria 히트박스는 그리지 않고 그쪽에 맡긴다. */
	public static boolean hitboxesEnabled() {
		if (!PRESENT || broken) {
			return false;
		}

		try {
			if (hitboxesInstance == null) {
				Class<?> type = Class.forName(HITBOXES);
				hitboxesInstance = type.getMethod("getInstance");
				hitboxesEnabled = type.getMethod("isEnabled");
			}

			Object module = hitboxesInstance.invoke(null);
			return module != null && (Boolean) hitboxesEnabled.invoke(module);
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			broken = true;
			CafeteriaClient.LOGGER.warn("SoupVisuals 히트박스 상태를 알 수 없어 Cafeteria 히트박스를 그대로 씁니다: {}", e.toString());
			return false;
		}
	}

	/** SoupVisuals 가 만든 화면인지 (그 화면의 배경 효과는 건드리지 않는다). */
	public static boolean isSoupScreen(Object screen) {
		return PRESENT && screen != null && screen.getClass().getName().startsWith("padej.soup.");
	}
}
