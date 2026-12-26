package dev.spatialdesk;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.RenderPassLayouts;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.*;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.*;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.nio.ByteOrder;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** GPU projects the glass to a bounded panel target. No full-screen screenshot or CPU homography. */
final class VddGpuBackdrop {
 private static final Map<Panel,Slot> slots=new HashMap<>();
 private static final ExecutorService worker=Executors.newSingleThreadExecutor(r->{var t=new Thread(r,"SpatialDesk backdrop pixels");t.setDaemon(true);return t;});
 private static RenderPipeline pipeline;
 private static final class Slot {
  final int width=512,height;
  final TextureTarget target;
  final GpuBuffer vertices,uniforms,readback;
  final AtomicBoolean busy=new AtomicBoolean();
  boolean gpuPending,destroyed;volatile boolean retired;long nextFrame;
  Slot(int height){
   this.height=height;
   target=new TextureTarget("SpatialDesk glass projection",width,height,GpuFormat.RGBA8_UNORM,null);
   var device=RenderSystem.getDevice();
   vertices=device.createBuffer(()->"Glass projection vertices",34,80);
   uniforms=device.createBuffer(()->"Glass projection uniforms",130,96);
   readback=device.createBuffer(()->"Small glass readback",9,(long)width*height*4);
  }
  void retire(){retired=true;if(!gpuPending)destroy();}
  void destroy(){if(destroyed)return;destroyed=true;vertices.close();uniforms.close();readback.close();target.destroyBuffers();}
 }
 private static void initialize(){
  if(pipeline!=null)return;
  pipeline=RenderPipeline.builder().withLocation(Identifier.fromNamespaceAndPath("spatialdesk","pipeline/glass_backdrop"))
   .withVertexShader(Identifier.fromNamespaceAndPath("spatialdesk","core/glass_backdrop"))
   .withFragmentShader(Identifier.fromNamespaceAndPath("spatialdesk","core/glass_backdrop"))
   .withBindGroupLayout(BindGroupLayout.builder().withUniform("WorldInfo",UniformType.UNIFORM_BUFFER)
    .withUniform("SceneBlur",UniformType.COMBINED_IMAGE_SAMPLER).withUniform("WindowImage",UniformType.COMBINED_IMAGE_SAMPLER).build())
   .withVertexBinding(0,DefaultVertexFormat.POSITION_TEX).withPrimitiveTopology(PrimitiveTopology.QUADS)
   .withCull(false).withColorTargetState(ColorTargetState.DEFAULT).build();
 }
 static void render(List<Panel> visible,Matrix4f projection,Vec3 camera,GpuTextureView blur){
  slots.entrySet().removeIf(e->{if(e.getKey().closed||!VddPrototype.active(e.getKey())){e.getValue().retire();return true;}return false;});
  for(var p:visible){
   var session=VddPrototype.session(p);if(session==null||session.bounds==null)continue;
   int height=Math.clamp(Math.round(512/p.aspect),128,640);var slot=slots.get(p);
   if(slot!=null&&slot.height!=height){slot.retire();slots.remove(p);slot=null;}
   if(slot==null){slot=new Slot(height);slots.put(p,slot);}
   long now=System.nanoTime();if(now<slot.nextFrame||!slot.busy.compareAndSet(false,true))continue;
   slot.nextFrame=now+16_666_667L;
   try{draw(p,session,slot,projection,camera,blur);}catch(Exception e){slot.busy.set(false);SpatialDesk.LOG.warn("Small glass target failed",e);}
  }
 }
 private static void draw(Panel p,VddSession session,Slot slot,Matrix4f projection,Vec3 camera,GpuTextureView blur){
  initialize();var mc=Minecraft.getInstance();var main=mc.gameRenderer.mainRenderTarget();
  try(var map=slot.uniforms.map(false,true)){
   Std140Builder.intoBuffer(map.data()).putMat4f(projection).putVec4(main.width,main.height,1,0).putVec4(984,984/p.aspect,0,0);
  }
  try(var map=slot.vertices.map(false,true)){
   var b=map.data().order(ByteOrder.nativeOrder());Vec3 c=p.position.subtract(camera),r=p.right(),u=p.up();float w=p.width/2,h=p.height()/2;
   for(float[] q:new float[][]{{-w,-h,0,1},{w,-h,1,1},{w,h,1,0},{-w,h,0,0}}){
    b.putFloat((float)(c.x+r.x*q[0]+u.x*q[1])).putFloat((float)(c.y+r.y*q[0]+u.y*q[1])).putFloat((float)(c.z+r.z*q[0]+u.z*q[1])).putFloat(q[2]).putFloat(q[3]);
   }
  }
  var encoder=RenderSystem.getDevice().createCommandEncoder();var index=RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);var indices=index.getBuffer(6);
  var sampler=RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
  try(var pass=encoder.createRenderPass(()->"Projected glass only", RenderPassLayouts.COLOR_ONLY,slot.target.getColorTextureView(),Optional.of(new org.joml.Vector4f(0,0,0,0)))){
   pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline, pass.activeSubpass()));pass.setUniform("WorldInfo",slot.uniforms);
   pass.setUniform("SceneBlur",blur,sampler);pass.setUniform("WindowImage",p.textureView(),sampler);
   pass.setVertexBuffer(0,slot.vertices.slice());pass.setIndexBuffer(indices,index.type());pass.drawIndexed(6,1,0,0,0);
  }
  var bounds=session.bounds;float panelHeight=984/p.aspect;slot.gpuPending=true;
  try{encoder.copyTextureToBuffer(slot.target.getColorTexture(),slot.readback,0,0);
   RenderSystem.queueFencedTask(()->{
   int[] pixels;
   try(var map=slot.readback.map(true,false)){
    pixels=new int[slot.width*slot.height];map.data().order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(pixels);
   }catch(Exception e){slot.busy.set(false);SpatialDesk.LOG.warn("Glass pixel copy failed",e);return;}
   finally{slot.gpuPending=false;if(slot.retired)slot.destroy();}
   if(slot.retired||VddPrototype.session(p)!=session){slot.busy.set(false);return;}
   worker.execute(()->{
    try{
     var image=BackdropPixels.crop(pixels,slot.width,slot.height,panelHeight);
     if(!slot.retired&&VddPrototype.session(p)==session)session.present(image,bounds);
    }catch(Exception e){SpatialDesk.LOG.warn("Backdrop delivery failed",e);}finally{slot.busy.set(false);}
   });
  });}catch(Exception e){slot.gpuPending=false;slot.busy.set(false);throw e;}
 }
 static void close(){slots.values().forEach(Slot::retire);slots.clear();}
}
