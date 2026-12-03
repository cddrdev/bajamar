package es.ladera.preciovigia;

import org.json.*;
import org.jsoup.Jsoup;
import org.jsoup.nodes.*;
import org.jsoup.select.*;
import java.util.*;
import java.util.regex.*;
import java.math.BigDecimal;
import java.net.URI;

final class Prices {
    static final class Problem extends Exception {
        final String kind;
        Problem(String kind,String message){super(message);this.kind=kind;}
    }
    static final class Quote {
        final String price,iso,title,basis,unit;
        Quote(BigDecimal price,String iso,String title,String basis,String unit) throws Problem {
            if(price.signum()<0 || price.precision()>16 || price.stripTrailingZeros().scale()>4)throw unread();
            this.price=price.stripTrailingZeros().toPlainString();this.iso=currency(iso);
            this.title=clean(title);this.basis=basis;this.unit=clean(unit);
        }
    }
    static Problem unread(){return new Problem("price","No se ha podido identificar un precio de compra en esta ficha.");}
    static Problem choices(){return new Problem("choice","La página contiene varias ofertas. Indica el nombre del plan o usa el enlace de una variante concreta.");}
    static Problem stock(){return new Problem("stock","La tienda indica que esta oferta está agotada o ya no está disponible.");}
    static Problem blocked(){return new Problem("blocked","La tienda ha bloqueado la lectura automática.");}
    static String clean(String s){return s==null?"":s.replace('\u00a0',' ').replace('\u202f',' ').replaceAll("\\s+"," ").trim();}
    static String key(String s){return clean(s).toLowerCase(Locale.ROOT);}
    static String url(String raw){
        String s=clean(raw);
        if(!s.matches("(?i)^[a-z][a-z0-9+.-]*:.*"))s="https://"+s;
        try{
            URI u=new URI(s);String h=u.getHost();
            if(s.length()>4000||h==null||!h.contains(".")||u.getRawUserInfo()!=null||!("https".equalsIgnoreCase(u.getScheme())||"http".equalsIgnoreCase(u.getScheme())))throw new Exception();
            return "https://"+h.toLowerCase(Locale.ROOT)+(u.getPort()<0||u.getPort()==443||u.getPort()==80?"":":"+u.getPort())+(u.getRawPath().isEmpty()?"/":u.getRawPath())+(u.getRawQuery()==null?"":"?"+u.getRawQuery())+(u.getRawFragment()==null?"":"#"+u.getRawFragment());
        }catch(Exception e){throw new IllegalArgumentException("Introduce un enlace válido a una tienda.");}
    }
    static String host(String u){return URI.create(u).getHost().toLowerCase(Locale.ROOT);}
    static boolean domain(String h,String d){return h.equals(d)||h.endsWith("."+d);}
    static boolean amazon(String h){return h.matches("(?:[a-z0-9-]+\\.)*amazon\\.(?:es|com|de|it|fr|nl|be|pl|se|ie|ca|co\\.uk|com\\.be|com\\.mx|com\\.au|co\\.jp|in|com\\.br|ae|sa|sg|com\\.tr)");}
    static String shop(String u){
        String h=host(u);
        if(amazon(h)||domain(h,"amzn.to")||domain(h,"amzn.eu")||domain(h,"a.co"))return "Amazon";
        if(domain(h,"pccomponentes.com")||domain(h,"pccomponentes.pt"))return "PcComponentes";
        if(domain(h,"steampowered.com"))return "Steam";
        if(domain(h,"playstation.com"))return "PlayStation Store";
        if(domain(h,"spotify.com"))return "Spotify";
        return h.replaceFirst("^www\\.","");
    }
    static String currency(String s)throws Problem{
        try{String c=s.trim().toUpperCase(Locale.ROOT);Currency.getInstance(c);if(c.equals("XXX"))throw new Exception();return c;}catch(Exception e){throw unread();}
    }
    static String countryCurrency(String cc){try{return Currency.getInstance(new Locale("",cc.toUpperCase(Locale.ROOT))).getCurrencyCode();}catch(Exception e){return "";}}
    static String hint(String u){
        String h=host(u);
        if(domain(h,"playstation.com")){
            Matcher m=Pattern.compile("(?i)^/[a-z]{2}-([a-z]{2})/").matcher(URI.create(u).getPath());
            if(m.find())return countryCurrency(m.group(1));
        }
        if(h.endsWith(".co.uk"))return "GBP";
        if(h.endsWith(".co.jp"))return "JPY";
        if(amazon(h)&&h.endsWith(".com"))return "USD";
        if(amazon(h)&&h.endsWith(".ca"))return "CAD";
        if(amazon(h)&&h.endsWith(".com.au"))return "AUD";
        return "";
    }
    static String unit(String s){
        String t=key(s);
        Matcher m=Pattern.compile("(?:cada|every|por|per|de|of)\\s+(\\d{1,2})\\s*(mes(?:es)?|months?|años?|years?|semanas?|weeks?|días?|days?)\\b").matcher(t);
        if(m.find()){
            int n=Integer.parseInt(m.group(1));String k=m.group(2);
            String u=k.startsWith("m")?"mes":k.startsWith("a")||k.startsWith("y")?"año":k.startsWith("s")||k.startsWith("w")?"semana":"día";
            return n==1?u:n+" "+(u.equals("mes")?"meses":u+"s");
        }
        if(t.matches(".*(?:/\\s*(mes|mo(?:nth)?|mth)\\b|al mes\\b|por mes\\b|per month\\b|mensual|monthly).*"))return "mes";
        if(t.matches(".*(?:/\\s*(año|year|yr)\\b|al año\\b|por año\\b|per year\\b|anual|annual|yearly).*"))return "año";
        if(t.matches(".*(?:/\\s*(semana|week)\\b|semanal|weekly).*"))return "semana";
        if(t.matches(".*(?:/\\s*(día|day)\\b|diario|daily).*"))return "día";
        return "";
    }
    static final String CODES="EUR|USD|GBP|CAD|AUD|NZD|CHF|JPY|PLN|BRL|MXN|SEK|NOK|DKK|CZK|INR|KRW|CNY|HKD|SGD|TRY|CLP|COP|ARS|PEN|ZAR|AED|SAR|HUF|RON|TWD|UAH|IDR|THB|VND|MYR|PHP";
    static final String TOK="(?:US\\$|CA\\$|A\\$|R\\$|"+CODES+"|[€£¥₹₩$]|zł)";
    static final String NUM="[0-9]+(?:[.,'’ ][0-9]+)*";
    static final Pattern MONEY=Pattern.compile("(?i)(?<![\\p{L}0-9])("+TOK+")\\s*("+NUM+")|("+NUM+")\\s*("+TOK+")(?![\\p{L}])");
    static String symbol(String s,String h)throws Problem{
        switch(s.toUpperCase(Locale.ROOT)){
            case "€":return "EUR";case "£":return "GBP";case "US$":return "USD";case "CA$":return "CAD";case "A$":return "AUD";case "R$":return "BRL";case "₹":return "INR";case "₩":return "KRW";case "ZŁ":return "PLN";
            case "$":if(Arrays.asList("USD","CAD","AUD","NZD","MXN","ARS","COP","CLP","HKD","SGD","TWD").contains(h))return h;throw unread();
            case "¥":if(h.equals("JPY")||h.equals("CNY"))return h;throw unread();
            default:return currency(s);
        }
    }
    static Quote visible(String line,String cur,String title,String basis,String period)throws Problem{
        String raw=clean(line);Matcher m=MONEY.matcher(raw);if(!m.find())throw unread();
        String iso=symbol(m.group(1)!=null?m.group(1):m.group(4),cur);
        String n=(m.group(2)!=null?m.group(2):m.group(3)).replaceAll("[ '’]","");
        if(m.find())throw choices();
        int a=n.lastIndexOf('.'),b=n.lastIndexOf(','),i=Math.max(a,b);
        if(i>=0){
            int dec=n.length()-i-1;
            if((a>=0&&b>=0)||dec<=2||(dec==3&&Currency.getInstance(iso).getDefaultFractionDigits()==3))
                n=n.substring(0,i).replace(",","").replace(".","")+"."+n.substring(i+1);
            else if(dec==3)n=n.replace(",","").replace(".","");else throw unread();
        }
        try{return new Quote(new BigDecimal(n),iso,title,basis,period.isEmpty()?unit(raw):period);}catch(NumberFormatException e){throw unread();}
    }
    static Quote machine(String n,String cur,String title,String basis,String term)throws Problem{
        if(!n.matches("[0-9]{1,13}(?:\\.[0-9]{1,4})?"))throw unread();
        return new Quote(new BigDecimal(n),cur,title,basis,term);
    }
    static Quote unique(List<Quote> vals)throws Problem{
        if(vals.isEmpty())throw unread();
        Quote a=vals.get(0);
        for(Quote v:vals)if(!v.price.equals(a.price)||!v.iso.equals(a.iso)||!v.unit.equals(a.unit))throw choices();
        return a;
    }
    static boolean lower(String old,String iso,String basis,String unit,Quote q){
        return old!=null && q.iso.equals(iso) && q.basis.equals(basis) && q.unit.equals(unit) && new BigDecimal(q.price).compareTo(new BigDecimal(old))<0;
    }
    static String steamId(String url){
        if(!domain(host(url),"store.steampowered.com"))return null;
        Matcher m=Pattern.compile("^/(?:agecheck/)?app/(\\d+)(?:/|$)").matcher(URI.create(url).getPath());return m.find()?m.group(1):null;
    }
    static String cc(String u){
        String query=URI.create(u).getRawQuery();
        if(query!=null)for(String p:query.split("&"))if(p.matches("(?i)cc=[a-z]{2}"))return p.substring(3).toUpperCase(Locale.ROOT);
        return "ES";
    }
    static Quote steam(String body,String id,String region)throws Problem{
        try{
            JSONObject item=new JSONObject(body).getJSONObject(id);
            if(!item.optBoolean("success"))throw new Problem("store","Steam no ofrece el título en esta región.");
            JSONObject g=item.getJSONObject("data");if(!id.equals(g.optString("steam_appid")))throw unread();
            String title=g.optString("name"),base="steam:"+id+":"+region;JSONObject p=g.optJSONObject("price_overview");
            if(p!=null&&p.has("final")&&!p.isNull("final")){
                String iso=currency(p.optString("currency"));String formatted=p.optString("final_formatted","");
                try{if(!formatted.isEmpty())return visible(formatted,iso,title,base,"");}catch(Problem ignored){}
                return new Quote(new BigDecimal(p.optString("final")).movePointLeft(2),iso,title,base,"");
            }
            if(g.optBoolean("is_free"))return new Quote(BigDecimal.ZERO,countryCurrency(region),title,base,"");
            throw new Problem("store","Steam no publica un precio de compra para este título.");
        }catch(JSONException|NumberFormatException e){throw unread();}
    }
    static String identity(Document d,String u){
        Element c=d.selectFirst("link[rel=canonical][href]");
        if(c!=null){String can=c.absUrl("href");try{if(host(can).equals(host(u)))u=can;}catch(Exception ignored){}}
        return u.split("[?#]",2)[0].replaceAll("/+$","");
    }
    static Quote page(String html,String u,String plan)throws Problem{
        Document d=Jsoup.parse(html,u);String title=clean(d.title()),t=key(title),h=host(u);
        if(t.contains("robot check")||t.contains("access denied")||t.contains("just a moment")||d.selectFirst("#captchacharacters, form[action*=validateCaptcha], #challenge-running")!=null)throw blocked();
        Element head=d.selectFirst("h1");if(head!=null&&!clean(head.text()).isEmpty())title=clean(head.text());
        if(!clean(plan).isEmpty())return plan(d,u,plan,title);
        if(amazon(h))return amazonPage(d,u,title);
        if(domain(h,"store.playstation.com"))return sony(d,u,title);
        if(domain(h,"spotify.com")&&URI.create(u).getPath().contains("/premium")&&d.select("h3").size()>1)throw choices();
        if(domain(h,"pccomponentes.com")||domain(h,"pccomponentes.pt")){
            Element current=d.selectFirst("#pdp-price-current-container");
            if(current!=null){
                if(d.selectFirst("#pdp-add-to-cart[disabled], [itemprop=availability][href$=OutOfStock]")!=null)throw stock();
                try{structured(d,u,title);}catch(Problem e){if(e.kind.equals("stock"))throw e;}
                return visible(current.wholeText(),"EUR",title,"pcc:"+identity(d,u),"");
            }
        }
        if(domain(h,"store.steampowered.com")){
            if(URI.create(u).getPath().matches("^/(sub|bundle)/\\d+.*")){
                for(String css:new String[]{".package_totals_area .discount_final_price",".package_totals_area .game_purchase_price","#game_area_purchase .discount_final_price","#game_area_purchase .game_purchase_price"}){
                    Elements es=d.select(css);if(es.isEmpty())continue;
                    List<Quote> qs=new ArrayList<>();for(Element e:es)qs.add(visible(e.text(),countryCurrency(cc(u)),title,"steam:"+identity(d,u),""));return unique(qs);
                }
            }
            throw unread();
        }
        return structured(d,u,title);
    }
    static Quote amazonPage(Document d,String u,String title)throws Problem{
        Element st=d.selectFirst("#availability");
        if(st!=null&&key(st.text()).matches(".*(?:no disponible|no está disponible|currently unavailable|out of stock|actuellement indisponible|nicht verfügbar|agotado).*"))throw stock();
        String sku="";Element a=d.selectFirst("input#ASIN[value],input[name=ASIN][value]");if(a!=null)sku=a.attr("value");
        if(sku.isEmpty()){Matcher m=Pattern.compile("/(?:dp|gp/product|gp/aw/d)/([a-zA-Z0-9]{10})(?:/|$)").matcher(URI.create(u).getPath());if(m.find())sku=m.group(1);}
        if(sku.isEmpty()&&d.selectFirst("#productTitle")==null)throw unread();
        String base="amazon:"+(sku.isEmpty()?identity(d,u):sku.toUpperCase(Locale.ROOT));
        // A price widget may expose an accessible amount, separate visual parts, or both.
        String featured="#corePriceDisplay_desktop_feature_div, #corePriceDisplay_mobile_feature_div, #corePrice_feature_div, #corePrice_desktop, #corePrice_mobile_feature_div, #apex_desktop, #apex_offerDisplay_desktop, #apex_offerDisplay_mobile, #apex_offerDisplay_mobile_feature_div, #apex_offerDisplay_single_desktop";
        List<Quote> prices=new ArrayList<>();
        for(Element box:d.select(featured)){
            for(Element e:box.select(".priceToPay, .apex-pricetopay-value, .reinventPricePriceToPayMargin, .a-price[data-a-color=price], .a-price[data-a-color=base]")){
                if(amazonExtra(e))continue;
                try{prices.add(amazonAmount(e,u,title,base));}catch(Problem ignored){}
            }
        }
        if(!prices.isEmpty())return unique(prices);
        for(Element e:d.select("#price_inside_buybox, #newBuyBoxPrice, #priceblock_dealprice, #priceblock_ourprice, #priceblock_saleprice, #corePriceDisplay_mobile_feature_div .a-price, #corePriceDisplay_desktop_feature_div .a-price, #corePrice_feature_div .a-price")){
            if(amazonExtra(e))continue;
            try{prices.add(amazonAmount(e,u,title,base));}catch(Problem ignored){}
        }
        return unique(prices);
    }
    static boolean amazonExtra(Element e){
        for(Element n=e;n!=null;n=n.parent()){
            String flags=key(n.id()+" "+n.className());
            if(n.tagName().matches("del|s|strike")||n.hasClass("a-text-price")||n.attr("data-a-strike").equals("true")||
                flags.matches(".*(?:installment|instalment|financ|monthly|paylater|pay-later|trade[-_]?in|unitprice|basisprice|priceperunit|savings|strikeprice|listprice|coupon|subscriptionprice).*"))return true;
            if(n.id().startsWith("corePrice")||n.id().startsWith("apex_"))break;
            if(n!=e&&n.select(".a-price").size()<=1&&n.text().length()<180&&key(n.text()).matches(".*(?:openbank|cuotas?|al mes|/mes|intercambio|trade-in|financiación).*"))return true;
        }
        return false;
    }
    static Quote amazonAmount(Element e,String u,String title,String base)throws Problem{
        Element off=e.selectFirst(".a-offscreen");
        if(off!=null)try{return visible(off.text(),hint(u),title,base,"");}catch(Problem ignored){}
        Element whole=e.selectFirst(".a-price-whole"),frac=e.selectFirst(".a-price-fraction"),sym=e.selectFirst(".a-price-symbol");
        if(whole!=null){
            if(sym==null||e.select(".a-price-whole").size()!=1)throw unread();
            Element digits=whole.clone();digits.select(".a-price-decimal").remove();
            String w=clean(digits.text()).replaceFirst("[.,]$",""),f=frac==null?"":clean(frac.text());
            if(!w.matches("[0-9]+(?:[., '\\u2019][0-9]{3})*")||!f.matches("[0-9]{0,3}"))throw unread();
            String n=w.replaceAll("[., '\\u2019]","")+(f.isEmpty()?"":"."+f);
            return machine(n,symbol(clean(sym.text()),hint(u)),title,base,"");
        }
        return visible(e.wholeText(),hint(u),title,base,"");
    }
    static Quote sony(Document d,String u,String title)throws Problem{
        String base="ps:"+identity(d,u);Element meta=d.selectFirst("[data-qa='mfeCtaMain#cta'][data-telemetry-meta]");
        if(meta!=null)try{String id=new JSONObject(meta.attr("data-telemetry-meta")).optString("productId");if(!id.isEmpty())base="ps:"+id;}catch(JSONException ignored){}
        List<Quote> qs=new ArrayList<>();
        for(Element e:d.select("[data-qa^='mfeCtaMain#offer'][data-qa$='#finalPrice']")){
            Element box=e;while(box!=null&&!box.attr("data-qa").matches("mfeCtaMain#offer\\d+"))box=box.parent();
            if(box==null||box.selectFirst("[data-qa*='#serviceIcon#'],[data-qa$='#upsellText']")!=null)continue;
            String val=key(e.text());if(val.matches("incluido|included|prueba|trial|essai"))continue;
            if(val.matches("gratis|free|gratuit|kostenlos")){qs.add(new Quote(BigDecimal.ZERO,hint(u),title,base,unit(title)));continue;}
            try{qs.add(visible(e.text(),hint(u),title,base,unit(title)));}catch(Problem ignored){}
        }return unique(qs);
    }
    static Quote plan(Document d,String u,String wanted,String title)throws Problem{
        String target=key(wanted),base="plan:"+identity(d,u)+":"+target;
        List<Quote> result=new ArrayList<>();
        Elements heads=d.select("h1,h2,h3,h4,h5,h6,legend,dt,[role=heading],[itemprop=name],strong,b");
        List<Element> matches=new ArrayList<>();for(Element e:heads)if(key(e.text()).equals(target))matches.add(e);
        if(matches.isEmpty())for(Element e:d.select("span,div,label"))if(key(e.ownText()).equals(target)&&key(e.text()).equals(target))matches.add(e);
        for(Element match:matches){
            Element box=match;
            for(int depth=0;depth<5&&box.parent()!=null;depth++){
                box=box.parent();if(box.tagName().equals("body"))break;
                boolean otherPlan=false;
                for(Element e:box.select("h1,h2,h3,h4,h5,h6,[role=heading]"))if(e!=match&&!key(e.text()).equals(target))otherPlan=true;
                if(otherPlan)break;
                List<Quote> rates=new ArrayList<>(),singles=new ArrayList<>();
                for(Element e:box.getAllElements()){
                    if(e==match||e.closest("s,del,strike,script,style,[hidden],[aria-hidden=true]")!=null)continue;
                    String line=clean(e.text());if(line.length()>115||!MONEY.matcher(line).find())continue;
                    boolean child=false;for(Element z:e.children())if(MONEY.matcher(z.text()).find()&&unit(z.text()).equals(unit(line)))child=true;
                    if(child||key(line).matches(".*(?:durante|prueba gratis|free trial|trial for|for the first|primeros? \\d+|en vez de|a partir de|antes de|ahorra|save \\d|from \\d).*"))continue;
                    try{
                        Quote q=visible(line,hint(u),title,base,"");if(q.price.equals("0")&&q.unit.isEmpty())continue;
                        (q.unit.isEmpty()?singles:rates).add(q);
                    }catch(Problem ignored){}
                }
                List<Quote> found=rates.isEmpty()?singles:rates;
                if(!found.isEmpty()){result.add(unique(found));break;}
            }
        }
        if(result.isEmpty())throw new Problem("plan","No aparece un precio junto a «"+wanted+"». Comprueba el nombre del plan en la tienda.");
        return unique(result);
    }
    static boolean type(JSONObject o,String type){
        Object t=o.opt("@type");
        if(t instanceof JSONArray){JSONArray a=(JSONArray)t;for(int i=0;i<a.length();i++)if(a.optString(i).replaceFirst("^.*[/#:]","").equalsIgnoreCase(type))return true;return false;}
        return String.valueOf(t).replaceFirst("^.*[/#:]","").equalsIgnoreCase(type);
    }
    static void collect(Object v,List<JSONObject> items,Map<String,JSONObject> refs,int depth){
        if(depth>12)return;
        if(v instanceof JSONArray){JSONArray a=(JSONArray)v;for(int i=0;i<a.length();i++)collect(a.opt(i),items,refs,depth+1);return;}
        if(!(v instanceof JSONObject))return;JSONObject o=(JSONObject)v;
        if(o.has("@id")&&o.length()>1)refs.put(o.optString("@id"),o);
        if(type(o,"Product")||type(o,"SoftwareApplication")||type(o,"Service")||type(o,"VideoGame"))items.add(o);
        collect(o.opt("@graph"),items,refs,depth+1);collect(o.opt("mainEntity"),items,refs,depth+1);
    }
    static String pageKey(String raw,String u){try{URI a=URI.create(u).resolve(raw);return (a.getHost()+a.getPath().replaceAll("/+$","")+(a.getQuery()==null?"":"?"+a.getQuery())).toLowerCase(Locale.ROOT);}catch(Exception e){return "";}}
    static String attr(Element e){if(e==null)return "";for(String k:new String[]{"content","href","value"})if(e.hasAttr(k))return e.attr(k);return e.text();}
    static boolean unavailable(String s){return key(s).replaceAll("[^a-z]","").matches(".*(?:outofstock|soldout|discontinued|agotado|sinexistencias)$");}
    static Quote parseOffer(JSONObject o,String title,String base)throws Problem{
        if(unavailable(o.optString("availability")))throw stock();
        if(o.has("validForMemberTier")||o.has("eligibleQuantity"))throw unread();
        if(type(o,"AggregateOffer")){
            String lo=o.optString("lowPrice"),hi=o.optString("highPrice");
            if(lo.isEmpty()||(!lo.equals(hi)&&o.optInt("offerCount",0)!=1))throw choices();
            return machine(lo,o.optString("priceCurrency"),title,base,"");
        }
        String v=o.optString("price"),cur=o.optString("priceCurrency"),period="";
        JSONObject spec=o.optJSONObject("priceSpecification");
        if(spec!=null){
            if(v.isEmpty()&&!spec.has("eligibleQuantity")&&!spec.has("validForMemberTier")&&spec.optString("priceType").isEmpty()){v=spec.optString("price");cur=spec.optString("priceCurrency",cur);}
            period=spec.optString("billingDuration","");
        }
        return machine(v,cur,title,base,period);
    }
    static Quote structured(Document d,String u,String title)throws Problem{
        String base="page:"+identity(d,u);
        List<JSONObject> items=new ArrayList<>();Map<String,JSONObject> refs=new HashMap<>();
        for(Element s:d.select("script[type*=ld+json]"))try{collect(new JSONTokener(s.data().trim()).nextValue(),items,refs,0);}catch(Exception ignored){}
        if(items.size()>1){
            List<JSONObject> matches=new ArrayList<>();
            for(JSONObject j:items){String a=j.optString("url",j.optString("@id"));if(!a.isEmpty()&&pageKey(a,u).equals(pageKey(u,u)))matches.add(j);}
            if(matches.size()!=1)throw choices();items=matches;
        }
        if(!items.isEmpty()){
            JSONObject j=items.get(0);title=j.optString("name",title);if(!j.optString("sku").isEmpty())base+=":"+j.optString("sku");
            Object offer=j.opt("offers");
            if(offer!=null){
                List<Quote> qs=new ArrayList<>();int n=offer instanceof JSONArray?((JSONArray)offer).length():1;boolean out=false,unknown=false;
                for(int i=0;i<n;i++){
                    Object x=offer instanceof JSONArray?((JSONArray)offer).opt(i):offer;
                    JSONObject o=x instanceof JSONObject?(JSONObject)x:refs.get(String.valueOf(x));
                    if(o!=null&&o.length()==1&&o.has("@id"))o=refs.get(o.optString("@id"));
                    if(o==null){unknown=true;continue;}
                    try{qs.add(parseOffer(o,title,base));}catch(Problem p){if(p.kind.equals("choice"))throw p;if(p.kind.equals("stock"))out=true;else unknown=true;}
                }
                if(!qs.isEmpty()&&!unknown)return unique(qs);if(out&&qs.isEmpty()&&!unknown)throw stock();if(n>1)throw choices();
            }
        }
        if(unavailable(attr(d.selectFirst("meta[property=product:availability],meta[itemprop=availability],link[itemprop=availability]"))))throw stock();
        String v=attr(d.selectFirst("meta[property=product:price:amount],meta[property=og:price:amount]")),cur=attr(d.selectFirst("meta[property=product:price:currency],meta[property=og:price:currency]"));
        if(v.isEmpty()||cur.isEmpty()){
            Elements prod=d.select("[itemscope][itemtype$=/Product]");if(prod.size()!=1)throw unread();
            Elements prices=prod.first().select("[itemprop=price]");if(prices.isEmpty())throw unread();if(prices.size()>1)throw choices();
            if(unavailable(attr(prod.first().selectFirst("[itemprop=availability]"))))throw stock();
            v=attr(prices.first());cur=attr(prod.first().selectFirst("[itemprop=priceCurrency]"));
        }
        return machine(v,cur,title,base,"");
    }
}
