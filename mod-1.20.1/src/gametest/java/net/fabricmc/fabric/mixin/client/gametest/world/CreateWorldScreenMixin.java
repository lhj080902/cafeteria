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

package net.fabricmc.fabric.mixin.client.gametest.world;

import java.io.IOException;
import java.nio.file.Files;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.serialization.Lifecycle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import net.fabricmc.fabric.impl.client.gametest.util.ClientGameTestImpl;
import net.fabricmc.fabric.impl.client.gametest.util.DedicatedServerImplUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationContext;
import net.minecraft.core.LayeredRegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.RegistryLayer;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.levelgen.WorldDimensions;
import net.minecraft.world.level.storage.PrimaryLevelData;

@Mixin(CreateWorldScreen.class)
public abstract class CreateWorldScreenMixin {
	@Shadow
	protected abstract LevelSettings createLevelSettings(boolean debug);

	// 1.20.1: onCreate 는 confirmWorldCreation 을 부르기 전에 PrimaryLevelData 를 만들지 않는다 (나중에 createNewWorld 가 만든다).
	// 그래서 4.1.1 처럼 지역 변수로 받지 않고 createNewWorld 와 같은 방법으로 여기서 만든다. Lifecycle 은 호출 인수로 넘어오는 값을 쓴다.
	// confirmWorldCreation 이 onCreate 의 마지막 호출이므로, 부르지 않고 넘어가는 것은 4.1.1 의 cancel 과 같다.
	@WrapOperation(method = "onCreate", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/worldselection/WorldOpenFlows;confirmWorldCreation(Lnet/minecraft/client/Minecraft;Lnet/minecraft/client/gui/screens/worldselection/CreateWorldScreen;Lcom/mojang/serialization/Lifecycle;Ljava/lang/Runnable;Z)V"))
	@SuppressWarnings("deprecation")
	private void createLevelDataForServers(Minecraft client, CreateWorldScreen screen, Lifecycle lifecycle, Runnable createWorld, boolean skipWarning, Operation<Void> original, @Local WorldCreationContext settings, @Local WorldDimensions.Complete dimensions, @Local LayeredRegistryAccess<RegistryLayer> dynamicRegistries) {
		if (DedicatedServerImplUtil.saveLevelDataTo != null) {
			LevelSettings levelSettings = createLevelSettings(dimensions.specialWorldProperty() == PrimaryLevelData.SpecialWorldProperty.DEBUG);
			PrimaryLevelData levelProperties = new PrimaryLevelData(levelSettings, settings.options(), dimensions.specialWorldProperty(), lifecycle);
			CompoundTag levelDatInner = levelProperties.createTag(dynamicRegistries.compositeAccess(), null);
			CompoundTag levelDat = new CompoundTag();
			levelDat.put("Data", levelDatInner);

			try {
				Files.createDirectories(DedicatedServerImplUtil.saveLevelDataTo);
				// 1.20.1 의 NbtIo.writeCompressed 는 Path 가 아니라 File 을 받는다
				NbtIo.writeCompressed(levelDat, DedicatedServerImplUtil.saveLevelDataTo.resolve("level.dat").toFile());
			} catch (IOException e) {
				ClientGameTestImpl.LOGGER.error("Failed to save dedicated server level data", e);
			}
		} else {
			original.call(client, screen, lifecycle, createWorld, skipWarning);
		}
	}
}
