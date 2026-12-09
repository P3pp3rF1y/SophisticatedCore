package net.p3pp3rf1y.sophisticatedcore.upgrades.magnet;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.p3pp3rf1y.sophisticatedcore.api.IStorageFluidHandler;
import net.p3pp3rf1y.sophisticatedcore.api.IStorageWrapper;
import net.p3pp3rf1y.sophisticatedcore.init.ModFluids;
import net.p3pp3rf1y.sophisticatedcore.inventory.IItemHandlerSimpleInserter;
import net.p3pp3rf1y.sophisticatedcore.settings.memory.MemorySettingsCategory;
import net.p3pp3rf1y.sophisticatedcore.upgrades.*;
import net.p3pp3rf1y.sophisticatedcore.util.NBTHelper;
import net.p3pp3rf1y.sophisticatedcore.util.XpHelper;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

@SuppressWarnings("PMD.UnnecessaryImport")
public class MagnetUpgradeWrapper extends UpgradeWrapperBase<MagnetUpgradeWrapper, MagnetUpgradeItem>
		implements
			IContentsFilteredUpgrade,
			ITickableUpgrade,
			IPickupResponseUpgrade {
	private static final String PREVENT_REMOTE_MOVEMENT = "PreventRemoteMovement";
	private static final String ALLOW_MACHINE_MOVEMENT = "AllowMachineRemoteMovement";
	private static final int COOLDOWN_TICKS = 10;

	private static long nextTickTime = Long.MIN_VALUE;

	public static void globalPostTick(TickEvent.LevelTickEvent event) {
		if (event.phase != TickEvent.Phase.END || event.level.isClientSide()) {
			return;
		}

		long gameTime = event.level.getGameTime();
		if (gameTime > nextTickTime) {
			nextTickTime = gameTime + COOLDOWN_TICKS;
		}
	}

	public static void onWorldUnload(LevelEvent.Unload evt) {
		nextTickTime = Long.MIN_VALUE;
	}

	private static final int FULL_COOLDOWN_TICKS = 40;
	private final ContentsFilterLogic filterLogic;

	private static final Set<IMagnetPreventionChecker> magnetCheckers = new HashSet<>();

	public static void addMagnetPreventionChecker(IMagnetPreventionChecker checker) {
		magnetCheckers.add(checker);
	}

	public MagnetUpgradeWrapper(IStorageWrapper storageWrapper, ItemStack upgrade, Consumer<ItemStack> upgradeSaveHandler) {
		super(storageWrapper, upgrade, upgradeSaveHandler);
		filterLogic = new ContentsFilterLogic(upgrade, upgradeSaveHandler, upgradeItem.getFilterSlotCount(), storageWrapper::getInventoryHandler,
				storageWrapper.getSettingsHandler().getTypeCategory(MemorySettingsCategory.class));
	}

	private boolean isInCooldown(Level level, @Nullable Entity entity) {
		if (!(entity instanceof Player)) {
			return super.isInCooldown(level);
		}

		return nextTickTime > level.getGameTime();
	}

	@Override
	public ContentsFilterLogic getFilterLogic() {
		return filterLogic;
	}

	@Override
	public ItemStack pickup(Level world, ItemStack stack, boolean simulate) {
		if (!shouldPickupItems() || !filterLogic.matchesFilter(stack)) {
			return stack;
		}

		return storageWrapper.getInventoryForUpgradeProcessing().insertItem(stack, simulate);
	}

	@Override
	public void tick(@Nullable Entity entity, Level world, BlockPos pos) {
		if (isInCooldown(world, entity)) {
			return;
		}

		int cooldown = shouldPickupItems() ? pickupItems(entity, world, pos) : FULL_COOLDOWN_TICKS;

		if (shouldPickupXp() && canFillStorageWithXp()) {
			cooldown = Math.min(cooldown, pickupXpOrbs(entity, world, pos));
		}

		setCooldown(world, cooldown);
	}

	private boolean canFillStorageWithXp() {
		return storageWrapper.getFluidHandler().map(fluidHandler -> simulateXpFill(fluidHandler, ModFluids.XP_STILL.get(), 1) == 1).orElse(false);
	}

	private int pickupXpOrbs(@Nullable Entity entity, Level world, BlockPos pos) {
		List<ExperienceOrb> xpEntities = world.getEntitiesOfClass(ExperienceOrb.class, new AABB(pos).inflate(upgradeItem.getRadius()), e -> true);
		if (xpEntities.isEmpty()) {
			return COOLDOWN_TICKS;
		}

		int cooldown = COOLDOWN_TICKS;
		for (ExperienceOrb xpOrb : xpEntities) {
			if (xpOrb.isAlive() && !canNotPickup(xpOrb, entity) && !tryToFillTank(xpOrb, entity, world)) {
				cooldown = FULL_COOLDOWN_TICKS;
				break;
			}
		}
		return cooldown;
	}

	private boolean tryToFillTank(ExperienceOrb xpOrb, @Nullable Entity entity, Level world) {
		int value = xpOrb.getValue();
		int count = xpOrb.count;
		if (value <= 0 || count <= 0) {
			return false;
		}
		IStorageFluidHandler fluidHandler = storageWrapper.getFluidHandler().orElse(null);
		if (fluidHandler == null) {
			return false;
		}
		Fluid fallbackFluid = ModFluids.XP_STILL.get();

		long totalXp = (long) value * count;
		int xpToTransfer = simulateXpFill(fluidHandler, fallbackFluid, totalXp);
		if (xpToTransfer == 0) {
			return false;
		}

		long remainingXp = totalXp - xpToTransfer;
		ExperienceOrb fragment = null;
		if (remainingXp > value && remainingXp % value != 0) {
			// Reserve the fragment before committing the fill: Forge can cancel entity insertion.
			ExperienceOrb pendingFragment = createFragment(xpOrb, world, (int) (remainingXp % value));
			pendingFragment.count = 0;
			if (world.addFreshEntity(pendingFragment) && pendingFragment.isAlive()) {
				fragment = pendingFragment;
			}

			// The join callback can change the orb or the space available in the tank.
			if (!xpOrb.isAlive() || xpOrb.getValue() != value || xpOrb.count != count) {
				if (fragment != null) {
					fragment.discard();
				}
				return false;
			}
			xpToTransfer = simulateXpFill(fluidHandler, fallbackFluid, xpToTransfer);
			if (fragment == null) {
				xpToTransfer -= xpToTransfer % value;
			}
			if (xpToTransfer == 0) {
				if (fragment != null) {
					fragment.discard();
				}
				return false;
			}
		}

		int amountToTransfer = XpHelper.wholeExperienceToLiquid(xpToTransfer);
		int amountAdded = Math.min(amountToTransfer,
				fluidHandler.fill(ModFluids.EXPERIENCE_TAG, amountToTransfer, fallbackFluid, IFluidHandler.FluidAction.EXECUTE));
		if (amountAdded <= 0) {
			if (fragment != null) {
				fragment.discard();
			}
			return false;
		}

		remainingXp = totalXp - XpHelper.liquidToWholeExperienceRoundedUp(amountAdded);
		updateXpRemainder(xpOrb, world, value, remainingXp, fragment);
		if (entity instanceof Player player) {
			playXpPickupSound(world, player);
		}
		return true;
	}

	private static int simulateXpFill(IStorageFluidHandler fluidHandler, Fluid fallbackFluid, long maxXp) {
		int maxFill = XpHelper.wholeExperienceToLiquid(maxXp);
		int accepted = fluidHandler.fill(ModFluids.EXPERIENCE_TAG, maxFill, fallbackFluid, IFluidHandler.FluidAction.SIMULATE);
		return XpHelper.liquidToWholeExperience(Math.max(0, Math.min(accepted, maxFill)));
	}

	private static ExperienceOrb createFragment(ExperienceOrb xpOrb, Level world, int value) {
		Vec3 pos = xpOrb.position();
		return new ExperienceOrb(world, pos.x(), pos.y(), pos.z(), value);
	}

	private static void updateXpRemainder(ExperienceOrb xpOrb, Level world, int value, long remainingXp, @Nullable ExperienceOrb fragment) {
		int remainingCount = (int) (remainingXp / value);
		int fragmentValue = (int) (remainingXp % value);
		if (remainingXp == 0) {
			xpOrb.discard();
		} else if (remainingCount == 0) {
			xpOrb.count = 1;
			xpOrb.value = fragmentValue;
		} else {
			xpOrb.count = remainingCount;
		}

		if (fragment != null) {
			if (remainingCount > 0 && fragmentValue > 0) {
				fragment.value = fragmentValue;
				fragment.count = 1;
			} else {
				fragment.discard();
			}
		} else if (remainingCount > 0 && fragmentValue > 0) {
			world.addFreshEntity(createFragment(xpOrb, world, fragmentValue));
		}
	}

	private int pickupItems(@Nullable Entity entity, Level world, BlockPos pos) {
		List<ItemEntity> itemEntities = world.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(upgradeItem.getRadius()), e -> true);
		if (itemEntities.isEmpty()) {
			return COOLDOWN_TICKS;
		}

		Player player = entity instanceof Player ? (Player) entity : null;

		int cooldown = FULL_COOLDOWN_TICKS;
		for (ItemEntity itemEntity : itemEntities) {
			if (!itemEntity.isAlive() || itemEntity.pickupDelay == ItemEntity.INFINITE_PICKUP_DELAY || !filterLogic.matchesFilter(itemEntity.getItem())
					|| canNotPickup(itemEntity, entity)) {
				continue;
			}
			if (tryToInsertItem(player, itemEntity)) {
				if (player != null) {
					playItemPickupSound(world, player);
				}
				cooldown = COOLDOWN_TICKS;
			}
		}
		return cooldown;
	}

	@SuppressWarnings("squid:S1764") // this actually isn't a case of identical values being used as both side are random float value thus -1 to 1 as a result
	private static void playItemPickupSound(Level world, @Nonnull Player player) {
		world.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.2F,
				(world.random.nextFloat() - world.random.nextFloat()) * 1.4F + 2.0F);
	}

	@SuppressWarnings("squid:S1764") // this actually isn't a case of identical values being used as both side are random float value thus -1 to 1 as a result
	private static void playXpPickupSound(Level world, @Nonnull Player player) {
		world.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.1F,
				(world.random.nextFloat() - world.random.nextFloat()) * 0.35F + 0.9F);
	}

	private boolean isBlockedBySomething(Entity entity) {
		for (IMagnetPreventionChecker checker : magnetCheckers) {
			if (checker.isBlocked(entity)) {
				return true;
			}
		}
		return false;
	}

	private boolean canNotPickup(Entity pickedUpEntity, @Nullable Entity entity) {
		if (isBlockedBySomething(pickedUpEntity)) {
			return true;
		}

		CompoundTag data = pickedUpEntity.getPersistentData();
		return entity instanceof Player
				? data.contains(PREVENT_REMOTE_MOVEMENT)
				: data.contains(PREVENT_REMOTE_MOVEMENT) && !data.contains(ALLOW_MACHINE_MOVEMENT);
	}

	private boolean tryToInsertItem(@Nullable Player player, ItemEntity itemEntity) {
		ItemStack stack = itemEntity.getItem();
		IItemHandlerSimpleInserter inventory = storageWrapper.getInventoryForUpgradeProcessing();
		ItemStack remaining = inventory.insertItem(stack, true);
		boolean insertedSomething = false;
		if (remaining.getCount() != stack.getCount()) {
			insertedSomething = true;
			ItemStack originalStack = stack.copy();
			Item item = stack.getItem();
			remaining = inventory.insertItem(stack, false);
			int pickedUpCount = originalStack.getCount() - remaining.getCount();
			itemEntity.setItem(remaining);
			if (player != null && pickedUpCount > 0) {
				originalStack.setCount(pickedUpCount);
				ForgeEventFactory.firePlayerItemPickupEvent(player, itemEntity, originalStack);
				player.awardStat(Stats.ITEM_PICKED_UP.get(item), pickedUpCount);
			}
			if (itemEntity.getItem().isEmpty()) {
				itemEntity.discard();
			}
		}
		return insertedSomething;
	}

	public void setPickupItems(boolean pickupItems) {
		NBTHelper.setBoolean(upgrade, "pickupItems", pickupItems);
		save();
	}

	public boolean shouldPickupItems() {
		return supportsItemPickup() && NBTHelper.getBoolean(upgrade, "pickupItems").orElse(true);
	}

	public boolean supportsItemPickup() {
		return storageWrapper.supportsItemContents();
	}

	public void setPickupXp(boolean pickupXp) {
		NBTHelper.setBoolean(upgrade, "pickupXp", pickupXp);
		save();
	}

	public boolean shouldPickupXp() {
		return NBTHelper.getBoolean(upgrade, "pickupXp").orElse(true);
	}
}
