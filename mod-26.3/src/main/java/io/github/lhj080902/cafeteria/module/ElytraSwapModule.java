package io.github.lhj080902.cafeteria.module;

import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.KeyState;
import io.github.lhj080902.cafeteria.Modules;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

import java.util.Comparator;

/**
 * 겉날개 스왑. 키(기본 없음)를 누르면 가슴 칸의 흉갑과 인벤토리의 겉날개를 바꿔 입는다. 겉날개를 입고 있으면 흉갑으로 되돌린다.
 * 바꿔 입기는 인벤토리 화면에서 칸에 커서를 두고 숫자 키를 누른 것과 같은 SWAP 클릭으로 서버에 보낸다. 커서를 쓰지 않으므로
 * 서버가 어느 클릭을 거절해도 물건은 칸 사이에서만 움직인다 (잃거나 늘지 않는다). 핫바 빠른 변경이 묶음을 보낸 직후의 누름은 잠시 미룬다 (HOTBAR_WAIT_TICKS).
 */
public class ElytraSwapModule extends Module {
	/** 누름 하나를 처리한 결과. ELYTRA·CHESTPLATE 는 그것을 입는 클릭을 보냈고, 나머지는 클릭 없이 같은 이름의 안내를 띄웠다. */
	public enum Result {
		ELYTRA, CHESTPLATE, NO_ELYTRA, NO_CHESTPLATE, BINDING
	}

	/** 플레이어 인벤토리 메뉴의 가슴 칸 (갑옷 칸 5~8 이 머리·가슴·다리·발). */
	private static final int CHEST_SLOT = 6;
	/**
	 * 핫바 빠른 변경이 묶음을 보낸 뒤 누름을 미루는 틱 수 (0.5 초). 그동안 클라이언트의 인벤토리는 서버가 아직 답하지 않은 예상 배치일 수 있다:
	 * 서버가 그 묶음을 되돌리면 예상 배치로 계산한 SWAP 클릭이 다른 물건에 닿아, 귀속 저주가 걸린 흉갑을 입힐 수도 있다.
	 * 왕복이 이보다 느린 서버에서는 막지 못한다.
	 */
	private static final int HOTBAR_WAIT_TICKS = 10;

	private Result lastResult;
	/** 이 모듈이 마지막으로 벗긴 흉갑과 겉날개 (복사본). 되돌릴 때 같은 물건이 있으면 그것을 입어서, 누를 때마다 같은 두 물건 사이를 오간다. */
	private ItemStack lastChestplate = ItemStack.EMPTY;
	private ItemStack lastElytra = ItemStack.EMPTY;

	public ElytraSwapModule() {
		super("elytra_swap", true);
	}

	/** 모드 설정 화면의 키 버튼이 바꾸는 키. */
	@Override
	public KeyMapping keyMapping() {
		return CafeteriaClient.elytraSwapKey;
	}

	@Override
	public boolean needsKey() {
		return true;
	}

	/** 마지막으로 처리한 누름의 결과. 처리한 적이 없으면 null. 동작 조건에 맞지 않아 버린 누름은 바꾸지 않는다. */
	public Result lastResult() {
		return lastResult;
	}

	@Override
	public void tick(Minecraft minecraft) {
		// 꺼져 있는 동안의 누름은 버린다 (다시 켰을 때 한꺼번에 바꿔 입지 않게).
		if (!isEnabled()) {
			KeyState.clearClicks(CafeteriaClient.elytraSwapKey);
			return;
		}

		// 핫바 빠른 변경이 HOTBAR_WAIT_TICKS 안에 묶음을 보냈거나 자리 잡기를 기다리는 중이면 누름을 버리지 않고 남겨 두었다가, 그것이 끝난 첫 틱에 처리한다
		// (그때 바꿔 입을 수 없으면 다른 누름처럼 버린다). 핫바 빠른 변경은 이 모듈보다 먼저 틱을 돌므로 (Modules.FEATURES 차례) 같은 틱에 보낸 묶음도 여기서 보인다.
		if (Modules.HOTBAR_CYCLE.unsettled(HOTBAR_WAIT_TICKS)) {
			return;
		}

		// 한 틱에 두 번 눌렀으면 두 번 바꾼다. 클라이언트가 클릭 결과를 바로 반영하므로 두 번째는 되돌리기가 된다.
		while (KeyState.consumeClick(CafeteriaClient.elytraSwapKey)) {
			if (canSwap(minecraft)) {
				swap(minecraft, minecraft.player);
			}
		}
	}

	/**
	 * 지금 바꿔 입을 수 있는지 (핫바 빠른 변경과 같은 조건, 켜짐은 tick 이 먼저 본다): 화면 없음, 살아 있고 관전 모드가 아닌 플레이어,
	 * 열린 메뉴가 플레이어 인벤토리이고 커서에 든 물건 없음. 입은 가슴 칸 물건이 최대보다 많이 든 묶음이어도 안 된다 (바닐라 SWAP 이 그것을 나눌 수 있다).
	 */
	private static boolean canSwap(Minecraft minecraft) {
		LocalPlayer player = minecraft.player;
		return minecraft.gui.screen() == null && minecraft.gameMode != null && player != null && player.isAlive() && !player.isSpectator()
			&& player.containerMenu == player.inventoryMenu && player.containerMenu.getCarried().isEmpty() && !isOversized(player.getItemBySlot(EquipmentSlot.CHEST));
	}

	/**
	 * 누름 하나를 처리한다. 가슴 칸에 겉날개(GLIDER)를 입고 있으면 흉갑을, 아니면(흉갑을 입었거나 비어 있음) 겉날개를 입는다.
	 * 고른 물건이 핫바 칸 h 에 있으면 가슴 칸을 버튼 h 로 SWAP 한 번. 인벤토리 칸 s 에 있으면 핫바 칸 h 를 거쳐 SWAP(s, h) → SWAP(가슴 칸, h) → SWAP(s, h).
	 * 끝나면 h 는 처음 그대로이고 벗은 물건은 s 에 있다.
	 */
	private void swap(Minecraft minecraft, LocalPlayer player) {
		ItemStack worn = player.getItemBySlot(EquipmentSlot.CHEST);
		boolean toChestplate = worn.has(DataComponents.GLIDER);

		if (isBound(player, worn)) {
			fail(minecraft, Result.BINDING);
			return;
		}

		int slot = choose(player, toChestplate);

		if (slot < 0) {
			fail(minecraft, toChestplate ? Result.NO_CHESTPLATE : Result.NO_ELYTRA);
			return;
		}

		Inventory inventory = player.getInventory();
		ItemStack takenOff = worn.copy();

		if (Inventory.isHotbarSlot(slot)) {
			click(minecraft, player, CHEST_SLOT, slot);
		} else {
			int via = goBetween(player);

			// 거쳐 갈 칸이 없거나, 그 칸의 물건이 최대보다 많이 든 묶음이면 누름을 버린다.
			// 그런 묶음은 바닐라 SWAP 이 나누고, 인벤토리가 차 있으면 밀려난 물건을 땅에 떨어뜨린다.
			if (via < 0 || isOversized(inventory.getItem(via))) {
				return;
			}

			click(minecraft, player, slot, via);
			click(minecraft, player, CHEST_SLOT, via);
			click(minecraft, player, slot, via);
		}

		if (toChestplate) {
			lastElytra = takenOff;
		} else if (!takenOff.isEmpty()) {
			lastChestplate = takenOff;
		}

		lastResult = toChestplate ? Result.CHESTPLATE : Result.ELYTRA;
	}

	/**
	 * 입을 물건이 있는 칸 (Inventory 기준: 핫바 0~8, 인벤토리 9~35). 없으면 -1. 보조손과 갑옷 칸은 보지 않는다.
	 * 이 모듈이 마지막으로 벗긴 같은 종류의 물건과 같은 것이 먼저이고, 그다음 흉갑은 방어 → 방어 강도 → 마법 부여 있음, 겉날개는 남은 내구도가 높은 것.
	 */
	private int choose(LocalPlayer player, boolean chestplate) {
		ItemStack remembered = chestplate ? lastChestplate : lastElytra;
		Comparator<ItemStack> order = Comparator.comparing(stack -> ItemStack.isSameItemSameComponents(stack, remembered));
		order = chestplate
			? order.thenComparingDouble(stack -> modifierSum(stack, Attributes.ARMOR))
				.thenComparingDouble(stack -> modifierSum(stack, Attributes.ARMOR_TOUGHNESS))
				.thenComparing(ItemStack::isEnchanted)
			: order.thenComparingInt(ElytraSwapModule::durabilityLeft);
		Inventory inventory = player.getInventory();
		int best = -1;

		// 칸 번호 순으로 보고 더 나을 때만 바꾸므로, 같으면 핫바(클릭 한 번)가 먼저이고 그다음 칸 번호가 작은 것이다.
		for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
			ItemStack stack = inventory.getItem(slot);

			if (isCandidate(player, stack, chestplate) && (best < 0 || order.compare(stack, inventory.getItem(best)) > 0)) {
				best = slot;
			}
		}

		return best;
	}

	/**
	 * 후보인지: 가슴 칸에 입는 물건이고 (바닐라 갑옷 칸이 받는 조건), 하나만 있고, 입으면 다시 벗지 못하는 귀속 저주가 없다.
	 * 가슴 칸에는 하나만 들어가므로 여럿 겹친 묶음(최대 묶음 수를 바꾼 물건)을 SWAP 하면 바닐라가 하나만 입히고, 입고 있던 물건을 인벤토리에 넣거나 인벤토리가 차 있으면 땅에 떨어뜨린다.
	 * 최대 묶음 수는 1 이상이므로 하나만 있으면 최대보다 많이 든 묶음일 수 없다. 그래도 최대보다 많이 든 묶음 검사를 따로 남겨,
	 * 입은 물건·거쳐 갈 칸과 같은 규칙(최대보다 많이 든 묶음은 건드리지 않는다)을 여기서도 그대로 읽을 수 있게 한다.
	 * 흉갑은 GLIDER 가 없는 것, 겉날개는 GLIDER 가 있고 다음 피해로 부서지지 않는 것 (바닐라가 활공을 허락하는 조건).
	 */
	private static boolean isCandidate(LocalPlayer player, ItemStack stack, boolean chestplate) {
		if (player.getEquipmentSlotForItem(stack) != EquipmentSlot.CHEST || stack.getCount() != 1 || isOversized(stack) || isBound(player, stack)) {
			return false;
		}

		return chestplate ? !stack.has(DataComponents.GLIDER) : stack.has(DataComponents.GLIDER) && !stack.nextDamageWillBreak();
	}

	/** 귀속 저주가 걸려 입은 뒤 벗을 수 없는 물건인지. 크리에이티브는 상관없다 (바닐라 갑옷 칸과 같은 조건). */
	private static boolean isBound(LocalPlayer player, ItemStack stack) {
		return !player.isCreative() && EnchantmentHelper.has(stack, EnchantmentEffectComponents.PREVENT_ARMOR_CHANGE);
	}

	/** 최대 묶음 수보다 많이 든 물건인지 (서버·플러그인이 만들 수 있다). 바닐라 SWAP 은 이런 묶음을 나누고, 인벤토리가 차 있으면 밀려난 물건을 땅에 떨어뜨린다. */
	private static boolean isOversized(ItemStack stack) {
		return stack.getCount() > stack.getMaxStackSize();
	}

	/** 물건이 가슴 칸에서 주는 그 속성의 더하기 값 합 (물건의 속성 구성요소만. 마법 부여는 따로 본다). */
	private static double modifierSum(ItemStack stack, Holder<Attribute> attribute) {
		double[] sum = {0.0};
		stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY).forEach(EquipmentSlot.CHEST, (type, modifier) -> {
			if (type.value() == attribute.value() && modifier.operation() == AttributeModifier.Operation.ADD_VALUE) {
				sum[0] += modifier.amount();
			}
		});
		return sum[0];
	}

	/** 남은 내구도. 내구도가 없는 물건은 가장 많은 것으로 본다. */
	private static int durabilityLeft(ItemStack stack) {
		return stack.isDamageableItem() ? stack.getMaxDamage() - stack.getDamageValue() : Integer.MAX_VALUE;
	}

	/**
	 * 인벤토리 칸의 물건을 가슴 칸으로 옮길 때 거쳐 갈 핫바 칸: 빈 핫바 칸이 있으면 그중 첫째, 없으면 지금 고른 칸.
	 * 고른 칸의 물건이 가슴 칸에 입는 물건(귀속 저주가 걸린 것 포함)이면, 가슴 칸에 입지 않고 최대보다 많이 들지 않은 물건이 든 핫바 칸 중 첫째.
	 * 그런 칸이 없으면 -1. 서버가 첫 클릭만 거절하면 두 번째 클릭이 거쳐 가는 칸의 물건을 가슴 칸에 입히는데, 그 물건이 귀속 저주가 걸린 것이면
	 * 다시 벗지 못하고, 여럿 겹친 묶음이면 입던 물건이 떨어질 수 있다.
	 */
	private static int goBetween(LocalPlayer player) {
		Inventory inventory = player.getInventory();

		for (int column = 0; column < Inventory.getSelectionSize(); column++) {
			if (inventory.getItem(column).isEmpty()) {
				return column;
			}
		}

		if (player.getEquipmentSlotForItem(inventory.getItem(inventory.getSelectedSlot())) != EquipmentSlot.CHEST) {
			return inventory.getSelectedSlot();
		}

		for (int column = 0; column < Inventory.getSelectionSize(); column++) {
			ItemStack stack = inventory.getItem(column);

			if (player.getEquipmentSlotForItem(stack) != EquipmentSlot.CHEST && !isOversized(stack)) {
				return column;
			}
		}

		return -1;
	}

	/** 메뉴 칸 slot 을 핫바 칸 hotbar 와 바꾸는 SWAP 클릭 (인벤토리 화면에서 칸에 커서를 두고 숫자 키를 누른 것과 같다). */
	private static void click(Minecraft minecraft, LocalPlayer player, int slot, int hotbar) {
		minecraft.gameMode.handleContainerInput(player.inventoryMenu.containerId, slot, hotbar, ContainerInput.SWAP, player);
	}

	/** 클릭 없이 끝난 누름: 결과를 남기고 핫바 위에 그 결과의 안내를 띄운다. */
	private void fail(Minecraft minecraft, Result result) {
		lastResult = result;
		String key = switch (result) {
			case NO_ELYTRA -> "cafeteria.message.elytra_swap.no_elytra";
			case NO_CHESTPLATE -> "cafeteria.message.elytra_swap.no_chestplate";
			case BINDING -> "cafeteria.message.elytra_swap.binding";
			case ELYTRA, CHESTPLATE -> throw new IllegalArgumentException("바꿔 입은 결과에는 안내가 없습니다: " + result);
		};
		minecraft.gui.hud.setOverlayMessage(Component.translatable(key), false);
	}
}
