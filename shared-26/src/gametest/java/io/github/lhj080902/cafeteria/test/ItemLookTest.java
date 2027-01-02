package io.github.lhj080902.cafeteria.test;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.MasterSwitch;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.compat.Game;
import io.github.lhj080902.cafeteria.compat.Keys;
import io.github.lhj080902.cafeteria.gui.Motion;
import io.github.lhj080902.cafeteria.itemlooks.ItemLooks;
import io.github.lhj080902.cafeteria.module.ItemLooksModule;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.entity.state.ItemClusterRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.level.storage.LevelResource;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static io.github.lhj080902.cafeteria.test.ChatTests.chatInputBox;
import static io.github.lhj080902.cafeteria.test.Checks.*;
import static io.github.lhj080902.cafeteria.test.PairHelpers.chatScreen;
import static io.github.lhj080902.cafeteria.test.PairHelpers.readChat;

/**
 * 아이템 모습 바꾸기(itemlooks 패키지)의 검사: 명령어로 바꾸면 내가 든 아이템과 내 인벤토리의 아이템만 다른 모습이 되는지를
 * 게임이 고른 그림의 이름과 화면의 색으로 본다. 팩은 {@link ItemLookTestPack} 이 만들어 월드 폴더에 넣는다
 * (바닐라는 월드에 든 팩을 서버가 보낸 팩과 똑같이 다룬다).
 */
public class ItemLookTest implements FabricClientGameTest {
	private static final int TIMEOUT = 20 * 120;
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("cafeteria-item-looks.json");
	private static final ItemDisplayContext HAND = ItemDisplayContext.FIRST_PERSON_RIGHT_HAND;

	private static final List<String> RED = new java.util.ArrayList<>();

	private interface Body {
		void run() throws Exception;
	}

	private static void red(String name, Body body) {
		CafeteriaClient.LOGGER.info("RED 시작 {}", name);

		try {
			body.run();
		} catch (Throwable e) {
			RED.add(name + ": " + e);
			CafeteriaClient.LOGGER.error("RED 예외 {}", name, e);
		}
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			RED.add(message);
			CafeteriaClient.LOGGER.error("RED 실패 {}", message);
		}
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		Motion.setEnabled(false);

		// 서버 리소스팩 테스트만 돌리라고 요청받았으면 건너뛴다.
		if (ServerResourcePackTest.requested()) {
			return;
		}

		check(!new ItemLooksModule().isSwitchedOn(), "아이템 모습 바꾸기는 기본으로 꺼져 있어야 합니다");
		boolean switchedOn = Modules.ITEM_LOOKS.isSwitchedOn();

		try {
			Files.deleteIfExists(FILE);
			TestWorldSave save;

			try (TestSingleplayerContext world = context.worldBuilder().create()) {
				save = world.getWorldSave();
			}

			Path pack = save.getSaveDirectory().resolve(LevelResource.MAP_RESOURCE_FILE.id());
			ItemLookTestPack.write(pack, false);

			try (TestSingleplayerContext world = open(context, save)) {
				TestServerContext server = world.getServer();
				red("testOff", () -> testOff(context, server));
				red("testNames", () -> testNames(context, server));
				red("testChat", () -> testChat(context, server));
				red("testOnlyMine", () -> testOnlyMine(context, server));
				red("testHotbarSlide", () -> testHotbarSlide(context));
				red("testStates", () -> testStates(context, server));
				red("testUsing", () -> testUsing(context, server));
				red("testFlagsAndTexts", () -> testFlagsAndTexts(context, server));
				red("testTint", () -> testTint(context, server));
				red("testMessages", () -> testMessages(context, server));
				red("testSwitch", () -> testSwitch(context, server));
				red("testReload", () -> testReload(context, server));
			}

			waitForResources(context);
			ItemLookTestPack.write(pack, true);

			try (TestSingleplayerContext world = open(context, save)) {
				red("testRejoin", () -> testRejoin(context, world.getServer()));
				red("testReset", () -> testReset(context, world.getServer()));
			}

			waitForResources(context);
			Files.deleteIfExists(FILE);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		} finally {
			context.runOnClient(minecraft -> Modules.ITEM_LOOKS.setEnabled(switchedOn));
		}

		if (!RED.isEmpty()) {
			throw new AssertionError(RED.size() + "개 실패\n" + String.join("\n", RED));
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 아이템 모습 바꾸기 검사를 통과했습니다");
	}

	/** 꺼 두면 명령어는 꺼져 있다고만 답하고, 팩도 읽지 않는다. */
	private static void testOff(ClientGameTestContext context, TestServerContext server) {
		context.runOnClient(minecraft -> Modules.ITEM_LOOKS.setEnabled(false));
		hold(context, server, numbered(Items.STONE_SWORD, 1));

		for (String typed : List.of("set gun/magenta", "reset", "info")) {
			expectReply(context, typed, translated(context, "cafeteria.looks.off"));
		}

		context.waitTicks(5);
		expectHeld(context, "gun/red", "꺼 두었을 때");
		List<String> names = context.computeOnClient(minecraft -> ItemLooks.names());
		check(names.isEmpty(), "꺼 두었는데 고를 수 있는 이름이 있습니다: " + names);
	}

	/** 고를 수 있는 것은 서버 팩의 모습뿐이다. 몬스터의 몸 조각과 바닐라의 것은 없다. 지금 든 것의 이름은 info 가 알려 준다. */
	private static void testNames(ClientGameTestContext context, TestServerContext server) {
		context.runOnClient(minecraft -> Modules.ITEM_LOOKS.setEnabled(true));
		waitForNames(context);
		List<String> names = context.computeOnClient(minecraft -> ItemLooks.names());
		check(names.equals(List.of("bow/fancy", "bow/plain", "flag/off", "flag/on", "gun/magenta", "gun/magentaaiming", "gun/red", "gun/red_aiming", "gun/red_sprinting",
			"item/bow", "item/feather", "item/leather_horse_armor", "item/paper", "item/stick", "item/stone_sword", "looktest:tool/magenta", "text/one", "text/two", "tint/first", "tint/second")),
			"고를 수 있는 이름이 다릅니다: " + names);
		hold(context, server, numbered(Items.STONE_SWORD, 1));
		expectReply(context, "info", translated(context, "cafeteria.looks.info", "gun/red"));
		// 서버 팩에 없는 아이템도 지금 모습의 이름은 안다.
		hold(context, server, new ItemStack(Items.DIAMOND));
		expectReply(context, "info", translated(context, "cafeteria.looks.info", "item/diamond"));
	}

	/** 채팅에 치다가 Tab 을 누르면 그 글자가 든 이름이 차례로 나온다. 그대로 보내면 바뀐다. */
	private static void testChat(ClientGameTestContext context, TestServerContext server) {
		TestInput input = context.getInput();
		String command = "/cafeteria look set ";
		hold(context, server, numbered(Items.STONE_SWORD, 1));
		// 목록 위에 있는 마우스는 이름을 고른다.
		input.setCursorPos(1, 1);
		context.setScreen(() -> chatScreen(command + "magenta"));
		context.waitTicks(2);
		input.pressKey(Keys.TAB);

		for (String name : List.of("gun/magenta", "gun/magentaaiming", "looktest:tool/magenta")) {
			input.pressKey(Keys.TAB);
			String text = context.computeOnClient(minecraft -> chatInputBox(minecraft).getValue());
			check(text.equals(command + name), "Tab 으로 채운 글이 다릅니다: " + text + " (기대 " + command + name + ")");
		}

		context.setScreen(() -> chatScreen(command + "mob/bone"));
		context.waitTicks(2);
		input.pressKey(Keys.TAB);
		input.pressKey(Keys.TAB);
		String text = context.computeOnClient(minecraft -> chatInputBox(minecraft).getValue());
		check(text.equals(command + "mob/bone"), "고를 수 없는 이름이 Tab 으로 채워졌습니다: " + text);

		context.setScreen(() -> chatScreen(command + "gun/magenta"));
		context.waitTicks(2);
		input.pressKey(Keys.ENTER);
		context.waitTicks(2);
		expectHeld(context, "gun/magenta", "채팅에 쳐서 보낸 뒤");
		expectReply(context, "reset", translated(context, "cafeteria.looks.reset", "gun/red"));
		context.waitTick();
		expectHeld(context, "gun/red", "되돌린 뒤");
	}

	/** 내가 든 것과 내 인벤토리의 것만 바뀐다. 아이템 자체는 바뀌지 않는다. */
	private static void testOnlyMine(ClientGameTestContext context, TestServerContext server) {
		ItemStack sword = numbered(Items.STONE_SWORD, 1);
		hold(context, server, sword);
		context.waitTicks(10);
		Path before = context.takeScreenshot("item-look-original");
		check(magentaArea(before)[0] == 0 && isRed(hotbarColor(context, before)), "바꾸기 전의 모습이 빨강이 아닙니다 (이 검사의 전제)");
		expectReply(context, "set gun/magenta", translated(context, "cafeteria.looks.changed", "gun/red", "gun/magenta"));
		context.waitTicks(3);
		expectHeld(context, "gun/magenta", "바꾼 뒤");
		Path after = context.takeScreenshot("item-look-changed");
		int[] hand = magentaArea(after);
		check(hand[0] > 2_000, "손에 든 것이 화면에서 바뀌지 않았습니다: 자홍색 " + hand[0] + "픽셀");
		check(isMagentaLook(hotbarColor(context, after)), "핫바의 그림이 바뀌지 않았습니다");

		Map<String, String> shown = new LinkedHashMap<>();
		context.runOnClient(minecraft -> {
			LocalPlayer player = minecraft.player;
			ItemStack mine = player.getMainHandItem();
			ItemStack carried = mine.copy();
			player.containerMenu.setCarried(carried);
			shown.put("커서에 든 것", picture(minecraft, carried, ItemDisplayContext.GUI, player));
			player.containerMenu.setCarried(ItemStack.EMPTY);
			shown.put("3인칭의 내 손", picture(((ArmedEntityRenderState) extract(minecraft, player)).rightHandItemState));
		});
		shown.forEach((where, picture) -> check(picture.equals("gun/magenta"), where + "이(가) 바뀌지 않았습니다: " + picture));

		shown.clear();
		context.runOnClient(minecraft -> {
			ItemStack mine = minecraft.player.getMainHandItem();
			// 내 것과 똑같은 물건이라도 내 인벤토리에 있는 것이 아니면 그대로다 (상자, 조합법, 상점).
			shown.put("인벤토리에 없는 것", picture(minecraft, mine.copy(), ItemDisplayContext.GUI, minecraft.player));
			RemotePlayer other = new RemotePlayer(minecraft.level, new GameProfile(UUID.randomUUID(), "Tester"));
			other.setItemInHand(InteractionHand.MAIN_HAND, mine);
			shown.put("다른 사람의 손", picture(((ArmedEntityRenderState) extract(minecraft, other)).rightHandItemState));
			ArmorStand stand = new ArmorStand(minecraft.level, 0, 0, 0);
			stand.setItemSlot(EquipmentSlot.MAINHAND, mine);
			shown.put("갑옷 거치대", picture(((ArmedEntityRenderState) extract(minecraft, stand)).rightHandItemState));
			shown.put("떨어진 것", picture(((ItemClusterRenderState) extract(minecraft, new ItemEntity(minecraft.level, 0, 0, 0, mine))).item));

			for (ItemDisplayContext display : List.of(ItemDisplayContext.HEAD, ItemDisplayContext.GROUND, ItemDisplayContext.FIXED, ItemDisplayContext.NONE)) {
				shown.put("손이 아닌 곳(" + display + ")", picture(minecraft, mine, display, minecraft.player));
			}
		});
		shown.forEach((where, picture) -> check(picture.equals("gun/red"), where + "까지 바뀌었습니다: " + picture));

		red("testScreens", () -> testScreens(context, server));
		check(context.computeOnClient(minecraft -> ItemStack.matches(minecraft.player.getMainHandItem(), sword)), "모습만 바꿔야 하는데 아이템이 바뀌었습니다");
		check(server.computeOnServer(running -> ItemStack.matches(running.getPlayerList().getPlayers().getFirst().getMainHandItem(), sword)), "모습만 바꿔야 하는데 서버의 아이템이 바뀌었습니다");
	}

	/** 상자를 열면 상자 안의 것은 그대로이고 아래의 내 칸만 바뀌어 있다. 인벤토리 화면도 본다. */
	private static void testScreens(ClientGameTestContext context, TestServerContext server) {
		SimpleContainer chest = new SimpleContainer(27);
		chest.setItem(0, numbered(Items.STONE_SWORD, 1));
		server.runOnServer(running -> running.getPlayerList().getPlayers().getFirst().openMenu(new SimpleMenuProvider((id, inventory, opener) -> ChestMenu.threeRows(id, inventory, chest), Component.literal("chest"))));
		context.waitFor(minecraft -> Game.screen() instanceof ContainerScreen && minecraft.player.containerMenu.getSlot(0).hasItem());
		context.waitTicks(5);
		BufferedImage image = readImage(context.takeScreenshot("item-look-chest"));
		// 상자 화면은 176x168, 인벤토리 화면은 176x166 이고 가운데에 놓인다. 칸의 가운데를 본다.
		int[] gui = guiSize(context);
		check(isRed(colorAt(context, image, (gui[0] - 176) / 2.0 + 16, (gui[1] - 168) / 2.0 + 26)), "상자 안의 것까지 바뀌었습니다");
		check(isMagentaLook(colorAt(context, image, (gui[0] - 176) / 2.0 + 16, (gui[1] - 168) / 2.0 + 151)), "상자 화면에서 내 칸의 것이 바뀌지 않았습니다");
		context.runOnClient(minecraft -> minecraft.player.closeContainer());
		context.waitTicks(5);

		context.setScreen(() -> new InventoryScreen(Minecraft.getInstance().player));
		context.waitTicks(5);
		image = readImage(context.takeScreenshot("item-look-inventory"));
		check(isMagentaLook(colorAt(context, image, (gui[0] - 176) / 2.0 + 16, (gui[1] - 166) / 2.0 + 150)), "인벤토리 화면에서 내 칸의 것이 바뀌지 않았습니다");
		context.setScreen(() -> null);
		context.waitTicks(2);
	}

	/** 핫바 빠른 변경이 미끄러뜨리는 물건은 복사본이지만 내 것이다. 원래 모습으로 깜빡이지 않는다. */
	private static void testHotbarSlide(ClientGameTestContext context) {
		TestInput input = context.getInput();
		boolean switchedOn = Modules.HOTBAR_CYCLE.isSwitchedOn();
		context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(true));
		input.holdKey(CafeteriaClient.hotbarCycleKey);
		input.pressKey(options -> options.keyHotbarSlots[1]);
		context.waitTick();
		String sliding = context.computeOnClient(minecraft -> picture(minecraft, Modules.HOTBAR_CYCLE.previousStack(0), ItemDisplayContext.GUI, minecraft.player));
		input.pressKey(options -> options.keyHotbarSlots[0]);
		input.releaseKey(CafeteriaClient.hotbarCycleKey);
		// 서버와 맞춰 보는 것이 끝날 때까지 기다린다.
		context.waitFor(minecraft -> !Modules.HOTBAR_CYCLE.checking());
		context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(switchedOn));
		check(sliding.equals("gun/magenta"), "핫바가 미끄러지는 동안의 모습이 다릅니다: " + sliding);
		expectHeld(context, "gun/magenta", "핫바를 바꿨다 돌아온 뒤");
	}

	/** 서버가 조준·달리기로 번호를 바꾸면 바꾼 쪽의 같은 상태가 된다. 짝이 없는 상태는 원래 모습이다. */
	private static void testStates(ClientGameTestContext context, TestServerContext server) {
		hold(context, server, numbered(Items.STONE_SWORD, 3));
		expectHeld(context, "gun/magentaaiming", "조준하는 동안");
		hold(context, server, numbered(Items.STONE_SWORD, 5));
		expectHeld(context, "gun/red_sprinting", "짝이 없는 상태");
		hold(context, server, numbered(Items.STONE_SWORD, 1));
		expectHeld(context, "gun/magenta", "조준을 푼 뒤");
	}

	/** 활은 당기는 동안에도 바꾼 쪽의 당긴 모습이다. 같은 이름이 다른 아이템에도 있지만 같은 아이템의 것을 쓴다. */
	private static void testUsing(ClientGameTestContext context, TestServerContext server) {
		hold(context, server, numbered(Items.BOW, 1));
		expectReply(context, "set bow/fancy", translated(context, "cafeteria.looks.changed", "bow/plain", "bow/fancy"));
		context.waitTick();
		expectHeld(context, "bow/fancy", "활을 바꾼 뒤");
		String pulling = context.computeOnClient(minecraft -> {
			minecraft.player.startUsingItem(InteractionHand.MAIN_HAND);
			String shown = picture(minecraft, minecraft.player.getMainHandItem(), HAND, minecraft.player);
			minecraft.player.stopUsingItem();
			return shown;
		});
		check(pulling.equals("bow/fancy_pulling"), "활을 당기는 동안의 모습이 다릅니다: " + pulling);
	}

	/** 번호 대신 켜짐·꺼짐이나 글로 갈리는 모습도, 다른 아이템의 모습도 된다. */
	private static void testFlagsAndTexts(ClientGameTestContext context, TestServerContext server) {
		hold(context, server, new ItemStack(Items.BRICK));
		expectReply(context, "set flag/on", translated(context, "cafeteria.looks.changed", "flag/off", "flag/on"));
		context.waitTick();
		expectHeld(context, "flag/on", "켜짐으로 갈리는 모습");
		hold(context, server, new ItemStack(Items.FEATHER));
		expectReply(context, "set text/two", translated(context, "cafeteria.looks.changed", "item/feather", "text/two"));
		context.waitTick();
		expectHeld(context, "text/two", "글로 갈리는 모습");
		hold(context, server, new ItemStack(Items.DIAMOND));
		expectReply(context, "set looktest:tool/magenta", translated(context, "cafeteria.looks.changed", "item/diamond", "looktest:tool/magenta"));
		context.waitTick();
		expectHeld(context, "tool/magenta", "서버 팩에 없는 아이템");
	}

	/** 아이템이 가진 색(염색, 등급)은 모습을 바꿔도 남는다. */
	private static void testTint(ClientGameTestContext context, TestServerContext server) {
		ItemStack paper = new ItemStack(Items.PAPER);
		paper.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(1.0F), List.of(), List.of(), List.of(ItemLookTestPack.MAGENTA)));
		hold(context, server, paper);
		expectReply(context, "set tint/second", translated(context, "cafeteria.looks.changed", "tint/first", "tint/second"));
		context.waitTicks(3);
		expectHeld(context, "tint/second", "색을 입은 아이템을 바꾼 뒤");
		int[] color = hotbarColor(context, context.takeScreenshot("item-look-tint"));
		check(isMagentaLook(color), "아이템이 가진 색이 사라졌습니다: " + color[0] + ", " + color[1] + ", " + color[2]);
	}

	private static void testMessages(ClientGameTestContext context, TestServerContext server) {
		hold(context, server, numbered(Items.STONE_SWORD, 1));
		expectReply(context, "info", translated(context, "cafeteria.looks.info_changed", "gun/magenta", "gun/red"));
		expectReply(context, "set gun/nothing", translated(context, "cafeteria.looks.unknown", "gun/nothing"));
		// 바닐라의 모습은 서버 팩의 것이 아니다.
		expectReply(context, "set item/diamond", translated(context, "cafeteria.looks.unknown", "item/diamond"));
		expectHeld(context, "gun/magenta", "없는 이름을 친 뒤");

		ItemStack strange = new ItemStack(Items.STICK);
		strange.set(DataComponents.ITEM_MODEL, Identifier.parse("looktest:nothing"));
		hold(context, server, strange);
		expectReply(context, "set gun/magenta", translated(context, "cafeteria.looks.unnamed"));

		// 주 손이 비었으면 다른 손의 것이다.
		hold(context, server, ItemStack.EMPTY);
		give(context, server, Inventory.SLOT_OFFHAND, numbered(Items.STONE_SWORD, 1));
		expectReply(context, "info", translated(context, "cafeteria.looks.info_changed", "gun/magenta", "gun/red"));
		String shown = context.computeOnClient(minecraft -> picture(minecraft, minecraft.player.getOffhandItem(), ItemDisplayContext.FIRST_PERSON_LEFT_HAND, minecraft.player));
		check(shown.equals("gun/magenta"), "왼손에 든 것이 바뀌지 않았습니다: " + shown);
		give(context, server, Inventory.SLOT_OFFHAND, ItemStack.EMPTY);

		for (String typed : List.of("set gun/magenta", "reset", "info")) {
			expectReply(context, typed, translated(context, "cafeteria.looks.empty_hand"));
		}
	}

	/** 끄면 바로 원래 모습이고, 켜면 바꿔 둔 그대로다. */
	private static void testSwitch(ClientGameTestContext context, TestServerContext server) {
		hold(context, server, numbered(Items.STONE_SWORD, 1));
		expectHeld(context, "gun/magenta", "끄기 전");
		context.runOnClient(minecraft -> Modules.ITEM_LOOKS.setEnabled(false));
		context.waitTick();
		expectHeld(context, "gun/red", "모듈을 끈 뒤");
		context.runOnClient(minecraft -> Modules.ITEM_LOOKS.setEnabled(true));
		context.waitTick();
		expectHeld(context, "gun/magenta", "모듈을 다시 켠 뒤");
		context.runOnClient(minecraft -> MasterSwitch.set(false));
		context.waitTick();
		expectHeld(context, "gun/red", "전체 스위치를 끈 뒤");
		context.runOnClient(minecraft -> MasterSwitch.set(true));
		context.waitTick();
		expectHeld(context, "gun/magenta", "전체 스위치를 다시 켠 뒤");
	}

	/** 리소스를 다시 읽어도 그대로다. */
	private static void testReload(ClientGameTestContext context, TestServerContext server) {
		hold(context, server, numbered(Items.STONE_SWORD, 1));
		CompletableFuture<Void> reloaded = context.computeOnClient(Minecraft::reloadResourcePacks);
		context.waitFor(minecraft -> reloaded.isDone() && minecraft.gui.overlay() == null, TIMEOUT);
		waitForNames(context);
		context.waitTick();
		expectHeld(context, "gun/magenta", "리소스를 다시 읽은 뒤");
	}

	/** 나갔다 와도 그대로이고, 서버가 팩을 고쳐 번호가 밀려도 이름으로 찾는다. 없어진 모습은 원래대로 보이지만 적어 둔 것은 지우지 않는다. */
	private static void testRejoin(ClientGameTestContext context, TestServerContext server) throws IOException {
		waitForNames(context);
		hold(context, server, numbered(Items.STONE_SWORD, 1));
		expectHeld(context, "gun/magenta", "다시 들어와서");
		hold(context, server, numbered(Items.BOW, 1));
		expectHeld(context, "bow/plain", "없어진 모습");
		expectReply(context, "info", translated(context, "cafeteria.looks.missing", "bow/plain", "bow/fancy"));
		JsonObject looks = JsonParser.parseString(Files.readString(FILE)).getAsJsonObject().getAsJsonObject("servers").getAsJsonObject("singleplayer").getAsJsonObject("looks");
		check(looks.get("bow/plain").getAsString().equals("bow/fancy") && looks.get("gun/red").getAsString().equals("gun/magenta"), "적어 둔 것이 다릅니다: " + looks);
	}

	/** 되돌리면 조준한 모습까지 원래대로다. */
	private static void testReset(ClientGameTestContext context, TestServerContext server) {
		hold(context, server, numbered(Items.STONE_SWORD, 1));
		expectReply(context, "reset", translated(context, "cafeteria.looks.reset", "gun/red"));
		context.waitTick();
		expectHeld(context, "gun/red", "되돌린 뒤");
		expectReply(context, "reset", translated(context, "cafeteria.looks.not_changed", "gun/red"));
		hold(context, server, numbered(Items.STONE_SWORD, 3));
		expectHeld(context, "gun/red_aiming", "되돌린 뒤 조준하는 동안");
	}

	// ---- 도우미

	/** 팩이 든 월드를 연다. 팩을 다 읽고 나서 돌아온다. */
	private static TestSingleplayerContext open(ClientGameTestContext context, TestWorldSave save) {
		TestSingleplayerContext world = save.open();
		waitForResources(context);
		// 크리에이티브면 인벤토리 화면이 다른 것으로 바뀐다.
		world.getServer().runCommand("gamemode survival @a");
		world.getServer().runCommand("time set noon");
		world.getConnection().waitForChunksRender();
		return world;
	}

	private static void waitForResources(ClientGameTestContext context) {
		context.waitTicks(5);
		context.waitFor(minecraft -> minecraft.gui.overlay() == null, TIMEOUT);
	}

	private static void waitForNames(ClientGameTestContext context) {
		context.waitFor(minecraft -> !ItemLooks.names().isEmpty(), TIMEOUT);
	}

	private static ItemStack numbered(Item item, float number) {
		ItemStack stack = new ItemStack(item);
		stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(number), List.of(), List.of(), List.of()));
		return stack;
	}

	/** 핫바 첫 칸을 손에 들고 그 칸의 물건을 바꾼다. 클라이언트가 받을 때까지 기다린다. */
	private static void hold(ClientGameTestContext context, TestServerContext server, ItemStack stack) {
		context.runOnClient(minecraft -> minecraft.player.getInventory().setSelectedSlot(0));
		give(context, server, 0, stack);
		context.waitTick();
	}

	private static void give(ClientGameTestContext context, TestServerContext server, int slot, ItemStack stack) {
		server.runOnServer(running -> running.getPlayerList().getPlayers().getFirst().getInventory().setItem(slot, stack.copy()));
		context.waitFor(minecraft -> ItemStack.matches(minecraft.player.getInventory().getItem(slot), stack));
	}

	/** 명령어를 치고, 채팅에 나온 답이 이 글 한 줄인지 본다. */
	private static void expectReply(ClientGameTestContext context, String typed, String expected) {
		List<String> lines = context.computeOnClient(minecraft -> {
			Game.chat().clearMessages(false);
			minecraft.player.connection.sendCommand("cafeteria look " + typed);
			return readChat(minecraft);
		});
		// 채팅 시간이 줄 앞에 붙는다.
		check(lines.size() == 1 && lines.getFirst().endsWith(expected), "'/cafeteria look " + typed + "' 의 답이 다릅니다: " + lines + " (기대 " + expected + ")");
	}

	/** 손에 든 것이 1인칭에서 이 모습인지 본다. */
	private static void expectHeld(ClientGameTestContext context, String expected, String when) {
		String shown = context.computeOnClient(minecraft -> picture(minecraft, minecraft.player.getMainHandItem(), HAND, minecraft.player));
		check(shown.equals(expected), when + " 손에 든 것의 모습이 다릅니다: " + shown + " (기대 " + expected + ")");
	}

	private static Object extract(Minecraft minecraft, Entity entity) {
		// 월드에 넣지 않은 엔티티는 번호가 없어서 그릴 수 없다.
		if (entity != minecraft.player) {
			entity.setId(Integer.MAX_VALUE);
		}

		return minecraft.getEntityRenderDispatcher().extractEntity(entity, 1.0F);
	}

	/** 게임이 이 아이템에 고른 모습. */
	private static String picture(Minecraft minecraft, ItemStack stack, ItemDisplayContext display, ItemOwner owner) {
		ItemStackRenderState state = new ItemStackRenderState();
		minecraft.getItemModelResolver().updateForTopItem(state, stack, display, minecraft.level, owner, 0);
		return picture(state);
	}

	/** 고른 모습의 그림 이름. 검사용 팩의 것이면 모습의 경로만. */
	private static String picture(ItemStackRenderState state) {
		var picked = state.pickParticleMaterial(RandomSource.create());
		String name = picked == null ? "(없음)" : picked.sprite().contents().name().toString();
		return name.startsWith(ItemLookTestPack.PICTURES) ? name.substring(ItemLookTestPack.PICTURES.length()) : name;
	}

	/** 스크린샷에서 핫바 첫 칸의 가운데 색. */
	private static int[] hotbarColor(ClientGameTestContext context, Path screenshot) {
		int[] gui = guiSize(context);
		return colorAt(context, readImage(screenshot), gui[0] / 2.0 - 80, gui[1] - 11);
	}

	/** 자홍색 모습인지 (빛이 어두워도). 빨강은 파랑이 낮아서 들지 않는다. */
	private static boolean isMagentaLook(int[] color) {
		return color[0] >= color[1] + 60 && color[2] >= color[1] + 60 && Math.abs(color[0] - color[2]) < 30;
	}
}
