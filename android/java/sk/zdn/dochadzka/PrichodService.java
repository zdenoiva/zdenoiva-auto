package sk.zdn.dochadzka;

import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.location.Location;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.webkit.CookieManager;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;


import java.util.Calendar;

/**
 * Ranná služba: zistí polohu. Ak je človek do 70 m od miesta práce, zapíše príchod
 * sám (prihlási sa na pozadí a klikne Príchod). Inak ukáže obyčajné oznámenie.
 */
public class PrichodService extends Service {

    private final Handler hlavny = new Handler(Looper.getMainLooper());
    private WebView web;
    private boolean cakam = false;
    private boolean hotovo = false;
    private int pokusov = 0;

    @Override
    public IBinder onBind(Intent zamer) {
        return null;
    }

    @Override
    public int onStartCommand(Intent zamer, int flags, int startId) {
        // kanály musia existovať skôr, než sa pokúsime o popredné oznámenie
        Oznamy.pripravKanaly(this);
        try {
            startForeground(Oznamy.OZN_SLUZBA, Oznamy.sluzba(this, "Zisťujem polohu…"));
        } catch (Exception chyba) {
            // napr. Android nepovolí poprednú službu alebo chýba povolenie polohy
            Oznamy.siVPraci(this);
            stopSelf();
            return START_NOT_STICKY;
        }

        new Thread(new Runnable() {
            public void run() {
                final Location poloha = Poloha.zisti(PrichodService.this, 20000);
                final boolean priPraci = poloha != null
                        && Poloha.maMiesto(PrichodService.this)
                        && Poloha.vzdialenost(poloha.getLatitude(), poloha.getLongitude(),
                        Poloha.lat(PrichodService.this), Poloha.lon(PrichodService.this))
                        <= Poloha.OKRUH_METROV;

                hlavny.post(new Runnable() {
                    public void run() {
                        if (priPraci) {
                            automaticky();
                        } else {
                            Oznamy.siVPraci(PrichodService.this);
                            skonci();
                        }
                    }
                });
            }
        }).start();
        return START_NOT_STICKY;
    }

    private void automaticky() {
        SharedPreferences p = getSharedPreferences("dochadzka", MODE_PRIVATE);
        final String meno = p.getString("meno", "");
        final String heslo = p.getString("heslo", "");
        if (meno.isEmpty() || heslo.isEmpty()) {
            Oznamy.siVPraci(this);
            skonci();
            return;
        }

        try {
            web = new WebView(getApplicationContext());
        } catch (Exception chyba) {
            // na niektorých zariadeniach sa WebView mimo okna nedá vytvoriť
            padlo();
            return;
        }
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        CookieManager.getInstance().setAcceptCookie(true);

        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView v, String adresa) {
                if (hotovo) return;
                if (adresa != null && adresa.contains(WebBox.LOGIN_URL)) {
                    prihlas(meno, heslo);
                } else if (cakam) {
                    skusStav();
                }
            }
        });

        cakam = true;
        web.loadUrl(WebBox.START_URL);

        // poistka: keď sa do dvoch minút nič nezapíše, ponúkneme obyčajné oznámenie
        hlavny.postDelayed(new Runnable() {
            public void run() {
                if (!hotovo) padlo();
            }
        }, 120000);
    }

    private void prihlas(String meno, String heslo) {
        web.evaluateJavascript(WebBox.prihlasJs(meno, heslo), null);
    }

    private void skusStav() {
        if (hotovo) return;
        if (pokusov++ > 25) {
            padlo();
            return;
        }
        web.evaluateJavascript(WebBox.JS_STAV, new android.webkit.ValueCallback<String>() {
            public void onReceiveValue(String hodnota) {
                String stav = WebBox.dekoduj(hodnota);
                if ("kliknute".equals(stav)) {
                    hlavny.postDelayed(new Runnable() {
                        public void run() {
                            potvrd(3);
                        }
                    }, 900);
                } else if ("uz".equals(stav)) {
                    uspech("Príchod už bol zapísaný.", false);
                } else if ("ine".equals(stav) && pokusov > 8) {
                    padlo();
                } else {
                    hlavny.postDelayed(new Runnable() {
                        public void run() {
                            skusStav();
                        }
                    }, 2500);
                }
            }
        });
    }

    private void potvrd(final int zostava) {
        web.evaluateJavascript(WebBox.JS_POTVRD, new android.webkit.ValueCallback<String>() {
            public void onReceiveValue(String hodnota) {
                if ("ok".equals(WebBox.dekoduj(hodnota))) {
                    hlavny.postDelayed(new Runnable() {
                        public void run() {
                            over(5);
                        }
                    }, 3000);
                } else if (zostava > 0) {
                    hlavny.postDelayed(new Runnable() {
                        public void run() {
                            potvrd(zostava - 1);
                        }
                    }, 900);
                } else {
                    padlo();
                }
            }
        });
    }

    private void over(final int zostava) {
        web.evaluateJavascript(WebBox.JS_TEXT, new android.webkit.ValueCallback<String>() {
            public void onReceiveValue(String hodnota) {
                String text = WebBox.dekoduj(hodnota);
                if (text.contains("Príchod")) {
                    uspech(text, true);
                } else if (zostava > 0) {
                    hlavny.postDelayed(new Runnable() {
                        public void run() {
                            over(zostava - 1);
                        }
                    }, 2500);
                } else {
                    padlo();
                }
            }
        });
    }

    private void uspech(String detail, boolean zapisaneTeraz) {
        if (hotovo) return;
        hotovo = true;
        Calendar teraz = Calendar.getInstance();
        String cas = String.format("%02d:%02d", teraz.get(Calendar.HOUR_OF_DAY),
                teraz.get(Calendar.MINUTE));
        if (zapisaneTeraz) {
            Oznamy.sprava(this, "✅ Príchod do práce zapísaný",
                    "webBox potvrdil príchod o " + cas + ".");
        } else {
            Oznamy.sprava(this, "Príchod už je zapísaný", detail);
        }
        skonci();
    }

    private void padlo() {
        if (hotovo) return;
        hotovo = true;
        Oznamy.siVPraci(this);
        skonci();
    }

    private void skonci() {
        if (web != null) {
            web.destroy();
            web = null;
        }
        stopForeground(true);
        stopSelf();
    }
}
