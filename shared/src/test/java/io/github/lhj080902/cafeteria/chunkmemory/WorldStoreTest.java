package io.github.lhj080902.cafeteria.chunkmemory;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.Random;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 청크의 저장소: 지금 있는 월드가 어느 칸인지 알아보고, 그 월드의 것만 내준다. */
class WorldStoreTest {
	@TempDir
	Path folder;

	@Test
	void recognisesAWorldFromThreeChunks() {
		visit("도시", 6);
		WorldStore store = new WorldStore(folder);

		assertNull(store.find(5, 5, false));
		store.received(0, 0, chunk("도시", 0, 0));
		store.received(1, 0, chunk("도시", 1, 0));
		assertNull(store.find(5, 5, false));
		assertNull(store.world());
		store.received(2, 0, chunk("도시", 2, 0));
		assertEquals("w1", store.world());
		assertChunk("도시", 5, 5, store.find(5, 5, false));
		assertNull(store.find(50, 50, false));
		store.close();
	}

	/** 같은 주소에 이름까지 같은 월드가 여럿이다. 앞 월드의 것이 한 번이라도 나오면 엉뚱한 도시가 보인다. */
	@Test
	void neverGivesOutAnotherWorld() {
		visit("도시", 6);
		WorldStore store = new WorldStore(folder);

		for (int x = 0; x < 6; x++) {
			for (int z = 0; z < 6; z++) {
				store.received(x, z, chunk("로비", x, z));

				for (int i = 0; i < 6; i++) {
					ChunkRecord found = store.find(i, 5 - i, false);
					assertTrue(found == null || content(found).startsWith("로비"), () -> content(found));
				}
			}
		}

		assertEquals("w2", store.world());
		store.close();
	}

	@Test
	void worldsKeepTheirOwnChunks() {
		visit("도시", 6);
		visit("로비", 6);
		visit("도시", 6);
		visit("로비", 6);
		assertEquals(List.of("w1", "w2"), worlds());

		for (String name : new String[] {"도시", "로비"}) {
			WorldStore store = new WorldStore(folder);
			store.received(0, 0, chunk(name, 0, 0));
			store.received(1, 0, chunk(name, 1, 0));
			store.received(2, 0, chunk(name, 2, 0));
			assertEquals(name.equals("도시") ? "w1" : "w2", store.world());
			assertChunk(name, 4, 3, store.find(4, 3, false));
			store.close();
		}
	}

	/** 끝없는 평지는 어디나 같아서 알아볼 수 없다. */
	@Test
	void plainWorldsAreNotKept() {
		for (int visit = 0; visit < 2; visit++) {
			WorldStore store = new WorldStore(folder);

			for (int x = 0; x < 20; x++) {
				for (int z = 0; z < 20; z++) {
					store.received(x, z, ChunkRecord.of(1L, WorldMatchTest.Terrain.flat(64), bytes("평지"), bytes("평지 " + x + "," + z)));
				}
			}

			assertNull(store.world());
			store.close();
		}

		assertEquals(List.of(), worlds());
	}

	/** 평지가 아무리 넓어도 건물이 셋 있으면 알아볼 수 있다. */
	@Test
	void flatWorldsWithBuildingsAreRecognised() {
		for (int visit = 0; visit < 2; visit++) {
			WorldStore store = new WorldStore(folder);

			for (int x = 0; x < 50; x++) {
				store.received(x, 1, ChunkRecord.of(1L, WorldMatchTest.Terrain.flat(64), bytes("평지"), bytes("평지 " + x)));
			}

			for (int x = 0; x < 3; x++) {
				assertNull(store.world());
				store.received(x, 0, ChunkRecord.of(1L, WorldMatchTest.Terrain.flatWithTower(64, x), bytes("건물 " + x), bytes("건물 " + x)));
			}

			assertEquals("w1", store.world());
			assertEquals("평지 30", content(store.find(30, 1, false)));
			store.close();
		}

		assertEquals(List.of("w1"), worlds());
	}

	/** 네더처럼 천장 때문에 높이가 모두 같은 월드는 블록 내용으로 알아본다. */
	@Test
	void roofedWorldsAreRecognisedByTheirBlocks() {
		for (int visit = 0; visit < 2; visit++) {
			WorldStore store = new WorldStore(folder);

			for (int x = 0; x < 6; x++) {
				store.received(x, 0, ChunkRecord.of(1L, WorldMatchTest.Terrain.flat(128), bytes("네더 " + x), bytes("네더 " + x)));

				if (visit == 1 && x == 2) {
					assertEquals("네더 5", content(store.find(5, 0, false)));
				}
			}

			assertEquals("w1", store.world());
			store.close();
		}
	}

	/** 스폰이 똑같은 두 월드. 스폰에서는 앞 월드로 알지만, 다른 지형이 나오면 그만 믿고 새 칸을 만든다. 앞 월드의 것은 망가지지 않는다. */
	@Test
	void stopsTrustingWhenTheRestDiffers() {
		visitSharingSpawn("도시", 7);
		WorldStore store = new WorldStore(folder);

		for (int x = 0; x < 7; x++) {
			for (int z = 0; z < 2; z++) {
				store.received(x, z, chunk("스폰", x, z));
			}
		}

		assertEquals("w1", store.world());

		for (int x = 0; x < 7; x++) {
			for (int z = 2; z < 7; z++) {
				store.received(x, z, chunk("행사장", x, z));
			}
		}

		assertEquals("w2", store.world());
		assertChunk("행사장", 0, 2, store.find(0, 2, false));
		store.close();

		WorldStore again = new WorldStore(folder);

		for (int x = 0; x < 7; x++) {
			again.received(x, 6, chunk("도시", x, 6));
		}

		assertEquals("w1", again.world());
		assertChunk("도시", 0, 2, again.find(0, 2, false));
		again.close();
	}

	/** 스폰이 똑같은 두 월드(새 시즌, 형제 서버)를 다 가 보았다. 스폰에서는 어느 쪽인지 알 수 없으므로, 두 월드가 다른 자리는 내주지 않는다. */
	@Test
	void worldsWithTheSameSpawnAreNotMixedUp() {
		visitSharingSpawn("도시", 7);
		visitSharingSpawn("행사장", 7);

		for (String name : new String[] {"행사장", "도시", "행사장"}) {
			WorldStore store = new WorldStore(folder);

			for (int x = 0; x < 6; x++) {
				store.received(x, 0, chunk("스폰", x, 0));
			}

			assertChunk("스폰", 6, 1, store.find(6, 1, false));
			String before = store.world();

			for (int z = 2; z < 7; z++) {
				assertNull(store.find(3, z, false));
			}

			// 그 전에 내준 것도 믿을 수 없다. 이름이 달라져야 치운다 (Visit).
			assertNotEquals(before, store.world());

			for (int x = 0; x < 4; x++) {
				store.received(x, 2, chunk(name, x, 2));
			}

			assertEquals(name.equals("도시") ? "w1" : "w2", store.world());
			assertChunk(name, 3, 6, store.find(3, 6, false));
			store.close();
		}
	}

	/** 앞 월드인 줄 알고 저장한 것을 앞 월드에 남기지 않는다. 남으면 그 월드의 가 본 적 없는 곳에 이 월드의 지형이 나온다. */
	@Test
	void takesBackWhatWentIntoTheWrongWorld() {
		visitSharingSpawn("도시", 4);
		WorldStore store = new WorldStore(folder);

		for (int x = 0; x < 4; x++) {
			store.received(x, 0, chunk("스폰", x, 0));
		}

		// 도시에서는 가 본 적 없는 자리라, 아직 도시로 안다.
		store.received(10, 0, chunk("행사장", 10, 0));
		assertEquals("w1", store.world());

		for (int x = 0; x < 4; x++) {
			for (int z = 2; z < 7; z++) {
				store.received(x, z, chunk("행사장", x, z));
			}
		}

		assertEquals("w2", store.world());
		assertChunk("행사장", 10, 0, store.find(10, 0, false));
		store.close();

		for (String name : new String[] {"도시", "행사장"}) {
			WorldStore again = new WorldStore(folder);

			for (int x = 0; x < 4; x++) {
				again.received(x, 3, chunk(name, x, 3));
			}

			ChunkRecord found = again.find(10, 0, false);
			assertEquals(name.equals("도시") ? null : "행사장 10,0", found == null ? null : content(found));
			assertChunk("스폰", 2, 0, again.find(2, 0, false));
			again.close();
		}
	}

	/** 가 본 적 없는 곳으로 들어가면 아는 월드도 새 칸에 저장된다. 두 칸이 어긋나지 않으면 양쪽 것을 다 내준다. */
	@Test
	void oneWorldInTwoPlacesIsGivenOutAsOne() {
		visit("도시", 4);
		WorldStore far = new WorldStore(folder);

		for (int x = 0; x < 16; x++) {
			far.received(100 + x, 0, chunk("도시", 100 + x, 0));
		}

		far.close();
		assertEquals(List.of("w1", "w2"), worlds());
		WorldStore store = new WorldStore(folder);

		for (int x = 0; x < 3; x++) {
			store.received(x, 0, chunk("도시", x, 0));
			store.received(100 + x, 0, chunk("도시", 100 + x, 0));
		}

		assertChunk("도시", 3, 3, store.find(3, 3, false));
		assertChunk("도시", 115, 0, store.find(115, 0, false));
		store.close();
	}

	/** 같은 월드의 한 구역이 새로 지어졌다. 다음에는 새 모습을 내준다. */
	@Test
	void rebuiltChunksAreUpdated() {
		visit("도시", 6);
		WorldStore store = new WorldStore(folder);

		for (int x = 0; x < 6; x++) {
			store.received(x, 0, chunk("도시", x, 0));
		}

		store.received(3, 3, chunk("새 건물", 3, 3));
		assertChunk("새 건물", 3, 3, store.find(3, 3, false));
		store.close();

		WorldStore again = new WorldStore(folder);

		for (int x = 0; x < 6; x++) {
			again.received(x, 0, chunk("도시", x, 0));
		}

		assertChunk("새 건물", 3, 3, again.find(3, 3, false));
		again.close();
	}

	@Test
	void unchangedChunksAreNotWrittenAgain() {
		assertEquals(36, visit("도시", 6));
		assertEquals(0, visit("도시", 6));
	}

	@Test
	void freshMeansReceivedInThisVisit() {
		visit("도시", 6);
		WorldStore store = new WorldStore(folder);

		for (int x = 0; x < 3; x++) {
			store.received(x, 0, chunk("도시", x, 0));
		}

		assertChunk("도시", 2, 0, store.find(2, 0, true));
		assertNull(store.find(5, 5, true));
		assertNotNull(store.find(5, 5, false));
		store.close();
	}

	/** 어느 월드인지 알기 전에도, 이번에 받은 것은 내줄 수 있다. */
	@Test
	void givesOutThisVisitBeforeKnowingTheWorld() {
		visit("도시", 6);
		WorldStore store = new WorldStore(folder);
		store.received(9, 9, chunk("로비", 9, 9));
		assertNull(store.world());
		assertChunk("로비", 9, 9, store.find(9, 9, true));
		store.close();
	}

	/** 그 월드가 아닌 줄 알게 된 뒤에도, 거기에 저장한 것은 이번에 받은 것이다. */
	@Test
	void givesOutThisVisitAfterLosingTrust() {
		visitSharingSpawn("도시", 7);
		WorldStore store = new WorldStore(folder);

		for (int x = 0; x < 7; x++) {
			store.received(x, 0, chunk("스폰", x, 0));
		}

		for (int x = 0; x < 4; x++) {
			store.received(x, 2, chunk("행사장", x, 2));
		}

		assertNull(store.world());
		assertChunk("스폰", 5, 0, store.find(5, 0, true));
		assertNull(store.find(5, 1, true));
		store.close();
	}

	@Test
	void damagedFilesAreNothing() throws IOException {
		visit("도시", 6);
		Path region = folder.resolve("w1").resolve("r.0.0.mca");
		byte[] bytes = Files.readAllBytes(region);

		// 머리(어느 청크가 어디에 있는지)는 두고 내용만 망가뜨린다.
		for (int i = 8192 + 5; i < bytes.length; i++) {
			bytes[i] ^= 0x55;
		}

		Files.write(region, bytes);
		WorldStore store = new WorldStore(folder);

		for (int x = 0; x < 6; x++) {
			store.received(x, 0, chunk("도시", x, 0));
		}

		assertNull(store.find(5, 5, false));
		store.close();

		// 통째로 다른 내용이어도 마찬가지다.
		Files.write(region, bytes("이것은 청크가 아닙니다"));
		WorldStore again = new WorldStore(folder);

		for (int x = 0; x < 6; x++) {
			again.received(x, 0, chunk("도시", x, 0));
		}

		assertNull(again.find(5, 5, false));
		again.close();
	}

	/** 쓰다가 꺼지면 파일 앞의 표가 다른 청크를 가리킬 수 있다. 그것을 내주면 남의 자리에 지형이 놓인다. */
	@Test
	void chunksOfOtherPlacesAreNothing() throws IOException {
		visit("도시", 6);
		Path file = folder.resolve("w1/r.0.0.mca");
		byte[] saved = Files.readAllBytes(file);
		// 표는 청크마다 4바이트다: (5, 5) 의 것을 (4, 5) 의 것으로 바꾼다.
		System.arraycopy(saved, (4 + 5 * 32) * 4, saved, (5 + 5 * 32) * 4, 4);
		Files.write(file, saved);

		WorldStore store = new WorldStore(folder);
		store.received(0, 0, chunk("도시", 0, 0));
		store.received(1, 0, chunk("도시", 1, 0));
		store.received(2, 0, chunk("도시", 2, 0));
		assertChunk("도시", 4, 5, store.find(4, 5, false));
		assertNull(store.find(5, 5, false));
		store.close();
	}

	@Test
	void oldestWorldMakesRoom() throws IOException {
		for (int i = 1; i <= WorldStore.MAX_WORLDS; i++) {
			visit("월드" + i, 4);
			Files.setLastModifiedTime(folder.resolve("w" + i).resolve("used"), FileTime.fromMillis(1_000_000L * (i == 5 ? 1 : i + 10)));
		}

		assertEquals(WorldStore.MAX_WORLDS, worlds().size());
		visit("새 월드", 4);
		assertEquals(WorldStore.MAX_WORLDS, worlds().size());

		WorldStore store = new WorldStore(folder);

		for (int x = 0; x < 4; x++) {
			store.received(x, 0, chunk("새 월드", x, 0));
		}

		assertEquals("w5", store.world());
		store.close();
	}

	/** 저장할 수 없는 폴더여도 오류를 내지 않고, 이번에 받은 것은 그대로 내준다. */
	@Test
	void worksWithoutBeingAbleToWrite() throws IOException {
		Path blocked = folder.resolve("막힘");
		Files.write(blocked, new byte[] {1});
		WorldStore store = new WorldStore(blocked);

		for (int x = 0; x < 6; x++) {
			store.received(x, 0, chunk("도시", x, 0));
		}

		assertEquals(0, store.saved());
		assertChunk("도시", 3, 0, store.find(3, 0, true));
		store.close();
	}

	@Test
	void canBeToldToStopWriting() {
		WorldStore store = new WorldStore(folder);
		store.setWritable(false);

		for (int x = 0; x < 6; x++) {
			store.received(x, 0, chunk("도시", x, 0));
		}

		store.close();
		assertEquals(List.of(), worlds());
	}

	/** 바닐라는 1 MB 가 넘는 청크를 따로 파일로 빼고 경고를 남긴다. 그런 청크는 저장하지 않는다. */
	@Test
	void hugeChunksAreNotSaved() {
		visit("도시", 6);
		WorldStore store = new WorldStore(folder);

		for (int x = 0; x < 6; x++) {
			store.received(x, 0, chunk("도시", x, 0));
		}

		byte[] huge = new byte[ChunkRecord.MAX_PAYLOAD + 1];
		new Random(1).nextBytes(huge);
		store.received(9, 9, ChunkRecord.of(1L, WorldMatchTest.Terrain.natural(99), huge, huge));
		assertEquals(0, store.saved());
		assertNull(store.find(9, 9, false));
		store.close();
	}

	/** size x size 청크를 돌아보고 나온다. 새로 저장한 수를 돌려준다. */
	private int visit(String name, int size) {
		WorldStore store = new WorldStore(folder);

		for (int x = 0; x < size; x++) {
			for (int z = 0; z < size; z++) {
				store.received(x, z, chunk(name, x, z));
			}
		}

		store.close();
		return store.saved();
	}

	/** visit 과 같지만 앞의 두 줄(z 0, 1)은 "스폰"이다. */
	private void visitSharingSpawn(String name, int size) {
		WorldStore store = new WorldStore(folder);

		for (int x = 0; x < size; x++) {
			for (int z = 0; z < size; z++) {
				store.received(x, z, chunk(z < 2 ? "스폰" : name, x, z));
			}
		}

		store.close();
	}

	private List<String> worlds() {
		try (Stream<Path> files = Files.list(folder)) {
			return files.map(file -> file.getFileName().toString()).sorted().toList();
		} catch (IOException e) {
			throw new AssertionError(e);
		}
	}

	private static ChunkRecord chunk(String world, int x, int z) {
		String content = world + " " + x + "," + z;
		return ChunkRecord.of(1L, WorldMatchTest.Terrain.natural(content.hashCode()), bytes(content), bytes(content));
	}

	private static void assertChunk(String world, int x, int z, ChunkRecord found) {
		assertNotNull(found);
		assertEquals(world + " " + x + "," + z, content(found));
		assertArrayEquals(chunk(world, x, z).heights(), found.heights());
	}

	private static String content(ChunkRecord record) {
		return new String(record.payload(), StandardCharsets.UTF_8);
	}

	private static byte[] bytes(String text) {
		return text.getBytes(StandardCharsets.UTF_8);
	}
}
