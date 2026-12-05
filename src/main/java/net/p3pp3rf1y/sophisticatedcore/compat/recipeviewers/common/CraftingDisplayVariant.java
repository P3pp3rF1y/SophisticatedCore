package net.p3pp3rf1y.sophisticatedcore.compat.recipeviewers.common;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Optional;

public record CraftingDisplayVariant(List<ItemStack> inputs, List<ItemStack> outputs, Optional<ResourceLocation> recipeId) {
	public CraftingDisplayVariant(List<ItemStack> inputs, List<ItemStack> outputs) {
		this(inputs, outputs, Optional.empty());
	}

	public CraftingDisplayVariant {
		inputs = List.copyOf(inputs);
		outputs = List.copyOf(outputs);
	}

	public ItemStack firstOutput() {
		return outputs.getFirst();
	}
}
