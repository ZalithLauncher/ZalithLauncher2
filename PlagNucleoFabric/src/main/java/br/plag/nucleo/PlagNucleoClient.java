package br.plag.nucleo;

import net.fabricmc.api.ClientModInitializer;

/** Client entrypoint for Plag Núcleo. */
public final class PlagNucleoClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        // Client-only startup. The title-screen integration is applied by the mixin.
    }
}
