import org.objectweb.asm.Type;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Analiz sonuclarini tarayicida acilan, bicimlendirilmis tek bir HTML dosyasi olarak yazar.
 *
 * CSV ham veri icindir (Excel, Python); bu rapor ise insanin okumasi icindir:
 *   - ozet kartlari (sinif, metot ve kural basina koku adayi sayilari)
 *   - koku adayi satirlarin ve esigi asan degerlerin renkle vurgulanmasi
 *   - "(Ljava/lang/String;I)V" yerine "(String, int)" gibi okunabilir metot imzalari
 *   - sutun basligina tiklayarak siralama, arama ve "yalnizca koku adaylari" filtresi
 * Dosya tek basina calisir (dis CSS/JS yok); e-postayla gonderilebilir, yazdirilabilir.
 */
class HtmlRapor {

    /**
     * @param kaynak          analiz edilen klasor / .jar / .class yolu (baslikta gosterilir)
     * @param siniflar        rapordaki sinif satirlari, bu sirayla
     * @param metotSahipleri  metotlar listesiyle ayni uzunlukta; her metodun ait oldugu sinif
     * @param metotlar        rapordaki metot satirlari, bu sirayla
     * @param not             ozetin altina yazilacak aciklama (ornegin uygulanan filtre); null olabilir
     */
    static void yaz(File dosya, String kaynak,
                    List<MetricsAnalyzer.ClassMetric> siniflar,
                    List<MetricsAnalyzer.ClassMetric> metotSahipleri,
                    List<MetricsAnalyzer.MethodMetric> metotlar,
                    String not) throws IOException {
        StringBuilder sb = new StringBuilder(64 * 1024 + metotlar.size() * 400);
        int cc = MetricsAnalyzer.CC_ESIK, lpl = MetricsAnalyzer.lplEsik, lm = MetricsAnalyzer.lmEsik;

        // Ozet her zaman analizin tamami uzerinden hesaplanir (filtreden bagimsiz)
        int sinifSayisi = MetricsAnalyzer.RESULTS.size(), metotSayisi = 0, kokuluSinif = 0;
        int nCc = 0, nLpl = 0, nLm = 0, lplKacan = 0, lmKacan = 0;
        for (MetricsAnalyzer.ClassMetric c : MetricsAnalyzer.RESULTS.values()) {
            metotSayisi += c.methods.size();
            if (kokuAdayiSayisi(c) > 0) kokuluSinif++;
            for (MetricsAnalyzer.MethodMetric m : c.methods) {
                if (m.ccYuksek()) nCc++;
                if (m.lpl()) { nLpl++; if (!m.ccYuksek()) lplKacan++; }
                if (m.lm())  { nLm++;  if (!m.ccYuksek()) lmKacan++; }
            }
        }

        sb.append("<!doctype html>\n<html lang=\"tr\">\n<head>\n<meta charset=\"utf-8\">\n")
          .append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n")
          .append("<title>Kod Kokusu Raporu</title>\n<style>\n").append(CSS).append("</style>\n</head>\n<body>\n");

        // ---- baslik
        sb.append("<header>\n<h1>Kod Kokusu Raporu</h1>\n<p class=\"meta\">")
          .append("<span>Kaynak: <code>").append(esc(kaynak)).append("</code></span>")
          .append("<span>Tarih: ").append(LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"))).append("</span>")
          .append("<span>Okunamayan dosya: ").append(MetricsAnalyzer.hataliDosya).append("</span>")
          .append("</p>\n</header>\n");

        // ---- ozet kartlari
        sb.append("<section class=\"kartlar\">\n");
        kart(sb, "", "Sınıf", sinifSayisi, kokuluSinif + " tanesinde koku adayı var");
        kart(sb, "", "Metot", metotSayisi, "lambda gövdeleri dahil");
        kart(sb, "k-cc", "Karmaşık metot", nCc, "CC &gt; " + cc);
        kart(sb, "k-lpl", "Long Parameter List", nLpl, "PARAM ≥ " + lpl + " · " + lplKacan + " tanesinde CC ≤ " + cc);
        kart(sb, "k-lm", "Long Method", nLm, "INSN ≥ " + lm + " · " + lmKacan + " tanesinde CC ≤ " + cc);
        sb.append("</section>\n");
        if (not != null && !not.isEmpty()) sb.append("<p class=\"not\">").append(esc(not)).append("</p>\n");

        // ---- arac cubugu ve sekmeler
        sb.append("<div class=\"arac\">\n")
          .append("<div class=\"sekmeler\">")
          .append("<button class=\"aktif\" data-s=\"siniflar\">Sınıflar <span id=\"siniflar-sayi\"></span></button>")
          .append("<button data-s=\"metotlar\">Metotlar <span id=\"metotlar-sayi\"></span></button>")
          .append("</div>\n")
          .append("<input id=\"ara\" type=\"search\" placeholder=\"Sınıf veya metot adı ara…\">\n")
          .append("<label><input id=\"yalniz\" type=\"checkbox\"> Yalnızca koku adayları</label>\n")
          .append("</div>\n");

        // ---- siniflar tablosu
        Set<String> proje = MetricsAnalyzer.RESULTS.keySet();
        sb.append("<div class=\"panel\" id=\"p-siniflar\"><div class=\"kaydir\">\n<table class=\"veri\" id=\"siniflar\">\n<thead><tr>")
          .append("<th>Sınıf</th>")
          .append(th("NOM", "Metot sayısı"))
          .append(th("WMC", "Metotların CC toplamı"))
          .append(th("MAXCC", "En karmaşık metodun CC değeri"))
          .append(th("FANOUT", "Bağımlı olunan farklı sınıf sayısı"))
          .append(th("FANOUT_PROJ", "Bunlardan analiz edilen projeye ait olanlar"))
          .append(th("Koku adayı", "En az bir kuralı tetikleyen metot sayısı"))
          .append("</tr></thead>\n<tbody>\n");
        for (MetricsAnalyzer.ClassMetric c : siniflar) {
            int koku = kokuAdayiSayisi(c);
            long fp = c.deps.stream().filter(proje::contains).count();
            sb.append("<tr").append(koku > 0 ? " class=\"kokulu\" data-k=\"1\"" : "")
              .append(" data-ara=\"").append(esc(c.name.toLowerCase(Locale.ROOT))).append("\">")
              .append("<td class=\"ad\" data-v=\"").append(esc(c.name)).append("\"><a href=\"#\" class=\"sinif-git\" title=\"Bu sınıfın metotlarını göster\">")
              .append(sinifAdi(c.name)).append("</a></td>");
            sayi(sb, c.methods.size(), false);
            sayi(sb, c.wmc(), false);
            sayi(sb, c.maxCc(), c.maxCc() > cc);
            sayi(sb, c.deps.size(), false);
            sayi(sb, fp, false);
            if (koku > 0) sb.append("<td class=\"num\" data-v=\"").append(koku).append("\"><span class=\"rozet r-koku\">")
                            .append(koku).append(" metot</span></td>");
            else sb.append("<td class=\"num bos\" data-v=\"0\">–</td>");
            sb.append("</tr>\n");
        }
        sb.append("</tbody>\n</table>\n</div></div>\n");

        // ---- metotlar tablosu
        sb.append("<div class=\"panel\" id=\"p-metotlar\" hidden><div class=\"kaydir\">\n<table class=\"veri\" id=\"metotlar\">\n<thead><tr>")
          .append("<th>Sınıf</th><th>Metot</th>")
          .append("<th title=\"Parametre tipleri → dönüş tipi. Ham tanımlayıcı için üzerine gelin.\">İmza</th>")
          .append(th("CC", "Çevrimsel karmaşıklık"))
          .append(th("PARAM", "Parametre sayısı"))
          .append(th("INSN", "Bytecode talimat sayısı"))
          .append("<th>Lambda</th><th>Koku adayları</th>")
          .append("</tr></thead>\n<tbody>\n");
        for (int i = 0; i < metotlar.size(); i++) {
            MetricsAnalyzer.MethodMetric m = metotlar.get(i);
            MetricsAnalyzer.ClassMetric c = metotSahipleri.get(i);
            boolean kokulu = m.ccYuksek() || m.lpl() || m.lm();
            sb.append("<tr").append(kokulu ? " class=\"kokulu\" data-k=\"1\"" : "")
              .append(" data-ara=\"").append(esc((c.name + " " + m.name).toLowerCase(Locale.ROOT))).append("\">")
              .append("<td class=\"ad\" data-v=\"").append(esc(c.name)).append("\" title=\"").append(esc(c.name)).append("\"><b>")
              .append(esc(c.name.substring(c.name.lastIndexOf('.') + 1))).append("</b></td>")
              .append("<td data-v=\"").append(esc(m.name)).append("\">").append(metotAdi(m.name)).append("</td>")
              .append("<td><code title=\"").append(esc(m.desc)).append("\">").append(esc(imza(m.desc))).append("</code></td>");
            sayi(sb, m.cc, m.ccYuksek());
            sayi(sb, m.params, m.lpl());
            sayi(sb, m.insns, m.lm());
            sb.append("<td>").append(m.synthetic ? "<span class=\"rozet r-lambda\">λ lambda</span>" : "").append("</td><td>");
            if (m.ccYuksek()) sb.append("<span class=\"rozet r-cc\">Karmaşık metot</span>");
            if (m.lpl()) sb.append("<span class=\"rozet r-lpl\">Long Parameter List</span>");
            if (m.lm()) sb.append("<span class=\"rozet r-lm\">Long Method</span>");
            sb.append("</td></tr>\n");
        }
        sb.append("</tbody>\n</table>\n</div></div>\n");

        // ---- aciklamalar
        sb.append("<footer>\n<h2>Okuma kılavuzu</h2>\n<dl>\n")
          .append("<dt><span class=\"ornek-satir\"></span>Kırmızı kenarlı satır</dt><dd>En az bir koku kuralını tetikleyen sınıf veya metot.</dd>\n")
          .append("<dt><span class=\"asim\">12</span></dt><dd>Eşiği aşan değer (bu değer yüzünden etiket konmuştur).</dd>\n")
          .append("<dt>CC</dt><dd>Çevrimsel karmaşıklık: 1 + koşullu dallanma + switch case + catch sayısı. CC &gt; ").append(cc).append(" ise <span class=\"rozet r-cc\">Karmaşık metot</span></dd>\n")
          .append("<dt>PARAM</dt><dd>Parametre sayısı. PARAM ≥ ").append(lpl).append(" ise <span class=\"rozet r-lpl\">Long Parameter List</span></dd>\n")
          .append("<dt>INSN</dt><dd>Bytecode talimat sayısı. INSN ≥ ").append(lm).append(" ise <span class=\"rozet r-lm\">Long Method</span>(inceleme adayı; derleyici ek kod üretebilir).</dd>\n")
          .append("<dt>NOM / WMC / MAXCC</dt><dd>Sınıfın metot sayısı / metotların CC toplamı / en yüksek CC.</dd>\n")
          .append("<dt>FANOUT / FANOUT_PROJ</dt><dd>Sınıfın bağımlı olduğu farklı sınıf sayısı / bunlardan analiz edilen projeye ait olanlar.</dd>\n")
          .append("<dt>&lt;init&gt; / &lt;clinit&gt;</dt><dd>Yapıcı metot / statik başlatma bloğu (derleyicinin verdiği adlar).</dd>\n")
          .append("</dl>\n<p class=\"meta\">Sütun başlığına tıklayınca sıralanır (ikinci tıklama yönü çevirir). Bir sınıf adına tıklayınca o sınıfın metotları açılır.</p>\n")
          .append("</footer>\n<script>\n").append(JS).append("</script>\n</body>\n</html>\n");

        try (Writer w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(dosya), StandardCharsets.UTF_8))) {
            w.write(sb.toString());
        }
    }

    // ------------------------------------------------------------------ yardimcilar

    static int kokuAdayiSayisi(MetricsAnalyzer.ClassMetric c) {
        int n = 0;
        for (MetricsAnalyzer.MethodMetric m : c.methods) if (m.ccYuksek() || m.lpl() || m.lm()) n++;
        return n;
    }

    /** "(Ljava/lang/String;DI)Ljava/lang/String;" -> "(String, double, int) → String" */
    static String imza(String desc) {
        StringJoiner j = new StringJoiner(", ", "(", ")");
        for (Type t : Type.getArgumentTypes(desc)) j.add(kisaTip(t));
        Type donus = Type.getReturnType(desc);
        return donus.getSort() == Type.VOID ? j.toString() : j + " → " + kisaTip(donus);
    }

    /** "java.util.Map$Entry[]" -> "Map$Entry[]" */
    static String kisaTip(Type t) {
        String ad = t.getClassName();
        return ad.substring(ad.lastIndexOf('.') + 1);
    }

    /** Paket adi soluk, sinif adi kalin. */
    static String sinifAdi(String tamAd) {
        int i = tamAd.lastIndexOf('.');
        if (i < 0) return "<b>" + esc(tamAd) + "</b>";
        return "<span class=\"pkg\">" + esc(tamAd.substring(0, i + 1)) + "</span><b>" + esc(tamAd.substring(i + 1)) + "</b>";
    }

    static String metotAdi(String ad) {
        if (ad.equals("<init>")) return "&lt;init&gt; <span class=\"ipucu\">yapıcı</span>";
        if (ad.equals("<clinit>")) return "&lt;clinit&gt; <span class=\"ipucu\">statik blok</span>";
        return esc(ad);
    }

    static String th(String ad, String aciklama) {
        return "<th class=\"num\" title=\"" + esc(aciklama) + "\">" + esc(ad) + "</th>";
    }

    static void kart(StringBuilder sb, String sinif, String baslik, int deger, String alt) {
        sb.append("<div class=\"kart ").append(sinif).append("\"><div class=\"kb\">").append(baslik)
          .append("</div><div class=\"kd\">").append(String.format(Locale.ROOT, "%,d", deger).replace(',', '.'))
          .append("</div><div class=\"ka\">").append(alt).append("</div></div>\n");
    }

    static void sayi(StringBuilder sb, long deger, boolean asim) {
        sb.append("<td class=\"num\" data-v=\"").append(deger).append("\">");
        if (asim) sb.append("<span class=\"asim\">").append(deger).append("</span>");
        else sb.append(deger);
        sb.append("</td>");
    }

    static String esc(String s) {
        StringBuilder b = new StringBuilder(s.length() + 8);
        for (char ch : s.toCharArray()) {
            switch (ch) {
                case '&': b.append("&amp;"); break;
                case '<': b.append("&lt;"); break;
                case '>': b.append("&gt;"); break;
                case '"': b.append("&quot;"); break;
                default: b.append(ch);
            }
        }
        return b.toString();
    }

    // ------------------------------------------------------------------ gomulu stil ve betik

    static final String CSS = String.join("\n",
        ":root{--zemin:#f5f6f8;--kart:#fff;--yazi:#1d2330;--soluk:#6a7282;--cizgi:#e3e6eb;--vurgu:#2f5bd3;",
        "  --kirmizi:#c4321f;--kirmizi-z:#fdecea;--sari:#8a5300;--sari-z:#fdf1d6;--mor:#5b3cc4;--mor-z:#eee9fd;--yesil:#1e7a4f;--yesil-z:#e3f4ea}",
        "*{box-sizing:border-box}",
        "body{margin:0;padding:28px 32px 48px;background:var(--zemin);color:var(--yazi);font:14px/1.45 system-ui,-apple-system,'Segoe UI',Roboto,sans-serif}",
        "h1{margin:0 0 6px;font-size:24px;letter-spacing:-.01em}",
        "h2{font-size:16px;margin:0 0 10px}",
        "code{font:12.5px ui-monospace,SFMono-Regular,Menlo,Consolas,monospace}",
        ".meta{margin:0;color:var(--soluk);display:flex;flex-wrap:wrap;gap:6px 22px}",
        ".kartlar{display:grid;grid-template-columns:repeat(auto-fit,minmax(190px,1fr));gap:12px;margin:22px 0 10px}",
        ".kart{background:var(--kart);border:1px solid var(--cizgi);border-radius:10px;padding:14px 16px;border-top:4px solid var(--vurgu)}",
        ".kart.k-cc{border-top-color:var(--kirmizi)}.kart.k-lpl{border-top-color:#d99a1e}.kart.k-lm{border-top-color:var(--mor)}",
        ".kb{color:var(--soluk);font-size:12.5px;font-weight:600}",
        ".kd{font-size:30px;font-weight:700;margin:2px 0;font-variant-numeric:tabular-nums}",
        ".ka{color:var(--soluk);font-size:12.5px}",
        ".not{background:var(--sari-z);color:var(--sari);border-radius:8px;padding:8px 12px;margin:6px 0 0}",
        ".arac{display:flex;flex-wrap:wrap;align-items:center;gap:10px 18px;margin:22px 0 10px}",
        ".sekmeler{display:flex;background:#e7e9ee;border-radius:9px;padding:3px}",
        ".sekmeler button{border:0;background:none;padding:7px 16px;border-radius:7px;font:inherit;font-weight:600;color:var(--soluk);cursor:pointer}",
        ".sekmeler button.aktif{background:var(--kart);color:var(--yazi);box-shadow:0 1px 2px rgba(0,0,0,.08)}",
        ".sekmeler span{font-weight:400;color:var(--soluk);font-size:12.5px}",
        "#ara{flex:0 1 320px;padding:8px 12px;border:1px solid var(--cizgi);border-radius:8px;font:inherit;background:var(--kart)}",
        "label{color:var(--soluk);cursor:pointer;user-select:none}",
        ".panel{background:var(--kart);border:1px solid var(--cizgi);border-radius:10px;overflow:hidden}",
        ".kaydir{max-height:72vh;overflow:auto}",
        "table{border-collapse:separate;border-spacing:0;width:100%}",
        "th{position:sticky;top:0;z-index:1;background:#f0f2f5;text-align:left;font-size:12.5px;font-weight:600;color:#424a59;",
        "  padding:9px 12px;border-bottom:1px solid var(--cizgi);cursor:pointer;white-space:nowrap;user-select:none}",
        "th:hover{background:#e6e9ee}",
        "th.a::after{content:' ▲';font-size:10px}th.z::after{content:' ▼';font-size:10px}",
        "td{padding:7px 12px;border-bottom:1px solid #eef0f3;vertical-align:middle}",
        "tbody tr:hover td{background:#f3f6fe}",
        "tr.kokulu td{background:#fff8f7}",
        "tr.kokulu td:first-child{box-shadow:inset 3px 0 0 var(--kirmizi)}",
        ".num{text-align:right;font-variant-numeric:tabular-nums}",
        "td.bos{color:#b8bec9}",
        ".ad{max-width:520px;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}",
        ".ad a{color:inherit;text-decoration:none}.ad a:hover b{color:var(--vurgu);text-decoration:underline}",
        ".pkg{color:var(--soluk)}",
        ".ipucu{color:var(--soluk);font-size:11.5px;margin-left:4px}",
        "td code{color:#3d4554}",
        "#metotlar td:last-child,#metotlar td:nth-child(-n+2){white-space:nowrap}#metotlar td:nth-child(-n+2){width:1%}",
        ".asim{display:inline-block;min-width:28px;padding:1px 6px;border-radius:5px;background:var(--kirmizi-z);color:var(--kirmizi);font-weight:700}",
        ".rozet{display:inline-block;padding:2px 8px;border-radius:999px;font-size:11.5px;font-weight:600;margin:1px 4px 1px 0;white-space:nowrap}",
        ".r-cc,.r-koku{background:var(--kirmizi-z);color:var(--kirmizi)}",
        ".r-lpl{background:var(--sari-z);color:var(--sari)}",
        ".r-lm{background:var(--mor-z);color:var(--mor)}",
        ".r-lambda{background:var(--yesil-z);color:var(--yesil)}",
        "footer{margin-top:28px;background:var(--kart);border:1px solid var(--cizgi);border-radius:10px;padding:16px 20px}",
        "dl{display:grid;grid-template-columns:max-content 1fr;gap:6px 18px;margin:0 0 12px}",
        "dt{font-weight:600;white-space:nowrap}dd{margin:0;color:#3d4554}",
        ".ornek-satir{display:inline-block;width:4px;height:14px;background:var(--kirmizi);vertical-align:-2px;margin-right:6px}",
        "@media print{body{background:#fff;padding:0}.arac,.ad a{pointer-events:none}.arac{display:none}",
        "  .panel[hidden]{display:block}.panel{margin-bottom:18px;break-inside:auto}.kaydir{max-height:none;overflow:visible}",
        "  th{position:static}tr{break-inside:avoid}}",
        "");

    static final String JS = String.join("\n",
        "(function(){",
        "  var ara=document.getElementById('ara'), yalniz=document.getElementById('yalniz');",
        "  var tablolar=document.querySelectorAll('table.veri');",
        "  function hucre(r,i){var c=r.cells[i];return c.hasAttribute('data-v')?c.getAttribute('data-v'):c.textContent;}",
        "  // Siralama: sayisal sutunda ilk tiklama buyukten kucuge",
        "  tablolar.forEach(function(t){",
        "    var basliklar=t.tHead.rows[0].cells;",
        "    Array.prototype.forEach.call(basliklar,function(th,i){",
        "      th.addEventListener('click',function(){",
        "        var num=th.classList.contains('num');",
        "        var yon=th.classList.contains('z')?'a':th.classList.contains('a')?'z':(num?'z':'a');",
        "        Array.prototype.forEach.call(basliklar,function(x){x.classList.remove('a','z');});",
        "        th.classList.add(yon);",
        "        var tb=t.tBodies[0], satirlar=Array.prototype.slice.call(tb.rows);",
        "        satirlar.sort(function(r1,r2){",
        "          var a=hucre(r1,i), b=hucre(r2,i);",
        "          var k=num?(a-b):a.localeCompare(b,'tr');",
        "          return yon==='a'?k:-k;",
        "        });",
        "        satirlar.forEach(function(r){tb.appendChild(r);});",
        "      });",
        "    });",
        "  });",
        "  // Arama ve 'yalnizca koku adaylari'",
        "  function suz(){",
        "    var q=ara.value.trim().toLowerCase(), y=yalniz.checked;",
        "    tablolar.forEach(function(t){",
        "      var n=0, top=t.tBodies[0].rows.length;",
        "      Array.prototype.forEach.call(t.tBodies[0].rows,function(r){",
        "        var g=(!y||r.hasAttribute('data-k'))&&(!q||r.getAttribute('data-ara').indexOf(q)>=0);",
        "        r.hidden=!g; if(g)n++;",
        "      });",
        "      document.getElementById(t.id+'-sayi').textContent=(n===top?top:n+' / '+top);",
        "    });",
        "  }",
        "  ara.addEventListener('input',suz); yalniz.addEventListener('change',suz);",
        "  // Sekmeler",
        "  var dugmeler=document.querySelectorAll('.sekmeler button');",
        "  function sekme(ad){",
        "    dugmeler.forEach(function(d){d.classList.toggle('aktif',d.getAttribute('data-s')===ad);});",
        "    document.querySelectorAll('.panel').forEach(function(p){p.hidden=(p.id!=='p-'+ad);});",
        "  }",
        "  dugmeler.forEach(function(d){d.addEventListener('click',function(){sekme(d.getAttribute('data-s'));});});",
        "  // Sinif adina tiklayinca o sinifin metotlari",
        "  document.querySelectorAll('.sinif-git').forEach(function(a){",
        "    a.addEventListener('click',function(e){",
        "      e.preventDefault();",
        "      ara.value=a.parentNode.getAttribute('data-v'); suz(); sekme('metotlar');",
        "    });",
        "  });",
        "  suz();",
        "})();",
        "");
}
