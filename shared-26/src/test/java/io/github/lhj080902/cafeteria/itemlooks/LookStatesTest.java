package io.github.lhj080902.cafeteria.itemlooks;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class LookStatesTest {
	private static final Map<String, String> LOOKS = Map.of("gun/one", "gun/two", "blade/one", "blade/two");

	private static String target(String name, String... inPack) {
		return LookStates.target(name, LOOKS, Set.of(inPack)::contains);
	}

	@Test
	void chosenLook() {
		assertEquals("gun/two", target("gun/one"));
		assertNull(target("gun/other"));
	}

	/** 앞의 _ 는 양쪽 다 있어도 없어도 된다. */
	@Test
	void statesFollowTheChoice() {
		assertEquals("gun/twoaiming", target("gun/one_aiming", "gun/twoaiming", "gun/two_sprinting"));
		assertEquals("gun/two_sprinting", target("gun/onesprinting", "gun/twoaiming", "gun/two_sprinting"));
		assertEquals("gun/two_close", target("gun/one_close", "gun/two_close"));
		assertEquals("gun/two_reeling", target("gun/one_reeling", "gun/two_reeling"));
	}

	/** 칼을 넣은 모습은 팩마다 부르는 말이 다르다. 같은 말이 있으면 그것부터. */
	@Test
	void offPairsWithCased() {
		assertEquals("blade/two_cased", target("blade/oneoff", "blade/two_cased"));
		assertEquals("blade/twooff", target("blade/oneoff", "blade/two_cased", "blade/twooff"));
		assertEquals("blade/two_off", target("blade/one_case", "blade/two_off"));
		assertEquals("blade/twocase", target("blade/one_cased", "blade/twocase"));
	}

	/** 짝이 없으면 그 상태만 원래 모습이다. 다른 상태의 것을 대신 쓰지 않는다. */
	@Test
	void missingPairIsNull() {
		assertNull(target("gun/one_aiming"));
		assertNull(target("gun/one_aiming", "gun/two", "gun/two_sprinting"));
	}

	@Test
	void directChoiceWins() {
		assertEquals("gun/three", LookStates.target("gun/one_aiming", Map.of("gun/one", "gun/two", "gun/one_aiming", "gun/three"), name -> true));
	}

	@Test
	void otherNamesAreNotStates() {
		assertNull(target("blade/one2", "blade/two2"));
		assertNull(target("gun/one_gold_aiming", "gun/two_gold_aiming", "gun/two_aiming"));
		assertNull(target("aiming", "gun/two_aiming"));
	}

	private static Map<String, String> change(Map<String, String> looks, String from, String to, String... inPack) {
		return LookStates.change(looks, from, to, Set.of(inPack)::contains);
	}

	@Test
	void changingABaseLook() {
		String[] pack = {"gun/one", "gun/two", "gun/two_aiming", "gun/three"};
		assertEquals(Map.of("gun/one", "gun/two"), change(Map.of(), "gun/one", "gun/two", pack));
		assertEquals(Map.of("gun/one", "gun/three", "food/a", "food/b"), change(Map.of("gun/one", "gun/two", "food/a", "food/b"), "gun/one", "gun/three", pack));
		// 상태가 바뀐 모습을 골랐으면 고른 그대로다.
		assertEquals(Map.of("gun/one", "gun/two_aiming"), change(Map.of(), "gun/one", "gun/two_aiming", pack));
	}

	/** 칼을 넣은 채로 정해도 뽑은 모습까지 바뀐다. */
	@Test
	void changingInAStateChangesTheBase() {
		String[] pack = {"blade/one", "blade/oneoff", "blade/two", "blade/two_off", "blade/two_aiming", "blade/three"};
		assertEquals(Map.of("blade/one", "blade/two"), change(Map.of(), "blade/oneoff", "blade/two", pack));
		assertEquals(Map.of("blade/one", "blade/two"), change(Map.of(), "blade/oneoff", "blade/two_off", pack));
		// 그 상태의 짝이 없으면 그 상태에도 고른 것을 적는다. 아니면 정했는데 손에 든 것이 그대로다.
		assertEquals(Map.of("blade/one", "blade/three", "blade/oneoff", "blade/three"), change(Map.of(), "blade/oneoff", "blade/three", pack));
		// 다른 상태의 것을 골랐으면 짝이 있어도 고른 것이 보인다.
		assertEquals(Map.of("blade/one", "blade/two", "blade/oneoff", "blade/two_aiming"), change(Map.of(), "blade/oneoff", "blade/two_aiming", pack));
	}

	/** 이름 끝이 상태처럼 생겼어도 기본 모습이 팩에 없으면 상태가 아니다. */
	@Test
	void notAStateWithoutTheBase() {
		assertEquals(Map.of("item/bookcase", "item/two"), change(Map.of(), "item/bookcase", "item/two", "item/bookcase", "item/two"));
	}

	/** 넣은 칼도 뽑은 모습으로 두고 싶을 때처럼, 같은 아이템의 다른 상태를 고르면 그 상태만 바뀐다. */
	@Test
	void anotherStateOfTheSameItem() {
		assertEquals(Map.of("blade/oneoff", "blade/one"), change(Map.of(), "blade/oneoff", "blade/one", "blade/one", "blade/oneoff"));
	}

	/** 다시 정하거나 되돌리면 같은 아이템의 다른 상태에 적어 둔 것도 남지 않는다. */
	@Test
	void changingAgainForgetsTheOtherStates() {
		String[] pack = {"blade/one", "blade/oneoff", "blade/two", "blade/three", "gun/one", "gun/two"};
		Map<String, String> looks = Map.of("blade/one", "blade/three", "blade/oneoff", "blade/three", "gun/one", "gun/two");
		assertEquals(Map.of("blade/one", "blade/two", "gun/one", "gun/two"), change(looks, "blade/one", "blade/two", pack));
		assertEquals(Map.of("gun/one", "gun/two"), change(looks, "blade/one", null, pack));
		assertEquals(Map.of("gun/one", "gun/two"), change(looks, "blade/oneoff", null, pack));
	}

	@Test
	void choosingTheOriginalIsReset() {
		assertEquals(Map.of(), change(Map.of("gun/one", "gun/two"), "gun/one", "gun/one", "gun/one", "gun/two"));
		assertEquals(Map.of(), change(Map.of("blade/one", "blade/two"), "blade/oneoff", "blade/oneoff", "blade/one", "blade/oneoff", "blade/two"));
	}
}
