package io.github.lhj080902.cafeteria.mixin;

import io.github.lhj080902.cafeteria.util.HangulTextField;
import net.minecraft.client.gui.font.TextFieldHelper;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 한글 채팅: 책의 본문은 바닐라가 TextFieldHelper.charTyped 를 거치지 않고 글자를 바로 넣어서, 여기서 조합을 부른다 (TextFieldHelperMixin).
 * 제목은 charTyped 를 거치므로 TextFieldHelperMixin 이 직접 받는다.
 */
@Mixin(BookEditScreen.class)
public abstract class BookEditScreenMixin {
	@Shadow
	private boolean isSigning;

	@Shadow
	@Final
	private TextFieldHelper pageEdit;

	@Shadow
	private void clearDisplayCache() {
	}

	@Inject(method = "charTyped", at = @At("HEAD"), cancellable = true, require = 0)
	private void cafeteria$composeHangul(char character, int modifiers, CallbackInfoReturnable<Boolean> cir) {
		if (!isSigning && ((HangulTextField) pageEdit).cafeteria$typeHangul(character)) {
			clearDisplayCache();
			cir.setReturnValue(true);
		}
	}
}
