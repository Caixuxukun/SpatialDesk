package dev.spatialdesk;
import com.sun.jna.*;
import com.sun.jna.win32.*;
import dev.spatialdesk.vendor.desktopscreens.*;
import java.util.*;
/** Detect only named virtual/indirect drivers; an ordinary second monitor is not a VDD. */
final class VirtualDisplays {
 @Structure.FieldOrder({"cb","name","description","flags","id","key"})
 public static class Device extends Structure {
  public int cb;public char[] name=new char[32],description=new char[128];public int flags;public char[] id=new char[128],key=new char[128];
  public Device(){cb=size();}
 }
 public interface Api extends StdCallLibrary {
  Api I=Native.load("user32",Api.class,W32APIOptions.DEFAULT_OPTIONS);
  boolean EnumDisplayDevicesW(String name,int index,Device device,int flags);
 }
 static boolean virtual(String description){
  String d=description.toLowerCase(Locale.ROOT);
  return d.contains("virtual display")||d.contains("virtual monitor")||d.contains("indirect display")||d.contains("iddsample")||d.contains("mttvdd")||d.contains("parsec")||d.contains("usbmmidd")||d.contains("虚拟显示")||d.contains("虚拟监视");
 }
 static Monitor find(long game){
  var monitors=Monitors.list();var gameMonitor=Monitors.of(game);
  for(int i=0;i<32;i++){
   var adapter=new Device();if(!Api.I.EnumDisplayDevicesW(null,i,adapter,0))break;
   String name=Native.toString(adapter.name);boolean virtual=virtual(Native.toString(adapter.description)+" "+Native.toString(adapter.id));
   for(int j=0;j<8&&!virtual;j++){var child=new Device();if(!Api.I.EnumDisplayDevicesW(name,j,child,0))break;virtual=virtual(Native.toString(child.description)+" "+Native.toString(child.id));}
   if(virtual)for(var m:monitors)if(m.name.equals(name)&&!m.sameAs(gameMonitor))return m;
  }
  return null;
 }
}
