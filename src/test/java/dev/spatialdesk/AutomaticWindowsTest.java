package dev.spatialdesk;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class AutomaticWindowsTest {
 @Test void distinguishesRightAndLeftControlAndOtherExtendedKeys(){
  assertEquals(0x11d,HostKey.windowsScan(228));assertEquals(0x1d,HostKey.windowsScan(224));
  assertEquals(0x42,HostKey.windowsScan(65));assertEquals(0x14d,HostKey.windowsScan(79));
 }
 @Test void doesNotTreatPhysicalOrRemoteDisplaysAsVirtualDrivers(){
  for(String name:List.of("NVIDIA GeForce RTX","AMD Radeon Graphics","Intel UHD Graphics","Generic PnP Monitor","Microsoft Remote Display Adapter"))assertFalse(VirtualDisplays.virtual(name),name);
  for(String name:List.of("Virtual Display Driver","IddSampleDriver Device","MTTVDD","Indirect Display Device"))assertTrue(VirtualDisplays.virtual(name),name);
 }
 @Test void tilesDoNotOverlapAndStayWithinMonitorIncludingNegativeOrigin(){
  for(int count=1;count<=4;count++)for(int i=0;i<count;i++){
   var a=VddLayout.cell(-1920,400,1920,1080,count,i);
   assertTrue(a.x()>=-1920&&a.y()>=400&&a.x()+a.width()<=0&&a.y()+a.height()<=1480);
   for(int j=i+1;j<count;j++){
    var b=VddLayout.cell(-1920,400,1920,1080,count,j);
    assertTrue(a.x()+a.width()<=b.x()||b.x()+b.width()<=a.x()||a.y()+a.height()<=b.y()||b.y()+b.height()<=a.y());
   }
  }
 }
 @Test void launchPrefersMatchingWindowAndDoesNotPickAmbiguousNewWindows(){
  var app=new WindowsBridge.App("Calculator","calc");var original=new WindowsBridge.Window(1,0,"Other");
  var result=new WindowsBridge.Window(2,0,"Calculator");var unrelated=new WindowsBridge.Window(3,0,"Unrelated");
  assertEquals(result,LaunchMatcher.choose(app,List.of(original),List.of(original,result,unrelated),2));
  assertNull(LaunchMatcher.choose(app,List.of(original),List.of(original,new WindowsBridge.Window(4,0,"A"),unrelated),3));
  assertEquals(result,LaunchMatcher.choose(app,List.of(result),List.of(result),2));
 }
}
