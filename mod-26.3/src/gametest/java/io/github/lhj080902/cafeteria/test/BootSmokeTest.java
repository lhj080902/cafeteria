package io.github.lhj080902.cafeteria.test;

import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.gui.CafeteriaScreen;
import io.github.lhj080902.cafeteria.gui.HudEditScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import org.spongepowered.asm.mixin.MixinEnvironment;

/**
 * 임시 부팅 확인. Task 13 에서 지운다 (게임 테스트 fabric.mod.json 의 진입점도 그때 1.21.4 와 같게 되돌린다).
 * 1.21.4 에서 옮겨 온 게임 테스트를 26.3 에 맞게 고치기 전에, 26.3 모드가 실제 게임에서 켜지는지, 모든 믹스인이 걸리는지,
 * 설정 화면과 HUD 배치 화면이 열리는지만 본다. 믹스인 엄격 검사(-PstrictMixins)와 함께 돌린다.
 */
public class BootSmokeTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();

			// 엄격 검사는 믹스인 대상 클래스를 불러올 때 걸린다. 아직 불리지 않은 대상까지 모두 미리 불러와서 모든 믹스인이 검사되게 한다.
			context.runOnClient(minecraft -> MixinEnvironment.getCurrentEnvironment().audit());

			if (Boolean.getBoolean("mixin.debug.countInjections")) {
				CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 믹스인 엄격 검사 켜짐");
			}

			context.setScreen(() -> new CafeteriaScreen(null));
			context.takeScreenshot("boot-menu");
			context.setScreen(() -> new HudEditScreen(null));
			context.takeScreenshot("boot-hud-edit");
			context.setScreen(() -> null);
		}

		CafeteriaClient.LOGGER.info("CAFETERIA 26.3 BOOT: OK");
	}
}
