package io.github.lhj080902.cafeteria.test;

import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.gui.ModuleSettingsScreen;
import io.github.lhj080902.cafeteria.module.Module;
import net.minecraft.client.gui.components.AbstractButton;
import io.github.lhj080902.cafeteria.gui.ColorPickerScreen;
import io.github.lhj080902.cafeteria.module.setting.ColorSetting;
import io.github.lhj080902.cafeteria.module.setting.ModeSetting;
import io.github.lhj080902.cafeteria.module.setting.NumberSetting;
import io.github.lhj080902.cafeteria.module.setting.Setting;
import net.fabricmc.fabric.api.client.gametest.v1.TestInput;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.options.controls.KeyBindsList;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.world.item.alchemy.Potion;

import static io.github.lhj080902.cafeteria.test.Checks.*;
import static io.github.lhj080902.cafeteria.test.PairHelpers.*;
import static io.github.lhj080902.cafeteria.test.ScreenTests.*;

/**
 * 게임 테스트의 1.21.4 만의 부분: Inputs 가 부르는 입력 이벤트, 1.20.1 과 이름이 다른 바닐라 호출,
 * 그리고 shared-1x 의 테스트가 부르지만 1.20.1 과 다른 도우미(checkFastPackSettingsScreen, checkFreelookKeyConflict, controlsKeyButton).
 * 공통 코드(shared, shared-1x)는 이것을 import static 으로 이름만 불러 쓴다. 같은 이름은 판마다 한 클래스에만 있다.
 */
final class TreeHelpers {
	private TreeHelpers() {
	}

	/**
	 * 바닐라 조작 설정의 프리룩 줄과 프리룩 설정 화면의 키 버튼이 키 겹침을 보이는지가 conflict 와 같은지 본다.
	 * 겹침이면 조작 설정은 빨간 [ 키 ] 와 핫바 빠른 변경을 적은 툴팁, 키 버튼은 [ 키 ] 와 핫바 빠른 변경을 적은 툴팁이다. 아니면 둘 다 그냥 키 이름이고 툴팁이 없다.
	 * 키 버튼 화면은 module-settings-freelook-key-<name> 으로 찍어 둔다.
	 */
	static void checkFreelookKeyConflict(ClientGameTestContext context, String label, boolean conflict, String when, String name) {
		String cycleName = context.computeOnClient(minecraft -> Component.translatable(CafeteriaClient.hotbarCycleKey.getName()).getString().replaceAll("\\s", ""));
		context.setScreen(() -> new KeyBindsScreen(null, Minecraft.getInstance().options));
		ControlsKeyShown controls = context.computeOnClient(minecraft -> {
			AbstractWidget button = controlsKeyButton(minecraft, CafeteriaClient.freelookKey);

			if (button == null) {
				return null;
			}

			Component message = button.getMessage();
			boolean red = message.getString().startsWith("[ ") && TextColor.fromLegacyFormat(ChatFormatting.RED).equals(message.getStyle().getColor());
			return new ControlsKeyShown(message.getString(), red, button.getTooltip() == null ? "" : tooltipText(minecraft, button));
		});
		check(controls != null, "조작 설정 화면에서 프리룩 키 줄을 찾지 못했습니다");
		check(controls.red() == conflict && controls.tooltip().isEmpty() != conflict && controls.tooltip().contains(cycleName) == conflict,
			when + " 조작 설정의 프리룩 키가 " + (conflict ? "겹침(빨간 [ ], 핫바 빠른 변경을 적은 툴팁)으로 표시돼야" : "겹침으로 표시되지 않아야") + " 합니다: 글자 "
				+ controls.text() + ", 빨강 " + controls.red() + ", 툴팁 " + controls.tooltip());

		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.FREELOOK));
		String shown = keyButtonText(context, label);
		String tooltip = context.computeOnClient(minecraft -> {
			AbstractWidget button = keyButton(minecraft, label);
			return button == null || button.getTooltip() == null ? "" : tooltipText(minecraft, button);
		});
		check(shown != null && shown.startsWith(label + "[ ") == conflict && tooltip.isEmpty() != conflict && tooltip.contains(cycleName) == conflict,
			when + " 프리룩 설정 화면의 키 버튼이 " + (conflict ? "겹침([ ], 핫바 빠른 변경을 적은 툴팁)으로 표시돼야" : "겹침으로 표시되지 않아야") + " 합니다: " + shown + ", 툴팁 " + tooltip);
		context.takeScreenshot("module-settings-freelook-key-" + name);
		context.setScreen(() -> null);
	}

	/** 열린 조작 설정 화면(KeyBindsScreen)에서 key 의 줄에 있는 키 버튼(줄의 첫 위젯). 줄의 키 설정 필드는 배포 환경에서 이름이 바뀌므로 형식으로 찾는다. */
	static AbstractWidget controlsKeyButton(Minecraft minecraft, KeyMapping key) {
		for (var child : minecraft.screen.children()) {
			if (child instanceof KeyBindsList list) {
				for (KeyBindsList.Entry entry : list.children()) {
					if (entry instanceof KeyBindsList.KeyEntry keyEntry && fieldOfType(keyEntry, KeyMapping.class) == key) {
						return (AbstractWidget) keyEntry.children().get(0);
					}
				}
			}
		}

		return null;
	}

	/** 설정 화면: 스위치마다 설명 툴팁이 달리고, 그 아래에 동작 버튼과 상태 줄이 나온다. */
	static void checkFastPackSettingsScreen(ClientGameTestContext context, AtomicInteger reloads) {
		context.setScreen(() -> new ModuleSettingsScreen(null, Modules.FASTPACK));
		context.waitTicks(3);
		context.takeScreenshot("settings-fastpack");

		for (Setting<?> setting : Modules.FASTPACK.settings()) {
			boolean described = context.computeOnClient(minecraft -> {
				AbstractWidget widget = ((ModuleSettingsScreen) minecraft.screen).settingWidget(setting.id());
				return widget != null && widget.getTooltip() != null;
			});
			check(described, "설정 화면에서 " + setting.id() + " 의 위젯이나 설명 툴팁을 찾을 수 없습니다");
			// 스위치가 늘어도 화면 밖으로 밀려나지 않는다 (이 화면은 굴릴 수 없다).
			int[] box = context.computeOnClient(minecraft -> {
				AbstractWidget widget = ((ModuleSettingsScreen) minecraft.screen).settingWidget(setting.id());
				return new int[] {widget.getX(), widget.getY(), widget.getRight(), widget.getBottom(), minecraft.screen.width, minecraft.screen.height};
			});
			check(box[0] >= 0 && box[1] >= 0 && box[2] <= box[4] && box[3] <= box[5], "설정 화면에서 " + setting.id() + " 의 위젯이 화면 밖에 있습니다: " + Arrays.toString(box));
		}

		check(context.computeOnClient(minecraft -> ((ModuleSettingsScreen) minecraft.screen).settingWidget("fastpack_no_such_setting") == null), "없는 설정의 위젯이 나옵니다");

		// 스위치의 값을 바꾼 뒤에도 설명 툴팁이 남는다: 눌러서 켜고, 휠을 굴려서 다시 끈다.
		// 바닐라의 이 버튼은 값이 바뀔 때마다 툴팁을 다시 정하므로, 화면을 연 직후에만 보면 사라지는 것을 놓친다.
		String switchId = Modules.FASTPACK.reapplyOnDone.id();
		boolean keptAfterClick = context.computeOnClient(minecraft -> {
			AbstractWidget widget = ((ModuleSettingsScreen) minecraft.screen).settingWidget(switchId);
			double x = widget.getX() + widget.getWidth() / 2.0;
			double y = widget.getY() + widget.getHeight() / 2.0;
			minecraft.screen.mouseClicked(x, y, 0);
			minecraft.screen.mouseReleased(x, y, 0);
			return widget.getTooltip() != null;
		});
		check(Modules.FASTPACK.reapplyOnDone.get(), "설정 화면에서 스위치를 눌렀는데 값이 바뀌지 않았습니다");
		check(keptAfterClick, "스위치를 누른 뒤 설명 툴팁이 사라졌습니다");
		boolean keptAfterScroll = context.computeOnClient(minecraft -> {
			AbstractWidget widget = ((ModuleSettingsScreen) minecraft.screen).settingWidget(switchId);
			minecraft.screen.mouseScrolled(widget.getX() + widget.getWidth() / 2.0, widget.getY() + widget.getHeight() / 2.0, 0, -1);
			return widget.getTooltip() != null;
		});
		check(!Modules.FASTPACK.reapplyOnDone.get(), "설정 화면에서 스위치에 휠을 굴렸는데 값이 돌아오지 않았습니다");
		check(keptAfterScroll, "스위치에 휠을 굴린 뒤 설명 툴팁이 사라졌습니다");

		// 남겨 둔 팩이 없으므로 상태 줄은 "없음"이고, 정리 버튼을 눌러도 아무 일도 일어나지 않는다.
		String status = context.computeOnClient(minecraft -> Modules.FASTPACK.status().getString());
		String none = context.computeOnClient(minecraft -> Component.translatable("cafeteria.fastpack.kept_none").getString());
		check(status.equals(none), "남겨 둔 팩이 없는데 상태 줄이 \"없음\"이 아닙니다: " + status);
		int before = reloads.get();
		context.clickScreenButton("cafeteria.action.fastpack_cleanup");
		context.waitTicks(20);
		check(reloads.get() == before && context.computeOnClient(minecraft -> minecraft.getOverlay() == null && minecraft.screen instanceof ModuleSettingsScreen),
			"남겨 둔 팩이 없는데 정리 버튼이 리소스를 다시 읽거나 화면을 바꿨습니다");

		// 선택지 버튼·슬라이더·색 버튼의 설명 툴팁도 값을 바꾼 뒤에 남는다.
		// 설명 번역이 있는 그런 설정은 아직 없어서, 설명이 있는 설정의 id 를 빌린 임시 모듈(어디에도 등록되지 않는다)의 설정 화면으로 본다.
		List<Setting<?>> described = Modules.FASTPACK.settings();
		Module borrowed = new Module("gametest_tooltips", false) {
			{
				add(new ModeSetting(described.get(0).id(), "left", "left", "right"));
				add(new NumberSetting(described.get(1).id(), 0.0, 0.0, 10.0, 1.0, ""));
				add(new ColorSetting(described.get(2).id(), ColorSetting.PALETTE[0]));
			}
		};
		context.setScreen(() -> new ModuleSettingsScreen(null, borrowed));

		for (Setting<?> setting : borrowed.settings()) {
			String kind = setting.getClass().getSimpleName();
			String oldValue = setting.toJson().toString();
			boolean[] tooltips = context.computeOnClient(minecraft -> {
				AbstractWidget widget = ((ModuleSettingsScreen) minecraft.screen).settingWidget(setting.id());
				boolean atOpen = widget.getTooltip() != null;
				double x = widget.getX() + widget.getWidth() / 2.0;
				double y = widget.getY() + widget.getHeight() / 2.0;
				minecraft.screen.mouseClicked(x, y, 0);
				minecraft.screen.mouseReleased(x, y, 0);
				return new boolean[] {atOpen, widget.getTooltip() != null};
			});
			check(tooltips[0], kind + " 의 위젯에 설명 툴팁이 달리지 않았습니다");

			// 색 버튼은 값을 바로 바꾸지 않고 사용자 지정 색상 화면을 연다. 취소하고 설정 화면으로 돌아온다.
			if (setting instanceof ColorSetting) {
				context.waitForScreen(ColorPickerScreen.class);
				context.clickScreenButton("gui.cancel");
				context.waitForScreen(ModuleSettingsScreen.class);
				continue;
			}

			check(!setting.toJson().toString().equals(oldValue), kind + " 의 위젯을 눌렀는데 값이 바뀌지 않았습니다: " + oldValue);
			check(tooltips[1], kind + " 의 위젯을 누른 뒤 설명 툴팁이 사라졌습니다");
		}

		CafeteriaClient.LOGGER.info("CAFETERIA GAMETEST: 설정 화면 — 값을 바꾼 뒤에도 설명 툴팁이 남아 있습니다 (스위치 클릭·휠, 선택지 버튼, 슬라이더, 색 버튼)");
		context.setScreen(() -> null);
		context.waitFor(minecraft -> minecraft.screen == null);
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
