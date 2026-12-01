package io.github.lhj080902.cafeteria.mixin;

import io.github.lhj080902.cafeteria.Modules;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSetHealthPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 포만도 추정: 서버가 체력·배고픔·포화도를 보내 주면 그 값으로 다시 맞추고, 그때까지 센 소모도를 비운다. */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
	@Inject(method = "handleSetHealth", at = @At("TAIL"), require = 0)
	private void cafeteria$foodSynced(ClientboundSetHealthPacket packet, CallbackInfo ci) {
		Modules.FOOD_INFO.onServerFood();
	}
}
