package io.github.lhj080902.cafeteria.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.lhj080902.cafeteria.Modules;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 비 입자 줄이기 (26.3 에서 빗방울 입자는 ClientLevel 이 만든다). 다른 모드와 겹쳐 적용하지 못하면 바닐라 비 그대로다. */
@Mixin(ClientLevel.class)
public abstract class ClientLevelMixin {
	/** 땅에 튀는 빗방울 입자(용암·마그마 블록·불붙은 모닥불 위에서는 연기)를 정한 비율만 만든다. 빗소리는 그대로 난다. */
	@WrapOperation(
		method = "tickWeatherEffects",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"),
		require = 0)
	private void cafeteria$fewerRainParticles(ClientLevel level, ParticleOptions particle, double x, double y, double z, double dx, double dy, double dz, Operation<Void> original) {
		if (Modules.RAIN.keepParticle()) {
			original.call(level, particle, x, y, z, dx, dy, dz);
		}
	}
}
