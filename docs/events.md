# Alarm Olayları (Kafka sözleşmesi)

alarm-service'in ürettiği alarm olaylarının formatı. Bu olayları tüketen her servis yalnızca bu sözleşmeye dayanır; alarm-service'in sınıflarını kullanmaz.

| | |
|---|---|
| Topic | `sensor-alarms` (3 partition) |
| Üretici | alarm-service |
| Anahtar | `sensorId`, metin olarak (ör. `"27"`) |
| Değer | JSON (UTF-8), tip header'ı yok |
| Şema sürümü | 1 |
| Teslim garantisi | En az bir kez (at-least-once) |

## 1. Olay tipleri

Her iki tip de aynı topic'e yazılır; tüketici olayın tipini `type` alanından anlar. Ayrı topic'ler kullanılmaz, çünkü Kafka topic'ler arasında sıra garantisi vermez.

| `type` | Anlamı |
|---|---|
| `ALARM_RAISED` | Sensör için bir alarm durumu başladı. |
| `ALARM_CLEARED` | Sensörün o anki alarm durumu sona erdi. |

## 2. Ortak alanlar

| Alan | Tip | Açıklama |
|---|---|---|
| `schemaVersion` | sayı | Şema sürümü. Şu an `1`. |
| `eventId` | metin | Olayın tekil ve deterministik kimliği (bkz. bölüm 4). |
| `type` | metin | `ALARM_RAISED` ya da `ALARM_CLEARED`. |
| `sensorId` | sayı | Sensörün kimliği. |
| `bootCounter` | sayı | Olaya yol açan ölçümün açılış sayacı (sürüm 1 sensörlerinde `0`). |
| `sequence` | sayı | Olaya yol açan ölçümün sıra numarası. |
| `occurredAt` | metin | Olaya yol açan ölçümün **alındığı** an; ISO-8601, UTC (ör. `2026-01-01T00:00:00Z`). Olayın üretildiği ya da yayınlandığı an değildir; böylece aynı ölçüm yeniden işlendiğinde olay aynı zamanı taşır. |

`bootCounter` ve `sequence` ile her alarm, ona yol açan ölçüme kadar izlenebilir: `(sensorId, bootCounter, sequence)` ölçümün protokoldeki kimliğidir (bkz. [protocol.md](protocol.md)).

## 3. Tipe özel alanlar

### `ALARM_RAISED`

| Alan | Tip | Açıklama |
|---|---|---|
| `condition` | metin | `HIGH` (üst eşik aşıldı), `LOW` (alt eşiğin altına inildi) ya da `INVALID` (ölçüm `NaN` / `Infinity`). |
| `value` | sayı ya da `null` | Alarmı başlatan ölçüm değeri. JSON `NaN` ve `Infinity` değerlerini taşıyamadığı için `INVALID` alarmlarında `null`'dır. |

### `ALARM_CLEARED`

| Alan | Tip | Açıklama |
|---|---|---|
| `previousCondition` | metin | Sona eren alarm durumu: `HIGH`, `LOW` ya da `INVALID`. |

### Örnekler

```json
{
  "schemaVersion": 1,
  "eventId": "27-55-10-ALARM_RAISED",
  "type": "ALARM_RAISED",
  "sensorId": 27,
  "bootCounter": 55,
  "sequence": 10,
  "occurredAt": "2026-12-15T18:05:10.057Z",
  "condition": "HIGH",
  "value": 50.7
}
```

```json
{
  "schemaVersion": 1,
  "eventId": "27-55-14-ALARM_CLEARED",
  "type": "ALARM_CLEARED",
  "sensorId": 27,
  "bootCounter": 55,
  "sequence": 14,
  "occurredAt": "2026-12-15T18:05:14.081Z",
  "previousCondition": "HIGH"
}
```

## 4. Olay kimliği (`eventId`)

```
<sensorId>-<bootCounter>-<sequence>-<type>
```

- **Deterministik:** Kimlik yalnızca olaya yol açan ölçümden ve olayın tipinden hesaplanır; alarm-service'in o anki durumuna ya da saatine bağlı değildir. Aynı ölçüm yeniden işlendiğinde (ör. servis olayı yayınladıktan sonra, offset'i kaydetmeden çöktüğünde) aynı olay aynı kimlikle yeniden yayınlanır.
- **Tekil:** Bir ölçümden en fazla bir `ALARM_CLEARED` ve bir `ALARM_RAISED` olayı doğar (ör. `HIGH`'tan doğrudan `LOW`'a geçişte); `type` bu ikisini ayırır.
- **Opak:** Tüketiciler kimliği yalnızca karşılaştırma için kullanır, parçalarına ayırmaz. Biçim ileride değişebilir.

## 5. Sıra ve teslim

- **Sıra:** Anahtar `sensorId` olduğu için bir sensörün tüm olayları aynı partition'a yazılır ve yazıldıkları sırayla okunur. Aynı ölçümden doğan iki olay her zaman `ALARM_CLEARED`, ardından `ALARM_RAISED` sırasıyla yayınlanır. Tüketiciler olayları zaman damgasına göre yeniden sıralamamalıdır: aynı ölçümden doğan olayların `occurredAt` değerleri eşittir.
- **En az bir kez teslim:** Bir olay birden fazla kez teslim edilebilir. Tüketiciler `eventId` ile tekrarları ayıklamalı (idempotent olmalı) ya da tekrarın zararsız olduğu şekilde çalışmalıdır.

## 6. Bilinen sınırlar

- **Yedek durumlarda kimlik tekrar edebilir.** Sürüm 1 sensörlerinde `bootCounter` hep `0`'dır; açılış sayacı sıfırlanmış bir sürüm 2 sensörü de `1`'den yeniden başlar. Böyle bir sensör yeniden başladıktan sonra aynı `(bootCounter, sequence)` çifti, dolayısıyla aynı `eventId` farklı bir gerçek olay için yeniden üretilebilir. Tüketicilerin tekrar ayıklarken kimlikleri **sınırlı bir süre** (ör. birkaç dakika) hatırlaması önerilir: yeniden teslimler genellikle saniyeler içinde olur, bir sensörün yeniden başlayıp aynı sıra numarasına ulaşması ise daha uzun sürer.

- **Olaylar kısa bir gecikmeyle yayınlanır.** alarm-service olayı, alarm durumuyla aynı veritabanı transaction'ında bir outbox tablosuna yazar; ayrı bir görev bu tabloyu yaklaşık yarım saniyede bir okuyup olayları sırayla Kafka'ya taşır. Bu yüzden bir olay, ona yol açan ölçümden yarım saniyeye kadar sonra görünebilir.
- **Tekrar teslim olağan bir durumdur.** Taşıyıcı görev bir olayı Kafka'ya gönderip "gönderildi" olarak işaretleyemeden durursa, olay bir sonraki çalışmada aynı `eventId` ile yeniden yayınlanır.
- **Bir olay gönderilemezse sonraki olaylar da bekler.** Sıra garantisini korumak için taşıyıcı görev, gönderemediği ilk olayda durur ve bir sonraki çalışmada aynı olaydan devam eder. Kafka'ya ulaşılamadığında bu doğru davranıştır; tek bir olayın kalıcı olarak gönderilememesi ise bütün sensörlerin olaylarını durdurur.

## 7. Sürüm politikası

- Yeni bir **isteğe bağlı** alan eklemek şema sürümünü değiştirmez. Tüketiciler tanımadıkları alanları yok saymalıdır.
- Bir alanı kaldırmak, adını ya da anlamını değiştirmek `schemaVersion` değerini artırır. Geçiş döneminde üretici iki sürümü birlikte yayınlamaz; tüketiciler önce yeni sürümü de okuyabilecek şekilde güncellenir.
