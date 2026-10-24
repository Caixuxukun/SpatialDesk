package dev.spatialdesk;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.util.shaderc.Shaderc.*;
import java.nio.charset.StandardCharsets;

@EnabledOnOs(OS.WINDOWS)
class GlassShaderTest {
    @Test void worldAndEmbeddedShadersCompileToSpirv() throws Exception {
        String[] files={
            "assets/spatialdesk/shaders/core/depth_remap.fsh",
            "assets/spatialdesk/shaders/core/world_glass.vsh",
            "assets/spatialdesk/shaders/core/glass_backdrop.vsh",
            "assets/spatialdesk/shaders/core/glass_backdrop.fsh",
            "assets/spatialdesk/shaders/core/world_glass.fsh",
            "assets/spatialdesk_glass/shaders/core/blit_fullscreen.vsh",
            "assets/spatialdesk_glass/shaders/program/blur.fsh",
            "assets/spatialdesk_glass/shaders/program/liquid_glass_gui.fsh"};
        long compiler=shaderc_compiler_initialize(),options=shaderc_compile_options_initialize();
        assertNotEquals(0,compiler);assertNotEquals(0,options);
        try {
            shaderc_compile_options_set_auto_bind_uniforms(options,true);
            shaderc_compile_options_set_auto_map_locations(options,true);
            for(String file:files) {
                String source;
                try(var stream=getClass().getClassLoader().getResourceAsStream(file)) {
                    assertNotNull(stream,file);source=new String(stream.readAllBytes(),StandardCharsets.UTF_8);
                }
                long result=shaderc_compile_into_spv(compiler,source,file.endsWith("vsh")?shaderc_vertex_shader:shaderc_fragment_shader,file,"main",options);
                try { assertEquals(shaderc_compilation_status_success,shaderc_result_get_compilation_status(result),file+": "+shaderc_result_get_error_message(result)); }
                finally {shaderc_result_release(result);}
            }
        } finally {shaderc_compile_options_release(options);shaderc_compiler_release(compiler);}
    }
}
