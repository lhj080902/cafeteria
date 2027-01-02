package io.github.lhj080902.cafeteria.itemlooks;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LookCatalogTest {
	/** 번호가 없으면 fallback, 1번부터는 names 의 차례대로인 아이템 파일. */
	private static LookTree file(String fallback, String... names) {
		StringBuilder entries = new StringBuilder();

		for (int i = 0; i < names.length; i++) {
			entries.append(i == 0 ? "" : ",").append("{\"threshold\":").append(i + 1).append(",\"model\":{\"type\":\"model\",\"model\":\"").append(names[i]).append("\"}}");
		}

		return LookTree.parse(JsonParser.parseString("{\"model\":{\"type\":\"range_dispatch\",\"property\":\"custom_model_data\",\"fallback\":{\"type\":\"model\",\"model\":\"" + fallback + "\"},\"entries\":[" + entries + "]}}").getAsJsonObject());
	}

	private static LookNumbers number(float value) {
		return LookNumbers.NONE.withFloat(0, value);
	}

	private static LookCatalog catalog() {
		Map<String, LookTree> files = new LinkedHashMap<>();
		files.put("minecraft:blaze_rod", file("item/blaze_rod", "gun/one", "test/rod"));
		files.put("minecraft:crossbow", file("item/crossbow", "gun/other", "gun/one"));
		files.put("minecraft:diamond", file("item/diamond"));
		files.put("minecraft:paper", file("item/paper", "modelengine:dragon/wing", "_menu:button", "fishing:item/rod"));
		return LookCatalog.of(files, Set.of("minecraft:blaze_rod", "minecraft:crossbow", "minecraft:paper"));
	}

	/** 서버 팩의 파일에 있는 것만, 이름마다 하나씩 차례대로. 몬스터의 몸과 메뉴 그림의 조각은 뺀다. */
	@Test
	void listsTheServersLooks() {
		assertEquals(List.of("fishing:item/rod", "gun/one", "gun/other", "item/blaze_rod", "item/crossbow", "item/paper", "test/rod"), catalog().names());
	}

	@Test
	void findsTheItemToBorrow() {
		assertEquals(new LookCatalog.Look("test/rod", "minecraft:blaze_rod", number(2)), catalog().find("test/rod", "minecraft:stone_sword"));
		assertNull(catalog().find("gun/none", "minecraft:crossbow"));
		assertNull(catalog().find("item/diamond", "minecraft:diamond"));
		assertNull(catalog().find("modelengine:dragon/wing", "minecraft:paper"));
	}

	/** 같은 이름이 여러 파일에 있으면 든 아이템과 같은 파일의 것을 쓴다. 그래야 활과 석궁을 당기는 움직임이 남는다. */
	@Test
	void sameFileFirst() {
		assertEquals(new LookCatalog.Look("gun/one", "minecraft:crossbow", number(2)), catalog().find("gun/one", "minecraft:crossbow"));
		assertEquals(new LookCatalog.Look("gun/one", "minecraft:blaze_rod", number(1)), catalog().find("gun/one", "minecraft:blaze_rod"));
		assertEquals(new LookCatalog.Look("gun/one", "minecraft:blaze_rod", number(1)), catalog().find("gun/one", "minecraft:stone_sword"));
	}

	/** 서버 팩에 없는 아이템도 지금 모습의 이름은 안다 (그것을 다른 모습으로 바꿀 수 있다). */
	@Test
	void namesWhatIsHeld() {
		assertEquals("gun/other", catalog().nameOf("minecraft:crossbow", number(1)));
		assertEquals("item/crossbow", catalog().nameOf("minecraft:crossbow", LookNumbers.NONE));
		assertEquals("item/diamond", catalog().nameOf("minecraft:diamond", number(7)));
		assertNull(catalog().nameOf("minecraft:emerald", LookNumbers.NONE));
	}

	@Test
	void typedNames() {
		assertEquals("test/rod", LookCatalog.typed("  Minecraft:Test/Rod "));
		assertEquals("fishing:item/rod", LookCatalog.typed("fishing:item/rod"));
		assertEquals("", LookCatalog.typed("  "));
	}

	@Test
	void skippedNamespaces() {
		assertTrue(LookCatalog.skipped("modelengine"));
		assertTrue(LookCatalog.skipped("_menu"));
		assertFalse(LookCatalog.skipped("minecraft"));
	}
}
