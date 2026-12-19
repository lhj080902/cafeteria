package io.github.lhj080902.cafeteria.test;

import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.compat.Canvas;
import io.github.lhj080902.cafeteria.config.ConfigManager;
import io.github.lhj080902.cafeteria.gui.HudEditScreen;
import io.github.lhj080902.cafeteria.hud.HudElement;
import io.github.lhj080902.cafeteria.render.HealthBarRenderer;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;
import java.util.Arrays;
import java.util.Set;

import static io.github.lhj080902.cafeteria.test.Checks.*;
import static io.github.lhj080902.cafeteria.test.HudTests.*;
import static io.github.lhj080902.cafeteria.test.Inputs.*;
import static io.github.lhj080902.cafeteria.test.PairHelpers.*;
import static io.github.lhj080902.cafeteria.test.ScreenTests.*;
import static io.github.lhj080902.cafeteria.test.WorldTests.*;

/**
 * 1.20.1 과 1.21.4 가 함께 쓰는 게임 테스트: HUD 배치 화면 (고르기, 크기 손잡이, 점수판 자리, 메뉴 키)과 체력바 자리.
 * 네 판이 같은 것은 shared 의 HudTests 에, 26.x 는 shared-26 의 같은 이름 클래스에 있다.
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

			Modules.FPS.setPosition(minecraft, 100, 100, minecraft.screen.width, minecraft.screen.height);
			Modules.CPS.setPosition(minecraft, 100, 120, minecraft.screen.width, minecraft.screen.height);
			Modules.PING.setPosition(minecraft, 300, 150, minecraft.screen.width, minecraft.screen.height);
		});

		// 1) 빈 곳에서 끌면 박스가 그려지고, 박스에 닿은 요소(FPS, CPS)만 선택된다.
		context.runOnClient(minecraft -> {
			minecraft.screen.mouseClicked(90, 90, 0);
			minecraft.screen.mouseDragged(160, 135, 0, 0, 0);
		});
		context.takeScreenshot("hud-edit-box-select");
		context.runOnClient(minecraft -> minecraft.screen.mouseReleased(160, 135, 0));
		check(selection(context).equals(Set.of(Modules.FPS, Modules.CPS)), "박스 선택 결과가 다릅니다: " + names(selection(context)));

		// 2) 선택한 것 중 하나를 끌면 함께 움직이고, 선택하지 않은 요소는 그대로 있다.
		context.runOnClient(minecraft -> {
			minecraft.screen.mouseClicked(103, 103, 0);
			minecraft.screen.mouseDragged(133, 123, 0, 0, 0);
			minecraft.screen.mouseReleased(133, 123, 0);
		});
		int[] fps = position(context, Modules.FPS);
		int[] cps = position(context, Modules.CPS);
		int[] ping = position(context, Modules.PING);
		check(fps[0] == 130 && fps[1] == 120 && cps[0] == 130 && cps[1] == 140, "선택한 요소들이 함께 움직이지 않았습니다: FPS " + fps[0] + "," + fps[1] + " CPS " + cps[0] + "," + cps[1]);
		check(ping[0] == 300 && ping[1] == 150, "선택하지 않은 요소가 움직였습니다: " + ping[0] + ", " + ping[1]);
		check(selection(context).size() == 2, "함께 끈 뒤에 선택이 풀렸습니다");
		context.takeScreenshot("hud-edit-group-moved");

		// 3) 방향키도 선택한 요소 전부를 옮긴다.
		//    FPS 상자의 폭은 글자의 자릿수를 따라 바뀌고 그려지는 x 도 따라 움직이므로 (testHudEditor 2), checkArrowMove 처럼 누르기 직전과 직후의 자리를
		//    틱을 보내지 않고 잰다 (pressKey 는 떼고 나서 한 틱을 보내므로 holdKey·releaseKey 로 누른다). FPS 가 그대로면 둘 다 130 → 131 이다.
		int fpsBefore = position(context, Modules.FPS)[0];
		int cpsBefore = position(context, Modules.CPS)[0];
		input.holdKey(GLFW.GLFW_KEY_RIGHT);
		input.releaseKey(GLFW.GLFW_KEY_RIGHT);
		int fpsAfter = position(context, Modules.FPS)[0];
		int cpsAfter = position(context, Modules.CPS)[0];
		check(fpsAfter == fpsBefore + 1 && cpsAfter == cpsBefore + 1,
			"방향키가 선택한 요소 전부를 옮기지 않았습니다: FPS " + fpsBefore + " → " + fpsAfter + ", CPS " + cpsBefore + " → " + cpsAfter);

		// 4) 화면 밖으로 끌어도 묶음의 간격이 유지된 채 화면 안에 머문다.
		context.runOnClient(minecraft -> {
			minecraft.screen.mouseClicked(134, 123, 0);
			minecraft.screen.mouseDragged(-900, -900, 0, 0, 0);
			minecraft.screen.mouseReleased(-900, -900, 0);
		});
		fps = position(context, Modules.FPS);
		cps = position(context, Modules.CPS);
		check(fps[0] == 0 && fps[1] == 0 && cps[0] == 0 && cps[1] == 20, "묶음을 화면 밖으로 끌었을 때 간격이 깨졌습니다: FPS " + fps[0] + "," + fps[1] + " CPS " + cps[0] + "," + cps[1]);

		// 5) Ctrl+클릭: 선택에 추가하고, 다시 누르면 뺀다.
		input.holdControl();
		context.runOnClient(minecraft -> {
			minecraft.screen.mouseClicked(303, 153, 0);
			minecraft.screen.mouseReleased(303, 153, 0);
		});
		check(selection(context).equals(Set.of(Modules.FPS, Modules.CPS, Modules.PING)), "Ctrl+클릭으로 선택에 추가되지 않았습니다: " + names(selection(context)));
		context.runOnClient(minecraft -> {
			minecraft.screen.mouseClicked(3, 23, 0);
			minecraft.screen.mouseReleased(3, 23, 0);
		});
		input.releaseControl();
		check(selection(context).equals(Set.of(Modules.FPS, Modules.PING)), "Ctrl+클릭으로 선택에서 빠지지 않았습니다: " + names(selection(context)));

		// 6) 여러 개 선택한 상태에서 그중 하나를 끌지 않고 누르면 그것만 선택된다.
		context.runOnClient(minecraft -> {
			minecraft.screen.mouseClicked(303, 153, 0);
			minecraft.screen.mouseReleased(303, 153, 0);
		});
		check(selection(context).equals(Set.of(Modules.PING)), "하나만 눌렀는데 선택이 줄지 않았습니다: " + names(selection(context)));

		// 7) 빈 곳을 누르면 선택이 풀리고, Ctrl+A 는 전부 선택한다.
		context.runOnClient(minecraft -> {
			minecraft.screen.mouseClicked(200, 200, 0);
			minecraft.screen.mouseReleased(200, 200, 0);
		});
		check(selection(context).isEmpty(), "빈 곳을 눌렀는데 선택이 남아 있습니다: " + names(selection(context)));
		input.holdControl();
		input.pressKey(GLFW.GLFW_KEY_A);
		input.releaseControl();
		check(selection(context).size() == 3, "Ctrl+A 로 전부 선택되지 않았습니다: " + names(selection(context)));
		context.takeScreenshot("hud-edit-select-all");

		clickResetAll(context);
		context.clickScreenButton("gui.done");
		context.waitFor(minecraft -> minecraft.screen == null);
		// 기본 상태로 되돌린다.
		context.runOnClient(minecraft -> {
			for (HudElement element : Modules.HUD) {
				element.setEnabled(defaultHudEnabled(element));
			}

			Modules.CHAT_SEARCH.setEnabled(true);
		});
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

			Modules.FPS.setPosition(minecraft, 100, 100, minecraft.screen.width, minecraft.screen.height);
			Modules.CPS.setPosition(minecraft, 300, 150, minecraft.screen.width, minecraft.screen.height);
		});
		int screenWidth = context.computeOnClient(minecraft -> minecraft.screen.width);
		int screenHeight = context.computeOnClient(minecraft -> minecraft.screen.height);
		int w = context.computeOnClient(Modules.FPS::width);
		int h = context.computeOnClient(Modules.FPS::height);

		// 1) 오른쪽 아래 손잡이를 1.37배 자리로 끈다: 배율이 1% 단위로 따라오고 왼쪽 위는 제자리.
		context.runOnClient(minecraft -> {
			minecraft.screen.mouseClicked(100 + w, 100 + h, 0);
			minecraft.screen.mouseDragged(100 + w * 1.37, 100 + h * 1.37, 0, 0, 0);
		});
		check(context.computeOnClient(minecraft -> ((HudEditScreen) minecraft.screen).isResizing()), "손잡이를 끄는 중인데 크기 조절 상태가 아닙니다");
		context.takeScreenshot("hud-edit-resize-handle");
		context.runOnClient(minecraft -> minecraft.screen.mouseReleased(100 + w * 1.37, 100 + h * 1.37, 0));
		check(!context.computeOnClient(minecraft -> ((HudEditScreen) minecraft.screen).isResizing()), "손잡이를 놓았는데 크기 조절 상태가 남았습니다");
		double grown = Modules.FPS.scale.get();
		check(Math.abs(grown - 1.37) < 0.011, "꼭짓점을 끈 만큼 커지지 않았습니다: " + grown);
		check(Math.abs(grown * 100 - Math.round(grown * 100)) < 1.0e-6, "크기가 1% 단위가 아닙니다: " + grown);
		int[] grownAt = position(context, Modules.FPS);
		check(grownAt[0] == 100 && grownAt[1] == 100, "오른쪽 아래를 끌었는데 왼쪽 위가 움직였습니다: " + grownAt[0] + ", " + grownAt[1]);

		// 2) 왼쪽 위 손잡이를 안쪽으로 끈다: 작아지고 오른쪽 아래는 제자리.
		int right = 100 + context.computeOnClient(Modules.FPS::width);
		int bottom = 100 + context.computeOnClient(Modules.FPS::height);
		context.runOnClient(minecraft -> {
			minecraft.screen.mouseClicked(100, 100, 0);
			minecraft.screen.mouseDragged(100 + w * 0.2, 100 + h * 0.2, 0, 0, 0);
			minecraft.screen.mouseReleased(100 + w * 0.2, 100 + h * 0.2, 0);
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
			minecraft.screen.mouseClicked(shrunkRight, shrunkBottom, 0);
			minecraft.screen.mouseDragged(9999, 9999, 0, 0, 0);
			minecraft.screen.mouseReleased(9999, 9999, 0);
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
			minecraft.screen.mouseClicked(largestAt[0] + largestWidth, largestAt[1] + largestHeight, 0);
			minecraft.screen.mouseDragged(-500, -500, 0, 0, 0);
			minecraft.screen.mouseReleased(-500, -500, 0);
		});
		check(exactly(Modules.FPS.scale.get(), 0.5), "끝까지 줄였는데 최소 크기가 아닙니다: " + Modules.FPS.scale.get());

		// 4) 손잡이가 아닌 가운데를 끌면 예전처럼 이동하고 크기는 그대로다.
		context.runOnClient(minecraft -> {
			Modules.FPS.scale.reset();
			Modules.FPS.setPosition(minecraft, 100, 100, minecraft.screen.width, minecraft.screen.height);
			minecraft.screen.mouseClicked(100 + w / 2.0, 100 + h / 2.0, 0);
			minecraft.screen.mouseDragged(130 + w / 2.0, 120 + h / 2.0, 0, 0, 0);
			minecraft.screen.mouseReleased(130 + w / 2.0, 120 + h / 2.0, 0);
		});
		int[] dragged = position(context, Modules.FPS);
		check(dragged[0] == 130 && dragged[1] == 120, "가운데를 끌었는데 이동하지 않았습니다: " + dragged[0] + ", " + dragged[1]);
		check(exactly(Modules.FPS.scale.get(), 1.0), "가운데를 끌었는데 크기가 바뀌었습니다: " + Modules.FPS.scale.get());

		// 5) 여러 개를 선택한 상태에서 손잡이를 끌면 잡은 요소만 바뀌고 선택은 그대로다.
		context.runOnClient(minecraft -> {
			minecraft.screen.mouseClicked(90, 90, 0);
			minecraft.screen.mouseDragged(380, 200, 0, 0, 0);
			minecraft.screen.mouseReleased(380, 200, 0);
		});
		check(selection(context).equals(Set.of(Modules.FPS, Modules.CPS)), "박스 선택 결과가 다릅니다: " + names(selection(context)));
		context.runOnClient(minecraft -> {
			minecraft.screen.mouseClicked(130 + w, 120 + h, 0);
			minecraft.screen.mouseDragged(130 + w * 1.5, 120 + h * 1.5, 0, 0, 0);
			minecraft.screen.mouseReleased(130 + w * 1.5, 120 + h * 1.5, 0);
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
		context.waitFor(minecraft -> minecraft.screen == null);
		// 기본 상태로 되돌린다.
		context.runOnClient(minecraft -> {
			for (HudElement element : Modules.HUD) {
				element.setEnabled(defaultHudEnabled(element));
			}
		});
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
			minecraft.screen.mouseClicked(before[0], before[1] + before[3], 0);
			minecraft.screen.mouseDragged(before[0] - before[2] * 0.3, before[1] + before[3] * 1.3, 0, 0, 0);
			minecraft.screen.mouseReleased(before[0] - before[2] * 0.3, before[1] + before[3] * 1.3, 0);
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
		context.waitFor(minecraft -> minecraft.screen == null);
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
			net.minecraft.client.gui.GuiGraphics graphics = new net.minecraft.client.gui.GuiGraphics(minecraft, minecraft.renderBuffers().bufferSource());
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
				graphics.pose().popPose();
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
			Vec3 offset = villager.position().add(0.0, villager.getBbHeight() + 0.5, 0.0).subtract(minecraft.gameRenderer.getMainCamera().getPosition());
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
		input.holdKey(GLFW.GLFW_KEY_DOWN);
		input.releaseKey(GLFW.GLFW_KEY_DOWN);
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
