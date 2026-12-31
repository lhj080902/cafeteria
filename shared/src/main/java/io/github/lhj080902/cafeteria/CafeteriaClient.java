package io.github.lhj080902.cafeteria;

import io.github.lhj080902.cafeteria.chunkmemory.ChunkMemory;
import io.github.lhj080902.cafeteria.compat.Game;
import io.github.lhj080902.cafeteria.compat.Hooks;
import io.github.lhj080902.cafeteria.compat.Keys;
import io.github.lhj080902.cafeteria.config.ConfigManager;
import io.github.lhj080902.cafeteria.fastpack.FastPack;
import io.github.lhj080902.cafeteria.gui.HudEditScreen;
import io.github.lhj080902.cafeteria.gui.PauseButtons;
import io.github.lhj080902.cafeteria.hud.CombatTracker;
import io.github.lhj080902.cafeteria.jamsucraft.Jamsucraft;
import io.github.lhj080902.cafeteria.module.Module;
import io.github.lhj080902.cafeteria.util.ScreenshotClipboard;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class CafeteriaClient implements ClientModInitializer {

	public static final String MOD_ID = "cafeteria";
	public static final Logger LOGGER = LoggerFactory.getLogger("Cafeteria");

	static {
		// 키 설정 화면의 Cafeteria Client 묶음. 26.x 는 묶음을 만든 차례대로 화면에 놓이므로 예전처럼 이 클래스가 처음 쓰일 때 만든다 (Keys.registerCategory).
		Keys.registerCategory();
	}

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
	/** 겉날개 스왑 키. 기본은 정하지 않음 (조작 설정이나 모듈 설정 화면의 키 버튼에서 정한다). 누르면 흉갑과 겉날개를 바꿔 입는다. 겉날개 스왑이 없는 판(1.20.1)에서는 null. */
	public static KeyMapping elytraSwapKey;

	@Override
	public void onInitializeClient() {
		// 스크린샷을 클립보드에 넣을 수 있도록, 자바 화면 기능이 처음 쓰이기 전에 준비해 둔다.
		ScreenshotClipboard.prepare();
		menuKey = Keys.register("key.cafeteria.menu", Keys.RIGHT_SHIFT);
		macroKey = Keys.register("key.cafeteria.macro", Keys.RIGHT_CONTROL);
		freelookKey = Keys.register("key.cafeteria.freelook", Keys.LEFT_ALT);
		zoomKey = Keys.register("key.cafeteria.zoom", Keys.C);
		fullbrightKey = Keys.register("key.cafeteria.fullbright", Keys.G);
		hitboxKey = Keys.register("key.cafeteria.hitbox", Keys.UNKNOWN);
		chatSearchKey = Keys.register("key.cafeteria.chat_search", Keys.Y);
		hotbarCycleKey = Keys.register("key.cafeteria.hotbar_cycle", Keys.LEFT_ALT);

		if (Modules.ELYTRA_SWAP != null) {
			elytraSwapKey = Keys.register("key.cafeteria.elytra_swap", Keys.UNKNOWN);
		}

		// 한 번 눌러서 동작하는 키는 다른 키 설정과 겹쳐도 동작하도록 직접 센다.
		KeyState.track(menuKey);
		KeyState.track(macroKey);
		KeyState.track(freelookKey);
		KeyState.track(fullbrightKey);
		KeyState.track(hitboxKey);
		KeyState.track(chatSearchKey);

		if (elytraSwapKey != null) {
			KeyState.track(elytraSwapKey);
		}

		// 줌과 핫바 빠른 변경은 누르고 있는지만 보지만, 전체 스위치를 꺼 둔 동안의 안내(MasterSwitch)를 위해 누름도 센다.
		KeyState.track(zoomKey);
		KeyState.track(hotbarCycleKey);
		Jamsucraft.registerKey();
		ConfigManager.load();
		ClientTickEvents.START_CLIENT_TICK.register(ChunkMemory::tick);
		ClientTickEvents.END_CLIENT_TICK.register(CafeteriaClient::tick);
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hitResult) -> {
			Minecraft minecraft = Minecraft.getInstance();

			if (level.isClientSide() && player == minecraft.player) {
				CombatTracker.onAttack(minecraft, entity);
			}

			return InteractionResult.PASS;
		});
		// 앞 서버의 콤보와 리치를 지운다. 1.20.1 은 프록시가 다른 서버로 옮겨 줄 때 플레이어가 잠깐도 없어지지 않아서 CombatTracker 의 틱이 알지 못한다.
		ClientPlayConnectionEvents.JOIN.register((listener, sender, minecraft) -> CombatTracker.reset());
		// HUD 층, 체력바가 쓸 그 프레임의 행렬, 명령어, 컨테이너 미리보기의 툴팁, 멘션 알림의 채팅 이벤트 (판마다 Fabric API 가 다르다).
		Hooks.register();
		// Esc 메뉴에 "Cafeteria" 와 "서버 목록" 버튼을 붙인다.
		ScreenEvents.AFTER_INIT.register((minecraft, screen, width, height) -> {
			if (screen instanceof net.minecraft.client.gui.screens.PauseScreen pause) {
				PauseButtons.add(pause, Game.buttons(pause));
			}

			// 채팅 검색: 채팅 화면에 검색칸을 붙인다.
			if (screen instanceof net.minecraft.client.gui.screens.ChatScreen chat) {
				Modules.CHAT_SEARCH.attach(minecraft, chat);
			}

			// 서버 목록과 Esc 메뉴의 오른쪽 위에 "잠수크래프트" 버튼을 붙인다. 막힌 자리를 비켜 가므로 다른 버튼을 붙인 다음에 한다.
			Jamsucraft.screenOpened(screen);
		});
		// 채팅 검색: 창 크기가 바뀌어 채팅 화면을 다시 만들 때 검색칸의 초점을 이어 준다.
		ScreenEvents.BEFORE_INIT.register((minecraft, screen, width, height) -> {
			if (screen instanceof net.minecraft.client.gui.screens.ChatScreen) {
				Modules.CHAT_SEARCH.beforeInit(screen);
			}
		});
		ClientLifecycleEvents.CLIENT_STARTED.register(minecraft -> {
			Jamsucraft.start();
			ChunkMemory.start();
		});
		ClientLifecycleEvents.CLIENT_STOPPING.register(minecraft -> {
			ConfigManager.save();
			// 길면 5초 걸린다 (3초, 2초). 그동안은 게임이 켜져 있는 것이므로 표지를 지우기 전에 한다.
			Jamsucraft.stop();
			ChunkMemory.stop();
			// 런처는 표지가 없어지면 게임이 꺼졌다고 보고 설정 파일을 바꿀 수 있다. 그 순간에는 설정 저장이 끝나 있어야 하므로 저장 다음에 지운다.
			RunningMarker.stop();
		});
		// 게임이 켜져 있다는 것을 Cafeteria 런처가 알 수 있게 표지 파일을 두고 계속 갱신한다.
		RunningMarker.start(FabricLoader.getInstance().getConfigDir());
		LOGGER.info("Cafeteria Client 로드 완료 (모듈 {}개)", Modules.ALL.size());
	}

	private static void tick(Minecraft minecraft) {
		KeyState.tick();

		while (KeyState.consumeClick(menuKey)) {
			if (Game.screen() == null) {
				Game.setScreen(new HudEditScreen(null));
			}
		}

		// 처음 쓰는 사람에게 메뉴 키를 한 번 알린다. 월드를 불러오는 화면이나 리소스를 읽는 화면이 가리지 않을 때까지 기다린다.
		if (!ConfigManager.hinted() && minecraft.player != null && Game.screen() == null && !Game.hasOverlay()) {
			if (!menuKey.isUnbound()) {
				Game.overlayMessage(Component.translatable("cafeteria.message.menu_hint", menuKey.getTranslatedKeyMessage()));
			}

			ConfigManager.markHinted();
		}

		// 전체 스위치가 꺼져 있으면 여기서 모듈 키의 누름을 모두 버린다. 아래는 켜져 있을 때만 할 일이 남는다.
		MasterSwitch.tick();

		while (KeyState.consumeClick(macroKey)) {
			if (Game.screen() == null && Modules.MACRO.isEnabled()) {
				Game.setScreen(new io.github.lhj080902.cafeteria.gui.MacroScreen(null));
			}
		}

		while (KeyState.consumeClick(fullbrightKey)) {
			Modules.FULLBRIGHT.toggle();
			ConfigManager.save();
			// 켜졌는지 꺼졌는지 핫바 위에 잠깐 알려 준다.
			Game.overlayMessage(Component.translatable(Modules.FULLBRIGHT.isEnabled() ? "cafeteria.message.fullbright_on" : "cafeteria.message.fullbright_off"));
		}

		while (KeyState.consumeClick(hitboxKey)) {
			Modules.HITBOX.toggle();
			ConfigManager.save();
			Game.overlayMessage(Component.translatable(Modules.HITBOX.isEnabled() ? "cafeteria.message.hitbox_on" : "cafeteria.message.hitbox_off"));
		}

		// 채팅 검색 키: 채팅은 키를 누른 다음 틱에 열리므로, 키와 함께 오는 글자(y)는 화면이 없을 때 와서 검색칸에 들어가지 않는다.
		while (KeyState.consumeClick(chatSearchKey)) {
			if (Game.screen() == null && minecraft.player != null && Modules.CHAT_SEARCH.isEnabled()) {
				Modules.CHAT_SEARCH.openChat(minecraft);
			}
		}

		for (Module module : Modules.ALL) {
			module.tick(minecraft);
		}

		CombatTracker.tick(minecraft);
		FastPack.afterStartup();
		FastPack.flushNotices(minecraft);
		// 이 틱이 접속 끊김을 처리했다면 그것은 이미 끝났다 (틱의 끝). 미뤄 둔 리소스 다시 읽기는 여기서 시작해야 그 처리에 버려지지 않는다.
		FastPack.reloadIfDeferred();
		Jamsucraft.tick();
	}
}
