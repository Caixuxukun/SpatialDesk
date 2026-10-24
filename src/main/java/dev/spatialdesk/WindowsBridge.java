package dev.spatialdesk;

import com.google.gson.*;
import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.*;
import com.sun.jna.platform.win32.WinDef.HWND;
import com.sun.jna.ptr.IntByReference;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.*;

/** All native operations are local. No network service. Input hooks belong to the separate explicit handoff session. */
public final class WindowsBridge {
    public interface ExtraUser32 extends com.sun.jna.win32.StdCallLibrary {
        ExtraUser32 INSTANCE = com.sun.jna.Native.load("user32", ExtraUser32.class, com.sun.jna.win32.W32APIOptions.DEFAULT_OPTIONS);
        boolean IsIconic(HWND hwnd);
    }
    public record App(String name, String id) {}
    public record Window(long handle, int pid, String title) {}
    public static boolean supported() { return System.getProperty("os.name").startsWith("Windows"); }
    static HWND hwnd(long handle) { return new HWND(Pointer.createConstant(handle)); }

    public static List<App> apps() throws Exception {
        String script = "[Console]::OutputEncoding=[System.Text.UTF8Encoding]::new($false); @(Get-StartApps | Sort-Object Name | Select-Object Name,AppID) | ConvertTo-Json -Compress";
        String encoded = Base64.getEncoder().encodeToString(script.getBytes(StandardCharsets.UTF_16LE));
        Process p = new ProcessBuilder(System.getenv("SystemRoot") + "\\System32\\WindowsPowerShell\\v1.0\\powershell.exe",
            "-NoProfile", "-NonInteractive", "-EncodedCommand", encoded).start();
        var output = java.util.concurrent.CompletableFuture.supplyAsync(() -> {
            try { return p.getInputStream().readAllBytes(); } catch (Exception e) { throw new RuntimeException(e); }
        });
        if (!p.waitFor(20, TimeUnit.SECONDS)) { p.destroyForcibly(); throw new IllegalStateException("读取开始菜单超时"); }
        if (p.exitValue() != 0) throw new IllegalStateException("Get-StartApps 执行失败");
        JsonElement json = JsonParser.parseString(new String(output.get(3, TimeUnit.SECONDS), StandardCharsets.UTF_8).replace("\ufeff", ""));
        List<App> apps = new ArrayList<>();
        if (json.isJsonNull()) return apps;
        JsonArray items = json.isJsonArray() ? json.getAsJsonArray() : new JsonArray();
        if (json.isJsonObject()) items.add(json);
        for (var item : items) {
            var o = item.getAsJsonObject();
            String id = o.get("AppID").getAsString();
            if (!id.isBlank()) apps.add(new App(o.get("Name").getAsString(), id));
        }
        return List.copyOf(apps);
    }

    public static void launch(App app) throws Exception {
        // AppID is passed as a single argument, never evaluated as a command.
        new ProcessBuilder(System.getenv("SystemRoot") + "\\explorer.exe", "shell:AppsFolder\\" + app.id()).start();
    }

    public static List<Window> windows() {
        List<Window> result = new ArrayList<>();
        User32.INSTANCE.EnumWindows((h, ignored) -> {
            if (!User32.INSTANCE.IsWindowVisible(h)) return true;
            char[] text = new char[1024];
            User32.INSTANCE.GetWindowText(h, text, text.length);
            String title = com.sun.jna.Native.toString(text).strip();
            IntByReference pid = new IntByReference();
            User32.INSTANCE.GetWindowThreadProcessId(h, pid);
            WinDef.RECT rect = new WinDef.RECT();
            if (!title.isEmpty() && pid.getValue() != ProcessHandle.current().pid()
                && User32.INSTANCE.GetWindowRect(h, rect) && rect.right - rect.left > 80 && rect.bottom - rect.top > 60) {
                result.add(new Window(Pointer.nativeValue(h.getPointer()), pid.getValue(), title));
            }
            return true;
        }, null);
        result.sort(Comparator.comparing(Window::title));
        return List.copyOf(result);
    }

    public static boolean alive(Window window) {
        HWND h = hwnd(window.handle());
        if (!User32.INSTANCE.IsWindow(h)) return false;
        IntByReference pid = new IntByReference();
        User32.INSTANCE.GetWindowThreadProcessId(h, pid);
        return pid.getValue() == window.pid();
    }

    public static void shutdown() {}

    public static void focus(Window window) {
        if (alive(window)) {
            User32.INSTANCE.ShowWindow(hwnd(window.handle()), WinUser.SW_RESTORE);
            User32.INSTANCE.SetForegroundWindow(hwnd(window.handle()));
        }
    }
}
