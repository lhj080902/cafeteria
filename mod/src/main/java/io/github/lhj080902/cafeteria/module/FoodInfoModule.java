package io.github.lhj080902.cafeteria.module;

import io.github.lhj080902.cafeteria.module.setting.BooleanSetting;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 포만도 표시 (AppleSkin 과 같은 모양).
 * <ul>
 *   <li>포화도: 배고픔 아이콘(닭다리) 모양 그대로 금색 테두리를 덧그린다. 한 칸이 포화도 2 이고, 모자란 칸은 오른쪽부터 그 비율만큼만 그린다.</li>
 *   <li>음식 미리보기: 음식을 들고 있으면 먹었을 때 찰 배고픔 칸을 반투명으로 보여 준다 (먹는 동안은 숨긴다). 포화도 테두리는 언제나 내 실제 포화도다.</li>
 *   <li>툴팁: 음식 아이템 설명에 배고픔·포화도 회복량을 붙인다.</li>
 * </ul>
 * 테두리 모양은 지금 쓰는 리소스팩의 배고픔 아이콘에서 잘라 내므로, 아이콘을 바꾼 리소스팩에서도 모양이 맞는다.
 * <p>포화도 추정: 바닐라 서버는 포화도가 줄어도 배고픔 칸이 바뀌거나 포화도가 0 이 될 때만 알려 준다. 그래서 그 사이에 줄어든 만큼은
 * 클라이언트가 센다. 달리기·점프·수영·공격(PlayerMixin), 배고픔 효과, 자연 회복(체력이 오른 만큼)으로 쌓인 소모도 4 마다 포화도를 1 씩 빼서 그리고,
 * 서버 값이 오면(ClientPacketListenerMixin) 센 것을 비운다. 서버가 따로 쌓아 둔 소모도는 알 수 없어서 1 칸쯤 어긋날 수 있다.
 * 바닐라가 배고픔 막대를 그린 바로 뒤에 GuiMixin 이 부른다. 포화도는 서버가 체력과 함께 보내 주는 값이라 어느 서버에서나 맞다.
 */
public class FoodInfoModule extends Module {
	private static final ResourceLocation FOOD_FULL = ResourceLocation.withDefaultNamespace("hud/food_full");
	private static final ResourceLocation FOOD_HALF = ResourceLocation.withDefaultNamespace("hud/food_half");
	private static final int SATURATION_COLOR = 0xFFFFD23C;
	private static final int ICON = 9;

	public final BooleanSetting saturation = add(new BooleanSetting("food_info_saturation", true));
	public final BooleanSetting preview = add(new BooleanSetting("food_info_preview", true));
	public final BooleanSetting tooltip = add(new BooleanSetting("food_info_tooltip", true));

	/** 테두리 모양을 잘라 낸 아이콘과 그 테두리 픽셀 (x, y 를 번갈아). 리소스를 다시 읽으면 아이콘 객체가 바뀌어 다시 자른다. */
	private SpriteContents outlineOf;
	private int[] outline = new int[0];
	private int outlineWidth = ICON;
	private int outlineHeight = ICON;

	/** 서버 값 이후로 클라이언트가 센 소모도와, 자연 회복을 알아채기 위한 지난 틱의 체력. */
	private float estimatedExhaustion;
	private float lastHealth = -1.0F;

	public FoodInfoModule() {
		super("food_info", true);
	}

	/** 서버가 배고픔·포화도를 보내 줬다. 그 값이 정답이므로 센 소모도를 비운다. */
	public void onServerFood() {
		estimatedExhaustion = 0.0F;
	}

	/** 내 캐릭터가 포화도를 깎는 행동을 했다 (값은 바닐라의 소모도). */
	public void addExhaustion(float amount) {
		estimatedExhaustion = Math.min(estimatedExhaustion + Math.max(0.0F, amount), 400.0F);
	}

	/** 서버의 마지막 포화도에서 클라이언트가 센 소모도만큼(4 마다 1) 뺀 값. */
	public float estimatedSaturation(Player player) {
		return estimatedSaturation(player.getFoodData().getSaturationLevel(), estimatedExhaustion);
	}

	public static float estimatedSaturation(float serverSaturation, float exhaustion) {
		return Math.max(0.0F, serverSaturation - (float) Math.floor(exhaustion / 4.0F));
	}

	/** 서버에서만 쌓이는 소모도 가운데 클라이언트가 알 수 있는 것: 배고픔 효과, 자연 회복(포만감으로 체력이 찬 만큼). */
	@Override
	public void tick(Minecraft minecraft) {
		Player player = minecraft.player;

		if (player == null || !isEnabled()) {
			lastHealth = -1.0F;
			return;
		}

		float health = player.getHealth();

		if (!player.getAbilities().invulnerable) {
			var hunger = player.getEffect(net.minecraft.world.effect.MobEffects.HUNGER);

			if (hunger != null) {
				addExhaustion(0.005F * (hunger.getAmplifier() + 1));
			}

			// 바닐라의 자연 회복은 체력 1 을 채울 때마다 소모도 6 을 쓴다. 재생 효과나 흡수로 오른 체력은 세지 않는다.
			if (lastHealth >= 0.0F && health > lastHealth && player.getFoodData().getFoodLevel() >= 18
				&& !player.hasEffect(net.minecraft.world.effect.MobEffects.REGENERATION)) {
				addExhaustion(6.0F * (health - lastHealth));
			}
		}

		lastHealth = health;
	}

	/** 포화도 테두리를 그릴 칸 수 (한 칸 = 포화도 2). 반 칸도 한 칸으로 센다. */
	public static int saturationIcons(float saturation) {
		return Math.min(10, (int) Math.ceil(Math.max(0.0F, saturation) / 2.0F));
	}

	private static FoodProperties heldFood(Player player) {
		FoodProperties food = player.getMainHandItem().get(DataComponents.FOOD);
		return food != null ? food : player.getOffhandItem().get(DataComponents.FOOD);
	}

	/** 들고 있는 음식(주 손, 없으면 다른 손)을 먹으면 될 배고픔 값. 음식이 없으면 -1. */
	public static int foodAfterEating(Player player) {
		FoodProperties food = heldFood(player);
		return food == null ? -1 : Math.min(20, player.getFoodData().getFoodLevel() + food.nutrition());
	}

	/** 음식 아이템 툴팁에 붙일 한 줄. 음식이 아니거나 꺼져 있으면 null. */
	public Component tooltipLine(ItemStack stack) {
		FoodProperties food = stack.get(DataComponents.FOOD);

		if (!isEnabled() || !tooltip.get() || food == null) {
			return null;
		}

		return Component.translatable("cafeteria.food_info.tooltip", food.nutrition(), String.format(Locale.ROOT, "%.1f", food.saturation()))
			.withStyle(ChatFormatting.GOLD);
	}

	/** 지금 배고픔 아이콘에서 잘라 낸 테두리 픽셀 수 (게임 테스트용). */
	public int outlinePixels(Minecraft minecraft) {
		updateOutline(minecraft);
		return outline.length / 2;
	}

	/** 배고픔 아이콘에서 "불투명하면서 옆(상하좌우)에 투명한 픽셀이나 가장자리가 있는" 픽셀만 고른다. 그게 닭다리의 테두리다. */
	private void updateOutline(Minecraft minecraft) {
		TextureAtlasSprite sprite = minecraft.getGuiSprites().getSprite(FOOD_FULL);
		SpriteContents contents = sprite.contents();

		if (contents == outlineOf) {
			return;
		}

		int width = contents.width();
		int height = contents.height();
		List<Integer> pixels = new ArrayList<>();

		for (int y = 0; y < height; y++) {
			for (int x = 0; x < width; x++) {
				if (contents.isTransparent(0, x, y)) {
					continue;
				}

				boolean edge = x == 0 || y == 0 || x == width - 1 || y == height - 1
					|| contents.isTransparent(0, x - 1, y) || contents.isTransparent(0, x + 1, y)
					|| contents.isTransparent(0, x, y - 1) || contents.isTransparent(0, x, y + 1);

				if (edge) {
					pixels.add(x);
					pixels.add(y);
				}
			}
		}

		outline = pixels.stream().mapToInt(Integer::intValue).toArray();
		outlineWidth = width;
		outlineHeight = height;
		outlineOf = contents;
	}

	/** 한 칸에 포화도 테두리를 그린다. fill 은 0~1 (1 이면 칸 전체, 0.5 면 오른쪽 절반). */
	private void drawOutline(GuiGraphics graphics, int x, int y, float fill, int color) {
		if (fill <= 0.0F) {
			return;
		}

		int clipLeft = x + Math.round(ICON * (1.0F - Math.min(1.0F, fill)));
		graphics.enableScissor(clipLeft, y, x + ICON, y + ICON);

		for (int i = 0; i < outline.length; i += 2) {
			int left = x + outline[i] * ICON / outlineWidth;
			int top = y + outline[i + 1] * ICON / outlineHeight;
			int right = x + (outline[i] + 1) * ICON / outlineWidth;
			int bottom = y + (outline[i + 1] + 1) * ICON / outlineHeight;
			graphics.fill(left, top, Math.max(right, left + 1), Math.max(bottom, top + 1), color);
		}

		graphics.disableScissor();
	}

	/** y: 배고픔 아이콘의 위쪽, right: 배고픔 막대의 오른쪽 끝 (바닐라 renderFood 의 인수 그대로). */
	public void render(GuiGraphics graphics, Player player, int y, int right) {
		if (!isEnabled()) {
			return;
		}

		Minecraft minecraft = Minecraft.getInstance();
		updateOutline(minecraft);
		FoodData food = player.getFoodData();
		// 포화도는 언제나 내 캐릭터의 실제 값(서버가 보내 준 값)만 그린다. 들고 있는 음식의 값으로 그리지 않는다.
		int level = food.getFoodLevel();
		float value = estimatedSaturation(player);
		// 미리보기는 깜빡이지 않고 반투명으로 둔다 (깜빡이면 먹은 뒤 포만도가 됐다 안 됐다 하는 것처럼 보인다).
		// 먹는 동안에는 미리보기를 끄고, 먹고 나면 실제 값만 바로 보이게 한다.
		int blinkAlpha = 0x8C000000;
		boolean holding = preview.get() && !player.isUsingItem() && foodAfterEating(player) >= 0;

		if (holding) {
			int after = foodAfterEating(player);

			for (int i = 0; i < 10; i++) {
				int x = right - i * 8 - ICON;
				int full = i * 2 + 2;

				if (after >= full && level < full) {
					graphics.blitSprite(RenderType::guiTextured, FOOD_FULL, x, y, ICON, ICON, blinkAlpha | 0xFFFFFF);
				} else if (after == full - 1 && level < full - 1) {
					graphics.blitSprite(RenderType::guiTextured, FOOD_HALF, x, y, ICON, ICON, blinkAlpha | 0xFFFFFF);
				}
			}
		}

		if (!saturation.get()) {
			return;
		}

		for (int i = 0; i < 10; i++) {
			int x = right - i * 8 - ICON;
			drawOutline(graphics, x, y, Math.min(2.0F, value - i * 2) / 2.0F, SATURATION_COLOR);
		}
	}
}
