package io.github.lhj080902.cafeteria.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.lhj080902.cafeteria.module.ChatTimeModule;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.ArrayList;
import java.util.List;

/**
 * 채팅창이 메시지를 줄바꿈하는 곳 (26.3 은 ChatComponent.addMessageToDisplayQueue 가 GuiMessage.splitLines 로 줄바꿈한다).
 * 채팅창 믹스인처럼 적용하지 못해도 게임은 켜지게(require = 0) 해 둔다. 적용하지 못하면 들여쓰기만 바닐라 그대로다.
 */
@Mixin(GuiMessage.class)
public abstract class GuiMessageMixin {
	/**
	 * 채팅 시간을 붙인 긴 메시지의 줄바꿈: 본문만 (폭 - 시간 폭) 으로 줄바꿈하고, 첫 줄 앞에 시간을, 둘째 줄부터는 시간 폭만큼 띄운다.
	 * 그래서 넘어간 줄이 시간 아래가 아니라 본문 첫 글자 아래에서 시작한다.
	 */
	@WrapOperation(
		method = "splitLines(Lnet/minecraft/client/gui/Font;I)Ljava/util/List;",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ComponentRenderUtils;wrapComponents(Lnet/minecraft/network/chat/FormattedText;ILnet/minecraft/client/gui/Font;)Ljava/util/List;"),
		require = 0)
	private List<FormattedCharSequence> cafeteria$indentWrappedLines(FormattedText text, int width, Font font, Operation<List<FormattedCharSequence>> original) {
		Component[] parts = ChatTimeModule.split(text);

		if (parts == null) {
			return original.call(text, width, font);
		}

		int indent = font.width(parts[0]);

		if (indent <= 0 || indent * 3 > width) {
			return original.call(text, width, font);
		}

		List<FormattedCharSequence> body = original.call(parts[1], width - indent, font);
		List<FormattedCharSequence> lines = new ArrayList<>();
		FormattedCharSequence time = parts[0].getVisualOrderText();
		FormattedCharSequence pad = FormattedCharSequence.forward(" ".repeat(Math.max(1, Math.round(indent / (float) Math.max(1, font.width(" "))))), Style.EMPTY);

		if (body.isEmpty()) {
			lines.add(time);
			return lines;
		}

		for (int i = 0; i < body.size(); i++) {
			lines.add(FormattedCharSequence.composite(i == 0 ? time : pad, body.get(i)));
		}

		return lines;
	}
}
