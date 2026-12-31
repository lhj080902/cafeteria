package io.github.lhj080902.cafeteria.chunkmemory;

import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.compat.ChunkPackets;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.function.Consumer;

/** 저장한 청크를 읽고 쓰는 스레드. 렌더 스레드는 맡기기만 하고 기다리지 않는다. 압축과 패킷을 묶고 푸는 일도 여기서 한다. */
final class ChunkWorker {
	/** 처음 쓸 때 이보다 많이 쌓였으면 오래 쓰지 않은 것부터 지워 PRUNE_TO 까지 줄인다. */
	private static final long PRUNE_ABOVE = 500L << 20;
	private static final long PRUNE_TO = 400L << 20;
	/** 켜 둔 동안 이보다 많아지면 더 저장하지 않는다. */
	private static final long STOP_ABOVE = 600L << 20;
	private static final int MEASURE_EVERY = 1000;
	/** 밀린 일이 이보다 많으면 저장을 건너뛴다. 기다리는 패킷 하나가 수십 KB 다. */
	private static final int MAX_TASKS = 500;
	private static final int STOP_WAIT_MS = 2000;

	/** 부탁한 자리 하나의 답. packet 이 null 이면 저장본이 없다. */
	record Answer(Shelf shelf, long at, String world, boolean fresh, ClientboundLevelChunkWithLightPacket packet) {
	}

	/** 방문 하나의 저장소. */
	static final class Shelf {
		private final ClientPacketListener listener;
		/** 워커만 만진다. 저장 폴더를 쓸 수 없으면 null. */
		private WorldStore store;
		/** 저장소가 알아본 월드. 모르면 null. */
		private volatile String world;

		private Shelf(ClientPacketListener listener) {
			this.listener = listener;
		}

		String world() {
			return world;
		}
	}

	private interface Task {
		void run() throws IOException;
	}

	/** 답은 여기에 쌓인다. 렌더 스레드가 꺼내 간다. */
	final Queue<Answer> answers = new ConcurrentLinkedQueue<>();
	private final LinkedBlockingDeque<Task> tasks = new LinkedBlockingDeque<>();
	private final Path root;
	private final MemoryFolder folder;
	private final Runnable answered;
	private final Consumer<Throwable> failed;
	private Thread thread;
	private volatile boolean stopped;
	private volatile boolean blocked;
	private volatile long bytes;
	private boolean ready;
	private boolean warned;
	private int seen;

	/**
	 * @param answered answers 에 답이 생겼다 (워커 스레드에서 부른다)
	 * @param failed   예상하지 못한 오류가 났다 (워커 스레드에서 부른다)
	 */
	ChunkWorker(Path root, Runnable answered, Consumer<Throwable> failed) {
		this.root = root;
		this.folder = new MemoryFolder(root);
		this.answered = answered;
		this.failed = failed;
	}

	/** 게임이 켜졌다. 저장해 둔 것이 있으면 용량을 줄이고 잰다. 없으면 폴더도 만들지 않는다. */
	void start() {
		if (Files.isDirectory(root)) {
			later(this::prepare);
		}
	}

	/** 게임이 꺼진다. 남은 저장을 마칠 때까지 잠깐 기다린다. */
	void stop() {
		if (thread == null) {
			return;
		}

		later(() -> {
			stopped = true;
			folder.close();
		});

		try {
			thread.join(STOP_WAIT_MS);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	Shelf open(ClientPacketListener listener, String server, String fingerprint, String dimension) {
		Shelf shelf = new Shelf(listener);
		later(() -> {
			if (prepare()) {
				shelf.store = new WorldStore(folder.world(server, fingerprint, dimension));
				shelf.store.setWritable(bytes < STOP_ABOVE);
			}
		});
		return shelf;
	}

	/** @param summary 로그에 남길 글. null 이면 남기지 않는다 */
	void close(Shelf shelf, String summary) {
		later(() -> {
			int saved = 0;

			if (shelf.store != null) {
				shelf.store.close();
				saved = shelf.store.saved();
				shelf.store = null;
				bytes = folder.size();
			}

			if (summary != null) {
				CafeteriaClient.LOGGER.info("[청크 기억] {}, 새로 저장 {}개", summary, saved);
			}
		});
	}

	void save(Shelf shelf, ClientboundLevelChunkWithLightPacket packet) {
		if (tasks.size() >= MAX_TASKS) {
			return;
		}

		long now = System.currentTimeMillis();
		later(() -> {
			if (shelf.store == null) {
				return;
			}

			ChunkRecord record;

			try {
				record = ChunkRecord.of(now, ChunkPackets.heights(packet), ChunkPackets.blocks(packet), ChunkPackets.encode(shelf.listener, packet));
			} catch (RuntimeException e) {
				warn("서버가 보낸 청크 하나를 저장할 모양으로 바꾸지 못했습니다", e);
				return;
			}

			shelf.store.received(ChunkPackets.x(packet), ChunkPackets.z(packet), record);
			shelf.world = shelf.store.world();

			if (++seen % MEASURE_EVERY == 0) {
				bytes = folder.size();
				shelf.store.setWritable(bytes < STOP_ABOVE);
			}
		});
	}

	void find(Shelf shelf, long[] wanted, boolean fresh) {
		Task task = () -> {
			for (long at : wanted) {
				answers.add(new Answer(shelf, at, shelf.world, fresh, read(shelf, at, fresh)));
			}

			answered.run();
		};

		if (fresh) {
			// 이번에 받은 것은 그것을 저장하는 일이 끝난 다음에 찾는다.
			later(task);
		} else {
			// 밀린 저장보다 급하다. 월드를 알아본 뒤에만 부탁하므로 앞 방문의 저장소는 이미 닫혔다.
			tasks.addFirst(task);
		}
	}

	private ClientboundLevelChunkWithLightPacket read(Shelf shelf, long at, boolean fresh) {
		if (shelf.store == null) {
			return null;
		}

		ChunkRecord record = shelf.store.find(ChunkArea.x(at), ChunkArea.z(at), fresh);
		shelf.world = shelf.store.world();

		if (record == null) {
			return null;
		}

		try {
			return ChunkPackets.decode(shelf.listener, record.payload());
		} catch (RuntimeException e) {
			warn("저장한 청크 하나를 풀지 못했습니다", e);
			return null;
		}
	}

	/** 저장한 것을 모두 지운다. */
	void clear() {
		bytes = 0;
		later(() -> {
			if (!prepare()) {
				return;
			}

			try {
				folder.clear();
			} finally {
				bytes = folder.size();
			}
		});
	}

	long bytes() {
		return bytes;
	}

	/** 저장 폴더를 쓸 수 없는지 (같은 게임 폴더로 켠 다른 게임이 쓰고 있거나, 폴더를 만들 수 없다). */
	boolean blocked() {
		return blocked;
	}

	/** 저장 폴더를 맡고, 처음이면 용량을 줄인다. 쓸 수 없으면 false. 그때는 다음에 월드에 들어갈 때 다시 해 본다. */
	private boolean prepare() {
		if (ready) {
			return true;
		}

		String reason = "같은 게임 폴더로 켠 다른 게임이 쓰고 있습니다";

		try {
			if (folder.lock()) {
				bytes = folder.prune(PRUNE_ABOVE, PRUNE_TO);
				ready = true;
				blocked = false;
				return true;
			}
		} catch (IOException e) {
			reason = MemoryFolder.reason(e);
		}

		if (!blocked) {
			blocked = true;
			CafeteriaClient.LOGGER.warn("[청크 기억] 저장 폴더를 쓸 수 없어 쉽니다: {}", reason);
		}

		return false;
	}

	/** 청크 하나의 일이라 그것만 건너뛴다. 같은 까닭으로 줄줄이 날 수 있어 한 번만 적는다. */
	private void warn(String what, RuntimeException e) {
		if (!warned) {
			warned = true;
			CafeteriaClient.LOGGER.warn("[청크 기억] {}", what, e);
		}
	}

	private void later(Task task) {
		if (thread == null) {
			thread = new Thread(this::work, "Cafeteria-ChunkMemory");
			thread.setDaemon(true);
			thread.setPriority(Thread.NORM_PRIORITY - 1);
			thread.start();
		}

		tasks.addLast(task);
	}

	private void work() {
		while (!stopped) {
			try {
				tasks.takeFirst().run();
			} catch (InterruptedException e) {
				return;
			} catch (Throwable e) {
				failed.accept(e);
			}
		}
	}
}
