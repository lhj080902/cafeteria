package io.github.lhj080902.cafeteria.util;

import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.ptr.IntByReference;
import io.github.lhj080902.cafeteria.CafeteriaClient;
import net.minecraft.util.Util;
import org.lwjgl.sdl.SDLKeyboard;
import org.lwjgl.sdl.SDLProperties;
import org.lwjgl.sdl.SDLVideo;

/**
 * 윈도우 한글 입력기(IME) 끄기. 한글 채팅을 켜 두면 게임 창에서 윈도우 입력기를 끈다 (Korean Chat Patch 와 같은 방식).
 * 윈도우 입력기가 한글 상태이면 글자를 조합하는 동안 키 입력을 가로채서 WASD 가 먹지 않거나 채팅이 이상해지는데,
 * 입력기를 끄면 한/영 키(오른쪽 Alt 또는 LANG1)가 게임으로 그대로 들어오고 한글 조합은 Cafeteria 가 한다. 한글 채팅을 끄면 되돌린다.
 * 입력칸을 직접 만든 모드 화면에서는 입력기를 되돌려 거기에 맡기고, 그동안 입력기의 한/영 상태를 읽고 바꾼다 (KoreanChatModule.tick).
 * 26.3 의 게임 창은 SDL 창이라서, 윈도우 창 핸들(HWND)은 SDL 창의 속성에서 얻는다.
 * SDL 은 글자 입력을 시작할 때와 창 초점이 돌아올 때 입력기를 다시 붙인다. 그래서 기억해 둔 값을 믿지 않고, 부를 때마다
 * 창에 지금 입력기가 붙어 있는지 보고 원하는 상태와 다를 때만 다시 건다 (매 틱, 그리고 글자 입력을 시작한 직후 TextInputManagerMixin).
 * 되돌리는 쪽은 SDL 이 글자 입력을 받는 동안(SDL_TextInputActive)에만 한다. SDL 은 글자 입력을 멈출 때 스스로 입력기를 떼어 내므로
 * (SDL_StopTextInput, Gui 가 화면이 바뀔 때마다 부른다) 그 밖에서는 창을 그대로 둔다.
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
	/** 마지막으로 원한 상태: 참이면 입력기를 끄고, 거짓이면 되돌린다. null 이면 아직 정하지 않았다. */
	private static Boolean wanted;
	/** reapply 가 불린 횟수 (게임 테스트용, 윈도우가 아니어도 센다). */
	private static int reapplyRequests;
	/** 한/영 상태를 읽고 바꾸는 호출이 실패했는지 (입력기 켜고 끄기와 따로 본다). */
	private static boolean conversionFailed;
	private static boolean loggedNoContext;

	private ImeControl() {
	}

	/**
	 * disable 이 참이면 게임 창의 윈도우 입력기를 끄고, 거짓이면 SDL 이 글자 입력을 받는 동안에만 되돌린다. window 는 SDL 창(Window.handle())이다.
	 * KoreanChatModule.tick 이 매 틱 부른다. 기억해 둔 값으로 건너뛰지 않고 부를 때마다 창의 지금 상태를 본다.
	 * 로그는 원하는 상태가 바뀔 때만 남긴다.
	 */
	public static void setDisabled(long window, boolean disable) {
		boolean changed = wanted == null || wanted != disable;
		wanted = disable;
		apply(window, disable, changed);
	}

	/** 마지막으로 원한 상태를 바로 다시 건다. SDL 이 글자 입력을 시작하면서 입력기를 다시 붙인 직후에 부른다 (TextInputManagerMixin). */
	public static void reapply(long window) {
		reapplyRequests++;

		if (wanted != null) {
			apply(window, wanted, false);
		}
	}

	/** reapply 가 불린 횟수. */
	public static int reapplyRequests() {
		return reapplyRequests;
	}

	/** 창에 지금 입력기가 붙어 있는지 보고, 원하는 상태와 다를 때만 다시 건다. */
	private static void apply(long window, boolean disable, boolean log) {
		if (failed || Util.getPlatform() != Util.OS.WINDOWS) {
			return;
		}

		// 입력기는 창을 만든 스레드에서 다뤄야 창의 입력기가 따라온다 (Ixeris 와 함께면 그 스레드가 렌더 스레드가 아니다: WindowThread).
		WindowThread.run(() -> applyNow(window, disable, log));
	}

	private static void applyNow(long window, boolean disable, boolean log) {
		try {
			long hwnd = hwnd(window);

			if (hwnd == 0L) {
				return;
			}

			// 글자 입력 밖에서 다시 붙이면 SDL 이 떼어 낸 입력기를 매 틱 되살려서, 한글 상태의 입력기가 게임 중에 키를 가로채고 조합 창을 띄운다.
			// 글자 입력을 다시 시작하면 SDL 이 입력기를 붙이고 TextInputManagerMixin 이 이 함수를 다시 부른다.
			if (!disable && !SDLKeyboard.SDL_TextInputActive(window)) {
				return;
			}

			Imm32 imm = imm32();
			Pointer handle = new Pointer(hwnd);
			// 입력기 문맥을 받을 수 있으면 창에 입력기가 붙어 있는 것이다. 받은 문맥은 바로 돌려준다.
			Pointer context = imm.ImmGetContext(handle);
			boolean attached = context != null;

			if (attached) {
				imm.ImmReleaseContext(handle, context);
			}

			if (attached != disable) {
				if (log) {
					CafeteriaClient.LOGGER.info("[한글 채팅] 윈도우 입력기가 이미 {}", disable ? "꺼져 있습니다" : "켜져 있습니다");
				}

				return;
			}

			boolean done = imm.ImmAssociateContextEx(handle, null, disable ? 0 : IACE_DEFAULT);

			if (log) {
				CafeteriaClient.LOGGER.info("[한글 채팅] 윈도우 입력기를 {}{}", disable ? "껐습니다" : "되돌렸습니다", done ? "" : " (윈도우가 거절함)");
			}
		} catch (Throwable e) {
			failed = true;
			CafeteriaClient.LOGGER.warn("[한글 채팅] 윈도우 입력기를 바꾸지 못했습니다: {}", e.toString());
		}
	}

	/** 게임 창의 윈도우 입력기가 한글 상태인지. 윈도우가 아니거나 입력기가 꺼져 있거나 읽지 못하면 null. */
	public static Boolean isKorean(long window) {
		return withContext(window, (imm, context) -> {
			IntByReference conversion = new IntByReference();
			IntByReference sentence = new IntByReference();

			if (!imm.ImmGetConversionStatus(context, conversion, sentence)) {
				return null;
			}

			return imm.ImmGetOpenStatus(context) && (conversion.getValue() & IME_CMODE_NATIVE) != 0;
		});
	}

	/** 게임 창의 윈도우 입력기를 한글(참) 또는 영문(거짓) 상태로 바꾼다. */
	public static void setKorean(long window, boolean korean) {
		// 윈도우는 입력기 문맥을 가진 창의 스레드에서만 받아들여서 그 스레드에서 한다 (WindowThread).
		WindowThread.run(() -> withContext(window, (imm, context) -> {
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
	private static <T> T withContext(long window, ContextAction<T> action) {
		if (failed || conversionFailed || Util.getPlatform() != Util.OS.WINDOWS) {
			return null;
		}

		try {
			long hwnd = hwnd(window);

			if (hwnd == 0L) {
				return null;
			}

			Imm32 imm = imm32();
			Pointer handle = new Pointer(hwnd);
			Pointer context = imm.ImmGetContext(handle);

			if (context == null) {
				if (!loggedNoContext) {
					loggedNoContext = true;
					CafeteriaClient.LOGGER.info("[한글 채팅] 윈도우 입력기의 한/영 상태를 읽을 수 없습니다 (입력기 문맥 없음)");
				}

				return null;
			}

			try {
				return action.run(imm, context);
			} finally {
				imm.ImmReleaseContext(handle, context);
			}
		} catch (Throwable e) {
			conversionFailed = true;
			CafeteriaClient.LOGGER.warn("[한글 채팅] 윈도우 입력기의 한/영 상태를 다루지 못했습니다: {}", e.toString());
			return null;
		}
	}

	private static Imm32 imm32() {
		if (imm32 == null) {
			imm32 = Native.load("imm32", Imm32.class);
		}

		return imm32;
	}

	/**
	 * SDL 창의 윈도우 창 핸들(HWND). 얻지 못하면 0.
	 * 창이 0 이면 SDL 을 부르지 않는다 (LWJGL 이 null 창을 예외로 거절해서, 입력기 다루기가 통째로 꺼지지 않게).
	 */
	private static long hwnd(long window) {
		if (window == 0L) {
			return 0L;
		}

		return SDLProperties.SDL_GetPointerProperty(SDLVideo.SDL_GetWindowProperties(window), SDLVideo.SDL_PROP_WINDOW_WIN32_HWND_POINTER, 0L);
	}
}
