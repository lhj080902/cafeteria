package io.github.lhj080902.cafeteria.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.lhj080902.cafeteria.Modules;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 토글 달리기 유지: 부활할 때 바닐라가 토글 키를 끄더라도, 달리기 토글이 켜져 있었으면 다시 켠다. 적용하지 못하면 바닐라 그대로다. */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {
	@WrapOperation(method = "respawn", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/KeyMapping;resetToggleKeys()V"), require = 0)
	private void cafeteria$keepSprintToggle(Operation<Void> original) {
		Minecraft minecraft = Minecraft.getInstance();
		KeyMapping sprint = minecraft.options.keySprint;
		boolean keep = Modules.KEEP_SPRINT.isEnabled() && minecraft.options.toggleSprint().get() && sprint.isDown();
		original.call();

		// 토글 방식의 키는 setDown(true) 를 받을 때마다 켜짐·꺼짐이 바뀐다. 방금 꺼졌으므로 한 번 누르면 다시 켜진다.
		if (keep && !sprint.isDown()) {
			sprint.setDown(true);
		}
	}
}
