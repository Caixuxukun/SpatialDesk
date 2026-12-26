package dev.spatialdesk;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.RenderPassLayouts;
import com.mojang.blaze3d.vertex.*;
import com.mojang.renderpearl.api.pipeline.*;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.phys.Vec3;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import java.lang.reflect.*;
import java.util.*;

/** Optional Iris API bridge. The pack owns projection warping and shadow attachment encoding. */
final class WindowShadows {
    private static Object api, program;
    private static Method assign,manager,currentPipeline;
    private static Object lastPipeline;
    private static boolean submitted;
    private static RenderPipeline pipeline;
    private static boolean failed;
    private record Slot(com.mojang.renderpearl.api.buffers.GpuBuffer buffer,int size) {}
    private static final Slot[] slots=new Slot[4];
    static void close(){for(int i=0;i<slots.length;i++)if(slots[i]!=null){slots[i].buffer.close();slots[i]=null;}}

    static void register() {
        try {
            Class<?> apiType=Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Class<?> callback=Class.forName("net.irisshaders.iris.api.v0.IrisShadowRenderCallback");
            Class<?> programType=Class.forName("net.irisshaders.iris.api.v0.IrisShadowProgram");
            api=apiType.getMethod("getInstance").invoke(null);
            manager=Class.forName("net.irisshaders.iris.Iris").getMethod("getPipelineManager");
            currentPipeline=Class.forName("net.irisshaders.iris.pipeline.PipelineManager").getMethod("getPipelineNullable");
            program=programType.getField("SHADOW_ENTITIES").get(null);
            assign=apiType.getMethod("assignPipelineShadow",RenderPipeline.class,programType);
            Object listener=Proxy.newProxyInstance(callback.getClassLoader(),new Class<?>[]{callback},(proxy,method,args)->{
                if(method.getDeclaringClass()==Object.class)return switch(method.getName()) {
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy==args[0];
                    default -> "SpatialDesk window shadows";
                };
                if(method.getName().equals("renderShadow"))try {
                    Object active=currentPipeline.invoke(manager.invoke(null));
                    if(active!=lastPipeline){lastPipeline=active;failed=false;submitted=false;}
                    if(failed)return null;
                    render((Matrix4f)args[0],new Vec3((double)args[2],(double)args[3],(double)args[4]));
                }catch(Exception e){failed=true;SpatialDesk.LOG.error("Window shadows disabled after render failure",e);}
                return null;
            });
            apiType.getMethod("registerShadowRenderCallback",callback).invoke(api,listener);
            SpatialDesk.LOG.info("Registered Iris window shadow callback");
        }catch(ClassNotFoundException ignored) {
            // Iris is optional; older APIs do not provide custom shadow rendering.
        }catch(ReflectiveOperationException e){SpatialDesk.LOG.warn("Iris window shadow API unavailable",e);}
    }

    static RenderPipeline createPipeline() {
        return RenderPipeline.builder()
            .withVertexShader("core/entity").withFragmentShader("core/entity")
            .withVertexBinding(0,DefaultVertexFormat.ENTITY).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withDepthStencilState(DepthStencilState.DEFAULT)
            .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.FOG)
            .withBindGroupLayout(BindGroupLayouts.LIGHTING)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER2)
            .withLocation(Identifier.fromNamespaceAndPath("spatialdesk","pipeline/window_shadow"))
            .withColorTargetState(ColorTargetState.DEFAULT)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER1)
            .withShaderDefine("ALPHA_CUTOUT",0.1f).withCull(false).build();
    }

    private static void render(Matrix4f modelView,Vec3 camera) throws ReflectiveOperationException {
        var desk=SpatialDesk.INSTANCE;
        if(desk==null||Minecraft.getInstance().level==null)return;
        // Do not use the player frustum: windows outside the view can cast visible shadows.
        var panels=desk.panels.stream().filter(p->!p.closed&&p.dimension.equals(desk.dimension())
            &&p.position.distanceToSqr(camera)<256*256).limit(4).filter(Panel::upload).toList();
        if(panels.isEmpty())return;
        if(pipeline==null){
            var created=createPipeline();
            assign.invoke(api,created,program);
            pipeline=created;
        }
        var mc=Minecraft.getInstance();
        var main=mc.gameRenderer.mainRenderTarget();
        var indices=RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
        var indexBuffer=indices.getBuffer(6);
        var transforms=RenderSystem.getDynamicUniforms().writeTransform(modelView);
        var sampler=RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        int slotIndex=0;
        for(var p:panels){
            // BufferBuilder lets Iris extend ENTITY with its material/tangent attributes.
            try(var storage=new ByteBufferBuilder(1024)){
                var builder=new BufferBuilder(storage,PrimitiveTopology.QUADS,pipeline.getVertexFormatBinding(0));
                var c=p.position.subtract(camera);var right=p.right();var up=p.up();var normal=p.normal();
                float w=p.width/2,h=p.height()/2;
                float[][] corners={{-w,-h,0,1},{w,-h,1,1},{w,h,1,0},{-w,h,0,0}};
                for(var q:corners)builder.addVertex((float)(c.x+right.x*q[0]+up.x*q[1]),
                    (float)(c.y+right.y*q[0]+up.y*q[1]),(float)(c.z+right.z*q[0]+up.z*q[1]))
                    .setColor(-1).setUv(q[2],q[3]).setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(0x00f000f0).setNormal((float)normal.x,(float)normal.y,(float)normal.z);
                try(var mesh=builder.buildOrThrow()){
                    int size=mesh.vertexBuffer().remaining();
                    var slot=slots[slotIndex];
                    if(slot==null||slot.size!=size){
                        if(slot!=null)slot.buffer.close();
                        slots[slotIndex]=slot=new Slot(RenderSystem.getDevice().createBuffer(()->"SpatialDesk shadow vertices",34,size),size);
                    }
                    slotIndex++;
                    try(var map=slot.buffer.map(false,true)){map.data().put(mesh.vertexBuffer());}
                    var vertices=slot.buffer;
                    try(var pass=RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                        ()->"SpatialDesk window shadow", RenderPassLayouts.COLOR_DEPTH,main.getColorTextureView(),Optional.empty(),main.getDepthTextureView(),OptionalDouble.empty())){
                    pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline, pass.activeSubpass()));
                    RenderSystem.bindDefaultUniforms(pass);
                    pass.setUniform("DynamicTransforms",transforms);
                    pass.setUniform("Sampler0",p.textureView(),sampler);
                    pass.setUniform("Sampler1",mc.gameRenderer.overlayTexture().getTextureView(),sampler);
                    pass.setUniform("Sampler2",mc.gameRenderer.lightmap(),sampler);
                    pass.setVertexBuffer(0,vertices.slice());pass.setIndexBuffer(indexBuffer,indices.type());
                    pass.drawIndexed(6,1,0,0,0);
                    }
                }
            }
        }
        if(!submitted){submitted=true;SpatialDesk.LOG.info("Window shadow draw submitted: {} panels",panels.size());}
    }
}
