package io.github.lhj080902.cafeteria.module;

import com.mojang.authlib.GameProfile;
import io.github.lhj080902.cafeteria.module.setting.BooleanSetting;
import io.github.lhj080902.cafeteria.module.setting.NumberSetting;
import net.minecraft.util.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.StringDecomposer;
import net.minecraft.world.entity.player.ChatVisiblity;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

/**
 * 멘션 알림. 채팅에 내 닉네임이 나오면 작은 종소리 두 음("띠링")을 낸다.
 * 내가 보낸 메시지에는 울리지 않는다. 보낸 사람을 아는 채팅은 보낸 사람으로 가리고,
 * 채팅을 서버 메시지로 바꿔 보내는 서버에서는 내가 무언가를 보낸 직후에 처음 오는 닉네임 줄을 내 것으로 본다.
 * 화면에 보이지 않는 줄(채팅 설정이 "숨김"일 때 오는 줄, 바닐라가 숨긴 사람의 것으로 보고 올리지 않는 줄)에는 울리지 않는다.
 */
public class MentionModule extends Module {
	/** 한 번 울린 뒤 다시 울리기까지의 틱. 닉네임이 든 줄이 쏟아져도 소리가 겹쳐 쏟아지지 않게 한다. */
	public static final int COOLDOWN_TICKS = 20;
	/** 내가 채팅이나 명령어를 보낸 뒤, 닉네임이 든 서버 메시지를 내 메시지로 보는 틱. */
	public static final int OWN_ECHO_TICKS = 60;
	/** 첫 음을 낸 뒤 둘째 음을 내기까지의 틱. */
	public static final int SECOND_NOTE_TICKS = 2;
	public static final float FIRST_PITCH = 1.0F;
	/** 첫 음보다 반음 다섯 개 높다. */
	public static final float SECOND_PITCH = 1.335F;

	public final NumberSetting volume = add(new NumberSetting("mention_volume", 30.0, 5.0, 100.0, 5.0, "%"));
	/** 보낸 사람 없이 오는 줄(서버가 다시 보낸 채팅, 서버 공지)에서도 닉네임을 찾을지. */
	public final BooleanSetting system = add(new BooleanSetting("mention_system", true));

	private int cooldownTicks;
	private int ownEchoTicks;
	private int secondNoteTicks;
	private int dings;
	private int notes;
	private float lastVolume;

	public MentionModule() {
		super("mention", false);
	}

	/**
	 * 글에 닉네임이 낱말로 들어 있는지. 대소문자는 가리지 않는다.
	 * 바로 앞이나 바로 뒤에 닉네임에 쓰는 글자(영문, 숫자, 밑줄)가 붙어 있으면 다른 낱말로 본다.
	 */
	public static boolean mentions(String text, String name) {
		if (name.isEmpty()) {
			return false;
		}

		for (int start = 0; start + name.length() <= text.length(); start++) {
			int end = start + name.length();

			if (text.regionMatches(true, start, name, 0, name.length())
				&& (start == 0 || !isNameCharacter(text.charAt(start - 1)))
				&& (end == text.length() || !isNameCharacter(text.charAt(end)))) {
				return true;
			}
		}

		return false;
	}

	private static boolean isNameCharacter(char character) {
		return character >= 'a' && character <= 'z' || character >= 'A' && character <= 'Z' || character >= '0' && character <= '9' || character == '_';
	}

	/** 플레이어가 한 채팅 한 줄 (이름까지 붙은 전체 줄). sender 는 서버가 알려 준 보낸 사람이고, 보낸 사람 없이 온 채팅이면 null 이다. */
	public void onPlayerChat(Component line, @Nullable GameProfile sender) {
		if (sender == null) {
			// 바닐라는 보낸 사람 없이 온 채팅을 그 안의 이름을 보지 않고 채팅창에 올린다.
			onServerLine(line, false);
			return;
		}

		Minecraft minecraft = Minecraft.getInstance();

		if (!isListening(minecraft)) {
			return;
		}

		if (isMe(minecraft, sender)) {
			// 내 채팅이 돌아왔다. 이 뒤에 오는 서버 메시지는 내 것이 아니다.
			ownEchoTicks = 0;
		} else if (mentions(shownText(line), minecraft.getUser().getName())) {
			ding(minecraft);
		}
	}

	/** 서버가 보낸 메시지 한 줄. overlay 가 참이면 채팅창이 아니라 핫바 위(액션바)에 뜨는 줄이다. */
	public void onSystemMessage(Component line, boolean overlay) {
		if (!overlay) {
			onServerLine(line, true);
		}
	}

	/** 보낸 사람 없이 채팅창에 오는 줄. hideable 은 바닐라가 숨긴 사람의 것으로 보고 올리지 않을 수 있는 줄(시스템 메시지)인지. */
	private void onServerLine(Component line, boolean hideable) {
		Minecraft minecraft = Minecraft.getInstance();

		if (!isListening(minecraft) || !system.get() || isGameNotice(line)) {
			return;
		}

		String text = shownText(line);

		if (!mentions(text, minecraft.getUser().getName()) || hideable && isFromHiddenPlayer(minecraft, text)) {
			return;
		}

		if (ownEchoTicks > 0) {
			// 내가 방금 보낸 것을 서버가 돌려준 줄로 본다. 한 줄만 그렇게 본다.
			ownEchoTicks = 0;
			return;
		}

		ding(minecraft);
	}

	/** 내가 채팅이나 명령어를 보냈다. */
	public void onSent() {
		if (isEnabled()) {
			ownEchoTicks = OWN_ECHO_TICKS;
		}
	}

	@Override
	public void tick(Minecraft minecraft) {
		// 모듈이 꺼져 있어도 센다. 그러지 않으면 다시 켰을 때 예전에 남은 시간이 그대로 있다.
		if (cooldownTicks > 0) {
			cooldownTicks--;
		}

		if (ownEchoTicks > 0) {
			ownEchoTicks--;
		}

		if (secondNoteTicks > 0 && --secondNoteTicks == 0) {
			play(minecraft, SECOND_PITCH);
		}
	}

	/** 울린 횟수 (검사용). */
	public int dings() {
		return dings;
	}

	/** 내려고 한 음의 수 (검사용). 한 번 울리면 2. 소리 장치가 없어도 센다. */
	public int notes() {
		return notes;
	}

	/** 마지막으로 낸 음의 음량, 0~1 (검사용). */
	public float lastVolume() {
		return lastVolume;
	}

	/**
	 * 보낸 사람이 나인지. 계정 인증을 하지 않는 서버는 계정의 UUID 가 아니라 닉네임으로 만든 UUID 를 쓰므로,
	 * 서버가 지금 나에게 준 UUID 와도 견준다.
	 */
	private static boolean isMe(Minecraft minecraft, GameProfile sender) {
		return sender.getId().equals(minecraft.getUser().getProfileId()) || minecraft.player != null && sender.getId().equals(minecraft.player.getUUID());
	}

	/** 켜져 있고 채팅창이 화면에 그려지는지. 채팅 설정이 "숨김"이면 줄이 와도 보이지 않는다. */
	private boolean isListening(Minecraft minecraft) {
		return isEnabled() && minecraft.options.chatVisibility().get() != ChatVisiblity.HIDDEN;
	}

	/**
	 * 줄의 글자를 화면에 그려지는 대로 읽는다. 그릴 때는 글 속의 § 와 그 뒤 한 글자가 (색 코드가 아니어도) 빠진다.
	 * 그래서 옛 방식의 색 코드가 붙은 닉네임은 닉네임만 남고, § 바로 뒤에 적힌 닉네임은 첫 글자가 없다.
	 */
	private static String shownText(Component line) {
		return StringDecomposer.getPlainText(line);
	}

	/**
	 * 바닐라가 숨기거나 차단한 사람의 것으로 보고 채팅창에 올리지 않는 시스템 메시지인지. 바닐라(ChatListener)가 하는 검사 그대로다:
	 * 채팅 설정 "일치하는 이름 숨기기"가 켜져 있고, 줄에 처음 나오는 "<이름>" 의 이름이 숨기거나 차단한 사람이면 올리지 않는다.
	 */
	private static boolean isFromHiddenPlayer(Minecraft minecraft, String text) {
		if (!minecraft.options.hideMatchedNames().get()) {
			return false;
		}

		String speaker = StringUtils.substringBetween(text, "<", ">");
		return minecraft.isBlocked(speaker == null ? Util.NIL_UUID : minecraft.getPlayerSocialManager().getDiscoveredUUID(speaker));
	}

	/**
	 * 바닐라가 만든 안내 줄(접속, 사망, 발전 과제, 명령어 결과)인지. 이런 줄은 번역 키로 오고, 누가 나를 부른 것이 아니다.
	 * 번역 키로 왔더라도 채팅 형식(chat.type.text 등)이면 서버가 채팅을 서버 메시지로 바꿔 보낸 것이라 안내 줄로 보지 않는다.
	 * 발전 과제 알림과 관리자에게 보이는 명령어 결과는 키가 chat.type. 으로 시작하지만 채팅이 아니다.
	 */
	private static boolean isGameNotice(Component line) {
		if (!(line.getContents() instanceof TranslatableContents contents)) {
			return false;
		}

		String key = contents.getKey();
		return !key.startsWith("chat.type.") || key.startsWith("chat.type.advancement.") || key.equals("chat.type.admin");
	}

	/** 띠링. 첫 음은 바로 내고 둘째 음은 tick 에서 같은 음량으로 낸다. 방금 울렸으면 아무것도 하지 않는다. */
	private void ding(Minecraft minecraft) {
		if (cooldownTicks > 0) {
			return;
		}

		dings++;
		cooldownTicks = COOLDOWN_TICKS;
		secondNoteTicks = SECOND_NOTE_TICKS;
		lastVolume = volume.asFloat() / 100.0F;
		play(minecraft, FIRST_PITCH);
	}

	/** 종소리 한 음을 이번에 울릴 때 정한 음량으로 낸다. 화면 조작음처럼 위치 없이 들린다. */
	private void play(Minecraft minecraft, float pitch) {
		notes++;
		minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BELL.value(), pitch, lastVolume));
	}
}
