package io.github.lhj080902.cafeteria.test;

import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.fastpack.FastPack;
import io.github.lhj080902.cafeteria.fastpack.PackKeeper;
import io.github.lhj080902.cafeteria.fastpack.ServerPackOrder;
import io.github.lhj080902.cafeteria.gui.ModuleSettingsScreen;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import io.github.lhj080902.cafeteria.compat.Game;
import io.github.lhj080902.cafeteria.compat.Keys;

import static io.github.lhj080902.cafeteria.test.ChatTests.*;
import static io.github.lhj080902.cafeteria.test.Checks.*;
import static io.github.lhj080902.cafeteria.test.ScreenTests.*;

/**
 * 네 판이 함께 쓰는 게임 테스트: FastPack 과 리소스팩 목록.
 * 판마다 있는 CafeteriaClientGameTest.runTest 가 그 판의 차례대로 부른다.
 */
final class FastPackTests {
	private FastPackTests() {
	}

	/** 리소스를 다시 읽을 때마다 올라가는 수를 단다 (ServerResourcePackTest 와 같은 방식). 단 뒤에 일어난 것만 센다. */
	static AtomicInteger countReloads(ClientGameTestContext context) {
		AtomicInteger reloads = new AtomicInteger();
		context.runOnClient(minecraft -> ((ReloadableResourceManager) minecraft.getResourceManager())
			.registerReloadListener((ResourceManagerReloadListener) manager -> reloads.incrementAndGet()));
		return reloads;
	}

	/** 리소스팩 화면을 연다. 완료를 눌렀을 때의 처리는 바닐라의 설정 화면이 넘기는 것과 같다 (고른 팩을 적용하고 화면을 닫는다). ServerResourcePackTest 도 쓴다. */
	static void openPackScreen(ClientGameTestContext context) {
		context.runOnClient(minecraft -> Game.setScreen(new PackSelectionScreen(minecraft.getResourcePackRepository(), repository -> {
			minecraft.options.updateResourcePacks(repository);
			Game.setScreen(null);
		}, minecraft.getResourcePackDirectory(), Component.translatable("resourcePack.title"))));
		context.waitForScreen(PackSelectionScreen.class);
	}

	/**
	 * 열려 있는 리소스팩 화면의 완료를 누른다. 리소스를 다시 읽기 시작했으면 끝날 때까지 기다린다.
	 * 월드 안에서는 화면이 닫히고, 월드 밖에서는 바닐라가 타이틀 화면으로 돌려보낸다. ServerResourcePackTest 도 쓴다.
	 */
	static void clickDoneOnPackScreen(ClientGameTestContext context) {
		context.clickScreenButton("gui.done");
		context.waitTicks(20);
		context.waitFor(minecraft -> !Game.hasOverlay(), 2400);
		context.waitTicks(5);
		check(context.computeOnClient(minecraft -> minecraft.level == null ? Game.screen() instanceof TitleScreen : Game.screen() == null), "완료를 눌렀는데 리소스팩 화면이 닫히지 않았습니다");
	}

	/**
	 * 로그에 남기는 팩 주소와 오류 글에는 호스트만 남아야 한다. 경로와 쿼리에는 플레이어마다 다른 서명이 들어 있을 수 있고,
	 * 로그는 도움을 구할 때 그대로 붙여 넣는 파일이다. 자바의 오류 글에는 받으려던 주소가 통째로 들어가곤 하므로 그것도 본다.
	 */
	static void checkFastPackLogText() {
		String address = "https://player:secret@packs.example.org:8443/signed/pack.zip?token=abc123#part";
		String host;

		try {
			host = FastPack.host(java.net.URI.create(address).toURL());
		} catch (java.net.MalformedURLException e) {
			throw new AssertionError(e);
		}

		check("packs.example.org".equals(host), "로그에 남길 팩 주소가 호스트가 아닙니다: " + host);

		List<Throwable> errors = List.of(
			new java.io.FileNotFoundException(address),
			new java.io.IOException("Server returned HTTP response code: 403 for URL: " + address),
			new java.io.IOException("redirected from " + address + " to http://[::1]:8080/other/pack.zip?token=abc123"));

		for (Throwable error : errors) {
			String text = FastPack.safeText(error);
			check(text.contains("packs.example.org") && text.startsWith(error.getClass().getName()), "로그에 남길 오류 글에 오류의 종류나 호스트가 없습니다: " + text);

			for (String secret : List.of("player", "secret", "8443", "signed", "pack.zip", "token", "abc123", "part", "8080", "other")) {
				check(!text.contains(secret), "로그에 남길 오류 글에 팩 주소의 호스트가 아닌 부분(" + secret + ")이 남아 있습니다: " + text);
			}
		}

		check(FastPack.safeText(errors.get(2)).contains("[::1]"), "IPv6 주소로 된 호스트가 오류 글에 남지 않았습니다: " + FastPack.safeText(errors.get(2)));
		Throwable plain = new java.io.IOException("받은 크기가 맞지 않음 1/2");
		check(FastPack.safeText(plain).equals(plain.toString()), "주소가 없는 오류 글이 바뀌었습니다: " + FastPack.safeText(plain));
	}

	/**
	 * 남겨 둔 팩을 다루는 쪽(PackKeeper)과의 연결. 실제로 남겨 두는 코드 대신, 남겨 둔 팩이 있다고 답하고 정리 요청을 세는 가짜를 끼워서 본다:
	 * 상태 줄, 정리 버튼, "서버 재접속 때 유지"나 모듈을 끄는 순간의 정리, 그리고 미뤄 둔 리소스 다시 읽기를 틱마다 묻는지.
	 */
	static void checkFastPackKeeper(ClientGameTestContext context) {
		String server = "pack.example.org";
		AtomicInteger drops = new AtomicInteger();
		AtomicInteger tickEnds = new AtomicInteger();
		PackKeeper real = FastPack.keeper();
		PackKeeper fake = new PackKeeper() {
			@Override
			public String cafeteria$keptServer() {
				return server;
			}

			@Override
			public boolean cafeteria$dropKeptNow() {
				drops.incrementAndGet();
				return true;
			}

			@Override
			public CompletableFuture<Void> cafeteria$enterLocalWorld() {
				return null;
			}

			@Override
			public void cafeteria$reloadIfDeferred() {
				tickEnds.incrementAndGet();
			}
		};
		context.runOnClient(minecraft -> FastPack.setKeeper(fake));
		context.waitTicks(3);
		check(drops.get() == 0, "아무것도 끄지 않았는데 남겨 둔 팩을 정리했습니다: " + drops.get() + "번");
		// 미뤄 둔 리소스 다시 읽기는 틱의 끝에서 시작하므로, 틱마다 한 번씩 물어야 한다.
		check(tickEnds.get() >= 2 && tickEnds.get() <= 4, "3틱 동안 미뤄 둔 리소스 다시 읽기를 틱마다 한 번씩 묻지 않았습니다: " + tickEnds.get() + "번");
		check(server.equals(FastPack.keptServer()), "남겨 둔 팩의 서버 주소가 다릅니다: " + FastPack.keptServer());
		String status = context.computeOnClient(minecraft -> Modules.FASTPACK.status().getString());
		check(status.contains(server), "상태 줄에 남겨 둔 팩의 서버 주소가 없습니다: " + status);
		check(!Modules.FASTPACK.toJson().toString().contains(server), "남겨 둔 팩의 서버 주소가 설정 저장 내용에 들어갑니다: " + Modules.FASTPACK.toJson());

		// "게임을 다시 켜도 유지"만 끄면 남겨 둔 팩은 그대로 둔다.
		context.runOnClient(minecraft -> Modules.FASTPACK.restart.set(false));
		context.waitTicks(3);
		check(drops.get() == 0, "\"게임을 다시 켜도 유지\"만 껐는데 남겨 둔 팩을 정리했습니다: " + drops.get() + "번");

		// "서버 재접속 때 유지"를 끄는 순간 한 번 정리한다. 꺼져 있는 동안 되풀이하지 않고, 다시 켤 때에는 하지 않는다.
		context.runOnClient(minecraft -> Modules.FASTPACK.rejoin.set(false));
		context.waitTicks(5);
		check(drops.get() == 1, "\"서버 재접속 때 유지\"를 껐는데 남겨 둔 팩을 한 번 정리하지 않았습니다: " + drops.get() + "번");
		context.runOnClient(minecraft -> Modules.FASTPACK.rejoin.set(true));
		context.waitTicks(3);
		check(drops.get() == 1, "\"서버 재접속 때 유지\"를 다시 켰는데 남겨 둔 팩을 정리했습니다: " + drops.get() + "번");

		// 모듈을 끄는 것도 "서버 재접속 때 유지"를 끄는 것과 같다.
		context.runOnClient(minecraft -> Modules.FASTPACK.setEnabled(false));
		context.waitTicks(5);
		check(drops.get() == 2, "모듈을 껐는데 남겨 둔 팩을 한 번 정리하지 않았습니다: " + drops.get() + "번");
		context.runOnClient(minecraft -> {
			Modules.FASTPACK.setEnabled(true);
			Modules.FASTPACK.restart.reset();
		});
		context.waitTicks(3);
		check(drops.get() == 2, "모듈을 다시 켰는데 남겨 둔 팩을 정리했습니다: " + drops.get() + "번");

		// 설정 화면: 상태 줄에 서버 주소가 나오고, 정리 버튼이 정리를 요청한다.
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.FASTPACK));
		context.waitTicks(3);
		context.takeScreenshot("settings-fastpack-kept");
		context.clickScreenButton("cafeteria.action.fastpack_cleanup");
		check(drops.get() == 3, "정리 버튼을 눌렀는데 남겨 둔 팩을 정리하지 않았습니다: " + drops.get() + "번");
		context.setScreen(() -> null);
		context.waitFor(minecraft -> Game.screen() == null);
		context.runOnClient(minecraft -> FastPack.setKeeper(real));
	}

	/** 메뉴 카드: 스위치로 켜고 끄고, 카드를 누르면 설정 화면이 열린다. */
	static void checkFastPackCard(ClientGameTestContext context, TestInput input) {
		int[] card = openMenuAt(context, Modules.FASTPACK);
		context.runOnClient(minecraft -> Inputs.mouseClicked(Game.screen(), card[2], card[1] + 12, Keys.MOUSE_LEFT));
		check(!Modules.FASTPACK.isEnabled(), "스위치를 눌러도 FastPack 이 꺼지지 않았습니다");
		context.runOnClient(minecraft -> Inputs.mouseClicked(Game.screen(), card[2], card[1] + 12, Keys.MOUSE_LEFT));
		check(Modules.FASTPACK.isEnabled(), "스위치를 다시 눌러도 FastPack 이 켜지지 않았습니다");

		// 커서를 구석으로 치워서 카드가 평소 모습으로 찍히게 한다.
		input.setCursorPos(2, 2);
		context.waitTicks(3);
		context.takeScreenshot("menu-fastpack");

		context.runOnClient(minecraft -> Inputs.mouseClicked(Game.screen(), card[0] + 60, card[1] + 17, Keys.MOUSE_LEFT));
		context.waitForScreen(ModuleSettingsScreen.class);
		String title = context.computeOnClient(minecraft -> Game.screen().getTitle().getString());
		check(title.equals(context.computeOnClient(minecraft -> Modules.FASTPACK.name().getString())), "FastPack 카드를 눌렀는데 다른 설정 화면이 열렸습니다: " + title);
		context.setScreen(() -> null);
		context.waitFor(minecraft -> Game.screen() == null);
	}

	/** 채팅 알림: 나만 보이는 채팅으로 나오고, "채팅 알림"을 끄면 나오지 않으며, 한꺼번에 밀려도 최근 20개까지만 나온다. */
	static void checkFastPackNotices(ClientGameTestContext context) {
		context.runOnClient(minecraft -> {
			Game.chat().clearMessages(false);
			FastPack.notice("게임 테스트 알림", Component.literal("게임 테스트 알림"));
		});
		context.waitTicks(2);
		List<String> shown = chatMessages(context);
		// 채팅 시간 모듈이 앞에 시각을 붙인다.
		check(shown.size() == 1 && shown.get(0).endsWith("[FastPack] 게임 테스트 알림"), "FastPack 알림이 채팅에 나오지 않았습니다: " + shown);

		context.runOnClient(minecraft -> {
			Game.chat().clearMessages(false);
			Modules.FASTPACK.chat.set(false);
			FastPack.notice("채팅 알림을 끈 동안의 알림", Component.literal("채팅 알림을 끈 동안의 알림"));
			Modules.FASTPACK.chat.set(true);
		});
		context.waitTicks(2);
		check(chatMessages(context).isEmpty(), "\"채팅 알림\"을 껐는데 알림이 채팅에 나왔습니다: " + chatMessages(context));

		context.runOnClient(minecraft -> {
			for (int i = 1; i <= 25; i++) {
				FastPack.notice("밀린 알림 " + i + "번", Component.literal("밀린 알림 " + i + "번"));
			}
		});
		context.waitTicks(2);
		List<String> capped = chatMessages(context);
		check(capped.size() == 20 && capped.get(0).endsWith("밀린 알림 25번") && capped.get(19).endsWith("밀린 알림 6번"), "한꺼번에 밀린 알림이 최근 20개만 나오지 않았습니다: " + capped);
		context.runOnClient(minecraft -> Game.chat().clearMessages(false));
	}

	static void checkArranged(List<Pack> selected, Set<String> above, List<Pack> expected) {
		List<Pack> arranged = ServerPackOrder.arrange(selected, above);
		check(arranged.equals(expected), "서버 팩을 옮긴 결과가 다릅니다: " + packIds(selected) + " 에서 " + above + " 아래로 → " + packIds(arranged) + " (기대 " + packIds(expected) + ")");
	}

	static List<String> packIds(List<Pack> packs) {
		return packs.stream().map(Pack::getId).toList();
	}
}
