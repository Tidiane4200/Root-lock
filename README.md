# Root-Lock (Fluid Lock)

[![Android](https://img.shields.io/badge/Android-15%20%E2%80%94%2017-3DDC84?logo=android&logoColor=white)](https://developer.android.com)
[![One UI](https://img.shields.io/badge/Samsung-One%20UI%208%20%2F%209-1428A0)](https://www.samsung.com)
[![LSPosed](https://img.shields.io/badge/LSPosed%20%2F%20Vector-API%2093+-8B5CF6)](https://github.com/LSPosed/LSPosed)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

**Fluid Lock** est une suite de personnalisation **tout-en-un façon Samsung Good Lock** conçue pour **Samsung One UI (testée sur Galaxy S23 — One UI 9 / Android 17)** avec **LSPosed / Vector** et **KernelSU Next**.

Une seule application, un seul module LSPosed à activer, **aucune permission réseau ni stockage superflue**, et des réglages appliqués **en direct** sans redémarrer ton téléphone.

---

## Sommaire

- [Modules inclus](#modules-inclus)
- [Prérequis](#prérequis)
- [Installation rapide](#installation-rapide)
- [Architecture du dépôt](#architecture-du-dépôt)
- [Compiler depuis les sources](#compiler-depuis-les-sources)
- [Documentation détaillée](#documentation-détaillée)
- [Licence](#licence)

---

## Modules inclus (Suite v3.2 — 16 modules + Presets Globaux)

Une **barre de 6 Presets Globaux** en haut du Hub (*iOS 26 Glass, HyperOS Pro, Pixel Expressive, ColorOS / Oxygen, Cyber 3D, Ultra Minimal*) permet d'harmoniser les modules animés en un seul clic.

| Module | Catégorie | Description | Cible |
| :--- | :--- | :--- | :--- |
| **AppLaunchFX 1.0** | Make Up | **6 styles & vitesses d'ouverture d'applis** (*HyperOS Ressort, iOS Fluide, Ultra Snappy, Cinéma Fondu, Élastique Pop, Glissement Zoom*) + retour ressort sur les icônes et aperçu interactif. | `One UI Home` |
| **SoundFX 1.0** | System FX | **5 packs de sons système synthétisés 44,1 kHz** (*Apple iOS, Nothing OS, Google Pixel, Cyber Sci-Fi, Zen Bois & Verre*) au verrouillage, déverrouillage, charge et capture d'écran + écoute en direct. | `SystemUI` |
| **TodayFlow 1.0** | Make Up | Remplace Google Discover (page `-1`, swipe droite depuis la page 0) par une **Vue Aujourd'hui façon iPhone** : fond flouté/verre dépoli + liste verticale défilable de **vrais widgets Android** redimensionnables et réorganisables. | `One UI Home` |
| **Fluid Motion 2.1** | Make Up | **18 presets d'animations** (iOS, Pixel, HyperOS, ColorOS, One UI + 13 styles originaux & spectaculaires) pour le déverrouillage, le retour vers appli et le volet rapide, avec réglages fins en direct. | `One UI Home` + `SystemUI` |
| **PageFlow 1.1** | Make Up | **10 animations 3D et fluides** au changement de page sur l'écran d'accueil et le tiroir d'applications (Cube 3D, Depth Stack, Roue, Accordéon, Flip 3D, Zoom, Moulinet, Tablette, Vague). | `One UI Home` |
| **VerticalStack 1.3** | Make Up | Transforme les piles de widgets Samsung en **piles verticales façon iOS Smart Stack** avec **8 styles d'animation**, boucle infinie corrigée, indicateur vertical sur le bord droit et swipe horizontal libre pour changer de page. | `One UI Home` |
| **TaskFlow 1.1** | Make Up | **10 animations 3D anti-glitch pour le Task Changer** (Applis récentes) : CoverFlow 3D, Roue, Cascade Profonde, Cube 3D, Arche, Perspective Tilt, Zoom Focus, Vague, Flip 3D, Accordéon. | `One UI Home` |
| **FolderFlow 1.0** | Make Up | **6 animations d'ouverture de dossiers** One UI Home (iOS Pop Élastique, Vague & Blur, Flip 3D, Cascade Zoom, Élévation Fluide, Stealth Snap) avec aperçu interactif. | `One UI Home` |
| **ChargeFlow 2.0** | System FX | **10 paires d'animations de charge cinématiques 120 Hz** (bloom radial GPU, éclair vectoriel, particules fluides) distinctes en **Filaire USB-C** et **Sans fil** + aperçu plein écran en 1 clic. | `SystemUI` |
| **VolumeFlow 1.0** | System FX | **Panneau de volume 120 Hz personnalisé** (6 styles : *iOS 26 Liquid Glass, HyperOS Pilule Élastique, Barre Haute Minimal, Nothing Matrix, Neon Cyber Glow, Samsung Glass+*) avec glissement tactile en direct. | `SystemUI` |
| **ScreenFX 1.0** | System FX | **6 effets d'allumage / extinction d'écran** (*Onde Bouton Power Pixel, Vieille TV CRT, Rideau Cinéma, Iris Circulaire, Aurore Flash, Halo Radial*). | `SystemUI` |
| **BackFlow 1.0** | System FX | **Flèche de geste Retour personnalisée** (6 styles : *Liquid Glass, Pixel Expressive, iOS Chevron, Neon Glow, Point Minimal, Arc Aurore*), 6 couleurs, taille et vibration au déclenchement. | `SystemUI` |
| **SnapFlow 1.0** | System FX | **5 animations de capture d'écran** (*Apple Intelligence Glow arc-en-ciel, Obturateur Cinéma, Flash Polaroid, Bordure Néon Pulse, Onde Liquide*). | `SystemUI` |
| **HapticFlow 1.0** | System FX | **Micro-vibrations Taptic** (Léger / Moyen / Sec) déclenchées au changement de page, tiroir d'applis, ouverture de dossier, palier de volume, déverrouillage et branchement chargeur. | `One UI Home` + `SystemUI` |
| **Font Studio** | Life Up | **Changement de police système en 1 clic** (sans créer ni flasher de ZIP par police) avec aperçu interactif, 6 polices intégrées (*Plus Jakarta Sans, Inter, Manrope, Outfit, Sora, Space Grotesk*), import `.ttf/.otf` et restauration Samsung d'origine. | Root (`su` / KernelSU Next) |
| **Power Menu** | Life Up | Ajoute un **bouton Soft Reboot natif** (et un bouton optionnel *One UI Home*) directement dans le menu Éteindre / Redémarrer de Samsung, avec confirmation en 2 clics — idéal pour ne jamais perdre son temp-root. | `SystemUI` + Root (`su`) |

> Plus de détails sur chaque animation et les réglages disponibles dans **[docs/MODULES.md](docs/MODULES.md)**.

---

## Prérequis

- Un smartphone **Samsung Galaxy** sous **One UI 8 / One UI 9** (Android 15 à 17).
- **LSPosed** ou **Vector** (via Magisk / KernelSU / KernelSU Next) pour les 4 modules d'animation.
- **Accès Root (`su`)** pour le changement de police système dans **Font Studio** et le bouton rapide *Redémarrer One UI Home*.

---

## Installation rapide

1. **Installe l'APK** `FluidLock` sur ton téléphone (ou compile-le via [docs/BUILD.md](docs/BUILD.md)).
2. Ouvre **Vector / LSPosed** → onglet **Modules** → active **Fluid Lock**.
3. Vérifie que le **scope** inclut :
   - `One UI Home` (`com.sec.android.app.launcher`)
   - `Interface système` (`com.android.systemui`)
4. Redémarre **One UI Home** (bouton disponible directement dans le Hub **Fluid Lock**) — ou fais un *Soft Reboot* pour activer aussi les effets du volet rapide (`SystemUI`).
5. Ouvre **Fluid Lock** : tous les réglages (styles, presets, intensité, interrupteurs ON/OFF) s'appliquent ensuite **instantanément en direct** grâce aux `ContentProvider` internes.

---

## Architecture du dépôt

```text
Root-lock/
├── app/
│   ├── build.gradle
│   └── src/main/
│       ├── AndroidManifest.xml          # Déclaration du module LSPosed, du Hub et des ContentProviders
│       ├── assets/
│       │   ├── xposed_init              # Point d'entrée LSPosed unifié (UnifiedEntry)
│       │   └── fonts/                   # Polices .ttf intégrées pour Font Studio
│       ├── java/dev/flexy/
│       │   ├── fluidlock/               # HubActivity (interface façon Good Lock) & UnifiedEntry
│       │   ├── fluidmotion/             # Module Fluid Motion 2.1 (UnlockFlyIn, AppUnlock, ShadeFlyIn)
│       │   ├── pageflow/                # Module PageFlow 1.1 (Workspace & App Drawer transitions)
│       │   ├── verticalstack/           # Module VerticalStack 1.3 (StackedWidget vertical + 8 FX)
│       │   ├── taskflow/                # Module TaskFlow 1.0 (Task Changer / Recents 3D FX)
│       │   └── fontstudio/              # Module Font Studio (changement de police 1-clic via su)
│       └── res/                         # Icône vectorielle, scope LSPosed et libellés
├── docs/
│   ├── MODULES.md                       # Guide détaillé des 5 modules et de leur fonctionnement
│   └── BUILD.md                         # Guide complet de compilation et de signature APK
├── build.gradle
├── settings.gradle
├── gradle.properties
├── .gitignore
├── LICENSE
└── README.md
```

---

## Compiler depuis les sources

Le projet est **100 % Java pur (Android SDK + `de.robv.android.xposed:api:82`)**, sans dépendances tierces lourdes, ce qui garantit un APK léger (< 1 Mo) et une compilation rapide (~20 secondes).

```bash
git clone https://github.com/Tidiane4200/Root-lock.git
cd Root-lock
gradle assembleDebug
```

Pour générer une version **Release signée**, suis le guide complet dans **[docs/BUILD.md](docs/BUILD.md)**.

---

## Documentation détaillée

- **[docs/MODULES.md](docs/MODULES.md)** — Liste complète des presets, animations et mécanismes techniques (hooks sécurisés `try/catch`, synchronisation temps réel).
- **[docs/RECOMMENDED_MODULES.md](docs/RECOMMENDED_MODULES.md)** — Modules LSPosed complémentaires recommandés pour One UI (OneFluid, Dynamic Island, One UI X, MyColourfulGesture, PrismLock) avec leurs liens officiels.
- **[docs/BUILD.md](docs/BUILD.md)** — Prérequis JDK/SDK, génération de keystore `.jks` et installation ADB.
- **[docs/AI_AGENT_GUIDE.md](docs/AI_AGENT_GUIDE.md)** — Guide étape par étape pour qu'une IA compile, installe et vérifie Fluid Lock via ADB de manière sûre.

---

## Licence

Ce projet est distribué sous licence **MIT** — voir le fichier [LICENSE](LICENSE) pour plus de détails.
