package net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.emi;

import dev.emi.emi.api.recipe.EmiCraftingRecipe;
import dev.emi.emi.api.recipe.EmiPlayerInventory;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.recipe.VanillaEmiRecipeCategories;
import dev.emi.emi.api.recipe.handler.EmiCraftContext;
import dev.emi.emi.api.stack.Comparison;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.DrawableWidget.DrawableWidgetConsumer;
import dev.emi.emi.api.widget.SlotWidget;
import dev.emi.emi.api.widget.WidgetHolder;
import dev.emi.emi.registry.EmiComparisonDefaults;
import net.minecraft.SharedConstants;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.Util;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.common.ClientRecipeHelper;
import net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.common.CorrelatedCraftingFocusBehavior;
import net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.common.CraftingDisplaySpec;
import net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.common.CraftingDisplayVariant;
import net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.common.GroupedCraftingRecipe;
import net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.common.GroupedCraftingVariant;
import net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.common.SourceResultFocusBehavior;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class EmiCraftingRecipeHandlerTest {
	@BeforeAll
	static void bootstrap() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void supportsRecipeTreeRequiresIndexedInputsAndOutputsForNonCorrelatedEntries() {
		CraftingDisplaySpec spec = craftingSpec();
		List<CraftingSpecEmiRecipe> focusedRecipes = CraftingSpecEmiRecipe.ofGroupedUsageAndFocusedRecipes(spec);
		CraftingSpecEmiRecipe usage = focusedRecipes.get(1);
		CraftingSpecEmiRecipe output = focusedRecipes.get(2);
		CraftingSpecEmiRecipe full = CraftingSpecEmiRecipe.of(spec).getFirst();

		assertEquals(List.of(EmiStack.of(Items.STRING)), usage.getInputs());
		assertTrue(usage.getOutputs().isEmpty());
		assertFalse(usage.supportsRecipeTree());
		assertTrue(output.getInputs().isEmpty());
		assertEquals(List.of(EmiStack.of(Items.DIAMOND)), output.getOutputs());
		assertFalse(output.supportsRecipeTree());
		assertTrue(full.supportsRecipeTree());
	}

	@Test
	void supportsRecipeAllowsUpgradeGridUsageEntryWithoutRecipeTreeSupport() {
		EmiRecipeCategory originalCategory = VanillaEmiRecipeCategories.CRAFTING;
		try {
			// EMI normally initializes its crafting category during client registration.
			VanillaEmiRecipeCategories.CRAFTING = new EmiRecipeCategory(Identifier.parse("emi:crafting"), EmiStack.of(Items.CRAFTING_TABLE));
			CraftingSpecEmiRecipe usage = craftingSpecRecipes().get(1);
			var grid = EmiGridMenuInfo.crafting();

			boolean supported = grid.supportsRecipe(usage);

			assertFalse(usage.supportsRecipeTree());
			assertTrue(supported);
		} finally {
			VanillaEmiRecipeCategories.CRAFTING = originalCategory;
		}
	}

	@Test
	void addRecipeUsesCompleteGridForRecipeAndUsageViews() {
		List<CraftingSpecEmiRecipe> recipes = craftingSpecRecipes();
		EmiCraftingRecipeHandler handler = new EmiCraftingRecipeHandler();
		for (CraftingSpecEmiRecipe recipe : recipes) {
			handler.addRecipe(recipe);
		}
		List<EmiCraftContext<CraftingMenu>> contexts = recipes.stream().map(recipe -> mockCraftContext()).toList();
		List<Boolean> canCraftResults = new ArrayList<>();

		for (int i = 0; i < recipes.size(); i++) {
			canCraftResults.add(handler.canCraft(recipes.get(i), contexts.get(i)));
		}

		for (int i = 0; i < recipes.size(); i++) {
			assertTrue(canCraftResults.get(i));
			assertTransferInputs(capturedTransferRecipe(contexts.get(i)), List.of(Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
					Optional.of(Items.STRING), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty()));
		}
	}

	@Test
	void addRecipeRetainsBaseMaterialsWhenVariantIsSparse() {
		NonNullList<Ingredient> baseIngredients = NonNullList.of(ClientRecipeHelper.emptyDisplayIngredient(), Ingredient.of(Items.STRING),
				Ingredient.of(Items.STICK), Ingredient.of(Items.DIRT), Ingredient.of(Items.COBBLESTONE));
		CraftingDisplaySpec spec = new CraftingDisplaySpec(Identifier.parse("test:base_materials"), false, 2, 2, baseIngredients,
				List.of(new CraftingDisplayVariant(List.of(ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, new ItemStack(Items.DIAMOND)),
						List.of(new ItemStack(Items.EMERALD)))),
				new SourceResultFocusBehavior(3, (variant, stack) -> Optional.empty(), (variant, stack) -> Optional.empty()));
		CraftingSpecEmiRecipe recipe = CraftingSpecEmiRecipe.ofGroupedUsageAndFocusedRecipes(spec).getFirst();
		EmiCraftingRecipeHandler handler = new EmiCraftingRecipeHandler();
		handler.addRecipe(recipe);
		EmiCraftContext<CraftingMenu> context = mockCraftContext();

		boolean canCraft = handler.canCraft(recipe, context);

		assertTrue(canCraft);
		assertTransferInputs(capturedTransferRecipe(context), List.of(Optional.of(Items.STRING), Optional.of(Items.STICK), Optional.empty(),
				Optional.of(Items.DIRT), Optional.of(Items.DIAMOND), Optional.empty()));
	}

	@Test
	void groupedSingleOutputUsesTheSameCorrelatedVariantForDisplayAndTransfer() {
		Identifier redRecipeId = Identifier.parse("test:red_recipe");
		Identifier blueRecipeId = Identifier.parse("test:blue_recipe");
		NonNullList<Ingredient> ingredients = NonNullList.withSize(6, ClientRecipeHelper.emptyDisplayIngredient());
		Ingredient wool = Ingredient.of(Items.RED_WOOL, Items.BLUE_WOOL);
		ingredients.set(0, wool);
		ingredients.set(1, wool);
		ingredients.set(2, wool);
		ingredients.set(4, Ingredient.of(Items.STICK));
		List<CraftingDisplayVariant> variants = List.of(woolVariant(Items.RED_WOOL, Items.WHITE_BED, redRecipeId),
				woolVariant(Items.BLUE_WOOL, Items.WHITE_BED, blueRecipeId));
		CraftingDisplaySpec spec = new CraftingDisplaySpec(Identifier.parse("test:display_recipe"), false, 3, 2, ingredients, variants, variants,
				Set.of(redRecipeId, blueRecipeId), CorrelatedCraftingFocusBehavior.INSTANCE);
		List<CraftingSpecEmiRecipe> recipes = CraftingSpecEmiRecipe.ofGroupedUsageAndFocusedRecipes(spec);
		assertEquals(1, recipes.size());
		CraftingSpecEmiRecipe recipe = recipes.getFirst();
		EmiCraftingRecipeHandler handler = new EmiCraftingRecipeHandler();
		handler.addRecipe(recipe);
		EmiCraftContext<CraftingMenu> context = mockCraftContext();
		WidgetHolder widgets = mock(WidgetHolder.class);
		when(widgets.add(any(SlotWidget.class))).thenAnswer(invocation -> invocation.getArgument(0));
		recipe.addWidgets(widgets);
		ArgumentCaptor<SlotWidget> slots = ArgumentCaptor.forClass(SlotWidget.class);
		verify(widgets, times(10)).add(slots.capture());
		ArgumentCaptor<DrawableWidgetConsumer> frame = ArgumentCaptor.forClass(DrawableWidgetConsumer.class);
		verify(widgets).addDrawable(eq(0), eq(0), eq(0), eq(0), frame.capture());

		try (MockedStatic<Util> time = mockStatic(Util.class)) {
			time.when(Util::getMillis).thenReturn(1000L);
			frame.getValue().render(null, 0, 0, 0);
		}

		assertFalse(recipe.supportsRecipeTree());
		assertTrue(handler.canCraft(recipe, context));
		EmiRecipe transferRecipe = capturedTransferRecipe(context);
		assertEquals(blueRecipeId, transferRecipe.getId());
		assertTransferInputs(transferRecipe, List.of(Optional.of(Items.BLUE_WOOL), Optional.of(Items.BLUE_WOOL), Optional.of(Items.BLUE_WOOL), Optional.empty(),
				Optional.of(Items.STICK), Optional.empty()));
		assertSame(transferRecipe.getInputs().getFirst(), slots.getAllValues().getFirst().getStack());
		assertSame(transferRecipe.getOutputs().getFirst(), slots.getAllValues().getLast().getStack());
		assertTrue(transferRecipe.getOutputs().getFirst().getItemStack().is(Items.WHITE_BED));
	}

	@Test
	void distinctCorrelatedOutputsIndexEachVariantForBothRecipesAndUses() {
		Ingredient wool = Ingredient.of(Items.RED_WOOL, Items.BLUE_WOOL);
		Ingredient empty = ClientRecipeHelper.emptyDisplayIngredient();
		NonNullList<Ingredient> ingredients = NonNullList.of(empty, wool, wool, wool, empty, Ingredient.of(Items.STICK), empty);
		List<CraftingDisplayVariant> variants = List.of(woolVariant(Items.RED_WOOL, Items.RED_BED, Identifier.parse("test:red_recipe")),
				woolVariant(Items.BLUE_WOOL, Items.BLUE_BED, Identifier.parse("test:blue_recipe")));
		CraftingDisplaySpec spec = new CraftingDisplaySpec(Identifier.parse("test:display_recipe"), false, 3, 2, ingredients, variants,
				CorrelatedCraftingFocusBehavior.INSTANCE);

		List<CraftingSpecEmiRecipe> recipes = CraftingSpecEmiRecipe.ofGroupedUsageAndFocusedRecipes(spec);

		assertEquals(2, recipes.size());
		assertEquals(List.of(EmiStack.of(Items.RED_BED)), recipes.get(0).getOutputs());
		assertEquals(List.of(EmiStack.of(Items.BLUE_BED)), recipes.get(1).getOutputs());
		assertEquals(List.of(EmiStack.of(Items.RED_WOOL), EmiStack.of(Items.RED_WOOL), EmiStack.of(Items.RED_WOOL), EmiStack.of(Items.STICK)),
				recipes.get(0).getInputs());
		assertEquals(List.of(EmiStack.of(Items.BLUE_WOOL), EmiStack.of(Items.BLUE_WOOL), EmiStack.of(Items.BLUE_WOOL), EmiStack.of(Items.STICK)),
				recipes.get(1).getInputs());
		assertFalse(recipes.get(0).supportsRecipeTree());
		assertFalse(recipes.get(1).supportsRecipeTree());
	}

	private static CraftingDisplayVariant woolVariant(Item woolItem, Item result, Identifier recipeId) {
		ItemStack wool = new ItemStack(woolItem);
		return new CraftingDisplayVariant(List.of(wool, wool, wool, ItemStack.EMPTY, new ItemStack(Items.STICK), ItemStack.EMPTY),
				List.of(new ItemStack(result)), Optional.of(recipeId));
	}

	@Test
	void addRecipePadsOneByTwoAndTwoByTwoShapesToThreeColumns() {
		EmiCraftingRecipeHandler handler = new EmiCraftingRecipeHandler();
		EmiRecipe oneByTwo = new EmiCraftingRecipe(List.of(), EmiStack.of(Items.DIAMOND), Identifier.parse("test:one_by_two"));
		EmiRecipe twoByTwo = new EmiCraftingRecipe(List.of(), EmiStack.of(Items.EMERALD), Identifier.parse("test:two_by_two"));
		handler.addRecipe(oneByTwo, false, 1, List.of(List.of(new ItemStack(Items.STRING)), List.of(new ItemStack(Items.STICK))), new ItemStack(Items.DIAMOND));
		handler.addRecipe(twoByTwo, false, 2, List.of(List.of(new ItemStack(Items.STRING)), List.of(new ItemStack(Items.STICK)),
				List.of(new ItemStack(Items.DIRT)), List.of(new ItemStack(Items.COBBLESTONE))), new ItemStack(Items.EMERALD));
		EmiCraftContext<CraftingMenu> oneByTwoContext = mockCraftContext();
		EmiCraftContext<CraftingMenu> twoByTwoContext = mockCraftContext();

		boolean canCraftOneByTwo = handler.canCraft(oneByTwo, oneByTwoContext);
		boolean canCraftTwoByTwo = handler.canCraft(twoByTwo, twoByTwoContext);

		assertTrue(canCraftOneByTwo);
		assertTrue(canCraftTwoByTwo);
		assertTransferInputs(capturedTransferRecipe(oneByTwoContext),
				List.of(Optional.of(Items.STRING), Optional.empty(), Optional.empty(), Optional.of(Items.STICK), Optional.empty(), Optional.empty()));
		assertTransferInputs(capturedTransferRecipe(twoByTwoContext), List.of(Optional.of(Items.STRING), Optional.of(Items.STICK), Optional.empty(),
				Optional.of(Items.DIRT), Optional.of(Items.COBBLESTONE), Optional.empty()));
	}

	@Test
	void addRecipeCompactsShapelessInputs() {
		EmiCraftingRecipeHandler handler = new EmiCraftingRecipeHandler();
		EmiRecipe recipe = new EmiCraftingRecipe(List.of(), EmiStack.of(Items.DIAMOND), Identifier.parse("test:shapeless"));
		handler.addRecipe(recipe, true, 3, List.of(List.of(new ItemStack(Items.STRING)), List.of(), List.of(new ItemStack(Items.STICK))),
				new ItemStack(Items.DIAMOND));
		EmiCraftContext<CraftingMenu> context = mockCraftContext();

		boolean canCraft = handler.canCraft(recipe, context);

		assertTrue(canCraft);
		assertTransferInputs(capturedTransferRecipe(context), List.of(Optional.of(Items.STRING), Optional.of(Items.STICK)));
	}

	@Test
	void addRecipeUsesNarrowFocusedAlternativesWithoutChangingIndexedRecipe() {
		GroupedCraftingRecipe groupedRecipe = new GroupedCraftingRecipe(Identifier.parse("test:focused"), 1, 2,
				List.of(List.of(new ItemStack(Items.STRING), new ItemStack(Items.STICK))),
				List.of(new GroupedCraftingVariant(List.of(new ItemStack(Items.DIRT)), new ItemStack(Items.DIAMOND))));
		List<GroupedCraftingEmiRecipe> recipes = GroupedCraftingEmiRecipe
				.ofGroupedUsageAndFocusedRecipes(new RecipeHolder<>(ClientRecipeHelper.recipeKey(groupedRecipe.getId()), groupedRecipe));
		GroupedCraftingEmiRecipe focusedRecipe = recipes.get(1);
		List<EmiIngredient> indexedInputs = List.copyOf(focusedRecipe.getInputs());
		EmiCraftingRecipeHandler handler = new EmiCraftingRecipeHandler();
		for (GroupedCraftingEmiRecipe recipe : recipes) {
			handler.addRecipe(recipe);
		}
		EmiCraftContext<CraftingMenu> context = mockCraftContext();

		boolean canCraft = handler.canCraft(focusedRecipe, context);

		assertTrue(canCraft);
		assertEquals(indexedInputs, focusedRecipe.getInputs());
		assertTransferInputs(capturedTransferRecipe(context),
				List.of(Optional.of(Items.STRING), Optional.empty(), Optional.empty(), Optional.of(Items.DIRT), Optional.empty(), Optional.empty()));
	}

	@Test
	void supportsRecipeRejectsUnregisteredCraftingRecipeWithSameId() {
		CraftingSpecEmiRecipe registeredRecipe = craftingSpecRecipes().getFirst();
		EmiCraftingRecipeHandler handler = new EmiCraftingRecipeHandler();
		handler.addRecipe(registeredRecipe);
		EmiRecipe unregisteredRecipe = new EmiCraftingRecipe(List.of(EmiStack.of(Items.STRING)), EmiStack.of(Items.DIAMOND), registeredRecipe.getId());
		EmiCraftContext<CraftingMenu> context = mockCraftContext();

		boolean supportsRecipe = handler.supportsRecipe(unregisteredRecipe);
		boolean canCraft = handler.canCraft(unregisteredRecipe, context);

		assertFalse(supportsRecipe);
		assertFalse(canCraft);
		verifyNoInteractions(context);
	}

	@Test
	void addRecipeBuildsAlternativesAfterSubtypeComparisonConfiguration() {
		ItemStack firstAlternative = new ItemStack(Items.OAK_PLANKS);
		firstAlternative.set(DataComponents.CUSTOM_NAME, Component.literal("first"));
		ItemStack secondAlternative = new ItemStack(Items.OAK_PLANKS);
		secondAlternative.set(DataComponents.CUSTOM_NAME, Component.literal("second"));
		EmiRecipe recipe = new EmiCraftingRecipe(List.of(), EmiStack.of(Items.DIAMOND), Identifier.parse("test:subtype_timing"));
		EmiCraftingRecipeHandler handler = new EmiCraftingRecipeHandler();
		handler.addRecipe(recipe, false, 1, List.of(List.of(firstAlternative, secondAlternative)), new ItemStack(Items.DIAMOND));
		EmiCraftContext<CraftingMenu> context = mockCraftContext();
		Map<Object, Comparison> originalComparisons = EmiComparisonDefaults.comparisons;
		try {
			EmiComparisonDefaults.comparisons = Map.of(Items.OAK_PLANKS, Comparison.compareComponents());

			boolean canCraft = handler.canCraft(recipe, context);

			assertTrue(canCraft);
			EmiIngredient transferIngredient = capturedTransferRecipe(context).getInputs().getFirst();
			assertEquals(2, transferIngredient.getEmiStacks().size());
			assertEquals(EmiStack.of(firstAlternative), transferIngredient.getEmiStacks().getFirst());
			assertEquals(EmiStack.of(secondAlternative), transferIngredient.getEmiStacks().get(1));
		} finally {
			EmiComparisonDefaults.comparisons = originalComparisons;
		}
	}

	private static List<CraftingSpecEmiRecipe> craftingSpecRecipes() {
		return CraftingSpecEmiRecipe.ofGroupedUsageAndFocusedRecipes(craftingSpec());
	}

	private static CraftingDisplaySpec craftingSpec() {
		NonNullList<Ingredient> ingredients = NonNullList.withSize(9, ClientRecipeHelper.emptyDisplayIngredient());
		ingredients.set(4, Ingredient.of(Items.STRING));
		return new CraftingDisplaySpec(Identifier.parse("test:crafting_spec"), false, 3, 3, ingredients,
				List.of(new CraftingDisplayVariant(List.of(ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, new ItemStack(Items.STRING),
						ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY), List.of(new ItemStack(Items.DIAMOND)))),
				new SourceResultFocusBehavior(4, (variant, stack) -> Optional.empty(), (variant, stack) -> Optional.empty()));
	}

	private static EmiRecipe capturedTransferRecipe(EmiCraftContext<CraftingMenu> context) {
		ArgumentCaptor<EmiRecipe> recipeCaptor = ArgumentCaptor.forClass(EmiRecipe.class);
		verify(context.getInventory()).canCraft(recipeCaptor.capture());
		return recipeCaptor.getValue();
	}

	@SuppressWarnings("unchecked")
	private static EmiCraftContext<CraftingMenu> mockCraftContext() {
		EmiPlayerInventory inventory = mock(EmiPlayerInventory.class);
		EmiCraftContext<CraftingMenu> context = mock(EmiCraftContext.class);
		when(context.getInventory()).thenReturn(inventory);
		when(inventory.canCraft(any(EmiRecipe.class))).thenReturn(true);
		return context;
	}

	private static void assertTransferInputs(EmiRecipe recipe, List<Optional<Item>> expectedItems) {
		List<EmiIngredient> inputs = recipe.getInputs();
		assertEquals(expectedItems.size(), inputs.size());
		for (int inputIndex = 0; inputIndex < expectedItems.size(); inputIndex++) {
			Optional<Item> expectedItem = expectedItems.get(inputIndex);
			EmiIngredient input = inputs.get(inputIndex);
			if (expectedItem.isEmpty()) {
				assertTrue(input.isEmpty(), "Expected an empty transfer input at index " + inputIndex);
			} else {
				assertEquals(1, input.getEmiStacks().size(), "Expected one transfer input alternative at index " + inputIndex);
				assertTrue(input.getEmiStacks().getFirst().getItemStack().is(expectedItem.get()),
						"Expected " + expectedItem.get() + " at transfer input index " + inputIndex);
			}
		}
	}
}
