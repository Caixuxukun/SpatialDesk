package dev.spatialdesk;

import com.sun.jna.*;
import com.sun.jna.ptr.PointerByReference;
import com.sun.jna.platform.win32.*;
import java.awt.image.BufferedImage;

/** Shell image factory; call only on a worker thread. */
public final class ShellIcon {
    public interface Shell extends com.sun.jna.win32.StdCallLibrary {
        Shell INSTANCE=Native.load("shell32",Shell.class,com.sun.jna.win32.W32APIOptions.DEFAULT_OPTIONS);
        WinNT.HRESULT SHCreateItemFromParsingName(WString name,Pointer context,Guid.GUID iid,PointerByReference out);
    }
    @Structure.FieldOrder({"cx","cy"})
    public static class Size extends Structure implements Structure.ByValue {
        public int cx=96,cy=96;
    }
    public static BufferedImage load(String parsingName) {
        int initialized=Ole32.INSTANCE.CoInitializeEx(null,2).intValue();
        if(initialized<0) return null;
        Pointer item=null; WinDef.HBITMAP bitmap=null; WinDef.HDC dc=null;
        try {
            var output=new PointerByReference();
            var iid=new Guid.GUID("{BCC18B79-BA16-442F-80C4-8A59C30C463B}");
            if(Shell.INSTANCE.SHCreateItemFromParsingName(new WString(parsingName),null,iid,output).intValue()<0) return null;
            item=output.getValue();
            var bitmapOut=new PointerByReference();
            int hr=Function.getFunction(item.getPointer(0).getPointer(3L*Native.POINTER_SIZE),Function.ALT_CONVENTION)
                .invokeInt(new Object[]{item,new Size(),4,bitmapOut});
            if(hr<0 || bitmapOut.getValue()==null) return null;
            bitmap=new WinDef.HBITMAP(bitmapOut.getValue());
            WinGDI.BITMAP details=new WinGDI.BITMAP();
            if(GDI32.INSTANCE.GetObject(bitmap,details.size(),details.getPointer())==0) return null;
            details.read();
            int w=details.bmWidth.intValue(),h=details.bmHeight.intValue();
            if(w<1 || h<1 || w>512 || h>512) return null;
            dc=User32.INSTANCE.GetDC(null);
            if(dc==null) return null;
            var info=new WinGDI.BITMAPINFO();
            info.bmiHeader.biWidth=w;info.bmiHeader.biHeight=-h;info.bmiHeader.biPlanes=1;info.bmiHeader.biBitCount=32;
            try(var memory=new Memory((long)w*h*4)) {
                if(GDI32.INSTANCE.GetDIBits(dc,bitmap,0,h,memory,info,0)!=h) return null;
                int[] pixels=memory.getIntArray(0,w*h);
                boolean alpha=java.util.Arrays.stream(pixels).anyMatch(p->(p>>>24)!=0);
                BufferedImage image=new BufferedImage(w,h,alpha?BufferedImage.TYPE_INT_ARGB_PRE:BufferedImage.TYPE_INT_RGB);
                // Shell ARGB bitmaps are premultiplied; retain their native representation.
                System.arraycopy(pixels,0,((java.awt.image.DataBufferInt)image.getRaster().getDataBuffer()).getData(),0,pixels.length);
                return image;
            }
        } finally {
            if(dc!=null)User32.INSTANCE.ReleaseDC(null,dc);
            if(bitmap!=null)GDI32.INSTANCE.DeleteObject(bitmap);
            if(item!=null)Function.getFunction(item.getPointer(0).getPointer(2L*Native.POINTER_SIZE),Function.ALT_CONVENTION).invokeInt(new Object[]{item});
            Ole32.INSTANCE.CoUninitialize();
        }
    }
}
