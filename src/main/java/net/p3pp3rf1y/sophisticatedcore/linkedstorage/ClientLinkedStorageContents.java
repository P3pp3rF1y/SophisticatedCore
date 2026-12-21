package net.p3pp3rf1y.sophisticatedcore.linkedstorage;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.p3pp3rf1y.sophisticatedcore.api.IStorageWrapper;
import net.p3pp3rf1y.sophisticatedcore.common.gui.SortBy;
import net.p3pp3rf1y.sophisticatedcore.inventory.ContainerContents;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

public final class ClientLinkedStorageContents {
	private static final long REQUEST_INTERVAL = 20;
	private static final Map<UUID, Snapshot> SNAPSHOTS = new HashMap<>();
	private static final Map<UUID, CompoundTag> HOST_DESCRIPTORS = new HashMap<>();
	private static final Map<UUID, ClientContents> CONTENTS = new HashMap<>();
	private static final Map<UUID, Long> LAST_REQUEST_TIMES = new HashMap<>();
	private static final Set<UUID> UPDATED_GROUPS = new HashSet<>();
	private static final Set<UUID> UPDATED_SETTINGS = new HashSet<>();
	private static final Map<UUID, Long> PREVIEW_REVISIONS = new HashMap<>();
	private static long previewRevision;

	public static long getPreviewRevision(UUID groupId) {
		return PREVIEW_REVISIONS.getOrDefault(groupId, 0L);
	}

	private static void markPreviewChanged(UUID groupId) {
		PREVIEW_REVISIONS.put(groupId, ++previewRevision);
	}

	private ClientLinkedStorageContents() {
	}

	public static void updateHostDescriptor(UUID groupId, CompoundTag hostDescriptor) {
		if (!hostDescriptor.equals(HOST_DESCRIPTORS.get(groupId))) {
			markPreviewChanged(groupId);
		}
		HOST_DESCRIPTORS.put(groupId, hostDescriptor.copy());
	}

	public static Optional<CompoundTag> getHostDescriptor(UUID groupId) {
		return Optional.ofNullable(HOST_DESCRIPTORS.get(groupId)).map(CompoundTag::copy);
	}

	public static Optional<IStorageWrapper> resolveHost(UUID groupId, ILinkedStorageContents contents) {
		CompoundTag descriptor = HOST_DESCRIPTORS.get(groupId);
		if (descriptor == null) {
			return Optional.empty();
		}
		Optional<String> factoryName = descriptor.getString(LinkedStorageHostDescriptor.FACTORY_ID_TAG);
		Optional<CompoundTag> carrier = descriptor.getCompound(LinkedStorageHostDescriptor.VIRTUAL_CARRIER_TAG);
		if (factoryName.isEmpty() || carrier.isEmpty()) {
			return Optional.empty();
		}
		Identifier factoryId = Identifier.tryParse(factoryName.get());
		if (factoryId == null) {
			return Optional.empty();
		}
		return LinkedStorageHostFactories.get(factoryId).map(factory -> factory.create(contents, carrier.get().copy()))
				.filter(IStorageWrapper.class::isInstance).map(IStorageWrapper.class::cast);
	}

	public static Optional<ILinkedStorageContents> getContents(UUID groupId) {
		if (!SNAPSHOTS.containsKey(groupId)) {
			return Optional.empty();
		}
		return Optional.of(CONTENTS.computeIfAbsent(groupId, ClientContents::new));
	}

	public static Optional<IStorageWrapper> resolvePreviewHost(UUID groupId) {
		return getValidatedPreviewSource(groupId).flatMap(source -> resolveHost(groupId, new ClientContents(groupId, true)));
	}

	public static Optional<Set<Item>> getPreviewUpgradeItems(UUID groupId) {
		return getValidatedPreviewSource(groupId).map(source -> source.contents().upgrades().stacks().stream().filter(stack -> !stack.isEmpty())
				.map(ItemStack::getItem).collect(Collectors.toUnmodifiableSet()));
	}

	private static Optional<ClientContents> getValidatedPreviewSource(UUID groupId) {
		CompoundTag descriptor = HOST_DESCRIPTORS.get(groupId);
		if (!SNAPSHOTS.containsKey(groupId) || descriptor == null) {
			return Optional.empty();
		}
		Identifier factoryId = descriptor.getString(LinkedStorageHostDescriptor.FACTORY_ID_TAG).map(Identifier::tryParse).orElse(null);
		Optional<CompoundTag> carrier = descriptor.getCompound(LinkedStorageHostDescriptor.VIRTUAL_CARRIER_TAG);
		if (factoryId == null || carrier.isEmpty()) {
			return Optional.empty();
		}
		ClientContents source = new ClientContents(groupId, true, false);
		if (!LinkedStorageHostFactories.isValidPreview(factoryId, source, carrier.get().copy())) {
			return Optional.empty();
		}
		return Optional.of(source);
	}

	public static void updateContents(UUID groupId, long revision, ContainerContents contents, Component groupName, int inventorySlots, int upgradeSlots,
			int columnsTaken) {
		updateContents(groupId, revision, contents, groupName, inventorySlots, upgradeSlots, columnsTaken, SortBy.NAME);
	}

	public static void updateContents(UUID groupId, long revision, ContainerContents contents, Component groupName, int inventorySlots, int upgradeSlots,
			int columnsTaken, SortBy sortBy) {
		Snapshot previous = SNAPSHOTS.get(groupId);
		ClientContents current = CONTENTS.get(groupId);
		boolean metadataChanged = previous == null || !previous.groupName().equals(groupName) || previous.inventorySlots() != inventorySlots
				|| previous.upgradeSlots() != upgradeSlots || previous.columnsTaken() != columnsTaken || previous.sortBy() != sortBy
				|| previous.revision() != revision;
		ContainerContents effectiveContents = current == null ? previous == null ? null : previous.contents() : current.contents;
		if (metadataChanged || effectiveContents == null || !effectiveContents.matches(contents)) {
			markPreviewChanged(groupId);
		}
		Snapshot snapshot = new Snapshot(contents.copy(), revision, groupName, inventorySlots, upgradeSlots, columnsTaken, sortBy);
		SNAPSHOTS.put(groupId, snapshot);
		if (current != null) {
			current.update(snapshot);
		}
		UPDATED_GROUPS.add(groupId);
	}

	public static void updateSettings(UUID groupId, ContainerContents.SettingsData settings) {
		Snapshot snapshot = SNAPSHOTS.get(groupId);
		if (snapshot == null) {
			return;
		}
		ContainerContents contents = snapshot.contents().copy();
		ContainerContents updatedContents = new ContainerContents(contents.inventory(), contents.partitioner(), contents.upgrades(), settings.copy(),
				contents.tank());
		ClientContents clientContents = CONTENTS.get(groupId);
		if (!(clientContents == null ? snapshot.contents() : clientContents.contents).matches(updatedContents)) {
			markPreviewChanged(groupId);
		}
		Snapshot updated = new Snapshot(updatedContents, snapshot.revision(), snapshot.groupName(), snapshot.inventorySlots(), snapshot.upgradeSlots(),
				snapshot.columnsTaken(), snapshot.sortBy());
		SNAPSHOTS.put(groupId, updated);
		if (clientContents != null) {
			clientContents.update(updated);
		}
		UPDATED_SETTINGS.add(groupId);
	}

	public static Optional<Component> getGroupName(UUID groupId) {
		return Optional.ofNullable(SNAPSHOTS.get(groupId)).map(Snapshot::groupName);
	}

	public static Optional<Long> getRevision(UUID groupId) {
		return Optional.ofNullable(SNAPSHOTS.get(groupId)).map(Snapshot::revision);
	}

	public static Optional<Integer> getInventorySlots(UUID groupId) {
		return Optional.ofNullable(SNAPSHOTS.get(groupId)).map(Snapshot::inventorySlots);
	}

	public static Optional<Integer> getUpgradeSlots(UUID groupId) {
		return Optional.ofNullable(SNAPSHOTS.get(groupId)).map(Snapshot::upgradeSlots);
	}

	public static Optional<Integer> getColumnsTaken(UUID groupId) {
		return Optional.ofNullable(SNAPSHOTS.get(groupId)).map(Snapshot::columnsTaken);
	}

	public static boolean shouldRequestSnapshot(UUID groupId, long gameTime) {
		Long lastRequestTime = LAST_REQUEST_TIMES.get(groupId);
		if (lastRequestTime != null && lastRequestTime + REQUEST_INTERVAL >= gameTime) {
			return false;
		}
		LAST_REQUEST_TIMES.put(groupId, gameTime);
		return true;
	}

	public static boolean removeUpdatedGroup(UUID groupId) {
		return UPDATED_GROUPS.remove(groupId);
	}

	public static boolean removeUpdatedSettings(UUID groupId) {
		return UPDATED_SETTINGS.remove(groupId);
	}

	public static void clear() {
		SNAPSHOTS.clear();
		HOST_DESCRIPTORS.clear();
		CONTENTS.clear();
		LAST_REQUEST_TIMES.clear();
		UPDATED_GROUPS.clear();
		UPDATED_SETTINGS.clear();
		PREVIEW_REVISIONS.clear();
		previewRevision++;
	}

	private static final class ClientContents implements ILinkedStorageContents {
		private final UUID groupId;
		private final ContainerContents contents;
		private Snapshot snapshot;
		private final boolean detached;

		private ClientContents(UUID groupId) {
			this(groupId, false);
		}

		private ClientContents(UUID groupId, boolean detached) {
			this(groupId, detached, true);
		}

		private ClientContents(UUID groupId, boolean detached, boolean copyContents) {
			this.groupId = groupId;
			this.detached = detached;
			snapshot = SNAPSHOTS.get(groupId);
			ClientContents current = CONTENTS.get(groupId);
			ContainerContents source = detached && current != null ? current.contents : snapshot.contents();
			contents = copyContents ? source.copy() : source;
		}

		private void update(Snapshot snapshot) {
			contents.reloadFrom(snapshot.contents());
			this.snapshot = snapshot;
		}

		@Override
		public boolean isDetached() {
			return detached;
		}

		@Override
		public UUID groupId() {
			return groupId;
		}

		@Override
		public ContainerContents getContents(UUID storageId) {
			return contents;
		}

		@Override
		public void setContents(UUID storageId, ContainerContents contents) {
			if (detached) {
				this.contents.reloadFrom(contents);
				return;
			}
			updateContents(groupId, snapshot.revision(), contents, snapshot.groupName(), snapshot.inventorySlots(), snapshot.upgradeSlots(),
					snapshot.columnsTaken(), snapshot.sortBy());
		}

		@Override
		public void markChanged() {
			if (!detached) {
				markPreviewChanged(groupId);
			}
		}

		@Override
		public int getColumnsTaken() {
			return snapshot.columnsTaken();
		}

		@Override
		public void setColumnsTaken(int columnsTaken) {
			if (detached) {
				snapshot = new Snapshot(contents, snapshot.revision(), snapshot.groupName(), snapshot.inventorySlots(), snapshot.upgradeSlots(), columnsTaken,
						snapshot.sortBy());
				return;
			}
			updateContents(groupId, snapshot.revision(), contents(), snapshot.groupName(), snapshot.inventorySlots(), snapshot.upgradeSlots(), columnsTaken,
					snapshot.sortBy());
		}

		@Override
		public SortBy getSortBy() {
			return snapshot.sortBy();
		}

		@Override
		public void setSortBy(SortBy sortBy) {
			if (detached) {
				snapshot = new Snapshot(contents, snapshot.revision(), snapshot.groupName(), snapshot.inventorySlots(), snapshot.upgradeSlots(),
						snapshot.columnsTaken(), sortBy);
				return;
			}
			updateContents(groupId, snapshot.revision(), contents, snapshot.groupName(), snapshot.inventorySlots(), snapshot.upgradeSlots(),
					snapshot.columnsTaken(), sortBy);
		}
	}

	private record Snapshot(ContainerContents contents, long revision, Component groupName, int inventorySlots, int upgradeSlots, int columnsTaken,
			SortBy sortBy) {
	}
}
