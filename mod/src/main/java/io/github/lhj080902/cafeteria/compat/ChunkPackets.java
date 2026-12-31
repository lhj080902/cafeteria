package io.github.lhj080902.cafeteria.compat;

import io.netty.buffer.Unpooled;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundForgetLevelChunkPacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.storage.RegionFile;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import net.minecraft.world.level.levelgen.Heightmap;

import java.io.IOException;
import java.nio.file.Path;

/** 청크 패킷과, 그것을 저장하는 파일 (1.21.4). 청크 기억(chunkmemory)이 쓴다. */
public final class ChunkPackets {
	/** 바닐라의 성능 기록(JFR)에만 쓰이는 이름표. */
	private static final RegionStorageInfo INFO = new RegionStorageInfo("cafeteria", ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath("cafeteria", "chunks")), "chunk");

	private ChunkPackets() {
	}

	public static int x(ClientboundLevelChunkWithLightPacket packet) {
		return packet.getX();
	}

	public static int z(ClientboundLevelChunkWithLightPacket packet) {
		return packet.getZ();
	}

	/** 땅의 높이. 서버가 보낸 그대로, long 하나에 열 몇 개를 담은 모양이다. 없으면 빈 배열. */
	public static long[] heights(ClientboundLevelChunkWithLightPacket packet) {
		return packet.getChunkData().getHeightmaps().getLongArray(Heightmap.Types.MOTION_BLOCKING.getSerializationKey());
	}

	/** 블록과 바이옴의 내용. 상자의 이름 같은 것과 조명은 들어 있지 않다. */
	public static byte[] blocks(ClientboundLevelChunkWithLightPacket packet) {
		return bytes(packet.getChunkData().getReadBuffer());
	}

	/** 패킷의 내용 전체를 바이트로 (서버가 보낸 모양). */
	public static byte[] encode(ClientPacketListener listener, ClientboundLevelChunkWithLightPacket packet) {
		RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), listener.registryAccess());
		ClientboundLevelChunkWithLightPacket.STREAM_CODEC.encode(buffer, packet);
		return bytes(buffer);
	}

	/** encode 를 되돌린다. */
	public static ClientboundLevelChunkWithLightPacket decode(ClientPacketListener listener, byte[] payload) {
		return ClientboundLevelChunkWithLightPacket.STREAM_CODEC.decode(new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(payload), listener.registryAccess()));
	}

	/** 서버가 "이 청크를 치우라"고 한 것처럼 치운다. */
	public static void forget(ClientPacketListener listener, int x, int z) {
		listener.handleForgetLevelChunk(new ClientboundForgetLevelChunkPacket(new ChunkPos(x, z)));
	}

	/** 저장한 패킷을 다시 쓸 수 있는지 가르는 값. 블록이나 바이옴의 번호, 월드의 높이가 달라지면 이 값도 달라진다. */
	public static String fingerprint(ClientLevel level) {
		StringBuilder text = new StringBuilder();
		text.append(Block.BLOCK_STATE_REGISTRY.size()).append(' ').append(BuiltInRegistries.BLOCK_ENTITY_TYPE.size());
		text.append(' ').append(level.dimensionType().minY()).append(' ').append(level.dimensionType().height());
		Registry<Biome> biomes = level.registryAccess().lookupOrThrow(Registries.BIOME);

		for (Biome biome : biomes) {
			text.append(' ').append(biomes.getKey(biome));
		}

		return SharedConstants.getCurrentVersion().getName() + "-" + Integer.toHexString(text.toString().hashCode());
	}

	public static String dimension(ClientLevel level) {
		return level.dimension().location().toString();
	}

	/** 지금 있는 서버의 주소. 청크를 저장해 두지 않는 곳(싱글 월드, LAN, Realms)이면 null. */
	public static String server(Minecraft minecraft) {
		ServerData server = minecraft.getCurrentServer();
		return server == null || server.isLan() || server.isRealm() ? null : server.ip;
	}

	/** 바닐라의 청크 저장 파일을 연다. 없으면 만든다. folder 는 파일이 있는 폴더다. */
	public static RegionFile open(Path file, Path folder) throws IOException {
		return new RegionFile(INFO, file, folder, false);
	}

	private static byte[] bytes(FriendlyByteBuf buffer) {
		byte[] bytes = new byte[buffer.readableBytes()];
		buffer.readBytes(bytes);
		return bytes;
	}
}
