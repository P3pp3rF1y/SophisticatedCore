package net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.jei;

import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandler;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper;
import mezz.jei.api.recipe.types.IRecipeType;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.common.ClientRecipeHelper;
import net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.common.CraftingDisplayVariant;
import net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.common.IRecipeViewerCraftingSpecRecipe;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

public final class CorrelatedCraftingJeiTransfer {
	private CorrelatedCraftingJeiTransfer() {
	}

	public static <C extends AbstractContainerMenu> void registerVanillaHandler(IRecipeTransferRegistration registration, Class<C> menuClass,
			MenuType<C> menuType, int gridStart, int inventoryStart) {
		IRecipeTransferHandlerHelper helper = registration.getTransferHelper();
		IRecipeTransferHandler<C, RecipeHolder<CraftingRecipe>> delegate = helper.createUnregisteredRecipeTransferHandler(
				helper.createBasicRecipeTransferInfo(menuClass, menuType, RecipeTypes.CRAFTING, gridStart, 9, inventoryStart, 36));
		registration.addRecipeTransferHandler(new VanillaHandler<>(delegate), RecipeTypes.CRAFTING);
	}

	static IRecipeSlotsView getDisplayedInputs(IRecipeSlotsView slots) {
		if (slots.getSlotViews().stream().noneMatch(CorrelatedCraftingJeiTransfer::isCorrelatedInput)) {
			return slots;
		}
		List<IRecipeSlotView> snapshot = slots.getSlotViews().stream()
				.map(slot -> isCorrelatedInput(slot) ? new DisplayedSlot(slot, slot.getDisplayedIngredient()) : slot).toList();
		return () -> snapshot;
	}

	private static boolean isCorrelatedInput(IRecipeSlotView slot) {
		return slot.getSlotName().filter(CraftingSpecCategoryExtension::isCorrelatedInput).isPresent();
	}

	static ResourceKey<Recipe<?>> getTransferRecipeId(RecipeHolder<? extends Recipe<?>> recipe, List<IRecipeSlotView> inputs) {
		if (!(recipe.value() instanceof IRecipeViewerCraftingSpecRecipe specRecipe)) {
			return recipe.id();
		}
		List<IRecipeSlotView> correlatedInputs = inputs.stream().filter(CorrelatedCraftingJeiTransfer::isCorrelatedInput).toList();
		if (!correlatedInputs.isEmpty()) {
			return specRecipe.variants().stream().filter(variant -> variant.recipeId().isPresent())
					.filter(variant -> correlatedInputs.stream().allMatch(slot -> matchesInput(slot, variant))).findFirst()
					.map(specRecipe.spec()::transferRecipeId).map(ClientRecipeHelper::recipeKey)
					.orElseGet(() -> ClientRecipeHelper.recipeKey(specRecipe.spec().transferRecipeId()));
		}
		return ClientRecipeHelper.recipeKey(specRecipe.spec().transferRecipeId());
	}

	private static boolean matchesInput(IRecipeSlotView slot, CraftingDisplayVariant variant) {
		int index = CraftingSpecCategoryExtension.getCorrelatedInputIndex(slot.getSlotName().orElseThrow());
		return ItemStack.isSameItemSameComponents(variant.inputs().get(index), slot.getDisplayedIngredient(VanillaTypes.ITEM_STACK).orElse(ItemStack.EMPTY));
	}

	private record DisplayedSlot(IRecipeSlotView slot, Optional<ITypedIngredient<?>> displayed) implements IRecipeSlotView {
		@Override
		public Stream<ITypedIngredient<?>> getAllIngredients() {
			return displayed.stream();
		}

		@Override
		public List<ITypedIngredient<?>> getAllIngredientsList() {
			return displayed.stream().toList();
		}

		@Override
		public Optional<ITypedIngredient<?>> getDisplayedIngredient() {
			return displayed;
		}

		@Override
		public Stream<ITypedIngredient<?>> getDisplayedIngredients() {
			return displayed.stream();
		}

		@Override
		public Optional<TagKey<?>> getTagKey() {
			return Optional.empty();
		}

		@Override
		public RecipeIngredientRole getRole() {
			return slot.getRole();
		}

		@Override
		public Optional<String> getSlotName() {
			return slot.getSlotName();
		}

		@Override
		public void drawHighlight(GuiGraphicsExtractor graphics, int color) {
			slot.drawHighlight(graphics, color);
		}
	}

	private record VanillaHandler<C extends AbstractContainerMenu>(
			IRecipeTransferHandler<C, RecipeHolder<CraftingRecipe>> delegate) implements IRecipeTransferHandler<C, RecipeHolder<CraftingRecipe>> {
		@Override
		public Class<? extends C> getContainerClass() {
			return delegate.getContainerClass();
		}

		@Override
		public Optional<MenuType<C>> getMenuType() {
			return delegate.getMenuType();
		}

		@Override
		public IRecipeType<RecipeHolder<CraftingRecipe>> getRecipeType() {
			return RecipeTypes.CRAFTING;
		}

		@Nullable
		@Override
		public IRecipeTransferError transferRecipe(C container, RecipeHolder<CraftingRecipe> recipe, IRecipeSlotsView slots, Player player, boolean maxTransfer,
				boolean doTransfer) {
			return delegate.transferRecipe(container, recipe, getDisplayedInputs(slots), player, maxTransfer, doTransfer);
		}
	}
}
