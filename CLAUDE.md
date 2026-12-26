# CLAUDE.md — Instructions pour Claude Code

Ce dépôt contient **Fluid Lock** (`dev.flexy.fluidlock`), une suite de personnalisation façon Samsung Good Lock pour **Samsung Galaxy sous One UI 8 / One UI 9** (testée sur S23 et compatible **S24 / S24 Ultra / S25** — résolution adaptative via `displayMetrics.density`).

## Quand l'utilisateur demande d'installer / configurer son Samsung Galaxy
Suis la procédure complète de **[docs/AI_AGENT_GUIDE.md](docs/AI_AGENT_GUIDE.md)** :
1. **Mode Automatique en priorité via ADB** :
   - Détecte le téléphone (`adb devices`), son modèle et sa version One UI.
   - Vérifie le root (`adb shell "su -c id"`).
   - **Avant d'installer les modules**, présente à l'utilisateur la liste claire (avec une courte description de chaque module) des modules inclus dans **Fluid Lock** et des **modules complémentaires optionnels**, puis demande-lui lesquels il souhaite installer/activer.
   - Compile **Fluid Lock** (`gradle assembleDebug` ou `gradle assembleRelease` — voir [docs/BUILD.md](docs/BUILD.md)) et installe l'APK via `adb install -r`.
   - Télécharge et installe uniquement les modules complémentaires choisis par l'utilisateur (voir **[docs/RECOMMENDED_MODULES.md](docs/RECOMMENDED_MODULES.md)** ou ses APK locaux).
   - Redémarre `One UI Home` (`adb shell am force-stop com.sec.android.app.launcher`), lance `dev.flexy.fluidlock/.HubActivity` et vérifie l'absence d'erreur dans `adb logcat`.
2. **Fallback guidé (1 phrase)** :
   - Ne demande jamais de code PIN / mot de passe et ne désactive pas le verrouillage d'écran.
   - Pour les étapes demandant un clic humain (déverrouillage, popup USB, activation root / Vector / scope `One UI Home` + `Interface système`), ouvre l'appli correspondante sur le téléphone et donne une consigne courte en 1 phrase.

## Architecture rapide du code
- `dev.flexy.fluidlock.HubActivity` : Hub principal façon Good Lock (seule icône dans le tiroir d'applis).
- `dev.flexy.fluidlock.UnifiedEntry` : point d'entrée LSPosed unique (`assets/xposed_init`).
- `dev.flexy.fluidmotion` : animations déverrouillage / retour appli / volet rapide (18 presets).
- `dev.flexy.pageflow` : 10 transitions 3D au changement de page (Accueil + Tiroir).
- `dev.flexy.verticalstack` : piles de widgets verticales façon iOS Smart Stack (8 styles).
- `dev.flexy.taskflow` : 10 animations 3D pour le Task Changer (Applis récentes).
- `dev.flexy.chargeflow` : 10 paires d'animations de charge 120 Hz (Filaire USB-C & Sans fil) avec aperçu live et overlay `SystemUI`.
- `dev.flexy.fontstudio` : changement de police système en 1 clic via `su` (6 polices intégrées + import `.ttf/.otf`).
- `dev.flexy.powermenu` : ajoute un bouton **Soft Reboot** natif (et optionnellement *One UI Home*) dans le menu Alimentation Samsung (`SamsungGlobalActionsPresenter`).

## Règles de développement
- Zéro dépendance externe lourde : Java 17 + Android SDK + `compileOnly 'de.robv.android.xposed:api:82'` uniquement.
- Envelopper tout hook Xposed dans un `try/catch (Throwable)` pour ne jamais faire crasher `SystemUI` ni `One UI Home`.
- Ne jamais commiter de keystore (`*.jks`) ni de fichiers `build/` / `local.properties`.
