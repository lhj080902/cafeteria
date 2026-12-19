package io.github.lhj080902.cafeteria.hud;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.github.lhj080902.cafeteria.compat.Canvas;
import io.github.lhj080902.cafeteria.module.Module;
import io.github.lhj080902.cafeteria.module.setting.NumberSetting;
import io.github.lhj080902.cafeteria.util.MathUtil;
import net.minecraft.client.Minecraft;

/**
 * 화면에 떠 있는 HUD 요소. 위치는 "화면에서 요소 크기를 뺀 여유 공간"에 대한 비율(0~1)로 저장해서
 * 창 크기나 GUI 배율이 바뀌어도 화면 밖으로 나가지 않는다.
 */
public abstract class HudElement extends Module {
	/** 크기. 1% 단위 (편집 화면에서 꼭짓점을 끌면 이 단위로 바뀐다). */
	public final NumberSetting scale = add(new NumberSetting("scale", 1.0, 0.5, 2.0, 0.01, "%"));

	/** HUD 위치 편집 화면이 요소를 그리는 동안 true. 평소에는 비어 있는 요소도 이때는 예시 내용을 보여 준다. */
	private static boolean editing;

	private final double defaultAnchorX;
	private final double defaultAnchorY;
	private final double oldAnchorX;
	private final double oldAnchorY;
	private double anchorX;
	/** 앞뒤 순서: 클수록 앞(나중에 그린다). 바꾸지 않았으면 0 이고 설정 파일에 적지 않는다 (HudOrder). */
	private int layer;
	private double anchorY;

	protected HudElement(String id, boolean defaultEnabled, double anchorX, double anchorY) {
		this(id, defaultEnabled, anchorX, anchorY, Double.NaN, Double.NaN);
	}

	/**
	 * 기본 자리가 바뀐 요소. 설정 파일에는 옮기지 않은 요소의 자리도 적혀 있어서,
	 * 예전 기본 자리(oldAnchorX, oldAnchorY)와 똑같이 저장돼 있으면 옮긴 적이 없는 것으로 보고 새 기본 자리로 읽는다.
	 */
	protected HudElement(String id, boolean defaultEnabled, double anchorX, double anchorY, double oldAnchorX, double oldAnchorY) {
		super(id, defaultEnabled);
		this.defaultAnchorX = anchorX;
		this.defaultAnchorY = anchorY;
		this.oldAnchorX = oldAnchorX;
		this.oldAnchorY = oldAnchorY;
		this.anchorX = anchorX;
		this.anchorY = anchorY;
	}

	public static boolean isEditing() {
		return editing;
	}

	public static void setEditing(boolean value) {
		editing = value;
	}

	/** 지금 보여 줄 내용이 있는지. 콤보처럼 평소에는 숨는 요소가 재정의한다. */
	public boolean hasContent(Minecraft minecraft) {
		return true;
	}

	/** 배율 적용 전의 내용 크기. */
	protected abstract int contentWidth(Minecraft minecraft);

	protected abstract int contentHeight(Minecraft minecraft);

	/** (0, 0)을 왼쪽 위로 해서 내용을 그린다. 위치·배율은 render() 가 이미 적용해 둔다. */
	protected abstract void draw(Canvas canvas, Minecraft minecraft);

	/** 배율을 곱하기 전의 크기. 편집 화면이 꼭짓점을 끈 거리로 배율을 구할 때 쓴다. */
	public int baseWidth(Minecraft minecraft) {
		return contentWidth(minecraft);
	}

	public int baseHeight(Minecraft minecraft) {
		return contentHeight(minecraft);
	}

	/** 편집 화면에서 다른 요소 아래에 깔리는지. 화면을 넓게 차지하는 바닐라 요소(타이틀, 채팅 등)는 true. */
	public boolean underlay() {
		return false;
	}

	/** 편집 화면에서 옮길 수 있는지. 채팅처럼 자리가 정해진 요소는 false. */
	public boolean movable() {
		return true;
	}

	/** 편집 화면에서 크기를 바꿀 수 있는지 (꼭짓점 손잡이·휠). 채팅 검색칸처럼 크기가 정해진 요소는 false. */
	public boolean resizable() {
		return true;
	}

	/** 편집 화면의 Delete 로 끌 수 있는지. 채팅창과 채팅 검색칸은 끄지 않는다. */
	public boolean removable() {
		return movable();
	}

	/** 켜 두었지만 화면에는 그리지 않는 요소인지 (스코어보드·보스바의 "숨기기"). 편집 화면은 어둡게 보여 준다. 전체 스위치와는 상관없다. */
	public boolean isHidden() {
		return false;
	}

	/** 편집 화면에서 우클릭하면 설정을 여는 모듈. 보통은 이 요소 자신이다. */
	public Module settingsModule() {
		return this;
	}

	/** 앞뒤 순서 (클수록 앞). 배치 화면의 PageUp·PageDown 과 우클릭 메뉴가 바꾼다. 위치 초기화는 건드리지 않는다. */
	public int layer() {
		return layer;
	}

	public void setLayer(int layer) {
		this.layer = layer;
		HudOrder.changed();
	}

	/** 크기를 바꾼다. 요소의 왼쪽 위 모서리는 제자리에 둔다. (편집 화면의 휠) */
	public void rescale(Minecraft minecraft, double value, int screenWidth, int screenHeight) {
		int x = x(minecraft, screenWidth);
		int y = y(minecraft, screenHeight);
		scale.set(value);
		setPosition(minecraft, x, y, screenWidth, screenHeight);
	}

	public int width(Minecraft minecraft) {
		return Math.max(1, Math.round(contentWidth(minecraft) * scale.asFloat()));
	}

	public int height(Minecraft minecraft) {
		return Math.max(1, Math.round(contentHeight(minecraft) * scale.asFloat()));
	}

	public int x(Minecraft minecraft, int screenWidth) {
		return (int) Math.round(anchorX * Math.max(0, screenWidth - width(minecraft)));
	}

	public int y(Minecraft minecraft, int screenHeight) {
		return (int) Math.round(anchorY * Math.max(0, screenHeight - height(minecraft)));
	}

	public void setPosition(Minecraft minecraft, double x, double y, int screenWidth, int screenHeight) {
		int freeX = screenWidth - width(minecraft);
		int freeY = screenHeight - height(minecraft);
		anchorX = freeX <= 0 ? 0.0 : MathUtil.clamp(x / freeX, 0.0, 1.0);
		anchorY = freeY <= 0 ? 0.0 : MathUtil.clamp(y / freeY, 0.0, 1.0);
	}

	/** 우클릭 설정 화면의 "위치 초기화" 버튼. 옮길 수 없는 요소(채팅)에는 없다. 크기는 그대로 둔다. */
	@Override
	public java.util.List<io.github.lhj080902.cafeteria.module.ModuleAction> actions() {
		if (!movable()) {
			return super.actions();
		}

		return java.util.List.of(new io.github.lhj080902.cafeteria.module.ModuleAction("hud_reset_position", () -> {
			resetPosition();
			io.github.lhj080902.cafeteria.config.ConfigManager.save();
		}));
	}

	public void resetPosition() {
		anchorX = defaultAnchorX;
		anchorY = defaultAnchorY;
	}

	public final void render(Canvas canvas, Minecraft minecraft) {
		float factor = scale.asFloat();
		canvas.push();
		canvas.translate(x(minecraft, canvas.width()), y(minecraft, canvas.height()));
		canvas.scale(factor);
		// 1.20.1 의 GuiGraphics 는 네모나 글자 하나마다 그리기 호출을 낸다. 요소 하나는 모아 두었다가 그리는 종류가 바뀔 때만 낸다 (1.21.4 처럼. Canvas.batch).
		canvas.batch(() -> draw(canvas, minecraft));
		canvas.pop();
	}

	@Override
	public JsonObject toJson() {
		JsonObject json = super.toJson();
		json.addProperty("x", anchorX);
		json.addProperty("y", anchorY);

		if (layer != 0) {
			json.addProperty("layer", layer);
		}

		return json;
	}

	@Override
	public void fromJson(JsonObject json) {
		super.fromJson(json);
		anchorX = readAnchor(json.get("x"), defaultAnchorX);
		anchorY = readAnchor(json.get("y"), defaultAnchorY);
		JsonElement layerJson = json.get("layer");
		setLayer(layerJson != null && layerJson.isJsonPrimitive() && layerJson.getAsJsonPrimitive().isNumber() ? layerJson.getAsInt() : 0);

		if (anchorX == oldAnchorX && anchorY == oldAnchorY) {
			resetPosition();
		}
	}

	private static double readAnchor(JsonElement json, double fallback) {
		if (json == null || !json.isJsonPrimitive() || !json.getAsJsonPrimitive().isNumber()) {
			return fallback;
		}

		double value = json.getAsDouble();
		return Double.isNaN(value) ? fallback : MathUtil.clamp(value, 0.0, 1.0);
	}
}
