package io.github.lhj080902.cafeteria.test.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.lhj080902.cafeteria.test.SlowServer;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.PlayerChunkSender;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.function.LongPredicate;

/** 게임 테스트 전용 (SlowServer): 서버가 청크를 보내는 동안만, 아직 보내지 않기로 한 것을 대기 목록에서 빼 둔다. */
@Mixin(PlayerChunkSender.class)
public abstract class PlayerChunkSenderTestMixin {
	@Shadow
	@Final
	private LongSet pendingChunks;

	@WrapMethod(method = "sendNextChunks")
	private void cafeteriaTest$holdBack(ServerPlayer player, Operation<Void> original) {
		LongSet held = new LongOpenHashSet(pendingChunks);
		held.removeIf((LongPredicate) at -> SlowServer.sends((int) at, (int) (at >> 32)));
		pendingChunks.removeAll(held);
		original.call(player);
		pendingChunks.addAll(held);
	}
}
