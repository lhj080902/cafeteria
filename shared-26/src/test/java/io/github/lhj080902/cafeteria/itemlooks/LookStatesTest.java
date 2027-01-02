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
}
