package io.github.lhj080902.cafeteria.test;

import io.github.lhj080902.cafeteria.util.KeyCodes;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.KeyState;
import io.github.lhj080902.cafeteria.MasterSwitch;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.util.MathUtil;
import io.github.lhj080902.cafeteria.RunningMarker;
import io.github.lhj080902.cafeteria.compat.Canvas;
import io.github.lhj080902.cafeteria.config.ConfigManager;
import io.github.lhj080902.cafeteria.fastpack.FastPack;
import io.github.lhj080902.cafeteria.fastpack.FastPackState;
import io.github.lhj080902.cafeteria.fastpack.PackKeeper;
import io.github.lhj080902.cafeteria.fastpack.ServerPackOrder;
import io.github.lhj080902.cafeteria.gui.CafeteriaScreen;
import io.github.lhj080902.cafeteria.gui.ChatSearchBar;
import io.github.lhj080902.cafeteria.module.KoreanChatModule;
import io.github.lhj080902.cafeteria.gui.ContainerPreviewTooltip;
import io.github.lhj080902.cafeteria.gui.HudEditScreen;
import io.github.lhj080902.cafeteria.gui.ModuleSettingsScreen;
import io.github.lhj080902.cafeteria.gui.PanelScreen;
import io.github.lhj080902.cafeteria.gui.PauseButtons;
import io.github.lhj080902.cafeteria.hud.ClickTracker;
import io.github.lhj080902.cafeteria.hud.CombatTracker;
import io.github.lhj080902.cafeteria.hud.HudElement;
import io.github.lhj080902.cafeteria.hud.InventoryHud;
import io.github.lhj080902.cafeteria.hud.TextHudElement;
import io.github.lhj080902.cafeteria.hud.VanillaHudElement;
import io.github.lhj080902.cafeteria.mixin.GuiGraphicsExtractorAccessor;
import io.github.lhj080902.cafeteria.module.ContainerPreviewModule;
import io.github.lhj080902.cafeteria.module.ElytraSwapModule;
import io.github.lhj080902.cafeteria.module.FastPackModule;
import io.github.lhj080902.cafeteria.module.HealthBarModule;
import io.github.lhj080902.cafeteria.module.HotbarCycleModule;
import io.github.lhj080902.cafeteria.module.MacroModule;
import io.github.lhj080902.cafeteria.module.MentionModule;
import io.github.lhj080902.cafeteria.module.Module;
import io.github.lhj080902.cafeteria.module.ModuleAction;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import io.github.lhj080902.cafeteria.hud.ClockHud;
import net.minecraft.client.gui.components.AbstractButton;
import io.github.lhj080902.cafeteria.gui.ColorPickerScreen;
import io.github.lhj080902.cafeteria.gui.MacroScreen;
import io.github.lhj080902.cafeteria.module.ChatAnimationModule;
import io.github.lhj080902.cafeteria.module.TabPingModule;
import io.github.lhj080902.cafeteria.util.HangulComposer;
import io.github.lhj080902.cafeteria.util.ImeControl;
import io.github.lhj080902.cafeteria.module.NoFogModule;
import io.github.lhj080902.cafeteria.module.ScreenshotModule;
import io.github.lhj080902.cafeteria.module.setting.BooleanSetting;
import io.github.lhj080902.cafeteria.module.setting.ColorSetting;
import io.github.lhj080902.cafeteria.module.setting.ModeSetting;
import io.github.lhj080902.cafeteria.module.setting.NumberSetting;
import io.github.lhj080902.cafeteria.module.setting.Setting;
import io.github.lhj080902.cafeteria.render.HealthBarRenderer;
import io.github.lhj080902.cafeteria.util.ScreenshotClipboard;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.impl.resource.pack.FabricPack;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.util.Util;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsList;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;
import net.minecraft.client.gui.screens.social.PlayerSocialManager;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MessageSignature;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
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
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.util.Mth;
import net.minecraft.util.TimeSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.ChatVisiblity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.inventory.tooltip.BundleTooltip;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.SeededContainerLoot;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.sdl.SDLKeyboard;
import org.lwjgl.sdl.SDLKeycode;
import org.lwjgl.sdl.SDLScancode;
import org.spongepowered.asm.mixin.MixinEnvironment;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.Writer;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalTime;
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

/**
 * 실제 클라이언트를 띄워서 Cafeteria 모듈이 게임 안에서 동작하는지 확인한다.
 * 실행: ./gradlew runClientGameTest (화면이 없는 환경에서는 xvfb-run 으로 감싼다)
 * 스크린샷은 build/run/clientGameTest/screenshots 에 저장된다.
 */
public class CafeteriaClientGameTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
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
			logKeyConflicts(context);
			testWindowTitle(context);
			testTutorialOff(context);
			testHitbox(context);
			testZoom(context, input);
			testZoomKeepsHand(context, input, server);
			testFreelook(context, input);
			testCombat(context, input);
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
			testSettingsPanelLayout(context, input);
			testSettingsPanelBackdrop(context);
			testSettingsPanelScroll(context, input);
			testVanillaButtonsUnchanged(context);
			testSettingReset(context);
			testSettingWheelAndArrows(context, input);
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
			testHudAdd(context, input);
			testHudHint(context, input);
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
			testScreensPauseGame(context);
			testSaturationEstimate();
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
			prepareChatKeptAfterLeaving(context);
		}

		testChatKeptAfterLeaving(context);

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

	private static void testHitbox(ClientGameTestContext context) {
		check(Modules.HITBOX.isEnabled(), "히트박스 모듈은 기본으로 켜져 있어야 합니다");
		context.takeScreenshot("hitbox-on");

		context.runOnClient(minecraft -> Modules.HITBOX.target.set("players"));
		context.waitTicks(2);
		context.takeScreenshot("hitbox-players-only");

		context.runOnClient(minecraft -> {
			Modules.HITBOX.target.set("all");
			Modules.HITBOX.eyeLine.set(true);
			Modules.HITBOX.lookVector.set(true);
		});
		context.waitTicks(2);
		context.takeScreenshot("hitbox-eye-and-look");

		context.runOnClient(minecraft -> {
			Modules.HITBOX.eyeLine.set(false);
			Modules.HITBOX.lookVector.set(false);
			Modules.HITBOX.setEnabled(false);
		});
		context.waitTicks(2);
		context.takeScreenshot("hitbox-off");
		context.runOnClient(minecraft -> Modules.HITBOX.setEnabled(true));
	}

	private static void testZoom(ClientGameTestContext context, TestInput input) {
		check(near(zoomFactor(context), 1.0), "줌 키를 누르기 전에는 배율이 1이어야 합니다");
		check(Modules.ZOOM.speed.get() == 3.0, "줌 전환 속도의 기본은 3 이어야 합니다");
		int slot = selectedSlot(context);

		input.holdKey(CafeteriaClient.zoomKey);
		context.waitTicks(20);
		double zoomed = zoomFactor(context);
		check(near(zoomed, Modules.ZOOM.factor.get()), "줌 배율이 설정값(4배)과 다릅니다: " + zoomed);
		context.takeScreenshot("zoom-4x");

		// 줌 중 감도 낮춤: 다른 모드가 바닐라 마우스 처리를 거치지 않고 캐릭터를 직접 돌려도(Entity#turn) 배율만큼 덜 돈다.
		float[] turned = context.computeOnClient(minecraft -> {
			float before = minecraft.player.getYRot();
			minecraft.player.turn(100.0, 0.0);
			float after = minecraft.player.getYRot();
			minecraft.player.setYRot(before);
			minecraft.player.yRotO = before;
			return new float[] {after - before, (float) Modules.ZOOM.displayedFactor()};
		});
		check(Math.abs(turned[0] - 15.0F / turned[1]) < 0.5F, "줌 중에 직접 돌린 회전이 배율만큼 줄지 않았습니다: " + turned[0] + " (배율 " + turned[1] + ")");

		input.scroll(1.0);
		input.scroll(1.0);
		context.waitTicks(20);
		double scrolled = zoomFactor(context);
		check(scrolled > zoomed + 0.5, "줌 중 휠을 굴려도 배율이 늘지 않았습니다: " + scrolled);
		check(selectedSlot(context) == slot, "줌 중 휠이 핫바 슬롯을 바꿨습니다");
		context.takeScreenshot("zoom-scrolled");

		input.releaseKey(CafeteriaClient.zoomKey);
		context.waitTicks(20);
		check(near(zoomFactor(context), 1.0), "줌 키를 떼도 배율이 1로 돌아오지 않았습니다");

		input.scroll(-1.0);
		context.waitTicks(2);
		check(selectedSlot(context) != slot, "줌이 아닐 때는 휠이 평소처럼 핫바 슬롯을 바꿔야 합니다");
	}

	/**
	 * 줌과 1인칭 손. 스크린샷의 픽셀로 확인한다 (주변 풍경에 없는 색인 자홍색 콘크리트를 손에 들려서 그 색이 차지하는 영역을 본다).
	 *  - 기본: 줌하는 동안 손이 화면 아래로 내려가 보이지 않고, 줌을 풀면 제자리로 돌아온다.
	 *  - "줌 중 손 숨기기"를 끄면: 손이 그대로 보이되 크기와 위치는 평소와 똑같다 (손은 확대되지 않는다).
	 */
	private static void testZoomKeepsHand(ClientGameTestContext context, TestInput input, TestServerContext server) {
		check(Modules.ZOOM.hideHand.get(), "줌 중 손 숨기기는 기본으로 켜져 있어야 합니다");
		server.runCommand("item replace entity @a weapon.mainhand with minecraft:magenta_concrete");
		// 손 위에 겹쳐 그려지는 HUD(키스트로크 등)가 비교에 섞이지 않게 잠시 끈다.
		List<HudElement> shown = context.computeOnClient(minecraft -> Modules.HUD.stream().filter(HudElement::isEnabled).toList());
		context.runOnClient(minecraft -> shown.forEach(element -> element.setEnabled(false)));
		// 아이템을 꺼내 드는 동작이 끝날 때까지 기다린다.
		context.waitTicks(30);
		int[] normal = magentaArea(context.takeScreenshot("hand-normal"));
		check(normal[0] > 2000, "손에 든 블록이 화면에 보이지 않습니다: " + normal[0] + "픽셀");

		// 1) 기본: 줌하면 손이 사라지고, 풀면 돌아온다.
		input.holdKey(CafeteriaClient.zoomKey);
		context.waitTicks(20);
		check(near(zoomFactor(context), Modules.ZOOM.factor.get()), "줌이 걸리지 않았습니다");
		int[] hidden = magentaArea(context.takeScreenshot("hand-hidden-while-zooming"));
		check(hidden[0] == 0, "줌하는 동안 손이 화면에 남아 있습니다: " + hidden[0] + "픽셀");
		input.releaseKey(CafeteriaClient.zoomKey);
		context.waitTicks(20);
		int[] back = magentaArea(context.takeScreenshot("hand-after-zoom"));
		check(java.util.Arrays.equals(back, normal), "줌을 풀었는데 손이 제자리로 돌아오지 않았습니다: " + java.util.Arrays.toString(normal) + " → " + java.util.Arrays.toString(back));

		// 줌이 걸리는 도중에는 손이 조금만 내려간 상태를 거친다 (갑자기 사라지지 않는다).
		check(near(context.computeOnClient(minecraft -> (double) Modules.ZOOM.handHiddenAmount()), 0.0), "줌을 풀었는데 손이 내려가 있습니다");

		// 2) 설정을 끄면 줌 중에도 손이 보이고, 크기와 위치는 평소와 똑같다.
		context.runOnClient(minecraft -> Modules.ZOOM.hideHand.set(false));
		input.holdKey(CafeteriaClient.zoomKey);
		context.waitTicks(20);
		int[] zoomed = magentaArea(context.takeScreenshot("hand-kept-while-zooming"));
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 손 영역(픽셀 수, 왼쪽, 위, 오른쪽, 아래) 평소 {} / 줌(손 숨기기 끔) {}", java.util.Arrays.toString(normal), java.util.Arrays.toString(zoomed));
		check(Math.abs(zoomed[0] - normal[0]) <= normal[0] / 50, "줌을 하니 손의 크기가 바뀌었습니다: " + normal[0] + " → " + zoomed[0] + "픽셀");

		for (int i = 1; i < 5; i++) {
			check(Math.abs(zoomed[i] - normal[i]) <= 2, "줌을 하니 손의 위치가 바뀌었습니다: " + java.util.Arrays.toString(normal) + " → " + java.util.Arrays.toString(zoomed));
		}

		input.releaseKey(CafeteriaClient.zoomKey);
		context.waitTicks(20);
		context.runOnClient(minecraft -> {
			Modules.ZOOM.hideHand.reset();
			shown.forEach(element -> element.setEnabled(true));
		});
		server.runCommand("item replace entity @a weapon.mainhand with minecraft:air");
		context.waitTicks(10);
	}

	private static BufferedImage readImage(Path file) {
		try {
			return ImageIO.read(file.toFile());
		} catch (java.io.IOException e) {
			throw new AssertionError("스크린샷을 읽을 수 없습니다: " + file, e);
		}
	}

	/**
	 * 스크린샷의 오른쪽 아래(1인칭 손이 그려지는 곳)에서 자홍색 픽셀의 개수와 그 영역(왼쪽, 위, 오른쪽, 아래)을 돌려준다.
	 * 핫바의 아이템 그림은 화면 왼쪽 절반에 있어서 섞이지 않는다.
	 */
	private static int[] magentaArea(Path screenshot) {
		BufferedImage image = readImage(screenshot);
		int count = 0;
		int left = Integer.MAX_VALUE;
		int top = Integer.MAX_VALUE;
		int right = -1;
		int bottom = -1;

		for (int y = image.getHeight() / 2; y < image.getHeight(); y++) {
			for (int x = image.getWidth() / 2; x < image.getWidth(); x++) {
				int rgb = image.getRGB(x, y);
				int red = rgb >> 16 & 0xFF;
				int green = rgb >> 8 & 0xFF;
				int blue = rgb & 0xFF;

				if (red > 70 && blue > 60 && green * 2 < red && Math.abs(red - blue) < 70) {
					count++;
					left = Math.min(left, x);
					top = Math.min(top, y);
					right = Math.max(right, x);
					bottom = Math.max(bottom, y);
				}
			}
		}

		return count == 0 ? new int[] {0, 0, 0, 0, 0} : new int[] {count, left, top, right, bottom};
	}

	/**
	 * 스크린샷 왼쪽 가장자리 아래쪽 영역의 평균 밝기와 선명도(옆 픽셀과의 밝기 차이 평균)를 잰다.
	 * 메뉴 배경이 얼마나 어두워졌는지, 흐려졌는지를 숫자로 비교하는 데 쓴다.
	 */
	private static double[] brightnessAndSharpness(Path screenshot) {
		BufferedImage image = readImage(screenshot);
		// 모드 설정 화면의 패널이 가리지 않는 왼쪽 가장자리만 본다.
		int fromX = 4;
		int toX = 40;
		int fromY = image.getHeight() * 55 / 100;
		int toY = image.getHeight() * 90 / 100;
		double brightness = 0.0;
		double sharpness = 0.0;
		int count = 0;

		for (int y = fromY; y < toY; y++) {
			for (int x = fromX; x < toX; x++) {
				double here = luminance(image.getRGB(x, y));
				brightness += here;
				sharpness += Math.abs(here - luminance(image.getRGB(x + 1, y)));
				count++;
			}
		}

		return new double[] {brightness / count, sharpness / count};
	}

	private static double luminance(int rgb) {
		return 0.299 * (rgb >> 16 & 0xFF) + 0.587 * (rgb >> 8 & 0xFF) + 0.114 * (rgb & 0xFF);
	}

	/**
	 * 깨끗한 메뉴 배경: ESC 메뉴와 모드 설정을 열어도 뒤 화면이 흐려지거나 검게 가려지지 않아야 한다.
	 * 모듈을 끄면 바닐라처럼 흐려진다.
	 */
	private static void testMenuBackground(ClientGameTestContext context) {
		check(Modules.MENU_BACKGROUND.isEnabled(), "깨끗한 메뉴 배경은 기본으로 켜져 있어야 합니다");
		// HUD 와 채팅이 비교 영역에 끼어들지 않게 잠시 숨긴다 (F1 과 같은 상태).
		context.runOnClient(minecraft -> hideHud(minecraft, true));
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
			hideHud(minecraft, false);
		});
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);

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

	/** HUD 와 채팅을 숨기거나 다시 보인다 (F1 과 같은 상태). 26.3 은 숨김 상태를 Hud 가 들고 있고, 바꾸는 방법은 toggle 뿐이다. */
	private static void hideHud(Minecraft minecraft, boolean hidden) {
		if (minecraft.gui.hud.isHidden() != hidden) {
			minecraft.gui.hud.toggle();
		}
	}

	private static double round(double value) {
		return Math.round(value * 100.0) / 100.0;
	}

	/** 채팅창에 쌓인 메시지를 최근 것부터 글자로 돌려준다. (필드는 형식으로 찾는다.) */
	private static List<String> chatMessages(ClientGameTestContext context) {
		return context.computeOnClient(CafeteriaClientGameTest::readChat);
	}

	private static List<String> readChat(Minecraft minecraft) {
		ChatComponent chat = minecraft.gui.hud.getChat();
		List<String> messages = new ArrayList<>();

		try {
			for (Field field : ChatComponent.class.getDeclaredFields()) {
				if (!List.class.isAssignableFrom(field.getType())) {
					continue;
				}

				field.setAccessible(true);

				for (Object entry : (List<?>) field.get(chat)) {
					if (entry instanceof GuiMessage message) {
						messages.add(message.content().getString());
					}
				}
			}
		} catch (IllegalAccessException e) {
			throw new AssertionError("채팅 메시지를 읽을 수 없습니다", e);
		}

		return messages;
	}

	/** 채팅 시간: 채팅창에 올라오는 메시지 왼쪽에 시각이 붙는다. */
	private static void testChatTime(ClientGameTestContext context) {
		check(Modules.CHAT_TIME.isEnabled(), "채팅 시간은 기본으로 켜져 있어야 합니다");
		LocalTime time = LocalTime.of(14, 5, 9);
		check(Modules.CHAT_TIME.formatTime(time).equals("14:05"), "기본 시간 형식이 다릅니다: " + Modules.CHAT_TIME.formatTime(time));
		context.runOnClient(minecraft -> Modules.CHAT_TIME.format.set("hms24"));
		check(Modules.CHAT_TIME.formatTime(time).equals("14:05:09"), "초 포함 형식이 다릅니다: " + Modules.CHAT_TIME.formatTime(time));
		context.runOnClient(minecraft -> Modules.CHAT_TIME.format.set("hm12"));
		String twelveHour = context.computeOnClient(minecraft -> Modules.CHAT_TIME.formatTime(time));
		boolean korean = context.computeOnClient(minecraft -> minecraft.getLanguageManager().getSelected().startsWith("ko"));
		check(twelveHour.equals(korean ? "오후 2:05" : "2:05 PM"), "오전/오후 형식이 다릅니다: " + twelveHour);
		check(context.computeOnClient(minecraft -> Modules.CHAT_TIME.withTime(Component.literal("안녕"), time).getString()).equals("[" + twelveHour + "] 안녕"),
			"시간을 붙인 메시지가 예상과 다릅니다");
		context.runOnClient(minecraft -> Modules.CHAT_TIME.format.reset());

		context.runOnClient(minecraft -> {
			minecraft.gui.hud.getChat().clearMessages(false);
			minecraft.gui.hud.getChat().addClientSystemMessage(Component.literal("<Steve> 카페테리아 채팅 시간 테스트"));
			Modules.CHAT_TIME.brackets.set(false);
			minecraft.gui.hud.getChat().addClientSystemMessage(Component.literal("<Alex> 대괄호 없이"));
			Modules.CHAT_TIME.brackets.reset();
			Modules.CHAT_TIME.setEnabled(false);
			minecraft.gui.hud.getChat().addClientSystemMessage(Component.literal("<Steve> 시간 표시를 끈 메시지"));
			Modules.CHAT_TIME.setEnabled(true);
		});
		List<String> messages = chatMessages(context);
		check(messages.size() == 3, "채팅 메시지 수가 다릅니다: " + messages);
		check(messages.get(2).matches("\\[\\d\\d:\\d\\d] <Steve> 카페테리아 채팅 시간 테스트"), "채팅에 시간이 붙지 않았습니다: " + messages.get(2));
		check(messages.get(1).matches("\\d\\d:\\d\\d <Alex> 대괄호 없이"), "대괄호를 끈 형식이 다릅니다: " + messages.get(1));
		check(messages.get(0).equals("<Steve> 시간 표시를 끈 메시지"), "모듈을 껐는데 시간이 붙었습니다: " + messages.get(0));
		context.waitTicks(3);
		context.takeScreenshot("chat-time");
		context.runOnClient(minecraft -> minecraft.gui.hud.getChat().clearMessages(false));
	}

	/** 무한 채팅: 바닐라의 100줄 제한을 넘겨도 예전 채팅이 지워지지 않는다. */
	private static void testInfiniteChat(ClientGameTestContext context) {
		check(Modules.INFINITE_CHAT.isEnabled(), "무한 채팅은 기본으로 켜져 있어야 합니다");
		context.runOnClient(minecraft -> {
			minecraft.gui.hud.getChat().clearMessages(false);

			for (int i = 1; i <= 250; i++) {
				minecraft.gui.hud.getChat().addClientSystemMessage(Component.literal("무한 채팅 " + i + "번째 줄"));
			}
		});
		List<String> kept = chatMessages(context);
		check(kept.size() == 250, "250줄을 넣었는데 " + kept.size() + "줄만 남았습니다");
		check(kept.get(249).endsWith("무한 채팅 1번째 줄"), "가장 오래된 채팅이 지워졌습니다: " + kept.get(249));

		// 채팅창을 열고 맨 위로 올리면 첫 줄까지 보인다.
		context.setScreen(() -> new ChatScreen("", false));
		context.runOnClient(minecraft -> minecraft.gui.hud.getChat().scrollChat(100000));
		context.waitTicks(3);
		context.takeScreenshot("infinite-chat-scrolled-to-top");
		context.setScreen(() -> null);

		// 모듈을 끄면 다음 메시지부터 바닐라처럼 100줄만 남는다.
		context.runOnClient(minecraft -> {
			Modules.INFINITE_CHAT.setEnabled(false);
			minecraft.gui.hud.getChat().addClientSystemMessage(Component.literal("무한 채팅을 끈 뒤의 줄"));
			Modules.INFINITE_CHAT.setEnabled(true);
		});
		check(chatMessages(context).size() == 100, "모듈을 껐는데 100줄로 줄지 않았습니다: " + chatMessages(context).size());
		context.runOnClient(minecraft -> minecraft.gui.hud.getChat().clearMessages(false));
	}

	/** 한글 조합기: 영문 자판 글자를 두벌식으로 조합한다 (순수 계산). */
	private static void testHangulComposer() {
		String[][] cases = {
			{"dkssudgktpdy", "안녕하세요"}, {"rkskek", "가나다"}, {"dhk", "와"}, {"ekfr", "닭"}, {"ekfrdl", "닭이"},
			{"dlfrdj", "읽어"}, {"Rkrdl", "깍이"}, {"tkfkd", "사랑"}, {"ghkdlxld", "화이팅"}, {"rr", "ㄱㄱ"}, {"kk", "ㅏㅏ"}, {"QOrl", "뺴기"}, {"Qkrl", "빠기"}
		};

		for (String[] each : cases) {
			HangulComposer composer = new HangulComposer();
			StringBuilder text = new StringBuilder();

			for (char key : each[0].toCharArray()) {
				HangulComposer.Edit edit = composer.type(key);
				text.setLength(text.length() - edit.delete());
				text.append(edit.insert());
			}

			check(text.toString().equals(each[1]), "한글 조합이 다릅니다: " + each[0] + " → " + text + " (기대 " + each[1] + ")");
		}

		// 지우기는 조합 중인 글자를 한 단계씩 되돌린다: 닭 → 달 → 다 → ㄷ → (없음)
		HangulComposer composer = new HangulComposer();
		StringBuilder text = new StringBuilder();

		for (char key : "ekfr".toCharArray()) {
			HangulComposer.Edit edit = composer.type(key);
			text.setLength(text.length() - edit.delete());
			text.append(edit.insert());
		}

		for (String expected : new String[] {"달", "다", "ㄷ", ""}) {
			HangulComposer.Edit edit = composer.backspace();
			text.setLength(text.length() - edit.delete());
			text.append(edit.insert());
			check(text.toString().equals(expected), "한글 지우기가 다릅니다: " + text + " (기대 " + expected + ")");
		}

		check(composer.backspace() == null && HangulComposer.jamo('1') == 0, "조합이 끝난 뒤의 지우기나 숫자를 조합기가 받았습니다");
	}

	/** 한글 채팅: 채팅창에서 한/영 키로 바꾸고 영문 자판으로 치면 한글이 들어간다. 지우기는 조합 중인 글자를 한 단계씩 되돌린다. */
	private static void testKoreanChat(ClientGameTestContext context, TestInput input) {
		check(Modules.KOREAN_CHAT.isEnabled() && !Modules.KOREAN_CHAT.isKorean(), "한글 채팅은 켜져 있고 영문에서 시작해야 합니다");
		context.setScreen(() -> new ChatScreen("", false));
		input.pressKey(InputConstants.KEY_RALT);
		check(Modules.KOREAN_CHAT.isKorean(), "오른쪽 Alt 로 한글로 바뀌지 않았습니다");
		input.typeChars("dkssudgktpdy");
		check(chatInput(context).equals("안녕하세요"), "한글로 친 채팅이 다릅니다: " + chatInput(context));
		input.pressKey(InputConstants.KEY_BACKSPACE);
		check(chatInput(context).equals("안녕하세ㅇ"), "지우기가 조합 중인 글자를 되돌리지 않았습니다: " + chatInput(context));
		input.typeChars(" 1");
		context.takeScreenshot("korean-chat");

		// 실제 키보드처럼 글자마다 "키 눌림" 다음 "글자 입력"이 와도 조합된다 (키 눌림이 조합을 끊으면 ㅇㅏㄴ 처럼 낱자로 나온다).
		context.runOnClient(minecraft -> {
			for (var child : minecraft.gui.screen().children()) {
				if (child instanceof net.minecraft.client.gui.components.EditBox box) {
					box.setValue("");
				}
			}
		});

		for (char key : "dkssud".toCharArray()) {
			input.pressKey(InputConstants.KEY_A + (key - 'a'));
			input.typeChar(key);
		}

		check(chatInput(context).equals("안녕"), "키 눌림과 글자 입력이 함께 오면 조합이 끊깁니다: " + chatInput(context));
		// 26.3 의 쌍자음은 글자의 대소문자로 정한다 (Caps Lock 이 켜져 있으면 반대로). SDL 은 한 프레임에 쌓인 키를 모두 처리한 뒤에 이벤트를 넘기므로
		// 그 순간의 Shift 상태는 글자를 친 때와 다를 수 있다. 대문자는 쌍자음, Shift 를 누른 채 소문자가 와도 예사소리.
		// TestInput 은 Caps Lock 을 켤 수 없어서(SDL 키 상태) Caps Lock 이 꺼진 경우만 본다.
		input.typeChars(" Rk");
		input.holdShift();
		input.typeChars("r");
		input.releaseShift();
		input.typeChars("k");
		check(chatInput(context).equals("안녕 까가"), "쌍자음이 글자의 대소문자가 아니라 지금의 Shift 상태로 정해집니다: " + chatInput(context));
		context.runOnClient(minecraft -> {
			for (var child : minecraft.gui.screen().children()) {
				if (child instanceof net.minecraft.client.gui.components.EditBox box) {
					box.setValue("안녕");
				}
			}
		});
		// 한/영 키(SDL 이 LANG1 로 보내는 경우)로도 바뀐다.
		input.pressKey(SDLScancode.SDL_SCANCODE_LANG1);
		check(!Modules.KOREAN_CHAT.isKorean(), "한/영 키(LANG1)로 영문으로 바뀌지 않았습니다");
		input.pressKey(SDLScancode.SDL_SCANCODE_LANG1);
		check(Modules.KOREAN_CHAT.isKorean(), "한/영 키(LANG1)로 한글로 바뀌지 않았습니다");
		context.runOnClient(minecraft -> {
			for (var child : minecraft.gui.screen().children()) {
				if (child instanceof net.minecraft.client.gui.components.EditBox box) {
					box.setValue("안녕하세ㅇ 1");
				}
			}
		});
		input.pressKey(InputConstants.KEY_RALT);
		check(!Modules.KOREAN_CHAT.isKorean(), "오른쪽 Alt 로 영문으로 바뀌지 않았습니다");
		input.typeChars("ab");
		check(chatInput(context).equals("안녕하세ㅇ 1ab"), "영문으로 바꾼 뒤의 채팅이 다릅니다: " + chatInput(context));
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);

		// 채팅창이 닫혀 있어도(게임 중) 한/영 키가 먹는다. 한글 상태여도 움직임 키는 그대로 먹는다.
		input.pressKey(InputConstants.KEY_RALT);
		check(Modules.KOREAN_CHAT.isKorean(), "게임 중에 오른쪽 Alt 로 한글로 바뀌지 않았습니다");
		input.holdKey(options -> options.keyUp);
		context.waitTicks(2);
		boolean moving = context.computeOnClient(minecraft -> minecraft.options.keyUp.isDown());
		input.releaseKey(options -> options.keyUp);
		check(moving, "한글 상태에서 앞으로 가기 키가 먹지 않았습니다");
		input.pressKey(InputConstants.KEY_RALT);
		check(!Modules.KOREAN_CHAT.isKorean(), "게임 중에 오른쪽 Alt 로 영문으로 바뀌지 않았습니다");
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

	/**
	 * 한글 채팅: 글자 하나를 칠 때 입력칸의 "내용이 바뀜" 알림은 한 번만, 바뀐 뒤의 내용으로 간다.
	 * 조합 중인 글자를 지우고 다시 넣는 두 단계로 알리면, 키 한 번에 첫 알림만 받는 화면(Xaero 웨이포인트 이름칸)은 지운 직후의 내용을 저장한다.
	 */
	private static void testKoreanSingleChange(ClientGameTestContext context, TestInput input) {
		Modules.KOREAN_CHAT.setKorean(true);
		List<String> changes = new java.util.concurrent.CopyOnWriteArrayList<>();
		context.setScreen(() -> new ChatScreen("", false));
		context.runOnClient(minecraft -> {
			for (var child : minecraft.gui.screen().children()) {
				if (child instanceof net.minecraft.client.gui.components.EditBox box) {
					box.setResponder(changes::add);
				}
			}
		});
		input.typeChars("gksrmf");
		input.pressKey(InputConstants.KEY_BACKSPACE);
		check(changes.equals(List.of("ㅎ", "하", "한", "한ㄱ", "한그", "한글", "한그")), "글자 하나를 칠 때 입력칸 변경 알림이 한 번씩, 바뀐 뒤의 내용으로 가지 않았습니다: " + changes);
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		Modules.KOREAN_CHAT.setKorean(false);
	}

	/**
	 * 한글 채팅: 입력칸을 직접 만든 다른 모드의 화면에서는 윈도우 입력기에 맡기고(입력기를 켬),
	 * 게임 중·바닐라 화면·Cafeteria 화면·EditBox 에 글을 쓰는 중에는 Cafeteria 가 조합한다(입력기를 끔).
	 * 입력기를 실제로 켜고 끄는 것은 Windows 에서만 일어나서, 여기서는 어느 쪽으로 판단하는지만 본다.
	 */
	private static void testKoreanImeScreens(ClientGameTestContext context) {
		String wrong = context.computeOnClient(minecraft -> {
			StringBuilder result = new StringBuilder();
			net.minecraft.client.gui.components.EditBox box = new net.minecraft.client.gui.components.EditBox(minecraft.font, 0, 0, 100, 20, Component.empty());
			CustomFieldScreen custom = new CustomFieldScreen();

			if (KoreanChatModule.usesWindowsIme(null)) {
				result.append("게임 중, ");
			}

			if (KoreanChatModule.usesWindowsIme(new ChatScreen("", false))) {
				result.append("채팅창, ");
			}

			if (KoreanChatModule.usesWindowsIme(new InventoryScreen(minecraft.player))) {
				result.append("인벤토리, ");
			}

			if (KoreanChatModule.usesWindowsIme(new CafeteriaScreen(null))) {
				result.append("Cafeteria 설정, ");
			}

			custom.setFocused(custom.field);

			if (!KoreanChatModule.usesWindowsIme(custom)) {
				result.append("다른 모드가 직접 만든 입력칸에 글을 쓰는 중, ");
			}

			custom.setFocused(box);

			if (KoreanChatModule.usesWindowsIme(custom)) {
				result.append("다른 모드 화면의 EditBox 에 글을 쓰는 중, ");
			}

			// 목록 안의 입력칸(Cloth Config 설정처럼 목록 → 줄 → EditBox 로 초점이 이어지는 경우).
			EditBoxHolder holder = new EditBoxHolder(box);
			custom.setFocused(holder);
			holder.setFocused(box);

			if (KoreanChatModule.usesWindowsIme(custom)) {
				result.append("다른 모드 화면의 목록 안 EditBox 에 글을 쓰는 중, ");
			}

			return result.toString();
		});
		check(wrong.isEmpty(), "윈도우 입력기에 맡길 화면인지를 잘못 판단했습니다: " + wrong);
	}

	/** 다른 모드처럼 입력칸을 EditBox 없이 직접 만든 화면. */
	private static final class CustomFieldScreen extends net.minecraft.client.gui.screens.Screen {
		final net.minecraft.client.gui.components.events.GuiEventListener field = new net.minecraft.client.gui.components.events.GuiEventListener() {
			private boolean focused;

			@Override
			public void setFocused(boolean focused) {
				this.focused = focused;
			}

			@Override
			public boolean isFocused() {
				return focused;
			}
		};

		CustomFieldScreen() {
			super(Component.literal("직접 만든 입력칸"));
		}
	}

	/** EditBox 하나를 담은 목록 (초점이 목록을 거쳐 EditBox 로 이어진다). */
	private static final class EditBoxHolder extends net.minecraft.client.gui.components.events.AbstractContainerEventHandler {
		private final net.minecraft.client.gui.components.EditBox box;

		EditBoxHolder(net.minecraft.client.gui.components.EditBox box) {
			this.box = box;
		}

		@Override
		public List<? extends net.minecraft.client.gui.components.events.GuiEventListener> children() {
			return List.of(box);
		}
	}

	/**
	 * 한/영 전환 키: 채팅에서 오른쪽 Alt 를 누르면 한글 채팅이 바뀌고, 한/영 키(SDL LANG1)를 누르면 다시 바뀐다.
	 * (Windows 의 한/영 키가 보내는 0xE072 를 LANG1 로 바꾸는 곳(SDLEventHandlerMixin)은 TestInput 으로 낼 수 없어서 여기서 보지 않는다.)
	 */
	private static void testHangulToggleKeys(ClientGameTestContext context, TestInput input) {
		context.setScreen(() -> new ChatScreen("", false));
		context.waitTicks(2);
		boolean before = context.computeOnClient(minecraft -> Modules.KOREAN_CHAT.isKorean());
		input.pressKey(InputConstants.KEY_RALT);
		boolean afterAlt = context.computeOnClient(minecraft -> Modules.KOREAN_CHAT.isKorean());
		input.pressKey(SDLScancode.SDL_SCANCODE_LANG1);
		boolean afterLang = context.computeOnClient(minecraft -> Modules.KOREAN_CHAT.isKorean());
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		context.runOnClient(minecraft -> Modules.KOREAN_CHAT.setKorean(before));
		check(afterAlt != before, "채팅에서 오른쪽 Alt 를 눌렀는데 한글 채팅이 바뀌지 않았습니다: " + before + " → " + afterAlt);
		check(afterLang == before, "채팅에서 한/영 키(LANG1)를 눌렀는데 한글 채팅이 다시 바뀌지 않았습니다: " + afterAlt + " → " + afterLang);
	}

	/**
	 * 한글 채팅의 입력기 다시 걸기: 채팅을 열어 입력칸에 초점이 가면 26.3 은 TextInputManager.startTextInput 으로 글자 입력을 시작하면서
	 * 윈도우 입력기를 다시 붙인다. 그 직후에 Cafeteria 가 원하는 입력기 상태를 다시 거는 곳(TextInputManagerMixin)이 불려야 한다.
	 * 입력기를 실제로 켜고 끄는 것은 Windows 에서만 일어나서, 여기서는 다시 걸기를 요청한 횟수가 늘었는지만 본다.
	 */
	private static void testImeHookOnTextInput(ClientGameTestContext context) {
		int before = context.computeOnClient(minecraft -> ImeControl.reapplyRequests());
		context.setScreen(() -> new ChatScreen("", false));
		context.waitTicks(2);
		int after = context.computeOnClient(minecraft -> ImeControl.reapplyRequests());
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		check(after > before, "채팅을 열어 글자 입력이 시작됐는데 입력기 다시 걸기가 불리지 않았습니다: " + before + " → " + after);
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
		context.waitFor(minecraft -> minecraft.gui.screen() != null && minecraft.gui.screen().getClass().getName().equals("xaero.common.gui.GuiAddWaypoint"), 100);
		check(!context.computeOnClient(minecraft -> KoreanChatModule.usesWindowsIme(minecraft.gui.screen())), "Xaero 웨이포인트 이름칸(EditBox)에 쓰는 중인데 윈도우 입력기에 맡기려 합니다");
		Modules.KOREAN_CHAT.setKorean(true);
		// 이름칸을 비운다 (Ctrl+A, 지우기). Xaero 의 키 처리를 거치므로 저장될 이름도 함께 비워진다.
		input.holdControl();
		pressKeyWithModifiers(context, InputConstants.KEY_A);
		input.releaseControl();
		input.pressKey(InputConstants.KEY_BACKSPACE);
		input.typeChars("gksrmf");
		String[] names = context.computeOnClient(minecraft -> {
			try {
				Object screen = minecraft.gui.screen();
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
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		Modules.KOREAN_CHAT.setKorean(false);
	}

	/**
	 * 채팅 복사: 채팅창에서 메시지를 Ctrl+좌클릭하면 그 메시지 하나(줄바꿈된 줄 전부)의 글자가 시간 없이 클립보드에 들어간다.
	 * 서버가 아이콘으로 쓰는 개인 영역 글자(U+E000~U+F8FF)와 보이지 않는 글자(U+200B 등)는 빼고 넣는다.
	 * Ctrl 없이 누르거나 모듈이 꺼져 있으면 복사하지 않는다.
	 */
	private static void testChatCopy(ClientGameTestContext context, TestInput input) {
		check(Modules.CHAT_COPY.isEnabled() && Modules.CHAT_TIME.isEnabled(), "채팅 복사와 채팅 시간은 기본으로 켜져 있어야 합니다");
		String longMessage = "<Steve> " + "줄이 넘어가는 긴 채팅 복사 검사".repeat(8);
		context.runOnClient(minecraft -> {
			minecraft.gui.hud.getChat().clearMessages(false);
			minecraft.gui.hud.getChat().addClientSystemMessage(Component.literal("<Alex> 위의 메시지"));
			minecraft.gui.hud.getChat().addClientSystemMessage(Component.literal(longMessage));
			minecraft.gui.hud.getChat().addClientSystemMessage(Component.literal(" Imtlol: <​ 안녕"));
			minecraft.keyboardHandler.setClipboard("복사 전");
		});
		context.setScreen(() -> new ChatScreen("", false));
		context.runOnClient(minecraft -> minecraft.gui.hud.getChat().resetChatScroll());
		context.waitTicks(2);
		// 줄 번호는 아래에서부터 0: 0 은 아이콘 메시지, 1 ~ longLines 는 긴 메시지(1 이 마지막 줄), longLines + 1 은 맨 위 메시지.
		int longLines = context.computeOnClient(minecraft -> chatLineCount(minecraft)) - 2;
		check(longLines >= 2, "긴 메시지가 줄바꿈되지 않아 검사할 수 없습니다: " + longLines + "줄");
		clickChatLine(context, input, longLines, false);
		check(clipboard(context).equals("복사 전"), "Ctrl 없이 눌렀는데 복사됐습니다: " + clipboard(context));
		clickChatLine(context, input, longLines, true);
		check(clipboard(context).equals(longMessage), "긴 메시지의 첫 줄을 Ctrl+클릭했는데 메시지 전체가 시간 없이 복사되지 않았습니다: " + clipboard(context));
		context.takeScreenshot("chat-copy");
		context.runOnClient(minecraft -> minecraft.keyboardHandler.setClipboard("복사 전"));
		clickChatLine(context, input, 1, true);
		check(clipboard(context).equals(longMessage), "긴 메시지의 마지막 줄을 Ctrl+클릭했는데 메시지 전체가 복사되지 않았습니다: " + clipboard(context));
		clickChatLine(context, input, 0, true);
		check(clipboard(context).equals("Imtlol: < 안녕"), "아이콘 글자와 보이지 않는 글자를 빼고 복사하지 않았습니다: " + clipboard(context));
		clickChatLine(context, input, longLines + 1, true);
		check(clipboard(context).equals("<Alex> 위의 메시지"), "맨 위 메시지를 Ctrl+클릭했는데 다른 글자가 복사됐습니다: " + clipboard(context));
		context.runOnClient(minecraft -> {
			Modules.CHAT_COPY.setEnabled(false);
			minecraft.keyboardHandler.setClipboard("복사 전");
		});
		clickChatLine(context, input, 0, true);
		check(clipboard(context).equals("복사 전"), "채팅 복사를 껐는데 복사됐습니다: " + clipboard(context));
		context.runOnClient(minecraft -> Modules.CHAT_COPY.setEnabled(true));
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		context.runOnClient(minecraft -> minecraft.gui.hud.getChat().clearMessages(false));
	}

	/** 열린 채팅창에서 아래에서부터 line 번째 줄(줄바꿈된 줄 단위)의 왼쪽을 누른다. control 이면 Ctrl 을 누른 채로. */
	private static void clickChatLine(ClientGameTestContext context, TestInput input, int line, boolean control) {
		if (control) {
			input.holdControl();
		}

		context.runOnClient(minecraft -> {
			double scale = chatScale(minecraft);
			int lineHeight = (int) (9.0 * (minecraft.options.chatLineSpacing().get() + 1.0));
			double y = minecraft.getWindow().getGuiScaledHeight() - 40.0 - (line + 0.5) * scale * lineHeight;
			minecraft.gui.screen().mouseClicked(mouse(20.0 * scale, y, InputConstants.MOUSE_BUTTON_LEFT, heldModifiers(minecraft)), false);
		});

		if (control) {
			input.releaseControl();
		}
	}

	private static String clipboard(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> minecraft.keyboardHandler.getClipboard());
	}

	/** 채팅창에 보이는 줄(줄바꿈된 줄 단위)의 수. */
	private static int chatLineCount(Minecraft minecraft) {
		try {
			for (Field field : ChatComponent.class.getDeclaredFields()) {
				if (!List.class.isAssignableFrom(field.getType())) {
					continue;
				}

				field.setAccessible(true);
				List<?> list = (List<?>) field.get(minecraft.gui.hud.getChat());

				if (!list.isEmpty() && list.get(0) instanceof GuiMessage.Line) {
					return list.size();
				}
			}
		} catch (IllegalAccessException e) {
			throw new AssertionError("채팅 줄을 읽을 수 없습니다", e);
		}

		throw new AssertionError("채팅 줄 목록을 찾지 못했습니다");
	}

	/** 형식이 맞는 첫 필드의 값 (부모 클래스까지 찾는다). */
	private static Object fieldOfType(Object target, Class<?> type) {
		for (Class<?> c = target.getClass(); c != null; c = c.getSuperclass()) {
			for (java.lang.reflect.Field field : c.getDeclaredFields()) {
				if (field.getType() == type && !java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
					try {
						field.setAccessible(true);
						return field.get(target);
					} catch (IllegalAccessException e) {
						throw new RuntimeException(e);
					}
				}
			}
		}

		throw new AssertionError(type.getSimpleName() + " 필드를 찾지 못했습니다: " + target.getClass().getName());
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

	/** 채팅 입력줄의 글자. */
	private static String chatInput(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> {
			for (var child : minecraft.gui.screen().children()) {
				if (child instanceof net.minecraft.client.gui.components.EditBox box) {
					return box.getValue();
				}
			}

			return null;
		});
	}

	/**
	 * 채팅 검색: 채팅 검색 키(기본 Y)로 채팅을 열면 초점이 검색칸에 있고, 채팅창은 검색어와 맞는 메시지만 보여 준다 (맞는 부분은 노란색 밑줄).
	 * 검색 기록은 이번 실행 동안 채팅창에 들어온 메시지라서, 바닐라 채팅 기록에서 밀려나거나 채팅을 비워 사라진 메시지도 찾는다.
	 * 검색칸에 초점이 있으면 Enter·↑·↓·Tab 은 막는다. 채팅을 닫으면 검색이 풀리고, 손잡이로 옮긴 검색칸 자리는 저장된다.
	 */
	private static void testChatSearch(ClientGameTestContext context, TestInput input) {
		check(Modules.CHAT_SEARCH.isEnabled(), "채팅 검색은 기본으로 켜져 있어야 합니다");
		check(CafeteriaClient.chatSearchKey.getDefaultKey().getValue() == InputConstants.KEY_Y
			&& KeyMappingHelper.getBoundKeyOf(CafeteriaClient.chatSearchKey).getValue() == InputConstants.KEY_Y, "채팅 검색 키의 기본은 Y 여야 합니다");

		// 같은 키를 쓰는 다른 키 설정이 있으면 그 화면도 같이 열릴 수 있다 (Xaero's Minimap 의 미니맵 설정 키도 기본이 Y). 이 검사 동안에는 비워 둔다.
		Map<KeyMapping, InputConstants.Key> conflicts = context.computeOnClient(minecraft -> {
			Map<KeyMapping, InputConstants.Key> found = new java.util.HashMap<>();

			for (KeyMapping other : minecraft.options.keyMappings) {
				if (other != CafeteriaClient.chatSearchKey && !other.isUnbound() && other.same(CafeteriaClient.chatSearchKey)) {
					CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 키 겹침 {} ↔ {} (채팅 검색 검사 동안 비움)", CafeteriaClient.chatSearchKey.getName(), other.getName());
					found.put(other, KeyMappingHelper.getBoundKeyOf(other));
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
			ChatComponent chat = minecraft.gui.hud.getChat();
			Modules.INFINITE_CHAT.setEnabled(false);
			chat.clearMessages(false);
			chat.addClientSystemMessage(Component.literal("<Alex> 사과 먹자"));

			for (int i = 1; i <= 150; i++) {
				chat.addClientSystemMessage(Component.literal("채팅 검색 채움 " + i));
			}

			chat.addClientSystemMessage(Component.literal("<Steve> 바나나"));
			chat.addClientSystemMessage(Component.literal("<Alex> 사과 또 APPLE"));
			chat.addPlayerMessage(Component.literal("<Alex> 체리 지울 것"), signature, GuiMessageTag.system());
			boolean pushedOut = readChat(minecraft).stream().noneMatch(message -> message.endsWith("사과 먹자"));
			chat.clearMessages(false);
			// 검색 전부터 채팅창에 있던 줄. 검색을 풀면 이 줄 객체가 그대로 돌아와야 한다 (채팅 기록 전체를 다시 줄바꿈하지 않는다).
			chat.addClientSystemMessage(Component.literal("<Steve> 안녕"));
			chat.addClientSystemMessage(Component.literal("<Alex> 반가워"));
			// 보낸 채팅 기록: 채팅을 열 때 기록 수를 세어 두므로(↑ 로 넘기는 시작점) 열기 전에 넣는다.
			chat.addRecentChat("채팅 검색 중의 보낸 기록");
			return new int[] {pushedOut ? 1 : 0, chat.getRecentChat().size()};
		});
		check(prepared[0] == 1, "무한 채팅을 껐는데 맨 처음 메시지가 채팅 기록(100개)에서 밀려나지 않았습니다");

		// 게임 중에 채팅 검색 키를 누르면 채팅이 열리고 초점은 검색칸에 있다. 친 글자는 검색칸에만 들어가고, 채팅창은 검색어와 맞는 메시지만 보여 준다.
		input.pressKey(CafeteriaClient.chatSearchKey);
		context.waitForScreen(ChatScreen.class);
		check(context.computeOnClient(minecraft -> minecraft.gui.screen().getFocused() instanceof ChatSearchBar), "채팅 검색 키로 연 채팅에서 초점이 검색칸에 있지 않습니다");
		// 검색칸은 바닐라 위젯(채팅 입력칸) 뒤에 붙는다. 앞에 붙으면 첫 입력칸을 채팅 입력칸으로 보는 다른 모드와 검사가 검색칸을 집는다.
		check(context.computeOnClient(minecraft -> {
			List<? extends net.minecraft.client.gui.components.events.GuiEventListener> children = minecraft.gui.screen().children();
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
		check(chatInput(context).equals(draft) && context.computeOnClient(minecraft -> minecraft.gui.screen().getFocused() instanceof ChatSearchBar),
			"채팅 입력칸에 글을 넣지 못했거나 초점이 검색칸에서 옮겨졌습니다: '" + chatInput(context) + "'");
		int recent = prepared[1];
		input.pressKey(InputConstants.KEY_RETURN);
		input.pressKey(InputConstants.KEY_NUMPADENTER);
		check(context.computeOnClient(minecraft -> minecraft.gui.screen() instanceof ChatScreen), "검색칸에서 Enter 를 누르니 채팅이 닫혔습니다");
		check(chatInput(context).equals(draft) && context.computeOnClient(minecraft -> minecraft.gui.hud.getChat().getRecentChat().size()) == recent,
			"검색칸에서 Enter 를 누르니 채팅 입력칸의 글이 보내졌습니다: 입력칸 '" + chatInput(context) + "'");
		input.pressKey(InputConstants.KEY_UP);
		check(chatInput(context).equals(draft), "검색칸에서 ↑ 를 누르니 보낸 채팅 기록이 입력칸에 들어왔습니다: " + chatInput(context));
		input.pressKey(InputConstants.KEY_DOWN);
		input.pressKey(InputConstants.KEY_TAB);
		check(context.computeOnClient(minecraft -> minecraft.gui.screen().getFocused() instanceof ChatSearchBar), "검색칸에서 ↓ 나 Tab 을 누르니 초점이 검색칸에서 옮겨졌습니다");
		context.runOnClient(minecraft -> chatInputBox(minecraft).setValue(""));

		// 검색칸에 초점이 있을 때 채팅 입력칸을 누르면 입력칸으로, 검색칸을 누르면 다시 검색칸으로 초점이 옮겨진다 (실제 마우스 입력으로).
		int screenHeight = context.computeOnClient(minecraft -> minecraft.getWindow().getGuiScaledHeight());
		clickWithMouse(context, input, 40, screenHeight - 6);
		check(context.computeOnClient(minecraft -> minecraft.gui.screen().getFocused() instanceof net.minecraft.client.gui.components.EditBox box && !(box instanceof ChatSearchBar)),
			"검색칸에 초점이 있을 때 채팅 입력칸을 눌렀는데 초점이 입력칸으로 옮겨지지 않았습니다");
		int[] field = context.computeOnClient(minecraft -> new int[] {searchBar(minecraft).getX() + 10, searchBar(minecraft).getY() + 4});
		clickWithMouse(context, input, field[0], field[1]);
		check(context.computeOnClient(minecraft -> minecraft.gui.screen().getFocused() instanceof ChatSearchBar), "검색칸을 눌렀는데 초점이 검색칸으로 오지 않았습니다");

		// 대소문자는 가리지 않는다.
		search(context, "apple");
		lines = chatLineTexts(context);
		check(lines.size() == 1 && lines.get(0).contains("APPLE"), "대소문자를 가리지 않고 찾지 않았습니다 (apple): " + lines);

		// 검색어를 바꿔 걸러 표시를 다시 만들 때는 채팅 애니메이션이 돌지 않는다 (새 채팅이 아니다).
		context.runOnClient(minecraft -> Modules.CHAT_ANIMATION.setEnabled(true));
		context.waitTicks(10);
		float slide = context.computeOnClient(minecraft -> {
			searchBar(minecraft).setValue("사과");
			Modules.CHAT_SEARCH.setQuery(minecraft.gui.hud.getChat(), "사과");
			return Modules.CHAT_ANIMATION.offset(9.0);
		});
		context.runOnClient(minecraft -> Modules.CHAT_ANIMATION.setEnabled(false));
		check(slide == 0.0F, "검색어를 바꿨는데 채팅 애니메이션이 돌았습니다: " + slide);

		// 검색 중에 온 채팅은 검색어와 맞을 때만 보인다.
		context.runOnClient(minecraft -> minecraft.gui.hud.getChat().addClientSystemMessage(Component.literal("<Steve> 포도")));
		lines = chatLineTexts(context);
		check(lines.size() == 2, "검색 중에 온, 검색어와 맞지 않는 채팅이 보였습니다: " + lines);
		context.runOnClient(minecraft -> minecraft.gui.hud.getChat().addClientSystemMessage(Component.literal("<Alex> 사과 하나 더")));
		lines = chatLineTexts(context);
		check(lines.size() == 3 && lines.get(0).contains("사과 하나 더") && searchCount(context).equals(countLabel(context, 3)), "검색 중에 온, 검색어와 맞는 채팅이 보이지 않았습니다: " + lines + " / " + searchCount(context));

		// 맞는 부분은 노란색 밑줄로 보인다: 채팅 자리에 노란 픽셀이 있고, 그중 한 가로줄은 "사과" 폭만큼 이어진다 (밑줄).
		context.waitTicks(2);
		Path shot = context.takeScreenshot("chat-search");
		int[] yellow = yellowPixels(readImage(shot), context.computeOnClient(minecraft -> chatLinesArea(minecraft, 3)));
		int underline = context.computeOnClient(minecraft -> (int) (minecraft.font.width("사과") * chatScale(minecraft) * minecraft.getWindow().getGuiScale() * 0.8));
		check(yellow[0] > 0 && yellow[1] >= underline, "검색어와 맞는 부분이 노란색 밑줄로 보이지 않습니다: 노란 픽셀 " + yellow[0] + ", 가장 긴 가로줄 " + yellow[1] + " (밑줄이면 " + underline + " 이상)");

		// 서버가 지운 메시지는 검색 결과에서도 빠진다. 채팅창을 비워 바닐라 채팅 기록에는 없는 메시지도 서명으로 찾아 뺀다.
		search(context, "체리");
		check(chatLineTexts(context).size() == 1 && searchCount(context).equals(countLabel(context, 1)), "서명된 메시지를 찾지 못했습니다: " + chatLineTexts(context));
		context.runOnClient(minecraft -> minecraft.gui.hud.getChat().deleteMessage(signature));
		String none = context.computeOnClient(minecraft -> Component.translatable("cafeteria.chat_search.none").getString());
		check(chatLineTexts(context).isEmpty() && searchCount(context).equals(none), "서버가 지운 메시지가 검색 결과에 남았습니다: " + chatLineTexts(context) + " / " + searchCount(context));
		search(context, "사과");
		check(chatLineTexts(context).size() == 3, "검색어를 다시 '사과'로 바꿨는데 결과가 다릅니다: " + chatLineTexts(context));

		// 기본 자리: 오른쪽 끝을 채팅창 배경의 오른쪽 끝에 맞추고, 채팅창이 가장 높을 때(초점 높이)의 위 끝 바로 위.
		// 둘 다 바닐라 render 의 계산이다. 배경은 배율을 곱한 좌표에서 오른쪽으로 4 옮겨, 줄 너비(채팅 배율을 곱하기 전의 폭 ÷ 글자 배율, 올림)보다 4 + 4 넓게 칠한다.
		// 이 검사의 화면(427x240)에서는 채팅창(폭 320)이 검색칸보다 넓고 화면 안에 있어서, 왼쪽 여백이나 화면 끝에 맞춰 자르지 않는다.
		int[] start = barPosition(context);
		double[] chatEdges = context.computeOnClient(minecraft -> {
			double scale = chatScale(minecraft);
			int lineHeight = (int) (9.0 * (minecraft.options.chatLineSpacing().get() + 1.0));
			int lineCount = ChatComponent.getHeight(minecraft.options.chatHeightFocused().get()) / lineHeight;
			int lineWidth = Mth.ceil(ChatComponent.getWidth(minecraft.options.chatWidth().get()) / minecraft.options.chatScale().get().floatValue());
			return new double[] {
				(Math.floor((minecraft.getWindow().getGuiScaledHeight() - 40) / scale) - lineCount * lineHeight) * scale,
				(4 + lineWidth + 4 + 4) * (float) scale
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
			minecraft.gui.screen().mouseClicked(mouse(grabX, grabY, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseDragged(mouse(grabX + 20, grabY + 15, InputConstants.MOUSE_BUTTON_LEFT), 20, 15);
			minecraft.gui.screen().mouseDragged(mouse(grabX + 40, grabY + 30, InputConstants.MOUSE_BUTTON_LEFT), 20, 15);
			minecraft.gui.screen().mouseReleased(mouse(grabX + 40, grabY + 30, InputConstants.MOUSE_BUTTON_LEFT));
		});
		int[] moved = barPosition(context);
		check(moved[0] == start[0] + 40 && moved[1] == start[1] + 30, "손잡이를 끈 만큼 검색칸이 옮겨지지 않았습니다: " + Arrays.toString(start) + " → " + Arrays.toString(moved));

		// 옮긴 자리는 설정에 저장돼 다시 읽어도 같다. 창 크기가 바뀌어 검색칸을 다시 만들어도 검색어와 걸러 표시는 그대로다.
		context.runOnClient(minecraft -> {
			ConfigManager.save();
			Modules.CHAT_SEARCH.resetPosition();
			ConfigManager.load();
			minecraft.gui.screen().resize(minecraft.getWindow().getGuiScaledWidth(), minecraft.getWindow().getGuiScaledHeight());
		});
		check(Arrays.equals(barPosition(context), moved), "저장한 검색칸 자리를 다시 읽지 못했습니다: " + Arrays.toString(barPosition(context)) + " (기대 " + Arrays.toString(moved) + ")");
		String kept = context.computeOnClient(minecraft -> searchBar(minecraft).getValue());
		check(kept.equals("사과") && Modules.CHAT_SEARCH.query().equals("사과") && chatLineTexts(context).size() == 3,
			"창 크기가 바뀐 뒤 검색어나 걸러 표시가 그대로가 아닙니다: '" + kept + "', " + chatLineTexts(context));
		// 창 크기가 바뀌기 전에 검색칸에 초점이 있었으면 (손잡이를 눌렀다) 다시 만든 검색칸에도 초점이 있다. 바닐라는 채팅 입력칸에 준다.
		check(context.computeOnClient(minecraft -> minecraft.gui.screen().getFocused() instanceof ChatSearchBar), "창 크기가 바뀐 뒤 검색칸의 초점이 채팅 입력칸으로 옮겨졌습니다");

		// 모듈 설정의 "위치 초기화" 동작을 하면 기본 자리로 돌아간다.
		String resetLabel = context.computeOnClient(minecraft -> {
			ModuleAction reset = Modules.CHAT_SEARCH.actions().stream().filter(action -> action.id().equals("chat_search_reset_position")).findFirst().orElse(null);

			if (reset == null) {
				return null;
			}

			reset.run().run();
			minecraft.gui.screen().resize(minecraft.getWindow().getGuiScaledWidth(), minecraft.getWindow().getGuiScaledHeight());
			return reset.label().getString();
		});
		check(resetLabel != null && !resetLabel.equals("cafeteria.action.chat_search_reset_position"), "채팅 검색 설정에 번역된 \"위치 초기화\" 동작이 없습니다: " + resetLabel);
		check(Arrays.equals(barPosition(context), start), "위치 초기화 뒤 검색칸이 기본 자리로 돌아가지 않았습니다: " + Arrays.toString(barPosition(context)) + " (기대 " + Arrays.toString(start) + ")");

		// 채팅을 닫으면 검색이 풀리고, 채팅창은 원래대로 돌아온다: 검색 전의 줄은 같은 줄 객체 그대로, 그 아래에 검색 중에 온 채팅이 온 순서대로.
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		check(!Modules.CHAT_SEARCH.filtering() && Modules.CHAT_SEARCH.query().isEmpty(), "채팅을 닫았는데 검색이 풀리지 않았습니다: '" + Modules.CHAT_SEARCH.query() + "'");
		List<String> restored = chatLineTexts(context);
		List<GuiMessage.Line> restoredLines = chatLineObjects(context);
		check(restored.size() == 4 && restored.get(0).contains("<Alex> 사과 하나 더") && restored.get(1).contains("<Steve> 포도")
				&& sameLines(restoredLines.subList(2, 4), beforeSearch),
			"채팅을 닫은 뒤 채팅창이 원래대로(검색 전 줄 그대로, 그 아래에 검색 중에 온 채팅) 돌아오지 않았습니다: " + restored);

		// 검색을 푼 채팅에는 노란 강조가 남지 않는다. 다시 연 채팅의 검색칸은 비어 있다.
		context.setScreen(() -> new ChatScreen("", false));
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
			minecraft.gui.screen().resize(minecraft.getWindow().getGuiScaledWidth(), minecraft.getWindow().getGuiScaledHeight());
		});
		check(context.computeOnClient(minecraft -> searchBar(minecraft) == null && !Modules.CHAT_SEARCH.covers(lastBar[0] + ChatSearchBar.HANDLE_WIDTH + 10, lastBar[1] + ChatSearchBar.HEIGHT / 2.0)),
			"채팅이 열린 채로 채팅 검색을 끄고 채팅 화면을 다시 만들었는데 검색칸이나 그 자리가 남았습니다");
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		context.setScreen(() -> new ChatScreen("", false));
		check(context.computeOnClient(minecraft -> searchBar(minecraft) == null), "채팅 검색을 껐는데 채팅에 검색칸이 있습니다");
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		input.pressKey(CafeteriaClient.chatSearchKey);
		context.waitTicks(2);
		check(context.computeOnClient(minecraft -> minecraft.gui.screen() == null), "채팅 검색을 껐는데 채팅 검색 키로 화면이 열렸습니다");
		context.runOnClient(minecraft -> Modules.CHAT_SEARCH.setEnabled(true));

		// 아래의 "검색칸이 가린 글자" 검사에 쓸 메시지: 글자에 클릭(명령어 넣기)과 마우스 올림 툴팁이 달려 있다. 26.3 의 바닐라는 마우스 아래에서 그런 글자만 찾는다.
		// 채팅창(폭 320)보다 길어서 두 줄로 나뉘고, 첫 줄은 명령어 자동 완성 목록의 오른쪽(x 200)까지 이어진다.
		String coveredCommand = "/cafeteria-covered";
		context.runOnClient(minecraft -> minecraft.gui.hud.getChat().addClientSystemMessage(Component.literal("█".repeat(60)).withStyle(style -> style
			.withClickEvent(new ClickEvent.SuggestCommand(coveredCommand))
			.withHoverEvent(new HoverEvent.ShowText(Component.literal("가린 글자의 툴팁"))))));

		// 바닐라 채팅 키(T)로 열면 초점은 채팅 입력칸이다. 모듈을 껐다 켜도 검색 기록은 남아 있다.
		input.pressKey(options -> options.keyChat);
		context.waitForScreen(ChatScreen.class);
		check(context.computeOnClient(minecraft -> searchBar(minecraft) != null
			&& minecraft.gui.screen().getFocused() instanceof net.minecraft.client.gui.components.EditBox box && !(box instanceof ChatSearchBar)), "바닐라 채팅 키로 연 채팅에서 초점이 채팅 입력칸에 있지 않습니다");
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
		// 26.3 의 채팅 화면은 다시 만들 때(resize) 입력칸의 글을 그대로 두되 자동 완성 목록은 띄우지 않는다 (글을 고칠 때만 띄운다).
		// 1.21.4 는 다시 만들면서 글을 다시 넣어 목록이 떴다. 그래서 화면을 다시 만들어 검색칸을 옮긴 뒤에 "/" 를 넣는다.
		context.runOnClient(minecraft -> {
			Modules.CHAT_SEARCH.setPosition(2, gui[1] - 27, gui[0], gui[1]);
			minecraft.gui.screen().resize(gui[0], gui[1]);
			chatInputBox(minecraft).setValue("/");
		});
		context.waitFor(minecraft -> ((net.minecraft.client.gui.components.CommandSuggestions) fieldOfType(minecraft.gui.screen(), net.minecraft.client.gui.components.CommandSuggestions.class)).isVisible());
		check(barPosition(context)[1] == gui[1] - 27, "검색칸을 자동 완성 목록 자리로 옮기지 못했습니다: " + Arrays.toString(barPosition(context)));
		clickWithMouse(context, input, 30, gui[1] - 21);
		String suggested = chatInput(context);
		check(suggested.startsWith("/") && suggested.length() > 1 && context.computeOnClient(minecraft -> !(minecraft.gui.screen().getFocused() instanceof ChatSearchBar)),
			"명령어 자동 완성 목록이 검색칸을 덮은 자리를 눌렀는데 목록이 받지 않았습니다: 입력칸 '" + suggested + "'");

		// 검색칸이 가린 채팅 줄의 글자는 클릭과 마우스 올림 툴팁을 받지 않는다.
		// 26.3 의 채팅 화면에는 1.21.4 의 getComponentStyleAt(마우스 아래 글자를 찾는 메서드)이 없어서, 바닐라가 실제로 글자를 찾는 두 길로 잰다:
		// 클릭은 실제 마우스로 눌러 글자의 명령어 넣기가 입력칸에 들어오는지, 툴팁은 화면을 그 마우스 자리로 그려 바닐라가 툴팁 글자를 찾는지 본다.
		// 명령어 자동 완성 목록이 떠 있으면 검색칸이 클릭을 먼저 받지 않으므로(바닐라 순서), 그때도 가린 글자의 클릭이 걸리지 않는지 따로 본다.
		double[] onText = context.computeOnClient(minecraft -> {
			chatInputBox(minecraft).setValue("");

			for (int y = gui[1] - 15; y > 0; y--) {
				if (clickableStyleAt(minecraft, 200, y) != null) {
					return new double[] {200, y};
				}
			}

			return null;
		});
		check(onText != null, "채팅 줄의 글자 자리를 찾지 못했습니다");
		clickWithMouse(context, input, onText[0], onText[1]);
		check(chatInput(context).equals(coveredCommand) && context.computeOnClient(minecraft -> !Modules.CHAT_SEARCH.covers(onText[0], onText[1]) && hoveredStyleAt(minecraft, onText[0], onText[1]) != null),
			"가리지 않은 채팅 글자가 클릭이나 마우스 올림 툴팁을 받지 않습니다 (재는 방법이 맞지 않습니다): 입력칸 '" + chatInput(context) + "'");
		context.runOnClient(minecraft -> {
			chatInputBox(minecraft).setValue("");
			Modules.CHAT_SEARCH.setPosition(onText[0] - 18, onText[1] - 5, gui[0], gui[1]);
			minecraft.gui.screen().resize(gui[0], gui[1]);
		});
		clickWithMouse(context, input, onText[0], onText[1]);
		check(context.computeOnClient(minecraft -> Modules.CHAT_SEARCH.covers(onText[0], onText[1]) && hoveredStyleAt(minecraft, onText[0], onText[1]) == null) && chatInput(context).isEmpty(),
			"검색칸이 가린 채팅 줄의 글자가 클릭과 마우스 올림 툴팁을 받습니다: 입력칸 '" + chatInput(context) + "'");
		context.runOnClient(minecraft -> chatInputBox(minecraft).setValue("/"));
		context.waitFor(minecraft -> ((net.minecraft.client.gui.components.CommandSuggestions) fieldOfType(minecraft.gui.screen(), net.minecraft.client.gui.components.CommandSuggestions.class)).isVisible());
		clickWithMouse(context, input, onText[0], onText[1]);
		check(chatInput(context).equals("/"), "명령어 자동 완성 목록이 떠 있을 때 검색칸이 가린 채팅 줄의 글자가 클릭을 받았습니다 (또는 목록이 받았습니다): 입력칸 '" + chatInput(context) + "'");
		context.runOnClient(minecraft -> {
			chatInputBox(minecraft).setValue("");
			Modules.CHAT_SEARCH.resetPosition();
			minecraft.gui.screen().resize(gui[0], gui[1]);
		});

		// 검색하는 동안 바닐라가 표시 줄을 다시 만들었으면(채팅 배율 변경 등), 검색을 풀 때 채팅 기록으로 처음부터 다시 만든다 (검색 중에 온 채팅까지).
		search(context, "사과");
		context.runOnClient(minecraft -> {
			minecraft.gui.hud.getChat().rescaleChat();
			minecraft.gui.hud.getChat().addClientSystemMessage(Component.literal("<Steve> 수박"));
		});
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		List<String> rebuilt = chatLineTexts(context);
		check(rebuilt.size() == beforeSecondTexts.size() + 1 && rebuilt.get(0).contains("<Steve> 수박") && rebuilt.subList(1, rebuilt.size()).equals(beforeSecondTexts),
			"검색 중에 표시 줄을 다시 만든 뒤 검색을 풀었는데 채팅창이 채팅 기록대로 돌아오지 않았습니다: " + rebuilt + " (검색 전 " + beforeSecondTexts + ")");

		// 채팅 기록에 남아 있는 메시지를 서버가 지우면 바닐라는 그 자리를 "지워진 메시지" 표시로 바꾸고 표시 줄을 다시 만든다 (받은 지 60틱이 지난 메시지만 바로 지운다).
		// 검색 중이면 그 다시 만들기를 검색 결과로 채워서 지운 메시지가 빠지고 표시도 보이지 않는다. 검색을 풀면 바닐라처럼 표시가 보인다.
		byte[] laterBytes = new byte[256];
		Arrays.fill(laterBytes, (byte) 9);
		MessageSignature later = new MessageSignature(laterBytes);
		int addedAt = context.computeOnClient(minecraft -> {
			minecraft.gui.hud.getChat().addPlayerMessage(Component.literal("<Steve> 딸기 지울 것"), later, GuiMessageTag.system());
			return minecraft.gui.hud.getGuiTicks();
		});
		context.waitFor(minecraft -> minecraft.gui.hud.getGuiTicks() >= addedAt + 60);
		context.setScreen(() -> new ChatScreen("", false));
		search(context, "딸기");
		check(chatLineTexts(context).size() == 1 && searchCount(context).equals(countLabel(context, 1)), "채팅 기록에 있는 서명된 메시지를 찾지 못했습니다: " + chatLineTexts(context));
		context.runOnClient(minecraft -> minecraft.gui.hud.getChat().deleteMessage(later));
		check(chatLineTexts(context).isEmpty() && searchCount(context).equals(none),
			"서버가 지운, 채팅 기록에 있던 메시지가 검색 결과에 남았거나 지워진 메시지 표시가 보입니다: " + chatLineTexts(context) + " / " + searchCount(context));
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		String marker = context.computeOnClient(minecraft -> Component.translatable("chat.deleted_marker").getString());
		List<String> afterDelete = chatLineTexts(context);
		check(!afterDelete.isEmpty() && afterDelete.get(0).equals(marker) && afterDelete.stream().noneMatch(line -> line.contains("딸기")),
			"검색을 풀었는데 지운 메시지 자리에 바닐라의 지워진 메시지 표시가 없습니다: " + afterDelete);

		context.runOnClient(minecraft -> {
			conflicts.forEach(KeyMapping::setKey);
			KeyMapping.resetMapping();
			Modules.INFINITE_CHAT.setEnabled(true);
			ConfigManager.save();
			minecraft.gui.hud.getChat().clearMessages(false);
		});
	}

	/**
	 * 검색칸에 글자를 이어 치는 동안에는 찾지 않고, 3틱(0.15초) 멈추면 친 것을 한 번에 찾는다 (글자마다 찾으면 기록이 많을 때 칠 때마다 멈칫한다).
	 * Enter 를 치거나 다 지우면 기다리지 않는다. 기다리는 중에 창 크기가 바뀌면 친 글자로 이어서 찾고, 채팅을 닫으면 찾지 않는다.
	 */
	private static void testChatSearchTyping(ClientGameTestContext context, TestInput input) {
		context.runOnClient(minecraft -> {
			ChatComponent chat = minecraft.gui.hud.getChat();
			chat.clearMessages(false);
			chat.addClientSystemMessage(Component.literal("<Alex> typing one"));
			chat.addClientSystemMessage(Component.literal("<Steve> typing two"));
		});
		context.setScreen(() -> new ChatScreen("", false));
		context.runOnClient(minecraft -> minecraft.gui.screen().setFocused(searchBar(minecraft)));

		for (char letter : "typing".toCharArray()) {
			input.typeChar(letter);
			context.waitTick();
			check(Modules.CHAT_SEARCH.query().isEmpty(), "글자를 이어 치는 중에 찾았습니다: '" + Modules.CHAT_SEARCH.query() + "'");
		}

		context.waitTicks(3);
		check(Modules.CHAT_SEARCH.query().equals("typing") && chatLineTexts(context).size() == 2 && searchCount(context).equals(countLabel(context, 2)),
			"글자를 치다 멈췄는데 친 것을 찾지 않았습니다: '" + Modules.CHAT_SEARCH.query() + "', " + chatLineTexts(context) + " / " + searchCount(context));

		// Enter 를 누르면 멈추기를 기다리지 않고 바로 찾는다 (누르기는 1틱이다).
		input.typeChars(" one");
		input.pressKey(InputConstants.KEY_RETURN);
		check(Modules.CHAT_SEARCH.query().equals("typing one") && chatLineTexts(context).size() == 1 && context.computeOnClient(minecraft -> minecraft.gui.screen() instanceof ChatScreen),
			"검색칸에서 Enter 를 눌렀는데 바로 찾지 않았습니다: '" + Modules.CHAT_SEARCH.query() + "', " + chatLineTexts(context));

		// 다 지우면 바로 풀린다.
		pressWithControl(context, input, InputConstants.KEY_A);
		input.pressKey(InputConstants.KEY_BACKSPACE);
		check(!Modules.CHAT_SEARCH.filtering() && chatLineTexts(context).size() == 2, "검색칸을 다 지웠는데 바로 풀리지 않았습니다: '" + Modules.CHAT_SEARCH.query() + "', " + chatLineTexts(context));

		// 기다리는 중에 창 크기가 바뀌어도 친 글자는 남고, 멈추면 찾는다.
		input.typeChars("two");
		context.runOnClient(minecraft -> minecraft.gui.screen().resize(minecraft.getWindow().getGuiScaledWidth(), minecraft.getWindow().getGuiScaledHeight()));
		String kept = context.computeOnClient(minecraft -> searchBar(minecraft).getValue());
		check(kept.equals("two"), "찾기를 기다리는 중에 창 크기가 바뀌니 친 글자가 없어졌습니다: '" + kept + "'");
		context.waitTicks(4);
		check(Modules.CHAT_SEARCH.query().equals("two") && chatLineTexts(context).size() == 1, "창 크기가 바뀐 뒤 친 글자로 찾지 않았습니다: '" + Modules.CHAT_SEARCH.query() + "', " + chatLineTexts(context));

		// 기다리는 중에 채팅을 닫으면 찾지 않는다.
		input.typeChars("x");
		context.setScreen(() -> null);
		context.waitTicks(5);
		check(!Modules.CHAT_SEARCH.filtering() && Modules.CHAT_SEARCH.query().isEmpty() && chatLineTexts(context).size() == 2,
			"채팅을 닫은 뒤에 찾았습니다: '" + Modules.CHAT_SEARCH.query() + "', " + chatLineTexts(context));
		context.runOnClient(minecraft -> minecraft.gui.hud.getChat().clearMessages(false));
	}

	/** 검색칸에 text 를 넣고 찾을 때까지 기다린다. */
	private static void search(ClientGameTestContext context, String text) {
		context.runOnClient(minecraft -> searchBar(minecraft).setValue(text));
		waitForSearch(context);
	}

	/** 검색칸의 글자로 찾을 때까지 기다린다 (글자를 치다 멈춘 뒤에 찾는다). */
	private static void waitForSearch(ClientGameTestContext context) {
		context.waitFor(minecraft -> Modules.CHAT_SEARCH.query().equals(searchBar(minecraft).getValue()));
	}

	/** 열린 화면의 채팅 검색칸. 없으면 null. */
	private static ChatSearchBar searchBar(Minecraft minecraft) {
		if (minecraft.gui.screen() != null) {
			for (var child : minecraft.gui.screen().children()) {
				if (child instanceof ChatSearchBar bar) {
					return bar;
				}
			}
		}

		return null;
	}

	/** 열린 채팅의 검색칸 왼쪽 위 (화면 좌표). */
	private static int[] barPosition(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> new int[] {searchBar(minecraft).left(), searchBar(minecraft).top()});
	}

	/** 검색칸 오른쪽의 개수 글자. 검색 중이 아니면 빈 글자. */
	private static String searchCount(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> {
			Component count = Modules.CHAT_SEARCH.countText();
			return count == null ? "" : count.getString();
		});
	}

	/** 찾은 개수가 count 일 때 검색칸에 보일 개수 글자 (지금 언어로 번역한 것). */
	private static String countLabel(ClientGameTestContext context, int count) {
		return context.computeOnClient(minecraft -> Component.translatable("cafeteria.chat_search.count", count).getString());
	}

	/** 열린 채팅 화면의 채팅 입력칸. (필드는 형식으로 찾는다.) */
	private static net.minecraft.client.gui.components.EditBox chatInputBox(Minecraft minecraft) {
		return (net.minecraft.client.gui.components.EditBox) fieldOfType(minecraft.gui.screen(), net.minecraft.client.gui.components.EditBox.class);
	}

	/**
	 * 열린 채팅 화면이 화면 좌표 (x, y) 를 눌렀을 때 찾는 누를 수 있는 글자 모양. 없으면 null.
	 * 바닐라 ChatScreen.mouseClicked 와 같은 계산이다: 화면의 표시 방식(형식으로 찾는다)으로 ChatComponent.captureClickableText 에 ClickableStyleFinder 를 넘긴다.
	 * (26.3 에는 1.21.4 의 getComponentStyleAt 이 없다. 클릭 동작이나 끼워 넣을 글이 없는 글자는 찾지 않는다.)
	 */
	private static Style clickableStyleAt(Minecraft minecraft, double x, double y) {
		ActiveTextCollector.ClickableStyleFinder finder = new ActiveTextCollector.ClickableStyleFinder(minecraft.font, (int) x, (int) y);
		ChatComponent.DisplayMode mode = (ChatComponent.DisplayMode) fieldOfType(minecraft.gui.screen(), ChatComponent.DisplayMode.class);
		minecraft.gui.hud.getChat().captureClickableText(finder, minecraft.getWindow().getGuiScaledHeight(), minecraft.gui.hud.getGuiTicks(), mode);
		return finder.result();
	}

	/**
	 * 열린 화면을 마우스가 (x, y) 에 있는 것으로 한 번 그렸을 때, 바닐라가 마우스 아래에서 찾은 툴팁 글자 모양. 툴팁이 달린 글자가 없으면 null.
	 * 26.3 의 바닐라는 그리는 동안 마우스 아래 글자를 찾아 그리기 도구(GuiGraphicsExtractor)에 적어 두고 그 프레임 끝에 툴팁을 띄운다 (적어 둔 값은 모드의 접근자로 읽는다).
	 * 따로 만든 그리기 상태에 그리고 버리므로 화면에는 나오지 않는다.
	 */
	private static Style hoveredStyleAt(Minecraft minecraft, double x, double y) {
		GuiGraphicsExtractor graphics = new GuiGraphicsExtractor(minecraft, new GuiRenderState(), (int) x, (int) y);
		minecraft.gui.screen().extractRenderState(graphics);
		return ((GuiGraphicsExtractorAccessor) graphics).cafeteria$hoveredTextStyle();
	}

	/** 채팅창에 보이는 줄(줄바꿈된 줄 단위). 맨 아래 줄부터. (필드는 형식으로 찾는다.) */
	private static List<GuiMessage.Line> chatLines(Minecraft minecraft) {
		List<GuiMessage.Line> result = new ArrayList<>();

		try {
			for (Field field : ChatComponent.class.getDeclaredFields()) {
				if (!List.class.isAssignableFrom(field.getType())) {
					continue;
				}

				field.setAccessible(true);

				for (Object entry : (List<?>) field.get(minecraft.gui.hud.getChat())) {
					if (entry instanceof GuiMessage.Line line) {
						result.add(line);
					}
				}
			}
		} catch (IllegalAccessException e) {
			throw new AssertionError("채팅 줄을 읽을 수 없습니다", e);
		}

		return result;
	}

	private static List<GuiMessage.Line> chatLineObjects(ClientGameTestContext context) {
		return context.computeOnClient(CafeteriaClientGameTest::chatLines);
	}

	/** 채팅창에 보이는 줄의 글자. 맨 아래 줄부터. */
	private static List<String> chatLineTexts(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> {
			List<String> result = new ArrayList<>();

			for (GuiMessage.Line line : chatLines(minecraft)) {
				StringBuilder text = new StringBuilder();
				line.content().accept((index, style, codePoint) -> {
					text.appendCodePoint(codePoint);
					return true;
				});
				result.add(text.toString());
			}

			return result;
		});
	}

	/** 두 줄 목록이 같은 줄 객체를 같은 순서로 가지고 있는지 (줄은 record 라서 내용이 같아도 다른 객체일 수 있다). */
	private static boolean sameLines(List<GuiMessage.Line> lines, List<GuiMessage.Line> expected) {
		if (lines.size() != expected.size()) {
			return false;
		}

		for (int i = 0; i < lines.size(); i++) {
			if (lines.get(i) != expected.get(i)) {
				return false;
			}
		}

		return true;
	}

	/** 실제 마우스 입력처럼(바닐라 마우스 처리와 Fabric 화면 이벤트를 거쳐) 화면 좌표 (x, y) 를 왼쪽 버튼으로 누른다. */
	private static void clickWithMouse(ClientGameTestContext context, TestInput input, double x, double y) {
		double[] window = context.computeOnClient(minecraft -> new double[] {
			x * minecraft.getWindow().getScreenWidth() / minecraft.getWindow().getGuiScaledWidth(),
			y * minecraft.getWindow().getScreenHeight() / minecraft.getWindow().getGuiScaledHeight()
		});
		input.setCursorPos(window[0], window[1]);
		input.pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
	}

	/** 채팅창이 쓰는 글자 배율 (바닐라 ChatComponent.getScale 에 Cafeteria 의 채팅 배율을 곱한 값). 26.3 에서는 private 이라 불러서 읽는다 (난독화가 없어 이름으로 찾는다). */
	private static double chatScale(Minecraft minecraft) {
		return (double) callChat(minecraft, "getScale");
	}

	/** 채팅창의 폭 (바닐라 ChatComponent.getWidth 에 Cafeteria 의 채팅 배율을 곱한 값). */
	private static int chatWidth(Minecraft minecraft) {
		return (int) callChat(minecraft, "getWidth");
	}

	private static Object callChat(Minecraft minecraft, String name) {
		try {
			Method method = ChatComponent.class.getDeclaredMethod(name);
			method.setAccessible(true);
			return method.invoke(minecraft.gui.hud.getChat());
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("채팅창의 " + name + " 을 부를 수 없습니다", e);
		}
	}

	/** 채팅창 맨 아래 lines 줄이 차지하는 스크린샷 픽셀 범위 {왼쪽, 위, 오른쪽, 아래}. */
	private static int[] chatLinesArea(Minecraft minecraft, int lines) {
		double scale = chatScale(minecraft);
		double guiScale = minecraft.getWindow().getGuiScale();
		int lineHeight = (int) (9.0 * (minecraft.options.chatLineSpacing().get() + 1.0));
		double bottom = Math.floor((minecraft.getWindow().getGuiScaledHeight() - 40) / scale) * scale;
		double top = bottom - lines * lineHeight * scale;
		return new int[] {0, (int) Math.ceil(top * guiScale), (int) ((chatWidth(minecraft) + 12) * guiScale), (int) Math.floor(bottom * guiScale)};
	}

	/** 범위 안의 강조색(노란색) 픽셀 수와, 가로로 가장 길게 이어진 노란 픽셀 수 (밑줄이면 강조한 글자 폭만큼 이어진다). */
	private static int[] yellowPixels(BufferedImage image, int[] area) {
		int count = 0;
		int longest = 0;

		for (int y = Math.max(0, area[1]); y < Math.min(image.getHeight(), area[3]); y++) {
			int run = 0;

			for (int x = Math.max(0, area[0]); x < Math.min(image.getWidth(), area[2]); x++) {
				int rgb = image.getRGB(x, y);

				if ((rgb >> 16 & 0xFF) > 200 && (rgb >> 8 & 0xFF) > 200 && (rgb & 0xFF) < 140) {
					count++;
					run++;
					longest = Math.max(longest, run);
				} else {
					run = 0;
				}
			}
		}

		return new int[] {count, longest};
	}

	/** 탭 핑 숫자: 글자와 색. */
	private static void testTabPing() {
		check(Modules.TAB_PING.isEnabled(), "탭 핑 숫자는 기본으로 켜져 있어야 합니다");
		check(TabPingModule.text(-1).equals("?") && TabPingModule.text(42).equals("42") && TabPingModule.text(123456).equals("9999"), "핑 글자가 다릅니다");
		check(TabPingModule.color(50) == 0xFF55FF55 && TabPingModule.color(200) == 0xFFFFFF55 && TabPingModule.color(400) == 0xFFFFAA00
			&& TabPingModule.color(900) == 0xFFFF5555, "핑 색이 다릅니다");
	}

	/**
	 * 오른쪽 Shift 배치 화면의 채팅 검색칸 (1.9.1): 채팅 검색이 켜져 있으면 채팅을 열었을 때의 자리에 예시가 보이고, 다른 HUD 처럼 옮긴다
	 * (끌기, 방향키, 박스 선택, Ctrl+A, Shift 맞춤). 크기는 바꿀 수 없고(꼭짓점 손잡이·휠 없음), Delete 로 꺼지지 않고, 우클릭하면 채팅 검색 설정이 열리며,
	 * R·전체 위치 초기화로 기본 자리에 간다. GUI 높이 300 에서는 기본 자리가 배치 화면의 버튼 줄에 걸리는데, 검색칸은 버튼 밖으로 잡을 곳이 남으므로
	 * 버튼이 먼저 눌리고 검색칸은 버튼 밖으로 나온 끝을 잡는다. 버튼 밖에 잡을 곳이 없는 작은 요소는 반대로 버튼보다 먼저 잡힌다.
	 */
	private static void testChatSearchInHudEditor(ClientGameTestContext context, TestInput input) {
		check(Modules.CHAT_SEARCH.isEnabled(), "채팅 검색이 켜져 있어야 합니다");
		context.runOnClient(minecraft -> {
			Modules.CHAT_SEARCH.resetPosition();

			// 다른 요소와 겹치거나 그 가장자리에 붙지 않게, 옮길 수 없는 채팅창만 남긴다.
			for (HudElement element : Modules.HUD) {
				element.setEnabled(element == Modules.CHAT);
			}
		});
		context.setScreen(() -> new HudEditScreen(null));
		context.waitTicks(3);
		int[] home = chatSearchPosition(context);
		int[] box = {home[0], home[1], ChatSearchBar.WIDTH, ChatSearchBar.HEIGHT};
		BufferedImage editing = readImage(context.takeScreenshot("hud-edit-chat-search"));

		// 1) 검색칸을 끌면 끈 만큼 옮겨진다 (채팅을 열지 않아도). 손잡이가 아닌 글자 칸 자리를 잡아도 된다.
		//    아래 단계들은 배치 화면의 버튼 줄(안내문 아래)에 닿지 않는 높이에서 움직인다. 버튼과 겹치는 경우는 맨 끝에서 따로 본다.
		dragAt(context, home[0] + 60, home[1] + 6, 30, 20);
		int[] moved = chatSearchPosition(context);
		check(moved[0] == home[0] + 30 && moved[1] == home[1] + 20,
			"배치 화면에서 채팅 검색칸을 끌었는데 끈 만큼 옮겨지지 않았습니다: " + Arrays.toString(home) + " → " + Arrays.toString(moved));
		check(selection(context).equals(Set.of(Modules.CHAT_SEARCH_BAR)), "끈 채팅 검색칸만 선택돼야 합니다: " + names(selection(context)));
		check(Modules.CHAT_SEARCH_BAR.name().getString().equals(Modules.CHAT_SEARCH.name().getString()), "배치 화면의 채팅 검색칸 이름이 채팅 검색과 다릅니다");
		context.takeScreenshot("hud-edit-chat-search-moved");

		// 2) 방향키로 1픽셀, Shift 와 함께 누르면 10픽셀 옮긴다.
		input.pressKey(InputConstants.KEY_RIGHT);
		input.holdShift();
		pressKeyWithModifiers(context, InputConstants.KEY_DOWN);
		input.releaseShift();
		int[] nudged = chatSearchPosition(context);
		check(nudged[0] == moved[0] + 1 && nudged[1] == moved[1] + 10, "방향키로 채팅 검색칸이 옮겨지지 않았습니다: " + Arrays.toString(moved) + " → " + Arrays.toString(nudged));

		// 3) 크기는 바뀌지 않는다: 휠을 굴려도 그대로이고, 꼭짓점 자리를 끌면 크기 대신 자리가 옮겨진다 (꼭짓점 손잡이가 없다).
		HudElement bar = Modules.CHAT_SEARCH_BAR;
		context.runOnClient(minecraft -> minecraft.gui.screen().mouseScrolled(nudged[0] + 60, nudged[1] + 6, 0, 1));
		check(Arrays.equals(chatSearchPosition(context), nudged) && near(bar.scale.get(), 1.0), "휠을 굴렸더니 채팅 검색칸이 움직이거나 크기가 바뀌었습니다: "
			+ Arrays.toString(chatSearchPosition(context)) + ", " + bar.scale.get());
		dragAt(context, nudged[0] + ChatSearchBar.WIDTH - 1, nudged[1] + ChatSearchBar.HEIGHT - 1, 10, 10);
		int[] cornerMoved = chatSearchPosition(context);
		check(cornerMoved[0] == nudged[0] + 10 && cornerMoved[1] == nudged[1] + 10, "채팅 검색칸의 꼭짓점 자리를 끌었는데 자리가 옮겨지지 않았습니다: "
			+ Arrays.toString(nudged) + " → " + Arrays.toString(cornerMoved));
		check(near(bar.scale.get(), 1.0) && context.computeOnClient(minecraft -> bar.width(minecraft) == ChatSearchBar.WIDTH && bar.height(minecraft) == ChatSearchBar.HEIGHT),
			"채팅 검색칸의 크기가 바뀌었습니다: " + bar.scale.get());

		// 4) Delete 를 눌러도 꺼지지 않는다 (채팅창처럼). 끄는 것은 설정에서 한다.
		input.pressKey(InputConstants.KEY_DELETE);
		check(Modules.CHAT_SEARCH.isEnabled() && Arrays.equals(chatSearchPosition(context), cornerMoved), "배치 화면에서 Delete 를 눌렀더니 채팅 검색이 꺼지거나 검색칸이 움직였습니다");

		// 5) Ctrl+A 와 박스 선택에 들어간다. 고르고 R 을 누르면 기본 자리로 돌아간다.
		input.holdControl();
		pressKeyWithModifiers(context, InputConstants.KEY_A);
		input.releaseControl();
		check(selection(context).equals(Set.of(Modules.CHAT_SEARCH_BAR)), "Ctrl+A 로 채팅 검색칸이 선택되지 않았습니다: " + names(selection(context)));
		double boxX = cornerMoved[0] - 20;
		double boxY = cornerMoved[1] + 2;
		context.runOnClient(minecraft -> {
			// 빈 곳을 눌렀다 떼면 선택이 풀리고, 빈 곳에서 검색칸까지 끌면 박스에 닿은 검색칸이 선택된다.
			minecraft.gui.screen().mouseClicked(mouse(boxX, boxY, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseReleased(mouse(boxX, boxY, InputConstants.MOUSE_BUTTON_LEFT));
		});
		check(selection(context).isEmpty(), "빈 곳을 눌렀는데 선택이 풀리지 않았습니다: " + names(selection(context)));
		dragAt(context, boxX, boxY, 30, 6);
		check(selection(context).equals(Set.of(Modules.CHAT_SEARCH_BAR)), "박스 선택에 채팅 검색칸이 들어가지 않았습니다: " + names(selection(context)));
		input.pressKey(InputConstants.KEY_R);
		check(Arrays.equals(chatSearchPosition(context), home), "R 을 눌렀는데 채팅 검색칸이 기본 자리로 돌아가지 않았습니다: " + Arrays.toString(chatSearchPosition(context)) + " (기대 " + Arrays.toString(home) + ")");

		// 6) Shift 를 누른 채 끌면 화면 가장자리에 붙는다 (왼쪽 끝에서 3픽셀 떨어진 자리 → 왼쪽 끝).
		input.holdShift();
		dragAt(context, home[0] + 60, home[1] + 6, 3 - home[0], 20);
		input.releaseShift();
		int[] snapped = chatSearchPosition(context);
		check(snapped[0] == 0 && snapped[1] == home[1] + 20, "Shift 를 누른 채 끌었는데 채팅 검색칸이 화면 왼쪽 끝에 붙지 않았습니다: " + Arrays.toString(snapped));
		input.pressKey(InputConstants.KEY_R);

		// 7) 우클릭하면 채팅 검색 설정 화면이 열린다 (크기가 있는 HUD 설정이 아니라). 닫으면 배치 화면으로 돌아온다.
		context.runOnClient(minecraft -> minecraft.gui.screen().mouseClicked(mouse(home[0] + 60, home[1] + 6, InputConstants.MOUSE_BUTTON_RIGHT), false));
		context.waitForScreen(ModuleSettingsScreen.class);
		String title = context.computeOnClient(minecraft -> minecraft.gui.screen().getTitle().getString());
		check(title.equals(Modules.CHAT_SEARCH.name().getString()), "채팅 검색칸을 우클릭해서 연 설정이 채팅 검색 설정이 아닙니다: " + title);
		context.clickScreenButton("gui.done");
		context.waitForScreen(HudEditScreen.class);

		// 8) 채팅 검색을 끄면 배치 화면에 나오지 않는다 (그 자리를 끌어도 잡히지 않는다).
		context.runOnClient(minecraft -> Modules.CHAT_SEARCH.setEnabled(false));
		dragAt(context, home[0] + 60, home[1] + 6, 30, 20);
		context.runOnClient(minecraft -> Modules.CHAT_SEARCH.setEnabled(true));
		check(Arrays.equals(chatSearchPosition(context), home), "채팅 검색을 껐는데 배치 화면에서 검색칸이 잡혔습니다: " + Arrays.toString(chatSearchPosition(context)));

		// 9) 옮긴 자리는 저장되고, 채팅을 열면 검색칸이 그 자리에 있다.
		dragAt(context, home[0] + 60, home[1] + 6, 30, 20);
		int[] placed = chatSearchPosition(context);
		check(placed[0] == home[0] + 30 && placed[1] == home[1] + 20, "채팅 검색칸을 다시 끌었는데 옮겨지지 않았습니다: " + Arrays.toString(placed));
		context.clickScreenButton("gui.done");
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		context.runOnClient(minecraft -> {
			Modules.CHAT_SEARCH.resetPosition();
			ConfigManager.load();
		});
		check(Arrays.equals(chatSearchPosition(context), placed), "배치 화면에서 옮긴 채팅 검색칸 자리가 저장되지 않았습니다: " + Arrays.toString(chatSearchPosition(context)));
		context.setScreen(() -> new ChatScreen("", false));
		check(Arrays.equals(barPosition(context), placed), "채팅을 열었는데 검색칸이 배치 화면에서 옮긴 자리에 있지 않습니다: " + Arrays.toString(barPosition(context)));
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);

		// 10) 설정 화면의 "전체 위치 초기화"는 채팅 검색칸도 기본 자리로 돌린다.
		context.setScreen(() -> new CafeteriaScreen(new HudEditScreen(null)));
		context.clickScreenButton("cafeteria.screen.reset_all");
		context.waitForScreen(ConfirmScreen.class);
		context.clickScreenButton("cafeteria.screen.reset_all.confirm");
		context.waitForScreen(CafeteriaScreen.class);
		check(Arrays.equals(chatSearchPosition(context), home), "전체 위치 초기화를 눌렀는데 채팅 검색칸이 기본 자리가 아닙니다: " + Arrays.toString(chatSearchPosition(context)));
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		context.waitTicks(3);

		// 11) 예시는 배치 화면에서만 보인다: 손잡이 점(회색)이 배치 화면에는 있고 평소 게임 화면의 같은 자리에는 없다.
		BufferedImage plain = readImage(context.takeScreenshot("chat-search-no-preview"));
		int previewGrip = gripPixels(context, editing, box);
		int plainGrip = gripPixels(context, plain, box);
		check(previewGrip >= 40 && plainGrip < 10, "채팅 검색칸 예시가 배치 화면에서만 보여야 합니다 (손잡이 점): 배치 화면 " + previewGrip + "픽셀, 평소 " + plainGrip + "픽셀");

		// 12) GUI 높이 300 (1440x900 같은 화면)에서는 기본 자리가 배치 화면의 [설정]·[완료] 버튼 줄에 걸린다.
		//     검색칸은 버튼 줄보다 넓어 버튼 밖으로 잡을 곳이 남으므로, 버튼이 검색칸 위에 그려지고 먼저 눌린다. 검색칸은 버튼 밖으로 나온 오른쪽 끝을 잡아 옮긴다.
		int[] window = context.computeOnClient(minecraft -> new int[] {minecraft.getWindow().getWidth(), minecraft.getWindow().getHeight(), (int) minecraft.getWindow().getGuiScale()});
		input.resizeWindow(window[0], 300 * window[2]);
		context.waitTicks(2);
		int guiHeight = context.computeOnClient(minecraft -> minecraft.getWindow().getGuiScaledHeight());
		check(guiHeight == 300, "GUI 높이를 300 으로 바꾸지 못했습니다: " + guiHeight);
		context.setScreen(() -> new HudEditScreen(null));
		context.waitTicks(3);
		int[] tall = chatSearchPosition(context);
		int[] settings = buttonBox(context, "cafeteria.hud_edit.settings");
		int[] done = buttonBox(context, "gui.done");
		check(barOverlaps(tall, settings) && barOverlaps(tall, done), "GUI 높이 300 에서 채팅 검색칸 기본 자리가 버튼과 겹치지 않습니다 (이 검사의 전제): 검색칸 "
			+ Arrays.toString(tall) + ", [설정] " + Arrays.toString(settings) + ", [완료] " + Arrays.toString(done));
		context.takeScreenshot("hud-edit-chat-search-buttons");
		clickAt(context, settings[0] + settings[2] / 2.0, settings[1] + settings[3] / 2.0);
		check(context.computeOnClient(minecraft -> minecraft.gui.screen() instanceof CafeteriaScreen), "채팅 검색칸이 걸친 [설정] 버튼을 눌렀는데 설정 화면이 열리지 않았습니다");
		context.setScreen(() -> new HudEditScreen(null));
		clickAt(context, done[0] + done[2] / 2.0, done[1] + done[3] / 2.0);
		check(context.computeOnClient(minecraft -> minecraft.gui.screen() == null), "채팅 검색칸이 걸친 [완료] 버튼을 눌렀는데 배치 화면이 닫히지 않았습니다");
		context.setScreen(() -> new HudEditScreen(null));
		double endX = tall[0] + ChatSearchBar.WIDTH - 6;
		check(endX >= Math.max(settings[0] + settings[2], done[0] + done[2]), "채팅 검색칸의 오른쪽 끝이 버튼 밖으로 나오지 않았습니다: " + endX);
		dragAt(context, endX, tall[1] + 6, 0, 40);
		check(Arrays.equals(chatSearchPosition(context), new int[] {tall[0], tall[1] + 40}), "버튼 밖으로 나온 채팅 검색칸 끝을 잡아 끌었는데 옮겨지지 않았습니다: "
			+ Arrays.toString(tall) + " → " + Arrays.toString(chatSearchPosition(context)));
		context.runOnClient(minecraft -> Modules.CHAT_SEARCH.resetPosition());

		//     반대로 [설정] 버튼 위에 다 올라간 작은 요소(FPS)는 버튼 밖에 잡을 곳이 없어서 버튼 위에 그리고 버튼보다 먼저 잡는다 (다시 옮길 수 있게).
		//     기본 자리의 검색칸과도 겹치지만, 검색칸보다 위에 있는 FPS 가 잡힌다.
		context.runOnClient(minecraft -> {
			Modules.FPS.setEnabled(true);
			Modules.FPS.setPosition(minecraft, settings[0] + 10, settings[1] + 3, minecraft.gui.screen().width, minecraft.gui.screen().height);
		});
		int[] onButton = position(context, Modules.FPS);
		check(context.computeOnClient(minecraft -> onButton[0] >= settings[0] && onButton[0] + Modules.FPS.width(minecraft) <= settings[0] + settings[2]
			&& onButton[1] >= settings[1] && onButton[1] + Modules.FPS.height(minecraft) <= settings[1] + settings[3]),
			"FPS 를 [설정] 버튼 위에 다 올려놓지 못했습니다 (이 검사의 전제): FPS " + Arrays.toString(onButton) + ", [설정] " + Arrays.toString(settings));
		context.takeScreenshot("hud-edit-element-over-button");
		dragAt(context, onButton[0] + 3, onButton[1] + 3, 0, 60);
		check(context.computeOnClient(minecraft -> minecraft.gui.screen() instanceof HudEditScreen), "버튼 위에 올려 둔 FPS 를 눌렀는데 [설정] 버튼이 눌렸습니다");
		// FPS 숫자의 자릿수가 바뀌면 상자 폭이 바뀌어 가로 자리가 1~2픽셀 움직일 수 있다. 끈 쪽(세로)은 정확히 본다.
		int[] dropped = position(context, Modules.FPS);
		check(Math.abs(dropped[0] - onButton[0]) <= 3 && dropped[1] == onButton[1] + 60, "버튼 위에 올려 둔 FPS 를 끌었는데 옮겨지지 않았습니다: "
			+ Arrays.toString(onButton) + " → " + Arrays.toString(dropped));
		context.runOnClient(minecraft -> {
			Modules.FPS.resetPosition();
			Modules.FPS.setEnabled(false);
		});
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		input.resizeWindow(window[0], window[1]);
		context.waitTicks(2);
		check(context.computeOnClient(minecraft -> minecraft.getWindow().getWidth() == window[0] && minecraft.getWindow().getHeight() == window[1]),
			"창 크기를 되돌리지 못했습니다");

		context.runOnClient(minecraft -> {
			for (HudElement element : Modules.HUD) {
				element.setEnabled(defaultHudEnabled(element));
			}

			ConfigManager.save();
		});
	}

	/** 열린 화면의 (x, y) 에서 마우스 왼쪽을 누른 채 (dx, dy) 만큼 두 번에 나눠 끌고 뗀다. */
	private static void dragAt(ClientGameTestContext context, double x, double y, double dx, double dy) {
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(x, y, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseDragged(mouse(x + dx / 2.0, y + dy / 2.0, InputConstants.MOUSE_BUTTON_LEFT), dx / 2.0, dy / 2.0);
			minecraft.gui.screen().mouseDragged(mouse(x + dx, y + dy, InputConstants.MOUSE_BUTTON_LEFT), dx / 2.0, dy / 2.0);
			minecraft.gui.screen().mouseReleased(mouse(x + dx, y + dy, InputConstants.MOUSE_BUTTON_LEFT));
		});
	}

	/** 열린 화면의 (x, y) 를 마우스 왼쪽으로 눌렀다 뗀다. 무엇이 눌릴지는 화면이 정한다 (clickScreenButton 과 달리 버튼을 직접 누르지 않는다). */
	private static void clickAt(ClientGameTestContext context, double x, double y) {
		context.runOnClient(minecraft -> {
			var screen = minecraft.gui.screen();
			screen.mouseClicked(mouse(x, y, InputConstants.MOUSE_BUTTON_LEFT), false);
			screen.mouseReleased(mouse(x, y, InputConstants.MOUSE_BUTTON_LEFT));
		});
	}

	/** 열린 화면에서 글자가 그 번역 키인 버튼의 [왼쪽, 위, 폭, 높이]. */
	private static int[] buttonBox(ClientGameTestContext context, String translationKey) {
		int[] found = context.computeOnClient(minecraft -> {
			String text = Component.translatable(translationKey).getString();

			for (var child : minecraft.gui.screen().children()) {
				if (child instanceof AbstractButton button && button.getMessage().getString().equals(text)) {
					return new int[] {button.getX(), button.getY(), button.getWidth(), button.getHeight()};
				}
			}

			return null;
		});
		check(found != null, "버튼을 찾지 못했습니다: " + translationKey);
		return found;
	}

	/** (왼쪽, 위) 에 놓인 채팅 검색칸이 상자 [왼쪽, 위, 폭, 높이] 와 겹치는지. */
	private static boolean barOverlaps(int[] bar, int[] box) {
		return bar[0] < box[0] + box[2] && bar[0] + ChatSearchBar.WIDTH > box[0] && bar[1] < box[1] + box[3] && bar[1] + ChatSearchBar.HEIGHT > box[1];
	}

	/** 저장된 채팅 검색칸 자리 (채팅을 열지 않아도 구한다). */
	private static int[] chatSearchPosition(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> Modules.CHAT_SEARCH.position(minecraft, minecraft.getWindow().getGuiScaledWidth(), minecraft.getWindow().getGuiScaledHeight()));
	}

	/** 채팅 검색칸 손잡이 점의 색(0x909090)인 픽셀 수. box 는 GUI 좌표 [왼쪽, 위, 폭, 높이]. */
	private static int gripPixels(ClientGameTestContext context, BufferedImage image, int[] box) {
		int scale = context.computeOnClient(minecraft -> (int) minecraft.getWindow().getGuiScale());
		int count = 0;

		for (int y = Math.max(0, box[1] * scale); y < Math.min(image.getHeight(), (box[1] + box[3]) * scale); y++) {
			for (int x = Math.max(0, box[0] * scale); x < Math.min(image.getWidth(), (box[0] + box[2]) * scale); x++) {
				int rgb = image.getRGB(x, y);

				if (Math.abs((rgb >> 16 & 0xFF) - 0x90) <= 3 && Math.abs((rgb >> 8 & 0xFF) - 0x90) <= 3 && Math.abs((rgb & 0xFF) - 0x90) <= 3) {
					count++;
				}
			}
		}

		return count;
	}

	/**
	 * 프리룩과 핫바 빠른 변경은 일부러 같은 키(기본 왼쪽 Alt)를 쓴다 (핫바 빠른 변경은 기본으로 꺼져 있다). 그래서 이 둘은 두 모듈이 모두 켜져 있을 때만
	 * 키가 겹친다고 표시한다: 바닐라 조작 설정의 그 줄(색을 칠한 [ ] 와 겹친 키 설정을 적은 툴팁, 그 옆의 막대)과 모드 설정 화면의 키 버튼. 다른 겹침은 지금처럼 표시한다.
	 *  1) 기본(프리룩 켜짐, 핫바 빠른 변경 꺼짐)과, 프리룩을 끄고 핫바 빠른 변경만 켠 경우: 조작 설정의 프리룩 줄도 프리룩 설정 화면의 키 버튼도 겹침으로 표시하지 않는다.
	 *  2) 둘 다 켜면 둘 다 겹침으로 표시하고 툴팁에 핫바 빠른 변경이 있다.
	 *  3) 핫바 빠른 변경 설정 화면에서 [사용] 을 누르면 그 화면의 키 버튼도 바로 따라 바뀐다. 끝나면 되돌린다.
	 * 26.3 의 바닐라 조작 설정은 겹침을 빨강이 아니라 노랑으로 칠하고, 두 키가 모두 기본값이면 겹침으로 보지 않는다 (checkFreelookKeyConflict 참고).
	 */
	private static void testFreelookHotbarCycleKeyConflict(ClientGameTestContext context) {
		check(Modules.FREELOOK.isEnabled() && !Modules.HOTBAR_CYCLE.isEnabled(), "프리룩은 기본으로 켜져 있고 핫바 빠른 변경은 꺼져 있어야 합니다");
		check(CafeteriaClient.freelookKey.same(CafeteriaClient.hotbarCycleKey), "프리룩 키와 핫바 빠른 변경 키는 기본으로 같은 키(왼쪽 Alt)여야 합니다");
		List<String> others = context.computeOnClient(minecraft -> {
			List<String> names = new ArrayList<>();

			for (KeyMapping other : minecraft.options.keyMappings) {
				if (other != CafeteriaClient.freelookKey && other != CafeteriaClient.hotbarCycleKey && other.same(CafeteriaClient.freelookKey)) {
					names.add(other.getName());
				}
			}

			return names;
		});
		check(others.isEmpty(), "핫바 빠른 변경 말고도 프리룩 키를 쓰는 키 설정이 있어서 이 검사를 할 수 없습니다: " + others);
		String label = context.computeOnClient(minecraft -> Component.translatable("cafeteria.screen.key", "").getString());

		try {
			checkFreelookKeyConflict(context, label, false, "기본(핫바 빠른 변경 꺼짐)", "default");
			context.runOnClient(minecraft -> {
				Modules.FREELOOK.setEnabled(false);
				Modules.HOTBAR_CYCLE.setEnabled(true);
			});
			checkFreelookKeyConflict(context, label, false, "프리룩을 끄고 핫바 빠른 변경만 켜면", "freelook-off");
			context.runOnClient(minecraft -> Modules.FREELOOK.setEnabled(true));
			checkFreelookKeyConflict(context, label, true, "프리룩과 핫바 빠른 변경을 둘 다 켜면", "conflict");

			// 3) 핫바 빠른 변경 설정 화면의 [사용]: 끄면 그 자리에서 키 버튼이 노랗지 않게, 다시 켜면 노랗게 바뀐다.
			context.setScreen(() -> new ModuleSettingsScreen(null, Modules.HOTBAR_CYCLE));
			String both = keyButtonText(context, label);
			check(both != null && both.startsWith(label + "[ ") && keyButtonHasTooltip(context, label), "둘 다 켜져 있는데 핫바 빠른 변경 설정 화면의 키 버튼이 겹침으로 표시되지 않았습니다: " + both);
			context.clickScreenButton("cafeteria.screen.module_enabled");
			String off = keyButtonText(context, label);
			check(!Modules.HOTBAR_CYCLE.isEnabled() && !off.startsWith(label + "[ ") && !keyButtonHasTooltip(context, label),
				"핫바 빠른 변경 설정 화면에서 [사용] 으로 끄면 키 버튼이 바로 겹침 표시를 지워야 합니다 (켜짐 " + Modules.HOTBAR_CYCLE.isEnabled() + "): " + off);
			context.clickScreenButton("cafeteria.screen.module_enabled");
			String on = keyButtonText(context, label);
			check(Modules.HOTBAR_CYCLE.isEnabled() && on.startsWith(label + "[ ") && keyButtonHasTooltip(context, label),
				"핫바 빠른 변경 설정 화면에서 [사용] 으로 다시 켜면 키 버튼이 바로 겹침으로 표시해야 합니다 (켜짐 " + Modules.HOTBAR_CYCLE.isEnabled() + "): " + on);
		} finally {
			context.runOnClient(minecraft -> {
				Modules.FREELOOK.setEnabled(true);
				Modules.HOTBAR_CYCLE.setEnabled(false);
			});
			context.setScreen(() -> null);
		}

		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 프리룩·핫바 빠른 변경 키 — 두 모듈이 다 켜져 있을 때만 겹침으로 표시 (바닐라 조작 설정, 모드 설정 화면의 키 버튼)");
	}

	/** 조작 설정의 키 줄 하나가 보이는 모습: 키 버튼의 글자, 겹침 색(26.3 의 바닐라는 노랑)의 [ ] 인지, 툴팁 글자 (공백 없이, 없으면 빈 글자). */
	private record ControlsKeyShown(String text, boolean marked, String tooltip) {
	}

	/**
	 * 바닐라 조작 설정의 프리룩 줄과 프리룩 설정 화면의 키 버튼이 키 겹침을 보이는지가 conflict 와 같은지 본다.
	 * 겹침이면 조작 설정은 노란 [ 키 ] 와 핫바 빠른 변경을 적은 툴팁, 키 버튼은 [ 키 ] 와 핫바 빠른 변경을 적은 툴팁이다. 아니면 둘 다 그냥 키 이름이고 툴팁이 없다.
	 * 26.3 의 바닐라 조작 설정은 겹친 두 키가 모두 기본값이면 겹침으로 보지 않는다 (KeyBindsList.KeyEntry#refreshEntry). 그러면 기본 키(둘 다 왼쪽 Alt)로는
	 * 모드의 예외가 없어도 겹침이 보이지 않아서, 조작 설정을 보는 동안만 두 키를 아무도 쓰지 않는 같은 키에 묶는다 (기본값이 아니게). 키 버튼은 기본 키로 되돌린 뒤에 본다.
	 * 키 버튼 화면은 module-settings-freelook-key-<name> 으로 찍어 둔다.
	 */
	private static void checkFreelookKeyConflict(ClientGameTestContext context, String label, boolean conflict, String when, String name) {
		String cycleName = context.computeOnClient(minecraft -> Component.translatable(CafeteriaClient.hotbarCycleKey.getName()).getString().replaceAll("\\s", ""));
		int free = freeKey(context);
		ControlsKeyShown controls;

		try {
			context.runOnClient(minecraft -> {
				InputConstants.Key shared = InputConstants.Type.KEYBOARD.getOrCreate(free);
				CafeteriaClient.freelookKey.setKey(shared);
				CafeteriaClient.hotbarCycleKey.setKey(shared);
				KeyMapping.resetMapping();
			});
			context.setScreen(() -> new KeyBindsScreen(null, Minecraft.getInstance().options));
			controls = context.computeOnClient(minecraft -> {
				AbstractWidget button = controlsKeyButton(minecraft, CafeteriaClient.freelookKey);

				if (button == null) {
					return null;
				}

				Component message = button.getMessage();
				// 26.3 의 바닐라는 겹친 키의 [ ] 를 빨강이 아니라 노랑으로 칠한다.
				boolean marked = message.getString().startsWith("[ ") && TextColor.fromLegacyFormat(ChatFormatting.YELLOW).equals(message.getStyle().getColor());
				return new ControlsKeyShown(message.getString(), marked, tooltipOf(button) == null ? "" : tooltipText(minecraft, button));
			});
		} finally {
			// 조작 설정 화면은 닫힐 때(아래에서 다음 화면을 열 때) options.txt 에 저장하므로, 그 전에 기본 키로 되돌린다.
			context.runOnClient(minecraft -> {
				CafeteriaClient.freelookKey.setKey(CafeteriaClient.freelookKey.getDefaultKey());
				CafeteriaClient.hotbarCycleKey.setKey(CafeteriaClient.hotbarCycleKey.getDefaultKey());
				KeyMapping.resetMapping();
			});
		}

		check(controls != null, "조작 설정 화면에서 프리룩 키 줄을 찾지 못했습니다");
		check(controls.marked() == conflict && controls.tooltip().isEmpty() != conflict && controls.tooltip().contains(cycleName) == conflict,
			when + " 조작 설정의 프리룩 키가 " + (conflict ? "겹침(노란 [ ], 핫바 빠른 변경을 적은 툴팁)으로 표시돼야" : "겹침으로 표시되지 않아야") + " 합니다: 글자 "
				+ controls.text() + ", 노랑 " + controls.marked() + ", 툴팁 " + controls.tooltip());

		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.FREELOOK));
		String shown = keyButtonText(context, label);
		String tooltip = context.computeOnClient(minecraft -> {
			AbstractWidget button = keyButton(minecraft, label);
			return button == null || tooltipOf(button) == null ? "" : tooltipText(minecraft, button);
		});
		check(shown != null && shown.startsWith(label + "[ ") == conflict && tooltip.isEmpty() != conflict && tooltip.contains(cycleName) == conflict,
			when + " 프리룩 설정 화면의 키 버튼이 " + (conflict ? "겹침([ ], 핫바 빠른 변경을 적은 툴팁)으로 표시돼야" : "겹침으로 표시되지 않아야") + " 합니다: " + shown + ", 툴팁 " + tooltip);
		context.takeScreenshot("module-settings-freelook-key-" + name);
		context.setScreen(() -> null);
	}

	/** 열린 조작 설정 화면(KeyBindsScreen)에서 key 의 줄에 있는 키 버튼(줄의 첫 위젯). 줄의 키 설정 필드는 형식으로 찾는다. */
	private static AbstractWidget controlsKeyButton(Minecraft minecraft, KeyMapping key) {
		for (var child : minecraft.gui.screen().children()) {
			if (child instanceof KeyBindsList list) {
				for (KeyBindsList.Entry entry : list.children()) {
					if (entry instanceof KeyBindsList.KeyEntry keyEntry && fieldOfType(keyEntry, KeyMapping.class) == key) {
						return (AbstractWidget) keyEntry.children().get(0);
					}
				}
			}
		}

		return null;
	}

	/** 위젯 툴팁의 글자 (공백 없이). */
	private static String tooltipText(Minecraft minecraft, AbstractWidget widget) {
		StringBuilder text = new StringBuilder();

		for (var line : tooltipOf(widget).toCharSequence(minecraft)) {
			line.accept((index, style, codePoint) -> {
				text.appendCodePoint(codePoint);
				return true;
			});
		}

		return text.toString().replaceAll("\\s", "");
	}

	/**
	 * 모드 설정 화면의 키 버튼 (1.9.1): 누르고 새 키를 누르면 조작 설정의 그 키가 바뀌고(같은 값, options.txt 에 저장), Esc 는 키 없음,
	 * 마우스 가운데·엄지 버튼도 된다. 다른 키 설정과 겹치면 26.3 바닐라 조작 설정과 같은 노란 [ ] (키 이름은 흰색) 와 툴팁. "기본값으로"는 키도 되돌린다.
	 * 키가 있는 다른 모듈(줌·프리룩·풀브라이트·히트박스·매크로·핫바 빠른 변경·겉날개 스왑)에도 같은 버튼이 있고, 키가 없는 모듈에는 없다.
	 */
	private static void testModuleKeyButton(ClientGameTestContext context, TestInput input) {
		KeyMapping key = CafeteriaClient.chatSearchKey;
		String label = context.computeOnClient(minecraft -> Component.translatable("cafeteria.screen.key", "").getString());
		String pressKey = context.computeOnClient(minecraft -> Component.translatable("cafeteria.macro.press_key").getString());
		String noKey = context.computeOnClient(minecraft -> Component.translatable("cafeteria.macro.no_key").getString());
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.CHAT_SEARCH));
		check(keyButtonText(context, label) != null, "채팅 검색 설정 화면에 키 버튼이 없습니다");

		// 1) 지금 키가 보인다. 다른 키 설정과 겹치면(Xaero's Minimap 의 미니맵 설정 키도 기본이 Y) 노란 [ Y ] 이고 툴팁이 붙는다.
		check(keyButtonText(context, label).equals(expectedKeyText(context, key, label)),
			"키 버튼 글자가 다릅니다: " + keyButtonText(context, label) + " (기대 " + expectedKeyText(context, key, label) + ")");
		check(keyButtonHasTooltip(context, label) == expectedKeyText(context, key, label).startsWith(label + "[ "), "키가 겹칠 때만 키 버튼에 툴팁이 있어야 합니다");

		// 2) 버튼을 누르면 키를 기다린다. 아무도 쓰지 않는 키를 누르면 그 키로 바뀌고, 조작 설정(options.txt)에도 저장된다. 설정 화면은 그대로다.
		int free = freeKey(context);
		InputConstants.Key freeKey = InputConstants.Type.KEYBOARD.getOrCreate(free);
		clickKeyButton(context, label);
		String waiting = keyButtonText(context, label);
		check(waiting.equals(label + "> " + pressKey + " <"), "키 버튼을 눌렀는데 키를 기다리지 않습니다: " + waiting);
		input.pressKey(free);
		check(KeyMappingHelper.getBoundKeyOf(key).equals(freeKey), "키 버튼으로 채팅 검색 키가 바뀌지 않았습니다: " + KeyMappingHelper.getBoundKeyOf(key).getName());
		check(context.computeOnClient(minecraft -> minecraft.gui.screen() instanceof ModuleSettingsScreen), "키를 정했는데 설정 화면이 닫혔습니다");
		check(keyButtonText(context, label).equals(expectedKeyText(context, key, label)), "바꾼 키가 버튼에 보이지 않습니다: " + keyButtonText(context, label));
		String saved = optionsValue(context, "key_" + key.getName());
		check(freeKey.getName().equals(saved), "바꾼 키가 options.txt 에 저장되지 않았습니다: " + saved + " (기대 " + freeKey.getName() + ")");

		// 기다리는 중에 빈 곳을 왼쪽 클릭하면 기다리기를 그만두고 키는 그대로다.
		clickKeyButton(context, label);
		check(keyButtonText(context, label).equals(waiting), "키 버튼을 다시 눌렀는데 키를 기다리지 않습니다: " + keyButtonText(context, label));
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(4, 4, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseReleased(mouse(4, 4, InputConstants.MOUSE_BUTTON_LEFT));
		});
		check(KeyMappingHelper.getBoundKeyOf(key).equals(freeKey) && keyButtonText(context, label).equals(expectedKeyText(context, key, label)),
			"키를 기다리는 중에 빈 곳을 눌렀는데 기다리기가 끝나지 않았거나 키가 바뀌었습니다: " + keyButtonText(context, label));

		// 3) 바꾼 키로 게임 중에 채팅 검색이 열린다.
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		input.pressKey(free);
		context.waitForScreen(ChatScreen.class);
		check(context.computeOnClient(minecraft -> minecraft.gui.screen().getFocused() instanceof ChatSearchBar), "바꾼 키로 연 채팅에서 초점이 검색칸에 있지 않습니다");
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);

		// 4) 키를 기다리는 중에 Esc 를 누르면 키 없음이 된다 (설정 화면은 닫히지 않는다). 마우스 엄지 버튼도 키로 정할 수 있다.
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.CHAT_SEARCH));
		clickKeyButton(context, label);
		input.pressKey(InputConstants.KEY_ESCAPE);
		check(context.computeOnClient(minecraft -> minecraft.gui.screen() instanceof ModuleSettingsScreen), "키를 기다리는 중에 Esc 를 눌렀더니 설정 화면이 닫혔습니다");
		check(key.isUnbound() && keyButtonText(context, label).equals(label + noKey), "Esc 로 키 없음이 되지 않았습니다: " + keyButtonText(context, label));
		clickKeyButton(context, label);
		context.runOnClient(minecraft -> minecraft.gui.screen().mouseClicked(mouse(4, 4, InputConstants.MOUSE_BUTTON_4), false));
		InputConstants.Key thumb = InputConstants.Type.MOUSE.getOrCreate(InputConstants.MOUSE_BUTTON_4);
		check(KeyMappingHelper.getBoundKeyOf(key).equals(thumb), "마우스 엄지 버튼으로 키가 정해지지 않았습니다: " + KeyMappingHelper.getBoundKeyOf(key).getName());

		// 5) 다른 키 설정이 쓰는 키(인벤토리 열기)로 정하면 노란 [ ] 로 겹침을 알리고 툴팁이 붙는다.
		InputConstants.Key inventory = context.computeOnClient(minecraft -> KeyMappingHelper.getBoundKeyOf(minecraft.options.keyInventory));
		clickKeyButton(context, label);
		input.pressKey(inventory.getValue());
		String conflict = keyButtonText(context, label);
		check(KeyMappingHelper.getBoundKeyOf(key).equals(inventory) && conflict.equals(label + "[ " + inventory.getDisplayName().getString() + " ]") && keyButtonHasTooltip(context, label),
			"다른 키 설정과 겹치는데 [ ] 표시나 툴팁이 없습니다: " + conflict);
		// 겹침의 모양은 26.3 바닐라 조작 설정(KeyBindsList.KeyEntry#updateChangeButtonMessage)과 같다: [ ] 는 노랑, 그 안의 키 이름은 흰색.
		String colors = keyButtonColors(context, label);
		String vanillaColors = "[ =yellow|" + inventory.getDisplayName().getString() + "=white| ]=yellow";
		check(colors.equals(vanillaColors), "키 겹침 표시의 색이 26.3 바닐라 조작 설정과 다릅니다: " + colors + " (기대 " + vanillaColors + ")");
		String tooltip = context.computeOnClient(minecraft -> {
			StringBuilder text = new StringBuilder();

			for (var line : tooltipOf(keyButton(minecraft, label)).toCharSequence(minecraft)) {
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
		check(KeyMappingHelper.getBoundKeyOf(key).equals(key.getDefaultKey()), "기본값으로를 눌렀는데 키가 기본으로 돌아가지 않았습니다: " + KeyMappingHelper.getBoundKeyOf(key).getName());
		check(keyButtonText(context, label).equals(expectedKeyText(context, key, label)), "기본 키로 돌아간 버튼 글자가 다릅니다: " + keyButtonText(context, label));
		context.takeScreenshot("module-settings-key");
		context.clickScreenButton("gui.done");
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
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
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
	}

	/** 열린 화면에서 글자가 label 로 시작하는 위젯 (설정 화면의 키 버튼). 없으면 null. */
	private static AbstractWidget keyButton(Minecraft minecraft, String label) {
		if (minecraft.gui.screen() != null) {
			for (var child : minecraft.gui.screen().children()) {
				if (child instanceof AbstractWidget widget && widget.getMessage().getString().startsWith(label)) {
					return widget;
				}
			}
		}

		return null;
	}

	private static String keyButtonText(ClientGameTestContext context, String label) {
		return context.computeOnClient(minecraft -> {
			AbstractWidget button = keyButton(minecraft, label);
			return button == null ? null : button.getMessage().getString();
		});
	}

	/**
	 * 키 버튼 글자에서 label 뒤 부분을 같은 색끼리 묶은 것: "글자=색" 을 | 로 잇는다 (색은 TextColor#serialize, 색이 없으면 none).
	 * 예: 노란 [ ] 안에 흰 E 면 "[ =yellow|E=white| ]=yellow".
	 */
	private static String keyButtonColors(ClientGameTestContext context, String label) {
		return context.computeOnClient(minecraft -> {
			StringBuilder runs = new StringBuilder();
			String[] color = {null};
			int[] skip = {label.codePointCount(0, label.length())};
			keyButton(minecraft, label).getMessage().getVisualOrderText().accept((index, style, codePoint) -> {
				if (skip[0] > 0) {
					skip[0]--;
					return true;
				}

				String now = style.getColor() == null ? "none" : style.getColor().serialize();

				if (!now.equals(color[0])) {
					if (color[0] != null) {
						runs.append('=').append(color[0]).append('|');
					}

					color[0] = now;
				}

				runs.appendCodePoint(codePoint);
				return true;
			});

			if (color[0] != null) {
				runs.append('=').append(color[0]);
			}

			return runs.toString();
		});
	}

	/** 위젯에 달린 툴팁. 없으면 null. 26.3 의 위젯은 툴팁을 WidgetTooltipHolder 에 넣고 꺼내는 메서드를 두지 않아서 그 칸을 형식으로 찾는다. */
	private static net.minecraft.client.gui.components.Tooltip tooltipOf(AbstractWidget widget) {
		return ((net.minecraft.client.gui.components.WidgetTooltipHolder) fieldOfType(widget, net.minecraft.client.gui.components.WidgetTooltipHolder.class)).get();
	}

	private static boolean keyButtonHasTooltip(ClientGameTestContext context, String label) {
		return context.computeOnClient(minecraft -> {
			AbstractWidget button = keyButton(minecraft, label);
			return button != null && tooltipOf(button) != null;
		});
	}

	/** 키 버튼을 마우스로 누른다 (화면이 클릭을 받아 버튼에 넘긴다). */
	private static void clickKeyButton(ClientGameTestContext context, String label) {
		int[] point = context.computeOnClient(minecraft -> {
			AbstractWidget button = keyButton(minecraft, label);
			return button == null ? null : new int[] {button.getX() + 5, button.getY() + 5};
		});
		check(point != null, "키 버튼이 없습니다");
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(point[0], point[1], InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseReleased(mouse(point[0], point[1], InputConstants.MOUSE_BUTTON_LEFT));
		});
	}

	/** 그 키 설정이 키 버튼에 보일 글자: 키 이름, 키 없음, 다른 키 설정과 겹치면 [ 키 이름 ]. */
	private static String expectedKeyText(ClientGameTestContext context, KeyMapping mapping, String label) {
		return context.computeOnClient(minecraft -> {
			if (mapping.isUnbound()) {
				return label + Component.translatable("cafeteria.macro.no_key").getString();
			}

			String name = mapping.getTranslatedKeyMessage().getString();

			for (KeyMapping other : minecraft.options.keyMappings) {
				// 프리룩과 핫바 빠른 변경은 일부러 같은 키를 쓰므로 두 모듈이 다 켜져 있을 때만 겹침이다 (testFreelookHotbarCycleKeyConflict).
				boolean pair = mapping == CafeteriaClient.freelookKey && other == CafeteriaClient.hotbarCycleKey
					|| mapping == CafeteriaClient.hotbarCycleKey && other == CafeteriaClient.freelookKey;
				// 줌의 기본 키는 크리에이티브의 "핫바 저장" 키와 같다. 이 쌍은 알리지 않는다 (testKeyWarnings).
				boolean zoom = mapping == CafeteriaClient.zoomKey && other == minecraft.options.keySaveHotbarActivator;
				// F3 과 함께 누르는 디버그 키들은 줌의 C 와 같아도 겹침이 아니다.
				boolean debug = Arrays.asList(minecraft.options.debugKeys).contains(other);

				if (other != mapping && other.same(mapping) && !zoom && !debug && (!pair || Modules.FREELOOK.isEnabled() && Modules.HOTBAR_CYCLE.isEnabled())) {
					return label + "[ " + name + " ]";
				}
			}

			return label + name;
		});
	}

	/** 어느 키 설정도 쓰지 않는 글자 키 하나. */
	private static int freeKey(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> {
			for (int candidate : new int[] {InputConstants.KEY_K, InputConstants.KEY_J, InputConstants.KEY_N, InputConstants.KEY_O, InputConstants.KEY_I, InputConstants.KEY_H, InputConstants.KEY_V}) {
				InputConstants.Key key = InputConstants.Type.KEYBOARD.getOrCreate(candidate);
				boolean used = false;

				for (KeyMapping mapping : minecraft.options.keyMappings) {
					used |= KeyMappingHelper.getBoundKeyOf(mapping).equals(key);
				}

				if (!used) {
					return candidate;
				}
			}

			throw new AssertionError("비어 있는 키를 찾지 못했습니다");
		});
	}

	/** options.txt 에서 이름이 name 인 줄의 값. 없으면 null. */
	private static String optionsValue(ClientGameTestContext context, String name) {
		Path file = context.computeOnClient(minecraft -> minecraft.gameDirectory.toPath().resolve("options.txt"));

		try {
			for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
				if (line.startsWith(name + ":")) {
					return line.substring(name.length() + 1);
				}
			}
		} catch (java.io.IOException e) {
			throw new AssertionError("options.txt 를 읽지 못했습니다", e);
		}

		return null;
	}

	/** 채팅 애니메이션: 새 줄이 들어오면 채팅창이 한 줄 아래에서 올라오고, 잠시 뒤 제자리다. */
	private static void testChatAnimation(ClientGameTestContext context) {
		check(ChatAnimationModule.offsetAt(0, 9.0) == 9.0F && ChatAnimationModule.offsetAt(ChatAnimationModule.DURATION_MS, 9.0) == 0.0F
			&& ChatAnimationModule.offsetAt(ChatAnimationModule.DURATION_MS / 2, 9.0) > 0.0F, "채팅 애니메이션 거리 계산이 다릅니다");
		float start = context.computeOnClient(minecraft -> {
			Modules.CHAT_ANIMATION.setEnabled(true);
			minecraft.gui.hud.getChat().addClientSystemMessage(Component.literal("채팅 애니메이션 테스트"));
			return Modules.CHAT_ANIMATION.offset(9.0);
		});
		check(start > 0.0F, "새 채팅이 들어왔는데 애니메이션이 시작되지 않았습니다");
		context.waitTicks(10);
		float end = context.computeOnClient(minecraft -> Modules.CHAT_ANIMATION.offset(9.0));
		check(end == 0.0F, "채팅 애니메이션이 끝나지 않았습니다: " + end);
		// 채팅을 위로 올려 보는 중에는 새 채팅이 와도 밀어 올리지 않는다 (흔들리지 않게).
		context.setScreen(() -> new net.minecraft.client.gui.screens.ChatScreen("", false));
		context.runOnClient(minecraft -> {
			for (int i = 0; i < 40; i++) {
				minecraft.gui.hud.getChat().addClientSystemMessage(Component.literal("채팅 줄 " + i));
			}
		});
		context.waitTicks(10);
		float scrolled = context.computeOnClient(minecraft -> {
			minecraft.gui.hud.getChat().scrollChat(5);
			minecraft.gui.hud.getChat().addClientSystemMessage(Component.literal("올려 보는 중에 온 채팅"));
			return Modules.CHAT_ANIMATION.offset(9.0);
		});
		check(scrolled == 0.0F, "채팅을 올려 보는 중인데 새 채팅에 채팅창이 움직였습니다: " + scrolled);
		context.setScreen(() -> null);
		context.runOnClient(minecraft -> {
			Modules.CHAT_ANIMATION.setEnabled(false);
			minecraft.gui.hud.getChat().clearMessages(false);
		});
	}

	/** 백그라운드 절약: 창이 뒤에 있으면 15, 최소화하면 1 FPS 로 제한하고, 창을 보고 있으면 그대로 둔다. */
	private static void testBackgroundSaver(ClientGameTestContext context) {
		context.runOnClient(minecraft -> Modules.BACKGROUND_SAVER.setEnabled(true));
		check(Modules.BACKGROUND_SAVER.limit(120, false, true) == 120, "창을 보고 있는데 FPS 를 낮췄습니다");
		check(Modules.BACKGROUND_SAVER.limit(120, false, false) == 15, "창이 뒤에 있을 때 FPS 제한이 다릅니다");
		check(Modules.BACKGROUND_SAVER.limit(120, true, false) == 1, "최소화했을 때 FPS 제한이 다릅니다");
		check(Modules.BACKGROUND_SAVER.limit(10, false, false) == 10, "원래 제한이 더 낮은데 올렸습니다");
		context.runOnClient(minecraft -> Modules.BACKGROUND_SAVER.setEnabled(false));
		check(Modules.BACKGROUND_SAVER.limit(120, true, false) == 120, "꺼져 있는데 FPS 를 낮췄습니다");
	}

	/** 매크로: 편집 화면에서 키를 정하고, 게임 중 그 키를 누르면 채팅이 보내진다. 화면이 열려 있으면 보내지 않는다. */
	private static void testMacro(ClientGameTestContext context, TestInput input) {
		check(Modules.MACRO.isEnabled() && Modules.MACRO.macros().isEmpty(), "매크로는 켜져 있고 비어 있어야 합니다");
		context.setScreen(() -> new MacroScreen(null));
		context.clickScreenButton("cafeteria.macro.add");
		input.pressKey(InputConstants.KEY_F8);
		context.runOnClient(minecraft -> Modules.MACRO.macros().get(0).text = "카페테리아 매크로 테스트");
		check(Modules.MACRO.macros().size() == 1 && Modules.MACRO.macros().get(0).key == InputConstants.KEY_F8, "매크로 키가 F8 로 정해지지 않았습니다");
		// 매크로 입력칸에서도 한글 채팅으로 칠 수 있다.
		context.runOnClient(minecraft -> {
			for (var child : minecraft.gui.screen().children()) {
				if (child instanceof net.minecraft.client.gui.components.EditBox box) {
					box.setValue("");
					minecraft.gui.screen().setFocused(box);
				}
			}

			Modules.KOREAN_CHAT.setKorean(true);
		});

		for (char key : "/rkdk".toCharArray()) {
			if (key != '/') {
				input.pressKey(InputConstants.KEY_A + (key - 'a'));
			}

			input.typeChar(key);
		}

		check(Modules.MACRO.macros().get(0).text.equals("/가아"), "매크로 입력칸에서 한글이 조합되지 않았습니다: " + Modules.MACRO.macros().get(0).text);

		// 명령어 자동완성: "/hel" 을 치면 /help 가 제안되고 Tab 으로 채워진다 (테스트 월드의 플레이어는 관리자가 아니라 누구나 쓰는 명령어로 본다).
		context.runOnClient(minecraft -> {
			Modules.KOREAN_CHAT.setKorean(false);

			for (var child : minecraft.gui.screen().children()) {
				if (child instanceof net.minecraft.client.gui.components.EditBox box) {
					box.setValue("/hel");
				}
			}
		});
		context.waitTicks(5);
		check(context.computeOnClient(minecraft -> ((MacroScreen) minecraft.gui.screen()).suggestions() != null), "매크로 입력칸에 명령어 자동완성이 붙지 않았습니다");
		context.runOnClient(minecraft -> ((MacroScreen) minecraft.gui.screen()).suggestions().showSuggestions(false));
		context.waitTicks(5);
		context.takeScreenshot("macro-command-suggestions");
		input.pressKey(InputConstants.KEY_TAB);
		context.waitTicks(2);
		String completed = Modules.MACRO.macros().get(0).text;
		check(completed.equals("/help"), "Tab 으로 명령어가 채워지지 않았습니다: " + completed);
		context.takeScreenshot("macro-screen");
		context.runOnClient(minecraft -> {
			Modules.KOREAN_CHAT.setKorean(false);
			Modules.MACRO.macros().get(0).text = "카페테리아 매크로 테스트";
		});
		// 화면이 열려 있을 때 누른 키는 매크로를 보내지 않는다 (위에서 키를 정하려고 누른 F8 포함).
		context.clickScreenButton("gui.done");
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		context.runOnClient(minecraft -> minecraft.gui.hud.getChat().clearMessages(false));
		input.pressKey(InputConstants.KEY_F8);
		context.waitTicks(10);
		List<String> messages = chatMessages(context);
		check(messages.stream().anyMatch(line -> line.contains("카페테리아 매크로 테스트")), "매크로 키를 눌렀는데 채팅이 보내지지 않았습니다: " + messages);

		// 매크로 편집 키로 편집 화면이 바로 열린다.
		input.pressKey(CafeteriaClient.macroKey);
		context.waitForScreen(MacroScreen.class);

		// 조합 키: Ctrl + F8 로 정하면 F8 만 눌러서는 보내지 않고 Ctrl 과 함께 눌러야 보낸다.
		context.runOnClient(minecraft -> ((MacroScreen) minecraft.gui.screen()).listen(0));
		input.holdControl();
		input.pressKey(InputConstants.KEY_F8);
		input.releaseControl();
		check(Modules.MACRO.macros().get(0).key == InputConstants.KEY_F8 && Modules.MACRO.macros().get(0).modifiers == KeyCodes.GLFW_MOD_CONTROL,
			"매크로 키가 Ctrl + F8 로 정해지지 않았습니다: " + Modules.MACRO.macros().get(0).key + " / " + Modules.MACRO.macros().get(0).modifiers);
		context.takeScreenshot("macro-combo");
		context.clickScreenButton("gui.done");
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		context.runOnClient(minecraft -> minecraft.gui.hud.getChat().clearMessages(false));
		input.pressKey(InputConstants.KEY_F8);
		context.waitTicks(10);
		check(chatMessages(context).stream().noneMatch(line -> line.contains("카페테리아 매크로 테스트")), "Ctrl 없이 F8 만 눌렀는데 조합 매크로가 보내졌습니다");
		input.holdControl();
		input.pressKey(InputConstants.KEY_F8);
		input.releaseControl();
		context.waitTicks(10);
		check(chatMessages(context).stream().anyMatch(line -> line.contains("카페테리아 매크로 테스트")), "Ctrl + F8 을 눌렀는데 조합 매크로가 보내지지 않았습니다");

		// 마우스 엄지 버튼(GLFW 버튼 3)도 매크로 키가 된다. 저장했다 다시 읽어도 마우스 버튼으로 남고, 같은 번호의 키보드 키로는 보내지 않는다.
		context.setScreen(() -> new MacroScreen(null));
		context.runOnClient(minecraft -> ((MacroScreen) minecraft.gui.screen()).listen(0));
		input.pressMouse(InputConstants.MOUSE_BUTTON_4);
		check(Modules.MACRO.macros().get(0).mouse && Modules.MACRO.macros().get(0).key == InputConstants.MOUSE_BUTTON_4 && Modules.MACRO.macros().get(0).modifiers == 0,
			"매크로 키가 마우스 엄지 버튼으로 정해지지 않았습니다: " + Modules.MACRO.macros().get(0).key + " / " + Modules.MACRO.macros().get(0).mouse);
		context.takeScreenshot("macro-mouse");
		context.runOnClient(minecraft -> Modules.MACRO.fromJson(Modules.MACRO.toJson()));
		check(Modules.MACRO.macros().get(0).mouse && Modules.MACRO.macros().get(0).key == InputConstants.MOUSE_BUTTON_4, "마우스 버튼 매크로가 저장 후 다시 읽을 때 바뀌었습니다");
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		context.runOnClient(minecraft -> minecraft.gui.hud.getChat().clearMessages(false));
		context.runOnClient(minecraft -> Modules.MACRO.onKeyPressed(minecraft, InputConstants.MOUSE_BUTTON_4, 0));
		context.waitTicks(10);
		check(chatMessages(context).stream().noneMatch(line -> line.contains("카페테리아 매크로 테스트")), "마우스 버튼 매크로가 같은 번호의 키보드 키로 보내졌습니다");
		input.pressMouse(InputConstants.MOUSE_BUTTON_4);
		context.waitTicks(10);
		check(chatMessages(context).stream().anyMatch(line -> line.contains("카페테리아 매크로 테스트")), "마우스 엄지 버튼을 눌렀는데 매크로가 보내지지 않았습니다");
		context.runOnClient(minecraft -> {
			Modules.MACRO.macros().clear();
			minecraft.gui.hud.getChat().clearMessages(false);
		});
	}

	/**
	 * 1.21.4 에서 저장한 매크로: 설정 파일의 키는 GLFW 값이다. 읽으면 26.3 키(SDL)로 바뀌고, 26.3 에 없는 키와 매크로로 쓸 수 없는 마우스 버튼(왼쪽·오른쪽)은
	 * 키 없음이 된다. 숫자패드 점(GLFW 330)은 이름이 같은 SDL KP_DECIMAL 이 아니라 실제 키 KP_PERIOD 로 읽는다.
	 * 다시 저장하면 같은 GLFW 값(키 없음은 -1)으로 적히고 조합 키는 그대로다.
	 */
	private static void testMacroKeyFile(ClientGameTestContext context) {
		JsonObject saved = context.computeOnClient(minecraft -> Modules.MACRO.toJson());
		// F8 + Ctrl, 오른쪽 Ctrl, 1 + Ctrl + Shift, 마우스 엄지(GLFW 3), F25(26.3 에 없음), 없는 키 500, 키 없음, 마우스 왼쪽(GLFW 0)·오른쪽(GLFW 1), 숫자패드 점.
		String file = "[{\"key\":297,\"modifiers\":2,\"text\":\"a\"},{\"key\":345,\"text\":\"b\"},{\"key\":49,\"modifiers\":3,\"text\":\"c\"},"
			+ "{\"key\":3,\"mouse\":true,\"text\":\"d\"},{\"key\":314,\"text\":\"e\"},{\"key\":500,\"text\":\"f\"},{\"key\":-1,\"text\":\"g\"},"
			+ "{\"key\":0,\"mouse\":true,\"text\":\"h\"},{\"key\":1,\"mouse\":true,\"text\":\"i\"},{\"key\":330,\"text\":\"j\"}]";
		JsonObject json = saved.deepCopy();
		json.add("macros", com.google.gson.JsonParser.parseString(file));
		int unknown = InputConstants.UNKNOWN.getValue();
		int control = KeyCodes.GLFW_MOD_CONTROL;
		int controlShift = KeyCodes.GLFW_MOD_CONTROL | KeyCodes.GLFW_MOD_SHIFT;
		// 메모리에 둘 값: {키, 마우스(1/0), 조합 키}.
		int[][] expected = {
			{InputConstants.KEY_F8, 0, control}, {InputConstants.KEY_RCONTROL, 0, 0}, {InputConstants.KEY_1, 0, controlShift}, {InputConstants.MOUSE_BUTTON_4, 1, 0},
			{unknown, 0, 0}, {unknown, 0, 0}, {unknown, 0, 0}, {unknown, 0, 0}, {unknown, 0, 0}, {SDLScancode.SDL_SCANCODE_KP_PERIOD, 0, 0}
		};
		// 다시 저장할 값: {키, 조합 키}. mouse 항목은 넷째(마우스 엄지)에만 있다.
		int[][] written = {{297, control}, {345, 0}, {49, controlShift}, {3, 0}, {-1, 0}, {-1, 0}, {-1, 0}, {-1, 0}, {-1, 0}, {330, 0}};
		String texts = "abcdefghij";

		try {
			List<String> memory = context.computeOnClient(minecraft -> {
				Modules.MACRO.fromJson(json);
				return Modules.MACRO.macros().stream().map(macro -> macro.key + "/" + (macro.mouse ? 1 : 0) + "/" + macro.modifiers + "/" + macro.text).toList();
			});
			List<String> expectedMemory = new ArrayList<>();

			for (int i = 0; i < expected.length; i++) {
				expectedMemory.add(expected[i][0] + "/" + expected[i][1] + "/" + expected[i][2] + "/" + texts.charAt(i));
			}

			check(memory.equals(expectedMemory), "1.21.4 매크로 파일을 읽은 키가 다릅니다 (키/마우스/조합 키/글): " + memory + " (기대 " + expectedMemory + ")");

			com.google.gson.JsonArray list = context.computeOnClient(minecraft -> Modules.MACRO.toJson().getAsJsonArray("macros"));
			List<String> saveFile = new ArrayList<>();
			List<String> expectedFile = new ArrayList<>();

			for (int i = 0; i < list.size(); i++) {
				JsonObject entry = list.get(i).getAsJsonObject();
				saveFile.add(entry.get("key").getAsInt() + "/" + entry.get("modifiers").getAsInt() + "/" + entry.has("mouse") + "/" + entry.get("text").getAsString());
			}

			for (int i = 0; i < written.length; i++) {
				expectedFile.add(written[i][0] + "/" + written[i][1] + "/" + (i == 3) + "/" + texts.charAt(i));
			}

			check(saveFile.equals(expectedFile), "매크로를 다시 저장한 파일이 1.21.4 형식과 다릅니다 (키/조합 키/mouse 항목/글): " + saveFile + " (기대 " + expectedFile + ")");
		} finally {
			context.runOnClient(minecraft -> Modules.MACRO.fromJson(saved));
		}
	}

	/**
	 * 핫바 빠른 변경: 키(기본 왼쪽 Alt)를 누른 채 휠 한 칸마다 핫바가 위·아래 줄로 옮겨 간다 (그 줄과 핫바의 물건만 서로 바뀐다).
	 * 서바이벌에서 실제 입력(키 누름·휠)으로 돌리고, 클라이언트와 서버의 인벤토리, 선택 칸, 서버로 보낸 클릭을 본다 (cycleHotbar).
	 */
	private static void testHotbarCycle(ClientGameTestContext context, TestInput input, TestServerContext server) {
		check(!new HotbarCycleModule().isEnabled(), "핫바 빠른 변경은 기본으로 꺼져 있어야 합니다");
		check(CafeteriaClient.hotbarCycleKey.getDefaultKey().equals(InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_LALT)),
			"핫바 빠른 변경 키의 기본은 왼쪽 Alt 여야 합니다: " + CafeteriaClient.hotbarCycleKey.getDefaultKey().getName());
		HotbarCycleStart start = startHotbarCycle(context, server);
		context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(true));
		input.holdKey(CafeteriaClient.hotbarCycleKey);
		context.waitTick();

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			// 위 1칸: 핫바가 줄 2 로 간다. 핫바 = 포션, 줄 2 = 칼, 줄 0·1 그대로 (줄 2 를 핫바와 바꾼다).
			cycleHotbar(context, input, server, clicks, 1, 2, new int[] {0, 1, 3, 2}, 2);
			context.takeScreenshot("hotbar-cycle-row-2");
			// 위 2칸 더 (한 틱에): 줄 0. 핫바 = 돌, 줄 0 = 칼, 줄 1·2 는 처음 그대로 (줄 2 를 되돌리고 줄 0 을 바꾼다).
			cycleHotbar(context, input, server, clicks, 2, 0, new int[] {3, 1, 2, 0}, 2, 0);
			// 위 1칸: 맨 위에서 넘어가 제자리(3). 처음 배치와 같다.
			cycleHotbar(context, input, server, clicks, 1, 3, new int[] {0, 1, 2, 3}, 0);
			// 아래 1칸: 제자리에서 아래로 넘어가 줄 0.
			cycleHotbar(context, input, server, clicks, -1, 0, new int[] {3, 1, 2, 0}, 0);
			// 위 1칸: 다시 제자리.
			cycleHotbar(context, input, server, clicks, 1, 3, new int[] {0, 1, 2, 3}, 0);
		}

		finishHotbarCycle(context, input, server, start);
	}

	/**
	 * 한 틱에 휠을 위로 5칸: 그 틱 끝의 클릭은 한 묶음(지금 줄 3 → 가고 싶은 줄 2, 9번)뿐이고 다음 틱으로 이어지지 않는다.
	 * 마지막 줄은 5칸 넘어간 2 (3→2→1→0→3→2)라서 배치는 위 1칸과 같고, 물건 개수 합은 그대로다.
	 */
	private static void testHotbarCycleFastScroll(ClientGameTestContext context, TestInput input, TestServerContext server) {
		HotbarCycleStart start = startHotbarCycle(context, server);
		context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(true));
		input.holdKey(CafeteriaClient.hotbarCycleKey);
		context.waitTick();

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			cycleHotbar(context, input, server, clicks, 5, 2, new int[] {0, 1, 3, 2}, 2);
			context.waitTicks(5);
			List<String> later = clicks.take();
			int row = context.computeOnClient(minecraft -> Modules.HOTBAR_CYCLE.row());
			check(later.isEmpty() && row == 2, "빨리 돌린 휠의 클릭이 다음 틱에도 이어졌습니다: 줄 " + row + ", 클릭 " + later);
			// 처음 배치의 물건 개수: 돌 1~9개(45) + 화살 1~9개(45) + 포션 9 + 칼 9 = 108.
			int clientCount = context.computeOnClient(minecraft -> itemCount(minecraft.player.getInventory()));
			int serverCount = server.computeOnServer(minecraftServer -> itemCount(minecraftServer.getPlayerList().getPlayers().get(0).getInventory()));
			check(clientCount == 108 && serverCount == 108, "휠을 빨리 돌렸더니 물건 개수가 달라졌습니다: 클라이언트 " + clientCount + ", 서버 " + serverCount + " (기대 108)");
			// 아래 1칸: 제자리로 (줄 2 를 되돌린다).
			cycleHotbar(context, input, server, clicks, -1, 3, new int[] {0, 1, 2, 3}, 2);
		}

		finishHotbarCycle(context, input, server, start);
	}

	/**
	 * 휠을 돌린 같은 틱에 인벤토리 화면이 열리면 그 틱 끝에 클릭하지 않고, 가고 싶은 줄을 지금 줄로 되돌린다.
	 * 인벤토리는 실제 인벤토리 키로 연다 (그 틱의 키 처리가 화면을 연 다음에 모듈의 틱이 돈다). 화면을 닫은 뒤에도 되살아나지 않는다.
	 */
	private static void testHotbarCycleCancelled(ClientGameTestContext context, TestInput input, TestServerContext server) {
		HotbarCycleStart start = startHotbarCycle(context, server);
		context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(true));
		input.holdKey(CafeteriaClient.hotbarCycleKey);
		context.waitTick();
		int slot = selectedSlot(context);
		long switched = context.computeOnClient(minecraft -> Modules.HOTBAR_CYCLE.switchedAtMillis());

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			input.scroll(1.0);
			int[] picked = cycleRows(context);
			check(picked[0] == 3 && picked[1] == 2, "키를 누른 채 휠을 돌렸는데 가고 싶은 줄만 2 로 바뀌지 않았습니다 (지금 줄, 가고 싶은 줄): " + Arrays.toString(picked));
			// 같은 틱에 인벤토리 키를 누른다 (pressKey 가 그 틱을 보낸다).
			input.pressKey(options -> options.keyInventory);
			check(context.computeOnClient(minecraft -> minecraft.gui.screen() instanceof InventoryScreen), "인벤토리 키를 눌렀는데 그 틱에 인벤토리가 열리지 않았습니다");
			int[] cancelled = cycleRows(context);
			check(cancelled[0] == 3 && cancelled[1] == 3, "휠을 돌린 틱에 인벤토리를 열었는데 가고 싶은 줄이 지금 줄로 돌아오지 않았습니다: " + Arrays.toString(cancelled));
			int[] shown = clientLayout(context);
			check(Arrays.equals(shown, new int[] {0, 1, 2, 3}), "휠을 돌린 틱에 인벤토리를 열었는데 핫바가 바뀌었습니다: " + Arrays.toString(shown));

			// 인벤토리를 닫고 키를 누른 채로 있어도 되돌린 줄로 다시 가지 않는다.
			context.setScreen(() -> null);
			context.waitTicks(5);
			checkHotbarCycleUnchanged(context, server, clicks, "휠을 돌린 틱에 인벤토리를 열었다가 닫았는데");
			check(selectedSlot(context) == slot, "휠을 돌린 틱에 인벤토리를 열었는데 핫바 선택 칸이 바뀌었습니다: " + slot + " → " + selectedSlot(context));
			check(context.computeOnClient(minecraft -> Modules.HOTBAR_CYCLE.switchedAtMillis()) == switched, "줄을 바꾸지 않았는데 바뀐 시각이 달라졌습니다");
		}

		finishHotbarCycle(context, input, server, start);
	}

	/**
	 * 모듈이 켜져 있어도 키를 누르지 않았으면 휠은 바닐라처럼 선택 칸을 옮기고, 줄은 3 그대로이며 클릭을 보내지 않는다.
	 * 키는 휠을 가져갈 때(onScroll)만 보고 틱 끝의 클릭 때는 보지 않으므로, 키를 보는 곳은 이 검사가 지킨다.
	 */
	private static void testHotbarCycleNeedsKey(ClientGameTestContext context, TestInput input, TestServerContext server) {
		HotbarCycleStart start = startHotbarCycle(context, server);
		context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(true));
		context.waitTick();
		int slot = selectedSlot(context);
		int moved;

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			input.scroll(1.0);
			context.waitTicks(3);
			moved = selectedSlot(context);
			check(moved == (slot + 8) % 9, "모듈이 켜져 있어도 키를 누르지 않았으면 휠이 바닐라처럼 선택 칸을 옮겨야 합니다: " + slot + " → " + moved);
			checkHotbarCycleUnchanged(context, server, clicks, "모듈은 켜져 있지만 키를 누르지 않았는데");
			input.scroll(-1.0);
			context.waitTicks(2);
			check(selectedSlot(context) == slot, "키 없이 휠을 아래로 돌렸는데 선택 칸이 돌아오지 않았습니다: " + selectedSlot(context));
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 핫바 빠른 변경 — 키 없이 돌린 휠은 바닐라대로 (선택 칸 {} → {}, 줄 3, 클릭 없음)", slot, moved);
		finishHotbarCycle(context, input, server, start);
	}

	/**
	 * 키를 누르고 휠을 한 번 튕긴 뒤 그 틱이 끝나기 전에 키를 떼도 (PvP 에서 빠르게 누르고 떼기) 그 틱 끝에 줄을 바꾼다.
	 * 휠을 가져갔으면(선택 칸은 이미 막았다) 클릭 때 키를 다시 보지 않는다. 줄 2 로 가고 클릭은 줄 2 의 SWAP 9번이다.
	 */
	private static void testHotbarCycleKeyReleasedSameTick(ClientGameTestContext context, TestInput input, TestServerContext server) {
		HotbarCycleStart start = startHotbarCycle(context, server);
		context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(true));
		input.holdKey(CafeteriaClient.hotbarCycleKey);
		context.waitTick();

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			cycleHotbar(context, input, server, clicks, () -> input.releaseKey(CafeteriaClient.hotbarCycleKey), 1, 2, new int[] {0, 1, 3, 2}, 2);
			// 다시 누르고 아래 1칸으로 제자리.
			input.holdKey(CafeteriaClient.hotbarCycleKey);
			context.waitTick();
			cycleHotbar(context, input, server, clicks, -1, 3, new int[] {0, 1, 2, 3}, 2);
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 핫바 빠른 변경 — 휠을 돌린 틱에 키를 떼도 줄을 바꿈 (줄 2, SWAP 9번)");
		finishHotbarCycle(context, input, server, start);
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
	 * 터치패드처럼 한 칸이 안 되는 휠 값은 모았다가 한 칸이 될 때 센다: 키를 누른 채 0.5 를 두 번 돌리면 줄이 꼭 한 번 바뀐다.
	 * 첫 0.5 뒤에는 줄·배치·선택 칸이 그대로이고 클릭도 없다 (휠은 가져간다). 둘째 0.5 뒤에 줄 2 로 가고, 클릭은 줄 2 의 SWAP 9번 한 묶음이다.
	 */
	private static void testHotbarCycleTrackpad(ClientGameTestContext context, TestInput input, TestServerContext server) {
		HotbarCycleStart start = startHotbarCycle(context, server);
		context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(true));
		input.holdKey(CafeteriaClient.hotbarCycleKey);
		context.waitTick();
		int slot = selectedSlot(context);

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			input.scroll(0.5);
			context.waitTicks(3);
			checkHotbarCycleUnchanged(context, server, clicks, "휠을 반 칸(0.5)만 돌렸는데");
			check(selectedSlot(context) == slot, "키를 누른 채 휠을 반 칸 돌렸는데 핫바 선택 칸이 움직였습니다: " + slot + " → " + selectedSlot(context));
			// 둘째 반 칸: 모은 값이 한 칸이 되어 줄 2 로 간다.
			cycleHotbarWith(context, server, clicks, "휠 반 칸 두 번째", () -> input.scroll(0.5), true, 2, new int[] {0, 1, 3, 2}, 2);
			// 아래 1칸: 제자리로.
			cycleHotbar(context, input, server, clicks, -1, 3, new int[] {0, 1, 2, 3}, 2);
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 핫바 빠른 변경 — 휠 반 칸 두 번에 줄이 한 번 바뀜 (줄 2, SWAP 9번)");
		finishHotbarCycle(context, input, server, start);
	}

	/**
	 * 커서에 물건이 들려 있으면 (화면은 닫힌 채 인벤토리 메뉴의 커서에 물건) 키를 누른 채 돌린 휠도 바닐라대로 선택 칸을 옮기고,
	 * 줄과 배치는 그대로이며 클릭을 보내지 않는다. 들린 물건이 있는 채로 칸을 바꾸는 클릭을 섞지 않으려는 조건이다.
	 */
	private static void testHotbarCycleCursorItem(ClientGameTestContext context, TestInput input, TestServerContext server) {
		HotbarCycleStart start = startHotbarCycle(context, server);
		context.runOnClient(minecraft -> {
			Modules.HOTBAR_CYCLE.setEnabled(true);
			minecraft.player.inventoryMenu.setCarried(new ItemStack(Items.STONE));
		});
		input.holdKey(CafeteriaClient.hotbarCycleKey);
		context.waitTick();
		int slot = selectedSlot(context);
		int moved;

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			input.scroll(1.0);
			context.waitTicks(3);
			moved = selectedSlot(context);
			check(moved == (slot + 8) % 9, "커서에 물건이 들려 있는데 키를 누른 채 돌린 휠이 바닐라처럼 선택 칸을 옮기지 않았습니다: " + slot + " → " + moved);
			checkHotbarCycleUnchanged(context, server, clicks, "커서에 물건이 들려 있는데");
			input.scroll(-1.0);
			context.waitTicks(2);
			check(selectedSlot(context) == slot, "커서에 물건이 들려 있을 때 휠을 아래로 돌렸는데 선택 칸이 돌아오지 않았습니다: " + selectedSlot(context));
		} finally {
			context.runOnClient(minecraft -> minecraft.player.inventoryMenu.setCarried(ItemStack.EMPTY));
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 핫바 빠른 변경 — 커서에 물건이 있으면 휠은 바닐라대로 (선택 칸 {} → {}, 줄 3, 클릭 없음)", slot, moved);
		finishHotbarCycle(context, input, server, start);
	}

	/** 줌이 먼저다: 줌 중에 휠로 배율 바꾸기(기본 켜짐)가 켜져 있으면, 줌 중에 핫바 빠른 변경 키를 누른 채 돌린 휠은 줌 배율을 바꾸고 줄·배치·선택 칸은 그대로다. */
	private static void testHotbarCycleZoomFirst(ClientGameTestContext context, TestInput input, TestServerContext server) {
		check(Modules.ZOOM.scrollAdjust.get(), "줌 중에 휠로 배율 바꾸기는 기본으로 켜져 있어야 합니다");
		HotbarCycleStart start = startHotbarCycle(context, server);
		context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(true));
		int slot = selectedSlot(context);
		input.holdKey(CafeteriaClient.zoomKey);
		context.waitTicks(20);
		double zoomed = zoomFactor(context);
		check(near(zoomed, Modules.ZOOM.factor.get()), "줌이 걸리지 않았습니다: " + zoomed);
		input.holdKey(CafeteriaClient.hotbarCycleKey);
		context.waitTick();
		double scrolled;

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			input.scroll(1.0);
			input.scroll(1.0);
			context.waitTicks(20);
			scrolled = zoomFactor(context);
			check(scrolled > zoomed + 0.5, "줌 중에 핫바 빠른 변경 키를 누른 채 돌린 휠이 줌 배율을 바꾸지 않았습니다: " + zoomed + " → " + scrolled);
			check(selectedSlot(context) == slot, "줌 중에 돌린 휠이 핫바 선택 칸을 옮겼습니다: " + slot + " → " + selectedSlot(context));
			checkHotbarCycleUnchanged(context, server, clicks, "줌 중에 키를 누른 채 휠을 돌렸는데");
		} finally {
			input.releaseKey(CafeteriaClient.zoomKey);
		}

		context.waitTicks(20);
		check(near(zoomFactor(context), 1.0), "줌 키를 뗐는데 배율이 1 로 돌아오지 않았습니다: " + zoomFactor(context));
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 핫바 빠른 변경 — 줌 중에는 휠이 줌 배율을 바꿈 ({} → {}, 줄 3, 클릭 없음)", zoomed, scrolled);
		finishHotbarCycle(context, input, server, start);
	}

	/**
	 * 미끄러지는 애니메이션. 시계를 멈춰 (screenshotsAt) 같은 틱의 정해진 순간을 찍고 픽셀로 본다: 바꾼 순간(+0), 한가운데(+75 ms, 반 칸), 끝(+1500 ms).
	 * 열 a 는 옛 핫바(줄 3, 칼)를, 열 b 는 줄 2(포션)를 비워서 "빈 칸 → 물건" 과 "물건 → 빈 칸" 이 한 번씩 생기게 한다.
	 *  - 위로 돌리면 (줄 2 로) 한가운데에 열 a 는 새 포션이 아래에서 반 칸 들어와 위 절반이 빈 칸 그대로이고, 열 b 는 옛 칼이 위로 반 칸 나가 아래 절반이 빈 칸 그대로다.
	 *  - 아래로 돌리면 (제자리로) 반대다: 열 a 는 옛 포션이 아래로 나가 위 절반이, 열 b 는 새 칼이 위에서 들어와 아래 절반이 빈 칸 그대로다.
	 *  - 세 순간 모두 아홉 칸의 물건 영역 밖은 픽셀이 같다: 물건이 칸 밖으로 그려지지 않고, 자르기도 되돌려 놓아서 그 뒤에 그리는 경험치 막대·체력이 그대로다 (줄 표시 자리는 뺀다).
	 *  - 모듈을 끄면 바꾼 직후의 순간에도 끝난 모습 그대로다 (미끄러지지 않고 줄 표시도 없다).
	 */
	private static void testHotbarCycleSlide(ClientGameTestContext context, TestInput input, TestServerContext server) {
		HotbarCycleStart start = startHotbarCycle(context, server);
		List<HudElement> shown = hideHudElements(context);
		int slot = selectedSlot(context);
		int a = (slot + 3) % 9;
		int b = (slot + 6) % 9;
		server.runOnServer(minecraftServer -> {
			Inventory inventory = minecraftServer.getPlayerList().getPlayers().get(0).getInventory();
			inventory.setItem(cycleSlot(3, a), ItemStack.EMPTY);
			inventory.setItem(cycleSlot(2, b), ItemStack.EMPTY);
		});
		context.waitFor(minecraft -> minecraft.player.getInventory().getItem(cycleSlot(3, a)).isEmpty() && minecraft.player.getInventory().getItem(cycleSlot(2, b)).isEmpty());
		context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(true));
		int[] screen = guiSize(context);
		int[] around = hotbarSurroundings(screen);
		int[][] items = new int[10][];

		for (int column = 0; column < 9; column++) {
			items[column] = slotBox(screen, column);
		}

		items[9] = indicatorBox(screen, HumanoidArm.RIGHT);

		try {
			// 위 1칸: 줄 2 로. 열 b 의 칼은 막 주운 것처럼 줍는 애니메이션(팝) 중으로 만든다. 나가는 옛 물건은 팝 없이 제 모양으로 미끄러져야 한다.
			context.runOnClient(minecraft -> minecraft.player.getInventory().getItem(b).setPopTime(5));
			flickHotbarRow(context, input, 1.0, 2);
			BufferedImage[] up = slideFrames(context, "up");
			checkSlideStaysInSlots(context, up, around, items, "위로 돌린");
			checkHalfSlot(context, up[1], up[0], slotBox(screen, a), true, "위로 돌린 한가운데의 새 물건이 들어오는 칸 (빈 칸 → 포션)");
			checkHalfSlot(context, up[1], up[2], slotBox(screen, b), false, "위로 돌린 한가운데의 옛 물건이 나가는 칸 (팝 중이던 칼 → 빈 칸)");

			// 아래 1칸: 제자리(3)로. 이번에 들어오는 칼은 실제 물건이라 바닐라처럼 팝이 보이므로, 팝이 다 끝난 뒤에 바꾼다.
			context.waitFor(minecraft -> minecraft.player.getInventory().getNonEquipmentItems().stream().allMatch(stack -> stack.getPopTime() == 0));
			flickHotbarRow(context, input, -1.0, 3);
			// 모듈을 끈 모습(아래)도 같은 틱에 찍어야 해서, 26.3 은 세 장면에 이어서 모듈을 끄고 한 장 더 찍는다 (down[3], screenshotsAt 참고).
			// 바꾼 시각은 끄기 전에 읽는다 (모듈을 꺼도 그대로다).
			long switched = context.computeOnClient(minecraft -> Modules.HOTBAR_CYCLE.switchedAtMillis());
			BufferedImage[] down = slideFrames(context, "down",
				new Frame("hotbar-cycle-off-middle", switched + HotbarCycleModule.SLIDE_MILLIS / 2, () -> Modules.HOTBAR_CYCLE.setEnabled(false)));
			checkSlideStaysInSlots(context, down, around, items, "아래로 돌린");
			checkHalfSlot(context, down[1], down[2], slotBox(screen, a), true, "아래로 돌린 한가운데의 옛 물건이 나가는 칸 (포션 → 빈 칸)");
			checkHalfSlot(context, down[1], down[0], slotBox(screen, b), false, "아래로 돌린 한가운데의 새 물건이 들어오는 칸 (빈 칸 → 칼)");

			// 모듈을 끄면 같은 순간(같은 틱, 바꾼 직후)에도 끝난 모습과 같다.
			int changed = differentPixels(context, down[3], down[2], around);
			check(changed == 0, "모듈을 껐는데 줄을 바꾼 직후의 순간에 핫바가 미끄러지거나 줄 표시가 보입니다 (끝난 모습과 다른 픽셀 " + changed + "개)");
		} finally {
			context.runOnClient(minecraft -> shown.forEach(element -> element.setEnabled(true)));
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 핫바 빠른 변경 — 미끄러지는 애니메이션 (위·아래 방향, 칸 밖으로 안 그림, 끄면 없음)");
		finishHotbarCycle(context, input, server, start);
	}

	/**
	 * 애니메이션이 끝나면 (바꾸고 0.5 초 뒤) 핫바는 모듈 없이 그린 것과 픽셀까지 같다: 모듈을 켠 채 찍고, 같은 틱에 모듈을 끄고 다시 찍어 핫바 영역을 비교한다.
	 * 핫바는 줄 2 의 물건(포션)이 놓인 채로 두 번 다 같은 배치다.
	 */
	private static void testHotbarCycleRenderSettles(ClientGameTestContext context, TestInput input, TestServerContext server) {
		HotbarCycleStart start = startHotbarCycle(context, server);
		List<HudElement> shown = hideHudElements(context);
		context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(true));
		int[] screen = guiSize(context);

		try {
			flickHotbarRow(context, input, 1.0, 2);
			long switched = context.computeOnClient(minecraft -> Modules.HOTBAR_CYCLE.switchedAtMillis());
			context.waitFor(minecraft -> Util.getMillis() - switched >= 500);
			// 26.3 의 takeScreenshot 은 찍는 동안 틱이 지나가므로, 두 장을 같은 틱에 찍도록 screenshotsAt 으로 찍는다 (시계는 지금 시각에 멈춘다).
			long now = context.computeOnClient(minecraft -> Util.getMillis());
			Path[] shots = screenshotsAt(context, new Frame("hotbar-cycle-settled", now, null),
				new Frame("hotbar-cycle-settled-vanilla", now, () -> Modules.HOTBAR_CYCLE.setEnabled(false)));
			BufferedImage settled = readImage(shots[0]);
			BufferedImage vanilla = readImage(shots[1]);
			int changed = differentPixels(context, settled, vanilla, new int[] {screen[0] / 2 - 91, screen[1] - 22, 182, 22});
			check(changed == 0, "줄을 바꾸고 0.5 초가 지났는데 핫바가 모듈 없이 그린 것과 다릅니다 (" + changed + "픽셀)");
		} finally {
			context.runOnClient(minecraft -> shown.forEach(element -> element.setEnabled(true)));
		}

		// 모듈을 끈 채 줄 2 에 있다. 다시 켜고 제자리로 되돌린다.
		context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(true));
		flickHotbarRow(context, input, -1.0, 3);
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 핫바 빠른 변경 — 0.5 초 뒤 핫바가 바닐라와 같음");
		finishHotbarCycle(context, input, server, start);
	}

	/**
	 * 줄 표시. 줄을 바꾼 직후(시계를 멈춘 +100 ms) 핫바 바깥 주 손 쪽의 계산한 자리에 3×3 칸 넷이 보이고 지금 줄(2) 칸만 흰색이며, 1.5 초 뒤에는 사라져 그 자리가 바꾸기 전과 같다.
	 * 선택 칸의 열은 줄 2·3 에서 비워 둔다: 바꾸기 전후 손에 든 것이 같아야(빈손) 1인칭 손이 그 자리 뒤에서 움직이지 않는다.
	 * 이어서 시계를 멈춰 (screenshotsAt) 같은 틱에 찍어서, 오른손·왼손잡이 모두 계산한 자리 밖에는 그리지 않고 보조손 칸·공격 표시기(핫바 방식)와 겹치지 않는지,
	 * F1 이면 줄 표시도 미끄러지는 물건도 그리지 않는지 본다.
	 */
	private static void testHotbarCycleIndicator(ClientGameTestContext context, TestInput input, TestServerContext server) {
		HotbarCycleStart start = startHotbarCycle(context, server);
		List<HudElement> shown = hideHudElements(context);
		int slot = selectedSlot(context);
		server.runOnServer(minecraftServer -> {
			Inventory inventory = minecraftServer.getPlayerList().getPlayers().get(0).getInventory();
			inventory.setItem(cycleSlot(2, slot), ItemStack.EMPTY);
			inventory.setItem(cycleSlot(3, slot), ItemStack.EMPTY);
		});
		context.waitFor(minecraft -> minecraft.player.getInventory().getItem(cycleSlot(2, slot)).isEmpty() && minecraft.player.getInventory().getItem(cycleSlot(3, slot)).isEmpty());
		context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(true));
		// 칼을 내려놓은 손이 다 올라오고, 앞 검사에서 바꾼 줄의 표시가 사라질 때까지 기다린다.
		context.waitTicks(20);
		context.waitFor(minecraft -> Modules.HOTBAR_CYCLE.switchedAtMillis() == Long.MIN_VALUE
			|| Util.getMillis() - Modules.HOTBAR_CYCLE.switchedAtMillis() >= HotbarCycleModule.INDICATOR_MILLIS);
		int[] screen = guiSize(context);
		int[] box = indicatorBox(screen, HumanoidArm.RIGHT);
		AttackIndicatorStatus attackIndicator = context.computeOnClient(minecraft -> minecraft.options.attackIndicator().get());
		HumanoidArm mainHand = context.computeOnClient(minecraft -> minecraft.options.mainHand().get());
		check(mainHand == HumanoidArm.RIGHT, "주 손의 기본은 오른손이어야 합니다: " + mainHand);

		try {
			BufferedImage before = readImage(context.takeScreenshot("hotbar-cycle-indicator-before"));
			flickHotbarRow(context, input, 1.0, 2);
			long switched = context.computeOnClient(minecraft -> Modules.HOTBAR_CYCLE.switchedAtMillis());
			// 줄 표시는 바꾸고 0.8 초부터 흐려지므로, 느린 프레임에 걸리지 않게 시계를 멈춰 바꾸고 0.1 초 뒤의 모습을 찍는다.
			checkIndicatorCells(context, readImage(screenshotAt(context, "hotbar-cycle-indicator", switched + 100)), box, 2, "줄을 바꾸고 0.1 초 뒤");
			context.waitFor(minecraft -> Util.getMillis() - switched >= 1500);
			int changed = differentPixels(context, readImage(context.takeScreenshot("hotbar-cycle-indicator-gone")), before, box);
			check(changed == 0, "줄을 바꾸고 1.5 초가 지났는데 줄 표시 자리가 바꾸기 전과 다릅니다 (" + changed + "픽셀)");

			// 자리: 보조손에 물건을 들고 공격 표시기를 핫바 방식으로 바꿔서, 핫바 양옆에 바닐라가 그리는 것이 다 보이게 한다.
			server.runCommand("item replace entity @a weapon.offhand with minecraft:totem_of_undying");
			context.waitFor(minecraft -> !minecraft.player.getOffhandItem().isEmpty());
			context.runOnClient(minecraft -> minecraft.options.attackIndicator().set(AttackIndicatorStatus.HOTBAR));
			checkIndicatorPlacement(context, screen, switched, HumanoidArm.RIGHT);
			checkIndicatorPlacement(context, screen, switched, HumanoidArm.LEFT);

			// F1: 물건이 미끄러질 순간(+75)에도, 줄 표시가 보일 순간(+500)에도 핫바 둘레는 끝난 모습(+1500)과 같다.
			context.runOnClient(minecraft -> hideHud(minecraft, true));
			int[] around = hotbarSurroundings(screen);
			Path[] hidden = screenshotsAt(context, new Frame("hotbar-cycle-f1-end", switched + 1500, null),
				new Frame("hotbar-cycle-f1-middle", switched + HotbarCycleModule.SLIDE_MILLIS / 2, null), new Frame("hotbar-cycle-f1-indicator", switched + 500, null));
			BufferedImage hiddenEnd = readImage(hidden[0]);
			int slideChanged = differentPixels(context, readImage(hidden[1]), hiddenEnd, around);
			int indicatorChanged = differentPixels(context, readImage(hidden[2]), hiddenEnd, around);
			check(slideChanged == 0 && indicatorChanged == 0, "F1 인데 핫바 둘레에 무언가 그려졌습니다 (미끄러질 순간 " + slideChanged + "픽셀, 줄 표시가 보일 순간 " + indicatorChanged + "픽셀)");
		} finally {
			context.runOnClient(minecraft -> {
				hideHud(minecraft, false);
				minecraft.options.attackIndicator().set(attackIndicator);
				minecraft.options.mainHand().set(mainHand);
				minecraft.options.broadcastOptions();
				shown.forEach(element -> element.setEnabled(true));
			});
			context.waitFor(minecraft -> minecraft.player.getMainArm() == mainHand);
		}

		// 줄 2 에 있다. 제자리로 되돌린다.
		flickHotbarRow(context, input, -1.0, 3);
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 핫바 빠른 변경 — 줄 표시 (지금 줄 흰색, 1.5 초 뒤 사라짐, 오른손·왼손잡이 자리, F1 이면 안 그림)");
		finishHotbarCycle(context, input, server, start);
	}

	/**
	 * 차원을 옮기면 (클라이언트의 월드와 플레이어가 새로 만들어진다) 줄을 3 으로 되돌린다. 인벤토리는 서버에 있는 그대로 두고, 되돌리는 클릭을 보내지 않는다.
	 * 네더 천장(기반암 위)으로 옮겼다가 원래 자리로 돌아온다. 지금 자리의 ~ ~ ~ 는 네더에서 바닥 아래(공허)라 떨어져 죽으므로 쓰지 않는다.
	 */
	private static void testHotbarCycleDimensionReset(ClientGameTestContext context, TestInput input, TestServerContext server, TestServerConnection clientWorld) {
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
			context.waitFor(minecraft -> minecraft.level != null && minecraft.level.dimension() == Level.NETHER && minecraft.gui.screen() == null, 600);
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
			context.waitFor(minecraft -> minecraft.level != null && minecraft.level.dimension() == Level.OVERWORLD && minecraft.gui.screen() == null, 600);
			clientWorld.waitForChunksRender(true, 600);
			// 네더에 들어가며 뜬 발전 과제 알림(토스트, 채팅 한 줄)이 다음 검사의 스크린샷에 남지 않게 지운다.
			context.runOnClient(minecraft -> {
				minecraft.gui.toastManager().clear();
				minecraft.gui.hud.getChat().clearMessages(false);
			});
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 핫바 빠른 변경 — 차원을 옮기면 줄 3 으로 (인벤토리 그대로, 클릭 없음)");
		finishHotbarCycle(context, input, server, start);
	}

	/**
	 * 죽으면 그때 놓인 상태를 그대로 3번 줄로 본다. 같은 차원에서 리스폰하면 월드는 그대로이고 플레이어만 새로 만들어진다.
	 * 인벤토리 유지(keep_inventory)를 켜고 핫바를 줄 2 로 옮긴 다음 /kill 로 죽인다. 죽은 것이 클라이언트에 닿은 틱(사망 화면이 떠 있고, 모듈은 아직 그 틱을 돌지 않았다)에
	 * 키를 누른 채 휠을 돌려도 클릭은 없고 그 틱 끝에 줄이 3 으로 돌아온다. 사망 화면의 [리스폰]을 누르면 줄은 3 그대로이고 인벤토리는 죽을 때 놓인 그대로다
	 * (되돌리는 클릭을 보내지 않는다). 그 배치가 새 제자리라서 위 1칸이면 줄 2(칼)와 핫바(포션)가 바뀌어 처음 배치가 된다.
	 * 규칙은 검사 전 값으로 되돌리고, 리스폰한 자리에서 죽기 전 자리로 옮기고, 고른 핫바 칸도 되돌린다.
	 */
	private static void testHotbarCycleDeathReset(ClientGameTestContext context, TestInput input, TestServerContext server, TestServerConnection clientWorld) {
		HotbarCycleStart start = startHotbarCycle(context, server);
		int slot = selectedSlot(context);
		double[] home = context.computeOnClient(minecraft -> new double[] {
			minecraft.player.getX(), minecraft.player.getY(), minecraft.player.getZ(), minecraft.player.getYRot(), minecraft.player.getXRot()
		});
		boolean keepInventory = server.computeOnServer(minecraftServer -> minecraftServer.getGameRules().get(GameRules.KEEP_INVENTORY));
		// 26.3 은 게임 규칙 이름이 keepInventory 에서 keep_inventory 로 바뀌었다.
		server.runCommand("gamerule keep_inventory true");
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
			context.waitFor(minecraft -> minecraft.player != living && minecraft.player.isAlive() && minecraft.gui.screen() == null, 600);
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
			server.runCommand("gamerule keep_inventory " + keepInventory);
		}

		server.runCommand(String.format(Locale.ROOT, "tp @a %.6f %.6f %.6f %.3f %.3f", home[0], home[1], home[2], home[3], home[4]));
		context.waitFor(minecraft -> minecraft.player.distanceToSqr(home[0], home[1], home[2]) < 0.01);
		clientWorld.waitForChunksRender(true, 600);
		// 리스폰한 플레이어는 0번 칸을 고른 채로 시작하고 서버도 그것을 따른다 (바닐라는 인벤토리 유지여도 고른 칸을 알려 주지 않는다).
		// 다음 검사가 검사 전과 같은 칸에서 시작하게 되돌린다. 바꾼 칸은 클라이언트가 다음 틱에 서버로 보낸다.
		context.runOnClient(minecraft -> minecraft.player.getInventory().setSelectedSlot(slot));

		for (int tick = 0; tick < 40 && serverSelectedSlot(server) != slot; tick++) {
			context.waitTick();
		}

		check(selectedSlot(context) == slot && serverSelectedSlot(server) == slot,
			"리스폰한 뒤 고른 핫바 칸을 되돌리지 못했습니다: 클라이언트 " + selectedSlot(context) + ", 서버 " + serverSelectedSlot(server) + " (기대 " + slot + ")");
		// 죽음 메시지(채팅 한 줄)가 다음 검사의 스크린샷에 남지 않게 지운다.
		context.runOnClient(minecraft -> {
			minecraft.gui.toastManager().clear();
			minecraft.gui.hud.getChat().clearMessages(false);
		});
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 핫바 빠른 변경 — 죽으면 줄 3 으로, 리스폰한 뒤에도 인벤토리 그대로 (클릭 없음)");
		finishHotbarCycle(context, input, server, start);
	}

	/**
	 * 인벤토리 36칸 가운데 하나라도 최대 개수보다 많이 쌓인 물건(서버는 보낼 수 있다. 예: 칼 5개)이 있으면 줄을 바꾸지 않고 휠은 바닐라대로 간다.
	 * 바닐라 SWAP 은 그런 물건을 최대 개수만큼만 옮기고 나머지를 남기며, 밀려난 물건이 들어갈 칸이 없으면 바닥에 떨어뜨리기 때문이다.
	 * 처음 배치(36칸이 다 찼다)의 핫바 0번 칸을 칼 5개로 바꾸고 키를 누른 채 휠을 위로 1칸 돌린다: 클릭이 없고, 새로 떨어진 물건이 없고, 물건 개수가 그대로이며,
	 * 선택 칸은 바닐라처럼 움직이고, 줄은 3 이고, 클라이언트·서버의 인벤토리는 칸마다 그대로다 (막지 않으면 줄 2 의 포션이 바닥에 떨어진다).
	 * 핫바가 처음 배치와 칸 하나가 달라서 checkHotbarCycleUnchanged(줄마다 처음 배치와 비교) 대신 36칸을 휠 전과 그대로 비교한다.
	 */
	private static void testHotbarCycleOversizedStack(ClientGameTestContext context, TestInput input, TestServerContext server) {
		HotbarCycleStart start = startHotbarCycle(context, server);
		server.runOnServer(minecraftServer -> minecraftServer.getPlayerList().getPlayers().get(0).getInventory().setItem(cycleSlot(3, 0), new ItemStack(Items.DIAMOND_SWORD, 5)));
		context.waitFor(minecraft -> minecraft.player.getInventory().getItem(cycleSlot(3, 0)).getCount() == 5);
		context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(true));
		input.holdKey(CafeteriaClient.hotbarCycleKey);
		context.waitTick();
		int slot = selectedSlot(context);
		List<ItemStack> clientBefore = context.computeOnClient(minecraft -> inventoryStacks(minecraft.player.getInventory()));
		List<ItemStack> serverBefore = server.computeOnServer(minecraftServer -> inventoryStacks(minecraftServer.getPlayerList().getPlayers().get(0).getInventory()));
		List<UUID> groundBefore = droppedItems(server);
		int moved;

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			input.scroll(1.0);
			context.waitTicks(5);
			List<String> sent = clicks.take();
			List<UUID> newDrops = droppedItems(server).stream().filter(id -> !groundBefore.contains(id)).toList();
			// 처음 배치의 108개에서 핫바 0번 칸의 칼 1개가 5개가 되었다: 112.
			int clientCount = context.computeOnClient(minecraft -> itemCount(minecraft.player.getInventory()));
			int serverCount = server.computeOnServer(minecraftServer -> itemCount(minecraftServer.getPlayerList().getPlayers().get(0).getInventory()));
			check(sent.isEmpty() && newDrops.isEmpty() && clientCount == 112 && serverCount == 112,
				"최대 개수보다 많이 쌓인 물건이 있는데 줄을 바꿨습니다: 클릭 " + sent + ", 새로 떨어진 물건 " + newDrops.size() + "개, 물건 개수 클라이언트 " + clientCount + ", 서버 " + serverCount + " (기대 112)");
			moved = selectedSlot(context);
			check(moved == (slot + 8) % 9, "최대 개수보다 많이 쌓인 물건이 있는데 키를 누른 채 돌린 휠이 바닐라처럼 선택 칸을 옮기지 않았습니다: " + slot + " → " + moved);
			int[] rows = cycleRows(context);
			boolean clientSame = context.computeOnClient(minecraft -> sameStacks(minecraft.player.getInventory(), clientBefore));
			boolean serverSame = server.computeOnServer(minecraftServer -> sameStacks(minecraftServer.getPlayerList().getPlayers().get(0).getInventory(), serverBefore));
			check(rows[0] == 3 && rows[1] == 3 && clientSame && serverSame,
				"최대 개수보다 많이 쌓인 물건이 있는데 핫바 빠른 변경이 동작했습니다: 줄(지금, 가고 싶은) " + Arrays.toString(rows) + ", 칸마다 그대로 (클라이언트 " + clientSame + ", 서버 " + serverSame + ")");
			input.scroll(-1.0);
			context.waitTicks(2);
			check(selectedSlot(context) == slot, "최대 개수보다 많이 쌓인 물건이 있을 때 휠을 아래로 돌렸는데 선택 칸이 돌아오지 않았습니다: " + selectedSlot(context));
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 핫바 빠른 변경 — 최대 개수보다 많이 쌓인 물건이 있으면 줄을 바꾸지 않음 (선택 칸 {} → {}, 클릭·떨어진 물건 없음)", slot, moved);
		finishHotbarCycle(context, input, server, start);
	}

	/**
	 * 프리룩이 토글 방식이고 핫바 빠른 변경이 켜져 있으며 둘의 키가 같으면 (기본은 둘 다 왼쪽 Alt) 프리룩은 키를 누를 때가 아니라 뗄 때 바뀌고,
	 * 누르고 있는 동안 핫바 빠른 변경이 휠을 가져갔으면 바뀌지 않는다. 그래야 줄을 바꿀 때마다 프리룩이 켜졌다 꺼졌다 하지 않는다.
	 *  1) 누르고, 다음 틱에 휠 1칸(줄 2), 떼기 → 프리룩은 꺼진 채이고 시점도 그대로. 한 틱 안에 누르고 휠을 튕기고 떼도(제자리로) 같다.
	 *  2) 휠 없이 한 틱 안에 짧게 누르면 그 틱에 켜지고, 다시 짧게 누르면 꺼진다. 휠 없이 누르고 있으면 그동안은 그대로이고 뗄 때 켜진다.
	 *  3) 핫바 빠른 변경이 꺼져 있거나, 켜져 있어도 키가 다르면 지금처럼 누를 때 바뀐다 (누른 틱에 켜지고 떼도 그대로다).
	 */
	private static void testHotbarCycleFreelookToggle(ClientGameTestContext context, TestInput input, TestServerContext server) {
		check(CafeteriaClient.freelookKey.same(CafeteriaClient.hotbarCycleKey), "프리룩 키와 핫바 빠른 변경 키는 기본으로 같은 키(왼쪽 Alt)여야 합니다");
		HotbarCycleStart start = startHotbarCycle(context, server);
		context.runOnClient(minecraft -> {
			Modules.FREELOOK.mode.set("toggle");
			Modules.HOTBAR_CYCLE.setEnabled(true);
		});

		try {
			// 1) 누르고 있다가 휠 1칸으로 줄 2, 떼기. 이어서 한 틱 안에 누르고 휠을 튕기고 떼서 제자리로.
			input.holdKey(CafeteriaClient.hotbarCycleKey);
			context.waitTick();
			input.scroll(1.0);
			context.waitTick();
			int[] rows = cycleRows(context);
			check(rows[0] == 2 && rows[1] == 2, "키를 누른 채 휠을 돌렸는데 줄 2 로 가지 않았습니다 (지금 줄, 가고 싶은 줄): " + Arrays.toString(rows));
			input.releaseKey(CafeteriaClient.hotbarCycleKey);
			context.waitTicks(3);
			checkFreelook(context, false, start.camera(), "토글 방식에서 키를 누른 채 휠로 줄을 바꾸고 뗐는데");
			flickHotbarRow(context, input, -1.0, 3);
			context.waitTicks(3);
			checkFreelook(context, false, start.camera(), "토글 방식에서 한 틱 안에 키를 누르고 휠을 튕기고 뗐는데");

			// 2) 휠 없이 짧게 누르면 그 틱에 바뀐다. 휠 없이 누르고 있으면 뗄 때 바뀐다.
			input.pressKey(CafeteriaClient.freelookKey);
			checkFreelook(context, true, CameraType.THIRD_PERSON_BACK, "토글 방식에서 휠 없이 짧게 누른 틱에");
			input.pressKey(CafeteriaClient.freelookKey);
			checkFreelook(context, false, start.camera(), "토글 방식에서 다시 짧게 누른 틱에");
			input.holdKey(CafeteriaClient.freelookKey);
			context.waitTicks(3);
			checkFreelook(context, false, start.camera(), "토글 방식이고 핫바 빠른 변경과 키가 같은데, 휠 없이 키를 누르고 있는 동안");
			input.releaseKey(CafeteriaClient.freelookKey);
			context.waitTick();
			checkFreelook(context, true, CameraType.THIRD_PERSON_BACK, "토글 방식에서 휠 없이 누르고 있던 키를 뗀 틱에");
			input.pressKey(CafeteriaClient.freelookKey);
			checkFreelook(context, false, start.camera(), "토글 방식에서 켜진 채 짧게 누른 틱에");

			// 3) 핫바 빠른 변경이 꺼져 있을 때, 켜져 있어도 키가 다를 때 (오른쪽 Alt).
			context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(false));
			checkFreelookTogglesOnPress(context, input, start.camera(), "핫바 빠른 변경이 꺼져 있을 때");
			InputConstants.Key cycleKey = context.computeOnClient(minecraft -> KeyMappingHelper.getBoundKeyOf(CafeteriaClient.hotbarCycleKey));
			context.runOnClient(minecraft -> {
				Modules.HOTBAR_CYCLE.setEnabled(true);
				CafeteriaClient.hotbarCycleKey.setKey(InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_RALT));
				KeyMapping.resetMapping();
			});

			try {
				checkFreelookTogglesOnPress(context, input, start.camera(), "핫바 빠른 변경 키가 프리룩 키와 다를 때 (오른쪽 Alt)");
			} finally {
				context.runOnClient(minecraft -> {
					CafeteriaClient.hotbarCycleKey.setKey(cycleKey);
					KeyMapping.resetMapping();
				});
			}
		} finally {
			context.runOnClient(minecraft -> Modules.FREELOOK.mode.set("hold"));
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 핫바 빠른 변경 — 같은 키의 토글 방식 프리룩은 뗄 때 바뀌고, 휠로 줄을 바꾼 누름에서는 바뀌지 않음");
		finishHotbarCycle(context, input, server, start);
	}

	/**
	 * 같은 키의 토글 방식 프리룩(뗄 때 바뀐다)에서, 키를 누르고 있는 동안 화면이 열리거나 창이 비활성이 되어 게임이 키를 뗀 것으로 보면 바꾸지 않는다
	 * (Alt+Tab 으로 프리룩이 바뀌면 안 된다).
	 *  1) 키를 누른 채 채팅을 열면 프리룩은 꺼진 채이고, 채팅을 닫고 키를 떼도 꺼진 채다.
	 *  2) 키를 누른 채 창이 비활성이 되어도 꺼진 채이고, 키를 떼고 창이 돌아와도 꺼진 채다. 실제로 창의 포커스를 잃게 할 수는 없어서
	 *     게임이 보는 창 활성 값만 바꾼다 (setWindowFocused).
	 *  3) 그다음 휠 없이 짧게 누르면 지금처럼 켜지고, 다시 짧게 누르면 꺼진다.
	 */
	private static void testHotbarCycleFreelookToggleScreen(ClientGameTestContext context, TestInput input, TestServerContext server) {
		HotbarCycleStart start = startHotbarCycle(context, server);
		context.runOnClient(minecraft -> {
			Modules.FREELOOK.mode.set("toggle");
			Modules.HOTBAR_CYCLE.setEnabled(true);
		});

		try {
			// 1) 채팅.
			input.holdKey(CafeteriaClient.freelookKey);
			context.waitTick();
			checkFreelook(context, false, start.camera(), "토글 방식이고 핫바 빠른 변경과 키가 같은데, 키를 누르고 있는 동안");
			context.setScreen(() -> new ChatScreen("", false));
			context.waitTicks(2);
			checkFreelook(context, false, start.camera(), "토글 방식에서 같은 키를 누른 채 채팅을 열었는데");
			context.setScreen(() -> null);
			context.waitTick();
			input.releaseKey(CafeteriaClient.freelookKey);
			context.waitTick();
			checkFreelook(context, false, start.camera(), "토글 방식에서 키를 누른 채 연 채팅을 닫고 키를 뗐는데");

			// 2) 창 비활성.
			input.holdKey(CafeteriaClient.freelookKey);
			context.waitTick();
			context.runOnClient(minecraft -> setWindowFocused(minecraft, false));

			try {
				context.waitTick();
				checkFreelook(context, false, start.camera(), "토글 방식에서 같은 키를 누른 채 창이 비활성이 됐는데");
				input.releaseKey(CafeteriaClient.freelookKey);
			} finally {
				context.runOnClient(minecraft -> setWindowFocused(minecraft, true));
			}

			context.waitTick();
			checkFreelook(context, false, start.camera(), "토글 방식에서 키를 누른 채 창이 비활성이 됐다가, 키를 떼고 창이 돌아왔는데");

			// 3) 그다음 짧은 누름은 지금처럼 바뀐다.
			input.pressKey(CafeteriaClient.freelookKey);
			checkFreelook(context, true, CameraType.THIRD_PERSON_BACK, "토글 방식에서 그다음 휠 없이 짧게 누른 틱에");
			input.pressKey(CafeteriaClient.freelookKey);
			checkFreelook(context, false, start.camera(), "토글 방식에서 그다음 다시 짧게 누른 틱에");
		} finally {
			context.runOnClient(minecraft -> Modules.FREELOOK.mode.set("hold"));
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 핫바 빠른 변경 — 같은 키의 토글 방식 프리룩은 키를 누른 채 화면이 열리거나 창이 비활성이 되면 바뀌지 않음");
		finishHotbarCycle(context, input, server, start);
	}

	/**
	 * 서버가 줄 바꾸기 클릭을 다 받지 않고 인벤토리를 다시 보내는 경우 (클릭 도중 GUI 가 열림, 플러그인·안티치트가 클릭을 취소하거나 막음).
	 * 내장 서버에서 흉내 낸다: 묶음이 서버에 닿은 뒤 서버의 칸을 되돌리고 메뉴 전체를 다시 보낸다 (sendAllDataToRemote).
	 * 모듈은 자기가 보낸 클릭만 맞춰 보고, 되돌리려고 클릭을 더 보내지 않는다. 되돌린 배치는 3틱 동안 그대로여야 고치므로 (testHotbarCycleTransientPrefix)
	 * 서버가 되돌린 뒤에는 모듈의 확인이 끝나기를 기다린다 (checking).
	 *  a) 3→2 묶음(클릭 9번)을 모두 되돌리고, 그때 서버가 묶음이 건드린 칸 하나의 개수와 다른 칸 하나의 닳은 정도도 바꾼다 → 알아채서 줄 3 으로 돌아오고
	 *     줄 표시를 다시 띄운다. 다음 휠 위 1칸이면 클라이언트·서버 모두 정확히 "핫바에 줄 2" 이고 물건 수는 그대로, 바닥에 떨어진 것은 없다.
	 *  b) 앞의 5번만 받고 나머지 4번을 되돌린다 → 보이는 줄은 2 그대로. 다음 휠 위 1칸(줄 1)은 앞 다섯 열을 먼저 제자리로 되돌리고(5번) 아홉 열을 줄 1 과 바꿔서(9번)
	 *     모든 물건이 "핫바에 줄 1" 의 자리에 간다 (양쪽 36칸 전체). 물건 수 그대로.
	 *  c) 묶음과 상관없는 변화: 묶음이 비운 핫바 칸에 서버가 물건을 넣고 다시 보낸다 (되돌림 아님) → 고치지 않고 (확인 시간 40틱이 지나도 줄 2), 다음 칸도 맞다.
	 *  d) 첫 열의 두 칸(핫바 0번, 줄 2 의 0번)이 모두 비어 있어서 그 열의 클릭이 보이지 않을 때 묶음을 모두 되돌린다 → "모두 되돌림" 과 "앞의 1번만 받음" 이
	 *     구별되지 않는다. 모든 열이 같은 줄이 되는 쪽(모두 되돌림)으로 보고 줄 3 으로 돌아와 줄 표시를 다시 띄운다. 다음 휠도 맞다.
	 */
	private static void testHotbarCycleServerRevert(ClientGameTestContext context, TestInput input, TestServerContext server) {
		HotbarCycleStart start = startHotbarCycle(context, server);
		// 개수가 바뀔 수 있는 물건을 묶음이 건드리는 칸(줄 2 의 0번 열)에 둔다. 포션과 칼은 한 칸에 하나씩만 쌓인다.
		server.runOnServer(minecraftServer -> minecraftServer.getPlayerList().getPlayers().get(0).getInventory().setItem(cycleSlot(2, 0), new ItemStack(Items.GOLD_INGOT, 20)));
		context.waitFor(minecraft -> minecraft.player.getInventory().getItem(cycleSlot(2, 0)).is(Items.GOLD_INGOT));
		context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(true));
		List<UUID> droppedBefore = droppedItems(server);
		List<HudElement> shown = hideHudElements(context);

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			// a) 모두 되돌림 + 개수·닳은 정도 바뀜.
			List<ItemStack> home = serverStacks(server);
			flickHotbarRow(context, input, 1.0, 2);
			checkStacksBothSides(context, server, swappedStacks(home, 2), "a) 휠 위 1칸(줄 2) 뒤");
			check(clicks.take().equals(swapClicks(2)), "a) 휠 위 1칸에 보낸 클릭이 줄 2 묶음(9번)이 아닙니다");
			long revertedAt = context.computeOnClient(minecraft -> Util.getMillis());
			server.runOnServer(minecraftServer -> {
				var player = minecraftServer.getPlayerList().getPlayers().get(0);

				for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
					player.getInventory().setItem(slot, home.get(slot).copy());
				}

				player.getInventory().getItem(cycleSlot(2, 0)).setCount(19);
				player.getInventory().getItem(cycleSlot(3, 3)).setDamageValue(31);
				player.inventoryMenu.sendAllDataToRemote();
			});
			// 모듈은 되돌린 배치가 3틱 동안 그대로여야 고치고, 고치면 확인이 끝난다 (checking). 못 알아채면 확인 시간(40틱)이 끝날 때까지 기다린다.
			context.waitFor(minecraft -> !Modules.HOTBAR_CYCLE.checking(), 100);
			List<ItemStack> changed = serverStacks(server);
			check(changed.get(cycleSlot(2, 0)).getCount() == 19 && changed.get(cycleSlot(3, 3)).getDamageValue() == 31, "a) 서버에서 바꾼 개수나 닳은 정도가 들어가지 않았습니다");
			int[] rows = cycleRows(context);
			check(rows[0] == 3 && rows[1] == 3, "a) 서버가 줄 2 묶음을 모두 되돌렸는데 알아채지 못했습니다 (지금 줄, 가고 싶은 줄): " + Arrays.toString(rows));
			checkStacksBothSides(context, server, changed, "a) 서버가 모두 되돌린 뒤");
			check(clicks.take().isEmpty(), "a) 되돌린 것을 알아채고 클릭을 보냈습니다");
			long indicatorAt = context.computeOnClient(minecraft -> Modules.HOTBAR_CYCLE.indicatorAtMillis());
			check(indicatorAt >= revertedAt, "a) 되돌린 것을 알아챘는데 줄 표시를 다시 띄우지 않았습니다");
			HumanoidArm arm = context.computeOnClient(minecraft -> minecraft.player.getMainArm());
			checkIndicatorCells(context, readImage(screenshotAt(context, "hotbar-cycle-revert-indicator", indicatorAt + 100)), indicatorBox(guiSize(context), arm), 3,
				"a) 서버가 되돌린 것을 알아채고 0.1 초 뒤");
			int total = itemCount(changed);
			flickHotbarRow(context, input, 1.0, 2);
			checkStacksBothSides(context, server, swappedStacks(changed, 2), "a) 되돌린 뒤 다음 휠 위 1칸(줄 2) 뒤");
			check(clicks.take().equals(swapClicks(2)), "a) 되돌린 뒤 다음 휠 위 1칸에 보낸 클릭이 줄 2 묶음(9번)이 아닙니다");
			check(itemCount(serverStacks(server)) == total, "a) 되돌린 뒤 다음 휠에 물건 수가 바뀌었습니다");
			flickHotbarRow(context, input, -1.0, 3);
			checkStacksBothSides(context, server, changed, "a) 제자리로 돌아온 뒤");
			check(clicks.take().equals(swapClicks(2)), "a) 제자리로 돌아오는 클릭이 줄 2 묶음(9번)이 아닙니다");

			// b) 앞의 다섯 번만 받음.
			flickHotbarRow(context, input, 1.0, 2);
			checkStacksBothSides(context, server, swappedStacks(changed, 2), "b) 휠 위 1칸(줄 2) 뒤");
			check(clicks.take().equals(swapClicks(2)), "b) 휠 위 1칸에 보낸 클릭이 줄 2 묶음(9번)이 아닙니다");
			long switchedAt = context.computeOnClient(minecraft -> Modules.HOTBAR_CYCLE.indicatorAtMillis());
			server.runOnServer(minecraftServer -> {
				var player = minecraftServer.getPlayerList().getPlayers().get(0);

				for (int column = 5; column < 9; column++) {
					player.getInventory().setItem(cycleSlot(3, column), changed.get(cycleSlot(3, column)).copy());
					player.getInventory().setItem(cycleSlot(2, column), changed.get(cycleSlot(2, column)).copy());
				}

				player.inventoryMenu.sendAllDataToRemote();
			});
			context.waitFor(minecraft -> !Modules.HOTBAR_CYCLE.checking(), 100);
			List<ItemStack> partial = swappedStacks(changed, 2, 2, 2, 2, 2, 3, 3, 3, 3);
			checkStacksBothSides(context, server, partial, "b) 서버가 뒤의 네 번을 되돌린 뒤");
			rows = cycleRows(context);
			check(rows[0] == 2 && rows[1] == 2, "b) 열마다 줄이 달라졌을 때는 보이는 줄을 그대로 두어야 합니다 (지금 줄, 가고 싶은 줄): " + Arrays.toString(rows));
			check(clicks.take().isEmpty(), "b) 앞부분만 받은 것을 알아채고 클릭을 보냈습니다");
			long afterPartial = context.computeOnClient(minecraft -> Modules.HOTBAR_CYCLE.indicatorAtMillis());
			check(afterPartial == switchedAt, "b) 열마다 줄이 달라졌을 때는 줄 표시를 다시 띄우지 않아야 합니다");
			flickHotbarRow(context, input, 1.0, 1);
			checkStacksBothSides(context, server, swappedStacks(changed, 1), "b) 다음 휠 위 1칸(줄 1) 뒤");
			List<String> realign = new ArrayList<>();

			for (int column = 0; column < 5; column++) {
				realign.add("0:" + cycleSlot(2, column) + ":" + column + ":SWAP");
			}

			realign.addAll(swapClicks(1));
			List<String> sent = clicks.take();
			check(sent.equals(realign), "b) 다음 휠 위 1칸에 보낸 클릭이 다릅니다 (" + sent.size() + "번, 기대 " + realign.size() + "번): " + sent);
			check(itemCount(serverStacks(server)) == total, "b) 다음 휠에 물건 수가 바뀌었습니다");
			flickHotbarRow(context, input, -2.0, 3);
			checkStacksBothSides(context, server, changed, "b) 제자리로 돌아온 뒤");
			check(clicks.take().equals(swapClicks(1)), "b) 제자리로 돌아오는 클릭이 줄 1 묶음(9번)이 아닙니다");

			// c) 묶음이 비운 칸에 서버가 물건을 넣음 (되돌림 아님). 앞 묶음들의 확인 시간(40틱)이 끝난 뒤에 시작해서, 이번 묶음 직전의 배치에서부터 맞춰 보게 한다.
			context.waitTicks(45);
			server.runOnServer(minecraftServer -> minecraftServer.getPlayerList().getPlayers().get(0).getInventory().setItem(cycleSlot(2, 4), ItemStack.EMPTY));
			context.waitFor(minecraft -> minecraft.player.getInventory().getItem(cycleSlot(2, 4)).isEmpty());
			List<ItemStack> gap = serverStacks(server);
			flickHotbarRow(context, input, 1.0, 2);
			checkStacksBothSides(context, server, swappedStacks(gap, 2), "c) 휠 위 1칸(줄 2) 뒤");
			check(clicks.take().equals(swapClicks(2)), "c) 휠 위 1칸에 보낸 클릭이 줄 2 묶음(9번)이 아닙니다");
			long gapSwitchedAt = context.computeOnClient(minecraft -> Modules.HOTBAR_CYCLE.indicatorAtMillis());
			server.runOnServer(minecraftServer -> {
				var player = minecraftServer.getPlayerList().getPlayers().get(0);
				player.getInventory().setItem(cycleSlot(3, 4), new ItemStack(Items.APPLE, 3));
				player.inventoryMenu.sendAllDataToRemote();
			});
			context.waitTicks(45);
			List<ItemStack> picked = new ArrayList<>(swappedStacks(gap, 2));
			picked.set(cycleSlot(3, 4), new ItemStack(Items.APPLE, 3));
			checkStacksBothSides(context, server, picked, "c) 서버가 빈 핫바 칸에 사과를 넣은 뒤");
			rows = cycleRows(context);
			check(rows[0] == 2 && rows[1] == 2, "c) 되돌림이 아닌 변화(빈 칸에 물건이 들어옴)를 되돌림으로 보고 줄을 고쳤습니다 (지금 줄, 가고 싶은 줄): " + Arrays.toString(rows));
			check(clicks.take().isEmpty(), "c) 빈 칸에 물건이 들어오자 클릭을 보냈습니다");
			check(context.computeOnClient(minecraft -> Modules.HOTBAR_CYCLE.indicatorAtMillis()) == gapSwitchedAt, "c) 되돌림이 아닌 변화에 줄 표시를 다시 띄웠습니다");
			int gapTotal = itemCount(picked);
			flickHotbarRow(context, input, -1.0, 3);
			List<ItemStack> back = new ArrayList<>(gap);
			back.set(cycleSlot(2, 4), new ItemStack(Items.APPLE, 3));
			checkStacksBothSides(context, server, back, "c) 다음 휠 아래 1칸(제자리) 뒤");
			check(clicks.take().equals(swapClicks(2)), "c) 다음 휠 아래 1칸에 보낸 클릭이 줄 2 묶음(9번)이 아닙니다");
			check(itemCount(serverStacks(server)) == gapTotal, "c) 다음 휠에 물건 수가 바뀌었습니다");

			// d) 첫 열의 두 칸이 모두 비어 있을 때 모두 되돌림. 앞 묶음들의 확인 시간이 끝난 뒤에 두 칸을 비운다.
			context.waitTicks(45);
			server.runOnServer(minecraftServer -> {
				Inventory inventory = minecraftServer.getPlayerList().getPlayers().get(0).getInventory();
				inventory.setItem(cycleSlot(3, 0), ItemStack.EMPTY);
				inventory.setItem(cycleSlot(2, 0), ItemStack.EMPTY);
			});
			context.waitFor(minecraft -> minecraft.player.getInventory().getItem(cycleSlot(3, 0)).isEmpty() && minecraft.player.getInventory().getItem(cycleSlot(2, 0)).isEmpty());
			List<ItemStack> twin = serverStacks(server);
			int twinTotal = itemCount(twin);
			flickHotbarRow(context, input, 1.0, 2);
			checkStacksBothSides(context, server, swappedStacks(twin, 2), "d) 휠 위 1칸(줄 2) 뒤");
			check(clicks.take().equals(swapClicks(2)), "d) 휠 위 1칸에 보낸 클릭이 줄 2 묶음(9번)이 아닙니다");
			long twinRevertedAt = context.computeOnClient(minecraft -> Util.getMillis());
			server.runOnServer(minecraftServer -> {
				var player = minecraftServer.getPlayerList().getPlayers().get(0);

				for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
					player.getInventory().setItem(slot, twin.get(slot).copy());
				}

				player.inventoryMenu.sendAllDataToRemote();
			});
			context.waitFor(minecraft -> !Modules.HOTBAR_CYCLE.checking(), 100);
			rows = cycleRows(context);
			check(rows[0] == 3 && rows[1] == 3, "d) 첫 열의 두 칸이 비어 있을 때 서버가 줄 2 묶음을 모두 되돌렸는데 줄 3 으로 돌아오지 않았습니다 (지금 줄, 가고 싶은 줄): " + Arrays.toString(rows));
			checkStacksBothSides(context, server, twin, "d) 서버가 모두 되돌린 뒤");
			check(clicks.take().isEmpty(), "d) 되돌린 것을 알아채고 클릭을 보냈습니다");
			check(context.computeOnClient(minecraft -> Modules.HOTBAR_CYCLE.indicatorAtMillis()) >= twinRevertedAt, "d) 되돌린 것을 알아챘는데 줄 표시를 다시 띄우지 않았습니다");
			flickHotbarRow(context, input, 1.0, 2);
			checkStacksBothSides(context, server, swappedStacks(twin, 2), "d) 되돌린 뒤 다음 휠 위 1칸(줄 2) 뒤");
			check(clicks.take().equals(swapClicks(2)), "d) 되돌린 뒤 다음 휠 위 1칸에 보낸 클릭이 줄 2 묶음(9번)이 아닙니다");
			check(itemCount(serverStacks(server)) == twinTotal, "d) 되돌린 뒤 다음 휠에 물건 수가 바뀌었습니다");
			flickHotbarRow(context, input, -1.0, 3);
			checkStacksBothSides(context, server, twin, "d) 제자리로 돌아온 뒤");
			check(clicks.take().equals(swapClicks(2)), "d) 제자리로 돌아오는 클릭이 줄 2 묶음(9번)이 아닙니다");
		} finally {
			context.runOnClient(minecraft -> shown.forEach(element -> element.setEnabled(true)));
		}

		List<UUID> dropped = new ArrayList<>(droppedItems(server));
		dropped.removeAll(droppedBefore);
		check(dropped.isEmpty(), "서버가 클릭을 되돌리는 동안 바닥에 떨어진 물건이 있습니다: " + dropped.size() + "개");
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 핫바 빠른 변경 — 서버가 묶음을 모두·앞부분만 되돌리면 열마다 줄을 맞추고 (보이지 않는 클릭이 있어도), 상관없는 변화는 그대로 (클릭을 더 보내지 않음)");
		finishHotbarCycle(context, input, server, start);
	}

	/**
	 * 클라이언트가 "서버가 묶음의 앞부분만 받은" 배치를 잠깐 보는 경우와, 그런 배치가 자리 잡는 동안의 휠.
	 *  1) 서버는 묶음을 다 받았다. 서버의 stateId 가 클라이언트가 보낸 것보다 앞서 있으면 (같은 틱의 공격으로 무기가 닳음 등) 바닐라 서버는 묶음의 클릭을
	 *     하나씩 받을 때마다 메뉴 전체를 다시 보내고, 클라이언트는 앞의 1..n 번만 한 배치를 잇달아 받는다. 그 사이에 클라이언트 틱이 돌면 모듈은 앞부분만 받은
	 *     것 같은 배치를 본다. 내장 서버에서 흉내 낸다: 3→2 묶음이 서버에 닿은 뒤 서버가 "앞의 5번만 받은" 배치를 다시 보내고, 클라이언트가 그것을 받은
	 *     다음 틱에 다 받은 배치를 다시 보낸다. 모듈은 고치지 않는다 (배치와 메뉴의 stateId 가 3틱 동안 그대로여야 고친다): 확인이 끝날 때까지 줄 2, 클릭 없음,
	 *     줄 표시 그대로다. 다음 휠 위 1칸은 클라이언트·서버 모두 정확히 "핫바에 줄 1" 이다 (줄 2 아홉 칸을 되돌리고 줄 1 아홉 칸을 바꾼다, 18번).
	 *  2) 서버가 정말로 앞의 5번만 받았다 (그 배치가 그대로 남는다). 모듈이 그 배치를 한 번 본 뒤에 휠 위 1칸을 돌린다. 자리 잡는 동안에는 묶음을 보내지 않고
	 *     가고 싶은 줄만 1 로 옮겨 간다. 자리 잡으면 열마다의 줄을 고친 다음 휠로 고른 줄 1 로 간다: 앞 다섯 열을 줄 2 와 바꿔 제자리로 되돌리고(5번)
	 *     아홉 열을 줄 1 과 바꾼다(9번).
	 *  3) 서버가 묶음을 다 받았고, 앞부분만 받은 배치가 내용은 같고 stateId 만 바뀌어 한 번 더 온 다음에 다 받은 배치가 온다 (클릭마다 다시 보낸 메뉴 사이에
	 *     보이지 않는 클릭이 끼면 이렇게 보인다). stateId 가 바뀌면 처음부터 다시 세므로 고치지 않는다. stateId 를 보지 않으면 다 받은 배치가 닿기 전에 고친다.
	 *  4) 3) 과 같은데 stateId 대신 묶음이 건드린 칸의 물건만 바뀐다: 클라이언트가 그 칸의 개수를 미리 줄인다 (블록을 놓으면 서버가 답하기 전에 줄인다).
	 *     물건이 바뀌면 처음부터 다시 세므로 고치지 않는다. 물건을 보지 않으면 다 받은 배치가 닿기 전에 고친다.
	 *     3)·4) 는 모듈이 시계로 재는 최소 시간(150 ms)을 테스트 스레드가 멈춰서 미리 채운다. 그래서 고치는지는 틱 수와 다시 세기로만 정해진다.
	 *     1)·3)·4) 모두 고치지 않았으면 다음 휠 위 1칸이 정확히 "핫바에 줄 1" 이다 (checkPrefixNotCorrected).
	 *  5) 앞부분만 받은 배치가 자리 잡기를 기다리는 동안 휠을 돌리고 인벤토리를 열었다가 닫는다. 화면이 열린 틱에 가고 싶은 줄을 되돌리고 (자리 잡기 밖에서
	 *     휠을 돌린 틱에 화면이 열린 것과 같다), 자리 잡으면 열마다의 줄만 고치고 줄은 바꾸지 않는다 (클릭 없음). 다음 휠 위 1칸은 2) 와 같다.
	 *  6) 끊겼던 게임은 한 프레임에 패킷을 한 번 처리하고 틱을 몰아서 돈다. 클라이언트가 앞부분만 받은 배치를 받은 뒤 패킷 처리 없이 모듈의 틱을 네 번
	 *     잇달아 부른다 (그 사이 시간은 거의 0). 틱 수로는 자리 잡았지만 처음 본 뒤로 150 ms 가 지나지 않았으므로 고치지 않는다 (시간을 보지 않으면
	 *     네 번째에 고친다). 서버는 정말로 앞의 5번만 받았으므로 다음 프레임들에서 150 ms 가 지나면 고치고, 다음 휠 위 1칸은 2) 와 같다.
	 * 물건 수는 그대로이고 바닥에 떨어진 것이 없다.
	 */
	private static void testHotbarCycleTransientPrefix(ClientGameTestContext context, TestInput input, TestServerContext server) {
		HotbarCycleStart start = startHotbarCycle(context, server);
		context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(true));
		List<UUID> droppedBefore = droppedItems(server);

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			// 1) 앞부분만 받은 배치가 한 틱 보인다.
			List<ItemStack> home = serverStacks(server);
			int total = itemCount(home);
			flickHotbarRow(context, input, 1.0, 2);
			List<ItemStack> full = swappedStacks(home, 2);
			checkStacksBothSides(context, server, full, "1) 휠 위 1칸(줄 2) 뒤");
			check(clicks.take().equals(swapClicks(2)), "1) 휠 위 1칸에 보낸 클릭이 줄 2 묶음(9번)이 아닙니다");
			long switchedAt = context.computeOnClient(minecraft -> Modules.HOTBAR_CYCLE.indicatorAtMillis());
			List<ItemStack> prefix = swappedStacks(home, 2, 2, 2, 2, 2, 3, 3, 3, 3);
			sendInventory(server, prefix);
			context.waitFor(minecraft -> sameStacks(minecraft.player.getInventory(), prefix));
			// 다음 틱의 모듈은 앞부분만 받은 배치를 본다 (클라이언트 틱이 그 틱의 패킷 처리보다 먼저 돈다). 그 다음 틱부터는 다 받은 배치다.
			sendInventory(server, full);
			context.waitTick();
			context.waitFor(minecraft -> !Modules.HOTBAR_CYCLE.checking(), 100);
			checkStacksBothSides(context, server, full, "1) 앞부분만 받은 배치가 잠깐 보인 뒤");
			int[] rows = cycleRows(context);
			check(rows[0] == 2 && rows[1] == 2, "1) 앞부분만 받은 배치가 잠깐 보인 뒤 줄이 2 가 아닙니다 (지금 줄, 가고 싶은 줄): " + Arrays.toString(rows));
			check(clicks.take().isEmpty(), "1) 앞부분만 받은 배치가 잠깐 보이자 클릭을 보냈습니다");
			check(context.computeOnClient(minecraft -> Modules.HOTBAR_CYCLE.indicatorAtMillis()) == switchedAt, "1) 앞부분만 받은 배치가 잠깐 보이자 줄 표시를 다시 띄웠습니다");
			flickHotbarRow(context, input, 1.0, 1);
			checkStacksBothSides(context, server, swappedStacks(home, 1), "1) 앞부분만 받은 배치가 잠깐 보인 뒤 다음 휠 위 1칸(줄 1) 뒤");
			check(itemCount(serverStacks(server)) == total, "1) 앞부분만 받은 배치가 잠깐 보인 뒤 다음 휠에 물건 수가 바뀌었습니다");
			List<String> sent = clicks.take();
			check(sent.equals(swapClicks(2, 1)), "1) 앞부분만 받은 배치가 잠깐 보인 뒤 다음 휠 위 1칸에 보낸 클릭이 줄 2 되돌리기와 줄 1 묶음(18번)이 아닙니다 (" + sent.size() + "번): " + sent);
			flickHotbarRow(context, input, -2.0, 3);
			checkStacksBothSides(context, server, home, "1) 제자리로 돌아온 뒤");
			check(clicks.take().equals(swapClicks(1)), "1) 제자리로 돌아오는 클릭이 줄 1 묶음(9번)이 아닙니다");

			// 2) 앞부분만 받은 배치가 남고, 자리 잡는 동안 휠을 돌린다. 앞 묶음의 확인 시간이 끝난 뒤에 시작한다.
			context.waitFor(minecraft -> !Modules.HOTBAR_CYCLE.checking(), 100);
			flickHotbarRow(context, input, 1.0, 2);
			checkStacksBothSides(context, server, full, "2) 휠 위 1칸(줄 2) 뒤");
			check(clicks.take().equals(swapClicks(2)), "2) 휠 위 1칸에 보낸 클릭이 줄 2 묶음(9번)이 아닙니다");
			sendInventory(server, prefix);
			context.waitFor(minecraft -> sameStacks(minecraft.player.getInventory(), prefix));
			context.waitTick();
			input.holdKey(CafeteriaClient.hotbarCycleKey);
			input.scroll(1.0);
			input.releaseKey(CafeteriaClient.hotbarCycleKey);
			context.waitTick();
			rows = cycleRows(context);
			check(rows[0] == 2 && rows[1] == 1, "2) 앞부분만 받은 배치가 자리 잡는 동안 휠을 돌렸는데 줄이 (2, 1) 이 아닙니다 (지금 줄, 가고 싶은 줄): " + Arrays.toString(rows));
			check(clicks.take().isEmpty(), "2) 앞부분만 받은 배치가 자리 잡는 동안 묶음을 보냈습니다");
			context.waitFor(minecraft -> Modules.HOTBAR_CYCLE.row() == 1, 20);
			checkStacksBothSides(context, server, swappedStacks(home, 1), "2) 자리 잡은 뒤 휠로 고른 줄 1 로 간 뒤");
			check(itemCount(serverStacks(server)) == total, "2) 자리 잡은 뒤 줄 1 로 가며 물건 수가 바뀌었습니다");
			List<String> realign = new ArrayList<>();

			for (int column = 0; column < 5; column++) {
				realign.add("0:" + cycleSlot(2, column) + ":" + column + ":SWAP");
			}

			realign.addAll(swapClicks(1));
			sent = clicks.take();
			check(sent.equals(realign), "2) 자리 잡은 뒤 보낸 클릭이 앞 다섯 열 되돌리기(5번)와 줄 1 묶음(9번)이 아닙니다 (" + sent.size() + "번): " + sent);
			flickHotbarRow(context, input, -2.0, 3);
			checkStacksBothSides(context, server, home, "2) 제자리로 돌아온 뒤");
			check(clicks.take().equals(swapClicks(1)), "2) 제자리로 돌아오는 클릭이 줄 1 묶음(9번)이 아닙니다");

			// 3) 같은 배치가 새 stateId 로 한 번 더 온다. 클라이언트는 다음 틱 끝에 받고 모듈은 그 다음 틱에 본다.
			//    모듈이 세는 수: 그대로 1, 새 stateId 라서 처음부터 0, 1. 그 뒤에 다 받은 배치가 닿아 버린다 (stateId 를 보지 않으면 1, 2, 3 이 되어 고친다).
			switchedAt = seePrefix(context, input, server, clicks, home, "3)");
			pauseTestThread(200);
			sendInventory(server, prefix);
			context.waitTicks(3);
			sendInventory(server, full);
			checkPrefixNotCorrected(context, input, server, clicks, home, switchedAt, "3)");

			// 4) 클라이언트가 묶음이 건드린 칸(앞의 5번이 핫바 0번으로 옮긴 조약돌)의 개수를 미리 줄인다. stateId 는 그대로다.
			//    모듈이 세는 수: 물건이 바뀌어 처음부터 0, 1, 2. 그 뒤에 다 받은 배치가 닿아 버린다 (물건을 보지 않으면 1, 2, 3 이 되어 고친다).
			server.runOnServer(minecraftServer -> minecraftServer.getPlayerList().getPlayers().get(0).getInventory().setItem(cycleSlot(2, 0), new ItemStack(Items.COBBLESTONE, 20)));
			context.waitFor(minecraft -> minecraft.player.getInventory().getItem(cycleSlot(2, 0)).is(Items.COBBLESTONE));
			List<ItemStack> stones = serverStacks(server);
			switchedAt = seePrefix(context, input, server, clicks, stones, "4)");
			pauseTestThread(200);
			context.runOnClient(minecraft -> minecraft.player.getInventory().getItem(cycleSlot(3, 0)).shrink(1));
			context.waitTicks(2);
			sendInventory(server, swappedStacks(stones, 2));
			checkPrefixNotCorrected(context, input, server, clicks, stones, switchedAt, "4)");

			// 5) 앞부분만 받은 배치가 남고, 자리 잡기를 기다리는 동안 휠을 돌린 다음 인벤토리를 실제 인벤토리 키로 연다 (그 틱의 키 처리가 화면을 연 다음에
			//    모듈의 틱이 돈다). 화면을 닫은 뒤 자리 잡아도 줄을 바꾸지 않는다.
			seePrefix(context, input, server, clicks, stones, "5)");
			input.holdKey(CafeteriaClient.hotbarCycleKey);
			input.scroll(1.0);
			input.releaseKey(CafeteriaClient.hotbarCycleKey);
			rows = cycleRows(context);
			check(rows[0] == 2 && rows[1] == 1, "5) 앞부분만 받은 배치가 자리 잡는 동안 휠을 돌렸는데 가고 싶은 줄만 1 로 바뀌지 않았습니다 (지금 줄, 가고 싶은 줄): " + Arrays.toString(rows));
			input.pressKey(options -> options.keyInventory);
			check(context.computeOnClient(minecraft -> minecraft.gui.screen() instanceof InventoryScreen), "5) 인벤토리 키를 눌렀는데 그 틱에 인벤토리가 열리지 않았습니다");
			rows = cycleRows(context);
			check(rows[0] == 2 && rows[1] == 2, "5) 앞부분만 받은 배치가 자리 잡는 동안 인벤토리를 열었는데 가고 싶은 줄이 지금 줄로 돌아오지 않았습니다 (지금 줄, 가고 싶은 줄): " + Arrays.toString(rows));
			context.setScreen(() -> null);
			context.waitFor(minecraft -> !Modules.HOTBAR_CYCLE.checking(), 100);
			List<ItemStack> stonesPrefix = swappedStacks(stones, 2, 2, 2, 2, 2, 3, 3, 3, 3);
			checkStacksBothSides(context, server, stonesPrefix, "5) 인벤토리를 열었다 닫고 자리 잡은 뒤");
			rows = cycleRows(context);
			check(rows[0] == 2 && rows[1] == 2, "5) 인벤토리를 열었다 닫고 자리 잡은 뒤 줄이 (2, 2) 가 아닙니다 (지금 줄, 가고 싶은 줄): " + Arrays.toString(rows));
			sent = clicks.take();
			check(sent.isEmpty(), "5) 자리 잡는 동안 휠을 돌리고 인벤토리를 열었다 닫았는데 줄을 바꿨습니다 (" + sent.size() + "번): " + sent);
			flickHotbarRow(context, input, 1.0, 1);
			checkStacksBothSides(context, server, swappedStacks(stones, 1), "5) 자리 잡은 뒤 다음 휠 위 1칸(줄 1) 뒤");
			check(itemCount(serverStacks(server)) == itemCount(stones), "5) 다음 휠에 물건 수가 바뀌었습니다");
			sent = clicks.take();
			check(sent.equals(realign), "5) 자리 잡은 뒤 다음 휠 위 1칸에 보낸 클릭이 앞 다섯 열 되돌리기(5번)와 줄 1 묶음(9번)이 아닙니다 (" + sent.size() + "번): " + sent);
			flickHotbarRow(context, input, -2.0, 3);
			checkStacksBothSides(context, server, stones, "5) 제자리로 돌아온 뒤");
			check(clicks.take().equals(swapClicks(1)), "5) 제자리로 돌아오는 클릭이 줄 1 묶음(9번)이 아닙니다");

			// 6) 끊겼던 게임이 한 프레임에 틱을 몰아서 돈다: 클라이언트가 앞부분만 받은 배치를 받은 뒤 패킷 처리 없이 모듈의 틱이 네 번 잇달아 돈다
			//    (그 사이 시간은 거의 0). 틱 수로는 자리 잡았지만 처음 본 뒤로 150 ms 가 지나지 않았으므로 고치지 않는다 (시간을 보지 않으면 네 번째에 고친다).
			//    서버는 정말로 앞의 5번만 받았으므로 다음 프레임들에서 150 ms 가 지나면 고치고, 다음 휠 위 1칸은 2) 와 같다.
			context.waitFor(minecraft -> !Modules.HOTBAR_CYCLE.checking(), 100);
			flickHotbarRow(context, input, 1.0, 2);
			checkStacksBothSides(context, server, swappedStacks(stones, 2), "6) 휠 위 1칸(줄 2) 뒤");
			check(clicks.take().equals(swapClicks(2)), "6) 휠 위 1칸에 보낸 클릭이 줄 2 묶음(9번)이 아닙니다");
			sendInventory(server, stonesPrefix);
			// 클라이언트가 그 배치를 받은 프레임에서는 모듈의 틱이 패킷 처리보다 먼저 돌았으므로, 모듈은 아직 그 배치를 보지 않았다.
			context.waitFor(minecraft -> sameStacks(minecraft.player.getInventory(), stonesPrefix));
			boolean held = context.computeOnClient(minecraft -> {
				for (int tick = 0; tick < 4; tick++) {
					Modules.HOTBAR_CYCLE.tick(minecraft);
				}

				return Modules.HOTBAR_CYCLE.checking();
			});
			check(held, "6) 한 프레임에 몰아서 돈 틱 네 번 만에 (처음 본 뒤 150 ms 가 지나기 전에) 앞부분만 받은 배치를 고쳤습니다");
			context.waitFor(minecraft -> !Modules.HOTBAR_CYCLE.checking(), 100);
			checkStacksBothSides(context, server, stonesPrefix, "6) 몰아서 돈 틱 뒤에 자리 잡은 뒤");
			rows = cycleRows(context);
			check(rows[0] == 2 && rows[1] == 2, "6) 자리 잡은 뒤 줄이 (2, 2) 가 아닙니다 (지금 줄, 가고 싶은 줄): " + Arrays.toString(rows));
			sent = clicks.take();
			check(sent.isEmpty(), "6) 자리 잡을 때 클릭을 보냈습니다 (" + sent.size() + "번): " + sent);
			flickHotbarRow(context, input, 1.0, 1);
			checkStacksBothSides(context, server, swappedStacks(stones, 1), "6) 자리 잡은 뒤 다음 휠 위 1칸(줄 1) 뒤");
			check(itemCount(serverStacks(server)) == itemCount(stones), "6) 다음 휠에 물건 수가 바뀌었습니다");
			sent = clicks.take();
			check(sent.equals(realign), "6) 자리 잡은 뒤 다음 휠 위 1칸에 보낸 클릭이 앞 다섯 열 되돌리기(5번)와 줄 1 묶음(9번)이 아닙니다 (" + sent.size() + "번): " + sent);
			flickHotbarRow(context, input, -2.0, 3);
			checkStacksBothSides(context, server, stones, "6) 제자리로 돌아온 뒤");
			check(clicks.take().equals(swapClicks(1)), "6) 제자리로 돌아오는 클릭이 줄 1 묶음(9번)이 아닙니다");
		}

		List<UUID> dropped = new ArrayList<>(droppedItems(server));
		dropped.removeAll(droppedBefore);
		check(dropped.isEmpty(), "앞부분만 받은 배치를 보는 동안 바닥에 떨어진 물건이 있습니다: " + dropped.size() + "개");
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 핫바 빠른 변경 — 앞부분만 받은 배치가 잠깐 보이면 고치지 않고 (stateId·물건이 바뀌면 다시 셈), 자리 잡는 동안은 묶음을 보내지 않다가 휠로 고른 줄로 감 (화면이 열리면 취소), 한 프레임에 몰아서 돈 틱으로는 150 ms 전에 고치지 않음");
		finishHotbarCycle(context, input, server, start);
	}

	/**
	 * 앞부분만 받은 배치를 클라이언트가 보게 한다 (testHotbarCycleTransientPrefix): 앞 묶음의 확인이 끝난 뒤 휠 위 1칸(줄 2)으로 3→2 묶음을 보내고,
	 * 서버가 그 묶음을 다 받은 뒤 "앞의 5번만 받은" 배치를 다시 보낸다. 모듈이 그 배치를 처음 본 틱(자리 잡기를 기다리기 시작)에 돌아온다.
	 * home 은 묶음 직전의 36칸이고, 돌려주는 값은 그 묶음 때 띄운 줄 표시 시각이다.
	 */
	private static long seePrefix(ClientGameTestContext context, TestInput input, TestServerContext server, ClickRecorder clicks, List<ItemStack> home, String step) {
		context.waitFor(minecraft -> !Modules.HOTBAR_CYCLE.checking(), 100);
		flickHotbarRow(context, input, 1.0, 2);
		checkStacksBothSides(context, server, swappedStacks(home, 2), step + " 휠 위 1칸(줄 2) 뒤");
		check(clicks.take().equals(swapClicks(2)), step + " 휠 위 1칸에 보낸 클릭이 줄 2 묶음(9번)이 아닙니다");
		long switchedAt = context.computeOnClient(minecraft -> Modules.HOTBAR_CYCLE.indicatorAtMillis());
		List<ItemStack> prefix = swappedStacks(home, 2, 2, 2, 2, 2, 3, 3, 3, 3);
		sendInventory(server, prefix);
		context.waitFor(minecraft -> sameStacks(minecraft.player.getInventory(), prefix));
		// 다음 틱의 모듈이 그 배치를 처음 본다 (클라이언트 틱이 그 틱의 패킷 처리보다 먼저 돈다).
		context.waitTick();
		return switchedAt;
	}

	/**
	 * 서버가 묶음을 다 받았는데 앞부분만 받은 배치를 본 모듈이 고치지 않았는지 본다 (testHotbarCycleTransientPrefix). 확인이 끝난 뒤 양쪽 36칸이 "핫바에 줄 2"
	 * 그대로이고 줄 (2, 2), 클릭 없음, 줄 표시 그대로다. 다음 휠 위 1칸은 정확히 "핫바에 줄 1" 이다 (줄 2 되돌리기와 줄 1 묶음, 18번, 물건 수 그대로).
	 * 고쳤으면 앞 다섯 열만 줄 2 로 세어서 이 휠이 뒤 네 열을 틀리게 바꾼다. 끝에 제자리(줄 3)로 돌아간다. home 은 묶음 직전의 36칸이다.
	 */
	private static void checkPrefixNotCorrected(ClientGameTestContext context, TestInput input, TestServerContext server, ClickRecorder clicks, List<ItemStack> home,
		long switchedAt, String step) {
		context.waitFor(minecraft -> !Modules.HOTBAR_CYCLE.checking(), 100);
		checkStacksBothSides(context, server, swappedStacks(home, 2), step + " 앞부분만 받은 배치를 본 뒤");
		int[] rows = cycleRows(context);
		check(rows[0] == 2 && rows[1] == 2, step + " 앞부분만 받은 배치를 본 뒤 줄이 2 가 아닙니다 (지금 줄, 가고 싶은 줄): " + Arrays.toString(rows));
		check(clicks.take().isEmpty(), step + " 앞부분만 받은 배치를 보고 클릭을 보냈습니다");
		check(context.computeOnClient(minecraft -> Modules.HOTBAR_CYCLE.indicatorAtMillis()) == switchedAt, step + " 앞부분만 받은 배치를 보고 줄 표시를 다시 띄웠습니다");
		flickHotbarRow(context, input, 1.0, 1);
		checkStacksBothSides(context, server, swappedStacks(home, 1), step + " 앞부분만 받은 배치를 본 뒤 다음 휠 위 1칸(줄 1) 뒤");
		check(itemCount(serverStacks(server)) == itemCount(home), step + " 다음 휠에 물건 수가 바뀌었습니다");
		List<String> sent = clicks.take();
		check(sent.equals(swapClicks(2, 1)), step + " 다음 휠 위 1칸에 보낸 클릭이 줄 2 되돌리기와 줄 1 묶음(18번)이 아닙니다 (" + sent.size() + "번): " + sent);
		flickHotbarRow(context, input, -2.0, 3);
		checkStacksBothSides(context, server, home, step + " 제자리로 돌아온 뒤");
		check(clicks.take().equals(swapClicks(1)), step + " 제자리로 돌아오는 클릭이 줄 1 묶음(9번)이 아닙니다");
	}

	/** 테스트 스레드만 millis 동안 멈춘다 (그동안 게임은 다음 틱을 기다린다). 모듈이 시계로 재는 최소 시간을 틱 수와 상관없이 채울 때 쓴다. */
	private static void pauseTestThread(long millis) {
		try {
			Thread.sleep(millis);
		} catch (InterruptedException e) {
			throw new AssertionError("테스트 스레드가 기다리다가 끊겼습니다", e);
		}
	}

	/** 서버 플레이어 인벤토리 36칸을 stacks 로 바꾸고 메뉴 전체를 다시 보낸다 (stateId 가 바뀐다). */
	private static void sendInventory(TestServerContext server, List<ItemStack> stacks) {
		server.runOnServer(minecraftServer -> {
			var player = minecraftServer.getPlayerList().getPlayers().get(0);

			for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
				player.getInventory().setItem(slot, stacks.get(slot).copy());
			}

			player.inventoryMenu.sendAllDataToRemote();
		});
	}

	/** 서버 플레이어 인벤토리 36칸의 복사본. */
	private static List<ItemStack> serverStacks(TestServerContext server) {
		return server.computeOnServer(minecraftServer -> inventoryStacks(minecraftServer.getPlayerList().getPlayers().get(0).getInventory()));
	}

	/** stacks(36칸)에서 열마다 rows[열] 줄을 같은 열의 핫바 칸과 바꾼 배치. rows 가 하나면 모든 열이 그 줄이고, 3 인 열은 그대로다. */
	private static List<ItemStack> swappedStacks(List<ItemStack> stacks, int... rows) {
		List<ItemStack> layout = new ArrayList<>(stacks);

		for (int column = 0; column < 9; column++) {
			int row = rows[rows.length == 1 ? 0 : column];

			if (row != HotbarCycleModule.HOTBAR_ROW) {
				layout.set(column, stacks.get(cycleSlot(row, column)));
				layout.set(cycleSlot(row, column), stacks.get(column));
			}
		}

		return layout;
	}

	private static int itemCount(List<ItemStack> stacks) {
		return stacks.stream().mapToInt(ItemStack::getCount).sum();
	}

	/** 클라이언트·서버 인벤토리 36칸이 모두 stacks 가 될 때까지 많아야 40틱 기다린 뒤 (개수·구성 요소까지) 같은지 본다. */
	private static void checkStacksBothSides(ClientGameTestContext context, TestServerContext server, List<ItemStack> stacks, String when) {
		for (int tick = 0; tick < 40; tick++) {
			if (server.computeOnServer(minecraftServer -> sameStacks(minecraftServer.getPlayerList().getPlayers().get(0).getInventory(), stacks))
				&& context.computeOnClient(minecraft -> sameStacks(minecraft.player.getInventory(), stacks))) {
				return;
			}

			context.waitTick();
		}

		String serverDifferences = server.computeOnServer(minecraftServer -> stackDifferences(minecraftServer.getPlayerList().getPlayers().get(0).getInventory(), stacks));
		String clientDifferences = context.computeOnClient(minecraft -> stackDifferences(minecraft.player.getInventory(), stacks));
		throw new AssertionError(when + " 인벤토리가 기대와 다릅니다 (칸: 지금 ≠ 기대) 클라이언트 " + clientDifferences + ", 서버 " + serverDifferences);
	}

	/** inventory 가 stacks 와 다른 칸 ("칸: 지금 ≠ 기대"), 앞에서부터 많아야 여섯 개. */
	private static String stackDifferences(Inventory inventory, List<ItemStack> stacks) {
		List<String> differences = new ArrayList<>();

		for (int slot = 0; slot < Inventory.INVENTORY_SIZE && differences.size() < 6; slot++) {
			if (!ItemStack.matches(inventory.getItem(slot), stacks.get(slot))) {
				differences.add(slot + ": " + inventory.getItem(slot) + " ≠ " + stacks.get(slot));
			}
		}

		return differences.toString();
	}

	/** 프리룩이 켜져 있는지(on)와 시점(camera)이 기대대로인지 본다. */
	private static void checkFreelook(ClientGameTestContext context, boolean on, CameraType camera, String when) {
		boolean active = context.computeOnClient(minecraft -> Modules.FREELOOK.isActive());
		CameraType shown = cameraType(context);
		check(active == on && shown == camera, when + " 프리룩이 " + (on ? "켜져" : "꺼져") + " 있어야 합니다 (프리룩 " + active + ", 시점 " + shown + ")");
	}

	/** 토글 방식 프리룩이 지금처럼 누를 때 바뀐다: 누른 틱에 켜지고 떼도 켜진 채이며, 다시 누른 틱에 꺼지고 떼도 꺼진 채다. */
	private static void checkFreelookTogglesOnPress(ClientGameTestContext context, TestInput input, CameraType camera, String when) {
		input.holdKey(CafeteriaClient.freelookKey);
		context.waitTick();
		checkFreelook(context, true, CameraType.THIRD_PERSON_BACK, when + " 토글 방식에서 키를 누른 틱에");
		input.releaseKey(CafeteriaClient.freelookKey);
		context.waitTick();
		checkFreelook(context, true, CameraType.THIRD_PERSON_BACK, when + " 토글 방식에서 키를 뗀 뒤에도");
		input.holdKey(CafeteriaClient.freelookKey);
		context.waitTick();
		checkFreelook(context, false, camera, when + " 토글 방식에서 다시 누른 틱에");
		input.releaseKey(CafeteriaClient.freelookKey);
		context.waitTick();
		checkFreelook(context, false, camera, when + " 토글 방식에서 다시 뗀 뒤에도");
	}

	/** 핫바 빠른 변경 검사 전의 게임 모드와 시점. 검사가 끝나면 되돌리고 확인한다. */
	private record HotbarCycleStart(GameType mode, CameraType camera) {
	}

	/**
	 * 핫바 빠른 변경 검사 준비: 화면을 닫고, 서바이벌로 바꾸고 (실제 PvP 상황), 인벤토리 네 줄에 처음 배치(cycleItem)를 넣는다. 모듈은 꺼진 채로 둔다.
	 * 앞 검사가 모듈을 켜 두었거나 핫바를 다른 줄에 둔 채로 끝났으면 여기서 걸린다.
	 */
	private static HotbarCycleStart startHotbarCycle(ClientGameTestContext context, TestServerContext server) {
		context.setScreen(() -> null);
		int[] rows = cycleRows(context);
		check(!Modules.HOTBAR_CYCLE.isEnabled() && rows[0] == HotbarCycleModule.HOTBAR_ROW && rows[1] == HotbarCycleModule.HOTBAR_ROW,
			"앞 검사가 핫바 빠른 변경을 켜 두었거나 핫바를 다른 줄에 둔 채로 끝났습니다: " + Arrays.toString(rows));
		HotbarCycleStart start = context.computeOnClient(minecraft -> new HotbarCycleStart(minecraft.gameMode.getPlayerMode(), minecraft.options.getCameraType()));

		if (start.mode() != GameType.SURVIVAL) {
			server.runCommand("gamemode survival @a");
			context.waitFor(minecraft -> minecraft.gameMode.getPlayerMode() == GameType.SURVIVAL);
		}

		server.runOnServer(minecraftServer -> {
			Inventory inventory = minecraftServer.getPlayerList().getPlayers().get(0).getInventory();
			inventory.clearContent();

			for (int row = 0; row < 4; row++) {
				for (int column = 0; column < 9; column++) {
					inventory.setItem(cycleSlot(row, column), cycleItem(row, column));
				}
			}
		});
		context.waitFor(minecraft -> Arrays.equals(rowLayout(minecraft.player.getInventory()), new int[] {0, 1, 2, 3}));
		return start;
	}

	/**
	 * 핫바 빠른 변경 검사 정리: 키를 떼고, 모듈을 끄고, 인벤토리를 비우고, 게임 모드를 되돌린다.
	 * 프리룩 키도 같은 왼쪽 Alt 라서 함께 눌려 있었다. 키를 떼면 프리룩이 끝나고 시점이 검사 전으로 돌아와야 한다.
	 * 인벤토리는 모듈이 마지막 묶음을 서버가 받아들였는지 다 확인한 뒤(40틱, 꺼져 있어도 확인한다)에 비운다. 확인하는 동안 인벤토리를 통째로 바꾸면
	 * (다음 검사의 처음 배치) 모듈이 그것을 서버가 묶음을 되돌린 것으로 보거나, 다음 검사의 묶음을 옛 배치에서부터 맞춰 보게 된다 (testHotbarCycleServerRevert).
	 */
	private static void finishHotbarCycle(ClientGameTestContext context, TestInput input, TestServerContext server, HotbarCycleStart start) {
		input.releaseKey(CafeteriaClient.hotbarCycleKey);
		context.setScreen(() -> null);
		context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(false));
		context.waitFor(minecraft -> !Modules.HOTBAR_CYCLE.checking(), 100);
		server.runCommand("clear @a");

		if (start.mode() != GameType.SURVIVAL) {
			server.runCommand("gamemode " + start.mode().getName() + " @a");
		}

		context.waitFor(minecraft -> minecraft.player.getInventory().isEmpty() && minecraft.gameMode.getPlayerMode() == start.mode());
		context.waitTicks(3);
		check(context.computeOnClient(minecraft -> !Modules.FREELOOK.isActive() && minecraft.options.getCameraType() == start.camera()),
			"핫바 빠른 변경 키(왼쪽 Alt)를 뗐는데 프리룩이 끝나지 않았거나 시점이 돌아오지 않았습니다: " + cameraType(context));
		int[] rows = cycleRows(context);
		check(rows[0] == HotbarCycleModule.HOTBAR_ROW && rows[1] == HotbarCycleModule.HOTBAR_ROW, "검사를 마쳤는데 핫바가 제자리(3)가 아닙니다: " + Arrays.toString(rows));
	}

	/**
	 * 키를 누른 채 휠을 notches 칸(위 +, 아래 -) 한 틱 안에 돌리고 그 틱을 보낸다. 그 틱이 끝나면 핫바가 줄 row 에 가 있고 (가고 싶은 줄도 row),
	 * 네 줄이 layout (줄마다 처음 배치의 몇 번 줄 물건인지)이고, 선택 칸은 그대로여야 한다. 애니메이션이 쓰는 값도 본다:
	 * 바뀌기 직전의 핫바, 바뀐 시각(이번 틱), 방향(휠 위 -1, 아래 +1).
	 * 서버로 보낸 클릭은 그 틱의 한 묶음뿐이고 swappedRows 의 줄을 차례로 핫바와 바꾼 것이어야 하며, 서버의 인벤토리도 layout 이 되어야 한다.
	 */
	private static void cycleHotbar(ClientGameTestContext context, TestInput input, TestServerContext server, ClickRecorder clicks, int notches, int row, int[] layout, int... swappedRows) {
		cycleHotbar(context, input, server, clicks, () -> {
		}, notches, row, layout, swappedRows);
	}

	/** 위와 같고, 휠을 돌린 뒤 그 틱을 보내기 전에 beforeTick 을 한다 (같은 틱에 키 떼기 등). */
	private static void cycleHotbar(ClientGameTestContext context, TestInput input, TestServerContext server, ClickRecorder clicks, Runnable beforeTick, int notches, int row, int[] layout, int... swappedRows) {
		cycleHotbarWith(context, server, clicks, "휠 " + (notches > 0 ? "위 " : "아래 ") + Math.abs(notches) + "칸", () -> {
			for (int i = 0; i < Math.abs(notches); i++) {
				input.scroll(Math.signum(notches));
			}

			beforeTick.run();
		}, notches > 0, row, layout, swappedRows);
	}

	/** 위와 같고, 휠은 wheel 이 돌린다 (그 뒤 그 틱을 보낸다). up 은 휠을 위로 돌렸는지 (바뀐 방향 -1, 아니면 +1), move 는 실패 메시지에 쓰는 이름. */
	private static void cycleHotbarWith(ClientGameTestContext context, TestServerContext server, ClickRecorder clicks, String move, Runnable wheel, boolean up, int row, int[] layout, int... swappedRows) {
		int slot = selectedSlot(context);
		List<ItemStack> hotbar = context.computeOnClient(minecraft -> {
			List<ItemStack> stacks = new ArrayList<>();

			for (int column = 0; column < 9; column++) {
				stacks.add(minecraft.player.getInventory().getItem(column).copy());
			}

			return stacks;
		});
		long before = context.computeOnClient(minecraft -> Util.getMillis());
		wheel.run();
		context.waitTick();
		int[] rows = cycleRows(context);
		check(rows[0] == row && rows[1] == row, move + " 뒤 그 틱에 핫바가 줄 " + row + " 로 가지 않았습니다 (지금 줄, 가고 싶은 줄): " + Arrays.toString(rows));
		int[] shown = clientLayout(context);
		check(Arrays.equals(shown, layout), move + " 뒤 인벤토리 배치가 다릅니다: " + Arrays.toString(shown) + " (기대 " + Arrays.toString(layout) + ")");
		check(selectedSlot(context) == slot, move + " 에 핫바 선택 칸이 움직였습니다: " + slot + " → " + selectedSlot(context));
		boolean[] animation = context.computeOnClient(minecraft -> {
			boolean previous = true;

			for (int column = 0; column < 9; column++) {
				previous &= ItemStack.matches(Modules.HOTBAR_CYCLE.previousStack(column), hotbar.get(column));
			}

			long switched = Modules.HOTBAR_CYCLE.switchedAtMillis();
			return new boolean[] {previous, switched >= before && switched <= Util.getMillis(), Modules.HOTBAR_CYCLE.switchDirection() == (up ? -1 : 1)};
		});
		check(animation[0] && animation[1] && animation[2], move + " 뒤 애니메이션이 쓰는 값이 다릅니다 (바뀌기 전 핫바, 바뀐 시각, 방향): " + Arrays.toString(animation));

		// 클릭이 서버에 닿아 처리되는 데 몇 틱 걸린다. 그 뒤로 더 보낸 클릭이 없는지도 보려고 조금 더 기다린다.
		for (int tick = 0; tick < 40 && !Arrays.equals(serverLayout(server), layout); tick++) {
			context.waitTick();
		}

		int[] serverShown = serverLayout(server);
		check(Arrays.equals(serverShown, layout), move + " 뒤 서버의 인벤토리 배치가 다릅니다: " + Arrays.toString(serverShown) + " (기대 " + Arrays.toString(layout) + ")");
		context.waitTicks(3);
		List<String> sent = clicks.take();
		List<String> expected = swapClicks(swappedRows);
		check(sent.equals(expected), move + " 에 서버로 보낸 클릭이 다릅니다 (" + sent.size() + "번, 기대 " + expected.size() + "번): " + sent);
		int[] settled = clientLayout(context);
		check(Arrays.equals(settled, layout), move + " 뒤 서버와 주고받고 나니 인벤토리 배치가 바뀌었습니다: " + Arrays.toString(settled));
	}

	/** 핫바 빠른 변경이 아무것도 하지 않았다: 제자리(3)이고 가고 싶은 줄도 3, 클라이언트·서버의 배치가 처음 그대로, 서버로 보낸 클릭이 없다. */
	private static void checkHotbarCycleUnchanged(ClientGameTestContext context, TestServerContext server, ClickRecorder clicks, String when) {
		int[] rows = cycleRows(context);
		int[] client = clientLayout(context);
		int[] serverShown = serverLayout(server);
		List<String> sent = clicks.take();
		check(rows[0] == 3 && rows[1] == 3 && Arrays.equals(client, new int[] {0, 1, 2, 3}) && Arrays.equals(serverShown, new int[] {0, 1, 2, 3}) && sent.isEmpty(),
			when + " 핫바 빠른 변경이 동작했습니다: 줄(지금, 가고 싶은) " + Arrays.toString(rows) + ", 클라이언트 " + Arrays.toString(client) + ", 서버 " + Arrays.toString(serverShown) + ", 클릭 " + sent);
	}

	/** 핫바 빠른 변경의 지금 줄과 가고 싶은 줄. */
	private static int[] cycleRows(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> new int[] {Modules.HOTBAR_CYCLE.row(), Modules.HOTBAR_CYCLE.targetRow()});
	}

	private static int[] clientLayout(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> rowLayout(minecraft.player.getInventory()));
	}

	private static int[] serverLayout(TestServerContext server) {
		return server.computeOnServer(minecraftServer -> rowLayout(minecraftServer.getPlayerList().getPlayers().get(0).getInventory()));
	}

	/** 인벤토리 네 줄(0~2 위에서부터, 3 핫바)이 각각 처음 배치(cycleItem)의 몇 번 줄 물건을 같은 열에 그대로 담고 있는지. 어느 줄과도 다르면 -1. */
	private static int[] rowLayout(Inventory inventory) {
		int[] layout = new int[4];

		for (int row = 0; row < 4; row++) {
			layout[row] = -1;

			for (int original = 0; original < 4 && layout[row] < 0; original++) {
				boolean same = true;

				for (int column = 0; column < 9; column++) {
					same &= ItemStack.matches(inventory.getItem(cycleSlot(row, column)), cycleItem(original, column));
				}

				if (same) {
					layout[row] = original;
				}
			}
		}

		return layout;
	}

	/** 줄 row(0~2 인벤토리 위에서부터, 3 핫바)·열 column 의 인벤토리 칸 번호 (Inventory 기준: 핫바 0~8, 인벤토리 9~35). */
	private static int cycleSlot(int row, int column) {
		return row == 3 ? column : 9 + 9 * row + column;
	}

	/**
	 * 핫바 빠른 변경 검사의 처음 배치에서 줄 row·열 column 에 넣는 물건. 줄마다 종류가 다르고, 같은 줄 안에서도 열마다 달라서
	 * (돌·화살은 개수, 포션은 종류, 칼은 닳은 정도) 어느 칸으로 갔는지 알아볼 수 있다.
	 */
	private static ItemStack cycleItem(int row, int column) {
		return switch (row) {
			case 0 -> new ItemStack(Items.STONE, column + 1);
			case 1 -> new ItemStack(Items.ARROW, column + 1);
			case 2 -> PotionContents.createItemStack(Items.SPLASH_POTION, List.of(Potions.HEALING, Potions.SWIFTNESS, Potions.STRENGTH, Potions.REGENERATION,
				Potions.FIRE_RESISTANCE, Potions.NIGHT_VISION, Potions.WATER_BREATHING, Potions.LEAPING, Potions.POISON).get(column));
			default -> {
				ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
				sword.setDamageValue(column * 10);
				yield sword;
			}
		};
	}

	private static int itemCount(Inventory inventory) {
		int count = 0;

		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			count += inventory.getItem(slot).getCount();
		}

		return count;
	}

	/** 인벤토리 36칸(핫바 0~8, 인벤토리 9~35)의 복사본. 나중에 칸마다 그대로인지 sameStacks 로 본다. */
	private static List<ItemStack> inventoryStacks(Inventory inventory) {
		List<ItemStack> stacks = new ArrayList<>();

		for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
			stacks.add(inventory.getItem(slot).copy());
		}

		return stacks;
	}

	/** 인벤토리 36칸이 inventoryStacks 로 남긴 복사본과 칸마다 같은지 (개수·구성 요소까지). */
	private static boolean sameStacks(Inventory inventory, List<ItemStack> stacks) {
		for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
			if (!ItemStack.matches(inventory.getItem(slot), stacks.get(slot))) {
				return false;
			}
		}

		return true;
	}

	/** 서버에서 플레이어 둘레 16칸 안의 바닥에 있는 물건 엔티티의 UUID. 전후를 비교해서 새로 떨어진 물건을 찾는다 (오래된 물건이 사라져도 걸리지 않는다). */
	private static List<UUID> droppedItems(TestServerContext server) {
		return server.computeOnServer(minecraftServer -> {
			Entity player = minecraftServer.getPlayerList().getPlayers().get(0);
			return player.level().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(16.0)).stream().map(Entity::getUUID).toList();
		});
	}

	/**
	 * 줄들을 차례로 핫바와 바꾸는 클릭 (ClickRecorder 의 "메뉴:칸:버튼:종류"). 플레이어 인벤토리 메뉴(0)에서 줄 k 의 칸 9 + 9k + 열 을
	 * 같은 열의 핫바 칸(버튼 = 열)과 SWAP 한다.
	 */
	private static List<String> swapClicks(int... rows) {
		List<String> clicks = new ArrayList<>();

		for (int row : rows) {
			for (int column = 0; column < 9; column++) {
				clicks.add("0:" + (9 + 9 * row + column) + ":" + column + ":SWAP");
			}
		}

		return clicks;
	}

	/**
	 * 키를 누르고 휠을 amount 만큼 돌린 뒤 그 틱이 끝나기 전에 떼서 줄을 바꾼다. 프리룩(같은 키)이 걸리지 않으므로 1인칭 그대로 찍힌다.
	 * 그 틱이 끝나면 줄이 row 여야 한다.
	 */
	private static void flickHotbarRow(ClientGameTestContext context, TestInput input, double amount, int row) {
		input.holdKey(CafeteriaClient.hotbarCycleKey);
		input.scroll(amount);
		input.releaseKey(CafeteriaClient.hotbarCycleKey);
		context.waitTick();
		int[] rows = cycleRows(context);
		check(rows[0] == row && rows[1] == row, "키를 누르고 휠을 돌린 뒤 떼었는데 그 틱에 줄이 " + row + " 로 바뀌지 않았습니다 (지금 줄, 가고 싶은 줄): " + Arrays.toString(rows));
	}

	/** 핫바 둘레의 픽셀을 재는 동안 Cafeteria HUD 요소를 끈다. 켜져 있던 요소를 돌려주므로 다 재고 다시 켠다. */
	private static List<HudElement> hideHudElements(ClientGameTestContext context) {
		List<HudElement> shown = context.computeOnClient(minecraft -> Modules.HUD.stream().filter(HudElement::isEnabled).toList());
		context.runOnClient(minecraft -> shown.forEach(element -> element.setEnabled(false)));
		return shown;
	}

	/** GUI 좌표의 화면 크기 {너비, 높이}. */
	private static int[] guiSize(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> new int[] {minecraft.getWindow().getGuiScaledWidth(), minecraft.getWindow().getGuiScaledHeight()});
	}

	/** 핫바 column 번 칸의 물건 영역 {x, y, 너비, 높이} (GUI 좌표, Hud#extractItemHotbar 와 같은 계산). */
	private static int[] slotBox(int[] screen, int column) {
		return new int[] {screen[0] / 2 - 88 + 20 * column, screen[1] - 19, 16, 16};
	}

	/** 줄 표시의 자리 {x, y, 너비, 높이}: 주 손 쪽 핫바 바깥, 오른쪽은 핫바에서 2px·왼쪽은 1px 띄운 3px 폭, 높이 15 (3×3 칸 넷, 1px 간격), 핫바 높이의 가운데. */
	private static int[] indicatorBox(int[] screen, HumanoidArm mainArm) {
		return new int[] {mainArm == HumanoidArm.RIGHT ? screen[0] / 2 + 93 : screen[0] / 2 - 95, screen[1] - 19, 3, 15};
	}

	/** 핫바 둘레: 양옆의 보조손 칸·공격 표시기 자리와 핫바 위 14px (경험치 막대, 체력·배고픔의 아랫부분)까지. */
	private static int[] hotbarSurroundings(int[] screen) {
		return new int[] {screen[0] / 2 - 125, screen[1] - 36, 250, 36};
	}

	/**
	 * 마지막으로 줄을 바꾼 순간(+0), 미끄러지는 한가운데(+SLIDE_MILLIS/2), 줄 표시까지 사라진 끝(+1500)을 같은 틱에 찍는다 (screenshotsAt).
	 * extra 는 같은 틱에 이어서 찍을 장면이고, 돌려주는 배열의 3번부터 들어간다.
	 */
	private static BufferedImage[] slideFrames(ClientGameTestContext context, String name, Frame... extra) {
		long switched = context.computeOnClient(minecraft -> Modules.HOTBAR_CYCLE.switchedAtMillis());
		List<Frame> frames = new ArrayList<>(List.of(
			new Frame("hotbar-cycle-" + name + "-begin", switched, null),
			new Frame("hotbar-cycle-" + name + "-middle", switched + HotbarCycleModule.SLIDE_MILLIS / 2, null),
			new Frame("hotbar-cycle-" + name + "-end", switched + 1500, null)));
		frames.addAll(Arrays.asList(extra));
		return Arrays.stream(screenshotsAt(context, frames.toArray(Frame[]::new))).map(CafeteriaClientGameTest::readImage).toArray(BufferedImage[]::new);
	}

	/** 미끄러지는 동안(바꾼 순간, 한가운데) 핫바 둘레에서 items 상자(아홉 칸의 물건 영역과 줄 표시 자리) 밖의 픽셀이 끝난 모습과 같다. */
	private static void checkSlideStaysInSlots(ClientGameTestContext context, BufferedImage[] frames, int[] around, int[][] items, String move) {
		int begin = differentPixels(context, frames[0], frames[2], around, items);
		int middle = differentPixels(context, frames[1], frames[2], around, items);
		check(begin == 0 && middle == 0, move + " 애니메이션이 핫바 칸의 물건 영역 밖에 그려졌습니다 (끝난 모습과 다른 픽셀: 바꾼 순간 " + begin + "개, 한가운데 " + middle + "개)");
	}

	/** 반 칸 미끄러진 frame 의 칸 slot 에서 위 절반(emptyTop 이면) 또는 아래 절반은 그 칸이 비어 있는 순간 empty 와 같고, 나머지 절반에는 물건이 보인다. */
	private static void checkHalfSlot(ClientGameTestContext context, BufferedImage frame, BufferedImage empty, int[] slot, boolean emptyTop, String when) {
		int[] top = {slot[0], slot[1], 16, 8};
		int[] bottom = {slot[0], slot[1] + 8, 16, 8};
		int emptyHalf = differentPixels(context, frame, empty, emptyTop ? top : bottom);
		int itemHalf = differentPixels(context, frame, empty, emptyTop ? bottom : top);
		check(emptyHalf == 0 && itemHalf > 0, when + ": " + (emptyTop ? "위" : "아래") + " 절반은 빈 칸 그대로이고 나머지 절반에 물건이 보여야 합니다 (빈 칸과 다른 픽셀: "
			+ emptyHalf + "개 / " + itemHalf + "개)");
	}

	/** 줄 표시의 네 칸(위에서부터 줄 0~3) 가운데 줄 row 칸의 한가운데는 흰색이고, 다른 세 칸은 그보다 어둡다. */
	private static void checkIndicatorCells(ClientGameTestContext context, BufferedImage image, int[] box, int row, String when) {
		for (int cell = 0; cell < 4; cell++) {
			int[] color = colorAt(context, image, box[0] + 1.5, box[1] + 4 * cell + 1.5);

			if (cell == row) {
				check(color[0] >= 250 && color[1] >= 250 && color[2] >= 250, when + " 줄 표시의 지금 줄(" + row + ") 칸이 흰색이 아닙니다: " + Arrays.toString(color));
			} else {
				check(0.299 * color[0] + 0.587 * color[1] + 0.114 * color[2] < 200, when + " 줄 표시의 " + cell + "번 줄 칸이 지금 줄 칸만큼 밝습니다: " + Arrays.toString(color));
			}
		}
	}

	/**
	 * 주 손이 arm 일 때 줄 표시의 자리. 같은 틱에 줄 표시가 보이는 순간(+500)과 사라진 순간(+1500)을 찍으면, 핫바 둘레에서 달라진 픽셀이 모두 계산한 자리 안에 있고
	 * 그 자리는 바닐라의 보조손 칸·공격 표시기(핫바 방식) 자리와 겹치지 않으며, 지금 줄 칸이 흰색이다.
	 * 공격 표시기는 공격 쿨다운 중에만 보이므로 찍기 직전에 쿨다운을 건다 (같은 틱이라 두 장 모두 같은 모습).
	 */
	private static void checkIndicatorPlacement(ClientGameTestContext context, int[] screen, long switched, HumanoidArm arm) {
		String hand = arm == HumanoidArm.RIGHT ? "오른손잡이" : "왼손잡이";
		// 주 손 설정은 값을 바꿔도 서버에 알리지 않는다 (26.3 도 1.21.4 와 같다. 바닐라는 설정 화면을 닫을 때 Options#save 가 알린다).
		// 그래서 직접 알리고, 서버가 돌려준 플레이어 정보(getMainArm, 바닐라 핫바도 이것을 본다)가 바뀔 때까지 기다린다.
		context.runOnClient(minecraft -> {
			minecraft.options.mainHand().set(arm);
			minecraft.options.broadcastOptions();
		});
		context.waitFor(minecraft -> minecraft.player.getMainArm() == arm);
		context.runOnClient(minecraft -> minecraft.player.resetAttackStrengthTicker());
		String name = "hotbar-cycle-indicator-" + arm.name().toLowerCase(Locale.ROOT);
		Path[] shots = screenshotsAt(context, new Frame(name, switched + 500, null), new Frame(name + "-gone", switched + 1500, null));
		BufferedImage visible = readImage(shots[0]);
		BufferedImage gone = readImage(shots[1]);
		int center = screen[0] / 2;
		int[] box = indicatorBox(screen, arm);
		// 바닐라(Hud#extractItemHotbar)의 자리: 보조손 칸은 주 손의 반대쪽, 공격 표시기(핫바 방식)는 주 손 쪽이다.
		int[] offhand = arm == HumanoidArm.RIGHT ? new int[] {center - 91 - 29, screen[1] - 23, 29, 24} : new int[] {center + 91, screen[1] - 23, 29, 24};
		int[] attack = arm == HumanoidArm.RIGHT ? new int[] {center + 91 + 6, screen[1] - 20, 18, 18} : new int[] {center - 91 - 22, screen[1] - 20, 18, 18};
		check(!overlaps(box, offhand) && !overlaps(box, attack),
			hand + " 줄 표시 자리 " + Arrays.toString(box) + " 가 보조손 칸 " + Arrays.toString(offhand) + " 이나 공격 표시기 " + Arrays.toString(attack) + " 와 겹칩니다");
		int outside = differentPixels(context, visible, gone, hotbarSurroundings(screen), box);
		int inside = differentPixels(context, visible, gone, box);
		check(outside == 0 && inside > 0, hand + " 줄 표시가 계산한 자리 밖에 그려졌거나 (" + outside + "픽셀) 그 자리에 없습니다 (" + inside + "픽셀)");
		checkIndicatorCells(context, visible, box, cycleRows(context)[0], hand);
	}

	/** screenshotsAt 이 찍는 한 장면: 파일 이름, 멈춘 시계의 시각(Util.getMillis() 가 돌려줄 값), 그리기 직전에 클라이언트 스레드에서 할 일(없으면 null). */
	private record Frame(String name, long millis, Runnable before) {
	}

	/** Util.getMillis() 가 millis 를 돌려주게 시계를 멈추고 스크린샷을 한 장 찍는다 (screenshotsAt). */
	private static Path screenshotAt(ClientGameTestContext context, String name, long millis) {
		return screenshotsAt(context, new Frame(name, millis, null))[0];
	}

	/**
	 * 장면들을 같은 틱에 차례로 그려서 찍는다. 장면마다 before 를 하고, Util.getMillis() 가 그 장면의 millis 를 돌려주게 시계를 멈추고 한 프레임을 그린다.
	 * 시각으로 움직이는 그림(핫바 빠른 변경의 애니메이션과 줄 표시)의 정해진 순간을 찍을 때 쓴다. 같은 틱에 찍은 장면끼리는 시각과 before 만 다르다.
	 * 1.21.4 는 context.takeScreenshot 이 그 자리에서 픽셀을 읽어서, 시계를 멈추고 찍기만 하면 그 사이에 틱이 지나지 않았다.
	 * 26.3 의 takeScreenshot 은 프레임을 그린 뒤 픽셀이 올 때까지 틱을 돌린다. 그래서 시계를 멈춘 채 찍으면 게임이 시간이 가지 않는 것으로 보고 틱을 돌리지 않아
	 * 끝나지 않고, 한 장마다 틱이 지나서 1인칭 손이나 공격 표시기처럼 틱으로 움직이는 것이 장면마다 달라진다.
	 * 여기서는 takeScreenshot 과 같은 방법(GameRenderer 로 프레임을 그리고 Screenshot.takeScreenshot 으로 받는다)으로 모든 장면을 한 번에 그리고,
	 * 시계를 되돌린 다음 픽셀이 다 올 때까지 틱을 보낸다. 파일은 takeScreenshot 과 같은 screenshots 폴더에 번호 없이 이름 그대로 남긴다.
	 */
	private static Path[] screenshotsAt(ClientGameTestContext context, Frame... frames) {
		List<CompletableFuture<Path>> shots = context.computeOnClient(minecraft -> {
			TimeSource.NanoTimeSource clock = utilClock();
			List<CompletableFuture<Path>> futures = new ArrayList<>();

			try {
				for (Frame frame : frames) {
					if (frame.before() != null) {
						frame.before().run();
					}

					Util.setTimeSource(() -> frame.millis() * 1_000_000L);
					minecraft.gameRenderer.update(DeltaTracker.ONE);
					minecraft.gameRenderer.extract(DeltaTracker.ONE, true);
					minecraft.gameRenderer.render();
					RenderSystem.getDevice().createCommandEncoder().submit();
					Path file = FabricLoader.getInstance().getGameDir().resolve("screenshots").resolve(frame.name() + ".png");
					CompletableFuture<Path> future = new CompletableFuture<>();
					Screenshot.takeScreenshot(minecraft.gameRenderer.mainRenderTarget(), image -> {
						try (image) {
							Files.createDirectories(file.getParent());
							image.writeToFile(file);
							future.complete(file);
						} catch (Throwable e) {
							future.completeExceptionally(e);
						}
					});
					futures.add(future);
				}
			} finally {
				Util.setTimeSource(clock);
			}

			return futures;
		});

		// 픽셀은 보통 한두 프레임 뒤에 온다. 렌더러가 바뀌어 끝내 오지 않을 때 CI 단계의 시간 제한(약 20분)까지 멈춰 원인을 가리지 않게,
		// Fabric 의 waitFor 와 같은 한도(DEFAULT_TIMEOUT 틱)까지만 기다린다. 게임 테스트는 한 프레임에 틱을 한 번까지만 돌리므로 한 틱은 적어도 한 프레임이다.
		for (int waited = 0; !shots.stream().allMatch(CompletableFuture::isDone); waited++) {
			if (waited >= ClientGameTestContext.DEFAULT_TIMEOUT) {
				List<String> missing = new ArrayList<>();

				for (int i = 0; i < frames.length; i++) {
					if (!shots.get(i).isDone()) {
						missing.add(frames[i].name());
					}
				}

				throw new AssertionError("screenshotsAt: " + waited + "틱을 기다려도 스크린샷 픽셀이 오지 않았습니다 (못 받은 장면 " + missing + ")");
			}

			context.waitTick();
		}

		return shots.stream().map(CompletableFuture::join).toArray(Path[]::new);
	}

	/**
	 * Util 이 지금 쓰는 시계 (멈췄던 시계를 되돌릴 때 쓴다). Util.timeSource() 는 늘 지금 시계를 거쳐 읽는 시계를 돌려주므로 되돌리는 데 쓸 수 없어서
	 * (그것으로 되돌리면 자기 자신을 읽는다) 비공개 필드를 읽는다. 26.3 은 난독화되지 않아 이름으로 찾는다.
	 */
	private static TimeSource.NanoTimeSource utilClock() {
		try {
			Field field = Util.class.getDeclaredField("timeSource");
			field.setAccessible(true);
			return (TimeSource.NanoTimeSource) field.get(null);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("Util 의 시계를 읽을 수 없습니다", e);
		}
	}

	/**
	 * 게임이 보는 창 활성 값(Minecraft#isWindowActive)을 바꾼다. 26.3 에는 1.21.4 의 Minecraft#setWindowActive 가 없고 창(Window)의 포커스 값을 그대로 쓰며,
	 * 게임 테스트(Fabric)는 실제 포커스 이벤트를 막아 둔다. 그래서 그 값(Window 의 비공개 필드 focused)을 바꾼다. 26.3 은 난독화되지 않아 이름으로 찾는다.
	 */
	private static void setWindowFocused(Minecraft minecraft, boolean focused) {
		try {
			Field field = com.mojang.blaze3d.platform.Window.class.getDeclaredField("focused");
			field.setAccessible(true);
			field.setBoolean(minecraft.getWindow(), focused);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("창 활성 값을 바꿀 수 없습니다", e);
		}
	}

	/** 그 자리에서 색이 눈에 띄게(8 넘게) 달라진 픽셀 수. */
	private static int changedPixels(ClientGameTestContext context, BufferedImage first, BufferedImage second, int[] area) {
		int scale = context.computeOnClient(minecraft -> (int) minecraft.getWindow().getGuiScale());
		int count = 0;

		for (int y = area[1] * scale; y < (area[1] + area[3]) * scale; y++) {
			for (int x = area[0] * scale; x < (area[0] + area[2]) * scale; x++) {
				count += near(first.getRGB(x, y), second.getRGB(x, y), 8) ? 0 : 1;
			}
		}

		return count;
	}

	/** 두 스크린샷에서 GUI 좌표 상자 area 안의 픽셀 가운데 색이 다른 것의 수. skip 상자 안의 픽셀은 세지 않는다. 상자는 {x, y, 너비, 높이}. */
	private static int differentPixels(ClientGameTestContext context, BufferedImage first, BufferedImage second, int[] area, int[]... skip) {
		int scale = context.computeOnClient(minecraft -> (int) minecraft.getWindow().getGuiScale());
		int count = 0;

		for (int y = Math.max(0, area[1] * scale); y < Math.min(first.getHeight(), (area[1] + area[3]) * scale); y++) {
			for (int x = Math.max(0, area[0] * scale); x < Math.min(first.getWidth(), (area[0] + area[2]) * scale); x++) {
				if (((first.getRGB(x, y) ^ second.getRGB(x, y)) & 0x00FFFFFF) != 0 && !insideAny(x / scale, y / scale, skip)) {
					count++;
				}
			}
		}

		return count;
	}

	private static boolean insideAny(int x, int y, int[]... boxes) {
		for (int[] box : boxes) {
			if (x >= box[0] && x < box[0] + box[2] && y >= box[1] && y < box[1] + box[3]) {
				return true;
			}
		}

		return false;
	}

	private static boolean overlaps(int[] first, int[] second) {
		return first[0] < second[0] + second[2] && second[0] < first[0] + first[2] && first[1] < second[1] + second[3] && second[1] < first[1] + first[3];
	}

	/**
	 * 클라이언트가 서버로 보내는 인벤토리 클릭(ServerboundContainerClickPacket)을 "메뉴:칸:버튼:종류" 로 받아 적는다.
	 * 접속의 Netty 파이프라인 맨 끝에 끼워서 보내는 패킷을 다른 처리보다 먼저 본다. 접속(Connection)의 채널 필드는 형식으로 찾는다.
	 * 패킷은 네트워크 스레드에서 지나가므로 목록은 잠가서 쓴다. 다 쓰면 close 로 뺀다.
	 */
	private static final class ClickRecorder extends ChannelOutboundHandlerAdapter implements AutoCloseable {
		private final List<String> clicks = new ArrayList<>();
		private final Channel channel;

		ClickRecorder(ClientGameTestContext context) {
			channel = context.computeOnClient(minecraft -> (Channel) fieldOfType(minecraft.getConnection().getConnection(), Channel.class));
			channel.pipeline().addLast("cafeteria_gametest_clicks", this);
		}

		@Override
		public void write(ChannelHandlerContext handler, Object message, ChannelPromise promise) throws Exception {
			if (message instanceof ServerboundContainerClickPacket click) {
				synchronized (clicks) {
					clicks.add(click.containerId() + ":" + click.slotNum() + ":" + click.buttonNum() + ":" + click.containerInput());
				}
			}

			super.write(handler, message, promise);
		}

		/** 지금까지 받아 적은 클릭을 돌려주고 비운다. */
		List<String> take() {
			synchronized (clicks) {
				List<String> taken = List.copyOf(clicks);
				clicks.clear();
				return taken;
			}
		}

		@Override
		public void close() {
			channel.pipeline().remove(this);
		}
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
		context.runOnClient(minecraft -> minecraft.player.getInventory().setSelectedSlot(0));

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
		context.runOnClient(minecraft -> minecraft.player.getInventory().setSelectedSlot(2));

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
			check(context.computeOnClient(minecraft -> minecraft.gui.screen() instanceof InventoryScreen), "인벤토리 키를 눌렀는데 그 틱에 인벤토리가 열리지 않았습니다");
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
		context.runOnClient(minecraft -> minecraft.player.getInventory().setSelectedSlot(2));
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
			minecraft.options.keySaveHotbarActivator.setKey(KeyMappingHelper.getBoundKeyOf(CafeteriaClient.elytraSwapKey));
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
		context.runOnClient(minecraft -> minecraft.gui.hud.setOverlayMessage(Component.empty(), false));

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
		context.runOnClient(minecraft -> minecraft.player.getInventory().setSelectedSlot(2));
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
		ElytraSwapStart start = context.computeOnClient(minecraft -> new ElytraSwapStart(minecraft.gameMode.getPlayerMode(), minecraft.player.getInventory().getSelectedSlot()));

		if (start.mode() != GameType.SURVIVAL) {
			server.runCommand("gamemode survival @a");
		}

		// 클라이언트는 크리에이티브인지(귀속 저주를 무시하는지)를 플레이어 목록의 게임 모드로 본다. 게임 모드 알림과 따로 오므로 둘 다 기다린다.
		context.waitFor(minecraft -> minecraft.gameMode.getPlayerMode() == GameType.SURVIVAL && !minecraft.player.isCreative());
		int free = freeKey(context);
		context.runOnClient(minecraft -> {
			CafeteriaClient.elytraSwapKey.setKey(InputConstants.Type.KEYBOARD.getOrCreate(free));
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
			minecraft.player.getInventory().setSelectedSlot(start.selected());
			minecraft.gui.hud.setOverlayMessage(Component.empty(), false);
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
		context.runOnClient(minecraft -> minecraft.gui.hud.setOverlayMessage(Component.empty(), false));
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
	 * 핫바 위 알림이 겉날개 스왑의 안내이면 그 번역 키, 아니면 null. 알림 글자는 Hud 의 비공개 필드라서 (26.3 은 1.21.4 의 Gui 에서 Hud 로 옮겨 갔다),
	 * Component 형식의 필드(알림, 제목, 부제목) 가운데 안내와 같은 것이 있는지 본다.
	 */
	private static String elytraSwapNotice(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> {
			for (String key : List.of("cafeteria.message.elytra_swap.no_elytra", "cafeteria.message.elytra_swap.no_chestplate", "cafeteria.message.elytra_swap.binding")) {
				for (Field field : Hud.class.getDeclaredFields()) {
					if (field.getType() == Component.class && !java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
						try {
							field.setAccessible(true);

							if (Component.translatable(key).equals(field.get(minecraft.gui.hud))) {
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

	/**
	 * 인벤토리에서 물건이 있는 칸(Inventory 기준: 핫바 0~8, 인벤토리 9~35, 갑옷 36~39, 보조손 40) → 물건을 알아보는 글자(itemLabel).
	 * 26.3 은 41·42(몸 갑옷, 안장) 칸도 있지만 플레이어는 늘 비어 있어서 결과가 같다.
	 */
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

	/** 시계: 기본은 꺼져 있고, 형식 글자대로 보이며, 틀린 형식은 "형식 오류"로 알려 준다. */
	private static void testClock(ClientGameTestContext context) {
		check(!Modules.CLOCK.isEnabled() && Modules.CLOCK.format.get().equals(ClockHud.DEFAULT_FORMAT), "시계는 기본으로 꺼져 있고 기본 형식이어야 합니다");
		java.time.LocalDateTime time = java.time.LocalDateTime.of(2026, 12, 25, 9, 5, 7);
		String[] texts = context.computeOnClient(minecraft -> {
			Modules.CLOCK.format.set("yyyy/MM/dd HH:mm:ss");
			String plain = Modules.CLOCK.format(time);
			Modules.CLOCK.format.set("M'월' d'일'");
			String quoted = Modules.CLOCK.format(time);
			Modules.CLOCK.format.set("yyyy'");
			String broken = Modules.CLOCK.format(time);
			Modules.CLOCK.format.set("yyyy.MM.dd|HH:mm");
			List<String> twoLines = Modules.CLOCK.lines(time);
			check(twoLines.equals(List.of("2026.12.25", "09:05")), "세로 막대로 줄이 바뀌지 않았습니다: " + twoLines);
			Modules.CLOCK.format.reset();
			Modules.CLOCK.setEnabled(true);
			return new String[] {plain, quoted, broken, net.minecraft.client.resources.language.I18n.get("cafeteria.clock.invalid")};
		});
		check(texts[0].equals("2026/12/25 09:05:07"), "시계 형식대로 나오지 않았습니다: " + texts[0]);
		check(texts[1].equals("12월 25일"), "시계 형식의 글자가 그대로 나오지 않았습니다: " + texts[1]);
		check(texts[2].equals(texts[3]), "틀린 형식인데 오류로 알리지 않았습니다: " + texts[2]);
		context.waitTicks(2);
		context.takeScreenshot("clock-hud");
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.CLOCK));
		check(context.computeOnClient(minecraft -> ((ModuleSettingsScreen) minecraft.gui.screen()).settingWidget(Modules.CLOCK.format.id()) instanceof net.minecraft.client.gui.components.EditBox),
			"시계 형식이 입력칸으로 나오지 않았습니다");
		// 기본 형식 버튼: 누르면 형식이 그것으로 바뀌고 입력칸에도 보인다.
		context.clickScreenButton("cafeteria.action.clock_preset_two_lines");
		check(Modules.CLOCK.format.get().equals("yyyy.MM.dd (E)|HH:mm:ss"), "기본 형식 버튼으로 형식이 바뀌지 않았습니다: " + Modules.CLOCK.format.get());
		String shown = context.computeOnClient(minecraft -> ((net.minecraft.client.gui.components.EditBox) ((ModuleSettingsScreen) minecraft.gui.screen()).settingWidget(Modules.CLOCK.format.id())).getValue());
		check(shown.equals(Modules.CLOCK.format.get()), "기본 형식 버튼을 눌렀는데 입력칸이 그대로입니다: " + shown);
		context.takeScreenshot("settings-clock");
		context.runOnClient(minecraft -> Modules.CLOCK.format.reset());
		context.setScreen(() -> null);
		context.runOnClient(minecraft -> Modules.CLOCK.setEnabled(false));
	}

	/** 히트박스 키: 기본은 정해지지 않았고, 키를 정하면 누를 때마다 히트박스가 켜지고 꺼진다. */
	private static void testHitboxKey(ClientGameTestContext context, TestInput input) {
		check(context.computeOnClient(minecraft -> CafeteriaClient.hitboxKey.isUnbound()), "히트박스 키는 기본으로 정해지지 않아야 합니다");
		boolean before = Modules.HITBOX.isEnabled();
		context.runOnClient(minecraft -> {
			CafeteriaClient.hitboxKey.setKey(InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_H));
			KeyMapping.resetMapping();
		});
		input.pressKey(InputConstants.KEY_H);
		context.waitTicks(2);
		check(Modules.HITBOX.isEnabled() != before, "히트박스 키를 눌렀는데 바뀌지 않았습니다");
		input.pressKey(InputConstants.KEY_H);
		context.waitTicks(2);
		check(Modules.HITBOX.isEnabled() == before, "히트박스 키를 다시 눌렀는데 돌아오지 않았습니다");
		context.runOnClient(minecraft -> {
			CafeteriaClient.hitboxKey.setKey(InputConstants.UNKNOWN);
			KeyMapping.resetMapping();
		});
	}

	/** 토글 달리기 유지: 달리기가 토글이고 켜져 있으면 부활해도 켜진 채로 남는다. 모듈을 끄면 바닐라처럼 풀린다. */
	private static void testKeepSprint(ClientGameTestContext context) {
		check(Modules.KEEP_SPRINT.isEnabled(), "토글 달리기 유지는 기본으로 켜져 있어야 합니다");
		boolean[] kept = context.computeOnClient(minecraft -> {
			minecraft.options.toggleSprint().set(true);
			KeyMapping sprint = minecraft.options.keySprint;
			KeyMapping.resetToggleKeys();
			sprint.setDown(true);
			boolean before = sprint.isDown();
			minecraft.player.respawn();
			boolean after = sprint.isDown();
			Modules.KEEP_SPRINT.setEnabled(false);
			minecraft.player.respawn();
			boolean vanilla = sprint.isDown();
			Modules.KEEP_SPRINT.setEnabled(true);
			KeyMapping.resetToggleKeys();
			minecraft.options.toggleSprint().set(false);
			return new boolean[] {before, after, vanilla};
		});
		check(kept[0], "달리기 토글이 켜지지 않았습니다");
		check(kept[1], "부활했는데 달리기 토글이 풀렸습니다");
		check(!kept[2], "모듈을 껐는데 부활해도 달리기 토글이 남았습니다");
		context.waitTicks(10);
	}

	/**
	 * 포화도 바로 반영: 서버와 같은 규칙으로 소모도를 세고, 4 를 넘으면 포화도를 1 줄인다.
	 * 달리며 1m 0.1, 걷기 0, 물속 1m 0.01. 자연 회복은 체력 1 당 6, 맞으면 0.1, 재생 효과·한 번에 크게 오른 체력은 0.
	 */
	private static void testSaturationEstimate() {
		check(Modules.SATURATION.isEnabled(), "포화도 바로 반영은 기본으로 켜져 있어야 합니다");
		float sprint = io.github.lhj080902.cafeteria.module.SaturationModule.movementExhaustion(false, false, false, false, true, true, 3.0, 0.0, 4.0);
		float walk = io.github.lhj080902.cafeteria.module.SaturationModule.movementExhaustion(false, false, false, false, true, false, 3.0, 0.0, 4.0);
		float swim = io.github.lhj080902.cafeteria.module.SaturationModule.movementExhaustion(true, true, true, false, false, false, 0.0, 3.0, 4.0);
		check(Math.abs(sprint - 0.5F) < 1.0E-4F && walk == 0.0F && Math.abs(swim - 0.05F) < 1.0E-4F, "이동 소모도가 다릅니다: " + sprint + ", " + walk + ", " + swim);
		check(io.github.lhj080902.cafeteria.module.SaturationModule.healthExhaustion(1.0F, 20, false) == 6.0F
			&& io.github.lhj080902.cafeteria.module.SaturationModule.healthExhaustion(-2.0F, 20, false) == 0.1F
			&& io.github.lhj080902.cafeteria.module.SaturationModule.healthExhaustion(1.0F, 20, true) == 0.0F
			&& io.github.lhj080902.cafeteria.module.SaturationModule.healthExhaustion(4.0F, 20, false) == 0.0F
			&& io.github.lhj080902.cafeteria.module.SaturationModule.healthExhaustion(1.0F, 17, false) == 0.0F, "체력 변화 소모도가 다릅니다");
		net.minecraft.world.food.FoodData food = new net.minecraft.world.food.FoodData();
		food.setSaturation(2.0F);
		float left = 8.5F;

		for (int i = 0; i < 4; i++) {
			left = io.github.lhj080902.cafeteria.module.SaturationModule.drain(food, left);
		}

		check(food.getSaturationLevel() == 0.0F && Math.abs(left - 0.5F) < 1.0E-4F && food.getFoodLevel() == 20, "포화도 줄이기가 다릅니다: " + food.getSaturationLevel() + ", " + left);
	}

	/**
	 * 게임 중 서버 목록: Esc 메뉴에 "서버 목록" 버튼이 있고 (자리는 testPauseButtons), 누르면 Esc 메뉴로 돌아오는 서버 목록이 열린다.
	 * 고른 서버로 바꿔 접속하는 믹스인이 붙었는지도 본다 (실제로 접속하면 테스트 월드에서 나가므로 접속은 하지 않는다).
	 */
	private static void testServerList(ClientGameTestContext context) {
		check(Modules.SERVER_LIST.isEnabled(), "게임 중 서버 목록은 기본으로 켜져 있어야 합니다");
		openPauseMenu(context);
		context.clickScreenButton("cafeteria.server_list.button");
		context.waitForScreen(net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen.class);
		context.takeScreenshot("pause-server-list-open");
		boolean mixed = java.util.Arrays.stream(net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen.class.getDeclaredMethods())
			.anyMatch(method -> method.getName().contains("cafeteria$switchServer"));
		check(mixed, "서버 목록에서 바꿔 접속하는 믹스인이 붙지 않았습니다");
		context.clickScreenButton("gui.back");
		context.waitForScreen(PauseScreen.class);
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
	}

	/**
	 * Esc 메뉴의 [Cafeteria]: 메뉴 키를 몰라도 배치 화면으로 들어가는 길이고, 닫으면 Esc 메뉴로 돌아온다. 전체 스위치를 꺼도 있다.
	 * [서버 목록]과 한 줄로 바닐라 버튼 묶음 바로 아래에 (바닐라의 두 칸에 맞춰) 있어서 다른 버튼이나 왼쪽 위의 HUD 를 덮지 않는다.
	 */
	private static void testPauseButtons(ClientGameTestContext context, TestInput input) {
		String servers = "cafeteria.server_list.button";
		String cafeteria = "cafeteria.pause.button";
		HudElement[] corner = {Modules.FPS, Modules.CPS, Modules.PING};
		context.runOnClient(minecraft -> {
			for (HudElement element : corner) {
				element.resetPosition();
				element.scale.reset();
			}
		});

		for (int[] size : new int[][] {{427, 240}, {320, 240}, {480, 270}, {640, 360}, {320, 180}}) {
			withGuiSize(context, input, size[0], size[1], () -> {
				openPauseMenu(context);
				context.takeScreenshot("pause-buttons-" + size[0] + "x" + size[1]);
				int[] left = buttonBox(context, servers);
				int[] right = buttonBox(context, cafeteria);
				int quit = buttonBox(context, "menu.returnToMenu")[1];
				// 아주 낮은 창(320x180)에는 묶음 아래에 자리가 없어서 제목 위로 간다.
				int y = size[1] >= 240 ? quit + 24 : 6;
				String where = "GUI " + size[0] + "x" + size[1] + " 의 Esc 메뉴: 서버 목록 " + Arrays.toString(left) + ", Cafeteria " + Arrays.toString(right) + ", 저장하고 나가기의 위 끝 " + quit;
				check(Arrays.equals(left, new int[] {size[0] / 2 - 102, y, 98, 20}) && Arrays.equals(right, new int[] {size[0] / 2 + 4, y, 98, 20}) && y + 20 <= size[1], where);
				context.computeOnClient(CafeteriaClientGameTest::visibleWidgets).forEach((name, box) -> {
					if (!Arrays.equals(box, left) && !Arrays.equals(box, right)) {
						check(!overlaps(box, left) && !overlaps(box, right), where + " 이(가) 다른 버튼과 겹칩니다: " + name + " " + Arrays.toString(box));
					}
				});

				for (HudElement element : corner) {
					int[] box = elementBox(context, element);
					check(!overlaps(box, left) && !overlaps(box, right), where + " 이(가) 왼쪽 위 HUD 를 덮습니다: " + element.id() + " " + Arrays.toString(box));
				}
			});
		}

		// 누르면 배치 화면이 열리고, [완료]로도 Esc 로도 Esc 메뉴로 돌아온다.
		for (boolean escape : new boolean[] {false, true}) {
			openPauseMenu(context);
			int[] box = buttonBox(context, cafeteria);
			clickAt(context, box[0] + box[2] / 2.0, box[1] + box[3] / 2.0);
			check(onScreen(context, HudEditScreen.class), "Esc 메뉴의 Cafeteria 버튼을 눌렀는데 배치 화면이 열리지 않았습니다");

			if (escape) {
				input.pressKey(InputConstants.KEY_ESCAPE);
			} else {
				context.clickScreenButton("gui.done");
			}

			context.waitTick();
			check(onScreen(context, PauseScreen.class) && hasButton(context, cafeteria), "Esc 메뉴에서 연 배치 화면을 닫았는데 Esc 메뉴로 돌아오지 않았습니다 (" + (escape ? "Esc" : "완료") + ")");
		}

		// 서버 목록이 꺼져 있으면(전체 스위치를 꺼도 그렇다) [Cafeteria] 만 줄을 다 쓴다.
		int width = guiSize(context)[0];

		for (boolean master : new boolean[] {false, true}) {
			context.runOnClient(minecraft -> {
				Modules.SERVER_LIST.setEnabled(!master);
				MasterSwitch.set(minecraft, master);
			});
			openPauseMenu(context);
			boolean listed = hasButton(context, servers);
			int[] alone = buttonBox(context, cafeteria);
			int quit = buttonBox(context, "menu.returnToMenu")[1];
			context.runOnClient(minecraft -> {
				Modules.SERVER_LIST.setEnabled(true);
				MasterSwitch.set(minecraft, true);
			});
			check(!listed && Arrays.equals(alone, new int[] {width / 2 - 102, quit + 24, 204, 20}),
				(master ? "서버 목록을" : "전체 스위치를") + " 껐을 때의 Esc 메뉴가 다릅니다: 서버 목록 " + listed + ", Cafeteria " + Arrays.toString(alone) + ", 저장하고 나가기의 위 끝 " + quit);
		}

		// 버튼 없이 멈추기만 하는 화면(F3+Esc)에는 넣지 않는다.
		context.setScreen(() -> new PauseScreen(false));
		context.waitTicks(2);
		check(!hasButton(context, servers) && !hasButton(context, cafeteria), "F3+Esc 로 멈춘 화면에 버튼이 있습니다");

		// Mod Menu 의 "모드" 버튼(글자 modmenu.title + 모드 수)이 있으면 그것을 반으로 줄인 오른쪽이 서버 목록이고, [Cafeteria] 는 묶음 아래 한 줄이다.
		// 화면 구석에 있는 다른 모드의 버튼은 줄을 밀지 않고, 묶음 바로 아래에 있으면 그 아래로 간다.
		openPauseMenu(context);
		int center = width / 2 - 102;
		int[] mods = {center, 80, 204, 20};
		int[] quit = {center, 128, 204, 20};
		checkPauseRow(context, "Mod Menu", List.of(mods, quit, new int[] {2, 200, 60, 20}), new int[] {center, 80, 100, 20}, new int[] {center + 104, 80, 100, 20}, new int[] {center, 152, 204, 20});
		checkPauseRow(context, "Mod Menu 와 아래의 다른 버튼", List.of(mods, quit, new int[] {center, 152, 204, 20}), new int[] {center, 80, 100, 20}, new int[] {center + 104, 80, 100, 20}, new int[] {center, 176, 204, 20});
		// "모드" 버튼이 그림만 있는 작은 버튼이면 나누지 않는다.
		int[] icon = {center + 208, 80, 20, 20};
		checkPauseRow(context, "작은 Mod Menu 버튼", List.of(icon, quit), icon, new int[] {center, 152, 98, 20}, new int[] {center + 106, 152, 98, 20});
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
	}

	/** Esc 메뉴에서 연 화면들 뒤에서는 싱글플레이 월드가 그 메뉴처럼 멈춰 있고, 게임에서 메뉴 키로 연 화면들 뒤에서는 움직인다. */
	private static void testScreensPauseGame(ClientGameTestContext context) {
		for (boolean paused : new boolean[] {true, false}) {
			if (paused) {
				openPauseMenu(context);
				context.clickScreenButton("cafeteria.pause.button");
			} else {
				context.setScreen(() -> new HudEditScreen(null));
			}

			checkPaused(context, HudEditScreen.class, paused);
			context.clickScreenButton("cafeteria.hud_edit.settings");
			checkPaused(context, CafeteriaScreen.class, paused);
			context.setScreen(() -> new ModuleSettingsScreen(Minecraft.getInstance().gui.screen(), Modules.CHAT_TIME));
			checkPaused(context, ModuleSettingsScreen.class, paused);
			context.setScreen(() -> new ColorPickerScreen(Minecraft.getInstance().gui.screen(), Modules.CHAT_TIME.color));
			checkPaused(context, ColorPickerScreen.class, paused);
			context.setScreen(() -> null);
			context.waitTicks(2);
		}
	}

	private static void checkPaused(ClientGameTestContext context, Class<?> screen, boolean paused) {
		context.waitTicks(2);
		check(onScreen(context, screen) && context.computeOnClient(Minecraft::isPaused) == paused, (paused ? "Esc 메뉴에서" : "게임에서") + " 연 " + screen.getSimpleName() + " 뒤의 월드가 " + (paused ? "멈춰 있지 않습니다" : "멈춰 있습니다")
			+ ": " + context.computeOnClient(minecraft -> String.valueOf(minecraft.gui.screen())));
	}

	/** Esc 메뉴에 이 자리의 버튼들(첫째는 Mod Menu 의 "모드")만 있을 때, "모드" 버튼과 새로 붙는 [서버 목록]·[Cafeteria] 의 자리를 본다. */
	private static void checkPauseRow(ClientGameTestContext context, String what, List<int[]> given, int[]... expected) {
		int[][] boxes = context.computeOnClient(minecraft -> {
			List<AbstractWidget> buttons = new ArrayList<>();

			for (int[] box : given) {
				Component text = buttons.isEmpty() ? Component.translatable("modmenu.title").append(" (42)") : Component.literal("버튼 " + buttons.size());
				buttons.add(net.minecraft.client.gui.components.Button.builder(text, button -> {}).bounds(box[0], box[1], box[2], box[3]).build());
			}

			PauseButtons.add(minecraft, (PauseScreen) minecraft.gui.screen(), buttons);
			List<AbstractWidget> shown = new ArrayList<>(List.of(buttons.get(0)));
			shown.addAll(buttons.subList(given.size(), buttons.size()));
			return shown.stream().map(widget -> new int[] {widget.getX(), widget.getY(), widget.getWidth(), widget.getHeight()}).toArray(int[][]::new);
		});
		check(Arrays.deepEquals(boxes, expected), what + " 이(가) 있을 때의 버튼 자리가 다릅니다: " + Arrays.deepToString(boxes) + " (기대 " + Arrays.deepToString(expected) + ")");
	}

	private static void openPauseMenu(ClientGameTestContext context) {
		context.setScreen(() -> new PauseScreen(true));
		context.waitTicks(2);
	}

	/** 열린 화면에 글자가 그 번역 키인 버튼이 있는지. */
	private static boolean hasButton(ClientGameTestContext context, String translationKey) {
		return context.computeOnClient(minecraft -> {
			String text = Component.translatable(translationKey).getString();
			return minecraft.gui.screen().children().stream().anyMatch(child -> child instanceof AbstractButton button && button.getMessage().getString().equals(text));
		});
	}

	/** 좌표 HUD 는 지금 좌표 글자에 딱 맞는 폭이다 (양옆 여백 3픽셀씩). */
	private static void testCoordinatesWidth(ClientGameTestContext context) {
		int[] widths = context.computeOnClient(minecraft -> {
			String text = "XYZ: " + Mth.floor(minecraft.player.getX()) + " / " + Mth.floor(minecraft.player.getY()) + " / " + Mth.floor(minecraft.player.getZ())
				+ "  " + net.minecraft.client.resources.language.I18n.get("cafeteria.direction." + minecraft.player.getDirection().getName());
			return new int[] {Modules.COORDINATES.width(minecraft), Math.round((minecraft.font.width(text) + 6) * Modules.COORDINATES.scale.asFloat())};
		});
		check(Math.abs(widths[0] - widths[1]) <= 1, "좌표 HUD 폭이 글자에 맞지 않습니다: " + widths[0] + " (기대 " + widths[1] + ")");
		// 핑·CPS 도 자릿수가 적을 때 양옆이 비지 않게 지금 글자에 맞춘다 ("000 ms" 폭으로 고정하지 않는다).
		int[] small = context.computeOnClient(minecraft -> {
			String ping = io.github.lhj080902.cafeteria.hud.PingHud.latency(minecraft) + " ms";
			int left = io.github.lhj080902.cafeteria.hud.ClickTracker.cps(io.github.lhj080902.cafeteria.hud.ClickTracker.LEFT);
			String cps = Modules.CPS.rightClick.get() ? left + " | " + io.github.lhj080902.cafeteria.hud.ClickTracker.cps(io.github.lhj080902.cafeteria.hud.ClickTracker.RIGHT) + " CPS" : left + " CPS";
			return new int[] {
				Modules.PING.width(minecraft), Math.round((minecraft.font.width(ping) + 6) * Modules.PING.scale.asFloat()),
				Modules.CPS.width(minecraft), Math.round((minecraft.font.width(cps) + 6) * Modules.CPS.scale.asFloat())
			};
		});
		check(Math.abs(small[0] - small[1]) <= 1 && Math.abs(small[2] - small[3]) <= 1, "핑·CPS HUD 폭이 글자에 맞지 않습니다: " + java.util.Arrays.toString(small));
	}

	/** 비 입자 줄이기: 0% 면 하나도, 100% 면 전부 만들고, 꺼져 있으면 그대로다. 빗줄기 숨기기는 설정을 켰을 때만. */
	private static void testRain(ClientGameTestContext context) {
		check(Modules.RAIN.isEnabled() && !Modules.RAIN.hidesStreaks(), "비 입자 줄이기는 켜져 있고 빗줄기는 그대로여야 합니다");
		// 빗줄기: 위치로 정하므로 같은 칸은 늘 같은 결과이고, 50% 면 대략 절반만 남는다.
		long kept = java.util.stream.IntStream.range(0, 2000).filter(i -> Modules.RAIN.keepColumn(i % 50, i / 50)).count();
		check(kept > 800 && kept < 1200 && Modules.RAIN.keepColumn(7, 9) == Modules.RAIN.keepColumn(7, 9), "빗줄기 양 50% 가 절반쯤이 아닙니다: " + kept);
		context.runOnClient(minecraft -> Modules.RAIN.amount.set(0.0));
		check(java.util.stream.IntStream.range(0, 200).noneMatch(i -> Modules.RAIN.keepParticle()), "0% 인데 빗방울 입자를 만듭니다");
		context.runOnClient(minecraft -> Modules.RAIN.amount.set(100.0));
		check(java.util.stream.IntStream.range(0, 200).allMatch(i -> Modules.RAIN.keepParticle()), "100% 인데 빗방울 입자를 버립니다");
		context.runOnClient(minecraft -> {
			Modules.RAIN.amount.reset();
			Modules.RAIN.hideStreaks.set(true);
		});
		check(Modules.RAIN.hidesStreaks(), "빗줄기 숨기기를 켰는데 숨기지 않습니다");
		context.runOnClient(minecraft -> {
			Modules.RAIN.hideStreaks.reset();
			Modules.RAIN.setEnabled(false);
		});
		check(Modules.RAIN.keepParticle(), "꺼져 있는데 빗방울 입자를 버립니다");
		context.runOnClient(minecraft -> Modules.RAIN.setEnabled(true));
	}

	/** 세부 설정 화면의 [사용] 버튼으로 모듈을 켜고 끄고, 색 버튼은 사용자 지정 색상 화면을 연다 (16진수 입력, 취소, 완료). */
	private static void testSettingsToggleAndColor(ClientGameTestContext context, TestInput input) {
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.CHAT_TIME));
		context.runOnClient(minecraft -> ((ModuleSettingsScreen) minecraft.gui.screen()).enabledButton().onPress(mouse(0, 0, InputConstants.MOUSE_BUTTON_LEFT)));
		check(!Modules.CHAT_TIME.isEnabled(), "설정 화면의 [사용] 버튼으로 모듈이 꺼지지 않았습니다");
		context.runOnClient(minecraft -> ((ModuleSettingsScreen) minecraft.gui.screen()).enabledButton().onPress(mouse(0, 0, InputConstants.MOUSE_BUTTON_LEFT)));
		check(Modules.CHAT_TIME.isEnabled(), "설정 화면의 [사용] 버튼으로 모듈이 다시 켜지지 않았습니다");
		context.takeScreenshot("settings-enabled-button");

		int before = Modules.CHAT_TIME.color.get();
		context.runOnClient(minecraft -> ((AbstractButton) ((ModuleSettingsScreen) minecraft.gui.screen()).settingWidget(Modules.CHAT_TIME.color.id())).onPress(mouse(0, 0, InputConstants.MOUSE_BUTTON_LEFT)));
		context.waitForScreen(ColorPickerScreen.class);
		check(ColorPickerScreen.parseHex("#123456") == 0xFF123456 && ColorPickerScreen.parseHex("80ABCDEF") == 0x80ABCDEF && ColorPickerScreen.parseHex("#12345") == null,
			"16진수 색 읽기가 다릅니다");
		context.runOnClient(minecraft -> {
			for (var child : minecraft.gui.screen().children()) {
				if (child instanceof net.minecraft.client.gui.components.EditBox box) {
					box.setValue("#3A7BD5");
				}
			}
		});
		check(context.computeOnClient(minecraft -> ((ColorPickerScreen) minecraft.gui.screen()).color()) == 0xFF3A7BD5, "16진수로 입력한 색이 반영되지 않았습니다");
		// 큰 네모의 왼쪽 위는 흰색, 아래쪽은 검정. 색상 막대를 누르면 색상이 바뀐다.
		int[] picked = context.computeOnClient(minecraft -> {
			ColorPickerScreen picker = (ColorPickerScreen) minecraft.gui.screen();
			int[] square = picker.squareBounds();
			picker.mouseClicked(mouse(square[0], square[1], InputConstants.MOUSE_BUTTON_LEFT), false);
			picker.mouseReleased(mouse(square[0], square[1], InputConstants.MOUSE_BUTTON_LEFT));
			int white = picker.color();
			picker.mouseClicked(mouse(square[0] + square[2] - 1, square[1] + square[2] - 1, InputConstants.MOUSE_BUTTON_LEFT), false);
			picker.mouseReleased(mouse(square[0] + square[2] - 1, square[1] + square[2] - 1, InputConstants.MOUSE_BUTTON_LEFT));
			int black = picker.color();
			picker.mouseClicked(mouse(square[0] + square[2] - 1, square[1], InputConstants.MOUSE_BUTTON_LEFT), false);
			picker.mouseReleased(mouse(square[0] + square[2] - 1, square[1], InputConstants.MOUSE_BUTTON_LEFT));
			int[] hueBar = picker.hueBarBounds();
			picker.mouseClicked(mouse(hueBar[0] + 1, hueBar[1] + hueBar[3] / 2, InputConstants.MOUSE_BUTTON_LEFT), false);
			picker.mouseReleased(mouse(hueBar[0] + 1, hueBar[1] + hueBar[3] / 2, InputConstants.MOUSE_BUTTON_LEFT));
			int red = picker.color();
			picker.mouseClicked(mouse(hueBar[0] + hueBar[2] / 3, hueBar[1] + hueBar[3] / 2, InputConstants.MOUSE_BUTTON_LEFT), false);
			picker.mouseReleased(mouse(hueBar[0] + hueBar[2] / 3, hueBar[1] + hueBar[3] / 2, InputConstants.MOUSE_BUTTON_LEFT));
			int green = picker.color();
			return new int[] {white, black, red, green};
		});
		check((picked[0] & 0xFFFFFF) == 0xFFFFFF && (picked[1] & 0xFFFFFF) == 0, "큰 네모의 흰색·검정 끝이 다릅니다: " + Integer.toHexString(picked[0]) + ", " + Integer.toHexString(picked[1]));
		check((picked[2] >> 16 & 0xFF) > 200 && (picked[2] >> 8 & 0xFF) < 40 && (picked[3] >> 8 & 0xFF) > 200 && (picked[3] >> 16 & 0xFF) < 60,
			"색상 막대로 빨강·초록이 고르지지 않습니다: " + Integer.toHexString(picked[2]) + ", " + Integer.toHexString(picked[3]));
		context.takeScreenshot("color-picker");
		context.clickScreenButton("gui.cancel");
		context.waitForScreen(ModuleSettingsScreen.class);
		check(Modules.CHAT_TIME.color.get() == before, "취소했는데 색이 바뀌었습니다");
		context.runOnClient(minecraft -> ((AbstractButton) ((ModuleSettingsScreen) minecraft.gui.screen()).settingWidget(Modules.CHAT_TIME.color.id())).onPress(mouse(0, 0, InputConstants.MOUSE_BUTTON_LEFT)));
		context.waitForScreen(ColorPickerScreen.class);
		context.runOnClient(minecraft -> {
			for (var child : minecraft.gui.screen().children()) {
				if (child instanceof net.minecraft.client.gui.components.EditBox box) {
					box.setValue("#3A7BD5");
				}
			}
		});
		context.clickScreenButton("gui.done");
		context.waitForScreen(ModuleSettingsScreen.class);
		check(Modules.CHAT_TIME.color.get() == 0xFF3A7BD5, "완료했는데 사용자 지정 색이 들어가지 않았습니다: " + Integer.toHexString(Modules.CHAT_TIME.color.get()));
		context.runOnClient(minecraft -> Modules.CHAT_TIME.color.reset());
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
	}

	/** 채팅 시간을 붙인 긴 메시지: 넘어간 줄은 시간 아래가 아니라 본문 첫 글자 아래(시간 폭만큼 띄움)에서 시작한다. */
	private static void testChatIndent(ClientGameTestContext context) {
		List<String> lines = context.computeOnClient(minecraft -> {
			minecraft.gui.hud.getChat().clearMessages(false);
			minecraft.gui.hud.getChat().addClientSystemMessage(Component.literal("긴 채팅 줄바꿈 들여쓰기 확인 ".repeat(12).strip()));
			List<String> result = new ArrayList<>();

			try {
				for (Field field : ChatComponent.class.getDeclaredFields()) {
					if (!List.class.isAssignableFrom(field.getType())) {
						continue;
					}

					field.setAccessible(true);
					List<?> list = (List<?>) field.get(minecraft.gui.hud.getChat());

					if (!list.isEmpty() && list.get(0) instanceof GuiMessage.Line) {
						for (Object item : list) {
							StringBuilder text = new StringBuilder();
							((GuiMessage.Line) item).content().accept((index, style, codePoint) -> {
								text.appendCodePoint(codePoint);
								return true;
							});
							result.add(text.toString());
						}
					}
				}
			} catch (ReflectiveOperationException e) {
				throw new AssertionError(e);
			}

			return result;
		});
		check(lines.size() >= 2, "긴 채팅이 줄바꿈되지 않았습니다: " + lines);
		// 화면에 보이는 줄 목록은 새 줄이 앞에 온다: 마지막 원소가 첫 줄.
		String first = lines.get(lines.size() - 1);
		String second = lines.get(lines.size() - 2);
		check(first.matches("\\[\\d\\d:\\d\\d] .*"), "첫 줄에 시간이 없습니다: " + first);
		check(second.startsWith("    ") && !second.startsWith("["), "넘어간 줄이 들여 쓰이지 않았습니다: '" + second + "'");
		context.takeScreenshot("chat-indent");
		context.runOnClient(minecraft -> minecraft.gui.hud.getChat().clearMessages(false));
	}

	/** 월드에서 나가기 직전에 채팅 한 줄과 보낸 채팅 기록 한 줄을 남긴다. 나간 뒤에 testChatKeptAfterLeaving 이 확인한다. */
	private static void prepareChatKeptAfterLeaving(ClientGameTestContext context) {
		check(Modules.INFINITE_CHAT.isEnabled(), "무한 채팅이 켜져 있어야 합니다");
		context.runOnClient(minecraft -> {
			minecraft.gui.hud.getChat().addClientSystemMessage(Component.literal("나가기 전의 채팅"));
			minecraft.gui.hud.getChat().addRecentChat("나가기 전에 보낸 채팅");
		});
	}

	/** 무한 채팅: 월드(서버)에서 나가도 채팅과 보낸 채팅 기록이 지워지지 않고, 맨 아래에 구분선이 붙는다. */
	private static void testChatKeptAfterLeaving(ClientGameTestContext context) {
		List<String> messages = chatMessages(context);
		check(messages.size() >= 2, "나간 뒤 채팅이 지워졌습니다: " + messages);
		String separator = context.computeOnClient(minecraft -> Component.translatable("cafeteria.chat.disconnected").getString());
		check(messages.get(0).contains(separator), "나간 자리에 구분선이 없습니다: " + messages.get(0));
		check(messages.get(1).endsWith("나가기 전의 채팅"), "나가기 전의 채팅이 남지 않았습니다: " + messages);
		List<String> sent = context.computeOnClient(minecraft -> List.copyOf(minecraft.gui.hud.getChat().getRecentChat()));
		check(!sent.isEmpty() && sent.get(sent.size() - 1).equals("나가기 전에 보낸 채팅"), "보낸 채팅 기록이 지워졌습니다: " + sent);
		context.runOnClient(minecraft -> minecraft.gui.hud.getChat().clearMessages(false));
	}

	/**
	 * HUD 는 채팅보다 앞에 그려져야 한다: 채팅 글자로 꽉 찬 자리에 HUD 를 올려놓고,
	 * HUD 글자색이 그대로 보이는지, 채팅의 흰 글자가 HUD 위로 비치지 않는지 픽셀로 확인한다.
	 */
	private static void testHudAboveChat(ClientGameTestContext context) {
		context.runOnClient(minecraft -> {
			minecraft.gui.hud.getChat().clearMessages(false);

			// 흰색 꽉 찬 글자로 채팅창을 덮는다.
			for (int i = 0; i < 8; i++) {
				minecraft.gui.hud.getChat().addClientSystemMessage(Component.literal("\u2588".repeat(30)));
			}

			int width = minecraft.getWindow().getGuiScaledWidth();
			int height = minecraft.getWindow().getGuiScaledHeight();
			Modules.FPS.textColor.set(0xFF55FF55);
			Modules.FPS.shadow.set(false);
			Modules.FPS.setPosition(minecraft, 60, height - 80, width, height);
		});
		context.waitTicks(3);
		// FPS 상자의 폭은 글자의 자릿수를 따라 바뀌고, 위치는 (화면 − 폭)에 대한 비율이라 폭이 바뀌면 x 도 옮겨 간다.
		// FPS 는 틱에서만 바뀌므로 잴 자리는 스크린샷 바로 앞에서 틱 없이 잰다 (스크린샷도 틱 없이 한 프레임을 그린다. 26.3 은 그린 뒤 픽셀을 받는 동안 틱이 지나가지만
		// 그 프레임은 이미 그렸다). 끝의 값은 그때의 FPS (로그용).
		int[] area = context.computeOnClient(minecraft -> {
			int width = minecraft.getWindow().getGuiScaledWidth();
			int height = minecraft.getWindow().getGuiScaledHeight();
			int scale = (int) minecraft.getWindow().getGuiScale();
			return new int[] {
				Modules.FPS.x(minecraft, width) * scale, Modules.FPS.y(minecraft, height) * scale,
				Modules.FPS.width(minecraft) * scale, Modules.FPS.height(minecraft) * scale, minecraft.getFps()
			};
		});
		BufferedImage image = readImage(context.takeScreenshot("hud-above-chat"));
		int hudText = 0;
		int chatWhite = 0;

		for (int y = area[1]; y < area[1] + area[3]; y++) {
			for (int x = area[0]; x < area[0] + area[2]; x++) {
				int rgb = image.getRGB(x, y);
				int red = rgb >> 16 & 0xFF;
				int green = rgb >> 8 & 0xFF;
				int blue = rgb & 0xFF;

				// HUD 글자색(연두색)에 가까운 픽셀. 글꼴 가장자리는 배경과 섞여서 정확히 같은 색은 아니다.
				if (green > 170 && red < 150 && blue < 150) {
					hudText++;
				} else if (red > 235 && green > 235 && blue > 235) {
					chatWhite++;
				}
			}
		}

		// 채팅 글자가 실제로 그 자리를 덮고 있었는지도 확인한다 (HUD 바로 왼쪽은 흰 글자가 그대로 보여야 한다).
		int besideHud = 0;

		for (int y = area[1]; y < area[1] + area[3]; y++) {
			for (int x = area[0] - 40; x < area[0] - 4; x++) {
				int rgb = image.getRGB(x, y);

				if ((rgb >> 16 & 0xFF) > 235 && (rgb >> 8 & 0xFF) > 235 && (rgb & 0xFF) > 235) {
					besideHud++;
				}
			}
		}

		context.runOnClient(minecraft -> {
			Modules.FPS.textColor.reset();
			Modules.FPS.shadow.reset();
			Modules.FPS.resetPosition();
			minecraft.gui.hud.getChat().clearMessages(false);
		});
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 채팅 위의 HUD — HUD 글자 {}픽셀, HUD 위로 비친 채팅 {}픽셀, HUD 옆 채팅 {}픽셀 (잴 때 {} FPS)", hudText, chatWhite, besideHud, area[4]);
		check(besideHud > 200, "채팅 글자가 HUD 자리 주변을 덮지 않아서 비교할 수 없습니다: " + besideHud);
		check(hudText > 40, "HUD 글자가 채팅에 가려졌습니다: " + hudText + "픽셀");
		check(chatWhite == 0, "채팅 글자가 HUD 위에 그려졌습니다: " + chatWhite + "픽셀");
	}

	/**
	 * 스크린샷 도구: F2 로 찍으면 채팅 안내에 [복사] 버튼이 붙고, 버튼(명령어)을 실행하면 그 그림이 클립보드에 들어간다.
	 * 클립보드는 게임 밖 프로그램(xclip)으로도 읽어서 실제로 다른 프로그램에 붙여 넣을 수 있는 상태인지 확인한다.
	 */
	private static void testScreenshotCopy(ClientGameTestContext context, TestInput input) {
		check(Modules.SCREENSHOT.isEnabled(), "스크린샷 도구는 기본으로 켜져 있어야 합니다");
		String copyLabel = context.computeOnClient(minecraft -> Component.translatable("cafeteria.screenshot.copy").getString());
		context.runOnClient(minecraft -> minecraft.gui.hud.getChat().clearMessages(false));

		input.pressKey(InputConstants.KEY_F2);
		context.waitFor(minecraft -> readChat(minecraft).stream().anyMatch(message -> message.contains(copyLabel)), 400);
		String notice = chatMessages(context).get(0);
		java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("\\d{4}-\\d\\d-\\d\\d_\\d\\d\\.\\d\\d\\.\\d\\d(_\\d+)?\\.png").matcher(notice);
		check(matcher.find(), "스크린샷 안내에서 파일 이름을 찾을 수 없습니다: " + notice);
		String fileName = matcher.group();
		Path file = context.computeOnClient(minecraft -> minecraft.gameDirectory.toPath().resolve("screenshots").resolve(fileName));
		check(Files.isRegularFile(file), "스크린샷 파일이 없습니다: " + file);
		check(ScreenshotClipboard.lastCopied() == null, "자동 복사를 켜지 않았는데 이미 복사됐습니다");
		context.setScreen(() -> new ChatScreen("", false));
		context.waitTicks(3);
		context.takeScreenshot("screenshot-copy-button");
		context.setScreen(() -> null);

		// [복사] 버튼이 실행하는 명령어를 그대로 실행한다. 26.3 에서 글자의 명령어 실행(RunCommand)은 sendUnattendedCommand 로 보낸다.
		// 클라이언트 명령어가 받지 않으면 바닐라가 서버에 보내기 전에 확인 창(명령어를 알 수 없음)을 연다.
		boolean handled = context.computeOnClient(minecraft -> {
			minecraft.player.connection.sendUnattendedCommand(ScreenshotModule.COPY_COMMAND + fileName, null);
			return minecraft.gui.screen() == null;
		});
		check(handled, "복사 명령어가 실행되지 않았습니다");
		context.waitFor(minecraft -> file.equals(ScreenshotClipboard.lastCopied()), 400);
		BufferedImage saved = readImage(file);
		BufferedImage copied = clipboardImage();
		check(copied != null && copied.getWidth() == saved.getWidth() && copied.getHeight() == saved.getHeight(),
			"클립보드의 그림이 스크린샷과 다릅니다: " + (copied == null ? "없음" : copied.getWidth() + "x" + copied.getHeight()));
		check(copied.getRGB(copied.getWidth() / 2, copied.getHeight() / 3) == (saved.getRGB(saved.getWidth() / 2, saved.getHeight() / 3) | 0xFF000000),
			"클립보드 그림의 내용이 스크린샷과 다릅니다");
		checkClipboardFromOutside(saved);

		// 스크린샷 폴더 밖의 파일이나 없는 파일은 복사하지 않는다.
		context.runOnClient(minecraft -> {
			minecraft.gui.hud.getChat().clearMessages(false);
			minecraft.player.connection.sendUnattendedCommand(ScreenshotModule.COPY_COMMAND + "../options.txt", null);
			minecraft.player.connection.sendUnattendedCommand(ScreenshotModule.COPY_COMMAND + "없는파일.png", null);
		});
		context.waitTicks(5);
		check(chatMessages(context).size() == 2 && file.equals(ScreenshotClipboard.lastCopied()), "잘못된 파일 이름을 거르지 못했습니다: " + chatMessages(context));

		// "찍으면 자동 복사"를 켜면 누르지 않아도 새 스크린샷이 클립보드에 들어간다.
		context.runOnClient(minecraft -> Modules.SCREENSHOT.autoCopy.set(true));
		// 파일 이름이 초 단위라서, 같은 이름이 되지 않게 1초 넘게 기다렸다가 찍는다.
		context.waitTicks(30);
		input.pressKey(InputConstants.KEY_F2);
		context.waitFor(minecraft -> ScreenshotClipboard.lastCopied() != null && !file.equals(ScreenshotClipboard.lastCopied()), 400);
		context.runOnClient(minecraft -> {
			Modules.SCREENSHOT.autoCopy.reset();
			minecraft.gui.hud.getChat().clearMessages(false);
		});

		// 모듈을 끄면 바닐라 안내 그대로다.
		context.runOnClient(minecraft -> Modules.SCREENSHOT.setEnabled(false));
		context.waitTicks(30);
		input.pressKey(InputConstants.KEY_F2);
		context.waitFor(minecraft -> !readChat(minecraft).isEmpty(), 400);
		check(!chatMessages(context).get(0).contains(copyLabel), "모듈을 껐는데 [복사] 버튼이 붙었습니다");
		context.runOnClient(minecraft -> {
			Modules.SCREENSHOT.setEnabled(true);
			minecraft.gui.hud.getChat().clearMessages(false);
		});
	}

	/** 지금 클립보드에 있는 그림. 그림이 아니면 null. */
	private static BufferedImage clipboardImage() {
		try {
			java.awt.datatransfer.Clipboard clipboard = java.awt.Toolkit.getDefaultToolkit().getSystemClipboard();

			if (!clipboard.isDataFlavorAvailable(java.awt.datatransfer.DataFlavor.imageFlavor)) {
				return null;
			}

			java.awt.Image image = (java.awt.Image) clipboard.getData(java.awt.datatransfer.DataFlavor.imageFlavor);
			BufferedImage result = new BufferedImage(image.getWidth(null), image.getHeight(null), BufferedImage.TYPE_INT_ARGB);
			java.awt.Graphics2D graphics = result.createGraphics();
			graphics.drawImage(image, 0, 0, null);
			graphics.dispose();
			return result;
		} catch (Exception e) {
			throw new AssertionError("클립보드를 읽을 수 없습니다", e);
		}
	}

	/** 다른 프로그램(xclip)이 클립보드에서 그림을 꺼낼 수 있는지 확인한다. xclip 이 없는 환경(Windows 등)에서는 건너뛴다. */
	private static void checkClipboardFromOutside(BufferedImage expected) {
		Path output;

		try {
			output = Files.createTempFile("cafeteria-clipboard", ".png");
			Process process = new ProcessBuilder("xclip", "-selection", "clipboard", "-t", "image/png", "-o")
				.redirectOutput(output.toFile()).redirectError(ProcessBuilder.Redirect.DISCARD).start();

			if (!process.waitFor(20, java.util.concurrent.TimeUnit.SECONDS) || process.exitValue() != 0) {
				process.destroyForcibly();
				throw new AssertionError("다른 프로그램이 클립보드에서 그림을 꺼내지 못했습니다");
			}
		} catch (java.io.IOException e) {
			CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: xclip 이 없어 게임 밖에서의 클립보드 확인은 건너뜁니다");
			return;
		} catch (InterruptedException e) {
			throw new AssertionError(e);
		}

		BufferedImage pasted = readImage(output);
		check(pasted != null && pasted.getWidth() == expected.getWidth() && pasted.getHeight() == expected.getHeight(),
			"다른 프로그램이 꺼낸 그림의 크기가 다릅니다");
		check((pasted.getRGB(pasted.getWidth() / 2, pasted.getHeight() / 3) | 0xFF000000) == (expected.getRGB(expected.getWidth() / 2, expected.getHeight() / 3) | 0xFF000000),
			"다른 프로그램이 꺼낸 그림의 내용이 다릅니다");
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 게임 밖 프로그램(xclip)에서 클립보드 그림 확인 완료 ({}x{})", pasted.getWidth(), pasted.getHeight());
	}

	/** HUD 편집 화면에서 지금 선택된 요소들. */
	/**
	 * 모든 HUD 요소를 기본 위치로 돌린다. 배치 화면에는 전체 초기화 버튼이 없으므로 코드로 한다.
	 * 설정 화면의 "전체 위치 초기화" 버튼과 확인 창은 testResetAllConfirm 이 확인한다.
	 */
	private static void clickResetAll(ClientGameTestContext context) {
		context.runOnClient(minecraft -> Modules.HUD.forEach(HudElement::resetPosition));
	}

	/** 설정 화면의 "전체 위치 초기화": 확인 창에서 취소하면 그대로, 초기화를 누르면 모든 HUD 가 기본 위치로 간다. */
	private static void testResetAllConfirm(ClientGameTestContext context) {
		int[] home = position(context, Modules.FPS);
		context.runOnClient(minecraft -> Modules.FPS.setPosition(minecraft, 120, 80, minecraft.getWindow().getGuiScaledWidth(), minecraft.getWindow().getGuiScaledHeight()));
		context.setScreen(() -> new CafeteriaScreen(new HudEditScreen(null)));
		context.clickScreenButton("cafeteria.screen.reset_all");
		context.waitForScreen(ConfirmScreen.class);
		context.getInput().setCursorPos(2, 2);
		BufferedImage confirm = readImage(context.takeScreenshot("menu-reset-all-confirm"));

		for (String language : new String[] {"ko_kr", "en_us"}) {
			String message = translations(language).get("cafeteria.screen.reset_all.message").getAsString();
			int messageWidth = context.computeOnClient(minecraft -> minecraft.font.width(message));
			check(messageWidth <= 310, "확인 화면의 글이 바탕보다 넓습니다 (버튼 줄 310): " + language + " " + messageWidth);
		}

		int[] yes = buttonBox(context, "cafeteria.screen.reset_all.confirm");
		// 두 버튼 사이와 버튼 위: 목록 화면과 같은 짙은 바탕이고, 버튼도 같은 모양이다.
		int between = rgbAt(context, confirm, yes[0] + yes[2] + 5, yes[1] + 10);
		int over = rgbAt(context, confirm, yes[0] + 2, yes[1] - 6);
		check((between >> 16 & 0xFF) <= 0x14 + 26 && (between >> 8 & 0xFF) <= 0x14 + 26 && (between & 0xFF) <= 0x14 + 26 && near(between, over, 26), "확인 화면에 짙은 바탕이 없습니다: " + Integer.toHexString(between) + ", " + Integer.toHexString(over));
		check(near(rgbAt(context, confirm, yes[0], yes[1]), 0x2A2A2A, 2), "확인 화면의 버튼이 Cafeteria 모양이 아닙니다: " + Integer.toHexString(rgbAt(context, confirm, yes[0], yes[1])));
		// 옮긴 자리는 취소하기 바로 전에 잰다. FPS 상자의 폭은 글자의 자릿수를 따라 바뀌고 그려지는 x 도 따라 움직이므로 (testHudEditor 2),
		// 취소한 뒤의 자리와 틱을 보내지 않고 비교한다 (checkArrowMove 처럼). 26.3 의 takeScreenshot 은 찍는 동안 틱을 보내서 옮기자마자 재면 그 사이에 FPS 가 바뀔 수 있다.
		int[] moved = position(context, Modules.FPS);
		check(moved[0] != home[0] || moved[1] != home[1], "FPS 를 옮기지 못했습니다");
		context.clickScreenButton("gui.cancel");
		context.waitForScreen(CafeteriaScreen.class);
		check(Arrays.equals(position(context, Modules.FPS), moved), "확인 창에서 취소했는데 위치가 초기화됐습니다");
		context.clickScreenButton("cafeteria.screen.reset_all");
		context.waitForScreen(ConfirmScreen.class);
		context.clickScreenButton("cafeteria.screen.reset_all.confirm");
		context.waitForScreen(CafeteriaScreen.class);
		check(Arrays.equals(position(context, Modules.FPS), home), "확인 창에서 초기화를 눌렀는데 FPS 가 기본 위치가 아닙니다");
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
	}

	private static Set<HudElement> selection(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> Set.copyOf(((HudEditScreen) minecraft.gui.screen()).selection()));
	}

	/** HUD 요소가 기본으로 켜져 있는지. 좌표·콤보·리치·인벤토리만 꺼져 있고 나머지는 켜져 있다. */
	private static boolean defaultHudEnabled(HudElement element) {
		return element != Modules.COORDINATES && element != Modules.COMBO && element != Modules.REACH && element != Modules.INVENTORY && element != Modules.CLOCK;
	}

	/** 배치 화면에서 요소를 고르고 Delete 를 누르면 그 요소가 꺼진다 (채팅창은 꺼지지 않는다). */
	private static void testHudDeleteKey(ClientGameTestContext context, TestInput input) {
		check(Modules.FPS.isEnabled() && Modules.CHAT.isEnabled(), "FPS 와 채팅 요소는 켜져 있어야 합니다");
		context.setScreen(() -> new HudEditScreen(null));
		context.runOnClient(minecraft -> {
			int x = Modules.FPS.x(minecraft, minecraft.gui.screen().width) + 2;
			int y = Modules.FPS.y(minecraft, minecraft.gui.screen().height) + 2;
			minecraft.gui.screen().mouseClicked(mouse(x, y, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseReleased(mouse(x, y, InputConstants.MOUSE_BUTTON_LEFT));
		});
		check(selection(context).contains(Modules.FPS), "FPS 가 선택되지 않았습니다: " + names(selection(context)));
		input.pressKey(InputConstants.KEY_DELETE);
		check(!Modules.FPS.isEnabled(), "Delete 를 눌렀는데 FPS 가 꺼지지 않았습니다");
		check(selection(context).isEmpty(), "끈 요소가 선택에 남아 있습니다");
		context.takeScreenshot("hud-edit-delete");
		context.runOnClient(minecraft -> Modules.FPS.setEnabled(true));
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
	}

	/** 배치 화면을 열고 HUD 는 고른 요소만 켠다. 채팅 검색칸은 끄고, 마우스는 아무것도 없는 왼쪽 위 구석에 둔다. */
	private static void openHudEditor(ClientGameTestContext context, TestInput input, HudElement... shown) {
		context.runOnClient(minecraft -> {
			for (HudElement element : Modules.HUD) {
				element.setEnabled(List.of(shown).contains(element));
			}

			Modules.CHAT_SEARCH.setEnabled(false);
		});
		context.setScreen(() -> new HudEditScreen(null));
		input.setCursorPos(1, 1);
		context.waitTicks(2);
	}

	/** 배치 화면을 닫고 HUD 의 켜짐·자리·크기를 기본으로 돌린다. */
	private static void closeHudEditor(ClientGameTestContext context) {
		context.setScreen(() -> null);
		context.runOnClient(minecraft -> {
			for (HudElement element : Modules.HUD) {
				element.setEnabled(defaultHudEnabled(element));
				element.scale.reset();
				element.resetPosition();
			}

			Modules.CHAT_SEARCH.setEnabled(true);
			Modules.CHAT_SEARCH.resetPosition();
			ConfigManager.save();
		});
	}

	private static void place(ClientGameTestContext context, HudElement element, int x, int y) {
		context.runOnClient(minecraft -> element.setPosition(minecraft, x, y, minecraft.gui.screen().width, minecraft.gui.screen().height));
	}

	private static void pressWithControl(ClientGameTestContext context, TestInput input, int key) {
		input.holdControl();
		pressKeyWithModifiers(context, key);
		input.releaseControl();
	}

	/** 배치 화면의 안내 자리에 지금 보이는 글. */
	private static List<String> hintText(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> ((HudEditScreen) minecraft.gui.screen()).hintLines().stream().map(Component::getString).toList());
	}

	private static String translated(ClientGameTestContext context, String key, Object... args) {
		return context.computeOnClient(minecraft -> Component.translatable(key, args).getString());
	}

	private static void checkBox(ClientGameTestContext context, HudElement element, int[] expected, String what) {
		int[] box = elementBox(context, element);
		check(Arrays.equals(box, expected), what + ": " + Arrays.toString(box) + " (기대 " + Arrays.toString(expected) + ")");
	}

	/** 배치 화면의 손잡이는 그려진 네모(5x5)보다 넓게(9x9) 잡힌다. 요소 위에서는 그려진 네모만 잡혀서 작은 요소나 옆의 요소를 옮길 수 있다. */
	private static void testHudHandleArea(ClientGameTestContext context, TestInput input) {
		HudElement cps = Modules.CPS;
		HudElement ping = Modules.PING;
		openHudEditor(context, input, cps, ping);
		place(context, cps, 100, 120);
		place(context, ping, 300, 150);
		int[] box = elementBox(context, cps);
		int right = box[0] + box[2];
		int bottom = box[1] + box[3];

		// 손잡이의 가운데는 (right, bottom) 픽셀이다: 그려진 네모는 right-2 ~ right+2, 잡히는 네모는 right-4 ~ right+4.
		for (int[] at : new int[][] {{3, 3, 1}, {4, 4, 1}, {5, 5, 0}, {-2, -2, 1}, {-4, -4, 0}}) {
			boolean resizing = context.computeOnClient(minecraft -> {
				minecraft.gui.screen().mouseClicked(mouse(right + at[0] + 0.5, bottom + at[1] + 0.5, InputConstants.MOUSE_BUTTON_LEFT), false);
				boolean grabbed = ((HudEditScreen) minecraft.gui.screen()).isResizing();
				minecraft.gui.screen().mouseReleased(mouse(right + at[0] + 0.5, bottom + at[1] + 0.5, InputConstants.MOUSE_BUTTON_LEFT));
				return grabbed;
			});
			check(resizing == (at[2] == 1), "오른쪽 아래 꼭짓점에서 (" + at[0] + ", " + at[1] + ") 떨어진 곳을 눌렀는데 크기 조절이 " + (resizing ? "시작됐습니다" : "시작되지 않았습니다"));
		}

		// 손잡이 둘레에 다른 요소가 있으면 그 요소가 잡힌다 (그 요소의 손잡이가 아닌 위쪽 테두리 가운데를 잡는다).
		place(context, ping, right - 10, bottom + 3);
		dragAt(context, right + 4.5, bottom + 4.5, 20, 20);
		check(exactly(cps.scale.get(), 1.0) && Arrays.equals(position(context, ping), new int[] {right + 10, bottom + 23}), "손잡이 둘레에 있는 다른 요소를 끌었는데 그 요소가 움직이지 않았습니다: "
			+ Arrays.toString(position(context, ping)) + ", CPS 크기 " + cps.scale.get());
		closeHudEditor(context);
	}

	/**
	 * 배치 화면의 되돌리기: 끌기, 방향키, 휠, 손잡이, R, Delete 가 한 단계씩이고 Ctrl+Z 로 자리·크기·켜짐이 함께 돌아온다.
	 * Ctrl+Y 나 Ctrl+Shift+Z 로 다시 한다. 새로 바꾸면 다시 하기는 비고, 다른 화면으로 가면 모두 비운다.
	 */
	private static void testHudUndo(ClientGameTestContext context, TestInput input) {
		HudElement cps = Modules.CPS;
		openHudEditor(context, input, cps);
		place(context, cps, 100, 120);
		int[] start = elementBox(context, cps);
		double x = start[0] + 10;
		double y = start[1] + 6;

		// 1) 끌기 한 번이 한 단계다. 움직이지 않고 눌렀다 뗀 것은 단계가 아니다.
		dragAt(context, x, y, 40, 30);
		int[] dragged = elementBox(context, cps);
		check(dragged[0] == start[0] + 40 && dragged[1] == start[1] + 30, "CPS 가 끈 만큼 움직이지 않았습니다 (이 검사의 전제): " + Arrays.toString(dragged));
		clickAt(context, x + 40, y + 30);
		pressWithControl(context, input, InputConstants.KEY_Z);
		checkBox(context, cps, start, "끌고 나서 Ctrl+Z 를 눌렀는데 돌아오지 않았습니다");
		pressWithControl(context, input, InputConstants.KEY_Y);
		checkBox(context, cps, dragged, "되돌린 끌기를 Ctrl+Y 로 다시 하지 못했습니다");
		pressWithControl(context, input, InputConstants.KEY_Z);
		input.holdShift();
		pressWithControl(context, input, InputConstants.KEY_Z);
		input.releaseShift();
		checkBox(context, cps, dragged, "되돌린 끌기를 Ctrl+Shift+Z 로 다시 하지 못했습니다");
		pressWithControl(context, input, InputConstants.KEY_Z);

		// 2) 방향키를 이어 누른 것은 한 단계, 쉬었다 누른 것은 다른 단계다. 되돌린 뒤 새로 바꾸면 다시 하기는 비어 있다.
		for (int i = 0; i < 3; i++) {
			input.pressKey(InputConstants.KEY_RIGHT);
		}

		int[] right = {start[0] + 3, start[1], start[2], start[3]};
		pressWithControl(context, input, InputConstants.KEY_Y);
		checkBox(context, cps, right, "되돌린 뒤 방향키로 새로 옮겼는데 Ctrl+Y 가 예전 끌기를 다시 했습니다");
		context.waitTicks(20);
		input.pressKey(InputConstants.KEY_DOWN);
		input.pressKey(InputConstants.KEY_DOWN);
		pressWithControl(context, input, InputConstants.KEY_Z);
		checkBox(context, cps, right, "쉬었다 누른 방향키 두 번이 한 단계로 되돌아오지 않았습니다");
		pressWithControl(context, input, InputConstants.KEY_Z);
		checkBox(context, cps, start, "이어 누른 방향키 세 번이 한 단계로 되돌아오지 않았습니다");
		pressWithControl(context, input, InputConstants.KEY_Z);
		checkBox(context, cps, start, "되돌릴 것이 없는데 Ctrl+Z 가 무언가를 바꿨습니다");

		// 3) 이어 굴린 휠, 손잡이 끌기.
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseScrolled(x, y, 0, 1);
			minecraft.gui.screen().mouseScrolled(x, y, 0, 1);
		});
		check(near(cps.scale.get(), 1.2), "휠로 크기가 바뀌지 않았습니다 (이 검사의 전제): " + cps.scale.get());
		pressWithControl(context, input, InputConstants.KEY_Z);
		checkBox(context, cps, start, "휠로 바꾼 크기가 한 번에 돌아오지 않았습니다");
		dragAt(context, start[0] + start[2], start[1] + start[3], 20, 20);
		check(cps.scale.get() > 1.2, "손잡이로 크기가 바뀌지 않았습니다 (이 검사의 전제): " + cps.scale.get());
		pressWithControl(context, input, InputConstants.KEY_Z);
		checkBox(context, cps, start, "손잡이로 바꾼 크기가 돌아오지 않았습니다");

		// 4) R 과 Delete 는 무엇을 했는지와 되돌리는 법을 3초 동안 보여 준다.
		clickAt(context, x, y);
		input.pressKey(InputConstants.KEY_R);
		check(!Arrays.equals(elementBox(context, cps), start), "R 로 기본 자리에 가지 않았습니다 (이 검사의 전제)");
		check(hintText(context).equals(List.of(translated(context, "cafeteria.hud_edit.position_reset"))), "R 을 누른 뒤의 안내가 다릅니다: " + hintText(context));
		pressWithControl(context, input, InputConstants.KEY_Z);
		checkBox(context, cps, start, "R 을 되돌리지 못했습니다");
		check(!hintText(context).contains(translated(context, "cafeteria.hud_edit.position_reset")), "되돌렸는데 R 의 안내가 남아 있습니다");
		input.pressKey(InputConstants.KEY_DELETE);
		check(!cps.isEnabled(), "되돌린 요소가 선택돼 있지 않아서 Delete 로 꺼지지 않았습니다");
		String removed = context.computeOnClient(minecraft -> Component.translatable("cafeteria.hud_edit.removed", cps.name()).getString());
		check(removed.contains(context.computeOnClient(minecraft -> cps.name().getString())) && hintText(context).equals(List.of(removed)), "Delete 를 누른 뒤의 안내가 다릅니다: " + hintText(context));
		context.takeScreenshot("hud-edit-removed-notice");
		pressWithControl(context, input, InputConstants.KEY_Z);
		check(cps.isEnabled() && selection(context).equals(Set.of(cps)), "Delete 를 되돌렸는데 CPS 가 켜지고 선택되지 않았습니다: 켜짐 " + cps.isEnabled() + ", 선택 " + names(selection(context)));
		checkBox(context, cps, start, "Delete 를 되돌린 자리가 다릅니다");
		pressWithControl(context, input, InputConstants.KEY_Y);
		check(!cps.isEnabled(), "Ctrl+Y 로 다시 껐는데 CPS 가 켜져 있습니다");
		pressWithControl(context, input, InputConstants.KEY_Z);
		input.pressKey(InputConstants.KEY_DELETE);
		context.waitTicks(61);
		check(!hintText(context).equals(List.of(removed)), "Delete 의 안내가 3초 뒤에도 남아 있습니다");
		pressWithControl(context, input, InputConstants.KEY_Z);

		// 5) 끄는 도중에는 듣지 않는다.
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(x, y, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseDragged(mouse(x + 15, y, InputConstants.MOUSE_BUTTON_LEFT), 15, 0);
		});
		pressWithControl(context, input, InputConstants.KEY_Z);
		checkBox(context, cps, new int[] {start[0] + 15, start[1], start[2], start[3]}, "끄는 도중에 Ctrl+Z 가 요소를 움직였습니다");
		context.runOnClient(minecraft -> minecraft.gui.screen().mouseReleased(mouse(x + 15, y, InputConstants.MOUSE_BUTTON_LEFT)));
		pressWithControl(context, input, InputConstants.KEY_Z);
		checkBox(context, cps, start, "놓은 뒤의 Ctrl+Z 로 끌기가 돌아오지 않았습니다");

		// 6) 50단계까지 기억한다.
		for (int i = 0; i < 52; i++) {
			dragAt(context, x + i, y, 1, 0);
		}

		for (int i = 0; i < 52; i++) {
			pressWithControl(context, input, InputConstants.KEY_Z);
		}

		checkBox(context, cps, new int[] {start[0] + 2, start[1], start[2], start[3]}, "52번 끌고 되돌렸을 때 50단계만 돌아와야 합니다");

		// 7) 세부 설정에 다녀오거나 화면을 닫으면 비어 있다 (거기서 바꾼 설정까지 되돌리지 않게).
		place(context, cps, start[0], start[1]);
		dragAt(context, x, y, 40, 30);
		context.runOnClient(minecraft -> minecraft.gui.screen().mouseClicked(mouse(x + 40, y + 30, InputConstants.MOUSE_BUTTON_RIGHT), false));
		context.waitForScreen(ModuleSettingsScreen.class);
		context.clickScreenButton("gui.done");
		context.waitForScreen(HudEditScreen.class);
		pressWithControl(context, input, InputConstants.KEY_Z);
		checkBox(context, cps, dragged, "세부 설정에 다녀온 뒤 Ctrl+Z 가 그전의 끌기를 되돌렸습니다");

		// 8) 자리를 채팅 검색 모듈이 갖고 있는 채팅 검색칸도 되돌아온다.
		context.runOnClient(minecraft -> {
			Modules.CHAT_SEARCH.setEnabled(true);
			Modules.CHAT_SEARCH.resetPosition();
		});
		int[] home = chatSearchPosition(context);
		dragAt(context, home[0] + 60, home[1] + 6, 30, 20);
		check(!Arrays.equals(chatSearchPosition(context), home), "채팅 검색칸이 끌리지 않았습니다 (이 검사의 전제)");
		pressWithControl(context, input, InputConstants.KEY_Z);
		check(Arrays.equals(chatSearchPosition(context), home), "채팅 검색칸을 끈 것이 돌아오지 않았습니다: " + Arrays.toString(chatSearchPosition(context)) + " (기대 " + Arrays.toString(home) + ")");
		closeHudEditor(context);
	}

	/** 열린 화면에서 보이는 위젯의 글자들. */
	private static List<String> shownWidgets(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> minecraft.gui.screen().children().stream()
			.filter(child -> child instanceof AbstractWidget widget && widget.isVisible()).map(child -> ((AbstractWidget) child).getMessage().getString()).toList());
	}

	/** 배치 화면의 [+ 추가]: 꺼진 HUD 의 이름이 나오고, 고르면 켜져서 화면 가운데에 선택된 채 놓인다. 모두 켜져 있으면 버튼이 없다. */
	private static void testHudAdd(ClientGameTestContext context, TestInput input) {
		HudElement clock = Modules.CLOCK;
		HudElement scoreboard = Modules.SCOREBOARD;
		openHudEditor(context, input, Modules.HUD.stream().filter(element -> element != clock && element != scoreboard).toArray(HudElement[]::new));
		Set<String> buttons = Set.of(translated(context, "cafeteria.hud_edit.add"), translated(context, "cafeteria.hud_edit.settings"), translated(context, "gui.done"));
		check(Set.copyOf(shownWidgets(context)).equals(buttons), "꺼진 HUD 가 있는데 배치 화면의 버튼이 다릅니다: " + shownWidgets(context));

		// 1) 누르면 꺼진 것들의 이름만 나온다. Esc 나 다른 곳을 누르면 목록만 닫힌다.
		List<String> off = context.computeOnClient(minecraft -> List.of(clock.name().getString(), scoreboard.name().getString()));
		context.clickScreenButton("cafeteria.hud_edit.add");
		context.waitTicks(2);
		context.takeScreenshot("hud-edit-add");
		check(shownWidgets(context).size() == 5 && shownWidgets(context).containsAll(off), "[+ 추가]를 눌렀는데 꺼진 HUD 의 이름이 나오지 않습니다: " + shownWidgets(context));
		input.pressKey(InputConstants.KEY_ESCAPE);
		check(onScreen(context, HudEditScreen.class) && shownWidgets(context).size() == 3, "목록이 펼쳐져 있을 때 Esc 는 목록만 닫아야 합니다");
		context.clickScreenButton("cafeteria.hud_edit.add");
		int[] cps = elementBox(context, Modules.CPS);
		clickAt(context, cps[0] + 10, cps[1] + 6);
		check(shownWidgets(context).size() == 3 && selection(context).isEmpty(), "목록 밖을 누르면 목록만 닫혀야 합니다: " + shownWidgets(context) + ", 선택 " + names(selection(context)));

		// 2) 고르면 켜지고, 화면 가운데에 선택된 채 놓인다. 되돌리기 한 단계다.
		context.clickScreenButton("cafeteria.hud_edit.add");
		context.clickScreenButton("cafeteria.module.clock");
		context.waitTicks(2);
		check(clock.isEnabled() && selection(context).equals(Set.of(clock)) && shownWidgets(context).size() == 3, "시계를 골랐는데 켜지고 선택되지 않았습니다: 켜짐 " + clock.isEnabled() + ", 선택 "
			+ names(selection(context)) + ", 버튼 " + shownWidgets(context));
		int[] gui = guiSize(context);
		int[] box = elementBox(context, clock);
		check(Math.abs(box[0] + box[2] / 2.0 - gui[0] / 2.0) <= 1 && Math.abs(box[1] + box[3] / 2.0 - gui[1] / 2.0) <= 1, "추가한 시계가 화면 가운데에 있지 않습니다: " + Arrays.toString(box));
		pressWithControl(context, input, InputConstants.KEY_Z);
		check(!clock.isEnabled(), "추가한 것을 되돌렸는데 시계가 켜져 있습니다");
		pressWithControl(context, input, InputConstants.KEY_Y);
		check(clock.isEnabled(), "추가한 것을 다시 했는데 시계가 꺼져 있습니다");

		// 3) 바닐라가 그리는 요소는 가운데가 아니라 바닐라 자리에 켠다. 모두 켜면 버튼이 없어지고, 하나를 끄면 다시 나온다.
		context.clickScreenButton("cafeteria.hud_edit.add");
		context.clickScreenButton("cafeteria.module.scoreboard");
		context.waitTicks(2);
		check(scoreboard.isEnabled() && !Modules.SCOREBOARD.isMoved() && selection(context).equals(Set.of(scoreboard)), "스코어보드를 추가했는데 바닐라 자리에 켜지지 않았습니다");
		check(shownWidgets(context).size() == 2, "HUD 가 모두 켜져 있는데 [+ 추가] 버튼이 있습니다: " + shownWidgets(context));
		input.pressKey(InputConstants.KEY_DELETE);
		context.waitTicks(2);
		check(shownWidgets(context).size() == 3, "HUD 하나를 껐는데 [+ 추가] 버튼이 나오지 않습니다: " + shownWidgets(context));

		// 4) 모두 꺼져 있어도 목록이 화면 안에 들어간다.
		for (int[] size : new int[][] {{640, 360}, {427, 240}, {320, 240}, {320, 180}}) {
			withGuiSize(context, input, size[0], size[1], () -> {
				openHudEditor(context, input);
				context.clickScreenButton("cafeteria.hud_edit.add");
				context.waitTicks(2);
				context.takeScreenshot("hud-edit-add-all-" + size[0] + "x" + size[1]);
				List<Map.Entry<String, int[]>> boxes = List.copyOf(context.computeOnClient(CafeteriaClientGameTest::visibleWidgets).entrySet());
				check(boxes.size() == 3 + Modules.HUD.size(), "GUI " + size[0] + "x" + size[1] + ": 꺼진 HUD 가 목록에 모두 나오지 않았습니다: " + boxes.size());

				for (int i = 0; i < boxes.size(); i++) {
					int[] at = boxes.get(i).getValue();
					check(at[0] >= 0 && at[1] >= 0 && at[0] + at[2] <= size[0] && at[1] + at[3] <= size[1], "GUI " + size[0] + "x" + size[1] + ": \"" + boxes.get(i).getKey() + "\" 이(가) 화면 밖에 있습니다 " + Arrays.toString(at));

					for (int j = 0; j < i; j++) {
						check(!overlaps(at, boxes.get(j).getValue()), "GUI " + size[0] + "x" + size[1] + ": \"" + boxes.get(i).getKey() + "\" 와 \"" + boxes.get(j).getKey() + "\" 이(가) 겹칩니다");
					}
				}
			});
		}

		closeHudEditor(context);
	}

	/** 배치 화면의 안내는 5초 뒤 한 줄로 접히고 H 로 펴고 접는다. 그래도 버튼은 움직이지 않는다. 안내 글은 두 언어 모두 320 폭에 들어간다. */
	private static void testHudHint(ClientGameTestContext context, TestInput input) {
		openHudEditor(context, input, Modules.CPS);
		int[] button = buttonBox(context, "cafeteria.hud_edit.settings");
		check(hintText(context).size() == 3, "배치 화면을 열었는데 안내가 세 줄이 아닙니다: " + hintText(context));
		context.takeScreenshot("hud-edit-hint");
		context.waitTicks(100);
		List<String> folded = List.of(translated(context, "cafeteria.hud_edit.hint_folded"));
		check(hintText(context).equals(folded), "5초 뒤에도 안내가 접히지 않았습니다: " + hintText(context));
		context.takeScreenshot("hud-edit-hint-folded");
		input.pressKey(InputConstants.KEY_H);
		context.waitTicks(110);
		check(hintText(context).size() == 3, "H 로 편 안내가 저절로 접혔습니다: " + hintText(context));
		check(Arrays.equals(buttonBox(context, "cafeteria.hud_edit.settings"), button), "안내를 접고 폈더니 버튼이 움직였습니다");
		input.pressKey(InputConstants.KEY_H);
		check(hintText(context).equals(folded), "H 로 안내가 접히지 않았습니다: " + hintText(context));

		for (String language : new String[] {"ko_kr", "en_us"}) {
			JsonObject texts = translations(language);
			List<String> lines = new ArrayList<>();

			for (String key : new String[] {"hint", "hint2", "hint3", "hint_folded", "position_reset"}) {
				lines.add(texts.get("cafeteria.hud_edit." + key).getAsString());
			}

			for (HudElement element : Modules.HUD) {
				String name = texts.get("cafeteria.module." + element.id()).getAsString();
				lines.add(String.format(texts.get("cafeteria.hud_edit." + (element instanceof VanillaHudElement ? "removed_vanilla" : "removed")).getAsString(), name));
			}

			for (String line : lines) {
				int width = context.computeOnClient(minecraft -> minecraft.font.width(line));
				check(width + 12 <= 320, "안내가 320 폭보다 넓습니다 (" + language + ", " + (width + 12) + "): " + line);
			}
		}

		closeHudEditor(context);
	}

	/** 배치 화면의 버튼과 이름표는 그 밑에 깔린 요소가 비쳐 보이지 않는다 (그림자 있는 글자와 아이템은 바탕보다 앞에 그려진다). */
	private static void testHudLayers(ClientGameTestContext context, TestInput input) {
		openHudEditor(context, input, Modules.ARMOR, Modules.CPS, Modules.PING);
		int[] button = buttonBox(context, "cafeteria.hud_edit.settings");
		place(context, Modules.ARMOR, 20, 130);
		place(context, Modules.CPS, 300, 150);
		place(context, Modules.PING, 300, 200);
		context.waitTicks(2);
		BufferedImage plain = readImage(context.takeScreenshot("hud-edit-button-plain"));
		place(context, Modules.ARMOR, button[0] + 20, button[1] + 2);
		context.waitTicks(2);
		BufferedImage covered = readImage(context.takeScreenshot("hud-edit-button-over-armor"));
		int scale = context.computeOnClient(minecraft -> (int) minecraft.getWindow().getGuiScale());
		int different = 0;

		for (int y = button[1] * scale; y < (button[1] + button[3]) * scale; y++) {
			for (int x = button[0] * scale; x < (button[0] + button[2]) * scale; x++) {
				different += near(plain.getRGB(x, y), covered.getRGB(x, y), 2) ? 0 : 1;
			}
		}

		check(different == 0, "[설정] 버튼 밑에 깔린 갑옷 HUD 가 버튼을 뚫고 보입니다: " + different + "픽셀");

		// CPS 를 고르면 바로 위에 뜨는 이름표가 그 자리에 있는 PING 의 흰 글자를 덮는다.
		place(context, Modules.PING, 300, 137);
		clickAt(context, 310, 156);
		context.waitTicks(2);
		BufferedImage tagged = readImage(context.takeScreenshot("hud-edit-tag-over-ping"));
		int[] tag = {299, 137, 30, 10};
		int white = countPixels(context, tagged, tag, rgb -> (rgb >> 16 & 0xFF) > 0xC0 && (rgb >> 8 & 0xFF) > 0xC0 && (rgb & 0xFF) > 0xC0);
		int accent = countPixels(context, tagged, tag, rgb -> near(rgb, CafeteriaScreen.ACCENT, 8));
		check(accent >= 20 && white == 0, "이름표에 덮인 PING 의 글자가 비쳐 보입니다: 흰 글자 " + white + "픽셀, 이름표 글자 " + accent + "픽셀");
		closeHudEditor(context);
	}

	/** 배치 화면에서 마우스를 올린 요소는 고르지 않아도 이름표가 보인다. 겹쳐 있으면 눌렀을 때 잡힐 요소 하나만. */
	private static void testHudHoverName(ClientGameTestContext context, TestInput input) {
		openHudEditor(context, input, Modules.CPS, Modules.PING);
		place(context, Modules.CPS, 100, 120);
		place(context, Modules.PING, 110, 124);
		int[] tag = {99, 107, 9, 10};
		java.util.function.IntPredicate accent = rgb -> near(rgb, CafeteriaScreen.ACCENT, 8);
		int scale = context.computeOnClient(minecraft -> (int) minecraft.getWindow().getGuiScale());
		context.waitTicks(2);
		int away = countPixels(context, readImage(context.takeScreenshot("hud-edit-hover-none")), tag, accent);
		input.setCursorPos(104 * scale, 128 * scale);
		context.waitTicks(2);
		int hovered = countPixels(context, readImage(context.takeScreenshot("hud-edit-hover-name")), tag, accent);
		check(away == 0 && hovered >= 5, "마우스를 올린 CPS 의 이름표가 보이지 않습니다: 올리기 전 " + away + "픽셀, 올린 뒤 " + hovered + "픽셀");
		check(selection(context).isEmpty(), "마우스를 올리기만 했는데 선택됐습니다: " + names(selection(context)));

		// 겹친 자리에서는 위에 있는 PING 의 이름표만 보인다.
		input.setCursorPos(114 * scale, 128 * scale);
		context.waitTicks(2);
		BufferedImage image = readImage(context.takeScreenshot("hud-edit-hover-overlapped"));
		int under = countPixels(context, image, tag, accent);
		int top = countPixels(context, image, new int[] {109, 111, 30, 10}, accent);
		check(under == 0 && top >= 5, "겹친 자리에서 잡힐 요소(PING)의 이름표만 보여야 합니다: CPS 이름표 " + under + "픽셀, PING 이름표 " + top + "픽셀");
		closeHudEditor(context);
	}

	/**
	 * 스코어보드와 보스바의 "숨기기": 켜면 화면에 없고, 끄거나 모듈·전체 스위치를 끄면 바닐라와 픽셀까지 같다.
	 * 배치 화면에서는 숨긴 요소도 어둡게 보여서 고르고 옮길 수 있다.
	 */
	private static void testVanillaHudHide(ClientGameTestContext context, TestInput input, TestServerContext server) {
		for (VanillaHudElement element : List.of(Modules.SCOREBOARD, Modules.BOSSBAR)) {
			String name = element.id();
			BooleanSetting hidden = (BooleanSetting) element.settings().stream().filter(setting -> setting.id().equals("hidden")).findFirst().orElse(null);
			check(hidden != null && !hidden.get(), name + ": 꺼져 있는 \"숨기기\" 설정이 없습니다");
			context.runOnClient(minecraft -> Modules.HUD.forEach(other -> other.setEnabled(false)));

			if (element == Modules.SCOREBOARD) {
				server.runCommand("scoreboard objectives add hide dummy {\"text\":\"███\",\"color\":\"aqua\"}");
				server.runCommand("scoreboard objectives setdisplay sidebar hide");
				server.runCommand("scoreboard players set Alpha hide 3");
			} else {
				server.runCommand("bossbar add cafe:hide {\"text\":\"███\",\"color\":\"aqua\"}");
				server.runCommand("bossbar set cafe:hide players @a");
			}

			context.waitTicks(10);
			double[] vanilla = markerBounds(context, name + "-hide-vanilla");
			check(vanilla[0] > 50, name + ": 바닐라가 그린 표시가 보이지 않습니다 (이 검사의 전제): " + describe(vanilla));
			context.runOnClient(minecraft -> {
				element.setEnabled(true);
				hidden.set(true);
			});
			context.waitTicks(3);
			check(markerBounds(context, name + "-hide")[0] == 0, name + ": 숨기기를 켰는데 화면에 남아 있습니다");

			// 전체 스위치나 모듈을 끄면 숨기기와 상관없이 바닐라 그대로다.
			context.runOnClient(minecraft -> MasterSwitch.set(minecraft, false));
			context.waitTicks(3);
			double[] masterOff = markerBounds(context, name + "-hide-master-off");
			context.runOnClient(minecraft -> {
				MasterSwitch.set(minecraft, true);
				element.setEnabled(false);
			});
			context.waitTicks(3);
			double[] moduleOff = markerBounds(context, name + "-hide-module-off");
			check(Arrays.equals(masterOff, vanilla) && Arrays.equals(moduleOff, vanilla), name + ": 전체 스위치나 모듈을 껐는데 바닐라와 다릅니다: 바닐라 " + describe(vanilla) + ", 전체 끔 "
				+ describe(masterOff) + ", 모듈 끔 " + describe(moduleOff));

			// 배치 화면: 실제 내용은 여전히 숨고, 그 자리에 예시가 어둡게 보인다. 숨기기를 끄면 밝은 실제 내용이 돌아온다.
			openHudEditor(context, input, element);
			context.waitTicks(3);
			int[] box = elementBox(context, element);
			BufferedImage dark = readImage(context.takeScreenshot(name + "-hide-edit"));
			java.util.function.IntPredicate bright = rgb -> Math.max(rgb >> 16 & 0xFF, Math.max(rgb >> 8 & 0xFF, rgb & 0xFF)) > 0x80;
			int brightHidden = countPixels(context, dark, box, bright);
			context.runOnClient(minecraft -> hidden.set(false));
			context.waitTicks(3);
			int brightShown = countPixels(context, readImage(context.takeScreenshot(name + "-hide-edit-shown")), elementBox(context, element), bright);
			check(brightHidden == 0 && brightShown > 50, name + ": 배치 화면에서 숨긴 요소는 어둡게, 숨기지 않은 요소는 그대로 보여야 합니다: 밝은 픽셀 " + brightHidden + " / " + brightShown);
			closeHudEditor(context);
			context.runOnClient(minecraft -> Modules.HUD.forEach(other -> other.setEnabled(other == element)));
			context.waitTicks(3);
			double[] shown = markerBounds(context, name + "-hide-off");
			check(Arrays.equals(shown, vanilla), name + ": 숨기기를 껐는데 바닐라와 다릅니다: " + describe(vanilla) + " → " + describe(shown));
			server.runCommand(element == Modules.SCOREBOARD ? "scoreboard objectives remove hide" : "bossbar remove cafe:hide");
			context.waitTicks(5);
		}

		closeHudEditor(context);
	}

	/**
	 * 전체 스위치를 끈 채 연 배치 화면. 손대지 않은 스코어보드와 보스바는 바닐라가 그 자리에 그리고 있으므로 예시를 겹쳐 그리지 않는다.
	 * 옮긴 요소는 옮긴 자리에 예시가 보이고(실제 내용은 바닐라 자리에 있다), 숨긴 요소는 켜져 있을 때처럼 어둡게 보인다.
	 */
	private static void testVanillaHudMasterOff(ClientGameTestContext context, TestInput input, TestServerContext server) {
		java.util.function.IntPredicate bright = rgb -> Math.max(rgb >> 16 & 0xFF, Math.max(rgb >> 8 & 0xFF, rgb & 0xFF)) > 0x80;
		server.runCommand("scoreboard objectives add masteroff dummy {\"text\":\"███\",\"color\":\"aqua\"}");
		server.runCommand("scoreboard objectives setdisplay sidebar masteroff");
		server.runCommand("scoreboard players set Alpha masteroff 3");
		server.runCommand("bossbar add cafe:masteroff {\"text\":\"███\",\"color\":\"aqua\"}");
		server.runCommand("bossbar set cafe:masteroff players @a");
		context.waitTicks(10);

		for (VanillaHudElement element : List.of(Modules.SCOREBOARD, Modules.BOSSBAR)) {
			String name = element.id();
			BooleanSetting hidden = element == Modules.SCOREBOARD ? Modules.SCOREBOARD.hidden : Modules.BOSSBAR.hidden;
			openHudEditor(context, input, element);
			int[] box = elementBox(context, element);
			BufferedImage on = readImage(context.takeScreenshot(name + "-edit-master-on"));
			context.runOnClient(minecraft -> MasterSwitch.set(minecraft, false));
			context.waitTicks(3);
			int[] offBox = elementBox(context, element);
			int changed = differentPixels(context, on, readImage(context.takeScreenshot(name + "-edit-master-off")), box);
			context.runOnClient(minecraft -> element.setPosition(minecraft, 30, 150, minecraft.getWindow().getGuiScaledWidth(), minecraft.getWindow().getGuiScaledHeight()));
			context.waitTicks(3);
			int[] movedBox = elementBox(context, element);
			int sample = countPixels(context, readImage(context.takeScreenshot(name + "-edit-master-off-moved")), movedBox, rgb -> Math.min(rgb >> 16 & 0xFF, Math.min(rgb >> 8 & 0xFF, rgb & 0xFF)) > 0xF0);
			context.runOnClient(minecraft -> {
				element.resetPosition();
				hidden.set(true);
			});
			context.waitTicks(3);
			int uncovered = countPixels(context, readImage(context.takeScreenshot(name + "-edit-master-off-hidden")), elementBox(context, element), bright);
			context.runOnClient(minecraft -> {
				hidden.reset();
				MasterSwitch.set(minecraft, true);
			});
			closeHudEditor(context);
			check(Arrays.equals(box, offBox) && changed < 20, name + ": 전체 스위치를 끈 배치 화면에 실제 내용과 예시가 겹쳐 보입니다: 상자 " + Arrays.toString(box) + " → " + Arrays.toString(offBox) + ", 달라진 픽셀 " + changed);
			check(movedBox[0] == 30 && movedBox[1] == 150 && sample > 20, name + ": 전체 스위치를 끄고 옮긴 자리에 예시가 없습니다: " + Arrays.toString(movedBox) + ", 흰 픽셀 " + sample);
			check(uncovered == 0, name + ": 전체 스위치를 끈 배치 화면에서 숨긴 요소가 어둡게 보이지 않습니다: 밝은 픽셀 " + uncovered);
		}

		server.runCommand("scoreboard objectives remove masteroff");
		server.runCommand("bossbar remove cafe:masteroff");
		context.waitTicks(5);
	}

	/** HUD 위치 편집: 빈 곳을 끌어 박스로 여러 개 선택하고 함께 옮긴다. */
	private static void testHudBoxSelection(ClientGameTestContext context, TestInput input) {
		context.setScreen(() -> new HudEditScreen(null));
		context.runOnClient(minecraft -> {
			for (HudElement element : Modules.HUD) {
				element.setEnabled(element == Modules.FPS || element == Modules.CPS || element == Modules.PING);
			}

			// 채팅 검색칸도 켜져 있으면 배치 화면에 나와서 Ctrl+A 에 들어간다. 이 검사 동안 끈다.
			Modules.CHAT_SEARCH.setEnabled(false);

			Modules.FPS.setPosition(minecraft, 100, 100, minecraft.gui.screen().width, minecraft.gui.screen().height);
			Modules.CPS.setPosition(minecraft, 100, 120, minecraft.gui.screen().width, minecraft.gui.screen().height);
			Modules.PING.setPosition(minecraft, 300, 150, minecraft.gui.screen().width, minecraft.gui.screen().height);
		});

		// 1) 빈 곳에서 끌면 박스가 그려지고, 박스에 닿은 요소(FPS, CPS)만 선택된다.
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(90, 90, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseDragged(mouse(160, 135, InputConstants.MOUSE_BUTTON_LEFT), 0, 0);
		});
		context.takeScreenshot("hud-edit-box-select");
		context.runOnClient(minecraft -> minecraft.gui.screen().mouseReleased(mouse(160, 135, InputConstants.MOUSE_BUTTON_LEFT)));
		check(selection(context).equals(Set.of(Modules.FPS, Modules.CPS)), "박스 선택 결과가 다릅니다: " + names(selection(context)));

		// 2) 선택한 것 중 하나를 끌면 함께 움직이고, 선택하지 않은 요소는 그대로 있다.
		//    끈 만큼(30, 20) 옮겨 갔는지를 끌기 바로 전의 자리로 센다 (FPS 가 그대로면 FPS 130,120 · CPS 130,140). 26.3 은 1) 의 스크린샷을 찍는 동안
		//    틱이 지나서, 그사이 FPS 의 자릿수가 바뀌었으면 FPS 가 (100, 100) 에서 조금 움직였을 수 있다 (testHudEditor 2).
		int[] fpsStart = position(context, Modules.FPS);
		int[] cpsStart = position(context, Modules.CPS);
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(103, 103, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseDragged(mouse(133, 123, InputConstants.MOUSE_BUTTON_LEFT), 0, 0);
			minecraft.gui.screen().mouseReleased(mouse(133, 123, InputConstants.MOUSE_BUTTON_LEFT));
		});
		int[] fps = position(context, Modules.FPS);
		int[] cps = position(context, Modules.CPS);
		int[] ping = position(context, Modules.PING);
		check(fps[0] == fpsStart[0] + 30 && fps[1] == fpsStart[1] + 20 && cps[0] == cpsStart[0] + 30 && cps[1] == cpsStart[1] + 20,
			"선택한 요소들이 함께 움직이지 않았습니다: FPS " + fps[0] + "," + fps[1] + " CPS " + cps[0] + "," + cps[1]
				+ " (끌기 전 FPS " + fpsStart[0] + "," + fpsStart[1] + " CPS " + cpsStart[0] + "," + cpsStart[1] + ")");
		check(ping[0] == 300 && ping[1] == 150, "선택하지 않은 요소가 움직였습니다: " + ping[0] + ", " + ping[1]);
		check(selection(context).size() == 2, "함께 끈 뒤에 선택이 풀렸습니다");
		context.takeScreenshot("hud-edit-group-moved");

		// 3) 방향키도 선택한 요소 전부를 옮긴다.
		//    FPS 상자의 폭은 글자의 자릿수를 따라 바뀌고 그려지는 x 도 따라 움직이므로 (testHudEditor 2), checkArrowMove 처럼 누르기 직전과 직후의 자리를
		//    틱을 보내지 않고 잰다 (pressKey 는 떼고 나서 한 틱을 보내므로 holdKey·releaseKey 로 누른다). FPS 가 그대로면 둘 다 130 → 131 이다.
		//    26.3 은 위의 takeScreenshot 도 찍는 동안 틱을 보내서, 2) 에서 잰 자리를 기준으로 삼을 수 없다.
		int fpsBefore = position(context, Modules.FPS)[0];
		int cpsBefore = position(context, Modules.CPS)[0];
		input.holdKey(InputConstants.KEY_RIGHT);
		input.releaseKey(InputConstants.KEY_RIGHT);
		int fpsAfter = position(context, Modules.FPS)[0];
		int cpsAfter = position(context, Modules.CPS)[0];
		check(fpsAfter == fpsBefore + 1 && cpsAfter == cpsBefore + 1,
			"방향키가 선택한 요소 전부를 옮기지 않았습니다: FPS " + fpsBefore + " → " + fpsAfter + ", CPS " + cpsBefore + " → " + cpsAfter);

		// 4) 화면 밖으로 끌어도 묶음의 간격이 유지된 채 화면 안에 머문다.
		//    묶음은 끌기 바로 전의 자리에서 간격을 지킨 채 왼쪽 위 끝(0, 0)까지 간다 (FPS 가 그대로면 FPS 0,0 · CPS 0,20). 26.3 은 1)·2) 의 스크린샷을
		//    찍는 동안 틱이 지나서, 그사이 FPS 의 자릿수가 바뀌었으면 FPS 의 x 가 CPS 와 조금 어긋났을 수 있다 (testHudEditor 2).
		int[] fpsFrom = position(context, Modules.FPS);
		int[] cpsFrom = position(context, Modules.CPS);
		int left = Math.min(fpsFrom[0], cpsFrom[0]);
		int top = Math.min(fpsFrom[1], cpsFrom[1]);
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(134, 123, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseDragged(mouse(-900, -900, InputConstants.MOUSE_BUTTON_LEFT), 0, 0);
			minecraft.gui.screen().mouseReleased(mouse(-900, -900, InputConstants.MOUSE_BUTTON_LEFT));
		});
		fps = position(context, Modules.FPS);
		cps = position(context, Modules.CPS);
		check(fps[0] == fpsFrom[0] - left && fps[1] == fpsFrom[1] - top && cps[0] == cpsFrom[0] - left && cps[1] == cpsFrom[1] - top,
			"묶음을 화면 밖으로 끌었을 때 간격이 깨졌습니다: FPS " + fps[0] + "," + fps[1] + " CPS " + cps[0] + "," + cps[1]
				+ " (끌기 전 FPS " + fpsFrom[0] + "," + fpsFrom[1] + " CPS " + cpsFrom[0] + "," + cpsFrom[1] + ")");

		// 5) Ctrl+클릭: 선택에 추가하고, 다시 누르면 뺀다.
		input.holdControl();
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(303, 153, InputConstants.MOUSE_BUTTON_LEFT, heldModifiers(minecraft)), false);
			minecraft.gui.screen().mouseReleased(mouse(303, 153, InputConstants.MOUSE_BUTTON_LEFT, heldModifiers(minecraft)));
		});
		check(selection(context).equals(Set.of(Modules.FPS, Modules.CPS, Modules.PING)), "Ctrl+클릭으로 선택에 추가되지 않았습니다: " + names(selection(context)));
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(3, 23, InputConstants.MOUSE_BUTTON_LEFT, heldModifiers(minecraft)), false);
			minecraft.gui.screen().mouseReleased(mouse(3, 23, InputConstants.MOUSE_BUTTON_LEFT, heldModifiers(minecraft)));
		});
		input.releaseControl();
		check(selection(context).equals(Set.of(Modules.FPS, Modules.PING)), "Ctrl+클릭으로 선택에서 빠지지 않았습니다: " + names(selection(context)));

		// 6) 여러 개 선택한 상태에서 그중 하나를 끌지 않고 누르면 그것만 선택된다.
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(303, 153, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseReleased(mouse(303, 153, InputConstants.MOUSE_BUTTON_LEFT));
		});
		check(selection(context).equals(Set.of(Modules.PING)), "하나만 눌렀는데 선택이 줄지 않았습니다: " + names(selection(context)));

		// 7) 빈 곳을 누르면 선택이 풀리고, Ctrl+A 는 전부 선택한다.
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(200, 200, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseReleased(mouse(200, 200, InputConstants.MOUSE_BUTTON_LEFT));
		});
		check(selection(context).isEmpty(), "빈 곳을 눌렀는데 선택이 남아 있습니다: " + names(selection(context)));
		input.holdControl();
		pressKeyWithModifiers(context, InputConstants.KEY_A);
		input.releaseControl();
		check(selection(context).size() == 3, "Ctrl+A 로 전부 선택되지 않았습니다: " + names(selection(context)));
		context.takeScreenshot("hud-edit-select-all");

		clickResetAll(context);
		context.clickScreenButton("gui.done");
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		// 기본 상태로 되돌린다.
		context.runOnClient(minecraft -> {
			for (HudElement element : Modules.HUD) {
				element.setEnabled(defaultHudEnabled(element));
			}

			Modules.CHAT_SEARCH.setEnabled(true);
		});
	}

	private static String names(Set<HudElement> elements) {
		return elements.stream().map(HudElement::id).sorted().toList().toString();
	}

	private static void testFreelook(ClientGameTestContext context, TestInput input) {
		float playerYaw = playerYaw(context);
		float playerPitch = context.computeOnClient(minecraft -> minecraft.player.getXRot());

		input.holdKey(CafeteriaClient.freelookKey);
		context.waitTicks(3);
		check(Modules.FREELOOK.isActive(), "프리룩 키를 눌러도 프리룩이 시작되지 않았습니다");
		check(cameraType(context) == CameraType.THIRD_PERSON_BACK, "프리룩 중에는 3인칭 시점이어야 합니다");

		input.moveCursor(500.0, -60.0);
		context.waitTicks(3);
		check(near(playerYaw(context), playerYaw), "프리룩 중에 캐릭터가 회전했습니다");
		float pitchAfter = context.computeOnClient(minecraft -> minecraft.player.getXRot());
		check(near(pitchAfter, playerPitch), "프리룩 중에 캐릭터 고개가 움직였습니다");
		float cameraYaw = cameraYaw(context);
		check(Math.abs(Mth.wrapDegrees(cameraYaw - playerYaw)) > 30.0F, "프리룩 중에 카메라가 돌지 않았습니다: " + cameraYaw);
		context.takeScreenshot("freelook");

		// 다른 모드가 바닐라 마우스 처리를 거치지 않고 캐릭터를 직접 돌려도(Entity#turn) 프리룩 중이면 카메라가 돌고 캐릭터는 그대로다.
		float freelookYaw = Modules.FREELOOK.yaw();
		context.runOnClient(minecraft -> minecraft.player.turn(200.0, 0.0));
		check(near(playerYaw(context), playerYaw), "프리룩 중에 다른 길로 들어온 회전이 캐릭터를 돌렸습니다");
		check(Math.abs(Modules.FREELOOK.yaw() - freelookYaw) > 10.0F, "프리룩 중에 다른 길로 들어온 회전이 카메라를 돌리지 않았습니다");

		input.releaseKey(CafeteriaClient.freelookKey);
		context.waitTicks(3);
		check(!Modules.FREELOOK.isActive(), "프리룩 키를 떼도 프리룩이 끝나지 않았습니다");
		check(cameraType(context) == CameraType.FIRST_PERSON, "프리룩이 끝나면 원래 시점(1인칭)으로 돌아와야 합니다");
		check(near(Mth.wrapDegrees(cameraYaw(context) - playerYaw), 0.0), "프리룩이 끝나면 카메라가 캐릭터 시선으로 돌아와야 합니다");

		input.moveCursor(200.0, 0.0);
		context.waitTicks(3);
		check(Math.abs(Mth.wrapDegrees(playerYaw(context) - playerYaw)) > 10.0F, "프리룩이 끝난 뒤 캐릭터가 마우스로 회전하지 않습니다");

		// 토글 방식: 한 번 누르면 켜지고 다시 누르면 꺼진다.
		context.runOnClient(minecraft -> Modules.FREELOOK.mode.set("toggle"));
		input.pressKey(CafeteriaClient.freelookKey);
		context.waitTicks(3);
		check(Modules.FREELOOK.isActive(), "토글 방식에서 한 번 눌러도 프리룩이 켜지지 않았습니다");
		input.pressKey(CafeteriaClient.freelookKey);
		context.waitTicks(3);
		check(!Modules.FREELOOK.isActive(), "토글 방식에서 다시 눌러도 프리룩이 꺼지지 않았습니다");
		context.runOnClient(minecraft -> Modules.FREELOOK.mode.set("hold"));

		// 다음 검사(주민 클릭)를 위해 다시 정면을 보게 한다.
		context.runOnClient(minecraft -> minecraft.player.setYRot(playerYaw));
		context.waitTicks(3);
	}

	/** 다른 키 설정과 같은 키를 쓰는 Cafeteria 키가 있으면 기록해 둔다 (실패로 보지는 않는다). */
	private static void logKeyConflicts(ClientGameTestContext context) {
		context.runOnClient(minecraft -> {
			for (KeyMapping mine : List.of(CafeteriaClient.menuKey, CafeteriaClient.freelookKey, CafeteriaClient.zoomKey, CafeteriaClient.fullbrightKey)) {
				for (KeyMapping other : minecraft.options.keyMappings) {
					if (other != mine && !other.isUnbound() && other.same(mine)) {
						CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 키 겹침 {} ↔ {} ({})", mine.getName(), other.getName(), mine.getTranslatedKeyMessage().getString());
					}
				}
			}
		});
	}

	private static void testTutorialOff(ClientGameTestContext context) {
		context.runOnClient(minecraft -> minecraft.getTutorial().setStep(TutorialSteps.MOVEMENT));
		context.waitTicks(2);
		check(context.computeOnClient(minecraft -> minecraft.options.tutorialStep) == TutorialSteps.NONE, "튜토리얼이 자동으로 꺼지지 않았습니다");

		// 모듈을 끄면 더 이상 건드리지 않는다.
		context.runOnClient(minecraft -> {
			Modules.NO_TUTORIAL.setEnabled(false);
			minecraft.getTutorial().setStep(TutorialSteps.MOVEMENT);
		});
		context.waitTicks(2);
		check(context.computeOnClient(minecraft -> minecraft.options.tutorialStep) == TutorialSteps.MOVEMENT, "모듈을 껐는데도 튜토리얼 단계를 바꿨습니다");
		context.runOnClient(minecraft -> Modules.NO_TUTORIAL.setEnabled(true));
		context.waitTicks(2);
	}

	/** 주민을 때려서 CPS, 콤보, 리치를 확인한다. */
	private static void testCombat(ClientGameTestContext context, TestInput input) {
		context.runOnClient(minecraft -> {
			Modules.COMBO.setEnabled(true);
			Modules.REACH.setEnabled(true);
		});
		check(!context.computeOnClient(Modules.COMBO::hasContent), "아직 때리지 않았는데 콤보가 표시됩니다");
		check(!context.computeOnClient(Modules.REACH::hasContent), "아직 때리지 않았는데 리치가 표시됩니다");

		for (int i = 0; i < 5; i++) {
			input.pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		}

		int cps = context.computeOnClient(minecraft -> ClickTracker.cps(ClickTracker.LEFT));
		check(cps == 5, "왼쪽 클릭 5번이 CPS 5로 세어지지 않았습니다: " + cps);
		context.waitTicks(3);
		int combo = context.computeOnClient(minecraft -> CombatTracker.combo());
		double reach = context.computeOnClient(minecraft -> CombatTracker.reach());
		// 무적 시간 때문에 5번 눌러도 전부 들어가지는 않는다. 최소 한 번은 적중해야 한다.
		check(combo >= 1 && combo <= 5, "주민을 때렸는데 콤보가 올바르지 않습니다: " + combo);
		check(reach > 1.0 && reach < 4.5, "리치 값이 이상합니다: " + reach);
		// 방금 맞은 주민의 히트박스가 피격 색(빨강)으로 바뀐 모습과 콤보·리치 표시를 남긴다.
		context.takeScreenshot("hitbox-hurt-and-combat-hud");

		// 한동안 맞히지 않으면 콤보가 끊기고 리치 표시도 사라진다.
		context.waitTicks(70);
		check(context.computeOnClient(minecraft -> CombatTracker.combo()) == 0, "시간이 지나도 콤보가 끊기지 않았습니다");
		check(context.computeOnClient(minecraft -> CombatTracker.reach()) < 0.0, "시간이 지나도 리치 표시가 남아 있습니다");

		// 내가 맞으면 콤보가 끊긴다.
		input.pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(3);
		check(context.computeOnClient(minecraft -> CombatTracker.combo()) == 1, "다시 때렸는데 콤보가 1이 아닙니다");
		context.runOnClient(minecraft -> minecraft.player.hurtTime = 10);
		context.waitTicks(2);
		check(context.computeOnClient(minecraft -> CombatTracker.combo()) == 0, "내가 맞았는데 콤보가 끊기지 않았습니다");

		context.runOnClient(minecraft -> {
			Modules.COMBO.setEnabled(false);
			Modules.REACH.setEnabled(false);
		});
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
		server.runCommand("effect give @a minecraft:speed 90 1");
		server.runCommand("effect give @a minecraft:strength 45 0");
		context.waitTicks(5);
		check(context.computeOnClient(Modules.ARMOR::hasContent), "갑옷을 입었는데 갑옷 HUD 가 비어 있습니다");
		check(context.computeOnClient(Modules.POTIONS::hasContent), "효과가 있는데 포션 HUD 가 비어 있습니다");
		// 손에 든 아이템 표시를 끄면 한 줄이 줄어든다.
		int withHand = context.computeOnClient(Modules.ARMOR::height);
		context.runOnClient(minecraft -> Modules.ARMOR.mainHand.set(false));
		int withoutHand = context.computeOnClient(Modules.ARMOR::height);
		check(withHand - withoutHand == 17, "손에 든 아이템 줄 높이가 예상과 다릅니다: " + withHand + " → " + withoutHand);
		context.runOnClient(minecraft -> Modules.ARMOR.mainHand.set(true));
		context.takeScreenshot("status-huds");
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
			// 26.3 은 종류별 수 뒤에 합계를 붙여 "SQ 2 T 2" 처럼 알려 준다. 맨 끝의 합계를 읽는다.
			String counts = minecraft.particleEngine.countParticles();
			int count = Integer.parseInt(counts.substring(counts.lastIndexOf(' ') + 1));
			minecraft.particleEngine.setLevel(minecraft.level);
			return count;
		});
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 효과를 지운 뒤에도 떠 있던 입자 {}개를 없앴습니다", particles);
	}

	/**
	 * 켠 HUD 요소의 글자가 실제로 화면에 보인다. 26.3 의 text() 는 알파가 0 인 색을 오류 없이 건너뛰어서, 글자색이 알파를 잃으면 글자만 조용히 사라진다.
	 * 틱을 멈추고 구름을 꺼서 같은 장면을 만든 뒤, 지금 보여 줄 내용이 있는(hasContent) 요소마다 그 상자 안에서 글자 때문에 뚜렷이 달라진 픽셀이
	 * 20 개 이상이어야 한다 (changedPixels: 찍을 때마다 생기는 작은 색 흔들림은 세지 않는다).
	 * - 글자 HUD(TextHudElement): HUD 를 모두 끈 스크린샷과 모두 켠 스크린샷을 비교하되, 켠 쪽은 배경을 끄고 찍는다.
	 *   기본 배경(50% 검정)은 상자의 모든 픽셀을 바꿔서, 글자가 없어도 상자 넓이만큼 세어진다.
	 * - 키 입력과 갑옷: 키 입력은 키마다 늘 배경을 깔고(배경 설정이 없다), 갑옷은 글자 말고 아이템도 그린다.
	 *   그래서 모두 켠 채로 글자색만 흰색과 검정으로 바꿔 찍은 두 스크린샷을 비교한다. 글자가 그려지지 않으면 두 스크린샷이 같다.
	 * 26.3 은 HUD 를 그리는 단계가 1.21.4 와 달라서, 요소가 그려지지 않아도 위치·크기를 묻는 검사는 통과할 수 있기 때문에 둔다.
	 * testStatusHuds 바로 뒤라 갑옷을 입고 있다 (갑옷 HUD 도 내용이 있다. 글자색으로 그리는 것은 닳지 않은 투구의 내구도이고, 많이 닳은 갑옷은 경고 색이다).
	 * 바닐라를 옮기는 요소(제목, 스코어보드, 보스바, 채팅)는 바닐라가 그려서 내용이 없다고 답한다.
	 */
	private static void testEveryHudElementVisible(ClientGameTestContext context, TestServerContext server) {
		List<HudElement> wasEnabled = context.computeOnClient(minecraft -> Modules.HUD.stream().filter(HudElement::isEnabled).toList());
		// 끝에 되돌릴 것: 배경이 켜져 있던 글자 HUD, 키 입력과 갑옷의 글자색.
		List<TextHudElement> withBackground = context.computeOnClient(minecraft -> Modules.HUD.stream()
			.filter(element -> element instanceof TextHudElement text && text.background.get()).map(TextHudElement.class::cast).toList());
		int[] textColors = context.computeOnClient(minecraft -> new int[] {Modules.KEYSTROKES.textColor.get(), Modules.ARMOR.textColor.get()});
		server.runCommand("tick freeze");
		net.minecraft.client.CloudStatus clouds = context.computeOnClient(minecraft -> {
			net.minecraft.client.CloudStatus before = minecraft.options.cloudStatus().get();
			minecraft.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
			minecraft.gui.toastManager().clear();
			Modules.HUD.forEach(element -> element.setEnabled(false));
			return before;
		});

		try {
			context.waitTicks(5);
			BufferedImage off = readImage(context.takeScreenshot("hud-every-element-off"));
			context.runOnClient(minecraft -> {
				Modules.HUD.forEach(element -> element.setEnabled(true));
				withBackground.forEach(element -> element.background.set(false));
				Modules.KEYSTROKES.textColor.set(0xFFFFFFFF);
				Modules.ARMOR.textColor.set(0xFFFFFFFF);
			});
			context.waitTicks(3);
			BufferedImage on = readImage(context.takeScreenshot("hud-every-element-on"));
			context.runOnClient(minecraft -> {
				Modules.KEYSTROKES.textColor.set(0xFF000000);
				Modules.ARMOR.textColor.set(0xFF000000);
			});
			context.waitTicks(3);
			BufferedImage blackText = readImage(context.takeScreenshot("hud-every-element-black-text"));
			// 내용이 있는 요소와 그 상자 (스크린샷 픽셀: x, y, 너비, 높이).
			Map<HudElement, int[]> boxes = context.computeOnClient(minecraft -> {
				int width = minecraft.getWindow().getGuiScaledWidth();
				int height = minecraft.getWindow().getGuiScaledHeight();
				int scale = (int) minecraft.getWindow().getGuiScale();
				Map<HudElement, int[]> found = new java.util.LinkedHashMap<>();

				for (HudElement element : Modules.HUD) {
					if (element.hasContent(minecraft)) {
						found.put(element, new int[] {element.x(minecraft, width) * scale, element.y(minecraft, height) * scale, element.width(minecraft) * scale, element.height(minecraft) * scale});
					}
				}

				return found;
			});
			List<String> counts = new ArrayList<>();
			List<String> unseen = new ArrayList<>();

			for (Map.Entry<HudElement, int[]> entry : boxes.entrySet()) {
				// 글자 HUD 는 끈 것과 켠 것(배경 없이), 키 입력과 갑옷은 흰 글자와 검은 글자를 비교한다.
				int changed = entry.getKey() instanceof TextHudElement
					? changedPixels(off, on, entry.getValue())
					: changedPixels(on, blackText, entry.getValue());
				counts.add(entry.getKey().id() + " " + Arrays.toString(entry.getValue()) + " " + changed);

				if (changed < 20) {
					unseen.add(entry.getKey().id() + " " + changed + "픽셀");
				}
			}

			CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: HUD 요소마다 상자 안에서 글자 때문에 달라진 픽셀 — {}", counts);
			check(boxes.keySet().containsAll(List.of(Modules.FPS, Modules.COORDINATES, Modules.CLOCK, Modules.CPS, Modules.KEYSTROKES)),
				"보여 줄 내용이 있는 HUD 요소에 FPS·좌표·시계·CPS·키 입력이 다 들어 있지 않습니다: " + counts);
			check(unseen.isEmpty(), "켰는데 글자가 화면에 보이지 않는 HUD 요소가 있습니다 (상자 안에서 글자 때문에 달라진 픽셀): " + unseen);
		} finally {
			context.runOnClient(minecraft -> {
				Modules.HUD.forEach(element -> element.setEnabled(wasEnabled.contains(element)));
				withBackground.forEach(element -> element.background.set(true));
				Modules.KEYSTROKES.textColor.set(textColors[0]);
				Modules.ARMOR.textColor.set(textColors[1]);
				minecraft.options.cloudStatus().set(clouds);
			});
			server.runCommand("tick unfreeze");
			context.waitTicks(2);
		}
	}

	/**
	 * 두 스크린샷에서 상자(x, y, 너비, 높이) 안의 색이 뚜렷이 다른 픽셀 수: 빨강·초록·파랑 가운데 하나라도 32 이상 차이 나는 픽셀.
	 * 틱을 멈춰도 화면의 색은 찍을 때마다 조금씩(CI 에서 1~15) 흔들려서, 조금이라도 다른 픽셀을 세면 글자가 없는 상자에서도 10~360 개가 나온다.
	 * 글자는 훨씬 크게 다르다 (흰 글자와 배경은 100 이상, 흰 글자와 검은 글자는 255).
	 */
	private static int changedPixels(BufferedImage before, BufferedImage after, int[] box) {
		int count = 0;

		for (int y = Math.max(0, box[1]); y < Math.min(before.getHeight(), box[1] + box[3]); y++) {
			for (int x = Math.max(0, box[0]); x < Math.min(before.getWidth(), box[0] + box[2]); x++) {
				int first = before.getRGB(x, y);
				int second = after.getRGB(x, y);

				if (Math.abs((first >> 16 & 0xFF) - (second >> 16 & 0xFF)) >= 32 || Math.abs((first >> 8 & 0xFF) - (second >> 8 & 0xFF)) >= 32
					|| Math.abs((first & 0xFF) - (second & 0xFF)) >= 32) {
					count++;
				}
			}
		}

		return count;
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
			minecraft.gui.toastManager().clear();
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

	/** 영역 안에서 채도가 뚜렷한(무채색이 아닌) 픽셀 수. */
	private static int colorfulPixels(BufferedImage image, int left, int top, int width, int height) {
		int count = 0;

		for (int y = Math.max(0, top); y < Math.min(image.getHeight(), top + height); y++) {
			for (int x = Math.max(0, left); x < Math.min(image.getWidth(), left + width); x++) {
				int rgb = image.getRGB(x, y);
				int max = Math.max(rgb >> 16 & 0xFF, Math.max(rgb >> 8 & 0xFF, rgb & 0xFF));
				int min = Math.min(rgb >> 16 & 0xFF, Math.min(rgb >> 8 & 0xFF, rgb & 0xFF));

				if (max > 90 && max - min > max * 0.3) {
					count++;
				}
			}
		}

		return count;
	}

	/** 영역 안에서 어둡지 않은 픽셀 수. */
	private static int brightPixels(BufferedImage image, int left, int top, int width, int height) {
		int count = 0;

		for (int y = Math.max(0, top); y < Math.min(image.getHeight(), top + height); y++) {
			for (int x = Math.max(0, left); x < Math.min(image.getWidth(), left + width); x++) {
				int rgb = image.getRGB(x, y);

				if (Math.max(rgb >> 16 & 0xFF, Math.max(rgb >> 8 & 0xFF, rgb & 0xFF)) > 70) {
					count++;
				}
			}
		}

		return count;
	}

	/**
	 * 다른 키 설정이 같은 키를 차지하고 있어도 Cafeteria 키는 동작해야 한다.
	 * (바닐라는 키 하나에 키 설정 하나만 연결하므로, 겹치면 한쪽은 눌림을 받지 못한다.)
	 */
	private static void testKeysWorkDespiteConflicts(ClientGameTestContext context, TestInput input) {
		context.runOnClient(minecraft -> {
			// 바닐라 키 두 개를 Cafeteria 메뉴 키·풀브라이트 키와 같은 키로 바꿔 놓는다.
			minecraft.options.keyOtherPlayers.setKey(KeyMappingHelper.getBoundKeyOf(CafeteriaClient.menuKey));
			minecraft.options.keyAdvancements.setKey(KeyMappingHelper.getBoundKeyOf(CafeteriaClient.fullbrightKey));
			KeyMapping.resetMapping();
		});

		input.pressKey(KeyMappingHelper.getBoundKeyOf(CafeteriaClient.fullbrightKey));
		context.waitTicks(2);
		check(Modules.FULLBRIGHT.isEnabled(), "키가 겹친 상태에서 풀브라이트 키가 동작하지 않았습니다");
		// 같은 키를 쓰는 바닐라 화면(발전 과제)이 같이 열렸을 수 있으므로 닫고 다시 누른다.
		context.setScreen(() -> null);
		input.pressKey(KeyMappingHelper.getBoundKeyOf(CafeteriaClient.fullbrightKey));
		context.waitTicks(2);
		check(!Modules.FULLBRIGHT.isEnabled(), "키가 겹친 상태에서 풀브라이트 키를 다시 눌러도 꺼지지 않았습니다");
		context.setScreen(() -> null);

		input.pressKey(KeyMappingHelper.getBoundKeyOf(CafeteriaClient.menuKey));
		context.waitTicks(3);
		context.waitForScreen(HudEditScreen.class);
		context.setScreen(() -> null);

		context.runOnClient(minecraft -> {
			minecraft.options.keyOtherPlayers.setKey(minecraft.options.keyOtherPlayers.getDefaultKey());
			minecraft.options.keyAdvancements.setKey(minecraft.options.keyAdvancements.getDefaultKey());
			KeyMapping.resetMapping();
		});
	}

	/** 메뉴 키를 누르면 HUD 배치 화면이 먼저 열리고, [설정]을 눌러야 모듈 목록이 열린다. */
	private static void openSettingsWithMenuKey(ClientGameTestContext context, TestInput input) {
		input.pressKey(CafeteriaClient.menuKey);
		context.waitForScreen(HudEditScreen.class);
		context.clickScreenButton("cafeteria.hud_edit.settings");
		context.waitForScreen(CafeteriaScreen.class);
	}

	private static void testScreens(ClientGameTestContext context, TestInput input) {
		input.pressKey(CafeteriaClient.menuKey);
		context.waitForScreen(HudEditScreen.class);
		context.takeScreenshot("menu-layout-first");
		// 배치 화면의 버튼은 화면 아래(핫바·체력)를 가리지 않도록 위쪽 절반에 있어야 한다.
		int[] settingsButton = context.computeOnClient(minecraft -> {
			String label = Component.translatable("cafeteria.hud_edit.settings").getString();

			for (var child : minecraft.gui.screen().children()) {
				if (child instanceof net.minecraft.client.gui.components.Button button && button.getMessage().getString().equals(label)) {
					return new int[] {button.getY(), button.getHeight(), minecraft.gui.screen().height};
				}
			}

			return null;
		});
		check(settingsButton != null && settingsButton[0] + settingsButton[1] < settingsButton[2] / 2, "배치 화면의 [설정] 버튼이 화면 아래쪽에 있습니다: " + Arrays.toString(settingsButton));
		context.clickScreenButton("cafeteria.hud_edit.settings");
		context.waitForScreen(CafeteriaScreen.class);
		context.takeScreenshot("menu-english");
		// 설정 화면의 [완료]는 배치 화면으로 돌아가고, 메뉴 키는 어느 화면에서든 전부 닫는다.
		context.clickScreenButton("gui.done");
		context.waitForScreen(HudEditScreen.class);
		context.clickScreenButton("cafeteria.hud_edit.settings");
		context.waitForScreen(CafeteriaScreen.class);
		input.pressKey(CafeteriaClient.menuKey);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		input.pressKey(CafeteriaClient.menuKey);
		context.waitForScreen(HudEditScreen.class);
		input.pressKey(CafeteriaClient.menuKey);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);

		// 주 사용 언어인 한국어로 바꿔서 글자가 깨지거나 넘치지 않는지 확인한다.
		context.runOnClient(minecraft -> {
			minecraft.options.languageCode = "ko_kr";
			minecraft.getLanguageManager().setSelected("ko_kr");
			minecraft.reloadResourcePacks();
		});
		context.waitTicks(5);
		context.waitFor(minecraft -> minecraft.gui.overlay() == null, 2400);
		context.waitTicks(10);

		// 한국어 번역 파일이 깨지면 바닐라는 경고만 남기고 파일 전체를 건너뛰어 모든 글자가 영어로 나온다 (1.8.3 에서 실제로 있었다).
		String[] translated = context.computeOnClient(minecraft -> new String[] {
			net.minecraft.client.resources.language.I18n.get("cafeteria.screen.tab.combat"),
			net.minecraft.client.resources.language.I18n.get("cafeteria.setting.zoom_speed.desc"),
			net.minecraft.client.resources.language.I18n.get("cafeteria.module.tab_ping")
		});
		check(translated[0].equals("전투") && translated[1].contains("부드러운 전환") && translated[2].equals("탭 핑 숫자"),
			"한국어 번역 파일을 읽지 못했습니다 (파일 문법 오류?): " + Arrays.toString(translated));
		openSettingsWithMenuKey(context, input);
		context.takeScreenshot("menu");

		// 목록이 화면보다 길므로 아래로 굴려서 마지막 카드(리치)까지 보이는지 확인한다.
		int last = Modules.ALL.size() - 1;
		int before = context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).cardY(last));
		context.runOnClient(minecraft -> minecraft.gui.screen().mouseScrolled(100, 100, 0, -50));
		int after = context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).cardY(last));
		int listTop = context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).listTop());
		int listBottom = context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).listBottom());
		check(after < before && after + 35 <= listBottom, "메뉴를 끝까지 내려도 마지막 카드가 보이지 않습니다: " + before + " → " + after);
		context.takeScreenshot("menu-scrolled");
		context.runOnClient(minecraft -> minecraft.gui.screen().mouseScrolled(100, 100, 0, 50));

		// 기능 묶음의 끝은 위 두 장 어디에도 찍히지 않는다. 기능 묶음의 마지막 카드가 목록 맨 아래에 닿을 만큼만 내려서 찍는다.
		// 내릴 거리를 그 카드의 위치에서 구하므로 카드가 늘어도 따라간다.
		int lastFeature = Modules.FEATURES.size() - 1;
		int hidden = context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).cardY(lastFeature));
		context.runOnClient(minecraft -> minecraft.gui.screen().mouseScrolled(100, 100, 0, -(hidden + 35 - listBottom) / (double) CafeteriaScreen.WHEEL_STEP));
		int shown = context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).cardY(lastFeature));
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 메뉴 — 기능 묶음 마지막 카드의 세로 위치 {} → {} (목록 {}~{})", hidden, shown, listTop, listBottom);
		check(hidden + 35 > listBottom && shown >= listTop && shown + 35 <= listBottom, "기능 묶음의 마지막 카드가 목록 안에 들어오지 않습니다: " + hidden + " → " + shown);
		context.takeScreenshot("menu-features-end");
		context.runOnClient(minecraft -> minecraft.gui.screen().mouseScrolled(100, 100, 0, 50));

		// 탭: 누르면 그 묶음의 모듈만 보이고, "전체"로 돌아오면 모든 모듈이 보인다.
		for (CafeteriaScreen.Tab tab : CafeteriaScreen.Tab.values()) {
			int[] center = context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).tabCenter(tab.ordinal()));
			context.runOnClient(minecraft -> minecraft.gui.screen().mouseClicked(mouse(center[0], center[1], InputConstants.MOUSE_BUTTON_LEFT), false));
			check(context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).tab()) == tab, tab + " 탭을 눌렀는데 바뀌지 않았습니다");
			int expected = tab.modules() == null ? Modules.ALL.size() : tab.modules().size();
			int count = context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).cardCount());
			check(count == expected, tab + " 탭의 카드 수가 다릅니다: " + count + " (기대 " + expected + ")");

			if (tab.modules() != null) {
				Module first = context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).cardModule(0));
				check(first == tab.modules().get(0), tab + " 탭의 첫 카드가 다릅니다: " + first.id());
			}

			if (tab == CafeteriaScreen.Tab.COMBAT) {
				context.takeScreenshot("menu-tab-combat");
			}
		}

		// 모든 모듈은 "전체" 말고도 꼭 한 탭에 들어 있다.
		for (Module module : Modules.ALL) {
			long tabs = Arrays.stream(CafeteriaScreen.Tab.values()).filter(tab -> tab.modules() != null && tab.modules().contains(module)).count();
			check(tabs == 1, module.id() + " 가 탭 " + tabs + "개에 들어 있습니다");
		}

		// 검색: 이름·설명·설정 이름에 검색어가 들어간 모듈만 보이고, 지우면 다시 탭대로다.
		int[] found = context.computeOnClient(minecraft -> {
			CafeteriaScreen screen = (CafeteriaScreen) minecraft.gui.screen();
			screen.setQuery("핑 숫자");
			int foodCount = screen.cardCount();
			boolean food = foodCount > 0 && screen.cardModule(0) == Modules.TAB_PING;
			screen.setQuery("전환 속도");
			boolean zoom = screen.cardCount() > 0 && screen.cardModule(0) == Modules.ZOOM;
			screen.setQuery("없는기능이름xyz");
			int none = screen.cardCount();
			return new int[] {foodCount, food ? 1 : 0, zoom ? 1 : 0, none};
		});
		check(found[0] == 1 && found[1] == 1, "\"핑 숫자\" 검색 결과가 다릅니다: " + found[0]);
		check(found[2] == 1, "설정 이름(전환 속도)으로 줌이 검색되지 않았습니다");
		check(found[3] == 0, "없는 이름인데 검색 결과가 나왔습니다");
		context.runOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).setQuery("핑"));
		context.takeScreenshot("menu-search");
		context.runOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).setQuery(""));
		int[] allTab = context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).tabCenter(0));
		context.runOnClient(minecraft -> minecraft.gui.screen().mouseClicked(mouse(allTab[0], allTab[1], InputConstants.MOUSE_BUTTON_LEFT), false));
		check(context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).tab()) == CafeteriaScreen.Tab.ALL, "전체 탭으로 돌아오지 않았습니다");

		// 첫 번째 카드(프리룩)의 위치와 스위치 위치
		int[] card = context.computeOnClient(minecraft -> {
			CafeteriaScreen screen = (CafeteriaScreen) minecraft.gui.screen();
			return new int[] {screen.cardX(0), screen.cardY(0), screen.switchCenterX(0)};
		});
		int switchX = card[2];
		int switchY = card[1] + 12;

		context.runOnClient(minecraft -> minecraft.gui.screen().mouseClicked(mouse(switchX, switchY, InputConstants.MOUSE_BUTTON_LEFT), false));
		check(!Modules.FREELOOK.isEnabled(), "스위치를 눌러도 프리룩이 꺼지지 않았습니다");
		context.runOnClient(minecraft -> minecraft.gui.screen().mouseClicked(mouse(switchX, switchY, InputConstants.MOUSE_BUTTON_LEFT), false));
		check(Modules.FREELOOK.isEnabled(), "스위치를 다시 눌러도 프리룩이 켜지지 않았습니다");

		context.runOnClient(minecraft -> minecraft.gui.screen().mouseClicked(mouse(card[0] + 20, card[1] + 28, InputConstants.MOUSE_BUTTON_LEFT), false));
		context.waitForScreen(ModuleSettingsScreen.class);
		context.takeScreenshot("settings-freelook");
		context.clickScreenButton("gui.done");
		context.waitForScreen(CafeteriaScreen.class);

		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.ZOOM));
		context.takeScreenshot("settings-zoom");
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.HITBOX));
		context.takeScreenshot("settings-hitbox");
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.KEYSTROKES));
		context.takeScreenshot("settings-keystrokes");
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.NO_FOG));
		context.takeScreenshot("settings-no-fog");
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.HEALTH_BAR));
		context.takeScreenshot("settings-health-bar");

		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
	}

	private static int[] position(ClientGameTestContext context, HudElement element) {
		return context.computeOnClient(minecraft -> new int[] {
			element.x(minecraft, minecraft.getWindow().getGuiScaledWidth()), element.y(minecraft, minecraft.getWindow().getGuiScaledHeight())
		});
	}

	/** 방향키 key 를 눌렀다 떼고 (shift 면 Shift 를 누른 채로, 틱은 보내지 않는다) 선택한 FPS 가 (dx, dy) 만큼 옮겨 갔는지 본다. */
	private static void checkArrowMove(ClientGameTestContext context, TestInput input, int key, boolean shift, int dx, int dy) {
		int[] before = position(context, Modules.FPS);

		if (shift) {
			input.holdShift();
		}

		// 26.3 의 TestInput 은 키 이벤트에 조합 키를 싣지 않으므로 (heldModifiers) 바닐라 KeyboardHandler 로 바로 보낸다. pressKeyWithModifiers 와 같고 틱만 보내지 않는다.
		context.runOnClient(minecraft -> {
			KeyEvent event = key(key, heldModifiers(minecraft));
			minecraft.keyboardHandler.keyPress(minecraft.getWindow().handle(), InputConstants.PRESS, event);
			minecraft.keyboardHandler.keyPress(minecraft.getWindow().handle(), InputConstants.RELEASE, event);
		});

		if (shift) {
			input.releaseShift();
		}

		int[] after = position(context, Modules.FPS);
		check(after[0] == before[0] + dx && after[1] == before[1] + dy,
			(shift ? "Shift+" : "") + "방향키로 " + Math.abs(dx + dy) + "픽셀 이동하지 않았습니다: " + Arrays.toString(before) + " → " + Arrays.toString(after));
	}

	/** HUD 위치 편집: 끌기, Shift 맞춤, 방향키 세밀 조정, 휠 크기 조절, 우클릭 설정. */
	private static void testHudEditor(ClientGameTestContext context, TestInput input) {
		context.runOnClient(minecraft -> {
			for (HudElement element : Modules.HUD) {
				// 인벤토리 HUD 는 기본으로 꺼져 있다. 아래 검사의 배치가 달라지지 않게 여기서도 켜지 않는다 (testInventoryHud 가 따로 본다).
				element.setEnabled(element != Modules.INVENTORY);
				element.resetPosition();
			}
		});
		context.setScreen(() -> new HudEditScreen(null));
		// 편집 화면에서는 비어 있는 요소(콤보, 리치, 포션)도 예시 내용으로 보여야 한다.
		check(context.computeOnClient(minecraft -> Modules.COMBO.hasContent(minecraft) || HudElement.isEditing()), "편집 화면에서 편집 상태가 켜지지 않았습니다");
		context.takeScreenshot("hud-edit");

		int screenWidth = context.computeOnClient(minecraft -> minecraft.gui.screen().width);
		int screenHeight = context.computeOnClient(minecraft -> minecraft.gui.screen().height);
		int fpsWidth = context.computeOnClient(Modules.FPS::width);
		int fpsHeight = context.computeOnClient(Modules.FPS::height);

		// 1) 그냥 끌면 놓은 자리에 그대로 간다.
		int[] start = position(context, Modules.FPS);
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(start[0] + 3, start[1] + 3, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseDragged(mouse(203, 83, InputConstants.MOUSE_BUTTON_LEFT), 0, 0);
			minecraft.gui.screen().mouseReleased(mouse(203, 83, InputConstants.MOUSE_BUTTON_LEFT));
		});
		int[] moved = position(context, Modules.FPS);
		check(moved[0] == 200 && moved[1] == 80, "HUD 드래그 위치가 다릅니다: " + moved[0] + ", " + moved[1]);

		// 2) 방향키: 1픽셀, Shift 와 함께면 10픽셀.
		//    FPS 상자의 폭은 글자의 자릿수를 따라 바뀌고(Sodium 에서는 FPS 가 100 언저리라 99 ↔ 100 이 잦다), 위치는 (화면 − 폭)에 대한 비율로 저장되므로
		//    폭이 바뀌면 그려지는 x 도 몇 픽셀 옮겨 간다. 그래서 키마다 누르기 직전과 직후의 자리를 틱을 보내지 않고 잰다 (그 사이에는 FPS 가 바뀌지 않는다).
		checkArrowMove(context, input, InputConstants.KEY_RIGHT, false, 1, 0);
		checkArrowMove(context, input, InputConstants.KEY_DOWN, false, 0, 1);
		checkArrowMove(context, input, InputConstants.KEY_LEFT, true, -10, 0);
		checkArrowMove(context, input, InputConstants.KEY_UP, true, 0, -10);
		int[] jumped = position(context, Modules.FPS);

		// 맞춤 검사는 가장 가까운 안내선에 붙는지를 보는 것이라, 기준이 분명하도록 FPS 와 CPS 만 남긴다.
		// CPS 는 화면 가운데 안내선과 헷갈리지 않는 곳(왼쪽 위)에 고정해 둔다. 기본 위치는 미니맵 모드 유무에 따라 달라진다.
		context.runOnClient(minecraft -> {
			for (HudElement element : Modules.HUD) {
				element.setEnabled(element == Modules.FPS || element == Modules.CPS);
			}

			// 채팅 검색칸도 켜져 있으면 배치 화면에 나와서 안내선이 된다. 이 검사 동안 끈다.
			Modules.CHAT_SEARCH.setEnabled(false);
			Modules.CPS.setPosition(minecraft, 20, 30, minecraft.gui.screen().width, minecraft.gui.screen().height);
		});

		// 3) Shift 없이 화면 가운데 근처로 끌면 붙지 않는다.
		//    (191, 71) 언저리의 FPS 는 배치 화면의 [설정] 버튼(y 63~83)에 걸쳐 버튼 밖으로 아래 2픽셀만 나와 있다. 버튼 밖에 잡을 곳이 없는 요소는
		//    버튼보다 먼저 잡혀야 한다 (HudEditScreen.aboveButtons). 그래서 버튼 위를 눌러도 FPS 가 끌린다.
		int centerX = (int) Math.round(screenWidth / 2.0 - fpsWidth / 2.0);
		int centerY = (int) Math.round(screenHeight / 2.0 - fpsHeight / 2.0);
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(jumped[0] + 3, jumped[1] + 3, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseDragged(mouse(centerX + 4 + 3, centerY - 4 + 3, InputConstants.MOUSE_BUTTON_LEFT), 0, 0);
			minecraft.gui.screen().mouseReleased(mouse(centerX + 4 + 3, centerY - 4 + 3, InputConstants.MOUSE_BUTTON_LEFT));
		});
		int[] free = position(context, Modules.FPS);
		check(free[0] == centerX + 4 && free[1] == centerY - 4, "Shift 를 누르지 않았는데 위치가 바뀌었습니다: " + free[0] + ", " + free[1]);

		// 4) Shift 를 누른 채 끌면 화면 가운데 안내선에 붙는다.
		input.holdShift();
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(free[0] + 3, free[1] + 3, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseDragged(mouse(free[0] + 3 - 1, free[1] + 3 + 1, InputConstants.MOUSE_BUTTON_LEFT), 0, 0);
		});
		context.takeScreenshot("hud-edit-snap-center");
		context.runOnClient(minecraft -> minecraft.gui.screen().mouseReleased(mouse(free[0] + 2, free[1] + 4, InputConstants.MOUSE_BUTTON_LEFT)));
		int[] snapped = position(context, Modules.FPS);
		// 가운데 자리는 지금 폭으로 센다: 처음 잰 폭과 달라졌을 수 있다 (2번 참고. 위의 스크린샷을 찍는 동안에도 FPS 가 바뀐다).
		int snappedCenterX = context.computeOnClient(minecraft -> (int) Math.round(screenWidth / 2.0 - Modules.FPS.width(minecraft) / 2.0));
		check(snapped[0] == snappedCenterX && snapped[1] == centerY, "화면 가운데에 붙지 않았습니다: " + snapped[0] + ", " + snapped[1] + " (기대 " + snappedCenterX + ", " + centerY + ")");

		// 5) Shift 를 누른 채 다른 요소(CPS) 바로 아래 근처로 끌면 그 요소의 아래쪽에 붙는다.
		// 가로는 CPS 의 왼쪽 가장자리에 그대로 둔다: 상자 폭이 글자에 맞춰 바뀌므로 가로로 비켜 두면 다른 요소의 가장자리가 더 가까울 수 있다
		// (가로로 붙는 것은 4번이 확인한다).
		int[] cps = position(context, Modules.CPS);
		int cpsHeight = context.computeOnClient(Modules.CPS::height);
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(snapped[0] + 3, snapped[1] + 3, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseDragged(mouse(cps[0] + 3, cps[1] + cpsHeight + 5 + 3, InputConstants.MOUSE_BUTTON_LEFT), 0, 0);
			minecraft.gui.screen().mouseReleased(mouse(cps[0] + 3, cps[1] + cpsHeight + 5 + 3, InputConstants.MOUSE_BUTTON_LEFT));
		});
		input.releaseShift();
		int[] aligned = position(context, Modules.FPS);
		check(aligned[0] == cps[0] && aligned[1] == cps[1] + cpsHeight, "다른 요소에 맞춰 붙지 않았습니다: " + aligned[0] + ", " + aligned[1]);

		// 6) 화면 밖으로 끌어도 화면 안에 머문다.
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(aligned[0] + 3, aligned[1] + 3, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseDragged(mouse(-500, 9999, InputConstants.MOUSE_BUTTON_LEFT), 0, 0);
			minecraft.gui.screen().mouseReleased(mouse(-500, 9999, InputConstants.MOUSE_BUTTON_LEFT));
		});
		int[] clamped = position(context, Modules.FPS);
		check(clamped[0] == 0 && clamped[1] == screenHeight - fpsHeight, "화면 밖으로 나갔습니다: " + clamped[0] + ", " + clamped[1]);

		// 7) 휠: 크기 조절 (왼쪽 위 모서리는 제자리).
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(clamped[0] + 3, clamped[1] + 3, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseDragged(mouse(150 + 3, 60 + 3, InputConstants.MOUSE_BUTTON_LEFT), 0, 0);
			minecraft.gui.screen().mouseReleased(mouse(150 + 3, 60 + 3, InputConstants.MOUSE_BUTTON_LEFT));
			minecraft.gui.screen().mouseScrolled(153, 63, 0, 1);
			minecraft.gui.screen().mouseScrolled(153, 63, 0, 1);
		});
		check(near(Modules.FPS.scale.get(), 1.2), "휠로 크기가 바뀌지 않았습니다: " + Modules.FPS.scale.get());
		int[] scaled = position(context, Modules.FPS);
		check(scaled[0] == 150 && scaled[1] == 60, "크기를 바꾸면서 위치가 움직였습니다: " + scaled[0] + ", " + scaled[1]);
		check(context.computeOnClient(Modules.FPS::width) > fpsWidth, "크기를 키웠는데 폭이 그대로입니다");
		context.takeScreenshot("hud-edit-selected-scaled");

		// 8) 우클릭: 그 요소의 설정 화면이 열리고, 완료하면 편집 화면으로 돌아온다.
		context.runOnClient(minecraft -> minecraft.gui.screen().mouseClicked(mouse(153, 63, InputConstants.MOUSE_BUTTON_RIGHT), false));
		context.waitForScreen(ModuleSettingsScreen.class);
		context.clickScreenButton("gui.done");
		context.waitForScreen(HudEditScreen.class);

		// 9) 개별 초기화: 요소를 우클릭한 설정 화면의 "위치 초기화"는 그 요소만 기본 위치로 돌리고 크기는 그대로다. R 키도 같다.
		context.runOnClient(minecraft -> ((HudEditScreen) minecraft.gui.screen()).clearSelection());
		int[] cpsMoved = position(context, Modules.CPS);
		context.runOnClient(minecraft -> minecraft.gui.screen().mouseClicked(mouse(153, 63, InputConstants.MOUSE_BUTTON_RIGHT), false));
		context.waitForScreen(ModuleSettingsScreen.class);
		context.takeScreenshot("hud-element-settings-reset");
		context.clickScreenButton("cafeteria.action.hud_reset_position");
		context.clickScreenButton("gui.done");
		context.waitForScreen(HudEditScreen.class);
		int[] fpsReset = position(context, Modules.FPS);
		// 크기(1.2배)가 그대로라 기본 위치의 좌표도 처음(start)과 다를 수 있다. 다시 초기화해도 그 자리인지로 확인한다.
		context.runOnClient(minecraft -> Modules.FPS.resetPosition());
		check(java.util.Arrays.equals(position(context, Modules.FPS), fpsReset), "선택 위치 초기화 후 FPS 가 기본 위치가 아닙니다: " + fpsReset[0] + ", " + fpsReset[1]);
		check(fpsReset[0] != 150 || fpsReset[1] != 60, "선택 위치 초기화를 눌렀는데 FPS 가 그대로입니다");
		check(java.util.Arrays.equals(position(context, Modules.CPS), cpsMoved), "선택하지 않은 CPS 까지 초기화됐습니다");
		check(near(Modules.FPS.scale.get(), 1.2), "위치 초기화가 크기까지 바꿨습니다: " + Modules.FPS.scale.get());
		context.runOnClient(minecraft -> {
			((HudEditScreen) minecraft.gui.screen()).clearSelection();
			minecraft.gui.screen().mouseClicked(mouse(cpsMoved[0] + 3, cpsMoved[1] + 3, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseReleased(mouse(cpsMoved[0] + 3, cpsMoved[1] + 3, InputConstants.MOUSE_BUTTON_LEFT));
		});
		check(selection(context).equals(Set.of(Modules.CPS)), "CPS 만 선택되지 않았습니다: " + names(selection(context)));
		input.pressKey(InputConstants.KEY_R);
		int[] cpsReset = position(context, Modules.CPS);
		check(!java.util.Arrays.equals(cpsReset, cpsMoved), "R 키로 CPS 위치가 초기화되지 않았습니다");
		context.runOnClient(minecraft -> Modules.CPS.resetPosition());
		check(java.util.Arrays.equals(position(context, Modules.CPS), cpsReset), "R 키로 돌아간 자리가 CPS 기본 위치가 아닙니다");

		clickResetAll(context);
		context.runOnClient(minecraft -> Modules.FPS.scale.reset());
		int[] reset = position(context, Modules.FPS);
		check(reset[0] == start[0] && reset[1] == start[1], "위치 초기화 후 원래 자리가 아닙니다: " + reset[0] + ", " + reset[1]);
		context.clickScreenButton("gui.done");
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		check(!context.computeOnClient(minecraft -> HudElement.isEditing()), "편집 화면을 닫았는데 편집 상태가 남아 있습니다");

		// 기본 상태로 되돌린다.
		context.runOnClient(minecraft -> {
			for (HudElement element : Modules.HUD) {
				element.setEnabled(defaultHudEnabled(element));
			}

			Modules.CHAT_SEARCH.setEnabled(true);
		});
	}

	/**
	 * 실제 마우스 우클릭: 화면에 직접 부르지 않고 TestInput 으로 창에 누른다. 26.3 의 버튼 번호는 SDL 값(오른쪽 3)이라 1.21.4 의 GLFW 번호(오른쪽 1)가
	 * 남아 있으면 다른 버튼으로 읽힌다. HUD 배치 화면에서 요소를 우클릭하면 그 요소의 설정 화면이 열리고 (testHudEditor 의 8번과 같은 결과),
	 * 게임 중에 누른 우클릭은 CPS 의 오른쪽으로만 센다.
	 */
	private static void testRightClickRealInput(ClientGameTestContext context, TestInput input) {
		List<HudElement> wasEnabled = context.computeOnClient(minecraft -> Modules.HUD.stream().filter(HudElement::isEnabled).toList());
		context.runOnClient(minecraft -> {
			Modules.FPS.setEnabled(true);
			Modules.FPS.resetPosition();
		});
		context.setScreen(() -> new HudEditScreen(null));
		context.waitTicks(2);
		// FPS 요소의 가운데. 창 픽셀 = GUI 좌표 × GUI 배율.
		double[] center = context.computeOnClient(minecraft -> {
			int width = minecraft.getWindow().getGuiScaledWidth();
			int height = minecraft.getWindow().getGuiScaledHeight();
			double scale = minecraft.getWindow().getGuiScale();
			return new double[] {(Modules.FPS.x(minecraft, width) + Modules.FPS.width(minecraft) / 2.0) * scale, (Modules.FPS.y(minecraft, height) + Modules.FPS.height(minecraft) / 2.0) * scale};
		});
		input.setCursorPos(center[0], center[1]);
		input.pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		context.waitForScreen(ModuleSettingsScreen.class);
		check(context.computeOnClient(minecraft -> fieldOfType(minecraft.gui.screen(), Module.class) == Modules.FPS), "FPS 요소를 실제 마우스로 우클릭했는데 FPS 의 설정 화면이 열리지 않았습니다");
		context.clickScreenButton("gui.done");
		context.waitForScreen(HudEditScreen.class);
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		context.runOnClient(minecraft -> Modules.HUD.forEach(element -> element.setEnabled(wasEnabled.contains(element))));

		// 게임 중 우클릭 다섯 번 (1초 안에). 앞에서 센 클릭이 1초 창에서 빠진 뒤에 누른다.
		// 고개를 들어 하늘을 보고 누른다: 앞에 선 주민이나 블록을 누르면 상호작용이 일어나 뒤 검사의 장면이 바뀔 수 있다.
		context.waitFor(minecraft -> ClickTracker.cps(ClickTracker.LEFT) == 0 && ClickTracker.cps(ClickTracker.RIGHT) == 0, 100);
		int leftBefore = context.computeOnClient(minecraft -> ClickTracker.cps(ClickTracker.LEFT));
		float pitch = context.computeOnClient(minecraft -> {
			float before = minecraft.player.getXRot();
			minecraft.player.setXRot(-90.0F);
			return before;
		});

		for (int i = 0; i < 5; i++) {
			input.pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		}

		int[] cps = context.computeOnClient(minecraft -> new int[] {ClickTracker.cps(ClickTracker.RIGHT), ClickTracker.cps(ClickTracker.LEFT)});
		context.runOnClient(minecraft -> minecraft.player.setXRot(pitch));
		check(cps[0] == 5, "게임 중 실제 마우스로 우클릭을 다섯 번 눌렀는데 오른쪽 CPS 가 5 가 아닙니다: " + cps[0]);
		check(cps[1] == leftBefore, "우클릭을 눌렀는데 왼쪽 CPS 가 바뀌었습니다: " + leftBefore + " → " + cps[1]);
	}

	/** HUD 위치 편집: 꼭짓점 손잡이를 끌어 크기를 1% 단위로 바꾼다. 반대쪽 꼭짓점은 제자리에 있다. */
	private static void testHudResizeHandles(ClientGameTestContext context) {
		// 배율 계산: 고정된 꼭짓점에서의 가로·세로 거리 중 큰 쪽 비율을 따르고, 화면 여유와 범위를 넘지 않는다.
		check(exactly(HudEditScreen.resizeScale(30, 5, 20, 10, 1000, 1000, 0.5, 2.0), 1.5), "가로가 더 긴 끌기의 배율이 다릅니다");
		check(exactly(HudEditScreen.resizeScale(1, 1, 20, 10, 1000, 1000, 0.5, 2.0), 0.5), "최소 배율 아래로 내려갔습니다");
		check(exactly(HudEditScreen.resizeScale(500, 500, 20, 10, 1000, 1000, 0.5, 2.0), 2.0), "최대 배율을 넘었습니다");
		check(exactly(HudEditScreen.resizeScale(500, 500, 20, 10, 30, 1000, 0.5, 2.0), 1.5), "화면 여유보다 크게 커졌습니다");
		check(exactly(HudEditScreen.resizeScale(-40, -40, 20, 10, 1000, 1000, 0.5, 2.0), 0.5), "꼭짓점을 넘겨 끌었을 때 최소 배율이 아닙니다");

		context.setScreen(() -> new HudEditScreen(null));
		context.runOnClient(minecraft -> {
			for (HudElement element : Modules.HUD) {
				element.setEnabled(element == Modules.FPS || element == Modules.CPS);
				element.scale.reset();
			}

			Modules.FPS.setPosition(minecraft, 100, 100, minecraft.gui.screen().width, minecraft.gui.screen().height);
			Modules.CPS.setPosition(minecraft, 300, 150, minecraft.gui.screen().width, minecraft.gui.screen().height);
		});
		int screenWidth = context.computeOnClient(minecraft -> minecraft.gui.screen().width);
		int screenHeight = context.computeOnClient(minecraft -> minecraft.gui.screen().height);
		int w = context.computeOnClient(Modules.FPS::width);
		int h = context.computeOnClient(Modules.FPS::height);

		// 1) 오른쪽 아래 손잡이를 1.37배 자리로 끈다: 배율이 1% 단위로 따라오고 왼쪽 위는 제자리.
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(100 + w, 100 + h, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseDragged(mouse(100 + w * 1.37, 100 + h * 1.37, InputConstants.MOUSE_BUTTON_LEFT), 0, 0);
		});
		check(context.computeOnClient(minecraft -> ((HudEditScreen) minecraft.gui.screen()).isResizing()), "손잡이를 끄는 중인데 크기 조절 상태가 아닙니다");
		// 왼쪽 위 자리는 끈 그 틱에, 스크린샷 바로 전에 잰다 (찍힌 그림과 같은 자리다). FPS 상자의 폭은 글자의 자릿수를 따라 바뀌고 그려지는 x 도 따라 움직이는데
		// (testHudEditor 2), 26.3 의 takeScreenshot 은 찍는 동안 틱을 보내서 놓은 뒤에 재면 FPS 가 바뀐 뒤일 수 있다. 놓기(mouseReleased)는 자리를 바꾸지 않는다.
		int[] grownAt = position(context, Modules.FPS);
		context.takeScreenshot("hud-edit-resize-handle");
		context.runOnClient(minecraft -> minecraft.gui.screen().mouseReleased(mouse(100 + w * 1.37, 100 + h * 1.37, InputConstants.MOUSE_BUTTON_LEFT)));
		check(!context.computeOnClient(minecraft -> ((HudEditScreen) minecraft.gui.screen()).isResizing()), "손잡이를 놓았는데 크기 조절 상태가 남았습니다");
		double grown = Modules.FPS.scale.get();
		check(Math.abs(grown - 1.37) < 0.011, "꼭짓점을 끈 만큼 커지지 않았습니다: " + grown);
		check(Math.abs(grown * 100 - Math.round(grown * 100)) < 1.0e-6, "크기가 1% 단위가 아닙니다: " + grown);
		check(grownAt[0] == 100 && grownAt[1] == 100, "오른쪽 아래를 끌었는데 왼쪽 위가 움직였습니다: " + grownAt[0] + ", " + grownAt[1]);

		// 2) 왼쪽 위 손잡이를 안쪽으로 끈다: 작아지고 오른쪽 아래는 제자리.
		//    잡을 왼쪽 위와 제자리여야 할 오른쪽 아래는 지금 자리로 센다 (FPS 가 그대로면 왼쪽 위는 (100, 100)). 26.3 은 1) 의 스크린샷을 찍는 동안
		//    틱이 지나서, 그사이 FPS 의 자릿수가 바뀌었으면 왼쪽 위가 조금 움직였을 수 있다 (testHudEditor 2).
		int[] corner = position(context, Modules.FPS);
		int right = corner[0] + context.computeOnClient(Modules.FPS::width);
		int bottom = corner[1] + context.computeOnClient(Modules.FPS::height);
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(corner[0], corner[1], InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseDragged(mouse(corner[0] + w * 0.2, corner[1] + h * 0.2, InputConstants.MOUSE_BUTTON_LEFT), 0, 0);
			minecraft.gui.screen().mouseReleased(mouse(corner[0] + w * 0.2, corner[1] + h * 0.2, InputConstants.MOUSE_BUTTON_LEFT));
		});
		double shrunk = Modules.FPS.scale.get();
		check(shrunk < grown - 0.1, "왼쪽 위를 안쪽으로 끌었는데 작아지지 않았습니다: " + shrunk);
		int[] shrunkAt = position(context, Modules.FPS);
		int shrunkRight = shrunkAt[0] + context.computeOnClient(Modules.FPS::width);
		int shrunkBottom = shrunkAt[1] + context.computeOnClient(Modules.FPS::height);
		check(Math.abs(shrunkRight - right) <= 1 && Math.abs(shrunkBottom - bottom) <= 1,
			"왼쪽 위를 끌었는데 오른쪽 아래가 움직였습니다: " + shrunkRight + ", " + shrunkBottom + " (기대 " + right + ", " + bottom + ")");

		// 3) 화면 밖까지 끌어도 범위(50~200%)와 화면 안에 머문다.
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(shrunkRight, shrunkBottom, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseDragged(mouse(9999, 9999, InputConstants.MOUSE_BUTTON_LEFT), 0, 0);
			minecraft.gui.screen().mouseReleased(mouse(9999, 9999, InputConstants.MOUSE_BUTTON_LEFT));
		});
		double largest = Modules.FPS.scale.get();
		int[] largestAt = position(context, Modules.FPS);
		int largestWidth = context.computeOnClient(Modules.FPS::width);
		int largestHeight = context.computeOnClient(Modules.FPS::height);
		check(largest <= 2.0 + 1.0e-9, "최대 크기를 넘었습니다: " + largest);
		check(largestAt[0] == shrunkAt[0] && largestAt[1] == shrunkAt[1], "끝까지 키웠는데 왼쪽 위가 움직였습니다");
		check(largestAt[0] + largestWidth <= screenWidth && largestAt[1] + largestHeight <= screenHeight, "끌어서 화면 밖으로 커졌습니다");

		if ((screenWidth - shrunkAt[0]) >= w * 2 && (screenHeight - shrunkAt[1]) >= h * 2) {
			check(exactly(largest, 2.0), "자리가 넉넉한데 최대 크기까지 커지지 않았습니다: " + largest);
		}

		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(largestAt[0] + largestWidth, largestAt[1] + largestHeight, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseDragged(mouse(-500, -500, InputConstants.MOUSE_BUTTON_LEFT), 0, 0);
			minecraft.gui.screen().mouseReleased(mouse(-500, -500, InputConstants.MOUSE_BUTTON_LEFT));
		});
		check(exactly(Modules.FPS.scale.get(), 0.5), "끝까지 줄였는데 최소 크기가 아닙니다: " + Modules.FPS.scale.get());

		// 4) 손잡이가 아닌 가운데를 끌면 예전처럼 이동하고 크기는 그대로다.
		context.runOnClient(minecraft -> {
			Modules.FPS.scale.reset();
			Modules.FPS.setPosition(minecraft, 100, 100, minecraft.gui.screen().width, minecraft.gui.screen().height);
			minecraft.gui.screen().mouseClicked(mouse(100 + w / 2.0, 100 + h / 2.0, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseDragged(mouse(130 + w / 2.0, 120 + h / 2.0, InputConstants.MOUSE_BUTTON_LEFT), 0, 0);
			minecraft.gui.screen().mouseReleased(mouse(130 + w / 2.0, 120 + h / 2.0, InputConstants.MOUSE_BUTTON_LEFT));
		});
		int[] dragged = position(context, Modules.FPS);
		check(dragged[0] == 130 && dragged[1] == 120, "가운데를 끌었는데 이동하지 않았습니다: " + dragged[0] + ", " + dragged[1]);
		check(exactly(Modules.FPS.scale.get(), 1.0), "가운데를 끌었는데 크기가 바뀌었습니다: " + Modules.FPS.scale.get());

		// 5) 여러 개를 선택한 상태에서 손잡이를 끌면 잡은 요소만 바뀌고 선택은 그대로다.
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(90, 90, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseDragged(mouse(380, 200, InputConstants.MOUSE_BUTTON_LEFT), 0, 0);
			minecraft.gui.screen().mouseReleased(mouse(380, 200, InputConstants.MOUSE_BUTTON_LEFT));
		});
		check(selection(context).equals(Set.of(Modules.FPS, Modules.CPS)), "박스 선택 결과가 다릅니다: " + names(selection(context)));
		// 손잡이 자리와 1.5배 자리는 지금 크기로 센다. 26.3 은 1) 의 스크린샷을 찍는 동안 틱이 지나서 FPS 의 폭이 처음 잰 w 와 다를 수 있다 (testHudEditor 2).
		int[] size = context.computeOnClient(minecraft -> new int[] {Modules.FPS.width(minecraft), Modules.FPS.height(minecraft)});
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(130 + size[0], 120 + size[1], InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseDragged(mouse(130 + size[0] * 1.5, 120 + size[1] * 1.5, InputConstants.MOUSE_BUTTON_LEFT), 0, 0);
			minecraft.gui.screen().mouseReleased(mouse(130 + size[0] * 1.5, 120 + size[1] * 1.5, InputConstants.MOUSE_BUTTON_LEFT));
		});
		check(Math.abs(Modules.FPS.scale.get() - 1.5) < 0.011, "선택 묶음 안의 요소가 손잡이로 커지지 않았습니다: " + Modules.FPS.scale.get());
		check(exactly(Modules.CPS.scale.get(), 1.0), "잡지 않은 요소의 크기가 바뀌었습니다: " + Modules.CPS.scale.get());
		int[] other = position(context, Modules.CPS);
		check(other[0] == 300 && other[1] == 150, "잡지 않은 요소가 움직였습니다: " + other[0] + ", " + other[1]);
		check(selection(context).size() == 2, "손잡이를 끈 뒤에 선택이 바뀌었습니다: " + names(selection(context)));

		// 6) 설정 화면에 보이는 값은 소수 둘째 자리까지.
		context.runOnClient(minecraft -> Modules.FPS.scale.set(1.25));
		check(Modules.FPS.scale.format().equals("125%"), "크기 표시가 다릅니다: " + Modules.FPS.scale.format());

		context.runOnClient(minecraft -> {
			Modules.FPS.scale.reset();
			Modules.CPS.scale.reset();
		});
		clickResetAll(context);
		context.clickScreenButton("gui.done");
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		// 기본 상태로 되돌린다.
		context.runOnClient(minecraft -> {
			for (HudElement element : Modules.HUD) {
				element.setEnabled(defaultHudEnabled(element));
			}
		});
	}

	/**
	 * 스크린샷에서 표시 색(밝은 청록, 채팅 색 이름으로 aqua)인 픽셀의 개수와 영역(왼쪽, 위, 오른쪽, 아래)을 GUI 좌표로 돌려준다.
	 * 바닐라가 그리는 타이틀·스코어보드·보스바·채팅이 실제로 어디에 얼마나 크게 그려졌는지 재는 데 쓴다.
	 */
	private static double[] markerBounds(ClientGameTestContext context, String name) {
		BufferedImage image = readImage(context.takeScreenshot(name));
		double scale = context.computeOnClient(minecraft -> minecraft.getWindow().getGuiScale());
		int count = 0;
		int left = Integer.MAX_VALUE;
		int top = Integer.MAX_VALUE;
		int right = -1;
		int bottom = -1;

		for (int y = 0; y < image.getHeight(); y++) {
			for (int x = 0; x < image.getWidth(); x++) {
				int rgb = image.getRGB(x, y);

				if ((rgb >> 16 & 0xFF) < 130 && (rgb >> 8 & 0xFF) > 200 && (rgb & 0xFF) > 200) {
					count++;
					left = Math.min(left, x);
					top = Math.min(top, y);
					right = Math.max(right, x);
					bottom = Math.max(bottom, y);
				}
			}
		}

		if (count == 0) {
			return new double[] {0, 0, 0, 0, 0};
		}

		return new double[] {count, left / scale, top / scale, (right + 1) / scale, (bottom + 1) / scale};
	}

	/** 요소가 차지하는 상자 (x, y, 너비, 높이). */
	private static int[] elementBox(ClientGameTestContext context, HudElement element) {
		return context.computeOnClient(minecraft -> {
			int width = minecraft.getWindow().getGuiScaledWidth();
			int height = minecraft.getWindow().getGuiScaledHeight();
			return new int[] {element.x(minecraft, width), element.y(minecraft, height), element.width(minecraft), element.height(minecraft)};
		});
	}

	/** 잰 영역이 요소의 상자 안에 있는지 (1픽셀까지는 반올림 차이로 본다). */
	private static boolean inside(double[] bounds, int[] box) {
		return bounds[0] > 0 && bounds[1] >= box[0] - 1 && bounds[2] >= box[1] - 1 && bounds[3] <= box[0] + box[2] + 1 && bounds[4] <= box[1] + box[3] + 1;
	}

	private static String describe(double[] bounds) {
		return java.util.Arrays.toString(bounds);
	}

	/** 스크린샷에서 GUI 좌표 (x, y) 둘레 3x3 픽셀의 평균 밝기 (0~255). */
	private static double brightnessAt(ClientGameTestContext context, BufferedImage image, double x, double y) {
		double scale = context.computeOnClient(minecraft -> minecraft.getWindow().getGuiScale());
		int centerX = (int) Math.round(x * scale);
		int centerY = (int) Math.round(y * scale);
		double sum = 0;

		for (int dy = -1; dy <= 1; dy++) {
			for (int dx = -1; dx <= 1; dx++) {
				sum += luminance(image.getRGB(MathUtil.clamp(centerX + dx, 0, image.getWidth() - 1), MathUtil.clamp(centerY + dy, 0, image.getHeight() - 1)));
			}
		}

		return sum / 9;
	}

	/** 스크린샷의 상자 안에서 흰색에 가까운 픽셀 수. 편집 화면의 예시 글자(흰색)가 그려졌는지 볼 때 쓴다. */
	private static int whitePixels(ClientGameTestContext context, BufferedImage image, int[] box) {
		int scale = context.computeOnClient(minecraft -> (int) minecraft.getWindow().getGuiScale());
		int count = 0;

		for (int y = Math.max(0, box[1] * scale); y < Math.min(image.getHeight(), (box[1] + box[3]) * scale); y++) {
			for (int x = Math.max(0, box[0] * scale); x < Math.min(image.getWidth(), (box[0] + box[2]) * scale); x++) {
				int rgb = image.getRGB(x, y);

				if ((rgb >> 16 & 0xFF) > 235 && (rgb >> 8 & 0xFF) > 235 && (rgb & 0xFF) > 235) {
					count++;
				}
			}
		}

		return count;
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
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		context.waitTicks(3);
		BufferedImage plain = readImage(context.takeScreenshot("title-no-sample"));
		int sampleWhite = whitePixels(context, editing, sampleBox);
		int plainWhite = whitePixels(context, plain, sampleBox);
		check(sampleWhite > plainWhite + 200, "편집 화면에 타이틀 예시가 보이지 않습니다: " + plainWhite + " → " + sampleWhite + "픽셀");
	}

	/**
	 * 스코어보드(화면 오른쪽): 기본 상태는 바닐라와 같고, 크기만 바꾸면 오른쪽 끝에 붙어 있으며,
	 * 편집 화면에서 꼭짓점을 끌면 반대쪽 꼭짓점이 제자리에 있고 그때부터 옮긴 것으로 기억한다.
	 */
	private static void testScoreboardPlacement(ClientGameTestContext context, TestServerContext server) {
		check(Modules.SCOREBOARD.isEnabled(), "스코어보드 요소는 기본으로 켜져 있어야 합니다");
		int width = context.computeOnClient(minecraft -> minecraft.getWindow().getGuiScaledWidth());
		int height = context.computeOnClient(minecraft -> minecraft.getWindow().getGuiScaledHeight());
		// 오른쪽에 겹쳐 그려지는 HUD(갑옷 등)가 섞이지 않게 이 검사 동안에는 스코어보드 요소만 켜 둔다.
		context.runOnClient(minecraft -> {
			for (HudElement element : Modules.HUD) {
				element.setEnabled(element == Modules.SCOREBOARD);
			}
		});
		context.waitTicks(3);
		check(markerBounds(context, "scoreboard-none")[0] == 0, "배경에 표시 색과 같은 픽셀이 있어서 잴 수 없습니다");
		server.runCommand("scoreboard objectives add cafe dummy {\"text\":\"███\",\"color\":\"aqua\"}");
		server.runCommand("scoreboard objectives setdisplay sidebar cafe");
		server.runCommand("scoreboard players set Alpha cafe 3");
		server.runCommand("scoreboard players set Beta cafe 2");
		context.waitTicks(10);

		// 1) 기본 상태는 요소를 끈 것(바닐라 그대로)과 같고, 화면 오른쪽 끝에 있다.
		context.runOnClient(minecraft -> Modules.SCOREBOARD.setEnabled(false));
		context.waitTicks(3);
		double[] vanilla = markerBounds(context, "scoreboard-vanilla");
		check(vanilla[0] > 50, "스코어보드가 화면에 보이지 않습니다: " + describe(vanilla));
		context.runOnClient(minecraft -> Modules.SCOREBOARD.setEnabled(true));
		context.waitTicks(3);
		double[] normal = markerBounds(context, "scoreboard-default");
		check(java.util.Arrays.equals(normal, vanilla), "기본 상태의 스코어보드가 바닐라와 다르게 그려졌습니다: " + describe(vanilla) + " → " + describe(normal));
		check(width - normal[3] <= 40, "스코어보드가 화면 오른쪽 끝에 있지 않습니다: " + describe(normal));
		check(context.computeOnClient(Modules.SCOREBOARD::isLive), "화면에 뜬 스코어보드를 요소가 알지 못합니다");
		int[] normalBox = elementBox(context, Modules.SCOREBOARD);
		check(inside(normal, normalBox), "스코어보드가 요소 상자 밖에 그려졌습니다: " + describe(normal) + " / 상자 " + java.util.Arrays.toString(normalBox));
		// 제목 줄(9) + 점수 두 줄(18) + 위아래 여백(1)
		check(normalBox[3] == 28 && normalBox[0] + normalBox[2] == width - 1, "스코어보드 상자가 바닐라 배치와 다릅니다: " + java.util.Arrays.toString(normalBox));

		// 2) 옮기지 않고 크기만 바꾸면(휠과 같은 경로) 오른쪽 끝에 붙은 채로 커진다.
		context.runOnClient(minecraft -> Modules.SCOREBOARD.rescale(minecraft, 1.5, width, height));
		context.waitTicks(3);
		double[] grown = markerBounds(context, "scoreboard-grown");
		int[] grownBox = elementBox(context, Modules.SCOREBOARD);
		check(!Modules.SCOREBOARD.isMoved(), "크기만 바꿨는데 옮긴 것으로 처리됐습니다");
		check(grownBox[0] + grownBox[2] >= width - 3 && grownBox[0] + grownBox[2] <= width, "크기를 키운 스코어보드가 오른쪽 끝에서 떨어졌습니다: " + java.util.Arrays.toString(grownBox));
		check(inside(grown, grownBox), "키운 스코어보드가 요소 상자 밖에 그려졌습니다: " + describe(grown) + " / 상자 " + java.util.Arrays.toString(grownBox));
		check(Math.abs((grown[4] - grown[2]) - (normal[4] - normal[2]) * 1.5) <= 2, "스코어보드가 1.5배가 되지 않았습니다: " + describe(normal) + " → " + describe(grown));
		context.runOnClient(minecraft -> Modules.SCOREBOARD.scale.reset());

		// 3) 편집 화면에서 왼쪽 아래 꼭짓점을 끌면 오른쪽 위 꼭짓점은 제자리에 있고, 그때부터 옮긴 것으로 기억한다.
		context.setScreen(() -> new HudEditScreen(null));
		context.waitTicks(3);
		check(context.computeOnClient(Modules.SCOREBOARD::isLive), "편집 화면에서 스코어보드를 예시로 바꿔 그렸습니다");
		int[] before = elementBox(context, Modules.SCOREBOARD);
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(before[0], before[1] + before[3], InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseDragged(mouse(before[0] - before[2] * 0.3, before[1] + before[3] * 1.3, InputConstants.MOUSE_BUTTON_LEFT), 0, 0);
			minecraft.gui.screen().mouseReleased(mouse(before[0] - before[2] * 0.3, before[1] + before[3] * 1.3, InputConstants.MOUSE_BUTTON_LEFT));
		});
		int[] dragged = elementBox(context, Modules.SCOREBOARD);
		check(Math.abs(Modules.SCOREBOARD.scale.get() - 1.3) < 0.03, "스코어보드가 꼭짓점을 끈 만큼 커지지 않았습니다: " + Modules.SCOREBOARD.scale.get());
		check(Modules.SCOREBOARD.isMoved(), "꼭짓점을 끌었는데 옮긴 것으로 기억하지 않습니다");
		check(Math.abs(dragged[0] + dragged[2] - (before[0] + before[2])) <= 1 && Math.abs(dragged[1] - before[1]) <= 1,
			"왼쪽 아래를 끌었는데 오른쪽 위가 움직였습니다: " + java.util.Arrays.toString(before) + " → " + java.util.Arrays.toString(dragged));
		context.waitTicks(3);
		check(inside(markerBounds(context, "hud-edit-scoreboard-resized"), dragged), "끌어서 키운 스코어보드가 요소 상자 밖에 그려졌습니다");
		clickResetAll(context);
		check(!Modules.SCOREBOARD.isMoved(), "위치 초기화를 눌렀는데 바닐라 자리로 돌아가지 않았습니다");
		context.runOnClient(minecraft -> Modules.SCOREBOARD.scale.reset());
		context.clickScreenButton("gui.done");
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		context.waitTicks(3);
		check(java.util.Arrays.equals(markerBounds(context, "scoreboard-restored"), vanilla), "되돌린 스코어보드가 바닐라와 다릅니다");

		// 4) 왼쪽 위로 옮기면 그 자리에 그려진다.
		context.runOnClient(minecraft -> Modules.SCOREBOARD.setPosition(minecraft, 5, 5, width, height));
		context.waitTicks(3);
		double[] placed = markerBounds(context, "scoreboard-moved");
		int[] placedBox = elementBox(context, Modules.SCOREBOARD);
		check(placedBox[0] == 5 && placedBox[1] == 5, "스코어보드 요소가 옮긴 자리에 있지 않습니다: " + java.util.Arrays.toString(placedBox));
		check(inside(placed, placedBox), "옮긴 스코어보드가 요소 상자 밖에 그려졌습니다: " + describe(placed) + " / 상자 " + java.util.Arrays.toString(placedBox));

		// 5) 줄이 많고(바닐라는 15줄까지만 보여 준다) 200%여서 화면보다 커도 자리 계산이 깨지지 않는다.
		for (int i = 1; i <= 17; i++) {
			server.runCommand("scoreboard players set Line" + i + " cafe " + (10 + i));
		}

		context.waitTicks(10);
		context.runOnClient(minecraft -> Modules.SCOREBOARD.scale.set(2.0));
		int[] tall = elementBox(context, Modules.SCOREBOARD);
		check(tall[3] == (15 * 9 + 10) * 2, "스코어보드가 15줄 기준 높이가 아닙니다: " + java.util.Arrays.toString(tall));
		int[] cramped = context.computeOnClient(minecraft -> new int[] {Modules.SCOREBOARD.x(minecraft, 200), Modules.SCOREBOARD.y(minecraft, 120)});
		check(cramped[0] >= 0 && cramped[1] >= 0, "화면보다 큰 스코어보드의 자리가 화면 밖입니다: " + java.util.Arrays.toString(cramped));
		context.runOnClient(minecraft -> Modules.SCOREBOARD.resetPosition());
		cramped = context.computeOnClient(minecraft -> new int[] {Modules.SCOREBOARD.x(minecraft, 200), Modules.SCOREBOARD.y(minecraft, 120)});
		check(cramped[0] >= 0 && cramped[1] >= 0, "옮기지 않은 큰 스코어보드의 자리가 화면 밖입니다: " + java.util.Arrays.toString(cramped));
		context.waitTicks(3);
		context.takeScreenshot("scoreboard-tall");

		server.runCommand("scoreboard objectives remove cafe");
		context.waitTicks(5);
		context.runOnClient(minecraft -> {
			Modules.SCOREBOARD.scale.reset();
			Modules.SCOREBOARD.resetPosition();

			for (HudElement element : Modules.HUD) {
				element.setEnabled(defaultHudEnabled(element));
			}
		});
		check(markerBounds(context, "scoreboard-removed")[0] == 0, "스코어보드를 지웠는데 화면에 남아 있습니다");
		check(!context.computeOnClient(Modules.SCOREBOARD::isLive), "스코어보드가 없는데 떠 있다고 판단했습니다");

		// 6) 상자는 필요할 때만 구한다: 손대지 않은 상태(옮기지 않음, 100%)면 그리기 직전에는 구하지 않고, 누가 물어볼 때 한 번만 구한다.
		//    스코어보드의 상자는 점수 목록을 걸러서 정렬해야 나오므로, 매 프레임 구하면 바닐라가 하는 일을 한 번 더 하게 된다.
		String lazy = context.computeOnClient(minecraft -> {
			int[] calls = {0};
			java.util.function.Supplier<int[]> box = () -> {
				calls[0]++;
				return new int[] {width - 61, 50, 60, 40};
			};
			GuiGraphicsExtractor graphics = new GuiGraphicsExtractor(minecraft, new GuiRenderState(), 0, 0);
			StringBuilder problems = new StringBuilder();

			if (Modules.SCOREBOARD.begin(new Canvas(graphics), box) || calls[0] != 0) {
				problems.append("손대지 않은 상태인데 그리기 직전에 상자를 구했습니다 (" + calls[0] + "번). ");
			}

			int x = Modules.SCOREBOARD.x(minecraft, width);
			int y = Modules.SCOREBOARD.y(minecraft, height);
			int boxWidth = Modules.SCOREBOARD.width(minecraft);

			if (calls[0] != 1 || x != width - 61 || y != 50 || boxWidth != 60) {
				problems.append("물어봤을 때 상자를 한 번만 구해야 합니다 (" + calls[0] + "번, x " + x + ", y " + y + ", 너비 " + boxWidth + "). ");
			}

			Modules.SCOREBOARD.scale.set(1.5);
			boolean transformed = Modules.SCOREBOARD.begin(new Canvas(graphics), box);

			if (transformed) {
				graphics.pose().popMatrix();
			}

			Modules.SCOREBOARD.scale.reset();

			if (!transformed || calls[0] != 2) {
				problems.append("크기를 바꿨으면 그리기 직전에 상자를 한 번 구해야 합니다 (" + calls[0] + "번). ");
			}

			return problems.toString();
		});
		check(lazy.isEmpty(), lazy);
		// 바닐라가 더 그리지 않으면 떠 있지 않은 것으로 돌아간다.
		context.waitTicks(5);
		check(!context.computeOnClient(Modules.SCOREBOARD::isLive), "그리기가 멈춘 스코어보드를 계속 떠 있다고 판단합니다");
	}

	/** 스크린샷의 상자 안에서 편집 화면 보스바 예시의 막대 색(자홍색)인 픽셀 수. */
	private static int sampleBarPixels(ClientGameTestContext context, BufferedImage image, int[] box) {
		int scale = context.computeOnClient(minecraft -> (int) minecraft.getWindow().getGuiScale());
		int count = 0;

		for (int y = Math.max(0, box[1] * scale); y < Math.min(image.getHeight(), (box[1] + box[3]) * scale); y++) {
			for (int x = Math.max(0, box[0] * scale); x < Math.min(image.getWidth(), (box[0] + box[2]) * scale); x++) {
				int rgb = image.getRGB(x, y);

				if ((rgb >> 16 & 0xFF) > 200 && (rgb >> 8 & 0xFF) < 60 && (rgb & 0xFF) > 140) {
					count++;
				}
			}
		}

		return count;
	}

	/**
	 * 보스바(화면 위): 기본 상태는 바닐라와 같고, 크기만 바꾸면 위쪽 가운데에 그대로 있으며, 옮기면 그 자리에 그려진다.
	 * 보스바가 여러 개면 전체가 한 덩어리다. 보스바가 없을 때 편집 화면에는 예시가 보인다.
	 */
	private static void testBossbarPlacement(ClientGameTestContext context, TestServerContext server) {
		check(Modules.BOSSBAR.isEnabled(), "보스바 요소는 기본으로 켜져 있어야 합니다");
		int width = context.computeOnClient(minecraft -> minecraft.getWindow().getGuiScaledWidth());
		int height = context.computeOnClient(minecraft -> minecraft.getWindow().getGuiScaledHeight());
		context.runOnClient(minecraft -> {
			for (HudElement element : Modules.HUD) {
				element.setEnabled(element == Modules.BOSSBAR);
			}
		});
		context.waitTicks(3);
		check(markerBounds(context, "bossbar-none")[0] == 0, "배경에 표시 색과 같은 픽셀이 있어서 잴 수 없습니다");
		server.runCommand("bossbar add cafe:test {\"text\":\"███\",\"color\":\"aqua\"}");
		server.runCommand("bossbar set cafe:test players @a");
		context.waitTicks(10);

		// 1) 기본 상태는 요소를 끈 것(바닐라 그대로)과 같고, 화면 위쪽 가운데에 있다.
		context.runOnClient(minecraft -> Modules.BOSSBAR.setEnabled(false));
		context.waitTicks(3);
		double[] vanilla = markerBounds(context, "bossbar-vanilla");
		check(vanilla[0] > 50, "보스바 이름이 화면에 보이지 않습니다: " + describe(vanilla));
		context.runOnClient(minecraft -> Modules.BOSSBAR.setEnabled(true));
		context.waitTicks(3);
		double[] normal = markerBounds(context, "bossbar-default");
		check(java.util.Arrays.equals(normal, vanilla), "기본 상태의 보스바가 바닐라와 다르게 그려졌습니다: " + describe(vanilla) + " → " + describe(normal));
		check(Math.abs((normal[1] + normal[3]) / 2 - width / 2.0) <= 2 && normal[2] <= 20, "보스바가 화면 위쪽 가운데에 있지 않습니다: " + describe(normal));
		check(context.computeOnClient(Modules.BOSSBAR::isLive), "화면에 뜬 보스바를 요소가 알지 못합니다");
		int[] normalBox = elementBox(context, Modules.BOSSBAR);
		check(java.util.Arrays.equals(normalBox, new int[] {width / 2 - 91, 3, 182, 14}), "보스바 상자가 바닐라 배치와 다릅니다: " + java.util.Arrays.toString(normalBox));
		check(inside(normal, normalBox), "보스바 이름이 요소 상자 밖에 그려졌습니다: " + describe(normal));

		// 2) 보스바가 둘이면 둘을 합친 높이가 한 덩어리다.
		server.runCommand("bossbar add cafe:second {\"text\":\"second\"}");
		server.runCommand("bossbar set cafe:second players @a");
		context.waitTicks(10);
		int[] doubleBox = elementBox(context, Modules.BOSSBAR);
		check(doubleBox[3] == 19 * 2 - 5 && doubleBox[1] == 3, "보스바 두 개의 상자 높이가 다릅니다: " + java.util.Arrays.toString(doubleBox));
		server.runCommand("bossbar remove cafe:second");
		context.waitTicks(10);

		// 3) 옮기지 않고 크기만 바꾸면 위쪽 가운데에 그대로 있다.
		context.runOnClient(minecraft -> Modules.BOSSBAR.rescale(minecraft, 1.5, width, height));
		context.waitTicks(3);
		double[] grown = markerBounds(context, "bossbar-grown");
		int[] grownBox = elementBox(context, Modules.BOSSBAR);
		check(!Modules.BOSSBAR.isMoved(), "크기만 바꿨는데 옮긴 것으로 처리됐습니다");
		check(Math.abs((grown[1] + grown[3]) / 2 - width / 2.0) <= 3 && grownBox[1] <= 4, "크기를 키운 보스바가 위쪽 가운데에서 벗어났습니다: " + describe(grown) + " / 상자 " + java.util.Arrays.toString(grownBox));
		check(inside(grown, grownBox), "키운 보스바가 요소 상자 밖에 그려졌습니다: " + describe(grown) + " / 상자 " + java.util.Arrays.toString(grownBox));
		check(Math.abs((grown[3] - grown[1]) - (normal[3] - normal[1]) * 1.5) <= 2, "보스바가 1.5배가 되지 않았습니다: " + describe(normal) + " → " + describe(grown));

		// 4) 왼쪽 아래로 옮기고 절반 크기로 줄이면 그 자리에 그려진다.
		context.runOnClient(minecraft -> {
			Modules.BOSSBAR.scale.set(0.5);
			Modules.BOSSBAR.setPosition(minecraft, 20, height - 60, width, height);
		});
		context.waitTicks(3);
		double[] placed = markerBounds(context, "bossbar-moved-half");
		int[] placedBox = elementBox(context, Modules.BOSSBAR);
		check(placedBox[0] == 20 && placedBox[1] == height - 60 && placedBox[2] == 91, "보스바 요소가 옮긴 자리·크기가 아닙니다: " + java.util.Arrays.toString(placedBox));
		check(inside(placed, placedBox), "옮긴 보스바가 요소 상자 밖에 그려졌습니다: " + describe(placed) + " / 상자 " + java.util.Arrays.toString(placedBox));

		// 5) 보스바를 없애고 되돌린다. 보스바가 없을 때는 편집 화면에서만 예시가 보인다.
		server.runCommand("bossbar remove cafe:test");
		context.waitTicks(10);
		context.runOnClient(minecraft -> {
			Modules.BOSSBAR.scale.reset();
			Modules.BOSSBAR.resetPosition();
		});
		check(markerBounds(context, "bossbar-removed")[0] == 0, "보스바를 지웠는데 화면에 남아 있습니다");
		check(!context.computeOnClient(Modules.BOSSBAR::isLive), "보스바가 없는데 떠 있다고 판단했습니다");
		// 채팅 검색칸의 기본 자리가 이 화면 높이(240)에서는 보스바 줄이라, 배치 화면에서 보스바 예시를 가린다. 이 검사 동안 끈다.
		context.runOnClient(minecraft -> Modules.CHAT_SEARCH.setEnabled(false));
		context.setScreen(() -> new HudEditScreen(null));
		context.waitTicks(3);
		int[] sampleBox = elementBox(context, Modules.BOSSBAR);
		check(sampleBox[1] == 3 && sampleBox[2] >= 182 && sampleBox[3] == 14, "편집 화면의 보스바 예시 상자가 이상합니다: " + java.util.Arrays.toString(sampleBox));
		BufferedImage editing = readImage(context.takeScreenshot("hud-edit-bossbar-sample"));
		context.clickScreenButton("gui.done");
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		context.waitTicks(3);
		BufferedImage plain = readImage(context.takeScreenshot("bossbar-no-sample"));
		int sampleBar = sampleBarPixels(context, editing, sampleBox);
		int plainBar = sampleBarPixels(context, plain, sampleBox);
		check(sampleBar > 300 && plainBar == 0, "보스바 예시가 편집 화면에서만 보여야 합니다: 편집 화면 " + sampleBar + "픽셀, 평소 " + plainBar + "픽셀");

		context.runOnClient(minecraft -> {
			for (HudElement element : Modules.HUD) {
				element.setEnabled(defaultHudEnabled(element));
			}

			Modules.CHAT_SEARCH.setEnabled(true);
		});
	}

	/** 채팅창을 비우고 표시 색(aqua) 꽉 찬 글자 한 메시지를 넣는다. 채팅은 10초 뒤에 흐려지므로 잴 때마다 새로 넣는다. */
	private static void showChatMarker(ClientGameTestContext context, int characters) {
		context.runOnClient(minecraft -> {
			minecraft.gui.hud.getChat().clearMessages(false);
			minecraft.gui.hud.getChat().addClientSystemMessage(Component.literal("█".repeat(characters)).withStyle(style -> style
				.withColor(net.minecraft.ChatFormatting.AQUA)
				.withClickEvent(new ClickEvent.SuggestCommand("/cafeteria-test"))));
		});
		context.waitTicks(3);
	}

	/** 기본 글꼴로 쟀을 때 너비가 정확히 target 픽셀이고 띄어쓰기가 없는 글자열. */
	private static String textOfWidth(ClientGameTestContext context, int target) {
		return context.computeOnClient(minecraft -> {
			int unit = minecraft.font.width("a");

			for (String tail : new String[] {"", "i", "l", "ii", "il", "ll", "iil"}) {
				int rest = target - minecraft.font.width(tail);

				if (rest >= 0 && rest % unit == 0) {
					String text = "a".repeat(rest / unit) + tail;

					if (minecraft.font.width(text) == target) {
						return text;
					}
				}
			}

			throw new AssertionError("너비가 " + target + "픽셀인 글자열을 만들 수 없습니다");
		});
	}

	/** 채팅창을 비우고 메시지 하나를 넣은 뒤, 그 메시지가 채팅창에서 몇 줄로 나뉘었는지 돌려준다. (필드는 형식으로 찾는다.) */
	private static int chatLines(ClientGameTestContext context, String text) {
		return context.computeOnClient(minecraft -> {
			ChatComponent chat = minecraft.gui.hud.getChat();
			chat.clearMessages(false);
			chat.addClientSystemMessage(Component.literal(text));
			return countChatLines(chat);
		});
	}

	private static int countChatLines(ChatComponent chat) {
		int lines = 0;

		try {
			for (Field field : ChatComponent.class.getDeclaredFields()) {
				if (!List.class.isAssignableFrom(field.getType())) {
					continue;
				}

				field.setAccessible(true);

				for (Object entry : (List<?>) field.get(chat)) {
					if (entry instanceof GuiMessage.Line) {
						lines++;
					}
				}
			}
		} catch (IllegalAccessException e) {
			throw new AssertionError("채팅 줄을 읽을 수 없습니다", e);
		}

		return lines;
	}

	/** 채팅의 (x, y) 자리를 누르면 걸리는 글자에 달린 클릭 명령(명령어 넣기). 없으면 null. */
	private static String chatClickValueAt(ClientGameTestContext context, double x, double y) {
		return context.computeOnClient(minecraft -> clickableStyleAt(minecraft, x, y) instanceof Style style
			&& style.getClickEvent() instanceof ClickEvent.SuggestCommand(String command) ? command : null);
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
			minecraft.gui.hud.getChat().clearMessages(false);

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
		context.setScreen(() -> new ChatScreen("", false));
		context.waitTicks(3);
		double[] focused = markerBounds(context, "chat-double-open");
		check(focused[0] > 100, "채팅을 열었는데 글자가 보이지 않습니다");
		String clicked = chatClickValueAt(context, (focused[1] + focused[3]) / 2, (focused[2] + focused[4]) / 2);
		check("/cafeteria-test".equals(clicked), "키운 채팅에서 글자 위의 클릭이 걸리지 않습니다: " + clicked);
		check(chatClickValueAt(context, (focused[1] + focused[3]) / 2, focused[2] - 30) == null, "글자가 없는 곳에서 클릭이 걸렸습니다");
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);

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
			minecraft.gui.hud.getChat().clearMessages(false);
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
			minecraft.gui.hud.getChat().clearMessages(false);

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
		pressKeyWithModifiers(context, InputConstants.KEY_A);
		input.releaseControl();
		check(selection(context).equals(Set.of(Modules.FPS, Modules.CPS)), "Ctrl+A 에 채팅이 들어갔거나 다른 요소가 빠졌습니다: " + names(selection(context)));

		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(width - 2, 2, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseDragged(mouse(1, chatBottom - 2, InputConstants.MOUSE_BUTTON_LEFT), 0, 0);
			minecraft.gui.screen().mouseReleased(mouse(1, chatBottom - 2, InputConstants.MOUSE_BUTTON_LEFT));
		});
		check(selection(context).equals(Set.of(Modules.FPS, Modules.CPS)), "화면 전체를 박스로 골랐는데 선택이 다릅니다: " + names(selection(context)));

		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(insideX, insideY, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseReleased(mouse(insideX, insideY, InputConstants.MOUSE_BUTTON_LEFT));
		});
		check(selection(context).equals(Set.of(Modules.CHAT)), "채팅창 안을 눌렀는데 채팅만 선택되지 않았습니다: " + names(selection(context)));
		context.takeScreenshot("hud-edit-chat-selected");

		// 채팅을 고른 채로 방향키를 누르거나 채팅창 안에서 끌어도 아무것도 움직이지 않는다.
		// FPS 상자의 폭은 글자의 자릿수를 따라 바뀌고 그려지는 x 도 따라 움직이므로 (testHudEditor 2), 아래에서 FPS·CPS 자리를 비교할 때까지 틱을 보내지 않는다
		// (pressKey 는 떼고 나서 한 틱을 보내므로 holdKey·releaseKey 로 누른다).
		int[] fpsBefore = position(context, Modules.FPS);
		int[] cpsBefore = position(context, Modules.CPS);
		input.holdKey(InputConstants.KEY_RIGHT);
		input.releaseKey(InputConstants.KEY_RIGHT);
		check(selection(context).equals(Set.of(Modules.CHAT)), "방향키를 눌렀더니 채팅 선택이 풀렸습니다");
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(insideX, insideY, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseDragged(mouse(insideX + 40, insideY - 20, InputConstants.MOUSE_BUTTON_LEFT), 0, 0);
			minecraft.gui.screen().mouseReleased(mouse(insideX + 40, insideY - 20, InputConstants.MOUSE_BUTTON_LEFT));
		});
		check(java.util.Arrays.equals(elementBox(context, Modules.CHAT), chatBox), "채팅창이 움직였습니다: " + java.util.Arrays.toString(elementBox(context, Modules.CHAT)));
		check(java.util.Arrays.equals(position(context, Modules.FPS), fpsBefore) && java.util.Arrays.equals(position(context, Modules.CPS), cpsBefore), "채팅을 끌었는데 다른 요소가 움직였습니다");
		check(!selection(context).contains(Modules.CHAT), "채팅창 안에서 끌어 박스 선택을 했는데 채팅이 선택에 남았습니다: " + names(selection(context)));

		// Ctrl+클릭으로는 채팅이 선택에 섞이지 않는다.
		// FPS 는 지금 자리를 누른다: 놓은 뒤로 틱이 지나서 그사이 FPS 의 자릿수가 바뀌었으면 (width - 70, 20) 에서 몇 픽셀 움직였을 수 있다 (testHudEditor 2).
		int[] fpsAt = position(context, Modules.FPS);
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(fpsAt[0] + 3, fpsAt[1] + 3, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseReleased(mouse(fpsAt[0] + 3, fpsAt[1] + 3, InputConstants.MOUSE_BUTTON_LEFT));
		});
		check(selection(context).equals(Set.of(Modules.FPS)), "FPS 를 눌렀는데 선택이 다릅니다: " + names(selection(context)));
		input.holdControl();
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(insideX, insideY, InputConstants.MOUSE_BUTTON_LEFT, heldModifiers(minecraft)), false);
			minecraft.gui.screen().mouseReleased(mouse(insideX, insideY, InputConstants.MOUSE_BUTTON_LEFT, heldModifiers(minecraft)));
		});
		input.releaseControl();
		check(selection(context).equals(Set.of(Modules.FPS)), "Ctrl+클릭으로 채팅이 선택에 섞였습니다: " + names(selection(context)));

		// 채팅을 고른 뒤 다른 요소를 Ctrl+클릭하면 채팅은 선택에서 빠진다.
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(insideX, insideY, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseReleased(mouse(insideX, insideY, InputConstants.MOUSE_BUTTON_LEFT));
		});
		input.holdControl();
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(width - 67, 53, InputConstants.MOUSE_BUTTON_LEFT, heldModifiers(minecraft)), false);
			minecraft.gui.screen().mouseReleased(mouse(width - 67, 53, InputConstants.MOUSE_BUTTON_LEFT, heldModifiers(minecraft)));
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
			minecraft.gui.screen().mouseClicked(mouse(boardX, boardY, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseDragged(mouse(boardX + 12, boardY + 6, InputConstants.MOUSE_BUTTON_LEFT), 0, 0);
			minecraft.gui.screen().mouseReleased(mouse(boardX + 12, boardY + 6, InputConstants.MOUSE_BUTTON_LEFT));
		});
		int[] draggedBoard = elementBox(context, Modules.SCOREBOARD);
		check(selection(context).equals(Set.of(Modules.SCOREBOARD)), "채팅창 자리에 놓인 스코어보드를 눌렀는데 그것이 선택되지 않았습니다: " + names(selection(context)));
		check(Math.abs(draggedBoard[0] - boardBox[0] - 12) <= 1 && Math.abs(draggedBoard[1] - boardBox[1] - 6) <= 1,
			"채팅창 자리에 놓인 스코어보드가 끌리지 않았습니다: " + java.util.Arrays.toString(boardBox) + " → " + java.util.Arrays.toString(draggedBoard));
		context.runOnClient(minecraft -> minecraft.gui.screen().mouseScrolled(boardX + 12, boardY + 6, 0, 1));
		check(Math.abs(Modules.SCOREBOARD.scale.get() - 1.1) < 0.02 && exactly(Modules.CHAT.scale.get(), 1.0),
			"채팅창 자리에 놓인 스코어보드 위에서 휠을 굴렸는데 크기가 다릅니다: 스코어보드 " + Modules.SCOREBOARD.scale.get() + ", 채팅 " + Modules.CHAT.scale.get());
		context.takeScreenshot("hud-edit-scoreboard-over-chat");
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(width - 67, 23, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseReleased(mouse(width - 67, 23, InputConstants.MOUSE_BUTTON_LEFT));
			Modules.SCOREBOARD.resetPosition();
			Modules.SCOREBOARD.scale.reset();
			Modules.SCOREBOARD.setEnabled(false);
		});

		// 오른쪽 위 손잡이를 끌면 왼쪽 아래를 기준으로 커지고, 채팅만 선택된다.
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(chatBox[0] + chatBox[2], chatBox[1], InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseDragged(mouse(chatBox[2] * 1.2, chatBox[1] - chatBox[3] * 0.2, InputConstants.MOUSE_BUTTON_LEFT), 0, 0);
		});
		check(context.computeOnClient(minecraft -> ((HudEditScreen) minecraft.gui.screen()).isResizing()), "채팅의 오른쪽 위 손잡이가 잡히지 않았습니다");
		context.runOnClient(minecraft -> minecraft.gui.screen().mouseReleased(mouse(chatBox[2] * 1.2, chatBox[1] - chatBox[3] * 0.2, InputConstants.MOUSE_BUTTON_LEFT)));
		int[] resized = elementBox(context, Modules.CHAT);
		check(Math.abs(Modules.CHAT.scale.get() - 1.2) < 0.02, "채팅이 꼭짓점을 끈 만큼 커지지 않았습니다: " + Modules.CHAT.scale.get());
		check(resized[0] == 0 && resized[1] + resized[3] == chatBottom, "채팅을 키웠는데 왼쪽 아래가 움직였습니다: " + java.util.Arrays.toString(resized));
		check(selection(context).equals(Set.of(Modules.CHAT)), "채팅 손잡이를 끌었는데 채팅만 선택되지 않았습니다: " + names(selection(context)));
		// 왼쪽 위에는 손잡이가 없다: 그 자리를 눌러도 크기 조절이 시작되지 않는다.
		context.runOnClient(minecraft -> minecraft.gui.screen().mouseClicked(mouse(resized[0], resized[1], InputConstants.MOUSE_BUTTON_LEFT), false));
		check(!context.computeOnClient(minecraft -> ((HudEditScreen) minecraft.gui.screen()).isResizing()), "채팅의 왼쪽 위에서 크기 조절이 시작됐습니다");
		context.runOnClient(minecraft -> minecraft.gui.screen().mouseReleased(mouse(resized[0], resized[1], InputConstants.MOUSE_BUTTON_LEFT)));

		// 휠도 채팅 배율을 바꾸고, 위치 초기화는 채팅을 건드리지 않는다.
		context.runOnClient(minecraft -> minecraft.gui.screen().mouseScrolled(insideX, insideY, 0, 1));
		check(Math.abs(Modules.CHAT.scale.get() - 1.3) < 0.02, "휠로 채팅 배율이 바뀌지 않았습니다: " + Modules.CHAT.scale.get());
		clickResetAll(context);
		int[] afterReset = elementBox(context, Modules.CHAT);
		check(Math.abs(Modules.CHAT.scale.get() - 1.3) < 0.02 && afterReset[0] == 0 && afterReset[1] + afterReset[3] == chatBottom, "위치 초기화가 채팅을 건드렸습니다");
		context.clickScreenButton("gui.done");
		context.waitFor(minecraft -> minecraft.gui.screen() == null);

		context.runOnClient(minecraft -> {
			Modules.CHAT.scale.reset();
			minecraft.gui.hud.getChat().clearMessages(false);

			for (HudElement element : Modules.HUD) {
				element.setEnabled(defaultHudEnabled(element));
			}

			Modules.CHAT_SEARCH.setEnabled(true);
		});
		context.waitTicks(3);
	}

	/** 채팅 크기 슬라이더를 끄는 동안에는 채팅을 다시 줄바꿈하지 않고, 놓으면 한 번만 한다 (무한 채팅이 만 개쯤 쌓이면 한 번에 0.1초가 걸린다). */
	private static void testChatScaleSlider(ClientGameTestContext context, TestInput input) {
		context.runOnClient(minecraft -> {
			minecraft.gui.hud.getChat().clearMessages(false);
			minecraft.gui.hud.getChat().addClientSystemMessage(Component.literal("크기 슬라이더"));
		});
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.CHAT));
		context.waitTicks(3);
		// 창 좌표의 슬라이더 {왼쪽, 세로 가운데, 폭}
		double[] slider = context.computeOnClient(minecraft -> {
			double scale = (double) minecraft.getWindow().getScreenWidth() / minecraft.getWindow().getGuiScaledWidth();

			for (var child : minecraft.gui.screen().children()) {
				if (child instanceof net.minecraft.client.gui.components.AbstractSliderButton found) {
					return new double[] {found.getX() * scale, (found.getY() + found.getHeight() / 2.0) * scale, found.getWidth() * scale};
				}
			}

			throw new AssertionError("채팅의 설정 화면에 크기 슬라이더가 없습니다");
		});
		GuiMessage.Line before = chatLineObjects(context).get(0);
		double scaleBefore = Modules.CHAT.scale.get();
		input.setCursorPos(slider[0] + slider[2] * 0.4, slider[1]);
		input.holdMouse(InputConstants.MOUSE_BUTTON_LEFT);

		for (int i = 1; i <= 10; i++) {
			input.setCursorPos(slider[0] + slider[2] * (0.4 + i * 0.03), slider[1]);
			context.waitTick();
			check(chatLineObjects(context).get(0) == before, "크기 슬라이더를 끄는 중에 채팅을 다시 줄바꿈했습니다 (" + i + "번째 움직임)");
		}

		check(Math.abs(Modules.CHAT.scale.get() - scaleBefore) > 0.1, "크기 슬라이더가 움직이지 않아 이 검사가 뜻이 없습니다: " + scaleBefore + " → " + Modules.CHAT.scale.get());
		input.releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(2);
		GuiMessage.Line after = chatLineObjects(context).get(0);
		check(after != before, "크기 슬라이더를 놓았는데 채팅을 새 크기로 다시 줄바꿈하지 않았습니다");
		context.waitTicks(3);
		check(chatLineObjects(context).get(0) == after, "크기 슬라이더를 놓은 뒤 채팅을 여러 번 다시 줄바꿈했습니다");
		context.setScreen(() -> null);
		context.runOnClient(minecraft -> {
			Modules.CHAT.scale.reset();
			minecraft.gui.hud.getChat().clearMessages(false);
		});
		context.waitTicks(3);
	}

	private static void testFullbright(ClientGameTestContext context, TestInput input, TestServerContext server) {
		server.runCommand("time set midnight");
		context.waitTicks(40);
		check(!Modules.FULLBRIGHT.isEnabled(), "풀브라이트는 기본으로 꺼져 있어야 합니다");
		context.takeScreenshot("night-normal");

		// 단축키로 켜고 끈다.
		input.pressKey(CafeteriaClient.fullbrightKey);
		context.waitTicks(10);
		check(Modules.FULLBRIGHT.isEnabled(), "풀브라이트 단축키로 켜지지 않았습니다");
		context.takeScreenshot("night-fullbright");
		input.pressKey(CafeteriaClient.fullbrightKey);
		context.waitTicks(2);
		check(!Modules.FULLBRIGHT.isEnabled(), "풀브라이트 단축키로 꺼지지 않았습니다");

		// 채팅창 같은 화면이 열려 있을 때 누른 키는 무시한다.
		context.setScreen(() -> new ChatScreen("", false));
		input.pressKey(CafeteriaClient.fullbrightKey);
		context.waitTicks(2);
		context.setScreen(() -> null);
		context.waitTicks(2);
		check(!Modules.FULLBRIGHT.isEnabled(), "채팅 입력 중에 누른 키로 풀브라이트가 켜졌습니다");
		server.runCommand("time set noon");
		// 바뀐 시각은 서버가 20틱마다 보내는 묶음으로 온다. 다음 검사가 하늘빛이 바뀌는 도중의 화면을 비교하지 않게 기다린다.
		context.waitTicks(30);
	}

	/**
	 * 전체 스위치를 끄면 모든 모듈이 꺼진 것처럼 동작하고, 모듈마다 저장된 켜짐 값과 설정은 그대로다. 다시 켜면 끄기 전과 같다.
	 * 채팅 검색 중이었으면 검색이 풀린다. 무한 채팅의 보관 한도만은 그대로라서, 꺼 둔 동안 채팅이 와도 지난 채팅이 100개로 잘리지 않는다.
	 */
	private static void testMasterSwitch(ClientGameTestContext context) {
		check(MasterSwitch.isOn(), "전체 스위치는 기본으로 켜져 있어야 합니다");
		Map<String, JsonObject> saved = context.computeOnClient(minecraft -> {
			Map<String, JsonObject> values = new java.util.HashMap<>();
			Modules.ALL.forEach(module -> values.put(module.id(), module.toJson()));
			return values;
		});
		context.runOnClient(minecraft -> {
			ChatComponent chat = minecraft.gui.hud.getChat();
			chat.clearMessages(false);

			for (int i = 1; i <= 150; i++) {
				chat.addClientSystemMessage(Component.literal("전체 스위치 채움 " + i));
			}

			chat.addClientSystemMessage(Component.literal("전체 스위치 찾을 줄"));
			Modules.CHAT_SEARCH.setQuery(chat, "찾을 줄");
		});
		check(Modules.CHAT_SEARCH.filtering() && chatLineTexts(context).size() == 1, "채팅 검색이 맞는 줄만 보여 주지 않습니다: " + chatLineTexts(context).size() + "줄");

		// 같은 틱에 찍은 세 장: 켰을 때, FPS 표시만 껐을 때, 전체 스위치를 껐을 때.
		int[] fps = elementBox(context, Modules.FPS);
		BufferedImage on = readImage(context.takeScreenshot("master-switch-on"));
		context.runOnClient(minecraft -> Modules.FPS.setEnabled(false));
		BufferedImage without = readImage(context.takeScreenshot("master-switch-no-fps"));
		context.runOnClient(minecraft -> {
			Modules.FPS.setEnabled(true);
			MasterSwitch.set(minecraft, false);
		});
		BufferedImage off = readImage(context.takeScreenshot("master-switch-off"));
		// 하늘은 낮으로 바꾼 뒤에도 몇 초 동안 조금씩 밝아진다 (사진 사이에 색 하나에 1~2). 그만한 차이는 세지 않는다.
		int drawn = changedPixels(context, on, without, fps);
		int left = changedPixels(context, off, without, fps);
		check(drawn > 50 && left == 0, "전체 스위치를 껐는데 FPS 표시가 화면에 남았습니다: 켰을 때 " + drawn + "픽셀, 껐을 때 " + left + "픽셀");
		context.waitTicks(3);

		List<String> working = Modules.ALL.stream().filter(Module::isEnabled).map(Module::id).toList();
		check(working.isEmpty(), "전체 스위치를 껐는데 동작하는 모듈이 있습니다: " + working);
		check(!FastPack.active(), "전체 스위치를 껐는데 FastPack 이 동작합니다");

		for (Module module : Modules.ALL) {
			check(module.toJson().equals(saved.get(module.id())), "전체 스위치를 껐더니 " + module.id() + " 의 저장 값이 바뀌었습니다: " + saved.get(module.id()) + " → " + module.toJson());
			check(module.isSwitchedOn() == saved.get(module.id()).get("enabled").getAsBoolean(), module.id() + " 의 켜짐 값이 저장 값과 다릅니다");
		}

		check(!Modules.CHAT_SEARCH_BAR.isEnabled() && Modules.CHAT_SEARCH_BAR.isSwitchedOn(), "채팅 검색칸 자리의 켜짐이 채팅 검색 모듈과 다릅니다");
		check(!Modules.CHAT_SEARCH.filtering() && Modules.CHAT_SEARCH.query().isEmpty(), "전체 스위치를 껐는데 채팅 검색이 풀리지 않았습니다: " + Modules.CHAT_SEARCH.query());
		check(chatLineTexts(context).size() == 151, "검색을 푼 채팅창의 줄 수가 다릅니다 (기대 151): " + chatLineTexts(context).size());
		context.runOnClient(minecraft -> minecraft.gui.hud.getChat().addClientSystemMessage(Component.literal("전체 스위치를 끈 뒤의 줄")));
		List<String> kept = chatMessages(context);
		check(kept.size() == 152 && chatLineTexts(context).size() == 152, "꺼 둔 동안 채팅이 왔더니 지난 채팅이 잘렸습니다: 기록 " + kept.size() + "개, 줄 " + chatLineTexts(context).size() + "개");
		check(kept.get(0).equals("전체 스위치를 끈 뒤의 줄"), "전체 스위치를 껐는데 채팅 시간이 붙었습니다: " + kept.get(0));

		// 꺼 둔 동안에도 모듈마다의 스위치는 저장된 값을 바꾼다. 동작은 전체 스위치를 켤 때 따라간다.
		context.runOnClient(minecraft -> Modules.FPS.toggle());
		check(!Modules.FPS.isSwitchedOn() && !Modules.FPS.isEnabled(), "꺼 둔 동안 FPS 의 저장된 켜짐 값을 끄지 못했습니다");
		context.runOnClient(minecraft -> Modules.FPS.toggle());
		check(Modules.FPS.isSwitchedOn() && !Modules.FPS.isEnabled(), "꺼 둔 동안 FPS 를 켰더니 저장된 값이 바뀌지 않았거나 바로 동작합니다");

		context.runOnClient(minecraft -> {
			MasterSwitch.set(minecraft, true);
			minecraft.gui.hud.getChat().clearMessages(false);
		});

		for (Module module : Modules.ALL) {
			check(module.isEnabled() == module.isSwitchedOn() && module.toJson().equals(saved.get(module.id())), "전체 스위치를 다시 켰는데 " + module.id() + " 가 끄기 전과 다릅니다");
		}

		context.waitTicks(3);
	}

	/**
	 * 전체 스위치를 꺼 둔 동안 모듈의 키는 일하지 않고, 누를 때마다 핫바 위에 꺼져 있다고 한 번 알린다. 메뉴 키는 그대로 듣고 화면들은 저장된 켜짐 값을 보여 준다.
	 * 키를 누르고 있는 채로 켜면 줌과 프리룩은 그 키를 뗄 때까지 걸리지 않는다.
	 */
	private static void testMasterSwitchKeys(ClientGameTestContext context, TestInput input) {
		String notice = "cafeteria.message.master_off";
		context.runOnClient(minecraft -> MasterSwitch.set(minecraft, false));
		context.waitTicks(2);
		boolean fullbright = Modules.FULLBRIGHT.isSwitchedOn();
		clearOverlayMessage(context);
		input.pressKey(CafeteriaClient.fullbrightKey);
		context.waitTicks(2);
		check(Modules.FULLBRIGHT.isSwitchedOn() == fullbright, "꺼 둔 동안 풀브라이트 키가 저장된 켜짐 값을 바꿨습니다");
		check(overlayShows(context, notice), "꺼 둔 동안 풀브라이트 키를 눌렀는데 꺼져 있다는 안내가 나오지 않았습니다");

		// 화면을 여는 키는 화면을 열지 않는다. (같은 키를 쓰는 다른 모드의 화면이 열릴 수 있으므로 우리 화면인지만 본다.)
		for (KeyMapping key : List.of(CafeteriaClient.chatSearchKey, CafeteriaClient.macroKey)) {
			clearOverlayMessage(context);
			input.pressKey(key);
			context.waitTicks(2);
			check(context.computeOnClient(minecraft -> !(minecraft.gui.screen() instanceof ChatScreen) && !(minecraft.gui.screen() instanceof MacroScreen)), "꺼 둔 동안 " + key.getName() + " 키가 화면을 열었습니다");
			check(overlayShows(context, notice), "꺼 둔 동안 " + key.getName() + " 키를 눌렀는데 안내가 나오지 않았습니다");
			context.setScreen(() -> null);
		}

		// 누르고 있는 키: 안내는 누른 순간에 한 번뿐이고 줌과 프리룩은 걸리지 않는다.
		clearOverlayMessage(context);
		input.holdKey(CafeteriaClient.zoomKey);
		input.holdKey(CafeteriaClient.freelookKey);
		context.waitTicks(5);
		check(overlayShows(context, notice), "꺼 둔 동안 줌 키를 눌렀는데 안내가 나오지 않았습니다");
		clearOverlayMessage(context);
		context.waitTicks(10);
		check(!overlayShows(context, notice), "키를 누르고 있는 동안 안내가 되풀이됐습니다");
		check(near(zoomFactor(context), 1.0) && !Modules.FREELOOK.isActive() && cameraType(context) == CameraType.FIRST_PERSON,
			"꺼 둔 동안 줌이나 프리룩이 걸렸습니다: 배율 " + zoomFactor(context) + ", 프리룩 " + Modules.FREELOOK.isActive());

		context.runOnClient(minecraft -> MasterSwitch.set(minecraft, true));
		context.waitTicks(10);
		check(near(zoomFactor(context), 1.0) && !Modules.FREELOOK.isActive(),
			"전체 스위치를 켜는 순간 누르고 있던 키가 걸렸습니다: 배율 " + zoomFactor(context) + ", 프리룩 " + Modules.FREELOOK.isActive());
		input.releaseKey(CafeteriaClient.zoomKey);
		input.releaseKey(CafeteriaClient.freelookKey);
		context.waitTicks(3);
		input.holdKey(CafeteriaClient.zoomKey);
		input.holdKey(CafeteriaClient.freelookKey);
		context.waitTicks(20);
		check(near(zoomFactor(context), Modules.ZOOM.factor.get()) && Modules.FREELOOK.isActive(),
			"켠 뒤에 떼었다 다시 눌렀는데 줌이나 프리룩이 걸리지 않았습니다: 배율 " + zoomFactor(context) + ", 프리룩 " + Modules.FREELOOK.isActive());
		// 꺼져 있어서 키를 물어보지 않는 모듈의 키도 떼면 다시 듣는다. 핫바 빠른 변경은 꺼져 있고 프리룩과 같은 키(왼쪽 Alt)를 쓴다.
		check(!Modules.HOTBAR_CYCLE.isSwitchedOn() && context.computeOnClient(minecraft -> KeyState.isHeld(CafeteriaClient.hotbarCycleKey)),
			"켠 뒤에 떼었다 다시 눌렀는데 꺼 둔 핫바 빠른 변경의 키는 아직 무시됩니다");

		// 걸려 있던 줌과 프리룩은 전체 스위치를 끄면 키를 떼지 않아도 풀린다.
		context.runOnClient(minecraft -> MasterSwitch.set(minecraft, false));
		context.waitTicks(20);
		check(near(zoomFactor(context), 1.0) && !Modules.FREELOOK.isActive() && cameraType(context) == CameraType.FIRST_PERSON,
			"전체 스위치를 껐는데 걸려 있던 줌이나 프리룩이 풀리지 않았습니다: 배율 " + zoomFactor(context) + ", 프리룩 " + Modules.FREELOOK.isActive());
		input.releaseKey(CafeteriaClient.zoomKey);
		input.releaseKey(CafeteriaClient.freelookKey);
		context.waitTicks(3);

		// 따로 꺼 둔 모듈의 키는 전체 스위치를 켜도 일하지 않으므로 안내도 나오지 않는다.
		context.runOnClient(minecraft -> Modules.ZOOM.setEnabled(false));
		clearOverlayMessage(context);
		input.pressKey(CafeteriaClient.zoomKey);
		context.waitTicks(2);
		check(!overlayShows(context, notice), "따로 꺼 둔 줌의 키를 눌렀는데 전체 스위치 안내가 나왔습니다");
		context.runOnClient(minecraft -> Modules.ZOOM.setEnabled(true));

		input.pressKey(CafeteriaClient.menuKey);
		context.waitForScreen(HudEditScreen.class);
		int[] fps = elementBox(context, Modules.FPS);
		clickAt(context, fps[0] + 2, fps[1] + 2);
		check(selection(context).contains(Modules.FPS), "꺼 둔 동안 배치 화면에 켜 두었던 FPS 가 없습니다: " + names(selection(context)));
		context.takeScreenshot("master-off-layout");
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.FPS));
		check(context.computeOnClient(minecraft -> ((ModuleSettingsScreen) minecraft.gui.screen()).enabledButton().getValue()), "꺼 둔 동안 세부 화면의 [사용] 이 저장된 값(켜짐)이 아닙니다");
		int[] card = openMenuAt(context, Modules.FREELOOK);
		int[] switchColor = colorAt(context, readImage(context.takeScreenshot("master-off-menu")), card[2] - 8, card[1] + 12);
		check(switchColor[0] > switchColor[2] + 30, "꺼 둔 동안 켜 두었던 카드의 스위치가 꺼진 모양입니다: " + Arrays.toString(switchColor));
		context.setScreen(() -> null);
		context.runOnClient(minecraft -> MasterSwitch.set(minecraft, true));
		clearOverlayMessage(context);
		context.waitTicks(2);
	}

	/**
	 * 전체 스위치의 값은 설정 파일 맨 위의 "enabled" 에 남고 "modules" 는 건드리지 않는다. 다시 읽으면(게임을 껐다 켜면) 그대로다.
	 * 값이 없거나(2.3.1 까지의 파일) 참·거짓이 아니면 켜짐으로 읽는다.
	 */
	private static void testMasterSwitchFile(ClientGameTestContext context) {
		Path file = FabricLoader.getInstance().getConfigDir().resolve("cafeteria.json");

		try {
			context.runOnClient(minecraft -> ConfigManager.save());
			String original = Files.readString(file, StandardCharsets.UTF_8);
			JsonObject on = com.google.gson.JsonParser.parseString(original).getAsJsonObject();
			context.runOnClient(minecraft -> {
				MasterSwitch.set(minecraft, false);
				ConfigManager.save();
			});
			JsonObject off = com.google.gson.JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
			check(on.has("enabled") && on.get("enabled").getAsBoolean() && !off.get("enabled").getAsBoolean(), "설정 파일 맨 위의 enabled 가 전체 스위치와 다릅니다: " + on.get("enabled") + ", " + off.get("enabled"));
			check(on.get("modules").equals(off.get("modules")), "전체 스위치를 끄고 저장했더니 모듈마다의 값이 바뀌었습니다");

			context.runOnClient(minecraft -> {
				MasterSwitch.set(minecraft, true);
				ConfigManager.load();
			});
			check(!MasterSwitch.isOn() && Modules.FPS.isSwitchedOn() && !Modules.FPS.isEnabled(), "끈 채로 저장한 설정을 다시 읽었는데 전체 스위치가 꺼져 있지 않습니다");

			for (String value : new String[] {null, "\"아무거나\"", "0", "null", "{}"}) {
				JsonObject root = on.deepCopy();
				root.remove("enabled");
				String text = value == null ? root.toString() : "{\"enabled\":" + value + "," + root.toString().substring(1);
				Files.writeString(file, text, StandardCharsets.UTF_8);
				context.runOnClient(minecraft -> {
					MasterSwitch.set(minecraft, false);
					ConfigManager.load();
				});
				check(MasterSwitch.isOn(), "enabled 가 " + value + " 인 설정 파일을 읽었더니 전체 스위치가 꺼져 있습니다");
			}

			// 모듈 값이 없는 파일에서도 전체 스위치는 읽는다.
			Files.writeString(file, "{\"enabled\":false}", StandardCharsets.UTF_8);
			context.runOnClient(minecraft -> ConfigManager.load());
			check(!MasterSwitch.isOn(), "modules 가 없는 설정 파일에서 전체 스위치를 읽지 못했습니다");

			Files.writeString(file, original, StandardCharsets.UTF_8);
			context.runOnClient(minecraft -> ConfigManager.load());
			check(MasterSwitch.isOn() && Modules.FPS.isEnabled(), "처음 설정 파일로 되돌렸는데 전체 스위치가 켜져 있지 않습니다");
		} catch (java.io.IOException e) {
			throw new AssertionError("설정 파일을 다룰 수 없습니다: " + file, e);
		}
	}

	/**
	 * 처음 쓰는 사람(설정 파일이 없던 사람)에게는 월드에 들어와 화면이 걷혔을 때 한 번만 핫바 위에 메뉴 키를 알린다.
	 * 이미 쓰던 사람(설정 파일이 있던 사람)에게는 알리지 않는다. 알렸는지는 설정 파일 맨 위의 "hinted" 에 남는다.
	 */
	private static void testFirstHint(ClientGameTestContext context) {
		Path file = FabricLoader.getInstance().getConfigDir().resolve("cafeteria.json");
		InputConstants.Key key = KeyMappingHelper.getBoundKeyOf(CafeteriaClient.menuKey);

		try {
			// 설정 파일 없이 켠 게임(CI)에서는 이 월드에 들어올 때 이미 알렸다. 이미 쓰던 폴더에서 켠 게임이어도 알린 것으로 적힌다.
			context.runOnClient(minecraft -> ConfigManager.save());
			String original = Files.readString(file, StandardCharsets.UTF_8);
			JsonObject root = com.google.gson.JsonParser.parseString(original).getAsJsonObject();
			check(hinted(file), "월드에 들어왔는데 메뉴 키를 알린 것으로 적히지 않았습니다: " + root.get("hinted"));
			Component hint = context.computeOnClient(minecraft -> Component.translatable("cafeteria.message.menu_hint", CafeteriaClient.menuKey.getTranslatedKeyMessage()));

			// 1) 설정 파일이 없던 사람. 화면이 열려 있는 동안에는 기다렸다가, 닫히면 알리고 적어 둔다.
			Files.delete(file);
			context.setScreen(() -> new ChatScreen("", false));
			clearOverlayMessage(context);
			context.runOnClient(minecraft -> ConfigManager.load());
			context.waitTicks(3);
			check(!overlayShows(context, hint) && !Files.exists(file), "화면이 열려 있는데 메뉴 키를 알렸습니다");
			context.setScreen(() -> null);
			context.waitTicks(2);
			check(overlayShows(context, hint), "처음 쓰는 사람이 월드에 들어왔는데 메뉴 키를 알리지 않았습니다");
			context.takeScreenshot("first-hint");
			check(hinted(file), "메뉴 키를 알렸는데 설정 파일에 적히지 않았습니다");

			// 2) 두 번째부터는 나오지 않는다: 같은 게임에서도, 게임을 껐다 켜도(설정을 다시 읽어도).
			clearOverlayMessage(context);
			context.waitTicks(3);
			check(!overlayShows(context, hint), "메뉴 키를 두 번 알렸습니다");
			check(!hintShownAfter(context, file, Files.readString(file, StandardCharsets.UTF_8), hint), "게임을 껐다 켰더니 메뉴 키를 다시 알렸습니다");

			// 3) 2.3.1 까지의 설정 파일에는 hinted 가 없다: 이미 쓰던 사람이다. 월드에 들어가지 않고 껐으면 false 로 남아 있어서 다음에 알린다.
			root.remove("hinted");
			check(!hintShownAfter(context, file, root.toString(), hint), "이미 쓰던 사람에게 메뉴 키를 알렸습니다");
			root.addProperty("hinted", false);
			check(hintShownAfter(context, file, root.toString(), hint) && hinted(file), "월드에 들어가 본 적이 없는 사람에게 메뉴 키를 알리지 않았습니다");

			// 4) 키를 바꿨으면 그 키를, 키를 비웠으면 아무것도 알리지 않는다.
			context.runOnClient(minecraft -> CafeteriaClient.menuKey.setKey(InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_F9)));
			Component changed = context.computeOnClient(minecraft -> Component.translatable("cafeteria.message.menu_hint", CafeteriaClient.menuKey.getTranslatedKeyMessage()));
			check(!changed.equals(hint) && hintShownAfter(context, file, root.toString(), changed), "바꾼 메뉴 키를 알리지 않았습니다");
			context.runOnClient(minecraft -> CafeteriaClient.menuKey.setKey(InputConstants.UNKNOWN));
			Component none = context.computeOnClient(minecraft -> Component.translatable("cafeteria.message.menu_hint", CafeteriaClient.menuKey.getTranslatedKeyMessage()));
			check(!hintShownAfter(context, file, root.toString(), none), "메뉴 키가 없는데 안내가 나왔습니다");

			Files.writeString(file, original, StandardCharsets.UTF_8);
			context.runOnClient(minecraft -> ConfigManager.load());
		} catch (java.io.IOException e) {
			throw new AssertionError("설정 파일을 다룰 수 없습니다: " + file, e);
		} finally {
			context.runOnClient(minecraft -> CafeteriaClient.menuKey.setKey(key));
		}

		clearOverlayMessage(context);
	}

	private static boolean hinted(Path file) throws java.io.IOException {
		com.google.gson.JsonElement value = com.google.gson.JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject().get("hinted");
		return value != null && value.getAsBoolean();
	}

	/** 설정 파일이 이 내용일 때 게임을 켜고 월드에 들어가면 그 안내가 나오는지. */
	private static boolean hintShownAfter(ClientGameTestContext context, Path file, String config, Component hint) throws java.io.IOException {
		Files.writeString(file, config, StandardCharsets.UTF_8);
		clearOverlayMessage(context);
		context.runOnClient(minecraft -> ConfigManager.load());
		context.waitTicks(3);
		return overlayShows(context, hint);
	}

	private static boolean overlayShows(ClientGameTestContext context, String key) {
		return overlayShows(context, Component.translatable(key));
	}

	/**
	 * 핫바 위 알림이 이 글인지. 알림 글자는 Hud 의 비공개 필드라서,
	 * Component 형식의 필드(알림, 제목, 부제목) 가운데 그 글과 같은 것이 있는지 본다.
	 */
	private static boolean overlayShows(ClientGameTestContext context, Component message) {
		return context.computeOnClient(minecraft -> {
			for (Field field : Hud.class.getDeclaredFields()) {
				if (field.getType() == Component.class && !java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
					try {
						field.setAccessible(true);

						if (message.equals(field.get(minecraft.gui.hud))) {
							return true;
						}
					} catch (IllegalAccessException e) {
						throw new AssertionError("핫바 위 알림을 읽을 수 없습니다", e);
					}
				}
			}

			return false;
		});
	}

	/** 핫바 위 알림을 비운다. 다음 알림이 새로 뜬 것인지 볼 수 있게. */
	private static void clearOverlayMessage(ClientGameTestContext context) {
		context.runOnClient(minecraft -> minecraft.gui.hud.setOverlayMessage(Component.empty(), false));
	}

	/** 낮은 화염: 불이 붙은 상태에서 켜기 전/후 화면을 남긴다. */
	private static void testLowFire(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("effect give @a minecraft:fire_resistance 120 0 true");
		server.runCommand("execute at @a run setblock ~ ~ ~ minecraft:fire");
		context.waitFor(minecraft -> minecraft.player.isOnFire(), 200);
		context.waitTicks(5);
		context.takeScreenshot("fire-normal");
		context.runOnClient(minecraft -> {
			Modules.LOW_FIRE.setEnabled(true);
			Modules.LOW_FIRE.amount.set(100.0);
		});
		context.waitTicks(3);
		context.takeScreenshot("fire-low");
		check(near(Modules.LOW_FIRE.offset(), 0.5), "낮은 화염 100% 의 이동 거리가 다릅니다");
		context.runOnClient(minecraft -> Modules.LOW_FIRE.setEnabled(false));
		check(near(Modules.LOW_FIRE.offset(), 0.0), "낮은 화염을 껐는데 이동 거리가 남아 있습니다");
		server.runCommand("execute at @a run setblock ~ ~ ~ minecraft:air");
	}

	/**
	 * 안개 제거: 공중에 통로를 만들어 26.5칸 앞 끝에 연두색 벽을 세우고, 통로를 용암·물로 채운 채 화면 한가운데의 색을 잰다.
	 * 끄면 벽이 안개에 묻히고, 켜면 공기 중에서 본 색 그대로여야 한다 (물속 무늬가 남아 있으면 파란색이 10 가까이 올라간다).
	 * 통로를 바다 랜턴으로 만들어 블록 밝기가 최대로 고정되므로 공기·물·용암 속에서 벽의 밝기가 같다.
	 * 26.3 은 공기 중에도 환경 안개가 0칸에서 시작해 1024칸에서 끝나서 (fog.glsl 은 그 사이를 곧게 섞는다) 26.5칸 앞의 벽에 안개 색이 2.6% 섞인다.
	 * 그래서 맑은 공기 중의 색은 안개 제거를 켠 채로 잰다 (거리 스위치가 공기 중의 환경 안개를 없앤다. 3) 에서 확인한다).
	 */
	private static void testNoFog(ClientGameTestContext context, TestInput input, TestServerContext server, TestServerConnection clientWorld) {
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
			hideHud(minecraft, true);
			return before;
		});
		context.waitTicks(5);
		clientWorld.waitForChunksRender();
		// 맑은 공기 중의 색 (위 설명: 26.3 은 공기 중에도 안개가 조금 섞이므로 안개 제거를 켜고 잰다).
		context.runOnClient(minecraft -> Modules.NO_FOG.setEnabled(true));
		context.waitTicks(3);
		int[] wall = centerColor(context, "fog-wall-air");
		check(isLime(wall), "안개 검사용 벽이 화면 가운데에 보이지 않습니다: " + Arrays.toString(wall));
		context.runOnClient(minecraft -> Modules.NO_FOG.setEnabled(false));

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
		// 26.3 의 안개 값(FogData)은 지형의 환경 안개와 렌더 거리 안개, 하늘 안개를 한꺼번에 담는다.
		FogData cleared = fog(context);
		check(cleared.environmentalStart >= NoFogModule.FAR_START && cleared.renderDistanceStart >= NoFogModule.FAR_START, "거리 안개가 없어지지 않았습니다: " + fogText(cleared));
		check(cleared.skyEnd <= 192.0F, "하늘의 안개까지 없어졌습니다: " + fogText(cleared));
		context.runOnClient(minecraft -> Modules.NO_FOG.distance.set(false));
		FogData kept = fog(context);
		check(kept.renderDistanceEnd <= 192.0F, "거리 스위치를 껐는데 안개가 없어졌습니다: " + fogText(kept));
		context.runOnClient(minecraft -> Modules.NO_FOG.distance.reset());

		context.runOnClient(minecraft -> {
			Modules.NO_FOG.setEnabled(false);
			Modules.NO_FOG.resetSettings();
			hideHud(minecraft, false);
			minecraft.options.particles().set(particles);
		});
		server.runCommand("effect clear @a minecraft:fire_resistance");
		server.runCommand("execute as @a at @s run tp @s ~ ~-20 ~");
		server.runCommand(here + "fill ~-1 ~19.5 ~-27 ~1 ~22.5 ~1 minecraft:air");
		context.waitTicks(5);
	}

	/** 스크린샷을 찍어 화면 한가운데 5x5 픽셀의 평균 색(빨강, 초록, 파랑)을 돌려준다. */
	private static int[] centerColor(ClientGameTestContext context, String name) {
		BufferedImage image = readImage(context.takeScreenshot(name));
		int[] sum = new int[3];

		for (int y = -2; y <= 2; y++) {
			for (int x = -2; x <= 2; x++) {
				int rgb = image.getRGB(image.getWidth() / 2 + x, image.getHeight() / 2 + y);
				sum[0] += rgb >> 16 & 0xFF;
				sum[1] += rgb >> 8 & 0xFF;
				sum[2] += rgb & 0xFF;
			}
		}

		return new int[] {sum[0] / 25, sum[1] / 25, sum[2] / 25};
	}

	/**
	 * 카메라를 아주 조금(1픽셀) 돌렸다가 되돌린다. Sodium 은 카메라가 움직여야 그릴 청크 목록을 다시 만들어서,
	 * 가만히 선 채로 안개만 걷히면 안개 밖에 있던 청크가 바로 나타나지 않는다 (0.6.13 에서 확인).
	 * 화면을 닫은 뒤의 첫 이동은 바닐라가 무시해서 한쪽으로만 돌아갈 수도 있다. 벽 색이 고르므로 재는 값은 같다.
	 */
	private static void nudgeCamera(ClientGameTestContext context, TestInput input) {
		input.moveCursor(1.0, 0.0);
		context.waitTicks(2);
		input.moveCursor(-1.0, 0.0);
		context.waitTicks(8);
	}

	/**
	 * 안개 검사용 벽(연두색 콘크리트)의 색인지. 통로 끝이라 모서리 그늘이 져서 [44, 79, 11] 쯤으로 보인다.
	 * 안개 색(주황, 파랑)이나 하늘색과는 겹치지 않는다.
	 */
	private static boolean isLime(int[] color) {
		return color[1] > color[0] + 20 && color[1] > color[2] + 40;
	}

	private static boolean sameColor(int[] actual, int[] expected) {
		return Math.abs(actual[0] - expected[0]) <= 4 && Math.abs(actual[1] - expected[1]) <= 4 && Math.abs(actual[2] - expected[2]) <= 4;
	}

	/** 이 효과를 받은 동안에는 안개 제거가 켜져 있어도 바닐라의 안개 그대로인지 확인한다 (실명은 끝 거리 5칸, 어둠은 15칸 이상). */
	private static void checkEffectFogKept(ClientGameTestContext context, TestServerContext server, Holder<MobEffect> effect, String id, String label) {
		server.runCommand("effect give @a minecraft:" + id + " 30 0 true");
		context.waitFor(minecraft -> minecraft.player.hasEffect(effect), 200);
		FogData kept = fog(context);
		check(kept.environmentalEnd <= 192.0F && kept.renderDistanceEnd <= 192.0F, label + " 효과의 안개까지 없어졌습니다: " + fogText(kept));
		server.runCommand("effect clear @a minecraft:" + id);
		context.waitFor(minecraft -> !minecraft.player.hasEffect(effect), 200);
	}

	/**
	 * 지금 카메라가 있는 곳에서 바닐라가 쓰게 될 안개 값 (렌더 거리 12청크 = 192칸 기준).
	 * 26.3 에서는 게임 렌더러가 가진 FogRenderer 가 프레임마다 구한다 (그 칸을 형식으로 찾는다).
	 */
	private static FogData fog(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> ((FogRenderer) fieldOfType(minecraft.gameRenderer, FogRenderer.class))
			.setupFog(minecraft.gameRenderer.mainCamera(), 12, minecraft.getDeltaTracker(), 0.0F, minecraft.level, false));
	}

	private static String fogText(FogData fog) {
		return "환경 " + fog.environmentalStart + "~" + fog.environmentalEnd + ", 렌더 거리 " + fog.renderDistanceStart + "~" + fog.renderDistanceEnd
			+ ", 하늘 " + fog.skyEnd + ", 구름 " + fog.cloudEnd;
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
			minecraft.gui.toastManager().clear();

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
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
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
	 * 기본 배치: 모든 요소가 기본 위치·기본 크기일 때 인벤토리 HUD 가 기본으로 켜져 있는 다른 요소와 겹치지 않아야 한다.
	 * 편집 화면에서 잰다. 거기서는 비어 있는 요소(갑옷, 포션, 타이틀 등)도 예시 내용의 크기로 자리를 차지한다.
	 * 갑옷을 입지 않았고 효과도 걸려 있지 않을 때 부른다 (그래야 예시 크기로 잰다).
	 */
	private static void checkInventoryDefaultLayout(ClientGameTestContext context) {
		context.runOnClient(minecraft -> {
			// 알림(토스트)도 오른쪽 위에 뜬다. 스크린샷에서 인벤토리 HUD 를 가리지 않게 치운다.
			minecraft.gui.toastManager().clear();

			for (HudElement element : Modules.HUD) {
				element.resetPosition();
				element.scale.reset();
			}

			Modules.INVENTORY.setEnabled(true);
		});
		context.setScreen(() -> new HudEditScreen(null));
		context.waitTicks(3);
		int[] inventory = elementBox(context, Modules.INVENTORY);
		List<String> overlaps = inventoryOverlaps(context);
		context.takeScreenshot("inventory-hud-default-layout");

		// 이 검사가 겹침을 실제로 잡아내는지: 인벤토리 HUD 를 키스트로크 자리로 옮기면 키스트로크와 겹친다고 나와야 한다.
		int[] keystrokes = elementBox(context, Modules.KEYSTROKES);
		context.runOnClient(minecraft -> Modules.INVENTORY.setPosition(minecraft, keystrokes[0], keystrokes[1], minecraft.gui.screen().width, minecraft.gui.screen().height));
		List<String> moved = inventoryOverlaps(context);
		context.runOnClient(minecraft -> Modules.INVENTORY.resetPosition());

		context.clickScreenButton("gui.done");
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		context.runOnClient(minecraft -> Modules.INVENTORY.setEnabled(false));
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 기본 배치 — 인벤토리 HUD 상자 {}, 겹치는 요소(겹친 크기) {} / 키스트로크 자리로 옮겼을 때 {}",
			Arrays.toString(inventory), overlaps, moved);
		check(moved.stream().anyMatch(overlap -> overlap.startsWith("keystrokes ")), "인벤토리 HUD 를 키스트로크 자리로 옮겼는데 겹침을 찾지 못했습니다: " + moved);
		// 보스바만은 겹친다. 바닐라가 화면 위쪽 가운데에 너비 182로 그리는 자리라서, GUI 너비가 510 보다 좁으면
		// 그 오른쪽 끝이 오른쪽 위에 있는 인벤토리 HUD 의 왼쪽 끝과 겹친다. 이 검사의 화면(427x240)에서는 40x14 이고, 다른 크기로 겹치면 실패한다.
		overlaps.remove("bossbar 40x14");
		check(overlaps.isEmpty(), "기본 위치의 인벤토리 HUD 가 기본으로 켜져 있는 요소와 겹칩니다 (요소와 겹친 크기): " + overlaps + " / 인벤토리 HUD 상자 " + Arrays.toString(inventory));
	}

	/**
	 * 갑옷 HUD 의 기본 자리는 핫바와 키스트로크 사이다: 갑옷 넷과 손에 든 것이 모두 있어도 서버의 10줄 점수판, 핫바, 키스트로크와 겹치지 않는다.
	 * GUI 폭 320 에는 빈 곳이 없어서 화면 안에만 있으면 된다.
	 * 옮긴 적이 없는 사람의 설정 파일에는 옛 기본값(0.995, 0.36)이 적혀 있다. 그것만 새 자리로 읽고 옮긴 자리는 그대로 둔다.
	 */
	private static void testArmorDefaultPlace(ClientGameTestContext context, TestInput input, TestServerContext server) {
		String[] slots = {"armor.head with minecraft:diamond_helmet", "armor.chest with minecraft:diamond_chestplate", "armor.legs with minecraft:diamond_leggings", "armor.feet with minecraft:diamond_boots", "weapon.mainhand with minecraft:netherite_sword"};

		for (String slot : slots) {
			server.runCommand("item replace entity @a " + slot);
		}

		server.runCommand("scoreboard objectives add armorplace dummy {\"text\":\"Sidebar With A Long Title\"}");
		server.runCommand("scoreboard objectives setdisplay sidebar armorplace");

		for (int i = 1; i <= 10; i++) {
			server.runCommand("scoreboard players set PlayerName" + i + " armorplace " + i);
		}

		context.runOnClient(minecraft -> {
			for (HudElement element : List.of(Modules.ARMOR, Modules.KEYSTROKES, Modules.SCOREBOARD)) {
				element.setEnabled(true);
				element.resetPosition();
				element.scale.reset();
			}
		});
		context.waitTicks(10);

		for (int[] size : new int[][] {{427, 240}, {480, 270}, {640, 360}, {960, 540}, {320, 240}}) {
			withGuiSize(context, input, size[0], size[1], () -> {
				context.waitTicks(2);
				int[] armor = elementBox(context, Modules.ARMOR);
				int[] scoreboard = elementBox(context, Modules.SCOREBOARD);
				int[] keystrokes = elementBox(context, Modules.KEYSTROKES);
				int[] hotbar = {size[0] / 2 - 91, size[1] - 39, 182, 39};
				String where = "GUI " + size[0] + "x" + size[1] + " 의 갑옷 HUD " + Arrays.toString(armor);
				context.takeScreenshot("armor-default-" + size[0] + "x" + size[1]);
				check(armor[3] == 84 && context.computeOnClient(Modules.SCOREBOARD::isLive) && scoreboard[3] == 100, "갑옷 다섯 줄이나 점수판 열 줄이 보이지 않아 이 검사가 뜻이 없습니다: " + where + ", 점수판 " + Arrays.toString(scoreboard));
				check(armor[0] >= 0 && armor[1] >= 0 && armor[0] + armor[2] <= size[0] && armor[1] + armor[3] <= size[1], where + " 이(가) 화면 밖으로 나갔습니다");

				if (size[0] > 320) {
					check(!overlaps(armor, scoreboard), where + " 이(가) 점수판을 덮습니다: " + Arrays.toString(scoreboard));
					check(!overlaps(armor, hotbar), where + " 이(가) 핫바를 덮습니다: " + Arrays.toString(hotbar));
					check(!overlaps(armor, keystrokes), where + " 이(가) 키스트로크와 겹칩니다: " + Arrays.toString(keystrokes));
				}
			});
		}

		server.runCommand("scoreboard objectives remove armorplace");

		for (String slot : slots) {
			server.runCommand("item replace entity @a " + slot.split(" ")[0] + " with minecraft:air");
		}

		// 저장된 자리 → 읽은 자리
		checkSavedPlace(context, Modules.ARMOR, 0.995, 0.36, 0.81, 0.995);
		checkSavedPlace(context, Modules.ARMOR, 0.995, 0.37, 0.995, 0.37);
		checkSavedPlace(context, Modules.ARMOR, 0.5, 0.36, 0.5, 0.36);
		checkSavedPlace(context, Modules.KEYSTROKES, 0.995, 0.36, 0.995, 0.36);
		context.waitTicks(5);
	}

	/** 설정 파일에 (x, y) 로 저장된 요소를 읽으면 어느 자리가 되는지 본다. 요소는 부르기 전으로 되돌린다. */
	private static void checkSavedPlace(ClientGameTestContext context, HudElement element, double x, double y, double expectedX, double expectedY) {
		double[] read = context.computeOnClient(minecraft -> {
			JsonObject before = element.toJson();
			JsonObject saved = before.deepCopy();
			saved.addProperty("x", x);
			saved.addProperty("y", y);
			element.fromJson(com.google.gson.JsonParser.parseString(saved.toString()).getAsJsonObject());
			JsonObject after = element.toJson();
			element.fromJson(before);
			return new double[] {after.get("x").getAsDouble(), after.get("y").getAsDouble()};
		});
		check(exactly(read[0], expectedX) && exactly(read[1], expectedY), "저장된 자리 " + x + ", " + y + " 의 " + element.id() + " 을(를) 읽은 자리가 다릅니다: " + Arrays.toString(read) + " (기대 " + expectedX + ", " + expectedY + ")");
	}

	/** 인벤토리 HUD 의 상자가 기본으로 켜져 있는 다른 요소의 상자와 겹친 곳들. "요소 id 너비x높이" (GUI 좌표). */
	private static List<String> inventoryOverlaps(ClientGameTestContext context) {
		int[] inventory = elementBox(context, Modules.INVENTORY);
		List<String> overlaps = new ArrayList<>();

		for (HudElement element : Modules.HUD) {
			if (!defaultHudEnabled(element)) {
				continue;
			}

			int[] box = elementBox(context, element);
			int width = Math.min(inventory[0] + inventory[2], box[0] + box[2]) - Math.max(inventory[0], box[0]);
			int height = Math.min(inventory[1] + inventory[3], box[1] + box[3]) - Math.max(inventory[1], box[1]);

			if (width > 0 && height > 0) {
				overlaps.add(element.id() + " " + width + "x" + height);
			}
		}

		return overlaps;
	}

	/** 인벤토리 HUD(크기 100%)의 index 번째 칸에 아이템이 그려지는 자리를 스크린샷 픽셀로 돌려준다 (왼쪽, 위, 한 변의 길이). */
	private static int[] inventorySlotArea(ClientGameTestContext context, int index) {
		int[] position = position(context, Modules.INVENTORY);
		int scale = context.computeOnClient(minecraft -> (int) minecraft.getWindow().getGuiScale());
		return new int[] {(position[0] + InventoryHud.slotX(index)) * scale, (position[1] + InventoryHud.slotY(index)) * scale, 16 * scale};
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

	/**
	 * 컨테이너 내용물이 이 아이템의 툴팁에 넣는 내용물 글자 줄의 수. 컨테이너 미리보기가 숨기면 0 이다. 게임 스레드에서 부른다.
	 * (26.3 에서는 셜커 상자 블록이 아니라 컨테이너 컴포넌트(ItemContainerContents)가 ItemStack.addToTooltip 으로 넣는다.)
	 */
	private static int shulkerContentLines(ItemStack stack) {
		List<Component> lines = new ArrayList<>();
		stack.addToTooltip(DataComponents.CONTAINER, Item.TooltipContext.EMPTY, TooltipDisplay.DEFAULT, lines::add, TooltipFlag.NORMAL);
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

	/** 렌더 스레드에서 물어본 툴팁 그림. Shift 가 눌렸는지는 렌더 스레드에서만 읽힌다. */
	private static Optional<TooltipComponent> tooltipImage(ClientGameTestContext context, ItemStack stack) {
		return context.computeOnClient(minecraft -> stack.getTooltipImage());
	}

	/** 툴팁 그림이 컨테이너 미리보기면 그 자료, 아니면 null. */
	private static ContainerPreviewTooltip containerPreview(ClientGameTestContext context, ItemStack stack) {
		return tooltipImage(context, stack).orElse(null) instanceof ContainerPreviewTooltip preview ? preview : null;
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
			minecraft.gui.toastManager().clear();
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
		checkHealthBarPlayer(context, villagerId);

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
	 * 체력바가 머리 위 기준점에 놓이는지. 기대 좌표는 그리는 코드를 부르지 않고 카메라 방향과 시야각으로 따로 구한다.
	 * 배경을 끄면 전체 사각형의 위쪽이 곧 이름 줄의 위쪽(기준점)이다. 줌으로 시야각이 바뀐 상태에서도 한 번 더 본다.
	 */
	private static void checkHealthBarPlacement(ClientGameTestContext context, TestInput input, TestServerContext server, int villagerId) {
		check(Modules.HEALTH_BAR.showName.get(), "체력바의 이름 줄은 기본으로 켜져 있어야 합니다");
		context.runOnClient(minecraft -> Modules.HEALTH_BAR.background.set(false));
		context.waitTicks(3);
		double middle = context.computeOnClient(minecraft -> minecraft.getWindow().getGuiScaledWidth()) / 2.0;
		double[] expected = expectedHealthBarPoint(context, villagerId, 1.0, 0.0);
		HealthBarRenderer.Drawn plain = healthBar(context, villagerId);
		check(plain != null, "배경을 끈 체력바가 그려지지 않았습니다");

		// 줌을 하면 보이는 범위가 좁아진다. 줌을 해도 기준점이 화면 안에 남도록 고개를 기준점보다 3도 아래까지 든다.
		double elevation = context.computeOnClient(minecraft -> {
			Entity villager = minecraft.level.getEntity(villagerId);
			Vec3 offset = villager.position().add(0.0, villager.getBbHeight() + 0.5, 0.0).subtract(minecraft.gameRenderer.mainCamera().position());
			return Math.toDegrees(Math.atan2(offset.y, offset.horizontalDistance()));
		});
		turnPlayer(context, server, 0.0, 3.0 - elevation);
		HealthBarRenderer.Drawn before = healthBar(context, villagerId);
		boolean smooth = Modules.ZOOM.smooth.get();
		context.runOnClient(minecraft -> Modules.ZOOM.smooth.set(false));
		input.holdKey(CafeteriaClient.zoomKey);
		context.waitTicks(5);
		double factor = zoomFactor(context);
		double[] zoomedExpected = expectedHealthBarPoint(context, villagerId, factor, 0.0);
		HealthBarRenderer.Drawn zoomed = healthBar(context, villagerId);
		input.releaseKey(CafeteriaClient.zoomKey);
		context.waitTicks(5);
		context.runOnClient(minecraft -> {
			Modules.ZOOM.smooth.set(smooth);
			Modules.HEALTH_BAR.background.reset();
		});
		turnPlayer(context, server, 0.0, 5.0);

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 체력바 자리 — 따로 계산한 기준점 {} / 그려진 것 {} — 줌 {}배: 따로 계산한 기준점 {} / 줌 전 {} / 줌 뒤 {}",
			Arrays.toString(expected), plain, factor, Arrays.toString(zoomedExpected), before, zoomed);
		// 주민이 정면(x 좌표가 같음)에 있으므로 기준점은 화면 가로 한가운데다.
		check(Math.abs(expected[0] - middle) <= 1, "정면에 있는 주민의 기준점을 따로 계산했는데 화면 가운데가 아닙니다: " + Arrays.toString(expected));
		check(Math.abs(centerX(plain) - middle) <= 2, "정면에 있는 주민의 체력바가 화면 가운데에 있지 않습니다: " + plain);
		check(Math.abs(centerX(plain) - expected[0]) <= 2 && Math.abs(plain.top() - expected[1]) <= 3,
			"체력바가 따로 계산한 기준점에 있지 않습니다: " + plain + " / 기대 " + Arrays.toString(expected));
		check(near(factor, Modules.ZOOM.factor.get()), "줌이 걸리지 않아 비교할 수 없습니다: " + factor);
		check(before != null && zoomed != null, "고개를 든 뒤 체력바가 그려지지 않았습니다: 줌 전 " + before + ", 줌 뒤 " + zoomed);
		check(Math.abs(centerX(zoomed) - zoomedExpected[0]) <= 2 && Math.abs(zoomed.top() - zoomedExpected[1]) <= 3,
			"줌한 화면에서 체력바가 따로 계산한 기준점에 있지 않습니다: " + zoomed + " / 기대 " + Arrays.toString(zoomedExpected));
		check(Math.abs(zoomed.top() - before.top()) > 10, "줌을 해도 체력바의 자리가 그대로입니다: " + before.top() + " → " + zoomed.top());
	}

	/**
	 * 엔티티의 체력바 기준점(키보다 0.5칸 위)이 화면의 어디에 오는지를 그리는 코드와 따로 구한다 (GUI 좌표 x, y 와 카메라 앞쪽으로의 거리).
	 * 카메라의 방향 벡터와 시야각만 쓴다. zoom 은 줌 배율(없으면 1), lift 는 기준점을 더 올리는 높이(블록, 없으면 0).
	 * 가만히 서 있을 때만 맞는다 (걷는 흔들림과 달리기 시야각 보정은 넣지 않았다).
	 */
	private static double[] expectedHealthBarPoint(ClientGameTestContext context, int entityId, double zoom, double lift) {
		return context.computeOnClient(minecraft -> {
			Entity entity = minecraft.level.getEntity(entityId);
			Camera camera = minecraft.gameRenderer.mainCamera();
			Vec3 offset = entity.position().add(0.0, entity.getBbHeight() + 0.5 + lift, 0.0).subtract(camera.position());
			double depth = offset.dot(new Vec3(camera.forwardVector()));
			double up = offset.dot(new Vec3(camera.upVector()));
			double right = -offset.dot(new Vec3(camera.leftVector()));
			double tangent = Math.tan(Math.toRadians(minecraft.options.fov().get() / zoom) / 2.0);
			double aspect = (double) minecraft.getWindow().getWidth() / minecraft.getWindow().getHeight();
			double width = minecraft.getWindow().getGuiScaledWidth();
			double height = minecraft.getWindow().getGuiScaledHeight();
			return new double[] {width / 2.0 + right / (depth * tangent * aspect) * width / 2.0, height / 2.0 - up / (depth * tangent) * height / 2.0, depth};
		});
	}

	/**
	 * 칭호보다 앞: 주민에게 보이는 이름표를 주고, 카메라와 주민 머리 위 사이에 불투명한 자홍색 글자 표시 엔티티를 세워 체력바 자리를 덮는다.
	 * 월드 안에 그린 것은 그 뒤에 가려지지만, 체력바는 HUD 단계에서 그리므로 그대로 보여야 한다.
	 * 표시 항목을 끄면 전체 폭이 줄어드는 것도 여기서 본다. 이름이 체력 줄보다 넓어야 이름을 껐을 때 폭이 주는데, 여기서 붙이는 이름표가 그만큼 길다.
	 */
	private static void checkHealthBarOverTitle(ClientGameTestContext context, TestServerContext server, int villagerId) {
		villagerCommand(server, "data merge entity %s {CustomName:'\"체력바 검사용으로 붙인 긴 칭호\"',CustomNameVisible:1b}");
		// 글자 표시는 놓은 자리에서 위쪽으로 그려진다 (3배 크기의 한 줄은 폭 1.9칸, 높이 0.75칸).
		// 카메라에서 1.5칸 앞, 체력바를 보는 시선 위에 그 가운데가 오게 둔다. 글자도 배경과 같은 색이라 전체가 한 가지 색이다.
		// 정렬(alignment)은 기본값이지만 적어 둔다. 빼면 바닐라가 소환할 때 "Not a string" 오류를 로그에 남긴다.
		server.runCommand("execute as @a at @s run summon minecraft:text_display ~ ~1.54 ~1.5 {billboard:\"center\",alignment:\"center\",background:-65281,brightness:{sky:15,block:15},"
			+ "text:'{\"text\":\"MMMM\",\"color\":\"#FF00FF\"}',transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],translation:[0f,0f,0f],scale:[3f,3f,3f]}}");
		context.waitTicks(10);
		BufferedImage covered = readImage(context.takeScreenshot("health-bar-over-title"));
		HealthBarRenderer.Drawn titled = healthBar(context, villagerId);
		check(titled != null, "이름표를 붙인 주민의 체력바가 그려지지 않았습니다");
		int[] fill = colorAt(context, covered, fillCenterX(titled), barCenterY(titled));
		int[] above = colorAt(context, covered, centerX(titled), titled.top() - 4);

		// 체력바를 끄면 같은 자리에 글자 표시가 보인다 (글자 표시가 체력바 자리를 실제로 덮고 있었다는 확인).
		context.runOnClient(minecraft -> Modules.HEALTH_BAR.setEnabled(false));
		context.waitTicks(3);
		int[] uncovered = colorAt(context, readImage(context.takeScreenshot("health-bar-title-only")), fillCenterX(titled), barCenterY(titled));
		context.runOnClient(minecraft -> Modules.HEALTH_BAR.setEnabled(true));
		context.waitTicks(5);

		// 이름, 체력 수치, 방어도를 차례로 끄면 그때마다 전체 폭이 줄어든다.
		float all = healthBarWidth(context, villagerId);
		context.runOnClient(minecraft -> Modules.HEALTH_BAR.showName.set(false));
		context.waitTicks(3);
		float withoutName = healthBarWidth(context, villagerId);
		context.runOnClient(minecraft -> Modules.HEALTH_BAR.showNumber.set(false));
		context.waitTicks(3);
		float withoutNumber = healthBarWidth(context, villagerId);
		context.runOnClient(minecraft -> Modules.HEALTH_BAR.showArmor.set(false));
		context.waitTicks(3);
		float withoutArmor = healthBarWidth(context, villagerId);

		context.runOnClient(minecraft -> {
			Modules.HEALTH_BAR.showName.reset();
			Modules.HEALTH_BAR.showNumber.reset();
			Modules.HEALTH_BAR.showArmor.reset();
		});
		server.runCommand("kill @e[type=minecraft:text_display]");
		villagerCommand(server, "data remove entity %s CustomName");
		villagerCommand(server, "data merge entity %s {CustomNameVisible:0b}");
		context.waitTicks(10);

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 칭호 앞의 체력바 — {} 채운 쪽 {} 사각형 위 {} / 체력바를 끄면 채운 쪽 자리 {} / 전체 폭: 모두 켬 {}, 이름 끔 {}, 수치도 끔 {}, 방어도도 끔 {}",
			titled, Arrays.toString(fill), Arrays.toString(above), Arrays.toString(uncovered), all, withoutName, withoutNumber, withoutArmor);
		check(isMagenta(above), "글자 표시 엔티티가 체력바 자리를 덮고 있지 않아 비교할 수 없습니다 (사각형 바로 위): " + Arrays.toString(above));
		check(isMagenta(uncovered), "글자 표시 엔티티가 체력바 자리를 덮고 있지 않아 비교할 수 없습니다 (체력바를 껐을 때): " + Arrays.toString(uncovered));
		check(isRed(fill), "체력바가 글자 표시 엔티티에 가려졌습니다: " + Arrays.toString(fill));
		check(withoutName < all - 1, "이름을 꺼도 체력바의 전체 폭이 줄지 않습니다: " + all + " → " + withoutName);
		check(withoutNumber < withoutName - 1, "체력 수치를 꺼도 체력바의 전체 폭이 줄지 않습니다: " + withoutName + " → " + withoutNumber);
		check(withoutArmor < withoutNumber - 1, "방어도를 꺼도 체력바의 전체 폭이 줄지 않습니다: " + withoutNumber + " → " + withoutArmor);
	}

	/**
	 * 체력바를 띄우지 않는 조건: 벽 뒤, 투명화, 카메라 뒤, 표시 거리 밖. 조건이 풀리면 다시 뜬다.
	 * 대상이 카메라와 같은 자리에 있을 때도 죽거나 엉뚱한 곳에 그리지 않아야 한다.
	 */
	private static void checkHealthBarVisibility(ClientGameTestContext context, TestServerContext server, int villagerId) {
		// 벽: 플레이어와 주민 사이(1.5~2.5칸 앞)에 눈 높이와 머리 위를 모두 가리는 돌 벽. 둘 다 블록 한가운데에 서 있어서 벽에 끼지 않는다.
		String wall = "execute as @a at @s run fill ~-1 ~1 ~2 ~1 ~3 ~2 minecraft:";
		server.runCommand(wall + "stone");
		context.waitTicks(10);
		boolean behindWall = healthBar(context, villagerId) != null;
		server.runCommand(wall + "air");
		context.waitTicks(10);
		check(!behindWall, "벽 뒤에 있는 주민에게 체력바가 떴습니다");
		check(healthBar(context, villagerId) != null, "벽을 치웠는데 체력바가 다시 뜨지 않습니다");

		villagerCommand(server, "effect give %s minecraft:invisibility 30 0 true");
		context.waitTicks(10);
		boolean invisible = healthBar(context, villagerId) != null;
		villagerCommand(server, "effect clear %s minecraft:invisibility");
		context.waitTicks(10);
		check(!invisible, "투명해진 주민에게 체력바가 떴습니다");
		check(healthBar(context, villagerId) != null, "투명화가 풀렸는데 체력바가 다시 뜨지 않습니다");

		// 등 뒤에 있는 대상은 그리지 않는다 (그대로 계산하면 화면 반대편에 뒤집혀 나온다).
		turnPlayer(context, server, 180.0, 5.0);
		boolean behindCamera = healthBar(context, villagerId) != null;
		turnPlayer(context, server, 0.0, 5.0);
		check(!behindCamera, "등 뒤에 있는 주민의 체력바가 그려졌습니다");
		check(healthBar(context, villagerId) != null, "다시 앞을 봤는데 체력바가 뜨지 않습니다");

		// 주민을 플레이어와 같은 자리에 둔다. 기준점은 카메라 바로 위 0.8칸이다.
		// 수평으로 보면 기준점이 시선과 직각이라 카메라 앞쪽으로의 거리(w)가 0 이다: 0 으로 나누지 않고 그리지 않아야 한다.
		// 똑바로 올려다보면 기준점이 바로 앞 0.8칸이다: 화면 한가운데에 그려져야 한다.
		double middle = context.computeOnClient(minecraft -> minecraft.getWindow().getGuiScaledWidth()) / 2.0;
		villagerCommand(server, "tp %s ~ ~ ~");
		context.waitTicks(10);
		turnPlayer(context, server, 0.0, 0.0);
		HealthBarRenderer.Drawn horizontal = healthBar(context, villagerId);
		turnPlayer(context, server, 0.0, -90.0);
		HealthBarRenderer.Drawn overhead = healthBar(context, villagerId);
		turnPlayer(context, server, 0.0, 5.0);
		villagerCommand(server, "tp %s ~ ~ ~3");
		context.waitTicks(10);
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 주민을 플레이어와 같은 자리에 뒀을 때의 체력바 — 수평으로 볼 때 {} / 올려다볼 때 {}", horizontal, overhead);
		check(horizontal == null, "기준점이 카메라 바로 위(앞쪽 거리 0)에 있는데 체력바가 그려졌습니다: " + horizontal);
		check(overhead != null && Math.abs(centerX(overhead) - middle) <= 2, "바로 위에 있는 기준점을 올려다봤는데 체력바가 화면 가운데에 그려지지 않았습니다: " + overhead);
		check(healthBar(context, villagerId) != null, "주민을 다시 앞에 세웠는데 체력바가 뜨지 않습니다");

		// 표시 거리 8칸: 3칸 앞에서는 뜨고 12칸 앞에서는 뜨지 않는다.
		context.runOnClient(minecraft -> Modules.HEALTH_BAR.distance.set(8.0));
		context.waitTicks(5);
		boolean inRange = healthBar(context, villagerId) != null;
		villagerCommand(server, "tp %s ~ ~ ~12");
		context.waitTicks(10);
		boolean outOfRange = healthBar(context, villagerId) != null;
		villagerCommand(server, "tp %s ~ ~ ~3");
		context.runOnClient(minecraft -> Modules.HEALTH_BAR.distance.reset());
		context.waitTicks(10);
		check(inRange, "표시 거리 8칸 안(3칸)에 있는 주민에게 체력바가 뜨지 않습니다");
		check(!outOfRange, "표시 거리 8칸 밖(12칸)에 있는 주민에게 체력바가 떴습니다");
		check(healthBar(context, villagerId) != null, "주민을 다시 3칸 앞에 세웠는데 체력바가 뜨지 않습니다");
	}

	/**
	 * 대상이 플레이어일 때: 클라이언트에만 있는 가짜 플레이어를 세워서 체력 비율, 흡수 체력 줄, 방어도, 웅크린 상대의 32칸 제한을 확인한다.
	 * 서버는 이 플레이어를 모른다. 어떻게 끝나든 지워서 뒤 검사에 남지 않게 한다.
	 */
	private static void checkHealthBarPlayer(ClientGameTestContext context, int villagerId) {
		context.runOnClient(minecraft -> Modules.HEALTH_BAR.target.set("players"));
		int fakeId = context.computeOnClient(minecraft -> {
			RemotePlayer fake = new RemotePlayer(minecraft.level, new GameProfile(UUID.randomUUID(), "Tester"));
			// 26.3 은 엔티티 번호를 서버만 매긴다: 클라이언트에서 만든 엔티티는 번호가 0(아직 없음)이라 addEntity 에서 실패한다.
			// 서버가 매기는 번호는 1 부터 올라가므로, 서버가 모르는 이 플레이어에게는 겹칠 수 없는 음수를 준다.
			fake.setId(-1);
			// 정면 4칸, 주민과 겹치지 않게 옆(서쪽)으로 1칸.
			fake.snapTo(minecraft.player.getX() - 1.0, minecraft.player.getY(), minecraft.player.getZ() + 4.0);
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
				minecraft.level.getEntity(fakeId).snapTo(minecraft.player.getX(), minecraft.player.getY() + 30.0, minecraft.player.getZ() + 20.0);
			});
			context.waitTicks(5);
			HealthBarRenderer.Drawn high = healthBar(context, fakeId);
			context.runOnClient(minecraft -> minecraft.level.getEntity(fakeId).setShiftKeyDown(true));
			context.waitTicks(5);
			boolean sneaking = healthBar(context, fakeId) != null;
			context.runOnClient(minecraft -> minecraft.level.getEntity(fakeId).setShiftKeyDown(false));
			context.waitTicks(5);
			boolean standing = healthBar(context, fakeId) != null;
			check(high != null, "표시 거리 64칸 안(약 35칸)에 서 있는 플레이어에게 체력바가 뜨지 않습니다");
			// 고개를 들지 않았으므로 이 플레이어는 화면 위쪽 밖에 있다. 화면 밖의 대상은 화면 안이 아니라 화면 밖 좌표에 놓여야 한다.
			check(high.bottom() < 0, "화면 위쪽 밖에 있는 플레이어의 체력바가 화면 안에 놓였습니다: " + high);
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
	 * 26.3 의 GUI 는 깊이 검사가 없고 나중에 그린 것이 겹치는 앞의 것보다 위에 온다. 그래서 체력바를 먼 것부터 그려야 하고, 순서가 틀리면 먼 쪽의 흰 글자가 가까운 쪽의 바 위에 보인다.
	 * (1.21.4 는 깊이로 겹침을 정해서, 두 체력바가 같은 깊이를 쓰게 만든 장면을 대조로 찍었다. 26.3 에는 깊이가 없으므로 그 대신 그린 순서를 직접 본다.)
	 * 가까운 쪽의 바 사각형은 불투명한 어두운 바탕과 채움 색뿐이라, 제대로 덮였으면 그 안에 흰 픽셀이 없다.
	 * 주민에게는 바닐라 이름표가 없으므로, 그 자리에서 보이는 흰 글자는 우리가 그린 주민의 체력바뿐이다.
	 * 같은 사각형을 먼 쪽만 그린 장면과 비교한다 (그 자리에 먼 쪽의 흰 글자가 있어야 덮였는지 잴 수 있다). 들어올 때와 나갈 때 대상은 플레이어다.
	 */
	private static void checkHealthBarOverlap(ClientGameTestContext context, int villagerId, int fakeId) {
		context.runOnClient(minecraft -> {
			minecraft.level.getEntity(fakeId).snapTo(minecraft.player.getX(), minecraft.player.getY(), minecraft.player.getZ() + 1.5);
			Modules.HEALTH_BAR.target.set("living");
		});
		context.waitTicks(5);
		BufferedImage both = readImage(context.takeScreenshot("health-bar-overlap"));
		List<HealthBarRenderer.Drawn> order = healthBars(context);
		HealthBarRenderer.Drawn near = healthBar(context, fakeId);
		HealthBarRenderer.Drawn far = healthBar(context, villagerId);
		int nearIndex = order.indexOf(near);
		int farIndex = order.indexOf(far);

		// 대조: 가까운 쪽을 등 뒤로 치우면 먼 쪽(주민)만 남는다. 같은 자리에 먼 쪽의 흰 글자가 실제로 있는지 본다.
		context.runOnClient(minecraft -> minecraft.level.getEntity(fakeId).snapTo(minecraft.player.getX(), minecraft.player.getY(), minecraft.player.getZ() - 3.0));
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
		int covered = whitePixels(context, both, inside);
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겹친 체력바 — 가까운 것 {} (그린 차례 {}) / 먼 것 {} (그린 차례 {}) / 가까운 바 사각형 안쪽 {} 의 흰 픽셀: 먼 것만 그렸을 때 {}, 둘 다 그렸을 때 {} / 등 뒤로 옮긴 뒤 그린 체력바 {}개",
			near, nearIndex, far, farIndex, Arrays.toString(inside), uncovered, covered, remaining.size());
		check(remaining.stream().noneMatch(drawn -> drawn.entityId() == fakeId),
			"등 뒤로 옮긴 플레이어의 체력바가 아직 그려져서 비교할 수 없습니다: " + remaining.size() + "개");
		check(uncovered >= 50, "먼 체력바의 글자가 가까운 체력바의 바 자리에 걸치지 않아 비교할 수 없습니다: 흰 픽셀 " + uncovered + "개");
		check(farIndex >= 0 && nearIndex > farIndex, "가까운 체력바가 먼 체력바보다 먼저 그려졌습니다 (26.3 의 GUI 는 나중에 그린 것이 위에 옵니다): 가까운 것 " + nearIndex + "번째, 먼 것 " + farIndex + "번째");
		check(covered == 0, "먼 체력바의 글자가 가까운 체력바의 바를 뚫고 보입니다: 흰 픽셀 " + covered + "개");
	}

	/**
	 * 크기와 높이 조정 설정. 같은 대상을 같은 카메라로 보면서 설정만 바꾼다.
	 * 배경을 끄면 전체 사각형의 위쪽이 곧 기준점이라, 높이 조정으로 올라간 양을 따로 계산한 기준점과 바로 비교할 수 있다.
	 */
	private static void checkHealthBarSizeSettings(ClientGameTestContext context, int villagerId) {
		context.runOnClient(minecraft -> Modules.HEALTH_BAR.background.set(false));
		context.waitTicks(3);
		HealthBarRenderer.Drawn normal = healthBar(context, villagerId);
		double[] expected = expectedHealthBarPoint(context, villagerId, 1.0, 0.0);

		context.runOnClient(minecraft -> Modules.HEALTH_BAR.scale.set(2.0));
		context.waitTicks(3);
		HealthBarRenderer.Drawn doubled = healthBar(context, villagerId);

		// 높이 조정 1칸: 기준점이 1칸 올라간다. 카메라에서 조금 멀어지므로 화면에서 움직이는 양은 따로 투영해서 구한다.
		context.runOnClient(minecraft -> {
			Modules.HEALTH_BAR.scale.reset();
			Modules.HEALTH_BAR.offset.set(1.0);
		});
		context.waitTicks(3);
		HealthBarRenderer.Drawn raised = healthBar(context, villagerId);
		double[] raisedExpected = expectedHealthBarPoint(context, villagerId, 1.0, 1.0);

		context.runOnClient(minecraft -> {
			Modules.HEALTH_BAR.offset.reset();
			Modules.HEALTH_BAR.background.reset();
		});
		context.waitTicks(3);

		check(normal != null && doubled != null && raised != null, "설정을 바꾼 뒤 체력바가 그려지지 않았습니다: 기본 " + normal + ", 크기 2배 " + doubled + ", 높이 조정 1칸 " + raised);
		float width = normal.barRight() - normal.barLeft();
		float height = normal.barBottom() - normal.barTop();
		float doubledWidth = doubled.barRight() - doubled.barLeft();
		float doubledHeight = doubled.barBottom() - doubled.barTop();
		double moved = normal.top() - raised.top();
		double expectedMove = expected[1] - raisedExpected[1];
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 체력바 설정 — 바 크기 {}x{} → 크기 2배 {}x{} / 높이 조정 1칸: 위로 {} (따로 계산한 값 {})",
			width, height, doubledWidth, doubledHeight, moved, expectedMove);
		check(Math.abs(doubledWidth - width * 2) <= 1 && Math.abs(doubledHeight - height * 2) <= 1,
			"크기를 2배로 했는데 바의 너비와 높이가 2배가 아닙니다: " + width + "x" + height + " → " + doubledWidth + "x" + doubledHeight);
		check(moved > 0 && Math.abs(moved - expectedMove) <= 1, "높이 조정 1칸으로 올라간 양이 따로 계산한 값과 다릅니다: " + moved + " / 기대 " + expectedMove);
	}

	/**
	 * 내가 탄 엔티티에는 띄우지 않는다. 기준점이 카메라 바로 아래에 놓여서, 띄우면 화면을 덮을 만큼 크게 그려진다.
	 * 돼지를 새로 소환해서 타고 똑바로 내려다본다. 그러면 기준점이 카메라 바로 앞 0.5칸이라, 타고 있다는 것 말고는 그리지 않을 이유가 없다.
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
		context.waitTicks(10);
		boolean riding = context.computeOnClient(minecraft -> minecraft.player.getVehicle() != null && minecraft.player.getVehicle().getId() == pigId);
		double depth = expectedHealthBarPoint(context, pigId, 1.0, 0.0)[2];
		HealthBarRenderer.Drawn mounted = healthBar(context, pigId);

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
		check(depth > 0.05, "탄 돼지의 기준점이 카메라 앞에 있지 않아 비교할 수 없습니다: " + depth);
		check(mounted == null, "내가 탄 돼지에게 체력바가 그려졌습니다: " + mounted);
		check(after, "돼지에서 내렸는데 체력바가 다시 뜨지 않습니다");
		check(context.computeOnClient(minecraft -> minecraft.level.getEntity(pigId)) == null, "검사에 쓴 돼지가 지워지지 않았습니다");
	}

	/** 플레이어 자리에서 명령어를 실행한다. %s 자리에는 플레이어에게 가장 가까운 주민(검사 처음에 세워 둔 것)을 가리키는 선택자가 들어간다. */
	private static void villagerCommand(TestServerContext server, String command) {
		server.runCommand("execute as @a at @s run " + command.replace("%s", "@e[type=minecraft:villager,limit=1,sort=nearest]"));
	}

	/** 플레이어를 제자리에서 돌려 세운다 (yaw 0 이 남쪽, pitch 는 아래쪽이 +). 화면에 반영될 때까지 기다린다. */
	private static void turnPlayer(ClientGameTestContext context, TestServerContext server, double yaw, double pitch) {
		server.runCommand(String.format(Locale.ROOT, "execute as @a at @s run tp @s ~ ~ ~ %.2f %.2f", yaw, pitch));
		context.waitTicks(5);
	}

	/** 플레이어에게 가장 가까운, 이 종류의 엔티티. */
	private static Entity nearestEntity(Minecraft minecraft, Class<? extends Entity> type) {
		Entity nearest = null;

		for (Entity entity : minecraft.level.entitiesForRendering()) {
			if (type.isInstance(entity) && (nearest == null || entity.distanceToSqr(minecraft.player) < nearest.distanceToSqr(minecraft.player))) {
				nearest = entity;
			}
		}

		check(nearest != null, "검사에 쓸 엔티티가 보이지 않습니다: " + type.getSimpleName());
		return nearest;
	}

	private static float entityHealth(Minecraft minecraft, int entityId) {
		return ((LivingEntity) minecraft.level.getEntity(entityId)).getHealth();
	}

	/** 마지막으로 그린 프레임의 체력바 전부. */
	private static List<HealthBarRenderer.Drawn> healthBars(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> HealthBarRenderer.lastDrawn());
	}

	/** 마지막으로 그린 프레임에서 이 엔티티의 체력바. 그려지지 않았으면 null. */
	private static HealthBarRenderer.Drawn healthBar(ClientGameTestContext context, int entityId) {
		return healthBars(context).stream().filter(drawn -> drawn.entityId() == entityId).findFirst().orElse(null);
	}

	/** 마지막으로 그린 프레임에서 이 엔티티의 체력바 전체 폭 (GUI 좌표). */
	private static float healthBarWidth(ClientGameTestContext context, int entityId) {
		HealthBarRenderer.Drawn bar = healthBar(context, entityId);
		check(bar != null, "체력바가 그려지지 않아 폭을 잴 수 없습니다");
		return bar.right() - bar.left();
	}

	private static double centerX(HealthBarRenderer.Drawn bar) {
		return (bar.left() + bar.right()) / 2.0;
	}

	/** 체력바에서 채워진 쪽의 가로 가운데 (GUI 좌표). */
	private static double fillCenterX(HealthBarRenderer.Drawn bar) {
		return bar.barLeft() + (bar.barRight() - bar.barLeft()) * bar.fill() / 2.0;
	}

	private static double barCenterY(HealthBarRenderer.Drawn bar) {
		return (bar.barTop() + bar.barBottom()) / 2.0;
	}

	/** 스크린샷에서 GUI 좌표 (x, y) 에 있는 픽셀의 색 (빨강, 초록, 파랑). */
	private static int[] colorAt(ClientGameTestContext context, BufferedImage image, double x, double y) {
		double scale = context.computeOnClient(minecraft -> minecraft.getWindow().getGuiScale());
		int rgb = image.getRGB(MathUtil.clamp((int) (x * scale), 0, image.getWidth() - 1), MathUtil.clamp((int) (y * scale), 0, image.getHeight() - 1));
		return new int[] {rgb >> 16 & 0xFF, rgb >> 8 & 0xFF, rgb & 0xFF};
	}

	/** 초록이 빨강·파랑보다 60 이상 큰 색 (체력바의 초록 63, 210, 63). 하늘과 풀밭은 여기에 들지 않는다. */
	private static boolean isGreen(int[] color) {
		return color[1] >= color[0] + 60 && color[1] >= color[2] + 60;
	}

	/** 빨강이 초록·파랑보다 60 이상 큰 색 (체력바의 빨강 224, 56, 43). */
	private static boolean isRed(int[] color) {
		return color[0] >= color[1] + 60 && color[0] >= color[2] + 60;
	}

	private static boolean isMagenta(int[] color) {
		return color[0] > 200 && color[2] > 200 && color[1] < 80;
	}

	/**
	 * FastPack (독립 FastPack 모드가 없을 때): 세부 스위치, 리소스팩 화면의 "변경 없이 완료", 설정 화면의 설명 툴팁·동작 버튼·상태 줄, 메뉴 카드, 채팅 알림.
	 * 서버 리소스팩을 실제로 남겨 두는 동작은 여기서 보지 않는다 (ServerResourcePackTest 가 본다).
	 */
	private static void testFastPack(ClientGameTestContext context, TestInput input) {
		// 기본값은 새로 만든 모듈에서 본다.
		FastPackModule fresh = new FastPackModule();
		check(fresh.isEnabled() && fresh.rejoin.get() && fresh.restart.get() && !fresh.reapplyOnDone.get() && fresh.parallel.get() && fresh.chat.get() && !fresh.serverOrder.get(),
			"FastPack 의 기본값이 다릅니다: " + fresh.toJson());
		check(Modules.FASTPACK.toJson().equals(fresh.toJson()), "앞 검사가 FastPack 을 기본 상태가 아닌 채로 두고 끝났습니다: " + Modules.FASTPACK.toJson());
		check(!Modules.FASTPACK.isLocked() && Modules.FASTPACK.lockedReason() == null, "독립 FastPack 모드가 없는데 잠겨 있습니다");
		check(FastPack.active() && FastPack.rejoin() && FastPack.restart() && FastPack.parallel(), "기본 상태인데 FastPack 이 동작하지 않는 것으로 나옵니다");
		check(!FastPack.serverOrder(), "기본 상태인데 \"서버 팩 순서 변경 허용\"이 켜진 것으로 나옵니다");

		// 설정 파일에는 켜짐과 스위치 값만 이 순서로 들어간다. 서버 주소나 팩 경로 같은 기기별 정보가 들어가면 설정을 공유할 때 새어 나간다.
		JsonObject json = Modules.FASTPACK.toJson();
		check(json.keySet().equals(Set.of("enabled", "settings")), "FastPack 의 저장 내용에 켜짐과 설정 말고 다른 것이 있습니다: " + json);
		JsonObject saved = json.getAsJsonObject("settings");
		check(List.copyOf(saved.keySet()).equals(List.of("fastpack_rejoin", "fastpack_restart", "fastpack_reapply_on_done", "fastpack_parallel", "fastpack_chat", "fastpack_server_order")),
			"FastPack 의 설정 목록이 다릅니다: " + saved);
		check(saved.entrySet().stream().allMatch(entry -> entry.getValue().isJsonPrimitive() && entry.getValue().getAsJsonPrimitive().isBoolean()),
			"FastPack 의 설정에 켜고 끄는 값이 아닌 것이 있습니다: " + saved);

		// "게임을 다시 켜도 유지"는 "서버 재접속 때 유지"가 켜져 있어야 하고, 모듈을 끄면 모두 꺼진 것으로 본다.
		context.runOnClient(minecraft -> Modules.FASTPACK.rejoin.set(false));
		check(FastPack.active() && !FastPack.rejoin() && !FastPack.restart() && FastPack.parallel(), "\"서버 재접속 때 유지\"만 껐을 때의 상태가 다릅니다");
		context.runOnClient(minecraft -> {
			Modules.FASTPACK.rejoin.set(true);
			Modules.FASTPACK.restart.set(false);
			Modules.FASTPACK.parallel.set(false);
		});
		check(FastPack.rejoin() && !FastPack.restart() && !FastPack.parallel(), "\"게임을 다시 켜도 유지\"와 \"나눠 받기\"를 껐을 때의 상태가 다릅니다");
		// "서버 팩 순서 변경 허용"은 다른 스위치와 상관없이 켜지고, 모듈을 끄면 꺼진 것으로 본다. 지금은 서버 팩이 없어서 켜도 바뀌는 것이 없다.
		context.runOnClient(minecraft -> {
			Modules.FASTPACK.resetSettings();
			Modules.FASTPACK.serverOrder.set(true);
		});
		check(FastPack.serverOrder(), "\"서버 팩 순서 변경 허용\"을 켰는데 꺼진 것으로 나옵니다");
		context.runOnClient(minecraft -> Modules.FASTPACK.setEnabled(false));
		check(!FastPack.active() && !FastPack.rejoin() && !FastPack.restart() && !FastPack.parallel() && !FastPack.serverOrder(), "모듈을 껐는데 FastPack 이 동작하는 것으로 나옵니다");
		context.runOnClient(minecraft -> {
			Modules.FASTPACK.resetSettings();
			Modules.FASTPACK.setEnabled(true);
		});

		check(FastPack.samePacks(List.of("a", "b"), List.of("a", "b")), "같은 팩 목록을 다르다고 봅니다");
		check(!FastPack.samePacks(List.of("a", "b"), List.of("b", "a")), "순서가 다른 팩 목록을 같다고 봅니다");
		check(!FastPack.samePacks(List.of("a", "b"), List.of("a")) && !FastPack.samePacks(List.of("a"), List.of("a", "b")), "길이가 다른 팩 목록을 같다고 봅니다");
		// 26.3 은 바닐라 팩을 id 가 같은 리소스 두 겹으로 연다. 읽혀 있는 목록에서 이어진 같은 id 는 한 팩이고, 순서는 그대로 따진다.
		check(FastPack.samePacks(List.of("vanilla", "vanilla", "a"), List.of("vanilla", "a")), "여러 겹으로 열린 팩(26.3 의 바닐라 팩)이 있으면 같은 팩 목록을 다르다고 봅니다");
		check(!FastPack.samePacks(List.of("vanilla", "vanilla", "a"), List.of("a", "vanilla")), "여러 겹으로 열린 팩이 있으면 순서가 다른 팩 목록을 같다고 봅니다");
		checkFastPackLogText();

		AtomicInteger reloads = countReloads(context);
		checkFastPackDone(context, reloads);
		checkFastPackSettingsScreen(context, reloads);
		checkFastPackKeeper(context);
		checkFastPackCard(context, input);
		checkFastPackNotices(context);

		// 설정과 켜짐을 기본으로 돌려놓고 저장한다 (화면은 위 검사들이 닫았다).
		context.runOnClient(minecraft -> {
			Modules.FASTPACK.resetSettings();
			Modules.FASTPACK.setEnabled(true);
			minecraft.gui.setScreen(null);
			ConfigManager.save();
		});
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
	}

	/**
	 * 리소스팩 화면의 "변경 없이 완료". 바닐라는 설정에 저장해 둔 팩 목록과 지금 선택된 팩 목록이 다르면 리소스를 다시 읽는다.
	 * 모드가 넣는 숨은 팩은 저장해 둔 목록에 없어서, 게임을 켠 뒤 처음 누르는 완료는 바꾼 것이 없어도 다시 읽게 된다
	 * (26.3 의 Fabric API 는 숨은 팩을 이 비교에서 빼서, 저장해 둔 목록이 비어 있는 새 설정에서만 처음 누르는 완료가 다시 읽는다.
	 * 그래서 검사는 저장해 둔 목록에 없는 팩 이름을 끼워 넣어 그 상황을 만든다. 실행 폴더에 지난번의 options.txt 가 남아 있어도 같다).
	 * FastPack 은 실제로 읽혀 있는 팩과 선택된 팩을 비교해서 이것을 막는다.
	 */
	private static void checkFastPackDone(ClientGameTestContext context, AtomicInteger reloads) {
		// 1) 바닐라라면 다시 읽을 상황을 만들고 확인한다. 아니라면 아래의 "다시 읽지 않았다"가 아무것도 증명하지 못한다.
		// 저장해 둔 목록에 없는 팩 이름을 끼워 넣는다 (5) 와 같은 방법). 저장해 둔 목록이 무엇이었든 두 목록이 달라진다.
		String missing = "cafeteria-test-missing-pack";
		context.runOnClient(minecraft -> minecraft.options.resourcePacks.add(missing));
		openPackScreen(context);
		List<List<String>> first = packListsVanillaCompares(context);
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: FastPack — 첫 완료 전에 바닐라가 비교할 목록: 저장해 둔 팩 {} / 선택된 팩 {}", first.get(0), first.get(1));
		check(!first.get(0).equals(first.get(1)), "바닐라가 리소스를 다시 읽을 상황이 아니라서 \"변경 없이 완료\"를 검사할 수 없습니다: " + first);

		// 2) 바꾼 것이 없으므로 다시 읽지 않는다. 바닐라의 처리 자체는 끝까지 돌아서 저장해 둔 목록이 선택된 목록과 같아진다.
		clickDoneOnPackScreen(context);
		check(reloads.get() == 0, "바꾼 것 없이 완료를 눌렀는데 리소스를 다시 읽었습니다: " + reloads.get() + "번");
		List<List<String>> synced = packListsVanillaCompares(context);
		check(synced.get(0).equals(synced.get(1)), "완료를 눌렀는데 저장해 둔 팩 목록이 선택된 팩 목록으로 바뀌지 않았습니다: " + synced);

		// 3) "변경 없이 완료 시 재적용"을 켜면 바꾼 것이 없어도 다시 읽는다.
		context.runOnClient(minecraft -> Modules.FASTPACK.reapplyOnDone.set(true));
		openPackScreen(context);
		clickDoneOnPackScreen(context);
		check(reloads.get() == 1, "\"변경 없이 완료 시 재적용\"을 켜고 완료를 눌렀는데 리소스를 한 번 다시 읽지 않았습니다: " + reloads.get() + "번");

		// 4) 다시 끄면 다시 읽지 않는다.
		context.runOnClient(minecraft -> Modules.FASTPACK.reapplyOnDone.set(false));
		openPackScreen(context);
		clickDoneOnPackScreen(context);
		check(reloads.get() == 1, "\"변경 없이 완료 시 재적용\"을 껐는데 완료에서 리소스를 다시 읽었습니다: " + reloads.get() + "번");

		// 팩 구성을 실제로 바꾸고 누른 완료는 다시 읽는다 (진짜 변경까지 "변경 없음"으로 삼키면 안 된다). 내용이 없는 팩을 하나 만들어 켰다가 끈다.
		String packName = "cafeteria-test-pack";
		Path packFolder = context.computeOnClient(minecraft -> minecraft.getResourcePackDirectory().resolve(packName));

		try {
			Files.createDirectories(packFolder);
			Files.writeString(packFolder.resolve("pack.mcmeta"), "{\"pack\":{\"pack_format\":46,\"description\":\"Cafeteria test pack\"}}", StandardCharsets.UTF_8);
		} catch (java.io.IOException e) {
			throw new AssertionError("테스트용 리소스팩을 만들 수 없습니다: " + packFolder, e);
		}

		boolean added = context.computeOnClient(minecraft -> {
			minecraft.getResourcePackRepository().reload();
			return minecraft.getResourcePackRepository().addPack("file/" + packName);
		});
		check(added, "테스트용 리소스팩을 켤 수 없어 비교할 수 없습니다");
		openPackScreen(context);
		clickDoneOnPackScreen(context);
		check(reloads.get() == 2, "리소스팩을 하나 켜고 완료를 눌렀는데 리소스를 다시 읽지 않았습니다: " + reloads.get() + "번");
		check(context.computeOnClient(minecraft -> minecraft.getResourcePackRepository().removePack("file/" + packName)), "테스트용 리소스팩이 켜져 있지 않습니다");
		openPackScreen(context);
		clickDoneOnPackScreen(context);
		check(reloads.get() == 3, "리소스팩을 하나 끄고 완료를 눌렀는데 리소스를 다시 읽지 않았습니다: " + reloads.get() + "번");

		try {
			Files.delete(packFolder.resolve("pack.mcmeta"));
			Files.delete(packFolder);
		} catch (java.io.IOException e) {
			throw new AssertionError("테스트용 리소스팩을 지울 수 없습니다: " + packFolder, e);
		}

		// 5) 모듈을 끄면 바닐라의 판단 그대로다. 저장해 둔 목록에 없는 팩 이름을 끼워 넣어 바닐라가 다시 읽을 상황을 만들면, 읽혀 있는 팩이 그대로여도 다시 읽는다.
		context.runOnClient(minecraft -> {
			Modules.FASTPACK.setEnabled(false);
			minecraft.options.resourcePacks.add(missing);
		});
		openPackScreen(context);
		List<List<String>> stale = packListsVanillaCompares(context);
		check(!stale.get(0).equals(stale.get(1)), "없는 팩 이름을 끼워 넣었는데 바닐라가 다시 읽을 상황이 되지 않았습니다: " + stale);
		clickDoneOnPackScreen(context);
		check(reloads.get() == 4, "모듈을 껐는데 바닐라가 다시 읽을 완료에서 다시 읽지 않았습니다: " + reloads.get() + "번");

		// 6) 똑같은 상황에서 모듈이 켜져 있으면 다시 읽지 않는다.
		context.runOnClient(minecraft -> {
			Modules.FASTPACK.setEnabled(true);
			minecraft.options.resourcePacks.add(missing);
		});
		openPackScreen(context);
		clickDoneOnPackScreen(context);
		check(reloads.get() == 4, "모듈을 다시 켰는데 바꾼 것 없는 완료에서 리소스를 다시 읽었습니다: " + reloads.get() + "번");
		check(!context.computeOnClient(minecraft -> minecraft.options.resourcePacks.contains(missing)), "끼워 넣은 팩 이름이 저장해 둔 목록에 남아 있습니다");
	}

	/** 리소스를 다시 읽을 때마다 올라가는 수를 단다 (ServerResourcePackTest 와 같은 방식). 단 뒤에 일어난 것만 센다. */
	private static AtomicInteger countReloads(ClientGameTestContext context) {
		AtomicInteger reloads = new AtomicInteger();
		context.runOnClient(minecraft -> ((ReloadableResourceManager) minecraft.getResourceManager())
			.registerReloadListener((ResourceManagerReloadListener) manager -> reloads.incrementAndGet()));
		return reloads;
	}

	/** 리소스팩 화면을 연다. 완료를 눌렀을 때의 처리는 바닐라의 설정 화면이 넘기는 것과 같다 (고른 팩을 적용하고 화면을 닫는다). ServerResourcePackTest 도 쓴다. */
	static void openPackScreen(ClientGameTestContext context) {
		context.runOnClient(minecraft -> minecraft.gui.setScreen(new PackSelectionScreen(minecraft.getResourcePackRepository(), repository -> {
			minecraft.options.updateResourcePacks(repository);
			minecraft.gui.setScreen(null);
		}, minecraft.getResourcePackDirectory(), Component.translatable("resourcePack.title"))));
		context.waitForScreen(PackSelectionScreen.class);
	}

	/**
	 * 열려 있는 리소스팩 화면의 완료를 누른다. 리소스를 다시 읽기 시작했으면 끝날 때까지 기다린다.
	 * 월드 안에서는 화면이 닫히고, 월드 밖에서는 바닐라가 타이틀 화면으로 돌려보낸다. ServerResourcePackTest 도 쓴다.
	 */
	static void clickDoneOnPackScreen(ClientGameTestContext context) {
		context.clickScreenButton("gui.done");
		context.waitTicks(20);
		context.waitFor(minecraft -> minecraft.gui.overlay() == null, 2400);
		context.waitTicks(5);
		check(context.computeOnClient(minecraft -> minecraft.level == null ? minecraft.gui.screen() instanceof TitleScreen : minecraft.gui.screen() == null), "완료를 눌렀는데 리소스팩 화면이 닫히지 않았습니다");
	}

	/**
	 * 바닐라가 완료에서 비교하는 두 목록: 설정에 저장해 둔 팩 목록과, 지금 선택된 팩 중 자리가 고정되지 않은 것.
	 * 둘이 다르면 바닐라는 리소스를 다시 읽는다. ServerResourcePackTest 도 쓴다.
	 * 26.3 의 Fabric API 는 모드가 넣는 숨은 팩(리소스팩 화면에 나오지 않는 팩)을 이 비교(Options.updateResourcePacks)에서 자리가 고정된 팩으로 쳐서
	 * 저장해 둔 목록에 넣지 않는다. 그래서 숨은 팩도 뺀다.
	 */
	static List<List<String>> packListsVanillaCompares(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> List.of(
			List.copyOf(minecraft.options.resourcePacks),
			minecraft.getResourcePackRepository().getSelectedPacks().stream()
				.filter(pack -> !pack.isFixedPosition() && !(pack instanceof FabricPack fabricPack && fabricPack.fabric$isHidden()))
				.map(Pack::getId).toList()));
	}

	/** 설정 화면: 스위치마다 설명 툴팁이 달리고, 그 아래에 동작 버튼과 상태 줄이 나온다. */
	private static void checkFastPackSettingsScreen(ClientGameTestContext context, AtomicInteger reloads) {
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.FASTPACK));
		context.waitTicks(3);
		context.takeScreenshot("settings-fastpack");

		for (Setting<?> setting : Modules.FASTPACK.settings()) {
			boolean described = context.computeOnClient(minecraft -> {
				AbstractWidget widget = ((ModuleSettingsScreen) minecraft.gui.screen()).settingWidget(setting.id());
				return widget != null && tooltipOf(widget) != null;
			});
			check(described, "설정 화면에서 " + setting.id() + " 의 위젯이나 설명 툴팁을 찾을 수 없습니다");
			// 스위치가 늘어도 화면 밖으로 밀려나지 않는다 (이 화면은 굴릴 수 없다).
			int[] box = context.computeOnClient(minecraft -> {
				AbstractWidget widget = ((ModuleSettingsScreen) minecraft.gui.screen()).settingWidget(setting.id());
				return new int[] {widget.getX(), widget.getY(), widget.getRight(), widget.getBottom(), minecraft.gui.screen().width, minecraft.gui.screen().height};
			});
			check(box[0] >= 0 && box[1] >= 0 && box[2] <= box[4] && box[3] <= box[5], "설정 화면에서 " + setting.id() + " 의 위젯이 화면 밖에 있습니다: " + Arrays.toString(box));
		}

		check(context.computeOnClient(minecraft -> ((ModuleSettingsScreen) minecraft.gui.screen()).settingWidget("fastpack_no_such_setting") == null), "없는 설정의 위젯이 나옵니다");

		// 스위치의 값을 바꾼 뒤에도 설명 툴팁이 남는다: 눌러서 켜고, 휠을 굴려서 다시 끈다.
		// 바닐라의 이 버튼은 값이 바뀔 때마다 툴팁을 다시 정하므로, 화면을 연 직후에만 보면 사라지는 것을 놓친다.
		String switchId = Modules.FASTPACK.reapplyOnDone.id();
		boolean keptAfterClick = context.computeOnClient(minecraft -> {
			AbstractWidget widget = ((ModuleSettingsScreen) minecraft.gui.screen()).settingWidget(switchId);
			double x = widget.getX() + widget.getWidth() / 2.0;
			double y = widget.getY() + widget.getHeight() / 2.0;
			minecraft.gui.screen().mouseClicked(mouse(x, y, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseReleased(mouse(x, y, InputConstants.MOUSE_BUTTON_LEFT));
			return tooltipOf(widget) != null;
		});
		check(Modules.FASTPACK.reapplyOnDone.get(), "설정 화면에서 스위치를 눌렀는데 값이 바뀌지 않았습니다");
		check(keptAfterClick, "스위치를 누른 뒤 설명 툴팁이 사라졌습니다");
		boolean keptAfterScroll = context.computeOnClient(minecraft -> {
			AbstractWidget widget = ((ModuleSettingsScreen) minecraft.gui.screen()).settingWidget(switchId);
			minecraft.gui.screen().mouseScrolled(widget.getX() + widget.getWidth() / 2.0, widget.getY() + widget.getHeight() / 2.0, 0, -1);
			return tooltipOf(widget) != null;
		});
		check(!Modules.FASTPACK.reapplyOnDone.get(), "설정 화면에서 스위치에 휠을 굴렸는데 값이 돌아오지 않았습니다");
		check(keptAfterScroll, "스위치에 휠을 굴린 뒤 설명 툴팁이 사라졌습니다");

		// 남겨 둔 팩이 없으므로 상태 줄은 "없음"이고, 정리 버튼을 눌러도 아무 일도 일어나지 않는다.
		String status = context.computeOnClient(minecraft -> Modules.FASTPACK.status().getString());
		String none = context.computeOnClient(minecraft -> Component.translatable("cafeteria.fastpack.kept_none").getString());
		check(status.equals(none), "남겨 둔 팩이 없는데 상태 줄이 \"없음\"이 아닙니다: " + status);
		int before = reloads.get();
		context.clickScreenButton("cafeteria.action.fastpack_cleanup");
		context.waitTicks(20);
		check(reloads.get() == before && context.computeOnClient(minecraft -> minecraft.gui.overlay() == null && minecraft.gui.screen() instanceof ModuleSettingsScreen),
			"남겨 둔 팩이 없는데 정리 버튼이 리소스를 다시 읽거나 화면을 바꿨습니다");

		// 선택지 버튼·슬라이더·색 버튼의 설명 툴팁도 값을 바꾼 뒤에 남는다.
		// 설명 번역이 있는 그런 설정은 아직 없어서, 설명이 있는 설정의 id 를 빌린 임시 모듈(어디에도 등록되지 않는다)의 설정 화면으로 본다.
		List<Setting<?>> described = Modules.FASTPACK.settings();
		Module borrowed = new Module("gametest_tooltips", false) {
			{
				add(new ModeSetting(described.get(0).id(), "left", "left", "right"));
				add(new NumberSetting(described.get(1).id(), 0.0, 0.0, 10.0, 1.0, ""));
				add(new ColorSetting(described.get(2).id(), ColorSetting.PALETTE[0]));
			}
		};
		context.setScreen(() -> new ModuleSettingsScreen(null, borrowed));

		for (Setting<?> setting : borrowed.settings()) {
			String kind = setting.getClass().getSimpleName();
			String oldValue = setting.toJson().toString();
			boolean[] tooltips = context.computeOnClient(minecraft -> {
				AbstractWidget widget = ((ModuleSettingsScreen) minecraft.gui.screen()).settingWidget(setting.id());
				boolean atOpen = tooltipOf(widget) != null;
				double x = widget.getX() + widget.getWidth() / 2.0;
				double y = widget.getY() + widget.getHeight() / 2.0;
				minecraft.gui.screen().mouseClicked(mouse(x, y, InputConstants.MOUSE_BUTTON_LEFT), false);
				minecraft.gui.screen().mouseReleased(mouse(x, y, InputConstants.MOUSE_BUTTON_LEFT));
				return new boolean[] {atOpen, tooltipOf(widget) != null};
			});
			check(tooltips[0], kind + " 의 위젯에 설명 툴팁이 달리지 않았습니다");

			// 색 버튼은 값을 바로 바꾸지 않고 사용자 지정 색상 화면을 연다. 취소하고 설정 화면으로 돌아온다.
			if (setting instanceof ColorSetting) {
				context.waitForScreen(ColorPickerScreen.class);
				context.clickScreenButton("gui.cancel");
				context.waitForScreen(ModuleSettingsScreen.class);
				continue;
			}

			check(!setting.toJson().toString().equals(oldValue), kind + " 의 위젯을 눌렀는데 값이 바뀌지 않았습니다: " + oldValue);
			check(tooltips[1], kind + " 의 위젯을 누른 뒤 설명 툴팁이 사라졌습니다");
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 설정 화면 — 값을 바꾼 뒤에도 설명 툴팁이 남아 있습니다 (스위치 클릭·휠, 선택지 버튼, 슬라이더, 색 버튼)");
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
	}

	/**
	 * 로그에 남기는 팩 주소와 오류 글에는 호스트만 남아야 한다. 경로와 쿼리에는 플레이어마다 다른 서명이 들어 있을 수 있고,
	 * 로그는 도움을 구할 때 그대로 붙여 넣는 파일이다. 자바의 오류 글에는 받으려던 주소가 통째로 들어가곤 하므로 그것도 본다.
	 */
	private static void checkFastPackLogText() {
		String address = "https://player:secret@packs.example.org:8443/signed/pack.zip?token=abc123#part";
		String host;

		try {
			host = FastPack.host(java.net.URI.create(address).toURL());
		} catch (java.net.MalformedURLException e) {
			throw new AssertionError(e);
		}

		check("packs.example.org".equals(host), "로그에 남길 팩 주소가 호스트가 아닙니다: " + host);

		List<Throwable> errors = List.of(
			new java.io.FileNotFoundException(address),
			new java.io.IOException("Server returned HTTP response code: 403 for URL: " + address),
			new java.io.IOException("redirected from " + address + " to http://[::1]:8080/other/pack.zip?token=abc123"));

		for (Throwable error : errors) {
			String text = FastPack.safeText(error);
			check(text.contains("packs.example.org") && text.startsWith(error.getClass().getName()), "로그에 남길 오류 글에 오류의 종류나 호스트가 없습니다: " + text);

			for (String secret : List.of("player", "secret", "8443", "signed", "pack.zip", "token", "abc123", "part", "8080", "other")) {
				check(!text.contains(secret), "로그에 남길 오류 글에 팩 주소의 호스트가 아닌 부분(" + secret + ")이 남아 있습니다: " + text);
			}
		}

		check(FastPack.safeText(errors.get(2)).contains("[::1]"), "IPv6 주소로 된 호스트가 오류 글에 남지 않았습니다: " + FastPack.safeText(errors.get(2)));
		Throwable plain = new java.io.IOException("받은 크기가 맞지 않음 1/2");
		check(FastPack.safeText(plain).equals(plain.toString()), "주소가 없는 오류 글이 바뀌었습니다: " + FastPack.safeText(plain));
	}

	/**
	 * 남겨 둔 팩을 다루는 쪽(PackKeeper)과의 연결. 실제로 남겨 두는 코드 대신, 남겨 둔 팩이 있다고 답하고 정리 요청을 세는 가짜를 끼워서 본다:
	 * 상태 줄, 정리 버튼, "서버 재접속 때 유지"나 모듈을 끄는 순간의 정리, 그리고 미뤄 둔 리소스 다시 읽기를 틱마다 묻는지.
	 */
	private static void checkFastPackKeeper(ClientGameTestContext context) {
		String server = "pack.example.org";
		AtomicInteger drops = new AtomicInteger();
		AtomicInteger tickEnds = new AtomicInteger();
		PackKeeper real = FastPack.keeper();
		PackKeeper fake = new PackKeeper() {
			@Override
			public String cafeteria$keptServer() {
				return server;
			}

			@Override
			public boolean cafeteria$dropKeptNow() {
				drops.incrementAndGet();
				return true;
			}

			@Override
			public CompletableFuture<Void> cafeteria$enterLocalWorld() {
				return null;
			}

			@Override
			public void cafeteria$reloadIfDeferred() {
				tickEnds.incrementAndGet();
			}
		};
		context.runOnClient(minecraft -> FastPack.setKeeper(fake));
		context.waitTicks(3);
		check(drops.get() == 0, "아무것도 끄지 않았는데 남겨 둔 팩을 정리했습니다: " + drops.get() + "번");
		// 미뤄 둔 리소스 다시 읽기는 틱의 끝에서 시작하므로, 틱마다 한 번씩 물어야 한다.
		check(tickEnds.get() >= 2 && tickEnds.get() <= 4, "3틱 동안 미뤄 둔 리소스 다시 읽기를 틱마다 한 번씩 묻지 않았습니다: " + tickEnds.get() + "번");
		check(server.equals(FastPack.keptServer()), "남겨 둔 팩의 서버 주소가 다릅니다: " + FastPack.keptServer());
		String status = context.computeOnClient(minecraft -> Modules.FASTPACK.status().getString());
		check(status.contains(server), "상태 줄에 남겨 둔 팩의 서버 주소가 없습니다: " + status);
		check(!Modules.FASTPACK.toJson().toString().contains(server), "남겨 둔 팩의 서버 주소가 설정 저장 내용에 들어갑니다: " + Modules.FASTPACK.toJson());

		// "게임을 다시 켜도 유지"만 끄면 남겨 둔 팩은 그대로 둔다.
		context.runOnClient(minecraft -> Modules.FASTPACK.restart.set(false));
		context.waitTicks(3);
		check(drops.get() == 0, "\"게임을 다시 켜도 유지\"만 껐는데 남겨 둔 팩을 정리했습니다: " + drops.get() + "번");

		// "서버 재접속 때 유지"를 끄는 순간 한 번 정리한다. 꺼져 있는 동안 되풀이하지 않고, 다시 켤 때에는 하지 않는다.
		context.runOnClient(minecraft -> Modules.FASTPACK.rejoin.set(false));
		context.waitTicks(5);
		check(drops.get() == 1, "\"서버 재접속 때 유지\"를 껐는데 남겨 둔 팩을 한 번 정리하지 않았습니다: " + drops.get() + "번");
		context.runOnClient(minecraft -> Modules.FASTPACK.rejoin.set(true));
		context.waitTicks(3);
		check(drops.get() == 1, "\"서버 재접속 때 유지\"를 다시 켰는데 남겨 둔 팩을 정리했습니다: " + drops.get() + "번");

		// 모듈을 끄는 것도 "서버 재접속 때 유지"를 끄는 것과 같다.
		context.runOnClient(minecraft -> Modules.FASTPACK.setEnabled(false));
		context.waitTicks(5);
		check(drops.get() == 2, "모듈을 껐는데 남겨 둔 팩을 한 번 정리하지 않았습니다: " + drops.get() + "번");
		context.runOnClient(minecraft -> {
			Modules.FASTPACK.setEnabled(true);
			Modules.FASTPACK.restart.reset();
		});
		context.waitTicks(3);
		check(drops.get() == 2, "모듈을 다시 켰는데 남겨 둔 팩을 정리했습니다: " + drops.get() + "번");

		// 설정 화면: 상태 줄에 서버 주소가 나오고, 정리 버튼이 정리를 요청한다.
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.FASTPACK));
		context.waitTicks(3);
		context.takeScreenshot("settings-fastpack-kept");
		context.clickScreenButton("cafeteria.action.fastpack_cleanup");
		check(drops.get() == 3, "정리 버튼을 눌렀는데 남겨 둔 팩을 정리하지 않았습니다: " + drops.get() + "번");
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		context.runOnClient(minecraft -> FastPack.setKeeper(real));
	}

	/** 메뉴 카드: 스위치로 켜고 끄고, 카드를 누르면 설정 화면이 열린다. */
	private static void checkFastPackCard(ClientGameTestContext context, TestInput input) {
		int[] card = openMenuAt(context, Modules.FASTPACK);
		context.runOnClient(minecraft -> minecraft.gui.screen().mouseClicked(mouse(card[2], card[1] + 12, InputConstants.MOUSE_BUTTON_LEFT), false));
		check(!Modules.FASTPACK.isEnabled(), "스위치를 눌러도 FastPack 이 꺼지지 않았습니다");
		context.runOnClient(minecraft -> minecraft.gui.screen().mouseClicked(mouse(card[2], card[1] + 12, InputConstants.MOUSE_BUTTON_LEFT), false));
		check(Modules.FASTPACK.isEnabled(), "스위치를 다시 눌러도 FastPack 이 켜지지 않았습니다");

		// 커서를 구석으로 치워서 카드가 평소 모습으로 찍히게 한다.
		input.setCursorPos(2, 2);
		context.waitTicks(3);
		context.takeScreenshot("menu-fastpack");

		context.runOnClient(minecraft -> minecraft.gui.screen().mouseClicked(mouse(card[0] + 60, card[1] + 17, InputConstants.MOUSE_BUTTON_LEFT), false));
		context.waitForScreen(ModuleSettingsScreen.class);
		String title = context.computeOnClient(minecraft -> minecraft.gui.screen().getTitle().getString());
		check(title.equals(context.computeOnClient(minecraft -> Modules.FASTPACK.name().getString())), "FastPack 카드를 눌렀는데 다른 설정 화면이 열렸습니다: " + title);
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
	}

	/** 켜고 끄기는 카드의 스위치(와 그 옆의 켜짐·꺼짐 글자)만 받는다. 설정이 없는 카드에는 "설정 ›" 이 없고, 몸통을 눌러도 아무 일이 없다. */
	private static void testCardSwitchOnly(ClientGameTestContext context) {
		int[] card = openMenuAt(context, Modules.INFINITE_CHAT);
		check(hintPixels(context, card) == 0, "설정이 없는 무한 채팅 카드에 \"설정 ›\" 이 있습니다: " + hintPixels(context, card) + "픽셀");
		boolean on = Modules.INFINITE_CHAT.isSwitchedOn();

		for (int button : new int[] {InputConstants.MOUSE_BUTTON_LEFT, InputConstants.MOUSE_BUTTON_RIGHT}) {
			context.runOnClient(minecraft -> minecraft.gui.screen().mouseClicked(mouse(card[0] + 20, card[1] + 28, button), false));
			check(Modules.INFINITE_CHAT.isSwitchedOn() == on, "설정이 없는 카드의 몸통을 눌렀는데 켜짐이 바뀌었습니다 (마우스 버튼 " + button + ")");
			check(context.computeOnClient(minecraft -> minecraft.gui.screen() instanceof CafeteriaScreen), "설정이 없는 카드의 몸통을 눌렀는데 화면이 바뀌었습니다 (마우스 버튼 " + button + ")");
		}

		clickAt(context, card[2], card[1] + 12);
		check(Modules.INFINITE_CHAT.isSwitchedOn() != on, "무한 채팅 카드의 스위치를 눌러도 그대로입니다");
		clickAt(context, card[2], card[1] + 12);
		check(Modules.INFINITE_CHAT.isSwitchedOn() == on, "무한 채팅 카드의 스위치를 다시 눌러도 그대로입니다");

		int[] freelook = openMenuAt(context, Modules.FREELOOK);
		check(hintPixels(context, freelook) > 20, "설정이 있는 프리룩 카드에 \"설정 ›\" 이 없습니다: " + hintPixels(context, freelook) + "픽셀");
		context.setScreen(() -> null);
	}

	/** openMenuAt 이 돌려준 카드의 "설정 ›" 자리에서 그 글자 색(0x6E6E6E)인 픽셀 수. 커서가 카드 위에 있으면 강조색이 되므로 먼저 치운다. */
	private static int hintPixels(ClientGameTestContext context, int[] card) {
		context.getInput().setCursorPos(2, 2);
		int right = context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).cardWidth()) + card[0] - 8;
		int width = context.computeOnClient(minecraft -> minecraft.font.width(Component.translatable("cafeteria.screen.settings")));
		return pixelsOf(context, readImage(context.takeScreenshot("menu-card-hint")), new int[] {right - width, card[1] + 22, width, 9}, 0x6E6E6E);
	}

	/** 스크린샷의 GUI 좌표 상자 {x, y, 너비, 높이} 안에서 색이 rgb 인 픽셀 수. 바닐라 글자는 준 색보다 조금 어둡게 나와서(흰색이 FCFCFC) 채널마다 4 까지 봐준다. */
	private static int pixelsOf(ClientGameTestContext context, BufferedImage image, int[] box, int rgb) {
		int scale = context.computeOnClient(minecraft -> (int) minecraft.getWindow().getGuiScale());
		int count = 0;

		for (int y = Math.max(0, box[1] * scale); y < Math.min(image.getHeight(), (box[1] + box[3]) * scale); y++) {
			for (int x = Math.max(0, box[0] * scale); x < Math.min(image.getWidth(), (box[0] + box[2]) * scale); x++) {
				if (near(image.getRGB(x, y), rgb, 4)) {
					count++;
				}
			}
		}

		return count;
	}

	private static int rgbAt(ClientGameTestContext context, BufferedImage image, int x, int y) {
		int scale = context.computeOnClient(minecraft -> (int) minecraft.getWindow().getGuiScale());
		return image.getRGB(x * scale, y * scale) & 0xFFFFFF;
	}

	/** 카드의 스위치 왼쪽에 켜짐(강조색)·꺼짐(회색) 글자가 있다. 전체 스위치를 끄면 카드가 흐려지지만 글자와 스위치는 저장된 값 그대로다. */
	private static void testCardStateText(ClientGameTestContext context, TestInput input) {
		int[] card = openMenuAt(context, Modules.FREELOOK);
		input.setCursorPos(2, 2);
		int width = context.computeOnClient(minecraft -> Math.max(minecraft.font.width(Component.translatable("cafeteria.screen.on")), minecraft.font.width(Component.translatable("cafeteria.screen.off"))));
		int[] text = {card[2] - 12 - 3 - width, card[1] + 7, width, 9};
		BufferedImage on = readImage(context.takeScreenshot("menu-card-on"));
		context.runOnClient(minecraft -> Modules.FREELOOK.setEnabled(false));
		BufferedImage off = readImage(context.takeScreenshot("menu-card-off"));
		context.runOnClient(minecraft -> {
			Modules.FREELOOK.setEnabled(true);
			MasterSwitch.set(minecraft, false);
		});
		BufferedImage master = readImage(context.takeScreenshot("menu-card-master-off"));
		context.runOnClient(minecraft -> MasterSwitch.set(minecraft, true));
		context.setScreen(() -> null);

		int accent = CafeteriaScreen.ACCENT & 0xFFFFFF;
		check(pixelsOf(context, on, text, accent) > 20 && pixelsOf(context, on, text, 0x8A8A8A) == 0, "켜진 카드의 스위치 옆에 켜짐 글자가 없습니다: " + pixelsOf(context, on, text, accent) + "픽셀");
		check(pixelsOf(context, off, text, 0x8A8A8A) > 20 && pixelsOf(context, off, text, accent) == 0, "꺼진 카드의 스위치 옆에 꺼짐 글자가 없습니다: " + pixelsOf(context, off, text, 0x8A8A8A) + "픽셀");
		int plain = rgbAt(context, on, card[0] + 5, card[1] + 3);
		int dimmed = rgbAt(context, master, card[0] + 5, card[1] + 3);
		check((dimmed & 0xFF) <= (plain & 0xFF) - 8, "전체 스위치를 껐는데 카드가 흐려지지 않았습니다: " + Integer.toHexString(plain) + " → " + Integer.toHexString(dimmed));
		check(pixelsOf(context, master, text, dimmed) == pixelsOf(context, on, text, plain),
			"전체 스위치를 껐더니 카드의 켜짐 글자가 달라졌습니다: 바탕 " + pixelsOf(context, on, text, plain) + " → " + pixelsOf(context, master, text, dimmed) + "픽셀");
		int track = rgbAt(context, master, card[2] - 8, card[1] + 12);
		check((track >> 16 & 0xFF) > (track & 0xFF) + 30, "전체 스위치를 껐더니 켜진 스위치의 강조색이 사라졌습니다: " + Integer.toHexString(track));
	}

	/** 카드의 둘째 줄에 설명이 다 보이면 툴팁이 없고, 잘렸거나 "키 없음"에 자리를 내줬으면 커서를 올렸을 때 설명 전체가 나온다. 잠긴 카드는 잠긴 까닭이 나온다. */
	private static void testCardTooltip(ClientGameTestContext context, TestInput input) {
		openMenuAt(context, Modules.FREELOOK);
		String noKey = context.computeOnClient(minecraft -> Component.translatable("cafeteria.macro.no_key").getString());
		List<String> cut = new ArrayList<>();

		for (int i = 0; i < Modules.ALL.size(); i++) {
			int index = i;
			Module module = Modules.ALL.get(i);
			String[] shown = context.computeOnClient(minecraft -> {
				CafeteriaScreen screen = (CafeteriaScreen) minecraft.gui.screen();
				Component tooltip = screen.cardTooltip(index);
				return new String[] {screen.cardNote(index), tooltip == null ? null : tooltip.getString(), module.description().getString(), module.isLocked() ? Component.translatable(module.lockedReason() + ".desc").getString() : null};
			});

			if (shown[3] != null) {
				check(shown[3].equals(shown[1]), "잠긴 " + module.id() + " 카드의 툴팁이 잠긴 까닭이 아닙니다: " + shown[1]);
			} else if (shown[0].equals(shown[2])) {
				check(shown[1] == null, module.id() + " 카드는 설명이 다 보이는데 툴팁이 있습니다: " + shown[1]);
			} else if (shown[0].equals(noKey)) {
				check(shown[2].equals(shown[1]), "\"" + noKey + "\" 이 적힌 " + module.id() + " 카드의 툴팁이 설명이 아닙니다: " + shown[1]);
			} else {
				cut.add(module.id());
				check(shown[0].endsWith("…") && shown[2].equals(shown[1]), module.id() + " 카드는 설명이 잘렸는데(" + shown[0] + ") 툴팁이 설명 전체가 아닙니다: " + shown[1]);
			}
		}

		check(!cut.isEmpty() && cut.size() < Modules.ALL.size(), "설명이 잘린 카드와 다 보이는 카드가 둘 다 있어야 합니다 (이 검사의 전제): " + cut);
		Module first = Modules.ALL.stream().filter(module -> module.id().equals(cut.get(0))).findFirst().orElseThrow();
		int[] card = openMenuAt(context, first);
		input.setCursorPos(2, 2);
		context.waitTicks(2);
		int plain = tooltipFramePixels(readImage(context.takeScreenshot("menu-card-no-tooltip")));
		int scale = context.computeOnClient(minecraft -> (int) minecraft.getWindow().getGuiScale());
		input.setCursorPos((card[0] + 60) * scale, (card[1] + 26) * scale);
		context.waitTicks(2);
		int hovered = tooltipFramePixels(readImage(context.takeScreenshot("menu-card-tooltip")));
		check(hovered >= plain + 300, "설명이 잘린 " + first.id() + " 카드에 커서를 올렸는데 툴팁이 뜨지 않았습니다: " + plain + " → " + hovered + "픽셀");
		input.setCursorPos(2, 2);
		context.setScreen(() -> null);
	}

	/** 설정 이름으로만 찾은 카드는 둘째 줄에 어느 설정인지 적는다. 이름이나 설명으로 찾은 카드는 설명 그대로다. */
	private static void testCardMatchedSetting(ClientGameTestContext context) {
		openMenuAt(context, Modules.FREELOOK);
		String[] notes = context.computeOnClient(minecraft -> {
			CafeteriaScreen screen = (CafeteriaScreen) minecraft.gui.screen();
			screen.setQuery("전환 속도");
			String setting = screen.cardModule(0).id() + " " + screen.cardNote(0);
			screen.setQuery("줌");
			int zoom = 0;

			while (screen.cardModule(zoom) != Modules.ZOOM) {
				zoom++;
			}

			return new String[] {setting, screen.cardNote(zoom), Modules.ZOOM.description().getString()};
		});
		check(notes[0].equals("zoom 설정: 전환 속도"), "\"전환 속도\" 로 찾은 줌 카드에 걸린 설정이 적히지 않았습니다: " + notes[0]);
		check(notes[2].startsWith(notes[1].replace("…", "")), "이름으로 찾은 줌 카드의 둘째 줄이 설명이 아닙니다: " + notes[1]);
		check(CafeteriaScreen.matchedSetting(Modules.ZOOM, "전환속도") == Modules.ZOOM.speed && CafeteriaScreen.matchedSetting(Modules.ZOOM, "줌") == null
			&& CafeteriaScreen.matchedSetting(Modules.ZOOM, "없는글자xyz") == null && CafeteriaScreen.matchedSetting(Modules.ZOOM, "") == null, "걸린 설정을 잘못 골랐습니다");
		context.setScreen(() -> null);
	}

	/** 제목 옆의 [Cafeteria: 켜짐] 을 누르면 전체 스위치가 꺼지고 파일에도 남는다. 다시 누르면 켜진다. */
	private static void testMasterSwitchButton(ClientGameTestContext context) {
		openMenuAt(context, Modules.FREELOOK);
		int[] center = context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).masterSwitchCenter());

		for (boolean on : new boolean[] {false, true}) {
			clickAt(context, center[0], center[1]);
			check(MasterSwitch.isOn() == on, "전체 스위치 버튼을 눌렀는데 " + (on ? "켜지지" : "꺼지지") + " 않았습니다");
			String text = "Cafeteria: " + (on ? "켜짐" : "꺼짐");
			check(context.computeOnClient(minecraft -> minecraft.gui.screen().children().stream().anyMatch(child -> child instanceof AbstractButton button && button.getMessage().getString().equals(text))), "전체 스위치 버튼의 글자가 \"" + text + "\" 가 아닙니다");

			try {
				JsonObject root = com.google.gson.JsonParser.parseString(Files.readString(FabricLoader.getInstance().getConfigDir().resolve("cafeteria.json"), StandardCharsets.UTF_8)).getAsJsonObject();
				check(root.get("enabled").getAsBoolean() == on, "전체 스위치 버튼을 눌렀는데 설정 파일의 값이 그대로입니다: " + root.get("enabled"));
			} catch (java.io.IOException e) {
				throw new AssertionError("설정 파일을 읽을 수 없습니다", e);
			}
		}

		context.setScreen(() -> null);
	}

	/** 패널의 크기와 [완료] 의 자리는 어느 탭에서도, 검색 중에도 같다. 검색하는 동안에는 탭을 강조하지 않는다. */
	private static void testMenuPanelSize(ClientGameTestContext context) {
		openMenuAt(context, Modules.FREELOOK);
		int[] done = buttonBox(context, "gui.done");
		int[] list = menuList(context);

		for (CafeteriaScreen.Tab tab : CafeteriaScreen.Tab.values()) {
			context.runOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).selectTab(tab));
			check(Arrays.equals(buttonBox(context, "gui.done"), done) && Arrays.equals(menuList(context), list), tab + " 탭에서 패널 크기가 달라졌습니다: [완료] " + Arrays.toString(done) + " → " + Arrays.toString(buttonBox(context, "gui.done")));
			check(tabUnderline(context) > 0, tab + " 탭을 골랐는데 강조된 탭이 없습니다");
		}

		context.runOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).setQuery("표시"));
		check(Arrays.equals(buttonBox(context, "gui.done"), done) && Arrays.equals(menuList(context), list), "검색했더니 패널 크기가 달라졌습니다");
		check(tabUnderline(context) == 0, "검색 중인데 탭이 강조돼 있습니다: " + tabUnderline(context) + "픽셀");
		context.runOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).setQuery(""));
		check(tabUnderline(context) > 0, "검색을 지웠는데 강조된 탭이 없습니다");
		context.setScreen(() -> null);
	}

	/** 카드 목록이 보이는 곳의 {위, 아래}. */
	private static int[] menuList(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> new int[] {((CafeteriaScreen) minecraft.gui.screen()).listTop(), ((CafeteriaScreen) minecraft.gui.screen()).listBottom()});
	}

	/** 탭 줄의 밑줄 자리에서 강조색인 픽셀 수. */
	private static int tabUnderline(ClientGameTestContext context) {
		int y = context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).tabCenter(0)[1]) + 7;
		int width = context.computeOnClient(minecraft -> minecraft.gui.screen().width);
		return pixelsOf(context, readImage(context.takeScreenshot("menu-tab-underline")), new int[] {0, y, width, 2}, CafeteriaScreen.ACCENT & 0xFFFFFF);
	}

	/**
	 * 화면이 좁으면 칸 수를 줄여서, 어느 폭에서도 카드 이름이 잘리지 않고 스위치와 겹치지 않는다. 켜짐·꺼짐 글자는 자리가 있을 때만 적는다.
	 * 제목 줄의 전체 스위치와 검색칸도 겹치지 않는다.
	 */
	private static void testMenuColumns(ClientGameTestContext context, TestInput input) {
		for (int[] size : new int[][] {{640, 360, 3}, {480, 270, 3}, {427, 240, 2}, {320, 240, 2}}) {
			withGuiSize(context, input, size[0], size[1], () -> {
				openMenuAt(context, Modules.FREELOOK);
				String at = "GUI 폭 " + size[0] + ": ";
				context.takeScreenshot("menu-width-" + size[0]);
				int columns = context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).columns());
				check(columns == size[2], at + "카드가 " + columns + "칸입니다 (기대 " + size[2] + "칸)");
				List<String> problems = context.computeOnClient(minecraft -> {
					CafeteriaScreen screen = (CafeteriaScreen) minecraft.gui.screen();
					List<String> found = new ArrayList<>();

					for (int i = 0; i < screen.cardCount(); i++) {
						Module module = screen.cardModule(i);
						int nameRight = screen.cardX(i) + 8 + minecraft.font.width(screen.cardName(i));
						int switchLeft = screen.switchCenterX(i) - 12;

						if (nameRight > switchLeft - 2 || !screen.cardName(i).equals(module.name().getString())) {
							found.add(module.id() + " \"" + screen.cardName(i) + "\" " + nameRight + "/" + switchLeft);
						}
					}

					return found;
				});
				check(problems.isEmpty(), at + "이름이 잘리거나 스위치와 겹치는 카드: " + problems);
				int[] master = context.computeOnClient(minecraft -> {
					int[] center = ((CafeteriaScreen) minecraft.gui.screen()).masterSwitchCenter();
					int[] bounds = new int[3];

					for (var child : minecraft.gui.screen().children()) {
						if (child instanceof AbstractButton button && button.isMouseOver(center[0], center[1])) {
							bounds[0] = button.getX();
							bounds[1] = button.getX() + button.getWidth();
						} else if (child instanceof net.minecraft.client.gui.components.EditBox box) {
							bounds[2] = box.getX();
						}
					}

					return bounds;
				});
				check(master[0] > 0 && master[1] > master[0] && master[1] <= master[2] - 2, at + "전체 스위치 버튼이 없거나 검색칸과 겹칩니다: " + Arrays.toString(master));
				context.setScreen(() -> null);
			});
		}
	}

	/** 창 크기를 바꿔 GUI 를 width x height 로 만들고 test 를 돌린 뒤 되돌린다. GUI 배율을 1 로 두므로 창 크기가 곧 GUI 크기다. */
	private static void withGuiSize(ClientGameTestContext context, TestInput input, int width, int height, Runnable test) {
		int[] window = context.computeOnClient(minecraft -> new int[] {minecraft.getWindow().getWidth(), minecraft.getWindow().getHeight()});
		int scale = context.computeOnClient(minecraft -> minecraft.options.guiScale().get());
		context.runOnClient(minecraft -> minecraft.options.guiScale().set(1));
		input.resizeWindow(width, height);
		context.waitTicks(2);

		try {
			int[] gui = guiSize(context);
			check(gui[0] == width && gui[1] == height, "GUI 크기를 " + width + "x" + height + " 로 바꾸지 못했습니다: " + Arrays.toString(gui));
			test.run();
		} finally {
			// 창을 먼저 되돌린다. 작은 창에서는 배율이 그 창의 최댓값으로 깎인다.
			input.resizeWindow(window[0], window[1]);
			context.waitTicks(2);
			context.runOnClient(minecraft -> {
				minecraft.options.guiScale().set(scale);
				minecraft.resizeGui();
			});
			context.waitTicks(2);
		}
	}

	/** 목록 화면은 게임이 켜져 있는 동안 고른 탭과 스크롤을 기억한다. 검색어는 남지 않고, 검색하느라 바뀐 스크롤도 기억하지 않는다. */
	private static void testMenuPlace(ClientGameTestContext context) {
		CafeteriaScreen.forgetPlace();
		context.setScreen(() -> new HudEditScreen(null));
		context.clickScreenButton("cafeteria.hud_edit.settings");
		context.waitForScreen(CafeteriaScreen.class);
		context.runOnClient(minecraft -> {
			((CafeteriaScreen) minecraft.gui.screen()).selectTab(CafeteriaScreen.Tab.HUD);
			minecraft.gui.screen().mouseScrolled(100, 100, 0, -2);
		});
		double scroll = context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).scroll());
		check(scroll > 0, "HUD 탭이 스크롤되지 않습니다 (이 검사의 전제)");

		for (boolean search : new boolean[] {false, true}) {
			if (search) {
				context.runOnClient(minecraft -> {
					((CafeteriaScreen) minecraft.gui.screen()).setQuery("표시");
					minecraft.gui.screen().mouseScrolled(100, 100, 0, -1);
				});
			}

			context.clickScreenButton("gui.done");
			context.waitForScreen(HudEditScreen.class);
			context.clickScreenButton("cafeteria.hud_edit.settings");
			context.waitForScreen(CafeteriaScreen.class);
			String place = context.computeOnClient(minecraft -> {
				CafeteriaScreen screen = (CafeteriaScreen) minecraft.gui.screen();
				return screen.tab() + " " + screen.scroll() + " " + screen.cardCount();
			});
			check(place.equals("HUD " + scroll + " " + Modules.HUD.size()), (search ? "검색하고 나갔다 " : "배치 화면에 다녀와 ") + "다시 열었더니 탭, 스크롤, 카드 수가 다릅니다: " + place + " (기대 HUD " + scroll + " " + Modules.HUD.size() + ")");
		}

		context.setScreen(() -> null);
		CafeteriaScreen.forgetPlace();
		context.setScreen(() -> new CafeteriaScreen(null));
		check(context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).tab() == CafeteriaScreen.Tab.ALL && ((CafeteriaScreen) minecraft.gui.screen()).scroll() == 0), "기억한 자리를 지웠는데 전체 탭 맨 위가 아닙니다");

		// 검색하는 동안 창을 키워서 목록이 짧아졌어도, 검색을 지웠을 때 목록의 끝을 넘어가 있지 않다.
		TestInput input = context.getInput();
		withGuiSize(context, input, 320, 180, () -> {
			context.runOnClient(minecraft -> {
				minecraft.gui.screen().mouseScrolled(100, 100, 0, -100);
				((CafeteriaScreen) minecraft.gui.screen()).setQuery("표시");
			});
			input.resizeWindow(640, 360);
			context.waitTicks(2);
			double[] places = context.computeOnClient(minecraft -> {
				CafeteriaScreen screen = (CafeteriaScreen) minecraft.gui.screen();
				screen.setQuery("");
				double cleared = screen.scroll();
				screen.mouseScrolled(100, 100, 0, 0);
				return new double[] {cleared, screen.scroll()};
			});
			check(places[0] == places[1] && places[0] > 0, "창을 키운 뒤에 검색을 지웠더니 목록이 끝을 넘어갔습니다: " + places[0] + " (끝 " + places[1] + ")");
		});
		CafeteriaScreen.forgetPlace();
		context.setScreen(() -> null);
	}

	/** 휠 한 칸에 카드 한 줄이 움직이고, 스크롤 막대를 끌면 그만큼 움직이며 양 끝에서 멈춘다. 목록 밖의 카드는 그리지 않는다. Ctrl+F 는 검색칸으로 간다. */
	private static void testMenuScrolling(ClientGameTestContext context, TestInput input) {
		CafeteriaScreen.forgetPlace();
		context.setScreen(() -> new CafeteriaScreen(null));
		int first = context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).cardY(0));
		context.runOnClient(minecraft -> minecraft.gui.screen().mouseScrolled(100, 100, 0, -1));
		check(context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).cardY(0)) == first - 39 && CafeteriaScreen.WHEEL_STEP == 39, "휠 한 칸에 카드 한 줄(39)이 움직이지 않았습니다");
		context.takeScreenshot("menu-scroll-bar");
		int[] drawn = context.computeOnClient(minecraft -> {
			CafeteriaScreen screen = (CafeteriaScreen) minecraft.gui.screen();
			int visible = 0;

			for (int i = 0; i < screen.cardCount(); i++) {
				visible += screen.cardY(i) + 35 > screen.listTop() && screen.cardY(i) < screen.listBottom() ? 1 : 0;
			}

			return new int[] {screen.renderedCards(), visible, screen.cardCount()};
		});
		check(drawn[0] == drawn[1] && drawn[1] < drawn[2], "목록 밖의 카드도 그렸습니다: 그린 카드 " + drawn[0] + ", 보이는 카드 " + drawn[1] + ", 모든 카드 " + drawn[2]);

		// 막대: 누를 수 있는 폭은 8, 누른 채 끌면 막대가 커서를 그대로 따라온다.
		int[] bar = context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).scrollBar());
		check(bar[2] >= 5 && bar[3] >= 12, "스크롤 막대가 너무 작습니다: " + Arrays.toString(bar));
		dragAt(context, bar[0] + 2, bar[1] + bar[3] / 2.0, 0, 20);
		int[] moved = context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).scrollBar());
		check(Math.abs(moved[1] - bar[1] - 20) <= 1, "스크롤 막대를 20 만큼 끌었는데 막대가 " + (moved[1] - bar[1]) + " 만큼 움직였습니다");
		dragAt(context, moved[0] + 2, moved[1] + 4, 0, 500);
		int last = Modules.ALL.size() - 1;
		int[] end = context.computeOnClient(minecraft -> new int[] {((CafeteriaScreen) minecraft.gui.screen()).cardY(last) + 35, ((CafeteriaScreen) minecraft.gui.screen()).listBottom()});
		check(end[0] <= end[1] && end[0] >= end[1] - 10, "스크롤 막대를 끝까지 내렸는데 마지막 카드가 목록 아래 끝에 있지 않습니다: " + Arrays.toString(end));
		int[] low = context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).scrollBar());
		dragAt(context, low[0] + 2, low[1] + 4, 0, -500);
		check(context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).scroll()) == 0, "스크롤 막대를 맨 위로 끌었는데 맨 위가 아닙니다");
		// 막대를 놓은 뒤의 끌기는 목록을 움직이지 않는다.
		context.runOnClient(minecraft -> minecraft.gui.screen().mouseDragged(mouse(low[0] + 2, low[1], InputConstants.MOUSE_BUTTON_LEFT), 0, 30));
		check(context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).scroll()) == 0, "스크롤 막대를 놓았는데 목록이 따라 움직입니다");
		// 막대 밖의 길(트랙)을 누르면 막대가 그 자리로 온다.
		clickAt(context, low[0] + 2, low[1]);
		check(context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).scroll()) > 0, "스크롤 막대의 길을 눌렀는데 움직이지 않았습니다");

		pressWithControl(context, input, InputConstants.KEY_F);
		check(context.computeOnClient(minecraft -> minecraft.gui.screen().getFocused() instanceof net.minecraft.client.gui.components.EditBox), "Ctrl+F 를 눌렀는데 검색칸에 초점이 가지 않았습니다");
		input.typeChars("zoom");
		check(context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).cardModule(0)) == Modules.ZOOM, "Ctrl+F 뒤에 친 글자가 검색칸에 들어가지 않았습니다");
		context.setScreen(() -> null);
		CafeteriaScreen.forgetPlace();
	}

	/** 열린 화면의 첫 글자칸. */
	private static net.minecraft.client.gui.components.EditBox firstEditBox(Minecraft minecraft) {
		for (var child : minecraft.gui.screen().children()) {
			if (child instanceof net.minecraft.client.gui.components.EditBox box) {
				return box;
			}
		}

		throw new AssertionError("화면에 글자칸이 없습니다: " + minecraft.gui.screen());
	}

	private static boolean onScreen(ClientGameTestContext context, Class<?> type) {
		return context.computeOnClient(minecraft -> type.isInstance(minecraft.gui.screen()));
	}

	private static boolean inGame(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> minecraft.gui.screen() == null);
	}

	/**
	 * 메뉴 키(오른쪽 Shift)는 어느 Cafeteria 화면에서든 게임으로 돌아간다. 글자칸에 초점이 있으면 글자를 치는 중이므로(Shift+ㅂ = ㅃ) 닫지 않고,
	 * 세부 화면이 키를 기다리는 중이면 그 키로 정한다. 색 화면은 [취소]처럼 고르던 색을 버린다.
	 */
	private static void testMenuKeyCloses(ClientGameTestContext context, TestInput input) {
		context.setScreen(() -> new CafeteriaScreen(null));
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().setFocused(firstEditBox(minecraft));
			Modules.KOREAN_CHAT.setKorean(true);
		});
		input.holdKey(CafeteriaClient.menuKey);
		input.pressKey(InputConstants.KEY_Q);
		input.typeChar('Q');
		input.releaseKey(CafeteriaClient.menuKey);
		context.waitTick();
		context.runOnClient(minecraft -> Modules.KOREAN_CHAT.setKorean(false));
		check(onScreen(context, CafeteriaScreen.class), "검색칸에 ㅃ 를 치려고 오른쪽 Shift 를 눌렀더니 메뉴가 닫혔습니다");
		String typed = context.computeOnClient(minecraft -> firstEditBox(minecraft).getValue());
		check(typed.equals("ㅃ"), "검색칸에 오른쪽 Shift 와 ㅂ 으로 ㅃ 를 치지 못했습니다: " + typed);

		// 글자를 치다가 카드의 스위치, 탭, 빈 곳을 누르면 더는 치는 중이 아니다 (위젯이 아니어서 바닐라는 초점을 검색칸에 그대로 둔다).
		for (String place : new String[] {"스위치", "탭", "빈 곳"}) {
			int[] card = openMenuAt(context, Modules.INFINITE_CHAT);
			clickEditBox(context);
			input.pressKey(CafeteriaClient.menuKey);
			check(onScreen(context, CafeteriaScreen.class), "검색칸을 누른 바로 뒤에 메뉴 키를 눌렀더니 목록이 닫혔습니다");
			int[] point = switch (place) {
				case "스위치" -> new int[] {card[2], card[1] + 12};
				case "탭" -> context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).tabCenter(0));
				default -> new int[] {card[0] - 3, card[1] + 12};
			};
			clickAt(context, point[0], point[1]);
			input.pressKey(CafeteriaClient.menuKey);
			check(inGame(context), "검색칸을 쓰다가 목록의 다른 곳(" + place + ")을 눌렀는데 메뉴 키로 닫히지 않습니다");
		}

		context.runOnClient(minecraft -> Modules.INFINITE_CHAT.setEnabled(true));

		// 방향키로 값을 바꾸고 Esc 로 돌아온 목록. 바닐라는 키보드를 쓰던 사람의 초점을 첫 위젯(검색칸)에 둔다.
		context.setScreen(() -> new ModuleSettingsScreen(new CafeteriaScreen(null), Modules.ZOOM));
		context.runOnClient(minecraft -> minecraft.gui.screen().setFocused(((ModuleSettingsScreen) minecraft.gui.screen()).settingWidget(Modules.ZOOM.speed.id())));
		input.pressKey(InputConstants.KEY_RIGHT);
		input.pressKey(InputConstants.KEY_ESCAPE);
		context.waitForScreen(CafeteriaScreen.class);
		input.pressKey(CafeteriaClient.menuKey);
		check(inGame(context), "방향키로 값을 바꾸고 목록으로 돌아왔더니 메뉴 키로 닫히지 않습니다");
		context.runOnClient(minecraft -> Modules.ZOOM.speed.reset());

		// 세부 화면: 카드에서 들어왔어도 바로 게임으로 돌아가고, 바꾼 값은 저장된다.
		context.setScreen(() -> new ModuleSettingsScreen(new CafeteriaScreen(null), Modules.ZOOM));
		double changed = Modules.ZOOM.factor.get() == 5.0 ? 6.0 : 5.0;
		context.runOnClient(minecraft -> Modules.ZOOM.factor.set(changed));
		input.pressKey(CafeteriaClient.menuKey);
		check(inGame(context), "세부 화면이 메뉴 키로 닫히지 않습니다: " + context.computeOnClient(minecraft -> String.valueOf(minecraft.gui.screen())));
		check(savedSetting(Modules.ZOOM, Modules.ZOOM.factor.id()).getAsDouble() == changed, "메뉴 키로 닫았더니 바꾼 값이 저장되지 않았습니다");
		context.runOnClient(minecraft -> {
			Modules.ZOOM.factor.reset();
			ConfigManager.save();
		});

		// 키를 기다리는 중이면 닫는 키가 아니라 정하는 키다.
		String label = context.computeOnClient(minecraft -> Component.translatable("cafeteria.screen.key", "").getString());
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.CHAT_SEARCH));
		clickKeyButton(context, label);
		input.pressKey(CafeteriaClient.menuKey);
		check(onScreen(context, ModuleSettingsScreen.class) && KeyMappingHelper.getBoundKeyOf(CafeteriaClient.chatSearchKey).equals(KeyMappingHelper.getBoundKeyOf(CafeteriaClient.menuKey)),
			"키를 기다리는 중에 누른 메뉴 키로 키가 정해지지 않았습니다: " + KeyMappingHelper.getBoundKeyOf(CafeteriaClient.chatSearchKey).getName());
		context.runOnClient(minecraft -> {
			CafeteriaClient.chatSearchKey.setKey(CafeteriaClient.chatSearchKey.getDefaultKey());
			KeyMapping.resetMapping();
			minecraft.options.save();
		});

		// 색 화면: 코드를 치다가 네모에서 색을 고르면 닫는 키다. 고르던 색은 버린다.
		int color = Modules.CHAT_TIME.color.get();
		context.setScreen(() -> new ColorPickerScreen(new ModuleSettingsScreen(null, Modules.CHAT_TIME), Modules.CHAT_TIME.color));
		clickEditBox(context);
		input.pressKey(CafeteriaClient.menuKey);
		check(onScreen(context, ColorPickerScreen.class), "색 코드를 치는 중에 메뉴 키를 눌렀더니 화면이 닫혔습니다");
		int[] square = context.computeOnClient(minecraft -> ((ColorPickerScreen) minecraft.gui.screen()).squareBounds());
		clickAt(context, square[0] + square[2] / 2.0, square[1] + square[2] / 2.0);
		input.pressKey(CafeteriaClient.menuKey);
		check(inGame(context), "색 화면이 메뉴 키로 닫히지 않습니다: " + context.computeOnClient(minecraft -> String.valueOf(minecraft.gui.screen())));
		check(Modules.CHAT_TIME.color.get() == color, "색 화면을 메뉴 키로 닫았더니 고르던 색이 들어갔습니다");

		// 매크로 화면: 글자칸에 초점이 있으면 글자, 빈 곳을 누르거나 그 글자칸이 굴러 나가면 닫는 키. 쓰던 글은 저장된다.
		context.runOnClient(minecraft -> {
			for (int i = 0; i < 12; i++) {
				Modules.MACRO.macros().add(new MacroModule.Macro(InputConstants.KEY_F8, "메뉴 키 검사 " + i));
			}
		});

		for (boolean wheel : new boolean[] {false, true}) {
			context.setScreen(() -> new MacroScreen(null));
			clickEditBox(context);
			input.pressKey(CafeteriaClient.menuKey);
			check(onScreen(context, MacroScreen.class), "매크로 글을 치는 중에 메뉴 키를 눌렀더니 화면이 닫혔습니다");
			int[] panel = context.computeOnClient(minecraft -> ((MacroScreen) minecraft.gui.screen()).panelBounds());

			if (wheel) {
				context.runOnClient(minecraft -> minecraft.gui.screen().mouseScrolled(panel[0] + panel[2] / 2.0, panel[1] + panel[3] / 2.0, 0, -12));
			} else {
				clickAt(context, panel[0] + 4, panel[1] + 4);
			}

			input.pressKey(CafeteriaClient.menuKey);
			check(inGame(context), "매크로 글을 치다가 " + (wheel ? "목록을 굴렸는데" : "빈 곳을 눌렀는데") + " 메뉴 키로 닫히지 않습니다: " + context.computeOnClient(minecraft -> String.valueOf(minecraft.gui.screen())));
		}

		context.runOnClient(minecraft -> {
			Modules.MACRO.macros().clear();
			ConfigManager.save();
		});
	}

	/** 저장된 cafeteria.json 에서 그 모듈의 설정값. */
	private static com.google.gson.JsonElement savedSetting(Module module, String setting) {
		Path file = FabricLoader.getInstance().getConfigDir().resolve("cafeteria.json");

		try {
			return com.google.gson.JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("modules").getAsJsonObject(module.id()).getAsJsonObject("settings").get(setting);
		} catch (java.io.IOException e) {
			throw new AssertionError("설정 파일을 읽을 수 없습니다: " + file, e);
		}
	}

	/**
	 * 배치 화면은 메뉴 키를 뗄 때 닫힌다. 오른쪽 Shift 가 메뉴 키이면서 "맞춤"과 "10칸씩"의 Shift 이기도 하기 때문이다.
	 * 메뉴를 연 그 누름을 떼는 것, 누르고 있는 동안 되풀이해서 오는 입력(Windows), 누른 채 끌거나 방향키로 옮긴 것으로는 닫히지 않는다.
	 */
	private static void testMenuKeyInHudEditor(ClientGameTestContext context, TestInput input) {
		input.holdKey(CafeteriaClient.menuKey);
		context.waitForScreen(HudEditScreen.class);
		repeatMenuKey(context);
		input.releaseKey(CafeteriaClient.menuKey);
		context.waitTick();
		check(onScreen(context, HudEditScreen.class), "메뉴를 연 키를 떼었더니 배치 화면이 닫혔습니다");

		// 오른쪽 Shift 를 누른 채 방향키: 10칸씩 움직이고, 떼어도 닫히지 않는다.
		int[] box = elementBox(context, Modules.FPS);
		clickAt(context, box[0] + 3, box[1] + 3);
		input.holdKey(CafeteriaClient.menuKey);
		check(onScreen(context, HudEditScreen.class), "배치 화면에서 메뉴 키를 누르자마자 닫혔습니다. Shift+방향키를 쓸 수 없습니다");
		int[] before = position(context, Modules.FPS);
		pressKeyWithModifiers(context, InputConstants.KEY_DOWN);
		int[] after = position(context, Modules.FPS);
		check(after[1] == before[1] + 10, "오른쪽 Shift 를 누른 채 방향키로 10칸 움직이지 않습니다: " + Arrays.toString(before) + " → " + Arrays.toString(after));
		repeatMenuKey(context);
		input.releaseKey(CafeteriaClient.menuKey);
		context.waitTick();
		check(onScreen(context, HudEditScreen.class), "오른쪽 Shift 를 누른 채 방향키로 옮기고 떼었더니 배치 화면이 닫혔습니다");

		// 오른쪽 Shift 를 누른 채 끌기.
		int[] grab = elementBox(context, Modules.FPS);
		input.holdKey(CafeteriaClient.menuKey);
		dragAt(context, grab[0] + 3, grab[1] + 3, 30, 30);
		repeatMenuKey(context);
		input.releaseKey(CafeteriaClient.menuKey);
		context.waitTick();
		check(onScreen(context, HudEditScreen.class), "오른쪽 Shift 를 누른 채 끌고 떼었더니 배치 화면이 닫혔습니다");

		// 아무것도 하지 않고 눌렀다 떼면 닫힌다.
		input.holdKey(CafeteriaClient.menuKey);
		context.waitTick();
		check(onScreen(context, HudEditScreen.class), "메뉴 키를 떼기도 전에 배치 화면이 닫혔습니다");
		input.releaseKey(CafeteriaClient.menuKey);
		context.waitTick();
		check(inGame(context), "배치 화면에서 메뉴 키를 눌렀다 떼었는데 닫히지 않습니다");
		context.runOnClient(minecraft -> {
			Modules.FPS.resetPosition();
			ConfigManager.save();
		});
	}

	/** 메뉴 키를 누르고 있을 때 되풀이해서 오는 입력 하나. */
	private static void repeatMenuKey(ClientGameTestContext context) {
		repeatKey(context, KeyMappingHelper.getBoundKeyOf(CafeteriaClient.menuKey).getValue());
	}

	/** 누르고 있는 키가 되풀이해서 들어온 입력을 보낸다. */
	private static void repeatKey(ClientGameTestContext context, int key) {
		context.runOnClient(minecraft -> minecraft.keyboardHandler.keyPress(minecraft.getWindow().handle(), InputConstants.REPEAT, key(key, heldModifiers(minecraft))));
	}

	/** 화면의 첫 글자칸을 마우스로 누른다. */
	private static void clickEditBox(ClientGameTestContext context) {
		int[] point = context.computeOnClient(minecraft -> new int[] {firstEditBox(minecraft).getX() + 5, firstEditBox(minecraft).getY() + 8});
		clickAt(context, point[0], point[1]);
	}

	/** 열린 화면에서 보이는 위젯들의 {왼쪽, 위, 폭, 높이} 와 글자. */
	private static Map<String, int[]> visibleWidgets(Minecraft minecraft) {
		Map<String, int[]> boxes = new java.util.LinkedHashMap<>();

		for (var child : minecraft.gui.screen().children()) {
			if (child instanceof AbstractWidget widget && widget.isVisible()) {
				boxes.put(boxes.size() + " " + widget.getMessage().getString(), new int[] {widget.getX(), widget.getY(), widget.getWidth(), widget.getHeight()});
			}
		}

		return boxes;
	}

	/** 세부 화면의 패널 {왼쪽, 위, 폭, 높이}. 폭은 360 까지, 높이는 260 까지이고 화면 가운데에 있다. */
	private static int[] settingsPanel(Minecraft minecraft) {
		PanelScreen screen = (PanelScreen) minecraft.gui.screen();
		return screen.panelBounds();
	}

	/** 열려 있는 패널 화면이 GUI size 안에 있고, 보이는 위젯이 모두 패널 안에 있으며 서로 겹치지 않는지 본다. 패널 {왼쪽, 위, 폭, 높이} 를 돌려준다. */
	private static int[] checkPanelLayout(ClientGameTestContext context, String where, int[] size) {
		check(onScreen(context, PanelScreen.class), where + ": 공통 패널을 쓰는 화면이 아닙니다: " + context.computeOnClient(minecraft -> String.valueOf(minecraft.gui.screen())));
		int[] panel = context.computeOnClient(CafeteriaClientGameTest::settingsPanel);
		check(panel[0] >= 0 && panel[1] >= 0 && panel[0] + panel[2] <= size[0] && panel[1] + panel[3] <= size[1], where + ": 패널이 화면 밖으로 나갔습니다 " + Arrays.toString(panel));
		List<Map.Entry<String, int[]>> boxes = List.copyOf(context.computeOnClient(CafeteriaClientGameTest::visibleWidgets).entrySet());

		for (int i = 0; i < boxes.size(); i++) {
			int[] box = boxes.get(i).getValue();
			check(box[0] >= panel[0] && box[1] >= panel[1] && box[0] + box[2] <= panel[0] + panel[2] && box[1] + box[3] <= panel[1] + panel[3],
				where + ": \"" + boxes.get(i).getKey() + "\" 이(가) 패널 " + Arrays.toString(panel) + " 밖에 있습니다 " + Arrays.toString(box));

			for (int j = 0; j < i; j++) {
				check(!overlaps(box, boxes.get(j).getValue()), where + ": \"" + boxes.get(i).getKey() + "\" 와 \"" + boxes.get(j).getKey() + "\" 이(가) 겹칩니다 "
					+ Arrays.toString(box) + " " + Arrays.toString(boxes.get(j).getValue()));
			}
		}

		return panel;
	}

	/**
	 * 설정이 있는 모든 모듈의 세부 화면이 좁은 화면에서도 온전하다: 보이는 위젯은 모두 패널 안에 있고 서로 겹치지 않으며,
	 * 아래 줄의 [기본값으로]·[완료] 와 제목 옆의 [사용] 이 늘 보인다.
	 */
	private static void testSettingsPanelLayout(ClientGameTestContext context, TestInput input) {
		for (int[] size : new int[][] {{640, 360}, {480, 270}, {427, 240}, {320, 240}, {320, 180}}) {
			withGuiSize(context, input, size[0], size[1], () -> {
				for (Module module : Modules.ALL) {
					if (module.settings().isEmpty() && module.actions().isEmpty() && module.keyMapping() == null) {
						continue;
					}

					context.setScreen(() -> new ModuleSettingsScreen(null, module));
					String where = "GUI " + size[0] + "x" + size[1] + " " + module.id();
					int[] panel = checkPanelLayout(context, where, size);
					int[] reset = buttonBox(context, "cafeteria.screen.reset");
					int[] done = buttonBox(context, "gui.done");
					int enabled = context.computeOnClient(minecraft -> ((ModuleSettingsScreen) minecraft.gui.screen()).enabledButton().getY());
					check(reset[1] == done[1] && reset[1] > panel[1] + panel[3] - 30 && enabled < panel[1] + 24, where + ": 아래 줄이나 제목 줄의 자리가 다릅니다: [기본값으로] " + reset[1]
						+ ", [완료] " + done[1] + ", [사용] " + enabled + ", 패널 " + Arrays.toString(panel));
				}
			});
		}

		context.setScreen(() -> null);
	}

	/** 세부 화면은 목록과 같은 짙은 바탕을 깐다. 뒤의 HUD·하트·핫바 글자가 비쳐서 읽기 어렵지 않다: 글이 없는 곳은 어디나 어둡다. */
	private static void testSettingsPanelBackdrop(ClientGameTestContext context) {
		context.getInput().setCursorPos(2, 2);

		for (Module module : List.of(Modules.CLOCK, Modules.ZOOM, Modules.HEALTH_BAR, Modules.HITBOX)) {
			context.setScreen(() -> new ModuleSettingsScreen(null, module));
			BufferedImage image = readImage(context.takeScreenshot("settings-panel-" + module.id()));
			int scale = context.computeOnClient(minecraft -> (int) minecraft.getWindow().getGuiScale());
			int[] panel = context.computeOnClient(CafeteriaClientGameTest::settingsPanel);
			int[] done = buttonBox(context, "gui.done");
			// 아래 줄에서 [완료] 왼쪽의 빈 곳: 바닐라 화면에서는 핫바와 하트가 그대로 보이던 자리다.
			int[] reset = buttonBox(context, "cafeteria.screen.reset");
			int brightest = 0;

			for (int y = done[1] * scale; y < (done[1] + done[3]) * scale; y++) {
				for (int x = (reset[0] + reset[2] + 2) * scale; x < (done[0] - 2) * scale; x++) {
					int rgb = image.getRGB(x, y);
					brightest = Math.max(brightest, Math.max(rgb >> 16 & 0xFF, Math.max(rgb >> 8 & 0xFF, rgb & 0xFF)));
				}
			}

			check(brightest <= 0x14 + 26, module.id() + " 세부 화면의 바탕 뒤가 비칩니다: 가장 밝은 값 " + brightest + " (패널 " + Arrays.toString(panel) + ")");
			int accent = rgbAt(context, image, panel[0] + panel[2] / 2, panel[1]);
			check(accent == (CafeteriaScreen.ACCENT & 0xFFFFFF), module.id() + " 세부 화면 위쪽에 강조선이 없습니다: " + Integer.toHexString(accent));
		}

		context.setScreen(() -> null);
	}

	/** 낮은 화면에서는 가운데가 줄 단위로 굴러간다. 끝까지 내리면 마지막 설정이 보이고, 가려진 위젯은 눌리지 않는다. */
	private static void testSettingsPanelScroll(ClientGameTestContext context, TestInput input) {
		withGuiSize(context, input, 320, 180, () -> {
			Module module = Modules.HEALTH_BAR;
			context.setScreen(() -> new ModuleSettingsScreen(null, module));
			String first = module.settings().get(0).id();
			String last = module.settings().get(module.settings().size() - 1).id();
			check(widgetVisible(context, first) && !widgetVisible(context, last), "낮은 화면인데 첫 설정이 안 보이거나 마지막 설정까지 보입니다");
			int[] panel = context.computeOnClient(CafeteriaClientGameTest::settingsPanel);
			context.runOnClient(minecraft -> minecraft.gui.screen().mouseScrolled(panel[0] + panel[2] / 2.0, panel[1] + panel[3] / 2.0, 0, -50));
			context.takeScreenshot("settings-panel-scrolled");
			check(!widgetVisible(context, first) && widgetVisible(context, last), "끝까지 굴렸는데 마지막 설정이 보이지 않습니다");

			// 휠은 화면을 굴릴 뿐 커서 아래의 설정값을 바꾸지 않는다.
			check(module.settings().stream().allMatch(setting -> setting.get().equals(setting.defaultValue())), "화면을 굴렸더니 설정값이 바뀌었습니다");

			// 가려진 위젯의 자리를 눌러도 값이 바뀌지 않는다.
			Setting<?> hidden = module.settings().stream().filter(setting -> setting instanceof BooleanSetting && !widgetVisible(context, setting.id())).findFirst().orElseThrow();
			Object value = hidden.get();
			int[] at = context.computeOnClient(minecraft -> {
				AbstractWidget widget = ((ModuleSettingsScreen) minecraft.gui.screen()).settingWidget(hidden.id());
				return new int[] {widget.getX() + 4, widget.getY() + 4};
			});
			clickAt(context, at[0], at[1]);
			check(hidden.get().equals(value), "가려진 설정(" + hidden.id() + ")이 눌렸습니다");

			// 초점이 있던 슬라이더도 굴러 나가면 방향키를 받지 않는다.
			NumberSetting slider = (NumberSetting) module.settings().stream().filter(setting -> setting instanceof NumberSetting).findFirst().orElseThrow();
			context.setScreen(() -> new ModuleSettingsScreen(null, module));

			for (int i = 0; i < 20 && !widgetVisible(context, slider.id()); i++) {
				context.runOnClient(minecraft -> minecraft.gui.screen().mouseScrolled(panel[0] + panel[2] / 2.0, panel[1] + panel[3] / 2.0, 0, -1));
			}

			context.runOnClient(minecraft -> {
				minecraft.gui.screen().setFocused(((ModuleSettingsScreen) minecraft.gui.screen()).settingWidget(slider.id()));
				minecraft.gui.screen().mouseScrolled(panel[0] + panel[2] / 2.0, panel[1] + panel[3] / 2.0, 0, -50);
			});

			if (widgetVisible(context, slider.id())) {
				context.runOnClient(minecraft -> minecraft.gui.screen().mouseScrolled(panel[0] + panel[2] / 2.0, panel[1] + panel[3] / 2.0, 0, 50));
			}

			check(!widgetVisible(context, slider.id()), "슬라이더가 굴러 나가지 않았습니다 (이 검사의 전제)");
			input.pressKey(InputConstants.KEY_RIGHT);
			check(slider.get().equals(slider.defaultValue()), "굴러 나간 슬라이더가 방향키에 바뀌었습니다: " + slider.id() + " " + slider.get());
			context.setScreen(() -> null);
		});
	}

	private static boolean widgetVisible(ClientGameTestContext context, String setting) {
		return context.computeOnClient(minecraft -> ((ModuleSettingsScreen) minecraft.gui.screen()).settingWidget(setting).isVisible());
	}

	/** 열린 세부 화면에서 그 설정의 [R] 버튼이 보이는지. 값이 바뀐 줄에만 보인다. */
	private static boolean resetShown(ClientGameTestContext context, Setting<?> setting) {
		return context.computeOnClient(minecraft -> ((ModuleSettingsScreen) minecraft.gui.screen()).resetButton(setting.id()).isVisible());
	}

	/** 기본값과 다른 설정의 줄에만 [R] 이 있고 누르면 그 값만 돌아간다. [기본값으로]는 3초 안에 한 번 더 눌러야 모두 되돌린다. */
	private static void testSettingReset(ClientGameTestContext context) {
		boolean smooth = Modules.ZOOM.smooth.defaultValue();
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.ZOOM));
		context.waitTicks(2);

		for (Setting<?> setting : Modules.ZOOM.settings()) {
			check(!resetShown(context, setting), "기본값인 설정(" + setting.id() + ")에 되돌리기 버튼이 있습니다");
		}

		context.runOnClient(minecraft -> {
			Modules.ZOOM.factor.set(7.0);
			Modules.ZOOM.smooth.set(!smooth);
		});
		context.waitTicks(2);
		check(resetShown(context, Modules.ZOOM.factor) && resetShown(context, Modules.ZOOM.smooth) && !resetShown(context, Modules.ZOOM.speed),
			"바꾼 설정의 줄에만 되돌리기 버튼이 있어야 합니다");
		context.takeScreenshot("settings-reset-buttons");
		String tooltip = context.computeOnClient(minecraft -> tooltipText(minecraft, ((ModuleSettingsScreen) minecraft.gui.screen()).resetButton(Modules.ZOOM.factor.id())));
		String wanted = context.computeOnClient(minecraft -> Component.translatable("cafeteria.screen.reset_value", "4.0x").getString());
		check(tooltip.equals(wanted.replace(" ", "")), "되돌리기 버튼의 툴팁이 \"" + wanted + "\" 이(가) 아닙니다: " + tooltip);
		int[] button = context.computeOnClient(minecraft -> {
			var reset = ((ModuleSettingsScreen) minecraft.gui.screen()).resetButton(Modules.ZOOM.factor.id());
			return new int[] {reset.getX() + 4, reset.getY() + 4};
		});
		clickAt(context, button[0], button[1]);
		context.waitTicks(2);
		check(Modules.ZOOM.factor.get() == 4.0 && Modules.ZOOM.smooth.get() == !smooth, "되돌리기 버튼이 그 값만 되돌리지 않았습니다: " + Modules.ZOOM.factor.get() + ", " + Modules.ZOOM.smooth.get());
		check(!resetShown(context, Modules.ZOOM.factor), "되돌린 설정에 되돌리기 버튼이 남아 있습니다");
		String shown = context.computeOnClient(minecraft -> ((ModuleSettingsScreen) minecraft.gui.screen()).settingWidget(Modules.ZOOM.factor.id()).getMessage().getString());
		check(shown.endsWith("4.0x"), "되돌린 값이 슬라이더에 보이지 않습니다: " + shown);
		check(context.computeOnClient(minecraft -> minecraft.gui.screen().getFocused() == null || minecraft.gui.screen().children().contains(minecraft.gui.screen().getFocused())), "되돌린 뒤 초점이 화면에 없는 위젯에 남아 있습니다");

		// 키도 같은 버튼으로 되돌린다. 키보드로 눌러도 되고, 그러면 초점은 그 키 버튼으로 간다.
		check(!context.computeOnClient(minecraft -> ((ModuleSettingsScreen) minecraft.gui.screen()).resetButton(ModuleSettingsScreen.KEY).isVisible()), "기본 키인데 되돌리기 버튼이 있습니다");
		context.runOnClient(minecraft -> CafeteriaClient.zoomKey.setKey(InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_F9)));
		context.waitTicks(2);
		check(context.computeOnClient(minecraft -> ((ModuleSettingsScreen) minecraft.gui.screen()).resetButton(ModuleSettingsScreen.KEY).isVisible()), "키를 바꿨는데 되돌리기 버튼이 없습니다");
		context.runOnClient(minecraft -> minecraft.gui.screen().setFocused(((ModuleSettingsScreen) minecraft.gui.screen()).resetButton(ModuleSettingsScreen.KEY)));
		context.getInput().pressKey(InputConstants.KEY_RETURN);
		context.waitTicks(2);
		check(CafeteriaClient.zoomKey.isDefault(), "되돌리기 버튼이 키를 되돌리지 않았습니다: " + CafeteriaClient.zoomKey.saveString());
		check(context.computeOnClient(minecraft -> minecraft.gui.screen().getFocused() != null && minecraft.gui.screen().getFocused() == ((ModuleSettingsScreen) minecraft.gui.screen()).settingWidget(ModuleSettingsScreen.KEY)), "키보드로 키를 되돌린 뒤 초점이 키 버튼에 있지 않습니다");

		context.clickScreenButton("cafeteria.screen.reset");
		check(Modules.ZOOM.smooth.get() == !smooth, "기본값으로를 한 번만 눌렀는데 값이 돌아갔습니다");
		buttonBox(context, "cafeteria.screen.reset_again");
		context.waitTicks(61);
		buttonBox(context, "cafeteria.screen.reset");
		check(Modules.ZOOM.smooth.get() == !smooth, "기본값으로를 한 번만 누르고 기다렸는데 값이 돌아갔습니다");
		context.clickScreenButton("cafeteria.screen.reset");
		context.waitTicks(40);
		context.clickScreenButton("cafeteria.screen.reset_again");
		check(Modules.ZOOM.smooth.get() == smooth, "기본값으로를 두 번 눌렀는데 값이 돌아가지 않았습니다");
		buttonBox(context, "cafeteria.screen.reset");
		context.setScreen(() -> null);
	}

	/** 숫자 설정은 휠 한 칸과 방향키 한 번에 한 단위, Shift+방향키로 열 단위 움직인다. 크기는 % 로 적는다. 제목 줄의 스위치는 휠을 받지 않는다. */
	private static void testSettingWheelAndArrows(ClientGameTestContext context, TestInput input) {
		Map<NumberSetting, Module> sliders = new java.util.LinkedHashMap<>();
		sliders.put(Modules.ZOOM.factor, Modules.ZOOM);
		sliders.put(Modules.FPS.scale, Modules.FPS);
		sliders.put(Modules.HEALTH_BAR.offset, Modules.HEALTH_BAR);
		Map<NumberSetting, Double> steps = Map.of(Modules.ZOOM.factor, 0.5, Modules.FPS.scale, 0.01, Modules.HEALTH_BAR.offset, 0.05);

		for (NumberSetting setting : sliders.keySet()) {
			context.setScreen(() -> new ModuleSettingsScreen(null, sliders.get(setting)));
			double start = setting.defaultValue();
			double step = steps.get(setting);
			context.runOnClient(minecraft -> {
				AbstractWidget widget = ((ModuleSettingsScreen) minecraft.gui.screen()).settingWidget(setting.id());
				useMouse(minecraft);
				minecraft.gui.screen().mouseScrolled(widget.getX() + 20, widget.getY() + 10, 0, -1);
			});
			check(Math.abs(setting.get() - (start - step)) < 1.0E-9, setting.id() + ": 휠 한 칸에 " + start + " → " + setting.get() + " (한 단위 " + step + ")");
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

		check(Modules.FPS.scale.format().equals("100%") && Modules.HEALTH_BAR.scale.format().equals("100%") && Modules.ZOOM.factor.format().equals("4.0x"),
			"크기는 % 로, 배율은 x 로 적어야 합니다: " + Modules.FPS.scale.format() + ", " + Modules.HEALTH_BAR.scale.format() + ", " + Modules.ZOOM.factor.format());

		// 손잡이는 글자를 가리지 않는다: 값이 처음이든 끝이든 이름이 적힌 자리의 그림이 같다.
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.ZOOM));
		input.setCursorPos(2, 2);
		int[] label = context.computeOnClient(minecraft -> {
			AbstractWidget widget = ((ModuleSettingsScreen) minecraft.gui.screen()).settingWidget(Modules.ZOOM.factor.id());
			return new int[] {widget.getX() + 6, widget.getY() + 2, minecraft.font.width(Modules.ZOOM.factor.label()), 10};
		});
		List<BufferedImage> ends = new ArrayList<>();

		for (double value : new double[] {Modules.ZOOM.factor.min(), Modules.ZOOM.factor.max()}) {
			context.runOnClient(minecraft -> Modules.ZOOM.factor.set(value));
			context.setScreen(() -> new ModuleSettingsScreen(null, Modules.ZOOM));
			ends.add(readImage(context.takeScreenshot("settings-slider-" + (int) value)));
		}

		context.runOnClient(minecraft -> Modules.ZOOM.factor.reset());
		int white = pixelsOf(context, ends.get(0), label, 0xFFFFFF);
		check(white > 0 && white == pixelsOf(context, ends.get(1), label, 0xFFFFFF), "슬라이더의 이름이 없거나 손잡이가 이름을 가립니다: " + white + ", " + pixelsOf(context, ends.get(1), label, 0xFFFFFF));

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

	private static JsonObject translations(String language) {
		try (var stream = CafeteriaClient.class.getResourceAsStream("/assets/cafeteria/lang/" + language + ".json")) {
			return com.google.gson.JsonParser.parseString(new String(stream.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
		} catch (java.io.IOException e) {
			throw new AssertionError("번역 파일을 읽을 수 없습니다: " + language, e);
		}
	}

	/** 모든 설정에 무엇이 달라지는지 적은 설명이 두 언어에 있고, 두 번역 파일의 키는 같다. 설명이 없는 설정에는 툴팁이 달리지 않는다. */
	private static void testSettingDescriptions(ClientGameTestContext context) {
		JsonObject korean = translations("ko_kr");
		JsonObject english = translations("en_us");
		check(korean.keySet().equals(english.keySet()), "두 번역 파일의 키가 다릅니다");
		List<String> missing = new ArrayList<>();

		for (Module module : Modules.ALL) {
			for (Setting<?> setting : module.settings()) {
				String key = "cafeteria.setting." + setting.id() + ".desc";

				if (!korean.has(key) && !missing.contains(setting.id())) {
					missing.add(setting.id());
				}
			}
		}

		check(missing.isEmpty(), "설명이 없는 설정이 " + missing.size() + "개 있습니다: " + missing);
		Module plain = new Module("gametest_plain", false) {
			{
				add(new NumberSetting("gametest_plain_number", 1.0, 0.0, 10.0, 1.0, ""));
			}
		};
		context.setScreen(() -> new ModuleSettingsScreen(null, plain));
		check(context.computeOnClient(minecraft -> tooltipOf(((ModuleSettingsScreen) minecraft.gui.screen()).settingWidget("gametest_plain_number")) == null), "설명 번역이 없는 설정에 툴팁이 달려 있습니다");
		context.setScreen(() -> null);
	}

	/**
	 * 줌의 기본 키(C)는 크리에이티브에서만 쓰는 바닐라 "핫바 저장" 키와 같다. 처음부터 겹쳤다고 보이지 않게 이 쌍은 알리지 않는다 (다른 키와 겹치면 알린다: testModuleKeyButton).
	 * 키가 있어야 일하는 모듈(겉날개 스왑, 줌 등)이 켜져 있는데 키가 없으면 카드에 노란 "키 없음".
	 */
	private static void testKeyWarnings(ClientGameTestContext context) {
		String label = context.computeOnClient(minecraft -> Component.translatable("cafeteria.screen.key", "").getString());
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.ZOOM));
		check(context.computeOnClient(minecraft -> minecraft.options.keySaveHotbarActivator.same(CafeteriaClient.zoomKey)), "줌과 핫바 저장의 기본 키가 같지 않아 이 검사가 뜻이 없습니다");
		check(keyButtonText(context, label).equals(label + "C"), "줌 키가 핫바 저장과 겹친다고 나옵니다: " + keyButtonText(context, label));

		// F3 과 함께 누를 때만 일하는 디버그 키(F3+B 히트박스 등)와도 겹치지 않는다.
		InputConstants.Key combo = debugComboKey(context);
		context.runOnClient(minecraft -> CafeteriaClient.zoomKey.setKey(combo));
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.ZOOM));
		String rebound = keyButtonText(context, label);
		context.runOnClient(minecraft -> CafeteriaClient.zoomKey.setKey(CafeteriaClient.zoomKey.getDefaultKey()));
		check(rebound.equals(label + combo.getDisplayName().getString()), "줌을 F3 과 함께 누르는 키로 바꾸면 겹친다고 나옵니다: " + rebound);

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
		context.runOnClient(minecraft -> CafeteriaClient.elytraSwapKey.setKey(InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_F9)));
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

	/** 열려 있는 모듈 목록("전체" 탭)에서 그 모듈의 카드 둘째 줄에 보이는 글. */
	private static String cardNote(ClientGameTestContext context, Module module) {
		return context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).cardNote(Modules.ALL.indexOf(module)));
	}

	/** F3 과 함께 누르는 디버그 키만 쓰는 키 하나. 보통은 B(히트박스)고, 다른 모드가 쓰면(Xaero's Minimap 의 새 웨이포인트) 다른 키다. */
	private static InputConstants.Key debugComboKey(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> {
			List<KeyMapping> combos = Arrays.asList(minecraft.options.debugKeys);

			for (KeyMapping combo : combos) {
				InputConstants.Key key = KeyMappingHelper.getBoundKeyOf(combo);

				if (Arrays.stream(minecraft.options.keyMappings).allMatch(mapping -> combos.contains(mapping) || !KeyMappingHelper.getBoundKeyOf(mapping).equals(key))) {
					return key;
				}
			}

			throw new AssertionError("F3 과 함께 누르는 디버그 키만 쓰는 키가 없습니다");
		});
	}

	/** 매크로 목록을 이 매크로들로 바꾼다. */
	private static void setMacros(ClientGameTestContext context, MacroModule.Macro... macros) {
		context.runOnClient(minecraft -> {
			Modules.MACRO.macros().clear();
			Modules.MACRO.macros().addAll(List.of(macros));
		});
	}

	/** 매크로 화면도 세부 화면과 같은 패널을 쓴다: 어느 크기에서도 위젯과 도움말이 패널 안에 있고, 줄이 넘치면 스크롤 막대로 마지막 줄까지 간다. */
	private static void testMacroPanel(ClientGameTestContext context, TestInput input) {
		MacroModule.Macro[] macros = new MacroModule.Macro[MacroModule.MAX_MACROS];
		Arrays.setAll(macros, i -> new MacroModule.Macro(InputConstants.UNKNOWN.getValue(), "매크로 " + (i + 1)));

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
				check(near(bar, CafeteriaScreen.ACCENT & 0xFFFFFF, 2), where + ": 줄이 넘치는데 스크롤 막대가 없습니다: " + Integer.toHexString(bar));
				context.runOnClient(minecraft -> minecraft.gui.screen().mouseScrolled(panel[0] + panel[2] / 2.0, panel[1] + panel[3] / 2.0, 0, -50));
				check(shownMacros(context).contains("매크로 20"), where + ": 끝까지 굴렸는데 마지막 매크로가 보이지 않습니다: " + shownMacros(context));
				context.setScreen(() -> null);
			});
		}

		setMacros(context);
	}

	/** 열려 있는 매크로 화면에서 보이는 줄의 글. */
	private static List<String> shownMacros(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> {
			List<String> shown = new ArrayList<>();

			for (var child : minecraft.gui.screen().children()) {
				if (child instanceof net.minecraft.client.gui.components.EditBox box && box.isVisible()) {
					shown.add(box.getValue());
				}
			}

			return shown;
		});
	}

	/** 같은 키를 쓰는 매크로와, 조합 없이 쓴 게임 키는 노란 "[ 키 ]" 로 보이고 툴팁이 상대를 알려 준다. */
	private static void testMacroConflicts(ClientGameTestContext context) {
		InputConstants.Key combo = debugComboKey(context);
		setMacros(context, new MacroModule.Macro(InputConstants.KEY_F8, "/spawn"), new MacroModule.Macro(InputConstants.KEY_F8, "안녕"),
			new MacroModule.Macro(InputConstants.KEY_F8, KeyCodes.GLFW_MOD_CONTROL, "조합"), new MacroModule.Macro(InputConstants.KEY_E, "가방"),
			new MacroModule.Macro(InputConstants.KEY_E, KeyCodes.GLFW_MOD_ALT, "조합 가방"), new MacroModule.Macro(InputConstants.UNKNOWN.getValue(), "없음 1"), new MacroModule.Macro(InputConstants.UNKNOWN.getValue(), "없음 2"), new MacroModule.Macro(combo.getValue(), "비행"), new MacroModule.Macro(InputConstants.KEY_F3, "정보"));
		context.setScreen(() -> new MacroScreen(null));
		context.getInput().setCursorPos(2, 2);
		context.takeScreenshot("macro-conflicts");
		String[][] keys = context.computeOnClient(minecraft -> {
			String[][] found = new String[Modules.MACRO.macros().size()][];

			for (int i = 0; i < found.length; i++) {
				var button = ((MacroScreen) minecraft.gui.screen()).keyButton(i);
				found[i] = new String[] {button.getMessage().getString(), tooltipOf(button) == null ? "" : tooltipText(minecraft, button)};
			}

			return found;
		});
		String inventory = context.computeOnClient(minecraft -> Component.translatable(minecraft.options.keyInventory.getName()).getString().replace(" ", ""));
		check(keys[0][0].equals("[ F8 ]") && keys[0][1].contains("안녕") && !keys[0][1].contains("/spawn"), "첫 매크로의 겹침 표시가 다릅니다: " + Arrays.toString(keys[0]));
		check(keys[1][0].equals("[ F8 ]") && keys[1][1].contains("/spawn") && !keys[1][1].contains("안녕"), "둘째 매크로의 겹침 표시가 다릅니다: " + Arrays.toString(keys[1]));
		check(keys[2][0].equals("Ctrl + F8") && keys[2][1].isEmpty(), "조합이 다른 매크로가 겹친다고 나옵니다: " + Arrays.toString(keys[2]));
		check(keys[3][0].equals("[ E ]") && keys[3][1].contains(inventory), "게임 키(" + inventory + ")와 겹치는 매크로의 표시가 다릅니다: " + Arrays.toString(keys[3]));
		check(keys[4][0].equals("Alt + E") && keys[4][1].isEmpty(), "게임 키와 조합으로 쓴 매크로가 겹친다고 나옵니다: " + Arrays.toString(keys[4]));
		check(!keys[5][0].contains("[") && keys[5][1].isEmpty() && !keys[6][0].contains("["), "키가 없는 매크로끼리 겹친다고 나옵니다: " + Arrays.toString(keys[5]));
		// 26.x 의 디버그 키(F3+B 히트박스 등)는 F3 과 함께 누를 때만 일하므로 겹치지 않는다. F3 자체는 겹친다.
		check(keys[7][0].equals(combo.getDisplayName().getString()) && keys[7][1].isEmpty(), "F3 과 함께 누르는 키를 쓰는 매크로가 겹친다고 나옵니다: " + Arrays.toString(keys[7]));
		check(keys[8][0].equals("[ F3 ]") && !keys[8][1].isEmpty(), "F3 을 쓰는 매크로에 겹침 표시가 없습니다: " + Arrays.toString(keys[8]));

		// 상대의 글을 고치면 툴팁도 따라 바뀐다.
		context.runOnClient(minecraft -> firstEditBox(minecraft).setValue("/home"));
		String tooltip = context.computeOnClient(minecraft -> tooltipText(minecraft, ((MacroScreen) minecraft.gui.screen()).keyButton(1)));
		check(tooltip.contains("/home"), "상대 매크로의 글을 바꿨는데 툴팁이 그대로입니다: " + tooltip);
		context.setScreen(() -> null);
		setMacros(context);
	}

	/** [삭제]는 3초 안에 한 번 더 눌러야 지운다. 키를 기다리는 중에 글자칸을 누르면 기다리기를 그만두므로 치는 글자가 키가 되지 않는다. */
	private static void testMacroEditing(ClientGameTestContext context, TestInput input) {
		setMacros(context, new MacroModule.Macro(InputConstants.KEY_F8, "하나"), new MacroModule.Macro(InputConstants.KEY_F9, "둘"));
		context.setScreen(() -> new MacroScreen(null));
		int[] delete = buttonBox(context, "cafeteria.macro.delete");
		clickAt(context, delete[0] + 5, delete[1] + 5);
		check(Modules.MACRO.macros().size() == 2, "삭제를 한 번만 눌렀는데 매크로가 지워졌습니다");
		int[] again = buttonBox(context, "cafeteria.macro.delete_again");
		check(Arrays.equals(delete, again), "삭제를 누르자 버튼의 자리가 바뀌었습니다: " + Arrays.toString(delete) + " → " + Arrays.toString(again));
		context.takeScreenshot("macro-delete-again");
		context.waitTicks(61);
		check(Arrays.equals(buttonBox(context, "cafeteria.macro.delete"), delete) && Modules.MACRO.macros().size() == 2, "삭제를 한 번 누르고 기다렸는데 처음으로 돌아오지 않았습니다");

		// 키보드로 누른 채로 있어서 되풀이된 Enter 는 다시 누른 것이 아니다.
		context.runOnClient(minecraft -> minecraft.gui.screen().setFocused(minecraft.gui.screen().getChildAt(delete[0] + 5, delete[1] + 5).orElseThrow()));
		input.holdKey(InputConstants.KEY_RETURN);
		repeatKey(context, InputConstants.KEY_RETURN);
		repeatKey(context, InputConstants.KEY_RETURN);
		input.releaseKey(InputConstants.KEY_RETURN);
		check(Modules.MACRO.macros().size() == 2 && buttonBox(context, "cafeteria.macro.delete_again") != null, "삭제에서 Enter 를 누르고만 있었는데 매크로가 지워졌습니다");
		context.waitTicks(61);
		clickAt(context, delete[0] + 5, delete[1] + 5);
		clickAt(context, delete[0] + 5, delete[1] + 5);
		check(Modules.MACRO.macros().size() == 1 && Modules.MACRO.macros().get(0).text.equals("둘"), "삭제를 두 번 눌렀는데 그 매크로만 지워지지 않았습니다: " + Modules.MACRO.macros().size());
		check(shownMacros(context).equals(List.of("둘")), "지운 뒤 보이는 줄이 다릅니다: " + shownMacros(context));

		// [매크로 추가] 뒤에 키를 누르지 않고 글부터 쳐도 된다.
		context.clickScreenButton("cafeteria.macro.add");
		int[] box = context.computeOnClient(minecraft -> {
			net.minecraft.client.gui.components.EditBox last = null;

			for (var child : minecraft.gui.screen().children()) {
				if (child instanceof net.minecraft.client.gui.components.EditBox edit) {
					last = edit;
				}
			}

			return new int[] {last.getX(), last.getY()};
		});
		clickAt(context, box[0] + 10, box[1] + 10);
		input.pressKey(InputConstants.KEY_B);
		input.typeChar('b');
		MacroModule.Macro added = Modules.MACRO.macros().get(1);
		check(added.key == InputConstants.UNKNOWN.getValue() && added.text.equals("b"), "글자칸을 누르고 쳤는데 친 글자가 키가 됐습니다: 키 " + added.key + ", 글 \"" + added.text + "\"");
		context.setScreen(() -> null);
		setMacros(context);
	}

	/** 명령어 자동완성은 치고 있는 줄 바로 아래에, 아래에 자리가 없으면 바로 위에 뜬다. 치고 있는 글을 가리지 않는다. */
	private static void testMacroSuggestions(ClientGameTestContext context, TestInput input) {
		withGuiSize(context, input, 320, 180, () -> {
			setMacros(context, new MacroModule.Macro(InputConstants.KEY_F6, ""), new MacroModule.Macro(InputConstants.KEY_F7, ""), new MacroModule.Macro(InputConstants.KEY_F8, ""));
			context.setScreen(() -> new MacroScreen(null));
			input.setCursorPos(2, 2);

			for (int row : new int[] {0, 2}) {
				int[] box = context.computeOnClient(minecraft -> {
					List<net.minecraft.client.gui.components.EditBox> boxes = new ArrayList<>();

					for (var child : minecraft.gui.screen().children()) {
						if (child instanceof net.minecraft.client.gui.components.EditBox edit) {
							boxes.add(edit);
						}
					}

					var edit = boxes.get(row);
					edit.setValue("/");
					minecraft.gui.screen().setFocused(edit);
					return new int[] {edit.getX(), edit.getY(), edit.getWidth(), edit.getHeight()};
				});
				context.waitTicks(5);
				context.runOnClient(minecraft -> ((MacroScreen) minecraft.gui.screen()).suggestions().showSuggestions(false));
				context.waitTicks(5);
				BufferedImage image = readImage(context.takeScreenshot("macro-suggestions-row-" + row));
				// 목록의 글자는 고른 첫 줄이 노란색(0xFFFF00), 나머지가 회색(0xAAAAAA)이다. 첫째 줄의 목록은 아래로, 셋째 줄의 목록은 위로 펼쳐진다.
				// 쳐 둔 "/" 도 회색이라 그 오른쪽만 본다.
				java.util.function.IntPredicate yellow = rgb -> near(rgb, 0xFFFF00, 3);
				int shown = countPixels(context, image, row == 0 ? new int[] {box[0], box[1] + 20, box[2], 16} : new int[] {box[0], box[1] - 7 * 12 - 4, box[2], 16}, yellow);
				int covered = countPixels(context, image, new int[] {box[0] + 12, box[1] + 3, box[2] - 15, 14}, yellow.or(rgb -> near(rgb, 0xAAAAAA, 3)));
				check(shown >= 10 && covered == 0, (row + 1) + "째 줄의 자동완성이 그 줄 바로 " + (row == 0 ? "아래" : "위") + "에 있지 않습니다: 고른 제안 " + shown + "픽셀, 글자칸을 가린 글자 " + covered + "픽셀");
				// 목록에 덮인 옆 줄의 안내 글자(0x555555)와 글자칸의 테두리(밝은 회색)가 목록을 뚫고 보이지 않는다.
				int hint = countPixels(context, image, new int[] {box[0], row == 0 ? box[1] + 22 : box[1] - 7 * 12 - 1, box[2] - 6, 7 * 12}, rgb -> near(rgb, 0x555555, 3));
				int border = image.getRGB(box[0] + box[2] - 12, row == 0 ? box[1] + 24 : box[1] - 24) & 0xFF;
				check(hint == 0 && border < 0x30, (row + 1) + "째 줄의 자동완성에 덮인 줄이 비쳐 보입니다: 안내 글자 " + hint + "픽셀, 테두리 밝기 " + border);
			}

			context.setScreen(() -> null);
		});
		setMacros(context);
	}

	/** GUI 좌표의 네모 {왼쪽, 위, 폭, 높이} 안에서 색이 조건에 맞는 픽셀 수. 화면 밖은 세지 않는다. */
	private static int countPixels(ClientGameTestContext context, BufferedImage image, int[] box, java.util.function.IntPredicate color) {
		int scale = context.computeOnClient(minecraft -> (int) minecraft.getWindow().getGuiScale());
		int count = 0;

		for (int y = Math.max(0, box[1] * scale); y < Math.min(image.getHeight(), (box[1] + box[3]) * scale); y++) {
			for (int x = Math.max(0, box[0] * scale); x < Math.min(image.getWidth(), (box[0] + box[2]) * scale); x++) {
				if (color.test(image.getRGB(x, y) & 0xFFFFFF)) {
					count++;
				}
			}
		}

		return count;
	}

	/** 색 화면도 같은 패널을 쓴다: 어느 크기에서도 위젯·색상 막대·큰 네모가 패널 안에 있고 겹치지 않는다. 쓰이지 않는 불투명도는 고르지 않고 코드는 여섯 자리다. */
	private static void testColorPanel(ClientGameTestContext context, TestInput input) {
		ColorSetting color = Modules.CHAT_TIME.color;

		for (int[] size : new int[][] {{640, 360}, {427, 240}, {320, 240}, {320, 180}}) {
			withGuiSize(context, input, size[0], size[1], () -> {
				String where = "GUI " + size[0] + "x" + size[1] + " 색 화면";
				context.setScreen(() -> new ColorPickerScreen(null, color));
				int[] panel = checkPanelLayout(context, where, size);
				int[][] areas = context.computeOnClient(minecraft -> {
					ColorPickerScreen screen = (ColorPickerScreen) minecraft.gui.screen();
					int[] square = screen.squareBounds();
					return new int[][] {{square[0], square[1], square[2], square[2]}, screen.hueBarBounds()};
				});

				for (int[] area : areas) {
					check(area[0] >= panel[0] && area[1] >= panel[1] && area[0] + area[2] <= panel[0] + panel[2] && area[1] + area[3] <= panel[1] + panel[3] - 30,
						where + ": 고르는 곳 " + Arrays.toString(area) + " 이 패널 " + Arrays.toString(panel) + " 의 본문 밖에 있습니다");
					context.computeOnClient(CafeteriaClientGameTest::visibleWidgets).forEach((name, box) -> check(!overlaps(area, box), where + ": 고르는 곳 " + Arrays.toString(area) + " 과 \"" + name + "\" 이(가) 겹칩니다 " + Arrays.toString(box)));
				}

				check(!overlaps(areas[0], areas[1]) && areas[0][2] >= 60, where + ": 큰 네모가 색상 막대와 겹치거나 너무 작습니다: " + Arrays.toString(areas[0]) + " " + Arrays.toString(areas[1]));
				input.setCursorPos(2, 2);
				context.takeScreenshot("color-panel-" + size[0] + "x" + size[1]);
				context.setScreen(() -> null);
			});
		}

		// 예전에 저장한 반투명 값도 열린다. 고르지 않고 취소하면 그 값 그대로다. 완료하면 화면에 보이던 대로 불투명이다.
		context.runOnClient(minecraft -> color.set(0x80FF0000));
		context.setScreen(() -> new ColorPickerScreen(null, color));
		String code = context.computeOnClient(minecraft -> firstEditBox(minecraft).getValue());
		check(code.equals("#FF0000"), "색 코드가 여섯 자리(#FF0000)가 아닙니다: " + code);
		context.clickScreenButton("gui.cancel");
		check(color.get() == 0x80FF0000, "고르지 않고 취소했는데 저장된 값이 바뀌었습니다: " + Integer.toHexString(color.get()));
		context.setScreen(() -> new ColorPickerScreen(null, color));
		context.clickScreenButton("gui.done");
		check(color.get() == 0xFFFF0000 && color.toJson().getAsString().equals("#FFFF0000"), "완료했는데 값이 불투명한 여덟 자리가 아닙니다: " + color.toJson());
		context.runOnClient(minecraft -> color.reset());
	}

	/** 틀린 색 코드는 빨갛고 그동안은 [완료]도 Enter 도 듣지 않는다. 맞는 코드에서 Enter 는 [완료]다. 키보드로 고른 버튼에서는 Enter 가 그 버튼을 누른다. */
	private static void testColorCode(ClientGameTestContext context, TestInput input) {
		ColorSetting color = Modules.CHAT_TIME.color;
		int before = color.get();
		context.setScreen(() -> new ColorPickerScreen(null, color));
		input.setCursorPos(2, 2);

		for (String wrong : new String[] {"#12", "", "#GGGGGG", "#3A7BD55"}) {
			context.runOnClient(minecraft -> {
				firstEditBox(minecraft).setValue(wrong);
				minecraft.gui.screen().setFocused(firstEditBox(minecraft));
			});
			input.pressKey(InputConstants.KEY_RETURN);
			check(onScreen(context, ColorPickerScreen.class), "틀린 코드 \"" + wrong + "\" 에서 Enter 를 눌렀는데 화면이 닫혔습니다");
			check(!context.computeOnClient(minecraft -> buttonActive(minecraft, "gui.done")), "틀린 코드 \"" + wrong + "\" 인데 [완료]를 누를 수 있습니다");
		}

		context.runOnClient(minecraft -> firstEditBox(minecraft).setValue("#12"));
		context.waitTick();
		int[] box = context.computeOnClient(minecraft -> new int[] {firstEditBox(minecraft).getX(), firstEditBox(minecraft).getY(), 24, 20});
		java.util.function.IntPredicate red = rgb -> (rgb >> 16) > 200 && (rgb >> 8 & 0xFF) < 130 && (rgb & 0xFF) < 130;
		int wrongRed = countPixels(context, readImage(context.takeScreenshot("color-code-wrong")), box, red);
		context.runOnClient(minecraft -> firstEditBox(minecraft).setValue("#3A7BD5"));
		context.waitTick();
		int rightRed = countPixels(context, readImage(context.takeScreenshot("color-code-right")), box, red);
		check(wrongRed >= 10 && rightRed == 0, "틀린 코드만 빨갛게 보여야 합니다: 틀린 코드 " + wrongRed + "픽셀, 맞는 코드 " + rightRed + "픽셀");
		check(context.computeOnClient(minecraft -> buttonActive(minecraft, "gui.done")), "맞는 코드인데 [완료]를 누를 수 없습니다");
		input.pressKey(InputConstants.KEY_RETURN);
		check(inGame(context) && color.get() == 0xFF3A7BD5, "맞는 코드에서 Enter 가 [완료]가 아닙니다: " + Integer.toHexString(color.get()));
		context.runOnClient(minecraft -> color.set(before));

		// 틀린 코드를 치다가 네모를 누르면 고른 색의 코드로 바뀌고 다시 [완료]할 수 있다. 색상표를 마우스로 누른 뒤의 Enter 도 [완료]다.
		context.setScreen(() -> new ColorPickerScreen(null, color));
		int[] square = context.computeOnClient(minecraft -> {
			firstEditBox(minecraft).setValue("#12");
			return ((ColorPickerScreen) minecraft.gui.screen()).squareBounds();
		});
		clickAt(context, square[0] + 1, square[1] + square[2] - 1);
		check(context.computeOnClient(minecraft -> buttonActive(minecraft, "gui.done") && ColorPickerScreen.parseHex(firstEditBox(minecraft).getValue()) != null), "네모에서 색을 골랐는데 틀린 코드가 남아 있습니다");
		int[] swatch = context.computeOnClient(minecraft -> {
			for (var child : minecraft.gui.screen().children()) {
				if (child instanceof AbstractButton button && button.getMessage().getString().isEmpty()) {
					return new int[] {button.getX() + 3, button.getY() + 3};
				}
			}

			throw new AssertionError("색상표가 없습니다");
		});
		clickAt(context, swatch[0], swatch[1]);
		context.runOnClient(minecraft -> minecraft.setLastInputType(net.minecraft.client.InputType.MOUSE));
		input.pressKey(InputConstants.KEY_RETURN);
		check(inGame(context) && color.get() == ColorSetting.PALETTE[0], "색상표를 누른 뒤 Enter 가 [완료]가 아닙니다: " + Integer.toHexString(color.get()));
		context.runOnClient(minecraft -> color.set(before));

		// Tab 으로 [취소]까지 가서 Enter 를 누르면 취소다.
		context.setScreen(() -> new ColorPickerScreen(null, color));
		context.runOnClient(minecraft -> firstEditBox(minecraft).setValue("#3A7BD5"));
		String cancel = context.computeOnClient(minecraft -> Component.translatable("gui.cancel").getString());

		for (int i = 0; i < 30 && !context.computeOnClient(minecraft -> minecraft.gui.screen().getFocused() instanceof AbstractButton button && button.getMessage().getString().equals(cancel)); i++) {
			input.pressKey(InputConstants.KEY_TAB);
		}

		input.pressKey(InputConstants.KEY_RETURN);
		check(inGame(context) && color.get() == before, "Tab 으로 고른 [취소]에서 Enter 를 눌렀는데 취소되지 않았습니다: " + Integer.toHexString(color.get()));
	}

	/** 누르고 있어서 되풀이된 Enter 는 새로 누른 것이 아니다: 키 버튼을 누른 Enter 가 그대로 키가 되지 않는다 (모듈의 키, 매크로의 키). */
	private static void testHeldEnterKey(ClientGameTestContext context, TestInput input) {
		check(hitboxKeyName(context).equals("key.keyboard.unknown"), "히트박스 키가 이미 정해져 있어 이 검사가 뜻이 없습니다: " + hitboxKeyName(context));
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.HITBOX));
		holdEnterOn(context, input, minecraft -> ((ModuleSettingsScreen) minecraft.gui.screen()).settingWidget(ModuleSettingsScreen.KEY));
		String held = hitboxKeyName(context);
		input.pressKey(InputConstants.KEY_F9);
		String pressed = hitboxKeyName(context);
		clearHitboxKey(context);

		setMacros(context, new MacroModule.Macro(InputConstants.KEY_F8, "하나"));
		context.setScreen(() -> new MacroScreen(null));
		holdEnterOn(context, input, minecraft -> ((MacroScreen) minecraft.gui.screen()).keyButton(0));
		int heldMacro = Modules.MACRO.macros().get(0).key;
		input.pressKey(InputConstants.KEY_F7);
		int pressedMacro = Modules.MACRO.macros().get(0).key;
		context.setScreen(() -> null);
		setMacros(context);
		check(held.equals("key.keyboard.unknown") && heldMacro == InputConstants.KEY_F8, "키 버튼을 누른 Enter 를 누르고 있었더니 키가 정해졌습니다: 모듈 " + held + ", 매크로 " + heldMacro);
		check(pressed.equals("key.keyboard.f9") && pressedMacro == InputConstants.KEY_F7, "키를 기다리는 중에 새로 누른 F9, F7 이 키가 되지 않았습니다: 모듈 " + pressed + ", 매크로 " + pressedMacro);
	}

	/** 앞 화면에서 누르던 Enter 는 새로 열린 화면이나 돌아간 화면에서 아무 일도 하지 않는다 (세부 화면의 색 버튼 → 색 화면, 색 화면의 [완료] → 세부 화면). */
	private static void testHeldEnterScreens(ClientGameTestContext context, TestInput input) {
		ColorSetting color = Modules.HITBOX.color;
		int before = color.get();
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.HITBOX));
		holdEnterOn(context, input, minecraft -> ((ModuleSettingsScreen) minecraft.gui.screen()).settingWidget(color.id()));
		boolean stayed = onScreen(context, ColorPickerScreen.class);

		context.setScreen(() -> new ColorPickerScreen(new ModuleSettingsScreen(null, Modules.HITBOX), color));
		holdEnterOn(context, input, CafeteriaClientGameTest::firstEditBox);
		String keyText = context.computeOnClient(minecraft -> minecraft.gui.screen() instanceof ModuleSettingsScreen settings ? settings.settingWidget(ModuleSettingsScreen.KEY).getMessage().getString() : "다른 화면");
		String noKey = context.computeOnClient(minecraft -> Component.translatable("cafeteria.macro.no_key").getString());
		context.setScreen(() -> null);
		clearHitboxKey(context);
		context.runOnClient(minecraft -> {
			color.set(before);
			minecraft.setLastInputType(net.minecraft.client.InputType.MOUSE);
		});
		check(stayed && keyText.endsWith(noKey), "누르고 있던 Enter 가 바뀐 화면에서도 일했습니다: 색 버튼에서 누르고 있으면 색 화면에 머무름 " + stayed + ", [완료]에서 누르고 있은 뒤의 키 버튼: " + keyText);
	}

	/** 목록 화면에서도 누르고 있는 Enter 는 한 번 누른 것이다: 위치를 모두 되돌릴지 묻는 화면에 저절로 답하지 않고, 전체 스위치가 켜졌다 꺼졌다 하지 않는다. */
	private static void testHeldEnterMenu(ClientGameTestContext context, TestInput input) {
		context.setScreen(() -> new CafeteriaScreen(null));
		int[] reset = buttonBox(context, "cafeteria.screen.reset_all");
		holdEnterOn(context, input, minecraft -> widgetAt(minecraft, reset[0] + 5, reset[1] + 5));
		boolean asking = onScreen(context, ConfirmScreen.class);

		context.setScreen(() -> new CafeteriaScreen(null));
		int[] master = context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).masterSwitchCenter());
		holdEnterOn(context, input, minecraft -> widgetAt(minecraft, master[0], master[1]));
		boolean off = !MasterSwitch.isOn();
		context.setScreen(() -> null);
		context.runOnClient(minecraft -> {
			MasterSwitch.set(minecraft, true);
			minecraft.setLastInputType(net.minecraft.client.InputType.MOUSE);
			ConfigManager.save();
		});
		check(asking && off, "누르고 있던 Enter 를 여러 번 누른 것으로 봤습니다: 위치 초기화를 묻는 화면이 남아 있음 " + asking + ", 전체 스위치가 꺼진 채로 있음 " + off);
	}

	/** 마우스로 고른 색을 Enter 로 마치면 돌아간 화면은 초점을 어디에도 두지 않는다. 초점을 두면 목록이 움직이고, 다음 Enter 가 그 버튼을 누른다. */
	private static void testColorEnterFocus(ClientGameTestContext context, TestInput input) {
		ColorSetting color = Modules.HITBOX.color;
		int before = color.get();
		context.runOnClient(minecraft -> minecraft.setLastInputType(net.minecraft.client.InputType.MOUSE));
		context.setScreen(() -> new ColorPickerScreen(new ModuleSettingsScreen(null, Modules.HITBOX), color));
		int[] square = context.computeOnClient(minecraft -> ((ColorPickerScreen) minecraft.gui.screen()).squareBounds());
		clickAt(context, square[0] + 1, square[1] + 1);
		input.pressKey(InputConstants.KEY_RETURN);
		boolean back = onScreen(context, ModuleSettingsScreen.class);
		boolean focused = context.computeOnClient(minecraft -> minecraft.gui.screen() != null && minecraft.gui.screen().getFocused() != null);
		context.setScreen(() -> null);
		context.runOnClient(minecraft -> color.set(before));
		check(back && !focused, "마우스로 색을 고르고 Enter 를 누르면 초점 없이 세부 화면으로 돌아와야 합니다: 세부 화면 " + back + ", 초점 " + focused);
	}

	/** 히트박스 키의 저장 이름 (정하지 않았으면 key.keyboard.unknown). */
	private static String hitboxKeyName(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> CafeteriaClient.hitboxKey.saveString());
	}

	private static void clearHitboxKey(ClientGameTestContext context) {
		context.runOnClient(minecraft -> {
			CafeteriaClient.hitboxKey.setKey(InputConstants.UNKNOWN);
			net.minecraft.client.KeyMapping.resetMapping();
			minecraft.options.save();
		});
	}

	/** 열린 화면에서 그 자리를 덮는 위젯. (26.4 의 getChildAt 은 키보드를 쓰는 동안 아무것도 찾지 못한다.) */
	private static AbstractWidget widgetAt(Minecraft minecraft, int x, int y) {
		for (var child : minecraft.gui.screen().children()) {
			if (child instanceof AbstractWidget widget && x >= widget.getX() && x < widget.getX() + widget.getWidth() && y >= widget.getY() && y < widget.getY() + widget.getHeight()) {
				return widget;
			}
		}

		throw new AssertionError("위젯이 없는 자리입니다: " + x + ", " + y);
	}

	/** 키보드로 그 위젯에 초점을 두고 Enter 를 누르고 있는다 (되풀이 세 번). 그동안 화면이 바뀌면 되풀이는 바뀐 화면으로 간다. */
	private static void holdEnterOn(ClientGameTestContext context, TestInput input, java.util.function.Function<Minecraft, net.minecraft.client.gui.components.events.GuiEventListener> target) {
		context.runOnClient(minecraft -> {
			minecraft.setLastInputType(net.minecraft.client.InputType.KEYBOARD_TAB);
			minecraft.gui.screen().setFocused(target.apply(minecraft));
		});
		input.holdKey(InputConstants.KEY_RETURN);

		for (int i = 0; i < 3; i++) {
			repeatKey(context, InputConstants.KEY_RETURN);
		}

		input.releaseKey(InputConstants.KEY_RETURN);
	}

	/** 열려 있는 화면에서 그 글자의 버튼을 누를 수 있는지. */
	private static boolean buttonActive(Minecraft minecraft, String translationKey) {
		String text = Component.translatable(translationKey).getString();

		for (var child : minecraft.gui.screen().children()) {
			if (child instanceof AbstractButton button && button.getMessage().getString().equals(text)) {
				return button.active;
			}
		}

		throw new AssertionError("버튼이 없습니다: " + text);
	}

	/** 새 버튼 모양은 Cafeteria 화면에만 있다. 바닐라 화면(설정)의 버튼은 리소스의 그림 그대로다. */
	private static void testVanillaButtonsUnchanged(ClientGameTestContext context) {
		context.getInput().setCursorPos(2, 2);
		context.setScreen(() -> new net.minecraft.client.gui.screens.options.OptionsScreen(null, Minecraft.getInstance().options));
		int[] vanilla = buttonBox(context, "gui.done");
		BufferedImage options = readImage(context.takeScreenshot("vanilla-options"));
		// 이 그림은 회색조 PNG 라 ImageIO 로 읽으면 감마가 바뀐다 (AAAAAA → D5D5D5). 게임이 쓰는 NativeImage 로 읽는다.
		int[] sprite = context.computeOnClient(minecraft -> {
			try (var stream = minecraft.getResourceManager().open(net.minecraft.resources.Identifier.withDefaultNamespace("textures/gui/sprites/widget/button.png"));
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

	/** 두 RGB 색의 채널이 모두 tolerance 안에서 같은지. */
	private static boolean near(int first, int second, int tolerance) {
		return Math.abs((first >> 16 & 0xFF) - (second >> 16 & 0xFF)) <= tolerance && Math.abs((first >> 8 & 0xFF) - (second >> 8 & 0xFF)) <= tolerance && Math.abs((first & 0xFF) - (second & 0xFF)) <= tolerance;
	}

	/**
	 * 메뉴를 열고 그 모듈의 카드가 목록 안에 다 보이도록 굴린다. 돌려주는 값은 카드의 왼쪽 X, 위 Y, 스위치 가운데 X.
	 * 카드 높이는 35픽셀이다. "전체" 탭이라 카드 순서는 Modules.ALL 과 같다.
	 */
	private static int[] openMenuAt(ClientGameTestContext context, Module module) {
		int index = Modules.ALL.indexOf(module);
		CafeteriaScreen.forgetPlace();
		context.setScreen(() -> new CafeteriaScreen(null));
		int listTop = context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).listTop());
		int listBottom = context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).listBottom());
		int hidden = context.computeOnClient(minecraft -> ((CafeteriaScreen) minecraft.gui.screen()).cardY(index));

		if (hidden + 35 > listBottom) {
			context.runOnClient(minecraft -> minecraft.gui.screen().mouseScrolled(100, 100, 0, -(hidden + 35 - listBottom) / (double) CafeteriaScreen.WHEEL_STEP));
		}

		int[] card = context.computeOnClient(minecraft -> {
			CafeteriaScreen screen = (CafeteriaScreen) minecraft.gui.screen();
			return new int[] {screen.cardX(index), screen.cardY(index), screen.switchCenterX(index)};
		});
		check(card[1] >= listTop && card[1] + 35 <= listBottom, "메뉴를 굴려도 " + module.id() + " 카드가 목록 안에 들어오지 않습니다: " + Arrays.toString(card));
		return card;
	}

	/** 채팅 알림: 나만 보이는 채팅으로 나오고, "채팅 알림"을 끄면 나오지 않으며, 한꺼번에 밀려도 최근 20개까지만 나온다. */
	private static void checkFastPackNotices(ClientGameTestContext context) {
		context.runOnClient(minecraft -> {
			minecraft.gui.hud.getChat().clearMessages(false);
			FastPack.notice("게임 테스트 알림", Component.literal("게임 테스트 알림"));
		});
		context.waitTicks(2);
		List<String> shown = chatMessages(context);
		// 채팅 시간 모듈이 앞에 시각을 붙인다.
		check(shown.size() == 1 && shown.get(0).endsWith("[FastPack] 게임 테스트 알림"), "FastPack 알림이 채팅에 나오지 않았습니다: " + shown);

		context.runOnClient(minecraft -> {
			minecraft.gui.hud.getChat().clearMessages(false);
			Modules.FASTPACK.chat.set(false);
			FastPack.notice("채팅 알림을 끈 동안의 알림", Component.literal("채팅 알림을 끈 동안의 알림"));
			Modules.FASTPACK.chat.set(true);
		});
		context.waitTicks(2);
		check(chatMessages(context).isEmpty(), "\"채팅 알림\"을 껐는데 알림이 채팅에 나왔습니다: " + chatMessages(context));

		context.runOnClient(minecraft -> {
			for (int i = 1; i <= 25; i++) {
				FastPack.notice("밀린 알림 " + i + "번", Component.literal("밀린 알림 " + i + "번"));
			}
		});
		context.waitTicks(2);
		List<String> capped = chatMessages(context);
		check(capped.size() == 20 && capped.get(0).endsWith("밀린 알림 25번") && capped.get(19).endsWith("밀린 알림 6번"), "한꺼번에 밀린 알림이 최근 20개만 나오지 않았습니다: " + capped);
		context.runOnClient(minecraft -> minecraft.gui.hud.getChat().clearMessages(false));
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

	private static void checkArranged(List<Pack> selected, Set<String> above, List<Pack> expected) {
		List<Pack> arranged = ServerPackOrder.arrange(selected, above);
		check(arranged.equals(expected), "서버 팩을 옮긴 결과가 다릅니다: " + packIds(selected) + " 에서 " + above + " 아래로 → " + packIds(arranged) + " (기대 " + packIds(expected) + ")");
	}

	private static void checkAbove(List<Pack> ordered, Optional<List<String>> expected) {
		Optional<List<String>> above = ServerPackOrder.aboveOf(ordered);
		check(above.equals(expected), "서버 팩보다 위에 둔 팩으로 기억할 것이 다릅니다: " + packIds(ordered) + " → " + above + " (기대 " + expected + ")");
	}

	private static List<String> packIds(List<Pack> packs) {
		return packs.stream().map(Pack::getId).toList();
	}

	/** 목록에 넣어 보기만 하는 가짜 팩. 열 수 없다. */
	private static Pack fakePack(String id, PackSource source, PackSelectionConfig selection) {
		Pack.ResourcesSupplier unopened = new Pack.ResourcesSupplier() {
			@Override
			public net.minecraft.server.packs.PackMetadataResources openMetadata(PackLocationInfo location) {
				throw new UnsupportedOperationException("가짜 팩은 열 수 없습니다: " + id);
			}

			@Override
			public java.util.stream.Stream<PackResources> openResources(PackLocationInfo location, Pack.Metadata metadata) {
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
			minecraft.gui.screen().mouseClicked(mouse(card[2], card[1] + 12, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseClicked(mouse(card[0] + 60, card[1] + 17, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseClicked(mouse(card[0] + 60, card[1] + 17, InputConstants.MOUSE_BUTTON_RIGHT), false);
		});
		context.waitTicks(2);
		check(Modules.FASTPACK.isEnabled(), "잠긴 FastPack 카드를 눌렀는데 켜짐 값이 바뀌었습니다");
		check(context.computeOnClient(minecraft -> minecraft.gui.screen() instanceof CafeteriaScreen), "잠긴 FastPack 카드를 눌렀는데 화면이 바뀌었습니다");

		// 카드에 커서를 올리면 잠긴 까닭을 풀어 쓴 툴팁이 뜬다. 메뉴에는 바닐라 툴팁 테두리의 보라색이 없으므로 그 색의 픽셀 수로 본다.
		int scale = context.computeOnClient(minecraft -> (int) minecraft.getWindow().getGuiScale());
		input.setCursorPos((card[0] + 60) * scale, (card[1] + 17) * scale);
		context.waitTicks(3);
		int hoverFrame = tooltipFramePixels(readImage(context.takeScreenshot("menu-fastpack-locked-tooltip")));
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: FastPack 잠금 — 툴팁 테두리 색 픽셀: 커서를 치웠을 때 {}, 카드에 올렸을 때 {}", plainFrame, hoverFrame);
		check(hoverFrame >= plainFrame + 300, "잠긴 FastPack 카드에 커서를 올렸는데 툴팁이 뜨지 않았습니다: " + plainFrame + " → " + hoverFrame + "픽셀");
		input.setCursorPos(2, 2);
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);

		// 완료 처리는 바닐라 그대로다: 바닐라가 다시 읽을 상황(testFastPack 과 같은 확인)에서 완료를 누르면 다시 읽는다. 내장 쪽 고침이 끼어들지 않는다.
		// 그 상황은 testFastPack 처럼 저장해 둔 목록에 없는 팩 이름을 끼워 넣어 만든다 (실행 폴더에 남은 options.txt 와 상관없이).
		AtomicInteger reloads = countReloads(context);
		context.runOnClient(minecraft -> minecraft.options.resourcePacks.add("cafeteria-test-missing-pack"));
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

	/** 바닐라 툴팁 테두리(어두운 바탕 위의 반투명한 보라색)처럼 보이는 픽셀 수: 파랑이 빨강보다 뚜렷이 크고 초록은 거의 없다. */
	private static int tooltipFramePixels(BufferedImage image) {
		int count = 0;

		for (int y = 0; y < image.getHeight(); y++) {
			for (int x = 0; x < image.getWidth(); x++) {
				int rgb = image.getRGB(x, y);
				int red = rgb >> 16 & 0xFF;
				int green = rgb >> 8 & 0xFF;
				int blue = rgb & 0xFF;

				if (blue >= 40 && green <= 15 && blue >= red + 20) {
					count++;
				}
			}
		}

		return count;
	}

	/**
	 * 멘션 알림: 채팅에 내 닉네임이 낱말로 나오면 종소리 두 음을 낸다. 내가 보낸 메시지, 액션바, 바닐라 안내 줄, 화면에 보이지 않는 줄, 방금 울린 직후에는 울리지 않는다.
	 * CI 에는 소리 장치가 없어서 소리가 실제로 났는지는 볼 수 없다. 모듈이 소리를 내려고 한 횟수와 그때의 음량을 본다.
	 * "서버 줄"은 서버에서 tellraw 로 보내서 실제 패킷으로 받는 줄이다.
	 */
	private static void testMention(ClientGameTestContext context, TestInput input, TestServerContext server) {
		MentionModule mention = Modules.MENTION;
		String me = context.computeOnClient(minecraft -> minecraft.getUser().getName());
		UUID myId = context.computeOnClient(minecraft -> minecraft.getUser().getProfileId());
		String called = "tellraw @a {\"text\":\"Other: hey " + me + "\"}";
		int dingsAtStart = mention.dings();
		int notesAtStart = mention.notes();

		// 기본값은 새로 만든 모듈에서 본다. 설정 파일에는 음량과 "서버 메시지도 확인"이 이 순서로 들어간다.
		MentionModule fresh = new MentionModule();
		check(!fresh.isEnabled() && exactly(fresh.volume.get(), 30.0) && fresh.system.get(), "멘션 알림의 기본값이 다릅니다: " + fresh.toJson());
		check(List.copyOf(fresh.toJson().getAsJsonObject("settings").keySet()).equals(List.of("mention_volume", "mention_system")), "멘션 알림의 설정 목록이 다릅니다: " + fresh.toJson());
		check(mention.toJson().equals(fresh.toJson()), "앞 검사가 멘션 알림을 기본 상태가 아닌 채로 두고 끝났습니다: " + mention.toJson());

		// 낱말 경계: 닉네임 앞뒤에 닉네임에 쓰는 글자(영문, 숫자, 밑줄)가 붙어 있으면 다른 낱말이다. 대소문자는 가리지 않는다.
		for (String text : List.of("x" + me, me + "x", me + "_2", "9" + me)) {
			check(!MentionModule.mentions(text, me), "닉네임이 다른 낱말의 일부인데 불린 것으로 봤습니다: " + text);
		}

		for (String text : List.of(me, me.toUpperCase(Locale.ROOT), me.toLowerCase(Locale.ROOT), "@" + me, me + "님", "(" + me + ")", "hi " + me + ", yo", "x" + me + " " + me)) {
			check(MentionModule.mentions(text, me), "닉네임이 낱말로 나왔는데 불린 것으로 보지 않았습니다: " + text);
		}

		check(!MentionModule.mentions("hi " + me, ""), "닉네임이 비어 있는데 불린 것으로 봤습니다");

		// 꺼져 있으면 닉네임이 나와도 울리지 않는다.
		expectQuietLine(context, server, called, me, "모듈이 꺼져 있는데 울렸습니다");

		// 켜면 울린다. 첫 음은 바로 내고, 둘째 음은 조금 뒤에 첫 음과 같은 음량으로 낸다 (그 사이에 음량 설정을 바꿔도).
		context.runOnClient(minecraft -> mention.setEnabled(true));
		server.runCommand(called);
		awaitDing(context, dingsAtStart, "모듈을 켰는데 닉네임이 든 서버 줄에 울리지 않았습니다");
		check(mention.notes() == notesAtStart + 1 && Math.abs(mention.lastVolume() - 0.3F) < 0.001F,
			"울린 직후에는 기본 음량(30%)으로 첫 음만 나 있어야 합니다: 음 " + (mention.notes() - notesAtStart) + "개, 음량 " + mention.lastVolume());
		context.runOnClient(minecraft -> mention.volume.set(50.0));
		context.waitTicks(MentionModule.SECOND_NOTE_TICKS + 1);
		check(mention.notes() == notesAtStart + 2 && Math.abs(mention.lastVolume() - 0.3F) < 0.001F,
			"둘째 음이 나지 않았거나 첫 음과 음량이 다릅니다: 음 " + (mention.notes() - notesAtStart) + "개, 음량 " + mention.lastVolume());
		context.waitTicks(MentionModule.COOLDOWN_TICKS + 1);
		expectDing(context, () -> server.runCommand(called), "두 번째로 닉네임이 불렸는데 울리지 않았습니다");
		check(Math.abs(mention.lastVolume() - 0.5F) < 0.001F, "음량을 50% 로 바꿨는데 그 음량으로 울리지 않았습니다: " + mention.lastVolume());
		context.runOnClient(minecraft -> mention.volume.reset());

		// 줄의 글자는 화면에 그려지는 대로 읽는다. 그릴 때는 글 속의 § 와 그 뒤 한 글자가 (색 코드가 아니어도) 빠진다.
		// 색 코드가 붙은 닉네임: 닉네임만 남는다 (색 코드를 떼지 않으면 "f닉네임" 으로 보여서 다른 낱말이 된다).
		expectDing(context, () -> server.runCommand("tellraw @a {\"text\":\"\\u00a7f" + me + "\\u00a77: hi\"}"), "색 코드가 붙은 닉네임에 울리지 않았습니다");
		// 옛 방식으로 적은 16진 색(§x 와, § 를 하나씩 붙인 숫자 여섯 개)이 붙은 닉네임: §x 도 빠져서 닉네임만 남는다.
		expectDing(context, () -> server.runCommand("tellraw @a {\"text\":\"\\u00a7x\\u00a7f\\u00a7f\\u00a70\\u00a70\\u00a70\\u00a70" + me + ": hi\"}"), "16진 색 코드가 붙은 닉네임에 울리지 않았습니다");
		// § 바로 뒤에 닉네임을 적은 줄: 닉네임의 첫 글자가 § 와 함께 빠져서 화면에는 닉네임이 없다.
		expectQuietLine(context, server, "tellraw @a {\"text\":\"hey \\u00a7" + me + "\"}", me, "§ 가 닉네임의 첫 글자를 삼켜서 화면에는 닉네임이 없는 줄에 울렸습니다");

		// 닉네임이 든 줄이 한꺼번에 와도 한 번만 울린다. 다시 울리기까지의 시간이 지나면 또 울린다.
		context.runOnClient(minecraft -> minecraft.gui.hud.getChat().clearMessages(false));
		expectDing(context, () -> server.runOnServer(minecraftServer -> {
			minecraftServer.getCommands().performPrefixedCommand(minecraftServer.createCommandSourceStack(), called);
			minecraftServer.getCommands().performPrefixedCommand(minecraftServer.createCommandSourceStack(), called);
		}), "닉네임이 든 줄이 연달아 둘 왔을 때 한 번 울리지 않았습니다");
		check(linesNaming(context, me) == 2, "연달아 보낸 두 줄이 다 오지 않아서 검사할 수 없습니다: " + chatMessages(context));
		expectDing(context, () -> server.runCommand(called), "다시 울리기까지의 시간이 지났는데 울리지 않았습니다");

		// 바닐라의 안내 줄(접속, 사망, 발전 과제, 관리자에게 보이는 명령어 결과)은 닉네임이 있어도 울리지 않는다. 번역 키로 온 줄이라도 채팅 형식이면 울린다.
		for (String notice : List.of(
			"{\"translate\":\"multiplayer.player.joined\",\"with\":[\"" + me + "\"]}",
			"{\"translate\":\"death.attack.player\",\"with\":[\"" + me + "\",\"Other\"]}",
			"{\"translate\":\"chat.type.advancement.task\",\"with\":[\"" + me + "\",\"Stone Age\"]}",
			"{\"translate\":\"chat.type.admin\",\"with\":[\"Other\",\"gave " + me + " an item\"]}")) {
			expectQuietLine(context, server, "tellraw @a " + notice, me, "바닐라 안내 줄에 울렸습니다 " + notice);
		}

		expectDing(context, () -> server.runCommand("tellraw @a {\"translate\":\"chat.type.text\",\"with\":[\"Other\",\"hey " + me + "\"]}"), "채팅 형식(chat.type.text)으로 온 서버 줄에 울리지 않았습니다");

		// 액션바(핫바 위에 뜨는 줄)는 채팅이 아니다. 26.3 은 액션바를 handleOverlay 로 받고, handleSystemMessage 의 둘째 값은 서버에서 온 줄인지다
		// (이 아래에서 채팅창에 넣는 줄은 서버가 보낸 줄로 넣는다).
		expectQuiet(() -> context.runOnClient(minecraft -> minecraft.gui.chatListener().handleOverlay(Component.literal(me))), "액션바에 뜨는 줄에 울렸습니다");

		// 내가 한 채팅: 돌아온 줄에 내 닉네임이 있지만(줄 앞의 "<닉네임>" 과 내용) 보낸 사람이 나라서 울리지 않는다.
		int beforeOwnChat = mention.dings();
		context.runOnClient(minecraft -> {
			minecraft.gui.hud.getChat().clearMessages(false);
			minecraft.player.connection.sendChat("hello " + me);
		});
		context.waitTicks(20);
		check(chatMessages(context).stream().anyMatch(line -> line.endsWith("<" + me + "> hello " + me)), "보낸 채팅이 20틱 안에 돌아오지 않아서 검사할 수 없습니다: " + chatMessages(context));
		check(mention.dings() == beforeOwnChat, "내가 한 채팅에 울렸습니다: 울린 횟수 " + beforeOwnChat + " → " + mention.dings());
		// 내 채팅이 돌아왔으므로 "보낸 직후"는 거기서 끝났다. 이어서 오는 서버 줄은 다른 사람의 것이다.
		expectDing(context, () -> server.runCommand(called), "내 채팅이 돌아온 뒤에 온 서버 줄에 울리지 않았습니다");

		// 보낸 직후 규칙 (채팅을 서버 메시지로 바꿔 보내는 서버): 무언가를 보낸 뒤 처음 오는 닉네임 줄 하나만 내 것으로 본다.
		context.runOnClient(minecraft -> mention.onSent());
		expectQuietLine(context, server, called, me, "내가 보낸 직후에 온 첫 서버 줄에 울렸습니다");
		expectDing(context, () -> server.runCommand(called), "내가 보낸 직후에 온 둘째 서버 줄에 울리지 않았습니다");
		// 보낸 지 오래됐으면 내 것으로 보지 않는다.
		context.runOnClient(minecraft -> mention.onSent());
		context.waitTicks(MentionModule.OWN_ECHO_TICKS + 1);
		expectDing(context, () -> server.runCommand(called), "보낸 지 한참 지나서 온 서버 줄에 울리지 않았습니다");

		// 실제로 채팅이나 명령어를 보내도 같다 (보내기 이벤트가 모듈에 이어져 있다). 보낸 그 자리에서 닉네임 줄을 받게 해서, 돌아오는 내 채팅보다 먼저 오게 한다.
		// 뒤따라 오는 줄(돌아온 내 채팅, /list 의 결과)에도 내 닉네임이 있지만 내가 보낸 사람이거나 명령어 결과라서 울리지 않는다.
		for (String sent : List.of("hello", "/list")) {
			int beforeSent = mention.dings();
			context.runOnClient(minecraft -> {
				minecraft.gui.hud.getChat().clearMessages(false);

				if (sent.startsWith("/")) {
					minecraft.player.connection.sendCommand(sent.substring(1));
				} else {
					minecraft.player.connection.sendChat(sent);
				}

				minecraft.gui.chatListener().handleSystemMessage(Component.literal("Other: hey " + me), true);
			});
			context.waitTicks(20);
			check(linesNaming(context, me) == 2, "\"" + sent + "\" 을 보낸 뒤 따라오는 줄이 20틱 안에 오지 않아서 검사할 수 없습니다: " + chatMessages(context));
			check(mention.dings() == beforeSent, "\"" + sent + "\" 을 보낸 직후에 온 닉네임 줄이나 뒤따라 온 줄에 울렸습니다: 울린 횟수 " + beforeSent + " → " + mention.dings());
			expectDing(context, () -> server.runCommand(called), "\"" + sent + "\" 을 보낸 뒤 둘째로 온 닉네임 줄에 울리지 않았습니다");
		}

		// 보낸 사람을 아는 채팅 (모듈의 처리 함수를 바로 부른다): 다른 사람이 내 닉네임을 부르면 울리고, 부르지 않았거나 보낸 사람이 나면 울리지 않는다.
		GameProfile other = new GameProfile(UUID.randomUUID(), "Other");
		Component calling = Component.literal("<Other> hey " + me);
		expectDing(context, () -> context.runOnClient(minecraft -> mention.onPlayerChat(calling, other)), "다른 사람이 닉네임을 불렀는데 울리지 않았습니다");
		expectQuiet(() -> context.runOnClient(minecraft -> mention.onPlayerChat(Component.literal("<Other> hello"), other)), "닉네임이 없는 채팅에 울렸습니다");
		expectQuiet(() -> context.runOnClient(minecraft -> mention.onPlayerChat(Component.literal("<" + me + "> hey " + me), new GameProfile(myId, me))), "보낸 사람이 나인 채팅에 울렸습니다");
		// 보낸 사람 없이 온 채팅은 서버 메시지처럼 다룬다.
		expectDing(context, () -> context.runOnClient(minecraft -> mention.onPlayerChat(calling, null)), "보낸 사람 없이 온 채팅에 울리지 않았습니다");

		// "서버 메시지도 확인"을 끄면 보낸 사람을 아는 채팅에만 울린다.
		context.runOnClient(minecraft -> mention.system.set(false));
		expectQuietLine(context, server, called, me, "\"서버 메시지도 확인\"을 껐는데 서버 줄에 울렸습니다");
		expectQuiet(() -> context.runOnClient(minecraft -> mention.onPlayerChat(calling, null)), "\"서버 메시지도 확인\"을 껐는데 보낸 사람 없이 온 채팅에 울렸습니다");
		expectDing(context, () -> context.runOnClient(minecraft -> mention.onPlayerChat(calling, other)), "\"서버 메시지도 확인\"을 껐더니 다른 사람의 채팅에도 울리지 않습니다");
		context.runOnClient(minecraft -> mention.system.reset());

		// 숨긴 사람의 줄: 바닐라는 시스템 메시지에 처음 나오는 "<이름>" 이 숨기거나 차단한 사람이면 그 줄을 채팅창에 올리지 않는다
		// (채팅 설정 "일치하는 이름 숨기기"가 켜져 있을 때). 올라오지 않은 줄에는 울리지 않는다.
		UUID hiddenId = UUID.randomUUID();
		Component fromHidden = Component.literal("<Hidden> hey " + me);
		boolean hideMatchedNames = context.computeOnClient(minecraft -> minecraft.options.hideMatchedNames().get());
		context.runOnClient(minecraft -> {
			minecraft.getPlayerSocialManager().addPlayer(new PlayerInfo(new GameProfile(hiddenId, "Hidden"), false));
			minecraft.getPlayerSocialManager().hidePlayer(hiddenId);
			minecraft.options.hideMatchedNames().set(true);
			minecraft.gui.hud.getChat().clearMessages(false);
		});
		expectQuiet(() -> context.runOnClient(minecraft -> minecraft.gui.chatListener().handleSystemMessage(fromHidden, true)), "바닐라가 채팅창에 올리지 않는 숨긴 사람의 줄에 울렸습니다");
		check(linesNaming(context, me) == 0, "바닐라가 숨긴 사람의 줄을 채팅창에 올려서 검사할 수 없습니다: " + chatMessages(context));
		// 보낸 사람 없이 오는 채팅 패킷(서버의 /say)은 바닐라가 이름을 보지 않고 올린다. 같은 글이라도 채팅창에 올라오고, 울린다.
		expectDing(context, () -> server.runCommand("say <Hidden> hey " + me), "보낸 사람 없이 온 채팅은 바닐라가 숨기지 않는데 울리지 않았습니다");
		check(linesNaming(context, me) == 1, "숨긴 사람의 이름을 적어 /say 로 한 말이 채팅창에 올라오지 않았습니다: " + chatMessages(context));
		// "일치하는 이름 숨기기"를 끄면 바닐라가 숨긴 사람의 줄도 올리고, 울린다.
		context.runOnClient(minecraft -> minecraft.options.hideMatchedNames().set(false));
		expectDing(context, () -> context.runOnClient(minecraft -> minecraft.gui.chatListener().handleSystemMessage(fromHidden, true)), "\"일치하는 이름 숨기기\"를 껐는데 숨긴 사람의 줄에 울리지 않았습니다");
		check(linesNaming(context, me) == 2, "\"일치하는 이름 숨기기\"를 껐는데 숨긴 사람의 줄이 채팅창에 올라오지 않았습니다: " + chatMessages(context));
		// 되돌린다: 설정, 숨김, 그리고 소셜 관리자가 기억한 이름.
		context.runOnClient(minecraft -> {
			minecraft.options.hideMatchedNames().set(hideMatchedNames);
			minecraft.getPlayerSocialManager().showPlayer(hiddenId);
			forgetDiscoveredName(minecraft.getPlayerSocialManager(), "Hidden");
		});
		check(context.computeOnClient(minecraft -> !minecraft.getPlayerSocialManager().isHidden(hiddenId) && minecraft.getPlayerSocialManager().getDiscoveredUUID("Hidden").equals(Util.NIL_UUID)),
			"숨긴 사람 검사가 소셜 관리자에 남긴 것을 지우지 못했습니다");

		// 채팅 설정이 "숨김"이면 채팅창이 그려지지 않는다. 보이지 않는 줄에는 서버 줄에도, 다른 사람의 채팅에도 울리지 않는다.
		// 설정은 클라이언트 작업 하나 안에서 바꿨다가 되돌린다. 저장하지 않으므로 서버에는 알려지지 않는다.
		int beforeHiddenChat = mention.dings();
		List<Integer> heardWhileHidden = context.computeOnClient(minecraft -> {
			ChatVisiblity visibility = minecraft.options.chatVisibility().get();
			minecraft.options.chatVisibility().set(ChatVisiblity.HIDDEN);
			minecraft.gui.chatListener().handleSystemMessage(Component.literal("Other: hey " + me), true);
			int afterServerLine = mention.dings();
			mention.onPlayerChat(calling, other);
			minecraft.options.chatVisibility().set(visibility);
			return List.of(afterServerLine, mention.dings());
		});
		check(heardWhileHidden.get(0) == beforeHiddenChat, "채팅을 숨겨 뒀는데 서버 줄에 울렸습니다: 울린 횟수 " + beforeHiddenChat + " → " + heardWhileHidden.get(0));
		check(heardWhileHidden.get(1).equals(heardWhileHidden.get(0)), "채팅을 숨겨 뒀는데 다른 사람의 채팅에 울렸습니다: 울린 횟수 " + heardWhileHidden.get(0) + " → " + heardWhileHidden.get(1));

		// 서버가 /say 로 한 말: 보낸 사람 없는 채팅 패킷으로 와서 서버 메시지처럼 다룬다. 채팅 설정이 되돌아와 있으니 채팅창에 올라오고, 울린다.
		context.runOnClient(minecraft -> minecraft.gui.hud.getChat().clearMessages(false));
		expectDing(context, () -> server.runCommand("say hey " + me), "서버가 /say 로 한 말에 울리지 않았습니다");
		check(linesNaming(context, me) == 1, "서버가 /say 로 한 말이 채팅창에 올라오지 않았습니다: " + chatMessages(context));

		// 꺼져 있는 동안에도 다시 울리기까지의 시간은 흐른다: 울린 직후에 껐다가 그 시간이 지나서 켜면 바로 울린다.
		int beforeOff = mention.dings();
		server.runCommand(called);
		awaitDing(context, beforeOff, "모듈을 끄기 전의 서버 줄에 울리지 않았습니다");
		context.runOnClient(minecraft -> mention.setEnabled(false));
		context.waitTicks(MentionModule.COOLDOWN_TICKS + 1);
		context.runOnClient(minecraft -> mention.setEnabled(true));
		expectDing(context, () -> server.runCommand(called), "모듈을 꺼 둔 동안 다시 울리기까지의 시간이 흐르지 않았습니다");

		int dings = mention.dings() - dingsAtStart;
		int notes = mention.notes() - notesAtStart;
		check(notes == dings * 2, "한 번 울릴 때마다 두 음을 내야 합니다: " + dings + "번 울리고 음 " + notes + "개");

		// 설정 화면: 음량과 "서버 메시지도 확인". 커서는 구석으로 치워 둔다.
		context.runOnClient(minecraft -> minecraft.gui.hud.getChat().clearMessages(false));
		input.setCursorPos(2, 2);
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.MENTION));
		context.takeScreenshot("settings-mention");
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);

		context.runOnClient(minecraft -> {
			mention.resetSettings();
			mention.setEnabled(false);
		});
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 멘션 알림 — 닉네임 {} 으로 검사했습니다. {}번 울리고 음 {}개를 냈습니다", me, dings, notes);
	}

	/** 멘션 알림이 울린 횟수가 before 에서 하나 늘 때까지 기다린다 (최대 40틱). */
	private static void awaitDing(ClientGameTestContext context, int before, String message) {
		for (int tick = 0; tick < 40 && Modules.MENTION.dings() == before; tick++) {
			context.waitTick();
		}

		check(Modules.MENTION.dings() == before + 1, message + ": 울린 횟수 " + before + " → " + Modules.MENTION.dings());
	}

	/**
	 * trigger 가 멘션 알림을 한 번 울리는지 본다. 그 뒤 다시 울리기까지의 시간을 넘겨 기다려서, 다음 검사가 그 시간 때문에 조용한 일이 없게 한다.
	 * 기다리는 동안 더 울려도 안 된다.
	 */
	private static void expectDing(ClientGameTestContext context, Runnable trigger, String message) {
		int before = Modules.MENTION.dings();
		trigger.run();
		awaitDing(context, before, message);
		context.waitTicks(MentionModule.COOLDOWN_TICKS + 1);
		check(Modules.MENTION.dings() == before + 1, message + " (한 번만 울려야 합니다): 울린 횟수 " + before + " → " + Modules.MENTION.dings());
	}

	/** trigger 가 멘션 알림을 울리지 않는지 본다. 모듈이 줄을 그 자리에서 처리하는 trigger 에만 쓴다 (패킷으로 오는 줄은 expectQuietLine). */
	private static void expectQuiet(Runnable trigger, String message) {
		int before = Modules.MENTION.dings();
		trigger.run();
		check(Modules.MENTION.dings() == before, message + ": 울린 횟수 " + before + " → " + Modules.MENTION.dings());
	}

	/** 서버 명령어로 보낸 줄에 10틱이 지나도 멘션 알림이 울리지 않는지 본다. 줄이 오지 않아서 조용했던 것이 아닌지는 채팅창에 올라온 닉네임으로 확인한다. */
	private static void expectQuietLine(ClientGameTestContext context, TestServerContext server, String command, String name, String message) {
		int before = Modules.MENTION.dings();
		context.runOnClient(minecraft -> minecraft.gui.hud.getChat().clearMessages(false));
		server.runCommand(command);
		context.waitTicks(10);
		check(linesNaming(context, name) == 1, message + " (서버 줄이 10틱 안에 오지 않아서 검사할 수 없습니다): " + chatMessages(context));
		check(Modules.MENTION.dings() == before, message + ": 울린 횟수 " + before + " → " + Modules.MENTION.dings());
	}

	/** 채팅창에 올라온 줄 가운데 그 닉네임이 든 줄의 수. */
	private static long linesNaming(ClientGameTestContext context, String name) {
		return chatMessages(context).stream().filter(line -> line.contains(name)).count();
	}

	/** 소셜 관리자가 기억한 이름 하나를 지운다. 지우는 함수가 없어서 이름과 UUID 를 짝지어 둔 표를 형식(Map)으로 찾는다. */
	private static void forgetDiscoveredName(PlayerSocialManager social, String name) {
		try {
			for (Field field : PlayerSocialManager.class.getDeclaredFields()) {
				if (Map.class.isAssignableFrom(field.getType())) {
					field.setAccessible(true);
					((Map<?, ?>) field.get(social)).remove(name);
				}
			}
		} catch (IllegalAccessException e) {
			throw new AssertionError("소셜 관리자가 기억한 이름을 지울 수 없습니다", e);
		}
	}

	/**
	 * 게임 실행 표지 파일: 게임이 켜져 있는 동안 설정 폴더에 cafeteria.running 이 있고, 따로 도는 스레드가 그 수정 시각을 5초마다 지금으로 바꾼다.
	 * 런처는 이 파일의 수정 시각이 20초 안이면 게임이 켜져 있다고 본다. 파일 이름과 폴더는 런처와의 약속이라 여기서도 글자 그대로 적는다.
	 */
	private static void testRunningMarker(ClientGameTestContext context) {
		Path dir = FabricLoader.getInstance().getConfigDir();
		Path file = dir.resolve("cafeteria.running");

		try {
			check(Files.isRegularFile(file), "게임이 켜져 있는데 표지 파일이 없습니다: " + file);
			String content = Files.readString(file, StandardCharsets.UTF_8).strip();
			check(content.matches("[0-9]+") && content.equals(String.valueOf(ProcessHandle.current().pid())), "표지 파일의 내용이 이 게임의 프로세스 id 숫자가 아닙니다: " + content);
			// 게임을 켠 지 한참 지났으므로, 갱신이 멈춰 있었다면 수정 시각이 훨씬 오래됐을 것이다.
			long before = Files.getLastModifiedTime(file).toMillis();
			long age = System.currentTimeMillis() - before;
			check(Math.abs(age) < 10_000, "표지 파일의 수정 시각이 지금으로부터 10초 안이 아닙니다: " + age + "ms 전");
			List<Thread> running = runningMarkerThreads();
			check(running.size() == 1 && running.get(0).isDaemon(), "표지를 갱신하는 데몬 스레드가 하나가 아닙니다: " + running);

			// 이미 돌고 있을 때 다시 켜도 스레드가 늘지 않는다.
			RunningMarker.start(dir);
			check(runningMarkerThreads().equals(running), "이미 돌고 있는데 다시 켰더니 갱신 스레드가 바뀌었습니다: " + runningMarkerThreads());

			// 7초(게임 틱은 실제 시간보다 빨리 가지 않는다) 뒤에는 그 사이에 한 번 이상 갱신돼 있다.
			context.waitTicks(140);
			long after = Files.getLastModifiedTime(file).toMillis();
			check(after > before, "7초를 기다렸는데 표지 파일의 수정 시각이 갱신되지 않았습니다: " + before + " → " + after);

			// 다른 무언가가 파일을 지워도 다음 갱신 때 다시 쓴다.
			Files.delete(file);
			context.waitTicks(140);
			check(Files.isRegularFile(file) && Files.readString(file, StandardCharsets.UTF_8).strip().equals(content), "밖에서 지운 표지 파일을 7초 안에 다시 쓰지 않았습니다: " + file);

			// 멈추면 파일을 지우고 스레드도 다음 갱신 때까지 기다리지 않고 곧 끝난다. 한 번 더 멈춰도 문제없다.
			RunningMarker.stop();
			check(!Files.exists(file), "표지를 멈췄는데 파일이 남아 있습니다: " + file);
			running.get(0).join(1000);
			check(!running.get(0).isAlive(), "표지를 멈췄는데 갱신 스레드가 끝나지 않았습니다");
			RunningMarker.stop();
			check(!Files.exists(file), "표지를 두 번 멈췄더니 파일이 생겼습니다: " + file);

			// 다시 켜면 파일과 스레드가 다시 생긴다. 다음 검사와 실제 종료를 위해 켜 둔 채로 끝낸다.
			RunningMarker.start(dir);
			check(Files.isRegularFile(file), "표지를 다시 켰는데 파일이 없습니다: " + file);
			check(runningMarkerThreads().size() == 1, "표지를 다시 켰는데 갱신 스레드가 하나가 아닙니다: " + runningMarkerThreads());
			CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 게임 실행 표지 — 수정 시각이 처음에 {}ms 전이었고 7초 뒤 {}ms 늘었습니다. 밖에서 지우면 다시 쓰고, 멈추면 지우고, 다시 켜면 다시 씁니다", age, after - before);
		} catch (java.io.IOException e) {
			throw new AssertionError("게임 실행 표지 파일을 다룰 수 없습니다: " + file, e);
		} catch (InterruptedException e) {
			throw new AssertionError("표지를 갱신하는 스레드가 끝나기를 기다리다가 끊겼습니다", e);
		}
	}

	/** 지금 살아 있는, 게임 실행 표지를 갱신하는 스레드. */
	private static List<Thread> runningMarkerThreads() {
		return Thread.getAllStackTraces().keySet().stream().filter(thread -> "Cafeteria-RunningMarker".equals(thread.getName())).toList();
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

	/** 바뀐 것이 없으면 설정 파일을 다시 쓰지 않는다. 바뀌었거나, 파일이 없어졌거나, 밖에서 바뀐 파일을 읽은 뒤면 쓴다. */
	private static void testConfigUnchanged(ClientGameTestContext context) {
		Path file = FabricLoader.getInstance().getConfigDir().resolve("cafeteria.json");
		java.nio.file.attribute.FileTime past = java.nio.file.attribute.FileTime.fromMillis(1_000_000_000_000L);

		try {
			double factor = Modules.ZOOM.factor.get();
			context.runOnClient(minecraft -> ConfigManager.save());
			String saved = Files.readString(file, StandardCharsets.UTF_8);
			Files.setLastModifiedTime(file, past);
			context.runOnClient(minecraft -> ConfigManager.save());
			check(Files.getLastModifiedTime(file).equals(past), "바뀐 것이 없는데 설정 파일을 다시 썼습니다");

			context.runOnClient(minecraft -> {
				Modules.ZOOM.factor.set(factor == 5.0 ? 6.0 : 5.0);
				ConfigManager.save();
			});
			String changed = Files.readString(file, StandardCharsets.UTF_8);
			check(!changed.equals(saved) && !Files.getLastModifiedTime(file).equals(past), "바꾼 설정을 저장하지 않았습니다");

			Files.delete(file);
			context.runOnClient(minecraft -> ConfigManager.save());
			check(Files.isRegularFile(file) && Files.readString(file, StandardCharsets.UTF_8).equals(changed), "없어진 설정 파일을 다시 쓰지 않았습니다");

			// 게임이 마지막으로 쓴 것과 같은 설정이라도, 그사이 밖에서 바뀐 파일을 읽었으면 다시 써야 한다.
			Files.writeString(file, saved, StandardCharsets.UTF_8);
			context.runOnClient(minecraft -> {
				ConfigManager.load();
				Modules.ZOOM.factor.set(factor == 5.0 ? 6.0 : 5.0);
				ConfigManager.save();
			});
			check(Files.readString(file, StandardCharsets.UTF_8).equals(changed), "밖에서 바뀐 설정 파일을 읽은 뒤 바꾼 설정을 저장하지 않았습니다");
			context.runOnClient(minecraft -> {
				Modules.ZOOM.factor.set(factor);
				ConfigManager.save();
			});
		} catch (java.io.IOException e) {
			throw new AssertionError("설정 파일을 다룰 수 없습니다: " + file, e);
		}
	}

	/**
	 * 한 스레드가 설정을 읽는 동안 다른 스레드의 load·ensureLoaded 가 그 읽기가 끝날 때까지 기다리는지 본다 (덜 읽힌 값을 보지 않게).
	 * 읽는 쪽이 잡는 ConfigManager 클래스 잠금을 테스트가 대신 잡고서, 다른 스레드의 호출이 그 앞에서 막혀 있다가 잠금을 놓으면 끝나는지 확인한다.
	 */
	private static void checkWaitsForConfigLock(String name, Runnable call) {
		Thread caller = new Thread(call, "cafeteria-gametest-config-" + name);
		caller.setDaemon(true);

		try {
			synchronized (ConfigManager.class) {
				caller.start();
				long deadline = System.nanoTime() + 2_000_000_000L;

				// 잠금을 잡지 않는 호출이면 곧바로 끝나서 스레드가 죽고, 잡는 호출이면 잠금 앞에서 막힌다.
				while (caller.isAlive() && caller.getState() != Thread.State.BLOCKED && System.nanoTime() < deadline) {
					Thread.sleep(5);
				}

				check(caller.getState() == Thread.State.BLOCKED, "설정을 읽는 잠금이 잡혀 있는데 ConfigManager." + name + " 가 기다리지 않았습니다: " + caller.getState());
			}

			caller.join(5000);
		} catch (InterruptedException e) {
			throw new AssertionError("ConfigManager." + name + " 의 잠금 검사를 기다리다가 끊겼습니다", e);
		}

		check(!caller.isAlive(), "잠금을 놓았는데 ConfigManager." + name + " 가 끝나지 않았습니다");
	}

	private static double zoomFactor(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> Modules.ZOOM.displayedFactor());
	}

	private static int selectedSlot(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> minecraft.player.getInventory().getSelectedSlot());
	}

	/** 서버가 아는 플레이어의 고른 핫바 칸. */
	private static int serverSelectedSlot(TestServerContext server) {
		return server.computeOnServer(minecraftServer -> minecraftServer.getPlayerList().getPlayers().get(0).getInventory().getSelectedSlot());
	}

	private static float playerYaw(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> minecraft.player.getYRot());
	}

	private static float cameraYaw(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> minecraft.gameRenderer.mainCamera().yRot());
	}

	private static CameraType cameraType(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> minecraft.options.getCameraType());
	}

	private static boolean near(double actual, double expected) {
		return Math.abs(actual - expected) < 0.05;
	}

	/** 계산 오차만 허용하는 비교 (1% 단위 크기처럼 near 보다 촘촘해야 하는 값). */
	private static boolean exactly(double actual, double expected) {
		return Math.abs(actual - expected) < 1.0e-6;
	}

	/** 화면에 직접 넘기는 마우스 이벤트. 버튼은 숫자가 아니라 InputConstants.MOUSE_BUTTON_* 로 준다 (26.3 은 SDL 번호: 왼쪽 1, 가운데 2, 오른쪽 3). */
	private static MouseButtonEvent mouse(double x, double y, int button) {
		return mouse(x, y, button, 0);
	}

	/** 조합 키(SDL 값, heldModifiers)를 실은 마우스 이벤트. 클라이언트 스레드에서 부른다. */
	private static MouseButtonEvent mouse(double x, double y, int button, int modifiers) {
		useMouse(Minecraft.getInstance());
		return new MouseButtonEvent(x, y, new MouseButtonInfo(button, modifiers));
	}

	/**
	 * 화면에 마우스 입력을 직접 넘기기 전에 바닐라의 MouseHandler 처럼 마지막 입력을 마우스로 적는다.
	 * 26.4 의 위젯은 마지막 입력이 키보드(방향키, Tab, Enter)면 마우스가 위에 있어도 클릭과 휠을 받지 않는다 (AbstractWidget.isMouseOver).
	 */
	private static void useMouse(Minecraft minecraft) {
		minecraft.setLastInputType(net.minecraft.client.InputType.MOUSE);
	}

	/**
	 * 키 이벤트. 둘째 값은 SDL 이 같은 키에 함께 보내는 키 코드다 (바닐라의 Ctrl+A·지우기 같은 단축키는 이 값을 본다).
	 * TestInput 이 키를 누를 때와 같은 방법으로 구한다. 클라이언트 스레드에서 부른다.
	 */
	private static KeyEvent key(int key, int modifiers) {
		return new KeyEvent(key, SDLKeyboard.SDL_GetKeyFromScancode(key, (short) 0, false), modifiers, false);
	}

	/**
	 * TestInput 으로 누르고 있는 조합 키(holdShift·holdControl·holdAlt)를 실제 SDL 입력처럼 이벤트에 싣는 값 (왼쪽 키를 누른 것으로).
	 * 26.3 의 TestInput 은 키·마우스 이벤트에 조합 키를 싣지 않는다 (늘 0). 바닐라와 모드는 이벤트의 조합 키를 보므로,
	 * 조합 키를 누른 채 누르는 검사는 이 값을 실어 보낸다. 클라이언트 스레드에서 부른다.
	 */
	private static int heldModifiers(Minecraft minecraft) {
		return (minecraft.hasShiftDown() ? SDLKeycode.SDL_KMOD_LSHIFT : 0)
			| (minecraft.hasControlDown() ? SDLKeycode.SDL_KMOD_LCTRL : 0)
			| (minecraft.hasAltDown() ? SDLKeycode.SDL_KMOD_LALT : 0);
	}

	/** 실제 키보드처럼(바닐라 KeyboardHandler 를 거쳐) key 를 눌렀다 뗀다. 누르고 있는 조합 키를 싣는다. */
	private static void pressKeyWithModifiers(ClientGameTestContext context, int key) {
		context.runOnClient(minecraft -> {
			KeyEvent event = key(key, heldModifiers(minecraft));
			minecraft.keyboardHandler.keyPress(minecraft.getWindow().handle(), InputConstants.PRESS, event);
			minecraft.keyboardHandler.keyPress(minecraft.getWindow().handle(), InputConstants.RELEASE, event);
		});
		context.waitTick();
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}
}
