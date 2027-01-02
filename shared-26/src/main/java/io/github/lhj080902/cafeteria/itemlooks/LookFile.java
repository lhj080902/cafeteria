package io.github.lhj080902.cafeteria.itemlooks;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;

/**
 * 바꿔 둔 모습을 서버마다 적어 두는 파일: {@code {"servers": {"<주소>": {"looks": {"<원래 모습>": "<바꾼 모습>"}}}}}.
 * 번호는 서버가 팩을 고치면 밀리므로 이름으로 적는다. 여기서 모르는 칸은 그대로 둔다.
 */
final class LookFile {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

	private final Path file;
	/** 파일의 내용. 아직 읽지 않았으면 null. */
	private JsonObject root;
	/** 파일은 있는데 읽을 수 없었는지. 그러면 덮어쓰기 전에 이름을 바꿔 남긴다. */
	private boolean broken;

	LookFile(Path file) {
		this.file = file;
	}

	/** 이 서버에서 바꿔 둔 것 (원래 → 바꾼). 뒤에 바꿔도 이미 돌려준 것은 그대로다. */
	Map<String, String> looks(String server) {
		Map<String, String> looks = new HashMap<>();

		for (Map.Entry<String, JsonElement> look : child(child(child(root(), "servers"), server), "looks").entrySet()) {
			if (look.getValue().isJsonPrimitive() && look.getValue().getAsJsonPrimitive().isString()) {
				looks.put(look.getKey(), look.getValue().getAsString());
			}
		}

		return Map.copyOf(looks);
	}

	/**
	 * 하나를 바꾸고 바로 저장한다.
	 *
	 * @param to 바꿀 모습. null 이거나 원래 모습이면 바꾼 것을 지운다
	 * @throws IOException 저장하지 못했다. 그래도 게임을 끌 때까지는 바꾼 대로 있다
	 */
	void set(String server, String from, String to) throws IOException {
		JsonObject servers = child(root(), "servers");
		JsonObject entry = child(servers, server);
		JsonObject looks = child(entry, "looks");

		if (to == null || to.equals(from)) {
			looks.remove(from);
		} else {
			looks.addProperty(from, to);
		}

		put(entry, "looks", looks);
		put(servers, server, entry);
		put(root(), "servers", servers);
		save();
	}

	private JsonObject root() {
		if (root == null) {
			root = new JsonObject();

			try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
				if (JsonParser.parseReader(reader) instanceof JsonObject read) {
					root = read;
				} else {
					broken = true;
				}
			} catch (NoSuchFileException e) {
				// 아직 바꾼 적이 없다.
			} catch (IOException | JsonParseException e) {
				broken = true;
			}
		}

		return root;
	}

	private void save() throws IOException {
		Files.createDirectories(file.getParent());
		Path temp = file.resolveSibling(file.getFileName() + ".tmp");
		Files.writeString(temp, GSON.toJson(root), StandardCharsets.UTF_8);

		if (broken) {
			Files.move(file, file.resolveSibling(file.getFileName() + ".broken"), StandardCopyOption.REPLACE_EXISTING);
			broken = false;
		}

		Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
	}

	/** parent 안의 { }. 없거나 다른 꼴이면 빈 것을 새로 만들어 준다 (parent 에 넣지는 않는다). */
	private static JsonObject child(JsonObject parent, String name) {
		return parent.get(name) instanceof JsonObject child ? child : new JsonObject();
	}

	private static void put(JsonObject parent, String name, JsonObject child) {
		if (child.size() == 0) {
			parent.remove(name);
		} else {
			parent.add(name, child);
		}
	}
}
