package io.github.lhj080902.cafeteria.fps;

/** 아이템 모델을 쓰는 데 걸린 시간과 면의 수. 렌더 스레드에서만 만진다. */
public final class FrameStats {
	private static long itemNanos;
	private static long itemQuads;
	private static long fastQuads;

	private FrameStats() {
	}

	public static void addItems(long nanos, int quads) {
		itemNanos += nanos;
		itemQuads += quads;
	}

	/** 빠른 길로 쓴 면. */
	static void addFast(int quads) {
		fastQuads += quads;
	}

	public static long itemNanos() {
		return itemNanos;
	}

	public static long itemQuads() {
		return itemQuads;
	}

	public static long fastQuads() {
		return fastQuads;
	}
}
