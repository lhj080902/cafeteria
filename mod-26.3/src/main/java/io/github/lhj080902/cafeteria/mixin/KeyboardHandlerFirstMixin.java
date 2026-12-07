package io.github.lhj080902.cafeteria.mixin;

import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.module.KoreanChatModule;
import io.github.lhj080902.cafeteria.util.SoupCompat;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import com.mojang.blaze3d.platform.InputConstants;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 키 입력을 다른 모드보다 먼저 받는 곳 (우선순위를 높여서 같은 자리의 다른 모드 코드보다 앞에서 돈다).
 * <ul>
 *   <li>한/영 키: 한글 채팅이 켜져 있으면 여기서 한글·영문을 바꾼다 (오른쪽 Alt 또는 LANG1, KoreanChatModule.isToggleKey).
 *       LANG1 로 오는 한/영 신호는 다른 모드와 바닐라에 넘기지 않는다 (1.21.4 에서 이름 없는 키로 오던 한/영 신호와 같은 처리).
 *       오른쪽 Alt 는 실제 키라서 그대로 넘긴다.</li>
 *   <li>SoupVisuals 와 함께일 때: 이름 없는 키(InputConstants.UNKNOWN)는 넘기지 않는다. SoupVisuals 는 키를 정하지 않은 기능의 키를
 *       "키 없음"으로 두고, 번호가 같은 키가 눌리면 그 기능을 켜고 끄기 때문에, 이름 없는 키를 누를 때마다 기능이 전부 깜빡였다.</li>
 * </ul>
 */
@Mixin(value = KeyboardHandler.class, priority = 2000)
public abstract class KeyboardHandlerFirstMixin {
	@Unique
	private static boolean cafeteria$loggedSoupFilter;

	@Inject(method = "keyPress(JILnet/minecraft/client/input/KeyEvent;)V", at = @At("HEAD"), cancellable = true, require = 0)
	private void cafeteria$hangulKeyFirst(long window, int action, KeyEvent event, CallbackInfo ci) {
		if (window != Minecraft.getInstance().getWindow().handle()) {
			return;
		}

		boolean toggleKey = Modules.KOREAN_CHAT.isEnabled() && KoreanChatModule.isToggleKey(event);

		if (toggleKey && action == InputConstants.PRESS) {
			Modules.KOREAN_CHAT.toggleKorean();
		}

		if (toggleKey && event.key() != InputConstants.KEY_RALT) {
			ci.cancel();
		} else if (event.key() == InputConstants.UNKNOWN.getValue() && SoupCompat.present()) {
			if (!cafeteria$loggedSoupFilter) {
				cafeteria$loggedSoupFilter = true;
				CafeteriaClient.LOGGER.info("SoupVisuals 와 함께라서 이름 없는 키(keycode={})를 넘기지 않습니다 (키를 정하지 않은 SoupVisuals 기능이 켜졌다 꺼지는 것을 막음)", event.keycode());
			}

			ci.cancel();
		}
	}
}
