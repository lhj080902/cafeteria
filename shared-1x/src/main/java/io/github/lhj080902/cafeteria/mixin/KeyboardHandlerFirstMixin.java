package io.github.lhj080902.cafeteria.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.module.KoreanChatModule;
import io.github.lhj080902.cafeteria.util.SoupCompat;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 키 입력을 다른 모드보다 먼저 받는 곳 (우선순위를 높여서 같은 자리의 다른 모드 코드보다 앞에서 돈다).
 * <ul>
 *   <li>한/영 키: 한글 채팅이 켜져 있으면 여기서 한글·영문을 바꾼다. 이름 없는 키(GLFW_KEY_UNKNOWN)로 오는 한/영 신호는
 *       다른 모드와 바닐라에 넘기지 않는다.</li>
 *   <li>SoupVisuals 와 함께일 때: 이름 없는 키(번호 -1)는 넘기지 않는다. SoupVisuals 는 키를 정하지 않은 기능의 키를 -1 로 두고,
 *       번호가 같은 키가 눌리면 그 기능을 켜고 끄기 때문에, -1 로 오는 키(한/영, 한자 키 등)를 누를 때마다 기능이 전부 깜빡였다.</li>
 * </ul>
 */
@Mixin(value = KeyboardHandler.class, priority = 2000)
public abstract class KeyboardHandlerFirstMixin {
	@Unique
	private static boolean cafeteria$loggedSoupFilter;

	@Inject(method = "keyPress", at = @At("HEAD"), cancellable = true, require = 0)
	private void cafeteria$hangulKeyFirst(long window, int keyCode, int scanCode, int action, int modifiers, CallbackInfo ci) {
		if (window != Minecraft.getInstance().getWindow().getWindow()) {
			return;
		}

		boolean toggleKey = Modules.KOREAN_CHAT.isEnabled() && KoreanChatModule.isToggleKey(InputConstants.getKey(keyCode, scanCode));

		if (toggleKey && action == GLFW.GLFW_PRESS) {
			Modules.KOREAN_CHAT.toggleKorean();
		}

		if (keyCode != GLFW.GLFW_KEY_UNKNOWN) {
			return;
		}

		if (toggleKey) {
			ci.cancel();
		} else if (SoupCompat.present()) {
			if (!cafeteria$loggedSoupFilter) {
				cafeteria$loggedSoupFilter = true;
				CafeteriaClient.LOGGER.info("SoupVisuals 와 함께라서 이름 없는 키(scancode={})를 넘기지 않습니다 (키를 정하지 않은 SoupVisuals 기능이 켜졌다 꺼지는 것을 막음)", scanCode);
			}

			ci.cancel();
		}
	}
}
