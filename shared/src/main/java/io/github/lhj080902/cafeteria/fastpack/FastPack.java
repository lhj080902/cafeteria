package io.github.lhj080902.cafeteria.fastpack;

import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.compat.Game;
import io.github.lhj080902.cafeteria.config.ConfigManager;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.net.URL;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 내장 FastPack 이 지금 동작해도 되는지(잠금, 모듈과 세부 스위치)와 알림, 남겨 둔 팩을 다루는 쪽과의 연결.
 * 서버 리소스팩을 다루는 바닐라 코드는 Fabric 진입점보다 먼저 돌기 시작하므로, 여기의 상태는 진입점에서 채우지 않고 물을 때 구한다.
 */
public final class FastPack {
	/**
	 * 독립 FastPack 모드가 함께 설치돼 있는지. 있으면 그쪽이 일하고 내장 쪽은 아무것도 하지 않는다 (잠금).
	 * 게임이 켜져 있는 동안 바뀌지 않으므로 이 클래스가 처음 쓰일 때 한 번만 구한다.
	 */
	private static final boolean STANDALONE_PRESENT = FabricLoader.getInstance().isModLoaded("fastpack");
	private static final int MAX_NOTICES = 20;
	private static final long NOTICE_LIFETIME_NANOS = 3L * 60L * 1_000_000_000L;
	/** 글 속의 주소 하나: 1번 묶음은 종류(http 등), 2번 묶음은 호스트. 계정 정보, 포트, 경로, 쿼리는 묶음 밖이다 (safeText). */
	private static final Pattern URL_IN_TEXT = Pattern.compile("([A-Za-z][A-Za-z0-9+.-]*)://(?:[^\\s/?#@]*@)?(\\[[^\\]\\s]*]|[^\\s/?#:]*)\\S*");

	/** 채팅으로 보여 줄 알림과 그것이 생긴 시각(System.nanoTime). */
	private record Notice(Component message, long createdAt) {
	}

	/** 아직 채팅에 내보내지 못한 알림. 리소스팩을 받는 스레드에서도 넣을 수 있어 이 큐를 잠그고 쓴다. */
	private static final Deque<Notice> NOTICES = new ArrayDeque<>();
	private static volatile PackKeeper keeper;
	/** 게임이 처음으로 다 켜진 것을 이미 알렸는지 (afterStartup). 게임 스레드에서만 읽고 쓴다. */
	private static boolean startupFinished;

	private FastPack() {
	}

	public static boolean standalonePresent() {
		return STANDALONE_PRESENT;
	}

	/** 내장 FastPack 이 일해도 되는지: 잠겨 있지 않고 모듈이 켜져 있다. */
	public static boolean active() {
		if (STANDALONE_PRESENT) {
			return false;
		}

		ConfigManager.ensureLoaded();
		return Modules.FASTPACK.isEnabled();
	}

	/** 서버에서 나가도 서버 리소스팩을 내리지 않고 남겨 둘지. */
	public static boolean rejoin() {
		return active() && Modules.FASTPACK.rejoin.get();
	}

	/** 마지막 서버 리소스팩을 기억해 두었다가 게임을 켤 때 미리 불러올지. */
	public static boolean restart() {
		return rejoin() && Modules.FASTPACK.restart.get();
	}

	/** 큰 서버 리소스팩을 여러 조각으로 나눠 받을지. */
	public static boolean parallel() {
		return active() && Modules.FASTPACK.parallel.get();
	}

	/** 서버 리소스팩을 맨 위에 고정하지 않고 내 팩과 순서를 바꿀 수 있게 할지. */
	public static boolean serverOrder() {
		return active() && Modules.FASTPACK.serverOrder.get();
	}

	public static void log(String message) {
		CafeteriaClient.LOGGER.info("[FastPack] {}", message);
	}

	/**
	 * 로그에 남길 팩 주소: 호스트만. 경로와 쿼리에는 플레이어마다 다른 서명이 들어 있을 수 있고, 로그는 도움을 구할 때 그대로 붙여 넣는 파일이다.
	 * 바닐라도 받기에 실패했을 때가 아니면 주소를 남기지 않는다.
	 */
	public static String host(URL url) {
		String host = url.getHost();
		return host == null || host.isEmpty() ? "?" : host;
	}

	/** 로그에 남길 오류 글: 오류의 종류와 내용. 내용에 들어 있는 주소는 호스트만 남긴다 (자바의 오류 글에는 받으려던 주소가 통째로 들어가곤 한다). */
	public static String safeText(Throwable error) {
		return URL_IN_TEXT.matcher(String.valueOf(error)).replaceAll("$2");
	}

	/**
	 * 로그를 남기고, "채팅 알림"이 켜져 있으면 나만 보이는 채팅으로도 알린다.
	 * 채팅은 월드에 들어가 있어야 보이므로 일단 모아 두고 flushNotices 가 내보낸다. 너무 많이 밀리면 오래된 것부터 버린다.
	 */
	public static void notice(String logMessage, Component chatMessage) {
		log(logMessage);

		if (!active() || !Modules.FASTPACK.chat.get()) {
			return;
		}

		synchronized (NOTICES) {
			NOTICES.addLast(new Notice(chatMessage, System.nanoTime()));

			while (NOTICES.size() > MAX_NOTICES) {
				NOTICES.removeFirst();
			}
		}
	}

	/** 모아 둔 알림을 채팅에 내보낸다. 월드에 들어가기 전에는 그대로 두고, 생긴 지 3분이 지난 것은 내보내지 않고 버린다. */
	public static void flushNotices(Minecraft minecraft) {
		if (minecraft.player == null) {
			return;
		}

		List<Notice> pending;

		synchronized (NOTICES) {
			if (NOTICES.isEmpty()) {
				return;
			}

			pending = new ArrayList<>(NOTICES);
			NOTICES.clear();
		}

		long now = System.nanoTime();

		for (Notice notice : pending) {
			if (now - notice.createdAt() <= NOTICE_LIFETIME_NANOS) {
				Game.chatMessage(Component.literal("[FastPack] ").withStyle(ChatFormatting.AQUA)
					.append(notice.message().copy().withStyle(ChatFormatting.GRAY)));
			}
		}
	}

	/**
	 * 틱마다 부른다. 게임이 처음으로 다 켜졌을 때(첫 리소스 읽기가 끝나 로딩 화면이 걷힌 첫 틱) 한 번, 미리 불러오기 표지를 지운다.
	 * 지난번 서버 팩을 미리 불러온 채로 게임이 끝까지 켜졌다는 뜻이다 (FastPackState). 잠겨 있으면 아무것도 하지 않는다.
	 */
	public static void afterStartup() {
		if (STANDALONE_PRESENT || startupFinished || Game.hasOverlay()) {
			return;
		}

		startupFinished = true;
		FastPackState.startupFinished();
	}

	/** 남겨 둔 팩을 다루는 쪽. 잠겨 있거나 아직 연결되지 않았으면 null. */
	public static PackKeeper keeper() {
		return keeper;
	}

	public static void setKeeper(PackKeeper keeper) {
		FastPack.keeper = keeper;
	}

	/** 남겨 둔 서버 팩이 있으면 그 서버 주소, 없으면 null. */
	public static String keptServer() {
		PackKeeper keeper = FastPack.keeper;
		return keeper == null ? null : keeper.cafeteria$keptServer();
	}

	/** 남겨 둔 팩을 지금 내린다. 정리했으면 true. 게임 스레드에서만 부른다. */
	public static boolean dropKeptNow() {
		PackKeeper keeper = FastPack.keeper;
		return keeper != null && keeper.cafeteria$dropKeptNow();
	}

	/** 틱마다 그 끝에서 부른다. 미뤄 둔 리소스 다시 읽기가 있으면 시작한다. 잠겨 있으면 연결된 쪽이 없어서 아무것도 하지 않는다. */
	public static void reloadIfDeferred() {
		PackKeeper keeper = FastPack.keeper;

		if (keeper != null) {
			keeper.cafeteria$reloadIfDeferred();
		}
	}

	/**
	 * 지금 읽혀 있는 팩과 선택된 팩이 순서까지 같은지.
	 * 26.x 는 팩 하나를 리소스 여러 겹으로 열 수 있어서 (바닐라 팩은 id 가 같은 겹 둘), 읽혀 있는 목록에서 같은 id 가 이어지면 한 팩으로 센다.
	 * 1.20.1 과 1.21.4 의 바닐라는 고른 팩 하나를 한 겹으로 열고 같은 팩을 두 번 고르지 않아서 이어지는 같은 id 가 없다 (그대로 견주는 것과 답이 같다).
	 */
	public static boolean samePacks(List<String> loaded, List<String> selected) {
		List<String> packs = new ArrayList<>();

		for (String id : loaded) {
			if (packs.isEmpty() || !packs.get(packs.size() - 1).equals(id)) {
				packs.add(id);
			}
		}

		return packs.equals(selected);
	}
}
