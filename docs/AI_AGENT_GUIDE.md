# Guide d'installation assistée par IA (via ADB)

Ce guide explique comment un assistant IA (Claude, Gemini, Antigravity, Codex, etc.) peut **compiler, installer, configurer et vérifier Fluid Lock via ADB** sur un smartphone Samsung Galaxy compatible, de manière sûre et reproductible.

> **Règle de sécurité importante** : l'IA ne doit **jamais** demander le code PIN / mot de passe de l'utilisateur, ni désactiver le verrouillage de l'écran, ni automatiser d'exploit système. Toutes les actions sensibles (déverrouillage de l'écran, activation du root, autorisation dans Vector / KernelSU Next) doivent être effectuées **directement par l'utilisateur** sur l'appareil.

---

## 1. Prérequis officiels (où les trouver)

Avant que l'IA n'installe **Fluid Lock**, l'utilisateur doit disposer d'un environnement root + LSPosed fonctionnel sur son Samsung Galaxy :

- **Gestionnaire Root** : [KernelSU Next](https://github.com/KernelSU-Next/KernelSU-Next) (ou Magisk / KernelSU).
- **Framework Xposed (Zygisk)** : **LSPosed** / **Vector** (module Zygisk installé dans le gestionnaire root).
- **Débogage USB ou Débogage sans fil** activé dans *Paramètres → Options de développement*.

---

## 2. Procédure étape par étape pour l'IA

### Étape 1 — Vérifier la connexion ADB
Demander à l'utilisateur de brancher le téléphone en USB (ou d'activer le débogage sans fil) et de déverrouiller son écran lui-même.

```bash
adb devices
```
L'appareil doit apparaître à l'état `device`.

### Étape 2 — Vérifier l'environnement (One UI & Root)
```bash
# Modèle et version Android
adb shell getprop ro.product.model
adb shell getprop ro.build.version.release

# Vérifier que One UI Home est bien présent
adb shell pm path com.sec.android.app.launcher
```

### Étape 3 — Compiler Fluid Lock
```bash
gradle assembleRelease
# ou en Debug si aucun keystore .jks n'est configuré :
gradle assembleDebug
```
*(Voir [BUILD.md](BUILD.md) pour la configuration de `local.properties` et du keystore.)*

### Étape 4 — Installer l'APK et ouvrir le Hub
```bash
adb install -r app/build/outputs/apk/release/app-release.apk
adb shell am start -n dev.flexy.fluidlock/.HubActivity
```

### Étape 5 — Activation du module dans Vector / LSPosed (action utilisateur)
Demander à l'utilisateur de faire les 3 gestes suivants sur son téléphone :
1. Ouvrir **Vector / LSPosed** → onglet **Modules**.
2. Activer **Fluid Lock**.
3. Vérifier que le **scope** contient :
   - `One UI Home` (`com.sec.android.app.launcher`)
   - `Interface système` (`com.android.systemui`)

### Étape 6 — Recharger One UI Home et vérifier les logs
Une fois que l'utilisateur confirme que le module est activé dans Vector :

```bash
# Redémarrer uniquement One UI Home (sans redémarrer le téléphone)
adb shell am force-stop com.sec.android.app.launcher
```
*(Pour les effets du volet rapide dans `SystemUI`, demander à l'utilisateur de faire un Soft Reboot s'il le souhaite.)*

Vérifier ensuite que tous les hooks se sont bien chargés sans erreur :
```bash
adb logcat -d | grep -iE "FluidLock|FluidMotion|PageFlow|VerticalStack|TaskFlow" | tail -n 40
```

---

## 3. Dépannage rapide

| Symptôme | Solution |
| :--- | :--- |
| `adb devices` affiche `unauthorized` | Demander à l'utilisateur d'accepter la popup d'empreinte RSA sur l'écran du téléphone. |
| Les animations ne se déclenchent pas | Vérifier dans Vector que **Fluid Lock** est coché avec le scope `One UI Home` (+ `SystemUI`), puis relancer `adb shell am force-stop com.sec.android.app.launcher`. |
| Doublon d'animations | Désactiver ou désinstaller les anciens modules individuels (`FluidMotion`, `PageFlow`, `VerticalStack`) si installés séparément. |
| **Font Studio** indique *Root requis* | Demander à l'utilisateur d'accorder l'accès super-utilisateur à **Fluid Lock** dans KernelSU Next. |
