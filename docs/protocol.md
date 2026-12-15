# Sensör UDP Protokolü (ICD)

Sensörlerin ölçümlerini sensor-service'e gönderdiği ikili (binary) mesaj formatı.

| | |
|---|---|
| Taşıma | UDP, her datagram tek bir mesaj taşır |
| Bayt sırası | Big-endian (ağ bayt sırası) |
| Protokol sürümü | 2 (geçiş döneminde 1 de kabul edilir, bkz. bölüm 6) |
| Tipler | `uintN` işaretsiz, `intN` işaretli tam sayı; `float64` IEEE 754 çift duyarlıklı |

## 1. Başlık (19 bayt)

Tüm mesaj tiplerinde ortaktır.

| Konum | Alan | Tip | Bayt | Açıklama |
|---|---|---|---|---|
| 0 | `magic` | uint16 | 2 | Sabit `0x5346` ("SF"). Pakete ait olmayan trafiği ayıklamak için. |
| 2 | `version` | uint8 | 1 | Protokol sürümü: `2`. |
| 3 | `messageType` | uint16 | 2 | Mesaj tipi (bkz. bölüm 2). |
| 5 | `payloadLength` | uint16 | 2 | Gövdenin bayt cinsinden uzunluğu. |
| 7 | `sensorId` | uint32 | 4 | Gönderen sensörün kimliği. |
| 11 | `bootCounter` | uint32 | 4 | Sensörün kaçıncı kez başlatıldığı. İlk açılışta `1`'dir, her açılışta bir artar. Sensör bu değeri **kalıcı bellekte** saklar; elektrik kesintisinden sonra da kaldığı yerden devam eder. `0` değeri v1 paketleri için ayrılmıştır, v2 sensörü göndermez. |
| 15 | `sequence` | uint32 | 4 | Sensörün o açılıştaki sıra numarası. Her açılışta `1`'den başlar, her mesajda bir artar. |

`bootCounter` ile `sequence` birlikte, bir mesajı sensör bazında tekil olarak tanımlar: "42 numaralı sensörün 3. açılışındaki 7. mesajı" = `(42, 3, 7)`.

### Sürüm 1 başlığı (15 bayt)

v1'de `bootCounter` alanı yoktur; `sequence` konum 11'dedir ve gövde konum 15'ten başlar. Diğer alanlar aynıdır.

## 2. Mesaj tipleri

| Tip | Ad | Gövde boyutu | Durum |
|---|---|---|---|
| `1` | Ölçüm (Measurement) | 16 bayt | Tanımlı |
| `2` | Heartbeat | | Planlanıyor |

## 3. Ölçüm mesajı gövdesi (tip 1, 16 bayt)

Konumlar v2 başlığına göredir (v1'de 4 bayt önce başlar).

| Konum | Alan | Tip | Bayt | Açıklama |
|---|---|---|---|---|
| 19 | `timestamp` | int64 | 8 | Ölçümün **alındığı** an; Unix epoch'tan bu yana milisaniye (UTC). Paketin gönderildiği ya da alındığı an değildir. |
| 27 | `value` | float64 | 8 | Ölçülen değer. Birim, sensörün kayıtlı tipinden bellidir. `NaN` ve `Infinity` geçerli değerlerdir (bkz. bölüm 5). |

Toplam paket boyutu: **35 bayt** (v1: 31 bayt).

### Örnek (v2)

Sensör 42, 3. açılış, sıra numarası 7, 2026-01-01T00:00:00Z anında 21.5 değeri:

```
53 46 | 02 | 00 01 | 00 10 | 00 00 00 2A | 00 00 00 03 | 00 00 00 07 | 00 00 01 9B 76 DA A8 00 | 40 35 80 00 00 00 00 00
magic  ver  tip     uzunluk  sensorId      bootCounter   sequence      timestamp                 value
```

### Örnek (v1)

Aynı ölçüm, v1 formatında:

```
53 46 | 01 | 00 01 | 00 10 | 00 00 00 2A | 00 00 00 07 | 00 00 01 9B 76 DA A8 00 | 40 35 80 00 00 00 00 00
magic  ver  tip     uzunluk  sensorId      sequence      timestamp                 value
```

## 4. Doğrulama kuralları

Alıcı aşağıdaki durumlarda paketi **reddeder**: paket işlenmez, bir uyarı loglanır, alıcı çalışmaya devam eder. Kurallar bu sırayla uygulanır; başlık uzunluğu `version` alanına bağlı olduğu için önce `magic` ve `version` okunur.

| Kural | Örnek hata mesajı |
|---|---|
| Paket `magic` ve `version` alanlarını okumaya yetmiyor (3 bayttan kısa) | `Packet too short: 2 bytes` |
| `magic` ≠ `0x5346` | `Bad magic: 0x1234 (expected 0x5346)` |
| `version` desteklenmiyor | `Unsupported version: 3 (supported: 1, 2)` |
| Paket, sürümünün başlık uzunluğundan kısa (v2: 19, v1: 15 bayt) | `Packet too short for version 2: 17 bytes (header is 19)` |
| `messageType` tanımsız | `Unknown message type: 7` |
| `payloadLength`, tipin gövde boyutuyla uyuşmuyor | `Payload length mismatch for type 1: 20 (expected 16)` |
| v2 paketinde `bootCounter` = `0` | `Invalid boot counter: 0 (must be at least 1 in version 2)` |
| Başlıktan sonra kalan bayt sayısı ≠ `payloadLength` (eksik ya da fazla bayt) | `Packet size mismatch: 17 payload bytes received (header says 16)` |

## 5. Alıcının davranışı

- **v1 paketleri:** v1 paketi, `bootCounter` = `0` kabul edilerek v2 ile aynı iç modele çevrilir. Böylece alıcının geri kalanı tek bir modelle çalışır ve aynı sensör v1'den v2'ye geçtiğinde eski v1 paketleri yeni v2 paketlerinin önüne geçemez.
- **Sıralama:** Alıcı her sensör için son kabul ettiği `(bootCounter, sequence)` çiftini tutar. Gelen paket şu durumlarda **yenidir** ve kabul edilir:
  - `bootCounter` kayıtlı değerden büyükse (sensör yeniden başlamıştır; `sequence` değerine bakılmaz), ya da
  - `bootCounter` kayıtlı değere eşit ve `sequence` kayıtlı değerden büyükse.

  Diğer tüm paketler (eski, tekrar eden ya da sırası karışmış) atılır.
- **Sessizlik kuralı (yedek mekanizma):** Bir sensörden son **kabul edilen** paketten bu yana **10 saniye** (10 saniye dahil) geçmişse, gelen ilk paket sıralamaya bakılmadan kabul edilir ve kayıtlı değer bu paketin değeriyle değiştirilir. Reddedilen (eski görünen) paketler bu süreyi sıfırlamaz; böylece yeniden başladıktan sonra hiç susmadan paket göndermeye devam eden bir sensör de en geç 10 saniye içinde yeniden kabul edilir. v2 sensörlerinde yeniden başlama `bootCounter` ile algılandığı için bu kural yalnızca iki durumda devreye girer:
  - **v1 sensörleri:** `bootCounter` her zaman `0` olduğundan yeniden başlama başka türlü algılanamaz. Yeniden başlayan bir v1 sensörünün paketleri, sessizlik süresi dolana kadar (en fazla 10 saniye) atılabilir.
  - **Sayacı sıfırlanan v2 sensörleri:** Kalıcı belleği silinen ya da değiştirilen bir sensör `bootCounter` = `1`'den yeniden başlar.

  Sessizlik süresinin hangi saatle ölçüleceği (alıcının saati ya da ölçümün `timestamp` alanı) alıcının uygulamasına bırakılmıştır.
- **`NaN` / `Infinity`:** Alıcı bu değerleri reddetmez. Anlamları (ör. "ölçüm yapılamadı") sensöre özgüdür; alarm ve sunum katmanları bu değerleri ayrıca ele alır.
- **Taşma:** `sequence` (`uint32`) saniyede bir mesajda yaklaşık 136 yılda, `bootCounter` ise ancak 4 milyardan fazla açılıştan sonra başa döner; taşma ele alınmaz.

## 6. Sürüm politikası

- Formatı değiştiren her değişiklik (alan ekleme, çıkarma, boyut değişikliği) `version` değerini artırır.
- Yeni bir mesaj tipi eklemek sürüm değiştirmez; tanımayan alıcılar yeni tipi `Unknown message type` olarak reddeder.
- Sahadaki sensörler aynı anda güncellenemediği için alıcı, geçiş döneminde bir önceki sürümü de kabul eder. Şu an desteklenen sürümler: **1 ve 2**. v1 desteği, sahadaki tüm sensörler v2'ye geçtikten sonra kaldırılacaktır; kaldırıldığında v1 paketleri `Unsupported version` olarak reddedilir.

### Sürüm geçmişi

| Sürüm | Değişiklik |
|---|---|
| 2 | Başlığa `bootCounter` eklendi (başlık 15 → 19 bayt). Yeniden başlama sessizlik süresi yerine `bootCounter` ile algılanır; sessizlik kuralı yedek mekanizma olarak kalır. |
| 1 | İlk sürüm. |
