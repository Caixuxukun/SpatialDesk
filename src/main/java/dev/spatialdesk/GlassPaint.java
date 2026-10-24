package dev.spatialdesk;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import dev.spatialdesk.glass.client.api.ReGlassApi;
import dev.spatialdesk.glass.client.api.WidgetStyle;

final class GlassPaint {
    private static final WidgetStyle QUIET=WidgetStyle.create().tint(0xe5edf4,0.12f).blurRadius(10)
        .smoothing(0.1f).shadow(12f,0.16f,0f,3f).shadowColor(0x000000,0.6f);
    private static final WidgetStyle ACTIVE=WidgetStyle.create().tint(0xffffff,0.25f).blurRadius(10)
        .smoothing(0.1f).shadow(10f,0.15f,0f,2f).shadowColor(0x000000,0.6f);
    static void pill(GuiGraphicsExtractor g,int x,int y,int w,int h,int radius,boolean active) {
        ReGlassApi.create(g).dimensions(x,y,w,h).cornerRadius(radius).style(active?ACTIVE:QUIET).hover(active?1:0).render();
    }
}
