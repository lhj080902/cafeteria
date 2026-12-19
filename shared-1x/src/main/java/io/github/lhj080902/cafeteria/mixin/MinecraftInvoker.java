package io.github.lhj080902.cafeteria.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** 채팅 검색 키: 바닐라 채팅 키(T)와 같은 방법으로 채팅을 연다 (채팅을 막아 둔 상태면 바닐라 안내가 뜬다). */
@Mixin(Minecraft.class)
public interface MinecraftInvoker {
	@Invoker("openChatScreen")
	void cafeteria$openChatScreen(String text);
}
