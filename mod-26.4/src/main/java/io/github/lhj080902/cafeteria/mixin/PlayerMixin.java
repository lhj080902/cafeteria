package io.github.lhj080902.cafeteria.mixin;

import io.github.lhj080902.cafeteria.Modules;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 포화도 추정 (SaturationModule): 공격처럼 내 클라이언트에서도 불리는 소모도를 센다. 바닐라는 이 값을 서버에서만 쌓는다. */
@Mixin(Player.class)
public abstract class PlayerMixin {
	@Inject(method = "causeFoodExhaustion", at = @At("HEAD"), require = 0)
	private void cafeteria$countExhaustion(float amount, CallbackInfo ci) {
		Player self = (Player) (Object) this;

		if (self.level().isClientSide()) {
			Modules.SATURATION.addExhaustion(self, amount);
		}
	}
}
