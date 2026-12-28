package io.github.lhj080902.cafeteria.fps;

import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.phys.AABB;

/**
 * 히트박스를 그리지 않을 엔티티. 3D 리소스팩 서버는 가구·이름표·클릭할 자리를 엔티티 수백 개로 만드는데, 때릴 수 있는 상대가 아니다.
 */
public final class HitboxFilter {
	private static volatile boolean enabled = true;

	private HitboxFilter() {
	}

	static boolean enabled() {
		return enabled;
	}

	static void setEnabled(boolean enabled) {
		HitboxFilter.enabled = enabled;
	}

	public static boolean skips(Entity entity) {
		return enabled && (entity instanceof Display || entity instanceof Interaction || entity instanceof Marker || isEmpty(entity.getBoundingBox()));
	}

	/** 크기가 0 인 상자(marker 갑옷 거치대 등)는 점으로만 찍힌다. */
	private static boolean isEmpty(AABB box) {
		return box.getXsize() == 0.0 && box.getYsize() == 0.0 && box.getZsize() == 0.0;
	}
}
