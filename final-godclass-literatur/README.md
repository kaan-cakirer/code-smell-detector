# God Class Deneyi

God Class tespiti yapan çalışmaların ölçtüğü projeler, aynı sürümleriyle bu araçta yeniden ölçülür. Amaç, literatürdeki iki yöntemin sonuçlarını yayımlanmış sayılarla karşılaştırmaktır.

- **Lanza ve Marinescu (2006):** WMC ≥ 47, ATFD > 5 ve TCC < 1/3
- **DECOR Blob kural kartı (Moha vd., 2010):** NMD + NAD, LCOM5, sınıf adı ve veri sınıfı kullanımı

WMC, NOM ve FANOUT değerleri ana aracın `MetricsAnalyzer` sınıfından alınır. ATFD, TCC, LCOM5, NMD ve NAD bu klasördeki `GodClassDeney` sınıfında hesaplanır.

## Çalıştırma

Komut proje kökünden çalıştırılır. Gerekenler: JDK 11 veya üzeri, `curl` ve ilk çalıştırma için internet (yaklaşık 50 MB indirilir).

```bash
./final-godclass-literatur/deney/calistir.sh
```

## Dosyalar

| Dosya | İçerik |
|---|---|
| `deney/GodClassDeney.java` | Ek ölçütler ve kurallar |
| `deney/indir.sh` | Projelerin ilgili sürümlerini Apache arşivinden ve Maven Central'dan indirir |
| `deney/calistir.sh` | Deneyi derler ve bütün projelerde çalıştırır |
| `sonuclar/` | Her proje için `.txt` (özet) ve `.csv` (bütün sınıflar) |

## Sonuçların özeti

| Karşılaştırma | Yayımlanan | Bu araç |
|---|---|---|
| Lucene, Lanza-Marinescu (Olbrich vd., 2009) | 5 | 5 |
| Xerces, Lanza-Marinescu (Olbrich vd., 2009) | 69 | 57 |
| Xerces 2.7.0, DECOR (Moha vd., 2010) | 44 | 71 (sınıf adı koşulu çıkarılınca üst düzey sınıflarda 45) |

Makaleler sınıf listelerini yayımlamadığı için yalnızca sayılar karşılaştırılmıştır.
