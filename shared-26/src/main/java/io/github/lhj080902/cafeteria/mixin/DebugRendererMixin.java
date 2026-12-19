package io.github.lhj080902.cafeteria.mixin;

import io.github.lhj080902.cafeteria.compat.HitboxRenderer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.debug.DebugRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 히트박스: 26.3 의 바닐라 히트박스(F3+B)는 월드 추출 중에 디버그 기즈모로 그려진다.
 * 바닐라 디버그 기즈모를 다 낸 바로 뒤에 우리 히트박스를 같은 방법으로 더한다. 여기서는 기즈모를 받는 곳이 정해져 있다.
 */
@Mixin(DebugRenderer.class)
public abstract class DebugRendererMixin {
	@Inject(method = "emitGizmos(Lnet/minecraft/client/renderer/culling/Frustum;DDDF)V", at = @At("TAIL"))
	private void cafeteria$emitHitboxes(Frustum frustum, double camX, double camY, double camZ, float partialTick, CallbackInfo ci) {
		HitboxRenderer.emitGizmos(frustum, camX, camY, camZ, partialTick);
	}
}
