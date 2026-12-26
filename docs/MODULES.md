# Guide détaillé des modules — Fluid Lock

Tous les modules LSPosed de **Fluid Lock** sont isolés dans des blocs `try/catch` afin de garantir qu'aucune mise à jour de One UI ne puisse faire crasher `SystemUI` ou `One UI Home`. Les réglages sont synchronisés en temps réel via des `ContentProvider` internes (`content://dev.flexy.fluidlock.<module>.settings`).

---

## 1. Fluid Motion 2.1 (`dev.flexy.fluidmotion`)
Animations fluides pour **3 moments clés** :
- **UnlockFlyIn** : arrivée des icônes et widgets sur l'écran d'accueil au déverrouillage (`com.sec.android.app.launcher`).
- **AppUnlock** : transition d'apparition lorsqu'on déverrouille directement sur une application ouverte.
- **ShadeFlyIn** : arrivée des tuiles et cartes du volet rapide / notifications (`com.android.systemui`).

**Contenu :**
- **5 presets inspirés d'OS** : `Apple iOS`, `Google Pixel`, `Xiaomi HyperOS`, `ColorOS / OxygenOS`, `One UI Enhanced`.
- **5 presets originaux** : `Radial Ripple`, `Diagonal Cascade`, `Depth Warp`, `Elastic Pop`, `Stealth Snap`.
- **8 presets spectaculaires** avec effets spéciaux (spirale, vague, inclinaison 3D, etc.).
- **Réglages fins** par section : modèle d'animation (`Spring`, `Cubic Bézier`, `Decelerate`, `Overshoot`), raideur (*Stiffness*), amortissement (*Damping*), direction/origine, ordre d'apparition, échelle, translation X/Y, rotation initiale, opacité et sauvegarde de presets personnalisés.

---

## 2. PageFlow 1.1 (`dev.flexy.pageflow`)
Ajoute des transitions 3D et fluides lors du changement de page sur **l'écran d'accueil** (`WorkspaceFastRecyclerView`) et/ou le **tiroir d'applications** (`ApplistFastRecyclerView`).

**10 animations incluses :**
1. **Cube 3D (Extérieur)**
2. **Cube 3D (Intérieur)**
3. **Depth Stack (Cartes)**
4. **Roue / Carrousel**
5. **Accordéon**
6. **Flip 3D (Retournement)**
7. **Zoom Profond**
8. **Moulinet (Windmill)**
9. **Tablette 3D**
10. **Vague Parallaxe**

**Réglages :** intensité de l'effet (30 % – 180 %), fondu au passage, activation indépendante pour l'écran d'accueil et le tiroir d'applis. Le calcul s'appuie directement sur `pageScrolls` et réinitialise les pivots au repos pour éviter tout décentrage.

---

## 3. VerticalStack 1.3 (`dev.flexy.verticalstack`)
Transforme les piles de widgets One UI (`StackedWidgetFastRecyclerView`) en **piles verticales façon iOS Smart Stack** tout en conservant nativement la boucle infinie, le retour haptique, la sauvegarde de la page courante et l'édition Samsung.

**Fonctionnement :**
- Un **swipe vertical** sur la pile bloque temporairement l'interception du launcher (`requestDisallowInterceptTouchEvent`) et fait défiler les widgets de haut en bas.
- Un **swipe horizontal** sur la pile est laissé à One UI Home pour changer de page d'accueil normalement.
- L'indicateur de points (`PageIndicatorView`) peut être pivoté à 90° sur le bord droit du widget comme sur iPhone.

**8 animations incluses :** *iOS Smart Stack, Rouleau 3D (Barrel), Cartes Empilées (Deck), Cube 3D Vertical, Retournement 3D (Flip), Accordéon Vertical, Zoom Parallaxe, Glissement Pur*.

---

## 4. TaskFlow 1.0 (`dev.flexy.taskflow`)
Anime les cartes d'applications (`TaskView` / `DeskTaskView`) dans le **Task Changer** (écran des applis récentes de One UI Home), compatible avec les différents styles du multitâche Samsung.

**10 animations incluses :** *CoverFlow 3D, Roue / Carrousel, Cascade Profonde, Cube 3D, Arche Inversée, Perspective Tilt, Zoom Focus, Vague Fluide, Flip 3D, Accordéon 3D*.

**Réglages :** intensité (30 % – 180 %), taille des cartes voisines (65 % – 100 %), opacité des cartes voisines (25 % – 100 %). Les gestes de fermeture vers le haut (*swipe-to-dismiss*) sont préservés sans interférence.

---

## 5. Font Studio (`dev.flexy.fontstudio`)
Permet de changer la police entière du téléphone en **1 clic**, sans créer ni flasher un module ZIP par police :
- Aperçu interactif en direct (mini horloge lockscreen, notification, texte libre, curseur de taille).
- **6 polices intégrées** dans `app/src/main/assets/fonts/` : `Plus Jakarta Sans`, `Inter`, `Manrope`, `Outfit`, `Sora`, `Space Grotesk`.
- **Import libre** de n'importe quel fichier `.ttf` ou `.otf` depuis le téléphone.
- Maintient un seul dossier systemless `/data/adb/modules/fluidlock_font/system/fonts/` géré automatiquement via `su`, avec tentative de `mount --bind` à chaud, restauration 1-clic vers la police Samsung d'origine et option *Soft Reboot*.
