package io.github.lhj080902.cafeteria.compat;

import com.mojang.blaze3d.font.GlyphInfo;
import com.mojang.blaze3d.font.GlyphProvider;
import it.unimi.dsi.fastutil.ints.IntCollection;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.util.Mth;

/** 글꼴 공급자의 글자 (1.21.4: getGlyph 가 GlyphInfo 를 준다). 판마다 글자의 형식과, 공급자에게 물어야 하는 글자가 다르다. */
public final class Glyphs {
	private Glyphs() {
	}

	/** provider.getGlyph 가 준 글자의 너비. 바닐라가 글자를 너비별로 나눌 때 쓰는 값이다. */
	public static int width(Object glyph) {
		return Mth.ceil(((GlyphInfo) glyph).getAdvance(false));
	}

	/** provider 에게 물어볼 글자: provider 가 가졌다고 하는 글자. open 은 아직 아무 공급자도 맡지 않은 글자다. */
	public static IntCollection candidates(GlyphProvider provider, IntSet open) {
		return provider.getSupportedGlyphs();
	}
}
