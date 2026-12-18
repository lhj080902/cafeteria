package io.github.lhj080902.cafeteria.hud;

import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.compat.Canvas;
import io.github.lhj080902.cafeteria.compat.WorldToScreen;
import io.github.lhj080902.cafeteria.render.HealthBarRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Cafeteria 가 바닐라 HUD 사이에 끼워 그리는 세 층. 1.21.4 는 Fabric API 의 HUD 층 API 로 자리를 정하는데, 1.20.1 의 Fabric API 에는 그 API 가 없다.
 * 그래서 GuiMixin 이 Gui.render 안의 1.21.4 와 같은 세 자리에서 beforeAll·afterHotbar·afterChat 을 부른다:
 * 체력바는 맨 처음(모든 HUD 아래), 핫바 빠른 변경의 줄 표시는 핫바를 그린 바로 뒤, Cafeteria HUD 는 채팅을 그린 바로 뒤(Tab 플레이어 목록보다 앞).
 *
 * 그 주입은 다른 모드와 겹치면 붙지 않을 수 있다 (require = 0). 그래도 층이 사라지지 않게, 바닐라 HUD 를 다 그린 뒤에 불리는
 * HudRenderCallback 이 fallback 을 부르고, fallback 은 층마다 Gui 자리의 주입이 그리지 못한 층만 그린다 (차례만 달라진다).
 * 층마다 "지난 fallback 뒤로 Gui 자리가 불렸다"는 표시를 두고, fallback 이 보고 나서 지운다.
 * HudRenderCallback 이 채팅보다 먼저 불리면(다른 모드가 콜백을 앞당긴 경우) 채팅 뒤 자리는 fallback 다음에 불리므로, 그 표시는 지난 프레임에 남긴 것이다.
 * 지난 프레임에 불렸으면 이번 프레임에도 불린다고 보고 fallback 이 그리지 않아서, 어느 차례로 불려도 한 프레임에 한 번만 그린다.
 * 표시는 켠 채로 시작한다. 첫 프레임에 fallback 이 그리면 채팅보다 먼저 불리는 경우에 두 번 그리게 되므로, 주입이 정말 붙지 않은 층만 첫 프레임 하나를 건너뛴다.
 * F1 로 HUD 를 숨기면 1.21.4 의 세 층처럼 아무것도 그리지 않는다 (화면이 열려 있으면 숨긴 동안에도 Gui.render 가 불린다).
 * 모두 렌더 스레드에서만 불린다.
 */
public final class HudLayers {
	/** 1.21.4 의 HUD 층 사이 깊이 간격(LayeredDraw 의 200). */
	private static final float LAYER_DEPTH = 200.0F;

	/**
	 * Tab 플레이어 목록을 당겨 그리는 깊이 (GuiMixin). 1.21.4 의 목록은 Cafeteria HUD(채팅 바로 뒤 층)보다 뒤 층이라 HUD 를 덮는다.
	 * 1.20.1 의 HUD 는 LAYER_DEPTH 앞에 그리고(drawHud), HUD 안의 아이템은 그 위로 모델을 150, 개수 글자를 200 더 앞에 그리므로 HUD 는 400 앞까지 쓴다.
	 * 목록은 제 깊이 0(배경·얼굴·이름)과 100(핑)에 그리므로, 그 모두가 HUD 를 덮도록 층 간격 하나를 더 둔 600 만큼 당긴다.
	 */
	public static final float TAB_LIST_DEPTH = LAYER_DEPTH * 3;

	private static boolean healthBarCalled = true;
	private static boolean hotbarCycleCalled = true;
	private static boolean hudCalled = true;

	private HudLayers() {
	}

	/** Gui.render 의 맨 처음: 체력바. 월드보다는 앞이고 조준선·핫바·채팅을 비롯한 모든 HUD 보다는 뒤다 (깊이는 drawHealthBars). */
	public static void beforeAll(GuiGraphics graphics, float partialTick) {
		healthBarCalled = true;

		if (!hidden()) {
			drawHealthBars(graphics, partialTick);
		}
	}

	/** 핫바를 그린 바로 뒤: 핫바 빠른 변경의 줄 표시. 바닐라는 관전 모드와 F1 일 때 핫바를 이 자리에서 그리지 않으므로 이 자리도 불리지 않는다 (그때 줄 표시는 그릴 것이 없다). */
	public static void afterHotbar(GuiGraphics graphics, float partialTick) {
		hotbarCycleCalled = true;

		if (!hidden()) {
			Modules.HOTBAR_CYCLE.renderIndicator(new Canvas(graphics));
		}
	}

	/** 채팅을 그린 바로 뒤: Cafeteria HUD. */
	public static void afterChat(GuiGraphics graphics, float partialTick) {
		hudCalled = true;

		if (!hidden()) {
			drawHud(graphics);
		}
	}

	/** HudRenderCallback (바닐라 HUD 를 다 그린 뒤): Gui 자리의 주입이 그리지 못한 층만 그린다. */
	public static void fallback(GuiGraphics graphics, float partialTick) {
		if (hidden()) {
			return;
		}

		if (!healthBarCalled) {
			drawHealthBars(graphics, partialTick);
		}

		if (!hotbarCycleCalled) {
			Modules.HOTBAR_CYCLE.renderIndicator(new Canvas(graphics));
		}

		if (!hudCalled) {
			drawHud(graphics);
		}

		healthBarCalled = false;
		hotbarCycleCalled = false;
		hudCalled = false;
	}

	/**
	 * 1.21.4 는 체력바를 첫 층에 그려서 모든 바닐라 HUD 가 그 위를 덮는다. 1.20.1 의 바닐라 HUD 는 층마다 깊이를 띄우지 않고 깊이 0 에 그리며,
	 * 핫바 바탕과 선택 칸, 왼손 칸은 90 뒤(-90)에 그린다 (깊이 검사가 켜져 있다). 체력바는 가까운 것일수록 0.1 씩 앞에 그려서 0 부터 100 앞까지 쓰므로,
	 * 그대로 그리면 핫바 바탕과 그 밖의 바닐라 HUD 를 뚫고 보인다. 층 간격만큼 뒤로 밀어 -200 부터 -100 까지에 그리면 가장 앞의 체력바도 핫바 바탕보다 뒤다.
	 * 대체 경로(fallback)에서는 바닐라 HUD 를 다 그린 뒤에 그리지만, 같은 깊이에 그리므로 바닐라 HUD 가 그린 자리에서는 체력바가 그 아래로 간다.
	 */
	private static void drawHealthBars(GuiGraphics graphics, float partialTick) {
		graphics.pose().pushPose();
		graphics.pose().translate(0.0F, 0.0F, -LAYER_DEPTH);
		HealthBarRenderer.render(new Canvas(graphics), new WorldToScreen.PartialTicks(partialTick));
		graphics.pose().popPose();
	}

	/**
	 * 1.20.1 의 바닐라 HUD 는 층마다 깊이를 띄우지 않고, 채팅은 줄 배경과 글자를 50·100 앞에 그린다 (깊이 검사가 켜져 있다).
	 * 그 뒤에 같은 깊이로 그리면 채팅 줄이 HUD 를 가리므로, 1.21.4 의 층 간격만큼 앞으로 당겨 그린다.
	 */
	private static void drawHud(GuiGraphics graphics) {
		graphics.pose().pushPose();
		graphics.pose().translate(0.0F, 0.0F, LAYER_DEPTH);
		HudRenderer.render(new Canvas(graphics));
		graphics.pose().popPose();
	}

	private static boolean hidden() {
		return Minecraft.getInstance().options.hideGui;
	}
}
