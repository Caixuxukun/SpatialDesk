package dev.spatialdesk;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import static org.junit.jupiter.api.Assertions.*;
@EnabledOnOs(OS.WINDOWS)
class WindowsBridgeTest {
 @Test void readsStartMenuWithoutExecutingApplications() throws Exception {
  var apps=WindowsBridge.apps();assertNotNull(apps);assertTrue(apps.stream().allMatch(a->!a.name().isBlank()&&!a.id().isBlank()));
 }
 @Test void enumeratesNativeWindowsAndRejectsInvalidHandle(){
  assertTrue(WindowsBridge.windows().stream().noneMatch(w->w.pid()==ProcessHandle.current().pid()));
  assertFalse(WindowsBridge.alive(new WindowsBridge.Window(0,0,"invalid")));
 }
}
