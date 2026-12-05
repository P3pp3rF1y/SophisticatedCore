package net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.jei;

import mezz.jei.api.recipe.category.extensions.vanilla.crafting.IExtendableCraftingRecipeCategory;
import mezz.jei.api.registration.IVanillaCategoryExtensionRegistration;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.common.CraftingDisplaySpec;
import net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.common.IRecipeViewerCraftingSpecRecipe;
import net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.common.IRecipeViewerDisplayCatalog;

import java.lang.ref.WeakReference;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.function.Supplier;

public class JeiCraftingSpecExtensionRegistrar {
	private static WeakReference<IExtendableCraftingRecipeCategory> registeredCategory = new WeakReference<>(null);

	private JeiCraftingSpecExtensionRegistrar() {
	}

	public static void registerCraftingSpecExtensions(IVanillaCategoryExtensionRegistration registration, Supplier<IRecipeViewerDisplayCatalog> catalogSupplier,
			Predicate<ItemStack> focusedStackPredicate) {
		registerSpecRecipeExtensions(registration, catalogSupplier);
		catalogSupplier.get().getCraftingSpecExtensionRecipeClasses()
				.forEach(recipeClass -> registerCraftingSpecExtension(registration, recipeClass, catalogSupplier, focusedStackPredicate));
	}

	private static synchronized void registerSpecRecipeExtensions(IVanillaCategoryExtensionRegistration registration,
			Supplier<IRecipeViewerDisplayCatalog> catalogSupplier) {
		IExtendableCraftingRecipeCategory category = registration.getCraftingCategory();
		if (registeredCategory.get() == category) {
			return;
		}
		registerCraftingSpecExtension(registration, CraftingDisplaySpec.SpecShapedRecipe.class, catalogSupplier, stack -> true);
		registerCraftingSpecExtension(registration, CraftingDisplaySpec.SpecShapelessRecipe.class, catalogSupplier, stack -> true);
		registeredCategory = new WeakReference<>(category);
	}

	private static <R extends CraftingRecipe> void registerCraftingSpecExtension(IVanillaCategoryExtensionRegistration registration, Class<R> recipeClass,
			Supplier<IRecipeViewerDisplayCatalog> catalogSupplier, Predicate<ItemStack> focusedStackPredicate) {
		registration.getCraftingCategory().addExtension(recipeClass,
				new CraftingSpecCategoryExtension<>(recipeHolder -> getCraftingSpec(catalogSupplier.get(), recipeHolder), focusedStackPredicate));
	}

	private static Optional<CraftingDisplaySpec> getCraftingSpec(IRecipeViewerDisplayCatalog catalog, RecipeHolder<? extends CraftingRecipe> recipeHolder) {
		if (recipeHolder.value() instanceof IRecipeViewerCraftingSpecRecipe specRecipe) {
			return Optional.of(specRecipe.spec());
		}
		return catalog.getCraftingDisplaySpecReplacing(recipeHolder);
	}
}
