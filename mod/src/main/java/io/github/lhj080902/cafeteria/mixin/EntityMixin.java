package io.github.lhj080902.cafeteria.mixin;

import io.github.lhj080902.cafeteria.Modules;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 프리룩의 두 번째 그물: 마우스 움직임으로 내 캐릭터를 돌리는 Entity#turn 자체에서 가로챈다.
 * 평소에는 MouseHandlerMixin 이 바닐라 마우스 처리에서 먼저 가로채므로 여기까지 오지 않는다.
 * 마우스 입력을 자기 방식으로 처리하는 다른 모드(입력 스레드를 따로 두는 모드, 원시 입력 모드 등)가 바닐라 경로를 거치지 않고
 * 캐릭터를 돌릴 때, 프리룩 중인데 카메라는 멈추고 머리만 도는 일을 막는다.
 */
@Mixin(Entity.class)
public abstract class EntityMixin {
	/**
	 * 줌 감도 보정: 줌한 만큼 내 캐릭터의 회전량을 줄인다. 마우스 회전이 어느 길로 오든(바닐라, 다른 모드가 직접 부름) 여기를 지나므로
	 * 바닐라 마우스 처리(MouseHandlerMixin)가 아니라 여기서 한다.
	 */
	@ModifyVariable(method = "turn", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
	private double cafeteria$zoomYaw(double yaw) {
		return (Object) this == Minecraft.getInstance().player ? yaw * Modules.ZOOM.sensitivityScale() : yaw;
	}

	@ModifyVariable(method = "turn", at = @At("HEAD"), argsOnly = true, ordinal = 1, require = 0)
	private double cafeteria$zoomPitch(double pitch) {
		return (Object) this == Minecraft.getInstance().player ? pitch * Modules.ZOOM.sensitivityScale() : pitch;
	}

	@Inject(method = "turn", at = @At("HEAD"), cancellable = true, require = 0)
	private void cafeteria$freelookCatchTurn(double yaw, double pitch, CallbackInfo ci) {
		if (Modules.FREELOOK.isActive() && (Object) this == Minecraft.getInstance().player) {
			Modules.FREELOOK.turn(yaw, pitch);
			ci.cancel();
		}
	}
}
