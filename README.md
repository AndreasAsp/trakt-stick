# Trakt Stick

Εφαρμογή για Xiaomi TV Stick που καταγράφει στο Trakt ό,τι βλέπεις.

## Τι κάνει
- **Magenta TV / Cosmote TV:** διαβάζει από την οθόνη του player τον τίτλο, τη
  θέση και τη διάρκεια. Στο 80% ψάχνει τον τίτλο στο Trakt και, αν βρεθεί
  σίγουρο ταίριασμα, το καταγράφει ως είδες (history). Για σειρές χρειάζεται
  σεζόν/επεισόδιο στην οθόνη περιγραφής.
- **Netflix:** ο τίτλος είναι εικόνα, οπότε στην οθόνη περιγραφής τραβάει
  screenshot και κάνει OCR (ML Kit, μέσα στη συσκευή). Προς το παρόν μόνο
  καταγράφει το κείμενο στο log, δεν στέλνει στο Trakt.

## Σύνδεση Trakt (μία φορά)
1. Στο κινητό/υπολογιστή άνοιξε https://trakt.tv/oauth/applications και πάτα
   **New Application**.
2. Όνομα: `Trakt Stick`. Redirect URI: `urn:ietf:wg:oauth:2.0:oob`.
   Τσέκαρε `/scrobble` και `/checkin` αν υπάρχουν. Αποθήκευσε.
3. Αντίγραψε το **Client ID** και το **Client Secret** στα αντίστοιχα πεδία
   της εφαρμογής στο στικ και πάτα **Αποθήκευση**.
4. Πάτα **Σύνδεση Trakt**. Θα δείξει κωδικό. Άνοιξε https://trakt.tv/activate
   στο κινητό, βάλε τον κωδικό και επιβεβαίωσε. Κράτα την εφαρμογή ανοιχτή
   μέχρι να γράψει «Συνδέθηκες».

Τα στοιχεία μένουν μόνο στη συσκευή.

## Άδειες στο στικ (adb)
Το Android TV κρύβει τις ρυθμίσεις, οπότε μπαίνουν με adb από το κινητό:

```
appops set gr.piso.traktstick2 ACCESS_RESTRICTED_SETTINGS allow
settings put secure enabled_accessibility_services gr.piso.traktstick2/gr.piso.traktstick.ScreenTextService
settings put secure accessibility_enabled 1
cmd notification allow_listener gr.piso.traktstick2/gr.piso.traktstick2.WatchListenerService
```

Αν η εγκατάσταση μπλοκάρει σιωπηλά, κλείσε προσωρινά το Play Protect
(Ρυθμίσεις → Ασφάλεια → Σάρωση εφαρμογών με το Play Protect).
