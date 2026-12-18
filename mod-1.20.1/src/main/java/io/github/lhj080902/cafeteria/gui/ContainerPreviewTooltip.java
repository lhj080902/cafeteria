package io.github.lhj080902.cafeteria.gui;

import io.github.lhj080902.cafeteria.util.MathUtil;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

/**
 * 컨테이너 미리보기가 툴팁에 넣는 그림의 자료: 내용물을 9칸 너비 격자로 보여 준다.
 * slots 는 0번 칸부터 rows * 9 칸이고, 빈 칸은 ItemStack.EMPTY 다.
 */
public record ContainerPreviewTooltip(List<ItemStack> slots, int rows) implements TooltipComponent {
	/** 격자에 그릴 수 있는 칸 수 (큰 상자 크기). */
	private static final int MAX_SLOTS = 54;
	/** NBT 의 칸 번호(Slot)가 가리킬 수 있는 칸 수. 바닐라처럼 부호 없는 바이트로 읽는다. */
	private static final int SLOT_RANGE = 256;
	private static final int COLUMNS = 9;
	private static final int MIN_ROWS = 3;
	private static final int CELL = 18;

	/** 마지막으로 그린 격자의 왼쪽 위 GUI 좌표. 게임 테스트가 스크린샷에서 격자를 찾을 때 쓴다. */
	private static int lastX = -1;
	private static int lastY = -1;

	/**
	 * 내용물을 칸 순서 그대로 담는다. 줄 수는 마지막으로 찬 칸까지 보이는 만큼이고, 셜커 상자 크기(3줄)보다 줄이지 않는다.
	 * 54번 칸 이후에도 내용물이 있어서 격자에 다 못 그리면 빈 값을 준다.
	 * 칸 번호는 내용물을 모두 복사해야만 알 수 있으므로, 여기서 한 번 복사한 것으로 칸도 세고 자료도 만든다.
	 * 1.20.1 은 내용물을 NBT 의 Items 목록(칸 번호 Slot 과 아이템)으로 둔다. 바닐라(ContainerHelper.loadAllItems)와 같은 방법으로 읽고,
	 * 찬 칸이 하나도 없으면 빈 값을 준다 (1.21.4 의 내용물 구성요소는 빈 아이템을 담지 않아서 부르는 쪽이 미리 걸러 냈다).
	 */
	public static Optional<ContainerPreviewTooltip> of(ListTag contents) {
		ItemStack[] items = new ItemStack[SLOT_RANGE];

		for (int i = 0; i < contents.size(); i++) {
			CompoundTag entry = contents.getCompound(i);
			items[entry.getByte("Slot") & 255] = ItemStack.of(entry);
		}

		int lastFilled = items.length - 1;

		while (lastFilled >= 0 && (items[lastFilled] == null || items[lastFilled].isEmpty())) {
			lastFilled--;
		}

		if (lastFilled < 0 || lastFilled >= MAX_SLOTS) {
			return Optional.empty();
		}

		int rows = MathUtil.clamp(Mth.positiveCeilDiv(lastFilled + 1, COLUMNS), MIN_ROWS, MAX_SLOTS / COLUMNS);
		List<ItemStack> slots = IntStream.range(0, rows * COLUMNS).mapToObj(slot -> items[slot] != null ? items[slot] : ItemStack.EMPTY).toList();
		return Optional.of(new ContainerPreviewTooltip(slots, rows));
	}

	/** 마지막으로 그린 격자의 왼쪽 좌표. 아직 그린 적이 없으면 -1. */
	public static int lastX() {
		return lastX;
	}

	/** 마지막으로 그린 격자의 위쪽 좌표. 아직 그린 적이 없으면 -1. */
	public static int lastY() {
		return lastY;
	}

	/** 툴팁 안에 격자를 그린다. 칸마다 옅은 배경을 깔고 그 위에 아이템과 개수를 그린다. */
	public record Renderer(ContainerPreviewTooltip preview) implements ClientTooltipComponent {
		@Override
		public int getWidth(Font font) {
			return COLUMNS * CELL;
		}

		@Override
		public int getHeight() {
			// 아래 글자 줄과 붙지 않게 2픽셀 띄운다.
			return preview.rows() * CELL + 2;
		}

		@Override
		public void renderImage(Font font, int x, int y, GuiGraphics graphics) {
			lastX = x;
			lastY = y;

			for (int slot = 0; slot < preview.slots().size(); slot++) {
				int cellX = x + slot % COLUMNS * CELL;
				int cellY = y + slot / COLUMNS * CELL;
				ItemStack stack = preview.slots().get(slot);
				graphics.fill(cellX + 1, cellY + 1, cellX + 17, cellY + 17, 0x30FFFFFF);
				graphics.renderItem(stack, cellX + 1, cellY + 1);
				graphics.renderItemDecorations(font, stack, cellX + 1, cellY + 1);
			}
		}
	}
}
