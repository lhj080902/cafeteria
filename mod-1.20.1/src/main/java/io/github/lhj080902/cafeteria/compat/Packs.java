package io.github.lhj080902.cafeteria.compat;

import net.minecraft.server.packs.repository.Pack;

/** 서버 리소스팩 (1.20.1). 판마다 받은 팩을 두는 폴더와, 팩의 자리가 고정됐는지 읽는 길이 다르다. */
public final class Packs {
	private Packs() {
	}

	/** 바닐라가 받은 서버 팩을 두는 폴더 (게임 폴더 안의 이름). 1.20.1 의 바닐라 폴더다. */
	public static String folder() {
		return "server-resource-packs";
	}

	/**
	 * 팩이 자리가 고정된 팩인지. 1.20.1 의 Pack 에는 selectionConfig 가 없어서 isFixedPosition 을 본다.
	 * PackMixin 이 바꾸는 것은 서버 팩의 값뿐이므로 서버 팩이 아닌 팩에서는 이것이 원래 값이다 (서버 팩에는 쓰지 않는다).
	 */
	public static boolean fixedPosition(Pack pack) {
		return pack.isFixedPosition();
	}
}
