package io.github.lhj080902.cafeteria.test;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** 3D 리소스팩 서버의 팩을 흉내 낸 검사용 팩. 네모가 많은 모델, 돌려 놓은 네모, 스스로 빛나는 면, 반투명, 움직이는 텍스처가 들어 있다. */
final class ItemModelTestPack {
	static final int SOLID = 12;

	private ItemModelTestPack() {
	}

	/** @param seed 다르면 모델의 모양과 색이 다르다 (다시 읽기 검사용) */
	static void write(Path zip, long seed) throws IOException {
		Random random = new Random(seed);

		try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip))) {
			add(out, "pack.mcmeta", "{\"pack\":{\"description\":\"cafeteria item model test\",\"min_format\":[65,0],\"max_format\":[999,0]}}".getBytes(StandardCharsets.UTF_8));

			for (int i = 0; i < SOLID; i++) {
				model(out, "solid" + i, random, 60 + i * 8, i % 4 == 3, false);
				add(out, "assets/cafeteria_item_test/textures/item/solid" + i + ".png", noise(random, 255));
			}

			model(out, "glass", random, 20, false, true);
			add(out, "assets/cafeteria_item_test/textures/item/glass.png", noise(random, 120));

			// 여섯 면이 모두 빨강과 파랑을 0.5초마다 오가는 네모
			model(out, "moving", null, 1, false, false);
			BufferedImage frames = new BufferedImage(16, 32, BufferedImage.TYPE_INT_ARGB);

			for (int y = 0; y < 32; y++) {
				for (int x = 0; x < 16; x++) {
					frames.setRGB(x, y, y < 16 ? 0xFFFF0000 : 0xFF0000FF);
				}
			}

			add(out, "assets/cafeteria_item_test/textures/item/moving.png", png(frames));
			add(out, "assets/cafeteria_item_test/textures/item/moving.png.mcmeta", "{\"animation\":{\"frametime\":10}}".getBytes(StandardCharsets.UTF_8));
		}
	}

	private static void model(ZipOutputStream out, String name, Random random, int elements, boolean glowing, boolean tinted) throws IOException {
		JsonArray list = new JsonArray();

		for (int i = 0; i < elements; i++) {
			JsonObject element = new JsonObject();
			JsonArray from = new JsonArray();
			JsonArray to = new JsonArray();

			for (int axis = 0; axis < 3; axis++) {
				double start = random == null ? 0.0 : random.nextInt(-24, 64) / 4.0;
				from.add(start);
				to.add(random == null ? 16.0 : start + random.nextInt(2, 24) / 4.0);
			}

			element.add("from", from);
			element.add("to", to);

			if (random != null && i % 3 == 0) {
				JsonObject rotation = new JsonObject();
				rotation.add("origin", from);
				rotation.addProperty("axis", new String[] {"x", "y", "z"}[random.nextInt(3)]);
				rotation.addProperty("angle", new double[] {-45.0, -22.5, 22.5, 45.0}[random.nextInt(4)]);
				element.add("rotation", rotation);
			}

			if (glowing && i % 2 == 0) {
				element.addProperty("light_emission", 1 + i % 15);
			}

			JsonObject faces = new JsonObject();

			for (String side : new String[] {"north", "south", "east", "west", "up", "down"}) {
				JsonObject face = new JsonObject();
				face.addProperty("texture", "#0");
				// 적지 않으면 네모의 자리에서 정해져서, 16칸을 벗어난 네모는 반투명인지 볼 때 그림 밖을 읽다가 실패한다.
				JsonArray uv = new JsonArray();
				int corner = random == null ? 0 : random.nextInt(9);
				int size = random == null ? 16 : 7;

				for (int value : new int[] {corner, corner, corner + size, corner + size}) {
					uv.add(value);
				}

				face.add("uv", uv);

				if (tinted && i % 2 == 0) {
					face.addProperty("tintindex", i % 3);
				}

				faces.add(side, face);
			}

			element.add("faces", faces);
			list.add(element);
		}

		JsonObject textures = new JsonObject();
		textures.addProperty("0", "cafeteria_item_test:item/" + name);
		textures.addProperty("particle", "cafeteria_item_test:item/" + name);
		JsonObject model = new JsonObject();
		model.add("textures", textures);
		model.add("elements", list);
		add(out, "assets/cafeteria_item_test/models/item/" + name + ".json", model.toString().getBytes(StandardCharsets.UTF_8));
		String tints = tinted ? ",\"tints\":[{\"type\":\"minecraft:constant\",\"value\":16744448},{\"type\":\"minecraft:constant\",\"value\":4259648}]" : "";
		add(out, "assets/cafeteria_item_test/items/" + name + ".json", ("{\"model\":{\"type\":\"minecraft:model\",\"model\":\"cafeteria_item_test:item/" + name + "\"" + tints + "}}").getBytes(StandardCharsets.UTF_8));
	}

	private static byte[] noise(Random random, int alpha) throws IOException {
		BufferedImage image = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);

		for (int y = 0; y < 32; y++) {
			for (int x = 0; x < 32; x++) {
				image.setRGB(x, y, alpha << 24 | random.nextInt(0x1000000));
			}
		}

		return png(image);
	}

	private static byte[] png(BufferedImage image) throws IOException {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ImageIO.write(image, "png", out);
		return out.toByteArray();
	}

	private static void add(ZipOutputStream out, String name, byte[] content) throws IOException {
		out.putNextEntry(new ZipEntry(name));
		out.write(content);
		out.closeEntry();
	}
}
