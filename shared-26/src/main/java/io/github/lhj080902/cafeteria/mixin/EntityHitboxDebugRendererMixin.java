package io.github.lhj080902.cafeteria.mixin;

import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.util.SoupCompat;
import net.minecraft.client.renderer.debug.EntityHitboxDebugRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityHitboxDebugRenderer.class)
public abstract class EntityHitboxDebugRendererMixin {
	/**
	 * 모듈이 히트박스를 그리는 동안에는 F3+B 를 켜도 바닐라 히트박스를 그리지 않는다. 같은 엔티티에 두 번 그리지 않기 위한 것이다.
	 * 셋째 인수가 참인 호출은 바닐라의 서버 측 히트박스 디버그용이므로 그대로 둔다.
	 * SoupVisuals 의 히트박스가 켜져 있으면 모듈이 그리지 않으므로 바닐라 히트박스도 그대로 둔다.
	 */
	@Inject(method = "showHitboxes(Lnet/minecraft/world/entity/Entity;FZ)V", at = @At("HEAD"), cancellable = true)
	private void cafeteria$skipVanillaHitbox(Entity entity, float partialTick, boolean isServerEntity, CallbackInfo ci) {
		if (!isServerEntity && Modules.HITBOX.isEnabled() && !SoupCompat.hitboxesEnabled()) {
			ci.cancel();
		}
	}
}
