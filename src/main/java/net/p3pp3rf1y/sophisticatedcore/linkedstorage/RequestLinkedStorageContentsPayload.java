package net.p3pp3rf1y.sophisticatedcore.linkedstorage;

import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.p3pp3rf1y.sophisticatedcore.SophisticatedCore;

import java.util.UUID;

public record RequestLinkedStorageContentsPayload(UUID groupId, long knownRevision) implements CustomPacketPayload {
	public static final Type<RequestLinkedStorageContentsPayload> TYPE = new Type<>(SophisticatedCore.getIdentifier("request_linked_storage_contents"));
	public static final StreamCodec<RegistryFriendlyByteBuf, RequestLinkedStorageContentsPayload> STREAM_CODEC = StreamCodec.composite(UUIDUtil.STREAM_CODEC,
			RequestLinkedStorageContentsPayload::groupId, ByteBufCodecs.VAR_LONG, RequestLinkedStorageContentsPayload::knownRevision,
			RequestLinkedStorageContentsPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	public static void handlePayload(RequestLinkedStorageContentsPayload payload, IPayloadContext context) {
		if (!(context.player() instanceof ServerPlayer player)) {
			return;
		}

		ServerLevel level = player.level();
		LinkedStorageGroupManager manager = LinkedStorageGroupsSavedData.get(level).manager();
		Identifier host = manager.getHostDescriptor(payload.groupId).map(LinkedStorageHostDescriptor::factoryId).orElse(null);
		if (host == null || LinkedStorageHostFactories.get(host).isEmpty()) {
			return;
		}
		if (manager.getRevision(payload.groupId) != payload.knownRevision) {
			PacketDistributor.sendToPlayer(player, LinkedStorageContentsPayload.createSnapshot(level, payload.groupId));
		}
	}
}
