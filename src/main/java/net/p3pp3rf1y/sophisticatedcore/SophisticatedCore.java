package net.p3pp3rf1y.sophisticatedcore;

import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.event.lifecycle.FMLConstructModEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddServerReloadListenersEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.p3pp3rf1y.sophisticatedcore.client.ClientEventHandler;
import net.p3pp3rf1y.sophisticatedcore.common.CommonEventHandler;
import net.p3pp3rf1y.sophisticatedcore.compat.CompatRegistry;
import net.p3pp3rf1y.sophisticatedcore.data.DataGenerators;
import net.p3pp3rf1y.sophisticatedcore.init.ModCompat;
import net.p3pp3rf1y.sophisticatedcore.init.ModCoreDataComponents;
import net.p3pp3rf1y.sophisticatedcore.init.ModItems;
import net.p3pp3rf1y.sophisticatedcore.inventory.StorageWrapperRepository;
import net.p3pp3rf1y.sophisticatedcore.settings.DatapackSettingsTemplateManager;
import net.p3pp3rf1y.sophisticatedcore.util.RecipeHelper;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

@Mod(SophisticatedCore.MOD_ID)
public class SophisticatedCore {
	public static final String MOD_ID = "sophisticatedcore";
	public static final Logger LOGGER = LogManager.getLogger(MOD_ID);
	private static String networkProtocolVersion;
	public final CommonEventHandler commonEventHandler = new CommonEventHandler();

	@SuppressWarnings("java:S1118") // needs to be public for mod to work
	public SophisticatedCore(IEventBus modBus, Dist dist, ModContainer container) {
		networkProtocolVersion = container.getModInfo().getVersion().toString();
		container.registerConfig(ModConfig.Type.LOCAL, Config.COMMON_SPEC);
		container.registerConfig(ModConfig.Type.CLIENT, Config.CLIENT_SPEC);
		if (dist == Dist.CLIENT && !ModList.get().isLoaded("configured")) {
			ClientConfigScreen.register(container);
		}
		commonEventHandler.registerHandlers(modBus);
		ModCompat.register();
		if (dist == Dist.CLIENT) {
			ClientEventHandler.registerHandlers(modBus);
		}
		Config.COMMON.initListeners(modBus);
		ModCoreDataComponents.register(modBus);
		ModItems.register(modBus);
		modBus.addListener((FMLConstructModEvent event) -> construct(event, modBus));
		modBus.addListener(SophisticatedCore::setup);
		modBus.addListener(DataGenerators::gatherData);
		modBus.addListener(DataGenerators::gatherRegistryEntries);

		IEventBus eventBus = NeoForge.EVENT_BUS;
		eventBus.addListener(SophisticatedCore::levelLoaded);
		eventBus.addListener(SophisticatedCore::serverStarted);
		eventBus.addListener(SophisticatedCore::serverStopped);
		eventBus.addListener(SophisticatedCore::onResourceReload);
	}

	private static void levelLoaded(LevelEvent.Load event) {
		if (event.getLevel() instanceof Level level && (level.isClientSide() || level.dimension().equals(Level.OVERWORLD))) {
			RecipeHelper.setLevel(level);
		}
	}

	private static void serverStarted(ServerStartedEvent event) {
		ServerLevel world = event.getServer().getLevel(Level.OVERWORLD);
		if (world != null) {
			StorageWrapperRepository.clearCache();
		}
	}

	private static void serverStopped(ServerStoppedEvent event) {
		StorageWrapperRepository.clearCache();
		RecipeHelper.clearListeners();
	}

	private static void construct(FMLConstructModEvent event, IEventBus modBus) {
		event.enqueueWork(() -> CompatRegistry.initCompats(modBus));
	}

	private static void setup(FMLCommonSetupEvent event) {
		event.enqueueWork(CompatRegistry::setupCompats);
	}

	private static void onResourceReload(AddServerReloadListenersEvent event) {
		event.addListener(DatapackSettingsTemplateManager.Loader.KEY, DatapackSettingsTemplateManager.Loader.INSTANCE);
	}

	private static class ClientConfigScreen {
		private static void register(ModContainer container) {
			container.registerExtensionPoint(IConfigScreenFactory.class, (mod, parent) -> new ConfigurationScreen(mod, parent,
					(context, key, element) -> Config.isHiddenFromConfigScreen(context.modSpec(), context.keylist(), key) ? null : element));
		}
	}

	public static Identifier getIdentifier(String regName) {
		return Identifier.parse(getRegistryName(regName));
	}

	public static String getRegistryName(String regName) {
		return MOD_ID + ":" + regName;
	}

	public static String getNetworkProtocolVersion() {
		return networkProtocolVersion;
	}
}
