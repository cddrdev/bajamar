package es.ladera.preciovigia;

import android.content.Context;
import android.os.*;
import android.webkit.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.io.*;
import java.net.*;
import java.nio.charset.*;
import java.util.Locale;
import java.util.regex.*;
import java.util.zip.GZIPInputStream;
import org.json.JSONTokener;

final class ShopClient {
    static final class Page {final String url,body;Page(String u,String b){url=u;body=b;}}
    static final int CAP=8*1024*1024;
    static Prices.Quote read(Context c,String u,String plan,AtomicBoolean stop)throws Exception {
        String id=Prices.steamId(u);
        if(id!=null&&plan.isEmpty())return steam(u,id,stop);
        Page page=fetch(u,stop);
        id=Prices.steamId(page.url);if(id!=null&&plan.isEmpty())return steam(page.url,id,stop);
        try{return Prices.page(page.body,page.url,plan);}
        catch(Prices.Problem p){
            if(!(p.kind.equals("price")||p.kind.equals("plan"))||stop.get()||!page.body.toLowerCase(Locale.ROOT).contains("<script"))throw p;
            return render(c,page.url,plan,stop,p);
        }
    }
    private static Prices.Quote steam(String u,String id,AtomicBoolean stop)throws Exception {
        String region=Prices.cc(u);
        return Prices.steam(fetch("https://store.steampowered.com/api/appdetails?appids="+id+"&cc="+region.toLowerCase(Locale.ROOT)+"&l=spanish",stop).body,id,region);
    }
    static Page fetch(String start,AtomicBoolean stop)throws Exception{
        String u=Prices.url(start);long deadline=SystemClock.elapsedRealtime()+35000;
        for(int hops=0;hops<=6;hops++){
            if(stop.get())throw new InterruptedException();
            HttpURLConnection h=(HttpURLConnection)new URL(u).openConnection();
            h.setInstanceFollowRedirects(false);h.setUseCaches(false);h.setConnectTimeout(10000);h.setReadTimeout(12500);
            h.setRequestProperty("User-Agent","Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36 Bajamar/1.0");
            h.setRequestProperty("Accept-Language","es-ES,es;q=0.9,en;q=0.7");h.setRequestProperty("Accept-Encoding","gzip");
            h.setRequestProperty("Accept","text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.7");
            try{
                int code=h.getResponseCode();
                if(code>=300&&code<400){String loc=h.getHeaderField("Location");if(loc==null)throw Prices.unread();u=Prices.url(new URL(new URL(u),loc).toString());continue;}
                if(code==401||code==403||code==429||code==503)throw new Prices.Problem("blocked","La tienda limita la consulta o está temporalmente indisponible (HTTP "+code+").");
                if(code==404||code==410)throw new Prices.Problem("store","La tienda ya no encuentra esta ficha.");
                if(code<200||code>=300)throw new Prices.Problem("store","La tienda ha respondido con HTTP "+code+".");
                InputStream source=h.getInputStream();if("gzip".equalsIgnoreCase(h.getContentEncoding()))source=new GZIPInputStream(source);
                ByteArrayOutputStream body=new ByteArrayOutputStream();
                try(InputStream in=source){byte[] b=new byte[16384];int n;while((n=in.read(b))!=-1){
                    if(stop.get())throw new InterruptedException();
                    if(SystemClock.elapsedRealtime()>deadline)throw new SocketTimeoutException();
                    if(body.size()+n>CAP)throw new Prices.Problem("store","La página es demasiado grande para procesarla en el móvil.");
                    body.write(b,0,n);
                }}
                Charset cs=StandardCharsets.UTF_8;String type=h.getContentType();if(type!=null){Matcher m=Pattern.compile("(?i)charset=([\\w-]+)").matcher(type);if(m.find())try{cs=Charset.forName(m.group(1));}catch(Exception ignored){}}
                return new Page(u,new String(body.toByteArray(),cs));
            }finally{h.disconnect();}
        }
        throw new Prices.Problem("store","La tienda ha encadenado demasiadas redirecciones.");
    }
    // Render public, JavaScript-built prices without exposing an app interface to the store.
    private static Prices.Quote render(Context c,String u,String plan,AtomicBoolean stop,Prices.Problem original)throws Exception{
        Handler main=new Handler(Looper.getMainLooper());BlockingQueue<String> pages=new LinkedBlockingQueue<>(4);
        AtomicBoolean closed=new AtomicBoolean();WebView[] active={null};
        String snapshot="(function(){if(!document.body)return '';var h=document.documentElement.cloneNode(true);h.querySelectorAll('script:not([type*=\"ld+json\"]),style,svg,noscript,iframe,img,video,link:not([rel=canonical])').forEach(function(e){e.remove()});return h.outerHTML.slice(0,3200000)})()";
        main.post(()->{
            if(closed.get())return;try{
                WebView w=new WebView(c.getApplicationContext());active[0]=w;
                WebSettings s=w.getSettings();s.setJavaScriptEnabled(true);s.setAllowFileAccess(false);s.setAllowContentAccess(false);s.setBlockNetworkImage(true);s.setDomStorageEnabled(true);
                s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);s.setCacheMode(WebSettings.LOAD_NO_CACHE);
                android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(w,false);
                w.setWebViewClient(new WebViewClient(){
                    @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return !"https".equalsIgnoreCase(r.getUrl().getScheme())||!Prices.host(u).equalsIgnoreCase(r.getUrl().getHost());}
                    @Override public boolean onRenderProcessGone(WebView v,RenderProcessGoneDetail d){closed.set(true);pages.offer("");return true;}
                    @Override public void onPageFinished(WebView v,String at){
                        try{if(!Prices.host(u).equals(Prices.host(at)))return;}catch(Exception e){return;}
                        for(long wait:new long[]{350,2100,5200})main.postDelayed(()->{if(!closed.get())v.evaluateJavascript(snapshot,raw->{
                            try{Object x=new JSONTokener(raw).nextValue();if(x instanceof String&&!((String)x).isEmpty())pages.offer((String)x);}catch(Exception ignored){}
                        });},wait);
                    }
                });w.loadUrl(u);
            }catch(RuntimeException|LinkageError e){pages.offer("");}
        });
        long end=SystemClock.elapsedRealtime()+15000;
        try{
            while(!stop.get()&&SystemClock.elapsedRealtime()<end){
                String html=pages.poll(400,TimeUnit.MILLISECONDS);if(html==null)continue;if(html.isEmpty())break;
                try{return Prices.page(html,u,plan);}catch(Prices.Problem p){if(!p.kind.equals("price")&&!p.kind.equals("plan"))throw p;}
            }
            if(stop.get())throw new InterruptedException();throw original;
        }finally{
            closed.set(true);main.removeCallbacksAndMessages(null);main.post(()->{if(active[0]!=null){active[0].destroy();active[0]=null;}});
        }
    }
}
