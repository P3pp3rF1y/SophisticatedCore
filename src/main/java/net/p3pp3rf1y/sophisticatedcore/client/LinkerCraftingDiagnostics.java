package net.p3pp3rf1y.sophisticatedcore.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.Slot;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.p3pp3rf1y.sophisticatedcore.common.gui.ICraftingContainer;
import net.p3pp3rf1y.sophisticatedcore.common.gui.StorageContainerMenuBase;
import net.p3pp3rf1y.sophisticatedcore.common.gui.UpgradeContainerBase;
import net.p3pp3rf1y.sophisticatedcore.network.RequestLinkerCraftingDiagnosticsPayload;
import net.p3pp3rf1y.sophisticatedcore.network.SyncLinkerCraftingDiagnosticsPayload;

import javax.annotation.Nullable;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.List;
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
		if (menu instanceof StorageContainerMenuBase<?> storageContainer) {
			for (UpgradeContainerBase<?, ?> upgradeContainer : storageContainer.getUpgradeContainers().values()) {
				if (upgradeContainer instanceof ICraftingContainer craftingContainer) {
					for (int slot = 0; slot < craftingContainer.getCraftMatrix().getContainerSize(); slot++) {
						signature = 31 * signature + craftingContainer.getCraftMatrix().getItem(slot).hashCode();
					}
					hasCraftingGrid = true;
				}
			}
		}
		if (!hasCraftingGrid) {
			// A storage upgrade grid can disappear without changing the open menu.
			if (menu instanceof StorageContainerMenuBase<?>) {
				DIAGNOSTICS.clear();
				lastRequestedContainerId = -1;
				lastRequestedSignature = 0;
			}
			return;
		}
		if (menu.containerId == lastRequestedContainerId && signature == lastRequestedSignature) {
			return;
		}
		lastRequestedContainerId = menu.containerId;
		lastRequestedSignature = signature;
		DIAGNOSTICS.clear();
		ClientPacketDistributor.sendToServer(new RequestLinkerCraftingDiagnosticsPayload(menu.containerId));
	}

	@Nullable
	private static AbstractContainerScreen<?> getOwnerScreen() {
		return ownerScreen == null ? null : ownerScreen.get();
	}

	static boolean isOwnedBy(Screen screen) {
		return screen == getOwnerScreen();
	}

	static void resetIfOwnedBy(Screen screen) {
		if (isOwnedBy(screen)) {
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

	public static void update(int containerId, List<SyncLinkerCraftingDiagnosticsPayload.Diagnostic> updatedDiagnostics) {
		if (!(Minecraft.getInstance().screen instanceof AbstractContainerScreen<?> screen) || screen.getMenu().containerId != containerId) {
			return;
		}
		DIAGNOSTICS.clear();
		updatedDiagnostics.forEach(diagnostic -> DIAGNOSTICS.put(diagnostic.slot(), diagnostic.statusMessageKey()));
	}

	@Nullable
	public static String getStatusMessage(int slot) {
		return DIAGNOSTICS.get(slot);
	}
}
