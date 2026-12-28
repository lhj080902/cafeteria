package io.github.lhj080902.cafeteria.module;

import io.github.lhj080902.cafeteria.itemmodel.ItemModelWriter;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;

/**
 * 3D 모델 빨리 그리기 (26.x). 손에 든 무기, 모자, 가구 같은 아이템 모델의 꼭짓점을 빠른 길로 쓴다 (ItemModelWriter).
 * 보이는 모습은 끈 것과 같다. 끄면 바로 다음 프레임부터 바닐라가 그린다.
 * 사람이 많은 실제 서버에서 아직 확인하지 못해서 기본은 꺼짐이다.
 */
public class ItemModelsModule extends Module {
	public ItemModelsModule() {
		super("item_models", false);
	}

	/** 같은 일을 하는 시험판 모드가 있거나(그때는 우리 믹스인을 올리지 않는다. MixinPlugin) Sodium 의 함수를 찾지 못하면 쓸 수 없다. */
	@Override
	public String lockedReason() {
		return FabricLoader.getInstance().isModLoaded("cafeteria-fps-test") || !ItemModelWriter.supported() ? "cafeteria.locked.item_models" : null;
	}

	@Override
	public Component status() {
		return Component.translatable("cafeteria.status.item_models");
	}
}
