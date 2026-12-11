package io.github.lhj080902.cafeteria.fastpack;

import com.google.common.collect.ImmutableList;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

/**
 * FastPack 의 "서버 팩 순서 변경 허용": 서버 리소스팩을 맨 위에 고정하지 않고 리소스팩 화면에서 내 팩과 순서를 바꿀 수 있게 한다.
 * 서버 팩의 id 는 접속할 때마다 바뀌므로 서버 팩의 자리가 아니라 "서버 팩보다 위에 둔 내 팩"을 기억해 두고, 서버 팩이 다시 들어오면 그 팩들 아래에 놓는다.
 * 서버마다 따로 기억하지 않는다. 목록은 바닐라처럼 앞이 아래, 뒤가 위다.
 *
 * <p>팩 저장소(PackRepository)는 데이터팩에도 쓰이고 서버 스레드에서도 불린다. 그래서 서버 팩이 없는 목록은 설정도 파일도 보지 않고 받은 그대로 돌려주고,
 * 상태는 바뀌지 않는 값을 volatile 필드에 바꿔 끼우는 식으로만 둔다.
 */
public final class ServerPackOrder {
	private static final String ORDER_FILE = "cafeteria-server-pack-order.json";
	private static final Gson GSON = new Gson();
	/** 기억: 서버 팩보다 위에 둔 내 팩의 id (아래에서 위로). 아직 파일을 읽지 않았으면 null. */
	private static volatile List<String> remembered;
	/**
	 * 맨 위가 아닌 자리에 놓아 둔 서버 팩의 id. 스위치를 끈 뒤에 그 팩들을 맨 위로 돌려놓는 데만 쓴다.
	 * 스위치가 켜져 있는 동안 지금 목록의 것으로 통째로 바꿔 끼우고, 꺼져 있는 동안에는 건드리지 않는다
	 * (저장소가 만든 목록이 쓰이지 않고 버려지는 경우가 있어서, 몇 번을 물어도 같은 답이 나와야 한다).
	 */
	private static volatile Set<String> relocated = Set.of();
	/** 지난번에 물어본 뒤로 기억이 바뀐 적이 있는지 (consumeChanged). */
	private static final AtomicBoolean CHANGED = new AtomicBoolean();

	private ServerPackOrder() {
	}

	/** 서버가 보낸 리소스팩인지. 이 출처는 바닐라에서 서버 리소스팩에만 쓰인다. */
	public static boolean isServerPack(Pack pack) {
		return pack.getPackSource() == PackSource.SERVER;
	}

	/**
	 * 옮기는 규칙. 서버 팩들을, above 에 든 내 팩 가운데 가장 아래 것의 바로 아래로 (서로의 순서대로 한 덩어리로) 옮긴 목록을 돌려준다.
	 * 내 팩끼리의 순서는 바꾸지 않는다. 서버 팩이 없거나 above 에 든 팩이 목록에 없으면, 그리고 이미 그 자리면 받은 목록을 그대로 돌려준다 (같은 객체).
	 */
	public static List<Pack> arrange(List<Pack> selected, Set<String> above) {
		if (above.isEmpty() || selected.stream().noneMatch(ServerPackOrder::isServerPack)) {
			return selected;
		}

		List<Pack> arranged = new ArrayList<>(selected);
		arranged.removeIf(ServerPackOrder::isServerPack);
		int lowest = 0;

		while (lowest < arranged.size() && !above.contains(arranged.get(lowest).getId())) {
			lowest++;
		}

		if (lowest == arranged.size()) {
			return selected;
		}

		arranged.addAll(lowest, selected.stream().filter(ServerPackOrder::isServerPack).toList());
		return arranged.equals(selected) ? selected : ImmutableList.copyOf(arranged);
	}

	/**
	 * 기억하는 규칙. 가장 아래 서버 팩보다 위에 있는 내 팩(서버 팩이 아니고 자리가 고정되지 않은 팩)의 id 를 아래에서 위로 돌려준다.
	 * 서버 팩이 맨 위면 빈 목록이다. 목록에 서버 팩이 없으면 값이 없다 (기억을 바꾸지 않는다는 뜻).
	 */
	public static Optional<List<String>> aboveOf(List<Pack> ordered) {
		int lowest = 0;

		while (lowest < ordered.size() && !isServerPack(ordered.get(lowest))) {
			lowest++;
		}

		if (lowest == ordered.size()) {
			return Optional.empty();
		}

		// 1.20.1 의 Pack 에는 selectionConfig 가 없다. 서버 팩이 아닌 팩의 isFixedPosition 은 PackMixin 이 바꾸지 않으므로 그 값이 원래 값이다.
		return Optional.of(ordered.subList(lowest + 1, ordered.size()).stream()
			.filter(pack -> !isServerPack(pack) && !pack.isFixedPosition())
			.map(Pack::getId)
			.toList());
	}

	/** 서버 팩이 맨 위에 있는지: 가장 아래 서버 팩보다 위에 내 팩이 하나도 없다 (aboveOf 가 비었다). 서버 팩이 없어도 참이다. */
	private static boolean serverPacksOnTop(List<Pack> ordered) {
		return aboveOf(ordered).map(List::isEmpty).orElse(true);
	}

	/**
	 * 저장소가 고른 팩 목록을 새로 만들 때마다 부른다 (PackRepositoryMixin). 돌려준 목록이 저장소의 고른 팩이 된다.
	 * <ul>
	 *   <li>서버 팩이 없는 목록: 설정도 파일도 보지 않고 받은 그대로.</li>
	 *   <li>스위치가 켜져 있으면: 기억해 둔 자리로 옮긴다 (arrange). 서버 팩이 맨 위가 아닌 자리에 놓였으면 그 팩들을 적어 둔다.</li>
	 *   <li>꺼져 있으면(모듈이 꺼졌거나 잠긴 것도 포함): 적어 둔 서버 팩이 맨 위가 아닌 자리에 있을 때만 서버 팩들을 맨 위로 돌려놓는다.
	 *       적어 둔 것이 없으면 (한 번도 옮긴 적이 없으면) 받은 그대로라서 바닐라와 완전히 같다.</li>
	 * </ul>
	 */
	public static List<Pack> onRebuild(List<Pack> selected) {
		if (selected.stream().noneMatch(ServerPackOrder::isServerPack)) {
			return selected;
		}

		if (FastPack.serverOrder()) {
			List<Pack> arranged = arrange(selected, Set.copyOf(memory()));
			relocated = serverPacksOnTop(arranged) ? Set.of() : arranged.stream().filter(ServerPackOrder::isServerPack).map(Pack::getId).collect(Collectors.toUnmodifiableSet());
			return arranged;
		}

		Set<String> moved = relocated;

		if (moved.isEmpty() || serverPacksOnTop(selected) || selected.stream().noneMatch(pack -> isServerPack(pack) && moved.contains(pack.getId()))) {
			return selected;
		}

		List<Pack> restored = new ArrayList<>(selected);
		restored.removeIf(ServerPackOrder::isServerPack);
		restored.addAll(selected.stream().filter(ServerPackOrder::isServerPack).toList());
		return ImmutableList.copyOf(restored);
	}

	/**
	 * 저장소에 고른 팩을 새로 정해 줄 때마다 부른다 (PackRepositoryMixin). 리소스팩 화면은 팩을 켜고 끌 때와 완료를 누를 때 이렇게 한다.
	 * 스위치가 켜져 있고 목록에 서버 팩이 있으면, 서버 팩보다 위에 놓인 내 팩을 기억한다 (화면에 보이는 순서가 그대로 기억이 된다).
	 * ids 는 아래에서 위로 적힌 팩 id 이고, available 에 없는 id 는 건너뛴다.
	 */
	public static void onSelect(Map<String, Pack> available, Collection<String> ids) {
		Optional<List<String>> chosen = aboveOf(ids.stream().map(available::get).filter(Objects::nonNull).toList());

		if (chosen.isEmpty() || !FastPack.serverOrder()) {
			return;
		}

		if (remember(chosen.get())) {
			CHANGED.set(true);
			FastPack.log("서버 리소스팩보다 위에 둘 내 팩을 기억했습니다: " + chosen.get());
		}
	}

	/**
	 * 지난번에 물어본 뒤로 기억이 바뀐 적이 있으면 참. 물어보면 지워진다.
	 * 서버 팩의 자리만 바꾸면 설정에 저장하는 팩 목록은 그대로라서, 완료를 눌렀을 때 리소스를 다시 읽을지를 이것으로 안다 (OptionsMixin).
	 */
	public static boolean consumeChanged() {
		return CHANGED.getAndSet(false);
	}

	/** 기억을 돌려준다. 처음 필요할 때 설정 폴더의 기억 파일에서 읽는다. */
	private static List<String> memory() {
		List<String> ids = remembered;

		if (ids == null) {
			synchronized (ServerPackOrder.class) {
				ids = remembered;

				if (ids == null) {
					ids = load(configDir());
					remembered = ids;
				}
			}
		}

		return ids;
	}

	/** 기억이 지금과 다르면 바꾸고 기억 파일에 쓴다. 바꿨으면 true. */
	private static synchronized boolean remember(List<String> ids) {
		if (ids.equals(memory())) {
			return false;
		}

		remembered = List.copyOf(ids);
		save(configDir(), ids);
		return true;
	}

	private static Path configDir() {
		return FabricLoader.getInstance().getConfigDir();
	}

	/** dir 의 기억 파일을 읽는다. 파일이 없으면 빈 목록, 형식이 깨졌으면 로그를 남기고 빈 목록. */
	public static List<String> load(Path dir) {
		Path file = dir.resolve(ORDER_FILE);

		if (!Files.isRegularFile(file)) {
			return List.of();
		}

		try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
			JsonObject root = GSON.fromJson(reader, JsonObject.class);
			JsonElement ids = root == null ? null : root.get("above");
			List<String> loaded = new ArrayList<>();

			if (ids == null || !ids.isJsonArray()) {
				throw new IllegalStateException("\"above\" 목록이 없습니다");
			}

			for (JsonElement id : ids.getAsJsonArray()) {
				if (!id.isJsonPrimitive() || !id.getAsJsonPrimitive().isString()) {
					throw new IllegalStateException("팩 id 가 아닌 값이 있습니다: " + id);
				}

				loaded.add(id.getAsString());
			}

			return List.copyOf(loaded);
		} catch (IOException | RuntimeException e) {
			// 게임이 켜지는 도중에도 읽는 파일이다. 깨진 기억은 없는 것으로 본다.
			FastPack.log("서버 팩 순서 기억 파일(" + ORDER_FILE + ")을 읽지 못해 쓰지 않습니다: " + e);
			return List.of();
		}
	}

	/** dir 의 기억 파일에 쓴다: {"above": ["file/내팩.zip", …]}. */
	public static void save(Path dir, List<String> above) {
		JsonArray ids = new JsonArray();
		above.forEach(ids::add);
		JsonObject root = new JsonObject();
		root.add("above", ids);

		try {
			Files.createDirectories(dir);
			// 쓰는 도중 게임이 꺼져도 기존 기억이 깨지지 않도록 임시 파일에 쓴 뒤 바꿔치기한다.
			Path temp = dir.resolve(ORDER_FILE + ".tmp");
			Files.writeString(temp, GSON.toJson(root), StandardCharsets.UTF_8);
			Files.move(temp, dir.resolve(ORDER_FILE), StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			FastPack.log("서버 팩 순서 기억 파일(" + ORDER_FILE + ")을 쓰지 못했습니다: " + e);
		}
	}
}
