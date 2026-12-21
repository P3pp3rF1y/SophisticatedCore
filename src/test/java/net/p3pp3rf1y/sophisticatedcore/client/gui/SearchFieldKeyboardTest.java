package net.p3pp3rf1y.sophisticatedcore.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.p3pp3rf1y.sophisticatedcore.client.gui.controls.TextBox;
import net.p3pp3rf1y.sophisticatedcore.client.gui.utils.Dimension;
import net.p3pp3rf1y.sophisticatedcore.client.gui.utils.Position;
import org.junit.jupiter.api.Test;
import org.lwjgl.sdl.SDLScancode;
import org.mockito.MockedStatic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;

class SearchFieldKeyboardTest {
	@Test
	void keyPressedAllowsTypingTheInventoryKeyIntoAFocusedSearchField() {
		try (MockedStatic<Minecraft> singleton = mockStatic(Minecraft.class)) {
			singleton.when(Minecraft::getInstance).thenReturn(mock(Minecraft.class));
			TestContainerScreen screen = new TestContainerScreen();
			TextBox search = screen.addSearchField();
			search.setFocused(true);
			screen.setFocused(search);

			boolean keyHandled = screen.keyPressed(new KeyEvent(SDLScancode.SDL_SCANCODE_E, 'e', 0, false));
			boolean characterHandled = screen.charTyped(new CharacterEvent('e'));

			assertTrue(keyHandled);
			assertTrue(characterHandled);
			assertEquals("e", search.getValue());
			assertFalse(screen.closed);
		}
	}

	@Test
	void keyPressedStillClosesTheContainerWithEscapeWhileSearching() {
		try (MockedStatic<Minecraft> singleton = mockStatic(Minecraft.class)) {
			singleton.when(Minecraft::getInstance).thenReturn(mock(Minecraft.class));
			TestContainerScreen screen = new TestContainerScreen();
			TextBox search = screen.addSearchField();
			search.setFocused(true);
			screen.setFocused(search);

			boolean handled = screen.keyPressed(new KeyEvent(SDLScancode.SDL_SCANCODE_ESCAPE, 27, 0, false));

			assertTrue(handled);
			assertTrue(screen.closed);
		}
	}

	@Test
	void isInputCapturedStopsWhenTheSearchFieldLosesFocus() {
		try (MockedStatic<Minecraft> singleton = mockStatic(Minecraft.class)) {
			singleton.when(Minecraft::getInstance).thenReturn(mock(Minecraft.class));
			TestContainerScreen screen = new TestContainerScreen();
			TextBox search = screen.addSearchField();
			search.setFocused(true);
			screen.setFocused(search);

			search.setFocused(false);

			assertFalse(screen.isInputCaptured());
		}
	}

	private static class TestContainerScreen extends ContainerScreen {
		private boolean closed;

		private TestContainerScreen() {
			super(mock(ChestMenu.class), mock(Inventory.class), Component.empty());
		}

		private TextBox addSearchField() {
			return addWidget(new TextBox(new Position(8, 8), new Dimension(80, 10)));
		}

		@Override
		public void onClose() {
			closed = true;
		}
	}
}
