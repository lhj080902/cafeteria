package io.github.lhj080902.cafeteria.test;

import net.minecraft.client.gui.components.AbstractButton;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.world.item.alchemy.Potion;

/**
 * 게임 테스트의 1.21.4 만의 부분: Inputs 가 부르는 입력 이벤트, 그리고 1.20.1 과 이름이 다른 바닐라 호출.
 * 공통 코드(shared/src/gametest)는 이것을 import static 으로 이름만 불러 쓴다. 같은 이름은 판마다 TreeHelpers 나 PairHelpers 한 곳에만 있다.
 */
final class TreeHelpers {
	private TreeHelpers() {
	}

	/** Inputs.mouseClicked 를 이 판의 방법으로 넘긴다. */
	static boolean click(GuiEventListener target, double x, double y, int button) {
		return target.mouseClicked(x, y, button);
	}

	/** Inputs.mouseReleased 를 이 판의 방법으로 넘긴다. */
	static boolean release(GuiEventListener target, double x, double y, int button) {
		return target.mouseReleased(x, y, button);
	}

	/** Inputs.mouseDragged 를 이 판의 방법으로 넘긴다. */
	static boolean drag(GuiEventListener target, double x, double y, int button, double dragX, double dragY) {
		return target.mouseDragged(x, y, button, dragX, dragY);
	}

	/** Inputs.mouseScrolled 를 이 판의 방법으로 넘긴다. */
	static boolean scroll(GuiEventListener target, double x, double y, double amount) {
		return target.mouseScrolled(x, y, 0, amount);
	}

	/** Inputs.press 를 이 판의 방법으로 넘긴다. */
	static void pressButton(AbstractButton button) {
		button.onPress();
	}

	/** Inputs.pressKeyWithModifiers 를 이 판의 방법으로 넘긴다. */
	static void pressHeld(ClientGameTestContext context, TestInput input, int key) {
		input.pressKey(key);
	}

	/** 알림(토스트) 관리자. 1.20.1 은 getToasts, 26.x 는 gui.toastManager 다. */
	static net.minecraft.client.gui.components.toasts.ToastManager toasts(Minecraft minecraft) {
		return minecraft.getToastManager();
	}

	/** 그 물약이 든 투척용 물약. */
	static ItemStack splashPotion(Holder<Potion> potion) {
		return PotionContents.createItemStack(Items.SPLASH_POTION, potion);
	}
}
