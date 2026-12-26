# Guide d'installation assistée par IA (Automatique en priorité, guidé en fallback)

Ce guide permet à un assistant IA (Gemini, Claude, Codex, Antigravity, Cursor…) de **réaliser un maximum d'étapes automatiquement via ADB** sur le smartphone Samsung Galaxy de l'utilisateur, en ne basculant vers des **instructions manuelles courtes (fallback)** que lorsqu'une confirmation système/utilisateur est strictement nécessaire.

> **Règle de fonctionnement** : l'utilisateur garde son appareil déverrouillé et donne son accord explicite au début de la session. L'IA ne demande jamais de code PIN / mot de passe et ne désactive pas le verrouillage de l'écran.

---

## Stratégie en 2 niveaux

1. **Priorité — Mode Automatique (ADB)** : l'IA enchaîne elle-même la détection, la compilation, le téléchargement des releases officielles, l'installation des APK, l'ouverture des applications, la vérification d'écran (`uiautomator dump` / `screencap`), le redémarrage de `One UI Home` et le contrôle des logs.
2. **Fallback — Mode Guidé (1 clic humain)** : uniquement si une étape ne peut pas être automatisée (déverrouillage initial, popup d'autorisation USB/root, activation du gestionnaire root ou d'un interrupteur protégé dans Vector / KernelSU Next), l'IA ouvre directement la bonne application à l'écran et indique en **1 phrase** exactement où appuyer, puis reprend automatiquement la suite.

---

## Procédure pas à pas pour l'IA

### Étape 1 — Connexion & diagnostic automatique
```bash
adb devices
adb shell getprop ro.product.model
adb shell getprop ro.build.version.release
adb shell pm path com.sec.android.app.launcher
adb shell "su -c id" 2>&1
```
- **Fallback** : si aucun appareil n'apparaît ou affiche `unauthorized`, demander à l'utilisateur de brancher le câble USB (ou d'activer le débogage sans fil) et d'accepter la popup sur son téléphone.

### Étape 2 — Vérification de l'environnement Root & Vector / LSPosed
- **Si `su -c id` renvoie `uid=0(root)`** : passer directement à l'étape 3.
- **Fallback (si non rooté)** :
  1. Vérifier si les APK nécessaires (**[KernelSU Next](https://github.com/KernelSU-Next/KernelSU-Next)**, **Vector / LSPosed**, ou APK locaux déjà présents dans le dossier Téléchargements de l'utilisateur) sont installés ; sinon les installer automatiquement via `adb install -r`.
  2. Lancer l'application concernée sur le téléphone (`adb shell monkey -p <package> 1`) et indiquer en une phrase à l'utilisateur sur quoi appuyer pour activer son environnement root et Vector, puis attendre sa confirmation.

### Étape 3 — Demander à l'utilisateur quels modules il souhaite (OBLIGATOIRE avant d'installer)
Avant de compiler/installer les modules, **présente toujours ce récapitulatif court à l'utilisateur et demande-lui lesquels il veut installer/activer** (ex. « Tous » ou une sélection par numéros) :

- **Suite principale — Fluid Lock** *(1 seule appli façon Good Lock qui regroupe 5 modules activables séparément)* :
  1. **Fluid Motion 2.1** — 18 presets d'animations de déverrouillage, retour vers appli et volet rapide (iOS, Pixel, HyperOS, ColorOS, One UI + styles originaux).
  2. **PageFlow 1.1** — 10 transitions 3D/fluides au changement de page sur l'écran d'accueil et le tiroir d'applis.
  3. **VerticalStack 1.3** — Piles de widgets verticales façon iOS Smart Stack avec 8 animations et indicateur sur le bord droit.
  4. **TaskFlow 1.0** — 10 animations 3D pour le Task Changer (Applis récentes).
  5. **ChargeFlow 1.0** — 10 paires d'animations de charge 120 Hz différentes en Filaire (USB-C) et en Sans fil (bobine centrale), avec mix & match et aperçu live.
  6. **Font Studio** — Changement de police système en 1 clic via root (6 polices incluses + import `.ttf/.otf`, sans flasher de ZIP).
  7. **Power Menu** — Ajoute un bouton **Soft Reboot** natif (avec confirmation 2 clics) dans le menu Éteindre / Redémarrer Samsung pour redémarrer l'interface sans perdre le temp-root.

- **Modules complémentaires optionnels** *(sources officielles dans [RECOMMENDED_MODULES.md](RECOMMENDED_MODULES.md))* :
  8. **OneFluid** (`https://t.me/claixsmodule`) — Horloge animée lockscreen → accueil façon ColorOS (*Fluid Clock* avec profondeur IA) et pop-ups liquides *Milk / Glass*.
  9. **Dynamic Island** (`https://github.com/sampple-korea/dynamicisland`) — Remplace la capsule Now Bar par une Dynamic Island interactive style ColorOS / HyperOS.
  10. **One UI X** (`https://github.com/SoClear/OneUIX`) — Extension complète pour débloquer des réglages avancés One UI (barre d'état, panneau rapide, AOD, icônes en couleur).
  11. **MyColourfulGesture** (`https://github.com/cq61tech/MyColourfulGesture`) — Personnalise la barre de navigation gestuelle (couleurs, dégradés, taille, opacité, forme).
  12. **PrismLock** (`https://github.com/AurelioMo/prismlock`) — Personnalise l'icône et les animations tactiles du capteur d'empreinte Samsung.

*(Note : si l'utilisateur choisit OneFluid et Dynamic Island, lui signaler d'éviter d'activer deux îlots dynamiques en même temps.)*

### Étape 4 — Compilation & installation automatique des modules choisis
1. **Installer Fluid Lock** (si choisi) :
```bash
# Compiler Fluid Lock (ou utiliser l'APK release déjà présent)
gradle assembleRelease
# (fallback sans keystore : gradle assembleDebug)

# Installer automatiquement sur le téléphone
adb install -r app/build/outputs/apk/release/app-release.apk
```
Si d'anciennes applis individuelles remplacées par **Fluid Lock** sont encore installées, les nettoyer automatiquement :
```bash
for pkg in dev.flexy.fluidmotion dev.flexy.pageflow dev.flexy.verticalstack dev.flexy.fontstudio; do
  adb uninstall "$pkg" 2>/dev/null || true
done
```

2. **Installer uniquement les modules complémentaires demandés par l'utilisateur** :
   - Télécharger le dernier APK depuis les GitHub Releases officielles (pour Dynamic Island, One UI X, MyColourfulGesture, PrismLock) ou utiliser l'APK local fourni par l'utilisateur (ex. `OneFluid.apk`), puis installer via :
```bash
adb install -r <module.apk>
```

### Étape 5 — Activation des modules dans Vector / LSPosed
- **Priorité (automatique si possible)** : ouvrir le gestionnaire Vector / LSPosed sur le téléphone et vérifier l'état des modules.
- **Fallback (si confirmation humaine requise)** : laisser l'écran Vector ouvert et dire simplement à l'utilisateur :
  > *« Onglet **Modules** → active **Fluid Lock** (vérifie que **One UI Home** et **Interface système** sont cochés) ainsi que tes autres modules, puis dis-moi **c'est bon**. »*

### Étape 6 — Rechargement, ouverture du Hub & vérification automatique
```bash
# Redémarrer One UI Home pour charger Fluid Motion, PageFlow, VerticalStack et TaskFlow
adb shell am force-stop com.sec.android.app.launcher

# Ouvrir le Hub Fluid Lock sur le téléphone
adb shell am start -n dev.flexy.fluidlock/.HubActivity

# Vérifier les logs (0 crash)
adb logcat -d | grep -iE "FluidLock|FluidMotion|PageFlow|VerticalStack|TaskFlow" | tail -n 40
```
- Confirmer à l'utilisateur que les modules `One UI Home` sont actifs en direct.
- Préciser qu'un **Soft Reboot** est uniquement nécessaire une fois pour activer les hooks `SystemUI` (volet rapide de Fluid Motion et modules `SystemUI`), et qu'il suffit d'accepter la popup root dans **KernelSU Next** lors de la première utilisation de **Font Studio**.
