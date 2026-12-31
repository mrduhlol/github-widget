import anime from '../vendor/anime/anime.es.js';

// Both renderers use the same back-to-front orthographic mesh.
function renderer(canvas){
 const gl=canvas.getContext('webgl',{alpha:true,antialias:true});
 if(!gl){
  const ctx=canvas.getContext('2d');
  ctx.scale(canvas.width/960,canvas.height/660);
  return {
   begin(){ctx.clearRect(0,0,960,660)},
   face(points,color){
    ctx.fillStyle='rgb('+color.join(',')+')';
    ctx.beginPath();
    for(const [x,y] of points) ctx.lineTo(x,y);
    ctx.fill();
   },
   end(){}
  };
 }
 const program=gl.createProgram();
 function shader(type,source){
  const part=gl.createShader(type);
  gl.shaderSource(part,source);
  gl.compileShader(part);
  gl.attachShader(program,part);
 }
 shader(gl.VERTEX_SHADER,'attribute vec2 pos; attribute vec3 rgb; varying vec3 c; void main(){c=rgb/255.;gl_Position=vec4(pos.x/480.-1.,1.-pos.y/330.,0.,1.);}');
 shader(gl.FRAGMENT_SHADER,'precision mediump float; varying vec3 c; void main(){gl_FragColor=vec4(c,1.);}');
 gl.linkProgram(program);
 gl.useProgram(program);
 gl.bindBuffer(gl.ARRAY_BUFFER,gl.createBuffer());
 for(const [name,size,offset] of [['pos',2,0],['rgb',3,8]]){
  const attr=gl.getAttribLocation(program,name);
  gl.enableVertexAttribArray(attr);
  gl.vertexAttribPointer(attr,size,gl.FLOAT,false,20,offset);
 }
 const vertices=new Float32Array(364*3*6*5);
 let cursor;
 return {
  begin(){cursor=0;gl.clear(gl.COLOR_BUFFER_BIT)},
  face(points,color){
   for(const i of [0,1,2,0,2,3]){
    vertices[cursor++]=points[i][0];
    vertices[cursor++]=points[i][1];
    for(const channel of color) vertices[cursor++]=channel;
   }
  },
  end(){
   gl.bufferData(gl.ARRAY_BUFFER,vertices,gl.DYNAMIC_DRAW);
   gl.drawArrays(gl.TRIANGLES,0,cursor/5);
  }
 };
}

export function mount(days){
 const canvas=document.querySelector('#terrain');
 const widget=document.querySelector('figure img');
 const hero=document.querySelector('.hero');
 const reduced=matchMedia('(prefers-reduced-motion: reduce)');
 const scale=canvas.clientWidth>500?1.25:1;
 canvas.width=960*scale;
 canvas.height=660*scale;
 const mesh=renderer(canvas);
 if(!reduced.matches) anime({targets:'.release,h1 span,.intro p,.actions,.intro small',opacity:[.35,1],translateY:[16,0],duration:650,delay:anime.stagger(70),easing:'easeOutCubic'});
 function paint(time){
  const rect=hero.getBoundingClientRect();
  const progress=reduced.matches?0:Math.min(1,Math.max(0,-rect.top/(rect.height*.66)));
  const tilt=1-progress;
  widget.style.transform='translateY('+progress*5+'%) rotate('+(-6*tilt)+'deg)';
  mesh.begin();
  for(let w=51;w>=0;w--) for(let r=0;r<7;r++){
   const day=days[w*7+r];
   const energy=Math.min(1,Math.log1p(day.count)/4);
   const wave=(1+Math.sin(w*.34+r*.53-time*.0015))*.5;
   const h=3+tilt*(14+wave*35+energy*110);
   const dx=16+tilt*-1;
   const dy=6*tilt;
   const skew=17*tilt;
   const x=65+w*dx+(r-3)*skew+33*tilt;
   const y=377+(26-w)*dy+(r-3)*16;
   const a=[x,y-h],b=[x+dx*.9,y-h-dy*.9];
   const c=[b[0]+skew*.9,b[1]+14],d=[x+skew*.9,y-h+14];
   const light=day.count ? [35+energy*94,181+energy*74,104+energy*86] : [28+wave*17,53+wave*50,43+wave*30];
   const lower=([x,y])=>[x,y+h];
   mesh.face([a,d,lower(d),lower(a)],light.map(v=>v*.32));
   mesh.face([d,c,lower(c),lower(d)],light.map(v=>v*.58));
   mesh.face([a,b,c,d],light);
  }
  mesh.end();
 }
 let frame,last=-100;
 function tick(t){
  frame=null;
  if(t-last>=32 || reduced.matches){
   paint(reduced.matches?0:t);
   last=t;
  }
  if(!reduced.matches && hero.getBoundingClientRect().bottom>0) schedule();
 }
 function schedule(){frame??=requestAnimationFrame(tick)}
 reduced.addEventListener('change',schedule);
 addEventListener('scroll',schedule,{passive:true});
 addEventListener('resize',schedule);
 schedule();
}
