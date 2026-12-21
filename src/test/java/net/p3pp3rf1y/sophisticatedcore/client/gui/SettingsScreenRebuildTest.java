package net.p3pp3rf1y.sophisticatedcore.client.gui;

import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.InputType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ComponentPath;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.inventory.SlotGroup;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.navigation.FocusNavigationEvent;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.Level;
import net.p3pp3rf1y.sophisticatedcore.api.IStorageWrapper;
import net.p3pp3rf1y.sophisticatedcore.common.gui.SettingsContainerMenu;
import net.p3pp3rf1y.sophisticatedcore.inventory.InventoryHandler;
import net.p3pp3rf1y.sophisticatedcore.settings.SettingsHandler;
import net.p3pp3rf1y.sophisticatedcore.settings.StorageSettingsTabControlBase;
import net.p3pp3rf1y.sophisticatedcore.settings.itemdisplay.IItemDisplaySettingsPreviewProvider;
import org.joml.Matrix3x2fStack;
import org.junit.jupiter.api.Test;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SettingsScreenRebuildTest {
	@Test
	void initRegistersGhostSlotsAgainAfterSameLayoutRebuild() {
		Minecraft minecraft = mock(Minecraft.class);
		Window window = mock(Window.class);
		when(minecraft.getWindow()).thenReturn(window);
		when(window.getGuiScaledHeight()).thenReturn(300);
		when(minecraft.getLastInputType()).thenReturn(InputType.MOUSE);
		try (MockedStatic<Minecraft> singleton = mockStatic(Minecraft.class)) {
			singleton.when(Minecraft::getInstance).thenReturn(minecraft);
			Inventory inventory = mock(Inventory.class);
			when(inventory.getDisplayName()).thenReturn(Component.literal("Inventory"));
			TestMenu menu = new TestMenu(player(), storageWrapper());
			TestScreen screen = new TestScreen(menu, inventory);
			screen.initialize();
			SlotGroup originalGroup = slotGroup(screen);
			SlotWidget originalWidget = originalGroup.children().getFirst();

			screen.rebuild();

			SlotGroup rebuiltGroup = slotGroup(screen);
			assertSame(originalWidget, rebuiltGroup.children().getFirst());
			assertSame(menu.ghostSlots.getFirst(), rebuiltGroup.children().getFirst().slot());
			assertNotNull(rebuiltGroup.nextFocusPath(new FocusNavigationEvent.TabNavigation(true)));
			assertEquals(1, screen.children().stream().filter(SlotGroup.class::isInstance).count());
		}
	}

	private static SlotGroup slotGroup(TestScreen screen) {
		return screen.children().stream().filter(SlotGroup.class::isInstance).map(SlotGroup.class::cast).findFirst().orElseThrow();
	}

	@Test
	void extractContentsKeepsSlotGroupsAcrossUnchangedFrames() {
		Minecraft minecraft = mock(Minecraft.class);
		Window window = mock(Window.class);
		when(minecraft.getWindow()).thenReturn(window);
		when(window.getGuiScaledHeight()).thenReturn(300);
		when(minecraft.getLastInputType()).thenReturn(InputType.MOUSE);
		GuiGraphicsExtractor graphics = mock(GuiGraphicsExtractor.class);
		when(graphics.pose()).thenReturn(new Matrix3x2fStack(16));
		try (MockedStatic<Minecraft> singleton = mockStatic(Minecraft.class);
				MockedConstruction<TemplatePersistanceControl> controls = mockConstruction(TemplatePersistanceControl.class)) {
			singleton.when(Minecraft::getInstance).thenReturn(minecraft);
			Inventory inventory = mock(Inventory.class);
			when(inventory.getDisplayName()).thenReturn(Component.literal("Inventory"));
			TestScreen screen = new TestScreen(new TestMenu(player(), storageWrapper()), inventory);
			screen.initialize();
			SlotGroup originalGroup = slotGroup(screen);
			SlotWidget originalWidget = originalGroup.children().getFirst();

			screen.extractContents(graphics);
			screen.extractContents(graphics);

			assertSame(originalGroup, slotGroup(screen));
			assertSame(originalWidget, slotGroup(screen).children().getFirst());
			assertEquals(1, screen.children().stream().filter(SlotGroup.class::isInstance).count());
		}
	}

	@Test
	void updateSlotWidgetsExcludesClippedSlotsFromFocusAndActivation() {
		try (Fixture fixture = new Fixture()) {
			TestScreen screen = fixture.screen(27, 3);
			SlotWidget clipped = slotGroup(screen).children().get(9);

			screen.resizeForTest(142);
			screen.activate(clipped);

			assertEquals(9, slotGroup(screen).children().size());
			assertFalse(clipped.isActive());
			assertNull(clipped.nextFocusPath(new FocusNavigationEvent.TabNavigation(true)));
			verify(screen.control, never()).handleSlotClick(clipped.slot(), 0);
		}
	}

	@Test
	void slotClickedActivatesAVisibleSlot() {
		try (Fixture fixture = new Fixture()) {
			TestScreen screen = fixture.screen(27, 3);
			screen.resizeForTest(142);
			SlotWidget visible = slotGroup(screen).children().getFirst();

			screen.activate(visible);

			verify(screen.control).handleSlotClick(visible.slot(), 0);
		}
	}

	@Test
	void extractContentsHighlightsTheVisibleKeyboardFocusedSlot() {
		try (Fixture fixture = new Fixture()) {
			TestScreen screen = fixture.screen(27, 3);
			screen.resizeForTest(142);
			SlotGroup group = slotGroup(screen);
			SlotWidget visible = group.children().getFirst();
			ComponentPath.path(visible, group, screen).applyFocus(true);

			screen.extractContents(fixture.graphics);

			verify(fixture.graphics).blitSprite(GuiPipeline.TEXTURED, Identifier.withDefaultNamespace("container/slot_highlight_front"), visible.getX() - 3,
					visible.getY() - 3, 24, 24);
		}
	}

	@Test
	void mouseScrolledRevealsAndHighlightsAPreviouslyClippedSlot() {
		try (Fixture fixture = new Fixture()) {
			TestScreen screen = fixture.screen(27, 3);
			SlotWidget clipped = slotGroup(screen).children().get(9);
			screen.resizeForTest(142);

			screen.mouseScrolled(screen.getGuiLeft() + 8, screen.getGuiTop() + 18, 0, -1);
			ComponentPath.path(clipped, slotGroup(screen), screen).applyFocus(true);
			screen.extractContents(fixture.graphics);

			assertSame(clipped, slotGroup(screen).children().getFirst());
			verify(fixture.graphics).blitSprite(GuiPipeline.TEXTURED, Identifier.withDefaultNamespace("container/slot_highlight_front"), clipped.getX() - 3,
					clipped.getY() - 3, 24, 24);
		}
	}

	@Test
	void mouseScrolledPreservesKeyboardFocusWhenSlotRemainsVisible() {
		Minecraft minecraft = mock(Minecraft.class);
		Window window = mock(Window.class);
		when(minecraft.getWindow()).thenReturn(window);
		when(window.getGuiScaledHeight()).thenReturn(300);
		when(minecraft.getLastInputType()).thenReturn(InputType.KEYBOARD_TAB);
		GuiGraphicsExtractor graphics = mock(GuiGraphicsExtractor.class);
		when(graphics.pose()).thenReturn(new Matrix3x2fStack(16));
		try (MockedStatic<Minecraft> singleton = mockStatic(Minecraft.class);
				MockedConstruction<TemplatePersistanceControl> controls = mockConstruction(TemplatePersistanceControl.class)) {
			singleton.when(Minecraft::getInstance).thenReturn(minecraft);
			Inventory inventory = mock(Inventory.class);
			when(inventory.getDisplayName()).thenReturn(Component.literal("Inventory"));
			IStorageWrapper wrapper = storageWrapper();
			when(wrapper.getNumberOfSlotRows()).thenReturn(3);
			TestScreen screen = new TestScreen(new TestMenu(player(), wrapper, 27), inventory);
			screen.initialize();
			screen.resizeForTest(160);
			SlotGroup group = slotGroup(screen);
			SlotWidget focused = group.children().get(9);
			ComponentPath.path(focused, group, screen).applyFocus(true);

			when(minecraft.getLastInputType()).thenReturn(InputType.MOUSE);
			screen.mouseScrolled(screen.getGuiLeft() + 8, screen.getGuiTop() + 18, 0, -1);
			screen.extractContents(graphics);

			assertSame(focused, screen.getCurrentFocusPath().leafComponent());
			assertSame(focused, slotGroup(screen).children().getFirst());
			verify(graphics).blitSprite(GuiPipeline.TEXTURED, Identifier.withDefaultNamespace("container/slot_highlight_front"), focused.getX() - 3,
					focused.getY() - 3, 24, 24);
		}
	}

	private static class Fixture implements AutoCloseable {
		private final Minecraft minecraft = mock(Minecraft.class);
		private final GuiGraphicsExtractor graphics = mock(GuiGraphicsExtractor.class);
		private final MockedStatic<Minecraft> singleton = mockStatic(Minecraft.class);
		private final MockedConstruction<TemplatePersistanceControl> controls = mockConstruction(TemplatePersistanceControl.class);

		private Fixture() {
			Window window = mock(Window.class);
			when(minecraft.getWindow()).thenReturn(window);
			when(window.getGuiScaledHeight()).thenReturn(300);
			when(minecraft.getLastInputType()).thenReturn(InputType.KEYBOARD_TAB);
			when(graphics.pose()).thenReturn(new Matrix3x2fStack(16));
			singleton.when(Minecraft::getInstance).thenReturn(minecraft);
		}

		private TestScreen screen(int slots, int rows) {
			Inventory inventory = mock(Inventory.class);
			when(inventory.getDisplayName()).thenReturn(Component.literal("Inventory"));
			IStorageWrapper wrapper = storageWrapper();
			when(wrapper.getNumberOfSlotRows()).thenReturn(rows);
			TestScreen screen = new TestScreen(new TestMenu(player(), wrapper, slots), inventory);
			screen.initialize();
			return screen;
		}

		@Override
		public void close() {
			try {
				controls.close();
			} finally {
				singleton.close();
			}
		}
	}

	private static Player player() {
		Player player = mock(Player.class);
		Level level = mock(Level.class);
		when(player.level()).thenReturn(level);
		when(player.getUUID()).thenReturn(UUID.randomUUID());
		when(level.registryAccess()).thenReturn(RegistryAccess.EMPTY);
		return player;
	}

	private static IStorageWrapper storageWrapper() {
		IStorageWrapper wrapper = mock(IStorageWrapper.class);
		InventoryHandler inventory = mock(InventoryHandler.class);
		SettingsHandler settings = mock(SettingsHandler.class);
		when(wrapper.getInventoryHandler()).thenReturn(inventory);
		when(wrapper.getSettingsHandler()).thenReturn(settings);
		when(settings.getSettingsCategories()).thenReturn(Map.of());
		when(wrapper.getNumberOfSlotRows()).thenReturn(1);
		return wrapper;
	}

	private static class TestMenu extends SettingsContainerMenu<IStorageWrapper> {
		private TestMenu(Player player, IStorageWrapper wrapper) {
			this(player, wrapper, 1);
		}

		private TestMenu(Player player, IStorageWrapper wrapper, int slots) {
			super(null, 1, player, wrapper);
			SimpleContainer inventory = new SimpleContainer(slots);
			for (int slot = 0; slot < slots; slot++) {
				addSlot(new Slot(inventory, slot, 8 + slot % 9 * 18, 18 + slot / 9 * 18, Slot.Section.CONTAINER));
			}
		}

		@Override
		public int getNumberOfStorageInventorySlots() {
			return ghostSlots.size();
		}

		@Override
		public void detectSettingsChangeAndReload() {
		}
	}

	private static class TestScreen extends SettingsScreen {
		private StorageSettingsTabControlBase control;
		private TestScreen(TestMenu menu, Inventory inventory) {
			super(menu, inventory, Component.literal("Settings"));
		}

		private void initialize() {
			width = 400;
			height = 300;
			init();
		}

		private void rebuild() {
			rebuildWidgets();
		}

		private void resizeForTest(int height) {
			this.height = height;
			rebuildWidgets();
		}

		private void activate(SlotWidget widget) {
			slotClicked(widget, widget.slot().index, 0, ContainerInput.CLONE);
		}

		@Override
		protected void extractLabels(GuiGraphicsExtractor graphics) {
		}

		@Override
		protected void extractTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		}

		@Override
		protected StorageSettingsTabControlBase initializeTabControl() {
			control = mock(StorageSettingsTabControlBase.class);
			when(control.getTabRectangles()).thenReturn(List.of());
			return control;
		}

		@Override
		public IItemDisplaySettingsPreviewProvider getItemDisplaySettingsPreviewProvider() {
			return mock(IItemDisplaySettingsPreviewProvider.class);
		}

		@Override
		protected void sendStorageInventoryScreenOpenMessage() {
		}
	}
}
