package io.github.lhj080902.cafeteria.module;

import io.github.lhj080902.cafeteria.compat.Game;
import io.github.lhj080902.cafeteria.module.setting.NumberSetting;
import net.minecraft.client.Minecraft;

/**
 * 백그라운드 절약. 게임 창이 다른 창 뒤로 가거나(포커스 없음) 최소화되면 화면을 그리는 횟수(FPS)를 낮춰서
 * 그래픽 카드·CPU 를 덜 쓰게 한다. 창으로 돌아오면 원래대로 그린다 (FramerateLimitTrackerMixin).
 * 게임 자체(틱, 서버 접속, 소리)는 그대로 돈다.
 */
public class BackgroundSaverModule extends Module {
	public final NumberSetting backgroundFps = add(new NumberSetting("background_fps", 15.0, 1.0, 60.0, 1.0, ""));
	public final NumberSetting minimizedFps = add(new NumberSetting("background_minimized_fps", 1.0, 1.0, 30.0, 1.0, ""));

	public BackgroundSaverModule() {
		super("background_saver", true);
	}

	/** 바닐라가 정한 FPS 제한(original)을 창 상태에 맞게 낮춘다. */
	public int limit(int original, Minecraft minecraft) {
		if (!isEnabled()) {
			return original;
		}

		return limit(original, Game.minimized(), minecraft.isWindowActive());
	}

	public int limit(int original, boolean minimized, boolean focused) {
		if (!isEnabled()) {
			return original;
		}

		if (minimized) {
			return Math.min(original, minimizedFps.get().intValue());
		}

		return focused ? original : Math.min(original, backgroundFps.get().intValue());
	}
}
