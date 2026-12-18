package io.github.lhj080902.cafeteria.hud;

import com.google.gson.JsonObject;
import io.github.lhj080902.cafeteria.Modules;
import io.github.lhj080902.cafeteria.gui.ChatSearchBar;
import io.github.lhj080902.cafeteria.module.Module;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * 오른쪽 Shift 배치 화면에서 채팅 검색칸을 옮기는 자리 표시. 채팅 검색칸은 채팅을 열었을 때만 보이므로 평소 HUD 에는 그리지 않는다.
 * 자리와 켜짐은 채팅 검색 모듈의 것을 그대로 쓴다. 그래서 이 요소는 모듈 목록(Modules.ALL, HUD)과 설정 파일에 들어가지 않는다.
 * 크기는 바꿀 수 없고, 배치 화면의 Delete 로 끄지 않으며, 우클릭하면 채팅 검색 설정을 연다.
 */
public class ChatSearchHud extends HudElement {
	public ChatSearchHud() {
		super("chat_search_bar", true, 0.0, 0.0);
	}

	@Override
	public Component name() {
		return Modules.CHAT_SEARCH.name();
	}

	@Override
	public boolean isSwitchedOn() {
		return Modules.CHAT_SEARCH.isSwitchedOn();
	}

	@Override
	public boolean resizable() {
		return false;
	}

	@Override
	public boolean removable() {
		return false;
	}

	@Override
	public Module settingsModule() {
		return Modules.CHAT_SEARCH;
	}

	@Override
	protected int contentWidth(Minecraft minecraft) {
		return ChatSearchBar.WIDTH;
	}

	@Override
	protected int contentHeight(Minecraft minecraft) {
		return ChatSearchBar.HEIGHT;
	}

	@Override
	public int x(Minecraft minecraft, int screenWidth) {
		return Modules.CHAT_SEARCH.position(minecraft, screenWidth, minecraft.getWindow().getGuiScaledHeight())[0];
	}

	@Override
	public int y(Minecraft minecraft, int screenHeight) {
		return Modules.CHAT_SEARCH.position(minecraft, minecraft.getWindow().getGuiScaledWidth(), screenHeight)[1];
	}

	@Override
	public void setPosition(Minecraft minecraft, double x, double y, int screenWidth, int screenHeight) {
		Modules.CHAT_SEARCH.setPosition(x, y, screenWidth, screenHeight);
	}

	@Override
	public void resetPosition() {
		Modules.CHAT_SEARCH.resetPosition();
	}

	/** 배치 화면의 되돌리기가 쓴다. 자리는 채팅 검색 모듈에 있으므로 그 모듈의 상태를 주고받는다. */
	@Override
	public JsonObject toJson() {
		return Modules.CHAT_SEARCH.toJson();
	}

	@Override
	public void fromJson(JsonObject json) {
		Modules.CHAT_SEARCH.fromJson(json);
	}

	/** 배치 화면에서만 불린다. 비어 있는 검색칸의 모습을 그린다. */
	@Override
	protected void draw(GuiGraphicsExtractor graphics, Minecraft minecraft) {
		ChatSearchBar.drawPreview(graphics, minecraft);
	}
}
