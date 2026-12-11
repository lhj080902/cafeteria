package io.github.lhj080902.cafeteria.mixin;

import io.github.lhj080902.cafeteria.Modules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.multiplayer.ServerData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 게임 중 서버 목록: 게임 중에 연 서버 목록에서 서버를 고르면 지금 세계에서 나와 그 서버로 바로 접속한다 (ServerListModule). */
@Mixin(JoinMultiplayerScreen.class)
public abstract class JoinMultiplayerScreenMixin {
	@Inject(method = "join", at = @At("HEAD"), cancellable = true, require = 0)
	private void cafeteria$switchServer(ServerData server, CallbackInfo ci) {
		if (Modules.SERVER_LIST.switchTo(Minecraft.getInstance(), server)) {
			ci.cancel();
		}
	}
}
