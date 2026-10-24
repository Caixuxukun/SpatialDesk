package dev.spatialdesk;
import java.lang.reflect.*;
import java.util.*;
import org.joml.Vector2fc;
/** Optional read-only Iris adapter. Recognize a validated uniform contract, not pack names. */
final class ShaderDepthMapping {
 private static boolean initialized,unavailable,warned,scaledJitter;
 private static Method manager,pipeline,uniforms,hasVariable,getVariable,writeTo,currentPack;
 private static Constructor<?> resultConstructor;
 private static Field objectReturn;
 private static Object lastPipeline,values,scale,size,jitter;
 static DepthMapping current(int w,int h){
  if(unavailable)return DepthMapping.IDENTITY;
  try{
   if(!initialized){
    initialized=true;
    Class<?> iris=Class.forName("net.irisshaders.iris.Iris");
    manager=iris.getMethod("getPipelineManager");currentPack=iris.getMethod("getCurrentPack");
    pipeline=Class.forName("net.irisshaders.iris.pipeline.PipelineManager").getMethod("getPipelineNullable");
    uniforms=Class.forName("net.irisshaders.iris.pipeline.IrisRenderingPipeline").getMethod("getCustomUniforms");
    Class<?> custom=Class.forName("net.irisshaders.iris.uniforms.custom.CustomUniforms");
    hasVariable=custom.getMethod("hasVariable",String.class);getVariable=custom.getMethod("getVariable",String.class);
    Class<?> result=Class.forName("kroppeb.stareval.function.FunctionReturn");resultConstructor=result.getConstructor();objectReturn=result.getField("objectReturn");
    writeTo=Class.forName("net.irisshaders.iris.uniforms.custom.cached.CachedUniform").getMethod("writeTo",result);
   }
   Object p=pipeline.invoke(manager.invoke(null));
   if(p!=lastPipeline){
    lastPipeline=p;values=null;scale=null;size=null;jitter=null;scaledJitter=false;
    if(p!=null&&uniforms.getDeclaringClass().isInstance(p)){
     values=uniforms.invoke(p);scale=variable("fsrRenderScale");size=variable("fsrScreenSize");jitter=variable("taaJitter");
     if(scale!=null&&size!=null){
      Object pack=((Optional<?>)currentPack.invoke(null)).orElse(null);
      if(pack!=null){
       Object options=pack.getClass().getMethod("getShaderPackOptions").invoke(pack);
       Object v=options.getClass().getMethod("getOptionValues").invoke(options);
       Class<?> type=Class.forName("net.irisshaders.iris.shaderpack.option.values.OptionValues");
       Object set=type.getMethod("getOptionSet").invoke(v);
       Map<?,?> booleans=(Map<?,?>)set.getClass().getMethod("getBooleanOptions").invoke(set);
       if(booleans.containsKey("CUSTOM_RENDER_RESOLUTION"))scaledJitter=(boolean)type.getMethod("getBooleanValueOrDefault",String.class).invoke(v,"CUSTOM_RENDER_RESOLUTION");
      }
      SpatialDesk.LOG.info("Shader depth: live internal resolution and jitter mapping enabled");
     }
    }
   }
   if(scale==null||size==null)return DepthMapping.IDENTITY;
   Vector2fc s=vector(scale),d=vector(size),j=jitter==null?null:vector(jitter);
   if(s==null||d==null)return DepthMapping.IDENTITY;
   return DepthMapping.checked(s.x(),s.y(),d.x(),d.y(),j==null?0:j.x(),j==null?0:j.y(),w,h,scaledJitter);
  }catch(ClassNotFoundException e){unavailable=true;return DepthMapping.IDENTITY;}
   catch(ReflectiveOperationException|RuntimeException e){
    unavailable=true;if(!warned){warned=true;SpatialDesk.LOG.warn("Shader depth adapter unavailable; retaining standard depth",e);}return DepthMapping.IDENTITY;
   }
 }
 private static Object variable(String name)throws ReflectiveOperationException{return (boolean)hasVariable.invoke(values,name)?getVariable.invoke(values,name):null;}
 private static Vector2fc vector(Object uniform)throws ReflectiveOperationException{
  Object result=resultConstructor.newInstance();writeTo.invoke(uniform,result);Object value=objectReturn.get(result);return value instanceof Vector2fc v?v:null;
 }
}
