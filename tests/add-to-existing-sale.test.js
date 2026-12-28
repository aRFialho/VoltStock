const fs=require('fs'),vm=require('vm'),assert=require('node:assert/strict'),path=require('path');
const src=fs.readFileSync(path.join(__dirname,'..','app','src','main','assets','app.js'),'utf8');
const ids={},elem=id=>ids[id]??(ids[id]={innerHTML:'',textContent:'',value:'',hidden:false,disabled:false,classList:{toggle(){}},focus(){}});
const data={products:[
 {id:1,name:'Camiseta original',category:'Camiseta',price:80,cost:30,archived:0},
 {id:2,name:'Camiseta Motörhead',category:'Camiseta',sku:'ROCK-02',price:100,cost:40,archived:0},
 {id:3,name:'Anel Caveira',category:'Anel',price:30,cost:10,archived:0},
 {id:4,name:'Produto esgotado',category:'Camiseta',price:10,cost:5,archived:0},
 {id:5,name:'Fora de linha',category:'Camiseta',price:10,cost:5,archived:1}],
 variants:[{id:11,product_id:1,size:'M',qty:0},{id:21,product_id:2,size:'P',qty:1},{id:22,product_id:2,size:'GG',qty:2},{id:31,product_id:3,size:'18',qty:1},{id:41,product_id:4,size:'P',qty:0},{id:51,product_id:5,size:'P',qty:4}],
 sales:[{id:7,customer_name:'Ana',created_at:'2026-12-25 12:00:00',payment:'Pix',discount:5,surcharge:0,fee:3,total:75,cost:30,profit:42,cancelled:0,notes:'venda original'},{id:8,customer_name:'Cliente cancelado',cancelled:1}],
 items:[{sale_id:7,variant_id:11,product_name:'Camiseta original',size:'M',qty:1,unit_price:80,unit_cost:30}],movements:[]};
const edits=[],newSales=[];
const ctx={document:{getElementById:elem,querySelectorAll(){return[]}},window:{addEventListener(){},scrollTo(){}},Android:{state(){return JSON.stringify(data)},editSale(id,json){edits.push({id,...JSON.parse(json)})},sale(json){newSales.push(JSON.parse(json))}},confirm(){return true},console,setTimeout(){},clearTimeout(){}};
vm.createContext(ctx);vm.runInContext(src,ctx);const run=x=>vm.runInContext(x,ctx);
const list=x=>Array.from(run(x));
run("load();page='history';render();saleDetail(7)");
assert.match(elem('overlay').innerHTML,/beginSaleEditAndAdd\(7\)/);
run('beginSaleEditAndAdd(7)');
assert.equal(run('editingSaleId'),7);assert.equal(run('cartUnits()'),1);assert.match(elem('view').innerHTML,/id="addAnotherItem"/);assert.match(elem('view').innerHTML,/Adicionar outro produto/);
assert.match(elem('overlay').innerHTML,/Camiseta Motörhead/);assert.match(elem('overlay').innerHTML,/Anel Caveira/);assert.doesNotMatch(elem('overlay').innerHTML,/Produto esgotado|Fora de linha|Camiseta original/);
run("saleSearch='filtro antigo';saleSize='M';addItemSearch='motorhead';renderAddItemList()");
assert.deepEqual(list('filteredAddItems().map(p=>p.id)'),[2]);
run("addItemSize='GG';renderAddItemList();openSellPicker(2,'edit-add')");
assert.equal(run('pickVariantId'),22);assert.match(elem('overlay').innerHTML,/Adicionar à venda existente/);assert.doesNotMatch(elem('overlay').innerHTML,/picker-photo[^>]*>[^<]*P disp/);
run("adjustPicker(1);adjustPicker(5);setPickerPrice('95')");assert.equal(run('pickQty'),2);assert.equal(run('pickPrice'),95);
run('addPickedToCart(true)');
assert.equal(run('editingSaleId'),7);assert.equal(run('cartUnits()'),3);assert.equal(run('remaining(22)'),0);assert.equal(run('cartCost()'),110);assert.equal(run('netValue()'),265);assert.equal(edits.length,0);
assert.match(elem('view').innerHTML,/Novo item/);assert.match(elem('view').innerHTML,/Camiseta original/);assert.match(elem('view').innerHTML,/Camiseta Motörhead/);
assert.match(elem('overlay').innerHTML,/Adicionar outro produto/);
run("addItemSearch='';changeAddItemCategory('Anel');openSellPicker(3,'edit-add');addPickedToCart()");
assert.equal(run('cartUnits()'),4);assert.equal(run('netValue()'),295);assert.equal(run('profitValue()'),172);
run('reviewSale()');assert.match(elem('overlay').innerHTML,/Camiseta original/);assert.match(elem('overlay').innerHTML,/Camiseta Motörhead/);assert.match(elem('overlay').innerHTML,/Anel Caveira/);
run('confirmSaleNow()');
assert.deepEqual(edits[0],{id:7,lines:[{variant_id:11,qty:1,price:80},{variant_id:22,qty:2,price:95},{variant_id:31,qty:1,price:30}],customer_name:'Ana',discount:5,surcharge:0,fee:3,payment:'Pix',notes:'venda original'});
assert.equal(newSales.length,0);assert.equal(data.variants.find(v=>v.id===22).qty,2,'estoque não é baixado antes do armazenamento');
run("nativeEvent('error','Simulação de erro')");
assert.equal(run('editingSaleId'),7);assert.equal(run('cartUnits()'),4);
run("confirmSaleNow();nativeEvent('updated',null)");
assert.equal(run('editingSaleId'),0);assert.equal(run('page'),'history');
run('beginSaleEditAndAdd(8)');assert.equal(run('editingSaleId'),0);
console.log('OK: inclusão de camiseta diferente e acessório na mesma venda, filtros independentes, preço e quantidade, limite de estoque e confirmação sem nova venda.');
