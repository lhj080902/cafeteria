package io.github.lhj080902.cafeteria.fps.mixin;

import io.github.lhj080902.cafeteria.fps.Comparison;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
	/** 프레임 사이의 시간을 잰다 (/cafefps test). */
	@Inject(method = "renderFrame", at = @At("HEAD"))
	private void cafeteria$measure(boolean advanceGameTime, CallbackInfo ci) {
		Comparison.frame();
	}
}
