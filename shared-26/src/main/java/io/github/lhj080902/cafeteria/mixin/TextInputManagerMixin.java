package io.github.lhj080902.cafeteria.mixin;

import com.mojang.blaze3d.platform.TextInputManager;
import io.github.lhj080902.cafeteria.util.ImeControl;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 한글 채팅: SDL 은 글자 입력을 시작할 때(입력칸에 초점이 갈 때) 윈도우 입력기를 다시 붙인다.
 * 그 직후에 원하는 입력기 상태를 바로 다시 건다 (ImeControl.reapply). 다음 틱까지 기다리면 그 사이에 친 글자를 입력기가 조합할 수 있다.
 * 창 초점이 돌아올 때 SDL 이 다시 붙이는 것은 KoreanChatModule.tick 이 매 틱 확인한다.
 * 다른 모드와 겹쳐 적용하지 못하면 다음 틱에 다시 걸린다.
 */
@Mixin(TextInputManager.class)
public abstract class TextInputManagerMixin {
	@Inject(method = "startTextInput(Ljava/lang/Object;)V", at = @At("TAIL"), require = 0)
	private void cafeteria$reapplyIme(Object owner, CallbackInfo ci) {
		ImeControl.reapply(Minecraft.getInstance().getWindow().handle());
	}
}
