package io.github.lhj080902.cafeteria.gui;

import io.github.lhj080902.cafeteria.compat.Game;

/**
 * Cafeteria 화면의 짧은 움직임. 누른 것에 대한 대답으로만 움직이고, 0.2초를 넘지 않으며, 들어갈 때 감속한다(ease-out).
 * 값은 누른 순간 바뀌고 그림만 따라간다. 화면은 움직임마다 시작 시각만 기억하고 그리는 순간에 progress 로 계산한다 (프레임마다 새 객체를 만들지 않는다).
 * 시각은 게임 틱이 아니라 실제 시간(Util.getMillis, ms)이다. 게임 테스트는 움직임을 끈 채로 돈다 (setEnabled(false). 사용자 설정은 없다).
 */
public final class Motion {
	/** 스위치의 손잡이와 바탕색. */
	public static final int SWITCH = 120;
	/** 목록의 탭 밑줄. */
	public static final int TAB = 150;
	/** 화면이 열릴 때 패널이 올라온다. */
	public static final int OPEN = 150;
	/** 휠로 굴린 본문이 목표로 미끄러진다. */
	public static final int SCROLL = 120;
	/** 판이 위에서 아래로 펼쳐진다. */
	public static final int UNFOLD = 120;
	/** 움직인 적이 없는 시작 시각. progress 는 언제나 1 이다 (지금 시각과의 차가 넘쳐서 음수가 되거나, 넘치지 않으면 아주 크다). */
	public static final long NEVER = Long.MIN_VALUE;

	private static volatile boolean enabled = true;

	private Motion() {
	}

	/** 움직임을 켜고 끈다 (게임 테스트용). 끄면 모든 움직임이 끝난 그림이다. */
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

	/** startMillis 에 시작해 durationMillis 동안 가는 움직임이 얼마나 갔는지 (0~1, 감속). 움직임이 꺼져 있거나, 시작 전이거나, 끝났으면 1. */
	public static float progress(long startMillis, int durationMillis) {
		long elapsed = now() - startMillis;

		if (!enabled || elapsed < 0 || elapsed >= durationMillis) {
			return 1;
		}

		float rest = 1 - (float) elapsed / durationMillis;
		return 1 - rest * rest * rest;
	}

	/** from 에서 to 까지 t 만큼 간 값 (반올림한 정수. 글자와 선이 번지지 않게 픽셀에 맞춘다). */
	public static int lerp(int from, int to, float t) {
		return from + Math.round((to - from) * t);
	}

	/** 두 색(0xAARRGGBB)을 채널마다 t 만큼 섞는다. */
	public static int mixColor(int from, int to, float t) {
		return lerp(from >>> 24, to >>> 24, t) << 24 | lerp(from >> 16 & 0xFF, to >> 16 & 0xFF, t) << 16
			| lerp(from >> 8 & 0xFF, to >> 8 & 0xFF, t) << 8 | lerp(from & 0xFF, to & 0xFF, t);
	}
}
