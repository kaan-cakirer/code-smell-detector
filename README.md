# Kod Kokusu Dedektörü (BLM3010)

Derlenmiş Java sınıflarını (`.class`, klasör veya `.jar`) ASM kütüphanesiyle okuyup sınıf ve metot metrikleri hesaplayan, eşik kurallarıyla kod kokusu adaylarını işaretleyen araç.

| Metrik | Düzey | Koku kuralı (varsayılan eşik) |
|---|---|---|
| CC (çevrimsel karmaşıklık) | Metot | Karmaşık metot: CC > 10 |
| PARAM (parametre sayısı) | Metot | Long Parameter List: PARAM ≥ 5 |
| INSN (bytecode talimat sayısı) | Metot | Long Method (inceleme adayı): INSN ≥ 150 |
| WMC, MAXCC, NOM | Sınıf | |
| FANOUT, FANOUT_PROJ | Sınıf | |

## Kullanım

Gereken: JDK 11 veya üzeri. Komutlar proje klasöründe çalıştırılır.

```bash
./derle.sh                                    # src/ klasörünü out/ klasörüne derler
./arayuz.sh                                   # grafik arayüzü açar
./arayuz.sh ornekler/kucuk-ornek/classes      # arayüzü açıp bu klasörü hemen analiz eder
./olc.sh ornekler/kucuk-ornek/classes -v      # komut satırı aracı
./olc.sh ornekler/buyuk-ornek/commons-lang-classes -csv sonuclar/commons-lang.csv
./olc.sh ornekler/buyuk-ornek/commons-lang-classes -html sonuclar/commons-lang-rapor.html
```

Windows'ta betikler yerine (sınıf yolu ayırıcısı `;`):

```bat
javac --release 11 -encoding UTF-8 -cp lib/asm-9.7.jar -d out src/*.java
java -cp "lib/asm-9.7.jar;out" AnalizPenceresi
java -cp "lib/asm-9.7.jar;out" MetricsAnalyzer ornekler/kucuk-ornek/classes -v
```

### Arayüz

- **Klasör seç / .jar-.class seç:** Analiz arka planda çalışır, pencere donmaz.
- **Sınıflar ve Metotlar sekmeleri:** Sütun başlığına tıklayınca sıralanır. Koku adayı olan satırlar kırmızımsı renktedir.
- **Eşikler:** Değiştirildiği anda koku etiketleri ve renkler güncellenir.
- **Ara / Yalnızca koku adayları:** Tabloyu filtreler. Bir sınıfa çift tıklayınca o sınıfın metotları açılır.
- **CSV dışa aktar:** Açık sekmedeki tabloyu ekranda göründüğü haliyle (filtre ve sıralama dahil) kaydeder. Dosya `;` ayırıcılı ve UTF-8 BOM'ludur, Türkçe Excel'de doğrudan açılır.
- **HTML rapor:** İki tabloyu ve özet kartlarını tarayıcıda açılan, renkli ve okunaklı tek bir dosyaya kaydeder (sıralama, arama ve yazdırma destekli). Ayrıntılı anlatım: [SAS/ARAYUZ_KULLANIM_REHBERI.md](SAS/ARAYUZ_KULLANIM_REHBERI.md)

### LLM ile açıklama

Metotlar sekmesinde bir koku adayı seçip **LLM ile açıkla** düğmesine basınca bulgu büyük dil modeline açıklatılır.

- Kokuyu kurallar bulur, model yalnızca açıklar ve düzeltme önerir.
- Kaynak kod veya bytecode gönderilmez. Gönderilen adlar, ölçütler ve eşikler penceredeki **Modele giden veri** sekmesinde görünür.
- Kurulum: `.env.example` dosyasını `.env` adıyla kopyalayıp Gemini API anahtarını yazın. `LLM_BASE_URL` ve `LLM_MODEL` ile OpenAI uyumlu başka bir servis de kullanılabilir.
- Anahtar yoksa araç aynı şekilde çalışır, yalnızca bu düğme açıklama üretemez.

### Komut satırı seçenekleri

| Seçenek | Açıklama |
|---|---|
| `-v` | Her metodun CC, PARAM ve INSN değerini ve sınıfın bağımlılıklarını yazdırır |
| `-csv dosya.csv` | Sınıf düzeyini `dosya.csv`, metot düzeyini `dosya_methods.csv` olarak kaydeder |
| `-html rapor.html` | Sonuçları tarayıcıda açılan biçimli bir rapor olarak kaydeder |
| `-lpl N` | Long Parameter List eşiği (varsayılan 5) |
| `-lm N` | Long Method eşiği (varsayılan 150) |

## Klasörler

| Klasör | İçerik |
|---|---|
| `src/` | Aracın kaynak kodu. Metrikler `MetricsAnalyzer.java`'da, arayüz `AnalizPenceresi.java`'da, HTML rapor `HtmlRapor.java`'da, LLM açıklaması `LlmAciklayici.java`'da. |
| `lib/` | ASM 9.7 kütüphanesi |
| `ornekler/` | Analiz edilen örnekler: doğrulama (`kucuk-ornek`), yeni metrikler (`yeni-metrik-ornek`), derleyici tuzakları (`tuzak-ornek`), Apache Commons Lang (`buyuk-ornek`), ilk ön çalışma (`on-calisma`) |
| `sonuclar/` | Commons Lang ve örneklerin çıktıları |
| `SAS/` | Raporlar, notlar, arayüz kullanım rehberi ve ekran görüntüleri |
| `out/` | Derlenmiş araç (`./derle.sh` yeniden üretir) |
