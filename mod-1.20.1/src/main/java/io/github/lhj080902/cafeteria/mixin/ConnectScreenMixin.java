package io.github.lhj080902.cafeteria.mixin;

import io.github.lhj080902.cafeteria.fastpack.FastPack;
import io.github.lhj080902.cafeteria.fastpack.FastPackServer;
import io.github.lhj080902.cafeteria.jamsucraft.Jamsucraft;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ConnectScreen.class)
public abstract class ConnectScreenMixin {
	/**
	 * 잠수크래프트: 잠수 중인 서버면 여기서 멈추고 잠수가 끊기기를 기다렸다가 같은 인수로 다시 부른다 (Jamsucraft.joining). 멈춘 접속은 FastPack 에 알리지 않는다.
	 * FastPack: 서버 접속을 시작할 때 어느 서버로 가는지 적어 둔다 (FastPackServer).
	 * 이 연결점을 찾지 못하면 연결의 상대 주소를 기다려서 쓴다.
	 * 1.20.1 에는 서버가 다른 주소로 넘기는 일(transfer)이 없어서, 여기서 시작하는 접속은 모두 사용자가 고른 접속이다.
	 */
	@Inject(method = "startConnecting", at = @At("HEAD"), cancellable = true, require = 0)
	private static void cafeteria$beforeConnecting(Screen parent, Minecraft minecraft, ServerAddress address, ServerData data, boolean quickPlay, CallbackInfo ci) {
		Runnable again = () -> ConnectScreen.startConnecting(parent, minecraft, address, data, quickPlay);

		if (!Jamsucraft.joining(parent, address, data, false, again)) {
			ci.cancel();
			return;
		}

		if (FastPack.standalonePresent()) {
			return;
		}

		FastPackServer.connecting(address.getHost(), address.getPort(), false);
	}
}
