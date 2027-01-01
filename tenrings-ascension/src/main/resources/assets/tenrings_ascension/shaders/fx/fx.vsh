in vec3 Pos;in vec3 Nrm;in vec2 UV;
uniform mat4 VP,M;uniform mat3 N;uniform int Kind;uniform vec4 P;uniform float T;
out vec3 wp;out vec3 nn;out vec2 uv;out vec3 lp;
void main(){
 vec3 p=Pos,n=Nrm;
 if(Kind==1){p=Pos+Nrm*P.x;}
 else if(Kind==2){float r=mix(1.,P.x,UV.y);p.xz*=r;}
 else if(Kind==3){ // brekende golf: integreer de helling langs de doorsnede
  vec2 q=vec2(0.);float v=UV.y;int S=16;float side=1.-.35*Pos.x*Pos.x;
  for(int i=0;i<S;i++){float s=(float(i)+.5)/float(S)*v;float a=mix(.25,1.45+P.x*2.9,smoothstep(.15,1.,s));q+=vec2(cos(a),sin(a))*v/float(S);}
  float w=sin(Pos.x*7.+T*.13)*.04+sin(Pos.x*17.-T*.21)*.02;
  p=vec3(Pos.x,(q.y*1.25+w*v)*side,q.x*.9-.35*Pos.x*Pos.x);n=normalize(vec3(-Pos.x*.3,.5,1.));}
 vec4 w=M*vec4(p,1.);wp=w.xyz;nn=normalize(N*n);uv=UV;lp=p;gl_Position=VP*w;}
