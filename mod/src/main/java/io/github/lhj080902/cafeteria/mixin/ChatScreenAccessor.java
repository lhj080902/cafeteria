package io.github.lhj080902.cafeteria.mixin;

import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 채팅 검색: 채팅 입력칸과 검색칸 사이에서 초점을 옮길 때 입력칸을, 클릭을 바닐라에 맡길지 정할 때 명령어 자동 완성을 쓴다. */
@Mixin(ChatScreen.class)
public interface ChatScreenAccessor {
	@Accessor("input")
	EditBox cafeteria$input();

	@Accessor("commandSuggestions")
	CommandSuggestions cafeteria$commandSuggestions();
}
