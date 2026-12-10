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

	/** 26.3 Mth.clamp 와 같은 결과: int 는 min(max(v, 최소), 최대), float·double 은 v < 최소 ? 최소 : min(v, 최대). 예외를 던지지 않는다. */
	@Test
	void minAboveMaxMatches263() {
		assertEquals(0, MathUtil.clamp(5, 10, 0));
		assertEquals(0, MathUtil.clamp(15, 10, 0));
		assertEquals(10.0, MathUtil.clamp(5.0, 10.0, 0.0));
		assertEquals(0.0, MathUtil.clamp(15.0, 10.0, 0.0));
		assertEquals(10.0F, MathUtil.clamp(5.0F, 10.0F, 0.0F));
		assertEquals(0.0F, MathUtil.clamp(15.0F, 10.0F, 0.0F));
	}
}
