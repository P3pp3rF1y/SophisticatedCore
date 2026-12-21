package net.p3pp3rf1y.sophisticatedcore.client.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.p3pp3rf1y.sophisticatedcore.api.IStorageWrapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

class ClientStorageContentsTooltipBaseTest {
	@AfterEach
	void resetRefreshFlag() {
		ClientStorageContentsTooltipBase.refreshContents();
	}

	@Test
	void getWidthDoesNotRequestAnotherLayoutForFreshComponentsWithUnchangedContents() {
		Minecraft minecraft = mock(Minecraft.class);
		LocalPlayer player = mock(LocalPlayer.class);
		ClientLevel level = mock(ClientLevel.class);
		minecraft.player = player;
		when(player.level()).thenReturn(level);
		IStorageWrapper wrapper = mock(IStorageWrapper.class);
		when(wrapper.getContentsUuid()).thenReturn(Optional.of(UUID.randomUUID()));
		Font font = mock(Font.class);
		try (MockedStatic<Minecraft> singleton = mockStatic(Minecraft.class)) {
			singleton.when(Minecraft::getInstance).thenReturn(minecraft);
			TestTooltip first = new TestTooltip(wrapper);
			first.getWidth(font);
			assertEquals(1, first.layoutRequests);

			TestTooltip nextFrame = new TestTooltip(wrapper);
			nextFrame.getWidth(font);
			nextFrame.getHeight(font);

			assertEquals(0, nextFrame.layoutRequests);
		}
	}

	@Test
	void getWidthRequestsAnotherLayoutWhenExistingWrapperBecomesStale() {
		Minecraft minecraft = mock(Minecraft.class);
		LocalPlayer player = mock(LocalPlayer.class);
		when(player.level()).thenReturn(mock(ClientLevel.class));
		minecraft.player = player;
		IStorageWrapper wrapper = mock(IStorageWrapper.class);
		when(wrapper.getContentsUuid()).thenReturn(Optional.of(UUID.randomUUID()));
		Font font = mock(Font.class);
		try (MockedStatic<Minecraft> singleton = mockStatic(Minecraft.class)) {
			singleton.when(Minecraft::getInstance).thenReturn(minecraft);
			TestTooltip tooltip = new TestTooltip(wrapper);
			tooltip.getWidth(font);
			tooltip.layoutRequests = 0;
			tooltip.stale = true;

			tooltip.getWidth(font);

			assertEquals(1, tooltip.layoutRequests);
		}
	}

	private static class TestTooltip extends ClientStorageContentsTooltipBase {
		private final IStorageWrapper wrapper;
		private int layoutRequests;
		private boolean stale;

		private TestTooltip(IStorageWrapper wrapper) {
			this.wrapper = wrapper;
		}

		@Override
		protected IStorageWrapper getTooltipStorageWrapper() {
			stale = false;
			return wrapper;
		}

		@Override
		protected boolean isTooltipStorageWrapperStale() {
			return stale;
		}

		@Override
		protected void sendInventorySyncRequest(UUID uuid) {
		}

		@Override
		protected boolean shouldRefreshContents() {
			if (super.shouldRefreshContents()) {
				layoutRequests++;
				setShouldRefreshContents(false);
			}
			return false;
		}
	}
}
