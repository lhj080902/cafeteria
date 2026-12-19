package io.github.lhj080902.cafeteria.test;

import com.google.gson.JsonObject;
import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.MasterSwitch;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.RunningMarker;
import io.github.lhj080902.cafeteria.config.ConfigManager;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.tutorial.TutorialSteps;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static io.github.lhj080902.cafeteria.test.Checks.*;

/**
 * 네 판이 함께 쓰는 게임 테스트: 설정 파일, 전체 스위치, 실행 표지, 키 겹침 등 모듈 전반.
 * 판마다 있는 CafeteriaClientGameTest.runTest 가 그 판의 차례대로 부른다.
 */
final class ModuleTests {
	private ModuleTests() {
	}

	/** 백그라운드 절약: 창이 뒤에 있으면 15, 최소화하면 1 FPS 로 제한하고, 창을 보고 있으면 그대로 둔다. */
	static void testBackgroundSaver(ClientGameTestContext context) {
		context.runOnClient(minecraft -> Modules.BACKGROUND_SAVER.setEnabled(true));
		check(Modules.BACKGROUND_SAVER.limit(120, false, true) == 120, "창을 보고 있는데 FPS 를 낮췄습니다");
		check(Modules.BACKGROUND_SAVER.limit(120, false, false) == 15, "창이 뒤에 있을 때 FPS 제한이 다릅니다");
		check(Modules.BACKGROUND_SAVER.limit(120, true, false) == 1, "최소화했을 때 FPS 제한이 다릅니다");
		check(Modules.BACKGROUND_SAVER.limit(10, false, false) == 10, "원래 제한이 더 낮은데 올렸습니다");
		context.runOnClient(minecraft -> Modules.BACKGROUND_SAVER.setEnabled(false));
		check(Modules.BACKGROUND_SAVER.limit(120, true, false) == 120, "꺼져 있는데 FPS 를 낮췄습니다");
	}

	/** 다른 키 설정과 같은 키를 쓰는 Cafeteria 키가 있으면 기록해 둔다 (실패로 보지는 않는다). */
	static void logKeyConflicts(ClientGameTestContext context) {
		context.runOnClient(minecraft -> {
			for (KeyMapping mine : List.of(CafeteriaClient.menuKey, CafeteriaClient.freelookKey, CafeteriaClient.zoomKey, CafeteriaClient.fullbrightKey)) {
				for (KeyMapping other : minecraft.options.keyMappings) {
					if (other != mine && !other.isUnbound() && other.same(mine)) {
						CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 키 겹침 {} ↔ {} ({})", mine.getName(), other.getName(), mine.getTranslatedKeyMessage().getString());
					}
				}
			}
		});
	}

	static void testTutorialOff(ClientGameTestContext context) {
		context.runOnClient(minecraft -> minecraft.getTutorial().setStep(TutorialSteps.MOVEMENT));
		context.waitTicks(2);
		check(context.computeOnClient(minecraft -> minecraft.options.tutorialStep) == TutorialSteps.NONE, "튜토리얼이 자동으로 꺼지지 않았습니다");

		// 모듈을 끄면 더 이상 건드리지 않는다.
		context.runOnClient(minecraft -> {
			Modules.NO_TUTORIAL.setEnabled(false);
			minecraft.getTutorial().setStep(TutorialSteps.MOVEMENT);
		});
		context.waitTicks(2);
		check(context.computeOnClient(minecraft -> minecraft.options.tutorialStep) == TutorialSteps.MOVEMENT, "모듈을 껐는데도 튜토리얼 단계를 바꿨습니다");
		context.runOnClient(minecraft -> Modules.NO_TUTORIAL.setEnabled(true));
		context.waitTicks(2);
	}

	/**
	 * 전체 스위치의 값은 설정 파일 맨 위의 "enabled" 에 남고 "modules" 는 건드리지 않는다. 다시 읽으면(게임을 껐다 켜면) 그대로다.
	 * 값이 없거나(2.3.1 까지의 파일) 참·거짓이 아니면 켜짐으로 읽는다.
	 */
	static void testMasterSwitchFile(ClientGameTestContext context) {
		Path file = FabricLoader.getInstance().getConfigDir().resolve("cafeteria.json");

		try {
			context.runOnClient(minecraft -> ConfigManager.save());
			String original = Files.readString(file, StandardCharsets.UTF_8);
			JsonObject on = com.google.gson.JsonParser.parseString(original).getAsJsonObject();
			context.runOnClient(minecraft -> {
				MasterSwitch.set(minecraft, false);
				ConfigManager.save();
			});
			JsonObject off = com.google.gson.JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
			check(on.has("enabled") && on.get("enabled").getAsBoolean() && !off.get("enabled").getAsBoolean(), "설정 파일 맨 위의 enabled 가 전체 스위치와 다릅니다: " + on.get("enabled") + ", " + off.get("enabled"));
			check(on.get("modules").equals(off.get("modules")), "전체 스위치를 끄고 저장했더니 모듈마다의 값이 바뀌었습니다");

			context.runOnClient(minecraft -> {
				MasterSwitch.set(minecraft, true);
				ConfigManager.load();
			});
			check(!MasterSwitch.isOn() && Modules.FPS.isSwitchedOn() && !Modules.FPS.isEnabled(), "끈 채로 저장한 설정을 다시 읽었는데 전체 스위치가 꺼져 있지 않습니다");

			for (String value : new String[] {null, "\"아무거나\"", "0", "null", "{}"}) {
				JsonObject root = on.deepCopy();
				root.remove("enabled");
				String text = value == null ? root.toString() : "{\"enabled\":" + value + "," + root.toString().substring(1);
				Files.writeString(file, text, StandardCharsets.UTF_8);
				context.runOnClient(minecraft -> {
					MasterSwitch.set(minecraft, false);
					ConfigManager.load();
				});
				check(MasterSwitch.isOn(), "enabled 가 " + value + " 인 설정 파일을 읽었더니 전체 스위치가 꺼져 있습니다");
			}

			// 모듈 값이 없는 파일에서도 전체 스위치는 읽는다.
			Files.writeString(file, "{\"enabled\":false}", StandardCharsets.UTF_8);
			context.runOnClient(minecraft -> ConfigManager.load());
			check(!MasterSwitch.isOn(), "modules 가 없는 설정 파일에서 전체 스위치를 읽지 못했습니다");

			Files.writeString(file, original, StandardCharsets.UTF_8);
			context.runOnClient(minecraft -> ConfigManager.load());
			check(MasterSwitch.isOn() && Modules.FPS.isEnabled(), "처음 설정 파일로 되돌렸는데 전체 스위치가 켜져 있지 않습니다");
		} catch (java.io.IOException e) {
			throw new AssertionError("설정 파일을 다룰 수 없습니다: " + file, e);
		}
	}

	static boolean hinted(Path file) throws java.io.IOException {
		com.google.gson.JsonElement value = com.google.gson.JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject().get("hinted");
		return value != null && value.getAsBoolean();
	}

	/**
	 * 게임 실행 표지 파일: 게임이 켜져 있는 동안 설정 폴더에 cafeteria.running 이 있고, 따로 도는 스레드가 그 수정 시각을 5초마다 지금으로 바꾼다.
	 * 런처는 이 파일의 수정 시각이 20초 안이면 게임이 켜져 있다고 본다. 파일 이름과 폴더는 런처와의 약속이라 여기서도 글자 그대로 적는다.
	 */
	static void testRunningMarker(ClientGameTestContext context) {
		Path dir = FabricLoader.getInstance().getConfigDir();
		Path file = dir.resolve("cafeteria.running");

		try {
			check(Files.isRegularFile(file), "게임이 켜져 있는데 표지 파일이 없습니다: " + file);
			String content = Files.readString(file, StandardCharsets.UTF_8).strip();
			check(content.matches("[0-9]+") && content.equals(String.valueOf(ProcessHandle.current().pid())), "표지 파일의 내용이 이 게임의 프로세스 id 숫자가 아닙니다: " + content);
			// 게임을 켠 지 한참 지났으므로, 갱신이 멈춰 있었다면 수정 시각이 훨씬 오래됐을 것이다.
			long before = Files.getLastModifiedTime(file).toMillis();
			long age = System.currentTimeMillis() - before;
			check(Math.abs(age) < 10_000, "표지 파일의 수정 시각이 지금으로부터 10초 안이 아닙니다: " + age + "ms 전");
			List<Thread> running = runningMarkerThreads();
			check(running.size() == 1 && running.get(0).isDaemon(), "표지를 갱신하는 데몬 스레드가 하나가 아닙니다: " + running);

			// 이미 돌고 있을 때 다시 켜도 스레드가 늘지 않는다.
			RunningMarker.start(dir);
			check(runningMarkerThreads().equals(running), "이미 돌고 있는데 다시 켰더니 갱신 스레드가 바뀌었습니다: " + runningMarkerThreads());

			// 7초(게임 틱은 실제 시간보다 빨리 가지 않는다) 뒤에는 그 사이에 한 번 이상 갱신돼 있다.
			context.waitTicks(140);
			long after = Files.getLastModifiedTime(file).toMillis();
			check(after > before, "7초를 기다렸는데 표지 파일의 수정 시각이 갱신되지 않았습니다: " + before + " → " + after);

			// 다른 무언가가 파일을 지워도 다음 갱신 때 다시 쓴다.
			Files.delete(file);
			context.waitTicks(140);
			check(Files.isRegularFile(file) && Files.readString(file, StandardCharsets.UTF_8).strip().equals(content), "밖에서 지운 표지 파일을 7초 안에 다시 쓰지 않았습니다: " + file);

			// 멈추면 파일을 지우고 스레드도 다음 갱신 때까지 기다리지 않고 곧 끝난다. 한 번 더 멈춰도 문제없다.
			RunningMarker.stop();
			check(!Files.exists(file), "표지를 멈췄는데 파일이 남아 있습니다: " + file);
			running.get(0).join(1000);
			check(!running.get(0).isAlive(), "표지를 멈췄는데 갱신 스레드가 끝나지 않았습니다");
			RunningMarker.stop();
			check(!Files.exists(file), "표지를 두 번 멈췄더니 파일이 생겼습니다: " + file);

			// 다시 켜면 파일과 스레드가 다시 생긴다. 다음 검사와 실제 종료를 위해 켜 둔 채로 끝낸다.
			RunningMarker.start(dir);
			check(Files.isRegularFile(file), "표지를 다시 켰는데 파일이 없습니다: " + file);
			check(runningMarkerThreads().size() == 1, "표지를 다시 켰는데 갱신 스레드가 하나가 아닙니다: " + runningMarkerThreads());
			CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 게임 실행 표지 — 수정 시각이 처음에 {}ms 전이었고 7초 뒤 {}ms 늘었습니다. 밖에서 지우면 다시 쓰고, 멈추면 지우고, 다시 켜면 다시 씁니다", age, after - before);
		} catch (java.io.IOException e) {
			throw new AssertionError("게임 실행 표지 파일을 다룰 수 없습니다: " + file, e);
		} catch (InterruptedException e) {
			throw new AssertionError("표지를 갱신하는 스레드가 끝나기를 기다리다가 끊겼습니다", e);
		}
	}

	/** 지금 살아 있는, 게임 실행 표지를 갱신하는 스레드. */
	static List<Thread> runningMarkerThreads() {
		return Thread.getAllStackTraces().keySet().stream().filter(thread -> "Cafeteria-RunningMarker".equals(thread.getName())).toList();
	}

	/** 바뀐 것이 없으면 설정 파일을 다시 쓰지 않는다. 바뀌었거나, 파일이 없어졌거나, 밖에서 바뀐 파일을 읽은 뒤면 쓴다. */
	static void testConfigUnchanged(ClientGameTestContext context) {
		Path file = FabricLoader.getInstance().getConfigDir().resolve("cafeteria.json");
		java.nio.file.attribute.FileTime past = java.nio.file.attribute.FileTime.fromMillis(1_000_000_000_000L);

		try {
			double factor = Modules.ZOOM.factor.get();
			context.runOnClient(minecraft -> ConfigManager.save());
			String saved = Files.readString(file, StandardCharsets.UTF_8);
			Files.setLastModifiedTime(file, past);
			context.runOnClient(minecraft -> ConfigManager.save());
			check(Files.getLastModifiedTime(file).equals(past), "바뀐 것이 없는데 설정 파일을 다시 썼습니다");

			context.runOnClient(minecraft -> {
				Modules.ZOOM.factor.set(factor == 5.0 ? 6.0 : 5.0);
				ConfigManager.save();
			});
			String changed = Files.readString(file, StandardCharsets.UTF_8);
			check(!changed.equals(saved) && !Files.getLastModifiedTime(file).equals(past), "바꾼 설정을 저장하지 않았습니다");

			Files.delete(file);
			context.runOnClient(minecraft -> ConfigManager.save());
			check(Files.isRegularFile(file) && Files.readString(file, StandardCharsets.UTF_8).equals(changed), "없어진 설정 파일을 다시 쓰지 않았습니다");

			// 게임이 마지막으로 쓴 것과 같은 설정이라도, 그사이 밖에서 바뀐 파일을 읽었으면 다시 써야 한다.
			Files.writeString(file, saved, StandardCharsets.UTF_8);
			context.runOnClient(minecraft -> {
				ConfigManager.load();
				Modules.ZOOM.factor.set(factor == 5.0 ? 6.0 : 5.0);
				ConfigManager.save();
			});
			check(Files.readString(file, StandardCharsets.UTF_8).equals(changed), "밖에서 바뀐 설정 파일을 읽은 뒤 바꾼 설정을 저장하지 않았습니다");
			context.runOnClient(minecraft -> {
				Modules.ZOOM.factor.set(factor);
				ConfigManager.save();
			});
		} catch (java.io.IOException e) {
			throw new AssertionError("설정 파일을 다룰 수 없습니다: " + file, e);
		}
	}

	/**
	 * 한 스레드가 설정을 읽는 동안 다른 스레드의 load·ensureLoaded 가 그 읽기가 끝날 때까지 기다리는지 본다 (덜 읽힌 값을 보지 않게).
	 * 읽는 쪽이 잡는 ConfigManager 클래스 잠금을 테스트가 대신 잡고서, 다른 스레드의 호출이 그 앞에서 막혀 있다가 잠금을 놓으면 끝나는지 확인한다.
	 */
	static void checkWaitsForConfigLock(String name, Runnable call) {
		Thread caller = new Thread(call, "cafeteria-gametest-config-" + name);
		caller.setDaemon(true);

		try {
			synchronized (ConfigManager.class) {
				caller.start();
				long deadline = System.nanoTime() + 2_000_000_000L;

				// 잠금을 잡지 않는 호출이면 곧바로 끝나서 스레드가 죽고, 잡는 호출이면 잠금 앞에서 막힌다.
				while (caller.isAlive() && caller.getState() != Thread.State.BLOCKED && System.nanoTime() < deadline) {
					Thread.sleep(5);
				}

				check(caller.getState() == Thread.State.BLOCKED, "설정을 읽는 잠금이 잡혀 있는데 ConfigManager." + name + " 가 기다리지 않았습니다: " + caller.getState());
			}

			caller.join(5000);
		} catch (InterruptedException e) {
			throw new AssertionError("ConfigManager." + name + " 의 잠금 검사를 기다리다가 끊겼습니다", e);
		}

		check(!caller.isAlive(), "잠금을 놓았는데 ConfigManager." + name + " 가 끝나지 않았습니다");
	}
}
