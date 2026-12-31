package io.github.lhj080902.cafeteria.mixin;

import io.github.lhj080902.cafeteria.chunkmemory.ChunkMemory;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundForgetLevelChunkPacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundSetChunkCacheCenterPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 청크 기억: 서버의 청크가 오고 가는 것과 시야가 옮겨 가는 것을 알린다. 다른 모드와 겹쳐 붙지 못하면 채우지 않을 뿐이다. */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
	@Inject(method = "handleLevelChunkWithLight", at = @At("TAIL"), require = 0)
	private void cafeteria$onChunk(ClientboundLevelChunkWithLightPacket packet, CallbackInfo ci) {
		ChunkMemory.received((ClientPacketListener) (Object) this, packet);
	}

	@Inject(method = "handleForgetLevelChunk", at = @At("TAIL"), require = 0)
	private void cafeteria$onForgetChunk(ClientboundForgetLevelChunkPacket packet, CallbackInfo ci) {
		ChunkMemory.forgotten((ClientPacketListener) (Object) this, packet.pos().x(), packet.pos().z());
	}

	/** 게임이 시야를 옮기기 전이어야 한다 (Visit.center). 이 자리는 접속 스레드에서도 불린다. */
	@Inject(method = "handleSetChunkCacheCenter", at = @At("HEAD"), require = 0)
	private void cafeteria$onViewCenter(ClientboundSetChunkCacheCenterPacket packet, CallbackInfo ci) {
		ChunkMemory.centerChanging((ClientPacketListener) (Object) this, packet.getX(), packet.getZ());
	}
}
