package dev.panoramastudio.integration;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import dev.panoramastudio.gui.PanoramaStudioScreen;

public final class PanoramaStudioModMenu implements ModMenuApi {
	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory() {
		return PanoramaStudioScreen::new;
	}
}
