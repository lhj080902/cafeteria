package io.github.lhj080902.cafeteria.test;

import com.mojang.authlib.GameProfile;
import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.compat.Canvas;
import io.github.lhj080902.cafeteria.config.ConfigManager;
import io.github.lhj080902.cafeteria.gui.HudEditScreen;
import io.github.lhj080902.cafeteria.hud.HudElement;
import io.github.lhj080902.cafeteria.hud.InventoryHud;
import io.github.lhj080902.cafeteria.hud.TextHudElement;
import io.github.lhj080902.cafeteria.module.HealthBarModule;
import com.mojang.blaze3d.platform.InputConstants;
import io.github.lhj080902.cafeteria.render.HealthBarRenderer;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static io.github.lhj080902.cafeteria.test.Checks.*;
import static io.github.lhj080902.cafeteria.test.HudTests.*;
import static io.github.lhj080902.cafeteria.test.Inputs.*;
import static io.github.lhj080902.cafeteria.test.PairHelpers.*;
import static io.github.lhj080902.cafeteria.test.ScreenTests.*;
import static io.github.lhj080902.cafeteria.test.TreeHelpers.*;
import static io.github.lhj080902.cafeteria.test.WorldTests.*;

/**
 * 26.3 과 26.4 가 함께 쓰는 게임 테스트: HUD 요소, 배치 화면, 바닐라 HUD, 체력바.
 * 네 판이 같은 것은 shared 의 HudTests 에, 1.x 는 shared-1x 의 같은 이름 클래스에 있다.
 * 판마다 있는 CafeteriaClientGameTest.runTest 가 그 판의 차례대로 부른다.
 */
final class PairHudTests {
	private PairHudTests() {
	}

	/** HUD 위치 편집: 빈 곳을 끌어 박스로 여러 개 선택하고 함께 옮긴다. */
	static void testHudBoxSelection(ClientGameTestContext context, TestInput input) {
		context.setScreen(() -> new HudEditScreen(null));
		context.runOnClient(minecraft -> {
			for (HudElement element : Modules.HUD) {
				element.setEnabled(element == Modules.FPS || element == Modules.CPS || element == Modules.PING);
			}

			// 채팅 검색칸도 켜져 있으면 배치 화면에 나와서 Ctrl+A 에 들어간다. 이 검사 동안 끈다.
			Modules.CHAT_SEARCH.setEnabled(false);

			Modules.FPS.setPosition(minecraft, 100, 100, minecraft.gui.screen().width, minecraft.gui.screen().height);
			Modules.CPS.setPosition(minecraft, 100, 120, minecraft.gui.screen().width, minecraft.gui.screen().height);
			Modules.PING.setPosition(minecraft, 300, 150, minecraft.gui.screen().width, minecraft.gui.screen().height);
		});

		// 1) 빈 곳에서 끌면 박스가 그려지고, 박스에 닿은 요소(FPS, CPS)만 선택된다.
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(90, 90, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseDragged(mouse(160, 135, InputConstants.MOUSE_BUTTON_LEFT), 0, 0);
		});
		context.takeScreenshot("hud-edit-box-select");
		context.runOnClient(minecraft -> minecraft.gui.screen().mouseReleased(mouse(160, 135, InputConstants.MOUSE_BUTTON_LEFT)));
		check(selection(context).equals(Set.of(Modules.FPS, Modules.CPS)), "박스 선택 결과가 다릅니다: " + names(selection(context)));

		// 2) 선택한 것 중 하나를 끌면 함께 움직이고, 선택하지 않은 요소는 그대로 있다.
		//    끈 만큼(30, 20) 옮겨 갔는지를 끌기 바로 전의 자리로 센다 (FPS 가 그대로면 FPS 130,120 · CPS 130,140). 26.3 은 1) 의 스크린샷을 찍는 동안
		//    틱이 지나서, 그사이 FPS 의 자릿수가 바뀌었으면 FPS 가 (100, 100) 에서 조금 움직였을 수 있다 (testHudEditor 2).
		int[] fpsStart = position(context, Modules.FPS);
		int[] cpsStart = position(context, Modules.CPS);
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(103, 103, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseDragged(mouse(133, 123, InputConstants.MOUSE_BUTTON_LEFT), 0, 0);
			minecraft.gui.screen().mouseReleased(mouse(133, 123, InputConstants.MOUSE_BUTTON_LEFT));
		});
		int[] fps = position(context, Modules.FPS);
		int[] cps = position(context, Modules.CPS);
		int[] ping = position(context, Modules.PING);
		check(fps[0] == fpsStart[0] + 30 && fps[1] == fpsStart[1] + 20 && cps[0] == cpsStart[0] + 30 && cps[1] == cpsStart[1] + 20,
			"선택한 요소들이 함께 움직이지 않았습니다: FPS " + fps[0] + "," + fps[1] + " CPS " + cps[0] + "," + cps[1]
				+ " (끌기 전 FPS " + fpsStart[0] + "," + fpsStart[1] + " CPS " + cpsStart[0] + "," + cpsStart[1] + ")");
		check(ping[0] == 300 && ping[1] == 150, "선택하지 않은 요소가 움직였습니다: " + ping[0] + ", " + ping[1]);
		check(selection(context).size() == 2, "함께 끈 뒤에 선택이 풀렸습니다");
		context.takeScreenshot("hud-edit-group-moved");

		// 3) 방향키도 선택한 요소 전부를 옮긴다.
		//    FPS 상자의 폭은 글자의 자릿수를 따라 바뀌고 그려지는 x 도 따라 움직이므로 (testHudEditor 2), checkArrowMove 처럼 누르기 직전과 직후의 자리를
		//    틱을 보내지 않고 잰다 (pressKey 는 떼고 나서 한 틱을 보내므로 holdKey·releaseKey 로 누른다). FPS 가 그대로면 둘 다 130 → 131 이다.
		//    26.3 은 위의 takeScreenshot 도 찍는 동안 틱을 보내서, 2) 에서 잰 자리를 기준으로 삼을 수 없다.
		int fpsBefore = position(context, Modules.FPS)[0];
		int cpsBefore = position(context, Modules.CPS)[0];
		input.holdKey(InputConstants.KEY_RIGHT);
		input.releaseKey(InputConstants.KEY_RIGHT);
		int fpsAfter = position(context, Modules.FPS)[0];
		int cpsAfter = position(context, Modules.CPS)[0];
		check(fpsAfter == fpsBefore + 1 && cpsAfter == cpsBefore + 1,
			"방향키가 선택한 요소 전부를 옮기지 않았습니다: FPS " + fpsBefore + " → " + fpsAfter + ", CPS " + cpsBefore + " → " + cpsAfter);

		// 4) 화면 밖으로 끌어도 묶음의 간격이 유지된 채 화면 안에 머문다.
		//    묶음은 끌기 바로 전의 자리에서 간격을 지킨 채 왼쪽 위 끝(0, 0)까지 간다 (FPS 가 그대로면 FPS 0,0 · CPS 0,20). 26.3 은 1)·2) 의 스크린샷을
		//    찍는 동안 틱이 지나서, 그사이 FPS 의 자릿수가 바뀌었으면 FPS 의 x 가 CPS 와 조금 어긋났을 수 있다 (testHudEditor 2).
		int[] fpsFrom = position(context, Modules.FPS);
		int[] cpsFrom = position(context, Modules.CPS);
		int left = Math.min(fpsFrom[0], cpsFrom[0]);
		int top = Math.min(fpsFrom[1], cpsFrom[1]);
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(134, 123, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseDragged(mouse(-900, -900, InputConstants.MOUSE_BUTTON_LEFT), 0, 0);
			minecraft.gui.screen().mouseReleased(mouse(-900, -900, InputConstants.MOUSE_BUTTON_LEFT));
		});
		fps = position(context, Modules.FPS);
		cps = position(context, Modules.CPS);
		check(fps[0] == fpsFrom[0] - left && fps[1] == fpsFrom[1] - top && cps[0] == cpsFrom[0] - left && cps[1] == cpsFrom[1] - top,
			"묶음을 화면 밖으로 끌었을 때 간격이 깨졌습니다: FPS " + fps[0] + "," + fps[1] + " CPS " + cps[0] + "," + cps[1]
				+ " (끌기 전 FPS " + fpsFrom[0] + "," + fpsFrom[1] + " CPS " + cpsFrom[0] + "," + cpsFrom[1] + ")");

		// 5) Ctrl+클릭: 선택에 추가하고, 다시 누르면 뺀다.
		input.holdControl();
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(303, 153, InputConstants.MOUSE_BUTTON_LEFT, heldModifiers(minecraft)), false);
			minecraft.gui.screen().mouseReleased(mouse(303, 153, InputConstants.MOUSE_BUTTON_LEFT, heldModifiers(minecraft)));
		});
		check(selection(context).equals(Set.of(Modules.FPS, Modules.CPS, Modules.PING)), "Ctrl+클릭으로 선택에 추가되지 않았습니다: " + names(selection(context)));
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(3, 23, InputConstants.MOUSE_BUTTON_LEFT, heldModifiers(minecraft)), false);
			minecraft.gui.screen().mouseReleased(mouse(3, 23, InputConstants.MOUSE_BUTTON_LEFT, heldModifiers(minecraft)));
		});
		input.releaseControl();
		check(selection(context).equals(Set.of(Modules.FPS, Modules.PING)), "Ctrl+클릭으로 선택에서 빠지지 않았습니다: " + names(selection(context)));

		// 6) 여러 개 선택한 상태에서 그중 하나를 끌지 않고 누르면 그것만 선택된다.
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(303, 153, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseReleased(mouse(303, 153, InputConstants.MOUSE_BUTTON_LEFT));
		});
		check(selection(context).equals(Set.of(Modules.PING)), "하나만 눌렀는데 선택이 줄지 않았습니다: " + names(selection(context)));

		// 7) 빈 곳을 누르면 선택이 풀리고, Ctrl+A 는 전부 선택한다.
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(200, 200, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseReleased(mouse(200, 200, InputConstants.MOUSE_BUTTON_LEFT));
		});
		check(selection(context).isEmpty(), "빈 곳을 눌렀는데 선택이 남아 있습니다: " + names(selection(context)));
		input.holdControl();
		pressKeyWithModifiers(context, InputConstants.KEY_A);
		input.releaseControl();
		check(selection(context).size() == 3, "Ctrl+A 로 전부 선택되지 않았습니다: " + names(selection(context)));
		context.takeScreenshot("hud-edit-select-all");

		clickResetAll(context);
		context.clickScreenButton("gui.done");
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		// 기본 상태로 되돌린다.
		context.runOnClient(minecraft -> {
			for (HudElement element : Modules.HUD) {
				element.setEnabled(defaultHudEnabled(element));
			}

			Modules.CHAT_SEARCH.setEnabled(true);
		});
	}

	/** 좌표, 갑옷, 포션 HUD. */
	static void testStatusHuds(ClientGameTestContext context, TestServerContext server) {
		context.runOnClient(minecraft -> Modules.COORDINATES.setEnabled(true));
		check(!context.computeOnClient(Modules.ARMOR::hasContent), "아무것도 입지 않았는데 갑옷 HUD 가 표시됩니다");
		check(!context.computeOnClient(Modules.POTIONS::hasContent), "효과가 없는데 포션 HUD 가 표시됩니다");

		server.runCommand("item replace entity @a armor.head with minecraft:diamond_helmet");
		server.runCommand("item replace entity @a armor.chest with minecraft:iron_chestplate[damage=200]");
		server.runCommand("item replace entity @a armor.feet with minecraft:golden_boots[damage=85]");
		server.runCommand("item replace entity @a weapon.mainhand with minecraft:diamond_sword");
		server.runCommand("item replace entity @a weapon.offhand with " + Inputs.item("minecraft:shield", 100));
		server.runCommand("effect give @a minecraft:speed 90 1");
		server.runCommand("effect give @a minecraft:strength 45 0");
		context.waitTicks(5);
		check(context.computeOnClient(Modules.ARMOR::hasContent), "갑옷을 입었는데 갑옷 HUD 가 비어 있습니다");
		check(context.computeOnClient(Modules.POTIONS::hasContent), "효과가 있는데 포션 HUD 가 비어 있습니다");
		// 줄: 투구 0, 흉갑 1, 부츠 2, 검 3, 방패 4. 손에 든 것 표시를 끄면 두 손의 줄이 함께 빠진다.
		int withHand = context.computeOnClient(Modules.ARMOR::height);
		check(withHand == 5 * 17 - 1, "갑옷 HUD 가 갑옷 셋과 두 손의 다섯 줄이 아닙니다: 높이 " + withHand);
		context.runOnClient(minecraft -> Modules.ARMOR.hands.set(false));
		int withoutHand = context.computeOnClient(Modules.ARMOR::height);
		check(withHand - withoutHand == 34, "손에 든 것의 줄 높이가 예상과 다릅니다: " + withHand + " → " + withoutHand);
		context.runOnClient(minecraft -> Modules.ARMOR.hands.set(true));
		checkArmorGauges(context, server);
		testPotionIcons(context, server);

		server.runCommand("effect clear @a");
		server.runCommand("item replace entity @a weapon.mainhand with minecraft:air");
		context.runOnClient(minecraft -> Modules.COORDINATES.setEnabled(false));
		context.waitTicks(5);

		// 속도·힘 효과에서 나온 입자는 내 주변 아무 데나 떠서 길면 40틱을 살기 때문에, 그대로 두면 뒤에서 화면을 재는 검사에 걸린다.
		// 클라이언트는 서버가 보내 준 "입자를 낼 효과" 목록이 빌 때까지 입자를 새로 만드므로, 먼저 효과를 지운 것이 여기까지 닿기를 기다린다.
		context.waitFor(minecraft -> {
			List<SynchedEntityData.DataValue<?>> changed = minecraft.player.getEntityData().getNonDefaultValues();
			return changed == null || changed.stream().noneMatch(value -> value.serializer() == EntityDataSerializers.PARTICLES);
		});
		// 이미 떠 있는 입자는 같은 월드를 다시 넣어서 없앤다. 입자 엔진은 이때 입자 목록만 비운다.
		int particles = context.computeOnClient(minecraft -> {
			// 26.3 은 종류별 수 뒤에 합계를 붙여 "SQ 2 T 2" 처럼 알려 준다. 맨 끝의 합계를 읽는다.
			String counts = minecraft.particleEngine.countParticles();
			int count = Integer.parseInt(counts.substring(counts.lastIndexOf(' ') + 1));
			minecraft.particleEngine.setLevel(minecraft.level);
			return count;
		});
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 효과를 지운 뒤에도 떠 있던 입자 {}개를 없앴습니다", particles);
	}

	/**
	 * 켠 HUD 요소의 글자가 실제로 화면에 보인다. 26.3 의 text() 는 알파가 0 인 색을 오류 없이 건너뛰어서, 글자색이 알파를 잃으면 글자만 조용히 사라진다.
	 * 틱을 멈추고 구름을 꺼서 같은 장면을 만든 뒤, 지금 보여 줄 내용이 있는(hasContent) 요소마다 그 상자 안에서 글자 때문에 뚜렷이 달라진 픽셀이
	 * 20 개 이상이어야 한다 (changedPixels: 찍을 때마다 생기는 작은 색 흔들림은 세지 않는다).
	 * - 글자 HUD(TextHudElement): HUD 를 모두 끈 스크린샷과 모두 켠 스크린샷을 비교하되, 켠 쪽은 배경을 끄고 찍는다.
	 *   기본 배경(50% 검정)은 상자의 모든 픽셀을 바꿔서, 글자가 없어도 상자 넓이만큼 세어진다.
	 * - 키 입력과 갑옷: 키 입력은 키마다 늘 배경을 깔고(배경 설정이 없다), 갑옷은 글자 말고 아이템도 그린다.
	 *   그래서 모두 켠 채로 글자색만 흰색과 검정으로 바꿔 찍은 두 스크린샷을 비교한다. 글자가 그려지지 않으면 두 스크린샷이 같다.
	 * 26.3 은 HUD 를 그리는 단계가 1.21.4 와 달라서, 요소가 그려지지 않아도 위치·크기를 묻는 검사는 통과할 수 있기 때문에 둔다.
	 * testStatusHuds 바로 뒤라 갑옷을 입고 있다 (갑옷 HUD 도 내용이 있다. 글자색으로 그리는 것은 닳지 않은 투구의 내구도이고, 많이 닳은 갑옷은 경고 색이다).
	 * 바닐라를 옮기는 요소(제목, 스코어보드, 보스바, 채팅)는 바닐라가 그려서 내용이 없다고 답한다.
	 */
	static void testEveryHudElementVisible(ClientGameTestContext context, TestServerContext server) {
		List<HudElement> wasEnabled = context.computeOnClient(minecraft -> Modules.HUD.stream().filter(HudElement::isEnabled).toList());
		// 끝에 되돌릴 것: 배경이 켜져 있던 글자 HUD, 키 입력과 갑옷의 글자색.
		List<TextHudElement> withBackground = context.computeOnClient(minecraft -> Modules.HUD.stream()
			.filter(element -> element instanceof TextHudElement text && text.background.get()).map(TextHudElement.class::cast).toList());
		int[] textColors = context.computeOnClient(minecraft -> new int[] {Modules.KEYSTROKES.textColor.get(), Modules.ARMOR.textColor.get()});
		server.runCommand("tick freeze");
		net.minecraft.client.CloudStatus clouds = context.computeOnClient(minecraft -> {
			net.minecraft.client.CloudStatus before = minecraft.options.cloudStatus().get();
			minecraft.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
			minecraft.gui.toastManager().clear();
			Modules.HUD.forEach(element -> element.setEnabled(false));
			return before;
		});

		try {
			context.waitTicks(5);
			BufferedImage off = readImage(context.takeScreenshot("hud-every-element-off"));
			context.runOnClient(minecraft -> {
				Modules.HUD.forEach(element -> element.setEnabled(true));
				withBackground.forEach(element -> element.background.set(false));
				Modules.KEYSTROKES.textColor.set(0xFFFFFFFF);
				Modules.ARMOR.textColor.set(0xFFFFFFFF);
			});
			context.waitTicks(3);
			BufferedImage on = readImage(context.takeScreenshot("hud-every-element-on"));
			context.runOnClient(minecraft -> {
				Modules.KEYSTROKES.textColor.set(0xFF000000);
				Modules.ARMOR.textColor.set(0xFF000000);
			});
			context.waitTicks(3);
			BufferedImage blackText = readImage(context.takeScreenshot("hud-every-element-black-text"));
			// 내용이 있는 요소와 그 상자 (스크린샷 픽셀: x, y, 너비, 높이).
			Map<HudElement, int[]> boxes = context.computeOnClient(minecraft -> {
				int width = minecraft.getWindow().getGuiScaledWidth();
				int height = minecraft.getWindow().getGuiScaledHeight();
				int scale = (int) minecraft.getWindow().getGuiScale();
				Map<HudElement, int[]> found = new java.util.LinkedHashMap<>();

				for (HudElement element : Modules.HUD) {
					if (element.hasContent(minecraft)) {
						found.put(element, new int[] {element.x(minecraft, width) * scale, element.y(minecraft, height) * scale, element.width(minecraft) * scale, element.height(minecraft) * scale});
					}
				}

				return found;
			});
			List<String> counts = new ArrayList<>();
			List<String> unseen = new ArrayList<>();

			for (Map.Entry<HudElement, int[]> entry : boxes.entrySet()) {
				// 글자 HUD 는 끈 것과 켠 것(배경 없이), 키 입력과 갑옷은 흰 글자와 검은 글자를 비교한다.
				int changed = entry.getKey() instanceof TextHudElement
					? changedPixels(off, on, entry.getValue())
					: changedPixels(on, blackText, entry.getValue());
				counts.add(entry.getKey().id() + " " + Arrays.toString(entry.getValue()) + " " + changed);

				if (changed < 20) {
					unseen.add(entry.getKey().id() + " " + changed + "픽셀");
				}
			}

			CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: HUD 요소마다 상자 안에서 글자 때문에 달라진 픽셀 — {}", counts);
			check(boxes.keySet().containsAll(List.of(Modules.FPS, Modules.COORDINATES, Modules.CLOCK, Modules.CPS, Modules.KEYSTROKES)),
				"보여 줄 내용이 있는 HUD 요소에 FPS·좌표·시계·CPS·키 입력이 다 들어 있지 않습니다: " + counts);
			check(unseen.isEmpty(), "켰는데 글자가 화면에 보이지 않는 HUD 요소가 있습니다 (상자 안에서 글자 때문에 달라진 픽셀): " + unseen);
		} finally {
			context.runOnClient(minecraft -> {
				Modules.HUD.forEach(element -> element.setEnabled(wasEnabled.contains(element)));
				withBackground.forEach(element -> element.background.set(true));
				Modules.KEYSTROKES.textColor.set(textColors[0]);
				Modules.ARMOR.textColor.set(textColors[1]);
				minecraft.options.cloudStatus().set(clouds);
			});
			server.runCommand("tick unfreeze");
			context.waitTicks(2);
		}
	}

	/**
	 * 포션 효과 HUD: 효과 아이콘이 이름·시간 옆에 그려지고, 아이콘을 끄면 글자만 남는다.
	 * "기본 아이콘 숨김"을 켜면 화면 오른쪽 위의 바닐라 효과 아이콘이 사라진다.
	 * 속도 II·힘 효과가 걸려 있는 상태에서 부른다. 배경색이 비교에 섞이지 않도록 실명 효과로 화면을 검게 만든 뒤에 잰다.
	 */
	static void testPotionIcons(ClientGameTestContext context, TestServerContext server) {
		check(Modules.POTIONS.icons.get(), "효과 아이콘은 기본으로 켜져 있어야 합니다");
		// 속도·힘 효과에서 나오는 입자는 내 주변 아무 데나 떠다녀서, 카메라 앞에 뜨면 아래에서 재는 자리를 덮는다.
		// 입자 설정을 "최소"로 두면 새로 생기지 않는다. 이미 떠 있던 것(수명 최대 40틱)은 아래에서 기다리는 동안 사라진다.
		ParticleStatus particles = context.computeOnClient(minecraft -> {
			ParticleStatus before = minecraft.options.particles().get();
			minecraft.options.particles().set(ParticleStatus.MINIMAL);
			return before;
		});
		server.runCommand("effect give @a minecraft:blindness 120 0 true");
		context.waitTicks(50);
		// 발전 과제 알림이 오른쪽 위를 가리지 않게 치우고, 다른 HUD 도 잠시 끈다.
		List<HudElement> others = context.computeOnClient(minecraft -> Modules.HUD.stream().filter(element -> element.isEnabled() && element != Modules.POTIONS).toList());
		int[] area = context.computeOnClient(minecraft -> {
			minecraft.gui.toastManager().clear();
			others.forEach(element -> element.setEnabled(false));
			int width = minecraft.getWindow().getGuiScaledWidth();
			int height = minecraft.getWindow().getGuiScaledHeight();
			// 미니맵 모드가 있어도 겹치지 않는 화면 위쪽 가운데 근처에 둔다.
			Modules.POTIONS.setPosition(minecraft, 150, 20, width, height);
			int scale = (int) minecraft.getWindow().getGuiScale();
			return new int[] {Modules.POTIONS.x(minecraft, width) * scale, Modules.POTIONS.y(minecraft, height) * scale, scale};
		});
		int scale = area[2];
		int withIconsHeight = context.computeOnClient(Modules.POTIONS::height);
		check(withIconsHeight == 3 * 20 + 6 - 2, "아이콘을 켠 포션 HUD 의 높이가 예상과 다릅니다: " + withIconsHeight);
		context.waitTicks(3);
		BufferedImage withIcons = readImage(context.takeScreenshot("potion-icons"));

		context.runOnClient(minecraft -> Modules.POTIONS.icons.set(false));
		check(context.computeOnClient(Modules.POTIONS::height) == 3 * 10 + 6 - 1, "아이콘을 끈 포션 HUD 의 높이가 예상과 다릅니다");
		context.waitTicks(3);
		BufferedImage withoutIcons = readImage(context.takeScreenshot("potion-text-only"));

		// 아이콘 자리(HUD 왼쪽의 18픽셀 폭, 세 줄)에 색이 있는 그림이 그려졌는지 본다. 글자와 배경은 무채색이다.
		int iconsOn = colorfulPixels(withIcons, area[0] + 3 * scale, area[1] + 3 * scale, 18 * scale, 58 * scale);
		int iconsOff = colorfulPixels(withoutIcons, area[0] + 3 * scale, area[1] + 3 * scale, 18 * scale, 58 * scale);
		// 바닐라 효과 아이콘(오른쪽 위)은 기본으로 그대로 둔다.
		int vanillaShown = brightPixels(withoutIcons, withoutIcons.getWidth() - 80 * scale, 0, 80 * scale, 52 * scale);

		context.runOnClient(minecraft -> {
			Modules.POTIONS.icons.reset();
			Modules.POTIONS.hideVanilla.set(true);
		});
		context.waitTicks(3);
		BufferedImage hidden = readImage(context.takeScreenshot("potion-vanilla-hidden"));
		int vanillaHidden = brightPixels(hidden, hidden.getWidth() - 80 * scale, 0, 80 * scale, 52 * scale);

		context.runOnClient(minecraft -> {
			Modules.POTIONS.hideVanilla.reset();
			Modules.POTIONS.resetPosition();
			others.forEach(element -> element.setEnabled(true));
			minecraft.options.particles().set(particles);
		});
		server.runCommand("effect clear @a minecraft:blindness");
		context.waitTicks(40);

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 포션 아이콘 자리의 색 있는 픽셀 — 아이콘 켬 {}, 끔 {} / 오른쪽 위 바닐라 아이콘의 밝은 픽셀 — 기본 {}, 숨김 {}",
			iconsOn, iconsOff, vanillaShown, vanillaHidden);
		check(iconsOn > 150, "효과 아이콘이 그려지지 않았습니다: " + iconsOn + "픽셀");
		check(iconsOff < iconsOn / 5, "아이콘을 껐는데도 아이콘 자리에 그림이 있습니다: " + iconsOff + "픽셀");
		check(vanillaShown > 500, "바닐라 효과 아이콘이 보이지 않아 비교할 수 없습니다: " + vanillaShown);
		check(vanillaHidden < vanillaShown / 10, "기본 아이콘 숨김을 켰는데 바닐라 아이콘이 남아 있습니다: " + vanillaHidden);
	}

	/** HUD 위치 편집: 꼭짓점 손잡이를 끌어 크기를 1% 단위로 바꾼다. 반대쪽 꼭짓점은 제자리에 있다. */
	static void testHudResizeHandles(ClientGameTestContext context) {
		// 배율 계산: 고정된 꼭짓점에서의 가로·세로 거리 중 큰 쪽 비율을 따르고, 화면 여유와 범위를 넘지 않는다.
		check(exactly(HudEditScreen.resizeScale(30, 5, 20, 10, 1000, 1000, 0.5, 2.0), 1.5), "가로가 더 긴 끌기의 배율이 다릅니다");
		check(exactly(HudEditScreen.resizeScale(1, 1, 20, 10, 1000, 1000, 0.5, 2.0), 0.5), "최소 배율 아래로 내려갔습니다");
		check(exactly(HudEditScreen.resizeScale(500, 500, 20, 10, 1000, 1000, 0.5, 2.0), 2.0), "최대 배율을 넘었습니다");
		check(exactly(HudEditScreen.resizeScale(500, 500, 20, 10, 30, 1000, 0.5, 2.0), 1.5), "화면 여유보다 크게 커졌습니다");
		check(exactly(HudEditScreen.resizeScale(-40, -40, 20, 10, 1000, 1000, 0.5, 2.0), 0.5), "꼭짓점을 넘겨 끌었을 때 최소 배율이 아닙니다");

		context.setScreen(() -> new HudEditScreen(null));
		context.runOnClient(minecraft -> {
			for (HudElement element : Modules.HUD) {
				element.setEnabled(element == Modules.FPS || element == Modules.CPS);
				element.scale.reset();
			}

			Modules.FPS.setPosition(minecraft, 100, 100, minecraft.gui.screen().width, minecraft.gui.screen().height);
			Modules.CPS.setPosition(minecraft, 300, 150, minecraft.gui.screen().width, minecraft.gui.screen().height);
		});
		int screenWidth = context.computeOnClient(minecraft -> minecraft.gui.screen().width);
		int screenHeight = context.computeOnClient(minecraft -> minecraft.gui.screen().height);
		int w = context.computeOnClient(Modules.FPS::width);
		int h = context.computeOnClient(Modules.FPS::height);

		// 1) 오른쪽 아래 손잡이를 1.37배 자리로 끈다: 배율이 1% 단위로 따라오고 왼쪽 위는 제자리.
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(100 + w, 100 + h, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseDragged(mouse(100 + w * 1.37, 100 + h * 1.37, InputConstants.MOUSE_BUTTON_LEFT), 0, 0);
		});
		check(context.computeOnClient(minecraft -> ((HudEditScreen) minecraft.gui.screen()).isResizing()), "손잡이를 끄는 중인데 크기 조절 상태가 아닙니다");
		// 왼쪽 위 자리는 끈 그 틱에, 스크린샷 바로 전에 잰다 (찍힌 그림과 같은 자리다). FPS 상자의 폭은 글자의 자릿수를 따라 바뀌고 그려지는 x 도 따라 움직이는데
		// (testHudEditor 2), 26.3 의 takeScreenshot 은 찍는 동안 틱을 보내서 놓은 뒤에 재면 FPS 가 바뀐 뒤일 수 있다. 놓기(mouseReleased)는 자리를 바꾸지 않는다.
		int[] grownAt = position(context, Modules.FPS);
		context.takeScreenshot("hud-edit-resize-handle");
		context.runOnClient(minecraft -> minecraft.gui.screen().mouseReleased(mouse(100 + w * 1.37, 100 + h * 1.37, InputConstants.MOUSE_BUTTON_LEFT)));
		check(!context.computeOnClient(minecraft -> ((HudEditScreen) minecraft.gui.screen()).isResizing()), "손잡이를 놓았는데 크기 조절 상태가 남았습니다");
		double grown = Modules.FPS.scale.get();
		check(Math.abs(grown - 1.37) < 0.011, "꼭짓점을 끈 만큼 커지지 않았습니다: " + grown);
		check(Math.abs(grown * 100 - Math.round(grown * 100)) < 1.0e-6, "크기가 1% 단위가 아닙니다: " + grown);
		check(grownAt[0] == 100 && grownAt[1] == 100, "오른쪽 아래를 끌었는데 왼쪽 위가 움직였습니다: " + grownAt[0] + ", " + grownAt[1]);

		// 2) 왼쪽 위 손잡이를 안쪽으로 끈다: 작아지고 오른쪽 아래는 제자리.
		//    잡을 왼쪽 위와 제자리여야 할 오른쪽 아래는 지금 자리로 센다 (FPS 가 그대로면 왼쪽 위는 (100, 100)). 26.3 은 1) 의 스크린샷을 찍는 동안
		//    틱이 지나서, 그사이 FPS 의 자릿수가 바뀌었으면 왼쪽 위가 조금 움직였을 수 있다 (testHudEditor 2).
		int[] corner = position(context, Modules.FPS);
		int right = corner[0] + context.computeOnClient(Modules.FPS::width);
		int bottom = corner[1] + context.computeOnClient(Modules.FPS::height);
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(corner[0], corner[1], InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseDragged(mouse(corner[0] + w * 0.2, corner[1] + h * 0.2, InputConstants.MOUSE_BUTTON_LEFT), 0, 0);
			minecraft.gui.screen().mouseReleased(mouse(corner[0] + w * 0.2, corner[1] + h * 0.2, InputConstants.MOUSE_BUTTON_LEFT));
		});
		double shrunk = Modules.FPS.scale.get();
		check(shrunk < grown - 0.1, "왼쪽 위를 안쪽으로 끌었는데 작아지지 않았습니다: " + shrunk);
		int[] shrunkAt = position(context, Modules.FPS);
		int shrunkRight = shrunkAt[0] + context.computeOnClient(Modules.FPS::width);
		int shrunkBottom = shrunkAt[1] + context.computeOnClient(Modules.FPS::height);
		check(Math.abs(shrunkRight - right) <= 1 && Math.abs(shrunkBottom - bottom) <= 1,
			"왼쪽 위를 끌었는데 오른쪽 아래가 움직였습니다: " + shrunkRight + ", " + shrunkBottom + " (기대 " + right + ", " + bottom + ")");

		// 3) 화면 밖까지 끌어도 범위(50~200%)와 화면 안에 머문다.
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(shrunkRight, shrunkBottom, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseDragged(mouse(9999, 9999, InputConstants.MOUSE_BUTTON_LEFT), 0, 0);
			minecraft.gui.screen().mouseReleased(mouse(9999, 9999, InputConstants.MOUSE_BUTTON_LEFT));
		});
		double largest = Modules.FPS.scale.get();
		int[] largestAt = position(context, Modules.FPS);
		int largestWidth = context.computeOnClient(Modules.FPS::width);
		int largestHeight = context.computeOnClient(Modules.FPS::height);
		check(largest <= 2.0 + 1.0e-9, "최대 크기를 넘었습니다: " + largest);
		check(largestAt[0] == shrunkAt[0] && largestAt[1] == shrunkAt[1], "끝까지 키웠는데 왼쪽 위가 움직였습니다");
		check(largestAt[0] + largestWidth <= screenWidth && largestAt[1] + largestHeight <= screenHeight, "끌어서 화면 밖으로 커졌습니다");

		if ((screenWidth - shrunkAt[0]) >= w * 2 && (screenHeight - shrunkAt[1]) >= h * 2) {
			check(exactly(largest, 2.0), "자리가 넉넉한데 최대 크기까지 커지지 않았습니다: " + largest);
		}

		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(largestAt[0] + largestWidth, largestAt[1] + largestHeight, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseDragged(mouse(-500, -500, InputConstants.MOUSE_BUTTON_LEFT), 0, 0);
			minecraft.gui.screen().mouseReleased(mouse(-500, -500, InputConstants.MOUSE_BUTTON_LEFT));
		});
		check(exactly(Modules.FPS.scale.get(), 0.5), "끝까지 줄였는데 최소 크기가 아닙니다: " + Modules.FPS.scale.get());

		// 4) 손잡이가 아닌 가운데를 끌면 예전처럼 이동하고 크기는 그대로다.
		context.runOnClient(minecraft -> {
			Modules.FPS.scale.reset();
			Modules.FPS.setPosition(minecraft, 100, 100, minecraft.gui.screen().width, minecraft.gui.screen().height);
			minecraft.gui.screen().mouseClicked(mouse(100 + w / 2.0, 100 + h / 2.0, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseDragged(mouse(130 + w / 2.0, 120 + h / 2.0, InputConstants.MOUSE_BUTTON_LEFT), 0, 0);
			minecraft.gui.screen().mouseReleased(mouse(130 + w / 2.0, 120 + h / 2.0, InputConstants.MOUSE_BUTTON_LEFT));
		});
		int[] dragged = position(context, Modules.FPS);
		check(dragged[0] == 130 && dragged[1] == 120, "가운데를 끌었는데 이동하지 않았습니다: " + dragged[0] + ", " + dragged[1]);
		check(exactly(Modules.FPS.scale.get(), 1.0), "가운데를 끌었는데 크기가 바뀌었습니다: " + Modules.FPS.scale.get());

		// 5) 여러 개를 선택한 상태에서 손잡이를 끌면 잡은 요소만 바뀌고 선택은 그대로다.
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(90, 90, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseDragged(mouse(380, 200, InputConstants.MOUSE_BUTTON_LEFT), 0, 0);
			minecraft.gui.screen().mouseReleased(mouse(380, 200, InputConstants.MOUSE_BUTTON_LEFT));
		});
		check(selection(context).equals(Set.of(Modules.FPS, Modules.CPS)), "박스 선택 결과가 다릅니다: " + names(selection(context)));
		// 손잡이 자리와 1.5배 자리는 지금 크기로 센다. 26.3 은 1) 의 스크린샷을 찍는 동안 틱이 지나서 FPS 의 폭이 처음 잰 w 와 다를 수 있다 (testHudEditor 2).
		int[] size = context.computeOnClient(minecraft -> new int[] {Modules.FPS.width(minecraft), Modules.FPS.height(minecraft)});
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(130 + size[0], 120 + size[1], InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseDragged(mouse(130 + size[0] * 1.5, 120 + size[1] * 1.5, InputConstants.MOUSE_BUTTON_LEFT), 0, 0);
			minecraft.gui.screen().mouseReleased(mouse(130 + size[0] * 1.5, 120 + size[1] * 1.5, InputConstants.MOUSE_BUTTON_LEFT));
		});
		check(Math.abs(Modules.FPS.scale.get() - 1.5) < 0.011, "선택 묶음 안의 요소가 손잡이로 커지지 않았습니다: " + Modules.FPS.scale.get());
		check(exactly(Modules.CPS.scale.get(), 1.0), "잡지 않은 요소의 크기가 바뀌었습니다: " + Modules.CPS.scale.get());
		int[] other = position(context, Modules.CPS);
		check(other[0] == 300 && other[1] == 150, "잡지 않은 요소가 움직였습니다: " + other[0] + ", " + other[1]);
		check(selection(context).size() == 2, "손잡이를 끈 뒤에 선택이 바뀌었습니다: " + names(selection(context)));

		// 6) 설정 화면에 보이는 값은 소수 둘째 자리까지.
		context.runOnClient(minecraft -> Modules.FPS.scale.set(1.25));
		check(Modules.FPS.scale.format().equals("125%"), "크기 표시가 다릅니다: " + Modules.FPS.scale.format());

		context.runOnClient(minecraft -> {
			Modules.FPS.scale.reset();
			Modules.CPS.scale.reset();
		});
		clickResetAll(context);
		context.clickScreenButton("gui.done");
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		// 기본 상태로 되돌린다.
		context.runOnClient(minecraft -> {
			for (HudElement element : Modules.HUD) {
				element.setEnabled(defaultHudEnabled(element));
			}
		});
	}

	/**
	 * 타이틀: 기본 상태(옮기지 않음, 100%)에서는 바닐라와 똑같이 그려지고, 옮기거나 크기를 바꾸면 그 자리·크기로 그려진다.
	 * 타이틀이 떠 있지 않을 때 편집 화면에는 예시가 보인다.
	 */
	static void testTitlePlacement(ClientGameTestContext context, TestServerContext server) {
		check(Modules.TITLE.isEnabled(), "타이틀 요소는 기본으로 켜져 있어야 합니다");
		check(!Modules.TITLE.isMoved() && exactly(Modules.TITLE.scale.get(), 1.0), "타이틀 요소가 기본 상태가 아닙니다");
		int width = context.computeOnClient(minecraft -> minecraft.getWindow().getGuiScaledWidth());
		int height = context.computeOnClient(minecraft -> minecraft.getWindow().getGuiScaledHeight());
		// 앞의 갑옷 HUD 검사에서 입힌 다이아몬드 투구에는 표시 색(aqua) 범위에 드는 픽셀이 있고, 갑옷 HUD 가 그 아이템을 화면에 그린다.
		// 여기부터는 표시 색 픽셀을 재므로 갑옷을 벗긴다.
		server.runCommand("item replace entity @a armor.head with minecraft:air");
		server.runCommand("item replace entity @a armor.chest with minecraft:air");
		server.runCommand("item replace entity @a armor.feet with minecraft:air");
		context.waitTicks(5);
		check(!context.computeOnClient(Modules.ARMOR::hasContent), "갑옷을 벗겼는데 갑옷 HUD 가 남아 있습니다");
		double[] none = markerBounds(context, "title-none");
		check(none[0] == 0, "배경에 표시 색과 같은 픽셀이 있어서 잴 수 없습니다: " + describe(none));

		server.runCommand("title @a times 0 6000 0");
		server.runCommand("title @a title {\"text\":\"██\",\"color\":\"aqua\"}");
		context.waitTicks(10);

		// 1) 기본 상태는 요소를 끈 것(바닐라 그대로)과 픽셀까지 같다.
		context.runOnClient(minecraft -> Modules.TITLE.setEnabled(false));
		context.waitTicks(3);
		double[] vanilla = markerBounds(context, "title-vanilla");
		check(vanilla[0] > 200, "타이틀이 화면에 보이지 않습니다: " + describe(vanilla));
		context.runOnClient(minecraft -> Modules.TITLE.setEnabled(true));
		context.waitTicks(3);
		double[] normal = markerBounds(context, "title-default");
		check(java.util.Arrays.equals(normal, vanilla), "기본 상태의 타이틀이 바닐라와 다르게 그려졌습니다: " + describe(vanilla) + " → " + describe(normal));
		check(Math.abs((normal[1] + normal[3]) / 2 - width / 2.0) <= 5, "타이틀이 화면 가운데에 있지 않습니다: " + describe(normal));
		check(context.computeOnClient(Modules.TITLE::isLive), "화면에 뜬 타이틀을 요소가 알지 못합니다");
		int[] normalBox = elementBox(context, Modules.TITLE);
		check(inside(normal, normalBox), "타이틀이 요소 상자 밖에 그려졌습니다: " + describe(normal) + " / 상자 " + java.util.Arrays.toString(normalBox));

		// 2) 옮기지 않고 크기만 키우면 화면 가운데 정렬이 유지된다.
		context.runOnClient(minecraft -> Modules.TITLE.rescale(minecraft, 1.5, width, height));
		context.waitTicks(3);
		double[] grown = markerBounds(context, "title-grown");
		check(!Modules.TITLE.isMoved(), "크기만 바꿨는데 옮긴 것으로 처리됐습니다");
		check(Math.abs((grown[3] - grown[1]) - (normal[3] - normal[1]) * 1.5) <= 3, "타이틀이 1.5배가 되지 않았습니다: " + describe(normal) + " → " + describe(grown));
		check(Math.abs((grown[1] + grown[3]) / 2 - width / 2.0) <= 6, "크기를 키운 타이틀이 가운데에서 벗어났습니다: " + describe(grown));
		check(inside(grown, elementBox(context, Modules.TITLE)), "키운 타이틀이 요소 상자 밖에 그려졌습니다: " + describe(grown));

		// 3) 왼쪽 위로 옮기고 절반 크기로 줄이면 그 자리에 그 크기로 그려진다.
		context.runOnClient(minecraft -> {
			Modules.TITLE.scale.set(0.5);
			Modules.TITLE.setPosition(minecraft, 10, 10, width, height);
		});
		context.waitTicks(3);
		double[] placed = markerBounds(context, "title-moved-half");
		int[] placedBox = elementBox(context, Modules.TITLE);
		check(Modules.TITLE.isMoved(), "옮겼는데 옮긴 것으로 기록되지 않았습니다");
		check(placedBox[0] == 10 && placedBox[1] == 10, "타이틀 요소가 옮긴 자리에 있지 않습니다: " + java.util.Arrays.toString(placedBox));
		check(inside(placed, placedBox), "옮긴 타이틀이 요소 상자 밖에 그려졌습니다: " + describe(placed) + " / 상자 " + java.util.Arrays.toString(placedBox));
		check(placed[1] - 10 <= 4, "옮긴 타이틀이 상자의 왼쪽에 붙어 있지 않습니다: " + describe(placed));
		check(Math.abs((placed[3] - placed[1]) - (normal[3] - normal[1]) / 2) <= 2, "타이틀이 절반 크기가 아닙니다: " + describe(normal) + " → " + describe(placed));

		// 4) 창이 작아져도(다른 화면 크기) 옮긴 타이틀은 화면 안에 있다.
		int[] small = context.computeOnClient(minecraft -> new int[] {Modules.TITLE.x(minecraft, 200), Modules.TITLE.y(minecraft, 120), Modules.TITLE.width(minecraft), Modules.TITLE.height(minecraft)});
		check(small[0] >= 0 && small[1] >= 0 && small[0] <= Math.max(0, 200 - small[2]) && small[1] <= Math.max(0, 120 - small[3]),
			"작은 화면에서 타이틀이 화면 밖으로 나갑니다: " + java.util.Arrays.toString(small));

		// 5) 위치 초기화와 100%로 되돌리면 다시 바닐라와 같다.
		context.runOnClient(minecraft -> {
			Modules.TITLE.resetPosition();
			Modules.TITLE.scale.reset();
		});
		context.waitTicks(3);
		double[] restored = markerBounds(context, "title-restored");
		check(!Modules.TITLE.isMoved(), "위치를 초기화했는데 옮긴 상태가 남았습니다");
		check(java.util.Arrays.equals(restored, vanilla), "되돌린 타이틀이 바닐라와 다릅니다: " + describe(vanilla) + " → " + describe(restored));

		// 5-0) 접근성 설정의 "글자 배경"을 "모든 곳"으로 두면 바닐라가 타이틀 뒤에 어두운 배경을 깐다. 요소 상자는 그 배경까지 감싼다.
		//      배경은 글자(4배) 둘레로 2씩, 화면에서는 8픽셀씩 넓다.
		//      밝기를 재야 하므로 낮으로 맞춘다 (밤이면 배경이 어두워서 차이가 보이지 않는다).
		server.runCommand("time set noon");
		context.waitTicks(5);
		BufferedImage plainTitle = readImage(context.takeScreenshot("title-no-backdrop"));
		int[] plainBox = elementBox(context, Modules.TITLE);
		context.runOnClient(minecraft -> minecraft.options.backgroundForChatOnly().set(false));
		context.waitTicks(3);
		BufferedImage backedTitle = readImage(context.takeScreenshot("title-backdrop"));
		int[] backedBox = elementBox(context, Modules.TITLE);
		context.runOnClient(minecraft -> minecraft.options.backgroundForChatOnly().set(true));
		context.waitTicks(3);
		check(backedBox[0] == plainBox[0] - 8 && backedBox[1] == plainBox[1] - 8 && backedBox[2] == plainBox[2] + 16 && backedBox[3] == plainBox[3] + 16,
			"글자 배경을 켰을 때 타이틀 상자가 배경만큼 넓어지지 않았습니다: " + java.util.Arrays.toString(plainBox) + " → " + java.util.Arrays.toString(backedBox));
		// 상자의 네 변에서, 변 바로 안쪽(배경만 있는 곳)은 어두워지고 변 바로 바깥은 그대로여야 한다. 십자선을 피해서 가운데보다 20픽셀 왼쪽을 잰다.
		double middleY = backedBox[1] + backedBox[3] / 2.0;
		double sampleX = width / 2.0 - 20;
		double[][] edges = {
			{backedBox[0] + 3, middleY, backedBox[0] - 4, middleY},
			{backedBox[0] + backedBox[2] - 3, middleY, backedBox[0] + backedBox[2] + 4, middleY},
			{sampleX, backedBox[1] + 3, sampleX, backedBox[1] - 4},
			{sampleX, backedBox[1] + backedBox[3] - 3, sampleX, backedBox[1] + backedBox[3] + 4},
		};

		for (double[] edge : edges) {
			double insideBefore = brightnessAt(context, plainTitle, edge[0], edge[1]);
			double insideAfter = brightnessAt(context, backedTitle, edge[0], edge[1]);
			double outsideBefore = brightnessAt(context, plainTitle, edge[2], edge[3]);
			double outsideAfter = brightnessAt(context, backedTitle, edge[2], edge[3]);
			check(insideBefore >= 30, "타이틀 뒤의 화면이 너무 어두워서 글자 배경을 잴 수 없습니다: " + java.util.Arrays.toString(edge) + " 밝기 " + round(insideBefore));
			check(insideAfter <= insideBefore - 12, "타이틀 상자 안쪽인데 글자 배경이 그려지지 않았습니다: " + java.util.Arrays.toString(edge) + " 밝기 " + round(insideBefore) + " → " + round(insideAfter));
			check(Math.abs(outsideAfter - outsideBefore) <= 8, "타이틀 상자 바깥인데 글자 배경이 그려졌습니다: " + java.util.Arrays.toString(edge) + " 밝기 " + round(outsideBefore) + " → " + round(outsideAfter));
		}

		// 5-1) 원래 크기로는 화면보다 넓은 타이틀도, 옮기지 않고 화면에 들어가게 줄이면 가운데에 놓인다 (왼쪽에 붙지 않는다).
		// 타이틀의 양쪽 끝까지 재야 하므로 다른 HUD 는 잠시 끈다. HUD 는 타이틀보다 위에 그려지고,
		// 미니맵 모드가 있으면 HUD 기본 위치가 타이틀과 같은 높이로 내려와서 타이틀의 왼쪽 끝을 가린다.
		List<HudElement> overTitle = context.computeOnClient(minecraft -> Modules.HUD.stream().filter(element -> element.isEnabled() && element != Modules.TITLE).toList());
		context.runOnClient(minecraft -> overTitle.forEach(element -> element.setEnabled(false)));
		server.runCommand("title @a title {\"text\":\"███████████████\",\"color\":\"aqua\"}");
		context.waitTicks(10);
		int[] wideBox = elementBox(context, Modules.TITLE);
		check(wideBox[2] > width, "이 검사는 타이틀이 화면보다 넓어야 합니다: " + java.util.Arrays.toString(wideBox) + " / 화면 " + width);
		// 손대지 않은 상태(옮기지 않음, 100%)의 요소 상자는 바닐라가 그리는 자리 그대로다: 화면보다 넓으면 가운데에서 양쪽으로 넘친다.
		// (편집 화면의 테두리가 실제 그림과 달리 왼쪽 끝에 붙어 보이면 안 된다.)
		int wideTitleWidth = context.computeOnClient(minecraft -> minecraft.font.width("███████████████"));
		double[] wide = markerBounds(context, "title-wide");
		check(wideBox[0] < 0 && wideBox[0] == width / 2 + 4 * (-wideTitleWidth / 2),
			"화면보다 넓은 타이틀의 요소 상자가 바닐라가 그리는 자리와 다릅니다: " + java.util.Arrays.toString(wideBox) + " / 화면 " + width + ", 글자 너비 " + wideTitleWidth);
		check(wide[1] <= 8 && wide[3] >= width - 8, "화면보다 넓은 타이틀이 화면 양쪽 끝까지 그려지지 않았습니다: " + describe(wide));
		context.runOnClient(minecraft -> Modules.TITLE.rescale(minecraft, 0.7, width, height));
		context.waitTicks(3);
		double[] shrunk = markerBounds(context, "title-wide-shrunk");
		int[] shrunkBox = elementBox(context, Modules.TITLE);
		check(!Modules.TITLE.isMoved() && shrunkBox[2] <= width, "이 검사는 줄인 타이틀이 화면에 들어가야 합니다: " + java.util.Arrays.toString(shrunkBox) + " / 화면 " + width);
		check(Math.abs(shrunkBox[0] * 2 + shrunkBox[2] - width) <= 2, "화면보다 넓던 타이틀을 줄였는데 요소가 가운데에 놓이지 않았습니다: " + java.util.Arrays.toString(shrunkBox) + " / 화면 " + width);
		check(inside(shrunk, shrunkBox) && Math.abs((shrunk[1] + shrunk[3]) / 2 - width / 2.0) <= 4, "줄인 타이틀이 가운데에 그려지지 않았습니다: " + describe(shrunk) + " / 상자 " + java.util.Arrays.toString(shrunkBox));
		context.runOnClient(minecraft -> {
			Modules.TITLE.scale.reset();
			overTitle.forEach(element -> element.setEnabled(true));
		});
		context.waitTicks(3);

		// 6) 타이틀이 없을 때: 편집 화면에서만 예시가 보인다.
		server.runCommand("title @a clear");
		server.runCommand("title @a reset");
		context.waitTicks(5);
		check(markerBounds(context, "title-cleared")[0] == 0, "타이틀을 지웠는데 화면에 남아 있습니다");
		context.setScreen(() -> new HudEditScreen(null));
		context.waitTicks(3);
		check(!context.computeOnClient(Modules.TITLE::isLive), "타이틀이 없는데 떠 있다고 판단했습니다");
		int[] sampleBox = elementBox(context, Modules.TITLE);
		check(sampleBox[2] > 20 && sampleBox[3] >= 36, "편집 화면의 타이틀 예시 크기가 이상합니다: " + java.util.Arrays.toString(sampleBox));
		BufferedImage editing = readImage(context.takeScreenshot("hud-edit-title-sample"));
		context.clickScreenButton("gui.done");
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		context.waitTicks(3);
		BufferedImage plain = readImage(context.takeScreenshot("title-no-sample"));
		int sampleWhite = whitePixels(context, editing, sampleBox);
		int plainWhite = whitePixels(context, plain, sampleBox);
		check(sampleWhite > plainWhite + 200, "편집 화면에 타이틀 예시가 보이지 않습니다: " + plainWhite + " → " + sampleWhite + "픽셀");
	}

	/**
	 * 스코어보드(화면 오른쪽): 기본 상태는 바닐라와 같고, 크기만 바꾸면 오른쪽 끝에 붙어 있으며,
	 * 편집 화면에서 꼭짓점을 끌면 반대쪽 꼭짓점이 제자리에 있고 그때부터 옮긴 것으로 기억한다.
	 */
	static void testScoreboardPlacement(ClientGameTestContext context, TestServerContext server) {
		check(Modules.SCOREBOARD.isEnabled(), "스코어보드 요소는 기본으로 켜져 있어야 합니다");
		int width = context.computeOnClient(minecraft -> minecraft.getWindow().getGuiScaledWidth());
		int height = context.computeOnClient(minecraft -> minecraft.getWindow().getGuiScaledHeight());
		// 오른쪽에 겹쳐 그려지는 HUD(갑옷 등)가 섞이지 않게 이 검사 동안에는 스코어보드 요소만 켜 둔다.
		context.runOnClient(minecraft -> {
			for (HudElement element : Modules.HUD) {
				element.setEnabled(element == Modules.SCOREBOARD);
			}
		});
		context.waitTicks(3);
		check(markerBounds(context, "scoreboard-none")[0] == 0, "배경에 표시 색과 같은 픽셀이 있어서 잴 수 없습니다");
		server.runCommand("scoreboard objectives add cafe dummy {\"text\":\"███\",\"color\":\"aqua\"}");
		server.runCommand("scoreboard objectives setdisplay sidebar cafe");
		server.runCommand("scoreboard players set Alpha cafe 3");
		server.runCommand("scoreboard players set Beta cafe 2");
		context.waitTicks(10);

		// 1) 기본 상태는 요소를 끈 것(바닐라 그대로)과 같고, 화면 오른쪽 끝에 있다.
		context.runOnClient(minecraft -> Modules.SCOREBOARD.setEnabled(false));
		context.waitTicks(3);
		double[] vanilla = markerBounds(context, "scoreboard-vanilla");
		check(vanilla[0] > 50, "스코어보드가 화면에 보이지 않습니다: " + describe(vanilla));
		context.runOnClient(minecraft -> Modules.SCOREBOARD.setEnabled(true));
		context.waitTicks(3);
		double[] normal = markerBounds(context, "scoreboard-default");
		check(java.util.Arrays.equals(normal, vanilla), "기본 상태의 스코어보드가 바닐라와 다르게 그려졌습니다: " + describe(vanilla) + " → " + describe(normal));
		check(width - normal[3] <= 40, "스코어보드가 화면 오른쪽 끝에 있지 않습니다: " + describe(normal));
		check(context.computeOnClient(Modules.SCOREBOARD::isLive), "화면에 뜬 스코어보드를 요소가 알지 못합니다");
		int[] normalBox = elementBox(context, Modules.SCOREBOARD);
		check(inside(normal, normalBox), "스코어보드가 요소 상자 밖에 그려졌습니다: " + describe(normal) + " / 상자 " + java.util.Arrays.toString(normalBox));
		// 제목 줄(9) + 점수 두 줄(18) + 위아래 여백(1)
		check(normalBox[3] == 28 && normalBox[0] + normalBox[2] == width - 1, "스코어보드 상자가 바닐라 배치와 다릅니다: " + java.util.Arrays.toString(normalBox));

		// 2) 옮기지 않고 크기만 바꾸면(휠과 같은 경로) 오른쪽 끝에 붙은 채로 커진다.
		context.runOnClient(minecraft -> Modules.SCOREBOARD.rescale(minecraft, 1.5, width, height));
		context.waitTicks(3);
		double[] grown = markerBounds(context, "scoreboard-grown");
		int[] grownBox = elementBox(context, Modules.SCOREBOARD);
		check(!Modules.SCOREBOARD.isMoved(), "크기만 바꿨는데 옮긴 것으로 처리됐습니다");
		check(grownBox[0] + grownBox[2] >= width - 3 && grownBox[0] + grownBox[2] <= width, "크기를 키운 스코어보드가 오른쪽 끝에서 떨어졌습니다: " + java.util.Arrays.toString(grownBox));
		check(inside(grown, grownBox), "키운 스코어보드가 요소 상자 밖에 그려졌습니다: " + describe(grown) + " / 상자 " + java.util.Arrays.toString(grownBox));
		check(Math.abs((grown[4] - grown[2]) - (normal[4] - normal[2]) * 1.5) <= 2, "스코어보드가 1.5배가 되지 않았습니다: " + describe(normal) + " → " + describe(grown));
		context.runOnClient(minecraft -> Modules.SCOREBOARD.scale.reset());

		// 3) 편집 화면에서 왼쪽 아래 꼭짓점을 끌면 오른쪽 위 꼭짓점은 제자리에 있고, 그때부터 옮긴 것으로 기억한다.
		context.setScreen(() -> new HudEditScreen(null));
		context.waitTicks(3);
		check(context.computeOnClient(Modules.SCOREBOARD::isLive), "편집 화면에서 스코어보드를 예시로 바꿔 그렸습니다");
		int[] before = elementBox(context, Modules.SCOREBOARD);
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(before[0], before[1] + before[3], InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseDragged(mouse(before[0] - before[2] * 0.3, before[1] + before[3] * 1.3, InputConstants.MOUSE_BUTTON_LEFT), 0, 0);
			minecraft.gui.screen().mouseReleased(mouse(before[0] - before[2] * 0.3, before[1] + before[3] * 1.3, InputConstants.MOUSE_BUTTON_LEFT));
		});
		int[] dragged = elementBox(context, Modules.SCOREBOARD);
		check(Math.abs(Modules.SCOREBOARD.scale.get() - 1.3) < 0.03, "스코어보드가 꼭짓점을 끈 만큼 커지지 않았습니다: " + Modules.SCOREBOARD.scale.get());
		check(Modules.SCOREBOARD.isMoved(), "꼭짓점을 끌었는데 옮긴 것으로 기억하지 않습니다");
		check(Math.abs(dragged[0] + dragged[2] - (before[0] + before[2])) <= 1 && Math.abs(dragged[1] - before[1]) <= 1,
			"왼쪽 아래를 끌었는데 오른쪽 위가 움직였습니다: " + java.util.Arrays.toString(before) + " → " + java.util.Arrays.toString(dragged));
		context.waitTicks(3);
		check(inside(markerBounds(context, "hud-edit-scoreboard-resized"), dragged), "끌어서 키운 스코어보드가 요소 상자 밖에 그려졌습니다");
		clickResetAll(context);
		check(!Modules.SCOREBOARD.isMoved(), "위치 초기화를 눌렀는데 바닐라 자리로 돌아가지 않았습니다");
		context.runOnClient(minecraft -> Modules.SCOREBOARD.scale.reset());
		context.clickScreenButton("gui.done");
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		context.waitTicks(3);
		check(java.util.Arrays.equals(markerBounds(context, "scoreboard-restored"), vanilla), "되돌린 스코어보드가 바닐라와 다릅니다");

		// 4) 왼쪽 위로 옮기면 그 자리에 그려진다.
		context.runOnClient(minecraft -> Modules.SCOREBOARD.setPosition(minecraft, 5, 5, width, height));
		context.waitTicks(3);
		double[] placed = markerBounds(context, "scoreboard-moved");
		int[] placedBox = elementBox(context, Modules.SCOREBOARD);
		check(placedBox[0] == 5 && placedBox[1] == 5, "스코어보드 요소가 옮긴 자리에 있지 않습니다: " + java.util.Arrays.toString(placedBox));
		check(inside(placed, placedBox), "옮긴 스코어보드가 요소 상자 밖에 그려졌습니다: " + describe(placed) + " / 상자 " + java.util.Arrays.toString(placedBox));

		// 5) 줄이 많고(바닐라는 15줄까지만 보여 준다) 200%여서 화면보다 커도 자리 계산이 깨지지 않는다.
		for (int i = 1; i <= 17; i++) {
			server.runCommand("scoreboard players set Line" + i + " cafe " + (10 + i));
		}

		context.waitTicks(10);
		context.runOnClient(minecraft -> Modules.SCOREBOARD.scale.set(2.0));
		int[] tall = elementBox(context, Modules.SCOREBOARD);
		check(tall[3] == (15 * 9 + 10) * 2, "스코어보드가 15줄 기준 높이가 아닙니다: " + java.util.Arrays.toString(tall));
		int[] cramped = context.computeOnClient(minecraft -> new int[] {Modules.SCOREBOARD.x(minecraft, 200), Modules.SCOREBOARD.y(minecraft, 120)});
		check(cramped[0] >= 0 && cramped[1] >= 0, "화면보다 큰 스코어보드의 자리가 화면 밖입니다: " + java.util.Arrays.toString(cramped));
		context.runOnClient(minecraft -> Modules.SCOREBOARD.resetPosition());
		cramped = context.computeOnClient(minecraft -> new int[] {Modules.SCOREBOARD.x(minecraft, 200), Modules.SCOREBOARD.y(minecraft, 120)});
		check(cramped[0] >= 0 && cramped[1] >= 0, "옮기지 않은 큰 스코어보드의 자리가 화면 밖입니다: " + java.util.Arrays.toString(cramped));
		context.waitTicks(3);
		context.takeScreenshot("scoreboard-tall");

		server.runCommand("scoreboard objectives remove cafe");
		context.waitTicks(5);
		context.runOnClient(minecraft -> {
			Modules.SCOREBOARD.scale.reset();
			Modules.SCOREBOARD.resetPosition();

			for (HudElement element : Modules.HUD) {
				element.setEnabled(defaultHudEnabled(element));
			}
		});
		check(markerBounds(context, "scoreboard-removed")[0] == 0, "스코어보드를 지웠는데 화면에 남아 있습니다");
		check(!context.computeOnClient(Modules.SCOREBOARD::isLive), "스코어보드가 없는데 떠 있다고 판단했습니다");

		// 6) 상자는 필요할 때만 구한다: 손대지 않은 상태(옮기지 않음, 100%)면 그리기 직전에는 구하지 않고, 누가 물어볼 때 한 번만 구한다.
		//    스코어보드의 상자는 점수 목록을 걸러서 정렬해야 나오므로, 매 프레임 구하면 바닐라가 하는 일을 한 번 더 하게 된다.
		String lazy = context.computeOnClient(minecraft -> {
			int[] calls = {0};
			java.util.function.Supplier<int[]> box = () -> {
				calls[0]++;
				return new int[] {width - 61, 50, 60, 40};
			};
			GuiGraphicsExtractor graphics = new GuiGraphicsExtractor(minecraft, new GuiRenderState(), 0, 0);
			StringBuilder problems = new StringBuilder();

			if (Modules.SCOREBOARD.begin(new Canvas(graphics), box) || calls[0] != 0) {
				problems.append("손대지 않은 상태인데 그리기 직전에 상자를 구했습니다 (" + calls[0] + "번). ");
			}

			int x = Modules.SCOREBOARD.x(minecraft, width);
			int y = Modules.SCOREBOARD.y(minecraft, height);
			int boxWidth = Modules.SCOREBOARD.width(minecraft);

			if (calls[0] != 1 || x != width - 61 || y != 50 || boxWidth != 60) {
				problems.append("물어봤을 때 상자를 한 번만 구해야 합니다 (" + calls[0] + "번, x " + x + ", y " + y + ", 너비 " + boxWidth + "). ");
			}

			Modules.SCOREBOARD.scale.set(1.5);
			boolean transformed = Modules.SCOREBOARD.begin(new Canvas(graphics), box);

			if (transformed) {
				graphics.pose().popMatrix();
			}

			Modules.SCOREBOARD.scale.reset();

			if (!transformed || calls[0] != 2) {
				problems.append("크기를 바꿨으면 그리기 직전에 상자를 한 번 구해야 합니다 (" + calls[0] + "번). ");
			}

			return problems.toString();
		});
		check(lazy.isEmpty(), lazy);
		// 바닐라가 더 그리지 않으면 떠 있지 않은 것으로 돌아간다.
		context.waitTicks(5);
		check(!context.computeOnClient(Modules.SCOREBOARD::isLive), "그리기가 멈춘 스코어보드를 계속 떠 있다고 판단합니다");
	}

	/**
	 * 인벤토리 HUD: 핫바를 뺀 27칸을 보여 준다. 그 칸이 모두 비어 있으면 숨고, 편집 화면에서는 예시 아이템을 보여 준다.
	 * 칸 배경은 밝은 화면에서 밝기로, 아이템 그림은 실명 효과로 화면을 검게 만든 뒤에 색으로 잰다.
	 */
	static void testInventoryHud(ClientGameTestContext context, TestServerContext server) {
		// 기본값은 새로 만든 요소에서 본다. Modules.INVENTORY 는 앞 검사들이 이미 꺼 두므로 그 상태로는 기본값을 알 수 없다.
		check(!new InventoryHud(0.0, 0.0).isEnabled(), "인벤토리 HUD 는 기본으로 꺼져 있어야 합니다");
		check(!Modules.INVENTORY.isEnabled(), "앞 검사가 인벤토리 HUD 를 켜 둔 채로 끝났습니다");

		// 앞 검사가 아이템을 남겼으면 비운다. 이미 비어 있을 때 명령어를 보내면 실패 문구만 서버 로그에 남는다.
		if (!context.computeOnClient(minecraft -> minecraft.player.getInventory().isEmpty())) {
			server.runCommand("clear @a");
			context.waitTicks(5);
		}

		check(!context.computeOnClient(Modules.INVENTORY::hasContent), "인벤토리가 비어 있는데 인벤토리 HUD 가 표시됩니다");
		checkInventoryDefaultLayout(context);

		// 핫바의 아이템은 세지 않는다.
		server.runCommand("item replace entity @a hotbar.0 with minecraft:redstone_block");
		context.waitTicks(5);
		check(context.computeOnClient(minecraft -> minecraft.player.getInventory().getItem(0).is(Items.REDSTONE_BLOCK)), "핫바에 넣은 아이템이 보이지 않아 비교할 수 없습니다");
		check(!context.computeOnClient(Modules.INVENTORY::hasContent), "핫바에만 아이템이 있는데 인벤토리 HUD 가 표시됩니다");

		// 인벤토리 9번 칸(명령어로는 inventory.0)이 HUD 의 0번 칸이다.
		server.runCommand("item replace entity @a inventory.0 with minecraft:redstone_block 5");
		context.waitTicks(5);
		check(context.computeOnClient(Modules.INVENTORY::hasContent), "인벤토리에 아이템이 있는데 인벤토리 HUD 가 비어 있습니다");

		// 여기부터는 스크린샷으로 본다. 떠 있는 알림을 치우고, 다른 HUD 가 겹치지 않게 인벤토리 HUD 만 켠다.
		context.runOnClient(minecraft -> {
			minecraft.gui.toastManager().clear();

			for (HudElement element : Modules.HUD) {
				element.setEnabled(element == Modules.INVENTORY);
			}
		});

		// 칸 배경은 밝은 화면에서 잰다: 칸 안쪽만 어두워지고 칸 사이의 틈은 그대로다. 설정을 끄면 배경이 사라진다.
		check(Modules.INVENTORY.background.get(), "인벤토리 HUD 의 배경은 기본으로 켜져 있어야 합니다");
		int[] origin = position(context, Modules.INVENTORY);
		// 가운데 줄의 빈 칸(14번) 한가운데와, 그 칸과 오른쪽 칸(15번) 사이의 틈.
		double cellX = origin[0] + InventoryHud.slotX(14) + 8;
		double cellY = origin[1] + InventoryHud.slotY(14) + 8;
		double gapX = origin[0] + InventoryHud.slotX(15) - 1;
		context.waitTicks(3);
		BufferedImage backed = readImage(context.takeScreenshot("inventory-hud-background"));
		context.runOnClient(minecraft -> Modules.INVENTORY.background.set(false));
		context.waitTicks(3);
		BufferedImage plain = readImage(context.takeScreenshot("inventory-hud-no-background"));
		context.runOnClient(minecraft -> Modules.INVENTORY.background.reset());
		double cellPlain = brightnessAt(context, plain, cellX, cellY);
		double cellBacked = brightnessAt(context, backed, cellX, cellY);
		double gapPlain = brightnessAt(context, plain, gapX, cellY);
		double gapBacked = brightnessAt(context, backed, gapX, cellY);
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 인벤토리 HUD 칸 배경의 밝기(배경 끔 → 켬) — 칸 안 {} → {}, 칸 사이 {} → {}",
			round(cellPlain), round(cellBacked), round(gapPlain), round(gapBacked));
		check(cellPlain >= 30, "칸 뒤의 화면이 너무 어두워서 칸 배경을 잴 수 없습니다: 밝기 " + round(cellPlain));
		check(cellBacked <= cellPlain - 12, "인벤토리 HUD 의 칸 배경이 그려지지 않았습니다: 밝기 " + round(cellPlain) + " → " + round(cellBacked));
		check(Math.abs(gapBacked - gapPlain) <= 8, "칸 사이의 틈까지 배경이 칠해졌습니다: 밝기 " + round(gapPlain) + " → " + round(gapBacked));

		// 아이템 그림은 색으로 가려낸다. 월드의 색이 섞이지 않게 실명 효과로 화면을 검게 만든다.
		// 입자가 재는 자리를 덮지 않게 입자 설정을 "최소"로 두고, 이미 떠 있던 것(수명 최대 40틱)이 사라질 때까지 기다린다.
		ParticleStatus particles = context.computeOnClient(minecraft -> {
			ParticleStatus before = minecraft.options.particles().get();
			minecraft.options.particles().set(ParticleStatus.MINIMAL);
			return before;
		});
		server.runCommand("effect give @a minecraft:blindness 120 0 true");
		context.waitTicks(50);
		int[] first = inventorySlotArea(context, 0);
		int[] sixth = inventorySlotArea(context, 5);
		BufferedImage shown = readImage(context.takeScreenshot("inventory-hud"));
		int item = colorfulPixels(shown, first[0], first[1], first[2], first[2]);
		int blank = colorfulPixels(shown, sixth[0], sixth[1], sixth[2], sixth[2]);

		context.runOnClient(minecraft -> Modules.INVENTORY.setEnabled(false));
		context.waitTicks(3);
		BufferedImage hidden = readImage(context.takeScreenshot("inventory-hud-off"));
		int off = colorfulPixels(hidden, first[0], first[1], first[2], first[2]);

		// 편집 화면: 인벤토리가 비어 있어도 위치를 잡을 수 있게 예시 아이템(앞의 다섯 칸)이 보인다.
		server.runCommand("clear @a");
		context.waitTicks(5);
		context.runOnClient(minecraft -> {
			Modules.INVENTORY.setEnabled(true);
			// 채팅 검색칸도 켜져 있으면 배치 화면에 나와서 인벤토리 예시와 겹칠 수 있다. 이 검사 동안 끈다.
			Modules.CHAT_SEARCH.setEnabled(false);
		});
		check(!context.computeOnClient(Modules.INVENTORY::hasContent), "인벤토리를 비웠는데 인벤토리 HUD 가 표시됩니다");
		context.setScreen(() -> new HudEditScreen(null));
		context.waitTicks(3);
		check(context.computeOnClient(Modules.INVENTORY::hasContent), "편집 화면에서 빈 인벤토리 HUD 가 예시로 표시되지 않습니다");
		BufferedImage editing = readImage(context.takeScreenshot("inventory-hud-edit"));
		int sample = colorfulPixels(editing, first[0], first[1], first[2], first[2]) + brightPixels(editing, first[0], first[1], first[2], first[2]);
		int sampleBlank = colorfulPixels(editing, sixth[0], sixth[1], sixth[2], sixth[2]) + brightPixels(editing, sixth[0], sixth[1], sixth[2], sixth[2]);
		context.clickScreenButton("gui.done");
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		context.runOnClient(minecraft -> Modules.CHAT_SEARCH.setEnabled(true));
		check(!context.computeOnClient(Modules.INVENTORY::hasContent), "편집 화면을 닫았는데 빈 인벤토리 HUD 가 표시됩니다");

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 인벤토리 HUD 칸 자리의 색 있는 픽셀 — 0번 칸 {}, 5번 칸 {}, 끈 뒤 0번 칸 {} / 편집 화면의 밝거나 색 있는 픽셀 — 0번 칸 {}, 5번 칸 {}",
			item, blank, off, sample, sampleBlank);
		check(item >= first[2] * first[2] / 4, "인벤토리 HUD 의 0번 칸에 아이템이 그려지지 않았습니다: " + item + "픽셀");
		check(blank == 0, "비어 있는 5번 칸 자리에 그림이 있습니다: " + blank + "픽셀");
		check(off == 0, "인벤토리 HUD 를 껐는데 0번 칸 자리에 그림이 남아 있습니다: " + off + "픽셀");
		check(sample > 0, "편집 화면에 인벤토리 HUD 의 예시 아이템이 보이지 않습니다");
		check(sampleBlank == 0, "편집 화면에서 예시가 없는 5번 칸 자리에 그림이 있습니다: " + sampleBlank + "픽셀");

		// 켜짐 상태, 크기, 위치가 저장되고 다시 읽힌다.
		context.runOnClient(minecraft -> {
			Modules.INVENTORY.scale.set(1.5);
			Modules.INVENTORY.setPosition(minecraft, 100, 50, 400, 200);
			ConfigManager.save();

			Modules.INVENTORY.setEnabled(false);
			Modules.INVENTORY.scale.reset();
			Modules.INVENTORY.resetPosition();
			ConfigManager.load();
		});
		check(Modules.INVENTORY.isEnabled(), "저장한 인벤토리 HUD 켜짐 상태를 다시 읽지 못했습니다");
		check(exactly(Modules.INVENTORY.scale.get(), 1.5), "저장한 인벤토리 HUD 크기를 다시 읽지 못했습니다: " + Modules.INVENTORY.scale.get());
		int[] saved = context.computeOnClient(minecraft -> new int[] {Modules.INVENTORY.x(minecraft, 400), Modules.INVENTORY.y(minecraft, 200)});
		check(Math.abs(saved[0] - 100) <= 1 && Math.abs(saved[1] - 50) <= 1, "저장한 인벤토리 HUD 위치를 다시 읽지 못했습니다: " + saved[0] + ", " + saved[1]);

		// 인벤토리는 위에서 이미 비웠다. 나머지를 기본 상태로 되돌리고, 그 상태를 설정 파일에도 남긴다.
		context.runOnClient(minecraft -> {
			Modules.INVENTORY.scale.reset();
			Modules.INVENTORY.resetPosition();

			for (HudElement element : Modules.HUD) {
				element.setEnabled(defaultHudEnabled(element));
			}

			minecraft.options.particles().set(particles);
			ConfigManager.save();
		});
		server.runCommand("effect clear @a minecraft:blindness");
		context.waitTicks(40);
	}

	/**
	 * 체력바: 대상의 머리 위 기준점을 화면 좌표로 옮겨 HUD 단계에서 그린다.
	 * 그려진 자리는 렌더러가 알려 주는 값(lastDrawn)으로 찾고, 실제 그림은 그 자리의 스크린샷 픽셀 색으로 본다.
	 * 스크린샷은 찍을 때 한 프레임을 새로 그리므로, 찍은 직후의 lastDrawn 이 바로 그 그림에 그려진 자리다.
	 * 검사 처음에 세워 둔 주민을 쓴다. 플레이어는 블록 한가운데에서 남쪽을 보고 주민은 정확히 남쪽 3칸에 둔 채로 검사하고, 끝나면 둘 다 되돌린다.
	 */
	static void testHealthBar(ClientGameTestContext context, TestInput input, TestServerContext server) {
		// 기본값은 새로 만든 모듈에서 본다.
		HealthBarModule fresh = new HealthBarModule();
		check(!fresh.isEnabled() && fresh.target.is("players"), "체력바는 기본으로 꺼져 있고 대상은 플레이어여야 합니다");
		check(!Modules.HEALTH_BAR.isEnabled() && Modules.HEALTH_BAR.target.is("players"), "앞 검사가 체력바를 기본 상태가 아닌 채로 두고 끝났습니다");

		double[] playerHome = context.computeOnClient(minecraft -> new double[] {
			minecraft.player.getX(), minecraft.player.getY(), minecraft.player.getZ(), minecraft.player.getYRot(), minecraft.player.getXRot()
		});
		int villagerId = context.computeOnClient(minecraft -> nearestEntity(minecraft, Villager.class).getId());
		double[] villagerHome = context.computeOnClient(minecraft -> {
			Entity villager = minecraft.level.getEntity(villagerId);
			return new double[] {villager.getX(), villager.getY(), villager.getZ()};
		});
		server.runCommand("execute as @a at @s align xz run tp @s ~0.5 ~ ~0.5 0 5");
		villagerCommand(server, "tp %s ~ ~ ~3");

		// 앞의 전투 검사가 주민을 때려 두었으면 체력을 채워 놓고 시작한다 (이미 가득일 때 보내면 실패 문구만 서버 로그에 남는다).
		if (context.computeOnClient(minecraft -> entityHealth(minecraft, villagerId)) < 20.0F) {
			villagerCommand(server, "data merge entity %s {Health:20f}");
		}

		// 다른 HUD 와 알림을 치우고, 주민이 옮긴 자리에 다 올 때까지 기다린다.
		context.runOnClient(minecraft -> {
			minecraft.gui.toastManager().clear();
			Modules.HUD.forEach(element -> element.setEnabled(false));
		});
		context.waitTicks(10);
		check(context.computeOnClient(minecraft -> entityHealth(minecraft, villagerId)) == 20.0F, "주민의 체력을 채우지 못해 비교할 수 없습니다");

		// 꺼져 있으면 아무것도 그리지 않고, 켜도 대상이 플레이어인 동안에는 주민에게 뜨지 않는다.
		check(healthBars(context).isEmpty(), "체력바가 꺼져 있는데 그려졌습니다: " + healthBars(context));
		context.runOnClient(minecraft -> Modules.HEALTH_BAR.setEnabled(true));
		context.waitTicks(5);
		check(healthBar(context, villagerId) == null, "대상이 플레이어인데 주민에게 체력바가 떴습니다");

		// 대상을 생물로 바꾸면 주민에게 뜬다. 체력이 가득이라 바가 오른쪽 끝까지 초록이다.
		context.runOnClient(minecraft -> Modules.HEALTH_BAR.target.set("living"));
		context.waitTicks(5);
		BufferedImage fullShot = readImage(context.takeScreenshot("health-bar"));
		HealthBarRenderer.Drawn full = healthBar(context, villagerId);
		check(full != null, "대상을 생물로 바꿨는데 주민의 체력바가 그려지지 않았습니다");
		int[] fullFill = colorAt(context, fullShot, fillCenterX(full), barCenterY(full));
		int[] fullEnd = colorAt(context, fullShot, full.barRight() - 2, barCenterY(full));
		check(exactly(full.fill(), 1.0), "체력이 가득인데 채운 비율이 1 이 아닙니다: " + full.fill());
		check(isGreen(fullFill) && isGreen(fullEnd), "체력이 가득인 체력바가 초록이 아닙니다: 채운 쪽 가운데 " + Arrays.toString(fullFill) + ", 오른쪽 끝 " + Arrays.toString(fullEnd));

		checkHealthBarPlacement(context, input, server, villagerId);

		// 체력을 깎으면(20 → 4) 채운 폭이 줄고 빨강이 된다. 가득일 때 초록이던 오른쪽 끝은 빈 바탕이 된다.
		// 맞은 직후의 붉은 기가 가신 뒤에 찍는다.
		villagerCommand(server, "damage %s 16");
		context.waitTicks(20);
		BufferedImage lowShot = readImage(context.takeScreenshot("health-bar-low"));
		HealthBarRenderer.Drawn low = healthBar(context, villagerId);
		check(low != null, "체력을 깎은 주민의 체력바가 그려지지 않았습니다");
		int[] lowFill = colorAt(context, lowShot, fillCenterX(low), barCenterY(low));
		int[] lowEnd = colorAt(context, lowShot, low.barRight() - 2, barCenterY(low));
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 체력바 — 가득: {} 채운 쪽 {} 오른쪽 끝 {} / 깎은 뒤: {} 채운 쪽 {} 오른쪽 끝 {}",
			full, Arrays.toString(fullFill), Arrays.toString(fullEnd), low, Arrays.toString(lowFill), Arrays.toString(lowEnd));
		check(Math.abs(low.fill() - 0.2) <= 0.05, "체력이 4/20 인데 채운 비율이 0.2 가 아닙니다: " + low.fill());
		check(isRed(lowFill), "체력이 적은 체력바의 채운 쪽이 빨강이 아닙니다: " + Arrays.toString(lowFill));
		check(!isGreen(lowEnd) && !isRed(lowEnd), "체력이 적은데 바의 오른쪽 끝까지 채워져 있습니다: " + Arrays.toString(lowEnd));

		checkHealthBarOverTitle(context, server, villagerId);
		checkHealthBarVisibility(context, server, villagerId);
		checkHealthBarPlayer(context, server, villagerId);

		// 여기부터는 다시 생물이 대상이다.
		context.runOnClient(minecraft -> Modules.HEALTH_BAR.target.set("living"));
		context.waitTicks(5);
		check(healthBar(context, villagerId) != null, "대상을 다시 생물로 바꿨는데 주민의 체력바가 그려지지 않습니다");
		checkHealthBarSizeSettings(context, villagerId);
		checkHealthBarMount(context, server);

		// 모듈을 끄면 그리지 않는다. 끄기 직전에는 주민에게 떠 있다.
		check(healthBar(context, villagerId) != null, "모듈을 끄기 전인데 주민의 체력바가 그려지지 않습니다");
		context.runOnClient(minecraft -> Modules.HEALTH_BAR.setEnabled(false));
		context.waitTicks(3);
		check(healthBars(context).isEmpty(), "체력바를 껐는데 그려졌습니다: " + healthBars(context));

		// 주민의 체력과 자리, 플레이어의 자리와 고개, 설정, HUD 를 원래대로 돌려놓는다.
		villagerCommand(server, "data merge entity %s {Health:20f}");
		villagerCommand(server, String.format(Locale.ROOT, "tp %%s %.6f %.6f %.6f", villagerHome[0], villagerHome[1], villagerHome[2]));
		server.runCommand(String.format(Locale.ROOT, "tp @a %.6f %.6f %.6f %.3f %.3f", playerHome[0], playerHome[1], playerHome[2], playerHome[3], playerHome[4]));
		context.runOnClient(minecraft -> {
			Modules.HEALTH_BAR.resetSettings();

			for (HudElement element : Modules.HUD) {
				element.setEnabled(defaultHudEnabled(element));
			}
		});
		context.waitTicks(10);
	}

	/**
	 * 체력바가 머리 위 기준점에 놓이는지. 기대 좌표는 그리는 코드를 부르지 않고 카메라 방향과 시야각으로 따로 구한다.
	 * 배경을 끄면 전체 사각형의 위쪽이 곧 이름 줄의 위쪽(기준점)이다. 줌으로 시야각이 바뀐 상태에서도 한 번 더 본다.
	 */
	static void checkHealthBarPlacement(ClientGameTestContext context, TestInput input, TestServerContext server, int villagerId) {
		check(Modules.HEALTH_BAR.showName.get(), "체력바의 이름 줄은 기본으로 켜져 있어야 합니다");
		context.runOnClient(minecraft -> Modules.HEALTH_BAR.background.set(false));
		context.waitTicks(3);
		double middle = context.computeOnClient(minecraft -> minecraft.getWindow().getGuiScaledWidth()) / 2.0;
		double[] expected = expectedHealthBarPoint(context, villagerId, 1.0, 0.0);
		HealthBarRenderer.Drawn plain = healthBar(context, villagerId);
		check(plain != null, "배경을 끈 체력바가 그려지지 않았습니다");

		// 줌을 하면 보이는 범위가 좁아진다. 줌을 해도 기준점이 화면 안에 남도록 고개를 기준점보다 3도 아래까지 든다.
		double elevation = context.computeOnClient(minecraft -> {
			Entity villager = minecraft.level.getEntity(villagerId);
			Vec3 offset = villager.position().add(0.0, villager.getBbHeight() + 0.5, 0.0).subtract(minecraft.gameRenderer.mainCamera().position());
			return Math.toDegrees(Math.atan2(offset.y, offset.horizontalDistance()));
		});
		turnPlayer(context, server, 0.0, 3.0 - elevation);
		HealthBarRenderer.Drawn before = healthBar(context, villagerId);
		boolean smooth = Modules.ZOOM.smooth.get();
		context.runOnClient(minecraft -> Modules.ZOOM.smooth.set(false));
		input.holdKey(CafeteriaClient.zoomKey);
		context.waitTicks(5);
		double factor = zoomFactor(context);
		double[] zoomedExpected = expectedHealthBarPoint(context, villagerId, factor, 0.0);
		HealthBarRenderer.Drawn zoomed = healthBar(context, villagerId);
		input.releaseKey(CafeteriaClient.zoomKey);
		context.waitTicks(5);
		context.runOnClient(minecraft -> {
			Modules.ZOOM.smooth.set(smooth);
			Modules.HEALTH_BAR.background.reset();
		});
		turnPlayer(context, server, 0.0, 5.0);

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 체력바 자리 — 따로 계산한 기준점 {} / 그려진 것 {} — 줌 {}배: 따로 계산한 기준점 {} / 줌 전 {} / 줌 뒤 {}",
			Arrays.toString(expected), plain, factor, Arrays.toString(zoomedExpected), before, zoomed);
		// 주민이 정면(x 좌표가 같음)에 있으므로 기준점은 화면 가로 한가운데다.
		check(Math.abs(expected[0] - middle) <= 1, "정면에 있는 주민의 기준점을 따로 계산했는데 화면 가운데가 아닙니다: " + Arrays.toString(expected));
		check(Math.abs(centerX(plain) - middle) <= 2, "정면에 있는 주민의 체력바가 화면 가운데에 있지 않습니다: " + plain);
		check(Math.abs(centerX(plain) - expected[0]) <= 2 && Math.abs(plain.top() - expected[1]) <= 3,
			"체력바가 따로 계산한 기준점에 있지 않습니다: " + plain + " / 기대 " + Arrays.toString(expected));
		check(near(factor, Modules.ZOOM.factor.get()), "줌이 걸리지 않아 비교할 수 없습니다: " + factor);
		check(before != null && zoomed != null, "고개를 든 뒤 체력바가 그려지지 않았습니다: 줌 전 " + before + ", 줌 뒤 " + zoomed);
		check(Math.abs(centerX(zoomed) - zoomedExpected[0]) <= 2 && Math.abs(zoomed.top() - zoomedExpected[1]) <= 3,
			"줌한 화면에서 체력바가 따로 계산한 기준점에 있지 않습니다: " + zoomed + " / 기대 " + Arrays.toString(zoomedExpected));
		check(Math.abs(zoomed.top() - before.top()) > 10, "줌을 해도 체력바의 자리가 그대로입니다: " + before.top() + " → " + zoomed.top());
	}

	/**
	 * 대상이 플레이어일 때: 클라이언트에만 있는 가짜 플레이어를 세워서 체력 비율, 흡수 체력 줄, 방어도, 웅크린 상대의 32칸 제한을 확인한다.
	 * 서버는 이 플레이어를 모른다. 어떻게 끝나든 지워서 뒤 검사에 남지 않게 한다.
	 */
	static void checkHealthBarPlayer(ClientGameTestContext context, TestServerContext server, int villagerId) {
		context.runOnClient(minecraft -> Modules.HEALTH_BAR.target.set("players"));
		int fakeId = context.computeOnClient(minecraft -> {
			RemotePlayer fake = new RemotePlayer(minecraft.level, new GameProfile(UUID.randomUUID(), "Tester"));
			// 26.3 은 엔티티 번호를 서버만 매긴다: 클라이언트에서 만든 엔티티는 번호가 0(아직 없음)이라 addEntity 에서 실패한다.
			// 서버가 매기는 번호는 1 부터 올라가므로, 서버가 모르는 이 플레이어에게는 겹칠 수 없는 음수를 준다.
			fake.setId(-1);
			// 정면 4칸, 주민과 겹치지 않게 옆(서쪽)으로 1칸.
			fake.snapTo(minecraft.player.getX() - 1.0, minecraft.player.getY(), minecraft.player.getZ() + 4.0);
			fake.setHealth(10.0F);
			// 흡수 체력은 최대 흡수 체력까지만 들어가는데 그 기본값이 0 이다. 바닐라에서는 흡수 효과가 이 값을 올린다.
			fake.getAttribute(Attributes.MAX_ABSORPTION).setBaseValue(4.0);
			fake.setAbsorptionAmount(4.0F);
			fake.getAttribute(Attributes.ARMOR).setBaseValue(12.0);
			minecraft.level.addEntity(fake);
			return fake.getId();
		});

		try {
			context.waitTicks(5);
			BufferedImage shown = readImage(context.takeScreenshot("health-bar-player"));
			HealthBarRenderer.Drawn bar = healthBar(context, fakeId);
			check(bar != null, "대상이 플레이어인데 가짜 플레이어에게 체력바가 뜨지 않습니다");
			check(healthBar(context, villagerId) == null, "대상이 플레이어인데 주민에게 체력바가 떴습니다");
			check(Math.abs(bar.fill() - 0.5) <= 0.05, "체력이 10/20 인데 채운 비율이 0.5 가 아닙니다: " + bar.fill());
			// 흡수 체력 줄은 바 맨 위의 한 줄(바 높이의 5분의 1)이다. 그 줄의 가운데와, 같은 가로 자리에서 바 가운데(체력을 채운 색)를 비교한다.
			// 체력이 절반이면 채운 색도 노랑 계열이라 색 이름만으로는 가릴 수 없다. 흡수 줄이 더 밝고 파랑이 더 많다 (255, 210, 74 / 230, 194, 41).
			double line = (bar.barBottom() - bar.barTop()) / 5.0;
			int[] absorption = colorAt(context, shown, bar.barLeft() + 2, bar.barTop() + line / 2);
			int[] filled = colorAt(context, shown, bar.barLeft() + 2, barCenterY(bar));
			float withArmor = bar.right() - bar.left();
			context.runOnClient(minecraft -> Modules.HEALTH_BAR.showArmor.set(false));
			context.waitTicks(3);
			float withoutArmor = healthBarWidth(context, fakeId);
			context.runOnClient(minecraft -> Modules.HEALTH_BAR.showArmor.reset());
			CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 플레이어의 체력바 — {} 흡수 체력 줄 {} 그 아래 채운 쪽 {} / 전체 폭: 방어도 켬 {}, 끔 {}",
				bar, Arrays.toString(absorption), Arrays.toString(filled), withArmor, withoutArmor);
			check(absorption[0] > 180 && absorption[1] > 180 && absorption[2] < 140, "흡수 체력 줄이 노랑이 아닙니다: " + Arrays.toString(absorption));
			check(absorption[2] >= filled[2] + 20, "흡수 체력 줄이 그 아래의 채운 색과 구별되지 않습니다: " + Arrays.toString(absorption) + " / " + Arrays.toString(filled));
			check(withoutArmor < withArmor - 1, "방어도를 꺼도 플레이어 체력바의 전체 폭이 줄지 않습니다: " + withArmor + " → " + withoutArmor);

			checkHealthBarOverlap(context, villagerId, fakeId);

			// 웅크린 상대: 바닐라가 이름표를 숨기는 32칸 밖에서는 표시 거리가 더 길어도 띄우지 않는다.
			// 앞 20칸, 위 30칸의 공중에 둔다 (카메라에서 약 35칸). 평지 월드라 사이에 블록이 없다.
			context.runOnClient(minecraft -> {
				Modules.HEALTH_BAR.distance.set(64.0);
				minecraft.level.getEntity(fakeId).snapTo(minecraft.player.getX(), minecraft.player.getY() + 30.0, minecraft.player.getZ() + 20.0);
			});
			context.waitTicks(5);
			// 고개를 들지 않은 동안 이 플레이어는 화면 위쪽 밖에 있다. 보이지 않으므로 그리지 않고, 올려다보면 그린다.
			HealthBarRenderer.Drawn offScreen = healthBar(context, fakeId);
			turnPlayer(context, server, 0.0, -55.0);
			boolean high = healthBar(context, fakeId) != null;
			context.runOnClient(minecraft -> minecraft.level.getEntity(fakeId).setShiftKeyDown(true));
			context.waitTicks(5);
			boolean sneaking = healthBar(context, fakeId) != null;
			context.runOnClient(minecraft -> minecraft.level.getEntity(fakeId).setShiftKeyDown(false));
			context.waitTicks(5);
			boolean standing = healthBar(context, fakeId) != null;
			turnPlayer(context, server, 0.0, 5.0);
			check(offScreen == null, "화면 위쪽 밖에 있는 플레이어의 체력바가 그려졌습니다: " + offScreen);
			check(high, "표시 거리 64칸 안(약 35칸)에 서 있는 플레이어에게 체력바가 뜨지 않습니다");
			check(!sneaking, "32칸 밖에서 웅크린 플레이어에게 체력바가 떴습니다");
			check(standing, "다시 일어선 플레이어에게 체력바가 뜨지 않습니다");
		} finally {
			context.runOnClient(minecraft -> {
				minecraft.level.removeEntity(fakeId, Entity.RemovalReason.DISCARDED);
				Modules.HEALTH_BAR.distance.reset();
				Modules.HEALTH_BAR.showArmor.reset();
			});
		}

		context.waitTicks(3);
		check(context.computeOnClient(minecraft -> minecraft.level.getEntity(fakeId)) == null, "가짜 플레이어가 지워지지 않았습니다");
	}

	/**
	 * 겹친 체력바: 가까운 것이 먼 것의 글자까지 덮어야 한다. 가짜 플레이어를 주민(3칸 앞)과 나 사이 1.5칸 앞에 세우면 그 바가 주민의 이름 줄 위에 놓인다.
	 * 26.3 의 GUI 는 깊이 검사가 없고 나중에 그린 것이 겹치는 앞의 것보다 위에 온다. 그래서 체력바를 먼 것부터 그려야 하고, 순서가 틀리면 먼 쪽의 흰 글자가 가까운 쪽의 바 위에 보인다.
	 * (1.21.4 는 깊이로 겹침을 정해서, 두 체력바가 같은 깊이를 쓰게 만든 장면을 대조로 찍었다. 26.3 에는 깊이가 없으므로 그 대신 그린 순서를 직접 본다.)
	 * 가까운 쪽의 바 사각형은 불투명한 어두운 바탕과 채움 색뿐이라, 제대로 덮였으면 그 안에 흰 픽셀이 없다.
	 * 주민에게는 바닐라 이름표가 없으므로, 그 자리에서 보이는 흰 글자는 우리가 그린 주민의 체력바뿐이다.
	 * 같은 사각형을 먼 쪽만 그린 장면과 비교한다 (그 자리에 먼 쪽의 흰 글자가 있어야 덮였는지 잴 수 있다). 들어올 때와 나갈 때 대상은 플레이어다.
	 */
	static void checkHealthBarOverlap(ClientGameTestContext context, int villagerId, int fakeId) {
		context.runOnClient(minecraft -> {
			minecraft.level.getEntity(fakeId).snapTo(minecraft.player.getX(), minecraft.player.getY(), minecraft.player.getZ() + 1.5);
			Modules.HEALTH_BAR.target.set("living");
		});
		context.waitTicks(5);
		BufferedImage both = readImage(context.takeScreenshot("health-bar-overlap"));
		List<HealthBarRenderer.Drawn> order = healthBars(context);
		HealthBarRenderer.Drawn near = healthBar(context, fakeId);
		HealthBarRenderer.Drawn far = healthBar(context, villagerId);
		int nearIndex = order.indexOf(near);
		int farIndex = order.indexOf(far);

		// 대조: 가까운 쪽을 등 뒤로 치우면 먼 쪽(주민)만 남는다. 같은 자리에 먼 쪽의 흰 글자가 실제로 있는지 본다.
		context.runOnClient(minecraft -> minecraft.level.getEntity(fakeId).snapTo(minecraft.player.getX(), minecraft.player.getY(), minecraft.player.getZ() - 3.0));
		context.waitTicks(5);
		BufferedImage farOnly = readImage(context.takeScreenshot("health-bar-overlap-far-only"));
		List<HealthBarRenderer.Drawn> remaining = healthBars(context);
		context.runOnClient(minecraft -> Modules.HEALTH_BAR.target.set("players"));
		check(near != null && far != null, "겹쳐 세운 플레이어와 주민의 체력바가 둘 다 그려지지 않았습니다: 플레이어 " + near + ", 주민 " + far);

		// 가까운 쪽의 바 사각형에서 가장자리 1픽셀을 뺀 안쪽 (GUI 좌표: x, y, 너비, 높이).
		int left = Mth.ceil(near.barLeft() + 1);
		int top = Mth.ceil(near.barTop() + 1);
		int[] inside = {left, top, Mth.floor(near.barRight() - 1) - left, Mth.floor(near.barBottom() - 1) - top};
		int uncovered = whitePixels(context, farOnly, inside);
		int covered = whitePixels(context, both, inside);
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 겹친 체력바 — 가까운 것 {} (그린 차례 {}) / 먼 것 {} (그린 차례 {}) / 가까운 바 사각형 안쪽 {} 의 흰 픽셀: 먼 것만 그렸을 때 {}, 둘 다 그렸을 때 {} / 등 뒤로 옮긴 뒤 그린 체력바 {}개",
			near, nearIndex, far, farIndex, Arrays.toString(inside), uncovered, covered, remaining.size());
		check(remaining.stream().noneMatch(drawn -> drawn.entityId() == fakeId),
			"등 뒤로 옮긴 플레이어의 체력바가 아직 그려져서 비교할 수 없습니다: " + remaining.size() + "개");
		check(uncovered >= 50, "먼 체력바의 글자가 가까운 체력바의 바 자리에 걸치지 않아 비교할 수 없습니다: 흰 픽셀 " + uncovered + "개");
		check(farIndex >= 0 && nearIndex > farIndex, "가까운 체력바가 먼 체력바보다 먼저 그려졌습니다 (26.3 의 GUI 는 나중에 그린 것이 위에 옵니다): 가까운 것 " + nearIndex + "번째, 먼 것 " + farIndex + "번째");
		check(covered == 0, "먼 체력바의 글자가 가까운 체력바의 바를 뚫고 보입니다: 흰 픽셀 " + covered + "개");
	}

	/**
	 * 내가 탄 엔티티에는 띄우지 않는다. 기준점이 카메라 바로 아래에 놓여서, 띄우면 화면을 덮을 만큼 크게 그려진다.
	 * 돼지를 새로 소환해서 타고 똑바로 내려다본다. 그러면 기준점이 카메라 바로 앞 0.5칸이다. 그만큼 가까우면 타지 않았어도 그리지 않으므로,
	 * 높이 조정으로 1칸 더 내려 1.5칸 앞에 둔다. 타고 있다는 것 말고는 그리지 않을 이유가 없다.
	 * 끝나면 돼지를 없앤다.
	 */
	static void checkHealthBarMount(ClientGameTestContext context, TestServerContext server) {
		String pig = "@e[type=minecraft:pig,tag=cafeteria_mount,limit=1]";
		double[] home = context.computeOnClient(minecraft -> new double[] {minecraft.player.getX(), minecraft.player.getY(), minecraft.player.getZ()});
		// 앞 오른쪽 가까이에 세운다. 검사 처음에 세워 둔 돼지보다 가까워서 "가장 가까운 돼지"가 이 돼지다. 없앨 때 고기를 떨어뜨리지 않게 해 둔다.
		server.runCommand("execute as @a at @s run summon minecraft:pig ~-2 ~ ~2 {NoAI:1b,Silent:1b,DeathLootTable:\"minecraft:empty\",Tags:[\"cafeteria_mount\"]}");
		context.waitTicks(10);
		int pigId = context.computeOnClient(minecraft -> nearestEntity(minecraft, Pig.class).getId());
		boolean before = healthBar(context, pigId) != null;

		// 탄 채로 tp 하면 내려지므로 고개는 rotate 로 돌린다.
		server.runCommand("execute as @a run ride @s mount " + pig);
		server.runCommand("execute as @a run rotate @s 0 90");
		context.runOnClient(minecraft -> Modules.HEALTH_BAR.offset.set(-1.0));
		context.waitTicks(10);
		boolean riding = context.computeOnClient(minecraft -> minecraft.player.getVehicle() != null && minecraft.player.getVehicle().getId() == pigId);
		double depth = expectedHealthBarPoint(context, pigId, 1.0, -1.0)[2];
		HealthBarRenderer.Drawn mounted = healthBar(context, pigId);
		context.runOnClient(minecraft -> Modules.HEALTH_BAR.offset.reset());

		server.runCommand("execute as @a run ride @s dismount");
		server.runCommand(String.format(Locale.ROOT, "tp @a %.6f %.6f %.6f 0 5", home[0], home[1], home[2]));
		context.waitTicks(10);
		boolean after = healthBar(context, pigId) != null;

		// 돼지는 보이지 않는 곳(월드 아래)으로 옮긴 뒤 없앤다. 쓰러지는 모습과 연기 입자가 화면에 남지 않는다.
		server.runCommand("execute as " + pig + " at @s run tp @s ~ -200 ~");
		server.runCommand("kill " + pig);
		context.waitTicks(30);

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 탄 돼지의 체력바 — 타기 전 {}, 탄 채로 내려다볼 때 {} (기준점까지 카메라 앞으로 {}칸), 내린 뒤 {}", before, mounted, depth, after);
		check(before, "소환한 돼지에게 체력바가 뜨지 않아 비교할 수 없습니다");
		check(riding, "돼지에 타지 못해 비교할 수 없습니다");
		check(depth > 1.0, "탄 돼지의 기준점이 카메라 앞 1칸보다 멀리 있지 않아 비교할 수 없습니다: " + depth);
		check(mounted == null, "내가 탄 돼지에게 체력바가 그려졌습니다: " + mounted);
		check(after, "돼지에서 내렸는데 체력바가 다시 뜨지 않습니다");
		check(context.computeOnClient(minecraft -> minecraft.level.getEntity(pigId)) == null, "검사에 쓴 돼지가 지워지지 않았습니다");
	}

	/**
	 * 배치 화면은 메뉴 키를 뗄 때 닫힌다. 오른쪽 Shift 가 메뉴 키이면서 "맞춤"과 "10칸씩"의 Shift 이기도 하기 때문이다.
	 * 메뉴를 연 그 누름을 떼는 것, 누르고 있는 동안 되풀이해서 오는 입력(Windows), 누른 채 끌거나 방향키로 옮긴 것으로는 닫히지 않는다.
	 */
	static void testMenuKeyInHudEditor(ClientGameTestContext context, TestInput input) {
		input.holdKey(CafeteriaClient.menuKey);
		context.waitForScreen(HudEditScreen.class);
		repeatMenuKey(context);
		input.releaseKey(CafeteriaClient.menuKey);
		context.waitTick();
		check(onScreen(context, HudEditScreen.class), "메뉴를 연 키를 떼었더니 배치 화면이 닫혔습니다");

		// 오른쪽 Shift 를 누른 채 방향키: 10칸씩 움직이고, 떼어도 닫히지 않는다.
		int[] box = elementBox(context, Modules.FPS);
		clickAt(context, box[0] + 3, box[1] + 3);
		input.holdKey(CafeteriaClient.menuKey);
		check(onScreen(context, HudEditScreen.class), "배치 화면에서 메뉴 키를 누르자마자 닫혔습니다. Shift+방향키를 쓸 수 없습니다");
		int[] before = position(context, Modules.FPS);
		pressKeyWithModifiers(context, InputConstants.KEY_DOWN);
		int[] after = position(context, Modules.FPS);
		check(after[1] == before[1] + 10, "오른쪽 Shift 를 누른 채 방향키로 10칸 움직이지 않습니다: " + Arrays.toString(before) + " → " + Arrays.toString(after));
		repeatMenuKey(context);
		input.releaseKey(CafeteriaClient.menuKey);
		context.waitTick();
		check(onScreen(context, HudEditScreen.class), "오른쪽 Shift 를 누른 채 방향키로 옮기고 떼었더니 배치 화면이 닫혔습니다");

		// 오른쪽 Shift 를 누른 채 끌기.
		int[] grab = elementBox(context, Modules.FPS);
		input.holdKey(CafeteriaClient.menuKey);
		dragAt(context, grab[0] + 3, grab[1] + 3, 30, 30);
		repeatMenuKey(context);
		input.releaseKey(CafeteriaClient.menuKey);
		context.waitTick();
		check(onScreen(context, HudEditScreen.class), "오른쪽 Shift 를 누른 채 끌고 떼었더니 배치 화면이 닫혔습니다");

		// 아무것도 하지 않고 눌렀다 떼면 닫힌다.
		input.holdKey(CafeteriaClient.menuKey);
		context.waitTick();
		check(onScreen(context, HudEditScreen.class), "메뉴 키를 떼기도 전에 배치 화면이 닫혔습니다");
		input.releaseKey(CafeteriaClient.menuKey);
		context.waitTick();
		check(inGame(context), "배치 화면에서 메뉴 키를 눌렀다 떼었는데 닫히지 않습니다");
		context.runOnClient(minecraft -> {
			Modules.FPS.resetPosition();
			ConfigManager.save();
		});
	}
}
