in vec2 uv;out vec4 O;
// stap 2: bewegingsvervaging, kleurschifting, gloed, tint, flits en filmbalken
uniform sampler2D Lit,Bloom;uniform float T,Chroma,Vig,Bars,BloomAmt;uniform vec4 Flash,Tint;uniform vec3 Radial;
// zwak licht blijft onveranderd, fel licht rolt zacht af en behoudt zijn kleur
vec3 tone(vec3 g){float L=max(g.r,max(g.g,g.b));if(L<1e-4)return g;float k=L<.6?L:.6+.4*(1.-exp(-(L-.6)*1.5));return mix(g/L,vec3(1),smoothstep(1.6,7.,L)*.8)*k;}
void main(){
 vec3 c=texture(Lit,uv).rgb;
 if(Radial.z>0.||Chroma>0.){vec2 d=uv-(Radial.z>0.?Radial.xy:vec2(.5));vec3 s=vec3(0);float j=h2(uv*913.+T);
  for(int i=0;i<12;i++){float k=(float(i)+j)/12.;vec2 o=d*k*Radial.z,e=d*Chroma*.5;s+=vec3(texture(Lit,uv-o-e).r,texture(Lit,uv-o).g,texture(Lit,uv-o+e).b);}
  c=mix(c,s/12.,clamp(Radial.z*12.+Chroma*60.,0.,1.));}
 c=1.-(1.-clamp(c,0.,1.))*(1.-tone(texture(Bloom,uv).rgb*BloomAmt));
 c=mix(c,c*Tint.rgb,Tint.a);
 c=mix(c,Flash.rgb,Flash.a);
 c=clamp(c,0.,1.);
 vec2 v=uv-.5;c*=1.-Vig*smoothstep(.25,.85,length(v*vec2(1.1,1.)));
 if(Bars>0.)c*=step(Bars,uv.y)*step(uv.y,1.-Bars);
 O=vec4(c,1.);}
