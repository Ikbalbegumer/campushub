# Render'a Deploy ve Ortak Veritabanı (Grup 4)

Grup 2 (Auth) ve Grup 6 (Live Data) servislerini Render'a yükledi; Registration Service de aynı yolu izler.
Render ücretsizdir, repodaki `Dockerfile`'ı kendisi derler ve `https://...onrender.com` adresi verir.

## 1. Ortak PostgreSQL (Grup 2, 3, 4)

Görev listesindeki "veritabanlarını tek merkezde birleştirme" maddesi için yapı:

```
Tek PostgreSQL sunucusu
 ├─ schema: auth          -> Grup 2
 ├─ schema: event         -> Grup 3
 └─ schema: registration  -> Grup 4 (bu servis)
```

Kapsam belgesi madde 28 bunu kabul ediyor; madde 6 gereği hiçbir servis başka bir schema'daki tabloyu
doğrudan okumaz, bilgi API üzerinden alınır.

**Sunucuyu gruplardan tek bir kişi açar** ve adresini diğerlerine özelden iletir:

1. Render panelinde **New > Postgres** (plan: Free, region: Frankfurt).
2. Oluşunca **Connections** bölümündeki **External Database URL** kopyalanır.
   - Servisler farklı Render hesaplarında olduğu için **Internal** URL çalışmaz; **External** kullanılmalı.
   - Bu adres şifre içerir: WhatsApp grubuna değil kişilere özelden gönderin, GitHub'a asla yazmayın.
3. Render'ın ücretsiz PostgreSQL'i 30 gün sonra sona erer; final demosu için yeterlidir.

Registration Service açılışta `registration` schema'sını ve `Registrations` tablosunu kendisi oluşturur,
diğer grupların tablolarına dokunmaz.

## 2. Servisi Render'a yüklemek

1. https://render.com adresine GitHub hesabıyla giriş yapın.
2. **New > Blueprint** → bu repoyu seçin. `render.yaml` okunur ve servis tanımlanır.
   (Alternatif: **New > Web Service**, Runtime: **Docker**, Health Check Path: `/health`.)
3. Panelde istenen değerler:

| Değişken | Değer |
|---|---|
| `DATABASE_URL` | Ortak PostgreSQL'in External Database URL'i |
| `EVENT_SERVICE_URL` | Grup 3'ün Render adresi (yayında değilse şimdilik boş geçilebilir; kayıtlar 503 döner) |

`PORT` değişkenini Render kendisi verir. `DB_SCHEMA` ve `EVENT_SERVICE_TIMEOUT_SECONDS` `render.yaml`'da hazır.

4. Deploy sonrası loglarda şu satır görünmeli:
   `Veritabani: PostgreSQL (schema registration), Event Service: https://...`

## 3. Kontrol

```bash
curl https://<servis-adi>.onrender.com/health
```

Beklenen: `{"service":"registration-service","status":"UP","version":"1.0.0"}`

Swagger: `https://<servis-adi>.onrender.com/swagger`

Ücretsiz Render servisi 15 dakika istek almazsa uyur; ilk istek 30-50 saniye sürebilir.

## 4. Gruba gönderilecek mesaj

```
- Grup 4 Registration:
  • Base URL: https://<servis-adi>.onrender.com
  • Health: https://<servis-adi>.onrender.com/health
  • Swagger: https://<servis-adi>.onrender.com/swagger
  • Endpointler: POST /registrations, GET /registrations/{id},
    GET /registrations?userId=&eventId=, DELETE /registrations/{id}
  • Çağırdığımız servis: Grup 3 → GET /events/{id}
```
