package net.p3pp3rf1y.sophisticatedcore.controller;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.p3pp3rf1y.sophisticatedcore.api.IStorageWrapper;
import net.p3pp3rf1y.sophisticatedcore.inventory.ITrackedContentsItemHandler;
import net.p3pp3rf1y.sophisticatedcore.inventory.InventoryHandler;
import net.p3pp3rf1y.sophisticatedcore.inventory.ItemStackKey;
import net.p3pp3rf1y.sophisticatedcore.settings.SettingsHandler;
import net.p3pp3rf1y.sophisticatedcore.settings.memory.MemorySettingsCategory;
import net.p3pp3rf1y.sophisticatedcore.upgrades.UpgradeHandler;
import net.p3pp3rf1y.sophisticatedcore.util.WorldHelper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.MockedStatic;

import javax.annotation.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ControllerLinkedStorageLifecycleTest {
	private static final BlockPos FIRST = new BlockPos(1, 0, 0);
	private static final BlockPos SECOND = new BlockPos(0, 0, 1);
	private static final RegistryAccess REGISTRIES = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);

	@BeforeAll
	static void setup() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void onInventoryInputOutputHandlerRefreshRebindsControllerToReplacementHandler() {
		TestController controller = new TestController();
		ServerLevel level = mock(ServerLevel.class);
		controller.setLevel(level);
		controller.loadAdditional(savedGroup(null, FIRST, List.of(FIRST), 1), REGISTRIES);
		IStorageWrapper wrapper = mock(IStorageWrapper.class);
		ITrackedContentsItemHandler originalInventory = mock(ITrackedContentsItemHandler.class);
		ITrackedContentsItemHandler resizedInventory = mock(ITrackedContentsItemHandler.class);
		AtomicReference<ITrackedContentsItemHandler> inventory = new AtomicReference<>(originalInventory);
		IControllableStorage storage = refreshingStorage(level, wrapper);
		when(wrapper.getInventoryForInputOutput()).thenAnswer(invocation -> inventory.get());
		when(originalInventory.getSlots()).thenReturn(1);
		when(resizedInventory.getSlots()).thenReturn(10);
		ItemStack cobblestone = new ItemStack(Items.COBBLESTONE, 10);
		when(resizedInventory.getTrackedStacks()).thenReturn(Set.of(ItemStackKey.of(cobblestone)));
		when(resizedInventory.extractItem(eq(cobblestone), eq(false))).thenReturn(cobblestone);
		AtomicReference<Runnable> refreshListener = new AtomicReference<>();
		doAnswer(invocation -> {
			refreshListener.set(invocation.getArgument(0));
			return null;
		}).when(wrapper).registerOnInventoryInputOutputHandlerRefreshListener(any());
		int originalSlots;
		ItemStack extractedBeforeRefresh;
		ItemStack extractedAfterRefresh;

		try (MockedStatic<WorldHelper> world = mockStatic(WorldHelper.class)) {
			world.when(() -> WorldHelper.getLoadedBlockEntity(level, FIRST, IControllableStorage.class)).thenReturn(Optional.of(storage));
			world.when(() -> WorldHelper.getLoadedBlockEntity(level, BlockPos.ZERO, ControllerBlockEntityBase.class)).thenReturn(Optional.of(controller));

			controller.onLoad();
			originalSlots = controller.getSlots();
			extractedBeforeRefresh = controller.extractItem(cobblestone, false);
			inventory.set(resizedInventory);
			assertNotNull(refreshListener.get());
			refreshListener.get().run();
			extractedAfterRefresh = controller.extractItem(cobblestone, false);
		}

		assertEquals(1, originalSlots);
		assertTrue(extractedBeforeRefresh.isEmpty());
		assertEquals(10, extractedAfterRefresh.getCount());
		assertEquals(10, controller.getSlots());
		verify(wrapper, times(2)).registerOnInventoryInputOutputHandlerRefreshListener(any());
		verify(resizedInventory).registerTrackingListeners(any(), any(), any(), any());
	}

	@ParameterizedTest
	@MethodSource
	void extractItemConservesItemsAcrossStorages(ExtractionCase extraction) {
		TestController controller = new TestController();
		ServerLevel level = mock(ServerLevel.class);
		controller.setLevel(level);
		ItemStack request = new ItemStack(Items.COBBLESTONE, 64);
		List<AtomicInteger> stock = extraction.initialCounts().stream().map(AtomicInteger::new).toList();
		List<BlockPos> positions = List.of(FIRST, SECOND, new BlockPos(-1, 0, 0)).subList(0, stock.size());
		controller.loadAdditional(savedStandaloneStorages(positions), REGISTRIES);

		try (MockedStatic<WorldHelper> world = mockStatic(WorldHelper.class)) {
			for (int i = 0; i < positions.size(); i++) {
				BlockPos pos = positions.get(i);
				IControllableStorage storage = extractionStorage(pos, request, stock.get(i));
				world.when(() -> WorldHelper.getLoadedBlockEntity(level, pos, IControllableStorage.class)).thenReturn(Optional.of(storage));
			}
			controller.onLoad();

			ItemStack extracted = controller.extractItem(request, false);

			assertSame(Items.COBBLESTONE, extracted.getItem());
			assertEquals(extraction.extractedCount(), extracted.getCount());
			assertSame(Items.COBBLESTONE, request.getItem());
			assertEquals(64, request.getCount(), "extraction must not change the request");
			assertEquals(extraction.remainingCounts(), stock.stream().map(AtomicInteger::get).toList());
		}
	}

	private static Stream<ExtractionCase> extractItemConservesItemsAcrossStorages() {
		return Stream.of(new ExtractionCase(List.of(40, 64), 64, List.of(0, 40)), new ExtractionCase(List.of(40, 24), 64, List.of(0, 0)),
				new ExtractionCase(List.of(10, 20), 30, List.of(0, 0)), new ExtractionCase(List.of(16, 24, 40), 64, List.of(0, 0, 16)));
	}

	private record ExtractionCase(List<Integer> initialCounts, int extractedCount, List<Integer> remainingCounts) {
	}

	@Test
	void extractItemSimulatesAcrossStoragesWithoutChangingStockOrRequest() {
		TestController controller = new TestController();
		ServerLevel level = mock(ServerLevel.class);
		controller.setLevel(level);
		ItemStack request = new ItemStack(Items.COBBLESTONE, 64);
		AtomicInteger firstStock = new AtomicInteger(40);
		AtomicInteger secondStock = new AtomicInteger(64);
		IControllableStorage first = extractionStorage(FIRST, request, firstStock);
		IControllableStorage second = extractionStorage(SECOND, request, secondStock);
		controller.loadAdditional(savedStandaloneStorages(List.of(FIRST, SECOND)), REGISTRIES);

		try (MockedStatic<WorldHelper> world = mockStatic(WorldHelper.class)) {
			world.when(() -> WorldHelper.getLoadedBlockEntity(level, FIRST, IControllableStorage.class)).thenReturn(Optional.of(first));
			world.when(() -> WorldHelper.getLoadedBlockEntity(level, SECOND, IControllableStorage.class)).thenReturn(Optional.of(second));
			controller.onLoad();

			ItemStack simulated = controller.extractItem(request, true);

			assertSame(Items.COBBLESTONE, simulated.getItem());
			assertEquals(64, simulated.getCount());
			assertEquals(40, firstStock.get());
			assertEquals(64, secondStock.get());
			assertSame(Items.COBBLESTONE, request.getItem());
			assertEquals(64, request.getCount());
		}
	}

	@Test
	void loadAdditionalRetainsPersistedMemberOrderAcrossRepeatedSaves() {
		TestController controller = new TestController();
		CompoundTag saved = savedGroup(UUID.randomUUID(), SECOND, List.of(FIRST, SECOND), 4);

		controller.loadAdditional(saved, REGISTRIES);
		CompoundTag resaved = controller.getUpdateTag(REGISTRIES);
		controller.loadAdditional(resaved, REGISTRIES);

		assertEquals(saved.get("storageMemberKeys"), resaved.get("storageMemberKeys"));
		assertEquals(List.of(FIRST, SECOND), controller.members(SECOND));
		assertEquals(4, controller.getSlots());
	}

	@Test
	void getStackInSlotPrefersFirstAccessibleGroupMemberWithoutLookingUpLaterMembers() {
		TestController controller = new TestController();
		ServerLevel level = mock(ServerLevel.class);
		controller.setLevel(level);
		UUID group = UUID.randomUUID();
		BlockPos third = new BlockPos(-1, 0, 0);
		controller.loadAdditional(savedGroup(group, FIRST, List.of(FIRST, SECOND, third), 4), REGISTRIES);
		IControllableStorage locked = storage(FIRST, group, 4);
		IControllableStorage accessible = storage(SECOND, group, 4);
		when(accessible.isControllerStorageAccessible()).thenReturn(true);
		ItemStack marker = new ItemStack(Items.DIAMOND);
		when(accessible.getStorageWrapper().getInventoryForInputOutput().getStackInSlot(0)).thenReturn(marker);
		try (MockedStatic<WorldHelper> world = mockStatic(WorldHelper.class)) {
			world.when(() -> WorldHelper.getLoadedBlockEntity(level, FIRST, IControllableStorage.class)).thenReturn(Optional.of(locked));
			world.when(() -> WorldHelper.getLoadedBlockEntity(level, SECOND, IControllableStorage.class)).thenReturn(Optional.of(accessible));

			ItemStack result = controller.getStackInSlot(0);

			assertSame(marker, result);
			world.verify(() -> WorldHelper.getLoadedBlockEntity(level, third, IControllableStorage.class), never());
		}
	}

	@Test
	void refreshAfterInvalidSlotsMarksControllerChangedOnlyOnce() {
		TestController controller = new TestController();
		ServerLevel level = mock(ServerLevel.class);
		controller.setLevel(level);
		List<BlockPos> positions = List.of(FIRST, SECOND, new BlockPos(-1, 0, 0), new BlockPos(0, 0, -1));
		int slotsAfterRefresh;

		try (MockedStatic<WorldHelper> world = mockStatic(WorldHelper.class)) {
			for (BlockPos pos : positions) {
				IControllableStorage storage = storage(pos, null, 4);
				when(storage.canBeConnected()).thenReturn(true);
				when(storage.hasStorageData()).thenReturn(true);
				world.when(() -> WorldHelper.getLoadedBlockEntity(level, pos, IControllerBoundable.class)).thenReturn(Optional.of(storage));
				world.when(() -> WorldHelper.getLoadedBlockEntity(level, pos, IControllableStorage.class)).thenReturn(Optional.of(storage));
				world.when(() -> WorldHelper.isChunkLoaded(level, pos)).thenReturn(true);
				controller.addStorage(pos);
				ITrackedContentsItemHandler inventory = storage.getStorageWrapper().getInventoryForInputOutput();
				when(inventory.getSlots()).thenReturn(1);
			}
			clearInvocations(level);

			when(level.getGameTime()).thenReturn(100L);
			controller.getStackInSlot(3);
			when(level.getGameTime()).thenReturn(200L);
			controller.getStackInSlot(3);
			slotsAfterRefresh = controller.getSlots();
		}

		assertEquals(positions.size(), slotsAfterRefresh);
		verify(level, times(1)).blockEntityChanged(BlockPos.ZERO);
	}

	@Test
	void getStackInSlotUsesFirstLoadedGroupMemberWhenAllLoadedMembersAreLocked() {
		TestController controller = new TestController();
		ServerLevel level = mock(ServerLevel.class);
		controller.setLevel(level);
		UUID group = UUID.randomUUID();
		BlockPos third = new BlockPos(-1, 0, 0);
		controller.loadAdditional(savedGroup(group, FIRST, List.of(FIRST, SECOND, third), 4), REGISTRIES);
		IControllableStorage firstLoaded = storage(SECOND, group, 4);
		IControllableStorage lastLoaded = storage(third, group, 4);
		ItemStack marker = new ItemStack(Items.DIAMOND);
		when(firstLoaded.getStorageWrapper().getInventoryForInputOutput().getStackInSlot(0)).thenReturn(marker);
		try (MockedStatic<WorldHelper> world = mockStatic(WorldHelper.class)) {
			world.when(() -> WorldHelper.getLoadedBlockEntity(level, SECOND, IControllableStorage.class)).thenReturn(Optional.of(firstLoaded));
			world.when(() -> WorldHelper.getLoadedBlockEntity(level, third, IControllableStorage.class)).thenReturn(Optional.of(lastLoaded));

			ItemStack result = controller.getStackInSlot(0);

			assertSame(marker, result);
		}
	}

	@Test
	void getStorageMemberPositionsIncludesOnlyThisControllersConnectedLinkedGroupMembers() {
		TestController controller = new TestController();
		TestController otherController = new TestController();
		UUID sharedGroup = UUID.randomUUID();
		BlockPos unconnectedMember = new BlockPos(10, 0, 0);
		controller.loadAdditional(savedGroup(sharedGroup, FIRST, List.of(FIRST, SECOND), 4), REGISTRIES);
		otherController.loadAdditional(savedGroup(sharedGroup, unconnectedMember, List.of(unconnectedMember), 4), REGISTRIES);

		List<BlockPos> members = controller.members(FIRST);
		List<BlockPos> membersFromSecondary = controller.members(SECOND);
		List<BlockPos> unconnectedMembers = controller.members(unconnectedMember);

		assertEquals(List.of(FIRST, SECOND), members);
		assertEquals(members, membersFromSecondary);
		assertTrue(unconnectedMembers.isEmpty());
		assertFalse(controller.isStorageConnected(unconnectedMember));
		assertEquals(List.of(FIRST), controller.getStoragePositions());
		assertEquals(List.of(unconnectedMember), otherController.members(unconnectedMember));
	}

	@Test
	void addStorageMakesNewGroupMemberAvailableWhileAnchorIsOffline() {
		TestController controller = new TestController();
		ServerLevel level = mock(ServerLevel.class);
		controller.setLevel(level);
		UUID group = UUID.randomUUID();
		controller.loadAdditional(savedGroup(group, FIRST, List.of(FIRST), 4), REGISTRIES);
		IControllableStorage added = storage(SECOND, group, 4);
		when(added.canBeConnected()).thenReturn(true);
		when(added.hasStorageData()).thenReturn(true);
		ItemStack marker = new ItemStack(Items.DIAMOND);
		when(added.getStorageWrapper().getInventoryForInputOutput().getStackInSlot(0)).thenReturn(marker);
		try (MockedStatic<WorldHelper> world = mockStatic(WorldHelper.class)) {
			world.when(() -> WorldHelper.getLoadedBlockEntity(level, SECOND, IControllerBoundable.class)).thenReturn(Optional.of(added));
			world.when(() -> WorldHelper.getLoadedBlockEntity(level, SECOND, IControllableStorage.class)).thenReturn(Optional.of(added));

			controller.addStorage(SECOND);
			ItemStack result = controller.getStackInSlot(0);

			assertSame(marker, result);
			assertEquals(List.of(FIRST, SECOND), controller.members(FIRST));
			assertEquals(4, controller.getSlots());
		}
	}

	@Test
	void onLoadReconcilesOfflineCapacityBeforeRoutingSlotsOfTheFollowingStorage() {
		TestController controller = new TestController();
		ServerLevel level = mock(ServerLevel.class);
		controller.setLevel(level);
		UUID group = UUID.randomUUID();
		BlockPos following = new BlockPos(-1, 0, 0);
		CompoundTag saved = savedGroup(group, FIRST, List.of(FIRST, SECOND), 4);
		saved.getList("storageKeys", 10).add(new ControllerStorageKey(following, null).save());
		saved.getList("storageMemberKeys", 10).add(new ControllerStorageKey(following, null).save());
		saved.getList("baseIndexes", 3).add(IntTag.valueOf(7));
		saved.putInt("totalSlots", 7);
		controller.loadAdditional(saved, REGISTRIES);
		IControllableStorage first = storage(FIRST, group, 9);
		IControllableStorage second = storage(SECOND, group, 9);
		IControllableStorage next = storage(following, null, 3);
		ItemStack marker = new ItemStack(Items.DIAMOND, 7);
		when(next.getStorageWrapper().getInventoryForInputOutput().getStackInSlot(0)).thenReturn(marker);
		try (MockedStatic<WorldHelper> world = mockStatic(WorldHelper.class)) {
			world.when(() -> WorldHelper.getLoadedBlockEntity(level, FIRST, IControllableStorage.class)).thenReturn(Optional.of(first));
			world.when(() -> WorldHelper.getLoadedBlockEntity(level, SECOND, IControllableStorage.class)).thenReturn(Optional.of(second));
			world.when(() -> WorldHelper.getLoadedBlockEntity(level, following, IControllableStorage.class)).thenReturn(Optional.of(next));

			controller.onLoad();

			assertEquals(12, controller.getSlots());
			assertSame(marker, controller.getStackInSlot(9));
			assertEquals(9, controller.getUpdateTag(REGISTRIES).getList("baseIndexes", 3).getInt(0));
			assertEquals(12, controller.getUpdateTag(REGISTRIES).getList("baseIndexes", 3).getInt(1));
			verify(second, never()).registerController(controller);
		}
	}

	@Test
	void onLoadRestoresAllMembershipsButOnlyOneListenerAndReconcilesOfflineCapacity() {
		TestController controller = new TestController();
		ServerLevel level = mock(ServerLevel.class);
		controller.setLevel(level);
		UUID group = UUID.randomUUID();
		controller.loadAdditional(savedGroup(group, FIRST, List.of(FIRST, SECOND), 4), REGISTRIES);
		IControllableStorage first = storage(FIRST, group, 9);
		IControllableStorage second = storage(SECOND, group, 9);
		try (MockedStatic<WorldHelper> world = mockStatic(WorldHelper.class)) {
			world.when(() -> WorldHelper.getLoadedBlockEntity(level, FIRST, IControllableStorage.class)).thenReturn(Optional.of(first));
			world.when(() -> WorldHelper.getLoadedBlockEntity(level, SECOND, IControllableStorage.class)).thenReturn(Optional.of(second));

			controller.onLoad();

			assertEquals(9, controller.getSlots());
			verify(first).registerControllerMembership(controller);
			verify(second).registerControllerMembership(controller);
			verify(first).registerController(controller);
			verify(second, never()).registerController(controller);
			assertEquals(List.of(FIRST), controller.getStoragePositions());
		}
	}

	@Test
	void removeStoragePromotesSurvivingMemberAtTheExistingLogicalIndex() {
		TestController controller = new TestController();
		ServerLevel level = mock(ServerLevel.class);
		controller.setLevel(level);
		UUID group = UUID.randomUUID();
		controller.loadAdditional(savedGroup(group, FIRST, List.of(FIRST, SECOND), 4), REGISTRIES);
		IControllableStorage first = storage(FIRST, group, 4);
		IControllableStorage second = storage(SECOND, group, 4);
		try (MockedStatic<WorldHelper> world = mockStatic(WorldHelper.class)) {
			world.when(() -> WorldHelper.getLoadedBlockEntity(level, FIRST, IControllableStorage.class)).thenReturn(Optional.of(first));
			world.when(() -> WorldHelper.getLoadedBlockEntity(level, SECOND, IControllableStorage.class)).thenReturn(Optional.of(second));
			world.when(() -> WorldHelper.getLoadedBlockEntity(level, SECOND, IControllerBoundable.class)).thenReturn(Optional.of(second));
			controller.onLoad();

			controller.removeStorage(FIRST);

			assertEquals(List.of(SECOND), controller.getStoragePositions());
			assertEquals(List.of(SECOND), controller.members(SECOND));
			assertEquals(4, controller.getSlots());
			verify(first).unregisterController();
			verify(second).registerController(controller);
		}
	}

	@Test
	void removeStorageKeepsOfflineAnchorButRegistersLoadedSurvivorForInsertion() {
		verifyMixedLoadSurvivor(false);
	}

	@Test
	void onLoadRebuildsLoadedSurvivorRoutesWithoutReplacingOfflineAnchor() {
		verifyMixedLoadSurvivor(true);
	}

	private void verifyMixedLoadSurvivor(boolean reload) {
		TestController controller = new TestController();
		ServerLevel level = mock(ServerLevel.class);
		controller.setLevel(level);
		UUID group = UUID.randomUUID();
		BlockPos third = new BlockPos(-1, 0, 0);
		controller.loadAdditional(savedGroup(group, FIRST, List.of(FIRST, SECOND, third), 4), REGISTRIES);
		IControllableStorage first = storage(FIRST, group, 4);
		IControllableStorage last = storage(third, group, 4);
		ITrackedContentsItemHandler inventory = last.getStorageWrapper().getInventoryForInputOutput();
		when(inventory.hasEmptySlots()).thenReturn(true);
		ItemStack marker = new ItemStack(Items.DIAMOND, 7);
		when(inventory.insertItem(any(ItemStack.class), eq(false))).thenReturn(ItemStack.EMPTY);
		ItemStackKey tracked = ItemStackKey.of(marker);
		when(inventory.getTrackedStacks()).thenReturn(Set.of(tracked));
		MemorySettingsCategory memory = last.getStorageWrapper().getSettingsHandler().getTypeCategory(MemorySettingsCategory.class);
		when(memory.getFilterItemSlots()).thenReturn(Map.of(Items.GOLD_INGOT, Set.of(1)));
		when(memory.getFilterStackSlots()).thenReturn(Map.of(123, Set.of(2)));
		when(last.getStorageWrapper().getInventoryHandler().getFilterItems()).thenReturn(Set.of(Items.IRON_INGOT));
		try (MockedStatic<WorldHelper> world = mockStatic(WorldHelper.class)) {
			world.when(() -> WorldHelper.getLoadedBlockEntity(level, FIRST, IControllableStorage.class)).thenReturn(Optional.of(first));
			world.when(() -> WorldHelper.getLoadedBlockEntity(level, third, IControllableStorage.class)).thenReturn(Optional.of(last));
			world.when(() -> WorldHelper.getLoadedBlockEntity(level, third, IControllerBoundable.class)).thenReturn(Optional.of(last));
			controller.onLoad();

			controller.removeStorage(FIRST);
			if (reload) {
				controller.onChunkUnloaded();
				controller.onLoad();
			}
			ItemStack remainder = controller.insertItem(marker, false);

			assertEquals(List.of(SECOND), controller.getStoragePositions());
			assertEquals(List.of(SECOND, third), controller.members(SECOND));
			assertEquals(4, controller.getSlots());
			verify(last, times(reload ? 2 : 1)).registerController(controller);
			controller.assertRoutes(third, tracked);
			assertTrue(remainder.isEmpty());
			verify(inventory).insertItem(marker, false);
		}
	}

	@Test
	void onChunkUnloadedPreservesMembershipAndDisablesCachedAccessWithoutPromotingSecondary() {
		TestController controller = new TestController();
		ServerLevel level = mock(ServerLevel.class);
		controller.setLevel(level);
		UUID group = UUID.randomUUID();
		controller.loadAdditional(savedGroup(group, FIRST, List.of(FIRST, SECOND), 4), REGISTRIES);
		IControllableStorage first = storage(FIRST, group, 4);
		IControllableStorage second = storage(SECOND, group, 4);
		try (MockedStatic<WorldHelper> world = mockStatic(WorldHelper.class)) {
			world.when(() -> WorldHelper.getLoadedBlockEntity(level, FIRST, IControllableStorage.class)).thenReturn(Optional.of(first));
			world.when(() -> WorldHelper.getLoadedBlockEntity(level, SECOND, IControllableStorage.class)).thenReturn(Optional.of(second));
			controller.onLoad();
			int availableSlots = controller.handlerSlots();

			world.when(() -> WorldHelper.getLoadedBlockEntity(level, FIRST, IControllableStorage.class)).thenReturn(Optional.empty());
			int unloadedSourceSlots = controller.handlerSlots();
			List<BlockPos> membersWithUnloadedSource = controller.members(FIRST);
			world.when(() -> WorldHelper.getLoadedBlockEntity(level, FIRST, IControllableStorage.class)).thenReturn(Optional.of(first));
			controller.onChunkUnloaded();

			assertEquals(4, availableSlots);
			assertEquals(0, unloadedSourceSlots);
			assertEquals(List.of(FIRST, SECOND), membersWithUnloadedSource);
			assertEquals(0, controller.handlerSlots());
			assertEquals(List.of(FIRST, SECOND), controller.members(FIRST));
			verify(first).unregisterControllerListeners();
			verify(first, never()).unregisterController();
			verify(second, never()).unregisterControllerMembership();
			verify(second, never()).registerController(controller);
		}
	}

	@Test
	void getStackInSlotPreservesOfflineStorageAfterRepeatedPolling() {
		TestController controller = new TestController();
		ServerLevel level = mock(ServerLevel.class);
		controller.setLevel(level);
		UUID group = UUID.randomUUID();
		controller.loadAdditional(savedGroup(group, FIRST, List.of(FIRST, SECOND), 4), REGISTRIES);
		IControllableStorage storage = storage(FIRST, group, 4);
		when(level.getGameTime()).thenReturn(0L, 20L);
		try (MockedStatic<WorldHelper> world = mockStatic(WorldHelper.class)) {
			world.when(() -> WorldHelper.getLoadedBlockEntity(level, FIRST, IControllableStorage.class)).thenReturn(Optional.of(storage));
			controller.onLoad();
			world.when(() -> WorldHelper.getLoadedBlockEntity(level, FIRST, IControllableStorage.class)).thenReturn(Optional.empty());
			world.when(() -> WorldHelper.isChunkLoaded(level, FIRST)).thenReturn(false);

			ItemStack first = controller.getStackInSlot(0);
			ItemStack second = controller.getStackInSlot(0);
			ItemStack inserted = new ItemStack(Items.DIAMOND);
			ItemStack remainder = controller.insertItem(0, inserted, true);

			assertTrue(first.isEmpty());
			assertTrue(second.isEmpty());
			assertSame(inserted, remainder);
			assertEquals(List.of(FIRST), controller.getStoragePositions());
			assertEquals(List.of(FIRST, SECOND), controller.members(FIRST));
			assertEquals(4, controller.getSlots());
			verify(level, never()).getGameTime();
		}
	}

	@Test
	void getStackInSlotPreservesOfflineStorageMembersWithoutListenerSource() {
		TestController controller = new TestController();
		ServerLevel level = mock(ServerLevel.class);
		controller.setLevel(level);
		UUID group = UUID.randomUUID();
		controller.loadAdditional(savedGroup(group, FIRST, List.of(FIRST, SECOND), 4), REGISTRIES);
		when(level.getGameTime()).thenReturn(0L, 20L);
		try (MockedStatic<WorldHelper> world = mockStatic(WorldHelper.class)) {
			world.when(() -> WorldHelper.isChunkLoaded(level, FIRST)).thenReturn(false);
			world.when(() -> WorldHelper.isChunkLoaded(level, SECOND)).thenReturn(false);

			ItemStack first = controller.getStackInSlot(0);
			ItemStack second = controller.getStackInSlot(0);
			ItemStack inserted = new ItemStack(Items.DIAMOND);
			ItemStack remainder = controller.insertItem(0, inserted, true);

			assertTrue(first.isEmpty());
			assertTrue(second.isEmpty());
			assertSame(inserted, remainder);
			assertEquals(List.of(FIRST), controller.getStoragePositions());
			assertEquals(List.of(FIRST, SECOND), controller.members(FIRST));
			assertEquals(4, controller.getSlots());
			verify(level, never()).getGameTime();
		}
	}

	@Test
	void getStackInSlotRefreshesAfterRepeatedAccessToLoadedMissingStorage() {
		TestController controller = new TestController();
		ServerLevel level = mock(ServerLevel.class);
		controller.setLevel(level);
		controller.loadAdditional(savedGroup(null, FIRST, List.of(FIRST), 4), REGISTRIES);
		IControllableStorage storage = storage(FIRST, null, 4);
		when(level.getGameTime()).thenReturn(0L, 20L);
		try (MockedStatic<WorldHelper> world = mockStatic(WorldHelper.class)) {
			world.when(() -> WorldHelper.getLoadedBlockEntity(level, FIRST, IControllableStorage.class)).thenReturn(Optional.of(storage));
			world.when(() -> WorldHelper.isChunkLoaded(level, FIRST)).thenReturn(true);
			controller.onLoad();
			world.when(() -> WorldHelper.getLoadedBlockEntity(level, FIRST, IControllableStorage.class)).thenReturn(Optional.empty());

			ItemStack first = controller.getStackInSlot(0);
			ItemStack second = controller.getStackInSlot(0);

			assertTrue(first.isEmpty());
			assertTrue(second.isEmpty());
			assertTrue(controller.getStoragePositions().isEmpty());
			assertEquals(0, controller.getSlots());
		}
	}

	@Test
	void getStackInSlotRefreshesAfterRepeatedAccessToLoadedUndersizedStorage() {
		TestController controller = new TestController();
		ServerLevel level = mock(ServerLevel.class);
		controller.setLevel(level);
		controller.loadAdditional(savedGroup(null, FIRST, List.of(FIRST), 4), REGISTRIES);
		IControllableStorage storage = storage(FIRST, null, 4);
		ITrackedContentsItemHandler inventory = storage.getStorageWrapper().getInventoryForInputOutput();
		when(level.getGameTime()).thenReturn(0L, 20L);
		try (MockedStatic<WorldHelper> world = mockStatic(WorldHelper.class)) {
			world.when(() -> WorldHelper.getLoadedBlockEntity(level, FIRST, IControllableStorage.class)).thenReturn(Optional.of(storage));
			world.when(() -> WorldHelper.isChunkLoaded(level, FIRST)).thenReturn(true);
			controller.onLoad();
			when(inventory.getSlots()).thenReturn(1);

			ItemStack first = controller.getStackInSlot(3);
			ItemStack second = controller.getStackInSlot(3);

			assertTrue(first.isEmpty());
			assertTrue(second.isEmpty());
			assertEquals(0, controller.getSlots());
		}
	}

	@Test
	void removeStorageDoesNotReplaceListenerOrLogicalIndexForNonRepresentativeMember() {
		TestController controller = new TestController();
		ServerLevel level = mock(ServerLevel.class);
		controller.setLevel(level);
		UUID group = UUID.randomUUID();
		controller.loadAdditional(savedGroup(group, FIRST, List.of(FIRST, SECOND), 4), REGISTRIES);
		IControllableStorage first = storage(FIRST, group, 4);
		IControllableStorage second = storage(SECOND, group, 4);
		try (MockedStatic<WorldHelper> world = mockStatic(WorldHelper.class)) {
			world.when(() -> WorldHelper.getLoadedBlockEntity(level, FIRST, IControllableStorage.class)).thenReturn(Optional.of(first));
			world.when(() -> WorldHelper.getLoadedBlockEntity(level, SECOND, IControllableStorage.class)).thenReturn(Optional.of(second));
			world.when(() -> WorldHelper.getLoadedBlockEntity(level, FIRST, IControllerBoundable.class)).thenReturn(Optional.of(first));
			controller.onLoad();

			controller.removeStorage(SECOND);

			assertEquals(List.of(FIRST), controller.getStoragePositions());
			assertEquals(List.of(FIRST), controller.members(FIRST));
			assertEquals(4, controller.getSlots());
			verify(first, times(1)).registerController(controller);
			verify(first, never()).unregisterControllerListeners();
			verify(second).unregisterControllerMembership();
			verify(second, never()).unregisterController();
		}
	}

	@Test
	void removeStorageVerificationRetainsUnloadedGroupMembersWithoutLoadingChunks() {
		TestController controller = new TestController();
		ServerLevel level = mock(ServerLevel.class);
		controller.setLevel(level);
		controller.loadAdditional(savedGroup(UUID.randomUUID(), FIRST, List.of(FIRST, SECOND), 4), REGISTRIES);
		try (MockedStatic<WorldHelper> world = mockStatic(WorldHelper.class)) {

			controller.removeStorage(new BlockPos(8, 0, 8));

			assertEquals(List.of(FIRST, SECOND), controller.members(FIRST));
			assertEquals(List.of(FIRST), controller.getStoragePositions());
			assertEquals(4, controller.getSlots());
			verify(level, never()).getChunkSource();
		}
	}

	@Test
	void removeStorageVerificationDropsLoadedMissingMemberButRetainsUnloadedSurvivor() {
		TestController controller = new TestController();
		ServerLevel level = mock(ServerLevel.class);
		controller.setLevel(level);
		controller.loadAdditional(savedGroup(UUID.randomUUID(), FIRST, List.of(FIRST, SECOND), 4), REGISTRIES);
		when(level.hasChunkAt(FIRST)).thenReturn(true);
		when(level.hasChunkAt(SECOND)).thenReturn(false);
		try (MockedStatic<WorldHelper> world = mockStatic(WorldHelper.class)) {

			controller.removeStorage(new BlockPos(8, 0, 8));

			assertEquals(List.of(SECOND), controller.members(SECOND));
			assertEquals(List.of(SECOND), controller.getStoragePositions());
			assertEquals(4, controller.getSlots());
			verify(level, never()).getChunkSource();
		}
	}

	@Test
	void onLoadAfterControllerUnloadRestoresEveryMemberAndRebuildsOneListener() {
		TestController controller = new TestController();
		ServerLevel level = mock(ServerLevel.class);
		controller.setLevel(level);
		UUID group = UUID.randomUUID();
		controller.loadAdditional(savedGroup(group, FIRST, List.of(FIRST, SECOND), 4), REGISTRIES);
		IControllableStorage first = storage(FIRST, group, 4);
		IControllableStorage second = storage(SECOND, group, 4);
		try (MockedStatic<WorldHelper> world = mockStatic(WorldHelper.class)) {
			world.when(() -> WorldHelper.getLoadedBlockEntity(level, FIRST, IControllableStorage.class)).thenReturn(Optional.of(first));
			world.when(() -> WorldHelper.getLoadedBlockEntity(level, SECOND, IControllableStorage.class)).thenReturn(Optional.of(second));
			controller.onLoad();

			controller.onChunkUnloaded();
			controller.onLoad();

			assertEquals(4, controller.handlerSlots());
			assertEquals(List.of(FIRST, SECOND), controller.members(FIRST));
			verify(first, times(2)).registerControllerMembership(controller);
			verify(second, times(2)).registerControllerMembership(controller);
			verify(first, times(2)).registerController(controller);
			verify(second, never()).registerController(controller);
		}
	}

	@Test
	void registerControllerKeepsStackAndEmptySlotRoutingCurrentWhileControllerChunkIsUnavailable() {
		TestController controller = new TestController();
		ServerLevel level = mock(ServerLevel.class);
		controller.setLevel(level);
		controller.loadAdditional(savedGroup(null, FIRST, List.of(FIRST), 1), REGISTRIES);
		IStorageWrapper wrapper = mock(IStorageWrapper.class);
		IControllableStorage storage = refreshingStorage(level, wrapper);
		ITrackedContentsItemHandler inventory = mock(ITrackedContentsItemHandler.class);
		when(wrapper.getInventoryForInputOutput()).thenReturn(inventory);
		when(inventory.getSlots()).thenReturn(1);
		when(inventory.hasEmptySlots()).thenReturn(true);
		ItemStack gold = new ItemStack(Items.GOLD_INGOT);
		ItemStackKey diamondKey = ItemStackKey.of(new ItemStack(Items.DIAMOND));
		ItemStackKey goldKey = ItemStackKey.of(gold);
		when(inventory.getTrackedStacks()).thenReturn(Set.of(diamondKey));
		when(inventory.extractItem(eq(gold), eq(false))).thenReturn(gold);
		AtomicReference<TrackingListeners> listeners = captureTrackingListeners(inventory);

		try (MockedStatic<WorldHelper> world = mockStatic(WorldHelper.class)) {
			world.when(() -> WorldHelper.getLoadedBlockEntity(level, FIRST, IControllableStorage.class)).thenReturn(Optional.of(storage));
			world.when(() -> WorldHelper.getLoadedBlockEntity(level, BlockPos.ZERO, ControllerBlockEntityBase.class)).thenReturn(Optional.of(controller));
			controller.onLoad();
			world.when(() -> WorldHelper.getLoadedBlockEntity(level, BlockPos.ZERO, ControllerBlockEntityBase.class)).thenReturn(Optional.empty());

			listeners.get().removeStack().accept(diamondKey);
			listeners.get().addStack().accept(goldKey);
			listeners.get().removeEmpty().run();

			assertFalse(controller.stackStorages.containsKey(diamondKey));
			assertEquals(Set.of(FIRST), controller.stackStorages.get(goldKey));
			assertFalse(controller.emptySlotsStorages.contains(FIRST));
			listeners.get().addEmpty().run();
			assertTrue(controller.emptySlotsStorages.contains(FIRST));
			assertEquals(1, controller.extractItem(gold, false).getCount());
			verify(level, never()).getChunkSource();
		}
	}

	@Test
	void registerControllerIgnoresStaleCallbacksAfterControllerUnloads() {
		try (MockedStatic<WorldHelper> world = mockStatic(WorldHelper.class)) {
			RegisteredStorage fixture = registerStorageWithCapturedListeners(world);
			ItemStackKey goldKey = ItemStackKey.of(new ItemStack(Items.GOLD_INGOT));

			fixture.controller().onChunkUnloaded();
			fixture.listeners().addStack().accept(goldKey);
			fixture.listeners().addEmpty().run();

			assertFalse(fixture.controller().stackStorages.containsKey(goldKey));
			assertFalse(fixture.controller().emptySlotsStorages.contains(FIRST));
		}
	}

	@Test
	void registerControllerIgnoresStaleCallbacksAfterControllerIsRemoved() {
		try (MockedStatic<WorldHelper> world = mockStatic(WorldHelper.class)) {
			RegisteredStorage fixture = registerStorageWithCapturedListeners(world);
			ItemStackKey goldKey = ItemStackKey.of(new ItemStack(Items.GOLD_INGOT));

			fixture.controller().setRemoved();
			fixture.listeners().addStack().accept(goldKey);
			fixture.listeners().addEmpty().run();

			assertFalse(fixture.controller().stackStorages.containsKey(goldKey));
			assertFalse(fixture.controller().emptySlotsStorages.contains(FIRST));
		}
	}

	@Test
	void registerControllerIgnoresStaleCallbacksAfterStorageIsDetached() {
		try (MockedStatic<WorldHelper> world = mockStatic(WorldHelper.class)) {
			RegisteredStorage fixture = registerStorageWithCapturedListeners(world);
			ItemStackKey goldKey = ItemStackKey.of(new ItemStack(Items.GOLD_INGOT));

			fixture.controller().removeStorage(FIRST);
			fixture.listeners().addStack().accept(goldKey);
			fixture.listeners().addEmpty().run();

			assertFalse(fixture.controller().stackStorages.containsKey(goldKey));
			assertFalse(fixture.controller().emptySlotsStorages.contains(FIRST));
		}
	}

	@Test
	void registerControllerIgnoresStaleCallbacksAfterStorageIsRebound() {
		try (MockedStatic<WorldHelper> world = mockStatic(WorldHelper.class)) {
			RegisteredStorage fixture = registerStorageWithCapturedListeners(world);
			ItemStackKey goldKey = ItemStackKey.of(new ItemStack(Items.GOLD_INGOT));

			when(fixture.storage().getControllerPos()).thenReturn(Optional.of(SECOND));
			fixture.listeners().addStack().accept(goldKey);
			fixture.listeners().addEmpty().run();

			assertFalse(fixture.controller().stackStorages.containsKey(goldKey));
			assertFalse(fixture.controller().emptySlotsStorages.contains(FIRST));
		}
	}

	private static RegisteredStorage registerStorageWithCapturedListeners(MockedStatic<WorldHelper> world) {
		TestController controller = new TestController();
		ServerLevel level = mock(ServerLevel.class);
		controller.setLevel(level);
		controller.loadAdditional(savedGroup(null, FIRST, List.of(FIRST), 1), REGISTRIES);
		IStorageWrapper wrapper = mock(IStorageWrapper.class);
		IControllableStorage storage = refreshingStorage(level, wrapper);
		ITrackedContentsItemHandler inventory = mock(ITrackedContentsItemHandler.class);
		when(wrapper.getInventoryForInputOutput()).thenReturn(inventory);
		when(inventory.getSlots()).thenReturn(1);
		AtomicReference<TrackingListeners> listeners = captureTrackingListeners(inventory);
		world.when(() -> WorldHelper.getLoadedBlockEntity(level, FIRST, IControllableStorage.class)).thenReturn(Optional.of(storage));
		controller.onLoad();
		return new RegisteredStorage(controller, storage, listeners.get());
	}

	private record RegisteredStorage(TestController controller, IControllableStorage storage, TrackingListeners listeners) {
	}

	@Test
	void registerInventoryStackListenersStillRegistersReplacementHandlerWhileControllerIsUnavailable() {
		TestController controller = new TestController();
		ServerLevel level = mock(ServerLevel.class);
		controller.setLevel(level);
		controller.loadAdditional(savedGroup(null, FIRST, List.of(FIRST), 1), REGISTRIES);
		IStorageWrapper wrapper = mock(IStorageWrapper.class);
		IControllableStorage storage = refreshingStorage(level, wrapper);
		ITrackedContentsItemHandler inventory = mock(ITrackedContentsItemHandler.class);
		when(wrapper.getInventoryForInputOutput()).thenReturn(inventory);
		AtomicReference<TrackingListeners> listeners = captureTrackingListeners(inventory);
		ItemStackKey goldKey = ItemStackKey.of(new ItemStack(Items.GOLD_INGOT));

		try (MockedStatic<WorldHelper> world = mockStatic(WorldHelper.class)) {
			storage.registerInventoryStackListeners();
			world.when(() -> WorldHelper.getLoadedBlockEntity(level, BlockPos.ZERO, ControllerBlockEntityBase.class)).thenReturn(Optional.of(controller));
			listeners.get().addStack().accept(goldKey);

			assertEquals(Set.of(FIRST), controller.stackStorages.get(goldKey));
		}
	}

	private static AtomicReference<TrackingListeners> captureTrackingListeners(ITrackedContentsItemHandler inventory) {
		AtomicReference<TrackingListeners> listeners = new AtomicReference<>();
		doAnswer(invocation -> {
			listeners.set(new TrackingListeners(invocation.getArgument(0), invocation.getArgument(1), invocation.getArgument(2), invocation.getArgument(3)));
			return null;
		}).when(inventory).registerTrackingListeners(any(), any(), any(), any());
		return listeners;
	}

	private record TrackingListeners(Consumer<ItemStackKey> addStack, Consumer<ItemStackKey> removeStack, Runnable addEmpty, Runnable removeEmpty) {
	}

	private static IControllableStorage extractionStorage(BlockPos pos, ItemStack stack, AtomicInteger stock) {
		IControllableStorage storage = storage(pos, null, 1);
		ITrackedContentsItemHandler inventory = storage.getStorageWrapper().getInventoryForInputOutput();
		when(inventory.getTrackedStacks()).thenReturn(Set.of(ItemStackKey.of(stack)));
		when(inventory.extractItem(any(ItemStack.class), anyBoolean())).thenAnswer(invocation -> {
			ItemStack requested = invocation.getArgument(0);
			boolean simulate = invocation.getArgument(1);
			int extracted = requested.getItem() == stack.getItem() ? Math.min(stock.get(), requested.getCount()) : 0;
			if (!simulate) {
				stock.addAndGet(-extracted);
			}
			return requested.copyWithCount(extracted);
		});
		return storage;
	}

	private static IControllableStorage storage(BlockPos pos, @Nullable UUID group, int slots) {
		IControllableStorage storage = mock(IControllableStorage.class);
		IStorageWrapper wrapper = mock(IStorageWrapper.class);
		ITrackedContentsItemHandler inventory = mock(ITrackedContentsItemHandler.class);
		SettingsHandler settings = mock(SettingsHandler.class);
		when(storage.getStorageWrapper()).thenReturn(wrapper);
		when(storage.getControlledStorageBlockPos()).thenReturn(pos);
		when(storage.getControllerStorageKey()).thenReturn(new ControllerStorageKey(pos, group));
		when(wrapper.getInventoryForInputOutput()).thenReturn(inventory);
		when(inventory.getSlots()).thenReturn(slots);
		when(wrapper.getInventoryHandler()).thenReturn(mock(InventoryHandler.class));
		when(wrapper.getUpgradeHandler()).thenReturn(mock(UpgradeHandler.class));
		when(wrapper.getSettingsHandler()).thenReturn(settings);
		when(settings.getTypeCategory(MemorySettingsCategory.class)).thenReturn(mock(MemorySettingsCategory.class));
		return storage;
	}

	private static IControllableStorage refreshingStorage(ServerLevel level, IStorageWrapper wrapper) {
		IControllableStorage storage = mock(IControllableStorage.class, CALLS_REAL_METHODS);
		when(storage.getStorageWrapper()).thenReturn(wrapper);
		when(storage.getStorageBlockPos()).thenReturn(FIRST);
		when(storage.getStorageBlockLevel()).thenReturn(level);
		when(storage.getControllerPos()).thenReturn(Optional.of(BlockPos.ZERO));
		when(wrapper.getInventoryHandler()).thenReturn(mock(InventoryHandler.class));
		when(wrapper.getUpgradeHandler()).thenReturn(mock(UpgradeHandler.class));
		SettingsHandler settings = mock(SettingsHandler.class);
		when(wrapper.getSettingsHandler()).thenReturn(settings);
		when(settings.getTypeCategory(MemorySettingsCategory.class)).thenReturn(mock(MemorySettingsCategory.class));
		return storage;
	}

	private static CompoundTag savedGroup(@Nullable UUID group, BlockPos anchor, List<BlockPos> members, int slots) {
		CompoundTag tag = new CompoundTag();
		ListTag keys = new ListTag();
		keys.add(new ControllerStorageKey(anchor, group).save());
		tag.put("storageKeys", keys);
		ListTag memberKeys = new ListTag();
		members.forEach(pos -> memberKeys.add(new ControllerStorageKey(pos, group).save()));
		tag.put("storageMemberKeys", memberKeys);
		ListTag indexes = new ListTag();
		indexes.add(IntTag.valueOf(slots));
		tag.put("baseIndexes", indexes);
		tag.putInt("totalSlots", slots);
		return tag;
	}

	private static CompoundTag savedStandaloneStorages(List<BlockPos> positions) {
		CompoundTag tag = new CompoundTag();
		ListTag keys = new ListTag();
		ListTag indexes = new ListTag();
		for (int i = 0; i < positions.size(); i++) {
			keys.add(new ControllerStorageKey(positions.get(i), null).save());
			indexes.add(IntTag.valueOf(i + 1));
		}
		tag.put("storageKeys", keys);
		tag.put("baseIndexes", indexes);
		tag.putInt("totalSlots", positions.size());
		return tag;
	}

	private static class TestController extends ControllerBlockEntityBase {
		private TestController() {
			super(BlockEntityType.CHEST, BlockPos.ZERO, Blocks.CHEST.defaultBlockState());
		}

		@Override
		protected int getSearchRange() {
			return 16;
		}

		private List<BlockPos> members(BlockPos pos) {
			return List.copyOf(getStorageMemberPositions(pos));
		}

		private int handlerSlots() {
			return getHandlerFromIndex(0).getSlots();
		}

		private void assertRoutes(BlockPos source, ItemStackKey tracked) {
			assertEquals(Set.of(source), stackStorages.get(tracked));
			assertEquals(Set.of(source), emptySlotsStorages);
			assertEquals(Set.of(source), memorizedItemStorages.get(Items.GOLD_INGOT));
			assertEquals(Set.of(source), memorizedStackStorages.get(123));
			assertEquals(Set.of(source), filterItemStorages.get(Items.IRON_INGOT));
		}
	}
}
