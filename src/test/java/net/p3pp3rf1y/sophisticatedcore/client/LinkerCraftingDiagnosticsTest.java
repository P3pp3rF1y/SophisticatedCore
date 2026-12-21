package net.p3pp3rf1y.sophisticatedcore.client;

import net.minecraft.SharedConstants;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.MockedStatic;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;

class LinkerCraftingDiagnosticsTest {
	private MockedStatic<ClientPacketDistributor> packets;

	@BeforeAll
	static void bootstrap() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@BeforeEach
	void captureRequests() {
		packets = mockStatic(ClientPacketDistributor.class);
	}

	@AfterEach
	void reset() {
		try {
			LinkerCraftingDiagnostics.reset();
		} finally {
			packets.close();
		}
	}

	@ParameterizedTest
	@EnumSource(UnrelatedScreen.class)
	void resetIfOwnedByIgnoresOtherScreens(UnrelatedScreen relationship) {
		AbstractContainerScreen<?> owner = screen(menuWithGrid());
		LinkerCraftingDiagnostics.requestIfChanged(owner);
		Screen other = relationship == UnrelatedScreen.SAME_MENU ? screen(owner.getMenu()) : screen(menuWithGrid());

		LinkerCraftingDiagnostics.resetIfOwnedBy(other);

		assertTrue(LinkerCraftingDiagnostics.isOwnedBy(owner));
	}

	@Test
	void resetIfOwnedByClearsTheExactOwner() {
		AbstractContainerScreen<?> owner = screen(menuWithGrid());
		LinkerCraftingDiagnostics.requestIfChanged(owner);

		LinkerCraftingDiagnostics.resetIfOwnedBy(owner);

		assertFalse(LinkerCraftingDiagnostics.isOwnedBy(owner));
	}

	@Test
	void onScreenRenderedRetainsACoveredOwnerUntilItStopsRendering() {
		AbstractContainerScreen<?> owner = screen(menuWithGrid());
		Screen cover = mock(Screen.class);
		LinkerCraftingDiagnostics.requestIfChanged(owner);

		for (int pass = 0; pass < 3; pass++) {
			LinkerCraftingDiagnostics.resetIfNoScreen(cover);
			LinkerCraftingDiagnostics.onScreenRendered(owner, cover);
			LinkerCraftingDiagnostics.onScreenRendered(cover, cover);
			assertTrue(LinkerCraftingDiagnostics.isOwnedBy(owner));
		}
		LinkerCraftingDiagnostics.onScreenRendered(cover, cover);

		assertFalse(LinkerCraftingDiagnostics.isOwnedBy(owner));
	}

	@Test
	void resetIfNoScreenClearsTheOwnerWhenReturningToGameplay() {
		AbstractContainerScreen<?> owner = screen(menuWithGrid());
		LinkerCraftingDiagnostics.requestIfChanged(owner);

		LinkerCraftingDiagnostics.resetIfNoScreen(null);

		assertFalse(LinkerCraftingDiagnostics.isOwnedBy(owner));
	}

	@Test
	void onScreenRenderedKeepsTheOwnerWhenItBecomesTheTopScreen() {
		AbstractContainerScreen<?> owner = screen(menuWithGrid());
		LinkerCraftingDiagnostics.requestIfChanged(owner);
		LinkerCraftingDiagnostics.onScreenRendered(owner, mock(Screen.class));

		LinkerCraftingDiagnostics.onScreenRendered(owner, owner);

		assertTrue(LinkerCraftingDiagnostics.isOwnedBy(owner));
	}

	@Test
	void onScreenRenderedConsumesThePreviousPassMarker() {
		AbstractContainerScreen<?> owner = screen(menuWithGrid());
		LinkerCraftingDiagnostics.requestIfChanged(owner);
		LinkerCraftingDiagnostics.onScreenRendered(owner, mock(Screen.class));
		LinkerCraftingDiagnostics.onScreenRendered(owner, owner);
		Screen revealed = mock(Screen.class);

		LinkerCraftingDiagnostics.onScreenRendered(revealed, revealed);

		assertFalse(LinkerCraftingDiagnostics.isOwnedBy(owner));
	}

	@Test
	void requestIfChangedSendsAgainAfterReset() {
		AbstractContainerScreen<?> owner = screen(menuWithGrid());
		LinkerCraftingDiagnostics.requestIfChanged(owner);
		LinkerCraftingDiagnostics.reset();

		LinkerCraftingDiagnostics.requestIfChanged(owner);

		packets.verify(() -> ClientPacketDistributor.sendToServer(any()), times(2));
		assertTrue(LinkerCraftingDiagnostics.isOwnedBy(owner));
	}

	@Test
	void requestIfChangedDoesNotSendForAMenuWithoutACraftingGrid() {
		AbstractContainerScreen<?> owner = screen(menuWithGrid());
		LinkerCraftingDiagnostics.requestIfChanged(owner);
		AbstractContainerScreen<?> next = screen(menuWithoutGrid());

		LinkerCraftingDiagnostics.requestIfChanged(next);

		assertFalse(LinkerCraftingDiagnostics.isOwnedBy(owner));
		assertTrue(LinkerCraftingDiagnostics.isOwnedBy(next));
		packets.verify(() -> ClientPacketDistributor.sendToServer(any()), times(1));
	}

	@Test
	void requestIfChangedKeepsTheOriginalScreenForTheSameMenu() {
		AbstractContainerScreen<?> owner = screen(menuWithGrid());
		LinkerCraftingDiagnostics.requestIfChanged(owner);
		AbstractContainerScreen<?> other = screen(owner.getMenu());

		LinkerCraftingDiagnostics.requestIfChanged(other);

		assertTrue(LinkerCraftingDiagnostics.isOwnedBy(owner));
		assertFalse(LinkerCraftingDiagnostics.isOwnedBy(other));
		packets.verify(() -> ClientPacketDistributor.sendToServer(any()), times(1));
	}

	@Test
	void requestIfChangedDoesNotRepeatAnUnchangedRequest() {
		AbstractContainerScreen<?> owner = screen(menuWithGrid());
		LinkerCraftingDiagnostics.requestIfChanged(owner);

		LinkerCraftingDiagnostics.requestIfChanged(owner);

		packets.verify(() -> ClientPacketDistributor.sendToServer(any()), times(1));
	}

	private static AbstractContainerScreen<?> screen(AbstractContainerMenu menu) {
		AbstractContainerScreen<?> screen = mock(AbstractContainerScreen.class);
		doReturn(menu).when(screen).getMenu();
		return screen;
	}

	private static AbstractContainerMenu menuWithGrid() {
		AbstractContainerMenu menu = menuWithoutGrid();
		CraftingContainer crafting = mock(CraftingContainer.class);
		when(crafting.getItem(anyInt())).thenReturn(ItemStack.EMPTY);
		menu.slots.add(new Slot(crafting, 0, 0, 0, Slot.Section.CONTAINER));
		return menu;
	}

	private static AbstractContainerMenu menuWithoutGrid() {
		return new AbstractContainerMenu(null, 7) {
			@Override
			public ItemStack quickMoveStack(Player player, int index) {
				return ItemStack.EMPTY;
			}

			@Override
			public boolean stillValid(Player player) {
				return true;
			}
		};
	}

	private enum UnrelatedScreen {
		SAME_MENU, DIFFERENT_MENU
	}
}
