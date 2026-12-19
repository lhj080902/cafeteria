package io.github.lhj080902.cafeteria.compat;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.module.HitboxModule;
import io.github.lhj080902.cafeteria.module.setting.ColorSetting;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/** 히트박스 그리기 (1.20.1: 바닐라 renderHitbox 자리, EntityRenderDispatcherMixin). 무엇을 어떤 색으로 그릴지는 HitboxModule 의 설정이 정한다. */
public final class HitboxRenderer {
	private HitboxRenderer() {
	}

	/** EntityRenderDispatcher#renderHitbox 대신 호출된다. poseStack 은 엔티티 위치로 이동된 상태다. */
	public static void render(PoseStack poseStack, VertexConsumer lines, Entity entity, float partialTick) {
		HitboxModule hitbox = Modules.HITBOX;

		if (!hitbox.shouldRender(entity)) {
			return;
		}

		boolean hurt = hitbox.hurtHighlight.get() && entity instanceof LivingEntity living && living.hurtTime > 0;
		ColorSetting lineColor = hurt ? hitbox.hurtColor : hitbox.color;
		AABB box = entity.getBoundingBox().move(-entity.getX(), -entity.getY(), -entity.getZ());
		LevelRenderer.renderLineBox(poseStack, lines, box, lineColor.red(), lineColor.green(), lineColor.blue(), 1.0F);

		if (hitbox.eyeLine.get() && entity instanceof LivingEntity) {
			float eye = entity.getEyeHeight();
			LevelRenderer.renderLineBox(poseStack, lines, box.minX, eye - 0.01F, box.minZ, box.maxX, eye + 0.01F, box.maxZ, 1.0F, 0.0F, 0.0F, 1.0F);
		}

		if (hitbox.lookVector.get()) {
			// 1.20.1 에는 ShapeRenderer.renderVector 가 없다. 바닐라 1.20.1 의 renderHitbox 가 시선을 그리는 방법 그대로 눈에서 시선 방향으로 2블록 선을 긋는다.
			float eye = entity.getEyeHeight();
			Vec3 look = entity.getViewVector(partialTick);
			Matrix4f pose = poseStack.last().pose();
			Matrix3f normal = poseStack.last().normal();
			lines.vertex(pose, 0.0F, eye, 0.0F).color(0, 0, 255, 255).normal(normal, (float) look.x, (float) look.y, (float) look.z).endVertex();
			lines.vertex(pose, (float) (look.x * 2.0), (float) (eye + look.y * 2.0), (float) (look.z * 2.0)).color(0, 0, 255, 255).normal(normal, (float) look.x, (float) look.y, (float) look.z).endVertex();
		}
	}
}
