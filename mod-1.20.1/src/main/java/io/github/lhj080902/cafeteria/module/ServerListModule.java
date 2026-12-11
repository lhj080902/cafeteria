package io.github.lhj080902.cafeteria.module;

import io.github.lhj080902.cafeteria.mixin.PauseScreenAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.GenericDirtMessageScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

import java.util.List;

/**
 * 게임 중 서버 목록. Esc 메뉴의 "모드" 버튼(Mod Menu) 옆에 "서버 목록" 버튼을 두고, 그 목록에서 서버를 고르면
 * 지금 서버(또는 싱글플레이 월드)에서 나와 고른 서버로 바로 접속한다.
 * 버튼은 CafeteriaClient 가 화면이 열린 뒤(ScreenEvents.AFTER_INIT) 붙이고, 바꿔 접속하기는 JoinMultiplayerScreenMixin 이 부른다.
 */
public class ServerListModule extends Module {
	private static final Component SAVING_LEVEL = Component.translatable("menu.savingLevel");

	public ServerListModule() {
		super("server_list", true);
	}

	/** Esc 메뉴에 "서버 목록" 버튼을 붙인다. Mod Menu 의 "모드" 버튼을 반으로 줄여 그 오른쪽에 둔다. 그 버튼이 없으면(Mod Menu 를 안 쓰면) 왼쪽 위에 둔다. */
	public void addPauseButton(Minecraft minecraft, PauseScreen screen, List<AbstractWidget> buttons) {
		if (!isEnabled() || !((PauseScreenAccessor) screen).cafeteria$showPauseMenu()) {
			return;
		}

		Button list = Button.builder(Component.translatable("cafeteria.server_list.button"), button -> minecraft.setScreen(new JoinMultiplayerScreen(screen)))
			.bounds(6, 6, 100, 20).build();

		for (AbstractWidget widget : buttons) {
			if (isModsButton(widget) && widget.getWidth() >= 40) {
				int half = (widget.getWidth() - 4) / 2;
				widget.setWidth(half);
				list.setPosition(widget.getX() + half + 4, widget.getY());
				list.setWidth(widget.getWidth());
				break;
			}
		}

		buttons.add(list);
	}

	/** Mod Menu 가 Esc 메뉴에 넣는 "모드" 버튼 (글자가 modmenu.title 로 시작한다. 뒤에 모드 수가 붙을 수 있다). */
	private static boolean isModsButton(AbstractWidget widget) {
		return widget.getMessage().getContents() instanceof TranslatableContents contents && contents.getKey().equals("modmenu.title");
	}

	/**
	 * 게임 중에 서버 목록에서 서버를 골랐다: 지금 세계에서 나와(싱글플레이면 저장하고) 고른 서버로 접속한다.
	 * 접속에 실패하거나 취소하면 서버 목록(뒤로 가면 타이틀 화면)으로 돌아간다. 게임 밖이면 false 를 돌려주고 바닐라가 접속한다.
	 */
	public boolean switchTo(Minecraft minecraft, ServerData server) {
		if (!isEnabled() || minecraft.level == null) {
			return false;
		}

		// 바닐라 1.20.1 의 Esc 메뉴 "연결 끊기"와 같은 순서로 나온다 (1.20.1 에는 Minecraft.disconnect 대신 clearLevel 이 있다).
		boolean local = minecraft.isLocalServer();
		minecraft.level.disconnect();

		if (local) {
			minecraft.clearLevel(new GenericDirtMessageScreen(SAVING_LEVEL));
		} else {
			minecraft.clearLevel();
		}

		ConnectScreen.startConnecting(new JoinMultiplayerScreen(new TitleScreen()), minecraft, ServerAddress.parseString(server.ip), server, false);
		return true;
	}
}
