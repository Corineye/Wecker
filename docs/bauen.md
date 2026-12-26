# Bauen, testen, signieren

GitHub baut bei jedem Pull Request die App (`.github/workflows/bauen.yml`) und lässt sie in Android-Emulatoren klingeln:
bei dunklem Bildschirm, nach dem Schlummern, mit Code und nach einem Neustart mit gesperrtem Handy. Bildschirmfotos in
mehreren Handygrößen liegen danach bei den Artefakten des Laufs.

Lokal: `./gradlew assembleDebug testDebugUnitTest` (Android SDK und JDK 17 oder neuer nötig).

## Signatur

Android installiert Updates nur, wenn sie mit demselben Schlüssel signiert sind. Der Schlüssel gehört **nicht** in dieses
öffentliche Repo, denn damit könnte jeder ein gefälschtes Update bauen. GitHub erzeugt deshalb eine unsignierte
`app-release-unsigned.apk`, die danach außerhalb signiert wird:

```
apksigner sign --ks wecker.jks --out Wecker-1.0.0.apk app-release-unsigned.apk
```

Geht der Schlüssel verloren, muss die App einmal deinstalliert werden, und alle Wecker sind weg.

Für jede neue Version `versionCode` und `versionName` in `app/build.gradle.kts` erhöhen.
