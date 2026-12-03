import javax.swing.table.AbstractTableModel;
import java.util.*;

/**
 * Arayuzdeki "Metotlar" sekmesinin tablosu: her satir bir metot.
 * Koku etiketleri MethodMetric'in ccYuksek(), lpl() ve lm() metotlarindan okunur;
 * esikler arayuzde degistirildiginde tablo yeniden cizilir ve etiketler guncellenir.
 */
class MetotTabloModeli extends AbstractTableModel {

    static final String[] SUTUNLAR = {"Sınıf", "Metot", "Tanımlayıcı", "CC", "PARAM", "INSN", "Lambda", "Koku adayları"};

    private final List<MetricsAnalyzer.ClassMetric> sahipler = new ArrayList<>();
    private final List<MetricsAnalyzer.MethodMetric> metotlar = new ArrayList<>();

    void yukle(Collection<MetricsAnalyzer.ClassMetric> siniflar) {
        sahipler.clear();
        metotlar.clear();
        for (MetricsAnalyzer.ClassMetric c : siniflar)
            for (MetricsAnalyzer.MethodMetric m : c.methods) {
                sahipler.add(c);
                metotlar.add(m);
            }
        fireTableDataChanged();
    }

    MetricsAnalyzer.ClassMetric sahip(int satir) { return sahipler.get(satir); }
    MetricsAnalyzer.MethodMetric metot(int satir) { return metotlar.get(satir); }
    List<MetricsAnalyzer.MethodMetric> tumMetotlar() { return metotlar; }

    static boolean kokuluMu(MetricsAnalyzer.MethodMetric m) {
        return m.ccYuksek() || m.lpl() || m.lm();
    }

    /** Metodun tetikledigi kurallarin adlari, ornegin "Long Parameter List, Long Method". */
    static String kokular(MetricsAnalyzer.MethodMetric m) {
        List<String> k = new ArrayList<>();
        if (m.ccYuksek()) k.add("Karmaşık metot");
        if (m.lpl()) k.add("Long Parameter List");
        if (m.lm()) k.add("Long Method");
        return String.join(", ", k);
    }

    @Override public int getRowCount() { return metotlar.size(); }
    @Override public int getColumnCount() { return SUTUNLAR.length; }
    @Override public String getColumnName(int sutun) { return SUTUNLAR[sutun]; }

    @Override
    public Class<?> getColumnClass(int sutun) {
        return (sutun >= 3 && sutun <= 5) ? Integer.class : String.class;
    }

    @Override
    public Object getValueAt(int satir, int sutun) {
        MetricsAnalyzer.MethodMetric m = metotlar.get(satir);
        switch (sutun) {
            case 0: return sahipler.get(satir).name;
            case 1: return m.name;
            case 2: return m.desc;
            case 3: return m.cc;
            case 4: return m.params;
            case 5: return m.insns;
            case 6: return m.synthetic ? "Evet" : "";
            default: return kokular(m);
        }
    }
}
