package io.github.lhj080902.cafeteria;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.lhj080902.cafeteria.gui.HudEditScreen;
import io.github.lhj080902.cafeteria.gui.PanelStyled;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import org.lwjgl.sdl.SDLMouse;

import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Cafeteria 키가 눌렸는지를 바닐라 키 설정과 따로 확인한다.
 *
 * <p>바닐라는 키 하나에 키 설정 하나만 연결하기 때문에, 같은 키를 쓰는 설정이 둘이면 한쪽은 눌림이 전달되지 않는다.
 * 줌 기본 키 C 는 바닐라의 "핫바 저장"과 겹치고, 다른 모드(미니맵 등)가 같은 키를 쓰는 경우도 흔하다.
 * 그래서 누르고 있는 상태는 키보드·마우스를 직접 읽고, 한 번 누름은 입력 이벤트(KeyboardHandlerMixin,
 * MouseHandlerMixin)에서 직접 센다. 이렇게 하면 키가 겹쳐도 Cafeteria 기능은 항상 동작한다.
 */
public final class KeyState {
	/** 한 번 누름을 세는 키 설정 → 아직 처리하지 않은 누름 횟수 */
	private static final Map<KeyMapping, Integer> CLICKS = new IdentityHashMap<>();
	/** 눌려 있지만 뗄 때까지 눌린 것으로 보지 않는 키 설정 (ignoreUntilReleased). */
	private static final Set<KeyMapping> IGNORED = Collections.newSetFromMap(new IdentityHashMap<>());
	/** 지금 처리하는 키보드 입력이 키를 누르고 있어서 되풀이된 것인지 (InputConstants.REPEAT). */
	private static boolean repeating;

	private KeyState() {
	}

	/** 게임 화면(GUI가 열려 있지 않은 상태)에서 이 키 설정에 연결된 키가 눌려 있으면 true. */
	public static boolean isHeld(KeyMapping mapping) {
		return mapping != null && canReadKeys() && isDown(mapping) && !IGNORED.contains(mapping);
	}

	/** 틱마다 부른다. 무시하던 키를 떼었으면 다시 듣는다 (꺼져 있어서 isHeld 를 묻지 않는 모듈의 키도 떼는 것을 놓치지 않게). */
	public static void tick() {
		IGNORED.removeIf(mapping -> !isDown(mapping));
	}

	/** 지금 눌려 있는 키를 뗄 때까지 눌린 것으로 보지 않는다 (isHeld). 전체 스위치를 켜는 순간 누르고 있던 줌이 걸리지 않게 한다. */
	public static void ignoreUntilReleased(KeyMapping mapping) {
		if (isDown(mapping)) {
			IGNORED.add(mapping);
		}
	}

	/** 열린 화면과 상관없이 이 키 설정에 연결된 키가 지금 눌려 있는지. */
	private static boolean isDown(KeyMapping mapping) {
		InputConstants.Key key = KeyMappingHelper.getBoundKeyOf(mapping);

		if (key.equals(InputConstants.UNKNOWN)) {
			return false;
		}

		return switch (key.getType()) {
			case KEYBOARD -> InputConstants.isKeyDown(key.getValue());
			// SDL 버튼 상태 비트: 버튼 n 은 1 << (n - 1)
			case MOUSE -> (SDLMouse.SDL_GetMouseState(null, null) & (1 << (key.getValue() - 1))) != 0;
		};
	}

	/**
	 * 키가 눌려 있는지 읽을 수 있는 상태인지: 열린 화면·오버레이가 없고 창이 활성이다. 아니면 isHeld 는 키를 누르고 있어도 false 다
	 * (화면이 열리거나 창이 포커스를 잃은 것이지 키를 뗀 것이 아니다).
	 */
	public static boolean canReadKeys() {
		Minecraft minecraft = Minecraft.getInstance();
		return minecraft.gui.screen() == null && minecraft.gui.overlay() == null && minecraft.isWindowActive();
	}

	/**
	 * Cafeteria 화면에 넘기지 않을 입력인지: 누르고 있어서 되풀이된 Enter·Space. 새로 누른 것이 아니므로, 키 버튼을 누른 Enter 가 그대로 키가 되거나
	 * 앞 화면에서 누르던 Enter 가 바뀐 화면의 버튼을 누르면 안 된다. 글자칸에 치는 빈칸은 글자 입력으로 따로 오므로 그대로 들어간다.
	 */
	public static boolean heldPress(Screen screen, KeyEvent event) {
		return repeating && event.isSelection() && (screen instanceof PanelStyled || screen instanceof HudEditScreen);
	}

	/**
	 * Cafeteria 화면의 keyPressed 에서, 이 입력이 화면을 닫는 메뉴 키인지. 글자칸에 초점이 있으면 글자를 치는 중이고(오른쪽 Shift+ㅂ = ㅃ),
	 * 되풀이된 입력은 새로 누른 것이 아니므로(게임에서 메뉴를 연 키를 아직 누르고 있는 것) 닫지 않는다.
	 */
	public static boolean closesMenu(Screen screen, KeyEvent event) {
		return !repeating && !(screen.getFocused() instanceof EditBox) && CafeteriaClient.menuKey.matches(event);
	}

	/**
	 * 같은 키를 쓰더라도 키 겹침으로 표시하지 않는 쌍인지 (바닐라 조작 설정의 노란 표시, 모드 설정 화면의 키 버튼).
	 * 줌의 기본 키(C)는 크리에이티브에서만 쓰는 바닐라 "핫바 저장" 키와 같다. 아무것도 바꾸지 않았는데 겹쳤다고 보이지 않게 겹침으로 보지 않는다.
	 * 프리룩과 핫바 빠른 변경은 일부러 같은 키(기본 왼쪽 Alt)를 쓰도록 만들었으므로, 두 모듈이 모두 켜져 있을 때만 겹침으로 본다
	 * (핫바 빠른 변경은 기본으로 꺼져 있다). 다른 쌍은 모두 여기서 빼지 않는다.
	 */
	public static boolean overlapAllowed(KeyMapping first, KeyMapping second) {
		return isPair(first, second, CafeteriaClient.zoomKey, Minecraft.getInstance().options.keySaveHotbarActivator)
			|| isPair(first, second, CafeteriaClient.freelookKey, CafeteriaClient.hotbarCycleKey) && !(Modules.FREELOOK.isSwitchedOn() && Modules.HOTBAR_CYCLE.isSwitchedOn());
	}

	/** F3 과 함께 누를 때만 일하는 바닐라의 디버그 키(F3+B 히트박스 등)인지. 26.x 에서는 조작 설정의 키지만, 키가 같아도 함께 눌리지 않으므로 겹침이 아니다. */
	public static boolean isDebugCombo(KeyMapping mapping) {
		return Arrays.asList(Minecraft.getInstance().options.debugKeys).contains(mapping);
	}

	private static boolean isPair(KeyMapping first, KeyMapping second, KeyMapping one, KeyMapping other) {
		return first == one && second == other || first == other && second == one;
	}

	/** 이 키 설정의 "한 번 누름"을 세기 시작한다. */
	public static void track(KeyMapping mapping) {
		CLICKS.put(mapping, 0);
	}

	/** 처리하지 않은 누름이 있으면 하나를 소비하고 true 를 돌려준다. track() 으로 등록한 키 설정에만 쓸 수 있다. */
	public static boolean consumeClick(KeyMapping mapping) {
		Integer pending = CLICKS.get(mapping);

		if (pending == null || pending == 0) {
			return false;
		}

		CLICKS.put(mapping, pending - 1);
		return true;
	}

	/** 쌓여 있는 누름을 모두 버린다 (기능이 꺼져 있는 동안 눌린 것이 나중에 한꺼번에 처리되지 않게). */
	public static void clearClicks(KeyMapping mapping) {
		if (CLICKS.containsKey(mapping)) {
			CLICKS.put(mapping, 0);
		}
	}

	/** 키보드 입력 이벤트. key 는 26.3 키 값(KeyEvent.key(), SDL 스캔코드), action 은 InputConstants 의 PRESS / RELEASE / REPEAT. */
	public static void onKeyEvent(int key, int action) {
		repeating = action == InputConstants.REPEAT;

		if (action == InputConstants.PRESS) {
			countClicks(InputConstants.Type.KEYBOARD, key);
		}
	}

	/** 마우스 버튼 입력 이벤트. button 은 SDL 버튼 번호(InputConstants.MOUSE_BUTTON_*). */
	public static void onMouseButtonEvent(int button, int action) {
		if (action == InputConstants.PRESS) {
			countClicks(InputConstants.Type.MOUSE, button);
		}
	}

	private static void countClicks(InputConstants.Type type, int code) {
		Minecraft minecraft = Minecraft.getInstance();

		// 채팅이나 메뉴가 열려 있을 때 누른 키는 글자 입력이므로 세지 않는다.
		if (minecraft.gui.screen() != null || minecraft.gui.overlay() != null) {
			return;
		}

		for (Map.Entry<KeyMapping, Integer> entry : CLICKS.entrySet()) {
			InputConstants.Key bound = KeyMappingHelper.getBoundKeyOf(entry.getKey());
			boolean matches = switch (bound.getType()) {
				case KEYBOARD -> type == InputConstants.Type.KEYBOARD && bound.getValue() == code;
				case MOUSE -> type == InputConstants.Type.MOUSE && bound.getValue() == code;
			};

			if (matches && !bound.equals(InputConstants.UNKNOWN)) {
				entry.setValue(entry.getValue() + 1);
			}
		}
	}
}
