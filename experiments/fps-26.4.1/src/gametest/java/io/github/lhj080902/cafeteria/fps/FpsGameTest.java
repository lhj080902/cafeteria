package io.github.lhj080902.cafeteria.fps;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.InactivityFpsLimit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Quaternionf;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.CompletableFuture;

/**
 * 시제품 검사. 빠른 길이 바닐라와 같은 것을 그리는지를 꼭짓점의 바이트와 화면의 픽셀로 본다.
 * Cafeteria, Sodium 등과 함께 돌릴 때는 -PextraMods 로 jar 를 준다. 있는 모드에 따라 더 보는 것이 있다.
 */
public class FpsGameTest implements FabricClientGameTest {
	private static final String PACK = "cafeteria-fps-test.zip";
	private static final int TIMEOUT = 20 * 120;
	/** 26.x 의 하늘은 가만히 있어도 조금씩 바뀐다. */
	private static final int SAME = 8;

	/** 바닐라가 아이템 하나를 그리려고 낸 것. */
	private record Captured(ItemDisplayContext context, int[] tints, ItemQuads quads, ItemStackRenderState.FoilType foil) {
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		Path pack = context.computeOnClient(Minecraft::getResourcePackDirectory).resolve(PACK);

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			context.runOnClient(minecraft -> {
				minecraft.options.framerateLimit().set(260);
				minecraft.options.enableVsync().set(false);
				minecraft.options.inactivityFpsLimit().set(InactivityFpsLimit.MINIMIZED);
				// 마법 부여의 반짝임은 틱을 멈춰도 움직인다. 멈춰 두어야 화면을 견줄 수 있다.
				minecraft.options.glintSpeed().set(0.0);
			});
			Files.createDirectories(pack.getParent());
			disableBackgroundSaver(context);
			check(ItemModelWriter.supported(), "이 모드 구성에서는 빠른 길을 쓰지 않습니다 (Sodium 의 API 를 찾지 못함)");
			TestPack.write(pack, 1);
			setPack(context, true);

			testBytes(context);
			testCache(context);
			testHitboxFilter(context, server);
			int y = buildScene(context, server);
			testSamePicture(context, server, "first");
			testInventory(context);
			testMovingTexture(context, server, y);

			// 팩의 모델이 바뀐 뒤에도 옛 모델이 남지 않는다.
			setPack(context, false);
			TestPack.write(pack, 2);
			setPack(context, true);
			testBytes(context);
			testSamePicture(context, server, "reloaded");
			testComparison(context, server, y);

			if (FabricLoader.getInstance().isModLoaded("iris")) {
				testShaders(context, server);
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}

		FpsTestMod.LOGGER.info("FPS GAMETEST: 모든 검사를 통과했습니다");
	}

	// ---- 꼭짓점

	/** 모델마다 여러 자세·빛·색으로 써서 바닐라의 putBakedQuad 가 쓴 것과 바이트로 견준다. 한 스레드로 쓸 때와 나눠 쓸 때를 모두 본다. */
	private static void testBytes(ClientGameTestContext context) {
		long[] checked = context.computeOnClient(minecraft -> {
			List<Captured> items = new ArrayList<>();

			for (int i = 0; i < TestPack.SOLID; i++) {
				items.addAll(capture(minecraft, model("solid" + i)));
			}

			items.addAll(capture(minecraft, model("glass")));
			items.addAll(capture(minecraft, new ItemStack(Items.DIAMOND_SWORD)));
			items.addAll(capture(minecraft, new ItemStack(Items.STONE)));
			items.addAll(capture(minecraft, new ItemStack(Items.OAK_LEAVES)));
			check(items.size() >= TestPack.SOLID + 4, "아이템 모델을 얻지 못했습니다: " + items.size());
			Random random = new Random(11);
			long bytes = 0;
			long most = 0;

			for (int count : new int[] {1, 3, 40, 200}) {
				List<ItemFeatureRenderer.Submit> submits = new ArrayList<>();

				for (int i = 0; i < count; i++) {
					Captured item = items.get(count == 1 ? 0 : random.nextInt(items.size()));
					check(item.foil == ItemStackRenderState.FoilType.NONE, "반짝이는 아이템이 섞였습니다");
					submits.add(new ItemFeatureRenderer.Submit(pose(random), item.context, random.nextInt(16) << 4 | random.nextInt(16) << 20, random.nextInt(16) | random.nextInt(16) << 16, 0, item.tints, item.quads.all(), item.foil));
				}

				bytes += compare(submits);
				most = Math.max(most, submits.stream().mapToLong(submit -> submit.quads().size()).sum());
			}

			return new long[] {bytes, most};
		});
		check(checked[1] > 8_000, "여러 코어로 나눠 쓰는 길을 지나지 않았습니다: 면 " + checked[1] + "개");
		FpsTestMod.LOGGER.info("FPS GAMETEST: 꼭짓점 {}바이트가 바닐라와 같습니다 (한 번에 가장 많이 쓴 면 {}개)", checked[0], checked[1]);
	}

	private static long compare(List<ItemFeatureRenderer.Submit> submits) {
		int quads = submits.stream().mapToInt(submit -> submit.quads().size()).sum();

		// 우리 쪽 버퍼는 작게 시작해서 쓰는 도중에 커지게 한다 (커지면 주소가 바뀐다).
		try (ByteBufferBuilder vanillaBytes = new ByteBufferBuilder(quads * 4 * 36 + 64); ByteBufferBuilder fastBytes = new ByteBufferBuilder(256)) {
			BufferBuilder vanilla = new BufferBuilder(vanillaBytes, PrimitiveTopology.QUADS, DefaultVertexFormat.ENTITY);
			BufferBuilder fast = new BufferBuilder(fastBytes, PrimitiveTopology.QUADS, DefaultVertexFormat.ENTITY);
			QuadInstance instance = new QuadInstance();

			for (ItemFeatureRenderer.Submit submit : submits) {
				instance.setLightCoords(submit.lightCoords());
				instance.setOverlayCoords(submit.overlayCoords());

				for (BakedQuad quad : submit.quads()) {
					int tint = quad.materialInfo().tintIndex();
					instance.setColor(tint >= 0 && tint < submit.tintLayers().length ? submit.tintLayers()[tint] : -1);
					vanilla.putBakedQuad(submit.pose(), quad, instance);
				}
			}

			ItemModelWriter writer = new ItemModelWriter();
			writer.begin();

			// 모델은 두 번째로 볼 때부터 풀어 둔다. 한 번씩 보여 주고, 그때 쓴 것은 버린다 (같은 모델이 여럿이면 이때 이미 받는다).
			try (ByteBufferBuilder thrown = new ByteBufferBuilder(256)) {
				BufferBuilder away = new BufferBuilder(thrown, PrimitiveTopology.QUADS, DefaultVertexFormat.ENTITY);
				check(!writer.submit(submits.getFirst(), type -> away), "처음 보는 모델을 받았습니다");
				submits.forEach(submit -> writer.submit(submit, type -> away));
				writer.finish();
			}

			writer.begin();

			// 바닐라가 쓴 꼭짓점 뒤에 이어서 써도 맞아야 한다.
			BakedQuad first = submits.getFirst().quads().getFirst();
			vanilla.putBakedQuad(submits.getFirst().pose(), first, instance);

			long before = FrameStats.fastQuads();

			for (ItemFeatureRenderer.Submit submit : submits) {
				check(writer.submit(submit, type -> fast), "두 번째로 본 모델을 받지 않았습니다 (원래 방식과 다르게 쓴다고 본 것입니다)");
			}

			check(FrameStats.fastQuads() - before == quads, "면 " + quads + "개 가운데 빠른 길로 쓴 것이 " + (FrameStats.fastQuads() - before) + "개입니다");

			fast.putBakedQuad(submits.getFirst().pose(), first, instance);
			writer.finish();

			try (MeshData expected = vanilla.buildOrThrow(); MeshData actual = fast.buildOrThrow()) {
				ByteBuffer left = expected.vertexBuffer();
				ByteBuffer right = actual.vertexBuffer();
				check(left.remaining() == right.remaining() && left.remaining() == (quads + 1) * 4 * 36, "꼭짓점 수가 다릅니다: " + left.remaining() + ", " + right.remaining());

				for (int i = 0; i < left.remaining(); i++) {
					// 꼭짓점의 마지막 바이트는 바닐라도 쓰지 않는다.
					if (i % 36 != 35 && left.get(i) != right.get(i)) {
						throw new AssertionError("꼭짓점 " + i / 36 + " 의 " + i % 36 + "번째 바이트가 다릅니다: " + left.get(i) + ", " + right.get(i));
					}
				}

				return left.remaining();
			}
		}
	}

	/** 바뀔 수 있는 목록은 받지 않고, 한도를 넘으면 더 풀지 않고, 쓰지 않은 것은 버린다. */
	private static void testCache(ClientGameTestContext context) {
		context.runOnClient(minecraft -> {
			List<BakedQuad> quads = capture(minecraft, model("solid0")).getFirst().quads.all();
			ModelCache cache = new ModelCache();
			long now = System.nanoTime();
			List<BakedQuad> mutable = new ArrayList<>(quads);
			check(cache.get(mutable) == null && cache.get(mutable) == null, "바뀔 수 있는 목록을 풀어 두었습니다");
			check(cache.get(quads) == null, "처음 본 모델을 바로 풀었습니다");
			UnpackedModel model = cache.get(quads);
			check(model != null && cache.get(quads) == model && cache.quads() == quads.size(), "풀어 둔 모델을 다시 쓰지 않습니다");
			cache.age(now + 6_000_000_000L);
			check(cache.get(quads) == model && cache.quads() == quads.size(), "방금까지 쓰던 모델을 버렸습니다");
			cache.age(now + 12_000_000_000L);
			cache.age(now + 18_000_000_000L);
			check(cache.quads() == 0 && cache.get(quads) == null, "쓰지 않은 모델이 남아 있습니다: " + cache.quads());
			int kept = 0;

			for (int i = 0; i < ModelCache.MAX_QUADS / quads.size() + 10; i++) {
				List<BakedQuad> copy = List.copyOf(new ArrayList<>(quads));
				cache.get(copy);
				kept += cache.get(copy) != null ? 1 : 0;
			}

			check(kept > 10 && cache.quads() <= ModelCache.MAX_QUADS, "풀어 둔 모델이 한도를 넘었습니다: " + cache.quads());
		});
	}

	private static PoseStack.Pose pose(Random random) {
		PoseStack stack = new PoseStack();
		stack.translate(random.nextFloat() * 20.0F - 10.0F, random.nextFloat() * 4.0F, random.nextFloat() * 20.0F - 10.0F);
		stack.rotate(new Quaternionf().rotationXYZ(random.nextFloat() * 6.0F, random.nextFloat() * 6.0F, random.nextFloat() * 6.0F));

		if (random.nextBoolean()) {
			stack.scale(0.3F + random.nextFloat(), 0.3F + random.nextFloat(), 0.3F + random.nextFloat());
		}

		return stack.last().copy();
	}

	private static ItemStack model(String name) {
		ItemStack stack = new ItemStack(Items.PAPER);
		stack.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("fpstest", name));
		return stack;
	}

	private static List<Captured> capture(Minecraft minecraft, ItemStack stack) {
		List<Captured> captured = new ArrayList<>();
		ItemStackRenderState state = new ItemStackRenderState();
		minecraft.getItemModelResolver().updateForNonLiving(state, stack, ItemDisplayContext.FIXED, minecraft.player);
		SubmitNodeCollector collector = (SubmitNodeCollector) Proxy.newProxyInstance(FpsGameTest.class.getClassLoader(), new Class<?>[] {SubmitNodeCollector.class}, (proxy, method, arguments) -> {
			if (method.getName().equals("order")) {
				return proxy;
			}

			for (Object argument : arguments == null ? new Object[0] : arguments) {
				if (argument instanceof ItemQuads quads) {
					captured.add(new Captured((ItemDisplayContext) arguments[1], (int[]) arguments[5], quads, (ItemStackRenderState.FoilType) arguments[7]));
				}
			}

			return null;
		});
		state.submit(new PoseStack(), collector, 0, 0, 0);
		check(!captured.isEmpty() && !captured.getFirst().quads.isEmpty(), "아이템의 면을 얻지 못했습니다: " + stack);
		return captured;
	}

	// ---- 화면

	/** 앞에 3D 모델을 늘어놓는다. 플레이어가 선 높이를 돌려준다. */
	private static int buildScene(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("time set noon");
		server.runCommand("execute as @a at @s run tp @s 0.5 ~ 0.5 0 10");
		context.waitTicks(10);
		int y = context.computeOnClient(minecraft -> (int) Math.floor(minecraft.player.getY()));

		for (int i = 0; i < 60; i++) {
			String name = i % 7 == 6 ? "glass" : "solid" + i % TestPack.SOLID;
			String foil = i % 10 == 9 ? ",\"minecraft:enchantment_glint_override\":true" : "";
			String glow = i % 13 == 12 ? ",Glowing:1b" : "";
			server.runCommand(String.format(Locale.ROOT, "summon item_display %.2f %.2f %.2f {Tags:[\"scene\"],item:{id:\"minecraft:paper\",count:1,components:{\"minecraft:item_model\":\"fpstest:%s\"%s}}%s}", (i % 10 - 4.5) * 1.3, y + 0.6, 4 + i / 10 * 2.0, name, foil, glow));
		}

		server.runCommand("summon mannequin 1.5 " + y + " 3 {Tags:[\"scene\"],equipment:{head:{id:\"minecraft:paper\",count:1,components:{\"minecraft:item_model\":\"fpstest:solid1\"}},mainhand:{id:\"minecraft:diamond_sword\",count:1}}}");
		server.runCommand("item replace entity @a hotbar.0 with minecraft:paper[minecraft:item_model=\"fpstest:solid2\"]");
		server.runCommand("item replace entity @a hotbar.1 with minecraft:paper[minecraft:item_model=\"fpstest:glass\"]");
		server.runCommand("item replace entity @a hotbar.2 with minecraft:diamond_sword[minecraft:enchantments={\"minecraft:sharpness\":5}]");
		server.runCommand("item replace entity @a hotbar.3 with minecraft:oak_leaves");
		context.waitTicks(20);
		return y;
	}

	/** 멈춘 장면을 끄고 켜고 다시 꺼서 찍는다. 끈 것끼리의 차이보다 더 다르면 안 된다. */
	private static void testSamePicture(ClientGameTestContext context, TestServerContext server, String name) {
		server.runCommand("tick freeze");
		context.runOnClient(minecraft -> {
			if (!minecraft.gui.hud.isHidden()) {
				minecraft.gui.hud.toggle();
			}
		});
		context.waitTicks(20);
		BufferedImage off = shot(context, name + "-off", false);
		long before = FrameStats.fastQuads();
		BufferedImage on = shot(context, name + "-on", true);
		long written = FrameStats.fastQuads() - before;
		BufferedImage again = shot(context, name + "-off-again", false);
		check(written > 10_000, "켰는데 빠른 길로 쓴 면이 " + written + "개뿐입니다");
		check(colors(off) > 2_000, "장면이 비어 있어 견줄 수 없습니다: 색 " + colors(off) + "가지");
		int control = different(off, again);
		int changed = different(off, on);
		FpsTestMod.LOGGER.info("FPS GAMETEST: {} 화면에서 다른 픽셀 — 끈 것끼리 {}, 켠 것과 {} (빠른 길로 쓴 면 {}개)", name, control, changed, written);
		check(control == 0, "끈 것끼리도 화면이 달라서 견줄 수 없습니다: " + control + "픽셀");
		check(changed == 0, "빠른 길이 바닐라와 다르게 그렸습니다: " + changed + "픽셀");
		context.runOnClient(minecraft -> {
			ItemModelWriter.setEnabled(true);
			minecraft.gui.hud.toggle();
		});
		server.runCommand("tick unfreeze");
	}

	/** 인벤토리의 아이템 그림도 같은 길을 지난다. */
	private static void testInventory(ClientGameTestContext context) {
		BufferedImage[] shots = new BufferedImage[2];

		for (int i = 0; i < 2; i++) {
			boolean enabled = i == 1;
			context.runOnClient(minecraft -> ItemModelWriter.setEnabled(enabled));
			// 아이템 그림은 한 번 그려 둔 것을 다시 쓰므로 화면을 새로 연다.
			context.setScreen(() -> null);
			context.waitTicks(5);
			context.setScreen(() -> new InventoryScreen(Minecraft.getInstance().player));
			context.waitTicks(10);
			shots[i] = image(context.takeScreenshot("inventory-" + (enabled ? "on" : "off")));
		}

		// 핫바 칸 네 개가 있는 자리 (인벤토리 화면은 176x166 이고 가운데에 놓인다).
		int[] gui = context.computeOnClient(minecraft -> new int[] {minecraft.getWindow().getGuiScaledWidth(), minecraft.getWindow().getGuiScaledHeight(), (int) minecraft.getWindow().getGuiScale()});
		int left = ((gui[0] - 176) / 2 + 7) * gui[2];
		int top = ((gui[1] - 166) / 2 + 141) * gui[2];
		BufferedImage off = shots[0].getSubimage(left, top, 72 * gui[2], 18 * gui[2]);
		BufferedImage on = shots[1].getSubimage(left, top, 72 * gui[2], 18 * gui[2]);
		int changed = different(off, on);
		check(colors(off) > 100, "인벤토리의 아이템이 보이지 않습니다: 색 " + colors(off) + "가지");
		check(changed == 0, "인벤토리의 아이템 그림이 다릅니다: " + changed + "픽셀");
		context.setScreen(() -> null);
		context.waitTicks(5);
	}

	/** 움직이는 텍스처가 계속 움직인다. Sodium 은 그린 텍스처만 움직이므로, 그렸다고 알리지 않으면 여기서 멈춘다. */
	private static void testMovingTexture(ClientGameTestContext context, TestServerContext server, int y) {
		server.runCommand("kill @e[tag=scene]");
		server.runCommand("summon item_display 0.5 " + (y + 1.5) + " 3 {Tags:[\"moving\"],item:{id:\"minecraft:paper\",count:1,components:{\"minecraft:item_model\":\"fpstest:moving\"}},brightness:{sky:15,block:15}}");
		context.runOnClient(minecraft -> {
			ItemModelWriter.setEnabled(true);
			// 손에 든 모델이 재는 자리를 가리지 않게 빈 칸을 고른다.
			minecraft.player.getInventory().setSelectedSlot(8);
		});
		context.waitTicks(20);
		int red = 0;
		int blue = 0;

		for (int i = 0; i < 12; i++) {
			BufferedImage image = image(context.takeScreenshot("moving"));
			int color = image.getRGB(image.getWidth() / 2 - 20, image.getHeight() / 2 - 20);

			if ((color >> 16 & 0xFF) > 100 && (color & 0xFF) < 60) {
				red++;
			} else if ((color & 0xFF) > 100 && (color >> 16 & 0xFF) < 60) {
				blue++;
			}

			context.waitTicks(7);
		}

		FpsTestMod.LOGGER.info("FPS GAMETEST: 움직이는 텍스처 — 빨강 {}번, 파랑 {}번", red, blue);
		check(red > 1 && blue > 1, "움직이는 텍스처가 멈췄습니다: 빨강 " + red + "번, 파랑 " + blue + "번");
		server.runCommand("kill @e[tag=moving]");
		context.runOnClient(minecraft -> minecraft.player.getInventory().setSelectedSlot(0));
		buildScene(context, server);
	}

	// ---- 히트박스

	private static void testHitboxFilter(ClientGameTestContext context, TestServerContext server) {
		for (String entity : new String[] {"interaction", "item_display", "text_display", "block_display", "pig", "mannequin", "armor_stand"}) {
			server.runCommand("execute as @a at @s run summon " + entity + " ~ ~ ~5 {Tags:[\"hitbox\"],NoAI:1b}");
		}

		context.waitTicks(10);
		context.runOnClient(minecraft -> {
			int skipped = 0;
			int kept = 0;

			for (Entity entity : minecraft.level.entitiesForRendering()) {
				String type = entity.getType().toString();
				boolean decoration = type.contains("display") || type.contains("interaction");
				check(HitboxFilter.skips(entity) == decoration, "히트박스를 그릴지 잘못 정했습니다: " + type);
				check(shouldRender(entity) == null || entity == minecraft.player || shouldRender(entity) != decoration, "Cafeteria 의 히트박스에 반영되지 않았습니다: " + type);
				skipped += decoration ? 1 : 0;
				kept += decoration ? 0 : 1;
			}

			check(skipped == 4 && kept >= 4, "견줄 엔티티가 모자랍니다: " + skipped + ", " + kept);
			HitboxFilter.setEnabled(false);

			for (Entity entity : minecraft.level.entitiesForRendering()) {
				check(!HitboxFilter.skips(entity), "껐는데 히트박스를 뺍니다: " + entity.getType());
			}

			HitboxFilter.setEnabled(true);
		});
		server.runCommand("kill @e[tag=hitbox]");
		context.waitTicks(25);
	}

	/** Cafeteria 가 있으면 그 히트박스 모듈에 물어본다. 없으면 null. */
	private static Boolean shouldRender(Entity entity) {
		if (!FabricLoader.getInstance().isModLoaded("cafeteria")) {
			return null;
		}

		try {
			Object module = Class.forName("io.github.lhj080902.cafeteria.Modules").getField("HITBOX").get(null);
			return (Boolean) module.getClass().getMethod("shouldRender", Entity.class).invoke(module, entity);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("Cafeteria 의 히트박스 모듈을 부를 수 없습니다", e);
		}
	}

	// ---- 앞뒤 재기

	/** Iris 의 셰이더를 켜면 꼭짓점 형식이 늘어난다. 그때는 원래 방식으로 그려야 하고, 끄면 다시 빠른 길로 돌아온다. */
	private static void testShaders(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("kill @e[tag=crowd]");
		shaders(context, true);
		server.runCommand("tick freeze");
		context.waitTicks(20);
		BufferedImage off = shot(context, "shaders-off", false);
		long before = FrameStats.fastQuads();
		long all = FrameStats.itemQuads();
		BufferedImage on = shot(context, "shaders-on", true);
		long fast = FrameStats.fastQuads() - before;
		FpsTestMod.LOGGER.info("FPS GAMETEST: 셰이더를 켠 화면에서 다른 픽셀 {} (면 {}개 가운데 빠른 길 {}개, 색 {}가지)", different(off, on), FrameStats.itemQuads() - all, fast, colors(on));
		check(FrameStats.itemQuads() > all && colors(on) > 2_000, "셰이더를 켠 화면이 비어 있습니다");
		check(fast == 0, "형식이 다른데 빠른 길로 썼습니다: " + fast);
		check(different(off, on) == 0, "셰이더를 켜면 다르게 그립니다: " + different(off, on) + "픽셀");
		server.runCommand("tick unfreeze");
		shaders(context, false);
		context.waitTicks(20);
		before = FrameStats.fastQuads();
		context.waitTicks(5);
		check(FrameStats.fastQuads() > before, "셰이더를 껐는데 빠른 길로 돌아오지 않았습니다");
	}

	private static void shaders(ClientGameTestContext context, boolean on) {
		context.runOnClient(minecraft -> {
			try {
				Class<?> iris = Class.forName("net.irisshaders.iris.Iris");
				Path pack = ((Path) iris.getMethod("getShaderpacksDirectory").invoke(null)).resolve("fpstest/shaders");
				Files.createDirectories(pack);
				Files.writeString(pack.resolve("final.vsh"), "#version 330 compatibility\nout vec2 uv;\nvoid main() { gl_Position = ftransform(); uv = gl_MultiTexCoord0.xy; }\n");
				Files.writeString(pack.resolve("final.fsh"), "#version 330 compatibility\nuniform sampler2D colortex0;\nin vec2 uv;\nout vec4 color;\nvoid main() { color = vec4(texture(colortex0, uv).rgb, 1.0); }\n");
				Object config = iris.getMethod("getIrisConfig").invoke(null);
				config.getClass().getMethod("setShaderPackName", String.class).invoke(config, "fpstest");
				config.getClass().getMethod("setShadersEnabled", boolean.class).invoke(config, on);
				config.getClass().getMethod("save").invoke(config);
				iris.getMethod("reload").invoke(null);
				check((Boolean) iris.getMethod("isPackInUseQuick").invoke(null) == on, "Iris 의 셰이더를 " + (on ? "켜지" : "끄지") + " 못했습니다");
			} catch (ReflectiveOperationException | IOException e) {
				throw new AssertionError("Iris 의 셰이더를 바꾸지 못했습니다", e);
			}
		});
		context.waitTicks(20);
	}

	/** 테스트 창은 포커스가 없어서 Cafeteria 의 백그라운드 절약이 프레임을 줄인다. */
	private static void disableBackgroundSaver(ClientGameTestContext context) {
		if (FabricLoader.getInstance().isModLoaded("cafeteria")) {
			context.runOnClient(minecraft -> {
				try {
					Object module = Class.forName("io.github.lhj080902.cafeteria.Modules").getField("BACKGROUND_SAVER").get(null);
					module.getClass().getMethod("setEnabled", boolean.class).invoke(module, false);
				} catch (ReflectiveOperationException e) {
					throw new AssertionError("Cafeteria 의 백그라운드 절약을 끌 수 없습니다", e);
				}
			});
		}
	}

	/** 명령어를 치면 결과가 채팅에 나오고, 재기 전의 켜짐으로 돌아온다. 사람이 많은 장면에서 재서 줄어든 시간도 적어 둔다. */
	private static void testComparison(ClientGameTestContext context, TestServerContext server, int y) {
		for (int i = 0; i < 150; i++) {
			server.runCommand(String.format(Locale.ROOT, "summon item_display %.2f %.2f %.2f {Tags:[\"crowd\"],item:{id:\"minecraft:paper\",count:1,components:{\"minecraft:item_model\":\"fpstest:solid%d\"}}}", (i % 15 - 7) * 1.2, y + 0.5, 3 + i / 15 * 1.8, i % TestPack.SOLID));
		}

		context.getInput().resizeWindow(320, 180);
		context.waitTicks(20);
		check(ItemModelWriter.enabled(), "재기 전에 꺼져 있습니다");
		context.runOnClient(minecraft -> minecraft.player.connection.sendCommand("cafefps test"));
		check(Comparison.isRunning(), "명령어를 쳤는데 재지 않습니다");
		context.waitFor(minecraft -> !Comparison.isRunning(), 20 * 600);
		check(ItemModelWriter.enabled(), "재고 나서 원래대로 켜지 않았습니다");
		context.getInput().resizeWindow(854, 480);
		context.waitTicks(5);
		context.takeScreenshot("report");
		context.runOnClient(minecraft -> minecraft.player.connection.sendCommand("cafefps off"));
		check(!ItemModelWriter.enabled(), "/cafefps off 로 꺼지지 않았습니다");
		context.runOnClient(minecraft -> minecraft.player.connection.sendCommand("cafefps on"));
		check(ItemModelWriter.enabled(), "/cafefps on 으로 켜지지 않았습니다");
	}

	// ---- 도우미

	private static BufferedImage shot(ClientGameTestContext context, String name, boolean enabled) {
		context.runOnClient(minecraft -> ItemModelWriter.setEnabled(enabled));
		context.waitTicks(4);
		return image(context.takeScreenshot(name));
	}

	private static BufferedImage image(Path file) {
		try {
			return ImageIO.read(file.toFile());
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static int different(BufferedImage first, BufferedImage second) {
		int count = 0;

		for (int y = 0; y < first.getHeight(); y++) {
			for (int x = 0; x < first.getWidth(); x++) {
				int a = first.getRGB(x, y);
				int b = second.getRGB(x, y);

				if (Math.abs((a >> 16 & 0xFF) - (b >> 16 & 0xFF)) > SAME || Math.abs((a >> 8 & 0xFF) - (b >> 8 & 0xFF)) > SAME || Math.abs((a & 0xFF) - (b & 0xFF)) > SAME) {
					count++;
				}
			}
		}

		return count;
	}

	private static long colors(BufferedImage image) {
		return java.util.stream.IntStream.range(0, image.getWidth() * image.getHeight()).map(i -> image.getRGB(i % image.getWidth(), i / image.getWidth())).distinct().count();
	}

	private static void setPack(ClientGameTestContext context, boolean on) {
		CompletableFuture<Void> done = context.computeOnClient(minecraft -> {
			var repository = minecraft.getResourcePackRepository();
			repository.reload();
			List<String> selected = new ArrayList<>(repository.getSelectedIds());
			selected.remove("file/" + PACK);

			if (on) {
				check(repository.isAvailable("file/" + PACK), "검사용 팩이 없습니다: " + repository.getAvailableIds());
				selected.add("file/" + PACK);
			}

			repository.setSelected(selected);
			return minecraft.reloadResourcePacks();
		});
		context.waitFor(minecraft -> done.isDone() && minecraft.gui.overlay() == null, TIMEOUT);
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}
}
