package io.github.lhj080902.cafeteria.test;

import com.google.gson.JsonObject;
import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.config.ConfigManager;
import io.github.lhj080902.cafeteria.fastpack.FastPack;
import io.github.lhj080902.cafeteria.fastpack.FastPackState;
import io.github.lhj080902.cafeteria.fastpack.ServerPackOrder;
import io.github.lhj080902.cafeteria.gui.CafeteriaScreen;
import io.github.lhj080902.cafeteria.gui.ModuleSettingsScreen;
import io.github.lhj080902.cafeteria.module.FastPackModule;
import io.github.lhj080902.cafeteria.module.Module;
import com.mojang.blaze3d.platform.InputConstants;
import io.github.lhj080902.cafeteria.gui.ColorPickerScreen;
import io.github.lhj080902.cafeteria.module.setting.ColorSetting;
import io.github.lhj080902.cafeteria.module.setting.ModeSetting;
import io.github.lhj080902.cafeteria.module.setting.NumberSetting;
import io.github.lhj080902.cafeteria.module.setting.Setting;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.impl.resource.pack.FabricPack;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackCompatibility;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.world.flag.FeatureFlagSet;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static io.github.lhj080902.cafeteria.test.Checks.*;
import static io.github.lhj080902.cafeteria.test.FastPackTests.*;
import static io.github.lhj080902.cafeteria.test.PairHelpers.*;
import static io.github.lhj080902.cafeteria.test.ScreenTests.*;
import static io.github.lhj080902.cafeteria.test.TreeHelpers.*;

/**
 * 26.3 과 26.4 가 함께 쓰는 게임 테스트: FastPack 과 리소스팩 목록.
 * 네 판이 같은 것은 shared 의 FastPackTests 에, 1.x 는 shared-1x 의 같은 이름 클래스에 있다.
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
		// 26.3 은 바닐라 팩을 id 가 같은 리소스 두 겹으로 연다. 읽혀 있는 목록에서 이어진 같은 id 는 한 팩이고, 순서는 그대로 따진다.
		check(FastPack.samePacks(List.of("vanilla", "vanilla", "a"), List.of("vanilla", "a")), "여러 겹으로 열린 팩(26.3 의 바닐라 팩)이 있으면 같은 팩 목록을 다르다고 봅니다");
		check(!FastPack.samePacks(List.of("vanilla", "vanilla", "a"), List.of("a", "vanilla")), "여러 겹으로 열린 팩이 있으면 순서가 다른 팩 목록을 같다고 봅니다");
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
			minecraft.gui.setScreen(null);
			ConfigManager.save();
		});
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
	}

	/**
	 * 리소스팩 화면의 "변경 없이 완료". 바닐라는 설정에 저장해 둔 팩 목록과 지금 선택된 팩 목록이 다르면 리소스를 다시 읽는다.
	 * 모드가 넣는 숨은 팩은 저장해 둔 목록에 없어서, 게임을 켠 뒤 처음 누르는 완료는 바꾼 것이 없어도 다시 읽게 된다
	 * (26.3 의 Fabric API 는 숨은 팩을 이 비교에서 빼서, 저장해 둔 목록이 비어 있는 새 설정에서만 처음 누르는 완료가 다시 읽는다.
	 * 그래서 검사는 저장해 둔 목록에 없는 팩 이름을 끼워 넣어 그 상황을 만든다. 실행 폴더에 지난번의 options.txt 가 남아 있어도 같다).
	 * FastPack 은 실제로 읽혀 있는 팩과 선택된 팩을 비교해서 이것을 막는다.
	 */
	static void checkFastPackDone(ClientGameTestContext context, AtomicInteger reloads) {
		// 1) 바닐라라면 다시 읽을 상황을 만들고 확인한다. 아니라면 아래의 "다시 읽지 않았다"가 아무것도 증명하지 못한다.
		// 저장해 둔 목록에 없는 팩 이름을 끼워 넣는다 (5) 와 같은 방법). 저장해 둔 목록이 무엇이었든 두 목록이 달라진다.
		String missing = "cafeteria-test-missing-pack";
		context.runOnClient(minecraft -> minecraft.options.resourcePacks.add(missing));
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
	 * 26.3 의 Fabric API 는 모드가 넣는 숨은 팩(리소스팩 화면에 나오지 않는 팩)을 이 비교(Options.updateResourcePacks)에서 자리가 고정된 팩으로 쳐서
	 * 저장해 둔 목록에 넣지 않는다. 그래서 숨은 팩도 뺀다.
	 */
	static List<List<String>> packListsVanillaCompares(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> List.of(
			List.copyOf(minecraft.options.resourcePacks),
			minecraft.getResourcePackRepository().getSelectedPacks().stream()
				.filter(pack -> !pack.isFixedPosition() && !(pack instanceof FabricPack fabricPack && fabricPack.fabric$isHidden()))
				.map(Pack::getId).toList()));
	}

	/** 설정 화면: 스위치마다 설명 툴팁이 달리고, 그 아래에 동작 버튼과 상태 줄이 나온다. */
	static void checkFastPackSettingsScreen(ClientGameTestContext context, AtomicInteger reloads) {
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.FASTPACK));
		context.waitTicks(3);
		context.takeScreenshot("settings-fastpack");

		for (Setting<?> setting : Modules.FASTPACK.settings()) {
			boolean described = context.computeOnClient(minecraft -> {
				AbstractWidget widget = ((ModuleSettingsScreen) minecraft.gui.screen()).settingWidget(setting.id());
				return widget != null && tooltipOf(widget) != null;
			});
			check(described, "설정 화면에서 " + setting.id() + " 의 위젯이나 설명 툴팁을 찾을 수 없습니다");
			// 스위치가 늘어도 화면 밖으로 밀려나지 않는다 (이 화면은 굴릴 수 없다).
			int[] box = context.computeOnClient(minecraft -> {
				AbstractWidget widget = ((ModuleSettingsScreen) minecraft.gui.screen()).settingWidget(setting.id());
				return new int[] {widget.getX(), widget.getY(), widget.getRight(), widget.getBottom(), minecraft.gui.screen().width, minecraft.gui.screen().height};
			});
			check(box[0] >= 0 && box[1] >= 0 && box[2] <= box[4] && box[3] <= box[5], "설정 화면에서 " + setting.id() + " 의 위젯이 화면 밖에 있습니다: " + Arrays.toString(box));
		}

		check(context.computeOnClient(minecraft -> ((ModuleSettingsScreen) minecraft.gui.screen()).settingWidget("fastpack_no_such_setting") == null), "없는 설정의 위젯이 나옵니다");

		// 스위치의 값을 바꾼 뒤에도 설명 툴팁이 남는다: 눌러서 켜고, 휠을 굴려서 다시 끈다.
		// 바닐라의 이 버튼은 값이 바뀔 때마다 툴팁을 다시 정하므로, 화면을 연 직후에만 보면 사라지는 것을 놓친다.
		String switchId = Modules.FASTPACK.reapplyOnDone.id();
		boolean keptAfterClick = context.computeOnClient(minecraft -> {
			AbstractWidget widget = ((ModuleSettingsScreen) minecraft.gui.screen()).settingWidget(switchId);
			double x = widget.getX() + widget.getWidth() / 2.0;
			double y = widget.getY() + widget.getHeight() / 2.0;
			minecraft.gui.screen().mouseClicked(mouse(x, y, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseReleased(mouse(x, y, InputConstants.MOUSE_BUTTON_LEFT));
			return tooltipOf(widget) != null;
		});
		check(Modules.FASTPACK.reapplyOnDone.get(), "설정 화면에서 스위치를 눌렀는데 값이 바뀌지 않았습니다");
		check(keptAfterClick, "스위치를 누른 뒤 설명 툴팁이 사라졌습니다");
		boolean keptAfterScroll = context.computeOnClient(minecraft -> {
			AbstractWidget widget = ((ModuleSettingsScreen) minecraft.gui.screen()).settingWidget(switchId);
			minecraft.gui.screen().mouseScrolled(widget.getX() + widget.getWidth() / 2.0, widget.getY() + widget.getHeight() / 2.0, 0, -1);
			return tooltipOf(widget) != null;
		});
		check(!Modules.FASTPACK.reapplyOnDone.get(), "설정 화면에서 스위치에 휠을 굴렸는데 값이 돌아오지 않았습니다");
		check(keptAfterScroll, "스위치에 휠을 굴린 뒤 설명 툴팁이 사라졌습니다");

		// 남겨 둔 팩이 없으므로 상태 줄은 "없음"이고, 정리 버튼을 눌러도 아무 일도 일어나지 않는다.
		String status = context.computeOnClient(minecraft -> Modules.FASTPACK.status().getString());
		String none = context.computeOnClient(minecraft -> Component.translatable("cafeteria.fastpack.kept_none").getString());
		check(status.equals(none), "남겨 둔 팩이 없는데 상태 줄이 \"없음\"이 아닙니다: " + status);
		int before = reloads.get();
		context.clickScreenButton("cafeteria.action.fastpack_cleanup");
		context.waitTicks(20);
		check(reloads.get() == before && context.computeOnClient(minecraft -> minecraft.gui.overlay() == null && minecraft.gui.screen() instanceof ModuleSettingsScreen),
			"남겨 둔 팩이 없는데 정리 버튼이 리소스를 다시 읽거나 화면을 바꿨습니다");

		// 선택지 버튼·슬라이더·색 버튼의 설명 툴팁도 값을 바꾼 뒤에 남는다.
		// 설명 번역이 있는 그런 설정은 아직 없어서, 설명이 있는 설정의 id 를 빌린 임시 모듈(어디에도 등록되지 않는다)의 설정 화면으로 본다.
		List<Setting<?>> described = Modules.FASTPACK.settings();
		Module borrowed = new Module("gametest_tooltips", false) {
			{
				add(new ModeSetting(described.get(0).id(), "left", "left", "right"));
				add(new NumberSetting(described.get(1).id(), 0.0, 0.0, 10.0, 1.0, ""));
				add(new ColorSetting(described.get(2).id(), ColorSetting.PALETTE[0]));
			}
		};
		context.setScreen(() -> new ModuleSettingsScreen(null, borrowed));

		for (Setting<?> setting : borrowed.settings()) {
			String kind = setting.getClass().getSimpleName();
			String oldValue = setting.toJson().toString();
			boolean[] tooltips = context.computeOnClient(minecraft -> {
				AbstractWidget widget = ((ModuleSettingsScreen) minecraft.gui.screen()).settingWidget(setting.id());
				boolean atOpen = tooltipOf(widget) != null;
				double x = widget.getX() + widget.getWidth() / 2.0;
				double y = widget.getY() + widget.getHeight() / 2.0;
				minecraft.gui.screen().mouseClicked(mouse(x, y, InputConstants.MOUSE_BUTTON_LEFT), false);
				minecraft.gui.screen().mouseReleased(mouse(x, y, InputConstants.MOUSE_BUTTON_LEFT));
				return new boolean[] {atOpen, tooltipOf(widget) != null};
			});
			check(tooltips[0], kind + " 의 위젯에 설명 툴팁이 달리지 않았습니다");

			// 색 버튼은 값을 바로 바꾸지 않고 사용자 지정 색상 화면을 연다. 취소하고 설정 화면으로 돌아온다.
			if (setting instanceof ColorSetting) {
				context.waitForScreen(ColorPickerScreen.class);
				context.clickScreenButton("gui.cancel");
				context.waitForScreen(ModuleSettingsScreen.class);
				continue;
			}

			check(!setting.toJson().toString().equals(oldValue), kind + " 의 위젯을 눌렀는데 값이 바뀌지 않았습니다: " + oldValue);
			check(tooltips[1], kind + " 의 위젯을 누른 뒤 설명 툴팁이 사라졌습니다");
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 설정 화면 — 값을 바꾼 뒤에도 설명 툴팁이 남아 있습니다 (스위치 클릭·휠, 선택지 버튼, 슬라이더, 색 버튼)");
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
	}

	/**
	 * FastPack 의 "마지막 서버 팩" 기록 파일과, 미리 불러오다 게임이 죽는 일이 되풀이되지 않게 막는 표지 파일.
	 * 실행 폴더 아래에 만든 임시 폴더에서만 읽고 쓴다. 설정 폴더에 있는 진짜 기록은 건드리지 않는다.
	 */
	static void testFastPackState(ClientGameTestContext context) {
		Path dir = context.computeOnClient(minecraft -> minecraft.gameDirectory.toPath().resolve("cafeteria-test-fastpack-state").toAbsolutePath().normalize());
		Path record = dir.resolve("fastpack-lastpack.properties");
		Path marker = dir.resolve("cafeteria-fastpack-loading");
		Path seconds = dir.resolve("cafeteria-fastpack-seconds");
		Path realRecord = FabricLoader.getInstance().getConfigDir().resolve("fastpack-lastpack.properties");
		Path realMarker = FabricLoader.getInstance().getConfigDir().resolve("cafeteria-fastpack-loading");
		// 기록에 적힌 경로는 게임이 받은 서버 팩을 두는 곳(게임 폴더의 downloads) 아래여야 받아들여진다. 경로만 쓰고 파일은 만들지 않는다.
		Path downloads = context.computeOnClient(minecraft -> minecraft.gameDirectory.toPath().resolve("downloads").toAbsolutePath().normalize());
		UUID firstId = UUID.fromString("0e1f2a3b-4c5d-4e6f-8a9b-0c1d2e3f4a5b");
		UUID secondId = UUID.fromString("5b4a3f2e-1d0c-4b9a-8f6e-5d4c3b2a1f0e");
		// 주소의 ':' 는 기록 파일 형식에서 따로 적어야 하는 글자다. 그런 글자와 빈칸이 든 경로가 그대로 되돌아오는지도 본다.
		FastPackState.Saved saved = new FastPackState.Saved("pack.example.org:25565", List.of(
			new FastPackState.Entry(firstId, downloads.resolve("cafeteria-test-fastpack-state").resolve("pack-one")),
			new FastPackState.Entry(secondId, downloads.resolve("cafeteria-test-fastpack-state").resolve("pack two"))));

		try {
			byte[] realRecordBefore = Files.exists(realRecord) ? Files.readAllBytes(realRecord) : null;
			boolean realMarkerBefore = Files.exists(realMarker);
			Files.createDirectories(dir);
			// 지난 실행이 도중에 실패해서 남긴 것이 있으면 치우고 시작한다.
			Files.deleteIfExists(record);
			Files.deleteIfExists(marker);
			Files.deleteIfExists(seconds);

			// 기록이 없을 때: 돌려줄 것이 없고 표지도 만들지 않는다.
			check(FastPackState.load(dir) == null, "기록이 없는데 마지막 서버 팩을 돌려줍니다");
			check(!Files.exists(marker), "기록이 없는데 미리 불러오기 표지를 만들었습니다");

			FastPackState.save(dir, saved);
			check(Files.isRegularFile(record), "저장했는데 기록 파일이 없습니다: " + record);

			// 적용에 걸린 시간을 모르거나(이전 버전이 남긴 기록) 20초가 넘으면 돌려주지 않는다. 미리 불러오면 게임이 그만큼 늦게 켜진다.
			// 다음에 빨라지면 쓸 수 있게 기록은 그대로 두고, 불러오지 않으므로 표지도 만들지 않는다.
			byte[] written = Files.readAllBytes(record);
			check(FastPackState.load(dir) == null && !Files.exists(marker), "적용에 걸린 시간을 모르는데 마지막 서버 팩을 돌려주거나 표지를 만듭니다");

			for (String value : List.of("20.1", "43", "abc", "", "-1", "NaN", "8,4")) {
				Files.writeString(seconds, value);
				check(FastPackState.load(dir) == null && !Files.exists(marker), "적용에 걸린 시간이 \"" + value + "\" 인데 마지막 서버 팩을 돌려주거나 표지를 만듭니다");
			}

			check(Arrays.equals(written, Files.readAllBytes(record)), "미리 불러오지 않았을 뿐인데 기록이 바뀌었습니다");

			for (String value : List.of("20.0", "0.3\n")) {
				Files.writeString(seconds, value);
				check(saved.equals(FastPackState.load(dir)), "적용에 걸린 시간이 " + value.trim() + "초인데 마지막 서버 팩을 돌려주지 않습니다");
				FastPackState.startupFinished(dir);
			}

			// 소수점을 쉼표로 쓰는 나라에서도 점으로 적어야 다시 읽을 수 있다.
			Locale locale = Locale.getDefault();
			Locale.setDefault(Locale.GERMANY);

			try {
				FastPackState.saveSeconds(dir, 8.42);
			} finally {
				Locale.setDefault(locale);
			}

			check("8.4".equals(Files.readString(seconds).trim()), "적용에 걸린 시간 8.42초를 \"" + Files.readString(seconds).trim() + "\" 로 적었습니다");

			// 적지 못하면 로그만 남긴다. 자바의 파일 오류 글에는 PC 의 경로가 들어 있으므로 오류의 종류만 적어야 한다.
			FastPackState.saveSeconds(dir.resolve("cafeteria-test-missing-folder"), 8.42);
			String log = new String(Files.readAllBytes(FabricLoader.getInstance().getGameDir().resolve("logs").resolve("latest.log")), StandardCharsets.UTF_8);
			check(log.contains("서버 리소스팩을 적용하는 데 걸린 시간을 적지 못했습니다"), "적용에 걸린 시간을 적지 못했는데 로그에 남지 않았습니다");
			check(!log.contains("cafeteria-test-missing-folder"), "적용에 걸린 시간을 적지 못했다는 로그에 PC 의 경로가 들어 있습니다");

			// 저장한 것을 그대로 돌려주고, 돌려주면서 표지를 남긴다. 게임이 다 켜지면 표지를 지운다 (기록은 그대로).
			FastPackState.Saved loaded = FastPackState.load(dir);
			check(saved.equals(loaded), "저장한 마지막 서버 팩과 불러온 것이 다릅니다: 저장 " + saved + ", 불러옴 " + loaded);
			check(Files.exists(marker), "기록을 돌려줬는데 미리 불러오기 표지가 없습니다");
			FastPackState.startupFinished(dir);
			check(!Files.exists(marker), "게임이 다 켜졌다고 알렸는데 표지가 남아 있습니다");
			check(Files.isRegularFile(record), "게임이 다 켜졌다고 알렸더니 기록 파일까지 지워졌습니다");

			// 표지가 남은 채로(지난번에 미리 불러오다 게임이 끝까지 켜지지 못했다) 다시 읽으면: 돌려주지 않고 기록과 표지를 둘 다 지운다.
			check(saved.equals(FastPackState.load(dir)) && Files.exists(marker), "두 번째로 읽을 때 기록을 돌려주지 않았거나 표지를 남기지 않았습니다");
			check(FastPackState.load(dir) == null, "표지가 남아 있는데 마지막 서버 팩을 돌려줍니다 (게임이 켜지다 죽는 일이 되풀이됩니다)");
			check(!Files.exists(record) && !Files.exists(marker), "표지가 남아 있던 뒤에 기록이나 표지가 지워지지 않았습니다: 기록 " + Files.exists(record) + ", 표지 " + Files.exists(marker));
			check(FastPackState.load(dir) == null && !Files.exists(marker), "기록을 지운 다음에도 무언가를 돌려주거나 표지를 만듭니다");

			// 지우기는 기록을 지운다. 지울 것이 없어도 문제없다.
			FastPackState.save(dir, saved);
			check(Files.isRegularFile(record), "다시 저장했는데 기록 파일이 없습니다");
			FastPackState.clear(dir);
			check(!Files.exists(record), "지웠는데 기록 파일이 남아 있습니다");
			FastPackState.clear(dir);
			FastPackState.startupFinished(dir);

			// 받은 팩 폴더 밖을 가리키는 기록은 없는 것으로 본다 (손으로 고친 기록이 아무 파일이나 팩으로 올리지 못하게). 표지도 만들지 않는다.
			// 팩 하나만 밖을 가리켜도, 폴더 안에서 시작해 ".." 로 빠져나가는 경로여도 마찬가지다.
			List<Path> outside = List.of(dir.resolve("pack-outside"), downloads.resolve("..").resolve("pack-outside"), downloads.resolveSibling("downloads-other").resolve("pack-outside"));

			for (Path path : outside) {
				Properties escaping = new Properties();
				escaping.setProperty("server", "pack.example.org:25565");
				escaping.setProperty("count", "2");
				escaping.setProperty("pack.0.id", firstId.toString());
				escaping.setProperty("pack.0.path", downloads.resolve("cafeteria-test-fastpack-state").resolve("pack-one").toString());
				escaping.setProperty("pack.1.id", secondId.toString());
				escaping.setProperty("pack.1.path", path.toString());

				try (Writer writer = Files.newBufferedWriter(record, StandardCharsets.UTF_8)) {
					escaping.store(writer, null);
				}

				check(FastPackState.load(dir) == null, "받은 팩 폴더(downloads) 밖을 가리키는 기록을 돌려줍니다: " + path);
				check(!Files.exists(marker), "받아들이지 않은 기록인데 미리 불러오기 표지를 만들었습니다: " + path);
			}

			// 형식이 깨진 기록(잘못된 유니코드 표기)도 없는 것으로 본다. 읽다가 예외가 새어 나오면 안 된다.
			Files.writeString(record, "server=pack.example.org\\:25565\ncount=1\npack.0.id=" + firstId + "\npack.0.path=\\uZZZZ\n", StandardCharsets.UTF_8);
			check(FastPackState.load(dir) == null && !Files.exists(marker), "형식이 깨진 기록을 돌려주거나 표지를 만들었습니다");
			FastPackState.clear(dir);

			Files.delete(seconds);
			Files.delete(dir);
			byte[] realRecordAfter = Files.exists(realRecord) ? Files.readAllBytes(realRecord) : null;
			check(Arrays.equals(realRecordBefore, realRecordAfter) && Files.exists(realMarker) == realMarkerBefore, "임시 폴더로 한 검사가 설정 폴더의 진짜 기록이나 표지를 건드렸습니다");
		} catch (java.io.IOException e) {
			throw new AssertionError("FastPack 기록 검사에 쓸 임시 폴더를 다룰 수 없습니다: " + dir, e);
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: FastPack 기록 — 저장·불러오기·지우기와 미리 불러오기 표지를 임시 폴더에서 확인했습니다");
	}

	/**
	 * 서버 팩 순서 바꾸기 (FastPack 의 "서버 팩 순서 변경 허용"): 옮기는 규칙, 기억하는 규칙, 기억 파일, 그리고 스위치가 꺼진 기본 상태에서는 아무것도 바꾸지 않는 것.
	 * 가짜 팩 목록과 임시 폴더로만 본다. 실제 서버 팩을 리소스팩 화면에서 옮기는 흐름은 ServerResourcePackTest 가 본다 (cafeteria.test.order).
	 * 목록은 바닐라처럼 앞이 아래, 뒤가 위다.
	 */
	static void testServerPackOrder(ClientGameTestContext context) {
		PackSelectionConfig mine = new PackSelectionConfig(false, Pack.Position.TOP, false);
		PackSelectionConfig downloaded = new PackSelectionConfig(true, Pack.Position.TOP, true);
		// 자리가 고정된 팩 V, 내 팩 A·B·C, 서버 팩 S1·S2.
		Pack v = fakePack("vanilla", PackSource.BUILT_IN, new PackSelectionConfig(true, Pack.Position.BOTTOM, true));
		Pack a = fakePack("file/a", PackSource.DEFAULT, mine);
		Pack b = fakePack("file/b", PackSource.DEFAULT, mine);
		Pack c = fakePack("file/c", PackSource.DEFAULT, mine);
		Pack s1 = fakePack("server/00000000/one", PackSource.SERVER, downloaded);
		Pack s2 = fakePack("server/00000001/two", PackSource.SERVER, downloaded);
		check(ServerPackOrder.isServerPack(s1) && ServerPackOrder.isServerPack(s2) && !ServerPackOrder.isServerPack(v) && !ServerPackOrder.isServerPack(a),
			"서버 팩인지를 잘못 가립니다");

		// 옮기는 규칙: 서버 팩을, 기억해 둔 내 팩 가운데 가장 아래 것의 바로 아래로 옮긴다.
		List<Pack> onTop = List.of(v, a, b, s1);
		checkArranged(onTop, Set.of("file/b"), List.of(v, a, s1, b));
		checkArranged(onTop, Set.of("file/a", "file/b"), List.of(v, s1, a, b));
		// 내 팩끼리의 순서는 바꾸지 않는다.
		checkArranged(List.of(v, b, a, s1), Set.of("file/b"), List.of(v, s1, b, a));
		// 서버 팩이 여럿이면 서로의 순서대로 한 덩어리로 옮긴다.
		checkArranged(List.of(v, a, s2, b, s1), Set.of("file/b"), List.of(v, a, s2, s1, b));
		// 이미 그 자리에 있으면 내용이 같다.
		checkArranged(List.of(v, a, s1, b), Set.of("file/b"), List.of(v, a, s1, b));
		// 기억해 둔 팩이 없거나 하나도 켜져 있지 않으면, 그리고 서버 팩이 없으면 받은 목록을 그대로(같은 객체로) 돌려준다.
		check(ServerPackOrder.arrange(onTop, Set.of()) == onTop, "기억해 둔 팩이 없는데 받은 목록을 그대로 돌려주지 않습니다");
		check(ServerPackOrder.arrange(onTop, Set.of("file/c")) == onTop, "기억해 둔 팩이 켜져 있지 않은데 받은 목록을 그대로 돌려주지 않습니다");
		List<Pack> noServer = List.of(v, a, b);
		check(ServerPackOrder.arrange(noServer, Set.of("file/b")) == noServer, "서버 팩이 없는데 받은 목록을 그대로 돌려주지 않습니다");

		// 기억하는 규칙: 가장 아래 서버 팩보다 위에 있는 내 팩의 id. 서버 팩이 없으면 값이 없다 (기억을 바꾸지 않는다는 뜻).
		checkAbove(List.of(v, a, s1, b, c), Optional.of(List.of("file/b", "file/c")));
		checkAbove(List.of(v, a, s1, b, s2, c), Optional.of(List.of("file/b", "file/c")));
		// 서버 팩이 맨 위면 "위에 둔 팩이 없다"가 값이다. 값이 없는 것과 다르다.
		checkAbove(List.of(v, a, b, s1), Optional.of(List.of()));
		checkAbove(List.of(v, a, b), Optional.empty());
		checkAbove(List.of(), Optional.empty());
		// 자리가 고정된 팩은 서버 팩보다 위에 있어도 기억하지 않는다.
		checkAbove(List.of(s1, v, a), Optional.of(List.of("file/a")));
		// 기억한 것으로 다시 옮기면 화면에서 정한 순서가 나온다 (새 서버 팩이 맨 위로 들어온 상황).
		List<Pack> chosen = List.of(v, a, s1, b, c);
		checkArranged(List.of(v, a, b, c, s1), Set.copyOf(ServerPackOrder.aboveOf(chosen).orElseThrow()), chosen);

		// 스위치를 켜면 서버 팩만 자리 고정이 풀린다 (리소스팩 화면이 이 값으로 항목을 옮길 수 있는지를 정한다). 자리가 고정된 다른 팩은 그대로다.
		context.runOnClient(minecraft -> Modules.FASTPACK.serverOrder.set(true));
		boolean serverFixed = s1.isFixedPosition();
		boolean vanillaFixed = v.isFixedPosition();
		context.runOnClient(minecraft -> Modules.FASTPACK.serverOrder.reset());
		check(!serverFixed && vanillaFixed, "스위치를 켰을 때의 자리 고정 여부가 다릅니다: 서버 팩 " + serverFixed + ", 바닐라 팩 " + vanillaFixed);

		// 기억 파일. 실행 폴더 아래에 만든 임시 폴더에서만 읽고 쓴다.
		Path dir = context.computeOnClient(minecraft -> minecraft.gameDirectory.toPath().resolve("cafeteria-test-server-pack-order").toAbsolutePath().normalize());
		Path file = dir.resolve("cafeteria-server-pack-order.json");
		Path realFile = FabricLoader.getInstance().getConfigDir().resolve("cafeteria-server-pack-order.json");

		try {
			byte[] realBefore = Files.exists(realFile) ? Files.readAllBytes(realFile) : null;
			Files.createDirectories(dir);
			// 지난 실행이 도중에 실패해서 남긴 것이 있으면 치우고 시작한다.
			Files.deleteIfExists(file);

			check(ServerPackOrder.load(dir).isEmpty(), "기억 파일이 없는데 기억한 팩이 있습니다: " + ServerPackOrder.load(dir));
			ServerPackOrder.save(dir, List.of("file/x.zip", "file/한글 팩"));
			check(Files.isRegularFile(file), "저장했는데 기억 파일이 없습니다: " + file);
			check(ServerPackOrder.load(dir).equals(List.of("file/x.zip", "file/한글 팩")), "저장한 것과 불러온 것이 다릅니다: " + ServerPackOrder.load(dir));
			String written = Files.readString(file, StandardCharsets.UTF_8);
			check(new com.google.gson.Gson().fromJson(written, JsonObject.class).getAsJsonArray("above").size() == 2, "기억 파일의 형식이 {\"above\": [...]} 가 아닙니다: " + written);
			ServerPackOrder.save(dir, List.of());
			check(ServerPackOrder.load(dir).isEmpty(), "빈 목록을 저장했는데 기억한 팩이 있습니다: " + ServerPackOrder.load(dir));

			// 깨진 파일은 빈 목록으로 읽는다. 읽다가 예외가 새어 나오면 안 된다 (게임이 켜지는 도중에도 읽는 파일이다).
			for (String broken : List.of("", "{\"above\": [\"file/x.zip\"", "[\"file/x.zip\"]", "{\"above\": \"file/x.zip\"}", "{\"above\": [\"file/x.zip\", 1]}", "{\"other\": []}", "null")) {
				Files.writeString(file, broken, StandardCharsets.UTF_8);
				check(ServerPackOrder.load(dir).isEmpty(), "깨진 기억 파일에서 기억한 팩이 나옵니다: " + broken + " → " + ServerPackOrder.load(dir));
			}

			Files.delete(file);

			// 쓰는 도중에 쓴 임시 파일 같은 것이 남아 있지 않다 (남아 있으면 아래에서 폴더가 지워지지 않는다).
			Files.delete(dir);

			// 스위치가 꺼진 기본 상태: 서버 팩은 자리가 고정된 팩 그대로고, 서버 팩이 맨 위가 아닌 목록이 들어와도 받은 목록을 그대로 돌려주며, 기억을 바꾸지도 파일을 쓰지도 않는다.
			check(!FastPack.serverOrder(), "앞 검사가 \"서버 팩 순서 변경 허용\"을 켠 채로 두고 끝났습니다");
			check(s1.isFixedPosition() && v.isFixedPosition() && !a.isFixedPosition(), "스위치가 꺼져 있는데 자리 고정 여부가 바닐라와 다릅니다");
			List<Pack> below = List.of(v, s1, a);
			check(ServerPackOrder.onRebuild(below) == below, "스위치가 꺼져 있는데 고른 팩 목록을 바꿉니다: " + packIds(ServerPackOrder.onRebuild(below)));
			check(ServerPackOrder.onRebuild(noServer) == noServer, "서버 팩이 없는 목록을 바꿉니다");
			ServerPackOrder.onSelect(Map.of(v.getId(), v, s1.getId(), s1, a.getId(), a), packIds(below));
			check(!ServerPackOrder.consumeChanged(), "스위치가 꺼져 있는데 기억이 바뀌었다고 합니다");
			byte[] realAfter = Files.exists(realFile) ? Files.readAllBytes(realFile) : null;
			check(Arrays.equals(realBefore, realAfter), "스위치가 꺼져 있는데(또는 임시 폴더로 한 검사가) 설정 폴더의 진짜 기억 파일을 건드렸습니다");
		} catch (java.io.IOException e) {
			throw new AssertionError("서버 팩 순서 검사에 쓸 임시 폴더를 다룰 수 없습니다: " + dir, e);
		}

		// 진짜 저장소도 마찬가지다: 저장소를 다시 읽어도 고른 팩의 순서가 그대로다.
		List<List<String>> selected = context.computeOnClient(minecraft -> {
			List<String> before = List.copyOf(minecraft.getResourcePackRepository().getSelectedIds());
			minecraft.getResourcePackRepository().reload();
			return List.of(before, List.copyOf(minecraft.getResourcePackRepository().getSelectedIds()));
		});
		check(selected.get(0).equals(selected.get(1)), "스위치가 꺼져 있는데 저장소를 다시 읽자 고른 팩의 순서가 바뀌었습니다: " + selected);

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 서버 팩 순서 — 옮기는 규칙·기억하는 규칙·기억 파일과, 꺼져 있을 때 아무것도 바꾸지 않는 것을 확인했습니다");
	}

	/** 목록에 넣어 보기만 하는 가짜 팩. 열 수 없다. */
	static Pack fakePack(String id, PackSource source, PackSelectionConfig selection) {
		Pack.ResourcesSupplier unopened = new Pack.ResourcesSupplier() {
			@Override
			public net.minecraft.server.packs.PackMetadataResources openMetadata(PackLocationInfo location) {
				throw new UnsupportedOperationException("가짜 팩은 열 수 없습니다: " + id);
			}

			@Override
			public java.util.stream.Stream<PackResources> openResources(PackLocationInfo location, Pack.Metadata metadata) {
				throw new UnsupportedOperationException("가짜 팩은 열 수 없습니다: " + id);
			}
		};
		return new Pack(new PackLocationInfo(id, Component.literal(id), source, Optional.empty()), unopened,
			new Pack.Metadata(Component.empty(), PackCompatibility.COMPATIBLE, FeatureFlagSet.of(), List.of()), selection);
	}

	/**
	 * FastPack 잠금: id 가 fastpack 인 모드가 함께 올라와 있으면 내장 FastPack 은 저장된 값과 상관없이 동작하지 않고, 메뉴에서 켜고 끄거나 설정을 열 수 없다.
	 * CI 의 fastpack-stub 작업이 이름만 같은 빈 모드를 함께 올려서 이 검사를 돈다.
	 */
	static void testFastPackLocked(ClientGameTestContext context, TestInput input) {
		check(FastPack.standalonePresent() && Modules.FASTPACK.isLocked() && "cafeteria.locked.fastpack".equals(Modules.FASTPACK.lockedReason()),
			"독립 FastPack 모드가 있는데 내장 FastPack 이 잠기지 않았습니다: " + Modules.FASTPACK.lockedReason());
		check(!FastPack.active() && !FastPack.rejoin() && !FastPack.restart() && !FastPack.parallel(), "잠겨 있는데 FastPack 이 동작하는 것으로 나옵니다");
		// 잠금은 저장된 값을 바꾸지 않는다. 독립 모드를 빼면 쓰던 그대로 돌아온다.
		check(Modules.FASTPACK.isEnabled() && Modules.FASTPACK.toJson().equals(new FastPackModule().toJson()), "잠금이 저장된 값을 바꿨습니다: " + Modules.FASTPACK.toJson());

		// "서버 팩 순서 변경 허용"이 켜진 채로 잠겨도 바닐라 그대로다: 서버 팩은 자리가 고정된 팩이고, 서버 팩이 맨 위가 아닌 목록이 들어와도 받은 목록을 그대로 돌려준다.
		context.runOnClient(minecraft -> Modules.FASTPACK.serverOrder.set(true));
		Pack lockedServer = fakePack("server/00000000/locked", PackSource.SERVER, new PackSelectionConfig(true, Pack.Position.TOP, true));
		Pack lockedMine = fakePack("file/locked", PackSource.DEFAULT, new PackSelectionConfig(false, Pack.Position.TOP, false));
		List<Pack> lockedList = List.of(lockedServer, lockedMine);
		check(!FastPack.serverOrder() && lockedServer.isFixedPosition() && ServerPackOrder.onRebuild(lockedList) == lockedList,
			"잠겨 있는데 \"서버 팩 순서 변경 허용\"이 동작합니다: 자리 고정 " + lockedServer.isFixedPosition() + ", 목록 " + packIds(ServerPackOrder.onRebuild(lockedList)));
		context.runOnClient(minecraft -> Modules.FASTPACK.serverOrder.reset());

		// 메뉴: 스위치 자리나 카드를 눌러도(오른쪽 클릭 포함) 켜고 끌 수 없고 설정 화면도 열리지 않는다.
		int[] card = openMenuAt(context, Modules.FASTPACK);
		input.setCursorPos(2, 2);
		context.waitTicks(3);
		int plainFrame = tooltipFramePixels(readImage(context.takeScreenshot("menu-fastpack-locked")));
		context.runOnClient(minecraft -> {
			minecraft.gui.screen().mouseClicked(mouse(card[2], card[1] + 12, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseClicked(mouse(card[0] + 60, card[1] + 17, InputConstants.MOUSE_BUTTON_LEFT), false);
			minecraft.gui.screen().mouseClicked(mouse(card[0] + 60, card[1] + 17, InputConstants.MOUSE_BUTTON_RIGHT), false);
		});
		context.waitTicks(2);
		check(Modules.FASTPACK.isEnabled(), "잠긴 FastPack 카드를 눌렀는데 켜짐 값이 바뀌었습니다");
		check(context.computeOnClient(minecraft -> minecraft.gui.screen() instanceof CafeteriaScreen), "잠긴 FastPack 카드를 눌렀는데 화면이 바뀌었습니다");

		// 카드에 커서를 올리면 잠긴 까닭을 풀어 쓴 툴팁이 뜬다. 메뉴에는 바닐라 툴팁 테두리의 보라색이 없으므로 그 색의 픽셀 수로 본다.
		int scale = context.computeOnClient(minecraft -> (int) minecraft.getWindow().getGuiScale());
		input.setCursorPos((card[0] + 60) * scale, (card[1] + 17) * scale);
		context.waitTicks(3);
		int hoverFrame = tooltipFramePixels(readImage(context.takeScreenshot("menu-fastpack-locked-tooltip")));
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: FastPack 잠금 — 툴팁 테두리 색 픽셀: 커서를 치웠을 때 {}, 카드에 올렸을 때 {}", plainFrame, hoverFrame);
		check(hoverFrame >= plainFrame + 300, "잠긴 FastPack 카드에 커서를 올렸는데 툴팁이 뜨지 않았습니다: " + plainFrame + " → " + hoverFrame + "픽셀");
		input.setCursorPos(2, 2);
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);

		// 완료 처리는 바닐라 그대로다: 바닐라가 다시 읽을 상황(testFastPack 과 같은 확인)에서 완료를 누르면 다시 읽는다. 내장 쪽 고침이 끼어들지 않는다.
		// 그 상황은 testFastPack 처럼 저장해 둔 목록에 없는 팩 이름을 끼워 넣어 만든다 (실행 폴더에 남은 options.txt 와 상관없이).
		AtomicInteger reloads = countReloads(context);
		context.runOnClient(minecraft -> minecraft.options.resourcePacks.add("cafeteria-test-missing-pack"));
		openPackScreen(context);
		List<List<String>> first = packListsVanillaCompares(context);
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: FastPack 잠금 — 첫 완료 전에 바닐라가 비교할 목록: 저장해 둔 팩 {} / 선택된 팩 {}", first.get(0), first.get(1));
		check(!first.get(0).equals(first.get(1)), "바닐라가 리소스를 다시 읽을 상황이 아니라서 잠금 상태의 완료를 검사할 수 없습니다: " + first);
		clickDoneOnPackScreen(context);
		check(reloads.get() == 1, "잠겨 있는데 바닐라가 다시 읽을 완료에서 한 번 다시 읽지 않았습니다 (내장 FastPack 이 끼어들었습니다): " + reloads.get() + "번");

		// "변경 없이 완료 시 재적용"이 켜진 채로 잠겨도 끼어들지 않는다: 바닐라가 다시 읽지 않을 완료(방금 두 목록이 같아졌다)에서는 다시 읽지 않는다.
		context.runOnClient(minecraft -> Modules.FASTPACK.reapplyOnDone.set(true));
		openPackScreen(context);
		List<List<String>> synced = packListsVanillaCompares(context);
		check(synced.get(0).equals(synced.get(1)), "완료를 한 번 눌렀는데 저장해 둔 팩 목록이 선택된 팩 목록과 다릅니다: " + synced);
		clickDoneOnPackScreen(context);
		check(reloads.get() == 1, "잠겨 있는데 \"변경 없이 완료 시 재적용\"이 리소스를 다시 읽게 했습니다: " + reloads.get() + "번");
		context.runOnClient(minecraft -> Modules.FASTPACK.reapplyOnDone.reset());

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: FastPack 잠금 상태로 검사했습니다");
	}
}
