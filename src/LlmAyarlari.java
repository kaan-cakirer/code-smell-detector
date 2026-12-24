import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/**
 * Dil modeli baglanti ayarlari. Once proje klasorundeki .env dosyasina, orada yoksa ortam degiskenlerine bakilir.
 *   LLM_API_KEY  : servis anahtari (.env git'e girmez, .gitignore icinde)
 *                  Gemini kullanilirken GEMINI_API_KEY adi da gecerlidir
 *   LLM_BASE_URL : OpenAI uyumlu servisin adresi, sonuna /chat/completions eklenir
 *   LLM_MODEL    : model adi; virgulle birden fazla yazilirsa cevap vermeyenin yerine siradaki denenir
 */
class LlmAyarlari {

    static final String VARSAYILAN_ADRES = "https://generativelanguage.googleapis.com/v1beta/openai";
    static final String VARSAYILAN_MODEL = "gemini-3.5-flash-lite, gemini-3.6-flash, gemini-3.8-flash";

    final String anahtar, adres, model;

    LlmAyarlari(String anahtar, String adres, String model) {
        this.anahtar = anahtar;
        this.adres = adres;
        this.model = model;
    }

    static LlmAyarlari oku(Path envDosyasi) throws IOException {
        Map<String, String> env = Files.exists(envDosyasi) ? envOku(envDosyasi) : Map.of();
        String adres = deger(env, "LLM_BASE_URL", VARSAYILAN_ADRES);
        while (adres.endsWith("/")) adres = adres.substring(0, adres.length() - 1);
        String anahtar = deger(env, "LLM_API_KEY", "");
        // GEMINI_API_KEY yalnizca Gemini adresine gonderilir, baska bir servise sizmaz
        if (anahtar.isEmpty() && adres.equals(VARSAYILAN_ADRES)) anahtar = deger(env, "GEMINI_API_KEY", "");
        return new LlmAyarlari(anahtar, adres, deger(env, "LLM_MODEL", VARSAYILAN_MODEL));
    }

    private static String deger(Map<String, String> env, String ad, String varsayilan) {
        String d = env.get(ad);
        if (d == null || d.isEmpty()) d = System.getenv(ad);
        return d == null || d.trim().isEmpty() ? varsayilan : d.trim();
    }

    /** AD=deger satirlarini okur; bos satirlar ve # ile baslayanlar atlanir, degerin tirnaklari kaldirilir. */
    static Map<String, String> envOku(Path dosya) throws IOException {
        Map<String, String> m = new HashMap<>();
        for (String satir : Files.readAllLines(dosya, StandardCharsets.UTF_8)) {
            satir = satir.replace("\uFEFF", "").trim();
            int esit = satir.indexOf('=');
            if (satir.startsWith("#") || esit <= 0) continue;
            String d = satir.substring(esit + 1).trim();
            if (d.length() >= 2 && (d.charAt(0) == '"' || d.charAt(0) == '\'') && d.charAt(d.length() - 1) == d.charAt(0))
                d = d.substring(1, d.length() - 1).trim();
            m.put(satir.substring(0, esit).trim(), d);
        }
        return m;
    }

    /** Ayar eksik veya hataliysa kullaniciya gosterilecek aciklama, sorun yoksa null. */
    String sorun() {
        URI u;
        try { u = URI.create(adres); } catch (IllegalArgumentException e) { return "LLM_BASE_URL geçerli bir adres değil."; }
        if (u.getHost() == null) return "LLM_BASE_URL geçerli bir adres değil.";
        if (yerelMi()) return null;   // bilgisayarda calisan model anahtar istemez
        if (!"https".equalsIgnoreCase(u.getScheme())) return "LLM_BASE_URL https:// ile başlamalı. Anahtar şifrelenmeden gönderilmez.";
        if (anahtar.isEmpty()) return "API anahtarı bulunamadı.\nProje klasöründeki .env dosyasında GEMINI_API_KEY= (veya LLM_API_KEY=) satırına anahtarı yapıştırıp kaydedin.";
        if (!anahtar.chars().allMatch(c -> c > 32 && c < 127)) return "API anahtarının içinde boşluk veya geçersiz karakter var. Anahtarı yeniden kopyalayın.";
        return null;
    }

    List<String> modeller() {
        List<String> l = new ArrayList<>();
        for (String m : model.split(",")) if (!m.trim().isEmpty()) l.add(m.trim());
        return l;
    }

    boolean geminiMi() { return adres.equals(VARSAYILAN_ADRES); }

    private boolean yerelMi() {
        String h = URI.create(adres).getHost();
        return "localhost".equals(h) || "127.0.0.1".equals(h);
    }
}
