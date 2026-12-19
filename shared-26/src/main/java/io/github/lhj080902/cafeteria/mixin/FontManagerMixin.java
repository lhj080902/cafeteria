package io.github.lhj080902.cafeteria.mixin;

import com.google.common.collect.Lists;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.font.GlyphProvider;
import io.github.lhj080902.cafeteria.pack.GlyphSelection;
import it.unimi.dsi.fastutil.ints.IntConsumer;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.client.gui.font.FontManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

/** 글자 정보를 미리 읽을 때도 공급자마다 가진 글자만 훑는다 (GlyphSelection). */
@Mixin(FontManager.class)
public abstract class FontManagerMixin {
	@WrapOperation(method = "finalizeProviderLoading", at = @At(value = "INVOKE", target = "Lit/unimi/dsi/fastutil/ints/IntSet;forEach(Lit/unimi/dsi/fastutil/ints/IntConsumer;)V", remap = false), require = 0)
	private void cafeteria$preloadByProvider(IntSet codepoints, IntConsumer vanilla, Operation<Void> original, List<GlyphProvider.Conditional> providers, GlyphProvider.Conditional fallback) {
		// 이 목록은 뒤의 것이 먼저다.
		if (!GlyphSelection.preload(codepoints, Lists.reverse(providers).stream().map(GlyphProvider.Conditional::provider).toList())) {
			original.call(codepoints, vanilla);
		}
	}
}
