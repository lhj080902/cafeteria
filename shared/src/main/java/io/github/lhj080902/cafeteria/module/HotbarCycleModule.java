package io.github.lhj080902.cafeteria.module;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.lhj080902.cafeteria.CafeteriaClient;
import io.github.lhj080902.cafeteria.KeyState;
import io.github.lhj080902.cafeteria.compat.Canvas;
import io.github.lhj080902.cafeteria.compat.Game;
import io.github.lhj080902.cafeteria.compat.Keys;
import io.github.lhj080902.cafeteria.compat.Stacks;
import io.github.lhj080902.cafeteria.util.MathUtil;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.Arrays;
import java.util.List;

/**
 * 핫바 빠른 변경. 키(기본 왼쪽 Alt)를 누른 채 휠을 돌리거나 숫자 키를 누르면 인벤토리는 그대로 두고 핫바가 다른 줄로 옮겨 간다.
 * 줄 번호는 위에서부터 0·1·2 (인벤토리 칸 9–17, 18–26, 27–35)이고 3 이 핫바 자리(36–44)다. 핫바가 줄 r 로 가면 핫바와 줄 r 의 물건만
 * 서로 바뀌고 다른 줄은 그대로다. 3 으로 돌아오면 처음 배치가 된다. 물건을 따라다니지 않고 자리로만 센다 (접속·리스폰·월드가 바뀌면 그때 놓인 상태가 3).
 * 휠은 위·아래로 한 줄씩이고, 숫자 키는 번호가 곧 자리다: 1 은 핫바 자리(줄 3), 2 는 바로 위(줄 2), 3 은 줄 1, 4 는 맨 윗줄(줄 0).
 * 번호는 지금 줄에서부터 세지 않으므로, 이미 그 줄이면 휠을 몇 번 돌려 왔든 그대로다.
 * 휠(MouseHandlerMixin)과 숫자 키(KeyboardHandlerMixin)는 가고 싶은 줄만 정하고, 실제 자리 바꾸기는 틱 끝(tick)에서 한 틱에 한 번, 지금 줄에서 가고 싶은 줄로 곧장 한다.
 * 그래서 휠을 빨리 여러 칸 돌려도 클릭이 쌓이지 않는다. 자리 바꾸기는 인벤토리 화면에서 칸에 커서를 두고 숫자 키를 누른 것과 같은 SWAP 클릭으로 서버에 보낸다.
 * 핫바의 열마다 지금 와 있는 줄을 따로 센다 (columnRows, 보통 모두 같다). 줄을 바꿀 때는 열마다 그 열의 줄에서 가고 싶은 줄로 간다.
 * 보낸 뒤 CHECK_TICKS 동안 서버가 클릭을 그대로 받아들였는지 본다 (checkPending). 서버가 묶음을 모두나 뒷부분을 되돌렸으면 (클릭 도중 GUI 가 열림,
 * 플러그인·안티치트가 클릭을 취소하거나 막음) 열마다의 줄을 실제에 맞춘다. 되돌리려고 클릭을 더 보내지는 않는다.
 * 되돌린 것 같은 배치는 SETTLE_TICKS 틱 동안, 그리고 SETTLE_MILLIS 가 지나도록 그대로여야 맞추고, 그동안에는 묶음을 보내지 않는다
 * (휠과 숫자 키는 가고 싶은 줄을 계속 정하고, 화면이 열리는 등 바꿀 수 없게 되면 되돌린다).
 */
public class HotbarCycleModule extends Module {
	/** 핫바 자리의 줄 번호. */
	public static final int HOTBAR_ROW = 3;
	private static final int ROWS = 4;
	/** 줄을 바꿀 때 핫바 칸의 물건이 미끄러지는 시간. */
	public static final long SLIDE_MILLIS = 150;
	/** 줄을 바꾼 뒤 줄 표시가 보이는 시간. 마지막 FADE_MILLIS 동안 흐려진다. */
	public static final long INDICATOR_MILLIS = 1000;
	private static final long FADE_MILLIS = 200;
	/** 묶음을 보낸 뒤 서버가 그대로 받아들였는지 지켜보는 틱 수 (마지막 묶음부터). */
	private static final int CHECK_TICKS = 40;
	/** 한 번에 확인하는 클릭 수의 한도 (꽉 찬 묶음 여덟 개). 휠을 쉬지 않고 돌려도 확인하는 일이 한없이 늘지 않게 한다. */
	private static final int MAX_PENDING = 144;
	/** 서버가 묶음의 앞부분만 받은 것 같은 배치를 고치기 전에, 묶음이 건드린 칸과 메뉴의 stateId 가 그대로여야 하는 틱 수 (checkPending). */
	private static final int SETTLE_TICKS = 3;
	/**
	 * SETTLE_TICKS 와 함께, 앞부분만 받은 것 같은 배치를 처음 본 뒤로(무엇이 바뀌었으면 다시 본 뒤로) 지나야 하는 시간 (Util.getMillis).
	 * 끊겼던 게임은 한 프레임에 패킷을 한 번 처리하고 틱을 여러 번(많아야 10번) 몰아서 돌므로, 틱 수만 세면 그 사이에 오는 패킷을 보지 않고 고칠 수 있다.
	 */
	private static final long SETTLE_MILLIS = 150;

	private int row = HOTBAR_ROW;
	private int targetRow = HOTBAR_ROW;
	/** 아직 한 칸이 되지 않은 휠 값 (터치패드). */
	private double scroll;
	/** 지난번 자리 바꾸기 뒤로 휠을 돌린 칸 수의 합 (위 +). 다음 자리 바꾸기의 방향이 된다. */
	private int steps;
	/** 숫자 키로 고르고 아직 처리하지 않은 줄인지. 번호가 정한 자리이므로 지금 줄과 같아도, 서버가 줄 바꾸기를 되돌렸어도 그 줄로 간다. */
	private boolean chosen;
	/** 줄을 고른 숫자 키. 뗄 때까지 되풀이해서 들어오는 입력을 바닐라에 넘기지 않는다 (onKey). 없으면 null. */
	private InputConstants.Key takenKey;
	/** 휠이나 숫자 키를 가져간 횟수 (takes). */
	private int takes;
	/** 지난 틱의 플레이어와 월드. 새로 만들어졌으면(접속·리스폰·차원 이동) 줄을 3 으로 되돌린다. */
	private LocalPlayer lastPlayer;
	private ClientLevel lastLevel;
	private final ItemStack[] previous = new ItemStack[Inventory.getSelectionSize()];
	private long switchedAtMillis = Long.MIN_VALUE;
	private int switchDirection;
	/** 줄 표시를 마지막으로 띄운 시각 (Util.getMillis). 줄을 바꿀 때, 숫자 키로 이미 와 있는 줄을 골랐을 때, 서버가 줄 바꾸기를 되돌린 것을 알아챘을 때 띄운다. */
	private long indicatorAtMillis = Long.MIN_VALUE;
	/** 핫바의 열마다 지금 와 있는 줄 (0~2, 3 제자리). 보통 모두 row 와 같고, 서버가 묶음의 앞부분만 받아들이면 열마다 다를 수 있다. */
	private final int[] columnRows = new int[Inventory.getSelectionSize()];
	/** 확인 중인 첫 묶음을 보내기 직전의 인벤토리 36칸(핫바 0~8, 인벤토리 9~35)과 그때 열마다의 줄. */
	private final ItemStack[] base = new ItemStack[Inventory.INVENTORY_SIZE];
	private final int[] baseColumnRows = new int[Inventory.getSelectionSize()];
	/** 서버가 받아들였는지 확인 중인 클릭 (보낸 차례대로): 같은 열의 핫바 칸과 바꾼 인벤토리 칸 (9~35, 열은 칸 % 9). */
	private final IntArrayList pending = new IntArrayList();
	/** 확인을 끝낼 때까지 남은 틱. */
	private int checkTicks;
	/** 자리 잡기를 기다리는 앞부분 맞음: 서버가 확인 중인 클릭 가운데 앞의 몇 번만 받은 것 같은지 (checkPending). 없으면 -1. */
	private int tentative = -1;
	/** tentative 를 보기 시작했을 때(무엇이 바뀌었으면 다시 볼 때) 묶음이 건드린 칸의 물건(복사본)과 메뉴의 stateId, 그 시각, 그 뒤로 그대로였던 틱 수. */
	private final ItemStack[] seen = new ItemStack[Inventory.INVENTORY_SIZE];
	private int seenStateId;
	private long seenAtMillis;
	private int settledTicks;

	public HotbarCycleModule() {
		super("hotbar_cycle", false);
		Arrays.fill(previous, ItemStack.EMPTY);
		Arrays.fill(columnRows, HOTBAR_ROW);
	}

	/** 모드 설정 화면의 키 버튼이 바꾸는 키. */
	@Override
	public KeyMapping keyMapping() {
		return CafeteriaClient.hotbarCycleKey;
	}

	@Override
	public boolean needsKey() {
		return true;
	}

	/** 핫바가 지금 실제로 가 있는 줄 (0~2 인벤토리 위에서부터, 3 제자리). */
	public int row() {
		return row;
	}

	/** 휠이나 숫자 키로 고른 줄. 다음 틱 끝에 (앞부분만 받은 것 같은 배치가 자리 잡기를 기다리는 중이면 그 뒤에) 그 줄로 바꾸고, 그때 바꿀 수 없으면 지금 줄로 돌아간다. */
	public int targetRow() {
		return targetRow;
	}

	/**
	 * 휠이나 숫자 키를 가져간 횟수. onScroll 이 휠을, onKey 가 새로 누른 숫자 키를 가져갈 때마다 1씩 는다.
	 * 프리룩(FreelookModule)이 같은 키를 누르고 있는 동안 가져갔는지 보려고, 누를 때와 뗄 때의 값을 비교한다.
	 */
	public int takes() {
		return takes;
	}

	/** 마지막으로 줄을 바꾸기 직전 핫바 column 번 칸의 물건 (복사본이지만 고치지 말 것). 바꾼 적이 없으면 빈 물건. */
	public ItemStack previousStack(int column) {
		return previous[column];
	}

	/** 마지막으로 줄을 바꾼 시각 (Util.getMillis). 바꾼 적이 없거나 그 뒤 접속·리스폰·월드가 바뀌었으면 Long.MIN_VALUE. */
	public long switchedAtMillis() {
		return switchedAtMillis;
	}

	/** 줄 표시를 마지막으로 띄운 시각 (Util.getMillis). 띄운 적이 없거나 그 뒤 접속·리스폰·월드가 바뀌었으면 Long.MIN_VALUE. */
	public long indicatorAtMillis() {
		return indicatorAtMillis;
	}

	/** 보낸 클릭을 서버가 받아들였는지 아직 확인하고 있는지 (마지막 묶음부터 CHECK_TICKS 동안, checkPending). */
	public boolean checking() {
		return !pending.isEmpty();
	}

	/**
	 * 마지막 묶음을 보낸 지 ticks 틱이 지나지 않았거나 (확인하는 동안만 센다), 앞부분만 받은 것 같은 배치가 자리 잡기를 기다리는 중인지.
	 * 그동안 클라이언트의 인벤토리는 서버가 아직 답하지 않은 예상 배치일 수 있다. 겉날개 스왑이 이 동안의 누름을 미룬다.
	 */
	public boolean unsettled(int ticks) {
		return tentative >= 0 || !pending.isEmpty() && CHECK_TICKS - checkTicks < ticks;
	}

	/** 마지막으로 줄을 바꾼 방향: -1 위, +1 아래. 휠은 돌린 방향이라서 0 → 3 처럼 끝에서 넘어가도 위로 돌렸으면 -1 이고, 숫자 키는 고른 줄이 있는 쪽이다. 바꾼 적이 없으면 0. */
	public int switchDirection() {
		return switchDirection;
	}

	/** 미끄러지는 애니메이션이 어디까지 왔는지 (nowMillis 는 Util.getMillis): 0 은 방금 바뀜, 1 은 끝. 바꾼 적이 없으면 1. */
	public float slideProgress(long nowMillis) {
		if (switchedAtMillis == Long.MIN_VALUE) {
			return 1.0F;
		}

		return MathUtil.clamp((nowMillis - switchedAtMillis) / (float) SLIDE_MILLIS, 0.0F, 1.0F);
	}

	/**
	 * 줄 표시 (HUD 층 cafeteria:hotbar_cycle, 핫바 바로 다음 층). 띄운 뒤(indicatorAtMillis) INDICATOR_MILLIS 동안 핫바 바깥 주 손 쪽(보조손 칸의 반대쪽)에
	 * 3×3 칸 넷을 1px 간격으로 세로로 그린다. 위에서부터 줄 0~3 이고, 지금 줄 칸은 불투명 흰색, 나머지는 반투명 회색이다. 마지막 FADE_MILLIS 동안 흐려진다.
	 * 오른쪽은 핫바 가장자리에서 2px 띄운다. 왼쪽은 공격 표시기(핫바 방식)가 핫바에서 4px 밖에 떨어져 있지 않아서, 겹치지 않게 1px 만 띄운다.
	 * F1 이면 핫바 층의 조건을 물려받아 불리지 않는다.
	 */
	public void renderIndicator(Canvas canvas) {
		LocalPlayer player = Minecraft.getInstance().player;

		if (!isEnabled() || indicatorAtMillis == Long.MIN_VALUE || player == null || player.isSpectator()) {
			return;
		}

		long remaining = INDICATOR_MILLIS - (Game.millis() - indicatorAtMillis);

		if (remaining <= 0) {
			return;
		}

		float alpha = Math.min(1.0F, remaining / (float) FADE_MILLIS);
		int center = canvas.width() / 2;
		int x = player.getMainArm() == HumanoidArm.RIGHT ? center + 91 + 2 : center - 91 - 1 - 3;
		int top = canvas.height() - 19;

		for (int cell = 0; cell < ROWS; cell++) {
			int color = cell == row ? Math.round(255 * alpha) << 24 | 0x00FFFFFF : Math.round(128 * alpha) << 24 | 0x00808080;
			canvas.fill(x, top + 4 * cell, x + 3, top + 4 * cell + 3, color);
		}
	}

	/**
	 * 휠 입력 (MouseHandlerMixin, 클라이언트 스레드). 키를 누르고 있고 줄을 바꿀 수 있을 때(canSwitch)만 휠을 가져가서 가고 싶은 줄을 옮기고 true 를 돌려준다.
	 * 그때 바닐라의 핫바 선택 칸은 움직이지 않는다. 가져가지 않으면 false 이고 휠은 바닐라대로 간다.
	 * 키는 여기서만 본다. 클릭은 틱 끝에 하므로 그 사이에 키를 뗐어도 (빠르게 누르고 휠을 튕기고 떼기) 가져간 휠대로 줄을 바꾼다.
	 */
	public boolean onScroll(double vertical) {
		Minecraft minecraft = Minecraft.getInstance();

		if (!KeyState.isHeld(CafeteriaClient.hotbarCycleKey) || !canSwitch(minecraft)) {
			return false;
		}

		// 바닐라(MouseHandler#onScroll, ScrollWheelHandler)와 같이 센다: "끊어서 굴리기"면 방향만 보고, 휠 감도를 곱한다.
		// 터치패드의 잘게 나뉜 값은 모았다가 한 칸(1)이 될 때마다 세고, 방향이 바뀌면 모은 값을 버린다.
		double amount = (minecraft.options.discreteMouseScroll().get() ? Math.signum(vertical) : vertical) * minecraft.options.mouseWheelSensitivity().get();

		if (scroll != 0.0 && Math.signum(amount) != Math.signum(scroll)) {
			scroll = 0.0;
		}

		scroll += amount;
		int notches = (int) scroll;
		scroll -= notches;
		// 휠 위(+) = 위 줄 (3→2→1→0→3), 아래(-) = 아래 줄 (0→1→2→3→0).
		targetRow = Math.floorMod(targetRow - notches, ROWS);
		steps += notches;
		takes++;
		return true;
	}

	/**
	 * 키보드 입력 (KeyboardHandlerMixin, 클라이언트 스레드). 핫바 빠른 변경의 키를 누르고 있고 줄을 바꿀 수 있을 때(canSwitch) 바닐라의 핫바 칸 키 1~4 를 누르면
	 * 그 번호의 줄을 고르고 true 를 돌려준다. 그때 그 입력은 바닐라에 가지 않아서 핫바 선택 칸이 움직이지 않는다. 그 키를 누르고 있어서 되풀이된 입력도
	 * 뗄 때까지 가져간다: 바닐라는 되풀이된 입력에도 칸을 고르므로, 넘기면 핫바 빠른 변경의 키를 먼저 뗀 순간 칸까지 바뀐다.
	 * 다섯째 칸 키부터와 핫바 빠른 변경의 키 자체로 정한 숫자는 가져가지 않는다.
	 */
	public boolean onKey(InputConstants.Key key, int action) {
		if (action == Keys.REPEAT) {
			return key.equals(takenKey);
		}

		// 떼었거나, 떼는 것을 놓쳤다가 새로 눌렀다.
		if (key.equals(takenKey)) {
			takenKey = null;
		}

		Minecraft minecraft = Minecraft.getInstance();

		if (action != Keys.PRESS || !KeyState.isHeld(CafeteriaClient.hotbarCycleKey) || Keys.matches(CafeteriaClient.hotbarCycleKey, key) || !canSwitch(minecraft)) {
			return false;
		}

		for (int slot = 0; slot < ROWS; slot++) {
			if (Keys.matches(minecraft.options.keyHotbarSlots[slot], key)) {
				targetRow = HOTBAR_ROW - slot;
				chosen = true;
				// 그때까지 돌린 휠은 이 번호에 지워진다. 이 뒤에 돌린 휠은 이 번호에서부터 센다.
				scroll = 0.0;
				steps = 0;
				takes++;
				takenKey = key;
				return true;
			}
		}

		return false;
	}

	@Override
	public void tick(Minecraft minecraft) {
		LocalPlayer player = minecraft.player;

		// 접속·리스폰·차원 이동이면 플레이어나 월드가 새로 만들어진다. 그때와 죽었을 때는 지금 놓인 상태를 그대로 3번 줄로 본다.
		if (player == null || player != lastPlayer || minecraft.level != lastLevel || !player.isAlive()) {
			lastPlayer = player;
			lastLevel = minecraft.level;
			row = HOTBAR_ROW;
			targetRow = HOTBAR_ROW;
			Arrays.fill(columnRows, HOTBAR_ROW);
			steps = 0;
			chosen = false;
			switchedAtMillis = Long.MIN_VALUE;
			indicatorAtMillis = Long.MIN_VALUE;
			pending.clear();
			tentative = -1;
		}

		// 키를 떼거나 모듈을 끄면 모으던 휠 값을 버린다.
		if (!isEnabled() || !KeyState.isHeld(CafeteriaClient.hotbarCycleKey)) {
			scroll = 0.0;
		}

		// 보낸 클릭을 서버가 받아들였는지 본다. 이번 틱에 보낼 묶음은 그 결과를 따른다.
		if (player != null && !pending.isEmpty()) {
			checkPending(player.getInventory(), player.inventoryMenu.getStateId());
		}

		if (targetRow == row && !chosen) {
			steps = 0;
			return;
		}

		// 휠을 돌리거나 숫자 키를 누른 뒤 이 틱 안에 (자리 잡기를 기다리는 동안이면 그 사이에) 화면이 열렸거나(인벤토리 등) 해서 지금은 바꿀 수 없으면,
		// 클릭하지 않고 가고 싶은 줄을 되돌린다. 키를 뗀 것은 되돌릴 이유가 아니다 (키는 휠이나 숫자 키를 가져갈 때 이미 봤다).
		if (!canSwitch(minecraft)) {
			targetRow = row;
			steps = 0;
			chosen = false;
			return;
		}

		// 앞부분만 받은 것 같은 배치가 자리 잡기를 기다리는 동안에는 묶음을 보내지 않는다. 휠이나 숫자 키로 정한 가고 싶은 줄은 남겨 두었다가
		// 자리 잡기가 끝나면 (고치거나 버리거나) 그 줄로 간다.
		if (tentative >= 0) {
			return;
		}

		// 숫자 키로 고른 줄에 모든 열이 이미 와 있다: 보낼 것이 없고, 지금 어느 줄인지 줄 표시만 띄운다.
		if (targetRow == row && allSame(columnRows)) {
			steps = 0;
			chosen = false;
			indicatorAtMillis = Game.millis();
			return;
		}

		Inventory inventory = player.getInventory();

		// 확인 중인 묶음이 없으면 이 묶음이 첫 묶음이다. 보내기 직전의 배치를 남겨 둔다.
		if (pending.isEmpty()) {
			for (int slot = 0; slot < base.length; slot++) {
				base[slot] = inventory.getItem(slot).copy();
			}

			System.arraycopy(columnRows, 0, baseColumnRows, 0, columnRows.length);
		}

		for (int column = 0; column < previous.length; column++) {
			previous[column] = inventory.getItem(column).copy();

			// 복사본은 틱을 받지 않으므로, 줍는 애니메이션(팝) 도중이던 물건이 그 모양 그대로 미끄러져 나가지 않게 팝을 지운다.
			// 빈 물건의 복사본은 공용 EMPTY 라서 건드리지 않는다.
			if (!previous[column].isEmpty()) {
				previous[column].setPopTime(0);
			}
		}

		// 열마다: 다른 줄이 와 있으면 그 줄과 바꿔 제자리로 되돌린 다음, 가고 싶은 줄을 핫바와 바꾼다 (열마다 0~2번, 한 번에 많아야 18번).
		// 모든 열이 같은 줄이면 지금 줄의 아홉 칸, 가고 싶은 줄의 아홉 칸 차례다.
		for (int column = 0; column < columnRows.length; column++) {
			if (columnRows[column] != HOTBAR_ROW && columnRows[column] != targetRow) {
				swap(columnRows[column], column);
			}
		}

		if (targetRow != HOTBAR_ROW) {
			for (int column = 0; column < columnRows.length; column++) {
				if (columnRows[column] != targetRow) {
					swap(targetRow, column);
				}
			}
		}

		Arrays.fill(columnRows, targetRow);
		trimPending();
		checkTicks = CHECK_TICKS;
		switchDirection = (chosen ? row - targetRow : steps) > 0 ? -1 : 1;
		switchedAtMillis = Game.millis();
		indicatorAtMillis = switchedAtMillis;
		row = targetRow;
		steps = 0;
		chosen = false;
	}

	/**
	 * 지금 줄을 바꿀 수 있는지: 켜짐, 화면 없음, 살아 있고 관전 모드가 아닌 플레이어, 열린 메뉴가 플레이어 인벤토리이고 커서에 든 물건 없음,
	 * 인벤토리 36칸에 최대 개수보다 많이 쌓인 물건 없음 (hasOversizedStack).
	 * 아니면 휠과 숫자 키는 바닐라대로 가고, 이미 고른 줄로도 바꾸지 않는다. 키는 보지 않는다 (가져갈 때 onScroll 과 onKey 가 본다).
	 */
	private boolean canSwitch(Minecraft minecraft) {
		LocalPlayer player = minecraft.player;
		return isEnabled() && Game.screen() == null && minecraft.gameMode != null && player != null && player.isAlive() && !player.isSpectator()
			&& player.containerMenu == player.inventoryMenu && player.containerMenu.getCarried().isEmpty() && !hasOversizedStack(Game.mainSlots());
	}

	/**
	 * 인벤토리 36칸(핫바 0~8, 인벤토리 9~35) 가운데 최대 개수보다 많이 쌓인 물건(서버는 칼 5개처럼 보낼 수 있다)이 있는지.
	 * 바닐라 SWAP 은 그런 물건을 최대 개수만큼만 옮기고 나머지를 남기며, 밀려난 물건이 들어갈 칸이 없으면 바닥에 떨어뜨린다.
	 * 그러면 줄 바꾸기가 물건을 서로 바꾸기만 하지 않게 되므로, 그런 물건이 어디에든 있으면 줄을 바꾸지 않는다.
	 */
	private static boolean hasOversizedStack(List<ItemStack> slots) {
		for (ItemStack stack : slots) {
			if (!stack.isEmpty() && stack.getCount() > stack.getMaxStackSize()) {
				return true;
			}
		}

		return false;
	}

	/** 줄 row 의 column 번 칸을 같은 열의 핫바 칸과 바꾼다. 보낸 클릭은 확인할 클릭(pending)에 더한다. */
	private void swap(int row, int column) {
		int slot = 9 + 9 * row + column;
		Game.swapSlots(slot, column);
		pending.add(slot);
	}

	/**
	 * 확인 중인 클릭(pending)이 서버에서 그대로 받아들여졌는지 본다 (마지막 묶음부터 CHECK_TICKS 동안 매 틱). 묶음이 건드린 칸(핫바와 그 인벤토리 칸)이
	 * 첫 묶음 직전의 배치(base)에 클릭을 모두 한 배치와 다르면, 서버가 앞의 k 번만 받아들이고 나머지를 되돌린 것인지 찾는다: base 에 앞의 k 번만 한
	 * 배치가 지금과 같은 k 가운데 가장 큰 것 (k 는 클릭 수보다 작다, 0 이면 모두 되돌림, 차례는 보낸 차례이고 이어 보낸 묶음에 걸친다).
	 * 빈 칸끼리나 같은 물건끼리 바꾼 클릭은 보이지 않아서 맞는 k 가 여럿일 수 있다. 그때는 모든 열이 같은 줄이 되는 k 가 있으면 그 가운데 가장 큰 것을 고른다
	 * (첫 열의 두 칸이 비어 있으면 모두 되돌림과 앞의 1번만 받음이 구별되지 않는데, 둘은 실제로 같은 배치이고 앞의 것이라야 줄이 맞는다).
	 * 찾은 k 는 바로 고치지 않고 자리 잡기를 기다린다 (tentative). 서버의 stateId 가 앞서 있으면 (같은 틱의 공격으로 무기가 닳음 등) 바닐라 서버는 묶음을
	 * 다 받으면서도 클릭마다 메뉴 전체를 다시 보내서, 클라이언트는 앞의 1..n 번만 한 배치를 잇달아 보기 때문이다. 묶음이 건드린 칸의 물건(개수·닳은 정도까지)과
	 * 메뉴의 stateId 가 SETTLE_TICKS 틱 동안, 그리고 처음 본 뒤로 SETTLE_MILLIS 가 지나도록 그대로여야 고친다. 그 사이 무엇이든 바뀌면 다시 세고
	 * (시각도 다시 잰다), 클릭을 모두 한 배치로 돌아오거나 맞는 k 가 없어지면 버린다 (고치지 않음). 확인 시간은 그동안에도 줄고, 자리 잡기 전에 다 되면
	 * 고치지 않는다.
	 * 고칠 때는 열마다의 줄을 그 k 번까지로 고치고 확인을 끝낸다. 모든 열이 같은 줄이 되면 그 줄을 보이는 줄로 하고 줄 표시를 다시 띄워서 줄 바꾸기가
	 * 되지 않았음을 보인다. 열마다 다르면 보이는 줄은 그대로 두고 다음 줄 바꾸기가 모든 열을 맞춘다.
	 * 맞는 k 가 없으면(빈 칸에 물건을 주움, 마지막 하나를 먹음 등) 계속 보다가 시간이 다 되면 예상대로 된 것으로 본다. 되돌리려고 클릭을 더 보내지는 않는다.
	 */
	private void checkPending(Inventory inventory, int stateId) {
		boolean[] touched = new boolean[base.length];
		ItemStack[] layout = base.clone();

		for (int i = 0; i < pending.size(); i++) {
			int slot = pending.getInt(i);
			touched[slot] = true;
			touched[slot % 9] = true;
			swapInLayout(layout, slot);
		}

		int found = -1;

		if (!matches(layout, inventory, touched)) {
			int accepted = -1;
			int agreed = -1;
			int[] rows = baseColumnRows.clone();
			System.arraycopy(base, 0, layout, 0, base.length);

			for (int k = 0; k < pending.size(); k++) {
				if (matches(layout, inventory, touched)) {
					accepted = k;

					if (allSame(rows)) {
						agreed = k;
					}
				}

				int slot = pending.getInt(k);
				swapInLayout(layout, slot);
				moveColumn(rows, slot);
			}

			found = agreed >= 0 ? agreed : accepted;
		}

		if (found < 0) {
			// 클릭을 모두 한 배치이거나 (잠깐 보인 앞부분이었다) 어느 앞부분과도 다르다.
			tentative = -1;
		} else if (found != tentative || stateId != seenStateId || !unchanged(inventory, touched)) {
			// 처음 봤거나 그 사이 무엇이 바뀌었다: 지금부터 다시 센다.
			tentative = found;
			seenStateId = stateId;
			seenAtMillis = Game.millis();
			settledTicks = 0;

			for (int slot = 0; slot < seen.length; slot++) {
				seen[slot] = touched[slot] ? inventory.getItem(slot).copy() : ItemStack.EMPTY;
			}
		} else if (++settledTicks >= SETTLE_TICKS && Game.millis() - seenAtMillis >= SETTLE_MILLIS) {
			accept(found);
			return;
		}

		if (--checkTicks <= 0) {
			pending.clear();
			tentative = -1;
		}
	}

	/** 묶음이 건드린 칸(touched)의 물건이 자리 잡기를 기다리기 시작할 때(seen)와 똑같은지 (개수·닳은 정도까지). */
	private boolean unchanged(Inventory inventory, boolean[] touched) {
		for (int slot = 0; slot < seen.length; slot++) {
			if (touched[slot] && !ItemStack.matches(seen[slot], inventory.getItem(slot))) {
				return false;
			}
		}

		return true;
	}

	/**
	 * 서버가 확인 중인 클릭 가운데 앞의 accepted 번만 받아들였다: 열마다의 줄을 그만큼으로 고치고 확인을 끝낸다 (checkPending).
	 * 자리 잡기를 기다리는 동안 휠이나 숫자 키로 가고 싶은 줄을 정했으면 그 줄은 그대로 두어서, 이번 틱에 고친 줄에서부터 그 줄로 간다.
	 */
	private void accept(int accepted) {
		boolean moved = targetRow != row || chosen;
		System.arraycopy(baseColumnRows, 0, columnRows, 0, columnRows.length);

		for (int i = 0; i < accepted; i++) {
			moveColumn(columnRows, pending.getInt(i));
		}

		pending.clear();
		tentative = -1;

		if (allSame(columnRows)) {
			row = columnRows[0];
			indicatorAtMillis = Game.millis();
		}

		// 그동안 줄을 고르지 않았으면 받아들여지지 않은 줄 바꾸기를 다시 보내지 않는다.
		if (!moved) {
			targetRow = row;
			steps = 0;
		}
	}

	/** 모든 열이 같은 줄인지. */
	private static boolean allSame(int[] rows) {
		for (int columnRow : rows) {
			if (columnRow != rows[0]) {
				return false;
			}
		}

		return true;
	}

	/** 확인할 클릭이 MAX_PENDING 보다 많으면 오래된 것부터 서버가 받아들인 것으로 보고 첫 묶음 직전 배치(base)와 그때의 줄에 넣는다. */
	private void trimPending() {
		while (pending.size() > MAX_PENDING) {
			int slot = pending.removeInt(0);
			swapInLayout(base, slot);
			moveColumn(baseColumnRows, slot);
		}
	}

	/**
	 * 클릭 하나(인벤토리 칸 slot)가 그 열의 줄을 바꾼다: 제자리(3)면 그 칸의 줄로, 아니면 제자리로.
	 * 묶음은 다른 줄이 와 있는 열을 먼저 제자리로 되돌리므로 클릭은 언제나 열을 제자리와 한 줄 사이로 오가게 한다.
	 */
	private static void moveColumn(int[] rows, int slot) {
		int column = slot % 9;
		rows[column] = rows[column] == HOTBAR_ROW ? slot / 9 - 1 : HOTBAR_ROW;
	}

	/** layout 에서 클릭 하나(인벤토리 칸 slot 과 같은 열의 핫바 칸을 바꿈)를 한다. */
	private static void swapInLayout(ItemStack[] layout, int slot) {
		ItemStack stack = layout[slot];
		layout[slot] = layout[slot % 9];
		layout[slot % 9] = stack;
	}

	/** 확인 중인 클릭이 건드린 칸(touched)에서 inventory 가 layout 과 같은 물건인지 (sameStack). */
	private static boolean matches(ItemStack[] layout, Inventory inventory, boolean[] touched) {
		for (int slot = 0; slot < layout.length; slot++) {
			if (touched[slot] && !sameStack(layout[slot], inventory.getItem(slot))) {
				return false;
			}
		}

		return true;
	}

	/** 같은 물건인지: 둘 다 비었거나, 같은 아이템이고 닳은 정도(DAMAGE)를 뺀 구성 요소가 같다. 개수는 보지 않는다 (먹기·줍기·쓰기로 바뀔 수 있다). */
	private static boolean sameStack(ItemStack first, ItemStack second) {
		if (first.isEmpty() || second.isEmpty()) {
			return first.isEmpty() && second.isEmpty();
		}

		return first.getItem() == second.getItem() && Stacks.sameExceptDamage(first, second);
	}
}
