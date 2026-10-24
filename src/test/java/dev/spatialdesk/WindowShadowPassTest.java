package dev.spatialdesk;

import com.mojang.renderpearl.api.commands.*;
import com.mojang.renderpearl.api.device.*;
import com.mojang.renderpearl.api.pipeline.*;
import com.mojang.renderpearl.api.textures.*;
import com.mojang.renderpearl.backend.api.*;
import com.mojang.renderpearl.frontend.*;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import org.junit.jupiter.api.Test;
import java.lang.reflect.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class WindowShadowPassTest {
    @SuppressWarnings("unchecked")
    private static <T> T stub(Class<T> type,java.util.function.Function<String,Object> result){
        return (T)Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},(p,m,a)->result.apply(m.getName()));
    }
    private static FrontendRenderPipeline compiled(RenderPipeline p,List<ColorTargetState> targets){
        return new FrontendRenderPipeline(p.getLocation().toString(),stub(BackendRenderPipeline.class,n->n.equals("isClosed")?false:null),
            p.getVertexFormatBindings(),new Object2IntOpenHashMap<>(),BindGroupLayout.flattenUniforms(p.getBindGroupLayouts()),targets,p.wantsDepthTexture(),p.pushConstantSize());
    }
    @Test void actualFrontendAcceptsColorAndDepthPassAndRejectsPreviousMissingTarget(){
        var pipeline=WindowShadows.createPipeline();
        var texture=stub(GpuTexture.class,n->n.equals("getFormat")?ColorTargetState.DEFAULT.format():null);
        var view=stub(GpuTextureView.class,n->n.equals("texture")?texture:null);
        var info=new DeviceInfo("test","test","test",false,"test",1,null,null,Set.of(),null,null);
        var device=stub(GpuDeviceBackend.class,n->n.equals("getDeviceInfo")?info:null);
        var backend=stub(RenderPassBackend.class,n->null);
        var attachment=new RenderPassDescriptor.Attachment<Optional<org.joml.Vector4fc>>(view,Optional.empty());
        try(var pass=new FrontendRenderPass(backend,device,List.of(attachment),true,()->{},new RenderPass.RenderArea(0,0,32,32))){
            var previous=compiled(pipeline,List.of());
            var failure=assertThrows(IllegalStateException.class,()->pass.setPipeline(previous));
            assertTrue(failure.getMessage().contains("color attachment count"));
            assertDoesNotThrow(()->pass.setPipeline(compiled(pipeline,pipeline.getColorTargetStates())));
        }
        assertTrue(pipeline.wantsDepthTexture());
        assertEquals(ColorTargetState.WRITE_ALL,pipeline.getColorTargetStates().getFirst().writeMask());
        assertTrue(pipeline.getColorTargetStates().getFirst().blendFunction().isEmpty());
        assertFalse(pipeline.isCull());
    }
}
