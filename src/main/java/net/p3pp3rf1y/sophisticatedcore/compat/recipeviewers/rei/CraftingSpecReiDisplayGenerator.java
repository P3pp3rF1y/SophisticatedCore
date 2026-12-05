package net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.rei;

import me.shedaniel.rei.api.client.registry.display.DynamicDisplayGenerator;
import me.shedaniel.rei.api.common.entry.EntryStack;
import net.minecraft.world.item.ItemStack;
import net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.common.CraftingDisplayView;
import net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.common.IRecipeViewerDisplayCatalog;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.function.Supplier;

public class CraftingSpecReiDisplayGenerator implements DynamicDisplayGenerator<CraftingSpecReiDisplay> {
	private final Supplier<IRecipeViewerDisplayCatalog> catalogSupplier;
	private final Predicate<ItemStack> focusedStackPredicate;
	private final Predicate<ItemStack> correlatedFocusPredicate;

	public CraftingSpecReiDisplayGenerator(Supplier<IRecipeViewerDisplayCatalog> catalogSupplier, Predicate<ItemStack> focusedStackPredicate) {
		this(catalogSupplier, focusedStackPredicate, focusedStackPredicate);
	}

	public CraftingSpecReiDisplayGenerator(Supplier<IRecipeViewerDisplayCatalog> catalogSupplier, Predicate<ItemStack> focusedStackPredicate,
			Predicate<ItemStack> correlatedFocusPredicate) {
		this.catalogSupplier = catalogSupplier;
		this.focusedStackPredicate = focusedStackPredicate;
		this.correlatedFocusPredicate = correlatedFocusPredicate;
	}

	@Override
	public Optional<List<CraftingSpecReiDisplay>> getRecipeFor(EntryStack<?> entry) {
		if (!(entry.getValue() instanceof ItemStack stack) || !acceptsFocus(stack)) {
			return Optional.empty();
		}

		List<CraftingSpecReiDisplay> displays = catalogSupplier.get().getCraftingRecipesFor(stack).stream().filter(view -> acceptsFocus(view, stack))
				.map(CraftingSpecReiDisplayGenerator::toDisplay).toList();
		return displays.isEmpty() ? Optional.empty() : Optional.of(displays);
	}

	@Override
	public Optional<List<CraftingSpecReiDisplay>> getUsageFor(EntryStack<?> entry) {
		if (!(entry.getValue() instanceof ItemStack stack) || !acceptsFocus(stack)) {
			return Optional.empty();
		}

		List<CraftingSpecReiDisplay> displays = catalogSupplier.get().getCraftingUsagesFor(stack).stream().filter(view -> acceptsFocus(view, stack))
				.map(CraftingSpecReiDisplayGenerator::toDisplay).toList();
		return displays.isEmpty() ? Optional.empty() : Optional.of(displays);
	}

	private boolean acceptsFocus(ItemStack stack) {
		return focusedStackPredicate.test(stack) || correlatedFocusPredicate.test(stack);
	}

	private boolean acceptsFocus(CraftingDisplayView view, ItemStack stack) {
		return (view.spec().hasCorrelatedVariants() ? correlatedFocusPredicate : focusedStackPredicate).test(stack);
	}

	private static CraftingSpecReiDisplay toDisplay(CraftingDisplayView view) {
		return new CraftingSpecReiDisplay(view.spec(), view.variants());
	}
}
