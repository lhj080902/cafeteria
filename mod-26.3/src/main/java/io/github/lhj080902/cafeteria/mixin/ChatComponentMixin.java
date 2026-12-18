package io.github.lhj080902.cafeteria.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.lhj080902.cafeteria.module.InfiniteChatModule;
import io.github.lhj080902.cafeteria.util.ChatLineLookup;
import io.github.lhj080902.cafeteria.util.ChatSearchView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MessageSignature;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.Font;
import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;
import io.github.lhj080902.cafeteria.Modules;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * 채팅창은 다른 채팅 모드도 자주 손대는 곳이라, 여기 믹스인은 모두 "적용하지 못해도 게임은 켜지게"(require = 0) 해 둔다.
 * 적용하지 못하면 그 기능만 동작하지 않는다.
 */
@Mixin(ChatComponent.class)
public abstract class ChatComponentMixin implements ChatLineLookup, ChatSearchView {
	/** 채팅 배율을 곱하기 전의 채팅 폭과 글자 배율. 아래 getWidth, getScale 주입이 부를 때마다 적어 둔다. */
	@Unique
	private int cafeteria$plainWidth;
	@Unique
	private double cafeteria$plainScale;
	/** 채팅 검색이 표시 줄을 다시 만드는 중인지 (검색 결과를 보일 때, 검색을 풀고 되돌릴 때). */
	@Unique
	private boolean cafeteria$refreshing;
	/** 채팅 검색을 시작할 때의 표시 줄. 검색 중이 아니면 null. (다른 모드와 검사가 채팅 줄 목록을 List 형식으로 찾으므로 배열로 둔다.) */
	@Unique
	private GuiMessage.Line[] cafeteria$linesBeforeSearch;
	/** 채팅 검색을 시작할 때 채팅 기록의 가장 최근 메시지 (기록이 비어 있었으면 null). 이보다 최근 것이 검색하는 동안 온 메시지다. */
	@Unique
	private GuiMessage cafeteria$newestBeforeSearch;
	@Unique
	private int cafeteria$scrollBeforeSearch;
	@Unique
	private boolean cafeteria$newSinceScrollBeforeSearch;
	/** 검색하는 동안 바닐라가 표시 줄을 다시 만들었는지. 그러면 남겨 둔 줄은 더 이상 맞지 않는다. */
	@Unique
	private boolean cafeteria$linesChangedDuringSearch;
	/** 서버가 지운 메시지를 검색 기록에서 뺐는데 검색 결과는 아직 다시 만들지 않았는지 (deleteMessageOrDelay 가 끝날 때 한 번만 다시 만든다). */
	@Unique
	private boolean cafeteria$resultsOutdated;
	/** 채팅창을 위로 올려 본 줄 수 (0 이면 맨 아래). */
	@Shadow
	private int chatScrollbarPos;
	@Shadow
	private boolean newMessageSinceScroll;
	/** 채팅창에 보이는 줄 (줄바꿈된 줄 단위, 0 이 맨 아래). */
	@Shadow
	@Final
	private List<GuiMessage.Line> trimmedMessages;
	/** 채팅 기록 (메시지 단위, 0 이 가장 최근). */
	@Shadow
	@Final
	private List<GuiMessage> allMessages;
	/**
	 * 채팅창에 보일 메시지를 고르는 조건 (26.3: 채팅 설정 "숨김"·"명령어만", 런처·프로필의 채팅 제한).
	 * 바닐라는 메시지를 받을 때(addMessage)와 표시 줄을 다시 만들 때(refreshTrimmedMessages) 이것으로 거른다.
	 */
	@Shadow
	private Predicate<GuiMessage> visibleMessageFilter;

	/** 글자 배율 (26.3 에서는 private). 아래 getScale 주입을 거친 값이다. */
	@Shadow
	private double getScale() {
		throw new AssertionError();
	}

	/** 채팅 폭 (26.3 에서는 private). 아래 getWidth 주입을 거친 값이다. */
	@Shadow
	private int getWidth() {
		throw new AssertionError();
	}

	/** 한 줄의 높이 (채팅창을 그릴 때 쓰는 줄 높이와 같은 계산). */
	@Shadow
	private int getLineHeight() {
		throw new AssertionError();
	}

	@Shadow
	private void addMessageToDisplayQueue(GuiMessage message) {
		throw new AssertionError();
	}

	/**
	 * 채팅 시간: 채팅창에 올라가는 메시지 앞에 받은 시각을 붙인다.
	 * 로그 파일에는 원래 내용이 남도록, 로그를 남긴 다음(logChatMessage 뒤)에 바꾼다.
	 */
	@ModifyVariable(
		method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/multiplayer/chat/GuiMessageSource;Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/gui/components/ChatComponent;logChatMessage(Lnet/minecraft/client/multiplayer/chat/GuiMessage;)V",
			shift = At.Shift.AFTER),
		require = 0)
	private GuiMessage cafeteria$addTime(GuiMessage message) {
		Component content = Modules.CHAT_TIME.decorate(message.content());

		// 시각을 붙이지 않았으면(꺼져 있으면) 바닐라가 만든 메시지를 그대로 둔다.
		if (content == message.content()) {
			return message;
		}

		return new GuiMessage(message.addedTime(), content, message.signature(), message.source(), message.tag());
	}

	/**
	 * 채팅 배율: 채팅창이 쓰는 글자 배율에 채팅 요소의 크기를 곱한다.
	 * 그리기, 줄바꿈, 마우스 좌표 변환이 모두 이 값을 거치므로 글자·줄 간격과 클릭 위치가 함께 맞는다.
	 */
	@ModifyReturnValue(method = "getScale", at = @At("RETURN"), require = 0)
	private double cafeteria$scaleChat(double original) {
		cafeteria$plainScale = original;
		return original * Modules.CHAT.factor();
	}

	/** 채팅 배율: 폭도 같은 비율로 늘려서 한 줄에 들어가는 글자 수가 그대로이게 한다. */
	@ModifyReturnValue(method = "getWidth()I", at = @At("RETURN"), require = 0)
	private int cafeteria$widenChat(int original) {
		cafeteria$plainWidth = original;
		return Mth.floor(original * Modules.CHAT.factor());
	}

	/**
	 * 채팅 배율: "채팅 안쪽 좌표로 잰 폭"(폭 ÷ 글자 배율)은 배율을 곱하기 전의 두 값으로 구한다.
	 * 배율을 곱한 폭은 정수로 내림되므로, 그 값을 다시 나누면 1~2픽셀 좁아져서 한 줄에 들어가는 글자 수가 달라질 수 있다.
	 * 줄바꿈(addMessageToDisplayQueue)이 이 값을 쓴다. 그 메서드에서 Mth.floor(double) 을 처음 부르는 곳이 이 계산이고, 바로 앞에서 getWidth 와 getScale 을 부른다.
	 * 클릭 범위(cafeteria$messageAt)도 같은 값으로 잰다.
	 */
	@ModifyArg(
		method = "addMessageToDisplayQueue",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;floor(D)I", ordinal = 0),
		require = 0)
	private double cafeteria$exactInnerWidth(double value) {
		return cafeteria$innerWidth(value);
	}

	/** 채팅 안쪽 좌표로 잰 폭: 배율을 곱하기 전의 폭 ÷ 글자 배율. 바로 앞에서 getWidth 와 getScale 을 불렀어야 한다 (아니면 fallback). */
	@Unique
	private double cafeteria$innerWidth(double fallback) {
		return cafeteria$plainWidth > 0 && cafeteria$plainScale > 0.0 ? cafeteria$plainWidth / cafeteria$plainScale : fallback;
	}

	/**
	 * 채팅 배율: 채팅 배경의 폭도 같은 이유로 배율을 곱하기 전의 값으로 구한다 (그리는 메서드는 float 로 계산한다).
	 * 그 메서드에서 Mth.ceil(float) 을 처음 부르는 곳이 배경 폭 계산이고, 바로 앞에서 getScale 과 getWidth 를 부른다.
	 */
	@ModifyArg(
		method = "extractRenderState(Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;IILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;ceil(F)I", ordinal = 0),
		require = 0)
	private float cafeteria$exactBackgroundWidth(float value) {
		return cafeteria$plainWidth > 0 && cafeteria$plainScale > 0.0 ? (float) cafeteria$plainWidth / (float) cafeteria$plainScale : value;
	}

	/**
	 * 무한 채팅: 화면에 보이는 줄(줄바꿈된 줄 단위)의 보관 한도 100줄을 늘린다.
	 * 채팅 검색 중에는 결과(최대 1000건)가 잘리지 않게 무한 채팅이 꺼져 있어도 무한 채팅과 같은 한도를 쓴다.
	 */
	@ModifyExpressionValue(method = "addMessageToDisplayQueue", at = @At(value = "CONSTANT", args = "intValue=100"), require = 0)
	private int cafeteria$moreDisplayedLines(int limit) {
		return Modules.CHAT_SEARCH.filtering() ? InfiniteChatModule.LIMIT : Modules.INFINITE_CHAT.limit(limit);
	}

	/** 무한 채팅: 메시지 원본의 보관 한도 100개를 늘린다 (창 크기를 바꿀 때 이 목록으로 다시 줄바꿈한다). */
	@ModifyExpressionValue(method = "addMessageToQueue", at = @At(value = "CONSTANT", args = "intValue=100"), require = 0)
	private int cafeteria$moreStoredMessages(int limit) {
		return Modules.INFINITE_CHAT.limit(limit);
	}

	/**
	 * 채팅 애니메이션: 화면에 새 줄이 들어간 시각을 적어 둔다.
	 * 채팅을 위로 올려 보는 중이면 바닐라가 보던 줄을 그대로 두므로(한 줄 더 올림) 밀어 올리지 않는다. 밀면 다른 사람이 채팅할 때마다 위아래로 흔들린다.
	 * 채팅 검색이 표시 줄을 다시 만드는 동안(검색 결과를 보일 때, 검색을 풀고 되돌릴 때) 넣는 줄은 새 채팅이 아니므로 밀어 올리지 않는다.
	 */
	@Inject(method = "addMessageToDisplayQueue", at = @At("HEAD"), require = 0)
	private void cafeteria$animateNewLine(GuiMessage message, CallbackInfo ci) {
		if (chatScrollbarPos == 0 && !cafeteria$refreshing) {
			Modules.CHAT_ANIMATION.onMessage();
		}
	}

	/**
	 * 채팅 검색: 채팅창에 들어온 메시지(시간을 붙인 뒤, 채팅 기록에 들어가는 것과 같은 객체)를 검색 기록에 넣는다.
	 * 검색 중이면 검색어와 맞는 메시지만 맞는 부분을 강조해서 보이고, 맞지 않는 메시지는 표시 줄에 넣지 않는다 (채팅 기록에는 그대로 들어간다).
	 */
	@WrapOperation(
		method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/multiplayer/chat/GuiMessageSource;Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;addMessageToDisplayQueue(Lnet/minecraft/client/multiplayer/chat/GuiMessage;)V"),
		require = 0)
	private void cafeteria$searchNewMessage(ChatComponent chat, GuiMessage message, Operation<Void> original) {
		GuiMessage shown = Modules.CHAT_SEARCH.record(message);

		if (shown != null) {
			original.call(chat, shown);
		}
	}

	/**
	 * 채팅 검색: 바닐라가 표시 줄을 다시 만들 때(배율·창 크기 변경, 서버의 메시지 삭제) 검색 중이면 채팅 기록 대신 검색 결과로 채운다.
	 * 그러면 검색 전에 남겨 둔 줄은 더 이상 맞지 않으므로, 검색을 풀 때 처음부터 다시 만들게 적어 둔다.
	 */
	@WrapMethod(method = "refreshTrimmedMessages", require = 0)
	private void cafeteria$refreshDuringSearch(Operation<Void> original) {
		if (cafeteria$linesBeforeSearch != null) {
			cafeteria$linesChangedDuringSearch = true;
		}

		if (Modules.CHAT_SEARCH.filtering()) {
			cafeteria$showSearchResults();
		} else {
			original.call();
		}
	}

	/**
	 * 채팅 검색: 서버가 메시지를 지우면 검색 기록에서도 서명으로 찾아 뺀다. 채팅 기록에서 이미 밀려나거나 지워진 메시지도 뺀다
	 * (바닐라는 채팅 기록에 있는 메시지만 지운다). 검색 중이면 결과는 메서드가 끝날 때(아래) 다시 만든다.
	 */
	@Inject(method = "deleteMessageOrDelay", at = @At("HEAD"), require = 0)
	private void cafeteria$forgetDeletedMessage(MessageSignature signature, CallbackInfoReturnable<?> cir) {
		cafeteria$resultsOutdated = Modules.CHAT_SEARCH.forget(signature) && Modules.CHAT_SEARCH.filtering();
	}

	/**
	 * 채팅 검색: 지운 메시지를 뺀 검색 결과를 한 번만 만든다. 채팅 기록에 있던 메시지면 바닐라가 그 메시지를 지운 표시로 바꾸고 표시 줄을 다시 만드는데,
	 * 그때 위의 refreshTrimmedMessages 감싸기가 이미 결과로 채웠으면 다시 하지 않는다 (만들 때마다 검색 기록 전체를 훑는다).
	 */
	@Inject(method = "deleteMessageOrDelay", at = @At("RETURN"), require = 0)
	private void cafeteria$showResultsWithoutDeleted(MessageSignature signature, CallbackInfoReturnable<?> cir) {
		if (cafeteria$resultsOutdated) {
			cafeteria$showSearchResults();
		}
	}

	/** 채팅 검색을 시작한다. 검색을 풀 때 채팅 기록 전체를 다시 줄바꿈하지 않고 되돌릴 수 있게, 지금 표시 줄과 스크롤 자리를 남겨 둔다. */
	@Override
	public void cafeteria$beginSearch() {
		cafeteria$linesBeforeSearch = trimmedMessages.toArray(new GuiMessage.Line[0]);
		cafeteria$newestBeforeSearch = allMessages.isEmpty() ? null : allMessages.get(0);
		cafeteria$scrollBeforeSearch = chatScrollbarPos;
		cafeteria$newSinceScrollBeforeSearch = newMessageSinceScroll;
		cafeteria$linesChangedDuringSearch = false;
	}

	/**
	 * 표시 줄을 지금 검색 결과로 다시 만든다. 결과는 바닐라 줄바꿈을 그대로 거치므로 시간·들여쓰기·채팅 복사가 그대로 붙는다.
	 * 바닐라가 표시 줄을 다시 만들 때처럼 지금 채팅창에 보일 메시지(visibleMessageFilter)만 넣는다.
	 */
	@Override
	public void cafeteria$showSearchResults() {
		// 지금 검색 기록으로 만들므로 지운 메시지도 이미 빠진다.
		cafeteria$resultsOutdated = false;
		cafeteria$refreshing = true;

		try {
			trimmedMessages.clear();
			// 줄을 넣을 때 위로 올려 보던 자리만큼 따라 올라가지 않게 맨 아래에서 시작한다.
			((ChatComponent) (Object) this).resetChatScroll();

			for (GuiMessage message : Modules.CHAT_SEARCH.results(visibleMessageFilter)) {
				addMessageToDisplayQueue(message);
			}
		} finally {
			cafeteria$refreshing = false;
		}
	}

	/**
	 * 채팅 검색을 끝낸다. 남겨 둔 표시 줄과 스크롤 자리를 되돌리고, 검색하는 동안 온 메시지만 온 순서대로 바닐라처럼 더한다.
	 * 그사이 바닐라가 표시 줄을 다시 만들었거나, 남겨 둔 가장 최근 메시지가 채팅 기록에 없으면(채팅 비우기, 기록 한도) 처음부터 다시 만든다.
	 */
	@Override
	public void cafeteria$endSearch() {
		GuiMessage.Line[] lines = cafeteria$linesBeforeSearch;
		int arrived = lines == null || cafeteria$linesChangedDuringSearch ? -1 : cafeteria$countNewerThan(cafeteria$newestBeforeSearch);
		cafeteria$linesBeforeSearch = null;
		cafeteria$newestBeforeSearch = null;
		cafeteria$refreshing = true;

		try {
			if (arrived < 0) {
				((ChatComponent) (Object) this).rescaleChat();
				return;
			}

			trimmedMessages.clear();
			trimmedMessages.addAll(Arrays.asList(lines));
			chatScrollbarPos = cafeteria$scrollBeforeSearch;
			newMessageSinceScroll = cafeteria$newSinceScrollBeforeSearch;

			for (int i = arrived - 1; i >= 0; i--) {
				addMessageToDisplayQueue(allMessages.get(i));
			}
		} finally {
			cafeteria$refreshing = false;
		}
	}

	/** 채팅 기록에서 newest 보다 최근인 메시지 수. newest 가 null 이면 기록 전체, 기록에 없으면 -1. (GuiMessage 는 record 라서 같은 객체인지로 찾는다.) */
	@Unique
	private int cafeteria$countNewerThan(GuiMessage newest) {
		if (newest == null) {
			return allMessages.size();
		}

		for (int i = 0; i < allMessages.size(); i++) {
			if (allMessages.get(i) == newest) {
				return i;
			}
		}

		return -1;
	}

	/** 채팅 검색칸의 기본 자리를 채팅창 배치로 구할 때 쓴다 (26.3 의 getScale 은 private). */
	@Override
	public double cafeteria$scale() {
		return getScale();
	}

	/** 채팅 애니메이션: 새 줄이 들어온 직후에는 채팅창 전체를 아래로 내려 그렸다가 끌어올린다. */
	@WrapMethod(
		method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;IIILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z)V",
		require = 0)
	private void cafeteria$slideChat(GuiGraphicsExtractor graphics, Font font, int ticks, int mouseX, int mouseY, ChatComponent.DisplayMode displayMode, boolean changeCursorOnInsertions, Operation<Void> original) {
		double lineHeight = 9.0 * (Minecraft.getInstance().options.chatLineSpacing().get() + 1.0) * getScale();
		float offset = Modules.CHAT_ANIMATION.offset(lineHeight);

		if (offset <= 0.0F) {
			original.call(graphics, font, ticks, mouseX, mouseY, displayMode, changeCursorOnInsertions);
			return;
		}

		graphics.pose().pushMatrix();
		graphics.pose().translate(0.0F, offset);

		try {
			original.call(graphics, font, ticks, mouseX, mouseY, displayMode, changeCursorOnInsertions);
		} finally {
			graphics.pose().popMatrix();
		}
	}

	/**
	 * 채팅 복사: 화면 좌표의 줄을 찾아 그 줄을 만든 메시지(GuiMessage.Line.parent)를 돌려준다. 채팅창이 열려 있지 않거나 줄이 없으면 null.
	 * 26.3 의 채팅창 그리기(extractRenderState(ChatGraphicsAccess, ...))와 같은 배치를 거꾸로 푼다. 글자 배율 s 로 늘리고 오른쪽으로 4 옮긴 좌표에서
	 * 맨 아래 줄의 아랫변은 bottom = floor((화면 높이 - 40) / s) 이고, 아래에서 i 번째 줄(채팅 줄 i + 위로 올려 본 줄 수)은 y 가 [bottom - (i+1)·줄 높이, bottom - i·줄 높이) 에 있다.
	 * 경계는 바닐라가 마우스 아래를 찾을 때(ActiveTextCollector.isPointInRectangle)처럼 위 끝은 넣고 아래 끝은 뺀다.
	 * 가로는 1.21.4 의 클릭 범위처럼 줄 왼쪽의 표시 자리(-4)부터 줄 너비까지다.
	 * 26.3 은 채팅 "숨김" 설정을 표시 줄에서 메시지를 빼는 것(ChatAbilities 의 표시 필터)으로 하므로, 채팅창이 열려 있으면 남은 줄은 모두 그려진 줄이다.
	 */
	@Override
	public GuiMessage cafeteria$messageAt(double mouseX, double mouseY) {
		ChatComponent chat = (ChatComponent) (Object) this;

		if (!chat.isChatFocused()) {
			return null;
		}

		float scale = (float) getScale();
		double x = mouseX / scale - 4.0;

		if (x < -4.0 || x > Mth.floor(cafeteria$innerWidth(getWidth() / getScale()))) {
			return null;
		}

		int lineHeight = getLineHeight();
		int bottom = Mth.floor((Minecraft.getInstance().getWindow().getGuiScaledHeight() - 40) / scale);
		int row = -Mth.floor((mouseY / scale - bottom) / lineHeight) - 1;
		int shown = Math.min(chat.getLinesPerPage(), trimmedMessages.size() - chatScrollbarPos);
		return row >= 0 && row < shown ? trimmedMessages.get(row + chatScrollbarPos).parent() : null;
	}
}
