package io.github.lhj080902.cafeteria.test;

import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.fastpack.FastPack;
import io.github.lhj080902.cafeteria.gui.ContainerPreviewTooltip;
import io.github.lhj080902.cafeteria.gui.ModuleSettingsScreen;
import io.github.lhj080902.cafeteria.gui.Motion;
import io.github.lhj080902.cafeteria.module.ContainerPreviewModule;
import io.github.lhj080902.cafeteria.module.Module;
import com.mojang.blaze3d.platform.InputConstants;
import io.github.lhj080902.cafeteria.module.setting.NumberSetting;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.tooltip.BundleTooltip;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.SeededContainerLoot;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import org.spongepowered.asm.mixin.MixinEnvironment;

import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static io.github.lhj080902.cafeteria.test.ChatTests.*;
import static io.github.lhj080902.cafeteria.test.Checks.*;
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
import static io.github.lhj080902.cafeteria.test.TreeHelpers.*;
import static io.github.lhj080902.cafeteria.test.WorldTests.*;

/**
 * 실제 클라이언트를 띄워서 Cafeteria 모듈이 게임 안에서 동작하는지 확인한다.
 * 실행: ./gradlew runClientGameTest (화면이 없는 환경에서는 xvfb-run 으로 감싼다)
 * 스크린샷은 build/run/clientGameTest/screenshots 에 저장된다.
 *
 * 네 판이 같은 테스트와 도우미는 shared/src/gametest 의 Checks, Inputs 와 주제별 클래스(HudTests, ScreenTests, ChatTests,
 * ModuleTests, FastPackTests, WorldTests)에 있다. 26.3 과 26.4 가 같은 것은 shared-26/src/gametest 의 PairHelpers 와
 * 주제별 클래스(PairHudTests, PairScreenTests, PairChatTests, PairModuleTests, PairFastPackTests, PairWorldTests)에 있다.
 * 두 판이 똑같던 PackLoadingTest 와 ServerResourcePackTest 도 그곳에 있다.
 * 판마다 다른 도우미 가운데 그 공통 코드가 부르는 것은 이 폴더의 TreeHelpers 에 있다. 모두 import static 으로 부른다.
 * 이 파일에는 이 판의 runTest(부르는 차례)와 아래 테스트 4개, 그리고 그것들만 쓰는 도우미 4개(26.4 에만 있다)를 남겼다:
 *  - 26.3 과 내용이 다른 테스트 (기다리는 틱, 문턱값, 바닐라의 이름·구조가 달라 판마다 고친 검사):
 *     testWindowTitle, testKoreanSignAndBook, testContainerPreview, testSettingWheelAndArrows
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

		// 믹스인 엄격 검사(-PstrictMixins)는 믹스인 대상 클래스를 불러올 때 걸린다. 아직 불리지 않은 대상까지 모두 미리 불러와서 모든 믹스인이 검사되게 한다.
		context.runOnClient(minecraft -> MixinEnvironment.getCurrentEnvironment().audit());

		if (Boolean.getBoolean("mixin.debug.countInjections")) {
			CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 믹스인 엄격 검사 켜짐");
		}

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestInput input = context.getInput();
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();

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
			testEveryHudElementVisible(context, server);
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
			testRightClickRealInput(context, input);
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
			testNoFog(context, input, server, world.getConnection());
			testInventoryHud(context, server);
			testArmorDefaultPlace(context, input, server);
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

			// Sodium 이 함께 올라와 있으면 (CI 의 sodium 작업) 그 비디오 설정 화면이 리소스팩의 이름 때문에 꺼지지 않는지 본다.
			if (FabricLoader.getInstance().isModLoaded("sodium")) {
				testSodiumVideoSettings(context);
			}

			testKoreanSingleChange(context, input);
			testKoreanImeScreens(context);
			testHangulToggleKeys(context, input);
			testImeHookOnTextInput(context);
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
			testMacroKeyFile(context);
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
			testHotbarCycleDimensionReset(context, input, server, world.getConnection());
			testHotbarCycleDeathReset(context, input, server, world.getConnection());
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

		// 26.3 은 난독화되지 않아 배포 환경에서도 이름으로 찾는다. 메서드 이름이 바뀌면 건너뛰지 않고 실패한다.
		try {
			title = context.computeOnClient(minecraft -> {
				Method createTitle = Minecraft.class.getDeclaredMethod("createTitle");
				createTitle.setAccessible(true);
				return (String) createTitle.invoke(minecraft);
			});
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("창 제목을 확인할 수 없습니다", e);
		}

		// 모드가 들어간 클라이언트는 바닐라가 "Minecraft*" 로 표시한다.
		check(title.startsWith("Cafeteria Client | Minecraft") && title.contains("26.4"), "창 제목이 바뀌지 않았습니다: " + title);
	}

	/**
	 * 한글 채팅: 표지판과 책(본문, 제목)에도 한글로 친다. 바닐라는 이 둘에 채팅창과 다른 입력을 쓴다 (26.4 의 표지판 칸은 EditBox 의 하위 클래스, 책은 별도 입력).
	 * 표지판 줄에는 한/영 표시를 그리지 않고, 꽉 찬 줄에서 키를 넣지 못해도 조합 중이던 글자가 남는다 (다음 키가 덮어쓰지 않는다).
	 */
	private static void testKoreanSignAndBook(ClientGameTestContext context, TestInput input) {
		Modules.KOREAN_CHAT.setKorean(true);

		// 한/영 표시를 재는 방법(hangulModeBadge 의 자리, 그 안의 흰 글자 픽셀)이 표시를 찾는지 채팅 입력칸에서 먼저 본다.
		// 찾지 못하는 방법이면 아래 표지판 검사(표시가 없어야 한다)가 그냥 통과한다.
		context.setScreen(() -> new ChatScreen("", false));
		context.waitTicks(2);
		int[] chatBadge = context.computeOnClient(minecraft -> hangulModeBadge(minecraft, chatInputBox(minecraft)));
		int chatBadgeWhite = whitePixels(context, readImage(context.takeScreenshot("korean-mode-badge-chat")), chatBadge);
		check(chatBadgeWhite > 0, "채팅 입력칸 오른쪽 끝에 한/영 표시가 보이지 않습니다: 표시 자리 " + Arrays.toString(chatBadge));

		// 표지판: 글자는 화면의 String[] 칸에 들어간다 (형식으로 찾는다. 표지판 화면에 String[] 칸은 이것 하나다).
		// 바닐라는 표지판 글자가 바뀔 때마다 월드에 알리고, 플레이어가 멀면 화면을 닫으므로 표지판을 클라이언트 월드의 플레이어 자리에 둔다.
		context.setScreen(() -> {
			var signEntity = new net.minecraft.world.level.block.entity.SignBlockEntity(Minecraft.getInstance().player.blockPosition(), net.minecraft.world.level.block.Blocks.OAK_SIGN.defaultBlockState());
			signEntity.setLevel(Minecraft.getInstance().level);
			return new net.minecraft.client.gui.screens.inventory.SignEditScreen(signEntity, net.minecraft.world.level.block.entity.SignTextSlot.FRONT, false);
		});
		input.typeChars("dkssud");
		input.pressKey(InputConstants.KEY_BACKSPACE);
		String sign = context.computeOnClient(minecraft -> ((String[]) fieldOfType(minecraft.gui.screen(), String[].class))[0]);
		check(sign.equals("안녀"), "표지판에 한글이 들어가지 않았습니다: " + sign);
		Path signShot = context.takeScreenshot("korean-sign");

		// 표지판 줄에는 한/영 표시를 그리지 않는다 (26.3 처럼). 26.4 의 표지판 줄은 EditBox 라서 표시가 줄 오른쪽 끝에 그려질 수 있는데, 그러면 긴 줄의 글자를 가린다.
		// 그 자리에는 표지판 나무(갈색)와 검은 글자뿐이라 흰 픽셀이 없다. 표시가 그려지면 그 흰 글자(한)가 보인다.
		int[] signBadge = context.computeOnClient(minecraft -> hangulModeBadge(minecraft, focusedEditBox(minecraft)));
		int signBadgeWhite = whitePixels(context, readImage(signShot), signBadge);
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 한/영 표시 자리의 흰 픽셀 — 채팅 입력칸 {} {}, 표지판 줄 {} {}", Arrays.toString(chatBadge), chatBadgeWhite, Arrays.toString(signBadge), signBadgeWhite);
		check(signBadgeWhite == 0, "표지판 줄에 한/영 표시가 그려졌습니다 (26.3 처럼 그리지 않아야 합니다): 표시 자리 " + Arrays.toString(signBadge) + ", 흰 픽셀 " + signBadgeWhite);

		// 꽉 찬 표지판 줄: 바닐라는 줄 폭을 넘기는 글자를 넣지 않는다 (insertText 가 거절한다). 그때 조합 중이던 글자는 선택된 채로 남지 않고 보통 글자로 남는다.
		// 선택이 남으면 다음 글자가 그 글자를 덮어쓴다 (26.3 은 표지판이 TextFieldHelper 라서 그 글자를 바로 지웠다).
		// "rk" 를 되풀이해 치면 받침이 다음 글자로 넘어갈 때마다(각 → 가가) 한 글자가 두 글자로 늘어나므로, 줄이 차면 그 키가 거절된다.
		context.runOnClient(minecraft -> focusedEditBox(minecraft).setValue(""));
		String full = null;
		String typed = "";
		int keys = 0;

		while (full == null && keys < 60) {
			String before = context.computeOnClient(minecraft -> focusedEditBox(minecraft).getValue());
			input.typeChar(keys % 2 == 0 ? 'r' : 'k');
			keys++;
			typed = context.computeOnClient(minecraft -> focusedEditBox(minecraft).getValue());

			if (typed.equals(before)) {
				full = before;
			}
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 꽉 찬 표지판 줄 \"{}\" ({}번째 키를 넣지 못함)", full, keys);
		check(full != null, "표지판 줄에 한글을 60 번 치는 동안 넣지 못한 키가 없었습니다 (줄이 차지 않았거나, 넣지 못한 키가 다른 글자를 바꿨습니다): " + typed);
		check(context.computeOnClient(minecraft -> focusedEditBox(minecraft).getHighlighted().isEmpty()),
			"꽉 찬 표지판 줄에서 넣지 못한 키 뒤에 조합 중이던 글자가 선택된 채로 남았습니다 (다음 글자가 그 글자를 덮어씁니다): " + full);
		input.typeChar('r');
		String next = context.computeOnClient(minecraft -> focusedEditBox(minecraft).getValue());
		check(next.startsWith(full), "꽉 찬 표지판 줄에서 다음 키가 마지막 글자를 지웠습니다: " + full + " → " + next);

		// 꽉 찬 줄에서 같은 길이로 바꾸는 키(가 → 각)가 거절될 때. 26.4 의 표지판 줄은 줄 폭을 넘으면서 지금 글자보다 넓어지는 바꾸기를 거절한다.
		// 바닐라 글꼴은 한글 폭이 모두 같아서 생기지 않지만, 한글 폭이 서로 다른 리소스팩 글꼴에서는 생긴다. 받침이 있는 글자를 두 배 폭으로 재는 글꼴을 줄에 넣어 흉내 낸다:
		// "rk" 를 되풀이하면 줄이 찬 뒤의 'r'(가 → 각, 한 글자를 한 글자로)이 거절된다. 글자 수만 보면 받아들인 것처럼 보여서, 선택이 남은 채 다음 'k' 가 마지막 글자를 덮어썼다.
		Object signFont = context.computeOnClient(minecraft -> fieldOfType(focusedEditBox(minecraft), net.minecraft.client.gui.Font.class));
		context.runOnClient(minecraft -> {
			var box = focusedEditBox(minecraft);
			setFieldOfType(box, net.minecraft.client.gui.Font.class, new BatchimWideFont((net.minecraft.client.gui.Font.Provider) fieldOfType(minecraft.font, net.minecraft.client.gui.Font.Provider.class)));
			box.setValue("");
		});
		String wideFull = null;
		char wideRejected = 0;

		for (int key = 0; wideFull == null && key < 60; key++) {
			String before = context.computeOnClient(minecraft -> focusedEditBox(minecraft).getValue());
			char c = key % 2 == 0 ? 'r' : 'k';
			input.typeChar(c);

			if (context.computeOnClient(minecraft -> focusedEditBox(minecraft).getValue()).equals(before)) {
				wideFull = before;
				wideRejected = c;
			}
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 받침을 넓게 재는 글꼴의 꽉 찬 표지판 줄 \"{}\" (넣지 못한 키 {})", wideFull, wideRejected);
		check(wideFull != null && wideRejected == 'r', "받침을 넓게 재는 글꼴로 표지판 줄을 채웠는데 같은 길이로 바꾸는 키(r: 가 → 각)가 거절되지 않았습니다: \"" + wideFull + "\", 넣지 못한 키 " + wideRejected);
		check(context.computeOnClient(minecraft -> focusedEditBox(minecraft).getHighlighted().isEmpty()),
			"꽉 찬 표지판 줄에서 거절된 같은 길이 바꾸기(가 → 각) 뒤에 마지막 글자가 선택된 채로 남았습니다 (다음 글자가 그 글자를 덮어씁니다): " + wideFull);
		input.typeChar('k');
		String wideNext = context.computeOnClient(minecraft -> focusedEditBox(minecraft).getValue());
		check(wideNext.equals(wideFull), "꽉 찬 표지판 줄에서 거절된 같은 길이 바꾸기 뒤의 다음 키가 마지막 글자를 바꿨습니다: " + wideFull + " → " + wideNext);
		context.runOnClient(minecraft -> setFieldOfType(focusedEditBox(minecraft), net.minecraft.client.gui.Font.class, signFont));

		// 책 본문: 바닐라가 글자를 charTyped 없이 바로 넣는 곳. 쪽 글자는 화면의 List 칸에 있다.
		context.setScreen(() -> new net.minecraft.client.gui.screens.inventory.BookEditScreen(Minecraft.getInstance().player, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.WRITABLE_BOOK), net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.WritableBookContent.EMPTY));
		input.typeChars("gksrmf 1");
		input.pressKey(InputConstants.KEY_BACKSPACE);
		input.pressKey(InputConstants.KEY_BACKSPACE);
		input.typeChars("ckq");
		String page = context.computeOnClient(minecraft -> String.valueOf(((java.util.List<?>) fieldOfType(minecraft.gui.screen(), java.util.List.class)).get(0)));
		check(page.equals("한글찹"), "책 본문에 한글이 들어가지 않았습니다: " + page);
		input.pressKey(InputConstants.KEY_BACKSPACE);
		page = context.computeOnClient(minecraft -> String.valueOf(((java.util.List<?>) fieldOfType(minecraft.gui.screen(), java.util.List.class)).get(0)));
		check(page.equals("한글차"), "책 본문에서 지우기가 조합 중인 글자를 되돌리지 않았습니다: " + page);
		context.takeScreenshot("korean-book");
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		Modules.KOREAN_CHAT.setKorean(false);
	}

	/**
	 * 한글 채팅의 한/영 표시가 이 입력칸에 그려질 자리 {x, y, 너비, 높이} (화면 좌표). EditBoxMixin.cafeteria$showHangulMode 와 같은 계산이다.
	 * 표시는 그 자리를 반투명한 바탕(한: 주황, A: 짙은 회색)으로 칠하고 그 위에 흰 글자를 쓴다.
	 */
	private static int[] hangulModeBadge(Minecraft minecraft, net.minecraft.client.gui.components.EditBox box) {
		Component label = Component.translatable(Modules.KOREAN_CHAT.isKorean() ? "cafeteria.korean_chat.korean" : "cafeteria.korean_chat.english");
		int width = minecraft.font.width(label) + 4;
		int right = box.getX() + box.getWidth() - (box.isBordered() ? 2 : 0);
		return new int[] {right - width, box.getY() + (box.getHeight() - 10) / 2, width, 10};
	}

	/** 열린 화면에서 초점이 있는 입력칸 (표지판 화면에서는 지금 쓰는 줄). */
	private static net.minecraft.client.gui.components.EditBox focusedEditBox(Minecraft minecraft) {
		for (var child : minecraft.gui.screen().children()) {
			if (child instanceof net.minecraft.client.gui.components.EditBox box && box.isFocused()) {
				return box;
			}
		}

		throw new AssertionError("열린 화면에 초점이 있는 입력칸이 없습니다: " + minecraft.gui.screen());
	}

	/** 형식으로 찾은 인스턴스 필드에 값을 넣는다 (fieldOfType 과 같은 규칙으로 찾는다. final 필드에도 넣는다). */
	private static void setFieldOfType(Object target, Class<?> type, Object value) {
		for (Class<?> c = target.getClass(); c != null; c = c.getSuperclass()) {
			for (java.lang.reflect.Field field : c.getDeclaredFields()) {
				if (field.getType() == type && !java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
					try {
						field.setAccessible(true);
						field.set(target, value);
						return;
					} catch (IllegalAccessException e) {
						throw new RuntimeException(e);
					}
				}
			}
		}

		throw new AssertionError(type.getSimpleName() + " 필드를 찾지 못했습니다: " + target.getClass().getName());
	}

	/** 받침이 있는 한글 글자를 두 배 폭으로 재는 글꼴 (한글 폭이 서로 다른 리소스팩 글꼴 흉내). 글자는 게임 글꼴 그대로 그린다. */
	private static final class BatchimWideFont extends net.minecraft.client.gui.Font {
		BatchimWideFont(net.minecraft.client.gui.Font.Provider provider) {
			super(provider);
		}

		@Override
		public int width(String text) {
			int width = super.width(text);

			for (char c : text.toCharArray()) {
				if (c >= 0xAC00 && c <= 0xD7A3 && (c - 0xAC00) % 28 != 0) {
					width += super.width(String.valueOf(c));
				}
			}

			return width;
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
		// 26.3 에서는 숨김 표시가 tooltip_display 하나로 모였다. 1.21.4 의 "추가 툴팁 숨김"에 해당하는 것은 내용물(container) 줄을 숨긴 표시다.
		ItemStack hiddenAdditional = shulker.copy();
		hiddenAdditional.set(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT.withHidden(DataComponents.CONTAINER, true));
		check(tooltipImage(context, hiddenAdditional).isEmpty(), "추가 툴팁 숨김 표시가 붙은 셜커 상자에 미리보기가 나옵니다");
		ItemStack hidden = shulker.copy();
		hidden.set(DataComponents.TOOLTIP_DISPLAY, new TooltipDisplay(true, true, TooltipDisplay.DEFAULT.hiddenComponents()));
		check(tooltipImage(context, hidden).isEmpty(), "툴팁 숨김 표시가 붙은 셜커 상자에 미리보기가 나옵니다");
		check(tooltipImage(context, loot).isEmpty(), "아직 열지 않은 전리품 셜커 상자에 미리보기가 나옵니다");
		check(tooltipLineCount(context, loot) == lootLines, "전리품 셜커 상자의 글자 줄이 Shift 를 누르자 바뀌었습니다: " + lootLines + " → " + tooltipLineCount(context, loot));

		// 내용물이 없는 것과 컨테이너가 아닌 것.
		check(tooltipImage(context, new ItemStack(Items.SHULKER_BOX)).isEmpty(), "빈 셜커 상자에 미리보기가 나옵니다");
		check(tooltipImage(context, new ItemStack(Items.DIAMOND_SWORD)).isEmpty(), "다이아몬드 검에 미리보기가 나옵니다");

		// 꾸러미는 바닐라의 그림 그대로다. 컨테이너 내용물까지 넣어서 미리보기 조건이 맞게 해도 바닐라 그림이 우선한다.
		ItemStack bundle = new ItemStack(Items.BUNDLE);
		bundle.set(DataComponents.BUNDLE_CONTENTS, new BundleContents(List.of(ItemStackTemplate.fromNonEmptyStack(diamonds))));
		check(tooltipImage(context, bundle).orElse(null) instanceof BundleTooltip, "내용물이 든 꾸러미의 툴팁 그림이 바닐라와 다릅니다: " + tooltipImage(context, bundle));
		ItemStack bundleWithContainer = containerItem(Items.BUNDLE, diamonds, 0);
		bundleWithContainer.set(DataComponents.BUNDLE_CONTENTS, new BundleContents(List.of(ItemStackTemplate.fromNonEmptyStack(diamonds))));
		check(context.computeOnClient(minecraft -> Modules.CONTAINER_PREVIEW.preview(bundleWithContainer).isPresent()), "컨테이너 내용물을 넣은 꾸러미가 미리보기 조건에 맞지 않아 비교할 수 없습니다");
		check(tooltipImage(context, bundleWithContainer).orElse(null) instanceof BundleTooltip, "바닐라가 그림을 준 아이템인데 미리보기로 바뀌었습니다: " + tooltipImage(context, bundleWithContainer));
		// 내용물 글자 줄을 숨길지는 툴팁이 실제로 보여 주는 그림으로 정한다. 그림이 미리보기가 아닌 아이템(다른 모드가 그림을 준 경우도 같다)에서
		// 글자 줄까지 숨기면 내용물이 어디에도 보이지 않는다. 컨테이너 내용물이 글자 줄을 넣는 그 자리를 직접 불러서 본다.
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
			minecraft.gui.toastManager().clear();
			minecraft.gui.setScreen(new InventoryScreen(minecraft.player));
		});
		context.waitForScreen(InventoryScreen.class);
		// 인벤토리 창(176x166)은 화면 가운데에 있고, 첫 번째 인벤토리 칸은 창 안 (8, 84) 에서 시작한다. 그 칸의 가운데를 가리킨다.
		int scale = context.computeOnClient(minecraft -> (int) minecraft.getWindow().getGuiScale());
		int[] slotCenter = context.computeOnClient(minecraft -> new int[] {(minecraft.gui.screen().width - 176) / 2 + 8 + 8, (minecraft.gui.screen().height - 166) / 2 + 84 + 8});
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
		context.runOnClient(minecraft -> minecraft.gui.screen().onClose());
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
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
					AbstractWidget widget = ((ModuleSettingsScreen) minecraft.gui.screen()).settingWidget(setting.id());
					useMouse(minecraft);
					minecraft.gui.screen().mouseScrolled(widget.getX() + 20, widget.getY() + 10, 0, -1);
				});
				// 본문이 넘쳐 구르는 화면이면 휠은 화면을 굴리고 값은 그대로다 (PanelScreen#wheel). 넘치지 않으면 한 단위 움직인다.
				boolean fits = context.computeOnClient(minecraft -> ((io.github.lhj080902.cafeteria.gui.PanelScreen) io.github.lhj080902.cafeteria.compat.Game.screen()).contentHeight()
					<= ((io.github.lhj080902.cafeteria.gui.PanelScreen) io.github.lhj080902.cafeteria.compat.Game.screen()).bodyBounds()[3]);
				fitted[0] += fits ? 1 : 0;
				check(Math.abs(setting.get() - (fits ? start - step : start)) < 1.0E-9, setting.id() + (fits ? ": 휠 한 칸에 " : ": 본문이 구르는데 휠 한 칸에 ") + start + " → " + setting.get() + " (한 단위 " + step + ")");
				context.runOnClient(minecraft -> {
					AbstractWidget widget = ((ModuleSettingsScreen) minecraft.gui.screen()).settingWidget(setting.id());
					useMouse(minecraft);
					minecraft.gui.screen().mouseScrolled(widget.getX() + 20, widget.getY() + 10, 0, 1);
					minecraft.gui.screen().setFocused(widget);
				});
				check(Math.abs(setting.get() - start) < 1.0E-9, setting.id() + ": 휠을 되돌렸는데 " + setting.get() + " 입니다");
				input.pressKey(InputConstants.KEY_LEFT);
				check(Math.abs(setting.get() - (start - step)) < 1.0E-9, setting.id() + ": 왼쪽 방향키 한 번에 " + start + " → " + setting.get() + " (한 단위 " + step + ")");
				input.pressKey(InputConstants.KEY_RIGHT);
				input.holdShift();
				pressKeyWithModifiers(context, InputConstants.KEY_RIGHT);
				input.releaseShift();
				check(Math.abs(setting.get() - (start + step * 10)) < 1.0E-9, setting.id() + ": Shift+오른쪽 방향키가 열 단위가 아닙니다: " + start + " → " + setting.get());
				String shown = context.computeOnClient(minecraft -> ((ModuleSettingsScreen) minecraft.gui.screen()).settingWidget(setting.id()).getMessage().getString());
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
			AbstractWidget enabled = ((ModuleSettingsScreen) minecraft.gui.screen()).enabledButton();
			useMouse(minecraft);
			minecraft.gui.screen().mouseScrolled(enabled.getX() + 5, enabled.getY() + 5, 0, 1);
		});
		check(Modules.ZOOM.isSwitchedOn() == on, "제목 줄의 스위치가 휠로 바뀌었습니다");
		context.setScreen(() -> null);
	}
}
