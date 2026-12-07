package net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.jei;

import com.mojang.datafixers.util.Pair;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IIngredientAcceptor;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.ICraftingGridHelper;
import mezz.jei.api.gui.ingredient.IRecipeSlotDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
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
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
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

	@Test
	void setRecipeAndRefreshCollapseConstantSlotsWithoutDroppingRepeatsFromCyclingSlots() {
		ItemStack upgradeBase = new ItemStack(Items.LEATHER);
		ItemStack redWool = new ItemStack(Items.WOOL.red());
		ItemStack blueWool = new ItemStack(Items.WOOL.blue());
		ItemStack result = new ItemStack(Items.BED.blue());
		CraftingDisplayVariant red = new CraftingDisplayVariant(List.of(upgradeBase, redWool), List.of(result));
		CraftingDisplayVariant blue = new CraftingDisplayVariant(List.of(upgradeBase.copy(), blueWool), List.of(result.copy()));
		CraftingDisplaySpec spec = new CraftingDisplaySpec(
				Identifier.fromNamespaceAndPath("test", "mixed_wool"), true, 2, 1, NonNullList.of(ClientRecipeHelper.emptyDisplayIngredient(),
						Ingredient.of(upgradeBase.getItem()), Ingredient.of(redWool.getItem(), blueWool.getItem())),
				List.of(red, blue, red), CorrelatedCraftingFocusBehavior.INSTANCE);
		RecipeHolder<CraftingRecipe> recipe = spec.recipeHolder(spec.variants());
		CraftingSpecCategoryExtension<CraftingRecipe> extension = new CraftingSpecCategoryExtension<>(ignored -> Optional.of(spec), ignored -> true);
		IFocusGroup focuses = mock(IFocusGroup.class);
		when(focuses.getItemStackFocuses(RecipeIngredientRole.INPUT)).thenAnswer(ignored -> Stream.empty());
		when(focuses.getItemStackFocuses(RecipeIngredientRole.OUTPUT)).thenAnswer(ignored -> Stream.empty());
		IRecipeLayoutBuilder builder = mock(IRecipeLayoutBuilder.class);
		ICraftingGridHelper grid = mock(ICraftingGridHelper.class);
		IRecipeSlotDrawable baseSlot = drawableSlot(RecipeIngredientRole.INPUT, "sophisticatedcore.correlated_input.0");
		IRecipeSlotDrawable woolSlot = drawableSlot(RecipeIngredientRole.INPUT, "sophisticatedcore.correlated_input.1");
		IRecipeSlotDrawable resultSlot = drawableSlot(RecipeIngredientRole.OUTPUT, "result");
		List<ItemStack> cyclingWool = List.of(redWool, blueWool, redWool);

		extension.setRecipe(recipe, builder, grid, focuses);
		extension.onDisplayedIngredientsUpdate(recipe, List.of(baseSlot, woolSlot, resultSlot), focuses);

		verify(grid).createAndSetNamedInputs(builder,
				List.of(Pair.of("sophisticatedcore.correlated_input.0", List.of(upgradeBase)), Pair.of("sophisticatedcore.correlated_input.1", cyclingWool)), 2,
				1);
		verify(grid).createAndSetOutputs(builder, List.of(result));
		verify(baseSlot.createDisplayOverrides()).addItemStacks(List.of(upgradeBase));
		verify(woolSlot.createDisplayOverrides()).addItemStacks(cyclingWool);
		verify(resultSlot.createDisplayOverrides()).addItemStacks(List.of(result));
	}

	private static IRecipeSlotDrawable drawableSlot(RecipeIngredientRole role, String name) {
		IRecipeSlotDrawable slot = mock(IRecipeSlotDrawable.class);
		IIngredientAcceptor<?> acceptor = mock(IIngredientAcceptor.class);
		when(slot.getRole()).thenReturn(role);
		when(slot.getSlotName()).thenReturn(Optional.of(name));
		when(slot.createDisplayOverrides()).thenAnswer(ignored -> acceptor);
		return slot;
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
