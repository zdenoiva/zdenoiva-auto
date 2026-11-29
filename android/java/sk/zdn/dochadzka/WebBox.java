package sk.zdn.dochadzka;

import org.json.JSONObject;
import org.json.JSONTokener;

/**
 * Spoločné veci pre prácu s webBoxom: adresa, JavaScript a dekódovanie odpovedí.
 *
 * Dovtedy boli tieto konštanty a skripty skopírované v MainActivity aj
 * v PrichodService — pri každej zmene sa museli meniť na dvoch miestach.
 */
final class WebBox {

    static final String START_URL = "https://webbox.elko.sk/";
    static final String LOGIN_URL = "logindispatcher";

    /** Prečíta poslednú transakciu a podľa nej sa rozhodne (uz / ine / kliknute). */
    static final String JS_STAV =
            "(function(){"
            // Ak stránka zobrazí hlášku o kamere ako vlastné okno, klikni v ňom OK.
            + "try{"
            + "var telo=document.body;"
            + "if(telo&&/camera error|notallowederror/i.test(telo.innerText||'')){"
            + "var b=telo.querySelectorAll('button,[role=button],.btn,a');"
            + "for(var j=0;j<b.length;j++){var t=(b[j].innerText||'').trim().toLowerCase();"
            + "if(t==='ok'||t==='close'||t==='zavrieť'||t==='zavriet'){b[j].click();break;}}"
            + "}}catch(e){}"
            + "var t=document.getElementById('rdr-last-transaction');"
            + "if(!t)return 'cakam';"
            + "var s=(t.innerText||'').replace(/\\s+/g,' ');"
            + "var d=new Date(),dnes=('0'+d.getDate()).slice(-2)+'.'+('0'+(d.getMonth()+1)).slice(-2)+'.'+d.getFullYear();"
            + "if(s.indexOf('Príchod')>=0 && s.indexOf(dnes)>=0)return 'uz';"
            + "if(s.indexOf('Odchod')<0 && s.indexOf('Príchod')<0)return 'ine';"
            + "var a=document.querySelectorAll('button.rdr-make-transaction'),b=null,i,l;"
            + "for(i=0;i<a.length;i++){l=a[i].getAttribute('data-label')||a[i].innerText||'';"
            + "if(l.indexOf('Príchod')>=0){b=a[i];break;}}"
            + "if(!b)return 'netlacidlo';"
            + "b.click();return 'kliknute';"
            + "})()";

    /** Potvrdí dialóg, ktorý sa po kliknutí na transakciu zobrazí. */
    static final String JS_POTVRD =
            "(function(){var b=document.getElementById('rdr-confirm-btn');"
            + "if(!b)return 'nie';b.click();return 'ok';})()";

    /** Vráti text poslednej transakcie (na overenie po zápise). */
    static final String JS_TEXT =
            "(function(){var t=document.getElementById('rdr-last-transaction');"
            + "return t?(t.innerText||'').replace(/\\s+/g,' '):'';})()";

    private WebBox() {
    }

    /** Vyplní prihlásenie (mobilné rozhranie webReader) a odošle formulár. */
    static String prihlasJs(String meno, String heslo) {
        return "(function(){"
                + "var u=document.getElementById('username'),p=document.getElementById('password');"
                + "if(!u||!p)return 0;"
                + "var r=document.querySelector(\"input[name='_loginto'][value='webreader']\");"
                + "if(r&&!r.checked){r.checked=true;r.dispatchEvent(new Event('change',{bubbles:true}));}"
                + "u.value=" + JSONObject.quote(meno) + ";"
                + "p.value=" + JSONObject.quote(heslo) + ";"
                + "u.dispatchEvent(new Event('input',{bubbles:true}));"
                + "p.dispatchEvent(new Event('input',{bubbles:true}));"
                + "var b=document.querySelector(\"button[type='submit'],input[type='submit']\");"
                + "if(b){b.click();return 1}return 0;"
                + "})()";
    }

    /** Odpoveď z evaluateJavascript je JSON reťazec — vráti jeho obsah. */
    static String dekoduj(String json) {
        if (json == null || json.equals("null")) return "";
        try {
            Object hodnota = new JSONTokener(json).nextValue();
            return hodnota == null ? "" : hodnota.toString();
        } catch (Exception e) {
            return json.replace("\"", "");
        }
    }
}
