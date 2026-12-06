package net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.jei;

import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.ingredients.ITypedIngredient;
import net.minecraft.SharedConstants;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.common.ClientRecipeHelper;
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
		Bootstrap.validate();
		DataComponentMap components = DataComponentMap.builder().set(DataComponents.MAX_STACK_SIZE, 64).build();
		for (Item item : List.of(Items.LEATHER, Items.WOOL.red(), Items.WOOL.blue(), Items.BED.red(), Items.BED.blue())) {
			item.builtInRegistryHolder().bindComponents(components);
		}
	}

	@Test
	void getDisplayedInputsKeepsTheSelectedIngredientAndItsRecipeAfterTheDisplayCycles() {
		ItemStack upgradeBase = new ItemStack(Items.LEATHER);
		ItemStack redWool = new ItemStack(Items.WOOL.red());
		ItemStack blueWool = new ItemStack(Items.WOOL.blue());
		Identifier redRecipe = Identifier.fromNamespaceAndPath("test", "sleeping_red");
		Identifier blueRecipe = Identifier.fromNamespaceAndPath("test", "sleeping_blue");
		CraftingDisplayVariant red = new CraftingDisplayVariant(List.of(upgradeBase, redWool), List.of(new ItemStack(Items.BED.red())), Optional.of(redRecipe));
		CraftingDisplayVariant blue = new CraftingDisplayVariant(List.of(upgradeBase, blueWool), List.of(new ItemStack(Items.BED.blue())),
				Optional.of(blueRecipe));
		CraftingDisplaySpec spec = new CraftingDisplaySpec(
				Identifier.fromNamespaceAndPath("test", "sleeping_variants"), true, 2, 1, NonNullList.of(ClientRecipeHelper.emptyDisplayIngredient(),
						Ingredient.of(upgradeBase.getItem()), Ingredient.of(redWool.getItem(), blueWool.getItem())),
				List.of(red, blue), CorrelatedCraftingFocusBehavior.INSTANCE);
		RecipeHolder<CraftingRecipe> recipe = spec.recipeHolder(spec.variants());
		IRecipeSlotView baseSlot = correlatedSlot(0, upgradeBase);
		IRecipeSlotView woolSlot = correlatedSlot(1, blueWool);
		ITypedIngredient<?> nextWool = typed(redWool);

		IRecipeSlotsView selected = CorrelatedCraftingJeiTransfer.getDisplayedInputs(() -> List.of(baseSlot, woolSlot));
		when(woolSlot.getDisplayedIngredient()).thenReturn(Optional.of(nextWool));
		List<IRecipeSlotView> transferInputs = selected.getSlotViews();

		assertEquals(List.of(upgradeBase, blueWool),
				transferInputs.stream().map(slot -> slot.getDisplayedIngredient(VanillaTypes.ITEM_STACK).orElseThrow()).toList());
		assertTrue(transferInputs.stream().allMatch(slot -> slot.getAllIngredients().count() == 1));
		assertEquals(ClientRecipeHelper.recipeKey(blueRecipe), CorrelatedCraftingJeiTransfer.getTransferRecipeId(recipe, transferInputs));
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
