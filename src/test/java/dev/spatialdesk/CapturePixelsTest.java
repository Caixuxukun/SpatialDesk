package dev.spatialdesk;
import com.sun.jna.Memory;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class CapturePixelsTest {
 @Test void scalesLargeFramesBeforeAllocatingTheGameImageAndPreservesRgb(){
  try(var memory=new Memory(1920L*1080*4)){
   memory.setMemory(0,memory.size(),(byte)0);
   for(int y=0;y<1080;y++)for(int x=0;x<1920;x++)memory.setInt(((long)y*1920+x)*4,x<960?0xff123456:0xffabcdef);
   var image=CapturePixels.copy(com.sun.jna.Pointer.nativeValue(memory),1920,1080,0,0,1920,1080);
   assertEquals(960,image.getWidth());assertEquals(540,image.getHeight());
   assertEquals(0xff123456,image.getRGB(10,10));assertEquals(0xffabcdef,image.getRGB(900,500));
   assertNull(CapturePixels.copy(com.sun.jna.Pointer.nativeValue(memory),1920,1080,-1,0,50,50));
  }
 }
 @Test void glassReadbackCropsOnlyContentAndFlipsNativeRowsAndRedBlue(){
  int w=984,h=664;int[] pixels=new int[w*h];
  for(int y=0;y<h;y++)for(int x=0;x<w;x++)pixels[(h-1-y)*w+x]=y<300?0xff0000ff:0xffff0000;
  var image=BackdropPixels.crop(pixels,w,h,h);
  assertEquals(960,image.getWidth());assertEquals(540,image.getHeight());
  assertEquals(0xffff0000,image.getRGB(0,0));assertEquals(0xff0000ff,image.getRGB(959,539));
 }
}
