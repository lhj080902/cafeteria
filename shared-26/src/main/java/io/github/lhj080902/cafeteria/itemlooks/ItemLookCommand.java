package io.github.lhj080902.cafeteria.itemlooks;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import io.github.lhj080902.cafeteria.compat.Game;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;

/** 명령어 /cafeteria look set <모습> · reset · info. 손에 든 아이템의 모습을 바꾼다. 서버로는 가지 않는다. */
public final class ItemLookCommand {
	private ItemLookCommand() {
	}

	public static void register(CommandDispatcher<FabricClientCommandSource> dispatcher) {
		dispatcher.register(ClientCommands.literal("cafeteria").then(ClientCommands.literal("look")
			.then(ClientCommands.literal("set").then(ClientCommands.argument("name", StringArgumentType.greedyString())
				.suggests((context, builder) -> {
					String typed = LookCatalog.typed(builder.getRemaining());
					ItemLooks.names().stream().filter(name -> name.contains(typed)).forEach(builder::suggest);
					return builder.buildFuture();
				})
				.executes(context -> answer(ItemLooks.set(StringArgumentType.getString(context, "name"))))))
			.then(ClientCommands.literal("reset").executes(context -> answer(ItemLooks.reset())))
			.then(ClientCommands.literal("info").executes(context -> answer(ItemLooks.info())))));
	}

	private static int answer(Component message) {
		Game.chatMessage(message);
		return 1;
	}
}
