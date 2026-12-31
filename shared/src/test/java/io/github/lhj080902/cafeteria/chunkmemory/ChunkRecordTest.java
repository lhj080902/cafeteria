package io.github.lhj080902.cafeteria.chunkmemory;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** 저장한 청크 하나의 모양. 깨졌거나 모르는 것은 없는 것으로 본다. */
class ChunkRecordTest {
	private static final byte[] BLOCKS = {1, 2, 3, 4};
	private static final byte[] PAYLOAD = {9, 1, 2, 3, 4, 7, 7};

	@Test
	void roundTrip() throws IOException {
		ChunkRecord record = ChunkRecord.of(1234L, WorldMatchTest.Terrain.natural(1), BLOCKS, PAYLOAD);
		ChunkRecord read = ChunkRecord.read(input(bytes(record)));
		assertEquals(1234L, read.savedAt());
		assertEquals(record.contentHash(), read.contentHash());
		assertEquals(record.blocksHash(), read.blocksHash());
		assertArrayEquals(WorldMatchTest.Terrain.natural(1), read.heights());
		assertArrayEquals(PAYLOAD, read.payload());
	}

	@Test
	void headHasEverythingButThePayload() throws IOException {
		ChunkRecord record = ChunkRecord.of(1234L, WorldMatchTest.Terrain.natural(1), BLOCKS, PAYLOAD);
		ChunkRecord head = ChunkRecord.readHead(input(bytes(record)));
		assertEquals(record.contentHash(), head.contentHash());
		assertEquals(record.blocksHash(), head.blocksHash());
		assertArrayEquals(record.heights(), head.heights());
		assertNull(head.payload());
	}

	@Test
	void hashesTellContentsApart() {
		long[] heights = WorldMatchTest.Terrain.flat(64);
		ChunkRecord one = ChunkRecord.of(1L, heights, BLOCKS, PAYLOAD);
		ChunkRecord same = ChunkRecord.of(2L, heights, BLOCKS.clone(), PAYLOAD.clone());
		ChunkRecord other = ChunkRecord.of(1L, heights, new byte[] {1, 2, 3, 5}, new byte[] {9, 1, 2, 3, 5, 7, 7});
		assertEquals(one.contentHash(), same.contentHash());
		assertEquals(one.blocksHash(), same.blocksHash());
		assertNotEquals(one.contentHash(), other.contentHash());
		assertNotEquals(one.blocksHash(), other.blocksHash());
	}

	@Test
	void damagedOrUnknownRecordsAreNothing() throws IOException {
		byte[] good = bytes(ChunkRecord.of(1234L, WorldMatchTest.Terrain.natural(1), BLOCKS, PAYLOAD));

		byte[] otherFormat = good.clone();
		otherFormat[0]++;
		assertNull(ChunkRecord.read(input(otherFormat)));
		assertNull(ChunkRecord.readHead(input(otherFormat)));

		byte[] flipped = good.clone();
		flipped[flipped.length - 1] ^= 1;
		assertNull(ChunkRecord.read(input(flipped)));

		for (int length = 0; length < good.length; length++) {
			assertNull(ChunkRecord.read(input(Arrays.copyOf(good, length))), "길이 " + length);
		}
	}

	/** 길이 칸이 깨져서 터무니없이 큰 수가 되어도 그만큼 메모리를 잡으려 하지 않는다. */
	@Test
	void absurdLengthsAreRefused() throws IOException {
		byte[] good = bytes(ChunkRecord.of(1234L, new long[0], BLOCKS, PAYLOAD));
		int heightsAt = 1 + 8 + 8 + 8;

		byte[] manyHeights = good.clone();
		Arrays.fill(manyHeights, heightsAt, heightsAt + 4, (byte) 0x7F);
		assertNull(ChunkRecord.read(input(manyHeights)));
		assertNull(ChunkRecord.readHead(input(manyHeights)));

		byte[] hugePayload = good.clone();
		Arrays.fill(hugePayload, heightsAt + 4, heightsAt + 8, (byte) 0x7F);
		assertNull(ChunkRecord.read(input(hugePayload)));
	}

	private static byte[] bytes(ChunkRecord record) throws IOException {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		record.write(new DataOutputStream(out));
		return out.toByteArray();
	}

	private static DataInputStream input(byte[] bytes) {
		return new DataInputStream(new ByteArrayInputStream(bytes));
	}
}
