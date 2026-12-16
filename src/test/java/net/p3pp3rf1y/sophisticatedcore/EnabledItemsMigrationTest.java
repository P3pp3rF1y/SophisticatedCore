package net.p3pp3rf1y.sophisticatedcore;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.toml.TomlParser;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.BusBuilder;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ConfigTracker;
import net.neoforged.fml.config.IConfigSpec;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforgespi.language.IModInfo;
import org.apache.commons.lang3.tuple.Pair;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class EnabledItemsMigrationTest {
	private static final String VERSION = "configVersion";
	private static final String LEGACY = "enabledItems";
	private static final String DISABLED = "disabledItems";
	private static final String LOCAL_CONFIG_FILE = SophisticatedCore.MOD_ID + "-local.toml";
	private static final Identifier FIRST = SophisticatedCore.getIdentifier("first_item");
	private static final Identifier SECOND = SophisticatedCore.getIdentifier("second_item");
	private static final Identifier UNINSTALLED = Identifier.parse("uninstalledmod:unavailable_item");
	private static final Function<ModConfig, ModConfigEvent> LOADING = ModConfigEvent.Loading::new;

	private final Pair<Config.Common, ModConfigSpec> spec = new ModConfigSpec.Builder().configure(Config.Common::new);
	private ModConfig modConfig;

	@BeforeEach
	void setUp() throws ReflectiveOperationException {
		IEventBus modBus = BusBuilder.builder().build();
		spec.getLeft().initListeners(modBus);
		IModInfo info = mock(IModInfo.class);
		when(info.getModId()).thenReturn(SophisticatedCore.MOD_ID);
		ModContainer container = new ModContainer(info) {
			@Override
			public IEventBus getEventBus() {
				return modBus;
			}
		};
		Constructor<ModConfig> constructor = ModConfig.class.getDeclaredConstructor(ModConfig.Type.class, IConfigSpec.class, ModContainer.class, String.class,
				ReentrantLock.class);
		constructor.setAccessible(true);
		modConfig = constructor.newInstance(ModConfig.Type.LOCAL, spec.getRight(), container, LOCAL_CONFIG_FILE, new ReentrantLock());
	}

	@Test
	@SuppressWarnings("removal") // Exercise the compatibility field used by older dependents.
	void isItemEnabledUsesMigratedLegacyFalseEntries() throws ReflectiveOperationException {
		CommentedConfig data = configWithLegacyItems(List.of(FIRST + "|true", SECOND + "|false"));

		loadInMemory(data);

		assertTrue(isItemEnabled(FIRST));
		assertFalse(isItemEnabled(SECOND));
		assertTrue(spec.getLeft().enabledItems.isItemEnabled(FIRST));
		assertFalse(spec.getLeft().enabledItems.isItemEnabled(SECOND));
		assertEquals(List.of(SECOND.toString()), data.get(DISABLED));
		assertEquals(1, data.<Integer>get(VERSION));
	}

	@Test
	void isItemEnabledUsesLastValidLegacyValueAndPreservesExplicitDisabledIds() throws ReflectiveOperationException {
		CommentedConfig data = configWithLegacyItems(List.of(FIRST + "|false", FIRST + "|true", SECOND + "|true", SECOND + "|false", SECOND + "|invalid",
				"malformed:id|false|extra", UNINSTALLED + "|false", "othermod:missing_item|false"));
		data.set(DISABLED, List.of(UNINSTALLED.toString()));

		loadInMemory(data);

		assertTrue(isItemEnabled(FIRST));
		assertFalse(isItemEnabled(SECOND));
		assertTrue(isItemEnabled(Identifier.parse("malformed:id")));
		assertFalse(isItemEnabled(UNINSTALLED));
		assertEquals(List.of(UNINSTALLED.toString(), SECOND.toString(), "othermod:missing_item"), data.get(DISABLED));
	}

	@Test
	void isItemEnabledDoesNotReimportLegacyEntriesWhenVersionIsPresent() throws ReflectiveOperationException {
		CommentedConfig data = configWithLegacyItems(List.of(FIRST + "|false"));
		data.set(VERSION, 0);

		loadInMemory(data);

		assertTrue(isItemEnabled(FIRST));
		assertEquals(List.of(), data.get(DISABLED));
		assertEquals(0, data.<Integer>get(VERSION));
	}

	@Test
	void configLoadingMigratesLegacyEntriesAfterFmlCorrection(@TempDir Path tempDir) throws ReflectiveOperationException, IOException {
		Path file = tempDir.resolve(LOCAL_CONFIG_FILE);
		Files.writeString(file, """
				enabledItems = ["%s|false"]
				""".formatted(FIRST));

		Method loadConfig = ConfigTracker.class.getDeclaredMethod("loadConfig", ModConfig.class, Path.class, Function.class);
		loadConfig.setAccessible(true);
		loadConfig.invoke(null, modConfig, file, LOADING);

		assertFalse(isItemEnabled(FIRST));
		try (var reader = Files.newBufferedReader(file)) {
			CommentedConfig saved = new TomlParser().parse(reader);
			assertEquals(List.of(FIRST.toString()), saved.get(DISABLED));
			assertEquals(1, saved.<Integer>get(VERSION));
			assertFalse(saved.contains(LEGACY));
		}
	}

	private static CommentedConfig configWithLegacyItems(List<String> items) {
		CommentedConfig data = CommentedConfig.inMemory();
		data.set(LEGACY, items);
		data.set(DISABLED, List.of());
		return data;
	}

	private void loadInMemory(CommentedConfig data) throws ReflectiveOperationException {
		Class<?> loadedClass = Class.forName("net.neoforged.fml.config.LoadedConfig");
		Constructor<?> constructor = loadedClass.getDeclaredConstructor(CommentedConfig.class, Path.class, ModConfig.class);
		constructor.setAccessible(true);
		Method setConfig = ModConfig.class.getDeclaredMethod("setConfig", loadedClass, Function.class);
		setConfig.setAccessible(true);
		setConfig.invoke(modConfig, constructor.newInstance(data, null, modConfig), LOADING);
	}

	private boolean isItemEnabled(Identifier id) {
		return spec.getLeft().disabledItems.isItemEnabled(id);
	}
}
