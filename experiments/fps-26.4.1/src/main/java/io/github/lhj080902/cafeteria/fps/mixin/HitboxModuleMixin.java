package io.github.lhj080902.cafeteria.fps.mixin;

import io.github.lhj080902.cafeteria.fps.HitboxFilter;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Cafeteria 의 히트박스를 장식과 클릭 상자에 그리지 않는다 (HitboxFilter). */
@Pseudo
@Mixin(targets = "io.github.lhj080902.cafeteria.module.HitboxModule", remap = false)
public abstract class HitboxModuleMixin {
	@Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true, require = 0)
	private void cafeteria$skipDecorations(Entity entity, CallbackInfoReturnable<Boolean> cir) {
		if (HitboxFilter.skips(entity)) {
			cir.setReturnValue(false);
		}
	}
}
