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

package net.fabricmc.fabric.mixin.client.gametest;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

// 1.20.1: ClientChunkCache.Storage 는 패키지 전용 클래스라 이 파일에서 이름으로 가리킬 수 없어 문자열로 지정한다
// (4.1.1 은 접근 확장으로 열었다). Storage 객체는 TestClientWorldContextImpl 이 리플렉션으로 꺼낸다.
@Mixin(targets = "net.minecraft.client.multiplayer.ClientChunkCache$Storage")
public interface ClientChunkMapAccessor {
	@Accessor("viewCenterX")
	int getCenterChunkX();

	@Accessor("viewCenterZ")
	int getCenterChunkZ();
}
