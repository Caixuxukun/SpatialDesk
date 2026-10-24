package dev.spatialdesk;
import net.fabricmc.loader.api.FabricLoader;
import java.nio.file.*;
import java.util.zip.*;
/** Extracts the original installer only. Certificate trust is never changed by the mod. */
final class DriverBundle {
 static void open()throws Exception {
  Path directory=FabricLoader.getInstance().getConfigDir().resolve("spatialdesk/driver-0.3.1").toAbsolutePath();
  Files.createDirectories(directory);
  try(var raw=DriverBundle.class.getResourceAsStream("/drivers/rs-0.3.1-installer.zip")){
   if(raw==null)throw new IllegalStateException("内置安装包缺失");
   try(var zip=new ZipInputStream(raw)){
    ZipEntry entry;while((entry=zip.getNextEntry())!=null){
     Path out=directory.resolve(entry.getName()).normalize();
     if(!out.startsWith(directory)||entry.isDirectory())throw new IllegalStateException("安装包路径异常");
     Files.copy(zip,out,StandardCopyOption.REPLACE_EXISTING);
    }
   }
  }
  Files.writeString(directory.resolve("安装说明.txt"),"SpatialDesk 独立显示器驱动\n\n1. 首次安装前，确认是否信任上游 DriverCertificate。\n证书 SHA-1 指纹：5DFA7E68997ED52D4B10420407860D1C29B6F427\n2. 以管理员身份运行 install-cert.bat（导入本机根证书和受信任发布者）。\n3. 运行 virtual-display-driver-0.3.1-x86_64.msi。\n4. 关闭 Virtual Display Driver Control 控制程序，让 mod 连接驱动。\n\n不需要移除 MTT/Zako 驱动。不要同时运行其他程序管理本驱动。\nmod 仅创建、销毁它拥有的屏幕，不修改驱动全局屏数。\n源代码和许可附在 mod JAR 的 drivers 及 META-INF/licenses 中。\n上游：https://github.com/MolotovCherry/virtual-display-rs/releases/tag/v0.3.1\n");
  new ProcessBuilder("explorer.exe",directory.toString()).start();
 }
}
