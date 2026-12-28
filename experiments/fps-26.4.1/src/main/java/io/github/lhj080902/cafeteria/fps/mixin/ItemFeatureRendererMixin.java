package io.github.lhj080902.cafeteria.fps.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.lhj080902.cafeteria.fps.FrameStats;
import io.github.lhj080902.cafeteria.fps.ItemModelWriter;
import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * 아이템 모델을 빨리 쓴다 (ItemModelWriter). 다른 렌더링 모드와 겹쳐 붙지 않으면 바닐라대로 그린다 (require = 0).
 * 둘 가운데 하나만 붙어도 안전하다: 묶음을 감싸는 쪽이 붙지 않으면 받는 쪽은 아무것도 받지 않는다.
 */
@Mixin(ItemFeatureRenderer.class)
public abstract class ItemFeatureRendererMixin extends RenderTypeFeatureRenderer<ItemFeatureRenderer.Submit> {
	@Unique
	private final ItemModelWriter cafeteria$writer = new ItemModelWriter();

	/** 아이템 묶음 하나의 자리를 모두 얻은 뒤에 내용을 한꺼번에 쓴다. 바닐라는 이 함수가 끝난 다음에 버퍼를 읽는다. */
	@WrapMethod(method = "buildGroup(Lnet/minecraft/client/renderer/feature/FeatureFrameContext;Ljava/util/List;)V", require = 0)
	private void cafeteria$writeTogether(FeatureFrameContext context, List<ItemFeatureRenderer.Submit> submits, Operation<Void> original) {
		long start = System.nanoTime();
		cafeteria$writer.begin();

		try {
			original.call(context, submits);
			cafeteria$writer.finish();
		} finally {
			cafeteria$writer.discard();
		}

		int quads = 0;

		for (ItemFeatureRenderer.Submit submit : submits) {
			quads += submit.quads().size();
		}

		FrameStats.addItems(System.nanoTime() - start, quads);
	}

	@Inject(method = "prepareMainSubmit", at = @At("HEAD"), cancellable = true, require = 0)
	private void cafeteria$submit(ItemFeatureRenderer.Submit submit, CallbackInfo ci) {
		if (cafeteria$writer.submit(submit, this::getVertexBuilder)) {
			ci.cancel();
		}
	}
}
