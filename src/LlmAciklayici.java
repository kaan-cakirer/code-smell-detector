import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;

/**
 * Aciklama katmani: kural katmaninin buldugu koku adayini buyuk dil modeline aciklatir.
 *
 * Temel ilke: kokunun var olup olmadigina kurallar (K1, K2, K3) karar verir, model yalnizca aciklar.
 * Modele kaynak kod veya bytecode gonderilmez; yalnizca adlar, olcut degerleri ve esikler gonderilir.
 */
class LlmAciklayici {

    static final String YONERGE =
            "Sen deneyimli bir Java kod inceleme uzmanısın. Sana, derlenmiş Java dosyalarını (bytecode) ölçen bir aracın "
            + "kural tabanlı bir bulgusu JSON olarak verilecek. Bulgunun var olup olmadığına kural karar verdi; bu kararı değiştirme.\n"
            + "Kaynak kodu görmüyorsun. Metodun içeriği hakkında kesin bilgi verme; ad ve imzadan yaptığın çıkarımları tahmin olarak belirt. "
            + "Verilen sayıların dışında sayı uydurma.\n"
            + "CYCLO ve INSN bytecode üzerinden ölçülür, kaynak koddan yüksek çıkabilir. derleyici_uyarisi doluysa bunu açıkla.\n"
            + "Türkçe ve düz metin yaz, Markdown kullanma. En fazla 170 kelime kullan. Şu üç başlığı aynen kullan:\n"
            + "Ne anlama geliyor?\nNasıl düzeltilir?\nDikkat edilecek nokta\n"
            + "İkinci başlıkta Fowler kataloğundan uygun bir yeniden düzenleme işlemini İngilizce adıyla öner. "
            + "Üçüncü başlıkta bulgunun yanlış alarm olabileceği durumu belirt.";

    /** Kullaniciya oldugu gibi gosterilebilecek hata. */
    static class LlmHatasi extends IOException {
        final boolean modeleOzgu;   // true ise baska bir model cevap verebilir
        LlmHatasi(String mesaj) { this(mesaj, false); }
        LlmHatasi(String mesaj, boolean modeleOzgu) { super(mesaj); this.modeleOzgu = modeleOzgu; }
    }

    static class Aciklama {
        final String metin, model;
        Aciklama(String metin, String model) { this.metin = metin; this.model = model; }
    }

    private final LlmAyarlari ayar;
    private final Duration sureSiniri;

    LlmAciklayici(LlmAyarlari ayar) { this(ayar, Duration.ofSeconds(30)); }
    LlmAciklayici(LlmAyarlari ayar, Duration sureSiniri) { this.ayar = ayar; this.sureSiniri = sureSiniri; }

    // ------------------------------------------------------------------ modele gidecek veri

    /** Raporda tanimlanan yapilandirilmis baglam. Metot birden fazla kurali tetiklerse "olcut" bir dizi olur. */
    static String baglam(MetricsAnalyzer.ClassMetric c, MetricsAnalyzer.MethodMetric m, int fanoutProj) {
        List<String> kurallar = new ArrayList<>(), olcutler = new ArrayList<>();
        if (m.ccYuksek()) {
            kurallar.add("K1 - Karmaşık metot");
            olcutler.add("{ \"CYCLO\": " + m.cc + ", \"esik\": \"> " + MetricsAnalyzer.CC_ESIK + "\" }");
        }
        if (m.lpl()) {
            kurallar.add("K2 - Long Parameter List");
            olcutler.add("{ \"PARAM\": " + m.params + ", \"esik\": \">= " + MetricsAnalyzer.lplEsik + "\" }");
        }
        if (m.lm()) {
            kurallar.add("K3 - Long Method");
            olcutler.add("{ \"INSN\": " + m.insns + ", \"esik\": \">= " + MetricsAnalyzer.lmEsik + "\" }");
        }
        if (kurallar.isEmpty()) throw new IllegalArgumentException("Metot koku adayi degil: " + m.name);
        String uyari = derleyiciUyarisi(m);
        return "{\n"
                + "  \"sinif\": " + Json.metin(c.name) + ",\n"
                + "  \"metot\": " + Json.metin(m.name + HtmlRapor.imza(m.desc)) + ",\n"
                + "  \"kural\": " + Json.metin(String.join(" + ", kurallar)) + ",\n"
                + "  \"olcut\": " + (olcutler.size() == 1 ? olcutler.get(0) : "[ " + String.join(", ", olcutler) + " ]") + ",\n"
                + "  \"metot_olcutleri\": { \"CYCLO\": " + m.cc + ", \"PARAM\": " + m.params + ", \"INSN\": " + m.insns + " },\n"
                + "  \"sinif_olcutleri\": { \"NOM\": " + c.methods.size() + ", \"WMC\": " + c.wmc()
                + ", \"FANOUT\": " + c.deps.size() + ", \"FANOUT_PROJ\": " + fanoutProj + " },\n"
                + "  \"derleyici_uyarisi\": " + (uyari == null ? "null" : Json.metin(uyari)) + ",\n"
                + "  \"istenen\": \"Bulgunun bu sınıf için anlamını açıkla ve uygun yeniden düzenleme işlemini öner.\"\n"
                + "}";
    }

    /** Yalnizca metot adindan kesin olarak bilinen derleyici etkileri; digerleri yonergede genel olarak anlatilir. */
    static String derleyiciUyarisi(MetricsAnalyzer.MethodMetric m) {
        if (m.name.equals("<clinit>"))
            return "Bu metot statik başlatıcıdır. Statik alan ve dizi değerleri burada doldurulduğu için INSN yüksek çıkabilir.";
        if (m.name.startsWith("lambda$"))
            return "Bu metot bir lambda gövdesidir. Derleyici, dışarıdan kullanılan değişkenleri parametre olarak ekler; PARAM kaynaktakinden yüksek olabilir.";
        return null;
    }

    String istekGovdesi(String model, String baglam) {
        // Gemini 3 modelleri cevaptan once dusunur; kisa bir aciklama icin dusuk seviye yeterli ve daha hizli
        String dusunme = ayar.geminiMi() ? ",\"reasoning_effort\":\"low\"" : "";
        return "{\"model\":" + Json.metin(model) + dusunme + ",\"messages\":["
                + "{\"role\":\"system\",\"content\":" + Json.metin(YONERGE) + "},"
                + "{\"role\":\"user\",\"content\":" + Json.metin(baglam) + "}]}";
    }

    // ------------------------------------------------------------------ servis cagrisi

    /**
     * Modelleri sirayla dener ve ilk gelen aciklamayi dondurur. Anahtar veya baglanti hatasinda hemen durur,
     * cunku baska bir model de ayni hatayi verir. Uzun surebilir, arayuz is parcaciginda cagrilmamalidir.
     */
    Aciklama acikla(String baglam) throws IOException, InterruptedException {
        String sorun = ayar.sorun();
        if (sorun != null) throw new LlmHatasi(sorun);
        StringBuilder denemeler = new StringBuilder();
        for (String model : ayar.modeller()) {
            try {
                return new Aciklama(modeleSor(model, baglam), model);
            } catch (LlmHatasi e) {
                if (!e.modeleOzgu) throw e;
                denemeler.append("\n\n").append(model).append(": ").append(e.getMessage());
            }
        }
        throw new LlmHatasi("Hiçbir model açıklama üretemedi." + denemeler);
    }

    private String modeleSor(String model, String baglam) throws IOException, InterruptedException {
        HttpRequest.Builder istek = HttpRequest.newBuilder(URI.create(ayar.adres + "/chat/completions"))
                .timeout(sureSiniri)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(istekGovdesi(model, baglam), StandardCharsets.UTF_8));
        if (!ayar.anahtar.isEmpty()) istek.header("Authorization", "Bearer " + ayar.anahtar);

        HttpResponse<String> cevap;
        try {
            cevap = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build()
                    .send(istek.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (HttpConnectTimeoutException e) {   // HttpTimeoutException'in alt sinifi, once yakalanmali
            throw new LlmHatasi("Servise bağlanılamadı (15 sn). İnternet, VPN veya okul ağı bağlantıyı engelliyor olabilir.");
        } catch (HttpTimeoutException e) {
            throw new LlmHatasi(sureSiniri.getSeconds() + " saniyede cevap vermedi.", true);
        } catch (IOException e) {
            throw new LlmHatasi("Servise bağlanılamadı. İnternet bağlantısını ve LLM_BASE_URL değerini kontrol edin.");
        }
        if (cevap.statusCode() != 200) {
            int kod = cevap.statusCode();
            throw new LlmHatasi(hataMesaji(model, kod, cevap.body()), kod == 404 || kod == 429 || kod >= 500);
        }
        return cevapMetni(cevap.body());
    }

    static String cevapMetni(String govde) throws LlmHatasi {
        try {
            Map<?, ?> secenek = (Map<?, ?>) ((List<?>) ((Map<?, ?>) Json.oku(govde)).get("choices")).get(0);
            String metin = (String) ((Map<?, ?>) secenek.get("message")).get("content");
            if (metin != null && !metin.isBlank()) return duzMetin(metin);
        } catch (RuntimeException e) {
            throw new LlmHatasi("Servisin cevabı beklenen biçimde değil.");
        }
        throw new LlmHatasi("Boş cevap döndürdü.", true);
    }

    /** Model yonergeye ragmen Markdown kullanirsa isaretleri temizler. */
    static String duzMetin(String s) {
        return s.replace("**", "").replace("`", "").replaceAll("(?m)^#{1,6}\\s*", "").replaceAll("(?m)^\\s*\\*\\s+", "- ").trim();
    }

    String hataMesaji(String model, int kod, String govde) {
        String ayrinti = servisMesaji(govde);
        String kisa;
        if (kod == 401 || kod == 403 || (kod == 400 && ayrinti.toLowerCase(Locale.ROOT).contains("api key")))
            kisa = "API anahtarı kabul edilmedi. .env dosyasındaki anahtarı kontrol edin.";
        else if (kod == 404) kisa = "Model veya adres bulunamadı. LLM_MODEL (" + model + ") ve LLM_BASE_URL değerlerini kontrol edin.";
        else if (kod == 429) kisa = "Kullanım sınırına ulaşıldı. Biraz bekleyip yeniden deneyin veya hesabın kotasını kontrol edin.";
        else if (kod >= 500) kisa = "Servis şu an cevap veremiyor. Biraz sonra yeniden deneyin.";
        else kisa = "Servis isteği reddetti.";
        return kisa + "\nHTTP " + kod + (ayrinti.isEmpty() ? "" : ": " + ayrinti);
    }

    /** {"error":{"message":...}} veya bunun dizi icindeki hali. Anahtar mesajda geciyorsa gizlenir. */
    private String servisMesaji(String govde) {
        try {
            Object o = Json.oku(govde);
            if (o instanceof List) o = ((List<?>) o).get(0);
            Object hata = ((Map<?, ?>) o).get("error");
            Object mesaj = hata instanceof Map ? ((Map<?, ?>) hata).get("message") : hata;
            if (mesaj == null) return "";
            String s = mesaj.toString();
            if (!ayar.anahtar.isEmpty()) s = s.replace(ayar.anahtar, "***");
            return s.length() > 300 ? s.substring(0, 300) + "..." : s;
        } catch (RuntimeException e) {
            return "";
        }
    }
}
