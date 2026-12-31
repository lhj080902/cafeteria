package io.github.lhj080902.cafeteria.chunkmemory;

import java.io.Closeable;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.DirectoryStream;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/** 저장한 청크를 두는 폴더 전체 (게임 폴더의 cafeteria-chunks). 게임 하나만 쓰게 잠그고, 용량을 지키고, 지운다. */
final class MemoryFolder implements Closeable {
	private static final String LOCK = "lock";
	/** 청크가 든 파일의 확장자. */
	static final String CHUNKS = ".mca";
	private static final int MAX_NAME = 99;

	private final Path root;
	private FileLock lock;

	MemoryFolder(Path root) {
		this.root = root;
	}

	/** 이 폴더를 이 게임이 맡는다. 다른 게임이 쓰고 있으면 false. */
	boolean lock() throws IOException {
		if (lock != null) {
			return true;
		}

		Files.createDirectories(root);
		FileChannel channel = FileChannel.open(root.resolve(LOCK), StandardOpenOption.CREATE, StandardOpenOption.WRITE);

		try {
			lock = channel.tryLock();
		} catch (OverlappingFileLockException e) {
			lock = null;
		}

		if (lock == null) {
			channel.close();
		}

		return lock != null;
	}

	@Override
	public void close() throws IOException {
		if (lock != null) {
			lock.channel().close();
			lock = null;
		}
	}

	/** 한 서버의 한 차원을 두는 자리. fingerprint 가 다르면 블록이나 바이옴의 번호가 달라서 서로의 것을 쓸 수 없다. */
	Path world(String server, String fingerprint, String dimension) {
		return root.resolve(name(server)).resolve(name(fingerprint)).resolve(name(dimension));
	}

	long size() throws IOException {
		long size = 0;

		for (Path file : files()) {
			size += Files.size(file);
		}

		return size;
	}

	/** limit 바이트를 넘으면 오래 쓰지 않은 파일부터 지워 target 까지 줄인다. 남은 바이트를 돌려준다. 저장소가 열려 있지 않을 때만 부른다. */
	long prune(long limit, long target) throws IOException {
		long size = size();

		if (size <= limit) {
			return size;
		}

		record Aged(Path file, long size, long usedAt) {
		}

		List<Aged> files = new ArrayList<>();

		for (Path file : files()) {
			files.add(new Aged(file, Files.size(file), Files.getLastModifiedTime(file).toMillis()));
		}

		files.sort(Comparator.comparingLong(Aged::usedAt));

		for (Aged aged : files) {
			if (size <= target) {
				break;
			}

			Files.delete(aged.file);
			size -= aged.size;
		}

		clean(root, false);
		return size;
	}

	/** 저장한 청크를 모두 지운다. */
	void clear() throws IOException {
		if (Files.isDirectory(root)) {
			clean(root, true);
		}
	}

	/** 월드 하나를 지운다. */
	static void delete(Path world) throws IOException {
		clean(world, true);
	}

	/** 로그에 남길 까닭. 파일의 경로에는 서버 주소가 들어 있어서, 경로가 든 글은 뺀다. */
	static String reason(Exception e) {
		String name = e.getClass().getSimpleName();

		if (e instanceof FileSystemException file) {
			return file.getReason() == null ? name : name + " " + file.getReason();
		}

		return e instanceof IOException ? name + " " + e.getMessage() : name;
	}

	/** 청크가 든 파일들. */
	private List<Path> files() throws IOException {
		if (!Files.isDirectory(root)) {
			return List.of();
		}

		try (Stream<Path> files = Files.walk(root)) {
			return files.filter(file -> file.getFileName().toString().endsWith(CHUNKS)).toList();
		}
	}

	/**
	 * 청크가 남지 않은 폴더를 지운다. all 이면 남은 청크도 지운다. 이 기능이 만들지 않은 파일은 건드리지 않고, 그런 파일이 든 폴더는 둔다.
	 * 폴더를 지웠으면 true.
	 */
	private static boolean clean(Path folder, boolean all) throws IOException {
		boolean empty = true;
		Path used = null;

		try (DirectoryStream<Path> children = Files.newDirectoryStream(folder)) {
			for (Path child : children) {
				String name = child.getFileName().toString();

				if (Files.isDirectory(child)) {
					empty &= clean(child, all);
				} else if (name.equals(WorldStore.USED)) {
					used = child;
				} else if (all && name.endsWith(CHUNKS)) {
					Files.delete(child);
				} else {
					empty = false;
				}
			}
		}

		if (!empty) {
			return false;
		}

		if (used != null) {
			Files.delete(used);
		}

		Files.delete(folder);
		return true;
	}

	/** 폴더 이름으로 쓸 수 있게 고친다. 위 폴더로 나가는 이름(..)과 윈도우가 장치로 보는 이름(con, nul.example.kr)을 막는다. */
	private static String name(String text) {
		String name = text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]", "_");
		name = name.substring(0, Math.min(MAX_NAME, name.length())).replaceAll("\\.+$", "");
		return name.matches("[a-z0-9_].*") && !name.matches("(con|prn|aux|nul|com\\d|lpt\\d)(\\..*)?") ? name : "_" + name;
	}
}
