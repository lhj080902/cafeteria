package io.github.lhj080902.cafeteria.mixin;

import net.minecraft.client.resources.server.ServerPackManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/** 지금 서버가 보낸 팩들 (받는 중인 것과 올라간 것). 비어 있으면 서버가 팩을 보내지 않았다. */
@Mixin(ServerPackManager.class)
public interface ServerPackManagerAccessor {
	@Accessor("packs")
	List<?> cafeteria$packs();
}
