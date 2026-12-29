package io.github.lhj080902.cafeteria.test;

import io.github.lhj080902.cafeteria.compat.Game;
import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.gui.ModuleSettingsScreen;
import io.github.lhj080902.cafeteria.hud.HudElement;
import io.github.lhj080902.cafeteria.module.ElytraSwapModule;
import io.github.lhj080902.cafeteria.module.HotbarCycleModule;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import io.github.lhj080902.cafeteria.module.NoFogModule;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.util.Util;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.CameraType;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsList;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.util.TimeSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;

import static io.github.lhj080902.cafeteria.test.Checks.*;
import static io.github.lhj080902.cafeteria.test.Inputs.*;
import static io.github.lhj080902.cafeteria.test.PairHelpers.*;
import static io.github.lhj080902.cafeteria.test.ScreenTests.*;
import static io.github.lhj080902.cafeteria.test.TreeHelpers.*;
import static io.github.lhj080902.cafeteria.test.WorldTests.*;

/**
 * 26.3 과 26.4 가 함께 쓰는 게임 테스트: 월드 안에서 일하는 모듈 (프리룩, 핫바 빠른 변경, 겉날개 스왑, 밝기, 안개).
 * 네 판이 같은 것은 shared 의 WorldTests 에, 1.x 는 shared-1x 의 같은 이름 클래스에 있다.
 * 판마다 있는 CafeteriaClientGameTest.runTest 가 그 판의 차례대로 부른다.
 */
final class PairWorldTests {
	private PairWorldTests() {
	}

	/** HUD 와 채팅을 숨기거나 다시 보인다 (F1 과 같은 상태). 26.3 은 숨김 상태를 Hud 가 들고 있고, 바꾸는 방법은 toggle 뿐이다. */
	static void hideHud(Minecraft minecraft, boolean hidden) {
		if (minecraft.gui.hud.isHidden() != hidden) {
			minecraft.gui.hud.toggle();
		}
	}

	/**
	 * 프리룩과 핫바 빠른 변경은 일부러 같은 키(기본 왼쪽 Alt)를 쓴다 (핫바 빠른 변경은 기본으로 꺼져 있다). 그래서 이 둘은 두 모듈이 모두 켜져 있을 때만
	 * 키가 겹친다고 표시한다: 바닐라 조작 설정의 그 줄(색을 칠한 [ ] 와 겹친 키 설정을 적은 툴팁, 그 옆의 막대)과 모드 설정 화면의 키 버튼. 다른 겹침은 지금처럼 표시한다.
	 *  1) 기본(프리룩 켜짐, 핫바 빠른 변경 꺼짐)과, 프리룩을 끄고 핫바 빠른 변경만 켠 경우: 조작 설정의 프리룩 줄도 프리룩 설정 화면의 키 버튼도 겹침으로 표시하지 않는다.
	 *  2) 둘 다 켜면 둘 다 겹침으로 표시하고 툴팁에 핫바 빠른 변경이 있다.
	 *  3) 핫바 빠른 변경 설정 화면에서 [사용] 을 누르면 그 화면의 키 버튼도 바로 따라 바뀐다. 끝나면 되돌린다.
	 * 26.3 의 바닐라 조작 설정은 겹침을 빨강이 아니라 노랑으로 칠하고, 두 키가 모두 기본값이면 겹침으로 보지 않는다 (checkFreelookKeyConflict 참고).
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

			// 3) 핫바 빠른 변경 설정 화면의 [사용]: 끄면 그 자리에서 키 버튼이 노랗지 않게, 다시 켜면 노랗게 바뀐다.
			context.setScreen(() -> new ModuleSettingsScreen(null, Modules.HOTBAR_CYCLE));
			String both = keyButtonText(context, label);
			check(both != null && both.startsWith(label + "[ ") && keyButtonHasTooltip(context, label), "둘 다 켜져 있는데 핫바 빠른 변경 설정 화면의 키 버튼이 겹침으로 표시되지 않았습니다: " + both);
			context.runOnClient(minecraft -> Inputs.press(((ModuleSettingsScreen) Game.screen()).enabledButton()));
			String off = keyButtonText(context, label);
			check(!Modules.HOTBAR_CYCLE.isEnabled() && !off.startsWith(label + "[ ") && !keyButtonHasTooltip(context, label),
				"핫바 빠른 변경 설정 화면에서 [사용] 으로 끄면 키 버튼이 바로 겹침 표시를 지워야 합니다 (켜짐 " + Modules.HOTBAR_CYCLE.isEnabled() + "): " + off);
			context.runOnClient(minecraft -> Inputs.press(((ModuleSettingsScreen) Game.screen()).enabledButton()));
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

		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 프리룩·핫바 빠른 변경 키 — 두 모듈이 다 켜져 있을 때만 겹침으로 표시 (바닐라 조작 설정, 모드 설정 화면의 키 버튼)");
	}

	/** 조작 설정의 키 줄 하나가 보이는 모습: 키 버튼의 글자, 겹침 색(26.3 의 바닐라는 노랑)의 [ ] 인지, 툴팁 글자 (공백 없이, 없으면 빈 글자). */
	record ControlsKeyShown(String text, boolean marked, String tooltip) {
	}

	/**
	 * 바닐라 조작 설정의 프리룩 줄과 프리룩 설정 화면의 키 버튼이 키 겹침을 보이는지가 conflict 와 같은지 본다.
	 * 겹침이면 조작 설정은 노란 [ 키 ] 와 핫바 빠른 변경을 적은 툴팁, 키 버튼은 [ 키 ] 와 핫바 빠른 변경을 적은 툴팁이다. 아니면 둘 다 그냥 키 이름이고 툴팁이 없다.
	 * 26.3 의 바닐라 조작 설정은 겹친 두 키가 모두 기본값이면 겹침으로 보지 않는다 (KeyBindsList.KeyEntry#refreshEntry). 그러면 기본 키(둘 다 왼쪽 Alt)로는
	 * 모드의 예외가 없어도 겹침이 보이지 않아서, 조작 설정을 보는 동안만 두 키를 아무도 쓰지 않는 같은 키에 묶는다 (기본값이 아니게). 키 버튼은 기본 키로 되돌린 뒤에 본다.
	 * 키 버튼 화면은 module-settings-freelook-key-<name> 으로 찍어 둔다.
	 */
	static void checkFreelookKeyConflict(ClientGameTestContext context, String label, boolean conflict, String when, String name) {
		String cycleName = context.computeOnClient(minecraft -> Component.translatable(CafeteriaClient.hotbarCycleKey.getName()).getString().replaceAll("\\s", ""));
		int free = freeKey(context);
		ControlsKeyShown controls;

		try {
			context.runOnClient(minecraft -> {
				InputConstants.Key shared = InputConstants.Type.KEYBOARD.getOrCreate(free);
				CafeteriaClient.freelookKey.setKey(shared);
				CafeteriaClient.hotbarCycleKey.setKey(shared);
				KeyMapping.resetMapping();
			});
			context.setScreen(() -> new KeyBindsScreen(null, Minecraft.getInstance().options));
			controls = context.computeOnClient(minecraft -> {
				AbstractWidget button = controlsKeyButton(minecraft, CafeteriaClient.freelookKey);

				if (button == null) {
					return null;
				}

				Component message = button.getMessage();
				// 26.3 의 바닐라는 겹친 키의 [ ] 를 빨강이 아니라 노랑으로 칠한다.
				boolean marked = message.getString().startsWith("[ ") && TextColor.fromLegacyFormat(ChatFormatting.YELLOW).equals(message.getStyle().getColor());
				return new ControlsKeyShown(message.getString(), marked, tooltipOf(button) == null ? "" : tooltipText(minecraft, button));
			});
		} finally {
			// 조작 설정 화면은 닫힐 때(아래에서 다음 화면을 열 때) options.txt 에 저장하므로, 그 전에 기본 키로 되돌린다.
			context.runOnClient(minecraft -> {
				CafeteriaClient.freelookKey.setKey(CafeteriaClient.freelookKey.getDefaultKey());
				CafeteriaClient.hotbarCycleKey.setKey(CafeteriaClient.hotbarCycleKey.getDefaultKey());
				KeyMapping.resetMapping();
			});
		}

		check(controls != null, "조작 설정 화면에서 프리룩 키 줄을 찾지 못했습니다");
		check(controls.marked() == conflict && controls.tooltip().isEmpty() != conflict && controls.tooltip().contains(cycleName) == conflict,
			when + " 조작 설정의 프리룩 키가 " + (conflict ? "겹침(노란 [ ], 핫바 빠른 변경을 적은 툴팁)으로 표시돼야" : "겹침으로 표시되지 않아야") + " 합니다: 글자 "
				+ controls.text() + ", 노랑 " + controls.marked() + ", 툴팁 " + controls.tooltip());

		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.FREELOOK));
		String shown = keyButtonText(context, label);
		String tooltip = context.computeOnClient(minecraft -> {
			AbstractWidget button = keyButton(minecraft, label);
			return button == null || tooltipOf(button) == null ? "" : tooltipText(minecraft, button);
		});
		check(shown != null && shown.startsWith(label + "[ ") == conflict && tooltip.isEmpty() != conflict && tooltip.contains(cycleName) == conflict,
			when + " 프리룩 설정 화면의 키 버튼이 " + (conflict ? "겹침([ ], 핫바 빠른 변경을 적은 툴팁)으로 표시돼야" : "겹침으로 표시되지 않아야") + " 합니다: " + shown + ", 툴팁 " + tooltip);
		context.takeScreenshot("module-settings-freelook-key-" + name);
		context.setScreen(() -> null);
	}

	/** 열린 조작 설정 화면(KeyBindsScreen)에서 key 의 줄에 있는 키 버튼(줄의 첫 위젯). 줄의 키 설정 필드는 형식으로 찾는다. */
	static AbstractWidget controlsKeyButton(Minecraft minecraft, KeyMapping key) {
		for (var child : minecraft.gui.screen().children()) {
			if (child instanceof KeyBindsList list) {
				for (KeyBindsList.Entry entry : list.children()) {
					if (entry instanceof KeyBindsList.KeyEntry keyEntry && fieldOfType(keyEntry, KeyMapping.class) == key) {
						return (AbstractWidget) keyEntry.children().get(0);
					}
				}
			}
		}

		return null;
	}

	/**
	 * 바닐라 그대로일 때: 모듈이 꺼져 있으면 키를 누른 채 휠을 돌려도 바닐라처럼 선택 칸이 움직이고 배치는 그대로다.
	 * 모듈이 켜져 있어도 화면이 열려 있으면 휠은 그 화면이 받고, 관전 모드면 바닐라처럼 비행 속도가 바뀐다 (둘 다 배치는 그대로).
	 */
	static void testHotbarCycleVanillaWhenOff(ClientGameTestContext context, TestInput input, TestServerContext server) {
		HotbarCycleStart start = startHotbarCycle(context, server);
		int slot = selectedSlot(context);
		input.holdKey(CafeteriaClient.hotbarCycleKey);
		context.waitTick();

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			// 1) 모듈 꺼짐: 휠 위 1칸은 바닐라처럼 선택 칸을 하나 앞(왼쪽, 0 에서는 8)으로 옮긴다.
			input.scroll(1.0);
			context.waitTicks(2);
			check(selectedSlot(context) == (slot + 8) % 9, "모듈이 꺼져 있는데 키를 누른 채 돌린 휠이 선택 칸을 바닐라처럼 옮기지 않았습니다: " + slot + " → " + selectedSlot(context));
			checkHotbarCycleUnchanged(context, server, clicks, "모듈이 꺼져 있는데");
			input.scroll(-1.0);
			context.waitTicks(2);
			check(selectedSlot(context) == slot, "모듈이 꺼져 있을 때 휠을 아래로 돌렸는데 선택 칸이 돌아오지 않았습니다: " + selectedSlot(context));

			// 2) 모듈 켜짐 + 화면 열림: 휠은 화면이 받고, 선택 칸과 배치는 그대로다.
			context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(true));
			AtomicInteger screenScrolls = new AtomicInteger();
			context.setScreen(() -> new InventoryScreen(Minecraft.getInstance().player) {
				@Override
				public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
					screenScrolls.incrementAndGet();
					return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
				}
			});
			input.scroll(1.0);
			context.waitTicks(2);
			check(screenScrolls.get() == 1, "화면이 열려 있는데 휠이 화면에 가지 않았습니다: " + screenScrolls.get() + "번");
			check(selectedSlot(context) == slot, "화면이 열려 있는데 휠이 선택 칸을 옮겼습니다: " + slot + " → " + selectedSlot(context));
			checkHotbarCycleUnchanged(context, server, clicks, "화면이 열려 있는데");
			context.setScreen(() -> null);

			// 3) 모듈 켜짐 + 관전 모드: 휠은 바닐라처럼 비행 속도를 바꾸고, 배치는 그대로다.
			server.runCommand("gamemode spectator @a");
			context.waitFor(minecraft -> minecraft.player.isSpectator());
			float speed = context.computeOnClient(minecraft -> minecraft.player.getAbilities().getFlyingSpeed());
			input.scroll(1.0);
			context.waitTicks(2);
			float faster = context.computeOnClient(minecraft -> minecraft.player.getAbilities().getFlyingSpeed());
			check(faster > speed, "관전 모드에서 휠이 바닐라처럼 비행 속도를 바꾸지 않았습니다: " + speed + " → " + faster);
			checkHotbarCycleUnchanged(context, server, clicks, "관전 모드인데");
			context.runOnClient(minecraft -> minecraft.player.getAbilities().setFlyingSpeed(speed));
			server.runCommand("gamemode survival @a");
			context.waitFor(minecraft -> !minecraft.player.isSpectator());
		}

		finishHotbarCycle(context, input, server, start);
	}

	/**
	 * 미끄러지는 애니메이션. 시계를 멈춰 (screenshotsAt) 같은 틱의 정해진 순간을 찍고 픽셀로 본다: 바꾼 순간(+0), 한가운데(+75 ms, 반 칸), 끝(+1500 ms).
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
			context.waitFor(minecraft -> minecraft.player.getInventory().getNonEquipmentItems().stream().allMatch(stack -> stack.getPopTime() == 0));
			flickHotbarRow(context, input, -1.0, 3);
			// 모듈을 끈 모습(아래)도 같은 틱에 찍어야 해서, 26.3 은 세 장면에 이어서 모듈을 끄고 한 장 더 찍는다 (down[3], screenshotsAt 참고).
			// 바꾼 시각은 끄기 전에 읽는다 (모듈을 꺼도 그대로다).
			long switched = context.computeOnClient(minecraft -> Modules.HOTBAR_CYCLE.switchedAtMillis());
			BufferedImage[] down = slideFrames(context, "down",
				new Frame("hotbar-cycle-off-middle", switched + HotbarCycleModule.SLIDE_MILLIS / 2, () -> Modules.HOTBAR_CYCLE.setEnabled(false)));
			checkSlideStaysInSlots(context, down, around, items, "아래로 돌린");
			checkHalfSlot(context, down[1], down[2], slotBox(screen, a), true, "아래로 돌린 한가운데의 옛 물건이 나가는 칸 (포션 → 빈 칸)");
			checkHalfSlot(context, down[1], down[0], slotBox(screen, b), false, "아래로 돌린 한가운데의 새 물건이 들어오는 칸 (빈 칸 → 칼)");

			// 모듈을 끄면 같은 순간(같은 틱, 바꾼 직후)에도 끝난 모습과 같다.
			int changed = differentPixels(context, down[3], down[2], around);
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
			// 26.3 의 takeScreenshot 은 찍는 동안 틱이 지나가므로, 두 장을 같은 틱에 찍도록 screenshotsAt 으로 찍는다 (시계는 지금 시각에 멈춘다).
			long now = context.computeOnClient(minecraft -> Util.getMillis());
			Path[] shots = screenshotsAt(context, new Frame("hotbar-cycle-settled", now, null),
				new Frame("hotbar-cycle-settled-vanilla", now, () -> Modules.HOTBAR_CYCLE.setEnabled(false)));
			BufferedImage settled = readImage(shots[0]);
			BufferedImage vanilla = readImage(shots[1]);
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
	 * 이어서 시계를 멈춰 (screenshotsAt) 같은 틱에 찍어서, 오른손·왼손잡이 모두 계산한 자리 밖에는 그리지 않고 보조손 칸·공격 표시기(핫바 방식)와 겹치지 않는지,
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
			context.runOnClient(minecraft -> hideHud(minecraft, true));
			int[] around = hotbarSurroundings(screen);
			Path[] hidden = screenshotsAt(context, new Frame("hotbar-cycle-f1-end", switched + 1500, null),
				new Frame("hotbar-cycle-f1-middle", switched + HotbarCycleModule.SLIDE_MILLIS / 2, null), new Frame("hotbar-cycle-f1-indicator", switched + 500, null));
			BufferedImage hiddenEnd = readImage(hidden[0]);
			int slideChanged = differentPixels(context, readImage(hidden[1]), hiddenEnd, around);
			int indicatorChanged = differentPixels(context, readImage(hidden[2]), hiddenEnd, around);
			check(slideChanged == 0 && indicatorChanged == 0, "F1 인데 핫바 둘레에 무언가 그려졌습니다 (미끄러질 순간 " + slideChanged + "픽셀, 줄 표시가 보일 순간 " + indicatorChanged + "픽셀)");
		} finally {
			context.runOnClient(minecraft -> {
				hideHud(minecraft, false);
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
	 * 차원을 옮기면 (클라이언트의 월드와 플레이어가 새로 만들어진다) 줄을 3 으로 되돌린다. 인벤토리는 서버에 있는 그대로 두고, 되돌리는 클릭을 보내지 않는다.
	 * 네더 천장(기반암 위)으로 옮겼다가 원래 자리로 돌아온다. 지금 자리의 ~ ~ ~ 는 네더에서 바닥 아래(공허)라 떨어져 죽으므로 쓰지 않는다.
	 */
	static void testHotbarCycleDimensionReset(ClientGameTestContext context, TestInput input, TestServerContext server, TestServerConnection clientWorld) {
		HotbarCycleStart start = startHotbarCycle(context, server);
		double[] home = context.computeOnClient(minecraft -> new double[] {
			minecraft.player.getX(), minecraft.player.getY(), minecraft.player.getZ(), minecraft.player.getYRot(), minecraft.player.getXRot()
		});
		context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(true));
		input.holdKey(CafeteriaClient.hotbarCycleKey);
		context.waitTick();

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			cycleHotbar(context, input, server, clicks, 1, 2, new int[] {0, 1, 3, 2}, 2);
			input.releaseKey(CafeteriaClient.hotbarCycleKey);
			server.runCommand("execute in minecraft:the_nether run tp @a 0.5 128 0.5");
			context.waitFor(minecraft -> minecraft.level != null && minecraft.level.dimension() == Level.NETHER && minecraft.gui.screen() == null, 600);
			context.waitTicks(5);
			int[] rows = cycleRows(context);
			int[] client = clientLayout(context);
			int[] serverShown = serverLayout(server);
			List<String> sent = clicks.take();
			check(rows[0] == 3 && rows[1] == 3, "차원을 옮겼는데 줄이 3 으로 돌아오지 않았습니다 (지금 줄, 가고 싶은 줄): " + Arrays.toString(rows));
			check(Arrays.equals(client, new int[] {0, 1, 3, 2}) && Arrays.equals(serverShown, new int[] {0, 1, 3, 2}) && sent.isEmpty(),
				"차원을 옮겼을 때 인벤토리는 그대로여야 합니다: 클라이언트 " + Arrays.toString(client) + ", 서버 " + Arrays.toString(serverShown) + ", 클릭 " + sent);
		} finally {
			server.runCommand(String.format(Locale.ROOT, "execute in minecraft:overworld run tp @a %.6f %.6f %.6f %.3f %.3f", home[0], home[1], home[2], home[3], home[4]));
			context.waitFor(minecraft -> minecraft.level != null && minecraft.level.dimension() == Level.OVERWORLD && minecraft.gui.screen() == null, 600);
			clientWorld.waitForChunksRender(true, 600);
			// 네더에 들어가며 뜬 발전 과제 알림(토스트, 채팅 한 줄)이 다음 검사의 스크린샷에 남지 않게 지운다.
			context.runOnClient(minecraft -> {
				minecraft.gui.toastManager().clear();
				minecraft.gui.hud.getChat().clearMessages(false);
			});
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 핫바 빠른 변경 — 차원을 옮기면 줄 3 으로 (인벤토리 그대로, 클릭 없음)");
		finishHotbarCycle(context, input, server, start);
	}

	/**
	 * 죽으면 그때 놓인 상태를 그대로 3번 줄로 본다. 같은 차원에서 리스폰하면 월드는 그대로이고 플레이어만 새로 만들어진다.
	 * 인벤토리 유지(keep_inventory)를 켜고 핫바를 줄 2 로 옮긴 다음 /kill 로 죽인다. 죽은 것이 클라이언트에 닿은 틱(사망 화면이 떠 있고, 모듈은 아직 그 틱을 돌지 않았다)에
	 * 키를 누른 채 휠을 돌려도 클릭은 없고 그 틱 끝에 줄이 3 으로 돌아온다. 사망 화면의 [리스폰]을 누르면 줄은 3 그대로이고 인벤토리는 죽을 때 놓인 그대로다
	 * (되돌리는 클릭을 보내지 않는다). 그 배치가 새 제자리라서 위 1칸이면 줄 2(칼)와 핫바(포션)가 바뀌어 처음 배치가 된다.
	 * 규칙은 검사 전 값으로 되돌리고, 리스폰한 자리에서 죽기 전 자리로 옮기고, 고른 핫바 칸도 되돌린다.
	 */
	static void testHotbarCycleDeathReset(ClientGameTestContext context, TestInput input, TestServerContext server, TestServerConnection clientWorld) {
		HotbarCycleStart start = startHotbarCycle(context, server);
		int slot = selectedSlot(context);
		double[] home = context.computeOnClient(minecraft -> new double[] {
			minecraft.player.getX(), minecraft.player.getY(), minecraft.player.getZ(), minecraft.player.getYRot(), minecraft.player.getXRot()
		});
		boolean keepInventory = server.computeOnServer(minecraftServer -> minecraftServer.getGameRules().get(GameRules.KEEP_INVENTORY));
		// 26.3 은 게임 규칙 이름이 keepInventory 에서 keep_inventory 로 바뀌었다.
		server.runCommand("gamerule keep_inventory true");
		context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(true));
		input.holdKey(CafeteriaClient.hotbarCycleKey);
		context.waitTick();

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			cycleHotbar(context, input, server, clicks, 1, 2, new int[] {0, 1, 3, 2}, 2);
			Object living = context.computeOnClient(minecraft -> minecraft.player);
			server.runCommand("kill @a");
			context.waitFor(minecraft -> !minecraft.player.isAlive());
			input.scroll(1.0);
			context.waitTick();
			int[] rows = cycleRows(context);
			int[] client = clientLayout(context);
			int[] serverShown = serverLayout(server);
			List<String> sent = clicks.take();
			check(rows[0] == 3 && rows[1] == 3 && Arrays.equals(client, new int[] {0, 1, 3, 2}) && Arrays.equals(serverShown, new int[] {0, 1, 3, 2}) && sent.isEmpty(),
				"죽은 틱에 키를 누른 채 휠을 돌렸는데 줄이 3 으로 돌아오지 않았거나 인벤토리가 바뀌었습니다: 줄(지금, 가고 싶은) " + Arrays.toString(rows)
					+ ", 클라이언트 " + Arrays.toString(client) + ", 서버 " + Arrays.toString(serverShown) + ", 클릭 " + sent);

			context.clickScreenButton("deathScreen.respawn");
			context.waitFor(minecraft -> minecraft.player != living && minecraft.player.isAlive() && minecraft.gui.screen() == null, 600);
			context.waitTicks(5);
			rows = cycleRows(context);
			client = clientLayout(context);
			serverShown = serverLayout(server);
			sent = clicks.take();
			check(rows[0] == 3 && rows[1] == 3 && Arrays.equals(client, new int[] {0, 1, 3, 2}) && Arrays.equals(serverShown, new int[] {0, 1, 3, 2}) && sent.isEmpty(),
				"리스폰했는데 줄이 3 이 아니거나 인벤토리가 죽을 때 놓인 그대로가 아닙니다: 줄(지금, 가고 싶은) " + Arrays.toString(rows)
					+ ", 클라이언트 " + Arrays.toString(client) + ", 서버 " + Arrays.toString(serverShown) + ", 클릭 " + sent);
			// 죽을 때 놓인 상태가 새 제자리다: 위 1칸이면 줄 2(칼)와 핫바(포션)가 바뀌어 처음 배치가 되고, 아래 1칸이면 다시 돌아온다.
			cycleHotbar(context, input, server, clicks, 1, 2, new int[] {0, 1, 2, 3}, 2);
			cycleHotbar(context, input, server, clicks, -1, 3, new int[] {0, 1, 3, 2}, 2);
		} finally {
			server.runCommand("gamerule keep_inventory " + keepInventory);
		}

		server.runCommand(String.format(Locale.ROOT, "tp @a %.6f %.6f %.6f %.3f %.3f", home[0], home[1], home[2], home[3], home[4]));
		context.waitFor(minecraft -> minecraft.player.distanceToSqr(home[0], home[1], home[2]) < 0.01);
		clientWorld.waitForChunksRender(true, 600);
		// 리스폰한 플레이어는 0번 칸을 고른 채로 시작하고 서버도 그것을 따른다 (바닐라는 인벤토리 유지여도 고른 칸을 알려 주지 않는다).
		// 다음 검사가 검사 전과 같은 칸에서 시작하게 되돌린다. 바꾼 칸은 클라이언트가 다음 틱에 서버로 보낸다.
		context.runOnClient(minecraft -> minecraft.player.getInventory().setSelectedSlot(slot));

		for (int tick = 0; tick < 40 && serverSelectedSlot(server) != slot; tick++) {
			context.waitTick();
		}

		check(selectedSlot(context) == slot && serverSelectedSlot(server) == slot,
			"리스폰한 뒤 고른 핫바 칸을 되돌리지 못했습니다: 클라이언트 " + selectedSlot(context) + ", 서버 " + serverSelectedSlot(server) + " (기대 " + slot + ")");
		// 죽음 메시지(채팅 한 줄)가 다음 검사의 스크린샷에 남지 않게 지운다.
		context.runOnClient(minecraft -> {
			minecraft.gui.toastManager().clear();
			minecraft.gui.hud.getChat().clearMessages(false);
		});
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 핫바 빠른 변경 — 죽으면 줄 3 으로, 리스폰한 뒤에도 인벤토리 그대로 (클릭 없음)");
		finishHotbarCycle(context, input, server, start);
	}

	/**
	 * 같은 키의 토글 방식 프리룩(뗄 때 바뀐다)에서, 키를 누르고 있는 동안 화면이 열리거나 창이 비활성이 되어 게임이 키를 뗀 것으로 보면 바꾸지 않는다
	 * (Alt+Tab 으로 프리룩이 바뀌면 안 된다).
	 *  1) 키를 누른 채 채팅을 열면 프리룩은 꺼진 채이고, 채팅을 닫고 키를 떼도 꺼진 채다.
	 *  2) 키를 누른 채 창이 비활성이 되어도 꺼진 채이고, 키를 떼고 창이 돌아와도 꺼진 채다. 실제로 창의 포커스를 잃게 할 수는 없어서
	 *     게임이 보는 창 활성 값만 바꾼다 (setWindowFocused).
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
			context.setScreen(() -> new ChatScreen("", false));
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
			context.runOnClient(minecraft -> setWindowFocused(minecraft, false));

			try {
				context.waitTick();
				checkFreelook(context, false, start.camera(), "토글 방식에서 같은 키를 누른 채 창이 비활성이 됐는데");
				input.releaseKey(CafeteriaClient.freelookKey);
			} finally {
				context.runOnClient(minecraft -> setWindowFocused(minecraft, true));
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

	/**
	 * 마지막으로 줄을 바꾼 순간(+0), 미끄러지는 한가운데(+SLIDE_MILLIS/2), 줄 표시까지 사라진 끝(+1500)을 같은 틱에 찍는다 (screenshotsAt).
	 * extra 는 같은 틱에 이어서 찍을 장면이고, 돌려주는 배열의 3번부터 들어간다.
	 */
	static BufferedImage[] slideFrames(ClientGameTestContext context, String name, Frame... extra) {
		long switched = context.computeOnClient(minecraft -> Modules.HOTBAR_CYCLE.switchedAtMillis());
		List<Frame> frames = new ArrayList<>(List.of(
			new Frame("hotbar-cycle-" + name + "-begin", switched, null),
			new Frame("hotbar-cycle-" + name + "-middle", switched + HotbarCycleModule.SLIDE_MILLIS / 2, null),
			new Frame("hotbar-cycle-" + name + "-end", switched + 1500, null)));
		frames.addAll(Arrays.asList(extra));
		return Arrays.stream(screenshotsAt(context, frames.toArray(Frame[]::new))).map(Checks::readImage).toArray(BufferedImage[]::new);
	}

	/**
	 * 주 손이 arm 일 때 줄 표시의 자리. 같은 틱에 줄 표시가 보이는 순간(+500)과 사라진 순간(+1500)을 찍으면, 핫바 둘레에서 달라진 픽셀이 모두 계산한 자리 안에 있고
	 * 그 자리는 바닐라의 보조손 칸·공격 표시기(핫바 방식) 자리와 겹치지 않으며, 지금 줄 칸이 흰색이다.
	 * 공격 표시기는 공격 쿨다운 중에만 보이므로 찍기 직전에 쿨다운을 건다 (같은 틱이라 두 장 모두 같은 모습).
	 */
	static void checkIndicatorPlacement(ClientGameTestContext context, int[] screen, long switched, HumanoidArm arm) {
		String hand = arm == HumanoidArm.RIGHT ? "오른손잡이" : "왼손잡이";
		// 주 손 설정은 값을 바꿔도 서버에 알리지 않는다 (26.3 도 1.21.4 와 같다. 바닐라는 설정 화면을 닫을 때 Options#save 가 알린다).
		// 그래서 직접 알리고, 서버가 돌려준 플레이어 정보(getMainArm, 바닐라 핫바도 이것을 본다)가 바뀔 때까지 기다린다.
		context.runOnClient(minecraft -> {
			minecraft.options.mainHand().set(arm);
			minecraft.options.broadcastOptions();
		});
		context.waitFor(minecraft -> minecraft.player.getMainArm() == arm);
		context.runOnClient(minecraft -> minecraft.player.resetAttackStrengthTicker());
		String name = "hotbar-cycle-indicator-" + arm.name().toLowerCase(Locale.ROOT);
		Path[] shots = screenshotsAt(context, new Frame(name, switched + 500, null), new Frame(name + "-gone", switched + 1500, null));
		BufferedImage visible = readImage(shots[0]);
		BufferedImage gone = readImage(shots[1]);
		int center = screen[0] / 2;
		int[] box = indicatorBox(screen, arm);
		// 바닐라(Hud#extractItemHotbar)의 자리: 보조손 칸은 주 손의 반대쪽, 공격 표시기(핫바 방식)는 주 손 쪽이다.
		int[] offhand = arm == HumanoidArm.RIGHT ? new int[] {center - 91 - 29, screen[1] - 23, 29, 24} : new int[] {center + 91, screen[1] - 23, 29, 24};
		int[] attack = arm == HumanoidArm.RIGHT ? new int[] {center + 91 + 6, screen[1] - 20, 18, 18} : new int[] {center - 91 - 22, screen[1] - 20, 18, 18};
		check(!overlaps(box, offhand) && !overlaps(box, attack),
			hand + " 줄 표시 자리 " + Arrays.toString(box) + " 가 보조손 칸 " + Arrays.toString(offhand) + " 이나 공격 표시기 " + Arrays.toString(attack) + " 와 겹칩니다");
		int outside = differentPixels(context, visible, gone, hotbarSurroundings(screen), box);
		int inside = differentPixels(context, visible, gone, box);
		check(outside == 0 && inside > 0, hand + " 줄 표시가 계산한 자리 밖에 그려졌거나 (" + outside + "픽셀) 그 자리에 없습니다 (" + inside + "픽셀)");
		checkIndicatorCells(context, visible, box, cycleRows(context)[0], hand);
	}

	/** screenshotsAt 이 찍는 한 장면: 파일 이름, 멈춘 시계의 시각(Util.getMillis() 가 돌려줄 값), 그리기 직전에 클라이언트 스레드에서 할 일(없으면 null). */
	record Frame(String name, long millis, Runnable before) {
	}

	/**
	 * 장면들을 같은 틱에 차례로 그려서 찍는다. 장면마다 before 를 하고, Util.getMillis() 가 그 장면의 millis 를 돌려주게 시계를 멈추고 한 프레임을 그린다.
	 * 시각으로 움직이는 그림(핫바 빠른 변경의 애니메이션과 줄 표시)의 정해진 순간을 찍을 때 쓴다. 같은 틱에 찍은 장면끼리는 시각과 before 만 다르다.
	 * 1.21.4 는 context.takeScreenshot 이 그 자리에서 픽셀을 읽어서, 시계를 멈추고 찍기만 하면 그 사이에 틱이 지나지 않았다.
	 * 26.3 의 takeScreenshot 은 프레임을 그린 뒤 픽셀이 올 때까지 틱을 돌린다. 그래서 시계를 멈춘 채 찍으면 게임이 시간이 가지 않는 것으로 보고 틱을 돌리지 않아
	 * 끝나지 않고, 한 장마다 틱이 지나서 1인칭 손이나 공격 표시기처럼 틱으로 움직이는 것이 장면마다 달라진다.
	 * 여기서는 takeScreenshot 과 같은 방법(GameRenderer 로 프레임을 그리고 Screenshot.takeScreenshot 으로 받는다)으로 모든 장면을 한 번에 그리고,
	 * 시계를 되돌린 다음 픽셀이 다 올 때까지 틱을 보낸다. 파일은 takeScreenshot 과 같은 screenshots 폴더에 번호 없이 이름 그대로 남긴다.
	 */
	static Path[] screenshotsAt(ClientGameTestContext context, Frame... frames) {
		List<CompletableFuture<Path>> shots = context.computeOnClient(minecraft -> {
			TimeSource.NanoTimeSource clock = utilClock();
			List<CompletableFuture<Path>> futures = new ArrayList<>();

			try {
				for (Frame frame : frames) {
					if (frame.before() != null) {
						frame.before().run();
					}

					Util.setTimeSource(() -> frame.millis() * 1_000_000L);
					minecraft.gameRenderer.update(DeltaTracker.ONE);
					minecraft.gameRenderer.extract(DeltaTracker.ONE, true);
					minecraft.gameRenderer.render();
					RenderSystem.getDevice().createCommandEncoder().submit();
					Path file = FabricLoader.getInstance().getGameDir().resolve("screenshots").resolve(frame.name() + ".png");
					CompletableFuture<Path> future = new CompletableFuture<>();
					Screenshot.takeScreenshot(minecraft.gameRenderer.mainRenderTarget(), image -> {
						try (image) {
							Files.createDirectories(file.getParent());
							image.writeToFile(file);
							future.complete(file);
						} catch (Throwable e) {
							future.completeExceptionally(e);
						}
					});
					futures.add(future);
				}
			} finally {
				Util.setTimeSource(clock);
			}

			return futures;
		});

		// 픽셀은 보통 한두 프레임 뒤에 온다. 렌더러가 바뀌어 끝내 오지 않을 때 CI 단계의 시간 제한(약 20분)까지 멈춰 원인을 가리지 않게,
		// Fabric 의 waitFor 와 같은 한도(DEFAULT_TIMEOUT 틱)까지만 기다린다. 게임 테스트는 한 프레임에 틱을 한 번까지만 돌리므로 한 틱은 적어도 한 프레임이다.
		for (int waited = 0; !shots.stream().allMatch(CompletableFuture::isDone); waited++) {
			if (waited >= ClientGameTestContext.DEFAULT_TIMEOUT) {
				List<String> missing = new ArrayList<>();

				for (int i = 0; i < frames.length; i++) {
					if (!shots.get(i).isDone()) {
						missing.add(frames[i].name());
					}
				}

				throw new AssertionError("screenshotsAt: " + waited + "틱을 기다려도 스크린샷 픽셀이 오지 않았습니다 (못 받은 장면 " + missing + ")");
			}

			context.waitTick();
		}

		return shots.stream().map(CompletableFuture::join).toArray(Path[]::new);
	}

	/**
	 * Util 이 지금 쓰는 시계 (멈췄던 시계를 되돌릴 때 쓴다). Util.timeSource() 는 늘 지금 시계를 거쳐 읽는 시계를 돌려주므로 되돌리는 데 쓸 수 없어서
	 * (그것으로 되돌리면 자기 자신을 읽는다) 비공개 필드를 읽는다. 26.3 은 난독화되지 않아 이름으로 찾는다.
	 */
	static TimeSource.NanoTimeSource utilClock() {
		try {
			Field field = Util.class.getDeclaredField("timeSource");
			field.setAccessible(true);
			return (TimeSource.NanoTimeSource) field.get(null);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("Util 의 시계를 읽을 수 없습니다", e);
		}
	}

	/**
	 * 게임이 보는 창 활성 값(Minecraft#isWindowActive)을 바꾼다. 26.3 에는 1.21.4 의 Minecraft#setWindowActive 가 없고 창(Window)의 포커스 값을 그대로 쓰며,
	 * 게임 테스트(Fabric)는 실제 포커스 이벤트를 막아 둔다. 그래서 그 값(Window 의 비공개 필드 focused)을 바꾼다. 26.3 은 난독화되지 않아 이름으로 찾는다.
	 */
	static void setWindowFocused(Minecraft minecraft, boolean focused) {
		try {
			Field field = com.mojang.blaze3d.platform.Window.class.getDeclaredField("focused");
			field.setAccessible(true);
			field.setBoolean(minecraft.getWindow(), focused);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("창 활성 값을 바꿀 수 없습니다", e);
		}
	}

	/** 겉날개 스왑: 기본으로 켜져 있지만 키는 정해져 있지 않다 (키를 정하기 전에는 아무 일도 하지 않는다). 키 버튼 목록은 testModuleKeyButton 이 본다. */
	static void testElytraSwapDefaults() {
		check(new ElytraSwapModule().isEnabled(), "겉날개 스왑은 기본으로 켜져 있어야 합니다");
		check(CafeteriaClient.elytraSwapKey.getDefaultKey().equals(InputConstants.UNKNOWN),
			"겉날개 스왑 키는 기본으로 정해지지 않아야 합니다: " + CafeteriaClient.elytraSwapKey.getDefaultKey().getName());
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겉날개 스왑 testElytraSwapDefaults — 기본 켜짐, 키 없음");
	}

	/**
	 * 핫바에서: 다이아 흉갑을 입고 겉날개가 핫바 3번 칸에 있으면, 한 번 누름에 가슴 칸(메뉴 칸 6)을 버튼 3 으로 SWAP 하는 클릭 한 번으로 겉날개를 입는다 (핫바 3 = 흉갑).
	 * 다시 누르면 같은 클릭으로 흉갑을 다시 입어 처음 상태가 된다.
	 */
	static void testElytraSwapFromHotbar(ClientGameTestContext context, TestInput input, TestServerContext server) {
		ElytraSwapStart start = startElytraSwap(context, server);
		elytraSwapItems(context, server, new ItemStack(Items.DIAMOND_CHESTPLATE), Map.of(3, new ItemStack(Items.ELYTRA)));
		Map<Integer, String> initial = serverSwapSlots(server);

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			swapElytra(context, input, server, clicks, "핫바 3번 칸의 겉날개 입기", 3, ElytraSwapModule.Result.ELYTRA, "0:6:3:SWAP");
			swapElytra(context, input, server, clicks, "다시 눌러 핫바 3번 칸의 흉갑 입기", 3, ElytraSwapModule.Result.CHESTPLATE, "0:6:3:SWAP");
		}

		check(serverSwapSlots(server).equals(initial), "두 번 눌렀는데 처음 상태가 아닙니다: " + serverSwapSlots(server) + " (처음 " + initial + ")");
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겉날개 스왑 testElytraSwapFromHotbar — 핫바에서 클릭 한 번, 다시 누르면 처음 상태");
		finishElytraSwap(context, server, start);
	}

	/**
	 * 인벤토리에서: 다이아 흉갑을 입고 겉날개가 인벤토리 20번 칸, 핫바 0~4 가 찬 칸이면 첫 빈 핫바 칸 5 를 거쳐 SWAP 세 번 (20↔핫바 5, 가슴 칸↔핫바 5, 20↔핫바 5).
	 * 끝나면 가슴 칸 = 겉날개, 20 = 흉갑이고 핫바 5 는 처음처럼 비어 있다. 고른 칸은 찬 칸(0)으로 해서, 거쳐 가는 칸이 고른 칸이 아니라 첫 빈 칸인지도 본다.
	 */
	static void testElytraSwapFromInventory(ClientGameTestContext context, TestInput input, TestServerContext server) {
		ElytraSwapStart start = startElytraSwap(context, server);
		Map<Integer, ItemStack> items = new java.util.HashMap<>();

		for (int slot = 0; slot < 5; slot++) {
			items.put(slot, new ItemStack(Items.STONE, slot + 1));
		}

		items.put(20, new ItemStack(Items.ELYTRA));
		elytraSwapItems(context, server, new ItemStack(Items.DIAMOND_CHESTPLATE), items);
		context.runOnClient(minecraft -> minecraft.player.getInventory().setSelectedSlot(0));

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			swapElytra(context, input, server, clicks, "인벤토리 20번 칸의 겉날개 입기", 20, ElytraSwapModule.Result.ELYTRA, "0:20:5:SWAP", "0:6:5:SWAP", "0:20:5:SWAP");
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겉날개 스왑 testElytraSwapFromInventory — 인벤토리에서 첫 빈 핫바 칸을 거쳐 클릭 세 번");
		finishElytraSwap(context, server, start);
	}

	/**
	 * 핫바가 꽉 찼을 때: 핫바 아홉 칸이 모두 다른 물건이고 고른 칸이 2, 겉날개가 인벤토리 30번 칸이면 고른 칸 2 를 거쳐 SWAP 세 번.
	 * 끝나면 핫바 2 의 물건이 처음과 개수·구성요소까지 같다 (ItemStack.matches).
	 */
	static void testElytraSwapFromInventoryFullHotbar(ClientGameTestContext context, TestInput input, TestServerContext server) {
		ElytraSwapStart start = startElytraSwap(context, server);
		List<ItemStack> hotbar = List.of(new ItemStack(Items.STONE, 1), new ItemStack(Items.DIRT, 2), new ItemStack(Items.ARROW, 23), new ItemStack(Items.COBBLESTONE, 4),
			new ItemStack(Items.OAK_PLANKS, 5), new ItemStack(Items.TORCH, 6), new ItemStack(Items.BREAD, 7), new ItemStack(Items.APPLE, 8), new ItemStack(Items.STICK, 9));
		Map<Integer, ItemStack> items = new java.util.HashMap<>();

		for (int slot = 0; slot < hotbar.size(); slot++) {
			items.put(slot, hotbar.get(slot));
		}

		items.put(30, new ItemStack(Items.ELYTRA));
		elytraSwapItems(context, server, new ItemStack(Items.DIAMOND_CHESTPLATE), items);
		context.runOnClient(minecraft -> minecraft.player.getInventory().setSelectedSlot(2));

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			swapElytra(context, input, server, clicks, "핫바가 꽉 찼을 때 인벤토리 30번 칸의 겉날개 입기", 30, ElytraSwapModule.Result.ELYTRA, "0:30:2:SWAP", "0:6:2:SWAP", "0:30:2:SWAP");
		}

		boolean serverSame = server.computeOnServer(minecraftServer -> ItemStack.matches(minecraftServer.getPlayerList().getPlayers().get(0).getInventory().getItem(2), hotbar.get(2)));
		boolean clientSame = context.computeOnClient(minecraft -> ItemStack.matches(minecraft.player.getInventory().getItem(2), hotbar.get(2)));
		check(serverSame && clientSame, "핫바가 꽉 찼을 때 거쳐 간 고른 칸(2)의 물건이 처음과 다릅니다 (서버 같음, 클라이언트 같음): " + serverSame + ", " + clientSame);
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겉날개 스왑 testElytraSwapFromInventoryFullHotbar — 핫바가 꽉 차면 고른 칸을 거치고 그 칸의 물건은 그대로");
		finishElytraSwap(context, server, start);
	}

	/** 가슴 칸이 비어 있으면: 겉날개가 핫바 0 에 있을 때 가슴 칸(6)을 버튼 0 으로 SWAP 한 번에 겉날개를 입는다 (핫바 0 은 빈다). */
	static void testElytraSwapEmptyChest(ClientGameTestContext context, TestInput input, TestServerContext server) {
		ElytraSwapStart start = startElytraSwap(context, server);
		elytraSwapItems(context, server, ItemStack.EMPTY, Map.of(0, new ItemStack(Items.ELYTRA)));

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			swapElytra(context, input, server, clicks, "빈 가슴 칸에 핫바 0번 칸의 겉날개 입기", 0, ElytraSwapModule.Result.ELYTRA, "0:6:0:SWAP");
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겉날개 스왑 testElytraSwapEmptyChest — 빈 가슴 칸에 클릭 한 번");
		finishElytraSwap(context, server, start);
	}

	/**
	 * 되돌릴 흉갑을 점수로 고르기: 겉날개를 입고(서버 명령으로 입힘) 철 흉갑이 핫바 1, 네더라이트 흉갑이 인벤토리 15 에 있으면 방어가 높은 네더라이트를 입는다
	 * (첫 빈 핫바 칸 0 을 거쳐 SWAP 세 번). 핫바의 철 흉갑이 클릭은 적지만 점수가 먼저다.
	 * 앞 검사들이 기억시킨(마지막으로 벗긴) 다이아 흉갑은 없으므로 기억이 아니라 점수로 고른 것이다.
	 */
	static void testElytraSwapBestChestplate(ClientGameTestContext context, TestInput input, TestServerContext server) {
		ElytraSwapStart start = startElytraSwap(context, server);
		elytraSwapItems(context, server, ItemStack.EMPTY, Map.of(1, new ItemStack(Items.IRON_CHESTPLATE), 15, new ItemStack(Items.NETHERITE_CHESTPLATE)));
		server.runCommand("item replace entity @a armor.chest with minecraft:elytra");
		context.waitFor(minecraft -> minecraft.player.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA));

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			swapElytra(context, input, server, clicks, "철 흉갑(핫바 1)과 네더라이트 흉갑(인벤토리 15)이 있을 때 흉갑 입기", 15, ElytraSwapModule.Result.CHESTPLATE,
				"0:15:0:SWAP", "0:6:0:SWAP", "0:15:0:SWAP");
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겉날개 스왑 testElytraSwapBestChestplate — 기억한 흉갑이 없으면 방어가 높은 흉갑");
		finishElytraSwap(context, server, start);
	}

	/**
	 * 방금 벗은 흉갑으로 되돌리기: 철 흉갑을 입고 겉날개가 핫바 0, 더 좋은 다이아 흉갑이 인벤토리 15 에 있을 때 누르면 겉날개 (핫바 0 = 철 흉갑),
	 * 다시 누르면 다이아가 아니라 방금 벗은 철 흉갑을 다시 입는다.
	 */
	static void testElytraSwapReturnsSameChestplate(ClientGameTestContext context, TestInput input, TestServerContext server) {
		ElytraSwapStart start = startElytraSwap(context, server);
		elytraSwapItems(context, server, new ItemStack(Items.IRON_CHESTPLATE), Map.of(0, new ItemStack(Items.ELYTRA), 15, new ItemStack(Items.DIAMOND_CHESTPLATE)));

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			swapElytra(context, input, server, clicks, "철 흉갑을 입고 핫바 0번 칸의 겉날개 입기", 0, ElytraSwapModule.Result.ELYTRA, "0:6:0:SWAP");
			swapElytra(context, input, server, clicks, "다시 눌러 방금 벗은 철 흉갑(핫바 0) 입기", 0, ElytraSwapModule.Result.CHESTPLATE, "0:6:0:SWAP");
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겉날개 스왑 testElytraSwapReturnsSameChestplate — 더 좋은 흉갑이 있어도 방금 벗은 흉갑");
		finishElytraSwap(context, server, start);
	}

	/**
	 * 부서지기 직전 겉날개: 피해가 최대 − 1 인 겉날개(한 번 더 쓰면 부서진다, 바닐라도 활공을 허락하지 않는다)만 핫바 0 에 있으면 클릭 없이 "쓸 수 있는 겉날개가 없습니다".
	 * 멀쩡한 겉날개를 인벤토리 12 에 더하면 그것을 입는다 (핫바 0 이 차 있으므로 첫 빈 핫바 칸 1 을 거쳐 SWAP 세 번).
	 */
	static void testElytraSwapSkipsBrokenElytra(ClientGameTestContext context, TestInput input, TestServerContext server) {
		ElytraSwapStart start = startElytraSwap(context, server);
		ItemStack broken = new ItemStack(Items.ELYTRA);
		broken.setDamageValue(broken.getMaxDamage() - 1);
		elytraSwapItems(context, server, new ItemStack(Items.DIAMOND_CHESTPLATE), Map.of(0, broken));

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			swapElytra(context, input, server, clicks, "부서지기 직전 겉날개만 있을 때", -1, ElytraSwapModule.Result.NO_ELYTRA);
			server.runOnServer(minecraftServer -> minecraftServer.getPlayerList().getPlayers().get(0).getInventory().setItem(12, new ItemStack(Items.ELYTRA)));
			context.waitFor(minecraft -> minecraft.player.getInventory().getItem(12).is(Items.ELYTRA));
			swapElytra(context, input, server, clicks, "멀쩡한 겉날개(인벤토리 12)를 더했을 때", 12, ElytraSwapModule.Result.ELYTRA, "0:12:1:SWAP", "0:6:1:SWAP", "0:12:1:SWAP");
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겉날개 스왑 testElytraSwapSkipsBrokenElytra — 부서지기 직전 겉날개는 입지 않음");
		finishElytraSwap(context, server, start);
	}

	/**
	 * 귀속 저주가 걸린 흉갑은 입지 않는다 (입으면 다시 벗지 못한다): 겉날개를 입고 귀속 저주 다이아 흉갑이 핫바 0, 철 흉갑이 인벤토리 10 에 있으면
	 * 방어가 더 높은 다이아가 아니라 철 흉갑을 입는다 (첫 빈 핫바 칸 1 을 거쳐 SWAP 세 번). 철 흉갑을 치우고 벗었던 겉날개를 다시 입힌 뒤 누르면 클릭 없이 "흉갑이 없습니다".
	 */
	static void testElytraSwapSkipsCursedCandidate(ClientGameTestContext context, TestInput input, TestServerContext server) {
		ElytraSwapStart start = startElytraSwap(context, server);
		ItemStack cursed = server.computeOnServer(minecraftServer -> bindingCursed(minecraftServer, Items.DIAMOND_CHESTPLATE));
		elytraSwapItems(context, server, new ItemStack(Items.ELYTRA), Map.of(0, cursed, 10, new ItemStack(Items.IRON_CHESTPLATE)));

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			swapElytra(context, input, server, clicks, "귀속 저주 다이아 흉갑(핫바 0)과 철 흉갑(인벤토리 10)이 있을 때", 10, ElytraSwapModule.Result.CHESTPLATE,
				"0:10:1:SWAP", "0:6:1:SWAP", "0:10:1:SWAP");
			// 입은 철 흉갑을 치우고, 벗어서 인벤토리 10 에 간 겉날개를 다시 입힌다.
			server.runOnServer(minecraftServer -> {
				Inventory inventory = minecraftServer.getPlayerList().getPlayers().get(0).getInventory();
				inventory.setItem(ELYTRA_SWAP_CHEST, inventory.getItem(10));
				inventory.setItem(10, ItemStack.EMPTY);
			});
			context.waitFor(minecraft -> minecraft.player.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA) && minecraft.player.getInventory().getItem(10).isEmpty());
			swapElytra(context, input, server, clicks, "귀속 저주 흉갑만 있을 때", -1, ElytraSwapModule.Result.NO_CHESTPLATE);
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겉날개 스왑 testElytraSwapSkipsCursedCandidate — 귀속 저주 흉갑은 입지 않음");
		finishElytraSwap(context, server, start);
	}

	/** 귀속 저주가 걸린 흉갑을 입고 있으면 벗을 수 없으므로, 겉날개가 핫바 0 에 있어도 클릭 없이 "귀속 저주 때문에 벗을 수 없습니다". 가슴 칸은 그대로다. */
	static void testElytraSwapBinding(ClientGameTestContext context, TestInput input, TestServerContext server) {
		ElytraSwapStart start = startElytraSwap(context, server);
		ItemStack cursed = server.computeOnServer(minecraftServer -> bindingCursed(minecraftServer, Items.DIAMOND_CHESTPLATE));
		elytraSwapItems(context, server, cursed, Map.of(0, new ItemStack(Items.ELYTRA)));

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			swapElytra(context, input, server, clicks, "귀속 저주 흉갑을 입고 있을 때", -1, ElytraSwapModule.Result.BINDING);
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겉날개 스왑 testElytraSwapBinding — 귀속 저주 흉갑을 입었으면 벗지 않음");
		finishElytraSwap(context, server, start);
	}

	/**
	 * 동작하지 않을 때: 인벤토리 화면을 연 채 누르거나, 누른 틱에 인벤토리 화면이 열리거나 (같은 틱에 인벤토리 키), 모듈이 꺼져 있으면
	 * 클릭이 없고 인벤토리와 결과(lastResult)가 그대로다. 모듈을 다시 켠 뒤에도 꺼져 있을 때의 누름으로 바꿔 입지 않는다 (쌓이지 않는다).
	 */
	static void testElytraSwapBlocked(ClientGameTestContext context, TestInput input, TestServerContext server) {
		ElytraSwapStart start = startElytraSwap(context, server);
		elytraSwapItems(context, server, new ItemStack(Items.DIAMOND_CHESTPLATE), Map.of(0, new ItemStack(Items.ELYTRA)));
		Map<Integer, String> before = serverSwapSlots(server);
		ElytraSwapModule.Result last = context.computeOnClient(minecraft -> ((ElytraSwapModule) Modules.ELYTRA_SWAP).lastResult());

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			// 1) 인벤토리 화면을 연 채 누름.
			context.setScreen(() -> new InventoryScreen(Minecraft.getInstance().player));
			input.pressKey(CafeteriaClient.elytraSwapKey);
			context.waitTicks(5);
			checkElytraSwapIgnored(context, server, clicks, before, last, "인벤토리 화면을 연 채 눌렀는데");
			context.setScreen(() -> null);
			context.waitTicks(5);
			checkElytraSwapIgnored(context, server, clicks, before, last, "인벤토리 화면을 연 채 누르고 닫았는데");

			// 2) 같은 틱에 인벤토리 키도 누름 (pressKey 가 그 틱을 보낸다): 누름은 세어졌지만 그 틱 끝(모듈의 틱)에는 화면이 열려 있다.
			input.holdKey(CafeteriaClient.elytraSwapKey);
			input.pressKey(options -> options.keyInventory);
			input.releaseKey(CafeteriaClient.elytraSwapKey);
			check(context.computeOnClient(minecraft -> minecraft.gui.screen() instanceof InventoryScreen), "인벤토리 키를 눌렀는데 그 틱에 인벤토리가 열리지 않았습니다");
			context.waitTicks(5);
			checkElytraSwapIgnored(context, server, clicks, before, last, "누른 틱에 인벤토리 화면이 열렸는데");
			context.setScreen(() -> null);
			context.waitTicks(5);
			checkElytraSwapIgnored(context, server, clicks, before, last, "누른 틱에 연 인벤토리 화면을 닫았는데");

			// 3) 모듈을 끄고 누름. 다시 켠 뒤 누르지 않고 기다려도 바꿔 입지 않는다.
			context.runOnClient(minecraft -> Modules.ELYTRA_SWAP.setEnabled(false));
			input.pressKey(CafeteriaClient.elytraSwapKey);
			context.waitTicks(5);
			checkElytraSwapIgnored(context, server, clicks, before, last, "모듈이 꺼져 있는데");
			context.runOnClient(minecraft -> Modules.ELYTRA_SWAP.setEnabled(true));
			context.waitTicks(5);
			checkElytraSwapIgnored(context, server, clicks, before, last, "꺼져 있을 때 누르고 모듈을 다시 켰는데");
		} finally {
			context.runOnClient(minecraft -> Modules.ELYTRA_SWAP.setEnabled(true));
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겉날개 스왑 testElytraSwapBlocked — 화면이 열렸거나 모듈이 꺼져 있으면 동작하지 않고 누름이 쌓이지 않음 (결과 {})", last);
		finishElytraSwap(context, server, start);
	}

	/**
	 * 최대 묶음 수보다 많이 든 물건 (서버·플러그인이 만들 수 있다). 바닐라 SWAP 은 그런 묶음을 나누고, 인벤토리가 차 있으면 밀려난 물건을 땅에 떨어뜨린다.
	 *  1) 인벤토리 36칸이 다 찼고 고른 칸(거쳐 갈 핫바 칸) 2 에 다이아 칼 2개(최대 1개)가 한 칸에 있으면, 다이아 흉갑을 입고 겉날개가 인벤토리 20 에 있어도
	 *     클릭을 보내지 않는다: 인벤토리·결과(lastResult) 그대로, 안내 없음, 플레이어 둘레에 떨어진 물건 없음.
	 *  2) 입은 가슴 칸 물건이 그런 묶음(다이아 흉갑 2개)이어도 클릭을 보내지 않는다 (겉날개가 핫바 0 에 있어도).
	 *  3) 그런 묶음의 겉날개(2개)는 후보가 아니다: 그것만 있으면 클릭 없이 "쓸 수 있는 겉날개가 없습니다".
	 */
	static void testElytraSwapOversizedStack(ClientGameTestContext context, TestInput input, TestServerContext server) {
		ElytraSwapStart start = startElytraSwap(context, server);
		Map<Integer, ItemStack> full = new java.util.HashMap<>();

		for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
			full.put(slot, new ItemStack(Items.STONE, slot + 1));
		}

		full.put(2, new ItemStack(Items.DIAMOND_SWORD, 2));
		full.put(20, new ItemStack(Items.ELYTRA));
		elytraSwapItems(context, server, new ItemStack(Items.DIAMOND_CHESTPLATE), full);
		context.runOnClient(minecraft -> minecraft.player.getInventory().setSelectedSlot(2));
		ElytraSwapModule.Result last = context.computeOnClient(minecraft -> ((ElytraSwapModule) Modules.ELYTRA_SWAP).lastResult());
		int droppedBefore = itemEntitiesNearPlayer(server);

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			Map<Integer, String> before = serverSwapSlots(server);
			input.pressKey(CafeteriaClient.elytraSwapKey);
			context.waitTicks(5);
			checkElytraSwapIgnored(context, server, clicks, before, last, "거쳐 갈 고른 칸에 최대보다 많이 든 묶음이 있는데");
			int dropped = itemEntitiesNearPlayer(server);
			check(dropped == droppedBefore, "거쳐 갈 고른 칸에 최대보다 많이 든 묶음이 있을 때 물건이 땅에 떨어졌습니다: 둘레의 물건 " + droppedBefore + " → " + dropped);

			elytraSwapItems(context, server, new ItemStack(Items.DIAMOND_CHESTPLATE, 2), Map.of(0, new ItemStack(Items.ELYTRA)));
			Map<Integer, String> wornBefore = serverSwapSlots(server);
			input.pressKey(CafeteriaClient.elytraSwapKey);
			context.waitTicks(5);
			checkElytraSwapIgnored(context, server, clicks, wornBefore, last, "입은 가슴 칸 물건이 최대보다 많이 든 묶음인데");

			elytraSwapItems(context, server, new ItemStack(Items.DIAMOND_CHESTPLATE), Map.of(0, new ItemStack(Items.ELYTRA, 2)));
			swapElytra(context, input, server, clicks, "최대보다 많이 든 겉날개 묶음만 있을 때", -1, ElytraSwapModule.Result.NO_ELYTRA);
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겉날개 스왑 testElytraSwapOversizedStack — 최대보다 많이 든 묶음은 나누지 않음 (클릭 없음, 떨어진 물건 없음)");
		finishElytraSwap(context, server, start);
	}

	/** 서버에서 플레이어 둘레 8칸 안에 떨어져 있는 물건(아이템 엔티티)의 수. */
	static int itemEntitiesNearPlayer(TestServerContext server) {
		return server.computeOnServer(minecraftServer -> {
			var player = minecraftServer.getPlayerList().getPlayers().get(0);
			return player.level().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(8.0)).size();
		});
	}

	/**
	 * 개수가 2 이상인 후보 (최대 묶음 수를 바꿔 겹쳐 든 흉갑·겉날개, 서버·데이터팩이 만들 수 있다): 가슴 칸에는 하나만 들어가므로 그런 묶음을 SWAP 하면
	 * 바닐라가 하나만 입히고, 입고 있던 물건을 인벤토리에 넣거나 인벤토리가 차 있으면 땅에 떨어뜨린다. 그래서 최대보다 많지 않아도 후보가 아니다.
	 * 겉날개를 입고, 하나뿐인 흉갑이 최대 2개까지 겹치는 다이아 흉갑 2개 묶음으로 핫바 0 에 있고 인벤토리의 나머지 칸이 다 찼으면
	 * 누름에 클릭 없이 "흉갑이 없습니다": 인벤토리·가슴 칸 그대로, 플레이어 둘레에 떨어진 물건 없음.
	 */
	static void testElytraSwapStackedChestplate(ClientGameTestContext context, TestInput input, TestServerContext server) {
		ElytraSwapStart start = startElytraSwap(context, server);
		// 바닐라는 내구도가 있는 물건을 겹치지 못하게 한다 (/give 도 거절한다). 서버가 만들 수 있는 모양대로 내구도를 빼고 최대 묶음 수를 2 로 한다.
		ItemStack stacked = new ItemStack(Items.DIAMOND_CHESTPLATE, 2);
		stacked.remove(DataComponents.MAX_DAMAGE);
		stacked.set(DataComponents.MAX_STACK_SIZE, 2);
		Map<Integer, ItemStack> full = new java.util.HashMap<>();

		for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
			full.put(slot, new ItemStack(Items.STONE, slot + 1));
		}

		full.put(0, stacked);
		elytraSwapItems(context, server, new ItemStack(Items.ELYTRA), full);
		int droppedBefore = itemEntitiesNearPlayer(server);

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			swapElytra(context, input, server, clicks, "하나뿐인 흉갑이 최대 2개까지 겹치는 2개 묶음일 때", -1, ElytraSwapModule.Result.NO_CHESTPLATE);
		}

		int dropped = itemEntitiesNearPlayer(server);
		check(dropped == droppedBefore, "하나뿐인 흉갑이 2개 묶음일 때 물건이 땅에 떨어졌습니다: 둘레의 물건 " + droppedBefore + " → " + dropped);
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겉날개 스왑 testElytraSwapStackedChestplate — 2개 이상 겹친 흉갑은 입지 않음 (클릭 없음, 떨어진 물건 없음)");
		finishElytraSwap(context, server, start);
	}

	/**
	 * 개수가 2 이상인 겉날개도 후보가 아니다 (2개 이상 겹친 흉갑과 같은 까닭): 다이아 흉갑을 입고, 하나뿐인 겉날개가 최대 2개까지 겹치는 2개 묶음으로
	 * 핫바 0 에 있으면 누름에 클릭 없이 "쓸 수 있는 겉날개가 없습니다". 이 규칙이 없으면 핫바에서 입는 클릭 한 번을 보낸다.
	 */
	static void testElytraSwapStackedElytra(ClientGameTestContext context, TestInput input, TestServerContext server) {
		ElytraSwapStart start = startElytraSwap(context, server);
		// 2개 이상 겹친 흉갑 검사와 같이, 서버가 만들 수 있는 모양대로 내구도를 빼고 최대 묶음 수를 2 로 한다.
		ItemStack stacked = new ItemStack(Items.ELYTRA, 2);
		stacked.remove(DataComponents.MAX_DAMAGE);
		stacked.set(DataComponents.MAX_STACK_SIZE, 2);
		elytraSwapItems(context, server, new ItemStack(Items.DIAMOND_CHESTPLATE), Map.of(0, stacked));

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			swapElytra(context, input, server, clicks, "하나뿐인 겉날개가 최대 2개까지 겹치는 2개 묶음일 때", -1, ElytraSwapModule.Result.NO_ELYTRA);
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겉날개 스왑 testElytraSwapStackedElytra — 2개 이상 겹친 겉날개는 입지 않음 (클릭 없음)");
		finishElytraSwap(context, server, start);
	}

	/**
	 * 다른 키 설정과 같은 키여도: 겉날개 스왑 키와 바닐라 "핫바 저장"(key.saveToolbarActivator, 혼자 누르면 아무 일도 하지 않음)을 같은 키에 묶고 누르면 바꿔 입는다.
	 * 바닐라는 키 하나에 키 설정 하나만 이어 주므로 겹친 쪽은 눌림을 받지 못할 수 있다. 끝나면 두 키를 기본으로 되돌린다.
	 */
	static void testElytraSwapSharedKey(ClientGameTestContext context, TestInput input, TestServerContext server) {
		ElytraSwapStart start = startElytraSwap(context, server);
		elytraSwapItems(context, server, new ItemStack(Items.DIAMOND_CHESTPLATE), Map.of(0, new ItemStack(Items.ELYTRA)));
		context.runOnClient(minecraft -> {
			minecraft.options.keySaveHotbarActivator.setKey(KeyMappingHelper.getBoundKeyOf(CafeteriaClient.elytraSwapKey));
			KeyMapping.resetMapping();
		});

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			swapElytra(context, input, server, clicks, "핫바 저장과 같은 키로 겉날개 입기", 0, ElytraSwapModule.Result.ELYTRA, "0:6:0:SWAP");
		} finally {
			context.runOnClient(minecraft -> {
				minecraft.options.keySaveHotbarActivator.setKey(minecraft.options.keySaveHotbarActivator.getDefaultKey());
				KeyMapping.resetMapping();
			});
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겉날개 스왑 testElytraSwapSharedKey — 핫바 저장과 같은 키여도 동작");
		finishElytraSwap(context, server, start);
	}

	/**
	 * 한 틱에 두 번 누르면 두 번 바꾼다 (클라이언트가 클릭 결과를 바로 반영하므로 두 번째는 되돌리기다): 다이아 흉갑을 입고 겉날개가 인벤토리 20 에 있을 때
	 * 같은 틱에 두 번 누르면 첫 빈 핫바 칸 0 을 거쳐 겉날개를 입는 SWAP 세 번과 방금 벗은 흉갑을 다시 입는 SWAP 세 번을 보낸다.
	 * 누른 틱이 끝났을 때 이미 처음 상태이고 (두 누름을 그 틱에 모두 처리했다), 서버도 처음 상태가 된다.
	 */
	static void testElytraSwapDoublePress(ClientGameTestContext context, TestInput input, TestServerContext server) {
		ElytraSwapStart start = startElytraSwap(context, server);
		elytraSwapItems(context, server, new ItemStack(Items.DIAMOND_CHESTPLATE), Map.of(20, new ItemStack(Items.ELYTRA)));
		Map<Integer, String> initial = serverSwapSlots(server);
		int count = server.computeOnServer(minecraftServer -> itemCount(minecraftServer.getPlayerList().getPlayers().get(0).getInventory()));
		context.runOnClient(minecraft -> minecraft.gui.hud.setOverlayMessage(Component.empty(), false));

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			// pressKey 는 누를 때마다 한 틱을 보내므로, 키를 두 번 눌렀다 뗀 뒤 한 틱만 보낸다.
			input.holdKey(CafeteriaClient.elytraSwapKey);
			input.releaseKey(CafeteriaClient.elytraSwapKey);
			input.holdKey(CafeteriaClient.elytraSwapKey);
			input.releaseKey(CafeteriaClient.elytraSwapKey);
			context.waitTick();
			Map<Integer, String> afterTick = clientSwapSlots(context);
			ElytraSwapModule.Result result = context.computeOnClient(minecraft -> ((ElytraSwapModule) Modules.ELYTRA_SWAP).lastResult());
			check(afterTick.equals(initial) && result == ElytraSwapModule.Result.CHESTPLATE,
				"한 틱에 두 번 눌렀는데 그 틱에 두 번 바꾸지 않았습니다: 클라이언트 " + afterTick + " (처음 " + initial + "), 결과 " + result);
			// 끝 상태가 처음과 같아서 인벤토리로는 서버가 처리한 때를 알 수 없다. 넉넉히 기다린다.
			context.waitTicks(10);
			List<String> sent = clicks.take();
			List<String> want = List.of("0:20:0:SWAP", "0:6:0:SWAP", "0:20:0:SWAP", "0:20:0:SWAP", "0:6:0:SWAP", "0:20:0:SWAP");
			check(sent.equals(want), "한 틱에 두 번 눌렀을 때 서버로 보낸 클릭이 다릅니다: " + sent + " (기대 " + want + ")");
		}

		Map<Integer, String> serverShown = serverSwapSlots(server);
		Map<Integer, String> clientShown = clientSwapSlots(context);
		check(serverShown.equals(initial) && clientShown.equals(initial),
			"한 틱에 두 번 누른 뒤 처음 상태가 아닙니다: 서버 " + serverShown + ", 클라이언트 " + clientShown + " (처음 " + initial + ")");
		boolean clientCarried = context.computeOnClient(minecraft -> minecraft.player.inventoryMenu.getCarried().isEmpty());
		boolean serverCarried = server.computeOnServer(minecraftServer -> minecraftServer.getPlayerList().getPlayers().get(0).inventoryMenu.getCarried().isEmpty());
		check(clientCarried && serverCarried, "한 틱에 두 번 누른 뒤 커서에 물건이 남았습니다 (클라이언트 빔, 서버 빔): " + clientCarried + ", " + serverCarried);
		int after = server.computeOnServer(minecraftServer -> itemCount(minecraftServer.getPlayerList().getPlayers().get(0).getInventory()));
		check(after == count, "한 틱에 두 번 누른 뒤 물건 개수 합(가슴 칸 포함)이 달라졌습니다: " + count + " → " + after);
		String notice = elytraSwapNotice(context);
		check(notice == null, "한 틱에 두 번 바꿔 입었는데 안내가 떴습니다: " + notice);
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겉날개 스왑 testElytraSwapDoublePress — 한 틱에 두 번 누르면 그 틱에 두 번 바꿔 처음 상태");
		finishElytraSwap(context, server, start);
	}

	/**
	 * 크리에이티브에서는 귀속 저주가 걸린 흉갑도 벗고 입는다 (바닐라 갑옷 칸과 같다): 귀속 저주 다이아 흉갑을 입고 겉날개가 핫바 0 에 있으면
	 * 안내 없이 겉날개를 입고 (클릭 한 번), 다시 누르면 그 흉갑을 후보로 보고 다시 입는다. 끝나면 서바이벌로 되돌린다.
	 */
	static void testElytraSwapCreative(ClientGameTestContext context, TestInput input, TestServerContext server) {
		ElytraSwapStart start = startElytraSwap(context, server);
		ItemStack cursed = server.computeOnServer(minecraftServer -> bindingCursed(minecraftServer, Items.DIAMOND_CHESTPLATE));
		elytraSwapItems(context, server, cursed, Map.of(0, new ItemStack(Items.ELYTRA)));

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			server.runCommand("gamemode creative @a");
			// 클라이언트는 크리에이티브인지를 플레이어 목록의 게임 모드로 본다. 게임 모드 알림과 따로 오므로 둘 다 기다린다 (startElytraSwap 과 같다).
			context.waitFor(minecraft -> minecraft.gameMode.getPlayerMode() == GameType.CREATIVE && minecraft.player.isCreative());
			swapElytra(context, input, server, clicks, "크리에이티브에서 귀속 저주 흉갑을 입고 핫바 0번 칸의 겉날개 입기", 0, ElytraSwapModule.Result.ELYTRA, "0:6:0:SWAP");
			swapElytra(context, input, server, clicks, "크리에이티브에서 다시 눌러 귀속 저주 흉갑(핫바 0) 입기", 0, ElytraSwapModule.Result.CHESTPLATE, "0:6:0:SWAP");
		} finally {
			server.runCommand("gamemode survival @a");
			context.waitFor(minecraft -> minecraft.gameMode.getPlayerMode() == GameType.SURVIVAL && !minecraft.player.isCreative());
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겉날개 스왑 testElytraSwapCreative — 크리에이티브에서는 귀속 저주 흉갑도 벗고 입음");
		finishElytraSwap(context, server, start);
	}

	/**
	 * 흉갑의 방어가 같으면 방어 강도가 높은 것: 겉날개를 입고 다이아 흉갑(방어 8, 강도 2)이 핫바 1, 네더라이트 흉갑(방어 8, 강도 3)이 인벤토리 15 에 있으면
	 * 네더라이트를 입는다 (첫 빈 핫바 칸 0 을 거쳐 SWAP 세 번). 강도를 보지 않으면 점수가 같아 핫바의 다이아가 먼저다.
	 * 앞 검사들이 기억시킨(마지막으로 벗긴) 흉갑이 고르기에 끼지 않게, 먼저 가죽 흉갑을 입고 겉날개로 바꿔 기억을 가죽 흉갑으로 한다.
	 */
	static void testElytraSwapToughnessTieBreak(ClientGameTestContext context, TestInput input, TestServerContext server) {
		ElytraSwapStart start = startElytraSwap(context, server);
		elytraSwapItems(context, server, new ItemStack(Items.LEATHER_CHESTPLATE), Map.of(0, new ItemStack(Items.ELYTRA)));

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			swapElytra(context, input, server, clicks, "기억을 가죽 흉갑으로 하려고 겉날개 입기", 0, ElytraSwapModule.Result.ELYTRA, "0:6:0:SWAP");
			elytraSwapItems(context, server, new ItemStack(Items.ELYTRA), Map.of(1, new ItemStack(Items.DIAMOND_CHESTPLATE), 15, new ItemStack(Items.NETHERITE_CHESTPLATE)));
			swapElytra(context, input, server, clicks, "다이아 흉갑(핫바 1, 강도 2)과 네더라이트 흉갑(인벤토리 15, 강도 3)이 있을 때 흉갑 입기", 15,
				ElytraSwapModule.Result.CHESTPLATE, "0:15:0:SWAP", "0:6:0:SWAP", "0:15:0:SWAP");
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겉날개 스왑 testElytraSwapToughnessTieBreak — 방어가 같으면 방어 강도가 높은 흉갑");
		finishElytraSwap(context, server, start);
	}

	/**
	 * 흉갑의 방어와 방어 강도가 같으면 마법이 부여된 것: 겉날개를 입고 철 흉갑이 핫바 1, 내구성 I 철 흉갑이 인벤토리 15 에 있으면 마법이 부여된 쪽을 입는다
	 * (첫 빈 핫바 칸 0 을 거쳐 SWAP 세 번). 마법 부여를 보지 않으면 점수가 같아 핫바의 철 흉갑이 먼저다. 기억은 방어 강도 검사처럼 가죽 흉갑으로 해 둔다.
	 */
	static void testElytraSwapEnchantedTieBreak(ClientGameTestContext context, TestInput input, TestServerContext server) {
		ElytraSwapStart start = startElytraSwap(context, server);
		ItemStack enchanted = server.computeOnServer(minecraftServer -> {
			ItemStack stack = new ItemStack(Items.IRON_CHESTPLATE);
			stack.enchant(minecraftServer.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.UNBREAKING), 1);
			return stack;
		});
		elytraSwapItems(context, server, new ItemStack(Items.LEATHER_CHESTPLATE), Map.of(0, new ItemStack(Items.ELYTRA)));

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			swapElytra(context, input, server, clicks, "기억을 가죽 흉갑으로 하려고 겉날개 입기", 0, ElytraSwapModule.Result.ELYTRA, "0:6:0:SWAP");
			elytraSwapItems(context, server, new ItemStack(Items.ELYTRA), Map.of(1, new ItemStack(Items.IRON_CHESTPLATE), 15, enchanted));
			swapElytra(context, input, server, clicks, "철 흉갑(핫바 1)과 내구성 I 철 흉갑(인벤토리 15)이 있을 때 흉갑 입기", 15, ElytraSwapModule.Result.CHESTPLATE,
				"0:15:0:SWAP", "0:6:0:SWAP", "0:15:0:SWAP");
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겉날개 스왑 testElytraSwapEnchantedTieBreak — 방어와 방어 강도가 같으면 마법이 부여된 흉갑");
		finishElytraSwap(context, server, start);
	}

	/**
	 * 핫바가 꽉 차고 고른 칸의 물건이 가슴 칸에 입는 물건이면 그 칸을 거치지 않는다. 서버가 첫 클릭만 거절하면 두 번째 클릭이 거쳐 가는 칸의 물건을 입히는데,
	 * 귀속 저주가 걸린 것이면 다시 벗지 못하기 때문이다.
	 *  1) 다이아 흉갑을 입고 하나뿐인 겉날개가 인벤토리 25 에 있고, 핫바가 금 흉갑(0), 다이아 칼 2개(1, 최대 1개), 귀속 저주 철 흉갑(2, 고른 칸), 돌(3~8)로
	 *     꽉 찼으면, 가슴 칸에 입지 않고 최대보다 많이 들지 않은 물건이 든 핫바 칸 중 첫째인 3 을 거쳐 SWAP 세 번. 고른 칸 2 의 물건은 그대로다.
	 *  2) 핫바가 모두 가슴 칸에 입는 물건이나 최대보다 많이 든 묶음이면 클릭을 보내지 않는다: 인벤토리·결과(lastResult) 그대로, 안내 없음.
	 * 두 경우 모두 플레이어 둘레에 떨어진 물건이 없다.
	 */
	static void testElytraSwapFullHotbarWearable(ClientGameTestContext context, TestInput input, TestServerContext server) {
		ElytraSwapStart start = startElytraSwap(context, server);
		ItemStack cursed = server.computeOnServer(minecraftServer -> bindingCursed(minecraftServer, Items.IRON_CHESTPLATE));
		Map<Integer, ItemStack> items = new java.util.HashMap<>();
		items.put(0, new ItemStack(Items.GOLDEN_CHESTPLATE));
		items.put(1, new ItemStack(Items.DIAMOND_SWORD, 2));
		items.put(2, cursed);

		for (int column = 3; column < Inventory.getSelectionSize(); column++) {
			items.put(column, new ItemStack(Items.STONE, column + 1));
		}

		items.put(25, new ItemStack(Items.ELYTRA));
		elytraSwapItems(context, server, new ItemStack(Items.DIAMOND_CHESTPLATE), items);
		context.runOnClient(minecraft -> minecraft.player.getInventory().setSelectedSlot(2));
		int droppedBefore = itemEntitiesNearPlayer(server);

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			swapElytra(context, input, server, clicks, "핫바가 꽉 차고 고른 칸(2)이 귀속 저주 철 흉갑일 때 인벤토리 25번 칸의 겉날개 입기", 25, ElytraSwapModule.Result.ELYTRA,
				"0:25:3:SWAP", "0:6:3:SWAP", "0:25:3:SWAP");

			// 2) 핫바의 나머지 칸(3~8)도 가슴 칸에 입는 물건(철 흉갑)과 최대보다 많이 든 묶음(다이아 칼 2개)으로 바꾼다.
			for (int column = 3; column < Inventory.getSelectionSize(); column++) {
				items.put(column, column % 2 == 0 ? new ItemStack(Items.IRON_CHESTPLATE) : new ItemStack(Items.DIAMOND_SWORD, 2));
			}

			elytraSwapItems(context, server, new ItemStack(Items.DIAMOND_CHESTPLATE), items);
			Map<Integer, String> before = serverSwapSlots(server);
			ElytraSwapModule.Result last = context.computeOnClient(minecraft -> ((ElytraSwapModule) Modules.ELYTRA_SWAP).lastResult());
			input.pressKey(CafeteriaClient.elytraSwapKey);
			context.waitTicks(5);
			checkElytraSwapIgnored(context, server, clicks, before, last, "핫바가 모두 가슴 칸에 입는 물건이나 최대보다 많이 든 묶음인데");
		}

		int dropped = itemEntitiesNearPlayer(server);
		check(dropped == droppedBefore, "핫바가 꽉 찼을 때 물건이 땅에 떨어졌습니다: 둘레의 물건 " + droppedBefore + " → " + dropped);
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겉날개 스왑 testElytraSwapFullHotbarWearable — 핫바가 꽉 차면 가슴 칸에 입는 물건이 든 칸은 거치지 않고, 거칠 칸이 없으면 누름을 버림");
		finishElytraSwap(context, server, start);
	}

	/**
	 * 핫바 빠른 변경과 같은 틱에 누르면 기다린다: 다이아 흉갑을 입고 겉날개가 인벤토리 31(줄 2, 열 4)에 있을 때, 핫바 빠른 변경 키를 누른 채 휠 위 1칸(줄 2)과
	 * 겉날개 스왑 키를 한 틱에 넣는다. 그 틱에 핫바 빠른 변경이 묶음(줄 2 ↔ 핫바)을 보내고, 겉날개 스왑은 그 묶음을 보낸 지 10틱이 될 때까지 누름을 미룬다
	 * (서버가 묶음을 되돌리면 예상 배치로 계산한 클릭이 다른 물건에 닿기 때문이다). 10틱째에 버리지 않고 한 번, 겉날개가 와 있는 핫바 4 를 SWAP 한 번으로 입는다.
	 * 그 뒤 확인을 마친 핫바 빠른 변경이 줄을 고치지 않았는지 보고 (겉날개 스왑이 묶음이 건드린 칸을 바꿨다), 휠 아래 1칸으로 제자리에 돌린다.
	 * 최근 묶음이 없으면 바로 바꿔 입는 것은 다른 겉날개 스왑 검사가 본다 (testElytraSwapDoublePress 는 누른 틱에 처리됨을 본다).
	 */
	static void testElytraSwapWaitsForHotbarCycle(ClientGameTestContext context, TestInput input, TestServerContext server) {
		HotbarCycleStart hotbarStart = startHotbarCycle(context, server);
		ElytraSwapStart start = startElytraSwap(context, server);
		elytraSwapItems(context, server, new ItemStack(Items.DIAMOND_CHESTPLATE), Map.of(31, new ItemStack(Items.ELYTRA)));
		Map<Integer, String> before = serverSwapSlots(server);
		String chestplate = before.get(ELYTRA_SWAP_CHEST);
		String elytra = before.get(31);
		Map<Integer, String> waiting = Map.of(4, elytra, ELYTRA_SWAP_CHEST, chestplate);
		Map<Integer, String> expected = Map.of(4, chestplate, ELYTRA_SWAP_CHEST, elytra);
		context.runOnClient(minecraft -> Modules.HOTBAR_CYCLE.setEnabled(true));
		input.holdKey(CafeteriaClient.hotbarCycleKey);
		context.waitTick();

		try (ClickRecorder clicks = new ClickRecorder(context)) {
			ElytraSwapModule.Result last = context.computeOnClient(minecraft -> ((ElytraSwapModule) Modules.ELYTRA_SWAP).lastResult());
			// pressKey 는 한 틱을 보내므로 키를 눌렀다 떼기만 하고, 휠과 함께 한 틱을 보낸다.
			input.scroll(1);
			input.holdKey(CafeteriaClient.elytraSwapKey);
			input.releaseKey(CafeteriaClient.elytraSwapKey);

			// 휠과 누름을 넣은 틱(0)부터 9틱째까지: 묶음은 보냈고 (줄 2, 겉날개는 핫바 4) 겉날개 스왑은 아직 하지 않았다.
			for (int tick = 0; tick < 10; tick++) {
				context.waitTick();
				int row = context.computeOnClient(minecraft -> Modules.HOTBAR_CYCLE.row());
				Map<Integer, String> shown = clientSwapSlots(context);
				ElytraSwapModule.Result result = context.computeOnClient(minecraft -> ((ElytraSwapModule) Modules.ELYTRA_SWAP).lastResult());
				check(row == 2 && shown.equals(waiting) && result == last, "핫바 빠른 변경 묶음을 보낸 지 " + tick + "틱째인데 겉날개 스왑이 기다리지 않았습니다: 줄 " + row
					+ ", 클라이언트 " + shown + " (기대 " + waiting + "), 결과 " + result + " (기대 " + last + ")");
			}

			// 10틱째: 미룬 누름을 처리한다.
			context.waitTick();
			Map<Integer, String> swapped = clientSwapSlots(context);
			ElytraSwapModule.Result result = context.computeOnClient(minecraft -> ((ElytraSwapModule) Modules.ELYTRA_SWAP).lastResult());
			check(swapped.equals(expected) && result == ElytraSwapModule.Result.ELYTRA,
				"핫바 빠른 변경 묶음을 보낸 지 10틱째에 미룬 겉날개 스왑을 하지 않았습니다: 클라이언트 " + swapped + " (기대 " + expected + "), 결과 " + result);

			// 클릭이 서버에 닿아 처리되는 데 몇 틱 걸린다. 그 뒤로 더 보낸 클릭이 없는지도 보려고 조금 더 기다린다.
			for (int tick = 0; tick < 40 && !serverSwapSlots(server).equals(expected); tick++) {
				context.waitTick();
			}

			context.waitTicks(3);
			List<String> sent = clicks.take();
			List<String> want = new ArrayList<>(swapClicks(2));
			want.add("0:6:4:SWAP");
			check(sent.equals(want), "핫바 빠른 변경과 미룬 겉날개 스왑이 서버로 보낸 클릭이 다릅니다: " + sent + " (기대 " + want + ")");
			Map<Integer, String> serverShown = serverSwapSlots(server);
			Map<Integer, String> clientShown = clientSwapSlots(context);
			check(serverShown.equals(expected) && clientShown.equals(expected),
				"미룬 겉날개 스왑 뒤 인벤토리가 다릅니다: 서버 " + serverShown + ", 클라이언트 " + clientShown + " (기대 " + expected + ")");

			// 겉날개 스왑이 묶음이 건드린 칸(핫바 4)을 바꿨으므로 어느 앞부분과도 맞지 않아, 확인을 마친 핫바 빠른 변경은 줄을 고치지 않는다.
			context.waitFor(minecraft -> !Modules.HOTBAR_CYCLE.checking(), 100);
			int[] rows = cycleRows(context);
			check(rows[0] == 2 && rows[1] == 2, "겉날개 스왑 뒤 핫바 빠른 변경이 줄을 고쳤습니다 (지금 줄, 가고 싶은 줄): " + Arrays.toString(rows));
			// 제자리로: 휠 아래 1칸 (줄 2 를 되돌린다. 흉갑은 31 로 간다). 정리하기 전에 그 묶음의 확인도 끝낸다.
			input.scroll(-1);
			context.waitTick();
			context.waitFor(minecraft -> !Modules.HOTBAR_CYCLE.checking(), 100);
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겉날개 스왑 testElytraSwapWaitsForHotbarCycle — 핫바 빠른 변경 묶음과 같은 틱에 누르면 10틱째까지 미뤘다가 한 번 바꿔 입음");
		finishElytraSwap(context, server, start);
		finishHotbarCycle(context, input, server, hotbarStart);
	}

	/** Inventory 기준 가슴 칸 번호: 핫바·인벤토리 36칸 다음의 갑옷 칸(발·다리·가슴·머리) 가운데 가슴 = 38. InventoryMenu 에서는 칸 6 이다. */
	static final int ELYTRA_SWAP_CHEST = Inventory.INVENTORY_SIZE + EquipmentSlot.CHEST.getIndex();

	/** 겉날개 스왑 검사 전의 게임 모드와 고른 핫바 칸. 검사가 끝나면 되돌린다. */
	record ElytraSwapStart(GameType mode, int selected) {
	}

	/**
	 * 겉날개 스왑 검사 준비: 화면을 닫고, 서바이벌로 바꾸고 (귀속 저주가 먹히는 실제 상황), 겉날개 스왑 키를 아무도 쓰지 않는 키에 묶는다.
	 * 모듈은 켜져 있어야 한다 (기본 켜짐). 앞 검사가 끈 채로 끝났으면 여기서 걸린다.
	 */
	static ElytraSwapStart startElytraSwap(ClientGameTestContext context, TestServerContext server) {
		context.setScreen(() -> null);
		check(Modules.ELYTRA_SWAP.isEnabled(), "앞 검사가 겉날개 스왑을 끈 채로 끝났습니다");
		ElytraSwapStart start = context.computeOnClient(minecraft -> new ElytraSwapStart(minecraft.gameMode.getPlayerMode(), minecraft.player.getInventory().getSelectedSlot()));

		if (start.mode() != GameType.SURVIVAL) {
			server.runCommand("gamemode survival @a");
		}

		// 클라이언트는 크리에이티브인지(귀속 저주를 무시하는지)를 플레이어 목록의 게임 모드로 본다. 게임 모드 알림과 따로 오므로 둘 다 기다린다.
		context.waitFor(minecraft -> minecraft.gameMode.getPlayerMode() == GameType.SURVIVAL && !minecraft.player.isCreative());
		int free = freeKey(context);
		context.runOnClient(minecraft -> {
			CafeteriaClient.elytraSwapKey.setKey(InputConstants.Type.KEYBOARD.getOrCreate(free));
			KeyMapping.resetMapping();
		});
		return start;
	}

	/** 겉날개 스왑 검사 정리: 키를 기본(없음)으로, 고른 칸과 게임 모드를 검사 전으로 되돌리고, 인벤토리와 핫바 위 알림을 비운다. */
	static void finishElytraSwap(ClientGameTestContext context, TestServerContext server, ElytraSwapStart start) {
		context.setScreen(() -> null);
		context.runOnClient(minecraft -> {
			CafeteriaClient.elytraSwapKey.setKey(CafeteriaClient.elytraSwapKey.getDefaultKey());
			KeyMapping.resetMapping();
			minecraft.player.getInventory().setSelectedSlot(start.selected());
			minecraft.gui.hud.setOverlayMessage(Component.empty(), false);
		});
		server.runCommand("clear @a");

		if (start.mode() != GameType.SURVIVAL) {
			server.runCommand("gamemode " + start.mode().getName() + " @a");
		}

		context.waitFor(minecraft -> minecraft.player.getInventory().isEmpty() && minecraft.gameMode.getPlayerMode() == start.mode());
	}

	/**
	 * 서버에서 인벤토리를 비우고 가슴 칸에 chest 를, slots 의 칸(Inventory 기준: 핫바 0~8, 인벤토리 9~35)에 그 물건을 복사해 넣는다.
	 * 클라이언트 인벤토리가 서버와 같아질 때까지 기다린다.
	 */
	static void elytraSwapItems(ClientGameTestContext context, TestServerContext server, ItemStack chest, Map<Integer, ItemStack> slots) {
		server.runOnServer(minecraftServer -> {
			Inventory inventory = minecraftServer.getPlayerList().getPlayers().get(0).getInventory();
			inventory.clearContent();
			inventory.setItem(ELYTRA_SWAP_CHEST, chest.copy());
			slots.forEach((slot, stack) -> inventory.setItem(slot, stack.copy()));
		});
		Map<Integer, String> placed = serverSwapSlots(server);
		context.waitFor(minecraft -> swapSlots(minecraft.player.getInventory()).equals(placed));
	}

	/** 귀속 저주를 건 물건. 마법 부여는 서버의 목록에서 가져온다 (서버 스레드에서 부른다). */
	static ItemStack bindingCursed(MinecraftServer minecraftServer, Item item) {
		ItemStack stack = new ItemStack(item);
		stack.enchant(minecraftServer.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.BINDING_CURSE), 1);
		return stack;
	}

	/**
	 * 겉날개 스왑 키를 한 번 누른다 (누른 틱에 처리된다). 그 뒤
	 *  - 서버로 보낸 클릭이 expectedClicks ("메뉴:칸:버튼:종류") 그대로다.
	 *  - 서버와 클라이언트의 인벤토리는 누르기 전에서 가슴 칸과 slot 칸(Inventory 기준, -1 이면 아무것도 바뀌지 않음)의 물건만 서로 바뀌었다.
	 *  - 커서(들고 있는 물건)가 양쪽 모두 비어 있고, 물건 개수 합(가슴 칸 포함)이 누르기 전과 같다.
	 *  - 모듈이 알려 주는 결과(lastResult)가 result 이고, 실패 결과면 핫바 위 알림이 같은 이름의 안내, 성공이면 겉날개 스왑의 안내가 없다.
	 */
	static void swapElytra(ClientGameTestContext context, TestInput input, TestServerContext server, ClickRecorder clicks, String when, int slot,
		ElytraSwapModule.Result result, String... expectedClicks) {
		Map<Integer, String> before = serverSwapSlots(server);
		Map<Integer, String> clientBefore = clientSwapSlots(context);
		check(before.equals(clientBefore), when + ": 누르기 전에 클라이언트와 서버의 인벤토리가 다릅니다: 클라이언트 " + clientBefore + ", 서버 " + before);
		Map<Integer, String> expected = new java.util.TreeMap<>(before);

		if (slot >= 0) {
			String chest = expected.remove(ELYTRA_SWAP_CHEST);
			String other = expected.remove(slot);

			if (other != null) {
				expected.put(ELYTRA_SWAP_CHEST, other);
			}

			if (chest != null) {
				expected.put(slot, chest);
			}
		}

		int count = server.computeOnServer(minecraftServer -> itemCount(minecraftServer.getPlayerList().getPlayers().get(0).getInventory()));
		context.runOnClient(minecraft -> minecraft.gui.hud.setOverlayMessage(Component.empty(), false));
		input.pressKey(CafeteriaClient.elytraSwapKey);

		// 클릭이 서버에 닿아 처리되는 데 몇 틱 걸린다. 그 뒤로 더 보낸 클릭이 없는지도 보려고 조금 더 기다린다.
		for (int tick = 0; tick < 40 && !serverSwapSlots(server).equals(expected); tick++) {
			context.waitTick();
		}

		context.waitTicks(3);
		List<String> sent = clicks.take();
		check(sent.equals(List.of(expectedClicks)), when + ": 서버로 보낸 클릭이 다릅니다: " + sent + " (기대 " + List.of(expectedClicks) + ")");
		Map<Integer, String> serverShown = serverSwapSlots(server);
		Map<Integer, String> clientShown = clientSwapSlots(context);
		check(serverShown.equals(expected) && clientShown.equals(expected),
			when + ": 인벤토리가 다릅니다: 서버 " + serverShown + ", 클라이언트 " + clientShown + " (기대 " + expected + ")");
		boolean clientCarried = context.computeOnClient(minecraft -> minecraft.player.inventoryMenu.getCarried().isEmpty());
		boolean serverCarried = server.computeOnServer(minecraftServer -> minecraftServer.getPlayerList().getPlayers().get(0).inventoryMenu.getCarried().isEmpty());
		check(clientCarried && serverCarried, when + ": 커서에 물건이 남았습니다 (클라이언트 빔, 서버 빔): " + clientCarried + ", " + serverCarried);
		int after = server.computeOnServer(minecraftServer -> itemCount(minecraftServer.getPlayerList().getPlayers().get(0).getInventory()));
		check(after == count, when + ": 물건 개수 합(가슴 칸 포함)이 달라졌습니다: " + count + " → " + after);
		ElytraSwapModule.Result shownResult = context.computeOnClient(minecraft -> ((ElytraSwapModule) Modules.ELYTRA_SWAP).lastResult());
		check(shownResult == result, when + ": 결과가 다릅니다: " + shownResult + " (기대 " + result + ")");
		String notice = elytraSwapNotice(context);
		String wantNotice = switch (result) {
			case NO_ELYTRA -> "cafeteria.message.elytra_swap.no_elytra";
			case NO_CHESTPLATE -> "cafeteria.message.elytra_swap.no_chestplate";
			case BINDING -> "cafeteria.message.elytra_swap.binding";
			case ELYTRA, CHESTPLATE -> null;
		};
		check(java.util.Objects.equals(notice, wantNotice), when + ": 핫바 위 알림이 다릅니다: " + notice + " (기대 " + wantNotice + ")");
	}

	/** 겉날개 스왑이 아무것도 하지 않았다: 서버로 보낸 클릭이 없고, 서버·클라이언트 인벤토리가 before 그대로이며, 결과(lastResult)가 last 그대로이고 안내가 없다. */
	static void checkElytraSwapIgnored(ClientGameTestContext context, TestServerContext server, ClickRecorder clicks, Map<Integer, String> before,
		ElytraSwapModule.Result last, String when) {
		List<String> sent = clicks.take();
		Map<Integer, String> serverShown = serverSwapSlots(server);
		Map<Integer, String> clientShown = clientSwapSlots(context);
		ElytraSwapModule.Result result = context.computeOnClient(minecraft -> ((ElytraSwapModule) Modules.ELYTRA_SWAP).lastResult());
		String notice = elytraSwapNotice(context);
		check(sent.isEmpty() && serverShown.equals(before) && clientShown.equals(before) && result == last && notice == null,
			when + " 겉날개 스왑이 동작했습니다: 클릭 " + sent + ", 서버 " + serverShown + ", 클라이언트 " + clientShown + " (처음 " + before + "), 결과 " + result
				+ " (기대 " + last + "), 안내 " + notice);
	}

	/**
	 * 핫바 위 알림이 겉날개 스왑의 안내이면 그 번역 키, 아니면 null. 알림 글자는 Hud 의 비공개 필드라서 (26.3 은 1.21.4 의 Gui 에서 Hud 로 옮겨 갔다),
	 * Component 형식의 필드(알림, 제목, 부제목) 가운데 안내와 같은 것이 있는지 본다.
	 */
	static String elytraSwapNotice(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> {
			for (String key : List.of("cafeteria.message.elytra_swap.no_elytra", "cafeteria.message.elytra_swap.no_chestplate", "cafeteria.message.elytra_swap.binding")) {
				for (Field field : Hud.class.getDeclaredFields()) {
					if (field.getType() == Component.class && !java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
						try {
							field.setAccessible(true);

							if (Component.translatable(key).equals(field.get(minecraft.gui.hud))) {
								return key;
							}
						} catch (IllegalAccessException e) {
							throw new AssertionError("핫바 위 알림을 읽을 수 없습니다", e);
						}
					}
				}
			}

			return null;
		});
	}

	/**
	 * 인벤토리에서 물건이 있는 칸(Inventory 기준: 핫바 0~8, 인벤토리 9~35, 갑옷 36~39, 보조손 40) → 물건을 알아보는 글자(itemLabel).
	 * 26.3 은 41·42(몸 갑옷, 안장) 칸도 있지만 플레이어는 늘 비어 있어서 결과가 같다.
	 */
	static Map<Integer, String> swapSlots(Inventory inventory) {
		Map<Integer, String> slots = new java.util.TreeMap<>();

		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			if (!inventory.getItem(slot).isEmpty()) {
				slots.put(slot, itemLabel(inventory.getItem(slot)));
			}
		}

		return slots;
	}

	static Map<Integer, String> serverSwapSlots(TestServerContext server) {
		return server.computeOnServer(minecraftServer -> swapSlots(minecraftServer.getPlayerList().getPlayers().get(0).getInventory()));
	}

	static Map<Integer, String> clientSwapSlots(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> swapSlots(minecraft.player.getInventory()));
	}

	/**
	 * 물건을 알아보는 글자: 아이템 id, 개수(1 이 아니면), 피해(있으면), 마법 부여 이름. 클라이언트와 서버의 물건을 견줄 때 쓴다
	 * (마법 부여는 클라이언트와 서버의 목록이 따로라서 ItemStack 끼리 바로 견줄 수 없다).
	 */
	static String itemLabel(ItemStack stack) {
		StringBuilder text = new StringBuilder(stack.getItem().toString());

		if (stack.getCount() != 1) {
			text.append(" x").append(stack.getCount());
		}

		if (stack.getDamageValue() != 0) {
			text.append(" 피해 ").append(stack.getDamageValue());
		}

		for (var enchantment : stack.getEnchantments().keySet()) {
			text.append(" ").append(enchantment.getRegisteredName());
		}

		return text.toString();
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
		context.setScreen(() -> new ChatScreen("", false));
		input.pressKey(CafeteriaClient.fullbrightKey);
		context.waitTicks(2);
		context.setScreen(() -> null);
		context.waitTicks(2);
		check(!Modules.FULLBRIGHT.isEnabled(), "채팅 입력 중에 누른 키로 풀브라이트가 켜졌습니다");
		server.runCommand("time set noon");
		// 바뀐 시각은 서버가 20틱마다 보내는 묶음으로 온다. 다음 검사가 하늘빛이 바뀌는 도중의 화면을 비교하지 않게 기다린다.
		context.waitTicks(30);
	}

	/**
	 * 안개 제거: 공중에 통로를 만들어 26.5칸 앞 끝에 연두색 벽을 세우고, 통로를 용암·물로 채운 채 화면 한가운데의 색을 잰다.
	 * 끄면 벽이 안개에 묻히고, 켜면 공기 중에서 본 색 그대로여야 한다 (물속 무늬가 남아 있으면 파란색이 10 가까이 올라간다).
	 * 통로를 바다 랜턴으로 만들어 블록 밝기가 최대로 고정되므로 공기·물·용암 속에서 벽의 밝기가 같다.
	 * 26.3 은 공기 중에도 환경 안개가 0칸에서 시작해 1024칸에서 끝나서 (fog.glsl 은 그 사이를 곧게 섞는다) 26.5칸 앞의 벽에 안개 색이 2.6% 섞인다.
	 * 그래서 맑은 공기 중의 색은 안개 제거를 켠 채로 잰다 (거리 스위치가 공기 중의 환경 안개를 없앤다. 3) 에서 확인한다).
	 */
	static void testNoFog(ClientGameTestContext context, TestInput input, TestServerContext server, TestServerConnection clientWorld) {
		check(!Modules.NO_FOG.isEnabled(), "안개 제거는 기본으로 꺼져 있어야 합니다");
		String here = "execute at @a run ";
		String channel = "fill ~ ~0.5 ~-26 ~ ~2.5 ~ minecraft:";

		// 블록 한가운데에서 북쪽을 보고, 20칸 위에 만든 바닥으로 올라간다. 땅 위의 주민·돼지가 끼어들지 않는다.
		server.runCommand("effect give @a minecraft:fire_resistance 120 0 true");
		server.runCommand("execute as @a at @s align xyz run tp @s ~0.5 ~ ~0.5 180 0");
		server.runCommand(here + "fill ~-1 ~19.5 ~-27 ~1 ~19.5 ~1 minecraft:sea_lantern");
		server.runCommand("execute as @a at @s run tp @s ~ ~20 ~ 180 0");
		server.runCommand(here + "fill ~-1 ~0.5 ~-27 ~-1 ~2.5 ~1 minecraft:sea_lantern");
		server.runCommand(here + "fill ~1 ~0.5 ~-27 ~1 ~2.5 ~1 minecraft:sea_lantern");
		server.runCommand(here + "fill ~ ~0.5 ~1 ~ ~2.5 ~1 minecraft:sea_lantern");
		server.runCommand(here + "fill ~ ~0.5 ~-27 ~ ~2.5 ~-27 minecraft:lime_concrete");
		// 조준점과 물속·용암의 입자가 화면 한가운데를 가리지 않게 한다.
		ParticleStatus particles = context.computeOnClient(minecraft -> {
			ParticleStatus before = minecraft.options.particles().get();
			minecraft.options.particles().set(ParticleStatus.MINIMAL);
			hideHud(minecraft, true);
			return before;
		});
		context.waitTicks(5);
		clientWorld.waitForChunksRender();
		// 맑은 공기 중의 색 (위 설명: 26.3 은 공기 중에도 안개가 조금 섞이므로 안개 제거를 켜고 잰다).
		context.runOnClient(minecraft -> Modules.NO_FOG.setEnabled(true));
		context.waitTicks(3);
		int[] wall = centerColor(context, "fog-wall-air");
		check(isLime(wall), "안개 검사용 벽이 화면 가운데에 보이지 않습니다: " + Arrays.toString(wall));
		context.runOnClient(minecraft -> Modules.NO_FOG.setEnabled(false));

		// 1) 용암 속. 몸에 붙은 불꽃이 화면 한가운데까지 올라오므로 낮은 화염으로 내려 둔다.
		context.runOnClient(minecraft -> {
			Modules.LOW_FIRE.setEnabled(true);
			Modules.LOW_FIRE.amount.set(100.0);
		});
		server.runCommand(here + channel + "lava");
		context.waitTicks(5);
		clientWorld.waitForChunksRender();
		int[] lavaFog = centerColor(context, "fog-lava-normal");
		check(lavaFog[0] > lavaFog[1] + 60, "용암 속인데 벽이 안개에 묻히지 않았습니다: " + Arrays.toString(lavaFog));
		context.runOnClient(minecraft -> Modules.NO_FOG.setEnabled(true));
		nudgeCamera(context, input);
		int[] lavaClear = centerColor(context, "fog-lava-clear");
		check(sameColor(lavaClear, wall), "용암 속에서 벽이 보이지 않습니다: " + Arrays.toString(lavaClear) + " / 공기 중 " + Arrays.toString(wall));
		checkEffectFogKept(context, server, MobEffects.BLINDNESS, "blindness", "용암 속 실명");
		checkEffectFogKept(context, server, MobEffects.DARKNESS, "darkness", "용암 속 어둠");
		context.runOnClient(minecraft -> Modules.NO_FOG.lava.set(false));
		context.waitTicks(3);
		int[] lavaOff = centerColor(context, "fog-lava-switch-off");
		check(!isLime(lavaOff), "용암 스위치를 껐는데 용암 속이 맑게 보입니다: " + Arrays.toString(lavaOff));
		context.runOnClient(minecraft -> {
			Modules.NO_FOG.lava.reset();
			Modules.NO_FOG.setEnabled(false);
			Modules.LOW_FIRE.setEnabled(false);
			Modules.LOW_FIRE.amount.reset();
		});

		// 2) 물속. 물속 시야는 들어간 뒤 시간이 지날수록 넓어지므로, 끈 상태는 들어가자마자 잰다.
		server.runCommand(here + channel + "water");
		context.waitTicks(5);
		clientWorld.waitForChunksRender();
		int[] waterFog = centerColor(context, "fog-water-normal");

		// Sodium 과 Iris 가 함께 있으면 먼 청크가 늦게 다시 그려져, 아직 붉은 용암이 보일 때가 있다 (waitForChunksRender 는 바닐라의 청크만 안다).
		for (int i = 0; i < 20 && waterFog[0] > waterFog[2]; i++) {
			context.waitTicks(2);
			waterFog = centerColor(context, "fog-water-normal");
		}

		check(waterFog[2] > waterFog[1] + 20, "물속인데 벽이 안개에 묻히지 않았습니다: " + Arrays.toString(waterFog));
		context.runOnClient(minecraft -> Modules.NO_FOG.setEnabled(true));
		nudgeCamera(context, input);
		int[] waterClear = centerColor(context, "fog-water-clear");
		check(isLime(waterClear), "물속에서 벽이 보이지 않습니다: " + Arrays.toString(waterClear));
		check(sameColor(waterClear, wall), "물속 무늬가 남아 있습니다: " + Arrays.toString(waterClear) + " / 공기 중 " + Arrays.toString(wall));
		checkEffectFogKept(context, server, MobEffects.BLINDNESS, "blindness", "물속 실명");
		checkEffectFogKept(context, server, MobEffects.DARKNESS, "darkness", "물속 어둠");
		context.runOnClient(minecraft -> Modules.NO_FOG.water.set(false));
		context.waitTicks(3);
		int[] waterOff = centerColor(context, "fog-water-switch-off");
		check(!isLime(waterOff), "물속 스위치를 껐는데 물속이 맑게 보입니다: " + Arrays.toString(waterOff));
		context.runOnClient(minecraft -> Modules.NO_FOG.water.reset());
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 안개 검사 색 - 공기 {} / 용암 {} → {} / 물 {} → {}",
			Arrays.toString(wall), Arrays.toString(lavaFog), Arrays.toString(lavaClear), Arrays.toString(waterFog), Arrays.toString(waterClear));

		// 3) 거리 안개. 바닐라가 쓰게 될 값을 직접 확인한다 (렌더 거리 192칸이면 바닐라는 172.8 ~ 192).
		server.runCommand(here + channel + "air");
		context.waitTicks(10);
		// 26.3 의 안개 값(FogData)은 지형의 환경 안개와 렌더 거리 안개, 하늘 안개를 한꺼번에 담는다.
		FogData cleared = fog(context);
		check(cleared.environmentalStart >= NoFogModule.FAR_START && cleared.renderDistanceStart >= NoFogModule.FAR_START, "거리 안개가 없어지지 않았습니다: " + fogText(cleared));
		check(cleared.skyEnd <= 192.0F, "하늘의 안개까지 없어졌습니다: " + fogText(cleared));
		context.runOnClient(minecraft -> Modules.NO_FOG.distance.set(false));
		FogData kept = fog(context);
		check(kept.renderDistanceEnd <= 192.0F, "거리 스위치를 껐는데 안개가 없어졌습니다: " + fogText(kept));
		context.runOnClient(minecraft -> Modules.NO_FOG.distance.reset());

		context.runOnClient(minecraft -> {
			Modules.NO_FOG.setEnabled(false);
			Modules.NO_FOG.resetSettings();
			hideHud(minecraft, false);
			minecraft.options.particles().set(particles);
		});
		server.runCommand("effect clear @a minecraft:fire_resistance");
		server.runCommand("execute as @a at @s run tp @s ~ ~-20 ~");
		server.runCommand(here + "fill ~-1 ~19.5 ~-27 ~1 ~22.5 ~1 minecraft:air");
		context.waitTicks(5);
	}

	/** 이 효과를 받은 동안에는 안개 제거가 켜져 있어도 바닐라의 안개 그대로인지 확인한다 (실명은 끝 거리 5칸, 어둠은 15칸 이상). */
	static void checkEffectFogKept(ClientGameTestContext context, TestServerContext server, Holder<MobEffect> effect, String id, String label) {
		server.runCommand("effect give @a minecraft:" + id + " 30 0 true");
		context.waitFor(minecraft -> minecraft.player.hasEffect(effect), 200);
		FogData kept = fog(context);
		check(kept.environmentalEnd <= 192.0F && kept.renderDistanceEnd <= 192.0F, label + " 효과의 안개까지 없어졌습니다: " + fogText(kept));
		server.runCommand("effect clear @a minecraft:" + id);
		context.waitFor(minecraft -> !minecraft.player.hasEffect(effect), 200);
	}

	static String fogText(FogData fog) {
		return "환경 " + fog.environmentalStart + "~" + fog.environmentalEnd + ", 렌더 거리 " + fog.renderDistanceStart + "~" + fog.renderDistanceEnd
			+ ", 하늘 " + fog.skyEnd + ", 구름 " + fog.cloudEnd;
	}

	/**
	 * 컨테이너 내용물이 이 아이템의 툴팁에 넣는 내용물 글자 줄의 수. 컨테이너 미리보기가 숨기면 0 이다. 게임 스레드에서 부른다.
	 * (26.3 에서는 셜커 상자 블록이 아니라 컨테이너 컴포넌트(ItemContainerContents)가 ItemStack.addToTooltip 으로 넣는다.)
	 */
	static int shulkerContentLines(ItemStack stack) {
		List<Component> lines = new ArrayList<>();
		stack.addToTooltip(DataComponents.CONTAINER, Item.TooltipContext.EMPTY, TooltipDisplay.DEFAULT, lines::add, TooltipFlag.NORMAL);
		return lines.size();
	}

	/** slots 에 적은 칸마다 content 가 들어 있는 컨테이너 아이템을 클라이언트에서 직접 만든다. */
	static ItemStack containerItem(Item item, ItemStack content, int... slots) {
		List<ItemStack> items = new ArrayList<>(Collections.nCopies(Arrays.stream(slots).max().orElse(-1) + 1, ItemStack.EMPTY));

		for (int slot : slots) {
			items.set(slot, content);
		}

		ItemStack stack = new ItemStack(item);
		stack.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
		return stack;
	}

	/** 렌더 스레드에서 만든 툴팁 글자 줄 수. */
	static int tooltipLineCount(ClientGameTestContext context, ItemStack stack) {
		return context.computeOnClient(minecraft -> stack.getTooltipLines(Item.TooltipContext.EMPTY, null, TooltipFlag.NORMAL).size());
	}

	/** 서버가 아는 플레이어의 고른 핫바 칸. */
	static int serverSelectedSlot(TestServerContext server) {
		return server.computeOnServer(minecraftServer -> minecraftServer.getPlayerList().getPlayers().get(0).getInventory().getSelectedSlot());
	}
}
