package io.github.lhj080902.cafeteria.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.module.NoFogModule;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FogRenderer.class)
public abstract class FogRendererMixin {
	/**
	 * 안개 제거: 지형·엔티티·입자에 쓰는 안개(환경 안개와 렌더 거리 안개)의 시작·끝 거리를 아주 멀리 보낸다. 색은 그대로 둔다.
	 * 구름 흐림도(cloudEnd)도 1.21.4 처럼 멀리 보낸다. 하늘 안개(skyEnd)와 실명·어둠 효과의 안개는 건드리지 않는다.
	 */
	@ModifyReturnValue(method = "setupFog", at = @At("RETURN"), require = 0)
	private FogData cafeteria$clearFog(FogData fog, Camera camera, int renderDistanceInChunks, DeltaTracker deltaTracker, float darkenWorldAmount, ClientLevel level, boolean thickenFog) {
		if (!Modules.NO_FOG.isEnabled() || !Modules.NO_FOG.clears(camera.getFogType())) {
			return fog;
		}

		if (camera.entity() instanceof LivingEntity living && (living.hasEffect(MobEffects.BLINDNESS) || living.hasEffect(MobEffects.DARKNESS))) {
			return fog;
		}

		fog.environmentalStart = NoFogModule.FAR_START;
		fog.environmentalEnd = NoFogModule.FAR_END;
		fog.renderDistanceStart = NoFogModule.FAR_START;
		fog.renderDistanceEnd = NoFogModule.FAR_END;
		fog.cloudEnd = NoFogModule.FAR_END;
		return fog;
	}
}
