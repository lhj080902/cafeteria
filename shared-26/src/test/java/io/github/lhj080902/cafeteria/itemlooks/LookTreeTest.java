package io.github.lhj080902.cafeteria.itemlooks;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class LookTreeTest {
	private static LookTree tree(String model) {
		return LookTree.parse(JsonParser.parseString("{\"model\":" + model + "}").getAsJsonObject());
	}

	private static String model(String path) {
		return "{\"type\":\"minecraft:model\",\"model\":\"" + path + "\"}";
	}

	private static String entry(Object threshold, String model) {
		return "{\"threshold\":" + threshold + ",\"model\":" + model + "}";
	}

	private static String byNumber(String more, String fallback, String... entries) {
		return "{\"type\":\"minecraft:range_dispatch\",\"property\":\"minecraft:custom_model_data\"" + more + ",\"fallback\":" + fallback + ",\"entries\":[" + String.join(",", entries) + "]}";
	}

	private static LookNumbers number(float value) {
		return LookNumbers.NONE.withFloat(0, value);
	}

	@Test
	void numbersPickTheEntry() {
		// 파일에는 문턱값의 차례대로 적혀 있지 않아도 된다.
		LookTree tree = tree(byNumber("", model("minecraft:item/stone_sword"), entry(10, model("test/blue")), entry(1, model("minecraft:test/red"))));
		assertEquals("item/stone_sword", tree.nameFor(LookNumbers.NONE));
		assertEquals("item/stone_sword", tree.nameFor(number(0.5F)));
		assertEquals("test/red", tree.nameFor(number(1)));
		assertEquals("test/red", tree.nameFor(number(5)));
		assertEquals("test/blue", tree.nameFor(number(10)));
		assertEquals("test/blue", tree.nameFor(number(999)));
		assertEquals(Map.of("item/stone_sword", LookNumbers.NONE, "test/red", number(1), "test/blue", number(10)), tree.looks());
	}

	@Test
	void otherPacksNamesKeepTheirPrefix() {
		assertEquals("fishing:item/rod", tree(model("fishing:item/rod")).nameFor(LookNumbers.NONE));
	}

	/** 바닐라는 갈래가 16개 이상이면 이진 탐색을 쓴다. 같은 문턱값이 둘이면 어느 쪽인지도 그 탐색이 정한다. */
	@Test
	void manyEntriesMatchVanillaSearch() {
		float[] thresholds = new float[21];
		String[] entries = new String[21];

		for (int i = 0; i < 21; i++) {
			thresholds[i] = i < 7 ? i + 1 : i;
			entries[i] = entry(thresholds[i], model("test/n" + i));
		}

		LookTree tree = tree(byNumber("", model("test/none"), entries));
		assertEquals("test/none", tree.nameFor(number(0)));
		assertEquals("test/n20", tree.nameFor(number(100)));

		for (int value = 1; value <= 20; value++) {
			assertEquals("test/n" + Arrays.binarySearch(thresholds, value), tree.nameFor(number(value)));
		}

		// 겹친 둘 가운데 고를 수 없는 쪽은 목록에 없다.
		assertEquals(21, tree.looks().size());
	}

	@Test
	void fewEntriesTakeTheLastOfEquals() {
		assertEquals("test/b", tree(byNumber("", model("test/none"), entry(3, model("test/a")), entry(3, model("test/b")))).nameFor(number(3)));
	}

	@Test
	void scaleIsApplied() {
		LookTree tree = tree(byNumber(",\"scale\":0.5", model("test/none"), entry(5, model("test/far"))));
		assertEquals("test/none", tree.nameFor(number(9)));
		assertEquals("test/far", tree.nameFor(number(10)));
		assertEquals(number(10), tree.looks().get("test/far"));
	}

	@Test
	void stringsAndFlags() {
		LookTree strings = tree("{\"type\":\"select\",\"property\":\"custom_model_data\",\"cases\":[{\"when\":\"gold\",\"model\":" + model("test/gold") + "},{\"when\":[\"a\",\"b\"],\"model\":" + model("test/letters") + "}],\"fallback\":" + model("test/plain") + "}");
		assertEquals("test/plain", strings.nameFor(LookNumbers.NONE));
		assertEquals("test/plain", strings.nameFor(LookNumbers.NONE.withString(0, "silver")));
		assertEquals("test/gold", strings.nameFor(LookNumbers.NONE.withString(0, "gold")));
		assertEquals("test/letters", strings.nameFor(LookNumbers.NONE.withString(0, "b")));
		assertEquals(LookNumbers.NONE.withString(0, "a"), strings.looks().get("test/letters"));
		LookTree flags = tree("{\"type\":\"condition\",\"property\":\"custom_model_data\",\"index\":1,\"on_true\":" + model("test/on") + ",\"on_false\":" + model("test/off") + "}");
		assertEquals("test/off", flags.nameFor(LookNumbers.NONE));
		assertEquals("test/on", flags.nameFor(LookNumbers.NONE.withFlag(1, true)));
		assertEquals(new LookNumbers(List.of(), List.of(false, true), List.of()), flags.looks().get("test/on"));
	}

	@Test
	void secondIndex() {
		LookTree tree = tree(byNumber(",\"index\":1", model("test/none"), entry(3, model("test/second"))));
		assertEquals("test/none", tree.nameFor(number(3)));
		assertEquals(new LookNumbers(List.of(0.0F, 3.0F), List.of(), List.of()), tree.looks().get("test/second"));
	}

	/** 팩이 터무니없이 큰 자리를 적어도 그만큼 채우지 않는다. 그 자리를 쓰는 서버는 없으므로 늘 fallback 이다. */
	@Test
	void hugeIndexIsNotFilled() {
		LookTree tree = tree(byNumber(",\"index\":2000000000", model("test/none"), entry(3, model("test/far"))));
		assertEquals("test/none", tree.nameFor(number(3)));
		assertEquals(Map.of("test/none", LookNumbers.NONE), tree.looks());
	}

	@Test
	void nestedNumbers() {
		LookTree tree = tree(byNumber("", model("test/none"), entry(7, byNumber(",\"index\":1", model("test/seven"), entry(2, model("test/seven_two"))))));
		assertEquals(new LookNumbers(List.of(7.0F, 2.0F), List.of(), List.of()), tree.looks().get("test/seven_two"));
		assertEquals("test/seven_two", tree.nameFor(tree.looks().get("test/seven_two")));
		assertEquals("test/seven", tree.nameFor(number(7)));
	}

	/** 당기는 활처럼 쓰는 동안 바뀌는 모습은 가만히 들고 있을 때의 이름으로 부른다. */
	@Test
	void usingBranchesKeepTheIdleName() {
		String pulling = "{\"type\":\"range_dispatch\",\"property\":\"use_duration\",\"scale\":0.05,\"entries\":[" + entry(0.65, model("test/bow_pulling_1")) + "],\"fallback\":" + model("test/bow_pulling_0") + "}";
		LookTree tree = tree(byNumber("", model("item/bow"), entry(1, "{\"type\":\"condition\",\"property\":\"using_item\",\"on_true\":" + pulling + ",\"on_false\":" + model("test/bow") + "}")));
		assertEquals("test/bow", tree.nameFor(number(1)));
		assertEquals(Set.of("item/bow", "test/bow"), tree.looks().keySet());
	}

	/** 칸에서만 다른 그림을 쓰는 아이템: 갈래마다 같은 번호로 갈린다. 손에 드는 쪽(fallback)의 이름 하나씩이다. */
	@Test
	void screenOnlyIcons() {
		String icons = byNumber("", model("test/icon_none"), entry(1, model("test/icon_one")));
		String held = byNumber("", model("test/held_none"), entry(1, model("test/held_one")));
		LookTree tree = tree("{\"type\":\"select\",\"property\":\"display_context\",\"cases\":[{\"when\":\"gui\",\"model\":" + icons + "}],\"fallback\":" + held + "}");
		assertEquals(Map.of("test/held_none", LookNumbers.NONE, "test/held_one", number(1)), tree.looks());
	}

	@Test
	void specialAndComposite() {
		assertEquals("item/shield", tree("{\"type\":\"special\",\"base\":\"minecraft:item/shield\",\"model\":{\"type\":\"shield\"}}").nameFor(LookNumbers.NONE));
		assertEquals("test/back", tree("{\"type\":\"composite\",\"models\":[{\"type\":\"empty\"}," + model("test/back") + "," + model("test/front") + "]}").nameFor(LookNumbers.NONE));
	}

	@Test
	void unknownShapesHaveNoName() {
		for (String model : List.of("{\"type\":\"empty\"}", "{\"type\":\"other:thing\",\"model\":\"test/a\"}", "{\"type\":\"model\"}", "{\"type\":\"model\",\"model\":5}", "{}", "3", "{\"type\":\"range_dispatch\",\"property\":\"custom_model_data\"}", "{\"type\":\"composite\",\"models\":7}")) {
			assertNull(tree(model).nameFor(LookNumbers.NONE), model);
			assertEquals(Map.of(), tree(model).looks(), model);
		}

		LookTree empty = LookTree.parse(JsonParser.parseString("{}").getAsJsonObject());
		assertNull(empty.nameFor(LookNumbers.NONE));
		assertEquals(Map.of(), empty.looks());
	}
}
