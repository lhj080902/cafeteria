package io.github.lhj080902.cafeteria.test;

import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.gui.ModuleSettingsScreen;
import io.github.lhj080902.cafeteria.hud.HudElement;
import io.github.lhj080902.cafeteria.module.HotbarCycleModule;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.Util;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.TimeSource;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import static io.github.lhj080902.cafeteria.test.Checks.*;
import static io.github.lhj080902.cafeteria.test.PairHelpers.*;
import static io.github.lhj080902.cafeteria.test.ScreenTests.*;
import static io.github.lhj080902.cafeteria.test.TreeHelpers.*;
import static io.github.lhj080902.cafeteria.test.WorldTests.*;

/**
 * 1.20.1 과 1.21.4 가 함께 쓰는 게임 테스트: 월드 안에서 일하는 모듈 (줌, 프리룩, 핫바 빠른 변경, 겉날개 스왑, 안개 등).
 * 네 판이 같은 것은 shared 의 WorldTests 에, 26.x 는 shared-26 의 같은 이름 클래스에 있다.
 * 판마다 있는 CafeteriaClientGameTest.runTest 가 그 판의 차례대로 부른다.
 */
final class PairWorldTests {
	private PairWorldTests() {
	}

	/**
	 * 프리룩과 핫바 빠른 변경은 일부러 같은 키(기본 왼쪽 Alt)를 쓴다 (핫바 빠른 변경은 기본으로 꺼져 있다). 그래서 이 둘은 두 모듈이 모두 켜져 있을 때만
	 * 키가 겹친다고 표시한다: 바닐라 조작 설정의 그 줄(빨간 [ ] 와 겹친 키 설정을 적은 툴팁, 그 옆의 빨간 막대)과 모드 설정 화면의 키 버튼. 다른 겹침은 지금처럼 표시한다.
	 *  1) 기본(프리룩 켜짐, 핫바 빠른 변경 꺼짐)과, 프리룩을 끄고 핫바 빠른 변경만 켠 경우: 조작 설정의 프리룩 줄도 프리룩 설정 화면의 키 버튼도 빨갛지 않다.
	 *  2) 둘 다 켜면 둘 다 빨갛고 툴팁에 핫바 빠른 변경이 있다.
	 *  3) 핫바 빠른 변경 설정 화면에서 [사용] 을 누르면 그 화면의 키 버튼도 바로 따라 바뀐다. 끝나면 되돌린다.
	 */
	static void testFreelookHotbarCycleKeyConflict(ClientGameTestContext context) {
		check(Modules.FREELOOK.isEnabled() && !Modules.HOTBAR_CYCLE.isEnabled(), "프리룩은 기본으로 켜져 있고 핫바 빠른 변경은 꺼져 있어야 합니다");
		check(CafeteriaClient.freelookKey.same(CafeteriaClient.hotbarCycleKey), "프리룩 키와 핫바 빠른 변경 키는 기본으로 같은 키(왼쪽 Alt)여야 합니다");
		List<String> others = context.computeOnClient(minecraft -> {
			List<String> names = new ArrayList<>();

			for (KeyMapping other : minecraft.options.keyMappings) {
				if (other != CafeteriaClient.freelookKey && other != CafeteriaClient.hotbarCycleKey && other.same(CafeteriaClient.freelookKey)) {
					names.add(other.getName());
				}
			}

			return names;
		});
		check(others.isEmpty(), "핫바 빠른 변경 말고도 프리룩 키를 쓰는 키 설정이 있어서 이 검사를 할 수 없습니다: " + others);
		String label = context.computeOnClient(minecraft -> Component.translatable("cafeteria.screen.key", "").getString());

		try {
			checkFreelookKeyConflict(context, label, false, "기본(핫바 빠른 변경 꺼짐)", "default");
			context.runOnClient(minecraft -> {
				Modules.FREELOOK.setEnabled(false);
				Modules.HOTBAR_CYCLE.setEnabled(true);
			});
			checkFreelookKeyConflict(context, label, false, "프리룩을 끄고 핫바 빠른 변경만 켜면", "freelook-off");
			context.runOnClient(minecraft -> Modules.FREELOOK.setEnabled(true));
			checkFreelookKeyConflict(context, label, true, "프리룩과 핫바 빠른 변경을 둘 다 켜면", "conflict");

			// 3) 핫바 빠른 변경 설정 화면의 [사용]: 끄면 그 자리에서 키 버튼이 빨갛지 않게, 다시 켜면 빨갛게 바뀐다.
			context.setScreen(() -> new ModuleSettingsScreen(null, Modules.HOTBAR_CYCLE));
			String both = keyButtonText(context, label);
			check(both != null && both.startsWith(label + "[ ") && keyButtonHasTooltip(context, label), "둘 다 켜져 있는데 핫바 빠른 변경 설정 화면의 키 버튼이 겹침으로 표시되지 않았습니다: " + both);
			context.clickScreenButton("cafeteria.screen.module_enabled");
			String off = keyButtonText(context, label);
			check(!Modules.HOTBAR_CYCLE.isEnabled() && !off.startsWith(label + "[ ") && !keyButtonHasTooltip(context, label),
				"핫바 빠른 변경 설정 화면에서 [사용] 으로 끄면 키 버튼이 바로 겹침 표시를 지워야 합니다 (켜짐 " + Modules.HOTBAR_CYCLE.isEnabled() + "): " + off);
			context.clickScreenButton("cafeteria.screen.module_enabled");
			String on = keyButtonText(context, label);
			check(Modules.HOTBAR_CYCLE.isEnabled() && on.startsWith(label + "[ ") && keyButtonHasTooltip(context, label),
				"핫바 빠른 변경 설정 화면에서 [사용] 으로 다시 켜면 키 버튼이 바로 겹침으로 표시해야 합니다 (켜짐 " + Modules.HOTBAR_CYCLE.isEnabled() + "): " + on);
		} finally {
			context.runOnClient(minecraft -> {
				Modules.FREELOOK.setEnabled(true);
				Modules.HOTBAR_CYCLE.setEnabled(false);
			});
			context.setScreen(() -> null);
		}

		context.waitFor(minecraft -> minecraft.screen == null);
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 프리룩·핫바 빠른 변경 키 — 두 모듈이 다 켜져 있을 때만 겹침으로 표시 (바닐라 조작 설정, 모드 설정 화면의 키 버튼)");
	}

	/**
	 * 미끄러지는 애니메이션. 시계를 멈춰 (screenshotAt) 같은 틱의 정해진 순간을 찍고 픽셀로 본다: 바꾼 순간(+0), 한가운데(+75 ms, 반 칸), 끝(+1500 ms).
	 * 열 a 는 옛 핫바(줄 3, 칼)를, 열 b 는 줄 2(포션)를 비워서 "빈 칸 → 물건" 과 "물건 → 빈 칸" 이 한 번씩 생기게 한다.
	 *  - 위로 돌리면 (줄 2 로) 한가운데에 열 a 는 새 포션이 아래에서 반 칸 들어와 위 절반이 빈 칸 그대로이고, 열 b 는 옛 칼이 위로 반 칸 나가 아래 절반이 빈 칸 그대로다.
	 *  - 아래로 돌리면 (제자리로) 반대다: 열 a 는 옛 포션이 아래로 나가 위 절반이, 열 b 는 새 칼이 위에서 들어와 아래 절반이 빈 칸 그대로다.
	 *  - 세 순간 모두 아홉 칸의 물건 영역 밖은 픽셀이 같다: 물건이 칸 밖으로 그려지지 않고, 자르기도 되돌려 놓아서 그 뒤에 그리는 경험치 막대·체력이 그대로다 (줄 표시 자리는 뺀다).
	 *  - 모듈을 끄면 바꾼 직후의 순간에도 끝난 모습 그대로다 (미끄러지지 않고 줄 표시도 없다).
	 */
	static void testHotbarCycleSlide(ClientGameTestContext context, TestInput input, TestServerContext server) {
		HotbarCycleStart start = startHotbarCycle(context, server);
		List<HudElement> shown = hideHudElements(context);
		int slot = selectedSlot(context);
		int a = (slot + 3) % 9;
		int b = (slot + 6) % 9;
		server.runOnServer(minecraftServer -> {
			Inventory inventory = minecraftServer.getPlayerList().getPlayers().get(0).getInventory();
			inventory.setItem(cycleSlot(3, a), ItemStack.EMPTY);
			inventory.setItem(cycleSlot(2, b), ItemStack.EMPTY);
		});
		context.waitFor(minecraft -> minecraft.player.getInventory().getItem(cycleSlot(3, a)).isEmpty() && minecraft.player.getInventory().getItem(cycleSlot(2, b)).isEmpty());
		context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(true));
		int[] screen = guiSize(context);
		int[] around = hotbarSurroundings(screen);
		int[][] items = new int[10][];

		for (int column = 0; column < 9; column++) {
			items[column] = slotBox(screen, column);
		}

		items[9] = indicatorBox(screen, HumanoidArm.RIGHT);

		try {
			// 위 1칸: 줄 2 로. 열 b 의 칼은 막 주운 것처럼 줍는 애니메이션(팝) 중으로 만든다. 나가는 옛 물건은 팝 없이 제 모양으로 미끄러져야 한다.
			context.runOnClient(minecraft -> minecraft.player.getInventory().getItem(b).setPopTime(5));
			flickHotbarRow(context, input, 1.0, 2);
			BufferedImage[] up = slideFrames(context, "up");
			checkSlideStaysInSlots(context, up, around, items, "위로 돌린");
			checkHalfSlot(context, up[1], up[0], slotBox(screen, a), true, "위로 돌린 한가운데의 새 물건이 들어오는 칸 (빈 칸 → 포션)");
			checkHalfSlot(context, up[1], up[2], slotBox(screen, b), false, "위로 돌린 한가운데의 옛 물건이 나가는 칸 (팝 중이던 칼 → 빈 칸)");

			// 아래 1칸: 제자리(3)로. 이번에 들어오는 칼은 실제 물건이라 바닐라처럼 팝이 보이므로, 팝이 다 끝난 뒤에 바꾼다.
			context.waitFor(minecraft -> minecraft.player.getInventory().items.stream().allMatch(stack -> stack.getPopTime() == 0));
			flickHotbarRow(context, input, -1.0, 3);
			BufferedImage[] down = slideFrames(context, "down");
			checkSlideStaysInSlots(context, down, around, items, "아래로 돌린");
			checkHalfSlot(context, down[1], down[2], slotBox(screen, a), true, "아래로 돌린 한가운데의 옛 물건이 나가는 칸 (포션 → 빈 칸)");
			checkHalfSlot(context, down[1], down[0], slotBox(screen, b), false, "아래로 돌린 한가운데의 새 물건이 들어오는 칸 (빈 칸 → 칼)");

			// 모듈을 끄면 같은 순간(같은 틱, 바꾼 직후)에도 끝난 모습과 같다.
			context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(false));
			long switched = context.computeOnClient(minecraft -> Modules.HOTBAR_CYCLE.switchedAtMillis());
			int changed = differentPixels(context, readImage(screenshotAt(context, "hotbar-cycle-off-middle", switched + HotbarCycleModule.SLIDE_MILLIS / 2)), down[2], around);
			check(changed == 0, "모듈을 껐는데 줄을 바꾼 직후의 순간에 핫바가 미끄러지거나 줄 표시가 보입니다 (끝난 모습과 다른 픽셀 " + changed + "개)");
		} finally {
			context.runOnClient(minecraft -> shown.forEach(element -> element.setEnabled(true)));
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 핫바 빠른 변경 — 미끄러지는 애니메이션 (위·아래 방향, 칸 밖으로 안 그림, 끄면 없음)");
		finishHotbarCycle(context, input, server, start);
	}

	/**
	 * 애니메이션이 끝나면 (바꾸고 0.5 초 뒤) 핫바는 모듈 없이 그린 것과 픽셀까지 같다: 모듈을 켠 채 찍고, 같은 틱에 모듈을 끄고 다시 찍어 핫바 영역을 비교한다.
	 * 핫바는 줄 2 의 물건(포션)이 놓인 채로 두 번 다 같은 배치다.
	 */
	static void testHotbarCycleRenderSettles(ClientGameTestContext context, TestInput input, TestServerContext server) {
		HotbarCycleStart start = startHotbarCycle(context, server);
		List<HudElement> shown = hideHudElements(context);
		context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(true));
		int[] screen = guiSize(context);

		try {
			flickHotbarRow(context, input, 1.0, 2);
			long switched = context.computeOnClient(minecraft -> Modules.HOTBAR_CYCLE.switchedAtMillis());
			context.waitFor(minecraft -> Util.getMillis() - switched >= 500);
			BufferedImage settled = readImage(context.takeScreenshot("hotbar-cycle-settled"));
			context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(false));
			BufferedImage vanilla = readImage(context.takeScreenshot("hotbar-cycle-settled-vanilla"));
			int changed = differentPixels(context, settled, vanilla, new int[] {screen[0] / 2 - 91, screen[1] - 22, 182, 22});
			check(changed == 0, "줄을 바꾸고 0.5 초가 지났는데 핫바가 모듈 없이 그린 것과 다릅니다 (" + changed + "픽셀)");
		} finally {
			context.runOnClient(minecraft -> shown.forEach(element -> element.setEnabled(true)));
		}

		// 모듈을 끈 채 줄 2 에 있다. 다시 켜고 제자리로 되돌린다.
		context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(true));
		flickHotbarRow(context, input, -1.0, 3);
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 핫바 빠른 변경 — 0.5 초 뒤 핫바가 바닐라와 같음");
		finishHotbarCycle(context, input, server, start);
	}

	/**
	 * 줄 표시. 줄을 바꾼 직후(시계를 멈춘 +100 ms) 핫바 바깥 주 손 쪽의 계산한 자리에 3×3 칸 넷이 보이고 지금 줄(2) 칸만 흰색이며, 1.5 초 뒤에는 사라져 그 자리가 바꾸기 전과 같다.
	 * 선택 칸의 열은 줄 2·3 에서 비워 둔다: 바꾸기 전후 손에 든 것이 같아야(빈손) 1인칭 손이 그 자리 뒤에서 움직이지 않는다.
	 * 이어서 시계를 멈춰 (screenshotAt) 같은 틱에 찍어서, 오른손·왼손잡이 모두 계산한 자리 밖에는 그리지 않고 보조손 칸·공격 표시기(핫바 방식)와 겹치지 않는지,
	 * F1 이면 줄 표시도 미끄러지는 물건도 그리지 않는지 본다.
	 */
	static void testHotbarCycleIndicator(ClientGameTestContext context, TestInput input, TestServerContext server) {
		HotbarCycleStart start = startHotbarCycle(context, server);
		List<HudElement> shown = hideHudElements(context);
		int slot = selectedSlot(context);
		server.runOnServer(minecraftServer -> {
			Inventory inventory = minecraftServer.getPlayerList().getPlayers().get(0).getInventory();
			inventory.setItem(cycleSlot(2, slot), ItemStack.EMPTY);
			inventory.setItem(cycleSlot(3, slot), ItemStack.EMPTY);
		});
		context.waitFor(minecraft -> minecraft.player.getInventory().getItem(cycleSlot(2, slot)).isEmpty() && minecraft.player.getInventory().getItem(cycleSlot(3, slot)).isEmpty());
		context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(true));
		// 칼을 내려놓은 손이 다 올라오고, 앞 검사에서 바꾼 줄의 표시가 사라질 때까지 기다린다.
		context.waitTicks(20);
		context.waitFor(minecraft -> Modules.HOTBAR_CYCLE.switchedAtMillis() == Long.MIN_VALUE
			|| Util.getMillis() - Modules.HOTBAR_CYCLE.switchedAtMillis() >= HotbarCycleModule.INDICATOR_MILLIS);
		int[] screen = guiSize(context);
		int[] box = indicatorBox(screen, HumanoidArm.RIGHT);
		AttackIndicatorStatus attackIndicator = context.computeOnClient(minecraft -> minecraft.options.attackIndicator().get());
		HumanoidArm mainHand = context.computeOnClient(minecraft -> minecraft.options.mainHand().get());
		check(mainHand == HumanoidArm.RIGHT, "주 손의 기본은 오른손이어야 합니다: " + mainHand);

		try {
			BufferedImage before = readImage(context.takeScreenshot("hotbar-cycle-indicator-before"));
			flickHotbarRow(context, input, 1.0, 2);
			long switched = context.computeOnClient(minecraft -> Modules.HOTBAR_CYCLE.switchedAtMillis());
			// 줄 표시는 바꾸고 0.8 초부터 흐려지므로, 느린 프레임에 걸리지 않게 시계를 멈춰 바꾸고 0.1 초 뒤의 모습을 찍는다.
			checkIndicatorCells(context, readImage(screenshotAt(context, "hotbar-cycle-indicator", switched + 100)), box, 2, "줄을 바꾸고 0.1 초 뒤");
			context.waitFor(minecraft -> Util.getMillis() - switched >= 1500);
			int changed = differentPixels(context, readImage(context.takeScreenshot("hotbar-cycle-indicator-gone")), before, box);
			check(changed == 0, "줄을 바꾸고 1.5 초가 지났는데 줄 표시 자리가 바꾸기 전과 다릅니다 (" + changed + "픽셀)");

			// 자리: 보조손에 물건을 들고 공격 표시기를 핫바 방식으로 바꿔서, 핫바 양옆에 바닐라가 그리는 것이 다 보이게 한다.
			server.runCommand("item replace entity @a weapon.offhand with minecraft:totem_of_undying");
			context.waitFor(minecraft -> !minecraft.player.getOffhandItem().isEmpty());
			context.runOnClient(minecraft -> minecraft.options.attackIndicator().set(AttackIndicatorStatus.HOTBAR));
			checkIndicatorPlacement(context, screen, switched, HumanoidArm.RIGHT);
			checkIndicatorPlacement(context, screen, switched, HumanoidArm.LEFT);

			// F1: 물건이 미끄러질 순간(+75)에도, 줄 표시가 보일 순간(+500)에도 핫바 둘레는 끝난 모습(+1500)과 같다.
			context.runOnClient(minecraft -> minecraft.options.hideGui = true);
			int[] around = hotbarSurroundings(screen);
			BufferedImage hiddenEnd = readImage(screenshotAt(context, "hotbar-cycle-f1-end", switched + 1500));
			int slideChanged = differentPixels(context, readImage(screenshotAt(context, "hotbar-cycle-f1-middle", switched + HotbarCycleModule.SLIDE_MILLIS / 2)), hiddenEnd, around);
			int indicatorChanged = differentPixels(context, readImage(screenshotAt(context, "hotbar-cycle-f1-indicator", switched + 500)), hiddenEnd, around);
			check(slideChanged == 0 && indicatorChanged == 0, "F1 인데 핫바 둘레에 무언가 그려졌습니다 (미끄러질 순간 " + slideChanged + "픽셀, 줄 표시가 보일 순간 " + indicatorChanged + "픽셀)");
		} finally {
			context.runOnClient(minecraft -> {
				minecraft.options.hideGui = false;
				minecraft.options.attackIndicator().set(attackIndicator);
				minecraft.options.mainHand().set(mainHand);
				minecraft.options.broadcastOptions();
				shown.forEach(element -> element.setEnabled(true));
			});
			context.waitFor(minecraft -> minecraft.player.getMainArm() == mainHand);
		}

		// 줄 2 에 있다. 제자리로 되돌린다.
		flickHotbarRow(context, input, -1.0, 3);
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 핫바 빠른 변경 — 줄 표시 (지금 줄 흰색, 1.5 초 뒤 사라짐, 오른손·왼손잡이 자리, F1 이면 안 그림)");
		finishHotbarCycle(context, input, server, start);
	}

	/**
	 * 같은 키의 토글 방식 프리룩(뗄 때 바뀐다)에서, 키를 누르고 있는 동안 화면이 열리거나 창이 비활성이 되어 게임이 키를 뗀 것으로 보면 바꾸지 않는다
	 * (Alt+Tab 으로 프리룩이 바뀌면 안 된다).
	 *  1) 키를 누른 채 채팅을 열면 프리룩은 꺼진 채이고, 채팅을 닫고 키를 떼도 꺼진 채다.
	 *  2) 키를 누른 채 창이 비활성이 되어도 꺼진 채이고, 키를 떼고 창이 돌아와도 꺼진 채다. 실제로 창의 포커스를 잃게 할 수는 없어서
	 *     게임이 보는 창 활성 값(Minecraft#setWindowActive)만 바꾼다.
	 *  3) 그다음 휠 없이 짧게 누르면 지금처럼 켜지고, 다시 짧게 누르면 꺼진다.
	 */
	static void testHotbarCycleFreelookToggleScreen(ClientGameTestContext context, TestInput input, TestServerContext server) {
		HotbarCycleStart start = startHotbarCycle(context, server);
		context.runOnClient(minecraft -> {
			Modules.FREELOOK.mode.set("toggle");
			Modules.HOTBAR_CYCLE.setEnabled(true);
		});

		try {
			// 1) 채팅.
			input.holdKey(CafeteriaClient.freelookKey);
			context.waitTick();
			checkFreelook(context, false, start.camera(), "토글 방식이고 핫바 빠른 변경과 키가 같은데, 키를 누르고 있는 동안");
			context.setScreen(() -> new ChatScreen(""));
			context.waitTicks(2);
			checkFreelook(context, false, start.camera(), "토글 방식에서 같은 키를 누른 채 채팅을 열었는데");
			context.setScreen(() -> null);
			context.waitTick();
			input.releaseKey(CafeteriaClient.freelookKey);
			context.waitTick();
			checkFreelook(context, false, start.camera(), "토글 방식에서 키를 누른 채 연 채팅을 닫고 키를 뗐는데");

			// 2) 창 비활성.
			input.holdKey(CafeteriaClient.freelookKey);
			context.waitTick();
			context.runOnClient(minecraft -> minecraft.setWindowActive(false));

			try {
				context.waitTick();
				checkFreelook(context, false, start.camera(), "토글 방식에서 같은 키를 누른 채 창이 비활성이 됐는데");
				input.releaseKey(CafeteriaClient.freelookKey);
			} finally {
				context.runOnClient(minecraft -> minecraft.setWindowActive(true));
			}

			context.waitTick();
			checkFreelook(context, false, start.camera(), "토글 방식에서 키를 누른 채 창이 비활성이 됐다가, 키를 떼고 창이 돌아왔는데");

			// 3) 그다음 짧은 누름은 지금처럼 바뀐다.
			input.pressKey(CafeteriaClient.freelookKey);
			checkFreelook(context, true, CameraType.THIRD_PERSON_BACK, "토글 방식에서 그다음 휠 없이 짧게 누른 틱에");
			input.pressKey(CafeteriaClient.freelookKey);
			checkFreelook(context, false, start.camera(), "토글 방식에서 그다음 다시 짧게 누른 틱에");
		} finally {
			context.runOnClient(minecraft -> Modules.FREELOOK.mode.set("hold"));
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 핫바 빠른 변경 — 같은 키의 토글 방식 프리룩은 키를 누른 채 화면이 열리거나 창이 비활성이 되면 바뀌지 않음");
		finishHotbarCycle(context, input, server, start);
	}

	/**
	 * 서버가 줄 바꾸기 클릭을 다 받지 않고 인벤토리를 다시 보내는 경우 (클릭 도중 GUI 가 열림, 플러그인·안티치트가 클릭을 취소하거나 막음).
	 * 내장 서버에서 흉내 낸다: 묶음이 서버에 닿은 뒤 서버의 칸을 되돌리고 메뉴 전체를 다시 보낸다 (sendAllDataToRemote).
	 * 모듈은 자기가 보낸 클릭만 맞춰 보고, 되돌리려고 클릭을 더 보내지 않는다. 되돌린 배치는 3틱 동안 그대로여야 고치므로 (testHotbarCycleTransientPrefix)
	 * 서버가 되돌린 뒤에는 모듈의 확인이 끝나기를 기다린다 (checking).
	 *  a) 3→2 묶음(클릭 9번)을 모두 되돌리고, 그때 서버가 묶음이 건드린 칸 하나의 개수와 다른 칸 하나의 닳은 정도도 바꾼다 → 알아채서 줄 3 으로 돌아오고
	 *     줄 표시를 다시 띄운다. 다음 휠 위 1칸이면 클라이언트·서버 모두 정확히 "핫바에 줄 2" 이고 물건 수는 그대로, 바닥에 떨어진 것은 없다.
	 *  b) 앞의 5번만 받고 나머지 4번을 되돌린다 → 보이는 줄은 2 그대로. 다음 휠 위 1칸(줄 1)은 앞 다섯 열을 먼저 제자리로 되돌리고(5번) 아홉 열을 줄 1 과 바꿔서(9번)
	 *     모든 물건이 "핫바에 줄 1" 의 자리에 간다 (양쪽 36칸 전체). 물건 수 그대로.
	 *  c) 묶음과 상관없는 변화: 묶음이 비운 핫바 칸에 서버가 물건을 넣고 다시 보낸다 (되돌림 아님) → 고치지 않고 (확인 시간 40틱이 지나도 줄 2), 다음 칸도 맞다.
	 *  d) 첫 열의 두 칸(핫바 0번, 줄 2 의 0번)이 모두 비어 있어서 그 열의 클릭이 보이지 않을 때 묶음을 모두 되돌린다 → "모두 되돌림" 과 "앞의 1번만 받음" 이
	 *     구별되지 않는다. 모든 열이 같은 줄이 되는 쪽(모두 되돌림)으로 보고 줄 3 으로 돌아와 줄 표시를 다시 띄운다. 다음 휠도 맞다.
	 */
	static void testHotbarCycleServerRevert(ClientGameTestContext context, TestInput input, TestServerContext server) {
		HotbarCycleStart start = startHotbarCycle(context, server);
		// 개수가 바뀔 수 있는 물건을 묶음이 건드리는 칸(줄 2 의 0번 열)에 둔다. 포션과 칼은 한 칸에 하나씩만 쌓인다.
		server.runOnServer(minecraftServer -> minecraftServer.getPlayerList().getPlayers().get(0).getInventory().setItem(cycleSlot(2, 0), new ItemStack(Items.GOLD_INGOT, 20)));
		context.waitFor(minecraft -> minecraft.player.getInventory().getItem(cycleSlot(2, 0)).is(Items.GOLD_INGOT));
		context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(true));
		List<UUID> droppedBefore = droppedItems(server);
		List<HudElement> shown = hideHudElements(context);

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			// a) 모두 되돌림 + 개수·닳은 정도 바뀜.
			List<ItemStack> home = serverStacks(server);
			flickHotbarRow(context, input, 1.0, 2);
			checkStacksBothSides(context, server, swappedStacks(home, 2), "a) 휠 위 1칸(줄 2) 뒤");
			check(clicks.take().equals(swapClicks(2)), "a) 휠 위 1칸에 보낸 클릭이 줄 2 묶음(9번)이 아닙니다");
			long revertedAt = context.computeOnClient(minecraft -> Util.getMillis());
			server.runOnServer(minecraftServer -> {
				var player = minecraftServer.getPlayerList().getPlayers().get(0);

				for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
					player.getInventory().setItem(slot, home.get(slot).copy());
				}

				player.getInventory().getItem(cycleSlot(2, 0)).setCount(19);
				player.getInventory().getItem(cycleSlot(3, 3)).setDamageValue(31);
				player.inventoryMenu.sendAllDataToRemote();
			});
			// 모듈은 되돌린 배치가 3틱 동안 그대로여야 고치고, 고치면 확인이 끝난다 (checking). 못 알아채면 확인 시간(40틱)이 끝날 때까지 기다린다.
			context.waitFor(minecraft -> !Modules.HOTBAR_CYCLE.checking(), 100);
			List<ItemStack> changed = serverStacks(server);
			check(changed.get(cycleSlot(2, 0)).getCount() == 19 && changed.get(cycleSlot(3, 3)).getDamageValue() == 31, "a) 서버에서 바꾼 개수나 닳은 정도가 들어가지 않았습니다");
			int[] rows = cycleRows(context);
			check(rows[0] == 3 && rows[1] == 3, "a) 서버가 줄 2 묶음을 모두 되돌렸는데 알아채지 못했습니다 (지금 줄, 가고 싶은 줄): " + Arrays.toString(rows));
			checkStacksBothSides(context, server, changed, "a) 서버가 모두 되돌린 뒤");
			check(clicks.take().isEmpty(), "a) 되돌린 것을 알아채고 클릭을 보냈습니다");
			long indicatorAt = context.computeOnClient(minecraft -> Modules.HOTBAR_CYCLE.indicatorAtMillis());
			check(indicatorAt >= revertedAt, "a) 되돌린 것을 알아챘는데 줄 표시를 다시 띄우지 않았습니다");
			HumanoidArm arm = context.computeOnClient(minecraft -> minecraft.player.getMainArm());
			checkIndicatorCells(context, readImage(screenshotAt(context, "hotbar-cycle-revert-indicator", indicatorAt + 100)), indicatorBox(guiSize(context), arm), 3,
				"a) 서버가 되돌린 것을 알아채고 0.1 초 뒤");
			int total = itemCount(changed);
			flickHotbarRow(context, input, 1.0, 2);
			checkStacksBothSides(context, server, swappedStacks(changed, 2), "a) 되돌린 뒤 다음 휠 위 1칸(줄 2) 뒤");
			check(clicks.take().equals(swapClicks(2)), "a) 되돌린 뒤 다음 휠 위 1칸에 보낸 클릭이 줄 2 묶음(9번)이 아닙니다");
			check(itemCount(serverStacks(server)) == total, "a) 되돌린 뒤 다음 휠에 물건 수가 바뀌었습니다");
			flickHotbarRow(context, input, -1.0, 3);
			checkStacksBothSides(context, server, changed, "a) 제자리로 돌아온 뒤");
			check(clicks.take().equals(swapClicks(2)), "a) 제자리로 돌아오는 클릭이 줄 2 묶음(9번)이 아닙니다");

			// b) 앞의 다섯 번만 받음.
			flickHotbarRow(context, input, 1.0, 2);
			checkStacksBothSides(context, server, swappedStacks(changed, 2), "b) 휠 위 1칸(줄 2) 뒤");
			check(clicks.take().equals(swapClicks(2)), "b) 휠 위 1칸에 보낸 클릭이 줄 2 묶음(9번)이 아닙니다");
			long switchedAt = context.computeOnClient(minecraft -> Modules.HOTBAR_CYCLE.indicatorAtMillis());
			server.runOnServer(minecraftServer -> {
				var player = minecraftServer.getPlayerList().getPlayers().get(0);

				for (int column = 5; column < 9; column++) {
					player.getInventory().setItem(cycleSlot(3, column), changed.get(cycleSlot(3, column)).copy());
					player.getInventory().setItem(cycleSlot(2, column), changed.get(cycleSlot(2, column)).copy());
				}

				player.inventoryMenu.sendAllDataToRemote();
			});
			context.waitFor(minecraft -> !Modules.HOTBAR_CYCLE.checking(), 100);
			List<ItemStack> partial = swappedStacks(changed, 2, 2, 2, 2, 2, 3, 3, 3, 3);
			checkStacksBothSides(context, server, partial, "b) 서버가 뒤의 네 번을 되돌린 뒤");
			rows = cycleRows(context);
			check(rows[0] == 2 && rows[1] == 2, "b) 열마다 줄이 달라졌을 때는 보이는 줄을 그대로 두어야 합니다 (지금 줄, 가고 싶은 줄): " + Arrays.toString(rows));
			check(clicks.take().isEmpty(), "b) 앞부분만 받은 것을 알아채고 클릭을 보냈습니다");
			long afterPartial = context.computeOnClient(minecraft -> Modules.HOTBAR_CYCLE.indicatorAtMillis());
			check(afterPartial == switchedAt, "b) 열마다 줄이 달라졌을 때는 줄 표시를 다시 띄우지 않아야 합니다");
			flickHotbarRow(context, input, 1.0, 1);
			checkStacksBothSides(context, server, swappedStacks(changed, 1), "b) 다음 휠 위 1칸(줄 1) 뒤");
			List<String> realign = new ArrayList<>();

			for (int column = 0; column < 5; column++) {
				realign.add("0:" + cycleSlot(2, column) + ":" + column + ":SWAP");
			}

			realign.addAll(swapClicks(1));
			List<String> sent = clicks.take();
			check(sent.equals(realign), "b) 다음 휠 위 1칸에 보낸 클릭이 다릅니다 (" + sent.size() + "번, 기대 " + realign.size() + "번): " + sent);
			check(itemCount(serverStacks(server)) == total, "b) 다음 휠에 물건 수가 바뀌었습니다");
			flickHotbarRow(context, input, -2.0, 3);
			checkStacksBothSides(context, server, changed, "b) 제자리로 돌아온 뒤");
			check(clicks.take().equals(swapClicks(1)), "b) 제자리로 돌아오는 클릭이 줄 1 묶음(9번)이 아닙니다");

			// c) 묶음이 비운 칸에 서버가 물건을 넣음 (되돌림 아님). 앞 묶음들의 확인 시간(40틱)이 끝난 뒤에 시작해서, 이번 묶음 직전의 배치에서부터 맞춰 보게 한다.
			context.waitTicks(45);
			server.runOnServer(minecraftServer -> minecraftServer.getPlayerList().getPlayers().get(0).getInventory().setItem(cycleSlot(2, 4), ItemStack.EMPTY));
			context.waitFor(minecraft -> minecraft.player.getInventory().getItem(cycleSlot(2, 4)).isEmpty());
			List<ItemStack> gap = serverStacks(server);
			flickHotbarRow(context, input, 1.0, 2);
			checkStacksBothSides(context, server, swappedStacks(gap, 2), "c) 휠 위 1칸(줄 2) 뒤");
			check(clicks.take().equals(swapClicks(2)), "c) 휠 위 1칸에 보낸 클릭이 줄 2 묶음(9번)이 아닙니다");
			long gapSwitchedAt = context.computeOnClient(minecraft -> Modules.HOTBAR_CYCLE.indicatorAtMillis());
			server.runOnServer(minecraftServer -> {
				var player = minecraftServer.getPlayerList().getPlayers().get(0);
				player.getInventory().setItem(cycleSlot(3, 4), new ItemStack(Items.APPLE, 3));
				player.inventoryMenu.sendAllDataToRemote();
			});
			context.waitTicks(45);
			List<ItemStack> picked = new ArrayList<>(swappedStacks(gap, 2));
			picked.set(cycleSlot(3, 4), new ItemStack(Items.APPLE, 3));
			checkStacksBothSides(context, server, picked, "c) 서버가 빈 핫바 칸에 사과를 넣은 뒤");
			rows = cycleRows(context);
			check(rows[0] == 2 && rows[1] == 2, "c) 되돌림이 아닌 변화(빈 칸에 물건이 들어옴)를 되돌림으로 보고 줄을 고쳤습니다 (지금 줄, 가고 싶은 줄): " + Arrays.toString(rows));
			check(clicks.take().isEmpty(), "c) 빈 칸에 물건이 들어오자 클릭을 보냈습니다");
			check(context.computeOnClient(minecraft -> Modules.HOTBAR_CYCLE.indicatorAtMillis()) == gapSwitchedAt, "c) 되돌림이 아닌 변화에 줄 표시를 다시 띄웠습니다");
			int gapTotal = itemCount(picked);
			flickHotbarRow(context, input, -1.0, 3);
			List<ItemStack> back = new ArrayList<>(gap);
			back.set(cycleSlot(2, 4), new ItemStack(Items.APPLE, 3));
			checkStacksBothSides(context, server, back, "c) 다음 휠 아래 1칸(제자리) 뒤");
			check(clicks.take().equals(swapClicks(2)), "c) 다음 휠 아래 1칸에 보낸 클릭이 줄 2 묶음(9번)이 아닙니다");
			check(itemCount(serverStacks(server)) == gapTotal, "c) 다음 휠에 물건 수가 바뀌었습니다");

			// d) 첫 열의 두 칸이 모두 비어 있을 때 모두 되돌림. 앞 묶음들의 확인 시간이 끝난 뒤에 두 칸을 비운다.
			context.waitTicks(45);
			server.runOnServer(minecraftServer -> {
				Inventory inventory = minecraftServer.getPlayerList().getPlayers().get(0).getInventory();
				inventory.setItem(cycleSlot(3, 0), ItemStack.EMPTY);
				inventory.setItem(cycleSlot(2, 0), ItemStack.EMPTY);
			});
			context.waitFor(minecraft -> minecraft.player.getInventory().getItem(cycleSlot(3, 0)).isEmpty() && minecraft.player.getInventory().getItem(cycleSlot(2, 0)).isEmpty());
			List<ItemStack> twin = serverStacks(server);
			int twinTotal = itemCount(twin);
			flickHotbarRow(context, input, 1.0, 2);
			checkStacksBothSides(context, server, swappedStacks(twin, 2), "d) 휠 위 1칸(줄 2) 뒤");
			check(clicks.take().equals(swapClicks(2)), "d) 휠 위 1칸에 보낸 클릭이 줄 2 묶음(9번)이 아닙니다");
			long twinRevertedAt = context.computeOnClient(minecraft -> Util.getMillis());
			server.runOnServer(minecraftServer -> {
				var player = minecraftServer.getPlayerList().getPlayers().get(0);

				for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
					player.getInventory().setItem(slot, twin.get(slot).copy());
				}

				player.inventoryMenu.sendAllDataToRemote();
			});
			context.waitFor(minecraft -> !Modules.HOTBAR_CYCLE.checking(), 100);
			rows = cycleRows(context);
			check(rows[0] == 3 && rows[1] == 3, "d) 첫 열의 두 칸이 비어 있을 때 서버가 줄 2 묶음을 모두 되돌렸는데 줄 3 으로 돌아오지 않았습니다 (지금 줄, 가고 싶은 줄): " + Arrays.toString(rows));
			checkStacksBothSides(context, server, twin, "d) 서버가 모두 되돌린 뒤");
			check(clicks.take().isEmpty(), "d) 되돌린 것을 알아채고 클릭을 보냈습니다");
			check(context.computeOnClient(minecraft -> Modules.HOTBAR_CYCLE.indicatorAtMillis()) >= twinRevertedAt, "d) 되돌린 것을 알아챘는데 줄 표시를 다시 띄우지 않았습니다");
			flickHotbarRow(context, input, 1.0, 2);
			checkStacksBothSides(context, server, swappedStacks(twin, 2), "d) 되돌린 뒤 다음 휠 위 1칸(줄 2) 뒤");
			check(clicks.take().equals(swapClicks(2)), "d) 되돌린 뒤 다음 휠 위 1칸에 보낸 클릭이 줄 2 묶음(9번)이 아닙니다");
			check(itemCount(serverStacks(server)) == twinTotal, "d) 되돌린 뒤 다음 휠에 물건 수가 바뀌었습니다");
			flickHotbarRow(context, input, -1.0, 3);
			checkStacksBothSides(context, server, twin, "d) 제자리로 돌아온 뒤");
			check(clicks.take().equals(swapClicks(2)), "d) 제자리로 돌아오는 클릭이 줄 2 묶음(9번)이 아닙니다");
		} finally {
			context.runOnClient(minecraft -> shown.forEach(element -> element.setEnabled(true)));
		}

		List<UUID> dropped = new ArrayList<>(droppedItems(server));
		dropped.removeAll(droppedBefore);
		check(dropped.isEmpty(), "서버가 클릭을 되돌리는 동안 바닥에 떨어진 물건이 있습니다: " + dropped.size() + "개");
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 핫바 빠른 변경 — 서버가 묶음을 모두·앞부분만 되돌리면 열마다 줄을 맞추고 (보이지 않는 클릭이 있어도), 상관없는 변화는 그대로 (클릭을 더 보내지 않음)");
		finishHotbarCycle(context, input, server, start);
	}

	/** 마지막으로 줄을 바꾼 순간(+0), 미끄러지는 한가운데(+SLIDE_MILLIS/2), 줄 표시까지 사라진 끝(+1500)을 같은 틱에 찍는다. */
	static BufferedImage[] slideFrames(ClientGameTestContext context, String name) {
		long switched = context.computeOnClient(minecraft -> Modules.HOTBAR_CYCLE.switchedAtMillis());
		return new BufferedImage[] {
			readImage(screenshotAt(context, "hotbar-cycle-" + name + "-begin", switched)),
			readImage(screenshotAt(context, "hotbar-cycle-" + name + "-middle", switched + HotbarCycleModule.SLIDE_MILLIS / 2)),
			readImage(screenshotAt(context, "hotbar-cycle-" + name + "-end", switched + 1500))
		};
	}

	/**
	 * 주 손이 arm 일 때 줄 표시의 자리. 같은 틱에 줄 표시가 보이는 순간(+500)과 사라진 순간(+1500)을 찍으면, 핫바 둘레에서 달라진 픽셀이 모두 계산한 자리 안에 있고
	 * 그 자리는 바닐라의 보조손 칸·공격 표시기(핫바 방식) 자리와 겹치지 않으며, 지금 줄 칸이 흰색이다.
	 * 공격 표시기는 공격 쿨다운 중에만 보이므로 찍기 직전에 쿨다운을 건다 (같은 틱이라 두 장 모두 같은 모습).
	 */
	static void checkIndicatorPlacement(ClientGameTestContext context, int[] screen, long switched, HumanoidArm arm) {
		String hand = arm == HumanoidArm.RIGHT ? "오른손잡이" : "왼손잡이";
		// 1.21.4 의 주 손 설정은 값을 바꿔도 서버에 알리지 않는다 (바닐라는 설정 화면을 닫을 때 Options#save 가 알린다).
		// 그래서 직접 알리고, 서버가 돌려준 플레이어 정보(getMainArm, 바닐라 핫바도 이것을 본다)가 바뀔 때까지 기다린다.
		context.runOnClient(minecraft -> {
			minecraft.options.mainHand().set(arm);
			minecraft.options.broadcastOptions();
		});
		context.waitFor(minecraft -> minecraft.player.getMainArm() == arm);
		context.runOnClient(minecraft -> minecraft.player.resetAttackStrengthTicker());
		String name = "hotbar-cycle-indicator-" + arm.name().toLowerCase(Locale.ROOT);
		BufferedImage visible = readImage(screenshotAt(context, name, switched + 500));
		BufferedImage gone = readImage(screenshotAt(context, name + "-gone", switched + 1500));
		int center = screen[0] / 2;
		int[] box = indicatorBox(screen, arm);
		// 바닐라(Gui#renderItemHotbar)의 자리: 보조손 칸은 주 손의 반대쪽, 공격 표시기(핫바 방식)는 주 손 쪽이다.
		int[] offhand = arm == HumanoidArm.RIGHT ? new int[] {center - 91 - 29, screen[1] - 23, 29, 24} : new int[] {center + 91, screen[1] - 23, 29, 24};
		int[] attack = arm == HumanoidArm.RIGHT ? new int[] {center + 91 + 6, screen[1] - 20, 18, 18} : new int[] {center - 91 - 22, screen[1] - 20, 18, 18};
		check(!overlaps(box, offhand) && !overlaps(box, attack),
			hand + " 줄 표시 자리 " + Arrays.toString(box) + " 가 보조손 칸 " + Arrays.toString(offhand) + " 이나 공격 표시기 " + Arrays.toString(attack) + " 와 겹칩니다");
		int outside = differentPixels(context, visible, gone, hotbarSurroundings(screen), box);
		int inside = differentPixels(context, visible, gone, box);
		check(outside == 0 && inside > 0, hand + " 줄 표시가 계산한 자리 밖에 그려졌거나 (" + outside + "픽셀) 그 자리에 없습니다 (" + inside + "픽셀)");
		checkIndicatorCells(context, visible, box, cycleRows(context)[0], hand);
	}

	/**
	 * Util.getMillis() 가 millis 를 돌려주게 시계를 멈추고 스크린샷을 찍는다. 시각으로 움직이는 그림(핫바 빠른 변경의 애니메이션과 줄 표시)의 정해진 순간을 찍을 때 쓴다.
	 * 게임 테스트는 그 사이에 틱을 돌리지 않으므로 같은 틱에 찍은 스크린샷끼리는 시각만 다르다. 시계는 찍은 뒤 바로 되돌린다.
	 */
	static Path screenshotAt(ClientGameTestContext context, String name, long millis) {
		TimeSource.NanoTimeSource clock = context.computeOnClient(minecraft -> Util.timeSource);
		context.runOnClient(minecraft -> Util.timeSource = () -> millis * 1_000_000L);

		try {
			return context.takeScreenshot(name);
		} finally {
			context.runOnClient(minecraft -> Util.timeSource = clock);
		}
	}

	static void testFullbright(ClientGameTestContext context, TestInput input, TestServerContext server) {
		server.runCommand("time set midnight");
		context.waitTicks(40);
		check(!Modules.FULLBRIGHT.isEnabled(), "풀브라이트는 기본으로 꺼져 있어야 합니다");
		context.takeScreenshot("night-normal");

		// 단축키로 켜고 끈다.
		input.pressKey(CafeteriaClient.fullbrightKey);
		context.waitTicks(10);
		check(Modules.FULLBRIGHT.isEnabled(), "풀브라이트 단축키로 켜지지 않았습니다");
		context.takeScreenshot("night-fullbright");
		input.pressKey(CafeteriaClient.fullbrightKey);
		context.waitTicks(2);
		check(!Modules.FULLBRIGHT.isEnabled(), "풀브라이트 단축키로 꺼지지 않았습니다");

		// 채팅창 같은 화면이 열려 있을 때 누른 키는 무시한다.
		context.setScreen(() -> new ChatScreen(""));
		input.pressKey(CafeteriaClient.fullbrightKey);
		context.waitTicks(2);
		context.setScreen(() -> null);
		context.waitTicks(2);
		check(!Modules.FULLBRIGHT.isEnabled(), "채팅 입력 중에 누른 키로 풀브라이트가 켜졌습니다");
		server.runCommand("time set noon");
	}

	/** 서버가 아는 플레이어의 고른 핫바 칸. */
	static int serverSelectedSlot(TestServerContext server) {
		return server.computeOnServer(minecraftServer -> minecraftServer.getPlayerList().getPlayers().get(0).getInventory().selected);
	}
}
