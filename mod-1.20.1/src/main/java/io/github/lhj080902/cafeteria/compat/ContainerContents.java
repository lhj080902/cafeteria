package io.github.lhj080902.cafeteria.compat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

/** 셜커 상자처럼 내용물이 든 아이템의 내용물 (1.20.1: NBT 의 BlockEntityTag). */
public final class ContainerContents {
	/** NBT 의 칸 번호(Slot)가 가리킬 수 있는 칸 수. 바닐라처럼 부호 없는 바이트로 읽는다. */
	private static final int SLOT_RANGE = 256;

	private ContainerContents() {
	}

	/**
	 * 미리보기로 보여 줄 내용물. 내용물이 없거나, 서버가 내용을 숨기려고 표시를 붙였거나, 열지 않은 전리품 상자이면 null.
	 * 어느 스레드에서 불러도 되는 싼 확인만 하고, 내용물을 모두 읽는 일(칸 번호 순서의 목록, 빈 칸은 빈 아이템)은
	 * 돌려준 것의 get() 이 한다 (ContainerPreviewModule 은 그것을 Shift 를 누른 렌더 스레드에서만 부른다).
	 */
	public static Supplier<List<ItemStack>> of(ItemStack stack) {
		// 1.20.1 은 컨테이너 아이템의 내용물을 데이터 구성요소가 아니라 NBT(BlockEntityTag 의 Items 목록)에 둔다.
		// 찬 칸이 없는 목록(빈 아이템만 든 목록)은 칸을 셀 때(ContainerPreviewTooltip.of) 걸러진다.
		CompoundTag data = BlockItem.getBlockEntityData(stack);
		ListTag contents = data == null ? null : data.getList("Items", Tag.TAG_COMPOUND);

		if (contents == null || contents.isEmpty()) {
			return null;
		}

		// 서버가 내용을 숨기려고 붙인 아이템을 드러내지 않는다. 1.20.1 에서 그 표시는 HideFlags 의 "추가 정보" 비트다
		// (바닐라 1.20.1 은 이 비트가 있으면 셜커 상자의 내용물 줄을 넣지 않는다). 툴팁 전체를 숨기는 표시는 1.20.1 에 없다.
		if (hidesAdditionalTooltip(stack)) {
			return null;
		}

		// 아직 열지 않은 전리품 상자는 바닐라의 "???????" 줄을 그대로 둔다.
		if (data.contains("LootTable", Tag.TAG_STRING)) {
			return null;
		}

		return () -> items(contents);
	}

	/** 아이템에 "추가 정보 숨김" 표시가 있는지. 바닐라(ItemStack.getHideFlags)와 같은 방법으로 읽는다. */
	private static boolean hidesAdditionalTooltip(ItemStack stack) {
		CompoundTag tag = stack.getTag();
		int flags = tag != null && tag.contains("HideFlags", Tag.TAG_ANY_NUMERIC) ? tag.getInt("HideFlags") : 0;
		return (flags & ItemStack.TooltipPart.ADDITIONAL.getMask()) != 0;
	}

	/** NBT 의 Items 목록(칸 번호 Slot 과 아이템)을 칸 번호 순서의 목록(256 칸)으로 읽는다. 바닐라(ContainerHelper.loadAllItems)와 같은 방법이다. */
	private static List<ItemStack> items(ListTag contents) {
		ItemStack[] items = new ItemStack[SLOT_RANGE];
		Arrays.fill(items, ItemStack.EMPTY);

		for (int i = 0; i < contents.size(); i++) {
			CompoundTag entry = contents.getCompound(i);
			items[entry.getByte("Slot") & 255] = ItemStack.of(entry);
		}

		return Arrays.asList(items);
	}
}
