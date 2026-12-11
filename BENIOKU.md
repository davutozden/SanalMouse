# Sanal Mouse (Android)

Telefonun içinde, ekranda çalışan bir fare imleci + touchpad.

## Yol A — Android Studio (önerilen)
1. Android Studio'yu kur: https://developer.android.com/studio
2. Bu klasörü aç (File → Open → SanalMouse). İlk açılışta gerekli dosyaları kendisi indirir.
3. Telefonda: Ayarlar → Telefon hakkında → "Yapım numarası"na 7 kez dokun → Geliştirici seçenekleri → "USB hata ayıklama"yı aç.
4. Telefonu USB ile bağla, üstteki yeşil ▶ (Run) düğmesine bas. Uygulama telefona kurulur.

## Yol B — Bilgisayara bir şey kurmadan (GitHub)
1. github.com'da yeni bir repo aç, bu klasördeki her şeyi yükle (.github klasörü dahil).
2. "Actions" sekmesinde "APK derle" çalışır (~5 dk). Bitince "SanalMouse-apk" dosyasını indir.
3. ZIP'i aç, app-debug.apk'yı telefona at ve kur ("Bilinmeyen kaynaklar"a izin ver).
4. Android 13+: Erişilebilirlikte uygulama gri/kilitli görünürse →
   Ayarlar → Uygulamalar → Sanal Mouse → sağ üst ⋮ → "Kısıtlı ayarlara izin ver", sonra tekrar dene.

## Açma
Uygulamayı aç → "Erişilebilirlik ayarlarını aç" → Sanal Mouse → Aç.

## Kontroller
| Hareket | Sonuç |
|---|---|
| Touchpad'de 1 parmak kaydır | İmleç hareket eder (hızlı kaydırınca daha uzağa gider) |
| 1 parmak dokun / **Sol** tuş | Sol tık |
| 2 parmak dokun / **Sağ** tuş | Sağ tık (Android'de uzun basma = bağlam menüsü) |
| 2 parmak kaydır / sağdaki şerit | Sayfa kaydırma |
| **Sol** tuşu basılı tut + touchpad'de kaydır, bırak | Sürükle-bırak (önce biraz bekleyip sonra kaydırırsan simge taşıma gibi uzun basmalı sürükleme olur) |
| "⠿ Mouse" yazısından tut | Paneli taşı |
| ◀ / — / ✕ | Geri / küçült / kapat |

Hız, panel boyutu ve kaydırma yönü uygulamanın ana ekranından ayarlanır.

## Bilinen sınır
Android, ekrana parmakla dokunulurken uygulamaların gönderdiği dokunmaları iptal eder.
Bu yüzden kaydırma ve sürükleme **parmağını kaldırdığın anda** uygulanır (canlı değil).
Tıklamalar anında çalışır.
