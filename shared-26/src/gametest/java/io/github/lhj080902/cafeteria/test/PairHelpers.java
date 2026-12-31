package io.github.lhj080902.cafeteria.test;

import io.github.lhj080902.cafeteria.Modules;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.components.AbstractButton;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.util.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.sdl.SDLKeycode;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.client.gui.components.events.GuiEventListener;

import static io.github.lhj080902.cafeteria.test.Checks.*;
import static io.github.lhj080902.cafeteria.test.HudTests.*;
import static io.github.lhj080902.cafeteria.test.TreeHelpers.*;
import static io.github.lhj080902.cafeteria.test.WorldTests.*;

/**
 * 26.3 과 26.4 의 게임 테스트가 함께 쓰는 판 의존 도우미 (1.x 는 shared-1x 의 같은 이름 클래스).
 * 공통 코드(shared/src/gametest)와 이 폴더의 테스트는 이것을 import static 으로 이름만 불러 쓴다.
 * Inputs 가 넘기는 입력도 여기서 보낸다 (click, release, drag, scroll, pressButton, pressHeld. 이벤트를 만드는 mouse, key 는 두 판이 달라 판마다 있는 TreeHelpers 에 있다).
 * Inputs.item 이 쓰는 명령어의 아이템 문법(damagedItem)도 여기 있다.
 * 같은 이름은 판마다 한 클래스에만 있다.
 */
final class PairHelpers {
	private PairHelpers() {
	}

	/** 받은 지형을 다 그릴 때까지 기다린다. all 이면 시야 안의 청크가 다 올 때까지도 기다린다. connection 은 전용 서버의 connect() 가 준 것이다. */
	static void waitForTerrain(AutoCloseable connection, boolean all) {
		((TestServerConnection) connection).waitForChunksRender(all);
	}

	/** 26.x 의 테스트 도구는 보낸 패킷을 세지 않는다 (까닭은 shared-1x 의 같은 이름에). */
	static void forgetLostPackets() {
	}

	static List<String> readChat(Minecraft minecraft) {
		ChatComponent chat = minecraft.gui.hud.getChat();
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

	/** 위젯에 달린 툴팁. 없으면 null. 26.3 의 위젯은 툴팁을 WidgetTooltipHolder 에 넣고 꺼내는 메서드를 두지 않아서 그 칸을 형식으로 찾는다. */
	static net.minecraft.client.gui.components.Tooltip tooltipOf(AbstractWidget widget) {
		return ((net.minecraft.client.gui.components.WidgetTooltipHolder) fieldOfType(widget, net.minecraft.client.gui.components.WidgetTooltipHolder.class)).get();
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

	/** 그 자리에서 색이 눈에 띄게(8 넘게) 달라진 픽셀 수. */
	static int changedPixels(ClientGameTestContext context, BufferedImage first, BufferedImage second, int[] area) {
		int scale = context.computeOnClient(minecraft -> (int) minecraft.getWindow().getGuiScale());
		int count = 0;

		for (int y = area[1] * scale; y < (area[1] + area[3]) * scale; y++) {
			for (int x = area[0] * scale; x < (area[0] + area[2]) * scale; x++) {
				count += near(first.getRGB(x, y), second.getRGB(x, y), 8) ? 0 : 1;
			}
		}

		return count;
	}

	/** 두 스크린샷에서 GUI 좌표 상자 area 안의 픽셀 가운데 색이 다른 것의 수. skip 상자 안의 픽셀은 세지 않는다. 상자는 {x, y, 너비, 높이}. */
	static int differentPixels(ClientGameTestContext context, BufferedImage first, BufferedImage second, int[] area, int[]... skip) {
		int scale = context.computeOnClient(minecraft -> (int) minecraft.getWindow().getGuiScale());
		int count = 0;

		for (int y = Math.max(0, area[1] * scale); y < Math.min(first.getHeight(), (area[1] + area[3]) * scale); y++) {
			for (int x = Math.max(0, area[0] * scale); x < Math.min(first.getWidth(), (area[0] + area[2]) * scale); x++) {
				if (((first.getRGB(x, y) ^ second.getRGB(x, y)) & 0x00FFFFFF) != 0 && !insideAny(x / scale, y / scale, skip)) {
					count++;
				}
			}
		}

		return count;
	}

	/**
	 * 클라이언트가 서버로 보내는 인벤토리 클릭(ServerboundContainerClickPacket)을 "메뉴:칸:버튼:종류" 로 받아 적는다.
	 * 접속의 Netty 파이프라인 맨 끝에 끼워서 보내는 패킷을 다른 처리보다 먼저 본다. 접속(Connection)의 채널 필드는 형식으로 찾는다.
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
					clicks.add(click.containerId() + ":" + click.slotNum() + ":" + click.buttonNum() + ":" + click.containerInput());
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

	/**
	 * 두 스크린샷에서 상자(x, y, 너비, 높이) 안의 색이 뚜렷이 다른 픽셀 수: 빨강·초록·파랑 가운데 하나라도 32 이상 차이 나는 픽셀.
	 * 틱을 멈춰도 화면의 색은 찍을 때마다 조금씩(CI 에서 1~15) 흔들려서, 조금이라도 다른 픽셀을 세면 글자가 없는 상자에서도 10~360 개가 나온다.
	 * 글자는 훨씬 크게 다르다 (흰 글자와 배경은 100 이상, 흰 글자와 검은 글자는 255).
	 */
	static int changedPixels(BufferedImage before, BufferedImage after, int[] box) {
		int count = 0;

		for (int y = Math.max(0, box[1]); y < Math.min(before.getHeight(), box[1] + box[3]); y++) {
			for (int x = Math.max(0, box[0]); x < Math.min(before.getWidth(), box[0] + box[2]); x++) {
				int first = before.getRGB(x, y);
				int second = after.getRGB(x, y);

				if (Math.abs((first >> 16 & 0xFF) - (second >> 16 & 0xFF)) >= 32 || Math.abs((first >> 8 & 0xFF) - (second >> 8 & 0xFF)) >= 32
					|| Math.abs((first & 0xFF) - (second & 0xFF)) >= 32) {
					count++;
				}
			}
		}

		return count;
	}

	/** 방향키 key 를 눌렀다 떼고 (shift 면 Shift 를 누른 채로, 틱은 보내지 않는다) 선택한 FPS 가 (dx, dy) 만큼 옮겨 갔는지 본다. */
	static void checkArrowMove(ClientGameTestContext context, TestInput input, int key, boolean shift, int dx, int dy) {
		int[] before = position(context, Modules.FPS);

		if (shift) {
			input.holdShift();
		}

		// 26.3 의 TestInput 은 키 이벤트에 조합 키를 싣지 않으므로 (heldModifiers) 바닐라 KeyboardHandler 로 바로 보낸다. pressKeyWithModifiers 와 같고 틱만 보내지 않는다.
		context.runOnClient(minecraft -> {
			KeyEvent event = key(key, heldModifiers(minecraft));
			minecraft.keyboardHandler.keyPress(minecraft.getWindow().handle(), InputConstants.PRESS, event);
			minecraft.keyboardHandler.keyPress(minecraft.getWindow().handle(), InputConstants.RELEASE, event);
		});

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
	 * 핫바 위 알림이 이 글인지. 알림 글자는 Hud 의 비공개 필드라서,
	 * Component 형식의 필드(알림, 제목, 부제목) 가운데 그 글과 같은 것이 있는지 본다.
	 */
	static boolean overlayShows(ClientGameTestContext context, Component message) {
		return context.computeOnClient(minecraft -> {
			for (Field field : Hud.class.getDeclaredFields()) {
				if (field.getType() == Component.class && !java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
					try {
						field.setAccessible(true);

						if (message.equals(field.get(minecraft.gui.hud))) {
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
		context.runOnClient(minecraft -> minecraft.gui.hud.setOverlayMessage(Component.empty(), false));
	}

	/**
	 * 엔티티의 체력바 기준점(키보다 0.5칸 위)이 화면의 어디에 오는지를 그리는 코드와 따로 구한다 (GUI 좌표 x, y 와 카메라 앞쪽으로의 거리).
	 * 카메라의 방향 벡터와 시야각만 쓴다. zoom 은 줌 배율(없으면 1), lift 는 기준점을 더 올리는 높이(블록, 없으면 0).
	 * 가만히 서 있을 때만 맞는다 (걷는 흔들림과 달리기 시야각 보정은 넣지 않았다).
	 */
	static double[] expectedHealthBarPoint(ClientGameTestContext context, int entityId, double zoom, double lift) {
		return context.computeOnClient(minecraft -> {
			Entity entity = minecraft.level.getEntity(entityId);
			Camera camera = minecraft.gameRenderer.mainCamera();
			Vec3 offset = entity.position().add(0.0, entity.getBbHeight() + 0.5 + lift, 0.0).subtract(camera.position());
			double depth = offset.dot(new Vec3(camera.forwardVector()));
			double up = offset.dot(new Vec3(camera.upVector()));
			double right = -offset.dot(new Vec3(camera.leftVector()));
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
				minecraft.resizeGui();
			});
			context.waitTicks(2);
		}
	}

	/** GUI 배율 옵션을 scale 로 바꾸고 화면을 그 배율로 다시 놓는다 (클라이언트 스레드에서 부른다). */
	static void setGuiScale(Minecraft minecraft, int scale) {
		minecraft.options.guiScale().set(scale);
		minecraft.resizeGui();
	}

	/** Util.getMillis() 가 millis 를 돌려주게 시계를 멈추고 스크린샷을 한 장 찍는다 (PairWorldTests.screenshotsAt). */
	static Path screenshotAt(ClientGameTestContext context, String name, long millis) {
		return PairWorldTests.screenshotsAt(context, new PairWorldTests.Frame(name, millis, null))[0];
	}

	/** 누르고 있는 키가 되풀이해서 들어온 입력을 보낸다. */
	static void repeatKey(ClientGameTestContext context, int key) {
		context.runOnClient(minecraft -> minecraft.keyboardHandler.keyPress(minecraft.getWindow().handle(), InputConstants.REPEAT, key(key, heldModifiers(minecraft))));
	}

	/** 열린 화면에서 그 자리를 덮는 위젯. (26.4 의 getChildAt 은 키보드를 쓰는 동안 아무것도 찾지 못한다.) */
	static AbstractWidget widgetAt(Minecraft minecraft, int x, int y) {
		for (var child : minecraft.gui.screen().children()) {
			if (child instanceof AbstractWidget widget && x >= widget.getX() && x < widget.getX() + widget.getWidth() && y >= widget.getY() && y < widget.getY() + widget.getHeight()) {
				return widget;
			}
		}

		throw new AssertionError("위젯이 없는 자리입니다: " + x + ", " + y);
	}

	static int selectedSlot(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> minecraft.player.getInventory().getSelectedSlot());
	}

	static float cameraYaw(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> minecraft.gameRenderer.mainCamera().yRot());
	}

	/**
	 * TestInput 으로 누르고 있는 조합 키(holdShift·holdControl·holdAlt)를 실제 SDL 입력처럼 이벤트에 싣는 값 (왼쪽 키를 누른 것으로).
	 * 26.3 의 TestInput 은 키·마우스 이벤트에 조합 키를 싣지 않는다 (늘 0). 바닐라와 모드는 이벤트의 조합 키를 보므로,
	 * 조합 키를 누른 채 누르는 검사는 이 값을 실어 보낸다. 클라이언트 스레드에서 부른다.
	 */
	static int heldModifiers(Minecraft minecraft) {
		return (minecraft.hasShiftDown() ? SDLKeycode.SDL_KMOD_LSHIFT : 0)
			| (minecraft.hasControlDown() ? SDLKeycode.SDL_KMOD_LCTRL : 0)
			| (minecraft.hasAltDown() ? SDLKeycode.SDL_KMOD_LALT : 0);
	}

	/** 실제 키보드처럼(바닐라 KeyboardHandler 를 거쳐) key 를 눌렀다 뗀다. 누르고 있는 조합 키를 싣는다. */
	static void pressKeyWithModifiers(ClientGameTestContext context, int key) {
		context.runOnClient(minecraft -> {
			KeyEvent event = key(key, heldModifiers(minecraft));
			minecraft.keyboardHandler.keyPress(minecraft.getWindow().handle(), InputConstants.PRESS, event);
			minecraft.keyboardHandler.keyPress(minecraft.getWindow().handle(), InputConstants.RELEASE, event);
		});
		context.waitTick();
	}

	/** 빈 채팅 화면. */
	static ChatScreen chatScreen(String text) {
		return new ChatScreen(text, false);
	}

	/** 알림(토스트) 관리자. */
	static ToastManager toasts(Minecraft minecraft) {
		return minecraft.gui.toastManager();
	}

	/** 누르면 채팅창에 command 를 넣는 클릭 동작. */
	static ClickEvent suggestCommand(String command) {
		return new ClickEvent.SuggestCommand(command);
	}

	/** 그 물약이 든 투척용 물약. */
	static ItemStack splashPotion(Holder<Potion> potion) {
		return PotionContents.createItemStack(Items.SPLASH_POTION, potion);
	}

	/** Inputs.item 을 26.x 의 명령어 문법(데이터 구성요소)으로 만든다. */
	static String damagedItem(String id, int damage) {
		return id + "[damage=" + damage + "]";
	}

	/** Inputs.mouseClicked 를 26.x 의 방법으로 넘긴다. */
	static boolean click(GuiEventListener target, double x, double y, int button) {
		return target.mouseClicked(mouse(x, y, button), false);
	}

	/** Inputs.mouseReleased 를 26.x 의 방법으로 넘긴다. */
	static boolean release(GuiEventListener target, double x, double y, int button) {
		return target.mouseReleased(mouse(x, y, button));
	}

	/** Inputs.mouseDragged 를 26.x 의 방법으로 넘긴다. */
	static boolean drag(GuiEventListener target, double x, double y, int button, double dragX, double dragY) {
		return target.mouseDragged(mouse(x, y, button), dragX, dragY);
	}

	/** Inputs.mouseScrolled 를 26.x 의 방법으로 넘긴다. */
	static boolean scroll(GuiEventListener target, double x, double y, double amount) {
		return target.mouseScrolled(x, y, 0, amount);
	}

	/** Inputs.press 를 26.x 의 방법으로 넘긴다. */
	static void pressButton(AbstractButton button) {
		button.onPress(mouse(0, 0, InputConstants.MOUSE_BUTTON_LEFT));
	}

	/** Inputs.pressKeyWithModifiers 를 26.x 의 방법으로 넘긴다. */
	static void pressHeld(ClientGameTestContext context, TestInput input, int key) {
		pressKeyWithModifiers(context, key);
	}
}
