package io.github.lhj080902.cafeteria.compat;

import io.github.lhj080902.cafeteria.module.ElytraSwapModule;
import io.github.lhj080902.cafeteria.module.Module;

/** 이 판(26.3, 26.4)의 게임에 있는 기능. 공통 코드는 판마다 있고 없는 기능을 이것으로 묻는다. */
public final class Features {
	/** 겉날개 스왑. 철퇴용 기능이라 철퇴가 있는 판(1.21 부터)에만 있다. */
	public static final boolean ELYTRA_SWAP = true;
	/** 메뉴 뒤 흐림. 바닐라에 1.20.5 부터 있다. */
	public static final boolean MENU_BLUR = true;

	private Features() {
	}

	/** 겉날개 스왑 모듈 (Modules.ELYTRA_SWAP). 이 판에 없으면 null. */
	public static Module elytraSwap() {
		return new ElytraSwapModule();
	}
}
