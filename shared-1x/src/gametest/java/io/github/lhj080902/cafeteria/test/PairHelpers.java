package io.github.lhj080902.cafeteria.test;

import io.github.lhj080902.cafeteria.Modules;
import net.minecraft.client.gui.components.AbstractButton;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.impl.client.gametest.threading.NetworkSynchronizer;
import net.minecraft.Util;
import net.minecraft.util.TimeSource;
import net.minecraft.client.Camera;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.LockSupport;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.Options;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.client.gui.components.events.GuiEventListener;

import static io.github.lhj080902.cafeteria.test.Checks.*;
import static io.github.lhj080902.cafeteria.test.HudTests.*;
import static io.github.lhj080902.cafeteria.test.WorldTests.*;

/**
 * 1.20.1 과 1.21.4 의 게임 테스트가 함께 쓰는 판 의존 도우미 (26.x 는 shared-26 의 같은 이름 클래스).
 * 공통 코드(shared/src/gametest)와 이 폴더의 테스트는 이것을 import static 으로 이름만 불러 쓴다.
 * Inputs 가 넘기는 입력도 여기서 보낸다 (click, release, drag, pressButton, pressHeld. 휠(scroll)은 두 판이 달라 판마다 있는 TreeHelpers 에 있다).
 * 같은 이름은 판마다 한 클래스에만 있다.
 */
final class PairHelpers {
	private PairHelpers() {
	}

	static List<String> readChat(Minecraft minecraft) {
		ChatComponent chat = minecraft.gui.getChat();
		List<String> messages = new ArrayList<>();

		try {
			for (Field field : ChatComponent.class.getDeclaredFields()) {
				if (!List.class.isAssignableFrom(field.getType())) {
					continue;
				}

				field.setAccessible(true);

				for (Object entry : (List<?>) field.get(chat)) {
					if (entry instanceof GuiMessage message) {
						messages.add(message.content().getString());
					}
				}
			}
		} catch (IllegalAccessException e) {
			throw new AssertionError("채팅 메시지를 읽을 수 없습니다", e);
		}

		return messages;
	}

	/** 두 줄 목록이 같은 줄 객체를 같은 순서로 가지고 있는지 (줄은 record 라서 내용이 같아도 다른 객체일 수 있다). */
	static boolean sameLines(List<GuiMessage.Line> lines, List<GuiMessage.Line> expected) {
		if (lines.size() != expected.size()) {
			return false;
		}

		for (int i = 0; i < lines.size(); i++) {
			if (lines.get(i) != expected.get(i)) {
				return false;
			}
		}

		return true;
	}

	/** 조작 설정의 키 줄 하나가 보이는 모습: 키 버튼의 글자, 빨간 [ ] 인지, 툴팁 글자 (공백 없이, 없으면 빈 글자). */
	record ControlsKeyShown(String text, boolean red, String tooltip) {
	}

	/** 위와 같고, 휠은 wheel 이 돌린다 (그 뒤 그 틱을 보낸다). up 은 휠을 위로 돌렸는지 (바뀐 방향 -1, 아니면 +1), move 는 실패 메시지에 쓰는 이름. */
	static void cycleHotbarWith(ClientGameTestContext context, TestServerContext server, ClickRecorder clicks, String move, Runnable wheel, boolean up, int row, int[] layout, int... swappedRows) {
		int slot = selectedSlot(context);
		List<ItemStack> hotbar = context.computeOnClient(minecraft -> {
			List<ItemStack> stacks = new ArrayList<>();

			for (int column = 0; column < 9; column++) {
				stacks.add(minecraft.player.getInventory().getItem(column).copy());
			}

			return stacks;
		});
		long before = context.computeOnClient(minecraft -> Util.getMillis());
		wheel.run();
		context.waitTick();
		int[] rows = cycleRows(context);
		check(rows[0] == row && rows[1] == row, move + " 뒤 그 틱에 핫바가 줄 " + row + " 로 가지 않았습니다 (지금 줄, 가고 싶은 줄): " + Arrays.toString(rows));
		int[] shown = clientLayout(context);
		check(Arrays.equals(shown, layout), move + " 뒤 인벤토리 배치가 다릅니다: " + Arrays.toString(shown) + " (기대 " + Arrays.toString(layout) + ")");
		check(selectedSlot(context) == slot, move + " 에 핫바 선택 칸이 움직였습니다: " + slot + " → " + selectedSlot(context));
		boolean[] animation = context.computeOnClient(minecraft -> {
			boolean previous = true;

			for (int column = 0; column < 9; column++) {
				previous &= ItemStack.matches(Modules.HOTBAR_CYCLE.previousStack(column), hotbar.get(column));
			}

			long switched = Modules.HOTBAR_CYCLE.switchedAtMillis();
			return new boolean[] {previous, switched >= before && switched <= Util.getMillis(), Modules.HOTBAR_CYCLE.switchDirection() == (up ? -1 : 1)};
		});
		check(animation[0] && animation[1] && animation[2], move + " 뒤 애니메이션이 쓰는 값이 다릅니다 (바뀌기 전 핫바, 바뀐 시각, 방향): " + Arrays.toString(animation));

		// 클릭이 서버에 닿아 처리되는 데 몇 틱 걸린다. 그 뒤로 더 보낸 클릭이 없는지도 보려고 조금 더 기다린다.
		for (int tick = 0; tick < 40 && !Arrays.equals(serverLayout(server), layout); tick++) {
			context.waitTick();
		}

		int[] serverShown = serverLayout(server);
		check(Arrays.equals(serverShown, layout), move + " 뒤 서버의 인벤토리 배치가 다릅니다: " + Arrays.toString(serverShown) + " (기대 " + Arrays.toString(layout) + ")");
		context.waitTicks(3);
		List<String> sent = clicks.take();
		List<String> expected = swapClicks(swappedRows);
		check(sent.equals(expected), move + " 에 서버로 보낸 클릭이 다릅니다 (" + sent.size() + "번, 기대 " + expected.size() + "번): " + sent);
		int[] settled = clientLayout(context);
		check(Arrays.equals(settled, layout), move + " 뒤 서버와 주고받고 나니 인벤토리 배치가 바뀌었습니다: " + Arrays.toString(settled));
	}

	/** 두 스크린샷에서 GUI 좌표 상자 area 안의 픽셀 가운데 색이 다른 것의 수. skip 상자 안의 픽셀은 세지 않는다. 상자는 {x, y, 너비, 높이}. */
	static int differentPixels(ClientGameTestContext context, BufferedImage first, BufferedImage second, int[] area, int[]... skip) {
		int scale = context.computeOnClient(minecraft -> (int) minecraft.getWindow().getGuiScale());
		int count = 0;

		for (int y = Math.max(0, area[1] * scale); y < Math.min(first.getHeight(), (area[1] + area[3]) * scale); y++) {
			for (int x = Math.max(0, area[0] * scale); x < Math.min(first.getWidth(), (area[0] + area[2]) * scale); x++) {
				if (((first.getRGB(x, y) ^ second.getRGB(x, y)) & 0xFFFFFF) != 0 && !insideAny(x / scale, y / scale, skip)) {
					count++;
				}
			}
		}

		return count;
	}

	/**
	 * 클라이언트가 서버로 보내는 인벤토리 클릭(ServerboundContainerClickPacket)을 "메뉴:칸:버튼:종류" 로 받아 적는다.
	 * 접속의 Netty 파이프라인 맨 끝에 끼워서 보내는 패킷을 다른 처리보다 먼저 본다. 접속(Connection)의 채널 필드는 배포 환경에서 이름이 바뀌므로 형식으로 찾는다.
	 * 패킷은 네트워크 스레드에서 지나가므로 목록은 잠가서 쓴다. 다 쓰면 close 로 뺀다.
	 */
	static final class ClickRecorder extends ChannelOutboundHandlerAdapter implements AutoCloseable {
		private final List<String> clicks = new ArrayList<>();
		private final Channel channel;

		ClickRecorder(ClientGameTestContext context) {
			channel = context.computeOnClient(minecraft -> (Channel) fieldOfType(minecraft.getConnection().getConnection(), Channel.class));
			channel.pipeline().addLast("cafeteria_gametest_clicks", this);
		}

		@Override
		public void write(ChannelHandlerContext handler, Object message, ChannelPromise promise) throws Exception {
			if (message instanceof ServerboundContainerClickPacket click) {
				synchronized (clicks) {
					clicks.add(click.getContainerId() + ":" + click.getSlotNum() + ":" + click.getButtonNum() + ":" + click.getClickType());
				}
			}

			super.write(handler, message, promise);
		}

		/** 지금까지 받아 적은 클릭을 돌려주고 비운다. */
		List<String> take() {
			synchronized (clicks) {
				List<String> taken = List.copyOf(clicks);
				clicks.clear();
				return taken;
			}
		}

		@Override
		public void close() {
			channel.pipeline().remove(this);
		}
	}

	/** 방향키 key 를 눌렀다 떼고 (shift 면 Shift 를 누른 채로, 틱은 보내지 않는다) 선택한 FPS 가 (dx, dy) 만큼 옮겨 갔는지 본다. */
	static void checkArrowMove(ClientGameTestContext context, TestInput input, int key, boolean shift, int dx, int dy) {
		int[] before = position(context, Modules.FPS);

		if (shift) {
			input.holdShift();
		}

		input.holdKey(key);
		input.releaseKey(key);

		if (shift) {
			input.releaseShift();
		}

		int[] after = position(context, Modules.FPS);
		check(after[0] == before[0] + dx && after[1] == before[1] + dy,
			(shift ? "Shift+" : "") + "방향키로 " + Math.abs(dx + dy) + "픽셀 이동하지 않았습니다: " + Arrays.toString(before) + " → " + Arrays.toString(after));
	}

	static boolean overlayShows(ClientGameTestContext context, String key) {
		return overlayShows(context, Component.translatable(key));
	}

	/**
	 * 핫바 위 알림이 이 글인지. 알림 글자는 Gui 의 비공개 필드이고 배포 환경에서는 이름이 바뀌므로,
	 * Component 형식의 필드(알림, 제목, 부제목) 가운데 그 글과 같은 것이 있는지 본다.
	 */
	static boolean overlayShows(ClientGameTestContext context, Component message) {
		return context.computeOnClient(minecraft -> {
			for (Field field : Gui.class.getDeclaredFields()) {
				if (field.getType() == Component.class && !java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
					try {
						field.setAccessible(true);

						if (message.equals(field.get(minecraft.gui))) {
							return true;
						}
					} catch (IllegalAccessException e) {
						throw new AssertionError("핫바 위 알림을 읽을 수 없습니다", e);
					}
				}
			}

			return false;
		});
	}

	/** 핫바 위 알림을 비운다. 다음 알림이 새로 뜬 것인지 볼 수 있게. */
	static void clearOverlayMessage(ClientGameTestContext context) {
		context.runOnClient(minecraft -> minecraft.gui.setOverlayMessage(Component.empty(), false));
	}

	/**
	 * 엔티티의 체력바 기준점(키보다 0.5칸 위)이 화면의 어디에 오는지를 그리는 코드와 따로 구한다 (GUI 좌표 x, y 와 카메라 앞쪽으로의 거리).
	 * 카메라의 방향 벡터와 시야각만 쓴다. zoom 은 줌 배율(없으면 1), lift 는 기준점을 더 올리는 높이(블록, 없으면 0).
	 * 가만히 서 있을 때만 맞는다 (걷는 흔들림과 달리기 시야각 보정은 넣지 않았다).
	 */
	static double[] expectedHealthBarPoint(ClientGameTestContext context, int entityId, double zoom, double lift) {
		return context.computeOnClient(minecraft -> {
			Entity entity = minecraft.level.getEntity(entityId);
			Camera camera = minecraft.gameRenderer.getMainCamera();
			Vec3 offset = entity.position().add(0.0, entity.getBbHeight() + 0.5 + lift, 0.0).subtract(camera.getPosition());
			double depth = offset.dot(new Vec3(camera.getLookVector()));
			double up = offset.dot(new Vec3(camera.getUpVector()));
			double right = -offset.dot(new Vec3(camera.getLeftVector()));
			double tangent = Math.tan(Math.toRadians(minecraft.options.fov().get() / zoom) / 2.0);
			double aspect = (double) minecraft.getWindow().getWidth() / minecraft.getWindow().getHeight();
			double width = minecraft.getWindow().getGuiScaledWidth();
			double height = minecraft.getWindow().getGuiScaledHeight();
			return new double[] {width / 2.0 + right / (depth * tangent * aspect) * width / 2.0, height / 2.0 - up / (depth * tangent) * height / 2.0, depth};
		});
	}

	/** 창 크기를 바꿔 GUI 를 width x height 로 만들고 test 를 돌린 뒤 되돌린다. GUI 배율을 1 로 두므로 창 크기가 곧 GUI 크기다. */
	static void withGuiSize(ClientGameTestContext context, TestInput input, int width, int height, Runnable test) {
		int[] window = context.computeOnClient(minecraft -> new int[] {minecraft.getWindow().getWidth(), minecraft.getWindow().getHeight()});
		int scale = context.computeOnClient(minecraft -> minecraft.options.guiScale().get());
		context.runOnClient(minecraft -> minecraft.options.guiScale().set(1));
		input.resizeWindow(width, height);
		context.waitTicks(2);

		try {
			int[] gui = guiSize(context);
			check(gui[0] == width && gui[1] == height, "GUI 크기를 " + width + "x" + height + " 로 바꾸지 못했습니다: " + Arrays.toString(gui));
			test.run();
		} finally {
			// 창을 먼저 되돌린다. 작은 창에서는 배율이 그 창의 최댓값으로 깎인다.
			input.resizeWindow(window[0], window[1]);
			context.waitTicks(2);
			context.runOnClient(minecraft -> {
				minecraft.options.guiScale().set(scale);
				minecraft.resizeDisplay();
			});
			context.waitTicks(2);
		}
	}

	/** GUI 배율 옵션을 scale 로 바꾸고 화면을 그 배율로 다시 놓는다 (클라이언트 스레드에서 부른다). */
	static void setGuiScale(Minecraft minecraft, int scale) {
		minecraft.options.guiScale().set(scale);
		minecraft.resizeDisplay();
	}

	/**
	 * Util.getMillis() 가 millis 를 돌려주게 시계를 멈추고 스크린샷을 찍는다. 시각으로 움직이는 그림(핫바 빠른 변경의 애니메이션과 줄 표시, 화면의 움직임)의 정해진 순간을 찍을 때 쓴다.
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

	/** 누르고 있는 키가 되풀이해서 들어온 입력을 보낸다. */
	static void repeatKey(ClientGameTestContext context, int key) {
		context.runOnClient(minecraft -> minecraft.keyboardHandler.keyPress(minecraft.getWindow().getWindow(), key, 0, GLFW.GLFW_REPEAT, 0));
	}

	/** 열린 화면에서 그 자리를 덮는 위젯. (26.4 의 getChildAt 은 키보드를 쓰는 동안 아무것도 찾지 못한다.) */
	static AbstractWidget widgetAt(Minecraft minecraft, int x, int y) {
		for (var child : minecraft.screen.children()) {
			if (child instanceof AbstractWidget widget && x >= widget.getX() && x < widget.getX() + widget.getWidth() && y >= widget.getY() && y < widget.getY() + widget.getHeight()) {
				return widget;
			}
		}

		throw new AssertionError("위젯이 없는 자리입니다: " + x + ", " + y);
	}

	static int selectedSlot(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> minecraft.player.getInventory().selected);
	}

	static float cameraYaw(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> minecraft.gameRenderer.getMainCamera().getYRot());
	}

	/** 빈 채팅 화면. 26.x 는 인수가 하나 더 있다. */
	static ChatScreen chatScreen(String text) {
		return new ChatScreen(text);
	}

	/** 위젯에 달린 툴팁. 없으면 null. */
	static Tooltip tooltipOf(AbstractWidget widget) {
		return widget.getTooltip();
	}

	/** 플레이어 목록(소셜 상호작용) 키. 26.4 는 keyOtherPlayers 다. */
	static KeyMapping socialKey(Options options) {
		return options.keySocialInteractions;
	}

	/** 누르면 채팅창에 command 를 넣는 클릭 동작. */
	static ClickEvent suggestCommand(String command) {
		return new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, command);
	}

	/** Inputs.mouseClicked 를 1.x 의 방법으로 넘긴다. */
	static boolean click(GuiEventListener target, double x, double y, int button) {
		return target.mouseClicked(x, y, button);
	}

	/** Inputs.mouseReleased 를 1.x 의 방법으로 넘긴다. */
	static boolean release(GuiEventListener target, double x, double y, int button) {
		return target.mouseReleased(x, y, button);
	}

	/** Inputs.mouseDragged 를 1.x 의 방법으로 넘긴다. */
	static boolean drag(GuiEventListener target, double x, double y, int button, double dragX, double dragY) {
		return target.mouseDragged(x, y, button, dragX, dragY);
	}

	/** Inputs.press 를 1.x 의 방법으로 넘긴다. */
	static void pressButton(AbstractButton button) {
		button.onPress();
	}

	/** Inputs.pressKeyWithModifiers 를 1.x 의 방법으로 넘긴다. */
	static void pressHeld(ClientGameTestContext context, TestInput input, int key) {
		input.pressKey(key);
	}

	/**
	 * 게임이 스스로 서버에서 나가기를 기다리는 일을 감싼다. 게임 테스트 API 4.1.1 은 서버가 보낸 패킷이 모두 닿을 때까지 게임을 세워 두는데,
	 * 나가는 바로 그때 서버 스레드가 보낸 패킷은 닿을 곳이 없어서 10초 뒤에 실패한다 ("Network synchronizer in invalid state").
	 * 테스트 스레드가 나가게 하면 서버가 쉬고 있을 때라 괜찮다. 월드에서 나온 뒤에는 기다리던 패킷을 잊게 한다. 26.x 의 API 에는 이 기다림이 없다.
	 */
	static void leavingByItself(Runnable waiting) {
		AtomicBoolean left = new AtomicBoolean();
		Thread forget = new Thread(() -> {
			while (!left.get()) {
				if (Minecraft.getInstance().level == null) {
					NetworkSynchronizer.CLIENTBOUND.reset();
				}

				LockSupport.parkNanos(50_000_000L);
			}
		}, "forget-late-packets");
		forget.setDaemon(true);
		forget.start();

		try {
			waiting.run();
		} finally {
			left.set(true);
		}
	}
}
