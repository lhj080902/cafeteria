package io.github.lhj080902.cafeteria.util;

import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import io.github.lhj080902.cafeteria.CafeteriaClient;
import net.minecraft.Util;
import org.lwjgl.glfw.GLFWNativeWin32;

/**
 * 윈도우 한글 입력기(IME) 끄기. 한글 채팅을 켜 두면 게임 창에서 윈도우 입력기를 끈다 (Korean Chat Patch 와 같은 방식).
 * 윈도우 입력기가 한글 상태이면 글자를 조합하는 동안 키 입력을 가로채서 WASD 가 먹지 않거나 채팅이 이상해지는데,
 * 입력기를 끄면 한/영 키(오른쪽 Alt)가 게임으로 그대로 들어오고 한글 조합은 Cafeteria 가 한다. 한글 채팅을 끄면 되돌린다.
 * 윈도우가 아니거나 호출에 실패하면 아무것도 하지 않는다.
 */
public final class ImeControl {
	/** ImmAssociateContextEx 의 플래그: 0 이면 입력기를 떼어 내고, IACE_DEFAULT 면 창의 기본 입력기로 되돌린다. */
	private static final int IACE_DEFAULT = 0x0010;

	private interface Imm32 extends Library {
		boolean ImmAssociateContextEx(Pointer window, Pointer context, int flags);
	}

	private static Imm32 imm32;
	private static boolean failed;
	/** 지금 입력기를 꺼 둔 상태인지 (같은 호출을 되풀이하지 않게). null 이면 아직 손대지 않았다. */
	private static Boolean disabled;

	private ImeControl() {
	}

	/** disable 이 참이면 게임 창의 윈도우 입력기를 끄고, 거짓이면 되돌린다. */
	public static void setDisabled(long glfwWindow, boolean disable) {
		if (failed || Util.getPlatform() != Util.OS.WINDOWS || (disabled != null && disabled == disable)) {
			return;
		}

		try {
			if (imm32 == null) {
				imm32 = Native.load("imm32", Imm32.class);
			}

			long hwnd = GLFWNativeWin32.glfwGetWin32Window(glfwWindow);

			if (hwnd == 0L) {
				return;
			}

			imm32.ImmAssociateContextEx(new Pointer(hwnd), null, disable ? 0 : IACE_DEFAULT);
			disabled = disable;
			CafeteriaClient.LOGGER.info("[한글 채팅] 윈도우 입력기를 {}", disable ? "껐습니다" : "되돌렸습니다");
		} catch (Throwable e) {
			failed = true;
			CafeteriaClient.LOGGER.warn("[한글 채팅] 윈도우 입력기를 바꾸지 못했습니다: {}", e.toString());
		}
	}
}
