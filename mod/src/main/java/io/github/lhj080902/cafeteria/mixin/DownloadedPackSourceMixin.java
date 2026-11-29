package io.github.lhj080902.cafeteria.mixin;

import io.github.lhj080902.cafeteria.fastpack.FastPack;
import io.github.lhj080902.cafeteria.fastpack.FastPackServer;
import io.github.lhj080902.cafeteria.fastpack.FastPackState;
import io.github.lhj080902.cafeteria.fastpack.PackKeeper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.server.DownloadedPackSource;
import net.minecraft.client.resources.server.PackReloadConfig;
import net.minecraft.client.resources.server.ServerPackManager;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.RepositorySource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/**
 * FastPack: 재접속할 때(그리고 게임을 다시 켠 뒤에도) 같은 서버 리소스팩을 다시 적용하지 않는다.
 *
 * <p>바닐라는 서버에서 나가면 팩을 내리느라 한 번, 다시 들어가면 같은 팩인데도 새로 올리느라 또 한 번 리소스를 전부 다시 읽는다 (큰 팩은 수십 초에서 1분 넘게).
 * 모든 적용은 startReload 를 거치므로 여기서:
 * <ul>
 *   <li>나가면서 팩을 내리는 적용: 건너뛰고 팩을 그대로 둔다 ("남겨 둔 팩").</li>
 *   <li>들어와서 이미 적용돼 있는 것과 똑같은 팩(같은 파일들)을 올리는 적용: 건너뛴다.</li>
 *   <li>다른 팩, 다른 서버, 싱글 월드: 바닐라처럼 다시 적용한다 (남겨 둔 팩은 정리).</li>
 *   <li>서버 리소스팩을 받지 않기로 한 서버(서버 목록의 "사용 안 함", 받겠느냐는 물음에 "아니요"): 남겨 둔 팩을 정리한다.</li>
 *   <li>게임을 다시 켤 때: 마지막으로 적용했던 서버 팩을 처음 리소스 읽기에 같이 넣어 둔다.</li>
 * </ul>
 * 건너뛸 때도 바닐라와 똑같이 적용 성공 처리를 불러서, 게임 내부 상태와 서버에 보내는 "적용 성공" 응답은 정상으로 처리된다.
 *
 * <p>잠김과 꺼짐은 다르다. 독립 FastPack 모드가 함께 있으면(잠김) 여기의 모든 메서드가 첫 줄에서 돌아가 아무것도 하지 않는다.
 * 모듈이나 "서버 재접속 때 유지"가 꺼져 있으면 팩을 내리고 올리는 일은 바닐라에 맡기되, 지금 무엇이 적용돼 있고 어느 서버에 있는지는 계속 따라간다.
 * 그래야 다시 켰을 때 팩이 내려가 있는데도 "같은 팩"이라고 건너뛰지 않는다.
 *
 * <p>이 클래스에 더하는 필드와 메서드 이름은 모두 cafeteria$ 로 시작한다. 독립 FastPack 모드도 같은 클래스에 같은 일을 하는 것들을 더하므로, 이름이 겹치면 하나로 합쳐져 한쪽이 버려진다.
 */
@Mixin(DownloadedPackSource.class)
public abstract class DownloadedPackSourceMixin implements PackKeeper {
	@Shadow
	@Final
	Minecraft minecraft;
	@Shadow
	private RepositorySource packSource;
	@Shadow
	private PackReloadConfig.Callbacks pendingReload;

	/** 지금 실제로 적용돼 있는 서버 팩 파일들 (순서대로). null 이면 모른다 (바닐라에 맡긴다). */
	@Unique
	private volatile List<String> cafeteria$loaded = List.of();
	/** 나갈 때 내리지 않고 남겨 둔 팩이 있는지. */
	@Unique
	private volatile boolean cafeteria$kept;
	/** 방금 서버에서 나갔다 (다음 "팩 내리기" 적용을 건너뛴다). */
	@Unique
	private volatile boolean cafeteria$leaving;
	/** 팩을 남겨 둔 서버 주소. */
	@Unique
	private volatile String cafeteria$keptFor;
	/** 지금 접속한 서버 주소. */
	@Unique
	private volatile String cafeteria$current;
	/** 바닐라에 맡긴 적용이 진행 중이다. 성공하면 실제로 올라간 목록으로 loaded 를 맞춘다. */
	@Unique
	private boolean cafeteria$applying;
	/** 그 적용이 성공하면 올라간 팩을 "마지막 서버 팩"으로 적어 둘지. */
	@Unique
	private boolean cafeteria$saveApplied;

	@Shadow
	private static RepositorySource configureSource(List<Pack> packs) {
		throw new AssertionError();
	}

	@Shadow
	private List<Pack> loadRequestedPacks(List<PackReloadConfig.IdAndPath> packs) {
		throw new AssertionError();
	}

	@Shadow
	public abstract void onReloadSuccess();

	@Unique
	private static List<String> cafeteria$key(List<PackReloadConfig.IdAndPath> packs) {
		List<String> key = new ArrayList<>(packs.size());

		for (PackReloadConfig.IdAndPath pack : packs) {
			key.add(pack.path().toAbsolutePath().normalize().toString());
		}

		return key;
	}

	/**
	 * 게임을 켤 때: 마지막으로 적용했던 서버 팩을 처음 리소스 읽기에 같이 넣는다.
	 * 이 객체는 Fabric 진입점보다 먼저(게임 설정도 아직 없을 때) 만들어지므로, 여기서는 진입점이 만든 상태에 기대지 않는다. 설정은 FastPack 이 물을 때 직접 읽는다.
	 */
	@Inject(method = "<init>", at = @At("TAIL"), require = 0)
	private void cafeteria$restoreOnStart(CallbackInfo ci) {
		if (FastPack.standalonePresent()) {
			return;
		}

		FastPack.setKeeper(this);

		try {
			FastPackState.Saved saved = FastPackState.load();

			if (saved == null) {
				return;
			}

			List<PackReloadConfig.IdAndPath> list = new ArrayList<>();

			for (FastPackState.Entry entry : saved.packs()) {
				// 파일이 지워졌으면 하지 않는다.
				if (!Files.isRegularFile(entry.path())) {
					return;
				}

				list.add(new PackReloadConfig.IdAndPath(entry.id(), entry.path()));
			}

			List<Pack> packs = this.loadRequestedPacks(list);

			if (packs == null || packs.isEmpty()) {
				return;
			}

			this.packSource = configureSource(packs);
			cafeteria$loaded = cafeteria$key(list);
			cafeteria$kept = true;
			cafeteria$keptFor = saved.server();
			FastPack.log("게임을 켜면서 지난번 서버 리소스팩을 미리 불러옵니다 (" + saved.server() + ")");
		} catch (Throwable t) {
			FastPack.log("지난번 서버 팩을 미리 불러오지 못했습니다: " + t);
		}
	}

	@Inject(method = "startReload", at = @At("HEAD"), cancellable = true, require = 0)
	private void cafeteria$maybeSkip(PackReloadConfig.Callbacks callbacks, CallbackInfo ci) {
		if (FastPack.standalonePresent()) {
			return;
		}

		List<String> want;

		try {
			want = cafeteria$key(callbacks.packsToLoad());
		} catch (Throwable t) {
			// 모르면 바닐라대로.
			cafeteria$loaded = null;
			return;
		}

		boolean leaving = cafeteria$leaving;
		cafeteria$leaving = false;

		// 0) 꺼져 있으면 바닐라대로 한다. 무엇이 적용되는지만 적어 두어, 다시 켰을 때 맞게 동작하게 한다.
		if (!FastPack.rejoin()) {
			cafeteria$kept = false;
			cafeteria$keptFor = null;
			cafeteria$loaded = want;
			cafeteria$applying = true;
			cafeteria$saveApplied = false;
			return;
		}

		// 1) 서버에서 나가며 팩을 내리는 적용: 건너뛰고 남겨 둔다.
		// 접속한 서버가 없으면(싱글 월드에 든 팩을 내리는 적용) 남기지 않는다. 어느 서버의 팩인지 모르는 채로 남으면 다음 접속에서 엉뚱하게 정리된다.
		if (leaving && want.isEmpty() && cafeteria$current != null && cafeteria$loaded != null && !cafeteria$loaded.isEmpty()) {
			cafeteria$kept = true;
			cafeteria$keptFor = cafeteria$current;
			FastPack.log("서버에서 나가도 리소스팩을 남겨 둡니다 (같은 서버에 다시 들어가면 바로 적용)");
			cafeteria$finishWithoutReload(callbacks, ci);
			return;
		}

		// 2) 이미 적용돼 있는 것과 똑같은 팩: 건너뛴다.
		if (!want.isEmpty() && Objects.equals(want, cafeteria$loaded)) {
			cafeteria$kept = false;
			FastPack.notice("같은 리소스팩이 이미 적용돼 있어 다시 적용하지 않았습니다", Component.translatable("cafeteria.fastpack.notice.same_pack"));
			cafeteria$finishWithoutReload(callbacks, ci);
			return;
		}

		// 3) 그 밖에는 바닐라대로 다시 적용한다 (남겨 둔 팩도 이걸로 정리된다). 성공하면 "마지막 서버 팩"으로 적어 둔다.
		cafeteria$kept = false;
		cafeteria$loaded = want;
		cafeteria$applying = true;
		cafeteria$saveApplied = true;
	}

	/** 리소스를 다시 읽지 않고, 바닐라가 적용을 끝냈을 때와 똑같이 성공 처리한다. */
	@Unique
	private void cafeteria$finishWithoutReload(PackReloadConfig.Callbacks callbacks, CallbackInfo ci) {
		this.pendingReload = callbacks;
		this.onReloadSuccess();
		ci.cancel();
	}

	/**
	 * 바닐라에 맡긴 적용이 성공했다: 무엇이 적용돼 있는지를 실제로 올라간 목록으로 맞추고, 서버 팩이면 다음에 게임을 켤 때 미리 불러오도록 적어 둔다.
	 *
	 * <p>요청한 팩 가운데 깨진 것이 있으면 바닐라는 그 요청을 버리고 이미 쓰던 팩만 올린다. 그래서 요청한 목록이 아니라 바닐라가 이 시점에 "올렸다"고 하는 목록을 쓴다.
	 * 요청한 목록을 그대로 믿으면 올라가지도 않은 팩을 다음 접속에서 "이미 적용돼 있다"며 건너뛰고 서버에 적용됐다고 알리게 된다.
	 */
	@Inject(method = "onReloadSuccess", at = @At("HEAD"), require = 0)
	private void cafeteria$saveAfterReload(CallbackInfo ci) {
		if (FastPack.standalonePresent()) {
			return;
		}

		boolean applying = cafeteria$applying;
		boolean saveApplied = cafeteria$saveApplied;
		cafeteria$applying = false;
		cafeteria$saveApplied = false;

		// 다시 읽지 않고 끝낸 적용(finishWithoutReload)이나 서버 팩과 상관없는 다시 읽기면 맞출 것이 없다.
		if (!applying || this.pendingReload == null) {
			return;
		}

		List<PackReloadConfig.IdAndPath> save;

		try {
			save = this.pendingReload.packsToLoad();
			cafeteria$loaded = cafeteria$key(save);
		} catch (Throwable t) {
			// 모르면 바닐라대로.
			cafeteria$loaded = null;
			return;
		}

		if (!saveApplied) {
			return;
		}

		try {
			if (save.isEmpty() || cafeteria$current == null) {
				FastPackState.clear();
			} else {
				List<FastPackState.Entry> entries = new ArrayList<>();

				for (PackReloadConfig.IdAndPath pack : save) {
					entries.add(new FastPackState.Entry(pack.id(), pack.path()));
				}

				FastPackState.save(new FastPackState.Saved(cafeteria$current, entries));
			}
		} catch (Throwable t) {
			FastPack.log("마지막 서버 팩을 저장하지 못했습니다: " + t);
		}
	}

	/** 적용이 실패해서 바닐라가 복구하면 무엇이 적용돼 있는지 모르므로, 다음에는 바닐라대로 한다. */
	@Inject(method = {"onRecovery", "onRecoveryFailure"}, at = @At("HEAD"), require = 0)
	private void cafeteria$forget(CallbackInfo ci) {
		if (FastPack.standalonePresent()) {
			return;
		}

		// 남겨 둔 팩과 게임을 켤 때 미리 불러온 팩은 바닐라가 모르는 팩이라 복구할 때도 그대로 남는다.
		// 그 팩이 실패의 원인이면 복구도 또 실패해 (특히 게임을 켜는 도중에) 게임이 꺼질 수 있으므로 여기서 뺀다.
		if (cafeteria$kept && this.pendingReload == null) {
			FastPack.log("리소스 적용이 실패해서 남겨 둔 서버 팩을 뺍니다");
			this.packSource = configureSource(List.of());
		}

		cafeteria$loaded = null;
		cafeteria$kept = false;
		cafeteria$applying = false;
		cafeteria$saveApplied = false;
		FastPackState.clear();
	}

	@Inject(method = "cleanupAfterDisconnect", at = @At("HEAD"), require = 0)
	private void cafeteria$onLeave(CallbackInfo ci) {
		if (FastPack.standalonePresent()) {
			return;
		}

		cafeteria$leaving = true;
	}

	/**
	 * 서버에 들어갈 때: 다른 서버거나, 서버 리소스팩을 받지 않기로 해 둔 서버면 남겨 둔 팩을 정리한다.
	 *
	 * <p>바닐라는 이 메서드를 게임 스레드가 아니라 접속용 스레드("Server Connector")에서 부른다.
	 * 여기서는 어느 서버인지만 알아내고, 상태를 바꾸거나 리소스를 다시 읽는 일은 게임 스레드로 넘긴다.
	 * (서버가 리소스팩을 보내는 것은 그보다 뒤이므로 순서는 그대로 지켜진다.)
	 */
	@Inject(method = "configureForServerControl", at = @At("HEAD"), require = 0)
	private void cafeteria$onJoinServer(Connection connection, ServerPackManager.PackPromptStatus status, CallbackInfo ci) {
		if (FastPack.standalonePresent()) {
			return;
		}

		String server = FastPackServer.current(connection);
		boolean declined = status == ServerPackManager.PackPromptStatus.DECLINED;
		this.minecraft.execute(() -> cafeteria$joinedServer(server, declined));
	}

	/** declined: 서버 목록에서 이 서버의 "서버 리소스팩"을 사용 안 함으로 해 두었다. */
	@Unique
	private void cafeteria$joinedServer(String server, boolean declined) {
		cafeteria$leaving = false;
		cafeteria$current = server;

		if (!cafeteria$kept) {
			return;
		}

		if (!Objects.equals(server, cafeteria$keptFor)) {
			FastPack.notice("다른 서버라서 남겨 둔 리소스팩을 정리했습니다 (" + cafeteria$keptFor + " → " + server + ")",
				Component.translatable("cafeteria.fastpack.notice.other_server", String.valueOf(cafeteria$keptFor), String.valueOf(server)));
			cafeteria$dropKept();
		} else if (declined) {
			// 바닐라는 이때 서버가 보내는 팩을 받지 않고 거절했다고만 알린다. 남겨 둔 팩을 그대로 두면 사용자가 끈 팩이 계속 보인다.
			FastPack.log("서버 리소스팩을 받지 않기로 해 둔 서버라서 남겨 둔 리소스팩을 정리합니다");
			cafeteria$dropKept();
		}
	}

	/**
	 * 서버 리소스팩을 받겠느냐는 물음에 "아니요"를 골랐다: 남겨 둔 팩도 내린다 (기록도 지워져 게임을 다시 켜도 돌아오지 않는다).
	 * 물음 화면의 버튼에서만 불리므로 게임 스레드다. 접속할 때의 거절은 바닐라가 이 메서드를 거치지 않으므로 위에서 따로 본다.
	 */
	@Inject(method = "rejectServerPacks", at = @At("HEAD"), require = 0)
	private void cafeteria$onRejectPacks(CallbackInfo ci) {
		if (FastPack.standalonePresent() || !cafeteria$kept) {
			return;
		}

		FastPack.log("서버 리소스팩을 받지 않기로 해서 남겨 둔 리소스팩을 정리합니다");
		cafeteria$dropKept();
	}

	/** 싱글 월드(월드에 리소스팩이 들어 있는 경우)에 들어갈 때: 남겨 둔 서버 팩을 정리한다. */
	@Inject(method = "configureForLocalWorld", at = @At("HEAD"), require = 0)
	private void cafeteria$onLocalWorld(CallbackInfo ci) {
		if (FastPack.standalonePresent()) {
			return;
		}

		this.cafeteria$enterLocalWorld();
	}

	/**
	 * 싱글 월드에 들어가기 직전 (MinecraftMixin 이 부른다).
	 * 바닐라는 configureForLocalWorld 를 "월드 폴더에 리소스팩(resources.zip)이 들어 있을 때"만 부르기 때문에, 그것만 믿으면 보통의 싱글 월드에서는 서버 팩이 그대로 남는다.
	 */
	@Override
	public CompletableFuture<Void> cafeteria$enterLocalWorld() {
		if (FastPack.standalonePresent()) {
			return null;
		}

		cafeteria$leaving = false;
		cafeteria$current = null;

		if (!cafeteria$kept) {
			return null;
		}

		FastPack.log("싱글 월드라서 남겨 둔 리소스팩을 정리합니다");
		return cafeteria$dropKept();
	}

	/** 남겨 둔 팩을 내리고 리소스를 다시 읽는다. 게임 스레드에서만 부른다. 다시 읽기가 끝나면 완료되는 작업을 돌려준다. */
	@Unique
	private CompletableFuture<Void> cafeteria$dropKept() {
		cafeteria$kept = false;
		cafeteria$keptFor = null;
		cafeteria$loaded = List.of();
		FastPackState.clear();
		this.packSource = configureSource(List.of());
		return this.minecraft.reloadResourcePacks();
	}

	@Override
	public String cafeteria$keptServer() {
		if (FastPack.standalonePresent() || !cafeteria$kept) {
			return null;
		}

		return cafeteria$keptFor == null ? "?" : cafeteria$keptFor;
	}

	@Override
	public boolean cafeteria$dropKeptNow() {
		if (FastPack.standalonePresent() || !cafeteria$kept) {
			return false;
		}

		FastPack.log("설정 창에서 남겨 둔 리소스팩을 정리합니다");
		cafeteria$dropKept();
		return true;
	}
}
