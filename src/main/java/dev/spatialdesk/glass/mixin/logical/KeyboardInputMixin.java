package dev.spatialdesk.glass.mixin.logical;
import dev.spatialdesk.SpatialDesk;
import net.minecraft.client.KeyboardHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(KeyboardHandler.class)
public abstract class KeyboardInputMixin {
 @Inject(method="keyPress",at=@At("HEAD"),cancellable=true)
 private void spatialdesk$input(long window, int action, net.minecraft.client.input.KeyEvent event, CallbackInfo ci) {
  var desk=SpatialDesk.INSTANCE;
  if(desk!=null && desk.input.key(action,event)) ci.cancel();
 }
}
