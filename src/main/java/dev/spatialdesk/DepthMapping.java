package dev.spatialdesk;
/** Screen UV to the region actually populated by a temporal upscaler. */
record DepthMapping(float scaleX,float scaleY,float offsetX,float offsetY) {
 static final DepthMapping IDENTITY=new DepthMapping(1,1,0,0);
 static DepthMapping checked(float x,float y,float width,float height,float jitterX,float jitterY,int screenW,int screenH,boolean scaledJitter){
  if(!Float.isFinite(x)||!Float.isFinite(y)||x<=0||y<=0||x>1||y>1||screenW<=0||screenH<=0)return IDENTITY;
  if(!Float.isFinite(width)||!Float.isFinite(height)||Math.abs(width-x*screenW)>1||Math.abs(height-y*screenH)>1)return IDENTITY;
  if(!Float.isFinite(jitterX)||Math.abs(jitterX)*screenW>8)jitterX=0;
  if(!Float.isFinite(jitterY)||Math.abs(jitterY)*screenH>8)jitterY=0;
  return new DepthMapping(x,y,jitterX*(scaledJitter?x:1)*0.5f,jitterY*(scaledJitter?y:1)*0.5f);
 }
}
