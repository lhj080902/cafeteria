package io.github.lhj080902.cafeteria.chunkmemory;

import com.google.common.hash.Hashing;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.EOFException;
import java.io.IOException;

/**
 * 저장한 청크 하나. 앞쪽은 어느 월드인지 알아보고 바뀌었는지 견주는 데 쓰는 값이고, payload 는 서버가 보낸 패킷의 내용 그대로다.
 * 견줄 때는 앞쪽만 읽는다 (readHead. 그때 payload 는 null 이다).
 *
 * @param savedAt     받은 때 (System.currentTimeMillis)
 * @param contentHash payload 의 해시. 바뀌지 않은 청크를 다시 쓰지 않고, 깨진 파일을 알아보는 데 쓴다
 * @param blocksHash  블록 내용만의 해시. 높이가 평평해서 견줄 것이 없는 청크(네더 등)를 알아보는 데 쓴다
 * @param heights     땅의 높이 (WorldMatch)
 */
record ChunkRecord(long savedAt, long contentHash, long blocksHash, long[] heights, byte[] payload) {
	/** 형식의 번호. 모양을 바꾸면 올린다. 번호가 다른 레코드는 없는 것으로 본다. */
	private static final int FORMAT = 1;
	/** 이보다 큰 청크는 저장하지 않는다. RegionFile 은 압축해도 1 MB 가 넘는 것을 따로 파일로 빼고 경고를 남긴다. */
	static final int MAX_PAYLOAD = 1_000_000;
	/** 열 256개를 32비트씩 담아도 128개다. */
	private static final int MAX_HEIGHTS = 128;

	static ChunkRecord of(long savedAt, long[] heights, byte[] blocks, byte[] payload) {
		return new ChunkRecord(savedAt, hash(payload), hash(blocks), heights, payload);
	}

	void write(DataOutput out) throws IOException {
		out.writeByte(FORMAT);
		out.writeLong(savedAt);
		out.writeLong(contentHash);
		out.writeLong(blocksHash);
		out.writeInt(heights.length);

		for (long height : heights) {
			out.writeLong(height);
		}

		out.writeInt(payload.length);
		out.write(payload);
	}

	/** 모르는 형식이거나 깨졌으면 null. */
	static ChunkRecord read(DataInput in) throws IOException {
		try {
			ChunkRecord head = readHead(in);

			if (head == null) {
				return null;
			}

			int length = in.readInt();

			if (length < 0 || length > MAX_PAYLOAD) {
				return null;
			}

			byte[] payload = new byte[length];
			in.readFully(payload);
			return hash(payload) == head.contentHash ? new ChunkRecord(head.savedAt, head.contentHash, head.blocksHash, head.heights, payload) : null;
		} catch (EOFException e) {
			return null;
		}
	}

	/** payload 를 뺀 앞쪽만 읽는다. 모르는 형식이거나 잘렸으면 null. */
	static ChunkRecord readHead(DataInput in) throws IOException {
		try {
			if (in.readByte() != FORMAT) {
				return null;
			}

			long savedAt = in.readLong();
			long contentHash = in.readLong();
			long blocksHash = in.readLong();
			int length = in.readInt();

			if (length < 0 || length > MAX_HEIGHTS) {
				return null;
			}

			long[] heights = new long[length];

			for (int i = 0; i < length; i++) {
				heights[i] = in.readLong();
			}

			return new ChunkRecord(savedAt, contentHash, blocksHash, heights, null);
		} catch (EOFException e) {
			return null;
		}
	}

	private static long hash(byte[] bytes) {
		return Hashing.murmur3_128().hashBytes(bytes).asLong();
	}
}
