package net.p3pp3rf1y.sophisticatedcore.compat.iris;

import net.neoforged.fml.loading.FMLEnvironment;
import net.p3pp3rf1y.sophisticatedcore.compat.ICompat;

public class IrisCompat implements ICompat {
	@Override
	public void setup() {
		if (FMLEnvironment.getDist().isClient()) {
			IrisCompatClient.assignPipelines();
		}
	}
}
