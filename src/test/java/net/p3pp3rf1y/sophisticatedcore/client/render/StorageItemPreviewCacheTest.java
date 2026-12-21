package net.p3pp3rf1y.sophisticatedcore.client.render;

import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.p3pp3rf1y.sophisticatedcore.api.IStorageWrapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;

class StorageItemPreviewCacheTest {
	@Test
	void getReusesTheCurrentWorkingSetAfterOlderEntriesFillTheCache() {
		StorageItemPreviewCache<IStorageWrapper> cache = new StorageItemPreviewCache<>();
		Object world = new Object();
		Object data = new Object();
		AtomicInteger copies = new AtomicInteger();
		Supplier<IStorageWrapper> factory = () -> {
			copies.incrementAndGet();
			return mock(IStorageWrapper.class);
		};
		for (int index = 0; index < 1024; index++) {
			ItemStack item = new ItemStack(Items.STONE);
			item.set(DataComponents.CUSTOM_NAME, Component.literal("Old " + index));
			cache.get(world, data, item, 0, factory);
		}
		List<ItemStack> current = new ArrayList<>();
		for (int index = 0; index < 33; index++) {
			ItemStack item = new ItemStack(Items.STONE);
			item.set(DataComponents.CUSTOM_NAME, Component.literal("Current " + index));
			current.add(item);
		}

		for (int frame = 0; frame < 3; frame++) {
			for (ItemStack item : current) {
				cache.get(world, data, item, 0, factory);
			}
		}

		assertEquals(1057, copies.get());
	}

	@Test
	void getRebuildsWhenOnlyTheLayoutConfigurationChanges() {
		StorageItemPreviewCache<IStorageWrapper> cache = new StorageItemPreviewCache<>();
		Object world = new Object();
		Object data = new Object();
		ItemStack item = new ItemStack(Items.STONE);
		Supplier<IStorageWrapper> factory = () -> mock(IStorageWrapper.class);
		IStorageWrapper first = cache.get(world, data, item, 1, 0, factory);

		IStorageWrapper changed = cache.get(world, data, item, 1, 1, factory);
		IStorageWrapper repeated = cache.get(world, data, item, 1, 1, factory);

		assertNotSame(first, changed);
		assertSame(changed, repeated);
	}
	@BeforeAll
	static void initializeItems() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		if (!Items.STONE.builtInRegistryHolder().areComponentsBound()) {
			Items.STONE.builtInRegistryHolder().bindComponents(DataComponentMap.EMPTY);
		}
	}

	@Test
	void getReusesEquivalentItemsUntilTheirRevisionChanges() {
		StorageItemPreviewCache<IStorageWrapper> cache = new StorageItemPreviewCache<>();
		Object world = new Object();
		Object data = new Object();
		ItemStack item = new ItemStack(Items.STONE);
		AtomicInteger copies = new AtomicInteger();
		Supplier<IStorageWrapper> factory = () -> {
			copies.incrementAndGet();
			return mock(IStorageWrapper.class);
		};

		IStorageWrapper first = cache.get(world, data, item, 1, factory);
		IStorageWrapper repeated = cache.get(world, data, item.copy(), 1, factory);
		IStorageWrapper changed = cache.get(world, data, item, 2, factory);

		assertSame(first, repeated);
		assertNotSame(first, changed);
		assertEquals(2, copies.get());
	}

	@Test
	void getSeparatesItemComponents() {
		StorageItemPreviewCache<IStorageWrapper> cache = new StorageItemPreviewCache<>();
		Object world = new Object();
		Object data = new Object();
		ItemStack item = new ItemStack(Items.STONE);
		ItemStack named = item.copy();
		named.set(DataComponents.CUSTOM_NAME, Component.literal("Different item"));
		Supplier<IStorageWrapper> factory = () -> mock(IStorageWrapper.class);
		IStorageWrapper first = cache.get(world, data, item, 1, factory);

		IStorageWrapper changedComponents = cache.get(world, data, named, 1, factory);

		assertNotSame(first, changedComponents);
		assertSame(first, cache.get(world, data, item, 1, factory));
	}

	@Test
	void getSeparatesItemCounts() {
		StorageItemPreviewCache<IStorageWrapper> cache = new StorageItemPreviewCache<>();
		Object world = new Object();
		Object data = new Object();
		ItemStack item = new ItemStack(Items.STONE);
		Supplier<IStorageWrapper> factory = () -> mock(IStorageWrapper.class);
		IStorageWrapper first = cache.get(world, data, item, 1, factory);

		IStorageWrapper changedCount = cache.get(world, data, item.copyWithCount(2), 1, factory);

		assertNotSame(first, changedCount);
		assertSame(first, cache.get(world, data, item, 1, factory));
	}

	@Test
	void getInvalidatesWhenOnlyTheWorldChanges() {
		StorageItemPreviewCache<IStorageWrapper> cache = new StorageItemPreviewCache<>();
		Object world = new Object();
		Object data = new Object();
		ItemStack item = new ItemStack(Items.STONE);
		Supplier<IStorageWrapper> factory = () -> mock(IStorageWrapper.class);
		IStorageWrapper first = cache.get(world, data, item, 1, factory);
		Object otherWorld = new Object();

		IStorageWrapper changedWorld = cache.get(otherWorld, data, item, 1, factory);

		assertNotSame(first, changedWorld);
		assertSame(changedWorld, cache.get(otherWorld, data, item, 1, factory));
	}

	@Test
	void getInvalidatesWhenOnlyTheDataOwnerChanges() {
		StorageItemPreviewCache<IStorageWrapper> cache = new StorageItemPreviewCache<>();
		Object world = new Object();
		Object data = new Object();
		ItemStack item = new ItemStack(Items.STONE);
		Supplier<IStorageWrapper> factory = () -> mock(IStorageWrapper.class);
		IStorageWrapper first = cache.get(world, data, item, 1, factory);
		Object otherOwner = new Object();

		IStorageWrapper changedOwner = cache.get(world, otherOwner, item, 1, factory);

		assertNotSame(first, changedOwner);
		assertSame(changedOwner, cache.get(world, otherOwner, item, 1, factory));
	}

	@Test
	void getEvictsTheOldestUntouchedEntryWhenCapacityIsExceeded() {
		StorageItemPreviewCache<IStorageWrapper> cache = new StorageItemPreviewCache<>();
		Object world = new Object();
		Object data = new Object();
		AtomicInteger copies = new AtomicInteger();
		Supplier<IStorageWrapper> factory = () -> {
			copies.incrementAndGet();
			return mock(IStorageWrapper.class);
		};
		ItemStack firstItem = new ItemStack(Items.STONE);
		IStorageWrapper first = cache.get(world, data, firstItem, 1, factory);
		ItemStack secondItem = firstItem.copy();
		secondItem.set(DataComponents.CUSTOM_NAME, Component.literal("Item 1"));
		IStorageWrapper second = cache.get(world, data, secondItem, 1, factory);
		for (int index = 2; index < 1024; index++) {
			ItemStack item = firstItem.copy();
			item.set(DataComponents.CUSTOM_NAME, Component.literal("Item " + index));
			cache.get(world, data, item, 1, factory);
		}
		ItemStack overflow = firstItem.copy();
		overflow.set(DataComponents.CUSTOM_NAME, Component.literal("Overflow"));
		assertSame(first, cache.get(world, data, firstItem, 1, factory));

		IStorageWrapper firstOverflow = cache.get(world, data, overflow, 1, factory);
		IStorageWrapper repeatedOverflow = cache.get(world, data, overflow, 1, factory);
		IStorageWrapper repeated = cache.get(world, data, firstItem, 1, factory);

		assertSame(first, repeated);
		assertSame(firstOverflow, repeatedOverflow);
		assertNotSame(second, cache.get(world, data, secondItem, 1, factory));
		assertEquals(1026, copies.get());
	}
}
