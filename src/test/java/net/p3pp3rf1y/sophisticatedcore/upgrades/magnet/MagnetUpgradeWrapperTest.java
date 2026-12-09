package net.p3pp3rf1y.sophisticatedcore.upgrades.magnet;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.p3pp3rf1y.sophisticatedcore.api.IStorageFluidHandler;
import net.p3pp3rf1y.sophisticatedcore.api.IStorageWrapper;
import net.p3pp3rf1y.sophisticatedcore.init.ModCoreDataComponents;
import net.p3pp3rf1y.sophisticatedcore.init.ModFluids;
import net.p3pp3rf1y.sophisticatedcore.settings.SettingsHandler;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedConstruction;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@Isolated
class MagnetUpgradeWrapperTest {
	@BeforeAll
	static void setup() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@ParameterizedTest
	@CsvSource({"7, 1, 140", "7, 30, 4200", "17, 10, 3400"})
	void tickCollectsEveryMemberWhenTheTankCanFitIt(int value, int count, int amount) throws ReflectiveOperationException {
		Fixture fixture = createFixture(value, count, 10_000);
		when(fixture.handler().fill(ModFluids.EXPERIENCE_TAG, amount, Fluids.WATER, FluidAction.EXECUTE)).thenReturn(amount);

		tick(fixture);

		verify(fixture.handler()).fill(ModFluids.EXPERIENCE_TAG, amount, Fluids.WATER, FluidAction.EXECUTE);
		verify(fixture.orb()).discard();
		verify(fixture.level(), never()).addFreshEntity(any());
	}

	@ParameterizedTest
	@CsvSource({"0", "19"})
	void tickLeavesOrbWhenTheTankCannotAcceptOneXp(int capacity) throws ReflectiveOperationException {
		Fixture fixture = createFixture(7, 30, capacity);

		tick(fixture);

		verify(fixture.handler(), never()).fill(eq(ModFluids.EXPERIENCE_TAG), anyInt(), eq(Fluids.WATER), eq(FluidAction.EXECUTE));
		verify(fixture.orb(), never()).discard();
		assertEquals(7, fixture.orb().getValue());
		assertEquals(30, fixture.orb().count);
	}

	@Test
	void tickReusesTheSinglePartialOrbOnLaterTicks() throws ReflectiveOperationException {
		Fixture fixture = createFixture(7, 1, 59);
		when(fixture.handler().fill(ModFluids.EXPERIENCE_TAG, 40, Fluids.WATER, FluidAction.EXECUTE)).thenReturn(40);

		tick(fixture);
		assertEquals(5, fixture.orb().getValue());
		when(fixture.level().getGameTime()).thenReturn(fixture.wrapper().getCooldownTime());
		tick(fixture);

		verify(fixture.handler(), times(2)).fill(ModFluids.EXPERIENCE_TAG, 40, Fluids.WATER, FluidAction.EXECUTE);
		verify(fixture.level(), never()).addFreshEntity(any());
		verify(fixture.orb(), never()).discard();
		assertEquals(3, fixture.orb().getValue());
		assertEquals(1, fixture.orb().count);
	}

	@ParameterizedTest
	@CsvSource({"200, 4", "180, 5"})
	void tickRetainsWholeMembersAndExactMixedRemainder(int amountAdded, int fragmentValue) throws ReflectiveOperationException {
		Fixture fixture = createFixture(7, 3, 211);
		ArgumentCaptor<ExperienceOrb> spawned = ArgumentCaptor.forClass(ExperienceOrb.class);
		when(fixture.level().addFreshEntity(any(ExperienceOrb.class))).thenReturn(true);
		when(fixture.handler().fill(ModFluids.EXPERIENCE_TAG, 200, Fluids.WATER, FluidAction.EXECUTE)).thenReturn(amountAdded);

		tick(fixture);

		verify(fixture.handler()).fill(ModFluids.EXPERIENCE_TAG, 200, Fluids.WATER, FluidAction.EXECUTE);
		verify(fixture.level()).addFreshEntity(spawned.capture());
		verify(fixture.orb(), never()).discard();
		assertEquals(7, fixture.orb().getValue());
		assertEquals(1, fixture.orb().count);
		verify(spawned.getValue(), never()).discard();
		assertEquals(fragmentValue, spawned.getValue().getValue());
		assertEquals(1, spawned.getValue().count);
	}

	@Test
	void tickBoundsFillBeforeConvertingOverflowingTotalExperience() throws ReflectiveOperationException {
		int boundedAmount = 2_147_483_640;
		Fixture fixture = createFixture(2, Integer.MAX_VALUE, Integer.MAX_VALUE);
		when(fixture.handler().fill(ModFluids.EXPERIENCE_TAG, boundedAmount, Fluids.WATER, FluidAction.EXECUTE)).thenReturn(boundedAmount);

		tick(fixture);

		verify(fixture.handler()).fill(ModFluids.EXPERIENCE_TAG, boundedAmount, Fluids.WATER, FluidAction.SIMULATE);
		verify(fixture.handler()).fill(ModFluids.EXPERIENCE_TAG, boundedAmount, Fluids.WATER, FluidAction.EXECUTE);
		verify(fixture.orb(), never()).discard();
		assertEquals(2, fixture.orb().getValue());
		assertEquals(Integer.MAX_VALUE - boundedAmount / 40, fixture.orb().count);
	}

	@Test
	void tickCollectsOnlyWholeMembersWhenFragmentInsertionIsCanceled() throws ReflectiveOperationException {
		Fixture fixture = createFixture(7, 3, 211);
		when(fixture.handler().fill(ModFluids.EXPERIENCE_TAG, 140, Fluids.WATER, FluidAction.EXECUTE)).thenReturn(140);

		tick(fixture);

		verify(fixture.level()).addFreshEntity(any(ExperienceOrb.class));
		verify(fixture.handler()).fill(ModFluids.EXPERIENCE_TAG, 140, Fluids.WATER, FluidAction.EXECUTE);
		verify(fixture.orb(), never()).discard();
		assertEquals(7, fixture.orb().getValue());
		assertEquals(2, fixture.orb().count);
	}

	@Test
	void tickRemovesProvisionalFragmentWhenExecuteAcceptsNothing() throws ReflectiveOperationException {
		Fixture fixture = createFixture(7, 3, 211);
		ArgumentCaptor<ExperienceOrb> spawned = ArgumentCaptor.forClass(ExperienceOrb.class);
		when(fixture.level().addFreshEntity(any(ExperienceOrb.class))).thenReturn(true);

		tick(fixture);

		verify(fixture.handler()).fill(ModFluids.EXPERIENCE_TAG, 200, Fluids.WATER, FluidAction.EXECUTE);
		verify(fixture.level()).addFreshEntity(spawned.capture());
		verify(spawned.getValue()).discard();
		verify(fixture.orb(), never()).discard();
		assertEquals(7, fixture.orb().getValue());
		assertEquals(3, fixture.orb().count);
	}

	private static Fixture createFixture(int value, int count, int capacity) {
		Level level = mock(Level.class);
		ExperienceOrb orb = mock(ExperienceOrb.class);
		configureOrb(orb, value);
		orb.count = count;
		CompoundTag persistentData = new CompoundTag();
		when(orb.getPersistentData()).thenReturn(persistentData);
		when(orb.position()).thenReturn(Vec3.ZERO);
		when(level.getEntitiesOfClass(eq(ExperienceOrb.class), any(), any())).thenReturn(List.of(orb));

		IStorageFluidHandler handler = mock(IStorageFluidHandler.class);
		when(handler.fill(eq(ModFluids.EXPERIENCE_TAG), anyInt(), eq(Fluids.WATER), eq(FluidAction.SIMULATE)))
				.thenAnswer(invocation -> Math.min(capacity, invocation.<Integer>getArgument(1)));
		IStorageWrapper storage = mock(IStorageWrapper.class);
		SettingsHandler settings = mock(SettingsHandler.class);
		when(storage.getSettingsHandler()).thenReturn(settings);
		when(storage.getFluidHandler()).thenReturn(Optional.of(handler));
		ItemStack upgrade = mock(ItemStack.class);
		MagnetUpgradeItem item = mock(MagnetUpgradeItem.class);
		when(upgrade.getItem()).thenReturn(item);
		when(upgrade.getOrDefault(ModCoreDataComponents.PICKUP_XP, true)).thenReturn(true);
		return new Fixture(new MagnetUpgradeWrapper(storage, upgrade, stack -> {
		}), level, orb, handler);
	}

	private static void configureOrb(ExperienceOrb orb, int value) {
		orb.value = value;
		orb.count = 1;
		when(orb.getValue()).thenAnswer(invocation -> orb.value);
		when(orb.isAlive()).thenReturn(true);
	}

	private static void tick(Fixture fixture) throws ReflectiveOperationException {
		Field fluidHolder = DeferredHolder.class.getDeclaredField("holder");
		fluidHolder.setAccessible(true);
		Object previous = fluidHolder.get(ModFluids.XP_STILL);
		fluidHolder.set(ModFluids.XP_STILL, Holder.direct(Fluids.WATER));
		try (MockedConstruction<ExperienceOrb> ignored = mockConstruction(ExperienceOrb.class,
				(orb, context) -> configureOrb(orb, (int) context.arguments().get(4)))) {
			fixture.wrapper().tick(null, fixture.level(), BlockPos.ZERO);
		} finally {
			fluidHolder.set(ModFluids.XP_STILL, previous);
		}
	}

	private record Fixture(MagnetUpgradeWrapper wrapper, Level level, ExperienceOrb orb, IStorageFluidHandler handler) {
	}
}
