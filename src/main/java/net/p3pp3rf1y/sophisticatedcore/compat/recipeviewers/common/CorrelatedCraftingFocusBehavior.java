package net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.common;

import net.minecraft.world.item.ItemStack;

import java.util.List;

public enum CorrelatedCraftingFocusBehavior implements IFocusBehavior<CraftingDisplayVariant> {
	INSTANCE;

	@Override
	public List<CraftingDisplayVariant> allDisplays(List<CraftingDisplayVariant> variants) {
		return variants;
	}

	@Override
	public List<CraftingDisplayVariant> recipesFor(List<CraftingDisplayVariant> variants, ItemStack focusedOutput) {
		return variants.stream().filter(variant -> contains(variant.outputs(), focusedOutput)).toList();
	}

	@Override
	public List<CraftingDisplayVariant> usagesFor(List<CraftingDisplayVariant> variants, ItemStack focusedInput) {
		return variants.stream().filter(variant -> contains(variant.inputs(), focusedInput)).toList();
	}

	private static boolean contains(List<ItemStack> stacks, ItemStack focusedStack) {
		return !focusedStack.isEmpty() && stacks.stream().anyMatch(stack -> ItemStack.isSameItemSameComponents(stack, focusedStack));
	}
}
