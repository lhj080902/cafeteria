package io.github.lhj080902.cafeteria.mixin.itemmodel;

import com.mojang.blaze3d.vertex.PoseStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(PoseStack.Pose.class)
public interface PoseAccessor {
	/** 돌리기만 한 자세라 법선의 길이를 다시 맞출 필요가 없는지. */
	@Accessor("trustedNormals")
	boolean cafeteria$trustedNormals();
}
