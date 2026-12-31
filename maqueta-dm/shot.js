const {chromium}=require('playwright');(async()=>{const b=await chromium.launch();
for(const [v,w,h,n] of [['1',1600,900,'1-ordenador-principal'],['2',1600,900,'2-ordenador-paneles'],['3',1280,800,'3-tableta-horizontal'],['v',800,1280,'4-tableta-vertical'],['cat',1600,900,'5-paneles']]){if(process.argv[2]&&!process.argv.slice(2).includes(v))continue;
const p=await b.newPage({viewport:{width:w,height:h},deviceScaleFactor:2});p.on('pageerror',e=>console.log(v,e.message));await p.goto('file://'+__dirname+'/dm.html?v='+v);await p.waitForFunction(()=>document.title=='ok');await p.waitForTimeout(300);
console.log(v,await p.evaluate(()=>[...document.querySelectorAll('.panel,.card,.rail,header,main')].filter(e=>e.scrollHeight>e.clientHeight+3||e.scrollWidth>e.clientWidth+3).map(e=>e.className+e.tagName+' '+(e.scrollHeight-e.clientHeight)+' '+(e.scrollWidth-e.clientWidth)+e.innerText.slice(0,20)).join('|')));
await p.screenshot({path:n+'.png',fullPage:v=='cat'})}await b.close()})()
