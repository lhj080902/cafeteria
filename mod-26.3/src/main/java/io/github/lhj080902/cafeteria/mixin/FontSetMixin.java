package io.github.lhj080902.cafeteria.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.font.GlyphProvider;
import io.github.lhj080902.cafeteria.pack.GlyphSelection;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.IntConsumer;
import it.unimi.dsi.fastutil.ints.IntList;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.client.gui.font.FontOption;
import net.minecraft.client.gui.font.FontSet;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;
import java.util.Set;

/** 글자마다 공급자를 차례로 물어보는 대신 공급자마다 가진 글자만 훑어서 고른다 (GlyphSelection). */
@Mixin(FontSet.class)
public abstract class FontSetMixin {
	@Shadow
	@Final
	private Int2ObjectMap<IntList> glyphsByWidth;

	@WrapOperation(method = "selectProviders", at = @At(value = "INVOKE", target = "Lit/unimi/dsi/fastutil/ints/IntSet;forEach(Lit/unimi/dsi/fastutil/ints/IntConsumer;)V", remap = false), require = 0)
	private void cafeteria$selectByProvider(IntSet codepoints, IntConsumer vanilla, Operation<Void> original, List<GlyphProvider.Conditional> providers, Set<FontOption> options) {
		List<GlyphProvider> candidates = providers.stream().filter(provider -> provider.filter().apply(options)).map(GlyphProvider.Conditional::provider).toList();

		if (!GlyphSelection.select(codepoints, candidates, glyphsByWidth, vanilla)) {
			original.call(codepoints, vanilla);
		}
	}
}
