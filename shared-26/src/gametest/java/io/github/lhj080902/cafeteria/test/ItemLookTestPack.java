package io.github.lhj080902.cafeteria.test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * 모습 바꾸기 검사용 서버 팩: 바닐라 아이템이 번호마다 다른 모습이 된다. 모습은 모두 한 가지 색이고, 그림의 이름이 모습의 이름과 같아서
 * 게임이 무엇을 골랐는지 이름으로도 색으로도 알 수 있다.
 */
final class ItemLookTestPack {
	/** 그림의 이름은 이 뒤에 모습의 경로를 붙인 것이다. */
	static final String PICTURES = "looktest:item/";
	static final int RED = 0xE02020;
	static final int MAGENTA = 0xE020E0;
	private static final int BLUE = 0x2020E0;
	private static final int GREEN = 0x20E020;
	private static final int WHITE = 0xFFFFFF;

	private ItemLookTestPack() {
	}

	/** @param second 서버가 고친 다음 판: gun/magenta 의 번호가 밀리고 그 자리에 gun/blue 가 오고, bow/fancy 는 없어졌다 */
	static void write(Path zip, boolean second) throws IOException {
		Files.createDirectories(zip.getParent());

		try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip))) {
			add(out, "pack.mcmeta", "{\"pack\":{\"description\":\"cafeteria item look test\",\"min_format\":[65,0],\"max_format\":[999,0]}}");

			for (String name : List.of("gun/red", "gun/red_aiming", "gun/red_sprinting", "bow/plain", "bow/plain_pulling", "flag/off", "text/one")) {
				look(out, name, RED);
			}

			for (String name : List.of("gun/magenta", "gun/magentaaiming", "looktest:tool/magenta", "bow/fancy", "bow/fancy_pulling", "flag/on", "text/two")) {
				look(out, name, MAGENTA);
			}

			look(out, "gun/blue", BLUE);
			look(out, "modelengine:mob/bone", BLUE);
			look(out, "tint/first", WHITE);
			look(out, "tint/second", WHITE);

			// 총: 조준하거나 달리면 서버가 번호를 바꾼다. 조준은 짝이 있고 달리기는 짝이 없다.
			Map<Integer, String> guns = new TreeMap<>(Map.of(1, model("gun/red"), 2, model("gun/magenta"), 3, model("gun/red_aiming"), 4, model("gun/magentaaiming"), 5, model("gun/red_sprinting")));
			Map<Integer, String> bows = new TreeMap<>(Map.of(1, bow("bow/plain")));
			Map<Integer, String> sticks = new TreeMap<>(Map.of(1, model("looktest:tool/magenta")));

			if (second) {
				guns.put(2, model("gun/blue"));
				guns.put(7, model("gun/magenta"));
			} else {
				bows.put(2, bow("bow/fancy"));
				// 같은 이름이 다른 아이템에도 있다. 여기 것은 당겨도 그대로다.
				sticks.put(2, model("bow/fancy"));
			}

			numbered(out, "stone_sword", guns);
			numbered(out, "bow", bows);
			numbered(out, "stick", sticks);
			numbered(out, "paper", Map.of(1, tinted("tint/first"), 2, tinted("tint/second")));
			numbered(out, "leather_horse_armor", Map.of(1, model("modelengine:mob/bone")));
			// 번호 대신 켜짐·꺼짐이나 글로 갈리는 것
			item(out, "brick", "{\"type\":\"minecraft:condition\",\"property\":\"minecraft:custom_model_data\",\"on_true\":" + model("flag/on") + ",\"on_false\":" + model("flag/off") + "}");
			item(out, "feather", "{\"type\":\"minecraft:select\",\"property\":\"minecraft:custom_model_data\",\"cases\":[{\"when\":\"one\",\"model\":" + model("text/one") + "},{\"when\":\"two\",\"model\":" + model("text/two") + "}],\"fallback\":" + model("item/feather") + "}");
		}
	}

	private static String model(String name) {
		return "{\"type\":\"minecraft:model\",\"model\":\"" + name + "\"}";
	}

	/** 아이템이 가진 색을 입는 모습. 색이 없으면 초록이다. */
	private static String tinted(String name) {
		return "{\"type\":\"minecraft:model\",\"model\":\"" + name + "\",\"tints\":[{\"type\":\"minecraft:custom_model_data\",\"default\":" + GREEN + "}]}";
	}

	/** 당기는 동안 다른 모습이 되는 활. */
	private static String bow(String name) {
		return "{\"type\":\"minecraft:condition\",\"property\":\"minecraft:using_item\",\"on_true\":" + model(name + "_pulling") + ",\"on_false\":" + model(name) + "}";
	}

	private static void numbered(ZipOutputStream out, String item, Map<Integer, String> models) throws IOException {
		String entries = models.entrySet().stream().map(entry -> "{\"threshold\":" + entry.getKey() + ",\"model\":" + entry.getValue() + "}").collect(Collectors.joining(","));
		item(out, item, "{\"type\":\"minecraft:range_dispatch\",\"property\":\"minecraft:custom_model_data\",\"entries\":[" + entries + "],\"fallback\":" + model("item/" + item) + "}");
	}

	private static void item(ZipOutputStream out, String item, String model) throws IOException {
		add(out, "assets/minecraft/items/" + item + ".json", "{\"model\":" + model + "}");
	}

	/** 이름 공간을 적지 않은 것은 minecraft 다 (서버들은 보통 거기에 둔다). */
	private static void look(ZipOutputStream out, String name, int color) throws IOException {
		int colon = name.indexOf(':');
		String path = name.substring(colon + 1);
		add(out, "assets/" + (colon < 0 ? "minecraft" : name.substring(0, colon)) + "/models/" + path + ".json", "{\"parent\":\"minecraft:item/generated\",\"textures\":{\"layer0\":\"" + PICTURES + path + "\"}}");
		BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_RGB);

		for (int i = 0; i < 256; i++) {
			image.setRGB(i % 16, i / 16, color);
		}

		ByteArrayOutputStream png = new ByteArrayOutputStream();
		ImageIO.write(image, "png", png);
		add(out, "assets/looktest/textures/item/" + path + ".png", png.toByteArray());
	}

	private static void add(ZipOutputStream out, String name, String content) throws IOException {
		add(out, name, content.getBytes(StandardCharsets.UTF_8));
	}

	private static void add(ZipOutputStream out, String name, byte[] content) throws IOException {
		out.putNextEntry(new ZipEntry(name));
		out.write(content);
		out.closeEntry();
	}
}
