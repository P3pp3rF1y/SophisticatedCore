package net.p3pp3rf1y.sophisticatedcore;

import com.electronwill.nightconfig.core.CommentedConfig;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.config.IConfigSpec;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.p3pp3rf1y.sophisticatedcore.client.gui.SortButtonsPosition;
import net.p3pp3rf1y.sophisticatedcore.util.RegistryHelper;
import org.apache.commons.lang3.tuple.Pair;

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
	public static final ModConfigSpec CLIENT_SPEC;
	public static final Common COMMON;
	public static final ModConfigSpec COMMON_SPEC;

	static {
		final Pair<Client, ModConfigSpec> clientSpec = new ModConfigSpec.Builder().configure(Client::new);
		CLIENT_SPEC = clientSpec.getRight();
		CLIENT = clientSpec.getLeft();

		final Pair<Common, ModConfigSpec> commonSpec = new ModConfigSpec.Builder().configure(Common::new);
		COMMON_SPEC = commonSpec.getRight();
		COMMON = commonSpec.getLeft();
	}

	static boolean isHiddenFromConfigScreen(ModConfigSpec spec, List<String> sectionPath, String key) {
		if (spec != COMMON_SPEC) {
			return false;
		}
		List<String> path = new ArrayList<>(sectionPath);
		path.add(key);
		Object value = spec.getValues().get(path);
		return COMMON.hiddenConfigValues.stream().anyMatch(hidden -> hidden == value);
	}

	public static class Client {
		public final ModConfigSpec.EnumValue<SortButtonsPosition> sortButtonsPosition;
		public final ModConfigSpec.BooleanValue playButtonSound;
		public final ModConfigSpec.BooleanValue mouseTweaksScrollEnabled;

		Client(ModConfigSpec.Builder builder) {
			builder.comment("Client Settings").push("client");
			sortButtonsPosition = builder.comment("Positions where sort buttons can display to help with conflicts with controls from other mods")
					.defineEnum("sortButtonsPosition", SortButtonsPosition.TITLE_LINE_RIGHT);
			playButtonSound = builder.comment("Whether click sound should play when custom buttons are clicked in the GUI").define("playButtonSound", true);
			mouseTweaksScrollEnabled = builder.comment("Whether scrolling in inventory should be handled by Mouse Tweaks mod if it is in the pack")
					.define("mouseTweaksScrollEnabled", true);
			builder.pop();
		}
	}

	public static class Common {
		private static final int CURRENT_CONFIG_VERSION = 1;
		private final List<ModConfigSpec.ConfigValue<?>> hiddenConfigValues = new ArrayList<>();
		private final ModConfigSpec.ConfigValue<Number> configVersion;
		private final ModConfigSpec.ConfigValue<List<?>> legacyEnabledItems;
		public final DisabledItems disabledItems;

		@Deprecated(forRemoval = true)
		public final EnabledItems enabledItems;

		public void initListeners(IEventBus modBus) {
			modBus.addListener((ModConfigEvent.Loading event) -> onConfigChanged(event.getConfig()));
			modBus.addListener(this::onConfigReload);
			modBus.addListener((ModConfigEvent.Unloading event) -> {
				if (isCoreCommonConfig(event.getConfig())) {
					disabledItems.disabledIds = Set.of();
				}
			});
		}

		public void onConfigReload(ModConfigEvent.Reloading event) {
			onConfigChanged(event.getConfig());
		}

		private void onConfigChanged(ModConfig config) {
			if (isCoreCommonConfig(config)) {
				IConfigSpec.ILoadedConfig loadedConfig = config.getLoadedConfig();
				if (loadedConfig != null) {
					onConfigChanged(loadedConfig.config());
				}
			}
		}

		private static boolean isCoreCommonConfig(ModConfig config) {
			return config.getType() == ModConfig.Type.COMMON && config.getModId().equals(SophisticatedCore.MOD_ID);
		}

		Common(ModConfigSpec.Builder builder) {
			builder.comment("Common Settings").push("common");

			// Allow a missing version so NeoForge's correction doesn't skip migration.
			// Short avoids integer editor type mismatches before the config screen hides this setting.
			configVersion = hideFromConfigScreen(builder.define("configVersion", () -> (short) CURRENT_CONFIG_VERSION,
					value -> value == null || value instanceof Integer || value instanceof Long || value instanceof Short));
			// Accept a missing legacy key without materializing it during spec correction.
			legacyEnabledItems = hideFromConfigScreen(builder.define("enabledItems", List::of, value -> value == null || value instanceof List<?>));
			disabledItems = new DisabledItems(builder);
			enabledItems = new EnabledItems(disabledItems);
			builder.pop();
		}

		private <T> ModConfigSpec.ConfigValue<T> hideFromConfigScreen(ModConfigSpec.ConfigValue<T> value) {
			hiddenConfigValues.add(value);
			return value;
		}

		private void onConfigChanged(CommentedConfig config) {
			List<? extends String> items = disabledItems.items.get();
			if (config.contains(configVersion.getPath())) {
				disabledItems.publishDisabledItems(items);
				return;
			}

			List<String> migrated = new ArrayList<>(items);
			Set<String> configured = new HashSet<>(items);
			List<?> legacyItems = config.getOrElse(legacyEnabledItems.getPath(), List.of());
			for (Map.Entry<String, Boolean> entry : readLegacyItems(legacyItems).entrySet()) {
				if (!entry.getValue() && configured.add(entry.getKey())) {
					migrated.add(entry.getKey());
				}
			}

			disabledItems.items.set(migrated);
			configVersion.set(CURRENT_CONFIG_VERSION);
			config.remove(legacyEnabledItems.getPath());
			config.removeComment(legacyEnabledItems.getPath());
			disabledItems.publishDisabledItems(migrated);
			disabledItems.items.save();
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
			private final ModConfigSpec.ConfigValue<List<? extends String>> items;
			private volatile Set<ResourceLocation> disabledIds = Set.of();

			private DisabledItems(ModConfigSpec.Builder builder) {
				items = builder.comment("Item registry IDs to disable in recipes and creative tabs").defineListAllowEmpty("disabledItems", List::of,
						() -> "sophisticatedbackpacks:smelting_upgrade", value -> value instanceof String id && RegistryHelper.isValidRegistryName(id));
			}

			public boolean isItemEnabled(Item item) {
				return RegistryHelper.getRegistryName(BuiltInRegistries.ITEM, item).map(this::isItemEnabled).orElse(false);
			}

			public boolean isItemEnabled(ResourceLocation itemRegistryName) {
				return !disabledIds.contains(itemRegistryName);
			}

			private void publishDisabledItems(List<? extends String> items) {
				Set<ResourceLocation> ids = new HashSet<>();
				for (String item : items) {
					ids.add(ResourceLocation.parse(item));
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
