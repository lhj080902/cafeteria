package io.github.lhj080902.cafeteria.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.lhj080902.cafeteria.pack.PackLoading;
import io.github.lhj080902.cafeteria.pack.ZipEntryIndex;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Enumeration;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * zip 리소스팩의 목록을 만들 때 zip 전체 대신 묻는 폴더의 항목만 훑는다 (ZipEntryIndex).
 * 바닐라의 거르기는 그대로 지나가므로 나오는 목록은 같다.
 */
@Mixin(FilePackResources.class)
public abstract class FilePackResourcesMixin {
	@Shadow
	private String addPrefix(String path) {
		throw new AssertionError();
	}

	@WrapOperation(method = "getNamespaces", at = @At(value = "INVOKE", target = "Ljava/util/zip/ZipFile;entries()Ljava/util/Enumeration;", remap = false), require = 0)
	private Enumeration<? extends ZipEntry> cafeteria$entriesOfType(ZipFile zip, Operation<Enumeration<? extends ZipEntry>> original, PackType type) {
		return cafeteria$entries(zip, type.getDirectory() + "/", original);
	}

	@WrapOperation(method = "listResources", at = @At(value = "INVOKE", target = "Ljava/util/zip/ZipFile;entries()Ljava/util/Enumeration;", remap = false), require = 0)
	private Enumeration<? extends ZipEntry> cafeteria$entriesOfFolder(ZipFile zip, Operation<Enumeration<? extends ZipEntry>> original, PackType type, String namespace, String folder, PackResources.ResourceOutput output) {
		return cafeteria$entries(zip, type.getDirectory() + "/" + namespace + "/" + folder + "/", original);
	}

	@Unique
	private Enumeration<? extends ZipEntry> cafeteria$entries(ZipFile zip, String prefix, Operation<Enumeration<? extends ZipEntry>> original) {
		if (PackLoading.fast()) {
			return ZipEntryIndex.startingWith(zip, addPrefix(prefix));
		}

		PackLoading.countZipScan();
		return original.call(zip);
	}
}
