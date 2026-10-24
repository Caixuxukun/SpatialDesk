package dev.spatialdesk;
import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.*;
import com.sun.jna.platform.win32.WinNT.HANDLE;
import com.sun.jna.ptr.IntByReference;
import net.fabricmc.loader.api.FabricLoader;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.io.ByteArrayOutputStream;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.UUID;
final class DriverBroker {
 static HANDLE connect()throws Exception{
  Path file=FabricLoader.getInstance().getConfigDir().resolve("spatialdesk/helper/SpatialDeskDisplayBroker.exe").toAbsolutePath();
  Files.createDirectories(file.getParent());
  try(var raw=DriverBroker.class.getResourceAsStream("/drivers/SpatialDeskDisplayBroker.exe")){
   if(raw==null)throw new IllegalStateException("控制助手缺失");Files.copy(raw,file,StandardCopyOption.REPLACE_EXISTING);
  }
  byte[] random=new byte[32];new SecureRandom().nextBytes(random);String token=HexFormat.of().formatHex(random);
  String name="SpatialDesk-"+UUID.randomUUID(),sid=Advapi32Util.getAccountByName(Advapi32Util.getUserName()).sidString;
  long result=Shell32.INSTANCE.ShellExecute(null,"runas",file.toString(),name+" "+token+" "+sid,file.getParent().toString(),0).longValue();
  if(result<=32)throw new IllegalStateException("需要允许显示器控制助手的管理员确认");
  long deadline=System.nanoTime()+30_000_000_000L;
  while(System.nanoTime()<deadline){
   HANDLE handle=Kernel32.INSTANCE.CreateFile("\\\\.\\pipe\\"+name,0xc0000000,0,null,3,0,null);
   if(!WinBase.INVALID_HANDLE_VALUE.equals(handle)){
    try{write(handle,token);if(!read(handle).equals("READY"))throw new IllegalStateException("助手未连接到驱动");return handle;}
    catch(Exception e){Kernel32.INSTANCE.CloseHandle(handle);throw e;}
   }
   Thread.sleep(100);
  }
  throw new IllegalStateException("显示器控制助手启动超时");
 }
 static void write(HANDLE pipe,String line){
  byte[] bytes=(line+"\n").getBytes(StandardCharsets.UTF_8);var n=new IntByReference();
  if(!Kernel32.INSTANCE.WriteFile(pipe,bytes,bytes.length,n,null)||n.getValue()!=bytes.length)throw new IllegalStateException("助手连接已断开");
 }
 static String read(HANDLE pipe)throws Exception{
  var data=new ByteArrayOutputStream();var available=new IntByReference();long end=System.nanoTime()+5_000_000_000L;
  while(System.nanoTime()<end){
   if(!Kernel32.INSTANCE.PeekNamedPipe(pipe,null,0,null,available,null))throw new IllegalStateException("助手连接已断开");
   if(available.getValue()==0){Thread.sleep(10);continue;}
   byte[] b=new byte[1];var count=new IntByReference();if(!Kernel32.INSTANCE.ReadFile(pipe,b,1,count,null))throw new IllegalStateException("助手读取失败");
   if(b[0]==10)return data.toString(StandardCharsets.UTF_8).strip();data.write(b[0]);if(data.size()>4096)throw new IllegalStateException("助手响应超长");
  }
  throw new IllegalStateException("助手响应超时");
 }
}
