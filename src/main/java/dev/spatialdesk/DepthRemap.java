package dev.spatialdesk;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.RenderPassLayouts;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.*;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.textures.*;
import net.minecraft.resources.Identifier;
import java.nio.ByteOrder;
final class DepthRemap {
 private static RenderPipeline pipeline;
 private static GpuBuffer vertices,uniform;
 static void draw(GpuTextureView source,GpuTextureView target,DepthMapping mapping){
  if(pipeline==null){
   pipeline=RenderPipeline.builder().withLocation(Identifier.fromNamespaceAndPath("spatialdesk","pipeline/depth_remap"))
    .withVertexShader(Identifier.fromNamespaceAndPath("spatialdesk_glass","core/blit_fullscreen"))
    .withFragmentShader(Identifier.fromNamespaceAndPath("spatialdesk","core/depth_remap"))
    .withBindGroupLayout(BindGroupLayout.builder().withUniform("DepthMap",UniformType.UNIFORM_BUFFER).withUniform("DepthSource",UniformType.COMBINED_IMAGE_SAMPLER).build())
    .withVertexBinding(0,DefaultVertexFormat.POSITION).withPrimitiveTopology(PrimitiveTopology.QUADS).withCull(false)
    .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS,true)).build();
   vertices=RenderSystem.getDevice().createBuffer(()->"Depth remap quad",34,48);
   try(var m=vertices.map(false,true)){m.data().order(ByteOrder.nativeOrder()).asFloatBuffer().put(new float[]{0,0,0,1,0,0,1,1,0,0,1,0});}
   uniform=RenderSystem.getDevice().createBuffer(()->"Depth remap parameters",130,16);
  }
  try(var m=uniform.map(false,true)){Std140Builder.intoBuffer(m.data()).putVec4(mapping.scaleX(),mapping.scaleY(),mapping.offsetX(),mapping.offsetY());}
  var indices=RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);var index=indices.getBuffer(6);
  var descriptor=RenderPassDescriptor.builder(()->"Align upscaled world depth",RenderPassLayouts.DEPTH_ONLY);
  descriptor.withAttachment(target);
  try(var pass=RenderSystem.getDevice().createCommandEncoder().createRenderPass(descriptor.build())){
   pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline, pass.activeSubpass()));pass.setUniform("DepthMap",uniform);
   pass.setUniform("DepthSource",source,RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
   pass.setVertexBuffer(0,vertices.slice());pass.setIndexBuffer(index,indices.type());pass.drawIndexed(6,1,0,0,0);
  }
 }
 static void close(){if(vertices!=null){vertices.close();vertices=null;}if(uniform!=null){uniform.close();uniform=null;}pipeline=null;}
}
