# SkyWars (Spigot 1.21.11)

## Derleme (tek jar)
Gereken: JDK 21 + Maven
    mvn clean package
Çıktı: target/SkyWars-1.0.0.jar  -> sunucudaki plugins/ klasörüne at.

## Kurulum (tek komut)
Sunucuya gir, lobide durup:
    /sw kurulum
Bu komut: lobiyi bulunduğun yere ayarlar, önünde SkyWars NPC'sini oluşturur,
"Aether" ve "Nimbus" arenalarını geçici haritayla hazırlar.
NPC'ye sağ tık veya vur -> arena menüsü. Pusula -> menü, sandık -> kit seçimi.

## Kendi haritanı ekleme
1. Harita dünyasının klasörünü (level.dat + region/) şuraya koy:
   plugins/SkyWars/maps/<harita-adi>/
2. /sw arena create <ad>          (veya mevcut arenayı kullan)
3. /sw arena setmap <ad> <harita-adi>
4. /sw arena edit <ad>            -> harita kopyasına ışınlanırsın (creative)
   - Her kafes noktasında durup: /sw arena setspawn <ad>   (spawn sayısı = max oyuncu)
   - Haritanın ortasında:       /sw arena setcenter <ad>
   - /sw arena set <ad> mid-radius <n>  (bu yarıçap içindeki sandıklar "mid" loot alır)
   - /sw arena set <ad> void-y <y>      (bunun altına düşen ölür)
   - /sw arena save <ad>        -> değişiklikleri maps/ klasörüne kaydeder
Haritadaki tüm sandık/variller otomatik bulunur ve loot ile doldurulur.

## Dosyalar
config.yml (süreler, olaylar), loot.yml (sandık içerikleri), kits.yml (kitler),
arenas.yml, stats.yml, locations.yml (otomatik).

## Komutlar
/sw join|quickjoin|spectate|leave|arenas|stats|top
Admin (skywars.admin): kurulum, setlobby, npc, npcsil, reload, forcestart, forcestop, arena ...

## GitHub ile otomatik derleme
Bu klasörü GitHub'a yükle (push). Actions sekmesi -> "Build SkyWars" -> çalışan işlemin içinde
"Artifacts" altındaki **SkyWars-jar** dosyasını indir. İçinden SkyWars-1.0.0.jar çıkar.
Derleme hatası olursa Actions'taki kırmızı adıma tıklayıp hata satırlarını kopyala.
