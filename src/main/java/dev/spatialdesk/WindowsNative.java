package dev.spatialdesk;
import com.sun.jna.*;
import com.sun.jna.win32.*;
final class WindowsNative {
 interface Api extends StdCallLibrary {
  Api API=Native.load("user32",Api.class,W32APIOptions.DEFAULT_OPTIONS);
  Pointer SetThreadDpiAwarenessContext(Pointer context);
 }
 static final Api API=Api.API;
}
