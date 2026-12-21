package net.p3pp3rf1y.sophisticatedcore.upgrades.feeding;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.network.PacketDistributor;
import net.p3pp3rf1y.sophisticatedcore.api.IStorageWrapper;
import net.p3pp3rf1y.sophisticatedcore.inventory.ITrackedContentsItemResourceHandler;
import net.p3pp3rf1y.sophisticatedcore.network.EmitConsumableClientParticlesAndSoundsPayload;
import net.p3pp3rf1y.sophisticatedcore.upgrades.FilterLogic;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyFloat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class FeedingUpgradeWrapperTest {
	@BeforeAll
	static void bootstrap() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void tickNotifiesFedPlayerOfEatingAndBurpWhenFoodUseSucceeds() {
		try (MockedConstruction<FilterLogic> filters = mockConstruction(FilterLogic.class,
				(filter, context) -> when(filter.matchesFilter(any(ItemStack.class))).thenReturn(true));
				MockedStatic<PacketDistributor> packets = mockStatic(PacketDistributor.class);
				MockedStatic<EventHooks> events = mockStatic(EventHooks.class)) {
			Fixture fixture = new Fixture(InteractionResult.CONSUME, 16);
			events.when(() -> EventHooks.onItemUseFinish(eq(fixture.player), any(ItemStack.class), eq(0), any(ItemStack.class))).thenReturn(ItemStack.EMPTY);
			ArgumentCaptor<EmitConsumableClientParticlesAndSoundsPayload> payload = ArgumentCaptor
					.forClass(EmitConsumableClientParticlesAndSoundsPayload.class);
			ArgumentCaptor<ClientboundSoundPacket> sound = ArgumentCaptor.forClass(ClientboundSoundPacket.class);

			fixture.wrapper.tick(fixture.player, fixture.level, BlockPos.ZERO);

			packets.verify(() -> PacketDistributor.sendToPlayer(eq(fixture.player), payload.capture()));
			assertEquals(1, payload.getValue().stack().getCount());
			assertSame(fixture.foodItem, payload.getValue().stack().getItem());
			assertTrue(fixture.consumed.isEmpty());
			assertEquals(1, fixture.food.getCount());
			assertSame(fixture.originalHand, fixture.playerItems.get(0));
			verify(fixture.inventory).setStackInSlot(0, fixture.food);

			verify(fixture.connection).send(sound.capture());
			assertSame(SoundEvents.PLAYER_BURP, sound.getValue().getSound().value());
			assertSame(SoundSource.PLAYERS, sound.getValue().getSource());
			assertEquals(0.5F, sound.getValue().getVolume());
			assertTrue(sound.getValue().getPitch() >= 0.9F && sound.getValue().getPitch() <= 1.0F);
			verify(fixture.level, never()).playSound(any(), anyDouble(), anyDouble(), anyDouble(), any(SoundEvent.class), any(SoundSource.class), anyFloat(),
					anyFloat());
		}
	}

	@Test
	void tickPreservesFoodAndSendsNoEffectsWhenFoodUseIsRejected() {
		try (MockedConstruction<FilterLogic> filters = mockConstruction(FilterLogic.class,
				(filter, context) -> when(filter.matchesFilter(any(ItemStack.class))).thenReturn(true));
				MockedStatic<PacketDistributor> packets = mockStatic(PacketDistributor.class)) {
			Fixture fixture = new Fixture(InteractionResult.PASS, 16);

			fixture.wrapper.tick(fixture.player, fixture.level, BlockPos.ZERO);

			packets.verifyNoInteractions();
			verifyNoInteractions(fixture.connection);
			assertEquals(2, fixture.food.getCount());
			assertSame(fixture.originalHand, fixture.playerItems.get(0));
			verify(fixture.inventory, never()).setStackInSlot(0, fixture.food);
		}
	}

	@Test
	void tickSkipsFeedingAndSendsNoEffectsWhenPlayerIsFull() {
		try (MockedStatic<PacketDistributor> packets = mockStatic(PacketDistributor.class)) {
			Fixture fixture = new Fixture(InteractionResult.CONSUME, 20);

			fixture.wrapper.tick(fixture.player, fixture.level, BlockPos.ZERO);

			packets.verifyNoInteractions();
			verifyNoInteractions(fixture.connection);
			assertEquals(2, fixture.food.getCount());
			verify(fixture.storage, never()).getInventoryForUpgradeProcessing();
		}
	}

	@Test
	void tickPreservesFoodAndSendsNoEffectsWhenFoodIsFilteredOut() {
		try (MockedConstruction<FilterLogic> filters = mockConstruction(FilterLogic.class);
				MockedStatic<PacketDistributor> packets = mockStatic(PacketDistributor.class)) {
			Fixture fixture = new Fixture(InteractionResult.CONSUME, 16);

			fixture.wrapper.tick(fixture.player, fixture.level, BlockPos.ZERO);

			packets.verifyNoInteractions();
			verifyNoInteractions(fixture.connection);
			assertEquals(2, fixture.food.getCount());
			verify(fixture.inventory, never()).setStackInSlot(0, fixture.food);
		}
	}

	private static class Fixture {
		private final IStorageWrapper storage = mock(IStorageWrapper.class);
		private final ITrackedContentsItemResourceHandler inventory = mock(ITrackedContentsItemResourceHandler.class);
		private final ServerPlayer player = mock(ServerPlayer.class);
		private final ServerGamePacketListenerImpl connection = mock(ServerGamePacketListenerImpl.class);
		private final Level level = mock(Level.class);
		private final ItemStack originalHand = mock(ItemStack.class);
		private final NonNullList<ItemStack> playerItems = NonNullList.withSize(36, ItemStack.EMPTY);
		private final Item foodItem = mock(Item.class);
		private final ItemStack food = createStack(foodItem, 2);
		private final ItemStack consumed = createStack(foodItem, 1);
		private final FeedingUpgradeWrapper wrapper;

		private Fixture(InteractionResult useResult, int foodLevel) {
			player.connection = connection;
			when(player.getRandom()).thenReturn(RandomSource.create(1));
			when(player.getSoundSource()).thenReturn(SoundSource.PLAYERS);
			FeedingUpgradeItem upgradeItem = mock(FeedingUpgradeItem.class);
			ItemStack upgrade = mock(ItemStack.class);
			when(upgrade.getItem()).thenReturn(upgradeItem);
			wrapper = new FeedingUpgradeWrapper(storage, upgrade, stack -> {
			});

			FoodProperties properties = mock(FoodProperties.class);
			when(properties.nutrition()).thenReturn(4);
			when(food.get(DataComponents.FOOD)).thenReturn(properties);
			when(food.copy()).thenReturn(consumed);
			when(consumed.use(level, player, InteractionHand.MAIN_HAND)).thenReturn(useResult);
			when(foodItem.finishUsingItem(consumed, level, player)).thenAnswer(invocation -> {
				consumed.setCount(0);
				return ItemStack.EMPTY;
			});

			FoodData foodData = mock(FoodData.class);
			when(foodData.getFoodLevel()).thenReturn(foodLevel);
			when(player.getFoodData()).thenReturn(foodData);
			when(player.getMainHandItem()).thenReturn(originalHand);
			Inventory playerInventory = mock(Inventory.class);
			playerItems.set(0, originalHand);
			when(playerInventory.getNonEquipmentItems()).thenReturn(playerItems);
			when(player.getInventory()).thenReturn(playerInventory);
			when(storage.getInventoryForUpgradeProcessing()).thenReturn(inventory);
			when(inventory.size()).thenReturn(1);
			when(inventory.getStackInSlot(0)).thenReturn(food);
		}

		private static ItemStack createStack(Item item, int initialCount) {
			ItemStack stack = mock(ItemStack.class);
			AtomicInteger count = new AtomicInteger(initialCount);
			when(stack.getItem()).thenReturn(item);
			when(stack.getCount()).thenAnswer(invocation -> count.get());
			when(stack.isEmpty()).thenAnswer(invocation -> count.get() == 0);
			doAnswer(invocation -> {
				count.set(invocation.getArgument(0));
				return null;
			}).when(stack).setCount(anyInt());
			doAnswer(invocation -> {
				count.addAndGet(-invocation.<Integer>getArgument(0));
				return null;
			}).when(stack).shrink(anyInt());
			when(stack.copy()).thenAnswer(invocation -> createStack(item, count.get()));
			return stack;
		}
	}
}
