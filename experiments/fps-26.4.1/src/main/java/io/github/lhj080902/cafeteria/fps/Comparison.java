package io.github.lhj080902.cafeteria.fps;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.device.DeviceInfo;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;

import java.util.Arrays;
import java.util.Locale;

/**
 * 같은 자리에서 끈 것과 켠 것을 번갈아 재서 견준다 (/cafefps test).
 * 사람이 오가는 서버에서는 장면이 계속 바뀌므로 한 번씩 길게 재지 않고, 3초씩 끔-켬-켬-끔 차례로 여덟 번 잰다.
 */
public final class Comparison {
	private static final boolean[] ORDER = {false, true, true, false, false, true, true, false};
	private static final long SEGMENT = 3_000_000_000L;
	/** 바꾼 직후의 프레임은 앞의 것이 섞이므로 세지 않는다. */
	private static final long SETTLE = 500_000_000L;
	private static final int UNLIMITED = 260;

	private static Comparison running;

	/** 끔, 켬. */
	private final Side[] sides = {new Side(), new Side()};
	private final boolean modelsBefore = ItemModelWriter.enabled();
	private final boolean hitboxesBefore = HitboxFilter.enabled();
	private int segment = -1;
	private long segmentStart;
	private long lastFrame;
	private long lastItemNanos;
	private long lastItemQuads;
	private long lastFastQuads;

	private static final class Side {
		private long[] frames = new long[4096];
		private int count;
		private long total;
		private long itemNanos;
		private long itemQuads;
		private long fastQuads;

		private void add(long nanos, long items, long quads, long fast) {
			if (count == frames.length) {
				frames = Arrays.copyOf(frames, count * 2);
			}

			frames[count++] = nanos;
			total += nanos;
			itemNanos += items;
			itemQuads += quads;
			fastQuads += fast;
		}

		private double fps() {
			return total == 0 ? 0.0 : count * 1.0E9 / total;
		}

		/** 가장 느린 1% 프레임의 평균 FPS. */
		private double low() {
			if (count == 0) {
				return 0.0;
			}

			long[] sorted = Arrays.copyOf(frames, count);
			Arrays.sort(sorted);
			int slow = Math.max(1, count / 100);
			long sum = 0;

			for (int i = count - slow; i < count; i++) {
				sum += sorted[i];
			}

			return sum == 0 ? 0.0 : slow * 1.0E9 / sum;
		}

		private double itemMillis() {
			return count == 0 ? 0.0 : itemNanos / 1.0E6 / count;
		}

		private long quads() {
			return count == 0 ? 0 : itemQuads / count;
		}

		/** 빠른 길로 그린 면의 비율(%). */
		private long fastPercent() {
			return itemQuads == 0 ? 0 : fastQuads * 100 / itemQuads;
		}
	}

	private Comparison() {
	}

	public static void start() {
		if (running != null) {
			say(Component.literal("[Cafeteria FPS] 이미 재고 있습니다."));
			return;
		}

		if (!ItemModelWriter.supported()) {
			say(Component.literal("[Cafeteria FPS] 함께 쓰는 Sodium 과 맞지 않아 3D 모델을 원래 방식으로 그리고 있어서 견줄 것이 없습니다."));
			return;
		}

		running = new Comparison();
		say(Component.literal("[Cafeteria FPS] 24초 동안 끈 것과 켠 것을 번갈아 잽니다. 움직이지 말고 화면도 그대로 두세요."));
	}

	public static boolean isRunning() {
		return running != null;
	}

	/** 프레임을 그리기 시작할 때마다 불린다. */
	public static void frame() {
		if (running != null) {
			running.next(System.nanoTime());
		}
	}

	private void next(long now) {
		Minecraft minecraft = Minecraft.getInstance();

		if (minecraft.level == null || minecraft.gui.screen() != null && segment >= 0) {
			end("재는 동안 화면이 바뀌어서 그만뒀습니다. 다시 해 주세요.");
			return;
		}

		// 채팅창에서 명령어를 쳤으므로 그 화면이 닫힌 다음부터 잰다.
		if (minecraft.gui.screen() != null) {
			return;
		}

		// 리소스를 다시 읽는 중이거나, 창이 뒤에 있어서 게임(또는 Cafeteria 의 백그라운드 절약)이 프레임을 줄이는 동안에는 재지 않는다.
		if (minecraft.gui.overlay() != null || minecraft.getFramerateLimitTracker().getFramerateLimit() < minecraft.options.framerateLimit().get()) {
			end("게임이 프레임을 줄이고 있어서 그만뒀습니다. 게임 창을 앞에 두고 다시 해 주세요.");
			return;
		}

		if (segment < 0 || now - segmentStart >= SEGMENT) {
			if (++segment == ORDER.length) {
				Component report = report(minecraft);
				end(null);
				say(report);
				return;
			}

			FpsTestMod.setEnabled(ORDER[segment]);
			segmentStart = now;
			minecraft.gui.hud.setOverlayMessage(Component.literal("재는 중 " + (segment + 1) + "/" + ORDER.length), false);
		} else if (now - segmentStart > SETTLE) {
			sides[ORDER[segment] ? 1 : 0].add(now - lastFrame, FrameStats.itemNanos() - lastItemNanos, FrameStats.itemQuads() - lastItemQuads, FrameStats.fastQuads() - lastFastQuads);
		}

		lastFrame = now;
		lastItemNanos = FrameStats.itemNanos();
		lastItemQuads = FrameStats.itemQuads();
		lastFastQuads = FrameStats.fastQuads();
	}

	private void end(String problem) {
		running = null;
		ItemModelWriter.setEnabled(modelsBefore);
		HitboxFilter.setEnabled(hitboxesBefore);

		if (problem != null) {
			say(Component.literal("[Cafeteria FPS] " + problem));
		}
	}

	private Component report(Minecraft minecraft) {
		Side off = sides[0];
		Side on = sides[1];
		int entities = 0;

		for (var ignored : minecraft.level.entitiesForRendering()) {
			entities++;
		}

		DeviceInfo device = RenderSystem.getDevice().getDeviceInfo();
		int limit = minecraft.options.framerateLimit().get();
		String text = String.format(Locale.ROOT, "끔 %.0f FPS (느린 1%% %.0f) → 켬 %.0f FPS (느린 1%% %.0f), %+.0f%%\n3D 모델 계산 %.2f ms → %.2f ms (프레임마다 면 %,d개, 빠른 길 %d%%), 엔티티 %d개\n%s · %s · %dx%d · 시야 %d%s%s",
			off.fps(), off.low(), on.fps(), on.low(), off.fps() == 0.0 ? 0.0 : (on.fps() / off.fps() - 1.0) * 100.0,
			off.itemMillis(), on.itemMillis(), on.quads(), on.fastPercent(), entities,
			device.name(), device.backendName(), minecraft.getWindow().getWidth(), minecraft.getWindow().getHeight(), minecraft.options.renderDistance().get(),
			FabricLoader.getInstance().isModLoaded("sodium") ? " · Sodium" : "", FabricLoader.getInstance().isModLoaded("iris") ? " · Iris" : "");

		if (on.quads() > 0 && on.fastPercent() == 0) {
			text += "\n주의: 셰이더가 켜져 있으면 3D 모델을 원래 방식으로 그려서 차이가 없습니다. 셰이더를 끄고 다시 재 보세요.";
		}

		if (minecraft.options.enableVsync().get() || limit < UNLIMITED) {
			text += "\n주의: " + (minecraft.options.enableVsync().get() ? "수직 동기화가 켜져 있어" : "최대 프레임이 " + limit + " 로 정해져 있어") + " 차이가 작게 나올 수 있습니다. 비디오 설정에서 풀고 다시 재 보세요.";
		}

		FpsTestMod.LOGGER.info("앞뒤 재기 결과\n{}", text);
		String copied = text;
		return Component.literal("[Cafeteria FPS] 결과\n" + text + "\n")
			.append(Component.literal("[결과 복사]").withStyle(style -> style.withColor(ChatFormatting.GOLD).withClickEvent(new ClickEvent.CopyToClipboard(copied))));
	}

	private static void say(Component message) {
		Minecraft.getInstance().gui.hud.getChat().addClientSystemMessage(message);
	}
}
