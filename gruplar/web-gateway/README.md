# CampusHub Web Arayüzü ve API Gateway (Grup 1)

Kullanıcıların gördüğü web sitesi ve bütün servislerin tek giriş kapısı.

| Klasör | Ne | Teknoloji |
|---|---|---|
| `frontend/` | Web arayüzü: giriş/kayıt, ana sayfa, etkinlik detayı, canlı panel | React, Vite |
| `gateway/` | İstekleri ilgili servise yönlendirir, JWT token'ı kontrol eder | TypeScript, Fastify |
| `mock-services/` | Diğer gruplar hazır değilken kullanılan sahte servisler | Node.js |
| `shared/` | Ortak TypeScript tipleri | |

## Çalıştırma

Bütün CampusHub ile birlikte: [integration](../../integration/README.md). Tek başına, sahte servislerle (Node.js 22+):

```bash
cd mock-services && npm ci && npm run all          # sahte servisler
cd gateway && npm ci && cp ../.env.example .env && npm run dev     # http://localhost:8000
cd frontend && npm ci && cp .env.example .env && npm run dev       # http://localhost:5173
```

`gateway/.env` içindeki adresleri sahte servislerin adresleriyle değiştirin ([mock-services](mock-services/README.md)).
Docker ve sunucu kurulumu: [DEPLOY.md](DEPLOY.md)

## Ortam değişkenleri

| Değişken | Varsayılan | Açıklama |
|---|---|---|
| `PORT` | `8000` | Gateway portu |
| `JWT_SECRET` | zorunlu | Auth Service ile **aynı** anahtar, en az 64 karakter |
| `JWT_ALGORITHM` | `HS512` | Auth'un kullandığı imza algoritması |
| `REQUEST_TIMEOUT_MS` | `5000` | Bir servisten en fazla ne kadar cevap beklenir |
| `AUTH_URL`, `EVENT_URL`, `REGISTRATION_URL`, `AI_URL`, `LIVE_DATA_URL` | `http://localhost:400x` | Servis adresleri |
| `VITE_API_BASE_URL` | `http://localhost:8000` | Arayüzün kullandığı Gateway adresi (derleme sırasında) |
| `VITE_WS_URL` | `ws://localhost:8080/ws` | Canlı verinin WebSocket adresi (derleme sırasında) |

## API

Gateway çalışırken Swagger UI `/docs`, OpenAPI şeması `/docs/json` adresindedir. 🔒 olanlar
`Authorization: Bearer <token>` ister.

| Method | Adres | Servis | Açıklama |
|---|---|---|---|
| GET | `/health` | – | Gateway'in durumu |
| POST | `/api/auth/register`, `/api/auth/login` | Auth | Üye ol, giriş yap |
| POST | `/api/auth/logout` 🔒 | Gateway | Çıkış yap; token artık kabul edilmez |
| GET | `/api/auth/me` 🔒 | Auth | Giriş yapan kullanıcı |
| GET | `/api/auth/users/{id}` 🔒 | Auth | Kullanıcı bilgisi (kendisi veya yönetici) |
| GET | `/api/clubs`, `/api/clubs/{id}`, `/api/clubs/{id}/events` | Club/Event | Kulüpler |
| POST | `/api/clubs` 🔒 | Club/Event | Kulüp oluştur |
| GET | `/api/events?clubId=&category=`, `/api/events/{id}` | Club/Event | Etkinlikler |
| POST | `/api/events` 🔒 | Club/Event | Etkinlik oluştur (kategoriyi AI belirler) |
| GET | `/api/registrations/me` 🔒 | Registration | Kayıtlarım |
| GET | `/api/registrations?userId=` 🔒 | Registration | Başkasınınki yalnızca `SYSTEM_ADMIN` |
| POST | `/api/registrations` 🔒 | Registration | `{"eventId": 31}`; kullanıcı token'dan alınır |
| DELETE | `/api/registrations/{id}` 🔒 | Registration | Kaydı iptal et |
| POST | `/api/stream/start`, `/api/stream/stop` 🔒 | Live Data | Canlı akışı başlat, durdur |

Hatalar ortak biçimdedir: `{"error": "EVENT_NOT_FOUND", "message": "..."}`. Servis kapalıysa 503, zamanında cevap
vermezse 504, bozuk cevap verirse 502 döner.

## Testler

```bash
cd gateway && npm test          # token kontrolü, yetki, yönlendirme, servis hataları
cd mock-services && npm test
cd frontend && npm run lint && npm run build
```
