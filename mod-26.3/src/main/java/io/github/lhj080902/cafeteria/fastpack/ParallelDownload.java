package io.github.lhj080902.cafeteria.fastpack;

import com.google.common.hash.HashCode;
import com.google.common.hash.HashFunction;
import com.google.common.hash.Hasher;
import io.github.lhj080902.cafeteria.CafeteriaClient;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 서버 리소스팩을 HTTP Range 로 여러 조각 나눠 동시에 받는다.
 *
 * <p>바닐라와 똑같은 결과를 만든다: 같은 폴더(saveDir)에 같은 이름(SHA-1 16진수)으로, 같은 해시 검사, 같은 크기 제한.
 * 팩 내용은 한 바이트도 바꾸지 않는다 (풀거나 다시 압축하지 않으므로 보호된 팩도 그대로다).
 * 조금이라도 이상하면 null 을 돌려주고, 그러면 바닐라가 원래 방식으로 받는다. 예외를 밖으로 던지지 않는다.
 */
public final class ParallelDownload {
	/** 이보다 작은 파일은 나눠 받을 이득이 적어 바닐라에 맡긴다. */
	private static final long MIN_SIZE = 8L * 1024 * 1024;
	/** 동시 연결 수. */
	private static final int CONNECTIONS = 6;
	/** 한 번에 요청하는 조각 크기 (빠른 연결이 남은 조각을 더 가져간다). */
	private static final long SEGMENT = 4L * 1024 * 1024;
	/** 조각 하나당 다시 시도 횟수. */
	private static final int RETRIES = 3;
	private static final int CONNECT_TIMEOUT_MS = 15_000;
	private static final int READ_TIMEOUT_MS = 30_000;

	private static final Pattern CONTENT_RANGE = Pattern.compile("bytes\\s+(\\d+)-(\\d+)/(\\d+)", Pattern.CASE_INSENSITIVE);
	private static final AtomicInteger THREAD_NO = new AtomicInteger();

	/** 바닐라의 진행 표시(HttpUtil.DownloadProgressListener)를 감싼 것. */
	public interface Progress {
		void requestStart();

		void downloadStart(long total);

		void downloadedBytes(long bytes);

		void requestFinished(boolean ok);
	}

	/** Range 를 지원하는지 물어봐서 알아낸 것: 리다이렉트를 따라간 뒤의 주소, 전체 크기, 조각을 받는 사이에 파일이 바뀌지 않았는지 확인할 값. */
	private record Probe(URL url, long total, String validator) {
	}

	private ParallelDownload() {
	}

	/** 성공하면 바닐라가 돌려줬을 경로, 아니면 null (바닐라로 넘긴다). */
	public static Path tryDownload(Path saveDir, URL url, Map<String, String> headers, HashFunction hashFunction, HashCode requestedHash, int maxSize, Proxy proxy, Progress progress) {
		try {
			String protocol = url.getProtocol().toLowerCase(Locale.ROOT);

			if (!protocol.equals("http") && !protocol.equals("https")) {
				CafeteriaClient.LOGGER.info("[FastPack] http(s) 주소가 아니라({}) 바닐라로 받습니다", protocol);
				return null;
			}

			// 이미 받아 둔 파일이 있으면 바닐라가 해시를 확인하고 그대로 쓴다(캐시). 맡긴다.
			if (requestedHash != null && Files.exists(saveDir.resolve(requestedHash.toString()))) {
				CafeteriaClient.LOGGER.info("[FastPack] 이미 받아 둔 팩이라 다운로드하지 않습니다 (걸리는 시간은 팩 적용 단계): {}", requestedHash);
				return null;
			}

			Probe probe = probe(url, headers, proxy);

			if (probe == null) {
				return null;
			}

			if (probe.total < MIN_SIZE) {
				CafeteriaClient.LOGGER.info("[FastPack] 팩이 작아서({} KB) 바닐라로 받습니다", probe.total / 1024);
				return null;
			}

			if (probe.total > maxSize) {
				// 바닐라가 똑같은 오류를 내도록 맡긴다.
				CafeteriaClient.LOGGER.info("[FastPack] 팩이 크기 한도({} MB)보다 커서 바닐라에 맡깁니다", maxSize / (1024 * 1024));
				return null;
			}

			return download(saveDir, probe, headers, hashFunction, requestedHash, proxy, progress);
		} catch (Throwable t) {
			// 오류 글에 받으려던 주소가 통째로 들어 있을 수 있어서 호스트만 남긴다.
			CafeteriaClient.LOGGER.warn("[FastPack] 나눠 받기 실패, 바닐라 방식으로 받습니다: {}", FastPack.safeText(t));
			return null;
		}
	}

	/** bytes=0-0 을 요청해 Range 지원 여부와 전체 크기를 알아낸다. */
	private static Probe probe(URL url, Map<String, String> headers, Proxy proxy) throws IOException {
		HttpURLConnection connection = open(url, headers, proxy);

		try {
			connection.setRequestProperty("Range", "bytes=0-0");
			int code = connection.getResponseCode();

			if (code != 206) {
				CafeteriaClient.LOGGER.info("[FastPack] 서버가 Range 를 지원하지 않아 바닐라로 받습니다 (응답 {})", code);
				return null;
			}

			Matcher matcher = CONTENT_RANGE.matcher(String.valueOf(connection.getHeaderField("Content-Range")));

			if (!matcher.find() || Long.parseLong(matcher.group(1)) != 0) {
				return null;
			}

			long total = Long.parseLong(matcher.group(3));
			drain(connection);
			String etag = connection.getHeaderField("ETag");
			String validator = etag != null && !etag.startsWith("W/") ? etag : connection.getHeaderField("Last-Modified");
			// 리다이렉트를 따라간 뒤의 실제 주소로 조각을 받는다.
			return new Probe(connection.getURL(), total, validator);
		} finally {
			connection.disconnect();
		}
	}

	private static Path download(Path saveDir, Probe probe, Map<String, String> headers, HashFunction hashFunction, HashCode requestedHash, Proxy proxy, Progress progress) throws Exception {
		long total = probe.total;
		int segments = (int) ((total + SEGMENT - 1) / SEGMENT);
		int threads = Math.min(CONNECTIONS, segments);
		CafeteriaClient.LOGGER.info("[FastPack] {} 에서 {} 개 연결로 나눠 받습니다 ({} MB)", FastPack.host(probe.url), threads, total / (1024 * 1024));
		long startedAt = System.nanoTime();

		Files.createDirectories(saveDir);
		Path temp = Files.createTempFile(saveDir, "fastpack", ".tmp");
		ExecutorService pool = Executors.newFixedThreadPool(threads, runnable -> {
			Thread thread = new Thread(runnable, "Cafeteria-FastPack-" + THREAD_NO.incrementAndGet());
			thread.setDaemon(true);
			return thread;
		});

		try (FileChannel channel = FileChannel.open(temp, StandardOpenOption.WRITE, StandardOpenOption.READ)) {
			progress.requestStart();
			progress.downloadStart(total);

			AtomicInteger next = new AtomicInteger();
			AtomicLong done = new AtomicLong();
			AtomicBoolean failed = new AtomicBoolean();
			List<Future<?>> futures = new ArrayList<>();

			for (int i = 0; i < threads; i++) {
				futures.add(pool.submit(() -> {
					int segment;

					while (!failed.get() && (segment = next.getAndIncrement()) < segments) {
						long from = segment * SEGMENT;
						long to = Math.min(total, from + SEGMENT) - 1;
						fetchSegment(probe, headers, proxy, channel, from, to, done, failed);
					}

					return null;
				}));
			}

			// 진행 표시는 이 스레드(바닐라의 다운로드 스레드)에서만 부른다.
			for (Future<?> future : futures) {
				while (true) {
					try {
						future.get(100, TimeUnit.MILLISECONDS);
						break;
					} catch (TimeoutException e) {
						progress.downloadedBytes(done.get());
					} catch (ExecutionException e) {
						failed.set(true);
						throw new IOException("조각 받기 실패", e.getCause());
					}
				}
			}

			if (failed.get() || done.get() != total) {
				throw new IOException("받은 크기가 맞지 않음 " + done.get() + "/" + total);
			}

			progress.downloadedBytes(total);
			channel.force(false);

			// 바닐라와 같은 해시 검사.
			HashCode actual = hash(channel, hashFunction);
			channel.close();

			if (requestedHash != null && !actual.equals(requestedHash)) {
				throw new IOException("해시 불일치: 받은 것 " + actual + ", 요청 " + requestedHash);
			}

			Path target = saveDir.resolve((requestedHash != null ? requestedHash : actual).toString());
			Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);

			try {
				Files.setLastModifiedTime(target, FileTime.from(Instant.now()));
			} catch (IOException ignored) {
			}

			progress.requestFinished(true);
			String megabytes = String.format(Locale.ROOT, "%.1f", total / (1024.0 * 1024.0));
			String seconds = String.format(Locale.ROOT, "%.1f", (System.nanoTime() - startedAt) / 1e9);
			FastPack.notice("리소스팩을 " + threads + "개 연결로 나눠 받았습니다 (" + megabytes + " MB, " + seconds + "초)",
				Component.translatable("cafeteria.fastpack.notice.parallel", threads, megabytes, seconds));
			return target;
		} finally {
			// 실패해도 진행 표시에 실패를 알리지 않는다: 바닐라가 requestStart 부터 다시 시작한다.
			pool.shutdownNow();

			try {
				Files.deleteIfExists(temp);
			} catch (IOException ignored) {
			}
		}
	}

	private static void fetchSegment(Probe probe, Map<String, String> headers, Proxy proxy, FileChannel channel, long from, long to, AtomicLong done, AtomicBoolean failed) throws IOException {
		IOException last = null;

		for (int attempt = 0; attempt < RETRIES && !failed.get(); attempt++) {
			long written = 0;
			HttpURLConnection connection = open(probe.url, headers, proxy);

			try {
				connection.setRequestProperty("Range", "bytes=" + from + "-" + to);

				if (probe.validator != null) {
					connection.setRequestProperty("If-Range", probe.validator);
				}

				int code = connection.getResponseCode();

				if (code != 206) {
					throw new IOException("조각 응답 " + code);
				}

				Matcher matcher = CONTENT_RANGE.matcher(String.valueOf(connection.getHeaderField("Content-Range")));

				if (!matcher.find() || Long.parseLong(matcher.group(1)) != from || Long.parseLong(matcher.group(2)) != to || Long.parseLong(matcher.group(3)) != probe.total) {
					throw new IOException("Content-Range 가 맞지 않음: " + connection.getHeaderField("Content-Range"));
				}

				long need = to - from + 1;
				byte[] buffer = new byte[64 * 1024];

				try (InputStream in = connection.getInputStream()) {
					while (written < need) {
						int read = in.read(buffer, 0, (int) Math.min(buffer.length, need - written));

						if (read < 0) {
							throw new IOException("조각이 중간에 끊김");
						}

						ByteBuffer bytes = ByteBuffer.wrap(buffer, 0, read);
						long position = from + written;

						while (bytes.hasRemaining()) {
							position += channel.write(bytes, position);
						}

						written += read;
						done.addAndGet(read);
					}
				}

				return;
			} catch (IOException e) {
				last = e;
				// 다시 받을 부분은 진행에서 뺀다.
				done.addAndGet(-written);
			} finally {
				connection.disconnect();
			}
		}

		failed.set(true);
		throw last != null ? last : new IOException("취소됨");
	}

	private static HttpURLConnection open(URL url, Map<String, String> headers, Proxy proxy) throws IOException {
		// 바닐라와 같은 프록시, 같은 헤더(User-Agent 등).
		HttpURLConnection connection = (HttpURLConnection) url.openConnection(proxy);
		connection.setInstanceFollowRedirects(true);
		connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
		connection.setReadTimeout(READ_TIMEOUT_MS);
		headers.forEach(connection::setRequestProperty);
		// 압축되면 바이트 위치가 달라지므로 원본 그대로 달라고 한다.
		connection.setRequestProperty("Accept-Encoding", "identity");
		return connection;
	}

	private static void drain(HttpURLConnection connection) {
		try (InputStream in = connection.getInputStream()) {
			in.readAllBytes();
		} catch (IOException ignored) {
		}
	}

	private static HashCode hash(FileChannel channel, HashFunction hashFunction) throws IOException {
		Hasher hasher = hashFunction.newHasher();
		ByteBuffer buffer = ByteBuffer.allocate(1024 * 1024);
		long position = 0;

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

		return hasher.hash();
	}
}
