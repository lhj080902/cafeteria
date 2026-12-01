package io.github.lhj080902.cafeteria.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 빗줄기 한 칸(바닐라의 비공개 레코드)의 위치를 읽는다. 빗줄기 양 줄이기에서 칸마다 그릴지를 위치로 정한다. */
@Mixin(targets = "net.minecraft.client.renderer.WeatherEffectRenderer$ColumnInstance")
public interface WeatherColumnAccessor {
	@Accessor("x")
	int cafeteria$x();

	@Accessor("z")
	int cafeteria$z();
}
