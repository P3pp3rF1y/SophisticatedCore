package net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.jei;

import com.mojang.datafixers.util.Pair;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.ingredient.ICraftingGridHelper;
import mezz.jei.api.gui.ingredient.IRecipeSlotDrawable;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.category.extensions.vanilla.crafting.ICraftingCategoryExtension;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.common.CraftingDisplaySpec;
import net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.common.CraftingDisplayVariant;
import net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.common.IRecipeViewerCraftingSpecRecipe;
import net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.common.SourceResultFocusBehavior;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;

public class CraftingSpecCategoryExtension<R extends CraftingRecipe> implements ICraftingCategoryExtension<R> {
	private static final String CORRELATED_INPUT_PREFIX = "sophisticatedcore.correlated_input.";
	private final Function<RecipeHolder<R>, Optional<CraftingDisplaySpec>> specFactory;
	private final Predicate<ItemStack> focusedStackPredicate;

	public CraftingSpecCategoryExtension(Function<RecipeHolder<R>, Optional<CraftingDisplaySpec>> specFactory, Predicate<ItemStack> focusedStackPredicate) {
		this.specFactory = specFactory;
		this.focusedStackPredicate = focusedStackPredicate;
	}

	@Override
	public void setRecipe(RecipeHolder<R> recipeHolder, IRecipeLayoutBuilder builder, ICraftingGridHelper craftingGridHelper, IFocusGroup focuses) {
		CraftingDisplaySpec spec = specFactory.apply(recipeHolder).orElseThrow();
		List<CraftingDisplayVariant> variants = getVariants(recipeHolder, spec, focuses);
		List<List<ItemStack>> inputStacks = spec.getInputSlots(variants);
		List<ItemStack> outputStacks = spec.getOutputStacks(variants);
		if (spec.hasCorrelatedVariants()) {
			if (spec.shapeless()) {
				builder.setShapeless();
			}
			List<Pair<String, List<ItemStack>>> namedInputs = new ArrayList<>(inputStacks.size());
			for (int index = 0; index < inputStacks.size(); index++) {
				namedInputs.add(Pair.of(CORRELATED_INPUT_PREFIX + index, collapseConstantSlot(inputStacks.get(index))));
			}
			craftingGridHelper.createAndSetNamedInputs(builder, namedInputs, spec.width(), spec.height());
			craftingGridHelper.createAndSetOutputs(builder, collapseConstantSlot(outputStacks));
			return;
		}
		List<IRecipeSlotBuilder> inputSlots = craftingGridHelper.createAndSetInputs(builder, inputStacks, spec.width(), spec.height());
		IRecipeSlotBuilder outputSlot = craftingGridHelper.createAndSetOutputs(builder, outputStacks);
		if (spec.focusBehavior() instanceof SourceResultFocusBehavior sourceResultFocusBehavior
				&& sourceResultFocusBehavior.sourceInputIndex() < inputSlots.size()) {
			List<ItemStack> sourceStacks = inputStacks.get(sourceResultFocusBehavior.sourceInputIndex());
			if (sourceStacks.size() == 1 && outputStacks.size() == 1) {
				builder.createFocusLink(inputSlots.get(sourceResultFocusBehavior.sourceInputIndex()), outputSlot);
			}
		}
	}

	@Override
	public boolean isHandled(RecipeHolder<R> recipeHolder) {
		return specFactory.apply(recipeHolder).isPresent();
	}

	@Override
	public void onDisplayedIngredientsUpdate(RecipeHolder<R> recipeHolder, List<IRecipeSlotDrawable> recipeSlots, IFocusGroup focuses) {
		CraftingDisplaySpec spec = specFactory.apply(recipeHolder).orElseThrow();
		if (!spec.hasCorrelatedVariants()) {
			return;
		}
		List<CraftingDisplayVariant> variants = getVariants(recipeHolder, spec, focuses);
		List<List<ItemStack>> inputs = spec.getInputSlots(variants);
		List<ItemStack> outputs = collapseConstantSlot(spec.getOutputStacks(variants));
		for (IRecipeSlotDrawable slot : recipeSlots) {
			if (slot.getRole() == RecipeIngredientRole.OUTPUT) {
				slot.createDisplayOverrides().addItemStacks(outputs);
			} else {
				slot.getSlotName().filter(name -> name.startsWith(CORRELATED_INPUT_PREFIX)).ifPresent(name -> {
					int index = getCorrelatedInputIndex(name);
					slot.createDisplayOverrides().addItemStacks(collapseConstantSlot(inputs.get(index)));
				});
			}
		}
	}

	@Override
	public int getWidth(RecipeHolder<R> recipeHolder) {
		return specFactory.apply(recipeHolder).orElseThrow().width();
	}

	@Override
	public int getHeight(RecipeHolder<R> recipeHolder) {
		return specFactory.apply(recipeHolder).orElseThrow().height();
	}

	private List<CraftingDisplayVariant> getVariants(RecipeHolder<R> recipeHolder, CraftingDisplaySpec spec, IFocusGroup focuses) {
		if (spec.hasCorrelatedVariants()) {
			List<CraftingDisplayVariant> variants = recipeHolder.value() instanceof IRecipeViewerCraftingSpecRecipe specRecipe
					? specRecipe.variants()
					: spec.getGlobalDisplays();
			List<ItemStack> outputs = focuses.getItemStackFocuses(RecipeIngredientRole.OUTPUT).map(focus -> focus.getTypedValue().getIngredient()).toList();
			List<ItemStack> inputs = focuses.getItemStackFocuses(RecipeIngredientRole.INPUT).map(focus -> focus.getTypedValue().getIngredient()).toList();
			List<CraftingDisplayVariant> narrowed = variants.stream().filter(variant -> matchesFocus(variant.outputs(), outputs))
					.filter(variant -> matchesFocus(variant.inputs(), inputs)).toList();
			return narrowed.isEmpty() ? variants : narrowed;
		}
		return recipeHolder.value() instanceof IRecipeViewerCraftingSpecRecipe specRecipe ? specRecipe.variants() : narrowToFocus(spec, focuses);
	}

	private static boolean matchesFocus(List<ItemStack> stacks, List<ItemStack> focuses) {
		return focuses.isEmpty() || focuses.stream().anyMatch(focus -> stacks.stream().anyMatch(stack -> ItemStack.isSameItemSameComponents(stack, focus)));
	}

	private static List<ItemStack> collapseConstantSlot(List<ItemStack> stacks) {
		if (stacks.size() < 2) {
			return stacks;
		}
		ItemStack first = stacks.get(0);
		for (int index = 1; index < stacks.size(); index++) {
			if (!ItemStack.matches(first, stacks.get(index))) {
				return stacks;
			}
		}
		return List.of(first);
	}

	static boolean isCorrelatedInput(String name) {
		return name.startsWith(CORRELATED_INPUT_PREFIX);
	}

	static int getCorrelatedInputIndex(String name) {
		return Integer.parseInt(name.substring(CORRELATED_INPUT_PREFIX.length()));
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
