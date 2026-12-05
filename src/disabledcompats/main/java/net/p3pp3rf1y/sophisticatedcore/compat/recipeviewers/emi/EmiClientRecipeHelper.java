package net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.emi;

import dev.emi.emi.api.recipe.EmiCraftingRecipe;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.common.ClientRecipeHelper;
import net.p3pp3rf1y.sophisticatedcore.crafting.IWrapperRecipe;

public class EmiClientRecipeHelper {
	public static EmiCraftingRecipe wrapSyntheticShapedRecipe(Identifier id, CraftingRecipe recipe) {
		Recipe<?> composedRecipe = recipe instanceof IWrapperRecipe<?> wrapperRecipe ? wrapperRecipe.getCompose() : recipe;
		if (!(composedRecipe instanceof ShapedRecipe shapedRecipe)) {
			throw new IllegalArgumentException("Expected a shaped recipe for " + id);
		}
		return new EmiCraftingRecipe(
				shapedRecipe.getIngredients().stream().map(ingredient -> ingredient.map(EmiIngredient::of).orElse(EmiStack.EMPTY)).toList(),
				EmiStack.of(ClientRecipeHelper.getResultItem(shapedRecipe)), id.withPath(path -> path.startsWith("/") ? path : "/" + path), false);
	}
}
