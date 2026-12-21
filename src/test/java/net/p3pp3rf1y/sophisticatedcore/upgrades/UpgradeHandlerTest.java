package net.p3pp3rf1y.sophisticatedcore.upgrades;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.p3pp3rf1y.sophisticatedcore.api.IStorageWrapper;
import net.p3pp3rf1y.sophisticatedcore.inventory.ContainerContents;
import net.p3pp3rf1y.sophisticatedcore.renderdata.RenderDataHandler;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

class UpgradeHandlerTest {
	@BeforeAll
	static void bootstrap() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void isWrapperActiveDoesNotInitializeWrappers() {
		IStorageWrapper storage = mock(IStorageWrapper.class);
		UpgradeHandler upgrades = new UpgradeHandler(0, storage, new ContainerContents(), () -> {
		}, () -> {
		});
		clearInvocations(storage);

		assertFalse(upgrades.isWrapperActive(mock(IUpgradeWrapper.class)));

		verifyNoInteractions(storage);
	}

	@Test
	void isWrapperActiveTracksReplacementWithoutRunningInitializationHooks() {
		IStorageWrapper storage = mock(IStorageWrapper.class);
		when(storage.getRenderDataHandler()).thenReturn(mock(RenderDataHandler.class));
		UpgradeHandler upgrades = spy(new UpgradeHandler(0, storage, new ContainerContents(), () -> {
		}, () -> {
		}));
		IUpgradeWrapper original = mock(IUpgradeWrapper.class);
		IUpgradeWrapper replacement = mock(IUpgradeWrapper.class);
		Map<Integer, IUpgradeWrapper> wrappers = upgrades.getSlotWrappers();
		wrappers.put(0, original);
		clearInvocations(upgrades, storage, original, replacement);

		assertTrue(upgrades.isWrapperActive(original));
		wrappers.put(0, replacement);
		assertFalse(upgrades.isWrapperActive(original));
		assertTrue(upgrades.isWrapperActive(replacement));
		wrappers.clear();
		assertFalse(upgrades.isWrapperActive(replacement));

		verify(upgrades, never()).getSlotWrappers();
		verifyNoInteractions(storage, original, replacement);
	}
}
