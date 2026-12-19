# Jarvis — Android uchun ovozli yordamchi

Telefonni ovoz bilan boshqaradigan shaxsiy AI yordamchi. Miyasi — Claude, ovozi — telefonning o'zi yoki ElevenLabs.

## Nimalar qila oladi

| Buyruq misoli | Nima bo'ladi |
|---|---|
| "Jarvis, onamga qo'ng'iroq qil" | Kontaktdan topib, o'zi qo'ng'iroq qiladi |
| "Aliga SMS yoz: 10 daqiqada boraman" | Matnni o'qib, tasdiq so'raydi, keyin yuboradi |
| "Oxirgi xabarlarimni o'qi" | SMS va Telegram/WhatsApp/Instagram bildirishnomalarini o'qiydi |
| "Telegramni och" / "Kamerani och" | Ilovani ochadi |
| "Telegramda Aziz bilan chatni ochib, salom yoz" | Ekranni o'qib, bosqichma-bosqich bosadi va yozadi (Accessibility) |
| "Fonarni yoq" / "o'chir" | Fonar |
| "Ovozni 30 foizga qo'y", "ovozsiz rejim" | Ovoz balandligi va rejim |
| "Yorqinlikni 70 foiz qil" | Ekran yorqinligi |
| "Ertalab 6:30 ga budilnik qo'y", "10 daqiqaga taymer" | Soat ilovasida budilnik/taymer |
| "Bluetooth'ni yoq" | Tezkor sozlamalarni ochib, o'zi bosadi |
| "Orqaga", "Uyga", "Skrinshot ol", "Ekranni blokla" | Tizim tugmalari |
| "Pastga sur", "Ekranda nima yozilgan?" | Ekranni suradi, o'qib beradi |
| "YouTube'da Shoxrux qo'shiqlarini qo'y" | YouTube'da qidiradi |
| "Keyingi qo'shiq", "pauza" | Musiqa pleerini boshqaradi |
| "Chilonzorga yo'l ko'rsat" | Google Maps / Yandex Navigator |
| "Ertaga Samarqandda ob-havo qanday?" | 3 kunlik prognoz |
| "Dollar kursi qancha?", "bugungi yangiliklar" | Internetdan qidiradi |
| "Eslatma yoz: non olish" / "eslatmalarim" | Eslatmalar |
| "Eslab qol: tug'ilgan kunim 5-may" | Doimiy xotira |
| "Batareya qancha?" | Batareya holati |
| "Soat 17:00 da dori ichishni eslat" | Vaqtli eslatma, vaqti kelganda ovoz chiqarib aytadi |
| "Har kuni 7:30 da ob-havoni ayt" | Rejalashtirilgan buyruq: har kuni o'zi bajaradi |
| "Kim qo'ng'iroq qildi?" | Qo'ng'iroqlar tarixi, o'tkazib yuborilganlar |
| "Ertalabki rejim: ob-havo, xabarlar, musiqa" | Shaxsiy rejim saqlanadi; keyin "ertalabki rejim" deysiz |
| "Kun xulosasi" | Ob-havo, qo'ng'iroqlar, xabarlar, eslatmalar — qisqa |
| "Telefon holati" | Xotira, RAM, internet turi, batareya harorati |
| "WhatsApp'da Aliga 'yetib keldim' deb yoz" | Chatni matn bilan ochadi, tasdiqdan keyin yuboradi |
| "Bezovta qilmaslikni yoq", "ekran aylanishini o'chir" | Tizim rejimlari |

**"Jarvis" deb chaqirish:** sozlamalarda yoqsangiz, telefon fonda tinglab turadi. "Jarvis" desangiz ilova ochiladi va tinglaydi. Buyruqni birga ham aytsa bo'ladi: "Jarvis, fonarni yoq".

**Tezkor tugma:** yuqoridan pastga torting, qalam belgisini bosing, "Jarvis" plitkasini panelga qo'shing.


## Boshqa ilovalar ichida ishlash (bloger rejimi)

Jarvis endi **telefonda qaysi ilova ochiq bo'lishidan qat'i nazar** ishlaydi. "Jarvis" deysiz yoki ekran chetidagi suzuvchi sharni bosasiz. Shunda Jarvis o'sha ilova ustida kichik panel bilan chiqadi va ishni **o'sha yerning o'zida** bajaradi. Ekranni rasm sifatida ko'radi, kerakli tugmani topib bosadi, yozadi va suradi.

Masalan:
- **"Jarvis, VPN'ni yoqib TikTok'ga kir, qoralamadagi oxirgi videoni joyla"**
  VPN ilovasini ochib ulaydi, TikTok'ni ochadi, Profil → Qoralamalar → videoni tanlaydi → Keyingi. Oxirida **"Joylaymi, ser?"** deb so'raydi. "Ha" desangiz, joylaydi.
- **"Instagram'dagi qoralamamni Reels qilib joyla"**
- **"Telegram'da Aziz'ga 'kechikaman' deb yoz"**: yuborishdan oldin tasdiq so'raydi.
- **"Telegram kanalimga shu matnni post qil: ..."**
- **"YouTube'ni och, Shoxrux qo'shiqlarini qo'y, ovozni 60 foiz qil"**

Panelda **"To'xtat"** tugmasi bor. Uni bossangiz, Jarvis darhol to'xtaydi.

**Qoida:** ommaga joylash, xabar yuborish, to'lov va o'chirish kabi qaytarib bo'lmaydigan oxirgi tugmadan oldin Jarvis har doim ovoz bilan tasdiq so'raydi.

**Ishlashi uchun kerak:**
- Sozlamalarda **"Ekranni boshqarish (Accessibility)"** va **"Boshqa ilovalar ustida ochilish"** yashil bo'lishi shart.
- Ekranni rasm sifatida ko'rish **Android 11 va undan yangi** versiyalarda ishlaydi. Eskiroqlarida faqat matn orqali ishlaydi.
- Model: **Sonnet** (standart). Ilovalarda ishlashda Haiku'ga qaraganda ancha ishonchli.
- Bitta murakkab vazifa (VPN → TikTok → joylash) taxminan 10-25 qadam oladi. Har qadamda ekran rasmi yuborilgani uchun bu oddiy savoldan qimmatroq: taxminan 3-10 sent.
- Bank va to'lov ilovalari skrinshotga ruxsat bermaydi. Parol va kodlarni Jarvis kiritmaydi, ularni o'zingiz kiritasiz.
- Ilovalar dizayni yangilansa, Jarvis ekranga qarab yo'lni o'zi topadi. Lekin ba'zan adashishi mumkin, shuning uchun birinchi marta yonida kuzatib turing.

---

## 1-qadam. APK yasash (ikki yo'l)

### A yo'l — Android Studio (kompyuterda)
1. https://developer.android.com/studio dan Android Studio'ni o'rnating.
2. ZIP'ni oching. Android Studio'da **File → Open** bosib, `JarvisApp` papkasini tanlang.
3. Kuting: Gradle kerakli narsalarni o'zi yuklaydi (birinchi safar 5-15 daqiqa).
4. Menyudan **Build → Build App Bundle(s) / APK(s) → Build APK(s)** ni bosing.
5. Tayyor fayl: `app/build/outputs/apk/debug/app-debug.apk`.

### B yo'l — GitHub (kompyuter kuchsiz bo'lsa ham bo'ladi)
1. github.com'da yangi repozitoriy oching (masalan `jarvis`).
2. **Add file → Upload files** orqali ZIP ichidagi hamma narsani yuklang, `.github` papkasi ham tushishi shart.
3. **Actions** bo'limiga o'ting: "Jarvis APK" o'zi ishga tushadi (~5 daqiqa).
4. Tugagach, pastdagi **Artifacts → Jarvis-APK** ni yuklab oling. Ichida APK bor.

## 2-qadam. Telefonga o'rnatish
1. APK'ni telefonga o'tkazing (Telegram "Saqlangan xabarlar", kabel yoki Google Drive orqali).
2. Faylni oching. "Noma'lum manbalardan o'rnatish"ga ruxsat bering.
3. Play Protect ogohlantirsa, **"Baribir o'rnatish"** ni bosing. Bu sizning o'zingiz yasagan ilovangiz.

## 3-qadam. Sozlash
1. **Claude API kalit:** https://console.anthropic.com da ro'yxatdan o'ting. **Billing** bo'limida balansni to'ldiring (5$ yetarli, Haiku modeli bilan uzoq yetadi). **API Keys → Create Key** bosib, kalitni Jarvis sozlamalariga qo'ying.
2. **Ruxsatlar:** Jarvis sozlamalaridagi "5. Ruxsatlar" bo'limida hammasini yashil holatga keltiring:
   - Asosiy ruxsatlar: mikrofon, kontakt, qo'ng'iroq, SMS, joylashuv.
   - **Accessibility (Maxsus imkoniyatlar):** ekranni boshqarish uchun eng muhimi. Android 13 va undan yangi versiyalarda avval "Ruxsat berilmagan" chiqishi mumkin. Bunday holda: **Sozlamalar → Ilovalar → Jarvis → ⋮ (yuqori o'ng burchak) → "Cheklangan sozlamalarga ruxsat berish"**, keyin Accessibility'ni yoqing.
   - Bildirishnomalarni o'qish.
   - Boshqa ilovalar ustida ochilish ("Jarvis" deganda ochilishi uchun).
   - Batareya cheklovini o'chirish.
3. **Ixtiyoriy, chiroyli ovoz:** https://elevenlabs.io dan API kalit olib, sozlamalarga qo'ying. Kalit bo'lmasa telefonning o'z ovozi ishlaydi. O'zbekcha ovoz bo'lmasa, turkcha talaffuz ishlatiladi.

## Muhim eslatmalar
- **Nutqni tanish** Google xizmati orqali ishlaydi. Telefonda **Google** ilovasi yangilangan bo'lishi kerak. O'zbekcha tushunishi uchun Google ilovasida o'zbek tili yuklangan bo'lishi foydali.
- **Narx:** Claude API har bir savol uchun juda oz pul yechadi (Haiku bilan bir savol taxminan 0.1-0.5 sent). Internet qidiruv qo'shimcha haq oladi.
- **Xavfsizlik:** API kalitingizni hech kimga bermang. SMS yuborishdan oldin Jarvis har doim tasdiq so'raydi.
- **Fonda tinglash** Android cheklovlari tufayli ba'zi telefonlarda (Xiaomi, Samsung) to'xtab qolishi mumkin. Telefon sozlamalarida Jarvis uchun "Avtomatik ishga tushish"ni yoqing va batareya tejashni o'chiring.
- **Uzoq bosish:** sharni uzoq bossangiz, Jarvis gapirishni to'xtatadi.

## Xavfsizlik
- **API kalitlar shifrlangan:** Claude va ElevenLabs kalitlari Android Keystore'dagi AES-256-GCM kaliti bilan shifrlanib saqlanadi. Shifrlash kaliti telefondan chiqmaydi va zaxira nusxaga tushmaydi (`allowBackup=false`).
- **SMS'ni AI o'zboshimchalik bilan yubora olmaydi:** dastur avval matn va qabul qiluvchini eslab qoladi. Faqat **aynan o'sha** SMS 5 daqiqa ichida tasdiqlansa, yuboriladi.
- **Joylash, yuborish, to'lov va o'chirishdan oldin** Jarvis har doim ovoz bilan so'raydi.
- **Parol, PIN va kodlarni** Jarvis kiritmaydi.
- **Ma'lumotlar qayerga ketadi:** so'rovlar faqat Anthropic API'ga, ixtiyoriy ravishda ElevenLabs'ga va ob-havo uchun Open-Meteo'ga yuboriladi. Suhbat tarixi va eslatmalar faqat telefonda saqlanadi.

## Muammolarni hal qilish
| Muammo | Yechim |
|---|---|
| "Ekranni boshqarish" yoqilmaydi, "Cheklangan sozlama" chiqadi | Sozlamalar → Ilovalar → Jarvis → ⋮ → **"Cheklangan sozlamalarga ruxsat berish"** |
| "Jarvis" deganda javob bermaydi | Sozlamalardagi ikkala kalit yoqilganini va mikrofon ruxsatini tekshiring. Xiaomi/Redmi'da: Xavfsizlik → Avtomatik ishga tushish → Jarvis; batareya → "Cheklovsiz" |
| O'zbekcha tushunmaydi | Google ilovasi → Sozlamalar → Ovoz → Oflayn nutq tanish → **O'zbek** tilini yuklab oling. Yoki Jarvis'da tilni ruscha qiling |
| Ovoz robotga o'xshaydi | ElevenLabs kalitini qo'shing |
| "API kalit noto'g'ri" / "balans" | console.anthropic.com → Billing va API Keys bo'limlarini tekshiring |
| Ilova yopilib qoldi (crash) | Sozlamalar → **"7. Oxirgi xato"** → "Nusxa olish" va matnni dasturchiga yuboring |
| Har 1-2 soniyada "bip" tovushi | Bu Google nutq tanishning fonda qayta yoqilishi. Telefon sozlamalarida "Google" ilovasining bildirishnoma tovushini o'chiring yoki "Jarvis deb chaqirish"ni o'chirib, suzuvchi shardan foydalaning |
| Telefon qayta yoqilgandan keyin Jarvis ishlamayapti | Android 14 mikrofon servisini avtomatik yoqishga ruxsat bermaydi. Jarvis ilovasini bir marta oching, servis o'zi yoqiladi |

## Arxitektura
```
 Ovoz ──► Listener (Google STT) ──┐
 Matn ────────────────────────────┤
                                  ▼
               Brain  ── Claude API (tool use sikli, 40 qadamgacha,
                 │                prompt kesh, qayta urinish, rasm kesish)
                 ▼
            PhoneTools (40 buyruq) ──► Android API (qo'ng'iroq, SMS, fonar ...)
                 │
                 └──► JarvisAccessibility ──► ekranni o'qish / skrinshot / bosish / yozish
                 ▼
 Speaker (ElevenLabs yoki telefon TTS, audio fokus) ──► Ovoz

 WakeService (doimiy servis) ── "Jarvis" so'zini kutadi ──► JarvisCore + Overlay
                                (ilova ustida suzuvchi panel)
```

## Testlar
`app/src/test` papkasida chaqiruv so'zi, telefon raqami va matn tozalash mantiqi uchun unit testlar bor. Ularni ishga tushirish:
```
gradle testDebugUnitTest
```
GitHub Actions har yuklashda avval testlarni, keyin APK yig'ishni bajaradi.

## O'zgarishlar
**3.3 (to'liq ko'rib chiqish):** birinchi ochilishda 5 qadamli tanishtiruv (ism va til, API kalit — tekshirish tugmasi bilan, ruxsatlar — holati bilan, chaqirish usulini tanlash); ruxsatlar endi tushuntirish bilan, birdaniga emas; "Jarvis" deb tinglash faqat siz yoqqanda ishlaydi; doimiy imzo kaliti — keyingi versiyalar ustidan yangilanadi; telefon aylantirilganda suhbat uzilmaydi.
**3.2 (yangi imkoniyatlar):** vaqtli eslatmalar va rejalashtirilgan buyruqlar ("har kuni 7:30 da ob-havoni ayt"), telefon qayta yoqilganda ham saqlanadi; qo'ng'iroqlar tarixi va o'tkazib yuborilgan qo'ng'iroqlar; kontakt qo'shish; telefon holati (xotira, RAM, internet, batareya harorati); bezovta qilmaslik, avtomatik aylanish, ekran o'chish vaqti; YouTube Music/Spotify'da musiqa; WhatsApp va Telegram'da chatni to'g'ridan-to'g'ri ochish; shaxsiy rejimlar ("Ertalabki rejim" — bir nechta buyruqni bitta so'z bilan); "Kun xulosasi"; oddiy buyruqlar (fonar, soat, batareya, ovoz, keyingi qo'shiq) endi internetsiz va bir zumda; xaritaga yo'l ko'rsatish Android 11+ da to'g'ri ishlashi tuzatildi.
**3.1 (yangi dizayn):** to'liq qayta chizilgan interfeys — o'z mavzusi va splash ekrani, moslashuvchan ilova belgisi (Android 13 rangli belgilar bilan), vektor ikonkalar, HUD uslubidagi animatsiyali shar, holat nuqtasi, sozlash banneri, animatsiyali chat pufakchalari, yumaloq kirish paneli; sozlamalar kartalar ko'rinishida, tayyorlik progressi va "Yoqilgan/Yoqish" belgilari bilan; suzuvchi panel shisha uslubida.
**3.0 (professional tahrir):** API kalitlar shifrlandi; SMS tasdig'i dastur darajasida majburiy qilindi; tarmoq xatolarida avtomatik qayta urinish qo'shildi; prompt kesh qo'shildi (uzun vazifalar ancha arzon va tez); audio fokus qo'shildi (Jarvis gapirganda musiqa pasayadi, tinglaganda pauza bo'ladi); o'zbek tili yo'q bo'lsa telefon tiliga o'tiladi; TTS tayyor bo'lmasa matn navbatda kutadi; Android 14'da servis ishga tushishidagi crash himoyalandi; crash jurnali va "Oxirgi xato" bo'limi qo'shildi; unit testlar va CI qo'shildi.
**2.0:** suzuvchi rejim (istalgan ilova ustida ishlash), skrinshot orqali ekranni ko'rish, 40 qadamli vazifalar, bloger ssenariylari.
**1.0:** birinchi versiya.

## Loyiha tuzilmasi
```
app/src/main/java/uz/jarvis/app/
  MainActivity.kt        — asosiy ekran (shar, suhbat, mikrofon)
  JarvisCore.kt          — boshqa ilovalar ustida ishlovchi sessiya
  Overlay.kt             — suzuvchi shar va panel
  SettingsActivity.kt    — sozlamalar va ruxsatlar
  Brain.kt               — Claude API bilan ishlash (tool use sikli)
  PhoneTools.kt          — barcha telefon buyruqlari (55 ta + internet qidiruv)
  JarvisAccessibility.kt — ekranni o'qish/bosish/yozish
  NotifListener.kt       — bildirishnomalarni o'qish
  WakeService.kt         — "Jarvis" so'zini fonda kutish
  Voice.kt               — tinglash (STT) va gapirish (TTS, ElevenLabs)
  OrbView.kt             — animatsiyali shar
  Logic.kt               — sof mantiq (testlanadi)
  Ui.kt                  — dizayn tizimi (ranglar, shriftlar, komponentlar)
  Readiness.kt           — sozlash tayyorligi tekshiruvi
  JarvisApp.kt           — crash jurnali
  JarvisTile.kt          — tezkor sozlamalar tugmasi
```
Minimal Android: 8.0 (API 26). Tashqi kutubxonalarsiz, faqat Android SDK.
