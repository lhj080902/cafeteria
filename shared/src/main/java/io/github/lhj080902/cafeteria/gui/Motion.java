package io.github.lhj080902.cafeteria.gui;

import io.github.lhj080902.cafeteria.compat.Game;

/** Cafeteria 화면의 짧은 움직임. 게임 테스트는 움직임을 끈 채로 돈다 (setEnabled(false)). */
public final class Motion {
	private static volatile boolean enabled = true;

	private Motion() {
	}

	/** 움직임을 켜고 끈다 (게임 테스트용. 사용자 설정은 없다). */
	public static void setEnabled(boolean on) {
		enabled = on;
	}

	public static boolean enabled() {
		return enabled;
	}

	/** 지금 시각 (ms, Util.getMillis). */
	public static long now() {
		return Game.millis();
	}
}
