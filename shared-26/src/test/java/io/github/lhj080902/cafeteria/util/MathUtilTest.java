package io.github.lhj080902.cafeteria.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MathUtilTest {
	@Test
	void clampsInsideRange() {
		assertEquals(5, MathUtil.clamp(5, 0, 10));
		assertEquals(0, MathUtil.clamp(-3, 0, 10));
		assertEquals(10, MathUtil.clamp(15, 0, 10));
		assertEquals(0.5, MathUtil.clamp(0.5, 0.0, 1.0));
		assertEquals(1.0F, MathUtil.clamp(2.0F, 0.0F, 1.0F));
	}

	/** Mth.clamp(1.20.1, 1.21.4, 26.3)와 같은 결과: int 는 min(max(v, 최소), 최대), float·double 은 v < 최소 ? 최소 : min(v, 최대). 예외를 던지지 않는다. */
	@Test
	void minAboveMaxMatches263() {
		assertEquals(0, MathUtil.clamp(5, 10, 0));
		assertEquals(0, MathUtil.clamp(15, 10, 0));
		assertEquals(10.0, MathUtil.clamp(5.0, 10.0, 0.0));
		assertEquals(0.0, MathUtil.clamp(15.0, 10.0, 0.0));
		assertEquals(10.0F, MathUtil.clamp(5.0F, 10.0F, 0.0F));
		assertEquals(0.0F, MathUtil.clamp(15.0F, 10.0F, 0.0F));
	}

	/** NaN 도 Mth.clamp 와 같다: 값이나 최댓값이 NaN 이면 NaN, 최솟값만 NaN 이면 최댓값으로만 자른다. */
	@Test
	void nanMatchesMth() {
		assertEquals(Double.NaN, MathUtil.clamp(Double.NaN, 0.0, 1.0));
		assertEquals(Double.NaN, MathUtil.clamp(0.5, 0.0, Double.NaN));
		assertEquals(1.0, MathUtil.clamp(1.5, Double.NaN, 1.0));
		assertEquals(Float.NaN, MathUtil.clamp(Float.NaN, 0.0F, 1.0F));
		assertEquals(Float.NaN, MathUtil.clamp(0.5F, 0.0F, Float.NaN));
		assertEquals(1.0F, MathUtil.clamp(1.5F, Float.NaN, 1.0F));
	}
}
