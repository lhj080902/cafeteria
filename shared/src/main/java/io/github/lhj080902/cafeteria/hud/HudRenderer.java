package io.github.lhj080902.cafeteria.hud;

import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.compat.Canvas;
import io.github.lhj080902.cafeteria.compat.Game;
import io.github.lhj080902.cafeteria.gui.HudEditScreen;
import net.minecraft.client.Minecraft;

import java.util.List;

public final class HudRenderer {
	/** 게임 화면에 그리는 차례: 앞뒤 순서(HudElement#layer)대로, 같으면 Modules.HUD 차례. 순서가 바뀐 뒤에만 다시 정한다. */
	private static List<HudElement> order = List.of();
	private static int orderVersion = -1;

	/** HUD 요소를 그리는 차례 (뒤의 것부터). 바닐라가 그리는 타이틀·스코어보드·보스바·채팅은 이 차례와 상관없이 바닐라 차례다. */
	public static List<HudElement> order() {
		if (orderVersion != HudOrder.version()) {
			order = List.copyOf(HudOrder.sorted(Modules.HUD));
			orderVersion = HudOrder.version();
		}

		return order;
	}
	/** HUD 를 그린 횟수. 바닐라 요소(타이틀 등)가 "방금 프레임에 그려졌는지"를 가리는 기준으로 쓴다. */
	private static long frame;

	private HudRenderer() {
	}

	/** 지금까지 HUD 를 그린 프레임 수. 바닐라의 스코어보드·타이틀·보스바는 같은 프레임에서 이 숫자가 오르기 전에 그려진다. */
	public static long frame() {
		return frame;
	}

	public static void render(Canvas canvas) {
		frame++;
		Minecraft minecraft = Minecraft.getInstance();

		// F1(HUD 숨김), F3 디버그 화면, HUD 위치 편집 화면에서는 그리지 않는다.
		if (minecraft.player == null || Game.hudHidden() || Game.debugShown() || Game.screen() instanceof HudEditScreen) {
			return;
		}

		for (HudElement element : order()) {
			if (element.isEnabled() && element.hasContent(minecraft)) {
				element.render(canvas, minecraft);
			}
		}
	}
}
