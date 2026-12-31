package io.github.lhj080902.cafeteria.chunkmemory;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 저장한 청크를 두는 폴더: 잠금, 용량, 지우기, 폴더 이름. */
class MemoryFolderTest {
	@TempDir
	Path temp;

	@Test
	void onlyOneGameUsesIt() throws IOException {
		Path root = temp.resolve("chunks");

		try (MemoryFolder first = new MemoryFolder(root); MemoryFolder second = new MemoryFolder(root)) {
			assertTrue(first.lock());
			assertTrue(first.lock());
			assertFalse(second.lock());
			first.close();
			assertTrue(second.lock());
		}
	}

	@Test
	void prunesTheOldestFilesFirst() throws IOException {
		try (MemoryFolder folder = new MemoryFolder(temp)) {
			Path old = file("a/w1/r.0.0.mca", 400, 1);
			Path middle = file("b/w1/r.0.0.mca", 300, 2);
			Path recent = file("a/w2/r.0.0.mca", 300, 3);

			assertEquals(1000, folder.prune(1000, 500));
			assertTrue(Files.exists(old));

			assertEquals(300, folder.prune(999, 500));
			assertFalse(Files.exists(old));
			assertFalse(Files.exists(middle));
			assertTrue(Files.exists(recent));
			// 비게 된 월드의 폴더도 남기지 않는다.
			assertFalse(Files.exists(temp.resolve("b")));
			assertFalse(Files.exists(temp.resolve("a/w1")));
			assertEquals(300, folder.size());
		}
	}

	@Test
	void clearLeavesNothingButTheLock() throws IOException {
		try (MemoryFolder folder = new MemoryFolder(temp)) {
			assertTrue(folder.lock());
			file("a/w1/r.0.0.mca", 400, 1);
			file("a/w1/used", 0, 1);
			folder.clear();
			assertEquals(0, folder.size());
			assertFalse(Files.exists(temp.resolve("a")));

			try (MemoryFolder other = new MemoryFolder(temp)) {
				assertFalse(other.lock());
			}
		}
	}

	/** 누가 이 폴더에 다른 파일을 넣어 두었으면 그것은 지우지 않는다. */
	@Test
	void filesOfOthersStay() throws IOException {
		try (MemoryFolder folder = new MemoryFolder(temp)) {
			Path other = file("a/w1/메모.txt", 10, 1);
			Path empty = file("b/w1/빈 파일", 0, 1);
			Path ours = file("a/w1/r.0.0.mca", 400, 1);
			Path pruned = file("b/w1/r.0.0.mca", 400, 1);
			folder.prune(100, 50);
			assertFalse(Files.exists(pruned));
			assertTrue(Files.exists(empty));
			folder.clear();
			assertFalse(Files.exists(ours));
			assertTrue(Files.exists(other));
			assertTrue(Files.exists(empty));
		}
	}

	/** 저장한 파일의 경로에는 서버 주소가 들어 있다. 로그에 남기지 않는다. */
	@Test
	void reasonsDoNotNameTheServer() {
		String path = temp.resolve("play.example.kr").toString();

		for (Exception e : new Exception[] {new NoSuchFileException(path), new AccessDeniedException(path, null, "잠김"), new IllegalArgumentException("Expected directory, got " + path)}) {
			assertFalse(MemoryFolder.reason(e).contains("play.example.kr"), MemoryFolder.reason(e));
			assertTrue(MemoryFolder.reason(e).contains(e.getClass().getSimpleName()), MemoryFolder.reason(e));
		}

		assertTrue(MemoryFolder.reason(new AccessDeniedException(path, null, "잠김")).contains("잠김"));
		assertTrue(MemoryFolder.reason(new IOException("디스크에 자리가 없습니다")).contains("디스크에 자리가 없습니다"));
	}

	@Test
	void sizeOfNothingIsZero() throws IOException {
		try (MemoryFolder folder = new MemoryFolder(temp.resolve("없음"))) {
			assertEquals(0, folder.size());
			assertEquals(0, folder.prune(10, 5));
			folder.clear();
		}
	}

	@Test
	void worldFoldersStayInside() {
		MemoryFolder folder = new MemoryFolder(temp);
		assertEquals(temp.resolve("play.example.kr_25565").resolve("26.4.1-ab12").resolve("minecraft_overworld"),
			folder.world("Play.Example.KR:25565", "26.4.1-ab12", "minecraft:overworld"));

		for (String name : new String[] {"..", ".", "", "../../위", "C:\\Windows", "con.example.kr", "NUL", "a.", "a ", "[::1]:25565", "x".repeat(400)}) {
			Path path = folder.world(name, "f", "d");
			assertEquals(temp, path.getParent().getParent().getParent(), name);
			String made = path.getParent().getParent().getFileName().toString();
			assertTrue(made.matches("[a-z0-9_][a-z0-9._-]*"), made);
			assertTrue(made.length() <= 100 && !made.endsWith("."), made);
			assertFalse(made.matches("(con|nul)(\\..*)?"), made);
		}

		assertNotEquals(folder.world("a", "f", "d"), folder.world("b", "f", "d"));
	}

	private Path file(String name, int size, long day) throws IOException {
		Path file = temp.resolve(name);
		Files.createDirectories(file.getParent());
		Files.write(file, new byte[size]);
		Files.setLastModifiedTime(file, FileTime.fromMillis(day * 86_400_000L));
		return file;
	}
}
