package dev.spatialdesk;
import net.minecraft.client.Minecraft;
import org.lwjgl.sdl.SDLProperties;
import org.lwjgl.sdl.SDLVideo;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
/** Each bound application owns exactly one dynamically created driver output. */
final class VddPrototype {
 private static final Map<Panel,VddSession> sessions=new ConcurrentHashMap<>();
 private static final ExecutorService manager=Executors.newSingleThreadExecutor(r->{var t=new Thread(r,"SpatialDesk display manager");t.setDaemon(true);return t;});
 private static final AtomicBoolean queued=new AtomicBoolean();
 private static RsDriver driver;
 private static volatile long nextScan;
 private static long retryDriver;
 private static boolean hadWorld;
 private static volatile long generation;
 static volatile String driverStatus="显示器驱动尚未连接";
 static long gameWindow(){var mc=Minecraft.getInstance();return SDLProperties.SDL_GetPointerProperty(SDLVideo.SDL_GetWindowProperties(mc.getWindow().handle()),SDLVideo.SDL_PROP_WINDOW_WIN32_HWND_POINTER,0L);}
 static boolean active(Panel p){return session(p)!=null;}
 static VddSession session(Panel p){return p==null?null:sessions.get(p);}
 static void remove(Panel p){if(VddInput.using(p))VddInput.exit();var s=sessions.remove(p);if(s!=null)manager.execute(()->close(s));nextScan=0;}
 static void resized(Panel p){if(VddInput.using(p))VddInput.exit();nextScan=0;}
 static void retryConnection(){manager.execute(()->retryDriver=0);nextScan=0;}
 private static void close(VddSession s){try{s.close();}catch(Exception e){SpatialDesk.LOG.warn("Display cleanup failed",e);}}
 private static void closeAll(){sessions.values().forEach(VddPrototype::close);sessions.clear();if(driver!=null)driver.close();driver=null;retryDriver=0;}
 static void stop(){VddInput.exit();generation++;nextScan=0;manager.execute(VddPrototype::closeAll);}
 static void shutdown(){VddInput.exit();generation++;try{manager.submit(VddPrototype::closeAll).get(10,TimeUnit.SECONDS);}catch(Exception e){SpatialDesk.LOG.warn("Display shutdown could not finish",e);}manager.shutdown();}
 static void tick(){
  VddInput.tick();var mc=Minecraft.getInstance();
  if(mc.level==null){if(hadWorld)stop();hadWorld=false;return;}hadWorld=true;
  if(System.nanoTime()<nextScan||!queued.compareAndSet(false,true))return;nextScan=System.nanoTime()+500_000_000L;
  var desired=List.copyOf(SpatialDesk.INSTANCE.panels);long epoch=generation;
  manager.execute(()->{
   try{
    if(epoch!=generation)return;
    // Native app closure also removes its world panel; placeholders restored from disk are retained.
    for(var p:desired)if(!p.closed&&p.window!=null&&!WindowsBridge.alive(p.window)){
     var bound=p.window;mc.execute(()->{if(!p.closed&&p.window==bound&&!WindowsBridge.alive(bound))SpatialDesk.INSTANCE.remove(p);});
    }
    for(var p:List.copyOf(sessions.keySet())){
     var s=sessions.get(p);if(s==null)continue;
     if(p.closed||!desired.contains(p)||p.window==null||!p.window.equals(s.window)||!WindowsBridge.alive(p.window)||!p.displaySize.equals(s.size)){
      sessions.remove(p,s);close(s);
     }else s.refreshMonitor();
    }
    var live=desired.stream().filter(p->!p.closed&&p.window!=null&&WindowsBridge.alive(p.window)).limit(4).toList();
    if(live.isEmpty())return;
    if(driver==null){
     if(System.nanoTime()<retryDriver)return;
     try{driver=new RsDriver();driverStatus="独立显示器驱动已连接";}
     catch(Exception e){retryDriver=RsDriver.installedVersion().isEmpty()?System.nanoTime()+5_000_000_000L:Long.MAX_VALUE;driverStatus=e.getMessage();for(var p:live)p.displayStatus=driverStatus;return;}
    }
    for(var p:live){
     if(sessions.containsKey(p)||p.closed||epoch!=generation)continue;
     var bound=p.window;var size=p.displaySize;
     try{
      p.displayStatus="正在创建 "+size.width()+" × "+size.height()+" 显示器…";
      var output=driver.create(size);
      sessions.values().forEach(VddSession::refreshMonitor);
      if(p.closed||epoch!=generation||p.window!=bound||!p.displaySize.equals(size)){output.close();continue;}
      var session=VddSession.dedicated(bound,output);
      if(p.closed||epoch!=generation){session.close();continue;}
      sessions.put(p,session);p.pending.set(null);p.displayStatus=size.width()+" × "+size.height()+" · 60 Hz · 独立显示器";
     }catch(Exception e){p.displayStatus="显示器创建失败："+e.getMessage();SpatialDesk.LOG.warn("Dedicated display failed",e);nextScan=System.nanoTime()+5_000_000_000L;}
    }
   }catch(Exception e){driverStatus=e.getMessage();SpatialDesk.LOG.warn("Display management failed",e);}finally{queued.set(false);}
  });
 }
}
