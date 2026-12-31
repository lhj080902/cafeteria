package io.github.lhj080902.cafeteria.chunkmemory;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;

/**
 * 저장해 둔 청크와 서버가 보낸 청크가 같은 월드의 것인지 땅의 높이로 견준다.
 * 한 주소에 이름이 같은 월드가 여럿일 수 있고(프록시 뒤의 서버들은 저마다 minecraft:overworld 다) 26.4.1 의 패킷에는 시드도 없어서, 지형 말고는 가릴 것이 없다.
 *
 * <p>높이는 바닐라가 보낸 그대로(long 하나에 열 몇 개)다. long 하나를 한 칸으로 본다.
 */
final class WorldMatch {
	/** 바닥이 아닌 칸이 이만큼은 있어야 견준다. */
	private static final int LEAST = 4;

	private WorldMatch() {
	}

	/**
	 * 같은 자리의 두 청크를 견준다. 같은 월드로 보이면 1, 다른 월드로 보이면 -2, 알 수 없으면 0.
	 * 두 쪽이 똑같이 바닥인 칸은 세지 않는다: 바닥 높이가 같은 평지 월드 둘은 거의 모든 칸이 같아서, 세면 다른 월드를 같다고 하게 된다.
	 */
	static int compare(long[] saved, long[] now) {
		if (saved.length != now.length) {
			return 0;
		}

		int cells = cells(now);
		long ground = mostCommon(cells, saved, now);
		int looked = 0;
		int equal = 0;

		for (int i = 0; i < cells; i++) {
			if (saved[i] == ground && now[i] == ground) {
				continue;
			}

			looked++;

			if (saved[i] == now[i]) {
				equal++;
			}
		}

		if (looked < LEAST) {
			return 0;
		}

		// 60% 이상 같으면 같은 곳(그사이 조금 지었다), 25% 이하면 다른 곳. 그 사이는 공사 중인 같은 곳일 수도 있어 세지 않는다.
		if (equal * 5 >= looked * 3) {
			return 1;
		}

		return equal * 4 <= looked ? -2 : 0;
	}

	/** 견줄 만한 것이 있는 청크인지 (평지나 빈 곳이 아닌지). */
	static boolean informative(long[] heights) {
		int cells = cells(heights);
		long ground = mostCommon(cells, heights);
		int others = 0;

		for (int i = 0; i < cells; i++) {
			if (heights[i] != ground) {
				others++;
			}
		}

		return others >= LEAST;
	}

	/** 마지막 long 은 남은 열 몇 개만 담아서 평지에서도 다른 칸과 값이 다르다. 빼고 본다. */
	private static int cells(long[] heights) {
		return Math.max(0, heights.length - 1);
	}

	/** 가장 흔한 값. 평지라면 그 바닥이다. */
	private static long mostCommon(int cells, long[]... all) {
		Long2IntOpenHashMap counts = new Long2IntOpenHashMap();
		long common = 0;
		int most = 0;

		for (long[] heights : all) {
			for (int i = 0; i < cells; i++) {
				int count = counts.addTo(heights[i], 1) + 1;

				if (count > most) {
					most = count;
					common = heights[i];
				}
			}
		}

		return common;
	}
}
