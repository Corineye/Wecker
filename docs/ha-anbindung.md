# Home-Assistant-Anbindung (vorbereitet, nicht eingebaut)

Heute sendet die App nichts und kann es auch nicht: Die Internet-Berechtigung fehlt im Manifest, und die automatische
Prüfung auf GitHub schlägt fehl, falls eine Bibliothek sie einschleppt.

## Was es schon gibt

`Ereignisse` (`ereignisse/Ereignisse.kt`) meldet an alle angemeldeten Empfänger: `KLINGELT`, `SCHLUMMERT`,
`AUSGESCHALTET`, `VERPASST`, `WACH` (Nachfrage bestätigt), `KEINE_ANTWORT` (klingelt deshalb wieder). Der Verlauf in der App nutzt genau diesen Anschluss. Eine Anbindung ist ein weiterer
`EreignisEmpfaenger`, der in `WeckerApp` angemeldet wird. Fehler darin halten den Wecker nicht auf.

## Regeln für den Einbau

1. Ausgeschaltet, bis der Nutzer sie einrichtet. Der Wecker funktioniert immer auch ohne.
2. Nur im Heimnetz, direkt zu Home Assistant, kein fremder Server.
3. Eigener Webhook oder HA-Benutzer mit möglichst wenig Rechten. Zugangsdaten verschlüsselt mit einem Schlüssel aus dem
   Android Keystore.
4. Gesendet werden nur Ereignisart und Zeitpunkt, der Weckername nur auf Wunsch. Nie Aufgaben oder Codes.
5. Senden im Hintergrund mit kurzer Frist (z. B. 3 s) und ohne lange Warteschlange: Ein Licht, das eine Stunde zu spät
   angeht, hilft niemandem.
6. Vor dem ersten Entsperren nach einem Neustart sind die Zugangsdaten nicht lesbar. Dann wird nichts gesendet.
