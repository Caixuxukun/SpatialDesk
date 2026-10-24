package dev.spatialdesk;
import java.util.*;
/** Correlates a launcher request with its resulting or reactivated window. */
final class LaunchMatcher {
 static String normalized(String s){return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]","");}
 static boolean matches(WindowsBridge.App app,WindowsBridge.Window window){
  String name=normalized(app.name()),title=normalized(window.title());
  if(name.length()>1&&(title.equals(name)||title.startsWith(name)))return true;
  String executable=ProcessHandle.of(window.pid()).flatMap(p->p.info().command()).orElse("");
  int slash=Math.max(executable.lastIndexOf('/'),executable.lastIndexOf('\\'));executable=executable.substring(slash+1).replaceFirst("(?i)\\.exe$","");
  String exe=normalized(executable);return exe.length()>2&&(name.contains(exe)||exe.contains(name)) || executable.length()>3&&app.id().toLowerCase(Locale.ROOT).contains(executable.toLowerCase(Locale.ROOT));
 }
 static WindowsBridge.Window choose(WindowsBridge.App app,List<WindowsBridge.Window> before,List<WindowsBridge.Window> after,long foreground){
  Set<Long> known=new HashSet<>();before.forEach(w->known.add(w.handle()));
  var matching=after.stream().filter(w->matches(app,w)).toList();
  for(var w:matching)if(w.handle()==foreground)return w;
  var fresh=matching.stream().filter(w->!known.contains(w.handle())).toList();
  if(fresh.size()==1)return fresh.getFirst();
  // Explorer does not return the app PID. A unique new foreground window is the launch result fallback.
  var added=after.stream().filter(w->!known.contains(w.handle())).toList();
  return added.size()==1&&added.getFirst().handle()==foreground?added.getFirst():null;
 }
}
