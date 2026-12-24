package io.github.lhj080902.cafeteria.gui;

import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.compat.Game;
import io.github.lhj080902.cafeteria.compat.Widgets;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

import java.util.List;
import java.util.function.Supplier;

/**
 * Esc 메뉴에 붙이는 버튼들. CafeteriaClient 가 화면이 열린 뒤(ScreenEvents.AFTER_INIT) 부른다. 작은 정사각형 둘이고, [Cafeteria] 는
 * [게임으로 돌아가기] 오른쪽, [서버 목록] 은 그 바로 아래다: 글자는 C 와 S 이고 마우스를 올리면 이름이 나온다. 바닐라 버튼 묶음 아래에 두면 맨 아래의 [연결 끊기]·[저장하고 나가기] 를 누르려다
 * 잘못 눌렀다 ([Cafeteria] 는 2.5.2 까지, [서버 목록] 은 2.6.1 까지).
 * [Cafeteria] 는 배치 화면을 연다. 메뉴 키를 몰라도 들어갈 수 있게 전체 스위치를 꺼도 늘 있다.
 * [서버 목록] 은 게임 중 서버 목록 모듈(ServerListModule)이 켜져 있을 때만 있다.
 */
public final class PauseButtons {
	/** 바닐라 버튼 묶음의 폭과 버튼 사이. */
	private static final int WIDTH = 204;
	private static final int GAP = 4;
	/** 묶음에 버튼이 없을 때 놓는 높이. */
	private static final int TOP = 6;
	/** 정사각형 버튼의 한 변. */
	private static final int SQUARE = 20;

	private PauseButtons() {
	}

	public static void add(PauseScreen screen, List<AbstractWidget> buttons) {
		if (!Game.showsPauseMenu(screen)) {
			return;
		}

		int[] spot = squareSpot(buttons, screen);
		addSquare(buttons, spot, "cafeteria.pause.button", ChatFormatting.GOLD, () -> new HudEditScreen(screen));

		if (Modules.SERVER_LIST.isEnabled()) {
			int below = spot[1] + SQUARE + GAP;
			// [Cafeteria] 바로 아래가 막혔으면 [Cafeteria] 처럼 빈자리를 찾는다.
			boolean open = below + SQUARE <= screen.height && free(buttons, spot[0], below);
			addSquare(buttons, open ? new int[] {spot[0], below} : squareSpot(buttons, screen), "cafeteria.server_list.button", ChatFormatting.WHITE, () -> new JoinMultiplayerScreen(screen));
		}
	}

	/** 누르면 opened 를 여는 정사각형 버튼을 spot 에 붙인다. key 는 마우스를 올리면 나오는 이름이고, 버튼의 글자는 key.short 다. */
	private static void addSquare(List<AbstractWidget> buttons, int[] spot, String key, ChatFormatting color, Supplier<Screen> opened) {
		buttons.add(Button.builder(Component.translatable(key + ".short").withStyle(color, ChatFormatting.BOLD), button -> Game.setScreen(opened.get()))
			.bounds(spot[0], spot[1], SQUARE, SQUARE).tooltip(Tooltip.create(Component.translatable(key))).build());
	}

	/**
	 * 정사각형의 자리: [게임으로 돌아가기] 의 오른쪽. 그 자리에 다른 버튼이 있으면 한 칸 더 오른쪽, 그래도 막혔거나 화면 밖이면 왼쪽이고, 셋 다 막혔으면
	 * 한 줄 아래에서 같은 차례로 찾는다. [게임으로 돌아가기] 가 없으면(다른 모드가 바꿈) 묶음 맨 윗줄에서 시작한다.
	 */
	private static int[] squareSpot(List<AbstractWidget> buttons, PauseScreen screen) {
		AbstractWidget back = null;

		for (AbstractWidget button : buttons) {
			if (Widgets.visible(button) && button.getMessage().getContents() instanceof TranslatableContents contents && contents.getKey().equals("menu.returnToGame")) {
				back = button;
				break;
			}
		}

		int left = back != null ? back.getX() : screen.width / 2 - WIDTH / 2;
		int right = left + (back != null ? back.getWidth() : WIDTH);
		int top = back != null ? back.getY() : topRow(buttons, left);
		int[] spots = {right + GAP, right + GAP + SQUARE + GAP, left - GAP - SQUARE};

		for (int y = top; y + SQUARE <= screen.height; y += SQUARE + GAP) {
			for (int x : spots) {
				if (x >= 0 && x + SQUARE <= screen.width && free(buttons, x, y)) {
					return new int[] {x, y};
				}
			}
		}

		return new int[] {spots[0], top};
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
}
