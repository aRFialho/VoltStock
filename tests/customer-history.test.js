const fs=require('fs'),vm=require('vm'),assert=require('node:assert/strict'),path=require('path');
const src=fs.readFileSync(path.join(__dirname,'..','app','src','main','assets','app.js'),'utf8');
const ids={},elem=id=>ids[id]??(ids[id]={innerHTML:'',value:'',textContent:'',disabled:false,hidden:false,focus(){},className:'',classList:{toggle(){}}});
const data={
 products:[{id:1,name:'Camiseta Motörhead',category:'Camiseta',price:80,cost:30,archived:0,sku:'ROCK-01'},{id:2,name:'Black Sabbath',category:'Camiseta',price:60,cost:20,archived:0},{id:3,name:'Anel',category:'Anel',price:30,cost:10,archived:0}],
 variants:[{id:11,product_id:1,size:'M',qty:2},{id:12,product_id:1,size:'G',qty:2},{id:21,product_id:2,size:'G',qty:3},{id:31,product_id:3,size:'18',qty:3}],
 sales:[
  {id:4,customer_name:'João Silva',created_at:'2026-12-27 12:00:00',payment:'Pix',discount:10,fee:0,surcharge:0,total:130,cost:50,profit:80,cancelled:0},
  {id:3,customer_name:'Maria Silva',created_at:'2026-12-26 12:00:00',payment:'Dinheiro',discount:0,fee:0,surcharge:5,total:85,cost:30,profit:55,cancelled:0},
  {id:2,customer_name:'João Pereira',created_at:'2026-12-25 12:00:00',payment:'Pix',discount:0,fee:0,total:60,cost:20,profit:40,cancelled:1},
  {id:1,created_at:'2026-12-24 12:00:00',payment:'Pix',discount:0,fee:0,total:30,cost:10,profit:20,cancelled:0}],
 items:[
 {sale_id:4,variant_id:11,product_name:'Camiseta Motörhead',size:'M',qty:1,unit_price:80,unit_cost:30},
 {sale_id:4,variant_id:21,product_name:'Black Sabbath',size:'G',qty:1,unit_price:60,unit_cost:20},
 {sale_id:3,variant_id:12,product_name:'Motörhead (nome antigo)',size:'G',qty:1,unit_price:80,unit_cost:30},
 {sale_id:2,variant_id:21,product_name:'Black Sabbath',size:'G',qty:1,unit_price:60,unit_cost:20},
 {sale_id:1,variant_id:31,product_name:'Anel',size:'18',qty:1,unit_price:30,unit_cost:10}],movements:[]};
const edits=[],sales=[];
const ctx={document:{getElementById:elem,querySelectorAll(){return[]}},window:{addEventListener(){},scrollTo(){}},Android:{state(){return JSON.stringify(data)},editSale(id,json){edits.push({id,...JSON.parse(json)})},sale(json){sales.push(JSON.parse(json))}},confirm(){return true},setTimeout(){},clearTimeout(){},console};
vm.createContext(ctx);vm.runInContext(src,ctx);const run=x=>vm.runInContext(x,ctx);const arr=x=>Array.from(run(x));
run("load();page='history';render()");
assert.match(elem('view').innerHTML,/João Silva/);assert.match(elem('view').innerHTML,/Maria Silva/);assert.match(elem('view').innerHTML,/Cliente não identificado/);assert.doesNotMatch(elem('view').innerHTML,/>#4</);
run("historyCustomer='joao';renderHistoryList()");assert.deepEqual(arr('filteredHistory().map(s=>s.id)'),[4,2]);
run("historyProduct='motorhead';renderHistoryList()");assert.deepEqual(arr('filteredHistory().map(s=>s.id)'),[4]);assert.match(elem('historyList').innerHTML,/Motörhead/);assert.doesNotMatch(elem('historyList').innerHTML,/Black Sabbath/);
run("historyCustomer='';historyProduct='rock-01';historyStatus='active'");assert.deepEqual(arr('filteredHistory().map(s=>s.id)'),[4,3]);
run('openProductSales(1)');assert.deepEqual(arr('filteredHistory().map(s=>s.id)'),[4,3]);assert.match(elem('view').innerHTML,/Produto: <b>Camiseta Motörhead/);assert.match(elem('view').innerHTML,/Subtotal dos itens/);
run("clearHistoryFilters();historyProduct='black sabbath';historyStatus='cancelled'");assert.deepEqual(arr('filteredHistory().map(s=>s.id)'),[2]);assert.match(run('historySummary(filteredHistory())'),/Unidades do produto<\/span><strong>0/);
run("clearHistoryFilters();saleDetail(4)");assert.match(elem('overlay').innerHTML,/Venda · João Silva/);
run('beginSaleEdit(4)');assert.equal(run('draft.customer_name'),'João Silva');assert.equal(run('netValue()'),130);
assert.match(elem('view').innerHTML,/id="customerName"/);assert.match(elem('view').innerHTML,/id="finalSaleTotal"/);assert.match(elem('view').innerHTML,/Remover item do carrinho/);
run("removeCart(21);changeLinePrice(11,'90');changeFinalTotal('85');draft.customer_name='João Lima'");
assert.equal(run('grossValue()'),90);assert.equal(run('draft.discount'),5);assert.equal(run('draft.surcharge'),0);assert.equal(run('netValue()'),85);assert.equal(run('profitValue()'),55);
run("changeFinalTotal('100')");assert.equal(run('draft.surcharge'),10);assert.equal(run('draft.discount'),0);assert.equal(run('netValue()'),100);assert.equal(run('profitValue()'),70);
run("reviewSale();confirmSaleNow()");assert.equal(edits.length,1);assert.equal(edits[0].id,4);assert.deepEqual(edits[0].lines,[{variant_id:11,qty:1,price:90}]);assert.equal(edits[0].customer_name,'João Lima');assert.equal(edits[0].surcharge,10);
run("nativeEvent('updated',null);beginSaleEdit(3)");assert.equal(run('draft.surcharge'),5);assert.equal(run('netValue()'),85);
run("cancelSaleEdit();setCounterCustomer()");assert.equal(run('draft.customer_name'),'Cliente balcão');
console.log('OK: nome do cliente, busca sem acentos, pesquisa combinada, histórico por produto, remoção de item, preço unitário, total livre, desconto, acréscimo e vendas antigas.');
