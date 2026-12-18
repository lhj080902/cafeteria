package io.github.lhj080902.cafeteria.mixin;

import com.google.common.hash.Hashing;
import io.github.lhj080902.cafeteria.fastpack.FastPack;
import io.github.lhj080902.cafeteria.fastpack.FastPackServer;
import io.github.lhj080902.cafeteria.fastpack.FastPackState;
import io.github.lhj080902.cafeteria.fastpack.PackKeeper;
import io.github.lhj080902.cafeteria.fastpack.ServerJoinKeeper;
import io.github.lhj080902.cafeteria.pack.PackLoading;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.resources.DownloadedPackSource;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.File;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.locks.ReentrantLock;

/**
 * FastPack: 재접속할 때(그리고 게임을 다시 켠 뒤에도) 같은 서버 리소스팩을 다시 적용하지 않는다.
 *
 * <p>바닐라는 서버에서 나가면 팩을 내리느라 한 번, 다시 들어가면 같은 팩인데도 새로 올리느라 또 한 번 리소스를 전부 다시 읽는다 (큰 팩은 수십 초에서 1분 넘게).
 * 1.20.1 의 서버 팩 자리는 하나(serverPack)이고, 팩을 올리는 것은 setServerPack, 내리는 것은 clearServerPack 이 한다. 그래서:
 * <ul>
 *   <li>서버에서 나가며 팩을 내리는 일(월드를 닫을 때의 clearServerPack, MinecraftMixin 이 cafeteria$leaveServer 로 묻는다): 하지 않고 팩을 그대로 둔다 ("남겨 둔 팩").</li>
 *   <li>들어와서 이미 올라가 있는 것과 같은 파일을 올리는 일: 건너뛴다. 다른 서버여도 마찬가지다.</li>
 *   <li>다른 팩, 싱글 월드: 바닐라처럼 다시 적용한다 (남겨 둔 팩은 정리).</li>
 *   <li>다른 서버: 그 서버가 보낸 팩을 올릴 때 남겨 둔 팩도 함께 정리한다. 팩을 보내지 않는 서버면 월드에 들어온 뒤에 정리한다.
 *       들어가는 동안 미리 내리면 다시 읽기가 두 번(내리기, 올리기)이 된다.</li>
 *   <li>서버 리소스팩을 받지 않기로 한 서버(서버 목록의 "사용 안 함", 받겠느냐는 물음에 "아니요"): 남겨 둔 팩을 정리한다.</li>
 *   <li>받는 도중에 서버에서 나가서, 나간 뒤에야(다른 서버나 메뉴에서) 다 받아진 팩: 바닐라처럼 올리기는 하지만 기록하거나 남겨 두지 않는다. 다음에 나갈 때 바닐라대로 내려간다.</li>
 *   <li>게임을 다시 켤 때: 마지막으로 적용했던 서버 팩을 서버 팩 자리에 넣어 두어 처음 리소스 읽기에 같이 들어가게 한다.</li>
 * </ul>
 * 건너뛸 때도 바닐라가 적용을 끝냈을 때처럼 끝난 작업을 돌려주므로, 서버에 보내는 "적용 성공" 응답은 정상으로 처리된다.
 * 서버에 들어가고 나가는 것과 팩을 거절하는 것은 이 클래스가 스스로 알지 못해서, 그 일이 일어나는 바닐라 코드의 믹스인(ClientPacketListenerMixin, MinecraftMixin)이 알린다.
 *
 * <p>잠김과 꺼짐은 다르다. 독립 FastPack 모드가 함께 있으면(잠김) 여기의 모든 메서드가 첫 줄에서 돌아가 아무것도 하지 않는다.
 * 모듈이나 "서버 재접속 때 유지"가 꺼져 있으면 팩을 내리고 올리는 일은 바닐라에 맡기되, 지금 무엇이 올라가 있고 어느 서버에 있는지는 계속 따라간다.
 * 그래야 다시 켰을 때 팩이 내려가 있는데도 "같은 팩"이라고 건너뛰지 않는다.
 *
 * <p>여기의 메서드는 여러 스레드에서 불린다: 서버가 보낸 팩은 접속 스레드나 받는 스레드에서 올라가고, 서버에 들어가는 것도 접속 스레드에서 알린다.
 * 그래서 상태 필드는 volatile 이고, 리소스 다시 읽기는 게임 스레드에서만 시작한다.
 *
 * <p>이 클래스에 더하는 필드와 메서드 이름은 모두 cafeteria$ 로 시작한다. 독립 FastPack 모드도 같은 클래스에 같은 일을 하는 것들을 더하므로, 이름이 겹치면 하나로 합쳐져 한쪽이 버려진다.
 */
@Mixin(DownloadedPackSource.class)
public abstract class DownloadedPackSourceMixin implements PackKeeper, ServerJoinKeeper {
	@Shadow
	@Final
	private static Component SERVER_NAME;
	@Shadow
	@Final
	private ReentrantLock downloadLock;
	@Shadow
	private CompletableFuture<?> currentDownload;
	@Shadow
	private Pack serverPack;

	/**
	 * 월드에 들어와 있는 채로 다시 읽기를 미루는 틱 수 (2초).
	 * 서버 팩을 거절했을 때는 거절한 사람을 내보내는 서버의 접속 끊김이, 다른 서버에 들어왔을 때는 그 서버가 월드에 들어온 사람에게 보내는 팩이 그 안에 온다.
	 */
	@Unique
	private static final int RELOAD_GRACE_TICKS = 40;

	/** 지금 서버 팩 자리에 올라가 있는 서버 팩 파일 (cafeteria$key). null 이면 없거나 모른다 (바닐라에 맡긴다). */
	@Unique
	private volatile String cafeteria$loaded;
	/** 나갈 때 내리지 않고 남겨 둔 팩이 있는지. */
	@Unique
	private volatile boolean cafeteria$kept;
	/** 팩을 남겨 둔 서버 주소. */
	@Unique
	private volatile String cafeteria$keptFor;
	/** 지금 접속한 서버 주소. */
	@Unique
	private volatile String cafeteria$current;
	/**
	 * 지금 접속에서 받기 시작한 서버 팩의 파일 이름 (바닐라처럼 팩 주소의 SHA-1). 접속이 바뀌면(들어가기, 나가기, 싱글 월드) 비운다.
	 * 다 받아진 팩의 파일 이름이 이것과 다르면 앞 접속에서 받기 시작한 팩이다 (바닐라는 나갈 때 받기를 멈추지 않는다).
	 */
	@Unique
	private volatile String cafeteria$requested;
	/**
	 * 남겨 둔 팩을 내리는 리소스 다시 읽기를 아직 시작하지 않았다 (틱의 끝에서 시작한다: reloadIfDeferred).
	 * 팩을 거절했을 때는 이미 잊은 뒤(kept 거짓)고, 다른 서버에 들어갈 때는 어떤 팩이 올지 아직 몰라서 그대로 남겨 둔 채(kept 참)다.
	 */
	@Unique
	private volatile boolean cafeteria$reloadDeferred;
	/** 월드에 들어와 있을 때, 미뤄 둔 다시 읽기를 시작하기 전에 더 기다릴 틱 수 (cafeteria$reloadIfDeferred). */
	@Unique
	private volatile int cafeteria$reloadGraceTicks;
	/** 팩을 남겨 둔 채 들어가는 다른 서버와의 연결. */
	@Unique
	private volatile Connection cafeteria$joining;

	/** 같은 파일인지 가려내는 값: 경로, 크기, 고친 시각. 지워졌다가 다시 받은 파일은 다른 파일로 본다. */
	@Unique
	private static String cafeteria$key(File file) {
		return file.getAbsoluteFile().toPath().normalize() + "|" + file.length() + "|" + file.lastModified();
	}

	/** 받은 서버 팩을 저장하는 파일의 이름. 바닐라 downloadAndSelectResourcePack 과 같은 식(팩 주소의 SHA-1)이다. */
	@Unique
	@SuppressWarnings("deprecation")
	private static String cafeteria$fileName(URL url) {
		return Hashing.sha1().hashString(url.toString(), StandardCharsets.UTF_8).toString();
	}

	/**
	 * 서버 팩을 받기 시작한다: 서버가 보낸 팩(접속 스레드. 물음에 "예"를 눌렀으면 게임 스레드)이나, 렐름이 접속하기 전에 받게 하는 팩.
	 * 지금 접속이 받기 시작한 팩으로 적어 둔다 (cafeteria$afterSetServerPack 이 본다).
	 */
	@Inject(method = "downloadAndSelectResourcePack", at = @At("HEAD"), require = 0)
	private void cafeteria$onDownloadStart(URL url, String hash, boolean required, CallbackInfoReturnable<CompletableFuture<?>> cir) {
		if (FastPack.standalonePresent()) {
			return;
		}

		cafeteria$requested = cafeteria$fileName(url);
	}

	/**
	 * 게임을 켤 때: 마지막으로 적용했던 서버 팩을 서버 팩 자리에 넣어 둔다. 바닐라가 곧이어 하는 처음 리소스 읽기에 같이 들어간다.
	 * 이 객체는 Fabric 진입점보다 먼저(게임 설정도 아직 없을 때) 만들어지므로, 여기서는 진입점이 만든 상태에 기대지 않는다. 설정은 FastPack 이 물을 때 직접 읽는다.
	 */
	@Inject(method = "<init>", at = @At("TAIL"), require = 0)
	private void cafeteria$restoreOnStart(File serverPackDir, CallbackInfo ci) {
		if (FastPack.standalonePresent()) {
			return;
		}

		FastPack.setKeeper(this);

		try {
			FastPackState.Saved saved = FastPackState.load();

			if (saved == null) {
				return;
			}

			// 1.20.1 의 서버 팩 자리는 하나다. 이 판이 쓰는 기록은 팩이 하나뿐이고, 그렇지 않은 기록(손으로 고친 것 등)은 쓰지 않는다.
			if (saved.packs().size() != 1) {
				FastPack.log("마지막 서버 팩 기록에 팩이 " + saved.packs().size() + "개 있어 미리 불러오지 않습니다 (1.20.1 의 서버 팩은 하나입니다)");
				return;
			}

			File file = saved.packs().get(0).path().toFile();

			// 파일이 지워졌으면 하지 않는다.
			if (!file.isFile()) {
				return;
			}

			// 바닐라가 서버 팩을 올릴 때(setServerPack)와 똑같이 만든다.
			Pack.ResourcesSupplier resources = id -> new FilePackResources(id, file, false);
			Pack.Info info = Pack.readPackInfo("server", resources);

			if (info == null) {
				return;
			}

			this.serverPack = Pack.create("server", SERVER_NAME, true, resources, info, PackType.CLIENT_RESOURCES, Pack.Position.TOP, true, PackSource.SERVER);
			cafeteria$loaded = cafeteria$key(file);
			cafeteria$kept = true;
			cafeteria$keptFor = saved.server();
			FastPack.log("게임을 켜면서 지난번 서버 리소스팩을 미리 불러옵니다 (" + saved.server() + ")");
		} catch (Throwable t) {
			FastPack.log("지난번 서버 팩을 미리 불러오지 못했습니다: " + t);
		}
	}

	/** 서버가 보낸 팩이 이미 올라가 있는 것과 같은 파일이면 다시 올리지 않고, 바닐라가 적용을 끝냈을 때처럼 끝난 작업을 돌려준다. */
	@Inject(method = "setServerPack", at = @At("HEAD"), cancellable = true, require = 0)
	private void cafeteria$skipSamePack(File file, PackSource source, CallbackInfoReturnable<CompletableFuture<Void>> cir) {
		if (FastPack.standalonePresent() || source != PackSource.SERVER || !FastPack.rejoin()) {
			return;
		}

		if (this.serverPack != null && cafeteria$key(file).equals(cafeteria$loaded)) {
			cafeteria$kept = false;
			cafeteria$reloadDeferred = false;
			FastPack.notice("같은 리소스팩이 이미 적용돼 있어 다시 적용하지 않았습니다", Component.translatable("cafeteria.fastpack.notice.same_pack"));
			cir.setReturnValue(CompletableFuture.completedFuture(null));
		}
	}

	/**
	 * 바닐라가 서버 팩 자리에 새 팩을 넣고 리소스 다시 읽기를 걸었다 (팩 정보를 읽지 못했으면 아무것도 바꾸지 않고 실패한 작업을 돌려준다).
	 * 남겨 둔 팩은 이것으로 내려가므로 따로 다시 읽지 않는다. 서버 팩이면 다시 읽기가 끝난 뒤 다음에 게임을 켤 때 미리 불러오도록 적어 둔다.
	 */
	@Inject(method = "setServerPack", at = @At("RETURN"), require = 0)
	private void cafeteria$afterSetServerPack(File file, PackSource source, CallbackInfoReturnable<CompletableFuture<Void>> cir) {
		if (FastPack.standalonePresent() || cir.getReturnValue().isCompletedExceptionally()) {
			return;
		}

		cafeteria$reloadDeferred = false;

		// 리소스팩이 든 싱글 월드(월드 폴더의 resources.zip). 어느 서버의 것도 아니므로 기억하지 않는다.
		// 남겨 둔 서버 팩은 이 팩에 밀려 내려가므로 잊기만 한다. 여기서 따로 다시 읽으면 바닐라의 다시 읽기가 그 뒤로 밀리고,
		// 밀린 다시 읽기는 월드를 여는 동안에 시작되면 끝나지 못해서 게임이 멈춘다 (월드를 여는 반복문은 게임 스레드에 맡겨진 작업을 돌리지 않는다).
		if (source != PackSource.SERVER) {
			cafeteria$loaded = null;

			if (cafeteria$kept) {
				FastPack.log("리소스팩이 든 싱글 월드라서 남겨 둔 리소스팩을 정리합니다 (월드의 팩을 올릴 때 같이 내려갑니다)");
				cafeteria$kept = false;
				cafeteria$keptFor = null;
				FastPackState.clear();
			}

			return;
		}

		// 지금 접속이 받기 시작한 팩이 아니다: 받는 도중에 서버에서 나가서, 나간 뒤에야(다른 서버나 메뉴에서) 다 받아졌다.
		// 바닐라처럼 올라가는 것은 그대로 두되, 지금 있는 서버의 팩으로 기록하거나 남겨 두지 않는다. 다음에 나갈 때 바닐라대로 내려간다 (cafeteria$leaveServer).
		if (!file.getName().equals(cafeteria$requested)) {
			cafeteria$loaded = null;
			cafeteria$kept = false;
			cafeteria$keptFor = null;
			FastPack.log("서버에서 나간 뒤에 다 받아진 서버 리소스팩이 올라갔습니다. 어느 서버의 것인지 몰라 기록하거나 남겨 두지 않습니다");
			return;
		}

		if (cafeteria$kept && !Objects.equals(cafeteria$current, cafeteria$keptFor)) {
			cafeteria$noticeOtherServer();
		}

		String key = cafeteria$key(file);
		cafeteria$loaded = key;
		cafeteria$kept = false;
		cafeteria$keptFor = null;

		if (FastPack.rejoin()) {
			// 다시 읽기가 실패하면 이 작업은 끝나지 않으므로 적어 두지 않는다. 그 사이에 다른 팩으로 바뀌었으면 그것도 적어 두지 않는다.
			cir.getReturnValue().thenRun(() -> {
				if (key.equals(cafeteria$loaded)) {
					cafeteria$saveApplied(file);
				}
			});
		}
	}

	/** 올라간 서버 팩을 "마지막 서버 팩"으로 적어 둔다. 어느 서버의 팩인지 모르면 기록을 지운다. */
	@Unique
	private void cafeteria$saveApplied(File file) {
		try {
			String server = cafeteria$current;

			if (server == null) {
				FastPackState.clear();
				return;
			}

			// 기록 형식은 팩마다 id 를 적게 돼 있다. 1.20.1 의 서버 팩에는 id 가 없어서 파일 이름(팩 주소의 SHA-1)으로 늘 같은 값을 만든다. 미리 불러올 때는 쓰지 않는다.
			UUID id = UUID.nameUUIDFromBytes(file.getName().getBytes(StandardCharsets.UTF_8));
			FastPackState.save(new FastPackState.Saved(server, List.of(new FastPackState.Entry(id, file.toPath()))));
			FastPackState.saveSeconds(PackLoading.lastSeconds());
			String seconds = String.format(Locale.ROOT, "%.1f", PackLoading.lastSeconds());
			FastPack.notice("서버 리소스팩을 적용했습니다 (" + seconds + "초)", Component.translatable("cafeteria.fastpack.notice.applied", seconds));
		} catch (Throwable t) {
			FastPack.log("마지막 서버 팩을 저장하지 못했습니다: " + t);
		}
	}

	/**
	 * 바닐라가 서버 팩 자리를 비운다: 팩을 올리지 못했을 때, 렐름에 접속할 때, 월드 열기를 그만둘 때, 그리고 남겨 두지 않는 나가기.
	 * 남겨 둔 팩도 이것으로 내려가므로 잊는다 (기록도 지운다).
	 */
	@Inject(method = "clearServerPack", at = @At("HEAD"), require = 0)
	private void cafeteria$onClear(CallbackInfoReturnable<CompletableFuture<Void>> cir) {
		if (FastPack.standalonePresent()) {
			return;
		}

		// 다른 서버에 들어와서 미뤄 둔 정리는 이것으로 끝난다 (팩이 올라가 있으므로 바닐라가 곧이어 다시 읽는다).
		// 거절해서 이미 뺀 팩이면 바닐라는 다시 읽지 않으므로 미뤄 둔 것을 그대로 둔다.
		if (cafeteria$kept) {
			cafeteria$reloadDeferred = false;
		}

		cafeteria$loaded = null;
		cafeteria$kept = false;
		cafeteria$keptFor = null;

		if (FastPack.rejoin()) {
			FastPackState.clear();
		}
	}

	/**
	 * 월드를 닫으며 바닐라가 서버 팩을 내리기 직전 (MinecraftMixin 이 부른다). 서버에서 나가는 것이면 팩을 내리지 않고 남겨 둔다.
	 * 접속한 서버가 없으면(싱글 월드, 그 월드에 든 팩) 남기지 않는다. 어느 서버의 팩인지 모르는 채로 남으면 다음 접속에서 엉뚱하게 정리된다.
	 */
	@Override
	public CompletableFuture<Void> cafeteria$leaveServer() {
		if (FastPack.standalonePresent()) {
			return null;
		}

		// 접속이 끝났다. 받고 있던 팩이 이 뒤에 다 받아지면 앞 접속의 것이다.
		cafeteria$requested = null;

		if (!FastPack.rejoin() || cafeteria$current == null || cafeteria$loaded == null || this.serverPack == null) {
			return null;
		}

		// 받고 있던 팩은 바닐라처럼 그만 받는다. 서버 팩 자리는 그대로 둔다.
		this.downloadLock.lock();

		try {
			if (this.currentDownload != null) {
				this.currentDownload.cancel(true);
			}

			this.currentDownload = null;
		} finally {
			this.downloadLock.unlock();
		}

		// 다른 서버에 들어왔다가 그 서버의 팩이 올라가기 전에 나가면 앞 서버의 팩이 그대로 남아 있다. 어느 서버의 것인지도 그대로 둔다.
		if (cafeteria$kept) {
			cafeteria$reloadDeferred = false;
		} else {
			cafeteria$kept = true;
			cafeteria$keptFor = cafeteria$current;
		}

		FastPack.log("서버에서 나가도 리소스팩을 남겨 둡니다 (같은 서버에 다시 들어가면 바로 적용)");
		return CompletableFuture.completedFuture(null);
	}

	/**
	 * 서버에 들어갈 때 (ClientPacketListenerMixin 이 부른다): 서버 리소스팩을 받지 않기로 해 둔 서버면 남겨 둔 팩을 바로 정리하고,
	 * 그 밖의 다른 서버면 정리를 미뤄 둔다 (reloadIfDeferred).
	 *
	 * <p>바닐라는 이것을 게임 스레드가 아니라 접속 스레드에서 부른다. 서버가 보낸 팩도 같은 접속 스레드에서 이 다음에 올리므로, 상태는 여기서 바로 정리한다
	 * (게임 스레드로 넘기면 팩이 먼저 올라가 순서가 바뀔 수 있다). 리소스 다시 읽기는 게임 스레드의 틱 끝으로 미룬다 (reloadIfDeferred).
	 */
	@Override
	public void cafeteria$joinServer(Connection connection, boolean declined) {
		if (FastPack.standalonePresent()) {
			return;
		}

		String server = FastPackServer.current(connection);
		cafeteria$current = server;
		// 새 접속이다. 앞 접속에서 받기 시작한 팩은 이 접속의 것이 아니다.
		cafeteria$requested = null;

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

			cafeteria$forgetKept();
			cafeteria$deferReload(0);
		} else if (other) {
			cafeteria$joining = connection;
			cafeteria$deferReload(RELOAD_GRACE_TICKS);
		}
	}

	/** 다른 서버에 들어와서 남겨 둔 팩을 정리한다고 알린다. 남겨 둔 서버를 잊기 전에 부른다. */
	@Unique
	private void cafeteria$noticeOtherServer() {
		FastPack.notice("다른 서버라서 남겨 둔 리소스팩을 정리했습니다 (" + cafeteria$keptFor + " → " + cafeteria$current + ")",
			Component.translatable("cafeteria.fastpack.notice.other_server", String.valueOf(cafeteria$keptFor), String.valueOf(cafeteria$current)));
	}

	/**
	 * 서버 리소스팩을 받지 않겠다고 서버에 알리기 직전 (ClientPacketListenerMixin 이 부른다): 남겨 둔 팩도 내린다 (기록도 지워져 게임을 다시 켜도 돌아오지 않는다).
	 * 받겠느냐는 물음에 "아니요"(필수 팩이면 "연결 끊기")를 골랐을 때는 게임 스레드에서, 사용 안 함으로 해 둔 서버가 팩을 보냈을 때는 접속 스레드에서 불린다.
	 *
	 * <p>리소스는 여기서 다시 읽지 않고 틱의 끝으로 미룬다 (reloadIfDeferred). 필수 팩이면 바닐라가 이 다음에 접속을 끊는데,
	 * 월드에 들어와 있을 때는 다음 틱이 그것을 처리하면서 게임 스레드에 밀려 있는 작업을 모두 버린다. 다시 읽기는 준비 단계마다 게임 스레드에 작업을 맡기므로,
	 * 그 가운데 하나라도 같이 버려지면 로딩 화면이 끝나지 않는다.
	 * 필수가 아닌 팩을 "아니요"로 거절해도 서버(플러그인)가 거절한 사람을 조금 뒤에 내보낼 수 있으므로, 월드에 들어와 있으면 잠깐(RELOAD_GRACE_TICKS) 더 기다린다.
	 * 1.20.1 의 서버 팩은 언제나 월드에 들어온 뒤에 오므로 물음도 언제나 월드 안에서 뜬다.
	 */
	@Override
	public void cafeteria$declinePacks() {
		if (FastPack.standalonePresent() || !cafeteria$kept) {
			return;
		}

		FastPack.log("서버 리소스팩을 받지 않기로 해서 남겨 둔 리소스팩을 정리합니다");
		cafeteria$forgetKept();
		cafeteria$deferReload(RELOAD_GRACE_TICKS);
	}

	/**
	 * 리소스 적용이 실패해서 바닐라가 고른 팩을 비우고 다시 읽기 직전 (MinecraftMixin 이 부른다). 무엇이 올라가 있는지 모르게 되므로, 다음에는 바닐라대로 한다.
	 * 남겨 둔 팩과 게임을 켤 때 미리 불러온 팩도 서버 팩이라 바닐라는 복구할 때 그대로 둔다. 그 팩이 실패의 원인이면 복구도 또 실패하므로
	 * (특히 게임을 켜는 도중에) 여기서 뺀다.
	 */
	@Override
	public void cafeteria$onRecovery() {
		if (FastPack.standalonePresent()) {
			return;
		}

		if (cafeteria$kept) {
			FastPack.log("리소스 적용이 실패해서 남겨 둔 서버 팩을 뺍니다");
			this.serverPack = null;
			cafeteria$reloadDeferred = false;
		}

		cafeteria$loaded = null;
		cafeteria$kept = false;
		cafeteria$keptFor = null;
		FastPackState.clear();
	}

	/**
	 * 싱글 월드에 들어가기 직전 (MinecraftMixin 이 부른다).
	 * 월드에 든 팩(resources.zip)이 있으면 바닐라가 그것을 먼저 올리면서 남겨 둔 서버 팩을 밀어내므로, 그때는 여기 오기 전에 이미 정리돼 있다 (cafeteria$afterSetServerPack).
	 */
	@Override
	public CompletableFuture<Void> cafeteria$enterLocalWorld() {
		if (FastPack.standalonePresent()) {
			return null;
		}

		cafeteria$current = null;
		cafeteria$requested = null;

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
		return Minecraft.getInstance().reloadResourcePacks();
	}

	/**
	 * 남겨 둔 팩을 잊는다: 기록을 지우고 서버 팩 자리에서 뺀다. 리소스는 다시 읽지 않으므로 다음 다시 읽기까지는 화면에 그 팩이 그대로 보인다.
	 */
	@Unique
	private void cafeteria$forgetKept() {
		cafeteria$kept = false;
		cafeteria$keptFor = null;
		cafeteria$loaded = null;
		cafeteria$reloadDeferred = false;
		FastPackState.clear();
		this.serverPack = null;
	}

	/** 리소스 다시 읽기를 틱의 끝으로 미룬다. graceTicks: 월드에 들어와 있으면 그만큼 더 기다린다. */
	@Unique
	private void cafeteria$deferReload(int graceTicks) {
		cafeteria$reloadGraceTicks = graceTicks;
		cafeteria$reloadDeferred = true;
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

		Minecraft minecraft = Minecraft.getInstance();

		if (cafeteria$kept && cafeteria$stillJoining(minecraft)) {
			return;
		}

		// 다른 다시 읽기가 돌고 있으면 그것이 끝난 다음 틱에 한다. 지금 부르면 바닐라가 우리 것을 그 뒤로 밀어 두는데,
		// 밀린 다시 읽기는 아무 프레임에서나 시작돼서, 월드를 여는 도중이면 끝나지 못한다. 틱의 끝에서 직접 시작해야 평소의 게임 루프 안에서 돈다.
		if (minecraft.getOverlay() != null) {
			return;
		}

		// 접속이 끊겼는데 아직 처리되지 않았으면 (이번 틱이 게임 진행을 건너뛴 경우) 처리될 때까지 기다린다. 그 처리가 밀려 있는 작업을 버린다.
		ClientPacketListener listener = minecraft.getConnection();

		if (listener != null && !listener.getConnection().isConnected()) {
			return;
		}

		// 월드에 들어와 있으면 잠깐 기다린다 (RELOAD_GRACE_TICKS). 거절한 사람을 서버(플러그인)가 곧바로 내보내면, 그 접속 끊김 처리가 갓 시작한 다시 읽기의 작업을 버릴 수 있다.
		// 그 사이에 접속이 끊기면 기다리지 않고 끊김 처리가 끝난 틱에 바로 시작한다. 월드에 들어가기 전의 끊김은 작업을 버리지 않으므로 기다리지 않는다.
		if (listener != null && minecraft.player != null && cafeteria$reloadGraceTicks > 0) {
			cafeteria$reloadGraceTicks--;
			return;
		}

		if (cafeteria$kept) {
			// 바닐라는 이 잠금을 쥐고 새 서버의 팩을 서버 팩 자리에 넣는다 (접속 스레드). 쥐지 않고 비우면 바로 그때 들어온 팩을 지울 수 있다.
			// 누가 쥐고 있으면 기다리지 않고 다음 틱에 다시 본다. 바닐라는 쥔 채로 게임 스레드를 기다리기도 한다.
			if (!this.downloadLock.tryLock()) {
				return;
			}

			try {
				if (cafeteria$requested != null) {
					return;
				}

				cafeteria$noticeOtherServer();
				cafeteria$forgetKept();
			} finally {
				this.downloadLock.unlock();
			}
		}

		cafeteria$reloadDeferred = false;
		minecraft.reloadResourcePacks();
	}

	/**
	 * 팩을 남겨 둔 채 다른 서버에 들어왔을 때, 그 팩을 내리기에는 아직 이른지. 새 서버가 팩을 보내면 그것을 올릴 때 함께 정리되고(setServerPack), 같은 파일이면 정리할 것도 없다.
	 * 들어가지 못했거나 벌써 나왔으면 내리지 않기로 한다: 앞 서버의 팩이 그대로 남는다.
	 */
	@Unique
	private boolean cafeteria$stillJoining(Minecraft minecraft) {
		if (!cafeteria$joining.isConnected()) {
			cafeteria$reloadDeferred = false;
			return true;
		}

		// 월드에 들어오기 전이거나, 서버의 팩을 받겠느냐고 묻는 중이거나, 서버가 보낸 팩을 받는 중이다
		// (requested 는 이 접속에서 팩을 받기 시작했다는 뜻이다. 그 팩이 올라가거나 실패하면 남겨 둔 팩도 없어져서 여기 오지 않는다).
		return minecraft.player == null || minecraft.screen instanceof ConfirmScreen || cafeteria$requested != null;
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
