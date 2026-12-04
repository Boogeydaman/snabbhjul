# Snabbhjul

Android-app: en liten flik i vänsterkanten. Dra från den så öppnas ett hjul med appar.
Dra vidare utåt för appens genvägar (t.ex. Klocka → Alarm). Släpp för att öppna.

## Innehåll i hjulet

| App | Genvägar |
|---|---|
| Klocka | Alarm, Nytt alarm, Timer, 5 min-timer |
| Maps | Navigera hem, Navigera till jobbet, Bensin, Mat nära |
| Kalender | Idag, Imorgon, Ny händelse |
| Kamera | Foto, Video, Bilder |
| Telefon | Knappsats, Senaste samtal, Kontakter, SMS |
| Inställningar | Ficklampa av/på, Wi-Fi, Bluetooth, Ljud |

Ändra innehållet i `app/src/main/java/se/snabbhjul/app/Wheel.kt`.

## Filer

- `Wheel.kt`: vilka appar och genvägar som finns, och vad de gör
- `WheelView.kt`: ritar hjulet och avgör vad fingret pekar på
- `WheelService.kt`: fliken i kanten, som ligger ovanpå alla appar
- `MainActivity.kt`: inställningsskärmen (tillstånd, på/av)
- `skiss/index.html`: den klickbara webbskissen

## Bygga

Öppna mappen i Android Studio och tryck Run, med telefonen inkopplad via USB
(USB-felsökning påslaget). I appen: ge tillståndet i steg 1 och slå på hjulet i steg 2.
