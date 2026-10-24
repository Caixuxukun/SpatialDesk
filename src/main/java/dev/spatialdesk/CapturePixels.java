package dev.spatialdesk;
import com.sun.jna.Pointer;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.nio.ByteOrder;
/** Bounded copy while the upstream capture lock keeps native BGRA memory alive. */
final class CapturePixels {
 static BufferedImage copy(long address,int stride,int rows,int x,int y,int width,int height){
  if(x<0||y<0||width<1||height<1||x+width>stride||y+height>rows)return null;
  double scale=Math.min(1,Math.min(960.0/width,1080.0/height));
  int w=Math.max(1,(int)Math.round(width*scale)),h=Math.max(1,(int)Math.round(height*scale));
  var image=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);int[] dst=((DataBufferInt)image.getRaster().getDataBuffer()).getData();
  var data=new Pointer(address).getByteBuffer(0,(long)stride*rows*4).order(ByteOrder.LITTLE_ENDIAN);
  for(int iy=0;iy<h;iy++){
   int sy=y+(int)((iy+.5)*height/h);int row=sy*stride;
   for(int ix=0;ix<w;ix++)dst[iy*w+ix]=data.getInt((row+x+(int)((ix+.5)*width/w))*4);
  }
  return image;
 }
}
