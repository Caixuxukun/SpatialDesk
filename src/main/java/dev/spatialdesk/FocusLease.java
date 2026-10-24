package dev.spatialdesk;
import net.minecraft.client.Minecraft;
/** Shared temporary pause policy for app launches and real input sessions. Game thread only. */
final class FocusLease {
 private static int users;
 private static boolean saved;
 static void acquire(){var mc=Minecraft.getInstance();if(users++==0)saved=mc.options.pauseOnLostFocus;mc.options.pauseOnLostFocus=false;}
 static void release(){if(users>0&&--users==0)Minecraft.getInstance().options.pauseOnLostFocus=saved;}
 static void close(){if(users>0){users=0;Minecraft.getInstance().options.pauseOnLostFocus=saved;}}
}
