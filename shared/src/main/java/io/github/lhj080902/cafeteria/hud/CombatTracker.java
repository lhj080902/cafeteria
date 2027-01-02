package io.github.lhj080902.cafeteria.hud;

import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.util.MathUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 콤보와 리치(공격 거리) 표시를 위한 전투 기록.
 * 모두 내 클라이언트가 이미 알고 있는 정보(내가 누구를 때렸는지, 상대가 맞는 동작을 했는지)만 사용한다.
 */
public final class CombatTracker {
	/** 공격 후 이 시간 안에 상대가 맞는 동작을 하면 적중으로 본다 (핑이 높아도 인정되도록 1초). */
	private static final int CONFIRM_TICKS = 20;

	private static int tick;
	private static int targetId = -1;
	private static int attackTick = -CONFIRM_TICKS - 1;
	/** 지난 틱에 본 상대의 hurtTime. 이 값보다 커지면 상대가 "새로 맞은" 것이다. */
	private static int targetHurtTime;
	private static int combo;
	/** 화면에 띄울 콤보. 내가 맞아서 콤보가 끊겨도 유지 시간까지는 마지막 숫자가 남는다. */
	private static int lastCombo;
	private static int lastHitTick;
	private static double reach = -1.0;
	private static int reachTick;
	private static int ownHurtTime;

	private CombatTracker() {
	}

	/** 내가 엔티티를 공격했을 때 호출된다. */
	public static void onAttack(Minecraft minecraft, Entity target) {
		if (minecraft.player == null || !(target instanceof LivingEntity living)) {
			return;
		}

		Vec3 eye = minecraft.player.getEyePosition();

		if (minecraft.hitResult instanceof EntityHitResult hit && hit.getEntity() == target) {
			// 조준선이 실제로 닿은 지점까지의 거리
			reach = eye.distanceTo(hit.getLocation());
		} else {
			AABB box = target.getBoundingBox();
			reach = eye.distanceTo(new Vec3(MathUtil.clamp(eye.x, box.minX, box.maxX), MathUtil.clamp(eye.y, box.minY, box.maxY), MathUtil.clamp(eye.z, box.minZ, box.maxZ)));
		}

		reachTick = tick;

		// 상대가 바뀌면 그 상대의 현재 상태부터 다시 지켜본다. 같은 상대를 연타하는 동안에는 기록을 이어 간다.
		if (targetId != target.getId()) {
			targetId = target.getId();
			targetHurtTime = living.hurtTime;
		}

		attackTick = tick;
	}

	public static void tick(Minecraft minecraft) {
		tick++;

		if (minecraft.player == null || minecraft.level == null) {
			reset();
			return;
		}

		// 내가 새로 맞으면 콤보가 끊긴다.
		int hurtTime = minecraft.player.hurtTime;

		if (hurtTime > ownHurtTime) {
			combo = 0;
		}

		ownHurtTime = hurtTime;

		if (minecraft.level.getEntity(targetId) instanceof LivingEntity living) {
			// hurtTime 은 맞는 순간 최댓값이 되고 매 틱 줄어든다. 값이 커졌다면 방금 새로 맞은 것이고,
			// 내가 공격한 직후라면 내 공격이 들어간 것으로 본다.
			if (living.hurtTime > targetHurtTime && tick - attackTick <= CONFIRM_TICKS) {
				combo++;
				lastCombo = combo;
				lastHitTick = tick;
			}

			targetHurtTime = living.hurtTime;
		} else {
			targetId = -1;
		}

		// 유지 시간 안에 다시 때리지 못하면 콤보가 끊긴다. 띄운 숫자도 함께 지워서, 나중에 유지 시간을 늘려도 끊긴 콤보가 되살아나지 않게 한다.
		if (tick - lastHitTick > Modules.COMBO.hold.ticks()) {
			combo = 0;
			lastCombo = 0;
		}
	}

	/** 콤보와 리치를 모두 지운다: 플레이어가 없을 때(위의 tick)와 서버에 들어갔을 때. */
	public static void reset() {
		targetId = -1;
		combo = 0;
		lastCombo = 0;
		reach = -1.0;
		ownHurtTime = 0;
	}

	/** 지금 세고 있는 콤보. 화면은 lastCombo 를 보여 준다. (게임 테스트용) */
	public static int combo() {
		return combo;
	}

	/** 화면에 띄울 콤보. 마지막으로 때린 뒤 유지 시간이 지났으면 0. */
	public static int lastCombo() {
		return lastCombo;
	}

	/** 마지막 공격의 거리(블록). 그 뒤 ticks 틱이 지났거나 공격한 적이 없으면 음수. */
	public static double reach(int ticks) {
		return tick - reachTick <= ticks ? reach : -1.0;
	}

	/** 마지막으로 맞은 공격의 거리(블록). 그 뒤 ticks 틱이 지났거나 맞은 적이 없으면 음수. */
	public static double reachTaken(int ticks) {
		return -1.0;
	}
}
