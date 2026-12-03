package es.ladera.preciovigia;

import android.Manifest;
import android.app.*;
import android.app.job.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.Build;
import org.json.JSONObject;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

final class Tracker {
    static final int JOB=71835;
    static final String CHANNEL="bajadas";
    static final ExecutorService queue=Executors.newSingleThreadExecutor();
    static final AtomicInteger active=new AtomicInteger();
    static volatile Runnable observer;
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("ajustes",Context.MODE_PRIVATE);}
    static int minutes(Context c){return prefs(c).getInt("minutes",60);}
    static boolean enabled(Context c){return prefs(c).getBoolean("enabled",true);}
    static void signal(){Runnable r=observer;if(r!=null)r.run();}
    static void schedule(Context c){
        JobScheduler js=c.getSystemService(JobScheduler.class);
        if(!enabled(c)||Data.get(c).links(0,0).isEmpty()){js.cancel(JOB);return;}
        long ms=minutes(c)*60000L;JobInfo old=js.getPendingJob(JOB);if(old!=null&&old.getIntervalMillis()==ms)return;
        JobInfo job=new JobInfo.Builder(JOB,new ComponentName(c,PriceJob.class)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).setPeriodic(ms).build();
        if(js.schedule(job)!=JobScheduler.RESULT_SUCCESS)throw new IllegalStateException("Android no ha podido programar la revisión.");
    }
    static void configure(Context c,boolean on,int min){
        if(min<15||min>10080)throw new IllegalArgumentException("Elige entre 15 y 10.080 minutos.");
        prefs(c).edit().putBoolean("enabled",on).putInt("minutes",min).apply();schedule(c);
    }
    static void channel(Context c){
        NotificationChannel n=new NotificationChannel(CHANNEL,"Bajadas de precio",NotificationManager.IMPORTANCE_DEFAULT);
        n.setDescription("Avisos cuando baja el precio de los artículos que sigues.");c.getSystemService(NotificationManager.class).createNotificationChannel(n);
    }
    static boolean allowed(Context c){
        if(Build.VERSION.SDK_INT>=33&&c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return false;
        NotificationManager m=c.getSystemService(NotificationManager.class);NotificationChannel ch=m.getNotificationChannel(CHANNEL);
        return m.areNotificationsEnabled()&&(ch==null||ch.getImportance()!=NotificationManager.IMPORTANCE_NONE);
    }
    static String money(String v,String iso,String unit){
        if(v==null||v.isEmpty()||iso.isEmpty())return "—";
        BigDecimal value=new BigDecimal(v);Currency cur=Currency.getInstance(iso);int dec=Math.max(0,cur.getDefaultFractionDigits());
        NumberFormat f=NumberFormat.getCurrencyInstance(new Locale("es","ES"));f.setCurrency(cur);f.setMinimumFractionDigits(dec);f.setMaximumFractionDigits(Math.max(dec,value.scale()));
        return f.format(value)+(unit.isEmpty()?"":" / "+unit);
    }
    static synchronized void notifyPending(Context c){
        if(!allowed(c))return;
        Data db=Data.get(c);
        for(JSONObject e:db.pending()){
            long id=e.optLong("id"),pid=e.optLong("pid");
            if(System.currentTimeMillis()-e.optLong("at")>86400000L){db.sent(id);continue;}
            String shop=e.optString("shop")+(e.optString("plan").isEmpty()?"":" · "+e.optString("plan"));
            String amounts=money(e.optString("old_price"),e.optString("iso"),e.optString("unit"))+" → "+money(e.optString("new_price"),e.optString("iso"),e.optString("unit"));
            Intent i=new Intent(c,MainActivity.class).setAction("es.ladera.preciovigia.DROP."+id).putExtra("product",pid).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
            PendingIntent tap=PendingIntent.getActivity(c,(int)(id&0x7fffffff),i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
            Notification n=new Notification.Builder(c,CHANNEL).setSmallIcon(R.drawable.ic_price).setColor(0xff14664e).setAutoCancel(true)
                    .setContentTitle("Ha bajado "+e.optString("name")).setContentText(shop+" · "+amounts).setStyle(new Notification.BigTextStyle().bigText(shop+"\n"+amounts))
                    .setWhen(e.optLong("at")).setShowWhen(true).setOnlyAlertOnce(true).setContentIntent(tap).build();
            try{c.getSystemService(NotificationManager.class).notify("bajamar.drop",(int)(id&0x7fffffff),n);db.sent(id);}
            catch(SecurityException error){return;}
        }
    }
    static void now(Context c,long pid,long lid){submit(c,pid,lid,false,new AtomicBoolean(),null);}
    static void submit(Context context,long pid,long lid,boolean periodic,AtomicBoolean stop,Runnable finish){
        Context c=context.getApplicationContext();long enqueued=System.currentTimeMillis();
        active.incrementAndGet();signal();
        queue.execute(()->{
            try{
                if(stop.get())return;notifyPending(c);Data db=Data.get(c);
                for(JSONObject l:db.links(pid,lid)){
                    if(stop.get()||(periodic&&!enabled(c)))break;
                    long id=l.optLong("id"),rev=l.optLong("rev"),last=l.optLong("checked");
                    if(last>=enqueued||(periodic&&last>enqueued-60000L))continue;
                    try{
                        Prices.Quote q=ShopClient.read(c,l.optString("url"),l.optString("plan"),stop);if(stop.get())break;
                        if(db.success(id,rev,q,System.currentTimeMillis())!=0)notifyPending(c);
                    }catch(InterruptedException e){break;}
                    catch(Prices.Problem p){if(!stop.get())db.failure(id,rev,p.kind,p.getMessage(),System.currentTimeMillis());}
                    catch(Exception ex){if(!stop.get())db.failure(id,rev,"network","No se ha podido conectar con la tienda. Se volverá a intentar en la próxima revisión.",System.currentTimeMillis());}
                    signal();
                }
            }finally{active.decrementAndGet();signal();if(finish!=null)finish.run();}
        });
    }
}
