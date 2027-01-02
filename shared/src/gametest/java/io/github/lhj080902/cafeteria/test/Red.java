package io.github.lhj080902.cafeteria.test;

import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.Modules;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;

import java.util.ArrayList;
import java.util.List;

/** 임시 가지에서만: 새 검사를 하나씩 돌려 실패를 모은다. */
final class Red {
	static void run(ClientGameTestContext context, TestInput input, TestServerContext server) {
		List<String> failures = new ArrayList<>();
		attempt(failures, context, input, server, "testReachTaken", () -> WorldTests.testReachTaken(context, server));
		attempt(failures, context, input, server, "testHotbarCycleNumbers", () -> WorldTests.testHotbarCycleNumbers(context, input, server));
		attempt(failures, context, input, server, "testHotbarCycleNumberKeysVanilla", () -> WorldTests.testHotbarCycleNumberKeysVanilla(context, input, server));
		attempt(failures, context, input, server, "testHotbarCycleNumberAfterRevert", () -> WorldTests.testHotbarCycleNumberAfterRevert(context, input, server));
		attempt(failures, context, input, server, "prepareCombatClearedAfterLeaving", () -> WorldTests.prepareCombatClearedAfterLeaving(context));
		throw new AssertionError("RED 끝: 실패 " + failures.size() + "개 " + failures);
	}

	private static void attempt(List<String> failures, ClientGameTestContext context, TestInput input, TestServerContext server, String name, Runnable test) {
		try {
			test.run();
			CafeteriaClient.LOGGER.info("RED 통과 {}", name);
		} catch (Throwable e) {
			failures.add(name);
			CafeteriaClient.LOGGER.error("RED 실패 {}: {}", name, e.toString());
		}

		input.releaseKey(CafeteriaClient.hotbarCycleKey);

		for (int i = 0; i < 9; i++) {
			int slot = i;
			input.releaseKey(options -> options.keyHotbarSlots[slot]);
		}

		context.setScreen(() -> null);
		context.runOnClient(minecraft -> {
			Modules.HOTBAR_CYCLE.setEnabled(true);
			Modules.FREELOOK.mode.set("hold");
		});
		context.waitTicks(50);
		int row = WorldTests.cycleRows(context)[0];

		if (row != 3) {
			WorldTests.flickHotbarRow(context, input, row - 3, 3);
			context.waitTicks(50);
		}

		context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(false));
		server.runCommand("clear @a");
		context.waitTicks(10);
	}

	private Red() {
	}
}
