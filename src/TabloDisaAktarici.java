import javax.swing.JTable;
import java.io.*;
import java.nio.charset.StandardCharsets;

/**
 * Bir tabloyu ekranda gorundugu haliyle (filtre ve siralama uygulanmis) CSV dosyasina yazar.
 * Turkce Excel'de dogrudan acilabilmesi icin ayirici olarak ';' ve dosya basinda UTF-8 BOM kullanilir.
 */
class TabloDisaAktarici {

    static final char AYIRICI = ';';

    /** Yazilan veri satiri sayisini (baslik haric) dondurur. */
    static int disaAktar(JTable tablo, File dosya) throws IOException {
        try (Writer w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(dosya), StandardCharsets.UTF_8))) {
            w.write('﻿'); // Excel'in dosyayi UTF-8 olarak tanimasi icin
            int sutunSayisi = tablo.getColumnCount();
            for (int s = 0; s < sutunSayisi; s++) {
                if (s > 0) w.write(AYIRICI);
                w.write(hucre(tablo.getColumnName(s)));
            }
            w.write("\r\n");
            for (int r = 0; r < tablo.getRowCount(); r++) {   // gorunen satirlar, gorunen sirayla
                for (int s = 0; s < sutunSayisi; s++) {
                    if (s > 0) w.write(AYIRICI);
                    w.write(hucre(tablo.getValueAt(r, s)));
                }
                w.write("\r\n");
            }
            return tablo.getRowCount();
        }
    }

    /** Ayirici, tirnak veya satir sonu iceren degerleri tirnak icine alir (ornegin metot tanimlayicilarindaki ';'). */
    static String hucre(Object deger) {
        String s = deger == null ? "" : deger.toString();
        if (s.indexOf(AYIRICI) >= 0 || s.indexOf('"') >= 0 || s.indexOf('\n') >= 0 || s.indexOf('\r') >= 0)
            return '"' + s.replace("\"", "\"\"") + '"';
        return s;
    }
}
