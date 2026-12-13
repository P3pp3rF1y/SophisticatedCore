package net.p3pp3rf1y.sophisticatedcore.compat.craftingtweaks;

import net.blay09.mods.craftingtweaks.CraftingTweaksProviderManager;
import net.blay09.mods.craftingtweaks.api.CraftingTweaksClientAPI;
import net.blay09.mods.craftingtweaks.api.TweakType;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.world.inventory.Slot;
import net.p3pp3rf1y.sophisticatedcore.client.gui.StorageScreenBase;
import net.p3pp3rf1y.sophisticatedcore.upgrades.crafting.ICraftingUIPart;

import java.util.ArrayList;
import java.util.List;

public class CraftingUpgradeTweakUIPart implements ICraftingUIPart {
	private final StorageScreenBase<?> storageScreen;
	private final List<AbstractWidget> buttons = new ArrayList<>();

	private CraftingUpgradeTweakUIPart(StorageScreenBase<?> storageScreen) {
		this.storageScreen = storageScreen;
	}

	public static void register() {
		StorageScreenBase.setCraftingUIPartFactory(CraftingUpgradeTweakUIPart::new);
	}

	private void addButton(AbstractWidget button) {
		buttons.add(button);
		storageScreen.addCraftingTweakButton(button);
		moveButtonToFront(button);
	}

	@SuppressWarnings("unchecked")
	private void moveButtonToFront(AbstractWidget button) {
		List<GuiEventListener> children = (List<GuiEventListener>) storageScreen.children();
		children.remove(button);
		children.addFirst(button);
	}

	@Override
	public void onCraftingSlotsHidden() {
		buttons.forEach(storageScreen::removeCraftingTweakButton);
		buttons.clear();
	}

	@Override
	public int getWidth() {
		return 18;
	}

	@Override
	public void onCraftingSlotsDisplayed(List<Slot> slots) {
		onCraftingSlotsHidden();
		if (!storageScreen.areCraftingTweakButtonsReady() || slots.isEmpty()) {
			return;
		}
		Slot firstSlot = slots.getFirst();
		CraftingTweaksProviderManager.getDefaultCraftingGrid(storageScreen.getMenu()).ifPresent(craftingGrid -> {
			addButton(CraftingTweaksClientAPI.createTweakButtonRelative(craftingGrid, storageScreen, getButtonX(firstSlot), getButtonY(firstSlot, 0),
					TweakType.Rotate));
			addButton(CraftingTweaksClientAPI.createTweakButtonRelative(craftingGrid, storageScreen, getButtonX(firstSlot), getButtonY(firstSlot, 1),
					TweakType.Balance));
			addButton(CraftingTweaksClientAPI.createTweakButtonRelative(craftingGrid, storageScreen, getButtonX(firstSlot), getButtonY(firstSlot, 2),
					TweakType.Clear));
		});
	}

	private int getButtonX(Slot firstSlot) {
		return firstSlot.x - 19;
	}

	private int getButtonY(Slot firstSlot, int index) {
		return firstSlot.y + 18 * index;
	}
}
