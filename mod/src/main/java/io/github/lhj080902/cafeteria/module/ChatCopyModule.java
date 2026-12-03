package io.github.lhj080902.cafeteria.module;

/** 채팅 복사. 채팅창을 연 채로 메시지를 Ctrl+좌클릭하면 그 메시지 하나(줄바꿈된 줄 전부)의 글자를 클립보드에 넣는다. */
public class ChatCopyModule extends Module {
	public ChatCopyModule() {
		super("chat_copy", true);
	}
}
