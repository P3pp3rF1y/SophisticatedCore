package net.p3pp3rf1y.sophisticatedcore;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.io.ParsingMode;
import com.electronwill.nightconfig.toml.TomlFormat;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.registries.ForgeRegistries;
import net.p3pp3rf1y.sophisticatedcore.client.gui.SortButtonsPosition;
import net.p3pp3rf1y.sophisticatedcore.util.RegistryHelper;
import org.apache.commons.lang3.tuple.Pair;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class Config {

	private Config() {
	}

	public static final Client CLIENT;
	public static final ForgeConfigSpec CLIENT_SPEC;
	public static final Common COMMON;
	public static final ForgeConfigSpec COMMON_SPEC;

	static {
		final Pair<Client, ForgeConfigSpec> clientSpec = new ForgeConfigSpec.Builder().configure(Client::new);
		CLIENT_SPEC = clientSpec.getRight();
		CLIENT = clientSpec.getLeft();

		final Pair<Common, ForgeConfigSpec> commonSpec = new ForgeConfigSpec.Builder().configure(Common::new);
		COMMON_SPEC = commonSpec.getRight();
		COMMON = commonSpec.getLeft();
	}

	static void prepareCommonConfig(Path file, Path defaultFile) {
		try {
			Path destination = Files.notExists(file) ? file : file.toRealPath();
			Path input = Files.notExists(destination) ? defaultFile : destination;
			if (Files.notExists(input)) {
				return;
			}
			CommentedConfig data = TomlFormat.newConfig(LinkedHashMap::new);
			try (var reader = Files.newBufferedReader(input)) {
				TomlFormat.instance().createParser().parse(reader, data, ParsingMode.REPLACE);
			}

			if (data.contains(COMMON.configVersion.getPath())) {
				return;
			}
			COMMON_SPEC.correct(data);
			COMMON.migrateDisabledItems(data);

			// Publish only a complete file, before Forge opens it with autosave and registers its watcher.
			Files.createDirectories(destination.getParent());
			Path temporary = Files.createTempFile(destination.getParent(), "sophisticatedcore-common-", ".toml");
			try {
				try (var writer = Files.newBufferedWriter(temporary)) {
					TomlFormat.instance().createWriter().write(data, writer);
				}
				Files.move(temporary, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			} finally {
				Files.deleteIfExists(temporary);
			}
		} catch (IOException e) {
			throw new UncheckedIOException("Could not prepare common config " + file, e);
		}
	}

	public static class Client {
		public final ForgeConfigSpec.EnumValue<SortButtonsPosition> sortButtonsPosition;
		public final ForgeConfigSpec.BooleanValue playButtonSound;
		public final ForgeConfigSpec.BooleanValue mouseTweaksScrollEnabled;

		Client(ForgeConfigSpec.Builder builder) {
			builder.comment("Client Settings").push("client");
			sortButtonsPosition = builder.comment("Positions where sort buttons can display to help with conflicts with controls from other mods")
					.defineEnum("sortButtonsPosition", SortButtonsPosition.TITLE_LINE_RIGHT);
			playButtonSound = builder.comment("Whether click sound should play when custom buttons are clicked in gui").define("playButtonSound", true);
			mouseTweaksScrollEnabled = builder.comment("Whether scrolling in inventory should be handled by Mouse Tweaks mod if it is in the pack")
					.define("mouseTweaksScrollEnabled", true);
			builder.pop();
		}
	}

	public static class Common {
		private static final int CURRENT_CONFIG_VERSION = 1;
		private final ForgeConfigSpec.ConfigValue<Number> configVersion;
		private final ForgeConfigSpec.ConfigValue<List<?>> legacyEnabledItems;
		public final DisabledItems disabledItems;

		@Deprecated(forRemoval = true)
		public final EnabledItems enabledItems;

		public void initListeners(IEventBus modBus) {
			modBus.addListener((ModConfigEvent.Loading event) -> refreshDisabledItems(event.getConfig()));
			modBus.addListener(this::onConfigReload);
			modBus.addListener((ModConfigEvent.Unloading event) -> {
				if (isCoreCommonConfig(event.getConfig())) {
					disabledItems.disabledIds = Set.of();
				}
			});
		}

		public void onConfigReload(ModConfigEvent.Reloading event) {
			refreshDisabledItems(event.getConfig());
		}

		private void refreshDisabledItems(ModConfig config) {
			if (isCoreCommonConfig(config) && config.getConfigData() != null) {
				disabledItems.publishDisabledItems(disabledItems.items.get());
			}
		}

		private static boolean isCoreCommonConfig(ModConfig config) {
			return config.getType() == ModConfig.Type.COMMON && config.getModId().equals(SophisticatedCore.MOD_ID);
		}

		Common(ForgeConfigSpec.Builder builder) {
			builder.comment("Common Settings").push("common");

			// Only startup writes the migration marker; correction and reload must leave a missing marker alone.
			configVersion = builder.define("configVersion", () -> (short) CURRENT_CONFIG_VERSION,
					value -> value == null || value instanceof Integer || value instanceof Long || value instanceof Short);
			// Accept a missing legacy key without materializing it during spec correction.
			legacyEnabledItems = builder.define("enabledItems", List::of, value -> value == null || value instanceof List<?>);
			disabledItems = new DisabledItems(builder);
			enabledItems = new EnabledItems(disabledItems);
			builder.pop();
		}

		private void migrateDisabledItems(CommentedConfig config) {
			List<String> items = config.get(disabledItems.items.getPath());
			List<String> migrated = new ArrayList<>(items);
			Set<String> configured = new HashSet<>(items);
			List<?> legacyItems = config.getOrElse(legacyEnabledItems.getPath(), List.of());
			for (Map.Entry<String, Boolean> entry : readLegacyItems(legacyItems).entrySet()) {
				if (!entry.getValue() && configured.add(entry.getKey())) {
					migrated.add(entry.getKey());
				}
			}

			config.set(disabledItems.items.getPath(), migrated);
			config.set(configVersion.getPath(), CURRENT_CONFIG_VERSION);
			config.remove(legacyEnabledItems.getPath());
			config.removeComment(legacyEnabledItems.getPath());
		}

		private static Map<String, Boolean> readLegacyItems(List<?> items) {
			Map<String, Boolean> legacyItems = new LinkedHashMap<>();
			for (Object item : items) {
				if (!(item instanceof String entry)) {
					continue;
				}
				int separator = entry.indexOf('|');
				if (separator < 0) {
					continue;
				}
				String id = entry.substring(0, separator);
				String enabled = entry.substring(separator + 1);
				if (RegistryHelper.isValidRegistryName(id) && (enabled.equals("true") || enabled.equals("false"))) {
					legacyItems.put(id, Boolean.valueOf(enabled));
				}
			}
			return legacyItems;
		}

		public static class DisabledItems {
			private final ForgeConfigSpec.ConfigValue<List<? extends String>> items;
			private volatile Set<ResourceLocation> disabledIds = Set.of();

			private DisabledItems(ForgeConfigSpec.Builder builder) {
				items = builder.comment("Item registry IDs to disable in recipes and creative tabs").defineListAllowEmpty("disabledItems", List::of,
						value -> value instanceof String id && RegistryHelper.isValidRegistryName(id));
			}

			public boolean isItemEnabled(Item item) {
				return RegistryHelper.getRegistryName(ForgeRegistries.ITEMS, item).map(this::isItemEnabled).orElse(false);
			}

			public boolean isItemEnabled(ResourceLocation itemRegistryName) {
				return !disabledIds.contains(itemRegistryName);
			}

			private void publishDisabledItems(List<? extends String> items) {
				Set<ResourceLocation> ids = new HashSet<>();
				for (String item : items) {
					ids.add(new ResourceLocation(item));
				}
				disabledIds = Set.copyOf(ids);
			}
		}

		@Deprecated(forRemoval = true)
		public static class EnabledItems {
			private final DisabledItems disabledItems;

			private EnabledItems(DisabledItems disabledItems) {
				this.disabledItems = disabledItems;
			}

			public boolean isItemEnabled(Item item) {
				return disabledItems.isItemEnabled(item);
			}

			public boolean isItemEnabled(ResourceLocation itemRegistryName) {
				return disabledItems.isItemEnabled(itemRegistryName);
			}
		}
	}
}
