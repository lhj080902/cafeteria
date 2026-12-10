package io.github.lhj080902.cafeteria.mixin;

import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.module.KoreanChatModule;
import io.github.lhj080902.cafeteria.util.HangulComposer;
import io.github.lhj080902.cafeteria.util.HangulTextField;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.components.MultilineTextField;
import net.minecraft.client.input.CharacterEvent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 한글 채팅: 여러 줄 입력칸(MultiLineEditBox)에서 영문 자판 글자를 두벌식 한글로 조합한다. 26.3 의 책 본문이 이 입력칸이다
 * (1.21.4 의 책 화면은 글자를 직접 넣어서 BookEditScreenMixin 이 받았다). 신고 화면 등 다른 바닐라 화면의 여러 줄 입력칸도 같이 된다.
 * 조합과 지우기는 입력칸 안의 MultilineTextField 가 한다 (MultilineTextFieldMixin, EditBoxMixin 과 같은 규칙).
 * 윈도우 입력기에 맡긴 화면(KoreanChatModule.usesWindowsIme)에서는 입력기가 조합하므로 여기서는 조합하지 않는다.
 * 다른 모드와 겹쳐 적용하지 못하면 책 본문의 한글 입력만 동작하지 않는다.
 */
@Mixin(MultiLineEditBox.class)
public abstract class MultiLineEditBoxMixin {
	@Shadow
	@Final
	private MultilineTextField textField;

	@Inject(method = "charTyped(Lnet/minecraft/client/input/CharacterEvent;)Z", at = @At("HEAD"), cancellable = true, require = 0)
	private void cafeteria$composeHangul(CharacterEvent event, CallbackInfoReturnable<Boolean> cir) {
		MultiLineEditBox self = (MultiLineEditBox) (Object) this;

		if (!self.isVisible() || !self.isFocused() || !Modules.KOREAN_CHAT.active() || KoreanChatModule.usesWindowsIme(Minecraft.getInstance().gui.screen())) {
			return;
		}

		// 한글 자판에 없는 글자(숫자, 기호, 띄어쓰기)면 거짓이 와서 바닐라가 그대로 넣는다.
		if (((HangulTextField) textField).cafeteria$typeHangul(HangulComposer.key(event.codepoint()))) {
			cir.setReturnValue(true);
		}
	}
}
