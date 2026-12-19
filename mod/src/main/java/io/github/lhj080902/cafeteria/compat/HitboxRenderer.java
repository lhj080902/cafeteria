package io.github.lhj080902.cafeteria.compat;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.module.HitboxModule;
import io.github.lhj080902.cafeteria.module.setting.ColorSetting;
import net.minecraft.client.renderer.ShapeRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;

/** 히트박스 그리기 (1.21.4: 바닐라 renderHitbox 자리, EntityRenderDispatcherMixin). 무엇을 어떤 색으로 그릴지는 HitboxModule 의 설정이 정한다. */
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
		ShapeRenderer.renderLineBox(poseStack, lines, box, lineColor.red(), lineColor.green(), lineColor.blue(), 1.0F);

		if (hitbox.eyeLine.get() && entity instanceof LivingEntity) {
			float eye = entity.getEyeHeight();
			ShapeRenderer.renderLineBox(poseStack, lines, box.minX, eye - 0.01F, box.minZ, box.maxX, eye + 0.01F, box.maxZ, 1.0F, 0.0F, 0.0F, 1.0F);
		}

		if (hitbox.lookVector.get()) {
			ShapeRenderer.renderVector(poseStack, lines, new Vector3f(0.0F, entity.getEyeHeight(), 0.0F), entity.getViewVector(partialTick).scale(2.0), 0xFF0000FF);
		}
	}
}
