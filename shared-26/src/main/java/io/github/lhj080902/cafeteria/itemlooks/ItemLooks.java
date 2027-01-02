package io.github.lhj080902.cafeteria.itemlooks;

import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.Modules;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.StrictJsonParser;
import net.minecraft.util.Util;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;

import java.io.IOException;
import java.io.Reader;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

/**
 * 아이템 모습 바꾸기에서 게임이 부르는 곳. 게임이 내 아이템의 모습을 고르는 동안에만 아이템의 모델과 번호를 고른 모습의 것으로 읽게 한다
 * (ItemModelResolverMixin 이 감싸고, 번호를 읽는 세 곳의 믹스인이 묻는다). 아이템 자체는 건드리지 않고 서버에도 아무것도 보내지 않는다.
 *
 * <p>resourcesReloading 만 빼고 모두 렌더 스레드에서 부른다.
 */
public final class ItemLooks {
	/** 아이템이 가진 것 가운데 모습을 정하는 것. */
	private record Shape(Identifier model, CustomModelData numbers) {
		LookNumbers lookNumbers() {
			return new LookNumbers(numbers.floats(), numbers.flags(), numbers.strings());
		}
	}

	private static final FileToIdConverter ITEM_FILES = FileToIdConverter.json("items");
	private static final LookFile FILE = new LookFile(FabricLoader.getInstance().getConfigDir().resolve("cafeteria-item-looks.json"));
	/** 번호를 아이템마다 다르게 주는 서버에서도 아래 기억이 끝없이 늘지 않게 한다. */
	private static final int MAX_REMEMBERED = 4096;

	/** 마지막으로 시작한 리소스 다시 읽기. */
	private static volatile CompletableFuture<?> reload = CompletableFuture.completedFuture(null);
	/** 아래 목록을 읽은 것이 어느 다시 읽기의 것인지. */
	private static CompletableFuture<?> readFrom;
	private static CompletableFuture<LookCatalog> reading;
	/** 지금 리소스의 모습들. 아직 읽지 않았으면 null. */
	private static LookCatalog catalog;
	private static String server = "";
	/** 이 서버에서 바꿔 둔 것 (원래 → 바꾼). */
	private static Map<String, String> looks = Map.of();
	/** 이미 찾아본 것 (원래 → 대신 쓸 것). 바꿀 것이 없었으면 비어 있다. */
	private static final Map<Shape, Optional<Shape>> REMEMBERED = new HashMap<>();
	/** 게임이 지금 모습을 고르고 있는 아이템이 대신 쓸 것. 원래대로면 null. */
	private static Shape current;

	private ItemLooks() {
	}

	/** 고를 수 있는 모습의 이름들 (차례대로). 아직 읽지 않았으면 비어 있다. */
	public static List<String> names() {
		return catalog == null ? List.of() : catalog.names();
	}

	// ---- 그릴 때

	/** 게임이 아이템의 모습을 고르기 시작한다. 돌려준 것은 다 고른 다음 end 에 준다 (꾸러미처럼 고르는 도중에 다른 아이템을 또 고르는 것이 있다). */
	public static Object begin(ItemStack item, ItemDisplayContext display, ItemOwner owner) {
		Shape outer = current;
		current = catalog == null || looks.isEmpty() || !Modules.ITEM_LOOKS.isEnabled() || !isMine(item, display, owner) ? null : replacement(item);
		return outer;
	}

	public static void end(Object outer) {
		current = (Shape) outer;
	}

	/** 아이템의 모델(ITEM_MODEL) 대신 쓸 것. */
	public static Object model(Object original) {
		return current == null ? original : current.model;
	}

	/** 아이템의 번호(CUSTOM_MODEL_DATA) 대신 쓸 것. */
	public static Object numbers(Object original) {
		return current == null ? original : current.numbers;
	}

	/** 내가 손에 든 것이거나 내 인벤토리에 있는 것인지. 화면(GUI)에는 상자나 조합법의 것도 그려지므로 같은 물건인지를 본다. */
	private static boolean isMine(ItemStack item, ItemDisplayContext display, ItemOwner owner) {
		LocalPlayer player = Minecraft.getInstance().player;

		if (player == null) {
			return false;
		}

		return switch (display) {
			case FIRST_PERSON_LEFT_HAND, FIRST_PERSON_RIGHT_HAND, THIRD_PERSON_LEFT_HAND, THIRD_PERSON_RIGHT_HAND -> owner == player;
			case GUI -> isInInventory(item, player);
			default -> false;
		};
	}

	private static boolean isInInventory(ItemStack item, LocalPlayer player) {
		Inventory inventory = player.getInventory();

		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			if (inventory.getItem(slot) == item) {
				return true;
			}
		}

		// 핫바 빠른 변경이 미끄러뜨리는 것은 복사본이다.
		for (int column = 0; column < Inventory.getSelectionSize(); column++) {
			if (Modules.HOTBAR_CYCLE.previousStack(column) == item) {
				return true;
			}
		}

		return player.containerMenu.getCarried() == item;
	}

	private static Shape replacement(ItemStack item) {
		Shape original = shapeOf(item);

		if (original == null) {
			return null;
		}

		if (REMEMBERED.size() >= MAX_REMEMBERED) {
			REMEMBERED.clear();
		}

		return REMEMBERED.computeIfAbsent(original, ItemLooks::findReplacement).orElse(null);
	}

	private static Optional<Shape> findReplacement(Shape original) {
		String name = nameOf(original);
		String target = name == null ? null : LookStates.target(name, looks, ItemLooks::exists);
		LookCatalog.Look look = target == null ? null : catalog.find(target, original.model.toString());

		if (look == null) {
			return Optional.empty();
		}

		// 색(염색, 등급)은 넣지 않는다. 모델에 색을 입히는 곳은 여기를 거치지 않고 아이템이 가진 것을 그대로 읽는다.
		LookNumbers numbers = look.numbers();
		return Optional.of(new Shape(Identifier.parse(look.file()), new CustomModelData(numbers.floats(), numbers.flags(), numbers.strings(), List.of())));
	}

	private static Shape shapeOf(ItemStack item) {
		Identifier model = item.get(DataComponents.ITEM_MODEL);
		return model == null ? null : new Shape(model, item.getOrDefault(DataComponents.CUSTOM_MODEL_DATA, CustomModelData.EMPTY));
	}

	private static String nameOf(Shape shape) {
		return catalog.nameOf(shape.model.toString(), shape.lookNumbers());
	}

	private static boolean exists(String name) {
		return catalog.find(name, null) != null;
	}

	// ---- 읽기

	/** 리소스를 다시 읽기 시작했다. 다 읽을 때까지는 원래 모습으로 둔다. 어느 스레드에서나 불러도 된다. */
	public static void resourcesReloading(CompletableFuture<?> done) {
		reload = done;
	}

	/** 켜 두었고 월드에 있으면, 이 서버에서 바꿔 둔 것과 지금 리소스의 모습들을 준비한다. */
	public static void tick(Minecraft minecraft) {
		CompletableFuture<?> latest = reload;

		if (readFrom != latest) {
			readFrom = latest;
			reading = null;
			catalog = null;
			REMEMBERED.clear();
		}

		if (!Modules.ITEM_LOOKS.isEnabled() || minecraft.player == null) {
			return;
		}

		String address = serverKey(minecraft.getCurrentServer());

		if (!address.equals(server)) {
			server = address;
			setLooks(FILE.looks(server));
		}

		if (catalog == null && reading == null && latest.isDone()) {
			reading = read(minecraft.getResourceManager());
		}

		if (reading != null && reading.isDone()) {
			catalog = reading.join();
			reading = null;
		}
	}

	/** 바꿔 둔 것을 적어 두는 이름. 싱글 월드는 모두 하나로 친다. */
	private static String serverKey(ServerData server) {
		if (server == null) {
			return "singleplayer";
		}

		ServerAddress address = ServerAddress.parseString(server.ip);
		return address.getHost().toLowerCase(Locale.ROOT) + ":" + address.getPort();
	}

	private static void setLooks(Map<String, String> changed) {
		looks = Map.copyOf(changed);
		REMEMBERED.clear();
	}

	/**
	 * 아이템 파일을 모두 읽는다. 목록은 여기서(렌더 스레드) 만들고 내용만 다른 스레드에서 읽는다:
	 * 리소스를 다시 읽기 시작하면 게임이 팩을 닫는데, 닫힌 팩에 목록을 물으면 팩 파일을 다시 열고는 닫지 않는다.
	 */
	private static CompletableFuture<LookCatalog> read(ResourceManager resources) {
		Map<Identifier, Resource> files = ITEM_FILES.listMatchingResources(resources);
		return CompletableFuture.supplyAsync(() -> parse(files), Util.backgroundExecutor()).exceptionally(e -> {
			CafeteriaClient.LOGGER.warn("[모습 바꾸기] 리소스팩에서 아이템의 모습을 읽지 못했습니다", e);
			return LookCatalog.of(Map.of(), Set.of());
		});
	}

	private static LookCatalog parse(Map<Identifier, Resource> files) {
		Map<String, LookTree> trees = new HashMap<>();
		Set<String> serverFiles = new HashSet<>();
		files.forEach((path, resource) -> {
			String file = ITEM_FILES.fileToId(path).toString();

			try (Reader reader = resource.openAsReader()) {
				trees.put(file, LookTree.parse(StrictJsonParser.parse(reader).getAsJsonObject()));

				// 월드에 든 팩도 이 이름을 받는다.
				if (resource.sourcePackId().startsWith("server/")) {
					serverFiles.add(file);
				}
			} catch (Exception e) {
				// 게임도 읽지 못한 파일이거나(까닭은 게임이 로그에 남겼다) 그사이 팩이 닫혔다(그러면 이 목록은 버려진다).
			}
		});
		return LookCatalog.of(trees, serverFiles);
	}

	// ---- 명령어

	/** 손에 든 아이템의 모습을 바꾼다. 돌려주는 것은 채팅에 보일 답이다. */
	static Component set(String typed) {
		return withHeld(name -> {
			String chosen = LookCatalog.typed(typed);

			if (chosen.equals(name)) {
				return resetLook(name);
			}

			return exists(chosen) ? change(name, chosen, message("changed", name, chosen)) : failure("unknown", chosen);
		});
	}

	/** 손에 든 아이템을 원래 모습으로 되돌린다. */
	static Component reset() {
		return withHeld(ItemLooks::resetLook);
	}

	static Component info() {
		return withHeld(name -> {
			String target = LookStates.target(name, looks, ItemLooks::exists);

			if (target == null) {
				return message("info", name);
			}

			return exists(target) ? message("info_changed", target, name) : message("missing", name, target);
		});
	}

	/** 손에 든 아이템의 원래 모습 이름으로 답을 만든다. 할 수 없으면 답은 그 까닭이다. */
	private static Component withHeld(Function<String, Component> answer) {
		LocalPlayer player = Minecraft.getInstance().player;
		ItemStack held = player.getMainHandItem().isEmpty() ? player.getOffhandItem() : player.getMainHandItem();

		if (!Modules.ITEM_LOOKS.isEnabled()) {
			return failure("off");
		}

		if (held.isEmpty()) {
			return failure("empty_hand");
		}

		if (catalog == null) {
			return failure("loading");
		}

		if (catalog.names().isEmpty()) {
			return failure("none");
		}

		Shape shape = shapeOf(held);
		String name = shape == null ? null : nameOf(shape);
		return name == null ? failure("unnamed") : answer.apply(name);
	}

	private static Component resetLook(String name) {
		boolean changed = !LookStates.change(looks, name, null, ItemLooks::exists).equals(looks);
		return changed ? change(name, null, message("reset", name)) : failure("not_changed", name);
	}

	private static Component change(String name, String chosen, Component done) {
		setLooks(LookStates.change(looks, name, chosen, ItemLooks::exists));

		try {
			FILE.set(server, looks);
			return done;
		} catch (IOException e) {
			CafeteriaClient.LOGGER.warn("[모습 바꾸기] 바꾼 모습을 저장하지 못했습니다", e);
			return failure("not_saved");
		}
	}

	private static MutableComponent message(String key, Object... args) {
		return Component.translatable("cafeteria.looks." + key, args);
	}

	private static Component failure(String key, Object... args) {
		return message(key, args).withStyle(ChatFormatting.RED);
	}
}
