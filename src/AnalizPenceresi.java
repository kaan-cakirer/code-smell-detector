import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableColumnModel;
import javax.swing.table.TableRowSorter;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.function.IntPredicate;

/**
 * Kod kokusu dedektorunun grafik arayuzu.
 *
 * Analizi komut satiri araciyla ayni motor yapar (MetricsAnalyzer.analizEt); bu sinif yalnizca
 * sonuclari tablolarda gosterir, filtreler ve disa aktarir. Analiz arka planda calistigi icin
 * buyuk projelerde de pencere donmaz. Secilen koku adayini dil modeline AciklamaPenceresi aciklatir.
 *
 * Calistirma:  java -cp lib/asm-9.7.jar:out AnalizPenceresi [klasor | .jar | .class]
 */
public class AnalizPenceresi extends JFrame {

    static final Color KOKU_RENGI = new Color(255, 226, 222);

    final SinifTabloModeli sinifModel = new SinifTabloModeli();
    final MetotTabloModeli metotModel = new MetotTabloModeli();
    final JTable sinifTablo = new JTable(sinifModel);
    final JTable metotTablo = new JTable(metotModel);
    final TableRowSorter<SinifTabloModeli> sinifSiralayici = new TableRowSorter<>(sinifModel);
    final TableRowSorter<MetotTabloModeli> metotSiralayici = new TableRowSorter<>(metotModel);

    final JSpinner ccEsik  = new JSpinner(new SpinnerNumberModel(MetricsAnalyzer.CC_ESIK, 1, 10000, 1));
    final JSpinner lplEsik = new JSpinner(new SpinnerNumberModel(MetricsAnalyzer.lplEsik, 1, 255, 1));
    final JSpinner lmEsik  = new JSpinner(new SpinnerNumberModel(MetricsAnalyzer.lmEsik, 1, 100000, 10));
    final JTextField arama = new JTextField(22);
    final JCheckBox yalnizAdaylar = new JCheckBox("Yalnızca koku adayları");

    final JButton klasorButonu = new JButton("Klasör seç...");
    final JButton dosyaButonu = new JButton(".jar / .class seç...");
    final JButton disaAktarButonu = new JButton("CSV dışa aktar...");
    final JButton htmlButonu = new JButton("HTML rapor...");
    final JButton llmButonu = new JButton("LLM ile açıkla...");
    final JLabel yolEtiketi = new JLabel("Henüz analiz yapılmadı. Bir klasör, .jar paketi veya .class dosyası seçin.");
    final JLabel durumEtiketi = new JLabel(" ");
    final JProgressBar ilerleme = new JProgressBar();
    final JTabbedPane sekmeler = new JTabbedPane();

    private File sonKonum = new File(System.getProperty("user.dir"));
    private String analizOzeti = "";
    private Path sonYol;

    public AnalizPenceresi() {
        super("Kod Kokusu Dedektörü");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setLayout(new BorderLayout());
        add(ustPanel(), BorderLayout.NORTH);
        add(ortaPanel(), BorderLayout.CENTER);
        add(altPanel(), BorderLayout.SOUTH);
        disaAktarButonu.setEnabled(false);
        htmlButonu.setEnabled(false);
        llmDurumunuGuncelle();
        setSize(1280, 780);
        setLocationRelativeTo(null);
    }

    // ------------------------------------------------------------------ arayuz parcalari

    private JPanel ustPanel() {
        // 1. satir: girdi secimi ve disa aktarma
        JPanel satir1 = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 6));
        satir1.add(klasorButonu);
        satir1.add(dosyaButonu);
        satir1.add(disaAktarButonu);
        satir1.add(htmlButonu);
        satir1.add(llmButonu);
        satir1.add(Box.createHorizontalStrut(12));
        satir1.add(yolEtiketi);
        klasorButonu.addActionListener(e -> sec(JFileChooser.DIRECTORIES_ONLY));
        dosyaButonu.addActionListener(e -> sec(JFileChooser.FILES_ONLY));

        // 2. satir: kural esikleri
        JPanel satir2 = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 6));
        satir2.add(new JLabel("Eşikler:   Karmaşık metot  CC >"));
        satir2.add(ccEsik);
        satir2.add(new JLabel("     Long Parameter List  PARAM ≥"));
        satir2.add(lplEsik);
        satir2.add(new JLabel("     Long Method  INSN ≥"));
        satir2.add(lmEsik);
        for (JSpinner s : new JSpinner[]{ccEsik, lplEsik, lmEsik})
            ((JSpinner.DefaultEditor) s.getEditor()).getTextField().setColumns(5);

        // 3. satir: arama ve filtre
        JPanel satir3 = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 6));
        satir3.add(new JLabel("Ara (sınıf veya metot adı):"));
        satir3.add(arama);
        JButton temizle = new JButton("Temizle");
        temizle.addActionListener(e -> arama.setText(""));
        satir3.add(temizle);
        satir3.add(Box.createHorizontalStrut(12));
        satir3.add(yalnizAdaylar);
        satir3.add(Box.createHorizontalStrut(12));
        satir3.add(new JLabel("İpucu: bir sınıfa çift tıklayınca o sınıfın metotları açılır."));

        ccEsik.addChangeListener(e -> esikleriUygula());
        lplEsik.addChangeListener(e -> esikleriUygula());
        lmEsik.addChangeListener(e -> esikleriUygula());
        yalnizAdaylar.addActionListener(e -> filtreleriUygula());
        arama.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { filtreleriUygula(); }
            public void removeUpdate(DocumentEvent e) { filtreleriUygula(); }
            public void changedUpdate(DocumentEvent e) { filtreleriUygula(); }
        });
        disaAktarButonu.addActionListener(e -> disaAktar());
        htmlButonu.addActionListener(e -> htmlRaporKaydet());
        llmButonu.addActionListener(e -> llmAcikla());
        disaAktarButonu.setToolTipText("Açık sekmedeki tabloyu Excel için ham veri olarak kaydeder");
        htmlButonu.setToolTipText("Her iki tabloyu tarayıcıda açılan renkli, okunaklı bir rapor olarak kaydeder");

        JPanel ust = new JPanel(new GridLayout(3, 1));
        ust.add(satir1);
        ust.add(satir2);
        ust.add(satir3);
        return ust;
    }

    private JComponent ortaPanel() {
        tabloyuHazirla(sinifTablo, sinifSiralayici, satir -> SinifTabloModeli.kokuAdayiSayisi(sinifModel.sinif(satir)) > 0);
        tabloyuHazirla(metotTablo, metotSiralayici, satir -> MetotTabloModeli.kokuluMu(metotModel.metot(satir)));
        genislikleriAyarla(sinifTablo, 560, 80, 80, 80, 80, 110, 100);
        genislikleriAyarla(metotTablo, 300, 160, 260, 50, 55, 55, 55, 270);

        // Bir sinifa cift tiklaninca Metotlar sekmesine gecilir ve yalnizca o sinifin metotlari gosterilir
        sinifTablo.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                int gorunen = sinifTablo.rowAtPoint(e.getPoint());
                if (e.getClickCount() == 2 && gorunen >= 0) {
                    arama.setText(sinifModel.sinif(sinifTablo.convertRowIndexToModel(gorunen)).name);
                    sekmeler.setSelectedIndex(1);
                }
            }
        });

        sekmeler.addTab("Sınıflar", new JScrollPane(sinifTablo));
        sekmeler.addTab("Metotlar", new JScrollPane(metotTablo));
        sekmeler.addChangeListener(e -> { durumuGuncelle(); llmDurumunuGuncelle(); });
        metotTablo.getSelectionModel().addListSelectionListener(e -> llmDurumunuGuncelle());
        return sekmeler;
    }

    private JPanel altPanel() {
        JPanel alt = new JPanel(new BorderLayout(8, 0));
        alt.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
        alt.add(durumEtiketi, BorderLayout.CENTER);
        ilerleme.setIndeterminate(true);
        ilerleme.setVisible(false);
        alt.add(ilerleme, BorderLayout.EAST);
        return alt;
    }

    private void tabloyuHazirla(JTable tablo, TableRowSorter<?> siralayici, IntPredicate kokulu) {
        tablo.setRowSorter(siralayici);
        tablo.setAutoCreateRowSorter(false);
        tablo.setFillsViewportHeight(true);
        tablo.setRowHeight(tablo.getRowHeight() + 4);
        tablo.setAutoResizeMode(JTable.AUTO_RESIZE_SUBSEQUENT_COLUMNS);
        tablo.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        KokuBoyayici boyayici = new KokuBoyayici(tablo, kokulu);
        tablo.setDefaultRenderer(Object.class, boyayici);
        tablo.setDefaultRenderer(String.class, boyayici);
        tablo.setDefaultRenderer(Integer.class, boyayici);
    }

    private static void genislikleriAyarla(JTable tablo, int... genislikler) {
        TableColumnModel sutunlar = tablo.getColumnModel();
        for (int i = 0; i < genislikler.length && i < sutunlar.getColumnCount(); i++)
            sutunlar.getColumn(i).setPreferredWidth(genislikler[i]);
    }

    /** Koku adayi olan satirlari acik kirmiziyla boyar, sayilari saga yaslar. */
    static class KokuBoyayici extends DefaultTableCellRenderer {
        private final JTable tablo;
        private final IntPredicate kokulu;

        KokuBoyayici(JTable tablo, IntPredicate kokulu) { this.tablo = tablo; this.kokulu = kokulu; }

        @Override
        public Component getTableCellRendererComponent(JTable t, Object deger, boolean secili, boolean odak, int satir, int sutun) {
            Component c = super.getTableCellRendererComponent(t, deger, secili, odak, satir, sutun);
            setHorizontalAlignment(deger instanceof Number ? RIGHT : LEFT);
            String metin = deger == null ? "" : deger.toString();
            setToolTipText(metin.isEmpty() || deger instanceof Number ? null : metin); // kesilen uzun degerin tamami
            if (!secili) c.setBackground(kokulu.test(tablo.convertRowIndexToModel(satir)) ? KOKU_RENGI : t.getBackground());
            return c;
        }
    }

    // ------------------------------------------------------------------ analiz

    private void sec(int mod) {
        JFileChooser secici = new JFileChooser(sonKonum);
        secici.setFileSelectionMode(mod);
        if (mod == JFileChooser.DIRECTORIES_ONLY) {
            secici.setDialogTitle("İçinde .class dosyaları bulunan klasörü seçin");
        } else {
            secici.setDialogTitle(".jar paketi veya .class dosyası seçin");
            secici.setFileFilter(new FileNameExtensionFilter(".jar ve .class dosyaları", "jar", "class"));
        }
        if (secici.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        File secilen = secici.getSelectedFile();
        sonKonum = secilen.isDirectory() ? secilen : secilen.getParentFile();
        analizBaslat(secilen.toPath());
    }

    /** Analizi arka planda baslatir; bittiginde sonuclar tablolara yuklenir. */
    void analizBaslat(Path yol) {
        klasorButonu.setEnabled(false);
        dosyaButonu.setEnabled(false);
        disaAktarButonu.setEnabled(false);
        htmlButonu.setEnabled(false);
        ilerleme.setVisible(true);
        yolEtiketi.setText("Analiz ediliyor: " + yol);
        durumEtiketi.setText("Analiz ediliyor...");

        new SwingWorker<Long, Void>() {
            @Override protected Long doInBackground() throws Exception {
                return MetricsAnalyzer.analizEt(yol);
            }

            @Override protected void done() {
                klasorButonu.setEnabled(true);
                dosyaButonu.setEnabled(true);
                ilerleme.setVisible(false);
                try {
                    sonuclariGoster(yol, get());
                } catch (InterruptedException | ExecutionException ex) {
                    Throwable neden = ex.getCause() != null ? ex.getCause() : ex;
                    yolEtiketi.setText("Analiz yapılamadı: " + yol);
                    durumEtiketi.setText(" ");
                    JOptionPane.showMessageDialog(AnalizPenceresi.this, "Analiz yapılamadı:\n" + neden,
                            "Hata", JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
    }

    /** MetricsAnalyzer.analizEt bittikten sonra cagrilir (arayuz is parcaciginda). */
    void sonuclariGoster(Path yol, long sureMs) {
        List<MetricsAnalyzer.ClassMetric> siniflar = new ArrayList<>(MetricsAnalyzer.RESULTS.values());
        sinifModel.yukle(siniflar);
        metotModel.yukle(siniflar);
        int metotSayisi = metotModel.getRowCount();
        analizOzeti = String.format(Locale.ROOT, "%d sınıf  |  %d metot  |  %d okunamayan dosya  |  %d ms",
                siniflar.size(), metotSayisi, MetricsAnalyzer.hataliDosya, sureMs);
        yolEtiketi.setText("Analiz edilen: " + yol);
        sonYol = yol;
        disaAktarButonu.setEnabled(true);
        htmlButonu.setEnabled(true);
        filtreleriUygula();

        if (MetricsAnalyzer.hataliDosya > 0) {
            StringBuilder sb = new StringBuilder(MetricsAnalyzer.hataliDosya + " dosya okunamadı. İlk hatalar:\n\n");
            MetricsAnalyzer.HATALAR.stream().limit(10).forEach(h -> sb.append(h).append('\n'));
            JOptionPane.showMessageDialog(this, sb.toString(), "Okunamayan dosyalar", JOptionPane.WARNING_MESSAGE);
        }
    }

    // ------------------------------------------------------------------ esik, filtre, durum

    void esikleriUygula() {
        MetricsAnalyzer.CC_ESIK = (Integer) ccEsik.getValue();
        MetricsAnalyzer.lplEsik = (Integer) lplEsik.getValue();
        MetricsAnalyzer.lmEsik = (Integer) lmEsik.getValue();
        sinifModel.fireTableDataChanged();   // "Koku adayi" sutunu ve renkler yeniden hesaplanir
        metotModel.fireTableDataChanged();
        filtreleriUygula();
    }

    void filtreleriUygula() {
        String aranan = arama.getText().trim().toLowerCase(Locale.ROOT);
        boolean yalniz = yalnizAdaylar.isSelected();

        sinifSiralayici.setRowFilter(new RowFilter<SinifTabloModeli, Integer>() {
            @Override public boolean include(Entry<? extends SinifTabloModeli, ? extends Integer> e) {
                MetricsAnalyzer.ClassMetric c = sinifModel.sinif(e.getIdentifier());
                if (yalniz && SinifTabloModeli.kokuAdayiSayisi(c) == 0) return false;
                return aranan.isEmpty() || c.name.toLowerCase(Locale.ROOT).contains(aranan);
            }
        });
        metotSiralayici.setRowFilter(new RowFilter<MetotTabloModeli, Integer>() {
            @Override public boolean include(Entry<? extends MetotTabloModeli, ? extends Integer> e) {
                int satir = e.getIdentifier();
                MetricsAnalyzer.MethodMetric m = metotModel.metot(satir);
                if (yalniz && !MetotTabloModeli.kokuluMu(m)) return false;
                if (aranan.isEmpty()) return true;
                return metotModel.sahip(satir).name.toLowerCase(Locale.ROOT).contains(aranan)
                        || m.name.toLowerCase(Locale.ROOT).contains(aranan);
            }
        });
        durumuGuncelle();
    }

    void durumuGuncelle() {
        if (analizOzeti.isEmpty()) return;
        int karmasik = 0, lpl = 0, lm = 0;
        for (MetricsAnalyzer.MethodMetric m : metotModel.tumMetotlar()) {
            if (m.ccYuksek()) karmasik++;
            if (m.lpl()) lpl++;
            if (m.lm()) lm++;
        }
        JTable aktif = aktifTablo();
        durumEtiketi.setText(String.format(Locale.ROOT,
                "%s  |  Koku adayları: Karmaşık metot %d, Long Parameter List %d, Long Method %d  |  Gösterilen: %d / %d satır",
                analizOzeti, karmasik, lpl, lm, aktif.getRowCount(), aktif.getModel().getRowCount()));
    }

    JTable aktifTablo() { return sekmeler.getSelectedIndex() == 1 ? metotTablo : sinifTablo; }

    // ------------------------------------------------------------------ LLM aciklamasi

    /** Metotlar sekmesinde secili olan koku adayinin model satiri; aday secili degilse -1. */
    private int seciliAday() {
        int gorunen = metotTablo.getSelectedRow();
        if (sekmeler.getSelectedIndex() != 1 || gorunen < 0 || gorunen >= metotTablo.getRowCount()) return -1;
        int satir = metotTablo.convertRowIndexToModel(gorunen);
        return MetotTabloModeli.kokuluMu(metotModel.metot(satir)) ? satir : -1;
    }

    private void llmDurumunuGuncelle() {
        boolean aday = seciliAday() >= 0;
        llmButonu.setEnabled(aday);
        llmButonu.setToolTipText(aday ? "Seçili koku adayını dil modeline açıklatır (yalnızca adlar ve ölçütler gönderilir)"
                : "Metotlar sekmesinde pembe bir satır seçin");
    }

    private void llmAcikla() {
        int satir = seciliAday();
        if (satir < 0) return;
        MetricsAnalyzer.ClassMetric c = metotModel.sahip(satir);
        new AciklamaPenceresi(this, c, metotModel.metot(satir), sinifModel.fanoutProj(c)).setVisible(true);
    }

    // ------------------------------------------------------------------ disa aktarma

    private void disaAktar() {
        JTable tablo = aktifTablo();
        String onerilen = tablo == metotTablo ? "metot-metrikleri.csv" : "sinif-metrikleri.csv";
        JFileChooser secici = new JFileChooser(sonKonum);
        secici.setDialogTitle("Görünen tabloyu CSV olarak kaydet");
        secici.setSelectedFile(new File(sonKonum, onerilen));
        if (secici.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        File dosya = secici.getSelectedFile();
        if (!dosya.getName().toLowerCase(Locale.ROOT).endsWith(".csv")) dosya = new File(dosya.getPath() + ".csv");
        if (dosya.exists() && JOptionPane.showConfirmDialog(this, dosya.getName() + " zaten var. Üzerine yazılsın mı?",
                "Dosya var", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
        try {
            int n = TabloDisaAktarici.disaAktar(tablo, dosya);
            JOptionPane.showMessageDialog(this, n + " satır yazıldı:\n" + dosya.getPath(), "Dışa aktarıldı",
                    JOptionPane.INFORMATION_MESSAGE);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Dosya yazılamadı:\n" + ex, "Hata", JOptionPane.ERROR_MESSAGE);
        }
    }

    /**
     * Iki tabloyu da ekranda gorundugu haliyle (filtre ve siralama uygulanmis) tek bir HTML raporuna yazar.
     * Ozet kartlari filtreden bagimsiz olarak analizin tamamini gosterir.
     */
    private void htmlRaporKaydet() {
        JFileChooser secici = new JFileChooser(sonKonum);
        secici.setDialogTitle("HTML raporu kaydet");
        secici.setSelectedFile(new File(sonKonum, "kod-kokusu-raporu.html"));
        if (secici.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        File dosya = secici.getSelectedFile();
        String ad = dosya.getName().toLowerCase(Locale.ROOT);
        if (!ad.endsWith(".html") && !ad.endsWith(".htm")) dosya = new File(dosya.getPath() + ".html");
        if (dosya.exists() && JOptionPane.showConfirmDialog(this, dosya.getName() + " zaten var. Üzerine yazılsın mı?",
                "Dosya var", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;

        List<MetricsAnalyzer.ClassMetric> siniflar = new ArrayList<>();
        for (int r = 0; r < sinifTablo.getRowCount(); r++)
            siniflar.add(sinifModel.sinif(sinifTablo.convertRowIndexToModel(r)));
        List<MetricsAnalyzer.ClassMetric> sahipler = new ArrayList<>();
        List<MetricsAnalyzer.MethodMetric> metotlar = new ArrayList<>();
        for (int r = 0; r < metotTablo.getRowCount(); r++) {
            int satir = metotTablo.convertRowIndexToModel(r);
            sahipler.add(metotModel.sahip(satir));
            metotlar.add(metotModel.metot(satir));
        }
        String not = null;
        if (siniflar.size() < sinifModel.getRowCount() || metotlar.size() < metotModel.getRowCount())
            not = String.format(Locale.ROOT, "Bu rapor arayüzdeki filtreyle oluşturuldu: tablolarda %d / %d sınıf ve %d / %d metot var. "
                    + "Üstteki özet analizin tamamını gösterir.",
                    siniflar.size(), sinifModel.getRowCount(), metotlar.size(), metotModel.getRowCount());

        try {
            HtmlRapor.yaz(dosya, String.valueOf(sonYol), siniflar, sahipler, metotlar, not);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Dosya yazılamadı:\n" + ex, "Hata", JOptionPane.ERROR_MESSAGE);
            return;
        }
        boolean acilabilir = Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE);
        if (!acilabilir) {
            JOptionPane.showMessageDialog(this, "Rapor kaydedildi:\n" + dosya.getPath(), "Rapor kaydedildi",
                    JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        if (JOptionPane.showConfirmDialog(this, "Rapor kaydedildi:\n" + dosya.getPath() + "\n\nTarayıcıda açılsın mı?",
                "Rapor kaydedildi", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
            try {
                Desktop.getDesktop().browse(dosya.toURI());
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Tarayıcı açılamadı:\n" + ex, "Hata", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    // ------------------------------------------------------------------ giris noktasi

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); } catch (Exception ignored) { }
            AnalizPenceresi pencere = new AnalizPenceresi();
            pencere.setVisible(true);
            if (args.length > 0) pencere.analizBaslat(new File(args[0]).toPath());
        });
    }
}
