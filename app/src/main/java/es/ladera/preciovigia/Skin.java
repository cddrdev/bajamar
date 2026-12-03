package es.ladera.preciovigia;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.util.SparseArray;
import android.view.*;
import android.widget.*;
import java.util.*;

final class Skin {
    final Context ctx;
    final SparseArray<Typeface> fonts=new SparseArray<>();
    final int PAPER, CARD, INK, DEEP, MUTED, LINE, LIGHT, MINT, WHITE, WARN, WARN_BG, RED, HERO, PRIMARY, ON_PRIMARY, ICON_BUTTON, OUTLINE, TAB_SELECTED, EMPTY_SURFACE, BADGE, WELCOME, HERO_TEXT, SHOP_PEACH, SHOP_GOLD, SHOP_VIOLET, SHOP_BLUE, SELECTED, SELECTED_EDGE, HINT, INPUT_EDGE, DROP, DROP_BG;
    Skin(Context c){
        ctx=c;
        PAPER=c.getColor(R.color.bm_paper);
        CARD=c.getColor(R.color.bm_card);
        INK=c.getColor(R.color.bm_ink);
        DEEP=c.getColor(R.color.bm_deep);
        MUTED=c.getColor(R.color.bm_muted);
        LINE=c.getColor(R.color.bm_line);
        LIGHT=c.getColor(R.color.bm_light);
        MINT=c.getColor(R.color.bm_mint);
        WHITE=c.getColor(R.color.bm_white);
        WARN=c.getColor(R.color.bm_warn);
        WARN_BG=c.getColor(R.color.bm_warn_bg);
        RED=c.getColor(R.color.bm_red);
        HERO=c.getColor(R.color.bm_hero);
        PRIMARY=c.getColor(R.color.bm_primary);
        ON_PRIMARY=c.getColor(R.color.bm_on_primary);
        ICON_BUTTON=c.getColor(R.color.bm_icon_button);
        OUTLINE=c.getColor(R.color.bm_outline);
        TAB_SELECTED=c.getColor(R.color.bm_tab_selected);
        EMPTY_SURFACE=c.getColor(R.color.bm_empty_surface);
        BADGE=c.getColor(R.color.bm_badge);
        WELCOME=c.getColor(R.color.bm_welcome);
        HERO_TEXT=c.getColor(R.color.bm_hero_text);
        SHOP_PEACH=c.getColor(R.color.bm_shop_peach);
        SHOP_GOLD=c.getColor(R.color.bm_shop_gold);
        SHOP_VIOLET=c.getColor(R.color.bm_shop_violet);
        SHOP_BLUE=c.getColor(R.color.bm_shop_blue);
        SELECTED=c.getColor(R.color.bm_selected);
        SELECTED_EDGE=c.getColor(R.color.bm_selected_edge);
        HINT=c.getColor(R.color.bm_hint);
        INPUT_EDGE=c.getColor(R.color.bm_input_edge);
        DROP=c.getColor(R.color.bm_drop);
        DROP_BG=c.getColor(R.color.bm_drop_bg);
    }
    int dp(float x){return Math.round(x*ctx.getResources().getDisplayMetrics().density);}
    Typeface font(int weight){
        Typeface f=fonts.get(weight);
        if(f==null){try{f=new Typeface.Builder(ctx.getAssets(),"dm-sans.ttf").setFontVariationSettings("'wght' "+weight).build();}catch(Exception ignored){}
            if(f==null)f=Typeface.create("sans-serif",weight>=600?Typeface.BOLD:Typeface.NORMAL);fonts.put(weight,f);}
        return f;
    }
    TextView text(String s,float size,int weight,int color){
        TextView t=new TextView(ctx);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setTypeface(font(weight));t.setIncludeFontPadding(false);
        if(size>=22)t.setLetterSpacing(-.04f);else if(weight>=600)t.setLetterSpacing(-.012f);
        t.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);return t;
    }
    GradientDrawable bg(int color,int r,int stroke){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(r));if(stroke!=0)d.setStroke(dp(1),stroke);return d;
    }
    Drawable tap(int color,int r,int stroke){return new RippleDrawable(ColorStateList.valueOf(ctx.getColor(R.color.bm_ripple)),bg(color,r,stroke),bg(WHITE,r,0));}
    void pad(View v,int l,int t,int r,int b){v.setPadding(dp(l),dp(t),dp(r),dp(b));}
    LinearLayout col(){LinearLayout x=new LinearLayout(ctx);x.setOrientation(LinearLayout.VERTICAL);return x;}
    LinearLayout row(){LinearLayout x=new LinearLayout(ctx);x.setGravity(Gravity.CENTER_VERTICAL);return x;}
    LinearLayout.LayoutParams lp(int w,int h){return new LinearLayout.LayoutParams(w<0?w:dp(w),h<0?h:dp(h));}
    void gap(LinearLayout p,int n){View v=new View(ctx);p.addView(v,p.getOrientation()==LinearLayout.VERTICAL?lp(1,n):lp(n,1));}
    void flex(LinearLayout p,View v){p.addView(v,new LinearLayout.LayoutParams(0,-2,1));}
    void full(LinearLayout p,View v){p.addView(v,lp(-1,-2));}
    void click(View v,String label,Runnable action){v.setContentDescription(label);v.setFocusable(true);v.setOnClickListener(x->action.run());}
    LinearLayout card(int color){LinearLayout c=col();pad(c,16,16,16,16);c.setBackground(bg(color,18,LINE));return c;}
    Glyph icon(String name,int color,int glyphSize){return new Glyph(ctx,name,color,dp(glyphSize));}
    View iconButton(String name,String description,Runnable f){
        Glyph g=icon(name,INK,21);g.setBackground(tap(ICON_BUTTON,24,LINE));click(g,description,f);return g;
    }
    LinearLayout button(String title,String symbol,boolean primary,Runnable action){
        int color=primary?ON_PRIMARY:DEEP;
        LinearLayout c=row();c.setGravity(Gravity.CENTER);pad(c,13,10,13,10);c.setMinimumHeight(dp(46));c.setBackground(tap(primary?PRIMARY:CARD,13,primary?0:OUTLINE));
        if(!symbol.isEmpty()){c.addView(icon(symbol,color,19),lp(20,20));gap(c,7);}
        TextView t=text(title,15,640,color);t.setGravity(Gravity.CENTER);c.addView(t,lp(-2,-2));
        click(c,title,action);return c;
    }
    static void path(Canvas c,Paint p,float... a){
        Path line=new Path();line.moveTo(a[0],a[1]);for(int i=2;i<a.length;i+=2)line.lineTo(a[i],a[i+1]);c.drawPath(line,p);
    }
    static void drawGlyph(Canvas c,Paint p,String name){
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.8f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
        switch(name){
            case "brand":case "down":path(c,p,2,6,9,13,13.4f,8.5f,22,17);path(c,p,22,11,22,17,16,17);if(name.equals("brand"))path(c,p,3,20,9,20);break;
            case "products":path(c,p,3,7,12,3,21,7,12,11,3,7);path(c,p,3,12,12,16,21,12);path(c,p,3,17,12,21,21,17);break;
            case "settings":path(c,p,3,7,8,7);path(c,p,12,7,21,7);path(c,p,3,17,14,17);path(c,p,18,17,21,17);c.drawCircle(10,7,2,p);c.drawCircle(16,17,2,p);break;
            case "refresh":c.drawArc(4,4,20,20,198,150,false,p);c.drawArc(4,4,20,20,18,148,false,p);path(c,p,20,4,20,9,15,9);path(c,p,4,20,4,15,9,15);break;
            case "plus":path(c,p,12,4,12,20);path(c,p,4,12,20,12);break;
            case "back":path(c,p,14.5f,5,7.5f,12,14.5f,19);break;
            case "arrow":path(c,p,9,5,16,12,9,19);break;
            case "clock":c.drawCircle(12,12,8.5f,p);path(c,p,12,6.8f,12,12,15.5f,14);break;
            case "tag":path(c,p,3.5f,4,11,4,21,14,14,21,4,11,3.5f,4);c.drawCircle(8.3f,8.5f,1,p);break;
            case "more":p.setStyle(Paint.Style.FILL);for(int x=5;x<=19;x+=7)c.drawCircle(x,12,1.7f,p);break;
            case "bell":c.drawArc(6,4,18,16,180,180,false,p);path(c,p,6,10,6,14,3.5f,17.5f,20.5f,17.5f,18,14,18,10);c.drawArc(9,17,15,22,22,136,false,p);break;
            case "external":path(c,p,13,4,20,4,20,11);path(c,p,20,4,10,14);path(c,p,10,6,5,6,5,19,18,19,18,14);break;
            case "check":path(c,p,4,12,9,17,20,6);break;
            case "close":path(c,p,6,6,18,18);path(c,p,18,6,6,18);break;
            case "pause":path(c,p,8,5,8,19);path(c,p,16,5,16,19);break;
            default:c.drawCircle(12,12,8,p);
        }
    }
    static final class Glyph extends View {
        final String name;final int color,size;final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        Glyph(Context c,String n,int color,int s){super(c);name=n;this.color=color;size=s;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        @Override public void setContentDescription(CharSequence text){super.setContentDescription(text);if(text!=null)setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);}
        @Override protected void onDraw(Canvas c){super.onDraw(c);int s=Math.min(size,Math.min(getWidth(),getHeight()));float x=(getWidth()-s)/2f,y=(getHeight()-s)/2f;c.save();c.translate(x,y);c.scale(s/24f,s/24f);paint.setColor(color);drawGlyph(c,paint,name);c.restore();}
    }
    static final class Artwork extends View {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);final float density;
        Artwork(Context c){super(c);density=c.getResources().getDisplayMetrics().density;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        void rect(Canvas c,float x,float y,float w,float h,float r,int color){p.setStyle(Paint.Style.FILL);p.setColor(color);c.drawRoundRect(x,y,x+w,y+h,r,r,p);}
        @Override protected void onDraw(Canvas c){
            c.drawColor(getContext().getColor(R.color.bm_art_bg));c.save();c.scale(density,density);float w=getWidth()/density,h=getHeight()/density;
            p.setStyle(Paint.Style.FILL);p.setColor(getContext().getColor(R.color.bm_art_grid));for(int y=8;y<h;y+=14)for(int x=8;x<w;x+=14)c.drawCircle(x,y,.9f,p);
            c.translate(w/2,h/2);c.save();c.rotate(11);rect(c,-46,-37,111,66,12,getContext().getColor(R.color.bm_art_edge));rect(c,-45,-36,109,64,11,getContext().getColor(R.color.bm_art_back));c.restore();
            c.rotate(-13);rect(c,-66,-27,116,69,13,getContext().getColor(R.color.bm_art_shadow));rect(c,-66,-31,116,69,13,getContext().getColor(R.color.bm_art_front));p.setColor(getContext().getColor(R.color.bm_art_hole));c.drawCircle(-55,-20,3.5f,p);
            c.save();c.translate(-45,-15);c.scale(1.45f,1.45f);p.setColor(getContext().getColor(R.color.bm_art_arrow));drawGlyph(c,p,"down");c.restore();
            p.setColor(getContext().getColor(R.color.bm_art_stripes));p.setStyle(Paint.Style.FILL);for(int j=0;j<7;j++)c.drawRect(10+j*3,-9,11.5f+j*3,15,p);c.restore();
        }
    }
}
