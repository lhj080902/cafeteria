package io.github.lhj080902.cafeteria.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.github.lhj080902.cafeteria.pack.PackLoading;
import net.minecraft.client.renderer.texture.SpriteLoader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 아틀라스를 새로 만들 때 지금 크기를 최솟값으로 삼지 않는다.
 *
 * <p>바닐라는 한 번 커진 아틀라스를 줄이지 않는다. 큰 서버 팩을 한 번 올리면 내린 뒤에도 게임을 끌 때까지 그 크기(16384x16384 면 1 GB 가 넘는다)로
 * 다시 만들어 올린다. 필요한 크기는 어차피 새로 계산하므로 최솟값이 없어도 된다.
 */
@Mixin(SpriteLoader.class)
public abstract class SpriteLoaderMixin {
	@ModifyExpressionValue(method = "create", at = {
			@At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/texture/TextureAtlas;getWidth()I"),
			@At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/texture/TextureAtlas;getHeight()I")
	}, require = 0)
	private static int cafeteria$noMinimumSize(int size) {
		return PackLoading.fast() ? 0 : size;
	}
}
