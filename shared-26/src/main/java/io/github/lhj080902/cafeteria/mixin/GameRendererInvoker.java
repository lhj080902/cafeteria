package io.github.lhj080902.cafeteria.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * 체력바: 월드를 그릴 때와 같은 화면 흔들림(맞았을 때 기울기, 걸을 때 흔들림)을 투영 행렬에 넣으려고 바닐라 계산을 그대로 부른다.
 * 1.21.4 에서는 Fabric 이 넘겨 준 투영 행렬에 이것이 들어 있었다 (HealthBarRenderer#captureFrame).
 */
@Mixin(GameRenderer.class)
public interface GameRendererInvoker {
	@Invoker("bobHurt")
	void cafeteria$bobHurt(CameraRenderState cameraState, PoseStack poseStack);

	@Invoker("bobView")
	void cafeteria$bobView(CameraRenderState cameraState, PoseStack poseStack);
}
