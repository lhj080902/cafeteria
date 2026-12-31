package io.github.lhj080902.cafeteria.module;

import net.minecraft.network.chat.Component;

/**
 * 모듈의 설정 화면에 버튼으로 나오는 동작 하나. 버튼 글자는 번역 키 cafeteria.action.<id> 에서 온다.
 * confirm 이면 3초 안에 한 번 더 눌러야 한다 (되돌릴 수 없는 일).
 */
public record ModuleAction(String id, boolean confirm, Runnable run) {
	public ModuleAction(String id, Runnable run) {
		this(id, false, run);
	}

	public Component label() {
		return Component.translatable("cafeteria.action." + id);
	}
}
