package io.github.lhj080902.cafeteria.chunkmemory;

import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.compat.ChunkPackets;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.RegionFile;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

/**
 * 한 서버의 한 차원에서 받은 청크의 저장소. 월드에 한 번 들어가서 나올 때까지 하나를 쓰고, 워커 스레드만 쓴다.
 *
 * <p>같은 주소에 이름까지 같은 월드가 여럿일 수 있어서 월드마다 폴더(w1, w2 …)를 따로 두고, 서버가 보내는 청크를 저장본과 견주어 지금 있는 월드가 어느 것인지 알아본다 (WorldMatch).
 * 알아내기 전에는 저장본을 내주지 않는다. 다른 월드로 보이는 청크가 이어지면 그만 믿는다.
 *
 * <p>여럿을 함께 믿을 때도 있다. 스폰만 똑같은 다른 월드들이거나(새 시즌, 형제 서버), 한 월드가 두 폴더에 있는 것이다(가 본 적 없는 곳으로 들어갔다). 저장본끼리 어긋나면 앞의 것이고, 그때는 모두 똑같이 저장한 자리만 내준다.
 */
final class WorldStore {
	static final int MAX_WORLDS = 12;
	/** 점수가 이만큼 되면 그 월드로 믿는다. 처음 온 월드도 다음에 알아볼 청크가 이만큼은 있어야 저장한다. */
	private static final int TRUST = 3;
	private static final int BEST = 8;
	private static final int WORST = -6;
	/** 알아볼 만한 청크를 이만큼 받았는데도 아는 월드가 아니면 새 월드다. */
	private static final int NEW_WORLD_AFTER = 12;
	/** 저장하지 않고 메모리에 들고 있는 청크의 수. */
	private static final int MAX_WAITING = 256;
	/** 월드마다 파일 넷(구역의 모서리에 서 있을 때)을 함께 열어 둘 수 있게 한다. */
	private static final int MAX_OPEN = MAX_WORLDS * 4 + 16;
	/** 월드의 폴더에 두는 빈 파일. 바꾼 때가 그 월드에 마지막으로 온 때다. */
	static final String USED = "used";
	/** blocksAt 의 값: 본 적이 없다, 여러 자리에 있다. */
	private static final long NOWHERE = Long.MAX_VALUE;
	private static final long REPEATED = Long.MIN_VALUE;

	private final Path folder;
	/** 번호 순서. */
	private final List<World> worlds = new ArrayList<>();
	/** 아직 저장하지 않은 청크: 어느 월드인지 모를 때 받은 것과, 지금 있는 월드의 저장본과 전혀 달라서 정말 그 월드인지 두고 보는 것. */
	private final LinkedHashMap<Long, ChunkRecord> waiting = new LinkedHashMap<>();
	/** 이번에 받은 자리. 그때 받은 내용이 waiting 이나 home 에 있다. */
	private final LongOpenHashSet fresh = new LongOpenHashSet();
	/** 그 가운데 home 에 처음 저장한 자리. 알고 보니 다른 월드였으면 도로 지운다. */
	private final LongOpenHashSet added = new LongOpenHashSet();
	/** 이번에 받은 것을 저장한 월드. 그만 믿게 되어도, 다음에 믿을 월드로 옮길 때까지는 여기에 있다 (settle). */
	private World home;
	/** 함께 믿는 월드들의 저장본이 서로 어긋난다. */
	private boolean contradict;
	/** 높이로 알아볼 수 없는 청크의 블록 내용(해시)을 본 자리. */
	private final Long2LongOpenHashMap blocksAt = new Long2LongOpenHashMap();
	private final LinkedHashMap<Path, RegionFile> open = new LinkedHashMap<>(16, 0.75F, true);
	/** 열 수 없던 파일. 청크마다 다시 열어 보지 않는다. */
	private final Set<Path> broken = new HashSet<>();
	/** 이번에 쓴 것으로 표시한 파일 (바꾼 때를 지금으로). 용량을 줄일 때 오래 쓰지 않은 것부터 지운다 (MemoryFolder.prune). */
	private final Set<Path> touched = new HashSet<>();
	private int informative;
	private int saved;
	private boolean writable = true;

	WorldStore(Path folder) {
		this.folder = folder;
		blocksAt.defaultReturnValue(NOWHERE);

		if (!Files.isDirectory(folder)) {
			return;
		}

		try (Stream<Path> files = Files.list(folder)) {
			files.filter(file -> file.getFileName().toString().matches("w[1-9]\\d{0,3}")).forEach(file -> worlds.add(new World(file)));
		} catch (IOException e) {
			CafeteriaClient.LOGGER.warn("[청크 기억] 저장한 월드의 목록을 읽지 못했습니다: {}", MemoryFolder.reason(e));
		}

		worlds.sort(Comparator.comparingInt(world -> world.number));
	}

	/** 서버가 보낸 청크. 어느 월드인지 알아보는 데 쓰고, 알면 저장한다. */
	void received(int x, int z, ChunkRecord record) {
		long at = ChunkArea.at(x, z);
		World before = current();
		String known = world();
		int verdict = fresh.add(at) ? compare(x, z, at, record) : 0;
		World world = current();
		hold(at, record);

		if (!Objects.equals(world(), known)) {
			contradict = false;
		}

		if (world == null) {
			if (before != null) {
				informative = 0;
			}

			if (writable && informative >= (worlds.isEmpty() ? TRUST : NEW_WORLD_AFTER)) {
				world = create();
			}
		}

		if (world == null || !writable) {
			return;
		}

		if (world != home || before == null) {
			settle(world);
		} else if (verdict >= 0) {
			// 전혀 다르면 그 자리가 새로 지어졌거나, 사실은 다른 월드다. 저장본을 덮어쓰지 않고 두고 보다가 나갈 때도 이 월드로 보이면 그때 쓴다 (close).
			waiting.remove(at);
			save(world, x, z, record);
		}
	}

	/** 저장본. 없거나 어느 월드의 것인지 모르면 null. onlyFresh 면 이번에 받은 것만 준다. 이것을 부르면 world() 가 바뀔 수 있다. */
	ChunkRecord find(int x, int z, boolean onlyFresh) {
		long at = ChunkArea.at(x, z);

		if (fresh.contains(at)) {
			ChunkRecord held = waiting.get(at);
			return held != null || home == null ? held : home.read(x, z, false);
		}

		if (onlyFresh) {
			return null;
		}

		ChunkRecord found = null;
		boolean agreed = true;

		for (World world : worlds) {
			if (!world.trusted) {
				continue;
			}

			ChunkRecord record = world.read(x, z, false);

			if (record == null) {
				agreed = false;
			} else if (found == null) {
				found = record;
			} else {
				int score = WorldMatch.compare(found.heights(), record.heights());
				contradict |= score < 0;
				agreed &= score > 0 || found.blocksHash() == record.blocksHash();
				found = record.savedAt() > found.savedAt() ? record : found;
			}
		}

		return contradict && !agreed ? null : found;
	}

	/** 믿는 월드들의 이름 (w1 …). 모르면 null. 이것이 달라지면 그때까지 내준 것은 다른 월드의 것일 수 있다. */
	String world() {
		String names = null;

		for (World world : worlds) {
			if (world.trusted) {
				names = (names == null ? "" : names + "+") + "w" + world.number;
			}
		}

		return names == null || !contradict ? names : names + "?";
	}

	/** 새로 저장한 청크의 수. */
	int saved() {
		return saved;
	}

	void setWritable(boolean writable) {
		this.writable = writable;
	}

	void close() {
		World world = current();

		if (world != null) {
			flush(world);
		}

		open.values().forEach(WorldStore::close);
		open.clear();
	}

	/** 지금 있는 월드. 믿는 것이 여럿이면 먼저 믿은 것이고, 함께 믿었으면 번호가 작은 것이다. 모르면 null. */
	private World current() {
		if (home != null && home.trusted) {
			return home;
		}

		for (World world : worlds) {
			if (world.trusted) {
				return world;
			}
		}

		return null;
	}

	/** 월드마다 저장본과 견주어 점수를 매긴다. 견주기 전에 믿던 월드에서 나온 결과(WorldMatch.compare)를 돌려준다. */
	private int compare(int x, int z, long at, ChunkRecord record) {
		World current = current();
		boolean plain = !WorldMatch.informative(record.heights());
		boolean repeated = plain && repeated(record.blocksHash(), at);
		int verdict = 0;

		if (!plain) {
			informative++;
		}

		for (World world : worlds) {
			ChunkRecord old = world.read(x, z, true);

			if (old == null) {
				continue;
			}

			int score = WorldMatch.compare(old.heights(), record.heights());

			if (score == 0 && plain && !repeated && old.blocksHash() == record.blocksHash()) {
				score = 1;
				world.byBlocks.add(record.blocksHash());
			}

			world.add(score);

			if (world == current) {
				verdict = score;
			}
		}

		return verdict;
	}

	/** 높이로 알아볼 수 없는 청크는 처음 보는 내용일 때만 알아볼 만한 것으로 친다. 다른 자리에서 또 나오면 물린다 (평지, 빈 곳, 똑같은 길). */
	private boolean repeated(long blocks, long at) {
		long seen = blocksAt.putIfAbsent(blocks, at);

		if (seen == NOWHERE) {
			informative++;
			return false;
		}

		if (seen != REPEATED && seen != at) {
			blocksAt.put(blocks, REPEATED);
			informative--;

			for (World world : worlds) {
				if (world.byBlocks.remove(blocks)) {
					world.add(-1);
				}
			}
		}

		return seen != at;
	}

	private void hold(long at, ChunkRecord record) {
		waiting.put(at, record);

		if (waiting.size() > MAX_WAITING) {
			long eldest = waiting.keySet().iterator().next();
			waiting.remove(eldest);
			fresh.remove(eldest);
		}
	}

	/**
	 * 이제부터 이 월드에 저장한다. 이번에 받은 것은 모두 이 월드의 것이므로, 다른 월드인 줄 알고 저장한 것도 옮긴다.
	 * 똑같은 스폰이 두 월드에 다 있어야 다음에 스폰에서 둘 다 알아보고, 남의 것이 남지 않아야 그 월드에서 엉뚱한 지형이 나오지 않는다.
	 */
	private void settle(World world) {
		World wrong = home;
		home = world;

		if (wrong != null && wrong != world) {
			LongOpenHashSet notThere = new LongOpenHashSet(added);
			added.clear();

			for (long at : fresh) {
				int x = ChunkArea.x(at);
				int z = ChunkArea.z(at);
				ChunkRecord mine = waiting.containsKey(at) ? null : wrong.read(x, z, false);

				if (mine != null) {
					save(world, x, z, mine);
				}

				if (notThere.contains(at)) {
					wrong.remove(x, z);
				}
			}
		}

		flush(world);
	}

	private void flush(World world) {
		if (!writable) {
			return;
		}

		for (Map.Entry<Long, ChunkRecord> entry : waiting.entrySet()) {
			save(world, ChunkArea.x(entry.getKey()), ChunkArea.z(entry.getKey()), entry.getValue());
		}

		if (writable) {
			waiting.clear();
		}
	}

	private void save(World world, int x, int z, ChunkRecord record) {
		ChunkRecord old = world.read(x, z, true);

		if (!writable || record.payload().length > ChunkRecord.MAX_PAYLOAD || old != null && old.contentHash() == record.contentHash()) {
			return;
		}

		RegionFile region = region(world, x, z, true);

		if (region == null) {
			return;
		}

		try (DataOutputStream out = region.getChunkDataOutputStream(new ChunkPos(x, z))) {
			out.writeInt(x);
			out.writeInt(z);
			record.write(out);
			saved++;
		} catch (IOException e) {
			cannotWrite(e);
		}

		if (old == null) {
			added.add(ChunkArea.at(x, z));
		}
	}

	/** 처음 온 월드의 폴더를 만든다. 너무 많으면 가장 오래 가지 않은 월드를 지운다. 만들지 못하면 null. */
	private World create() {
		try {
			if (worlds.size() >= MAX_WORLDS) {
				forget(oldest());
			}

			int number = 1;

			for (World world : worlds) {
				if (world.number == number) {
					number++;
				}
			}

			World world = new World(folder.resolve("w" + number));
			Files.createDirectories(world.folder);
			world.score = TRUST;
			world.trust();
			worlds.add(number - 1, world);
			return world;
		} catch (IOException e) {
			cannotWrite(e);
			return null;
		}
	}

	private World oldest() {
		World oldest = worlds.get(0);

		for (World world : worlds) {
			if (world.usedAt() < oldest.usedAt()) {
				oldest = world;
			}
		}

		return oldest;
	}

	private void forget(World world) throws IOException {
		open.entrySet().removeIf(entry -> {
			if (!entry.getKey().startsWith(world.folder)) {
				return false;
			}

			close(entry.getValue());
			return true;
		});
		worlds.remove(world);
		MemoryFolder.delete(world.folder);
	}

	private void cannotWrite(IOException e) {
		writable = false;
		CafeteriaClient.LOGGER.warn("[청크 기억] 저장하지 못해서 이 월드를 나갈 때까지 더 저장하지 않습니다: {}", MemoryFolder.reason(e));
	}

	private RegionFile region(World world, int x, int z, boolean create) {
		Path file = world.folder.resolve("r." + (x >> 5) + "." + (z >> 5) + MemoryFolder.CHUNKS);
		RegionFile region = open.get(file);

		if (region == null) {
			if (broken.contains(file) || !create && !Files.exists(file)) {
				return null;
			}

			try {
				region = ChunkPackets.open(file, world.folder);
			} catch (IOException | RuntimeException e) {
				broken.add(file);
				CafeteriaClient.LOGGER.warn("[청크 기억] 저장한 파일 하나를 열지 못해 쓰지 않습니다: {}", MemoryFolder.reason(e));
				return null;
			}

			open.put(file, region);

			if (open.size() > MAX_OPEN) {
				Iterator<RegionFile> eldest = open.values().iterator();
				close(eldest.next());
				eldest.remove();
			}
		}

		if (world.trusted && touched.add(file)) {
			touch(file);
		}

		return region;
	}

	private static void touch(Path file) {
		try {
			Files.setLastModifiedTime(file, FileTime.fromMillis(System.currentTimeMillis()));
		} catch (IOException ignored) {
			// 오래된 것부터 지울 때의 순서만 조금 틀린다.
		}
	}

	private static void close(RegionFile region) {
		try {
			region.close();
		} catch (IOException e) {
			CafeteriaClient.LOGGER.warn("[청크 기억] 저장한 파일을 닫지 못했습니다: {}", MemoryFolder.reason(e));
		}
	}

	/** 저장한 월드 하나 (폴더 w1, w2 …). */
	private final class World {
		private final Path folder;
		private final int number;
		/** 블록 내용이 같아서 점수를 준 청크의 내용 (repeated 가 물릴 때 쓴다). */
		private final LongOpenHashSet byBlocks = new LongOpenHashSet();
		private int score;
		private boolean trusted;

		World(Path folder) {
			this.folder = folder;
			this.number = Integer.parseInt(folder.getFileName().toString().substring(1));
		}

		void add(int points) {
			score = Math.max(WORST, Math.min(BEST, score + points));

			if (!trusted && score >= TRUST) {
				trust();
			} else if (score < 1) {
				trusted = false;
			}
		}

		void trust() {
			trusted = true;
			Path used = folder.resolve(USED);

			try {
				if (!Files.exists(used)) {
					Files.createFile(used);
				}
			} catch (IOException ignored) {
				// 없으면 가장 오래된 월드로 본다 (usedAt).
			}

			touch(used);
		}

		long usedAt() {
			try {
				return Files.getLastModifiedTime(folder.resolve(USED)).toMillis();
			} catch (IOException e) {
				return 0;
			}
		}

		void remove(int x, int z) {
			RegionFile region = region(this, x, z, false);

			if (region != null) {
				try {
					region.clear(new ChunkPos(x, z));
				} catch (IOException e) {
					cannotWrite(e);
				}
			}
		}

		/** 저장본을 읽는다. 없거나 깨졌으면 null. 쓰다가 꺼진 파일은 표가 다른 자리의 청크를 가리킬 수 있어서 자리도 본다. */
		ChunkRecord read(int x, int z, boolean headOnly) {
			RegionFile region = region(this, x, z, false);

			if (region == null) {
				return null;
			}

			try (DataInputStream in = region.getChunkDataInputStream(new ChunkPos(x, z))) {
				if (in == null || in.readInt() != x || in.readInt() != z) {
					return null;
				}

				return headOnly ? ChunkRecord.readHead(in) : ChunkRecord.read(in);
			} catch (IOException | RuntimeException e) {
				return null;
			}
		}
	}
}
