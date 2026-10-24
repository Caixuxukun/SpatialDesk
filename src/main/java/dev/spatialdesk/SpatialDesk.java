package dev.spatialdesk;

import com.google.gson.*;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.*;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.storage.LevelResource;
import org.joml.Quaternionf;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

public final class SpatialDesk implements ClientModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger("spatialdesk");
    public static SpatialDesk INSTANCE;
    public final CopyOnWriteArrayList<Panel> panels = new CopyOnWriteArrayList<>();
    public volatile List<WindowsBridge.App> apps = List.of();
    public volatile List<WindowsBridge.Window> windows = List.of();
    public volatile String message = "正在读取 Windows 应用…";
    public volatile boolean loading;
    private final ExecutorService io = Executors.newSingleThreadExecutor(r -> { var t = new Thread(r,"SpatialDesk-apps"); t.setDaemon(true); return t; });
    private KeyMapping launcher, grow, shrink;
    public KeyMapping keyboard;
    public final AppInput input = new AppInput(this);
    public Panel held;
    private DragAnchor dragAnchor;
    private String worldKey = "";
    private Path layoutFile;
    private boolean dirty;

    private KeyMapping key(String name, int key, KeyMapping.Category category) {
        return KeyMappingHelper.registerKeyMapping(new KeyMapping("key.spatialdesk."+name, InputConstants.Type.KEYBOARD, key, category));
    }
    @Override public void onInitializeClient() {
        INSTANCE = this;
        WindowShadows.register();
        if (!WindowsBridge.supported()) { message="SpatialDesk 仅支持 Windows"; return; }
        var category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("spatialdesk","controls"));
        launcher=key("launcher",InputConstants.KEY_V,category);
        keyboard=key("keyboard",InputConstants.KEY_RCONTROL,category);
        grow=key("grow",InputConstants.KEY_EQUALS,category);
        shrink=key("shrink",InputConstants.KEY_MINUS,category);
        ClientLifecycleEvents.CLIENT_STARTED.register(mc -> {
            Path marker=FabricLoader.getInstance().getConfigDir().resolve("spatialdesk/input-v7-migrated");
            if(!Files.exists(marker))try{
                if(keyboard.matches(InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_F8))){
                    keyboard.setKey(keyboard.getDefaultKey());KeyMapping.resetMapping();mc.options.save();
                }
                Files.createDirectories(marker.getParent());Files.writeString(marker,"right-control default migration\n");
            }catch(Exception e){LOG.warn("Cannot save input migration marker",e);}
        });
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> { VddPrototype.shutdown(); VddInput.shutdown(); FocusLease.close(); input.release();  save(); WorldGlassRenderer.close(); WindowsBridge.shutdown(); io.shutdownNow(); panels.forEach(Panel::dispose); });
        refresh();
    }

    public void refresh() {
        if (loading) return;
        loading=true;
        io.execute(() -> {
            try { apps=WindowsBridge.apps(); windows=WindowsBridge.windows(); message="已找到 "+apps.size()+" 个开始菜单应用"; }
            catch (Exception e) { message="读取失败："+e.getMessage(); LOG.warn(message,e); }
            finally { loading=false; }
        });
    }
    public void refreshWindows() { io.execute(() -> { try { windows=WindowsBridge.windows(); } catch(Exception e) { message=e.getMessage(); } }); }
    public void launch(WindowsBridge.App app) {
        var mc=Minecraft.getInstance();var world=mc.level;if(world==null)return;
        message="正在打开 "+app.name()+"，窗口出现后会自动加入空间面板";
        FocusLease.acquire();
        io.execute(() -> {
            try {
                var before=WindowsBridge.windows();WindowsBridge.launch(app);
                WindowsBridge.Window stable=null;long stableSince=0;
                for(int i=0;i<120;i++){
                    Thread.sleep(250);var current=WindowsBridge.windows();windows=current;
                    var found=LaunchMatcher.choose(app,before,current,dev.spatialdesk.vendor.desktopscreens.Win32.foregroundWindow());
                    if(found==null){stable=null;continue;}
                    if(stable==null||stable.handle()!=found.handle()){stable=found;stableSince=System.nanoTime();continue;}
                    if(System.nanoTime()-stableSince<750_000_000L)continue;
                    var chosen=found;
                    mc.execute(()->{
                        if(mc.level!=world||!WindowsBridge.alive(chosen)){FocusLease.release();return;}
                        var existing=panels.stream().filter(p->p.window!=null&&p.window.handle()==chosen.handle()).findFirst().orElse(null);
                        bind(chosen,existing);
                        if(dev.spatialdesk.vendor.desktopscreens.Win32.foregroundWindow()==chosen.handle())
                            dev.spatialdesk.vendor.desktopscreens.Win32.forceForeground(WindowsBridge.hwnd(VddPrototype.gameWindow()));
                        if(mc.gui.screen() instanceof LauncherScreen)mc.gui.setScreen(new LauncherScreen(true));
                        FocusLease.release();
                    });return;
                }
                message="未能确认应用窗口，请在桌面窗口中选择："+app.name();mc.execute(FocusLease::release);
            } catch (InterruptedException e) {Thread.currentThread().interrupt();mc.execute(FocusLease::release);}
              catch (Exception e) {message="启动失败："+e.getMessage();mc.execute(FocusLease::release);}
        });
    }
    public String dimension() { var level=Minecraft.getInstance().level; return level==null ? "" : level.dimension().identifier().toString(); }
    public void bind(WindowsBridge.Window window, Panel existing) {
        if(existing==null)existing=panels.stream().filter(p->p.window!=null&&p.window.handle()==window.handle()).findFirst().orElse(null);
        var mc=Minecraft.getInstance();
        if (mc.player==null || mc.level==null) return;
        if (existing==null && panels.size()>=4) { message="最多显示 4 个窗口；请先移除一个面板"; return; }
        Panel p=existing;
        if (p==null) {
            p=new Panel(window.title(),dimension(),mc.player.getEyePosition().add(mc.player.getLookAngle().scale(4)),mc.player.getYRot()+180);
            p.face(mc.player.getYRot(),mc.player.getXRot());
            p.pending.set(Panel.compose(null,p.title,"正在捕获窗口…"));
            panels.add(p);
        }
        p.title=window.title(); p.window=window; p.startCapture();
        message="已绑定："+window.title(); dirty=true; save();
    }
    public void remove(Panel p) { input.release(); if(held==p) held=null; panels.remove(p); p.dispose(); dirty=true; save(); }
    public void hold(Panel p) {
        var mc=Minecraft.getInstance();if(mc.player==null)return;
        input.release();dragAnchor=DragAnchor.at(p,mc.player.getEyePosition(),mc.player.getLookAngle());
        held=p;mc.gui.setScreen(null);
    }
    public void bringHere(Panel p) {
        var mc=Minecraft.getInstance();if(mc.player==null)return;
        input.release();held=null;p.face(mc.player.getYRot(),mc.player.getXRot());
        p.position=mc.player.getEyePosition().add(mc.player.getLookAngle().scale(4));p.dimension=dimension();
        changed();mc.gui.setScreen(null);
    }
    public void changed() { dirty=true; save(); }
    public Panel targeted() {
        var mc=Minecraft.getInstance(); if(mc.player==null) return null;
        Panel best=null; double nearest=64;
        var obstruction=mc.player.pick(64,1,false);
        if(obstruction.getType()!=net.minecraft.world.phys.HitResult.Type.MISS) nearest=obstruction.getLocation().distanceTo(mc.player.getEyePosition());
        for(Panel p:panels) if(p.dimension.equals(dimension())) {
            double t=p.hit(mc.player.getEyePosition(),mc.player.getLookAngle());
            if(t<nearest) { best=p; nearest=t; }
        }
        return best;
    }
    private void tick(Minecraft mc) {
        VddPrototype.tick();
        input.tick();
        if(mc.level==null || mc.player==null) {
            if(!worldKey.isEmpty()) { save(); panels.forEach(Panel::dispose); panels.clear(); held=null; worldKey=""; layoutFile=null; }
            return;
        }
        if(worldKey.isEmpty()) load(mc);
        while(launcher.consumeClick()) { if(mc.gui.screen()==null) { refreshWindows(); mc.gui.setScreen(new LauncherScreen()); } }
        if(mc.gui.screen()!=null || input.capturing()) return;
        Panel selected=held!=null?held:targeted();
        while(grow.consumeClick()) if(selected!=null) { selected.width=Math.min(12,selected.width+0.2f); dirty=true; }
        while(shrink.consumeClick()) if(selected!=null) { selected.width=Math.max(0.6f,selected.width-0.2f); dirty=true; }
        if(held!=null) {
            held.face(mc.player.getYRot(),mc.player.getXRot());
            held.position=dragAnchor.position(held,mc.player.getEyePosition(),mc.player.getLookAngle());
            held.dimension=dimension(); dirty=true;
        } else if(dirty) save();
    }

    private void load(Minecraft mc) {
        String key=mc.getSingleplayerServer()!=null ? mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().toString()
            : mc.getCurrentServer()!=null ? mc.getCurrentServer().ip : "local";
        worldKey=key;
        layoutFile=FabricLoader.getInstance().getConfigDir().resolve("spatialdesk").resolve(UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8))+".json");
        if(!Files.exists(layoutFile)) return;
        try {
            JsonArray array=JsonParser.parseString(Files.readString(layoutFile)).getAsJsonArray();
            for(var element:array) {
                if(panels.size()>=4) break;
                JsonObject o=element.getAsJsonObject();
                double x=o.get("x").getAsDouble(),y=o.get("y").getAsDouble(),z=o.get("z").getAsDouble();
                float yaw=o.get("yaw").getAsFloat(),width=o.get("width").getAsFloat();
                if(!Double.isFinite(x)||!Double.isFinite(y)||!Double.isFinite(z)||!Float.isFinite(yaw)||!Float.isFinite(width)) continue;
                Panel p=new Panel(o.get("title").getAsString(),o.get("dimension").getAsString(),new Vec3(x,y,z),yaw);
                if(o.has("displayWidth")&&o.has("displayHeight"))try{p.displaySize=new DisplaySize(o.get("displayWidth").getAsInt(),o.get("displayHeight").getAsInt());}catch(IllegalArgumentException ignored){}
                p.pitch=o.has("pitch") && Float.isFinite(o.get("pitch").getAsFloat())?Math.clamp(o.get("pitch").getAsFloat(),-90,90):0;
                p.width=Math.clamp(width,0.6f,12); p.pending.set(Panel.compose(null,p.title,"V → 空间面板 → 重新绑定")); panels.add(p);
            }
        } catch(Exception e) { message="布局读取失败；原文件已保留"; LOG.warn(message,e); }
    }
    private void save() {
        if(!dirty || layoutFile==null) return;
        try {
            JsonArray array=new JsonArray();
            for(Panel p:panels) { JsonObject o=new JsonObject(); o.addProperty("title",p.title);o.addProperty("dimension",p.dimension);o.addProperty("x",p.position.x);o.addProperty("y",p.position.y);o.addProperty("z",p.position.z);o.addProperty("yaw",p.yaw);o.addProperty("pitch",p.pitch);o.addProperty("width",p.width);o.addProperty("displayWidth",p.displaySize.width());o.addProperty("displayHeight",p.displaySize.height());array.add(o); }
            Files.createDirectories(layoutFile.getParent());
            Path temp=layoutFile.resolveSibling(layoutFile.getFileName()+".tmp");
            Files.writeString(temp,new GsonBuilder().setPrettyPrinting().create().toJson(array));
            try { Files.move(temp,layoutFile,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING); }
            catch(AtomicMoveNotSupportedException e) { Files.move(temp,layoutFile,StandardCopyOption.REPLACE_EXISTING); }
            dirty=false;
        } catch(Exception e) { LOG.warn("Cannot save SpatialDesk layout",e); message="布局保存失败："+e.getMessage(); }
    }
}
