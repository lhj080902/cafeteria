package io.github.lhj080902.cafeteria.test;

import io.github.lhj080902.cafeteria.CafeteriaClient;
import net.minecraft.client.gui.components.AbstractButton;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import io.github.lhj080902.cafeteria.compat.Game;
import io.github.lhj080902.cafeteria.compat.Keys;
import net.minecraft.client.gui.components.events.GuiEventListener;

import static io.github.lhj080902.cafeteria.test.PairHelpers.*;
import static io.github.lhj080902.cafeteria.test.ScreenTests.*;
import static io.github.lhj080902.cafeteria.test.TreeHelpers.*;

/**
 * 게임 테스트가 화면에 넣는 입력 (마우스 누르기·떼기·끌기·휠, 버튼 누르기, Ctrl 과 함께 누르는 키).
 * 판마다 다른 부분(1.x 는 좌표와 버튼 번호, 26.x 는 MouseButtonEvent·KeyEvent, 26.4 는 마지막 입력을 마우스로 바꾸기)은
 * 짝 폴더(shared-1x, shared-26)의 PairHelpers 가, 짝 안에서도 다른 것은 판마다 있는 TreeHelpers 가 맡는다.
 * 버튼 번호는 compat 의 Keys.MOUSE_* 로 준다. 서버 명령어에 넣는 아이템 글자(item)도 판마다 문법이 달라서 여기서 만든다.
 */
final class Inputs {
	private Inputs() {
	}

	/** 열린 화면의 (x, y) 에서 마우스 왼쪽을 누른 채 (dx, dy) 만큼 두 번에 나눠 끌고 뗀다. */
	static void dragAt(ClientGameTestContext context, double x, double y, double dx, double dy) {
		context.runOnClient(minecraft -> {
			Inputs.mouseClicked(Game.screen(), x, y, Keys.MOUSE_LEFT);
			Inputs.mouseDragged(Game.screen(), x + dx / 2.0, y + dy / 2.0, Keys.MOUSE_LEFT, dx / 2.0, dy / 2.0);
			Inputs.mouseDragged(Game.screen(), x + dx, y + dy, Keys.MOUSE_LEFT, dx / 2.0, dy / 2.0);
			Inputs.mouseReleased(Game.screen(), x + dx, y + dy, Keys.MOUSE_LEFT);
		});
	}

	/** 열린 화면의 (x, y) 를 마우스 왼쪽으로 눌렀다 뗀다. 무엇이 눌릴지는 화면이 정한다 (clickScreenButton 과 달리 버튼을 직접 누르지 않는다). */
	static void clickAt(ClientGameTestContext context, double x, double y) {
		context.runOnClient(minecraft -> {
			var screen = Game.screen();
			Inputs.mouseClicked(screen, x, y, Keys.MOUSE_LEFT);
			Inputs.mouseReleased(screen, x, y, Keys.MOUSE_LEFT);
		});
	}

	/** 메뉴 키를 누르고 있을 때 되풀이해서 오는 입력 하나. */
	static void repeatMenuKey(ClientGameTestContext context) {
		repeatKey(context, Keys.bound(CafeteriaClient.menuKey).getValue());
	}

	/** 화면의 첫 글자칸을 마우스로 누른다. */
	static void clickEditBox(ClientGameTestContext context) {
		int[] point = context.computeOnClient(minecraft -> new int[] {firstEditBox(minecraft).getX() + 5, firstEditBox(minecraft).getY() + 8});
		clickAt(context, point[0], point[1]);
	}

	/** 키보드로 그 위젯에 초점을 두고 Enter 를 누르고 있는다 (되풀이 세 번). 그동안 화면이 바뀌면 되풀이는 바뀐 화면으로 간다. */
	static void holdEnterOn(ClientGameTestContext context, TestInput input, java.util.function.Function<Minecraft, net.minecraft.client.gui.components.events.GuiEventListener> target) {
		context.runOnClient(minecraft -> {
			minecraft.setLastInputType(net.minecraft.client.InputType.KEYBOARD_TAB);
			Game.screen().setFocused(target.apply(minecraft));
		});
		input.holdKey(Keys.ENTER);

		for (int i = 0; i < 3; i++) {
			repeatKey(context, Keys.ENTER);
		}

		input.releaseKey(Keys.ENTER);
	}

	/** 화면이나 위젯(target)의 (x, y) 를 마우스 버튼(Keys.MOUSE_*)으로 누른다. */
	static boolean mouseClicked(GuiEventListener target, double x, double y, int button) {
		return click(target, x, y, button);
	}

	/** 화면이나 위젯(target)의 (x, y) 에서 마우스 버튼을 뗀다. */
	static boolean mouseReleased(GuiEventListener target, double x, double y, int button) {
		return release(target, x, y, button);
	}

	/** 마우스 버튼을 누른 채 (x, y) 에서 (dragX, dragY) 만큼 끈다. */
	static boolean mouseDragged(GuiEventListener target, double x, double y, int button, double dragX, double dragY) {
		return drag(target, x, y, button, dragX, dragY);
	}

	/** (x, y) 에서 휠을 세로로 amount 만큼 굴린다. */
	static boolean mouseScrolled(GuiEventListener target, double x, double y, double amount) {
		return scroll(target, x, y, amount);
	}

	/**
	 * 화면에서 글이 그 번역 키인 버튼을 누른다 (마우스를 거치지 않는다). PanelScreen 본문의 위젯은 화면이 잘라서 직접 그리므로
	 * 바닐라의 그리기 목록에 없어서 clickScreenButton 이 찾지 못한다. 그래서 children() 에서 찾는다.
	 */
	static void pressScreenButton(ClientGameTestContext context, String translationKey) {
		String problem = context.computeOnClient(minecraft -> {
			String text = net.minecraft.network.chat.Component.translatable(translationKey).getString();

			for (GuiEventListener child : Game.screen().children()) {
				if (child instanceof AbstractButton button && button.getMessage().getString().equals(text)) {
					press(button);
					return null;
				}
			}

			return "화면 " + Game.screen().getClass().getSimpleName() + " 에서 버튼 \"" + text + "\" 을 찾지 못했습니다";
		});
		Checks.check(problem == null, problem);
	}

	/** 버튼을 누른 것처럼 버튼의 일을 시킨다 (마우스를 거치지 않는다). */
	static void press(AbstractButton button) {
		pressButton(button);
	}

	/** 지금 누르고 있는 Ctrl·Shift·Alt 와 함께 key 를 누른다 (1.x 는 TestInput.pressKey 가 그렇게 하고, 26.x 는 바닐라 KeyboardHandler 에 직접 넘긴다). */
	static void pressKeyWithModifiers(ClientGameTestContext context, TestInput input, int key) {
		pressHeld(context, input, key);
	}

	/** Ctrl 을 누른 채 key 를 누른다. */
	static void pressWithControl(ClientGameTestContext context, TestInput input, int key) {
		input.holdControl();
		pressKeyWithModifiers(context, input, key);
		input.releaseControl();
	}

	/**
	 * 서버 명령어(item replace, give 등)에 넣는, 내구도가 damage 만큼 닳은 아이템 id. damage 가 0 이면 id 그대로다.
	 * 1.20.1 은 NBT(id{Damage:n}), 1.20.5 부터는 데이터 구성요소(id[damage=n]) 문법이다 (damagedItem).
	 */
	static String item(String id, int damage) {
		return damage == 0 ? id : damagedItem(id, damage);
	}
}
