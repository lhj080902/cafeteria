package io.github.lhj080902.cafeteria.test;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.font.GlyphInfo;
import com.mojang.blaze3d.font.GlyphProvider;
import com.mojang.blaze3d.font.SpaceProvider;
import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.gui.Motion;
import io.github.lhj080902.cafeteria.pack.PackLoading;
import io.github.lhj080902.cafeteria.pack.ZipEntryIndex;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.IntIterator;
import it.unimi.dsi.fastutil.ints.IntList;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.ints.IntSets;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.font.AllMissingGlyphProvider;
import net.minecraft.client.gui.font.FontManager;
import net.minecraft.client.gui.font.FontOption;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.client.gui.font.glyphs.SpecialGlyphs;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackCompatibility;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.util.Mth;
import net.minecraft.world.flag.FeatureFlagSet;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * 리소스팩을 빨리 읽는 길(pack 패키지)의 검사: 바닐라와 같은 결과를 내는지, 그리고 정말 덜 훑는지.
 *
 * <p>걸린 시간은 PC 마다 달라서 단정하지 않는다. 대신 zip 전체를 훑은 횟수, 색인을 만든 횟수, 빠른 길로 고른 글꼴 수를 센다.
 * 쓰는 팩은 모두 이 검사가 만든다.
 */
public class PackLoadingTest implements FabricClientGameTest {
	private static final String NAMESPACE = "cafeteria_pack_test";
	private static final String PACK_FILE = "cafeteria-pack-test.zip";
	private static final String PACK_ID = "file/" + PACK_FILE;
	private static final int TIMEOUT_TICKS = 20 * 120;
	/** 글꼴 검사에 쓰는 TTF. 팩에 넣을 글꼴을 저장소에 두지 않고 설치된 것을 쓴다 (워크플로가 fonts-dejavu-core 를 설치한다). */
	private static final List<Path> TTF_FILES = List.of(
			Path.of("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"),
			Path.of("C:/Windows/Fonts/arial.ttf"));

	@Override
	public void runTest(ClientGameTestContext context) {
		// 게임 테스트는 화면의 움직임을 끈 채로 돈다 (움직임은 testMotion 만 켜고 잰다).
		Motion.setEnabled(false);

		// 서버 리소스팩 테스트만 돌리라고 요청받았으면 건너뛴다.
		if (ServerResourcePackTest.requested()) {
			return;
		}

		try {
			testListing();
			testSharedIndex();
			testUnknownProvider(context);
			testReload(context);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 리소스팩 읽기 검사를 통과했습니다");
	}

	/** 이름이 까다로운 zip 에서도 네임스페이스와 폴더 목록이 바닐라와 같다. zip 은 한 번만 훑고, 묻는 만큼 다시 훑지 않는다. */
	private static void testListing() throws IOException {
		Path zip = Files.createTempFile("cafeteria-pack-test", ".zip");

		try {
			writeTrickyZip(zip);

			for (boolean overlays : new boolean[] {false, true}) {
				String name = overlays ? "오버레이 둘이 있는 zip" : "zip";
				int indexes = PackLoading.zipIndexes();
				int scans = PackLoading.zipScans();
				List<String> fast = listEverything(zip, overlays);
				check(PackLoading.zipScans() == scans, name + " 을 빠른 길로 읽는데 zip 전체를 " + (PackLoading.zipScans() - scans) + "번 훑었습니다");
				check(PackLoading.zipIndexes() == indexes + 1, name + " 하나에 색인을 " + (PackLoading.zipIndexes() - indexes) + "번 만들었습니다");

				List<String> vanilla;
				PackLoading.setVanilla(true);

				try {
					vanilla = listEverything(zip, overlays);
				} finally {
					PackLoading.setVanilla(false);
				}

				check(PackLoading.zipIndexes() == indexes + 1, "바닐라대로 읽는데 색인을 만들었습니다");
				check(PackLoading.zipScans() > scans, "바닐라대로 읽는데 zip 전체를 훑지 않았습니다");
				checkSame(name, vanilla, fast);
			}
		} finally {
			Files.deleteIfExists(zip);
		}
	}

	/** 게임은 여러 스레드에서 한꺼번에 묻는다. 그래도 색인은 zip 하나에 하나다. */
	private static void testSharedIndex() throws IOException {
		Path zip = Files.createTempFile("cafeteria-pack-test", ".zip");

		try {
			writeTrickyZip(zip);

			try (ZipFile file = new ZipFile(zip.toFile())) {
				int indexes = PackLoading.zipIndexes();
				long found = IntStream.range(0, 64).parallel()
						.filter(i -> "assets/pack_a/font/default.json".equals(ZipEntryIndex.startingWith(file, "assets/pack_a/font/").nextElement().getName()))
						.count();
				check(found == 64, "여러 스레드에서 물은 64번 가운데 " + found + "번만 맞게 찾았습니다");
				check(PackLoading.zipIndexes() == indexes + 1, "여러 스레드에서 물었더니 색인을 " + (PackLoading.zipIndexes() - indexes) + "번 만들었습니다");
			}
		} finally {
			Files.deleteIfExists(zip);
		}
	}

	/** 다른 모드의 글꼴 공급자가 섞여 있으면 바닐라대로 고른다. 자기가 가졌다고 하지 않은 글자에도 답할 수 있어서다. */
	private static void testUnknownProvider(ClientGameTestContext context) {
		context.runOnClient(minecraft -> {
			GlyphProvider wide = new SpaceProvider(Map.of((int) 'y', 9.0F));
			GlyphProvider narrow = new SpaceProvider(Map.of((int) 'y', 5.0F));
			GlyphProvider unknown = new GlyphProvider() {
				@Override
				public GlyphInfo getGlyph(int codepoint) {
					return narrow.getGlyph(codepoint);
				}

				@Override
				public IntSet getSupportedGlyphs() {
					return IntSets.EMPTY_SET;
				}
			};
			List<GlyphProvider.Conditional> providers = Stream.of(unknown, wide, new AllMissingGlyphProvider())
					.map(provider -> new GlyphProvider.Conditional(provider, FontOption.Filter.ALWAYS_PASS)).toList();

			try (FontSet fontSet = new FontSet(minecraft.getTextureManager(), id("unknown"))) {
				int fonts = PackLoading.fonts();
				fontSet.reload(providers, Set.of());
				check(PackLoading.fonts() == fonts, "모르는 공급자가 섞인 글꼴을 빠른 길로 골랐습니다");
				Selection expected = new Selection(List.of(unknown), Map.of(5, List.of((int) 'y')));
				check(current(fontSet).equals(expected), "모르는 공급자가 섞인 글꼴: " + current(fontSet) + ", 기대 " + expected);
			}
		});
	}

	/** 진짜 다시 읽기: 팩을 켜고 끄면서 덜 훑는지, 글꼴이 바닐라와 같은지, 뺀 뒤에 블록 아틀라스가 처음 크기로 돌아오는지 본다. */
	private static void testReload(ClientGameTestContext context) throws IOException {
		Path pack = context.computeOnClient(Minecraft::getResourcePackDirectory).resolve(PACK_FILE);
		int[] before = context.computeOnClient(PackLoadingTest::blockAtlasSize);

		try {
			writePack(pack);

			// 두 번째는 같은 파일을 새로 연 것이다. 닫힌 zip 의 색인을 다시 쓰지 않고 새로 하나 만든다.
			for (int round = 1; round <= 2; round++) {
				String name = round + "번째로 켠 팩";
				setPack(context, true);
				check(PackLoading.zipIndexes() == 1, name + ": zip 하나를 읽는데 색인을 " + PackLoading.zipIndexes() + "번 만들었습니다");
				check(PackLoading.zipScans() == 0, name + ": zip 전체를 " + PackLoading.zipScans() + "번 훑었습니다");
				check(PackLoading.lastSeconds() > 0.0, name + ": 걸린 시간이 " + PackLoading.lastSeconds() + "초입니다");
				int[] bigger = context.computeOnClient(PackLoadingTest::blockAtlasSize);
				check(bigger[0] * bigger[1] > before[0] * before[1], name + ": 큰 텍스처를 넣었는데 블록 아틀라스가 커지지 않았습니다 (" + size(before) + " -> " + size(bigger) + ")");

				if (round == 1) {
					testFonts(context);
				}

				setPack(context, false);
				check(PackLoading.zipIndexes() == 0 && PackLoading.zipScans() == 0, name + "을 뺐는데 zip 을 읽었습니다");
				int[] after = context.computeOnClient(PackLoadingTest::blockAtlasSize);
				check(Arrays.equals(before, after), name + "을 뺐는데 블록 아틀라스가 처음 크기로 돌아오지 않았습니다 (" + size(before) + " -> " + size(bigger) + " -> " + size(after) + ")");
			}
		} finally {
			Files.deleteIfExists(pack);
		}
	}

	/** 글꼴마다, 글꼴 선택지(균일 글꼴, 일본어 자형)의 모든 조합에서 쓰는 공급자와 너비별 글자가 바닐라와 같다. */
	private static void testFonts(ClientGameTestContext context) {
		context.runOnClient(minecraft -> {
			Map<ResourceLocation, FontSet> fontSets = fontSets(minecraft);
			check(fontSets.containsKey(id("mixed")), "검사용 글꼴이 올라오지 않았습니다: " + fontSets.keySet());
			// 글꼴마다 미리 불러올 때 한 번, 고를 때 한 번.
			check(PackLoading.fonts() >= 2 * fontSets.size(), "글꼴 " + fontSets.size() + "개를 읽는데 빠른 길을 " + PackLoading.fonts() + "번만 썼습니다");

			for (boolean vanilla : new boolean[] {false, true}) {
				PackLoading.setVanilla(vanilla);

				try {
					for (Set<FontOption> options : List.of(Set.<FontOption>of(), Set.of(FontOption.UNIFORM), Set.of(FontOption.JAPANESE_VARIANTS), Set.of(FontOption.values()))) {
						fontSets.forEach((name, fontSet) -> {
							Selection expected = vanillaSelection(allProviders(fontSet), options);
							int fonts = PackLoading.fonts();
							fontSet.reload(options);
							check(PackLoading.fonts() == (vanilla ? fonts : fonts + 1), name + ": 빠른 길을 " + (PackLoading.fonts() - fonts) + "번 썼습니다 (바닐라 스위치 " + vanilla + ")");
							checkSame(name + " " + options, expected, current(fontSet));
						});
					}
				} finally {
					PackLoading.setVanilla(false);
				}
			}

			Selection mixed = vanillaSelection(allProviders(fontSets.get(id("mixed"))), Set.of());
			int all = allProviders(fontSets.get(id("mixed"))).size();
			// 검사용 글꼴이 정말 까다로운지: 가려져서 안 쓰이는 공급자도, 같은 공급자가 두 번 든 것도 있어야 한다.
			check(all > 220 && mixed.providers().size() < all - 10, "검사용 글꼴의 공급자 " + all + "개 가운데 " + mixed.providers().size() + "개가 쓰입니다");
			check(new HashSet<>(mixed.providers()).size() < mixed.providers().size(), "검사용 글꼴에 두 번 든 공급자가 없습니다");
			fontManager(minecraft).updateOptions(minecraft.options);
		});
	}

	private record Selection(List<GlyphProvider> providers, Map<Integer, List<Integer>> byWidth) {
	}

	/** 견줄 기준: 바닐라 FontSet 의 공급자 고르기를 그대로 옮긴 것. 너비별 글자는 차례가 뜻이 없어서(아무거나 하나 뽑는 데 쓴다) 정렬해 둔다. */
	private static Selection vanillaSelection(List<GlyphProvider.Conditional> all, Set<FontOption> options) {
		IntSet codepoints = new IntOpenHashSet();
		List<GlyphProvider> candidates = new ArrayList<>();

		for (GlyphProvider.Conditional conditional : all) {
			if (conditional.filter().apply(options)) {
				candidates.add(conditional.provider());
				codepoints.addAll(conditional.provider().getSupportedGlyphs());
			}
		}

		Set<GlyphProvider> used = new HashSet<>();
		Map<Integer, List<Integer>> byWidth = new TreeMap<>();

		for (IntIterator iterator = codepoints.iterator(); iterator.hasNext(); ) {
			int codepoint = iterator.nextInt();

			for (GlyphProvider provider : candidates) {
				GlyphInfo info = provider.getGlyph(codepoint);

				if (info != null) {
					used.add(provider);

					if (info != SpecialGlyphs.MISSING) {
						byWidth.computeIfAbsent(Mth.ceil(info.getAdvance(false)), width -> new ArrayList<>()).add(codepoint);
					}

					break;
				}
			}
		}

		byWidth.values().forEach(Collections::sort);
		return new Selection(candidates.stream().filter(used::contains).toList(), byWidth);
	}

	/** 글꼴이 지금 쓰고 있는 것. 배포 환경에서는 필드 이름이 바뀌어 있어서 형식과 내용으로 찾는다. */
	private static Selection current(FontSet fontSet) {
		Map<Integer, List<Integer>> byWidth = new TreeMap<>();

		for (Map.Entry<?, ?> entry : ((Map<?, ?>) fields(fontSet, Int2ObjectMap.class).getFirst()).entrySet()) {
			List<Integer> codepoints = new ArrayList<>((IntList) entry.getValue());
			Collections.sort(codepoints);
			byWidth.put((Integer) entry.getKey(), codepoints);
		}

		return new Selection(listOf(fontSet, GlyphProvider.class), byWidth);
	}

	private static List<GlyphProvider.Conditional> allProviders(FontSet fontSet) {
		return listOf(fontSet, GlyphProvider.Conditional.class);
	}

	private static <T> List<T> listOf(FontSet fontSet, Class<T> element) {
		for (Object value : fields(fontSet, List.class)) {
			List<?> list = (List<?>) value;

			if (!list.isEmpty() && element.isInstance(list.getFirst())) {
				return list.stream().map(element::cast).toList();
			}
		}

		return List.of();
	}

	private static FontManager fontManager(Minecraft minecraft) {
		return (FontManager) fields(minecraft, FontManager.class).getFirst();
	}

	@SuppressWarnings("unchecked")
	private static Map<ResourceLocation, FontSet> fontSets(Minecraft minecraft) {
		return new TreeMap<>((Map<ResourceLocation, FontSet>) fields(fontManager(minecraft), Map.class).getFirst());
	}

	/** 그 형식으로 선언된 필드의 값들. */
	private static List<Object> fields(Object owner, Class<?> type) {
		List<Object> values = new ArrayList<>();

		try {
			for (Class<?> c = owner.getClass(); c != Object.class; c = c.getSuperclass()) {
				for (Field field : c.getDeclaredFields()) {
					if (field.getType() == type && !java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
						field.setAccessible(true);
						values.add(field.get(owner));
					}
				}
			}
		} catch (IllegalAccessException e) {
			throw new AssertionError(e);
		}

		check(!values.isEmpty(), owner.getClass() + " 에 " + type + " 필드가 없습니다");
		return values;
	}

	private static int[] blockAtlasSize(Minecraft minecraft) {
		TextureAtlasSprite sprite = minecraft.getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(ResourceLocation.withDefaultNamespace("block/stone"));
		return new int[] {
				Math.round(sprite.contents().width() / (sprite.getU1() - sprite.getU0())),
				Math.round(sprite.contents().height() / (sprite.getV1() - sprite.getV0()))
		};
	}

	private static String size(int[] size) {
		return size[0] + "x" + size[1];
	}

	/** 검사용 팩을 켜거나 끄고 리소스를 다시 읽는다. */
	private static void setPack(ClientGameTestContext context, boolean on) {
		CompletableFuture<Void> done = context.computeOnClient(minecraft -> {
			PackRepository repository = minecraft.getResourcePackRepository();
			repository.reload();
			List<String> selected = new ArrayList<>(repository.getSelectedIds());
			selected.remove(PACK_ID);

			if (on) {
				check(repository.isAvailable(PACK_ID), "검사용 팩이 목록에 없습니다: " + repository.getAvailableIds());
				selected.add(PACK_ID);
			}

			repository.setSelected(selected);
			return minecraft.reloadResourcePacks();
		});
		context.waitFor(minecraft -> done.isDone() && minecraft.getOverlay() == null, TIMEOUT_TICKS);
		check(context.computeOnClient(minecraft -> minecraft.getResourcePackRepository().getSelectedIds().contains(PACK_ID)) == on, "검사용 팩이 " + (on ? "켜지지" : "꺼지지") + " 않았습니다");
	}

	/** 팩 하나에 물을 수 있는 것을 다 묻고 답을 줄로 적는다 (네임스페이스, 폴더마다 나온 위치와 내용). */
	private static List<String> listEverything(Path zip, boolean overlays) throws IOException {
		PackLocationInfo location = new PackLocationInfo("cafeteria-pack-test", Component.literal("test"), PackSource.DEFAULT, Optional.empty());
		FilePackResources.FileResourcesSupplier supplier = new FilePackResources.FileResourcesSupplier(zip);
		Pack.Metadata metadata = new Pack.Metadata(Component.literal("test"), PackCompatibility.COMPATIBLE, FeatureFlagSet.of(), List.of("overlay_a", "overlay_b"));
		List<String> lines = new ArrayList<>();
		List<Map.Entry<String, IoSupplier<InputStream>>> contents = new ArrayList<>();

		try (PackResources pack = overlays ? supplier.openFull(location, metadata) : supplier.openPrimary(location)) {
			for (PackType type : PackType.values()) {
				Set<String> namespaces = new TreeSet<>(pack.getNamespaces(type));
				lines.add(type + " 네임스페이스 " + namespaces);
				namespaces.addAll(List.of("missing", "pack"));

				for (String namespace : namespaces) {
					for (String folder : List.of("textures", "textures/block", "textures/bloc", "textures/block.png", "textures2", "textures-x", "lang", "font", "recipe", "")) {
						pack.listResources(type, namespace, folder, (found, content) -> contents.add(Map.entry(type + " " + namespace + " [" + folder + "] " + found, content)));
					}
				}
			}

			// 내용은 게임처럼 목록을 다 만든 다음에 읽는다. 이름이 같은 항목이 둘이면 zip 은 방금 훑은 쪽의 내용을 줄 때가 있어서, 훑는 도중에 읽으면 훑는 차례에 따라 달라진다.
			for (Map.Entry<String, IoSupplier<InputStream>> content : contents) {
				try (InputStream in = content.getValue().get()) {
					lines.add(content.getKey() + " = " + new String(in.readAllBytes(), StandardCharsets.UTF_8));
				}
			}
		}

		Collections.sort(lines);
		return lines;
	}

	/** 실제 팩에서 본 것과, 목록을 정렬하거나 앞부분으로 자를 때 틀리기 쉬운 이름들. 파일마다 내용이 다르다. */
	private static void writeTrickyZip(Path zip) throws IOException {
		List<String> names = List.of(
				"pack.mcmeta",
				"assets/pack_b/textures/z.png",
				"assets/pack_b/textures/a.png",
				// 폴더 항목
				"assets/", "assets/pack_b/", "assets/pack_b/textures/",
				// '/' 앞뒤로 정렬되는 글자('-', '.', '0')가 폴더 이름 바로 뒤에 온다
				"assets/pack_a/textures/block/stone.png",
				"assets/pack_a/textures/block-2/stone.png",
				"assets/pack_a/textures/block.png",
				"assets/pack_a/textures/block0.png",
				"assets/pack_a/textures2/stone.png",
				"assets/pack_a/textures-x/stone.png",
				"assets/pack_a/textures.txt",
				// 보호된 팩이 쓰는 가짜 폴더 (이름이 '/' 로 끝나지만 내용이 있다)
				"assets/pack_a/textures/fake.png/",
				// 이름이 같은 항목 둘 (아래에서 same_2 를 same_1 로 고친다)
				"assets/pack_a/textures/same_1.png", "assets/pack_a/textures/same_2.png",
				// 게임이 받지 않는 이름
				"assets/pack_a/textures/Upper.png", "assets/pack_a/textures/한글.png", "assets/Pack_C/textures/a.png",
				"assets/pack_a/lang/ko_kr.json", "assets/pack_a/font/default.json", "assets/pack_a/sounds.json",
				"assets/pack-d/textures/a.png", "assets/pack_a2/textures/a.png", "assets/pack/textures/a.png",
				"assets/loose.txt", "assets/.mcassetsroot",
				"data/pack_a/recipe/a.json", "data/pack_e/recipe/a.json",
				"assetsx/pack_x/textures/a.png", "asset/pack_y/textures/a.png",
				"overlay_a/assets/pack_a/textures/a.png", "overlay_a/assets/pack_o/textures/o.png",
				"overlay_b/assets/pack_a/textures/block/stone.png", "overlay_b/data/pack_e/recipe/a.json",
				"overlay_aa/assets/pack_z/textures/a.png");
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();

		try (ZipOutputStream out = new ZipOutputStream(bytes)) {
			for (int i = 0; i < names.size(); i++) {
				out.putNextEntry(new ZipEntry(names.get(i)));
				out.write(("content " + i).getBytes(StandardCharsets.UTF_8));
				out.closeEntry();
			}
		}

		// ZipOutputStream 은 같은 이름을 두 번 쓰지 못한다. 길이가 같은 이름으로 쓴 뒤 파일 안의 이름을 바꾼다 (ISO_8859_1 은 바이트를 그대로 옮긴다).
		String raw = bytes.toString(StandardCharsets.ISO_8859_1).replace("same_2.png", "same_1.png");
		Files.write(zip, raw.getBytes(StandardCharsets.ISO_8859_1));
	}

	/** 켜고 끄며 다시 읽을 팩: 블록 아틀라스를 키우는 큰 텍스처와, 공급자가 많고 글자가 서로 겹치는 글꼴. */
	private static void writePack(Path zip) throws IOException {
		Path ttf = TTF_FILES.stream().filter(Files::isRegularFile).findFirst().orElseThrow(() -> new AssertionError("검사에 쓸 TTF 글꼴이 없습니다: " + TTF_FILES));

		try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip))) {
			JsonObject pack = new JsonObject();
			pack.addProperty("pack_format", SharedConstants.getCurrentVersion().getPackVersion(PackType.CLIENT_RESOURCES));
			pack.addProperty("description", "Cafeteria pack loading test");
			JsonObject mcmeta = new JsonObject();
			mcmeta.add("pack", pack);
			add(out, "pack.mcmeta", mcmeta.toString().getBytes(StandardCharsets.UTF_8));

			BufferedImage big = new BufferedImage(1024, 1024, BufferedImage.TYPE_INT_ARGB);
			big.setRGB(0, 0, 0xFFFFFFFF);
			add(out, "assets/" + NAMESPACE + "/textures/block/big.png", png(big));

			// 글자 셋이 든 그림 여덟 가지. 글자의 너비가 서로 다르다.
			for (int i = 0; i < 8; i++) {
				BufferedImage glyphs = new BufferedImage(24, 8, BufferedImage.TYPE_INT_ARGB);

				for (int glyph = 0; glyph < 3; glyph++) {
					glyphs.setRGB(glyph * 8 + (i + glyph * 3) % 8, 4, 0xFFFFFFFF);
				}

				add(out, "assets/" + NAMESPACE + "/textures/font/glyphs_" + i + ".png", png(glyphs));
			}

			add(out, "assets/" + NAMESPACE + "/font/test.ttf", Files.readAllBytes(ttf));
			add(out, "assets/" + NAMESPACE + "/font/shared.json", font(bitmaps(0xE800, 12)));
			add(out, "assets/" + NAMESPACE + "/font/mixed.json", mixedFont());
			// 서버 팩은 흔히 기본 글꼴에 그림 글자를 끼워 넣는다.
			JsonArray extra = bitmaps(0xE200, 40);
			extra.add(bitmap(1, "ABC"));
			add(out, "assets/minecraft/font/default.json", font(extra));
		}
	}

	private static byte[] mixedFont() {
		JsonArray providers = new JsonArray();
		JsonObject advances = new JsonObject();
		advances.addProperty(" ", 4);
		advances.addProperty("b", 7);
		advances.addProperty("\uE001", -3);
		JsonObject space = new JsonObject();
		space.addProperty("type", "space");
		space.add("advances", advances);
		providers.add(space);
		providers.addAll(bitmaps(0xE000, 200));
		providers.add(reference(NAMESPACE + ":shared"));
		// 조건이 붙은 공급자: 선택지에 따라 같은 글자를 다른 공급자가 맡는다.
		providers.add(filtered(bitmap(2, "abc"), "uniform", true));
		providers.add(filtered(bitmap(5, "bcd"), "jp", true));
		providers.add(filtered(bitmap(7, "cde"), "uniform", false));
		// 같은 글꼴을 두 번 가리키면 공급자 목록에 같은 것이 두 번 든다.
		providers.add(reference(NAMESPACE + ":shared"));
		JsonObject ttf = new JsonObject();
		ttf.addProperty("type", "ttf");
		ttf.addProperty("file", NAMESPACE + ":test.ttf");
		ttf.addProperty("size", 8);
		ttf.addProperty("oversample", 2);
		ttf.addProperty("skip", "xyz");
		providers.add(ttf);
		providers.add(filtered(reference("minecraft:include/unifont"), "uniform", false));
		return font(providers);
	}

	/** 글자 셋씩, 이웃과 두 글자가 겹치는 공급자들. 열에 하나는 앞의 것과 글자가 똑같아서 쓰이지 않는다. */
	private static JsonArray bitmaps(int first, int count) {
		JsonArray providers = new JsonArray();

		for (int i = 0; i < count; i++) {
			int codepoint = first + i - (i % 10 == 9 ? 1 : 0);
			providers.add(bitmap(i % 8, new String(new int[] {codepoint, codepoint + 1, codepoint + 2}, 0, 3)));
		}

		return providers;
	}

	private static JsonObject bitmap(int image, String chars) {
		JsonArray rows = new JsonArray();
		rows.add(chars);
		JsonObject provider = new JsonObject();
		provider.addProperty("type", "bitmap");
		provider.addProperty("file", NAMESPACE + ":font/glyphs_" + image + ".png");
		provider.addProperty("ascent", 7);
		provider.add("chars", rows);
		return provider;
	}

	private static JsonObject reference(String id) {
		JsonObject provider = new JsonObject();
		provider.addProperty("type", "reference");
		provider.addProperty("id", id);
		return provider;
	}

	private static JsonObject filtered(JsonObject provider, String option, boolean value) {
		JsonObject filter = new JsonObject();
		filter.addProperty(option, value);
		provider.add("filter", filter);
		return provider;
	}

	private static byte[] font(JsonArray providers) {
		JsonObject font = new JsonObject();
		font.add("providers", providers);
		return font.toString().getBytes(StandardCharsets.UTF_8);
	}

	private static void add(ZipOutputStream out, String name, byte[] content) throws IOException {
		out.putNextEntry(new ZipEntry(name));
		out.write(content);
		out.closeEntry();
	}

	private static byte[] png(BufferedImage image) throws IOException {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ImageIO.write(image, "png", out);
		return out.toByteArray();
	}

	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath(NAMESPACE, path);
	}

	/** 다르면 어느 줄이 다른지 몇 개만 보여 준다. */
	private static void checkSame(String name, List<String> vanilla, List<String> fast) {
		if (!vanilla.equals(fast)) {
			List<String> missing = new ArrayList<>(vanilla);
			fast.forEach(missing::remove);
			List<String> extra = new ArrayList<>(fast);
			vanilla.forEach(extra::remove);
			throw new AssertionError(name + ": 바닐라와 다릅니다. 빠진 것 " + missing.stream().limit(5).toList() + ", 더 나온 것 " + extra.stream().limit(5).toList());
		}

		// 손으로 센 값: 오버레이 없는 zip 이 네임스페이스 2줄과 파일 18줄이다. 빈 목록끼리 견주고 통과하지 않게 한다.
		check(vanilla.size() >= 20, name + ": 견줄 것이 " + vanilla.size() + "줄뿐입니다");
	}

	private static void checkSame(String name, Selection vanilla, Selection fast) {
		check(vanilla.providers().equals(fast.providers()), name + ": 쓰는 공급자가 바닐라와 다릅니다 (바닐라 " + vanilla.providers().size() + "개, 빠른 길 " + fast.providers().size() + "개)");
		check(vanilla.byWidth().keySet().equals(fast.byWidth().keySet()), name + ": 글자 너비가 바닐라와 다릅니다 (" + vanilla.byWidth().keySet() + ", " + fast.byWidth().keySet() + ")");
		vanilla.byWidth().forEach((width, codepoints) -> check(codepoints.equals(fast.byWidth().get(width)), name + ": 너비가 " + width + "인 글자가 바닐라와 다릅니다 (" + codepoints.size() + "개, " + fast.byWidth().get(width).size() + "개)"));
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}
}
