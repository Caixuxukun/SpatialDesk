package dev.spatialdesk.glass.mixin.logical;
import dev.spatialdesk.SpatialDesk;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(MouseHandler.class)
public abstract class MouseInputMixin {
 @Inject(method="onButton",at=@At("HEAD"),cancellable=true)
 private void spatialdesk$input(long window, net.minecraft.client.input.MouseButtonInfo button, int action, CallbackInfo ci) {
  var desk=SpatialDesk.INSTANCE;
  if(desk!=null && desk.input.mouse(button.button(),action)) ci.cancel();
 }
}
