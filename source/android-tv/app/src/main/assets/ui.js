'use strict';
const $=s=>document.querySelector(s);
const esc=s=>String(s??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const paths={search:'<circle cx="10" cy="10" r="6.5"/><path d="m15 15 5 5"/>',home:'<path d="m3 10 9-7 9 7v10h-6v-6H9v6H3z"/>',shows:'<rect x="3" y="5" width="18" height="14" rx="2"/><path d="m9 2 3 3 3-3m-6 11 5-3-5-3z"/>',movies:'<rect x="3" y="4" width="18" height="16" rx="2"/><path d="M7 4v16M17 4v16M3 9h4m10 0h4M3 15h4m10 0h4"/>',live:'<rect x="3" y="6" width="18" height="14" rx="2"/><path d="m8 2 4 4 4-4m-6 9 5 3-5 3z"/>',list:'<path d="M5 3h14v19l-7-5-7 5zM9 8h6m-3-3v6"/>',settings:'<circle cx="12" cy="12" r="8"/><circle cx="12" cy="12" r="3"/><path d="M12 1v3m0 16v3M1 12h3m16 0h3"/>',help:'<circle cx="12" cy="12" r="9"/><path d="M9 9a3 3 0 1 1 5 2l-2 1v2m0 2v1"/>'};
const icon=id=>`<svg viewBox="0 0 24 24" aria-hidden="true">${paths[id]||paths.home}</svg>`;
function heading(title,description='',actions=''){return `<div class="page-heading"><div><h1>${esc(title)}</h1>${description?`<p>${esc(description)}</p>`:''}</div>${actions?`<div class="actions">${actions}</div>`:''}</div>`;}
function empty(title,description){return `<div class="empty"><div class="empty-icon">＋</div><h2>${esc(title)}</h2><p>${esc(description)}</p></div>`;}
let modalReturn,modalCancel,toastTimer;
function record(stage,outcome,code){if(window.TV)TV.record(stage,outcome,code);}
function render(){}
function toast(text){clearTimeout(toastTimer);$('#toast').textContent=text;$('#toast').classList.add('visible');toastTimer=setTimeout(()=>$('#toast').classList.remove('visible'),7000);}
function closeModal(cancel=true){if(!$('#overlay').children.length)return;const f=modalReturn,c=modalCancel;$('#overlay').innerHTML='';modalReturn=null;modalCancel=null;if(cancel)c?.();f?.focus({preventScroll:true});}
function showModal(title,body,actions='',wide=false,onCancel=null){closeModal(false);modalReturn=document.activeElement;modalCancel=onCancel;$('#overlay').innerHTML=`<div class="modal-shade"><section class="modal ${wide?'wide':''}" role="dialog" aria-modal="true" aria-labelledby="dialog-title"><button class="modal-close" data-action="close" aria-label="Close dialog">×</button><div class="eyebrow">SMOOTH PARAMOUNT</div><h2 id="dialog-title">${esc(title)}</h2>${body.startsWith('<')?body:`<p>${esc(body)}</p>`}<div class="actions">${actions||'<button class="btn primary" data-action="close">Done</button>'}</div></section></div>`;requestAnimationFrame(()=>($('.modal .actions button:not(:disabled)')||$('.modal button'))?.focus());}
window.nativeNotice=code=>{const messages={NO_BROWSER:'No browser is installed. Use paramountplus.com on another device.',EXPORT_COMPLETE:'Complete diagnostic report saved.',REPORT_COPIED:'Diagnostic report copied.',EXPORT_CANCELED:'Report export canceled.',EXPORT_FAILED:'Report export failed. Try a different document destination.',REPORT_WRITE_FAILED:'Diagnostics could not be saved. See Android logcat.',NO_DOCUMENT_PICKER:'No document picker is installed. Use Copy report in the report viewer.'};toast(messages[code]||'The action failed. Open the diagnostic report.');};
document.addEventListener('click',e=>{if(e.target.closest('[data-action="close"]'))closeModal(true);});
function focusable(){return Array.from(($('.modal')||document).querySelectorAll('button:not(:disabled),input:not(:disabled),select:not(:disabled),a[href]')).filter(el=>{const r=el.getBoundingClientRect();return r.width>0&&r.height>0;});}
document.addEventListener('keydown',e=>{
 if(e.key==='Escape'||e.key==='BrowserBack'){e.preventDefault();window.tvBack?.();return;}
 if(e.key==='Tab'&&$('.modal')){const all=focusable(),i=all.indexOf(document.activeElement);e.preventDefault();all[(i+(e.shiftKey?-1:1)+all.length)%all.length]?.focus();return;}
 if((e.key==='Enter'||e.key===' ')&&document.activeElement?.tagName==='BUTTON'){e.preventDefault();document.activeElement.click();return;}
 if(!['ArrowUp','ArrowDown','ArrowLeft','ArrowRight'].includes(e.key))return;
 const active=document.activeElement;if(active?.tagName==='SELECT')return;if(active?.tagName==='INPUT'&&['ArrowLeft','ArrowRight'].includes(e.key))return;
 e.preventDefault();const r=active?.getBoundingClientRect(),all=focusable();if(!r){all[0]?.focus();return;}const x=r.x+r.width/2,y=r.y+r.height/2,dx=e.key==='ArrowLeft'?-1:e.key==='ArrowRight'?1:0,dy=e.key==='ArrowUp'?-1:e.key==='ArrowDown'?1:0;
 const next=all.filter(el=>el!==active).map(el=>{const b=el.getBoundingClientRect(),cx=b.x+b.width/2,cy=b.y+b.height/2,along=dx?(cx-x)*dx:(cy-y)*dy,across=dx?Math.abs(cy-y):Math.abs(cx-x);return{el,along,across};}).filter(c=>c.along>3).map(c=>({...c,score:c.along+c.across*3})).sort((a,b)=>a.score-b.score)[0];if(next){next.el.focus({preventScroll:true});next.el.scrollIntoView({block:'nearest',inline:'nearest'});}
});
window.addEventListener('error',()=>record('javascript','failure','UNHANDLED_JAVASCRIPT_ERROR'));
window.addEventListener('unhandledrejection',()=>record('javascript','failure','UNHANDLED_PROMISE_REJECTION'));
record('interface','success','NATIVE_SERVICE_INTERFACE_READY');
