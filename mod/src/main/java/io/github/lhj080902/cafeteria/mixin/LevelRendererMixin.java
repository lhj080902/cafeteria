package io.github.lhj080902.cafeteria.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import io.github.lhj080902.cafeteria.Modules;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
	/** 엔티티 제한: 이번 틱에 숨기기로 한 먼 엔티티는 그릴 목록에 넣지 않는다. 다른 모드와 겹쳐 적용하지 못하면 제한만 동작하지 않는다. */
	@ModifyExpressionValue(
		method = "collectVisibleEntities",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;shouldRender(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/culling/Frustum;DDD)Z"),
		require = 0
	)
	private boolean cafeteria$limitEntities(boolean original, @Local Entity entity) {
		return original && !Modules.ENTITY_LIMIT.hides(entity);
	}
}
