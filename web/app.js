const COLORS=[{name:"Vermelha",hex:"#ff5b65"},{name:"Azul",hex:"#4c9cff"},{name:"Verde",hex:"#55e69a"},{name:"Amarela",hex:"#ffd65a"},{name:"Branca",hex:"#f1f4f2"},{name:"Preta",hex:"#89938e"}];
const KEY="marble-race-ai-results-v1";let results=[];
try{results=JSON.parse(localStorage.getItem(KEY)||"[]");if(!Array.isArray(results))results=[];}catch{results=[];}
const $=id=>document.getElementById(id);
function save(){localStorage.setItem(KEY,JSON.stringify(results));render();}
function pct(n){return (n*100).toFixed(1)+"%";}
function render(){
 $("raceCount").textContent=results.length;$("emptyState").classList.toggle("hidden",results.length>0);
 $("history").innerHTML=results.slice(-12).reverse().map(r=>{const c=COLORS.find(x=>x.name===r.color);return '<li><b style="color:'+(c?.hex||"#fff")+'">'+r.color+'</b> <span style="color:#81988a">· '+new Date(r.time).toLocaleString("pt-BR")+'</span></li>';}).join("");
 const counts=Object.fromEntries(COLORS.map(c=>[c.name,results.filter(r=>r.color===c.name).length]));
 $("frequencies").innerHTML=COLORS.map(c=>{const n=counts[c.name],p=results.length?n/results.length*100:0;return '<div><div class="freq-head"><span>'+c.name+'</span><span>'+n+' · '+p.toFixed(1)+'%</span></div><div class="bar"><span style="--c:'+c.hex+';width:'+p+'%"></span></div></div>';}).join("");
 $("signalCount").textContent=results.length>=30?3:0;renderAI();
}
function renderAI(){
 const box=$("aiRanking"),note=$("aiExplanation"),sample=$("aiSample");
 if(!results.length){box.innerHTML="";note.textContent="Registre resultados reais para a IA começar a aprender.";sample.textContent="0 rodadas analisadas";return;}
 const valid=results.filter(r=>COLORS.some(c=>c.name===r.color)),recent=valid.slice(-50),last=valid[valid.length-1]?.color,total=valid.length;
 const globalCounts=Object.fromEntries(COLORS.map(c=>[c.name,valid.filter(r=>r.color===c.name).length]));
 const recentCounts=Object.fromEntries(COLORS.map(c=>[c.name,recent.filter(r=>r.color===c.name).length]));
 const transitions=Object.fromEntries(COLORS.map(c=>[c.name,0]));let transitionTotal=0;
 for(let i=1;i<valid.length;i++){if(valid[i-1].color===last){transitions[valid[i].color]++;transitionTotal++;}}
 const prior=1;
 const scores=COLORS.map(c=>{const global=(globalCounts[c.name]+prior)/(total+prior*6),recentRate=(recentCounts[c.name]+prior)/(recent.length+prior*6),trans=(transitions[c.name]+prior)/(transitionTotal+prior*6);return {...c,score:global*.55+recentRate*.30+trans*.15,global,recent:recentRate};}).sort((a,b)=>b.score-a.score);
 const spread=scores[0].score-scores[2].score;
 sample.textContent=total+" rodadas reais analisadas · janela recente: "+recent.length;
 box.innerHTML=scores.map((c,i)=>'<div class="ai-row"><div class="ai-rank">#'+(i+1)+'</div><div class="ai-color"><b style="color:'+c.hex+'">'+c.name+'</b><small>Histórico '+pct(c.global)+' · Recente '+pct(c.recent)+'</small></div><div class="ai-score">'+pct(c.score)+'</div></div>').join("");
 note.textContent=total<30?"Análise preliminar: ainda há poucos dados. Com 30 ou mais resultados, a comparação fica mais estável.":"Modelo combina frequência geral (55%), últimas 50 rodadas (30%) e transições após a última cor (15%). "+(spread<.025?"Os sinais estão muito próximos; nenhuma cor está claramente destacada.":"A primeira posição tem a maior pontuação estatística, não é uma previsão garantida.")+" Última cor registrada: "+last+".";
}
$("resultForm").addEventListener("submit",e=>{e.preventDefault();const color=$("winner").value;if(!COLORS.some(c=>c.name===color))return;results.push({color,time:new Date().toISOString()});$("winner").value="";save();});render();
const firebaseConfig={apiKey:"AIzaSyDE6bIefh1XLSuxJaq6wO-QNY9ZrW6by8A",authDomain:"marble-race-ai.firebaseapp.com",databaseURL:"https://marble-race-ai-default-rtdb.firebaseio.com",projectId:"marble-race-ai"};
function connection(message,badge){$("firebaseStatus").textContent=message;$("connectionBadge").innerHTML="<i></i> "+badge;}
function escapeHtml(v){return String(v).replace(/[&<>"']/g,c=>({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c]));}
function showDeviceEvents(snapshot){
 const entries=[];snapshot.forEach(child=>entries.push({id:child.key,...(child.val()||{})}));
 entries.sort((a,b)=>String(b.capturedAt||"").localeCompare(String(a.capturedAt||"")));
 $("eventCount").textContent=entries.length;
 $("deviceHistory").innerHTML=entries.slice(0,12).map(ev=>{const t=ev.capturedAt?new Date(ev.capturedAt).toLocaleString("pt-BR"):"horário indisponível",cells=Array.isArray(ev.cells)?ev.cells.length:0;return "<li><b>"+escapeHtml(ev.type||"Evento")+"</b> <span style=\"color:#81988a\">· "+t+" · "+cells+" células · "+escapeHtml(ev.deviceId||"Android")+"</span></li>";}).join("");
 $("readerLast").textContent=entries.length?"Última captura: "+(entries[0].capturedAt?new Date(entries[0].capturedAt).toLocaleString("pt-BR"):"horário indisponível")+". Capturas recebidas: "+entries.length+". As capturas de grade ainda não são tratadas como resultados vencedores.":"Conectado ao Firebase, mas ainda não chegou nenhuma captura do leitor.";
}
if(typeof firebase==="undefined"){connection("Biblioteca Firebase não carregou","ERRO FIREBASE");}
else{try{if(!firebase.apps.length)firebase.initializeApp(firebaseConfig);firebase.auth().signInAnonymously().then(()=>{connection("Autenticado · ouvindo eventos","FIREBASE CONECTADO");firebase.database().ref("marbleRaceAI/events").limitToLast(500).on("value",showDeviceEvents,error=>{console.error(error);connection("Sem permissão: "+error.code,"ERRO DE PERMISSÃO");$("readerLast").textContent="O Firebase bloqueou a leitura. É necessário ajustar as regras do banco de dados.";});}).catch(error=>{console.error(error);connection("Falha no login: "+error.code,"ERRO DE LOGIN");$("readerLast").textContent="Ative o login anônimo no Firebase Authentication.";});}catch(error){console.error(error);connection("Erro ao iniciar Firebase","ERRO FIREBASE");}}
