import {DEFAULT_DESIGN, PALETTES, renderShareImage, renderWidget, parseContributions, stats as computeStats} from './widget.js';
import './studio.js';
const $ = selector => document.querySelector(selector);
const DEFAULT_USER = 'mrduhlol';
const screens = [
 ['editor-CLASSIC','Contribution editor'],['Content','Content settings'],['Fine-tune','Fine-tune'],
 ['editor-STREAK','Streak editor'],['editor-WEEKLY_GOAL_WEEK','Weekly goal editor'],
 ['editor-PROFILE','Profile editor'],['stats','Activity journal']
];
const path = id => 'assets/v327/' + id + '.webp';
let index = 0;
function step(delta) {
 index = (index + delta + screens.length) % screens.length;
 const [id,title] = screens[index];
 $('#screen').src = path(id);
 $('#screen').alt = title;
 $('#caption').textContent = title;
}
$('#back').onclick = () => step(-1);
$('#next').onclick = () => step(1);
const modal = $('dialog');
function enlarge(image) {
 $('dialog img').src = image.src;
 $('dialog img').alt = image.alt;
 modal.showModal();
}
modal.onclick = () => modal.close();
$('#zoom').onclick = () => enlarge($('#screen'));

const groups = {
 Featured: {STREAK:'Streak',CLASSIC:'Contributions',WEEKLY_GOAL_WEEK:'Weekly goal'},
 Contributions: {CLASSIC:'Classic',GRAPH:'Graph only',NUMBERS:'Numbers'},
 'Weekly goals': {WEEKLY_GOAL:'Arc',WEEKLY_GOAL_METER:'Meter',WEEKLY_GOAL_WEEK:'Week',WEEKLY_GOAL_ASCENT:'Ascent'},
 'Streak & profile': {STREAK:'Streak',PROFILE:'Profile card'},
 'Pull requests': {PR_INBOX:'PR inbox',REVIEW_NEXT:'Up next',REVIEW_QUEUE:'Review queue'}
};
function selectButton(button) {
 for(const sibling of button.parentElement.children) sibling.setAttribute('aria-pressed',sibling===button);
}
for(const [group,items] of Object.entries(groups)){
 const tab = document.createElement('button');
 tab.textContent = group;
 $('#filters').append(tab);
 tab.onclick = () => {
  selectButton(tab);
  $('#gallery').replaceChildren();
  $('#gallery').classList.toggle('featured',group==='Featured');
  for(const [id,title] of Object.entries(items)){
   const button=document.createElement('button');
   const img=new Image();
   img.src=path(id);
   img.alt=title+' widget';
   button.append(img,title);
   button.onclick=()=>enlarge(img);
   $('#gallery').append(button);
  }
 };
}
$('#filters button').click();

let data;
const design={...DEFAULT_DESIGN};
function draw(){
 if(data) renderWidget($('#live'),design,data,344,172,true);
}
$('select').onchange=e=>{design.layout=e.target.value;draw()};
for(const palette of PALETTES.slice(0,5)){
 const button=document.createElement('button');
 button.style.background=palette.accent;
 button.setAttribute('aria-label',palette.name);
 button.onclick=()=>{selectButton(button);design.paletteId=palette.id;draw()};
 $('#colors').append(button);
}
$('#colors button').click();
$('form').onsubmit=async event=>{
 event.preventDefault();
 $('form button').disabled=true;
 try {
  const result=await fetchUserData($('input').value);
  if(result){data=result;draw();$("#save").disabled=false}
 } catch { $('#sync-state').textContent='Unable to load contributions. Please try again.' }
 finally { $('form button').disabled=false }
};
async function initSample(){
 const [contrib,profile,avatar]=await Promise.all([
  getJson('assets/data/mrduhlol-contributions.json'),
  getJson('assets/data/mrduhlol-profile.json'),
  loadImage('assets/data/mrduhlol-avatar.png')
 ]);
 if(data || $('form button').disabled) return;
 const contributions=parseContributions(contrib,DEFAULT_USER);
 data={username:DEFAULT_USER,profile,avatar:avatar || makeInitialsAvatar(DEFAULT_USER),contributions,stats:computeStats(contributions)};
 draw();
 $('#save').disabled=false;
 $('#sync-state').textContent='Bundled sample · @mrduhlol';
}
initSample().catch(()=>{if(!data) $('#sync-state').textContent='Sample unavailable. Enter a username.'});
async function getJson(url, timeout = 5500) {
  const ctrl = new AbortController();
  const id = setTimeout(() => ctrl.abort(), timeout);
  try {
    const res = await fetch(url, { signal: ctrl.signal });
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    return await res.json();
  } finally {
    clearTimeout(id);
  }
}

function loadImage(src, cors = false) {
  return new Promise((resolve) => {
    const img = new Image();
    if (cors) img.crossOrigin = "anonymous";
    img.onload = () => resolve(img);
    img.onerror = () => resolve(null);
    img.src = src;
  });
}

function makeInitialsAvatar(login) {
  const c = document.createElement("canvas");
  c.width = 96; c.height = 96;
  const ctx = c.getContext("2d");
  ctx.fillStyle = "#141922";
  ctx.fillRect(0, 0, 96, 96);
  ctx.fillStyle = "#39D353";
  ctx.font = "700 40px 'Space Grotesk', sans-serif";
  ctx.textAlign = "center";
  ctx.textBaseline = "middle";
  ctx.fillText((login || "GH").slice(0, 2).toUpperCase(), 48, 50);
  return c;
}

async function fetchUserData(username) {
  const key = `ghw-cache-${username.toLowerCase()}`;
  const syncEl = $("#sync-state");
  syncEl.textContent = `Fetching @${username}...`;

  let contrib = null;
  let profile = null;
  let live = false;

  try {
    const cached = sessionStorage.getItem(key);
    if (cached) {
      const parsed = JSON.parse(cached);
      contrib = parsed.contrib;
      profile = parsed.profile;
    }
  } catch {}

  if (!contrib) {
    try {
      const [cRes, pRes] = await Promise.all([
        getJson(`https://github-contributions-api.jogruber.de/v4/${encodeURIComponent(username)}?y=last`),
        getJson(`https://api.github.com/users/${encodeURIComponent(username)}`).catch(() => ({ login: username, name: username })),
      ]);
      if (!cRes.contributions?.length) throw Error("No contributions returned");
      contrib = cRes;
      live = true;
      profile = pRes;
      try { sessionStorage.setItem(key, JSON.stringify({ contrib, profile })); } catch {}
    } catch {
      syncEl.textContent = `Could not load @${username}. Previous preview unchanged.`;
      return null;
    }
  }

  let avatar = null;
  if (username.toLowerCase() === DEFAULT_USER) {
    avatar = await loadImage("assets/data/mrduhlol-avatar.png");
  } else if (profile?.avatar_url) {
    avatar = await loadImage(profile.avatar_url, true);
  }
  if (!avatar) avatar = makeInitialsAvatar(username);

  const contributions = parseContributions(contrib, username);
  const computed = computeStats(contributions);
  const resolved = {
    live,
    username,
    contributions,
    stats: computed,
    profile: {
      login: profile?.login || username,
      name: profile?.name || profile?.login || username,
      avatarUrl: username.toLowerCase() === DEFAULT_USER ? "assets/data/mrduhlol-avatar.png" : (profile?.avatar_url || ""),
    },
    avatar,
  };
  syncEl.textContent = live ? `Public activity · @${resolved.profile.login}` : `Session cache · @${resolved.profile.login}`;
  return resolved;
}



$('#save').onclick=()=>{
 const canvas=document.createElement('canvas');
 renderShareImage(canvas,design,data);
 const link=document.createElement('a');
 link.download=data.username+'-activity.png';
 link.href=canvas.toDataURL();
 link.click();
};


document.querySelectorAll('.pair button').forEach(button=>button.onclick=()=>enlarge(button.firstChild));
