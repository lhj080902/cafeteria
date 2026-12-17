package io.github.lhj080902.cafeteria.module;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;

/**
 * 게임 중 서버 목록. Esc 메뉴에 "서버 목록" 버튼을 두고, 그 목록에서 서버를 고르면
 * 지금 서버(또는 싱글플레이 월드)에서 나와 고른 서버로 바로 접속한다.
 * 버튼은 gui/PauseButtons 가 붙이고, 바꿔 접속하기는 JoinMultiplayerScreenMixin 이 부른다.
 */
public class ServerListModule extends Module {
	private static final Component SAVING_LEVEL = Component.translatable("menu.savingLevel");

	public ServerListModule() {
		super("server_list", true);
	}

	/**
	 * 게임 중에 서버 목록에서 서버를 골랐다: 지금 세계에서 나와(싱글플레이면 저장하고) 고른 서버로 접속한다.
	 * 접속에 실패하거나 취소하면 서버 목록(뒤로 가면 타이틀 화면)으로 돌아간다. 게임 밖이면 false 를 돌려주고 바닐라가 접속한다.
	 */
	public boolean switchTo(Minecraft minecraft, ServerData server) {
		if (!isEnabled() || minecraft.level == null) {
			return false;
		}

		boolean local = minecraft.isLocalServer();
		minecraft.level.disconnect();

		if (local) {
			minecraft.disconnect(new GenericMessageScreen(SAVING_LEVEL));
		} else {
			minecraft.disconnect();
		}

		ConnectScreen.startConnecting(new JoinMultiplayerScreen(new TitleScreen()), minecraft, ServerAddress.parseString(server.ip), server, false, null);
		return true;
	}
}
