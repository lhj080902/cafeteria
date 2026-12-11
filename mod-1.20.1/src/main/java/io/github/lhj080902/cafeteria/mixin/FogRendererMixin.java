package io.github.lhj080902.cafeteria.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.module.NoFogModule;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FogRenderer.class)
public abstract class FogRendererMixin {
	/**
	 * 안개 제거: 지형·엔티티·입자에 쓰는 안개의 시작·끝 거리를 아주 멀리 보낸다. 색과 모양은 그대로 둔다.
	 * 하늘에 쓰는 안개(FOG_SKY)와 실명·어둠 효과의 안개는 건드리지 않는다.
	 * 1.20.1 의 setupFog 는 값을 돌려주지 않고 끝에서 셰이더 안개 거리를 직접 정하므로, 그 뒤(메서드 끝)에서 거리만 다시 정한다.
	 */
	@Inject(method = "setupFog", at = @At("TAIL"), require = 0)
	private static void cafeteria$clearFog(Camera camera, FogRenderer.FogMode mode, float renderDistance, boolean foggy, float partialTick, CallbackInfo ci) {
		if (mode != FogRenderer.FogMode.FOG_TERRAIN || !Modules.NO_FOG.isEnabled() || !Modules.NO_FOG.clears(camera.getFluidInCamera())) {
			return;
		}

		if (camera.getEntity() instanceof LivingEntity living && (living.hasEffect(MobEffects.BLINDNESS) || living.hasEffect(MobEffects.DARKNESS))) {
			return;
		}

		RenderSystem.setShaderFogStart(NoFogModule.FAR_START);
		RenderSystem.setShaderFogEnd(NoFogModule.FAR_END);
	}
}
