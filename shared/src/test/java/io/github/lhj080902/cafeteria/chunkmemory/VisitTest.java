package io.github.lhj080902.cafeteria.chunkmemory;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 어느 자리를 저장본으로 채우고 언제 치우는지. 게임 대신 불러온 청크의 목록만 있는 가짜를 쓴다. */
class VisitTest {
	private static final int RADIUS = 5;

	private final FakeClient client = new FakeClient();
	private final Visit<String> visit = new Visit<>(client);

	@BeforeEach
	void enter() {
		visit.center(0, 0, RADIUS);
	}

	@Test
	void waitsUntilTheServerIsLate() {
		tick(1000, "w1", 0, 0);
		tick(1000 + Visit.LATE_MS - 1, "w1", 0, 0);
		assertEquals(List.of(), client.asked);
		tick(1000 + Visit.LATE_MS, "w1", 0, 0);
		assertEquals(Visit.MAX_ASKED, client.asked.size());
		assertEquals("2,0", nearest(client.asked));
	}

	/** 내가 선 청크와 둘레 여덟은 채우지 않는다. 서버가 보내지 않은 청크 안에서 움직이거나 블록을 누르면 안티치트가 의심한다. */
	@Test
	void neverFillsAroundThePlayer() {
		tick(0, "w1", 3, 0);
		tick(1000, "w1", 3, 0);
		answerAll("w1");
		tick(1050, "w1", 3, 0);
		answerAll("w1");
		assertTrue(client.loaded.contains("0,0"));

		for (int x = 2; x <= 4; x++) {
			for (int z = -1; z <= 1; z++) {
				assertFalse(client.loaded.contains(x + "," + z), x + "," + z);
			}
		}
	}

	@Test
	void needsToKnowTheWorld() {
		tick(0, null, 0, 0);
		tick(1000, null, 0, 0);
		assertEquals(List.of(), client.asked);
		tick(1050, "w1", 0, 0);
		assertEquals(Visit.MAX_ASKED, client.asked.size());
	}

	@Test
	void fillsTheWholeAreaExceptAroundThePlayer() {
		fillEverything();
		int area = ChunkArea.offsets(RADIUS).length / 2;
		assertEquals(area - 9, client.loaded.size());
		assertEquals(area - 9, visit.stats().filledNow());
		assertTrue(visit.isFilled(4, 0));
		assertFalse(visit.isFilled(1, 0));
	}

	@Test
	void theRealChunkTakesOver() {
		fillEverything();
		int filled = visit.stats().filledNow();
		real(4, 0, 3000);
		assertFalse(visit.isFilled(4, 0));
		assertEquals(filled - 1, visit.stats().filledNow());
		assertEquals(1, visit.stats().late());
		assertEquals(1, visit.stats().received());
		// 진짜가 온 자리는 다가가도 치우지 않는다.
		tick(3050, "w1", 4, 0);
		assertTrue(client.loaded.contains("4,0"));
	}

	@Test
	void promptChunksAreNotLate() {
		tick(0, "w1", 0, 0);
		real(4, 0, Visit.LATE_MS - 1);
		assertEquals(0, visit.stats().late());
	}

	/** 부탁한 사이에 서버가 보냈으면 저장본으로 덮지 않는다. */
	@Test
	void answersThatComeTooLateAreIgnored() {
		tick(0, "w1", 0, 0);
		tick(1000, "w1", 0, 0);
		real(4, 0, 1010);
		client.loads.clear();
		answerAll("w1");
		assertFalse(client.loads.contains("4,0"));
		assertFalse(visit.isFilled(4, 0));
	}

	@Test
	void clearsTheWayWhenThePlayerComesClose() {
		fillEverything();
		tick(2000, "w1", 2, 0);
		assertFalse(client.loaded.contains("3,0"));
		assertFalse(client.loaded.contains("3,1"));
		assertTrue(client.loaded.contains("4,0"));
		assertTrue(client.loaded.contains("-2,0"));
	}

	@Test
	void clearsWhatIsNoLongerInView() {
		fillEverything();
		real(-5, 0, 2000);
		visit.center(3, 0, RADIUS);
		assertFalse(client.loaded.contains("-4,0"));
		assertTrue(client.loaded.contains("4,0"));
		// 서버가 보낸 것은 서버가 치우라고 할 때 치운다.
		assertTrue(client.loaded.contains("-5,0"));
	}

	@Test
	void clearsWhatIsOutsideASmallerView() {
		fillEverything();
		visit.tick(2000, "w1", 3, 0, 0);
		assertFalse(client.loaded.contains("5,0"));
		assertTrue(client.loaded.contains("3,0"));
	}

	/** 시야 거리와 한가운데가 같은 틱에 바뀌었다. 좁아진 시야 밖의 저장본은 지금 치워야 한다: 한가운데가 옮겨 가면 게임이 치우지 못한다. */
	@Test
	void clearsForTheNewDistanceBeforeTheCentreMoves() {
		fillEverything();
		visit.center(-1, 0, 3);
		assertFalse(client.loaded.contains("4,0"));
		assertTrue(client.loaded.contains("2,0"));
	}

	/** 알고 보니 다른 월드였다. 앞 월드의 것은 하나도 남기지 않는다. */
	@Test
	void clearsEverythingWhenItWasAnotherWorld() {
		fillEverything();
		real(4, 0, 2000);
		tick(2050, null, 0, 0);
		assertEquals(Set.of("4,0"), client.loaded);
		assertEquals(0, visit.stats().filledNow());

		// 그 전에 부탁한 것의 답도 쓰지 않는다.
		tick(2100, "w2", 0, 0);
		assertFalse(client.asked.isEmpty());
		answerAll("w1");
		assertEquals(Set.of("4,0"), client.loaded);
	}

	@Test
	void asksOnlyOnceForWhatIsNotSaved() {
		tick(0, "w1", 0, 0);
		int asks = 0;

		for (int now = 1000; now < 2000; now += 50) {
			tick(now, "w1", 0, 0);
			asks += client.asked.size();
			answerNothing("w1");
		}

		assertEquals(ChunkArea.offsets(RADIUS).length / 2 - 9, asks);

		// 월드를 다르게 알아보면 다시 묻는다.
		tick(2000, "w2", 0, 0);
		assertEquals(Visit.MAX_ASKED, client.asked.size());
	}

	/** 서버가 보냈는데 게임이 시야 밖이라며 버린 청크. 서버는 다시 보내지 않으므로, 기다리지 않고 내 바로 옆이라도 되살린다. */
	@Test
	void revivesWhatTheGameThrewAway() {
		tick(0, null, 0, 0);
		client.accepts = false;
		real(11, 0, 10);
		client.accepts = true;
		assertEquals(1, visit.stats().dropped());
		visit.center(10, 0, RADIUS);
		tick(50, null, 10, 0);
		assertEquals(List.of("11,0"), client.askedFresh);
		answerAll(null);
		assertTrue(client.loaded.contains("11,0"));
		assertFalse(visit.isFilled(11, 0));
		assertEquals(1, visit.stats().revived());
		assertEquals(0, visit.stats().filled());
	}

	/** 서버가 치우라고 한 자리는 버려진 것이 아니다. */
	@Test
	void whatTheServerTookBackIsNotRevived() {
		tick(0, "w1", 0, 0);
		real(4, 0, 10);
		client.loaded.remove("4,0");
		visit.forgotten(4, 0);
		tick(50, "w1", 0, 0);
		assertEquals(List.of(), client.askedFresh);
		assertFalse(client.asked.contains("4,0"));
		tick(50 + Visit.LATE_MS, "w1", 0, 0);
		assertTrue(client.asked.contains("4,0"));
	}

	/** 바닐라 서버는 죽은 사람에게 시야를 벗어난 청크를 알리지 않는다. 그것을 아직 받은 것으로 알면, 돌아왔을 때 내 발밑을 저장본으로 채운다. */
	@Test
	void whatLeftTheViewHasToBeSentAgain() {
		tick(0, "w1", 0, 0);
		real(0, 0, 10);
		visit.center(40, 0, RADIUS);
		client.loaded.remove("0,0");
		tick(50, "w1", 40, 0);
		visit.center(0, 0, RADIUS);
		tick(100, "w1", 0, 0);
		tick(1000, "w1", 0, 0);
		assertEquals(List.of(), client.askedFresh);
		assertFalse(client.asked.contains("0,0"));
	}

	/** 게임이 저장본을 받지 않으면 다시 넣으려 하지 않는다. */
	@Test
	void givesUpOnWhatTheGameRefuses() {
		client.accepts = false;
		fillEverything();
		assertEquals(Set.of(), client.loaded);
		assertEquals(0, visit.stats().filledNow());
		client.asked.clear();
		tick(5000, "w1", 0, 0);
		assertEquals(List.of(), client.asked);
	}

	/** 도중에 켜면 이미 있는 청크는 서버가 보낸 것이다. */
	@Test
	void chunksFromBeforeAreReal() {
		client.loaded.add("4,0");
		tick(0, "w1", 0, 0);
		visit.end();
		assertTrue(client.loaded.contains("4,0"));
	}

	@Test
	void endLeavesOnlyRealChunks() {
		fillEverything();
		real(4, 0, 2000);
		visit.end();
		assertEquals(Set.of("4,0"), client.loaded);
		assertEquals(0, visit.stats().filledNow());
	}

	private void tick(long now, String world, int ownX, int ownZ) {
		visit.tick(now, world, RADIUS, ownX, ownZ);
	}

	private void fillEverything() {
		tick(0, "w1", 0, 0);

		for (int now = 1000; now < 1500; now += 50) {
			tick(now, "w1", 0, 0);
			answerAll("w1");
		}
	}

	private void real(int x, int z, long now) {
		client.load(x + "," + z);
		visit.received(x, z, now);
	}

	private void answerAll(String world) {
		answer(world, true);
	}

	private void answerNothing(String world) {
		answer(world, false);
	}

	private void answer(String world, boolean found) {
		List<String> asked = new ArrayList<>(client.asked);
		List<String> fresh = new ArrayList<>(client.askedFresh);
		client.asked.clear();
		client.askedFresh.clear();
		asked.forEach(at -> visit.answer(at(at), world, false, found ? at : null, 1500));
		fresh.forEach(at -> visit.answer(at(at), world, true, found ? at : null, 1500));
	}

	private static long at(String text) {
		String[] parts = text.split(",");
		return ChunkArea.at(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]));
	}

	/** 먼저 부탁한 것이 가까운 것인지 보려고, 첫 부탁과 거리가 같은 자리 가운데 x 가 가장 큰 것을 고른다. */
	private static String nearest(List<String> asked) {
		String[] first = asked.get(0).split(",");
		int x = Math.abs(Integer.parseInt(first[0]));
		int z = Math.abs(Integer.parseInt(first[1]));
		return Math.max(x, z) + "," + Math.min(x, z);
	}

	private static final class FakeClient implements Visit.Client<String> {
		final Set<String> loaded = new HashSet<>();
		final List<String> loads = new ArrayList<>();
		final List<String> asked = new ArrayList<>();
		final List<String> askedFresh = new ArrayList<>();
		boolean accepts = true;

		@Override
		public boolean has(int x, int z) {
			return loaded.contains(x + "," + z);
		}

		@Override
		public void load(String packet) {
			loads.add(packet);

			if (accepts) {
				loaded.add(packet);
			}
		}

		@Override
		public void forget(int x, int z) {
			assertTrue(loaded.remove(x + "," + z), "없는 청크를 치우려 했다: " + x + "," + z);
		}

		@Override
		public void ask(long[] wanted, boolean fresh) {
			for (long at : wanted) {
				(fresh ? askedFresh : asked).add(ChunkArea.x(at) + "," + ChunkArea.z(at));
			}
		}
	}
}
