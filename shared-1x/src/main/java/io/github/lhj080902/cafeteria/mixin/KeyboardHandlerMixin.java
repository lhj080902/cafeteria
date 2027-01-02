package io.github.lhj080902.cafeteria.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.lhj080902.cafeteria.KeyState;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.compat.KeyPress;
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
	@Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
	private void cafeteria$trackKey(long window, int keyCode, int scanCode, int action, int modifiers, CallbackInfo ci) {
		if (window == minecraft.getWindow().getWindow()) {
			InputConstants.Key key = InputConstants.getKey(keyCode, scanCode);
			KeyState.onKeyEvent(key, action);

			// 스캔 코드로 정한 키 설정(scancode.N)은 키 코드가 있는 키로 눌러도 스캔 코드가 같으면 센다
			// (바닐라의 getKey 는 키 코드가 없는 키만 스캔 코드로 본다).
			if (keyCode != GLFW.GLFW_KEY_UNKNOWN) {
				KeyState.onKeyEvent(InputConstants.Type.SCANCODE.getOrCreate(scanCode), action);
			}

			// 한/영 전환은 다른 모드보다 먼저 받아야 해서 KeyboardHandlerFirstMixin 이 한다.

			// 매크로: 게임 중(열린 화면이 없을 때) 누른 키에 묶인 채팅·명령어를 보낸다. 누르고 있을 때의 반복은 보내지 않는다.
			if (action == GLFW.GLFW_PRESS) {
				Modules.MACRO.onKeyPressed(minecraft, keyCode, modifiers);
			}

			// 핫바 빠른 변경: 키를 누른 채 누른 숫자 키는 핫바를 그 번호로 옮기고, 바닐라의 칸 고르기로는 가지 않는다.
			if (Modules.HOTBAR_CYCLE.onKey(key, action) || KeyState.heldPress(minecraft.screen, new KeyPress(keyCode, scanCode, modifiers))) {
				ci.cancel();
			}
		}
	}
}
