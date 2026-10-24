package dev.spatialdesk;
import com.sun.jna.*;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.win32.*;
import java.util.*;
/** Applies all session-owned outputs together, preserving non-owned active paths. */
final class RsDisplayConfig {
 interface Api extends StdCallLibrary {
  Api I=Native.load("user32",Api.class,W32APIOptions.DEFAULT_OPTIONS);
  int GetDisplayConfigBufferSizes(int flags,IntByReference paths,IntByReference modes);
  int QueryDisplayConfig(int flags,IntByReference paths,Pointer pathArray,IntByReference modes,Pointer modeArray,Pointer topology);
  int SetDisplayConfig(int paths,Pointer pathArray,int modes,Pointer modeArray,int flags);
  int DisplayConfigGetDeviceInfo(Pointer request);
 }
 private static String source(Pointer p){return p.getLong(0)+":"+p.getInt(8);}
 private static String target(Pointer p){return p.getLong(20)+":"+p.getInt(28);}
 private static int targetSerial(Pointer path){
  try(var request=new Memory(420)){
   request.clear();request.setInt(0,2);request.setInt(4,420);request.setLong(8,path.getLong(20));request.setInt(16,path.getInt(28));
   if(Api.I.DisplayConfigGetDeviceInfo(request)!=0)return -1;
   return RsDisplayApi.serialFromPath(request.getWideString(164));
  }
 }
 static Set<Integer> connectedIds(){
  var ids=new HashSet<Integer>();var pc=new IntByReference();var mc=new IntByReference();
  if(Api.I.GetDisplayConfigBufferSizes(1,pc,mc)!=0)throw new IllegalStateException("无法枚举显示器连接器");
  try(var paths=new Memory(Math.max(1,pc.getValue())*72L);var modes=new Memory(Math.max(1,mc.getValue())*64L)){
   if(Api.I.QueryDisplayConfig(1,pc,paths,mc,modes,null)!=0)throw new IllegalStateException("显示器配置正在变化，请重试");
   for(int i=0;i<pc.getValue();i++){Pointer p=paths.share(i*72L);if(p.getInt(60)==0)continue;int id=targetSerial(p);if(id>=0&&id<10)ids.add(id);}
  }return ids;
 }
 static boolean configure(Map<Integer,DisplaySize> sizes){
  var pc=new IntByReference();var mc=new IntByReference();
  if(Api.I.GetDisplayConfigBufferSizes(1,pc,mc)!=0)return false;
  try(var paths=new Memory(Math.max(1,pc.getValue())*72L);var modes=new Memory(Math.max(1,mc.getValue())*64L)){
   if(Api.I.QueryDisplayConfig(1,pc,paths,mc,modes,null)!=0)return false;
   var targets=new HashMap<Integer,String>();var active=new ArrayList<byte[]>();var used=new HashSet<String>();
   for(int i=0;i<pc.getValue();i++){
    Pointer p=paths.share(i*72L);int serial=targetSerial(p);
    if(sizes.containsKey(serial))targets.put(serial,target(p));
    if((p.getInt(68)&1)!=0&&!sizes.containsKey(serial)){
     active.add(p.getByteArray(0,72));used.add(source(p));
    }
   }
   if(targets.size()!=sizes.size())return false;
    for(int id:new TreeSet<>(sizes.keySet())){
     Pointer candidate=null;
     for(int i=0;i<pc.getValue();i++){
      Pointer p=paths.share(i*72L);
      if(targets.get(id).equals(target(p))&&!used.contains(source(p))){if(candidate==null)candidate=p;if((p.getInt(68)&1)!=0){candidate=p;break;}}
     }
     if(candidate==null)throw new IllegalStateException("Windows 没有为独立显示器提供可用输出源");
     used.add(source(candidate));
     try(var chosen=new Memory(72)){
      chosen.write(0,candidate.getByteArray(0,72),0,72);chosen.setInt(12,-1);chosen.setInt(32,-1);chosen.setInt(48,0);chosen.setInt(52,0);chosen.setInt(56,0);chosen.setInt(68,1);
      active.add(chosen.getByteArray(0,72));
     }
    }
    try(var plan=new Memory(active.size()*72L)){
     for(int i=0;i<active.size();i++)plan.write(i*72L,active.get(i),0,72);
     int result=Api.I.SetDisplayConfig(active.size(),plan,mc.getValue(),modes,0x20|0x80|0x400);
     if(result!=0)throw new IllegalStateException("无法配置独立显示器："+result);
    }
   return true;
  }
 }
}

