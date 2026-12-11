package io.github.lhj080902.cafeteria.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.platform.FramerateLimitTracker;
import io.github.lhj080902.cafeteria.Modules;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 백그라운드 절약: 창이 뒤로 가거나 최소화되면 FPS 제한을 낮춘다. 다른 모드와 겹쳐 적용하지 못하면 바닐라 제한 그대로다. */
@Mixin(FramerateLimitTracker.class)
public abstract class FramerateLimitTrackerMixin {
	@ModifyReturnValue(method = "getFramerateLimit", at = @At("RETURN"), require = 0)
	private int cafeteria$saveInBackground(int original) {
		return Modules.BACKGROUND_SAVER.limit(original, Minecraft.getInstance());
	}
}
