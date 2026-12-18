package br.plag.nucleo.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Adds Plag branding to the in-game Minecraft title menu (not the Android launcher). */
@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin {
    @Shadow public int width;
    @Shadow public int height;
    @Shadow protected abstract <T extends AbstractWidget> T addRenderableWidget(T widget);

    @Inject(method = "init", at = @At("TAIL"))
    private void plagNucleo$addMenuButton(CallbackInfo ci) {
        this.addRenderableWidget(Button.builder(
                Component.literal("Plag Núcleo"),
                button -> {}
        ).bounds(this.width - 112, this.height - 28, 100, 20).build());
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void plagNucleo$drawEditionTitle(
            GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci
    ) {
        graphics.drawCenteredString(
                Minecraft.getInstance().font,
                Component.literal("Minecraft Plag Edition"),
                this.width / 2,
                8,
                0xFFFFFF
        );
    }
}
