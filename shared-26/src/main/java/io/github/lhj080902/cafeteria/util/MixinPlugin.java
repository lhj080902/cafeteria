package io.github.lhj080902.cafeteria.util;

import java.util.List;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * 믹스인 설정(cafeteria.mixins.json)의 플러그인. Sodium 의 클래스를 고치는 믹스인은 Sodium 이 있을 때만 올린다.
 * 없는데 올리면 게임은 켜지지만, Mixin 이 대상 클래스를 찾다가 "Error loading class ... ClassNotFoundException" 경고를 켤 때마다 로그에 남긴다.
 * 3D 아이템 모델을 빨리 그리는 믹스인(mixin.itemmodel)은 같은 일을 하는 시험판 모드(cafeteria-fps-test)가 있으면 올리지 않는다.
 * 게임 클래스보다 먼저 불리므로 여기서는 Minecraft 클래스를 쓰지 않는다.
 * 하는 일이 없는 메서드도 적어 둔다: 기본 구현은 새 로더의 Mixin 에만 있고, 26.3 이 받는 가장 낮은 로더(0.19.3)에는 없다.
 */
public class MixinPlugin implements IMixinConfigPlugin {
	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		if (mixinClassName.contains(".mixin.itemmodel.") && FabricLoader.getInstance().isModLoaded("cafeteria-fps-test")) {
			return false;
		}

		return !targetClassName.startsWith("net.caffeinemc.mods.sodium.") || FabricLoader.getInstance().isModLoaded("sodium");
	}

	@Override
	public void onLoad(String mixinPackage) {
	}

	@Override
	public String getRefMapperConfig() {
		return null;
	}

	@Override
	public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
	}

	@Override
	public List<String> getMixins() {
		return null;
	}

	@Override
	public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
	}

	@Override
	public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
	}
}
