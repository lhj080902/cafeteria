package io.github.lhj080902.cafeteria.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.MasterSwitch;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.module.Module;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** 전체 스위치(맨 위의 "enabled"), 메뉴 키를 알렸는지("hinted"), 모듈 켜짐 상태·설정("modules")을 config/cafeteria.json 에 저장하고 불러온다. */
public final class ConfigManager {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	/** load() 를 한 번이라도 시작했는지. load 와 ensureLoaded 가 잡는 잠금(이 클래스) 안에서만 읽고 쓴다. */
	private static boolean loaded;
	/** 메뉴 키를 이미 알렸는지 (CafeteriaClient.tick). 설정 파일이 있던 사람은 이미 쓰던 사람이므로 알린 것으로 본다. */
	private static volatile boolean hinted = true;
	/** 마지막으로 파일에 쓴 글. 그 뒤에 파일을 다시 읽었으면 null. 화면을 닫을 때마다 부르는 저장이 같은 글을 또 쓰지 않게 한다. */
	private static String written;

	private ConfigManager() {
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("cafeteria.json");
	}

	/**
	 * 아직 설정을 읽은 적이 없으면 읽는다.
	 * Fabric 진입점보다 먼저 도는 코드(게임이 켜지는 도중에 만들어지는 바닐라 객체에 붙인 믹스인)가 설정을 봐야 할 때 쓴다.
	 * load 와 같은 잠금을 잡는다: 다른 스레드가 설정을 읽고 있으면 그 읽기가 끝날 때까지 기다렸다가 돌아오므로 덜 읽힌 값을 보지 않는다.
	 * 읽고 있는 스레드가 그 도중에 스스로 부른 경우에는 기다리지 않고 바로 돌아온다 (다시 읽지도 않는다).
	 */
	public static synchronized void ensureLoaded() {
		if (!loaded) {
			load();
		}
	}

	/**
	 * 불릴 때마다 설정 파일을 다시 읽는다. 한 번에 한 스레드만 읽고, 그동안 다른 스레드의 load·ensureLoaded 는 기다린다.
	 * 보장은 거기까지다: 모듈의 켜짐과 설정 값을 꺼내 보는 쪽은 잠금 없이 읽으므로, ensureLoaded 가 돌아온 뒤에 다른 스레드가 다시 읽기 시작하면 바뀌는 도중의 값을 볼 수 있다.
	 */
	public static synchronized void load() {
		// 먼저 표시해 둔다. 읽는 도중에 같은 스레드가 ensureLoaded 를 불러도 다시 읽지 않게.
		loaded = true;
		written = null;
		Path file = file();
		hinted = Files.isRegularFile(file);

		if (!hinted) {
			return;
		}

		try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
			JsonObject root = GSON.fromJson(reader, JsonObject.class);

			if (root == null) {
				return;
			}

			MasterSwitch.read(flag(root, "enabled"));
			hinted = flag(root, "hinted");
			JsonElement modules = root.get("modules");

			if (modules == null || !modules.isJsonObject()) {
				return;
			}

			for (Module module : Modules.ALL) {
				JsonElement json = modules.getAsJsonObject().get(module.id());

				if (json != null && json.isJsonObject()) {
					module.fromJson(json.getAsJsonObject());
				}
			}
		} catch (Exception e) {
			// 설정 파일이 깨졌어도 게임은 기본값으로 계속 실행한다.
			CafeteriaClient.LOGGER.warn("설정 파일을 읽지 못해 기본값을 사용합니다: {}", file, e);
		}
	}

	/** 맨 위의 참·거짓 값. 없거나(그 값이 생기기 전의 설정 파일) 참·거짓이 아니면 참으로 본다. */
	private static boolean flag(JsonObject root, String name) {
		JsonElement value = root.get(name);
		return value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean() || value.getAsBoolean();
	}

	public static boolean hinted() {
		return hinted;
	}

	/** 메뉴 키를 알렸다고 적어 둔다. */
	public static void markHinted() {
		hinted = true;
		save();
	}

	/** 설정을 파일에 쓴다. 지난번에 쓴 것과 같으면 쓰지 않는다 (파일이 없어졌으면 쓴다). */
	public static synchronized void save() {
		Path file = file();
		JsonObject modules = new JsonObject();

		for (Module module : Modules.ALL) {
			modules.add(module.id(), module.toJson());
		}

		JsonObject root = new JsonObject();
		root.addProperty("enabled", MasterSwitch.isOn());
		root.addProperty("hinted", hinted);
		root.add("modules", modules);
		String text = GSON.toJson(root);

		if (text.equals(written) && Files.isRegularFile(file)) {
			return;
		}

		try {
			Files.createDirectories(file.getParent());
			// 쓰는 도중 게임이 꺼져도 기존 설정이 깨지지 않도록 임시 파일에 쓴 뒤 바꿔치기한다.
			Path temp = file.resolveSibling(file.getFileName() + ".tmp");
			Files.writeString(temp, text);
			Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
			written = text;
		} catch (Exception e) {
			CafeteriaClient.LOGGER.warn("설정 파일을 저장하지 못했습니다: {}", file, e);
		}
	}
}
