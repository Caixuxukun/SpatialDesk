package dev.spatialdesk;

import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef.RECT;
import dev.spatialdesk.vendor.desktopscreens.Win32;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;

/** Thin adapter; desktop-screens owns capture, buffer lifetime and fallback logic. */
final class WindowCapture implements AutoCloseable {
    record Bounds(int x,int y,int width,int height) {}
    private WindowsBridge.Window window;
    private dev.spatialdesk.vendor.desktopscreens.WindowCapture source;
    Bounds bounds;
    String status="等待首帧";
    BufferedImage poll(WindowsBridge.Window current){
        Pointer dpi=WindowsNative.API.SetThreadDpiAwarenessContext(Pointer.createConstant(-4L));
        try{return pollPhysical(current);}finally{if(dpi!=null)WindowsNative.API.SetThreadDpiAwarenessContext(dpi);}
    }
    private BufferedImage pollPhysical(WindowsBridge.Window current){
        if(!current.equals(window)){close();window=current;}
        if(!WindowsBridge.alive(current))throw new IllegalStateException("窗口已关闭，请重新绑定");
        if(source==null)source=new dev.spatialdesk.vendor.desktopscreens.WindowCapture(current.handle(),"SpatialDesk",true,SpatialDesk.LOG::info);
        var result=new BufferedImage[1];
        source.consumeLatest((address,w,h)->result[0]=CapturePixels.copy(address,w,h,0,0,w,h));
        var rect=new RECT();var hwnd=WindowsBridge.hwnd(current.handle());
        if(Win32.Dwm.I.DwmGetWindowAttribute(hwnd,9,rect,rect.size())!=0)User32.INSTANCE.GetWindowRect(hwnd,rect);
        bounds=new Bounds(rect.left,rect.top,rect.right-rect.left,rect.bottom-rect.top);
        status=source.error()==null?"desktop-screens WGC · 60 FPS 目标":source.error();return result[0];
    }
    @Override public void close(){if(source!=null){source.close();source=null;}bounds=null;}
}
