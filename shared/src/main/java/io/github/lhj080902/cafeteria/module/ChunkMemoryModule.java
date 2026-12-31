package io.github.lhj080902.cafeteria.module;

import io.github.lhj080902.cafeteria.chunkmemory.ChunkMemory;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Locale;

/** 청크 기억: 서버가 청크를 늦게 보내면, 전에 받아 저장해 둔 것을 먼저 보여 준다 (ChunkMemory). */
public class ChunkMemoryModule extends Module {
	/** 같은 일을 하는 모드. 둘이 함께 빈 자리를 채우면 어느 쪽이 채운 것인지 알 수 없다. */
	private static final boolean BOBBY = FabricLoader.getInstance().isModLoaded("bobby");

	public ChunkMemoryModule() {
		super("chunk_memory", true);
	}

	@Override
	public String lockedReason() {
		return BOBBY ? "cafeteria.locked.bobby" : null;
	}

	@Override
	public List<ModuleAction> actions() {
		return List.of(new ModuleAction("chunk_memory_clear", true, ChunkMemory::clear));
	}

	@Override
	public Component status() {
		if (ChunkMemory.isResting()) {
			return Component.translatable("cafeteria.status.chunk_memory_resting");
		}

		return Component.translatable("cafeteria.status.chunk_memory", String.format(Locale.ROOT, "%.1f", ChunkMemory.savedBytes() / 1048576.0), ChunkMemory.stats().filled());
	}
}
