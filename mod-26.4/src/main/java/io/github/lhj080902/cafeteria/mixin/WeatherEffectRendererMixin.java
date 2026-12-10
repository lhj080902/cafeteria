package io.github.lhj080902.cafeteria.mixin;

import io.github.lhj080902.cafeteria.Modules;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 빗줄기 줄이기 (빗방울 입자는 ClientLevelMixin). 다른 모드와 겹쳐 적용하지 못하면 바닐라 비 그대로다. */
@Mixin(WeatherEffectRenderer.class)
public abstract class WeatherEffectRendererMixin {
	/**
	 * 빗줄기 양 줄이기: 이번 프레임에 그릴 빗줄기·눈 칸 목록에서 정한 비율만 남긴다. 칸의 위치로 정하므로 깜빡이지 않는다.
	 * 빗줄기 숨기기를 켰으면 두 목록을 다 비워서 하늘에서 떨어지는 빗줄기·눈을 그리지 않는다.
	 */
	@Inject(method = "extractRenderState", at = @At("TAIL"), require = 0)
	private void cafeteria$fewerStreaks(ClientLevel level, float partialTick, Vec3 cameraPos, WeatherRenderState state, CallbackInfo ci) {
		if (Modules.RAIN.hidesStreaks()) {
			state.rainColumns.clear();
			state.snowColumns.clear();
			return;
		}

		state.rainColumns.removeIf(column -> !Modules.RAIN.keepColumn(column.x(), column.z()));
		state.snowColumns.removeIf(column -> !Modules.RAIN.keepColumn(column.x(), column.z()));
	}
}
