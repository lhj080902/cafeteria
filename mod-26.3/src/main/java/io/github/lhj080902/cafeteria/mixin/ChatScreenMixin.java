package io.github.lhj080902.cafeteria.mixin;

import net.minecraft.client.Minecraft;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.lhj080902.cafeteria.Modules;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Style;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 채팅 복사: 채팅창에서 메시지를 Ctrl+좌클릭하면 복사한다. 복사했으면 바닐라의 클릭 처리(링크 열기 등)는 하지 않는다. */
@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin {
	@Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true, require = 0)
	private void cafeteria$copyMessage(double mouseX, double mouseY, int button, CallbackInfoReturnable<Boolean> cir) {
		// 채팅 검색칸이 가린 줄은 복사하지 않는다 (그 클릭은 검색칸 몫이다).
		if (button == 0 && Minecraft.getInstance().hasControlDown() && !Modules.CHAT_SEARCH.covers(mouseX, mouseY) && Modules.CHAT_COPY.copyAt(mouseX, mouseY)) {
			cir.setReturnValue(true);
		}
	}

	/**
	 * 채팅 검색: 검색칸이 가린 채팅 줄의 글자는 마우스 올림 툴팁을 띄우지 않고 클릭(링크 등)도 받지 않는다.
	 * 검색칸 위의 클릭은 보통 검색칸이 먼저 받지만, 명령어 자동 완성 목록이 떠 있을 때는 바닐라 순서대로 받으므로 여기서도 막는다.
	 */
	@ModifyReturnValue(method = "getComponentStyleAt", at = @At("RETURN"), require = 0)
	private Style cafeteria$hideCoveredStyle(Style style, double mouseX, double mouseY) {
		return Modules.CHAT_SEARCH.covers(mouseX, mouseY) ? null : style;
	}

	/** 채팅 검색: 검색칸이 가린 채팅 줄의 표시(시스템 메시지 등) 툴팁을 띄우지 않는다. */
	@WrapOperation(
		method = "render",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;getMessageTagAt(DD)Lnet/minecraft/client/GuiMessageTag;"),
		require = 0)
	private GuiMessageTag cafeteria$hideCoveredTag(ChatComponent chat, double mouseX, double mouseY, Operation<GuiMessageTag> original) {
		return Modules.CHAT_SEARCH.covers(mouseX, mouseY) ? null : original.call(chat, mouseX, mouseY);
	}
}
