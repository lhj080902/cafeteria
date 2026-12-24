package io.github.lhj080902.cafeteria.compat;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.Blaze3D;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.input.InputQuirks;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.Connection;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;

import java.net.URI;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executor;

/** 게임의 상태, 화면, 채팅 (26.3, 26.4). 판마다 이름이나 자리가 다른 바닐라 호출을 공통 코드가 한 이름으로 부른다. */
public final class Game {
	/** 알림 하나가 떠 있는 시간 (ms). */
	private static final SystemToast.SystemToastId TOAST = new SystemToast.SystemToastId(6000);

	private Game() {
	}

	public static Screen screen() {
		return Minecraft.getInstance().gui.screen();
	}

	public static void setScreen(Screen screen) {
		Minecraft.getInstance().gui.setScreen(screen);
	}

	/** Esc 메뉴가 버튼 묶음을 보여 주는지 (F3+Esc 로 연 멈춤 화면은 버튼이 없다). */
	public static boolean showsPauseMenu(PauseScreen screen) {
		return screen.showsPauseMenu();
	}

	/** 화면에 붙은 위젯 목록 (Fabric API 의 Screens). 이 목록에 더하면 화면에 붙는다. */
	public static List<AbstractWidget> buttons(Screen screen) {
		return Screens.getWidgets(screen);
	}

	/** 리소스를 읽는 화면(Overlay)이 덮고 있는지. */
	public static boolean hasOverlay() {
		return Minecraft.getInstance().gui.overlay() != null;
	}

	public static ChatComponent chat() {
		return Minecraft.getInstance().gui.hud.getChat();
	}

	/** 나만 보는 채팅 줄을 더한다. */
	public static void chatMessage(Component message) {
		Minecraft.getInstance().gui.hud.getChat().addClientSystemMessage(message);
	}

	/** 핫바 위에 한 줄을 띄운다. */
	public static void overlayMessage(Component message) {
		Minecraft.getInstance().gui.hud.setOverlayMessage(message, false);
	}

	/** HUD 를 숨겼는지 (F1). */
	public static boolean hudHidden() {
		return Minecraft.getInstance().gui.hud.isHidden();
	}

	/** 디버그 화면이 떠 있는지 (F3). */
	public static boolean debugShown() {
		return Minecraft.getInstance().getDebugOverlay().showDebugScreen();
	}

	public static boolean shiftDown() {
		return Minecraft.getInstance().hasShiftDown();
	}

	/**
	 * Ctrl 이 눌려 있는지. 바닐라 편집 단축키와 같은 키로 본다: macOS 에서는 Cmd (1.x 의 Screen.hasControlDown 과 같다).
	 * 26.x 의 Minecraft.hasControlDown 은 macOS 에서도 Ctrl 만 본다.
	 */
	public static boolean controlDown() {
		return InputQuirks.REPLACE_CTRL_KEY_WITH_CMD_KEY
			? InputConstants.isKeyDown(InputConstants.KEY_LGUI) || InputConstants.isKeyDown(InputConstants.KEY_RGUI)
			: Minecraft.getInstance().hasControlDown();
	}

	public static boolean altDown() {
		return Minecraft.getInstance().hasAltDown();
	}

	/** 핫바에서 고른 칸 (0~8). */
	public static int selectedSlot() {
		return Minecraft.getInstance().player.getInventory().getSelectedSlot();
	}

	/** 핫바와 인벤토리 36칸. */
	public static List<ItemStack> mainSlots() {
		return Minecraft.getInstance().player.getInventory().getNonEquipmentItems();
	}

	/** 플레이어 인벤토리 메뉴의 칸(slot)과 핫바 칸(hotbar)의 아이템을 바꾼다 (숫자 키로 바꾸는 것과 같다). */
	public static void swapSlots(int slot, int hotbar) {
		Minecraft minecraft = Minecraft.getInstance();
		minecraft.gameMode.handleContainerInput(minecraft.player.inventoryMenu.containerId, slot, hotbar, ContainerInput.SWAP, minecraft.player);
	}

	/** 게임 창이 최소화돼 있는지. */
	public static boolean minimized() {
		return Minecraft.getInstance().getWindow().isIconified();
	}

	/** 지금 세계에서 나온다. 싱글플레이면 저장하는 화면을 띄우고 저장한다 (바닐라 Esc 메뉴의 "연결 끊기"와 같은 순서). */
	public static void disconnect() {
		Minecraft minecraft = Minecraft.getInstance();
		boolean local = minecraft.isLocalServer();
		minecraft.level.disconnect(ClientLevel.DEFAULT_QUIT_MESSAGE);

		if (local) {
			minecraft.disconnectWithSavingScreen();
		} else {
			minecraft.disconnectWithProgressScreen();
		}
	}

	/** 서버에 접속한다. 접속에 실패하거나 취소하면 서버 목록(뒤로 가면 타이틀 화면)으로 돌아간다. */
	public static void connect(ServerData server) {
		ConnectScreen.startConnecting(new JoinMultiplayerScreen(new TitleScreen()), Minecraft.getInstance(), ServerAddress.parseString(server.ip), server, false, null);
	}

	/** 오른쪽 위 알림. 앞의 알림을 덮지 않고 차례로 띄운다. */
	public static void toast(Component title, Component text) {
		SystemToast.add(Minecraft.getInstance().gui.toastManager(), TOAST, title, text);
	}

	/** 서버와의 연결이 끊긴 까닭. 아직 적히지 않았거나 까닭 없이 끊겼으면 null. */
	public static Component leaveReason(Connection connection) {
		DisconnectionDetails details = connection.getDisconnectionDetails();
		return details == null ? null : details.reason();
	}

	/** 웹 브라우저로 연다. */
	public static void openWeb(String url) {
		Blaze3D.openUri(URI.create(url));
	}

	/** 게임 창의 창 핸들 (Window.handle). */
	public static long window() {
		return Minecraft.getInstance().getWindow().handle();
	}

	/** 게임의 밀리초 시계 (Util.getMillis). */
	public static long millis() {
		return Util.getMillis();
	}

	/** 파일 읽기·쓰기를 맡기는 스레드 (Util.ioPool). */
	public static Executor ioPool() {
		return Util.ioPool();
	}

	public static boolean onMac() {
		return Util.getPlatform() == Util.OS.OSX;
	}

	/** 비어 있는 UUID (Util.NIL_UUID). */
	public static UUID nilUuid() {
		return Util.NIL_UUID;
	}

	/** 계정의 UUID. */
	public static UUID profileId(GameProfile profile) {
		return profile.id();
	}
}
