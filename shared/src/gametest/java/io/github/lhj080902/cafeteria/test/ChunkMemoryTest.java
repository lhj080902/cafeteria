package io.github.lhj080902.cafeteria.test;

import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.chunkmemory.ChunkMemory;
import io.github.lhj080902.cafeteria.chunkmemory.VisitStats;
import io.github.lhj080902.cafeteria.compat.Game;
import io.github.lhj080902.cafeteria.gui.ModuleSettingsScreen;
import io.github.lhj080902.cafeteria.gui.Motion;
import io.github.lhj080902.cafeteria.module.ChunkMemoryModule;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundSetChunkCacheCenterPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.stream.Stream;

import static io.github.lhj080902.cafeteria.test.Checks.*;
import static io.github.lhj080902.cafeteria.test.Inputs.*;
import static io.github.lhj080902.cafeteria.test.PairHelpers.*;

/**
 * 청크 기억을 진짜 서버로 검사한다. 청크마다 높이가 다른 탑이 선 평지에 드나들고, 느린 서버는 {@link SlowServer} 가 흉내 낸다: 내 둘레 5x5 만 보내고 나머지는 붙잡아 둔다.
 * 탑은 붙잡아 두는 자리의 것만 눈에 띄는 색이라, 화면에 그 색이 보이면 저장본이 보이는 것이다.
 * 규칙 하나하나는 VisitTest·WorldStoreTest 가 게임 없이 본다. 여기서는 진짜 패킷과 화면으로 이어지는지를 본다.
 */
public class ChunkMemoryTest implements FabricClientGameTest {
	private static final int TIMEOUT = 20 * 120;
	/** 느린 서버가 보내 주는 둘레 (청크). 시야 거리는 5 다. */
	private static final int NEAR = 2;
	private static final SlowServer.Gate SLOW = ChunkMemoryTest::inside;
	/** 탑을 세우는 둘레 (청크). */
	private static final int AREA = 7;
	/** 평지의 잔디 바로 위. */
	private static final int GROUND = -60;
	private static final int EYES = -40;
	/** 느린 서버에서 저장본으로 채워질 자리는 백 군데가 넘는다. */
	private static final int MANY = 80;
	/** 화면 한가운데에 이만큼 있으면 보이는 것이다 (픽셀). */
	private static final int SEEN = 500;

	private interface Body {
		void run(AutoCloseable connection) throws Exception;
	}

	/** 화면 한가운데의 색깔별 픽셀 수: 처음 세운 탑, 다시 칠한 탑, 엔티티. */
	private record Picture(int magenta, int orange, int blue) {
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		Motion.setEnabled(false);

		// 서버 리소스팩 테스트만 돌리라고 요청받았으면 건너뛴다.
		if (ServerResourcePackTest.requested()) {
			return;
		}

		check(new ChunkMemoryModule().isSwitchedOn(), "청크 기억은 기본으로 켜져 있어야 합니다");
		check(Modules.CHUNK_MEMORY.lockedReason() == null, "Bobby 가 없는데 청크 기억이 잠겨 있습니다");
		check(savedFiles() == 0, "싱글 월드에만 다녀왔는데 청크를 저장했습니다");
		boolean switchedOn = Modules.CHUNK_MEMORY.isSwitchedOn();
		context.runOnClient(minecraft -> Modules.CHUNK_MEMORY.setEnabled(true));

		try (TestDedicatedServerContext server = context.worldBuilder().createServer(new Properties())) {
			build(server, 0, 0, "magenta_concrete");
			firstVisit(context, server);
			SlowServer.allow(SLOW);
			switchedOff(context, server);
			build(server, 0, 0, "orange_concrete");
			leaveWhileFilling(context, server);
			slowServer(context, server);
			droppedChunk(context, server);
			SlowServer.allow(SLOW);
			build(server, 1, 1, "cyan_concrete");
			otherWorld(context, server);
			build(server, 0, 0, "orange_concrete");
			backAndClear(context, server);
			afterClear(context, server);
			sameSpawn(context, server);
		} finally {
			SlowServer.allowAll();
			context.runOnClient(minecraft -> {
				Modules.CHUNK_MEMORY.setEnabled(switchedOn);
				// 같은 실행 폴더로 다시 돌려도 처음 온 것이 되게 한다.
				ChunkMemory.clear();
			});
		}

		check(!context.computeOnClient(minecraft -> ChunkMemory.isResting()), "청크 기억이 오류로 쉬고 있습니다");
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 청크 기억 검사를 통과했습니다");
	}

	/** 처음 온 월드에는 채울 것이 없고, 떠나면 받은 것이 저장돼 있다. */
	private static void firstVisit(ClientGameTestContext context, TestDedicatedServerContext server) {
		visit(context, server, connection -> {
			server.runCommand("gamemode spectator @a");
			server.runCommand("time set noon");
			stand(context, server, 0, 0);
			// 보내 주는 둘레의 끝 청크(0, 2)에 있는 엔티티. 그 바깥 청크가 없으면 게임은 이 청크를 그리지 못하고, 그러면 엔티티도 그리지 않는다.
			// 땅이 든 칸(y -64 ~ -49)에 두고 모습만 위로 올린다: 26.x 의 바닐라는 공기뿐인 칸은 언제나 그린 것으로 보아 그 안의 엔티티를 그린다.
			// 블록의 이름은 26.3 부터 id, 그 전에는 Name 에 적는다. 모르는 열쇠는 무시한다.
			server.runCommand("summon block_display 8.5 -50 40.5 {block_state:{id:\"minecraft:blue_concrete\",Name:\"minecraft:blue_concrete\"},transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],translation:[-3f,3f,-3f],scale:[6f,6f,6f]}}");
			waitForWorld(context, "w1");
			waitForTerrain(connection, true);
			Picture picture = look(context, "chunk-memory-first-visit");
			check(picture.magenta > SEEN && picture.blue > SEEN, "서버가 다 보냈는데 탑과 엔티티가 보이지 않습니다: " + picture);
			VisitStats stats = stats(context);
			check(stats.filled() == 0 && stats.received() > MANY, "처음 온 월드인데 저장본을 채웠거나 받은 청크를 세지 못했습니다: " + stats);
		});
		context.waitFor(minecraft -> ChunkMemory.savedBytes() > 0, TIMEOUT);
		check(savedFiles() > 0, "월드를 떠났는데 저장한 파일이 없습니다");
	}

	/** 끄면 바닐라와 같다: 오지 않은 지형은 비어 있고, 그 옆 청크의 엔티티도 보이지 않는다. */
	private static void switchedOff(ClientGameTestContext context, TestDedicatedServerContext server) {
		context.runOnClient(minecraft -> Modules.CHUNK_MEMORY.setEnabled(false));
		visit(context, server, connection -> {
			pass(context, 2000);
			waitForTerrain(connection, false);
			Picture picture = look(context, "chunk-memory-off");
			check(picture.magenta == 0 && picture.blue == 0, "느린 서버를 흉내 내지 못했습니다 (끈 채인데 오지 않은 지형이 보입니다): " + picture);
			check(stats(context).received() == 0, "꺼 두었는데 청크를 받고 있습니다");
		});
		context.runOnClient(minecraft -> Modules.CHUNK_MEMORY.setEnabled(true));
	}

	/** 채우는 도중에 나간다. 게임은 접속을 끊을 때 밀린 일을 버리는데, 찾아 둔 저장본을 넣을 차례도 거기에 있다. 그래도 다음에 들어가면(slowServer) 다시 채워야 한다. */
	private static void leaveWhileFilling(ClientGameTestContext context, TestDedicatedServerContext server) {
		visit(context, server, connection -> {
			context.waitFor(minecraft -> ChunkMemory.stats().filled() > 0, TIMEOUT);
			// 테스트가 이러고 있는 동안 게임은 멈춰 있다. 그사이 워커가 나머지를 찾아서 넣을 차례를 잡는다.
			Thread.sleep(200);
			check(stats(context).filledNow() < MANY, "다 채운 뒤에 나가고 있습니다: " + stats(context));
		});
	}

	/** 느린 서버에서는 저장본이 먼저 보이고, 내 둘레에는 채우지 않고, 진짜가 오면 바뀐다. */
	private static void slowServer(ClientGameTestContext context, TestDedicatedServerContext server) {
		visit(context, server, connection -> {
			waitForWorld(context, "w1");
			waitForFilled(context);
			waitForTerrain(connection, false);
			Picture picture = look(context, "chunk-memory-filled");
			check(picture.magenta > SEEN && picture.orange == 0, "저장해 둔 지형이 보이지 않습니다: " + picture);
			check(picture.blue > SEEN, "오지 않은 청크 옆의 엔티티가 저장본을 채운 뒤에도 보이지 않습니다: " + picture);

			// 채워 둔 쪽으로 다가간다.
			check(context.computeOnClient(minecraft -> ChunkMemory.isFilled(3, 0) && ChunkMemory.isFilled(4, 0)), "다가갈 쪽에 채운 것이 없습니다");
			stand(context, server, 2, 0);

			for (int x = 1; x <= 3; x++) {
				for (int z = -1; z <= 1; z++) {
					int at = x;
					int row = z;
					check(!context.computeOnClient(minecraft -> ChunkMemory.isFilled(at, row)), "내 둘레의 청크 " + x + ", " + z + " 이 저장본입니다");
				}
			}

			check(!has(context, 3, 0), "내 옆의 저장본을 치우지 않았습니다");
			check(context.computeOnClient(minecraft -> ChunkMemory.isFilled(4, 0)), "두 칸 떨어진 저장본까지 치웠습니다");
			stand(context, server, 0, 0);
			context.waitFor(minecraft -> ChunkMemory.isFilled(3, 0), TIMEOUT);

			// 서버가 밀린 것을 보낸다. 그사이 서버에서는 탑의 색이 바뀌어 있다.
			SlowServer.allowAll();
			context.waitFor(minecraft -> ChunkMemory.stats().filledNow() == 0, TIMEOUT);
			waitForTerrain(connection, true);
			picture = look(context, "chunk-memory-caught-up");
			check(picture.magenta == 0 && picture.orange > SEEN && picture.blue > SEEN, "진짜 청크가 왔는데 저장본이 남아 있습니다: " + picture);
			CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 청크 기억, 느린 서버에서 {}", stats(context));
		});
	}

	/** 서버가 시야를 옮기기 전에 보내서 게임이 버린 청크는 서버가 다시 보내지 않는다. 받아 둔 것으로 되살린다. */
	private static void droppedChunk(ClientGameTestContext context, TestDedicatedServerContext server) {
		SlowServer.allow((x, z) -> x != 0 || z != 4);
		visit(context, server, connection -> {
			waitForWorld(context, "w1");
			context.waitFor(minecraft -> ChunkMemory.isFilled(0, 4), TIMEOUT);
			server.runOnServer(minecraft -> {
				ServerPlayer player = minecraft.getPlayerList().getPlayers().get(0);
				ServerLevel level = minecraft.overworld();
				player.connection.send(new ClientboundSetChunkCacheCenterPacket(100, 100));
				player.connection.send(new ClientboundLevelChunkWithLightPacket(level.getChunk(0, 4), level.getLightEngine(), null, null));
				player.connection.send(new ClientboundSetChunkCacheCenterPacket(0, 0));
			});
			context.waitFor(minecraft -> ChunkMemory.stats().dropped() > 0 && minecraft.level.getChunkSource().hasChunk(0, 4), TIMEOUT);
			VisitStats stats = stats(context);
			check(stats.dropped() == 1 && stats.revived() == 1, "버린 청크를 되살린 것이 아닙니다: " + stats);
			check(!context.computeOnClient(minecraft -> ChunkMemory.isFilled(0, 4)), "이번에 받은 청크를 옛 저장본으로 봅니다");
		});
	}

	/** 주소와 월드의 이름이 같아도 지형이 다르면 다른 월드다. 앞 월드의 저장본을 보여 주지 않는다. */
	private static void otherWorld(ClientGameTestContext context, TestDedicatedServerContext server) {
		visit(context, server, connection -> {
			waitForWorld(context, "w2");
			pass(context, 2000);
			waitForTerrain(connection, false);
			Picture picture = look(context, "chunk-memory-other-world");
			check(picture.magenta == 0 && picture.orange == 0, "다른 월드의 저장본이 보입니다: " + picture);
			check(stats(context).filled() == 0, "처음 온 월드인데 저장본을 채웠습니다: " + stats(context));
		});
	}

	/** 앞 월드로 돌아오면 다시 알아보고 채운다. 설정 화면에서 지우면 보이던 것도 파일도 없어진다. */
	private static void backAndClear(ClientGameTestContext context, TestDedicatedServerContext server) {
		visit(context, server, connection -> {
			waitForWorld(context, "w1");
			waitForFilled(context);
			waitForTerrain(connection, false);
			Picture picture = look(context, "chunk-memory-back");
			check(picture.orange > SEEN, "아는 월드로 돌아왔는데 저장해 둔 지형이 보이지 않습니다: " + picture);

			context.setScreen(() -> new ModuleSettingsScreen(null, Modules.CHUNK_MEMORY));
			context.waitTicks(3);
			context.takeScreenshot("settings-chunk-memory");
			pressScreenButton(context, "cafeteria.action.chunk_memory_clear");
			context.waitTicks(3);
			check(stats(context).filledNow() > 0 && savedFiles() > 0, "지우기를 한 번만 눌렀는데 지웠습니다");
			pressScreenButton(context, "cafeteria.screen.reset_again");
			context.waitTicks(3);
			check(stats(context).filledNow() == 0 && !has(context, 4, 0), "저장한 것을 지웠는데 채워 둔 것이 남아 있습니다");
			context.waitFor(minecraft -> ChunkMemory.savedBytes() == 0, TIMEOUT);
			check(savedFiles() == 0, "저장한 것을 지웠는데 파일이 남아 있습니다");
			context.runOnClient(minecraft -> Game.setScreen(null));
		});
	}

	private static void afterClear(ClientGameTestContext context, TestDedicatedServerContext server) {
		visit(context, server, connection -> {
			waitForWorld(context, "w1");
			pass(context, 2000);
			check(stats(context).filled() == 0, "저장한 것을 지웠는데 저장본을 채웠습니다: " + stats(context));
		});
	}

	/** 스폰이 똑같은 두 월드를 다 가 보았다. 스폰만 왔을 때는 어느 쪽인지 알 수 없으므로, 두 월드가 다른 자리는 비워 둔다. */
	private static void sameSpawn(ClientGameTestContext context, TestDedicatedServerContext server) {
		// 앞의 검사는 둘레만 저장해 두었다. 1.20.1 의 서버는 서쪽 줄부터 보내서, 그대로 들어가면 모르는 청크가 먼저 와 같은 월드가 새 폴더에 한 벌 더 저장된다.
		context.runOnClient(minecraft -> ChunkMemory.clear());
		SlowServer.allowAll();
		visit(context, server, connection -> {
			waitForWorld(context, "w1");
			waitForTerrain(connection, true);
		});
		build(server, 0, 2, "cyan_concrete");
		visit(context, server, connection -> {
			waitForWorld(context, "w2");
			waitForTerrain(connection, true);
		});
		SlowServer.allow(SLOW);
		visit(context, server, connection -> {
			context.waitFor(minecraft -> ChunkMemory.stats().world() != null, TIMEOUT);
			pass(context, 2000);
			waitForTerrain(connection, false);
			Picture picture = look(context, "chunk-memory-same-spawn");
			check(picture.magenta == 0 && picture.orange == 0, "스폰이 똑같은 다른 월드의 저장본이 보입니다: " + picture);
			check(stats(context).filledNow() == 0, "어느 월드인지 모르는데 저장본을 채웠습니다: " + stats(context));
		});
	}

	private static void visit(ClientGameTestContext context, TestDedicatedServerContext server, Body body) {
		try (AutoCloseable connection = server.connect()) {
			body.run(connection);
		} catch (RuntimeException e) {
			throw e;
		} catch (Exception e) {
			throw new AssertionError(e);
		}

		// 서버가 나를 내보낸 다음에 다시 들어가야 한다 (자리가 하나뿐이다).
		context.waitTicks(20);
	}

	/**
	 * 청크마다 탑을 하나씩 세운다. 높이는 청크마다 다르고, 번호가 다르면 모든 청크의 높이가 다르다.
	 *
	 * @param near 느린 서버도 보내는 둘레의 번호
	 * @param far  그 바깥의 번호
	 * @param name 그 바깥의 탑을 만들 블록
	 */
	private static void build(TestDedicatedServerContext server, int near, int far, String name) {
		server.runOnServer(minecraft -> {
			ServerLevel level = minecraft.overworld();
			BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
			BlockState air = block("air");

			for (int x = -AREA; x <= AREA; x++) {
				for (int z = -AREA; z <= AREA; z++) {
					BlockState tower = block(inside(x, z) ? "stone" : name);
					int height = 3 + Math.floorMod(x * 5 + z * 11 + (inside(x, z) ? near : far) * 3, 9) + (inside(x, z) ? 0 : 8);

					for (int i = 0; i < 6 * 6 * 20; i++) {
						pos.set(x * 16 + 5 + i % 6, GROUND + i / 36, z * 16 + 5 + i / 6 % 6);
						level.setBlock(pos, i / 36 < height ? tower : air, 2 | 16);
					}
				}
			}
		});
	}

	private static BlockState block(String name) {
		for (Block block : BuiltInRegistries.BLOCK) {
			if (BuiltInRegistries.BLOCK.getKey(block).toString().equals("minecraft:" + name)) {
				return block.defaultBlockState();
			}
		}

		throw new AssertionError("블록이 없습니다: " + name);
	}

	private static boolean inside(int x, int z) {
		return Math.abs(x) <= NEAR && Math.abs(z) <= NEAR;
	}

	/** 그 청크의 하늘에서 남쪽을 내려다본다. */
	private static void stand(ClientGameTestContext context, TestDedicatedServerContext server, int x, int z) {
		server.runCommand("tp @a " + (x * 16 + 8.5) + " " + EYES + " " + (z * 16 + 8.5) + " 0 20");
		context.waitFor(minecraft -> minecraft.player.getBlockX() >> 4 == x && minecraft.player.getBlockZ() >> 4 == z && minecraft.player.getBlockY() == EYES, TIMEOUT);
		context.waitTicks(3);
	}

	private static void waitForWorld(ClientGameTestContext context, String world) {
		context.waitFor(minecraft -> world.equals(ChunkMemory.stats().world()), TIMEOUT);
	}

	private static void waitForFilled(ClientGameTestContext context) {
		context.waitFor(minecraft -> ChunkMemory.stats().filledNow() >= MANY, TIMEOUT);
	}

	private static VisitStats stats(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> ChunkMemory.stats());
	}

	private static boolean has(ClientGameTestContext context, int x, int z) {
		return context.computeOnClient(minecraft -> minecraft.level.getChunkSource().hasChunk(x, z));
	}

	/** 틱을 돌리며 진짜 시간으로 기다린다. 늦었는지는 틱이 아니라 시각으로 정해진다. */
	private static void pass(ClientGameTestContext context, long millis) {
		long end = System.nanoTime() + millis * 1_000_000;

		while (System.nanoTime() < end) {
			context.waitTick();
		}
	}

	/** 화면 한가운데의 색을 센다. 가장자리에는 HUD 와 다른 모드의 지도(가 본 곳을 기억한다)가 있다. */
	private static Picture look(ClientGameTestContext context, String name) {
		// 새로 그린 지형은 서서히 나타난다 (26.x, Sodium).
		pass(context, 1500);
		BufferedImage image = readImage(context.takeScreenshot(name));
		int magenta = 0;
		int orange = 0;
		int blue = 0;

		for (int y = image.getHeight() / 5; y < image.getHeight(); y++) {
			for (int x = image.getWidth() * 3 / 10; x < image.getWidth() * 7 / 10; x++) {
				int rgb = image.getRGB(x, y);
				int r = rgb >> 16 & 0xFF;
				int g = rgb >> 8 & 0xFF;
				int b = rgb & 0xFF;

				if (r > 60 && b > 60 && g * 2 < r && Math.abs(r - b) < 60) {
					magenta++;
				} else if (r > 90 && g * 3 > r && g * 5 < r * 3 && b * 4 < r) {
					orange++;
				} else if (b > 60 && r * 2 < b && g * 2 < b) {
					blue++;
				}
			}
		}

		Picture picture = new Picture(magenta, orange, blue);
		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 청크 기억 화면 {} {}", name, picture);
		return picture;
	}

	private static Path folder() {
		return FabricLoader.getInstance().getGameDir().resolve("cafeteria-chunks");
	}

	private static long savedFiles() {
		if (!Files.isDirectory(folder())) {
			return 0;
		}

		try (Stream<Path> files = Files.walk(folder())) {
			return files.filter(file -> file.toString().endsWith(".mca")).count();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
