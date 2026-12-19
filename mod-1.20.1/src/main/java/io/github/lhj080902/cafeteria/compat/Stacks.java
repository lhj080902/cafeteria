package io.github.lhj080902.cafeteria.compat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

import java.util.Objects;

/** 아이템에 붙은 데이터 (1.20.1: 아이템 NBT). 판마다 담는 방법이 다르다. */
public final class Stacks {
	private Stacks() {
	}

	/**
	 * 닳은 정도(DAMAGE)를 뺀 구성 요소가 같은지. 아이템 종류와 개수는 보지 않는다.
	 * 1.20.1 에는 데이터 구성요소가 없어서 아이템 NBT 에서 닳은 정도("Damage")를 빼고 비교한다.
	 */
	public static boolean sameExceptDamage(ItemStack first, ItemStack second) {
		return Objects.equals(tagWithoutDamage(first), tagWithoutDamage(second));
	}

	/** 닳은 정도를 뺀 아이템 NBT. 남는 것이 없으면 null (닳은 정도만 0 으로 적힌 아이템과 NBT 가 없는 아이템을 같게 본다. 1.21.4 의 구성 요소 차이와 같다). */
	private static CompoundTag tagWithoutDamage(ItemStack stack) {
		CompoundTag tag = stack.getTag();

		if (tag == null) {
			return null;
		}

		CompoundTag copy = tag.copy();
		copy.remove("Damage");
		return copy.isEmpty() ? null : copy;
	}
}
