package io.github.lhj080902.cafeteria.gui;

import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.compat.Canvas;
import io.github.lhj080902.cafeteria.config.ConfigManager;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ComponentPath;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.navigation.FocusNavigationEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

/**
 * 채팅 검색칸. 채팅 화면에 붙는 작은 입력칸으로, 왼쪽 손잡이를 끌어 옮기고 오른쪽에 찾은 개수를 보여 준다 (ChatSearchModule 이 붙인다).
 * 글자를 치는 칸은 바닐라 EditBox 라서 한글 채팅 조합과 한/A 표시가 그대로 된다.
 */
public class ChatSearchBar extends EditBox {
	/** 검색칸의 높이. */
	public static final int HEIGHT = 12;
	/** 왼쪽 손잡이의 폭. */
	public static final int HANDLE_WIDTH = 9;
	/** 글자를 치는 칸의 폭. */
	private static final int FIELD_WIDTH = 120;
	/** 자리를 잡을 때 오른쪽 개수 글자 몫으로 잡아 두는 폭. 가장 긴 글자("1000+ results")도 화면 안에 들어오게. */
	private static final int COUNT_WIDTH = 76;
	/** 자리를 잡을 때 쓰는 검색칸 전체의 폭. 이만큼은 화면 안에 들어오게 둔다. */
	public static final int WIDTH = HANDLE_WIDTH + FIELD_WIDTH + COUNT_WIDTH;
	/** 손잡이 점의 평소 색. 끄는 중이거나 마우스를 올리면 흰색. */
	private static final int GRIP_COLOR = 0xFF909090;

	private final Minecraft minecraft;
	private final int screenWidth;
	private final int screenHeight;
	private int left;
	private int top;
	/** 손잡이를 끄는 중이면 누른 곳과 검색칸 왼쪽 위 사이의 거리, 아니면 null. */
	private double[] grab;

	public ChatSearchBar(Minecraft minecraft, int screenWidth, int screenHeight, String query, Consumer<String> responder) {
		super(minecraft.fontFilterFishy, 0, 0, FIELD_WIDTH - 2, HEIGHT - 2, Component.translatable("cafeteria.module.chat_search"));
		this.minecraft = minecraft;
		this.screenWidth = screenWidth;
		this.screenHeight = screenHeight;
		setBordered(false);
		setMaxLength(256);
		setHint(hint());
		setValue(query);
		setResponder(responder);
		place();
	}

	/** 비어 있을 때 보이는 안내 글: "채팅 검색 (키)". */
	private static Component hint() {
		return Component.translatable("cafeteria.chat_search.hint", CafeteriaClient.chatSearchKey.getTranslatedKeyMessage()).withStyle(ChatFormatting.GRAY);
	}

	/**
	 * 오른쪽 Shift 배치 화면의 예시: 비어 있는 검색칸 모습(배경, 손잡이 점, 안내 글). (0, 0) 이 검색칸의 왼쪽 위다.
	 * 안내 글은 채팅 화면의 입력칸과 같은 자리(손잡이 오른쪽 1, 위에서 2)에 그린다. 배경은 검색 중에 개수가 나오는 오른쪽 자리까지
	 * 칠해서, 배치 화면에서 잡히는 영역(자리를 잡을 때 쓰는 전체 폭 WIDTH)이 그대로 보이게 한다.
	 */
	public static void drawPreview(Canvas canvas, Minecraft minecraft) {
		canvas.fill(0, 0, WIDTH, HEIGHT, minecraft.options.getBackgroundColor(Integer.MIN_VALUE));
		drawGrip(canvas, 0, 0, GRIP_COLOR);
		canvas.text(minecraft.font, hint(), HANDLE_WIDTH + 1, 2, 0xFFFFFFFF);
	}

	/** 손잡이: 점 두 줄. */
	private static void drawGrip(Canvas canvas, int left, int top, int color) {
		for (int row = 0; row < 3; row++) {
			for (int column = 0; column < 2; column++) {
				int x = left + 2 + column * 3;
				int y = top + 3 + row * 3;
				canvas.fill(x, y, x + 2, y + 2, color);
			}
		}
	}

	/** 검색칸(손잡이 포함)의 왼쪽 끝. */
	public int left() {
		return left;
	}

	public int top() {
		return top;
	}

	/** 모듈에 저장된 자리로 옮긴다. */
	private void place() {
		int[] position = Modules.CHAT_SEARCH.position(minecraft, screenWidth, screenHeight);
		left = position[0];
		top = position[1];
		// 테두리 없는 입력칸은 글자를 칸의 위 끝에 그린다 (바닐라 채팅 입력칸과 같이). 2 내려서 검색칸 가운데에 오게 한다.
		setX(left + HANDLE_WIDTH + 1);
		setY(top + 2);
	}

	private int fieldRight() {
		return left + HANDLE_WIDTH + FIELD_WIDTH;
	}

	private int countWidth(Component count) {
		return count == null ? 0 : minecraft.font.width(count) + 4;
	}

	/** 손잡이, 글자 칸, 개수 글자 어디를 눌러도 검색칸이 받는다. */
	@Override
	public boolean isMouseOver(double mouseX, double mouseY) {
		return isActive() && mouseX >= left && mouseX < fieldRight() + countWidth(Modules.CHAT_SEARCH.countText()) && mouseY >= top && mouseY < top + HEIGHT;
	}

	/** 손잡이를 누르면 끌기를 시작하고, 그 밖을 누르면 누른 자리로 커서를 옮긴다 (글자 칸 오른쪽을 누르면 26.3 EditBox 가 글자 칸 끝으로 잡는다). */
	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		grab = event.x() < left + HANDLE_WIDTH ? new double[] {event.x() - left, event.y() - top} : null;

		if (grab == null) {
			super.onClick(event, doubleClick);
		}
	}

	/** 손잡이를 끄는 중이면 검색칸을 옮기고, 아니면 바닐라처럼 글자를 고른다. */
	@Override
	protected void onDrag(MouseButtonEvent event, double dx, double dy) {
		if (grab != null) {
			Modules.CHAT_SEARCH.setPosition(event.x() - grab[0], event.y() - grab[1], screenWidth, screenHeight);
			place();
		} else {
			super.onDrag(event, dx, dy);
		}
	}

	/** 손잡이를 놓으면 옮긴 자리를 저장한다. */
	@Override
	public void onRelease(MouseButtonEvent event) {
		if (grab != null) {
			grab = null;
			ConfigManager.save();
		}
	}

	/** 방향키·Tab 으로는 초점이 오지 않는다 (채팅 입력칸에서 ↑ 로 보낸 기록을 넘길 때 초점이 검색칸으로 넘어오지 않게). */
	@Override
	public ComponentPath nextFocusPath(FocusNavigationEvent event) {
		return null;
	}

	@Override
	public void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		if (!isVisible()) {
			return;
		}

		int background = minecraft.options.getBackgroundColor(Integer.MIN_VALUE);
		Component count = Modules.CHAT_SEARCH.countText();
		// 채팅 화면은 채팅 글자, 위젯(이 검색칸), 명령어 자동 완성 순서로 그리고, 겹치는 것은 나중에 그린 것이 위에 온다.
		// 그래서 채팅 글자보다 앞에, 명령어 자동 완성보다는 뒤에 보인다.
		graphics.fill(left, top, fieldRight(), top + HEIGHT, background);
		// 손잡이: 끄는 중이거나 마우스를 올리면 밝게.
		boolean hovered = mouseX >= left && mouseX < left + HANDLE_WIDTH && mouseY >= top && mouseY < top + HEIGHT;
		drawGrip(new Canvas(graphics), left, top, grab != null || hovered ? 0xFFFFFFFF : GRIP_COLOR);
		super.extractWidgetRenderState(graphics, mouseX, mouseY, partialTick);

		if (count != null) {
			graphics.fill(fieldRight(), top, fieldRight() + countWidth(count), top + HEIGHT, background);
			graphics.text(minecraft.font, count, fieldRight() + 2, top + 2, 0xFFAAAAAA);
		}
	}
}
