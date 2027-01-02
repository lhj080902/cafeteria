package io.github.lhj080902.cafeteria;

import io.github.lhj080902.cafeteria.compat.Features;
import io.github.lhj080902.cafeteria.hud.ArmorHud;
import io.github.lhj080902.cafeteria.hud.BossbarHud;
import io.github.lhj080902.cafeteria.hud.ChatHud;
import io.github.lhj080902.cafeteria.hud.ChatSearchHud;
import io.github.lhj080902.cafeteria.hud.ClockHud;
import io.github.lhj080902.cafeteria.hud.CombatTracker;
import io.github.lhj080902.cafeteria.hud.ComboHud;
import io.github.lhj080902.cafeteria.hud.CoordinatesHud;
import io.github.lhj080902.cafeteria.hud.CpsHud;
import io.github.lhj080902.cafeteria.hud.FpsHud;
import io.github.lhj080902.cafeteria.hud.HudElement;
import io.github.lhj080902.cafeteria.hud.InventoryHud;
import io.github.lhj080902.cafeteria.hud.KeystrokesHud;
import io.github.lhj080902.cafeteria.hud.PingHud;
import io.github.lhj080902.cafeteria.hud.PotionHud;
import io.github.lhj080902.cafeteria.hud.ReachHud;
import io.github.lhj080902.cafeteria.hud.ScoreboardHud;
import io.github.lhj080902.cafeteria.hud.TitleHud;
import io.github.lhj080902.cafeteria.module.BackgroundSaverModule;
import io.github.lhj080902.cafeteria.module.ChatAnimationModule;
import io.github.lhj080902.cafeteria.module.ChatCopyModule;
import io.github.lhj080902.cafeteria.module.ChatSearchModule;
import io.github.lhj080902.cafeteria.module.ChatTimeModule;
import io.github.lhj080902.cafeteria.module.ChunkMemoryModule;
import io.github.lhj080902.cafeteria.module.ContainerPreviewModule;
import io.github.lhj080902.cafeteria.module.FastPackModule;
import io.github.lhj080902.cafeteria.module.FreelookModule;
import io.github.lhj080902.cafeteria.module.FullbrightModule;
import io.github.lhj080902.cafeteria.module.HealthBarModule;
import io.github.lhj080902.cafeteria.module.HitboxModule;
import io.github.lhj080902.cafeteria.module.HotbarCycleModule;
import io.github.lhj080902.cafeteria.module.InfiniteChatModule;
import io.github.lhj080902.cafeteria.module.KeepSprintModule;
import io.github.lhj080902.cafeteria.module.ServerListModule;
import io.github.lhj080902.cafeteria.module.KoreanChatModule;
import io.github.lhj080902.cafeteria.module.LowFireModule;
import io.github.lhj080902.cafeteria.module.MacroModule;
import io.github.lhj080902.cafeteria.module.MentionModule;
import io.github.lhj080902.cafeteria.module.MenuBackgroundModule;
import io.github.lhj080902.cafeteria.module.Module;
import io.github.lhj080902.cafeteria.module.NoFogModule;
import io.github.lhj080902.cafeteria.module.NoTutorialModule;
import io.github.lhj080902.cafeteria.module.RainModule;
import io.github.lhj080902.cafeteria.module.ScreenshotModule;
import io.github.lhj080902.cafeteria.module.TabPingModule;
import io.github.lhj080902.cafeteria.module.ZoomModule;
import net.fabricmc.loader.api.FabricLoader;

import java.util.ArrayList;
import java.util.List;

/** 클라이언트에 들어 있는 모든 모듈. 믹스인에서도 바로 쓸 수 있게 정적 필드로 둔다. */
public final class Modules {
	/**
	 * 왼쪽 위에 미니맵을 띄우는 모드(Xaero's Minimap)가 있으면 HUD 기본 위치를 그 아래로 내린다.
	 * 사용자가 위치를 한 번 옮기면 저장된 위치가 우선한다.
	 */
	private static final double LEFT_TOP = FabricLoader.getInstance().isModLoaded("xaerominimap") ? 0.37 : 0.01;
	private static final double LEFT = 0.005;
	private static final double RIGHT = 0.995;
	private static final double ROW = 0.065;

	public static final FreelookModule FREELOOK = new FreelookModule();
	public static final ZoomModule ZOOM = new ZoomModule();
	public static final HitboxModule HITBOX = new HitboxModule();
	public static final FullbrightModule FULLBRIGHT = new FullbrightModule();
	public static final LowFireModule LOW_FIRE = new LowFireModule();
	public static final NoFogModule NO_FOG = new NoFogModule();
	public static final NoTutorialModule NO_TUTORIAL = new NoTutorialModule();
	public static final MenuBackgroundModule MENU_BACKGROUND = new MenuBackgroundModule();
	public static final ChatTimeModule CHAT_TIME = new ChatTimeModule();
	public static final InfiniteChatModule INFINITE_CHAT = new InfiniteChatModule();
	public static final ChatCopyModule CHAT_COPY = new ChatCopyModule();
	public static final ChatSearchModule CHAT_SEARCH = new ChatSearchModule();
	public static final MentionModule MENTION = new MentionModule();
	public static final ScreenshotModule SCREENSHOT = new ScreenshotModule();
	public static final ContainerPreviewModule CONTAINER_PREVIEW = new ContainerPreviewModule();
	public static final HealthBarModule HEALTH_BAR = new HealthBarModule();
	public static final KeepSprintModule KEEP_SPRINT = new KeepSprintModule();
	public static final ServerListModule SERVER_LIST = new ServerListModule();
	public static final RainModule RAIN = new RainModule();
	public static final TabPingModule TAB_PING = new TabPingModule();
	public static final ChatAnimationModule CHAT_ANIMATION = new ChatAnimationModule();
	public static final KoreanChatModule KOREAN_CHAT = new KoreanChatModule();
	public static final MacroModule MACRO = new MacroModule();
	public static final HotbarCycleModule HOTBAR_CYCLE = new HotbarCycleModule();
	/** 겉날개 스왑 (ElytraSwapModule). 이 판에 없으면(1.20.1) null 이고 아래 목록에도 넣지 않는다 (Features.elytraSwap, present). */
	public static final Module ELYTRA_SWAP = Features.elytraSwap();
	/** 3D 모델 빨리 그리기 (ItemModelsModule). 26.x 에만 있고, 없는 판에서는 null 이다 (Features.itemModels, present). */
	public static final Module ITEM_MODELS = Features.itemModels();
	/** 아이템 모습 바꾸기 (ItemLooksModule). 26.x 에만 있고, 없는 판에서는 null 이다 (Features.itemLooks, present). */
	public static final Module ITEM_LOOKS = Features.itemLooks();
	public static final BackgroundSaverModule BACKGROUND_SAVER = new BackgroundSaverModule();
	public static final ChunkMemoryModule CHUNK_MEMORY = new ChunkMemoryModule();
	public static final FastPackModule FASTPACK = new FastPackModule();

	public static final FpsHud FPS = new FpsHud(LEFT, LEFT_TOP);
	public static final CpsHud CPS = new CpsHud(LEFT, LEFT_TOP + ROW);
	public static final PingHud PING = new PingHud(LEFT, LEFT_TOP + ROW * 2);
	public static final CoordinatesHud COORDINATES = new CoordinatesHud(LEFT, LEFT_TOP + ROW * 3);
	public static final PotionHud POTIONS = new PotionHud(LEFT, LEFT_TOP + ROW * 3 + 0.12);
	/** 핫바와 키스트로크 사이. */
	public static final ArmorHud ARMOR = new ArmorHud(0.81, 0.995);
	public static final KeystrokesHud KEYSTROKES = new KeystrokesHud(RIGHT, 0.93);
	public static final ComboHud COMBO = new ComboHud(0.5, 0.62);
	public static final ReachHud REACH = new ReachHud("reach", 0.5, 0.68, CombatTracker::reach);
	public static final ReachHud REACH_TAKEN = new ReachHud("reach_taken", 0.5, 0.74, CombatTracker::reachTaken);
	public static final ClockHud CLOCK = new ClockHud(0.5, 0.075);
	public static final InventoryHud INVENTORY = new InventoryHud(RIGHT, 0.005);
	/** 바닐라가 그리는 HUD. 기본 자리는 바닐라가 정하고, 옮기거나 크기를 바꿨을 때만 손을 댄다. */
	public static final TitleHud TITLE = new TitleHud();
	public static final ScoreboardHud SCOREBOARD = new ScoreboardHud();
	public static final BossbarHud BOSSBAR = new BossbarHud();
	public static final ChatHud CHAT = new ChatHud();
	/**
	 * 오른쪽 Shift 배치 화면에서 채팅 검색칸을 옮기는 자리 표시. 자리와 켜짐은 채팅 검색 모듈(CHAT_SEARCH)의 것이라서
	 * 모듈 목록(ALL, HUD)과 설정 파일에는 넣지 않는다. 배치 화면(HudEditScreen)만 쓴다.
	 */
	public static final ChatSearchHud CHAT_SEARCH_BAR = new ChatSearchHud();

	/** 설정 화면의 "기능" 묶음. 이 판에 없는 모듈(null)은 넣지 않는다. */
	public static final List<Module> FEATURES = present(FREELOOK, ZOOM, HITBOX, FULLBRIGHT, LOW_FIRE, NO_FOG, NO_TUTORIAL, MENU_BACKGROUND, CHAT_TIME, INFINITE_CHAT, CHAT_COPY, CHAT_SEARCH, MENTION, SCREENSHOT, CONTAINER_PREVIEW, HEALTH_BAR, KEEP_SPRINT, RAIN, TAB_PING, CHAT_ANIMATION, KOREAN_CHAT, MACRO, HOTBAR_CYCLE, ELYTRA_SWAP, ITEM_MODELS, ITEM_LOOKS, BACKGROUND_SAVER, CHUNK_MEMORY, SERVER_LIST, FASTPACK);
	/** 설정 화면의 "HUD" 묶음이자 화면에 그리는 순서. */
	public static final List<HudElement> HUD = List.of(FPS, CPS, PING, COORDINATES, KEYSTROKES, ARMOR, POTIONS, COMBO, REACH, REACH_TAKEN, INVENTORY, CLOCK, TITLE, SCOREBOARD, BOSSBAR, CHAT);
	public static final List<Module> ALL;

	static {
		List<Module> all = new ArrayList<>(FEATURES);
		all.addAll(HUD);
		ALL = List.copyOf(all);
	}

	private Modules() {
	}

	/** null 이 아닌 모듈만 담은 바꿀 수 없는 목록 (List.of 와 같은 종류). 이 판에 없는 모듈(ELYTRA_SWAP, ITEM_MODELS, ITEM_LOOKS)이 섞인 목록을 만들 때 쓴다. */
	public static List<Module> present(Module... modules) {
		List<Module> present = new ArrayList<>();

		for (Module module : modules) {
			if (module != null) {
				present.add(module);
			}
		}

		return List.copyOf(present);
	}
}
