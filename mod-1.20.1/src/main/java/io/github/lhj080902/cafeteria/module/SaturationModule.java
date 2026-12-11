package io.github.lhj080902.cafeteria.module;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;

/**
 * 포화도 추정. 바닐라 서버는 포화도가 줄어도 배고픔 칸이 바뀌거나 포화도가 0 이 될 때만 알려 줘서,
 * 배고픔 막대의 포화도 표시(AppleSkin 등)가 달리고 싸워도 멈춰 있다. 그 사이에 줄어드는 만큼을 클라이언트가 서버와 같은 규칙으로 세서
 * 내 캐릭터의 포화도 값(FoodData)을 직접 줄인다. 서버 값이 오면 그 값으로 다시 맞춘다 (ClientPacketListenerMixin).
 * <ul>
 *   <li>소모도: 달리기 1m 0.1, 수영·물속 1m 0.01, 점프 0.05(달리며 0.2, LivingEntityMixin), 공격 0.1(PlayerMixin), 배고픔 효과.</li>
 *   <li>자연 회복·피해: 서버는 체력 1 을 채울 때 소모도 6, 맞을 때 0.1 을 쓰고 바로 체력을 보내 준다. 그 값을 받을 때 같은 만큼 넣어 둔다.</li>
 *   <li>소모도가 4 를 넘으면 4 를 빼고 포화도를 1 줄인다 (서버처럼 한 틱에 한 번). 배고픔 칸은 건드리지 않는다 (서버가 알려 준다).</li>
 * </ul>
 * 서버가 따로 쌓아 둔 소모도는 알 수 없어서 포화도가 1 쯤 어긋날 수 있다.
 */
public class SaturationModule extends Module {
	private float exhaustion;
	private float healthBeforeServer = -1.0F;
	private double lastX;
	private double lastY;
	private double lastZ;
	private boolean hasLast;

	public SaturationModule() {
		super("saturation_estimate", true);
	}

	private boolean counting(Player player) {
		return isEnabled() && player != null && player == Minecraft.getInstance().player && !player.getAbilities().invulnerable;
	}

	/** 내 캐릭터가 포화도를 깎는 행동을 했다 (값은 바닐라의 소모도). */
	public void addExhaustion(Player player, float amount) {
		if (counting(player)) {
			exhaustion = Math.min(exhaustion + Math.max(0.0F, amount), 40.0F);
		}
	}

	/** 서버가 체력·배고픔·포화도를 보내기 직전의 내 체력 (자연 회복을 알아채려고). */
	public void beforeServerFood(LocalPlayer player) {
		healthBeforeServer = player.getHealth();
	}

	/**
	 * 서버 값이 왔다. 포화도는 서버 값으로 바뀌었고, 4 가 안 되게 남아 있던 소모도는 서버에도 비슷하게 남아 있으니 그대로 두고,
	 * 서버가 이 값을 보내기 직전에 쓴 소모도(자연 회복, 피해)만 더한다.
	 */
	public void onServerFood(LocalPlayer player) {
		float change = healthBeforeServer < 0.0F ? 0.0F : player.getHealth() - healthBeforeServer;
		addExhaustion(player, healthExhaustion(change, player.getFoodData().getFoodLevel(), player.hasEffect(MobEffects.REGENERATION)));
		healthBeforeServer = -1.0F;
	}

	@Override
	public void tick(Minecraft minecraft) {
		LocalPlayer player = minecraft.player;

		if (!counting(player)) {
			hasLast = false;
			exhaustion = 0.0F;
			return;
		}

		double dx = player.getX() - lastX;
		double dy = player.getY() - lastY;
		double dz = player.getZ() - lastZ;

		// 순간이동(먼 거리)은 걸은 것이 아니다.
		if (hasLast && !player.isPassenger() && dx * dx + dz * dz < 100.0) {
			addExhaustion(player, movementExhaustion(player.isSwimming(), player.isEyeInFluid(FluidTags.WATER), player.isInWater(), player.onClimbable(),
				player.onGround(), player.isSprinting(), dx, dy, dz));
		}

		lastX = player.getX();
		lastY = player.getY();
		lastZ = player.getZ();
		hasLast = true;

		MobEffectInstance hunger = player.getEffect(MobEffects.HUNGER);

		if (hunger != null) {
			addExhaustion(player, 0.005F * (hunger.getAmplifier() + 1));
		}

		exhaustion = drain(player.getFoodData(), exhaustion);
	}

	/** 바닐라 ServerPlayer.checkMovementStatistics 와 같은 소모도. */
	public static float movementExhaustion(boolean swimming, boolean eyeInWater, boolean inWater, boolean climbing, boolean onGround, boolean sprinting,
		double dx, double dy, double dz) {
		if (swimming || eyeInWater) {
			return 0.01F * Math.round((float) Math.sqrt(dx * dx + dy * dy + dz * dz) * 100.0F) * 0.01F;
		}

		if (inWater) {
			return 0.01F * Math.round((float) Math.sqrt(dx * dx + dz * dz) * 100.0F) * 0.01F;
		}

		if (!climbing && onGround && sprinting) {
			return 0.1F * Math.round((float) Math.sqrt(dx * dx + dz * dz) * 100.0F) * 0.01F;
		}

		return 0.0F;
	}

	/**
	 * 서버가 보낸 체력이 change 만큼 바뀌었을 때 서버가 쓴 소모도. 맞았으면 0.1, 자연 회복이면 체력 1 당 6.
	 * 재생 효과나 즉시 치유처럼 한 번에 1 넘게 오른 것은 자연 회복이 아니다.
	 */
	public static float healthExhaustion(float change, int foodLevel, boolean regeneration) {
		if (change < 0.0F) {
			return 0.1F;
		}

		return change > 0.0F && change <= 1.0001F && foodLevel >= 18 && !regeneration ? 6.0F * change : 0.0F;
	}

	/** 바닐라 FoodData.tick 처럼 소모도가 4 를 넘으면 4 를 빼고 포화도를 1 줄인다. 남은 소모도를 돌려준다. */
	public static float drain(FoodData food, float exhaustion) {
		if (exhaustion > 4.0F) {
			exhaustion -= 4.0F;

			if (food.getSaturationLevel() > 0.0F) {
				food.setSaturation(Math.max(food.getSaturationLevel() - 1.0F, 0.0F));
			}
		}

		return exhaustion;
	}
}
