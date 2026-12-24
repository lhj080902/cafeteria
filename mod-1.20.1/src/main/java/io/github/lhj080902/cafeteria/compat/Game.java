package io.github.lhj080902.cafeteria.compat;

import com.mojang.authlib.GameProfile;
import io.github.lhj080902.cafeteria.mixin.PauseScreenAccessor;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.GenericDirtMessageScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import java.net.URI;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executor;

/** 게임의 상태, 화면, 채팅 (1.20.1). 판마다 이름이나 자리가 다른 바닐라 호출을 공통 코드가 한 이름으로 부른다. */
public final class Game {
	private static final Component SAVING_LEVEL = Component.translatable("menu.savingLevel");

	private Game() {
	}

	public static Screen screen() {
		return Minecraft.getInstance().screen;
	}

	public static void setScreen(Screen screen) {
		Minecraft.getInstance().setScreen(screen);
	}

	/** Esc 메뉴가 버튼 묶음을 보여 주는지 (F3+Esc 로 연 멈춤 화면은 버튼이 없다). 1.20.1 의 PauseScreen 에는 showsPauseMenu 가 없어서 그 필드를 읽는다. */
	public static boolean showsPauseMenu(PauseScreen screen) {
		return ((PauseScreenAccessor) screen).cafeteria$showPauseMenu();
	}

	/** 화면에 붙은 위젯 목록 (Fabric API 의 Screens). 이 목록에 더하면 화면에 붙는다. */
	public static List<AbstractWidget> buttons(Screen screen) {
		return Screens.getButtons(screen);
	}

	/** 리소스를 읽는 화면(Overlay)이 덮고 있는지. */
	public static boolean hasOverlay() {
		return Minecraft.getInstance().getOverlay() != null;
	}

	public static ChatComponent chat() {
		return Minecraft.getInstance().gui.getChat();
	}

	/** 나만 보는 채팅 줄을 더한다. */
	public static void chatMessage(Component message) {
		Minecraft.getInstance().gui.getChat().addMessage(message);
	}

	/** 핫바 위에 한 줄을 띄운다. */
	public static void overlayMessage(Component message) {
		Minecraft.getInstance().gui.setOverlayMessage(message, false);
	}

	/** HUD 를 숨겼는지 (F1). */
	public static boolean hudHidden() {
		return Minecraft.getInstance().options.hideGui;
	}

	/** 디버그 화면이 떠 있는지 (F3). 1.20.1 은 설정 값으로 켜고 끈다. */
	public static boolean debugShown() {
		return Minecraft.getInstance().options.renderDebug;
	}

	public static boolean shiftDown() {
		return Screen.hasShiftDown();
	}

	/** Ctrl 이 눌려 있는지. 바닐라 편집 단축키와 같은 키로 본다: macOS 에서는 Cmd. */
	public static boolean controlDown() {
		return Screen.hasControlDown();
	}

	public static boolean altDown() {
		return Screen.hasAltDown();
	}

	/** 핫바에서 고른 칸 (0~8). */
	public static int selectedSlot() {
		return Minecraft.getInstance().player.getInventory().selected;
	}

	/** 핫바와 인벤토리 36칸. */
	public static List<ItemStack> mainSlots() {
		return Minecraft.getInstance().player.getInventory().items;
	}

	/** 플레이어 인벤토리 메뉴의 칸(slot)과 핫바 칸(hotbar)의 아이템을 바꾼다 (숫자 키로 바꾸는 것과 같다). */
	public static void swapSlots(int slot, int hotbar) {
		Minecraft minecraft = Minecraft.getInstance();
		minecraft.gameMode.handleInventoryMouseClick(minecraft.player.inventoryMenu.containerId, slot, hotbar, ClickType.SWAP, minecraft.player);
	}

	/** 게임 창이 최소화돼 있는지. 1.20.1 의 Window 에는 isIconified 가 없어서 GLFW 에 창 상태를 직접 묻는다. */
	public static boolean minimized() {
		return GLFW.glfwGetWindowAttrib(Minecraft.getInstance().getWindow().getWindow(), GLFW.GLFW_ICONIFIED) == GLFW.GLFW_TRUE;
	}

	/**
	 * 지금 세계에서 나온다. 싱글플레이면 저장하는 화면을 띄우고 저장한다.
	 * 바닐라 1.20.1 의 Esc 메뉴 "연결 끊기"와 같은 순서로 나온다 (1.20.1 에는 Minecraft.disconnect 대신 clearLevel 이 있다).
	 */
	public static void disconnect() {
		Minecraft minecraft = Minecraft.getInstance();
		boolean local = minecraft.isLocalServer();
		minecraft.level.disconnect();

		if (local) {
			minecraft.clearLevel(new GenericDirtMessageScreen(SAVING_LEVEL));
		} else {
			minecraft.clearLevel();
		}
	}

	/** 서버에 접속한다. 접속에 실패하거나 취소하면 서버 목록(뒤로 가면 타이틀 화면)으로 돌아간다. */
	public static void connect(ServerData server) {
		ConnectScreen.startConnecting(new JoinMultiplayerScreen(new TitleScreen()), Minecraft.getInstance(), ServerAddress.parseString(server.ip), server, false);
	}

	/** 오른쪽 위 알림. 앞의 알림을 덮지 않고 차례로 띄운다. */
	public static void toast(Component title, Component text) {
		Minecraft minecraft = Minecraft.getInstance();
		minecraft.getToasts().addToast(SystemToast.multiline(minecraft, SystemToast.SystemToastIds.PERIODIC_NOTIFICATION, title, text));
	}

	/** 서버와의 연결이 끊긴 까닭. 아직 적히지 않았거나 까닭 없이 끊겼으면 null. */
	public static Component leaveReason(Connection connection) {
		return connection.getDisconnectedReason();
	}

	/** 웹 브라우저로 연다. */
	public static void openWeb(String url) {
		Util.getPlatform().openUri(URI.create(url));
	}

	/** 게임 창의 GLFW 창 핸들. */
	public static long window() {
		return Minecraft.getInstance().getWindow().getWindow();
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
		return Minecraft.ON_OSX;
	}

	/** 비어 있는 UUID (Util.NIL_UUID). */
	public static UUID nilUuid() {
		return Util.NIL_UUID;
	}

	/** 계정의 UUID. */
	public static UUID profileId(GameProfile profile) {
		return profile.getId();
	}
}
