package io.github.lhj080902.cafeteria.mixin;

import com.google.common.hash.HashCode;
import com.google.common.hash.HashFunction;
import io.github.lhj080902.cafeteria.compat.PackDownload;
import io.github.lhj080902.cafeteria.fastpack.FastPack;
import io.github.lhj080902.cafeteria.fastpack.ParallelDownload;
import net.minecraft.util.HttpUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.net.Proxy;
import java.net.URL;
import java.nio.file.Path;
import java.util.Map;
import java.util.OptionalLong;

@Mixin(HttpUtil.class)
public abstract class HttpUtilMixin {
	/**
	 * FastPack: 바닐라가 서버 리소스팩을 받는 곳 맨 앞에서 나눠 받기를 먼저 해 본다.
	 * 성공했을 때만 그 결과를 돌려주고, 아니면 아무것도 하지 않아서 바닐라가 원래대로 받는다. 받는 스레드에서 불린다.
	 */
	@Inject(
		method = "downloadFile(Ljava/nio/file/Path;Ljava/net/URL;Ljava/util/Map;Lcom/google/common/hash/HashFunction;Lcom/google/common/hash/HashCode;ILjava/net/Proxy;Lnet/minecraft/util/HttpUtil$DownloadProgressListener;)Ljava/nio/file/Path;",
		at = @At("HEAD"),
		cancellable = true,
		require = 0)
	private static void cafeteria$parallelDownload(Path saveDir, URL url, Map<String, String> headers, HashFunction hashFunction, HashCode requestedHash, int maxSize, Proxy proxy,
		HttpUtil.DownloadProgressListener listener, CallbackInfoReturnable<Path> cir) {
		if (FastPack.standalonePresent()) {
			return;
		}

		// 로그에는 주소의 호스트만 남긴다 (FastPack.host).
		if (!FastPack.parallel()) {
			FastPack.log("나눠 받기가 꺼져 있어 바닐라로 받습니다: " + FastPack.host(url));
			return;
		}

		FastPack.log("리소스팩 다운로드 가로채기 동작: " + FastPack.host(url));
		Path result = PackDownload.tryDownload(saveDir, url, headers, hashFunction, requestedHash, maxSize, proxy, new ParallelDownload.Progress() {
			@Override
			public void requestStart() {
				listener.requestStart();
			}

			@Override
			public void downloadStart(long total) {
				listener.downloadStart(OptionalLong.of(total));
			}

			@Override
			public void downloadedBytes(long bytes) {
				listener.downloadedBytes(bytes);
			}

			@Override
			public void requestFinished(boolean ok) {
				listener.requestFinished(ok);
			}
		});

		if (result != null) {
			cir.setReturnValue(result);
		}
	}
}
