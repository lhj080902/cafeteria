package io.github.lhj080902.cafeteria.pack;

import io.github.lhj080902.cafeteria.CafeteriaClient;

import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 리소스팩을 빨리 읽는 길의 스위치와, 다시 읽기 한 번에 걸린 시간과 한 일의 횟수.
 *
 * <p>빠른 길은 바닐라와 같은 결과를 내고 훑는 양만 줄인다. FastPack 모듈과는 따로라서, 모듈을 끄거나 독립 FastPack 모드가 있어도 쓴다.
 * 빠른 길 때문인지 가려낼 때는 {@code -Dcafeteria.vanillaPackLoading=true} 로 켜면 바닐라대로 읽는다.
 */
public final class PackLoading {
	private static volatile boolean vanilla = Boolean.getBoolean("cafeteria.vanillaPackLoading");
	private static final AtomicInteger ZIP_INDEXES = new AtomicInteger();
	private static final AtomicInteger ZIP_SCANS = new AtomicInteger();
	private static final AtomicInteger FONTS = new AtomicInteger();
	private static volatile long startedAt;
	private static volatile int serverPacks;
	private static volatile double lastSeconds = Double.NaN;

	private PackLoading() {
	}

	/** 빠른 길을 쓸지. */
	public static boolean fast() {
		return !vanilla;
	}

	/** 바닐라대로 읽게 한다 (두 길을 견주는 검사용). */
	public static void setVanilla(boolean vanilla) {
		PackLoading.vanilla = vanilla;
	}

	static void countZipIndex() {
		ZIP_INDEXES.incrementAndGet();
	}

	/** zip 전체를 바닐라대로 한 번 훑었다. */
	public static void countZipScan() {
		ZIP_SCANS.incrementAndGet();
	}

	static void countFont() {
		FONTS.incrementAndGet();
	}

	/** 색인을 만든 횟수. 이것과 아래 둘은 리소스를 다시 읽기 시작할 때마다 0 이 된다. */
	public static int zipIndexes() {
		return ZIP_INDEXES.get();
	}

	/** zip 전체를 바닐라대로 훑은 횟수. */
	public static int zipScans() {
		return ZIP_SCANS.get();
	}

	/** 빠른 길로 글꼴을 고른 횟수. */
	public static int fonts() {
		return FONTS.get();
	}

	/** 마지막으로 끝까지 다시 읽는 데 걸린 시간(초). 아직 없으면 NaN. */
	public static double lastSeconds() {
		return lastSeconds;
	}

	public static void reloadStarted(int serverPacks) {
		ZIP_INDEXES.set(0);
		ZIP_SCANS.set(0);
		FONTS.set(0);
		PackLoading.serverPacks = serverPacks;
		startedAt = System.nanoTime();
	}

	public static void reloadFinished() {
		lastSeconds = (System.nanoTime() - startedAt) / 1.0E9;
		CafeteriaClient.LOGGER.info(String.format(Locale.ROOT, "[리소스팩] 리소스를 다 읽었습니다 (%.1f초, 서버 팩 %d개, zip 색인 %d개, 전체 훑기 %d번, 글꼴 %d번)",
				lastSeconds, serverPacks, zipIndexes(), zipScans(), fonts()));
	}
}
