package dev.spatialdesk;
import com.sun.jna.*;
import com.sun.jna.win32.*;
import com.sun.jna.platform.win32.*;
import dev.spatialdesk.vendor.desktopscreens.*;
import java.util.*;
/** Identifies driver-owned outputs by EDID connector serial, including detached outputs. */
final class RsDisplayApi {
 record Output(int id,String name,boolean attached){}
 static List<Output> outputs(){
  var result=new ArrayList<Output>();
  for(int i=0;i<64;i++){
   var adapter=new VirtualDisplays.Device();if(!VirtualDisplays.Api.I.EnumDisplayDevicesW(null,i,adapter,0))break;
   String name=Native.toString(adapter.name);
   for(int j=0;j<16;j++){
    var child=new VirtualDisplays.Device();if(!VirtualDisplays.Api.I.EnumDisplayDevicesW(name,j,child,1))break;
    String path=Native.toString(child.id);String[] parts=path.split("#");
    if(parts.length<3||!parts[1].equalsIgnoreCase("CHY0000"))continue;
    int id=serialFromPath(path);if(id>=0&&id<10)result.add(new Output(id,name,(adapter.flags&1)!=0));
   }
  }
  return result;
 }
 static int serialFromPath(String path){
  String[] parts=path.split("#");if(parts.length<3||!parts[1].equalsIgnoreCase("CHY0000"))return -1;
  try{return serial(Advapi32Util.registryGetBinaryValue(WinReg.HKEY_LOCAL_MACHINE,"SYSTEM\\CurrentControlSet\\Enum\\DISPLAY\\"+parts[1]+"\\"+parts[2]+"\\Device Parameters","EDID"));}catch(RuntimeException e){return -1;}
 }
 static int serial(byte[] edid){
  if(edid.length<128||edid[8]!=0x0d||edid[9]!=0x19)return -1;
  return (edid[12]&255)|((edid[13]&255)<<8)|((edid[14]&255)<<16)|(edid[15]<<24);
 }
}
