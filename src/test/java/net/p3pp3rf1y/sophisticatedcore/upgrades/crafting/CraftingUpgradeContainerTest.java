package net.p3pp3rf1y.sophisticatedcore.upgrades.crafting;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import net.minecraftforge.items.ItemStackHandler;
import net.p3pp3rf1y.sophisticatedcore.SophisticatedCore;
import net.p3pp3rf1y.sophisticatedcore.common.gui.StorageContainerMenuBase;
import net.p3pp3rf1y.sophisticatedcore.common.gui.UpgradeContainerType;
import net.p3pp3rf1y.sophisticatedcore.upgrades.UpgradeHandler;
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
	}

	@Test
	void onTakeFromSlotRefreshesResultAfterReturningAChargedRemainderUntilDepleted() {
		try (Fixture fixture = new Fixture(130)) {

			ItemStack firstResult = fixture.result.remove(64);
			fixture.container.onTakeFromSlot(fixture.result, fixture.player, firstResult);

			assertEquals(64, firstResult.getCount());
			assertTrue(firstResult.is(Items.REDSTONE));
			assertEquals(66, fixture.inventory.getStackInSlot(4).getDamageValue());
			assertEquals(64, fixture.result.getItem().getCount());

			ItemStack secondResult = fixture.result.remove(64);
			fixture.container.onTakeFromSlot(fixture.result, fixture.player, secondResult);

			assertEquals(64, secondResult.getCount());
			assertEquals(2, fixture.inventory.getStackInSlot(4).getDamageValue());
			assertEquals(2, fixture.result.getItem().getCount());

			ItemStack finalResult = fixture.result.remove(64);
			fixture.container.onTakeFromSlot(fixture.result, fixture.player, finalResult);

			assertEquals(2, finalResult.getCount());
			assertTrue(fixture.inventory.getStackInSlot(4).is(Items.BOOK));
			assertEquals(0, fixture.inventory.getStackInSlot(4).getDamageValue());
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
			assertEquals(64, fixture.inventory.getStackInSlot(4).getDamageValue());
			assertEquals(64, fixture.result.getItem().getCount());

			ItemStack finalResult = fixture.menu.quickMoveStack(fixture.player, fixture.result.index);

			assertEquals(64, finalResult.getCount());
			assertTrue(finalResult.is(Items.REDSTONE));
			assertTrue(fixture.destination.getItem(0).is(Items.REDSTONE));
			assertEquals(64, fixture.destination.getItem(0).getCount());
			assertTrue(fixture.destination.getItem(1).is(Items.REDSTONE));
			assertEquals(64, fixture.destination.getItem(1).getCount());
			assertTrue(fixture.inventory.getStackInSlot(4).is(Items.BOOK));
			assertEquals(0, fixture.inventory.getStackInSlot(4).getDamageValue());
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
			ServerPlayer observer = mock(ServerPlayer.class);
			Level level = fixture.player.level();
			when(observer.level()).thenReturn(level);
			CraftingUpgradeContainer observerContainer = new CraftingUpgradeContainer(observer, 0, fixture.container.getUpgradeWrapper(),
					fixture.container.getType());
			observerContainer.onInit();
			TestStorageMenu observerMenu = new TestStorageMenu(observer, observerContainer, new SimpleContainer(2));
			Slot preview = observerContainer.getSlots().get(9);
			assertTrue(ItemStack.matches(new ItemStack(Items.REDSTONE, 64), preview.getItem()));

			Slot hostInput = fixture.container.getSlots().get(4);
			ItemStack changedBook = hostInput.getItem().copy();
			changedBook.setDamageValue(12);
			hostInput.set(changedBook);
			ItemStack inputBeforeBroadcast = hostInput.getItem().copy();
			ItemStack paperBeforeBroadcast = fixture.inventory.getStackInSlot(0).copy();

			observerMenu.broadcastChanges();
			ItemStack expectedResult = new ItemStack(Items.REDSTONE, 12);
			assertTrue(ItemStack.matches(expectedResult, fixture.result.getItem()));
			assertTrue(ItemStack.matches(expectedResult, preview.getItem()));
			assertTrue(ItemStack.matches(inputBeforeBroadcast, fixture.inventory.getStackInSlot(4)));
			assertTrue(ItemStack.matches(paperBeforeBroadcast, fixture.inventory.getStackInSlot(0)));

			hostInput.set(ItemStack.EMPTY);
			observerMenu.broadcastChanges();
			assertTrue(fixture.result.getItem().isEmpty());
			assertTrue(preview.getItem().isEmpty());
			assertTrue(fixture.inventory.getStackInSlot(4).isEmpty());
			assertTrue(ItemStack.matches(paperBeforeBroadcast, fixture.inventory.getStackInSlot(0)));
		}
	}

	@Test
	void secondViewerQuickMovesTheResultForTheCurrentSharedInput() {
		try (Fixture fixture = new Fixture(64)) {
			ServerPlayer observer = mock(ServerPlayer.class);
			Level level = fixture.player.level();
			when(observer.level()).thenReturn(level);
			CraftingUpgradeContainer observerContainer = new CraftingUpgradeContainer(observer, 0, fixture.container.getUpgradeWrapper(),
					fixture.container.getType());
			observerContainer.onInit();
			SimpleContainer destination = new SimpleContainer(2);
			TestStorageMenu observerMenu = new TestStorageMenu(observer, observerContainer, destination);
			Slot preview = observerContainer.getSlots().get(9);
			assertEquals(64, preview.getItem().getCount());

			ItemStack changedBook = fixture.inventory.getStackInSlot(4).copy();
			changedBook.setDamageValue(12);
			fixture.container.getSlots().get(4).set(changedBook);
			ItemStack transferred = observerMenu.quickMoveStack(observer, preview.index);

			assertEquals(12, transferred.getCount());
			assertTrue(ItemStack.matches(transferred, destination.getItem(1)));
			assertTrue(preview.getItem().isEmpty());
		}
	}

	private static class Fixture implements AutoCloseable {
		private final ServerPlayer player = mock(ServerPlayer.class);
		private final ItemStackHandler inventory = new ItemStackHandler(9);
		private final MockedStatic<RecipeHelper> recipeHelper = mockStatic(RecipeHelper.class);
		private final SimpleContainer destination = new SimpleContainer(2);
		private final CraftingUpgradeContainer container;
		private final Slot result;
		private final TestStorageMenu menu;

		private Fixture(int charge) {
			ServerLevel level = mock(ServerLevel.class);
			when(player.level()).thenReturn(level);
			when(level.registryAccess()).thenReturn(RegistryAccess.EMPTY);
			CraftingUpgradeWrapper wrapper = mock(CraftingUpgradeWrapper.class);
			when(wrapper.getInventory()).thenReturn(inventory);
			ItemStack chargedBook = new ItemStack(Items.BOOK);
			chargedBook.setDamageValue(charge);
			inventory.setStackInSlot(4, chargedBook);
			// Keep the grid nonempty when the book is removed, so the 1.20.1 refresh reads the snapshot before the remainder is returned.
			inventory.setStackInSlot(0, new ItemStack(Items.PAPER));

			CraftingRecipe recipe = mock(CraftingRecipe.class);
			when(recipe.isSpecial()).thenReturn(true);
			when(recipe.matches(any(CraftingContainer.class), eq(level))).thenAnswer(invocation -> {
				CraftingContainer input = invocation.getArgument(0);
				List<ItemStack> items = input.getItems();
				return items.get(0).is(Items.PAPER) && items.get(4).is(Items.BOOK) && items.get(4).getDamageValue() > 0;
			});
			when(recipe.assemble(any(CraftingContainer.class), eq(RegistryAccess.EMPTY))).thenAnswer(invocation -> {
				CraftingContainer input = invocation.getArgument(0);
				return new ItemStack(Items.REDSTONE, Math.min(64, input.getItems().get(4).getDamageValue()));
			});
			when(recipe.getRemainingItems(any(CraftingContainer.class))).thenAnswer(invocation -> {
				CraftingContainer input = invocation.getArgument(0);
				ItemStack remainder = input.getItems().get(4).copy();
				remainder.setDamageValue(Math.max(0, remainder.getDamageValue() - 64));
				NonNullList<ItemStack> remainingItems = NonNullList.withSize(input.getContainerSize(), ItemStack.EMPTY);
				remainingItems.set(0, input.getItems().get(0).copy());
				remainingItems.set(4, remainder);
				return remainingItems;
			});
			when(recipe.getId()).thenReturn(new ResourceLocation(SophisticatedCore.MOD_ID, "charged_remainder_test"));
			recipeHelper.when(() -> RecipeHelper.safeGetRecipesFor(eq(RecipeType.CRAFTING), any(CraftingContainer.class), eq(level)))
					.thenAnswer(invocation -> recipe.matches(invocation.getArgument(1), level) ? List.of(recipe) : List.of());

			container = new CraftingUpgradeContainer(player, 0, wrapper, new UpgradeContainerType<>(CraftingUpgradeContainer::new));
			List<Slot> slots = container.getSlots();
			result = slots.get(slots.size() - 1);
			container.onInit();
			// Plain JUnit does not start ModLauncher for the menu's unrelated swap-craft reflection.
			try (MockedStatic<ObfuscationReflectionHelper> ignored = mockStatic(ObfuscationReflectionHelper.class)) {
				menu = new TestStorageMenu(player, container, destination);
			}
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
				addSlot(new Slot(destination, slot, 0, 0));
			}
			getUpgradeContainers().put(0, container);
			container.getSlots().forEach(this::addUpgradeSlot);
		}

		@Override
		protected void initSlotsAndContainers(Player player, int storageItemSlotIndex, boolean shouldLockStorageItemSlot, List<Slot> extraSlots) {
			// The fixture registers only the real crafting slots and destination inventory.
		}

		@Override
		protected StorageUpgradeSlot instantiateUpgradeSlot(UpgradeHandler upgradeHandler, int slotIndex) {
			return new StorageUpgradeSlot(upgradeHandler, slotIndex);
		}

		@Override
		protected void removeOpenTabIfKeepOff() {
			// No persisted tab state is needed for result transfer.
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
		public boolean hasSomethingMessedWithStorage() {
			// The fixture omits the standard player and storage slots.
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
