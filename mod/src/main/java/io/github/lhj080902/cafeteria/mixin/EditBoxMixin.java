package io.github.lhj080902.cafeteria.mixin;

import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.module.KoreanChatModule;
import io.github.lhj080902.cafeteria.util.HangulComposer;
import net.minecraft.client.gui.components.EditBox;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 한글 채팅: 입력창에서 영문 자판 글자를 두벌식 한글로 조합한다.
 * 커서 앞 한 글자를 조합 중인 글자로 두고, 글자를 칠 때마다 그 글자를 지우고 새로 넣는다.
 * 커서가 움직였거나 내용이 바뀌었으면(클릭, 방향키, 붙여 넣기 등) 조합을 끝내고 새로 시작한다.
 * 다른 모드와 겹쳐 적용하지 못하면 한글 채팅만 동작하지 않는다.
 */
@Mixin(EditBox.class)
public abstract class EditBoxMixin {
	@Unique
	private final HangulComposer cafeteria$composer = new HangulComposer();
	/** 마지막으로 조합한 뒤의 커서 위치와 내용. 지금과 다르면 조합 중인 글자가 커서 앞에 없는 것이다. */
	@Unique
	private int cafeteria$cursor = -1;
	@Unique
	private String cafeteria$value;

	@Inject(method = "charTyped", at = @At("HEAD"), cancellable = true, require = 0)
	private void cafeteria$composeHangul(char character, int modifiers, CallbackInfoReturnable<Boolean> cir) {
		if (!Modules.KOREAN_CHAT.active() || !cafeteria$self().canConsumeInput()) {
			return;
		}

		if (!cafeteria$inSync()) {
			cafeteria$composer.reset();
		}

		HangulComposer.Edit edit = cafeteria$composer.type(character);

		if (edit == null) {
			// 한글 자판에 없는 글자(숫자, 기호, 띄어쓰기)는 조합을 끝내고 바닐라가 그대로 넣는다.
			cafeteria$composer.reset();
			return;
		}

		cafeteria$apply(edit);
		cir.setReturnValue(true);
	}

	@Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true, require = 0)
	private void cafeteria$hangulKeys(int keyCode, int scanCode, int modifiers, CallbackInfoReturnable<Boolean> cir) {
		if (!Modules.KOREAN_CHAT.isEnabled() || !cafeteria$self().canConsumeInput()) {
			return;
		}

		if (KoreanChatModule.isToggleKey(keyCode, scanCode, modifiers)) {
			Modules.KOREAN_CHAT.toggleKorean();
			cafeteria$composer.reset();
			cir.setReturnValue(true);
			return;
		}

		if (keyCode == GLFW.GLFW_KEY_BACKSPACE && modifiers == 0 && cafeteria$inSync()) {
			HangulComposer.Edit edit = cafeteria$composer.backspace();

			if (edit != null) {
				cafeteria$apply(edit);
				cir.setReturnValue(true);
				return;
			}
		}

		// Shift 같은 조합 키만 누른 것이 아니면 조합을 끝낸다 (방향키, Enter, 지우기 등).
		if (!cafeteria$isModifierKey(keyCode)) {
			cafeteria$composer.reset();
		}
	}

	@Unique
	private EditBox cafeteria$self() {
		return (EditBox) (Object) this;
	}

	@Unique
	private boolean cafeteria$inSync() {
		return cafeteria$composer.isComposing() && cafeteria$self().getCursorPosition() == cafeteria$cursor && cafeteria$self().getValue().equals(cafeteria$value) && cafeteria$self().getHighlighted().isEmpty();
	}

	@Unique
	private void cafeteria$apply(HangulComposer.Edit edit) {
		String before = cafeteria$self().getValue();

		if (edit.delete() > 0 && cafeteria$self().getHighlighted().isEmpty()) {
			cafeteria$self().deleteChars(-edit.delete());
		}

		if (!edit.insert().isEmpty()) {
			cafeteria$self().insertText(edit.insert());
		}

		// 길이 제한 등으로 넣지 못했으면 조합을 끝낸다 (입력창의 글자와 조합기가 어긋나지 않게).
		if (cafeteria$self().getValue().length() != before.length() - edit.delete() + edit.insert().length()) {
			cafeteria$composer.reset();
		}

		cafeteria$cursor = cafeteria$self().getCursorPosition();
		cafeteria$value = cafeteria$self().getValue();
	}

	@Unique
	private static boolean cafeteria$isModifierKey(int keyCode) {
		return keyCode == GLFW.GLFW_KEY_LEFT_SHIFT || keyCode == GLFW.GLFW_KEY_RIGHT_SHIFT
			|| keyCode == GLFW.GLFW_KEY_LEFT_CONTROL || keyCode == GLFW.GLFW_KEY_RIGHT_CONTROL
			|| keyCode == GLFW.GLFW_KEY_LEFT_ALT || keyCode == GLFW.GLFW_KEY_CAPS_LOCK;
	}
}
