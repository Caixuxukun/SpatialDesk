package dev.spatialdesk;

import org.junit.jupiter.api.Test;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.util.shaderc.Shaderc.*;

class WindowShadowBindingsTest {
    private String expand(String path) throws Exception {
        String text;
        try(var stream=getClass().getClassLoader().getResourceAsStream(path)){
            assertNotNull(stream,path);text=new String(stream.readAllBytes(),StandardCharsets.UTF_8);
        }
        var matcher=Pattern.compile("#include\\s+<minecraft:([^>]+)>").matcher(text);
        var result=new StringBuilder();
        while(matcher.find())matcher.appendReplacement(result,java.util.regex.Matcher.quoteReplacement(expand("assets/minecraft/shaders/include/"+matcher.group(1))));
        matcher.appendTail(result);return result.toString();
    }
    @Test void actualEntityShadersHaveAllRequiredBindings() throws Exception {
        var pipeline=WindowShadows.createPipeline();
        var names=BindGroupLayout.flattenUniforms(pipeline.getBindGroupLayouts()).stream().map(u->u.name()).collect(Collectors.toSet());
        long compiler=shaderc_compiler_initialize(),options=shaderc_compile_options_initialize();
        try{
            shaderc_compile_options_add_macro_definition(options,"ALPHA_CUTOUT","0.1");
            var required=new HashSet<String>();
            for(String ext:List.of("vsh","fsh")){
                String path="assets/minecraft/shaders/core/entity."+ext;
                long result=shaderc_compile_into_preprocessed_text(compiler,expand(path),ext.equals("vsh")?shaderc_vertex_shader:shaderc_fragment_shader,path,"main",options);
                try{
                    assertEquals(shaderc_compilation_status_success,shaderc_result_get_compilation_status(result),shaderc_result_get_error_message(result));
                    String source=StandardCharsets.UTF_8.decode(shaderc_result_get_bytes(result)).toString();
                    var sampler=Pattern.compile("uniform\\s+[iu]?sampler\\w+\\s+(\\w+)").matcher(source);
                    while(sampler.find())required.add(sampler.group(1));
                    var blocks=Pattern.compile("uniform\\s+(\\w+)\\s*\\{").matcher(source);
                    while(blocks.find())required.add(blocks.group(1));
                }finally{shaderc_result_release(result);}
            }
            assertTrue(required.contains("Sampler1"),"Must exercise the overlay binding that broke runtime compilation");
            var missing=new TreeSet<>(required);missing.removeAll(names);
            assertTrue(missing.isEmpty(),"Missing actual shader bindings: "+missing);
        }finally{shaderc_compile_options_release(options);shaderc_compiler_release(compiler);}
    }
}
