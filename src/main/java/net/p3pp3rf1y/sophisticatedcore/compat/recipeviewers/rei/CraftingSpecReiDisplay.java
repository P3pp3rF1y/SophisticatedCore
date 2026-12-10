package net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.rei;

import me.shedaniel.rei.api.common.display.Display;
import me.shedaniel.rei.api.common.display.DisplaySerializer;
import me.shedaniel.rei.api.common.entry.EntryIngredient;
import me.shedaniel.rei.api.common.entry.EntryStack;
import me.shedaniel.rei.api.common.entry.InputIngredient;
import me.shedaniel.rei.api.common.util.EntryIngredients;
import me.shedaniel.rei.api.common.util.EntryStacks;
import me.shedaniel.rei.plugin.common.displays.crafting.DefaultCraftingDisplay;
import net.minecraft.resources.Identifier;
import net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.common.CraftingDisplaySpec;
import net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.common.CraftingDisplayVariant;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class CraftingSpecReiDisplay extends DefaultCraftingDisplay {
	private final CraftingDisplaySpec spec;
	private final List<CraftingDisplayVariant> variants;
	private int displayedVariant;

	public CraftingSpecReiDisplay(CraftingDisplaySpec spec, List<CraftingDisplayVariant> variants) {
		super(getInputs(spec, variants), List.of(EntryIngredients.ofItemStacks(spec.getOutputStacks(variants))), Optional.of(spec.id()));
		this.spec = spec;
		this.variants = List.copyOf(variants);
	}

	@Override
	@Nullable
	public DisplaySerializer<? extends Display> getSerializer() {
		return null;
	}

	boolean hasCorrelatedVariants() {
		return spec.hasCorrelatedVariants();
	}

	Identifier getTransferRecipeId() {
		return spec.transferRecipeId(getDisplayedVariant());
	}

	CraftingDisplayVariant getDisplayedVariant() {
		return variants.get(displayedVariant);
	}

	void advanceVariant(int step) {
		displayedVariant = Math.floorMod(displayedVariant + step, variants.size());
	}

	@Override
	public List<InputIngredient<EntryStack<?>>> getInputIngredients(int craftingWidth, int craftingHeight) {
		if (!hasCorrelatedVariants()) {
			return super.getInputIngredients(craftingWidth, craftingHeight);
		}
		List<InputIngredient<EntryStack<?>>> ingredients = new ArrayList<>(craftingWidth * craftingHeight);
		List<EntryIngredient> inputs = getInputs(spec, List.of(getDisplayedVariant()));
		for (int index = 0; index < craftingWidth * craftingHeight; index++) {
			int column = index % craftingWidth;
			int row = index / craftingWidth;
			int displayIndex = row * 3 + column;
			EntryIngredient entries = column < spec.width() && row < spec.height() ? inputs.get(row * spec.width() + column) : EntryIngredient.empty();
			ingredients.add(InputIngredient.of(index, displayIndex, entries));
		}
		return ingredients;
	}

	EntryStack<?> getDisplayedOutput() {
		return EntryStacks.of(getDisplayedVariant().firstOutput());
	}

	@Override
	public int getWidth() {
		return spec.shapeless() ? getInputEntries().size() > 4 ? 3 : 2 : spec.width();
	}

	@Override
	public int getHeight() {
		return spec.shapeless() ? getInputEntries().size() > 4 ? 3 : 2 : spec.height();
	}

	@Override
	public int getInputWidth(int craftingWidth, int craftingHeight) {
		return spec.shapeless()
				? craftingWidth * craftingHeight <= getInputEntries().size() ? craftingWidth : Math.min(getInputEntries().size(), 3)
				: spec.width();
	}

	@Override
	public int getInputHeight(int craftingWidth, int craftingHeight) {
		return spec.shapeless() ? (int) Math.ceil(getInputEntries().size() / (double) getInputWidth(craftingWidth, craftingHeight)) : spec.height();
	}

	@Override
	public boolean isShapeless() {
		return spec.shapeless();
	}

	private static List<EntryIngredient> getInputs(CraftingDisplaySpec spec, List<CraftingDisplayVariant> variants) {
		return spec.getInputSlots(variants).stream().map(EntryIngredients::ofItemStacks).toList();
	}
}
