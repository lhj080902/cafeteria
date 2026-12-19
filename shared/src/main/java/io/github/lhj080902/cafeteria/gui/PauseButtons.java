package io.github.lhj080902.cafeteria.gui;

import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.compat.Game;
import io.github.lhj080902.cafeteria.compat.Widgets;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

import java.util.List;

/**
 * Esc 메뉴에 붙이는 버튼들. CafeteriaClient 가 화면이 열린 뒤(ScreenEvents.AFTER_INIT) 부른다.
 * [Cafeteria] 는 배치 화면을 연다. 메뉴 키를 몰라도 들어갈 수 있게 전체 스위치를 꺼도 늘 있다. [게임으로 돌아가기] 오른쪽의 작은
 * 정사각형이다 (2.5.2 까지는 묶음 아래 한 줄이라서, 맨 아래의 [연결 끊기]·[저장하고 나가기] 를 누르려다 잘못 눌렀다).
 * [서버 목록] 은 게임 중 서버 목록 모듈(ServerListModule)이 켜져 있을 때만 있다.
 */
public final class PauseButtons {
	/** 바닐라 버튼 묶음의 폭, 두 칸짜리 줄의 한 칸 폭, 줄 사이. */
	private static final int WIDTH = 204;
	private static final int HALF = 98;
	private static final int HEIGHT = 20;
	private static final int GAP = 4;
	/** 묶음 아래에 자리가 없는 낮은 창에서 놓는 높이 (제목 "게임 메뉴" 위). */
	private static final int TOP = 6;
	/** 정사각형 [Cafeteria] 의 한 변. */
	private static final int SQUARE = 20;

	private PauseButtons() {
	}

	/**
	 * [Cafeteria] 는 [게임으로 돌아가기] 오른쪽에 정사각형으로 놓는다 (글자는 "C", 마우스를 올리면 "Cafeteria").
	 * [서버 목록] 은 버튼 묶음 바로 아래 줄의 왼쪽 칸이고, Mod Menu 의 "모드" 버튼이 있으면 그것을 반으로 줄인 오른쪽으로 간다.
	 */
	public static void add(PauseScreen screen, List<AbstractWidget> buttons) {
		if (!Game.showsPauseMenu(screen)) {
			return;
		}

		int left = screen.width / 2 - WIDTH / 2;
		int[] square = squareSpot(buttons, left, screen.width);
		Button cafeteria = Button.builder(Component.translatable("cafeteria.pause.button.short").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
				button -> Game.setScreen(new HudEditScreen(screen)))
			.bounds(square[0], square[1], SQUARE, SQUARE).tooltip(Tooltip.create(Component.translatable("cafeteria.pause.button"))).build();

		if (Modules.SERVER_LIST.isEnabled()) {
			Button servers = Button.builder(Component.translatable("cafeteria.server_list.button"), button -> Game.setScreen(new JoinMultiplayerScreen(screen)))
				.bounds(left, rowBelow(buttons, left, screen.height), HALF, HEIGHT).build();
			AbstractWidget mods = modsButton(buttons);

			if (mods != null) {
				int half = (mods.getWidth() - GAP) / 2;
				mods.setWidth(half);
				servers.setPosition(mods.getX() + half + GAP, mods.getY());
				servers.setWidth(half);
			}

			buttons.add(servers);
		}

		buttons.add(cafeteria);
	}

	/**
	 * 정사각형 [Cafeteria] 의 자리: [게임으로 돌아가기] 의 오른쪽. 그 자리에 다른 모드의 버튼이 있으면 한 칸 더 오른쪽, 그래도 막혔거나 화면 밖이면
	 * 왼쪽이다. [게임으로 돌아가기] 가 없으면(다른 모드가 바꿈) 묶음 맨 윗줄의 오른쪽.
	 */
	private static int[] squareSpot(List<AbstractWidget> buttons, int left, int screenWidth) {
		AbstractWidget back = null;

		for (AbstractWidget button : buttons) {
			if (Widgets.visible(button) && button.getMessage().getContents() instanceof TranslatableContents contents && contents.getKey().equals("menu.returnToGame")) {
				back = button;
				break;
			}
		}

		int x = back != null ? back.getX() : left;
		int right = back != null ? back.getX() + back.getWidth() : left + WIDTH;
		int y = back != null ? back.getY() : topRow(buttons, left);
		int[][] spots = {{right + GAP, y}, {right + GAP + SQUARE + GAP, y}, {x - GAP - SQUARE, y}};

		for (int[] spot : spots) {
			if (spot[0] >= 0 && spot[0] + SQUARE <= screenWidth && free(buttons, spot[0], spot[1])) {
				return spot;
			}
		}

		return spots[0];
	}

	/** 화면 가운데에 있는 버튼 묶음의 맨 윗줄 높이. 묶음에 버튼이 없으면 TOP. */
	private static int topRow(List<AbstractWidget> buttons, int left) {
		int top = Integer.MAX_VALUE;

		for (AbstractWidget button : buttons) {
			if (Widgets.visible(button) && button.getX() < left + WIDTH && button.getX() + button.getWidth() > left) {
				top = Math.min(top, button.getY());
			}
		}

		return top == Integer.MAX_VALUE ? TOP : top;
	}

	/** 이 자리의 정사각형이 보이는 다른 버튼과 겹치지 않는지. */
	private static boolean free(List<AbstractWidget> buttons, int x, int y) {
		for (AbstractWidget button : buttons) {
			if (Widgets.visible(button) && button.getX() < x + SQUARE && button.getX() + button.getWidth() > x
				&& button.getY() < y + SQUARE && button.getY() + button.getHeight() > y) {
				return false;
			}
		}

		return true;
	}

	/** 화면 가운데에 있는 버튼 묶음의 바로 아래 줄. 다른 모드가 묶음에 이어 붙인 버튼도 묶음으로 본다. */
	private static int rowBelow(List<AbstractWidget> buttons, int left, int screenHeight) {
		int bottom = 0;

		for (AbstractWidget button : buttons) {
			if (Widgets.visible(button) && button.getX() < left + WIDTH && button.getX() + button.getWidth() > left) {
				bottom = Math.max(bottom, button.getY() + button.getHeight());
			}
		}

		return bottom + GAP + HEIGHT <= screenHeight ? bottom + GAP : TOP;
	}

	/** Mod Menu 가 Esc 메뉴에 넣는 "모드" 버튼 (글자가 modmenu.title 로 시작한다. 뒤에 모드 수가 붙을 수 있다). 없거나 그림만 있는 작은 모양이면 null. */
	private static AbstractWidget modsButton(List<AbstractWidget> buttons) {
		for (AbstractWidget button : buttons) {
			if (button.getWidth() >= 40 && button.getMessage().getContents() instanceof TranslatableContents contents && contents.getKey().equals("modmenu.title")) {
				return button;
			}
		}

		return null;
	}
}
