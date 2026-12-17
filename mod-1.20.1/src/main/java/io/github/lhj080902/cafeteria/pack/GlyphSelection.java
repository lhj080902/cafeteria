package io.github.lhj080902.cafeteria.pack;

import com.mojang.blaze3d.font.GlyphInfo;
import com.mojang.blaze3d.font.GlyphProvider;
import com.mojang.blaze3d.font.SpaceProvider;
import com.mojang.blaze3d.font.TrueTypeGlyphProvider;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntCollection;
import it.unimi.dsi.fastutil.ints.IntConsumer;
import it.unimi.dsi.fastutil.ints.IntIterator;
import it.unimi.dsi.fastutil.ints.IntList;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.client.gui.font.AllMissingGlyphProvider;
import net.minecraft.client.gui.font.providers.BitmapProvider;
import net.minecraft.client.gui.font.providers.UnihexProvider;
import net.minecraft.util.Mth;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 글자마다 그 글자를 그릴 공급자(비트맵, TTF 등)를 고른다.
 *
 * <p>바닐라는 글자 하나마다 공급자를 처음부터 하나씩 물어본다. 글자가 수만 개(유니코드 글꼴)이고 공급자가 천 개를 넘는 서버 팩에서는 수천만 번이 된다.
 * 여기서는 거꾸로 공급자마다 자기가 가진 글자만 훑는다. 앞의 공급자가 맡은 글자는 건너뛰므로 고른 결과는 같다.
 */
public final class GlyphSelection {
	/** 가진 글자라고 한 것에만 답하는 바닐라 공급자 (TTF 만 예외다. assign 참고). 다른 모드의 공급자는 그런지 알 수 없어서 하나라도 섞이면 바닐라에 맡긴다. */
	private static final Set<Class<?>> KNOWN = Set.of(BitmapProvider.class, SpaceProvider.class, UnihexProvider.class, TrueTypeGlyphProvider.class, AllMissingGlyphProvider.class);

	private GlyphSelection() {
	}

	private interface Answer {
		/** codepoint 를 provider 가 맡았다. info 가 null 이면 "없는 글자" 그림이다. */
		void accept(GlyphProvider provider, int codepoint, GlyphInfo info);
	}

	/**
	 * FontSet 이 쓸 공급자를 고르고 너비별 글자를 채운다.
	 *
	 * @param providers 앞의 것이 먼저다
	 * @param vanilla 글자 하나를 바닐라대로 고르는 함수. 맡은 글자가 있는 공급자를 "쓰는 공급자"로 적는 것은 이 함수에 맡긴다 (공급자마다 한 번만 부른다)
	 * @return 하지 않았으면 false (바닐라대로 해야 한다)
	 */
	public static boolean select(IntSet codepoints, List<GlyphProvider> providers, Int2ObjectMap<IntList> byWidth, IntConsumer vanilla) {
		Set<GlyphProvider> used = new HashSet<>();

		return assign(codepoints, providers, (provider, codepoint, info) -> {
			if (used.add(provider)) {
				vanilla.accept(codepoint);
			} else {
				byWidth.computeIfAbsent(Mth.ceil(info.getAdvance(false)), width -> new IntArrayList()).add(codepoint);
			}
		});
	}

	/**
	 * 고르기 전에 글자를 미리 한 번 물어본다. 바닐라처럼 띄어쓰기는 묻지 않는다.
	 *
	 * @return 하지 않았으면 false (바닐라대로 해야 한다)
	 */
	public static boolean preload(IntSet codepoints, List<GlyphProvider> providers) {
		IntSet asked = new IntOpenHashSet(codepoints);
		asked.remove(' ');
		return assign(asked, providers, (provider, codepoint, info) -> {
		});
	}

	private static boolean assign(IntSet codepoints, List<GlyphProvider> providers, Answer answer) {
		if (!PackLoading.fast() || !providers.stream().allMatch(provider -> KNOWN.contains(provider.getClass()))) {
			return false;
		}

		PackLoading.countFont();
		IntSet open = new IntOpenHashSet(codepoints);

		for (GlyphProvider provider : providers) {
			if (open.isEmpty()) {
				break;
			}

			// 무엇을 물어도 "없는 글자" 그림으로 답한다. 뒤의 공급자는 쓰이지 않는다.
			if (provider instanceof AllMissingGlyphProvider) {
				answer.accept(provider, open.iterator().nextInt(), null);
				break;
			}

			// 1.20.1 의 TTF 공급자는 0~65534 를 모두 가졌다고 하고, 정말 있는지는 물어봐야 안다. 그 밖의 글자도 글꼴에 있으면 답한다. 그래서 아직 남은 글자를 다 묻는다.
			IntCollection candidates = provider instanceof TrueTypeGlyphProvider ? new IntArrayList(open) : provider.getSupportedGlyphs();

			for (IntIterator iterator = candidates.iterator(); iterator.hasNext(); ) {
				int codepoint = iterator.nextInt();

				if (open.contains(codepoint)) {
					GlyphInfo info = provider.getGlyph(codepoint);

					if (info != null) {
						open.remove(codepoint);
						answer.accept(provider, codepoint, info);
					}
				}
			}
		}

		return true;
	}
}
