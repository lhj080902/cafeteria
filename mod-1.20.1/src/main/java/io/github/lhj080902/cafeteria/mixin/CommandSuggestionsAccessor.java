package io.github.lhj080902.cafeteria.mixin;

import net.minecraft.client.gui.components.CommandSuggestions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 채팅 검색: 명령어 자동 완성 목록이 떠 있는지 본다. 1.20.1 의 CommandSuggestions 에는 1.21.4 의 isVisible 이 없다 (그 메서드가 보는 필드를 읽는다). */
@Mixin(CommandSuggestions.class)
public interface CommandSuggestionsAccessor {
	@Accessor("suggestions")
	CommandSuggestions.SuggestionsList cafeteria$suggestions();
}
