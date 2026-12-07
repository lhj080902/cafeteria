package io.github.lhj080902.cafeteria.mixin;

import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * 채팅 검색: 검색칸을 바닐라와 같은 방법으로 화면 위젯 목록의 맨 뒤에 더한다.
 * Fabric 의 Screens.getButtons 에 더하면, 입력칸이 그리기 목록에 없는 채팅 화면에서는 입력칸 앞에 들어가서
 * "첫 입력칸 = 채팅 입력칸"으로 보는 다른 모드와 검사가 검색칸을 집는다.
 */
@Mixin(Screen.class)
public interface ScreenInvoker {
	@Invoker("addRenderableWidget")
	<T extends GuiEventListener & Renderable & NarratableEntry> T cafeteria$addRenderableWidget(T widget);
}
