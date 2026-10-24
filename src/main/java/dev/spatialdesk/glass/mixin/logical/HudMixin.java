package dev.spatialdesk.glass.mixin.logical;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(Hud.class)
public abstract class HudMixin {
 @Inject(method="extractCrosshair",at=@At("HEAD"),cancellable=true)
 private void spatialdesk$hideCrosshair(CallbackInfo ci){
  if(dev.spatialdesk.SpatialRenderHooks.hideCrosshair())ci.cancel();
 }
}
