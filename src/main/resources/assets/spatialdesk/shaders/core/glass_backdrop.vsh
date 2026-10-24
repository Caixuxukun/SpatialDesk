#version 450
layout(location=0) in vec3 Position;
layout(location=1) in vec2 UV0;
layout(std140) uniform WorldInfo {mat4 ViewProjection;vec4 Screen;vec4 PanelInfo;};
layout(location=0) out vec2 panelUV;
layout(location=1) out vec4 sceneClip;
void main(){
 sceneClip=ViewProjection*vec4(Position,1.0);
 gl_Position=vec4(UV0.x*2.0-1.0,1.0-UV0.y*2.0,0,1);
 panelUV=UV0;
}
