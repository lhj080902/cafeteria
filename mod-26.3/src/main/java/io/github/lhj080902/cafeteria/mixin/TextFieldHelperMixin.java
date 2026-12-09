package io.github.lhj080902.cafeteria.mixin;

import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.util.HangulComposer;
import io.github.lhj080902.cafeteria.util.HangulTextField;
import java.util.function.Supplier;
import net.minecraft.client.gui.font.TextFieldHelper;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.InputQuirks;
import org.lwjgl.sdl.SDLKeyboard;
import org.lwjgl.sdl.SDLKeycode;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 한글 채팅: 표지판의 입력에서 영문 자판 글자를 두벌식 한글로 조합한다. 채팅창 쪽(EditBoxMixin)과 같은 방식.
 * 한글 채팅이 켜져 있으면 윈도우 입력기를 꺼 두므로, 여기서 조합하지 않으면 표지판에는 한글을 칠 수 없다.
 * 26.3 의 책은 TextFieldHelper 를 쓰지 않는다: 본문은 MultiLineEditBox(MultiLineEditBoxMixin, MultilineTextFieldMixin), 제목은 EditBox(EditBoxMixin).
 * 다른 모드와 겹쳐 적용하지 못하면 표지판의 한글 입력만 동작하지 않는다.
 */
@Mixin(TextFieldHelper.class)
public abstract class TextFieldHelperMixin implements HangulTextField {
	@Shadow
	@Final
	private Supplier<String> getMessageFn;

	@Shadow
	public abstract void insertText(String text);

	@Shadow
	public abstract void removeCharsFromCursor(int count);

	@Shadow
	public abstract int getCursorPos();

	@Shadow
	public abstract int getSelectionPos();

	@Unique
	private final HangulComposer cafeteria$composer = new HangulComposer();
	/** 마지막으로 조합한 뒤의 커서 위치와 내용. 지금과 다르면 조합 중인 글자가 커서 앞에 없는 것이다. */
	@Unique
	private int cafeteria$cursor = -1;
	@Unique
	private String cafeteria$value;
	@Unique
	private int cafeteria$generation;
	/** 조합 결과를 넣는 중인지 (그 사이의 지우기를 다시 가로채지 않게). */
	@Unique
	private boolean cafeteria$applying;

	@Override
	public boolean cafeteria$typeHangul(char character) {
		if (!Modules.KOREAN_CHAT.active()) {
			return false;
		}

		if (!cafeteria$inSync()) {
			cafeteria$composer.reset();
		}

		// 쌍자음은 Shift 로 정하고 Caps Lock 은 무시한다. Shift 는 글자의 대소문자와 Caps Lock 상태로 알아낸다 (이유는 EditBoxMixin).
		if (character >= 'a' && character <= 'z' || character >= 'A' && character <= 'Z') {
			boolean shift = Character.isUpperCase(character) != ((SDLKeyboard.SDL_GetModState() & SDLKeycode.SDL_KMOD_CAPS) != 0);
			character = shift ? Character.toUpperCase(character) : Character.toLowerCase(character);
		}

		HangulComposer.Edit edit = cafeteria$composer.type(character);

		if (edit == null) {
			cafeteria$composer.reset();
			return false;
		}

		cafeteria$apply(edit);
		return true;
	}

	/** 표지판은 charTyped 로 글자가 들어온다. */
	@Inject(method = "charTyped(Lnet/minecraft/client/input/CharacterEvent;)Z", at = @At("HEAD"), cancellable = true, require = 0)
	private void cafeteria$composeHangul(CharacterEvent event, CallbackInfoReturnable<Boolean> cir) {
		if (cafeteria$typeHangul(HangulComposer.key(event.codepoint()))) {
			cir.setReturnValue(true);
		}
	}

	/**
	 * 표지판의 지우기(Backspace)는 결국 커서 앞 한 글자 지우기로 온다. 조합 중이면 한 단계만 되돌린다. Ctrl+지우기(단어 지우기)는 그대로 둔다.
	 * Ctrl 은 바닐라가 단어 지우기를 고를 때(hasControlDownWithQuirk)와 같은 키로 본다 (macOS 는 Cmd). 여기에는 키 이벤트가 없어서 SDL 의 조합 키 상태로 본다.
	 */
	@Inject(method = "removeCharsFromCursor(I)V", at = @At("HEAD"), cancellable = true, require = 0)
	private void cafeteria$hangulBackspace(int count, CallbackInfo ci) {
		if (cafeteria$applying || count != -1 || (SDLKeyboard.SDL_GetModState() & InputQuirks.EDIT_SHORTCUT_KEY_MODIFIER) != 0 || !Modules.KOREAN_CHAT.isEnabled() || !cafeteria$inSync()) {
			return;
		}

		HangulComposer.Edit edit = cafeteria$composer.backspace();

		if (edit != null) {
			cafeteria$apply(edit);
			ci.cancel();
		}
	}

	@Unique
	private boolean cafeteria$inSync() {
		return cafeteria$composer.isComposing() && cafeteria$generation == Modules.KOREAN_CHAT.generation() && getCursorPos() == cafeteria$cursor && getSelectionPos() == getCursorPos() && getMessageFn.get().equals(cafeteria$value);
	}

	@Unique
	private void cafeteria$apply(HangulComposer.Edit edit) {
		String before = getMessageFn.get();
		cafeteria$applying = true;

		try {
			if (edit.delete() > 0 && getSelectionPos() == getCursorPos()) {
				removeCharsFromCursor(-edit.delete());
			}

			if (!edit.insert().isEmpty()) {
				insertText(edit.insert());
			}
		} finally {
			cafeteria$applying = false;
		}

		// 길이 제한(표지판 폭)으로 넣지 못했으면 조합을 끝낸다.
		if (getMessageFn.get().length() != before.length() - edit.delete() + edit.insert().length()) {
			cafeteria$composer.reset();
		}

		cafeteria$generation = Modules.KOREAN_CHAT.generation();
		cafeteria$cursor = getCursorPos();
		cafeteria$value = getMessageFn.get();
	}
}
