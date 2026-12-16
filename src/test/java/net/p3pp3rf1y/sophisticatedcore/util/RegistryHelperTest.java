package net.p3pp3rf1y.sophisticatedcore.util;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RegistryHelperTest {
	@ParameterizedTest
	@ValueSource(strings = {"minecraft:stone", "uninstalled_mod-1.test:folder/item.name_2-variant"})
	void isValidRegistryNameAcceptsExplicitNamespacedIds(String name) {
		assertTrue(RegistryHelper.isValidRegistryName(name));
	}

	@ParameterizedTest
	@ValueSource(strings = {"stone", ":stone", "minecraft:", "minecraft:stone:extra", "Minecraft:stone", "minecraft:Stone", "minecraft:stone block",
			"minecraft:stone@", "mod/name:stone"})
	void isValidRegistryNameRejectsMalformedIds(String name) {
		assertFalse(RegistryHelper.isValidRegistryName(name));
	}
}
