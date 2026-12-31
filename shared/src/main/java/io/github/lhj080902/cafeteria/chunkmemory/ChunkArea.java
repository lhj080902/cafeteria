package io.github.lhj080902.cafeteria.chunkmemory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** 청크의 자리를 long 하나에 담는 법과, 서버가 청크를 보내 주는 자리 (시야 한가운데의 청크와 시야 거리로 정해진다). */
final class ChunkArea {
	private ChunkArea() {
	}

	static long at(int x, int z) {
		return x & 0xFFFFFFFFL | (long) z << 32;
	}

	static int x(long at) {
		return (int) at;
	}

	static int z(long at) {
		return (int) (at >> 32);
	}

	/**
	 * 1.20.1 의 서버가 쓰는 범위(ChunkMap.isChunkInRange)다. 그 뒤의 서버는 모서리를 조금 더 보내지만 이것을 모두 품으므로, 여기 든 자리에는 언젠가 진짜 청크가 온다.
	 */
	static boolean contains(int centerX, int centerZ, int radius, int x, int z) {
		int dx = Math.max(0, Math.abs(x - centerX) - 1);
		int dz = Math.max(0, Math.abs(z - centerZ) - 1);
		long far = Math.max(0, Math.max(dx, dz) - 1);
		long near = Math.min(dx, dz);
		return near * near + far * far < (long) radius * radius;
	}

	/** 한가운데에서 본 자리들. dx 와 dz 를 번갈아 담고, 가까운 것부터 늘어놓는다. */
	static int[] offsets(int radius) {
		List<int[]> found = new ArrayList<>();

		for (int x = -radius - 2; x <= radius + 2; x++) {
			for (int z = -radius - 2; z <= radius + 2; z++) {
				if (contains(0, 0, radius, x, z)) {
					found.add(new int[] {x, z});
				}
			}
		}

		found.sort(Comparator.comparingInt(at -> at[0] * at[0] + at[1] * at[1]));
		int[] offsets = new int[found.size() * 2];

		for (int i = 0; i < found.size(); i++) {
			offsets[i * 2] = found.get(i)[0];
			offsets[i * 2 + 1] = found.get(i)[1];
		}

		return offsets;
	}
}
