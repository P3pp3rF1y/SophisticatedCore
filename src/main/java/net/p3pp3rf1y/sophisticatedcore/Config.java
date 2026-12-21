package net.p3pp3rf1y.sophisticatedcore;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.p3pp3rf1y.sophisticatedcore.client.gui.SortButtonsPosition;
import net.p3pp3rf1y.sophisticatedcore.util.RegistryHelper;
import org.apache.commons.lang3.tuple.Pair;

import java.util.HashSet;
import java.util.List;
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

	public static class Client {
		public final ModConfigSpec.EnumValue<SortButtonsPosition> sortButtonsPosition;
		public final ModConfigSpec.BooleanValue playButtonSound;
		public final ModConfigSpec.BooleanValue mouseTweaksScrollEnabled;

		Client(ModConfigSpec.Builder builder) {
			sortButtonsPosition = builder.comment("Positions where sort buttons can display to help with conflicts with controls from other mods")
					.defineEnum("sortButtonsPosition", SortButtonsPosition.TITLE_LINE_RIGHT);
			playButtonSound = builder.comment("Whether click sound should play when custom buttons are clicked in gui").define("playButtonSound", true);
			mouseTweaksScrollEnabled = builder.comment("Whether scrolling in inventory should be handled by Mouse Tweaks mod if it is in the pack")
					.define("mouseTweaksScrollEnabled", true);
		}
	}

	public static class Common {
		public final DisabledItems disabledItems;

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
			if (isCoreCommonConfig(config) && config.getLoadedConfig() != null) {
				disabledItems.publishDisabledItems(disabledItems.items.get());
			}
		}

		private static boolean isCoreCommonConfig(ModConfig config) {
			return config.getType() == ModConfig.Type.LOCAL && config.getModId().equals(SophisticatedCore.MOD_ID);
		}

		Common(ModConfigSpec.Builder builder) {
			disabledItems = new DisabledItems(builder);
		}

		public static class DisabledItems {
			private final ModConfigSpec.ConfigValue<List<? extends String>> items;
			private volatile Set<Identifier> disabledIds = Set.of();

			private DisabledItems(ModConfigSpec.Builder builder) {
				items = builder.comment("Item registry IDs to disable in recipes and creative tabs").defineListAllowEmpty("disabledItems", List::of,
						() -> "sophisticatedbackpacks:smelting_upgrade", value -> value instanceof String id && RegistryHelper.isValidRegistryName(id));
			}

			public boolean isItemEnabled(Item item) {
				return RegistryHelper.getRegistryName(BuiltInRegistries.ITEM, item).map(this::isItemEnabled).orElse(false);
			}

			public boolean isItemEnabled(Identifier itemRegistryName) {
				return !disabledIds.contains(itemRegistryName);
			}

			private void publishDisabledItems(List<? extends String> items) {
				Set<Identifier> ids = new HashSet<>();
				for (String item : items) {
					ids.add(Identifier.parse(item));
				}
				disabledIds = Set.copyOf(ids);
			}
		}
	}
}
