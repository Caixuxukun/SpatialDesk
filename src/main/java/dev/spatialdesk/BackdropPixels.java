package dev.spatialdesk;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
/** Crop from bottom-up RGBA readback into top-down RGB window content. */
final class BackdropPixels {
 static BufferedImage crop(int[] pixels,int width,int height,float panelHeight){
  int left=Math.round(12f/984*width),top=Math.round(68/panelHeight*height);
  int right=Math.round(972f/984*width),bottom=Math.round((panelHeight-56)/panelHeight*height);
  int w=right-left,h=bottom-top;var image=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
  int[] out=((DataBufferInt)image.getRaster().getDataBuffer()).getData();
  for(int y=0;y<h;y++)for(int x=0;x<w;x++)out[y*w+x]=Panel.argbToAbgr(pixels[(height-1-(top+y))*width+left+x]);
  return image;
 }
}
