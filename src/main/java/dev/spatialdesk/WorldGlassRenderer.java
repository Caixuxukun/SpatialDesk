package dev.spatialdesk;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.*;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.spatialdesk.glass.client.LiquidGlassPrecomputeRuntime;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;
import java.nio.ByteOrder;
import java.util.*;

/** Perspective, depth-tested glass frames. Reuses the embedded ReGlass scene blur. */
final class WorldGlassRenderer {
    private static RenderPipeline pipeline;
    private static boolean forwardPipeline;
    private static final Slot[] slots=new Slot[8];
    private static final int BLUR_RADIUS=8;
    private static GpuTexture worldDepth;
    private static GpuTextureView worldDepthView;
    private static boolean depthReady;
    /** The 3D HUD clears main depth; retain terrain depth before that happens. */
    static void captureDepth(SpatialDesk desk) {
        depthReady=false;
        if(desk.panels.stream().noneMatch(p->!p.closed&&p.dimension.equals(desk.dimension())))return;
        var main=Minecraft.getInstance().gameRenderer.mainRenderTarget();
        if(!main.hasDepth()||main.width<=0||main.height<=0)return;
        var source=main.getDepthTexture();
        if(worldDepth==null||worldDepth.getWidth(0)!=main.width||worldDepth.getHeight(0)!=main.height||worldDepth.getFormat()!=source.getFormat()){
            releaseDepth();
            worldDepth=RenderSystem.getDevice().createTexture("SpatialDesk retained world depth",
                GpuTexture.USAGE_COPY_DST|GpuTexture.USAGE_RENDER_ATTACHMENT,source.getFormat(),main.width,main.height,1,1);
            worldDepthView=RenderSystem.getDevice().createTextureView(worldDepth);
        }
        var mapping=ShaderDepthMapping.current(main.width,main.height);
        if(mapping.equals(DepthMapping.IDENTITY))
    RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(source,worldDepth,0,0,0,0,0,main.width,main.height);
        else DepthRemap.draw(main.getDepthTextureView(),worldDepthView,mapping);
        depthReady=true;
    }
    private static void releaseDepth(){
        depthReady=false;
        if(worldDepthView!=null){worldDepthView.close();worldDepthView=null;}
        if(worldDepth!=null){worldDepth.close();worldDepth=null;}
    }

    private record Slot(GpuBuffer vertices,GpuBuffer uniforms) implements AutoCloseable {
        public void close() {vertices.close();uniforms.close();}
    }
    private static void initialize(boolean forward) {
        if(pipeline!=null&&forwardPipeline==forward)return;
        forwardPipeline=forward;
        pipeline=RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath("spatialdesk",forward?"pipeline/world_glass_forward":"pipeline/world_glass_reverse"))
            .withVertexShader(Identifier.fromNamespaceAndPath("spatialdesk","core/world_glass"))
            .withFragmentShader(Identifier.fromNamespaceAndPath("spatialdesk","core/world_glass"))
            .withBindGroupLayout(BindGroupLayout.builder()
                .withUniform("WorldInfo",UniformType.UNIFORM_BUFFER)
                .withUniform("SceneBlur",UniformType.COMBINED_IMAGE_SAMPLER)
                .withUniform("WindowImage",UniformType.COMBINED_IMAGE_SAMPLER).build())
            .withVertexBinding(0,DefaultVertexFormat.POSITION_TEX)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withCull(false)
            .withDepthStencilState(new DepthStencilState(forward?CompareOp.LESS_THAN_OR_EQUAL:CompareOp.GREATER_THAN_OR_EQUAL,true))
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT)).build();
        RenderSystem.getCompiledPipeline(pipeline);
    }
    static void render(net.minecraft.client.renderer.state.level.CameraRenderState camera,SpatialDesk desk) {
        var mc=Minecraft.getInstance();
        var main=mc.gameRenderer.mainRenderTarget();
        boolean retained=depthReady;depthReady=false;
        if(!retained||worldDepth==null||worldDepth.getWidth(0)!=main.width||worldDepth.getHeight(0)!=main.height)return;
        var visible=desk.panels.stream().filter(p->!p.closed && p.dimension.equals(desk.dimension())
            && p.position.distanceToSqr(camera.pos)<128*128
            && (camera.cullFrustum==null || camera.cullFrustum.isVisible(bounds(p)))).sorted(Comparator.comparingDouble(
                (Panel p)->p.position.distanceToSqr(camera.pos)).reversed()).limit(4).filter(Panel::upload).toList();
        if(visible.isEmpty())return;
        boolean forward=ProjectionDepth.forward(camera.projectionMatrix);
        initialize(forward);
        var projection=new Matrix4f(camera.projectionMatrix).mul(camera.viewRotationMatrix);
        var sampler=RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        var index=RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
        var indices=index.getBuffer(6);
        Panel focused=desk.held!=null?desk.held:desk.targeted();
        // Share one world backdrop across all glass frames (two blur passes total).
        var blur=LiquidGlassPrecomputeRuntime.get();
        blur.setRequestedRadii(List.of(BLUR_RADIUS));blur.runWorld();
        int slotIndex=0;
        VddGpuBackdrop.render(visible,projection,camera.pos,blur.getBlurredViewForRadius(BLUR_RADIUS));
        for(Panel panel:visible) {
            Slot slot=slots[slotIndex];
            if(slot==null)slots[slotIndex]=slot=new Slot(
                RenderSystem.getDevice().createBuffer(()->"SpatialDesk world frame vertices",34,80),
                RenderSystem.getDevice().createBuffer(()->"SpatialDesk world frame uniforms",130,96));
            slotIndex++;
            try(var map=slot.uniforms.map(false,true)) {
                Std140Builder.intoBuffer(map.data()).putMat4f(projection)
                    .putVec4(main.width,main.height,0,0)
                    .putVec4(984,984/panel.aspect,panel==focused?1:0,
                        panel==focused && mc.player!=null?panel.control(mc.player.getEyePosition(),mc.player.getLookAngle()):0);
            }
            try(var map=slot.vertices.map(false,true)) {
                var b=map.data().order(ByteOrder.nativeOrder());
                Vec3 c=panel.position.subtract(camera.pos),right=panel.right(),up=panel.up();
                float w=panel.width/2,h=panel.height()/2;
                float[][] corners={{-w,-h,0,1},{w,-h,1,1},{w,h,1,0},{-w,h,0,0}};
                for(float[] q:corners) {
                    b.putFloat((float)(c.x+right.x*q[0]+up.x*q[1])).putFloat((float)(c.y+right.y*q[0]+up.y*q[1])).putFloat((float)(c.z+right.z*q[0]+up.z*q[1]));
                    b.putFloat(q[2]).putFloat(q[3]);
                }
            }
            try(var pass=RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                ()->"SpatialDesk world glass",main.getColorTextureView(),Optional.empty(),worldDepthView,OptionalDouble.empty())) {
                pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline));
                pass.setUniform("WorldInfo",slot.uniforms);
                pass.setUniform("SceneBlur",blur.getBlurredViewForRadius(BLUR_RADIUS),sampler);
                pass.setUniform("WindowImage",mc.getTextureManager().getTexture(panel.textureId).getTextureView(),sampler);
                pass.setVertexBuffer(0,slot.vertices.slice());pass.setIndexBuffer(indices,index.type());
                pass.drawIndexed(6,1,0,0,0);
            }
        }
    }
    private static AABB bounds(Panel p) {
        var r=p.right();var u=p.up();
        double dx=Math.abs(r.x*p.width/2)+Math.abs(u.x*p.height()/2)+0.01;
        double dy=Math.abs(r.y*p.width/2)+Math.abs(u.y*p.height()/2)+0.01;
        double dz=Math.abs(r.z*p.width/2)+Math.abs(u.z*p.height()/2)+0.01;
        return new AABB(p.position.x-dx,p.position.y-dy,p.position.z-dz,p.position.x+dx,p.position.y+dy,p.position.z+dz);
    }
    static void close() {WindowShadows.close();DepthRemap.close();releaseDepth();VddGpuBackdrop.close();for(int i=0;i<slots.length;i++)if(slots[i]!=null){slots[i].close();slots[i]=null;}}
}
