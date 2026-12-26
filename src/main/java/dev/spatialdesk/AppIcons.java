package dev.spatialdesk;

import java.awt.image.BufferedImage;
import java.util.*;
import java.util.concurrent.*;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.client.renderer.texture.TextureResources;
import com.mojang.blaze3d.platform.NativeImage;

final class AppIcons implements AutoCloseable {
    private final ExecutorService worker=Executors.newSingleThreadExecutor(r->{var t=new Thread(r,"SpatialDesk-icons");t.setDaemon(true);return t;});
    private final Map<String,Future<BufferedImage>> loading=new HashMap<>();
    private final Map<String,Identifier> ready=new LinkedHashMap<>(128,0.75f,true);
    private final Map<Identifier,TextureResources> textures=new HashMap<>();
    private void release(Identifier id){
        Minecraft.getInstance().getTextureManager().release(id);
        var texture=textures.remove(id);
        if(texture!=null)texture.close();
    }
    Identifier get(WindowsBridge.App app) {
        if(ready.containsKey(app.id()))return ready.get(app.id());
        if(!loading.containsKey(app.id()) && loading.size()+ready.size()>=128 && !ready.isEmpty()) {
            var oldest=ready.entrySet().iterator().next();
            if(oldest.getValue()!=null)release(oldest.getValue());
            ready.remove(oldest.getKey());
        }
        if(!loading.containsKey(app.id()) && loading.size()+ready.size()<128)
            loading.put(app.id(),worker.submit(()->ShellIcon.load("shell:AppsFolder\\"+app.id())));
        var future=loading.get(app.id());
        if(future==null || !future.isDone())return null;
        loading.remove(app.id());
        Identifier id=null;
        try {
            var image=future.get();
            if(image!=null) {
                var nativeImage=new NativeImage(image.getWidth(),image.getHeight(),false);
                for(int y=0;y<image.getHeight();y++)for(int x=0;x<image.getWidth();x++)nativeImage.setPixel(x,y,image.getRGB(x,y));
                id=Identifier.fromNamespaceAndPath("spatialdesk","icon/"+UUID.randomUUID());
                try(nativeImage){
                    var texture=TextureResources.from2dImage(()->"SpatialDesk app icon",nativeImage);
                    textures.put(id,texture);
                    Minecraft.getInstance().getTextureManager().registerProvider(id,new net.minecraft.client.renderer.texture.ExternalTextureProvider(texture));
                }
            }
        } catch(Exception e) { SpatialDesk.LOG.debug("Cannot load app icon",e); }
        ready.put(app.id(),id);return id;
    }
    @Override public void close() {
        worker.shutdownNow();loading.clear();
        ready.values().stream().filter(Objects::nonNull).forEach(this::release);ready.clear();
    }
}
