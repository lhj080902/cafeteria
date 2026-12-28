package io.github.lhj080902.cafeteria.test;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.MasterSwitch;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.gui.Motion;
import io.github.lhj080902.cafeteria.compat.Game;
import io.github.lhj080902.cafeteria.gui.ModuleSettingsScreen;
import io.github.lhj080902.cafeteria.itemmodel.ItemModelWriter;
import io.github.lhj080902.cafeteria.module.ItemModelsModule;
import io.github.lhj080902.cafeteria.itemmodel.ModelCache;
import io.github.lhj080902.cafeteria.itemmodel.UnpackedModel;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Quaternionf;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.locks.LockSupport;

import static io.github.lhj080902.cafeteria.test.Checks.check;
import static io.github.lhj080902.cafeteria.test.Checks.readImage;

/**
 * 3D 아이템 모델을 빨리 그리는 길(itemmodel 패키지)의 검사: 원래 방식과 같은 것을 그리는지를 꼭짓점의 바이트와 화면의 픽셀로 본다.
 * Sodium 과 함께 돌리면(CI 의 sodium 작업) Sodium 이 바꾼 방식과 같은지를 보게 된다. 셰이더 검사는 Iris 가 있을 때만 돈다 (CI 의 iris 작업).
 *
 * <p>걸린 시간은 PC 마다 달라서 단정하지 않는다. 대신 빠른 길로 쓴 면을 센다. 쓰는 팩은 {@link ItemModelTestPack} 이 만든다.
 */
public class ItemModelTest implements FabricClientGameTest {
	private static final String PACK = "cafeteria-item-model-test.zip";
	private static final int TIMEOUT = 20 * 120;
	/** 26.x 의 하늘은 가만히 있어도 조금씩 바뀐다. */
	private static final int SAME = 8;

	/** 바닐라가 아이템 하나를 그리려고 낸 것. */
	private record Captured(ItemDisplayContext context, int[] tints, ItemQuads quads, ItemStackRenderState.FoilType foil) {
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		Motion.setEnabled(false);

		// 서버 리소스팩 테스트만 돌리라고 요청받았으면 건너뛴다.
		if (ServerResourcePackTest.requested()) {
			return;
		}

		check(ItemModelWriter.supported(), "이 모드 구성에서는 빠른 길을 쓰지 않습니다 (Sodium 의 함수를 찾지 못함)");
		check(new ItemModelsModule().isSwitchedOn(), "3D 모델 빨리 그리기는 기본으로 켜져 있어야 합니다");
		check(Modules.ITEM_MODELS.lockedReason() == null, "3D 모델 빨리 그리기를 쓸 수 있는데 잠겨 있습니다");
		boolean switchedOn = Modules.ITEM_MODELS.isSwitchedOn();
		Path pack = context.computeOnClient(Minecraft::getResourcePackDirectory).resolve(PACK);
		// 마법 부여의 반짝임은 틱을 멈춰도 움직인다. 멈춰 두어야 화면을 견줄 수 있다.
		double glintSpeed = context.computeOnClient(minecraft -> {
			double before = minecraft.options.glintSpeed().get();
			minecraft.options.glintSpeed().set(0.0);
			return before;
		});

		// 화면을 견주는 사이에 FPS 숫자가 바뀐다.
		boolean fps = Modules.FPS.isSwitchedOn();
		context.runOnClient(minecraft -> {
			Modules.ITEM_MODELS.setEnabled(true);
			Modules.FPS.setEnabled(false);
		});

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			Files.createDirectories(pack.getParent());
			ItemModelTestPack.write(pack, 1);
			setPack(context, true);
			testBytes(context);
			testLeftToVanilla(context);
			testCache(context);
			testSpread(context);
			int y = buildScene(context, server);
			testSwitch(context);
			testSamePicture(context, server, "item-model-first");
			testInventory(context);
			testGlint(context, server, y);
			testMovingTexture(context, server, y);

			// 팩의 모델이 바뀐 뒤에도 옛 모델이 남지 않는다.
			ModelCache cache = filledCache(context);
			setPack(context, false);
			check(context.computeOnClient(minecraft -> cache.quads()) == 0, "리소스를 다시 읽었는데 풀어 둔 옛 모델이 남아 있습니다: " + cache.quads());
			ItemModelTestPack.write(pack, 2);
			setPack(context, true);
			testBytes(context);
			testSamePicture(context, server, "item-model-reloaded");

			if (FabricLoader.getInstance().isModLoaded("iris")) {
				testShaders(context, server);
			}

			setPack(context, false);
			Files.delete(pack);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		} finally {
			context.runOnClient(minecraft -> {
				Modules.ITEM_MODELS.setEnabled(switchedOn);
				Modules.FPS.setEnabled(fps);
				minecraft.options.glintSpeed().set(glintSpeed);
			});
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 3D 아이템 모델 검사를 통과했습니다");
	}

	// ---- 꼭짓점

	/** 모델마다 여러 자세·빛·색으로 써서 바닐라의 putBakedQuad 가 쓴 것과 바이트로 견준다. 한 스레드로 쓸 때와 나눠 쓸 때를 모두 본다. */
	private static void testBytes(ClientGameTestContext context) {
		long[] checked = context.computeOnClient(minecraft -> {
			List<Captured> items = new ArrayList<>();

			for (int i = 0; i < ItemModelTestPack.SOLID; i++) {
				items.addAll(capture(minecraft, model("solid" + i)));
			}

			items.addAll(capture(minecraft, model("glass")));
			items.addAll(capture(minecraft, new ItemStack(Items.DIAMOND_SWORD)));
			items.addAll(capture(minecraft, new ItemStack(Items.STONE)));
			items.addAll(capture(minecraft, new ItemStack(Items.OAK_LEAVES)));
			check(items.size() >= ItemModelTestPack.SOLID + 4, "아이템 모델을 얻지 못했습니다: " + items.size());
			Random random = new Random(11);
			long bytes = 0;
			long most = 0;

			for (int count : new int[] {1, 3, 40, 200}) {
				List<ItemFeatureRenderer.Submit> submits = new ArrayList<>();

				for (int i = 0; i < count; i++) {
					Captured item = items.get(count == 1 ? 0 : random.nextInt(items.size()));
					// 마법 부여로 반짝이는 것도 섞는다. 꼭짓점은 같고 그리는 방법(RenderType)만 다르다.
					ItemStackRenderState.FoilType foil = random.nextBoolean() ? ItemStackRenderState.FoilType.STANDARD : ItemStackRenderState.FoilType.NONE;
					submits.add(submit(item, pose(random), random.nextInt(16) << 4 | random.nextInt(16) << 20, random.nextInt(16) | random.nextInt(16) << 16, 0, item.quads.all(), foil));
				}

				bytes += compare(submits);
				most = Math.max(most, submits.stream().mapToLong(submit -> submit.quads().size()).sum());
			}

			return new long[] {bytes, most};
		});
		check(checked[1] > 8_000, "여러 코어로 나눠 쓰는 길을 지나지 않았습니다: 면 " + checked[1] + "개");
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 꼭짓점 {}바이트가 바닐라와 같습니다 (한 번에 가장 많이 쓴 면 {}개)", checked[0], checked[1]);
	}

	private static ItemFeatureRenderer.Submit submit(Captured item, PoseStack.Pose pose, int light, int overlay, int outline, List<BakedQuad> quads, ItemStackRenderState.FoilType foil) {
		return new ItemFeatureRenderer.Submit(pose, item.context, light, overlay, outline, item.tints, quads, foil);
	}

	/** 모델은 두 번째로 볼 때부터, 한 번에 조금씩만 풀어 둔다. 모두 받을 때까지 보여 주고, 그때 쓴 것은 버린다. 보여 준 횟수를 돌려준다. */
	private static int warmUp(ItemModelWriter writer, List<ItemFeatureRenderer.Submit> submits) {
		for (int round = 1; round <= 2_000; round++) {
			int taken = 0;
			writer.begin();

			try (ByteBufferBuilder thrown = new ByteBufferBuilder(256)) {
				BufferBuilder away = new BufferBuilder(thrown, PrimitiveTopology.QUADS, DefaultVertexFormat.ENTITY);

				for (ItemFeatureRenderer.Submit submit : submits) {
					taken += writer.submit(submit, type -> away) ? 1 : 0;
				}

				writer.finish();
			}

			if (taken == submits.size()) {
				return round;
			}

			LockSupport.parkNanos(6_000_000L);
		}

		throw new AssertionError("여러 번 보여 준 모델을 받지 않았습니다 (원래 방식과 다르게 쓴다고 본 것입니다)");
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

			check(!writer.submit(submits.getFirst(), type -> fast), "처음 보는 모델을 받았습니다");
			writer.finish();
			warmUp(writer, submits);
			writer.begin();

			// 바닐라가 쓴 꼭짓점 뒤에 이어서 써도 맞아야 한다.
			BakedQuad first = submits.getFirst().quads().getFirst();
			vanilla.putBakedQuad(submits.getFirst().pose(), first, instance);

			long before = ItemModelWriter.fastQuads();

			for (ItemFeatureRenderer.Submit submit : submits) {
				List<RenderType> asked = new ArrayList<>();
				check(writer.submit(submit, type -> {
					asked.add(type);
					return fast;
				}), "풀어 둔 모델을 받지 않았습니다");
				List<RenderType> expected = submit.quads().stream().map(BakedQuad::materialInfo)
					.map(material -> submit.foilType() == ItemStackRenderState.FoilType.STANDARD ? material.itemGlintRenderType() : material.itemRenderType()).distinct().toList();
				check(asked.stream().distinct().toList().equals(expected), "그리는 방법이 다릅니다: " + asked + ", " + expected);
			}

			check(ItemModelWriter.fastQuads() - before == quads, "면 " + quads + "개 가운데 빠른 길로 쓴 것이 " + (ItemModelWriter.fastQuads() - before) + "개입니다");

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

	/** 외곽선, 나침반처럼 따로 반짝이는 것, 면이 없는 것은 받지 않는다. 받지 않을 때는 버퍼를 달라고 하지도 않는다. */
	private static void testLeftToVanilla(ClientGameTestContext context) {
		context.runOnClient(minecraft -> {
			Captured item = capture(minecraft, model("solid0")).getFirst();
			PoseStack.Pose pose = new PoseStack().last();
			ItemModelWriter writer = new ItemModelWriter();
			warmUp(writer, List.of(submit(item, pose, 0, 0, 0, item.quads.all(), ItemStackRenderState.FoilType.NONE)));

			for (ItemFeatureRenderer.Submit submit : List.of(
				submit(item, pose, 0, 0, 0xFFFFFFFF, item.quads.all(), ItemStackRenderState.FoilType.NONE),
				submit(item, pose, 0, 0, 0, item.quads.all(), ItemStackRenderState.FoilType.SPECIAL),
				submit(item, pose, 0, 0, 0, List.of(), ItemStackRenderState.FoilType.NONE)
			)) {
				for (int i = 0; i < 3; i++) {
					writer.begin();
					check(!writer.submit(submit, type -> {
						throw new AssertionError("받지 않을 것의 버퍼를 달라고 했습니다");
					}), "원래 방식으로 그릴 것을 받았습니다: 면 " + submit.quads().size() + "개, " + submit.foilType() + ", 외곽선 " + submit.outlineColor());
					writer.finish();
				}
			}
		});
	}

	/** 처음 보는 모델이 한꺼번에 많이 나와도 (사람이 몰린 곳에 들어갈 때) 한 번에 조금씩만 푼다. 나머지는 차례가 올 때까지 바닐라가 그린다. */
	private static void testSpread(ClientGameTestContext context) {
		context.runOnClient(minecraft -> {
			Captured item = capture(minecraft, model("solid3")).getFirst();
			List<ItemFeatureRenderer.Submit> submits = new ArrayList<>();

			for (int i = 0; i < 100; i++) {
				submits.add(submit(item, new PoseStack().last(), 0, 0, 0, List.copyOf(new ArrayList<>(item.quads.all())), ItemStackRenderState.FoilType.NONE));
			}

			int size = item.quads.all().size();
			ItemModelWriter writer = new ItemModelWriter();
			long most = 0;
			long longest = 0;
			long taken = 0;
			int rounds = 0;

			while (taken < (long) size * submits.size()) {
				check(rounds++ < 2_000, "여러 번 보여 준 모델을 다 받지 않았습니다: " + taken);
				long before = taken;
				long start = System.nanoTime();
				writer.begin();

				try (ByteBufferBuilder thrown = new ByteBufferBuilder(256)) {
					BufferBuilder away = new BufferBuilder(thrown, PrimitiveTopology.QUADS, DefaultVertexFormat.ENTITY);
					taken = submits.stream().filter(submit -> writer.submit(submit, type -> away)).count() * size;
					writer.finish();
				}

				longest = Math.max(longest, System.nanoTime() - start);
				most = Math.max(most, taken - before);
				LockSupport.parkNanos(6_000_000L);
			}

			CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 처음 보는 모델 {}개(면 {}개)를 {}번에 나눠 풀었습니다 — 한 번에 가장 많이 {}개, 가장 오래 {} ms", submits.size(), taken, rounds, most, longest / 1_000_000.0);
			check(most <= 3_000, "처음 보는 모델을 한 번에 너무 많이 풀었습니다: 면 " + most + "개");
		});
	}

	/** 모델이 들어 있는 캐시. 리소스를 다시 읽으면 비워져야 한다. */
	private static ModelCache filledCache(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> {
			ModelCache cache = new ModelCache();
			List<BakedQuad> quads = capture(minecraft, model("solid0")).getFirst().quads.all();
			cache.get(quads);
			check(cache.get(quads) != null && cache.quads() > 0, "모델을 풀지 않았습니다");
			return cache;
		});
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
			check(cache.get(quads) != null, "다시 본 모델을 풀지 않았습니다");
			cache.clear();
			check(cache.quads() == 0 && cache.get(quads) == null, "껐는데 풀어 둔 모델이 남아 있습니다: " + cache.quads());
			// 한 번에 조금씩만 풀지만, 큰 모델 하나는 통째로 푼다. 큰 모델을 볼 때마다 시간이 지난 것으로 한다.
			List<BakedQuad> large = Collections.nCopies(20_000 / quads.size(), quads).stream().flatMap(List::stream).toList();
			long later = now + 18_000_000_000L;

			for (int i = 0; i < ModelCache.MAX_QUADS / large.size() + 10; i++) {
				List<BakedQuad> copy = List.copyOf(new ArrayList<>(large));
				// 가운데에서 한 번은 오래 지난 것으로 한다. 그러지 않으면 봤다고 적어 두는 한도(MAX_SEEN_QUADS)에 먼저 걸린다.
				cache.age(later += i == 13 ? 6_000_000_000L : 10_000_000L);
				cache.get(copy);
				cache.get(copy);
			}

			check(cache.quads() <= ModelCache.MAX_QUADS && cache.quads() > ModelCache.MAX_QUADS - large.size(), "모델을 한도까지만 풀어 두어야 합니다: " + cache.quads());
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
		stack.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("cafeteria_item_test", name));
		return stack;
	}

	private static List<Captured> capture(Minecraft minecraft, ItemStack stack) {
		List<Captured> captured = new ArrayList<>();
		ItemStackRenderState state = new ItemStackRenderState();
		minecraft.getItemModelResolver().updateForNonLiving(state, stack, ItemDisplayContext.FIXED, minecraft.player);
		SubmitNodeCollector collector = (SubmitNodeCollector) Proxy.newProxyInstance(ItemModelTest.class.getClassLoader(), new Class<?>[] {SubmitNodeCollector.class}, (proxy, method, arguments) -> {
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
			String name = i % 7 == 6 ? "glass" : "solid" + i % ItemModelTestPack.SOLID;
			String foil = i % 10 == 9 ? ",\"minecraft:enchantment_glint_override\":true" : "";
			String glow = i % 13 == 12 ? ",Glowing:1b" : "";
			server.runCommand(String.format(Locale.ROOT, "summon item_display %.2f %.2f %.2f {Tags:[\"scene\"],item:{id:\"minecraft:paper\",count:1,components:{\"minecraft:item_model\":\"cafeteria_item_test:%s\"%s}}%s}", (i % 10 - 4.5) * 1.3, y + 0.6, 4 + i / 10 * 2.0, name, foil, glow));
		}

		server.runCommand("summon mannequin 1.5 " + y + " 3 {Tags:[\"scene\"],equipment:{head:{id:\"minecraft:paper\",count:1,components:{\"minecraft:item_model\":\"cafeteria_item_test:solid1\"}},mainhand:{id:\"minecraft:diamond_sword\",count:1}}}");
		server.runCommand("item replace entity @a hotbar.0 with minecraft:paper[minecraft:item_model=\"cafeteria_item_test:solid2\"]");
		server.runCommand("item replace entity @a hotbar.1 with minecraft:paper[minecraft:item_model=\"cafeteria_item_test:glass\"]");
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
		long before = ItemModelWriter.fastQuads();
		BufferedImage on = shot(context, name + "-on", true);
		long written = ItemModelWriter.fastQuads() - before;
		BufferedImage again = shot(context, name + "-off-again", false);
		check(written > 10_000, "켰는데 빠른 길로 쓴 면이 " + written + "개뿐입니다");
		check(colors(off) > 2_000, "장면이 비어 있어 견줄 수 없습니다: 색 " + colors(off) + "가지");
		int control = different(off, again);
		int changed = different(off, on);
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: {} 화면에서 다른 픽셀 — 끈 것끼리 {}, 켠 것과 {} (빠른 길로 쓴 면 {}개)", name, control, changed, written);
		check(control == 0, "끈 것끼리도 화면이 달라서 견줄 수 없습니다: " + control + "픽셀");
		check(changed == 0, "빠른 길이 바닐라와 다르게 그렸습니다: " + changed + "픽셀");
		context.runOnClient(minecraft -> {
			Modules.ITEM_MODELS.setEnabled(true);
			minecraft.gui.hud.toggle();
		});
		server.runCommand("tick unfreeze");
	}

	/** 모듈이나 전체 스위치를 끄면 바로 원래 방식으로 그리고, 켜면 돌아온다. */
	private static void testSwitch(ClientGameTestContext context) {
		// 사용자가 누르는 설정 화면의 스위치로 껐다 켠다 (화면 뒤의 월드는 계속 그려진다).
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.ITEM_MODELS));
		check(fastQuadsWhile(context, ItemModelTest::pressSwitch) == 0 && !Modules.ITEM_MODELS.isSwitchedOn(), "모듈을 껐는데 빠른 길로 그립니다");
		context.takeScreenshot("item-model-settings-off");
		check(fastQuadsWhile(context, ItemModelTest::pressSwitch) > 0 && Modules.ITEM_MODELS.isSwitchedOn(), "모듈을 켰는데 빠른 길로 그리지 않습니다");
		context.setScreen(() -> null);
		check(fastQuadsWhile(context, () -> MasterSwitch.set(false)) == 0, "전체 스위치를 껐는데 빠른 길로 그립니다");
		check(fastQuadsWhile(context, () -> MasterSwitch.set(true)) > 0, "전체 스위치를 켰는데 빠른 길로 돌아오지 않았습니다");
	}

	private static void pressSwitch() {
		Inputs.press(((ModuleSettingsScreen) Game.screen()).enabledButton());
	}

	private static long fastQuadsWhile(ClientGameTestContext context, Runnable change) {
		context.runOnClient(minecraft -> change.run());
		context.waitTicks(3);
		long before = context.computeOnClient(minecraft -> ItemModelWriter.fastQuads());
		context.waitTicks(10);
		return context.computeOnClient(minecraft -> ItemModelWriter.fastQuads()) - before;
	}

	/** 인벤토리의 아이템 그림도 같은 길을 지난다. */
	private static void testInventory(ClientGameTestContext context) {
		BufferedImage[] shots = new BufferedImage[2];

		for (int i = 0; i < 2; i++) {
			boolean enabled = i == 1;
			context.runOnClient(minecraft -> Modules.ITEM_MODELS.setEnabled(enabled));
			// 아이템 그림은 한 번 그려 둔 것을 다시 쓰므로 화면을 새로 연다.
			context.setScreen(() -> null);
			context.waitTicks(20);
			context.setScreen(() -> new InventoryScreen(Minecraft.getInstance().player));
			context.waitTicks(10);
			shots[i] = readImage(context.takeScreenshot("item-model-inventory-" + (enabled ? "on" : "off")));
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

	/** 마법 부여로 반짝이는 아이템만 있어도 빠른 길로 그린다. 보이는 모습이 같은지는 testSamePicture 의 장면에 섞여 있어서 거기서 본다. */
	private static void testGlint(ClientGameTestContext context, TestServerContext server, int y) {
		server.runCommand("kill @e[tag=scene]");
		server.runCommand("clear @a");
		context.waitTicks(20);
		check(fastQuadsWhile(context, () -> Modules.ITEM_MODELS.setEnabled(true)) == 0, "아이템을 모두 치웠는데 빠른 길로 그리는 것이 있습니다");
		server.runCommand("summon item_display 0.5 " + (y + 1.5) + " 3 {Tags:[\"scene\"],item:{id:\"minecraft:paper\",count:1,components:{\"minecraft:item_model\":\"cafeteria_item_test:solid1\",\"minecraft:enchantment_glint_override\":true}}}");
		context.waitTicks(20);
		long written = fastQuadsWhile(context, () -> { });
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 반짝이는 아이템 — 빠른 길로 쓴 면 {}개", written);
		check(written > 0, "마법 부여로 반짝이는 아이템을 빠른 길로 그리지 않습니다");
	}

	/** 움직이는 텍스처가 계속 움직인다. Sodium 은 그린 텍스처만 움직이므로, 그렸다고 알리지 않으면 여기서 멈춘다. */
	private static void testMovingTexture(ClientGameTestContext context, TestServerContext server, int y) {
		server.runCommand("kill @e[tag=scene]");
		server.runCommand("summon item_display 0.5 " + (y + 1.5) + " 3 {Tags:[\"moving\"],item:{id:\"minecraft:paper\",count:1,components:{\"minecraft:item_model\":\"cafeteria_item_test:moving\"}},brightness:{sky:15,block:15}}");
		context.runOnClient(minecraft -> {
			Modules.ITEM_MODELS.setEnabled(true);
			// 손에 든 모델이 재는 자리를 가리지 않게 빈 칸을 고른다.
			minecraft.player.getInventory().setSelectedSlot(8);
		});
		context.waitTicks(20);
		int red = 0;
		int blue = 0;

		for (int i = 0; i < 12; i++) {
			BufferedImage image = readImage(context.takeScreenshot("item-model-moving"));
			int color = image.getRGB(image.getWidth() / 2 - 20, image.getHeight() / 2 - 20);

			if ((color >> 16 & 0xFF) > 100 && (color & 0xFF) < 60) {
				red++;
			} else if ((color & 0xFF) > 100 && (color >> 16 & 0xFF) < 60) {
				blue++;
			}

			context.waitTicks(7);
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 움직이는 텍스처 — 빨강 {}번, 파랑 {}번", red, blue);
		check(red > 1 && blue > 1, "움직이는 텍스처가 멈췄습니다: 빨강 " + red + "번, 파랑 " + blue + "번");
		server.runCommand("kill @e[tag=moving]");
		context.runOnClient(minecraft -> minecraft.player.getInventory().setSelectedSlot(0));
		buildScene(context, server);
	}

	/** Iris 의 셰이더를 켜면 꼭짓점 형식이 늘어난다. 그때는 원래 방식으로 그려야 하고, 끄면 다시 빠른 길로 돌아온다. */
	private static void testShaders(ClientGameTestContext context, TestServerContext server) {
		// Iris 는 월드를 그릴 때만 형식을 늘린다. 핫바의 반짝이는 검은 프레임마다 화면(GUI)에 새로 그려서 셰이더를 켜도 빠른 길로 쓰는 것이 맞으므로 치우고 잰다.
		server.runCommand("item replace entity @a hotbar.2 with minecraft:air");
		shaders(context, true);
		server.runCommand("tick freeze");
		context.waitTicks(20);
		BufferedImage off = shot(context, "item-model-shaders-off", false);
		long before = ItemModelWriter.fastQuads();
		BufferedImage on = shot(context, "item-model-shaders-on", true);
		long fast = ItemModelWriter.fastQuads() - before;
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 셰이더를 켠 화면에서 다른 픽셀 {} (빠른 길로 쓴 면 {}개, 색 {}가지)", different(off, on), fast, colors(on));
		check(colors(on) > 2_000, "셰이더를 켠 화면이 비어 있습니다");
		check(fast == 0, "형식이 다른데 빠른 길로 썼습니다: " + fast);
		check(different(off, on) == 0, "셰이더를 켜면 다르게 그립니다: " + different(off, on) + "픽셀");
		server.runCommand("tick unfreeze");
		shaders(context, false);
		context.waitTicks(20);
		before = ItemModelWriter.fastQuads();
		context.waitTicks(5);
		check(ItemModelWriter.fastQuads() > before, "셰이더를 껐는데 빠른 길로 돌아오지 않았습니다");
	}

	private static void shaders(ClientGameTestContext context, boolean on) {
		context.runOnClient(minecraft -> {
			try {
				Class<?> iris = Class.forName("net.irisshaders.iris.Iris");
				Path pack = ((Path) iris.getMethod("getShaderpacksDirectory").invoke(null)).resolve("cafeteria_item_test/shaders");
				Files.createDirectories(pack);
				Files.writeString(pack.resolve("final.vsh"), "#version 330 compatibility\nout vec2 uv;\nvoid main() { gl_Position = ftransform(); uv = gl_MultiTexCoord0.xy; }\n");
				Files.writeString(pack.resolve("final.fsh"), "#version 330 compatibility\nuniform sampler2D colortex0;\nin vec2 uv;\nout vec4 color;\nvoid main() { color = vec4(texture(colortex0, uv).rgb, 1.0); }\n");
				Object config = iris.getMethod("getIrisConfig").invoke(null);
				config.getClass().getMethod("setShaderPackName", String.class).invoke(config, "cafeteria_item_test");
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

	// ---- 도우미

	private static BufferedImage shot(ClientGameTestContext context, String name, boolean enabled) {
		context.runOnClient(minecraft -> Modules.ITEM_MODELS.setEnabled(enabled));
		// 모델은 여러 프레임에 나눠 푼다. 다 푼 뒤의 화면을 찍는다.
		context.waitTicks(20);
		return readImage(context.takeScreenshot(name));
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
	}}
