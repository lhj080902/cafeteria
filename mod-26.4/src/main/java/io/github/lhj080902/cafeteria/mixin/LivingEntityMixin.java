package io.github.lhj080902.cafeteria.mixin;

import io.github.lhj080902.cafeteria.Modules;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 포화도 추정 (SaturationModule): 점프 소모도. 서버는 ServerPlayer.jumpFromGround 에서 0.05(달리며 0.2)를 쌓는다. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
	@Inject(method = "jumpFromGround", at = @At("TAIL"), require = 0)
	private void cafeteria$countJump(CallbackInfo ci) {
		if ((Object) this instanceof Player player && player.level().isClientSide()) {
			Modules.SATURATION.addExhaustion(player, player.isSprinting() ? 0.2F : 0.05F);
		}
	}
}
