package io.github.lhj080902.cafeteria.test;

import com.google.gson.JsonObject;
import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.MasterSwitch;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.config.ConfigManager;
import io.github.lhj080902.cafeteria.gui.HudEditScreen;
import io.github.lhj080902.cafeteria.hud.HudElement;
import io.github.lhj080902.cafeteria.hud.InventoryHud;
import io.github.lhj080902.cafeteria.hud.VanillaHudElement;
import io.github.lhj080902.cafeteria.module.TabPingModule;
import io.github.lhj080902.cafeteria.module.setting.BooleanSetting;
import io.github.lhj080902.cafeteria.render.HealthBarRenderer;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import static io.github.lhj080902.cafeteria.test.Checks.*;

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

	/**
	 * 포화도 바로 반영: 서버와 같은 규칙으로 소모도를 세고, 4 를 넘으면 포화도를 1 줄인다.
	 * 달리며 1m 0.1, 걷기 0, 물속 1m 0.01. 자연 회복은 체력 1 당 6, 맞으면 0.1, 재생 효과·한 번에 크게 오른 체력은 0.
	 */
	static void testSaturationEstimate() {
		check(Modules.SATURATION.isEnabled(), "포화도 바로 반영은 기본으로 켜져 있어야 합니다");
		float sprint = io.github.lhj080902.cafeteria.module.SaturationModule.movementExhaustion(false, false, false, false, true, true, 3.0, 0.0, 4.0);
		float walk = io.github.lhj080902.cafeteria.module.SaturationModule.movementExhaustion(false, false, false, false, true, false, 3.0, 0.0, 4.0);
		float swim = io.github.lhj080902.cafeteria.module.SaturationModule.movementExhaustion(true, true, true, false, false, false, 0.0, 3.0, 4.0);
		check(Math.abs(sprint - 0.5F) < 1.0E-4F && walk == 0.0F && Math.abs(swim - 0.05F) < 1.0E-4F, "이동 소모도가 다릅니다: " + sprint + ", " + walk + ", " + swim);
		check(io.github.lhj080902.cafeteria.module.SaturationModule.healthExhaustion(1.0F, 20, false) == 6.0F
			&& io.github.lhj080902.cafeteria.module.SaturationModule.healthExhaustion(-2.0F, 20, false) == 0.1F
			&& io.github.lhj080902.cafeteria.module.SaturationModule.healthExhaustion(1.0F, 20, true) == 0.0F
			&& io.github.lhj080902.cafeteria.module.SaturationModule.healthExhaustion(4.0F, 20, false) == 0.0F
			&& io.github.lhj080902.cafeteria.module.SaturationModule.healthExhaustion(1.0F, 17, false) == 0.0F, "체력 변화 소모도가 다릅니다");
		net.minecraft.world.food.FoodData food = new net.minecraft.world.food.FoodData();
		food.setSaturation(2.0F);
		float left = 8.5F;

		for (int i = 0; i < 4; i++) {
			left = io.github.lhj080902.cafeteria.module.SaturationModule.drain(food, left);
		}

		check(food.getSaturationLevel() == 0.0F && Math.abs(left - 0.5F) < 1.0E-4F && food.getFoodLevel() == 20, "포화도 줄이기가 다릅니다: " + food.getSaturationLevel() + ", " + left);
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

	/** HUD 요소가 기본으로 켜져 있는지. 좌표·콤보·리치·인벤토리만 꺼져 있고 나머지는 켜져 있다. */
	static boolean defaultHudEnabled(HudElement element) {
		return element != Modules.COORDINATES && element != Modules.COMBO && element != Modules.REACH && element != Modules.INVENTORY && element != Modules.CLOCK;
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
				element.resetPosition();
			}

			Modules.CHAT_SEARCH.setEnabled(true);
			Modules.CHAT_SEARCH.resetPosition();
			ConfigManager.save();
		});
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
			context.runOnClient(minecraft -> MasterSwitch.set(minecraft, false));
			context.waitTicks(3);
			double[] masterOff = markerBounds(context, name + "-hide-master-off");
			context.runOnClient(minecraft -> {
				MasterSwitch.set(minecraft, true);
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

	static int[] position(ClientGameTestContext context, HudElement element) {
		return context.computeOnClient(minecraft -> new int[] {
			element.x(minecraft, minecraft.getWindow().getGuiScaledWidth()), element.y(minecraft, minecraft.getWindow().getGuiScaledHeight())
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
	 * 체력바를 띄우지 않는 조건: 벽 뒤, 투명화, 카메라 뒤, 표시 거리 밖. 조건이 풀리면 다시 뜬다.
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
		// 똑바로 올려다보면 기준점이 바로 앞 0.8칸이다: 화면 한가운데에 그려져야 한다.
		double middle = context.computeOnClient(minecraft -> minecraft.getWindow().getGuiScaledWidth()) / 2.0;
		villagerCommand(server, "tp %s ~ ~ ~");
		context.waitTicks(10);
		turnPlayer(context, server, 0.0, 0.0);
		HealthBarRenderer.Drawn horizontal = healthBar(context, villagerId);
		turnPlayer(context, server, 0.0, -90.0);
		HealthBarRenderer.Drawn overhead = healthBar(context, villagerId);
		turnPlayer(context, server, 0.0, 5.0);
		villagerCommand(server, "tp %s ~ ~ ~3");
		context.waitTicks(10);
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 주민을 플레이어와 같은 자리에 뒀을 때의 체력바 — 수평으로 볼 때 {} / 올려다볼 때 {}", horizontal, overhead);
		check(horizontal == null, "기준점이 카메라 바로 위(앞쪽 거리 0)에 있는데 체력바가 그려졌습니다: " + horizontal);
		check(overhead != null && Math.abs(centerX(overhead) - middle) <= 2, "바로 위에 있는 기준점을 올려다봤는데 체력바가 화면 가운데에 그려지지 않았습니다: " + overhead);
		check(healthBar(context, villagerId) != null, "주민을 다시 앞에 세웠는데 체력바가 뜨지 않습니다");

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
