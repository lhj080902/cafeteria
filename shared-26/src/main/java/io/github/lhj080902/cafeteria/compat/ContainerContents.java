package io.github.lhj080902.cafeteria.compat;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.TooltipDisplay;

import java.util.List;
import java.util.function.Supplier;

/** 셜커 상자처럼 내용물이 든 아이템의 내용물 (26.3, 26.4: 데이터 구성요소 container). */
public final class ContainerContents {
	private ContainerContents() {
	}

	/**
	 * 미리보기로 보여 줄 내용물. 내용물이 없거나, 서버가 내용을 숨기려고 표시를 붙였거나, 열지 않은 전리품 상자이면 null.
	 * 어느 스레드에서 불러도 되는 싼 확인만 하고, 내용물을 모두 복사하는 일(칸 번호 순서의 목록, 빈 칸은 빈 아이템)은
	 * 돌려준 것의 get() 이 한다 (ContainerPreviewModule 은 그것을 Shift 를 누른 렌더 스레드에서만 부른다).
	 */
	public static Supplier<List<ItemStack>> of(ItemStack stack) {
		ItemContainerContents contents = stack.get(DataComponents.CONTAINER);

		if (contents == null || !contents.nonEmptyItems().iterator().hasNext()) {
			return null;
		}

		// 바닐라 꾸러미도 숨김 표시가 있으면 그림을 주지 않는다. 서버가 내용을 숨기려고 붙인 아이템을 드러내지 않는다.
		TooltipDisplay display = stack.getOrDefault(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT);

		if (display.hideTooltip() || !display.shows(DataComponents.CONTAINER)) {
			return null;
		}

		// 아직 열지 않은 전리품 상자는 바닐라의 "???????" 줄을 그대로 둔다.
		if (stack.has(DataComponents.CONTAINER_LOOT)) {
			return null;
		}

		return () -> contents.itemCopies().toList();
	}
}
