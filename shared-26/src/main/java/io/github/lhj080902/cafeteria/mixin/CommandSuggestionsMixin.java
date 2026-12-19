package io.github.lhj080902.cafeteria.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.brigadier.suggestion.Suggestions;
import io.github.lhj080902.cafeteria.gui.MacroScreen;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

/**
 * 매크로 화면의 명령어 자동완성(제안 목록과 인수 안내)을 치고 있는 줄 옆에 띄운다. 바닐라는 명령 블록 화면에 맞춘 높이 72 에 고정해 둔다.
 * 적용하지 못하면 그 높이에 뜬다.
 */
@Mixin(CommandSuggestions.class)
public abstract class CommandSuggestionsMixin {
	@Shadow
	@Final
	private Screen screen;
	@Shadow
	@Final
	EditBox input;
	@Shadow
	@Final
	int suggestionLineLimit;
	@Shadow
	@Final
	private List<FormattedCharSequence> commandUsage;

	@ModifyExpressionValue(method = "showSuggestions", at = @At(value = "CONSTANT", args = "intValue=72"), require = 0)
	private int cafeteria$suggestionsTop(int top, @Local Suggestions suggestions) {
		return screen instanceof MacroScreen macros ? macros.suggestionsTop(input, Math.min(suggestions.getList().size(), suggestionLineLimit)) : top;
	}

	@ModifyExpressionValue(method = "extractUsage", at = @At(value = "CONSTANT", args = "intValue=72"), require = 0)
	private int cafeteria$usageTop(int top) {
		return screen instanceof MacroScreen macros ? macros.suggestionsTop(input, commandUsage.size()) : top;
	}
}
