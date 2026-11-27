# Dj Ape1 – Android player

Εφαρμογή Android για τον ακροατή του σταθμού. Παίζει το live stream από την πρόσκλησή σου, στο παρασκήνιο και με κλειδωμένη οθόνη, και δείχνει **τίτλο, καλλιτέχνη, άλμπουμ, είδος, εξώφυλλο και key (harmonic)** όσα επιτρέπει ο διαχειριστής του σταθμού. Έχει το logo και τα χρώματα του player (σκοτεινό και φωτεινό θέμα).

> **Σημαντικό:** ο κώδικας γράφτηκε χωρίς να μπορεί να μεταγλωττιστεί εκεί που δημιουργήθηκε (δεν υπήρχε Android SDK ούτε πρόσβαση στα αποθετήρια της Google). Δεν έχει δοκιμαστεί σε συσκευή. Αν το πρώτο build στο GitHub βγάλει σφάλμα, στείλε μου το κόκκινο μήνυμα από το Actions και το διορθώνω.

## Compile στο GitHub (χωρίς να εγκαταστήσεις τίποτα)

1. Φτιάξε **ιδιωτικό** αποθετήριο στο github.com (π.χ. `djape1-player`).
2. Ανέβασε **όλα τα περιεχόμενα** αυτού του φακέλου στη ρίζα του αποθετηρίου. Το `.github/workflows/build-apk.yml` πρέπει να είναι στη θέση `.github/workflows/`. (Στο «Add file → Upload files» σύρε τους φακέλους. Το κρυφό `.github` συχνά χάνεται στο σύρσιμο· αν λείπει, φτιάξε το αρχείο από «Add file → Create new file» με το όνομα `.github/workflows/build-apk.yml` και επικόλλησε το περιεχόμενο.)
3. Πήγαινε στην καρτέλα **Actions**. Το build ξεκινά μόνο του με κάθε αλλαγή (ή πάτα «Build APK → Run workflow»). Κρατά περίπου 3–6 λεπτά.
4. Όταν γίνει πράσινο, άνοιξε το run και κατέβασε από το **Artifacts** το `DjApe1-debug-apk` (zip με το `app-debug.apk`).
5. Στείλε το `.apk` στο κινητό. Επιτρέψε «Εγκατάσταση από άγνωστες πηγές» για την εφαρμογή που το ανοίγει. Το debug APK είναι κανονικά λειτουργικό και υπογράφεται αυτόματα με debug κλειδί.

## Υπογεγραμμένο release APK (προαιρετικό)

Χρειάζεται όταν θέλεις το ίδιο κλειδί για μελλοντικές ενημερώσεις ή μικρότερο αρχείο.

1. Φτιάξε keystore (μία φορά, σε υπολογιστή με Java):
   ```
   keytool -genkeypair -v -keystore release.jks -alias djape1 -keyalg RSA -keysize 2048 -validity 10000
   ```
   Κράτα το `release.jks` και τους κωδικούς σε ασφαλές μέρος. Αν τα χάσεις, δεν θα μπορείς να ενημερώσεις την εφαρμογή πάνω από την παλιά.
2. Μετατροπή σε κείμενο: Linux/macOS `base64 -w0 release.jks`, Windows PowerShell `[Convert]::ToBase64String([IO.File]::ReadAllBytes("release.jks"))`.
3. Στο GitHub: **Settings → Secrets and variables → Actions → New repository secret**, φτιάξε:
   - `KEYSTORE_BASE64` (το κείμενο του βήματος 2)
   - `KEYSTORE_PASSWORD`
   - `KEY_ALIAS` (π.χ. `djape1`)
   - `KEY_PASSWORD` (αν είναι ίδιος με το KEYSTORE_PASSWORD, μπορείς να βάλεις τον ίδιο)
4. Τρέξε ξανά το workflow. Θα βγει και το artifact `DjApe1-release-apk`.

**Μην ανεβάσεις ποτέ το `.jks` στο αποθετήριο.** Το `.gitignore` το αποκλείει.

## Χρήση

1. Άνοιξε την εφαρμογή και επικόλλησε τον **σύνδεσμο πρόσκλησης** που σου έστειλε ο διαχειριστής (μορφή `https://όνομα.duckdns.org/l/…`). Αν πατήσεις τον σύνδεσμο στο κινητό και ανοίξει στην εφαρμογή, αποθηκεύεται μόνος του. Δουλεύει και με το stream URL (`…/s/….mp3`).
2. Πάτα **Άκου τώρα**. Στην ειδοποίηση και στην οθόνη κλειδώματος φαίνονται τα στοιχεία του κομματιού και το εξώφυλλο.
3. Αν η σύνδεση πέσει, η εφαρμογή ξαναδοκιμάζει μόνη της (έως 6 φορές).

Η πρόσκληση πρέπει να είναι **HTTPS** (το Caddy του διακομιστή το εξασφαλίζει). Απλό `http://` δεν επιτρέπεται από το Android για εξωτερικές διευθύνσεις.

## Τι περιέχει

```
app/src/main/java/com/djape1/player/
  MainActivity.kt    οθόνη: logo, εξώφυλλο, στοιχεία, key, κουμπί, ένταση, θέμα
  PlayerService.kt   ExoPlayer σε foreground service, MediaSession, ειδοποίηση
  Api.kt             ανάγνωση /n/<κωδικός>, εξώφυλλο /c/<κωδικός>, ανάλυση συνδέσμου
  Prefs.kt, App.kt   αποθήκευση πρόσκλησης και θέματος
app/src/main/res/    χρώματα (φωτεινό/σκοτεινό), εικονίδια από το logo, layout
.github/workflows/   build-apk.yml
```

Στοιχεία: `applicationId com.djape1.player`, minSdk 24 (Android 7), targetSdk 34, Kotlin 1.9.23, AGP 8.3.2, Gradle 8.7, JDK 17, media3-exoplayer 1.3.1.

## Αλλαγή ονόματος, εικονιδίου ή εκδόσεων

- Όνομα: `app/src/main/res/values/strings.xml`.
- Έκδοση: `versionCode` και `versionName` στο `app/build.gradle.kts` (ανέβαζε το versionCode σε κάθε νέα έκδοση).
- Logo στην εφαρμογή: `app/src/main/res/drawable-nodpi/logo.jpg`. Εικονίδιο: τα αρχεία `mipmap-*/ic_launcher*.png`.
