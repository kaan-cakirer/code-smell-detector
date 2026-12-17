#!/bin/sh
# Deneyi derler ve 8 proje uzerinde calistirir. Ciktilar: final-godclass-literatur/sonuclar/
#   ./final-godclass-literatur/deney/calistir.sh
cd "$(dirname "$0")/../.." || exit 1          # proje koku
[ -d out ] || ./derle.sh || exit 1            # ana arac (MetricsAnalyzer) derli olmali
D=final-godclass-literatur
mkdir -p $D/deney/out $D/sonuclar
javac --release 11 -encoding UTF-8 -cp lib/asm-9.7.jar:out -d $D/deney/out $D/deney/GodClassDeney.java || exit 1
[ -f $D/projeler/xercesImpl-2.7.0.jar ] && [ -d $D/projeler/log4j-1.2.1-kaynak ] || sh $D/deney/indir.sh || exit 1

calistir() {  # $1 = cikti adi, geri kalanlar GodClassDeney argumanlari
  ad=$1; shift
  java -cp lib/asm-9.7.jar:out:$D/deney/out GodClassDeney "$@" -csv $D/sonuclar/$ad.csv > $D/sonuclar/$ad.txt
  head -6 $D/sonuclar/$ad.txt
}

P=$D/projeler
calistir log4j-1.2.1-jar $P/log4j-1.2.1.jar -ad "Log4j 1.2.1, dagitilan jar (lf5 yok)" \
    -ref org.apache.log4j.Category,org.apache.log4j.lf5.viewer.LogBrokerMonitor
calistir log4j-1.2.1   $P/log4j-1.2.1-kaynak -ad "Log4j 1.2.1, tum kaynak derlendi (Moha vd. 2008)" \
    -ref org.apache.log4j.Category,org.apache.log4j.lf5.viewer.LogBrokerMonitor
calistir lucene-1.4.3  $P/lucene-1.4.3.jar  -ad "Lucene 1.4.3 (Moha vd. 2008: 1.4)" \
    -ref org.apache.lucene.index.IndexReader,org.apache.lucene.queryParser.QueryParser
calistir nutch-0.7.1   $P/nutch-0.7.1.jar   -ad "Nutch 0.7.1 (Moha vd. 2008)" \
    -ref org.apache.nutch.ndfs.FSNamesystem,org.apache.nutch.mapReduce.JobTracker
calistir xerces-2.7.0  $P/xercesImpl-2.7.0.jar -ad "Xerces 2.7.0 (DECOR 2010, Vaucher 2009)" -paket org.apache.xerces.
calistir log4j-1.2.17  $P/log4j-1.2.17.jar  -ad "Log4j 1.2.17 (karsilastirma)" \
    -ref org.apache.log4j.Category,org.apache.log4j.lf5.viewer.LogBrokerMonitor
calistir commons-lang  ornekler/buyuk-ornek/commons-lang-classes -ad "Commons Lang (bizim surum, LANDFILL: 3 Blob)"
calistir commons-io    $P/commons-io-2.22.0.jar    -ad "Commons IO 2.22.0 (LANDFILL: 2 Blob)"
calistir commons-codec $P/commons-codec-1.23.0.jar -ad "Commons Codec 1.23.0 (LANDFILL: 1 Blob)"
