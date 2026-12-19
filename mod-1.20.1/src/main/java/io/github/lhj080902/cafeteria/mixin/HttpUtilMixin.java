package io.github.lhj080902.cafeteria.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.lhj080902.cafeteria.compat.PackDownload;
import io.github.lhj080902.cafeteria.fastpack.FastPack;
import io.github.lhj080902.cafeteria.fastpack.ParallelDownload;
import net.minecraft.network.chat.Component;
import net.minecraft.util.HttpUtil;
import net.minecraft.util.ProgressListener;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;

import java.io.File;
import java.net.Proxy;
import java.net.URL;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

@Mixin(HttpUtil.class)
public abstract class HttpUtilMixin {
	/**
	 * FastPack: 바닐라가 서버 리소스팩을 받는 곳에서 나눠 받기를 먼저 해 본다.
	 * 1.20.1 의 바닐라는 받는 일을 받는 스레드에 맡기고 작업을 돌려준다. 같은 스레드에서 나눠 받기를 해 보고, 다 받았으면 바닐라처럼 끝내고,
	 * 아니면 그 자리에서 바닐라가 원래대로 받는다. 받은 파일의 해시 검사와 팩 적용은 두 경우 모두 바닐라가 이어서 한다.
	 */
	@WrapMethod(method = "downloadTo", require = 0)
	private static CompletableFuture<?> cafeteria$parallelDownload(File file, URL url, Map<String, String> headers, int maxSize, @Nullable ProgressListener listener, Proxy proxy,
		Operation<CompletableFuture<?>> original) {
		if (FastPack.standalonePresent()) {
			return original.call(file, url, headers, maxSize, listener, proxy);
		}

		// 로그에는 주소의 호스트만 남긴다 (FastPack.host).
		if (!FastPack.parallel()) {
			FastPack.log("나눠 받기가 꺼져 있어 바닐라로 받습니다: " + FastPack.host(url));
			return original.call(file, url, headers, maxSize, listener, proxy);
		}

		FastPack.log("리소스팩 다운로드 가로채기 동작: " + FastPack.host(url));
		ParallelDownload.Progress progress = new ParallelDownload.Progress() {
			private long total;

			// 바닐라가 받을 때 진행 표시에 보내는 것과 같은 글을 보낸다.
			@Override
			public void requestStart() {
				if (listener != null) {
					listener.progressStart(Component.translatable("resourcepack.downloading"));
					listener.progressStage(Component.translatable("resourcepack.requesting"));
				}
			}

			@Override
			public void downloadStart(long total) {
				this.total = total;

				if (listener != null) {
					listener.progressStage(Component.translatable("resourcepack.progress", String.format(Locale.ROOT, "%.2f", total / 1000.0F / 1000.0F)));
				}
			}

			@Override
			public void downloadedBytes(long bytes) {
				if (listener != null && total > 0) {
					listener.progressStagePercentage((int) (bytes * 100 / total));
				}
			}

			@Override
			public void requestFinished(boolean ok) {
				if (listener != null) {
					listener.stop();
				}
			}
		};

		return CompletableFuture.supplyAsync(() -> PackDownload.tryDownload(file, url, headers, maxSize, proxy, progress), HttpUtil.DOWNLOAD_EXECUTOR)
			.thenCompose(done -> done ? CompletableFuture.completedFuture(null) : original.call(file, url, headers, maxSize, listener, proxy).thenApply(result -> null));
	}
}
