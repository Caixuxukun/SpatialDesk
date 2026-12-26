package dev.spatialdesk;

import com.mojang.renderpearl.api.commands.*;
import com.mojang.renderpearl.api.device.*;
import com.mojang.renderpearl.api.pipeline.*;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.renderer.RenderPassLayouts;
import it.unimi.dsi.fastutil.ints.IntList;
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
    private static FrontendRenderPipeline compiled(RenderPipeline p,RenderPassLayout layout){
        return new FrontendRenderPipeline(p.getLocation().toString(),stub(BackendRenderPipeline.class,n->n.equals("isClosed")?false:null),
            IntList.of(p.getVertexFormatBinding(0).getVertexSize()),new Object2IntOpenHashMap<>(),List.of(),
            p.getColorTargetStates(),p.wantsDepthTexture(),p.pushConstantSize(),layout.subpass(0));
    }
    @Test void shadowPipelineRequiresMatchingSubpass(){
        var pipeline=WindowShadows.createPipeline();
        var info=new DeviceInfo("test","test","test",false,"test",1,null,null,Set.of(),null,null);
        var device=new FrontendGpuDevice(stub(GpuDeviceBackend.class,n->n.equals("getDeviceInfo")?info:null),
            new GpuDebugOptions(0,false,false,false,false));
        var backend=stub(RenderPassBackend.class,n->null);
        var layout=RenderPassLayouts.COLOR_DEPTH;
        assertEquals(layout.subpass(0).colorAttachments().size(),pipeline.getColorTargetStates().size());
        try(var pass=new FrontendRenderPass(backend,device,layout,()->{},new RenderPass.RenderArea(0,0,32,32),List.of())){
            var incompatible=compiled(pipeline,RenderPassLayouts.DEPTH_ONLY);
            assertThrows(IllegalArgumentException.class,()->pass.setPipeline(incompatible));
            assertDoesNotThrow(()->pass.setPipeline(compiled(pipeline,layout)));
        }
        assertTrue(pipeline.wantsDepthTexture());
        assertEquals(ColorTargetState.WRITE_ALL,pipeline.getColorTargetStates().getFirst().writeMask());
        assertTrue(pipeline.getColorTargetStates().getFirst().blendFunction().isEmpty());
        assertFalse(pipeline.isCull());
    }
}
