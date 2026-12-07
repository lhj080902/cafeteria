package io.github.lhj080902.cafeteria.mixin;

import io.github.lhj080902.cafeteria.Modules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSetHealthPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 포화도 추정 (SaturationModule): 서버가 체력·배고픔·포화도를 보내 주면 그 값으로 다시 맞춘다. */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
	/** 패킷 스레드에서 클라이언트 스레드로 넘어온 뒤(체력을 바꾸기 직전)의 체력을 적어 둔다. */
	@Inject(method = "handleSetHealth", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;hurtTo(F)V"), require = 0)
	private void cafeteria$beforeFoodSync(ClientboundSetHealthPacket packet, CallbackInfo ci) {
		Modules.SATURATION.beforeServerFood(Minecraft.getInstance().player);
	}

	@Inject(method = "handleSetHealth", at = @At("TAIL"), require = 0)
	private void cafeteria$foodSynced(ClientboundSetHealthPacket packet, CallbackInfo ci) {
		Modules.SATURATION.onServerFood(Minecraft.getInstance().player);
	}
}
