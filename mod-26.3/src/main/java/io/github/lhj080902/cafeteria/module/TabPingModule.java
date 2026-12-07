package io.github.lhj080902.cafeteria.module;

/**
 * 탭 목록 핑 숫자. Tab 을 눌렀을 때 나오는 플레이어 목록에서 신호 막대 대신 핑을 숫자(ms)로 보여 준다 (PlayerTabOverlayMixin).
 */
public class TabPingModule extends Module {
	/** 숫자가 들어가도록 목록 한 칸을 넓히는 폭. 바닐라 신호 막대 자리(13)에 더하며, 4자리 숫자가 들어간다. */
	public static final int EXTRA_WIDTH = 13;

	public TabPingModule() {
		super("tab_ping", true);
	}

	/** 표시할 글자. 핑을 모르면 물음표. */
	public static String text(int latency) {
		return latency < 0 ? "?" : String.valueOf(Math.min(latency, 9999));
	}

	/** 핑에 따른 글자색: 150 미만 초록, 300 미만 노랑, 600 미만 주황, 그 위는 빨강, 모르면 회색. */
	public static int color(int latency) {
		if (latency < 0) {
			return 0xFFAAAAAA;
		}

		if (latency < 150) {
			return 0xFF55FF55;
		}

		if (latency < 300) {
			return 0xFFFFFF55;
		}

		return latency < 600 ? 0xFFFFAA00 : 0xFFFF5555;
	}
}
