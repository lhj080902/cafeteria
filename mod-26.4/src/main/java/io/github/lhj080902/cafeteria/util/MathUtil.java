package io.github.lhj080902.cafeteria.util;

/**
 * 26.4 에서 Mth 의 clamp 가 없어져서 26.3 의 그것과 같은 식으로 다시 만든 값 자르기.
 * 자바 Math 의 clamp 는 최솟값이 최댓값보다 크면 예외를 던지므로 쓰지 않는다
 * (화면보다 큰 HUD 요소, 화면보다 짧은 목록의 스크롤 끝에서 최솟값이 더 클 수 있다).
 */
public final class MathUtil {
	private MathUtil() {
	}

	public static int clamp(int value, int min, int max) {
		return Math.min(Math.max(value, min), max);
	}

	public static float clamp(float value, float min, float max) {
		return value < min ? min : Math.min(value, max);
	}

	public static double clamp(double value, double min, double max) {
		return value < min ? min : Math.min(value, max);
	}
}
