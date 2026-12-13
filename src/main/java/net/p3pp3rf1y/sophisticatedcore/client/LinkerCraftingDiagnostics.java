package net.p3pp3rf1y.sophisticatedcore.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.Slot;
import net.p3pp3rf1y.sophisticatedcore.network.PacketHandler;
import net.p3pp3rf1y.sophisticatedcore.network.RequestLinkerCraftingDiagnosticsMessage;

import javax.annotation.Nullable;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;

public final class LinkerCraftingDiagnostics {
	private static int lastRequestedContainerId = -1;
	private static int lastRequestedSignature;
	@Nullable
	private static WeakReference<AbstractContainerScreen<?>> ownerScreen;
	private static boolean ownerObservedBelowTop;
	private static final Map<Integer, String> DIAGNOSTICS = new HashMap<>();

	private LinkerCraftingDiagnostics() {
	}

	static void requestIfChanged(AbstractContainerScreen<?> screen) {
		AbstractContainerMenu menu = screen.getMenu();
		AbstractContainerScreen<?> owner = getOwnerScreen();
		if (owner == null || menu != owner.getMenu()) {
			reset();
			ownerScreen = new WeakReference<>(screen);
		}
		int signature = 1;
		boolean hasCraftingGrid = false;
		for (Slot slot : menu.slots) {
			if (slot.container instanceof CraftingContainer) {
				signature = 31 * signature + 31 * slot.index + slot.getItem().hashCode();
				hasCraftingGrid = true;
			}
		}
		if (!hasCraftingGrid) {
			DIAGNOSTICS.clear();
			return;
		}
		if (menu.containerId == lastRequestedContainerId && signature == lastRequestedSignature) {
			return;
		}
		lastRequestedContainerId = menu.containerId;
		lastRequestedSignature = signature;
		DIAGNOSTICS.clear();
		PacketHandler.INSTANCE.sendToServer(new RequestLinkerCraftingDiagnosticsMessage(menu.containerId));
	}

	@Nullable
	private static AbstractContainerScreen<?> getOwnerScreen() {
		return ownerScreen == null ? null : ownerScreen.get();
	}

	static void resetIfOwnedBy(Screen screen) {
		if (screen == getOwnerScreen()) {
			reset();
		}
	}

	static void resetIfNoScreen(@Nullable Screen screen) {
		if (screen == null) {
			reset();
		}
	}

	static void onScreenRendered(Screen renderedScreen, @Nullable Screen topScreen) {
		AbstractContainerScreen<?> owner = getOwnerScreen();
		// Forge posts for covered layers first, then for the top screen to complete the pass.
		if (renderedScreen == topScreen) {
			boolean ownerRendered = owner == topScreen || ownerObservedBelowTop;
			if (ownerScreen != null && (owner == null || !ownerRendered)) {
				reset();
			}
			ownerObservedBelowTop = false;
		} else if (renderedScreen == owner) {
			ownerObservedBelowTop = true;
		}
	}

	static void reset() {
		ownerScreen = null;
		ownerObservedBelowTop = false;
		lastRequestedContainerId = -1;
		lastRequestedSignature = 0;
		DIAGNOSTICS.clear();
	}

	public static void update(int containerId, Map<Integer, String> updatedDiagnostics) {
		if (!(Minecraft.getInstance().screen instanceof AbstractContainerScreen<?> screen) || screen.getMenu().containerId != containerId) {
			return;
		}
		DIAGNOSTICS.clear();
		DIAGNOSTICS.putAll(updatedDiagnostics);
	}

	@Nullable
	public static String getStatusMessage(int slot) {
		return DIAGNOSTICS.get(slot);
	}
}
