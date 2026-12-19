package io.github.lhj080902.cafeteria.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Style;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 채팅 검색: 검색칸이 가린 채팅 줄 글자의 마우스 올림 효과(툴팁, 손 모양 커서)를 없앨 때 쓴다 (ChatScreenMixin).
 * 26.3 은 글자를 그리면서 graphics 가 가진 마우스 좌표 아래의 글자 모양을 이 두 값에 적어 두고, 화면을 다 그린 뒤에 툴팁과 커서를 정한다.
 */
@Mixin(GuiGraphicsExtractor.class)
public interface GuiGraphicsExtractorAccessor {
	@Accessor("hoveredTextStyle")
	Style cafeteria$hoveredTextStyle();

	@Accessor("hoveredTextStyle")
	void cafeteria$setHoveredTextStyle(Style style);

	@Accessor("clickableTextStyle")
	Style cafeteria$clickableTextStyle();

	@Accessor("clickableTextStyle")
	void cafeteria$setClickableTextStyle(Style style);
}
