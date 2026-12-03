package es.ladera.preciovigia;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.*;
import android.util.TypedValue;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import org.json.*;
import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.regex.*;
import static es.ladera.preciovigia.Skin.*;

public final class MainActivity extends Activity {
    enum Screen {PRODUCTS,DROPS,SETTINGS,DETAIL,NEW,ADD,PLAN,RENAME}
    private Screen screen=Screen.PRODUCTS,parentTab=Screen.PRODUCTS;
    private long pid,lid;
    private Skin s;private Data db;
    private FrameLayout outer;
    private LinearLayout shell,header,body,bar,linksForm;
    private ScrollView scroll;private View fab;
    private EditText nameInput,planInput;private TextView error;
    private final List<Fields> fields=new ArrayList<>();
    private static final class Fields {LinearLayout box;EditText url,plan;View extra,show;}
    private String incoming="";
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Runnable redraw=()->{if(!isFinishing()&&!isDestroyed()&&!isForm()){int y=scroll.getScrollY();draw(false);scroll.post(()->scroll.scrollTo(0,y));}};
    private final Runnable observation=()->{main.removeCallbacks(redraw);main.postDelayed(redraw,100);};
    static String freq(int n){return n%1440==0?count(n/1440,"día","días"):n%60==0?count(n/60,"hora","horas"):count(n,"minuto","minutos");}
    static String count(int n,String one,String many){return n+" "+(n==1?one:many);}
    static String stamp(long t){return new SimpleDateFormat("d MMM · HH:mm",new Locale("es","ES")).format(new Date(t));}
    static String amount(JSONObject l){return Tracker.money(l.optString("price"),l.optString("iso"),l.optString("unit"));}
    boolean isForm(){return screen==Screen.NEW||screen==Screen.ADD||screen==Screen.PLAN||screen==Screen.RENAME;}
    boolean isTab(){return screen==Screen.PRODUCTS||screen==Screen.DROPS||screen==Screen.SETTINGS;}
    @Override protected void attachBaseContext(Context base){
        String mode=Tracker.prefs(base).getString("appearance","system");
        if(mode.equals("dark")||mode.equals("light")){
            android.content.res.Configuration config=new android.content.res.Configuration();
            config.fontScale=0;
            config.uiMode=mode.equals("dark")?android.content.res.Configuration.UI_MODE_NIGHT_YES:android.content.res.Configuration.UI_MODE_NIGHT_NO;
            base=base.createConfigurationContext(config);
        }
        super.attachBaseContext(base);
    }
    boolean isDark(){return (getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)==android.content.res.Configuration.UI_MODE_NIGHT_YES;}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);s=new Skin(this);db=Data.get(this);
        Tracker.channel(this);Tracker.schedule(this);
        Window w=getWindow();w.setStatusBarColor(s.PAPER);w.setNavigationBarColor(s.PAPER);
        outer=new FrameLayout(this);outer.setBackgroundColor(s.PAPER);shell=s.col();shell.setBackgroundColor(s.PAPER);
        int width=Math.min(getResources().getDisplayMetrics().widthPixels,s.dp(680));
        outer.addView(shell,new FrameLayout.LayoutParams(width,-1,Gravity.CENTER_HORIZONTAL));
        if(Build.VERSION.SDK_INT>=30){
            w.setDecorFitsSystemWindows(false);
            outer.setOnApplyWindowInsetsListener((v,i)->{android.graphics.Insets in=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());v.setPadding(in.left,in.top,in.right,in.bottom);return WindowInsets.CONSUMED;});
        }else{w.getDecorView().setSystemUiVisibility(isDark()?0:(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR));w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);}
        setContentView(outer);
        if(Build.VERSION.SDK_INT>=30)outer.post(()->{WindowInsetsController c=outer.getWindowInsetsController();int mask=WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;if(c!=null)c.setSystemBarsAppearance(isDark()?0:mask,mask);});
        if(state!=null){
            try{screen=Screen.valueOf(state.getString("screen"));parentTab=Screen.valueOf(state.getString("tab"));}catch(Exception ignored){}
            pid=state.getLong("pid");lid=state.getLong("lid");
        }
        draw(false);
        if(state!=null){restoreDraft(state);int y=state.getInt("scroll");scroll.post(()->scroll.scrollTo(0,y));}else handleIntent(getIntent());
    }
    void handleIntent(Intent i){
        if(i==null)return;
        if(i.hasExtra("product")){long p=i.getLongExtra("product",0);i.removeExtra("product");if(db.product(p)!=null){parentTab=Screen.PRODUCTS;go(Screen.DETAIL,p,0);}return;}
        if(!Intent.ACTION_SEND.equals(i.getAction()))return;
        String t=i.getStringExtra(Intent.EXTRA_TEXT);i.setAction(Intent.ACTION_MAIN);if(t==null)return;
        Matcher m=Pattern.compile("https?://[^\\s<>]+",Pattern.CASE_INSENSITIVE).matcher(t);if(!m.find())return;String u=m.group();
        List<JSONObject> all=db.products();if(all.isEmpty()){incoming=u;go(Screen.NEW,0,0);return;}
        String[] choices=new String[all.size()+1];choices[0]="Crear un producto";for(int n=0;n<all.size();n++)choices[n+1]=all.get(n).optString("name");
        new AlertDialog.Builder(this).setTitle("Guardar enlace en…").setItems(choices,(d,pos)->{incoming=u;if(pos==0)go(Screen.NEW,0,0);else go(Screen.ADD,all.get(pos-1).optLong("id"),0);}).setNegativeButton("Cancelar",null).show();
    }
    @Override protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);handleIntent(i);}
    @Override protected void onResume(){super.onResume();Tracker.observer=observation;if(!isForm())observation.run();Tracker.queue.execute(()->Tracker.notifyPending(getApplicationContext()));}
    @Override protected void onPause(){if(Tracker.observer==observation)Tracker.observer=null;super.onPause();}
    @Override protected void onDestroy(){main.removeCallbacksAndMessages(null);super.onDestroy();}
    @Override protected void onSaveInstanceState(Bundle b){
        super.onSaveInstanceState(b);b.putString("screen",screen.name());b.putString("tab",parentTab.name());b.putLong("pid",pid);b.putLong("lid",lid);b.putInt("scroll",scroll.getScrollY());
        if(isForm()){
            if(nameInput!=null)b.putString("draftName",nameInput.getText().toString());if(planInput!=null)b.putString("draftPlan",planInput.getText().toString());
            ArrayList<String> urls=new ArrayList<>(),plans=new ArrayList<>();ArrayList<Integer> open=new ArrayList<>();
            for(Fields f:fields){urls.add(f.url.getText().toString());plans.add(f.plan.getText().toString());open.add(f.extra.getVisibility()==View.VISIBLE?1:0);}
            b.putStringArrayList("urls",urls);b.putStringArrayList("plans",plans);b.putIntegerArrayList("openPlans",open);
        }
    }
    void restoreDraft(Bundle b){
        if(!isForm())return;if(nameInput!=null&&b.containsKey("draftName"))nameInput.setText(b.getString("draftName"));if(planInput!=null&&b.containsKey("draftPlan"))planInput.setText(b.getString("draftPlan"));
        ArrayList<String> us=b.getStringArrayList("urls"),ps=b.getStringArrayList("plans");ArrayList<Integer> open=b.getIntegerArrayList("openPlans");
        if(us==null||ps==null||linksForm==null)return;
        for(int i=0;i<us.size();i++){if(i>=fields.size())appendFields("","",true);Fields f=fields.get(i);f.url.setText(us.get(i));f.plan.setText(ps.get(i));if(open!=null&&open.get(i)==1)showPlan(f,false);}
    }
    void go(Screen to,long prod,long link){
        if(isTab())parentTab=screen;
        if(isForm()&&getCurrentFocus()!=null)((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(getCurrentFocus().getWindowToken(),0);
        pid=prod;lid=link;screen=to;if(isTab())parentTab=to;draw(true);
    }
    @Override public void onBackPressed(){
        if(screen==Screen.DETAIL||screen==Screen.NEW){go(parentTab,0,0);return;}
        if(isForm()){go(Screen.DETAIL,pid,0);return;}
        if(screen!=Screen.PRODUCTS){go(Screen.PRODUCTS,0,0);return;}super.onBackPressed();
    }
    void draw(boolean animate){
        if(fab!=null){outer.removeView(fab);fab=null;}
        shell.removeAllViews();nameInput=null;planInput=null;error=null;linksForm=null;fields.clear();
        header=s.row();s.pad(header,21,9,21,7);header.setMinimumHeight(s.dp(65));s.full(shell,header);
        scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);scroll.setFillViewport(false);shell.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        body=s.col();body.setFocusableInTouchMode(true);s.pad(body,22,10,22,28);scroll.addView(body,new ScrollView.LayoutParams(-1,-2));makeHeader();
        switch(screen){case PRODUCTS:products();break;case DROPS:history();break;case SETTINGS:settings();break;case DETAIL:detail();break;default:form();}
        if(isTab())bottom();
        if(screen==Screen.PRODUCTS&&!db.products().isEmpty())addFab();
        if(animate){body.setAlpha(.2f);body.setTranslationY(s.dp(5));body.animate().alpha(1).translationY(0).setDuration(150).start();}
    }
    void makeHeader(){
        if(isTab()){
            View mark=s.icon("brand",s.MINT,23);mark.setBackground(s.bg(s.HERO,10,0));header.addView(mark,s.lp(35,35));s.gap(header,9);s.flex(header,s.text("Bajamar",29,760,s.INK));
            if(screen==Screen.PRODUCTS&&!db.links(0,0).isEmpty())header.addView(s.iconButton("refresh","Revisar todos los precios",()->check(0,0)),s.lp(44,44));
        }else{
            header.addView(s.iconButton("back","Volver",this::onBackPressed),s.lp(44,44));
            String t=screen==Screen.DETAIL?"Producto":screen==Screen.NEW?"Nuevo producto":screen==Screen.ADD?"Añadir enlace":screen==Screen.PLAN?"Plan o variante":"Editar nombre";
            TextView mid=s.text(t,15,650,s.INK);mid.setGravity(Gravity.CENTER);s.flex(header,mid);
            if(screen==Screen.DETAIL)header.addView(s.iconButton("more","Opciones del producto",this::productMenu),s.lp(44,44));else header.addView(new View(this),s.lp(44,44));
        }
    }
    void bottom(){
        View line=new View(this);line.setBackgroundColor(s.LINE);shell.addView(line,new LinearLayout.LayoutParams(-1,1));
        bar=s.row();s.pad(bar,10,5,10,5);bar.setMinimumHeight(s.dp(64));s.full(shell,bar);
        tab(Screen.PRODUCTS,"Productos","products");tab(Screen.DROPS,"Bajadas","down");tab(Screen.SETTINGS,"Ajustes","settings");
    }
    void tab(Screen path,String label,String icon){
        int color=screen==path?s.DEEP:s.MUTED;LinearLayout c=s.col();c.setGravity(Gravity.CENTER);c.setMinimumHeight(s.dp(52));c.setBackground(s.tap(Color.TRANSPARENT,14,0));
        View g=s.icon(icon,color,20);if(screen==path)g.setBackground(s.bg(s.TAB_SELECTED,18,0));c.addView(g,s.lp(54,27));s.gap(c,2);TextView caption=s.text(label,11,620,color);caption.setGravity(Gravity.CENTER);s.full(c,caption);s.click(c,label,()->go(path,0,0));c.setSelected(screen==path);s.flex(bar,c);
    }
    void heading(String title,String summary){
        s.gap(body,7);s.full(body,s.text(title,33,700,s.INK));if(!summary.isEmpty()){s.gap(body,5);s.full(body,s.text(summary,14,450,s.MUTED));}s.gap(body,21);
    }
    void subsection(String label){s.gap(body,21);s.full(body,s.text(label,20,680,s.INK));s.gap(body,11);}
    void addText(LinearLayout into,String t,int sz,int weight,int color){s.full(into,s.text(t,sz,weight,color));}
    void spacer(LinearLayout into,int n){s.gap(into,n);}
    void addCard(LinearLayout c){s.full(body,c);spacer(body,10);}
    void blank(String title,String msg,String which){
        LinearLayout c=s.card(s.EMPTY_SURFACE);c.setGravity(Gravity.CENTER);s.pad(c,22,25,22,25);
        View g=s.icon(which,s.DEEP,23);g.setBackground(s.bg(s.BADGE,14,0));c.addView(g,s.lp(44,44));spacer(c,10);TextView t=s.text(title,20,690,s.INK);t.setGravity(Gravity.CENTER);c.addView(t);
        spacer(c,6);TextView sub=s.text(msg,14,440,s.MUTED);sub.setGravity(Gravity.CENTER);s.full(c,sub);addCard(c);
    }
    void autoRow(){
        LinearLayout c=s.row();s.pad(c,13,12,12,12);c.setMinimumHeight(s.dp(64));c.setBackground(s.tap(s.CARD,16,s.LINE));boolean enabled=Tracker.enabled(this);
        View g=s.icon(enabled?"clock":"pause",s.DEEP,19);g.setBackground(s.bg(s.LIGHT,11,0));c.addView(g,s.lp(37,37));s.gap(c,11);
        LinearLayout copy=s.col();addText(copy,enabled?"Revisión automática":"Revisión en pausa",14,650,s.INK);spacer(copy,1);addText(copy,enabled?"Cada "+freq(Tracker.minutes(this)):"Activar en Ajustes",12,450,s.MUTED);
        s.flex(c,copy);c.addView(s.icon("arrow",s.MUTED,16),s.lp(20,30));s.click(c,"Configurar revisión automática",()->go(Screen.SETTINGS,0,0));s.full(body,c);
    }
    void products(){
        List<JSONObject> products=db.products(),links=db.links(0,0);
        heading("Mis productos",count(products.size(),"producto","productos")+" · "+count(links.size(),"enlace","enlaces"));
        if(products.isEmpty()){
            LinearLayout panel=s.col();panel.setBackground(s.bg(s.WELCOME,22,s.LINE));panel.setClipToOutline(true);
            panel.addView(new Skin.Artwork(this),s.lp(-1,151));LinearLayout copy=s.col();s.pad(copy,20,20,20,22);s.full(panel,copy);
            addText(copy,"Sigue tu primer producto",23,690,s.INK);spacer(copy,7);addText(copy,"Pega el enlace de una tienda y recibe un aviso cuando baje de precio. Puedes añadir más tiendas al mismo producto.",14,450,s.MUTED);
            spacer(copy,17);copy.addView(s.button("Añadir producto","plus",true,()->go(Screen.NEW,0,0)),s.lp(-2,-2));addCard(panel);spacer(body,4);autoRow();return;
        }
        s.pad(body,22,10,22,96);statusPill(links);spacer(body,14);
        Map<Long,JSONObject> lastDrop=new HashMap<>();for(JSONObject e:db.events(0)){long k=e.optLong("lid");if(!lastDrop.containsKey(k))lastDrop.put(k,e);}
        Map<Long,List<JSONObject>> byId=new HashMap<>();
        for(JSONObject l:links){long p=l.optLong("pid");if(!byId.containsKey(p))byId.put(p,new ArrayList<>());byId.get(p).add(l);}
        for(JSONObject p:products){
            long id=p.optLong("id");List<JSONObject> ls=byId.get(id);if(ls==null)ls=Collections.emptyList();
            LinearLayout c=s.card(s.CARD);c.setBackground(s.tap(s.CARD,18,s.LINE));
            LinearLayout row=s.row();JSONObject b=best(ls);View icon;
            if(b!=null)icon=shopBadge(b.optString("shop"));else{icon=s.icon("tag",s.DEEP,18);icon.setBackground(s.bg(s.LIGHT,11,0));}
            row.addView(icon,s.lp(38,38));s.gap(row,11);
            LinearLayout names=s.col();addText(names,p.optString("name"),17,660,s.INK);addText(names,count(ls.size(),"enlace","enlaces"),12,450,s.MUTED);s.flex(row,names);
            row.addView(s.icon("arrow",s.MUTED,16),s.lp(20,30));s.full(c,row);
            if(b!=null){
                spacer(c,12);LinearLayout pr=s.row();s.flex(pr,s.text(amount(b),24,680,s.INK));
                JSONObject d=lastDrop.get(b.optLong("id"));
                String dt=(d!=null&&System.currentTimeMillis()-d.optLong("at")<14*86400000L&&d.optString("new_price").equals(b.optString("price")))?dropText(d):"";
                if(!dt.isEmpty())pr.addView(chip(dt),s.lp(-2,-2));s.full(c,pr);
                addText(c,(ls.size()>1?"Mejor precio · ":"")+b.optString("shop"),12,450,s.MUTED);
            }
            else{spacer(c,10);addText(c,mixed(ls)?"Distintas monedas o periodos":ls.isEmpty()?"Añade una tienda":anyIssue(ls)?"Revisa el estado de los enlaces":"Pendiente de la primera lectura",13,470,s.MUTED);}
            s.click(c,p.optString("name")+(b==null?"":", "+amount(b)),()->go(Screen.DETAIL,id,0));addCard(c);
        }
    }
    static String ago(long t){
        long m=(System.currentTimeMillis()-t)/60000;
        if(m<1)return "ahora mismo";if(m<60)return "hace "+m+" min";if(m<1440)return "hace "+(m/60)+" h";return "el "+stamp(t);
    }
    String dropText(JSONObject e){
        try{
            BigDecimal o=new BigDecimal(e.optString("old_price")),n=new BigDecimal(e.optString("new_price")),d=o.subtract(n);
            if(d.signum()<=0||o.signum()<=0)return "";
            String pct=d.multiply(BigDecimal.valueOf(100)).divide(o,1,java.math.RoundingMode.HALF_UP).toPlainString().replace('.',',');
            return "−"+Tracker.money(d.toPlainString(),e.optString("iso"),"")+" · −"+pct+" %";
        }catch(RuntimeException x){return "";}
    }
    TextView chip(String t){
        TextView x=s.text(t,12,680,s.DROP);x.setBackground(s.bg(s.DROP_BG,8,0));s.pad(x,9,4,9,4);return x;
    }
    TextView shopBadge(String shop){
        TextView badge=s.text(mark(shop),15,740,s.INK);badge.setGravity(Gravity.CENTER);
        int color=shop.equals("PcComponentes")?s.SHOP_PEACH:shop.equals("Amazon")?s.SHOP_GOLD:shop.equals("PlayStation Store")?s.SHOP_VIOLET:shop.equals("Steam")?s.SHOP_BLUE:s.LIGHT;
        badge.setBackground(s.bg(color,11,0));return badge;
    }
    void statusPill(List<JSONObject> links){
        long last=0;for(JSONObject l:links)last=Math.max(last,l.optLong("checked"));
        boolean busy=Tracker.active.get()>0,on=Tracker.enabled(this);
        String text;
        if(busy)text="Revisando precios…";
        else{text=on?"Cada "+freq(Tracker.minutes(this)):"Revisión en pausa";if(last>0)text+=" · revisado "+ago(last);}
        LinearLayout c=s.row();s.pad(c,12,9,14,9);c.setMinimumHeight(s.dp(40));c.setBackground(s.tap(s.LIGHT,20,0));
        c.addView(s.icon(busy?"refresh":on?"clock":"pause",s.DEEP,16),s.lp(18,18));s.gap(c,8);
        c.addView(s.text(text,13,560,s.MUTED),s.lp(-2,-2));
        s.click(c,"Configurar revisión automática",()->go(Screen.SETTINGS,0,0));body.addView(c,s.lp(-2,-2));
    }
    void addFab(){
        LinearLayout f=s.row();f.setGravity(Gravity.CENTER);s.pad(f,18,0,22,0);f.setMinimumHeight(s.dp(56));f.setBackground(s.tap(s.PRIMARY,18,0));
        f.addView(s.icon("plus",s.ON_PRIMARY,22),s.lp(22,22));s.gap(f,8);f.addView(s.text("Añadir",16,680,s.ON_PRIMARY),s.lp(-2,-2));
        s.click(f,"Añadir producto",()->go(Screen.NEW,0,0));f.setElevation(s.dp(4));
        FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.END);p.setMargins(0,0,s.dp(20),s.dp(81));
        outer.addView(f,p);fab=f;
    }
    boolean anyIssue(List<JSONObject> ls){for(JSONObject l:ls)if(!l.optString("status").equals("pending")&&!l.optString("status").equals("ok"))return true;return false;}
    boolean mixed(List<JSONObject> ls){String key=null;for(JSONObject l:ls){if(!l.optString("status").equals("ok"))continue;String v=l.optString("iso")+"|"+l.optString("unit");if(key==null)key=v;else if(!key.equals(v))return true;}return false;}
    JSONObject best(List<JSONObject> ls){
        if(mixed(ls))return null;JSONObject b=null;
        for(JSONObject l:ls)if(l.optString("status").equals("ok")&&l.has("price")&&(b==null||new BigDecimal(l.optString("price")).compareTo(new BigDecimal(b.optString("price")))<0))b=l;
        return b;
    }
    void detail(){
        JSONObject p=db.product(pid);if(p==null){blank("Producto eliminado","Ya no está en tu lista de seguimiento.","tag");return;}
        List<JSONObject> links=db.links(pid,0);heading(p.optString("name"),count(links.size(),"enlace en seguimiento","enlaces en seguimiento"));JSONObject b=best(links);
        if(b!=null){
            LinearLayout hero=s.col();hero.setBackground(s.bg(s.HERO,20,0));s.pad(hero,20,18,20,18);addText(hero,links.size()>1?"Mejor precio comprobado":"Precio comprobado",13,530,s.HERO_TEXT);spacer(hero,5);addText(hero,amount(b),37,690,s.WHITE);spacer(hero,5);
            addText(hero,b.optString("shop")+(b.optString("plan").isEmpty()?"":" · "+b.optString("plan")),14,530,s.HERO_TEXT);s.full(body,hero);spacer(body,12);
        }else if(mixed(links)){addText(body,"Cada tienda muestra su moneda y su periodo de cobro.",14,450,s.MUTED);spacer(body,12);}
        LinearLayout actions=s.row();s.flex(actions,s.button("Añadir enlace","plus",true,()->go(Screen.ADD,pid,0)));if(!links.isEmpty()){s.gap(actions,8);s.flex(actions,s.button(Tracker.active.get()>0?"Revisando…":"Revisar","refresh",false,()->check(pid,0)));}s.full(body,actions);
        subsection("Tiendas");for(JSONObject l:links)linkCard(l);
        if(links.isEmpty())blank("Añade una tienda","Pega el enlace del artículo o de la suscripción que quieres seguir.","tag");
        List<JSONObject> ev=db.events(pid);if(!ev.isEmpty()){subsection("Últimas bajadas");for(int i=0;i<Math.min(5,ev.size());i++)event(ev.get(i),false);}
    }
    String mark(String name){return name.equals("Amazon")?"a":name.equals("PcComponentes")?"Pc":name.equals("PlayStation Store")?"PS":name.equals("Spotify")?"Sp":name.equals("Steam")?"St":name.substring(0,Math.min(2,name.length())).toUpperCase(Locale.ROOT);}
    void linkCard(JSONObject l){
        long id=l.optLong("id");String shop=l.optString("shop"),plan=l.optString("plan"),status=l.optString("status");
        LinearLayout c=s.card(s.CARD),r=s.row();r.addView(shopBadge(shop),s.lp(36,36));s.gap(r,9);LinearLayout n=s.col();addText(n,shop,16,680,s.INK);
        TextView addr=s.text(plan.isEmpty()?l.optString("url").replaceFirst("^https://",""):plan,12,450,s.MUTED);addr.setSingleLine(true);addr.setEllipsize(TextUtils.TruncateAt.END);s.full(n,addr);s.flex(r,n);
        r.addView(s.iconButton("more","Opciones de "+shop,()->linkMenu(l)),s.lp(44,44));s.full(c,r);
        if(l.has("price")){spacer(c,12);addText(c,amount(l),25,680,s.INK);addText(c,(status.equals("ok")?"Comprobado":"Último precio válido")+" · "+stamp(l.optLong("seen")),12,450,s.MUTED);}
        else if(status.equals("pending")){spacer(c,9);addText(c,"Pendiente de la primera lectura",14,460,s.MUTED);}
        if(!l.optString("message").isEmpty()){
            spacer(c,10);TextView err=s.text(l.optString("message")+"\nIntento · "+stamp(l.optLong("checked")),13,480,s.WARN);err.setBackground(s.bg(s.WARN_BG,10,0));s.pad(err,11,9,11,9);s.full(c,err);
        }
        if(status.equals("choice")||status.equals("plan")||status.equals("price")){spacer(c,7);s.full(c,s.button("Indicar plan o variante","",false,()->go(Screen.PLAN,pid,id)));}
        spacer(c,12);s.full(c,s.button("Abrir tienda","external",false,()->open(l.optString("url"))));addCard(c);
    }
    void check(long p,long l){if(Tracker.active.get()>0){note("Hay una revisión en curso.");return;}Tracker.now(this,p,l);note("Revisión iniciada");}
    void history(){
        List<JSONObject> ev=db.events(0);heading("Bajadas",ev.isEmpty()?"Historial de avisos":count(ev.size(),"bajada registrada","bajadas registradas"));
        if(ev.isEmpty()){blank("Aún no hay bajadas","Aquí verás qué tienda ha bajado el precio y cuánto costaba antes.","down");return;}
        String last="";for(JSONObject e:ev){String day=new SimpleDateFormat("d 'de' MMMM",new Locale("es","ES")).format(new Date(e.optLong("at")));if(!last.equals(day)){spacer(body,5);addText(body,day,13,640,s.MUTED);spacer(body,8);last=day;}event(e,true);}
    }
    void event(JSONObject e,boolean linked){
        LinearLayout c=s.card(s.CARD);if(linked)c.setBackground(s.tap(s.CARD,18,s.LINE));
        LinearLayout top=s.row();View g=s.icon("down",s.DROP,19);g.setBackground(s.bg(s.DROP_BG,10,0));top.addView(g,s.lp(35,35));s.gap(top,10);
        LinearLayout n=s.col();addText(n,linked?e.optString("name"):e.optString("shop"),16,660,s.INK);
        String sub=linked?e.optString("shop"):"Bajada de precio";if(!e.optString("plan").isEmpty())sub+=" · "+e.optString("plan");addText(n,sub,13,440,s.MUTED);s.flex(top,n);s.full(c,top);spacer(c,10);
        String iso=e.optString("iso"),unit=e.optString("unit"),old=Tracker.money(e.optString("old_price"),iso,unit),now=Tracker.money(e.optString("new_price"),iso,unit);
        android.text.SpannableStringBuilder sb=new android.text.SpannableStringBuilder();
        sb.append(old);sb.setSpan(new android.text.style.StrikethroughSpan(),0,sb.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.setSpan(new android.text.style.ForegroundColorSpan(s.MUTED),0,sb.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.setSpan(new android.text.style.RelativeSizeSpan(.78f),0,sb.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        int from=sb.length();sb.append("  →  ").append(now);
        sb.setSpan(new android.text.style.ForegroundColorSpan(s.DROP),from+5,sb.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        TextView amounts=s.text("",21,700,s.INK);amounts.setText(sb);s.full(c,amounts);
        String drop=dropText(e);if(!drop.isEmpty()){spacer(c,8);c.addView(chip(drop),s.lp(-2,-2));}
        spacer(c,6);addText(c,stamp(e.optLong("at")),12,450,s.MUTED);
        if(linked)s.click(c,e.optString("name")+", "+old+" a "+now,()->go(Screen.DETAIL,e.optLong("pid"),0));addCard(c);
    }
    void settings(){
        heading("Ajustes","Apariencia, revisiones y avisos.");
        LinearLayout appearance=s.card(s.CARD);addText(appearance,"Apariencia",19,680,s.INK);spacer(appearance,10);
        String[] modes={"system","light","dark"},labels={"Sistema","Claro","Oscuro"};
        String current=Tracker.prefs(this).getString("appearance","system");
        LinearLayout options=s.row();
        for(int i=0;i<modes.length;i++){
            String mode=modes[i];boolean active=mode.equals(current);
            TextView pick=s.text(labels[i],14,active?680:560,s.DEEP);pick.setGravity(Gravity.CENTER);pick.setMinHeight(s.dp(44));
            pick.setBackground(s.tap(active?s.SELECTED:s.CARD,10,active?s.SELECTED_EDGE:s.LINE));
            s.click(pick,labels[i],()->{if(!mode.equals(current)){Tracker.prefs(this).edit().putString("appearance",mode).apply();recreate();}});
            if(i>0)s.gap(options,6);s.flex(options,pick);
        }
        s.full(appearance,options);addCard(appearance);
        LinearLayout c=s.card(s.CARD),r=s.row(),copy=s.col();addText(copy,"Revisión automática",19,680,s.INK);addText(copy,Tracker.enabled(this)?"Activada":"En pausa",13,460,s.MUTED);s.flex(r,copy);
        Switch sw=new Switch(this);sw.setContentDescription("Revisión automática");sw.setChecked(Tracker.enabled(this));r.addView(sw,s.lp(-2,46));s.full(c,r);
        sw.setOnCheckedChangeListener((btn,on)->applySchedule(on,Tracker.minutes(this)));spacer(c,13);View line=new View(this);line.setBackgroundColor(s.LINE);c.addView(line,new LinearLayout.LayoutParams(-1,1));spacer(c,15);
        addText(c,"Frecuencia",16,670,s.INK);addText(c,"Cada "+freq(Tracker.minutes(this)),14,470,s.MUTED);spacer(c,10);
        int[] periods={15,30,60,180,360,720,1440,0};
        for(int row=0;row<2;row++){
            LinearLayout choices=s.row();
            for(int j=0;j<4;j++){int n=periods[row*4+j];boolean active=n==Tracker.minutes(this)||(n==0&&!Arrays.asList(15,30,60,180,360,720,1440).contains(Tracker.minutes(this)));
                TextView b=s.text(n==0?"Otra…":n<60?n+" min":n/60+" h",14,active?680:560,s.DEEP);b.setGravity(Gravity.CENTER);b.setMinHeight(s.dp(42));b.setBackground(s.tap(active?s.SELECTED:s.CARD,10,active?s.SELECTED_EDGE:s.LINE));s.click(b,n==0?"Otra frecuencia":freq(n),()->{if(n==0)customPeriod();else applySchedule(Tracker.enabled(this),n);});
                if(j>0)s.gap(choices,6);s.flex(choices,b);
            }s.full(c,choices);spacer(c,6);
        }
        addText(c,"Android puede aplazar una revisión mientras el móvil está en reposo o sin conexión.",13,440,s.MUTED);addCard(c);
        LinearLayout a=s.card(s.CARD),row2=s.row();View bell=s.icon("bell",s.DEEP,22);bell.setBackground(s.bg(s.LIGHT,11,0));row2.addView(bell,s.lp(38,38));s.gap(row2,10);LinearLayout b=s.col();
        addText(b,"Notificaciones",16,660,s.INK);addText(b,Tracker.allowed(this)?"Permitidas":"Pendientes de permiso",13,450,s.MUTED);s.flex(row2,b);
        if(!Tracker.allowed(this))row2.addView(s.button("Activar","",false,()->permission(true)));else row2.addView(s.icon("check",s.DROP,21),s.lp(32,32));s.full(a,row2);addCard(a);
        LinearLayout info=s.card(s.EMPTY_SURFACE);addText(info,"Qué precio se compara",16,660,s.INK);spacer(info,7);addText(info,"Cada enlace se compara con su último precio público válido en la misma moneda y para el mismo plan. El envío, los cupones personales y los descuentos al iniciar sesión pueden variar.",13,440,s.MUTED);addCard(info);
    }
    void applySchedule(boolean on,int n){try{Tracker.configure(this,on,n);draw(false);}catch(RuntimeException e){note(e.getMessage());}}
    void customPeriod(){
        EditText input=new EditText(this);input.setInputType(InputType.TYPE_CLASS_NUMBER);input.setSingleLine(true);input.setText(""+Tracker.minutes(this));input.selectAll();input.setContentDescription("Intervalo en minutos");
        LinearLayout box=s.col();s.pad(box,21,8,21,0);addText(box,"Entre 15 minutos y 7 días.",14,450,s.MUTED);s.full(box,input);
        AlertDialog d=new AlertDialog.Builder(this).setTitle("Intervalo en minutos").setView(box).setNegativeButton("Cancelar",null).setPositiveButton("Guardar",null).create();
        d.setOnShowListener(x->d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{int n=Integer.parseInt(input.getText().toString());if(n<15||n>10080)throw new NumberFormatException();d.dismiss();applySchedule(Tracker.enabled(this),n);}catch(Exception e){input.setError("Introduce entre 15 y 10.080 minutos.");}}));d.show();
    }
    void permission(boolean explicit){
        if(Tracker.allowed(this))return;
        boolean asked=Tracker.prefs(this).getBoolean("asked",false);
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED&&(!asked||shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS))){
            Tracker.prefs(this).edit().putBoolean("asked",true).apply();requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},13);
        }else if(explicit)startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));
    }
    @Override public void onRequestPermissionsResult(int code,String[] p,int[] res){super.onRequestPermissionsResult(code,p,res);observation.run();Tracker.queue.execute(()->Tracker.notifyPending(getApplicationContext()));}
    EditText input(LinearLayout box,String label,String hint,String value,boolean url){
        addText(box,label,14,640,s.INK);spacer(box,6);EditText t=new EditText(this);t.setSingleLine(true);
        t.setInputType(url?InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI:InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        t.setFilters(new InputFilter[]{new InputFilter.LengthFilter(url?4000:140)});t.setTextSize(16);t.setTypeface(s.font(450));t.setTextColor(s.INK);t.setHintTextColor(s.HINT);t.setHint(hint);t.setText(value);t.setContentDescription(label);t.setSelectAllOnFocus(false);
        android.graphics.drawable.StateListDrawable bg=new android.graphics.drawable.StateListDrawable();bg.addState(new int[]{android.R.attr.state_focused},s.bg(s.CARD,12,s.DEEP));bg.addState(new int[]{},s.bg(s.CARD,12,s.INPUT_EDGE));t.setBackground(bg);s.pad(t,12,8,12,8);t.setMinHeight(s.dp(48));s.full(box,t);return t;
    }
    void form(){
        JSONObject prod=pid==0?null:db.product(pid);String subtitle=prod==null?"":prod.optString("name");
        if(screen==Screen.NEW||screen==Screen.ADD){
            heading(screen==Screen.NEW?"Añadir producto":"Añadir enlace",screen==Screen.NEW?"Agrupa aquí los enlaces del mismo artículo o suscripción.":subtitle);
            if(screen==Screen.NEW){nameInput=input(body,"Nombre del producto (opcional)","Se leerá de la ficha","",false);spacer(body,17);}
            linksForm=s.col();s.full(body,linksForm);appendFields(incoming,"",false);incoming="";
            if(screen==Screen.NEW){spacer(body,12);s.full(body,s.button("Añadir otro enlace","plus",false,()->{appendFields("","",true);Fields f=fields.get(fields.size()-1);f.url.requestFocus();scroll.post(()->scroll.smoothScrollTo(0,f.box.getTop()+linksForm.getTop()));}));}
        }else if(screen==Screen.RENAME){heading("Editar nombre","");nameInput=input(body,"Nombre del producto","Nombre",subtitle,false);}
        else{
            List<JSONObject> l=db.links(0,lid);JSONObject t=l.isEmpty()?new JSONObject():l.get(0);heading("Plan o variante",t.optString("shop"));planInput=input(body,"Nombre exacto (opcional)","Ej. Individual",t.optString("plan"),false);
            spacer(body,7);addText(body,"Al cambiarlo, la siguiente lectura establece un nuevo precio inicial. Deja el campo vacío para seguir la oferta principal.",13,450,s.MUTED);
        }
        error=s.text("",14,530,s.RED);error.setVisibility(View.GONE);s.full(body,error);spacer(body,19);
        String label=screen==Screen.NEW?"Guardar producto":screen==Screen.ADD?"Guardar enlace":screen==Screen.PLAN?"Guardar y revisar":"Guardar nombre";
        s.full(body,s.button(label,"check",true,this::saveForm));
    }
    void appendFields(String url,String plan,boolean extra){
        Fields f=new Fields();f.box=s.col();if(extra){spacer(f.box,13);LinearLayout r=s.row();s.flex(r,s.text("Otro enlace",16,670,s.INK));r.addView(s.iconButton("close","Quitar este enlace",()->{linksForm.removeView(f.box);fields.remove(f);}),s.lp(42,42));s.full(f.box,r);}
        f.url=input(f.box,"Enlace de la tienda","https://…",url,true);
        TextView more=s.text("+ Indicar un plan o variante",13,640,s.DEEP);more.setMinHeight(s.dp(42));more.setGravity(Gravity.CENTER_VERTICAL);s.click(more,"Indicar un plan o variante",()->showPlan(f,true));f.show=more;s.full(f.box,more);
        LinearLayout extraFields=s.col();spacer(extraFields,10);f.plan=input(extraFields,"Nombre del plan o variante (opcional)","Ej. Individual",plan,false);spacer(extraFields,5);addText(extraFields,"Copia el nombre tal como aparece junto al precio en la tienda.",12,450,s.MUTED);s.full(f.box,extraFields);f.extra=extraFields;
        boolean open=!plan.isEmpty();f.extra.setVisibility(open?View.VISIBLE:View.GONE);f.show.setVisibility(open?View.GONE:View.VISIBLE);fields.add(f);s.full(linksForm,f.box);
    }
    void showPlan(Fields f,boolean focus){f.show.setVisibility(View.GONE);f.extra.setVisibility(View.VISIBLE);if(focus)f.plan.requestFocus();}
    void saveForm(){
        try{
            if(screen==Screen.NEW||screen==Screen.ADD){
                List<String[]> inputs=new ArrayList<>();for(Fields f:fields){
                    if(f.url.getText().toString().trim().isEmpty()){f.url.setError("Introduce un enlace.");f.url.requestFocus();return;}
                    String url=Prices.url(f.url.getText().toString());inputs.add(new String[]{url,f.plan.getText().toString()});
                }
                boolean fresh=screen==Screen.NEW;long prod=pid,link=0;
                if(fresh)prod=db.create(nameInput.getText().toString(),inputs);
                else link=db.add(pid,inputs.get(0)[0],inputs.get(0)[1]);
                Tracker.schedule(this);Tracker.now(this,fresh?prod:0,link);go(Screen.DETAIL,prod,0);
                if(fresh&&!Tracker.prefs(this).getBoolean("asked",false))permission(false);
            }else if(screen==Screen.RENAME){db.rename(pid,nameInput.getText().toString());go(Screen.DETAIL,pid,0);}
            else {db.setPlan(lid,planInput.getText().toString());Tracker.now(this,0,lid);go(Screen.DETAIL,pid,0);}
        }catch(IllegalArgumentException|IllegalStateException ex){if(error!=null){error.setText(ex.getMessage());error.setVisibility(View.VISIBLE);}else note(ex.getMessage());}
    }
    void productMenu(){
        new AlertDialog.Builder(this).setTitle("Opciones del producto").setItems(new String[]{"Editar nombre","Eliminar producto"},(d,i)->{if(i==0)go(Screen.RENAME,pid,0);else confirm(true,pid);}).setNegativeButton("Cerrar",null).show();
    }
    void linkMenu(JSONObject l){
        new AlertDialog.Builder(this).setTitle(l.optString("shop")).setItems(new String[]{"Abrir tienda","Revisar este enlace","Editar plan o variante","Eliminar enlace"},(d,i)->{
            long id=l.optLong("id");if(i==0)open(l.optString("url"));else if(i==1)check(0,id);else if(i==2)go(Screen.PLAN,pid,id);else confirm(false,id);
        }).setNegativeButton("Cerrar",null).show();
    }
    void confirm(boolean product,long id){
        new AlertDialog.Builder(this).setTitle(product?"¿Eliminar producto?":"¿Eliminar enlace?").setMessage(product?"Se eliminarán el producto, sus enlaces y sus avisos guardados.":"Se eliminarán este enlace y sus avisos guardados.")
                .setNegativeButton("Cancelar",null).setPositiveButton("Eliminar",(d,i)->{db.remove(product,id);Tracker.schedule(this);if(product)go(Screen.PRODUCTS,0,0);else draw(false);}).show();
    }
    void open(String url){try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(Prices.url(url))));}catch(ActivityNotFoundException e){note("No hay un navegador disponible.");}}
    void note(String msg){Toast.makeText(this,msg,Toast.LENGTH_SHORT).show();}
}
