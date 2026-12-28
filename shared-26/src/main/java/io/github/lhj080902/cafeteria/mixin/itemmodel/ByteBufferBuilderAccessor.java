package io.github.lhj080902.cafeteria.mixin.itemmodel;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ByteBufferBuilder.class)
public interface ByteBufferBuilderAccessor {
	/** 버퍼의 지금 주소. 버퍼가 커지면 바뀐다. */
	@Accessor("pointer")
	long cafeteria$pointer();
}
