# Chunk Yardımcı (Fabric 1.21.1)

Chunky benzeri chunk üretimini komutla yavaş (arka planda) veya tam güçte yapar.
Üretilen chunklar dünyanın normal `region` klasörüne yazılır (Chunky ile aynı yer);
ilerleme dünya klasöründeki `chunkyardimci.properties` dosyasında tutulur.

## Derleme
GitHub'a yükle, Actions > build çalışınca "chunk-yardimci" çıktısından `.jar` dosyasını indir
ve `mods` klasörüne at (Fabric API gerekir). `gradlew` bu pakette kendi Gradle'ını indirir.

## Komutlar (op / hile yetkisi gerekir)
- `/cy baslat <yaricap>`: bulunduğun yerden, yarıçap CHUNK cinsinden (300 = ~4800 blok). İsteğe bağlı: `/cy baslat <yaricap> <x> <z>`
- `/cy yavas`, `/cy normal`, `/cy tam`, `/cy hizlandir`: hız modu (başlatınca varsayılan: yavas)
- `/cy dur`, `/cy devam`, `/cy iptal`
- `/cy durum`: "121 chunk indirildi. Devam ediyor." + hedef, mod, hız, kalan süre
- `/cy uyari ac|kapat`: üretilmiş alanın sınırına 300 / 200 / 100 blok kala uyarı, sınır dışında uyarı

## Notlar
- Daha önce üretilmiş (diskte "full" durumunda) chunklar tekrar üretilmez, hızla atlanır.
- Chunky ile aynı anda çalıştırma.
- Tek kişilik, LAN açık olmayan dünyada ESC menüsü oyunu (ve üretimi) durdurur.
