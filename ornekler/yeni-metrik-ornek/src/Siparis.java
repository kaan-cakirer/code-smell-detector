// Yeni iki metrigi (PARAM ve INSN) dogrulamak icin kucuk ornek.
// Her metodun beklenen degerleri araci calistirmadan ONCE elle yazildi.
//
//                      CC   PARAM   Beklenen isaret
//  kayitOlustur         1     7     Long Parameter List  (kisa ama cok parametreli)
//  faturaYazdir         1     1     Long Method          (uzun ama hic dallanmasi yok)
//  indirimHesapla       5     2     hicbiri              (kontrol: normal bir metot)
//
// Mevcut uc metrik (CC, WMC, FANOUT) ilk iki metodu yakalayamaz:
// ikisinin de CC'si 1, yani "en basit metot" gibi gorunuyorlar.
public class Siparis {

    // CC = 1 (hic if/dongu yok), PARAM = 7
    // Govdesi tek satir, ama 7 parametre alan bir metot cagiriciyi zorlar -> Long Parameter List
    public String kayitOlustur(String ad, String soyad, String adres, String sehir,
                               String telefon, double tutar, int adet) {
        return ad + " " + soyad + " / " + adres + ", " + sehir + " / " + telefon + " / " + (tutar * adet);
    }

    // CC = 1 (hic if/dongu yok), PARAM = 1
    // Hic karar noktasi yok ama cok uzun: tek tek satir yazan duz kod -> Long Method
    public void faturaYazdir(String musteri) {
        System.out.println("==========================================");
        System.out.println("              FATURA                      ");
        System.out.println("==========================================");
        System.out.println("Musteri       : " + musteri);
        System.out.println("Firma         : Ornek Ticaret A.S.");
        System.out.println("Adres         : Davutpasa Kampusu, Istanbul");
        System.out.println("Vergi Dairesi : Esenler");
        System.out.println("Vergi No      : 1234567890");
        System.out.println("------------------------------------------");
        System.out.println("Urun 1        : Klavye          x1   500 TL");
        System.out.println("Urun 2        : Fare            x2   300 TL");
        System.out.println("Urun 3        : Monitor         x1  4000 TL");
        System.out.println("Urun 4        : Kablo           x3    90 TL");
        System.out.println("Urun 5        : USB Bellek      x2   400 TL");
        System.out.println("Urun 6        : Kulaklik        x1   750 TL");
        System.out.println("Urun 7        : Mikrofon        x1   900 TL");
        System.out.println("Urun 8        : Kamera          x1  1200 TL");
        System.out.println("Urun 9        : Hoparlor        x2  1100 TL");
        System.out.println("Urun 10       : Mousepad        x1    80 TL");
        System.out.println("------------------------------------------");
        System.out.println("Ara toplam    : " + (500 + 300 + 4000 + 90 + 400 + 750 + 900 + 1200 + 1100 + 80));
        System.out.println("KDV (%20)     : " + (9320 * 20 / 100));
        System.out.println("Genel toplam  : " + (9320 + 9320 * 20 / 100));
        System.out.println("------------------------------------------");
        System.out.println("Odeme sekli   : Kredi Karti");
        System.out.println("Taksit        : Tek cekim");
        System.out.println("Kargo         : Ucretsiz");
        System.out.println("Teslim suresi : 3 is gunu");
        System.out.println("Iade suresi   : 14 gun");
        System.out.println("------------------------------------------");
        System.out.println("Not 1         : Faturanizi saklayiniz.");
        System.out.println("Not 2         : Garanti suresi 2 yildir.");
        System.out.println("Not 3         : Sorulariniz icin 444 0 000");
        System.out.println("Not 4         : www.ornekticaret.com.tr");
        System.out.println("Not 5         : Bizi tercih ettiginiz icin");
        System.out.println("                tesekkur ederiz.");
        System.out.println("==========================================");
        System.out.println("Tarih         : 25.11.2026");
        System.out.println("Kasiyer       : 07");
        System.out.println("Fis No        : 000123");
        System.out.println("==========================================");
        System.out.println("Musteri imza  : ...........................");
        System.out.println("Kasiyer imza  : ...........................");
        System.out.println("==========================================");
        System.out.println("              IYI GUNLER                  ");
        System.out.println("==========================================");
        System.out.println();
        System.out.println();
        System.out.println("Sayfa 1/1");
        System.out.println("Bu belge elektronik ortamda uretilmistir.");
        System.out.println("Islak imza gerektirmez.");
        System.out.println("Sistem kodu   : FTR-2026-11");
        System.out.println("Surum         : 1.0");
        System.out.println("==========================================");
        System.out.println(musteri + " icin fatura yazdirildi.");
        System.out.println("==========================================");
        System.out.println("Kopya         : Musteri nushasi");
        System.out.println("Seri          : A");
        System.out.println("Sira          : 000123");
        System.out.println("Duzenleme     : 25.11.2026 14:00");
        System.out.println("Sevk          : 25.11.2026 16:00");
        System.out.println("==========================================");
    }

    // CC = 1 + 3(if/else if) + 1(&&) = 5, PARAM = 2 -> kontrol amacli, hicbir sey isaretlenmemeli
    public double indirimHesapla(double tutar, boolean uye) {
        if (tutar > 1000 && uye) {
            return tutar * 0.80;
        } else if (tutar > 1000) {
            return tutar * 0.90;
        } else if (uye) {
            return tutar * 0.95;
        }
        return tutar;
    }
}
