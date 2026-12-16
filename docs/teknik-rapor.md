# Registration Service – Teknik Rapor (Grup 4)

> **Taslak.** Teslimden önce grup üyeleri okuyup kendi deneyimlerine göre düzeltmeli. Köşeli parantezli yerleri
> ilgili kişi doldurmalı.

**Grup:** Muhammet Emir Uzun (mimari, GitHub), Oğuz Ali Özel (veri yönetimi, API), Mustafa Karsu (Docker, test),
Berat Yusuf Beyazıt (servisler arası iletişim)

## 1. Ne yaptık?

Registration Service, CampusHub'da öğrencilerin etkinliklere kaydolmasını sağlayan mikroservistir. Kayıt oluşturur,
listeler ve iptal eder. Etkinliğin var olup olmadığını ve kapasitesini Grup 3'ün servisine sorar.

Ayrıca altı grubun servisini ortak bir PostgreSQL ile tek komutla çalıştıran entegrasyonu hazırladık.

## 2. Kullandığımız teknolojiler

| Konu | Seçim |
|---|---|
| Dil | C# 12 (.NET 8) |
| Framework | ASP.NET Core |
| Veri erişimi | Entity Framework Core |
| Veritabanı | PostgreSQL (ortak kurulum), SQLite (tek başına çalıştırma) |
| Test | xUnit, GitHub Actions |
| API dokümanı | Swagger / OpenAPI |
| Çalıştırma | Docker, Docker Compose |

## 3. Mimari

İstek sırasıyla şu katmanlardan geçer:

**Controller** (isteği alır, girdiyi kontrol eder) → **Service** (iş kuralları) → **Repository** (veritabanı)

Event Service ile konuşan kod ayrı bir sınıftadır (`HttpEventClient`). `Program.cs` yalnızca ayarları okur ve
parçaları birbirine bağlar; içinde iş kuralı yoktur. Katmanlar birbirini interface üzerinden kullandığı için testlerde
gerçek Event Service yerine sahtesini takabiliyoruz. Ayrıntılı çizimler: [architecture.md](architecture.md)

**Bir kayıt isteğinde olanlar:**
1. Token kontrol edilir; kişi yalnızca kendi adına kayıt açabilir.
2. Event Service'e `GET /events/{id}` sorulur. Etkinlik yoksa 404 döner.
3. Veritabanında tek işlem (transaction) içinde "zaten kayıtlı mı" ve "yer var mı" kontrolü yapılır.
4. Kayıt eklenir ve 201 döner.

**Ortak veritabanı:** Auth, Club/Event ve Registration tek PostgreSQL'i paylaşır. Her servis kendi kullanıcısıyla
bağlanır ve yalnızca kendi schema'sını görür. Veriler tek yerdedir ama hiçbir servis başkasının tablosunu okuyamaz.

## 4. Karşılaştığımız problemler

| Problem | Çözüm |
|---|---|
| Event Service kapalıyken veya yavaşken kayıt isteği takılıyordu | En fazla 3 deneme ve toplam 4,5 saniye sınır. Süre dolunca 503 ve anlaşılır bir mesaj dönüyor |
| Son bir yer kalmışken aynı anda gelen iki istek kapasiteyi aşabilirdi | Kontrol ve ekleme tek transaction'da; PostgreSQL'de etkinliğe özel kilit. 10 eşzamanlı istekle test ettik, yalnızca 1 kayıt oluşuyor |
| Aynı kişinin iki kez kaydolması | Serviste kontrol ve veritabanında unique indeks |
| Auth'un ürettiği token'ı Gateway kabul etmiyordu | Auth, imza yöntemini anahtarın uzunluğuna göre seçiyor. Ortak anahtarı en az 64 karakter yaptık (HS512) |
| Gateway atlanarak başkası adına kayıt açılabiliyordu | Token'ı servisimizin içinde de kontrol ediyoruz |
| Club/Event Service PostgreSQL'e bağlanamıyordu | Eksik veritabanı sürücüsünü kuruluma ekledik |
| Canlı panel hep 0 gösteriyordu | Live Data `Action`, arayüz `action` yazıyordu. Alan adlarını ortak sözleşmeye göre düzelttik |
| Yapay zekâ bütün etkinliklere "Diğer" diyordu | Model sunucunun işlemcisinde yaklaşık 9 saniye sürüyor, istek zaman aşımına uğruyordu. Sayı biçimini float32 yapınca yaklaşık 1,5 saniyeye indi |

**Çıkardığımız ders:** Servislerin tek tek çalışması yetmiyor. Sorunların çoğu servislerin birleştiği yerde çıktı:
alan adları, zaman aşımları, ortak anahtar. Sözleşmeyi baştan yazılı yapmak ve uçtan uca test etmek çok zaman kazandırıyor.

## 5. C# hakkında değerlendirmemiz

**Güçlü yönleri**
- Tip hataları derlemede yakalanıyor. Örneğin bir alanın adını değiştirince kullanan her yer derlenmiyor ve görünüyor.
- `async/await` ile ağ ve veritabanı beklenirken iş parçacığı boşa tutulmuyor.
- ASP.NET Core'da dependency injection, JSON, ayarlar ve Swagger desteği hazır geliyor.

**Zayıf yönleri**
- Python'a göre aynı iş için daha çok dosya ve sınıf gerekiyor.
- Küçük bir servis için bile SDK ve Docker imajı büyük.
- EF Core'un arka planda ürettiği SQL'i bilmek gerekiyor; kilitleme gibi konularda elle SQL yazdık.

**Dersin soruları**

| Soru | Cevabımız |
|---|---|
| Başka grubun diliyle fark? | Grup 3 Python kullanıyor: daha az kod, ama tip hataları çalışırken ortaya çıkıyor. Grup 6'nın Go kodunda hatalar exception yerine dönüş değeriyle geliyor |
| Static typing nasıl etkiledi? | Servis cevaplarını `record` olarak tanımladık, alanlar kod içinde belli. Ama başka servisten gelen JSON'u derleyici kontrol edemiyor; onu testlerle kontrol ettik |
| Hata yönetimi? | Exception ile. Tek bir middleware hepsini yakalayıp ortak hata biçimine çeviriyor |
| Null değerler? | Nullable reference types açık: boş olabilecek değer `?` ile yazılıyor (`EventInfo?`), derleyici kontrol etmediğimiz yerde uyarıyor |
| Paket yönetimi? | NuGet; sürümler `.csproj` dosyasında sabit |
| Concurrency? | `async/await` ve `CancellationToken`. Veri tutarlılığını ise veritabanı kilidi sağlıyor |
| Aynı servisi başka dille yazsak? | [Grup kararı. Öneri: Go; küçük imaj ve hızlı açılış. Ama hazır framework desteği C#'ta daha fazla] |

## 6. Testler

Birim, API, eşzamanlılık ve gerçek PostgreSQL testleri her değişiklikte GitHub Actions'ta çalışıyor. Ayrı bir test
bütün sistemi kurup üye olma, giriş, etkinlik, kayıt, kontenjan, iptal, veritabanı yalıtımı ve canlı akışı deniyor.

## 7. Bilinen eksikler

- Token tarayıcının yerel deposunda tutuluyor; HttpOnly çerez daha güvenli olurdu.
- Çıkış yapılan token'ların ve hatalı giriş denemelerinin listesi bellekte; servis yeniden başlayınca sıfırlanıyor.
- Giriş yapan herkes kulüp ve etkinlik ekleyebiliyor.
- Ücretsiz sunucu boşta kalınca kapanıyor.

## 8. Kim ne yaptı?

- **Muhammet Emir Uzun:** [kendi cümleleriyle]
- **Oğuz Ali Özel:** [kendi cümleleriyle]
- **Mustafa Karsu:** [kendi cümleleriyle]
- **Berat Yusuf Beyazıt:** [kendi cümleleriyle]
