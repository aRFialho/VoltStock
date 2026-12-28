package com.felomenau.tshirts;

import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.provider.OpenableColumns;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.content.ContentValues;
import android.content.ContentProvider;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.webkit.*;
import android.net.Uri;
import android.util.Base64;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.widget.Toast;
import org.json.*;
import java.io.*;
import java.util.*;

public class MainActivity extends Activity {
    private static final int PHOTO = 100, BACKUP = 101, RESTORE = 102, CSV = 103, CAMERA = 104;
    private WebView web;
    private Store store;
    private String pendingExport;
    private String pendingMime;
    private final android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        store = new Store();
        web = new WebView(this);
        web.setBackgroundColor(0xff111115);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(false);
        web.getSettings().setAllowFileAccess(true);
        web.getSettings().setAllowContentAccess(true);
        web.getSettings().setAllowFileAccessFromFileURLs(false);
        web.getSettings().setAllowUniversalAccessFromFileURLs(false);
        web.setWebViewClient(new WebViewClient());
        web.addJavascriptInterface(new Bridge(), "Android");
        setContentView(web);
        web.loadUrl("file:///android_asset/index.html");
    }
    @Override @SuppressWarnings("deprecation") public void onBackPressed() {
        if (web == null) { super.onBackPressed(); return; }
        web.evaluateJavascript("window.handleDeviceBack && window.handleDeviceBack()", handled -> {
            if (!"true".equals(handled)) MainActivity.super.onBackPressed();
        });
    }
    private void send(String event, String data) {
        ui.post(() -> web.evaluateJavascript("window.nativeEvent(" + JSONObject.quote(event) + "," + data + ")", null));
    }
    private void notifyError(Exception e) { send("error", JSONObject.quote(e.getMessage() == null ? "Erro inesperado" : e.getMessage())); }

    class Bridge {
        @JavascriptInterface public String state() { try { return store.snapshot().toString(); } catch(Exception e) { return "{}"; } }
        @JavascriptInterface public void product(String json) { try { store.upsertProduct(new JSONObject(json)); send("updated", "null"); } catch (Exception e) { notifyError(e); } }
        @JavascriptInterface public void stock(String json) { try { store.changeStock(new JSONObject(json)); send("updated", "null"); } catch(Exception e) { notifyError(e); } }
        @JavascriptInterface public void sale(String json) { try { store.newSale(new JSONObject(json)); send("updated", "null"); } catch(Exception e) { notifyError(e); } }
        @JavascriptInterface public void editSale(long id,String json) { try { store.editSale(id,new JSONObject(json)); send("updated", "null"); } catch(Exception e) { notifyError(e); } }
        @JavascriptInterface public void cancelSale(long id) { try { store.cancelSale(id); send("updated", "null"); } catch(Exception e) { notifyError(e); } }
        @JavascriptInterface public void archive(long id, boolean archive) { try { store.archive(id, archive); send("updated", "null"); } catch(Exception e) { notifyError(e); } }
        @JavascriptInterface public void pickPhoto() { ui.post(() -> { Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT); i.setType("image/*"); i.addCategory(Intent.CATEGORY_OPENABLE); startActivityForResult(i, PHOTO); }); }
        @JavascriptInterface public void takePhoto() { ui.post(() -> {
            try {
                Intent camera = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
                Uri output = Uri.parse("content://" + getPackageName() + ".photos/camera.jpg");
                camera.putExtra(MediaStore.EXTRA_OUTPUT, output);
                camera.setClipData(android.content.ClipData.newRawUri("foto", output));
                camera.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivityForResult(camera, CAMERA);
            } catch (Exception e) { notifyError(new Exception("Não foi possível abrir a câmera")); }
        }); }
        @JavascriptInterface public void shareCatalogImages(String json) {
            ArrayList<File> created=new ArrayList<>();
            try {
                if(json==null||json.length()>40_000_000) throw new IOException("Imagens muito grandes");
                JSONArray images=new JSONArray(json);if(images.length()<1||images.length()>12)throw new IOException("Seleção inválida");
                File cache=new File(getCacheDir(),"catalog-shares");
                if(!cache.isDirectory()&&!cache.mkdirs()) throw new IOException("Não foi possível preparar as imagens");
                File[] previous=cache.listFiles();if(previous!=null) for(File f:previous) if(System.currentTimeMillis()-f.lastModified()>86400000L) f.delete();
                ArrayList<Uri> uris=new ArrayList<>();String prefix="data:image/jpeg;base64,";
                for(int i=0;i<images.length();i++) {
                    String image=images.getString(i);if(!image.startsWith(prefix)||image.length()>16_000_000) throw new IOException("Imagem inválida ou muito grande");
                    byte[] bytes=Base64.decode(image.substring(prefix.length()),Base64.DEFAULT);
                    BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.length,bounds);
                    if(!"image/jpeg".equals(bounds.outMimeType)||bounds.outWidth<1||bounds.outHeight<1||(long)bounds.outWidth*bounds.outHeight>15_000_000L)throw new IOException("Formato de imagem inválido");
                    String filename="felomenau-"+UUID.randomUUID().toString()+".jpg";File file=new File(cache,filename);created.add(file);
                    try(OutputStream out=new FileOutputStream(file)){out.write(bytes);}
                    uris.add(Uri.parse("content://"+getPackageName()+".photos/share/"+filename));
                }
                ui.post(() -> {
                    try {
                        Intent share=new Intent(uris.size()==1?Intent.ACTION_SEND:Intent.ACTION_SEND_MULTIPLE);share.setType("image/jpeg");
                        if(uris.size()==1)share.putExtra(Intent.EXTRA_STREAM,uris.get(0));else share.putParcelableArrayListExtra(Intent.EXTRA_STREAM,uris);
                        android.content.ClipData clip=android.content.ClipData.newRawUri("Camisetas Felomenau Store",uris.get(0));for(int i=1;i<uris.size();i++)clip.addItem(new android.content.ClipData.Item(uris.get(i)));share.setClipData(clip);
                        share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);Intent chooser=Intent.createChooser(share,"Compartilhar camisetas");chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(chooser);
                    } catch(Exception e) {notifyError(new IOException("Não foi possível abrir os aplicativos de compartilhamento"));}
                });
            } catch(Exception e) {for(File f:created)f.delete();notifyError(e);}
        }
        @JavascriptInterface public void backup() { try { pendingExport = store.exportAll().toString(2); pendingMime="application/json"; createDocument("felomenau-backup.json", BACKUP, pendingMime); } catch(Exception e) { notifyError(e); } }
        @JavascriptInterface public void csv() { try { pendingExport=store.salesCsv(); pendingMime="text/csv"; createDocument("felomenau-vendas.csv",CSV,pendingMime); } catch(Exception e) { notifyError(e); } }
        @JavascriptInterface public void restore() { ui.post(() -> { Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT); i.setType("application/json"); i.addCategory(Intent.CATEGORY_OPENABLE); startActivityForResult(i,RESTORE); }); }
    }
    private void createDocument(String filename, int request, String mime) { ui.post(() -> { Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT); i.setType(mime); i.addCategory(Intent.CATEGORY_OPENABLE); i.putExtra(Intent.EXTRA_TITLE,filename); startActivityForResult(i,request); }); }
    @Override protected void onActivityResult(int code,int result,Intent data) {
        super.onActivityResult(code,result,data);
        if(result!=RESULT_OK) { if(code==CAMERA) new File(getCacheDir(), "camera.jpg").delete(); return; }
        Uri uri=code==CAMERA ? Uri.parse("content://" + getPackageName() + ".photos/camera.jpg") : (data==null ? null : data.getData());
        if(uri==null) return;
        try {
            if(code==PHOTO || code==CAMERA) {
                BitmapFactory.Options options=new BitmapFactory.Options(); options.inJustDecodeBounds=true;
                try(InputStream bounds=getContentResolver().openInputStream(uri)) { BitmapFactory.decodeStream(bounds,null,options); }
                options.inSampleSize=1;
                while(Math.max(options.outWidth,options.outHeight)/options.inSampleSize>2048) options.inSampleSize*=2;
                options.inJustDecodeBounds=false;
                try(InputStream stream=getContentResolver().openInputStream(uri)) {
                    Bitmap img=BitmapFactory.decodeStream(stream,null,options);
                    if(img==null) throw new Exception("Não foi possível abrir a foto");
                    int rotation=0;
                    try(InputStream exifStream=getContentResolver().openInputStream(uri)) {
                        int orientation=new ExifInterface(exifStream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
                        if(orientation==ExifInterface.ORIENTATION_ROTATE_90) rotation=90;
                        else if(orientation==ExifInterface.ORIENTATION_ROTATE_180) rotation=180;
                        else if(orientation==ExifInterface.ORIENTATION_ROTATE_270) rotation=270;
                    } catch(Exception ignored) { }
                    if(rotation!=0) { Matrix matrix=new Matrix(); matrix.postRotate(rotation); img=Bitmap.createBitmap(img,0,0,img.getWidth(),img.getHeight(),matrix,true); }
                    int width=img.getWidth(),height=img.getHeight();
                    float scale=Math.min(1f,1024f/Math.max(width,height));
                    if(scale<1f) img=Bitmap.createScaledBitmap(img,Math.max(1,(int)(width*scale)),Math.max(1,(int)(height*scale)),true);
                    ByteArrayOutputStream out=new ByteArrayOutputStream(); img.compress(Bitmap.CompressFormat.JPEG,82,out);
                    send("photo",JSONObject.quote("data:image/jpeg;base64,"+Base64.encodeToString(out.toByteArray(),Base64.NO_WRAP)));
                }
            } else if(code==BACKUP || code==CSV) {
                try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")) { if(out==null) throw new Exception("Arquivo indisponível"); out.write(pendingExport.getBytes(java.nio.charset.StandardCharsets.UTF_8)); }
                send("message",JSONObject.quote("Arquivo exportado com sucesso"));
            } else if(code==RESTORE) {
                ByteArrayOutputStream out=new ByteArrayOutputStream();
                try(InputStream in=getContentResolver().openInputStream(uri)) { byte[] b=new byte[8192]; int n; while((n=in.read(b))!=-1) { out.write(b,0,n); if(out.size()>35_000_000) throw new Exception("Backup muito grande"); } }
                store.restore(new JSONObject(out.toString("UTF-8"))); send("updated","null"); send("message",JSONObject.quote("Backup restaurado"));
            }
        } catch(Exception e) { notifyError(e); }
        finally { if(code==CAMERA) new File(getCacheDir(), "camera.jpg").delete(); }
    }
    public static class PhotoProvider extends ContentProvider {
        @Override public boolean onCreate() { return true; }
        @Override public String getType(Uri uri) { return "image/jpeg"; }
        private File sharedFile(Uri uri) throws FileNotFoundException {
            String path=uri.getPath();
            if(path==null||!path.matches("/share/felomenau-[a-f0-9-]{36}\\.jpg")) throw new FileNotFoundException();
            File file=new File(new File(getContext().getCacheDir(),"catalog-shares"),uri.getLastPathSegment());
            if(!file.isFile()) throw new FileNotFoundException();
            return file;
        }
        @Override public ParcelFileDescriptor openFile(Uri uri,String mode) throws FileNotFoundException {
            if("/camera.jpg".equals(uri.getPath())) return ParcelFileDescriptor.open(new File(getContext().getCacheDir(),"camera.jpg"), ParcelFileDescriptor.parseMode(mode));
            if(!"r".equals(mode)) throw new FileNotFoundException("Somente leitura");
            return ParcelFileDescriptor.open(sharedFile(uri),ParcelFileDescriptor.MODE_READ_ONLY);
        }
        @Override public Cursor query(Uri uri,String[] projection,String selection,String[] args,String sort) {
            try {
                boolean camera="/camera.jpg".equals(uri.getPath());
                File file=camera?new File(getContext().getCacheDir(),"camera.jpg"):sharedFile(uri);
                String[] columns=projection==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:projection;
                MatrixCursor result=new MatrixCursor(columns);Object[] row=new Object[columns.length];
                for(int i=0;i<columns.length;i++) {
                    if(OpenableColumns.DISPLAY_NAME.equals(columns[i])) row[i]=camera?"camera.jpg":file.getName();
                    else if(OpenableColumns.SIZE.equals(columns[i])) row[i]=file.length();
                }
                result.addRow(row);return result;
            } catch(FileNotFoundException e) {return null;}
        }
        @Override public Uri insert(Uri uri,ContentValues values) { throw new UnsupportedOperationException(); }
        @Override public int delete(Uri uri,String selection,String[] args) { throw new UnsupportedOperationException(); }
        @Override public int update(Uri uri,ContentValues values,String selection,String[] args) { throw new UnsupportedOperationException(); }
    }
    class Store extends SQLiteOpenHelper {
        Store() { super(MainActivity.this,"felomenau.db",null,3); }
        @Override public void onCreate(SQLiteDatabase d) {
            d.execSQL("CREATE TABLE products(id INTEGER PRIMARY KEY AUTOINCREMENT,sku TEXT,name TEXT NOT NULL,category TEXT NOT NULL DEFAULT 'Camiseta',gender TEXT,collection TEXT,notes TEXT,cost REAL,price REAL,photo TEXT,archived INTEGER DEFAULT 0,created_at TEXT DEFAULT CURRENT_TIMESTAMP)");
            d.execSQL("CREATE TABLE variants(id INTEGER PRIMARY KEY AUTOINCREMENT,product_id INTEGER NOT NULL,size TEXT NOT NULL,qty INTEGER DEFAULT 0,min_qty INTEGER DEFAULT 2,UNIQUE(product_id,size),FOREIGN KEY(product_id) REFERENCES products(id))");
            d.execSQL("CREATE TABLE sales(id INTEGER PRIMARY KEY AUTOINCREMENT,created_at TEXT DEFAULT CURRENT_TIMESTAMP,payment TEXT,discount REAL DEFAULT 0,fee REAL DEFAULT 0,total REAL DEFAULT 0,cost REAL DEFAULT 0,profit REAL DEFAULT 0,notes TEXT,cancelled INTEGER DEFAULT 0,customer_name TEXT NOT NULL DEFAULT '',surcharge REAL NOT NULL DEFAULT 0)");
            d.execSQL("CREATE TABLE sale_items(id INTEGER PRIMARY KEY AUTOINCREMENT,sale_id INTEGER,variant_id INTEGER,product_name TEXT,size TEXT,qty INTEGER,unit_price REAL,unit_cost REAL)");
            d.execSQL("CREATE TABLE movements(id INTEGER PRIMARY KEY AUTOINCREMENT,variant_id INTEGER,product_name TEXT,size TEXT,delta INTEGER,kind TEXT,notes TEXT,created_at TEXT DEFAULT CURRENT_TIMESTAMP,sale_id INTEGER)");
            d.execSQL("CREATE INDEX idx_variants_product ON variants(product_id)"); d.execSQL("CREATE INDEX idx_movements_variant ON movements(variant_id)");
        }
        @Override public void onUpgrade(SQLiteDatabase d,int a,int b) {
            if (a < 2) d.execSQL("ALTER TABLE products ADD COLUMN category TEXT NOT NULL DEFAULT 'Camiseta'");
            if (a < 3) {
                d.execSQL("ALTER TABLE sales ADD COLUMN customer_name TEXT NOT NULL DEFAULT ''");
                d.execSQL("ALTER TABLE sales ADD COLUMN surcharge REAL NOT NULL DEFAULT 0");
            }
        }
        private JSONArray rows(SQLiteDatabase db,String sql,String[] args) throws JSONException {
            JSONArray array=new JSONArray();
            try(Cursor c=db.rawQuery(sql,args)) { while(c.moveToNext()) { JSONObject o=new JSONObject(); for(int i=0;i<c.getColumnCount();i++) { int type=c.getType(i); if(type==Cursor.FIELD_TYPE_NULL)o.put(c.getColumnName(i),JSONObject.NULL); else if(type==Cursor.FIELD_TYPE_INTEGER)o.put(c.getColumnName(i),c.getLong(i)); else if(type==Cursor.FIELD_TYPE_FLOAT)o.put(c.getColumnName(i),c.getDouble(i)); else o.put(c.getColumnName(i),c.getString(i)); } array.put(o); } }
            return array;
        }
        synchronized JSONObject snapshot() throws JSONException {
            SQLiteDatabase d=getReadableDatabase(); JSONObject out=new JSONObject();
            out.put("products",rows(d,"SELECT * FROM products ORDER BY archived,name",null));
            out.put("variants",rows(d,"SELECT * FROM variants ORDER BY size",null));
            out.put("sales",rows(d,"SELECT * FROM sales ORDER BY id DESC",null));
            out.put("items",rows(d,"SELECT * FROM sale_items ORDER BY id DESC",null));
            out.put("movements",rows(d,"SELECT * FROM movements ORDER BY id DESC LIMIT 300",null));
            return out;
        }
        private double num(JSONObject j,String k) { return j.optDouble(k,0); }
        private String str(JSONObject j,String k) { return j.optString(k,"").trim(); }
        private void require(boolean ok,String m) { if(!ok) throw new IllegalArgumentException(m); }
        private String productName(SQLiteDatabase d,long variantId) { try(Cursor c=d.rawQuery("SELECT p.name FROM products p JOIN variants v ON p.id=v.product_id WHERE v.id=?",new String[]{""+variantId})) { return c.moveToFirst()?c.getString(0):""; } }
        private String variantSize(SQLiteDatabase d,long id) { try(Cursor c=d.rawQuery("SELECT size FROM variants WHERE id=?",new String[]{""+id})) { return c.moveToFirst()?c.getString(0):""; } }
        synchronized void upsertProduct(JSONObject j) throws Exception {
            String name=str(j,"name"); require(!name.isEmpty(),"Informe o nome do produto");
            JSONArray sizes=j.optJSONArray("sizes"); require(sizes!=null && sizes.length()>0,"Adicione ao menos uma opção ou tamanho");
            double cost=num(j,"cost"), price=num(j,"price"); require(cost>=0 && price>=0,"Valores inválidos");
            SQLiteDatabase d=getWritableDatabase(); d.beginTransaction();
            try {
                ContentValues values=new ContentValues();
                for(String k:new String[]{"sku","name","gender","collection","notes","photo"})values.put(k,str(j,k));
                String category=str(j,"category");
                if(category.isEmpty())category="Camiseta";
                require(category.length()<=60,"Categoria muito longa");
                values.put("category",category);
                values.put("cost",cost); values.put("price",price);
                long id=j.optLong("id",0);
                if(id>0) require(d.update("products",values,"id=?",new String[]{""+id})==1,"Produto não encontrado");
                else id=d.insertOrThrow("products",null,values);
                HashSet<String> seen=new HashSet<>();
                for(int i=0;i<sizes.length();i++) {
                    JSONObject s=sizes.getJSONObject(i); String size=str(s,"size").toUpperCase(Locale.ROOT);
                    require(!size.isEmpty() && seen.add(size),"Tamanhos vazios ou repetidos");
                    int min=s.has("min_qty")?stockNumber(s,"min_qty"):2;
                    long variantId=0;
                    int previousQty=0;
                    try(Cursor c=d.rawQuery("SELECT id,qty FROM variants WHERE product_id=? AND size=?",new String[]{""+id,size})) {
                        if(c.moveToFirst()) { variantId=c.getLong(0); previousQty=c.getInt(1); }
                    }
                    boolean existing=variantId>0;
                    int qty=s.has("qty")?stockNumber(s,"qty"):previousQty;
                    ContentValues v=new ContentValues();v.put("min_qty",min);v.put("qty",qty);
                    if(existing) d.update("variants",v,"id=?",new String[]{""+variantId});
                    else { v.put("product_id",id);v.put("size",size);variantId=d.insertOrThrow("variants",null,v); }
                    int delta=qty-previousQty;
                    if(delta!=0) movement(d,variantId,delta,existing?"AJUSTE":"ENTRADA",existing?"Saldo atualizado na edição do produto":"Estoque inicial do produto",0);
                }
                d.setTransactionSuccessful();
            } finally { d.endTransaction(); }
        }
        private int stockNumber(JSONObject j,String key) {
            double n=j.optDouble(key,Double.NaN);
            require(Double.isFinite(n)&&n>=0&&n<=Integer.MAX_VALUE&&n==Math.floor(n),"Informe uma quantidade inteira válida");
            return (int)n;
        }
        synchronized void changeStock(JSONObject j) {
            long id=j.optLong("variant_id",0); int delta=j.optInt("delta",0); String notes=str(j,"notes");
            require(id>0 && delta!=0,"Selecione um tamanho e quantidade");
            SQLiteDatabase d=getWritableDatabase(); d.beginTransaction();
            try {
                int count=0;try(Cursor c=d.rawQuery("SELECT qty FROM variants WHERE id=?",new String[]{""+id})) { require(c.moveToFirst(),"Tamanho não encontrado");count=c.getInt(0); }
                require((long)count+delta>=0 && (long)count+delta<=Integer.MAX_VALUE,"Estoque insuficiente ou saldo inválido");
                d.execSQL("UPDATE variants SET qty=qty+? WHERE id=?",new Object[]{delta,id});
                movement(d,id,delta,delta>0?"ENTRADA":"AJUSTE",notes,0);
                d.setTransactionSuccessful();
            } finally {d.endTransaction();}
        }
        private void movement(SQLiteDatabase d,long variantId,int delta,String kind,String notes,long saleId) {
            ContentValues v=new ContentValues();v.put("variant_id",variantId);v.put("product_name",productName(d,variantId));v.put("size",variantSize(d,variantId));v.put("delta",delta);v.put("kind",kind);v.put("notes",notes);if(saleId>0)v.put("sale_id",saleId);d.insertOrThrow("movements",null,v);
        }
        synchronized void newSale(JSONObject j) throws Exception { saveSale(0,j); }
        synchronized void editSale(long id,JSONObject j) throws Exception { require(id>0,"Venda inválida");saveSale(id,j); }
        private void saveSale(long saleId,JSONObject j) throws Exception {
            JSONArray lines=j.getJSONArray("lines");require(lines.length()>0,"Adicione itens à venda");
            double discount=num(j,"discount"),fee=num(j,"fee"),surcharge=num(j,"surcharge");
            require(Double.isFinite(discount)&&Double.isFinite(fee)&&Double.isFinite(surcharge)&&discount>=0&&fee>=0&&surcharge>=0,"Desconto, acréscimo ou taxa inválida");
            String customer=str(j,"customer_name");require(customer.length()<=120,"Nome do cliente muito longo");
            String payment=str(j,"payment");require(!payment.isEmpty(),"Selecione a forma de pagamento");
            boolean editing=saleId>0;SQLiteDatabase d=getWritableDatabase();d.beginTransaction();
            try {
                Map<Long,Integer> oldQty=new LinkedHashMap<>(),deltas=new LinkedHashMap<>();
                Map<Long,Double> oldCost=new HashMap<>();Map<Long,String> oldName=new HashMap<>(),oldSize=new HashMap<>();
                if(editing) {
                    try(Cursor c=d.rawQuery("SELECT cancelled FROM sales WHERE id=?",new String[]{""+saleId})) {require(c.moveToFirst(),"Venda não encontrada");require(c.getInt(0)==0,"Venda cancelada não pode ser editada");}
                    try(Cursor c=d.rawQuery("SELECT variant_id,qty,unit_cost,product_name,size FROM sale_items WHERE sale_id=?",new String[]{""+saleId})) {
                        while(c.moveToNext()) {long id=c.getLong(0);int q=c.getInt(1);require(q>0&&(long)oldQty.getOrDefault(id,0)+q<=Integer.MAX_VALUE,"Quantidade histórica inválida");oldQty.put(id,oldQty.getOrDefault(id,0)+q);oldCost.put(id,oldCost.getOrDefault(id,0.0)+q*c.getDouble(2));oldName.put(id,c.getString(3));oldSize.put(id,c.getString(4));}
                    }
                    deltas.putAll(oldQty);
                }
                double gross=0,cost=0;JSONArray prepared=new JSONArray();HashSet<Long> seen=new HashSet<>();
                for(int i=0;i<lines.length();i++) {
                    JSONObject line=lines.getJSONObject(i);long variantId=line.optLong("variant_id");int qty=stockNumber(line,"qty");double unitPrice=line.optDouble("price",-1);
                    require(variantId>0&&qty>0&&seen.add(variantId)&&Double.isFinite(unitPrice)&&unitPrice>=0,"Item de venda inválido ou repetido");
                    int original=oldQty.getOrDefault(variantId,0);
                    try(Cursor c=d.rawQuery("SELECT v.qty,p.cost,p.name,p.archived,v.size FROM variants v JOIN products p ON p.id=v.product_id WHERE v.id=?",new String[]{""+variantId})) {
                        require(c.moveToFirst(),"Produto não encontrado");require(c.getInt(3)==0||(original>0&&qty<=original),"Produto fora de linha: não é possível acrescentar unidades");
                        require((long)c.getInt(0)+original>=qty,"Estoque insuficiente: "+c.getString(2)+" "+c.getString(4));
                        double unitCost=original>0?oldCost.get(variantId)/original:c.getDouble(1);
                        JSONObject x=new JSONObject();x.put("variant_id",variantId);x.put("qty",qty);x.put("unit_price",unitPrice);x.put("unit_cost",unitCost);x.put("product_name",original>0?oldName.get(variantId):c.getString(2));x.put("size",original>0?oldSize.get(variantId):c.getString(4));prepared.put(x);
                        gross+=qty*unitPrice;cost+=qty*unitCost;deltas.put(variantId,original-qty);
                    }
                }
                require(Double.isFinite(gross)&&Double.isFinite(cost)&&Double.isFinite(gross+surcharge)&&discount<=gross+0.0000001,"Desconto maior que o total ou valor inválido");
                double total=Math.max(0,gross-discount+surcharge);
                require(Double.isFinite(total)&&Double.isFinite(total-cost-fee),"Valor final inválido");
                for(Map.Entry<Long,Integer> entry:deltas.entrySet()) {
                    try(Cursor c=d.rawQuery("SELECT qty FROM variants WHERE id=?",new String[]{""+entry.getKey()})) {require(c.moveToFirst(),"Variação histórica não encontrada");long balance=(long)c.getInt(0)+entry.getValue();require(balance>=0&&balance<=Integer.MAX_VALUE,"Saldo resultante inválido");}
                }
                ContentValues sale=new ContentValues();sale.put("payment",payment);sale.put("customer_name",customer);sale.put("discount",discount);sale.put("surcharge",surcharge);sale.put("fee",fee);sale.put("total",total);sale.put("cost",cost);sale.put("profit",total-cost-fee);sale.put("notes",str(j,"notes"));
                if(editing&&j.has("created_at")) {String raw=str(j,"created_at");try {java.time.LocalDateTime dt=java.time.LocalDateTime.parse(raw);sale.put("created_at",dt.format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss",Locale.ROOT)));}catch(Exception e){throw new IllegalArgumentException("Data da venda inválida");}}
                if(editing) {require(d.update("sales",sale,"id=? AND cancelled=0",new String[]{""+saleId})==1,"Venda não encontrada");d.delete("sale_items","sale_id=?",new String[]{""+saleId});}
                else saleId=d.insertOrThrow("sales",null,sale);
                for(int i=0;i<prepared.length();i++) {
                    JSONObject x=prepared.getJSONObject(i);ContentValues item=new ContentValues();item.put("sale_id",saleId);item.put("variant_id",x.getLong("variant_id"));item.put("product_name",x.getString("product_name"));item.put("size",x.getString("size"));item.put("qty",x.getInt("qty"));item.put("unit_price",x.getDouble("unit_price"));item.put("unit_cost",x.getDouble("unit_cost"));d.insertOrThrow("sale_items",null,item);
                }
                for(Map.Entry<Long,Integer> entry:deltas.entrySet()) {
                    long variantId=entry.getKey();int delta=entry.getValue();if(delta==0)continue;
                    d.execSQL("UPDATE variants SET qty=qty+? WHERE id=?",new Object[]{delta,variantId});
                    movement(d,variantId,delta,editing?"EDICAO_VENDA":"VENDA",editing?"Edição da venda #"+saleId:str(j,"notes"),saleId);
                }
                d.setTransactionSuccessful();
            } finally { d.endTransaction(); }
        }
        synchronized void cancelSale(long id) {
            SQLiteDatabase d=getWritableDatabase();d.beginTransaction();
            try {
                int cancelled=1;try(Cursor c=d.rawQuery("SELECT cancelled FROM sales WHERE id=?",new String[]{""+id})) {require(c.moveToFirst(),"Venda não encontrada");cancelled=c.getInt(0);}
                require(cancelled==0,"Venda já cancelada");
                try(Cursor c=d.rawQuery("SELECT variant_id,qty FROM sale_items WHERE sale_id=?",new String[]{""+id})) {
                    while(c.moveToNext()) {long variantId=c.getLong(0);int qty=c.getInt(1);d.execSQL("UPDATE variants SET qty=qty+? WHERE id=?",new Object[]{qty,variantId});movement(d,variantId,qty,"ESTORNO","Cancelamento venda #"+id,id);}
                }
                d.execSQL("UPDATE sales SET cancelled=1 WHERE id=?",new Object[]{id});d.setTransactionSuccessful();
            } finally {d.endTransaction();}
        }
        synchronized void archive(long id,boolean archived) {
            ContentValues v=new ContentValues();v.put("archived",archived?1:0);
            require(getWritableDatabase().update("products",v,"id=?",new String[]{""+id})==1,"Produto não encontrado");
        }
        synchronized JSONObject exportAll() throws JSONException {
            SQLiteDatabase d=getReadableDatabase();JSONObject j=new JSONObject();j.put("app","felomenau-tshirts");j.put("version",3);
            for(String table:new String[]{"products","variants","sales","sale_items","movements"})j.put(table,rows(d,"SELECT * FROM "+table,null));
            return j;
        }
        synchronized void restore(JSONObject j) throws JSONException {
            require("felomenau-tshirts".equals(j.optString("app")) && (j.optInt("version")==1 || j.optInt("version")==2 || j.optInt("version")==3),"Backup inválido ou incompatível");
            String[] tables={"products","variants","sales","sale_items","movements"};
            for(String table:tables) require(j.optJSONArray(table)!=null,"Falta tabela "+table);
            SQLiteDatabase d=getWritableDatabase();d.beginTransaction();
            try {
                for(int t=tables.length-1;t>=0;t--)d.delete(tables[t],null,null);
                for(String table:tables) {
                    JSONArray a=j.getJSONArray(table);require(a.length()<200000,"Backup excede limite");
                    for(int i=0;i<a.length();i++) {
                        JSONObject o=a.getJSONObject(i);ContentValues v=new ContentValues();Iterator<String> it=o.keys();
                        while(it.hasNext()) {String k=it.next();Object value=o.get(k);if(value==JSONObject.NULL)v.putNull(k);else if(value instanceof Integer || value instanceof Long)v.put(k,((Number)value).longValue());else if(value instanceof Number)v.put(k,((Number)value).doubleValue());else v.put(k,value.toString());}
                        d.insertOrThrow(table,null,v);
                    }
                }
                d.setTransactionSuccessful();
            } finally {d.endTransaction();}
        }
        synchronized String salesCsv() {
            StringBuilder s=new StringBuilder("Venda;Cliente;Data;Status;Pagamento;Receita;Custo;Taxa;Desconto;Acrescimo;Lucro estimado;Observacoes\n");
            SQLiteDatabase d=getReadableDatabase();
            try(Cursor c=d.rawQuery("SELECT id,customer_name,created_at,cancelled,payment,total,cost,fee,discount,surcharge,profit,notes FROM sales ORDER BY id DESC",null)) {
                while(c.moveToNext()) {for(int i=0;i<c.getColumnCount();i++) {if(i>0)s.append(';');String val=c.isNull(i)?"":c.getString(i);s.append('"').append(val.replace("\"","\"\"")).append('"');}s.append('\n');}
            }
            return "\uFEFF"+s;
        }
    }
}
