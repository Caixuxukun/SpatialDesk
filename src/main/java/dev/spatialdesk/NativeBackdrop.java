package dev.spatialdesk;

import com.sun.jna.*;
import com.sun.jna.platform.win32.*;
import com.sun.jna.platform.win32.WinDef.*;
import com.sun.jna.win32.*;
import dev.spatialdesk.vendor.desktopscreens.Monitor;
import dev.spatialdesk.vendor.desktopscreens.Win32;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicBoolean;

/** Non-activating bottom window. Its message thread owns the GDI resources. */
final class NativeBackdrop implements AutoCloseable {
    interface Gdi extends StdCallLibrary {
        Gdi I=Native.load("gdi32",Gdi.class,W32APIOptions.DEFAULT_OPTIONS);
        int StretchDIBits(HDC dc,int x,int y,int w,int h,int sx,int sy,int sw,int sh,Pointer pixels,WinGDI.BITMAPINFO info,int usage,int rop);
    }
    record Frame(BufferedImage image,WindowCapture.Bounds bounds) {}
    private final Monitor monitor;
    private volatile WindowCapture.Bounds region;
    private final AtomicReference<Frame> pending=new AtomicReference<>();
    private final AtomicBoolean wakeQueued=new AtomicBoolean();
    private final CompletableFuture<HWND> ready=new CompletableFuture<>();
    private volatile HWND hwnd;
    private volatile boolean closed;
    private Memory pixels;
    private WinGDI.BITMAPINFO info;
    private Frame current;
    private final WinUser.WindowProc proc=this::message;
    NativeBackdrop(Monitor monitor) throws Exception {
        this(monitor,new WindowCapture.Bounds(monitor.x,monitor.y,monitor.width,monitor.height));
    }
    NativeBackdrop(Monitor monitor,WindowCapture.Bounds region) throws Exception {
        this.monitor=monitor;this.region=region;
        var thread=new Thread(this::run,"SpatialDesk VDD backdrop");thread.setDaemon(true);thread.start();
        try{ready.get(5,TimeUnit.SECONDS);}catch(Exception e){close();throw e;}
    }
    void submit(BufferedImage image,WindowCapture.Bounds bounds){
        if(closed)return;pending.set(new Frame(image,bounds));
        if(hwnd!=null && wakeQueued.compareAndSet(false,true))User32.INSTANCE.PostMessage(hwnd,0x8001,new WPARAM(0),new LPARAM(0));
    }
    void resize(WindowCapture.Bounds area){region=area;if(hwnd!=null&&!closed)User32.INSTANCE.SetWindowPos(hwnd,null,area.x(),area.y(),area.width(),area.height(),0x0014);}
    void behind(long app){
        var target=WindowsBridge.hwnd(app);
        if(!closed && hwnd!=null && !target.equals(User32.INSTANCE.GetWindow(hwnd,new DWORD(3))))
            User32.INSTANCE.SetWindowPos(hwnd,target,0,0,0,0,0x0013);
    }
    private void run(){
        Pointer dpi=WindowsNative.API.SetThreadDpiAwarenessContext(Pointer.createConstant(-4L));
        String name="SpatialDeskBackdrop-"+System.nanoTime();
        var instance=Kernel32.INSTANCE.GetModuleHandle(null);boolean registered=false;
        try{
            var cls=new WinUser.WNDCLASSEX();cls.hInstance=instance;cls.lpszClassName=name;cls.lpfnWndProc=proc;
            var atom=User32.INSTANCE.RegisterClassEx(cls);
            if(atom==null||atom.intValue()==0)throw new IllegalStateException("无法注册 VDD 背景窗口");registered=true;
            hwnd=User32.INSTANCE.CreateWindowEx(0x08000080,name,"SpatialDesk glass backdrop",0x80000000,
                region.x(),region.y(),region.width(),region.height(),null,null,instance,null);
            if(hwnd==null)throw new IllegalStateException("无法创建 VDD 背景窗口");
            if(closed)return;
            User32.INSTANCE.SetWindowPos(hwnd,new HWND(Pointer.createConstant(1)),region.x(),region.y(),region.width(),region.height(),0x0050);
            ready.complete(hwnd);
            var msg=new WinUser.MSG();while(!closed && User32.INSTANCE.GetMessage(msg,null,0,0)>0){User32.INSTANCE.TranslateMessage(msg);User32.INSTANCE.DispatchMessage(msg);}
        }catch(Throwable e){ready.completeExceptionally(e);SpatialDesk.LOG.warn("VDD backdrop failed",e);}
        finally{
            closed=true;pending.set(null);
            if(hwnd!=null && User32.INSTANCE.IsWindow(hwnd))User32.INSTANCE.DestroyWindow(hwnd);
            if(pixels!=null)pixels.close();if(registered)User32.INSTANCE.UnregisterClass(name,instance);
            if(dpi!=null)WindowsNative.API.SetThreadDpiAwarenessContext(dpi);
        }
    }
    private LRESULT message(HWND window,int msg,WPARAM wp,LPARAM lp){
        try{
            if(msg==0x0010){closed=true;return new LRESULT(0);}
            if(msg==0x0014)return new LRESULT(1);
            if(msg==0x0021)return new LRESULT(3);
            if(msg==0x8001){
                wakeQueued.set(false);
                Frame next=pending.getAndSet(null);
                if(next!=null){current=next;var image=next.image();long size=(long)image.getWidth()*image.getHeight()*4;
                    if(pixels==null||pixels.size()!=size){if(pixels!=null)pixels.close();pixels=new Memory(size);}
                    int[] rgb=((DataBufferInt)image.getRaster().getDataBuffer()).getData();pixels.write(0,rgb,0,rgb.length);
                    info=new WinGDI.BITMAPINFO();info.bmiHeader.biWidth=image.getWidth();info.bmiHeader.biHeight=-image.getHeight();
                    info.bmiHeader.biPlanes=1;info.bmiHeader.biBitCount=32;info.bmiHeader.biCompression=0;
                    paint(window);
                }
                return new LRESULT(0);
            }
            if(msg==0x000F){var result=User32.INSTANCE.DefWindowProc(window,msg,wp,lp);paint(window);return result;}
        }catch(Throwable e){SpatialDesk.LOG.warn("VDD paint failed",e);}
        return User32.INSTANCE.DefWindowProc(window,msg,wp,lp);
    }
    private void paint(HWND window){
        if(current==null||pixels==null)return;
        var dc=User32.INSTANCE.GetDC(window);if(dc==null)return;
        try{
            int sw=current.image().getWidth(),sh=current.image().getHeight();var b=current.bounds();
            Gdi.I.StretchDIBits(dc,0,0,region.width(),region.height(),0,0,sw,sh,pixels,info,0,0x00CC0020);
            Gdi.I.StretchDIBits(dc,b.x()-region.x(),b.y()-region.y(),b.width(),b.height(),0,0,sw,sh,pixels,info,0,0x00CC0020);
        }finally{User32.INSTANCE.ReleaseDC(window,dc);}
    }
    @Override public void close(){closed=true;pending.set(null);if(hwnd!=null)User32.INSTANCE.PostMessage(hwnd,0x0010,new WPARAM(0),new LPARAM(0));}
}
