package io.github.lhj080902.cafeteria.module;

import io.github.lhj080902.cafeteria.module.setting.BooleanSetting;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.food.FoodProperties;

/**
 * 포만도 표시. 배고픔 막대 위에 포화도(숨은 포만감)를 금색 테두리로 그리고,
 * 음식을 들고 있으면 먹었을 때 찰 배고픔 칸을 깜빡이는 반투명 아이콘으로 미리 보여 준다.
 * 바닐라가 배고픔 막대를 그린 바로 뒤에 GuiMixin 이 부른다. 포화도는 서버가 체력과 함께 보내 주는 값이라 어느 서버에서나 맞다.
 */
public class FoodInfoModule extends Module {
	private static final ResourceLocation FOOD_FULL = ResourceLocation.withDefaultNamespace("hud/food_full");
	private static final ResourceLocation FOOD_HALF = ResourceLocation.withDefaultNamespace("hud/food_half");
	private static final int SATURATION_COLOR = 0xFFFFD23C;

	public final BooleanSetting saturation = add(new BooleanSetting("food_info_saturation", true));
	public final BooleanSetting preview = add(new BooleanSetting("food_info_preview", true));

	public FoodInfoModule() {
		super("food_info", true);
	}

	/** 포화도 테두리를 그릴 칸 수 (한 칸 = 포화도 2). 반 칸도 한 칸으로 센다. */
	public static int saturationIcons(float saturation) {
		return Math.min(10, (int) Math.ceil(Math.max(0.0F, saturation) / 2.0F));
	}

	/** 들고 있는 음식(주 손, 없으면 다른 손)을 먹으면 될 배고픔 값. 음식이 없으면 -1. */
	public static int foodAfterEating(Player player) {
		FoodProperties food = player.getMainHandItem().get(DataComponents.FOOD);

		if (food == null) {
			food = player.getOffhandItem().get(DataComponents.FOOD);
		}

		return food == null ? -1 : Math.min(20, player.getFoodData().getFoodLevel() + food.nutrition());
	}

	/** y: 배고픔 아이콘의 위쪽, right: 배고픔 막대의 오른쪽 끝 (바닐라 renderFood 의 인수 그대로). */
	public void render(GuiGraphics graphics, Player player, int y, int right) {
		if (!isEnabled()) {
			return;
		}

		FoodData food = player.getFoodData();
		int level = food.getFoodLevel();

		if (preview.get()) {
			int after = foodAfterEating(player);

			if (after > level) {
				float alpha = 0.25F + 0.45F * (float) (0.5 + 0.5 * Math.sin(Util.getMillis() / 180.0));
				int color = ((int) (alpha * 255.0F) << 24) | 0xFFFFFF;

				for (int i = 0; i < 10; i++) {
					int x = right - i * 8 - 9;
					int full = i * 2 + 2;

					if (after >= full && level < full) {
						graphics.blitSprite(RenderType::guiTextured, FOOD_FULL, x, y, 9, 9, color);
					} else if (after == full - 1 && level < full - 1) {
						graphics.blitSprite(RenderType::guiTextured, FOOD_HALF, x, y, 9, 9, color);
					}
				}
			}
		}

		if (saturation.get()) {
			float value = food.getSaturationLevel();

			for (int i = 0; i < saturationIcons(value); i++) {
				// 칸을 다 채우면 진한 테두리, 반 칸이면 흐린 테두리.
				boolean whole = value - i * 2 >= 2.0F;
				graphics.renderOutline(right - i * 8 - 9, y, 9, 9, whole ? SATURATION_COLOR : SATURATION_COLOR & 0x90FFFFFF);
			}
		}
	}
}
