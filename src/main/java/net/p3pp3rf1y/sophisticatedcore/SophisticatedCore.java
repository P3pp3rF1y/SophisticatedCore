package net.p3pp3rf1y.sophisticatedcore;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.data.loading.DatagenModLoader;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLConfig;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;
import net.p3pp3rf1y.sophisticatedcore.client.ClientEventHandler;
import net.p3pp3rf1y.sophisticatedcore.common.CommonEventHandler;
import net.p3pp3rf1y.sophisticatedcore.data.DataGenerators;
import net.p3pp3rf1y.sophisticatedcore.init.ModCompat;
import net.p3pp3rf1y.sophisticatedcore.network.PacketHandler;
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
	public SophisticatedCore() {
		networkProtocolVersion = ModLoadingContext.get().getActiveContainer().getModInfo().getVersion().toString();
		String commonConfigFile = MOD_ID + "-common.toml";
		// FML loads and starts watching COMMON configs after mod construction.
		if (!DatagenModLoader.isRunningDataGen()) {
			Config.prepareCommonConfig(FMLPaths.CONFIGDIR.get().resolve(commonConfigFile),
					FMLPaths.GAMEDIR.get().resolve(FMLConfig.defaultConfigPath()).resolve(commonConfigFile));
		}
		ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, Config.COMMON_SPEC, commonConfigFile);
		ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, Config.CLIENT_SPEC);
		commonEventHandler.registerHandlers();
		if (FMLEnvironment.dist == Dist.CLIENT) {
			ClientEventHandler.registerHandlers();
		}
		IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
		Config.COMMON.initListeners(modBus);
		modBus.addListener(SophisticatedCore::setup);
		modBus.addListener(DataGenerators::gatherData);

		IEventBus eventBus = MinecraftForge.EVENT_BUS;
		eventBus.addListener(SophisticatedCore::levelLoaded);
		eventBus.addListener(SophisticatedCore::serverStopped);
		eventBus.addListener(SophisticatedCore::onResourceReload);
	}

	private static void levelLoaded(LevelEvent.Load event) {
		if (event.getLevel() instanceof Level level && (level.isClientSide || level.dimension().equals(Level.OVERWORLD))) {
			RecipeHelper.setLevel(level);
		}
	}

	private static void serverStopped(ServerStoppedEvent event) {
		RecipeHelper.clearListeners();
	}

	private static void setup(FMLCommonSetupEvent event) {
		PacketHandler.INSTANCE.init();
		ModCompat.initCompats();
	}

	private static void onResourceReload(AddReloadListenerEvent event) {
		event.addListener(DatapackSettingsTemplateManager.Loader.INSTANCE);
	}

	public static ResourceLocation getRL(String regName) {
		return new ResourceLocation(getRegistryName(regName));
	}

	public static String getRegistryName(String regName) {
		return MOD_ID + ":" + regName;
	}

	public static String getNetworkProtocolVersion() {
		return networkProtocolVersion;
	}
}
