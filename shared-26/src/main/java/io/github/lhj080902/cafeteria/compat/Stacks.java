package io.github.lhj080902.cafeteria.compat;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;

/** 아이템에 붙은 데이터 (26.3, 26.4: 데이터 구성요소). 판마다 담는 방법이 다르다. */
public final class Stacks {
	private Stacks() {
	}

	/** 닳은 정도(DAMAGE)를 뺀 구성 요소가 같은지. 아이템 종류와 개수는 보지 않는다. */
	public static boolean sameExceptDamage(ItemStack first, ItemStack second) {
		return first.getComponentsPatch().forget(type -> type == DataComponents.DAMAGE).equals(second.getComponentsPatch().forget(type -> type == DataComponents.DAMAGE));
	}
}
