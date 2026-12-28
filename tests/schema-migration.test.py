"""Exercise production CREATE/ALTER statements using actual SQLite."""
import re
import sqlite3
from pathlib import Path
source = (Path(__file__).resolve().parents[1] / 'app/src/main/java/com/felomenau/tshirts/MainActivity.java').read_text()
create = re.findall(r'd\.execSQL\("(CREATE TABLE [^"]+)"\)', source)
alters = re.findall(r'd\.execSQL\("(ALTER TABLE [^"]+)"\)', source)
assert len(create) == 5
assert len(alters) == 3
for version in (1, 2, 3):
    with sqlite3.connect(':memory:') as db:
        for sql in create:
            if version < 3 and sql.startswith('CREATE TABLE sales'):
                sql = sql.replace(",customer_name TEXT NOT NULL DEFAULT '',surcharge REAL NOT NULL DEFAULT 0", '')
            if version == 1 and sql.startswith('CREATE TABLE products'):
                sql = sql.replace(",category TEXT NOT NULL DEFAULT 'Camiseta'", '')
            db.execute(sql)
        db.execute("INSERT INTO products(id,name,cost,price) VALUES (1,'Camiseta',20,80)")
        db.execute("INSERT INTO variants(id,product_id,size,qty) VALUES (1,1,'M',4)")
        db.execute("INSERT INTO sales(id,payment,total,cost,profit,notes) VALUES (7,'Pix',80,20,60,'Original')")
        db.execute("INSERT INTO sale_items(id,sale_id,variant_id,product_name,size,qty,unit_price,unit_cost) VALUES(1,7,1,'Camiseta','M',1,80,20)")
        if version < 2:
            db.execute(alters[0])
        if version < 3:
            db.execute(alters[1])
            db.execute(alters[2])
        assert db.execute("SELECT id,payment,total,cost,profit,notes,customer_name,surcharge FROM sales").fetchone() == (7,'Pix',80,20,60,'Original','',0)
        assert db.execute("SELECT category FROM products").fetchone() == ('Camiseta',)
        assert db.execute("SELECT qty FROM variants").fetchone() == (4,)
        assert db.execute("SELECT sale_id,qty FROM sale_items").fetchone() == (7,1)
        db.execute("UPDATE sales SET customer_name=?,surcharge=?,discount=?,total=?,profit=? WHERE id=?", ('João Silva', 5, 0, 85, 65, 7))
        assert db.execute("SELECT customer_name,surcharge,total,profit FROM sales").fetchone() == ('João Silva',5,85,65)
        # Legacy restored rows omit the new fields and receive defaults.
        db.execute("INSERT INTO sales(id,payment,total) VALUES(8,'Dinheiro',50)")
        assert db.execute("SELECT customer_name,surcharge FROM sales WHERE id=8").fetchone() == ('',0)
print('OK: SQLite real — migração V1/V2/V3, campos novos, estoque e histórico preservados, padrão para backups antigos.')
