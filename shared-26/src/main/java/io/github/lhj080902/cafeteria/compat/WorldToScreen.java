package io.github.lhj080902.cafeteria.compat;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.lhj080902.cafeteria.mixin.GameRendererInvoker;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.state.OptionsRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityAttachment;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * 월드의 지점을 화면 좌표로 옮긴다 (26.3, 26.4). 월드를 그린 프레임의 행렬을 받아 두었다가 HUD 단계에서 쓴다 (체력바의 머리 위 지점).
 * 틱과 프레임은 모두 렌더 스레드에서 돌기 때문에 여기 있는 상태는 그 스레드에서만 읽고 쓴다.
 */
public final class WorldToScreen {
	/** 카메라 앞쪽으로 이보다 가까운 기준점은 그리지 않는다 (바닐라가 월드를 그리기 시작하는 거리). */
	private static final float MIN_DEPTH = 0.05F;
	/** 바닐라 이름표는 부착점에서 이만큼 위에 글자의 위쪽 끝을 둔다. */
	private static final double NAME_TAG_LIFT = 0.5;

	/** 마지막으로 월드를 그린 프레임의 행렬과 카메라 위치. 카메라 위치가 null 이면 아직 받은 적이 없다. */
	private static final Matrix4f POSITION_MATRIX = new Matrix4f();
	private static final Matrix4f PROJECTION_MATRIX = new Matrix4f();
	private static Vec3 cameraPosition;

	private WorldToScreen() {
	}

	/** 화면 좌표(GUI 좌표)로 옮긴 지점. blockPixels 는 그 거리에서 1블록이 차지하는 GUI 픽셀 수, depth 는 카메라 앞쪽으로의 거리. */
	public record Point(float x, float y, float blockPixels, float depth) {
	}

	/** 바닐라가 이 프레임에 엔티티를 그린 보간 값. HUD 층이 받은 DeltaTracker 로 엔티티마다 구한다. */
	public record PartialTicks(DeltaTracker deltaTracker) {
		/** 틱 속도 조절로 멈춘 엔티티는 멈춘 대로 (바닐라가 엔티티를 그릴 때와 같다). */
		public float of(ClientLevel level, Entity entity) {
			return deltaTracker.getGameTimeDeltaPartialTick(!level.tickRateManager().isEntityFrozen(entity));
		}
	}

	/**
	 * 월드 추출이 끝날 때(같은 프레임의 HUD 추출보다 앞) 그 프레임의 행렬과 카메라 위치를 받아 둔다. 화면 흔들림과 줌까지 들어 있는 실제 값이다.
	 * 투영 행렬은 GameRenderer#renderLevel 이 월드를 그릴 때와 같은 순서로 만든다: 카메라의 투영 행렬에 화면 흔들림(맞았을 때 기울기,
	 * 켜져 있으면 걸을 때 흔들림)을 곱하고, 멀미·차원문 왜곡을 더한다. 1.21.4 에서 받던 행렬과 같은 값이라 체력바가 같은 화면 위치에 온다.
	 * 바닐라 projectPointToScreen 은 흔들림이 빠져 있어서 쓰지 않는다.
	 * 행렬 객체는 다음 프레임에 다시 쓰일 수 있어서 값을 복사해 둔다. 카메라 위치(Vec3)는 바뀌지 않는 값이라 그대로 둔다.
	 */
	public static void captureFrame(LevelExtractionContext context) {
		CameraRenderState camera = context.levelState().cameraRenderState;
		PlayerRenderState player = context.levelState().playerRenderState;
		OptionsRenderState options = context.gameRenderer().gameRenderState().optionsRenderState;
		GameRendererInvoker gameRenderer = (GameRendererInvoker) context.gameRenderer();
		Matrix4f projection = new Matrix4f(camera.projectionMatrix);
		PoseStack bobStack = new PoseStack();
		gameRenderer.cafeteria$bobHurt(camera, bobStack);

		if (options.bobView) {
			gameRenderer.cafeteria$bobView(camera, bobStack);
		}

		projection.mul(bobStack.last().pose());
		float spinningEffectIntensity = Math.max(player.portalEffectIntensity, player.nauseaEffectIntensity) * (options.screenEffectScale * options.screenEffectScale);

		if (spinningEffectIntensity > 0.0F) {
			float skew = 5.0F / (spinningEffectIntensity * spinningEffectIntensity + 5.0F) - spinningEffectIntensity * 0.04F;
			skew *= skew;
			Vector3f axis = new Vector3f(0.0F, Mth.SQRT_OF_TWO / 2.0F, Mth.SQRT_OF_TWO / 2.0F);
			float angle = player.spinningEffectAngle * (float) (Math.PI / 180.0);
			projection.rotate(angle, axis);
			projection.scale(1.0F / skew, 1.0F, 1.0F);
			projection.rotate(-angle, axis);
		}

		POSITION_MATRIX.set(camera.viewRotationMatrix);
		PROJECTION_MATRIX.set(projection);
		cameraPosition = camera.pos;
	}

	/** 행렬을 받은 적이 있는지. 받기 전에는 project 를 부르지 않는다. */
	public static boolean ready() {
		return cameraPosition != null;
	}

	/** 지금 카메라의 위치 (시야 판정의 눈). 카메라가 아직 준비되지 않았으면 null. */
	public static Vec3 eye() {
		Camera camera = Minecraft.getInstance().gameRenderer.mainCamera();
		return camera.isInitialized() ? camera.position() : null;
	}

	/** 바닐라 이름표의 글자 위쪽 끝보다 lift 블록 위인 지점. */
	public static Vec3 anchor(LivingEntity entity, float partialTick, double lift) {
		Vec3 attachment = entity.getAttachments().getNullable(EntityAttachment.NAME_TAG, 0, entity.getYRot(partialTick));

		if (attachment == null) {
			attachment = new Vec3(0.0, entity.getBbHeight(), 0.0);
		}

		return entity.getPosition(partialTick).add(attachment).add(0.0, NAME_TAG_LIFT + lift, 0.0);
	}

	/** 지점을 받아 둔 프레임의 화면 좌표로 옮긴다. 카메라 뒤에 있거나 카메라에 붙어 있으면 null. */
	public static Point project(Vec3 point, int guiWidth, int guiHeight) {
		Vec3 relative = point.subtract(cameraPosition);
		Vector4f clip = new Vector4f((float) relative.x, (float) relative.y, (float) relative.z, 1.0F).mul(POSITION_MATRIX).mul(PROJECTION_MATRIX);

		// w 는 카메라 앞쪽으로의 거리다. 0 보다 작으면 카메라 뒤인데 그대로 나누면 화면 반대편에 뒤집혀 나오고, 0 이면 나눌 수 없다.
		if (clip.w <= MIN_DEPTH) {
			return null;
		}

		float x = (clip.x / clip.w + 1.0F) / 2.0F * guiWidth;
		float y = (1.0F - clip.y / clip.w) / 2.0F * guiHeight;
		// 그 거리에서 1블록이 차지하는 GUI 픽셀 수. 바닐라 이름표처럼 멀수록 작아지고 줌을 하면 같이 커진다.
		float blockPixels = guiHeight / 2.0F * PROJECTION_MATRIX.m11() / clip.w;
		return new Point(x, y, blockPixels, clip.w);
	}
}
