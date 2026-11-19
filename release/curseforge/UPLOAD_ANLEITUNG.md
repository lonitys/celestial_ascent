# Celestial Ascent auf CurseForge hochladen

Alles, was du brauchst, liegt in diesem Ordner (`release/curseforge`):

| Datei | Wofür |
|---|---|
| `files/` | die 21 Mod-Dateien (eine pro Minecraft-Version und Loader), siehe Schritt 5 |
| `logo.png` | Projekt-Logo (1024×1024) |
| `banner.png` | Banner oben in der Beschreibung (1920×600) |
| `summary.txt` | Kurzbeschreibung für die Projektliste |
| `description.md` / `description.html` | lange Beschreibung (Englisch) |
| `changelog.md` | Changelog (oberster Abschnitt: 1.1.0) |
| `gallery/` + `gallery_captions.txt` | 33 Screenshots mit Titel und Beschreibung |

CurseForge verlangt Englisch für Titel, Kurzbeschreibung und Beschreibung. Deshalb sind diese Texte englisch. Dass die Mod auch Deutsch kann, steht in der Beschreibung.

---

## 1. Konto

1. Auf <https://www.curseforge.com> mit deinem Konto anmelden (oder eins erstellen). Anzeigename wäre passend: **Lonitys**.
2. Die Autorenkonsole öffnen: <https://authors.curseforge.com>.
3. Falls CurseForge danach fragt, die Autoren-Bedingungen akzeptieren.

## 2. Projekt erstellen

In der Autorenkonsole auf **Create Project** klicken und so ausfüllen:

| Feld | Eintrag |
|---|---|
| Game | **Minecraft** |
| Class | **Mods** |
| Project Name | **Celestial Ascent** |
| Summary | Inhalt von `summary.txt` |
| Description | siehe Schritt 3 |
| Main Category | **Adventure and RPG** |
| Additional Categories | **Armor, Tools, and Weapons**, **Mobs**, **Structures**, **Dimensions** |
| License | **All Rights Reserved** |
| Logo / Avatar | `logo.png` |

Falls die Seite eine Option zu Modpacks oder zur Verteilung über Drittanbieter-Apps anzeigt: **erlaubt lassen**. Sonst können Modpacks und Launcher die Mod nicht laden.

Die Felder für Source, Issues und Wiki darfst du leer lassen.

## 3. Beschreibung mit Banner

Im Beschreibungsfeld steht ganz oben der Platzhalter `BANNER_IMAGE_URL`. Er muss durch einen echten Bild-Link ersetzt werden:

1. Projekt zuerst mit der Beschreibung **ohne** Banner speichern: die erste Zeile (`![Celestial Ascent](BANNER_IMAGE_URL)`) einfach weglassen.
2. Im Projekt den Tab **Images** öffnen und `banner.png` hochladen. Titel: `Celestial Ascent`.
3. Auf das hochgeladene Bild klicken und dessen Adresse kopieren (Rechtsklick → *Bildadresse kopieren*). Sie beginnt mit `https://media.forgecdn.net/attachments/…`.
4. Die Beschreibung bearbeiten und das Banner als erstes Element einfügen:
   - **Editor im Markdown-Modus:** den ganzen Inhalt von `description.md` einfügen und `BANNER_IMAGE_URL` durch den kopierten Link ersetzen.
   - **Normaler Editor (WYSIWYG):** über den Knopf *Source code* (`<>`) den Inhalt von `description.html` einfügen und auch dort `BANNER_IMAGE_URL` ersetzen.
   - Oder direkt im Editor mit dem Bild-Knopf `banner.png` hochladen. Dann brauchst du den Link gar nicht.

## 4. Screenshots (Galerie)

Im Tab **Images** die Bilder aus `gallery/` in der Reihenfolge der Nummern hochladen. Titel und Beschreibung für jedes Bild stehen in `gallery_captions.txt`.

Das erste Bild (`01_astral_seraph.png`) als **Featured** markieren, falls diese Option angeboten wird. Es erscheint dann als Vorschaubild.

## 5. Die Mod-Dateien hochladen

Im Ordner `files/` liegen 21 Jar-Dateien. Alle haben denselben Inhalt (Version 1.1.0). Jede ist für eine Minecraft-Version und einen Loader gebaut. Jede wird **einzeln** hochgeladen, mit eigenen Einstellungen.

Lade sie in der Reihenfolge der Tabelle hoch, von alt nach neu. Dann steht die neueste Version im Projekt oben.

Für jede Datei: im Projekt **Files → Upload File** öffnen und die Jar hineinziehen.

**Gleich für alle Dateien:**

| Feld | Eintrag |
|---|---|
| Display Name | **Celestial Ascent 1.1.0 (Loader MC-Version)**, zum Beispiel `Celestial Ascent 1.1.0 (NeoForge 1.21.1)` |
| Release Type | **Release** |
| Changelog | Inhalt von `changelog.md`; als Format **Markdown** wählen |
| Environment | **Client** und **Server** |
| Related Projects | **GeckoLib** als **Required Dependency** |

Wähle bei GeckoLib das Projekt von *Gecko*. Der CurseForge-Launcher installiert dann automatisch die passende GeckoLib-Version mit.

**Pro Datei verschieden:**

| # | Datei in `files/` | Game Version ankreuzen | Mod Loader | Java | zusätzlich als Optional Dependency |
|---|---|---|---|---|---|
| 1 | `celestialascent-1.1.0+1.20.1-forge.jar` | 1.20.1 | Forge | 17 | JEI, ProjectE |
| 2 | `celestialascent-1.1.0+1.20.4-forge.jar` | 1.20.4 | Forge | 17 | JEI |
| 3 | `celestialascent-1.1.0+1.20.4-neoforge.jar` | 1.20.4 | NeoForge | 17 | JEI |
| 4 | `celestialascent-1.1.0+1.21.1-forge.jar` | 1.21.1 | Forge | 21 | JEI |
| 5 | `celestialascent-1.1.0+1.21.1-neoforge.jar` | 1.21.1 | NeoForge | 21 | JEI, ProjectE |
| 6 | `celestialascent-1.1.0+1.21.3-forge.jar` | 1.21.3 | Forge | 21 | – |
| 7 | `celestialascent-1.1.0+1.21.3-neoforge.jar` | 1.21.3 | NeoForge | 21 | – |
| 8 | `celestialascent-1.1.0+1.21.4-forge.jar` | 1.21.4 | Forge | 21 | – |
| 9 | `celestialascent-1.1.0+1.21.4-neoforge.jar` | 1.21.4 | NeoForge | 21 | JEI |
| 10 | `celestialascent-1.1.0+1.21.5-forge.jar` | 1.21.5 | Forge | 21 | – |
| 11 | `celestialascent-1.1.0+1.21.5-neoforge.jar` | 1.21.5 | NeoForge | 21 | JEI |
| 12 | `celestialascent-1.1.0+1.21.8-forge.jar` | 1.21.8 | Forge | 21 | – |
| 13 | `celestialascent-1.1.0+1.21.8-neoforge.jar` | **1.21.7 und 1.21.8** | NeoForge | 21 | JEI |
| 14 | `celestialascent-1.1.0+1.21.10-forge.jar` | 1.21.10 | Forge | 21 | – |
| 15 | `celestialascent-1.1.0+1.21.10-neoforge.jar` | 1.21.10 | NeoForge | 21 | JEI |
| 16 | `celestialascent-1.1.0+1.21.11-forge.jar` | 1.21.11 | Forge | 21 | – |
| 17 | `celestialascent-1.1.0+1.21.11-neoforge.jar` | 1.21.11 | NeoForge | 21 | JEI |
| 18 | `celestialascent-1.1.0+26.1.2-forge.jar` | 26.1.2 | Forge | 25 | – |
| 19 | `celestialascent-1.1.0+26.1.2-neoforge.jar` | 26.1.2 | NeoForge | 25 | JEI |
| 20 | `celestialascent-1.1.0+26.2-forge.jar` | 26.2 | Forge | 25 | – |
| 21 | `celestialascent-1.1.0+26.2-neoforge.jar` | 26.2 | NeoForge | 25 | JEI |

**Hinweise:**
- Kreuze nur die Versionen aus der Tabelle an. Jede Datei wurde genau auf diesen Versionen getestet. Nur die NeoForge-1.21.8-Datei läuft zusätzlich auf 1.21.7.
- JEI heißt auf CurseForge **Just Enough Items (JEI)**. Wo in der Tabelle „–“ steht, gibt es für diese Version kein JEI bzw. kein ProjectE. Dann nur GeckoLib verknüpfen.
- Bietet CurseForge beim Feld *Java* die Version 25 noch nicht an, lass das Feld leer.
- Den Haken **NeoForge** nie bei einer Forge-Datei setzen und umgekehrt. Die beiden Loader brauchen jeweils ihre eigene Datei.

Danach jeweils auf **Submit** bzw. **Upload** klicken.

## 6. Prüfung durch CurseForge

- Neue Projekte und Dateien werden von CurseForge-Moderatoren geprüft. Das dauert meist einige Stunden bis wenige Tage. Bis dahin steht das Projekt auf *Under Review*.
- Wird etwas abgelehnt, schreibt CurseForge den Grund dazu. Typisch sind eine fehlende englische Beschreibung oder eine falsche Kategorie. Beides ist hier schon vorbereitet.
- Nach der Freigabe ist die Mod öffentlich und im CurseForge-Launcher zu finden.

## 7. Spätere Updates

Jede Änderung wird zuerst in der Hauptversion (NeoForge 1.21.1) gemacht und getestet. Danach wird sie in alle 21 Versionen übertragen, und jede wird neu gebaut und getestet. Die fertigen Jars landen wieder in `files/`.

Hochladen geht dann automatisch, alle 21 Dateien mit einem Befehl:

Einmalig: API-Token im Author-Portal unter **API Tokens** erstellen und in
`C:\Users\thesk\.gradle\gradle.properties` als `curseforge_token=…` speichern. Die Project ID steht in `upload.json`.

Für jede neue Version:

1. `mod_version` in `gradle.properties` (develop) erhöhen; die Jars in `files/` tragen dieselbe Version im Namen.
2. In `changelog.md` einen neuen Abschnitt **oben** einfügen; die Überschrift muss die neue Version nennen.
3. Prüfen: `python C:\modwork\tools\cf_upload.py C:\modwork\celestial_ascent`
4. Hochladen: dasselbe mit `--upload` am Ende (nur einzelne Dateien: zusätzlich `--only 1.21.1-neoforge`).

`upload.json` enthält die Tabelle aus Schritt 5 (Versionen, Loader, Java, GeckoLib/JEI/ProjectE). Kommt eine neue Minecraft-Version dazu, dort eine Zeile ergänzen.
Das Skript prüft vor dem Hochladen jede Jar (Version, Loader, Minecraft-Bereich in der mods.toml) und den Changelog. Hochgeladene Dateien merkt es sich in `uploaded.json` und lädt keine doppelt hoch. Beschreibung und Bilder ändert es nicht.

## Kurz-Check vor dem Absenden

- [ ] Projektname, Summary und Beschreibung sind auf Englisch
- [ ] Logo hochgeladen
- [ ] Banner-Link in der Beschreibung ersetzt (kein `BANNER_IMAGE_URL` mehr sichtbar)
- [ ] Hauptkategorie und 4 Zusatzkategorien gewählt, Lizenz *All Rights Reserved*
- [ ] Alle 21 Dateien aus `files/` hochgeladen, jede mit der Game Version und dem Loader aus der Tabelle in Schritt 5
- [ ] Bei jeder Datei GeckoLib als *Required* verknüpft, dazu JEI und ProjectE als *Optional*, wo die Tabelle sie nennt
