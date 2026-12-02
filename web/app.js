const COLORS=[{name:"Vermelha",hex:"#ff5b65"},{name:"Azul",hex:"#4c9cff"},{name:"Verde",hex:"#55e69a"},{name:"Amarela",hex:"#ffd65a"},{name:"Roxa",hex:"#b58aff"},{name:"Laranja",hex:"#ff9b4a"}];
const KEY="marble-race-ai-results-v1";let results=[];
try{results=JSON.parse(localStorage.getItem(KEY)||"[]");if(!Array.isArray(results))results=[];}catch{results=[];}
const $=id=>document.getElementById(id);
function save(){localStorage.setItem(KEY,JSON.stringify(results));render();}
function render(){
 $("raceCount").textContent=results.length;$("emptyState").classList.toggle("hidden",results.length>0);
 $("history").innerHTML=results.slice(-12).reverse().map(r=>{const c=COLORS.find(x=>x.name===r.color);return '<li><b style="color:'+(c?.hex||"#fff")+'">'+r.color+'</b> <span style="color:#81988a">· '+new Date(r.time).toLocaleString("pt-BR")+'</span></li>';}).join("");
 const counts=Object.fromEntries(COLORS.map(c=>[c.name,results.filter(r=>r.color===c.name).length]));
 $("frequencies").innerHTML=COLORS.map(c=>{const n=counts[c.name],p=results.length?n/results.length*100:0;return '<div><div class="freq-head"><span>'+c.name+'</span><span>'+n+' · '+p.toFixed(1)+'%</span></div><div class="bar"><span style="--c:'+c.hex+';width:'+p+'%"></span></div></div>';}).join("");
 const enough=results.length>=20;const ranked=COLORS.map(c=>({...c,count:counts[c.name],rate:results.length?counts[c.name]/results.length:0})).sort((a,b)=>b.rate-a.rate);
 const top=enough?ranked.filter(x=>x.rate>=.20).slice(0,2):[];$("signalCount").textContent=top.length;
 $("signalText").textContent=!enough?"Ainda não há dados suficientes. Registre pelo menos 20 resultados para liberar uma análise inicial.":top.length?"Cores mais frequentes no histórico — não representam probabilidade garantida da próxima corrida.":"Nenhuma cor atingiu o filtro mínimo de frequência de 20%. Nenhuma entrada sugerida.";
 $("signals").innerHTML=top.map(c=>'<div class="signal"><b style="color:'+c.hex+'">'+c.name+'</b><span>'+c.count+' de '+results.length+' ('+(c.rate*100).toFixed(1)+'%)</span></div>').join("");
}
$("resultForm").addEventListener("submit",e=>{e.preventDefault();const color=$("winner").value;if(!COLORS.some(c=>c.name===color))return;results.push({color,time:new Date().toISOString()});$("winner").value="";save();});render();
const firebaseConfig={apiKey:"AIzaSyDE6bIefh1XLSuxJaq6wO-QNY9ZrW6by8A",authDomain:"marble-race-ai.firebaseapp.com",databaseURL:"https://marble-race-ai-default-rtdb.firebaseio.com",projectId:"marble-race-ai",appId:"1:1080661657405:web:marbleraceaiweb"};
function connection(message,badge){$("firebaseStatus").textContent=message;$("connectionBadge").innerHTML="<i></i> "+badge;}
function escapeHtml(v){return String(v).replace(/[&<>"\']/g,c=>({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","\'":"&#39;"}[c]));}
function showDeviceEvents(snapshot){
 const entries=[];snapshot.forEach(child=>entries.push({id:child.key,...(child.val()||{})}));
 entries.sort((a,b)=>String(b.capturedAt||"").localeCompare(String(a.capturedAt||"")));
 $("deviceHistory").innerHTML=entries.slice(0,12).map(ev=>{const t=ev.capturedAt?new Date(ev.capturedAt).toLocaleString("pt-BR"):"horário indisponível";return "<li><b>"+escapeHtml(ev.color||"Cor desconhecida")+"</b> <span style=\"color:#81988a\">· "+t+" · "+escapeHtml(ev.deviceId||"Android")+"</span></li>";}).join("");
 $("readerLast").textContent=entries.length?"Último evento: "+(entries[0].color||"cor desconhecida")+" — "+(entries[0].capturedAt?new Date(entries[0].capturedAt).toLocaleString("pt-BR"):"horário indisponível")+". Total recebido: "+entries.length:"Conectado ao Firebase, mas ainda não chegou nenhum evento do leitor.";
}
if(typeof firebase==="undefined"){connection("Biblioteca Firebase não carregou","ERRO FIREBASE");}
else{try{if(!firebase.apps.length)firebase.initializeApp(firebaseConfig);firebase.auth().signInAnonymously().then(()=>{connection("Autenticado · ouvindo eventos","FIREBASE CONECTADO");firebase.database().ref("marbleRaceAI/events").limitToLast(100).on("value",showDeviceEvents,error=>{console.error(error);connection("Sem permissão: "+error.code,"ERRO DE PERMISSÃO");$("readerLast").textContent="O Firebase bloqueou a leitura. É necessário ajustar as regras do banco de dados.";});}).catch(error=>{console.error(error);connection("Falha no login: "+error.code,"ERRO DE LOGIN");$("readerLast").textContent="Ative o login anônimo no Firebase Authentication.";});}catch(error){console.error(error);connection("Erro ao iniciar Firebase","ERRO FIREBASE");}}