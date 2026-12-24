package io.github.lhj080902.cafeteria.compat;

import io.github.lhj080902.cafeteria.mixin.CommandSuggestionsAccessor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.function.Function;

/** 바닐라 위젯 (1.20.1). 판마다 이름이 다른 위젯의 상태와 명령어 자동완성을 공통 코드가 한 이름으로 다룬다. */
public final class Widgets {
	private Widgets() {
	}

	/** 보이는지. 보이지 않는 위젯은 그려지지도 눌리지도 않는다. */
	public static boolean visible(AbstractWidget widget) {
		return widget.visible;
	}

	public static void setVisible(AbstractWidget widget, boolean visible) {
		widget.visible = visible;
	}

	/** 커서가 올라가 있거나 초점이 있어서 밝게 그릴 때인지. */
	public static boolean highlighted(AbstractWidget widget) {
		return widget.isHoveredOrFocused();
	}

	/** 오른쪽 끝 (x + 폭). 1.20.1 의 위젯에는 getRight 가 없다. */
	public static int right(AbstractWidget widget) {
		return widget.getX() + widget.getWidth();
	}

	/** 아래 끝 (y + 높이). 1.20.1 의 위젯에는 getBottom 이 없다. */
	public static int bottom(AbstractWidget widget) {
		return widget.getY() + widget.getHeight();
	}

	/** 위젯을 그린다 (바닐라 화면이 위젯 목록을 그릴 때와 같다). 화면이 위젯을 직접 차례를 정해 그릴 때 쓴다. */
	public static void draw(AbstractWidget widget, Canvas canvas, int mouseX, int mouseY, float partial) {
		widget.render(canvas.raw(), mouseX, mouseY, partial);
	}

	/** 글자칸의 커서를 글 끝으로 옮긴다. 1.20.1 의 moveCursorToEnd 는 글이 바뀐 것처럼 응답 함수(setResponder)를 불러서, 커서 자리만 바꾼다. */
	public static void moveCursorToEnd(EditBox box) {
		box.setCursorPosition(box.getValue().length());
	}

	/** 글자칸의 커서가 깜빡이게 화면이 틱마다 부른다. 이 판만 필요하다. */
	public static void tick(EditBox box) {
		box.tick();
	}

	/** 고를 값의 이름(names), 고를 수 있는 값, 처음 값으로 선택지 버튼(CycleButton)의 만들개를 시작한다. */
	public static <T> CycleButton.Builder<T> cycleBuilder(Function<T, Component> names, List<T> values, T initial) {
		return CycleButton.<T>builder(names).withValues(values).withInitialValue(initial);
	}

	/** 명령어 자동완성(목록과 명령어 사용법)을 그린다. */
	public static void drawSuggestions(CommandSuggestions suggestions, Canvas canvas, int mouseX, int mouseY) {
		suggestions.render(canvas.raw(), mouseX, mouseY);
	}

	/** 자동완성이 이 키를 썼으면 참 (Tab 으로 고르기, 위아래로 옮기기, Esc 로 닫기). */
	public static boolean suggestionsKeyPressed(CommandSuggestions suggestions, KeyPress key) {
		return suggestions.keyPressed(key.keyCode, key.scanCode, key.modifiers);
	}

	/** 자동완성 목록을 눌렀으면 참. */
	public static boolean suggestionsClicked(CommandSuggestions suggestions, Click click) {
		return suggestions.mouseClicked(click.x(), click.y(), click.button());
	}

	/** 자동완성 목록이 떠 있는지. 1.20.1 의 CommandSuggestions 에는 isVisible 이 없어서 목록 필드를 읽는다. */
	public static boolean suggestionsShown(CommandSuggestions suggestions) {
		return ((CommandSuggestionsAccessor) suggestions).cafeteria$suggestions() != null;
	}
}
