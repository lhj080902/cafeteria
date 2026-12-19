package io.github.lhj080902.cafeteria.util;

import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.ptr.IntByReference;
import io.github.lhj080902.cafeteria.CafeteriaClient;
import net.minecraft.Util;
import org.lwjgl.glfw.GLFWNativeWin32;

/**
 * 윈도우 한글 입력기(IME) 끄기. 한글 채팅을 켜 두면 게임 창에서 윈도우 입력기를 끈다 (Korean Chat Patch 와 같은 방식).
 * 윈도우 입력기가 한글 상태이면 글자를 조합하는 동안 키 입력을 가로채서 WASD 가 먹지 않거나 채팅이 이상해지는데,
 * 입력기를 끄면 한/영 키(오른쪽 Alt)가 게임으로 그대로 들어오고 한글 조합은 Cafeteria 가 한다. 한글 채팅을 끄면 되돌린다.
 * 입력칸을 직접 만든 모드 화면에서는 입력기를 되돌려 거기에 맡기고, 그동안 입력기의 한/영 상태를 읽고 바꾼다 (KoreanChatModule.tick).
 * 윈도우가 아니거나 호출에 실패하면 아무것도 하지 않는다.
 */
public final class ImeControl {
	/** ImmAssociateContextEx 의 플래그: 0 이면 입력기를 떼어 내고, IACE_DEFAULT 면 창의 기본 입력기로 되돌린다. */
	private static final int IACE_DEFAULT = 0x0010;

	/** 입력기 변환 상태의 "한글"(한국어 입력기에서 한/영 중 한) 표시. */
	private static final int IME_CMODE_NATIVE = 0x0001;

	private interface Imm32 extends Library {
		boolean ImmAssociateContextEx(Pointer window, Pointer context, int flags);

		Pointer ImmGetContext(Pointer window);

		boolean ImmReleaseContext(Pointer window, Pointer context);

		boolean ImmGetOpenStatus(Pointer context);

		boolean ImmSetOpenStatus(Pointer context, boolean open);

		boolean ImmGetConversionStatus(Pointer context, IntByReference conversion, IntByReference sentence);

		boolean ImmSetConversionStatus(Pointer context, int conversion, int sentence);
	}

	private interface ContextAction<T> {
		T run(Imm32 imm, Pointer context);
	}

	private static Imm32 imm32;
	private static boolean failed;
	/** 지금 입력기를 꺼 둔 상태인지 (같은 호출을 되풀이하지 않게). null 이면 아직 손대지 않았다. */
	private static Boolean disabled;
	/** 한/영 상태를 읽고 바꾸는 호출이 실패했는지 (입력기 켜고 끄기와 따로 본다). */
	private static boolean conversionFailed;
	private static boolean loggedNoContext;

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

			disabled = disable;
			// 입력기는 창을 만든 스레드에서 떼고 붙여야 창의 입력기가 따라온다 (Ixeris 와 함께면 그 스레드가 렌더 스레드가 아니다: WindowThread).
			WindowThread.run(() -> {
				try {
					boolean done = imm32.ImmAssociateContextEx(new Pointer(hwnd), null, disable ? 0 : IACE_DEFAULT);
					CafeteriaClient.LOGGER.info("[한글 채팅] 윈도우 입력기를 {}{}", disable ? "껐습니다" : "되돌렸습니다", done ? "" : " (윈도우가 거절함)");
				} catch (Throwable e) {
					failed = true;
					CafeteriaClient.LOGGER.warn("[한글 채팅] 윈도우 입력기를 바꾸지 못했습니다: {}", e.toString());
				}
			});
		} catch (Throwable e) {
			failed = true;
			CafeteriaClient.LOGGER.warn("[한글 채팅] 윈도우 입력기를 바꾸지 못했습니다: {}", e.toString());
		}
	}

	/** 게임 창의 윈도우 입력기가 한글 상태인지. 윈도우가 아니거나 입력기가 꺼져 있거나 읽지 못하면 null. */
	public static Boolean isKorean(long glfwWindow) {
		return withContext(glfwWindow, (imm, context) -> {
			IntByReference conversion = new IntByReference();
			IntByReference sentence = new IntByReference();

			if (!imm.ImmGetConversionStatus(context, conversion, sentence)) {
				return null;
			}

			return imm.ImmGetOpenStatus(context) && (conversion.getValue() & IME_CMODE_NATIVE) != 0;
		});
	}

	/** 게임 창의 윈도우 입력기를 한글(참) 또는 영문(거짓) 상태로 바꾼다. 윈도우는 입력기 문맥을 가진 창의 스레드에서만 받아들여서 그 스레드에서 한다 (WindowThread). */
	public static void setKorean(long glfwWindow, boolean korean) {
		WindowThread.run(() -> withContext(glfwWindow, (imm, context) -> {
			IntByReference conversion = new IntByReference();
			IntByReference sentence = new IntByReference();

			if (!imm.ImmGetConversionStatus(context, conversion, sentence)) {
				return null;
			}

			if (korean) {
				imm.ImmSetOpenStatus(context, true);
			}

			imm.ImmSetConversionStatus(context, korean ? conversion.getValue() | IME_CMODE_NATIVE : conversion.getValue() & ~IME_CMODE_NATIVE, sentence.getValue());
			return null;
		}));
	}

	/** 게임 창의 입력기 문맥을 빌려 action 을 부르고 돌려준다. */
	private static <T> T withContext(long glfwWindow, ContextAction<T> action) {
		if (failed || conversionFailed || Util.getPlatform() != Util.OS.WINDOWS) {
			return null;
		}

		try {
			if (imm32 == null) {
				imm32 = Native.load("imm32", Imm32.class);
			}

			long hwnd = GLFWNativeWin32.glfwGetWin32Window(glfwWindow);

			if (hwnd == 0L) {
				return null;
			}

			Pointer window = new Pointer(hwnd);
			Pointer context = imm32.ImmGetContext(window);

			if (context == null) {
				if (!loggedNoContext) {
					loggedNoContext = true;
					CafeteriaClient.LOGGER.info("[한글 채팅] 윈도우 입력기의 한/영 상태를 읽을 수 없습니다 (입력기 문맥 없음)");
				}

				return null;
			}

			try {
				return action.run(imm32, context);
			} finally {
				imm32.ImmReleaseContext(window, context);
			}
		} catch (Throwable e) {
			conversionFailed = true;
			CafeteriaClient.LOGGER.warn("[한글 채팅] 윈도우 입력기의 한/영 상태를 다루지 못했습니다: {}", e.toString());
			return null;
		}
	}
}
