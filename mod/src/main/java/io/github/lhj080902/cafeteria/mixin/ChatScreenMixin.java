package io.github.lhj080902.cafeteria.mixin;

import io.github.lhj080902.cafeteria.Modules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 한글 채팅: 채팅 입력줄 오른쪽 위에 지금 한글(한)인지 영문(A)인지 작게 보여 준다. */
@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin {
	@Inject(method = "render", at = @At("TAIL"), require = 0)
	private void cafeteria$showHangulMode(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
		if (!Modules.KOREAN_CHAT.isEnabled()) {
			return;
		}

		Font font = Minecraft.getInstance().font;
		ChatScreen screen = (ChatScreen) (Object) this;
		boolean korean = Modules.KOREAN_CHAT.isKorean();
		Component label = Component.translatable(korean ? "cafeteria.korean_chat.korean" : "cafeteria.korean_chat.english");
		int width = font.width(label) + 6;
		int right = screen.width - 2;
		int top = screen.height - 14 - 12;
		graphics.fill(right - width, top, right, top + 11, korean ? 0xC0F2A65A : 0xC0303030);
		graphics.drawString(font, label, right - width + 3, top + 2, 0xFFFFFFFF, false);
	}
}
