package net.p3pp3rf1y.sophisticatedcore.util;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.IForgeRegistry;
import org.apache.commons.lang3.Validate;

import java.util.Optional;
import java.util.regex.Pattern;

public class RegistryHelper {
	private static final Pattern REGISTRY_NAME_PATTERN = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_/.-]+");

	private RegistryHelper() {
	}

	public static boolean isValidRegistryName(String name) {
		return REGISTRY_NAME_PATTERN.matcher(name).matches();
	}

	public static ResourceLocation getItemKey(Item item) {
		ResourceLocation itemKey = ForgeRegistries.ITEMS.getKey(item);
		Validate.notNull(itemKey, "itemKey");
		return itemKey;
	}

	public static <V> Optional<ResourceLocation> getRegistryName(IForgeRegistry<V> registry, V registryEntry) {
		return Optional.ofNullable(registry.getKey(registryEntry));
	}

	public static Optional<Item> getItemFromName(String itemName) {
		ResourceLocation key = new ResourceLocation(itemName);
		if (ForgeRegistries.ITEMS.containsKey(key)) {
			// noinspection ConstantConditions - checked above with containsKey
			return Optional.of(ForgeRegistries.ITEMS.getValue(key));
		}
		return Optional.empty();
	}

	public static Optional<ResourceLocation> getBlockKey(Block block) {
		return Optional.ofNullable(ForgeRegistries.BLOCKS.getKey(block));
	}
}
