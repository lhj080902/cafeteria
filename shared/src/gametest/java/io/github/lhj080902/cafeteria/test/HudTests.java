package io.github.lhj080902.cafeteria.test;

import com.google.gson.JsonObject;
import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.MasterSwitch;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.config.ConfigManager;
import io.github.lhj080902.cafeteria.gui.HudEditScreen;
import io.github.lhj080902.cafeteria.gui.ModuleSettingsScreen;
import io.github.lhj080902.cafeteria.gui.Motion;
import io.github.lhj080902.cafeteria.gui.Palette;
import io.github.lhj080902.cafeteria.hud.HudElement;
import io.github.lhj080902.cafeteria.hud.HudRenderer;
import io.github.lhj080902.cafeteria.hud.InventoryHud;
import io.github.lhj080902.cafeteria.hud.VanillaHudElement;
import io.github.lhj080902.cafeteria.hud.ClockHud;
import io.github.lhj080902.cafeteria.module.TabPingModule;
import io.github.lhj080902.cafeteria.module.setting.BooleanSetting;
import io.github.lhj080902.cafeteria.render.HealthBarRenderer;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import io.github.lhj080902.cafeteria.compat.Game;
import io.github.lhj080902.cafeteria.compat.Keys;
import io.github.lhj080902.cafeteria.compat.Widgets;

import static io.github.lhj080902.cafeteria.test.Checks.*;
import static io.github.lhj080902.cafeteria.test.Inputs.*;
import static io.github.lhj080902.cafeteria.test.PairHelpers.*;
import static io.github.lhj080902.cafeteria.test.ScreenTests.*;
import static io.github.lhj080902.cafeteria.test.TreeHelpers.*;

/**
 * 네 판이 함께 쓰는 게임 테스트: HUD 요소, 배치 화면, 바닐라 HUD, 체력바.
 * 판마다 있는 CafeteriaClientGameTest.runTest 가 그 판의 차례대로 부른다.
 */
final class HudTests {
	private HudTests() {
	}

	/** 탭 핑 숫자: 글자와 색. */
	static void testTabPing() {
		check(Modules.TAB_PING.isEnabled(), "탭 핑 숫자는 기본으로 켜져 있어야 합니다");
		check(TabPingModule.text(-1).equals("?") && TabPingModule.text(42).equals("42") && TabPingModule.text(123456).equals("9999"), "핑 글자가 다릅니다");
		check(TabPingModule.color(50) == 0xFF55FF55 && TabPingModule.color(200) == 0xFFFFFF55 && TabPingModule.color(400) == 0xFFFFAA00
			&& TabPingModule.color(900) == 0xFFFF5555, "핑 색이 다릅니다");
	}

	/** 저장된 채팅 검색칸 자리 (채팅을 열지 않아도 구한다). */
	static int[] chatSearchPosition(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> Modules.CHAT_SEARCH.position(minecraft, minecraft.getWindow().getGuiScaledWidth(), minecraft.getWindow().getGuiScaledHeight()));
	}

	/** 시계: 기본은 꺼져 있고, 형식 글자대로 보이며, 틀린 형식은 "형식 오류"로 알려 준다. */
	static void testClock(ClientGameTestContext context) {
		check(!Modules.CLOCK.isEnabled() && Modules.CLOCK.format.get().equals(ClockHud.DEFAULT_FORMAT), "시계는 기본으로 꺼져 있고 기본 형식이어야 합니다");
		java.time.LocalDateTime time = java.time.LocalDateTime.of(2026, 12, 25, 9, 5, 7);
		String[] texts = context.computeOnClient(minecraft -> {
			Modules.CLOCK.format.set("yyyy/MM/dd HH:mm:ss");
			String plain = Modules.CLOCK.format(time);
			Modules.CLOCK.format.set("M'월' d'일'");
			String quoted = Modules.CLOCK.format(time);
			Modules.CLOCK.format.set("yyyy'");
			String broken = Modules.CLOCK.format(time);
			Modules.CLOCK.format.set("yyyy.MM.dd|HH:mm");
			List<String> twoLines = Modules.CLOCK.lines(time);
			check(twoLines.equals(List.of("2026.12.25", "09:05")), "세로 막대로 줄이 바뀌지 않았습니다: " + twoLines);
			Modules.CLOCK.format.reset();
			Modules.CLOCK.setEnabled(true);
			return new String[] {plain, quoted, broken, net.minecraft.client.resources.language.I18n.get("cafeteria.clock.invalid")};
		});
		check(texts[0].equals("2026/12/25 09:05:07"), "시계 형식대로 나오지 않았습니다: " + texts[0]);
		check(texts[1].equals("12월 25일"), "시계 형식의 글자가 그대로 나오지 않았습니다: " + texts[1]);
		check(texts[2].equals(texts[3]), "틀린 형식인데 오류로 알리지 않았습니다: " + texts[2]);
		context.waitTicks(2);
		context.takeScreenshot("clock-hud");
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.CLOCK));
		check(context.computeOnClient(minecraft -> ((ModuleSettingsScreen) Game.screen()).settingWidget(Modules.CLOCK.format.id()) instanceof net.minecraft.client.gui.components.EditBox),
			"시계 형식이 입력칸으로 나오지 않았습니다");
		// 기본 형식 버튼: 누르면 형식이 그것으로 바뀌고 입력칸에도 보인다.
		Inputs.pressScreenButton(context, "cafeteria.action.clock_preset_two_lines");
		check(Modules.CLOCK.format.get().equals("yyyy.MM.dd (E)|HH:mm:ss"), "기본 형식 버튼으로 형식이 바뀌지 않았습니다: " + Modules.CLOCK.format.get());
		String shown = context.computeOnClient(minecraft -> ((net.minecraft.client.gui.components.EditBox) ((ModuleSettingsScreen) Game.screen()).settingWidget(Modules.CLOCK.format.id())).getValue());
		check(shown.equals(Modules.CLOCK.format.get()), "기본 형식 버튼을 눌렀는데 입력칸이 그대로입니다: " + shown);
		context.takeScreenshot("settings-clock");
		context.runOnClient(minecraft -> Modules.CLOCK.format.reset());
		context.setScreen(() -> null);
		context.runOnClient(minecraft -> Modules.CLOCK.setEnabled(false));
	}

	/** 좌표 HUD 는 지금 좌표 글자에 딱 맞는 폭이다 (양옆 여백 3픽셀씩). */
	static void testCoordinatesWidth(ClientGameTestContext context) {
		int[] widths = context.computeOnClient(minecraft -> {
			String text = "XYZ: " + Mth.floor(minecraft.player.getX()) + " / " + Mth.floor(minecraft.player.getY()) + " / " + Mth.floor(minecraft.player.getZ())
				+ "  " + net.minecraft.client.resources.language.I18n.get("cafeteria.direction." + minecraft.player.getDirection().getName());
			return new int[] {Modules.COORDINATES.width(minecraft), Math.round((minecraft.font.width(text) + 6) * Modules.COORDINATES.scale.asFloat())};
		});
		check(Math.abs(widths[0] - widths[1]) <= 1, "좌표 HUD 폭이 글자에 맞지 않습니다: " + widths[0] + " (기대 " + widths[1] + ")");
		// 핑·CPS 도 자릿수가 적을 때 양옆이 비지 않게 지금 글자에 맞춘다 ("000 ms" 폭으로 고정하지 않는다).
		int[] small = context.computeOnClient(minecraft -> {
			String ping = io.github.lhj080902.cafeteria.hud.PingHud.latency(minecraft) + " ms";
			int left = io.github.lhj080902.cafeteria.hud.ClickTracker.cps(io.github.lhj080902.cafeteria.hud.ClickTracker.LEFT);
			String cps = Modules.CPS.rightClick.get() ? left + " | " + io.github.lhj080902.cafeteria.hud.ClickTracker.cps(io.github.lhj080902.cafeteria.hud.ClickTracker.RIGHT) + " CPS" : left + " CPS";
			return new int[] {
				Modules.PING.width(minecraft), Math.round((minecraft.font.width(ping) + 6) * Modules.PING.scale.asFloat()),
				Modules.CPS.width(minecraft), Math.round((minecraft.font.width(cps) + 6) * Modules.CPS.scale.asFloat())
			};
		});
		check(Math.abs(small[0] - small[1]) <= 1 && Math.abs(small[2] - small[3]) <= 1, "핑·CPS HUD 폭이 글자에 맞지 않습니다: " + java.util.Arrays.toString(small));
	}

	/** HUD 편집 화면에서 지금 선택된 요소들. */
	/**
	 * 모든 HUD 요소를 기본 위치로 돌린다. 배치 화면에는 전체 초기화 버튼이 없으므로 코드로 한다.
	 * 설정 화면의 "전체 위치 초기화" 버튼과 확인 창은 testResetAllConfirm 이 확인한다.
	 */
	static void clickResetAll(ClientGameTestContext context) {
		context.runOnClient(minecraft -> Modules.HUD.forEach(HudElement::resetPosition));
	}

	static Set<HudElement> selection(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> Set.copyOf(((HudEditScreen) Game.screen()).selection()));
	}

	/** HUD 요소가 기본으로 켜져 있는지. 좌표·콤보·리치·맞은 거리·인벤토리·시계만 꺼져 있고 나머지는 켜져 있다. */
	static boolean defaultHudEnabled(HudElement element) {
		return element != Modules.COORDINATES && element != Modules.COMBO && element != Modules.REACH && element != Modules.REACH_TAKEN && element != Modules.INVENTORY && element != Modules.CLOCK;
	}

	/** 배치 화면에서 요소를 고르고 Delete 를 누르면 그 요소가 꺼진다 (채팅창은 꺼지지 않는다). */
	static void testHudDeleteKey(ClientGameTestContext context, TestInput input) {
		check(Modules.FPS.isEnabled() && Modules.CHAT.isEnabled(), "FPS 와 채팅 요소는 켜져 있어야 합니다");
		context.setScreen(() -> new HudEditScreen(null));
		context.runOnClient(minecraft -> {
			int x = Modules.FPS.x(minecraft, Game.screen().width) + 2;
			int y = Modules.FPS.y(minecraft, Game.screen().height) + 2;
			Inputs.mouseClicked(Game.screen(), x, y, Keys.MOUSE_LEFT);
			Inputs.mouseReleased(Game.screen(), x, y, Keys.MOUSE_LEFT);
		});
		check(selection(context).contains(Modules.FPS), "FPS 가 선택되지 않았습니다: " + names(selection(context)));
		input.pressKey(Keys.DELETE);
		check(!Modules.FPS.isEnabled(), "Delete 를 눌렀는데 FPS 가 꺼지지 않았습니다");
		check(selection(context).isEmpty(), "끈 요소가 선택에 남아 있습니다");
		context.takeScreenshot("hud-edit-delete");
		context.runOnClient(minecraft -> Modules.FPS.setEnabled(true));
		context.setScreen(() -> null);
		context.waitFor(minecraft -> Game.screen() == null);
	}

	/** 배치 화면을 열고 HUD 는 고른 요소만 켠다. 채팅 검색칸은 끄고, 마우스는 아무것도 없는 왼쪽 위 구석에 둔다. */
	static void openHudEditor(ClientGameTestContext context, TestInput input, HudElement... shown) {
		context.runOnClient(minecraft -> {
			for (HudElement element : Modules.HUD) {
				element.setEnabled(List.of(shown).contains(element));
			}

			Modules.CHAT_SEARCH.setEnabled(false);
		});
		context.setScreen(() -> new HudEditScreen(null));
		input.setCursorPos(1, 1);
		context.waitTicks(2);
	}

	/** 배치 화면을 닫고 HUD 의 켜짐·자리·크기를 기본으로 돌린다. */
	static void closeHudEditor(ClientGameTestContext context) {
		context.setScreen(() -> null);
		context.runOnClient(minecraft -> {
			for (HudElement element : Modules.HUD) {
				element.setEnabled(defaultHudEnabled(element));
				element.scale.reset();
				element.setLayer(0);
				element.resetPosition();
			}

			Modules.CHAT_SEARCH.setEnabled(true);
			Modules.CHAT_SEARCH.resetPosition();
			ConfigManager.save();
		});
	}

	static void place(ClientGameTestContext context, HudElement element, int x, int y) {
		context.runOnClient(minecraft -> element.setPosition(minecraft, x, y, Game.screen().width, Game.screen().height));
	}

	/** 배치 화면의 위쪽 가운데에 지금 뜬 알림 (없으면 비어 있다). */
	static List<String> noticeText(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> ((HudEditScreen) Game.screen()).noticeLines().stream().map(Component::getString).toList());
	}

	static boolean helpShown(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> ((HudEditScreen) Game.screen()).helpShown());
	}

	static void rightClickAt(ClientGameTestContext context, double x, double y) {
		context.runOnClient(minecraft -> {
			Inputs.mouseClicked(Game.screen(), x, y, Keys.MOUSE_RIGHT);
			Inputs.mouseReleased(Game.screen(), x, y, Keys.MOUSE_RIGHT);
		});
	}

	/** 요소를 우클릭해서 뜬 메뉴의 [설정] 으로 그 요소의 세부 화면을 연다. */
	static void rightClickSettings(ClientGameTestContext context, double x, double y) {
		rightClickAt(context, x, y);
		context.clickScreenButton("cafeteria.hud_edit.menu.settings");
	}

	/** 두 요소 가운데 앞(나중에 그리는 것). 게임 화면이 그리는 차례(HudRenderer.order)로 본다. */
	static HudElement front(ClientGameTestContext context, HudElement first, HudElement second) {
		return context.computeOnClient(minecraft -> HudRenderer.order().indexOf(first) > HudRenderer.order().indexOf(second) ? first : second);
	}

	/** 저장된 cafeteria.json 에서 그 요소 항목의 layer (없으면 null). */
	static com.google.gson.JsonElement savedLayer(HudElement element) {
		java.nio.file.Path file = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("cafeteria.json");

		try {
			return com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(file, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("modules")
				.getAsJsonObject(element.id()).get("layer");
		} catch (java.io.IOException e) {
			throw new AssertionError("설정 파일을 읽을 수 없습니다: " + file, e);
		}
	}

	/** 배치 화면의 손잡이는 그려진 네모(5x5)보다 넓게(9x9) 잡힌다. 요소 위에서는 그려진 네모만 잡혀서 작은 요소나 옆의 요소를 옮길 수 있다. */
	static void testHudHandleArea(ClientGameTestContext context, TestInput input) {
		HudElement cps = Modules.CPS;
		HudElement ping = Modules.PING;
		openHudEditor(context, input, cps, ping);
		place(context, cps, 100, 120);
		place(context, ping, 300, 150);
		int[] box = elementBox(context, cps);
		int right = box[0] + box[2];
		int bottom = box[1] + box[3];

		// 손잡이의 가운데는 (right, bottom) 픽셀이다: 그려진 네모는 right-2 ~ right+2, 잡히는 네모는 right-4 ~ right+4.
		for (int[] at : new int[][] {{3, 3, 1}, {4, 4, 1}, {5, 5, 0}, {-2, -2, 1}, {-4, -4, 0}}) {
			boolean resizing = context.computeOnClient(minecraft -> {
				Inputs.mouseClicked(Game.screen(), right + at[0] + 0.5, bottom + at[1] + 0.5, Keys.MOUSE_LEFT);
				boolean grabbed = ((HudEditScreen) Game.screen()).isResizing();
				Inputs.mouseReleased(Game.screen(), right + at[0] + 0.5, bottom + at[1] + 0.5, Keys.MOUSE_LEFT);
				return grabbed;
			});
			check(resizing == (at[2] == 1), "오른쪽 아래 꼭짓점에서 (" + at[0] + ", " + at[1] + ") 떨어진 곳을 눌렀는데 크기 조절이 " + (resizing ? "시작됐습니다" : "시작되지 않았습니다"));
		}

		// 손잡이 둘레에 다른 요소가 있으면 그 요소가 잡힌다 (그 요소의 손잡이가 아닌 위쪽 테두리 가운데를 잡는다).
		place(context, ping, right - 10, bottom + 3);
		dragAt(context, right + 4.5, bottom + 4.5, 20, 20);
		check(exactly(cps.scale.get(), 1.0) && Arrays.equals(position(context, ping), new int[] {right + 10, bottom + 23}), "손잡이 둘레에 있는 다른 요소를 끌었는데 그 요소가 움직이지 않았습니다: "
			+ Arrays.toString(position(context, ping)) + ", CPS 크기 " + cps.scale.get());
		closeHudEditor(context);
	}

	/**
	 * 배치 화면의 되돌리기: 끌기, 방향키, 휠, 손잡이, R, Delete 가 한 단계씩이고 Ctrl+Z 로 자리·크기·켜짐이 함께 돌아온다.
	 * Ctrl+Y 나 Ctrl+Shift+Z 로 다시 한다. 새로 바꾸면 다시 하기는 비고, 다른 화면으로 가면 모두 비운다.
	 */
	static void testHudUndo(ClientGameTestContext context, TestInput input) {
		HudElement cps = Modules.CPS;
		openHudEditor(context, input, cps);
		place(context, cps, 100, 120);
		int[] start = elementBox(context, cps);
		double x = start[0] + 10;
		double y = start[1] + 6;

		// 1) 끌기 한 번이 한 단계다. 움직이지 않고 눌렀다 뗀 것은 단계가 아니다.
		dragAt(context, x, y, 40, 30);
		int[] dragged = elementBox(context, cps);
		check(dragged[0] == start[0] + 40 && dragged[1] == start[1] + 30, "CPS 가 끈 만큼 움직이지 않았습니다 (이 검사의 전제): " + Arrays.toString(dragged));
		clickAt(context, x + 40, y + 30);
		Inputs.pressWithControl(context, input, Keys.Z);
		checkBox(context, cps, start, "끌고 나서 Ctrl+Z 를 눌렀는데 돌아오지 않았습니다");
		Inputs.pressWithControl(context, input, Keys.Y);
		checkBox(context, cps, dragged, "되돌린 끌기를 Ctrl+Y 로 다시 하지 못했습니다");
		Inputs.pressWithControl(context, input, Keys.Z);
		input.holdShift();
		Inputs.pressWithControl(context, input, Keys.Z);
		input.releaseShift();
		checkBox(context, cps, dragged, "되돌린 끌기를 Ctrl+Shift+Z 로 다시 하지 못했습니다");
		Inputs.pressWithControl(context, input, Keys.Z);

		// 2) 방향키를 이어 누른 것은 한 단계, 쉬었다 누른 것은 다른 단계다. 되돌린 뒤 새로 바꾸면 다시 하기는 비어 있다.
		for (int i = 0; i < 3; i++) {
			input.pressKey(Keys.RIGHT);
		}

		int[] right = {start[0] + 3, start[1], start[2], start[3]};
		Inputs.pressWithControl(context, input, Keys.Y);
		checkBox(context, cps, right, "되돌린 뒤 방향키로 새로 옮겼는데 Ctrl+Y 가 예전 끌기를 다시 했습니다");
		context.waitTicks(20);
		input.pressKey(Keys.DOWN);
		input.pressKey(Keys.DOWN);
		Inputs.pressWithControl(context, input, Keys.Z);
		checkBox(context, cps, right, "쉬었다 누른 방향키 두 번이 한 단계로 되돌아오지 않았습니다");
		Inputs.pressWithControl(context, input, Keys.Z);
		checkBox(context, cps, start, "이어 누른 방향키 세 번이 한 단계로 되돌아오지 않았습니다");
		Inputs.pressWithControl(context, input, Keys.Z);
		checkBox(context, cps, start, "되돌릴 것이 없는데 Ctrl+Z 가 무언가를 바꿨습니다");

		// 3) 이어 굴린 휠, 손잡이 끌기.
		context.runOnClient(minecraft -> {
			Inputs.mouseScrolled(Game.screen(), x, y, 1);
			Inputs.mouseScrolled(Game.screen(), x, y, 1);
		});
		check(near(cps.scale.get(), 1.2), "휠로 크기가 바뀌지 않았습니다 (이 검사의 전제): " + cps.scale.get());
		Inputs.pressWithControl(context, input, Keys.Z);
		checkBox(context, cps, start, "휠로 바꾼 크기가 한 번에 돌아오지 않았습니다");
		dragAt(context, start[0] + start[2], start[1] + start[3], 20, 20);
		check(cps.scale.get() > 1.2, "손잡이로 크기가 바뀌지 않았습니다 (이 검사의 전제): " + cps.scale.get());
		Inputs.pressWithControl(context, input, Keys.Z);
		checkBox(context, cps, start, "손잡이로 바꾼 크기가 돌아오지 않았습니다");

		// 4) R 과 Delete 는 무엇을 했는지와 되돌리는 법을 3초 동안 보여 준다.
		clickAt(context, x, y);
		input.pressKey(Keys.R);
		check(!Arrays.equals(elementBox(context, cps), start), "R 로 기본 자리에 가지 않았습니다 (이 검사의 전제)");
		check(noticeText(context).equals(List.of(translated(context, "cafeteria.hud_edit.position_reset"))), "R 을 누른 뒤의 안내가 다릅니다: " + noticeText(context));
		Inputs.pressWithControl(context, input, Keys.Z);
		checkBox(context, cps, start, "R 을 되돌리지 못했습니다");
		check(!noticeText(context).contains(translated(context, "cafeteria.hud_edit.position_reset")), "되돌렸는데 R 의 안내가 남아 있습니다");
		input.pressKey(Keys.DELETE);
		check(!cps.isEnabled(), "되돌린 요소가 선택돼 있지 않아서 Delete 로 꺼지지 않았습니다");
		String removed = context.computeOnClient(minecraft -> Component.translatable("cafeteria.hud_edit.removed", cps.name()).getString());
		check(removed.contains(context.computeOnClient(minecraft -> cps.name().getString())) && noticeText(context).equals(List.of(removed)), "Delete 를 누른 뒤의 안내가 다릅니다: " + noticeText(context));
		context.takeScreenshot("hud-edit-removed-notice");
		Inputs.pressWithControl(context, input, Keys.Z);
		check(cps.isEnabled() && selection(context).equals(Set.of(cps)), "Delete 를 되돌렸는데 CPS 가 켜지고 선택되지 않았습니다: 켜짐 " + cps.isEnabled() + ", 선택 " + names(selection(context)));
		checkBox(context, cps, start, "Delete 를 되돌린 자리가 다릅니다");
		Inputs.pressWithControl(context, input, Keys.Y);
		check(!cps.isEnabled(), "Ctrl+Y 로 다시 껐는데 CPS 가 켜져 있습니다");
		Inputs.pressWithControl(context, input, Keys.Z);
		input.pressKey(Keys.DELETE);
		context.waitTicks(61);
		check(!noticeText(context).equals(List.of(removed)), "Delete 의 안내가 3초 뒤에도 남아 있습니다");
		Inputs.pressWithControl(context, input, Keys.Z);

		// 5) 끄는 도중에는 듣지 않는다.
		context.runOnClient(minecraft -> {
			Inputs.mouseClicked(Game.screen(), x, y, Keys.MOUSE_LEFT);
			Inputs.mouseDragged(Game.screen(), x + 15, y, Keys.MOUSE_LEFT, 15, 0);
		});
		Inputs.pressWithControl(context, input, Keys.Z);
		checkBox(context, cps, new int[] {start[0] + 15, start[1], start[2], start[3]}, "끄는 도중에 Ctrl+Z 가 요소를 움직였습니다");
		context.runOnClient(minecraft -> Inputs.mouseReleased(Game.screen(), x + 15, y, Keys.MOUSE_LEFT));
		Inputs.pressWithControl(context, input, Keys.Z);
		checkBox(context, cps, start, "놓은 뒤의 Ctrl+Z 로 끌기가 돌아오지 않았습니다");

		// 6) 50단계까지 기억한다.
		for (int i = 0; i < 52; i++) {
			dragAt(context, x + i, y, 1, 0);
		}

		for (int i = 0; i < 52; i++) {
			Inputs.pressWithControl(context, input, Keys.Z);
		}

		checkBox(context, cps, new int[] {start[0] + 2, start[1], start[2], start[3]}, "52번 끌고 되돌렸을 때 50단계만 돌아와야 합니다");

		// 7) 세부 설정에 다녀오거나 화면을 닫으면 비어 있다 (거기서 바꾼 설정까지 되돌리지 않게).
		place(context, cps, start[0], start[1]);
		dragAt(context, x, y, 40, 30);
		rightClickSettings(context, x + 40, y + 30);
		context.waitForScreen(ModuleSettingsScreen.class);
		context.clickScreenButton("gui.done");
		context.waitForScreen(HudEditScreen.class);
		Inputs.pressWithControl(context, input, Keys.Z);
		checkBox(context, cps, dragged, "세부 설정에 다녀온 뒤 Ctrl+Z 가 그전의 끌기를 되돌렸습니다");

		// 8) 자리를 채팅 검색 모듈이 갖고 있는 채팅 검색칸도 되돌아온다.
		context.runOnClient(minecraft -> {
			Modules.CHAT_SEARCH.setEnabled(true);
			Modules.CHAT_SEARCH.resetPosition();
		});
		int[] home = chatSearchPosition(context);
		dragAt(context, home[0] + 60, home[1] + 6, 30, 20);
		check(!Arrays.equals(chatSearchPosition(context), home), "채팅 검색칸이 끌리지 않았습니다 (이 검사의 전제)");
		Inputs.pressWithControl(context, input, Keys.Z);
		check(Arrays.equals(chatSearchPosition(context), home), "채팅 검색칸을 끈 것이 돌아오지 않았습니다: " + Arrays.toString(chatSearchPosition(context)) + " (기대 " + Arrays.toString(home) + ")");
		closeHudEditor(context);
	}

	/** 열린 화면에서 보이는 위젯의 글자들. */
	static List<String> shownWidgets(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> Game.screen().children().stream()
			.filter(child -> child instanceof AbstractWidget widget && Widgets.visible(widget)).map(child -> ((AbstractWidget) child).getMessage().getString()).toList());
	}

	/** 배치 화면의 버튼은 가운데에 모인 [설정]·[조작법]·[완료] 셋이다. 꺼진 HUD 가 있어도 [+ 추가] 는 없다 (꺼 둔 HUD 는 설정의 HUD 탭에서 켠다). [설정] 은 y 63–83 그대로다. */
	static void testHudButtons(ClientGameTestContext context, TestInput input) {
		openHudEditor(context, input, Modules.CPS);
		List<String> shown = shownWidgets(context);
		Set<String> expected = Set.of(translated(context, "cafeteria.hud_edit.settings"), translated(context, "cafeteria.hud_edit.help"), translated(context, "gui.done"));
		check(shown.size() == 3 && Set.copyOf(shown).equals(expected), "꺼진 HUD 가 있는 배치 화면의 버튼이 [설정]·[조작법]·[완료] 가 아닙니다: " + shown);
		int[] settings = buttonBox(context, "cafeteria.hud_edit.settings");
		int[] done = buttonBox(context, "gui.done");
		int[] gui = guiSize(context);
		check(settings[1] == 63 && settings[3] == 20, "[설정] 이 y 63–83 에 있지 않습니다: " + Arrays.toString(settings));
		check(Math.abs(settings[0] + done[0] + done[2] - gui[0]) <= 1, "버튼 줄이 가운데에 있지 않습니다: [설정] " + Arrays.toString(settings) + ", [완료] " + Arrays.toString(done) + ", GUI 폭 " + gui[0]);
		context.takeScreenshot("hud-edit-buttons");
		closeHudEditor(context);
	}

	/**
	 * 배치 화면의 조작법 판: 열 때는 없고 위쪽 가운데에 안내 상자도 없다. H 와 [조작법] 으로 열고, H·[조작법]·Esc·클릭으로 닫는다 (Esc 는 배치 화면을 닫지 않는다).
	 * 판이 열린 동안 방향키·Delete·Ctrl+Z 와 끌기는 배치를 바꾸지 않는다. 판은 GUI 640×360, 427×240, 320×180 에서 화면 안에 있고, 영어 글도 320 폭에 들어간다.
	 */
	static void testHudHelp(ClientGameTestContext context, TestInput input) {
		openHudEditor(context, input, Modules.CPS);
		int[] cps = elementBox(context, Modules.CPS);
		check(!helpShown(context) && noticeText(context).isEmpty(), "배치 화면을 열자마자 조작법 판(" + helpShown(context) + ")이나 위쪽 글(" + noticeText(context) + ")이 떠 있습니다");
		clickAt(context, cps[0] + 3, cps[1] + 3);
		input.pressKey(Keys.H);
		check(helpShown(context), "H 로 조작법 판이 열리지 않았습니다");
		context.takeScreenshot("hud-edit-help");
		input.pressKey(Keys.RIGHT);
		input.pressKey(Keys.DELETE);
		Inputs.pressWithControl(context, input, Keys.Z);
		check(helpShown(context) && Modules.CPS.isSwitchedOn() && Arrays.equals(elementBox(context, Modules.CPS), cps),
			"조작법 판이 열린 동안 키가 배치를 바꿨거나 판을 닫았습니다: 판 " + helpShown(context) + ", CPS " + Arrays.toString(elementBox(context, Modules.CPS)));
		input.pressKey(Keys.ESCAPE);
		check(!helpShown(context) && onScreen(context, HudEditScreen.class), "Esc 는 조작법 판만 닫아야 합니다");
		context.clickScreenButton("cafeteria.hud_edit.help");
		check(helpShown(context), "[조작법] 으로 판이 열리지 않았습니다");
		context.clickScreenButton("cafeteria.hud_edit.help");
		check(!helpShown(context), "[조작법] 을 다시 눌렀는데 판이 닫히지 않았습니다");
		input.pressKey(Keys.H);
		dragAt(context, cps[0] + 3, cps[1] + 3, 30, 20);
		check(!helpShown(context) && Arrays.equals(elementBox(context, Modules.CPS), cps), "판이 열린 채 끌었는데 판이 닫히지 않았거나 요소가 움직였습니다: " + Arrays.toString(elementBox(context, Modules.CPS)));
		input.pressKey(Keys.H);
		input.pressKey(Keys.H);
		check(!helpShown(context), "H 로 판이 닫히지 않았습니다");
		// 끄는 도중의 H 는 판을 열지 않는다 (열리면 판 뒤에서 끌기가 이어졌다).
		context.runOnClient(minecraft -> Inputs.mouseClicked(Game.screen(), cps[0] + 3, cps[1] + 3, Keys.MOUSE_LEFT));
		input.pressKey(Keys.H);
		boolean openedWhileDragging = helpShown(context);
		context.runOnClient(minecraft -> Inputs.mouseReleased(Game.screen(), cps[0] + 3, cps[1] + 3, Keys.MOUSE_LEFT));
		check(!openedWhileDragging, "요소를 끄는 도중에 H 로 조작법 판이 열렸습니다");

		for (int[] size : new int[][] {{640, 360}, {427, 240}, {320, 180}}) {
			withGuiSize(context, input, size[0], size[1], () -> {
				openHudEditor(context, input, Modules.CPS);
				input.pressKey(Keys.H);
				int[] panel = context.computeOnClient(minecraft -> ((HudEditScreen) Game.screen()).helpBounds());
				context.takeScreenshot("hud-edit-help-" + size[0] + "x" + size[1]);
				check(panel[2] > 0 && panel[0] >= 0 && panel[1] >= 0 && panel[0] + panel[2] <= size[0] && panel[1] + panel[3] <= size[1],
					"GUI " + size[0] + "x" + size[1] + ": 조작법 판이 화면 밖으로 나갔습니다 " + Arrays.toString(panel));
			});
		}

		// 영어 글: 키 열 + 12 + 하는 일 열 + 양옆 여백 16 이 320 - 8 에 들어간다 (닫기 줄의 키는 지금 묶인 메뉴 키 이름).
		JsonObject english = translations("en_us");
		int width = context.computeOnClient(minecraft -> {
			int keys = minecraft.font.width(CafeteriaClient.menuKey.getTranslatedKeyMessage());
			int actions = 0;

			for (String id : new String[] {"move", "resize", "nudge", "settings", "reset", "remove", "undo", "select", "select_all", "order", "close"}) {
				com.google.gson.JsonElement key = english.get("cafeteria.hud_edit.help." + id + ".key");
				com.google.gson.JsonElement action = english.get("cafeteria.hud_edit.help." + id);
				keys = Math.max(keys, minecraft.font.width(key == null ? "" : key.getAsString()));
				actions = Math.max(actions, minecraft.font.width(action == null ? "cafeteria.hud_edit.help." + id : action.getAsString()));
			}

			return keys + 12 + actions + 16;
		});
		check(width <= 312, "영어 조작법 판의 폭(" + width + ")이 320 - 8 보다 넓습니다");
		closeHudEditor(context);
	}

	/** 버튼 막대 바로 아래에 놓은 요소를 고르면 이름표가 요소 아래에 뜨고, 막대의 [설정] 은 가려지지 않는다. */
	static void testHudLabelPlacement(ClientGameTestContext context, TestInput input) {
		openHudEditor(context, input, Modules.CPS);
		int[] button = buttonBox(context, "cafeteria.hud_edit.settings");
		place(context, Modules.CPS, button[0] + 10, button[1] + button[3] + 6);
		context.waitTicks(2);
		BufferedImage plain = readImage(context.takeScreenshot("hud-edit-label-plain"));
		int[] cps = elementBox(context, Modules.CPS);
		clickAt(context, cps[0] + 3, cps[1] + 3);
		context.waitTicks(2);
		BufferedImage tagged = readImage(context.takeScreenshot("hud-edit-label-below"));
		int changed = ScreenTests.mismatchedPixels(context, plain, tagged, button);
		int below = countPixels(context, tagged, new int[] {cps[0] - 1, cps[1] + cps[3] + 2, 60, 11}, rgb -> near(rgb, Palette.ACCENT, 8));
		check(changed == 0 && below >= 20, "막대 아래의 요소를 골랐는데 이름표가 [설정] 을 가렸거나(" + changed + "픽셀) 요소 아래에 없습니다(" + below + "픽셀)");
		closeHudEditor(context);
	}

	/**
	 * 겹친 두 요소는 앞의 것(나중에 그리는 것)이 잡힌다. 앞의 것을 골라 PageDown 하면 맨 뒤로 가서 겹친 곳을 끌면 다른 것이 잡히고, Ctrl+Z 로 되돌린다.
	 * PageUp 은 맨 앞으로. 바꾼 차례는 저장되고(바꾸지 않은 요소의 항목에는 layer 가 없다) 다시 열어도 같으며, 게임 화면도 같은 차례로 그린다 (HudRenderer.order).
	 */
	static void testHudLayerOrder(ClientGameTestContext context, TestInput input) {
		openHudEditor(context, input, Modules.FPS, Modules.PING);
		HudElement front = front(context, Modules.FPS, Modules.PING);
		HudElement back = front == Modules.FPS ? Modules.PING : Modules.FPS;
		place(context, front, 100, 120);
		place(context, back, 100, 126);
		context.waitTicks(2);
		int[] f = elementBox(context, front);
		int[] b = elementBox(context, back);
		int overlap = b[1] + 1;
		int backOnly = f[1] + f[3] + 1;
		check(overlap < f[1] + f[3] && backOnly < b[1] + b[3], "검사의 전제: 두 요소가 일부만 겹쳐야 합니다: " + Arrays.toString(f) + ", " + Arrays.toString(b));

		// 누르는 x 는 요소의 왼쪽 끝에서 10px 안쪽이다. 끝 가까이는 모서리의 크기 손잡이가 있고, FPS 는 숫자의 자릿수에 따라 1~2px 움직인다 (atX).
		// 1) 겹친 곳을 끌면 앞의 것이 움직인다.
		dragAt(context, 110, overlap, 20, 0);
		check(atX(context, front, 120) && atX(context, back, 100), "겹친 곳을 끌었는데 앞의 " + front.id() + " 이(가) 움직이지 않았습니다");
		Inputs.pressWithControl(context, input, Keys.Z);

		// 2) 앞의 것을 골라 PageDown: 맨 뒤로 가고 알림이 뜬다. 같은 자리를 끌면 다른 것이 움직인다.
		clickAt(context, 110, overlap);
		input.pressKey(Keys.PAGE_DOWN);
		check(front(context, Modules.FPS, Modules.PING) == back, "PageDown 으로 " + front.id() + " 이(가) 뒤로 가지 않았습니다");
		check(noticeText(context).equals(List.of(translated(context, "cafeteria.hud_edit.to_back"))), "PageDown 뒤의 알림이 다릅니다: " + noticeText(context));
		dragAt(context, 110, overlap, 20, 0);
		check(atX(context, back, 120) && atX(context, front, 100), "뒤로 보낸 뒤 겹친 곳을 끌었는데 " + back.id() + " 이(가) 움직이지 않았습니다");

		// 3) Ctrl+Z 두 번: 끌기와 차례가 돌아온다.
		Inputs.pressWithControl(context, input, Keys.Z);
		Inputs.pressWithControl(context, input, Keys.Z);
		check(front(context, Modules.FPS, Modules.PING) == front && atX(context, back, 100), "Ctrl+Z 로 차례가 돌아오지 않았습니다: 앞의 것 "
			+ front(context, Modules.FPS, Modules.PING).id() + " (" + front.id() + " 이어야 함), " + back.id() + " 의 x " + position(context, back)[0] + " (100 이어야 함)");

		// 4) 뒤의 것만 있는 곳을 골라 PageUp: 맨 앞으로 온다.
		clickAt(context, 110, backOnly);
		input.pressKey(Keys.PAGE_UP);
		check(front(context, Modules.FPS, Modules.PING) == back && noticeText(context).equals(List.of(translated(context, "cafeteria.hud_edit.to_front"))),
			"PageUp 으로 " + back.id() + " 이(가) 앞으로 오지 않았습니다: 알림 " + noticeText(context));

		// 5) 저장: 바꾼 요소의 항목에만 layer 가 있다. 다시 열어도 같은 차례다.
		context.setScreen(() -> null);
		context.runOnClient(minecraft -> ConfigManager.save());
		check(savedLayer(back) != null && savedLayer(front) == null && savedLayer(Modules.CPS) == null,
			"저장된 layer 가 다릅니다: " + back.id() + " " + savedLayer(back) + ", " + front.id() + " " + savedLayer(front) + ", cps " + savedLayer(Modules.CPS));
		context.setScreen(() -> new HudEditScreen(null));
		context.waitTicks(2);
		dragAt(context, 110, overlap, 20, 0);
		check(atX(context, back, 120), "다시 연 배치 화면에서 앞으로 가져온 " + back.id() + " 이(가) 잡히지 않았습니다");
		closeHudEditor(context);
	}

	/**
	 * 요소를 우클릭하면 메뉴가 뜬다: [설정]·[맨 앞으로 가져오기]·[맨 뒤로 보내기]. [맨 뒤로 보내기] 는 차례를 바꾸고 알림을 띄우며, [설정] 은 그 요소의 세부 화면을 연다.
	 * Esc 는 메뉴만 닫고, 메뉴 밖 클릭은 메뉴만 닫는다 (아무것도 옮기거나 고르지 않는다). GUI 320×180 의 오른쪽 아래 구석에서도 메뉴가 화면 안에 있다.
	 */
	static void testHudLayerMenu(ClientGameTestContext context, TestInput input) {
		openHudEditor(context, input, Modules.FPS, Modules.PING);
		int[] gui = guiSize(context);
		place(context, Modules.FPS, 100, 120);
		place(context, Modules.PING, 100, 120);
		HudElement front = front(context, Modules.FPS, Modules.PING);
		HudElement back = front == Modules.FPS ? Modules.PING : Modules.FPS;
		List<String> rows = List.of(translated(context, "cafeteria.hud_edit.menu.settings"), translated(context, "cafeteria.hud_edit.menu.front"), translated(context, "cafeteria.hud_edit.menu.back"));
		rightClickAt(context, 103, 123);
		check(shownWidgets(context).containsAll(rows) && selection(context).equals(Set.of(front)),
			"요소를 우클릭했는데 메뉴 " + rows + " 가 뜨지 않았거나 그 요소가 골라지지 않았습니다: " + shownWidgets(context) + ", 선택 " + names(selection(context)));
		context.takeScreenshot("hud-edit-menu");
		input.pressKey(Keys.ESCAPE);
		check(onScreen(context, HudEditScreen.class) && shownWidgets(context).size() == 3, "메뉴가 열려 있을 때 Esc 는 메뉴만 닫아야 합니다: " + shownWidgets(context));
		rightClickAt(context, 103, 123);
		clickAt(context, gui[0] - 5, 5);
		check(shownWidgets(context).size() == 3 && selection(context).equals(Set.of(front)) && atX(context, front, 100),
			"메뉴 밖을 눌렀을 때 메뉴만 닫혀야 합니다: " + shownWidgets(context) + ", 선택 " + names(selection(context)));
		rightClickAt(context, 103, 123);
		context.clickScreenButton("cafeteria.hud_edit.menu.back");
		check(front(context, Modules.FPS, Modules.PING) == back && shownWidgets(context).size() == 3 && noticeText(context).equals(List.of(translated(context, "cafeteria.hud_edit.to_back"))),
			"[맨 뒤로 보내기] 가 " + front.id() + " 을(를) 뒤로 보내지 않았거나 메뉴가 남았습니다: " + shownWidgets(context) + ", 알림 " + noticeText(context));
		rightClickSettings(context, 103, 123);
		context.waitForScreen(ModuleSettingsScreen.class);
		String title = context.computeOnClient(minecraft -> Game.screen().getTitle().getString());
		check(title.equals(context.computeOnClient(minecraft -> back.name().getString())), "메뉴의 [설정] 이 앞에 온 " + back.id() + " 의 세부 화면을 열지 않았습니다: " + title);
		context.clickScreenButton("gui.done");
		context.waitForScreen(HudEditScreen.class);

		// 옮길 수 없는 채팅창의 메뉴에는 앞뒤 차례 줄이 없다 (채팅은 늘 맨 뒤라서 눌러도 아무 일이 없었다).
		context.runOnClient(minecraft -> Modules.CHAT.setEnabled(true));
		context.waitTicks(1);
		int[] chat = elementBox(context, Modules.CHAT);
		rightClickAt(context, chat[0] + chat[2] / 2.0, chat[1] + chat[3] / 2.0);
		List<String> chatMenu = shownWidgets(context);
		check(chatMenu.size() == 4 && chatMenu.contains(rows.get(0)) && !chatMenu.contains(rows.get(1)) && !chatMenu.contains(rows.get(2)), "채팅창의 메뉴에는 [설정] 만 있어야 합니다 (막대의 버튼 셋과 메뉴의 줄 하나): " + chatMenu);
		input.pressKey(Keys.ESCAPE);
		context.runOnClient(minecraft -> Modules.CHAT.setEnabled(false));

		// 메뉴가 버튼 막대 위에 겹쳐 떠도, 메뉴의 줄을 마우스로 누르면 그 줄의 일만 한다 (밑에 깔린 막대의 버튼이 눌리지 않는다).
		int[] help = buttonBox(context, "cafeteria.hud_edit.help");
		place(context, Modules.FPS, help[0], help[1] - 16);
		rightClickAt(context, help[0] + 3, help[1] - 14);
		int[] menuRow = context.computeOnClient(ScreenTests::visibleWidgets).entrySet().stream()
			.filter(entry -> entry.getKey().endsWith(" " + rows.get(0))).map(Map.Entry::getValue).reduce((first, second) -> second).orElse(null);
		check(menuRow != null, "버튼 막대 바로 위의 요소를 우클릭했는데 메뉴가 뜨지 않았습니다: " + shownWidgets(context));
		int x0 = Math.max(menuRow[0], help[0]);
		int x1 = Math.min(menuRow[0] + menuRow[2], help[0] + help[2]);
		int y0 = Math.max(menuRow[1], help[1]);
		int y1 = Math.min(menuRow[1] + menuRow[3], help[1] + help[3]);
		check(x0 < x1 && y0 < y1, "메뉴의 줄이 버튼 막대의 [조작법] 과 겹치지 않아서 잴 수 없습니다: 줄 " + Arrays.toString(menuRow) + ", [조작법] " + Arrays.toString(help));
		clickAt(context, (x0 + x1) / 2.0, (y0 + y1) / 2.0);
		context.waitTicks(2);
		String opened = context.computeOnClient(minecraft -> Game.screen() == null ? "없음" : Game.screen().getClass().getSimpleName()
			+ (Game.screen() instanceof HudEditScreen editor && editor.helpShown() ? " (조작법 판)" : ""));
		check(onScreen(context, ModuleSettingsScreen.class), "버튼 막대 위에 뜬 메뉴의 [세부 설정] 을 눌렀는데 세부 화면이 아니라 " + opened + " 입니다 (밑에 깔린 버튼이 눌렸습니다)");
		context.clickScreenButton("gui.done");
		context.waitForScreen(HudEditScreen.class);

		withGuiSize(context, input, 320, 180, () -> {
			openHudEditor(context, input, Modules.FPS);
			int[] box = elementBox(context, Modules.FPS);
			place(context, Modules.FPS, 320 - box[2], 180 - box[3]);
			rightClickAt(context, 318, 178);
			context.takeScreenshot("hud-edit-menu-corner");
			Map<String, int[]> widgets = context.computeOnClient(ScreenTests::visibleWidgets);

			for (String row : rows) {
				int[] at = widgets.entrySet().stream().filter(entry -> entry.getKey().endsWith(" " + row)).map(Map.Entry::getValue).reduce((first, second) -> second).orElse(null);
				check(at != null && at[0] >= 0 && at[1] >= 0 && at[0] + at[2] <= 320 && at[1] + at[3] <= 180,
					"GUI 320x180 의 구석에서 연 메뉴의 \"" + row + "\" 이(가) 없거나 화면 밖에 있습니다: " + (at == null ? null : Arrays.toString(at)));
			}

			input.pressKey(Keys.ESCAPE);
		});
		closeHudEditor(context);
	}

	/** 움직임을 켠 채 조작법 판을 열면 위에서 아래로 펼쳐진다: 연 직후(+20 ms)에는 맨 아래 줄이 아직 없고 0.25초 뒤에는 있다. 닫을 때는 바로 없어진다. testMotion 이 부른다. */
	static void checkHelpUnfold(ClientGameTestContext context, TestInput input) {
		context.runOnClient(minecraft -> Motion.setEnabled(false));
		openHudEditor(context, input);
		context.runOnClient(minecraft -> Motion.setEnabled(true));
		long opened = context.computeOnClient(minecraft -> {
			((HudEditScreen) Game.screen()).toggleHelp();
			return Motion.now();
		});
		int[] panel = context.computeOnClient(minecraft -> ((HudEditScreen) Game.screen()).helpBounds());
		int[] last = {panel[0], panel[1] + panel[3] - 17, panel[2], 11};
		int early = countPixels(context, readImage(PairHelpers.screenshotAt(context, "motion-help-early", opened + 20)), last, rgb -> near(rgb, Palette.ACCENT, 8));
		int late = countPixels(context, readImage(PairHelpers.screenshotAt(context, "motion-help-late", opened + 250)), last, rgb -> near(rgb, Palette.ACCENT, 8));
		check(panel[3] > 0 && early == 0 && late > 0, "조작법 판을 연 직후 맨 아래 줄(" + early + "픽셀)이 벌써 보이거나 0.25초 뒤(" + late + "픽셀)에도 보이지 않습니다: 판 " + Arrays.toString(panel));
		context.runOnClient(minecraft -> ((HudEditScreen) Game.screen()).toggleHelp());
		int closed = countPixels(context, readImage(context.takeScreenshot("motion-help-closed")), last, rgb -> near(rgb, Palette.ACCENT, 8));
		check(closed == 0, "조작법 판을 닫았는데 맨 아래 줄(" + closed + "픽셀)이 남아 있습니다");
		closeHudEditor(context);
	}

	/** 배치 화면의 버튼과 이름표는 그 밑에 깔린 요소가 비쳐 보이지 않는다 (그림자 있는 글자와 아이템은 바탕보다 앞에 그려진다). */
	static void testHudLayers(ClientGameTestContext context, TestInput input) {
		openHudEditor(context, input, Modules.ARMOR, Modules.CPS, Modules.PING);
		int[] button = buttonBox(context, "cafeteria.hud_edit.settings");
		place(context, Modules.ARMOR, 20, 130);
		place(context, Modules.CPS, 300, 150);
		place(context, Modules.PING, 300, 200);
		context.waitTicks(2);
		BufferedImage plain = readImage(context.takeScreenshot("hud-edit-button-plain"));
		place(context, Modules.ARMOR, button[0] + 20, button[1] + 2);
		context.waitTicks(2);
		BufferedImage covered = readImage(context.takeScreenshot("hud-edit-button-over-armor"));
		int scale = context.computeOnClient(minecraft -> (int) minecraft.getWindow().getGuiScale());
		int different = 0;

		for (int y = button[1] * scale; y < (button[1] + button[3]) * scale; y++) {
			for (int x = button[0] * scale; x < (button[0] + button[2]) * scale; x++) {
				different += near(plain.getRGB(x, y), covered.getRGB(x, y), 2) ? 0 : 1;
			}
		}

		check(different == 0, "[설정] 버튼 밑에 깔린 갑옷 HUD 가 버튼을 뚫고 보입니다: " + different + "픽셀");

		// CPS 를 고르면 바로 위에 뜨는 이름표가 그 자리에 있는 PING 의 흰 글자를 덮는다.
		place(context, Modules.PING, 300, 137);
		clickAt(context, 310, 156);
		context.waitTicks(2);
		BufferedImage tagged = readImage(context.takeScreenshot("hud-edit-tag-over-ping"));
		int[] tag = {299, 137, 30, 10};
		int white = countPixels(context, tagged, tag, rgb -> (rgb >> 16 & 0xFF) > 0xC0 && (rgb >> 8 & 0xFF) > 0xC0 && (rgb & 0xFF) > 0xC0);
		int accent = countPixels(context, tagged, tag, rgb -> near(rgb, Palette.ACCENT, 8));
		check(accent >= 20 && white == 0, "이름표에 덮인 PING 의 글자가 비쳐 보입니다: 흰 글자 " + white + "픽셀, 이름표 글자 " + accent + "픽셀");
		closeHudEditor(context);
	}

	/** 배치 화면에서 마우스를 올린 요소는 고르지 않아도 이름표가 보인다. 겹쳐 있으면 눌렀을 때 잡힐 요소 하나만. */
	static void testHudHoverName(ClientGameTestContext context, TestInput input) {
		openHudEditor(context, input, Modules.CPS, Modules.PING);
		place(context, Modules.CPS, 100, 120);
		place(context, Modules.PING, 110, 124);
		int[] tag = {99, 107, 9, 10};
		java.util.function.IntPredicate accent = rgb -> near(rgb, Palette.ACCENT, 8);
		int scale = context.computeOnClient(minecraft -> (int) minecraft.getWindow().getGuiScale());
		context.waitTicks(2);
		int away = countPixels(context, readImage(context.takeScreenshot("hud-edit-hover-none")), tag, accent);
		input.setCursorPos(104 * scale, 128 * scale);
		context.waitTicks(2);
		int hovered = countPixels(context, readImage(context.takeScreenshot("hud-edit-hover-name")), tag, accent);
		check(away == 0 && hovered >= 5, "마우스를 올린 CPS 의 이름표가 보이지 않습니다: 올리기 전 " + away + "픽셀, 올린 뒤 " + hovered + "픽셀");
		check(selection(context).isEmpty(), "마우스를 올리기만 했는데 선택됐습니다: " + names(selection(context)));

		// 겹친 자리에서는 위에 있는 PING 의 이름표만 보인다.
		input.setCursorPos(114 * scale, 128 * scale);
		context.waitTicks(2);
		BufferedImage image = readImage(context.takeScreenshot("hud-edit-hover-overlapped"));
		int under = countPixels(context, image, tag, accent);
		int top = countPixels(context, image, new int[] {109, 111, 30, 10}, accent);
		check(under == 0 && top >= 5, "겹친 자리에서 잡힐 요소(PING)의 이름표만 보여야 합니다: CPS 이름표 " + under + "픽셀, PING 이름표 " + top + "픽셀");
		closeHudEditor(context);
	}

	/**
	 * 스코어보드와 보스바의 "숨기기": 켜면 화면에 없고, 끄거나 모듈·전체 스위치를 끄면 바닐라와 픽셀까지 같다.
	 * 배치 화면에서는 숨긴 요소도 어둡게 보여서 고르고 옮길 수 있다.
	 */
	static void testVanillaHudHide(ClientGameTestContext context, TestInput input, TestServerContext server) {
		for (VanillaHudElement element : List.of(Modules.SCOREBOARD, Modules.BOSSBAR)) {
			String name = element.id();
			BooleanSetting hidden = (BooleanSetting) element.settings().stream().filter(setting -> setting.id().equals("hidden")).findFirst().orElse(null);
			check(hidden != null && !hidden.get(), name + ": 꺼져 있는 \"숨기기\" 설정이 없습니다");
			context.runOnClient(minecraft -> Modules.HUD.forEach(other -> other.setEnabled(false)));

			if (element == Modules.SCOREBOARD) {
				server.runCommand("scoreboard objectives add hide dummy {\"text\":\"███\",\"color\":\"aqua\"}");
				server.runCommand("scoreboard objectives setdisplay sidebar hide");
				server.runCommand("scoreboard players set Alpha hide 3");
			} else {
				server.runCommand("bossbar add cafe:hide {\"text\":\"███\",\"color\":\"aqua\"}");
				server.runCommand("bossbar set cafe:hide players @a");
			}

			context.waitTicks(10);
			double[] vanilla = markerBounds(context, name + "-hide-vanilla");
			check(vanilla[0] > 50, name + ": 바닐라가 그린 표시가 보이지 않습니다 (이 검사의 전제): " + describe(vanilla));
			context.runOnClient(minecraft -> {
				element.setEnabled(true);
				hidden.set(true);
			});
			context.waitTicks(3);
			check(markerBounds(context, name + "-hide")[0] == 0, name + ": 숨기기를 켰는데 화면에 남아 있습니다");

			// 전체 스위치나 모듈을 끄면 숨기기와 상관없이 바닐라 그대로다.
			context.runOnClient(minecraft -> MasterSwitch.set(false));
			context.waitTicks(3);
			double[] masterOff = markerBounds(context, name + "-hide-master-off");
			context.runOnClient(minecraft -> {
				MasterSwitch.set(true);
				element.setEnabled(false);
			});
			context.waitTicks(3);
			double[] moduleOff = markerBounds(context, name + "-hide-module-off");
			check(Arrays.equals(masterOff, vanilla) && Arrays.equals(moduleOff, vanilla), name + ": 전체 스위치나 모듈을 껐는데 바닐라와 다릅니다: 바닐라 " + describe(vanilla) + ", 전체 끔 "
				+ describe(masterOff) + ", 모듈 끔 " + describe(moduleOff));

			// 배치 화면: 실제 내용은 여전히 숨고, 그 자리에 예시가 어둡게 보인다. 숨기기를 끄면 밝은 실제 내용이 돌아온다.
			openHudEditor(context, input, element);
			context.waitTicks(3);
			int[] box = elementBox(context, element);
			BufferedImage dark = readImage(context.takeScreenshot(name + "-hide-edit"));
			java.util.function.IntPredicate bright = rgb -> Math.max(rgb >> 16 & 0xFF, Math.max(rgb >> 8 & 0xFF, rgb & 0xFF)) > 0x80;
			int brightHidden = countPixels(context, dark, box, bright);
			context.runOnClient(minecraft -> hidden.set(false));
			context.waitTicks(3);
			int brightShown = countPixels(context, readImage(context.takeScreenshot(name + "-hide-edit-shown")), elementBox(context, element), bright);
			check(brightHidden == 0 && brightShown > 50, name + ": 배치 화면에서 숨긴 요소는 어둡게, 숨기지 않은 요소는 그대로 보여야 합니다: 밝은 픽셀 " + brightHidden + " / " + brightShown);
			closeHudEditor(context);
			context.runOnClient(minecraft -> Modules.HUD.forEach(other -> other.setEnabled(other == element)));
			context.waitTicks(3);
			double[] shown = markerBounds(context, name + "-hide-off");
			check(Arrays.equals(shown, vanilla), name + ": 숨기기를 껐는데 바닐라와 다릅니다: " + describe(vanilla) + " → " + describe(shown));
			server.runCommand(element == Modules.SCOREBOARD ? "scoreboard objectives remove hide" : "bossbar remove cafe:hide");
			context.waitTicks(5);
		}

		closeHudEditor(context);
	}

	/**
	 * 전체 스위치를 끈 채 연 배치 화면. 손대지 않은 스코어보드와 보스바는 바닐라가 그 자리에 그리고 있으므로 예시를 겹쳐 그리지 않는다.
	 * 옮긴 요소는 옮긴 자리에 예시가 보이고(실제 내용은 바닐라 자리에 있다), 숨긴 요소는 켜져 있을 때처럼 어둡게 보인다.
	 */
	static void testVanillaHudMasterOff(ClientGameTestContext context, TestInput input, TestServerContext server) {
		java.util.function.IntPredicate bright = rgb -> Math.max(rgb >> 16 & 0xFF, Math.max(rgb >> 8 & 0xFF, rgb & 0xFF)) > 0x80;
		server.runCommand("scoreboard objectives add masteroff dummy {\"text\":\"███\",\"color\":\"aqua\"}");
		server.runCommand("scoreboard objectives setdisplay sidebar masteroff");
		server.runCommand("scoreboard players set Alpha masteroff 3");
		server.runCommand("bossbar add cafe:masteroff {\"text\":\"███\",\"color\":\"aqua\"}");
		server.runCommand("bossbar set cafe:masteroff players @a");
		context.waitTicks(10);

		for (VanillaHudElement element : List.of(Modules.SCOREBOARD, Modules.BOSSBAR)) {
			String name = element.id();
			BooleanSetting hidden = element == Modules.SCOREBOARD ? Modules.SCOREBOARD.hidden : Modules.BOSSBAR.hidden;
			openHudEditor(context, input, element);
			int[] box = elementBox(context, element);
			BufferedImage on = readImage(context.takeScreenshot(name + "-edit-master-on"));
			context.runOnClient(minecraft -> MasterSwitch.set(false));
			context.waitTicks(3);
			int[] offBox = elementBox(context, element);
			int changed = differentPixels(context, on, readImage(context.takeScreenshot(name + "-edit-master-off")), box);
			context.runOnClient(minecraft -> element.setPosition(minecraft, 30, 150, minecraft.getWindow().getGuiScaledWidth(), minecraft.getWindow().getGuiScaledHeight()));
			context.waitTicks(3);
			int[] movedBox = elementBox(context, element);
			int sample = countPixels(context, readImage(context.takeScreenshot(name + "-edit-master-off-moved")), movedBox, rgb -> Math.min(rgb >> 16 & 0xFF, Math.min(rgb >> 8 & 0xFF, rgb & 0xFF)) > 0xF0);
			context.runOnClient(minecraft -> {
				element.resetPosition();
				hidden.set(true);
			});
			context.waitTicks(3);
			int uncovered = countPixels(context, readImage(context.takeScreenshot(name + "-edit-master-off-hidden")), elementBox(context, element), bright);
			context.runOnClient(minecraft -> {
				hidden.reset();
				MasterSwitch.set(true);
			});
			closeHudEditor(context);
			check(Arrays.equals(box, offBox) && changed < 20, name + ": 전체 스위치를 끈 배치 화면에 실제 내용과 예시가 겹쳐 보입니다: 상자 " + Arrays.toString(box) + " → " + Arrays.toString(offBox) + ", 달라진 픽셀 " + changed);
			check(movedBox[0] == 30 && movedBox[1] == 150 && sample > 20, name + ": 전체 스위치를 끄고 옮긴 자리에 예시가 없습니다: " + Arrays.toString(movedBox) + ", 흰 픽셀 " + sample);
			check(uncovered == 0, name + ": 전체 스위치를 끈 배치 화면에서 숨긴 요소가 어둡게 보이지 않습니다: 밝은 픽셀 " + uncovered);
		}

		server.runCommand("scoreboard objectives remove masteroff");
		server.runCommand("bossbar remove cafe:masteroff");
		context.waitTicks(5);
	}

	/**
	 * 요소의 x 가 x 에서 2px 안인지. FPS 처럼 글자 폭이 바뀌는 요소는 자리를 화면 폭에 대한 비율로 적으므로(HudElement#x),
	 * 숫자의 자릿수가 바뀌면(99 → 100 FPS) 놓은 자리에서 1~2px 움직인다. 끌어서 옮긴 것(20px)과 그대로인 것은 가를 수 있다.
	 */
	static boolean atX(ClientGameTestContext context, HudElement element, int x) {
		return Math.abs(position(context, element)[0] - x) <= 2;
	}

	static int[] position(ClientGameTestContext context, HudElement element) {
		return context.computeOnClient(minecraft -> new int[] {
			element.x(minecraft, minecraft.getWindow().getGuiScaledWidth()), element.y(minecraft, minecraft.getWindow().getGuiScaledHeight())
		});
	}

	/** HUD 위치 편집: 끌기, Shift 맞춤, 방향키 세밀 조정, 휠 크기 조절, 우클릭 설정. */
	static void testHudEditor(ClientGameTestContext context, TestInput input) {
		context.runOnClient(minecraft -> {
			for (HudElement element : Modules.HUD) {
				// 인벤토리 HUD 는 기본으로 꺼져 있다. 아래 검사의 배치가 달라지지 않게 여기서도 켜지 않는다 (testInventoryHud 가 따로 본다).
				element.setEnabled(element != Modules.INVENTORY);
				element.resetPosition();
			}
		});
		context.setScreen(() -> new HudEditScreen(null));
		// 편집 화면에서는 비어 있는 요소(콤보, 리치, 포션)도 예시 내용으로 보여야 한다.
		check(context.computeOnClient(minecraft -> Modules.COMBO.hasContent(minecraft) || HudElement.isEditing()), "편집 화면에서 편집 상태가 켜지지 않았습니다");
		context.takeScreenshot("hud-edit");

		int screenWidth = context.computeOnClient(minecraft -> Game.screen().width);
		int screenHeight = context.computeOnClient(minecraft -> Game.screen().height);
		int fpsWidth = context.computeOnClient(Modules.FPS::width);
		int fpsHeight = context.computeOnClient(Modules.FPS::height);

		// 1) 그냥 끌면 놓은 자리에 그대로 간다.
		int[] start = position(context, Modules.FPS);
		context.runOnClient(minecraft -> {
			Inputs.mouseClicked(Game.screen(), start[0] + 3, start[1] + 3, Keys.MOUSE_LEFT);
			Inputs.mouseDragged(Game.screen(), 203, 83, Keys.MOUSE_LEFT, 0, 0);
			Inputs.mouseReleased(Game.screen(), 203, 83, Keys.MOUSE_LEFT);
		});
		int[] moved = position(context, Modules.FPS);
		check(moved[0] == 200 && moved[1] == 80, "HUD 드래그 위치가 다릅니다: " + moved[0] + ", " + moved[1]);

		// 2) 방향키: 1픽셀, Shift 와 함께면 10픽셀.
		//    FPS 상자의 폭은 글자의 자릿수를 따라 바뀌고(Sodium 에서는 FPS 가 100 언저리라 99 ↔ 100 이 잦다), 위치는 (화면 − 폭)에 대한 비율로 저장되므로
		//    폭이 바뀌면 그려지는 x 도 몇 픽셀 옮겨 간다. 그래서 키마다 누르기 직전과 직후의 자리를 틱을 보내지 않고 잰다 (그 사이에는 FPS 가 바뀌지 않는다).
		checkArrowMove(context, input, Keys.RIGHT, false, 1, 0);
		checkArrowMove(context, input, Keys.DOWN, false, 0, 1);
		checkArrowMove(context, input, Keys.LEFT, true, -10, 0);
		checkArrowMove(context, input, Keys.UP, true, 0, -10);
		int[] jumped = position(context, Modules.FPS);

		// 맞춤 검사는 가장 가까운 안내선에 붙는지를 보는 것이라, 기준이 분명하도록 FPS 와 CPS 만 남긴다.
		// CPS 는 화면 가운데 안내선과 헷갈리지 않는 곳(왼쪽 위)에 고정해 둔다. 기본 위치는 미니맵 모드 유무에 따라 달라진다.
		context.runOnClient(minecraft -> {
			for (HudElement element : Modules.HUD) {
				element.setEnabled(element == Modules.FPS || element == Modules.CPS);
			}

			// 채팅 검색칸도 켜져 있으면 배치 화면에 나와서 안내선이 된다. 이 검사 동안 끈다.
			Modules.CHAT_SEARCH.setEnabled(false);
			Modules.CPS.setPosition(minecraft, 20, 30, Game.screen().width, Game.screen().height);
		});

		// 3) Shift 없이 화면 가운데 근처로 끌면 붙지 않는다.
		//    (191, 71) 언저리의 FPS 는 배치 화면의 [설정] 버튼(y 63~83)에 걸쳐 버튼 밖으로 아래 2픽셀만 나와 있다. 버튼 밖에 잡을 곳이 없는 요소는
		//    버튼보다 먼저 잡혀야 한다 (HudEditScreen.aboveButtons). 그래서 버튼 위를 눌러도 FPS 가 끌린다.
		int centerX = (int) Math.round(screenWidth / 2.0 - fpsWidth / 2.0);
		int centerY = (int) Math.round(screenHeight / 2.0 - fpsHeight / 2.0);
		context.runOnClient(minecraft -> {
			Inputs.mouseClicked(Game.screen(), jumped[0] + 3, jumped[1] + 3, Keys.MOUSE_LEFT);
			Inputs.mouseDragged(Game.screen(), centerX + 4 + 3, centerY - 4 + 3, Keys.MOUSE_LEFT, 0, 0);
			Inputs.mouseReleased(Game.screen(), centerX + 4 + 3, centerY - 4 + 3, Keys.MOUSE_LEFT);
		});
		int[] free = position(context, Modules.FPS);
		check(free[0] == centerX + 4 && free[1] == centerY - 4, "Shift 를 누르지 않았는데 위치가 바뀌었습니다: " + free[0] + ", " + free[1]);

		// 4) Shift 를 누른 채 끌면 화면 가운데 안내선에 붙는다.
		input.holdShift();
		context.runOnClient(minecraft -> {
			Inputs.mouseClicked(Game.screen(), free[0] + 3, free[1] + 3, Keys.MOUSE_LEFT);
			Inputs.mouseDragged(Game.screen(), free[0] + 3 - 1, free[1] + 3 + 1, Keys.MOUSE_LEFT, 0, 0);
		});
		context.takeScreenshot("hud-edit-snap-center");
		context.runOnClient(minecraft -> Inputs.mouseReleased(Game.screen(), free[0] + 2, free[1] + 4, Keys.MOUSE_LEFT));
		int[] snapped = position(context, Modules.FPS);
		// 가운데 자리는 지금 폭으로 센다: 처음 잰 폭과 달라졌을 수 있다 (2번 참고. 위의 스크린샷을 찍는 동안에도 FPS 가 바뀐다).
		int snappedCenterX = context.computeOnClient(minecraft -> (int) Math.round(screenWidth / 2.0 - Modules.FPS.width(minecraft) / 2.0));
		check(snapped[0] == snappedCenterX && snapped[1] == centerY, "화면 가운데에 붙지 않았습니다: " + snapped[0] + ", " + snapped[1] + " (기대 " + snappedCenterX + ", " + centerY + ")");

		// 5) Shift 를 누른 채 다른 요소(CPS) 바로 아래 근처로 끌면 그 요소의 아래쪽에 붙는다.
		// 가로는 CPS 의 왼쪽 가장자리에 그대로 둔다: 상자 폭이 글자에 맞춰 바뀌므로 가로로 비켜 두면 다른 요소의 가장자리가 더 가까울 수 있다
		// (가로로 붙는 것은 4번이 확인한다).
		int[] cps = position(context, Modules.CPS);
		int cpsHeight = context.computeOnClient(Modules.CPS::height);
		context.runOnClient(minecraft -> {
			Inputs.mouseClicked(Game.screen(), snapped[0] + 3, snapped[1] + 3, Keys.MOUSE_LEFT);
			Inputs.mouseDragged(Game.screen(), cps[0] + 3, cps[1] + cpsHeight + 5 + 3, Keys.MOUSE_LEFT, 0, 0);
			Inputs.mouseReleased(Game.screen(), cps[0] + 3, cps[1] + cpsHeight + 5 + 3, Keys.MOUSE_LEFT);
		});
		input.releaseShift();
		int[] aligned = position(context, Modules.FPS);
		check(aligned[0] == cps[0] && aligned[1] == cps[1] + cpsHeight, "다른 요소에 맞춰 붙지 않았습니다: " + aligned[0] + ", " + aligned[1]);

		// 6) 화면 밖으로 끌어도 화면 안에 머문다.
		context.runOnClient(minecraft -> {
			Inputs.mouseClicked(Game.screen(), aligned[0] + 3, aligned[1] + 3, Keys.MOUSE_LEFT);
			Inputs.mouseDragged(Game.screen(), -500, 9999, Keys.MOUSE_LEFT, 0, 0);
			Inputs.mouseReleased(Game.screen(), -500, 9999, Keys.MOUSE_LEFT);
		});
		int[] clamped = position(context, Modules.FPS);
		check(clamped[0] == 0 && clamped[1] == screenHeight - fpsHeight, "화면 밖으로 나갔습니다: " + clamped[0] + ", " + clamped[1]);

		// 7) 휠: 크기 조절 (왼쪽 위 모서리는 제자리).
		context.runOnClient(minecraft -> {
			Inputs.mouseClicked(Game.screen(), clamped[0] + 3, clamped[1] + 3, Keys.MOUSE_LEFT);
			Inputs.mouseDragged(Game.screen(), 150 + 3, 60 + 3, Keys.MOUSE_LEFT, 0, 0);
			Inputs.mouseReleased(Game.screen(), 150 + 3, 60 + 3, Keys.MOUSE_LEFT);
			Inputs.mouseScrolled(Game.screen(), 153, 63, 1);
			Inputs.mouseScrolled(Game.screen(), 153, 63, 1);
		});
		check(near(Modules.FPS.scale.get(), 1.2), "휠로 크기가 바뀌지 않았습니다: " + Modules.FPS.scale.get());
		int[] scaled = position(context, Modules.FPS);
		check(scaled[0] == 150 && scaled[1] == 60, "크기를 바꾸면서 위치가 움직였습니다: " + scaled[0] + ", " + scaled[1]);
		check(context.computeOnClient(Modules.FPS::width) > fpsWidth, "크기를 키웠는데 폭이 그대로입니다");
		context.takeScreenshot("hud-edit-selected-scaled");

		// 8) 우클릭 메뉴의 [설정]: 그 요소의 설정 화면이 열리고, 완료하면 편집 화면으로 돌아온다.
		rightClickSettings(context, 153, 63);
		context.waitForScreen(ModuleSettingsScreen.class);
		context.clickScreenButton("gui.done");
		context.waitForScreen(HudEditScreen.class);

		// 9) 개별 초기화: 요소를 우클릭한 설정 화면의 "위치 초기화"는 그 요소만 기본 위치로 돌리고 크기는 그대로다. R 키도 같다.
		context.runOnClient(minecraft -> ((HudEditScreen) Game.screen()).clearSelection());
		int[] cpsMoved = position(context, Modules.CPS);
		rightClickSettings(context, 153, 63);
		context.waitForScreen(ModuleSettingsScreen.class);
		context.takeScreenshot("hud-element-settings-reset");
		Inputs.pressScreenButton(context, "cafeteria.action.hud_reset_position");
		context.clickScreenButton("gui.done");
		context.waitForScreen(HudEditScreen.class);
		int[] fpsReset = position(context, Modules.FPS);
		// 크기(1.2배)가 그대로라 기본 위치의 좌표도 처음(start)과 다를 수 있다. 다시 초기화해도 그 자리인지로 확인한다.
		context.runOnClient(minecraft -> Modules.FPS.resetPosition());
		check(java.util.Arrays.equals(position(context, Modules.FPS), fpsReset), "선택 위치 초기화 후 FPS 가 기본 위치가 아닙니다: " + fpsReset[0] + ", " + fpsReset[1]);
		check(fpsReset[0] != 150 || fpsReset[1] != 60, "선택 위치 초기화를 눌렀는데 FPS 가 그대로입니다");
		check(java.util.Arrays.equals(position(context, Modules.CPS), cpsMoved), "선택하지 않은 CPS 까지 초기화됐습니다");
		check(near(Modules.FPS.scale.get(), 1.2), "위치 초기화가 크기까지 바꿨습니다: " + Modules.FPS.scale.get());
		context.runOnClient(minecraft -> {
			((HudEditScreen) Game.screen()).clearSelection();
			Inputs.mouseClicked(Game.screen(), cpsMoved[0] + 3, cpsMoved[1] + 3, Keys.MOUSE_LEFT);
			Inputs.mouseReleased(Game.screen(), cpsMoved[0] + 3, cpsMoved[1] + 3, Keys.MOUSE_LEFT);
		});
		check(selection(context).equals(Set.of(Modules.CPS)), "CPS 만 선택되지 않았습니다: " + names(selection(context)));
		input.pressKey(Keys.R);
		int[] cpsReset = position(context, Modules.CPS);
		check(!java.util.Arrays.equals(cpsReset, cpsMoved), "R 키로 CPS 위치가 초기화되지 않았습니다");
		context.runOnClient(minecraft -> Modules.CPS.resetPosition());
		check(java.util.Arrays.equals(position(context, Modules.CPS), cpsReset), "R 키로 돌아간 자리가 CPS 기본 위치가 아닙니다");

		clickResetAll(context);
		context.runOnClient(minecraft -> Modules.FPS.scale.reset());
		int[] reset = position(context, Modules.FPS);
		check(reset[0] == start[0] && reset[1] == start[1], "위치 초기화 후 원래 자리가 아닙니다: " + reset[0] + ", " + reset[1]);
		context.clickScreenButton("gui.done");
		context.waitFor(minecraft -> Game.screen() == null);
		check(!context.computeOnClient(minecraft -> HudElement.isEditing()), "편집 화면을 닫았는데 편집 상태가 남아 있습니다");

		// 기본 상태로 되돌린다.
		context.runOnClient(minecraft -> {
			for (HudElement element : Modules.HUD) {
				element.setEnabled(defaultHudEnabled(element));
			}

			Modules.CHAT_SEARCH.setEnabled(true);
		});
	}

	/**
	 * 스크린샷에서 표시 색(밝은 청록, 채팅 색 이름으로 aqua)인 픽셀의 개수와 영역(왼쪽, 위, 오른쪽, 아래)을 GUI 좌표로 돌려준다.
	 * 바닐라가 그리는 타이틀·스코어보드·보스바·채팅이 실제로 어디에 얼마나 크게 그려졌는지 재는 데 쓴다.
	 */
	static double[] markerBounds(ClientGameTestContext context, String name) {
		BufferedImage image = readImage(context.takeScreenshot(name));
		double scale = context.computeOnClient(minecraft -> minecraft.getWindow().getGuiScale());
		int count = 0;
		int left = Integer.MAX_VALUE;
		int top = Integer.MAX_VALUE;
		int right = -1;
		int bottom = -1;

		for (int y = 0; y < image.getHeight(); y++) {
			for (int x = 0; x < image.getWidth(); x++) {
				int rgb = image.getRGB(x, y);

				if ((rgb >> 16 & 0xFF) < 130 && (rgb >> 8 & 0xFF) > 200 && (rgb & 0xFF) > 200) {
					count++;
					left = Math.min(left, x);
					top = Math.min(top, y);
					right = Math.max(right, x);
					bottom = Math.max(bottom, y);
				}
			}
		}

		if (count == 0) {
			return new double[] {0, 0, 0, 0, 0};
		}

		return new double[] {count, left / scale, top / scale, (right + 1) / scale, (bottom + 1) / scale};
	}

	static String describe(double[] bounds) {
		return java.util.Arrays.toString(bounds);
	}

	/** 스크린샷의 상자 안에서 편집 화면 보스바 예시의 막대 색(자홍색)인 픽셀 수. */
	static int sampleBarPixels(ClientGameTestContext context, BufferedImage image, int[] box) {
		int scale = context.computeOnClient(minecraft -> (int) minecraft.getWindow().getGuiScale());
		int count = 0;

		for (int y = Math.max(0, box[1] * scale); y < Math.min(image.getHeight(), (box[1] + box[3]) * scale); y++) {
			for (int x = Math.max(0, box[0] * scale); x < Math.min(image.getWidth(), (box[0] + box[2]) * scale); x++) {
				int rgb = image.getRGB(x, y);

				if ((rgb >> 16 & 0xFF) > 200 && (rgb >> 8 & 0xFF) < 60 && (rgb & 0xFF) > 140) {
					count++;
				}
			}
		}

		return count;
	}

	/**
	 * 보스바(화면 위): 기본 상태는 바닐라와 같고, 크기만 바꾸면 위쪽 가운데에 그대로 있으며, 옮기면 그 자리에 그려진다.
	 * 보스바가 여러 개면 전체가 한 덩어리다. 보스바가 없을 때 편집 화면에는 예시가 보인다.
	 */
	static void testBossbarPlacement(ClientGameTestContext context, TestServerContext server) {
		check(Modules.BOSSBAR.isEnabled(), "보스바 요소는 기본으로 켜져 있어야 합니다");
		int width = context.computeOnClient(minecraft -> minecraft.getWindow().getGuiScaledWidth());
		int height = context.computeOnClient(minecraft -> minecraft.getWindow().getGuiScaledHeight());
		context.runOnClient(minecraft -> {
			for (HudElement element : Modules.HUD) {
				element.setEnabled(element == Modules.BOSSBAR);
			}
		});
		context.waitTicks(3);
		check(markerBounds(context, "bossbar-none")[0] == 0, "배경에 표시 색과 같은 픽셀이 있어서 잴 수 없습니다");
		server.runCommand("bossbar add cafe:test {\"text\":\"███\",\"color\":\"aqua\"}");
		server.runCommand("bossbar set cafe:test players @a");
		context.waitTicks(10);

		// 1) 기본 상태는 요소를 끈 것(바닐라 그대로)과 같고, 화면 위쪽 가운데에 있다.
		context.runOnClient(minecraft -> Modules.BOSSBAR.setEnabled(false));
		context.waitTicks(3);
		double[] vanilla = markerBounds(context, "bossbar-vanilla");
		check(vanilla[0] > 50, "보스바 이름이 화면에 보이지 않습니다: " + describe(vanilla));
		context.runOnClient(minecraft -> Modules.BOSSBAR.setEnabled(true));
		context.waitTicks(3);
		double[] normal = markerBounds(context, "bossbar-default");
		check(java.util.Arrays.equals(normal, vanilla), "기본 상태의 보스바가 바닐라와 다르게 그려졌습니다: " + describe(vanilla) + " → " + describe(normal));
		check(Math.abs((normal[1] + normal[3]) / 2 - width / 2.0) <= 2 && normal[2] <= 20, "보스바가 화면 위쪽 가운데에 있지 않습니다: " + describe(normal));
		check(context.computeOnClient(Modules.BOSSBAR::isLive), "화면에 뜬 보스바를 요소가 알지 못합니다");
		int[] normalBox = elementBox(context, Modules.BOSSBAR);
		check(java.util.Arrays.equals(normalBox, new int[] {width / 2 - 91, 3, 182, 14}), "보스바 상자가 바닐라 배치와 다릅니다: " + java.util.Arrays.toString(normalBox));
		check(inside(normal, normalBox), "보스바 이름이 요소 상자 밖에 그려졌습니다: " + describe(normal));

		// 2) 보스바가 둘이면 둘을 합친 높이가 한 덩어리다.
		server.runCommand("bossbar add cafe:second {\"text\":\"second\"}");
		server.runCommand("bossbar set cafe:second players @a");
		context.waitTicks(10);
		int[] doubleBox = elementBox(context, Modules.BOSSBAR);
		check(doubleBox[3] == 19 * 2 - 5 && doubleBox[1] == 3, "보스바 두 개의 상자 높이가 다릅니다: " + java.util.Arrays.toString(doubleBox));
		server.runCommand("bossbar remove cafe:second");
		context.waitTicks(10);

		// 3) 옮기지 않고 크기만 바꾸면 위쪽 가운데에 그대로 있다.
		context.runOnClient(minecraft -> Modules.BOSSBAR.rescale(minecraft, 1.5, width, height));
		context.waitTicks(3);
		double[] grown = markerBounds(context, "bossbar-grown");
		int[] grownBox = elementBox(context, Modules.BOSSBAR);
		check(!Modules.BOSSBAR.isMoved(), "크기만 바꿨는데 옮긴 것으로 처리됐습니다");
		check(Math.abs((grown[1] + grown[3]) / 2 - width / 2.0) <= 3 && grownBox[1] <= 4, "크기를 키운 보스바가 위쪽 가운데에서 벗어났습니다: " + describe(grown) + " / 상자 " + java.util.Arrays.toString(grownBox));
		check(inside(grown, grownBox), "키운 보스바가 요소 상자 밖에 그려졌습니다: " + describe(grown) + " / 상자 " + java.util.Arrays.toString(grownBox));
		check(Math.abs((grown[3] - grown[1]) - (normal[3] - normal[1]) * 1.5) <= 2, "보스바가 1.5배가 되지 않았습니다: " + describe(normal) + " → " + describe(grown));

		// 4) 왼쪽 아래로 옮기고 절반 크기로 줄이면 그 자리에 그려진다.
		context.runOnClient(minecraft -> {
			Modules.BOSSBAR.scale.set(0.5);
			Modules.BOSSBAR.setPosition(minecraft, 20, height - 60, width, height);
		});
		context.waitTicks(3);
		double[] placed = markerBounds(context, "bossbar-moved-half");
		int[] placedBox = elementBox(context, Modules.BOSSBAR);
		check(placedBox[0] == 20 && placedBox[1] == height - 60 && placedBox[2] == 91, "보스바 요소가 옮긴 자리·크기가 아닙니다: " + java.util.Arrays.toString(placedBox));
		check(inside(placed, placedBox), "옮긴 보스바가 요소 상자 밖에 그려졌습니다: " + describe(placed) + " / 상자 " + java.util.Arrays.toString(placedBox));

		// 5) 보스바를 없애고 되돌린다. 보스바가 없을 때는 편집 화면에서만 예시가 보인다.
		server.runCommand("bossbar remove cafe:test");
		context.waitTicks(10);
		context.runOnClient(minecraft -> {
			Modules.BOSSBAR.scale.reset();
			Modules.BOSSBAR.resetPosition();
		});
		check(markerBounds(context, "bossbar-removed")[0] == 0, "보스바를 지웠는데 화면에 남아 있습니다");
		check(!context.computeOnClient(Modules.BOSSBAR::isLive), "보스바가 없는데 떠 있다고 판단했습니다");
		// 채팅 검색칸의 기본 자리가 이 화면 높이(240)에서는 보스바 줄이라, 배치 화면에서 보스바 예시를 가린다. 이 검사 동안 끈다.
		context.runOnClient(minecraft -> Modules.CHAT_SEARCH.setEnabled(false));
		context.setScreen(() -> new HudEditScreen(null));
		context.waitTicks(3);
		int[] sampleBox = elementBox(context, Modules.BOSSBAR);
		check(sampleBox[1] == 3 && sampleBox[2] >= 182 && sampleBox[3] == 14, "편집 화면의 보스바 예시 상자가 이상합니다: " + java.util.Arrays.toString(sampleBox));
		BufferedImage editing = readImage(context.takeScreenshot("hud-edit-bossbar-sample"));
		context.clickScreenButton("gui.done");
		context.waitFor(minecraft -> Game.screen() == null);
		context.waitTicks(3);
		BufferedImage plain = readImage(context.takeScreenshot("bossbar-no-sample"));
		int sampleBar = sampleBarPixels(context, editing, sampleBox);
		int plainBar = sampleBarPixels(context, plain, sampleBox);
		check(sampleBar > 300 && plainBar == 0, "보스바 예시가 편집 화면에서만 보여야 합니다: 편집 화면 " + sampleBar + "픽셀, 평소 " + plainBar + "픽셀");

		context.runOnClient(minecraft -> {
			for (HudElement element : Modules.HUD) {
				element.setEnabled(defaultHudEnabled(element));
			}

			Modules.CHAT_SEARCH.setEnabled(true);
		});
	}

	/**
	 * 기본 배치: 모든 요소가 기본 위치·기본 크기일 때 인벤토리 HUD 가 기본으로 켜져 있는 다른 요소와 겹치지 않아야 한다.
	 * 편집 화면에서 잰다. 거기서는 비어 있는 요소(갑옷, 포션, 타이틀 등)도 예시 내용의 크기로 자리를 차지한다.
	 * 갑옷을 입지 않았고 효과도 걸려 있지 않을 때 부른다 (그래야 예시 크기로 잰다).
	 */
	static void checkInventoryDefaultLayout(ClientGameTestContext context) {
		context.runOnClient(minecraft -> {
			// 알림(토스트)도 오른쪽 위에 뜬다. 스크린샷에서 인벤토리 HUD 를 가리지 않게 치운다.
			toasts(minecraft).clear();

			for (HudElement element : Modules.HUD) {
				element.resetPosition();
				element.scale.reset();
			}

			Modules.INVENTORY.setEnabled(true);
		});
		context.setScreen(() -> new HudEditScreen(null));
		context.waitTicks(3);
		int[] inventory = elementBox(context, Modules.INVENTORY);
		List<String> overlaps = inventoryOverlaps(context);
		context.takeScreenshot("inventory-hud-default-layout");

		// 이 검사가 겹침을 실제로 잡아내는지: 인벤토리 HUD 를 키스트로크 자리로 옮기면 키스트로크와 겹친다고 나와야 한다.
		int[] keystrokes = elementBox(context, Modules.KEYSTROKES);
		context.runOnClient(minecraft -> Modules.INVENTORY.setPosition(minecraft, keystrokes[0], keystrokes[1], Game.screen().width, Game.screen().height));
		List<String> moved = inventoryOverlaps(context);
		context.runOnClient(minecraft -> Modules.INVENTORY.resetPosition());

		context.clickScreenButton("gui.done");
		context.waitFor(minecraft -> Game.screen() == null);
		context.runOnClient(minecraft -> Modules.INVENTORY.setEnabled(false));
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 기본 배치 — 인벤토리 HUD 상자 {}, 겹치는 요소(겹친 크기) {} / 키스트로크 자리로 옮겼을 때 {}",
			Arrays.toString(inventory), overlaps, moved);
		check(moved.stream().anyMatch(overlap -> overlap.startsWith("keystrokes ")), "인벤토리 HUD 를 키스트로크 자리로 옮겼는데 겹침을 찾지 못했습니다: " + moved);
		// 보스바만은 겹친다. 바닐라가 화면 위쪽 가운데에 너비 182로 그리는 자리라서, GUI 너비가 510 보다 좁으면
		// 그 오른쪽 끝이 오른쪽 위에 있는 인벤토리 HUD 의 왼쪽 끝과 겹친다. 이 검사의 화면(427x240)에서는 40x14 이고, 다른 크기로 겹치면 실패한다.
		overlaps.remove("bossbar 40x14");
		check(overlaps.isEmpty(), "기본 위치의 인벤토리 HUD 가 기본으로 켜져 있는 요소와 겹칩니다 (요소와 겹친 크기): " + overlaps + " / 인벤토리 HUD 상자 " + Arrays.toString(inventory));
	}

	/**
	 * 갑옷 HUD 의 내구도 게이지와 두 손. 판마다의 testStatusHuds 가 입히고 쥐여 준 채로 부른다: 닳지 않은 투구, 닳은 흉갑, 닳은 부츠,
	 * 주 손의 다이아몬드 검, 왼손의 닳은 방패. 줄은 투구 0, 흉갑 1, 부츠 2, 검 3, 방패 4 다.
	 * 게이지는 바닐라의 것이라 닳은 물건의 아이콘 아래쪽에만 그려지고 HUD 크기를 따른다. 주 손이 비면 왼손만 한 줄이다.
	 * 스크린샷 status-huds 를 찍는다. 끝나면 주 손과 HUD 크기는 부를 때대로 두고, 왼손은 비운다
	 * (뒤이은 포션 아이콘 검사는 화면을 재므로, 1인칭으로 왼쪽 아래에 보이는 왼손 물건이 없던 때와 같게 한다).
	 */
	static void checkArmorGauges(ClientGameTestContext context, TestServerContext server) {
		ItemStack[] stacks = context.computeOnClient(minecraft -> new ItemStack[] {minecraft.player.getItemBySlot(EquipmentSlot.HEAD), minecraft.player.getItemBySlot(EquipmentSlot.CHEST), minecraft.player.getOffhandItem()});
		int[] box = elementBox(context, Modules.ARMOR);
		BufferedImage image = readImage(context.takeScreenshot("status-huds"));
		// 닳지 않은 물건에는 게이지가 없다.
		checkGauge(context, image, box, 0, stacks[0], false);
		checkGauge(context, image, box, 1, stacks[1], true);
		checkGauge(context, image, box, 4, stacks[2], true);

		double scale = context.computeOnClient(minecraft -> Modules.ARMOR.scale.get());

		for (double size : new double[] {0.5, 2.0}) {
			context.runOnClient(minecraft -> Modules.ARMOR.scale.set(size));
			context.waitTicks(2);
			int[] scaled = elementBox(context, Modules.ARMOR);
			checkGauge(context, readImage(context.takeScreenshot("status-huds-" + Math.round(size * 100))), scaled, 1, stacks[1], true);
		}

		context.runOnClient(minecraft -> Modules.ARMOR.scale.set(scale));

		server.runCommand("item replace entity @a weapon.mainhand with minecraft:air");
		context.waitTicks(5);
		int offhandOnly = context.computeOnClient(Modules.ARMOR::height);
		check(offhandOnly == 4 * 17 - 1, "주 손을 비우고 왼손에만 들었는데 갑옷 HUD 가 갑옷 셋과 왼손의 네 줄이 아닙니다: 높이 " + offhandOnly);
		server.runCommand("item replace entity @a weapon.mainhand with minecraft:diamond_sword");

		// 겹친 개수는 옆의 글자(x64)로 보이므로, 바닐라가 개수를 쓰는 아이콘의 오른쪽 아래는 한 개만 들었을 때와 같아야 한다.
		// 한 개일 때 없던 흰 픽셀(바닐라 개수 글자의 색)만 센다: 효과 입자가 아이콘의 투명한 곳 뒤로 지나가도 흔들리지 않는다.
		server.runCommand("item replace entity @a weapon.offhand with minecraft:cobblestone 64");
		context.waitTicks(5);
		int[] stackedBox = elementBox(context, Modules.ARMOR);
		BufferedImage stacked = readImage(context.takeScreenshot("armor-offhand-64"));
		server.runCommand("item replace entity @a weapon.offhand with minecraft:cobblestone");
		context.waitTicks(5);
		int[] singleBox = elementBox(context, Modules.ARMOR);
		BufferedImage single = readImage(context.takeScreenshot("armor-offhand-1"));
		check(stackedBox[3] == 5 * 17 - 1 && Arrays.equals(stackedBox, singleBox), "왼손의 조약돌이 갑옷 HUD 의 다섯째 줄에 같은 자리로 나오지 않아 개수 글자를 비교할 수 없습니다: "
			+ Arrays.toString(stackedBox) + ", " + Arrays.toString(singleBox));
		int gui = context.computeOnClient(minecraft -> (int) minecraft.getWindow().getGuiScale());
		// 다섯째 줄(4 * 17)의 아이콘 자리에서 바닐라가 "64" 를 쓰는 곳: (x + 17 - 글자 폭, y + 9) 부터 그림자까지 12x8.
		int[] corner = {stackedBox[0] + 5, stackedBox[1] + 4 * 17 + 9, 12, 8};
		int newWhite = 0;

		for (int y = corner[1] * gui; y < Math.min(stacked.getHeight(), (corner[1] + corner[3]) * gui); y++) {
			for (int x = corner[0] * gui; x < Math.min(stacked.getWidth(), (corner[0] + corner[2]) * gui); x++) {
				newWhite += near(stacked.getRGB(x, y), 0xFCFCFC, 8) && !near(single.getRGB(x, y), 0xFCFCFC, 8) ? 1 : 0;
			}
		}

		check(newWhite == 0, "왼손에 겹친 조약돌 64개의 아이콘 위에 바닐라의 개수 글자가 그려졌습니다: 흰 픽셀 " + newWhite + "개");
		server.runCommand("item replace entity @a weapon.offhand with minecraft:air");
		context.waitTicks(5);
	}

	/**
	 * 갑옷 HUD 의 row 번 줄의 게이지: 아래 줄(y+14)은 x+2 부터 13칸이 모두 검고, 윗줄(y+13)의 첫 칸은 바닐라의 게이지 색(stack.getBarColor)이다.
	 * 두 줄 모두 칸의 가운데 픽셀을 HUD 크기와 GUI 배율로 옮겨 읽는다. shown 이 거짓이면 그 모양이 없어야 한다.
	 */
	private static void checkGauge(ClientGameTestContext context, BufferedImage image, int[] box, int row, ItemStack stack, boolean shown) {
		double[] scales = context.computeOnClient(minecraft -> new double[] {Modules.ARMOR.scale.asFloat(), minecraft.getWindow().getGuiScale()});
		int color = context.computeOnClient(minecraft -> stack.getBarColor()) & 0xFFFFFF;
		int top = row * 17 + 13;
		int black = 0;

		for (int x = 2; x < 15; x++) {
			black += near(hudPixel(image, box, scales, x, top + 1), 0x000000, 8) ? 1 : 0;
		}

		int first = hudPixel(image, box, scales, 2, top);
		boolean drawn = black == 13 && near(first, color, 8);
		check(drawn == shown, "갑옷 HUD 의 " + row + "번 줄(0 부터)에 " + (shown ? "게이지가 보이지 않습니다" : "닳지 않은 물건인데 게이지가 보입니다") + " (HUD 크기 " + scales[0]
			+ "): 아래 줄의 검은 칸 " + black + "/13, 윗줄 첫 칸 " + String.format("%06X", first) + ", 바닐라의 게이지 색 " + String.format("%06X", color));
	}

	/** 스크린샷에서 요소 상자 box 의 안쪽 좌표 (x, y) 칸의 가운데에 찍힌 색. scales 는 {요소의 HUD 크기, GUI 배율}. */
	private static int hudPixel(BufferedImage image, int[] box, double[] scales, int x, int y) {
		return image.getRGB((int) ((box[0] + (x + 0.5) * scales[0]) * scales[1]), (int) ((box[1] + (y + 0.5) * scales[0]) * scales[1])) & 0xFFFFFF;
	}

	/**
	 * 갑옷 HUD 의 기본 자리는 핫바와 키스트로크 사이다: 갑옷 넷과 주 손의 다섯 줄이면 서버의 10줄 점수판, 핫바, 키스트로크와 겹치지 않는다.
	 * 왼손까지 든 여섯 줄도 화면 안에 있고 핫바·키스트로크와 겹치지 않는다. 점수판과는 GUI 높이 270 부터 겹치지 않는다
	 * (높이 240 에서는 10줄 점수판의 맨 아랫줄을 12픽셀 덮는다. 그 크기에는 여섯 줄이 들어갈 빈 곳이 없어서 알고 둔다).
	 * GUI 폭 320 에는 빈 곳이 없어서 화면 안에만 있으면 된다.
	 * 옮긴 적이 없는 사람의 설정 파일에는 옛 기본값(0.995, 0.36)이 적혀 있다. 그것만 새 자리로 읽고 옮긴 자리는 그대로 둔다.
	 */
	static void testArmorDefaultPlace(ClientGameTestContext context, TestInput input, TestServerContext server) {
		String[] slots = {"armor.head with minecraft:diamond_helmet", "armor.chest with minecraft:diamond_chestplate", "armor.legs with minecraft:diamond_leggings", "armor.feet with minecraft:diamond_boots", "weapon.mainhand with minecraft:netherite_sword"};

		for (String slot : slots) {
			server.runCommand("item replace entity @a " + slot);
		}

		server.runCommand("scoreboard objectives add armorplace dummy {\"text\":\"Sidebar With A Long Title\"}");
		server.runCommand("scoreboard objectives setdisplay sidebar armorplace");

		for (int i = 1; i <= 10; i++) {
			server.runCommand("scoreboard players set PlayerName" + i + " armorplace " + i);
		}

		context.runOnClient(minecraft -> {
			for (HudElement element : List.of(Modules.ARMOR, Modules.KEYSTROKES, Modules.SCOREBOARD)) {
				element.setEnabled(true);
				element.resetPosition();
				element.scale.reset();
			}
		});
		context.waitTicks(10);

		// 다섯 줄을 본 다음, 왼손에 방패를 더한 여섯 줄로 한 번 더 본다.
		for (int rows : new int[] {5, 6}) {
			if (rows == 6) {
				server.runCommand("item replace entity @a weapon.offhand with minecraft:shield");
				context.waitTicks(5);
			}

			for (int[] size : new int[][] {{427, 240}, {480, 270}, {640, 360}, {960, 540}, {320, 240}}) {
				withGuiSize(context, input, size[0], size[1], () -> {
					context.waitTicks(2);
					int[] armor = elementBox(context, Modules.ARMOR);
					int[] scoreboard = elementBox(context, Modules.SCOREBOARD);
					int[] keystrokes = elementBox(context, Modules.KEYSTROKES);
					int[] hotbar = {size[0] / 2 - 91, size[1] - 39, 182, 39};
					String where = "GUI " + size[0] + "x" + size[1] + " 의 " + rows + "줄 갑옷 HUD " + Arrays.toString(armor);
					context.takeScreenshot("armor-default-" + size[0] + "x" + size[1] + (rows == 6 ? "-offhand" : ""));
					check(armor[3] == rows * 17 - 1 && context.computeOnClient(Modules.SCOREBOARD::isLive) && scoreboard[3] == 100, "갑옷 " + rows + "줄이나 점수판 열 줄이 보이지 않아 이 검사가 뜻이 없습니다: " + where + ", 점수판 " + Arrays.toString(scoreboard));
					check(armor[0] >= 0 && armor[1] >= 0 && armor[0] + armor[2] <= size[0] && armor[1] + armor[3] <= size[1], where + " 이(가) 화면 밖으로 나갔습니다");

					if (size[0] > 320) {
						// 여섯 줄은 GUI 높이 240 에서 점수판의 맨 아랫줄을 덮는다 (알고 둔다).
						if (rows == 5 || size[1] > 240) {
							check(!overlaps(armor, scoreboard), where + " 이(가) 점수판을 덮습니다: " + Arrays.toString(scoreboard));
						}

						check(!overlaps(armor, hotbar), where + " 이(가) 핫바를 덮습니다: " + Arrays.toString(hotbar));
						check(!overlaps(armor, keystrokes), where + " 이(가) 키스트로크와 겹칩니다: " + Arrays.toString(keystrokes));
					}
				});
			}
		}

		server.runCommand("scoreboard objectives remove armorplace");

		for (String slot : slots) {
			server.runCommand("item replace entity @a " + slot.split(" ")[0] + " with minecraft:air");
		}

		server.runCommand("item replace entity @a weapon.offhand with minecraft:air");

		// 저장된 자리 → 읽은 자리
		checkSavedPlace(context, Modules.ARMOR, 0.995, 0.36, 0.81, 0.995);
		checkSavedPlace(context, Modules.ARMOR, 0.995, 0.37, 0.995, 0.37);
		checkSavedPlace(context, Modules.ARMOR, 0.5, 0.36, 0.5, 0.36);
		checkSavedPlace(context, Modules.KEYSTROKES, 0.995, 0.36, 0.995, 0.36);
		context.waitTicks(5);
	}

	/** 설정 파일에 (x, y) 로 저장된 요소를 읽으면 어느 자리가 되는지 본다. 요소는 부르기 전으로 되돌린다. */
	static void checkSavedPlace(ClientGameTestContext context, HudElement element, double x, double y, double expectedX, double expectedY) {
		double[] read = context.computeOnClient(minecraft -> {
			JsonObject before = element.toJson();
			JsonObject saved = before.deepCopy();
			saved.addProperty("x", x);
			saved.addProperty("y", y);
			element.fromJson(com.google.gson.JsonParser.parseString(saved.toString()).getAsJsonObject());
			JsonObject after = element.toJson();
			element.fromJson(before);
			return new double[] {after.get("x").getAsDouble(), after.get("y").getAsDouble()};
		});
		check(exactly(read[0], expectedX) && exactly(read[1], expectedY), "저장된 자리 " + x + ", " + y + " 의 " + element.id() + " 을(를) 읽은 자리가 다릅니다: " + Arrays.toString(read) + " (기대 " + expectedX + ", " + expectedY + ")");
	}

	/** 인벤토리 HUD 의 상자가 기본으로 켜져 있는 다른 요소의 상자와 겹친 곳들. "요소 id 너비x높이" (GUI 좌표). */
	static List<String> inventoryOverlaps(ClientGameTestContext context) {
		int[] inventory = elementBox(context, Modules.INVENTORY);
		List<String> overlaps = new ArrayList<>();

		for (HudElement element : Modules.HUD) {
			if (!defaultHudEnabled(element)) {
				continue;
			}

			int[] box = elementBox(context, element);
			int width = Math.min(inventory[0] + inventory[2], box[0] + box[2]) - Math.max(inventory[0], box[0]);
			int height = Math.min(inventory[1] + inventory[3], box[1] + box[3]) - Math.max(inventory[1], box[1]);

			if (width > 0 && height > 0) {
				overlaps.add(element.id() + " " + width + "x" + height);
			}
		}

		return overlaps;
	}

	/** 인벤토리 HUD(크기 100%)의 index 번째 칸에 아이템이 그려지는 자리를 스크린샷 픽셀로 돌려준다 (왼쪽, 위, 한 변의 길이). */
	static int[] inventorySlotArea(ClientGameTestContext context, int index) {
		int[] position = position(context, Modules.INVENTORY);
		int scale = context.computeOnClient(minecraft -> (int) minecraft.getWindow().getGuiScale());
		return new int[] {(position[0] + InventoryHud.slotX(index)) * scale, (position[1] + InventoryHud.slotY(index)) * scale, 16 * scale};
	}

	/**
	 * 칭호보다 앞: 주민에게 보이는 이름표를 주고, 카메라와 주민 머리 위 사이에 불투명한 자홍색 글자 표시 엔티티를 세워 체력바 자리를 덮는다.
	 * 월드 안에 그린 것은 그 뒤에 가려지지만, 체력바는 HUD 단계에서 그리므로 그대로 보여야 한다.
	 * 표시 항목을 끄면 전체 폭이 줄어드는 것도 여기서 본다. 이름이 체력 줄보다 넓어야 이름을 껐을 때 폭이 주는데, 여기서 붙이는 이름표가 그만큼 길다.
	 */
	static void checkHealthBarOverTitle(ClientGameTestContext context, TestServerContext server, int villagerId) {
		villagerCommand(server, "data merge entity %s {CustomName:'\"체력바 검사용으로 붙인 긴 칭호\"',CustomNameVisible:1b}");
		// 글자 표시는 놓은 자리에서 위쪽으로 그려진다 (3배 크기의 한 줄은 폭 1.9칸, 높이 0.75칸).
		// 카메라에서 1.5칸 앞, 체력바를 보는 시선 위에 그 가운데가 오게 둔다. 글자도 배경과 같은 색이라 전체가 한 가지 색이다.
		// 정렬(alignment)은 기본값이지만 적어 둔다. 빼면 바닐라가 소환할 때 "Not a string" 오류를 로그에 남긴다.
		server.runCommand("execute as @a at @s run summon minecraft:text_display ~ ~1.54 ~1.5 {billboard:\"center\",alignment:\"center\",background:-65281,brightness:{sky:15,block:15},"
			+ "text:'{\"text\":\"MMMM\",\"color\":\"#FF00FF\"}',transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],translation:[0f,0f,0f],scale:[3f,3f,3f]}}");
		context.waitTicks(10);
		BufferedImage covered = readImage(context.takeScreenshot("health-bar-over-title"));
		HealthBarRenderer.Drawn titled = healthBar(context, villagerId);
		check(titled != null, "이름표를 붙인 주민의 체력바가 그려지지 않았습니다");
		int[] fill = colorAt(context, covered, fillCenterX(titled), barCenterY(titled));
		int[] above = colorAt(context, covered, centerX(titled), titled.top() - 4);

		// 체력바를 끄면 같은 자리에 글자 표시가 보인다 (글자 표시가 체력바 자리를 실제로 덮고 있었다는 확인).
		context.runOnClient(minecraft -> Modules.HEALTH_BAR.setEnabled(false));
		context.waitTicks(3);
		int[] uncovered = colorAt(context, readImage(context.takeScreenshot("health-bar-title-only")), fillCenterX(titled), barCenterY(titled));
		context.runOnClient(minecraft -> Modules.HEALTH_BAR.setEnabled(true));
		context.waitTicks(5);

		// 이름, 체력 수치, 방어도를 차례로 끄면 그때마다 전체 폭이 줄어든다.
		float all = healthBarWidth(context, villagerId);
		context.runOnClient(minecraft -> Modules.HEALTH_BAR.showName.set(false));
		context.waitTicks(3);
		float withoutName = healthBarWidth(context, villagerId);
		context.runOnClient(minecraft -> Modules.HEALTH_BAR.showNumber.set(false));
		context.waitTicks(3);
		float withoutNumber = healthBarWidth(context, villagerId);
		context.runOnClient(minecraft -> Modules.HEALTH_BAR.showArmor.set(false));
		context.waitTicks(3);
		float withoutArmor = healthBarWidth(context, villagerId);

		context.runOnClient(minecraft -> {
			Modules.HEALTH_BAR.showName.reset();
			Modules.HEALTH_BAR.showNumber.reset();
			Modules.HEALTH_BAR.showArmor.reset();
		});
		server.runCommand("kill @e[type=minecraft:text_display]");
		villagerCommand(server, "data remove entity %s CustomName");
		villagerCommand(server, "data merge entity %s {CustomNameVisible:0b}");
		context.waitTicks(10);

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 칭호 앞의 체력바 — {} 채운 쪽 {} 사각형 위 {} / 체력바를 끄면 채운 쪽 자리 {} / 전체 폭: 모두 켬 {}, 이름 끔 {}, 수치도 끔 {}, 방어도도 끔 {}",
			titled, Arrays.toString(fill), Arrays.toString(above), Arrays.toString(uncovered), all, withoutName, withoutNumber, withoutArmor);
		check(isMagenta(above), "글자 표시 엔티티가 체력바 자리를 덮고 있지 않아 비교할 수 없습니다 (사각형 바로 위): " + Arrays.toString(above));
		check(isMagenta(uncovered), "글자 표시 엔티티가 체력바 자리를 덮고 있지 않아 비교할 수 없습니다 (체력바를 껐을 때): " + Arrays.toString(uncovered));
		check(isRed(fill), "체력바가 글자 표시 엔티티에 가려졌습니다: " + Arrays.toString(fill));
		check(withoutName < all - 1, "이름을 꺼도 체력바의 전체 폭이 줄지 않습니다: " + all + " → " + withoutName);
		check(withoutNumber < withoutName - 1, "체력 수치를 꺼도 체력바의 전체 폭이 줄지 않습니다: " + withoutName + " → " + withoutNumber);
		check(withoutArmor < withoutNumber - 1, "방어도를 꺼도 체력바의 전체 폭이 줄지 않습니다: " + withoutNumber + " → " + withoutArmor);
	}

	/**
	 * 체력바를 띄우지 않는 조건: 벽 뒤, 투명화, 카메라 뒤, 화면 밖, 카메라 바로 앞, 표시 거리 밖. 조건이 풀리면 다시 뜬다.
	 * 대상이 카메라와 같은 자리에 있을 때도 죽거나 엉뚱한 곳에 그리지 않아야 한다.
	 */
	static void checkHealthBarVisibility(ClientGameTestContext context, TestServerContext server, int villagerId) {
		// 벽: 플레이어와 주민 사이(1.5~2.5칸 앞)에 눈 높이와 머리 위를 모두 가리는 돌 벽. 둘 다 블록 한가운데에 서 있어서 벽에 끼지 않는다.
		String wall = "execute as @a at @s run fill ~-1 ~1 ~2 ~1 ~3 ~2 minecraft:";
		server.runCommand(wall + "stone");
		context.waitTicks(10);
		boolean behindWall = healthBar(context, villagerId) != null;
		server.runCommand(wall + "air");
		context.waitTicks(10);
		check(!behindWall, "벽 뒤에 있는 주민에게 체력바가 떴습니다");
		check(healthBar(context, villagerId) != null, "벽을 치웠는데 체력바가 다시 뜨지 않습니다");

		villagerCommand(server, "effect give %s minecraft:invisibility 30 0 true");
		context.waitTicks(10);
		boolean invisible = healthBar(context, villagerId) != null;
		villagerCommand(server, "effect clear %s minecraft:invisibility");
		context.waitTicks(10);
		check(!invisible, "투명해진 주민에게 체력바가 떴습니다");
		check(healthBar(context, villagerId) != null, "투명화가 풀렸는데 체력바가 다시 뜨지 않습니다");

		// 등 뒤에 있는 대상은 그리지 않는다 (그대로 계산하면 화면 반대편에 뒤집혀 나온다).
		turnPlayer(context, server, 180.0, 5.0);
		boolean behindCamera = healthBar(context, villagerId) != null;
		turnPlayer(context, server, 0.0, 5.0);
		check(!behindCamera, "등 뒤에 있는 주민의 체력바가 그려졌습니다");
		check(healthBar(context, villagerId) != null, "다시 앞을 봤는데 체력바가 뜨지 않습니다");

		// 주민을 플레이어와 같은 자리에 둔다. 기준점은 카메라 바로 위 0.8칸이다.
		// 수평으로 보면 기준점이 시선과 직각이라 카메라 앞쪽으로의 거리(w)가 0 이다: 0 으로 나누지 않고 그리지 않아야 한다.
		// 고개를 5도만 들면 그 거리가 0.07칸이다: 체력바가 글자의 점 하나가 수십 픽셀인 크기로 화면 위쪽 멀리 밖에 놓인다. 보이지 않으므로 그리지 않아야 한다.
		// (화면 밖 멀리에 있는 글자를 화면 안으로 옮겨 그리는 서버 리소스팩이 있어서, 그리면 화면에 가로줄이 한 프레임씩 깜빡인다.)
		// 똑바로 올려다보면 기준점이 바로 앞 0.8칸이다: 화면 한가운데에 그려져야 한다.
		// 높이 조정으로 0.5칸 내리면 바로 앞 0.3칸이 된다: 그리면 체력바가 화면을 거의 다 덮으므로 그리지 않아야 한다 (겹쳐 지나가는 상대에게서 그렇게 번쩍였다).
		double middle = context.computeOnClient(minecraft -> minecraft.getWindow().getGuiScaledWidth()) / 2.0;
		villagerCommand(server, "tp %s ~ ~ ~");
		context.waitTicks(10);
		turnPlayer(context, server, 0.0, 0.0);
		HealthBarRenderer.Drawn horizontal = healthBar(context, villagerId);
		turnPlayer(context, server, 0.0, -5.0);
		double[] abovePoint = expectedHealthBarPoint(context, villagerId, 1.0, 0.0);
		HealthBarRenderer.Drawn above = healthBar(context, villagerId);
		turnPlayer(context, server, 0.0, -90.0);
		HealthBarRenderer.Drawn overhead = healthBar(context, villagerId);
		context.runOnClient(minecraft -> Modules.HEALTH_BAR.offset.set(-0.5));
		context.waitTicks(3);
		double[] closePoint = expectedHealthBarPoint(context, villagerId, 1.0, -0.5);
		HealthBarRenderer.Drawn close = healthBar(context, villagerId);
		context.runOnClient(minecraft -> Modules.HEALTH_BAR.offset.reset());
		turnPlayer(context, server, 0.0, 5.0);
		villagerCommand(server, "tp %s ~ ~ ~3");
		context.waitTicks(10);

		// 주민을 다시 3칸 앞에 세우고 고개를 25도 숙인다: 이름 줄은 화면 위로 나가고 체력 줄은 화면 위 끝에 걸친다.
		// 체력바는 그려야 하지만, 보이지 않는 이름 글자는 내지 않아야 한다.
		HealthBarRenderer.Drawn whole = healthBar(context, villagerId);
		turnPlayer(context, server, 0.0, 25.0);
		HealthBarRenderer.Drawn cut = healthBar(context, villagerId);
		turnPlayer(context, server, 0.0, 5.0);
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 주민을 플레이어와 같은 자리에 뒀을 때의 체력바 — 수평으로 볼 때 {} / 고개를 5도 들 때 {} (따로 계산한 기준점 {}) / 올려다볼 때 {} / 0.5칸 내려서 올려다볼 때 {} (따로 계산한 기준점 {}) — 3칸 앞의 주민: 다 보일 때 {} / 이름 줄이 화면 위로 나갔을 때 {}",
			horizontal, above, Arrays.toString(abovePoint), overhead, close, Arrays.toString(closePoint), whole, cut);
		check(horizontal == null, "기준점이 카메라 바로 위(앞쪽 거리 0)에 있는데 체력바가 그려졌습니다: " + horizontal);
		check(abovePoint[2] > 0.05 && abovePoint[1] < 0, "고개를 5도 들었을 때 기준점이 카메라 앞, 화면 위쪽 밖에 있지 않아 비교할 수 없습니다: " + Arrays.toString(abovePoint));
		check(above == null, "화면 위쪽 멀리 밖에 있는 체력바가 그려졌습니다: " + above);
		check(overhead != null && Math.abs(centerX(overhead) - middle) <= 2, "바로 위에 있는 기준점을 올려다봤는데 체력바가 화면 가운데에 그려지지 않았습니다: " + overhead);
		check(closePoint[2] > 0.05 && closePoint[2] < 0.5, "높이를 0.5칸 내려 올려다봤을 때 기준점이 카메라 바로 앞에 있지 않아 비교할 수 없습니다: " + Arrays.toString(closePoint));
		check(close == null, "카메라 바로 앞에 있어 화면을 덮는 체력바가 그려졌습니다: " + close);
		check(whole != null, "주민을 다시 앞에 세웠는데 체력바가 뜨지 않습니다");
		check(cut != null, "체력 줄이 화면 위 끝에 걸쳐 있는데 체력바가 그려지지 않았습니다");
		// 이름 줄은 위에서부터 배경의 여백 1 과 글자 9, 전체 높이는 여백까지 21 이다 (배율 적용 전 픽셀).
		check(cut.top() + (cut.bottom() - cut.top()) * 10 / 21 < 0 && cut.bottom() > 0, "이름 줄만 화면 위로 나간 자리가 아니어서 비교할 수 없습니다: " + cut);
		check(whole.texts() == 3, "다 보이는 체력바의 글자(이름, 체력 수치, 방어도)를 모두 그리지 않았습니다: " + whole);
		check(cut.texts() == 2, "화면 밖에 있는 이름 글자를 그렸습니다: " + cut);

		// 표시 거리 8칸: 3칸 앞에서는 뜨고 12칸 앞에서는 뜨지 않는다.
		context.runOnClient(minecraft -> Modules.HEALTH_BAR.distance.set(8.0));
		context.waitTicks(5);
		boolean inRange = healthBar(context, villagerId) != null;
		villagerCommand(server, "tp %s ~ ~ ~12");
		context.waitTicks(10);
		boolean outOfRange = healthBar(context, villagerId) != null;
		villagerCommand(server, "tp %s ~ ~ ~3");
		context.runOnClient(minecraft -> Modules.HEALTH_BAR.distance.reset());
		context.waitTicks(10);
		check(inRange, "표시 거리 8칸 안(3칸)에 있는 주민에게 체력바가 뜨지 않습니다");
		check(!outOfRange, "표시 거리 8칸 밖(12칸)에 있는 주민에게 체력바가 떴습니다");
		check(healthBar(context, villagerId) != null, "주민을 다시 3칸 앞에 세웠는데 체력바가 뜨지 않습니다");
	}

	/**
	 * 크기와 높이 조정 설정. 같은 대상을 같은 카메라로 보면서 설정만 바꾼다.
	 * 배경을 끄면 전체 사각형의 위쪽이 곧 기준점이라, 높이 조정으로 올라간 양을 따로 계산한 기준점과 바로 비교할 수 있다.
	 */
	static void checkHealthBarSizeSettings(ClientGameTestContext context, int villagerId) {
		context.runOnClient(minecraft -> Modules.HEALTH_BAR.background.set(false));
		context.waitTicks(3);
		HealthBarRenderer.Drawn normal = healthBar(context, villagerId);
		double[] expected = expectedHealthBarPoint(context, villagerId, 1.0, 0.0);

		context.runOnClient(minecraft -> Modules.HEALTH_BAR.scale.set(2.0));
		context.waitTicks(3);
		HealthBarRenderer.Drawn doubled = healthBar(context, villagerId);

		// 높이 조정 1칸: 기준점이 1칸 올라간다. 카메라에서 조금 멀어지므로 화면에서 움직이는 양은 따로 투영해서 구한다.
		context.runOnClient(minecraft -> {
			Modules.HEALTH_BAR.scale.reset();
			Modules.HEALTH_BAR.offset.set(1.0);
		});
		context.waitTicks(3);
		HealthBarRenderer.Drawn raised = healthBar(context, villagerId);
		double[] raisedExpected = expectedHealthBarPoint(context, villagerId, 1.0, 1.0);

		context.runOnClient(minecraft -> {
			Modules.HEALTH_BAR.offset.reset();
			Modules.HEALTH_BAR.background.reset();
		});
		context.waitTicks(3);

		check(normal != null && doubled != null && raised != null, "설정을 바꾼 뒤 체력바가 그려지지 않았습니다: 기본 " + normal + ", 크기 2배 " + doubled + ", 높이 조정 1칸 " + raised);
		float width = normal.barRight() - normal.barLeft();
		float height = normal.barBottom() - normal.barTop();
		float doubledWidth = doubled.barRight() - doubled.barLeft();
		float doubledHeight = doubled.barBottom() - doubled.barTop();
		double moved = normal.top() - raised.top();
		double expectedMove = expected[1] - raisedExpected[1];
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 체력바 설정 — 바 크기 {}x{} → 크기 2배 {}x{} / 높이 조정 1칸: 위로 {} (따로 계산한 값 {})",
			width, height, doubledWidth, doubledHeight, moved, expectedMove);
		check(Math.abs(doubledWidth - width * 2) <= 1 && Math.abs(doubledHeight - height * 2) <= 1,
			"크기를 2배로 했는데 바의 너비와 높이가 2배가 아닙니다: " + width + "x" + height + " → " + doubledWidth + "x" + doubledHeight);
		check(moved > 0 && Math.abs(moved - expectedMove) <= 1, "높이 조정 1칸으로 올라간 양이 따로 계산한 값과 다릅니다: " + moved + " / 기대 " + expectedMove);
	}

	/** 플레이어 자리에서 명령어를 실행한다. %s 자리에는 플레이어에게 가장 가까운 주민(검사 처음에 세워 둔 것)을 가리키는 선택자가 들어간다. */
	static void villagerCommand(TestServerContext server, String command) {
		server.runCommand("execute as @a at @s run " + command.replace("%s", "@e[type=minecraft:villager,limit=1,sort=nearest]"));
	}

	/** 플레이어를 제자리에서 돌려 세운다 (yaw 0 이 남쪽, pitch 는 아래쪽이 +). 화면에 반영될 때까지 기다린다. */
	static void turnPlayer(ClientGameTestContext context, TestServerContext server, double yaw, double pitch) {
		server.runCommand(String.format(Locale.ROOT, "execute as @a at @s run tp @s ~ ~ ~ %.2f %.2f", yaw, pitch));
		context.waitTicks(5);
	}

	/** 플레이어에게 가장 가까운, 이 종류의 엔티티. */
	static Entity nearestEntity(Minecraft minecraft, Class<? extends Entity> type) {
		Entity nearest = null;

		for (Entity entity : minecraft.level.entitiesForRendering()) {
			if (type.isInstance(entity) && (nearest == null || entity.distanceToSqr(minecraft.player) < nearest.distanceToSqr(minecraft.player))) {
				nearest = entity;
			}
		}

		check(nearest != null, "검사에 쓸 엔티티가 보이지 않습니다: " + type.getSimpleName());
		return nearest;
	}

	static float entityHealth(Minecraft minecraft, int entityId) {
		return ((LivingEntity) minecraft.level.getEntity(entityId)).getHealth();
	}

	/** 마지막으로 그린 프레임의 체력바 전부. */
	static List<HealthBarRenderer.Drawn> healthBars(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> HealthBarRenderer.lastDrawn());
	}

	/** 마지막으로 그린 프레임에서 이 엔티티의 체력바. 그려지지 않았으면 null. */
	static HealthBarRenderer.Drawn healthBar(ClientGameTestContext context, int entityId) {
		return healthBars(context).stream().filter(drawn -> drawn.entityId() == entityId).findFirst().orElse(null);
	}

	/** 마지막으로 그린 프레임에서 이 엔티티의 체력바 전체 폭 (GUI 좌표). */
	static float healthBarWidth(ClientGameTestContext context, int entityId) {
		HealthBarRenderer.Drawn bar = healthBar(context, entityId);
		check(bar != null, "체력바가 그려지지 않아 폭을 잴 수 없습니다");
		return bar.right() - bar.left();
	}

	static double barCenterY(HealthBarRenderer.Drawn bar) {
		return (bar.barTop() + bar.barBottom()) / 2.0;
	}
}
