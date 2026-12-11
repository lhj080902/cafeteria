// Fabric API (Apache-2.0) fabric-client-gametest-api-v1 4.1.1 을 1.20.1 로 옮겨 고침
/*
 * Copyright (c) 2016, 2017, 2018, 2019 FabricMC
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package net.fabricmc.fabric.impl.client.gametest.context;

import java.lang.reflect.Field;
import java.util.Objects;

import org.jetbrains.annotations.Nullable;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestClientWorldContext;
import net.fabricmc.fabric.impl.client.gametest.threading.ThreadingImpl;
import net.fabricmc.fabric.mixin.client.gametest.ClientChunkMapAccessor;
import net.fabricmc.fabric.mixin.client.gametest.ClientWorldAccessor;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.server.level.ChunkMap;

public class TestClientWorldContextImpl implements TestClientWorldContext {
	private final ClientGameTestContext context;

	public TestClientWorldContextImpl(ClientGameTestContext context) {
		this.context = context;
	}

	@Override
	public int waitForChunksDownload(int timeout) {
		ThreadingImpl.checkOnGametestThread("waitForChunksDownload");

		return context.waitFor(TestClientWorldContextImpl::areChunksLoaded, timeout);
	}

	@Override
	public int waitForChunksRender(boolean waitForDownload, int timeout) {
		ThreadingImpl.checkOnGametestThread("waitForChunksRender");

		return context.waitFor(client -> (!waitForDownload || areChunksLoaded(client)) && areChunksRendered(client), timeout);
	}

	private static boolean areChunksLoaded(Minecraft client) {
		int viewDistance = client.options.getEffectiveRenderDistance();
		ClientLevel world = Objects.requireNonNull(client.level);
		ClientChunkMapAccessor chunksAccessor = (ClientChunkMapAccessor) getChunkStorage(world.getChunkSource());
		int centerChunkX = chunksAccessor.getCenterChunkX();
		int centerChunkZ = chunksAccessor.getCenterChunkZ();

		for (int dz = -viewDistance; dz <= viewDistance; dz++) {
			for (int dx = -viewDistance; dx <= viewDistance; dx++) {
				// 1.20.1: 서버는 시야 거리 안의 네모 전체가 아니라 ChunkMap.isChunkInRange 가 참인 청크만 보낸다 (네 귀퉁이가 빠진다).
				// 1.21.4 의 서버는 테두리 밖으로 두 칸을 더 쳐서 네모 전체를 보내므로 4.1.1 은 네모 전체를 기다렸다.
				// 여기서도 네모 전체를 기다리면 오지 않는 귀퉁이 청크를 끝까지 기다리므로, 서버가 보내는 청크만 본다.
				if (!ChunkMap.isChunkInRange(centerChunkX + dx, centerChunkZ + dz, centerChunkX, centerChunkZ, viewDistance)) {
					continue;
				}

				if (world.getChunk(centerChunkX + dx, centerChunkZ + dz, ChunkStatus.FULL, false) == null) {
					return false;
				}
			}
		}

		return true;
	}

	@Nullable
	private static Field storageField = null;

	// 1.20.1: ClientChunkCache.Storage 는 패키지 전용 클래스라 접근자 믹스인의 반환 형식으로 쓸 수 없다 (4.1.1 은 접근 확장으로 열었다).
	// 그래서 ClientChunkCache 의 필드 가운데 형식이 ClientChunkCache 의 중첩 클래스인 것 (storage, 하나뿐) 을 리플렉션으로 읽는다.
	// 배포 환경에서는 필드 이름이 난독화돼 있으므로 필드 이름이 아니라 형식으로 찾는다 (중첩 클래스의 실행 시 이름은 어느 환경이든
	// "바깥 클래스 이름$..." 꼴이다). storage 는 시야 거리가 바뀌면 새 객체로 바뀌므로 값은 매번 읽는다.
	private static Object getChunkStorage(ClientChunkCache chunkCache) {
		if (storageField == null) {
			String nestedPrefix = ClientChunkCache.class.getName() + "$";

			for (Field field : ClientChunkCache.class.getDeclaredFields()) {
				if (field.getType().getName().startsWith(nestedPrefix)) {
					field.setAccessible(true);
					storageField = field;
					break;
				}
			}

			if (storageField == null) {
				throw new IllegalStateException("Could not find ClientChunkCache.storage");
			}
		}

		try {
			return storageField.get(chunkCache);
		} catch (IllegalAccessException e) {
			throw new IllegalStateException(e);
		}
	}

	private static boolean areChunksRendered(Minecraft client) {
		ClientLevel world = Objects.requireNonNull(client.level);
		return ((ClientWorldAccessor) world).getChunkUpdaters().isEmpty() && client.levelRenderer.hasRenderedAllChunks();
	}
}
