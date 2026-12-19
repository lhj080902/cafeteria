package io.github.lhj080902.cafeteria.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.github.lhj080902.cafeteria.fastpack.FastPack;
import io.github.lhj080902.cafeteria.fastpack.FastPackServer;
import io.github.lhj080902.cafeteria.fastpack.FastPackState;
import io.github.lhj080902.cafeteria.fastpack.PackKeeper;
import io.github.lhj080902.cafeteria.pack.PackLoading;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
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
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;

/**
 * FastPack: 재접속할 때(그리고 게임을 다시 켠 뒤에도) 같은 서버 리소스팩을 다시 적용하지 않는다.
 *
 * <p>바닐라는 서버에서 나가면 팩을 내리느라 한 번, 다시 들어가면 같은 팩인데도 새로 올리느라 또 한 번 리소스를 전부 다시 읽는다 (큰 팩은 수십 초에서 1분 넘게).
 * 모든 적용은 startReload 를 거치므로 여기서:
 * <ul>
 *   <li>나가면서 팩을 내리는 적용: 건너뛰고 팩을 그대로 둔다 ("남겨 둔 팩").</li>
 *   <li>들어와서 이미 적용돼 있는 것과 똑같은 팩(같은 파일들)을 올리는 적용: 건너뛴다. 다른 서버여도 마찬가지다.</li>
 *   <li>다른 팩, 싱글 월드: 바닐라처럼 다시 적용한다 (남겨 둔 팩은 정리).</li>
 *   <li>다른 서버: 그 서버가 보낸 팩을 올릴 때 남겨 둔 팩도 함께 정리한다. 팩을 보내지 않는 서버면 월드에 들어온 뒤에 정리한다.
 *       들어가는 동안 미리 내리면 다시 읽기가 두 번(내리기, 올리기)이 된다.</li>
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
	@Final
	ServerPackManager manager;
	@Shadow
	private RepositorySource packSource;
	@Shadow
	private PackReloadConfig.Callbacks pendingReload;

	/** 받은 팩의 파일 이름: 내용의 sha1. */
	@Unique
	private static final Pattern SHA1 = Pattern.compile("[0-9a-f]{40}");
	/**
	 * 월드에 들어와 있는 채로 다시 읽기를 미루는 틱 수 (2초).
	 * 서버 팩을 거절했을 때는 거절한 사람을 내보내는 서버의 접속 끊김이, 다른 서버에 들어왔을 때는 그 서버가 월드에 들어온 사람에게 보내는 팩이 그 안에 온다.
	 */
	@Unique
	private static final int RELOAD_GRACE_TICKS = 40;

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
	/**
	 * 남겨 둔 팩을 내리는 리소스 다시 읽기를 아직 시작하지 않았다 (틱의 끝에서 시작한다: reloadIfDeferred). 게임 스레드에서만 읽고 쓴다.
	 * 팩을 거절했을 때는 이미 잊은 뒤(kept 거짓)고, 다른 서버에 들어갈 때는 어떤 팩이 올지 아직 몰라서 그대로 남겨 둔 채(kept 참)다.
	 */
	@Unique
	private boolean cafeteria$reloadDeferred;
	/** 월드에 들어와 있을 때, 미뤄 둔 다시 읽기를 시작하기 전에 더 기다릴 틱 수 (cafeteria$reloadIfDeferred). 게임 스레드에서만 읽고 쓴다. */
	@Unique
	private int cafeteria$reloadGraceTicks;
	/** 팩을 남겨 둔 채 들어가는 다른 서버와의 연결. 게임 스레드에서만 읽고 쓴다. */
	@Unique
	private Connection cafeteria$joining;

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

	/**
	 * 팩 파일들을 견줄 이름. 게임이 받은 팩은 downloads/팩 id/sha1 에 있으므로 sha1 만 본다. 서버(나 프록시의 하위 서버)가 같은 파일을 다른 id 로 보내도 같은 팩이다.
	 * 그 밖의 파일(월드 폴더의 resourcepacks/resources.zip)은 경로를 쓴다.
	 */
	@Unique
	private static List<String> cafeteria$key(List<PackReloadConfig.IdAndPath> packs) {
		List<String> key = new ArrayList<>(packs.size());

		for (PackReloadConfig.IdAndPath pack : packs) {
			Path path = pack.path().toAbsolutePath().normalize();
			String name = path.getFileName().toString();
			key.add(path.startsWith(FastPackState.downloadsDir()) && SHA1.matcher(name).matches() ? name : path.toString());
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
			// 바닐라가 지금 다시 읽으므로 미뤄 둔 것은 따로 할 필요가 없다 (아래 3 도 같다).
			cafeteria$reloadDeferred = false;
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
			cafeteria$reloadDeferred = false;
			FastPack.notice("같은 리소스팩이 이미 적용돼 있어 다시 적용하지 않았습니다", Component.translatable("cafeteria.fastpack.notice.same_pack"));
			cafeteria$finishWithoutReload(callbacks, ci);
			return;
		}

		// 3) 그 밖에는 바닐라대로 다시 적용한다 (남겨 둔 팩도 이걸로 정리된다). 다 올라가면 "마지막 서버 팩"으로 적어 둔다 (saveAfterReload).
		if (cafeteria$kept && !Objects.equals(cafeteria$current, cafeteria$keptFor)) {
			cafeteria$noticeOtherServer();
		}

		cafeteria$kept = false;
		cafeteria$loaded = want;
		cafeteria$reloadDeferred = false;
	}

	/** 리소스를 다시 읽지 않고, 바닐라가 적용을 끝냈을 때와 똑같이 성공 처리한다. */
	@Unique
	private void cafeteria$finishWithoutReload(PackReloadConfig.Callbacks callbacks, CallbackInfo ci) {
		this.pendingReload = callbacks;
		this.onReloadSuccess();
		ci.cancel();
	}

	/**
	 * 바닐라가 새 팩 목록을 올리려고 리소스 다시 읽기를 걸었다: 무엇이 적용돼 있는지를 실제로 올리는 목록으로 맞추고, 그 다시 읽기가 끝나면 다음에 게임을 켤 때 미리 불러오도록 적어 둔다.
	 *
	 * <p>요청한 팩 가운데 깨진 것이 있으면 바닐라는 그 요청을 버리고 이미 쓰던 팩만 올린다. 그래서 요청한 목록이 아니라 바닐라가 이 시점에 "올린다"고 하는 목록을 쓴다.
	 * 요청한 목록을 그대로 믿으면 올라가지도 않은 팩을 다음 접속에서 "이미 적용돼 있다"며 건너뛰고 서버에 적용됐다고 알리게 된다.
	 *
	 * <p>바닐라의 성공 처리(onReloadSuccess)를 믿고 적으면 안 된다. 다른 다시 읽기가 돌고 있으면 바닐라는 이 다시 읽기를 그 뒤로 밀어 두고, 앞의 것이 끝날 때 이 팩도 적용됐다고 본다.
	 * 그때는 팩이 아직 올라가지 않았고 걸린 시간도 앞의 것이다.
	 */
	@ModifyExpressionValue(method = "startReload", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;reloadResourcePacks()Ljava/util/concurrent/CompletableFuture;"), require = 0)
	private CompletableFuture<Void> cafeteria$saveAfterReload(CompletableFuture<Void> reload, PackReloadConfig.Callbacks callbacks) {
		if (FastPack.standalonePresent()) {
			return reload;
		}

		List<PackReloadConfig.IdAndPath> packs;
		List<String> key;

		try {
			packs = callbacks.packsToLoad();
			key = cafeteria$key(packs);
		} catch (Throwable t) {
			// 모르면 바닐라대로.
			cafeteria$loaded = null;
			return reload;
		}

		cafeteria$loaded = key;

		if (FastPack.rejoin()) {
			String server = cafeteria$current;
			// 다시 읽기가 실패하면 이 작업은 끝나지 않으므로 적어 두지 않는다. 그 사이에 다른 팩으로 바뀌었으면 그것도 적어 두지 않는다.
			reload.thenRun(() -> {
				if (key.equals(cafeteria$loaded)) {
					cafeteria$saveApplied(server, packs);
				}
			});
		}

		return reload;
	}

	/** 올라간 서버 팩을 "마지막 서버 팩"으로 적어 둔다. 올라간 팩이 없거나 어느 서버의 팩인지 모르면 기록을 지운다. */
	@Unique
	private void cafeteria$saveApplied(String server, List<PackReloadConfig.IdAndPath> packs) {
		try {
			if (packs.isEmpty() || server == null) {
				FastPackState.clear();
				return;
			}

			List<FastPackState.Entry> entries = new ArrayList<>();

			for (PackReloadConfig.IdAndPath pack : packs) {
				entries.add(new FastPackState.Entry(pack.id(), pack.path()));
			}

			FastPackState.save(new FastPackState.Saved(server, entries));
			FastPackState.saveSeconds(PackLoading.lastSeconds());
			String seconds = String.format(Locale.ROOT, "%.1f", PackLoading.lastSeconds());
			FastPack.notice("서버 리소스팩을 적용했습니다 (" + seconds + "초)", Component.translatable("cafeteria.fastpack.notice.applied", seconds));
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
		cafeteria$reloadDeferred = false;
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
	 * 서버에 들어갈 때: 서버 리소스팩을 받지 않기로 해 둔 서버면 남겨 둔 팩을 바로 정리하고, 그 밖의 다른 서버면 정리를 미뤄 둔다 (reloadIfDeferred).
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
		this.minecraft.execute(() -> cafeteria$joinedServer(connection, server, declined));
	}

	/** declined: 서버 목록에서 이 서버의 "서버 리소스팩"을 사용 안 함으로 해 두었다. */
	@Unique
	private void cafeteria$joinedServer(Connection connection, String server, boolean declined) {
		cafeteria$leaving = false;
		cafeteria$current = server;

		if (!cafeteria$kept) {
			return;
		}

		boolean other = !Objects.equals(server, cafeteria$keptFor);

		if (declined) {
			// 바닐라는 이때 서버가 보내는 팩을 받지 않고 거절했다고만 알린다. 남겨 둔 팩을 그대로 두면 사용자가 끈 팩이 계속 보인다.
			FastPack.log("서버 리소스팩을 받지 않기로 해 둔 서버라서 남겨 둔 리소스팩을 정리합니다");

			if (other) {
				cafeteria$noticeOtherServer();
			}

			cafeteria$dropKept();
			return;
		}

		cafeteria$reloadDeferred = other;
		cafeteria$reloadGraceTicks = RELOAD_GRACE_TICKS;
		cafeteria$joining = connection;
	}

	/** 다른 서버에 들어와서 남겨 둔 팩을 정리한다고 알린다. 남겨 둔 서버를 잊기 전에 부른다. */
	@Unique
	private void cafeteria$noticeOtherServer() {
		FastPack.notice("다른 서버라서 남겨 둔 리소스팩을 정리했습니다 (" + cafeteria$keptFor + " → " + cafeteria$current + ")",
			Component.translatable("cafeteria.fastpack.notice.other_server", String.valueOf(cafeteria$keptFor), String.valueOf(cafeteria$current)));
	}

	/**
	 * 서버 리소스팩을 받겠느냐는 물음에 "아니요"(필수 팩이면 "연결 끊기")를 골랐다: 남겨 둔 팩도 내린다 (기록도 지워져 게임을 다시 켜도 돌아오지 않는다).
	 * 물음 화면의 버튼에서만 불리므로 게임 스레드다. 접속할 때의 거절은 바닐라가 이 메서드를 거치지 않으므로 위에서 따로 본다.
	 *
	 * <p>리소스는 여기서 다시 읽지 않고 틱의 끝으로 미룬다 (reloadIfDeferred). 필수 팩이면 바닐라가 이 메서드 바로 다음에 접속을 끊는데,
	 * 월드에 들어와 있을 때는 다음 틱이 그것을 처리하면서 게임 스레드에 밀려 있는 작업을 모두 버린다. 다시 읽기는 준비 단계마다 게임 스레드에 작업을 맡기므로,
	 * 그 가운데 하나라도 같이 버려지면 로딩 화면이 끝나지 않는다.
	 * 필수가 아닌 팩을 "아니요"로 거절해도 서버(플러그인)가 거절한 사람을 조금 뒤에 내보낼 수 있으므로, 월드에 들어와 있으면 잠깐(RELOAD_GRACE_TICKS) 더 기다린다.
	 */
	@Inject(method = "rejectServerPacks", at = @At("HEAD"), require = 0)
	private void cafeteria$onRejectPacks(CallbackInfo ci) {
		if (FastPack.standalonePresent() || !cafeteria$kept) {
			return;
		}

		FastPack.log("서버 리소스팩을 받지 않기로 해서 남겨 둔 리소스팩을 정리합니다");
		cafeteria$forgetKept();
		cafeteria$reloadDeferred = true;
		cafeteria$reloadGraceTicks = RELOAD_GRACE_TICKS;
	}

	/**
	 * 리소스팩이 든 싱글 월드(월드 폴더의 resourcepacks/resources.zip)에 들어갈 때: 남겨 둔 서버 팩을 잊는다. 리소스는 여기서 다시 읽지 않는다.
	 * 바닐라가 이어서 월드의 팩을 올리느라 다시 읽고(그 팩이 깨져 있어도 팩 없이 다시 읽는다), 남겨 둔 서버 팩은 그때 같이 내려간다.
	 * 여기서 따로 다시 읽기 시작하면 바닐라의 다시 읽기가 그 뒤로 밀리는데, 밀린 다시 읽기는 월드를 여는 동안에 시작되면 끝나지 못해서 게임이 멈춘다
	 * (월드를 여는 반복문은 게임 스레드에 맡겨진 작업을 돌리지 않는다). 틱의 끝으로 미루지도 않는다: 그것도 바닐라의 다시 읽기보다 먼저 시작될 수 있다.
	 */
	@Inject(method = "configureForLocalWorld", at = @At("HEAD"), require = 0)
	private void cafeteria$onLocalWorld(CallbackInfo ci) {
		if (FastPack.standalonePresent()) {
			return;
		}

		cafeteria$leaving = false;
		cafeteria$current = null;

		if (!cafeteria$kept) {
			return;
		}

		FastPack.log("리소스팩이 든 싱글 월드라서 남겨 둔 리소스팩을 정리합니다 (월드의 팩을 올릴 때 같이 내려갑니다)");
		cafeteria$forgetKept();
	}

	/**
	 * 싱글 월드에 들어가기 직전 (MinecraftMixin 이 부른다).
	 * 바닐라는 configureForLocalWorld 를 "월드 폴더에 리소스팩(resourcepacks/resources.zip)이 들어 있을 때"만 부르기 때문에, 그것만 믿으면 보통의 싱글 월드에서는 서버 팩이 그대로 남는다.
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
		cafeteria$forgetKept();
		return this.minecraft.reloadResourcePacks();
	}

	/**
	 * 남겨 둔 팩을 잊는다: 기록을 지우고 다음에 읽을 팩 목록에서 뺀다. 리소스는 다시 읽지 않으므로 다음 다시 읽기까지는 화면에 그 팩이 그대로 보인다.
	 * 게임 스레드에서만 부른다.
	 */
	@Unique
	private void cafeteria$forgetKept() {
		cafeteria$kept = false;
		cafeteria$keptFor = null;
		cafeteria$loaded = List.of();
		cafeteria$reloadDeferred = false;
		FastPackState.clear();
		this.packSource = configureSource(List.of());
	}

	/**
	 * 틱의 끝에서 불린다 (CafeteriaClient.tick). 미뤄 둔 리소스 다시 읽기가 있으면 시작한다.
	 * 틱의 끝이면 그 틱이 접속 끊김을 처리하면서 게임 스레드에 밀려 있던 작업을 버리는 일이 이미 끝났으므로, 여기서 시작한 다시 읽기는 그것에 휩쓸리지 않는다.
	 */
	@Override
	public void cafeteria$reloadIfDeferred() {
		if (FastPack.standalonePresent() || !cafeteria$reloadDeferred) {
			return;
		}

		if (cafeteria$kept && cafeteria$stillJoining()) {
			return;
		}

		// 다른 다시 읽기가 돌고 있으면 그것이 끝난 다음 틱에 한다. 지금 부르면 바닐라가 우리 것을 그 뒤로 밀어 두는데,
		// 밀린 다시 읽기는 아무 프레임에서나 시작돼서, 월드를 여는 도중이면 끝나지 못한다. 틱의 끝에서 직접 시작해야 평소의 게임 루프 안에서 돈다.
		if (this.minecraft.gui.overlay() != null) {
			return;
		}

		// 접속이 끊겼는데 아직 처리되지 않았으면 (이번 틱이 게임 진행을 건너뛴 경우) 처리될 때까지 기다린다. 그 처리가 밀려 있는 작업을 버린다.
		ClientPacketListener listener = this.minecraft.getConnection();

		if (listener != null && !listener.getConnection().isConnected()) {
			return;
		}

		// 월드에 들어와 있으면 잠깐 기다린다 (RELOAD_GRACE_TICKS). 거절한 사람을 서버(플러그인)가 곧바로 내보내면, 그 접속 끊김 처리가 갓 시작한 다시 읽기의 작업을 버릴 수 있다.
		// 그 사이에 접속이 끊기면 기다리지 않고 끊김 처리가 끝난 틱에 바로 시작한다. 월드에 들어가기 전(접속 설정 단계)의 끊김은 작업을 버리지 않으므로 기다리지 않는다.
		if (listener != null && this.minecraft.player != null && cafeteria$reloadGraceTicks > 0) {
			cafeteria$reloadGraceTicks--;
			return;
		}

		if (cafeteria$kept) {
			cafeteria$noticeOtherServer();
			cafeteria$forgetKept();
		}

		cafeteria$reloadDeferred = false;
		this.minecraft.reloadResourcePacks();
	}

	/**
	 * 팩을 남겨 둔 채 다른 서버에 들어왔을 때, 그 팩을 내리기에는 아직 이른지. 새 서버가 팩을 보내면 그것을 올릴 때 함께 정리되고(maybeSkip), 같은 파일이면 정리할 것도 없다.
	 * 들어가지 못했거나 벌써 나왔으면 내리지 않기로 한다: 앞 서버의 팩이 그대로 남는다.
	 */
	@Unique
	private boolean cafeteria$stillJoining() {
		// 바닐라는 연결이 맺어지자마자 들어간다고 알린다. 네트워크 스레드가 그 연결을 아직 적어 두지 못했으면(isConnecting) 끊긴 것이 아니다.
		if (!cafeteria$joining.isConnected() && !cafeteria$joining.isConnecting()) {
			cafeteria$reloadDeferred = false;
			return true;
		}

		// 월드에 들어오기 전이거나, 서버의 팩을 받겠느냐고 묻는 중이거나, 받는 중이다.
		return this.minecraft.player == null || this.minecraft.gui.screen() instanceof ConfirmScreen || !((ServerPackManagerAccessor) this.manager).cafeteria$packs().isEmpty();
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
