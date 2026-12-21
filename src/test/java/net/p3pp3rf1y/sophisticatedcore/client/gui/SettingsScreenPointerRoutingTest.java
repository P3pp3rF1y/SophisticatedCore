package net.p3pp3rf1y.sophisticatedcore.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.InputType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.components.inventory.SlotGroup;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.p3pp3rf1y.sophisticatedcore.common.gui.SettingsContainerMenu;
import net.p3pp3rf1y.sophisticatedcore.settings.StorageSettingsTabControlBase;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.mockito.MockedStatic;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class SettingsScreenPointerRoutingTest {
	@Test
	void overlappingSlotGroupDoesNotConsumeTheGhostSlotClick() throws ReflectiveOperationException {
		Minecraft minecraft = mock(Minecraft.class);
		when(minecraft.getLastInputType()).thenReturn(InputType.MOUSE);
		try (MockedStatic<Minecraft> singleton = mockStatic(Minecraft.class)) {
			singleton.when(Minecraft::getInstance).thenReturn(minecraft);
			Fixture fixture = new Fixture(minecraft);

			assertTrue(fixture.screen.mouseClicked(fixture.event, false));

			verify(fixture.tab).handleSlotClick(fixture.slot, 0);
			verifyNoMoreInteractions(fixture.tab);
			assertFalse(fixture.screen.isDragging());
		}
	}

	@Test
	void consumingControlTakesPrecedenceAndReceivesFocusAndDragging() throws ReflectiveOperationException {
		Minecraft minecraft = mock(Minecraft.class);
		when(minecraft.getLastInputType()).thenReturn(InputType.MOUSE);
		try (MockedStatic<Minecraft> singleton = mockStatic(Minecraft.class)) {
			singleton.when(Minecraft::getInstance).thenReturn(minecraft);
			Fixture fixture = new Fixture(minecraft);
			GuiEventListener control = fixture.addControl(true);

			assertTrue(fixture.screen.mouseClicked(fixture.event, false));

			verify(control).mouseClicked(fixture.event, false);
			assertSame(control, fixture.screen.getFocused());
			assertTrue(fixture.screen.isDragging());
			verifyNoInteractions(fixture.tab);
		}
	}

	@Test
	void decliningFirstControlFallsThroughOnceInsteadOfTryingTheNextControl() throws ReflectiveOperationException {
		Minecraft minecraft = mock(Minecraft.class);
		when(minecraft.getLastInputType()).thenReturn(InputType.MOUSE);
		try (MockedStatic<Minecraft> singleton = mockStatic(Minecraft.class)) {
			singleton.when(Minecraft::getInstance).thenReturn(minecraft);
			Fixture fixture = new Fixture(minecraft);
			GuiEventListener first = fixture.addControl(false);
			GuiEventListener next = fixture.addControl(true);

			assertTrue(fixture.screen.mouseClicked(fixture.event, false));

			InOrder order = inOrder(first, fixture.tab);
			order.verify(first).mouseClicked(fixture.event, false);
			order.verify(fixture.tab).handleSlotClick(fixture.slot, 0);
			verifyNoMoreInteractions(fixture.tab);
			verifyNoInteractions(next);
			assertFalse(fixture.screen.isDragging());
		}
	}

	private static class Fixture {
		private final SettingsScreen screen = mock(SettingsScreen.class, CALLS_REAL_METHODS);
		private final MouseButtonEvent event = mock(MouseButtonEvent.class);
		private final Slot slot = mock(Slot.class);
		private final StorageSettingsTabControlBase tab = mock(StorageSettingsTabControlBase.class);
		private final List<GuiEventListener> children = new ArrayList<>();

		private Fixture(Minecraft minecraft) throws ReflectiveOperationException {
			when(event.x()).thenReturn(10.0);
			when(event.y()).thenReturn(20.0);
			when(event.button()).thenReturn(InputConstants.MOUSE_BUTTON_LEFT);
			slot.index = 4;
			slot.x = 8;
			slot.y = 18;
			when(slot.isActive()).thenReturn(true);
			SlotWidget widget = mock(SlotWidget.class);
			when(widget.slot()).thenReturn(slot);
			when(widget.getX()).thenReturn(7);
			when(widget.getY()).thenReturn(17);
			when(widget.getRight()).thenReturn(25);
			when(widget.getBottom()).thenReturn(35);
			when(widget.isActive()).thenReturn(true);
			when(widget.isMouseOver(10, 20)).thenReturn(true);
			when(widget.mouseClicked(event, false)).thenReturn(true);
			SlotGroup group = new SlotGroup(Component.literal("Slots"), List.of(widget));
			assertTrue(group.isMouseOver(10, 20));
			children.add(group);
			doReturn(children).when(screen).children();
			doReturn(false).when(screen).hasClickedOutside(10, 20);

			SettingsContainerMenu<?> menu = mock(SettingsContainerMenu.class);
			when(menu.getCarried()).thenReturn(ItemStack.EMPTY);
			when(menu.getNumberOfRows()).thenReturn(1);
			setField(SettingsContainerMenu.class, menu, "ghostSlots", List.of(slot));
			setField(AbstractContainerScreen.class, screen, "menu", menu);
			setField(AbstractContainerScreen.class, screen, "imageHeight", 132);
			setField(SettingsScreen.class, screen, "slotWidgets", Map.of(slot, widget));
			setField(SettingsScreen.class, screen, "settingsTabControl", tab);
			Options options = mock(Options.class);
			setField(Options.class, options, "keyPickItem", mock(KeyMapping.class));
			setField(Minecraft.class, minecraft, "options", options);
			setField(Screen.class, screen, "minecraft", minecraft);
		}

		private GuiEventListener addControl(boolean consumes) {
			GuiEventListener control = mock(GuiEventListener.class);
			when(control.isMouseOver(10, 20)).thenReturn(true);
			when(control.mouseClicked(event, false)).thenReturn(consumes);
			children.add(control);
			return control;
		}
	}

	private static void setField(Class<?> declaringClass, Object receiver, String name, Object value) throws ReflectiveOperationException {
		Field field = declaringClass.getDeclaredField(name);
		field.setAccessible(true);
		field.set(receiver, value);
	}
}
