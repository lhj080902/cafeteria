package io.github.lhj080902.cafeteria.test;

import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.gui.ContainerPreviewTooltip;
import io.github.lhj080902.cafeteria.hud.HudElement;
import io.github.lhj080902.cafeteria.module.HotbarCycleModule;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static io.github.lhj080902.cafeteria.test.Checks.*;

/**
 * 네 판이 함께 쓰는 게임 테스트: 월드 안에서 일하는 모듈 (히트박스, 줌, 프리룩, 핫바 빠른 변경, 날씨·불·안개 등).
 * 판마다 있는 CafeteriaClientGameTest.runTest 가 그 판의 차례대로 부른다.
 */
final class WorldTests {
	private WorldTests() {
	}

	static void testHitbox(ClientGameTestContext context) {
		check(Modules.HITBOX.isEnabled(), "히트박스 모듈은 기본으로 켜져 있어야 합니다");
		context.takeScreenshot("hitbox-on");

		context.runOnClient(minecraft -> Modules.HITBOX.target.set("players"));
		context.waitTicks(2);
		context.takeScreenshot("hitbox-players-only");

		context.runOnClient(minecraft -> {
			Modules.HITBOX.target.set("all");
			Modules.HITBOX.eyeLine.set(true);
			Modules.HITBOX.lookVector.set(true);
		});
		context.waitTicks(2);
		context.takeScreenshot("hitbox-eye-and-look");

		context.runOnClient(minecraft -> {
			Modules.HITBOX.eyeLine.set(false);
			Modules.HITBOX.lookVector.set(false);
			Modules.HITBOX.setEnabled(false);
		});
		context.waitTicks(2);
		context.takeScreenshot("hitbox-off");
		context.runOnClient(minecraft -> Modules.HITBOX.setEnabled(true));
	}

	/**
	 * 줌과 1인칭 손. 스크린샷의 픽셀로 확인한다 (주변 풍경에 없는 색인 자홍색 콘크리트를 손에 들려서 그 색이 차지하는 영역을 본다).
	 *  - 기본: 줌하는 동안 손이 화면 아래로 내려가 보이지 않고, 줌을 풀면 제자리로 돌아온다.
	 *  - "줌 중 손 숨기기"를 끄면: 손이 그대로 보이되 크기와 위치는 평소와 똑같다 (손은 확대되지 않는다).
	 */
	static void testZoomKeepsHand(ClientGameTestContext context, TestInput input, TestServerContext server) {
		check(Modules.ZOOM.hideHand.get(), "줌 중 손 숨기기는 기본으로 켜져 있어야 합니다");
		server.runCommand("item replace entity @a weapon.mainhand with minecraft:magenta_concrete");
		// 손 위에 겹쳐 그려지는 HUD(키스트로크 등)가 비교에 섞이지 않게 잠시 끈다.
		List<HudElement> shown = context.computeOnClient(minecraft -> Modules.HUD.stream().filter(HudElement::isEnabled).toList());
		context.runOnClient(minecraft -> shown.forEach(element -> element.setEnabled(false)));
		// 아이템을 꺼내 드는 동작이 끝날 때까지 기다린다.
		context.waitTicks(30);
		int[] normal = magentaArea(context.takeScreenshot("hand-normal"));
		check(normal[0] > 2000, "손에 든 블록이 화면에 보이지 않습니다: " + normal[0] + "픽셀");

		// 1) 기본: 줌하면 손이 사라지고, 풀면 돌아온다.
		input.holdKey(CafeteriaClient.zoomKey);
		context.waitTicks(20);
		check(near(zoomFactor(context), Modules.ZOOM.factor.get()), "줌이 걸리지 않았습니다");
		int[] hidden = magentaArea(context.takeScreenshot("hand-hidden-while-zooming"));
		check(hidden[0] == 0, "줌하는 동안 손이 화면에 남아 있습니다: " + hidden[0] + "픽셀");
		input.releaseKey(CafeteriaClient.zoomKey);
		context.waitTicks(20);
		int[] back = magentaArea(context.takeScreenshot("hand-after-zoom"));
		check(java.util.Arrays.equals(back, normal), "줌을 풀었는데 손이 제자리로 돌아오지 않았습니다: " + java.util.Arrays.toString(normal) + " → " + java.util.Arrays.toString(back));

		// 줌이 걸리는 도중에는 손이 조금만 내려간 상태를 거친다 (갑자기 사라지지 않는다).
		check(near(context.computeOnClient(minecraft -> (double) Modules.ZOOM.handHiddenAmount()), 0.0), "줌을 풀었는데 손이 내려가 있습니다");

		// 2) 설정을 끄면 줌 중에도 손이 보이고, 크기와 위치는 평소와 똑같다.
		context.runOnClient(minecraft -> Modules.ZOOM.hideHand.set(false));
		input.holdKey(CafeteriaClient.zoomKey);
		context.waitTicks(20);
		int[] zoomed = magentaArea(context.takeScreenshot("hand-kept-while-zooming"));
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 손 영역(픽셀 수, 왼쪽, 위, 오른쪽, 아래) 평소 {} / 줌(손 숨기기 끔) {}", java.util.Arrays.toString(normal), java.util.Arrays.toString(zoomed));
		check(Math.abs(zoomed[0] - normal[0]) <= normal[0] / 50, "줌을 하니 손의 크기가 바뀌었습니다: " + normal[0] + " → " + zoomed[0] + "픽셀");

		for (int i = 1; i < 5; i++) {
			check(Math.abs(zoomed[i] - normal[i]) <= 2, "줌을 하니 손의 위치가 바뀌었습니다: " + java.util.Arrays.toString(normal) + " → " + java.util.Arrays.toString(zoomed));
		}

		input.releaseKey(CafeteriaClient.zoomKey);
		context.waitTicks(20);
		context.runOnClient(minecraft -> {
			Modules.ZOOM.hideHand.reset();
			shown.forEach(element -> element.setEnabled(true));
		});
		server.runCommand("item replace entity @a weapon.mainhand with minecraft:air");
		context.waitTicks(10);
	}

	/** 서버 플레이어 인벤토리 36칸을 stacks 로 바꾸고 메뉴 전체를 다시 보낸다 (stateId 가 바뀐다). */
	static void sendInventory(TestServerContext server, List<ItemStack> stacks) {
		server.runOnServer(minecraftServer -> {
			var player = minecraftServer.getPlayerList().getPlayers().get(0);

			for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
				player.getInventory().setItem(slot, stacks.get(slot).copy());
			}

			player.inventoryMenu.sendAllDataToRemote();
		});
	}

	/** 서버 플레이어 인벤토리 36칸의 복사본. */
	static List<ItemStack> serverStacks(TestServerContext server) {
		return server.computeOnServer(minecraftServer -> inventoryStacks(minecraftServer.getPlayerList().getPlayers().get(0).getInventory()));
	}

	/** stacks(36칸)에서 열마다 rows[열] 줄을 같은 열의 핫바 칸과 바꾼 배치. rows 가 하나면 모든 열이 그 줄이고, 3 인 열은 그대로다. */
	static List<ItemStack> swappedStacks(List<ItemStack> stacks, int... rows) {
		List<ItemStack> layout = new ArrayList<>(stacks);

		for (int column = 0; column < 9; column++) {
			int row = rows[rows.length == 1 ? 0 : column];

			if (row != HotbarCycleModule.HOTBAR_ROW) {
				layout.set(column, stacks.get(cycleSlot(row, column)));
				layout.set(cycleSlot(row, column), stacks.get(column));
			}
		}

		return layout;
	}

	static int itemCount(List<ItemStack> stacks) {
		return stacks.stream().mapToInt(ItemStack::getCount).sum();
	}

	/** 클라이언트·서버 인벤토리 36칸이 모두 stacks 가 될 때까지 많아야 40틱 기다린 뒤 (개수·구성 요소까지) 같은지 본다. */
	static void checkStacksBothSides(ClientGameTestContext context, TestServerContext server, List<ItemStack> stacks, String when) {
		for (int tick = 0; tick < 40; tick++) {
			if (server.computeOnServer(minecraftServer -> sameStacks(minecraftServer.getPlayerList().getPlayers().get(0).getInventory(), stacks))
				&& context.computeOnClient(minecraft -> sameStacks(minecraft.player.getInventory(), stacks))) {
				return;
			}

			context.waitTick();
		}

		String serverDifferences = server.computeOnServer(minecraftServer -> stackDifferences(minecraftServer.getPlayerList().getPlayers().get(0).getInventory(), stacks));
		String clientDifferences = context.computeOnClient(minecraft -> stackDifferences(minecraft.player.getInventory(), stacks));
		throw new AssertionError(when + " 인벤토리가 기대와 다릅니다 (칸: 지금 ≠ 기대) 클라이언트 " + clientDifferences + ", 서버 " + serverDifferences);
	}

	/** inventory 가 stacks 와 다른 칸 ("칸: 지금 ≠ 기대"), 앞에서부터 많아야 여섯 개. */
	static String stackDifferences(Inventory inventory, List<ItemStack> stacks) {
		List<String> differences = new ArrayList<>();

		for (int slot = 0; slot < Inventory.INVENTORY_SIZE && differences.size() < 6; slot++) {
			if (!ItemStack.matches(inventory.getItem(slot), stacks.get(slot))) {
				differences.add(slot + ": " + inventory.getItem(slot) + " ≠ " + stacks.get(slot));
			}
		}

		return differences.toString();
	}

	/** 프리룩이 켜져 있는지(on)와 시점(camera)이 기대대로인지 본다. */
	static void checkFreelook(ClientGameTestContext context, boolean on, CameraType camera, String when) {
		boolean active = context.computeOnClient(minecraft -> Modules.FREELOOK.isActive());
		CameraType shown = cameraType(context);
		check(active == on && shown == camera, when + " 프리룩이 " + (on ? "켜져" : "꺼져") + " 있어야 합니다 (프리룩 " + active + ", 시점 " + shown + ")");
	}

	/** 토글 방식 프리룩이 지금처럼 누를 때 바뀐다: 누른 틱에 켜지고 떼도 켜진 채이며, 다시 누른 틱에 꺼지고 떼도 꺼진 채다. */
	static void checkFreelookTogglesOnPress(ClientGameTestContext context, TestInput input, CameraType camera, String when) {
		input.holdKey(CafeteriaClient.freelookKey);
		context.waitTick();
		checkFreelook(context, true, CameraType.THIRD_PERSON_BACK, when + " 토글 방식에서 키를 누른 틱에");
		input.releaseKey(CafeteriaClient.freelookKey);
		context.waitTick();
		checkFreelook(context, true, CameraType.THIRD_PERSON_BACK, when + " 토글 방식에서 키를 뗀 뒤에도");
		input.holdKey(CafeteriaClient.freelookKey);
		context.waitTick();
		checkFreelook(context, false, camera, when + " 토글 방식에서 다시 누른 틱에");
		input.releaseKey(CafeteriaClient.freelookKey);
		context.waitTick();
		checkFreelook(context, false, camera, when + " 토글 방식에서 다시 뗀 뒤에도");
	}

	/** 핫바 빠른 변경 검사 전의 게임 모드와 시점. 검사가 끝나면 되돌리고 확인한다. */
	record HotbarCycleStart(GameType mode, CameraType camera) {
	}

	/**
	 * 핫바 빠른 변경 검사 정리: 키를 떼고, 모듈을 끄고, 인벤토리를 비우고, 게임 모드를 되돌린다.
	 * 프리룩 키도 같은 왼쪽 Alt 라서 함께 눌려 있었다. 키를 떼면 프리룩이 끝나고 시점이 검사 전으로 돌아와야 한다.
	 * 인벤토리는 모듈이 마지막 묶음을 서버가 받아들였는지 다 확인한 뒤(40틱, 꺼져 있어도 확인한다)에 비운다. 확인하는 동안 인벤토리를 통째로 바꾸면
	 * (다음 검사의 처음 배치) 모듈이 그것을 서버가 묶음을 되돌린 것으로 보거나, 다음 검사의 묶음을 옛 배치에서부터 맞춰 보게 된다 (testHotbarCycleServerRevert).
	 */
	static void finishHotbarCycle(ClientGameTestContext context, TestInput input, TestServerContext server, HotbarCycleStart start) {
		input.releaseKey(CafeteriaClient.hotbarCycleKey);
		context.setScreen(() -> null);
		context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(false));
		context.waitFor(minecraft -> !Modules.HOTBAR_CYCLE.checking(), 100);
		server.runCommand("clear @a");

		if (start.mode() != GameType.SURVIVAL) {
			server.runCommand("gamemode " + start.mode().getName() + " @a");
		}

		context.waitFor(minecraft -> minecraft.player.getInventory().isEmpty() && minecraft.gameMode.getPlayerMode() == start.mode());
		context.waitTicks(3);
		check(context.computeOnClient(minecraft -> !Modules.FREELOOK.isActive() && minecraft.options.getCameraType() == start.camera()),
			"핫바 빠른 변경 키(왼쪽 Alt)를 뗐는데 프리룩이 끝나지 않았거나 시점이 돌아오지 않았습니다: " + cameraType(context));
		int[] rows = cycleRows(context);
		check(rows[0] == HotbarCycleModule.HOTBAR_ROW && rows[1] == HotbarCycleModule.HOTBAR_ROW, "검사를 마쳤는데 핫바가 제자리(3)가 아닙니다: " + Arrays.toString(rows));
	}

	/** 핫바 빠른 변경의 지금 줄과 가고 싶은 줄. */
	static int[] cycleRows(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> new int[] {Modules.HOTBAR_CYCLE.row(), Modules.HOTBAR_CYCLE.targetRow()});
	}

	/** 줄 row(0~2 인벤토리 위에서부터, 3 핫바)·열 column 의 인벤토리 칸 번호 (Inventory 기준: 핫바 0~8, 인벤토리 9~35). */
	static int cycleSlot(int row, int column) {
		return row == 3 ? column : 9 + 9 * row + column;
	}

	static int itemCount(Inventory inventory) {
		int count = 0;

		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			count += inventory.getItem(slot).getCount();
		}

		return count;
	}

	/** 인벤토리 36칸(핫바 0~8, 인벤토리 9~35)의 복사본. 나중에 칸마다 그대로인지 sameStacks 로 본다. */
	static List<ItemStack> inventoryStacks(Inventory inventory) {
		List<ItemStack> stacks = new ArrayList<>();

		for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
			stacks.add(inventory.getItem(slot).copy());
		}

		return stacks;
	}

	/** 인벤토리 36칸이 inventoryStacks 로 남긴 복사본과 칸마다 같은지 (개수·구성 요소까지). */
	static boolean sameStacks(Inventory inventory, List<ItemStack> stacks) {
		for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
			if (!ItemStack.matches(inventory.getItem(slot), stacks.get(slot))) {
				return false;
			}
		}

		return true;
	}

	/** 서버에서 플레이어 둘레 16칸 안의 바닥에 있는 물건 엔티티의 UUID. 전후를 비교해서 새로 떨어진 물건을 찾는다 (오래된 물건이 사라져도 걸리지 않는다). */
	static List<UUID> droppedItems(TestServerContext server) {
		return server.computeOnServer(minecraftServer -> {
			Entity player = minecraftServer.getPlayerList().getPlayers().get(0);
			return player.level().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(16.0)).stream().map(Entity::getUUID).toList();
		});
	}

	/**
	 * 줄들을 차례로 핫바와 바꾸는 클릭 (ClickRecorder 의 "메뉴:칸:버튼:종류"). 플레이어 인벤토리 메뉴(0)에서 줄 k 의 칸 9 + 9k + 열 을
	 * 같은 열의 핫바 칸(버튼 = 열)과 SWAP 한다.
	 */
	static List<String> swapClicks(int... rows) {
		List<String> clicks = new ArrayList<>();

		for (int row : rows) {
			for (int column = 0; column < 9; column++) {
				clicks.add("0:" + (9 + 9 * row + column) + ":" + column + ":SWAP");
			}
		}

		return clicks;
	}

	/**
	 * 키를 누르고 휠을 amount 만큼 돌린 뒤 그 틱이 끝나기 전에 떼서 줄을 바꾼다. 프리룩(같은 키)이 걸리지 않으므로 1인칭 그대로 찍힌다.
	 * 그 틱이 끝나면 줄이 row 여야 한다.
	 */
	static void flickHotbarRow(ClientGameTestContext context, TestInput input, double amount, int row) {
		input.holdKey(CafeteriaClient.hotbarCycleKey);
		input.scroll(amount);
		input.releaseKey(CafeteriaClient.hotbarCycleKey);
		context.waitTick();
		int[] rows = cycleRows(context);
		check(rows[0] == row && rows[1] == row, "키를 누르고 휠을 돌린 뒤 떼었는데 그 틱에 줄이 " + row + " 로 바뀌지 않았습니다 (지금 줄, 가고 싶은 줄): " + Arrays.toString(rows));
	}

	/** 핫바 둘레의 픽셀을 재는 동안 Cafeteria HUD 요소를 끈다. 켜져 있던 요소를 돌려주므로 다 재고 다시 켠다. */
	static List<HudElement> hideHudElements(ClientGameTestContext context) {
		List<HudElement> shown = context.computeOnClient(minecraft -> Modules.HUD.stream().filter(HudElement::isEnabled).toList());
		context.runOnClient(minecraft -> shown.forEach(element -> element.setEnabled(false)));
		return shown;
	}

	/** 핫바 column 번 칸의 물건 영역 {x, y, 너비, 높이} (GUI 좌표, Gui#renderItemHotbar 와 같은 계산). */
	static int[] slotBox(int[] screen, int column) {
		return new int[] {screen[0] / 2 - 88 + 20 * column, screen[1] - 19, 16, 16};
	}

	/** 줄 표시의 자리 {x, y, 너비, 높이}: 주 손 쪽 핫바 바깥, 오른쪽은 핫바에서 2px·왼쪽은 1px 띄운 3px 폭, 높이 15 (3×3 칸 넷, 1px 간격), 핫바 높이의 가운데. */
	static int[] indicatorBox(int[] screen, HumanoidArm mainArm) {
		return new int[] {mainArm == HumanoidArm.RIGHT ? screen[0] / 2 + 93 : screen[0] / 2 - 95, screen[1] - 19, 3, 15};
	}

	/** 핫바 둘레: 양옆의 보조손 칸·공격 표시기 자리와 핫바 위 14px (경험치 막대, 체력·배고픔의 아랫부분)까지. */
	static int[] hotbarSurroundings(int[] screen) {
		return new int[] {screen[0] / 2 - 125, screen[1] - 36, 250, 36};
	}

	/** 줄 표시의 네 칸(위에서부터 줄 0~3) 가운데 줄 row 칸의 한가운데는 흰색이고, 다른 세 칸은 그보다 어둡다. */
	static void checkIndicatorCells(ClientGameTestContext context, BufferedImage image, int[] box, int row, String when) {
		for (int cell = 0; cell < 4; cell++) {
			int[] color = colorAt(context, image, box[0] + 1.5, box[1] + 4 * cell + 1.5);

			if (cell == row) {
				check(color[0] >= 250 && color[1] >= 250 && color[2] >= 250, when + " 줄 표시의 지금 줄(" + row + ") 칸이 흰색이 아닙니다: " + Arrays.toString(color));
			} else {
				check(0.299 * color[0] + 0.587 * color[1] + 0.114 * color[2] < 200, when + " 줄 표시의 " + cell + "번 줄 칸이 지금 줄 칸만큼 밝습니다: " + Arrays.toString(color));
			}
		}
	}

	/** 토글 달리기 유지: 달리기가 토글이고 켜져 있으면 부활해도 켜진 채로 남는다. 모듈을 끄면 바닐라처럼 풀린다. */
	static void testKeepSprint(ClientGameTestContext context) {
		check(Modules.KEEP_SPRINT.isEnabled(), "토글 달리기 유지는 기본으로 켜져 있어야 합니다");
		boolean[] kept = context.computeOnClient(minecraft -> {
			minecraft.options.toggleSprint().set(true);
			KeyMapping sprint = minecraft.options.keySprint;
			KeyMapping.resetToggleKeys();
			sprint.setDown(true);
			boolean before = sprint.isDown();
			minecraft.player.respawn();
			boolean after = sprint.isDown();
			Modules.KEEP_SPRINT.setEnabled(false);
			minecraft.player.respawn();
			boolean vanilla = sprint.isDown();
			Modules.KEEP_SPRINT.setEnabled(true);
			KeyMapping.resetToggleKeys();
			minecraft.options.toggleSprint().set(false);
			return new boolean[] {before, after, vanilla};
		});
		check(kept[0], "달리기 토글이 켜지지 않았습니다");
		check(kept[1], "부활했는데 달리기 토글이 풀렸습니다");
		check(!kept[2], "모듈을 껐는데 부활해도 달리기 토글이 남았습니다");
		context.waitTicks(10);
	}

	/** 비 입자 줄이기: 0% 면 하나도, 100% 면 전부 만들고, 꺼져 있으면 그대로다. 빗줄기 숨기기는 설정을 켰을 때만. */
	static void testRain(ClientGameTestContext context) {
		check(Modules.RAIN.isEnabled() && !Modules.RAIN.hidesStreaks(), "비 입자 줄이기는 켜져 있고 빗줄기는 그대로여야 합니다");
		// 빗줄기: 위치로 정하므로 같은 칸은 늘 같은 결과이고, 50% 면 대략 절반만 남는다.
		long kept = java.util.stream.IntStream.range(0, 2000).filter(i -> Modules.RAIN.keepColumn(i % 50, i / 50)).count();
		check(kept > 800 && kept < 1200 && Modules.RAIN.keepColumn(7, 9) == Modules.RAIN.keepColumn(7, 9), "빗줄기 양 50% 가 절반쯤이 아닙니다: " + kept);
		context.runOnClient(minecraft -> Modules.RAIN.amount.set(0.0));
		check(java.util.stream.IntStream.range(0, 200).noneMatch(i -> Modules.RAIN.keepParticle()), "0% 인데 빗방울 입자를 만듭니다");
		context.runOnClient(minecraft -> Modules.RAIN.amount.set(100.0));
		check(java.util.stream.IntStream.range(0, 200).allMatch(i -> Modules.RAIN.keepParticle()), "100% 인데 빗방울 입자를 버립니다");
		context.runOnClient(minecraft -> {
			Modules.RAIN.amount.reset();
			Modules.RAIN.hideStreaks.set(true);
		});
		check(Modules.RAIN.hidesStreaks(), "빗줄기 숨기기를 켰는데 숨기지 않습니다");
		context.runOnClient(minecraft -> {
			Modules.RAIN.hideStreaks.reset();
			Modules.RAIN.setEnabled(false);
		});
		check(Modules.RAIN.keepParticle(), "꺼져 있는데 빗방울 입자를 버립니다");
		context.runOnClient(minecraft -> Modules.RAIN.setEnabled(true));
	}

	/** 낮은 화염: 불이 붙은 상태에서 켜기 전/후 화면을 남긴다. */
	static void testLowFire(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("effect give @a minecraft:fire_resistance 120 0 true");
		server.runCommand("execute at @a run setblock ~ ~ ~ minecraft:fire");
		context.waitFor(minecraft -> minecraft.player.isOnFire(), 200);
		context.waitTicks(5);
		context.takeScreenshot("fire-normal");
		context.runOnClient(minecraft -> {
			Modules.LOW_FIRE.setEnabled(true);
			Modules.LOW_FIRE.amount.set(100.0);
		});
		context.waitTicks(3);
		context.takeScreenshot("fire-low");
		check(near(Modules.LOW_FIRE.offset(), 0.5), "낮은 화염 100% 의 이동 거리가 다릅니다");
		context.runOnClient(minecraft -> Modules.LOW_FIRE.setEnabled(false));
		check(near(Modules.LOW_FIRE.offset(), 0.0), "낮은 화염을 껐는데 이동 거리가 남아 있습니다");
		server.runCommand("execute at @a run setblock ~ ~ ~ minecraft:air");
	}

	/**
	 * 카메라를 아주 조금(1픽셀) 돌렸다가 되돌린다. Sodium 은 카메라가 움직여야 그릴 청크 목록을 다시 만들어서,
	 * 가만히 선 채로 안개만 걷히면 안개 밖에 있던 청크가 바로 나타나지 않는다 (0.6.13 에서 확인).
	 * 화면을 닫은 뒤의 첫 이동은 바닐라가 무시해서 한쪽으로만 돌아갈 수도 있다. 벽 색이 고르므로 재는 값은 같다.
	 */
	static void nudgeCamera(ClientGameTestContext context, TestInput input) {
		input.moveCursor(1.0, 0.0);
		context.waitTicks(2);
		input.moveCursor(-1.0, 0.0);
		context.waitTicks(8);
	}

	/** 렌더 스레드에서 물어본 툴팁 그림. Shift 가 눌렸는지는 렌더 스레드에서만 읽힌다. */
	static Optional<TooltipComponent> tooltipImage(ClientGameTestContext context, ItemStack stack) {
		return context.computeOnClient(minecraft -> stack.getTooltipImage());
	}

	/** 툴팁 그림이 컨테이너 미리보기면 그 자료, 아니면 null. */
	static ContainerPreviewTooltip containerPreview(ClientGameTestContext context, ItemStack stack) {
		return tooltipImage(context, stack).orElse(null) instanceof ContainerPreviewTooltip preview ? preview : null;
	}

	static double zoomFactor(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> Modules.ZOOM.displayedFactor());
	}

	static float playerYaw(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> minecraft.player.getYRot());
	}

	static CameraType cameraType(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> minecraft.options.getCameraType());
	}
}
