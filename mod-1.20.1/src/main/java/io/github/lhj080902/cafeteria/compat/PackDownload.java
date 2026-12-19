package io.github.lhj080902.cafeteria.compat;

import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.fastpack.ParallelDownload;

import java.io.File;
import java.io.IOException;
import java.net.Proxy;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/**
 * FastPack 의 나눠 받기를 바닐라가 서버 리소스팩을 받는 곳(HttpUtil.downloadTo, HttpUtilMixin)에 잇는다 (1.20.1).
 * 바닐라와 똑같은 결과를 만든다: 바닐라가 받을 그 파일(server-resource-packs 의 팩 주소 SHA-1 이름)에, 같은 크기 제한으로.
 * 해시 검사는 1.20.1 바닐라가 받은 다음에 하므로 여기서는 하지 않는다 (나눠 받은 파일도 같은 검사를 거친다).
 * 조금이라도 이상하면 false 를 돌려주고, 그러면 바닐라가 원래 방식으로 받는다. 예외를 밖으로 던지지 않는다.
 */
public final class PackDownload {
	private PackDownload() {
	}

	/** 성공하면 true (file 에 다 받아 두었다), 아니면 false (바닐라로 넘긴다). */
	public static boolean tryDownload(File file, URL url, Map<String, String> headers, int maxSize, Proxy proxy, ParallelDownload.Progress progress) {
		try {
			if (!ParallelDownload.httpUrl(url)) {
				return false;
			}

			// 파일이 이미 있으면 바닐라가 크기를 비교해서 그대로 두거나 다시 받는다. 맡긴다.
			if (file.exists()) {
				CafeteriaClient.LOGGER.info("[FastPack] 이미 받아 둔 팩이 있어 바닐라에 맡깁니다: {}", file.getName());
				return false;
			}

			ParallelDownload.Plan plan = ParallelDownload.plan(url, headers, maxSize, proxy);

			if (plan == null) {
				return false;
			}

			Path target = file.toPath();
			Files.createDirectories(target.getParent());
			Path temp = Files.createTempFile(target.getParent(), "fastpack", ".tmp");

			try {
				ParallelDownload.download(plan, temp, headers, proxy, progress);
				ParallelDownload.finish(plan, temp, target, progress);
				return true;
			} finally {
				try {
					Files.deleteIfExists(temp);
				} catch (IOException ignored) {
				}
			}
		} catch (Throwable t) {
			ParallelDownload.failed(t);
			return false;
		}
	}
}
