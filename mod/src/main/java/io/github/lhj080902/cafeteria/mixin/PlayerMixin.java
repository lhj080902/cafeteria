package io.github.lhj080902.cafeteria.mixin;

import io.github.lhj080902.cafeteria.Modules;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 포만도 추정: 달리기·점프·수영·공격처럼 포화도를 깎는 행동(소모도)을 내 클라이언트에서도 센다.
 * 바닐라는 이 값을 서버에서만 쌓고, 포화도가 줄어도 배고픔 칸이 바뀔 때만 알려 줘서 화면의 포화도가 멈춰 있기 때문이다.
 */
@Mixin(Player.class)
public abstract class PlayerMixin {
	@Inject(method = "causeFoodExhaustion", at = @At("HEAD"), require = 0)
	private void cafeteria$countExhaustion(float amount, CallbackInfo ci) {
		Player self = (Player) (Object) this;

		if (self.level().isClientSide && self == Minecraft.getInstance().player && !self.getAbilities().invulnerable) {
			Modules.FOOD_INFO.addExhaustion(amount);
		}
	}
}
