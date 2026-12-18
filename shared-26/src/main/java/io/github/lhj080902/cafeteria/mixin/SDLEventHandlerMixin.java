package io.github.lhj080902.cafeteria.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.SDLEventHandler;
import io.github.lhj080902.cafeteria.CafeteriaClient;
import org.lwjgl.sdl.SDLScancode;
import org.lwjgl.sdl.SDL_KeyboardEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 한/영 키: 대부분의 한국어 자판은 한/영 키를 확장 키 표시가 붙은 스캔코드 0xF2 로 보내는데, SDL 은 이것을 이름 없는 키(UNKNOWN)로 넘긴다.
 * SDL 3.2 의 윈도우 쪽(src/video/windows/SDL_windowsevents.c 의 WindowsScanCodeToSDLScanCode)은 스캔코드의 0x80 을 지우고
 * (scanCode &= ~0x80) 확장 키이면 0xE0 을 붙인다 (MAKEWORD(scanCode, 0xe0)). 그래서 확장 0xF2 는 0xE072 가 되는데,
 * src/events/scancodes_windows.h 의 표에서 0xe072 자리는 SDL_SCANCODE_UNKNOWN 이다 (확장 키 표시가 없는 0xF2 는 0x72 → LANG1 로 온다).
 * 그래서 키 이벤트(KeyEvent)를 만들 때 스캔코드가 UNKNOWN 이고 SDL 이 함께 주는 원래 값(raw)이 0xE072 이면 LANG1 을 넣는다.
 * 그 뒤(KoreanChatModule.isToggleKey, 바닐라)는 모두 LANG1 로 본다.
 * 다른 이름 없는 키는 원래 값을 처음 몇 번 로그에 남긴다 (자판마다 다른 한/영 신호를 전환 키에 더할 때 쓴다. KeyEvent 에는 원래 값이 없다).
 * 다른 모드와 겹쳐 적용하지 못하면 확장 한/영 키만 전환 키로 쓰지 못한다.
 */
@Mixin(SDLEventHandler.class)
public abstract class SDLEventHandlerMixin {
	@Unique
	private static int cafeteria$unknownKeysLogged;

	@WrapOperation(method = "handleKeyEvent(Lorg/lwjgl/sdl/SDL_Event;)V", at = @At(value = "INVOKE", target = "Lorg/lwjgl/sdl/SDL_KeyboardEvent;scancode()I"), require = 0)
	private int cafeteria$extendedHangulKey(SDL_KeyboardEvent keyEvent, Operation<Integer> original) {
		int scancode = original.call(keyEvent);

		if (scancode != SDLScancode.SDL_SCANCODE_UNKNOWN) {
			return scancode;
		}

		// raw 는 short 라서 0xE072 처럼 0xE0 이 붙은 값은 음수로 온다. 부호 없이 읽는다.
		int raw = Short.toUnsignedInt(keyEvent.raw());

		if (raw == 0xE072) {
			return SDLScancode.SDL_SCANCODE_LANG1;
		}

		if (keyEvent.down() && !keyEvent.repeat() && cafeteria$unknownKeysLogged < 5) {
			cafeteria$unknownKeysLogged++;
			CafeteriaClient.LOGGER.info("[한글 채팅] 전환 키로 알 수 없는 키: raw=0x{}", Integer.toHexString(raw));
		}

		return scancode;
	}
}
