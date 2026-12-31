package io.github.lhj080902.cafeteria.test.mixin;

import io.github.lhj080902.cafeteria.test.SlowServer;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.LinkedHashMap;
import java.util.Map;

/** 게임 테스트 전용 (SlowServer): 1.20.1 의 서버는 청크를 바로 보내므로, 아직 보내지 않기로 한 것은 들고 있다가 허락되면 보낸다. */
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerTestMixin {
	@Shadow
	public ServerGamePacketListenerImpl connection;
	@Unique
	private final Map<ChunkPos, Packet<?>> cafeteriaTest$held = new LinkedHashMap<>();

	@Inject(method = "trackChunk", at = @At("HEAD"), cancellable = true)
	private void cafeteriaTest$hold(ChunkPos pos, Packet<?> packet, CallbackInfo ci) {
		if (!SlowServer.sends(pos.x, pos.z)) {
			cafeteriaTest$held.put(pos, packet);
			ci.cancel();
		}
	}

	/** 보낸 적이 없는 청크는 치우라고 하지도 않는다. */
	@Inject(method = "untrackChunk", at = @At("HEAD"), cancellable = true)
	private void cafeteriaTest$drop(ChunkPos pos, CallbackInfo ci) {
		if (cafeteriaTest$held.remove(pos) != null) {
			ci.cancel();
		}
	}

	@Inject(method = "tick", at = @At("HEAD"))
	private void cafeteriaTest$sendHeld(CallbackInfo ci) {
		cafeteriaTest$held.entrySet().removeIf(held -> {
			if (!SlowServer.sends(held.getKey().x, held.getKey().z)) {
				return false;
			}

			connection.send(held.getValue());
			return true;
		});
	}
}
