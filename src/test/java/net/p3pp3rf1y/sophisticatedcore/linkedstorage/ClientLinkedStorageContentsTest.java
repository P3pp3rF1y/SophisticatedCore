package net.p3pp3rf1y.sophisticatedcore.linkedstorage;

import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.p3pp3rf1y.sophisticatedcore.api.IStorageWrapper;
import net.p3pp3rf1y.sophisticatedcore.common.gui.SortBy;
import net.p3pp3rf1y.sophisticatedcore.inventory.ContainerContents;
import net.p3pp3rf1y.sophisticatedcore.settings.main.Context;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiPredicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

class ClientLinkedStorageContentsTest {
	@Test
	void resolvePreviewHostCopiesPredictedContents() {
		UUID group = UUID.randomUUID();
		ContainerContents source = new ContainerContents();
		source.inventory().resize(1);
		source.inventory().stacks().set(0, new ItemStack(Items.STICK, 5));
		ClientLinkedStorageContents.updateContents(group, 1, source, Component.literal("Group"), 27, 2, 0);
		ILinkedStorageContents live = ClientLinkedStorageContents.getContents(group).orElseThrow();
		live.contents().inventory().stacks().set(0, new ItemStack(Items.STICK, 6));
		live.markChanged();
		try (PreviewFactory fixture = new PreviewFactory(group)) {
			IStorageWrapper resolved = ClientLinkedStorageContents.resolvePreviewHost(group).orElseThrow();

			assertSame(fixture.host, resolved);
			assertEquals(6, fixture.binding.get().contents().inventory().stacks().getFirst().getCount());
			assertTrue(fixture.binding.get().isDetached());
		}
	}

	@Test
	void resolvePreviewHostKeepsLocalContentsAndMetadataChangesIsolated() {
		UUID group = UUID.randomUUID();
		ContainerContents source = new ContainerContents();
		source.inventory().resize(1);
		source.inventory().stacks().set(0, new ItemStack(Items.STICK, 6));
		ClientLinkedStorageContents.updateContents(group, 1, source, Component.literal("Group"), 27, 2, 0);
		ILinkedStorageContents live = ClientLinkedStorageContents.getContents(group).orElseThrow();
		try (PreviewFactory fixture = new PreviewFactory(group)) {
			ClientLinkedStorageContents.resolvePreviewHost(group).orElseThrow();
			ILinkedStorageContents detached = fixture.binding.get();
			long revision = ClientLinkedStorageContents.getPreviewRevision(group);

			detached.contents().inventory().stacks().set(0, new ItemStack(Items.STICK, 7));
			detached.setColumnsTaken(1);
			detached.setSortBy(SortBy.COUNT);
			detached.markChanged();

			assertEquals(6, live.contents().inventory().stacks().getFirst().getCount());
			assertEquals(1, detached.getColumnsTaken());
			assertEquals(SortBy.COUNT, detached.getSortBy());
			assertEquals(0, live.getColumnsTaken());
			assertEquals(SortBy.NAME, live.getSortBy());
			assertEquals(revision, ClientLinkedStorageContents.getPreviewRevision(group));
			assertEquals(1, ClientLinkedStorageContents.getRevision(group).orElseThrow());
		}
	}

	@Test
	void getPreviewRevisionRemainsUnchangedForIdenticalContents() {
		UUID group = UUID.randomUUID();
		ContainerContents source = new ContainerContents();
		ClientLinkedStorageContents.updateContents(group, 1, source, Component.literal("Group"), 27, 2, 0);
		long revision = ClientLinkedStorageContents.getPreviewRevision(group);

		ClientLinkedStorageContents.updateContents(group, 1, source.copy(), Component.literal("Group"), 27, 2, 0);

		assertEquals(revision, ClientLinkedStorageContents.getPreviewRevision(group));
		assertEquals(1, ClientLinkedStorageContents.getRevision(group).orElseThrow());
	}

	@Test
	void getPreviewRevisionChangesForUpdatedSettings() {
		UUID group = UUID.randomUUID();
		ClientLinkedStorageContents.updateContents(group, 1, new ContainerContents(), Component.literal("Group"), 27, 2, 0);
		long revision = ClientLinkedStorageContents.getPreviewRevision(group);
		ContainerContents.SettingsData settings = new ContainerContents.SettingsData();
		settings.setMainSettingsContext(Context.CONTAINER);

		ClientLinkedStorageContents.updateSettings(group, settings);

		assertTrue(ClientLinkedStorageContents.getPreviewRevision(group) > revision);
		assertEquals(1, ClientLinkedStorageContents.getRevision(group).orElseThrow());
	}

	@Test
	void updateSettingsInvalidatesDetachedPreviewsWhenAnIdenticalSettingsReplyCorrectsPredictedInventory() {
		UUID group = UUID.randomUUID();
		ContainerContents source = new ContainerContents();
		source.inventory().resize(1);
		source.inventory().stacks().set(0, new ItemStack(Items.STICK, 5));
		ClientLinkedStorageContents.updateContents(group, 1, source, Component.literal("Group"), 27, 2, 0);
		ILinkedStorageContents live = ClientLinkedStorageContents.getContents(group).orElseThrow();
		live.contents().inventory().stacks().set(0, new ItemStack(Items.STICK, 6));
		live.markChanged();
		try (PreviewFactory fixture = new PreviewFactory(group)) {
			ClientLinkedStorageContents.resolvePreviewHost(group).orElseThrow();
			ILinkedStorageContents detached = fixture.binding.get();
			long revision = ClientLinkedStorageContents.getPreviewRevision(group);

			ClientLinkedStorageContents.updateSettings(group, source.settings().copy());

			assertTrue(ClientLinkedStorageContents.getPreviewRevision(group) > revision);
			assertEquals(6, detached.contents().inventory().stacks().getFirst().getCount());
			assertEquals(5, live.contents().inventory().stacks().getFirst().getCount());
			assertEquals(1, ClientLinkedStorageContents.getRevision(group).orElseThrow());
		}
	}

	@Test
	void resolvePreviewHostPropagatesUnexpectedFactoryFailures() {
		UUID group = UUID.randomUUID();
		ClientLinkedStorageContents.updateContents(group, 1, new ContainerContents(), Component.literal("Group"), 27, 2, 0);
		IllegalStateException failure = new IllegalStateException("Factory failed");
		try (PreviewFactory ignored = new PreviewFactory(group, (contents, carrier) -> {
			throw failure;
		}, (contents, carrier) -> true)) {

			IllegalStateException actual = assertThrows(IllegalStateException.class, () -> ClientLinkedStorageContents.resolvePreviewHost(group));

			assertSame(failure, actual);
		}
	}

	@Test
	void resolvePreviewHostPropagatesUnexpectedValidatorFailures() {
		UUID group = UUID.randomUUID();
		ClientLinkedStorageContents.updateContents(group, 1, new ContainerContents(), Component.literal("Group"), 27, 2, 0);
		IllegalStateException failure = new IllegalStateException("Validator failed");
		ILinkedStorageVirtualHost host = mock(ILinkedStorageVirtualHost.class, withSettings().extraInterfaces(IStorageWrapper.class));
		try (PreviewFactory ignored = new PreviewFactory(group, (contents, carrier) -> host, (contents, carrier) -> {
			throw failure;
		})) {

			IllegalStateException actual = assertThrows(IllegalStateException.class, () -> ClientLinkedStorageContents.resolvePreviewHost(group));

			assertSame(failure, actual);
		}
	}
	@BeforeAll
	static void setup() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		Items.STICK.builtInRegistryHolder().bindComponents(DataComponentMap.builder().set(DataComponents.MAX_STACK_SIZE, 64).build());
		Items.DIAMOND.builtInRegistryHolder().bindComponents(DataComponentMap.builder().set(DataComponents.MAX_STACK_SIZE, 64).build());
	}

	@AfterEach
	void clearSnapshots() {
		ClientLinkedStorageContents.clear();
	}

	@Test
	void updateHostDescriptorCopiesCarrierAndRetainsItAcrossContentsAndSettingsUpdates() {
		UUID groupId = UUID.randomUUID();
		CompoundTag descriptor = new CompoundTag();
		descriptor.putString(LinkedStorageHostDescriptor.FACTORY_ID_TAG, "sophisticatedstorage:storage");

		ClientLinkedStorageContents.updateHostDescriptor(groupId, descriptor);
		descriptor.putString(LinkedStorageHostDescriptor.FACTORY_ID_TAG, "changed");
		ClientLinkedStorageContents.updateContents(groupId, 1, new ContainerContents(), Component.literal("Chest"), 54, 3, 0);
		ClientLinkedStorageContents.updateSettings(groupId, new ContainerContents.SettingsData());
		CompoundTag projection = ClientLinkedStorageContents.getHostDescriptor(groupId).orElseThrow();
		projection.putString(LinkedStorageHostDescriptor.FACTORY_ID_TAG, "changed again");

		assertEquals("sophisticatedstorage:storage",
				ClientLinkedStorageContents.getHostDescriptor(groupId).orElseThrow().getString(LinkedStorageHostDescriptor.FACTORY_ID_TAG).orElseThrow());
	}

	@Test
	void clearRemovesHostDescriptors() {
		UUID groupId = UUID.randomUUID();
		ClientLinkedStorageContents.updateHostDescriptor(groupId, new CompoundTag());

		ClientLinkedStorageContents.clear();

		assertTrue(ClientLinkedStorageContents.getHostDescriptor(groupId).isEmpty());
	}

	@Test
	void updateContentsReplacesContents() {
		UUID groupId = UUID.randomUUID();
		ContainerContents currentContents = new ContainerContents();

		ClientLinkedStorageContents.updateContents(groupId, 4L, currentContents, Component.literal("Current linked storage"), 36, 4, 2);

		assertTrue(ClientLinkedStorageContents.getContents(groupId).orElseThrow().contents().inventory().stacks().isEmpty());
		assertEquals("Current linked storage", ClientLinkedStorageContents.getGroupName(groupId).orElseThrow().getString());
		assertEquals(4L, ClientLinkedStorageContents.getRevision(groupId).orElseThrow());
		assertEquals(36, ClientLinkedStorageContents.getInventorySlots(groupId).orElseThrow());
		assertEquals(4, ClientLinkedStorageContents.getUpgradeSlots(groupId).orElseThrow());
		assertEquals(2, ClientLinkedStorageContents.getColumnsTaken(groupId).orElseThrow());
	}

	@Test
	void updateContentsUpdatesExistingContents() {
		UUID groupId = UUID.randomUUID();
		ContainerContents payloadContents = new ContainerContents();
		ClientLinkedStorageContents.updateContents(groupId, 7L, new ContainerContents(), Component.literal("Menu storage"), 27, 3, 0);
		ILinkedStorageContents contents = ClientLinkedStorageContents.getContents(groupId).orElseThrow();
		ClientLinkedStorageContents.updateContents(groupId, 8L, payloadContents, Component.literal("Payload storage"), 45, 5, 3);

		assertSame(contents, ClientLinkedStorageContents.getContents(groupId).orElseThrow());
		assertTrue(contents.contents().inventory().stacks().isEmpty());
		assertEquals(45, ClientLinkedStorageContents.getInventorySlots(groupId).orElseThrow());
	}

	@Test
	void setColumnsTakenPreservesPredictedLiveUpgradeContents() {
		UUID groupId = UUID.randomUUID();
		ContainerContents initial = new ContainerContents();
		initial.upgrades().stacks().add(ItemStack.EMPTY);
		initial.upgrades().stacks().add(ItemStack.EMPTY);
		ClientLinkedStorageContents.updateContents(groupId, 6L, initial, Component.literal("Linked storage"), 27, 2, 0);
		ILinkedStorageContents contents = ClientLinkedStorageContents.getContents(groupId).orElseThrow();
		ContainerContents liveContents = contents.contents();
		liveContents.upgrades().stacks().set(1, new ItemStack(Items.DIAMOND));
		liveContents.inventory().stacks().add(new ItemStack(Items.STICK));

		contents.setColumnsTaken(1);

		assertSame(liveContents, contents.contents());
		assertEquals(2, contents.contents().upgrades().stacks().size());
		assertTrue(contents.contents().upgrades().stacks().get(0).isEmpty());
		assertTrue(contents.contents().upgrades().stacks().get(1).is(Items.DIAMOND));
		assertTrue(contents.contents().inventory().stacks().getFirst().is(Items.STICK));
		assertEquals(1, contents.getColumnsTaken());
		assertEquals(1, ClientLinkedStorageContents.getColumnsTaken(groupId).orElseThrow());
		assertEquals(6L, ClientLinkedStorageContents.getRevision(groupId).orElseThrow());
	}

	@Test
	void settingsUpdatePreservesSnapshotRevisionAndInventory() {
		UUID groupId = UUID.randomUUID();
		ContainerContents initial = new ContainerContents();
		ClientLinkedStorageContents.updateContents(groupId, 7L, initial, Component.literal("Storage"), 27, 3, 2);
		ILinkedStorageContents contents = ClientLinkedStorageContents.getContents(groupId).orElseThrow();
		ClientLinkedStorageContents.removeUpdatedGroup(groupId);

		ContainerContents.SettingsData settings = new ContainerContents.SettingsData();
		settings.setMainSettingsContext(Context.CONTAINER);
		ClientLinkedStorageContents.updateSettings(groupId, settings);
		boolean settingsWereUpdated = ClientLinkedStorageContents.removeUpdatedSettings(groupId);
		boolean groupWasUpdated = ClientLinkedStorageContents.removeUpdatedGroup(groupId);

		assertSame(contents, ClientLinkedStorageContents.getContents(groupId).orElseThrow());
		assertTrue(contents.contents().inventory().stacks().isEmpty());
		assertEquals(Context.CONTAINER, contents.contents().settings().mainSettingsContext());
		assertEquals(7L, ClientLinkedStorageContents.getRevision(groupId).orElseThrow());
		assertEquals(27, ClientLinkedStorageContents.getInventorySlots(groupId).orElseThrow());
		assertEquals(3, ClientLinkedStorageContents.getUpgradeSlots(groupId).orElseThrow());
		assertEquals(2, ClientLinkedStorageContents.getColumnsTaken(groupId).orElseThrow());
		assertTrue(settingsWereUpdated);
		assertFalse(groupWasUpdated);
	}

	private static final class PreviewFactory implements AutoCloseable {
		private final AtomicReference<ILinkedStorageContents> binding = new AtomicReference<>();
		private final ILinkedStorageVirtualHost host = mock(ILinkedStorageVirtualHost.class, withSettings().extraInterfaces(IStorageWrapper.class));
		private final MockedStatic<LinkedStorageHostFactories> factories = mockStatic(LinkedStorageHostFactories.class);

		private PreviewFactory(UUID group) {
			configure(group, (contents, carrier) -> {
				binding.set(contents);
				return host;
			}, (contents, carrier) -> true);
		}

		private PreviewFactory(UUID group, ILinkedStorageHostFactory factory, BiPredicate<ILinkedStorageContents, CompoundTag> validator) {
			configure(group, factory, validator);
		}

		private void configure(UUID group, ILinkedStorageHostFactory factory, BiPredicate<ILinkedStorageContents, CompoundTag> validator) {
			Identifier factoryId = Identifier.parse("sophisticatedcore:test");
			factories.when(() -> LinkedStorageHostFactories.get(factoryId)).thenReturn(Optional.of(factory));
			factories.when(() -> LinkedStorageHostFactories.isValidPreview(eq(factoryId), any(), any()))
					.thenAnswer(invocation -> validator.test(invocation.getArgument(1), invocation.getArgument(2)));
			CompoundTag descriptor = new CompoundTag();
			descriptor.putString(LinkedStorageHostDescriptor.FACTORY_ID_TAG, factoryId.toString());
			descriptor.put(LinkedStorageHostDescriptor.VIRTUAL_CARRIER_TAG, new CompoundTag());
			ClientLinkedStorageContents.updateHostDescriptor(group, descriptor);
		}

		@Override
		public void close() {
			factories.close();
		}
	}
}
