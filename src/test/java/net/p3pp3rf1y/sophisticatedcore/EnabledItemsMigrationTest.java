package net.p3pp3rf1y.sophisticatedcore;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import com.electronwill.nightconfig.toml.TomlParser;
import com.electronwill.nightconfig.toml.TomlWriter;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.config.ModConfig;
import org.apache.commons.lang3.tuple.Pair;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class EnabledItemsMigrationTest {
	private static final String VERSION = "common.configVersion";
	private static final String LEGACY = "common.enabledItems";
	private static final String DISABLED = "common.disabledItems";
	private static final ResourceLocation FIRST = SophisticatedCore.getRL("first_item");
	private static final ResourceLocation SECOND = SophisticatedCore.getRL("second_item");
	private static final ResourceLocation UNINSTALLED = new ResourceLocation("uninstalledmod:unavailable_item");

	private final Pair<Config.Common, ForgeConfigSpec> spec = new ForgeConfigSpec.Builder().configure(Config.Common::new);
	@TempDir
	Path tempDir;
	private Method refreshDisabledItems;
	private ModConfig modConfig;

	@BeforeEach
	void setUp() throws NoSuchMethodException {
		// Forge config events need ModLauncher; exercise their shared production handler directly in JUnit.
		refreshDisabledItems = Config.Common.class.getDeclaredMethod("refreshDisabledItems", ModConfig.class);
		refreshDisabledItems.setAccessible(true);
		modConfig = mock(ModConfig.class);
		when(modConfig.getType()).thenReturn(ModConfig.Type.COMMON);
		when(modConfig.getModId()).thenReturn(SophisticatedCore.MOD_ID);
	}

	@Test
	@SuppressWarnings("removal") // Exercise the compatibility field used by older dependents.
	void isItemEnabledUsesMigratedLegacyFalseEntries() throws IOException {
		CommentedConfig data = prepareConfig(configWithLegacyItems(List.of(FIRST + "|true", SECOND + "|false")));

		loadConfig(data);

		assertTrue(isItemEnabled(FIRST));
		assertFalse(isItemEnabled(SECOND));
		assertTrue(spec.getLeft().enabledItems.isItemEnabled(FIRST));
		assertFalse(spec.getLeft().enabledItems.isItemEnabled(SECOND));
		assertEquals(List.of(SECOND.toString()), data.get(DISABLED));
		assertEquals(1, data.<Integer>get(VERSION));
	}

	@Test
	void isItemEnabledUsesLastValidLegacyValueAndPreservesExplicitDisabledIds() throws IOException {
		CommentedConfig data = configWithLegacyItems(List.of(FIRST + "|false", FIRST + "|true", SECOND + "|true", SECOND + "|false", SECOND + "|invalid",
				"malformed:id|false|extra", UNINSTALLED + "|false", "othermod:missing_item|false"));
		data.set(DISABLED, List.of(UNINSTALLED.toString()));
		data = prepareConfig(data);

		loadConfig(data);

		assertTrue(isItemEnabled(FIRST));
		assertFalse(isItemEnabled(SECOND));
		assertTrue(isItemEnabled(new ResourceLocation("malformed:id")));
		assertFalse(isItemEnabled(UNINSTALLED));
		assertEquals(List.of(UNINSTALLED.toString(), SECOND.toString(), "othermod:missing_item"), data.get(DISABLED));
	}

	@Test
	void isItemEnabledDoesNotReimportLegacyEntriesWhenVersionIsPresent() throws IOException {
		CommentedConfig data = configWithLegacyItems(List.of(FIRST + "|false"));
		for (int version : List.of(0, 7)) {
			data.set(VERSION, version);
			CommentedConfig prepared = prepareConfig(data);
			loadConfig(prepared);

			assertTrue(isItemEnabled(FIRST));
			assertEquals(List.of(), prepared.get(DISABLED));
			assertEquals(version, prepared.<Integer>get(VERSION));
			assertEquals(List.of(FIRST + "|false"), prepared.get(LEGACY));
		}
	}

	@Test
	void configLoadingUsesLegacyEntriesMigratedBeforeFmlCorrection() throws IOException {
		Path file = tempDir.resolve("common.toml");
		Files.writeString(file, """
				[common]
				# Legacy entries
				enabledItems = ["%s|false"]
				""".formatted(FIRST));
		Config.prepareCommonConfig(file, tempDir.resolve("default.toml"));
		try (var reader = Files.newBufferedReader(file)) {
			CommentedConfig saved = new TomlParser().parse(reader);
			assertEquals(List.of(FIRST.toString()), saved.get(DISABLED));
			assertEquals(1, saved.<Integer>get(VERSION));
			assertFalse(saved.contains(LEGACY));
			assertFalse(saved.containsComment(LEGACY));
		}

		try (CommentedFileConfig data = CommentedFileConfig.builder(file).sync().build()) {
			data.load();
			loadConfig(data);

			assertFalse(isItemEnabled(FIRST));
		}
	}

	@Test
	void prepareCommonConfigLeavesMissingConfigForForgeToCreate() {
		Path file = tempDir.resolve("config/common.toml");

		Config.prepareCommonConfig(file, tempDir.resolve("default.toml"));

		assertFalse(Files.exists(file));
		assertFalse(Files.exists(file.getParent()));
	}

	@Test
	void prepareCommonConfigConvertsTheForgeDefaultTemplateWhenPresent() throws IOException {
		Path file = tempDir.resolve("common.toml");
		Path template = tempDir.resolve("default.toml");
		String legacyTemplate = """
				[common]
				enabledItems = ["%s|false"]
				""".formatted(FIRST);
		Files.writeString(template, legacyTemplate);

		Config.prepareCommonConfig(file, template);

		try (var reader = Files.newBufferedReader(file)) {
			CommentedConfig prepared = new TomlParser().parse(reader);
			assertEquals(1, prepared.<Integer>get(VERSION));
			assertEquals(List.of(FIRST.toString()), prepared.get(DISABLED));
		}
		assertEquals(legacyTemplate, Files.readString(template));
	}

	@Test
	void prepareCommonConfigLeavesVersionedTemplateForForgeToCopy() throws IOException {
		Path file = tempDir.resolve("common.toml");
		Path template = tempDir.resolve("default.toml");
		String versionedTemplate = """
				[common]
				configVersion = 1
				disabledItems = []
				""";
		Files.writeString(template, versionedTemplate);

		Config.prepareCommonConfig(file, template);

		assertFalse(Files.exists(file));
		assertEquals(versionedTemplate, Files.readString(template));
	}

	@Test
	void watcherStyleReloadOnlyRefreshesTheCacheEvenIfTheVersionIsRemoved() throws IOException {
		Path file = tempDir.resolve("common.toml");
		Files.writeString(file, """
				[common]
				configVersion = 1
				disabledItems = []
				""");
		try (CommentedFileConfig data = CommentedFileConfig.builder(file).sync().autosave().build()) {
			data.load();
			loadConfig(data);
			assertTrue(isItemEnabled(SECOND));

			Files.writeString(file, """
					# Common Settings
					[common]
					enabledItems = ["%s|false"]
					# Item registry IDs to disable in recipes and creative tabs
					disabledItems = ["%s"]
					""".formatted(FIRST, SECOND));
			data.load();
			if (!spec.getRight().isCorrect(data)) {
				spec.getRight().correct(data);
				data.save();
			}
			spec.getRight().afterReload();
			String reloaded = Files.readString(file);
			refreshCache(data);

			assertTrue(isItemEnabled(FIRST));
			assertFalse(isItemEnabled(SECOND));
			assertFalse(data.contains(VERSION));
			assertEquals(List.of(FIRST + "|false"), data.get(LEGACY));
			assertEquals(List.of(SECOND.toString()), data.get(DISABLED));
			assertEquals(reloaded, Files.readString(file));
		}
	}

	private CommentedConfig prepareConfig(CommentedConfig data) throws IOException {
		Path file = tempDir.resolve("common.toml");
		try (var writer = Files.newBufferedWriter(file)) {
			new TomlWriter().write(data, writer);
		}
		Config.prepareCommonConfig(file, tempDir.resolve("default.toml"));
		try (var reader = Files.newBufferedReader(file)) {
			return new TomlParser().parse(reader);
		}
	}

	private static CommentedConfig configWithLegacyItems(List<String> items) {
		CommentedConfig data = CommentedConfig.inMemory();
		data.set(LEGACY, items);
		data.set(DISABLED, List.of());
		return data;
	}

	private void loadConfig(CommentedConfig data) {
		// Mirror ModConfig.setConfigData: the real spec corrects the data before FML posts Loading.
		spec.getRight().acceptConfig(data);
		refreshCache(data);
	}

	private void refreshCache(CommentedConfig data) {
		when(modConfig.getConfigData()).thenReturn(data);
		try {
			refreshDisabledItems.invoke(spec.getLeft(), modConfig);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("Could not refresh the disabled items cache", e);
		}
	}

	private boolean isItemEnabled(ResourceLocation id) {
		return spec.getLeft().disabledItems.isItemEnabled(id);
	}
}
