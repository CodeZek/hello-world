in vec2 uv;uniform sampler2D Src;uniform vec2 Px;uniform int Up;out vec4 O;
vec3 s(vec2 o){vec3 c=textureLod(Src,uv+o*Px,0.).rgb;return any(isnan(c))?vec3(0):clamp(c,0.,20.);}
void main(){vec3 c;
 if(Up==2){c=s(vec2(0))*.25+(s(vec2(-1,-1))+s(vec2(1,-1))+s(vec2(-1,1))+s(vec2(1,1)))*.1875;c=min(c,vec3(8));float l=max(c.r,max(c.g,c.b));c*=smoothstep(.15,1.1,l);}
 else if(Up==0)c=s(vec2(0))*.2+(s(vec2(-1,-1))+s(vec2(1,-1))+s(vec2(-1,1))+s(vec2(1,1)))*.2;
 else c=(s(vec2(0))*4.+(s(vec2(-1,0))+s(vec2(1,0))+s(vec2(0,1))+s(vec2(0,-1)))*2.+s(vec2(-1,-1))+s(vec2(1,-1))+s(vec2(-1,1))+s(vec2(1,1)))/16.;
 O=vec4(c,1.);}
