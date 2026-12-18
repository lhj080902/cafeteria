package io.github.lhj080902.cafeteria.module;

import io.github.lhj080902.cafeteria.compat.Game;

/**
 * 채팅 애니메이션. 새 채팅이 올라오면 채팅창이 한 줄 아래에서 부드럽게 밀려 올라온다 (ChatComponentMixin).
 */
public class ChatAnimationModule extends Module {
	/** 한 줄이 다 올라오는 데 걸리는 시간(밀리초). */
	public static final long DURATION_MS = 150;

	private long lastMessageAt = Long.MIN_VALUE;

	public ChatAnimationModule() {
		super("chat_animation", true);
	}

	/** 채팅창에 새 줄이 들어갔다. */
	public void onMessage() {
		lastMessageAt = Game.millis();
	}

	/** 지금 채팅창을 아래로 내려 그릴 거리 (화면 좌표). 애니메이션이 끝났거나 꺼져 있으면 0. */
	public float offset(double lineHeight) {
		if (!isEnabled() || lastMessageAt == Long.MIN_VALUE) {
			return 0.0F;
		}

		return offsetAt(Game.millis() - lastMessageAt, lineHeight);
	}

	/** 새 줄이 들어간 뒤 elapsed 밀리초가 지났을 때의 거리. 처음엔 한 줄, 갈수록 빠르게 줄다가 0 이 된다 (ease-out). */
	public static float offsetAt(long elapsed, double lineHeight) {
		if (elapsed < 0 || elapsed >= DURATION_MS) {
			return 0.0F;
		}

		double rest = 1.0 - (double) elapsed / DURATION_MS;
		return (float) (rest * rest * rest * lineHeight);
	}
}
