package net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.jei;

import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IStackHelper;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandler;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper;
import mezz.jei.common.transfer.RecipeTransferOperationsResult;
import mezz.jei.common.transfer.RecipeTransferUtil;
import mezz.jei.common.transfer.TransferOperation;
import mezz.jei.common.util.StringUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.p3pp3rf1y.sophisticatedcore.SophisticatedCore;
import net.p3pp3rf1y.sophisticatedcore.common.gui.ICraftingContainer;
import net.p3pp3rf1y.sophisticatedcore.common.gui.StorageContainerMenuBase;
import net.p3pp3rf1y.sophisticatedcore.common.gui.UpgradeContainerBase;
import net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.common.CraftingContainerRecipeTransferHandlerServer;
import net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.common.SlotTransfer;
import org.jspecify.annotations.Nullable;

import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public abstract class JeiCraftingContainerRecipeTransferHandlerBase<C extends StorageContainerMenuBase<?>, R extends RecipeHolder<? extends Recipe<?>>>
		implements
			IRecipeTransferHandler<C, R> {
	private final IRecipeTransferHandlerHelper handlerHelper;
	private final IStackHelper stackHelper;

	protected JeiCraftingContainerRecipeTransferHandlerBase(IRecipeTransferHandlerHelper handlerHelper, IStackHelper stackHelper) {
		this.handlerHelper = handlerHelper;
		this.stackHelper = stackHelper;
	}

	@Override
	public Optional<MenuType<C>> getMenuType() {
		return Optional.empty();
	}

	@Nullable
	@Override
	public IRecipeTransferError transferRecipe(C container, R recipe, IRecipeSlotsView recipeSlots, Player player, boolean maxTransfer, boolean doTransfer) {
		if (!handlerHelper.recipeTransferHasServerSupport()) {
			return handlerHelper.createUserErrorWithTooltip(Component.translatable("jei.tooltip.error.recipe.transfer.no.server"));
		}

		Optional<? extends UpgradeContainerBase<?, ?>> potentialCraftingContainer = container.getOpenOrFirstCraftingContainer(recipe.value().getType());
		if (potentialCraftingContainer.isEmpty()) {
			return handlerHelper.createInternalError();
		}

		UpgradeContainerBase<?, ?> openOrFirstCraftingContainer = potentialCraftingContainer.get();

		List<Slot> craftingSlots = Collections
				.unmodifiableList(openOrFirstCraftingContainer instanceof ICraftingContainer cc ? cc.getRecipeSlots() : Collections.emptyList());
		List<Slot> inventorySlots = container.slots.stream().filter(s -> CraftingContainerRecipeTransferHandlerServer.isInventorySlot(container, player, s))
				.toList();
		if (!validateTransferInfo(container, craftingSlots, inventorySlots)) {
			return handlerHelper.createInternalError();
		}
		List<IRecipeSlotView> inputItemSlotViews = CorrelatedCraftingJeiTransfer.getDisplayedInputs(recipeSlots).getSlotViews(RecipeIngredientRole.INPUT);
		if (!validateRecipeView(container, craftingSlots, inputItemSlotViews)) {
			return handlerHelper.createInternalError();
		}

		InventoryState inventoryState = getInventoryState(craftingSlots, inventorySlots, player, container);
		if (inventoryState == null) {
			return handlerHelper.createInternalError();
		}

		// check if we have enough inventory space to shuffle items around to their final locations
		int inputCount = (int) inputItemSlotViews.stream().filter(slot -> !slot.isEmpty()).count();
		if (!inventoryState.hasRoom(inputCount)) {
			Component message = Component.translatable("jei.tooltip.error.recipe.transfer.inventory.full");
			return handlerHelper.createUserErrorWithTooltip(message);
		}

		RecipeTransferOperationsResult transferOperations = RecipeTransferUtil.getRecipeTransferOperations(stackHelper, inventoryState.availableItemStacks,
				inputItemSlotViews, craftingSlots);

		if (!transferOperations.missingItems.isEmpty()) {
			Component message = Component.translatable("jei.tooltip.error.recipe.transfer.missing");
			return handlerHelper.createUserErrorForMissingSlots(message, transferOperations.missingItems);
		}

		if (!validateTransferOperations(container, transferOperations.results, craftingSlots, inventorySlots)) {
			return handlerHelper.createInternalError();
		}

		List<Integer> craftingSlotIndexes = craftingSlots.stream().map(s -> s.index).sorted().toList();
		List<Integer> inventorySlotIndexes = inventorySlots.stream().map(s -> s.index).sorted().toList();

		if (doTransfer) {
			if (!openOrFirstCraftingContainer.isOpen()) {
				container.getOpenContainer().ifPresent(c -> {
					c.setIsOpen(false);
					container.setOpenTabId(-1);
				});
				openOrFirstCraftingContainer.setIsOpen(true);
				container.setOpenTabId(openOrFirstCraftingContainer.getUpgradeContainerId());
			}
			Identifier recipeTypeId = BuiltInRegistries.RECIPE_TYPE.getKey(recipe.value().getType());
			if (recipeTypeId != null) {
				ResourceKey<Recipe<?>> recipeId = CorrelatedCraftingJeiTransfer.getTransferRecipeId(recipe, inputItemSlotViews);
				JeiTransferRecipePayload packet = new JeiTransferRecipePayload(recipeId, recipeTypeId, toSlotTransfers(transferOperations.results),
						craftingSlotIndexes, inventorySlotIndexes, maxTransfer);
				ClientPacketDistributor.sendToServer(packet);
			}
		}

		return null;
	}

	private List<SlotTransfer> toSlotTransfers(List<TransferOperation> transferOperations) {
		return transferOperations.stream().map(to -> new SlotTransfer(to.inventorySlotId(), to.craftingSlotId(), getTransferCount(to))).toList();
	}

	private int getTransferCount(TransferOperation transferOperation) {
		try {
			return (int) TransferOperation.class.getMethod("count").invoke(transferOperation);
		} catch (ReflectiveOperationException | ClassCastException e) {
			return 1;
		}
	}

	private boolean validateTransferOperations(C container, Collection<TransferOperation> transferOperations, Collection<Slot> craftingSlots,
			Collection<Slot> inventorySlots) {
		List<Integer> invalidOperationSlotIndexes = transferOperations.stream().flatMap(op -> Stream.of(op.inventorySlotId(), op.craftingSlotId())).distinct()
				.filter(slotId -> !isValidSlotId(container, slotId)).toList();
		if (!invalidOperationSlotIndexes.isEmpty()) {
			SophisticatedCore.LOGGER.error("Transfer request has invalid slot ids in its transfer operations: {}",
					StringUtil.intsToString(invalidOperationSlotIndexes));
			return false;
		}

		Set<Integer> craftingSlotIndexes = craftingSlots.stream().map(s -> s.index).collect(Collectors.toSet());
		Set<Integer> inventorySlotIndexes = inventorySlots.stream().map(s -> s.index).collect(Collectors.toSet());

		List<Integer> invalidRecipeIndexes = transferOperations.stream().map(op -> op.craftingSlot(container).index)
				.filter(s -> !craftingSlotIndexes.contains(s)).toList();
		if (!invalidRecipeIndexes.isEmpty()) {
			SophisticatedCore.LOGGER.error(
					"Transfer request has invalid slots for the destination of the recipe, the slots are not included in the list of crafting slots. {}",
					StringUtil.intsToString(invalidRecipeIndexes));
			return false;
		}

		List<Integer> invalidInventorySlotIndexes = transferOperations.stream().map(op -> op.inventorySlot(container).index)
				.filter(s -> !inventorySlotIndexes.contains(s) && !craftingSlotIndexes.contains(s)).toList();
		if (!invalidInventorySlotIndexes.isEmpty()) {
			SophisticatedCore.LOGGER.error(
					"Transfer request has invalid source slots for the inventory stacks for the recipe, the slots are not included in the list of inventory slots or crafting slots. {}",
					StringUtil.intsToString(invalidInventorySlotIndexes));
			return false;
		}

		Set<Integer> overlappingSlots = inventorySlotIndexes.stream().filter(craftingSlotIndexes::contains).collect(Collectors.toSet());
		if (!overlappingSlots.isEmpty()) {
			SophisticatedCore.LOGGER.error("Transfer request has invalid slots, inventorySlots and craftingSlots should not share any slot, but both have: {}",
					StringUtil.intsToString(overlappingSlots));
			return false;
		}

		List<Integer> invalidFakeSlots = Stream.concat(craftingSlots.stream(), inventorySlots.stream()).filter(Slot::isFake).map(slot -> slot.index).toList();
		if (!invalidFakeSlots.isEmpty()) {
			SophisticatedCore.LOGGER.error("Transfer request has invalid slots, they are fake slots (recipe outputs): {}",
					StringUtil.intsToString(invalidFakeSlots));
			return false;
		}

		return true;
	}

	private boolean isValidSlotId(C container, int slotId) {
		return slotId >= 0 && slotId < container.getTotalSlotsNumber();
	}

	private boolean validateTransferInfo(C container, List<Slot> craftingSlots, List<Slot> inventorySlots) {
		Collection<Integer> craftingSlotIndexes = slotIndexes(craftingSlots);
		Collection<Integer> inventorySlotIndexes = slotIndexes(inventorySlots);
		ArrayList<Slot> allSlots = new ArrayList<>(container.slots);
		allSlots.addAll(container.upgradeSlots);
		Collection<Integer> containerSlotIndexes = slotIndexes(allSlots);

		if (!containerSlotIndexes.containsAll(craftingSlotIndexes)) {
			SophisticatedCore.LOGGER.error(
					"Recipe Transfer helper {} does not work for container {}. "
							+ "The Recipes Transfer Helper references crafting slot indexes [{}] that are not found in the inventory container slots [{}]",
					this::getClass, container::getClass, () -> StringUtil.intsToString(craftingSlotIndexes),
					() -> StringUtil.intsToString(containerSlotIndexes));
			return false;
		}

		if (!containerSlotIndexes.containsAll(inventorySlotIndexes)) {
			SophisticatedCore.LOGGER.error(
					"Recipe Transfer helper {} does not work for container {}. "
							+ "The Recipes Transfer Helper references inventory slot indexes [{}] that are not found in the inventory container slots [{}]",
					this::getClass, container::getClass, () -> StringUtil.intsToString(inventorySlotIndexes),
					() -> StringUtil.intsToString(containerSlotIndexes));
			return false;
		}

		return true;
	}

	private boolean validateRecipeView(C container, List<Slot> craftingSlots, List<IRecipeSlotView> inputSlots) {
		if (inputSlots.size() > craftingSlots.size()) {
			SophisticatedCore.LOGGER.error(
					"Recipe View {} does not work for container {}. "
							+ "The Recipe View has more input slots ({}) than the number of inventory crafting slots ({})",
					getClass(), container.getClass(), inputSlots.size(), craftingSlots.size());
			return false;
		}

		return true;
	}

	@Nullable
	private InventoryState getInventoryState(Collection<Slot> craftingSlots, Collection<Slot> inventorySlots, Player player, C container) {
		Map<Slot, ItemStack> availableItemStacks = new HashMap<>();
		int filledCraftSlotCount = 0;
		int emptySlotCount = 0;

		for (Slot slot : craftingSlots) {
			final ItemStack stack = slot.getItem();
			if (!stack.isEmpty()) {
				if (!slot.mayPickup(player)) {
					SophisticatedCore.LOGGER.error("Recipe Transfer helper {} does not work for container {}. "
							+ "The Player is not able to move items out of Crafting Slot number {}", getClass(), container.getClass(), slot.index);
					return null;
				}
				filledCraftSlotCount++;
				availableItemStacks.put(slot, stack.copy());
			}
		}

		for (Slot slot : inventorySlots) {
			final ItemStack stack = slot.getItem();
			if (!stack.isEmpty()) {
				if (!slot.mayPickup(player)) {
					SophisticatedCore.LOGGER.error("Recipe Transfer helper {} does not work for container {}. "
							+ "The Player is not able to move items out of Inventory Slot number {}", getClass(), container.getClass(), slot.index);
					return null;
				}
				availableItemStacks.put(slot, stack.copy());
			} else {
				emptySlotCount++;
			}
		}

		return new InventoryState(availableItemStacks, filledCraftSlotCount, emptySlotCount);
	}

	private Set<Integer> slotIndexes(Collection<Slot> slots) {
		return slots.stream().map(s -> s.index).collect(Collectors.toSet());
	}

	public record InventoryState(Map<Slot, ItemStack> availableItemStacks, int filledCraftSlotCount, int emptySlotCount) {
		/**
		 * check if we have enough inventory space to shuffle items around to their final locations
		 */
		public boolean hasRoom(int inputCount) {
			return filledCraftSlotCount - inputCount <= emptySlotCount;
		}
	}

}
