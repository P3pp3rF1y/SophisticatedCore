package net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.jei;

import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.ingredient.ICraftingGridHelper;
import mezz.jei.api.gui.ingredient.IRecipeSlotDrawable;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.category.extensions.vanilla.crafting.ICraftingCategoryExtension;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.common.CraftingDisplaySpec;
import net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.common.CraftingDisplayVariant;
import net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.common.IRecipeViewerCraftingSpecRecipe;
import net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.common.SourceResultFocusBehavior;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;

public class CraftingSpecCategoryExtension<R extends CraftingRecipe> implements ICraftingCategoryExtension {
	private static final String CORRELATED_INPUT_PREFIX = "sophisticatedcore.correlated_input.";
	private final R recipe;
	private final Function<R, CraftingDisplaySpec> specFactory;
	private final Predicate<ItemStack> focusedStackPredicate;

	public CraftingSpecCategoryExtension(R recipe, Function<R, CraftingDisplaySpec> specFactory, Predicate<ItemStack> focusedStackPredicate) {
		this.recipe = recipe;
		this.specFactory = specFactory;
		this.focusedStackPredicate = focusedStackPredicate;
	}

	@Override
	public void setRecipe(IRecipeLayoutBuilder builder, ICraftingGridHelper craftingGridHelper, IFocusGroup focuses) {
		CraftingDisplaySpec spec = specFactory.apply(recipe);
		List<CraftingDisplayVariant> variants = getVariants(spec, focuses);
		List<List<ItemStack>> inputs = spec.getInputSlots(variants);
		List<ItemStack> outputs = spec.getOutputStacks(variants);
		boolean correlated = spec.hasCorrelatedVariants();
		if (correlated) {
			inputs = inputs.stream().map(CraftingSpecCategoryExtension::collapseConstantSlot).toList();
			outputs = collapseConstantSlot(outputs);
		}
		List<IRecipeSlotBuilder> inputSlots = craftingGridHelper.createAndSetInputs(builder, inputs, spec.width(), spec.height());
		IRecipeSlotBuilder outputSlot = craftingGridHelper.createAndSetOutputs(builder, outputs);
		if (correlated) {
			if (spec.shapeless()) {
				builder.setShapeless();
			}
			for (int index = 0; index < inputs.size(); index++) {
				inputSlots.get(craftingGridIndex(index, spec.width(), spec.height())).setSlotName(CORRELATED_INPUT_PREFIX + index);
			}
			return;
		}
		if (spec.focusBehavior() instanceof SourceResultFocusBehavior sourceResultFocusBehavior
				&& sourceResultFocusBehavior.sourceInputIndex() < inputSlots.size()) {
			List<ItemStack> sourceStacks = spec.getInputSlots(variants).get(sourceResultFocusBehavior.sourceInputIndex());
			List<ItemStack> outputStacks = spec.getOutputStacks(variants);
			if (sourceStacks.size() == 1 && outputStacks.size() == 1) {
				builder.createFocusLink(inputSlots.get(sourceResultFocusBehavior.sourceInputIndex()), outputSlot);
			}
		}
	}

	@Override
	public void onDisplayedIngredientsUpdate(List<IRecipeSlotDrawable> recipeSlots, IFocusGroup focuses) {
		CraftingDisplaySpec spec = specFactory.apply(recipe);
		if (!spec.hasCorrelatedVariants()) {
			return;
		}
		List<CraftingDisplayVariant> variants = getVariants(spec, focuses);
		List<List<ItemStack>> inputs = spec.getInputSlots(variants);
		List<ItemStack> outputs = collapseConstantSlot(spec.getOutputStacks(variants));
		for (IRecipeSlotDrawable slot : recipeSlots) {
			if (slot.getRole() == RecipeIngredientRole.OUTPUT) {
				slot.createDisplayOverrides().addItemStacks(outputs);
			} else {
				slot.getSlotName().filter(CraftingSpecCategoryExtension::isCorrelatedInput)
						.ifPresent(name -> slot.createDisplayOverrides().addItemStacks(collapseConstantSlot(inputs.get(getCorrelatedInputIndex(name)))));
			}
		}
	}

	private List<CraftingDisplayVariant> getVariants(CraftingDisplaySpec spec, IFocusGroup focuses) {
		List<CraftingDisplayVariant> variants = recipe instanceof IRecipeViewerCraftingSpecRecipe specRecipe ? specRecipe.variants() : spec.getGlobalDisplays();
		if (!spec.hasCorrelatedVariants()) {
			return recipe instanceof IRecipeViewerCraftingSpecRecipe ? variants : narrowToFocus(spec, focuses);
		}
		List<ItemStack> outputs = focuses.getItemStackFocuses(RecipeIngredientRole.OUTPUT).map(focus -> focus.getTypedValue().getIngredient()).toList();
		List<ItemStack> inputs = focuses.getItemStackFocuses(RecipeIngredientRole.INPUT).map(focus -> focus.getTypedValue().getIngredient()).toList();
		List<CraftingDisplayVariant> narrowed = variants.stream().filter(variant -> matchesFocus(variant.outputs(), outputs))
				.filter(variant -> matchesFocus(variant.inputs(), inputs)).toList();
		return narrowed.isEmpty() ? variants : narrowed;
	}

	private static boolean matchesFocus(List<ItemStack> stacks, List<ItemStack> focuses) {
		return focuses.isEmpty() || focuses.stream().anyMatch(focus -> stacks.stream().anyMatch(stack -> ItemStack.isSameItemSameTags(stack, focus)));
	}

	private static List<ItemStack> collapseConstantSlot(List<ItemStack> stacks) {
		if (stacks.size() < 2) {
			return stacks;
		}
		ItemStack first = stacks.get(0);
		// Changing slots must keep one entry per variant to cycle in sync.
		for (int index = 1; index < stacks.size(); index++) {
			if (!ItemStack.matches(first, stacks.get(index))) {
				return stacks;
			}
		}
		return List.of(first);
	}

	// JEI 15's grid helper returns the full grid and does not provide named inputs.
	private static int craftingGridIndex(int index, int width, int height) {
		if (width == 1) {
			return height == 1 ? 4 : index * 3 + 1;
		}
		if (height == 1 || width == 3 && height == 2) {
			return index + 3;
		}
		return index % width + index / width * 3;
	}

	static boolean isCorrelatedInput(String name) {
		return name.startsWith(CORRELATED_INPUT_PREFIX);
	}

	static int getCorrelatedInputIndex(String name) {
		return Integer.parseInt(name.substring(CORRELATED_INPUT_PREFIX.length()));
	}

	@Override
	public int getWidth() {
		return specFactory.apply(recipe).width();
	}

	@Override
	public int getHeight() {
		return specFactory.apply(recipe).height();
	}

	private List<CraftingDisplayVariant> narrowToFocus(CraftingDisplaySpec spec, IFocusGroup focuses) {
		Optional<ItemStack> outputFocus = focuses.getItemStackFocuses(RecipeIngredientRole.OUTPUT).map(focus -> focus.getTypedValue().getIngredient())
				.filter(focusedStackPredicate).findFirst();
		if (outputFocus.isPresent()) {
			List<CraftingDisplayVariant> variants = spec.getRecipesFor(outputFocus.get());
			return variants.isEmpty() ? spec.getGlobalDisplays() : variants;
		}

		Optional<ItemStack> inputFocus = focuses.getItemStackFocuses(RecipeIngredientRole.INPUT).map(focus -> focus.getTypedValue().getIngredient())
				.filter(focusedStackPredicate).findFirst();
		if (inputFocus.isPresent()) {
			List<CraftingDisplayVariant> variants = spec.getUsagesFor(inputFocus.get());
			return variants.isEmpty() ? spec.getGlobalDisplays() : variants;
		}
		return spec.getGlobalDisplays();
	}
}
