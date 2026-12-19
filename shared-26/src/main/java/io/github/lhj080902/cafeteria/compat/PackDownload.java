package io.github.lhj080902.cafeteria.compat;

import com.google.common.hash.HashCode;
import com.google.common.hash.HashFunction;
import com.google.common.hash.Hasher;
import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.fastpack.ParallelDownload;

import java.io.IOException;
import java.net.Proxy;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Map;

/**
 * FastPack 의 나눠 받기를 바닐라가 서버 리소스팩을 받는 곳(HttpUtil.downloadFile, HttpUtilMixin)에 잇는다 (26.3, 26.4).
 * 바닐라와 똑같은 결과를 만든다: 같은 폴더(saveDir)에 같은 이름(SHA-1 16진수)으로, 같은 해시 검사, 같은 크기 제한.
 * 조금이라도 이상하면 null 을 돌려주고, 그러면 바닐라가 원래 방식으로 받는다. 예외를 밖으로 던지지 않는다.
 */
public final class PackDownload {
	private PackDownload() {
	}

	/** 성공하면 바닐라가 돌려줬을 경로, 아니면 null (바닐라로 넘긴다). */
	public static Path tryDownload(Path saveDir, URL url, Map<String, String> headers, HashFunction hashFunction, HashCode requestedHash, int maxSize, Proxy proxy,
		ParallelDownload.Progress progress) {
		try {
			if (!ParallelDownload.httpUrl(url)) {
				return null;
			}

			// 이미 받아 둔 파일이 있으면 바닐라가 해시를 확인하고 그대로 쓴다(캐시). 맡긴다.
			if (requestedHash != null && Files.exists(saveDir.resolve(requestedHash.toString()))) {
				CafeteriaClient.LOGGER.info("[FastPack] 이미 받아 둔 팩이라 다운로드하지 않습니다 (걸리는 시간은 팩 적용 단계): {}", requestedHash);
				return null;
			}

			ParallelDownload.Plan plan = ParallelDownload.plan(url, headers, maxSize, proxy);

			if (plan == null) {
				return null;
			}

			Files.createDirectories(saveDir);
			Path temp = Files.createTempFile(saveDir, "fastpack", ".tmp");

			try {
				ParallelDownload.download(plan, temp, headers, proxy, progress);

				// 바닐라와 같은 해시 검사.
				HashCode actual = hash(temp, hashFunction);

				if (requestedHash != null && !actual.equals(requestedHash)) {
					throw new IOException("해시 불일치: 받은 것 " + actual + ", 요청 " + requestedHash);
				}

				Path target = saveDir.resolve((requestedHash != null ? requestedHash : actual).toString());
				ParallelDownload.finish(plan, temp, target, progress);
				return target;
			} finally {
				try {
					Files.deleteIfExists(temp);
				} catch (IOException ignored) {
				}
			}
		} catch (Throwable t) {
			ParallelDownload.failed(t);
			return null;
		}
	}

	private static HashCode hash(Path file, HashFunction hashFunction) throws IOException {
		Hasher hasher = hashFunction.newHasher();
		ByteBuffer buffer = ByteBuffer.allocate(1024 * 1024);
		long position = 0;

		try (FileChannel channel = FileChannel.open(file, StandardOpenOption.READ)) {
			while (true) {
				buffer.clear();
				int read = channel.read(buffer, position);

				if (read < 0) {
					break;
				}

				position += read;
				buffer.flip();
				hasher.putBytes(buffer);
			}
		}

		return hasher.hash();
	}
}
