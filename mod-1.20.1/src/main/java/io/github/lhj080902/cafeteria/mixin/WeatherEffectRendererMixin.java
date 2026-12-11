package io.github.lhj080902.cafeteria.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.lhj080902.cafeteria.Modules;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import java.util.List;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 비 입자 줄이기. 다른 모드와 겹쳐 적용하지 못하면 바닐라 비 그대로다. */
@Mixin(WeatherEffectRenderer.class)
public abstract class WeatherEffectRendererMixin {
	/** 땅에 튀는 빗방울 입자를 정한 비율만 만든다. 빗소리는 그대로 난다. */
	@WrapOperation(
		method = "tickRainParticles",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"),
		require = 0)
	private void cafeteria$fewerRainParticles(ClientLevel level, ParticleOptions particle, double x, double y, double z, double dx, double dy, double dz, Operation<Void> original) {
		if (Modules.RAIN.keepParticle()) {
			original.call(level, particle, x, y, z, dx, dy, dz);
		}
	}

	/** 빗줄기 양 줄이기: 그릴 빗줄기·눈 칸 목록에서 정한 비율만 남긴다. 칸의 위치로 정하므로 깜빡이지 않는다. */
	@Inject(method = "collectColumnInstances", at = @At("TAIL"), require = 0)
	private void cafeteria$fewerStreaks(Level level, int ticks, float partialTick, Vec3 camera, int radius, List<?> rain, List<?> snow, CallbackInfo ci) {
		rain.removeIf(column -> !Modules.RAIN.keepColumn(((WeatherColumnAccessor) column).cafeteria$x(), ((WeatherColumnAccessor) column).cafeteria$z()));
		snow.removeIf(column -> !Modules.RAIN.keepColumn(((WeatherColumnAccessor) column).cafeteria$x(), ((WeatherColumnAccessor) column).cafeteria$z()));
	}

	/** 하늘에서 떨어지는 빗줄기·눈을 그리지 않는다 (설정을 켰을 때만). */
	@Inject(method = "render", at = @At("HEAD"), cancellable = true, require = 0)
	private void cafeteria$hideStreaks(Level level, MultiBufferSource buffers, int ticks, float partialTick, Vec3 camera, CallbackInfo ci) {
		if (Modules.RAIN.hidesStreaks()) {
			ci.cancel();
		}
	}
}
