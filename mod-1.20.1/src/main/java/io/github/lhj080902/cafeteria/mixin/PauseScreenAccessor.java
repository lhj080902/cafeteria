package io.github.lhj080902.cafeteria.mixin;

import net.minecraft.client.gui.screens.PauseScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 게임 중 서버 목록: Esc 메뉴가 메뉴 버튼을 보여 주는지 본다 (F3+Esc 로 연 멈춤 화면에는 버튼이 없다). 1.20.1 의 PauseScreen 에는 1.21.4 의 showsPauseMenu 가 없다. */
@Mixin(PauseScreen.class)
public interface PauseScreenAccessor {
	@Accessor("showPauseMenu")
	boolean cafeteria$showPauseMenu();
}
