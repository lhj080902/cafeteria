package io.github.lhj080902.cafeteria.test;

import io.github.lhj080902.cafeteria.mixin.GuiGraphicsExtractorAccessor;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.components.AbstractButton;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.network.chat.Style;
import org.lwjgl.sdl.SDLKeyboard;
import org.lwjgl.sdl.SDLKeycode;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.Options;

import static io.github.lhj080902.cafeteria.test.Checks.*;

/**
 * 게임 테스트의 26.4 만의 부분: Inputs 가 부르는 입력 이벤트(MouseButtonEvent, KeyEvent. 마우스 입력은 마지막 입력을 마우스로 바꾼 뒤 보낸다),
 * 26.3 과 이름이 다른 바닐라 호출, 그리고 shared-26 의 테스트가 부르지만 26.3 과 다른 도우미(fog, hoveredStyleAt).
 * 공통 코드(shared, shared-26)는 이것을 import static 으로 이름만 불러 쓴다. 같은 이름은 판마다 한 클래스에만 있다.
 */
final class TreeHelpers {
	private TreeHelpers() {
	}

	/**
	 * 열린 화면을 마우스가 (x, y) 에 있는 것으로 한 번 그렸을 때, 바닐라가 마우스 아래에서 찾은 툴팁 글자 모양. 툴팁이 달린 글자가 없으면 null.
	 * 26.3 의 바닐라는 그리는 동안 마우스 아래 글자를 찾아 그리기 도구(GuiGraphicsExtractor)에 적어 두고 그 프레임 끝에 툴팁을 띄운다 (적어 둔 값은 모드의 접근자로 읽는다).
	 * 따로 만든 그리기 상태에 그리고 버리므로 화면에는 나오지 않는다.
	 */
	static Style hoveredStyleAt(Minecraft minecraft, double x, double y) {
		GuiGraphicsExtractor graphics = new GuiGraphicsExtractor(minecraft, new GuiRenderState(), (int) x, (int) y);
		minecraft.gui.screen().extractRenderState(graphics);
		return ((GuiGraphicsExtractorAccessor) graphics).cafeteria$hoveredTextStyle();
	}

	/**
	 * 지금 카메라가 있는 곳에서 바닐라가 쓰게 될 안개 값 (렌더 거리 12청크 = 192칸 기준).
	 * 26.3 에서는 게임 렌더러가 가진 FogRenderer 가 프레임마다 구한다 (그 칸을 형식으로 찾는다).
	 */
	static FogData fog(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> ((FogRenderer) fieldOfType(minecraft.gameRenderer, FogRenderer.class))
			.setupFog(minecraft.gameRenderer.mainCamera(), 12, minecraft.getDeltaTracker(), 0.0F, minecraft.level, false));
	}

	/** 화면에 직접 넘기는 마우스 이벤트. 버튼은 숫자가 아니라 InputConstants.MOUSE_BUTTON_* 로 준다 (26.3 은 SDL 번호: 왼쪽 1, 가운데 2, 오른쪽 3). */
	static MouseButtonEvent mouse(double x, double y, int button) {
		return mouse(x, y, button, 0);
	}

	/** 조합 키(SDL 값, heldModifiers)를 실은 마우스 이벤트. 클라이언트 스레드에서 부른다. */
	static MouseButtonEvent mouse(double x, double y, int button, int modifiers) {
		useMouse(Minecraft.getInstance());
		return new MouseButtonEvent(x, y, new MouseButtonInfo(button, modifiers));
	}

	/**
	 * 화면에 마우스 입력을 직접 넘기기 전에 바닐라의 MouseHandler 처럼 마지막 입력을 마우스로 적는다.
	 * 26.4 의 위젯은 마지막 입력이 키보드(방향키, Tab, Enter)면 마우스가 위에 있어도 클릭과 휠을 받지 않는다 (AbstractWidget.isMouseOver).
	 */
	static void useMouse(Minecraft minecraft) {
		minecraft.setLastInputType(net.minecraft.client.InputType.MOUSE);
	}

	/**
	 * 키 이벤트. 둘째 값은 SDL 이 같은 키에 함께 보내는 키 코드다 (바닐라의 Ctrl+A·지우기 같은 단축키는 이 값을 본다).
	 * TestInput 이 키를 누를 때와 같은 방법으로 구한다. 클라이언트 스레드에서 부른다.
	 */
	static KeyEvent key(int key, int modifiers) {
		return new KeyEvent(key, SDLKeyboard.SDL_GetKeyFromScancode(key, (short) 0, false), modifiers, false);
	}

	/**
	 * TestInput 으로 누르고 있는 조합 키(holdShift·holdControl·holdAlt)를 실제 SDL 입력처럼 이벤트에 싣는 값 (왼쪽 키를 누른 것으로).
	 * 26.3 의 TestInput 은 키·마우스 이벤트에 조합 키를 싣지 않는다 (늘 0). 바닐라와 모드는 이벤트의 조합 키를 보므로,
	 * 조합 키를 누른 채 누르는 검사는 이 값을 실어 보낸다. 클라이언트 스레드에서 부른다.
	 */
	static int heldModifiers(Minecraft minecraft) {
		return (minecraft.hasShiftDown() ? SDLKeycode.SDL_KMOD_LSHIFT : 0)
			| (minecraft.hasControlDown() ? SDLKeycode.SDL_KMOD_LCTRL : 0)
			| (minecraft.hasAltDown() ? SDLKeycode.SDL_KMOD_LALT : 0);
	}

	/** 실제 키보드처럼(바닐라 KeyboardHandler 를 거쳐) key 를 눌렀다 뗀다. 누르고 있는 조합 키를 싣는다. */
	static void pressKeyWithModifiers(ClientGameTestContext context, int key) {
		context.runOnClient(minecraft -> {
			KeyEvent event = key(key, heldModifiers(minecraft));
			minecraft.keyboardHandler.keyPress(minecraft.getWindow().handle(), InputConstants.PRESS, event);
			minecraft.keyboardHandler.keyPress(minecraft.getWindow().handle(), InputConstants.RELEASE, event);
		});
		context.waitTick();
	}

	/** Inputs.mouseClicked 를 이 판의 방법으로 넘긴다. */
	static boolean click(GuiEventListener target, double x, double y, int button) {
		return target.mouseClicked(mouse(x, y, button), false);
	}

	/** Inputs.mouseReleased 를 이 판의 방법으로 넘긴다. */
	static boolean release(GuiEventListener target, double x, double y, int button) {
		return target.mouseReleased(mouse(x, y, button));
	}

	/** Inputs.mouseDragged 를 이 판의 방법으로 넘긴다. */
	static boolean drag(GuiEventListener target, double x, double y, int button, double dragX, double dragY) {
		return target.mouseDragged(mouse(x, y, button), dragX, dragY);
	}

	/** Inputs.mouseScrolled 를 이 판의 방법으로 넘긴다. */
	static boolean scroll(GuiEventListener target, double x, double y, double amount) {
		return target.mouseScrolled(x, y, 0, amount);
	}

	/** Inputs.press 를 이 판의 방법으로 넘긴다. */
	static void pressButton(AbstractButton button) {
		button.onPress(mouse(0, 0, InputConstants.MOUSE_BUTTON_LEFT));
	}

	/** Inputs.pressKeyWithModifiers 를 이 판의 방법으로 넘긴다. */
	static void pressHeld(ClientGameTestContext context, TestInput input, int key) {
		pressKeyWithModifiers(context, key);
	}

	/** 플레이어 목록(소셜 상호작용) 키. 26.3 까지는 keySocialInteractions 다. */
	static KeyMapping socialKey(Options options) {
		return options.keyOtherPlayers;
	}
}
