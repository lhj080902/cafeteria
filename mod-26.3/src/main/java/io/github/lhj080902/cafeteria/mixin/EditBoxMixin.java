package io.github.lhj080902.cafeteria.mixin;

import net.minecraft.client.Minecraft;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.module.KoreanChatModule;
import io.github.lhj080902.cafeteria.util.HangulComposer;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import com.mojang.blaze3d.platform.InputConstants;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 한글 채팅: 입력창에서 영문 자판 글자를 두벌식 한글로 조합한다.
 * 커서 앞 한 글자를 조합 중인 글자로 두고, 글자를 칠 때마다 그 글자를 지우고 새로 넣는다.
 * 커서가 움직였거나 내용이 바뀌었으면(클릭, 방향키, 붙여 넣기 등) 조합을 끝내고 새로 시작한다.
 * 책 제목(BookSignScreen)도 EditBox 라서 여기서 조합한다.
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
	@Unique
	private static int cafeteria$unknownKeysLogged;
	/** 마지막으로 조합할 때의 한/영 전환 횟수. 그 사이에 바뀌었으면 조합을 새로 시작한다. */
	@Unique
	private int cafeteria$generation;

	@Inject(method = "charTyped(Lnet/minecraft/client/input/CharacterEvent;)Z", at = @At("HEAD"), cancellable = true, require = 0)
	private void cafeteria$composeHangul(CharacterEvent event, CallbackInfoReturnable<Boolean> cir) {
		if (!Modules.KOREAN_CHAT.active() || !cafeteria$self().canConsumeInput()) {
			return;
		}

		if (!cafeteria$inSync()) {
			cafeteria$composer.reset();
		}

		char character = HangulComposer.key(event.codepoint());

		// 쌍자음은 글자의 대소문자가 아니라 실제로 Shift 를 누르고 있는지로 정한다.
		// Caps Lock 이 켜져 있으면 Shift 없이도 대문자가 와서 ㄲ·ㅃ 처럼 들어갔다 (Windows 한글 입력기도 Caps Lock 을 무시한다).
		if (character >= 'a' && character <= 'z' || character >= 'A' && character <= 'Z') {
			character = Minecraft.getInstance().hasShiftDown() ? Character.toUpperCase(character) : Character.toLowerCase(character);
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
		if (!Modules.KOREAN_CHAT.isEnabled() || !cafeteria$self().canConsumeInput()) {
			return;
		}

		// 한/영 키는 KeyboardHandlerFirstMixin 이 먼저 받아 바꿨다. 입력창에서는 다른 일에 쓰이지 않게 여기서 끝낸다.
		if (KoreanChatModule.isToggleKey(event)) {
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
		if (event.key() == InputConstants.UNKNOWN.getValue() && cafeteria$unknownKeysLogged < 5) {
			// 한/영 키가 자판마다 다른 신호로 와서, 알 수 없는 키의 키 코드를 몇 번 남겨 둔다 (전환 키 추가에 쓴다).
			cafeteria$unknownKeysLogged++;
			io.github.lhj080902.cafeteria.CafeteriaClient.LOGGER.info("[한글 채팅] 전환 키로 알 수 없는 키: keycode={}", event.keycode());
		}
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
		if (cafeteria$self().getValue().length() != before.length() - edit.delete() + edit.insert().length()) {
			cafeteria$composer.reset();
		}

		cafeteria$generation = Modules.KOREAN_CHAT.generation();
		cafeteria$cursor = cafeteria$self().getCursorPosition();
		cafeteria$value = cafeteria$self().getValue();
	}


	/**
	 * 한글 채팅: 글자를 치고 있는 입력칸 오른쪽 끝에 지금 한글(한)인지 영문(A)인지 작게 보여 준다. 채팅창, 매크로 편집 등 모든 입력칸.
	 * 26.3 은 나중에 그린 것이 겹치는 것 위에 오므로, 입력칸을 다 그린 뒤(TAIL)에 그리면 입력칸 글자 위에 보인다.
	 */
	@Inject(method = "extractWidgetRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V", at = @At("TAIL"), require = 0)
	private void cafeteria$showHangulMode(net.minecraft.client.gui.GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
		EditBox self = cafeteria$self();

		if (!Modules.KOREAN_CHAT.isEnabled() || !self.isVisible() || !self.isFocused()) {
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
