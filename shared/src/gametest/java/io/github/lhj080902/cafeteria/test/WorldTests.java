package io.github.lhj080902.cafeteria.test;

import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.gui.ContainerPreviewTooltip;
import io.github.lhj080902.cafeteria.hud.ClickTracker;
import io.github.lhj080902.cafeteria.hud.CombatTracker;
import io.github.lhj080902.cafeteria.hud.HudElement;
import io.github.lhj080902.cafeteria.module.HotbarCycleModule;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import io.github.lhj080902.cafeteria.compat.Game;
import io.github.lhj080902.cafeteria.compat.Keys;

import static io.github.lhj080902.cafeteria.test.Checks.*;
import static io.github.lhj080902.cafeteria.test.PairHelpers.*;
import static io.github.lhj080902.cafeteria.test.TreeHelpers.*;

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
		context.runOnClient(minecraft -> {
			Modules.HITBOX.setEnabled(true);
			checkHitboxTargets(minecraft.level);
		});
	}

	/** 장식과 클릭 상자(3D 리소스팩 서버에 수백 개씩 있다)에는 히트박스를 그리지 않고, 때릴 수 있는 것에는 그대로 그린다. */
	private static void checkHitboxTargets(Level level) {
		List<Entity> decorations = List.of(
				new Interaction(entityType("interaction"), level),
				new Display.ItemDisplay(entityType("item_display"), level),
				new Display.BlockDisplay(entityType("block_display"), level),
				new Display.TextDisplay(entityType("text_display"), level),
				new Marker(entityType("marker"), level));
		ArmorStand stand = new ArmorStand(entityType("armor_stand"), level);
		ItemEntity item = new ItemEntity(entityType("item"), level);

		for (String target : new String[] {"all", "living", "players"}) {
			Modules.HITBOX.target.set(target);

			for (Entity entity : decorations) {
				check(!Modules.HITBOX.shouldRender(entity), "대상이 " + target + " 일 때 장식에 히트박스를 그립니다: " + entity.getType());
			}

			check(Modules.HITBOX.shouldRender(stand) == !target.equals("players"), "대상이 " + target + " 일 때 갑옷 거치대의 히트박스가 틀립니다");
			check(Modules.HITBOX.shouldRender(item) == target.equals("all"), "대상이 " + target + " 일 때 떨어진 아이템의 히트박스가 틀립니다");
		}

		Modules.HITBOX.target.set("all");
		stand.setBoundingBox(new AABB(0.0, 0.0, 0.0, 0.0, 0.0, 0.0));
		check(!Modules.HITBOX.shouldRender(stand), "크기가 없는 상자(marker 갑옷 거치대)에 히트박스를 그립니다");

		// "장식 제외"를 끄면 예전처럼 모두 그린다.
		check(Modules.HITBOX.skipDecorations.get(), "\"장식 제외\"는 기본으로 켜져 있어야 합니다");
		Modules.HITBOX.skipDecorations.set(false);
		check(Modules.HITBOX.shouldRender(stand) && decorations.stream().allMatch(Modules.HITBOX::shouldRender), "\"장식 제외\"를 껐는데 장식에 히트박스를 그리지 않습니다");
		Modules.HITBOX.skipDecorations.reset();
	}

	/** 엔티티 종류의 상수가 판마다 다른 클래스에 있어서(26.x 는 EntityTypes) 이름으로 찾는다. */
	@SuppressWarnings("unchecked")
	private static <T extends Entity> EntityType<T> entityType(String name) {
		for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
			if (type.getDescriptionId().equals("entity.minecraft." + name)) {
				return (EntityType<T>) type;
			}
		}

		throw new AssertionError("엔티티 종류가 없습니다: " + name);
	}

	static void testZoom(ClientGameTestContext context, TestInput input) {
		check(near(zoomFactor(context), 1.0), "줌 키를 누르기 전에는 배율이 1이어야 합니다");
		check(Modules.ZOOM.speed.get() == 3.0, "줌 전환 속도의 기본은 3 이어야 합니다");
		int slot = selectedSlot(context);

		input.holdKey(CafeteriaClient.zoomKey);
		context.waitTicks(20);
		double zoomed = zoomFactor(context);
		check(near(zoomed, Modules.ZOOM.factor.get()), "줌 배율이 설정값(4배)과 다릅니다: " + zoomed);
		context.takeScreenshot("zoom-4x");

		// 줌 중 감도 낮춤: 다른 모드가 바닐라 마우스 처리를 거치지 않고 캐릭터를 직접 돌려도(Entity#turn) 배율만큼 덜 돈다.
		float[] turned = context.computeOnClient(minecraft -> {
			float before = minecraft.player.getYRot();
			minecraft.player.turn(100.0, 0.0);
			float after = minecraft.player.getYRot();
			minecraft.player.setYRot(before);
			minecraft.player.yRotO = before;
			return new float[] {after - before, (float) Modules.ZOOM.displayedFactor()};
		});
		check(Math.abs(turned[0] - 15.0F / turned[1]) < 0.5F, "줌 중에 직접 돌린 회전이 배율만큼 줄지 않았습니다: " + turned[0] + " (배율 " + turned[1] + ")");

		input.scroll(1.0);
		input.scroll(1.0);
		context.waitTicks(20);
		double scrolled = zoomFactor(context);
		check(scrolled > zoomed + 0.5, "줌 중 휠을 굴려도 배율이 늘지 않았습니다: " + scrolled);
		check(selectedSlot(context) == slot, "줌 중 휠이 핫바 슬롯을 바꿨습니다");
		context.takeScreenshot("zoom-scrolled");

		input.releaseKey(CafeteriaClient.zoomKey);
		context.waitTicks(20);
		check(near(zoomFactor(context), 1.0), "줌 키를 떼도 배율이 1로 돌아오지 않았습니다");

		input.scroll(-1.0);
		context.waitTicks(2);
		check(selectedSlot(context) != slot, "줌이 아닐 때는 휠이 평소처럼 핫바 슬롯을 바꿔야 합니다");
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

	/**
	 * 핫바 빠른 변경: 키(기본 왼쪽 Alt)를 누른 채 휠 한 칸마다 핫바가 위·아래 줄로 옮겨 간다 (그 줄과 핫바의 물건만 서로 바뀐다).
	 * 서바이벌에서 실제 입력(키 누름·휠)으로 돌리고, 클라이언트와 서버의 인벤토리, 선택 칸, 서버로 보낸 클릭을 본다 (cycleHotbar).
	 */
	static void testHotbarCycle(ClientGameTestContext context, TestInput input, TestServerContext server) {
		check(!new HotbarCycleModule().isEnabled(), "핫바 빠른 변경은 기본으로 꺼져 있어야 합니다");
		check(CafeteriaClient.hotbarCycleKey.getDefaultKey().equals(Keys.keyboard(Keys.LEFT_ALT)),
			"핫바 빠른 변경 키의 기본은 왼쪽 Alt 여야 합니다: " + CafeteriaClient.hotbarCycleKey.getDefaultKey().getName());
		HotbarCycleStart start = startHotbarCycle(context, server);
		context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(true));
		input.holdKey(CafeteriaClient.hotbarCycleKey);
		context.waitTick();

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			// 위 1칸: 핫바가 줄 2 로 간다. 핫바 = 포션, 줄 2 = 칼, 줄 0·1 그대로 (줄 2 를 핫바와 바꾼다).
			cycleHotbar(context, input, server, clicks, 1, 2, new int[] {0, 1, 3, 2}, 2);
			context.takeScreenshot("hotbar-cycle-row-2");
			// 위 2칸 더 (한 틱에): 줄 0. 핫바 = 돌, 줄 0 = 칼, 줄 1·2 는 처음 그대로 (줄 2 를 되돌리고 줄 0 을 바꾼다).
			cycleHotbar(context, input, server, clicks, 2, 0, new int[] {3, 1, 2, 0}, 2, 0);
			// 위 1칸: 맨 위에서 넘어가 제자리(3). 처음 배치와 같다.
			cycleHotbar(context, input, server, clicks, 1, 3, new int[] {0, 1, 2, 3}, 0);
			// 아래 1칸: 제자리에서 아래로 넘어가 줄 0.
			cycleHotbar(context, input, server, clicks, -1, 0, new int[] {3, 1, 2, 0}, 0);
			// 위 1칸: 다시 제자리.
			cycleHotbar(context, input, server, clicks, 1, 3, new int[] {0, 1, 2, 3}, 0);
		}

		finishHotbarCycle(context, input, server, start);
	}

	/**
	 * 한 틱에 휠을 위로 5칸: 그 틱 끝의 클릭은 한 묶음(지금 줄 3 → 가고 싶은 줄 2, 9번)뿐이고 다음 틱으로 이어지지 않는다.
	 * 마지막 줄은 5칸 넘어간 2 (3→2→1→0→3→2)라서 배치는 위 1칸과 같고, 물건 개수 합은 그대로다.
	 */
	static void testHotbarCycleFastScroll(ClientGameTestContext context, TestInput input, TestServerContext server) {
		HotbarCycleStart start = startHotbarCycle(context, server);
		context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(true));
		input.holdKey(CafeteriaClient.hotbarCycleKey);
		context.waitTick();

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			cycleHotbar(context, input, server, clicks, 5, 2, new int[] {0, 1, 3, 2}, 2);
			context.waitTicks(5);
			List<String> later = clicks.take();
			int row = context.computeOnClient(minecraft -> Modules.HOTBAR_CYCLE.row());
			check(later.isEmpty() && row == 2, "빨리 돌린 휠의 클릭이 다음 틱에도 이어졌습니다: 줄 " + row + ", 클릭 " + later);
			// 처음 배치의 물건 개수: 돌 1~9개(45) + 화살 1~9개(45) + 포션 9 + 칼 9 = 108.
			int clientCount = context.computeOnClient(minecraft -> itemCount(minecraft.player.getInventory()));
			int serverCount = server.computeOnServer(minecraftServer -> itemCount(minecraftServer.getPlayerList().getPlayers().get(0).getInventory()));
			check(clientCount == 108 && serverCount == 108, "휠을 빨리 돌렸더니 물건 개수가 달라졌습니다: 클라이언트 " + clientCount + ", 서버 " + serverCount + " (기대 108)");
			// 아래 1칸: 제자리로 (줄 2 를 되돌린다).
			cycleHotbar(context, input, server, clicks, -1, 3, new int[] {0, 1, 2, 3}, 2);
		}

		finishHotbarCycle(context, input, server, start);
	}

	/**
	 * 휠을 돌린 같은 틱에 인벤토리 화면이 열리면 그 틱 끝에 클릭하지 않고, 가고 싶은 줄을 지금 줄로 되돌린다.
	 * 인벤토리는 실제 인벤토리 키로 연다 (그 틱의 키 처리가 화면을 연 다음에 모듈의 틱이 돈다). 화면을 닫은 뒤에도 되살아나지 않는다.
	 */
	static void testHotbarCycleCancelled(ClientGameTestContext context, TestInput input, TestServerContext server) {
		HotbarCycleStart start = startHotbarCycle(context, server);
		context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(true));
		input.holdKey(CafeteriaClient.hotbarCycleKey);
		context.waitTick();
		int slot = selectedSlot(context);
		long switched = context.computeOnClient(minecraft -> Modules.HOTBAR_CYCLE.switchedAtMillis());

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			input.scroll(1.0);
			int[] picked = cycleRows(context);
			check(picked[0] == 3 && picked[1] == 2, "키를 누른 채 휠을 돌렸는데 가고 싶은 줄만 2 로 바뀌지 않았습니다 (지금 줄, 가고 싶은 줄): " + Arrays.toString(picked));
			// 같은 틱에 인벤토리 키를 누른다 (pressKey 가 그 틱을 보낸다).
			input.pressKey(options -> options.keyInventory);
			check(context.computeOnClient(minecraft -> Game.screen() instanceof InventoryScreen), "인벤토리 키를 눌렀는데 그 틱에 인벤토리가 열리지 않았습니다");
			int[] cancelled = cycleRows(context);
			check(cancelled[0] == 3 && cancelled[1] == 3, "휠을 돌린 틱에 인벤토리를 열었는데 가고 싶은 줄이 지금 줄로 돌아오지 않았습니다: " + Arrays.toString(cancelled));
			int[] shown = clientLayout(context);
			check(Arrays.equals(shown, new int[] {0, 1, 2, 3}), "휠을 돌린 틱에 인벤토리를 열었는데 핫바가 바뀌었습니다: " + Arrays.toString(shown));

			// 인벤토리를 닫고 키를 누른 채로 있어도 되돌린 줄로 다시 가지 않는다.
			context.setScreen(() -> null);
			context.waitTicks(5);
			checkHotbarCycleUnchanged(context, server, clicks, "휠을 돌린 틱에 인벤토리를 열었다가 닫았는데");
			check(selectedSlot(context) == slot, "휠을 돌린 틱에 인벤토리를 열었는데 핫바 선택 칸이 바뀌었습니다: " + slot + " → " + selectedSlot(context));
			check(context.computeOnClient(minecraft -> Modules.HOTBAR_CYCLE.switchedAtMillis()) == switched, "줄을 바꾸지 않았는데 바뀐 시각이 달라졌습니다");
		}

		finishHotbarCycle(context, input, server, start);
	}

	/**
	 * 모듈이 켜져 있어도 키를 누르지 않았으면 휠은 바닐라처럼 선택 칸을 옮기고, 줄은 3 그대로이며 클릭을 보내지 않는다.
	 * 키는 휠을 가져갈 때(onScroll)만 보고 틱 끝의 클릭 때는 보지 않으므로, 키를 보는 곳은 이 검사가 지킨다.
	 */
	static void testHotbarCycleNeedsKey(ClientGameTestContext context, TestInput input, TestServerContext server) {
		HotbarCycleStart start = startHotbarCycle(context, server);
		context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(true));
		context.waitTick();
		int slot = selectedSlot(context);
		int moved;

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			input.scroll(1.0);
			context.waitTicks(3);
			moved = selectedSlot(context);
			check(moved == (slot + 8) % 9, "모듈이 켜져 있어도 키를 누르지 않았으면 휠이 바닐라처럼 선택 칸을 옮겨야 합니다: " + slot + " → " + moved);
			checkHotbarCycleUnchanged(context, server, clicks, "모듈은 켜져 있지만 키를 누르지 않았는데");
			input.scroll(-1.0);
			context.waitTicks(2);
			check(selectedSlot(context) == slot, "키 없이 휠을 아래로 돌렸는데 선택 칸이 돌아오지 않았습니다: " + selectedSlot(context));
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 핫바 빠른 변경 — 키 없이 돌린 휠은 바닐라대로 (선택 칸 {} → {}, 줄 3, 클릭 없음)", slot, moved);
		finishHotbarCycle(context, input, server, start);
	}

	/**
	 * 키를 누르고 휠을 한 번 튕긴 뒤 그 틱이 끝나기 전에 키를 떼도 (PvP 에서 빠르게 누르고 떼기) 그 틱 끝에 줄을 바꾼다.
	 * 휠을 가져갔으면(선택 칸은 이미 막았다) 클릭 때 키를 다시 보지 않는다. 줄 2 로 가고 클릭은 줄 2 의 SWAP 9번이다.
	 */
	static void testHotbarCycleKeyReleasedSameTick(ClientGameTestContext context, TestInput input, TestServerContext server) {
		HotbarCycleStart start = startHotbarCycle(context, server);
		context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(true));
		input.holdKey(CafeteriaClient.hotbarCycleKey);
		context.waitTick();

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			cycleHotbar(context, input, server, clicks, () -> input.releaseKey(CafeteriaClient.hotbarCycleKey), 1, 2, new int[] {0, 1, 3, 2}, 2);
			// 다시 누르고 아래 1칸으로 제자리.
			input.holdKey(CafeteriaClient.hotbarCycleKey);
			context.waitTick();
			cycleHotbar(context, input, server, clicks, -1, 3, new int[] {0, 1, 2, 3}, 2);
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 핫바 빠른 변경 — 휠을 돌린 틱에 키를 떼도 줄을 바꿈 (줄 2, SWAP 9번)");
		finishHotbarCycle(context, input, server, start);
	}

	/**
	 * 터치패드처럼 한 칸이 안 되는 휠 값은 모았다가 한 칸이 될 때 센다: 키를 누른 채 0.5 를 두 번 돌리면 줄이 꼭 한 번 바뀐다.
	 * 첫 0.5 뒤에는 줄·배치·선택 칸이 그대로이고 클릭도 없다 (휠은 가져간다). 둘째 0.5 뒤에 줄 2 로 가고, 클릭은 줄 2 의 SWAP 9번 한 묶음이다.
	 */
	static void testHotbarCycleTrackpad(ClientGameTestContext context, TestInput input, TestServerContext server) {
		HotbarCycleStart start = startHotbarCycle(context, server);
		context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(true));
		input.holdKey(CafeteriaClient.hotbarCycleKey);
		context.waitTick();
		int slot = selectedSlot(context);

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			input.scroll(0.5);
			context.waitTicks(3);
			checkHotbarCycleUnchanged(context, server, clicks, "휠을 반 칸(0.5)만 돌렸는데");
			check(selectedSlot(context) == slot, "키를 누른 채 휠을 반 칸 돌렸는데 핫바 선택 칸이 움직였습니다: " + slot + " → " + selectedSlot(context));
			// 둘째 반 칸: 모은 값이 한 칸이 되어 줄 2 로 간다.
			cycleHotbarWith(context, server, clicks, "휠 반 칸 두 번째", () -> input.scroll(0.5), true, 2, new int[] {0, 1, 3, 2}, 2);
			// 아래 1칸: 제자리로.
			cycleHotbar(context, input, server, clicks, -1, 3, new int[] {0, 1, 2, 3}, 2);
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 핫바 빠른 변경 — 휠 반 칸 두 번에 줄이 한 번 바뀜 (줄 2, SWAP 9번)");
		finishHotbarCycle(context, input, server, start);
	}

	/**
	 * 키를 누른 채 숫자 키 1~4 를 누르면 그 번호의 핫바로 곧장 간다: 1 은 제자리(줄 3), 2 는 바로 위(줄 2), 3 은 줄 1, 4 는 맨 윗줄(줄 0).
	 * 번호는 자리의 이름이고 지금 줄에서부터 세지 않는다. 이미 2번이면 2 를 눌러도 그대로이고, 휠을 오르내린 뒤에도, 한 틱에 휠과 숫자가 섞여도 같다.
	 * 줄을 바꾼 숫자 키는 바닐라에 가지 않는다 (선택 칸이 그대로다: cycleHotbarWith). 선택 칸이 움직이면 알아볼 수 있게 일곱째 칸을 골라 두고 한다.
	 */
	static void testHotbarCycleNumbers(ClientGameTestContext context, TestInput input, TestServerContext server) {
		HotbarCycleStart start = startHotbarCycle(context, server);
		int slot = selectedSlot(context);
		input.pressKey(options -> options.keyHotbarSlots[6]);
		check(selectedSlot(context) == 6, "숫자 7 로 일곱째 칸을 고르지 못했습니다 (이 검사의 전제): " + selectedSlot(context));
		context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(true));
		input.holdKey(CafeteriaClient.hotbarCycleKey);
		context.waitTick();

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			cycleHotbarWith(context, server, clicks, "숫자 2", () -> tapHotbarNumber(input, 2), true, 2, new int[] {0, 1, 3, 2}, 2);
			context.takeScreenshot("hotbar-cycle-number-2");
			checkHotbarNumberStays(context, input, server, clicks, 2, 2, new int[] {0, 1, 3, 2}, "이미 2번인데");

			// 휠을 오르내려 2번으로 돌아왔어도 2 는 2번이다: 위 2칸(줄 0), 아래 1칸(줄 1), 아래 1칸(줄 2).
			cycleHotbar(context, input, server, clicks, 2, 0, new int[] {3, 1, 2, 0}, 2, 0);
			cycleHotbar(context, input, server, clicks, -1, 1, new int[] {0, 3, 2, 1}, 0, 1);
			cycleHotbar(context, input, server, clicks, -1, 2, new int[] {0, 1, 3, 2}, 1, 2);
			checkHotbarNumberStays(context, input, server, clicks, 2, 2, new int[] {0, 1, 3, 2}, "휠을 오르내려 2번에 있는데");

			// 몇 줄을 건너뛰어도 한 묶음으로 곧장 간다.
			cycleHotbarWith(context, server, clicks, "숫자 4", () -> tapHotbarNumber(input, 4), true, 0, new int[] {3, 1, 2, 0}, 2, 0);
			cycleHotbarWith(context, server, clicks, "숫자 3", () -> tapHotbarNumber(input, 3), false, 1, new int[] {0, 3, 2, 1}, 0, 1);
			cycleHotbarWith(context, server, clicks, "숫자 1", () -> tapHotbarNumber(input, 1), false, 3, new int[] {0, 1, 2, 3}, 1);
			checkHotbarNumberStays(context, input, server, clicks, 1, 3, new int[] {0, 1, 2, 3}, "이미 1번인데");

			// 한 틱 안에 섞여도 숫자는 휠이 옮긴 줄에서부터 세지 않는다. 숫자 다음에 돌린 휠은 그 번호에서부터 센다.
			cycleHotbarWith(context, server, clicks, "휠 위 1칸과 숫자 2", () -> {
				input.scroll(1.0);
				tapHotbarNumber(input, 2);
			}, true, 2, new int[] {0, 1, 3, 2}, 2);
			cycleHotbarWith(context, server, clicks, "숫자 1 과 숫자 4", () -> {
				tapHotbarNumber(input, 1);
				tapHotbarNumber(input, 4);
			}, true, 0, new int[] {3, 1, 2, 0}, 2, 0);
			cycleHotbarWith(context, server, clicks, "숫자 1 과 휠 위 1칸", () -> {
				tapHotbarNumber(input, 1);
				input.scroll(1.0);
			}, false, 2, new int[] {0, 1, 3, 2}, 0, 2);

			// 터치패드로 모으던 반 칸은 숫자를 누르면 버린다: 반 칸, 숫자 1, 반 칸이면 1번에 머문다.
			cycleHotbarWith(context, server, clicks, "휠 반 칸과 숫자 1 과 휠 반 칸", () -> {
				input.scroll(0.5);
				tapHotbarNumber(input, 1);
				input.scroll(0.5);
			}, false, 3, new int[] {0, 1, 2, 3}, 2);
		}

		input.releaseKey(CafeteriaClient.hotbarCycleKey);
		context.waitTick();
		input.pressKey(options -> options.keyHotbarSlots[slot]);
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 핫바 빠른 변경 — 숫자 1~4 는 늘 그 번호의 핫바로 감 (이미 그 번호면 그대로, 휠과 섞여도 같음)");
		finishHotbarCycle(context, input, server, start);
	}

	/**
	 * 숫자 키가 바닐라 그대로인 때: 키를 누르지 않았거나, 모듈이 꺼져 있거나, 5 부터의 숫자이거나, 핫바 빠른 변경의 키 자체가 그 숫자일 때는 그 칸을 고르고 줄은 그대로다.
	 * 줄을 바꾼 숫자 키를 누르고 있으면 되풀이해서 들어오는 입력은 키(Alt)를 먼저 떼어도 바닐라에 가지 않는다 (가면 줄을 바꾼 뒤에 칸까지 바뀐다). 떼었다 다시 누르면 칸을 고른다.
	 */
	static void testHotbarCycleNumberKeysVanilla(ClientGameTestContext context, TestInput input, TestServerContext server) {
		HotbarCycleStart start = startHotbarCycle(context, server);
		int slot = selectedSlot(context);

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			input.holdKey(CafeteriaClient.hotbarCycleKey);
			input.pressKey(options -> options.keyHotbarSlots[1]);
			check(selectedSlot(context) == 1, "모듈이 꺼져 있는데 키를 누른 채 누른 숫자 2 가 둘째 칸을 고르지 않았습니다: " + selectedSlot(context));
			checkHotbarCycleUnchanged(context, server, clicks, "모듈이 꺼져 있을 때 숫자 2 를 눌렀는데");

			context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(true));
			input.pressKey(options -> options.keyHotbarSlots[4]);
			check(selectedSlot(context) == 4, "키를 누른 채 누른 숫자 5 가 다섯째 칸을 고르지 않았습니다: " + selectedSlot(context));
			checkHotbarCycleUnchanged(context, server, clicks, "키를 누른 채 숫자 5 를 눌렀는데");
			input.releaseKey(CafeteriaClient.hotbarCycleKey);
			context.waitTick();

			input.pressKey(options -> options.keyHotbarSlots[2]);
			check(selectedSlot(context) == 2, "키를 누르지 않고 누른 숫자 3 이 셋째 칸을 고르지 않았습니다: " + selectedSlot(context));
			checkHotbarCycleUnchanged(context, server, clicks, "키를 누르지 않고 숫자 3 을 눌렀는데");

			// 줄을 바꾼 숫자 키를 계속 누르고 있고 키(Alt)만 먼저 뗀다.
			int number = context.computeOnClient(minecraft -> Keys.bound(minecraft.options.keyHotbarSlots[1]).getValue());
			input.holdKey(CafeteriaClient.hotbarCycleKey);
			context.waitTick();
			input.holdKey(options -> options.keyHotbarSlots[1]);
			repeatKey(context, number);
			context.waitTick();
			input.releaseKey(CafeteriaClient.hotbarCycleKey);
			context.waitTick();
			repeatKey(context, number);
			context.waitTicks(2);
			int[] rows = cycleRows(context);
			check(rows[0] == 2 && rows[1] == 2 && selectedSlot(context) == 2,
				"줄을 바꾼 숫자 2 를 누르고 있는 동안 되풀이된 입력이 줄이나 선택 칸을 바꿨습니다: 줄 " + Arrays.toString(rows) + " (기대 2), 선택 칸 " + selectedSlot(context) + " (기대 2)");
			input.releaseKey(options -> options.keyHotbarSlots[1]);
			input.pressKey(options -> options.keyHotbarSlots[1]);
			check(selectedSlot(context) == 1, "줄을 바꾼 숫자 2 를 떼고 다시 눌렀는데 둘째 칸을 고르지 않았습니다: " + selectedSlot(context));
			flickHotbarRow(context, input, -1.0, 3);
			clicks.take();

			// 핫바 빠른 변경의 키를 숫자 2 로 정했으면 2 를 누르는 것은 그 키를 누르는 것이다.
			InputConstants.Key cycleKey = context.computeOnClient(minecraft -> Keys.bound(CafeteriaClient.hotbarCycleKey));
			context.runOnClient(minecraft -> {
				CafeteriaClient.hotbarCycleKey.setKey(Keys.bound(minecraft.options.keyHotbarSlots[1]));
				KeyMapping.resetMapping();
			});

			try {
				input.pressKey(options -> options.keyHotbarSlots[1]);
				context.waitTicks(2);
				rows = cycleRows(context);
				check(rows[0] == 3 && rows[1] == 3 && clicks.take().isEmpty(), "핫바 빠른 변경의 키로 정한 숫자 2 를 눌렀는데 줄을 바꿨습니다: " + Arrays.toString(rows));
			} finally {
				context.runOnClient(minecraft -> {
					CafeteriaClient.hotbarCycleKey.setKey(cycleKey);
					KeyMapping.resetMapping();
				});
			}
		}

		input.pressKey(options -> options.keyHotbarSlots[slot]);
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 핫바 빠른 변경 — 키 없이 누른 숫자, 5 부터의 숫자, 모듈이 꺼져 있을 때의 숫자는 바닐라대로 칸을 고름");
		finishHotbarCycle(context, input, server, start);
	}

	/**
	 * 숫자로 고른 번호는 서버가 줄 바꾸기를 되돌려도 그 번호다 (서버가 되돌리는 것은 testHotbarCycleTransientPrefix 처럼 흉내 낸다).
	 *  1) 서버가 숫자 2 의 묶음을 모두 되돌렸고, 모듈이 그것을 확인하는 동안 2 를 다시 누른다 → 확인이 끝나면 2번으로 다시 간다 (휠처럼 "이미 2번" 으로 보고 버리지 않는다).
	 *  2) 서버가 앞의 5번만 받아서 열마다 줄이 다르다 → 2 를 누르면 어긋난 네 열만 바꿔서 모두 2번이 된다.
	 *  3) 확인하는 동안 2 를 누르고 인벤토리를 열면 휠처럼 취소된다.
	 * 그리고 키가 같은 토글 방식 프리룩은, 휠로 줄을 바꾼 누름처럼, 숫자로 줄을 바꾼 누름에서도 바뀌지 않는다.
	 */
	static void testHotbarCycleNumberAfterRevert(ClientGameTestContext context, TestInput input, TestServerContext server) {
		HotbarCycleStart start = startHotbarCycle(context, server);
		context.runOnClient(minecraft -> {
			Modules.HOTBAR_CYCLE.setEnabled(true);
			Modules.FREELOOK.mode.set("toggle");
		});

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			List<ItemStack> home = serverStacks(server);
			List<ItemStack> full = swappedStacks(home, 2);
			flickHotbarNumber(context, input, 2);
			checkFreelook(context, false, start.camera(), "토글 방식에서 키를 누른 채 숫자로 줄을 바꾸고 뗐는데");
			checkStacksBothSides(context, server, full, "1) 숫자 2 뒤");
			check(clicks.take().equals(swapClicks(2)), "1) 숫자 2 에 보낸 클릭이 줄 2 묶음(9번)이 아닙니다");
			sendInventory(server, home);
			context.waitFor(minecraft -> sameStacks(minecraft.player.getInventory(), home));
			// 다음 틱의 모듈이 되돌아온 배치를 처음 본다. 3틱과 150 ms 동안 그대로인지 확인하는 중에 다시 누른다.
			context.waitTick();
			flickHotbarNumber(context, input, 2);
			check(clicks.take().isEmpty(), "1) 되돌아온 배치를 확인하는 동안 묶음을 보냈습니다");
			checkStacksBothSides(context, server, full, "1) 서버가 되돌린 뒤 숫자 2 를 다시 누르고 확인이 끝난 뒤");
			int[] rows = cycleRows(context);
			check(rows[0] == 2 && rows[1] == 2, "1) 서버가 되돌린 뒤 숫자 2 를 다시 눌렀는데 줄이 2 가 아닙니다 (지금 줄, 가고 싶은 줄): " + Arrays.toString(rows));
			check(clicks.take().equals(swapClicks(2)), "1) 서버가 되돌린 뒤 다시 누른 숫자 2 에 보낸 클릭이 줄 2 묶음(9번)이 아닙니다");

			// 2) 앞의 5번만 받은 배치가 남는다.
			context.waitFor(minecraft -> !Modules.HOTBAR_CYCLE.checking(), 100);
			flickHotbarNumber(context, input, 1);
			checkStacksBothSides(context, server, home, "2) 숫자 1 뒤");
			context.waitFor(minecraft -> !Modules.HOTBAR_CYCLE.checking(), 100);
			flickHotbarNumber(context, input, 2);
			checkStacksBothSides(context, server, full, "2) 숫자 2 뒤");
			List<ItemStack> prefix = swappedStacks(home, 2, 2, 2, 2, 2, 3, 3, 3, 3);
			sendInventory(server, prefix);
			context.waitFor(minecraft -> sameStacks(minecraft.player.getInventory(), prefix));
			context.waitFor(minecraft -> !Modules.HOTBAR_CYCLE.checking(), 100);
			checkStacksBothSides(context, server, prefix, "2) 서버가 뒤의 네 번을 되돌린 뒤");
			clicks.take();
			flickHotbarNumber(context, input, 2);
			checkStacksBothSides(context, server, full, "2) 열마다 줄이 다를 때 숫자 2 뒤");
			List<String> sent = clicks.take();
			check(sent.equals(swapClicks(2).subList(5, 9)), "2) 열마다 줄이 다를 때 숫자 2 에 보낸 클릭이 어긋난 네 열이 아닙니다: " + sent);

			// 3) 되돌아온 배치를 확인하는 동안 숫자를 누르고 인벤토리를 열었다 닫는다.
			context.waitFor(minecraft -> !Modules.HOTBAR_CYCLE.checking(), 100);
			flickHotbarNumber(context, input, 1);
			checkStacksBothSides(context, server, home, "3) 숫자 1 뒤");
			context.waitFor(minecraft -> !Modules.HOTBAR_CYCLE.checking(), 100);
			flickHotbarNumber(context, input, 2);
			checkStacksBothSides(context, server, full, "3) 숫자 2 뒤");
			clicks.take();
			sendInventory(server, home);
			context.waitFor(minecraft -> sameStacks(minecraft.player.getInventory(), home));
			context.waitTick();
			input.holdKey(CafeteriaClient.hotbarCycleKey);
			tapHotbarNumber(input, 2);
			input.releaseKey(CafeteriaClient.hotbarCycleKey);
			input.pressKey(options -> options.keyInventory);
			check(context.computeOnClient(minecraft -> Game.screen() instanceof InventoryScreen), "3) 인벤토리 키를 눌렀는데 그 틱에 인벤토리가 열리지 않았습니다");
			context.setScreen(() -> null);
			context.waitFor(minecraft -> !Modules.HOTBAR_CYCLE.checking(), 100);
			context.waitTicks(3);
			checkHotbarCycleUnchanged(context, server, clicks, "3) 확인하는 동안 숫자 2 를 누르고 인벤토리를 열었다 닫았는데");
		} finally {
			context.runOnClient(minecraft -> Modules.FREELOOK.mode.set("hold"));
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 핫바 빠른 변경 — 서버가 되돌리거나 앞부분만 받아도 숫자로 고른 번호로 감 (화면을 열면 취소), 토글 방식 프리룩은 그대로");
		finishHotbarCycle(context, input, server, start);
	}

	/** 핫바 번호 number 의 숫자 키를 눌렀다 뗀다 (틱은 보내지 않는다). */
	static void tapHotbarNumber(TestInput input, int number) {
		input.holdKey(options -> options.keyHotbarSlots[number - 1]);
		input.releaseKey(options -> options.keyHotbarSlots[number - 1]);
	}

	/** 키를 누르고 숫자 키를 누른 뒤 그 틱이 끝나기 전에 둘 다 떼고 그 틱을 보낸다 (flickHotbarRow 처럼). */
	static void flickHotbarNumber(ClientGameTestContext context, TestInput input, int number) {
		input.holdKey(CafeteriaClient.hotbarCycleKey);
		tapHotbarNumber(input, number);
		input.releaseKey(CafeteriaClient.hotbarCycleKey);
		context.waitTick();
	}

	/** 이미 그 번호의 핫바일 때 숫자 키를 누르면: 줄·배치·선택 칸이 그대로이고 클릭을 보내지 않는다. 지금 몇 번인지 보이게 줄 표시만 다시 뜬다. */
	static void checkHotbarNumberStays(ClientGameTestContext context, TestInput input, TestServerContext server, ClickRecorder clicks, int number, int row, int[] layout, String when) {
		int slot = selectedSlot(context);
		long before = context.computeOnClient(minecraft -> Game.millis());
		tapHotbarNumber(input, number);
		context.waitTicks(3);
		int[] rows = cycleRows(context);
		List<String> sent = clicks.take();
		check(rows[0] == row && rows[1] == row && Arrays.equals(clientLayout(context), layout) && Arrays.equals(serverLayout(server), layout) && sent.isEmpty(),
			when + " 숫자 " + number + " 를 누르자 핫바가 움직였습니다: 줄(지금, 가고 싶은) " + Arrays.toString(rows) + " (기대 " + row + "), 클라이언트 " + Arrays.toString(clientLayout(context)) + ", 클릭 " + sent);
		check(selectedSlot(context) == slot, when + " 누른 숫자 " + number + " 가 핫바 선택 칸을 옮겼습니다: " + slot + " → " + selectedSlot(context));
		check(context.computeOnClient(minecraft -> Modules.HOTBAR_CYCLE.indicatorAtMillis()) >= before, when + " 누른 숫자 " + number + " 에 줄 표시가 뜨지 않았습니다");
	}

	/**
	 * 커서에 물건이 들려 있으면 (화면은 닫힌 채 인벤토리 메뉴의 커서에 물건) 키를 누른 채 돌린 휠도 바닐라대로 선택 칸을 옮기고,
	 * 줄과 배치는 그대로이며 클릭을 보내지 않는다. 들린 물건이 있는 채로 칸을 바꾸는 클릭을 섞지 않으려는 조건이다.
	 */
	static void testHotbarCycleCursorItem(ClientGameTestContext context, TestInput input, TestServerContext server) {
		HotbarCycleStart start = startHotbarCycle(context, server);
		context.runOnClient(minecraft -> {
			Modules.HOTBAR_CYCLE.setEnabled(true);
			minecraft.player.inventoryMenu.setCarried(new ItemStack(Items.STONE));
		});
		input.holdKey(CafeteriaClient.hotbarCycleKey);
		context.waitTick();
		int slot = selectedSlot(context);
		int moved;

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			input.scroll(1.0);
			context.waitTicks(3);
			moved = selectedSlot(context);
			check(moved == (slot + 8) % 9, "커서에 물건이 들려 있는데 키를 누른 채 돌린 휠이 바닐라처럼 선택 칸을 옮기지 않았습니다: " + slot + " → " + moved);
			checkHotbarCycleUnchanged(context, server, clicks, "커서에 물건이 들려 있는데");
			input.scroll(-1.0);
			context.waitTicks(2);
			check(selectedSlot(context) == slot, "커서에 물건이 들려 있을 때 휠을 아래로 돌렸는데 선택 칸이 돌아오지 않았습니다: " + selectedSlot(context));
		} finally {
			context.runOnClient(minecraft -> minecraft.player.inventoryMenu.setCarried(ItemStack.EMPTY));
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 핫바 빠른 변경 — 커서에 물건이 있으면 휠은 바닐라대로 (선택 칸 {} → {}, 줄 3, 클릭 없음)", slot, moved);
		finishHotbarCycle(context, input, server, start);
	}

	/** 줌이 먼저다: 줌 중에 휠로 배율 바꾸기(기본 켜짐)가 켜져 있으면, 줌 중에 핫바 빠른 변경 키를 누른 채 돌린 휠은 줌 배율을 바꾸고 줄·배치·선택 칸은 그대로다. */
	static void testHotbarCycleZoomFirst(ClientGameTestContext context, TestInput input, TestServerContext server) {
		check(Modules.ZOOM.scrollAdjust.get(), "줌 중에 휠로 배율 바꾸기는 기본으로 켜져 있어야 합니다");
		HotbarCycleStart start = startHotbarCycle(context, server);
		context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(true));
		int slot = selectedSlot(context);
		input.holdKey(CafeteriaClient.zoomKey);
		context.waitTicks(20);
		double zoomed = zoomFactor(context);
		check(near(zoomed, Modules.ZOOM.factor.get()), "줌이 걸리지 않았습니다: " + zoomed);
		input.holdKey(CafeteriaClient.hotbarCycleKey);
		context.waitTick();
		double scrolled;

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			input.scroll(1.0);
			input.scroll(1.0);
			context.waitTicks(20);
			scrolled = zoomFactor(context);
			check(scrolled > zoomed + 0.5, "줌 중에 핫바 빠른 변경 키를 누른 채 돌린 휠이 줌 배율을 바꾸지 않았습니다: " + zoomed + " → " + scrolled);
			check(selectedSlot(context) == slot, "줌 중에 돌린 휠이 핫바 선택 칸을 옮겼습니다: " + slot + " → " + selectedSlot(context));
			checkHotbarCycleUnchanged(context, server, clicks, "줌 중에 키를 누른 채 휠을 돌렸는데");
		} finally {
			input.releaseKey(CafeteriaClient.zoomKey);
		}

		context.waitTicks(20);
		check(near(zoomFactor(context), 1.0), "줌 키를 뗐는데 배율이 1 로 돌아오지 않았습니다: " + zoomFactor(context));
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 핫바 빠른 변경 — 줌 중에는 휠이 줌 배율을 바꿈 ({} → {}, 줄 3, 클릭 없음)", zoomed, scrolled);
		finishHotbarCycle(context, input, server, start);
	}

	/**
	 * 인벤토리 36칸 가운데 하나라도 최대 개수보다 많이 쌓인 물건(서버는 보낼 수 있다. 예: 칼 5개)이 있으면 줄을 바꾸지 않고 휠은 바닐라대로 간다.
	 * 바닐라 SWAP 은 그런 물건을 최대 개수만큼만 옮기고 나머지를 남기며, 밀려난 물건이 들어갈 칸이 없으면 바닥에 떨어뜨리기 때문이다.
	 * 처음 배치(36칸이 다 찼다)의 핫바 0번 칸을 칼 5개로 바꾸고 키를 누른 채 휠을 위로 1칸 돌린다: 클릭이 없고, 새로 떨어진 물건이 없고, 물건 개수가 그대로이며,
	 * 선택 칸은 바닐라처럼 움직이고, 줄은 3 이고, 클라이언트·서버의 인벤토리는 칸마다 그대로다 (막지 않으면 줄 2 의 포션이 바닥에 떨어진다).
	 * 핫바가 처음 배치와 칸 하나가 달라서 checkHotbarCycleUnchanged(줄마다 처음 배치와 비교) 대신 36칸을 휠 전과 그대로 비교한다.
	 */
	static void testHotbarCycleOversizedStack(ClientGameTestContext context, TestInput input, TestServerContext server) {
		HotbarCycleStart start = startHotbarCycle(context, server);
		server.runOnServer(minecraftServer -> minecraftServer.getPlayerList().getPlayers().get(0).getInventory().setItem(cycleSlot(3, 0), new ItemStack(Items.DIAMOND_SWORD, 5)));
		context.waitFor(minecraft -> minecraft.player.getInventory().getItem(cycleSlot(3, 0)).getCount() == 5);
		context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(true));
		input.holdKey(CafeteriaClient.hotbarCycleKey);
		context.waitTick();
		int slot = selectedSlot(context);
		List<ItemStack> clientBefore = context.computeOnClient(minecraft -> inventoryStacks(minecraft.player.getInventory()));
		List<ItemStack> serverBefore = server.computeOnServer(minecraftServer -> inventoryStacks(minecraftServer.getPlayerList().getPlayers().get(0).getInventory()));
		List<UUID> groundBefore = droppedItems(server);
		int moved;

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			input.scroll(1.0);
			context.waitTicks(5);
			List<String> sent = clicks.take();
			List<UUID> newDrops = droppedItems(server).stream().filter(id -> !groundBefore.contains(id)).toList();
			// 처음 배치의 108개에서 핫바 0번 칸의 칼 1개가 5개가 되었다: 112.
			int clientCount = context.computeOnClient(minecraft -> itemCount(minecraft.player.getInventory()));
			int serverCount = server.computeOnServer(minecraftServer -> itemCount(minecraftServer.getPlayerList().getPlayers().get(0).getInventory()));
			check(sent.isEmpty() && newDrops.isEmpty() && clientCount == 112 && serverCount == 112,
				"최대 개수보다 많이 쌓인 물건이 있는데 줄을 바꿨습니다: 클릭 " + sent + ", 새로 떨어진 물건 " + newDrops.size() + "개, 물건 개수 클라이언트 " + clientCount + ", 서버 " + serverCount + " (기대 112)");
			moved = selectedSlot(context);
			check(moved == (slot + 8) % 9, "최대 개수보다 많이 쌓인 물건이 있는데 키를 누른 채 돌린 휠이 바닐라처럼 선택 칸을 옮기지 않았습니다: " + slot + " → " + moved);
			int[] rows = cycleRows(context);
			boolean clientSame = context.computeOnClient(minecraft -> sameStacks(minecraft.player.getInventory(), clientBefore));
			boolean serverSame = server.computeOnServer(minecraftServer -> sameStacks(minecraftServer.getPlayerList().getPlayers().get(0).getInventory(), serverBefore));
			check(rows[0] == 3 && rows[1] == 3 && clientSame && serverSame,
				"최대 개수보다 많이 쌓인 물건이 있는데 핫바 빠른 변경이 동작했습니다: 줄(지금, 가고 싶은) " + Arrays.toString(rows) + ", 칸마다 그대로 (클라이언트 " + clientSame + ", 서버 " + serverSame + ")");
			input.scroll(-1.0);
			context.waitTicks(2);
			check(selectedSlot(context) == slot, "최대 개수보다 많이 쌓인 물건이 있을 때 휠을 아래로 돌렸는데 선택 칸이 돌아오지 않았습니다: " + selectedSlot(context));
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 핫바 빠른 변경 — 최대 개수보다 많이 쌓인 물건이 있으면 줄을 바꾸지 않음 (선택 칸 {} → {}, 클릭·떨어진 물건 없음)", slot, moved);
		finishHotbarCycle(context, input, server, start);
	}

	/**
	 * 프리룩이 토글 방식이고 핫바 빠른 변경이 켜져 있으며 둘의 키가 같으면 (기본은 둘 다 왼쪽 Alt) 프리룩은 키를 누를 때가 아니라 뗄 때 바뀌고,
	 * 누르고 있는 동안 핫바 빠른 변경이 휠을 가져갔으면 바뀌지 않는다. 그래야 줄을 바꿀 때마다 프리룩이 켜졌다 꺼졌다 하지 않는다.
	 *  1) 누르고, 다음 틱에 휠 1칸(줄 2), 떼기 → 프리룩은 꺼진 채이고 시점도 그대로. 한 틱 안에 누르고 휠을 튕기고 떼도(제자리로) 같다.
	 *  2) 휠 없이 한 틱 안에 짧게 누르면 그 틱에 켜지고, 다시 짧게 누르면 꺼진다. 휠 없이 누르고 있으면 그동안은 그대로이고 뗄 때 켜진다.
	 *  3) 핫바 빠른 변경이 꺼져 있거나, 켜져 있어도 키가 다르면 지금처럼 누를 때 바뀐다 (누른 틱에 켜지고 떼도 그대로다).
	 */
	static void testHotbarCycleFreelookToggle(ClientGameTestContext context, TestInput input, TestServerContext server) {
		check(CafeteriaClient.freelookKey.same(CafeteriaClient.hotbarCycleKey), "프리룩 키와 핫바 빠른 변경 키는 기본으로 같은 키(왼쪽 Alt)여야 합니다");
		HotbarCycleStart start = startHotbarCycle(context, server);
		context.runOnClient(minecraft -> {
			Modules.FREELOOK.mode.set("toggle");
			Modules.HOTBAR_CYCLE.setEnabled(true);
		});

		try {
			// 1) 누르고 있다가 휠 1칸으로 줄 2, 떼기. 이어서 한 틱 안에 누르고 휠을 튕기고 떼서 제자리로.
			input.holdKey(CafeteriaClient.hotbarCycleKey);
			context.waitTick();
			input.scroll(1.0);
			context.waitTick();
			int[] rows = cycleRows(context);
			check(rows[0] == 2 && rows[1] == 2, "키를 누른 채 휠을 돌렸는데 줄 2 로 가지 않았습니다 (지금 줄, 가고 싶은 줄): " + Arrays.toString(rows));
			input.releaseKey(CafeteriaClient.hotbarCycleKey);
			context.waitTicks(3);
			checkFreelook(context, false, start.camera(), "토글 방식에서 키를 누른 채 휠로 줄을 바꾸고 뗐는데");
			flickHotbarRow(context, input, -1.0, 3);
			context.waitTicks(3);
			checkFreelook(context, false, start.camera(), "토글 방식에서 한 틱 안에 키를 누르고 휠을 튕기고 뗐는데");

			// 2) 휠 없이 짧게 누르면 그 틱에 바뀐다. 휠 없이 누르고 있으면 뗄 때 바뀐다.
			input.pressKey(CafeteriaClient.freelookKey);
			checkFreelook(context, true, CameraType.THIRD_PERSON_BACK, "토글 방식에서 휠 없이 짧게 누른 틱에");
			input.pressKey(CafeteriaClient.freelookKey);
			checkFreelook(context, false, start.camera(), "토글 방식에서 다시 짧게 누른 틱에");
			input.holdKey(CafeteriaClient.freelookKey);
			context.waitTicks(3);
			checkFreelook(context, false, start.camera(), "토글 방식이고 핫바 빠른 변경과 키가 같은데, 휠 없이 키를 누르고 있는 동안");
			input.releaseKey(CafeteriaClient.freelookKey);
			context.waitTick();
			checkFreelook(context, true, CameraType.THIRD_PERSON_BACK, "토글 방식에서 휠 없이 누르고 있던 키를 뗀 틱에");
			input.pressKey(CafeteriaClient.freelookKey);
			checkFreelook(context, false, start.camera(), "토글 방식에서 켜진 채 짧게 누른 틱에");

			// 3) 핫바 빠른 변경이 꺼져 있을 때, 켜져 있어도 키가 다를 때 (오른쪽 Alt).
			context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(false));
			checkFreelookTogglesOnPress(context, input, start.camera(), "핫바 빠른 변경이 꺼져 있을 때");
			InputConstants.Key cycleKey = context.computeOnClient(minecraft -> Keys.bound(CafeteriaClient.hotbarCycleKey));
			context.runOnClient(minecraft -> {
				Modules.HOTBAR_CYCLE.setEnabled(true);
				CafeteriaClient.hotbarCycleKey.setKey(Keys.keyboard(Keys.RIGHT_ALT));
				KeyMapping.resetMapping();
			});

			try {
				checkFreelookTogglesOnPress(context, input, start.camera(), "핫바 빠른 변경 키가 프리룩 키와 다를 때 (오른쪽 Alt)");
			} finally {
				context.runOnClient(minecraft -> {
					CafeteriaClient.hotbarCycleKey.setKey(cycleKey);
					KeyMapping.resetMapping();
				});
			}
		} finally {
			context.runOnClient(minecraft -> Modules.FREELOOK.mode.set("hold"));
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 핫바 빠른 변경 — 같은 키의 토글 방식 프리룩은 뗄 때 바뀌고, 휠로 줄을 바꾼 누름에서는 바뀌지 않음");
		finishHotbarCycle(context, input, server, start);
	}

	/**
	 * 클라이언트가 "서버가 묶음의 앞부분만 받은" 배치를 잠깐 보는 경우와, 그런 배치가 자리 잡는 동안의 휠.
	 *  1) 서버는 묶음을 다 받았다. 서버의 stateId 가 클라이언트가 보낸 것보다 앞서 있으면 (같은 틱의 공격으로 무기가 닳음 등) 바닐라 서버는 묶음의 클릭을
	 *     하나씩 받을 때마다 메뉴 전체를 다시 보내고, 클라이언트는 앞의 1..n 번만 한 배치를 잇달아 받는다. 그 사이에 클라이언트 틱이 돌면 모듈은 앞부분만 받은
	 *     것 같은 배치를 본다. 내장 서버에서 흉내 낸다: 3→2 묶음이 서버에 닿은 뒤 서버가 "앞의 5번만 받은" 배치를 다시 보내고, 클라이언트가 그것을 받은
	 *     다음 틱에 다 받은 배치를 다시 보낸다. 모듈은 고치지 않는다 (배치와 메뉴의 stateId 가 3틱 동안 그대로여야 고친다): 확인이 끝날 때까지 줄 2, 클릭 없음,
	 *     줄 표시 그대로다. 다음 휠 위 1칸은 클라이언트·서버 모두 정확히 "핫바에 줄 1" 이다 (줄 2 아홉 칸을 되돌리고 줄 1 아홉 칸을 바꾼다, 18번).
	 *  2) 서버가 정말로 앞의 5번만 받았다 (그 배치가 그대로 남는다). 모듈이 그 배치를 한 번 본 뒤에 휠 위 1칸을 돌린다. 자리 잡는 동안에는 묶음을 보내지 않고
	 *     가고 싶은 줄만 1 로 옮겨 간다. 자리 잡으면 열마다의 줄을 고친 다음 휠로 고른 줄 1 로 간다: 앞 다섯 열을 줄 2 와 바꿔 제자리로 되돌리고(5번)
	 *     아홉 열을 줄 1 과 바꾼다(9번).
	 *  3) 서버가 묶음을 다 받았고, 앞부분만 받은 배치가 내용은 같고 stateId 만 바뀌어 한 번 더 온 다음에 다 받은 배치가 온다 (클릭마다 다시 보낸 메뉴 사이에
	 *     보이지 않는 클릭이 끼면 이렇게 보인다). stateId 가 바뀌면 처음부터 다시 세므로 고치지 않는다. stateId 를 보지 않으면 다 받은 배치가 닿기 전에 고친다.
	 *  4) 3) 과 같은데 stateId 대신 묶음이 건드린 칸의 물건만 바뀐다: 클라이언트가 그 칸의 개수를 미리 줄인다 (블록을 놓으면 서버가 답하기 전에 줄인다).
	 *     물건이 바뀌면 처음부터 다시 세므로 고치지 않는다. 물건을 보지 않으면 다 받은 배치가 닿기 전에 고친다.
	 *     3)·4) 는 모듈이 시계로 재는 최소 시간(150 ms)을 테스트 스레드가 멈춰서 미리 채운다. 그래서 고치는지는 틱 수와 다시 세기로만 정해진다.
	 *     1)·3)·4) 모두 고치지 않았으면 다음 휠 위 1칸이 정확히 "핫바에 줄 1" 이다 (checkPrefixNotCorrected).
	 *  5) 앞부분만 받은 배치가 자리 잡기를 기다리는 동안 휠을 돌리고 인벤토리를 열었다가 닫는다. 화면이 열린 틱에 가고 싶은 줄을 되돌리고 (자리 잡기 밖에서
	 *     휠을 돌린 틱에 화면이 열린 것과 같다), 자리 잡으면 열마다의 줄만 고치고 줄은 바꾸지 않는다 (클릭 없음). 다음 휠 위 1칸은 2) 와 같다.
	 *  6) 끊겼던 게임은 한 프레임에 패킷을 한 번 처리하고 틱을 몰아서 돈다. 클라이언트가 앞부분만 받은 배치를 받은 뒤 패킷 처리 없이 모듈의 틱을 네 번
	 *     잇달아 부른다 (그 사이 시간은 거의 0). 틱 수로는 자리 잡았지만 처음 본 뒤로 150 ms 가 지나지 않았으므로 고치지 않는다 (시간을 보지 않으면
	 *     네 번째에 고친다). 서버는 정말로 앞의 5번만 받았으므로 다음 프레임들에서 150 ms 가 지나면 고치고, 다음 휠 위 1칸은 2) 와 같다.
	 * 물건 수는 그대로이고 바닥에 떨어진 것이 없다.
	 */
	static void testHotbarCycleTransientPrefix(ClientGameTestContext context, TestInput input, TestServerContext server) {
		HotbarCycleStart start = startHotbarCycle(context, server);
		context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(true));
		List<UUID> droppedBefore = droppedItems(server);

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			// 1) 앞부분만 받은 배치가 한 틱 보인다.
			List<ItemStack> home = serverStacks(server);
			int total = itemCount(home);
			flickHotbarRow(context, input, 1.0, 2);
			List<ItemStack> full = swappedStacks(home, 2);
			checkStacksBothSides(context, server, full, "1) 휠 위 1칸(줄 2) 뒤");
			check(clicks.take().equals(swapClicks(2)), "1) 휠 위 1칸에 보낸 클릭이 줄 2 묶음(9번)이 아닙니다");
			long switchedAt = context.computeOnClient(minecraft -> Modules.HOTBAR_CYCLE.indicatorAtMillis());
			List<ItemStack> prefix = swappedStacks(home, 2, 2, 2, 2, 2, 3, 3, 3, 3);
			sendInventory(server, prefix);
			context.waitFor(minecraft -> sameStacks(minecraft.player.getInventory(), prefix));
			// 다음 틱의 모듈은 앞부분만 받은 배치를 본다 (클라이언트 틱이 그 틱의 패킷 처리보다 먼저 돈다). 그 다음 틱부터는 다 받은 배치다.
			sendInventory(server, full);
			context.waitTick();
			context.waitFor(minecraft -> !Modules.HOTBAR_CYCLE.checking(), 100);
			checkStacksBothSides(context, server, full, "1) 앞부분만 받은 배치가 잠깐 보인 뒤");
			int[] rows = cycleRows(context);
			check(rows[0] == 2 && rows[1] == 2, "1) 앞부분만 받은 배치가 잠깐 보인 뒤 줄이 2 가 아닙니다 (지금 줄, 가고 싶은 줄): " + Arrays.toString(rows));
			check(clicks.take().isEmpty(), "1) 앞부분만 받은 배치가 잠깐 보이자 클릭을 보냈습니다");
			check(context.computeOnClient(minecraft -> Modules.HOTBAR_CYCLE.indicatorAtMillis()) == switchedAt, "1) 앞부분만 받은 배치가 잠깐 보이자 줄 표시를 다시 띄웠습니다");
			flickHotbarRow(context, input, 1.0, 1);
			checkStacksBothSides(context, server, swappedStacks(home, 1), "1) 앞부분만 받은 배치가 잠깐 보인 뒤 다음 휠 위 1칸(줄 1) 뒤");
			check(itemCount(serverStacks(server)) == total, "1) 앞부분만 받은 배치가 잠깐 보인 뒤 다음 휠에 물건 수가 바뀌었습니다");
			List<String> sent = clicks.take();
			check(sent.equals(swapClicks(2, 1)), "1) 앞부분만 받은 배치가 잠깐 보인 뒤 다음 휠 위 1칸에 보낸 클릭이 줄 2 되돌리기와 줄 1 묶음(18번)이 아닙니다 (" + sent.size() + "번): " + sent);
			flickHotbarRow(context, input, -2.0, 3);
			checkStacksBothSides(context, server, home, "1) 제자리로 돌아온 뒤");
			check(clicks.take().equals(swapClicks(1)), "1) 제자리로 돌아오는 클릭이 줄 1 묶음(9번)이 아닙니다");

			// 2) 앞부분만 받은 배치가 남고, 자리 잡는 동안 휠을 돌린다. 앞 묶음의 확인 시간이 끝난 뒤에 시작한다.
			context.waitFor(minecraft -> !Modules.HOTBAR_CYCLE.checking(), 100);
			flickHotbarRow(context, input, 1.0, 2);
			checkStacksBothSides(context, server, full, "2) 휠 위 1칸(줄 2) 뒤");
			check(clicks.take().equals(swapClicks(2)), "2) 휠 위 1칸에 보낸 클릭이 줄 2 묶음(9번)이 아닙니다");
			sendInventory(server, prefix);
			context.waitFor(minecraft -> sameStacks(minecraft.player.getInventory(), prefix));
			context.waitTick();
			input.holdKey(CafeteriaClient.hotbarCycleKey);
			input.scroll(1.0);
			input.releaseKey(CafeteriaClient.hotbarCycleKey);
			context.waitTick();
			rows = cycleRows(context);
			check(rows[0] == 2 && rows[1] == 1, "2) 앞부분만 받은 배치가 자리 잡는 동안 휠을 돌렸는데 줄이 (2, 1) 이 아닙니다 (지금 줄, 가고 싶은 줄): " + Arrays.toString(rows));
			check(clicks.take().isEmpty(), "2) 앞부분만 받은 배치가 자리 잡는 동안 묶음을 보냈습니다");
			context.waitFor(minecraft -> Modules.HOTBAR_CYCLE.row() == 1, 20);
			checkStacksBothSides(context, server, swappedStacks(home, 1), "2) 자리 잡은 뒤 휠로 고른 줄 1 로 간 뒤");
			check(itemCount(serverStacks(server)) == total, "2) 자리 잡은 뒤 줄 1 로 가며 물건 수가 바뀌었습니다");
			List<String> realign = new ArrayList<>();

			for (int column = 0; column < 5; column++) {
				realign.add("0:" + cycleSlot(2, column) + ":" + column + ":SWAP");
			}

			realign.addAll(swapClicks(1));
			sent = clicks.take();
			check(sent.equals(realign), "2) 자리 잡은 뒤 보낸 클릭이 앞 다섯 열 되돌리기(5번)와 줄 1 묶음(9번)이 아닙니다 (" + sent.size() + "번): " + sent);
			flickHotbarRow(context, input, -2.0, 3);
			checkStacksBothSides(context, server, home, "2) 제자리로 돌아온 뒤");
			check(clicks.take().equals(swapClicks(1)), "2) 제자리로 돌아오는 클릭이 줄 1 묶음(9번)이 아닙니다");

			// 3) 같은 배치가 새 stateId 로 한 번 더 온다. 클라이언트는 다음 틱 끝에 받고 모듈은 그 다음 틱에 본다.
			//    모듈이 세는 수: 그대로 1, 새 stateId 라서 처음부터 0, 1. 그 뒤에 다 받은 배치가 닿아 버린다 (stateId 를 보지 않으면 1, 2, 3 이 되어 고친다).
			switchedAt = seePrefix(context, input, server, clicks, home, "3)");
			pauseTestThread(200);
			sendInventory(server, prefix);
			context.waitTicks(3);
			sendInventory(server, full);
			checkPrefixNotCorrected(context, input, server, clicks, home, switchedAt, "3)");

			// 4) 클라이언트가 묶음이 건드린 칸(앞의 5번이 핫바 0번으로 옮긴 조약돌)의 개수를 미리 줄인다. stateId 는 그대로다.
			//    모듈이 세는 수: 물건이 바뀌어 처음부터 0, 1, 2. 그 뒤에 다 받은 배치가 닿아 버린다 (물건을 보지 않으면 1, 2, 3 이 되어 고친다).
			server.runOnServer(minecraftServer -> minecraftServer.getPlayerList().getPlayers().get(0).getInventory().setItem(cycleSlot(2, 0), new ItemStack(Items.COBBLESTONE, 20)));
			context.waitFor(minecraft -> minecraft.player.getInventory().getItem(cycleSlot(2, 0)).is(Items.COBBLESTONE));
			List<ItemStack> stones = serverStacks(server);
			switchedAt = seePrefix(context, input, server, clicks, stones, "4)");
			pauseTestThread(200);
			context.runOnClient(minecraft -> minecraft.player.getInventory().getItem(cycleSlot(3, 0)).shrink(1));
			context.waitTicks(2);
			sendInventory(server, swappedStacks(stones, 2));
			checkPrefixNotCorrected(context, input, server, clicks, stones, switchedAt, "4)");

			// 5) 앞부분만 받은 배치가 남고, 자리 잡기를 기다리는 동안 휠을 돌린 다음 인벤토리를 실제 인벤토리 키로 연다 (그 틱의 키 처리가 화면을 연 다음에
			//    모듈의 틱이 돈다). 화면을 닫은 뒤 자리 잡아도 줄을 바꾸지 않는다.
			seePrefix(context, input, server, clicks, stones, "5)");
			input.holdKey(CafeteriaClient.hotbarCycleKey);
			input.scroll(1.0);
			input.releaseKey(CafeteriaClient.hotbarCycleKey);
			rows = cycleRows(context);
			check(rows[0] == 2 && rows[1] == 1, "5) 앞부분만 받은 배치가 자리 잡는 동안 휠을 돌렸는데 가고 싶은 줄만 1 로 바뀌지 않았습니다 (지금 줄, 가고 싶은 줄): " + Arrays.toString(rows));
			input.pressKey(options -> options.keyInventory);
			check(context.computeOnClient(minecraft -> Game.screen() instanceof InventoryScreen), "5) 인벤토리 키를 눌렀는데 그 틱에 인벤토리가 열리지 않았습니다");
			rows = cycleRows(context);
			check(rows[0] == 2 && rows[1] == 2, "5) 앞부분만 받은 배치가 자리 잡는 동안 인벤토리를 열었는데 가고 싶은 줄이 지금 줄로 돌아오지 않았습니다 (지금 줄, 가고 싶은 줄): " + Arrays.toString(rows));
			context.setScreen(() -> null);
			context.waitFor(minecraft -> !Modules.HOTBAR_CYCLE.checking(), 100);
			List<ItemStack> stonesPrefix = swappedStacks(stones, 2, 2, 2, 2, 2, 3, 3, 3, 3);
			checkStacksBothSides(context, server, stonesPrefix, "5) 인벤토리를 열었다 닫고 자리 잡은 뒤");
			rows = cycleRows(context);
			check(rows[0] == 2 && rows[1] == 2, "5) 인벤토리를 열었다 닫고 자리 잡은 뒤 줄이 (2, 2) 가 아닙니다 (지금 줄, 가고 싶은 줄): " + Arrays.toString(rows));
			sent = clicks.take();
			check(sent.isEmpty(), "5) 자리 잡는 동안 휠을 돌리고 인벤토리를 열었다 닫았는데 줄을 바꿨습니다 (" + sent.size() + "번): " + sent);
			flickHotbarRow(context, input, 1.0, 1);
			checkStacksBothSides(context, server, swappedStacks(stones, 1), "5) 자리 잡은 뒤 다음 휠 위 1칸(줄 1) 뒤");
			check(itemCount(serverStacks(server)) == itemCount(stones), "5) 다음 휠에 물건 수가 바뀌었습니다");
			sent = clicks.take();
			check(sent.equals(realign), "5) 자리 잡은 뒤 다음 휠 위 1칸에 보낸 클릭이 앞 다섯 열 되돌리기(5번)와 줄 1 묶음(9번)이 아닙니다 (" + sent.size() + "번): " + sent);
			flickHotbarRow(context, input, -2.0, 3);
			checkStacksBothSides(context, server, stones, "5) 제자리로 돌아온 뒤");
			check(clicks.take().equals(swapClicks(1)), "5) 제자리로 돌아오는 클릭이 줄 1 묶음(9번)이 아닙니다");

			// 6) 끊겼던 게임이 한 프레임에 틱을 몰아서 돈다: 클라이언트가 앞부분만 받은 배치를 받은 뒤 패킷 처리 없이 모듈의 틱이 네 번 잇달아 돈다
			//    (그 사이 시간은 거의 0). 틱 수로는 자리 잡았지만 처음 본 뒤로 150 ms 가 지나지 않았으므로 고치지 않는다 (시간을 보지 않으면 네 번째에 고친다).
			//    서버는 정말로 앞의 5번만 받았으므로 다음 프레임들에서 150 ms 가 지나면 고치고, 다음 휠 위 1칸은 2) 와 같다.
			context.waitFor(minecraft -> !Modules.HOTBAR_CYCLE.checking(), 100);
			flickHotbarRow(context, input, 1.0, 2);
			checkStacksBothSides(context, server, swappedStacks(stones, 2), "6) 휠 위 1칸(줄 2) 뒤");
			check(clicks.take().equals(swapClicks(2)), "6) 휠 위 1칸에 보낸 클릭이 줄 2 묶음(9번)이 아닙니다");
			sendInventory(server, stonesPrefix);
			// 클라이언트가 그 배치를 받은 프레임에서는 모듈의 틱이 패킷 처리보다 먼저 돌았으므로, 모듈은 아직 그 배치를 보지 않았다.
			context.waitFor(minecraft -> sameStacks(minecraft.player.getInventory(), stonesPrefix));
			boolean held = context.computeOnClient(minecraft -> {
				for (int tick = 0; tick < 4; tick++) {
					Modules.HOTBAR_CYCLE.tick(minecraft);
				}

				return Modules.HOTBAR_CYCLE.checking();
			});
			check(held, "6) 한 프레임에 몰아서 돈 틱 네 번 만에 (처음 본 뒤 150 ms 가 지나기 전에) 앞부분만 받은 배치를 고쳤습니다");
			context.waitFor(minecraft -> !Modules.HOTBAR_CYCLE.checking(), 100);
			checkStacksBothSides(context, server, stonesPrefix, "6) 몰아서 돈 틱 뒤에 자리 잡은 뒤");
			rows = cycleRows(context);
			check(rows[0] == 2 && rows[1] == 2, "6) 자리 잡은 뒤 줄이 (2, 2) 가 아닙니다 (지금 줄, 가고 싶은 줄): " + Arrays.toString(rows));
			sent = clicks.take();
			check(sent.isEmpty(), "6) 자리 잡을 때 클릭을 보냈습니다 (" + sent.size() + "번): " + sent);
			flickHotbarRow(context, input, 1.0, 1);
			checkStacksBothSides(context, server, swappedStacks(stones, 1), "6) 자리 잡은 뒤 다음 휠 위 1칸(줄 1) 뒤");
			check(itemCount(serverStacks(server)) == itemCount(stones), "6) 다음 휠에 물건 수가 바뀌었습니다");
			sent = clicks.take();
			check(sent.equals(realign), "6) 자리 잡은 뒤 다음 휠 위 1칸에 보낸 클릭이 앞 다섯 열 되돌리기(5번)와 줄 1 묶음(9번)이 아닙니다 (" + sent.size() + "번): " + sent);
			flickHotbarRow(context, input, -2.0, 3);
			checkStacksBothSides(context, server, stones, "6) 제자리로 돌아온 뒤");
			check(clicks.take().equals(swapClicks(1)), "6) 제자리로 돌아오는 클릭이 줄 1 묶음(9번)이 아닙니다");
		}

		List<UUID> dropped = new ArrayList<>(droppedItems(server));
		dropped.removeAll(droppedBefore);
		check(dropped.isEmpty(), "앞부분만 받은 배치를 보는 동안 바닥에 떨어진 물건이 있습니다: " + dropped.size() + "개");
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 핫바 빠른 변경 — 앞부분만 받은 배치가 잠깐 보이면 고치지 않고 (stateId·물건이 바뀌면 다시 셈), 자리 잡는 동안은 묶음을 보내지 않다가 휠로 고른 줄로 감 (화면이 열리면 취소), 한 프레임에 몰아서 돈 틱으로는 150 ms 전에 고치지 않음");
		finishHotbarCycle(context, input, server, start);
	}

	/**
	 * 앞부분만 받은 배치를 클라이언트가 보게 한다 (testHotbarCycleTransientPrefix): 앞 묶음의 확인이 끝난 뒤 휠 위 1칸(줄 2)으로 3→2 묶음을 보내고,
	 * 서버가 그 묶음을 다 받은 뒤 "앞의 5번만 받은" 배치를 다시 보낸다. 모듈이 그 배치를 처음 본 틱(자리 잡기를 기다리기 시작)에 돌아온다.
	 * home 은 묶음 직전의 36칸이고, 돌려주는 값은 그 묶음 때 띄운 줄 표시 시각이다.
	 */
	static long seePrefix(ClientGameTestContext context, TestInput input, TestServerContext server, ClickRecorder clicks, List<ItemStack> home, String step) {
		context.waitFor(minecraft -> !Modules.HOTBAR_CYCLE.checking(), 100);
		flickHotbarRow(context, input, 1.0, 2);
		checkStacksBothSides(context, server, swappedStacks(home, 2), step + " 휠 위 1칸(줄 2) 뒤");
		check(clicks.take().equals(swapClicks(2)), step + " 휠 위 1칸에 보낸 클릭이 줄 2 묶음(9번)이 아닙니다");
		long switchedAt = context.computeOnClient(minecraft -> Modules.HOTBAR_CYCLE.indicatorAtMillis());
		List<ItemStack> prefix = swappedStacks(home, 2, 2, 2, 2, 2, 3, 3, 3, 3);
		sendInventory(server, prefix);
		context.waitFor(minecraft -> sameStacks(minecraft.player.getInventory(), prefix));
		// 다음 틱의 모듈이 그 배치를 처음 본다 (클라이언트 틱이 그 틱의 패킷 처리보다 먼저 돈다).
		context.waitTick();
		return switchedAt;
	}

	/**
	 * 서버가 묶음을 다 받았는데 앞부분만 받은 배치를 본 모듈이 고치지 않았는지 본다 (testHotbarCycleTransientPrefix). 확인이 끝난 뒤 양쪽 36칸이 "핫바에 줄 2"
	 * 그대로이고 줄 (2, 2), 클릭 없음, 줄 표시 그대로다. 다음 휠 위 1칸은 정확히 "핫바에 줄 1" 이다 (줄 2 되돌리기와 줄 1 묶음, 18번, 물건 수 그대로).
	 * 고쳤으면 앞 다섯 열만 줄 2 로 세어서 이 휠이 뒤 네 열을 틀리게 바꾼다. 끝에 제자리(줄 3)로 돌아간다. home 은 묶음 직전의 36칸이다.
	 */
	static void checkPrefixNotCorrected(ClientGameTestContext context, TestInput input, TestServerContext server, ClickRecorder clicks, List<ItemStack> home,
		long switchedAt, String step) {
		context.waitFor(minecraft -> !Modules.HOTBAR_CYCLE.checking(), 100);
		checkStacksBothSides(context, server, swappedStacks(home, 2), step + " 앞부분만 받은 배치를 본 뒤");
		int[] rows = cycleRows(context);
		check(rows[0] == 2 && rows[1] == 2, step + " 앞부분만 받은 배치를 본 뒤 줄이 2 가 아닙니다 (지금 줄, 가고 싶은 줄): " + Arrays.toString(rows));
		check(clicks.take().isEmpty(), step + " 앞부분만 받은 배치를 보고 클릭을 보냈습니다");
		check(context.computeOnClient(minecraft -> Modules.HOTBAR_CYCLE.indicatorAtMillis()) == switchedAt, step + " 앞부분만 받은 배치를 보고 줄 표시를 다시 띄웠습니다");
		flickHotbarRow(context, input, 1.0, 1);
		checkStacksBothSides(context, server, swappedStacks(home, 1), step + " 앞부분만 받은 배치를 본 뒤 다음 휠 위 1칸(줄 1) 뒤");
		check(itemCount(serverStacks(server)) == itemCount(home), step + " 다음 휠에 물건 수가 바뀌었습니다");
		List<String> sent = clicks.take();
		check(sent.equals(swapClicks(2, 1)), step + " 다음 휠 위 1칸에 보낸 클릭이 줄 2 되돌리기와 줄 1 묶음(18번)이 아닙니다 (" + sent.size() + "번): " + sent);
		flickHotbarRow(context, input, -2.0, 3);
		checkStacksBothSides(context, server, home, step + " 제자리로 돌아온 뒤");
		check(clicks.take().equals(swapClicks(1)), step + " 제자리로 돌아오는 클릭이 줄 1 묶음(9번)이 아닙니다");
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
	 * 핫바 빠른 변경 검사 준비: 화면을 닫고, 서바이벌로 바꾸고 (실제 PvP 상황), 인벤토리 네 줄에 처음 배치(cycleItem)를 넣는다. 모듈은 꺼진 채로 둔다.
	 * 앞 검사가 모듈을 켜 두었거나 핫바를 다른 줄에 둔 채로 끝났으면 여기서 걸린다.
	 */
	static HotbarCycleStart startHotbarCycle(ClientGameTestContext context, TestServerContext server) {
		context.setScreen(() -> null);
		int[] rows = cycleRows(context);
		check(!Modules.HOTBAR_CYCLE.isEnabled() && rows[0] == HotbarCycleModule.HOTBAR_ROW && rows[1] == HotbarCycleModule.HOTBAR_ROW,
			"앞 검사가 핫바 빠른 변경을 켜 두었거나 핫바를 다른 줄에 둔 채로 끝났습니다: " + Arrays.toString(rows));
		HotbarCycleStart start = context.computeOnClient(minecraft -> new HotbarCycleStart(minecraft.gameMode.getPlayerMode(), minecraft.options.getCameraType()));

		if (start.mode() != GameType.SURVIVAL) {
			server.runCommand("gamemode survival @a");
			context.waitFor(minecraft -> minecraft.gameMode.getPlayerMode() == GameType.SURVIVAL);
		}

		server.runOnServer(minecraftServer -> {
			Inventory inventory = minecraftServer.getPlayerList().getPlayers().get(0).getInventory();
			inventory.clearContent();

			for (int row = 0; row < 4; row++) {
				for (int column = 0; column < 9; column++) {
					inventory.setItem(cycleSlot(row, column), cycleItem(row, column));
				}
			}
		});
		context.waitFor(minecraft -> Arrays.equals(rowLayout(minecraft.player.getInventory()), new int[] {0, 1, 2, 3}));
		return start;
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

	/**
	 * 키를 누른 채 휠을 notches 칸(위 +, 아래 -) 한 틱 안에 돌리고 그 틱을 보낸다. 그 틱이 끝나면 핫바가 줄 row 에 가 있고 (가고 싶은 줄도 row),
	 * 네 줄이 layout (줄마다 처음 배치의 몇 번 줄 물건인지)이고, 선택 칸은 그대로여야 한다. 애니메이션이 쓰는 값도 본다:
	 * 바뀌기 직전의 핫바, 바뀐 시각(이번 틱), 방향(휠 위 -1, 아래 +1).
	 * 서버로 보낸 클릭은 그 틱의 한 묶음뿐이고 swappedRows 의 줄을 차례로 핫바와 바꾼 것이어야 하며, 서버의 인벤토리도 layout 이 되어야 한다.
	 */
	static void cycleHotbar(ClientGameTestContext context, TestInput input, TestServerContext server, ClickRecorder clicks, int notches, int row, int[] layout, int... swappedRows) {
		cycleHotbar(context, input, server, clicks, () -> {
		}, notches, row, layout, swappedRows);
	}

	/** 위와 같고, 휠을 돌린 뒤 그 틱을 보내기 전에 beforeTick 을 한다 (같은 틱에 키 떼기 등). */
	static void cycleHotbar(ClientGameTestContext context, TestInput input, TestServerContext server, ClickRecorder clicks, Runnable beforeTick, int notches, int row, int[] layout, int... swappedRows) {
		cycleHotbarWith(context, server, clicks, "휠 " + (notches > 0 ? "위 " : "아래 ") + Math.abs(notches) + "칸", () -> {
			for (int i = 0; i < Math.abs(notches); i++) {
				input.scroll(Math.signum(notches));
			}

			beforeTick.run();
		}, notches > 0, row, layout, swappedRows);
	}

	/** 핫바 빠른 변경이 아무것도 하지 않았다: 제자리(3)이고 가고 싶은 줄도 3, 클라이언트·서버의 배치가 처음 그대로, 서버로 보낸 클릭이 없다. */
	static void checkHotbarCycleUnchanged(ClientGameTestContext context, TestServerContext server, ClickRecorder clicks, String when) {
		int[] rows = cycleRows(context);
		int[] client = clientLayout(context);
		int[] serverShown = serverLayout(server);
		List<String> sent = clicks.take();
		check(rows[0] == 3 && rows[1] == 3 && Arrays.equals(client, new int[] {0, 1, 2, 3}) && Arrays.equals(serverShown, new int[] {0, 1, 2, 3}) && sent.isEmpty(),
			when + " 핫바 빠른 변경이 동작했습니다: 줄(지금, 가고 싶은) " + Arrays.toString(rows) + ", 클라이언트 " + Arrays.toString(client) + ", 서버 " + Arrays.toString(serverShown) + ", 클릭 " + sent);
	}

	/** 핫바 빠른 변경의 지금 줄과 가고 싶은 줄. */
	static int[] cycleRows(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> new int[] {Modules.HOTBAR_CYCLE.row(), Modules.HOTBAR_CYCLE.targetRow()});
	}

	static int[] clientLayout(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> rowLayout(minecraft.player.getInventory()));
	}

	static int[] serverLayout(TestServerContext server) {
		return server.computeOnServer(minecraftServer -> rowLayout(minecraftServer.getPlayerList().getPlayers().get(0).getInventory()));
	}

	/** 인벤토리 네 줄(0~2 위에서부터, 3 핫바)이 각각 처음 배치(cycleItem)의 몇 번 줄 물건을 같은 열에 그대로 담고 있는지. 어느 줄과도 다르면 -1. */
	static int[] rowLayout(Inventory inventory) {
		int[] layout = new int[4];

		for (int row = 0; row < 4; row++) {
			layout[row] = -1;

			for (int original = 0; original < 4 && layout[row] < 0; original++) {
				boolean same = true;

				for (int column = 0; column < 9; column++) {
					same &= ItemStack.matches(inventory.getItem(cycleSlot(row, column)), cycleItem(original, column));
				}

				if (same) {
					layout[row] = original;
				}
			}
		}

		return layout;
	}

	/** 줄 row(0~2 인벤토리 위에서부터, 3 핫바)·열 column 의 인벤토리 칸 번호 (Inventory 기준: 핫바 0~8, 인벤토리 9~35). */
	static int cycleSlot(int row, int column) {
		return row == 3 ? column : 9 + 9 * row + column;
	}

	/**
	 * 핫바 빠른 변경 검사의 처음 배치에서 줄 row·열 column 에 넣는 물건. 줄마다 종류가 다르고, 같은 줄 안에서도 열마다 달라서
	 * (돌·화살은 개수, 포션은 종류, 칼은 닳은 정도) 어느 칸으로 갔는지 알아볼 수 있다.
	 */
	static ItemStack cycleItem(int row, int column) {
		return switch (row) {
			case 0 -> new ItemStack(Items.STONE, column + 1);
			case 1 -> new ItemStack(Items.ARROW, column + 1);
			case 2 -> splashPotion(List.of(Potions.HEALING, Potions.SWIFTNESS, Potions.STRENGTH, Potions.REGENERATION,
				Potions.FIRE_RESISTANCE, Potions.NIGHT_VISION, Potions.WATER_BREATHING, Potions.LEAPING, Potions.POISON).get(column));
			default -> {
				ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
				sword.setDamageValue(column * 10);
				yield sword;
			}
		};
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

	/** 핫바 column 번 칸의 물건 영역 {x, y, 너비, 높이} (GUI 좌표, Gui#renderItemHotbar 와 같은 계산. 26.x 는 Hud#extractItemHotbar). */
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

	/** 미끄러지는 동안(바꾼 순간, 한가운데) 핫바 둘레에서 items 상자(아홉 칸의 물건 영역과 줄 표시 자리) 밖의 픽셀이 끝난 모습과 같다. */
	static void checkSlideStaysInSlots(ClientGameTestContext context, BufferedImage[] frames, int[] around, int[][] items, String move) {
		int begin = differentPixels(context, frames[0], frames[2], around, items);
		int middle = differentPixels(context, frames[1], frames[2], around, items);
		check(begin == 0 && middle == 0, move + " 애니메이션이 핫바 칸의 물건 영역 밖에 그려졌습니다 (끝난 모습과 다른 픽셀: 바꾼 순간 " + begin + "개, 한가운데 " + middle + "개)");
	}

	/** 반 칸 미끄러진 frame 의 칸 slot 에서 위 절반(emptyTop 이면) 또는 아래 절반은 그 칸이 비어 있는 순간 empty 와 같고, 나머지 절반에는 물건이 보인다. */
	static void checkHalfSlot(ClientGameTestContext context, BufferedImage frame, BufferedImage empty, int[] slot, boolean emptyTop, String when) {
		int[] top = {slot[0], slot[1], 16, 8};
		int[] bottom = {slot[0], slot[1] + 8, 16, 8};
		int emptyHalf = differentPixels(context, frame, empty, emptyTop ? top : bottom);
		int itemHalf = differentPixels(context, frame, empty, emptyTop ? bottom : top);
		check(emptyHalf == 0 && itemHalf > 0, when + ": " + (emptyTop ? "위" : "아래") + " 절반은 빈 칸 그대로이고 나머지 절반에 물건이 보여야 합니다 (빈 칸과 다른 픽셀: "
			+ emptyHalf + "개 / " + itemHalf + "개)");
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

	/** 히트박스 키: 기본은 정해지지 않았고, 키를 정하면 누를 때마다 히트박스가 켜지고 꺼진다. */
	static void testHitboxKey(ClientGameTestContext context, TestInput input) {
		check(context.computeOnClient(minecraft -> CafeteriaClient.hitboxKey.isUnbound()), "히트박스 키는 기본으로 정해지지 않아야 합니다");
		boolean before = Modules.HITBOX.isEnabled();
		context.runOnClient(minecraft -> {
			CafeteriaClient.hitboxKey.setKey(Keys.keyboard(Keys.H));
			KeyMapping.resetMapping();
		});
		input.pressKey(Keys.H);
		context.waitTicks(2);
		check(Modules.HITBOX.isEnabled() != before, "히트박스 키를 눌렀는데 바뀌지 않았습니다");
		input.pressKey(Keys.H);
		context.waitTicks(2);
		check(Modules.HITBOX.isEnabled() == before, "히트박스 키를 다시 눌렀는데 돌아오지 않았습니다");
		context.runOnClient(minecraft -> {
			CafeteriaClient.hitboxKey.setKey(InputConstants.UNKNOWN);
			KeyMapping.resetMapping();
		});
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

	static void testFreelook(ClientGameTestContext context, TestInput input) {
		float playerYaw = playerYaw(context);
		float playerPitch = context.computeOnClient(minecraft -> minecraft.player.getXRot());

		input.holdKey(CafeteriaClient.freelookKey);
		context.waitTicks(3);
		check(Modules.FREELOOK.isActive(), "프리룩 키를 눌러도 프리룩이 시작되지 않았습니다");
		check(cameraType(context) == CameraType.THIRD_PERSON_BACK, "프리룩 중에는 3인칭 시점이어야 합니다");

		input.moveCursor(500.0, -60.0);
		context.waitTicks(3);
		check(near(playerYaw(context), playerYaw), "프리룩 중에 캐릭터가 회전했습니다");
		float pitchAfter = context.computeOnClient(minecraft -> minecraft.player.getXRot());
		check(near(pitchAfter, playerPitch), "프리룩 중에 캐릭터 고개가 움직였습니다");
		float cameraYaw = cameraYaw(context);
		check(Math.abs(Mth.wrapDegrees(cameraYaw - playerYaw)) > 30.0F, "프리룩 중에 카메라가 돌지 않았습니다: " + cameraYaw);
		context.takeScreenshot("freelook");

		// 다른 모드가 바닐라 마우스 처리를 거치지 않고 캐릭터를 직접 돌려도(Entity#turn) 프리룩 중이면 카메라가 돌고 캐릭터는 그대로다.
		float freelookYaw = Modules.FREELOOK.yaw();
		context.runOnClient(minecraft -> minecraft.player.turn(200.0, 0.0));
		check(near(playerYaw(context), playerYaw), "프리룩 중에 다른 길로 들어온 회전이 캐릭터를 돌렸습니다");
		check(Math.abs(Modules.FREELOOK.yaw() - freelookYaw) > 10.0F, "프리룩 중에 다른 길로 들어온 회전이 카메라를 돌리지 않았습니다");

		input.releaseKey(CafeteriaClient.freelookKey);
		context.waitTicks(3);
		check(!Modules.FREELOOK.isActive(), "프리룩 키를 떼도 프리룩이 끝나지 않았습니다");
		check(cameraType(context) == CameraType.FIRST_PERSON, "프리룩이 끝나면 원래 시점(1인칭)으로 돌아와야 합니다");
		check(near(Mth.wrapDegrees(cameraYaw(context) - playerYaw), 0.0), "프리룩이 끝나면 카메라가 캐릭터 시선으로 돌아와야 합니다");

		input.moveCursor(200.0, 0.0);
		context.waitTicks(3);
		check(Math.abs(Mth.wrapDegrees(playerYaw(context) - playerYaw)) > 10.0F, "프리룩이 끝난 뒤 캐릭터가 마우스로 회전하지 않습니다");

		// 토글 방식: 한 번 누르면 켜지고 다시 누르면 꺼진다.
		context.runOnClient(minecraft -> Modules.FREELOOK.mode.set("toggle"));
		input.pressKey(CafeteriaClient.freelookKey);
		context.waitTicks(3);
		check(Modules.FREELOOK.isActive(), "토글 방식에서 한 번 눌러도 프리룩이 켜지지 않았습니다");
		input.pressKey(CafeteriaClient.freelookKey);
		context.waitTicks(3);
		check(!Modules.FREELOOK.isActive(), "토글 방식에서 다시 눌러도 프리룩이 꺼지지 않았습니다");
		context.runOnClient(minecraft -> Modules.FREELOOK.mode.set("hold"));

		// 다음 검사(주민 클릭)를 위해 다시 정면을 보게 한다.
		context.runOnClient(minecraft -> minecraft.player.setYRot(playerYaw));
		context.waitTicks(3);
	}

	/** 주민을 때려서 CPS, 콤보, 리치와 두 표시의 유지 시간을 확인한다. */
	static void testCombat(ClientGameTestContext context, TestInput input) {
		context.runOnClient(minecraft -> {
			Modules.COMBO.setEnabled(true);
			Modules.REACH.setEnabled(true);
		});
		check(!context.computeOnClient(Modules.COMBO::hasContent), "아직 때리지 않았는데 콤보가 표시됩니다");
		check(!context.computeOnClient(Modules.REACH::hasContent), "아직 때리지 않았는데 리치가 표시됩니다");

		for (int i = 0; i < 5; i++) {
			input.pressMouse(Keys.MOUSE_LEFT);
		}

		int cps = context.computeOnClient(minecraft -> ClickTracker.cps(ClickTracker.LEFT));
		check(cps == 5, "왼쪽 클릭 5번이 CPS 5로 세어지지 않았습니다: " + cps);
		context.waitTicks(3);
		int combo = context.computeOnClient(minecraft -> CombatTracker.combo());
		double reach = context.computeOnClient(minecraft -> Modules.REACH.shown());
		// 무적 시간 때문에 5번 눌러도 전부 들어가지는 않는다. 최소 한 번은 적중해야 한다.
		check(combo >= 1 && combo <= 5, "주민을 때렸는데 콤보가 올바르지 않습니다: " + combo);
		check(reach > 1.0 && reach < 4.5, "리치 값이 이상합니다: " + reach);
		// 방금 맞은 주민의 히트박스가 피격 색(빨강)으로 바뀐 모습과 콤보·리치 표시를 남긴다.
		context.takeScreenshot("hitbox-hurt-and-combat-hud");

		// 한동안 맞히지 않으면 콤보가 끊기고 리치 표시도 사라진다.
		context.waitTicks(70);
		check(context.computeOnClient(minecraft -> CombatTracker.combo()) == 0, "시간이 지나도 콤보가 끊기지 않았습니다");
		check(!context.computeOnClient(Modules.COMBO::hasContent), "마지막으로 때린 지 3초(유지 시간의 기본)가 지났는데 콤보가 떠 있습니다");
		check(!context.computeOnClient(Modules.REACH::hasContent), "마지막으로 때린 지 3초(유지 시간의 기본)가 지났는데 리치가 떠 있습니다");

		// 내가 맞으면 콤보가 끊긴다.
		input.pressMouse(Keys.MOUSE_LEFT);
		context.waitTicks(3);
		check(context.computeOnClient(minecraft -> CombatTracker.combo()) == 1, "다시 때렸는데 콤보가 1이 아닙니다");
		context.runOnClient(minecraft -> minecraft.player.hurtTime = 10);
		context.waitTicks(2);
		check(context.computeOnClient(minecraft -> CombatTracker.combo()) == 0, "내가 맞았는데 콤보가 끊기지 않았습니다");
		checkCombatHold(context, input);

		context.runOnClient(minecraft -> {
			Modules.COMBO.setEnabled(false);
			Modules.REACH.setEnabled(false);
		});
	}

	/**
	 * 콤보와 리치의 유지 시간: 마지막으로 때린 뒤 정한 시간만큼 떠 있다. 콤보는 그 안에 다시 때리면 이어지고, 지나면 끊기며 사라진다.
	 * 내가 맞아서 끊긴 콤보는 그 시간까지 떠 있고, 끊긴 뒤에 때리면 1 부터다. 슬라이더의 오른쪽 끝은 무기한이다. 두 표시의 시간은 따로 정한다.
	 */
	static void checkCombatHold(ClientGameTestContext context, TestInput input) {
		check(Modules.COMBO.hold.get() == 3.0 && Modules.REACH.hold.get() == 3.0,
			"유지 시간의 기본은 3초여야 합니다: 콤보 " + Modules.COMBO.hold.get() + ", 리치 " + Modules.REACH.hold.get());
		// 방금 맞은 주민의 무적 시간(10틱)이 지나야 다시 맞는다.
		context.waitTicks(12);

		// 0.5초: 기본(3초)보다 짧게 정하면 콤보도 그만큼 빨리 끊긴다.
		setHold(context, 0.5, 0.5);
		hitForCombo(context, input, 1);
		context.waitTicks(12);
		checkCombat(context, 0, 0, false, "유지 시간이 0.5초일 때 때리고 0.5초가 지난 뒤");
		hitForCombo(context, input, 1);

		// 5초: 기본(3초)보다 오래 쉬었다가 때려도 콤보가 이어진다. 내가 맞아서 끊긴 콤보도 5초까지는 떠 있다.
		setHold(context, 5.0, 5.0);
		context.waitTicks(80);
		checkCombat(context, 1, 1, true, "유지 시간이 5초일 때 때리고 4초가 지난 뒤");
		hitForCombo(context, input, 2);
		context.runOnClient(minecraft -> minecraft.player.hurtTime = 10);
		context.waitTicks(80);
		checkCombat(context, 0, 2, true, "유지 시간이 5초일 때 때리고 4초가 지난 뒤 (그사이 내가 맞음)");
		context.takeScreenshot("combat-hold");
		context.waitTicks(25);
		checkCombat(context, 0, 0, false, "유지 시간이 5초일 때 때리고 5초가 지난 뒤");

		// 무기한: 10초가 지나도 이어진다.
		double forever = Modules.COMBO.hold.max();
		setHold(context, forever, forever);
		hitForCombo(context, input, 1);
		context.waitTicks(210);
		checkCombat(context, 1, 1, true, "유지 시간이 무기한일 때 때리고 10초가 지난 뒤");
		hitForCombo(context, input, 2);

		// 두 표시의 시간은 따로다. 지나서 끊긴 콤보는 시간을 다시 늘려도 되살아나지 않는다.
		setHold(context, forever, 0.5);
		context.waitTicks(12);
		checkCombat(context, 2, 2, false, "콤보만 무기한일 때");
		setHold(context, 0.5, forever);
		context.waitTick();
		checkCombat(context, 0, 0, true, "리치만 무기한일 때");
		setHold(context, forever, forever);
		context.waitTick();
		checkCombat(context, 0, 0, true, "콤보가 끊긴 뒤에 유지 시간을 늘렸을 때");
		hitForCombo(context, input, 1);
		setHold(context, 3.0, 3.0);
	}

	/**
	 * 맞은 거리 표시: 마지막으로 나를 때린 상대가 얼마나 멀리 있었는지 (상대의 눈에서 내 몸의 가장 가까운 곳까지).
	 *  1) 앞에 선 주민이 때린 것으로 한다 (/damage … by). 서버가 보낸 것만으로 알아내고, 거리는 서버가 잰 것과 같다. 맞고 밀려난 뒤의 자리로 재지 않는다.
	 *  2) 때린 상대가 없는 피해(낙하), 가시 갑옷에 되돌려 받은 피해, 내가 나에게 준 피해는 세지 않는다: 앞의 거리가 그대로 떠 있다.
	 *  3) 움직이는 상대는 화면에서 몇 틱 늦게 따라온다. 그 자리가 아니라 서버가 마지막으로 알려 준 자리로 잰다.
	 *  4) 무언가를 탄 상대는 그 자리를 따로 알려 주지 않으므로 화면의 자리로 잰다.
	 *  5) 유지 시간이 지나면 사라진다.
	 */
	static void testReachTaken(ClientGameTestContext context, TestServerContext server) {
		check(!Modules.REACH_TAKEN.isEnabled(), "맞은 거리 표시는 기본으로 꺼져 있어야 합니다");
		GameType mode = context.computeOnClient(minecraft -> minecraft.gameMode.getPlayerMode());
		String difficulty = context.computeOnClient(minecraft -> minecraft.level.getDifficulty().getSerializedName());
		double[] home = context.computeOnClient(minecraft -> new double[] {minecraft.player.getX(), minecraft.player.getY(), minecraft.player.getZ(), minecraft.player.getYRot(), minecraft.player.getXRot()});
		context.runOnClient(minecraft -> Modules.REACH_TAKEN.setEnabled(true));
		server.runCommand("gamemode survival @a");
		// 평화로움에서는 주민이 때려도 피해가 없다.
		server.runCommand("difficulty easy");
		context.waitFor(minecraft -> minecraft.gameMode.getPlayerMode() == GameType.SURVIVAL);

		try {
			check(!context.computeOnClient(Modules.REACH_TAKEN::hasContent), "아직 맞지 않았는데 맞은 거리가 떠 있습니다");

			// 1) 주민이 때린다.
			double hit = serverReachTaken(server, "minecraft:villager");
			server.runCommand("execute as @a at @s run damage @s 1 minecraft:mob_attack by @e[type=minecraft:villager,sort=nearest,limit=1]");
			context.waitFor(minecraft -> Modules.REACH_TAKEN.hasContent(minecraft), 40);
			checkReachTaken(context, hit, "주민에게 맞은 뒤");
			context.takeScreenshot("reach-taken");
			context.waitTicks(15);
			double pushed = serverReachTaken(server, "minecraft:villager");
			check(Math.abs(pushed - hit) > 0.1, "맞고 밀려나지 않아서 맞은 순간의 자리로 재는지 볼 수 없습니다 (이 검사의 전제): " + hit + " → " + pushed);
			checkReachTaken(context, hit, "맞고 밀려난 뒤에도");

			// 2) 세지 않는 피해. 지금은 밀려나 있으므로 세었으면 거리가 바뀐다.
			context.runOnClient(minecraft -> minecraft.player.handleDamageEvent(minecraft.level.damageSources().fall()));
			context.waitTick();
			checkReachTaken(context, hit, "떨어져서 다친 뒤에도");
			context.runOnClient(minecraft -> minecraft.player.handleDamageEvent(minecraft.level.damageSources().thorns(nearestOfType(minecraft.player, "minecraft:villager"))));
			context.waitTick();
			checkReachTaken(context, hit, "주민의 가시 갑옷에 다친 뒤에도");
			context.runOnClient(minecraft -> minecraft.player.handleDamageEvent(minecraft.level.damageSources().playerAttack(minecraft.player)));
			context.waitTick();
			checkReachTaken(context, hit, "내가 나를 다치게 한 뒤에도");

			// 3) 주민이 1.5칸 물러났다고 서버가 알려 왔지만 화면의 주민은 아직 그대로다.
			double moving = context.computeOnClient(minecraft -> {
				Entity villager = nearestOfType(minecraft.player, "minecraft:villager");
				Vec3 told = villager.position().add(0.0, 0.0, 1.5);
				villager.getPositionCodec().setBase(told);
				minecraft.player.handleDamageEvent(minecraft.level.damageSources().mobAttack((LivingEntity) villager));
				return Math.sqrt(minecraft.player.getBoundingBox().distanceToSqr(told.add(0.0, villager.getEyeHeight(), 0.0)));
			});
			context.waitTick();
			checkReachTaken(context, moving, "움직이는 주민에게 맞은 뒤");
			context.runOnClient(minecraft -> {
				Entity villager = nearestOfType(minecraft.player, "minecraft:villager");
				villager.getPositionCodec().setBase(villager.position());
			});

			// 4) 돼지를 탄 좀비. 태운 뒤에 돼지를 옮기면 좀비의 자리는 따로 오지 않는다.
			server.runCommand("execute as @a at @s run summon minecraft:pig ~-4 ~ ~ {NoAI:1b,Silent:1b,Tags:[\"reach_taken\"],Passengers:[{id:\"minecraft:zombie\",NoAI:1b,Silent:1b,Tags:[\"reach_taken\"]}]}");
			context.waitFor(minecraft -> nearestOfType(minecraft.player, "minecraft:zombie") != null, 40);
			context.waitTicks(5);
			server.runCommand("execute as @e[type=minecraft:pig,tag=reach_taken] at @s run tp @s ~1.5 ~ ~");
			context.waitTicks(10);
			double riding = serverReachTaken(server, "minecraft:zombie");
			server.runCommand("execute as @a at @s run damage @s 1 minecraft:mob_attack by @e[type=minecraft:zombie,tag=reach_taken,limit=1]");
			context.waitFor(minecraft -> Math.abs(Modules.REACH_TAKEN.shown() - moving) > 0.1, 40);
			checkReachTaken(context, riding, "돼지를 탄 좀비에게 맞은 뒤");

			// 5) 유지 시간 (기본 3초).
			context.waitTicks(45);
			check(context.computeOnClient(Modules.REACH_TAKEN::hasContent), "맞은 지 2초 남짓인데 맞은 거리가 사라졌습니다 (유지 시간의 기본은 3초)");
			context.waitTicks(20);
			check(!context.computeOnClient(Modules.REACH_TAKEN::hasContent), "맞은 지 3초(유지 시간의 기본)가 지났는데 맞은 거리가 떠 있습니다");
		} finally {
			// 죽이면 물건이 떨어지므로 땅 밑으로 보내서 없앤다.
			server.runCommand("execute as @e[tag=reach_taken] at @s run tp @s ~ -200 ~");
			server.runCommand("effect give @a minecraft:instant_health 1 10");
			server.runCommand("difficulty " + difficulty);
			server.runCommand("gamemode " + mode.getName() + " @a");
			server.runCommand(String.format(Locale.ROOT, "tp @a %.6f %.6f %.6f %.3f %.3f", home[0], home[1], home[2], home[3], home[4]));
			context.waitFor(minecraft -> minecraft.gameMode.getPlayerMode() == mode);
			context.waitTicks(5);
			context.runOnClient(minecraft -> Modules.REACH_TAKEN.setEnabled(false));
		}
	}

	/** 그 종류의 엔티티 가운데 player 에게서 가장 가까운 것 (16칸 안). 없으면 null. */
	static Entity nearestOfType(Entity player, String type) {
		return player.level().getEntities(player, player.getBoundingBox().inflate(16.0), entity -> BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString().equals(type))
			.stream().min(Comparator.comparingDouble(player::distanceToSqr)).orElse(null);
	}

	/** 서버가 잰 거리: 그 종류의 가장 가까운 엔티티의 눈에서 플레이어의 몸까지. */
	static double serverReachTaken(TestServerContext server, String type) {
		return server.computeOnServer(minecraftServer -> {
			Entity player = minecraftServer.getPlayerList().getPlayers().get(0);
			return Math.sqrt(player.getBoundingBox().distanceToSqr(nearestOfType(player, type).getEyePosition()));
		});
	}

	static void checkReachTaken(ClientGameTestContext context, double expected, String when) {
		double shown = context.computeOnClient(minecraft -> Modules.REACH_TAKEN.shown());
		check(Math.abs(shown - expected) < 0.02, when + " 맞은 거리가 다릅니다: " + shown + " (기대 " + expected + ")");
	}

	/** 콤보와 리치의 유지 시간(초)을 정한다. */
	static void setHold(ClientGameTestContext context, double combo, double reach) {
		context.runOnClient(minecraft -> {
			Modules.COMBO.hold.set(combo);
			Modules.REACH.hold.set(reach);
		});
	}

	/** 주민을 한 번 때리면 콤보가 combo 가 되고 그 숫자와 리치가 떠 있는지. */
	static void hitForCombo(ClientGameTestContext context, TestInput input, int combo) {
		input.pressMouse(Keys.MOUSE_LEFT);
		context.waitTicks(3);
		checkCombat(context, combo, combo, true, "때린 직후");
	}

	/** 세고 있는 콤보, 떠 있는 콤보(0 이면 떠 있지 않다), 리치가 떠 있는지. */
	static void checkCombat(ClientGameTestContext context, int counted, int shown, boolean reach, String when) {
		int[] combo = context.computeOnClient(minecraft -> new int[] {CombatTracker.combo(), Modules.COMBO.shown()});
		check(combo[0] == counted && combo[1] == shown && context.computeOnClient(Modules.COMBO::hasContent) == shown > 0,
			when + "의 콤보가 다릅니다: 세고 있는 것 " + combo[0] + " (기대 " + counted + "), 떠 있는 것 " + combo[1] + " (기대 " + shown + ")");
		check(context.computeOnClient(Modules.REACH::hasContent) == reach, when + " 리치가 " + (reach ? "떠 있지 않습니다" : "떠 있습니다"));
	}

	/** 월드에서 나가기 직전에 콤보와 리치, 맞은 거리를 무기한 띄워 둔다. 주민이 어디 있든 되게 나를 때려 맞은 것으로 꾸민다. 나간 뒤에 testCombatClearedAfterLeaving 이 확인한다. */
	static void prepareCombatClearedAfterLeaving(ClientGameTestContext context) {
		setHold(context, Modules.COMBO.hold.max(), Modules.REACH.hold.max());
		context.runOnClient(minecraft -> {
			Modules.REACH_TAKEN.hold.set(Modules.REACH_TAKEN.hold.max());
			minecraft.player.hurtTime = 0;
			CombatTracker.onAttack(minecraft, minecraft.player);
			// 내가 나를 때린 것은 맞은 거리로 세지 않으므로, 때린 쪽은 갑옷 거치대로 한다.
			minecraft.player.handleDamageEvent(minecraft.level.damageSources().mobAttack(new ArmorStand(minecraft.level, minecraft.player.getX(), minecraft.player.getY(), minecraft.player.getZ() + 2.0)));
		});
		context.waitTick();
		check(context.computeOnClient(minecraft -> Modules.COMBO.shown()) == 1 && context.computeOnClient(Modules.REACH::hasContent) && context.computeOnClient(Modules.REACH_TAKEN::hasContent),
			"나가기 전에 콤보와 리치, 맞은 거리를 띄우지 못했습니다 (이 검사의 전제)");
	}

	/** 월드(서버)에서 나가면 무기한 띄워 둔 콤보와 리치, 맞은 거리도 지워진다: 다음 서버에 앞 서버의 것이 떠 있지 않는다. */
	static void testCombatClearedAfterLeaving(ClientGameTestContext context) {
		checkCombatCleared(context, "월드에서 나갔는데");
	}

	/** 무기한 띄워 둔 콤보와 리치, 맞은 거리가 지워졌는지. 유지 시간은 기본으로 되돌린다. */
	static void checkCombatCleared(ClientGameTestContext context, String when) {
		int combo = context.computeOnClient(minecraft -> Modules.COMBO.shown());
		double reach = context.computeOnClient(minecraft -> Modules.REACH.shown());
		double taken = context.computeOnClient(minecraft -> Modules.REACH_TAKEN.shown());
		setHold(context, 3.0, 3.0);
		context.runOnClient(minecraft -> Modules.REACH_TAKEN.hold.reset());
		check(combo == 0 && reach < 0.0 && taken < 0.0, when + " 콤보나 리치, 맞은 거리가 떠 있습니다: 콤보 " + combo + ", 리치 " + reach + ", 맞은 거리 " + taken);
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
