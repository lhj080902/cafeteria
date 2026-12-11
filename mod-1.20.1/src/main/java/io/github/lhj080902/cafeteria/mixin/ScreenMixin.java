package io.github.lhj080902.cafeteria.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.util.SoupCompat;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractCommandBlockEditScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.client.gui.screens.inventory.JigsawBlockEditScreen;
import net.minecraft.client.gui.screens.inventory.StructureBlockEditScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Screen.class)
public abstract class ScreenMixin {
	/**
	 * 깨끗한 메뉴 배경: 바닐라의 어두운 배경 대신 설정한 만큼만 어둡게 덮는다.
	 * 1.20.1 은 메뉴 뒤를 흐리게 하지 않고 (흐림 효과는 1.20.5 부터다), 월드 안에서 연 화면의 배경을 어두운 그라데이션 하나로 그린다. 그 그라데이션을 바꾼다.
	 * 월드 밖에서 연 화면의 흙 배경은 그대로 둔다: 1.20.1 은 그 뒤에 파노라마를 그리지 않아서 덮개를 바꾸면 검은 화면이 된다.
	 */
	@WrapOperation(method = "renderBackground", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;fillGradient(IIIIII)V"), require = 0)
	private void cafeteria$dimBackground(GuiGraphics graphics, int x1, int y1, int x2, int y2, int colorFrom, int colorTo, Operation<Void> original) {
		// SoupVisuals 의 메뉴 화면은 자기 배경을 쓰므로 건드리지 않는다.
		if (!Modules.MENU_BACKGROUND.isEnabled() || SoupCompat.isSoupScreen(this) || cafeteria$keepsVanillaBackground()) {
			original.call(graphics, x1, y1, x2, y2, colorFrom, colorTo);
			return;
		}

		int color = Modules.MENU_BACKGROUND.dimColor();

		if (color != 0) {
			graphics.fill(x1, y1, x2, y2, color);
		}
	}

	/**
	 * 1.21.4 에서 이 모듈이 건드리지 않는 화면인지. 1.21.4 의 컨테이너·표지판·책·명령 블록·직소·구조물 블록 화면은 메뉴 배경이 아니라
	 * 이 그라데이션(renderTransparentBackground)을 쓰는데, 1.20.1 은 이 화면들도 같은 renderBackground 를 거친다.
	 */
	@Unique
	private boolean cafeteria$keepsVanillaBackground() {
		Object self = this;
		return self instanceof AbstractContainerScreen<?> || self instanceof AbstractSignEditScreen || self instanceof BookEditScreen || self instanceof BookViewScreen
			|| self instanceof AbstractCommandBlockEditScreen || self instanceof JigsawBlockEditScreen || self instanceof StructureBlockEditScreen;
	}
}
