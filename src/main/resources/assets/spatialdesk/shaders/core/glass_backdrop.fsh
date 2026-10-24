#version 450
layout(std140) uniform WorldInfo {
    mat4 ViewProjection;
    vec4 Screen;
    vec4 PanelInfo;
};
uniform sampler2D SceneBlur;
uniform sampler2D WindowImage;
layout(location=0) in vec2 panelUV;
layout(location=1) in vec4 sceneClip;
layout(location=0) out vec4 fragColor;

// Rounded-box SDF and refraction model adapted from ReGlass (MIT).
vec3 roundedBox(vec2 p,vec2 halfSize,float radius) {
    vec2 q=abs(p)-(halfSize-radius);
    vec2 outside=max(q,0.0);
    float len=length(outside);
    float distance=len+min(max(q.x,q.y),0.0)-radius;
    vec2 normal=len>0.0001?outside/len:(q.x>q.y?vec2(1,0):vec2(0,1));
    return vec3(distance,normal*sign(p));
}
void main() {
    vec2 pixel=panelUV*PanelInfo.xy;
    vec2 bodySize=PanelInfo.xy-vec2(0,44);
    if(pixel.y>bodySize.y) {
        vec2 q=pixel-vec2(492,PanelInfo.y-22);
        float bar=roundedBox(q,vec2(70,4),4).x;
        float dotShape=length(pixel-vec2(380,PanelInfo.y-22))-10;
        float shape=min(bar,dotShape);
        float alpha=1.0-smoothstep(-1.0,1.0,shape);
        if(alpha<0.01)discard;
        vec3 color=vec3(0.95);
        if(PanelInfo.w>1.5 && dotShape<0) {
            vec2 crossPoint=pixel-vec2(380,PanelInfo.y-22);
            float crossShape=min(abs(crossPoint.x-crossPoint.y),abs(crossPoint.x+crossPoint.y));
            if(max(abs(crossPoint.x),abs(crossPoint.y))<4.5 && crossShape<1.4) color=vec3(0.18);
        }
        fragColor=vec4(color,alpha*(PanelInfo.w>0.5?1.0:0.8));return;
    }
    vec3 shape=roundedBox(pixel-bodySize*0.5,bodySize*0.5,16.0);
    float aa=max(fwidth(shape.x),0.4);
    float coverage=1.0-smoothstep(-aa,aa,shape.x);
    if(coverage<0.01)discard;
    // Stage zero renders a complete rounded glass surface before desktop compositing.
    vec4 content=vec4(0);
    // The application image bypasses optical effects entirely.
    if(content.a>0.999){fragColor=vec4(content.rgb,coverage);return;}

    float inset=max(-shape.x,0.0);
    float thetaI=asin(pow(clamp(1.0-inset/14.0,0.0,1.0),2.0));
    float thetaT=asin(sin(thetaI)/1.4);
    float bend=-tan(thetaT-thetaI);
    if(sceneClip.w<=0.0001){fragColor=vec4(0.19,0.24,0.29,1);return;}
    vec2 sceneUV=sceneClip.xy/sceneClip.w*0.5+0.5;
    // Derivatives orient the bevel in screen space as the window turns.
    vec2 gradient=vec2(dFdx(shape.x),dFdy(shape.x));
    vec2 normal=gradient/max(length(gradient),0.0001);
    vec2 offset=-normal*bend*9.0/Screen.xy;
    vec3 glass;
    glass.r=texture(SceneBlur,clamp(sceneUV+offset*1.025,vec2(0),vec2(1))).r;
    glass.g=texture(SceneBlur,clamp(sceneUV+offset,vec2(0),vec2(1))).g;
    glass.b=texture(SceneBlur,clamp(sceneUV+offset*0.975,vec2(0),vec2(1))).b;
    glass=mix(glass,vec3(0.78,0.85,0.93),0.12);
    float rim=exp(-inset/2.4);
    float glare=pow(max(dot(normal,normalize(vec2(-1,1))),0.0),2.0);
    glass+=vec3(0.18)*rim+vec3(0.18)*glare*exp(-inset/9.0);
    glass+=PanelInfo.z*vec3(0.04,0.09,0.14)*exp(-inset/12.0);
    fragColor=vec4(mix(glass,content.rgb,content.a),coverage);
}
