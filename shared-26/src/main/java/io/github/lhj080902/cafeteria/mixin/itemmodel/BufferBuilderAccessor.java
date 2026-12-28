package io.github.lhj080902.cafeteria.mixin.itemmodel;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** 꼭짓점 여러 개의 자리를 한 번에 얻는 데 쓴다 (ItemModelWriter). 바닐라의 beginVertex 를 여러 번 부른 것과 같은 상태로 만든다. */
@Mixin(BufferBuilder.class)
public interface BufferBuilderAccessor {
	@Accessor("buffer")
	ByteBufferBuilder cafeteria$buffer();

	@Accessor("entityFormat")
	boolean cafeteria$entityFormat();

	@Accessor("vertexSize")
	int cafeteria$vertexSize();

	@Accessor("vertices")
	int cafeteria$vertices();

	@Accessor("vertices")
	void cafeteria$setVertices(int vertices);

	@Accessor("vertexPointer")
	void cafeteria$setVertexPointer(long pointer);

	@Invoker("ensureBuilding")
	void cafeteria$ensureBuilding();

	@Invoker("endLastVertex")
	void cafeteria$endLastVertex();
}
