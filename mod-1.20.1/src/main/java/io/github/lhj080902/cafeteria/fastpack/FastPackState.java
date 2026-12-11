package io.github.lhj080902.cafeteria.fastpack;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.UUID;

/**
 * "마지막으로 적용한 서버 팩"을 설정 폴더에 적어 두고, 게임을 다시 켤 때 미리 불러오는 데 쓴다.
 *
 * <p>폴더를 받는 형태는 그 폴더에서 읽고 쓰기만 한다. 인수 없는 형태는 설정 폴더를 쓰고, 해도 되는지를 먼저 본다:
 * 읽기와 쓰기는 "게임을 다시 켜도 유지"가 동작할 때만, 지우기는 잠겨 있지 않을 때만 한다 (독립 FastPack 모드도 같은 이름의 기록 파일을 쓰므로, 잠겨 있을 때는 손대지 않는다).
 */
public final class FastPackState {
	private static final String STATE_FILE = "fastpack-lastpack.properties";
	/**
	 * 미리 불러오기를 시작했다는 표지. 기록을 돌려줄 때 만들고 게임이 다 켜지면 지운다.
	 * 게임을 켤 때 이 파일이 남아 있으면 지난번에 미리 불러오다가 게임이 끝까지 켜지지 못한 것이므로, 같은 팩을 또 불러와 똑같이 죽는 일이 없게 기록을 버린다.
	 */
	private static final String MARKER_FILE = "cafeteria-fastpack-loading";

	public record Entry(UUID id, Path path) {
	}

	public record Saved(String server, List<Entry> packs) {
	}

	private FastPackState() {
	}

	private static Path configDir() {
		return FabricLoader.getInstance().getConfigDir();
	}

	/** 게임이 받은 서버 팩을 두는 곳 (게임 폴더의 server-resource-packs, 1.20.1 의 바닐라 폴더). 기록에 적힌 경로는 이 아래여야 한다. */
	private static Path serverPacksDir() {
		return FabricLoader.getInstance().getGameDir().resolve("server-resource-packs").toAbsolutePath().normalize();
	}

	/** 게임을 켤 때 한 번 부른다: 미리 불러올 마지막 서버 팩. 없거나 "게임을 다시 켜도 유지"가 동작하지 않으면 null. */
	public static Saved load() {
		return FastPack.restart() ? load(configDir()) : null;
	}

	/**
	 * 미리 불러올 마지막 서버 팩을 읽는다. 돌려줄 것이 있으면 표지를 만든 뒤 돌려준다.
	 * 표지가 이미 있으면(지난번에 미리 불러오다 게임이 끝까지 켜지지 못했다) 기록과 표지를 지우고 null 을 돌려준다.
	 */
	public static Saved load(Path dir) {
		Path marker = dir.resolve(MARKER_FILE);

		if (Files.exists(marker)) {
			FastPack.log("지난번에 서버 리소스팩을 미리 불러오다가 게임이 다 켜지지 못했습니다. 이번에는 미리 불러오지 않고 그 기록을 지웁니다");
			clear(dir);
			delete(marker);
			return null;
		}

		Saved saved = read(dir.resolve(STATE_FILE));

		if (saved == null) {
			return null;
		}

		try {
			Files.createFile(marker);
		} catch (IOException e) {
			// 표지를 남기지 못하면 미리 불러온 팩 때문에 게임이 죽었을 때 다음에도 똑같이 죽는다. 그럴 바에는 미리 불러오지 않는다.
			FastPack.log("미리 불러오기 표지를 만들지 못해 지난번 서버 팩을 미리 불러오지 않습니다: " + e);
			return null;
		}

		return saved;
	}

	private static Saved read(Path file) {
		if (!Files.isRegularFile(file)) {
			return null;
		}

		Properties properties = new Properties();

		try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
			properties.load(reader);
		} catch (IOException | IllegalArgumentException e) {
			// 형식이 깨진 기록(잘못된 유니코드 표기 등)은 없는 것으로 본다.
			FastPack.log("마지막 서버 팩 기록을 읽지 못해 쓰지 않습니다: " + e);
			return null;
		}

		String server = properties.getProperty("server");
		int count;

		try {
			count = Integer.parseInt(properties.getProperty("count", "0"));
		} catch (NumberFormatException e) {
			return null;
		}

		if (server == null || count <= 0) {
			return null;
		}

		List<Entry> packs = new ArrayList<>();
		Path serverPacks = serverPacksDir();

		for (int i = 0; i < count; i++) {
			String id = properties.getProperty("pack." + i + ".id");
			String path = properties.getProperty("pack." + i + ".path");

			if (id == null || path == null) {
				return null;
			}

			try {
				Path normalized = Path.of(path).toAbsolutePath().normalize();

				// 게임이 받아 둔 팩이 아닌 파일은 팩으로 올리지 않는다 (손으로 고친 기록이 아무 파일이나 가리킬 수 있다).
				if (!normalized.startsWith(serverPacks)) {
					FastPack.log("마지막 서버 팩 기록에 받은 팩 폴더(server-resource-packs) 밖의 경로가 있어 그 기록을 쓰지 않습니다");
					return null;
				}

				packs.add(new Entry(UUID.fromString(id), normalized));
			} catch (Exception e) {
				return null;
			}
		}

		return new Saved(server, packs);
	}

	/** 마지막 서버 팩을 적어 둔다. "게임을 다시 켜도 유지"가 동작하지 않으면 아무것도 하지 않는다. */
	public static void save(Saved saved) {
		if (FastPack.restart()) {
			save(configDir(), saved);
		}
	}

	public static void save(Path dir, Saved saved) {
		Properties properties = new Properties();
		properties.setProperty("server", saved.server());
		properties.setProperty("count", String.valueOf(saved.packs().size()));

		for (int i = 0; i < saved.packs().size(); i++) {
			properties.setProperty("pack." + i + ".id", saved.packs().get(i).id().toString());
			properties.setProperty("pack." + i + ".path", saved.packs().get(i).path().toAbsolutePath().normalize().toString());
		}

		try {
			Files.createDirectories(dir);

			try (Writer writer = Files.newBufferedWriter(dir.resolve(STATE_FILE), StandardCharsets.UTF_8)) {
				properties.store(writer, "Cafeteria FastPack: 마지막으로 적용한 서버 리소스팩 (자동 생성)");
			}
		} catch (IOException e) {
			FastPack.log("마지막 서버 팩 기록을 쓰지 못했습니다: " + e);
		}
	}

	/** 적어 둔 마지막 서버 팩을 지운다. 잠겨 있으면 아무것도 하지 않는다. */
	public static void clear() {
		if (!FastPack.standalonePresent()) {
			clear(configDir());
		}
	}

	public static void clear(Path dir) {
		delete(dir.resolve(STATE_FILE));
	}

	/** 게임이 다 켜졌다: 미리 불러오기 표지를 지운다. 잠겨 있으면 아무것도 하지 않는다. */
	public static void startupFinished() {
		if (!FastPack.standalonePresent()) {
			startupFinished(configDir());
		}
	}

	public static void startupFinished(Path dir) {
		delete(dir.resolve(MARKER_FILE));
	}

	private static void delete(Path file) {
		try {
			Files.deleteIfExists(file);
		} catch (IOException e) {
			FastPack.log("FastPack 파일(" + file.getFileName() + ")을 지우지 못했습니다: " + e);
		}
	}
}
