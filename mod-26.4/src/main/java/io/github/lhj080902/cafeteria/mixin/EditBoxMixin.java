package io.github.lhj080902.cafeteria.mixin;

import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.module.KoreanChatModule;
import io.github.lhj080902.cafeteria.util.HangulComposer;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.sdl.SDLKeyboard;
import org.lwjgl.sdl.SDLKeycode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 한글 채팅: 입력창에서 영문 자판 글자를 두벌식 한글로 조합한다.
 * 커서 앞 한 글자를 조합 중인 글자로 두고, 글자를 칠 때마다 그 글자를 지우고 새로 넣는다.
 * 커서가 움직였거나 내용이 바뀌었으면(클릭, 방향키, 붙여 넣기 등) 조합을 끝내고 새로 시작한다.
 * 책 제목(BookSignScreen)과 26.4 의 표지판 입력칸(AbstractSignEditScreen$SignLineEditBox)도 EditBox 라서 여기서 조합한다.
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
	/** 마지막으로 조합할 때의 한/영 전환 횟수. 그 사이에 바뀌었으면 조합을 새로 시작한다. */
	@Unique
	private int cafeteria$generation;

	@Inject(method = "charTyped(Lnet/minecraft/client/input/CharacterEvent;)Z", at = @At("HEAD"), cancellable = true, require = 0)
	private void cafeteria$composeHangul(CharacterEvent event, CallbackInfoReturnable<Boolean> cir) {
		// 26.4 바닐라가 글자를 받는 조건(capturesInput: 초점이 있고 편집할 수 있고 편집 중)과 같게 본다.
		// 방향키로 초점만 옮겨 온 입력칸은 Enter·Space·클릭으로 편집을 시작하기 전까지 글자를 받지 않는다.
		if (!Modules.KOREAN_CHAT.active() || !cafeteria$self().capturesInput()) {
			return;
		}

		if (!cafeteria$inSync()) {
			cafeteria$composer.reset();
		}

		char character = HangulComposer.key(event.codepoint());

		// 쌍자음은 Shift 로 정하고 Caps Lock 은 무시한다 (Windows 한글 입력기도 Caps Lock 을 무시한다).
		// Shift 는 글자의 대소문자와 Caps Lock 상태로 알아낸다: 대문자는 Shift 와 Caps Lock 가운데 하나만 켜져 있을 때 온다.
		// 지금 Shift 가 눌려 있는지(hasShiftDown)는 보지 않는다. SDL 은 쌓인 키 입력을 한꺼번에 받아 키 상태를 먼저 바꾼 뒤에
		// 이벤트를 하나씩 내주므로, 같은 프레임에 Shift 를 누르거나 떼면 틀린다 (있다 → 잇다, 했 → 햬, 따 → 다).
		if (character >= 'a' && character <= 'z' || character >= 'A' && character <= 'Z') {
			boolean shift = Character.isUpperCase(character) != ((SDLKeyboard.SDL_GetModState() & SDLKeycode.SDL_KMOD_CAPS) != 0);
			character = shift ? Character.toUpperCase(character) : Character.toLowerCase(character);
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

	@Inject(method = "keyPressed(Lnet/minecraft/client/input/KeyEvent;)Z", at = @At("HEAD"), cancellable = true, require = 0)
	private void cafeteria$hangulKeys(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
		// 글자 입력과 같은 조건(capturesInput)일 때만 본다. 26.4 바닐라는 편집 중이 아닌 입력칸에서는 지우기로 글자를 지우지 않는다.
		if (!Modules.KOREAN_CHAT.isEnabled() || !cafeteria$self().capturesInput()) {
			return;
		}

		// 한/영 키는 KeyboardHandlerFirstMixin 이 먼저 받아 바꿨다. 입력창에서는 다른 일에 쓰이지 않게 여기서 끝낸다.
		if (KoreanChatModule.isToggleKey(InputConstants.getKey(event))) {
			cafeteria$composer.reset();
			cir.setReturnValue(true);
			return;
		}

		// 지우기는 바닐라 EditBox 와 같은 값(keycode 8)으로 알아본다. 조합 키는 Shift·Ctrl·Alt·Win 만 본다:
		// 26.3(SDL)의 조합 키 값에는 Num Lock·Caps Lock 도 들어 있어서, 1.21.4 처럼 0 과 비교하면 Num Lock 이 켜진 PC 에서 한 단계 지우기가 되지 않는다.
		if (event.shortcutKey() == InputConstants.KEYCODE_BACKSPACE
			&& (event.modifiers() & (InputConstants.MOD_SHIFT | InputConstants.MOD_CONTROL | InputConstants.MOD_ALT | InputConstants.MOD_SUPER)) == 0
			&& cafeteria$inSync()) {
			HangulComposer.Edit edit = cafeteria$composer.backspace();

			if (edit != null) {
				cafeteria$apply(edit);
				cir.setReturnValue(true);
				return;
			}
		}

		// 글자 키는 "키 눌림" 다음에 "글자 입력"이 오므로 여기서 조합을 끝내면 안 된다 (끝내면 ㅇㅏㄴ 처럼 낱자로 나온다).
		// 커서를 옮기거나 내용을 바꾸는 키(방향키, Enter, 붙여 넣기 등)는 다음 글자에서 cafeteria$inSync 가 알아채고 새로 시작한다.
	}

	@Unique
	private EditBox cafeteria$self() {
		return (EditBox) (Object) this;
	}

	@Unique
	private boolean cafeteria$inSync() {
		return cafeteria$composer.isComposing() && cafeteria$generation == Modules.KOREAN_CHAT.generation() && cafeteria$self().getCursorPosition() == cafeteria$cursor && cafeteria$self().getValue().equals(cafeteria$value) && cafeteria$self().getHighlighted().isEmpty();
	}

	@Unique
	private void cafeteria$apply(HangulComposer.Edit edit) {
		String before = cafeteria$self().getValue();

		// 지울 글자를 선택해 두고 넣을 글자로 한 번에 바꾼다. 지우기와 넣기를 따로 하면 입력칸의 "내용이 바뀜" 알림이 두 번 가는데,
		// 키 한 번에 첫 알림만 받는 화면(Xaero 웨이포인트 이름칸)은 지운 직후의 내용을 저장한다.
		if (edit.delete() > 0 && cafeteria$self().getHighlighted().isEmpty()) {
			cafeteria$self().setHighlightPos(cafeteria$self().getCursorPosition() - edit.delete());
		}

		cafeteria$self().insertText(edit.insert());

		// 길이 제한 등으로 넣지 못했으면 조합을 끝낸다 (입력창의 글자와 조합기가 어긋나지 않게).
		// 폭 제한(26.4 의 표지판 줄)으로 거절되면 바닐라는 위에서 골라 둔 글자를 선택된 채로 둔다. 그러면 다음 글자가 그 글자를 덮어쓰므로 선택을 푼다
		// (조합 중이던 글자는 보통 글자로 남는다).
		// 같은 길이로 바꾸는 키(가 → 각)가 거절되면 글자 수는 그대로라서, 선택이 남은 것으로 알아본다 (받아들인 insertText 는 언제나 선택을 비운다).
		// 바닐라 글꼴은 한글 폭이 모두 같아 이 거절이 생기지 않고, 한글 폭이 서로 다른 리소스팩 글꼴에서 생긴다.
		if (cafeteria$self().getValue().length() != before.length() - edit.delete() + edit.insert().length()
			|| !cafeteria$self().getHighlighted().isEmpty()) {
			cafeteria$composer.reset();
			cafeteria$self().setHighlightPos(cafeteria$self().getCursorPosition());
		}

		cafeteria$generation = Modules.KOREAN_CHAT.generation();
		cafeteria$cursor = cafeteria$self().getCursorPosition();
		cafeteria$value = cafeteria$self().getValue();
	}


	/**
	 * 한글 채팅: 글자를 치고 있는 입력칸 오른쪽 끝에 지금 한글(한)인지 영문(A)인지 작게 보여 준다. 채팅창, 매크로 편집 등 모든 입력칸.
	 * 글자를 받는 입력칸(capturesInput, 위 글자 입력과 같은 조건)에만 그린다.
	 * 표지판 줄에는 그리지 않는다 (26.3 처럼). 26.4 의 표지판 줄은 EditBox 라서 여기 오는데, 줄 오른쪽 끝의 표시가 긴 줄의 글자를 가린다.
	 * 26.3 은 나중에 그린 것이 겹치는 것 위에 오므로, 입력칸을 다 그린 뒤(TAIL)에 그리면 입력칸 글자 위에 보인다.
	 */
	@Inject(method = "extractWidgetRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V", at = @At("TAIL"), require = 0)
	private void cafeteria$showHangulMode(net.minecraft.client.gui.GuiGraphicsExtractor graphics, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
		EditBox self = cafeteria$self();

		if (!Modules.KOREAN_CHAT.isEnabled() || !self.isVisible() || !self.capturesInput()
			|| net.minecraft.client.Minecraft.getInstance().gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen) {
			return;
		}

		net.minecraft.client.gui.Font font = net.minecraft.client.Minecraft.getInstance().font;
		boolean korean = Modules.KOREAN_CHAT.isKorean();
		net.minecraft.network.chat.Component label = net.minecraft.network.chat.Component.translatable(korean ? "cafeteria.korean_chat.korean" : "cafeteria.korean_chat.english");
		int width = font.width(label) + 4;
		int right = self.getX() + self.getWidth() - (self.isBordered() ? 2 : 0);
		int top = self.getY() + (self.getHeight() - 10) / 2;
		graphics.fill(right - width, top, right, top + 10, korean ? 0xE0F2A65A : 0xE0303030);
		graphics.text(font, label, right - width + 2, top + 1, 0xFFFFFFFF, false);
	}
}
