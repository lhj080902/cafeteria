package io.github.lhj080902.cafeteria.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.lhj080902.cafeteria.Modules;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 프리룩 중에는 카메라가 캐릭터의 시선 대신 프리룩 각도를 따라가게 하고, 줌 중에는 월드를 그리는 시야각을 줄인다. */
@Mixin(Camera.class)
public abstract class CameraMixin {
	@WrapOperation(method = "alignWithEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getViewYRot(F)F"))
	private float cafeteria$freelookYaw(Entity entity, float partialTick, Operation<Float> original) {
		return Modules.FREELOOK.isActive() ? Modules.FREELOOK.yaw() : original.call(entity, partialTick);
	}

	@WrapOperation(method = "alignWithEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getViewXRot(F)F"))
	private float cafeteria$freelookPitch(Entity entity, float partialTick, Operation<Float> original) {
		return Modules.FREELOOK.isActive() ? Modules.FREELOOK.pitch() : original.call(entity, partialTick);
	}

	/**
	 * 줌: 월드를 그릴 때 쓰는 시야각만 줄인다.
	 * 손(아이템)은 calculateHudFov 를 쓰므로 줌의 영향을 받지 않는다.
	 */
	@ModifyReturnValue(method = "calculateFov", at = @At("RETURN"))
	private float cafeteria$zoom(float fov) {
		return fov / Modules.ZOOM.currentFactor();
	}
}
