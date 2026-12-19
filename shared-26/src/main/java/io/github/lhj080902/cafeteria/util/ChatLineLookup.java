package io.github.lhj080902.cafeteria.util;

import net.minecraft.client.multiplayer.chat.GuiMessage;

/** 채팅 복사: 채팅창(ChatComponent)에서 화면 좌표에 있는 메시지를 찾는다 (ChatComponentMixin 이 더한다). */
public interface ChatLineLookup {
	/** 화면 좌표 (mouseX, mouseY) 의 줄을 만든 메시지. 채팅창이 닫혀 있거나 줄이 없으면 null. */
	GuiMessage cafeteria$messageAt(double mouseX, double mouseY);
}
