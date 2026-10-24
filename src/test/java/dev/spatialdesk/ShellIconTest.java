package dev.spatialdesk;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import static org.junit.jupiter.api.Assertions.*;

@EnabledOnOs(OS.WINDOWS)
class ShellIconTest {
    @Test void readsExplorerIconThroughShellImageFactory() {
        var image=ShellIcon.load(System.getenv("SystemRoot")+"\\explorer.exe");
        assertNotNull(image);assertTrue(image.getWidth()>0 && image.getWidth()<=512);
        assertTrue(java.util.Arrays.stream(image.getRGB(0,0,image.getWidth(),image.getHeight(),null,0,image.getWidth())).anyMatch(p->(p>>>24)>0));
    }
    @Test void readsAtLeastOneInstalledApplicationIcon() throws Exception {
        boolean found=false;
        for(var app:WindowsBridge.apps().stream().limit(10).toList())
            if(ShellIcon.load("shell:AppsFolder\\"+app.id())!=null) { found=true;break; }
        assertTrue(found,"Windows AppsFolder parsing must produce actual app icons");
    }
}
