package io.github.lhj080902.cafeteria.module;

import io.github.lhj080902.cafeteria.itemlooks.ItemLooks;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** 아이템 모습 바꾸기 (26.x). 든 아이템을 서버 리소스팩에 있는 다른 모습으로 그린다. 내 화면에서만 바뀌고 서버에는 아무것도 보내지 않는다 (itemlooks.ItemLooks). */
public class ItemLooksModule extends Module {
	public ItemLooksModule() {
		super("item_looks", false);
	}

	@Override
	public Component status() {
		return Component.translatable("cafeteria.status.item_looks");
	}

	@Override
	public void tick(Minecraft minecraft) {
		ItemLooks.tick(minecraft);
	}
}
