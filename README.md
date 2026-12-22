# Trakt Stick

Εφαρμογή για Xiaomi TV Stick που καταγράφει στο Simkl ό,τι βλέπεις.

## Τι κάνει
- **Magenta TV / Cosmote TV:** διαβάζει από την οθόνη του player τον τίτλο, τη
  θέση και τη διάρκεια. Στο 80% ψάχνει τον τίτλο στο Simkl και, αν βρεθεί
  σίγουρο ταίριασμα, το καταγράφει ως είδες (history). Για σειρές χρειάζεται
  σεζόν/επεισόδιο στην οθόνη περιγραφής.
- **Netflix:** ο τίτλος είναι εικόνα, οπότε στην οθόνη περιγραφής τραβάει
  screenshot και κάνει OCR (ML Kit, μέσα στη συσκευή). Προς το παρόν μόνο
  καταγράφει το κείμενο στο log, δεν στέλνει στο Simkl.

## Σύνδεση Simkl (μία φορά)
1. Στο κινητό/υπολογιστή άνοιξε https://simkl.com/settings/developer και
   φτιάξε εφαρμογή με όνομα `Trakt Stick` (δωρεάν, χωρίς όριο εφαρμογών).
2. Αντίγραψε το **Client ID** στο πεδίο της εφαρμογής στο στικ και πάτα
   **Αποθήκευση**.
3. Πάτα **Σύνδεση Simkl**. Θα δείξει κωδικό PIN. Άνοιξε https://simkl.com/pin
   στο κινητό, βάλε τον κωδικό και επιβεβαίωσε. Κράτα την εφαρμογή ανοιχτή
   μέχρι να γράψει «Συνδέθηκες».

Το Client ID και το token μένουν μόνο στη συσκευή.

## Άδειες στο στικ (adb)
Το Android TV κρύβει τις ρυθμίσεις, οπότε μπαίνουν με adb από το κινητό.
**Μετά από κάθε αναβάθμιση της εφαρμογής τρέξε ξανά και τις τρεις πρώτες
εντολές, με αυτή ακριβώς τη σειρά** (πρώτα το `appops`, αλλιώς οι άλλες δύο
μπορεί να μη πιάσουν και η εφαρμογή θα δείχνει «Οθόνη: ΟΧΙ»):

```
appops set gr.piso.traktstick2 ACCESS_RESTRICTED_SETTINGS allow
settings put secure enabled_accessibility_services gr.piso.traktstick2/gr.piso.traktstick.ScreenTextService
settings put secure accessibility_enabled 1
cmd notification allow_listener gr.piso.traktstick2/gr.piso.traktstick.WatchListenerService
```

Αν η εγκατάσταση μπλοκάρει σιωπηλά, κλείσε προσωρινά το Play Protect
(Ρυθμίσεις → Ασφάλεια → Σάρωση εφαρμογών με το Play Protect).
