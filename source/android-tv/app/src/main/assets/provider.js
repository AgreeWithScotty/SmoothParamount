/* Native service UI. No credentials, activation codes, cookies or media URLs enter this renderer. */
'use strict';
if(window.TV){
 const service={authenticated:false,profiles:[],name:'',data:null,screen:'home',stack:[],pending:false,last:null,items:new Map(),selected:null};
 const pbtn=(label,action,arg='',cls='')=>`<button class="btn ${cls}" data-action="p-${action}" data-arg="${esc(arg)}">${label}</button>`;
 const art=(id)=>'provider-image/'+encodeURIComponent(id);
 function takeFocus(key){requestAnimationFrame(()=>{const el=key?document.querySelector(`[data-p-focus="${CSS.escape(key)}"]`):null;(el||$('.main .btn,.main .provider-card,.welcome .btn'))?.focus({preventScroll:true});});}
 function card(item){service.items.set(item.id,item);let kind=item.kind==='show'?'SERIES':item.type==='movie'?'MOVIE':item.kind==='season'?'SEASON':item.kind==='video'?(item.type==='episode'?'EPISODE':'PROGRAM'):item.kind==='live'?'LIVE TV':'COLLECTION';return `<button class="provider-card ${item.image?'with-art':'without-art'}" data-action="p-open" data-arg="${esc(item.id)}" data-p-focus="${esc(item.id)}" aria-label="${esc(item.title)}"><div class="provider-card-art">${item.image?`<img src="${art(item.id)}" alt="" loading="lazy">`:`<span class="provider-symbol">${item.kind==='season'?'≡':item.kind==='live'?'◉':'＋'}</span>`}<span class="card-kicker">${kind}</span></div><strong>${esc(item.title)}</strong>${item.episode?`<small>S${item.season} E${item.episode}</small>`:''}${item.count?`<small>${esc(item.count)} episodes</small>`:''}${item.position_ms?`<small>Continue from ${Math.floor(item.position_ms/60000)} min</small>`:''}</button>`;}
 function rail(){const links=[['search','Search'],['home','Home'],['shows','Shows'],['movies','Movies'],['live','Live TV'],['library','My List'],['history','Continue Watching']];return `<aside class="rail"><div class="wordmark">Paramount<sup>+</sup></div><nav class="nav">${links.map(([id,label])=>`<button class="nav-btn ${service.screen===id?'active':''}" data-action="p-nav" data-arg="${id}">${icon(id==='library'?'list':id==='history'?'shows':id)}<span>${label}</span></button>`).join('')}</nav><div class="rail-bottom"><button class="nav-btn" data-action="p-profiles"><span class="profile-dot">${esc((service.name||'P')[0])}</span>${esc(service.name||'Profiles')}</button><button class="nav-btn" data-action="p-settings">${icon('settings')}Settings</button><button class="nav-btn" data-action="p-signout">${icon('help')}Sign out</button></div></aside>`;}
 function landing(){return `<section class="welcome"><div class="welcome-inner"><div class="wordmark">Paramount<sup>+</sup></div><div class="eyebrow">SMOOTH PARAMOUNT · ANDROID TV · US</div><h1>A mountain<br>of entertainment.</h1><p>Sign in to your Paramount+ account to browse your profiles, explore the current catalog and watch on this TV.</p><div class="actions">${pbtn('Sign in','signin','','primary')}${pbtn('Help & diagnostics','help','','subtle')}</div><small>Independent account-holder app. A Paramount+ subscription and supported device are required. Native Android Widevine protects playback.</small></div></section>`;}
 function documentBody(){if(service.screen==='search'&&!service.data)return `${heading('What are you looking for?','Search Paramount+’s current catalog.')}<div class="actions" style="align-items:stretch"><input class="input" id="provider-search" type="search" maxlength="150" aria-label="Search Paramount+" placeholder="Shows, movies…" style="flex:1">${pbtn('Search','search','','primary')}</div>`;
  const doc=service.data||{title:'For You',items:[]};let title=doc.title||'Paramount+';let buttons='';
  if(doc.play){buttons=pbtn('▶ Watch now','play',doc.play,'primary')+pbtn('Resume','resume',doc.play,'subtle')+pbtn('＋ My List','bookmark',doc.play,'subtle');}
  else if(service.selected?.kind==='show')buttons=pbtn('＋ My List','bookmark',service.selected.id,'subtle');
  return `${heading(title,doc.description||'',buttons)}${doc.local_only?'<div class="note">Saved for this account profile on this device. My List is local; viewing progress comes from actual playback and attempts to sync with Paramount+.</div>':''}${service.screen==='home'?'<div class="screen-label">COLLECTIONS FROM YOUR PARAMOUNT+ HOME</div>':''}${service.screen==='search'?`<div class="actions" style="margin-bottom:2rem"><input id="provider-search" class="input" type="search" aria-label="Search Paramount+" maxlength="150" placeholder="Search again…" style="flex:1">${pbtn('Search','search','','subtle')}</div>`:''}${doc.items?.length?`<div class="provider-grid">${doc.items.map(card).join('')}</div>`:doc.play?'<div class="note">Watch uses the selected programme’s provider-returned playback session. Resume uses its real saved service position.</div>':empty(service.screen==='search'?'No results':'Nothing here yet',service.screen==='history'?'Start watching a programme to build a real viewing history.':service.screen==='library'?'Save a show or movie to keep it here.':'The service returned no items for this selection.')}${doc.next?`<div class="actions" style="margin-top:2rem">${pbtn('More titles','more',doc.next,'subtle')}</div>`:''}`;
 }
 function draw(key){if(!service.authenticated){$('#app').innerHTML=landing();takeFocus();return;}$('#app').innerHTML=`<div class="app-shell">${rail()}<main class="main"><header class="topbar"><span class="eyebrow">SMOOTH PARAMOUNT</span><span class="preview-tag">United States · Account connected</span></header><div class="page">${documentBody()}${service.pending?'<div class="provider-pending" role="status"><span class="spinner"></span><span>Connecting to Paramount+…</span></div>':''}</div></main></div>`;takeFocus(key);}
 render=function(){draw();};
 window.tvBack=function(){if($('#overlay').children.length){closeModal(true);return;}if(service.pending){TV.cancelProvider();service.pending=false;draw();return;}if(service.stack.length){const p=service.stack.pop();service.screen=p.screen;service.data=p.data;service.selected=p.selected;draw(p.focus);requestAnimationFrame(()=>{if($('.main'))$('.main').scrollTop=p.scroll;});return;}if(service.authenticated&&service.screen!=='home'){request('home','',false);return;}};
 function remember(){service.stack.push({screen:service.screen,data:service.data,selected:service.selected,scroll:$('.main')?.scrollTop||0,focus:document.activeElement?.dataset.pFocus});}
 function request(action,arg='',push=true){closeModal(false);if(push&&service.authenticated)remember();if(['home','shows','movies','live','library','history','search'].includes(action))service.screen=action;if(action==='open')service.selected=service.items.get(arg)||service.selected;if(action!=='play'&&action!=='resume')service.pending=true;service.last={action,arg};draw();TV.provider(action,arg);}
 window.providerResult=function(result){
  if(result.type==='error'){service.pending=false;draw();const status=result.http_status?' (HTTP '+result.http_status+')':'';showModal('Paramount+ request failed',`The ${result.operation?.replaceAll('_',' ')||'service'} request could not complete${status}. ${result.code||'REQUEST_FAILED'}. The diagnostic report contains the stage and redacted request details.`,pbtn('Try again','retry','','primary')+pbtn('Sign in','signin','','subtle')+pbtn('Diagnostic report','report','','subtle'));return;}
  if(['signin','restore','logout','profile','profiles'].includes(result.type)){
   if(result.authenticated){service.authenticated=true;service.profiles=result.profiles||[];service.name=result.profile_name||'Profile';if(result.type==='profiles'){profilePicker();return;}service.stack=[];service.data=null;service.selected=null;request('home','',false);}
   else{service.authenticated=false;service.data=null;service.stack=[];service.items.clear();service.pending=false;draw();}return;
  }
  if(result.type==='bookmark'){toast(result.saved?'Saved to this profile’s local My List.':'Removed from this profile’s local My List.');service.pending=false;draw();return;}
  if(result.type==='progress'){return;}
  service.pending=false;if(result.items)for(const item of result.items)service.items.set(item.id,item);service.data=result;draw();
 };
 function profilePicker(){showModal('Who’s watching?',`<div class="modal-options">${service.profiles.map(p=>pbtn(esc(p.name)+(p.active?' · Current':''),'profile',p.id,'subtle')).join('')}</div>`,pbtn('Done','close','','primary'));}
 function help(){showModal('Smooth Paramount',`<p>Sign in with your own account using a TV activation code or the in-app email/password form. Recovery, billing and subscription changes remain with Paramount+.</p><p>For any failure, save the complete diagnostic report. It excludes account credentials, activation codes, cookies and tokens.</p>`,pbtn('Sign in','signin','','primary')+pbtn('Diagnostic report','report','','subtle')+pbtn('Account recovery','recovery','','subtle')+pbtn('Help Center','officialhelp','','subtle'));}
 document.addEventListener('click',e=>{const el=e.target.closest('[data-action]');if(!el?.dataset.action.startsWith('p-'))return;const action=el.dataset.action.substring(2),arg=el.dataset.arg||'';switch(action){
  case'signin':closeModal(false);TV.signIn();break;
  case'nav':if(arg==='search'){remember();service.screen='search';service.data=null;draw();requestAnimationFrame(()=>$('#provider-search')?.focus());}else request(arg);break;
  case'open':request('open',arg);break;
  case'more':request('open',arg);break;
  case'play':case'resume':request(action,arg,false);break;
  case'bookmark':request('bookmark',arg,false);break;
  case'search':{const q=$('#provider-search')?.value.trim();if(q)request('search',q);break;}
  case'profiles':TV.provider('profiles','');break;
  case'profile':service.stack=[];service.items.clear();request('profile',arg,false);break;
  case'signout':showModal('Sign out?','This removes the encrypted account session, local saved list and local history from this app.',pbtn('Sign out','confirm-signout','','primary')+pbtn('Cancel','close','','subtle'));break;
  case'confirm-signout':request('logout','',false);break;
  case'retry':if(service.last)request(service.last.action,service.last.arg,false);else{closeModal();TV.signIn();}break;
  case'settings':showModal('Settings',`<p>Use the native player’s settings for its available audio and subtitle tracks. Your profile and plan determine available content and playback rights.</p><p>Build 0.2.0 · United States · Android TV<br>Account session encrypted with Android Keystore.<br>No external app is used for playback.</p>`,pbtn('Diagnostic report','report','','primary')+pbtn('Account & subscription','account','','subtle')+pbtn('Help','help','','subtle'));break;
  case'report':TV.exportReport();break;
  case'account':TV.open('account');break;
  case'help':help();break;
  case'recovery':TV.open('recovery');break;
  case'officialhelp':TV.open('help');break;
  case'close':closeModal(true);break;
 }});
 document.addEventListener('keydown',e=>{if(e.target.id==='provider-search'&&e.key==='Enter'){e.preventDefault();const q=e.target.value.trim();if(q)request('search',q);}});
 draw();
}else{
 $('#app').innerHTML='<section class="welcome"><div class="welcome-inner"><div class="wordmark">Paramount<sup>+</sup></div><h1>Smooth Paramount</h1><p>Install the Android TV app to sign in and use native Android Widevine playback. This browser view has no account or player connection.</p></div></section>';
}
