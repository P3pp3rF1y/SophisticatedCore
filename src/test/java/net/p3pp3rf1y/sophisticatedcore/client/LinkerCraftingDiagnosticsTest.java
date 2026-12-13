package net.p3pp3rf1y.sophisticatedcore.client;

import net.minecraft.SharedConstants;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class LinkerCraftingDiagnosticsTest {
	@BeforeAll
	static void bootstrap() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@AfterEach
	void reset() {
		LinkerCraftingDiagnostics.reset();
	}

	@Test
	void onlyClosingTheExactOwnerClearsState() throws ReflectiveOperationException {
		AbstractContainerScreen<?> owner = screen(menuWithoutGrid());
		seedRequestedState(owner);

		LinkerCraftingDiagnostics.resetIfOwnedBy(screen(menuWithoutGrid()));
		assertPreserved(owner);
		LinkerCraftingDiagnostics.resetIfOwnedBy(screen(owner.getMenu()));
		assertPreserved(owner);

		LinkerCraftingDiagnostics.onScreenRendered(owner, coverScreen());
		LinkerCraftingDiagnostics.resetIfOwnedBy(owner);
		assertCleared();
	}

	@Test
	void coveredOwnerSurvivesRepeatedPassesButAnEventlessPopClearsIt() throws ReflectiveOperationException {
		AbstractContainerScreen<?> owner = screen(menuWithoutGrid());
		Screen cover = coverScreen();
		seedRequestedState(owner);

		for (int pass = 0; pass < 3; pass++) {
			LinkerCraftingDiagnostics.resetIfNoScreen(cover);
			assertPreserved(owner);
			LinkerCraftingDiagnostics.onScreenRendered(owner, cover);
			LinkerCraftingDiagnostics.onScreenRendered(cover, cover);
			assertPreserved(owner);
			assertFalse(field("ownerObservedBelowTop").getBoolean(null));
		}

		LinkerCraftingDiagnostics.onScreenRendered(cover, cover);
		assertCleared();
	}

	@Test
	void returningToGameplayClearsStateWithoutAnOwnerCloseOrRenderPass() throws ReflectiveOperationException {
		AbstractContainerScreen<?> owner = screen(menuWithoutGrid());
		Screen cover = coverScreen();
		seedRequestedState(owner);
		LinkerCraftingDiagnostics.onScreenRendered(owner, cover);
		LinkerCraftingDiagnostics.onScreenRendered(cover, cover);

		LinkerCraftingDiagnostics.resetIfNoScreen(null);

		assertCleared();
	}

	@Test
	void aTopOwnerPreservesStateAndConsumesThePassMarker() throws ReflectiveOperationException {
		AbstractContainerScreen<?> owner = screen(menuWithoutGrid());
		Screen cover = coverScreen();
		seedRequestedState(owner);

		LinkerCraftingDiagnostics.onScreenRendered(owner, cover);
		LinkerCraftingDiagnostics.onScreenRendered(owner, owner);
		assertPreserved(owner);
		assertFalse(field("ownerObservedBelowTop").getBoolean(null));

		Screen revealed = coverScreen();
		LinkerCraftingDiagnostics.onScreenRendered(revealed, revealed);
		assertCleared();
	}

	@Test
	void logoutResetClearsRequestState() throws ReflectiveOperationException {
		AbstractContainerScreen<?> owner = screen(menuWithoutGrid());
		seedRequestedState(owner);
		LinkerCraftingDiagnostics.onScreenRendered(owner, coverScreen());

		LinkerCraftingDiagnostics.reset();

		assertCleared();
	}

	@Test
	void changingToAMenuWithoutACraftingGridClearsOldStateAndDoesNotRequest() throws ReflectiveOperationException {
		AbstractContainerScreen<?> owner = screen(menuWithoutGrid());
		seedRequestedState(owner);
		AbstractContainerScreen<?> next = screen(menuWithoutGrid());

		LinkerCraftingDiagnostics.requestIfChanged(next);

		assertSame(next, requestedOwner());
		assertClearedMarkersAndStatus();
	}

	@Test
	void anotherForegroundScreenForTheSameMenuKeepsTheOriginalOwner() throws ReflectiveOperationException {
		AbstractContainerScreen<?> owner = screen(menuWithoutGrid());
		seedRequestedState(owner);

		LinkerCraftingDiagnostics.requestIfChanged(screen(owner.getMenu()));

		assertSame(owner, requestedOwner());
		assertEquals(owner.getMenu().containerId, field("lastRequestedContainerId").getInt(null));
		assertEquals(123, field("lastRequestedSignature").getInt(null));
	}

	private static Screen coverScreen() {
		return new Screen(Component.empty()) {
		};
	}

	private static AbstractContainerScreen<?> screen(AbstractContainerMenu menu) {
		return new AbstractContainerScreen<>(menu, new Inventory(null), Component.empty()) {
			@Override
			protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
				// The test drives lifecycle observations, not drawing.
			}
		};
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

	@SuppressWarnings("unchecked")
	private static void seedRequestedState(AbstractContainerScreen<?> owner) throws ReflectiveOperationException {
		// Seed a previously requested state without a running client or a packet send.
		LinkerCraftingDiagnostics.requestIfChanged(owner);
		field("lastRequestedContainerId").setInt(null, owner.getMenu().containerId);
		field("lastRequestedSignature").setInt(null, 123);
		((Map<Integer, String>) field("DIAGNOSTICS").get(null)).put(0, "status");
	}

	private static Object requestedOwner() throws ReflectiveOperationException {
		WeakReference<?> owner = (WeakReference<?>) field("ownerScreen").get(null);
		return owner == null ? null : owner.get();
	}

	private static void assertCleared() throws ReflectiveOperationException {
		assertNull(field("ownerScreen").get(null));
		assertFalse(field("ownerObservedBelowTop").getBoolean(null));
		assertClearedMarkersAndStatus();
	}

	private static void assertPreserved(AbstractContainerScreen<?> owner) throws ReflectiveOperationException {
		assertSame(owner, requestedOwner());
		assertEquals(owner.getMenu().containerId, field("lastRequestedContainerId").getInt(null));
		assertEquals(123, field("lastRequestedSignature").getInt(null));
		assertEquals("status", LinkerCraftingDiagnostics.getStatusMessage(0));
	}

	private static void assertClearedMarkersAndStatus() throws ReflectiveOperationException {
		assertEquals(-1, field("lastRequestedContainerId").getInt(null));
		assertEquals(0, field("lastRequestedSignature").getInt(null));
		assertNull(LinkerCraftingDiagnostics.getStatusMessage(0));
	}

	private static Field field(String name) throws ReflectiveOperationException {
		Field field = LinkerCraftingDiagnostics.class.getDeclaredField(name);
		field.setAccessible(true);
		return field;
	}
}
