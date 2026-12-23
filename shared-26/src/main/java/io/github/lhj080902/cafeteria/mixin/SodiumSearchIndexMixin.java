package io.github.lhj080902.cafeteria.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.regex.Pattern;

/**
 * Sodium 의 비디오 설정을 누르면 게임이 꺼지던 것을 막는다. Sodium 이 없으면 대상이 없어 아무 일도 하지 않는다.
 *
 * <p>Sodium 은 그 화면을 열 때 설정 이름으로 검색 색인을 만드는데, 글자도 숫자도 없는 이름에서 예외를 던진다. 그러면 버튼이 없는 반쪽 화면이 남고,
 * 다음 프레임에 그것을 그리다가 게임이 꺼진다. 서버 리소스팩은 설정 이름을 그림 글자 하나로 바꿔 두기도 하고, FastPack 이 그 팩을 남겨 두면 서버 밖에서도 그렇다.
 */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.config.search.BigramSearchIndex")
public abstract class SodiumSearchIndexMixin {
	/** 검색할 수 있는 글자: Sodium 이 색인을 만들기 전에 지우는 것(그 클래스의 NON_WORD)의 정반대. */
	@Unique
	private static final Pattern cafeteria$SEARCHABLE = Pattern.compile("[\\w&&[^_]]", Pattern.UNICODE_CHARACTER_CLASS);

	/** Sodium 은 이름이 null 이면 건너뛴다. 그 설정은 목록에 그대로 있고, 검색으로만 나오지 않는다 (찾을 글자가 없다). */
	@ModifyExpressionValue(method = "rebuildIndex", at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/config/search/TextSource;getText()Ljava/lang/String;"), require = 0)
	private String cafeteria$skipUnsearchableName(String name) {
		return name != null && cafeteria$SEARCHABLE.matcher(name).find() ? name : null;
	}
}
