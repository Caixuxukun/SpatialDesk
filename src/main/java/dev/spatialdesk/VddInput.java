package dev.spatialdesk;
import dev.spatialdesk.vendor.desktopscreens.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
/** Native input is available only for an active dedicated VDD session. */
final class VddInput {
 private static DesktopInput input;
 private static Panel selected;
 private static boolean returning;
 private static long returnedAt;
 private static int scan;
 private static boolean displayPrepared,restoreExclusive,focusConfirmed;
 private static long preparedAt,handoffAt,nextFocusAttempt;
 private static AppWindow nativeWindow;
 static boolean active(){return selected!=null||input!=null;}
 static boolean using(Panel panel){return selected==panel;}
 static void enter(Panel panel,int windowsScan){
  var mc=Minecraft.getInstance();if(active()||!VddPrototype.active(panel)||panel.window==null||!WindowsBridge.alive(panel.window))return;
  if(!returning)FocusLease.acquire();else restoreDisplay();returning=false;
  selected=panel;scan=windowsScan;KeyMapping.releaseAll();mc.gui.setScreen(new ControlScreen());
  focusConfirmed=false;displayPrepared=false;prepareDisplay();
 }
 private static void prepareDisplay(){
  var mc=Minecraft.getInstance();var window=mc.getWindow();
  restoreExclusive=window.isExclusiveFullscreen();
  // Exclusive fullscreen minimizes on focus loss and is throttled to 10 FPS by Minecraft.
  if(restoreExclusive)window.setExclusiveFullscreen(false);
  mc.mouseHandler.releaseMouse();
  displayPrepared=true;preparedAt=System.nanoTime();
  SpatialDesk.LOG.info("VDD application handoff: exclusive before={}",restoreExclusive);
 }
 private static void restoreDisplay(){
  if(!displayPrepared)return;
  var window=Minecraft.getInstance().getWindow();
  window.setExclusiveFullscreen(restoreExclusive);
  displayPrepared=false;
 }
 private static void handOff(){
  var mc=Minecraft.getInstance();var p=selected;if(p==null||p.window==null||!VddPrototype.active(p)){exit();return;}
  var window=AppWindow.fromHandle(p.window.handle());var monitor=Monitors.of(p.window.handle());if(window==null||monitor==null){exit();return;}
  input=new DesktopInput(VddPrototype.gameWindow(),new DesktopInput.Listener(){
   public void onHostKey(){mc.execute(VddInput::exit);}public void onHostCombo(int key){}public void onHostWheel(int delta){}
   public void onGameChosen(){mc.execute(()->{if(input!=null&&focusConfirmed&&!input.hasFocus(nativeWindow))exit();});}public void log(String message){SpatialDesk.LOG.info(message);}
  });
  input.setHostKey(scan);
  nativeWindow=window;handoffAt=System.nanoTime();nextFocusAttempt=handoffAt+250_000_000L;
  try{input.enter(monitor,window);}catch(Exception e){exit();SpatialDesk.LOG.warn("Application handoff failed",e);}
 }
 static void exit(){
  if(!active())return;
  selected=null;focusConfirmed=false;var old=input;input=null;nativeWindow=null;if(old!=null)old.exit();
  var mc=Minecraft.getInstance();returning=true;returnedAt=System.nanoTime();
  if(mc.gui.screen() instanceof ControlScreen)mc.gui.setScreen(null);
 }
 static void tick(){
  var mc=Minecraft.getInstance();
  if(active()){
   mc.getFramerateLimitTracker().onInputReceived();
   if(selected==null||selected.closed||!VddPrototype.active(selected)||mc.level==null||selected.window==null||!WindowsBridge.alive(selected.window)||!(mc.gui.screen() instanceof ControlScreen)){exit();}
   else if(input==null){
    long now=System.nanoTime();
    // Let SDL finish the mode change and release the opening Ctrl before native focus changes.
    if(displayPrepared&&now-preparedAt>=200_000_000L&&(Win32.U32.I.GetAsyncKeyState(Win32.virtualKey(scan))&0x8000)==0)handOff();
   }else if(!focusConfirmed){
    long now=System.nanoTime();
    if(input.hasFocus(nativeWindow)&&now-handoffAt>=250_000_000L){focusConfirmed=true;SpatialDesk.LOG.info("Application handoff: native foreground confirmed");}
    else if(now-handoffAt>2_000_000_000L){SpatialDesk.LOG.warn("Application handoff: foreground activation failed; returning to game");exit();}
    else if(now>=nextFocusAttempt){nextFocusAttempt=now+250_000_000L;input.focus(nativeWindow);}
   }
  }
  if(returning&&(mc.isWindowActive()||System.nanoTime()-returnedAt>3_000_000_000L)){
   returning=false;restoreDisplay();FocusLease.release();
   if(mc.isWindowActive()&&mc.gui.screen()==null)mc.mouseHandler.grabMouse();
  }
 }
 static void shutdown(){exit();if(returning){returning=false;restoreDisplay();FocusLease.release();}}
 private static final class ControlScreen extends Screen {
  ControlScreen(){super(Component.literal("正在操作应用"));}
  @Override public boolean isPauseScreen(){return false;}
  @Override public void extractBackground(GuiGraphicsExtractor g,int x,int y,float delta){}
  @Override public void extractRenderState(GuiGraphicsExtractor g,int x,int y,float delta){}
  @Override public void onClose(){VddInput.exit();}
 }
}
