package es.ladera.preciovigia;

import android.content.*;
import android.database.*;
import android.database.sqlite.*;
import org.json.*;
import java.util.*;

final class Data extends SQLiteOpenHelper {
    private static Data instance;
    static synchronized Data get(Context c){if(instance==null)instance=new Data(c.getApplicationContext());return instance;}
    private Data(Context c){super(c,"bajamar.db",null,1);}
    @Override public void onConfigure(SQLiteDatabase db){db.setForeignKeyConstraintsEnabled(true);}
    @Override public void onCreate(SQLiteDatabase d){
        d.execSQL("CREATE TABLE products(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT NOT NULL,auto_name INTEGER NOT NULL)");
        d.execSQL("CREATE TABLE links(id INTEGER PRIMARY KEY AUTOINCREMENT,pid INTEGER NOT NULL REFERENCES products(id) ON DELETE CASCADE,url TEXT NOT NULL,shop TEXT NOT NULL,plan TEXT NOT NULL DEFAULT '',rev INTEGER NOT NULL DEFAULT 1,checked INTEGER NOT NULL DEFAULT 0,seen INTEGER NOT NULL DEFAULT 0,price TEXT,iso TEXT,basis TEXT,unit TEXT NOT NULL DEFAULT '',status TEXT NOT NULL DEFAULT 'pending',message TEXT NOT NULL DEFAULT '',UNIQUE(pid,url,plan))");
        d.execSQL("CREATE TABLE drops(id INTEGER PRIMARY KEY AUTOINCREMENT,pid INTEGER NOT NULL REFERENCES products(id) ON DELETE CASCADE,lid INTEGER NOT NULL REFERENCES links(id) ON DELETE CASCADE,old_price TEXT NOT NULL,new_price TEXT NOT NULL,iso TEXT NOT NULL,unit TEXT NOT NULL,plan TEXT NOT NULL,at INTEGER NOT NULL,sent INTEGER NOT NULL DEFAULT 0)");
        d.execSQL("CREATE INDEX links_checked ON links(checked)");
        d.execSQL("CREATE INDEX drops_time ON drops(at DESC)");
    }
    @Override public void onUpgrade(SQLiteDatabase d,int old,int now){}
    static String field(String s,int limit){String n=Prices.clean(s);if(n.length()>limit)throw new IllegalArgumentException("El texto es demasiado largo.");return n;}
    static String[] id(long id){return new String[]{""+id};}
    static List<JSONObject> rows(SQLiteDatabase d,String sql,String...args){
        List<JSONObject> list=new ArrayList<>();
        try(Cursor c=d.rawQuery(sql,args)){
            while(c.moveToNext()){
                JSONObject o=new JSONObject();
                for(int i=0;i<c.getColumnCount();i++){
                    if(c.isNull(i))continue;
                    try{if(c.getType(i)==Cursor.FIELD_TYPE_INTEGER)o.put(c.getColumnName(i),c.getLong(i));else o.put(c.getColumnName(i),c.getString(i));}catch(JSONException e){throw new IllegalStateException(e);}
                }list.add(o);
            }
        }return list;
    }
    synchronized long create(String name,List<String[]> urls){
        if(urls.isEmpty())throw new IllegalArgumentException("Añade al menos un enlace.");
        String title=field(name,140);SQLiteDatabase d=getWritableDatabase();d.beginTransaction();
        try{
            ContentValues p=new ContentValues();p.put("name",title.isEmpty()?Prices.shop(Prices.url(urls.get(0)[0])):title);p.put("auto_name",title.isEmpty()?1:0);
            long pid=d.insertOrThrow("products",null,p);
            for(String[] u:urls)insert(d,pid,u[0],u[1]);
            d.setTransactionSuccessful();return pid;
        }finally{d.endTransaction();}
    }
    static long insert(SQLiteDatabase d,long pid,String raw,String plan){
        String url=Prices.url(raw);ContentValues v=new ContentValues();v.put("pid",pid);v.put("url",url);v.put("shop",Prices.shop(url));v.put("plan",field(plan,90));
        try{return d.insertOrThrow("links",null,v);}catch(SQLiteConstraintException e){throw new IllegalArgumentException("Ese enlace y plan ya están guardados en el producto.");}
    }
    synchronized long add(long pid,String u,String p){return insert(getWritableDatabase(),pid,u,p);}
    synchronized void setPlan(long id,String raw){
        String p=field(raw,90);
        try{getWritableDatabase().execSQL("UPDATE links SET plan=?,rev=rev+1,checked=0,seen=0,price=NULL,iso=NULL,basis=NULL,unit='',status='pending',message='' WHERE id=? AND plan!=?",new Object[]{p,id,p});}
        catch(SQLiteConstraintException e){throw new IllegalArgumentException("Ese plan ya está guardado para el enlace.");}
    }
    synchronized void rename(long id,String s){
        String n=field(s,140);if(n.isEmpty())throw new IllegalArgumentException("Escribe un nombre.");ContentValues v=new ContentValues();v.put("name",n);v.put("auto_name",0);getWritableDatabase().update("products",v,"id=?",id(id));
    }
    synchronized void remove(boolean prod,long id){getWritableDatabase().delete(prod?"products":"links","id=?",id(id));}
    synchronized List<JSONObject> products(){return rows(getReadableDatabase(),"SELECT id,name FROM products ORDER BY id DESC");}
    synchronized JSONObject product(long i){List<JSONObject> a=rows(getReadableDatabase(),"SELECT id,name FROM products WHERE id=?",""+i);return a.isEmpty()?null:a.get(0);}
    synchronized List<JSONObject> links(long pid,long lid){
        String q="SELECT * FROM links";if(lid!=0)return rows(getReadableDatabase(),q+" WHERE id=?",""+lid);if(pid!=0)return rows(getReadableDatabase(),q+" WHERE pid=? ORDER BY id",""+pid);return rows(getReadableDatabase(),q+" ORDER BY checked,id");
    }
    synchronized long success(long lid,long rev,Prices.Quote q,long time){
        SQLiteDatabase d=getWritableDatabase();d.beginTransaction();
        try(Cursor c=d.rawQuery("SELECT pid,price,iso,basis,unit,plan FROM links WHERE id=? AND rev=?",new String[]{""+lid,""+rev})){
            if(!c.moveToFirst())return 0;
            long pid=c.getLong(0);String old=c.getString(1),iso=c.getString(2),basis=c.getString(3),unit=c.getString(4),plan=c.getString(5);
            ContentValues v=new ContentValues();v.put("price",q.price);v.put("iso",q.iso);v.put("basis",q.basis);v.put("unit",q.unit);v.put("seen",time);v.put("checked",time);v.put("status","ok");v.put("message","");
            d.update("links",v,"id=?",id(lid));
            if(!q.title.isEmpty()){
                ContentValues p=new ContentValues();p.put("name",q.title.substring(0,Math.min(q.title.length(),140)));p.put("auto_name",0);d.update("products",p,"id=? AND auto_name=1",id(pid));
            }
            long event=0;
            if(Prices.lower(old,iso,basis,unit,q)){
                ContentValues e=new ContentValues();e.put("pid",pid);e.put("lid",lid);e.put("old_price",old);e.put("new_price",q.price);e.put("iso",q.iso);e.put("unit",q.unit);e.put("plan",plan);e.put("at",time);event=d.insertOrThrow("drops",null,e);
            }
            d.setTransactionSuccessful();return event;
        }finally{d.endTransaction();}
    }
    synchronized void failure(long id,long rev,String kind,String msg,long time){
        ContentValues v=new ContentValues();v.put("status",kind);v.put("message",msg);v.put("checked",time);getWritableDatabase().update("links",v,"id=? AND rev=?",new String[]{""+id,""+rev});
    }
    static final String EVENTS="SELECT d.*,p.name,l.shop FROM drops d JOIN products p ON p.id=d.pid JOIN links l ON l.id=d.lid";
    synchronized List<JSONObject> events(long pid){return pid==0?rows(getReadableDatabase(),EVENTS+" ORDER BY d.at DESC,d.id DESC LIMIT 300"):rows(getReadableDatabase(),EVENTS+" WHERE d.pid=? ORDER BY d.at DESC,d.id DESC LIMIT 30",""+pid);}
    synchronized List<JSONObject> pending(){return rows(getReadableDatabase(),EVENTS+" WHERE d.sent=0 ORDER BY d.at,d.id");}
    synchronized void sent(long id){getWritableDatabase().execSQL("UPDATE drops SET sent=1 WHERE id=?",new Object[]{id});}
}
