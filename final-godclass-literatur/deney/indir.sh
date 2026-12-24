#!/bin/sh
# Makalelerde kullanilan proje surumlerini indirir -> final-godclass-literatur/projeler/
# Hepsi Apache'nin resmi arsivinden veya Maven Central'dan. Indirilen jar'lar sadece
# ASM ile OKUNUR, calistirilmaz. projeler/ klasoru git'e eklenmez (.gitignore).
mkdir -p "$(dirname "$0")/../projeler" && cd "$(dirname "$0")/../projeler" || exit 1
set -e

ARSIV=https://archive.apache.org/dist
MAVEN=https://repo1.maven.org/maven2

indir() { [ -f "$2" ] || { echo "indiriliyor: $2"; curl -sSfL -o "$2" "$1"; }; }

# Moha vd. 2008 (ICFCA): Log4j 1.2.1, Lucene 1.4, Nutch 0.7.1
if [ ! -f log4j-1.2.1.jar ] || [ ! -d log4j-1.2.1-kaynak ]; then
  indir $ARSIV/logging/log4j/1.2.1/jakarta-log4j-1.2.1.tar.gz log4j-1.2.1.tar.gz
  tar xzf log4j-1.2.1.tar.gz jakarta-log4j-1.2.1/dist/lib/log4j-1.2.1.jar jakarta-log4j-1.2.1/src/java
  mv jakarta-log4j-1.2.1/dist/lib/log4j-1.2.1.jar .
  # Dagitilan jar yalnizca cekirdegi iceriyor (lf5/LogBrokerMonitor YOK). Moha vd. kaynak agacinin
  # tamamini (189 sinif + 14 arayuz) olcmus. Ayni populasyona yaklasmak icin kaynagi derliyoruz:
  #  - 2002 kodu 'enum'u degisken adi olarak kullaniyor (Java 5'ten beri anahtar kelime) -> 'enum_'
  #    (yalnizca yerel degisken adi degisir, hicbir metrigi etkilemez)
  #  - JMS / JavaMail / JDMK isteyen 6 dosya derlenemez -> disarida (172/178 dosya derlenir)
  K=jakarta-log4j-1.2.1/src/java
  grep -rlw enum $K | xargs sed -i.bak -E 's/([^A-Za-z0-9_.])enum([^A-Za-z0-9_])/\1enum_\2/g'
  find $K -name '*.java' | grep -v -E 'net/SMTPAppender|net/JMSSink|net/JMSAppender|or/jms/MessageRenderer|jmx/Agent\.java|jmx/T\.java' > dosyalar.txt
  rm -rf log4j-1.2.1-kaynak && mkdir log4j-1.2.1-kaynak
  javac --release 8 -nowarn -g -encoding ISO-8859-1 -d log4j-1.2.1-kaynak @dosyalar.txt
  rm -rf jakarta-log4j-1.2.1 log4j-1.2.1.tar.gz dosyalar.txt
fi
indir $MAVEN/lucene/lucene/1.4.3/lucene-1.4.3.jar lucene-1.4.3.jar     # 1.4 serisinin arsivdeki tek jar'i
if [ ! -f nutch-0.7.1.jar ]; then
  indir $ARSIV/lucene/nutch/nutch-0.7.1.tar.gz nutch-0.7.1.tar.gz
  tar xzf nutch-0.7.1.tar.gz nutch-0.7.1/nutch-0.7.1.jar
  mv nutch-0.7.1/nutch-0.7.1.jar . && rm -rf nutch-0.7.1 nutch-0.7.1.tar.gz
fi

# Moha vd. 2010 (DECOR, TSE) ve Vaucher vd. 2009 (WCRE): Xerces 2.7.0
if [ ! -f xercesImpl-2.7.0.jar ]; then
  indir $ARSIV/xml/xerces-j/binaries/Xerces-J-bin.2.7.0.tar.gz xerces-2.7.0.tar.gz
  tar xzf xerces-2.7.0.tar.gz xerces-2_7_0/xercesImpl.jar
  mv xerces-2_7_0/xercesImpl.jar xercesImpl-2.7.0.jar && rm -rf xerces-2_7_0 xerces-2.7.0.tar.gz
fi

# Karsilastirma: Log4j'nin son 1.x surumu (Moha'nin siniflari 15 yil sonra ne durumda?)
indir $MAVEN/log4j/log4j/1.2.17/log4j-1.2.17.jar log4j-1.2.17.jar

# Palomba vd. 2015 (LANDFILL): Commons IO ve Codec (makaledeki git snapshot'lari yerine guncel surum)
indir $MAVEN/commons-io/commons-io/2.22.0/commons-io-2.22.0.jar commons-io-2.22.0.jar
indir $MAVEN/commons-codec/commons-codec/1.23.0/commons-codec-1.23.0.jar commons-codec-1.23.0.jar

ls -la
