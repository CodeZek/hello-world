in vec2 uv;out vec4 O;
// stap 1: de wereld, met verduistering, licht, golven en grondtekens, plus de effecten erbovenop
uniform sampler2D Main,Depth,Fx;uniform mat4 Inv;uniform float T,Ratio,Desat,Dark;uniform vec4 Lens;
uniform int Ln,Wn,Zn,Gn;uniform vec4 Lp[10],Lc[10],Wp[10],Wc[10],Zp[40],Zc[40],Gp[4],Gc[4];
const float TAU=6.2831853;
float line(float d,float w){return smoothstep(w,0.,abs(d));}
mat2 rot(float a){float c=cos(a),s=sin(a);return mat2(c,-s,s,c);}
float poly(vec2 p,float n,float r){float a=atan(p.x,p.y),s=TAU/n;return cos(floor(.5+a/s)*s-a)*length(p)-r;}
vec3 world(vec2 u,float d){vec4 p=Inv*vec4(u*2.-1.,d*2.-1.,1.);return p.xyz/p.w;}
// zwak licht blijft onveranderd, fel licht rolt zacht af en behoudt zijn kleur
vec3 tone(vec3 g){float L=max(g.r,max(g.g,g.b));if(L<1e-4)return g;float k=L<.6?L:.6+.4*(1.-exp(-(L-.6)*1.5));return mix(g/L,vec3(1),smoothstep(1.6,7.,L)*.8)*k;}
void main(){
 vec2 u=uv;
 if(Lens.w>0.){vec2 d=(u-Lens.xy)*vec2(Ratio,1.);float r=length(d);float R=Lens.z;float k=Lens.w*R*R/max(r*r,R*R*.25);k*=smoothstep(R*6.,R*1.2,r);u-=d/vec2(Ratio,1.)*k*.85;u=clamp(u,0.,1.);}
 float dep=texture(Depth,u).r;vec3 p=world(u,dep);
 vec3 c=texture(Main,u).rgb;
 if(dep<1.){
  vec3 n=normalize(cross(dFdx(p),dFdy(p)));if(dot(n,p)>0.)n=-n;if(any(isnan(n)))n=vec3(0,1,0);
  c=mix(c,vec3(dot(c,vec3(.3,.59,.11)))*vec3(.86,.94,1.06),Desat);vec3 alb=c;c*=1.-Dark*.82;vec3 add=vec3(0);
  for(int i=0;i<Ln;i++){vec3 d=Lp[i].xyz-p;float r=length(d);float a=max(0.,1.-r/Lp[i].w);add+=(alb*1.5+.035)*Lc[i].rgb*a*a*(.35+.65*max(0.,dot(n,d/max(r,.01))));}
  for(int i=0;i<Gn;i++){ // grondlagen: 0 rijp, 1 gloeiende scheuren, 2 magische cirkel
   vec3 d=p-Gp[i].xyz;float r=length(d.xz);if(r>Gp[i].w||abs(d.y)>9.)continue;float e=smoothstep(Gp[i].w,Gp[i].w*.8,r);float k=Gc[i].w;vec3 w=d;
   if(k<.5){float f=fbm(vec3(w.xz*.9,w.y*.9));float q=smoothstep(.2,.55,f+e*.8-.45)*e;add+=mix(vec3(0),vec3(.72,.86,1.)*(.25+length(alb))-c,q*.8);add+=Gc[i].rgb*pow(ridge(vec3(w.xz*.45,3.)),13.)*q*.9;}
   else if(k<1.5){float a=atan(d.z,d.x);float j=fbm(vec3(w.xz*.33,1.))*1.5;float arm=abs(fract((a+j*.55)/TAU*11.)-.5)/11.*TAU*r;float cr=smoothstep(.55,.05,arm-.25*(1.-r/Gp[i].w))+pow(ridge(vec3(w.xz*.22,7.)),16.);cr*=.12+.88*max(0.,n.y);add+=Gc[i].rgb*cr*e*1.5-c*cr*e*.5;}
   else{vec2 q=d.xz/Gp[i].w;float s=line(r/Gp[i].w-.95,.012)+line(r/Gp[i].w-.86,.008)+line(r/Gp[i].w-.5,.008)+line(poly(rot(T*.01)*q,3.,.43),.012)+line(poly(rot(T*.01+3.14159)*q,3.,.43),.012);s+=step(.5,fract(atan(q.y,q.x)/TAU*40.+T*.01))*line(r/Gp[i].w-.905,.02)*.8;add+=Gc[i].rgb*s*(.35+.65*max(0.,n.y));}}
  for(int i=0;i<Wn;i++){float r=length(p-Wp[i].xyz);float d=r-Wp[i].w;float w=Wc[i].w;float f=exp(-d*d/(w*w)*3.)+.35*smoothstep(-w*5.,0.,d)*step(d,0.);add+=Wc[i].rgb*f*(.25+alb);}
  for(int i=0;i<Zn;i++){vec3 d=p-Zp[i].xyz;if(abs(d.y)>3.5)continue;float R=Zp[i].w,r=length(d.xz);if(r>R*1.05)continue;float q=Zc[i].w;
   float s=line(r/R-.97,.045)*1.3+line(r/R-q,.05)+.20*step(r,R*q)+.10*step(r,R);s+=line(fract((d.x+d.z)*.7+T*.02)-.5,.1)*.12*step(r,R);add+=Zc[i].rgb*s*(.4+.6*max(0.,n.y))*(1.+q);}
  c=1.-(1.-clamp(c,0.,1.))*(1.-tone(add));
 }else{c=mix(c,vec3(dot(c,vec3(.3,.59,.11)))*vec3(.86,.94,1.06),Desat);c*=1.-Dark*.9;}
 vec4 f=texture(Fx,u);
 O=vec4(1.-(1.-clamp(c*(1.-clamp(f.a,0.,1.)),0.,1.))*(1.-tone(f.rgb)),1.);}
