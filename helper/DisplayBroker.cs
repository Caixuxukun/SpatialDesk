using System;
using System.IO;
using System.IO.Pipes;
using System.Text;
using System.Collections;
using System.Collections.Generic;
using System.Security.AccessControl;
using System.Security.Principal;
using System.Web.Script.Serialization;
using Microsoft.Win32;
// Elevated session broker. No arbitrary command execution, file access, registry writes, or RemoveAll.
class DisplayBroker {
 static readonly HashSet<int> owned=new HashSet<int>();
 static readonly HashSet<int> reserved=new HashSet<int>();
 static readonly JavaScriptSerializer json=new JavaScriptSerializer{MaxJsonLength=4096};
 static NamedPipeClientStream driver;
 static int Number(object n){return Convert.ToInt32(n);}
 static void Send(string s){byte[] bytes=Encoding.UTF8.GetBytes(s);driver.Write(bytes,0,bytes.Length);driver.Flush();}
 static void ReserveExisting(){
  using(var key=Registry.LocalMachine.OpenSubKey(@"SOFTWARE\VirtualDisplayDriver")){
   string data=key==null?"[]":Convert.ToString(key.GetValue("data","[]"));
   foreach(Dictionary<string,object> m in (object[])json.DeserializeObject(data))reserved.Add(Number(m["id"]));
  }
  using(var key=Registry.LocalMachine.OpenSubKey(@"SYSTEM\CurrentControlSet\Enum\DISPLAY\CHY0000")){
   if(key==null)return;
   // Historical EDIDs are intentionally not reserved: Windows retains them after disconnection.
   // The non-elevated client also excludes all currently attached connector IDs.
  }
 }
 static string Execute(string s){
  var root=(Dictionary<string,object>)json.DeserializeObject(s);
  if(root.Count!=1)throw new Exception("One command required");
  if(root.ContainsKey("Add")){
   var list=(object[])root["Add"];if(list.Length!=1||owned.Count>=4)throw new Exception("One screen per request, maximum four");
   var m=(Dictionary<string,object>)list[0];int id=Number(m["id"]);
   if(id<0||id>9||owned.Contains(id)||reserved.Contains(id))throw new Exception("Connector unavailable");
   var modes=(object[])m["modes"];if(modes.Length!=1)throw new Exception("One mode required");
   var mode=(Dictionary<string,object>)modes[0];int w=Number(mode["width"]),h=Number(mode["height"]),hz=Number(mode["refresh_rate"]);
   if(w<640||w>3840||h<480||h>2160||hz!=60)throw new Exception("Invalid dimensions or refresh rate");
   // Serialize a fresh allowlisted command; never forward unvalidated fields.
   string command="{\"Add\":[{\"id\":"+id+",\"modes\":[{\"width\":"+w+",\"height\":"+h+",\"refresh_rate\":60}]}]}";
   owned.Add(id);Send(command);return "OK";
  }
  if(root.ContainsKey("Remove")){
   var ids=(object[])root["Remove"];if(ids.Length!=1)throw new Exception("One connector required");
   int id=Number(ids[0]);if(!owned.Contains(id))throw new Exception("Not a session-owned screen");
   Send("{\"Remove\":["+id+"]}");owned.Remove(id);return "OK";
  }
  throw new Exception("Unsupported command");
 }
 static string ReadLineBounded(StreamReader reader){
  var line=new StringBuilder();int c;
  while((c=reader.Read())>=0){if(c==10)return line.ToString();if(c!=13)line.Append((char)c);if(line.Length>4096)throw new Exception("Request too long");}
  return line.Length==0?null:line.ToString();
 }
 static void Main(string[] args){
  try{
   if(args.Length!=3||!args[0].StartsWith("SpatialDesk-")||args[1].Length!=64)return;
   var sid=new SecurityIdentifier(args[2]);var acl=new PipeSecurity();
   acl.SetAccessRuleProtection(true,false);acl.AddAccessRule(new PipeAccessRule(sid,PipeAccessRights.ReadWrite,AccessControlType.Allow));
   acl.AddAccessRule(new PipeAccessRule(WindowsIdentity.GetCurrent().User,PipeAccessRights.FullControl,AccessControlType.Allow));
   using(var server=new NamedPipeServerStream(args[0],PipeDirection.InOut,1,PipeTransmissionMode.Byte,PipeOptions.Asynchronous,4096,4096,acl)){
    var pending=server.BeginWaitForConnection(null,null);if(!pending.AsyncWaitHandle.WaitOne(60000))return;server.EndWaitForConnection(pending);
    using(var reader=new StreamReader(server,new UTF8Encoding(false),false,4096,true))
    using(var writer=new StreamWriter(server,new UTF8Encoding(false),4096,true)){writer.AutoFlush=true;
     if(ReadLineBounded(reader)!=args[1])return;
     using(driver=new NamedPipeClientStream(".","virtualdisplaydriver",PipeDirection.Out)){
      driver.Connect(2000);ReserveExisting();writer.WriteLine("READY");
      try{string line;while((line=ReadLineBounded(reader))!=null){try{writer.WriteLine(Execute(line));}catch(Exception e){writer.WriteLine("ERR "+e.Message);}}}
      finally{foreach(int id in new List<int>(owned))try{Send("{\"Remove\":["+id+"]}");}catch{}}
     }
    }
   }
  }catch{/* Parent reports connection failure; no unbounded elevated process remains. */}
 }
}
