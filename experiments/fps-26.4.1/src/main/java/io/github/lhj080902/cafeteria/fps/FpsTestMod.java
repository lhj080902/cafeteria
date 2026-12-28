package io.github.lhj080902.cafeteria.fps;

import com.mojang.brigadier.Command;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 3D 리소스팩 서버에서 프레임을 올리는 시제품. 하는 일은 둘이다:
 * 아이템 모델의 꼭짓점을 빨리 쓰기({@link ItemModelWriter}), Cafeteria 히트박스를 장식과 클릭 상자에 그리지 않기({@link HitboxFilter}).
 * 게임 안에서 /cafefps 로 켜고 끄고, /cafefps test 로 같은 자리에서 앞뒤를 견준다.
 */
public final class FpsTestMod implements ClientModInitializer {
	public static final Logger LOGGER = LoggerFactory.getLogger("Cafeteria FPS");

	@Override
	public void onInitializeClient() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> dispatcher.register(ClientCommands.literal("cafefps")
			.executes(context -> say(context.getSource(), status()))
			.then(ClientCommands.literal("on").executes(context -> {
				setEnabled(true);
				return say(context.getSource(), status());
			}))
			.then(ClientCommands.literal("off").executes(context -> {
				setEnabled(false);
				return say(context.getSource(), status());
			}))
			.then(ClientCommands.literal("test").executes(context -> {
				Comparison.start();
				return Command.SINGLE_SUCCESS;
			}))));
		LOGGER.info("Cafeteria FPS 시제품을 켰습니다 (/cafefps)");
	}

	public static void setEnabled(boolean enabled) {
		ItemModelWriter.setEnabled(enabled);
		HitboxFilter.setEnabled(enabled);
	}

	private static String status() {
		if (!ItemModelWriter.supported()) {
			return "[Cafeteria FPS] 함께 쓰는 Sodium 과 맞지 않아 3D 모델은 원래 방식으로 그립니다.";
		}

		return "[Cafeteria FPS] 지금 " + (ItemModelWriter.enabled() ? "켜짐" : "꺼짐") + " · /cafefps test 앞뒤 재기(24초) · /cafefps on · /cafefps off";
	}

	private static int say(FabricClientCommandSource source, String text) {
		source.sendFeedback(Component.literal(text));
		return Command.SINGLE_SUCCESS;
	}
}
