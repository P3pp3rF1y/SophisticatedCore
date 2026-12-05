package net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.jei;

import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.ingredients.ITypedIngredient;
import net.minecraft.SharedConstants;
import net.minecraft.core.NonNullList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.common.CorrelatedCraftingFocusBehavior;
import net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.common.CraftingDisplaySpec;
import net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.common.CraftingDisplayVariant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CorrelatedCraftingJeiTransferTest {
	@BeforeAll
	static void bootstrap() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void getDisplayedInputsKeepsTheSelectedIngredientAndItsRecipeAfterTheDisplayCycles() {
		ItemStack upgradeBase = new ItemStack(Items.LEATHER);
		ItemStack redWool = new ItemStack(Items.RED_WOOL);
		ItemStack blueWool = new ItemStack(Items.BLUE_WOOL);
		ResourceLocation redRecipe = new ResourceLocation("test", "sleeping_red");
		ResourceLocation blueRecipe = new ResourceLocation("test", "sleeping_blue");
		CraftingDisplayVariant red = new CraftingDisplayVariant(List.of(upgradeBase, redWool), List.of(new ItemStack(Items.RED_BED)), Optional.of(redRecipe));
		CraftingDisplayVariant blue = new CraftingDisplayVariant(List.of(upgradeBase, blueWool), List.of(new ItemStack(Items.BLUE_BED)),
				Optional.of(blueRecipe));
		CraftingDisplaySpec spec = new CraftingDisplaySpec(new ResourceLocation("test", "sleeping_variants"), true, 2, 1,
				NonNullList.of(Ingredient.EMPTY, Ingredient.of(upgradeBase), Ingredient.of(redWool, blueWool)), List.of(red, blue),
				CorrelatedCraftingFocusBehavior.INSTANCE);
		CraftingRecipe recipe = spec.recipe(spec.variants());
		IRecipeSlotView baseSlot = correlatedSlot(0, upgradeBase);
		IRecipeSlotView woolSlot = correlatedSlot(1, blueWool);
		ITypedIngredient<?> nextWool = typed(redWool);

		IRecipeSlotsView selected = CorrelatedCraftingJeiTransfer.getDisplayedInputs(() -> List.of(baseSlot, woolSlot));
		when(woolSlot.getDisplayedIngredient()).thenReturn(Optional.of(nextWool));
		List<IRecipeSlotView> transferInputs = selected.getSlotViews();

		assertEquals(List.of(upgradeBase, blueWool),
				transferInputs.stream().map(slot -> slot.getDisplayedIngredient(VanillaTypes.ITEM_STACK).orElseThrow()).toList());
		assertTrue(transferInputs.stream().allMatch(slot -> slot.getAllIngredients().count() == 1));
		assertEquals(blueRecipe, CorrelatedCraftingJeiTransfer.getTransferRecipeId(recipe, transferInputs));
	}

	private static IRecipeSlotView correlatedSlot(int index, ItemStack shown) {
		IRecipeSlotView slot = mock(IRecipeSlotView.class);
		ITypedIngredient<?> displayed = typed(shown);
		when(slot.getSlotName()).thenReturn(Optional.of("sophisticatedcore.correlated_input." + index));
		when(slot.getDisplayedIngredient()).thenReturn(Optional.of(displayed));
		return slot;
	}

	private static ITypedIngredient<?> typed(ItemStack stack) {
		ITypedIngredient<?> ingredient = mock(ITypedIngredient.class);
		when(ingredient.getIngredient(VanillaTypes.ITEM_STACK)).thenReturn(Optional.of(stack));
		return ingredient;
	}
}
