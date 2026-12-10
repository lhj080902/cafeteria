package io.github.lhj080902.cafeteria.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.platform.InputConstants;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.gui.ChatSearchBar;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Style;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 채팅 복사: 채팅창에서 메시지를 Ctrl+좌클릭하면 복사한다. 복사했으면 바닐라의 클릭 처리(링크 열기 등)는 하지 않는다. */
@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin {
	@Inject(method = "mouseClicked(Lnet/minecraft/client/input/MouseButtonEvent;Z)Z", at = @At("HEAD"), cancellable = true, require = 0)
	private void cafeteria$copyMessage(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
		// macOS 에서는 Cmd (1.21.4 의 Screen.hasControlDown 과 같다). 채팅 검색칸이 가린 줄은 복사하지 않는다 (그 클릭은 검색칸 몫이다).
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && event.hasControlDownWithQuirk() && !Modules.CHAT_SEARCH.covers(event.x(), event.y())
			&& Modules.CHAT_COPY.copyAt(event.x(), event.y())) {
			cir.setReturnValue(true);
		}
	}

	/** 채팅 검색: 검색칸 위의 클릭은 검색칸이 먼저 받는다 (ChatSearchModule.click). 두 번 누르기 여부를 넘기려고 Fabric 의 화면 클릭 이벤트 대신 여기서 받는다. */
	@Inject(method = "mouseClicked(Lnet/minecraft/client/input/MouseButtonEvent;Z)Z", at = @At("HEAD"), cancellable = true, require = 0)
	private void cafeteria$clickSearchBar(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
		if (Modules.CHAT_SEARCH.click((ChatScreen) (Object) this, event, doubleClick)) {
			cir.setReturnValue(true);
		}
	}

	/**
	 * 채팅 검색: 검색칸에 초점이 있으면 키는 모두 검색칸이 받는다. 바닐라는 되살린 초안이 있으면 초점과 상관없이 첫 Backspace 로 입력칸을 비우는데,
	 * 이 검사를 위젯에 키를 주기 전에 하므로 검색칸에 초점이 있는 동안은 초안이 없는 것으로 읽게 한다 (초안은 그대로 남는다).
	 */
	@ModifyExpressionValue(
		method = "keyPressed(Lnet/minecraft/client/input/KeyEvent;)Z",
		at = @At(value = "FIELD", target = "Lnet/minecraft/client/gui/screens/ChatScreen;isDraft:Z", opcode = Opcodes.GETFIELD),
		require = 0)
	private boolean cafeteria$keepDraftForSearchBar(boolean isDraft) {
		return isDraft && !(((ChatScreen) (Object) this).getFocused() instanceof ChatSearchBar);
	}

	/**
	 * 채팅 검색: 검색칸이 가린 채팅 줄의 글자는 클릭(링크 등)을 받지 않는다. 클릭한 글자를 찾지 않으면 바닐라는 위젯(검색칸)에 클릭을 넘긴다.
	 * 검색칸 위의 클릭은 보통 검색칸이 먼저 받지만, 명령어 자동 완성 목록이 떠 있을 때는 바닐라 순서대로 받으므로 여기서 막는다.
	 */
	@WrapOperation(
		method = "mouseClicked(Lnet/minecraft/client/input/MouseButtonEvent;Z)Z",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;captureClickableText(Lnet/minecraft/client/gui/ActiveTextCollector;IILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;)V"),
		require = 0)
	private void cafeteria$ignoreCoveredClick(ChatComponent chat, ActiveTextCollector finder, int screenHeight, int ticks, ChatComponent.DisplayMode displayMode,
		Operation<Void> original, @Local(argsOnly = true) MouseButtonEvent event) {
		if (!Modules.CHAT_SEARCH.covers(event.x(), event.y())) {
			original.call(chat, finder, screenHeight, ticks, displayMode);
		}
	}

	/**
	 * 채팅 검색: 검색칸이 가린 곳에 마우스가 있으면 채팅창을 마우스가 없는 것처럼 그린다 (글자의 마우스 올림 툴팁·손 모양 커서, 표시 툴팁이 없다).
	 * 표시 툴팁은 마우스 없이 그리게 해서(extractWithoutMouse, 마우스 좌표가 -1) 막는다. 글자의 마우스 올림은 graphics 가 가진 마우스 좌표로 찾으므로, 채팅창을 그리는 동안 적힌 글자 모양을
	 * 그리기 전 값으로 되돌리고, Shift 를 누를 때 바로 바꾸는 커서(changeCursorOnInsertions)는 끈다.
	 */
	@WrapOperation(
		method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;ILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z)V"),
		require = 0)
	private void cafeteria$hideCoveredHover(ChatComponent chat, GuiGraphicsExtractor graphics, Font font, int ticks, ChatComponent.DisplayMode displayMode,
		boolean changeCursorOnInsertions, Operation<Void> original) {
		if (!Modules.CHAT_SEARCH.covers(graphics.mouseX(), graphics.mouseY())) {
			original.call(chat, graphics, font, ticks, displayMode, changeCursorOnInsertions);
			return;
		}

		GuiGraphicsExtractorAccessor hover = (GuiGraphicsExtractorAccessor) graphics;
		Style hovered = hover.cafeteria$hoveredTextStyle();
		Style clickable = hover.cafeteria$clickableTextStyle();

		try {
			graphics.extractWithoutMouse(() -> original.call(chat, graphics, font, ticks, displayMode, false));
		} finally {
			hover.cafeteria$setHoveredTextStyle(hovered);
			hover.cafeteria$setClickableTextStyle(clickable);
		}
	}
}
