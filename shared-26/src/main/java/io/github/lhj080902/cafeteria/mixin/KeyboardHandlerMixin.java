package io.github.lhj080902.cafeteria.mixin;

import io.github.lhj080902.cafeteria.KeyState;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.compat.KeyPress;
import io.github.lhj080902.cafeteria.util.KeyCodes;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.input.KeyEvent;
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
	@Inject(method = "keyPress(JILnet/minecraft/client/input/KeyEvent;)V", at = @At("HEAD"), cancellable = true)
	private void cafeteria$trackKey(long window, int action, KeyEvent event, CallbackInfo ci) {
		if (window == minecraft.getWindow().handle()) {
			InputConstants.Key key = InputConstants.getKey(event);
			KeyState.onKeyEvent(key, action);

			// 한/영 전환은 다른 모드보다 먼저 받아야 해서 KeyboardHandlerFirstMixin 이 한다.

			// 매크로: 게임 중(열린 화면이 없을 때) 누른 키에 묶인 채팅·명령어를 보낸다. 누르고 있을 때의 반복은 보내지 않는다.
			// 매크로의 조합 키는 GLFW 비트라서 이벤트의 SDL 조합 키를 바꿔 넘긴다.
			if (action == InputConstants.PRESS) {
				Modules.MACRO.onKeyPressed(minecraft, event.key(), KeyCodes.glfwModifiers(event.modifiers()));
			}

			// 핫바 빠른 변경: 키를 누른 채 누른 숫자 키는 핫바를 그 번호로 옮기고, 바닐라의 칸 고르기로는 가지 않는다.
			if (Modules.HOTBAR_CYCLE.onKey(key, action) || KeyState.heldPress(minecraft.gui.screen(), new KeyPress(event))) {
				ci.cancel();
			}
		}
	}
}
