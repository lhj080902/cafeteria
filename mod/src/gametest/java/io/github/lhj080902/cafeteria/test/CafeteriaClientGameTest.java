package io.github.lhj080902.cafeteria.test;

import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.compat.Canvas;
import io.github.lhj080902.cafeteria.config.ConfigManager;
import io.github.lhj080902.cafeteria.fastpack.FastPack;
import io.github.lhj080902.cafeteria.fastpack.FastPackState;
import io.github.lhj080902.cafeteria.fastpack.ServerPackOrder;
import io.github.lhj080902.cafeteria.gui.CafeteriaScreen;
import io.github.lhj080902.cafeteria.gui.ChatSearchBar;
import io.github.lhj080902.cafeteria.gui.Motion;
import io.github.lhj080902.cafeteria.gui.Palette;
import io.github.lhj080902.cafeteria.module.KoreanChatModule;
import io.github.lhj080902.cafeteria.gui.ContainerPreviewTooltip;
import io.github.lhj080902.cafeteria.gui.HudEditScreen;
import io.github.lhj080902.cafeteria.gui.ModuleSettingsScreen;
import io.github.lhj080902.cafeteria.hud.HudElement;
import io.github.lhj080902.cafeteria.hud.InventoryHud;
import io.github.lhj080902.cafeteria.module.ContainerPreviewModule;
import io.github.lhj080902.cafeteria.module.ElytraSwapModule;
import io.github.lhj080902.cafeteria.module.FastPackModule;
import io.github.lhj080902.cafeteria.module.HealthBarModule;
import io.github.lhj080902.cafeteria.module.MacroModule;
import io.github.lhj080902.cafeteria.module.Module;
import io.github.lhj080902.cafeteria.module.ModuleAction;
import com.mojang.blaze3d.platform.InputConstants;
import io.github.lhj080902.cafeteria.gui.MacroScreen;
import io.github.lhj080902.cafeteria.module.NoFogModule;
import io.github.lhj080902.cafeteria.module.setting.NumberSetting;
import io.github.lhj080902.cafeteria.render.HealthBarRenderer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestClientWorldContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.GuiMessageTag;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.FogParameters;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MessageSignature;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackCompatibility;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.util.Mth;
import net.minecraft.util.Unit;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.inventory.tooltip.BundleTooltip;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.SeededContainerLoot;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import org.joml.Vector4f;
import org.lwjgl.glfw.GLFW;

import java.awt.image.BufferedImage;
import java.io.Writer;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;

import static io.github.lhj080902.cafeteria.test.ChatTests.*;
import static io.github.lhj080902.cafeteria.test.Checks.*;
import static io.github.lhj080902.cafeteria.test.FastPackTests.*;
import static io.github.lhj080902.cafeteria.test.HudTests.*;
import static io.github.lhj080902.cafeteria.test.Inputs.*;
import static io.github.lhj080902.cafeteria.test.ModuleTests.*;
import static io.github.lhj080902.cafeteria.test.PairChatTests.*;
import static io.github.lhj080902.cafeteria.test.PairFastPackTests.*;
import static io.github.lhj080902.cafeteria.test.PairHelpers.*;
import static io.github.lhj080902.cafeteria.test.PairHudTests.*;
import static io.github.lhj080902.cafeteria.test.PairModuleTests.*;
import static io.github.lhj080902.cafeteria.test.PairScreenTests.*;
import static io.github.lhj080902.cafeteria.test.PairWorldTests.*;
import static io.github.lhj080902.cafeteria.test.ScreenTests.*;
import static io.github.lhj080902.cafeteria.test.WorldTests.*;

/**
 * 실제 클라이언트를 띄워서 Cafeteria 모듈이 게임 안에서 동작하는지 확인한다.
 * 실행: ./gradlew runClientGameTest (화면이 없는 환경에서는 xvfb-run 으로 감싼다)
 * 스크린샷은 build/run/clientGameTest/screenshots 에 저장된다.
 *
 * 네 판이 같은 테스트와 도우미는 shared/src/gametest 의 Checks, Inputs 와 주제별 클래스(HudTests, ScreenTests, ChatTests,
 * ModuleTests, FastPackTests, WorldTests)에 있다. 1.20.1 과 1.21.4 가 같은 것은 shared-1x/src/gametest 의 PairHelpers 와
 * 주제별 클래스(PairHudTests, PairScreenTests, PairChatTests, PairModuleTests, PairFastPackTests, PairWorldTests)에 있다.
 * 판마다 다른 도우미 가운데 그 공통 코드가 부르는 것은 이 폴더의 TreeHelpers 에 있다. 모두 import static 으로 부른다.
 * 이 파일에는 이 판의 runTest(부르는 차례)와 아래 테스트 49개, 그리고 그것들만 쓰는 도우미 25개를 남겼다:
 *  - 1.20.1 에 없는 테스트 (겉날개 스왑. 1.20.1 에는 이 기능이 없다):
 *     testElytraSwapDefaults, testElytraSwapFromHotbar, testElytraSwapFromInventory, testElytraSwapFromInventoryFullHotbar, testElytraSwapEmptyChest,
 *     testElytraSwapBestChestplate, testElytraSwapReturnsSameChestplate, testElytraSwapSkipsBrokenElytra, testElytraSwapSkipsCursedCandidate,
 *     testElytraSwapBinding, testElytraSwapBlocked, testElytraSwapOversizedStack, testElytraSwapStackedChestplate, testElytraSwapStackedElytra,
 *     testElytraSwapSharedKey, testElytraSwapDoublePress, testElytraSwapCreative, testElytraSwapToughnessTieBreak, testElytraSwapEnchantedTieBreak,
 *     testElytraSwapFullHotbarWearable, testElytraSwapWaitsForHotbarCycle
 *  - 1.20.1 과 내용이 다른 테스트 (기다리는 틱, 문턱값, 바닐라의 이름·구조가 달라 판마다 고친 검사):
 *     testWindowTitle, testKoreanSignAndBook, testKoreanXaeroWaypoint, testChatSearch, testModuleKeyButton, testHotbarCycleVanillaWhenOff,
 *     testHotbarCycleDimensionReset, testHotbarCycleDeathReset, testServerList, testStatusHuds, testPotionIcons, testTitlePlacement, testChatScale,
 *     testNoFog, testInventoryHud, testHudDrawCalls, testContainerPreview, testHealthBar, testMenuScrolling, testSettingWheelAndArrows,
 *     testKeyWarnings, testMacroPanel, testVanillaButtonsUnchanged, testFastPackState, testServerPackOrder, testFastPackLocked, testConfig
 *  - 1.20.1 과 인수의 형식이 다른 테스트:
 *     testMenuBackground
 */
public class CafeteriaClientGameTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		// 게임 테스트는 화면의 움직임을 끈 채로 돈다 (움직임은 testMotion 만 켜고 잰다).
		Motion.setEnabled(false);

		// 서버 리소스팩 호환성 테스트만 돌리라고 요청받았으면 기본 테스트는 건너뛴다.
		if (ServerResourcePackTest.requested()) {
			return;
		}

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestInput input = context.getInput();
			TestServerContext server = world.getServer();
			world.getClientWorld().waitForChunksRender();

			// 플레이어가 남쪽(yaw 0)을 보게 하고, 바로 앞에 움직이지 않는 주민과 돼지를 세운다.
			server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 0 5");
			context.waitTicks(2);
			server.runCommand("execute as @a at @s run summon minecraft:villager ^ ^ ^3 {NoAI:1b,Silent:1b}");
			server.runCommand("execute as @a at @s run summon minecraft:pig ^2 ^ ^4 {NoAI:1b,Silent:1b}");
			context.waitTicks(20);
			// 바닐라는 마우스를 잡은 직후의 첫 이동을 무시하므로, 실제 검사 전에 한 번 움직여 둔다.
			input.moveCursor(1.0, 0.0);
			context.waitTicks(2);
			// 설정 파일 없이 켠 게임(CI)이면 메뉴 키 안내가 핫바 위에 떠 있다 (testFirstHint). 화면을 재는 검사에 걸리지 않게 지운다.
			clearOverlayMessage(context);

			// 채팅 애니메이션과 백그라운드 절약은 기본으로 켜져 있지만, 채팅 픽셀을 재는 검사와 창이 포커스를 받지 못하는
			// 테스트 환경(xvfb)의 FPS 를 흔들지 않도록 다른 검사 동안에는 끈다. 각자의 검사(아래)에서 켜고 확인한다.
			check(Modules.CHAT_ANIMATION.isEnabled() && Modules.BACKGROUND_SAVER.isEnabled(), "채팅 애니메이션과 백그라운드 절약은 기본으로 켜져 있어야 합니다");
			context.runOnClient(minecraft -> {
				Modules.CHAT_ANIMATION.setEnabled(false);
				Modules.BACKGROUND_SAVER.setEnabled(false);
			});
			Red.run(context, input, server);
			logKeyConflicts(context);
			testWindowTitle(context);
			testTutorialOff(context);
			testHitbox(context);
			testZoom(context, input);
			testZoomKeepsHand(context, input, server);
			testFreelook(context, input);
			testCombat(context, input);
			testReachTaken(context, server);
			testStatusHuds(context, server);
			testKeysWorkDespiteConflicts(context, input);
			testMenuBackground(context);
			testScreens(context, input);
			testCardSwitchOnly(context);
			testCardStateText(context, input);
			testCardTooltip(context, input);
			testCardMatchedSetting(context);
			testMasterSwitchButton(context);
			testMenuPanelSize(context);
			testMenuColumns(context, input);
			testMenuPlace(context);
			testMenuScrolling(context, input);
			testMenuKeyCloses(context, input);
			testMenuKeyInHudEditor(context, input);
			testMotion(context, input);
			testSettingsPanelLayout(context, input);
			testSettingsPanelBackdrop(context);
			testSettingsPanelScroll(context, input);
			testDetailRows(context, input);
			testDetailFocusScroll(context, input);
			testVanillaButtonsUnchanged(context);
			testSettingReset(context);
			testSettingWheelAndArrows(context, input);
			testHoldSliders(context, input);
			testSettingDescriptions(context);
			testKeyWarnings(context);
			testMacroPanel(context, input);
			testMacroConflicts(context);
			testMacroEditing(context, input);
			testMacroSuggestions(context, input);
			testColorPanel(context, input);
			testColorCode(context, input);
			testHeldEnterKey(context, input);
			testHeldEnterScreens(context, input);
			testHeldEnterMenu(context, input);
			testColorEnterFocus(context, input);
			testChatTime(context);
			testInfiniteChat(context);
			testHudAboveChat(context);
			testScreenshotCopy(context, input);
			testHudEditor(context, input);
			testResetAllConfirm(context);
			testHudResizeHandles(context);
			testHudHandleArea(context, input);
			testHudUndo(context, input);
			testHudButtons(context, input);
			testHudHelp(context, input);
			testHudLabelPlacement(context, input);
			testHudLayerOrder(context, input);
			testHudLayerMenu(context, input);
			testHudLayers(context, input);
			testHudHoverName(context, input);
			testHudBoxSelection(context, input);
			testHudDeleteKey(context, input);
			testTitlePlacement(context, server);
			testScoreboardPlacement(context, server);
			testBossbarPlacement(context, server);
			testVanillaHudHide(context, input, server);
			testVanillaHudMasterOff(context, input, server);
			testChatScale(context, input);
			testChatScaleSlider(context, input);
			testFullbright(context, input, server);
			testMasterSwitch(context);
			testMasterSwitchKeys(context, input);
			testMasterSwitchFile(context);
			testFirstHint(context);
			testLowFire(context, server);
			testNoFog(context, input, server, world.getClientWorld());
			testInventoryHud(context, server);
			testArmorDefaultPlace(context, input, server);
			testHudDrawCalls(context, server);
			testContainerPreview(context, input, server);
			testHealthBar(context, input, server);

			// id 가 fastpack 인 모드가 함께 올라와 있으면 내장 FastPack 은 잠긴다. 그때는 잠금 상태의 검사를 돈다 (CI 의 fastpack-stub 작업).
			// 어느 쪽을 돌지는 모드 목록에서 직접 구한다. 잠금 판단이 틀렸으면 여기서 걸린다.
			boolean standalone = FabricLoader.getInstance().isModLoaded("fastpack");
			check(FastPack.standalonePresent() == standalone, "독립 FastPack 모드가 있는지를 잘못 알고 있습니다: 모드 목록 " + standalone + ", FastPack " + FastPack.standalonePresent());

			if (standalone) {
				testFastPackLocked(context, input);
			} else {
				testFastPack(context, input);
				testFastPackState(context);
				testServerPackOrder(context);
			}

			testMention(context, input, server);
			testHangulComposer();
			testKoreanChat(context, input);
			testKoreanSignAndBook(context, input);

			// Xaero's Minimap 이 함께 올라와 있으면 (CI 의 xaero 작업) 그 웨이포인트 화면에서도 한글 이름이 그대로 저장되는지 본다.
			if (FabricLoader.getInstance().isModLoaded("xaerominimap")) {
				testKoreanXaeroWaypoint(context, input);
			}

			testKoreanSingleChange(context, input);
			testKoreanImeScreens(context);
			testChatCopy(context, input);
			testChatSearch(context, input);
			testChatSearchTyping(context, input);
			testChatSearchInHudEditor(context, input);
			testFreelookHotbarCycleKeyConflict(context);
			testModuleKeyButton(context, input);
			testTabPing();
			testChatAnimation(context);
			testBackgroundSaver(context);
			testMacro(context, input);
			testHotbarCycle(context, input, server);
			testHotbarCycleFastScroll(context, input, server);
			testHotbarCycleCancelled(context, input, server);
			testHotbarCycleNeedsKey(context, input, server);
			testHotbarCycleKeyReleasedSameTick(context, input, server);
			testHotbarCycleVanillaWhenOff(context, input, server);
			testHotbarCycleTrackpad(context, input, server);
			testHotbarCycleNumbers(context, input, server);
			testHotbarCycleNumberKeysVanilla(context, input, server);
			testHotbarCycleCursorItem(context, input, server);
			testHotbarCycleZoomFirst(context, input, server);
			testHotbarCycleSlide(context, input, server);
			testHotbarCycleRenderSettles(context, input, server);
			testHotbarCycleIndicator(context, input, server);
			testHotbarCycleDimensionReset(context, input, server, world.getClientWorld());
			testHotbarCycleDeathReset(context, input, server, world.getClientWorld());
			testHotbarCycleOversizedStack(context, input, server);
			testHotbarCycleFreelookToggle(context, input, server);
			testHotbarCycleFreelookToggleScreen(context, input, server);
			testHotbarCycleServerRevert(context, input, server);
			testHotbarCycleTransientPrefix(context, input, server);
			testHotbarCycleNumberAfterRevert(context, input, server);
			// 겉날개 스왑의 기억(마지막으로 벗긴 흉갑·겉날개)은 검사 사이에 남는다. 검사의 기대값이 이 순서를 전제로 하므로 순서를 바꾸지 않는다.
			testElytraSwapDefaults();
			testElytraSwapFromHotbar(context, input, server);
			testElytraSwapFromInventory(context, input, server);
			testElytraSwapFromInventoryFullHotbar(context, input, server);
			testElytraSwapEmptyChest(context, input, server);
			testElytraSwapBestChestplate(context, input, server);
			testElytraSwapReturnsSameChestplate(context, input, server);
			testElytraSwapSkipsBrokenElytra(context, input, server);
			testElytraSwapSkipsCursedCandidate(context, input, server);
			testElytraSwapBinding(context, input, server);
			testElytraSwapBlocked(context, input, server);
			testElytraSwapOversizedStack(context, input, server);
			testElytraSwapStackedChestplate(context, input, server);
			testElytraSwapStackedElytra(context, input, server);
			testElytraSwapSharedKey(context, input, server);
			testElytraSwapDoublePress(context, input, server);
			testElytraSwapCreative(context, input, server);
			testElytraSwapToughnessTieBreak(context, input, server);
			testElytraSwapEnchantedTieBreak(context, input, server);
			testElytraSwapFullHotbarWearable(context, input, server);
			testElytraSwapWaitsForHotbarCycle(context, input, server);
			testRain(context);
			testClock(context);
			testKeepSprint(context);
			testServerList(context);
			testPauseButtons(context, input);
			JamsucraftTests.testJamsucraftInGame(context, input);
			testScreensPauseGame(context);
			testHitboxKey(context, input);
			testCoordinatesWidth(context);
			testSettingsToggleAndColor(context, input);
			testChatIndent(context);
			testRunningMarker(context);
			context.runOnClient(minecraft -> {
				Modules.CHAT_ANIMATION.setEnabled(true);
				Modules.BACKGROUND_SAVER.setEnabled(true);
			});
			testConfig(context);
			testConfigUnchanged(context);
			prepareCombatClearedAfterLeaving(context);
			prepareChatKeptAfterLeaving(context);
		}

		testChatKeptAfterLeaving(context);
		testCombatClearedAfterLeaving(context);
		JamsucraftTests.testJamsucraft(context, context.getInput(), address -> new net.minecraft.client.multiplayer.ServerData("Cafeteria test", address, net.minecraft.client.multiplayer.ServerData.Type.OTHER));

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 모든 검사를 통과했습니다");
	}

	private static void testWindowTitle(ClientGameTestContext context) {
		String title;

		try {
			title = context.computeOnClient(minecraft -> {
				Method createTitle = Minecraft.class.getDeclaredMethod("createTitle");
				createTitle.setAccessible(true);
				return (String) createTitle.invoke(minecraft);
			});
		} catch (NoSuchMethodException e) {
			// 배포 환경에서는 메서드 이름이 난독화돼 있어 이름으로 찾을 수 없다.
			// 창 제목 믹스인은 필수(required)라서 적용에 실패했다면 게임이 여기까지 오지 못한다.
			CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 배포 환경이라 창 제목 문자열 검사는 건너뜁니다");
			return;
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("창 제목을 확인할 수 없습니다", e);
		}

		// 모드가 들어간 클라이언트는 바닐라가 "Minecraft*" 로 표시한다.
		check(title.startsWith("Cafeteria Client | Minecraft") && title.contains("1.21.4"), "창 제목이 바뀌지 않았습니다: " + title);
	}

	/**
	 * 깨끗한 메뉴 배경: ESC 메뉴와 모드 설정을 열어도 뒤 화면이 흐려지거나 검게 가려지지 않아야 한다.
	 * 모듈을 끄면 바닐라처럼 흐려진다.
	 */
	private static void testMenuBackground(ClientGameTestContext context) {
		check(Modules.MENU_BACKGROUND.isEnabled(), "깨끗한 메뉴 배경은 기본으로 켜져 있어야 합니다");
		// HUD 와 채팅이 비교 영역에 끼어들지 않게 잠시 숨긴다 (F1 과 같은 상태).
		context.runOnClient(minecraft -> minecraft.options.hideGui = true);
		context.waitTicks(3);
		double[] game = brightnessAndSharpness(context.takeScreenshot("background-game"));

		context.setScreen(() -> new PauseScreen(true));
		context.waitTicks(3);
		double[] pause = brightnessAndSharpness(context.takeScreenshot("background-pause-clean"));
		context.setScreen(() -> new CafeteriaScreen(null));
		context.waitTicks(3);
		double[] menu = brightnessAndSharpness(context.takeScreenshot("background-menu-clean"));

		// 어둡게 0% 면 게임 화면과 똑같이 보인다.
		context.runOnClient(minecraft -> Modules.MENU_BACKGROUND.dim.set(0.0));
		context.waitTicks(3);
		double[] noDim = brightnessAndSharpness(context.takeScreenshot("background-menu-no-dim"));
		context.runOnClient(minecraft -> Modules.MENU_BACKGROUND.dim.reset());

		// 모듈을 끄면 바닐라 배경(흐림 + 어둡게)으로 돌아간다.
		context.runOnClient(minecraft -> Modules.MENU_BACKGROUND.setEnabled(false));
		context.setScreen(() -> new PauseScreen(true));
		context.waitTicks(3);
		double[] vanilla = brightnessAndSharpness(context.takeScreenshot("background-pause-vanilla"));
		context.runOnClient(minecraft -> {
			Modules.MENU_BACKGROUND.setEnabled(true);
			minecraft.options.hideGui = false;
		});
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.screen == null);

		CafeteriaClient.LOGGER.info(
			"CAFETERIA GAMETEST: 배경 밝기/선명도 — 게임 {}/{}, ESC {}/{}, 모드 설정 {}/{}, 어둡게 0% {}/{}, 바닐라 ESC {}/{}",
			round(game[0]), round(game[1]), round(pause[0]), round(pause[1]), round(menu[0]), round(menu[1]),
			round(noDim[0]), round(noDim[1]), round(vanilla[0]), round(vanilla[1]));

		check(game[0] > 40.0 && game[1] > 1.0, "비교할 게임 화면이 너무 어둡거나 밋밋합니다: " + game[0] + ", " + game[1]);

		for (double[] clean : List.of(pause, menu)) {
			// 기본값(어둡게 25%)이면 밝기가 75% 로 줄 뿐이고 흐려지지는 않는다.
			check(clean[0] > game[0] * 0.70 && clean[0] < game[0] * 0.80, "메뉴 배경 밝기가 예상(75%)과 다릅니다: " + game[0] + " → " + clean[0]);
			check(clean[1] > game[1] * 0.70, "메뉴 배경이 흐려졌습니다: 선명도 " + game[1] + " → " + clean[1]);
		}

		check(Math.abs(noDim[0] - game[0]) < game[0] * 0.02 && Math.abs(noDim[1] - game[1]) < game[1] * 0.05,
			"어둡게 0% 인데 게임 화면과 다릅니다: " + game[0] + "/" + game[1] + " → " + noDim[0] + "/" + noDim[1]);
		check(vanilla[1] < pause[1] * 0.6, "모듈을 껐는데 바닐라 흐림 효과가 돌아오지 않았습니다: 선명도 " + pause[1] + " → " + vanilla[1]);
	}

	/** 한글 채팅: 표지판과 책(본문, 제목)에도 한글로 친다. 바닐라는 이 둘에 채팅창과 다른 입력(TextFieldHelper)을 쓴다. */
	private static void testKoreanSignAndBook(ClientGameTestContext context, TestInput input) {
		Modules.KOREAN_CHAT.setKorean(true);

		// 표지판: 글자는 화면의 String[] 칸에 들어간다 (배포 환경에서는 이름이 바뀌어 형식으로 찾는다).
		// 바닐라는 표지판 글자가 바뀔 때마다 월드에 알리고, 플레이어가 멀면 화면을 닫으므로 표지판을 클라이언트 월드의 플레이어 자리에 둔다.
		context.setScreen(() -> {
			var signEntity = new net.minecraft.world.level.block.entity.SignBlockEntity(Minecraft.getInstance().player.blockPosition(), net.minecraft.world.level.block.Blocks.OAK_SIGN.defaultBlockState());
			signEntity.setLevel(Minecraft.getInstance().level);
			return new net.minecraft.client.gui.screens.inventory.SignEditScreen(signEntity, true, false);
		});
		input.typeChars("dkssud");
		input.pressKey(GLFW.GLFW_KEY_BACKSPACE);
		String sign = context.computeOnClient(minecraft -> ((String[]) fieldOfType(minecraft.screen, String[].class))[0]);
		check(sign.equals("안녀"), "표지판에 한글이 들어가지 않았습니다: " + sign);
		context.takeScreenshot("korean-sign");

		// 책 본문: 바닐라가 글자를 charTyped 없이 바로 넣는 곳. 쪽 글자는 화면의 List 칸에 있다.
		context.setScreen(() -> new net.minecraft.client.gui.screens.inventory.BookEditScreen(Minecraft.getInstance().player, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.WRITABLE_BOOK), net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.WritableBookContent.EMPTY));
		input.typeChars("gksrmf 1");
		input.pressKey(GLFW.GLFW_KEY_BACKSPACE);
		input.pressKey(GLFW.GLFW_KEY_BACKSPACE);
		input.typeChars("ckq");
		String page = context.computeOnClient(minecraft -> String.valueOf(((java.util.List<?>) fieldOfType(minecraft.screen, java.util.List.class)).get(0)));
		check(page.equals("한글찹"), "책 본문에 한글이 들어가지 않았습니다: " + page);
		input.pressKey(GLFW.GLFW_KEY_BACKSPACE);
		page = context.computeOnClient(minecraft -> String.valueOf(((java.util.List<?>) fieldOfType(minecraft.screen, java.util.List.class)).get(0)));
		check(page.equals("한글차"), "책 본문에서 지우기가 조합 중인 글자를 되돌리지 않았습니다: " + page);
		context.takeScreenshot("korean-book");
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.screen == null);
		Modules.KOREAN_CHAT.setKorean(false);
	}

	/**
	 * 한글 채팅 + Xaero's Minimap: 웨이포인트 추가 화면의 이름칸에 한글로 친 이름이 웨이포인트에 그대로 들어간다.
	 * Xaero 는 키 한 번에 입력칸 변경 알림을 첫 번째 것만 받아 저장할 이름을 고친다 (GuiAddWaypoint.postType).
	 * Xaero 의 클래스는 난독화되지 않아 이름으로 찾는다.
	 */
	private static void testKoreanXaeroWaypoint(ClientGameTestContext context, TestInput input) {
		KeyMapping key = context.computeOnClient(minecraft -> Arrays.stream(minecraft.options.keyMappings).filter(mapping -> mapping.getName().equals("gui.xaero_new_waypoint")).findFirst().orElse(null));
		check(key != null, "Xaero 의 웨이포인트 추가 키를 찾지 못했습니다");
		input.pressKey(options -> key);
		context.waitFor(minecraft -> minecraft.screen != null && minecraft.screen.getClass().getName().equals("xaero.common.gui.GuiAddWaypoint"), 100);
		check(!context.computeOnClient(minecraft -> KoreanChatModule.usesWindowsIme(minecraft.screen)), "Xaero 웨이포인트 이름칸(EditBox)에 쓰는 중인데 윈도우 입력기에 맡기려 합니다");
		Modules.KOREAN_CHAT.setKorean(true);
		// 이름칸을 비운다 (Ctrl+A, 지우기). Xaero 의 키 처리를 거치므로 저장될 이름도 함께 비워진다.
		input.holdControl();
		input.pressKey(GLFW.GLFW_KEY_A);
		input.releaseControl();
		input.pressKey(GLFW.GLFW_KEY_BACKSPACE);
		input.typeChars("gksrmf");
		String[] names = context.computeOnClient(minecraft -> {
			try {
				Object screen = minecraft.screen;
				java.lang.reflect.Field field = screen.getClass().getDeclaredField("nameTextField");
				field.setAccessible(true);
				java.lang.reflect.Method current = screen.getClass().getDeclaredMethod("getCurrent");
				current.setAccessible(true);
				Object form = current.invoke(screen);
				java.lang.reflect.Field name = form.getClass().getDeclaredField("name");
				name.setAccessible(true);
				return new String[] {((net.minecraft.client.gui.components.EditBox) field.get(screen)).getValue(), (String) name.get(form)};
			} catch (ReflectiveOperationException e) {
				throw new AssertionError("Xaero 웨이포인트 화면의 이름을 읽지 못했습니다", e);
			}
		});
		context.takeScreenshot("korean-xaero-waypoint");
		check(names[0].equals("한글"), "Xaero 웨이포인트 이름칸에 한글이 들어가지 않았습니다: " + names[0]);
		check(names[1].equals("한글"), "Xaero 웨이포인트에 저장될 이름이 이름칸과 다릅니다: 이름칸 " + names[0] + ", 저장될 이름 " + names[1]);
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.screen == null);
		Modules.KOREAN_CHAT.setKorean(false);
	}

	/**
	 * 채팅 검색: 채팅 검색 키(기본 Y)로 채팅을 열면 초점이 검색칸에 있고, 채팅창은 검색어와 맞는 메시지만 보여 준다 (맞는 부분은 노란색 밑줄).
	 * 검색 기록은 이번 실행 동안 채팅창에 들어온 메시지라서, 바닐라 채팅 기록에서 밀려나거나 채팅을 비워 사라진 메시지도 찾는다.
	 * 검색칸에 초점이 있으면 Enter·↑·↓·Tab 은 막는다. 채팅을 닫으면 검색이 풀리고, 손잡이로 옮긴 검색칸 자리는 저장된다.
	 */
	private static void testChatSearch(ClientGameTestContext context, TestInput input) {
		check(Modules.CHAT_SEARCH.isEnabled(), "채팅 검색은 기본으로 켜져 있어야 합니다");
		check(CafeteriaClient.chatSearchKey.getDefaultKey().getValue() == GLFW.GLFW_KEY_Y
			&& KeyBindingHelper.getBoundKeyOf(CafeteriaClient.chatSearchKey).getValue() == GLFW.GLFW_KEY_Y, "채팅 검색 키의 기본은 Y 여야 합니다");

		// 같은 키를 쓰는 다른 키 설정이 있으면 그 화면도 같이 열릴 수 있다 (Xaero's Minimap 의 미니맵 설정 키도 기본이 Y). 이 검사 동안에는 비워 둔다.
		Map<KeyMapping, InputConstants.Key> conflicts = context.computeOnClient(minecraft -> {
			Map<KeyMapping, InputConstants.Key> found = new java.util.HashMap<>();

			for (KeyMapping other : minecraft.options.keyMappings) {
				if (other != CafeteriaClient.chatSearchKey && !other.isUnbound() && other.same(CafeteriaClient.chatSearchKey)) {
					CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 키 겹침 {} ↔ {} (채팅 검색 검사 동안 비움)", CafeteriaClient.chatSearchKey.getName(), other.getName());
					found.put(other, KeyBindingHelper.getBoundKeyOf(other));
					other.setKey(InputConstants.UNKNOWN);
				}
			}

			KeyMapping.resetMapping();
			return found;
		});

		// 무한 채팅을 끄면 채팅 기록은 바닐라처럼 100개만 남아 맨 처음 메시지가 밀려나고, 나머지도 채팅창을 비우면 사라진다. 검색 기록에는 모두 남는다.
		// 서명된 메시지(체리)는 아래에서 서버가 지운 것처럼 지운다. 채팅창을 비워 바닐라 채팅 기록에 없는 메시지라도 검색 기록에서는 빠져야 한다.
		byte[] signatureBytes = new byte[256];
		Arrays.fill(signatureBytes, (byte) 7);
		MessageSignature signature = new MessageSignature(signatureBytes);
		int[] prepared = context.computeOnClient(minecraft -> {
			ChatComponent chat = minecraft.gui.getChat();
			Modules.INFINITE_CHAT.setEnabled(false);
			chat.clearMessages(false);
			chat.addMessage(Component.literal("<Alex> 사과 먹자"));

			for (int i = 1; i <= 150; i++) {
				chat.addMessage(Component.literal("채팅 검색 채움 " + i));
			}

			chat.addMessage(Component.literal("<Steve> 바나나"));
			chat.addMessage(Component.literal("<Alex> 사과 또 APPLE"));
			chat.addMessage(Component.literal("<Alex> 체리 지울 것"), signature, GuiMessageTag.system());
			boolean pushedOut = readChat(minecraft).stream().noneMatch(message -> message.endsWith("사과 먹자"));
			chat.clearMessages(false);
			// 검색 전부터 채팅창에 있던 줄. 검색을 풀면 이 줄 객체가 그대로 돌아와야 한다 (채팅 기록 전체를 다시 줄바꿈하지 않는다).
			chat.addMessage(Component.literal("<Steve> 안녕"));
			chat.addMessage(Component.literal("<Alex> 반가워"));
			// 보낸 채팅 기록: 채팅을 열 때 기록 수를 세어 두므로(↑ 로 넘기는 시작점) 열기 전에 넣는다.
			chat.addRecentChat("채팅 검색 중의 보낸 기록");
			return new int[] {pushedOut ? 1 : 0, chat.getRecentChat().size()};
		});
		check(prepared[0] == 1, "무한 채팅을 껐는데 맨 처음 메시지가 채팅 기록(100개)에서 밀려나지 않았습니다");

		// 게임 중에 채팅 검색 키를 누르면 채팅이 열리고 초점은 검색칸에 있다. 친 글자는 검색칸에만 들어가고, 채팅창은 검색어와 맞는 메시지만 보여 준다.
		input.pressKey(CafeteriaClient.chatSearchKey);
		context.waitForScreen(ChatScreen.class);
		check(context.computeOnClient(minecraft -> minecraft.screen.getFocused() instanceof ChatSearchBar), "채팅 검색 키로 연 채팅에서 초점이 검색칸에 있지 않습니다");
		// 검색칸은 바닐라 위젯(채팅 입력칸) 뒤에 붙는다. 앞에 붙으면 첫 입력칸을 채팅 입력칸으로 보는 다른 모드와 검사가 검색칸을 집는다.
		check(context.computeOnClient(minecraft -> {
			List<? extends net.minecraft.client.gui.components.events.GuiEventListener> children = minecraft.screen.children();
			int chatBox = children.indexOf(chatInputBox(minecraft));
			return chatBox >= 0 && chatBox < children.indexOf(searchBar(minecraft));
		}), "검색칸이 채팅 입력칸보다 앞에 붙었습니다 (바닐라 위젯 순서가 바뀌었습니다)");
		List<GuiMessage.Line> beforeSearch = chatLineObjects(context);
		check(beforeSearch.size() == 2, "검색 전 채팅 줄이 다릅니다: " + chatLineTexts(context));
		input.typeChars("사과");
		String typed = context.computeOnClient(minecraft -> searchBar(minecraft).getValue());
		check(typed.equals("사과") && chatInput(context).isEmpty(), "검색칸에 친 글자가 다른 곳에 들어갔습니다: 검색칸 '" + typed + "', 채팅 입력칸 '" + chatInput(context) + "'");
		waitForSearch(context);
		List<String> lines = chatLineTexts(context);
		check(lines.size() == 2 && lines.stream().allMatch(line -> line.contains("사과")), "'사과'로 걸러 보인 채팅이 다릅니다 (채팅창에서 사라진 메시지까지 2개): " + lines);
		check(Modules.CHAT_SEARCH.matchCount() == 2 && searchCount(context).equals(countLabel(context, 2)), "검색칸의 개수 글자가 다릅니다: " + searchCount(context));

		// 검색칸에 초점이 있으면 Enter·↑·↓·Tab 은 막는다: 채팅 입력칸에 쓰던 글이 보내지거나 바뀌지 않고, 채팅이 닫히지 않고, 초점도 그대로다.
		String draft = "보내면 안 되는 글";
		context.runOnClient(minecraft -> chatInputBox(minecraft).setValue(draft));
		check(chatInput(context).equals(draft) && context.computeOnClient(minecraft -> minecraft.screen.getFocused() instanceof ChatSearchBar),
			"채팅 입력칸에 글을 넣지 못했거나 초점이 검색칸에서 옮겨졌습니다: '" + chatInput(context) + "'");
		int recent = prepared[1];
		input.pressKey(GLFW.GLFW_KEY_ENTER);
		input.pressKey(GLFW.GLFW_KEY_KP_ENTER);
		check(context.computeOnClient(minecraft -> minecraft.screen instanceof ChatScreen), "검색칸에서 Enter 를 누르니 채팅이 닫혔습니다");
		check(chatInput(context).equals(draft) && context.computeOnClient(minecraft -> minecraft.gui.getChat().getRecentChat().size()) == recent,
			"검색칸에서 Enter 를 누르니 채팅 입력칸의 글이 보내졌습니다: 입력칸 '" + chatInput(context) + "'");
		input.pressKey(GLFW.GLFW_KEY_UP);
		check(chatInput(context).equals(draft), "검색칸에서 ↑ 를 누르니 보낸 채팅 기록이 입력칸에 들어왔습니다: " + chatInput(context));
		input.pressKey(GLFW.GLFW_KEY_DOWN);
		input.pressKey(GLFW.GLFW_KEY_TAB);
		check(context.computeOnClient(minecraft -> minecraft.screen.getFocused() instanceof ChatSearchBar), "검색칸에서 ↓ 나 Tab 을 누르니 초점이 검색칸에서 옮겨졌습니다");
		context.runOnClient(minecraft -> chatInputBox(minecraft).setValue(""));

		// 검색칸에 초점이 있을 때 채팅 입력칸을 누르면 입력칸으로, 검색칸을 누르면 다시 검색칸으로 초점이 옮겨진다 (실제 마우스 입력으로).
		int screenHeight = context.computeOnClient(minecraft -> minecraft.getWindow().getGuiScaledHeight());
		clickWithMouse(context, input, 40, screenHeight - 6);
		check(context.computeOnClient(minecraft -> minecraft.screen.getFocused() instanceof net.minecraft.client.gui.components.EditBox box && !(box instanceof ChatSearchBar)),
			"검색칸에 초점이 있을 때 채팅 입력칸을 눌렀는데 초점이 입력칸으로 옮겨지지 않았습니다");
		int[] field = context.computeOnClient(minecraft -> new int[] {searchBar(minecraft).getX() + 10, searchBar(minecraft).getY() + 4});
		clickWithMouse(context, input, field[0], field[1]);
		check(context.computeOnClient(minecraft -> minecraft.screen.getFocused() instanceof ChatSearchBar), "검색칸을 눌렀는데 초점이 검색칸으로 오지 않았습니다");

		// 대소문자는 가리지 않는다.
		search(context, "apple");
		lines = chatLineTexts(context);
		check(lines.size() == 1 && lines.get(0).contains("APPLE"), "대소문자를 가리지 않고 찾지 않았습니다 (apple): " + lines);

		// 검색어를 바꿔 걸러 표시를 다시 만들 때는 채팅 애니메이션이 돌지 않는다 (새 채팅이 아니다).
		context.runOnClient(minecraft -> Modules.CHAT_ANIMATION.setEnabled(true));
		context.waitTicks(10);
		float slide = context.computeOnClient(minecraft -> {
			searchBar(minecraft).setValue("사과");
			Modules.CHAT_SEARCH.setQuery(minecraft.gui.getChat(), "사과");
			return Modules.CHAT_ANIMATION.offset(9.0);
		});
		context.runOnClient(minecraft -> Modules.CHAT_ANIMATION.setEnabled(false));
		check(slide == 0.0F, "검색어를 바꿨는데 채팅 애니메이션이 돌았습니다: " + slide);

		// 검색 중에 온 채팅은 검색어와 맞을 때만 보인다.
		context.runOnClient(minecraft -> minecraft.gui.getChat().addMessage(Component.literal("<Steve> 포도")));
		lines = chatLineTexts(context);
		check(lines.size() == 2, "검색 중에 온, 검색어와 맞지 않는 채팅이 보였습니다: " + lines);
		context.runOnClient(minecraft -> minecraft.gui.getChat().addMessage(Component.literal("<Alex> 사과 하나 더")));
		lines = chatLineTexts(context);
		check(lines.size() == 3 && lines.get(0).contains("사과 하나 더") && searchCount(context).equals(countLabel(context, 3)), "검색 중에 온, 검색어와 맞는 채팅이 보이지 않았습니다: " + lines + " / " + searchCount(context));

		// 맞는 부분은 노란색 밑줄로 보인다: 채팅 자리에 노란 픽셀이 있고, 그중 한 가로줄은 "사과" 폭만큼 이어진다 (밑줄).
		context.waitTicks(2);
		Path shot = context.takeScreenshot("chat-search");
		int[] yellow = yellowPixels(readImage(shot), context.computeOnClient(minecraft -> chatLinesArea(minecraft, 3)));
		int underline = context.computeOnClient(minecraft -> (int) (minecraft.font.width("사과") * minecraft.gui.getChat().getScale() * minecraft.getWindow().getGuiScale() * 0.8));
		check(yellow[0] > 0 && yellow[1] >= underline, "검색어와 맞는 부분이 노란색 밑줄로 보이지 않습니다: 노란 픽셀 " + yellow[0] + ", 가장 긴 가로줄 " + yellow[1] + " (밑줄이면 " + underline + " 이상)");

		// 서버가 지운 메시지는 검색 결과에서도 빠진다. 채팅창을 비워 바닐라 채팅 기록에는 없는 메시지도 서명으로 찾아 뺀다.
		search(context, "체리");
		check(chatLineTexts(context).size() == 1 && searchCount(context).equals(countLabel(context, 1)), "서명된 메시지를 찾지 못했습니다: " + chatLineTexts(context));
		context.runOnClient(minecraft -> minecraft.gui.getChat().deleteMessage(signature));
		String none = context.computeOnClient(minecraft -> Component.translatable("cafeteria.chat_search.none").getString());
		check(chatLineTexts(context).isEmpty() && searchCount(context).equals(none), "서버가 지운 메시지가 검색 결과에 남았습니다: " + chatLineTexts(context) + " / " + searchCount(context));
		search(context, "사과");
		check(chatLineTexts(context).size() == 3, "검색어를 다시 '사과'로 바꿨는데 결과가 다릅니다: " + chatLineTexts(context));

		// 기본 자리: 오른쪽 끝을 채팅창 배경의 오른쪽 끝에 맞추고, 채팅창이 가장 높을 때(초점 높이)의 위 끝 바로 위.
		// 둘 다 바닐라 render 의 계산이다. 배경은 배율을 곱한 좌표에서 오른쪽으로 4 옮겨, 줄 너비(채팅 배율을 곱하기 전의 폭 ÷ 글자 배율, 올림)보다 4 + 4 넓게 칠한다.
		// 이 검사의 화면(427x240)에서는 채팅창(폭 320)이 검색칸보다 넓고 화면 안에 있어서, 왼쪽 여백이나 화면 끝에 맞춰 자르지 않는다.
		int[] start = barPosition(context);
		double[] chatEdges = context.computeOnClient(minecraft -> {
			ChatComponent chat = minecraft.gui.getChat();
			int lineHeight = (int) (9.0 * (minecraft.options.chatLineSpacing().get() + 1.0));
			int lineCount = ChatComponent.getHeight(minecraft.options.chatHeightFocused().get()) / lineHeight;
			int lineWidth = Mth.ceil(ChatComponent.getWidth(minecraft.options.chatWidth().get()) / minecraft.options.chatScale().get().floatValue());
			return new double[] {
				(Math.floor((minecraft.getWindow().getGuiScaledHeight() - 40) / chat.getScale()) - lineCount * lineHeight) * chat.getScale(),
				(4 + lineWidth + 4 + 4) * (float) chat.getScale()
			};
		});
		double chatTop = chatEdges[0];
		int chatRight = (int) Math.floor(chatEdges[1]);
		check(start[0] + ChatSearchBar.WIDTH == chatRight && start[1] + ChatSearchBar.HEIGHT <= chatTop && start[1] + ChatSearchBar.HEIGHT >= chatTop - 3,
			"검색칸의 기본 자리가 채팅창 배경의 오른쪽 끝에 맞춘, 채팅창 위 끝 바로 위가 아닙니다: " + Arrays.toString(start) + " (채팅창 위 끝 " + chatTop + ", 오른쪽 끝 " + chatRight + ")");

		// 기본 배치에서 검색칸은 켜져 있는 HUD 요소와 겹치지 않는다 (FPS·CPS·핑은 기본으로 켜져 있고 왼쪽 위에 있다). 앞선 검사들이 HUD 를 기본 위치·크기·켜짐으로 되돌려 둔다.
		// 편집 화면처럼 비어 있는 요소(갑옷, 포션 등)도 예시 내용의 크기로 잰다. Xaero's Minimap 이 함께 있으면 HUD 기본 위치가 미니맵 아래로 내려간 배치로 본다 (CI 의 xaero 작업).
		check(Modules.FPS.isEnabled() && Modules.CPS.isEnabled() && Modules.PING.isEnabled(), "FPS·CPS·핑 HUD 는 기본으로 켜져 있어야 합니다");
		List<String> covered = context.computeOnClient(minecraft -> {
			int width = minecraft.getWindow().getGuiScaledWidth();
			int height = minecraft.getWindow().getGuiScaledHeight();
			boolean editing = HudElement.isEditing();
			List<String> found = new ArrayList<>();
			HudElement.setEditing(true);

			try {
				for (HudElement element : Modules.HUD) {
					if (!element.isEnabled()) {
						continue;
					}

					int x = element.x(minecraft, width);
					int y = element.y(minecraft, height);
					int overlapWidth = Math.min(start[0] + ChatSearchBar.WIDTH, x + element.width(minecraft)) - Math.max(start[0], x);
					int overlapHeight = Math.min(start[1] + ChatSearchBar.HEIGHT, y + element.height(minecraft)) - Math.max(start[1], y);

					if (overlapWidth > 0 && overlapHeight > 0) {
						found.add(element.id() + " " + overlapWidth + "x" + overlapHeight);
					}
				}
			} finally {
				HudElement.setEditing(editing);
			}

			return found;
		});
		// 보스바만은 겹친다. 바닐라가 화면 위쪽 가운데(y 3~17)에 너비 182로 그리는 자리라서, 화면이 낮으면 초점 높이 채팅창의 위 끝 바로 위가 그 줄이다.
		// 이 검사의 화면(427x240)에서는 177x10 이고, 다른 크기로 겹치면 실패한다.
		covered.remove("bossbar 177x10");
		check(covered.isEmpty(), "기본 자리의 검색칸이 켜져 있는 HUD 요소와 겹칩니다 (요소와 겹친 크기): " + covered + " / 검색칸 " + Arrays.toString(start));

		// 손잡이를 끌면 검색칸이 끈 만큼 옮겨진다.
		double grabX = start[0] + ChatSearchBar.HANDLE_WIDTH / 2.0;
		double grabY = start[1] + ChatSearchBar.HEIGHT / 2.0;
		context.runOnClient(minecraft -> {
			minecraft.screen.mouseClicked(grabX, grabY, 0);
			minecraft.screen.mouseDragged(grabX + 20, grabY + 15, 0, 20, 15);
			minecraft.screen.mouseDragged(grabX + 40, grabY + 30, 0, 20, 15);
			minecraft.screen.mouseReleased(grabX + 40, grabY + 30, 0);
		});
		int[] moved = barPosition(context);
		check(moved[0] == start[0] + 40 && moved[1] == start[1] + 30, "손잡이를 끈 만큼 검색칸이 옮겨지지 않았습니다: " + Arrays.toString(start) + " → " + Arrays.toString(moved));

		// 옮긴 자리는 설정에 저장돼 다시 읽어도 같다. 창 크기가 바뀌어 검색칸을 다시 만들어도 검색어와 걸러 표시는 그대로다.
		context.runOnClient(minecraft -> {
			ConfigManager.save();
			Modules.CHAT_SEARCH.resetPosition();
			ConfigManager.load();
			minecraft.screen.resize(minecraft, minecraft.getWindow().getGuiScaledWidth(), minecraft.getWindow().getGuiScaledHeight());
		});
		check(Arrays.equals(barPosition(context), moved), "저장한 검색칸 자리를 다시 읽지 못했습니다: " + Arrays.toString(barPosition(context)) + " (기대 " + Arrays.toString(moved) + ")");
		String kept = context.computeOnClient(minecraft -> searchBar(minecraft).getValue());
		check(kept.equals("사과") && Modules.CHAT_SEARCH.query().equals("사과") && chatLineTexts(context).size() == 3,
			"창 크기가 바뀐 뒤 검색어나 걸러 표시가 그대로가 아닙니다: '" + kept + "', " + chatLineTexts(context));
		// 창 크기가 바뀌기 전에 검색칸에 초점이 있었으면 (손잡이를 눌렀다) 다시 만든 검색칸에도 초점이 있다. 바닐라는 채팅 입력칸에 준다.
		check(context.computeOnClient(minecraft -> minecraft.screen.getFocused() instanceof ChatSearchBar), "창 크기가 바뀐 뒤 검색칸의 초점이 채팅 입력칸으로 옮겨졌습니다");

		// 모듈 설정의 "위치 초기화" 동작을 하면 기본 자리로 돌아간다.
		String resetLabel = context.computeOnClient(minecraft -> {
			ModuleAction reset = Modules.CHAT_SEARCH.actions().stream().filter(action -> action.id().equals("chat_search_reset_position")).findFirst().orElse(null);

			if (reset == null) {
				return null;
			}

			reset.run().run();
			minecraft.screen.resize(minecraft, minecraft.getWindow().getGuiScaledWidth(), minecraft.getWindow().getGuiScaledHeight());
			return reset.label().getString();
		});
		check(resetLabel != null && !resetLabel.equals("cafeteria.action.chat_search_reset_position"), "채팅 검색 설정에 번역된 \"위치 초기화\" 동작이 없습니다: " + resetLabel);
		check(Arrays.equals(barPosition(context), start), "위치 초기화 뒤 검색칸이 기본 자리로 돌아가지 않았습니다: " + Arrays.toString(barPosition(context)) + " (기대 " + Arrays.toString(start) + ")");

		// 채팅을 닫으면 검색이 풀리고, 채팅창은 원래대로 돌아온다: 검색 전의 줄은 같은 줄 객체 그대로, 그 아래에 검색 중에 온 채팅이 온 순서대로.
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.screen == null);
		check(!Modules.CHAT_SEARCH.filtering() && Modules.CHAT_SEARCH.query().isEmpty(), "채팅을 닫았는데 검색이 풀리지 않았습니다: '" + Modules.CHAT_SEARCH.query() + "'");
		List<String> restored = chatLineTexts(context);
		List<GuiMessage.Line> restoredLines = chatLineObjects(context);
		check(restored.size() == 4 && restored.get(0).contains("<Alex> 사과 하나 더") && restored.get(1).contains("<Steve> 포도")
				&& sameLines(restoredLines.subList(2, 4), beforeSearch),
			"채팅을 닫은 뒤 채팅창이 원래대로(검색 전 줄 그대로, 그 아래에 검색 중에 온 채팅) 돌아오지 않았습니다: " + restored);

		// 검색을 푼 채팅에는 노란 강조가 남지 않는다. 다시 연 채팅의 검색칸은 비어 있다.
		context.setScreen(() -> new ChatScreen(""));
		context.waitTicks(2);
		check(context.computeOnClient(minecraft -> searchBar(minecraft) != null && searchBar(minecraft).getValue().isEmpty()), "다시 연 채팅의 검색칸이 없거나 비어 있지 않습니다");
		Path cleared = context.takeScreenshot("chat-search-cleared");
		int[] clearedYellow = yellowPixels(readImage(cleared), context.computeOnClient(minecraft -> chatLinesArea(minecraft, 3)));
		check(clearedYellow[0] == 0, "검색을 풀었는데 채팅에 노란 강조가 남았습니다: " + clearedYellow[0] + "픽셀");

		// 모듈을 끄면 채팅에 검색칸이 없고, 채팅 검색 키를 눌러도 아무 일도 없다.
		// 채팅이 열린 채로 끄고 창 크기가 바뀌어 채팅 화면을 다시 만들면 검색칸이 빠지고, 그 자리도 채팅 글자의 클릭과 툴팁을 더는 가로채지 않는다.
		int[] lastBar = barPosition(context);
		context.runOnClient(minecraft -> {
			Modules.CHAT_SEARCH.setEnabled(false);
			minecraft.screen.resize(minecraft, minecraft.getWindow().getGuiScaledWidth(), minecraft.getWindow().getGuiScaledHeight());
		});
		check(context.computeOnClient(minecraft -> searchBar(minecraft) == null && !Modules.CHAT_SEARCH.covers(lastBar[0] + ChatSearchBar.HANDLE_WIDTH + 10, lastBar[1] + ChatSearchBar.HEIGHT / 2.0)),
			"채팅이 열린 채로 채팅 검색을 끄고 채팅 화면을 다시 만들었는데 검색칸이나 그 자리가 남았습니다");
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.screen == null);
		context.setScreen(() -> new ChatScreen(""));
		check(context.computeOnClient(minecraft -> searchBar(minecraft) == null), "채팅 검색을 껐는데 채팅에 검색칸이 있습니다");
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.screen == null);
		input.pressKey(CafeteriaClient.chatSearchKey);
		context.waitTicks(2);
		check(context.computeOnClient(minecraft -> minecraft.screen == null), "채팅 검색을 껐는데 채팅 검색 키로 화면이 열렸습니다");
		context.runOnClient(minecraft -> Modules.CHAT_SEARCH.setEnabled(true));

		// 바닐라 채팅 키(T)로 열면 초점은 채팅 입력칸이다. 모듈을 껐다 켜도 검색 기록은 남아 있다.
		input.pressKey(options -> options.keyChat);
		context.waitForScreen(ChatScreen.class);
		check(context.computeOnClient(minecraft -> searchBar(minecraft) != null
			&& minecraft.screen.getFocused() instanceof net.minecraft.client.gui.components.EditBox box && !(box instanceof ChatSearchBar)), "바닐라 채팅 키로 연 채팅에서 초점이 채팅 입력칸에 있지 않습니다");
		List<GuiMessage.Line> beforeSecond = chatLineObjects(context);
		List<String> beforeSecondTexts = chatLineTexts(context);
		search(context, "사과 먹자");
		check(chatLineTexts(context).size() == 1, "모듈을 껐다 켰더니 검색 기록이 지워졌습니다: " + chatLineTexts(context));

		// 검색하는 동안 채팅이 오지 않았으면, 검색어를 지울 때 검색 전의 줄 객체가 같은 수만큼 그대로 돌아온다. 지울 때는 기다리지 않는다.
		context.runOnClient(minecraft -> searchBar(minecraft).setValue(""));
		check(sameLines(chatLineObjects(context), beforeSecond), "검색어를 지웠는데 검색 전의 채팅 줄이 그대로 돌아오지 않았습니다: " + chatLineTexts(context) + " (검색 전 " + beforeSecondTexts + ")");

		// 명령어 자동 완성 목록이 떠 있으면, 목록이 검색칸을 덮은 자리의 클릭은 목록이 받는다 (목록이 검색칸보다 위에 그려진다).
		// 검색칸을 자동 완성 목록의 맨 아래 줄(채팅 입력칸 바로 위)과 겹치게 옮기고, 겹친 자리를 실제 마우스로 누른다.
		int[] gui = context.computeOnClient(minecraft -> new int[] {minecraft.getWindow().getGuiScaledWidth(), minecraft.getWindow().getGuiScaledHeight()});
		context.runOnClient(minecraft -> {
			Modules.CHAT_SEARCH.setPosition(2, gui[1] - 27, gui[0], gui[1]);
			chatInputBox(minecraft).setValue("/");
			minecraft.screen.resize(minecraft, gui[0], gui[1]);
		});
		context.waitFor(minecraft -> ((net.minecraft.client.gui.components.CommandSuggestions) fieldOfType(minecraft.screen, net.minecraft.client.gui.components.CommandSuggestions.class)).isVisible());
		check(barPosition(context)[1] == gui[1] - 27, "검색칸을 자동 완성 목록 자리로 옮기지 못했습니다: " + Arrays.toString(barPosition(context)));
		clickWithMouse(context, input, 30, gui[1] - 21);
		String suggested = chatInput(context);
		check(suggested.startsWith("/") && suggested.length() > 1 && context.computeOnClient(minecraft -> !(minecraft.screen.getFocused() instanceof ChatSearchBar)),
			"명령어 자동 완성 목록이 검색칸을 덮은 자리를 눌렀는데 목록이 받지 않았습니다: 입력칸 '" + suggested + "'");

		// 검색칸이 가린 채팅 줄의 글자는 클릭과 마우스 올림 툴팁을 받지 않는다: 바닐라 채팅 화면이 마우스 아래의 글자를 찾으면 없다고 나온다.
		double[] onText = context.computeOnClient(minecraft -> {
			chatInputBox(minecraft).setValue("");

			for (int y = gui[1] - 15; y > 0; y--) {
				if (componentStyleAt(minecraft.screen, 20, y) != null) {
					return new double[] {20, y};
				}
			}

			return null;
		});
		check(onText != null, "채팅 줄의 글자 자리를 찾지 못했습니다");
		context.runOnClient(minecraft -> {
			Modules.CHAT_SEARCH.setPosition(2, onText[1] - 5, gui[0], gui[1]);
			minecraft.screen.resize(minecraft, gui[0], gui[1]);
		});
		check(context.computeOnClient(minecraft -> Modules.CHAT_SEARCH.covers(onText[0], onText[1]) && componentStyleAt(minecraft.screen, onText[0], onText[1]) == null),
			"검색칸이 가린 채팅 줄의 글자가 클릭과 마우스 올림 툴팁을 받습니다");
		context.runOnClient(minecraft -> {
			Modules.CHAT_SEARCH.resetPosition();
			minecraft.screen.resize(minecraft, gui[0], gui[1]);
		});

		// 검색하는 동안 바닐라가 표시 줄을 다시 만들었으면(채팅 배율 변경 등), 검색을 풀 때 채팅 기록으로 처음부터 다시 만든다 (검색 중에 온 채팅까지).
		search(context, "사과");
		context.runOnClient(minecraft -> {
			minecraft.gui.getChat().rescaleChat();
			minecraft.gui.getChat().addMessage(Component.literal("<Steve> 수박"));
		});
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.screen == null);
		List<String> rebuilt = chatLineTexts(context);
		check(rebuilt.size() == beforeSecondTexts.size() + 1 && rebuilt.get(0).contains("<Steve> 수박") && rebuilt.subList(1, rebuilt.size()).equals(beforeSecondTexts),
			"검색 중에 표시 줄을 다시 만든 뒤 검색을 풀었는데 채팅창이 채팅 기록대로 돌아오지 않았습니다: " + rebuilt + " (검색 전 " + beforeSecondTexts + ")");

		// 채팅 기록에 남아 있는 메시지를 서버가 지우면 바닐라는 그 자리를 "지워진 메시지" 표시로 바꾸고 표시 줄을 다시 만든다 (받은 지 60틱이 지난 메시지만 바로 지운다).
		// 검색 중이면 그 다시 만들기를 검색 결과로 채워서 지운 메시지가 빠지고 표시도 보이지 않는다. 검색을 풀면 바닐라처럼 표시가 보인다.
		byte[] laterBytes = new byte[256];
		Arrays.fill(laterBytes, (byte) 9);
		MessageSignature later = new MessageSignature(laterBytes);
		int addedAt = context.computeOnClient(minecraft -> {
			minecraft.gui.getChat().addMessage(Component.literal("<Steve> 딸기 지울 것"), later, GuiMessageTag.system());
			return minecraft.gui.getGuiTicks();
		});
		context.waitFor(minecraft -> minecraft.gui.getGuiTicks() >= addedAt + 60);
		context.setScreen(() -> new ChatScreen(""));
		search(context, "딸기");
		check(chatLineTexts(context).size() == 1 && searchCount(context).equals(countLabel(context, 1)), "채팅 기록에 있는 서명된 메시지를 찾지 못했습니다: " + chatLineTexts(context));
		context.runOnClient(minecraft -> minecraft.gui.getChat().deleteMessage(later));
		check(chatLineTexts(context).isEmpty() && searchCount(context).equals(none),
			"서버가 지운, 채팅 기록에 있던 메시지가 검색 결과에 남았거나 지워진 메시지 표시가 보입니다: " + chatLineTexts(context) + " / " + searchCount(context));
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.screen == null);
		String marker = context.computeOnClient(minecraft -> Component.translatable("chat.deleted_marker").getString());
		List<String> afterDelete = chatLineTexts(context);
		check(!afterDelete.isEmpty() && afterDelete.get(0).equals(marker) && afterDelete.stream().noneMatch(line -> line.contains("딸기")),
			"검색을 풀었는데 지운 메시지 자리에 바닐라의 지워진 메시지 표시가 없습니다: " + afterDelete);

		context.runOnClient(minecraft -> {
			conflicts.forEach(KeyMapping::setKey);
			KeyMapping.resetMapping();
			Modules.INFINITE_CHAT.setEnabled(true);
			ConfigManager.save();
			minecraft.gui.getChat().clearMessages(false);
		});
	}

	/**
	 * 모드 설정 화면의 키 버튼 (1.9.1): 누르고 새 키를 누르면 조작 설정의 그 키가 바뀌고(같은 값, options.txt 에 저장), Esc 는 키 없음,
	 * 마우스 가운데·엄지 버튼도 된다. 다른 키 설정과 겹치면 바닐라 조작 설정처럼 빨간 [ ] 와 툴팁. "기본값으로"는 키도 되돌린다.
	 * 키가 있는 다른 모듈(줌·프리룩·풀브라이트·히트박스·매크로·핫바 빠른 변경·겉날개 스왑)에도 같은 버튼이 있고, 키가 없는 모듈에는 없다.
	 */
	private static void testModuleKeyButton(ClientGameTestContext context, TestInput input) {
		KeyMapping key = CafeteriaClient.chatSearchKey;
		String label = context.computeOnClient(minecraft -> Component.translatable("cafeteria.screen.key", "").getString());
		String pressKey = context.computeOnClient(minecraft -> Component.translatable("cafeteria.macro.press_key").getString());
		String noKey = context.computeOnClient(minecraft -> Component.translatable("cafeteria.macro.no_key").getString());
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.CHAT_SEARCH));
		check(keyButtonText(context, label) != null, "채팅 검색 설정 화면에 키 버튼이 없습니다");

		// 1) 지금 키가 보인다. 다른 키 설정과 겹치면(Xaero's Minimap 의 미니맵 설정 키도 기본이 Y) 빨간 [ Y ] 이고 툴팁이 붙는다.
		check(keyButtonText(context, label).equals(expectedKeyText(context, key, label)),
			"키 버튼 글자가 다릅니다: " + keyButtonText(context, label) + " (기대 " + expectedKeyText(context, key, label) + ")");
		check(keyButtonHasTooltip(context, label) == expectedKeyText(context, key, label).startsWith(label + "[ "), "키가 겹칠 때만 키 버튼에 툴팁이 있어야 합니다");

		// 2) 버튼을 누르면 키를 기다린다. 아무도 쓰지 않는 키를 누르면 그 키로 바뀌고, 조작 설정(options.txt)에도 저장된다. 설정 화면은 그대로다.
		int free = freeKey(context);
		InputConstants.Key freeKey = InputConstants.Type.KEYSYM.getOrCreate(free);
		clickKeyButton(context, label);
		String waiting = keyButtonText(context, label);
		check(waiting.equals(label + "> " + pressKey + " <"), "키 버튼을 눌렀는데 키를 기다리지 않습니다: " + waiting);
		input.pressKey(free);
		check(KeyBindingHelper.getBoundKeyOf(key).equals(freeKey), "키 버튼으로 채팅 검색 키가 바뀌지 않았습니다: " + KeyBindingHelper.getBoundKeyOf(key).getName());
		check(context.computeOnClient(minecraft -> minecraft.screen instanceof ModuleSettingsScreen), "키를 정했는데 설정 화면이 닫혔습니다");
		check(keyButtonText(context, label).equals(expectedKeyText(context, key, label)), "바꾼 키가 버튼에 보이지 않습니다: " + keyButtonText(context, label));
		String saved = optionsValue(context, "key_" + key.getName());
		check(freeKey.getName().equals(saved), "바꾼 키가 options.txt 에 저장되지 않았습니다: " + saved + " (기대 " + freeKey.getName() + ")");

		// 기다리는 중에 빈 곳을 왼쪽 클릭하면 기다리기를 그만두고 키는 그대로다.
		clickKeyButton(context, label);
		check(keyButtonText(context, label).equals(waiting), "키 버튼을 다시 눌렀는데 키를 기다리지 않습니다: " + keyButtonText(context, label));
		context.runOnClient(minecraft -> {
			minecraft.screen.mouseClicked(4, 4, 0);
			minecraft.screen.mouseReleased(4, 4, 0);
		});
		check(KeyBindingHelper.getBoundKeyOf(key).equals(freeKey) && keyButtonText(context, label).equals(expectedKeyText(context, key, label)),
			"키를 기다리는 중에 빈 곳을 눌렀는데 기다리기가 끝나지 않았거나 키가 바뀌었습니다: " + keyButtonText(context, label));

		// 3) 바꾼 키로 게임 중에 채팅 검색이 열린다.
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.screen == null);
		input.pressKey(free);
		context.waitForScreen(ChatScreen.class);
		check(context.computeOnClient(minecraft -> minecraft.screen.getFocused() instanceof ChatSearchBar), "바꾼 키로 연 채팅에서 초점이 검색칸에 있지 않습니다");
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.screen == null);

		// 4) 키를 기다리는 중에 Esc 를 누르면 키 없음이 된다 (설정 화면은 닫히지 않는다). 마우스 엄지 버튼도 키로 정할 수 있다.
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.CHAT_SEARCH));
		clickKeyButton(context, label);
		input.pressKey(GLFW.GLFW_KEY_ESCAPE);
		check(context.computeOnClient(minecraft -> minecraft.screen instanceof ModuleSettingsScreen), "키를 기다리는 중에 Esc 를 눌렀더니 설정 화면이 닫혔습니다");
		check(key.isUnbound() && keyButtonText(context, label).equals(label + noKey), "Esc 로 키 없음이 되지 않았습니다: " + keyButtonText(context, label));
		clickKeyButton(context, label);
		context.runOnClient(minecraft -> minecraft.screen.mouseClicked(4, 4, GLFW.GLFW_MOUSE_BUTTON_4));
		InputConstants.Key thumb = InputConstants.Type.MOUSE.getOrCreate(GLFW.GLFW_MOUSE_BUTTON_4);
		check(KeyBindingHelper.getBoundKeyOf(key).equals(thumb), "마우스 엄지 버튼으로 키가 정해지지 않았습니다: " + KeyBindingHelper.getBoundKeyOf(key).getName());

		// 5) 다른 키 설정이 쓰는 키(인벤토리 열기)로 정하면 빨간 [ ] 로 겹침을 알리고 툴팁이 붙는다.
		InputConstants.Key inventory = context.computeOnClient(minecraft -> KeyBindingHelper.getBoundKeyOf(minecraft.options.keyInventory));
		clickKeyButton(context, label);
		input.pressKey(inventory.getValue());
		String conflict = keyButtonText(context, label);
		check(KeyBindingHelper.getBoundKeyOf(key).equals(inventory) && conflict.equals(label + "[ " + inventory.getDisplayName().getString() + " ]") && keyButtonHasTooltip(context, label),
			"다른 키 설정과 겹치는데 빨간 [ ] 표시나 툴팁이 없습니다: " + conflict);
		String tooltip = context.computeOnClient(minecraft -> {
			StringBuilder text = new StringBuilder();

			for (var line : keyButton(minecraft, label).getTooltip().toCharSequence(minecraft)) {
				line.accept((index, style, codePoint) -> {
					text.appendCodePoint(codePoint);
					return true;
				});
			}

			return text.toString().replaceAll("\\s", "");
		});
		String inventoryName = context.computeOnClient(minecraft -> Component.translatable(minecraft.options.keyInventory.getName()).getString().replaceAll("\\s", ""));
		check(tooltip.contains(inventoryName), "겹침 툴팁에 겹친 키 설정 이름(" + inventoryName + ")이 없습니다: " + tooltip);
		context.takeScreenshot("module-settings-key-conflict");

		// 6) "기본값으로"는 키도 기본(Y)으로 되돌린다.
		context.clickScreenButton("cafeteria.screen.reset");
		context.clickScreenButton("cafeteria.screen.reset_again");
		check(KeyBindingHelper.getBoundKeyOf(key).equals(key.getDefaultKey()), "기본값으로를 눌렀는데 키가 기본으로 돌아가지 않았습니다: " + KeyBindingHelper.getBoundKeyOf(key).getName());
		check(keyButtonText(context, label).equals(expectedKeyText(context, key, label)), "기본 키로 돌아간 버튼 글자가 다릅니다: " + keyButtonText(context, label));
		context.takeScreenshot("module-settings-key");
		context.clickScreenButton("gui.done");
		context.waitFor(minecraft -> minecraft.screen == null);
		check(key.getDefaultKey().getName().equals(optionsValue(context, "key_" + key.getName())), "기본 키가 options.txt 에 저장되지 않았습니다");

		// 7) 키가 있는 다른 모듈에도 그 모듈의 키 버튼이 있고, 키가 없는 모듈에는 없다.
		Map<Module, KeyMapping> keyed = new java.util.LinkedHashMap<>();
		keyed.put(Modules.ZOOM, CafeteriaClient.zoomKey);
		keyed.put(Modules.FREELOOK, CafeteriaClient.freelookKey);
		keyed.put(Modules.FULLBRIGHT, CafeteriaClient.fullbrightKey);
		keyed.put(Modules.HITBOX, CafeteriaClient.hitboxKey);
		keyed.put(Modules.MACRO, CafeteriaClient.macroKey);
		keyed.put(Modules.HOTBAR_CYCLE, CafeteriaClient.hotbarCycleKey);
		keyed.put(Modules.ELYTRA_SWAP, CafeteriaClient.elytraSwapKey);

		for (Map.Entry<Module, KeyMapping> entry : keyed.entrySet()) {
			context.setScreen(() -> new ModuleSettingsScreen(null, entry.getKey()));
			String shown = keyButtonText(context, label);
			String want = expectedKeyText(context, entry.getValue(), label);
			check(want.equals(shown), entry.getKey().id() + " 설정 화면의 키 버튼이 다릅니다: " + shown + " (기대 " + want + ")");
		}

		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.NO_FOG));
		check(keyButtonText(context, label) == null, "키가 없는 모듈(안개 제거)의 설정 화면에 키 버튼이 있습니다");
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.screen == null);
	}

	/**
	 * 바닐라 그대로일 때: 모듈이 꺼져 있으면 키를 누른 채 휠을 돌려도 바닐라처럼 선택 칸이 움직이고 배치는 그대로다.
	 * 모듈이 켜져 있어도 화면이 열려 있으면 휠은 그 화면이 받고, 관전 모드면 바닐라처럼 비행 속도가 바뀐다 (둘 다 배치는 그대로).
	 */
	private static void testHotbarCycleVanillaWhenOff(ClientGameTestContext context, TestInput input, TestServerContext server) {
		HotbarCycleStart start = startHotbarCycle(context, server);
		int slot = selectedSlot(context);
		input.holdKey(CafeteriaClient.hotbarCycleKey);
		context.waitTick();

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			// 1) 모듈 꺼짐: 휠 위 1칸은 바닐라처럼 선택 칸을 하나 앞(왼쪽, 0 에서는 8)으로 옮긴다.
			input.scroll(1.0);
			context.waitTicks(2);
			check(selectedSlot(context) == (slot + 8) % 9, "모듈이 꺼져 있는데 키를 누른 채 돌린 휠이 선택 칸을 바닐라처럼 옮기지 않았습니다: " + slot + " → " + selectedSlot(context));
			checkHotbarCycleUnchanged(context, server, clicks, "모듈이 꺼져 있는데");
			input.scroll(-1.0);
			context.waitTicks(2);
			check(selectedSlot(context) == slot, "모듈이 꺼져 있을 때 휠을 아래로 돌렸는데 선택 칸이 돌아오지 않았습니다: " + selectedSlot(context));

			// 2) 모듈 켜짐 + 화면 열림: 휠은 화면이 받고, 선택 칸과 배치는 그대로다.
			context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(true));
			AtomicInteger screenScrolls = new AtomicInteger();
			context.setScreen(() -> new InventoryScreen(Minecraft.getInstance().player) {
				@Override
				public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
					screenScrolls.incrementAndGet();
					return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
				}
			});
			input.scroll(1.0);
			context.waitTicks(2);
			check(screenScrolls.get() == 1, "화면이 열려 있는데 휠이 화면에 가지 않았습니다: " + screenScrolls.get() + "번");
			check(selectedSlot(context) == slot, "화면이 열려 있는데 휠이 선택 칸을 옮겼습니다: " + slot + " → " + selectedSlot(context));
			checkHotbarCycleUnchanged(context, server, clicks, "화면이 열려 있는데");
			context.setScreen(() -> null);

			// 3) 모듈 켜짐 + 관전 모드: 휠은 바닐라처럼 비행 속도를 바꾸고, 배치는 그대로다.
			server.runCommand("gamemode spectator @a");
			context.waitFor(minecraft -> minecraft.player.isSpectator());
			float speed = context.computeOnClient(minecraft -> minecraft.player.getAbilities().getFlyingSpeed());
			input.scroll(1.0);
			context.waitTicks(2);
			float faster = context.computeOnClient(minecraft -> minecraft.player.getAbilities().getFlyingSpeed());
			check(faster > speed, "관전 모드에서 휠이 바닐라처럼 비행 속도를 바꾸지 않았습니다: " + speed + " → " + faster);
			checkHotbarCycleUnchanged(context, server, clicks, "관전 모드인데");
			context.runOnClient(minecraft -> minecraft.player.getAbilities().setFlyingSpeed(speed));
			server.runCommand("gamemode survival @a");
			context.waitFor(minecraft -> !minecraft.player.isSpectator());
		}

		finishHotbarCycle(context, input, server, start);
	}

	/**
	 * 차원을 옮기면 (클라이언트의 월드와 플레이어가 새로 만들어진다) 줄을 3 으로 되돌린다. 인벤토리는 서버에 있는 그대로 두고, 되돌리는 클릭을 보내지 않는다.
	 * 네더 천장(기반암 위)으로 옮겼다가 원래 자리로 돌아온다. 지금 자리의 ~ ~ ~ 는 네더에서 바닥 아래(공허)라 떨어져 죽으므로 쓰지 않는다.
	 */
	private static void testHotbarCycleDimensionReset(ClientGameTestContext context, TestInput input, TestServerContext server, TestClientWorldContext clientWorld) {
		HotbarCycleStart start = startHotbarCycle(context, server);
		double[] home = context.computeOnClient(minecraft -> new double[] {
			minecraft.player.getX(), minecraft.player.getY(), minecraft.player.getZ(), minecraft.player.getYRot(), minecraft.player.getXRot()
		});
		context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(true));
		input.holdKey(CafeteriaClient.hotbarCycleKey);
		context.waitTick();

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			cycleHotbar(context, input, server, clicks, 1, 2, new int[] {0, 1, 3, 2}, 2);
			input.releaseKey(CafeteriaClient.hotbarCycleKey);
			server.runCommand("execute in minecraft:the_nether run tp @a 0.5 128 0.5");
			context.waitFor(minecraft -> minecraft.level != null && minecraft.level.dimension() == Level.NETHER && minecraft.screen == null, 600);
			context.waitTicks(5);
			int[] rows = cycleRows(context);
			int[] client = clientLayout(context);
			int[] serverShown = serverLayout(server);
			List<String> sent = clicks.take();
			check(rows[0] == 3 && rows[1] == 3, "차원을 옮겼는데 줄이 3 으로 돌아오지 않았습니다 (지금 줄, 가고 싶은 줄): " + Arrays.toString(rows));
			check(Arrays.equals(client, new int[] {0, 1, 3, 2}) && Arrays.equals(serverShown, new int[] {0, 1, 3, 2}) && sent.isEmpty(),
				"차원을 옮겼을 때 인벤토리는 그대로여야 합니다: 클라이언트 " + Arrays.toString(client) + ", 서버 " + Arrays.toString(serverShown) + ", 클릭 " + sent);
		} finally {
			server.runCommand(String.format(Locale.ROOT, "execute in minecraft:overworld run tp @a %.6f %.6f %.6f %.3f %.3f", home[0], home[1], home[2], home[3], home[4]));
			context.waitFor(minecraft -> minecraft.level != null && minecraft.level.dimension() == Level.OVERWORLD && minecraft.screen == null, 600);
			clientWorld.waitForChunksRender(true, 600);
			// 네더에 들어가며 뜬 발전 과제 알림(토스트, 채팅 한 줄)이 다음 검사의 스크린샷에 남지 않게 지운다.
			context.runOnClient(minecraft -> {
				minecraft.getToastManager().clear();
				minecraft.gui.getChat().clearMessages(false);
			});
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 핫바 빠른 변경 — 차원을 옮기면 줄 3 으로 (인벤토리 그대로, 클릭 없음)");
		finishHotbarCycle(context, input, server, start);
	}

	/**
	 * 죽으면 그때 놓인 상태를 그대로 3번 줄로 본다. 같은 차원에서 리스폰하면 월드는 그대로이고 플레이어만 새로 만들어진다.
	 * 인벤토리 유지(keepInventory)를 켜고 핫바를 줄 2 로 옮긴 다음 /kill 로 죽인다. 죽은 것이 클라이언트에 닿은 틱(사망 화면이 떠 있고, 모듈은 아직 그 틱을 돌지 않았다)에
	 * 키를 누른 채 휠을 돌려도 클릭은 없고 그 틱 끝에 줄이 3 으로 돌아온다. 사망 화면의 [리스폰]을 누르면 줄은 3 그대로이고 인벤토리는 죽을 때 놓인 그대로다
	 * (되돌리는 클릭을 보내지 않는다). 그 배치가 새 제자리라서 위 1칸이면 줄 2(칼)와 핫바(포션)가 바뀌어 처음 배치가 된다.
	 * 규칙은 검사 전 값으로 되돌리고, 리스폰한 자리에서 죽기 전 자리로 옮기고, 고른 핫바 칸도 되돌린다.
	 */
	private static void testHotbarCycleDeathReset(ClientGameTestContext context, TestInput input, TestServerContext server, TestClientWorldContext clientWorld) {
		HotbarCycleStart start = startHotbarCycle(context, server);
		int slot = selectedSlot(context);
		double[] home = context.computeOnClient(minecraft -> new double[] {
			minecraft.player.getX(), minecraft.player.getY(), minecraft.player.getZ(), minecraft.player.getYRot(), minecraft.player.getXRot()
		});
		boolean keepInventory = server.computeOnServer(minecraftServer -> minecraftServer.getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY));
		server.runCommand("gamerule keepInventory true");
		context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(true));
		input.holdKey(CafeteriaClient.hotbarCycleKey);
		context.waitTick();

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			cycleHotbar(context, input, server, clicks, 1, 2, new int[] {0, 1, 3, 2}, 2);
			Object living = context.computeOnClient(minecraft -> minecraft.player);
			server.runCommand("kill @a");
			context.waitFor(minecraft -> !minecraft.player.isAlive());
			input.scroll(1.0);
			context.waitTick();
			int[] rows = cycleRows(context);
			int[] client = clientLayout(context);
			int[] serverShown = serverLayout(server);
			List<String> sent = clicks.take();
			check(rows[0] == 3 && rows[1] == 3 && Arrays.equals(client, new int[] {0, 1, 3, 2}) && Arrays.equals(serverShown, new int[] {0, 1, 3, 2}) && sent.isEmpty(),
				"죽은 틱에 키를 누른 채 휠을 돌렸는데 줄이 3 으로 돌아오지 않았거나 인벤토리가 바뀌었습니다: 줄(지금, 가고 싶은) " + Arrays.toString(rows)
					+ ", 클라이언트 " + Arrays.toString(client) + ", 서버 " + Arrays.toString(serverShown) + ", 클릭 " + sent);

			context.clickScreenButton("deathScreen.respawn");
			context.waitFor(minecraft -> minecraft.player != living && minecraft.player.isAlive() && minecraft.screen == null, 600);
			context.waitTicks(5);
			rows = cycleRows(context);
			client = clientLayout(context);
			serverShown = serverLayout(server);
			sent = clicks.take();
			check(rows[0] == 3 && rows[1] == 3 && Arrays.equals(client, new int[] {0, 1, 3, 2}) && Arrays.equals(serverShown, new int[] {0, 1, 3, 2}) && sent.isEmpty(),
				"리스폰했는데 줄이 3 이 아니거나 인벤토리가 죽을 때 놓인 그대로가 아닙니다: 줄(지금, 가고 싶은) " + Arrays.toString(rows)
					+ ", 클라이언트 " + Arrays.toString(client) + ", 서버 " + Arrays.toString(serverShown) + ", 클릭 " + sent);
			// 죽을 때 놓인 상태가 새 제자리다: 위 1칸이면 줄 2(칼)와 핫바(포션)가 바뀌어 처음 배치가 되고, 아래 1칸이면 다시 돌아온다.
			cycleHotbar(context, input, server, clicks, 1, 2, new int[] {0, 1, 2, 3}, 2);
			cycleHotbar(context, input, server, clicks, -1, 3, new int[] {0, 1, 3, 2}, 2);
		} finally {
			server.runCommand("gamerule keepInventory " + keepInventory);
		}

		server.runCommand(String.format(Locale.ROOT, "tp @a %.6f %.6f %.6f %.3f %.3f", home[0], home[1], home[2], home[3], home[4]));
		context.waitFor(minecraft -> minecraft.player.distanceToSqr(home[0], home[1], home[2]) < 0.01);
		clientWorld.waitForChunksRender(true, 600);
		// 리스폰한 플레이어는 0번 칸을 고른 채로 시작하고 서버도 그것을 따른다 (바닐라는 인벤토리 유지여도 고른 칸을 알려 주지 않는다).
		// 다음 검사가 검사 전과 같은 칸에서 시작하게 되돌린다. 바꾼 칸은 클라이언트가 다음 틱에 서버로 보낸다.
		context.runOnClient(minecraft -> minecraft.player.getInventory().setSelectedHotbarSlot(slot));

		for (int tick = 0; tick < 40 && serverSelectedSlot(server) != slot; tick++) {
			context.waitTick();
		}

		check(selectedSlot(context) == slot && serverSelectedSlot(server) == slot,
			"리스폰한 뒤 고른 핫바 칸을 되돌리지 못했습니다: 클라이언트 " + selectedSlot(context) + ", 서버 " + serverSelectedSlot(server) + " (기대 " + slot + ")");
		// 죽음 메시지(채팅 한 줄)가 다음 검사의 스크린샷에 남지 않게 지운다.
		context.runOnClient(minecraft -> {
			minecraft.getToastManager().clear();
			minecraft.gui.getChat().clearMessages(false);
		});
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 핫바 빠른 변경 — 죽으면 줄 3 으로, 리스폰한 뒤에도 인벤토리 그대로 (클릭 없음)");
		finishHotbarCycle(context, input, server, start);
	}

	/** 겉날개 스왑: 기본으로 켜져 있지만 키는 정해져 있지 않다 (키를 정하기 전에는 아무 일도 하지 않는다). 키 버튼 목록은 testModuleKeyButton 이 본다. */
	private static void testElytraSwapDefaults() {
		check(new ElytraSwapModule().isEnabled(), "겉날개 스왑은 기본으로 켜져 있어야 합니다");
		check(CafeteriaClient.elytraSwapKey.getDefaultKey().equals(InputConstants.UNKNOWN),
			"겉날개 스왑 키는 기본으로 정해지지 않아야 합니다: " + CafeteriaClient.elytraSwapKey.getDefaultKey().getName());
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겉날개 스왑 testElytraSwapDefaults — 기본 켜짐, 키 없음");
	}

	/**
	 * 핫바에서: 다이아 흉갑을 입고 겉날개가 핫바 3번 칸에 있으면, 한 번 누름에 가슴 칸(메뉴 칸 6)을 버튼 3 으로 SWAP 하는 클릭 한 번으로 겉날개를 입는다 (핫바 3 = 흉갑).
	 * 다시 누르면 같은 클릭으로 흉갑을 다시 입어 처음 상태가 된다.
	 */
	private static void testElytraSwapFromHotbar(ClientGameTestContext context, TestInput input, TestServerContext server) {
		ElytraSwapStart start = startElytraSwap(context, server);
		elytraSwapItems(context, server, new ItemStack(Items.DIAMOND_CHESTPLATE), Map.of(3, new ItemStack(Items.ELYTRA)));
		Map<Integer, String> initial = serverSwapSlots(server);

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			swapElytra(context, input, server, clicks, "핫바 3번 칸의 겉날개 입기", 3, ElytraSwapModule.Result.ELYTRA, "0:6:3:SWAP");
			swapElytra(context, input, server, clicks, "다시 눌러 핫바 3번 칸의 흉갑 입기", 3, ElytraSwapModule.Result.CHESTPLATE, "0:6:3:SWAP");
		}

		check(serverSwapSlots(server).equals(initial), "두 번 눌렀는데 처음 상태가 아닙니다: " + serverSwapSlots(server) + " (처음 " + initial + ")");
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겉날개 스왑 testElytraSwapFromHotbar — 핫바에서 클릭 한 번, 다시 누르면 처음 상태");
		finishElytraSwap(context, server, start);
	}

	/**
	 * 인벤토리에서: 다이아 흉갑을 입고 겉날개가 인벤토리 20번 칸, 핫바 0~4 가 찬 칸이면 첫 빈 핫바 칸 5 를 거쳐 SWAP 세 번 (20↔핫바 5, 가슴 칸↔핫바 5, 20↔핫바 5).
	 * 끝나면 가슴 칸 = 겉날개, 20 = 흉갑이고 핫바 5 는 처음처럼 비어 있다. 고른 칸은 찬 칸(0)으로 해서, 거쳐 가는 칸이 고른 칸이 아니라 첫 빈 칸인지도 본다.
	 */
	private static void testElytraSwapFromInventory(ClientGameTestContext context, TestInput input, TestServerContext server) {
		ElytraSwapStart start = startElytraSwap(context, server);
		Map<Integer, ItemStack> items = new java.util.HashMap<>();

		for (int slot = 0; slot < 5; slot++) {
			items.put(slot, new ItemStack(Items.STONE, slot + 1));
		}

		items.put(20, new ItemStack(Items.ELYTRA));
		elytraSwapItems(context, server, new ItemStack(Items.DIAMOND_CHESTPLATE), items);
		context.runOnClient(minecraft -> minecraft.player.getInventory().selected = 0);

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			swapElytra(context, input, server, clicks, "인벤토리 20번 칸의 겉날개 입기", 20, ElytraSwapModule.Result.ELYTRA, "0:20:5:SWAP", "0:6:5:SWAP", "0:20:5:SWAP");
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겉날개 스왑 testElytraSwapFromInventory — 인벤토리에서 첫 빈 핫바 칸을 거쳐 클릭 세 번");
		finishElytraSwap(context, server, start);
	}

	/**
	 * 핫바가 꽉 찼을 때: 핫바 아홉 칸이 모두 다른 물건이고 고른 칸이 2, 겉날개가 인벤토리 30번 칸이면 고른 칸 2 를 거쳐 SWAP 세 번.
	 * 끝나면 핫바 2 의 물건이 처음과 개수·구성요소까지 같다 (ItemStack.matches).
	 */
	private static void testElytraSwapFromInventoryFullHotbar(ClientGameTestContext context, TestInput input, TestServerContext server) {
		ElytraSwapStart start = startElytraSwap(context, server);
		List<ItemStack> hotbar = List.of(new ItemStack(Items.STONE, 1), new ItemStack(Items.DIRT, 2), new ItemStack(Items.ARROW, 23), new ItemStack(Items.COBBLESTONE, 4),
			new ItemStack(Items.OAK_PLANKS, 5), new ItemStack(Items.TORCH, 6), new ItemStack(Items.BREAD, 7), new ItemStack(Items.APPLE, 8), new ItemStack(Items.STICK, 9));
		Map<Integer, ItemStack> items = new java.util.HashMap<>();

		for (int slot = 0; slot < hotbar.size(); slot++) {
			items.put(slot, hotbar.get(slot));
		}

		items.put(30, new ItemStack(Items.ELYTRA));
		elytraSwapItems(context, server, new ItemStack(Items.DIAMOND_CHESTPLATE), items);
		context.runOnClient(minecraft -> minecraft.player.getInventory().selected = 2);

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			swapElytra(context, input, server, clicks, "핫바가 꽉 찼을 때 인벤토리 30번 칸의 겉날개 입기", 30, ElytraSwapModule.Result.ELYTRA, "0:30:2:SWAP", "0:6:2:SWAP", "0:30:2:SWAP");
		}

		boolean serverSame = server.computeOnServer(minecraftServer -> ItemStack.matches(minecraftServer.getPlayerList().getPlayers().get(0).getInventory().getItem(2), hotbar.get(2)));
		boolean clientSame = context.computeOnClient(minecraft -> ItemStack.matches(minecraft.player.getInventory().getItem(2), hotbar.get(2)));
		check(serverSame && clientSame, "핫바가 꽉 찼을 때 거쳐 간 고른 칸(2)의 물건이 처음과 다릅니다 (서버 같음, 클라이언트 같음): " + serverSame + ", " + clientSame);
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겉날개 스왑 testElytraSwapFromInventoryFullHotbar — 핫바가 꽉 차면 고른 칸을 거치고 그 칸의 물건은 그대로");
		finishElytraSwap(context, server, start);
	}

	/** 가슴 칸이 비어 있으면: 겉날개가 핫바 0 에 있을 때 가슴 칸(6)을 버튼 0 으로 SWAP 한 번에 겉날개를 입는다 (핫바 0 은 빈다). */
	private static void testElytraSwapEmptyChest(ClientGameTestContext context, TestInput input, TestServerContext server) {
		ElytraSwapStart start = startElytraSwap(context, server);
		elytraSwapItems(context, server, ItemStack.EMPTY, Map.of(0, new ItemStack(Items.ELYTRA)));

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			swapElytra(context, input, server, clicks, "빈 가슴 칸에 핫바 0번 칸의 겉날개 입기", 0, ElytraSwapModule.Result.ELYTRA, "0:6:0:SWAP");
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겉날개 스왑 testElytraSwapEmptyChest — 빈 가슴 칸에 클릭 한 번");
		finishElytraSwap(context, server, start);
	}

	/**
	 * 되돌릴 흉갑을 점수로 고르기: 겉날개를 입고(서버 명령으로 입힘) 철 흉갑이 핫바 1, 네더라이트 흉갑이 인벤토리 15 에 있으면 방어가 높은 네더라이트를 입는다
	 * (첫 빈 핫바 칸 0 을 거쳐 SWAP 세 번). 핫바의 철 흉갑이 클릭은 적지만 점수가 먼저다.
	 * 앞 검사들이 기억시킨(마지막으로 벗긴) 다이아 흉갑은 없으므로 기억이 아니라 점수로 고른 것이다.
	 */
	private static void testElytraSwapBestChestplate(ClientGameTestContext context, TestInput input, TestServerContext server) {
		ElytraSwapStart start = startElytraSwap(context, server);
		elytraSwapItems(context, server, ItemStack.EMPTY, Map.of(1, new ItemStack(Items.IRON_CHESTPLATE), 15, new ItemStack(Items.NETHERITE_CHESTPLATE)));
		server.runCommand("item replace entity @a armor.chest with minecraft:elytra");
		context.waitFor(minecraft -> minecraft.player.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA));

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			swapElytra(context, input, server, clicks, "철 흉갑(핫바 1)과 네더라이트 흉갑(인벤토리 15)이 있을 때 흉갑 입기", 15, ElytraSwapModule.Result.CHESTPLATE,
				"0:15:0:SWAP", "0:6:0:SWAP", "0:15:0:SWAP");
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겉날개 스왑 testElytraSwapBestChestplate — 기억한 흉갑이 없으면 방어가 높은 흉갑");
		finishElytraSwap(context, server, start);
	}

	/**
	 * 방금 벗은 흉갑으로 되돌리기: 철 흉갑을 입고 겉날개가 핫바 0, 더 좋은 다이아 흉갑이 인벤토리 15 에 있을 때 누르면 겉날개 (핫바 0 = 철 흉갑),
	 * 다시 누르면 다이아가 아니라 방금 벗은 철 흉갑을 다시 입는다.
	 */
	private static void testElytraSwapReturnsSameChestplate(ClientGameTestContext context, TestInput input, TestServerContext server) {
		ElytraSwapStart start = startElytraSwap(context, server);
		elytraSwapItems(context, server, new ItemStack(Items.IRON_CHESTPLATE), Map.of(0, new ItemStack(Items.ELYTRA), 15, new ItemStack(Items.DIAMOND_CHESTPLATE)));

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			swapElytra(context, input, server, clicks, "철 흉갑을 입고 핫바 0번 칸의 겉날개 입기", 0, ElytraSwapModule.Result.ELYTRA, "0:6:0:SWAP");
			swapElytra(context, input, server, clicks, "다시 눌러 방금 벗은 철 흉갑(핫바 0) 입기", 0, ElytraSwapModule.Result.CHESTPLATE, "0:6:0:SWAP");
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겉날개 스왑 testElytraSwapReturnsSameChestplate — 더 좋은 흉갑이 있어도 방금 벗은 흉갑");
		finishElytraSwap(context, server, start);
	}

	/**
	 * 부서지기 직전 겉날개: 피해가 최대 − 1 인 겉날개(한 번 더 쓰면 부서진다, 바닐라도 활공을 허락하지 않는다)만 핫바 0 에 있으면 클릭 없이 "쓸 수 있는 겉날개가 없습니다".
	 * 멀쩡한 겉날개를 인벤토리 12 에 더하면 그것을 입는다 (핫바 0 이 차 있으므로 첫 빈 핫바 칸 1 을 거쳐 SWAP 세 번).
	 */
	private static void testElytraSwapSkipsBrokenElytra(ClientGameTestContext context, TestInput input, TestServerContext server) {
		ElytraSwapStart start = startElytraSwap(context, server);
		ItemStack broken = new ItemStack(Items.ELYTRA);
		broken.setDamageValue(broken.getMaxDamage() - 1);
		elytraSwapItems(context, server, new ItemStack(Items.DIAMOND_CHESTPLATE), Map.of(0, broken));

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			swapElytra(context, input, server, clicks, "부서지기 직전 겉날개만 있을 때", -1, ElytraSwapModule.Result.NO_ELYTRA);
			server.runOnServer(minecraftServer -> minecraftServer.getPlayerList().getPlayers().get(0).getInventory().setItem(12, new ItemStack(Items.ELYTRA)));
			context.waitFor(minecraft -> minecraft.player.getInventory().getItem(12).is(Items.ELYTRA));
			swapElytra(context, input, server, clicks, "멀쩡한 겉날개(인벤토리 12)를 더했을 때", 12, ElytraSwapModule.Result.ELYTRA, "0:12:1:SWAP", "0:6:1:SWAP", "0:12:1:SWAP");
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겉날개 스왑 testElytraSwapSkipsBrokenElytra — 부서지기 직전 겉날개는 입지 않음");
		finishElytraSwap(context, server, start);
	}

	/**
	 * 귀속 저주가 걸린 흉갑은 입지 않는다 (입으면 다시 벗지 못한다): 겉날개를 입고 귀속 저주 다이아 흉갑이 핫바 0, 철 흉갑이 인벤토리 10 에 있으면
	 * 방어가 더 높은 다이아가 아니라 철 흉갑을 입는다 (첫 빈 핫바 칸 1 을 거쳐 SWAP 세 번). 철 흉갑을 치우고 벗었던 겉날개를 다시 입힌 뒤 누르면 클릭 없이 "흉갑이 없습니다".
	 */
	private static void testElytraSwapSkipsCursedCandidate(ClientGameTestContext context, TestInput input, TestServerContext server) {
		ElytraSwapStart start = startElytraSwap(context, server);
		ItemStack cursed = server.computeOnServer(minecraftServer -> bindingCursed(minecraftServer, Items.DIAMOND_CHESTPLATE));
		elytraSwapItems(context, server, new ItemStack(Items.ELYTRA), Map.of(0, cursed, 10, new ItemStack(Items.IRON_CHESTPLATE)));

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			swapElytra(context, input, server, clicks, "귀속 저주 다이아 흉갑(핫바 0)과 철 흉갑(인벤토리 10)이 있을 때", 10, ElytraSwapModule.Result.CHESTPLATE,
				"0:10:1:SWAP", "0:6:1:SWAP", "0:10:1:SWAP");
			// 입은 철 흉갑을 치우고, 벗어서 인벤토리 10 에 간 겉날개를 다시 입힌다.
			server.runOnServer(minecraftServer -> {
				Inventory inventory = minecraftServer.getPlayerList().getPlayers().get(0).getInventory();
				inventory.setItem(ELYTRA_SWAP_CHEST, inventory.getItem(10));
				inventory.setItem(10, ItemStack.EMPTY);
			});
			context.waitFor(minecraft -> minecraft.player.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA) && minecraft.player.getInventory().getItem(10).isEmpty());
			swapElytra(context, input, server, clicks, "귀속 저주 흉갑만 있을 때", -1, ElytraSwapModule.Result.NO_CHESTPLATE);
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겉날개 스왑 testElytraSwapSkipsCursedCandidate — 귀속 저주 흉갑은 입지 않음");
		finishElytraSwap(context, server, start);
	}

	/** 귀속 저주가 걸린 흉갑을 입고 있으면 벗을 수 없으므로, 겉날개가 핫바 0 에 있어도 클릭 없이 "귀속 저주 때문에 벗을 수 없습니다". 가슴 칸은 그대로다. */
	private static void testElytraSwapBinding(ClientGameTestContext context, TestInput input, TestServerContext server) {
		ElytraSwapStart start = startElytraSwap(context, server);
		ItemStack cursed = server.computeOnServer(minecraftServer -> bindingCursed(minecraftServer, Items.DIAMOND_CHESTPLATE));
		elytraSwapItems(context, server, cursed, Map.of(0, new ItemStack(Items.ELYTRA)));

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			swapElytra(context, input, server, clicks, "귀속 저주 흉갑을 입고 있을 때", -1, ElytraSwapModule.Result.BINDING);
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겉날개 스왑 testElytraSwapBinding — 귀속 저주 흉갑을 입었으면 벗지 않음");
		finishElytraSwap(context, server, start);
	}

	/**
	 * 동작하지 않을 때: 인벤토리 화면을 연 채 누르거나, 누른 틱에 인벤토리 화면이 열리거나 (같은 틱에 인벤토리 키), 모듈이 꺼져 있으면
	 * 클릭이 없고 인벤토리와 결과(lastResult)가 그대로다. 모듈을 다시 켠 뒤에도 꺼져 있을 때의 누름으로 바꿔 입지 않는다 (쌓이지 않는다).
	 */
	private static void testElytraSwapBlocked(ClientGameTestContext context, TestInput input, TestServerContext server) {
		ElytraSwapStart start = startElytraSwap(context, server);
		elytraSwapItems(context, server, new ItemStack(Items.DIAMOND_CHESTPLATE), Map.of(0, new ItemStack(Items.ELYTRA)));
		Map<Integer, String> before = serverSwapSlots(server);
		ElytraSwapModule.Result last = context.computeOnClient(minecraft -> ((ElytraSwapModule) Modules.ELYTRA_SWAP).lastResult());

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			// 1) 인벤토리 화면을 연 채 누름.
			context.setScreen(() -> new InventoryScreen(Minecraft.getInstance().player));
			input.pressKey(CafeteriaClient.elytraSwapKey);
			context.waitTicks(5);
			checkElytraSwapIgnored(context, server, clicks, before, last, "인벤토리 화면을 연 채 눌렀는데");
			context.setScreen(() -> null);
			context.waitTicks(5);
			checkElytraSwapIgnored(context, server, clicks, before, last, "인벤토리 화면을 연 채 누르고 닫았는데");

			// 2) 같은 틱에 인벤토리 키도 누름 (pressKey 가 그 틱을 보낸다): 누름은 세어졌지만 그 틱 끝(모듈의 틱)에는 화면이 열려 있다.
			input.holdKey(CafeteriaClient.elytraSwapKey);
			input.pressKey(options -> options.keyInventory);
			input.releaseKey(CafeteriaClient.elytraSwapKey);
			check(context.computeOnClient(minecraft -> minecraft.screen instanceof InventoryScreen), "인벤토리 키를 눌렀는데 그 틱에 인벤토리가 열리지 않았습니다");
			context.waitTicks(5);
			checkElytraSwapIgnored(context, server, clicks, before, last, "누른 틱에 인벤토리 화면이 열렸는데");
			context.setScreen(() -> null);
			context.waitTicks(5);
			checkElytraSwapIgnored(context, server, clicks, before, last, "누른 틱에 연 인벤토리 화면을 닫았는데");

			// 3) 모듈을 끄고 누름. 다시 켠 뒤 누르지 않고 기다려도 바꿔 입지 않는다.
			context.runOnClient(minecraft -> Modules.ELYTRA_SWAP.setEnabled(false));
			input.pressKey(CafeteriaClient.elytraSwapKey);
			context.waitTicks(5);
			checkElytraSwapIgnored(context, server, clicks, before, last, "모듈이 꺼져 있는데");
			context.runOnClient(minecraft -> Modules.ELYTRA_SWAP.setEnabled(true));
			context.waitTicks(5);
			checkElytraSwapIgnored(context, server, clicks, before, last, "꺼져 있을 때 누르고 모듈을 다시 켰는데");
		} finally {
			context.runOnClient(minecraft -> Modules.ELYTRA_SWAP.setEnabled(true));
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겉날개 스왑 testElytraSwapBlocked — 화면이 열렸거나 모듈이 꺼져 있으면 동작하지 않고 누름이 쌓이지 않음 (결과 {})", last);
		finishElytraSwap(context, server, start);
	}

	/**
	 * 최대 묶음 수보다 많이 든 물건 (서버·플러그인이 만들 수 있다). 바닐라 SWAP 은 그런 묶음을 나누고, 인벤토리가 차 있으면 밀려난 물건을 땅에 떨어뜨린다.
	 *  1) 인벤토리 36칸이 다 찼고 고른 칸(거쳐 갈 핫바 칸) 2 에 다이아 칼 2개(최대 1개)가 한 칸에 있으면, 다이아 흉갑을 입고 겉날개가 인벤토리 20 에 있어도
	 *     클릭을 보내지 않는다: 인벤토리·결과(lastResult) 그대로, 안내 없음, 플레이어 둘레에 떨어진 물건 없음.
	 *  2) 입은 가슴 칸 물건이 그런 묶음(다이아 흉갑 2개)이어도 클릭을 보내지 않는다 (겉날개가 핫바 0 에 있어도).
	 *  3) 그런 묶음의 겉날개(2개)는 후보가 아니다: 그것만 있으면 클릭 없이 "쓸 수 있는 겉날개가 없습니다".
	 */
	private static void testElytraSwapOversizedStack(ClientGameTestContext context, TestInput input, TestServerContext server) {
		ElytraSwapStart start = startElytraSwap(context, server);
		Map<Integer, ItemStack> full = new java.util.HashMap<>();

		for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
			full.put(slot, new ItemStack(Items.STONE, slot + 1));
		}

		full.put(2, new ItemStack(Items.DIAMOND_SWORD, 2));
		full.put(20, new ItemStack(Items.ELYTRA));
		elytraSwapItems(context, server, new ItemStack(Items.DIAMOND_CHESTPLATE), full);
		context.runOnClient(minecraft -> minecraft.player.getInventory().selected = 2);
		ElytraSwapModule.Result last = context.computeOnClient(minecraft -> ((ElytraSwapModule) Modules.ELYTRA_SWAP).lastResult());
		int droppedBefore = itemEntitiesNearPlayer(server);

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			Map<Integer, String> before = serverSwapSlots(server);
			input.pressKey(CafeteriaClient.elytraSwapKey);
			context.waitTicks(5);
			checkElytraSwapIgnored(context, server, clicks, before, last, "거쳐 갈 고른 칸에 최대보다 많이 든 묶음이 있는데");
			int dropped = itemEntitiesNearPlayer(server);
			check(dropped == droppedBefore, "거쳐 갈 고른 칸에 최대보다 많이 든 묶음이 있을 때 물건이 땅에 떨어졌습니다: 둘레의 물건 " + droppedBefore + " → " + dropped);

			elytraSwapItems(context, server, new ItemStack(Items.DIAMOND_CHESTPLATE, 2), Map.of(0, new ItemStack(Items.ELYTRA)));
			Map<Integer, String> wornBefore = serverSwapSlots(server);
			input.pressKey(CafeteriaClient.elytraSwapKey);
			context.waitTicks(5);
			checkElytraSwapIgnored(context, server, clicks, wornBefore, last, "입은 가슴 칸 물건이 최대보다 많이 든 묶음인데");

			elytraSwapItems(context, server, new ItemStack(Items.DIAMOND_CHESTPLATE), Map.of(0, new ItemStack(Items.ELYTRA, 2)));
			swapElytra(context, input, server, clicks, "최대보다 많이 든 겉날개 묶음만 있을 때", -1, ElytraSwapModule.Result.NO_ELYTRA);
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겉날개 스왑 testElytraSwapOversizedStack — 최대보다 많이 든 묶음은 나누지 않음 (클릭 없음, 떨어진 물건 없음)");
		finishElytraSwap(context, server, start);
	}

	/** 서버에서 플레이어 둘레 8칸 안에 떨어져 있는 물건(아이템 엔티티)의 수. */
	private static int itemEntitiesNearPlayer(TestServerContext server) {
		return server.computeOnServer(minecraftServer -> {
			var player = minecraftServer.getPlayerList().getPlayers().get(0);
			return player.level().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(8.0)).size();
		});
	}

	/**
	 * 개수가 2 이상인 후보 (최대 묶음 수를 바꿔 겹쳐 든 흉갑·겉날개, 서버·데이터팩이 만들 수 있다): 가슴 칸에는 하나만 들어가므로 그런 묶음을 SWAP 하면
	 * 바닐라가 하나만 입히고, 입고 있던 물건을 인벤토리에 넣거나 인벤토리가 차 있으면 땅에 떨어뜨린다. 그래서 최대보다 많지 않아도 후보가 아니다.
	 * 겉날개를 입고, 하나뿐인 흉갑이 최대 2개까지 겹치는 다이아 흉갑 2개 묶음으로 핫바 0 에 있고 인벤토리의 나머지 칸이 다 찼으면
	 * 누름에 클릭 없이 "흉갑이 없습니다": 인벤토리·가슴 칸 그대로, 플레이어 둘레에 떨어진 물건 없음.
	 */
	private static void testElytraSwapStackedChestplate(ClientGameTestContext context, TestInput input, TestServerContext server) {
		ElytraSwapStart start = startElytraSwap(context, server);
		// 바닐라는 내구도가 있는 물건을 겹치지 못하게 한다 (/give 도 거절한다). 서버가 만들 수 있는 모양대로 내구도를 빼고 최대 묶음 수를 2 로 한다.
		ItemStack stacked = new ItemStack(Items.DIAMOND_CHESTPLATE, 2);
		stacked.remove(DataComponents.MAX_DAMAGE);
		stacked.set(DataComponents.MAX_STACK_SIZE, 2);
		Map<Integer, ItemStack> full = new java.util.HashMap<>();

		for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
			full.put(slot, new ItemStack(Items.STONE, slot + 1));
		}

		full.put(0, stacked);
		elytraSwapItems(context, server, new ItemStack(Items.ELYTRA), full);
		int droppedBefore = itemEntitiesNearPlayer(server);

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			swapElytra(context, input, server, clicks, "하나뿐인 흉갑이 최대 2개까지 겹치는 2개 묶음일 때", -1, ElytraSwapModule.Result.NO_CHESTPLATE);
		}

		int dropped = itemEntitiesNearPlayer(server);
		check(dropped == droppedBefore, "하나뿐인 흉갑이 2개 묶음일 때 물건이 땅에 떨어졌습니다: 둘레의 물건 " + droppedBefore + " → " + dropped);
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겉날개 스왑 testElytraSwapStackedChestplate — 2개 이상 겹친 흉갑은 입지 않음 (클릭 없음, 떨어진 물건 없음)");
		finishElytraSwap(context, server, start);
	}

	/**
	 * 개수가 2 이상인 겉날개도 후보가 아니다 (2개 이상 겹친 흉갑과 같은 까닭): 다이아 흉갑을 입고, 하나뿐인 겉날개가 최대 2개까지 겹치는 2개 묶음으로
	 * 핫바 0 에 있으면 누름에 클릭 없이 "쓸 수 있는 겉날개가 없습니다". 이 규칙이 없으면 핫바에서 입는 클릭 한 번을 보낸다.
	 */
	private static void testElytraSwapStackedElytra(ClientGameTestContext context, TestInput input, TestServerContext server) {
		ElytraSwapStart start = startElytraSwap(context, server);
		// 2개 이상 겹친 흉갑 검사와 같이, 서버가 만들 수 있는 모양대로 내구도를 빼고 최대 묶음 수를 2 로 한다.
		ItemStack stacked = new ItemStack(Items.ELYTRA, 2);
		stacked.remove(DataComponents.MAX_DAMAGE);
		stacked.set(DataComponents.MAX_STACK_SIZE, 2);
		elytraSwapItems(context, server, new ItemStack(Items.DIAMOND_CHESTPLATE), Map.of(0, stacked));

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			swapElytra(context, input, server, clicks, "하나뿐인 겉날개가 최대 2개까지 겹치는 2개 묶음일 때", -1, ElytraSwapModule.Result.NO_ELYTRA);
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겉날개 스왑 testElytraSwapStackedElytra — 2개 이상 겹친 겉날개는 입지 않음 (클릭 없음)");
		finishElytraSwap(context, server, start);
	}

	/**
	 * 다른 키 설정과 같은 키여도: 겉날개 스왑 키와 바닐라 "핫바 저장"(key.saveToolbarActivator, 혼자 누르면 아무 일도 하지 않음)을 같은 키에 묶고 누르면 바꿔 입는다.
	 * 바닐라는 키 하나에 키 설정 하나만 이어 주므로 겹친 쪽은 눌림을 받지 못할 수 있다. 끝나면 두 키를 기본으로 되돌린다.
	 */
	private static void testElytraSwapSharedKey(ClientGameTestContext context, TestInput input, TestServerContext server) {
		ElytraSwapStart start = startElytraSwap(context, server);
		elytraSwapItems(context, server, new ItemStack(Items.DIAMOND_CHESTPLATE), Map.of(0, new ItemStack(Items.ELYTRA)));
		context.runOnClient(minecraft -> {
			minecraft.options.keySaveHotbarActivator.setKey(KeyBindingHelper.getBoundKeyOf(CafeteriaClient.elytraSwapKey));
			KeyMapping.resetMapping();
		});

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			swapElytra(context, input, server, clicks, "핫바 저장과 같은 키로 겉날개 입기", 0, ElytraSwapModule.Result.ELYTRA, "0:6:0:SWAP");
		} finally {
			context.runOnClient(minecraft -> {
				minecraft.options.keySaveHotbarActivator.setKey(minecraft.options.keySaveHotbarActivator.getDefaultKey());
				KeyMapping.resetMapping();
			});
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겉날개 스왑 testElytraSwapSharedKey — 핫바 저장과 같은 키여도 동작");
		finishElytraSwap(context, server, start);
	}

	/**
	 * 한 틱에 두 번 누르면 두 번 바꾼다 (클라이언트가 클릭 결과를 바로 반영하므로 두 번째는 되돌리기다): 다이아 흉갑을 입고 겉날개가 인벤토리 20 에 있을 때
	 * 같은 틱에 두 번 누르면 첫 빈 핫바 칸 0 을 거쳐 겉날개를 입는 SWAP 세 번과 방금 벗은 흉갑을 다시 입는 SWAP 세 번을 보낸다.
	 * 누른 틱이 끝났을 때 이미 처음 상태이고 (두 누름을 그 틱에 모두 처리했다), 서버도 처음 상태가 된다.
	 */
	private static void testElytraSwapDoublePress(ClientGameTestContext context, TestInput input, TestServerContext server) {
		ElytraSwapStart start = startElytraSwap(context, server);
		elytraSwapItems(context, server, new ItemStack(Items.DIAMOND_CHESTPLATE), Map.of(20, new ItemStack(Items.ELYTRA)));
		Map<Integer, String> initial = serverSwapSlots(server);
		int count = server.computeOnServer(minecraftServer -> itemCount(minecraftServer.getPlayerList().getPlayers().get(0).getInventory()));
		context.runOnClient(minecraft -> minecraft.gui.setOverlayMessage(Component.empty(), false));

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			// pressKey 는 누를 때마다 한 틱을 보내므로, 키를 두 번 눌렀다 뗀 뒤 한 틱만 보낸다.
			input.holdKey(CafeteriaClient.elytraSwapKey);
			input.releaseKey(CafeteriaClient.elytraSwapKey);
			input.holdKey(CafeteriaClient.elytraSwapKey);
			input.releaseKey(CafeteriaClient.elytraSwapKey);
			context.waitTick();
			Map<Integer, String> afterTick = clientSwapSlots(context);
			ElytraSwapModule.Result result = context.computeOnClient(minecraft -> ((ElytraSwapModule) Modules.ELYTRA_SWAP).lastResult());
			check(afterTick.equals(initial) && result == ElytraSwapModule.Result.CHESTPLATE,
				"한 틱에 두 번 눌렀는데 그 틱에 두 번 바꾸지 않았습니다: 클라이언트 " + afterTick + " (처음 " + initial + "), 결과 " + result);
			// 끝 상태가 처음과 같아서 인벤토리로는 서버가 처리한 때를 알 수 없다. 넉넉히 기다린다.
			context.waitTicks(10);
			List<String> sent = clicks.take();
			List<String> want = List.of("0:20:0:SWAP", "0:6:0:SWAP", "0:20:0:SWAP", "0:20:0:SWAP", "0:6:0:SWAP", "0:20:0:SWAP");
			check(sent.equals(want), "한 틱에 두 번 눌렀을 때 서버로 보낸 클릭이 다릅니다: " + sent + " (기대 " + want + ")");
		}

		Map<Integer, String> serverShown = serverSwapSlots(server);
		Map<Integer, String> clientShown = clientSwapSlots(context);
		check(serverShown.equals(initial) && clientShown.equals(initial),
			"한 틱에 두 번 누른 뒤 처음 상태가 아닙니다: 서버 " + serverShown + ", 클라이언트 " + clientShown + " (처음 " + initial + ")");
		boolean clientCarried = context.computeOnClient(minecraft -> minecraft.player.inventoryMenu.getCarried().isEmpty());
		boolean serverCarried = server.computeOnServer(minecraftServer -> minecraftServer.getPlayerList().getPlayers().get(0).inventoryMenu.getCarried().isEmpty());
		check(clientCarried && serverCarried, "한 틱에 두 번 누른 뒤 커서에 물건이 남았습니다 (클라이언트 빔, 서버 빔): " + clientCarried + ", " + serverCarried);
		int after = server.computeOnServer(minecraftServer -> itemCount(minecraftServer.getPlayerList().getPlayers().get(0).getInventory()));
		check(after == count, "한 틱에 두 번 누른 뒤 물건 개수 합(가슴 칸 포함)이 달라졌습니다: " + count + " → " + after);
		String notice = elytraSwapNotice(context);
		check(notice == null, "한 틱에 두 번 바꿔 입었는데 안내가 떴습니다: " + notice);
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겉날개 스왑 testElytraSwapDoublePress — 한 틱에 두 번 누르면 그 틱에 두 번 바꿔 처음 상태");
		finishElytraSwap(context, server, start);
	}

	/**
	 * 크리에이티브에서는 귀속 저주가 걸린 흉갑도 벗고 입는다 (바닐라 갑옷 칸과 같다): 귀속 저주 다이아 흉갑을 입고 겉날개가 핫바 0 에 있으면
	 * 안내 없이 겉날개를 입고 (클릭 한 번), 다시 누르면 그 흉갑을 후보로 보고 다시 입는다. 끝나면 서바이벌로 되돌린다.
	 */
	private static void testElytraSwapCreative(ClientGameTestContext context, TestInput input, TestServerContext server) {
		ElytraSwapStart start = startElytraSwap(context, server);
		ItemStack cursed = server.computeOnServer(minecraftServer -> bindingCursed(minecraftServer, Items.DIAMOND_CHESTPLATE));
		elytraSwapItems(context, server, cursed, Map.of(0, new ItemStack(Items.ELYTRA)));

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			server.runCommand("gamemode creative @a");
			// 클라이언트는 크리에이티브인지를 플레이어 목록의 게임 모드로 본다. 게임 모드 알림과 따로 오므로 둘 다 기다린다 (startElytraSwap 과 같다).
			context.waitFor(minecraft -> minecraft.gameMode.getPlayerMode() == GameType.CREATIVE && minecraft.player.isCreative());
			swapElytra(context, input, server, clicks, "크리에이티브에서 귀속 저주 흉갑을 입고 핫바 0번 칸의 겉날개 입기", 0, ElytraSwapModule.Result.ELYTRA, "0:6:0:SWAP");
			swapElytra(context, input, server, clicks, "크리에이티브에서 다시 눌러 귀속 저주 흉갑(핫바 0) 입기", 0, ElytraSwapModule.Result.CHESTPLATE, "0:6:0:SWAP");
		} finally {
			server.runCommand("gamemode survival @a");
			context.waitFor(minecraft -> minecraft.gameMode.getPlayerMode() == GameType.SURVIVAL && !minecraft.player.isCreative());
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겉날개 스왑 testElytraSwapCreative — 크리에이티브에서는 귀속 저주 흉갑도 벗고 입음");
		finishElytraSwap(context, server, start);
	}

	/**
	 * 흉갑의 방어가 같으면 방어 강도가 높은 것: 겉날개를 입고 다이아 흉갑(방어 8, 강도 2)이 핫바 1, 네더라이트 흉갑(방어 8, 강도 3)이 인벤토리 15 에 있으면
	 * 네더라이트를 입는다 (첫 빈 핫바 칸 0 을 거쳐 SWAP 세 번). 강도를 보지 않으면 점수가 같아 핫바의 다이아가 먼저다.
	 * 앞 검사들이 기억시킨(마지막으로 벗긴) 흉갑이 고르기에 끼지 않게, 먼저 가죽 흉갑을 입고 겉날개로 바꿔 기억을 가죽 흉갑으로 한다.
	 */
	private static void testElytraSwapToughnessTieBreak(ClientGameTestContext context, TestInput input, TestServerContext server) {
		ElytraSwapStart start = startElytraSwap(context, server);
		elytraSwapItems(context, server, new ItemStack(Items.LEATHER_CHESTPLATE), Map.of(0, new ItemStack(Items.ELYTRA)));

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			swapElytra(context, input, server, clicks, "기억을 가죽 흉갑으로 하려고 겉날개 입기", 0, ElytraSwapModule.Result.ELYTRA, "0:6:0:SWAP");
			elytraSwapItems(context, server, new ItemStack(Items.ELYTRA), Map.of(1, new ItemStack(Items.DIAMOND_CHESTPLATE), 15, new ItemStack(Items.NETHERITE_CHESTPLATE)));
			swapElytra(context, input, server, clicks, "다이아 흉갑(핫바 1, 강도 2)과 네더라이트 흉갑(인벤토리 15, 강도 3)이 있을 때 흉갑 입기", 15,
				ElytraSwapModule.Result.CHESTPLATE, "0:15:0:SWAP", "0:6:0:SWAP", "0:15:0:SWAP");
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겉날개 스왑 testElytraSwapToughnessTieBreak — 방어가 같으면 방어 강도가 높은 흉갑");
		finishElytraSwap(context, server, start);
	}

	/**
	 * 흉갑의 방어와 방어 강도가 같으면 마법이 부여된 것: 겉날개를 입고 철 흉갑이 핫바 1, 내구성 I 철 흉갑이 인벤토리 15 에 있으면 마법이 부여된 쪽을 입는다
	 * (첫 빈 핫바 칸 0 을 거쳐 SWAP 세 번). 마법 부여를 보지 않으면 점수가 같아 핫바의 철 흉갑이 먼저다. 기억은 방어 강도 검사처럼 가죽 흉갑으로 해 둔다.
	 */
	private static void testElytraSwapEnchantedTieBreak(ClientGameTestContext context, TestInput input, TestServerContext server) {
		ElytraSwapStart start = startElytraSwap(context, server);
		ItemStack enchanted = server.computeOnServer(minecraftServer -> {
			ItemStack stack = new ItemStack(Items.IRON_CHESTPLATE);
			stack.enchant(minecraftServer.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.UNBREAKING), 1);
			return stack;
		});
		elytraSwapItems(context, server, new ItemStack(Items.LEATHER_CHESTPLATE), Map.of(0, new ItemStack(Items.ELYTRA)));

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			swapElytra(context, input, server, clicks, "기억을 가죽 흉갑으로 하려고 겉날개 입기", 0, ElytraSwapModule.Result.ELYTRA, "0:6:0:SWAP");
			elytraSwapItems(context, server, new ItemStack(Items.ELYTRA), Map.of(1, new ItemStack(Items.IRON_CHESTPLATE), 15, enchanted));
			swapElytra(context, input, server, clicks, "철 흉갑(핫바 1)과 내구성 I 철 흉갑(인벤토리 15)이 있을 때 흉갑 입기", 15, ElytraSwapModule.Result.CHESTPLATE,
				"0:15:0:SWAP", "0:6:0:SWAP", "0:15:0:SWAP");
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겉날개 스왑 testElytraSwapEnchantedTieBreak — 방어와 방어 강도가 같으면 마법이 부여된 흉갑");
		finishElytraSwap(context, server, start);
	}

	/**
	 * 핫바가 꽉 차고 고른 칸의 물건이 가슴 칸에 입는 물건이면 그 칸을 거치지 않는다. 서버가 첫 클릭만 거절하면 두 번째 클릭이 거쳐 가는 칸의 물건을 입히는데,
	 * 귀속 저주가 걸린 것이면 다시 벗지 못하기 때문이다.
	 *  1) 다이아 흉갑을 입고 하나뿐인 겉날개가 인벤토리 25 에 있고, 핫바가 금 흉갑(0), 다이아 칼 2개(1, 최대 1개), 귀속 저주 철 흉갑(2, 고른 칸), 돌(3~8)로
	 *     꽉 찼으면, 가슴 칸에 입지 않고 최대보다 많이 들지 않은 물건이 든 핫바 칸 중 첫째인 3 을 거쳐 SWAP 세 번. 고른 칸 2 의 물건은 그대로다.
	 *  2) 핫바가 모두 가슴 칸에 입는 물건이나 최대보다 많이 든 묶음이면 클릭을 보내지 않는다: 인벤토리·결과(lastResult) 그대로, 안내 없음.
	 * 두 경우 모두 플레이어 둘레에 떨어진 물건이 없다.
	 */
	private static void testElytraSwapFullHotbarWearable(ClientGameTestContext context, TestInput input, TestServerContext server) {
		ElytraSwapStart start = startElytraSwap(context, server);
		ItemStack cursed = server.computeOnServer(minecraftServer -> bindingCursed(minecraftServer, Items.IRON_CHESTPLATE));
		Map<Integer, ItemStack> items = new java.util.HashMap<>();
		items.put(0, new ItemStack(Items.GOLDEN_CHESTPLATE));
		items.put(1, new ItemStack(Items.DIAMOND_SWORD, 2));
		items.put(2, cursed);

		for (int column = 3; column < Inventory.getSelectionSize(); column++) {
			items.put(column, new ItemStack(Items.STONE, column + 1));
		}

		items.put(25, new ItemStack(Items.ELYTRA));
		elytraSwapItems(context, server, new ItemStack(Items.DIAMOND_CHESTPLATE), items);
		context.runOnClient(minecraft -> minecraft.player.getInventory().selected = 2);
		int droppedBefore = itemEntitiesNearPlayer(server);

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			swapElytra(context, input, server, clicks, "핫바가 꽉 차고 고른 칸(2)이 귀속 저주 철 흉갑일 때 인벤토리 25번 칸의 겉날개 입기", 25, ElytraSwapModule.Result.ELYTRA,
				"0:25:3:SWAP", "0:6:3:SWAP", "0:25:3:SWAP");

			// 2) 핫바의 나머지 칸(3~8)도 가슴 칸에 입는 물건(철 흉갑)과 최대보다 많이 든 묶음(다이아 칼 2개)으로 바꾼다.
			for (int column = 3; column < Inventory.getSelectionSize(); column++) {
				items.put(column, column % 2 == 0 ? new ItemStack(Items.IRON_CHESTPLATE) : new ItemStack(Items.DIAMOND_SWORD, 2));
			}

			elytraSwapItems(context, server, new ItemStack(Items.DIAMOND_CHESTPLATE), items);
			Map<Integer, String> before = serverSwapSlots(server);
			ElytraSwapModule.Result last = context.computeOnClient(minecraft -> ((ElytraSwapModule) Modules.ELYTRA_SWAP).lastResult());
			input.pressKey(CafeteriaClient.elytraSwapKey);
			context.waitTicks(5);
			checkElytraSwapIgnored(context, server, clicks, before, last, "핫바가 모두 가슴 칸에 입는 물건이나 최대보다 많이 든 묶음인데");
		}

		int dropped = itemEntitiesNearPlayer(server);
		check(dropped == droppedBefore, "핫바가 꽉 찼을 때 물건이 땅에 떨어졌습니다: 둘레의 물건 " + droppedBefore + " → " + dropped);
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겉날개 스왑 testElytraSwapFullHotbarWearable — 핫바가 꽉 차면 가슴 칸에 입는 물건이 든 칸은 거치지 않고, 거칠 칸이 없으면 누름을 버림");
		finishElytraSwap(context, server, start);
	}

	/**
	 * 핫바 빠른 변경과 같은 틱에 누르면 기다린다: 다이아 흉갑을 입고 겉날개가 인벤토리 31(줄 2, 열 4)에 있을 때, 핫바 빠른 변경 키를 누른 채 휠 위 1칸(줄 2)과
	 * 겉날개 스왑 키를 한 틱에 넣는다. 그 틱에 핫바 빠른 변경이 묶음(줄 2 ↔ 핫바)을 보내고, 겉날개 스왑은 그 묶음을 보낸 지 10틱이 될 때까지 누름을 미룬다
	 * (서버가 묶음을 되돌리면 예상 배치로 계산한 클릭이 다른 물건에 닿기 때문이다). 10틱째에 버리지 않고 한 번, 겉날개가 와 있는 핫바 4 를 SWAP 한 번으로 입는다.
	 * 그 뒤 확인을 마친 핫바 빠른 변경이 줄을 고치지 않았는지 보고 (겉날개 스왑이 묶음이 건드린 칸을 바꿨다), 휠 아래 1칸으로 제자리에 돌린다.
	 * 최근 묶음이 없으면 바로 바꿔 입는 것은 다른 겉날개 스왑 검사가 본다 (testElytraSwapDoublePress 는 누른 틱에 처리됨을 본다).
	 */
	private static void testElytraSwapWaitsForHotbarCycle(ClientGameTestContext context, TestInput input, TestServerContext server) {
		HotbarCycleStart hotbarStart = startHotbarCycle(context, server);
		ElytraSwapStart start = startElytraSwap(context, server);
		elytraSwapItems(context, server, new ItemStack(Items.DIAMOND_CHESTPLATE), Map.of(31, new ItemStack(Items.ELYTRA)));
		Map<Integer, String> before = serverSwapSlots(server);
		String chestplate = before.get(ELYTRA_SWAP_CHEST);
		String elytra = before.get(31);
		Map<Integer, String> waiting = Map.of(4, elytra, ELYTRA_SWAP_CHEST, chestplate);
		Map<Integer, String> expected = Map.of(4, chestplate, ELYTRA_SWAP_CHEST, elytra);
		context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(true));
		input.holdKey(CafeteriaClient.hotbarCycleKey);
		context.waitTick();

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			ElytraSwapModule.Result last = context.computeOnClient(minecraft -> ((ElytraSwapModule) Modules.ELYTRA_SWAP).lastResult());
			// pressKey 는 한 틱을 보내므로 키를 눌렀다 떼기만 하고, 휠과 함께 한 틱을 보낸다.
			input.scroll(1);
			input.holdKey(CafeteriaClient.elytraSwapKey);
			input.releaseKey(CafeteriaClient.elytraSwapKey);

			// 휠과 누름을 넣은 틱(0)부터 9틱째까지: 묶음은 보냈고 (줄 2, 겉날개는 핫바 4) 겉날개 스왑은 아직 하지 않았다.
			for (int tick = 0; tick < 10; tick++) {
				context.waitTick();
				int row = context.computeOnClient(minecraft -> Modules.HOTBAR_CYCLE.row());
				Map<Integer, String> shown = clientSwapSlots(context);
				ElytraSwapModule.Result result = context.computeOnClient(minecraft -> ((ElytraSwapModule) Modules.ELYTRA_SWAP).lastResult());
				check(row == 2 && shown.equals(waiting) && result == last, "핫바 빠른 변경 묶음을 보낸 지 " + tick + "틱째인데 겉날개 스왑이 기다리지 않았습니다: 줄 " + row
					+ ", 클라이언트 " + shown + " (기대 " + waiting + "), 결과 " + result + " (기대 " + last + ")");
			}

			// 10틱째: 미룬 누름을 처리한다.
			context.waitTick();
			Map<Integer, String> swapped = clientSwapSlots(context);
			ElytraSwapModule.Result result = context.computeOnClient(minecraft -> ((ElytraSwapModule) Modules.ELYTRA_SWAP).lastResult());
			check(swapped.equals(expected) && result == ElytraSwapModule.Result.ELYTRA,
				"핫바 빠른 변경 묶음을 보낸 지 10틱째에 미룬 겉날개 스왑을 하지 않았습니다: 클라이언트 " + swapped + " (기대 " + expected + "), 결과 " + result);

			// 클릭이 서버에 닿아 처리되는 데 몇 틱 걸린다. 그 뒤로 더 보낸 클릭이 없는지도 보려고 조금 더 기다린다.
			for (int tick = 0; tick < 40 && !serverSwapSlots(server).equals(expected); tick++) {
				context.waitTick();
			}

			context.waitTicks(3);
			List<String> sent = clicks.take();
			List<String> want = new ArrayList<>(swapClicks(2));
			want.add("0:6:4:SWAP");
			check(sent.equals(want), "핫바 빠른 변경과 미룬 겉날개 스왑이 서버로 보낸 클릭이 다릅니다: " + sent + " (기대 " + want + ")");
			Map<Integer, String> serverShown = serverSwapSlots(server);
			Map<Integer, String> clientShown = clientSwapSlots(context);
			check(serverShown.equals(expected) && clientShown.equals(expected),
				"미룬 겉날개 스왑 뒤 인벤토리가 다릅니다: 서버 " + serverShown + ", 클라이언트 " + clientShown + " (기대 " + expected + ")");

			// 겉날개 스왑이 묶음이 건드린 칸(핫바 4)을 바꿨으므로 어느 앞부분과도 맞지 않아, 확인을 마친 핫바 빠른 변경은 줄을 고치지 않는다.
			context.waitFor(minecraft -> !Modules.HOTBAR_CYCLE.checking(), 100);
			int[] rows = cycleRows(context);
			check(rows[0] == 2 && rows[1] == 2, "겉날개 스왑 뒤 핫바 빠른 변경이 줄을 고쳤습니다 (지금 줄, 가고 싶은 줄): " + Arrays.toString(rows));
			// 제자리로: 휠 아래 1칸 (줄 2 를 되돌린다. 흉갑은 31 로 간다). 정리하기 전에 그 묶음의 확인도 끝낸다.
			input.scroll(-1);
			context.waitTick();
			context.waitFor(minecraft -> !Modules.HOTBAR_CYCLE.checking(), 100);
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겉날개 스왑 testElytraSwapWaitsForHotbarCycle — 핫바 빠른 변경 묶음과 같은 틱에 누르면 10틱째까지 미뤘다가 한 번 바꿔 입음");
		finishElytraSwap(context, server, start);
		finishHotbarCycle(context, input, server, hotbarStart);
	}

	/** Inventory 기준 가슴 칸 번호: 핫바·인벤토리 36칸 다음의 갑옷 칸(발·다리·가슴·머리) 가운데 가슴 = 38. InventoryMenu 에서는 칸 6 이다. */
	private static final int ELYTRA_SWAP_CHEST = Inventory.INVENTORY_SIZE + EquipmentSlot.CHEST.getIndex();

	/** 겉날개 스왑 검사 전의 게임 모드와 고른 핫바 칸. 검사가 끝나면 되돌린다. */
	private record ElytraSwapStart(GameType mode, int selected) {
	}

	/**
	 * 겉날개 스왑 검사 준비: 화면을 닫고, 서바이벌로 바꾸고 (귀속 저주가 먹히는 실제 상황), 겉날개 스왑 키를 아무도 쓰지 않는 키에 묶는다.
	 * 모듈은 켜져 있어야 한다 (기본 켜짐). 앞 검사가 끈 채로 끝났으면 여기서 걸린다.
	 */
	private static ElytraSwapStart startElytraSwap(ClientGameTestContext context, TestServerContext server) {
		context.setScreen(() -> null);
		check(Modules.ELYTRA_SWAP.isEnabled(), "앞 검사가 겉날개 스왑을 끈 채로 끝났습니다");
		ElytraSwapStart start = context.computeOnClient(minecraft -> new ElytraSwapStart(minecraft.gameMode.getPlayerMode(), minecraft.player.getInventory().selected));

		if (start.mode() != GameType.SURVIVAL) {
			server.runCommand("gamemode survival @a");
		}

		// 클라이언트는 크리에이티브인지(귀속 저주를 무시하는지)를 플레이어 목록의 게임 모드로 본다. 게임 모드 알림과 따로 오므로 둘 다 기다린다.
		context.waitFor(minecraft -> minecraft.gameMode.getPlayerMode() == GameType.SURVIVAL && !minecraft.player.isCreative());
		int free = freeKey(context);
		context.runOnClient(minecraft -> {
			CafeteriaClient.elytraSwapKey.setKey(InputConstants.Type.KEYSYM.getOrCreate(free));
			KeyMapping.resetMapping();
		});
		return start;
	}

	/** 겉날개 스왑 검사 정리: 키를 기본(없음)으로, 고른 칸과 게임 모드를 검사 전으로 되돌리고, 인벤토리와 핫바 위 알림을 비운다. */
	private static void finishElytraSwap(ClientGameTestContext context, TestServerContext server, ElytraSwapStart start) {
		context.setScreen(() -> null);
		context.runOnClient(minecraft -> {
			CafeteriaClient.elytraSwapKey.setKey(CafeteriaClient.elytraSwapKey.getDefaultKey());
			KeyMapping.resetMapping();
			minecraft.player.getInventory().selected = start.selected();
			minecraft.gui.setOverlayMessage(Component.empty(), false);
		});
		server.runCommand("clear @a");

		if (start.mode() != GameType.SURVIVAL) {
			server.runCommand("gamemode " + start.mode().getName() + " @a");
		}

		context.waitFor(minecraft -> minecraft.player.getInventory().isEmpty() && minecraft.gameMode.getPlayerMode() == start.mode());
	}

	/**
	 * 서버에서 인벤토리를 비우고 가슴 칸에 chest 를, slots 의 칸(Inventory 기준: 핫바 0~8, 인벤토리 9~35)에 그 물건을 복사해 넣는다.
	 * 클라이언트 인벤토리가 서버와 같아질 때까지 기다린다.
	 */
	private static void elytraSwapItems(ClientGameTestContext context, TestServerContext server, ItemStack chest, Map<Integer, ItemStack> slots) {
		server.runOnServer(minecraftServer -> {
			Inventory inventory = minecraftServer.getPlayerList().getPlayers().get(0).getInventory();
			inventory.clearContent();
			inventory.setItem(ELYTRA_SWAP_CHEST, chest.copy());
			slots.forEach((slot, stack) -> inventory.setItem(slot, stack.copy()));
		});
		Map<Integer, String> placed = serverSwapSlots(server);
		context.waitFor(minecraft -> swapSlots(minecraft.player.getInventory()).equals(placed));
	}

	/** 귀속 저주를 건 물건. 마법 부여는 서버의 목록에서 가져온다 (서버 스레드에서 부른다). */
	private static ItemStack bindingCursed(MinecraftServer minecraftServer, Item item) {
		ItemStack stack = new ItemStack(item);
		stack.enchant(minecraftServer.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.BINDING_CURSE), 1);
		return stack;
	}

	/**
	 * 겉날개 스왑 키를 한 번 누른다 (누른 틱에 처리된다). 그 뒤
	 *  - 서버로 보낸 클릭이 expectedClicks ("메뉴:칸:버튼:종류") 그대로다.
	 *  - 서버와 클라이언트의 인벤토리는 누르기 전에서 가슴 칸과 slot 칸(Inventory 기준, -1 이면 아무것도 바뀌지 않음)의 물건만 서로 바뀌었다.
	 *  - 커서(들고 있는 물건)가 양쪽 모두 비어 있고, 물건 개수 합(가슴 칸 포함)이 누르기 전과 같다.
	 *  - 모듈이 알려 주는 결과(lastResult)가 result 이고, 실패 결과면 핫바 위 알림이 같은 이름의 안내, 성공이면 겉날개 스왑의 안내가 없다.
	 */
	private static void swapElytra(ClientGameTestContext context, TestInput input, TestServerContext server, ClickRecorder clicks, String when, int slot,
		ElytraSwapModule.Result result, String... expectedClicks) {
		Map<Integer, String> before = serverSwapSlots(server);
		Map<Integer, String> clientBefore = clientSwapSlots(context);
		check(before.equals(clientBefore), when + ": 누르기 전에 클라이언트와 서버의 인벤토리가 다릅니다: 클라이언트 " + clientBefore + ", 서버 " + before);
		Map<Integer, String> expected = new java.util.TreeMap<>(before);

		if (slot >= 0) {
			String chest = expected.remove(ELYTRA_SWAP_CHEST);
			String other = expected.remove(slot);

			if (other != null) {
				expected.put(ELYTRA_SWAP_CHEST, other);
			}

			if (chest != null) {
				expected.put(slot, chest);
			}
		}

		int count = server.computeOnServer(minecraftServer -> itemCount(minecraftServer.getPlayerList().getPlayers().get(0).getInventory()));
		context.runOnClient(minecraft -> minecraft.gui.setOverlayMessage(Component.empty(), false));
		input.pressKey(CafeteriaClient.elytraSwapKey);

		// 클릭이 서버에 닿아 처리되는 데 몇 틱 걸린다. 그 뒤로 더 보낸 클릭이 없는지도 보려고 조금 더 기다린다.
		for (int tick = 0; tick < 40 && !serverSwapSlots(server).equals(expected); tick++) {
			context.waitTick();
		}

		context.waitTicks(3);
		List<String> sent = clicks.take();
		check(sent.equals(List.of(expectedClicks)), when + ": 서버로 보낸 클릭이 다릅니다: " + sent + " (기대 " + List.of(expectedClicks) + ")");
		Map<Integer, String> serverShown = serverSwapSlots(server);
		Map<Integer, String> clientShown = clientSwapSlots(context);
		check(serverShown.equals(expected) && clientShown.equals(expected),
			when + ": 인벤토리가 다릅니다: 서버 " + serverShown + ", 클라이언트 " + clientShown + " (기대 " + expected + ")");
		boolean clientCarried = context.computeOnClient(minecraft -> minecraft.player.inventoryMenu.getCarried().isEmpty());
		boolean serverCarried = server.computeOnServer(minecraftServer -> minecraftServer.getPlayerList().getPlayers().get(0).inventoryMenu.getCarried().isEmpty());
		check(clientCarried && serverCarried, when + ": 커서에 물건이 남았습니다 (클라이언트 빔, 서버 빔): " + clientCarried + ", " + serverCarried);
		int after = server.computeOnServer(minecraftServer -> itemCount(minecraftServer.getPlayerList().getPlayers().get(0).getInventory()));
		check(after == count, when + ": 물건 개수 합(가슴 칸 포함)이 달라졌습니다: " + count + " → " + after);
		ElytraSwapModule.Result shownResult = context.computeOnClient(minecraft -> ((ElytraSwapModule) Modules.ELYTRA_SWAP).lastResult());
		check(shownResult == result, when + ": 결과가 다릅니다: " + shownResult + " (기대 " + result + ")");
		String notice = elytraSwapNotice(context);
		String wantNotice = switch (result) {
			case NO_ELYTRA -> "cafeteria.message.elytra_swap.no_elytra";
			case NO_CHESTPLATE -> "cafeteria.message.elytra_swap.no_chestplate";
			case BINDING -> "cafeteria.message.elytra_swap.binding";
			case ELYTRA, CHESTPLATE -> null;
		};
		check(java.util.Objects.equals(notice, wantNotice), when + ": 핫바 위 알림이 다릅니다: " + notice + " (기대 " + wantNotice + ")");
	}

	/** 겉날개 스왑이 아무것도 하지 않았다: 서버로 보낸 클릭이 없고, 서버·클라이언트 인벤토리가 before 그대로이며, 결과(lastResult)가 last 그대로이고 안내가 없다. */
	private static void checkElytraSwapIgnored(ClientGameTestContext context, TestServerContext server, ClickRecorder clicks, Map<Integer, String> before,
		ElytraSwapModule.Result last, String when) {
		List<String> sent = clicks.take();
		Map<Integer, String> serverShown = serverSwapSlots(server);
		Map<Integer, String> clientShown = clientSwapSlots(context);
		ElytraSwapModule.Result result = context.computeOnClient(minecraft -> ((ElytraSwapModule) Modules.ELYTRA_SWAP).lastResult());
		String notice = elytraSwapNotice(context);
		check(sent.isEmpty() && serverShown.equals(before) && clientShown.equals(before) && result == last && notice == null,
			when + " 겉날개 스왑이 동작했습니다: 클릭 " + sent + ", 서버 " + serverShown + ", 클라이언트 " + clientShown + " (처음 " + before + "), 결과 " + result
				+ " (기대 " + last + "), 안내 " + notice);
	}

	/**
	 * 핫바 위 알림이 겉날개 스왑의 안내이면 그 번역 키, 아니면 null. 알림 글자는 Gui 의 비공개 필드이고 배포 환경에서는 이름이 바뀌므로,
	 * Component 형식의 필드(알림, 제목, 부제목) 가운데 안내와 같은 것이 있는지 본다.
	 */
	private static String elytraSwapNotice(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> {
			for (String key : List.of("cafeteria.message.elytra_swap.no_elytra", "cafeteria.message.elytra_swap.no_chestplate", "cafeteria.message.elytra_swap.binding")) {
				for (Field field : Gui.class.getDeclaredFields()) {
					if (field.getType() == Component.class && !java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
						try {
							field.setAccessible(true);

							if (Component.translatable(key).equals(field.get(minecraft.gui))) {
								return key;
							}
						} catch (IllegalAccessException e) {
							throw new AssertionError("핫바 위 알림을 읽을 수 없습니다", e);
						}
					}
				}
			}

			return null;
		});
	}

	/** 인벤토리에서 물건이 있는 칸(Inventory 기준: 핫바 0~8, 인벤토리 9~35, 갑옷 36~39, 보조손 40) → 물건을 알아보는 글자(itemLabel). */
	private static Map<Integer, String> swapSlots(Inventory inventory) {
		Map<Integer, String> slots = new java.util.TreeMap<>();

		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			if (!inventory.getItem(slot).isEmpty()) {
				slots.put(slot, itemLabel(inventory.getItem(slot)));
			}
		}

		return slots;
	}

	private static Map<Integer, String> serverSwapSlots(TestServerContext server) {
		return server.computeOnServer(minecraftServer -> swapSlots(minecraftServer.getPlayerList().getPlayers().get(0).getInventory()));
	}

	private static Map<Integer, String> clientSwapSlots(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> swapSlots(minecraft.player.getInventory()));
	}

	/**
	 * 물건을 알아보는 글자: 아이템 id, 개수(1 이 아니면), 피해(있으면), 마법 부여 이름. 클라이언트와 서버의 물건을 견줄 때 쓴다
	 * (마법 부여는 클라이언트와 서버의 목록이 따로라서 ItemStack 끼리 바로 견줄 수 없다).
	 */
	private static String itemLabel(ItemStack stack) {
		StringBuilder text = new StringBuilder(stack.getItem().toString());

		if (stack.getCount() != 1) {
			text.append(" x").append(stack.getCount());
		}

		if (stack.getDamageValue() != 0) {
			text.append(" 피해 ").append(stack.getDamageValue());
		}

		for (var enchantment : stack.getEnchantments().keySet()) {
			text.append(" ").append(enchantment.getRegisteredName());
		}

		return text.toString();
	}

	/**
	 * 게임 중 서버 목록: Esc 메뉴에 [서버 목록] 버튼(글자는 S)이 있고 (자리는 testPauseButtons), 누르면 Esc 메뉴로 돌아오는 서버 목록이 열린다.
	 * 고른 서버로 바꿔 접속하는 믹스인이 붙었는지도 본다 (실제로 접속하면 테스트 월드에서 나가므로 접속은 하지 않는다).
	 */
	private static void testServerList(ClientGameTestContext context) {
		check(Modules.SERVER_LIST.isEnabled(), "게임 중 서버 목록은 기본으로 켜져 있어야 합니다");
		openPauseMenu(context);
		context.clickScreenButton("cafeteria.server_list.button.short");
		context.waitForScreen(net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen.class);
		context.takeScreenshot("pause-server-list-open");
		boolean mixed = java.util.Arrays.stream(net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen.class.getDeclaredMethods())
			.anyMatch(method -> method.getName().contains("cafeteria$switchServer"));
		check(mixed, "서버 목록에서 바꿔 접속하는 믹스인이 붙지 않았습니다");
		context.clickScreenButton("gui.back");
		context.waitForScreen(PauseScreen.class);
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.screen == null);
	}

	/** 좌표, 갑옷, 포션 HUD. */
	private static void testStatusHuds(ClientGameTestContext context, TestServerContext server) {
		context.runOnClient(minecraft -> Modules.COORDINATES.setEnabled(true));
		check(!context.computeOnClient(Modules.ARMOR::hasContent), "아무것도 입지 않았는데 갑옷 HUD 가 표시됩니다");
		check(!context.computeOnClient(Modules.POTIONS::hasContent), "효과가 없는데 포션 HUD 가 표시됩니다");

		server.runCommand("item replace entity @a armor.head with minecraft:diamond_helmet");
		server.runCommand("item replace entity @a armor.chest with minecraft:iron_chestplate[damage=200]");
		server.runCommand("item replace entity @a armor.feet with minecraft:golden_boots[damage=85]");
		server.runCommand("item replace entity @a weapon.mainhand with minecraft:diamond_sword");
		server.runCommand("item replace entity @a weapon.offhand with " + Inputs.item("minecraft:shield", 100));
		server.runCommand("effect give @a minecraft:speed 90 1");
		server.runCommand("effect give @a minecraft:strength 45 0");
		context.waitTicks(5);
		check(context.computeOnClient(Modules.ARMOR::hasContent), "갑옷을 입었는데 갑옷 HUD 가 비어 있습니다");
		check(context.computeOnClient(Modules.POTIONS::hasContent), "효과가 있는데 포션 HUD 가 비어 있습니다");
		// 줄: 투구 0, 흉갑 1, 부츠 2, 검 3, 방패 4. 손에 든 것 표시를 끄면 두 손의 줄이 함께 빠진다.
		int withHand = context.computeOnClient(Modules.ARMOR::height);
		check(withHand == 5 * 17 - 1, "갑옷 HUD 가 갑옷 셋과 두 손의 다섯 줄이 아닙니다: 높이 " + withHand);
		context.runOnClient(minecraft -> Modules.ARMOR.hands.set(false));
		int withoutHand = context.computeOnClient(Modules.ARMOR::height);
		check(withHand - withoutHand == 34, "손에 든 것의 줄 높이가 예상과 다릅니다: " + withHand + " → " + withoutHand);
		context.runOnClient(minecraft -> Modules.ARMOR.hands.set(true));
		checkArmorGauges(context, server);
		testPotionIcons(context, server);

		server.runCommand("effect clear @a");
		server.runCommand("item replace entity @a weapon.mainhand with minecraft:air");
		context.runOnClient(minecraft -> Modules.COORDINATES.setEnabled(false));
		context.waitTicks(5);

		// 속도·힘 효과에서 나온 입자는 내 주변 아무 데나 떠서 길면 40틱을 살기 때문에, 그대로 두면 뒤에서 화면을 재는 검사에 걸린다.
		// 클라이언트는 서버가 보내 준 "입자를 낼 효과" 목록이 빌 때까지 입자를 새로 만드므로, 먼저 효과를 지운 것이 여기까지 닿기를 기다린다.
		context.waitFor(minecraft -> {
			List<SynchedEntityData.DataValue<?>> changed = minecraft.player.getEntityData().getNonDefaultValues();
			return changed == null || changed.stream().noneMatch(value -> value.serializer() == EntityDataSerializers.PARTICLES);
		});
		// 이미 떠 있는 입자는 같은 월드를 다시 넣어서 없앤다. 입자 엔진은 이때 입자 목록만 비운다.
		int particles = context.computeOnClient(minecraft -> {
			int count = Integer.parseInt(minecraft.particleEngine.countParticles());
			minecraft.particleEngine.setLevel(minecraft.level);
			return count;
		});
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 효과를 지운 뒤에도 떠 있던 입자 {}개를 없앴습니다", particles);
	}

	/**
	 * 포션 효과 HUD: 효과 아이콘이 이름·시간 옆에 그려지고, 아이콘을 끄면 글자만 남는다.
	 * "기본 아이콘 숨김"을 켜면 화면 오른쪽 위의 바닐라 효과 아이콘이 사라진다.
	 * 속도 II·힘 효과가 걸려 있는 상태에서 부른다. 배경색이 비교에 섞이지 않도록 실명 효과로 화면을 검게 만든 뒤에 잰다.
	 */
	private static void testPotionIcons(ClientGameTestContext context, TestServerContext server) {
		check(Modules.POTIONS.icons.get(), "효과 아이콘은 기본으로 켜져 있어야 합니다");
		// 속도·힘 효과에서 나오는 입자는 내 주변 아무 데나 떠다녀서, 카메라 앞에 뜨면 아래에서 재는 자리를 덮는다.
		// 입자 설정을 "최소"로 두면 새로 생기지 않는다. 이미 떠 있던 것(수명 최대 40틱)은 아래에서 기다리는 동안 사라진다.
		ParticleStatus particles = context.computeOnClient(minecraft -> {
			ParticleStatus before = minecraft.options.particles().get();
			minecraft.options.particles().set(ParticleStatus.MINIMAL);
			return before;
		});
		server.runCommand("effect give @a minecraft:blindness 120 0 true");
		context.waitTicks(50);
		// 발전 과제 알림이 오른쪽 위를 가리지 않게 치우고, 다른 HUD 도 잠시 끈다.
		List<HudElement> others = context.computeOnClient(minecraft -> Modules.HUD.stream().filter(element -> element.isEnabled() && element != Modules.POTIONS).toList());
		int[] area = context.computeOnClient(minecraft -> {
			minecraft.getToastManager().clear();
			others.forEach(element -> element.setEnabled(false));
			int width = minecraft.getWindow().getGuiScaledWidth();
			int height = minecraft.getWindow().getGuiScaledHeight();
			// 미니맵 모드가 있어도 겹치지 않는 화면 위쪽 가운데 근처에 둔다.
			Modules.POTIONS.setPosition(minecraft, 150, 20, width, height);
			int scale = (int) minecraft.getWindow().getGuiScale();
			return new int[] {Modules.POTIONS.x(minecraft, width) * scale, Modules.POTIONS.y(minecraft, height) * scale, scale};
		});
		int scale = area[2];
		int withIconsHeight = context.computeOnClient(Modules.POTIONS::height);
		check(withIconsHeight == 3 * 20 + 6 - 2, "아이콘을 켠 포션 HUD 의 높이가 예상과 다릅니다: " + withIconsHeight);
		context.waitTicks(3);
		BufferedImage withIcons = readImage(context.takeScreenshot("potion-icons"));

		context.runOnClient(minecraft -> Modules.POTIONS.icons.set(false));
		check(context.computeOnClient(Modules.POTIONS::height) == 3 * 10 + 6 - 1, "아이콘을 끈 포션 HUD 의 높이가 예상과 다릅니다");
		context.waitTicks(3);
		BufferedImage withoutIcons = readImage(context.takeScreenshot("potion-text-only"));

		// 아이콘 자리(HUD 왼쪽의 18픽셀 폭, 세 줄)에 색이 있는 그림이 그려졌는지 본다. 글자와 배경은 무채색이다.
		int iconsOn = colorfulPixels(withIcons, area[0] + 3 * scale, area[1] + 3 * scale, 18 * scale, 58 * scale);
		int iconsOff = colorfulPixels(withoutIcons, area[0] + 3 * scale, area[1] + 3 * scale, 18 * scale, 58 * scale);
		// 바닐라 효과 아이콘(오른쪽 위)은 기본으로 그대로 둔다.
		int vanillaShown = brightPixels(withoutIcons, withoutIcons.getWidth() - 80 * scale, 0, 80 * scale, 52 * scale);

		context.runOnClient(minecraft -> {
			Modules.POTIONS.icons.reset();
			Modules.POTIONS.hideVanilla.set(true);
		});
		context.waitTicks(3);
		BufferedImage hidden = readImage(context.takeScreenshot("potion-vanilla-hidden"));
		int vanillaHidden = brightPixels(hidden, hidden.getWidth() - 80 * scale, 0, 80 * scale, 52 * scale);

		context.runOnClient(minecraft -> {
			Modules.POTIONS.hideVanilla.reset();
			Modules.POTIONS.resetPosition();
			others.forEach(element -> element.setEnabled(true));
			minecraft.options.particles().set(particles);
		});
		server.runCommand("effect clear @a minecraft:blindness");
		context.waitTicks(40);

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 포션 아이콘 자리의 색 있는 픽셀 — 아이콘 켬 {}, 끔 {} / 오른쪽 위 바닐라 아이콘의 밝은 픽셀 — 기본 {}, 숨김 {}",
			iconsOn, iconsOff, vanillaShown, vanillaHidden);
		check(iconsOn > 150, "효과 아이콘이 그려지지 않았습니다: " + iconsOn + "픽셀");
		check(iconsOff < iconsOn / 5, "아이콘을 껐는데도 아이콘 자리에 그림이 있습니다: " + iconsOff + "픽셀");
		check(vanillaShown > 500, "바닐라 효과 아이콘이 보이지 않아 비교할 수 없습니다: " + vanillaShown);
		check(vanillaHidden < vanillaShown / 10, "기본 아이콘 숨김을 켰는데 바닐라 아이콘이 남아 있습니다: " + vanillaHidden);
	}

	/**
	 * 타이틀: 기본 상태(옮기지 않음, 100%)에서는 바닐라와 똑같이 그려지고, 옮기거나 크기를 바꾸면 그 자리·크기로 그려진다.
	 * 타이틀이 떠 있지 않을 때 편집 화면에는 예시가 보인다.
	 */
	private static void testTitlePlacement(ClientGameTestContext context, TestServerContext server) {
		check(Modules.TITLE.isEnabled(), "타이틀 요소는 기본으로 켜져 있어야 합니다");
		check(!Modules.TITLE.isMoved() && exactly(Modules.TITLE.scale.get(), 1.0), "타이틀 요소가 기본 상태가 아닙니다");
		int width = context.computeOnClient(minecraft -> minecraft.getWindow().getGuiScaledWidth());
		int height = context.computeOnClient(minecraft -> minecraft.getWindow().getGuiScaledHeight());
		// 앞의 갑옷 HUD 검사에서 입힌 다이아몬드 투구에는 표시 색(aqua) 범위에 드는 픽셀이 있고, 갑옷 HUD 가 그 아이템을 화면에 그린다.
		// 여기부터는 표시 색 픽셀을 재므로 갑옷을 벗긴다.
		server.runCommand("item replace entity @a armor.head with minecraft:air");
		server.runCommand("item replace entity @a armor.chest with minecraft:air");
		server.runCommand("item replace entity @a armor.feet with minecraft:air");
		context.waitTicks(5);
		check(!context.computeOnClient(Modules.ARMOR::hasContent), "갑옷을 벗겼는데 갑옷 HUD 가 남아 있습니다");
		double[] none = markerBounds(context, "title-none");
		check(none[0] == 0, "배경에 표시 색과 같은 픽셀이 있어서 잴 수 없습니다: " + describe(none));

		server.runCommand("title @a times 0 6000 0");
		server.runCommand("title @a title {\"text\":\"██\",\"color\":\"aqua\"}");
		context.waitTicks(10);

		// 1) 기본 상태는 요소를 끈 것(바닐라 그대로)과 픽셀까지 같다.
		context.runOnClient(minecraft -> Modules.TITLE.setEnabled(false));
		context.waitTicks(3);
		double[] vanilla = markerBounds(context, "title-vanilla");
		check(vanilla[0] > 200, "타이틀이 화면에 보이지 않습니다: " + describe(vanilla));
		context.runOnClient(minecraft -> Modules.TITLE.setEnabled(true));
		context.waitTicks(3);
		double[] normal = markerBounds(context, "title-default");
		check(java.util.Arrays.equals(normal, vanilla), "기본 상태의 타이틀이 바닐라와 다르게 그려졌습니다: " + describe(vanilla) + " → " + describe(normal));
		check(Math.abs((normal[1] + normal[3]) / 2 - width / 2.0) <= 5, "타이틀이 화면 가운데에 있지 않습니다: " + describe(normal));
		check(context.computeOnClient(Modules.TITLE::isLive), "화면에 뜬 타이틀을 요소가 알지 못합니다");
		int[] normalBox = elementBox(context, Modules.TITLE);
		check(inside(normal, normalBox), "타이틀이 요소 상자 밖에 그려졌습니다: " + describe(normal) + " / 상자 " + java.util.Arrays.toString(normalBox));

		// 2) 옮기지 않고 크기만 키우면 화면 가운데 정렬이 유지된다.
		context.runOnClient(minecraft -> Modules.TITLE.rescale(minecraft, 1.5, width, height));
		context.waitTicks(3);
		double[] grown = markerBounds(context, "title-grown");
		check(!Modules.TITLE.isMoved(), "크기만 바꿨는데 옮긴 것으로 처리됐습니다");
		check(Math.abs((grown[3] - grown[1]) - (normal[3] - normal[1]) * 1.5) <= 3, "타이틀이 1.5배가 되지 않았습니다: " + describe(normal) + " → " + describe(grown));
		check(Math.abs((grown[1] + grown[3]) / 2 - width / 2.0) <= 6, "크기를 키운 타이틀이 가운데에서 벗어났습니다: " + describe(grown));
		check(inside(grown, elementBox(context, Modules.TITLE)), "키운 타이틀이 요소 상자 밖에 그려졌습니다: " + describe(grown));

		// 3) 왼쪽 위로 옮기고 절반 크기로 줄이면 그 자리에 그 크기로 그려진다.
		context.runOnClient(minecraft -> {
			Modules.TITLE.scale.set(0.5);
			Modules.TITLE.setPosition(minecraft, 10, 10, width, height);
		});
		context.waitTicks(3);
		double[] placed = markerBounds(context, "title-moved-half");
		int[] placedBox = elementBox(context, Modules.TITLE);
		check(Modules.TITLE.isMoved(), "옮겼는데 옮긴 것으로 기록되지 않았습니다");
		check(placedBox[0] == 10 && placedBox[1] == 10, "타이틀 요소가 옮긴 자리에 있지 않습니다: " + java.util.Arrays.toString(placedBox));
		check(inside(placed, placedBox), "옮긴 타이틀이 요소 상자 밖에 그려졌습니다: " + describe(placed) + " / 상자 " + java.util.Arrays.toString(placedBox));
		check(placed[1] - 10 <= 4, "옮긴 타이틀이 상자의 왼쪽에 붙어 있지 않습니다: " + describe(placed));
		check(Math.abs((placed[3] - placed[1]) - (normal[3] - normal[1]) / 2) <= 2, "타이틀이 절반 크기가 아닙니다: " + describe(normal) + " → " + describe(placed));

		// 4) 창이 작아져도(다른 화면 크기) 옮긴 타이틀은 화면 안에 있다.
		int[] small = context.computeOnClient(minecraft -> new int[] {Modules.TITLE.x(minecraft, 200), Modules.TITLE.y(minecraft, 120), Modules.TITLE.width(minecraft), Modules.TITLE.height(minecraft)});
		check(small[0] >= 0 && small[1] >= 0 && small[0] <= Math.max(0, 200 - small[2]) && small[1] <= Math.max(0, 120 - small[3]),
			"작은 화면에서 타이틀이 화면 밖으로 나갑니다: " + java.util.Arrays.toString(small));

		// 5) 위치 초기화와 100%로 되돌리면 다시 바닐라와 같다.
		context.runOnClient(minecraft -> {
			Modules.TITLE.resetPosition();
			Modules.TITLE.scale.reset();
		});
		context.waitTicks(3);
		double[] restored = markerBounds(context, "title-restored");
		check(!Modules.TITLE.isMoved(), "위치를 초기화했는데 옮긴 상태가 남았습니다");
		check(java.util.Arrays.equals(restored, vanilla), "되돌린 타이틀이 바닐라와 다릅니다: " + describe(vanilla) + " → " + describe(restored));

		// 5-0) 접근성 설정의 "글자 배경"을 "모든 곳"으로 두면 바닐라가 타이틀 뒤에 어두운 배경을 깐다. 요소 상자는 그 배경까지 감싼다.
		//      배경은 글자(4배) 둘레로 2씩, 화면에서는 8픽셀씩 넓다.
		//      밝기를 재야 하므로 낮으로 맞춘다 (밤이면 배경이 어두워서 차이가 보이지 않는다).
		server.runCommand("time set noon");
		context.waitTicks(5);
		BufferedImage plainTitle = readImage(context.takeScreenshot("title-no-backdrop"));
		int[] plainBox = elementBox(context, Modules.TITLE);
		context.runOnClient(minecraft -> minecraft.options.backgroundForChatOnly().set(false));
		context.waitTicks(3);
		BufferedImage backedTitle = readImage(context.takeScreenshot("title-backdrop"));
		int[] backedBox = elementBox(context, Modules.TITLE);
		context.runOnClient(minecraft -> minecraft.options.backgroundForChatOnly().set(true));
		context.waitTicks(3);
		check(backedBox[0] == plainBox[0] - 8 && backedBox[1] == plainBox[1] - 8 && backedBox[2] == plainBox[2] + 16 && backedBox[3] == plainBox[3] + 16,
			"글자 배경을 켰을 때 타이틀 상자가 배경만큼 넓어지지 않았습니다: " + java.util.Arrays.toString(plainBox) + " → " + java.util.Arrays.toString(backedBox));
		// 상자의 네 변에서, 변 바로 안쪽(배경만 있는 곳)은 어두워지고 변 바로 바깥은 그대로여야 한다. 십자선을 피해서 가운데보다 20픽셀 왼쪽을 잰다.
		double middleY = backedBox[1] + backedBox[3] / 2.0;
		double sampleX = width / 2.0 - 20;
		double[][] edges = {
			{backedBox[0] + 3, middleY, backedBox[0] - 4, middleY},
			{backedBox[0] + backedBox[2] - 3, middleY, backedBox[0] + backedBox[2] + 4, middleY},
			{sampleX, backedBox[1] + 3, sampleX, backedBox[1] - 4},
			{sampleX, backedBox[1] + backedBox[3] - 3, sampleX, backedBox[1] + backedBox[3] + 4},
		};

		for (double[] edge : edges) {
			double insideBefore = brightnessAt(context, plainTitle, edge[0], edge[1]);
			double insideAfter = brightnessAt(context, backedTitle, edge[0], edge[1]);
			double outsideBefore = brightnessAt(context, plainTitle, edge[2], edge[3]);
			double outsideAfter = brightnessAt(context, backedTitle, edge[2], edge[3]);
			check(insideBefore >= 30, "타이틀 뒤의 화면이 너무 어두워서 글자 배경을 잴 수 없습니다: " + java.util.Arrays.toString(edge) + " 밝기 " + round(insideBefore));
			check(insideAfter <= insideBefore - 12, "타이틀 상자 안쪽인데 글자 배경이 그려지지 않았습니다: " + java.util.Arrays.toString(edge) + " 밝기 " + round(insideBefore) + " → " + round(insideAfter));
			check(Math.abs(outsideAfter - outsideBefore) <= 8, "타이틀 상자 바깥인데 글자 배경이 그려졌습니다: " + java.util.Arrays.toString(edge) + " 밝기 " + round(outsideBefore) + " → " + round(outsideAfter));
		}

		// 5-1) 원래 크기로는 화면보다 넓은 타이틀도, 옮기지 않고 화면에 들어가게 줄이면 가운데에 놓인다 (왼쪽에 붙지 않는다).
		// 타이틀의 양쪽 끝까지 재야 하므로 다른 HUD 는 잠시 끈다. HUD 는 타이틀보다 위에 그려지고,
		// 미니맵 모드가 있으면 HUD 기본 위치가 타이틀과 같은 높이로 내려와서 타이틀의 왼쪽 끝을 가린다.
		List<HudElement> overTitle = context.computeOnClient(minecraft -> Modules.HUD.stream().filter(element -> element.isEnabled() && element != Modules.TITLE).toList());
		context.runOnClient(minecraft -> overTitle.forEach(element -> element.setEnabled(false)));
		server.runCommand("title @a title {\"text\":\"███████████████\",\"color\":\"aqua\"}");
		context.waitTicks(10);
		int[] wideBox = elementBox(context, Modules.TITLE);
		check(wideBox[2] > width, "이 검사는 타이틀이 화면보다 넓어야 합니다: " + java.util.Arrays.toString(wideBox) + " / 화면 " + width);
		// 손대지 않은 상태(옮기지 않음, 100%)의 요소 상자는 바닐라가 그리는 자리 그대로다: 화면보다 넓으면 가운데에서 양쪽으로 넘친다.
		// (편집 화면의 테두리가 실제 그림과 달리 왼쪽 끝에 붙어 보이면 안 된다.)
		int wideTitleWidth = context.computeOnClient(minecraft -> minecraft.font.width("███████████████"));
		double[] wide = markerBounds(context, "title-wide");
		check(wideBox[0] < 0 && wideBox[0] == width / 2 + 4 * (-wideTitleWidth / 2),
			"화면보다 넓은 타이틀의 요소 상자가 바닐라가 그리는 자리와 다릅니다: " + java.util.Arrays.toString(wideBox) + " / 화면 " + width + ", 글자 너비 " + wideTitleWidth);
		check(wide[1] <= 8 && wide[3] >= width - 8, "화면보다 넓은 타이틀이 화면 양쪽 끝까지 그려지지 않았습니다: " + describe(wide));
		context.runOnClient(minecraft -> Modules.TITLE.rescale(minecraft, 0.7, width, height));
		context.waitTicks(3);
		double[] shrunk = markerBounds(context, "title-wide-shrunk");
		int[] shrunkBox = elementBox(context, Modules.TITLE);
		check(!Modules.TITLE.isMoved() && shrunkBox[2] <= width, "이 검사는 줄인 타이틀이 화면에 들어가야 합니다: " + java.util.Arrays.toString(shrunkBox) + " / 화면 " + width);
		check(Math.abs(shrunkBox[0] * 2 + shrunkBox[2] - width) <= 2, "화면보다 넓던 타이틀을 줄였는데 요소가 가운데에 놓이지 않았습니다: " + java.util.Arrays.toString(shrunkBox) + " / 화면 " + width);
		check(inside(shrunk, shrunkBox) && Math.abs((shrunk[1] + shrunk[3]) / 2 - width / 2.0) <= 4, "줄인 타이틀이 가운데에 그려지지 않았습니다: " + describe(shrunk) + " / 상자 " + java.util.Arrays.toString(shrunkBox));
		context.runOnClient(minecraft -> {
			Modules.TITLE.scale.reset();
			overTitle.forEach(element -> element.setEnabled(true));
		});
		context.waitTicks(3);

		// 6) 타이틀이 없을 때: 편집 화면에서만 예시가 보인다.
		server.runCommand("title @a clear");
		server.runCommand("title @a reset");
		context.waitTicks(5);
		check(markerBounds(context, "title-cleared")[0] == 0, "타이틀을 지웠는데 화면에 남아 있습니다");
		context.setScreen(() -> new HudEditScreen(null));
		context.waitTicks(3);
		check(!context.computeOnClient(Modules.TITLE::isLive), "타이틀이 없는데 떠 있다고 판단했습니다");
		int[] sampleBox = elementBox(context, Modules.TITLE);
		check(sampleBox[2] > 20 && sampleBox[3] >= 36, "편집 화면의 타이틀 예시 크기가 이상합니다: " + java.util.Arrays.toString(sampleBox));
		BufferedImage editing = readImage(context.takeScreenshot("hud-edit-title-sample"));
		context.clickScreenButton("gui.done");
		context.waitFor(minecraft -> minecraft.screen == null);
		context.waitTicks(3);
		BufferedImage plain = readImage(context.takeScreenshot("title-no-sample"));
		int sampleWhite = whitePixels(context, editing, sampleBox);
		int plainWhite = whitePixels(context, plain, sampleBox);
		check(sampleWhite > plainWhite + 200, "편집 화면에 타이틀 예시가 보이지 않습니다: " + plainWhite + " → " + sampleWhite + "픽셀");
	}

	/**
	 * 채팅 배율: 글자·줄 간격·폭·높이가 같은 비율로 바뀌고(한 줄에 들어가는 글자 수는 그대로), 왼쪽 아래는 제자리에 있다.
	 * 편집 화면에서 채팅은 옮길 수 없고 혼자서만 선택된다.
	 */
	private static void testChatScale(ClientGameTestContext context, TestInput input) {
		check(Modules.CHAT.isEnabled() && exactly(Modules.CHAT.scale.get(), 1.0), "채팅 요소는 기본으로 켜져 있고 100%여야 합니다");
		int width = context.computeOnClient(minecraft -> minecraft.getWindow().getGuiScaledWidth());
		int height = context.computeOnClient(minecraft -> minecraft.getWindow().getGuiScaledHeight());
		int chatBottom = height - 40;
		context.runOnClient(minecraft -> {
			minecraft.gui.getChat().clearMessages(false);

			for (HudElement element : Modules.HUD) {
				element.setEnabled(element == Modules.CHAT);
			}
		});
		context.waitTicks(3);
		check(markerBounds(context, "chat-none")[0] == 0, "배경에 표시 색과 같은 픽셀이 있어서 잴 수 없습니다");

		// 1) 기본 상태(100%)는 요소를 끈 것(바닐라 그대로)과 같다.
		context.runOnClient(minecraft -> Modules.CHAT.setEnabled(false));
		showChatMarker(context, 10);
		double[] vanilla = markerBounds(context, "chat-vanilla");
		check(vanilla[0] > 100, "채팅 글자가 화면에 보이지 않습니다: " + describe(vanilla));
		context.runOnClient(minecraft -> Modules.CHAT.setEnabled(true));
		showChatMarker(context, 10);
		double[] normal = markerBounds(context, "chat-default");
		check(java.util.Arrays.equals(normal, vanilla), "기본 상태의 채팅이 바닐라와 다르게 그려졌습니다: " + describe(vanilla) + " → " + describe(normal));
		check(inside(normal, elementBox(context, Modules.CHAT)), "채팅 글자가 채팅 요소 상자 밖에 있습니다: " + describe(normal) + " / 상자 " + java.util.Arrays.toString(elementBox(context, Modules.CHAT)));

		// 2) 200%: 글자의 너비·높이가 두 배가 되고, 채팅창의 왼쪽 아래(0, 화면 높이 - 40)를 기준으로 커진다.
		context.runOnClient(minecraft -> Modules.CHAT.scale.set(2.0));
		context.waitTicks(3);
		showChatMarker(context, 10);
		double[] doubled = markerBounds(context, "chat-double");
		check(Math.abs((doubled[3] - doubled[1]) - (normal[3] - normal[1]) * 2) <= 2 && Math.abs((doubled[4] - doubled[2]) - (normal[4] - normal[2]) * 2) <= 2,
			"채팅 글자가 두 배가 되지 않았습니다: " + describe(normal) + " → " + describe(doubled));
		check(Math.abs(doubled[1] - normal[1] * 2) <= 2 && Math.abs((chatBottom - doubled[4]) - (chatBottom - normal[4]) * 2) <= 2,
			"채팅이 왼쪽 아래를 기준으로 커지지 않았습니다: " + describe(normal) + " → " + describe(doubled));
		check(inside(doubled, elementBox(context, Modules.CHAT)), "키운 채팅 글자가 채팅 요소 상자 밖에 있습니다: " + describe(doubled));

		// 3) 채팅을 열었을 때 글자 위에서 클릭이 맞는 자리에 걸린다 (화면 좌표를 채팅 좌표로 바꾸는 쪽도 같은 배율을 쓴다).
		context.setScreen(() -> new ChatScreen(""));
		context.waitTicks(3);
		double[] focused = markerBounds(context, "chat-double-open");
		check(focused[0] > 100, "채팅을 열었는데 글자가 보이지 않습니다");
		String clicked = chatClickValueAt(context, (focused[1] + focused[3]) / 2, (focused[2] + focused[4]) / 2);
		check("/cafeteria-test".equals(clicked), "키운 채팅에서 글자 위의 클릭이 걸리지 않습니다: " + clicked);
		check(chatClickValueAt(context, (focused[1] + focused[3]) / 2, focused[2] - 30) == null, "글자가 없는 곳에서 클릭이 걸렸습니다");
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.screen == null);

		// 4) 한 줄에 들어가는 글자 수는 그대로다: 여러 줄로 나뉘는 긴 메시지가 125%에서도 같은 줄 수로, 1.25배 크기로 보인다.
		context.runOnClient(minecraft -> Modules.CHAT.scale.set(1.0));
		context.waitTicks(3);
		showChatMarker(context, 110);
		double[] wrapped = markerBounds(context, "chat-wrapped");
		check(wrapped[4] - wrapped[2] > (normal[4] - normal[2]) * 2, "긴 메시지가 여러 줄로 나뉘지 않아서 비교할 수 없습니다: " + describe(wrapped));
		context.runOnClient(minecraft -> Modules.CHAT.scale.set(1.25));
		context.waitTicks(3);
		showChatMarker(context, 110);
		double[] wrappedLarger = markerBounds(context, "chat-wrapped-125");
		check(Math.abs((wrappedLarger[4] - wrappedLarger[2]) - (wrapped[4] - wrapped[2]) * 1.25) <= 3 && Math.abs((wrappedLarger[3] - wrappedLarger[1]) - (wrapped[3] - wrapped[1]) * 1.25) <= 3,
			"배율을 바꾸니 줄바꿈이 달라졌습니다: " + describe(wrapped) + " → " + describe(wrappedLarger));

		// 4-1) 줄바꿈 폭은 배율과 상관없이 100%일 때와 정확히 같다: 그 폭에 꼭 맞는 메시지는 어떤 배율에서도 한 줄이고, 1픽셀 넘는 메시지는 두 줄이다.
		//      (배율을 곱한 폭은 정수로 내림되므로 그 값을 다시 나누면 1~2픽셀 좁아진다. 그러면 꼭 맞는 메시지가 두 줄로 나뉜다.)
		boolean chatTime = Modules.CHAT_TIME.isEnabled();
		context.runOnClient(minecraft -> Modules.CHAT_TIME.setEnabled(false));
		int wrapWidth = context.computeOnClient(minecraft -> Mth.floor(ChatComponent.getWidth(minecraft.options.chatWidth().get()) / minecraft.options.chatScale().get()));
		String fits = textOfWidth(context, wrapWidth);
		String overflows = textOfWidth(context, wrapWidth + 1);

		for (double factor : new double[] {1.0, 0.53, 0.77, 1.37, 1.99}) {
			context.runOnClient(minecraft -> Modules.CHAT.scale.set(factor));
			context.waitTicks(3);
			int fitLines = chatLines(context, fits);
			int overflowLines = chatLines(context, overflows);
			check(fitLines == 1 && overflowLines == 2,
				"배율 " + factor + " 에서 줄바꿈 폭이 100%일 때(" + wrapWidth + ")와 다릅니다: 꼭 맞는 메시지 " + fitLines + "줄, 1픽셀 넘는 메시지 " + overflowLines + "줄");
		}

		context.runOnClient(minecraft -> {
			Modules.CHAT_TIME.setEnabled(chatTime);
			minecraft.gui.getChat().clearMessages(false);
		});

		// 5) 요소를 끄면 배율이 남아 있어도 바닐라 그대로다.
		context.runOnClient(minecraft -> {
			Modules.CHAT.scale.set(2.0);
			Modules.CHAT.setEnabled(false);
		});
		context.waitTicks(3);
		showChatMarker(context, 10);
		double[] disabled = markerBounds(context, "chat-disabled");
		check(java.util.Arrays.equals(disabled, vanilla), "채팅 요소를 껐는데 바닐라와 다릅니다: " + describe(vanilla) + " → " + describe(disabled));

		// 6) 편집 화면: 채팅은 혼자서만 선택되고 옮길 수 없다.
		context.runOnClient(minecraft -> {
			Modules.CHAT.scale.reset();
			minecraft.gui.getChat().clearMessages(false);

			for (HudElement element : Modules.HUD) {
				element.setEnabled(element == Modules.CHAT || element == Modules.FPS || element == Modules.CPS);
			}

			// 채팅 검색칸도 켜져 있으면 배치 화면에 나와서 Ctrl+A 와 박스 선택에 들어간다. 이 검사 동안 끈다.
			Modules.CHAT_SEARCH.setEnabled(false);
		});
		context.setScreen(() -> new HudEditScreen(null));
		context.runOnClient(minecraft -> {
			Modules.FPS.setPosition(minecraft, width - 70, 20, width, height);
			Modules.CPS.setPosition(minecraft, width - 70, 50, width, height);
		});
		context.waitTicks(3);
		int[] chatBox = elementBox(context, Modules.CHAT);
		check(chatBox[0] == 0 && chatBox[1] + chatBox[3] == chatBottom && chatBox[2] > 100 && chatBox[3] > 30, "채팅 요소 상자가 채팅창 자리가 아닙니다: " + java.util.Arrays.toString(chatBox));
		check(chatBox[0] + chatBox[2] < width - 75, "이 검사는 채팅창이 FPS·CPS 를 놓은 자리와 겹치지 않아야 합니다: " + java.util.Arrays.toString(chatBox));
		double insideX = chatBox[2] / 2.0;
		double insideY = chatBox[1] + chatBox[3] / 2.0;

		input.holdControl();
		input.pressKey(GLFW.GLFW_KEY_A);
		input.releaseControl();
		check(selection(context).equals(Set.of(Modules.FPS, Modules.CPS)), "Ctrl+A 에 채팅이 들어갔거나 다른 요소가 빠졌습니다: " + names(selection(context)));

		context.runOnClient(minecraft -> {
			minecraft.screen.mouseClicked(width - 2, 2, 0);
			minecraft.screen.mouseDragged(1, chatBottom - 2, 0, 0, 0);
			minecraft.screen.mouseReleased(1, chatBottom - 2, 0);
		});
		check(selection(context).equals(Set.of(Modules.FPS, Modules.CPS)), "화면 전체를 박스로 골랐는데 선택이 다릅니다: " + names(selection(context)));

		context.runOnClient(minecraft -> {
			minecraft.screen.mouseClicked(insideX, insideY, 0);
			minecraft.screen.mouseReleased(insideX, insideY, 0);
		});
		check(selection(context).equals(Set.of(Modules.CHAT)), "채팅창 안을 눌렀는데 채팅만 선택되지 않았습니다: " + names(selection(context)));
		context.takeScreenshot("hud-edit-chat-selected");

		// 채팅을 고른 채로 방향키를 누르거나 채팅창 안에서 끌어도 아무것도 움직이지 않는다.
		// FPS 상자의 폭은 글자의 자릿수를 따라 바뀌고 그려지는 x 도 따라 움직이므로 (testHudEditor 2), 아래에서 FPS·CPS 자리를 비교할 때까지 틱을 보내지 않는다
		// (pressKey 는 떼고 나서 한 틱을 보내므로 holdKey·releaseKey 로 누른다).
		int[] fpsBefore = position(context, Modules.FPS);
		int[] cpsBefore = position(context, Modules.CPS);
		input.holdKey(GLFW.GLFW_KEY_RIGHT);
		input.releaseKey(GLFW.GLFW_KEY_RIGHT);
		check(selection(context).equals(Set.of(Modules.CHAT)), "방향키를 눌렀더니 채팅 선택이 풀렸습니다");
		context.runOnClient(minecraft -> {
			minecraft.screen.mouseClicked(insideX, insideY, 0);
			minecraft.screen.mouseDragged(insideX + 40, insideY - 20, 0, 0, 0);
			minecraft.screen.mouseReleased(insideX + 40, insideY - 20, 0);
		});
		check(java.util.Arrays.equals(elementBox(context, Modules.CHAT), chatBox), "채팅창이 움직였습니다: " + java.util.Arrays.toString(elementBox(context, Modules.CHAT)));
		check(java.util.Arrays.equals(position(context, Modules.FPS), fpsBefore) && java.util.Arrays.equals(position(context, Modules.CPS), cpsBefore), "채팅을 끌었는데 다른 요소가 움직였습니다");
		check(!selection(context).contains(Modules.CHAT), "채팅창 안에서 끌어 박스 선택을 했는데 채팅이 선택에 남았습니다: " + names(selection(context)));

		// Ctrl+클릭으로는 채팅이 선택에 섞이지 않는다.
		// FPS 는 지금 자리를 누른다: 놓은 뒤로 틱이 지나서 그사이 FPS 의 자릿수가 바뀌었으면 (width - 70, 20) 에서 몇 픽셀 움직였을 수 있다 (testHudEditor 2).
		int[] fpsAt = position(context, Modules.FPS);
		context.runOnClient(minecraft -> {
			minecraft.screen.mouseClicked(fpsAt[0] + 3, fpsAt[1] + 3, 0);
			minecraft.screen.mouseReleased(fpsAt[0] + 3, fpsAt[1] + 3, 0);
		});
		check(selection(context).equals(Set.of(Modules.FPS)), "FPS 를 눌렀는데 선택이 다릅니다: " + names(selection(context)));
		input.holdControl();
		context.runOnClient(minecraft -> {
			minecraft.screen.mouseClicked(insideX, insideY, 0);
			minecraft.screen.mouseReleased(insideX, insideY, 0);
		});
		input.releaseControl();
		check(selection(context).equals(Set.of(Modules.FPS)), "Ctrl+클릭으로 채팅이 선택에 섞였습니다: " + names(selection(context)));

		// 채팅을 고른 뒤 다른 요소를 Ctrl+클릭하면 채팅은 선택에서 빠진다.
		context.runOnClient(minecraft -> {
			minecraft.screen.mouseClicked(insideX, insideY, 0);
			minecraft.screen.mouseReleased(insideX, insideY, 0);
		});
		input.holdControl();
		context.runOnClient(minecraft -> {
			minecraft.screen.mouseClicked(width - 67, 53, 0);
			minecraft.screen.mouseReleased(width - 67, 53, 0);
		});
		input.releaseControl();
		check(selection(context).equals(Set.of(Modules.CPS)), "채팅과 다른 요소가 함께 선택됐습니다: " + names(selection(context)));

		// 채팅창 자리에 놓인 다른 요소는 채팅보다 위에 있다: 눌러서 고르고 끌 수 있고, 휠도 채팅이 아니라 그 요소에 걸린다.
		context.runOnClient(minecraft -> {
			Modules.SCOREBOARD.setEnabled(true);
			Modules.SCOREBOARD.setPosition(minecraft, chatBox[0] + 4, chatBox[1] + 4, width, height);
		});
		context.waitTicks(3);
		int[] boardBox = elementBox(context, Modules.SCOREBOARD);
		check(boardBox[0] >= chatBox[0] && boardBox[1] >= chatBox[1] && boardBox[0] + boardBox[2] + 12 <= chatBox[0] + chatBox[2] && boardBox[1] + boardBox[3] + 6 <= chatBox[1] + chatBox[3],
			"이 검사는 스코어보드 예시가 채팅창 안에 들어가야 합니다: " + java.util.Arrays.toString(boardBox) + " / 채팅 " + java.util.Arrays.toString(chatBox));
		double boardX = boardBox[0] + boardBox[2] / 2.0;
		double boardY = boardBox[1] + boardBox[3] / 2.0;
		context.runOnClient(minecraft -> {
			minecraft.screen.mouseClicked(boardX, boardY, 0);
			minecraft.screen.mouseDragged(boardX + 12, boardY + 6, 0, 0, 0);
			minecraft.screen.mouseReleased(boardX + 12, boardY + 6, 0);
		});
		int[] draggedBoard = elementBox(context, Modules.SCOREBOARD);
		check(selection(context).equals(Set.of(Modules.SCOREBOARD)), "채팅창 자리에 놓인 스코어보드를 눌렀는데 그것이 선택되지 않았습니다: " + names(selection(context)));
		check(Math.abs(draggedBoard[0] - boardBox[0] - 12) <= 1 && Math.abs(draggedBoard[1] - boardBox[1] - 6) <= 1,
			"채팅창 자리에 놓인 스코어보드가 끌리지 않았습니다: " + java.util.Arrays.toString(boardBox) + " → " + java.util.Arrays.toString(draggedBoard));
		context.runOnClient(minecraft -> minecraft.screen.mouseScrolled(boardX + 12, boardY + 6, 0, 1));
		check(Math.abs(Modules.SCOREBOARD.scale.get() - 1.1) < 0.02 && exactly(Modules.CHAT.scale.get(), 1.0),
			"채팅창 자리에 놓인 스코어보드 위에서 휠을 굴렸는데 크기가 다릅니다: 스코어보드 " + Modules.SCOREBOARD.scale.get() + ", 채팅 " + Modules.CHAT.scale.get());
		context.takeScreenshot("hud-edit-scoreboard-over-chat");
		context.runOnClient(minecraft -> {
			minecraft.screen.mouseClicked(width - 67, 23, 0);
			minecraft.screen.mouseReleased(width - 67, 23, 0);
			Modules.SCOREBOARD.resetPosition();
			Modules.SCOREBOARD.scale.reset();
			Modules.SCOREBOARD.setEnabled(false);
		});

		// 오른쪽 위 손잡이를 끌면 왼쪽 아래를 기준으로 커지고, 채팅만 선택된다.
		context.runOnClient(minecraft -> {
			minecraft.screen.mouseClicked(chatBox[0] + chatBox[2], chatBox[1], 0);
			minecraft.screen.mouseDragged(chatBox[2] * 1.2, chatBox[1] - chatBox[3] * 0.2, 0, 0, 0);
		});
		check(context.computeOnClient(minecraft -> ((HudEditScreen) minecraft.screen).isResizing()), "채팅의 오른쪽 위 손잡이가 잡히지 않았습니다");
		context.runOnClient(minecraft -> minecraft.screen.mouseReleased(chatBox[2] * 1.2, chatBox[1] - chatBox[3] * 0.2, 0));
		int[] resized = elementBox(context, Modules.CHAT);
		check(Math.abs(Modules.CHAT.scale.get() - 1.2) < 0.02, "채팅이 꼭짓점을 끈 만큼 커지지 않았습니다: " + Modules.CHAT.scale.get());
		check(resized[0] == 0 && resized[1] + resized[3] == chatBottom, "채팅을 키웠는데 왼쪽 아래가 움직였습니다: " + java.util.Arrays.toString(resized));
		check(selection(context).equals(Set.of(Modules.CHAT)), "채팅 손잡이를 끌었는데 채팅만 선택되지 않았습니다: " + names(selection(context)));
		// 왼쪽 위에는 손잡이가 없다: 그 자리를 눌러도 크기 조절이 시작되지 않는다.
		context.runOnClient(minecraft -> minecraft.screen.mouseClicked(resized[0], resized[1], 0));
		check(!context.computeOnClient(minecraft -> ((HudEditScreen) minecraft.screen).isResizing()), "채팅의 왼쪽 위에서 크기 조절이 시작됐습니다");
		context.runOnClient(minecraft -> minecraft.screen.mouseReleased(resized[0], resized[1], 0));

		// 휠도 채팅 배율을 바꾸고, 위치 초기화는 채팅을 건드리지 않는다.
		context.runOnClient(minecraft -> minecraft.screen.mouseScrolled(insideX, insideY, 0, 1));
		check(Math.abs(Modules.CHAT.scale.get() - 1.3) < 0.02, "휠로 채팅 배율이 바뀌지 않았습니다: " + Modules.CHAT.scale.get());
		clickResetAll(context);
		int[] afterReset = elementBox(context, Modules.CHAT);
		check(Math.abs(Modules.CHAT.scale.get() - 1.3) < 0.02 && afterReset[0] == 0 && afterReset[1] + afterReset[3] == chatBottom, "위치 초기화가 채팅을 건드렸습니다");
		context.clickScreenButton("gui.done");
		context.waitFor(minecraft -> minecraft.screen == null);

		context.runOnClient(minecraft -> {
			Modules.CHAT.scale.reset();
			minecraft.gui.getChat().clearMessages(false);

			for (HudElement element : Modules.HUD) {
				element.setEnabled(defaultHudEnabled(element));
			}

			Modules.CHAT_SEARCH.setEnabled(true);
		});
		context.waitTicks(3);
	}

	/**
	 * 안개 제거: 공중에 통로를 만들어 26.5칸 앞 끝에 연두색 벽을 세우고, 통로를 용암·물로 채운 채 화면 한가운데의 색을 잰다.
	 * 끄면 벽이 안개에 묻히고, 켜면 공기 중에서 본 색 그대로여야 한다 (물속 무늬가 남아 있으면 파란색이 10 가까이 올라간다).
	 * 통로를 바다 랜턴으로 만들어 블록 밝기가 최대로 고정되므로 공기·물·용암 속에서 벽의 밝기가 같다.
	 */
	private static void testNoFog(ClientGameTestContext context, TestInput input, TestServerContext server, TestClientWorldContext clientWorld) {
		check(!Modules.NO_FOG.isEnabled(), "안개 제거는 기본으로 꺼져 있어야 합니다");
		String here = "execute at @a run ";
		String channel = "fill ~ ~0.5 ~-26 ~ ~2.5 ~ minecraft:";

		// 블록 한가운데에서 북쪽을 보고, 20칸 위에 만든 바닥으로 올라간다. 땅 위의 주민·돼지가 끼어들지 않는다.
		server.runCommand("effect give @a minecraft:fire_resistance 120 0 true");
		server.runCommand("execute as @a at @s align xyz run tp @s ~0.5 ~ ~0.5 180 0");
		server.runCommand(here + "fill ~-1 ~19.5 ~-27 ~1 ~19.5 ~1 minecraft:sea_lantern");
		server.runCommand("execute as @a at @s run tp @s ~ ~20 ~ 180 0");
		server.runCommand(here + "fill ~-1 ~0.5 ~-27 ~-1 ~2.5 ~1 minecraft:sea_lantern");
		server.runCommand(here + "fill ~1 ~0.5 ~-27 ~1 ~2.5 ~1 minecraft:sea_lantern");
		server.runCommand(here + "fill ~ ~0.5 ~1 ~ ~2.5 ~1 minecraft:sea_lantern");
		server.runCommand(here + "fill ~ ~0.5 ~-27 ~ ~2.5 ~-27 minecraft:lime_concrete");
		// 조준점과 물속·용암의 입자가 화면 한가운데를 가리지 않게 한다.
		ParticleStatus particles = context.computeOnClient(minecraft -> {
			ParticleStatus before = minecraft.options.particles().get();
			minecraft.options.particles().set(ParticleStatus.MINIMAL);
			minecraft.options.hideGui = true;
			return before;
		});
		context.waitTicks(5);
		clientWorld.waitForChunksRender();
		int[] wall = centerColor(context, "fog-wall-air");
		check(isLime(wall), "안개 검사용 벽이 화면 가운데에 보이지 않습니다: " + Arrays.toString(wall));

		// 1) 용암 속. 몸에 붙은 불꽃이 화면 한가운데까지 올라오므로 낮은 화염으로 내려 둔다.
		context.runOnClient(minecraft -> {
			Modules.LOW_FIRE.setEnabled(true);
			Modules.LOW_FIRE.amount.set(100.0);
		});
		server.runCommand(here + channel + "lava");
		context.waitTicks(5);
		clientWorld.waitForChunksRender();
		int[] lavaFog = centerColor(context, "fog-lava-normal");
		check(lavaFog[0] > lavaFog[1] + 60, "용암 속인데 벽이 안개에 묻히지 않았습니다: " + Arrays.toString(lavaFog));
		context.runOnClient(minecraft -> Modules.NO_FOG.setEnabled(true));
		nudgeCamera(context, input);
		int[] lavaClear = centerColor(context, "fog-lava-clear");
		check(sameColor(lavaClear, wall), "용암 속에서 벽이 보이지 않습니다: " + Arrays.toString(lavaClear) + " / 공기 중 " + Arrays.toString(wall));
		checkEffectFogKept(context, server, MobEffects.BLINDNESS, "blindness", "용암 속 실명");
		checkEffectFogKept(context, server, MobEffects.DARKNESS, "darkness", "용암 속 어둠");
		context.runOnClient(minecraft -> Modules.NO_FOG.lava.set(false));
		context.waitTicks(3);
		int[] lavaOff = centerColor(context, "fog-lava-switch-off");
		check(!isLime(lavaOff), "용암 스위치를 껐는데 용암 속이 맑게 보입니다: " + Arrays.toString(lavaOff));
		context.runOnClient(minecraft -> {
			Modules.NO_FOG.lava.reset();
			Modules.NO_FOG.setEnabled(false);
			Modules.LOW_FIRE.setEnabled(false);
			Modules.LOW_FIRE.amount.reset();
		});

		// 2) 물속. 물속 시야는 들어간 뒤 시간이 지날수록 넓어지므로, 끈 상태는 들어가자마자 잰다.
		server.runCommand(here + channel + "water");
		context.waitTicks(5);
		clientWorld.waitForChunksRender();
		int[] waterFog = centerColor(context, "fog-water-normal");
		check(waterFog[2] > waterFog[1] + 20, "물속인데 벽이 안개에 묻히지 않았습니다: " + Arrays.toString(waterFog));
		context.runOnClient(minecraft -> Modules.NO_FOG.setEnabled(true));
		nudgeCamera(context, input);
		int[] waterClear = centerColor(context, "fog-water-clear");
		check(isLime(waterClear), "물속에서 벽이 보이지 않습니다: " + Arrays.toString(waterClear));
		check(sameColor(waterClear, wall), "물속 무늬가 남아 있습니다: " + Arrays.toString(waterClear) + " / 공기 중 " + Arrays.toString(wall));
		checkEffectFogKept(context, server, MobEffects.BLINDNESS, "blindness", "물속 실명");
		checkEffectFogKept(context, server, MobEffects.DARKNESS, "darkness", "물속 어둠");
		context.runOnClient(minecraft -> Modules.NO_FOG.water.set(false));
		context.waitTicks(3);
		int[] waterOff = centerColor(context, "fog-water-switch-off");
		check(!isLime(waterOff), "물속 스위치를 껐는데 물속이 맑게 보입니다: " + Arrays.toString(waterOff));
		context.runOnClient(minecraft -> Modules.NO_FOG.water.reset());
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 안개 검사 색 - 공기 {} / 용암 {} → {} / 물 {} → {}",
			Arrays.toString(wall), Arrays.toString(lavaFog), Arrays.toString(lavaClear), Arrays.toString(waterFog), Arrays.toString(waterClear));

		// 3) 거리 안개. 바닐라가 쓰게 될 값을 직접 확인한다 (렌더 거리 192칸이면 바닐라는 172.8 ~ 192).
		server.runCommand(here + channel + "air");
		context.waitTicks(10);
		FogParameters cleared = fog(context, FogRenderer.FogMode.FOG_TERRAIN);
		check(cleared.start() >= NoFogModule.FAR_START, "거리 안개가 없어지지 않았습니다: " + cleared);
		FogParameters sky = fog(context, FogRenderer.FogMode.FOG_SKY);
		check(sky.end() <= 192.0F, "하늘의 안개까지 없어졌습니다: " + sky);
		context.runOnClient(minecraft -> Modules.NO_FOG.distance.set(false));
		FogParameters kept = fog(context, FogRenderer.FogMode.FOG_TERRAIN);
		check(kept.end() <= 192.0F, "거리 스위치를 껐는데 안개가 없어졌습니다: " + kept);
		context.runOnClient(minecraft -> Modules.NO_FOG.distance.reset());

		context.runOnClient(minecraft -> {
			Modules.NO_FOG.setEnabled(false);
			Modules.NO_FOG.resetSettings();
			minecraft.options.hideGui = false;
			minecraft.options.particles().set(particles);
		});
		server.runCommand("effect clear @a minecraft:fire_resistance");
		server.runCommand("execute as @a at @s run tp @s ~ ~-20 ~");
		server.runCommand(here + "fill ~-1 ~19.5 ~-27 ~1 ~22.5 ~1 minecraft:air");
		context.waitTicks(5);
	}

	/** 이 효과를 받은 동안에는 안개 제거가 켜져 있어도 바닐라의 안개 그대로인지 확인한다 (실명은 끝 거리 5칸, 어둠은 15칸 이상). */
	private static void checkEffectFogKept(ClientGameTestContext context, TestServerContext server, Holder<MobEffect> effect, String id, String label) {
		server.runCommand("effect give @a minecraft:" + id + " 30 0 true");
		context.waitFor(minecraft -> minecraft.player.hasEffect(effect), 200);
		FogParameters kept = fog(context, FogRenderer.FogMode.FOG_TERRAIN);
		check(kept.end() <= 192.0F, label + " 효과의 안개까지 없어졌습니다: " + kept);
		server.runCommand("effect clear @a minecraft:" + id);
		context.waitFor(minecraft -> !minecraft.player.hasEffect(effect), 200);
	}

	/** 지금 카메라가 있는 곳에서 바닐라가 쓰게 될 안개 값 (렌더 거리 192칸 기준). */
	private static FogParameters fog(ClientGameTestContext context, FogRenderer.FogMode mode) {
		return context.computeOnClient(minecraft ->
			FogRenderer.setupFog(minecraft.gameRenderer.getMainCamera(), mode, new Vector4f(1.0F, 1.0F, 1.0F, 1.0F), 192.0F, false, 1.0F));
	}

	/**
	 * 인벤토리 HUD: 핫바를 뺀 27칸을 보여 준다. 그 칸이 모두 비어 있으면 숨고, 편집 화면에서는 예시 아이템을 보여 준다.
	 * 칸 배경은 밝은 화면에서 밝기로, 아이템 그림은 실명 효과로 화면을 검게 만든 뒤에 색으로 잰다.
	 */
	private static void testInventoryHud(ClientGameTestContext context, TestServerContext server) {
		// 기본값은 새로 만든 요소에서 본다. Modules.INVENTORY 는 앞 검사들이 이미 꺼 두므로 그 상태로는 기본값을 알 수 없다.
		check(!new InventoryHud(0.0, 0.0).isEnabled(), "인벤토리 HUD 는 기본으로 꺼져 있어야 합니다");
		check(!Modules.INVENTORY.isEnabled(), "앞 검사가 인벤토리 HUD 를 켜 둔 채로 끝났습니다");

		// 앞 검사가 아이템을 남겼으면 비운다. 이미 비어 있을 때 명령어를 보내면 실패 문구만 서버 로그에 남는다.
		if (!context.computeOnClient(minecraft -> minecraft.player.getInventory().isEmpty())) {
			server.runCommand("clear @a");
			context.waitTicks(5);
		}

		check(!context.computeOnClient(Modules.INVENTORY::hasContent), "인벤토리가 비어 있는데 인벤토리 HUD 가 표시됩니다");
		checkInventoryDefaultLayout(context);

		// 핫바의 아이템은 세지 않는다.
		server.runCommand("item replace entity @a hotbar.0 with minecraft:redstone_block");
		context.waitTicks(5);
		check(context.computeOnClient(minecraft -> minecraft.player.getInventory().getItem(0).is(Items.REDSTONE_BLOCK)), "핫바에 넣은 아이템이 보이지 않아 비교할 수 없습니다");
		check(!context.computeOnClient(Modules.INVENTORY::hasContent), "핫바에만 아이템이 있는데 인벤토리 HUD 가 표시됩니다");

		// 인벤토리 9번 칸(명령어로는 inventory.0)이 HUD 의 0번 칸이다.
		server.runCommand("item replace entity @a inventory.0 with minecraft:redstone_block 5");
		context.waitTicks(5);
		check(context.computeOnClient(Modules.INVENTORY::hasContent), "인벤토리에 아이템이 있는데 인벤토리 HUD 가 비어 있습니다");

		// 여기부터는 스크린샷으로 본다. 떠 있는 알림을 치우고, 다른 HUD 가 겹치지 않게 인벤토리 HUD 만 켠다.
		context.runOnClient(minecraft -> {
			minecraft.getToastManager().clear();

			for (HudElement element : Modules.HUD) {
				element.setEnabled(element == Modules.INVENTORY);
			}
		});

		// 칸 배경은 밝은 화면에서 잰다: 칸 안쪽만 어두워지고 칸 사이의 틈은 그대로다. 설정을 끄면 배경이 사라진다.
		check(Modules.INVENTORY.background.get(), "인벤토리 HUD 의 배경은 기본으로 켜져 있어야 합니다");
		int[] origin = position(context, Modules.INVENTORY);
		// 가운데 줄의 빈 칸(14번) 한가운데와, 그 칸과 오른쪽 칸(15번) 사이의 틈.
		double cellX = origin[0] + InventoryHud.slotX(14) + 8;
		double cellY = origin[1] + InventoryHud.slotY(14) + 8;
		double gapX = origin[0] + InventoryHud.slotX(15) - 1;
		context.waitTicks(3);
		BufferedImage backed = readImage(context.takeScreenshot("inventory-hud-background"));
		context.runOnClient(minecraft -> Modules.INVENTORY.background.set(false));
		context.waitTicks(3);
		BufferedImage plain = readImage(context.takeScreenshot("inventory-hud-no-background"));
		context.runOnClient(minecraft -> Modules.INVENTORY.background.reset());
		double cellPlain = brightnessAt(context, plain, cellX, cellY);
		double cellBacked = brightnessAt(context, backed, cellX, cellY);
		double gapPlain = brightnessAt(context, plain, gapX, cellY);
		double gapBacked = brightnessAt(context, backed, gapX, cellY);
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 인벤토리 HUD 칸 배경의 밝기(배경 끔 → 켬) — 칸 안 {} → {}, 칸 사이 {} → {}",
			round(cellPlain), round(cellBacked), round(gapPlain), round(gapBacked));
		check(cellPlain >= 30, "칸 뒤의 화면이 너무 어두워서 칸 배경을 잴 수 없습니다: 밝기 " + round(cellPlain));
		check(cellBacked <= cellPlain - 12, "인벤토리 HUD 의 칸 배경이 그려지지 않았습니다: 밝기 " + round(cellPlain) + " → " + round(cellBacked));
		check(Math.abs(gapBacked - gapPlain) <= 8, "칸 사이의 틈까지 배경이 칠해졌습니다: 밝기 " + round(gapPlain) + " → " + round(gapBacked));

		// 아이템 그림은 색으로 가려낸다. 월드의 색이 섞이지 않게 실명 효과로 화면을 검게 만든다.
		// 입자가 재는 자리를 덮지 않게 입자 설정을 "최소"로 두고, 이미 떠 있던 것(수명 최대 40틱)이 사라질 때까지 기다린다.
		ParticleStatus particles = context.computeOnClient(minecraft -> {
			ParticleStatus before = minecraft.options.particles().get();
			minecraft.options.particles().set(ParticleStatus.MINIMAL);
			return before;
		});
		server.runCommand("effect give @a minecraft:blindness 120 0 true");
		context.waitTicks(50);
		int[] first = inventorySlotArea(context, 0);
		int[] sixth = inventorySlotArea(context, 5);
		BufferedImage shown = readImage(context.takeScreenshot("inventory-hud"));
		int item = colorfulPixels(shown, first[0], first[1], first[2], first[2]);
		int blank = colorfulPixels(shown, sixth[0], sixth[1], sixth[2], sixth[2]);

		context.runOnClient(minecraft -> Modules.INVENTORY.setEnabled(false));
		context.waitTicks(3);
		BufferedImage hidden = readImage(context.takeScreenshot("inventory-hud-off"));
		int off = colorfulPixels(hidden, first[0], first[1], first[2], first[2]);

		// 편집 화면: 인벤토리가 비어 있어도 위치를 잡을 수 있게 예시 아이템(앞의 다섯 칸)이 보인다.
		server.runCommand("clear @a");
		context.waitTicks(5);
		context.runOnClient(minecraft -> {
			Modules.INVENTORY.setEnabled(true);
			// 채팅 검색칸도 켜져 있으면 배치 화면에 나와서 인벤토리 예시와 겹칠 수 있다. 이 검사 동안 끈다.
			Modules.CHAT_SEARCH.setEnabled(false);
		});
		check(!context.computeOnClient(Modules.INVENTORY::hasContent), "인벤토리를 비웠는데 인벤토리 HUD 가 표시됩니다");
		context.setScreen(() -> new HudEditScreen(null));
		context.waitTicks(3);
		check(context.computeOnClient(Modules.INVENTORY::hasContent), "편집 화면에서 빈 인벤토리 HUD 가 예시로 표시되지 않습니다");
		BufferedImage editing = readImage(context.takeScreenshot("inventory-hud-edit"));
		int sample = colorfulPixels(editing, first[0], first[1], first[2], first[2]) + brightPixels(editing, first[0], first[1], first[2], first[2]);
		int sampleBlank = colorfulPixels(editing, sixth[0], sixth[1], sixth[2], sixth[2]) + brightPixels(editing, sixth[0], sixth[1], sixth[2], sixth[2]);
		context.clickScreenButton("gui.done");
		context.waitFor(minecraft -> minecraft.screen == null);
		context.runOnClient(minecraft -> Modules.CHAT_SEARCH.setEnabled(true));
		check(!context.computeOnClient(Modules.INVENTORY::hasContent), "편집 화면을 닫았는데 빈 인벤토리 HUD 가 표시됩니다");

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 인벤토리 HUD 칸 자리의 색 있는 픽셀 — 0번 칸 {}, 5번 칸 {}, 끈 뒤 0번 칸 {} / 편집 화면의 밝거나 색 있는 픽셀 — 0번 칸 {}, 5번 칸 {}",
			item, blank, off, sample, sampleBlank);
		check(item >= first[2] * first[2] / 4, "인벤토리 HUD 의 0번 칸에 아이템이 그려지지 않았습니다: " + item + "픽셀");
		check(blank == 0, "비어 있는 5번 칸 자리에 그림이 있습니다: " + blank + "픽셀");
		check(off == 0, "인벤토리 HUD 를 껐는데 0번 칸 자리에 그림이 남아 있습니다: " + off + "픽셀");
		check(sample > 0, "편집 화면에 인벤토리 HUD 의 예시 아이템이 보이지 않습니다");
		check(sampleBlank == 0, "편집 화면에서 예시가 없는 5번 칸 자리에 그림이 있습니다: " + sampleBlank + "픽셀");

		// 켜짐 상태, 크기, 위치가 저장되고 다시 읽힌다.
		context.runOnClient(minecraft -> {
			Modules.INVENTORY.scale.set(1.5);
			Modules.INVENTORY.setPosition(minecraft, 100, 50, 400, 200);
			ConfigManager.save();

			Modules.INVENTORY.setEnabled(false);
			Modules.INVENTORY.scale.reset();
			Modules.INVENTORY.resetPosition();
			ConfigManager.load();
		});
		check(Modules.INVENTORY.isEnabled(), "저장한 인벤토리 HUD 켜짐 상태를 다시 읽지 못했습니다");
		check(exactly(Modules.INVENTORY.scale.get(), 1.5), "저장한 인벤토리 HUD 크기를 다시 읽지 못했습니다: " + Modules.INVENTORY.scale.get());
		int[] saved = context.computeOnClient(minecraft -> new int[] {Modules.INVENTORY.x(minecraft, 400), Modules.INVENTORY.y(minecraft, 200)});
		check(Math.abs(saved[0] - 100) <= 1 && Math.abs(saved[1] - 50) <= 1, "저장한 인벤토리 HUD 위치를 다시 읽지 못했습니다: " + saved[0] + ", " + saved[1]);

		// 인벤토리는 위에서 이미 비웠다. 나머지를 기본 상태로 되돌리고, 그 상태를 설정 파일에도 남긴다.
		context.runOnClient(minecraft -> {
			Modules.INVENTORY.scale.reset();
			Modules.INVENTORY.resetPosition();

			for (HudElement element : Modules.HUD) {
				element.setEnabled(defaultHudEnabled(element));
			}

			minecraft.options.particles().set(particles);
			ConfigManager.save();
		});
		server.runCommand("effect clear @a minecraft:blindness");
		context.waitTicks(40);
	}

	/**
	 * HUD 요소는 바탕, 아이콘, 글자를 종류끼리 모아서 그린다. 칸마다 번갈아 그리면 종류가 바뀔 때마다 그리기 호출이 하나씩 더 나간다
	 * (다 찬 인벤토리 HUD 는 81번 바뀌었다).
	 */
	private static void testHudDrawCalls(ClientGameTestContext context, TestServerContext server) {
		// 흉갑과 부츠는 닳은 것이라 게이지가 있다. 게이지를 줄마다 아이콘과 번갈아 그리면 닳은 줄마다 그리는 종류가 두 번씩 더 바뀐다 (모아 그리면 3번, 번갈아 그리면 6번).
		// 왼손의 토템은 내구도가 없어 아이콘만 그린다.
		String[] slots = {"armor.head with minecraft:diamond_helmet", "armor.chest with " + Inputs.item("minecraft:diamond_chestplate", 200), "armor.legs with minecraft:diamond_leggings", "armor.feet with " + Inputs.item("minecraft:diamond_boots", 100), "weapon.mainhand with minecraft:netherite_sword", "weapon.offhand with minecraft:totem_of_undying"};

		for (String slot : slots) {
			server.runCommand("item replace entity @a " + slot);
		}

		for (int i = 0; i < 27; i++) {
			server.runCommand("item replace entity @a inventory." + i + " with minecraft:" + (i % 2 == 0 ? "arrow 64" : "golden_apple 8"));
		}

		for (String effect : new String[] {"speed 900 1", "strength 450 0", "regeneration 300 0"}) {
			server.runCommand("effect give @a minecraft:" + effect);
		}

		context.waitTicks(10);
		// 요소 → 그리는 종류: 키스트로크(바탕, 글자), 포션(바탕, 아이콘, 글자), 갑옷(아이템, 게이지, 글자), 인벤토리(바탕, 아이템, 개수)
		checkDrawKinds(context, Modules.KEYSTROKES, 2);
		checkDrawKinds(context, Modules.POTIONS, 3);
		checkDrawKinds(context, Modules.ARMOR, 3);
		checkDrawKinds(context, Modules.INVENTORY, 3);
		server.runCommand("effect clear @a");
		server.runCommand("clear @a");
		context.waitTicks(5);
	}

	/** 요소를 한 번 그리는 동안 그리는 종류가 most 번까지만 바뀌는지 본다. */
	private static void checkDrawKinds(ClientGameTestContext context, HudElement element, int most) {
		int switches = context.computeOnClient(minecraft -> {
			CountingBuffers buffers = new CountingBuffers();

			try {
				net.minecraft.client.gui.GuiGraphics graphics = new net.minecraft.client.gui.GuiGraphics(minecraft, buffers);
				check(element.hasContent(minecraft), element.id() + " 에 보여 줄 것이 없어 이 검사가 뜻이 없습니다");
				element.render(new Canvas(graphics), minecraft);
				graphics.flush();
				return buffers.switches;
			} finally {
				buffers.memory.close();
			}
		});
		check(switches > 0 && switches <= most, element.id() + " HUD 를 그릴 때 그리는 종류가 " + switches + "번 바뀌었습니다 (많아야 " + most + "번)");
	}

	/**
	 * 그리는 종류(RenderType)가 바뀐 횟수를 세는 버퍼. 바뀔 때마다 그리기 호출이 하나 나간다.
	 * 글자는 한 종류로 센다: 한글과 영문은 글꼴 그림이 달라서 한 줄 안에서도 바뀌는데, 그것은 바닐라의 일이다.
	 */
	private static final class CountingBuffers extends net.minecraft.client.renderer.MultiBufferSource.BufferSource {
		private final com.mojang.blaze3d.vertex.ByteBufferBuilder memory;
		private String last;
		private int switches;

		CountingBuffers() {
			this(new com.mojang.blaze3d.vertex.ByteBufferBuilder(1 << 16));
		}

		private CountingBuffers(com.mojang.blaze3d.vertex.ByteBufferBuilder memory) {
			super(memory, new it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap<>());
			this.memory = memory;
		}

		@Override
		public com.mojang.blaze3d.vertex.VertexConsumer getBuffer(net.minecraft.client.renderer.RenderType type) {
			String kind = type.toString().startsWith("RenderType[text") ? "text" : type.toString();

			if (!kind.equals(last)) {
				switches++;
				last = kind;
			}

			return super.getBuffer(type);
		}
	}

	/**
	 * 컨테이너 미리보기: Shift 를 누른 채 내용물이 든 셜커 상자·상자에 커서를 올리면 툴팁에 내용물이 9칸 너비 격자로 나온다.
	 * 자료(칸, 줄 수)는 클라이언트에서 직접 만든 아이템으로 보고, 실제 그림은 인벤토리 화면의 스크린샷으로 본다.
	 */
	private static void testContainerPreview(ClientGameTestContext context, TestInput input, TestServerContext server) {
		// 기본값은 새로 만든 모듈에서 본다.
		check(new ContainerPreviewModule().isEnabled(), "컨테이너 미리보기는 기본으로 켜져 있어야 합니다");
		check(Modules.CONTAINER_PREVIEW.isEnabled(), "앞 검사가 컨테이너 미리보기를 꺼 둔 채로 끝났습니다");

		ItemStack diamonds = new ItemStack(Items.DIAMOND, 3);
		ItemStack shulker = containerItem(Items.SHULKER_BOX, diamonds, 0);
		ItemStack tooBig = containerItem(Items.SHULKER_BOX, diamonds, 0, 60);
		ItemStack loot = shulker.copy();
		loot.set(DataComponents.CONTAINER_LOOT, new SeededContainerLoot(BuiltInLootTables.SIMPLE_DUNGEON, 0L));

		// Shift 를 누르지 않으면 바닐라 그대로다. 글자 줄 수는 적어 두었다가 아래에서 Shift 를 누른 쪽과 비교한다.
		check(tooltipImage(context, shulker).isEmpty(), "Shift 를 누르지 않았는데 셜커 상자의 미리보기가 나옵니다");
		int plainLines = tooltipLineCount(context, shulker);
		int tooBigLines = tooltipLineCount(context, tooBig);
		int lootLines = tooltipLineCount(context, loot);

		input.holdShift();
		ContainerPreviewTooltip basic = containerPreview(context, shulker);
		check(basic != null, "Shift 를 눌렀는데 셜커 상자의 미리보기가 나오지 않습니다");
		check(basic.rows() == 3 && basic.slots().size() == 27, "칸이 적은 셜커 상자의 미리보기는 3줄 27칸이어야 합니다: " + basic.rows() + "줄 " + basic.slots().size() + "칸");
		check(basic.slots().get(0).is(Items.DIAMOND) && basic.slots().get(0).getCount() == 3, "미리보기의 0번 칸이 다이아몬드 3개가 아닙니다: " + basic.slots().get(0));
		check(basic.slots().get(1).isEmpty(), "미리보기의 1번 칸이 비어 있지 않습니다: " + basic.slots().get(1));

		// 줄 수는 마지막으로 찬 칸까지 보이도록 늘어난다 (3~6줄).
		ContainerPreviewTooltip fourRows = containerPreview(context, containerItem(Items.SHULKER_BOX, diamonds, 0, 30));
		check(fourRows != null && fourRows.rows() == 4, "30번 칸까지 찬 컨테이너의 미리보기가 4줄이 아닙니다: " + fourRows);
		ContainerPreviewTooltip sixRows = containerPreview(context, containerItem(Items.SHULKER_BOX, diamonds, 0, 53));
		check(sixRows != null && sixRows.rows() == 6 && sixRows.slots().size() == 54, "53번 칸까지 찬 컨테이너의 미리보기가 6줄 54칸이 아닙니다: " + sixRows);

		// 54번 칸 이후에도 내용물이 있으면 격자에 다 못 그리므로 바닐라 글자 툴팁을 그대로 둔다.
		check(tooltipImage(context, containerItem(Items.SHULKER_BOX, diamonds, 0, 54)).isEmpty(), "54번 칸에 내용물이 있는데 미리보기가 나옵니다");
		check(tooltipImage(context, tooBig).isEmpty(), "60번 칸에 내용물이 있는데 미리보기가 나옵니다");
		check(tooltipLineCount(context, tooBig) == tooBigLines, "격자에 다 못 그리는 컨테이너의 글자 줄이 Shift 를 누르자 바뀌었습니다: " + tooBigLines + " → " + tooltipLineCount(context, tooBig));

		// 숨김 표시가 붙은 아이템과 아직 열지 않은 전리품 상자의 내용은 드러내지 않는다. 표시만 다른 위의 셜커 상자는 미리보기가 나왔다.
		ItemStack hiddenAdditional = shulker.copy();
		hiddenAdditional.set(DataComponents.HIDE_ADDITIONAL_TOOLTIP, Unit.INSTANCE);
		check(tooltipImage(context, hiddenAdditional).isEmpty(), "추가 툴팁 숨김 표시가 붙은 셜커 상자에 미리보기가 나옵니다");
		ItemStack hidden = shulker.copy();
		hidden.set(DataComponents.HIDE_TOOLTIP, Unit.INSTANCE);
		check(tooltipImage(context, hidden).isEmpty(), "툴팁 숨김 표시가 붙은 셜커 상자에 미리보기가 나옵니다");
		check(tooltipImage(context, loot).isEmpty(), "아직 열지 않은 전리품 셜커 상자에 미리보기가 나옵니다");
		check(tooltipLineCount(context, loot) == lootLines, "전리품 셜커 상자의 글자 줄이 Shift 를 누르자 바뀌었습니다: " + lootLines + " → " + tooltipLineCount(context, loot));

		// 내용물이 없는 것과 컨테이너가 아닌 것.
		check(tooltipImage(context, new ItemStack(Items.SHULKER_BOX)).isEmpty(), "빈 셜커 상자에 미리보기가 나옵니다");
		check(tooltipImage(context, new ItemStack(Items.DIAMOND_SWORD)).isEmpty(), "다이아몬드 검에 미리보기가 나옵니다");

		// 꾸러미는 바닐라의 그림 그대로다. 컨테이너 내용물까지 넣어서 미리보기 조건이 맞게 해도 바닐라 그림이 우선한다.
		ItemStack bundle = new ItemStack(Items.BUNDLE);
		bundle.set(DataComponents.BUNDLE_CONTENTS, new BundleContents(List.of(diamonds.copy())));
		check(tooltipImage(context, bundle).orElse(null) instanceof BundleTooltip, "내용물이 든 꾸러미의 툴팁 그림이 바닐라와 다릅니다: " + tooltipImage(context, bundle));
		ItemStack bundleWithContainer = containerItem(Items.BUNDLE, diamonds, 0);
		bundleWithContainer.set(DataComponents.BUNDLE_CONTENTS, new BundleContents(List.of(diamonds.copy())));
		check(context.computeOnClient(minecraft -> Modules.CONTAINER_PREVIEW.preview(bundleWithContainer).isPresent()), "컨테이너 내용물을 넣은 꾸러미가 미리보기 조건에 맞지 않아 비교할 수 없습니다");
		check(tooltipImage(context, bundleWithContainer).orElse(null) instanceof BundleTooltip, "바닐라가 그림을 준 아이템인데 미리보기로 바뀌었습니다: " + tooltipImage(context, bundleWithContainer));
		// 내용물 글자 줄을 숨길지는 툴팁이 실제로 보여 주는 그림으로 정한다. 그림이 미리보기가 아닌 아이템(다른 모드가 그림을 준 경우도 같다)에서
		// 글자 줄까지 숨기면 내용물이 어디에도 보이지 않는다. 셜커 상자가 글자 줄을 넣는 그 자리를 직접 불러서 본다.
		int[] contentLines = context.computeOnClient(minecraft -> new int[] {shulkerContentLines(bundleWithContainer), shulkerContentLines(shulker)});
		check(contentLines[0] > 0, "툴팁 그림이 미리보기가 아닌 아이템인데 내용물 글자 줄이 숨겨졌습니다");
		check(contentLines[1] == 0, "미리보기가 나오는 셜커 상자인데 내용물 글자 줄이 남아 있습니다: " + contentLines[1] + "줄");

		// 셜커 상자가 아닌 컨테이너(상자)와, 내용물이 다시 컨테이너인 경우.
		ContainerPreviewTooltip chest = containerPreview(context, containerItem(Items.CHEST, diamonds, 0));
		check(chest != null && chest.slots().get(0).is(Items.DIAMOND), "내용물이 든 상자의 미리보기가 나오지 않습니다: " + chest);
		ContainerPreviewTooltip nested = containerPreview(context, containerItem(Items.CHEST, shulker, 0));
		check(nested != null && nested.slots().get(0).is(Items.SHULKER_BOX), "셜커 상자가 든 상자의 미리보기가 나오지 않습니다: " + nested);

		// 격자가 내용물을 보여 주는 동안에는 같은 내용을 적은 글자 줄이 빠진다.
		int shiftLines = tooltipLineCount(context, shulker);
		check(shiftLines < plainLines, "Shift 를 눌러도 셜커 상자의 내용물 글자 줄이 남아 있습니다: " + plainLines + " → " + shiftLines);
		// 검색 색인을 만드는 스레드처럼 렌더 스레드가 아닌 곳에서는 Shift 를 읽지 않고 바닐라 줄을 그대로 낸다.
		int offThreadLines = CompletableFuture.supplyAsync(() -> shulker.getTooltipLines(Item.TooltipContext.EMPTY, null, TooltipFlag.NORMAL).size()).join();
		check(offThreadLines == plainLines, "다른 스레드에서 만든 글자 줄이 Shift 없이 만든 것과 다릅니다: " + plainLines + " → " + offThreadLines);

		// 모듈을 끄면 Shift 를 눌러도 바닐라 그대로다.
		context.runOnClient(minecraft -> Modules.CONTAINER_PREVIEW.setEnabled(false));
		check(tooltipImage(context, shulker).isEmpty(), "모듈을 껐는데 미리보기가 나옵니다");
		check(tooltipLineCount(context, shulker) == plainLines, "모듈을 껐는데 셜커 상자의 글자 줄이 바뀌었습니다: " + plainLines + " → " + tooltipLineCount(context, shulker));
		context.runOnClient(minecraft -> Modules.CONTAINER_PREVIEW.setEnabled(true));

		// Shift 를 떼면 다시 바닐라 그대로다.
		input.releaseShift();
		check(tooltipImage(context, shulker).isEmpty(), "Shift 를 뗐는데 미리보기가 남아 있습니다");
		check(tooltipLineCount(context, shulker) == plainLines, "Shift 를 뗐는데 셜커 상자의 글자 줄이 돌아오지 않았습니다: " + plainLines + " → " + tooltipLineCount(context, shulker));

		// 여기부터는 화면으로 본다. 인벤토리의 첫 칸에 레드스톤 블록 7개가 든 셜커 상자를 넣고 그 칸에 커서를 올린다.
		// 앞 검사가 아이템을 남겼으면 비운다. 이미 비어 있을 때 명령어를 보내면 실패 문구만 서버 로그에 남는다.
		if (!context.computeOnClient(minecraft -> minecraft.player.getInventory().isEmpty())) {
			server.runCommand("clear @a");
			context.waitTicks(5);
		}

		server.runCommand("item replace entity @a inventory.0 with minecraft:shulker_box[container=[{slot:0,item:{id:\"minecraft:redstone_block\",count:7}}]]");
		context.waitTicks(5);
		check(context.computeOnClient(minecraft -> minecraft.player.getInventory().getItem(9).is(Items.SHULKER_BOX)), "인벤토리에 넣은 셜커 상자가 보이지 않아 비교할 수 없습니다");
		context.runOnClient(minecraft -> {
			minecraft.getToastManager().clear();
			minecraft.setScreen(new InventoryScreen(minecraft.player));
		});
		context.waitForScreen(InventoryScreen.class);
		// 인벤토리 창(176x166)은 화면 가운데에 있고, 첫 번째 인벤토리 칸은 창 안 (8, 84) 에서 시작한다. 그 칸의 가운데를 가리킨다.
		int scale = context.computeOnClient(minecraft -> (int) minecraft.getWindow().getGuiScale());
		int[] slotCenter = context.computeOnClient(minecraft -> new int[] {(minecraft.screen.width - 176) / 2 + 8 + 8, (minecraft.screen.height - 166) / 2 + 84 + 8});
		input.setCursorPos(slotCenter[0] * scale, slotCenter[1] * scale);
		context.waitTicks(3);
		// 이 실행에서 격자를 그린 적이 아직 없다. Shift 없이 커서만 올린 지금도 그려지지 않아야 한다.
		int[] before = context.computeOnClient(minecraft -> new int[] {ContainerPreviewTooltip.lastX(), ContainerPreviewTooltip.lastY()});
		check(before[0] == -1 && before[1] == -1, "Shift 를 누르지 않았는데 미리보기 격자가 그려졌습니다: " + Arrays.toString(before));

		input.holdShift();
		context.waitTicks(3);
		BufferedImage shown = readImage(context.takeScreenshot("container-preview"));
		int[] grid = context.computeOnClient(minecraft -> new int[] {ContainerPreviewTooltip.lastX(), ContainerPreviewTooltip.lastY()});
		input.releaseShift();
		context.waitTicks(3);
		BufferedImage plain = readImage(context.takeScreenshot("container-preview-off"));

		// 정리: 화면을 닫고 인벤토리를 비운다 (Shift 는 위에서 뗐고 모듈은 켜 둔 그대로다).
		context.runOnClient(minecraft -> minecraft.screen.onClose());
		context.waitFor(minecraft -> minecraft.screen == null);
		server.runCommand("clear @a");
		context.waitTicks(5);

		check(grid[0] >= 0 && grid[1] >= 0, "Shift 를 누른 채 셜커 상자에 커서를 올렸는데 미리보기 격자가 그려지지 않았습니다: " + Arrays.toString(grid));
		// 격자의 칸은 18픽셀 간격이고 아이템은 칸 안쪽 (1, 1) 에 16x16 으로 그려진다. 툴팁 배경과 칸 배경은 색이 거의 없다.
		int cell = 16 * scale;
		int first = colorfulPixels(shown, (grid[0] + 1) * scale, (grid[1] + 1) * scale, cell, cell);
		int ninth = colorfulPixels(shown, (grid[0] + 8 * 18 + 1) * scale, (grid[1] + 1) * scale, cell, cell);
		int released = colorfulPixels(plain, (grid[0] + 1) * scale, (grid[1] + 1) * scale, cell, cell);
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 컨테이너 미리보기 — 격자 위치 {}, 색 있는 픽셀: 0번 칸 {}, 8번 칸 {}, Shift 를 뗀 뒤 0번 칸 자리 {} / 글자 줄 수: 평소 {}, Shift {}",
			Arrays.toString(grid), first, ninth, released, plainLines, shiftLines);
		check(first >= cell * cell / 4, "미리보기 격자의 0번 칸에 아이템이 그려지지 않았습니다: " + first + "픽셀");
		check(ninth == 0, "비어 있는 8번 칸 자리에 그림이 있습니다: " + ninth + "픽셀");
		check(released == 0, "Shift 를 뗐는데 0번 칸 자리에 그림이 남아 있습니다: " + released + "픽셀");
	}

	/** 셜커 상자가 이 아이템의 툴팁에 넣는 내용물 글자 줄의 수. 컨테이너 미리보기가 숨기면 0 이다. 게임 스레드에서 부른다. */
	private static int shulkerContentLines(ItemStack stack) {
		List<Component> lines = new ArrayList<>();
		Blocks.SHULKER_BOX.appendHoverText(stack, Item.TooltipContext.EMPTY, lines, TooltipFlag.NORMAL);
		return lines.size();
	}

	/** slots 에 적은 칸마다 content 가 들어 있는 컨테이너 아이템을 클라이언트에서 직접 만든다. */
	private static ItemStack containerItem(Item item, ItemStack content, int... slots) {
		List<ItemStack> items = new ArrayList<>(Collections.nCopies(Arrays.stream(slots).max().orElse(-1) + 1, ItemStack.EMPTY));

		for (int slot : slots) {
			items.set(slot, content);
		}

		ItemStack stack = new ItemStack(item);
		stack.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
		return stack;
	}

	/** 렌더 스레드에서 만든 툴팁 글자 줄 수. */
	private static int tooltipLineCount(ClientGameTestContext context, ItemStack stack) {
		return context.computeOnClient(minecraft -> stack.getTooltipLines(Item.TooltipContext.EMPTY, null, TooltipFlag.NORMAL).size());
	}

	/**
	 * 체력바: 대상의 머리 위 기준점을 화면 좌표로 옮겨 HUD 단계에서 그린다.
	 * 그려진 자리는 렌더러가 알려 주는 값(lastDrawn)으로 찾고, 실제 그림은 그 자리의 스크린샷 픽셀 색으로 본다.
	 * 스크린샷은 찍을 때 한 프레임을 새로 그리므로, 찍은 직후의 lastDrawn 이 바로 그 그림에 그려진 자리다.
	 * 검사 처음에 세워 둔 주민을 쓴다. 플레이어는 블록 한가운데에서 남쪽을 보고 주민은 정확히 남쪽 3칸에 둔 채로 검사하고, 끝나면 둘 다 되돌린다.
	 */
	private static void testHealthBar(ClientGameTestContext context, TestInput input, TestServerContext server) {
		// 기본값은 새로 만든 모듈에서 본다.
		HealthBarModule fresh = new HealthBarModule();
		check(!fresh.isEnabled() && fresh.target.is("players"), "체력바는 기본으로 꺼져 있고 대상은 플레이어여야 합니다");
		check(!Modules.HEALTH_BAR.isEnabled() && Modules.HEALTH_BAR.target.is("players"), "앞 검사가 체력바를 기본 상태가 아닌 채로 두고 끝났습니다");

		double[] playerHome = context.computeOnClient(minecraft -> new double[] {
			minecraft.player.getX(), minecraft.player.getY(), minecraft.player.getZ(), minecraft.player.getYRot(), minecraft.player.getXRot()
		});
		int villagerId = context.computeOnClient(minecraft -> nearestEntity(minecraft, Villager.class).getId());
		double[] villagerHome = context.computeOnClient(minecraft -> {
			Entity villager = minecraft.level.getEntity(villagerId);
			return new double[] {villager.getX(), villager.getY(), villager.getZ()};
		});
		server.runCommand("execute as @a at @s align xz run tp @s ~0.5 ~ ~0.5 0 5");
		villagerCommand(server, "tp %s ~ ~ ~3");

		// 앞의 전투 검사가 주민을 때려 두었으면 체력을 채워 놓고 시작한다 (이미 가득일 때 보내면 실패 문구만 서버 로그에 남는다).
		if (context.computeOnClient(minecraft -> entityHealth(minecraft, villagerId)) < 20.0F) {
			villagerCommand(server, "data merge entity %s {Health:20f}");
		}

		// 다른 HUD 와 알림을 치우고, 주민이 옮긴 자리에 다 올 때까지 기다린다.
		context.runOnClient(minecraft -> {
			minecraft.getToastManager().clear();
			Modules.HUD.forEach(element -> element.setEnabled(false));
		});
		context.waitTicks(10);
		check(context.computeOnClient(minecraft -> entityHealth(minecraft, villagerId)) == 20.0F, "주민의 체력을 채우지 못해 비교할 수 없습니다");

		// 꺼져 있으면 아무것도 그리지 않고, 켜도 대상이 플레이어인 동안에는 주민에게 뜨지 않는다.
		check(healthBars(context).isEmpty(), "체력바가 꺼져 있는데 그려졌습니다: " + healthBars(context));
		context.runOnClient(minecraft -> Modules.HEALTH_BAR.setEnabled(true));
		context.waitTicks(5);
		check(healthBar(context, villagerId) == null, "대상이 플레이어인데 주민에게 체력바가 떴습니다");

		// 대상을 생물로 바꾸면 주민에게 뜬다. 체력이 가득이라 바가 오른쪽 끝까지 초록이다.
		context.runOnClient(minecraft -> Modules.HEALTH_BAR.target.set("living"));
		context.waitTicks(5);
		BufferedImage fullShot = readImage(context.takeScreenshot("health-bar"));
		HealthBarRenderer.Drawn full = healthBar(context, villagerId);
		check(full != null, "대상을 생물로 바꿨는데 주민의 체력바가 그려지지 않았습니다");
		int[] fullFill = colorAt(context, fullShot, fillCenterX(full), barCenterY(full));
		int[] fullEnd = colorAt(context, fullShot, full.barRight() - 2, barCenterY(full));
		check(exactly(full.fill(), 1.0), "체력이 가득인데 채운 비율이 1 이 아닙니다: " + full.fill());
		check(isGreen(fullFill) && isGreen(fullEnd), "체력이 가득인 체력바가 초록이 아닙니다: 채운 쪽 가운데 " + Arrays.toString(fullFill) + ", 오른쪽 끝 " + Arrays.toString(fullEnd));

		checkHealthBarPlacement(context, input, server, villagerId);

		// 체력을 깎으면(20 → 4) 채운 폭이 줄고 빨강이 된다. 가득일 때 초록이던 오른쪽 끝은 빈 바탕이 된다.
		// 맞은 직후의 붉은 기가 가신 뒤에 찍는다.
		villagerCommand(server, "damage %s 16");
		context.waitTicks(20);
		BufferedImage lowShot = readImage(context.takeScreenshot("health-bar-low"));
		HealthBarRenderer.Drawn low = healthBar(context, villagerId);
		check(low != null, "체력을 깎은 주민의 체력바가 그려지지 않았습니다");
		int[] lowFill = colorAt(context, lowShot, fillCenterX(low), barCenterY(low));
		int[] lowEnd = colorAt(context, lowShot, low.barRight() - 2, barCenterY(low));
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 체력바 — 가득: {} 채운 쪽 {} 오른쪽 끝 {} / 깎은 뒤: {} 채운 쪽 {} 오른쪽 끝 {}",
			full, Arrays.toString(fullFill), Arrays.toString(fullEnd), low, Arrays.toString(lowFill), Arrays.toString(lowEnd));
		check(Math.abs(low.fill() - 0.2) <= 0.05, "체력이 4/20 인데 채운 비율이 0.2 가 아닙니다: " + low.fill());
		check(isRed(lowFill), "체력이 적은 체력바의 채운 쪽이 빨강이 아닙니다: " + Arrays.toString(lowFill));
		check(!isGreen(lowEnd) && !isRed(lowEnd), "체력이 적은데 바의 오른쪽 끝까지 채워져 있습니다: " + Arrays.toString(lowEnd));

		checkHealthBarOverTitle(context, server, villagerId);
		checkHealthBarVisibility(context, server, villagerId);
		checkHealthBarPlayer(context, server, villagerId);

		// 여기부터는 다시 생물이 대상이다.
		context.runOnClient(minecraft -> Modules.HEALTH_BAR.target.set("living"));
		context.waitTicks(5);
		check(healthBar(context, villagerId) != null, "대상을 다시 생물로 바꿨는데 주민의 체력바가 그려지지 않습니다");
		checkHealthBarSizeSettings(context, villagerId);
		checkHealthBarMount(context, server);

		// 모듈을 끄면 그리지 않는다. 끄기 직전에는 주민에게 떠 있다.
		check(healthBar(context, villagerId) != null, "모듈을 끄기 전인데 주민의 체력바가 그려지지 않습니다");
		context.runOnClient(minecraft -> Modules.HEALTH_BAR.setEnabled(false));
		context.waitTicks(3);
		check(healthBars(context).isEmpty(), "체력바를 껐는데 그려졌습니다: " + healthBars(context));

		// 주민의 체력과 자리, 플레이어의 자리와 고개, 설정, HUD 를 원래대로 돌려놓는다.
		villagerCommand(server, "data merge entity %s {Health:20f}");
		villagerCommand(server, String.format(Locale.ROOT, "tp %%s %.6f %.6f %.6f", villagerHome[0], villagerHome[1], villagerHome[2]));
		server.runCommand(String.format(Locale.ROOT, "tp @a %.6f %.6f %.6f %.3f %.3f", playerHome[0], playerHome[1], playerHome[2], playerHome[3], playerHome[4]));
		context.runOnClient(minecraft -> {
			Modules.HEALTH_BAR.resetSettings();

			for (HudElement element : Modules.HUD) {
				element.setEnabled(defaultHudEnabled(element));
			}
		});
		context.waitTicks(10);
	}

	/**
	 * 대상이 플레이어일 때: 클라이언트에만 있는 가짜 플레이어를 세워서 체력 비율, 흡수 체력 줄, 방어도, 웅크린 상대의 32칸 제한을 확인한다.
	 * 서버는 이 플레이어를 모른다. 어떻게 끝나든 지워서 뒤 검사에 남지 않게 한다.
	 */
	private static void checkHealthBarPlayer(ClientGameTestContext context, TestServerContext server, int villagerId) {
		context.runOnClient(minecraft -> Modules.HEALTH_BAR.target.set("players"));
		int fakeId = context.computeOnClient(minecraft -> {
			RemotePlayer fake = new RemotePlayer(minecraft.level, new GameProfile(UUID.randomUUID(), "Tester"));
			// 정면 4칸, 주민과 겹치지 않게 옆(서쪽)으로 1칸.
			fake.moveTo(minecraft.player.getX() - 1.0, minecraft.player.getY(), minecraft.player.getZ() + 4.0);
			fake.setHealth(10.0F);
			// 흡수 체력은 최대 흡수 체력까지만 들어가는데 그 기본값이 0 이다. 바닐라에서는 흡수 효과가 이 값을 올린다.
			fake.getAttribute(Attributes.MAX_ABSORPTION).setBaseValue(4.0);
			fake.setAbsorptionAmount(4.0F);
			fake.getAttribute(Attributes.ARMOR).setBaseValue(12.0);
			minecraft.level.addEntity(fake);
			return fake.getId();
		});

		try {
			context.waitTicks(5);
			BufferedImage shown = readImage(context.takeScreenshot("health-bar-player"));
			HealthBarRenderer.Drawn bar = healthBar(context, fakeId);
			check(bar != null, "대상이 플레이어인데 가짜 플레이어에게 체력바가 뜨지 않습니다");
			check(healthBar(context, villagerId) == null, "대상이 플레이어인데 주민에게 체력바가 떴습니다");
			check(Math.abs(bar.fill() - 0.5) <= 0.05, "체력이 10/20 인데 채운 비율이 0.5 가 아닙니다: " + bar.fill());
			// 흡수 체력 줄은 바 맨 위의 한 줄(바 높이의 5분의 1)이다. 그 줄의 가운데와, 같은 가로 자리에서 바 가운데(체력을 채운 색)를 비교한다.
			// 체력이 절반이면 채운 색도 노랑 계열이라 색 이름만으로는 가릴 수 없다. 흡수 줄이 더 밝고 파랑이 더 많다 (255, 210, 74 / 230, 194, 41).
			double line = (bar.barBottom() - bar.barTop()) / 5.0;
			int[] absorption = colorAt(context, shown, bar.barLeft() + 2, bar.barTop() + line / 2);
			int[] filled = colorAt(context, shown, bar.barLeft() + 2, barCenterY(bar));
			float withArmor = bar.right() - bar.left();
			context.runOnClient(minecraft -> Modules.HEALTH_BAR.showArmor.set(false));
			context.waitTicks(3);
			float withoutArmor = healthBarWidth(context, fakeId);
			context.runOnClient(minecraft -> Modules.HEALTH_BAR.showArmor.reset());
			CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 플레이어의 체력바 — {} 흡수 체력 줄 {} 그 아래 채운 쪽 {} / 전체 폭: 방어도 켬 {}, 끔 {}",
				bar, Arrays.toString(absorption), Arrays.toString(filled), withArmor, withoutArmor);
			check(absorption[0] > 180 && absorption[1] > 180 && absorption[2] < 140, "흡수 체력 줄이 노랑이 아닙니다: " + Arrays.toString(absorption));
			check(absorption[2] >= filled[2] + 20, "흡수 체력 줄이 그 아래의 채운 색과 구별되지 않습니다: " + Arrays.toString(absorption) + " / " + Arrays.toString(filled));
			check(withoutArmor < withArmor - 1, "방어도를 꺼도 플레이어 체력바의 전체 폭이 줄지 않습니다: " + withArmor + " → " + withoutArmor);

			checkHealthBarOverlap(context, villagerId, fakeId);

			// 웅크린 상대: 바닐라가 이름표를 숨기는 32칸 밖에서는 표시 거리가 더 길어도 띄우지 않는다.
			// 앞 20칸, 위 30칸의 공중에 둔다 (카메라에서 약 35칸). 평지 월드라 사이에 블록이 없다.
			context.runOnClient(minecraft -> {
				Modules.HEALTH_BAR.distance.set(64.0);
				minecraft.level.getEntity(fakeId).moveTo(minecraft.player.getX(), minecraft.player.getY() + 30.0, minecraft.player.getZ() + 20.0);
			});
			context.waitTicks(5);
			// 고개를 들지 않은 동안 이 플레이어는 화면 위쪽 밖에 있다. 보이지 않으므로 그리지 않고, 올려다보면 그린다.
			HealthBarRenderer.Drawn offScreen = healthBar(context, fakeId);
			turnPlayer(context, server, 0.0, -55.0);
			boolean high = healthBar(context, fakeId) != null;
			context.runOnClient(minecraft -> minecraft.level.getEntity(fakeId).setShiftKeyDown(true));
			context.waitTicks(5);
			boolean sneaking = healthBar(context, fakeId) != null;
			context.runOnClient(minecraft -> minecraft.level.getEntity(fakeId).setShiftKeyDown(false));
			context.waitTicks(5);
			boolean standing = healthBar(context, fakeId) != null;
			turnPlayer(context, server, 0.0, 5.0);
			check(offScreen == null, "화면 위쪽 밖에 있는 플레이어의 체력바가 그려졌습니다: " + offScreen);
			check(high, "표시 거리 64칸 안(약 35칸)에 서 있는 플레이어에게 체력바가 뜨지 않습니다");
			check(!sneaking, "32칸 밖에서 웅크린 플레이어에게 체력바가 떴습니다");
			check(standing, "다시 일어선 플레이어에게 체력바가 뜨지 않습니다");
		} finally {
			context.runOnClient(minecraft -> {
				minecraft.level.removeEntity(fakeId, Entity.RemovalReason.DISCARDED);
				Modules.HEALTH_BAR.distance.reset();
				Modules.HEALTH_BAR.showArmor.reset();
			});
		}

		context.waitTicks(3);
		check(context.computeOnClient(minecraft -> minecraft.level.getEntity(fakeId)) == null, "가짜 플레이어가 지워지지 않았습니다");
	}

	/**
	 * 겹친 체력바: 가까운 것이 먼 것의 글자까지 덮어야 한다. 가짜 플레이어를 주민(3칸 앞)과 나 사이 1.5칸 앞에 세우면 그 바가 주민의 이름 줄 위에 놓인다.
	 * GUI 는 깊이 검사를 하고 그림자 있는 글자는 본 글자가 조금 앞에 그려지므로, 두 체력바를 같은 깊이에 그리면 먼 쪽의 흰 글자가 가까운 쪽의 바를 뚫고 보인다.
	 * 가까운 쪽의 바 사각형은 불투명한 어두운 바탕과 채움 색뿐이라, 제대로 덮였으면 그 안에 흰 픽셀이 없다.
	 * 주민에게는 바닐라 이름표가 없으므로, 그 자리에서 보이는 흰 글자는 우리가 그린 주민의 체력바뿐이다.
	 * 같은 사각형을 두 장면과 비교한다: 둘이 같은 깊이를 쓰게 만든 장면(흰 글자가 뚫고 보여야 한다)과 먼 쪽만 그린 장면(흰 글자가 있어야 한다).
	 * 들어올 때와 나갈 때 대상은 플레이어다.
	 */
	private static void checkHealthBarOverlap(ClientGameTestContext context, int villagerId, int fakeId) {
		context.runOnClient(minecraft -> {
			minecraft.level.getEntity(fakeId).moveTo(minecraft.player.getX(), minecraft.player.getY(), minecraft.player.getZ() + 1.5);
			Modules.HEALTH_BAR.target.set("living");
		});
		context.waitTicks(5);
		BufferedImage both = readImage(context.takeScreenshot("health-bar-overlap"));
		HealthBarRenderer.Drawn near = healthBar(context, fakeId);
		HealthBarRenderer.Drawn far = healthBar(context, villagerId);

		// 대조 1: 두 체력바가 같은 깊이를 쓰면 먼 쪽의 글자가 뚫고 보이고, 아래의 픽셀 검사가 그것을 잡아낸다.
		// 깊이를 따로 받는 체력바는 MAX_LAYERS 개까지라서, 그만큼의 대상을 더 가까이에 두면 가장 먼 둘(주민과 가짜 플레이어)이 맨 뒤 깊이를 같이 쓴다.
		// 클라이언트에만 있는 돼지를 머리 위 20칸에 겹쳐 둔다. 카메라 앞쪽으로는 약 0.9칸이라 둘보다 가깝고, 화면에서는 위쪽 밖이라 장면을 가리지 않는다
		// (화면 밖이라 그려지지는 않지만 깊이는 하나씩 받는다).
		List<Integer> crowd = context.computeOnClient(minecraft -> {
			List<Integer> ids = new ArrayList<>();

			for (int index = 0; index < HealthBarRenderer.MAX_LAYERS; index++) {
				Pig pig = new Pig(EntityType.PIG, minecraft.level);
				pig.setSilent(true);
				pig.moveTo(minecraft.player.getX(), minecraft.player.getY() + 20.0, minecraft.player.getZ() + 2.6);
				minecraft.level.addEntity(pig);
				ids.add(pig.getId());
			}

			return ids;
		});
		BufferedImage sameDepth;

		try {
			context.waitTicks(5);
			sameDepth = readImage(context.takeScreenshot("health-bar-overlap-same-depth"));
		} finally {
			context.runOnClient(minecraft -> crowd.forEach(id -> minecraft.level.removeEntity(id, Entity.RemovalReason.DISCARDED)));
		}

		// 대조 2: 가까운 쪽을 등 뒤로 치우면 먼 쪽(주민)만 남는다. 같은 자리에 먼 쪽의 흰 글자가 실제로 있는지 본다.
		context.runOnClient(minecraft -> minecraft.level.getEntity(fakeId).moveTo(minecraft.player.getX(), minecraft.player.getY(), minecraft.player.getZ() - 3.0));
		context.waitTicks(5);
		BufferedImage farOnly = readImage(context.takeScreenshot("health-bar-overlap-far-only"));
		List<HealthBarRenderer.Drawn> remaining = healthBars(context);
		context.runOnClient(minecraft -> Modules.HEALTH_BAR.target.set("players"));
		check(near != null && far != null, "겹쳐 세운 플레이어와 주민의 체력바가 둘 다 그려지지 않았습니다: 플레이어 " + near + ", 주민 " + far);

		// 가까운 쪽의 바 사각형에서 가장자리 1픽셀을 뺀 안쪽 (GUI 좌표: x, y, 너비, 높이).
		int left = Mth.ceil(near.barLeft() + 1);
		int top = Mth.ceil(near.barTop() + 1);
		int[] inside = {left, top, Mth.floor(near.barRight() - 1) - left, Mth.floor(near.barBottom() - 1) - top};
		int uncovered = whitePixels(context, farOnly, inside);
		int bleeding = whitePixels(context, sameDepth, inside);
		int covered = whitePixels(context, both, inside);
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겹친 체력바 — 가까운 것 {} / 먼 것 {} / 가까운 바 사각형 안쪽 {} 의 흰 픽셀: 먼 것만 그렸을 때 {}, 둘이 같은 깊이를 쓸 때 {}, 둘 다 제 깊이에 그렸을 때 {} / 돼지를 지운 뒤 그린 체력바 {}개",
			near, far, Arrays.toString(inside), uncovered, bleeding, covered, remaining.size());
		check(remaining.stream().noneMatch(drawn -> drawn.entityId() == fakeId || crowd.contains(drawn.entityId())),
			"등 뒤로 옮긴 플레이어나 지운 돼지의 체력바가 아직 그려져서 비교할 수 없습니다: " + remaining.size() + "개");
		check(uncovered >= 50, "먼 체력바의 글자가 가까운 체력바의 바 자리에 걸치지 않아 비교할 수 없습니다: 흰 픽셀 " + uncovered + "개");
		check(bleeding >= 50, "같은 깊이를 쓰는 두 체력바에서 먼 쪽의 글자가 뚫고 보이지 않습니다. 이 픽셀 검사로는 그 경우를 잡아낼 수 없습니다: 흰 픽셀 " + bleeding + "개");
		check(covered == 0, "먼 체력바의 글자가 가까운 체력바의 바를 뚫고 보입니다: 흰 픽셀 " + covered + "개");
	}

	/**
	 * 내가 탄 엔티티에는 띄우지 않는다. 기준점이 카메라 바로 아래에 놓여서, 띄우면 화면을 덮을 만큼 크게 그려진다.
	 * 돼지를 새로 소환해서 타고 똑바로 내려다본다. 그러면 기준점이 카메라 바로 앞 0.5칸이다. 그만큼 가까우면 타지 않았어도 그리지 않으므로,
	 * 높이 조정으로 1칸 더 내려 1.5칸 앞에 둔다. 타고 있다는 것 말고는 그리지 않을 이유가 없다.
	 * 끝나면 돼지를 없앤다.
	 */
	private static void checkHealthBarMount(ClientGameTestContext context, TestServerContext server) {
		String pig = "@e[type=minecraft:pig,tag=cafeteria_mount,limit=1]";
		double[] home = context.computeOnClient(minecraft -> new double[] {minecraft.player.getX(), minecraft.player.getY(), minecraft.player.getZ()});
		// 앞 오른쪽 가까이에 세운다. 검사 처음에 세워 둔 돼지보다 가까워서 "가장 가까운 돼지"가 이 돼지다. 없앨 때 고기를 떨어뜨리지 않게 해 둔다.
		server.runCommand("execute as @a at @s run summon minecraft:pig ~-2 ~ ~2 {NoAI:1b,Silent:1b,DeathLootTable:\"minecraft:empty\",Tags:[\"cafeteria_mount\"]}");
		context.waitTicks(10);
		int pigId = context.computeOnClient(minecraft -> nearestEntity(minecraft, Pig.class).getId());
		boolean before = healthBar(context, pigId) != null;

		// 탄 채로 tp 하면 내려지므로 고개는 rotate 로 돌린다.
		server.runCommand("execute as @a run ride @s mount " + pig);
		server.runCommand("execute as @a run rotate @s 0 90");
		context.runOnClient(minecraft -> Modules.HEALTH_BAR.offset.set(-1.0));
		context.waitTicks(10);
		boolean riding = context.computeOnClient(minecraft -> minecraft.player.getVehicle() != null && minecraft.player.getVehicle().getId() == pigId);
		double depth = expectedHealthBarPoint(context, pigId, 1.0, -1.0)[2];
		HealthBarRenderer.Drawn mounted = healthBar(context, pigId);
		context.runOnClient(minecraft -> Modules.HEALTH_BAR.offset.reset());

		server.runCommand("execute as @a run ride @s dismount");
		server.runCommand(String.format(Locale.ROOT, "tp @a %.6f %.6f %.6f 0 5", home[0], home[1], home[2]));
		context.waitTicks(10);
		boolean after = healthBar(context, pigId) != null;

		// 돼지는 보이지 않는 곳(월드 아래)으로 옮긴 뒤 없앤다. 쓰러지는 모습과 연기 입자가 화면에 남지 않는다.
		server.runCommand("execute as " + pig + " at @s run tp @s ~ -200 ~");
		server.runCommand("kill " + pig);
		context.waitTicks(30);

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 탄 돼지의 체력바 — 타기 전 {}, 탄 채로 내려다볼 때 {} (기준점까지 카메라 앞으로 {}칸), 내린 뒤 {}", before, mounted, depth, after);
		check(before, "소환한 돼지에게 체력바가 뜨지 않아 비교할 수 없습니다");
		check(riding, "돼지에 타지 못해 비교할 수 없습니다");
		check(depth > 1.0, "탄 돼지의 기준점이 카메라 앞 1칸보다 멀리 있지 않아 비교할 수 없습니다: " + depth);
		check(mounted == null, "내가 탄 돼지에게 체력바가 그려졌습니다: " + mounted);
		check(after, "돼지에서 내렸는데 체력바가 다시 뜨지 않습니다");
		check(context.computeOnClient(minecraft -> minecraft.level.getEntity(pigId)) == null, "검사에 쓴 돼지가 지워지지 않았습니다");
	}

	/** 휠 한 칸에 카드 한 줄이 움직이고, 스크롤 막대를 끌면 그만큼 움직이며 양 끝에서 멈춘다. 목록 밖의 카드는 그리지 않는다. Ctrl+F 는 검색칸으로 간다. */
	private static void testMenuScrolling(ClientGameTestContext context, TestInput input) {
		CafeteriaScreen.forgetPlace();
		context.setScreen(() -> new CafeteriaScreen(null));
		int first = context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.screen).cardY(0));
		context.runOnClient(minecraft -> minecraft.screen.mouseScrolled(100, 100, 0, -1));
		check(context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.screen).cardY(0)) == first - 39 && CafeteriaScreen.WHEEL_STEP == 39, "휠 한 칸에 카드 한 줄(39)이 움직이지 않았습니다");
		context.takeScreenshot("menu-scroll-bar");
		int[] drawn = context.computeOnClient(minecraft -> {
			CafeteriaScreen screen = (CafeteriaScreen) minecraft.screen;
			int visible = 0;

			for (int i = 0; i < screen.cardCount(); i++) {
				visible += screen.cardY(i) + 35 > screen.listTop() && screen.cardY(i) < screen.listBottom() ? 1 : 0;
			}

			return new int[] {screen.renderedCards(), visible, screen.cardCount()};
		});
		check(drawn[0] == drawn[1] && drawn[1] < drawn[2], "목록 밖의 카드도 그렸습니다: 그린 카드 " + drawn[0] + ", 보이는 카드 " + drawn[1] + ", 모든 카드 " + drawn[2]);

		// 막대: 누를 수 있는 폭은 8, 누른 채 끌면 막대가 커서를 그대로 따라온다.
		int[] bar = context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.screen).scrollBar());
		check(bar[2] >= 5 && bar[3] >= 12, "스크롤 막대가 너무 작습니다: " + Arrays.toString(bar));
		dragAt(context, bar[0] + 2, bar[1] + bar[3] / 2.0, 0, 20);
		int[] moved = context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.screen).scrollBar());
		check(Math.abs(moved[1] - bar[1] - 20) <= 1, "스크롤 막대를 20 만큼 끌었는데 막대가 " + (moved[1] - bar[1]) + " 만큼 움직였습니다");
		dragAt(context, moved[0] + 2, moved[1] + 4, 0, 500);
		int last = Modules.ALL.size() - 1;
		int[] end = context.computeOnClient(minecraft -> new int[] {((CafeteriaScreen) minecraft.screen).cardY(last) + 35, ((CafeteriaScreen) minecraft.screen).listBottom()});
		check(end[0] <= end[1] && end[0] >= end[1] - 10, "스크롤 막대를 끝까지 내렸는데 마지막 카드가 목록 아래 끝에 있지 않습니다: " + Arrays.toString(end));
		int[] low = context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.screen).scrollBar());
		dragAt(context, low[0] + 2, low[1] + 4, 0, -500);
		check(context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.screen).scroll()) == 0, "스크롤 막대를 맨 위로 끌었는데 맨 위가 아닙니다");
		// 막대를 놓은 뒤의 끌기는 목록을 움직이지 않는다.
		context.runOnClient(minecraft -> minecraft.screen.mouseDragged(low[0] + 2, low[1], 0, 0, 30));
		check(context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.screen).scroll()) == 0, "스크롤 막대를 놓았는데 목록이 따라 움직입니다");
		// 막대 밖의 길(트랙)을 누르면 막대가 그 자리로 온다.
		clickAt(context, low[0] + 2, low[1]);
		check(context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.screen).scroll()) > 0, "스크롤 막대의 길을 눌렀는데 움직이지 않았습니다");

		input.holdControl();
		input.pressKey(GLFW.GLFW_KEY_F);
		input.releaseControl();
		check(context.computeOnClient(minecraft -> minecraft.screen.getFocused() instanceof net.minecraft.client.gui.components.EditBox), "Ctrl+F 를 눌렀는데 검색칸에 초점이 가지 않았습니다");
		input.typeChars("zoom");
		check(context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.screen).cardModule(0)) == Modules.ZOOM, "Ctrl+F 뒤에 친 글자가 검색칸에 들어가지 않았습니다");
		context.setScreen(() -> null);
		CafeteriaScreen.forgetPlace();
	}

	/** 숫자 설정은 휠 한 칸과 방향키 한 번에 한 단위, Shift+방향키로 열 단위 움직인다. 크기는 % 로 적는다. 제목 줄의 스위치는 휠을 받지 않는다. */
	private static void testSettingWheelAndArrows(ClientGameTestContext context, TestInput input) {
		Map<NumberSetting, Module> sliders = new java.util.LinkedHashMap<>();
		sliders.put(Modules.ZOOM.factor, Modules.ZOOM);
		sliders.put(Modules.FPS.scale, Modules.FPS);
		sliders.put(Modules.HEALTH_BAR.offset, Modules.HEALTH_BAR);
		Map<NumberSetting, Double> steps = Map.of(Modules.ZOOM.factor, 0.5, Modules.FPS.scale, 0.01, Modules.HEALTH_BAR.offset, 0.05);

		// 세부 화면은 한 줄에 설정 하나라 기본 GUI 에서는 넘치는 화면이 많다. 넉넉한 GUI 에서 잰다 (넘치는 화면도 그대로 잰다).
		int[] fitted = {0};
		PairHelpers.withGuiSize(context, input, 640, 480, () -> {
			for (NumberSetting setting : sliders.keySet()) {
				context.setScreen(() -> new ModuleSettingsScreen(null, sliders.get(setting)));
				double start = setting.defaultValue();
				double step = steps.get(setting);
				context.runOnClient(minecraft -> {
					AbstractWidget widget = ((ModuleSettingsScreen) minecraft.screen).settingWidget(setting.id());
					minecraft.screen.mouseScrolled(widget.getX() + 20, widget.getY() + 10, 0, -1);
				});
				// 본문이 넘쳐 구르는 화면이면 휠은 화면을 굴리고 값은 그대로다 (PanelScreen#wheel). 넘치지 않으면 한 단위 움직인다.
				boolean fits = context.computeOnClient(minecraft -> ((io.github.lhj080902.cafeteria.gui.PanelScreen) io.github.lhj080902.cafeteria.compat.Game.screen()).contentHeight()
					<= ((io.github.lhj080902.cafeteria.gui.PanelScreen) io.github.lhj080902.cafeteria.compat.Game.screen()).bodyBounds()[3]);
				fitted[0] += fits ? 1 : 0;
				check(Math.abs(setting.get() - (fits ? start - step : start)) < 1.0E-9, setting.id() + (fits ? ": 휠 한 칸에 " : ": 본문이 구르는데 휠 한 칸에 ") + start + " → " + setting.get() + " (한 단위 " + step + ")");
				context.runOnClient(minecraft -> {
					AbstractWidget widget = ((ModuleSettingsScreen) minecraft.screen).settingWidget(setting.id());
					minecraft.screen.mouseScrolled(widget.getX() + 20, widget.getY() + 10, 0, 1);
					minecraft.screen.setFocused(widget);
				});
				check(Math.abs(setting.get() - start) < 1.0E-9, setting.id() + ": 휠을 되돌렸는데 " + setting.get() + " 입니다");
				input.pressKey(GLFW.GLFW_KEY_LEFT);
				check(Math.abs(setting.get() - (start - step)) < 1.0E-9, setting.id() + ": 왼쪽 방향키 한 번에 " + start + " → " + setting.get() + " (한 단위 " + step + ")");
				input.pressKey(GLFW.GLFW_KEY_RIGHT);
				input.holdShift();
				input.pressKey(GLFW.GLFW_KEY_RIGHT);
				input.releaseShift();
				check(Math.abs(setting.get() - (start + step * 10)) < 1.0E-9, setting.id() + ": Shift+오른쪽 방향키가 열 단위가 아닙니다: " + start + " → " + setting.get());
				String shown = context.computeOnClient(minecraft -> ((ModuleSettingsScreen) minecraft.screen).settingWidget(setting.id()).getMessage().getString());
				check(shown.endsWith(setting.format()), setting.id() + ": 슬라이더의 글이 값과 다릅니다: " + shown);
				context.runOnClient(minecraft -> setting.reset());
			}
		});
		check(fitted[0] > 0, "넘치지 않는 세부 화면이 없어서 슬라이더의 휠을 재지 못했습니다");

		check(Modules.FPS.scale.format().equals("100%") && Modules.HEALTH_BAR.scale.format().equals("100%") && Modules.ZOOM.factor.format().equals("4.0x"),
			"크기는 % 로, 배율은 x 로 적어야 합니다: " + Modules.FPS.scale.format() + ", " + Modules.HEALTH_BAR.scale.format() + ", " + Modules.ZOOM.factor.format());

		// 손잡이는 값 글자의 아래 줄에 있어서 글자를 가리지 않는다: 값이 처음이든 끝이든 손잡이 자리의 글자 줄에는 손잡이(흰색)가 없고, 그 아래에는 있다.
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.ZOOM));
		input.setCursorPos(2, 2);
		int[] slider = context.computeOnClient(minecraft -> {
			AbstractWidget widget = ((ModuleSettingsScreen) io.github.lhj080902.cafeteria.compat.Game.screen()).settingWidget(Modules.ZOOM.factor.id());
			return new int[] {widget.getX(), widget.getY(), widget.getWidth()};
		});

		for (double value : new double[] {Modules.ZOOM.factor.min(), Modules.ZOOM.factor.max()}) {
			context.runOnClient(minecraft -> Modules.ZOOM.factor.set(value));
			context.setScreen(() -> new ModuleSettingsScreen(null, Modules.ZOOM));
			BufferedImage image = readImage(context.takeScreenshot("settings-slider-" + (int) value));
			int handle = value == Modules.ZOOM.factor.min() ? slider[0] + 4 : slider[0] + slider[2] - 4;
			int below = pixelsOf(context, image, new int[] {handle - 1, slider[1] + 14, 2, 4}, 0xFFFFFF);
			int onText = pixelsOf(context, image, new int[] {handle - 2, slider[1] + 2, 4, 11}, 0xFFFFFF);
			check(below > 0 && onText == 0, "슬라이더의 손잡이가 값 글자 줄 아래에 있지 않습니다 (" + value + "): 아래 " + below + "픽셀, 글자 줄 " + onText + "픽셀");
		}

		context.runOnClient(minecraft -> Modules.ZOOM.factor.reset());

		// 켜고 끄는 스위치는 화면을 굴리다가 바뀌면 안 된다.
		boolean on = Modules.ZOOM.isSwitchedOn();
		context.runOnClient(minecraft -> {
			AbstractWidget enabled = ((ModuleSettingsScreen) minecraft.screen).enabledButton();
			minecraft.screen.mouseScrolled(enabled.getX() + 5, enabled.getY() + 5, 0, 1);
		});
		check(Modules.ZOOM.isSwitchedOn() == on, "제목 줄의 스위치가 휠로 바뀌었습니다");
		context.setScreen(() -> null);
	}

	/**
	 * 줌의 기본 키(C)는 크리에이티브에서만 쓰는 바닐라 "핫바 저장" 키와 같다. 처음부터 빨갛게 보이지 않게 이 쌍은 알리지 않는다 (다른 키와 겹치면 알린다: testModuleKeyButton).
	 * 키가 있어야 일하는 모듈(겉날개 스왑, 줌 등)이 켜져 있는데 키가 없으면 카드에 노란 "키 없음".
	 */
	private static void testKeyWarnings(ClientGameTestContext context) {
		String label = context.computeOnClient(minecraft -> Component.translatable("cafeteria.screen.key", "").getString());
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.ZOOM));
		check(context.computeOnClient(minecraft -> minecraft.options.keySaveHotbarActivator.same(CafeteriaClient.zoomKey)), "줌과 핫바 저장의 기본 키가 같지 않아 이 검사가 뜻이 없습니다");
		check(keyButtonText(context, label).equals(label + "C"), "줌 키가 핫바 저장과 겹친다고 빨갛게 나옵니다: " + keyButtonText(context, label));

		String noKey = context.computeOnClient(minecraft -> Component.translatable("cafeteria.macro.no_key").getString());
		check(Modules.ELYTRA_SWAP.isSwitchedOn() && CafeteriaClient.elytraSwapKey.isUnbound(), "겉날개 스왑은 기본으로 켜져 있고 키가 없어야 합니다");
		context.getInput().setCursorPos(2, 2);
		int[] card = openMenuAt(context, Modules.ELYTRA_SWAP);
		String note = cardNote(context, Modules.ELYTRA_SWAP);
		check(note.equals(noKey), "키가 없어 일하지 않는 겉날개 스왑의 카드에 \"" + noKey + "\" 이(가) 없습니다: " + note);
		int yellow = pixelsOf(context, readImage(context.takeScreenshot("menu-no-key")), new int[] {card[0] + 8, card[1] + 21, 60, 10}, 0xFFFF55);
		check(yellow > 20, "\"" + noKey + "\" 이(가) 노란색이 아닙니다: " + yellow + "픽셀");

		// 카드의 스위치로 끄면 바로 설명으로 바뀌고, 다시 켜면 다시 나온다. 키를 정해도 설명이 나온다.
		String description = context.computeOnClient(minecraft -> Modules.ELYTRA_SWAP.description().getString());
		clickAt(context, card[2], card[1] + 12);
		String off = cardNote(context, Modules.ELYTRA_SWAP);
		clickAt(context, card[2], card[1] + 12);
		check(Modules.ELYTRA_SWAP.isSwitchedOn() && cardNote(context, Modules.ELYTRA_SWAP).equals(noKey), "카드의 스위치로 겉날개 스왑을 다시 켰는데 \"" + noKey + "\" 이(가) 나오지 않습니다: " + cardNote(context, Modules.ELYTRA_SWAP));
		context.runOnClient(minecraft -> CafeteriaClient.elytraSwapKey.setKey(InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_F9)));
		openMenuAt(context, Modules.ELYTRA_SWAP);
		String keyed = cardNote(context, Modules.ELYTRA_SWAP);
		context.runOnClient(minecraft -> CafeteriaClient.elytraSwapKey.setKey(InputConstants.UNKNOWN));
		check(description.startsWith(keyed.replace("…", "")) && description.startsWith(off.replace("…", "")), "키가 있거나 꺼진 겉날개 스왑의 카드에 설명이 없습니다: " + keyed + " / " + off);

		// 키를 누르는 동안 일하는 줌도 키를 비우면 같다. 켜져 있기만 하면 일하는 히트박스는 키가 없어도 설명 그대로다.
		boolean hitbox = Modules.HITBOX.isSwitchedOn();
		context.runOnClient(minecraft -> {
			CafeteriaClient.zoomKey.setKey(InputConstants.UNKNOWN);
			Modules.HITBOX.setEnabled(true);
		});
		openMenuAt(context, Modules.ZOOM);
		String zoomNote = cardNote(context, Modules.ZOOM);
		String hitboxNote = cardNote(context, Modules.HITBOX);
		context.runOnClient(minecraft -> {
			CafeteriaClient.zoomKey.setKey(CafeteriaClient.zoomKey.getDefaultKey());
			Modules.HITBOX.setEnabled(hitbox);
		});
		check(zoomNote.equals(noKey) && !hitboxNote.equals(noKey) && CafeteriaClient.hitboxKey.isUnbound(), "키를 비운 줌의 카드에는 \"" + noKey + "\", 키가 없는 히트박스의 카드에는 설명이 있어야 합니다: " + zoomNote + " / " + hitboxNote);
		context.setScreen(() -> null);
	}

	/** 매크로 화면도 세부 화면과 같은 패널을 쓴다: 어느 크기에서도 위젯과 도움말이 패널 안에 있고, 줄이 넘치면 스크롤 막대로 마지막 줄까지 간다. */
	private static void testMacroPanel(ClientGameTestContext context, TestInput input) {
		MacroModule.Macro[] macros = new MacroModule.Macro[MacroModule.MAX_MACROS];
		Arrays.setAll(macros, i -> new MacroModule.Macro(GLFW.GLFW_KEY_UNKNOWN, "매크로 " + (i + 1)));

		for (int[] size : new int[][] {{640, 360}, {427, 240}, {320, 240}, {320, 180}}) {
			withGuiSize(context, input, size[0], size[1], () -> {
				String where = "GUI " + size[0] + "x" + size[1] + " 매크로 화면";
				setMacros(context);
				context.setScreen(() -> new MacroScreen(null));
				checkPanelLayout(context, where + " (빈 목록)", size);
				setMacros(context, macros);
				context.setScreen(() -> new MacroScreen(null));
				int[] panel = checkPanelLayout(context, where, size);
				buttonBox(context, "cafeteria.macro.add");
				buttonBox(context, "gui.done");
				check(shownMacros(context).contains("매크로 1") && !shownMacros(context).contains("매크로 20"), where + ": 처음 보이는 줄이 다릅니다: " + shownMacros(context));
				input.setCursorPos(2, 2);
				BufferedImage image = readImage(context.takeScreenshot("macro-panel-" + size[0] + "x" + size[1]));
				int[] row = context.computeOnClient(minecraft -> new int[] {firstEditBox(minecraft).getY()});
				int bar = rgbAt(context, image, panel[0] + panel[2] - 4, row[0] + 2);
				check(near(bar, Palette.ACCENT & 0xFFFFFF, 2), where + ": 줄이 넘치는데 스크롤 막대가 없습니다: " + Integer.toHexString(bar));
				context.runOnClient(minecraft -> minecraft.screen.mouseScrolled(panel[0] + panel[2] / 2.0, panel[1] + panel[3] / 2.0, 0, -50));
				check(shownMacros(context).contains("매크로 20"), where + ": 끝까지 굴렸는데 마지막 매크로가 보이지 않습니다: " + shownMacros(context));
				context.setScreen(() -> null);
			});
		}

		setMacros(context);
	}

	/** 새 버튼 모양은 Cafeteria 화면에만 있다. 바닐라 화면(설정)의 버튼은 리소스의 그림 그대로다. */
	private static void testVanillaButtonsUnchanged(ClientGameTestContext context) {
		context.getInput().setCursorPos(2, 2);
		context.setScreen(() -> new net.minecraft.client.gui.screens.options.OptionsScreen(null, Minecraft.getInstance().options));
		int[] vanilla = buttonBox(context, "gui.done");
		BufferedImage options = readImage(context.takeScreenshot("vanilla-options"));
		// 이 그림은 회색조 PNG 라 ImageIO 로 읽으면 감마가 바뀐다 (AAAAAA → D5D5D5). 게임이 쓰는 NativeImage 로 읽는다.
		int[] sprite = context.computeOnClient(minecraft -> {
			try (var stream = minecraft.getResourceManager().open(net.minecraft.resources.ResourceLocation.withDefaultNamespace("textures/gui/sprites/widget/button.png"));
				var image = com.mojang.blaze3d.platform.NativeImage.read(stream)) {
				return new int[] {image.getPixel(0, 0), image.getPixel(1, 1), image.getPixel(2, 2)};
			} catch (java.io.IOException e) {
				throw new AssertionError("바닐라 버튼 그림을 읽을 수 없습니다", e);
			}
		});

		for (int i = 0; i < 3; i++) {
			int expected = sprite[i] & 0xFFFFFF;
			int actual = rgbAt(context, options, vanilla[0] + i, vanilla[1] + i);
			check(near(actual, expected, 2), "바닐라 화면의 버튼 모양이 달라졌습니다 (" + i + "): " + Integer.toHexString(actual) + " (그림 " + Integer.toHexString(expected) + ")");
		}

		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.ZOOM));
		int[] done = buttonBox(context, "gui.done");
		BufferedImage panel = readImage(context.takeScreenshot("settings-panel-buttons"));
		int corner = rgbAt(context, panel, done[0], done[1]);
		check(near(corner, 0x2A2A2A, 2), "세부 화면의 버튼이 Cafeteria 모양이 아닙니다: " + Integer.toHexString(corner));
		context.setScreen(() -> null);
	}

	/**
	 * FastPack 의 "마지막 서버 팩" 기록 파일과, 미리 불러오다 게임이 죽는 일이 되풀이되지 않게 막는 표지 파일.
	 * 실행 폴더 아래에 만든 임시 폴더에서만 읽고 쓴다. 설정 폴더에 있는 진짜 기록은 건드리지 않는다.
	 */
	private static void testFastPackState(ClientGameTestContext context) {
		Path dir = context.computeOnClient(minecraft -> minecraft.gameDirectory.toPath().resolve("cafeteria-test-fastpack-state").toAbsolutePath().normalize());
		Path record = dir.resolve("fastpack-lastpack.properties");
		Path marker = dir.resolve("cafeteria-fastpack-loading");
		Path seconds = dir.resolve("cafeteria-fastpack-seconds");
		Path realRecord = FabricLoader.getInstance().getConfigDir().resolve("fastpack-lastpack.properties");
		Path realMarker = FabricLoader.getInstance().getConfigDir().resolve("cafeteria-fastpack-loading");
		// 기록에 적힌 경로는 게임이 받은 서버 팩을 두는 곳(게임 폴더의 downloads) 아래여야 받아들여진다. 경로만 쓰고 파일은 만들지 않는다.
		Path downloads = context.computeOnClient(minecraft -> minecraft.gameDirectory.toPath().resolve("downloads").toAbsolutePath().normalize());
		UUID firstId = UUID.fromString("0e1f2a3b-4c5d-4e6f-8a9b-0c1d2e3f4a5b");
		UUID secondId = UUID.fromString("5b4a3f2e-1d0c-4b9a-8f6e-5d4c3b2a1f0e");
		// 주소의 ':' 는 기록 파일 형식에서 따로 적어야 하는 글자다. 그런 글자와 빈칸이 든 경로가 그대로 되돌아오는지도 본다.
		FastPackState.Saved saved = new FastPackState.Saved("pack.example.org:25565", List.of(
			new FastPackState.Entry(firstId, downloads.resolve("cafeteria-test-fastpack-state").resolve("pack-one")),
			new FastPackState.Entry(secondId, downloads.resolve("cafeteria-test-fastpack-state").resolve("pack two"))));

		try {
			byte[] realRecordBefore = Files.exists(realRecord) ? Files.readAllBytes(realRecord) : null;
			boolean realMarkerBefore = Files.exists(realMarker);
			Files.createDirectories(dir);
			// 지난 실행이 도중에 실패해서 남긴 것이 있으면 치우고 시작한다.
			Files.deleteIfExists(record);
			Files.deleteIfExists(marker);
			Files.deleteIfExists(seconds);

			// 기록이 없을 때: 돌려줄 것이 없고 표지도 만들지 않는다.
			check(FastPackState.load(dir) == null, "기록이 없는데 마지막 서버 팩을 돌려줍니다");
			check(!Files.exists(marker), "기록이 없는데 미리 불러오기 표지를 만들었습니다");

			FastPackState.save(dir, saved);
			check(Files.isRegularFile(record), "저장했는데 기록 파일이 없습니다: " + record);

			// 적용에 걸린 시간을 모르거나(이전 버전이 남긴 기록) 20초가 넘으면 돌려주지 않는다. 미리 불러오면 게임이 그만큼 늦게 켜진다.
			// 다음에 빨라지면 쓸 수 있게 기록은 그대로 두고, 불러오지 않으므로 표지도 만들지 않는다.
			byte[] written = Files.readAllBytes(record);
			check(FastPackState.load(dir) == null && !Files.exists(marker), "적용에 걸린 시간을 모르는데 마지막 서버 팩을 돌려주거나 표지를 만듭니다");

			for (String value : List.of("20.1", "43", "abc", "", "-1", "NaN", "8,4")) {
				Files.writeString(seconds, value);
				check(FastPackState.load(dir) == null && !Files.exists(marker), "적용에 걸린 시간이 \"" + value + "\" 인데 마지막 서버 팩을 돌려주거나 표지를 만듭니다");
			}

			check(Arrays.equals(written, Files.readAllBytes(record)), "미리 불러오지 않았을 뿐인데 기록이 바뀌었습니다");

			for (String value : List.of("20.0", "0.3\n")) {
				Files.writeString(seconds, value);
				check(saved.equals(FastPackState.load(dir)), "적용에 걸린 시간이 " + value.trim() + "초인데 마지막 서버 팩을 돌려주지 않습니다");
				FastPackState.startupFinished(dir);
			}

			// 소수점을 쉼표로 쓰는 나라에서도 점으로 적어야 다시 읽을 수 있다.
			Locale locale = Locale.getDefault();
			Locale.setDefault(Locale.GERMANY);

			try {
				FastPackState.saveSeconds(dir, 8.42);
			} finally {
				Locale.setDefault(locale);
			}

			check("8.4".equals(Files.readString(seconds).trim()), "적용에 걸린 시간 8.42초를 \"" + Files.readString(seconds).trim() + "\" 로 적었습니다");

			// 적지 못하면 로그만 남긴다. 자바의 파일 오류 글에는 PC 의 경로가 들어 있으므로 오류의 종류만 적어야 한다.
			FastPackState.saveSeconds(dir.resolve("cafeteria-test-missing-folder"), 8.42);
			String log = new String(Files.readAllBytes(FabricLoader.getInstance().getGameDir().resolve("logs").resolve("latest.log")), StandardCharsets.UTF_8);
			check(log.contains("서버 리소스팩을 적용하는 데 걸린 시간을 적지 못했습니다"), "적용에 걸린 시간을 적지 못했는데 로그에 남지 않았습니다");
			check(!log.contains("cafeteria-test-missing-folder"), "적용에 걸린 시간을 적지 못했다는 로그에 PC 의 경로가 들어 있습니다");

			// 저장한 것을 그대로 돌려주고, 돌려주면서 표지를 남긴다. 게임이 다 켜지면 표지를 지운다 (기록은 그대로).
			FastPackState.Saved loaded = FastPackState.load(dir);
			check(saved.equals(loaded), "저장한 마지막 서버 팩과 불러온 것이 다릅니다: 저장 " + saved + ", 불러옴 " + loaded);
			check(Files.exists(marker), "기록을 돌려줬는데 미리 불러오기 표지가 없습니다");
			FastPackState.startupFinished(dir);
			check(!Files.exists(marker), "게임이 다 켜졌다고 알렸는데 표지가 남아 있습니다");
			check(Files.isRegularFile(record), "게임이 다 켜졌다고 알렸더니 기록 파일까지 지워졌습니다");

			// 표지가 남은 채로(지난번에 미리 불러오다 게임이 끝까지 켜지지 못했다) 다시 읽으면: 돌려주지 않고 기록과 표지를 둘 다 지운다.
			check(saved.equals(FastPackState.load(dir)) && Files.exists(marker), "두 번째로 읽을 때 기록을 돌려주지 않았거나 표지를 남기지 않았습니다");
			check(FastPackState.load(dir) == null, "표지가 남아 있는데 마지막 서버 팩을 돌려줍니다 (게임이 켜지다 죽는 일이 되풀이됩니다)");
			check(!Files.exists(record) && !Files.exists(marker), "표지가 남아 있던 뒤에 기록이나 표지가 지워지지 않았습니다: 기록 " + Files.exists(record) + ", 표지 " + Files.exists(marker));
			check(FastPackState.load(dir) == null && !Files.exists(marker), "기록을 지운 다음에도 무언가를 돌려주거나 표지를 만듭니다");

			// 지우기는 기록을 지운다. 지울 것이 없어도 문제없다.
			FastPackState.save(dir, saved);
			check(Files.isRegularFile(record), "다시 저장했는데 기록 파일이 없습니다");
			FastPackState.clear(dir);
			check(!Files.exists(record), "지웠는데 기록 파일이 남아 있습니다");
			FastPackState.clear(dir);
			FastPackState.startupFinished(dir);

			// 받은 팩 폴더 밖을 가리키는 기록은 없는 것으로 본다 (손으로 고친 기록이 아무 파일이나 팩으로 올리지 못하게). 표지도 만들지 않는다.
			// 팩 하나만 밖을 가리켜도, 폴더 안에서 시작해 ".." 로 빠져나가는 경로여도 마찬가지다.
			List<Path> outside = List.of(dir.resolve("pack-outside"), downloads.resolve("..").resolve("pack-outside"), downloads.resolveSibling("downloads-other").resolve("pack-outside"));

			for (Path path : outside) {
				Properties escaping = new Properties();
				escaping.setProperty("server", "pack.example.org:25565");
				escaping.setProperty("count", "2");
				escaping.setProperty("pack.0.id", firstId.toString());
				escaping.setProperty("pack.0.path", downloads.resolve("cafeteria-test-fastpack-state").resolve("pack-one").toString());
				escaping.setProperty("pack.1.id", secondId.toString());
				escaping.setProperty("pack.1.path", path.toString());

				try (Writer writer = Files.newBufferedWriter(record, StandardCharsets.UTF_8)) {
					escaping.store(writer, null);
				}

				check(FastPackState.load(dir) == null, "받은 팩 폴더(downloads) 밖을 가리키는 기록을 돌려줍니다: " + path);
				check(!Files.exists(marker), "받아들이지 않은 기록인데 미리 불러오기 표지를 만들었습니다: " + path);
			}

			// 형식이 깨진 기록(잘못된 유니코드 표기)도 없는 것으로 본다. 읽다가 예외가 새어 나오면 안 된다.
			Files.writeString(record, "server=pack.example.org\\:25565\ncount=1\npack.0.id=" + firstId + "\npack.0.path=\\uZZZZ\n", StandardCharsets.UTF_8);
			check(FastPackState.load(dir) == null && !Files.exists(marker), "형식이 깨진 기록을 돌려주거나 표지를 만들었습니다");
			FastPackState.clear(dir);

			Files.delete(seconds);
			Files.delete(dir);
			byte[] realRecordAfter = Files.exists(realRecord) ? Files.readAllBytes(realRecord) : null;
			check(Arrays.equals(realRecordBefore, realRecordAfter) && Files.exists(realMarker) == realMarkerBefore, "임시 폴더로 한 검사가 설정 폴더의 진짜 기록이나 표지를 건드렸습니다");
		} catch (java.io.IOException e) {
			throw new AssertionError("FastPack 기록 검사에 쓸 임시 폴더를 다룰 수 없습니다: " + dir, e);
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: FastPack 기록 — 저장·불러오기·지우기와 미리 불러오기 표지를 임시 폴더에서 확인했습니다");
	}

	/**
	 * 서버 팩 순서 바꾸기 (FastPack 의 "서버 팩 순서 변경 허용"): 옮기는 규칙, 기억하는 규칙, 기억 파일, 그리고 스위치가 꺼진 기본 상태에서는 아무것도 바꾸지 않는 것.
	 * 가짜 팩 목록과 임시 폴더로만 본다. 실제 서버 팩을 리소스팩 화면에서 옮기는 흐름은 ServerResourcePackTest 가 본다 (cafeteria.test.order).
	 * 목록은 바닐라처럼 앞이 아래, 뒤가 위다.
	 */
	private static void testServerPackOrder(ClientGameTestContext context) {
		PackSelectionConfig mine = new PackSelectionConfig(false, Pack.Position.TOP, false);
		PackSelectionConfig downloaded = new PackSelectionConfig(true, Pack.Position.TOP, true);
		// 자리가 고정된 팩 V, 내 팩 A·B·C, 서버 팩 S1·S2.
		Pack v = fakePack("vanilla", PackSource.BUILT_IN, new PackSelectionConfig(true, Pack.Position.BOTTOM, true));
		Pack a = fakePack("file/a", PackSource.DEFAULT, mine);
		Pack b = fakePack("file/b", PackSource.DEFAULT, mine);
		Pack c = fakePack("file/c", PackSource.DEFAULT, mine);
		Pack s1 = fakePack("server/00000000/one", PackSource.SERVER, downloaded);
		Pack s2 = fakePack("server/00000001/two", PackSource.SERVER, downloaded);
		check(ServerPackOrder.isServerPack(s1) && ServerPackOrder.isServerPack(s2) && !ServerPackOrder.isServerPack(v) && !ServerPackOrder.isServerPack(a),
			"서버 팩인지를 잘못 가립니다");

		// 옮기는 규칙: 서버 팩을, 기억해 둔 내 팩 가운데 가장 아래 것의 바로 아래로 옮긴다.
		List<Pack> onTop = List.of(v, a, b, s1);
		checkArranged(onTop, Set.of("file/b"), List.of(v, a, s1, b));
		checkArranged(onTop, Set.of("file/a", "file/b"), List.of(v, s1, a, b));
		// 내 팩끼리의 순서는 바꾸지 않는다.
		checkArranged(List.of(v, b, a, s1), Set.of("file/b"), List.of(v, s1, b, a));
		// 서버 팩이 여럿이면 서로의 순서대로 한 덩어리로 옮긴다.
		checkArranged(List.of(v, a, s2, b, s1), Set.of("file/b"), List.of(v, a, s2, s1, b));
		// 이미 그 자리에 있으면 내용이 같다.
		checkArranged(List.of(v, a, s1, b), Set.of("file/b"), List.of(v, a, s1, b));
		// 기억해 둔 팩이 없거나 하나도 켜져 있지 않으면, 그리고 서버 팩이 없으면 받은 목록을 그대로(같은 객체로) 돌려준다.
		check(ServerPackOrder.arrange(onTop, Set.of()) == onTop, "기억해 둔 팩이 없는데 받은 목록을 그대로 돌려주지 않습니다");
		check(ServerPackOrder.arrange(onTop, Set.of("file/c")) == onTop, "기억해 둔 팩이 켜져 있지 않은데 받은 목록을 그대로 돌려주지 않습니다");
		List<Pack> noServer = List.of(v, a, b);
		check(ServerPackOrder.arrange(noServer, Set.of("file/b")) == noServer, "서버 팩이 없는데 받은 목록을 그대로 돌려주지 않습니다");

		// 기억하는 규칙: 가장 아래 서버 팩보다 위에 있는 내 팩의 id. 서버 팩이 없으면 값이 없다 (기억을 바꾸지 않는다는 뜻).
		checkAbove(List.of(v, a, s1, b, c), Optional.of(List.of("file/b", "file/c")));
		checkAbove(List.of(v, a, s1, b, s2, c), Optional.of(List.of("file/b", "file/c")));
		// 서버 팩이 맨 위면 "위에 둔 팩이 없다"가 값이다. 값이 없는 것과 다르다.
		checkAbove(List.of(v, a, b, s1), Optional.of(List.of()));
		checkAbove(List.of(v, a, b), Optional.empty());
		checkAbove(List.of(), Optional.empty());
		// 자리가 고정된 팩은 서버 팩보다 위에 있어도 기억하지 않는다.
		checkAbove(List.of(s1, v, a), Optional.of(List.of("file/a")));
		// 기억한 것으로 다시 옮기면 화면에서 정한 순서가 나온다 (새 서버 팩이 맨 위로 들어온 상황).
		List<Pack> chosen = List.of(v, a, s1, b, c);
		checkArranged(List.of(v, a, b, c, s1), Set.copyOf(ServerPackOrder.aboveOf(chosen).orElseThrow()), chosen);

		// 스위치를 켜면 서버 팩만 자리 고정이 풀린다 (리소스팩 화면이 이 값으로 항목을 옮길 수 있는지를 정한다). 자리가 고정된 다른 팩은 그대로다.
		context.runOnClient(minecraft -> Modules.FASTPACK.serverOrder.set(true));
		boolean serverFixed = s1.isFixedPosition();
		boolean vanillaFixed = v.isFixedPosition();
		context.runOnClient(minecraft -> Modules.FASTPACK.serverOrder.reset());
		check(!serverFixed && vanillaFixed, "스위치를 켰을 때의 자리 고정 여부가 다릅니다: 서버 팩 " + serverFixed + ", 바닐라 팩 " + vanillaFixed);

		// 기억 파일. 실행 폴더 아래에 만든 임시 폴더에서만 읽고 쓴다.
		Path dir = context.computeOnClient(minecraft -> minecraft.gameDirectory.toPath().resolve("cafeteria-test-server-pack-order").toAbsolutePath().normalize());
		Path file = dir.resolve("cafeteria-server-pack-order.json");
		Path realFile = FabricLoader.getInstance().getConfigDir().resolve("cafeteria-server-pack-order.json");

		try {
			byte[] realBefore = Files.exists(realFile) ? Files.readAllBytes(realFile) : null;
			Files.createDirectories(dir);
			// 지난 실행이 도중에 실패해서 남긴 것이 있으면 치우고 시작한다.
			Files.deleteIfExists(file);

			check(ServerPackOrder.load(dir).isEmpty(), "기억 파일이 없는데 기억한 팩이 있습니다: " + ServerPackOrder.load(dir));
			ServerPackOrder.save(dir, List.of("file/x.zip", "file/한글 팩"));
			check(Files.isRegularFile(file), "저장했는데 기억 파일이 없습니다: " + file);
			check(ServerPackOrder.load(dir).equals(List.of("file/x.zip", "file/한글 팩")), "저장한 것과 불러온 것이 다릅니다: " + ServerPackOrder.load(dir));
			String written = Files.readString(file, StandardCharsets.UTF_8);
			check(new com.google.gson.Gson().fromJson(written, JsonObject.class).getAsJsonArray("above").size() == 2, "기억 파일의 형식이 {\"above\": [...]} 가 아닙니다: " + written);
			ServerPackOrder.save(dir, List.of());
			check(ServerPackOrder.load(dir).isEmpty(), "빈 목록을 저장했는데 기억한 팩이 있습니다: " + ServerPackOrder.load(dir));

			// 깨진 파일은 빈 목록으로 읽는다. 읽다가 예외가 새어 나오면 안 된다 (게임이 켜지는 도중에도 읽는 파일이다).
			for (String broken : List.of("", "{\"above\": [\"file/x.zip\"", "[\"file/x.zip\"]", "{\"above\": \"file/x.zip\"}", "{\"above\": [\"file/x.zip\", 1]}", "{\"other\": []}", "null")) {
				Files.writeString(file, broken, StandardCharsets.UTF_8);
				check(ServerPackOrder.load(dir).isEmpty(), "깨진 기억 파일에서 기억한 팩이 나옵니다: " + broken + " → " + ServerPackOrder.load(dir));
			}

			Files.delete(file);

			// 쓰는 도중에 쓴 임시 파일 같은 것이 남아 있지 않다 (남아 있으면 아래에서 폴더가 지워지지 않는다).
			Files.delete(dir);

			// 스위치가 꺼진 기본 상태: 서버 팩은 자리가 고정된 팩 그대로고, 서버 팩이 맨 위가 아닌 목록이 들어와도 받은 목록을 그대로 돌려주며, 기억을 바꾸지도 파일을 쓰지도 않는다.
			check(!FastPack.serverOrder(), "앞 검사가 \"서버 팩 순서 변경 허용\"을 켠 채로 두고 끝났습니다");
			check(s1.isFixedPosition() && v.isFixedPosition() && !a.isFixedPosition(), "스위치가 꺼져 있는데 자리 고정 여부가 바닐라와 다릅니다");
			List<Pack> below = List.of(v, s1, a);
			check(ServerPackOrder.onRebuild(below) == below, "스위치가 꺼져 있는데 고른 팩 목록을 바꿉니다: " + packIds(ServerPackOrder.onRebuild(below)));
			check(ServerPackOrder.onRebuild(noServer) == noServer, "서버 팩이 없는 목록을 바꿉니다");
			ServerPackOrder.onSelect(Map.of(v.getId(), v, s1.getId(), s1, a.getId(), a), packIds(below));
			check(!ServerPackOrder.consumeChanged(), "스위치가 꺼져 있는데 기억이 바뀌었다고 합니다");
			byte[] realAfter = Files.exists(realFile) ? Files.readAllBytes(realFile) : null;
			check(Arrays.equals(realBefore, realAfter), "스위치가 꺼져 있는데(또는 임시 폴더로 한 검사가) 설정 폴더의 진짜 기억 파일을 건드렸습니다");
		} catch (java.io.IOException e) {
			throw new AssertionError("서버 팩 순서 검사에 쓸 임시 폴더를 다룰 수 없습니다: " + dir, e);
		}

		// 진짜 저장소도 마찬가지다: 저장소를 다시 읽어도 고른 팩의 순서가 그대로다.
		List<List<String>> selected = context.computeOnClient(minecraft -> {
			List<String> before = List.copyOf(minecraft.getResourcePackRepository().getSelectedIds());
			minecraft.getResourcePackRepository().reload();
			return List.of(before, List.copyOf(minecraft.getResourcePackRepository().getSelectedIds()));
		});
		check(selected.get(0).equals(selected.get(1)), "스위치가 꺼져 있는데 저장소를 다시 읽자 고른 팩의 순서가 바뀌었습니다: " + selected);

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 서버 팩 순서 — 옮기는 규칙·기억하는 규칙·기억 파일과, 꺼져 있을 때 아무것도 바꾸지 않는 것을 확인했습니다");
	}

	/** 목록에 넣어 보기만 하는 가짜 팩. 열 수 없다. */
	private static Pack fakePack(String id, PackSource source, PackSelectionConfig selection) {
		Pack.ResourcesSupplier unopened = new Pack.ResourcesSupplier() {
			@Override
			public PackResources openPrimary(PackLocationInfo location) {
				throw new UnsupportedOperationException("가짜 팩은 열 수 없습니다: " + id);
			}

			@Override
			public PackResources openFull(PackLocationInfo location, Pack.Metadata metadata) {
				throw new UnsupportedOperationException("가짜 팩은 열 수 없습니다: " + id);
			}
		};
		return new Pack(new PackLocationInfo(id, Component.literal(id), source, Optional.empty()), unopened,
			new Pack.Metadata(Component.empty(), PackCompatibility.COMPATIBLE, FeatureFlagSet.of(), List.of()), selection);
	}

	/**
	 * FastPack 잠금: id 가 fastpack 인 모드가 함께 올라와 있으면 내장 FastPack 은 저장된 값과 상관없이 동작하지 않고, 메뉴에서 켜고 끄거나 설정을 열 수 없다.
	 * CI 의 fastpack-stub 작업이 이름만 같은 빈 모드를 함께 올려서 이 검사를 돈다.
	 */
	private static void testFastPackLocked(ClientGameTestContext context, TestInput input) {
		check(FastPack.standalonePresent() && Modules.FASTPACK.isLocked() && "cafeteria.locked.fastpack".equals(Modules.FASTPACK.lockedReason()),
			"독립 FastPack 모드가 있는데 내장 FastPack 이 잠기지 않았습니다: " + Modules.FASTPACK.lockedReason());
		check(!FastPack.active() && !FastPack.rejoin() && !FastPack.restart() && !FastPack.parallel(), "잠겨 있는데 FastPack 이 동작하는 것으로 나옵니다");
		// 잠금은 저장된 값을 바꾸지 않는다. 독립 모드를 빼면 쓰던 그대로 돌아온다.
		check(Modules.FASTPACK.isEnabled() && Modules.FASTPACK.toJson().equals(new FastPackModule().toJson()), "잠금이 저장된 값을 바꿨습니다: " + Modules.FASTPACK.toJson());

		// "서버 팩 순서 변경 허용"이 켜진 채로 잠겨도 바닐라 그대로다: 서버 팩은 자리가 고정된 팩이고, 서버 팩이 맨 위가 아닌 목록이 들어와도 받은 목록을 그대로 돌려준다.
		context.runOnClient(minecraft -> Modules.FASTPACK.serverOrder.set(true));
		Pack lockedServer = fakePack("server/00000000/locked", PackSource.SERVER, new PackSelectionConfig(true, Pack.Position.TOP, true));
		Pack lockedMine = fakePack("file/locked", PackSource.DEFAULT, new PackSelectionConfig(false, Pack.Position.TOP, false));
		List<Pack> lockedList = List.of(lockedServer, lockedMine);
		check(!FastPack.serverOrder() && lockedServer.isFixedPosition() && ServerPackOrder.onRebuild(lockedList) == lockedList,
			"잠겨 있는데 \"서버 팩 순서 변경 허용\"이 동작합니다: 자리 고정 " + lockedServer.isFixedPosition() + ", 목록 " + packIds(ServerPackOrder.onRebuild(lockedList)));
		context.runOnClient(minecraft -> Modules.FASTPACK.serverOrder.reset());

		// 메뉴: 스위치 자리나 카드를 눌러도(오른쪽 클릭 포함) 켜고 끌 수 없고 설정 화면도 열리지 않는다.
		int[] card = openMenuAt(context, Modules.FASTPACK);
		input.setCursorPos(2, 2);
		context.waitTicks(3);
		int plainFrame = tooltipFramePixels(readImage(context.takeScreenshot("menu-fastpack-locked")));
		context.runOnClient(minecraft -> {
			minecraft.screen.mouseClicked(card[2], card[1] + 12, 0);
			minecraft.screen.mouseClicked(card[0] + 60, card[1] + 17, 0);
			minecraft.screen.mouseClicked(card[0] + 60, card[1] + 17, 1);
		});
		context.waitTicks(2);
		check(Modules.FASTPACK.isEnabled(), "잠긴 FastPack 카드를 눌렀는데 켜짐 값이 바뀌었습니다");
		check(context.computeOnClient(minecraft -> minecraft.screen instanceof CafeteriaScreen), "잠긴 FastPack 카드를 눌렀는데 화면이 바뀌었습니다");

		// 카드에 커서를 올리면 잠긴 까닭을 풀어 쓴 툴팁이 뜬다. 메뉴에는 바닐라 툴팁 테두리의 보라색이 없으므로 그 색의 픽셀 수로 본다.
		int scale = context.computeOnClient(minecraft -> (int) minecraft.getWindow().getGuiScale());
		input.setCursorPos((card[0] + 60) * scale, (card[1] + 17) * scale);
		context.waitTicks(3);
		int hoverFrame = tooltipFramePixels(readImage(context.takeScreenshot("menu-fastpack-locked-tooltip")));
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: FastPack 잠금 — 툴팁 테두리 색 픽셀: 커서를 치웠을 때 {}, 카드에 올렸을 때 {}", plainFrame, hoverFrame);
		check(hoverFrame >= plainFrame + 300, "잠긴 FastPack 카드에 커서를 올렸는데 툴팁이 뜨지 않았습니다: " + plainFrame + " → " + hoverFrame + "픽셀");
		input.setCursorPos(2, 2);
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.screen == null);

		// 완료 처리는 바닐라 그대로다: 바닐라가 다시 읽을 상황(testFastPack 과 같은 확인)에서 완료를 누르면 다시 읽는다. 내장 쪽 고침이 끼어들지 않는다.
		AtomicInteger reloads = countReloads(context);
		openPackScreen(context);
		List<List<String>> first = packListsVanillaCompares(context);
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: FastPack 잠금 — 첫 완료 전에 바닐라가 비교할 목록: 저장해 둔 팩 {} / 선택된 팩 {}", first.get(0), first.get(1));
		check(!first.get(0).equals(first.get(1)), "바닐라가 리소스를 다시 읽을 상황이 아니라서 잠금 상태의 완료를 검사할 수 없습니다: " + first);
		clickDoneOnPackScreen(context);
		check(reloads.get() == 1, "잠겨 있는데 바닐라가 다시 읽을 완료에서 한 번 다시 읽지 않았습니다 (내장 FastPack 이 끼어들었습니다): " + reloads.get() + "번");

		// "변경 없이 완료 시 재적용"이 켜진 채로 잠겨도 끼어들지 않는다: 바닐라가 다시 읽지 않을 완료(방금 두 목록이 같아졌다)에서는 다시 읽지 않는다.
		context.runOnClient(minecraft -> Modules.FASTPACK.reapplyOnDone.set(true));
		openPackScreen(context);
		List<List<String>> synced = packListsVanillaCompares(context);
		check(synced.get(0).equals(synced.get(1)), "완료를 한 번 눌렀는데 저장해 둔 팩 목록이 선택된 팩 목록과 다릅니다: " + synced);
		clickDoneOnPackScreen(context);
		check(reloads.get() == 1, "잠겨 있는데 \"변경 없이 완료 시 재적용\"이 리소스를 다시 읽게 했습니다: " + reloads.get() + "번");
		context.runOnClient(minecraft -> Modules.FASTPACK.reapplyOnDone.reset());

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: FastPack 잠금 상태로 검사했습니다");
	}

	private static void testConfig(ClientGameTestContext context) {
		context.runOnClient(minecraft -> {
			Modules.ZOOM.factor.set(6.0);
			Modules.HITBOX.color.set(0xFF55FF55);
			Modules.CPS.setEnabled(false);
			Modules.FPS.setPosition(minecraft, 100, 50, 400, 200);
			ConfigManager.save();

			Modules.ZOOM.factor.set(4.0);
			Modules.HITBOX.color.set(0xFFFFFFFF);
			Modules.CPS.setEnabled(true);
			Modules.FPS.resetPosition();
			ConfigManager.load();
		});
		check(near(Modules.ZOOM.factor.get(), 6.0), "저장한 줌 배율을 다시 읽지 못했습니다");
		check(Modules.HITBOX.color.get() == 0xFF55FF55, "저장한 히트박스 색상을 다시 읽지 못했습니다");
		check(!Modules.CPS.isEnabled(), "저장한 모듈 켜짐 상태를 다시 읽지 못했습니다");
		int x = context.computeOnClient(minecraft -> Modules.FPS.x(minecraft, 400));
		check(Math.abs(x - 100) <= 1, "저장한 HUD 위치를 다시 읽지 못했습니다: " + x);

		Path file = FabricLoader.getInstance().getConfigDir().resolve("cafeteria.json");
		String json;

		try {
			json = Files.readString(file, StandardCharsets.UTF_8);
		} catch (Exception e) {
			throw new AssertionError("설정 파일을 읽을 수 없습니다: " + file, e);
		}

		check(json.contains("\"zoom_factor\": 6.0") && json.contains("#FF55FF55"), "설정 파일 내용이 예상과 다릅니다");

		// 바닐라 HUD 요소: 옮긴 상태와 자리, 1% 단위 크기가 저장되고 다시 읽힌다.
		context.runOnClient(minecraft -> {
			Modules.TITLE.setPosition(minecraft, 30, 40, 400, 200);
			Modules.CHAT.scale.set(1.37);
			ConfigManager.save();

			Modules.TITLE.resetPosition();
			Modules.CHAT.scale.reset();
			ConfigManager.load();
		});
		check(Modules.TITLE.isMoved(), "타이틀을 옮긴 상태를 다시 읽지 못했습니다");
		int titleX = context.computeOnClient(minecraft -> Modules.TITLE.x(minecraft, 400));
		int titleY = context.computeOnClient(minecraft -> Modules.TITLE.y(minecraft, 200));
		check(Math.abs(titleX - 30) <= 1 && Math.abs(titleY - 40) <= 1, "저장한 타이틀 위치를 다시 읽지 못했습니다: " + titleX + ", " + titleY);
		check(exactly(Modules.CHAT.scale.get(), 1.37), "저장한 채팅 배율(1% 단위)을 다시 읽지 못했습니다: " + Modules.CHAT.scale.get());

		// 1.3.0 까지의 설정 파일(새 요소 항목이 없고 크기가 10% 단위)도 그대로 읽히고, 새 요소는 기본 상태로 남는다.
		try {
			context.runOnClient(minecraft -> {
				Modules.TITLE.resetPosition();
				Modules.CHAT.scale.reset();
				Modules.FPS.scale.reset();
				Files.writeString(file, "{\"modules\":{\"fps\":{\"enabled\":true,\"settings\":{\"scale\":1.3},\"x\":0.25,\"y\":0.5}}}", StandardCharsets.UTF_8);
				ConfigManager.load();
			});
		} catch (java.io.IOException e) {
			throw new AssertionError("설정 파일을 쓸 수 없습니다: " + file, e);
		}

		check(exactly(Modules.FPS.scale.get(), 1.3), "예전 설정 파일의 크기를 읽지 못했습니다: " + Modules.FPS.scale.get());
		int oldX = context.computeOnClient(minecraft -> Modules.FPS.x(minecraft, 400) * 4 - (400 - Modules.FPS.width(minecraft)));
		check(Math.abs(oldX) <= 4, "예전 설정 파일의 HUD 위치를 읽지 못했습니다");
		check(!Modules.TITLE.isMoved() && Modules.TITLE.isEnabled() && exactly(Modules.TITLE.scale.get(), 1.0), "예전 설정 파일을 읽은 뒤 타이틀 요소가 기본 상태가 아닙니다");
		check(Modules.CHAT.isEnabled() && exactly(Modules.CHAT.scale.get(), 1.0), "예전 설정 파일을 읽은 뒤 채팅 요소가 기본 상태가 아닙니다");
		context.runOnClient(minecraft -> Modules.FPS.scale.reset());

		// 깨진 설정 파일이 있어도 게임이 죽지 않고 현재 값을 유지해야 한다.
		try {
			context.runOnClient(minecraft -> {
				Files.writeString(file, "{ 이건 JSON 이 아님", StandardCharsets.UTF_8);
				ConfigManager.load();
				Files.delete(file);
			});
		} catch (java.io.IOException e) {
			throw new AssertionError("설정 파일을 쓸 수 없습니다: " + file, e);
		}

		check(near(Modules.ZOOM.factor.get(), 6.0), "깨진 설정 파일을 읽은 뒤 값이 바뀌었습니다");

		// 설정 파일이 없는 지금은 load 가 아무 값도 바꾸지 않으므로 다른 스레드에서 불러 봐도 된다.
		checkWaitsForConfigLock("ensureLoaded", ConfigManager::ensureLoaded);
		checkWaitsForConfigLock("load", ConfigManager::load);
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 설정 읽기 잠금 — 다른 스레드의 ensureLoaded·load 가 기다렸다가 끝났습니다");
	}
}
