package dev.spatialdesk;
import com.google.gson.*;
import com.sun.jna.platform.win32.*;
import com.sun.jna.platform.win32.WinNT.HANDLE;
import com.sun.jna.ptr.IntByReference;
import dev.spatialdesk.vendor.desktopscreens.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
/** Pinned v0.3.1 message-pipe protocol. Never uses RemoveAll or changes another driver's screens. */
final class RsDriver implements AutoCloseable {
 private HANDLE pipe;
 private boolean broker;
 private final Set<Integer> owned=new HashSet<>();
 private final Map<Integer,DisplaySize> sizes=new HashMap<>();
 private final Set<Integer> reserved=new HashSet<>();
 static String installedVersion(){
  String root="SYSTEM\\CurrentControlSet\\Enum\\ROOT";
  try{for(String type:Advapi32Util.registryGetKeys(WinReg.HKEY_LOCAL_MACHINE,root)){
   if(!type.toUpperCase(Locale.ROOT).contains("DISPLAY"))continue;
   for(String instance:Advapi32Util.registryGetKeys(WinReg.HKEY_LOCAL_MACHINE,root+"\\"+type)){
    String key=root+"\\"+type+"\\"+instance;
    try{String[] ids=Advapi32Util.registryGetStringArray(WinReg.HKEY_LOCAL_MACHINE,key,"HardwareID");
     if(Arrays.stream(ids).noneMatch(id->id.equalsIgnoreCase("Root\\VirtualDisplayDriver")))continue;
     String driver=Advapi32Util.registryGetStringValue(WinReg.HKEY_LOCAL_MACHINE,key,"Driver");
     return Advapi32Util.registryGetStringValue(WinReg.HKEY_LOCAL_MACHINE,"SYSTEM\\CurrentControlSet\\Control\\Class\\"+driver,"DriverVersion");
    }catch(RuntimeException ignored){}
   }
  }}catch(RuntimeException ignored){}return "";
 }
 RsDriver()throws Exception{
  String version=installedVersion();
  if(!version.equals("0.3.0.0"))throw new IllegalStateException(version.isEmpty()?"请先安装内置显示器驱动":"驱动版本不兼容，请使用内置 0.3.1 安装包");
  pipe=Kernel32.INSTANCE.CreateFile("\\\\.\\pipe\\virtualdisplaydriver",0x40000000,0,null,3,0,null);
  if(WinBase.INVALID_HANDLE_VALUE.equals(pipe)){
   int error=Kernel32.INSTANCE.GetLastError();pipe=null;
   if(error==5){pipe=DriverBroker.connect();broker=true;}
   else throw new IllegalStateException("驱动未运行或被控制程序占用（"+error+"），请关闭 Virtual Display Driver Control");
  }
  try{
   // The upstream GUI persists enabled monitor IDs here; never reuse those IDs.
   if(Advapi32Util.registryValueExists(WinReg.HKEY_LOCAL_MACHINE,"SOFTWARE\\VirtualDisplayDriver","data")){
    var data=JsonParser.parseString(Advapi32Util.registryGetStringValue(WinReg.HKEY_LOCAL_MACHINE,"SOFTWARE\\VirtualDisplayDriver","data")).getAsJsonArray();
    for(var item:data)reserved.add(item.getAsJsonObject().get("id").getAsInt());
   }
   reserved.addAll(RsDisplayConfig.connectedIds());
  }catch(RuntimeException e){close();throw e;}
 }
 static String addCommand(int id,DisplaySize size){
  if(id<0||id>=10)throw new IllegalArgumentException("Invalid connector ID");
  return "{\"Add\":[{\"id\":"+id+",\"modes\":[{\"width\":"+size.width()+",\"height\":"+size.height()+",\"refresh_rate\":60}]}]}";
 }
 private void send(String command){
  if(pipe==null)throw new IllegalStateException("显示器驱动连接已断开");
  if(broker){try{DriverBroker.write(pipe,command);String result=DriverBroker.read(pipe);if(!result.equals("OK"))throw new IllegalStateException(result);return;}catch(Exception e){throw new IllegalStateException("显示器助手："+e.getMessage(),e);}}
  byte[] bytes=command.getBytes(StandardCharsets.UTF_8);var written=new IntByReference();
  if(!Kernel32.INSTANCE.WriteFile(pipe,bytes,bytes.length,written,null)||written.getValue()!=bytes.length)throw new IllegalStateException("显示器指令失败："+Kernel32.INSTANCE.GetLastError());
 }
 Owned create(DisplaySize size)throws Exception {
  int id=-1;for(int i=0;i<10;i++)if(!reserved.contains(i)&&!owned.contains(i)){id=i;break;}
  if(id<0)throw new IllegalStateException("驱动的 10 个显示器名额已用完");
  final int chosen=id;owned.add(id);sizes.put(id,size);
  try{
   send(addCommand(id,size));Thread.sleep(500);long deadline=System.nanoTime()+8_000_000_000L;boolean extended=false;String stable="";long stableSince=0;
   while(System.nanoTime()<deadline){
    if(!extended){extended=RsDisplayConfig.configure(sizes);Thread.sleep(200);continue;}
    var output=RsDisplayApi.outputs().stream().filter(o->o.id()==chosen).findFirst().orElse(null);
    if(output!=null){
     var m=Monitors.list().stream().filter(x->x.name.equals(output.name())).findFirst().orElse(null);
     if(m!=null&&!m.primary&&m.width==size.width()&&m.height==size.height()){
      String key=m.name+":"+m.x+":"+m.y;
      if(!key.equals(stable)){stable=key;stableSince=System.nanoTime();}
      else if(System.nanoTime()-stableSince>750_000_000L)return new Owned(id,m,size);
     }else{stable="";stableSince=0;}
    }
    Thread.sleep(100);
   }
   throw new IllegalStateException("等待新显示器超时");
  }catch(Exception e){remove(id);throw e;}
 }
 private void remove(int id){
  if(!owned.contains(id))return;
  send("{\"Remove\":["+id+"]}");owned.remove(id);sizes.remove(id);
  long deadline=System.nanoTime()+3_000_000_000L;
  while(System.nanoTime()<deadline&&RsDisplayConfig.connectedIds().contains(id))try{Thread.sleep(100);}catch(InterruptedException e){Thread.currentThread().interrupt();break;}
  if(!sizes.isEmpty())try{
   Thread.sleep(400);
   if(!RsDisplayConfig.configure(sizes))throw new IllegalStateException("剩余显示器尚未稳定");
   Thread.sleep(750);
  }catch(InterruptedException e){Thread.currentThread().interrupt();}

 }
 final class Owned implements AutoCloseable {
  final int id;final Monitor monitor;final DisplaySize size;private boolean closed;
  Owned(int id,Monitor monitor,DisplaySize size){this.id=id;this.monitor=monitor;this.size=size;}
  Monitor resolve(){
   for(var o:RsDisplayApi.outputs())if(o.id()==id){var m=Monitors.byName(o.name());if(m!=null&&!m.primary&&m.width==size.width()&&m.height==size.height())return m;}
   return null;
  }
  public void close(){if(!closed){remove(id);closed=true;}}
 }
 public void close(){
  if(pipe==null)return;
  for(int id:List.copyOf(owned))try{remove(id);}catch(Exception e){SpatialDesk.LOG.warn("Could not release virtual display {}",id,e);}
  Kernel32.INSTANCE.CloseHandle(pipe);pipe=null;
 }
}