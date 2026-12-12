import assert from 'node:assert/strict';
import {spawn} from 'node:child_process';
import {mkdtempSync,readFileSync,rmSync} from 'node:fs';
import os from 'node:os';
import path from 'node:path';

const origin=process.env.SAGAB_REVIEW_URL || 'http://127.0.0.1:8088';
assert.ok(['http://127.0.0.1:8088','http://127.0.0.1:18088','http://127.0.0.1:5173'].includes(origin));
const {tokens,ids}=JSON.parse(readFileSync('/tmp/sagab3-review-state.json','utf8'));
const profile=mkdtempSync(path.join(os.tmpdir(),'sagab3-browser-'));
const args=['--headless=new','--disable-gpu','--disable-dev-shm-usage','--disable-background-networking','--no-first-run','--remote-debugging-address=127.0.0.1','--remote-debugging-port=0',`--user-data-dir=${profile}`,'about:blank'];
if(process.env.SAGAB_CHROMIUM_NO_SANDBOX==='1')args.unshift('--no-sandbox');
const browser=spawn(process.env.SAGAB_CHROMIUM_BIN||'chromium',args,{stdio:['ignore','ignore','pipe']});
const pause=ms=>new Promise(r=>setTimeout(r,ms));
const endpoint=await new Promise((resolve,reject)=>{
 let output='';const timeout=setTimeout(()=>reject(Error('Chromium no inició')),15000);
 browser.once('error',reject);browser.stderr.on('data',chunk=>{output+=chunk;const found=output.match(/DevTools listening on (ws:\/\/\S+)/);if(found){clearTimeout(timeout);resolve(found[1]);}});
});
class CDP{
 constructor(url){this.ws=new WebSocket(url);this.pending=new Map();this.next=1;this.errors=[];
 this.ws.onmessage=event=>{const data=JSON.parse(event.data);if(data.method==='Runtime.exceptionThrown')this.errors.push(data.params.exceptionDetails.text);
 if(data.id){const p=this.pending.get(data.id);if(p){this.pending.delete(data.id);clearTimeout(p.timeout);data.error?p.reject(Error(data.error.message)):p.resolve(data.result);}}};}
 async open(){await new Promise((r,j)=>{this.ws.onopen=r;this.ws.onerror=j;});}
 send(method,params={}){const id=this.next++;return new Promise((resolve,reject)=>{const timeout=setTimeout(()=>{this.pending.delete(id);reject(Error(`CDP timeout: ${method}`));},20000);this.pending.set(id,{resolve,reject,timeout});this.ws.send(JSON.stringify({id,method,params}));});}
 async eval(expression){const r=await this.send('Runtime.evaluate',{expression,awaitPromise:true,returnByValue:true});if(r.exceptionDetails)throw Error(r.exceptionDetails.text);return r.result.value;}
}
let cdp;
try{
 const port=new URL(endpoint).port;
 const targets=await (await fetch(`http://127.0.0.1:${port}/json/list`)).json();
 cdp=new CDP(targets.find(t=>t.type==='page').webSocketDebuggerUrl);await cdp.open();
 await cdp.send('Page.enable');await cdp.send('Runtime.enable');await cdp.send('Network.enable');
 const wait=async(expression,label)=>{for(let i=0;i<80;i++){if(await cdp.eval(expression))return;await pause(200);}throw Error(`No se cumplió: ${label}; ${await cdp.eval('JSON.stringify({url:location.pathname,titulos:Array.from(document.querySelectorAll("h1,h2,[role=alert]")).map(e=>e.textContent)})')}`);};
 const text=word=>`document.body.innerText.includes(${JSON.stringify(word)})`;
 const click=async(label,scope='document')=>{
   const expression=`(()=>{const root=${scope};if(!root)return false;const e=Array.from(root.querySelectorAll('button')).find(b=>b.textContent.trim()===${JSON.stringify(label)});return Boolean(e&&!e.disabled);})()`;
   await wait(expression,`botón habilitado: ${label}`);
   await cdp.eval(`Array.from((${scope}).querySelectorAll('button')).find(b=>b.textContent.trim()===${JSON.stringify(label)}).click()`);
 };
 const fill=async(selector,value)=>{assert.ok(await cdp.eval(`(()=>{const e=document.querySelector(${JSON.stringify(selector)});if(!e)return false;Object.getOwnPropertyDescriptor(Object.getPrototypeOf(e),'value').set.call(e,${JSON.stringify(value)});e.dispatchEvent(new Event('input',{bubbles:true}));e.dispatchEvent(new Event('change',{bubbles:true}));return true;})()`),`Campo ${selector}`);};
 let scriptId;
 const login=async(account,route)=>{
   if(scriptId)await cdp.send('Page.removeScriptToEvaluateOnNewDocument',{identifier:scriptId});
   await cdp.send('Page.navigate',{url:'about:blank'});
   scriptId=(await cdp.send('Page.addScriptToEvaluateOnNewDocument',{source:`if(sessionStorage.getItem('sagab_token')!==${JSON.stringify(tokens[account])})sessionStorage.clear();sessionStorage.setItem('sagab_token',${JSON.stringify(tokens[account])});window.__sagabReviewAccount=${JSON.stringify(account)};`})).identifier;
   await cdp.send('Page.navigate',{url:origin+'/#'+route});
   await wait(`window.__sagabReviewAccount===${JSON.stringify(account)} && document.readyState === "complete"`,'sesión preparada');
 };
 await login('ci_teacher','/evaluaciones');await wait(text('Nueva evaluación'),'listado docente');
 await click('Plantilla en papel');
 await wait("document.querySelector('iframe')?.contentDocument?.body?.innerText.includes('Pregunta 3')", 'hoja manuscrita A4');
 await wait("Array.from(document.querySelectorAll('button')).some(b => b.textContent.trim() === 'Imprimir' && !b.disabled)", 'impresión lista');
 await cdp.send('Input.dispatchKeyEvent',{type:'keyDown',key:'Escape',code:'Escape'});
 await wait('!document.querySelector("[role=dialog]")','cierre de la hoja impresa');
 await click('Nueva evaluación');await wait(text('Añadir pregunta'),'constructor');
 const title=`CI Navegador ${Date.now()}`;
 await fill('input[maxlength="150"]',title);await click('Añadir pregunta');
 await wait(text('Pregunta 1'),'pregunta creada');
 const opening=new Date(Date.now()-60000);const closing=new Date(Date.now()+3600000);
 const local=d=>new Date(d.getTime()-d.getTimezoneOffset()*60000).toISOString().slice(0,16);
 await fill('input[type="datetime-local"]',local(opening));
 await cdp.eval(`(()=>{const e=document.querySelectorAll('input[type="datetime-local"]')[1];Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value').set.call(e,${JSON.stringify(local(closing))});e.dispatchEvent(new Event('input',{bubbles:true}));})()`);
 await wait(text('Todos los cambios guardados'),'autoguardado docente');
 await click('Vista previa');await wait('!!document.querySelector("[role=dialog]")','vista previa');
 assert.ok(await cdp.eval('document.querySelector("[role=dialog]").contains(document.activeElement)'),'foco inicial del modal');
 await cdp.send('Input.dispatchKeyEvent',{type:'keyDown',key:'Tab',code:'Tab',modifiers:8});
 assert.ok(await cdp.eval('document.querySelector("[role=dialog]").contains(document.activeElement)'),'foco atrapado');
 await cdp.send('Input.dispatchKeyEvent',{type:'keyDown',key:'Escape',code:'Escape'});
 await wait('!document.querySelector("[role=dialog]")','cierre Escape');
 await click('Publicar o programar');await click('Confirmar publicación');await wait(text('Evaluación publicada ·'),'publicación docente');
 console.log('OK navegador: constructor, guardado automático, vista previa, teclado y publicación');
 const api=async(route,token,method='GET',body)=>{
   const response=await fetch(origin+route,{method,headers:{Authorization:`Bearer ${token}`,'Content-Type':'application/json'},body:body===undefined?undefined:JSON.stringify(body)});
   assert.equal(response.status,200,`${method} ${route}`);return response.json();
 };
 const list=await api(`/api/evaluaciones/asignacion/${ids.asignacion}`,tokens.ci_teacher);const evaluation=list.find(e=>e.titulo===title);assert.ok(evaluation);
 await login('ci_student','/evaluaciones');await wait(text(title),'portal estudiante');
 const article=`Array.from(document.querySelectorAll('article')).find(a=>a.textContent.includes(${JSON.stringify(title)}))`;
 await click('Ver instrucciones',article);await click('Comenzar intento');await wait(text('Entregar evaluación'),'intento activo');
 await cdp.send('Emulation.setDeviceMetricsOverride',{width:390,height:844,deviceScaleFactor:1,mobile:true});
 assert.ok(await cdp.eval('document.documentElement.scrollWidth <= window.innerWidth + 1'),'intento sin desborde horizontal móvil');
 await cdp.eval('document.querySelector("input[type=radio][value=a]").click()');await wait(text('Todas las respuestas guardadas'),'respuestas persistidas');
 let summaries=await api(`/api/evaluaciones/estudiante/${ids.estudiante}`,tokens.ci_student);
 const attemptId=summaries.find(e=>e.idEvaluacion===evaluation.idEvaluacion).idIntentoActivo;
 const before=await api(`/api/evaluaciones/intentos/${attemptId}`,tokens.ci_student);
 await cdp.send('Network.emulateNetworkConditions',{offline:true,latency:0,downloadThroughput:0,uploadThroughput:0});
 await cdp.eval('document.querySelector("input[type=radio][value=b]").click()');await wait(text('Guardado pendiente'),'estado sin conexión');
 await cdp.send('Network.emulateNetworkConditions',{offline:false,latency:0,downloadThroughput:-1,uploadThroughput:-1});
 await wait(text('Todas las respuestas guardadas'),'reintento al reconectar');
 await cdp.send('Page.reload');await wait(text(title),'recarga portal');await click('Continuar intento',article);await wait(text('Entregar evaluación'),'recuperación');
 assert.ok(await cdp.eval('document.querySelector("input[type=radio][value=b]").checked'),'respuesta recuperada');
 const after=await api(`/api/evaluaciones/intentos/${attemptId}`,tokens.ci_student);assert.equal(after.venceEn,before.venceEn,'el reloj no se reinicia');
 await cdp.eval('document.querySelector("input[type=radio][value=a]").click()');await wait(text('Todas las respuestas guardadas'),'corrección guardada');
 await click('Entregar evaluación');await wait('!!document.querySelector("[role=dialog]")','confirmación de entrega');
 await click('Confirmar entrega');await wait(text('10.00'),'nota oficial');
 assert.equal((await api(`/api/evaluaciones/intentos/${attemptId}`,tokens.ci_student)).notaOficial,10);
 console.log('OK navegador: móvil, pérdida de conexión, reintento, recarga, mismo plazo y nota oficial');
 await cdp.send('Emulation.clearDeviceMetricsOverride');await login('ci_admin','/financial');
 await wait(text('Estado de Cuenta'),'finanzas administrador');
 assert.equal(await cdp.eval(`Array.from(document.querySelectorAll('nav button,aside button')).some(a=>a.textContent.trim()==='Evaluaciones')`),false,'ADMIN no recibe autoría de evaluaciones');
 await wait(text('Tendencias y comparación'),'panel financiero');
 await wait(text('Comparación por año lectivo'),'reporte financiero real');
 await wait(text('Automatizaciones financieras'),'estado de trabajos');
 assert.equal(await cdp.eval('document.querySelectorAll("[role=alert]").length'),0,'finanzas sin errores visibles');
 console.log('OK navegador: navegación administrativa, tendencias reales, trabajos y ausencia de autoría de evaluaciones');
 assert.deepEqual(cdp.errors,[],'sin excepciones JavaScript');
 console.log('ACEPTACIÓN DE NAVEGADOR CORRECTA');
}finally{
 if(cdp)cdp.ws.close();browser.kill();await pause(300);rmSync(profile,{recursive:true,force:true});
}
