import org.objectweb.asm.*;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;
import java.util.stream.*;

/**
 * God Class deneyi (final raporu icin, literatur karsilastirmasi).
 *
 * Ana araca (src/) DOKUNMAZ. WMC, NOM, FANOUT ve FANOUT_PROJ degerlerini dogrudan
 * MetricsAnalyzer.analizEt(...) ile alir; boylece sayilar ana aracla birebir aynidir.
 * Ek olarak ayni .class dosyalarini ikinci kez tarayip Lanza-Marinescu God Class
 * kuralinin diger iki olcutunu hesaplar:
 *
 *   ATFD (Access To Foreign Data): sinifin, BASKA siniflarin alanlarina
 *        - dogrudan (GETFIELD / PUTFIELD, static olmayan) ya da
 *        - getter/setter cagrisiyla (getX()/isX(): parametresiz ve deger donduren,
 *          setX(v): tek parametreli ve void)
 *        eristigi FARKLI alan sayisi. Ayni dis sinifin (Dis ve Dis$Ic) alanlari yabanci sayilmaz.
 *        Ust siniflarin (atalarin) alanlari da yabanci sayilmaz: eski javac (Java 1.1-1.3), kalitilan
 *        bir alana erisimde talimata alani TANIMLAYAN ust sinifi yazar (orn. Log4j 1.2.1 jar'inda
 *        "putfield AppenderSkeleton.closed"); yeni javac ise sinifin kendisini yazar. PMD de this/super
 *        uzerinden erisimi saymaz.
 *   TCC  (Tight Class Cohesion): kurucular haric metot ciftlerinden kacinin sinifin
 *        en az bir ortak alanini kullandigi. TCC = ortak alanli cift / tum ciftler (0..1).
 *        Metot sayisi < 2 ise 0 (PMD ile ayni). lambda$m$N govdeleri m metoduna katilir.
 *
 * Kurallar (arayuzler disarida birakilir):
 *   K_WMC : WMC >= 47                                  (yalniz buyukluk/karmasiklik)
 *   K_FAN : WMC >= 47 ve FANOUT_PROJ >= 10             (ATFD ve TCC yerine FANOUT kullanan kural)
 *   K_LM  : WMC >= 47 ve ATFD > 5 ve TCC < 1/3         (Lanza-Marinescu 2006, PMD GodClassRule)
 *   (bilgi) K_LM_P: K_LM ama ATFD yerine ATFD_PROJ (yalnizca analiz edilen projenin siniflarinin alanlari;
 *           JDK getter'lari, orn. Method.getName(), sayilmaz). FANOUT / FANOUT_PROJ ayriminin benzeri.
 *
 * Kullanim:
 *   java -cp lib/asm-9.7.jar:out:final-godclass-literatur/deney/out GodClassDeney <klasor|jar>
 *        [-ad "Log4j 1.2.1"] [-ref sinif1,sinif2,...] [-csv cikti.csv] [-paket on.ek.]
 *   -ref   : makalede adi gecen siniflar; her biri icin degerler ve hangi kurala takildigi yazilir
 *   -paket : yalnizca bu paket onekiyle baslayan siniflari say (orn. org.apache.xerces.)
 */
public class GodClassDeney {

    static final int WMC_COK_YUKSEK = 47;     // Lanza-Marinescu "VERY HIGH" (PMD: WMC_VERY_HIGH)
    static final int ATFD_AZ = 5;             // Lanza-Marinescu "FEW"       (PMD: FEW_ATFD_THRESHOLD)
    static final double TCC_UCTE_BIR = 1.0 / 3.0;
    static final int FANOUT_PROJ_ESIK = 10;

    /** ikinci taramada toplanan bilgiler */
    static class Ek {
        boolean arayuz;
        String ust;                                                 // ust sinif (nokta ile)
        Set<String> yabanciAlanlar = new TreeSet<>();              // ATFD
        Map<String, Set<String>> metotAlanlari = new LinkedHashMap<>(); // TCC icin: metot -> kendi alanlari
        Map<String, Set<String>> lambdaAlanlari = new HashMap<>();      // lambda$m$N -> m'ye katilacak
        // DECOR icin (Moha vd. 2010 Blob kural karti)
        Set<String> alanAdlari = new HashSet<>();   // NAD: sinifin kendi tanimladigi (sentetik olmayan) alanlar
        int nmd;                                    // NMD: tanimlanan metotlar (<clinit>, bridge, sentetik ve lambda haric)
        int kurucuDisi, erisimci;                   // DataClass: kurucu disi metotlardan kaci getter/setter
        List<String> metotAdlari = new ArrayList<>();
        /** Henderson-Sellers LCOM5 = (ort. mu(A) - m) / (1 - m). m: kurucu disi metot, mu(A): A alanini kullanan metot sayisi.
         *  m < 2 ya da alan yoksa tanimsiz: 0 doner (dusuk uyum sayilmaz). */
        double lcom5() {
            int m = metotAlanlari.size(), a = alanAdlari.size();
            if (m < 2 || a == 0) return 0;
            double toplam = 0;
            for (String alan : alanAdlari)
                for (Set<String> s : metotAlanlari.values()) if (s.contains(alan)) toplam++;
            return (toplam / a - m) / (1.0 - m);
        }
        int atfd() { return yabanciAlanlar.size(); }
        double tcc() {
            List<Set<String>> l = new ArrayList<>(metotAlanlari.values());
            int n = l.size();
            if (n < 2) return 0;
            int ortak = 0;
            for (int i = 0; i < n; i++)
                for (int j = i + 1; j < n; j++)
                    if (!Collections.disjoint(l.get(i), l.get(j))) ortak++;
            return ortak / (n * (n - 1) / 2.0);
        }
    }

    static final Map<String, Ek> EK = new TreeMap<>();

    public static void main(String[] args) throws IOException {
        if (args.length == 0) {
            System.err.println("Kullanim: GodClassDeney <klasor|jar> [-ad ad] [-ref s1,s2] [-csv dosya] [-paket onek]");
            System.exit(1);
        }
        String ad = args[0], csv = null, paket = "";
        List<String> ref = new ArrayList<>();
        for (int i = 1; i < args.length - 1; i++) {
            if (args[i].equals("-ad")) ad = args[i + 1];
            if (args[i].equals("-csv")) csv = args[i + 1];
            if (args[i].equals("-paket")) paket = args[i + 1];
            if (args[i].equals("-ref")) ref = Arrays.asList(args[i + 1].split(","));
        }

        Path yol = Paths.get(args[0]);
        MetricsAnalyzer.analizEt(yol);   // WMC, NOM, FANOUT, FANOUT_PROJ: ana aracla ayni hesap
        ikinciTarama(yol);               // ATFD, TCC, arayuz bilgisi

        final String onek = paket;
        Set<String> proje = MetricsAnalyzer.RESULTS.keySet();
        List<Satir> satirlar = new ArrayList<>();
        for (MetricsAnalyzer.ClassMetric c : MetricsAnalyzer.RESULTS.values()) {
            if (!c.name.startsWith(onek)) continue;
            Ek e = EK.getOrDefault(c.name, new Ek());
            Satir s = new Satir();
            s.ad = c.name; s.arayuz = e.arayuz; s.nom = c.methods.size(); s.wmc = c.wmc(); s.maxcc = c.maxCc();
            s.fanout = c.deps.size();
            s.fanoutProj = (int) c.deps.stream().filter(proje::contains).count();
            s.atfd = e.atfd(); s.tcc = e.tcc(); s.tccMetot = e.metotAlanlari.size();
            s.atfdProj = (int) e.yabanciAlanlar.stream()
                    .filter(a -> proje.contains(a.substring(0, a.lastIndexOf('.')))).count();
            s.erisimci = e.erisimci; s.kurucuDisi = e.kurucuDisi;
            s.nmd = e.nmd; s.nad = e.alanAdlari.size(); s.lcom5 = e.lcom5();
            s.kontrolcuKelimeler = kontrolcuKelimeleri(c.name, e.metotAdlari);
            s.kontrolcu = !s.kontrolcuKelimeler.isEmpty();
            // DataClass: (STRUCT: METHOD_ACCESSOR, 90) -> kurucu disi metotlarin >= %90'i getter/setter
            // (hic metodu yok ama alani var: yalnizca veri tasiyan sinif)
            s.veriSinifi = !e.arayuz && (e.kurucuDisi == 0 ? s.nad > 0 : e.erisimci >= 0.9 * e.kurucuDisi);
            satirlar.add(s);
        }
        decorUygula(satirlar, MetricsAnalyzer.RESULTS);
        satirlar.sort(Comparator.comparingInt((Satir s) -> -s.wmc).thenComparing(s -> s.ad));
        List<Satir> siniflar = satirlar.stream().filter(s -> !s.arayuz).collect(Collectors.toList());
        for (int i = 0; i < siniflar.size(); i++) siniflar.get(i).wmcSira = i + 1;

        long ust = satirlar.stream().filter(s -> !s.ad.contains("$")).count();
        long ar = satirlar.stream().filter(s -> s.arayuz).count();
        long kW = siniflar.stream().filter(Satir::kWmc).count();
        long kF = siniflar.stream().filter(Satir::kFan).count();
        long kL = siniflar.stream().filter(Satir::kLm).count();
        long kLP = siniflar.stream().filter(Satir::kLmProj).count();

        System.out.println("=== " + ad + " ===");
        System.out.printf("Analiz edilen: %d .class (ust duzey %d, ic/anonim %d) | arayuz %d | sinif %d | okunamayan %d%n",
                satirlar.size(), ust, satirlar.size() - ust, ar, siniflar.size(), MetricsAnalyzer.hataliDosya);
        System.out.printf("K_WMC (WMC>=47)                        : %3d sinif (%%%.1f)%n", kW, 100.0 * kW / siniflar.size());
        System.out.printf("K_FAN (WMC>=47 ve FANOUT_PROJ>=10)     : %3d sinif (%%%.1f)%n", kF, 100.0 * kF / siniflar.size());
        System.out.printf("K_LM  (WMC>=47 ve ATFD>5 ve TCC<1/3)   : %3d sinif (%%%.1f)%n", kL, 100.0 * kL / siniflar.size());
        System.out.printf("(bilgi) K_LM_P (ATFD yerine ATFD_PROJ) : %3d sinif (%%%.1f)%n", kLP, 100.0 * kLP / siniflar.size());
        long kD = siniflar.stream().filter(x -> x.dBlob).count();
        System.out.printf("DECOR Blob kural karti (Moha vd. 2010)  : %3d sinif (%%%.1f)%n", kD, 100.0 * kD / siniflar.size());

        // Yalnizca ust duzey siniflar (makaleler ic/anonim siniflari ayri saymaz; Olbrich vd. 2009 dosya basina
        // yalnizca adini veren public sinifi olcer)
        List<Satir> ustSiniflar = siniflar.stream().filter(Satir::ustDuzey).collect(Collectors.toList());
        long uL = ustSiniflar.stream().filter(Satir::kLm).count();
        long uD = ustSiniflar.stream().filter(x -> x.dBlob).count();
        System.out.printf("Yalnizca ust duzey siniflar (%d)       : K_LM %d (%%%.1f) | DECOR %d (%%%.1f)%n", ustSiniflar.size(),
                uL, 100.0 * uL / ustSiniflar.size(), uD, 100.0 * uD / ustSiniflar.size());

        System.out.println();
        System.out.println("DECOR Blob kural karti ayrintisi:");
        System.out.printf(Locale.ROOT, "  VERY_HIGH (box-plot ust siniri Q3+1.5*IQR): NMD+NAD > %.1f | LCOM5 > %.3f (bulaniklik %%%d: > %.3f)%n",
                decorBuyukSinir, decorLcomSinir, LCOM_BULANIK, decorLcomSinir * (1 - LCOM_BULANIK / 100.0));
        System.out.printf("  LargeClass %d | LowCohesion %d | ControllerClass %d | MainClass (UNION) %d | DataClass %d | Blob %d%n",
                siniflar.stream().filter(x -> x.dBuyuk).count(), siniflar.stream().filter(x -> x.dUyumsuz).count(),
                siniflar.stream().filter(x -> x.kontrolcu).count(),
                siniflar.stream().filter(x -> x.dBuyuk || x.dUyumsuz || x.kontrolcu).count(),
                siniflar.stream().filter(x -> x.veriSinifi).count(), kD);
        System.out.printf("  (varyant) DataClass sarti olmadan (yalniz MainClass)        : %d sinif%n",
                siniflar.stream().filter(x -> x.dBuyuk || x.dUyumsuz || x.kontrolcu).count());
        System.out.printf("  (varyant) Yalniz LargeClass (NMD+NAD VERY_HIGH)              : %d sinif%n",
                siniflar.stream().filter(x -> x.dBuyuk).count());
        Map<String, Long> kelime = new TreeMap<>();
        for (Satir x : siniflar) if (x.kontrolcu) for (String k : x.kontrolcuKelimeler) kelime.merge(k, 1L, Long::sum);
        System.out.println("  ControllerClass'i tetikleyen kelimeler (sinif sayisi): " + kelime);
        long hem = siniflar.stream().filter(x -> x.dBlob && x.kLm()).count();
        System.out.printf("  DECOR ile K_LM ortak: %d | yalniz DECOR: %d | yalniz K_LM: %d%n", hem, kD - hem, kL - hem);

        if (!ref.isEmpty()) {
            System.out.println();
            System.out.println("Makalede adi gecen siniflar:");
            System.out.println(baslik());
            for (String r : ref) {
                Optional<Satir> s = satirlar.stream().filter(x -> x.ad.equals(r)).findFirst();
                System.out.println(s.isPresent() ? s.get().yaz(siniflar.size()) : String.format("  %-58s BULUNAMADI", r));
            }
            System.out.println();
            System.out.println("Ayni siniflar, DECOR olcutleri:");
            System.out.println(decorBaslik());
            for (String r : ref)
                satirlar.stream().filter(x -> x.ad.equals(r)).findFirst().ifPresent(s -> System.out.println(s.decorYaz()));
        }

        System.out.println();
        System.out.println("K_LM adaylari (Lanza-Marinescu kurali):");
        System.out.println(baslik());
        siniflar.stream().filter(Satir::kLm).forEach(s -> System.out.println(s.yaz(siniflar.size())));

        System.out.println();
        System.out.println("DECOR Blob adaylari (NMD+NAD'a gore ilk 25):");
        System.out.println(decorBaslik());
        siniflar.stream().filter(x -> x.dBlob).sorted(Comparator.comparingInt((Satir x) -> -x.boyut()))
                .limit(25).forEach(s -> System.out.println(s.decorYaz()));

        System.out.println();
        System.out.println("WMC'si en yuksek 15 sinif:");
        System.out.println(baslik());
        siniflar.stream().limit(15).forEach(s -> System.out.println(s.yaz(siniflar.size())));

        if (csv != null) {
            try (PrintWriter w = new PrintWriter(csv, "UTF-8")) {
                w.println("class,interface,nom,wmc,maxcc,fanout,fanout_proj,atfd,atfd_proj,tcc,tcc_methods,wmc_rank,k_wmc,k_fan,k_lm,k_lm_proj,"
                        + "nmd,nad,lcom5,controller,data_class,accessors,non_ctor_methods,ndc,decor_large,decor_lowcoh,decor_blob");
                for (Satir s : satirlar)
                    w.printf(Locale.ROOT, "%s,%b,%d,%d,%d,%d,%d,%d,%d,%.3f,%d,%d,%b,%b,%b,%b,%d,%d,%.3f,%b,%b,%d,%d,%d,%b,%b,%b%n", s.ad, s.arayuz, s.nom, s.wmc,
                            s.maxcc, s.fanout, s.fanoutProj, s.atfd, s.atfdProj, s.tcc, s.tccMetot, s.wmcSira,
                            s.kWmc(), s.kFan(), s.kLm(), s.kLmProj(),
                            s.nmd, s.nad, s.lcom5, s.kontrolcu, s.veriSinifi, s.erisimci, s.kurucuDisi, s.ndc, s.dBuyuk, s.dUyumsuz, s.dBlob);
            }
            System.out.println();
            System.out.println("CSV yazildi: " + csv);
        }
    }

    // ------------------------------------------------------------------ DECOR (Moha vd. 2010) Blob kural karti
    //   RULE_CARD : Blob {
    //     RULE : Blob { ASSOC: associated FROM: mainClass ONE TO: DataClass MANY } ;
    //     RULE : mainClass { UNION LargeClassLowCohesion ControllerClass } ;
    //     RULE : LargeClassLowCohesion { UNION LargeClass LowCohesion } ;
    //     RULE : LargeClass { (METRIC: NMD + NAD, VERY_HIGH, 0) } ;
    //     RULE : LowCohesion { (METRIC: LCOM5, VERY_HIGH, 20) } ;
    //     RULE : ControllerClass { UNION (SEMANTIC: METHODNAME, {Process, Control, Command, Manage, Drive, System}),
    //                                    (SEMANTIC: CLASSNAME,  {Process, Control, Command, Manage, Drive, System}) } ;
    //     RULE : DataClass { (STRUCT: METHOD_ACCESSOR, 90) } ;
    //   };
    // Kaynak: Khomh vd. (EMSE 2012) Listing 1 ve Palomba vd. kitap bolumu Sekil 1 (ikisi de DECOR TSE 2010'a atif yapiyor).
    // VERY_HIGH: DECOR'un tam metnine erisemedik. Box-plot ust siniri (Q3 + 1.5*IQR, proje icindeki siniflara gore)
    // olarak yorumladik; bulaniklik payi (20) esigi %20 asagi ceker. "MANY" veri sinifi: >= 1 olarak alindi.

    static final String[] KONTROLCU = {"process", "control", "command", "manage", "drive", "system"};
    static final int LCOM_BULANIK = 20;
    static double decorBuyukSinir, decorLcomSinir;

    /** sinif adinda ya da metot adlarinda gecen kontrolcu kelimeleri (bos degilse ControllerClass) */
    static Set<String> kontrolcuKelimeleri(String sinif, List<String> metotlar) {
        String basit = sinif.substring(sinif.lastIndexOf('.') + 1);
        basit = basit.substring(basit.lastIndexOf('$') + 1);
        Set<String> bulunan = new TreeSet<>();
        List<String> adlar = new ArrayList<>(metotlar);
        adlar.add(basit);
        for (String ad : adlar) {
            String k = ad.toLowerCase(Locale.ROOT);
            for (String s : KONTROLCU) if (k.contains(s)) bulunan.add(s);
        }
        return bulunan;
    }

    /** box-plot ust siniri: Q3 + 1.5 * (Q3 - Q1) */
    static double ustSinir(double[] v) {
        if (v.length == 0) return Double.MAX_VALUE;
        double[] s = v.clone();
        Arrays.sort(s);
        double q1 = yuzdelik(s, 0.25), q3 = yuzdelik(s, 0.75);
        return q3 + 1.5 * (q3 - q1);
    }

    static double yuzdelik(double[] s, double p) {   // dogrusal ara degerleme
        double i = p * (s.length - 1);
        int a = (int) Math.floor(i), b = (int) Math.ceil(i);
        return s[a] + (i - a) * (s[b] - s[a]);
    }

    static void decorUygula(List<Satir> satirlar, Map<String, MetricsAnalyzer.ClassMetric> sonuc) {
        List<Satir> siniflar = satirlar.stream().filter(s -> !s.arayuz).collect(Collectors.toList());
        decorBuyukSinir = ustSinir(siniflar.stream().mapToDouble(Satir::boyut).toArray());
        decorLcomSinir = ustSinir(siniflar.stream().mapToDouble(s -> s.lcom5).toArray());
        Set<String> veri = satirlar.stream().filter(s -> s.veriSinifi).map(s -> s.ad).collect(Collectors.toSet());
        double lcomEsik = decorLcomSinir * (1 - LCOM_BULANIK / 100.0);
        for (Satir s : siniflar) {
            s.ndc = (int) sonuc.get(s.ad).deps.stream().filter(d -> !d.equals(s.ad) && veri.contains(d)).count();
            s.dBuyuk = s.boyut() > decorBuyukSinir;
            s.dUyumsuz = s.lcom5 > lcomEsik;
            boolean ana = s.dBuyuk || s.dUyumsuz || s.kontrolcu;
            s.dBlob = ana && s.ndc >= 1;
        }
    }

    static String decorBaslik() {
        return String.format("  %-58s %4s %4s %6s %4s %4s %5s %5s  %s", "SINIF", "NMD", "NAD", "LCOM5", "KONT", "NDC", "LARGE", "LOWCH", "DECOR / K_LM");
    }

    static String baslik() {
        return String.format("  %-58s %5s %5s %7s %6s %6s %8s  %s", "SINIF", "NOM", "WMC", "FO_PROJ", "ATFD", "TCC", "WMC sira", "KURAL");
    }

    static class Satir {
        String ad; boolean arayuz; int nom, wmc, maxcc, fanout, fanoutProj, atfd, atfdProj, tccMetot, wmcSira; double tcc;
        // DECOR
        int nmd, nad, ndc, erisimci, kurucuDisi; double lcom5; Set<String> kontrolcuKelimeler = Set.of(); boolean kontrolcu, veriSinifi, dBuyuk, dUyumsuz, dBlob;
        int boyut() { return nmd + nad; }
        boolean ustDuzey() { return !ad.contains("$"); }
        boolean kWmc() { return !arayuz && wmc >= WMC_COK_YUKSEK; }
        boolean kFan() { return kWmc() && fanoutProj >= FANOUT_PROJ_ESIK; }
        boolean kLm()  { return kWmc() && atfd > ATFD_AZ && tcc < TCC_UCTE_BIR; }
        boolean kLmProj() { return kWmc() && atfdProj > ATFD_AZ && tcc < TCC_UCTE_BIR; }
        String decorYaz() {
            return String.format(Locale.ROOT, "  %-58s %4d %4d %6.3f %4s %4d %5s %5s  %s / %s",
                    MetricsAnalyzer.shorten(ad, 58), nmd, nad, lcom5, kontrolcu ? "E" : "-", ndc,
                    dBuyuk ? "E" : "-", dUyumsuz ? "E" : "-", dBlob ? "BLOB" : "-", kLm() ? "K_LM" : "-");
        }
        String yaz(int toplam) {
            String k = (kWmc() ? "K_WMC " : "") + (kFan() ? "K_FAN " : "") + (kLm() ? "K_LM" : "");
            if (arayuz) k = "(arayuz)";
            if (k.isEmpty()) k = "-";
            String sira = arayuz ? "-" : wmcSira + "/" + toplam;
            return String.format(Locale.ROOT, "  %-58s %5d %5d %7d %6d %6.3f %8s  %s",
                    MetricsAnalyzer.shorten(ad, 58), nom, wmc, fanoutProj, atfd, tcc, sira, k.trim());
        }
    }

    // ------------------------------------------------------------------ ikinci tarama

    static void ikinciTarama(Path p) throws IOException {
        EK.clear();
        if (Files.isDirectory(p)) {
            try (Stream<Path> s = Files.walk(p)) {
                for (Path f : s.filter(x -> x.toString().endsWith(".class")).sorted().collect(Collectors.toList()))
                    oku(Files.readAllBytes(f));
            }
        } else if (p.toString().endsWith(".jar")) {
            try (JarFile jar = new JarFile(p.toFile())) {
                for (JarEntry e : Collections.list(jar.entries())) {
                    if (!e.getName().endsWith(".class") || e.getName().contains("module-info")) continue;
                    try (InputStream in = jar.getInputStream(e)) { oku(in.readAllBytes()); }
                }
            }
        } else {
            oku(Files.readAllBytes(p));
        }
        // Atalarin alanlarini ATFD'den cikar (proje icindeki zincir + ilk proje disi ust sinif)
        for (Ek e : EK.values()) {
            Set<String> atalar = new HashSet<>();
            String u = e.ust;
            while (u != null && atalar.add(u)) {
                Ek ue = EK.get(u);
                u = ue == null ? null : ue.ust;
            }
            e.yabanciAlanlar.removeIf(a -> atalar.contains(a.substring(0, a.lastIndexOf('.'))));
        }
    }

    static void oku(byte[] b) {
        try { new ClassReader(b).accept(new EkZiyaretci(), ClassReader.SKIP_FRAMES); }
        catch (Exception e) { /* MetricsAnalyzer zaten hatali dosyayi sayiyor */ }
    }

    /** "a/b/Dis$Ic" -> "a.b.Dis" */
    static String ustDuzey(String dotted) {
        int i = dotted.indexOf('$');
        return i < 0 ? dotted : dotted.substring(0, i);
    }

    static class EkZiyaretci extends ClassVisitor {
        String ad; Ek ek;
        EkZiyaretci() { super(Opcodes.ASM9); }

        @Override
        public void visit(int v, int access, String name, String sig, String sup, String[] itf) {
            ad = name.replace('/', '.');
            ek = new Ek();
            ek.arayuz = (access & Opcodes.ACC_INTERFACE) != 0;
            ek.ust = sup == null ? null : sup.replace('/', '.');
            EK.put(ad, ek);
        }

        boolean yabanci(String owner) {
            if (owner.startsWith("[")) return false;            // dizi metotlari (clone vb.)
            String o = owner.replace('/', '.');
            return !o.equals(ad) && !ustDuzey(o).equals(ustDuzey(ad));
        }

        @Override
        public FieldVisitor visitField(int access, String name, String desc, String sig, Object value) {
            if ((access & Opcodes.ACC_SYNTHETIC) == 0) ek.alanAdlari.add(name);   // this$0 vb. sayilmaz
            return null;
        }

        @Override
        public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] exc) {
            // ana aracla ayni secim: bridge ve (lambda disi) sentetik metotlar atlanir
            if ((access & Opcodes.ACC_BRIDGE) != 0) return null;
            boolean synthetic = (access & Opcodes.ACC_SYNTHETIC) != 0;
            if (synthetic && !name.startsWith("lambda$")) return null;
            if (!synthetic && !name.equals("<clinit>")) {             // DECOR sayimlari (kaynak koddaki metotlar)
                ek.nmd++;
                if (!name.equals("<init>")) {
                    ek.kurucuDisi++;
                    ek.metotAdlari.add(name);
                }
            }
            // DataClass icin erisimci: adi getX/isX/setX olan ya da govdesi yalnizca kendi bir alanini okuyup
            // donduren / yazan metot (2002 kodu "term.text()" gibi get'siz adlar kullaniyor)
            final boolean erisimciAday = !synthetic && !name.startsWith("<");
            final boolean adIleErisimci = erisimciAlani(name, desc) != null;

            final Set<String> alanlar;          // TCC icin bu metodun kullandigi kendi alanlari
            if (name.equals("<init>") || name.equals("<clinit>")) {
                alanlar = null;                 // kurucular TCC'ye girmez (PMD ile ayni)
            } else if (name.startsWith("lambda$")) {
                String[] p = name.split("\\$");  // lambda$metot$0 -> metot
                String sahip = p.length > 1 ? p[1] : name;
                alanlar = ek.lambdaAlanlari.computeIfAbsent(sahip, k -> new HashSet<>());
            } else {
                alanlar = new HashSet<>();
                ek.metotAlanlari.put(name + desc, alanlar);
            }

            return new MethodVisitor(Opcodes.ASM9) {
                int talimat, kendiAlan, cagri;   // yapisal erisimci tespiti icin

                @Override public void visitInsn(int op) { talimat++; }
                @Override public void visitIntInsn(int op, int v) { talimat++; }
                @Override public void visitVarInsn(int op, int v) { talimat++; }
                @Override public void visitTypeInsn(int op, String t) { talimat++; }
                @Override public void visitJumpInsn(int op, Label l) { talimat++; }
                @Override public void visitLdcInsn(Object v) { talimat++; }
                @Override public void visitIincInsn(int v, int i) { talimat++; }
                @Override public void visitTableSwitchInsn(int a, int b, Label d, Label... l) { talimat++; }
                @Override public void visitLookupSwitchInsn(Label d, int[] k, Label[] l) { talimat++; }
                @Override public void visitInvokeDynamicInsn(String n, String d, Handle h, Object... a) { talimat++; cagri++; }

                @Override
                public void visitEnd() {
                    // getter: aload_0, getfield, xreturn (3) | setter: aload_0, xload_1, putfield, return (4)
                    if (erisimciAday && (adIleErisimci || (kendiAlan == 1 && cagri == 0 && talimat <= 4)))
                        ek.erisimci++;
                }

                @Override
                public void visitFieldInsn(int op, String owner, String n, String d) {
                    talimat++;
                    String o = owner.replace('/', '.');
                    if (o.equals(ad)) kendiAlan++;
                    if (o.equals(ad)) {
                        if (alanlar != null) alanlar.add(n);
                    } else if ((op == Opcodes.GETFIELD || op == Opcodes.PUTFIELD) && yabanci(owner)) {
                        ek.yabanciAlanlar.add(o + "." + n);
                    }
                }

                @Override
                public void visitMethodInsn(int op, String owner, String n, String d, boolean itf) {
                    talimat++; cagri++;
                    if (op != Opcodes.INVOKEVIRTUAL && op != Opcodes.INVOKEINTERFACE) return;
                    if (!yabanci(owner)) return;
                    String alan = erisimciAlani(n, d);
                    if (alan != null) ek.yabanciAlanlar.add(owner.replace('/', '.') + "." + alan);
                }
            };
        }

        @Override
        public void visitEnd() {
            // lambda govdelerindeki alan kullanimini ait oldugu metoda kat
            for (Map.Entry<String, Set<String>> e : ek.lambdaAlanlari.entrySet())
                for (Map.Entry<String, Set<String>> m : ek.metotAlanlari.entrySet())
                    if (m.getKey().startsWith(e.getKey() + "(")) m.getValue().addAll(e.getValue());
        }
    }

    /** getX()/isX() (parametresiz, deger donduren) ya da setX(v) (tek parametre, void) ise "x" doner. */
    static String erisimciAlani(String n, String desc) {
        Type t = Type.getMethodType(desc);
        int arg = t.getArgumentTypes().length;
        boolean donus = t.getReturnType().getSort() != Type.VOID;
        String govde = null;
        if (n.startsWith("get") && arg == 0 && donus) govde = n.substring(3);
        else if (n.startsWith("is") && arg == 0 && donus) govde = n.substring(2);
        else if (n.startsWith("set") && arg == 1 && !donus) govde = n.substring(3);
        if (govde == null || govde.isEmpty() || !Character.isUpperCase(govde.charAt(0))) return null;
        return Character.toLowerCase(govde.charAt(0)) + govde.substring(1);
    }
}
