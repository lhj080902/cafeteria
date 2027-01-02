package io.github.lhj080902.cafeteria.compat;

import io.github.lhj080902.cafeteria.module.ElytraSwapModule;
import io.github.lhj080902.cafeteria.module.ItemLooksModule;
import io.github.lhj080902.cafeteria.module.ItemModelsModule;
import io.github.lhj080902.cafeteria.module.Module;

/** 이 판(26.3, 26.4)의 게임에 있는 기능. 공통 코드는 판마다 있고 없는 기능을 이것으로 묻는다. */
public final class Features {
	/** 메뉴 뒤 흐림. 바닐라에 1.20.5 부터 있다. */
	public static final boolean MENU_BLUR = true;

	private Features() {
	}

	/** 겉날개 스왑 모듈 (Modules.ELYTRA_SWAP). 이 판에 없으면 null. */
	public static Module elytraSwap() {
		return new ElytraSwapModule();
	}

	/** 3D 모델 빨리 그리기 모듈 (Modules.ITEM_MODELS). 이 판에 없으면 null. */
	public static Module itemModels() {
		return new ItemModelsModule();
	}

	/** 아이템 모습 바꾸기 모듈 (Modules.ITEM_LOOKS). 이 판에 없으면 null. */
	public static Module itemLooks() {
		return new ItemLooksModule();
	}
}
