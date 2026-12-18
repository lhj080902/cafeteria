package io.github.lhj080902.cafeteria.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Local;
import io.github.lhj080902.cafeteria.module.ChatCopyModule;
import io.github.lhj080902.cafeteria.module.InfiniteChatModule;
import io.github.lhj080902.cafeteria.util.ChatLineLookup;
import io.github.lhj080902.cafeteria.util.ChatSearchView;
import net.minecraft.client.GuiMessageTag;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.MessageSignature;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.lhj080902.cafeteria.module.ChatTimeModule;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import io.github.lhj080902.cafeteria.Modules;
import net.minecraft.client.GuiMessage;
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
 *
 * <p>1.20.1 의 채팅창은 메시지 객체(GuiMessage)를 먼저 만들지 않는다. 메시지를 줄바꿈해 표시 줄을 넣고 채팅 기록에도 넣는 일을
 * 비공개 addMessage(내용, 서명, 시각, 태그, 표시 줄만) 하나가 한다. 마지막 인수가 참이면 표시 줄만 넣는다 (1.21.4 의 addMessageToDisplayQueue 와 같은 일).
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

	@Shadow
	private double screenToChatX(double x) {
		throw new AssertionError();
	}

	@Shadow
	private double screenToChatY(double y) {
		throw new AssertionError();
	}

	@Shadow
	private int getMessageLineIndexAt(double chatX, double chatY) {
		throw new AssertionError();
	}

	@Shadow
	private void addMessage(Component content, MessageSignature signature, int addedTime, GuiMessageTag tag, boolean onlyTrim) {
		throw new AssertionError();
	}

	/** 메시지를 표시 줄에만 넣는다 (채팅 기록에는 넣지 않는다). 1.21.4 의 addMessageToDisplayQueue 와 같다. */
	@Unique
	private void cafeteria$addMessageToDisplayQueue(GuiMessage message) {
		addMessage(message.content(), message.signature(), message.addedTime(), message.tag(), true);
	}

	/**
	 * 채팅 시간: 채팅창에 올라가는 메시지 앞에 받은 시각을 붙인다.
	 * 로그 파일에는 원래 내용이 남도록, 로그를 남긴 다음(logChatMessage 뒤)에 바꾼다.
	 * 1.20.1 에는 이때 메시지 객체가 없어서, 그 뒤에 표시 줄과 채팅 기록을 만드는 데 쓰는 내용 인수를 바꾼다.
	 */
	@ModifyVariable(
		method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/GuiMessageTag;)V",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/gui/components/ChatComponent;logChatMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/client/GuiMessageTag;)V",
			shift = At.Shift.AFTER),
		argsOnly = true,
		require = 0)
	private Component cafeteria$addTime(Component content) {
		return Modules.CHAT_TIME.decorate(content);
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
	 * 줄바꿈(비공개 addMessage)과 클릭 범위(getMessageLineIndexAt, handleChatQueueClicked)가 이 값을 쓴다.
	 * 세 메서드 모두 Mth.floor(double) 을 처음 부르는 곳이 이 계산이고, 바로 앞에서 getWidth 와 getScale 을 부른다.
	 */
	@ModifyArg(
		method = {"addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;ILnet/minecraft/client/GuiMessageTag;Z)V", "getMessageLineIndexAt", "handleChatQueueClicked"},
		at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;floor(D)I", ordinal = 0),
		require = 0)
	private double cafeteria$exactInnerWidth(double value) {
		return cafeteria$plainWidth > 0 && cafeteria$plainScale > 0.0 ? cafeteria$plainWidth / cafeteria$plainScale : value;
	}

	/** 채팅 배율: 채팅 배경의 폭도 같은 이유로 배율을 곱하기 전의 값으로 구한다 (render 는 float 로 계산한다). */
	@ModifyArg(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;ceil(F)I", ordinal = 0), require = 0)
	private float cafeteria$exactBackgroundWidth(float value) {
		return cafeteria$plainWidth > 0 && cafeteria$plainScale > 0.0 ? (float) cafeteria$plainWidth / (float) cafeteria$plainScale : value;
	}

	/**
	 * 무한 채팅: 화면에 보이는 줄(줄바꿈된 줄 단위)의 보관 한도 100줄을 늘린다.
	 * 채팅 검색 중에는 결과(최대 1000건)가 잘리지 않게 무한 채팅이 꺼져 있어도 무한 채팅과 같은 한도를 쓴다.
	 */
	@ModifyExpressionValue(method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;ILnet/minecraft/client/GuiMessageTag;Z)V", at = @At(value = "CONSTANT", args = "intValue=100", ordinal = 0), require = 0)
	private int cafeteria$moreDisplayedLines(int limit) {
		return Modules.CHAT_SEARCH.filtering() ? InfiniteChatModule.LIMIT : Modules.INFINITE_CHAT.limit(limit);
	}

	/**
	 * 무한 채팅: 메시지 원본의 보관 한도 100개를 늘린다 (창 크기를 바꿀 때 이 목록으로 다시 줄바꿈한다).
	 * 1.20.1 은 같은 메서드 안에서 표시 줄의 한도(첫째 100) 다음에 채팅 기록의 한도(둘째 100)를 본다.
	 */
	@ModifyExpressionValue(method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;ILnet/minecraft/client/GuiMessageTag;Z)V", at = @At(value = "CONSTANT", args = "intValue=100", ordinal = 1), require = 0)
	private int cafeteria$moreStoredMessages(int limit) {
		return Modules.INFINITE_CHAT.limit(limit);
	}

	/**
	 * 채팅 애니메이션: 화면에 새 줄이 들어간 시각을 적어 둔다.
	 * 채팅을 위로 올려 보는 중이면 바닐라가 보던 줄을 그대로 두므로(한 줄 더 올림) 밀어 올리지 않는다. 밀면 다른 사람이 채팅할 때마다 위아래로 흔들린다.
	 * 채팅 검색이 표시 줄을 다시 만드는 동안(검색 결과를 보일 때, 검색을 풀고 되돌릴 때) 넣는 줄은 새 채팅이 아니므로 밀어 올리지 않는다.
	 */
	@Inject(method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;ILnet/minecraft/client/GuiMessageTag;Z)V", at = @At("HEAD"), require = 0)
	private void cafeteria$animateNewLine(Component content, MessageSignature signature, int addedTime, GuiMessageTag tag, boolean onlyTrim, CallbackInfo ci) {
		if (chatScrollbarPos == 0 && !cafeteria$refreshing) {
			Modules.CHAT_ANIMATION.onMessage();
		}
	}

	/**
	 * 채팅 검색: 채팅창에 들어온 메시지(시간을 붙인 뒤, 채팅 기록에 들어가는 것과 같은 내용)를 검색 기록에 넣는다.
	 * 검색 중이면 검색어와 맞는 메시지만 맞는 부분을 강조해서 보이고, 맞지 않는 메시지는 표시 줄에 넣지 않는다 (채팅 기록에는 그대로 들어간다).
	 * 1.20.1 은 표시 줄과 채팅 기록을 한 번에 넣으므로, 검색 중에는 표시 줄만 넣게 부르고 (마지막 인수 참) 채팅 기록에는 원래 메시지를 따로 넣는다.
	 */
	@WrapOperation(
		method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/GuiMessageTag;)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;ILnet/minecraft/client/GuiMessageTag;Z)V"),
		require = 0)
	private void cafeteria$searchNewMessage(ChatComponent chat, Component content, MessageSignature signature, int addedTime, GuiMessageTag tag, boolean onlyTrim,
		Operation<Void> original) {
		GuiMessage message = new GuiMessage(addedTime, content, signature, tag);
		GuiMessage shown = Modules.CHAT_SEARCH.record(message);

		if (shown == message) {
			original.call(chat, content, signature, addedTime, tag, onlyTrim);
			return;
		}

		if (shown != null) {
			original.call(chat, shown.content(), shown.signature(), shown.addedTime(), shown.tag(), true);
		}

		cafeteria$addMessageToQueue(message);
	}

	/** 메시지를 채팅 기록에만 넣는다. 한도는 바닐라가 채팅 기록에 쓰는 것과 같다 (무한 채팅이면 늘어난다). 1.21.4 의 addMessageToQueue 와 같다. */
	@Unique
	private void cafeteria$addMessageToQueue(GuiMessage message) {
		allMessages.add(0, message);
		int limit = Modules.INFINITE_CHAT.limit(100);

		while (allMessages.size() > limit) {
			allMessages.remove(allMessages.size() - 1);
		}
	}

	/**
	 * 채팅 검색: 바닐라가 표시 줄을 다시 만들 때(배율·창 크기 변경, 서버의 메시지 삭제) 검색 중이면 채팅 기록 대신 검색 결과로 채운다.
	 * 그러면 검색 전에 남겨 둔 줄은 더 이상 맞지 않으므로, 검색을 풀 때 처음부터 다시 만들게 적어 둔다.
	 */
	@WrapMethod(method = "refreshTrimmedMessage", require = 0)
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
	 * 그때 위의 refreshTrimmedMessage 감싸기가 이미 결과로 채웠으면 다시 하지 않는다 (만들 때마다 검색 기록 전체를 훑는다).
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

	/** 표시 줄을 지금 검색 결과로 다시 만든다. 결과는 바닐라 줄바꿈을 그대로 거치므로 시간·들여쓰기·채팅 복사가 그대로 붙는다. */
	@Override
	public void cafeteria$showSearchResults() {
		// 지금 검색 기록으로 만들므로 지운 메시지도 이미 빠진다.
		cafeteria$resultsOutdated = false;
		cafeteria$refreshing = true;

		try {
			trimmedMessages.clear();
			// 줄을 넣을 때 위로 올려 보던 자리만큼 따라 올라가지 않게 맨 아래에서 시작한다.
			((ChatComponent) (Object) this).resetChatScroll();

			for (GuiMessage message : Modules.CHAT_SEARCH.results()) {
				cafeteria$addMessageToDisplayQueue(message);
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
				cafeteria$addMessageToDisplayQueue(allMessages.get(i));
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

	/** 채팅 검색칸의 기본 자리를 채팅창 배치로 구할 때 쓴다 (26.x 와 같은 연결. 1.x 의 getScale 은 public 이라 그것을 그대로 부른다). */
	@Override
	public double cafeteria$scale() {
		return ((ChatComponent) (Object) this).getScale();
	}

	/** 채팅 애니메이션: 새 줄이 들어온 직후에는 채팅창 전체를 아래로 내려 그렸다가 끌어올린다. */
	@WrapMethod(method = "render", require = 0)
	private void cafeteria$slideChat(GuiGraphics graphics, int tickCount, int mouseX, int mouseY, Operation<Void> original) {
		ChatComponent chat = (ChatComponent) (Object) this;
		double lineHeight = 9.0 * (Minecraft.getInstance().options.chatLineSpacing().get() + 1.0) * chat.getScale();
		float offset = Modules.CHAT_ANIMATION.offset(lineHeight);

		if (offset <= 0.0F) {
			original.call(graphics, tickCount, mouseX, mouseY);
			return;
		}

		graphics.pose().pushPose();
		graphics.pose().translate(0.0F, offset, 0.0F);

		try {
			original.call(graphics, tickCount, mouseX, mouseY);
		} finally {
			graphics.pose().popPose();
		}
	}

	/**
	 * 채팅 시간을 붙인 긴 메시지의 줄바꿈: 본문만 (폭 - 시간 폭) 으로 줄바꿈하고, 첫 줄 앞에 시간을, 둘째 줄부터는 시간 폭만큼 띄운다.
	 * 그래서 넘어간 줄이 시간 아래가 아니라 본문 첫 글자 아래에서 시작한다.
	 */
	@WrapOperation(
		method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;ILnet/minecraft/client/GuiMessageTag;Z)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ComponentRenderUtils;wrapComponents(Lnet/minecraft/network/chat/FormattedText;ILnet/minecraft/client/gui/Font;)Ljava/util/List;"),
		require = 0)
	private List<FormattedCharSequence> cafeteria$indentWrappedLines(FormattedText text, int width, Font font, Operation<List<FormattedCharSequence>> original) {
		Component[] parts = ChatTimeModule.split(text);

		if (parts == null) {
			return original.call(text, width, font);
		}

		int indent = font.width(parts[0]);

		if (indent <= 0 || indent * 3 > width) {
			return original.call(text, width, font);
		}

		List<FormattedCharSequence> body = original.call(parts[1], width - indent, font);
		List<FormattedCharSequence> lines = new ArrayList<>();
		FormattedCharSequence time = parts[0].getVisualOrderText();
		FormattedCharSequence pad = FormattedCharSequence.forward(" ".repeat(Math.max(1, Math.round(indent / (float) Math.max(1, font.width(" "))))), Style.EMPTY);

		if (body.isEmpty()) {
			lines.add(time);
			return lines;
		}

		for (int i = 0; i < body.size(); i++) {
			lines.add(FormattedCharSequence.composite(i == 0 ? time : pad, body.get(i)));
		}

		return lines;
	}

	/**
	 * 채팅 복사: 줄을 만들 때 그 줄이 어느 메시지의 것인지 적어 둔다 (긴 메시지는 줄 여러 개가 같은 메시지를 가리킨다).
	 * 1.20.1 은 이때 메시지 객체가 없어서 인수로 같은 내용의 메시지를 만든다 (채팅 복사는 메시지의 내용만 쓴다).
	 */
	@ModifyExpressionValue(method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;ILnet/minecraft/client/GuiMessageTag;Z)V", at = @At(value = "NEW", target = "net/minecraft/client/GuiMessage$Line"), require = 0)
	private GuiMessage.Line cafeteria$rememberMessage(GuiMessage.Line line, @Local(argsOnly = true) Component content, @Local(argsOnly = true) MessageSignature signature,
		@Local(argsOnly = true) int addedTime, @Local(argsOnly = true) GuiMessageTag tag) {
		ChatCopyModule.remember(line, new GuiMessage(addedTime, content, signature, tag));
		return line;
	}

	/** 채팅 복사: 화면 좌표의 줄을 바닐라가 클릭을 처리할 때와 같은 계산으로 찾고, 그 줄의 메시지를 돌려준다. */
	@Override
	public GuiMessage cafeteria$messageAt(double mouseX, double mouseY) {
		int index = getMessageLineIndexAt(screenToChatX(mouseX), screenToChatY(mouseY));
		return index >= 0 && index < trimmedMessages.size() ? ChatCopyModule.messageOf(trimmedMessages.get(index)) : null;
	}
}
