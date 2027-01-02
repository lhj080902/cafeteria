package io.github.lhj080902.cafeteria.itemlooks;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LookFileTest {
	private static final String SERVER = "play.example.net:25565";
	@TempDir
	Path folder;

	private Path file() {
		return folder.resolve("config/looks.json");
	}

	private LookFile open() {
		return new LookFile(file());
	}

	private void write(String text) throws IOException {
		Files.createDirectories(file().getParent());
		Files.writeString(file(), text);
	}

	@Test
	void survivesARestart() throws IOException {
		assertEquals(Map.of(), open().looks(SERVER));
		open().set(SERVER, "gun/one", "gun/two");
		open().set(SERVER, "blade/one", "blade/two");
		open().set(SERVER, "blade/one", "blade/three");
		assertEquals(Map.of("gun/one", "gun/two", "blade/one", "blade/three"), open().looks(SERVER));

		try (Stream<Path> files = Files.list(file().getParent())) {
			assertEquals(List.of(file()), files.toList());
		}
	}

	@Test
	void sameFileObjectSeesTheChange() throws IOException {
		LookFile file = open();
		Map<String, String> before = file.looks(SERVER);
		file.set(SERVER, "gun/one", "gun/two");
		assertEquals(Map.of("gun/one", "gun/two"), file.looks(SERVER));
		assertEquals(Map.of(), before);
		assertThrows(UnsupportedOperationException.class, () -> file.looks(SERVER).put("a", "b"));
	}

	@Test
	void serversAreSeparate() throws IOException {
		open().set(SERVER, "gun/one", "gun/two");
		open().set("other.example.net:25565", "gun/one", "gun/three");
		assertEquals(Map.of("gun/one", "gun/two"), open().looks(SERVER));
		assertEquals(Map.of("gun/one", "gun/three"), open().looks("other.example.net:25565"));
		assertEquals(Map.of(), open().looks("third.example.net:25565"));
	}

	@Test
	void resetRemovesIt() throws IOException {
		open().set(SERVER, "gun/one", "gun/two");
		open().set(SERVER, "blade/one", "blade/two");
		open().set(SERVER, "gun/one", null);
		assertEquals(Map.of("blade/one", "blade/two"), open().looks(SERVER));
		open().set(SERVER, "blade/one", null);
		assertFalse(Files.readString(file()).contains("example"), Files.readString(file()));
		open().set(SERVER, "never/chosen", null);
		assertEquals(Map.of(), open().looks(SERVER));
	}

	@Test
	void choosingTheOriginalIsReset() throws IOException {
		open().set(SERVER, "gun/one", "gun/two");
		open().set(SERVER, "gun/one", "gun/one");
		assertEquals(Map.of(), open().looks(SERVER));
	}

	/** 읽지 못하는 파일이라고 덮어써 버리면 그동안 정한 것을 되찾을 길이 없다. */
	@Test
	void brokenFileIsKept() throws IOException {
		write("{\"servers\": {");
		LookFile file = open();
		assertEquals(Map.of(), file.looks(SERVER));
		file.set(SERVER, "gun/one", "gun/two");
		assertEquals(Map.of("gun/one", "gun/two"), open().looks(SERVER));
		assertEquals("{\"servers\": {", Files.readString(file().resolveSibling("looks.json.broken")));
	}

	@Test
	void wrongShapesAreIgnored() throws IOException {
		for (String text : List.of("", "[]", "5", "{\"servers\":[]}", "{\"servers\":{\"" + SERVER + "\":3}}", "{\"servers\":{\"" + SERVER + "\":{\"looks\":[1]}}}")) {
			write(text);
			assertEquals(Map.of(), open().looks(SERVER), text);
			open().set(SERVER, "gun/one", "gun/two");
			assertEquals(Map.of("gun/one", "gun/two"), open().looks(SERVER), text);
		}

		write("{\"servers\":{\"" + SERVER + "\":{\"looks\":{\"a\":1,\"b\":{},\"gun/one\":\"gun/two\"}}}}");
		assertEquals(Map.of("gun/one", "gun/two"), open().looks(SERVER));
	}

	/** 나중 판이 더 적어 둔 것(즐겨찾기 등)을 지우지 않는다. */
	@Test
	void unknownFieldsStay() throws IOException {
		write("{\"later\":1,\"servers\":{\"" + SERVER + "\":{\"favorites\":[\"gun/two\"],\"looks\":{}}}}");
		open().set(SERVER, "gun/one", "gun/two");
		open().set(SERVER, "gun/one", null);
		String text = Files.readString(file());
		assertTrue(text.contains("later") && text.contains("favorites"), text);
	}

	/** 쓰지 못하면 알린다. 그때까지 바꾼 것은 이번에 게임을 끌 때까지는 남는다. */
	@Test
	void tellsWhenItCannotWrite() throws IOException {
		Files.writeString(folder.resolve("config"), "폴더가 아님");
		LookFile file = open();
		assertThrows(IOException.class, () -> file.set(SERVER, "gun/one", "gun/two"));
		assertEquals(Map.of("gun/one", "gun/two"), file.looks(SERVER));
	}
}
