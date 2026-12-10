package io.github.lhj080902.cafeteria.module;

import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.module.setting.BooleanSetting;
import io.github.lhj080902.cafeteria.module.setting.ColorSetting;
import io.github.lhj080902.cafeteria.module.setting.ModeSetting;
import io.github.lhj080902.cafeteria.util.SoupCompat;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.util.ARGB;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 히트박스 표시. 바닐라의 F3+B 히트박스를 색상·대상 필터가 있는 버전으로 바꿔 그린다.
 * 바닐라와 똑같이 투명 상태인 엔티티와 "디버그 정보 축소" 서버에서는 표시하지 않는다.
 * 26.3 에서는 바닐라 히트박스가 디버그 기즈모라서, 같은 자리(DebugRenderer#emitGizmos)에서 기즈모로 그린다 (DebugRendererMixin).
 */
public class HitboxModule extends Module {
	public final ModeSetting target = add(new ModeSetting("hitbox_target", "all", "all", "living", "players"));
	public final ColorSetting color = add(new ColorSetting("hitbox_color", 0xFFFFFFFF));
	public final BooleanSetting hurtHighlight = add(new BooleanSetting("hitbox_hurt", true));
	public final ColorSetting hurtColor = add(new ColorSetting("hitbox_hurt_color", 0xFFFF5555));
	public final BooleanSetting eyeLine = add(new BooleanSetting("hitbox_eye", false));
	public final BooleanSetting lookVector = add(new BooleanSetting("hitbox_look", false));
	public final BooleanSetting showSelf = add(new BooleanSetting("hitbox_self", false));

	public HitboxModule() {
		super("hitbox", true);
	}

	/** 모드 설정 화면의 키 버튼이 바꾸는 키. */
	@Override
	public KeyMapping keyMapping() {
		return CafeteriaClient.hitboxKey;
	}

	public boolean shouldRender(Entity entity) {
		if (entity == Minecraft.getInstance().player && !showSelf.get()) {
			return false;
		}

		if (target.is("players")) {
			return entity instanceof Player;
		}

		return !target.is("living") || entity instanceof LivingEntity;
	}

	/**
	 * DebugRenderer#emitGizmos 끝에서 프레임마다 불린다. 엔티티는 바닐라 EntityHitboxDebugRenderer 와 같은 방법으로 고른다:
	 * 투명한 것, 보이지 않는 곳(시야 밖, 아직 그리지 않은 청크)에 있는 것, 1인칭일 때의 카메라 엔티티는 뺀다.
	 * SoupVisuals 의 히트박스가 켜져 있으면 그쪽이 그리도록 아무것도 그리지 않는다.
	 */
	public void emitGizmos(Frustum frustum, double camX, double camY, double camZ, float partialTick) {
		Minecraft minecraft = Minecraft.getInstance();

		if (!isEnabled() || minecraft.level == null || minecraft.showOnlyReducedInfo() || SoupCompat.hitboxesEnabled()) {
			return;
		}

		long chunkFadeDuration = Util.toMillis(minecraft.options.chunkSectionFadeInTime().get());

		for (Entity entity : minecraft.level.entitiesForRendering()) {
			if (entity.isInvisible() || !shouldRender(entity)) {
				continue;
			}

			// 바닐라처럼 엔티티마다 보간 값을 따로 구한다: 게임이 멈춘 동안 멈춘 엔티티는 1.0, 계속 움직이는 플레이어(와 플레이어를 태운 것)는 실제 보간 값.
			// 인수의 partialTick 은 게임이 멈추면 모든 엔티티에 1.0 이라서 그 플레이어들의 위치가 맞지 않는다.
			float entityPartialTick = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(!minecraft.level.tickRateManager().isEntityFrozen(entity));

			if (minecraft.levelExtractor.isEntityVisible(entity, frustum, camX, camY, camZ, entityPartialTick, chunkFadeDuration)
				&& (entity != minecraft.getCameraEntity() || minecraft.options.getCameraType() != CameraType.FIRST_PERSON)) {
				emitHitbox(entity, entityPartialTick);
			}
		}
	}

	/** 엔티티 하나의 상자와 (켰으면) 눈높이·시선. 바닐라처럼 마지막 틱의 상자를 보간한 위치로 옮겨 그린다. */
	private void emitHitbox(Entity entity, float partialTick) {
		Vec3 position = entity.getPosition(partialTick);
		AABB box = entity.getBoundingBox().move(position.subtract(entity.position()));
		boolean hurt = hurtHighlight.get() && entity instanceof LivingEntity living && living.hurtTime > 0;
		// 1.21.4 처럼 설정 색의 알파는 쓰지 않고 불투명하게 그린다 (알파가 0 인 색은 26.3 에서 보이지 않는다).
		// 선 두께는 1.21.4 와 같게 창 너비를 따른다 (최소 2.5).
		float width = Minecraft.getInstance().getWindow().getAppropriateLineWidth();
		Gizmos.cuboid(box, GizmoStyle.stroke(ARGB.opaque((hurt ? hurtColor : color).get()), width));
		Vec3 eye = position.add(0.0, entity.getEyeHeight(), 0.0);

		// 눈높이(빨강)와 시선(파랑)은 1.21.4 와 같은 색이다.
		if (eyeLine.get() && entity instanceof LivingEntity) {
			Gizmos.cuboid(new AABB(box.minX, eye.y - 0.01, box.minZ, box.maxX, eye.y + 0.01, box.maxZ), GizmoStyle.stroke(0xFFFF0000, width));
		}

		if (lookVector.get()) {
			Gizmos.line(eye, eye.add(entity.getViewVector(partialTick).scale(2.0)), 0xFF0000FF, width);
		}
	}
}
