package io.github.lhj080902.cafeteria.fastpack;

import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.config.ConfigManager;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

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
				minecraft.gui.getChat().addMessage(Component.literal("[FastPack] ").withStyle(ChatFormatting.AQUA)
					.append(notice.message().copy().withStyle(ChatFormatting.GRAY)));
			}
		}
	}

	/**
	 * 틱마다 부른다. 게임이 처음으로 다 켜졌을 때(첫 리소스 읽기가 끝나 로딩 화면이 걷힌 첫 틱) 한 번, 미리 불러오기 표지를 지운다.
	 * 지난번 서버 팩을 미리 불러온 채로 게임이 끝까지 켜졌다는 뜻이다 (FastPackState). 잠겨 있으면 아무것도 하지 않는다.
	 */
	public static void afterStartup(Minecraft minecraft) {
		if (STANDALONE_PRESENT || startupFinished || minecraft.getOverlay() != null) {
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

	/** 지금 읽혀 있는 팩과 선택된 팩이 순서까지 같은지. */
	public static boolean samePacks(List<String> loaded, List<String> selected) {
		return loaded.equals(selected);
	}
}
