package com.strawgolemcompat.client;

import com.strawgolemcompat.StrawGolemCompatMod;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

@Mod(value = StrawGolemCompatMod.MOD_ID, dist = Dist.CLIENT)
public final class ClientInit {
    public ClientInit(ModContainer modContainer) {
        modContainer.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }
}
