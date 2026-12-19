package io.github.lhj080902.cafeteria.hud;

import io.github.lhj080902.cafeteria.compat.Canvas;
import io.github.lhj080902.cafeteria.module.setting.BooleanSetting;
import io.github.lhj080902.cafeteria.module.setting.ColorSetting;
import io.github.lhj080902.cafeteria.module.setting.ModeSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/** 입고 있는 갑옷과 양손에 든 물건의 남은 내구도. 아이콘 아래에는 바닐라의 내구도 게이지도 그린다. */
public class ArmorHud extends HudElement {
	private static final int ICON = 16;
	private static final int ROW = 17;
	private static final int TEXT_X = ICON + 3;
	private static final EquipmentSlot[] ARMOR_SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

	/** 주 손과 왼손의 줄을 함께 켜고 끈다. 설정 id 는 주 손만 보여 주던 때의 것 그대로다. */
	public final BooleanSetting hands = add(new BooleanSetting("armor_hand", true));
	public final ModeSetting display = add(new ModeSetting("armor_display", "value", "value", "percent"));
	public final BooleanSetting background = add(new BooleanSetting("background", false));
	public final ColorSetting textColor = add(new ColorSetting("text_color", 0xFFFFFFFF));

	/** 2.3.1 까지의 기본 자리(오른쪽 가운데)는 서버의 점수판을 덮었다. */
	public ArmorHud(double anchorX, double anchorY) {
		super("armor", true, anchorX, anchorY, 0.995, 0.36);
	}

	private List<ItemStack> items(Minecraft minecraft) {
		List<ItemStack> items = new ArrayList<>();

		if (minecraft.player != null) {
			for (EquipmentSlot slot : ARMOR_SLOTS) {
				ItemStack stack = minecraft.player.getItemBySlot(slot);

				if (!stack.isEmpty()) {
					items.add(stack);
				}
			}

			if (hands.get() && !minecraft.player.getMainHandItem().isEmpty()) {
				items.add(minecraft.player.getMainHandItem());
			}

			if (hands.get() && !minecraft.player.getOffhandItem().isEmpty()) {
				items.add(minecraft.player.getOffhandItem());
			}
		}

		// 편집 화면에서는 아무것도 입지 않았어도 위치를 잡을 수 있게 예시를 보여 준다.
		if (items.isEmpty() && isEditing()) {
			items.add(new ItemStack(Items.IRON_HELMET));
			items.add(new ItemStack(Items.IRON_CHESTPLATE));
			items.add(new ItemStack(Items.IRON_LEGGINGS));
			items.add(new ItemStack(Items.IRON_BOOTS));
		}

		return items;
	}

	/** 내구도가 있는 아이템은 남은 내구도, 여러 개 겹친 아이템은 개수, 그 밖에는 빈 문자열. */
	private String label(ItemStack stack) {
		if (stack.isDamageableItem()) {
			int remaining = stack.getMaxDamage() - stack.getDamageValue();
			return display.is("percent") ? Math.round(remaining * 100.0F / stack.getMaxDamage()) + "%" : String.valueOf(remaining);
		}

		return stack.getCount() > 1 ? "x" + stack.getCount() : "";
	}

	/** 내구도가 절반 이하면 노랑, 20% 이하면 빨강으로 경고한다. */
	private int color(ItemStack stack) {
		if (stack.isDamageableItem()) {
			float ratio = (stack.getMaxDamage() - stack.getDamageValue()) / (float) stack.getMaxDamage();

			if (ratio <= 0.2F) {
				return 0xFFFF5555;
			}

			if (ratio <= 0.5F) {
				return 0xFFFFFF55;
			}
		}

		return textColor.get() | 0xFF000000;
	}

	@Override
	public boolean hasContent(Minecraft minecraft) {
		return !items(minecraft).isEmpty();
	}

	@Override
	protected int contentWidth(Minecraft minecraft) {
		int widest = minecraft.font.width("1000");

		for (ItemStack stack : items(minecraft)) {
			widest = Math.max(widest, minecraft.font.width(label(stack)));
		}

		return TEXT_X + widest + 2;
	}

	@Override
	protected int contentHeight(Minecraft minecraft) {
		return Math.max(1, items(minecraft).size()) * ROW - 1;
	}

	@Override
	protected void draw(Canvas canvas, Minecraft minecraft) {
		List<ItemStack> items = items(minecraft);

		if (background.get() && !items.isEmpty()) {
			canvas.fill(-2, -2, contentWidth(minecraft), contentHeight(minecraft) + 2, 0x80000000);
		}

		// 아이콘을 모두 그린 다음 게이지를, 그다음 글자를 모두 그린다. 줄마다 번갈아 그리면 1.x 는 줄 수만큼 그리기 호출이 더 나간다 (26.x 는 겹치지 않는 것끼리 게임이 모아서 그린다).
		for (int i = 0; i < items.size(); i++) {
			canvas.item(items.get(i), 0, i * ROW);
		}

		// 바닐라의 내구도 게이지와 재사용 대기 그늘. 겹친 개수는 옆의 글자(x16)로 보이므로 바닐라의 개수 글자는 빈 글자로 뺀다.
		for (int i = 0; i < items.size(); i++) {
			canvas.itemDecorations(minecraft.font, items.get(i), 0, i * ROW, "");
		}

		for (int i = 0; i < items.size(); i++) {
			canvas.text(minecraft.font, label(items.get(i)), TEXT_X, i * ROW + 4, color(items.get(i)));
		}
	}
}
