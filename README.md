# Sensör Platformu

Spring Boot ve React öğrenmek amacıyla sıfırdan geliştirdiğim bir sensör yönetim uygulaması.
Sensörler arayüzden eklenir, listelenir, pasifleştirilir ve silinir. Sensörlerin UDP ile gönderdiği ölçümler alınır; her sensörün son değeri ve çevrimiçi durumu arayüzde gösterilir. Ölçümler Kafka üzerinden ayrı bir alarm servisine de akar; alarm servisi eşik aşımlarında alarm olayları üretir. Proje adım adım genişlemeye devam ediyor (bkz. [Yol haritası](#yol-haritası)).

## Teknolojiler

| Katman | Kullanılanlar |
|---|---|
| Backend | Java 21, Spring Boot 4, Spring Data JPA (Hibernate), Bean Validation, Spring Boot Actuator, Netty (UDP) |
| Veritabanı | PostgreSQL 16 (servis başına ayrı veritabanı), Flyway, Redis 7 (son durum) |
| Mesajlaşma | Apache Kafka 4 (KRaft), Spring Kafka |
| Test | JUnit 5, Mockito, Testcontainers, MockMvc |
| Frontend | React 19, TypeScript, Vite, MUI |
| Altyapı | Docker (multi-stage build), Docker Compose |

## Proje yapısı

```
├─ docker-compose.yml   PostgreSQL + Redis + Kafka + sensor-service + alarm-service
├─ simulator/           UDP sensör simülatörü (tek dosya, bağımlılıksız)
├─ docs/protocol.md     Sensör UDP protokolü (ICD)
├─ docs/events.md       Alarm olayları sözleşmesi (Kafka)
├─ docker/postgres-init/ İlk kurulumda veritabanlarını oluşturan SQL
├─ sensor.http          Elle API testleri (VS Code REST Client)
├─ sensor-service/      Spring Boot REST API + UDP veri alımı
├─ alarm-service/       Kafka'dan ölçüm okuyup alarm üreten servis
└─ frontend/            React + TypeScript arayüz
```

## Çalıştırma

**Seçenek A: Backend Docker'da** (gereksinimler: Docker, Node.js)

```bash
# 1) Altyapı + backend  →  sensor-service http://localhost:8080, alarm-service http://localhost:8081
docker compose up -d --build

# 2) Frontend →  http://localhost:5173
cd frontend
npm install
npm run dev
```

Veritabanları (`sensordb`, `alarmdb`), PostgreSQL ilk kez boş bir volume ile başladığında `docker/postgres-init/` altındaki script ile oluşturulur. Bu script'ten önce oluşturulmuş bir `pgdata` volume'unda `alarmdb` bir kez elle oluşturulmalıdır:

```bash
docker compose exec postgres psql -U sensor -d sensordb -c "CREATE DATABASE alarmdb"
```

**Seçenek B: Backend yerelde** (geliştirme için; gereksinimler: JDK 21, Maven, Node.js, Docker)

```bash
# 1) Sadece altyapı (Docker'daki servisler çalışıyorsa önce: docker compose stop sensor-service alarm-service)
docker compose up -d postgres redis kafka

# 2) Sensör servisi  →  http://localhost:8080
cd sensor-service
mvn spring-boot:run

# 3) Alarm servisi (ayrı terminalde)  →  http://localhost:8081
cd alarm-service
mvn spring-boot:run

# 4) Frontend: Seçenek A'daki gibi
```

Yerelde çalışan servisler Kafka'ya `localhost:9094` (dış listener), Docker'daki servisler `kafka:9092` (iç listener) üzerinden bağlanır.

Alarm olayları `sensor-alarms` topic'ine yazılır (sözleşme: [docs/events.md](docs/events.md)). Topic'i izlemek için:

```bash
docker compose exec kafka /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server localhost:9092 --topic sensor-alarms --property print.key=true
```

Sensör verisi göndermek için (repo kökünden, PowerShell):

```powershell
java simulator/SensorSimulator.java --sensors ((Invoke-RestMethod http://localhost:8080/api/sensors).id -join ",")
```

Simülatör kayıp, tekrar, sıra karışması, bozuk paket ve yeniden başlama senaryolarını da üretebilir; seçenekler dosyanın başında açıklanmıştır. Varsayılan olarak protokol sürüm 2 paketleri gönderir (`--protocol-version 1` ile eski formatta). Gerçek bir cihazın kalıcı belleği gibi, her sensörün açılış sayacını (`bootCounter`) çalıştırıldığı klasördeki `boot-counters.properties` dosyasında tutar; simülatörü hep aynı klasörden çalıştırın.

Testler (Docker açık olmalı; testler kendi konteynerlerini başlatır: sensor-service için PostgreSQL, Redis ve Kafka, alarm-service için Kafka):

```bash
cd sensor-service
mvn test

cd ../alarm-service
mvn test
```

## API

| Metot | Adres | Açıklama | Hata durumları |
|---|---|---|---|
| `POST` | `/api/sensors` | Sensör oluşturur, `201` ve `Location` başlığı döner | `400` geçersiz girdi, `409` mükerrer isim |
| `GET` | `/api/sensors` | Tüm sensörleri listeler | |
| `GET` | `/api/sensors/{id}` | Tek sensörü getirir | `404` |
| `POST` | `/api/sensors/{id}/deactivate` | Sensörü pasifleştirir | `404`, `409` zaten pasif veya eşzamanlı değişiklik |
| `DELETE` | `/api/sensors/{id}` | Sensörü siler, `204` döner (gövdesiz) | `404` |
| `GET` | `/api/sensors/{id}/latest` | Son ölçüm (`bootCounter`, `sequence`, `timestamp`, `value`). Sensör 10 saniyedir veri göndermiyorsa `204` | `404` |

Hata cevapları RFC 9457 `ProblemDetail` formatındadır. Doğrulama hatalarında `errors` alanı, hangi alanın neden reddedildiğini listeler.

## Sensör verisi (UDP)

Sensörler ölçümlerini **UDP 9876** portuna ikili paketler olarak gönderir: protokol sürüm 2'de 35 bayt. Geçiş dönemi için sürüm 1 paketleri (31 bayt) de kabul edilir. Paket formatı, doğrulama kuralları ve örnek paketler [docs/protocol.md](docs/protocol.md) dosyasındadır.

Elle bir paket (sürüm 2: sensör 42, 3. açılış, sıra numarası 7) göndermek için (PowerShell):

```powershell
$udp = New-Object System.Net.Sockets.UdpClient
$p = [byte[]](0x53,0x46,0x02,0x00,0x01,0x00,0x10,0x00,0x00,0x00,0x2A,0x00,0x00,0x00,0x03,0x00,0x00,0x00,0x07,0x00,0x00,0x01,0x9B,0x76,0xDA,0xA8,0x00,0x40,0x35,0x80,0x00,0x00,0x00,0x00,0x00)
$udp.Send($p, $p.Length, "localhost", 9876)
```

## Öne çıkan tasarım kararları

- **Mükerrer isim iki katmanda kontrol ediliyor.** Servisteki kontrol kullanıcıya anlaşılır bir hata verir; asıl garanti veritabanındaki `UNIQUE` kısıtıdır. Eşzamanlı iki istek servis kontrolünü birlikte geçerse, veritabanı hatası da aynı `409` cevabına çevrilir.
- **İyimser kilitleme (`@Version`).** Aynı kaydın eşzamanlı güncellenmesinde son yazanın öncekinin üzerine sessizce yazması (lost update) engellenir. Bu davranış ayrı bir testle doğrulanır.
- **Value object.** Konum, kendi geçerliliğini garanti eden değişmez bir `GeoLocation` record'u olarak modellenir. Aralık kontrolü hem API girişinde (kullanıcıya alan bazında hata) hem de modelde (her yoldan gelen veri için garanti) yapılır.
- **Davranışı olan entity.** Durum değişiklikleri setter yerine `deactivate()` gibi kuralı kendi içinde taşıyan metotlarla yapılır.
- **Entity yerine DTO.** API sözleşmesi veritabanı yapısından ayrıdır; istemci sadece izin verilen alanları gönderebilir.
- **İç hata ayrıntıları sızdırılmaz.** Veritabanı ve Hibernate istisnalarının mesajları istemciye gönderilmez; ayrıntı log'a yazılır.
- **Gerçek veritabanıyla test.** Entegrasyon testleri Testcontainers ile her çalıştırmada boş bir PostgreSQL üzerinde çalışır; Flyway migration'ları da bu sırada doğrulanmış olur.
- **Doğrulama istemcide ve sunucuda.** Form, hatalı girdiyi istek atmadan yakalar; asıl kural sunucudadır. Sunucunun döndüğü alan hataları formda ilgili alanın altında, diğer hatalar (ör. `409`) formun üstünde gösterilir. İstek sürerken gönder butonu kilitlenir.
- **Yapılandırma ortam değişkeniyle.** Aynı Docker imajı her ortamda çalışır; veritabanı adresi imaja gömülmez, `SPRING_DATASOURCE_URL` ile dışarıdan verilir. Backend, PostgreSQL'in healthcheck'i geçmesini bekleyerek başlar. Konteyner root olmayan bir kullanıcıyla çalışır; uygulama kendi jar dosyasını değiştiremez.
- **Protokol çözümü ağ katmanından ayrı.** `PacketCodec` başlığı doğrular ve mesaj tipine göre ilgili çözücüyü seçer; Netty'ye bağımlı değildir ve ağ olmadan birim testiyle doğrulanır. Yeni bir mesaj tipi, yalnızca yeni bir `PayloadDecoder` bileşeni yazılarak eklenir. Bozuk paketler loglanıp atılır, sunucu çalışmaya devam eder.
- **Sıra kontrolü ve yazma tek adımda.** Son ölçüm Redis'te sensör başına bir hash olarak tutulur. `(bootCounter, sequence)` karşılaştırması, yazma ve TTL bir Lua script'iyle Redis içinde atomik olarak yapılır; böylece eski, tekrar eden ya da sırası karışmış paketler, birden fazla servis örneğinde bile güncel değerin üzerine yazamaz. Yeniden başlayan bir sensör, açılış sayacı arttığı için beklemeden kabul edilir. 10 saniyelik TTL "sessiz sensör" durumunu belirler ve sayaç taşımayan sürüm 1 sensörleri için yeniden başlamayı kabul eden yedek mekanizma olarak kalır.
- **Protokol sürümlemesi.** Sahadaki sensörler aynı anda güncellenemeyeceği için alıcı iki sürümü birlikte kabul eder. Sürüm 1 paketi çözülürken `bootCounter = 0` atanarak sürüm 2 ile aynı iç modele çevrilir (upcasting); uygulamanın geri kalanı tek bir modelle çalışır. Sürüm 2 sayaçları 1'den başladığı için aynı sensörün eski sürüm 1 paketleri yeni paketlerin önüne geçemez. Her iki sürüm de ICD'deki örnek paketlere karşı test edilir.
- **Ölçümler Kafka üzerinden dağıtılır.** UDP'den gelen ölçüm çözüldükten sonra `sensor-measurements` topic'ine yazılır; Redis'e son değeri yazma işi bu topic'i okuyan bir tüketiciye taşındığı için ağ thread'i Redis'i beklemez. Mesaj anahtarı `sensorId` olduğundan bir sensörün ölçümleri her zaman aynı partition'a düşer ve sırası korunur. Çözülemeyen mesajlar (poison pill) birkaç denemeden sonra, onları okuyamayan servise ait bir dead letter topic'e olduğu gibi aktarılır (sensör servisi: `sensor-measurements-dlt`, alarm servisi: `sensor-measurements-alarm-service-dlt`); tüketici takılıp kalmaz ve her servis kendi hatalı mesajlarını ayrı görür. Topic'ler otomatik oluşturulmaz, kodda tanımlanır.
- **Alarm olayları sözleşmeyle yayınlanır.** Alarm servisi domain olaylarını doğrudan serileştirmez; sınırda sözleşmedeki ([docs/events.md](docs/events.md)) mesajlara çevirir, böylece domain'deki bir isim değişikliği sözleşmeyi sessizce değiştiremez. Her olayın kimliği, ona yol açan ölçümden deterministik olarak üretilir (`sensorId-bootCounter-sequence-type`); aynı ölçüm yeniden işlendiğinde aynı kimlik oluşur ve tüketiciler tekrarları ayıklayabilir. Anahtar `sensorId` olduğundan bir sensörün olayları sırasıyla okunur.
- **Alarm durumu ve olaylar tek transaction'da (transactional outbox).** Alarm durumu PostgreSQL'de (`alarmdb`) tutulur; servis yeniden başlasa da açık alarmlar unutulmaz. Olay Kafka'ya doğrudan gönderilmez: durum güncellemesiyle aynı transaction'da bir `outbox` tablosuna yazılır, ayrı bir zamanlanmış görev (`OutboxRelay`) bu satırları sırayla Kafka'ya taşır. Böylece "durum kaydedildi ama olay kayboldu" ya da "olay yayınlandı ama durum kaydedilmedi" durumları oluşamaz. Kafka'dan yeniden teslim edilen bir ölçüm, kalıcı durum sayesinde eski sayılır ve yeni olay üretmez. Yayıncı, mevcut bir transaction olmadan çağrılırsa hata verir (`Propagation.MANDATORY`).
- **Alarm servisi ayrı bir bounded context.** Alarm servisi, sensör servisinin sınıflarını kullanmaz; yalnızca Kafka'daki mesaj sözleşmesini bilir. Gelen mesaj sınırda kendi `Reading` modeline çevrilir (anti-corruption layer). Alarm kuralları framework'ten bağımsız bir domain sınıfında (`SensorAlarmState`) yaşar ve birim testleriyle (TDD) geliştirildi; Kafka, depolama ve yayın işleri port/adapter ayrımıyla domain'in dışında tutulur. Alarm yalnızca durum değiştiğinde olay üretir (`AlarmRaised`, `AlarmCleared`); tekrar eden ve sırası karışmış ölçümler, sensör servisindeki kuralla aynı şekilde `(bootCounter, sequence)` karşılaştırmasıyla elenir.
- **Histerezis ile alarm dalgalanması önlenir.** Değer eşiğin hemen çevresinde gezinirken alarmın sürekli açılıp kapanmaması (flapping) için alarm, eşik aşıldığında açılır ama ancak değer histerezis bandının dışına çıktığında kapanır (ör. üst eşik 50, histerezis 1 ise alarm 49'un altında kapanır). Histerezis eşikle birlikte tek bir değer nesnesinde (`Threshold`) tutulur ve bant genişliğinin yarısından küçük olmak zorundadır; sınır değerleri testlerle sabitlenmiştir.
- **Sessizlik kuralı olay zamanıyla ölçülür.** ICD'deki yedek kural ("son kabul edilen ölçümden 10 saniye sonra sıralamaya bakılmadan kabul edilir"), alarm servisinde ölçümlerin kendi zaman damgalarına göre uygulanır. Böylece servis kapalıyken biriken mesajlar sonradan hızla işlenirken kural yanlış tetiklenmez ve testler saat taklidine gerek duymaz. Sınır değeri (tam 10 saniye) testle sabitlenmiştir.
- **Simülatör sunucudan bağımsız.** Simülatör, sunucunun kodunu kullanmadan yalnızca ICD'ye göre yazılmıştır ve ICD'deki örnek pakete karşı kendini doğrular. Bu sayede iki tarafta aynı yanlış anlama birbirini gizleyemez.
- **CORS yerine proxy.** Geliştirmede arayüz, istekleri Vite proxy üzerinden backend'e iletir; arayüz kodunda backend adresi yer almaz.

## Bilinen sınırlar

- **UDP ile gelen `sensorId` doğrulanmıyor.** Veritabanında olmayan ya da pasif bir sensörün verisi de kabul ediliyor.
- **Arayüz son değeri 2 saniyede bir sorgulayarak (polling) alıyor.** WebSocket aşamasında sunucudan itme (push) yöntemine geçilecek.
- **Outbox taşıyıcısı tek örnek için tasarlandı.** Birden fazla alarm-service örneği aynı anda çalışırsa taşıyıcılar aynı satırları birlikte gönderebilir; tekrarlar `eventId` ile ayıklanabilir ama bir sensörün olaylarının sırası bozulabilir.
- **Gönderilemeyen bir olay bütün olayları bekletir.** Sıra korunsun diye taşıyıcı ilk hatada durur. Kafka'ya ulaşılamadığında doğru davranış budur; tek bir olay kalıcı olarak gönderilemezse ise bütün sensörlerin olayları durur. Yalnızca o sensörü bekletmek ya da olayı birkaç denemeden sonra ayrı bir duruma almak ileride eklenebilir.
- **Outbox tablosu temizlenmiyor.** Yayınlanan satırlar `published_at` ile işaretlenip tabloda kalır; eski satırları silen bir görev yok.
- **İki servis aynı PostgreSQL sunucusunu ve kullanıcısını paylaşıyor.** Veriler ayrı veritabanlarında, ama sunucu ortak bir hata noktası; her servisin yalnızca kendi veritabanına erişebilen ayrı bir kullanıcısı da yok.
- **Eşik sabit.** Tüm sensörler için tek bir eşik (0–50, histerezis 1) kodda tanımlı; sensör tipine göre eşik henüz yok.
- **Sessizlik iki serviste farklı saatle ölçülüyor.** Sensör servisi sessizliği Redis TTL'iyle (alıcının saatiyle), alarm servisi ölçümlerin zaman damgasıyla ölçer. Bu fark yalnızca sessizlik kuralının devreye girdiği yedek durumlarda (sürüm 1 sensörleri, açılış sayacı sıfırlanmış sensörler) önemlidir: Kafka'daki birikmiş mesajlar sonradan işlenirken iki servis böyle bir sensör hakkında farklı karar verebilir.
- **Yedek durumlarda sensör saatine güveniliyor.** Sürüm 2 sensörlerinde yeniden başlama açılış sayacıyla algılanır. Ancak sürüm 1 sensörlerinde ya da açılış sayacı sıfırlanmış sensörlerde alarm servisi yeniden başlamayı sessizlik kuralıyla, yani ölçümlerin zaman damgasıyla algılar; böyle bir sensörün saati geri giderse sensörün ölçümleri, sıra numarası eski değeri geçene kadar atılır.

## Yol haritası

- [x] Sensör CRUD, doğrulama, hata yönetimi
- [x] Birim ve entegrasyon testleri
- [x] React arayüzü: listeleme ve pasifleştirme
- [x] Sensör ekleme formu
- [x] Servisin Docker imajı
- [x] Sensörlerden UDP ile veri alımı (Netty), son durum için Redis
- [x] Kafka ile ölçüm yayını, hatalı mesajlar için dead letter topic
- [x] Alarm servisi: eşik kuralları, tekrar/sıra/yeniden başlama kontrolü
- [x] Alarmlarda histerezis
- [x] Sensör protokolü sürüm 2: açılış sayacı, eski sürümle uyumluluk
- [x] Alarm olaylarının Kafka'ya yayını
- [x] Kalıcı alarm durumu, transactional outbox
- [ ] WebSocket ile canlı izleme ekranı
- [ ] Elasticsearch ile sensör olaylarında arama
- [ ] CI (GitHub Actions), SonarQube ile kod kalitesi analizi
- [ ] Kubernetes manifestleri
