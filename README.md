# Snabbhjul

Android-app: en liten flik i vänsterkanten. Dra från den så öppnas ett hjul med appar.
Dra vidare utåt för appens genvägar (t.ex. Klocka → Alarm). Släpp för att öppna.

## Standardhjulet

| App | Genvägar |
|---|---|
| Klocka | Alarm, Nytt alarm, Timer, 5 min-timer |
| Maps | Navigera hem, Navigera till jobbet, Bensin, Mat nära |
| Kalender | Idag, Imorgon, Ny händelse |
| Kamera | Foto, Video, Bilder |
| Telefon | Knappsats, Senaste samtal, Kontakter, SMS |
| Inställningar | Ficklampa av/på, Wi-Fi, Bluetooth, Ljud |

Ändra innehållet direkt i appen under **Redigera hjulet**: välj vilka appar som ska ligga i hjulet, byt ordning och ikon, och lägg till färdiga eller egna genvägar (ring, SMS, navigera, sök i Maps, länk, annan app). Det går också att skapa grupper som bara samlar genvägar.

## Filer

- `Config.kt`: hur hjulets innehåll sparas, och standardhjulet
- `Actions.kt`: alla färdiga genvägar och vad varje typ av genväg gör
- `EditorActivity.kt`, `ItemEditorActivity.kt`, `Ui.kt`: redigeringsskärmarna
- `WheelView.kt`: ritar hjulet och avgör vad fingret pekar på
- `WheelService.kt`: fliken i kanten, som ligger ovanpå alla appar
- `MainActivity.kt`: inställningsskärmen (tillstånd, på/av)
- `skiss/index.html`: den klickbara webbskissen

## Bygga

Öppna mappen i Android Studio och tryck Run, med telefonen inkopplad via USB
(USB-felsökning påslaget). I appen: ge tillståndet i steg 1 och slå på hjulet i steg 2.
