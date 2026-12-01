package io.github.lhj080902.cafeteria.mixin;

import io.github.lhj080902.cafeteria.KeyState;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.module.KoreanChatModule;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
public abstract class KeyboardHandlerMixin {
	@Shadow
	@Final
	private Minecraft minecraft;

	/** 키 입력을 바닐라 키 설정과 따로 세어서, 다른 키 설정과 겹쳐도 Cafeteria 키가 동작하게 한다. */
	@Inject(method = "keyPress", at = @At("HEAD"))
	private void cafeteria$trackKey(long window, int keyCode, int scanCode, int action, int modifiers, CallbackInfo ci) {
		if (window == minecraft.getWindow().getWindow()) {
			KeyState.onKeyEvent(keyCode, scanCode, action);

			// 한글 채팅: 한/영 키(오른쪽 Alt)는 채팅창이 열려 있든 아니든 Cafeteria 가 받아서 한글·영문을 바꾼다.
			if (action == GLFW.GLFW_PRESS && Modules.KOREAN_CHAT.isEnabled() && KoreanChatModule.isToggleKey(keyCode, scanCode, modifiers)) {
				Modules.KOREAN_CHAT.toggleKorean();
			}

			// 매크로: 게임 중(열린 화면이 없을 때) 누른 키에 묶인 채팅·명령어를 보낸다. 누르고 있을 때의 반복은 보내지 않는다.
			if (action == GLFW.GLFW_PRESS) {
				Modules.MACRO.onKeyPressed(minecraft, keyCode, modifiers);
			}
		}
	}
}
