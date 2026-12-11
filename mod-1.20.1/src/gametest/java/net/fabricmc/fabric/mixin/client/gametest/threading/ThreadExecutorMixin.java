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

package net.fabricmc.fabric.mixin.client.gametest.threading;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.thread.BlockableEventLoop;
import net.fabricmc.fabric.impl.client.gametest.threading.NetworkSynchronizer;

@Mixin(BlockableEventLoop.class)
public class ThreadExecutorMixin {
	// 1.20.1: 작업을 큐에 넣는 메서드는 tell(R) 이다 (1.21.4 의 schedule(R) 과 같은 일)
	// ProcessorHandle.tell(Object) 의 브리지 메서드도 이름이 tell 이라서 서술자까지 적는다 (이름만 적으면 개발 환경에서 둘 다 고를 수 있다)
	// 1.20.1 은 Java 17 이라 switch 의 형식 패턴 대신 instanceof 로 나눈다
	@Inject(method = "tell(Ljava/lang/Runnable;)V", at = @At("HEAD"))
	private void onPacketHandlerSchedule(Runnable task, CallbackInfo ci) {
		Object self = this;

		if (self instanceof Minecraft) {
			NetworkSynchronizer.CLIENTBOUND.preTaskAdded(task);
		} else if (self instanceof MinecraftServer) {
			NetworkSynchronizer.SERVERBOUND.preTaskAdded(task);
		}
	}

	@Inject(method = "doRunTask", at = @At(value = "INVOKE", target = "Ljava/lang/Runnable;run()V", remap = false, shift = At.Shift.AFTER))
	private void onPacketHandlerRun(Runnable task, CallbackInfo ci) {
		Object self = this;

		if (self instanceof Minecraft) {
			NetworkSynchronizer.CLIENTBOUND.postTaskRun(task);
		} else if (self instanceof MinecraftServer) {
			NetworkSynchronizer.SERVERBOUND.postTaskRun(task);
		}
	}
}
