package io.github.lhj080902.cafeteria.test;

import com.google.gson.JsonObject;
import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.config.ConfigManager;
import io.github.lhj080902.cafeteria.fastpack.FastPack;
import io.github.lhj080902.cafeteria.module.FastPackModule;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.server.packs.repository.Pack;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static io.github.lhj080902.cafeteria.test.Checks.*;
import static io.github.lhj080902.cafeteria.test.FastPackTests.*;
import static io.github.lhj080902.cafeteria.test.TreeHelpers.*;

/**
 * 1.20.1 과 1.21.4 가 함께 쓰는 게임 테스트: FastPack 과 리소스팩 목록.
 * 네 판이 같은 것은 shared 의 FastPackTests 에, 26.x 는 shared-26 의 같은 이름 클래스에 있다.
 * 판마다 있는 CafeteriaClientGameTest.runTest 가 그 판의 차례대로 부른다.
 */
final class PairFastPackTests {
	private PairFastPackTests() {
	}

	/**
	 * FastPack (독립 FastPack 모드가 없을 때): 세부 스위치, 리소스팩 화면의 "변경 없이 완료", 설정 화면의 설명 툴팁·동작 버튼·상태 줄, 메뉴 카드, 채팅 알림.
	 * 서버 리소스팩을 실제로 남겨 두는 동작은 여기서 보지 않는다 (ServerResourcePackTest 가 본다).
	 */
	static void testFastPack(ClientGameTestContext context, TestInput input) {
		// 기본값은 새로 만든 모듈에서 본다.
		FastPackModule fresh = new FastPackModule();
		check(fresh.isEnabled() && fresh.rejoin.get() && fresh.restart.get() && !fresh.reapplyOnDone.get() && fresh.parallel.get() && fresh.chat.get() && !fresh.serverOrder.get(),
			"FastPack 의 기본값이 다릅니다: " + fresh.toJson());
		check(Modules.FASTPACK.toJson().equals(fresh.toJson()), "앞 검사가 FastPack 을 기본 상태가 아닌 채로 두고 끝났습니다: " + Modules.FASTPACK.toJson());
		check(!Modules.FASTPACK.isLocked() && Modules.FASTPACK.lockedReason() == null, "독립 FastPack 모드가 없는데 잠겨 있습니다");
		check(FastPack.active() && FastPack.rejoin() && FastPack.restart() && FastPack.parallel(), "기본 상태인데 FastPack 이 동작하지 않는 것으로 나옵니다");
		check(!FastPack.serverOrder(), "기본 상태인데 \"서버 팩 순서 변경 허용\"이 켜진 것으로 나옵니다");

		// 설정 파일에는 켜짐과 스위치 값만 이 순서로 들어간다. 서버 주소나 팩 경로 같은 기기별 정보가 들어가면 설정을 공유할 때 새어 나간다.
		JsonObject json = Modules.FASTPACK.toJson();
		check(json.keySet().equals(Set.of("enabled", "settings")), "FastPack 의 저장 내용에 켜짐과 설정 말고 다른 것이 있습니다: " + json);
		JsonObject saved = json.getAsJsonObject("settings");
		check(List.copyOf(saved.keySet()).equals(List.of("fastpack_rejoin", "fastpack_restart", "fastpack_reapply_on_done", "fastpack_parallel", "fastpack_chat", "fastpack_server_order")),
			"FastPack 의 설정 목록이 다릅니다: " + saved);
		check(saved.entrySet().stream().allMatch(entry -> entry.getValue().isJsonPrimitive() && entry.getValue().getAsJsonPrimitive().isBoolean()),
			"FastPack 의 설정에 켜고 끄는 값이 아닌 것이 있습니다: " + saved);

		// "게임을 다시 켜도 유지"는 "서버 재접속 때 유지"가 켜져 있어야 하고, 모듈을 끄면 모두 꺼진 것으로 본다.
		context.runOnClient(minecraft -> Modules.FASTPACK.rejoin.set(false));
		check(FastPack.active() && !FastPack.rejoin() && !FastPack.restart() && FastPack.parallel(), "\"서버 재접속 때 유지\"만 껐을 때의 상태가 다릅니다");
		context.runOnClient(minecraft -> {
			Modules.FASTPACK.rejoin.set(true);
			Modules.FASTPACK.restart.set(false);
			Modules.FASTPACK.parallel.set(false);
		});
		check(FastPack.rejoin() && !FastPack.restart() && !FastPack.parallel(), "\"게임을 다시 켜도 유지\"와 \"나눠 받기\"를 껐을 때의 상태가 다릅니다");
		// "서버 팩 순서 변경 허용"은 다른 스위치와 상관없이 켜지고, 모듈을 끄면 꺼진 것으로 본다. 지금은 서버 팩이 없어서 켜도 바뀌는 것이 없다.
		context.runOnClient(minecraft -> {
			Modules.FASTPACK.resetSettings();
			Modules.FASTPACK.serverOrder.set(true);
		});
		check(FastPack.serverOrder(), "\"서버 팩 순서 변경 허용\"을 켰는데 꺼진 것으로 나옵니다");
		context.runOnClient(minecraft -> Modules.FASTPACK.setEnabled(false));
		check(!FastPack.active() && !FastPack.rejoin() && !FastPack.restart() && !FastPack.parallel() && !FastPack.serverOrder(), "모듈을 껐는데 FastPack 이 동작하는 것으로 나옵니다");
		context.runOnClient(minecraft -> {
			Modules.FASTPACK.resetSettings();
			Modules.FASTPACK.setEnabled(true);
		});

		check(FastPack.samePacks(List.of("a", "b"), List.of("a", "b")), "같은 팩 목록을 다르다고 봅니다");
		check(!FastPack.samePacks(List.of("a", "b"), List.of("b", "a")), "순서가 다른 팩 목록을 같다고 봅니다");
		check(!FastPack.samePacks(List.of("a", "b"), List.of("a")) && !FastPack.samePacks(List.of("a"), List.of("a", "b")), "길이가 다른 팩 목록을 같다고 봅니다");
		checkFastPackLogText();

		AtomicInteger reloads = countReloads(context);
		checkFastPackDone(context, reloads);
		checkFastPackSettingsScreen(context, reloads);
		checkFastPackKeeper(context);
		checkFastPackCard(context, input);
		checkFastPackNotices(context);

		// 설정과 켜짐을 기본으로 돌려놓고 저장한다 (화면은 위 검사들이 닫았다).
		context.runOnClient(minecraft -> {
			Modules.FASTPACK.resetSettings();
			Modules.FASTPACK.setEnabled(true);
			minecraft.setScreen(null);
			ConfigManager.save();
		});
		context.waitFor(minecraft -> minecraft.screen == null);
	}

	/**
	 * 리소스팩 화면의 "변경 없이 완료". 바닐라는 설정에 저장해 둔 팩 목록과 지금 선택된 팩 목록이 다르면 리소스를 다시 읽는다.
	 * 모드가 넣는 숨은 팩은 저장해 둔 목록에 없어서, 게임을 켠 뒤 처음 누르는 완료는 바꾼 것이 없어도 다시 읽게 된다.
	 * FastPack 은 실제로 읽혀 있는 팩과 선택된 팩을 비교해서 이것을 막는다.
	 */
	static void checkFastPackDone(ClientGameTestContext context, AtomicInteger reloads) {
		// 1) 바닐라라면 다시 읽을 상황인지 먼저 확인한다. 아니라면 아래의 "다시 읽지 않았다"가 아무것도 증명하지 못한다.
		openPackScreen(context);
		List<List<String>> first = packListsVanillaCompares(context);
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: FastPack — 첫 완료 전에 바닐라가 비교할 목록: 저장해 둔 팩 {} / 선택된 팩 {}", first.get(0), first.get(1));
		check(!first.get(0).equals(first.get(1)), "바닐라가 리소스를 다시 읽을 상황이 아니라서 \"변경 없이 완료\"를 검사할 수 없습니다: " + first);

		// 2) 바꾼 것이 없으므로 다시 읽지 않는다. 바닐라의 처리 자체는 끝까지 돌아서 저장해 둔 목록이 선택된 목록과 같아진다.
		clickDoneOnPackScreen(context);
		check(reloads.get() == 0, "바꾼 것 없이 완료를 눌렀는데 리소스를 다시 읽었습니다: " + reloads.get() + "번");
		List<List<String>> synced = packListsVanillaCompares(context);
		check(synced.get(0).equals(synced.get(1)), "완료를 눌렀는데 저장해 둔 팩 목록이 선택된 팩 목록으로 바뀌지 않았습니다: " + synced);

		// 3) "변경 없이 완료 시 재적용"을 켜면 바꾼 것이 없어도 다시 읽는다.
		context.runOnClient(minecraft -> Modules.FASTPACK.reapplyOnDone.set(true));
		openPackScreen(context);
		clickDoneOnPackScreen(context);
		check(reloads.get() == 1, "\"변경 없이 완료 시 재적용\"을 켜고 완료를 눌렀는데 리소스를 한 번 다시 읽지 않았습니다: " + reloads.get() + "번");

		// 4) 다시 끄면 다시 읽지 않는다.
		context.runOnClient(minecraft -> Modules.FASTPACK.reapplyOnDone.set(false));
		openPackScreen(context);
		clickDoneOnPackScreen(context);
		check(reloads.get() == 1, "\"변경 없이 완료 시 재적용\"을 껐는데 완료에서 리소스를 다시 읽었습니다: " + reloads.get() + "번");

		// 팩 구성을 실제로 바꾸고 누른 완료는 다시 읽는다 (진짜 변경까지 "변경 없음"으로 삼키면 안 된다). 내용이 없는 팩을 하나 만들어 켰다가 끈다.
		String packName = "cafeteria-test-pack";
		Path packFolder = context.computeOnClient(minecraft -> minecraft.getResourcePackDirectory().resolve(packName));

		try {
			Files.createDirectories(packFolder);
			Files.writeString(packFolder.resolve("pack.mcmeta"), "{\"pack\":{\"pack_format\":46,\"description\":\"Cafeteria test pack\"}}", StandardCharsets.UTF_8);
		} catch (java.io.IOException e) {
			throw new AssertionError("테스트용 리소스팩을 만들 수 없습니다: " + packFolder, e);
		}

		boolean added = context.computeOnClient(minecraft -> {
			minecraft.getResourcePackRepository().reload();
			return minecraft.getResourcePackRepository().addPack("file/" + packName);
		});
		check(added, "테스트용 리소스팩을 켤 수 없어 비교할 수 없습니다");
		openPackScreen(context);
		clickDoneOnPackScreen(context);
		check(reloads.get() == 2, "리소스팩을 하나 켜고 완료를 눌렀는데 리소스를 다시 읽지 않았습니다: " + reloads.get() + "번");
		check(context.computeOnClient(minecraft -> minecraft.getResourcePackRepository().removePack("file/" + packName)), "테스트용 리소스팩이 켜져 있지 않습니다");
		openPackScreen(context);
		clickDoneOnPackScreen(context);
		check(reloads.get() == 3, "리소스팩을 하나 끄고 완료를 눌렀는데 리소스를 다시 읽지 않았습니다: " + reloads.get() + "번");

		try {
			Files.delete(packFolder.resolve("pack.mcmeta"));
			Files.delete(packFolder);
		} catch (java.io.IOException e) {
			throw new AssertionError("테스트용 리소스팩을 지울 수 없습니다: " + packFolder, e);
		}

		// 5) 모듈을 끄면 바닐라의 판단 그대로다. 저장해 둔 목록에 없는 팩 이름을 끼워 넣어 바닐라가 다시 읽을 상황을 만들면, 읽혀 있는 팩이 그대로여도 다시 읽는다.
		String missing = "cafeteria-test-missing-pack";
		context.runOnClient(minecraft -> {
			Modules.FASTPACK.setEnabled(false);
			minecraft.options.resourcePacks.add(missing);
		});
		openPackScreen(context);
		List<List<String>> stale = packListsVanillaCompares(context);
		check(!stale.get(0).equals(stale.get(1)), "없는 팩 이름을 끼워 넣었는데 바닐라가 다시 읽을 상황이 되지 않았습니다: " + stale);
		clickDoneOnPackScreen(context);
		check(reloads.get() == 4, "모듈을 껐는데 바닐라가 다시 읽을 완료에서 다시 읽지 않았습니다: " + reloads.get() + "번");

		// 6) 똑같은 상황에서 모듈이 켜져 있으면 다시 읽지 않는다.
		context.runOnClient(minecraft -> {
			Modules.FASTPACK.setEnabled(true);
			minecraft.options.resourcePacks.add(missing);
		});
		openPackScreen(context);
		clickDoneOnPackScreen(context);
		check(reloads.get() == 4, "모듈을 다시 켰는데 바꾼 것 없는 완료에서 리소스를 다시 읽었습니다: " + reloads.get() + "번");
		check(!context.computeOnClient(minecraft -> minecraft.options.resourcePacks.contains(missing)), "끼워 넣은 팩 이름이 저장해 둔 목록에 남아 있습니다");
	}

	/**
	 * 바닐라가 완료에서 비교하는 두 목록: 설정에 저장해 둔 팩 목록과, 지금 선택된 팩 중 자리가 고정되지 않은 것.
	 * 둘이 다르면 바닐라는 리소스를 다시 읽는다. ServerResourcePackTest 도 쓴다.
	 */
	static List<List<String>> packListsVanillaCompares(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> List.of(
			List.copyOf(minecraft.options.resourcePacks),
			minecraft.getResourcePackRepository().getSelectedPacks().stream().filter(pack -> !pack.isFixedPosition()).map(Pack::getId).toList()));
	}
}
