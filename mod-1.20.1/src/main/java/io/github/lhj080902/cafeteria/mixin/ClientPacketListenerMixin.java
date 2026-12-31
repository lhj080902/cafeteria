package io.github.lhj080902.cafeteria.mixin;

import com.mojang.authlib.GameProfile;
import io.github.lhj080902.cafeteria.chunkmemory.ChunkMemory;
import io.github.lhj080902.cafeteria.fastpack.FastPack;
import io.github.lhj080902.cafeteria.fastpack.ServerJoinKeeper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.telemetry.WorldSessionTelemetryManager;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundForgetLevelChunkPacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundSetChunkCacheCenterPacket;
import net.minecraft.network.protocol.game.ServerboundResourcePackPacket;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * FastPack: 서버에 들어가는 것과 서버 리소스팩을 거절하는 것을 남겨 둔 팩을 다루는 쪽(ServerJoinKeeper)에 알린다 (1.20.1 의 서버 팩 클래스는 이것을 스스로 알지 못한다).
 * 청크 기억: 서버의 청크가 오고 가는 것과 시야가 옮겨 가는 것을 알린다. 다른 모드와 겹쳐 붙지 못하면 채우지 않을 뿐이다.
 */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
	/**
	 * FastPack: 서버에 들어간다 (접속이 게임 단계로 넘어왔다). 접속 스레드에서, 서버가 무엇이든 보내기 전에 불린다.
	 * 싱글 월드(메모리 접속)는 서버가 아니다. 그쪽은 MinecraftMixin 의 doWorldLoad 가 맡는다.
	 */
	@Inject(method = "<init>", at = @At("TAIL"), require = 0)
	private void cafeteria$onJoinServer(Minecraft minecraft, Screen screen, Connection connection, @Nullable ServerData serverData, GameProfile profile,
		WorldSessionTelemetryManager telemetry, CallbackInfo ci) {
		if (FastPack.standalonePresent() || connection.isMemoryConnection() || !(minecraft.getDownloadedPackSource() instanceof ServerJoinKeeper keeper)) {
			return;
		}

		keeper.cafeteria$joinServer(connection, serverData != null && serverData.getResourcePackStatus() == ServerData.ServerPackStatus.DISABLED);
	}

	/** FastPack: 서버 리소스팩을 받지 않겠다고 알리기 직전 (물음의 "아니요"·"연결 끊기", 사용 안 함으로 해 둔 서버). */
	@Inject(method = "send(Lnet/minecraft/network/protocol/game/ServerboundResourcePackPacket$Action;)V", at = @At("HEAD"), require = 0)
	private void cafeteria$onPackResponse(ServerboundResourcePackPacket.Action action, CallbackInfo ci) {
		if (action == ServerboundResourcePackPacket.Action.DECLINED && !FastPack.standalonePresent()
			&& Minecraft.getInstance().getDownloadedPackSource() instanceof ServerJoinKeeper keeper) {
			keeper.cafeteria$declinePacks();
		}
	}

	@Inject(method = "handleLevelChunkWithLight", at = @At("TAIL"), require = 0)
	private void cafeteria$onChunk(ClientboundLevelChunkWithLightPacket packet, CallbackInfo ci) {
		ChunkMemory.received((ClientPacketListener) (Object) this, packet);
	}

	@Inject(method = "handleForgetLevelChunk", at = @At("TAIL"), require = 0)
	private void cafeteria$onForgetChunk(ClientboundForgetLevelChunkPacket packet, CallbackInfo ci) {
		ChunkMemory.forgotten((ClientPacketListener) (Object) this, packet.getX(), packet.getZ());
	}

	/** 게임이 시야를 옮기기 전이어야 한다 (Visit.center). 이 자리는 접속 스레드에서도 불린다. */
	@Inject(method = "handleSetChunkCacheCenter", at = @At("HEAD"), require = 0)
	private void cafeteria$onViewCenter(ClientboundSetChunkCacheCenterPacket packet, CallbackInfo ci) {
		ChunkMemory.centerChanging((ClientPacketListener) (Object) this, packet.getX(), packet.getZ());
	}
}
