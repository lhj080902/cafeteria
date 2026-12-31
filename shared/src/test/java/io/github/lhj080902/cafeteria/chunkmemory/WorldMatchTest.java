package io.github.lhj080902.cafeteria.chunkmemory;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 저장해 둔 지형과 서버가 보낸 지형을 견주어 같은 월드인지 가리는 규칙. */
class WorldMatchTest {
	@Test
	void sameTerrainCounts() {
		assertEquals(1, WorldMatch.compare(Terrain.natural(1), Terrain.natural(1)));
	}

	@Test
	void otherTerrainCountsAgainst() {
		assertEquals(-2, WorldMatch.compare(Terrain.natural(1), Terrain.natural(2)));
	}

	@Test
	void sameTerrainWithSomeBuildingStillCounts() {
		long[] changed = Terrain.natural(1);

		for (int i = 0; i < 10; i++) {
			changed[i * 3] += 5;
		}

		assertEquals(1, WorldMatch.compare(Terrain.natural(1), changed));
	}

	/** 반쯤 바뀐 곳은 같은 월드의 공사장일 수도, 다른 월드일 수도 있다. 어느 쪽으로도 세지 않는다. */
	@Test
	void halfChangedTerrainSaysNothing() {
		long[] changed = Terrain.natural(1);

		for (int i = 0; i < 20; i++) {
			changed[i] += 5;
		}

		assertEquals(0, WorldMatch.compare(Terrain.natural(1), changed));
	}

	/** 바닥 높이가 같은 두 평지에 다른 건물이 있다. 바닥끼리 같은 것을 세면 다른 월드를 같다고 하게 된다. */
	@Test
	void sharedFlatGroundIsNotEvidence() {
		assertEquals(-2, WorldMatch.compare(Terrain.flatWithTower(64, 0), Terrain.flatWithTower(64, 20)));
	}

	@Test
	void sameTowerOnFlatGroundCounts() {
		assertEquals(1, WorldMatch.compare(Terrain.flatWithTower(64, 8), Terrain.flatWithTower(64, 8)));
	}

	@Test
	void plainGroundSaysNothing() {
		assertEquals(0, WorldMatch.compare(Terrain.flat(64), Terrain.flat(64)));
		assertEquals(0, WorldMatch.compare(new long[0], new long[0]));
		assertEquals(0, WorldMatch.compare(new long[0], Terrain.natural(1)));
	}

	/** 바닥 높이가 다른 두 평지는 다른 월드다. */
	@Test
	void otherGroundHeightCountsAgainst() {
		assertEquals(-2, WorldMatch.compare(Terrain.flat(64), Terrain.flat(70)));
	}

	@Test
	void informativeNeedsSomethingToLookAt() {
		assertTrue(WorldMatch.informative(Terrain.natural(1)));
		assertTrue(WorldMatch.informative(Terrain.flatWithTower(64, 0)));
		assertFalse(WorldMatch.informative(Terrain.flat(64)));
		assertFalse(WorldMatch.informative(new long[0]));

		long[] oneColumn = Terrain.flat(64);
		oneColumn[5]++;
		assertFalse(WorldMatch.informative(oneColumn));
	}

	/** 시험에 쓰는 지형: 높이 256개를 9비트씩, long 하나에 7개를 담는 바닐라의 모양 (long 37개, 마지막은 4개만). */
	static final class Terrain {
		private Terrain() {
		}

		static long[] flat(int height) {
			int[] columns = new int[256];
			Arrays.fill(columns, height);
			return pack(columns);
		}

		/** 언덕진 땅. seed 가 같으면 같은 땅이다. */
		static long[] natural(long seed) {
			Random random = new Random(seed);
			int[] columns = new int[256];
			int height = 60 + random.nextInt(40);

			for (int i = 0; i < 256; i++) {
				height += random.nextInt(3) - 1;
				columns[i] = height;
			}

			return pack(columns);
		}

		/** 평지에 높이가 제각각인 건물 하나. first 는 건물이 덮는 첫 long 의 번호 (long 8개 폭). */
		static long[] flatWithTower(int height, int first) {
			int[] columns = new int[256];
			Arrays.fill(columns, height);

			for (int i = first * 7; i < (first + 8) * 7; i++) {
				columns[i] = height + 10 + i % 5;
			}

			return pack(columns);
		}

		private static long[] pack(int[] columns) {
			long[] packed = new long[37];

			for (int i = 0; i < 256; i++) {
				packed[i / 7] |= (long) columns[i] << (i % 7 * 9);
			}

			return packed;
		}
	}
}
