package dev.spatialdesk;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class DedicatedDisplayTest {
 @Test void createsOneScreenAtSixtyHzUsingReleaseProtocol(){
  var command=JsonParser.parseString(RsDriver.addCommand(3,new DisplaySize(1600,900))).getAsJsonObject();
  assertFalse(command.has("Notify"));assertFalse(command.has("RemoveAll"));
  var monitors=command.getAsJsonArray("Add");assertEquals(1,monitors.size());
  var monitor=monitors.get(0).getAsJsonObject();assertEquals(3,monitor.get("id").getAsInt());
  var mode=monitor.getAsJsonArray("modes").get(0).getAsJsonObject();
  assertEquals(1600,mode.get("width").getAsInt());assertEquals(900,mode.get("height").getAsInt());assertEquals(60,mode.get("refresh_rate").getAsInt());
 }
 @Test void rejectsInvalidOrExcessiveDimensions(){
  assertThrows(IllegalArgumentException.class,()->new DisplaySize(0,720));
  assertThrows(IllegalArgumentException.class,()->new DisplaySize(1280,100000));
  assertThrows(IllegalArgumentException.class,()->RsDriver.addCommand(10,DisplaySize.DEFAULT));
  assertEquals(2160,new DisplaySize(1080,2160).height());
 }
 @Test void identifiesOnlyThePinnedDriverEdid(){
  byte[] edid=new byte[128];edid[8]=0x0d;edid[9]=0x19;edid[12]=7;
  assertEquals(7,RsDisplayApi.serial(edid));edid[8]=0x4d;assertEquals(-1,RsDisplayApi.serial(edid));
  assertEquals(-1,RsDisplayApi.serial(new byte[12]));
 }
 @Test void portraitPanelPreservesApplicationAspect(){
  var source=new java.awt.image.BufferedImage(540,1080,java.awt.image.BufferedImage.TYPE_INT_RGB);
  var composed=Panel.compose(source,"Portrait","");
  assertEquals(1920,composed.getHeight()-124);assertEquals(984,composed.getWidth());
 }
}
