package io.github.lhj080902.cafeteria.chunkmemory;

import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.compat.ChunkPackets;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 청크 기억: 서버가 보낸 청크를 저장해 두었다가, 서버가 늦으면 먼저 보여 준다. 게임이 부르는 것은 모두 이 클래스이고, 따로 적은 것 말고는 렌더 스레드에서 부른다.
 *
 * <p>저장하는 것은 서버의 패킷 그대로이고 꺼낸 것은 바닐라의 패킷 처리 함수에 다시 넣는다. 그래서 상자와 조명까지 그대로 나오고, Sodium 같은 모드도 진짜 청크와 똑같이 다룬다.
 * 무엇을 채우고 치울지는 Visit, 어느 월드의 저장본인지는 WorldStore 가 정하고, 디스크는 ChunkWorker 가 맡는다.
 */
public final class ChunkMemory {
	/** 채워 넣는 데 한 번에 이만큼까지만 쓴다. 다음 번까지는 쓴 시간의 세 배, 적어도 REST_NANOS 를 쉰다. */
	private static final long BUDGET_NANOS = 2_000_000;
	private static final long REST_NANOS = 3_000_000;

	private static final ChunkWorker WORKER = new ChunkWorker(FabricLoader.getInstance().getGameDir().resolve("cafeteria-chunks"), () -> applyLater(0), ChunkMemory::fail);
	/** 찾아 둔 것을 넣을 차례를 게임에 잡아 두었는지. */
	private static final AtomicBoolean APPLY_POSTED = new AtomicBoolean();
	private static Session session;
	/** 서버가 마지막으로 알린 시야의 한가운데와 그 월드. 도중에 켜도 알 수 있게 꺼 둔 동안에도 적는다. */
	private static ClientLevel centerLevel;
	private static int centerX;
	private static int centerZ;
	/** 저장본을 넣거나 치우는 중. 바닐라의 처리 함수를 그대로 부르므로, 그동안 온 알림은 서버의 것이 아니다. */
	private static boolean replaying;
	/** 예상하지 못한 오류가 났다. 게임을 끌 때까지 아무것도 하지 않는다. */
	private static volatile boolean failed;

	private ChunkMemory() {
	}

	/** 게임이 켜졌다. */
	public static void start() {
		WORKER.start();
	}

	/** 게임이 꺼진다. 저장을 마칠 때까지 길면 2초 걸린다. */
	public static void stop() {
		guard(ChunkMemory::end);
		WORKER.stop();
	}

	/** 서버의 청크가 왔다 (바닐라가 처리한 다음). */
	public static void received(ClientPacketListener listener, ClientboundLevelChunkWithLightPacket packet) {
		guard(() -> {
			Session session = session(listener);

			if (session != null) {
				session.visit.received(ChunkPackets.x(packet), ChunkPackets.z(packet), now());
				WORKER.save(session.shelf, packet);
			}
		});
	}

	/** 서버가 청크를 치우라고 했다. */
	public static void forgotten(ClientPacketListener listener, int x, int z) {
		guard(() -> {
			Session session = session(listener);

			if (session != null) {
				session.visit.forgotten(x, z);
			}
		});
	}

	/** 서버가 시야의 한가운데를 옮긴다 (바닐라가 옮기기 전). 접속 스레드에서도 불리며 그것은 버린다. */
	public static void centerChanging(ClientPacketListener listener, int x, int z) {
		if (!Minecraft.getInstance().isSameThread()) {
			return;
		}

		guard(() -> {
			centerLevel = listener.getLevel();
			centerX = x;
			centerZ = z;
			Session session = session(listener);

			if (session != null) {
				session.visit.center(x, z, radius());
			}
		});
	}

	/** 틱의 처음. 이 틱에 내가 움직이기 전에 둘레의 저장본을 치워야 한다 (서버가 나를 옮겼을 수 있다). */
	public static void tick(Minecraft minecraft) {
		guard(() -> {
			ClientPacketListener listener = minecraft.getConnection();

			if (listener == null || !active()) {
				end();
			}

			if (minecraft.level == null) {
				centerLevel = null;
			}

			Session session = listener == null || minecraft.player == null ? null : session(listener);

			if (session != null) {
				session.visit.tick(now(), session.shelf.world(), radius(), minecraft.player.getBlockX() >> 4, minecraft.player.getBlockZ() >> 4);
			}
		});
	}

	/** 저장한 것을 모두 지운다. 보이던 저장본도 치우고, 지금 있는 월드는 처음 온 것처럼 다시 저장한다. */
	public static void clear() {
		guard(ChunkMemory::end);
		WORKER.clear();
	}

	public static long savedBytes() {
		return WORKER.bytes();
	}

	/** 켜져 있어도 일할 수 없는지: 저장 폴더를 쓸 수 없거나 오류가 났다. */
	public static boolean isResting() {
		return failed || WORKER.blocked();
	}

	/** 저장본으로 채운 자리인지. */
	public static boolean isFilled(int x, int z) {
		return session != null && session.visit.isFilled(x, z);
	}

	/** 지금 월드의 숫자들. 저장하지 않는 곳이면 모두 0 이다. */
	public static VisitStats stats() {
		return session == null ? new VisitStats(null, 0, 0, 0, 0, 0, 0) : session.visit.stats();
	}

	private static boolean active() {
		return !failed && Modules.CHUNK_MEMORY.isEnabled() && !Modules.CHUNK_MEMORY.isLocked();
	}

	/** 지금 월드의 세션. 없으면 만든다. 저장하지 않는 곳(싱글 월드, LAN)이거나 꺼져 있으면 null. */
	private static Session session(ClientPacketListener listener) {
		ClientLevel level = listener.getLevel();

		if (session != null && session.level != level) {
			end();
		}

		if (session == null && level != null && active()) {
			String server = ChunkPackets.server(Minecraft.getInstance());

			if (server != null) {
				session = new Session(listener, level, server);

				if (centerLevel == level) {
					session.visit.center(centerX, centerZ, radius());
				}
			}
		}

		return session;
	}

	/** 월드를 떠나거나 끈다. 월드가 그대로면 채워 둔 것을 치운다. */
	private static void end() {
		// 접속을 끊을 때 게임은 밀린 일을 버린다 (Minecraft.dropAllTasks). 잡아 둔 차례도 버려졌을 수 있어서, 그대로 믿으면 게임을 끌 때까지 아무것도 넣지 못한다.
		APPLY_POSTED.set(false);
		WORKER.answers.clear();
		Session ending = session;

		if (ending == null) {
			return;
		}

		session = null;

		if (ending.isHere()) {
			ending.visit.end();
		}

		WORKER.close(ending.shelf, ending.visit.stats().received() == 0 ? null : ending.summary());
	}

	/** 찾아 둔 저장본을 게임에 넣는다. */
	private static void apply() {
		long start = System.nanoTime();
		guard(() -> {
			ChunkWorker.Answer answer;

			while (System.nanoTime() - start < BUDGET_NANOS && (answer = WORKER.answers.poll()) != null) {
				if (session != null && session.shelf == answer.shelf() && session.isHere()) {
					session.visit.answer(answer.at(), answer.world(), answer.fresh(), answer.packet(), now());
				}
			}
		});
		APPLY_POSTED.set(false);

		if (failed) {
			WORKER.answers.clear();
		} else if (!WORKER.answers.isEmpty()) {
			applyLater(Math.max(REST_NANOS, (System.nanoTime() - start) * 3));
		}
	}

	/** 어느 스레드에서나 부를 수 있다. */
	private static void applyLater(long nanos) {
		if (APPLY_POSTED.compareAndSet(false, true)) {
			CompletableFuture.delayedExecutor(nanos, TimeUnit.NANOSECONDS, Minecraft.getInstance()).execute(ChunkMemory::apply);
		}
	}

	/** 서버가 청크를 보내 주는 거리: 내 설정과 서버의 설정 가운데 작은 쪽. */
	private static int radius() {
		return Minecraft.getInstance().options.getEffectiveRenderDistance();
	}

	private static long now() {
		return System.nanoTime() / 1_000_000;
	}

	/** 게임이 부르는 곳을 감싼다. 오류가 나도 게임은 바닐라대로 간다. */
	private static void guard(Runnable body) {
		if (failed || replaying) {
			return;
		}

		try {
			body.run();
		} catch (Throwable e) {
			fail(e);
		}
	}

	/** 어느 스레드에서나 부를 수 있다. */
	private static void fail(Throwable e) {
		if (failed) {
			return;
		}

		failed = true;
		CafeteriaClient.LOGGER.error("[청크 기억] 오류가 나서 게임을 끌 때까지 쉽니다", e);
		Minecraft.getInstance().execute(() -> {
			try {
				end();
			} catch (Throwable again) {
				CafeteriaClient.LOGGER.error("[청크 기억] 채워 둔 청크를 치우지 못했습니다", again);
			}
		});
	}

	/** 월드 하나에 들어가 있는 동안. */
	private static final class Session implements Visit.Client<ClientboundLevelChunkWithLightPacket> {
		private final ClientPacketListener listener;
		private final ClientLevel level;
		private final ChunkWorker.Shelf shelf;
		private final Visit<ClientboundLevelChunkWithLightPacket> visit = new Visit<>(this);
		private int loads;
		private long loadNanos;

		Session(ClientPacketListener listener, ClientLevel level, String server) {
			this.listener = listener;
			this.level = level;
			this.shelf = WORKER.open(listener, server, ChunkPackets.fingerprint(level), ChunkPackets.dimension(level));
		}

		boolean isHere() {
			return listener.getLevel() == level;
		}

		String summary() {
			return visit.summary() + String.format(", 하나를 넣는 데 평균 %.2f ms", loads == 0 ? 0 : loadNanos / 1e6 / loads);
		}

		@Override
		public boolean has(int x, int z) {
			return level.getChunkSource().hasChunk(x, z);
		}

		@Override
		public void load(ClientboundLevelChunkWithLightPacket packet) {
			long start = System.nanoTime();
			replay(() -> listener.handleLevelChunkWithLight(packet));
			loads++;
			loadNanos += System.nanoTime() - start;
		}

		@Override
		public void forget(int x, int z) {
			replay(() -> ChunkPackets.forget(listener, x, z));
		}

		@Override
		public void ask(long[] wanted, boolean fresh) {
			WORKER.find(shelf, wanted, fresh);
		}

		private static void replay(Runnable body) {
			replaying = true;

			try {
				body.run();
			} finally {
				replaying = false;
			}
		}
	}
}
