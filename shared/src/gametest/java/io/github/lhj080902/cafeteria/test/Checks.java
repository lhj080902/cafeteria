package io.github.lhj080902.cafeteria.test;

import com.google.gson.JsonObject;
import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.util.MathUtil;
import io.github.lhj080902.cafeteria.fastpack.ServerPackOrder;
import io.github.lhj080902.cafeteria.hud.HudElement;
import io.github.lhj080902.cafeteria.render.HealthBarRenderer;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.repository.Pack;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * 네 판(1.20.1, 1.21.4, 26.3, 26.4)의 게임 테스트가 함께 쓰는 검사 도우미: check, 픽셀·색 읽기, 상자 계산, 리플렉션으로 칸 찾기 등.
 */
final class Checks {
	private Checks() {
	}

	static BufferedImage readImage(Path file) {
		try {
			return ImageIO.read(file.toFile());
		} catch (java.io.IOException e) {
			throw new AssertionError("스크린샷을 읽을 수 없습니다: " + file, e);
		}
	}

	/**
	 * 스크린샷의 오른쪽 아래(1인칭 손이 그려지는 곳)에서 자홍색 픽셀의 개수와 그 영역(왼쪽, 위, 오른쪽, 아래)을 돌려준다.
	 * 핫바의 아이템 그림은 화면 왼쪽 절반에 있어서 섞이지 않는다.
	 */
	static int[] magentaArea(Path screenshot) {
		BufferedImage image = readImage(screenshot);
		int count = 0;
		int left = Integer.MAX_VALUE;
		int top = Integer.MAX_VALUE;
		int right = -1;
		int bottom = -1;

		for (int y = image.getHeight() / 2; y < image.getHeight(); y++) {
			for (int x = image.getWidth() / 2; x < image.getWidth(); x++) {
				int rgb = image.getRGB(x, y);
				int red = rgb >> 16 & 0xFF;
				int green = rgb >> 8 & 0xFF;
				int blue = rgb & 0xFF;

				if (red > 70 && blue > 60 && green * 2 < red && Math.abs(red - blue) < 70) {
					count++;
					left = Math.min(left, x);
					top = Math.min(top, y);
					right = Math.max(right, x);
					bottom = Math.max(bottom, y);
				}
			}
		}

		return count == 0 ? new int[] {0, 0, 0, 0, 0} : new int[] {count, left, top, right, bottom};
	}

	static double luminance(int rgb) {
		return 0.299 * (rgb >> 16 & 0xFF) + 0.587 * (rgb >> 8 & 0xFF) + 0.114 * (rgb & 0xFF);
	}

	static double round(double value) {
		return Math.round(value * 100.0) / 100.0;
	}

	static String clipboard(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> minecraft.keyboardHandler.getClipboard());
	}

	/** 형식이 맞는 첫 필드의 값 (부모 클래스까지 찾는다). */
	static Object fieldOfType(Object target, Class<?> type) {
		for (Class<?> c = target.getClass(); c != null; c = c.getSuperclass()) {
			for (java.lang.reflect.Field field : c.getDeclaredFields()) {
				if (field.getType() == type && !java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
					try {
						field.setAccessible(true);
						return field.get(target);
					} catch (IllegalAccessException e) {
						throw new RuntimeException(e);
					}
				}
			}
		}

		throw new AssertionError(type.getSimpleName() + " 필드를 찾지 못했습니다: " + target.getClass().getName());
	}

	/** 찾은 개수가 count 일 때 검색칸에 보일 개수 글자 (지금 언어로 번역한 것). */
	static String countLabel(ClientGameTestContext context, int count) {
		return context.computeOnClient(minecraft -> Component.translatable("cafeteria.chat_search.count", count).getString());
	}

	/** 범위 안의 강조색(노란색) 픽셀 수와, 가로로 가장 길게 이어진 노란 픽셀 수 (밑줄이면 강조한 글자 폭만큼 이어진다). */
	static int[] yellowPixels(BufferedImage image, int[] area) {
		int count = 0;
		int longest = 0;

		for (int y = Math.max(0, area[1]); y < Math.min(image.getHeight(), area[3]); y++) {
			int run = 0;

			for (int x = Math.max(0, area[0]); x < Math.min(image.getWidth(), area[2]); x++) {
				int rgb = image.getRGB(x, y);

				if ((rgb >> 16 & 0xFF) > 200 && (rgb >> 8 & 0xFF) > 200 && (rgb & 0xFF) < 140) {
					count++;
					run++;
					longest = Math.max(longest, run);
				} else {
					run = 0;
				}
			}
		}

		return new int[] {count, longest};
	}

	/** 채팅 검색칸 손잡이 점의 색(0x909090)인 픽셀 수. box 는 GUI 좌표 [왼쪽, 위, 폭, 높이]. */
	static int gripPixels(ClientGameTestContext context, BufferedImage image, int[] box) {
		int scale = context.computeOnClient(minecraft -> (int) minecraft.getWindow().getGuiScale());
		int count = 0;

		for (int y = Math.max(0, box[1] * scale); y < Math.min(image.getHeight(), (box[1] + box[3]) * scale); y++) {
			for (int x = Math.max(0, box[0] * scale); x < Math.min(image.getWidth(), (box[0] + box[2]) * scale); x++) {
				int rgb = image.getRGB(x, y);

				if (Math.abs((rgb >> 16 & 0xFF) - 0x90) <= 3 && Math.abs((rgb >> 8 & 0xFF) - 0x90) <= 3 && Math.abs((rgb & 0xFF) - 0x90) <= 3) {
					count++;
				}
			}
		}

		return count;
	}

	/** 테스트 스레드만 millis 동안 멈춘다 (그동안 게임은 다음 틱을 기다린다). 모듈이 시계로 재는 최소 시간을 틱 수와 상관없이 채울 때 쓴다. */
	static void pauseTestThread(long millis) {
		try {
			Thread.sleep(millis);
		} catch (InterruptedException e) {
			throw new AssertionError("테스트 스레드가 기다리다가 끊겼습니다", e);
		}
	}

	/** GUI 좌표의 화면 크기 {너비, 높이}. */
	static int[] guiSize(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> new int[] {minecraft.getWindow().getGuiScaledWidth(), minecraft.getWindow().getGuiScaledHeight()});
	}

	static boolean insideAny(int x, int y, int[]... boxes) {
		for (int[] box : boxes) {
			if (x >= box[0] && x < box[0] + box[2] && y >= box[1] && y < box[1] + box[3]) {
				return true;
			}
		}

		return false;
	}

	static boolean overlaps(int[] first, int[] second) {
		return first[0] < second[0] + second[2] && second[0] < first[0] + first[2] && first[1] < second[1] + second[3] && second[1] < first[1] + first[3];
	}

	/** 지금 클립보드에 있는 그림. 그림이 아니면 null. */
	static BufferedImage clipboardImage() {
		try {
			java.awt.datatransfer.Clipboard clipboard = java.awt.Toolkit.getDefaultToolkit().getSystemClipboard();

			if (!clipboard.isDataFlavorAvailable(java.awt.datatransfer.DataFlavor.imageFlavor)) {
				return null;
			}

			java.awt.Image image = (java.awt.Image) clipboard.getData(java.awt.datatransfer.DataFlavor.imageFlavor);
			BufferedImage result = new BufferedImage(image.getWidth(null), image.getHeight(null), BufferedImage.TYPE_INT_ARGB);
			java.awt.Graphics2D graphics = result.createGraphics();
			graphics.drawImage(image, 0, 0, null);
			graphics.dispose();
			return result;
		} catch (Exception e) {
			throw new AssertionError("클립보드를 읽을 수 없습니다", e);
		}
	}

	static String translated(ClientGameTestContext context, String key, Object... args) {
		return context.computeOnClient(minecraft -> Component.translatable(key, args).getString());
	}

	static void checkBox(ClientGameTestContext context, HudElement element, int[] expected, String what) {
		int[] box = elementBox(context, element);
		check(Arrays.equals(box, expected), what + ": " + Arrays.toString(box) + " (기대 " + Arrays.toString(expected) + ")");
	}

	static String names(Set<HudElement> elements) {
		return elements.stream().map(HudElement::id).sorted().toList().toString();
	}

	/** 영역 안에서 채도가 뚜렷한(무채색이 아닌) 픽셀 수. */
	static int colorfulPixels(BufferedImage image, int left, int top, int width, int height) {
		int count = 0;

		for (int y = Math.max(0, top); y < Math.min(image.getHeight(), top + height); y++) {
			for (int x = Math.max(0, left); x < Math.min(image.getWidth(), left + width); x++) {
				int rgb = image.getRGB(x, y);
				int max = Math.max(rgb >> 16 & 0xFF, Math.max(rgb >> 8 & 0xFF, rgb & 0xFF));
				int min = Math.min(rgb >> 16 & 0xFF, Math.min(rgb >> 8 & 0xFF, rgb & 0xFF));

				if (max > 90 && max - min > max * 0.3) {
					count++;
				}
			}
		}

		return count;
	}

	/** 영역 안에서 어둡지 않은 픽셀 수. */
	static int brightPixels(BufferedImage image, int left, int top, int width, int height) {
		int count = 0;

		for (int y = Math.max(0, top); y < Math.min(image.getHeight(), top + height); y++) {
			for (int x = Math.max(0, left); x < Math.min(image.getWidth(), left + width); x++) {
				int rgb = image.getRGB(x, y);

				if (Math.max(rgb >> 16 & 0xFF, Math.max(rgb >> 8 & 0xFF, rgb & 0xFF)) > 70) {
					count++;
				}
			}
		}

		return count;
	}

	/** 요소가 차지하는 상자 (x, y, 너비, 높이). */
	static int[] elementBox(ClientGameTestContext context, HudElement element) {
		return context.computeOnClient(minecraft -> {
			int width = minecraft.getWindow().getGuiScaledWidth();
			int height = minecraft.getWindow().getGuiScaledHeight();
			return new int[] {element.x(minecraft, width), element.y(minecraft, height), element.width(minecraft), element.height(minecraft)};
		});
	}

	/** 잰 영역이 요소의 상자 안에 있는지 (1픽셀까지는 반올림 차이로 본다). */
	static boolean inside(double[] bounds, int[] box) {
		return bounds[0] > 0 && bounds[1] >= box[0] - 1 && bounds[2] >= box[1] - 1 && bounds[3] <= box[0] + box[2] + 1 && bounds[4] <= box[1] + box[3] + 1;
	}

	/** 스크린샷에서 GUI 좌표 (x, y) 둘레 3x3 픽셀의 평균 밝기 (0~255). */
	static double brightnessAt(ClientGameTestContext context, BufferedImage image, double x, double y) {
		double scale = context.computeOnClient(minecraft -> minecraft.getWindow().getGuiScale());
		int centerX = (int) Math.round(x * scale);
		int centerY = (int) Math.round(y * scale);
		double sum = 0;

		for (int dy = -1; dy <= 1; dy++) {
			for (int dx = -1; dx <= 1; dx++) {
				sum += luminance(image.getRGB(MathUtil.clamp(centerX + dx, 0, image.getWidth() - 1), MathUtil.clamp(centerY + dy, 0, image.getHeight() - 1)));
			}
		}

		return sum / 9;
	}

	/** 스크린샷의 상자 안에서 흰색에 가까운 픽셀 수. 편집 화면의 예시 글자(흰색)가 그려졌는지 볼 때 쓴다. */
	static int whitePixels(ClientGameTestContext context, BufferedImage image, int[] box) {
		int scale = context.computeOnClient(minecraft -> (int) minecraft.getWindow().getGuiScale());
		int count = 0;

		for (int y = Math.max(0, box[1] * scale); y < Math.min(image.getHeight(), (box[1] + box[3]) * scale); y++) {
			for (int x = Math.max(0, box[0] * scale); x < Math.min(image.getWidth(), (box[0] + box[2]) * scale); x++) {
				int rgb = image.getRGB(x, y);

				if ((rgb >> 16 & 0xFF) > 235 && (rgb >> 8 & 0xFF) > 235 && (rgb & 0xFF) > 235) {
					count++;
				}
			}
		}

		return count;
	}

	/** 기본 글꼴로 쟀을 때 너비가 정확히 target 픽셀이고 띄어쓰기가 없는 글자열. */
	static String textOfWidth(ClientGameTestContext context, int target) {
		return context.computeOnClient(minecraft -> {
			int unit = minecraft.font.width("a");

			for (String tail : new String[] {"", "i", "l", "ii", "il", "ll", "iil"}) {
				int rest = target - minecraft.font.width(tail);

				if (rest >= 0 && rest % unit == 0) {
					String text = "a".repeat(rest / unit) + tail;

					if (minecraft.font.width(text) == target) {
						return text;
					}
				}
			}

			throw new AssertionError("너비가 " + target + "픽셀인 글자열을 만들 수 없습니다");
		});
	}

	/** 스크린샷을 찍어 화면 한가운데 5x5 픽셀의 평균 색(빨강, 초록, 파랑)을 돌려준다. */
	static int[] centerColor(ClientGameTestContext context, String name) {
		BufferedImage image = readImage(context.takeScreenshot(name));
		int[] sum = new int[3];

		for (int y = -2; y <= 2; y++) {
			for (int x = -2; x <= 2; x++) {
				int rgb = image.getRGB(image.getWidth() / 2 + x, image.getHeight() / 2 + y);
				sum[0] += rgb >> 16 & 0xFF;
				sum[1] += rgb >> 8 & 0xFF;
				sum[2] += rgb & 0xFF;
			}
		}

		return new int[] {sum[0] / 25, sum[1] / 25, sum[2] / 25};
	}

	/**
	 * 안개 검사용 벽(연두색 콘크리트)의 색인지. 통로 끝이라 모서리 그늘이 져서 [44, 79, 11] 쯤으로 보인다.
	 * 안개 색(주황, 파랑)이나 하늘색과는 겹치지 않는다.
	 */
	static boolean isLime(int[] color) {
		return color[1] > color[0] + 20 && color[1] > color[2] + 40;
	}

	static boolean sameColor(int[] actual, int[] expected) {
		return Math.abs(actual[0] - expected[0]) <= 4 && Math.abs(actual[1] - expected[1]) <= 4 && Math.abs(actual[2] - expected[2]) <= 4;
	}

	static double centerX(HealthBarRenderer.Drawn bar) {
		return (bar.left() + bar.right()) / 2.0;
	}

	/** 체력바에서 채워진 쪽의 가로 가운데 (GUI 좌표). */
	static double fillCenterX(HealthBarRenderer.Drawn bar) {
		return bar.barLeft() + (bar.barRight() - bar.barLeft()) * bar.fill() / 2.0;
	}

	/** 스크린샷에서 GUI 좌표 (x, y) 에 있는 픽셀의 색 (빨강, 초록, 파랑). */
	static int[] colorAt(ClientGameTestContext context, BufferedImage image, double x, double y) {
		double scale = context.computeOnClient(minecraft -> minecraft.getWindow().getGuiScale());
		int rgb = image.getRGB(MathUtil.clamp((int) (x * scale), 0, image.getWidth() - 1), MathUtil.clamp((int) (y * scale), 0, image.getHeight() - 1));
		return new int[] {rgb >> 16 & 0xFF, rgb >> 8 & 0xFF, rgb & 0xFF};
	}

	/** 초록이 빨강·파랑보다 60 이상 큰 색 (체력바의 초록 63, 210, 63). 하늘과 풀밭은 여기에 들지 않는다. */
	static boolean isGreen(int[] color) {
		return color[1] >= color[0] + 60 && color[1] >= color[2] + 60;
	}

	/** 빨강이 초록·파랑보다 60 이상 큰 색 (체력바의 빨강 224, 56, 43). */
	static boolean isRed(int[] color) {
		return color[0] >= color[1] + 60 && color[0] >= color[2] + 60;
	}

	static boolean isMagenta(int[] color) {
		return color[0] > 200 && color[2] > 200 && color[1] < 80;
	}

	/** 스크린샷의 GUI 좌표 상자 {x, y, 너비, 높이} 안에서 색이 rgb 인 픽셀 수. 바닐라 글자는 준 색보다 조금 어둡게 나와서(흰색이 FCFCFC) 채널마다 4 까지 봐준다. */
	static int pixelsOf(ClientGameTestContext context, BufferedImage image, int[] box, int rgb) {
		int scale = context.computeOnClient(minecraft -> (int) minecraft.getWindow().getGuiScale());
		int count = 0;

		for (int y = Math.max(0, box[1] * scale); y < Math.min(image.getHeight(), (box[1] + box[3]) * scale); y++) {
			for (int x = Math.max(0, box[0] * scale); x < Math.min(image.getWidth(), (box[0] + box[2]) * scale); x++) {
				if (near(image.getRGB(x, y), rgb, 4)) {
					count++;
				}
			}
		}

		return count;
	}

	static int rgbAt(ClientGameTestContext context, BufferedImage image, int x, int y) {
		int scale = context.computeOnClient(minecraft -> (int) minecraft.getWindow().getGuiScale());
		return image.getRGB(x * scale, y * scale) & 0xFFFFFF;
	}

	static JsonObject translations(String language) {
		try (var stream = CafeteriaClient.class.getResourceAsStream("/assets/cafeteria/lang/" + language + ".json")) {
			return com.google.gson.JsonParser.parseString(new String(stream.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
		} catch (java.io.IOException e) {
			throw new AssertionError("번역 파일을 읽을 수 없습니다: " + language, e);
		}
	}

	/** GUI 좌표의 네모 {왼쪽, 위, 폭, 높이} 안에서 색이 조건에 맞는 픽셀 수. 화면 밖은 세지 않는다. */
	static int countPixels(ClientGameTestContext context, BufferedImage image, int[] box, java.util.function.IntPredicate color) {
		int scale = context.computeOnClient(minecraft -> (int) minecraft.getWindow().getGuiScale());
		int count = 0;

		for (int y = Math.max(0, box[1] * scale); y < Math.min(image.getHeight(), (box[1] + box[3]) * scale); y++) {
			for (int x = Math.max(0, box[0] * scale); x < Math.min(image.getWidth(), (box[0] + box[2]) * scale); x++) {
				if (color.test(image.getRGB(x, y) & 0xFFFFFF)) {
					count++;
				}
			}
		}

		return count;
	}

	/** 두 RGB 색의 채널이 모두 tolerance 안에서 같은지. */
	static boolean near(int first, int second, int tolerance) {
		return Math.abs((first >> 16 & 0xFF) - (second >> 16 & 0xFF)) <= tolerance && Math.abs((first >> 8 & 0xFF) - (second >> 8 & 0xFF)) <= tolerance && Math.abs((first & 0xFF) - (second & 0xFF)) <= tolerance;
	}

	static void checkAbove(List<Pack> ordered, Optional<List<String>> expected) {
		Optional<List<String>> above = ServerPackOrder.aboveOf(ordered);
		check(above.equals(expected), "서버 팩보다 위에 둔 팩으로 기억할 것이 다릅니다: " + packIds(ordered) + " → " + above + " (기대 " + expected + ")");
	}

	static List<String> packIds(List<Pack> packs) {
		return packs.stream().map(Pack::getId).toList();
	}

	static boolean near(double actual, double expected) {
		return Math.abs(actual - expected) < 0.05;
	}

	/** 계산 오차만 허용하는 비교 (1% 단위 크기처럼 near 보다 촘촘해야 하는 값). */
	static boolean exactly(double actual, double expected) {
		return Math.abs(actual - expected) < 1.0e-6;
	}

	static void check(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}
}
