# StaffLogin

Login-Pflicht für Mods, Admins und Owner (Paper 1.21+, Java 21). Arbeitet mit SMPCore zusammen.

- Wer sich einloggen muss: SMPCore-Ränge aus `required-ranks` (Standard: mod, srmod, admin, sradmin, owner), alle OPs, alle mit `stafflogin.required`.
- Erstes Mal: `/register <Passwort> <Passwort>`, danach `/login <Passwort>`. `/changepassword <alt> <neu>`, `/logout`.
- Bis zum Login: eingefroren, blind, unverwundbar, kein Chat, keine Befehle außer /login und /register, keine Inventare, kein Abbauen/Platzieren. Kick nach `timeout-seconds`.
- Fehlversuche: nach `max-attempts` Kick und Sperre (pro Spieler und IP) für `lockout-minutes`.
- Session: gleiche IP innerhalb `session-minutes` = automatisch angemeldet (0 = aus).
- Passwörter: PBKDF2-HMAC-SHA256 mit Salt in `accounts.yml`, Befehle mit Passwörtern werden aus der Konsole/dem Log gefiltert.
- Admin: `/stafflogin status|list|reload|reset <Name>` (reset nur Konsole oder `stafflogin.reset`).
- Protokoll: `plugins/StaffLogin/logins.log`.
- Für andere Plugins: `StaffLogin.isAuthenticated(Player)` und das Event `StaffAuthEvent`.
