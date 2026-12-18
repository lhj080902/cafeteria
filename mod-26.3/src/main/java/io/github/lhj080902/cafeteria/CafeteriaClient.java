package io.github.lhj080902.cafeteria;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.StringArgumentType;
import io.github.lhj080902.cafeteria.compat.Canvas;
import io.github.lhj080902.cafeteria.compat.WorldToScreen;
import io.github.lhj080902.cafeteria.config.ConfigManager;
import io.github.lhj080902.cafeteria.fastpack.FastPack;
import io.github.lhj080902.cafeteria.gui.HudEditScreen;
import io.github.lhj080902.cafeteria.gui.PauseButtons;
import io.github.lhj080902.cafeteria.gui.ContainerPreviewTooltip;
import io.github.lhj080902.cafeteria.hud.CombatTracker;
import io.github.lhj080902.cafeteria.hud.HudRenderer;
import io.github.lhj080902.cafeteria.module.Module;
import io.github.lhj080902.cafeteria.render.HealthBarRenderer;
import io.github.lhj080902.cafeteria.util.ScreenshotClipboard;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.ClientTooltipComponentCallback;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class CafeteriaClient implements ClientModInitializer {

	public static final String MOD_ID = "cafeteria";
	public static final Logger LOGGER = LoggerFactory.getLogger("Cafeteria");

	/** 키 설정 화면의 분류. 화면에 보이는 이름은 번역 키 key.category.cafeteria.main. */
	public static final KeyMapping.Category KEY_CATEGORY = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "main"));

	/** 키 설정 화면의 "Cafeteria Client" 항목에서 바꿀 수 있다. */
	public static KeyMapping menuKey;
	/** 매크로 편집 화면을 바로 여는 키 (기본 오른쪽 Ctrl). */
	public static KeyMapping macroKey;
	public static KeyMapping freelookKey;
	public static KeyMapping zoomKey;
	public static KeyMapping fullbrightKey;
	/** 히트박스 켜기/끄기 키. 기본은 정하지 않음 (조작 설정에서 정한다). */
	public static KeyMapping hitboxKey;
	/** 채팅 검색 키 (기본 Y). 게임 중에 누르면 채팅을 열고 검색칸에 바로 입력한다. */
	public static KeyMapping chatSearchKey;
	/** 핫바 빠른 변경 키 (기본 왼쪽 Alt, 프리룩과 같음). 누른 채 휠을 돌리면 핫바가 다른 줄로 옮겨 간다. 둘 다 키를 직접 읽어서 겹쳐도 동작한다. */
	public static KeyMapping hotbarCycleKey;
	/** 겉날개 스왑 키. 기본은 정하지 않음 (조작 설정이나 모듈 설정 화면의 키 버튼에서 정한다). 누르면 흉갑과 겉날개를 바꿔 입는다. */
	public static KeyMapping elytraSwapKey;

	@Override
	public void onInitializeClient() {
		// 스크린샷을 클립보드에 넣을 수 있도록, 자바 화면 기능이 처음 쓰이기 전에 준비해 둔다.
		ScreenshotClipboard.prepare();
		menuKey = register("key.cafeteria.menu", InputConstants.KEY_RSHIFT);
		macroKey = register("key.cafeteria.macro", InputConstants.KEY_RCONTROL);
		freelookKey = register("key.cafeteria.freelook", InputConstants.KEY_LALT);
		zoomKey = register("key.cafeteria.zoom", InputConstants.KEY_C);
		fullbrightKey = register("key.cafeteria.fullbright", InputConstants.KEY_G);
		hitboxKey = register("key.cafeteria.hitbox", InputConstants.UNKNOWN.getValue());
		chatSearchKey = register("key.cafeteria.chat_search", InputConstants.KEY_Y);
		hotbarCycleKey = register("key.cafeteria.hotbar_cycle", InputConstants.KEY_LALT);
		elytraSwapKey = register("key.cafeteria.elytra_swap", InputConstants.UNKNOWN.getValue());
		// 한 번 눌러서 동작하는 키는 다른 키 설정과 겹쳐도 동작하도록 직접 센다.
		KeyState.track(menuKey);
		KeyState.track(macroKey);
		KeyState.track(freelookKey);
		KeyState.track(fullbrightKey);
		KeyState.track(hitboxKey);
		KeyState.track(chatSearchKey);
		KeyState.track(elytraSwapKey);
		// 줌과 핫바 빠른 변경은 누르고 있는지만 보지만, 전체 스위치를 꺼 둔 동안의 안내(MasterSwitch)를 위해 누름도 센다.
		KeyState.track(zoomKey);
		KeyState.track(hotbarCycleKey);
		ConfigManager.load();
		ClientTickEvents.END_CLIENT_TICK.register(CafeteriaClient::tick);
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hitResult) -> {
			Minecraft minecraft = Minecraft.getInstance();

			if (level.isClientSide() && player == minecraft.player) {
				CombatTracker.onAttack(minecraft, entity);
			}

			return InteractionResult.PASS;
		});
		// 채팅보다 위 층에 그려서 채팅 글자와 배경이 HUD 를 가리지 않게 한다. (Tab 플레이어 목록보다는 아래)
		HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath(MOD_ID, "hud"), (graphics, deltaTracker) -> HudRenderer.render(new Canvas(graphics)));
		// 체력바는 바닐라 HUD 의 맨 앞 단계보다 먼저 그린다. 월드보다는 앞이고 조준선·핫바·채팅보다는 뒤다. F1 로 HUD 를 숨기면 같이 숨는다.
		HudElementRegistry.attachElementBefore(VanillaHudElements.MISC_OVERLAYS, Identifier.fromNamespaceAndPath(MOD_ID, "health_bar"), (graphics, deltaTracker) -> HealthBarRenderer.render(new Canvas(graphics), new WorldToScreen.PartialTicks(deltaTracker)));
		// 핫바 빠른 변경의 줄 표시는 핫바 바로 다음 층이다. 핫바 층의 조건을 물려받아 F1 이면 그리지 않는다.
		// 26.3 의 Fabric API 는 핫바(HOTBAR)와 체력·배고픔 등의 막대를 따로 나눠서, 1.21.4 의 HOTBAR_AND_BARS 대신 핫바 다음에 둔다.
		HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, Identifier.fromNamespaceAndPath(MOD_ID, "hotbar_cycle"), (graphics, deltaTracker) -> Modules.HOTBAR_CYCLE.renderIndicator(new Canvas(graphics)));
		// 체력바가 머리 위 지점을 화면 좌표로 옮길 때 쓸, 그 프레임의 행렬과 카메라 위치를 받아 둔다.
		LevelRenderEvents.END_EXTRACTION.register(WorldToScreen::captureFrame);
		// 스크린샷 안내의 [복사] 버튼이 실행하는 명령어: /cafeteria screenshot copy <파일 이름>
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> dispatcher.register(
			ClientCommands.literal("cafeteria").then(ClientCommands.literal("screenshot").then(ClientCommands.literal("copy").then(
				ClientCommands.argument("file", StringArgumentType.greedyString()).executes(context -> {
					Modules.SCREENSHOT.copyByName(StringArgumentType.getString(context, "file"));
					return 1;
				}))))));
		// 컨테이너 미리보기가 툴팁에 넣은 자료를 실제로 그리는 쪽과 이어 준다.
		ClientTooltipComponentCallback.EVENT.register(data -> data instanceof ContainerPreviewTooltip preview ? new ContainerPreviewTooltip.Renderer(preview) : null);
		// 멘션 알림에 받은 채팅 줄과, 내가 채팅이나 명령어를 보낸 때를 알려 준다.
		// 바닐라에서는 넷 다 클라이언트 스레드에서 불린다 (받은 줄은 패킷 처리가 클라이언트 스레드로 넘긴 뒤에, 보내기는 채팅 화면에서).
		ClientReceiveMessageEvents.CHAT.register((message, signedMessage, sender, params, receptionTimestamp) -> Modules.MENTION.onPlayerChat(message, sender));
		ClientReceiveMessageEvents.GAME.register(Modules.MENTION::onSystemMessage);
		ClientSendMessageEvents.CHAT.register(message -> Modules.MENTION.onSent());
		ClientSendMessageEvents.COMMAND.register(command -> Modules.MENTION.onSent());
		// Esc 메뉴에 "Cafeteria" 와 "서버 목록" 버튼을 붙인다.
		ScreenEvents.AFTER_INIT.register((minecraft, screen, width, height) -> {
			if (screen instanceof net.minecraft.client.gui.screens.PauseScreen pause) {
				PauseButtons.add(minecraft, pause, Screens.getWidgets(pause));
			}

			// 채팅 검색: 채팅 화면에 검색칸을 붙인다.
			if (screen instanceof net.minecraft.client.gui.screens.ChatScreen chat) {
				Modules.CHAT_SEARCH.attach(minecraft, chat);
			}
		});
		// 채팅 검색: 창 크기가 바뀌어 채팅 화면을 다시 만들 때 검색칸의 초점을 이어 준다.
		ScreenEvents.BEFORE_INIT.register((minecraft, screen, width, height) -> {
			if (screen instanceof net.minecraft.client.gui.screens.ChatScreen) {
				Modules.CHAT_SEARCH.beforeInit(screen);
			}
		});
		ClientLifecycleEvents.CLIENT_STOPPING.register(minecraft -> {
			ConfigManager.save();
			// 런처는 표지가 없어지면 게임이 꺼졌다고 보고 설정 파일을 바꿀 수 있다. 그 순간에는 설정 저장이 끝나 있어야 하므로 저장 다음에 지운다.
			RunningMarker.stop();
		});
		// 게임이 켜져 있다는 것을 Cafeteria 런처가 알 수 있게 표지 파일을 두고 계속 갱신한다.
		RunningMarker.start(FabricLoader.getInstance().getConfigDir());
		LOGGER.info("Cafeteria Client 로드 완료 (모듈 {}개)", Modules.ALL.size());
	}

	private static KeyMapping register(String name, int defaultKey) {
		return KeyMappingHelper.registerKeyMapping(new KeyMapping(name, InputConstants.Type.KEYBOARD, defaultKey, KEY_CATEGORY));
	}

	private static void tick(Minecraft minecraft) {
		KeyState.tick();

		while (KeyState.consumeClick(menuKey)) {
			if (minecraft.gui.screen() == null) {
				minecraft.gui.setScreen(new HudEditScreen(null));
			}
		}

		// 처음 쓰는 사람에게 메뉴 키를 한 번 알린다. 월드를 불러오는 화면이나 리소스를 읽는 화면이 가리지 않을 때까지 기다린다.
		if (!ConfigManager.hinted() && minecraft.player != null && minecraft.gui.screen() == null && minecraft.gui.overlay() == null) {
			if (!menuKey.isUnbound()) {
				minecraft.gui.hud.setOverlayMessage(Component.translatable("cafeteria.message.menu_hint", menuKey.getTranslatedKeyMessage()), false);
			}

			ConfigManager.markHinted();
		}

		// 전체 스위치가 꺼져 있으면 여기서 모듈 키의 누름을 모두 버린다. 아래는 켜져 있을 때만 할 일이 남는다.
		MasterSwitch.tick(minecraft);

		while (KeyState.consumeClick(macroKey)) {
			if (minecraft.gui.screen() == null && Modules.MACRO.isEnabled()) {
				minecraft.gui.setScreen(new io.github.lhj080902.cafeteria.gui.MacroScreen(null));
			}
		}

		while (KeyState.consumeClick(fullbrightKey)) {
			Modules.FULLBRIGHT.toggle();
			ConfigManager.save();
			// 켜졌는지 꺼졌는지 핫바 위에 잠깐 알려 준다.
			minecraft.gui.hud.setOverlayMessage(
				Component.translatable(Modules.FULLBRIGHT.isEnabled() ? "cafeteria.message.fullbright_on" : "cafeteria.message.fullbright_off"), false);
		}

		while (KeyState.consumeClick(hitboxKey)) {
			Modules.HITBOX.toggle();
			ConfigManager.save();
			minecraft.gui.hud.setOverlayMessage(
				Component.translatable(Modules.HITBOX.isEnabled() ? "cafeteria.message.hitbox_on" : "cafeteria.message.hitbox_off"), false);
		}

		// 채팅 검색 키: 채팅은 키를 누른 다음 틱에 열리므로, 키와 함께 오는 글자(y)는 화면이 없을 때 와서 검색칸에 들어가지 않는다.
		while (KeyState.consumeClick(chatSearchKey)) {
			if (minecraft.gui.screen() == null && minecraft.player != null && Modules.CHAT_SEARCH.isEnabled()) {
				Modules.CHAT_SEARCH.openChat(minecraft);
			}
		}

		for (Module module : Modules.ALL) {
			module.tick(minecraft);
		}

		CombatTracker.tick(minecraft);
		FastPack.afterStartup(minecraft);
		FastPack.flushNotices(minecraft);
		// 이 틱이 접속 끊김을 처리했다면 그것은 이미 끝났다 (틱의 끝). 미뤄 둔 리소스 다시 읽기는 여기서 시작해야 그 처리에 버려지지 않는다.
		FastPack.reloadIfDeferred();
	}
}
