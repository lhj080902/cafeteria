package io.github.lhj080902.cafeteria.chunkmemory;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 서버가 청크를 보내 주는 자리. */
class ChunkAreaTest {
	@Test
	void reachesOneChunkPastTheRadiusAlongTheAxes() {
		assertTrue(ChunkArea.contains(100, -7, 8, 109, -7));
		assertFalse(ChunkArea.contains(100, -7, 8, 110, -7));
		assertTrue(ChunkArea.contains(100, -7, 8, 100, -16));
		assertFalse(ChunkArea.contains(100, -7, 8, 100, -17));
		assertFalse(ChunkArea.contains(0, 0, 8, 9, 9));
	}

	/** 1.21.4 부터의 서버가 보내는 범위(ChunkTrackingView.isWithinDistance, 바깥 테두리 포함) 밖을 채우지 않는다. 밖을 채우면 진짜 청크가 오지 않아 저장본이 계속 남는다. */
	@Test
	void staysInsideWhatNewServersSend() {
		for (int radius = 2; radius <= 32; radius++) {
			for (int x = -40; x <= 40; x++) {
				for (int z = -40; z <= 40; z++) {
					long dx = Math.max(0, Math.abs(x) - 2);
					long dz = Math.max(0, Math.abs(z) - 2);

					if (ChunkArea.contains(0, 0, radius, x, z)) {
						assertTrue(dx * dx + dz * dz < (long) radius * radius, radius + ": " + x + "," + z);
					}
				}
			}
		}
	}

	@Test
	void offsetsCoverTheAreaNearestFirst() {
		for (int radius : new int[] {2, 5, 8, 16, 32}) {
			int[] offsets = ChunkArea.offsets(radius);
			int count = 0;

			for (int x = -radius - 3; x <= radius + 3; x++) {
				for (int z = -radius - 3; z <= radius + 3; z++) {
					if (ChunkArea.contains(0, 0, radius, x, z)) {
						count++;
					}
				}
			}

			assertEquals(count * 2, offsets.length);
			assertEquals(0, offsets[0]);
			assertEquals(0, offsets[1]);
			int last = 0;

			for (int i = 0; i < offsets.length; i += 2) {
				assertTrue(ChunkArea.contains(0, 0, radius, offsets[i], offsets[i + 1]));
				int distance = offsets[i] * offsets[i] + offsets[i + 1] * offsets[i + 1];
				assertTrue(distance >= last);
				last = distance;
			}
		}
	}
}
