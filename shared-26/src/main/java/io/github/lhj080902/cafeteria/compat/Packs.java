package io.github.lhj080902.cafeteria.compat;

import net.minecraft.server.packs.repository.Pack;

/** 서버 리소스팩 (26.3, 26.4). 판마다 받은 팩을 두는 폴더와, 팩의 자리가 고정됐는지 읽는 길이 다르다. */
public final class Packs {
	private Packs() {
	}

	/** 바닐라가 받은 서버 팩을 두는 폴더 (게임 폴더 안의 이름). */
	public static String folder() {
		return "downloads";
	}

	/** 팩이 자리가 고정된 팩인지: 팩이 원래 가진 값 (PackMixin 이 바꾸는 isFixedPosition 을 거치지 않는다). */
	public static boolean fixedPosition(Pack pack) {
		return pack.selectionConfig().fixedPosition();
	}
}
