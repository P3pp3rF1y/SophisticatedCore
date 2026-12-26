package net.p3pp3rf1y.sophisticatedcore.upgrades.crafting;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.p3pp3rf1y.sophisticatedcore.SophisticatedCore;
import net.p3pp3rf1y.sophisticatedcore.common.gui.StorageContainerMenuBase;
import net.p3pp3rf1y.sophisticatedcore.common.gui.UpgradeContainerType;
import net.p3pp3rf1y.sophisticatedcore.inventory.ComponentItemStacksHandler;
import net.p3pp3rf1y.sophisticatedcore.util.NoopStorageWrapper;
import net.p3pp3rf1y.sophisticatedcore.util.RecipeHelper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

class CraftingUpgradeContainerTest {
	@BeforeAll
	static void setUpMinecraft() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		Bootstrap.validate();
		DataComponentMap components = DataComponentMap.builder().set(DataComponents.MAX_STACK_SIZE, 64).build();
		for (Item item : List.of(Items.BOOK, Items.REDSTONE, Items.CHEST)) {
			item.builtInRegistryHolder().bindComponents(components);
		}
	}

	@Test
	void onTakeFromSlotRefreshesResultAfterReturningAChargedRemainderUntilDepleted() {
		try (Fixture fixture = new Fixture(130)) {

			ItemStack firstResult = fixture.result.remove(64);
			fixture.container.onTakeFromSlot(fixture.result, fixture.player, firstResult);

			assertEquals(64, firstResult.getCount());
			assertTrue(firstResult.is(Items.REDSTONE));
			assertEquals(66, fixture.inventory.getStackInSlot(4).getOrDefault(DataComponents.DAMAGE, 0));
			assertEquals(64, fixture.result.getItem().getCount());

			ItemStack secondResult = fixture.result.remove(64);
			fixture.container.onTakeFromSlot(fixture.result, fixture.player, secondResult);

			assertEquals(64, secondResult.getCount());
			assertEquals(2, fixture.inventory.getStackInSlot(4).getOrDefault(DataComponents.DAMAGE, 0));
			assertEquals(2, fixture.result.getItem().getCount());

			ItemStack finalResult = fixture.result.remove(64);
			fixture.container.onTakeFromSlot(fixture.result, fixture.player, finalResult);

			assertEquals(2, finalResult.getCount());
			assertTrue(fixture.inventory.getStackInSlot(4).is(Items.BOOK));
			assertEquals(0, fixture.inventory.getStackInSlot(4).getOrDefault(DataComponents.DAMAGE, 0));
			assertTrue(fixture.result.getItem().isEmpty());
		}
	}

	@Test
	void quickMoveStackDeliversResultAndRefreshesChargedRemainderUntilDepleted() {
		try (Fixture fixture = new Fixture(128)) {

			ItemStack firstResult = fixture.menu.quickMoveStack(fixture.player, fixture.result.index);

			assertEquals(64, firstResult.getCount());
			assertTrue(firstResult.is(Items.REDSTONE));
			assertTrue(fixture.destination.getItem(0).isEmpty());
			assertTrue(fixture.destination.getItem(1).is(Items.REDSTONE));
			assertEquals(64, fixture.destination.getItem(1).getCount());
			assertEquals(64, fixture.inventory.getStackInSlot(4).getOrDefault(DataComponents.DAMAGE, 0));
			assertEquals(64, fixture.result.getItem().getCount());

			ItemStack finalResult = fixture.menu.quickMoveStack(fixture.player, fixture.result.index);

			assertEquals(64, finalResult.getCount());
			assertTrue(finalResult.is(Items.REDSTONE));
			assertTrue(fixture.destination.getItem(0).is(Items.REDSTONE));
			assertEquals(64, fixture.destination.getItem(0).getCount());
			assertTrue(fixture.destination.getItem(1).is(Items.REDSTONE));
			assertEquals(64, fixture.destination.getItem(1).getCount());
			assertTrue(fixture.inventory.getStackInSlot(4).is(Items.BOOK));
			assertEquals(0, fixture.inventory.getStackInSlot(4).getOrDefault(DataComponents.DAMAGE, 0));
			assertTrue(fixture.result.getItem().isEmpty());
		}
	}

	@Test
	void quickMoveStackKeepsInputResultAndDestinationUnchangedWhenDestinationIsFull() {
		try (Fixture fixture = new Fixture(128)) {
			fixture.destination.setItem(0, new ItemStack(Items.BOOK, 64));
			fixture.destination.setItem(1, new ItemStack(Items.BOOK, 64));
			ItemStack inputBefore = fixture.inventory.getStackInSlot(4).copy();
			ItemStack resultBefore = fixture.result.getItem().copy();
			ItemStack firstDestinationBefore = fixture.destination.getItem(0).copy();
			ItemStack secondDestinationBefore = fixture.destination.getItem(1).copy();

			ItemStack transferredResult = fixture.menu.quickMoveStack(fixture.player, fixture.result.index);

			assertTrue(transferredResult.isEmpty());
			assertTrue(ItemStack.matches(inputBefore, fixture.inventory.getStackInSlot(4)));
			assertTrue(ItemStack.matches(resultBefore, fixture.result.getItem()));
			assertTrue(ItemStack.matches(firstDestinationBefore, fixture.destination.getItem(0)));
			assertTrue(ItemStack.matches(secondDestinationBefore, fixture.destination.getItem(1)));
		}
	}

	@Test
	void broadcastRefreshesAnotherViewersResultAfterSharedInputChanges() {
		try (Fixture fixture = new Fixture(64)) {
			CraftingUpgradeContainer observer = fixture.openForAnotherPlayer();
			Slot preview = observer.getSlots().getLast();
			TestStorageMenu observerMenu = new TestStorageMenu((ServerPlayer) observer.getPlayer(), observer, new SimpleContainer(2));
			assertEquals(64, preview.getItem().getCount());

			ItemStack changedBook = fixture.inventory.getStackInSlot(4).copy();
			changedBook.set(DataComponents.DAMAGE, 12);
			fixture.container.getSlots().get(4).set(changedBook);
			observerMenu.broadcastChanges();
			assertEquals(12, preview.getItem().getCount());
			assertTrue(ItemStack.matches(changedBook, fixture.inventory.getStackInSlot(4)));

			fixture.container.getSlots().get(4).set(ItemStack.EMPTY);
			observerMenu.broadcastChanges();
			assertTrue(preview.getItem().isEmpty());
		}
	}

	@Test
	void quickMoveUsesCurrentSharedInputsBeforeTheNextBroadcast() {
		try (Fixture fixture = new Fixture(64)) {
			CraftingUpgradeContainer observer = fixture.openForAnotherPlayer();
			ServerPlayer observerPlayer = (ServerPlayer) observer.getPlayer();
			Slot preview = observer.getSlots().getLast();
			SimpleContainer destination = new SimpleContainer(2);
			TestStorageMenu observerMenu = new TestStorageMenu(observerPlayer, observer, destination);
			assertEquals(64, preview.getItem().getCount());

			ItemStack changedBook = fixture.inventory.getStackInSlot(4).copy();
			changedBook.set(DataComponents.DAMAGE, 12);
			fixture.container.getSlots().get(4).set(changedBook);
			ItemStack transferred = observerMenu.quickMoveStack(observerPlayer, preview.index);

			assertEquals(12, transferred.getCount());
			assertTrue(ItemStack.matches(transferred, destination.getItem(1)));
			assertTrue(preview.getItem().isEmpty());
		}
	}

	private static class Fixture implements AutoCloseable {
		private final ServerPlayer player = mock(ServerPlayer.class);
		private final ComponentItemStacksHandler inventory = new ComponentItemStacksHandler(new ItemStack(Items.CHEST), DataComponents.CONTAINER, 9);
		private final MockedStatic<RecipeHelper> recipeHelper = mockStatic(RecipeHelper.class);
		private final SimpleContainer destination = new SimpleContainer(2);
		private final CraftingUpgradeContainer container;
		private final Slot result;
		private final TestStorageMenu menu;

		private Fixture(int charge) {
			ServerLevel level = mock(ServerLevel.class);
			when(player.level()).thenReturn(level);
			CraftingUpgradeWrapper wrapper = mock(CraftingUpgradeWrapper.class);
			when(wrapper.getInventory()).thenReturn(inventory);
			ItemStack chargedBook = new ItemStack(Items.BOOK);
			chargedBook.set(DataComponents.DAMAGE, charge);
			inventory.set(4, ItemResource.of(chargedBook), 1);

			CraftingRecipe recipe = mock(CraftingRecipe.class);
			when(recipe.isSpecial()).thenReturn(true);
			when(recipe.matches(any(CraftingInput.class), eq(level))).thenAnswer(invocation -> {
				CraftingInput input = invocation.getArgument(0);
				return input.size() == 1 && input.getItem(0).is(Items.BOOK) && input.getItem(0).getOrDefault(DataComponents.DAMAGE, 0) > 0;
			});
			when(recipe.assemble(any(CraftingInput.class))).thenAnswer(invocation -> {
				CraftingInput input = invocation.getArgument(0);
				return new ItemStack(Items.REDSTONE, Math.min(64, input.getItem(0).getOrDefault(DataComponents.DAMAGE, 0)));
			});
			when(recipe.getRemainingItems(any(CraftingInput.class))).thenAnswer(invocation -> {
				CraftingInput input = invocation.getArgument(0);
				ItemStack remainder = input.getItem(0).copy();
				remainder.set(DataComponents.DAMAGE, Math.max(0, remainder.getOrDefault(DataComponents.DAMAGE, 0) - 64));
				NonNullList<ItemStack> remainingItems = NonNullList.withSize(input.size(), ItemStack.EMPTY);
				remainingItems.set(0, remainder);
				return remainingItems;
			});
			RecipeHolder<CraftingRecipe> holder = new RecipeHolder<>(
					ResourceKey.create(Registries.RECIPE, Identifier.fromNamespaceAndPath(SophisticatedCore.MOD_ID, "charged_remainder_test")), recipe);
			recipeHelper.when(() -> RecipeHelper.safeGetRecipesFor(eq(RecipeType.CRAFTING), any(CraftingInput.class), eq(level)))
					.thenAnswer(invocation -> recipe.matches(invocation.getArgument(1), level) ? List.of(holder) : List.of());

			container = new CraftingUpgradeContainer(player, 0, wrapper, new UpgradeContainerType<>(CraftingUpgradeContainer::new));
			result = container.getSlots().getLast();
			container.onInit();
			menu = new TestStorageMenu(player, container, destination);
		}

		private CraftingUpgradeContainer openForAnotherPlayer() {
			ServerPlayer observer = mock(ServerPlayer.class);
			ServerLevel level = player.level();
			when(observer.level()).thenReturn(level);
			CraftingUpgradeContainer observerContainer = new CraftingUpgradeContainer(observer, 0, container.getUpgradeWrapper(), container.getType());
			observerContainer.onInit();
			return observerContainer;
		}

		@Override
		public void close() {
			recipeHelper.close();
		}
	}

	private static class TestStorageMenu extends StorageContainerMenuBase<NoopStorageWrapper> {
		private TestStorageMenu(ServerPlayer player, CraftingUpgradeContainer container, SimpleContainer destination) {
			super(null, 0, player, new NoopStorageWrapper() {
			}, NoopStorageWrapper.INSTANCE, -1, false);
			for (int slot = 0; slot < destination.getContainerSize(); slot++) {
				addSlot(new Slot(destination, slot, 0, 0, Slot.Section.INVENTORY));
			}
			getUpgradeContainers().put(0, container);
			container.getSlots().forEach(this::addUpgradeSlot);
		}

		@Override
		protected void initSlotsAndContainers(Player player, int storageItemSlotIndex, boolean shouldLockStorageItemSlot, List<Slot> extraSlots) {
			// The fixture registers only the real crafting slots and destination inventory.
		}

		@Override
		protected void removeOpenTabIfKeepOff() {
			// No persisted tab state is needed for result transfer.
		}

		@Override
		public boolean hasSomethingMessedWithStorage() {
			// The fixture omits the standard player and storage slots.
			return false;
		}

		@Override
		public Optional<BlockPos> getBlockPosition() {
			return Optional.empty();
		}

		@Override
		public Optional<Entity> getEntity() {
			return Optional.empty();
		}

		@Override
		public void openSettings() {
			// No settings screen is involved in result transfer.
		}

		@Override
		protected boolean storageItemHasChanged() {
			return false;
		}

		@Override
		public boolean detectSettingsChangeAndReload() {
			return false;
		}

		@Override
		public boolean stillValid(Player player) {
			return true;
		}
	}
}
