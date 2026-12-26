package dev.spatialdesk;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.world.phys.Vec3;
import java.awt.*;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

public final class Panel {
    public final String id;
    public String title, dimension;
    public Vec3 position;
    public float pitch;
    public float yaw, width = 3.2f;
    public float aspect = 1.65f;
    volatile DisplaySize displaySize=DisplaySize.DEFAULT;
    volatile String displayStatus="";
    public volatile WindowsBridge.Window window;
    public volatile String status = "等待绑定窗口";
    public final AtomicReference<BufferedImage> pending = new AtomicReference<>();
    public volatile boolean closed;
    private NativeImage framePixels;
    private TextureResources texture;
    com.mojang.renderpearl.api.textures.GpuTextureView textureView(){return texture.textureView();}
    private void releaseFrame(){
        if(texture!=null){texture.close();texture=null;}
        if(framePixels!=null){framePixels.close();framePixels=null;}
    }
    private final WindowCapture captureSource=new WindowCapture();
    private java.util.concurrent.ScheduledExecutorService captureWorker;
    private java.util.concurrent.ScheduledFuture<?> captureJob;
    private long nextCaptureAttempt;
    private boolean receivedFrame;
    private BufferedImage chrome;
    private String chromeTitle;
    private long fpsSince=System.nanoTime();
    private int fpsFrames,measuredFps;
    public volatile WindowCapture.Bounds captureBounds;
    public synchronized void startCapture() {
        if(closed || captureWorker!=null)return;
        captureWorker=java.util.concurrent.Executors.newSingleThreadScheduledExecutor(r->{var thread=new Thread(r,"SpatialDesk-WGC-"+id);thread.setDaemon(true);return thread;});
        captureJob=captureWorker.scheduleAtFixedRate(()->{try{capture();}catch(Throwable e){SpatialDesk.LOG.warn("Capture worker failed",e);}},0,16_666_667,java.util.concurrent.TimeUnit.NANOSECONDS);
    }

    public Panel(String id, String title, String dimension, Vec3 position, float yaw) {
        this.id = id; this.title = title; this.dimension = dimension; this.position = position; this.yaw = yaw;
    }
    public Panel(String title, String dimension, Vec3 position, float yaw) { this(UUID.randomUUID().toString(), title, dimension, position, yaw); }
    public float height() { return width / aspect; }
    public Vec3 right() { double a = Math.toRadians(yaw); return new Vec3(Math.cos(a), 0, Math.sin(a)); }
    public Vec3 up() { double a=Math.toRadians(yaw), b=Math.toRadians(pitch); return new Vec3(Math.sin(a)*Math.sin(b), Math.cos(b), -Math.cos(a)*Math.sin(b)); }
    public Vec3 normal() { return right().cross(up()); }
    public void face(float playerYaw, float playerPitch) { yaw=playerYaw+180; pitch=playerPitch; }
    public double[] contentPoint(Vec3 origin, Vec3 direction) {
        double t=hit(origin,direction); if(!Double.isFinite(t)) return null;
        Vec3 local=origin.add(direction.scale(t)).subtract(position);
        double x=(local.dot(right())/width+0.5)*984;
        double y=(0.5-local.dot(up())/height())*(984/aspect);
        double h=984/aspect-124;
        if(x<12 || x>=972 || y<68 || y>=68+h) return null;
        return new double[]{(x-12)/960,(y-68)/h};
    }
    public double hit(Vec3 origin, Vec3 direction) {
        double denominator = direction.dot(normal());
        if (Math.abs(denominator) < 1e-6) return Double.POSITIVE_INFINITY;
        double t = position.subtract(origin).dot(normal()) / denominator;
        if (t <= 0 || t > 64) return Double.POSITIVE_INFINITY;
        Vec3 local = origin.add(direction.scale(t)).subtract(position);
        return Math.abs(local.dot(right())) <= width/2 && Math.abs(local.dot(up())) <= height()/2 ? t : Double.POSITIVE_INFINITY;
    }

    /** 1: drag capsule; 2: close dot. Coordinates match the footer shader. */
    public int control(Vec3 origin, Vec3 direction) {
        double distance=hit(origin,direction); if(!Double.isFinite(distance))return 0;
        Vec3 local=origin.add(direction.scale(distance)).subtract(position);
        double x=(local.dot(right())/width+.5)*984;
        double y=(.5-local.dot(up())/height())*(984/aspect);
        double dy=y-(984/aspect-22);
        if(Math.hypot(x-380,dy)<=14)return 2;
        if(Math.abs(x-492)<=76 && Math.abs(dy)<=14)return 1;
        return 0;
    }

    public void capture() {
        if (closed || window == null || pending.get()!=null || System.nanoTime()<nextCaptureAttempt) return;
        try {
            var session=VddPrototype.session(this);
            BufferedImage source;
            if(session!=null){captureSource.close();source=session.poll();status="VDD · "+session.method();}
            else {source=captureSource.poll(window);status=captureSource.status;}
            if(source==null || closed)return;
            captureBounds=session!=null?session.bounds:captureSource.bounds;
            long now=System.nanoTime();fpsFrames++;
            if(now-fpsSince>=1_000_000_000L){measuredFps=(int)Math.round(fpsFrames*1_000_000_000.0/(now-fpsSince));fpsFrames=0;fpsSince=now;}
            if(captureBounds!=null)status=(session!=null?"VDD "+session.method():"WGC")+" · "+measuredFps+" FPS / 60 FPS 目标";
            receivedFrame=true;pending.set(composeFrame(source));
        } catch(Exception e) {
            status=e.getMessage();nextCaptureAttempt=System.nanoTime()+1_000_000_000L;
            // Keep valid imagery during transient errors instead of flashing blank frames.
            if(!receivedFrame && !closed)pending.set(compose(null,title,status));
        }
    }

    private BufferedImage composeFrame(BufferedImage source) {
        int h=Math.clamp(Math.round(960f*source.getHeight()/source.getWidth()),120,3240);
        if(chrome==null||chrome.getHeight()!=h+124||!title.equals(chromeTitle)){
            chrome=compose(source,title,status);chromeTitle=title;
        }
        var image=new BufferedImage(984,h+124,BufferedImage.TYPE_INT_ARGB);
        int[] dst=((java.awt.image.DataBufferInt)image.getRaster().getDataBuffer()).getData();
        System.arraycopy(((java.awt.image.DataBufferInt)chrome.getRaster().getDataBuffer()).getData(),0,dst,0,dst.length);
        if(source.getWidth()==960&&source.getHeight()==h&&source.getType()==BufferedImage.TYPE_INT_RGB){
            int[] rgb=((java.awt.image.DataBufferInt)source.getRaster().getDataBuffer()).getData();
            for(int y=0;y<h;y++)for(int x=0;x<960;x++)dst[(y+68)*984+x+12]=rgb[y*960+x]|0xff000000;
        }else{var g=image.createGraphics();try{g.drawImage(source,12,68,960,h,null);}finally{g.dispose();}}
        return image;
    }

    static BufferedImage compose(BufferedImage source, String title, String status) {
        // Desktop pixels are RGB, not meaningful per-pixel window transparency.
        // Copy channels directly: drawing an alpha-zero source onto RGB loses its colors.
        if (source != null && source.getColorModel().hasAlpha()) {
            int sw=source.getWidth(), sh=source.getHeight();
            int[] rgb=source.getRGB(0,0,sw,sh,null,0,sw);
            BufferedImage opaque=new BufferedImage(sw,sh,BufferedImage.TYPE_INT_RGB);
            opaque.setRGB(0,0,sw,sh,rgb,0,sw);
            source=opaque;
        }
        int w = 984, contentH = source == null ? 540 : Math.clamp(Math.round(960f * source.getHeight() / source.getWidth()), 120, 3240);
        BufferedImage image = new BufferedImage(w, contentH + 124, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setClip(new RoundRectangle2D.Float(0, 0, w, contentH + 80, 32, 32));
            // Leave the title bar and 12-pixel rim transparent in this texture.
            // The world glass shader fills them from the live scene, not an AWT tint.
            g.setColor(new Color(156, 227, 255)); g.fillOval(24, 25, 14, 14);
            g.setFont(new Font("Microsoft YaHei", Font.PLAIN, 20));
            g.setColor(Color.WHITE); g.drawString(title.length() > 55 ? title.substring(0, 55) + "…" : title, 54, 38);
            if (source != null) g.drawImage(source, 12, 68, 960, contentH, null);
            else {
                g.setColor(new Color(29,37,55));g.fillRect(12,68,960,contentH);
                g.setColor(new Color(180, 197, 219)); g.drawString(status == null ? "捕获失败" : status, 34, 160);
            }
        } finally { g.dispose(); }
        return image;
    }

    public boolean upload() {
        BufferedImage image = pending.getAndSet(null);
        if (image == null) return texture != null;
        boolean resize=texture==null || framePixels.getWidth()!=image.getWidth() || framePixels.getHeight()!=image.getHeight();
        NativeImage pixels=resize?new NativeImage(image.getWidth(),image.getHeight(),false):framePixels;
        int[] argb=((java.awt.image.DataBufferInt)image.getRaster().getDataBuffer()).getData();
        for(int i=0;i<argb.length;i++)argb[i]=argbToAbgr(argb[i]);
        pixels.getPixelBytes().order(java.nio.ByteOrder.LITTLE_ENDIAN).asIntBuffer().put(argb);
        aspect=(float)image.getWidth()/image.getHeight();
        if(resize){
            releaseFrame();
            framePixels=pixels;
            texture=TextureResources.from2dImage(()->"SpatialDesk "+id,pixels);
        }else pixels.writeToGpuTexture(com.mojang.blaze3d.systems.RenderSystem.getDevice().createCommandEncoder(),texture.texture());
        return true;
    }
    static int argbToAbgr(int argb) {return (argb&0xff00ff00)|((argb>>>16)&255)|((argb&255)<<16);}
    public synchronized void dispose() {
        closed = true;
        VddPrototype.remove(this);
        if(captureWorker!=null){captureJob.cancel(false);captureWorker.execute(captureSource::close);captureWorker.shutdown();}
 pending.set(null); releaseFrame(); }
}

