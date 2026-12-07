package io.github.lhj080902.cafeteria.module;

import com.google.common.collect.MapMaker;
import io.github.lhj080902.cafeteria.util.ChatLineLookup;
import net.minecraft.ChatFormatting;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.Map;

/**
 * 채팅 복사. 채팅창을 연 채로 메시지를 Ctrl+좌클릭하면 그 메시지 하나(줄바꿈된 줄 전부)의 글자를 클립보드에 넣는다 (ChatScreenMixin).
 * 채팅 시간은 빼고, 서버가 아이콘으로 쓰는 개인 영역 글자와 보이지 않는 글자도 뺀다.
 */
public class ChatCopyModule extends Module {
	/**
	 * 채팅창의 줄 → 그 줄을 만든 메시지 (ChatComponentMixin 이 줄을 만들 때 적는다).
	 * 같은 객체인지로만 찾고, 채팅창에서 지워진 줄은 저절로 빠진다.
	 */
	private static final Map<GuiMessage.Line, GuiMessage> MESSAGES = new MapMaker().weakKeys().makeMap();

	public ChatCopyModule() {
		super("chat_copy", true);
	}

	public static void remember(GuiMessage.Line line, GuiMessage message) {
		MESSAGES.put(line, message);
	}

	public static GuiMessage messageOf(GuiMessage.Line line) {
		return MESSAGES.get(line);
	}

	/** 채팅창의 (mouseX, mouseY) 에 있는 메시지를 복사한다. 복사했으면 참 (그 클릭은 바닐라가 처리하지 않는다). */
	public boolean copyAt(double mouseX, double mouseY) {
		Minecraft minecraft = Minecraft.getInstance();

		if (!isEnabled() || !(minecraft.gui.hud.getChat() instanceof ChatLineLookup lookup)) {
			return false;
		}

		GuiMessage message = lookup.cafeteria$messageAt(mouseX, mouseY);
		String text = message == null ? "" : plainText(message.content());

		if (text.isEmpty()) {
			return false;
		}

		minecraft.keyboardHandler.setClipboard(text);
		minecraft.gui.hud.setOverlayMessage(Component.translatable("cafeteria.chat_copy.copied"), false);
		return true;
	}

	/** 메시지의 글자. 채팅 시간이 붙어 있으면 시간은 빼고, 색 코드(§)와 개인 영역 글자, 보이지 않는 글자도 뺀다. */
	public static String plainText(Component content) {
		Component[] parts = ChatTimeModule.split(content);
		String text = ChatFormatting.stripFormatting((parts != null ? parts[1] : content).getString());
		StringBuilder kept = new StringBuilder(text.length());
		text.codePoints().filter(c -> !hidden(c)).forEach(kept::appendCodePoint);
		return kept.toString().trim();
	}

	/** 복사하지 않는 글자: 서버 리소스팩이 아이콘으로 쓰는 개인 영역 글자, 폭이 없는 글자(U+200B 등), 이모지 변형 표시. */
	private static boolean hidden(int c) {
		return c >= 0xE000 && c <= 0xF8FF || c >= 0xF0000
			|| c >= 0x200B && c <= 0x200F || c >= 0x2060 && c <= 0x2064 || c == 0xFEFF
			|| c >= 0xFE00 && c <= 0xFE0F;
	}
}
