const fs=require('fs'),vm=require('vm'),assert=require('node:assert/strict'),path=require('path');
const src=fs.readFileSync(path.join(__dirname,'..','app','src','main','assets','app.js'),'utf8');
const products=[{id:1,name:'Camiseta Rock',category:'Camiseta',photo:'data:image/jpeg;base64,example',archived:0},{id:2,name:'Camiseta Punk',category:'Camiseta',archived:0},{id:3,name:'Anel',category:'Anel',archived:0},{id:4,name:'Esgotada',category:'Camiseta',archived:0},{id:5,name:'Antiga',category:'Camiseta',archived:1}];
const variants=[{id:11,product_id:1,size:'M',qty:3},{id:12,product_id:1,size:'P',qty:2},{id:13,product_id:1,size:'G',qty:0},{id:21,product_id:2,size:'GG',qty:1},{id:31,product_id:3,size:'18',qty:4},{id:41,product_id:4,size:'M',qty:0},{id:51,product_id:5,size:'P',qty:4}];
const data={products,variants,sales:[],items:[],movements:[]},ids={},elem=id=>ids[id]??(ids[id]={innerHTML:'',textContent:'',hidden:true});
const sent=[];const ctx={document:{getElementById:elem,querySelectorAll(){return[]}},window:{addEventListener(){},scrollTo(){}},Android:{state(){return JSON.stringify(data)},shareCatalogImages(x){sent.push(JSON.parse(x))}},setTimeout(){},clearTimeout(){},console};vm.createContext(ctx);vm.runInContext(src,ctx);const run=x=>vm.runInContext(x,ctx);const json=x=>JSON.parse(run('JSON.stringify('+x+')'));
run("load();page='products';render()");assert.match(elem('view').innerHTML,/Compartilhar camisetas/);
assert.deepEqual(json('shareProducts().map(p=>p.id)'),[2,1]);run('openSharePicker()');assert.match(elem('overlay').innerHTML,/Camiseta Rock/);assert.doesNotMatch(elem('overlay').innerHTML,/Esgotada|Antiga|Anel/);
run('toggleShareProduct(1)');assert.deepEqual(json('selectedShareItems()[0].sizes'),['P','M']);run('toggleShareSize(1,12)');assert.deepEqual(json('selectedShareItems()[0].sizes'),['M']);run('toggleShareSize(1,13)');assert.deepEqual(json('selectedShareItems()[0].sizes'),['M'],'não inclui tamanho esgotado');
run("shareSize='GG';selectVisibleShare()");assert.deepEqual(json('selectedShareItems().map(p=>p.sizes)'),[['M'],['GG']]);run("shareSearch='Punk';filteredShareProducts()");assert.deepEqual(json('filteredShareProducts().map(p=>p.id)'),[2]);assert.equal(run('shareSelection.size'),2,'seleção persiste entre filtros');
run("shareImages=['data:image/jpeg;base64,test','data:image/jpeg;base64,test2'];shareCatalogImage()");assert.deepEqual(sent,[['data:image/jpeg;base64,test','data:image/jpeg;base64,test2']]);
run('clearShareSelection()');assert.equal(run('shareSelection.size'),0);run("shareSearch='';shareSize='P';toggleShareProduct(1)");assert.deepEqual(json('selectedShareItems()[0].sizes'),['P']);
data.variants[1].qty=0;run('load();reconcileShareSelection()');assert.equal(run('shareSelection.size'),0,'remove tamanhos que ficaram indisponíveis');
console.log('OK: seleção de camisetas, filtros, tamanhos disponíveis e compartilhamento.');

(async()=>{
  const calls=[];ctx.recordShareItem=items=>{calls.push(JSON.parse(JSON.stringify(items)));return 'data:image/jpeg;base64,'+items[0].id};
  run('buildShareImage=async items=>recordShareItem(items)');
  const images=await run("buildShareImages([{id:1,name:'Rock',sizes:['M']},{id:2,name:'Punk',sizes:['GG']}])");
  assert.deepEqual(Array.from(images),['data:image/jpeg;base64,1','data:image/jpeg;base64,2']);
  assert.deepEqual(calls,[[{id:1,name:'Rock',sizes:['M']}],[{id:2,name:'Punk',sizes:['GG']}]]);
  console.log('OK: geração e envio de um JPEG separado por camiseta, sem colagem.');
})().catch(err=>{console.error(err);process.exitCode=1});
