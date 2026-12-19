package io.github.lhj080902.cafeteria.test;

import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.gui.CafeteriaScreen;
import io.github.lhj080902.cafeteria.module.MacroModule;
import io.github.lhj080902.cafeteria.module.Module;
import net.minecraft.client.gui.components.AbstractButton;
import io.github.lhj080902.cafeteria.gui.MacroScreen;
import io.github.lhj080902.cafeteria.module.ScreenshotModule;
import io.github.lhj080902.cafeteria.util.ScreenshotClipboard;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static io.github.lhj080902.cafeteria.test.ChatTests.*;
import static io.github.lhj080902.cafeteria.test.Checks.*;
import static io.github.lhj080902.cafeteria.test.Inputs.*;
import static io.github.lhj080902.cafeteria.test.PairHelpers.*;
import static io.github.lhj080902.cafeteria.test.ScreenTests.*;

/**
 * 1.20.1 과 1.21.4 가 함께 쓰는 게임 테스트: Cafeteria 메뉴 (카드 스위치, 열), 매크로 화면, 스크린샷 복사.
 * 네 판이 같은 것은 shared 의 ScreenTests 에, 26.x 는 shared-26 의 같은 이름 클래스에 있다.
 * 판마다 있는 CafeteriaClientGameTest.runTest 가 그 판의 차례대로 부른다.
 */
final class PairScreenTests {
	private PairScreenTests() {
	}

	/** 그 키 설정이 키 버튼에 보일 글자: 키 이름, 키 없음, 다른 키 설정과 겹치면 [ 키 이름 ]. */
	static String expectedKeyText(ClientGameTestContext context, KeyMapping mapping, String label) {
		return context.computeOnClient(minecraft -> {
			if (mapping.isUnbound()) {
				return label + Component.translatable("cafeteria.macro.no_key").getString();
			}

			String name = mapping.getTranslatedKeyMessage().getString();

			for (KeyMapping other : minecraft.options.keyMappings) {
				// 프리룩과 핫바 빠른 변경은 일부러 같은 키를 쓰므로 두 모듈이 다 켜져 있을 때만 겹침이다 (testFreelookHotbarCycleKeyConflict).
				boolean pair = mapping == CafeteriaClient.freelookKey && other == CafeteriaClient.hotbarCycleKey
					|| mapping == CafeteriaClient.hotbarCycleKey && other == CafeteriaClient.freelookKey;
				// 줌의 기본 키는 크리에이티브의 "핫바 저장" 키와 같다. 이 쌍은 알리지 않는다 (testKeyWarnings).
				boolean zoom = mapping == CafeteriaClient.zoomKey && other == minecraft.options.keySaveHotbarActivator;

				if (other != mapping && other.same(mapping) && !zoom && (!pair || Modules.FREELOOK.isEnabled() && Modules.HOTBAR_CYCLE.isEnabled())) {
					return label + "[ " + name + " ]";
				}
			}

			return label + name;
		});
	}

	/**
	 * 스크린샷 도구: F2 로 찍으면 채팅 안내에 [복사] 버튼이 붙고, 버튼(명령어)을 실행하면 그 그림이 클립보드에 들어간다.
	 * 클립보드는 게임 밖 프로그램(xclip)으로도 읽어서 실제로 다른 프로그램에 붙여 넣을 수 있는 상태인지 확인한다.
	 */
	static void testScreenshotCopy(ClientGameTestContext context, TestInput input) {
		check(Modules.SCREENSHOT.isEnabled(), "스크린샷 도구는 기본으로 켜져 있어야 합니다");
		String copyLabel = context.computeOnClient(minecraft -> Component.translatable("cafeteria.screenshot.copy").getString());
		context.runOnClient(minecraft -> minecraft.gui.getChat().clearMessages(false));

		input.pressKey(GLFW.GLFW_KEY_F2);
		context.waitFor(minecraft -> readChat(minecraft).stream().anyMatch(message -> message.contains(copyLabel)), 400);
		String notice = chatMessages(context).get(0);
		java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("\\d{4}-\\d\\d-\\d\\d_\\d\\d\\.\\d\\d\\.\\d\\d(_\\d+)?\\.png").matcher(notice);
		check(matcher.find(), "스크린샷 안내에서 파일 이름을 찾을 수 없습니다: " + notice);
		String fileName = matcher.group();
		Path file = context.computeOnClient(minecraft -> minecraft.gameDirectory.toPath().resolve("screenshots").resolve(fileName));
		check(Files.isRegularFile(file), "스크린샷 파일이 없습니다: " + file);
		check(ScreenshotClipboard.lastCopied() == null, "자동 복사를 켜지 않았는데 이미 복사됐습니다");
		context.setScreen(() -> new ChatScreen(""));
		context.waitTicks(3);
		context.takeScreenshot("screenshot-copy-button");
		context.setScreen(() -> null);

		// [복사] 버튼이 실행하는 명령어를 그대로 실행한다.
		boolean handled = context.computeOnClient(minecraft -> minecraft.player.connection.sendUnsignedCommand(ScreenshotModule.COPY_COMMAND + fileName));
		check(handled, "복사 명령어가 실행되지 않았습니다");
		context.waitFor(minecraft -> file.equals(ScreenshotClipboard.lastCopied()), 400);
		BufferedImage saved = readImage(file);
		BufferedImage copied = clipboardImage();
		check(copied != null && copied.getWidth() == saved.getWidth() && copied.getHeight() == saved.getHeight(),
			"클립보드의 그림이 스크린샷과 다릅니다: " + (copied == null ? "없음" : copied.getWidth() + "x" + copied.getHeight()));
		check(copied.getRGB(copied.getWidth() / 2, copied.getHeight() / 3) == (saved.getRGB(saved.getWidth() / 2, saved.getHeight() / 3) | 0xFF000000),
			"클립보드 그림의 내용이 스크린샷과 다릅니다");
		checkClipboardFromOutside(saved);

		// 스크린샷 폴더 밖의 파일이나 없는 파일은 복사하지 않는다.
		context.runOnClient(minecraft -> {
			minecraft.gui.getChat().clearMessages(false);
			minecraft.player.connection.sendUnsignedCommand(ScreenshotModule.COPY_COMMAND + "../options.txt");
			minecraft.player.connection.sendUnsignedCommand(ScreenshotModule.COPY_COMMAND + "없는파일.png");
		});
		context.waitTicks(5);
		check(chatMessages(context).size() == 2 && file.equals(ScreenshotClipboard.lastCopied()), "잘못된 파일 이름을 거르지 못했습니다: " + chatMessages(context));

		// "찍으면 자동 복사"를 켜면 누르지 않아도 새 스크린샷이 클립보드에 들어간다.
		context.runOnClient(minecraft -> Modules.SCREENSHOT.autoCopy.set(true));
		// 파일 이름이 초 단위라서, 같은 이름이 되지 않게 1초 넘게 기다렸다가 찍는다.
		context.waitTicks(30);
		input.pressKey(GLFW.GLFW_KEY_F2);
		// 복사가 끝난 것만 보고 채팅을 비우면, 바닐라가 클라이언트 작업으로 미뤄 넣는 "[복사]" 안내가 비운 뒤에 들어와서
		// 아래 "모듈을 끄면" 검사가 그것을 읽는다 (26.3 Sodium 작업에서 한 번). 안내가 들어온 것까지 보고 비운다.
		context.waitFor(minecraft -> ScreenshotClipboard.lastCopied() != null && !file.equals(ScreenshotClipboard.lastCopied())
			&& readChat(minecraft).stream().anyMatch(message -> message.contains(copyLabel)), 400);
		context.runOnClient(minecraft -> {
			Modules.SCREENSHOT.autoCopy.reset();
			minecraft.gui.getChat().clearMessages(false);
		});

		// 모듈을 끄면 바닐라 안내 그대로다.
		context.runOnClient(minecraft -> Modules.SCREENSHOT.setEnabled(false));
		context.waitTicks(30);
		input.pressKey(GLFW.GLFW_KEY_F2);
		context.waitFor(minecraft -> !readChat(minecraft).isEmpty(), 400);
		check(!chatMessages(context).get(0).contains(copyLabel), "모듈을 껐는데 [복사] 버튼이 붙었습니다");
		context.runOnClient(minecraft -> {
			Modules.SCREENSHOT.setEnabled(true);
			minecraft.gui.getChat().clearMessages(false);
		});
	}

	/** 켜고 끄기는 카드의 스위치(와 그 옆의 켜짐·꺼짐 글자)만 받는다. 설정이 없는 카드에는 "설정 ›" 이 없고, 몸통을 눌러도 아무 일이 없다. */
	static void testCardSwitchOnly(ClientGameTestContext context) {
		int[] card = openMenuAt(context, Modules.INFINITE_CHAT);
		check(hintPixels(context, card) == 0, "설정이 없는 무한 채팅 카드에 \"설정 ›\" 이 있습니다: " + hintPixels(context, card) + "픽셀");
		boolean on = Modules.INFINITE_CHAT.isSwitchedOn();

		for (int button : new int[] {0, 1}) {
			context.runOnClient(minecraft -> minecraft.screen.mouseClicked(card[0] + 20, card[1] + 28, button));
			check(Modules.INFINITE_CHAT.isSwitchedOn() == on, "설정이 없는 카드의 몸통을 눌렀는데 켜짐이 바뀌었습니다 (마우스 버튼 " + button + ")");
			check(context.computeOnClient(minecraft -> minecraft.screen instanceof CafeteriaScreen), "설정이 없는 카드의 몸통을 눌렀는데 화면이 바뀌었습니다 (마우스 버튼 " + button + ")");
		}

		clickAt(context, card[2], card[1] + 12);
		check(Modules.INFINITE_CHAT.isSwitchedOn() != on, "무한 채팅 카드의 스위치를 눌러도 그대로입니다");
		clickAt(context, card[2], card[1] + 12);
		check(Modules.INFINITE_CHAT.isSwitchedOn() == on, "무한 채팅 카드의 스위치를 다시 눌러도 그대로입니다");

		int[] freelook = openMenuAt(context, Modules.FREELOOK);
		check(hintPixels(context, freelook) > 20, "설정이 있는 프리룩 카드에 \"설정 ›\" 이 없습니다: " + hintPixels(context, freelook) + "픽셀");
		context.setScreen(() -> null);
	}

	/**
	 * 칸 수는 카드 폭이 160 이상인 가장 많은 칸(3, 2, 1)이고 패널은 600 까지 넓어진다: GUI 폭 640 은 세 칸(카드 폭 189), 480·427 은 두 칸, 320 은 한 칸.
	 * 어느 폭에서도 카드 이름이 잘리지 않고 스위치와 겹치지 않는다. 켜짐·꺼짐 글자는 자리가 있을 때만 적는다.
	 * 제목 줄의 전체 스위치와 검색칸도 겹치지 않는다.
	 */
	static void testMenuColumns(ClientGameTestContext context, TestInput input) {
		int[] width640 = {-1};

		for (int[] size : new int[][] {{640, 360, 3}, {480, 270, 2}, {427, 240, 2}, {320, 240, 1}}) {
			withGuiSize(context, input, size[0], size[1], () -> {
				openMenuAt(context, Modules.FREELOOK);
				String at = "GUI 폭 " + size[0] + ": ";
				context.takeScreenshot("menu-width-" + size[0]);
				int[] layout = context.computeOnClient(minecraft -> new int[] {((CafeteriaScreen) minecraft.screen).columns(), ((CafeteriaScreen) minecraft.screen).cardWidth()});
				check(layout[0] == size[2], at + "카드가 " + layout[0] + "칸입니다 (기대 " + size[2] + "칸)");

				if (size[0] == 640) {
					width640[0] = layout[1];
				}

				List<String> problems = context.computeOnClient(minecraft -> {
					CafeteriaScreen screen = (CafeteriaScreen) minecraft.screen;
					List<String> found = new ArrayList<>();

					for (int i = 0; i < screen.cardCount(); i++) {
						Module module = screen.cardModule(i);
						int nameRight = screen.cardX(i) + 8 + minecraft.font.width(screen.cardName(i));
						int switchLeft = screen.switchCenterX(i) - 12;

						if (nameRight > switchLeft - 2 || !screen.cardName(i).equals(module.name().getString())) {
							found.add(module.id() + " \"" + screen.cardName(i) + "\" " + nameRight + "/" + switchLeft);
						}
					}

					return found;
				});
				check(problems.isEmpty(), at + "이름이 잘리거나 스위치와 겹치는 카드: " + problems);
				int[] master = context.computeOnClient(minecraft -> {
					int[] center = ((CafeteriaScreen) minecraft.screen).masterSwitchCenter();
					int[] bounds = new int[3];

					for (var child : minecraft.screen.children()) {
						if (child instanceof AbstractButton button && button.isMouseOver(center[0], center[1])) {
							bounds[0] = button.getX();
							bounds[1] = button.getX() + button.getWidth();
						} else if (child instanceof net.minecraft.client.gui.components.EditBox box) {
							bounds[2] = box.getX();
						}
					}

					return bounds;
				});
				check(master[0] > 0 && master[1] > master[0] && master[1] <= master[2] - 2, at + "전체 스위치 버튼이 없거나 검색칸과 겹칩니다: " + Arrays.toString(master));
				context.setScreen(() -> null);
			});
		}

		// 칸 수를 다 본 뒤에 본다 (패널 폭이 그대로면 칸 수가 먼저 틀린다).
		check(width640[0] == 189, "GUI 폭 640 에서 카드 폭이 " + width640[0] + " 입니다 (기대 189)");
	}

	/** 같은 키를 쓰는 매크로와, 조합 없이 쓴 게임 키는 빨간 "[ 키 ]" 로 보이고 툴팁이 상대를 알려 준다. */
	static void testMacroConflicts(ClientGameTestContext context) {
		setMacros(context, new MacroModule.Macro(GLFW.GLFW_KEY_F8, "/spawn"), new MacroModule.Macro(GLFW.GLFW_KEY_F8, "안녕"),
			new MacroModule.Macro(GLFW.GLFW_KEY_F8, GLFW.GLFW_MOD_CONTROL, "조합"), new MacroModule.Macro(GLFW.GLFW_KEY_E, "가방"),
			new MacroModule.Macro(GLFW.GLFW_KEY_E, GLFW.GLFW_MOD_ALT, "조합 가방"), new MacroModule.Macro(GLFW.GLFW_KEY_UNKNOWN, "없음 1"), new MacroModule.Macro(GLFW.GLFW_KEY_UNKNOWN, "없음 2"));
		context.setScreen(() -> new MacroScreen(null));
		context.getInput().setCursorPos(2, 2);
		context.takeScreenshot("macro-conflicts");
		String[][] keys = context.computeOnClient(minecraft -> {
			String[][] found = new String[Modules.MACRO.macros().size()][];

			for (int i = 0; i < found.length; i++) {
				var button = ((MacroScreen) minecraft.screen).keyButton(i);
				found[i] = new String[] {button.getMessage().getString(), button.getTooltip() == null ? "" : tooltipText(minecraft, button)};
			}

			return found;
		});
		String inventory = context.computeOnClient(minecraft -> Component.translatable(minecraft.options.keyInventory.getName()).getString().replace(" ", ""));
		check(keys[0][0].equals("[ F8 ]") && keys[0][1].contains("안녕") && !keys[0][1].contains("/spawn"), "첫 매크로의 겹침 표시가 다릅니다: " + Arrays.toString(keys[0]));
		check(keys[1][0].equals("[ F8 ]") && keys[1][1].contains("/spawn") && !keys[1][1].contains("안녕"), "둘째 매크로의 겹침 표시가 다릅니다: " + Arrays.toString(keys[1]));
		check(keys[2][0].equals("Ctrl + F8") && keys[2][1].isEmpty(), "조합이 다른 매크로가 겹친다고 나옵니다: " + Arrays.toString(keys[2]));
		check(keys[3][0].equals("[ E ]") && keys[3][1].contains(inventory), "게임 키(" + inventory + ")와 겹치는 매크로의 표시가 다릅니다: " + Arrays.toString(keys[3]));
		check(keys[4][0].equals("Alt + E") && keys[4][1].isEmpty(), "게임 키와 조합으로 쓴 매크로가 겹친다고 나옵니다: " + Arrays.toString(keys[4]));
		check(!keys[5][0].contains("[") && keys[5][1].isEmpty() && !keys[6][0].contains("["), "키가 없는 매크로끼리 겹친다고 나옵니다: " + Arrays.toString(keys[5]));

		// 상대의 글을 고치면 툴팁도 따라 바뀐다.
		context.runOnClient(minecraft -> firstEditBox(minecraft).setValue("/home"));
		String tooltip = context.computeOnClient(minecraft -> tooltipText(minecraft, ((MacroScreen) minecraft.screen).keyButton(1)));
		check(tooltip.contains("/home"), "상대 매크로의 글을 바꿨는데 툴팁이 그대로입니다: " + tooltip);
		context.setScreen(() -> null);
		setMacros(context);
	}

	/** [삭제]는 3초 안에 한 번 더 눌러야 지운다. 키를 기다리는 중에 글자칸을 누르면 기다리기를 그만두므로 치는 글자가 키가 되지 않는다. */
	static void testMacroEditing(ClientGameTestContext context, TestInput input) {
		setMacros(context, new MacroModule.Macro(GLFW.GLFW_KEY_F8, "하나"), new MacroModule.Macro(GLFW.GLFW_KEY_F9, "둘"));
		context.setScreen(() -> new MacroScreen(null));
		int[] delete = buttonBox(context, "cafeteria.macro.delete");
		clickAt(context, delete[0] + 5, delete[1] + 5);
		check(Modules.MACRO.macros().size() == 2, "삭제를 한 번만 눌렀는데 매크로가 지워졌습니다");
		int[] again = buttonBox(context, "cafeteria.macro.delete_again");
		check(Arrays.equals(delete, again), "삭제를 누르자 버튼의 자리가 바뀌었습니다: " + Arrays.toString(delete) + " → " + Arrays.toString(again));
		context.takeScreenshot("macro-delete-again");
		context.waitTicks(61);
		check(Arrays.equals(buttonBox(context, "cafeteria.macro.delete"), delete) && Modules.MACRO.macros().size() == 2, "삭제를 한 번 누르고 기다렸는데 처음으로 돌아오지 않았습니다");

		// 키보드로 누른 채로 있어서 되풀이된 Enter 는 다시 누른 것이 아니다.
		context.runOnClient(minecraft -> minecraft.screen.setFocused(minecraft.screen.getChildAt(delete[0] + 5, delete[1] + 5).orElseThrow()));
		input.holdKey(GLFW.GLFW_KEY_ENTER);
		repeatKey(context, GLFW.GLFW_KEY_ENTER);
		repeatKey(context, GLFW.GLFW_KEY_ENTER);
		input.releaseKey(GLFW.GLFW_KEY_ENTER);
		check(Modules.MACRO.macros().size() == 2 && buttonBox(context, "cafeteria.macro.delete_again") != null, "삭제에서 Enter 를 누르고만 있었는데 매크로가 지워졌습니다");
		context.waitTicks(61);
		clickAt(context, delete[0] + 5, delete[1] + 5);
		clickAt(context, delete[0] + 5, delete[1] + 5);
		check(Modules.MACRO.macros().size() == 1 && Modules.MACRO.macros().get(0).text.equals("둘"), "삭제를 두 번 눌렀는데 그 매크로만 지워지지 않았습니다: " + Modules.MACRO.macros().size());
		check(shownMacros(context).equals(List.of("둘")), "지운 뒤 보이는 줄이 다릅니다: " + shownMacros(context));

		// [매크로 추가] 뒤에 키를 누르지 않고 글부터 쳐도 된다.
		context.clickScreenButton("cafeteria.macro.add");
		int[] box = context.computeOnClient(minecraft -> {
			net.minecraft.client.gui.components.EditBox last = null;

			for (var child : minecraft.screen.children()) {
				if (child instanceof net.minecraft.client.gui.components.EditBox edit) {
					last = edit;
				}
			}

			return new int[] {last.getX(), last.getY()};
		});
		clickAt(context, box[0] + 10, box[1] + 10);
		input.pressKey(GLFW.GLFW_KEY_B);
		input.typeChar('b');
		MacroModule.Macro added = Modules.MACRO.macros().get(1);
		check(added.key == GLFW.GLFW_KEY_UNKNOWN && added.text.equals("b"), "글자칸을 누르고 쳤는데 친 글자가 키가 됐습니다: 키 " + added.key + ", 글 \"" + added.text + "\"");
		context.setScreen(() -> null);
		setMacros(context);
	}
}
