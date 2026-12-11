package io.github.lhj080902.cafeteria.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import io.github.lhj080902.cafeteria.Modules;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 비 입자 줄이기. 다른 모드와 겹쳐 적용하지 못하면 바닐라 비 그대로다.
 * 1.20.1 에는 WeatherEffectRenderer 가 없고 같은 일을 LevelRenderer 가 한다 (tickRain, renderSnowAndRain). 다른 판과 이름을 맞추려고 파일 이름은 그대로 둔다.
 */
@Mixin(LevelRenderer.class)
public abstract class WeatherEffectRendererMixin {
	/** 땅에 튀는 빗방울 입자를 정한 비율만 만든다. 빗소리는 그대로 난다. */
	@WrapOperation(
		method = "tickRain",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"),
		require = 0)
	private void cafeteria$fewerRainParticles(ClientLevel level, ParticleOptions particle, double x, double y, double z, double dx, double dy, double dz, Operation<Void> original) {
		if (Modules.RAIN.keepParticle()) {
			original.call(level, particle, x, y, z, dx, dy, dz);
		}
	}

	/**
	 * 빗줄기 양 줄이기: 그릴 빗줄기·눈 칸 가운데 정한 비율만 남긴다. 칸의 위치로 정하므로 깜빡이지 않는다.
	 * 1.20.1 은 칸 목록을 만들지 않고 칸마다 바로 그린다. 칸마다 그 칸의 생물군계에 비·눈이 오는지 묻는 곳에서,
	 * 남기지 않을 칸은 "오지 않음"으로 답해 그 칸을 건너뛰게 한다. 묻기 바로 앞에서 위치 변수를 그 칸(블록 x, z)으로 맞춘다.
	 */
	@WrapOperation(
		method = "renderSnowAndRain",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/biome/Biome;hasPrecipitation()Z"),
		require = 0)
	private boolean cafeteria$fewerStreaks(Biome biome, Operation<Boolean> original, @Local BlockPos.MutableBlockPos column) {
		return original.call(biome) && Modules.RAIN.keepColumn(column.getX(), column.getZ());
	}

	/** 하늘에서 떨어지는 빗줄기·눈을 그리지 않는다 (설정을 켰을 때만). */
	@Inject(method = "renderSnowAndRain", at = @At("HEAD"), cancellable = true, require = 0)
	private void cafeteria$hideStreaks(LightTexture lightTexture, float partialTick, double cameraX, double cameraY, double cameraZ, CallbackInfo ci) {
		if (Modules.RAIN.hidesStreaks()) {
			ci.cancel();
		}
	}
}
