package io.github.lhj080902.cafeteria.module;

import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.KeyState;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/** 겉날개 스왑. 키(기본 없음)를 누르면 가슴 칸의 흉갑과 인벤토리의 겉날개를 바꿔 입는다. 겉날개를 입고 있으면 흉갑으로 되돌린다. */
public class ElytraSwapModule extends Module {
	/** 누름 하나를 처리한 결과. ELYTRA·CHESTPLATE 는 그것을 입는 클릭을 보냈고, 나머지는 클릭 없이 같은 이름의 안내를 띄웠다. */
	public enum Result {
		ELYTRA, CHESTPLATE, NO_ELYTRA, NO_CHESTPLATE, BINDING
	}

	private Result lastResult;

	public ElytraSwapModule() {
		super("elytra_swap", true);
	}

	/** 모드 설정 화면의 키 버튼이 바꾸는 키. */
	@Override
	public KeyMapping keyMapping() {
		return CafeteriaClient.elytraSwapKey;
	}

	/** 마지막으로 처리한 누름의 결과. 처리한 적이 없으면 null. 동작 조건에 맞지 않아 버린 누름은 바꾸지 않는다. */
	public Result lastResult() {
		return lastResult;
	}

	@Override
	public void tick(Minecraft minecraft) {
		while (KeyState.consumeClick(CafeteriaClient.elytraSwapKey)) {
			// 뼈대: 누름을 받기만 한다.
		}
	}
}
