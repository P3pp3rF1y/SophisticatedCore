package net.p3pp3rf1y.sophisticatedcore.client.init;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.registries.DependentDeferredRegister;
import net.p3pp3rf1y.sophisticatedcore.SophisticatedCore;
import net.p3pp3rf1y.sophisticatedcore.upgrades.jukebox.JukeboxUpgradeNoteParticle;

import static net.p3pp3rf1y.sophisticatedcore.init.ModParticles.JUKEBOX_NOTE;

public class ModParticles {
	private ModParticles() {
	}

	public static void registerFactories(IEventBus modBus) {
		DependentDeferredRegister.ParticleProviders providers = DependentDeferredRegister.createParticleProviders(SophisticatedCore.MOD_ID);
		providers.registerSpriteRegistration(JUKEBOX_NOTE, JukeboxUpgradeNoteParticle.Factory::new);
		providers.register(modBus);
	}
}
