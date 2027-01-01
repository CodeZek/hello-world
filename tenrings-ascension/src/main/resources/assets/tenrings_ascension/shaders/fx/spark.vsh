in vec3 Pos;in vec3 Nrm;in vec2 UV;
uniform mat4 VP,M;uniform int Kind;uniform vec4 P;uniform float T,Pr,Seed,Size,Ratio;
out vec2 uv;out float mixer;out float fade;
const float TAU=6.2831853;
float hh(float n){return fract(sin(n*91.7+Seed*17.3)*43758.5453);}
// P = straal, hoogte, snelheid, extra
vec3 path(float t,out float a){
 float s0=Pos.x,s1=Pos.y,s2=Pos.z,s3=Nrm.x;float an=s0*TAU;
 if(Kind==0){ // explosie
  float sp=.35+.65*s2;float el=s1*1.35-.12;vec3 d=vec3(cos(an)*cos(el),sin(el),sin(an)*cos(el));float q=1.-exp(-3.2*t);
  a=smoothstep(1.,.35,t*(.7+.6*s3))*step(.0001,t);return d*P.x*sp*q*1.05+vec3(0.,-P.y*t*t,0.);}
 if(Kind==1){ // instroom met werveling
  float k=fract(s2+T*P.z*(.6+.8*s3));float r=P.x*pow(1.-k,1.4);float el=acos(2.*s1-1.);float g=an+k*3.5;a=smoothstep(0.,.2,k)*smoothstep(1.,.9,k);
  return vec3(cos(g)*sin(el),cos(el)*P.w,sin(g)*sin(el))*r;}
 if(Kind==2){ // wervelwind
  float k=fract(s2+T*P.z*(.5+s3));float r=mix(P.w,P.x,pow(k,1.3))*(.8+.4*s1);float g=an+T*P.z*(26.-12.*k)+k*6.;a=smoothstep(0.,.1,k)*smoothstep(1.,.8,k);
  return vec3(cos(g)*r,k*P.y,sin(g)*r);}
 if(Kind==3){ // opstijgende vonken
  float k=fract(s2+T*P.z*(.5+s3));float r=P.x*sqrt(s1);a=smoothstep(0.,.1,k)*smoothstep(1.,.5,k);
  return vec3(cos(an)*r+sin(k*9.+s3*9.)*.35,k*P.y,sin(an)*r+cos(k*8.+s0*9.)*.35);}
 if(Kind==4){ // regen van strepen
  float k=fract(s2+T*P.z*(.7+.6*s3));float r=P.x*sqrt(s1);a=smoothstep(0.,.1,k);return vec3(cos(an)*r,(1.-k)*P.y,sin(an)*r);}
 if(Kind==5){ // vlakke kring
  float q=1.-exp(-3.*t);a=smoothstep(1.,.3,t)*step(.0001,t);float r=P.x*q*(.65+.45*s2);return vec3(cos(an)*r,P.y*s1*s1*4.*q*(1.-t)+.15,sin(an)*r);}
 // 6: stroom langs Y met schroefbeweging
 float k=fract(s2+T*P.z*(.6+.8*s3));float r=P.x*(.5+.7*s1);float g=an+k*P.w;a=smoothstep(0.,.05,k)*smoothstep(1.,.85,k);return vec3(cos(g)*r,k*P.y,sin(g)*r);}
void main(){
 float a,b;vec3 p=path(Pr,a),q=path(Pr,b);
 if(Kind==0||Kind==5)q=path(max(0.,Pr-.035),b);else{/* spoor: korte stap terug in de tijd */}
 vec4 w=M*vec4(p,1.);vec4 c=VP*w;vec4 d=VP*(M*vec4(q,1.));
 if(Kind!=0&&Kind!=5){ // richting uit een numerieke stap
  float s=Pos.z;vec3 e=p;if(Kind==4)e.y+=P.y*.09;else if(Kind==3)e.y-=P.y*.025;else if(Kind==6)e.y-=P.y*.05;
  else{float g=Kind==2?.16:.10;float cs=cos(g),sn=sin(g);e=vec3(p.x*cs+p.z*sn,p.y-(Kind==2?.1:0.),-p.x*sn+p.z*cs);if(Kind==1)e*=1.06;}
  d=VP*(M*vec4(e,1.));}
 float sz=Size*(.45+1.1*Nrm.y)*(Nrm.z>.94?2.2:1.);
 if(c.w<.05||d.w<.05){gl_Position=vec4(2.,2.,2.,1.);uv=vec2(0);mixer=0.;fade=0.;return;}
 vec2 sc=c.xy/c.w,sd=d.xy/d.w;vec2 dir=(sc-sd)*vec2(Ratio,1.);float L=length(dir);dir=L<1e-5?vec2(0,1):dir/L;vec2 per=vec2(-dir.y,dir.x);
 float width=clamp(sz/c.w,.0016,.016);
 vec2 o=UV.y>.5?sc*vec2(Ratio,1.)+dir*width:sd*vec2(Ratio,1.)-dir*width;o+=per*(UV.x*2.-1.)*width;
 float z=UV.y>.5?c.z/c.w:d.z/d.w;gl_Position=vec4(o/vec2(Ratio,1.),z,1.);uv=UV*2.-1.;mixer=Nrm.z;fade=a*min(1.,sz/c.w/.0016);}
