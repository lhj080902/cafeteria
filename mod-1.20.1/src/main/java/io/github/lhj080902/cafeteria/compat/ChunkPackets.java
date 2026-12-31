package io.github.lhj080902.cafeteria.compat;

import net.minecraft.world.level.chunk.storage.RegionFile;

import java.io.IOException;
import java.nio.file.Path;

/** 청크 패킷과, 그것을 저장하는 파일 (1.20.1). 청크 기억(chunkmemory)이 쓴다. */
public final class ChunkPackets {
	private ChunkPackets() {
	}

	/** 바닐라의 청크 저장 파일을 연다. 없으면 만든다. folder 는 파일이 있는 폴더다. */
	public static RegionFile open(Path file, Path folder) throws IOException {
		return new RegionFile(file, folder, false);
	}
}
