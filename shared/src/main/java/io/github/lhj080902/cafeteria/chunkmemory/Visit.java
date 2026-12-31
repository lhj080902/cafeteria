package io.github.lhj080902.cafeteria.chunkmemory;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

import java.util.Objects;
import java.util.function.LongPredicate;
import java.util.function.LongUnaryOperator;

/**
 * 월드 하나에 들어가 있는 동안, 어느 자리를 저장본으로 채우고 언제 치울지 정한다. 렌더 스레드만 쓴다.
 * 게임은 Client 로만 만지고 시각(밀리초)도 받아서, 게임 없이 검사할 수 있다 (VisitTest). P 는 저장본을 풀어 놓은 패킷이다.
 */
final class Visit<P> {
	/** 서버가 이만큼 늦으면 저장본을 먼저 보여 준다. 이보다 빠른 서버에서는 아무것도 채우지 않는다. */
	static final int LATE_MS = 150;
	/** 답을 기다리는 부탁의 수. 움직이면 필요 없어지는 것이 많아서 조금씩 부탁한다. */
	static final int MAX_ASKED = 64;

	interface Client<P> {
		/** 그 자리의 청크를 게임이 갖고 있는지. */
		boolean has(int x, int z);

		void load(P packet);

		void forget(int x, int z);

		/** 저장본을 찾아 달라고 부탁한다. 답은 answer 로 온다. fresh 면 이번에 받은 것만 찾는다. */
		void ask(long[] wanted, boolean fresh);
	}

	private final Client<P> client;
	/** 서버가 보낸 자리. 서버가 치우라고 한 것은 뺀다. */
	private final LongOpenHashSet sent = new LongOpenHashSet();
	/** 서버가 보낼 차례인데 아직 오지 않은 자리와, 그것을 안 때. 저장본으로 채워도 진짜가 올 때까지 남는다. */
	private final Long2LongOpenHashMap waiting = new Long2LongOpenHashMap();
	/** 저장본으로 채운 자리와 그때. */
	private final Long2LongOpenHashMap filled = new Long2LongOpenHashMap();
	private final LongOpenHashSet asked = new LongOpenHashSet();
	/** 저장본이 없던 자리. */
	private final LongOpenHashSet absent = new LongOpenHashSet();
	private String world;
	private boolean centered;
	private int centerX;
	private int centerZ;
	private int radius;
	private int[] offsets = {};
	private int ownX;
	private int ownZ;

	private int received;
	private int late;
	private long lateMs;
	private long latestMs;
	private int filledTotal;
	private int early;
	private long earlyMs;
	private int dropped;
	private int revived;

	Visit(Client<P> client) {
		this.client = client;
	}

	/**
	 * 서버가 시야의 한가운데를 옮긴다. 게임이 옮기기 전에 불러야 한다: 게임은 옮긴 뒤의 시야에서 먼 청크를 치우지 못한다.
	 *
	 * @param radius 시야 거리. 한가운데와 같은 틱에 바뀌었을 수 있다
	 */
	void center(int x, int z, int radius) {
		int before = this.radius;
		// 시야를 벗어난 것은 서버가 다시 보내야 한다. 벗어났다고 알려 주지 않을 때도 있다 (바닐라 서버는 죽은 사람에게 알리지 않는다).
		// 아직 시야에 든 적이 없는 것은 남긴다: 한가운데보다 먼저 보낸 것이고, 게임이 버렸으면 되살려야 한다.
		sent.removeIf((LongPredicate) at -> inSquare(centerX, centerZ, before, at) && !inSquare(x, z, radius, at));
		setRadius(radius);
		centerX = x;
		centerZ = z;
		centered = true;
		leave();
	}

	/**
	 * 틱마다: 치울 것을 치우고, 비어 있는 자리의 저장본을 부탁한다.
	 *
	 * @param world 저장소가 알아본 월드. 모르면 null
	 * @param ownX  내가 선 청크
	 */
	void tick(long now, String world, int radius, int ownX, int ownZ) {
		if (!Objects.equals(world, this.world)) {
			// 지금까지 채운 것은 다른 월드의 지형이다.
			this.world = world;
			absent.clear();
			clear(at -> true);
		}

		setRadius(radius);
		this.ownX = ownX;
		this.ownZ = ownZ;
		clear(this::near);

		if (centered) {
			askForGaps(now);
		}
	}

	private void setRadius(int radius) {
		if (radius != this.radius) {
			this.radius = radius;
			offsets = ChunkArea.offsets(radius);
			leave();
		}
	}

	private void askForGaps(long now) {
		LongArrayList gaps = new LongArrayList();
		LongArrayList lost = new LongArrayList();
		LongUnaryOperator first = at -> now;

		for (int i = 0; i < offsets.length; i += 2) {
			int x = centerX + offsets[i];
			int z = centerZ + offsets[i + 1];
			long at = ChunkArea.at(x, z);

			if (client.has(x, z)) {
				if (!filled.containsKey(at)) {
					// 도중에 켰으면 그 전에 받은 것도 있다.
					sent.add(at);
				}
			} else if (sent.contains(at)) {
				// 서버는 보냈다고 알고 있어서 다시 보내지 않는다. 기다릴 것 없이, 바로 옆이라도 되살린다.
				if (mayAsk(at)) {
					lost.add(at);
				}
			} else if (now - waiting.computeIfAbsent(at, first) >= LATE_MS && world != null && !near(at) && mayAsk(at)) {
				gaps.add(at);
			}
		}

		if (!lost.isEmpty()) {
			client.ask(lost.toLongArray(), true);
		}

		if (!gaps.isEmpty()) {
			client.ask(gaps.toLongArray(), false);
		}
	}

	private boolean mayAsk(long at) {
		return asked.size() < MAX_ASKED && !absent.contains(at) && asked.add(at);
	}

	/** 부탁의 답. world 는 찾을 때 알아본 월드이고, packet 이 null 이면 저장본이 없다. */
	void answer(long at, String world, boolean fresh, P packet, long now) {
		asked.remove(at);
		int x = ChunkArea.x(at);
		int z = ChunkArea.z(at);

		// 부탁한 뒤에 서버가 보냈거나 치우라고 했거나, 내가 움직였거나, 월드를 다르게 알아보았다.
		if (fresh != sent.contains(at) || client.has(x, z) || !inView(at) || !fresh && (near(at) || !Objects.equals(world, this.world))) {
			return;
		}

		if (packet != null) {
			client.load(packet);
		}

		if (!client.has(x, z)) {
			absent.add(at);
		} else if (fresh) {
			revived++;
		} else {
			filled.put(at, now);
			filledTotal++;
		}
	}

	/** 서버의 청크가 왔다 (게임이 처리한 다음). */
	void received(int x, int z, long now) {
		long at = ChunkArea.at(x, z);
		received++;
		sent.add(at);
		absent.remove(at);

		if (filled.containsKey(at)) {
			early++;
			earlyMs += now - filled.remove(at);
		}

		if (waiting.containsKey(at)) {
			long ms = now - waiting.remove(at);

			if (ms >= LATE_MS) {
				late++;
				lateMs += ms;
				latestMs = Math.max(latestMs, ms);
			}
		}

		if (!client.has(x, z)) {
			dropped++;
		}
	}

	/** 서버가 청크를 치우라고 했다. */
	void forgotten(int x, int z) {
		long at = ChunkArea.at(x, z);
		sent.remove(at);
		filled.remove(at);
		waiting.remove(at);
	}

	/** 저장본을 모두 치운다. */
	void end() {
		clear(at -> true);
	}

	boolean isFilled(int x, int z) {
		return filled.containsKey(ChunkArea.at(x, z));
	}

	VisitStats stats() {
		return new VisitStats(world, received, late, filledTotal, filled.size(), dropped, revived);
	}

	/** 로그에 남길 한 줄. */
	String summary() {
		return String.format("받은 청크 %d개. 늦은 것 %d개(평균 %.1f초, 최대 %.1f초), 저장본을 먼저 보여 준 것 %d개(진짜보다 평균 %.1f초 먼저), 게임이 버린 것 %d개 가운데 %d개 되살림",
			received, late, seconds(lateMs, late), latestMs / 1000.0, filledTotal, seconds(earlyMs, early), dropped, revived);
	}

	private static double seconds(long ms, int count) {
		return count == 0 ? 0 : ms / 1000.0 / count;
	}

	/** 시야에서 벗어난 것을 치우고 잊는다. */
	private void leave() {
		clear(at -> !inView(at));
		waiting.keySet().removeIf((LongPredicate) at -> !inView(at));
		absent.removeIf((LongPredicate) at -> !inView(at));
	}

	private void clear(LongPredicate which) {
		LongIterator all = filled.keySet().iterator();

		while (all.hasNext()) {
			long at = all.nextLong();

			if (which.test(at)) {
				all.remove();
				client.forget(ChunkArea.x(at), ChunkArea.z(at));
			}
		}
	}

	private boolean inView(long at) {
		return ChunkArea.contains(centerX, centerZ, radius, ChunkArea.x(at), ChunkArea.z(at));
	}

	/** 모서리를 얼마나 보내는지는 서버마다 다르다. 이 네모는 어느 서버가 보내는 것이든 다 품는다. */
	private static boolean inSquare(int centerX, int centerZ, int radius, long at) {
		return Math.abs(ChunkArea.x(at) - centerX) <= radius + 1 && Math.abs(ChunkArea.z(at) - centerZ) <= radius + 1;
	}

	/** 내가 선 청크와 둘레 여덟. 서버가 보내지 않은 청크 안에서 움직이거나 블록을 누르면 안티치트가 의심하므로 채우지 않는다. */
	private boolean near(long at) {
		return Math.abs(ChunkArea.x(at) - ownX) <= 1 && Math.abs(ChunkArea.z(at) - ownZ) <= 1;
	}
}
