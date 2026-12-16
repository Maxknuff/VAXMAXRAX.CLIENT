package com.vax.client;

import com.vax.VAXMAXRAXCLIENT;
import net.fabricmc.api.ClientModInitializer;

public class VAXMAXRAXCLIENTClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		VAXMAXRAXCLIENT.LOGGER.info("Client-Bootstrapper bereit.");
	}
}
