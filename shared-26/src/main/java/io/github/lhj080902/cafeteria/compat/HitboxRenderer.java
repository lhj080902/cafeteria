package io.github.lhj080902.cafeteria.compat;

import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.module.HitboxModule;
import io.github.lhj080902.cafeteria.util.SoupCompat;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.util.ARGB;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 히트박스 그리기 (26.3, 26.4). 무엇을 어떤 색으로 그릴지는 HitboxModule 의 설정이 정한다.
 * 26.x 에서는 바닐라 히트박스가 디버그 기즈모라서, 같은 자리(DebugRenderer#emitGizmos)에서 기즈모로 그린다 (DebugRendererMixin).
 */
public final class HitboxRenderer {
	private HitboxRenderer() {
	}

	/**
	 * DebugRenderer#emitGizmos 끝에서 프레임마다 불린다. 엔티티는 바닐라 EntityHitboxDebugRenderer 와 같은 방법으로 고른다:
	 * 투명한 것, 보이지 않는 곳(시야 밖, 아직 그리지 않은 청크)에 있는 것, 1인칭일 때의 카메라 엔티티는 뺀다.
	 * SoupVisuals 의 히트박스가 켜져 있으면 그쪽이 그리도록 아무것도 그리지 않는다.
	 */
	public static void emitGizmos(Frustum frustum, double camX, double camY, double camZ, float partialTick) {
		HitboxModule hitbox = Modules.HITBOX;
		Minecraft minecraft = Minecraft.getInstance();

		if (!hitbox.isEnabled() || minecraft.level == null || minecraft.showOnlyReducedInfo() || SoupCompat.hitboxesEnabled()) {
			return;
		}

		long chunkFadeDuration = Util.toMillis(minecraft.options.chunkSectionFadeInTime().get());

		for (Entity entity : minecraft.level.entitiesForRendering()) {
			if (entity.isInvisible() || !hitbox.shouldRender(entity)) {
				continue;
			}

			// 바닐라처럼 엔티티마다 보간 값을 따로 구한다: 게임이 멈춘 동안 멈춘 엔티티는 1.0, 계속 움직이는 플레이어(와 플레이어를 태운 것)는 실제 보간 값.
			// 인수의 partialTick 은 게임이 멈추면 모든 엔티티에 1.0 이라서 그 플레이어들의 위치가 맞지 않는다.
			float entityPartialTick = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(!minecraft.level.tickRateManager().isEntityFrozen(entity));

			if (minecraft.levelExtractor.isEntityVisible(entity, frustum, camX, camY, camZ, entityPartialTick, chunkFadeDuration)
				&& (entity != minecraft.getCameraEntity() || minecraft.options.getCameraType() != CameraType.FIRST_PERSON)) {
				emitHitbox(hitbox, entity, entityPartialTick);
			}
		}
	}

	/** 엔티티 하나의 상자와 (켰으면) 눈높이·시선. 바닐라처럼 마지막 틱의 상자를 보간한 위치로 옮겨 그린다. */
	private static void emitHitbox(HitboxModule hitbox, Entity entity, float partialTick) {
		Vec3 position = entity.getPosition(partialTick);
		AABB box = entity.getBoundingBox().move(position.subtract(entity.position()));
		boolean hurt = hitbox.hurtHighlight.get() && entity instanceof LivingEntity living && living.hurtTime > 0;
		// 1.21.4 처럼 설정 색의 알파는 쓰지 않고 불투명하게 그린다 (알파가 0 인 색은 26.3 에서 보이지 않는다).
		// 선 두께는 1.21.4 와 같게 창 너비를 따른다 (최소 2.5).
		float width = Minecraft.getInstance().getWindow().getAppropriateLineWidth();
		Gizmos.cuboid(box, GizmoStyle.stroke(ARGB.opaque((hurt ? hitbox.hurtColor : hitbox.color).get()), width));
		Vec3 eye = position.add(0.0, entity.getEyeHeight(), 0.0);

		// 눈높이(빨강)와 시선(파랑)은 1.21.4 와 같은 색이다.
		if (hitbox.eyeLine.get() && entity instanceof LivingEntity) {
			Gizmos.cuboid(new AABB(box.minX, eye.y - 0.01, box.minZ, box.maxX, eye.y + 0.01, box.maxZ), GizmoStyle.stroke(0xFFFF0000, width));
		}

		if (hitbox.lookVector.get()) {
			Gizmos.line(eye, eye.add(entity.getViewVector(partialTick).scale(2.0)), 0xFF0000FF, width);
		}
	}
}
