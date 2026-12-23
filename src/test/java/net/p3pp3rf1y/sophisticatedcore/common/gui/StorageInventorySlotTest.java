package net.p3pp3rf1y.sophisticatedcore.common.gui;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.p3pp3rf1y.sophisticatedcore.api.IStorageWrapper;
import net.p3pp3rf1y.sophisticatedcore.inventory.InventoryHandler;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.*;

class StorageInventorySlotTest {
	private static final int SLOT = 0;

	private InventoryHandler inventoryHandler;
	private StorageInventorySlot slot;

	@BeforeAll
	static void setup() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@BeforeEach
	void createSlot() {
		inventoryHandler = mock(InventoryHandler.class);
		IStorageWrapper storageWrapper = mock(IStorageWrapper.class);
		when(storageWrapper.getInventoryHandler()).thenReturn(inventoryHandler);
		when(inventoryHandler.isItemValid(eq(SLOT), any(ItemStack.class))).thenReturn(true);
		slot = new StorageInventorySlot(true, storageWrapper, inventoryHandler, SLOT);
	}

	@Test
	void negativeStackLimitIsClampedToZero() {
		ItemStack stack = new ItemStack(Items.IRON_INGOT);
		when(inventoryHandler.getStackLimit(SLOT, stack)).thenReturn(-5);

		assertEquals(0, slot.getMaxStackSize(stack));
	}

	@Test
	void positiveStackLimitIsUnchanged() {
		ItemStack stack = new ItemStack(Items.IRON_INGOT);
		when(inventoryHandler.getStackLimit(SLOT, stack)).thenReturn(1000);

		assertEquals(1000, slot.getMaxStackSize(stack));
	}

	@ParameterizedTest
	@CsvSource({
			"-5, 0",
			"0, 0",
			"1000, 1000"
	})
	void noArgumentMaxStackSizeClampsNegativeSlotLimit(int limit, int expected) {
		when(inventoryHandler.getSlotLimit(SLOT)).thenReturn(limit);

		assertEquals(expected, slot.getMaxStackSize());
	}

	@Test
	void safeInsertIntoEmptySlotMovesRequestedCount() {
		ItemStack stack = new ItemStack(Items.IRON_INGOT, 8);
		when(inventoryHandler.getStackInSlot(SLOT)).thenReturn(ItemStack.EMPTY);
		when(inventoryHandler.getStackLimit(SLOT, stack)).thenReturn(64);

		ItemStack remaining = slot.safeInsert(stack, 5);

		assertSame(stack, remaining);
		assertEquals(3, remaining.getCount());
		ArgumentCaptor<ItemStack> inserted = ArgumentCaptor.forClass(ItemStack.class);
		verify(inventoryHandler).setStackInSlot(eq(SLOT), inserted.capture());
		assertEquals(Items.IRON_INGOT, inserted.getValue().getItem());
		assertEquals(5, inserted.getValue().getCount());
	}

	@Test
	void safeInsertLeavesDifferentItemInSlotUnchanged() {
		ItemStack contents = new ItemStack(Items.GOLD_INGOT, 1);
		ItemStack stack = new ItemStack(Items.IRON_INGOT, 8);
		when(inventoryHandler.getStackInSlot(SLOT)).thenReturn(contents);
		when(inventoryHandler.getStackLimit(SLOT, stack)).thenReturn(64);

		ItemStack remaining = slot.safeInsert(stack, 8);

		assertSame(stack, remaining);
		assertEquals(8, remaining.getCount());
		assertEquals(1, contents.getCount());
		verify(inventoryHandler, never()).setStackInSlot(anyInt(), any(ItemStack.class));
	}

	@ParameterizedTest
	@CsvSource({
			"-5, 0",
			"0, 0",
			"0, 16",
			"16, 16",
			"16, 32"
	})
	void safeInsertLeavesFullOrOverLimitSlotUnchanged(int limit, int slotCount) {
		ItemStack contents = slotCount == 0 ? ItemStack.EMPTY : new ItemStack(Items.IRON_INGOT, slotCount);
		ItemStack stack = new ItemStack(Items.IRON_INGOT, 8);
		when(inventoryHandler.getStackInSlot(SLOT)).thenReturn(contents);
		when(inventoryHandler.getStackLimit(SLOT, stack)).thenReturn(limit);

		ItemStack remaining = slot.safeInsert(stack, 8);

		assertSame(stack, remaining);
		assertEquals(8, stack.getCount());
		assertEquals(slotCount, contents.getCount());
		verify(inventoryHandler, never()).setStackInSlot(anyInt(), any(ItemStack.class));
	}

	@Test
	void safeInsertMovesOnlyWhatFitsIntoSlot() {
		ItemStack contents = new ItemStack(Items.IRON_INGOT, 60);
		ItemStack stack = new ItemStack(Items.IRON_INGOT, 8);
		when(inventoryHandler.getStackInSlot(SLOT)).thenReturn(contents);
		when(inventoryHandler.getStackLimit(SLOT, stack)).thenReturn(64);

		ItemStack remaining = slot.safeInsert(stack, 8);

		assertSame(stack, remaining);
		assertEquals(4, remaining.getCount());
		ArgumentCaptor<ItemStack> inserted = ArgumentCaptor.forClass(ItemStack.class);
		verify(inventoryHandler).setStackInSlot(eq(SLOT), inserted.capture());
		assertEquals(64, inserted.getValue().getCount());
	}
}
