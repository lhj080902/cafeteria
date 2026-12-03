package io.github.lhj080902.cafeteria.mixin;

import io.github.lhj080902.cafeteria.Modules;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 채팅 복사: 채팅창에서 메시지를 Ctrl+좌클릭하면 복사한다. 복사했으면 바닐라의 클릭 처리(링크 열기 등)는 하지 않는다. */
@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin {
	@Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true, require = 0)
	private void cafeteria$copyMessage(double mouseX, double mouseY, int button, CallbackInfoReturnable<Boolean> cir) {
		if (button == 0 && Screen.hasControlDown() && Modules.CHAT_COPY.copyAt(mouseX, mouseY)) {
			cir.setReturnValue(true);
		}
	}
}
