import anime from '../vendor/anime/anime.es.js';
const stories=document.querySelector('#widgets');
const articles=[...stories.querySelectorAll('article')];
const steps=[...document.querySelectorAll('.track button')];
const product=document.querySelector('.product');
const still=matchMedia('(prefers-reduced-motion:reduce), (max-height:540px)');
const clamp=n=>Math.min(1,Math.max(0,n));
if(!still.matches) anime({targets:'.intro>* , .product',opacity:[0,1],translateY:[22,0],duration:850,delay:anime.stagger(85),easing:'easeOutCubic',complete:()=>product.style.removeProperty('transform')});
let frame;
const opening=document.querySelector('.opening');
const hero=opening.querySelector('.hero');
const film=product.querySelector('video');
let target=0;

// Only one decode in flight. A completed seek picks up the newest scroll position.
function seek(){
 if(film.readyState<1 || film.seeking || still.matches || film.error) return;
 if(Math.abs(film.currentTime-target)>.001) film.currentTime=target;
}
function configure(){
 if(!still.matches && !film.src && film.canPlayType('video/mp4; codecs="avc1.42E01E"')){
  film.src=film.dataset.src;
 }
 opening.classList.toggle('scrub',!still.matches && film.readyState>=2 && !film.error);
 schedule();
}
function scrub(){
 if(!opening.classList.contains('scrub')){
  product.style.setProperty('--film',0);
  return;
 }
 const rect=opening.getBoundingClientRect();
 const offset=Math.min(0,innerHeight-hero.offsetHeight);
 hero.style.top=offset+'px';
 const progress=clamp((offset-rect.top)/Math.max(1,rect.height-hero.offsetHeight));
 target=progress*6;
 product.style.setProperty('--film',clamp(progress*15));
 seek();
}
film.addEventListener('loadeddata',configure);
film.addEventListener('error',configure);
film.addEventListener('seeked',seek);
still.addEventListener('change',configure);

function update(){
 frame=null;
 const rect=stories.getBoundingClientRect();
 const span=rect.height-stories.firstElementChild.offsetHeight;
 const position=still.matches?0:clamp(-rect.top/span)*2;
 scrub();
 articles.forEach((article,i)=>{
  const distance=i-position;
  const active=still.matches || i===Math.round(position);
  article.inert=!active;
  article.style.opacity=still.matches?1:clamp((1-Math.abs(distance))*1.45);
  article.style.setProperty('--drift',(still.matches?0:distance*innerHeight*.68)+'px');
  steps[i].setAttribute('aria-current',String(active));
 });
}
steps.forEach((button,i)=>button.onclick=()=>{
 const rect=stories.getBoundingClientRect();
 scrollTo({top:scrollY+rect.top+i*(rect.height-stories.firstElementChild.offsetHeight)/2,behavior:'smooth'});
});
function schedule(){frame??=requestAnimationFrame(update)}
addEventListener('scroll',schedule,{passive:true});
addEventListener('resize',schedule);
configure();
update();
