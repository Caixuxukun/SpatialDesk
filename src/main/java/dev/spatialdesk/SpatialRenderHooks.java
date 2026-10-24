package dev.spatialdesk;
import net.minecraft.client.renderer.state.level.CameraRenderState;
/** Draw after world compositing, before vanilla hands and screen effects. */
public final class SpatialRenderHooks {
 public static boolean hideCrosshair(){return VddInput.active();}
 public static void captureWorldDepth(){
  var desk=SpatialDesk.INSTANCE;
  if(desk!=null)WorldGlassRenderer.captureDepth(desk);
 }
 public static void render(CameraRenderState camera){
  var desk=SpatialDesk.INSTANCE;
  if(desk!=null)WorldGlassRenderer.render(camera,desk);
 }
}
