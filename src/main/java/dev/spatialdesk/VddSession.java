package dev.spatialdesk;
import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinUser;
import dev.spatialdesk.vendor.desktopscreens.*;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
/** One application, owned monitor, GPU capture session and glass backdrop. */
final class VddSession implements AutoCloseable {
 final WindowsBridge.Window window;volatile Monitor monitor;
 private final WinUser.WINDOWPLACEMENT original=new WinUser.WINDOWPLACEMENT();
 private volatile DesktopCapture capture;
 private RsDriver.Owned owned;
 final DisplaySize size;
 private NativeBackdrop backdrop;
 private boolean moved;private volatile boolean closed;
 private long lastFrame;
 private volatile WindowCapture.Bounds cell;
 volatile WindowCapture.Bounds bounds;
 VddSession(WindowsBridge.Window window,Monitor monitor,DesktopCapture capture,WindowCapture.Bounds cell)throws Exception{
  this.window=window;this.monitor=monitor;this.capture=capture;this.cell=cell;
  this.size=new DisplaySize(monitor.width,monitor.height);
  var hwnd=WindowsBridge.hwnd(window.handle());Pointer dpi=WindowsNative.API.SetThreadDpiAwarenessContext(Pointer.createConstant(-4L));
  try{
   if(!WindowsBridge.alive(window)||!User32.INSTANCE.GetWindowPlacement(hwnd,original).booleanValue())throw new IllegalStateException("无法读取应用位置");
   backdrop=new NativeBackdrop(monitor,cell);moved=true;User32.INSTANCE.ShowWindow(hwnd,4);place(cell);
  }catch(Exception e){close();throw e;}finally{if(dpi!=null)WindowsNative.API.SetThreadDpiAwarenessContext(dpi);}
 }
 static VddSession dedicated(WindowsBridge.Window window,RsDriver.Owned output)throws Exception{
  var m=output.resolve();if(m==null){output.close();throw new IllegalStateException("新显示器尚未稳定");}
  var capture=screenCapture(m);
  try{
   var session=new VddSession(window,m,capture,new WindowCapture.Bounds(m.x,m.y,m.width,m.height));
   session.owned=output;
   // SetWindowPlacement maximizes without activating a different application during world play.
   var previous=Win32.U32.I.GetForegroundWindow();var placement=new WinUser.WINDOWPLACEMENT();
   if(User32.INSTANCE.GetWindowPlacement(WindowsBridge.hwnd(window.handle()),placement).booleanValue()){
    placement.showCmd=3;User32.INSTANCE.SetWindowPlacement(WindowsBridge.hwnd(window.handle()),placement);
   }
   if(WindowsBridge.hwnd(window.handle()).equals(Win32.U32.I.GetForegroundWindow()))Win32.forceForeground(previous);
   return session;
  }catch(Exception e){capture.close();output.close();throw e;}
 }
 private static DesktopCapture screenCapture(Monitor m){
  var capture=new DesktopCapture(m,true,SpatialDesk.LOG::info);capture.setDrawCursor(true);
  // This driver does not reliably expose a DXGI output. Reuse upstream GPU monitor WGC.
  capture.setDuplicationAllowed(false);return capture;
 }
 synchronized void refreshMonitor(){
  if(closed||owned==null)return;var current=owned.resolve();if(current==null)return;
  if(current.name.equals(monitor.name)&&current.x==monitor.x&&current.y==monitor.y&&current.sameAs(monitor))return;
  capture.close();monitor=current;capture=screenCapture(current);lastFrame=0;
  place(new WindowCapture.Bounds(current.x,current.y,current.width,current.height));
 }
 synchronized void place(WindowCapture.Bounds cell){
  if(closed)return;this.cell=cell;Pointer dpi=WindowsNative.API.SetThreadDpiAwarenessContext(Pointer.createConstant(-4L));
  try{
   if(!User32.INSTANCE.SetWindowPos(WindowsBridge.hwnd(window.handle()),null,cell.x(),cell.y(),cell.width(),cell.height(),0x0014))throw new IllegalStateException("无法移动应用");
   backdrop.resize(cell);backdrop.behind(window.handle());
  }finally{if(dpi!=null)WindowsNative.API.SetThreadDpiAwarenessContext(dpi);}
 }
 synchronized BufferedImage poll(){
  if(closed||!WindowsBridge.alive(window))return null;
  Pointer dpi=WindowsNative.API.SetThreadDpiAwarenessContext(Pointer.createConstant(-4L));
  try{
   int[] rect=Win32.rectOn(window.handle(),monitor);if(rect==null)return null;
   // Maximized DWM frames may extend a few pixels outside the monitor.
   rect[0]=Math.max(rect[0],monitor.x);rect[1]=Math.max(rect[1],monitor.y);
   rect[2]=Math.min(rect[2],monitor.x+monitor.width);rect[3]=Math.min(rect[3],monitor.y+monitor.height);
   if(rect[2]<=rect[0]||rect[3]<=rect[1])return null;
   var area=new WindowCapture.Bounds(rect[0],rect[1],rect[2]-rect[0],rect[3]-rect[1]);
   var result=new BufferedImage[1];
   lastFrame=capture.readLatest(lastFrame,(address,w,h)->{
    int x=area.x()-monitor.x,y=area.y()-monitor.y;
    if(w!=monitor.width||h!=monitor.height||x<0||y<0||x+area.width()>w||y+area.height()>h)return;
    result[0]=CapturePixels.copy(address,w,h,x,y,area.width(),area.height());
   });
   if(result[0]!=null)bounds=area;return result[0];
  }finally{if(dpi!=null)WindowsNative.API.SetThreadDpiAwarenessContext(dpi);}
 }
 String method(){return capture.method();}
 void present(BufferedImage image,WindowCapture.Bounds area){if(!closed)backdrop.submit(image,area);}
 @Override public synchronized void close(){
  if(closed)return;closed=true;if(backdrop!=null)backdrop.close();
  if(moved&&WindowsBridge.alive(window)){
   Pointer dpi=WindowsNative.API.SetThreadDpiAwarenessContext(Pointer.createConstant(-4L));
   try{User32.INSTANCE.SetWindowPlacement(WindowsBridge.hwnd(window.handle()),original);}finally{if(dpi!=null)WindowsNative.API.SetThreadDpiAwarenessContext(dpi);}
  }
  if(owned!=null){capture.close();owned.close();owned=null;}
 }
}
