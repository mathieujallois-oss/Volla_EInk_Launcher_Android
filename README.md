# Meego Update

**Meego Update** — base Project AmiiGo 1.0.62-beta (Harmattan Home), qui remplace l'ancien lanceur MeeGo dans le dépôt `Meego_Update`. Même package Android et même signature stable que MeeGo : installation par-dessus, sans désinstaller. Nom affiché sur le smartphone : **Meego Update**.

---

# Project AmiiGo: Welcome home, friend.

**Harmattan Home** — Nokia N9's MeeGo 1.2 Harmattan home screen, rebuilt for Android.

>[!NOTE]
>**BETA:** Usable, bugs are expected.

<img width="100%" alt="views" src="https://github.com/user-attachments/assets/50fafef3-c533-4f6e-b96e-04970ee49eba" />

## Why it's the most authentic Harmattan launcher

Most "N9-style" launchers are redrawn from screenshots. Harmattan Home isn't. It was built by unpacking the N9's PR1.3 firmware (`DFL61_HARMATTAN_40.2012.21-3`) and taking the real thing apart.

- **Layouts, sizes and timings** come straight from the N9 home screen's stylesheets (`meegotouchhome.css`): tile sizes, spacing, animation durations and easing curves, down to the 20 ms stagger when you close all apps.
- **Colors, fonts and type sizes** come from the Blanco theme's constants. The text is Nokia Pure, from the firmware.
- **The motion is the N9's.** The `overshotbezier` curve was read out of `libmeegotouchcore` as a 100-point table, and the kinetic scrolling physics (`MPhysics2DPanning`: friction, edge spring, bounce) were decoded from the ARM machine code and re-implemented exactly.
- **The weather widget** is laid out from the N9's AccuWeather home widget, decompressed from inside its extension library, with the N9's own 20 weather icons.

### Upscaled for today's screens

The firmware only ships its artwork at the N9's 480 × 854 resolution. Instead of stretching it, every image is rebuilt at 3× with an edge-aware upscaler ([`tools/hd_assets.py`](tools/hd_assets.py)). It keeps outlines crisp and transparent areas clean, and avoids halos. Buttons are drawn in code at your screen's resolution, matched to the shape and shading of the originals. The untouched 1× originals are kept in `app/art/n9-1x/`.

### Modernised for Android

- **High refresh rate:** home runs at your screen's fastest rate (120 Hz on most flagships). The N9's 60 Hz physics are kept and drawn smoothly in between frames.
- **Fits your phone:** the status bar sits in the camera cutout, clears rounded corners, and works with the gesture pill. You can use the N9 status bar or Android's own.
- **Per-panel sizes:** Applications, Recents, Today and the status bar can each be made bigger or smaller, along with text and icon size.
- **Your icons, your way:** keep the N9's original icons for Phone, Messages, Web, Camera and friends; cut every other app to the N9 squircle (or circle, rounded, square…); or use any Nova / ADW icon pack.
- **Wallpaper** behind Today, with an optional dark top so the date and weather stay readable, a soft blur behind the other views, and an optional parallax that scrolls it endlessly as you swipe between them.

### The full experience with Shizuku

Android doesn't let a home app see or control the system's recent apps. With [Shizuku](https://shizuku.rikka.app/) installed and allowed, Harmattan Home does what the N9 did:

- **Recents matches Android's recent apps exactly,** in the same order. Closing an app in one closes it in the other.
- **Live previews:** each Recents tile shows the app as you left it, using Android's own task snapshots, the closest thing to the N9's live windows. Leaving an app, its window shrinks back into its tile.
- **Close all,** as on the N9.

Without Shizuku, everything still works: Recents follows the apps you open, and tiles show app-colored window cards.

## Requirements

- **Android 8.0 or newer.** Wallpaper blur needs Android 12 or newer.
- **Recommended:** gesture navigation.
- **Optional:** [Shizuku](https://shizuku.rikka.app/), for system Recents sync and live previews.
- Tested on a Samsung Galaxy Z Flip7.

## Install

1. Download the latest APK from [Releases](../../releases) and install it.
2. Open **Home settings** from Android's app info for Harmattan Home, or set it as your home app and hold an empty part of Today and tap **Home editor**.
3. Under **Permissions**, allow these. Each is optional, but the views they feed stay empty without them:
   - **Default home app**
   - **Notifications**: for Today and the feed.
   - **Usage access**: so Recents follows apps you open from elsewhere.
4. *(Optional)* Install and start Shizuku, then turn on **Match system Recents** (Home editor → Recents → Customize).

## Build

```bash
./gradlew assembleDebug
```

The APK lands in `app/build/outputs/apk/debug/`. To regenerate the high-resolution artwork from the 1× originals:

```bash
python tools/hd_assets.py
```

(Needs Python 3 with Pillow.) [`tools/mockups.py`](tools/mockups.py) takes screenshots and clips from a connected phone and frames them for this page. For clean shots, a debug build has a demo mode that swaps in made-up notifications, feed posts, weather and Recents, and fills Applications with the N9's own apps:

```bash
adb shell am start -n com.amiigo.harmattan/.HomeActivity --ez demo true
```

(`--ez demo false` turns it off.)

## How it was made

The N9's firmware image is a FIASCO container. Its `rootfs` is a chunked LZO1X stream (20-byte chunk headers `10 b4 c3 b8`), whose payload is a sparse map (`a1 a9 ae ad`) followed by a 4 GiB ext4 filesystem. Once unpacked:

| Taken | From the firmware |
|---|---|
| Layout, sizes, timings, curves | `/usr/share/themes/base/meegotouch/meegotouchhome/style/meegotouchhome.css` |
| Colors, fonts, sizes | `/usr/share/themes/blanco/meegotouch/constants.ini` |
| Settings look | `libmeegotouchviews` common styles, `duicontrolpanel` |
| Fonts | Nokia Pure Text (and the tabular cut), `/usr/share/fonts/nokia` |
| Artwork | Blanco theme images: icons, status icons, buttons, sliders, switches, masks |
| Default app order | `/etc/xdg/meegotouchhome-nokia/launcherbuttons.data` |
| Words | `home_en.qm`, `notification_en.qm` |
| `overshotbezier` curve | 100-float table at `0x4404beb0` in `libmeegotouchcore.so.0.25.9` |
| Kinetic scrolling | `MPhysics2DPanning::integrateAxis`, decoded from ARM, plus `mpannablewidgetstyle.css` |
| Weather widget | `widget.qml`, compressed inside `libevents-weather.so` |

MeeGo stylesheets measure in millimetres at 10 px per mm on the 480 px-wide N9. Harmattan Home lays everything out in N9 pixels and scales it to your screen.

### Where it differs from the N9, and why

- **Recents tiles** can't show live windows: Android doesn't let home apps see other apps' screens. With Shizuku they show Android's last snapshot of each app; without it, app-coloured cards.
- **The swipe from the bottom** belongs to Android. Harmattan Home takes over the moment it ends, so leaving an app shrinks its window into Recents, as on the N9.
- **The feed** can't sign in to Facebook or X the way the N9's services did. It collects those apps' notifications instead, plus public feeds.
- **Wallpaper and per-panel sizes** are additions; leave them at their defaults for the stock N9 look.
- **Why?** Curiosity and nostalgia kickstarted this project in an attempt to re-experience the UI that never had a chance, and preserve that experience as a home launcher for Android.

## Notices

Project AmiiGo is a fan project. It isn't affiliated with or endorsed by Nokia, HMD Global or Microsoft.

The Nokia Pure fonts, the Blanco theme artwork and the other firmware material in this repository belong to Nokia; see [`app/NOKIA_PURE_NOTICE.txt`](app/NOKIA_PURE_NOTICE.txt). They're included for personal, non-commercial use and preservation. Nokia, N9 and MeeGo are trademarks of their respective owners.

The N9 firmware image itself is **not** included and isn't needed to build the app.



## 1.0.51-beta — geste du bas : audit honnête et autre approche

- **Audit** : le bord extrême du bas appartient à Android, aucun lanceur ne peut le prendre ni empêcher son geste d'annuler un toucher qui y commence (la zone d'exclusion ne couvre pas ce geste). En 1.0.49/1.0.50, après cette annulation, un minuteur de 800 ms ouvrait les Active Frames alors que le doigt était encore posé : c'était la bascule directe signalée.
- **Autre approche** : la bande du geste est relevée juste au-dessus de la zone geste Android, marquée par une petite barre colorée discrète au centre. Glisser depuis cette barre : la fenêtre se minimise sous le doigt, seul le relâchement après le seuil ouvre les Active Frames, redescendre reste dans l'application et n'ouvre jamais le dock. Une annulation système ne fait plus que revenir dans l'application, jamais ouvrir. Le bord extrême reste le geste d'Android (rapide = accueil, maintenu = son multitâche, ensuite redirigé vers Active Frames une fois le doigt levé). Le diagnostic indique à quelle hauteur du bas se trouve la barre.

## 1.0.50-beta — geste du bas : écrans noirs et bascules corrigés

- **Plus d'écrans noirs ni de bascules** (vidéo du 31 décembre : écrans noirs entiers, arrivées sur Aujourd'hui/Applications puis Active Frames). Trois causes retirées : le voile noir opaque posé quand le multitâche Android était reconnu (il restait affiché quand Meego était déjà devant) est supprimé ; l'accueil ne rejoue plus sa propre minimisation assombrie sous le voile — le voile est la seule animation, et les Active Frames sont déjà en place, éclairées, quand il s'efface ; et un relâchement de swipe vers le haut, qu'Android signale aussi comme un retour accueil, ne saute plus vers Applications juste après le geste. L'ouverture des frames n'utilise jamais de transition système, demander les frames en étant déjà dessus ne bouge rien, l'attente après prise de contrôle système passe de 1600 à 800 ms. Sémantique inchangée : fenêtre minimisée sous le doigt, seul le relâchement après le seuil ouvre les Active Frames, redescendre reste dans l'application et n'ouvre jamais le dock.

## 1.0.49-beta — panneau d'origine restauré, Active Frames seulement au relâchement

- **Panneau esprit N9 retiré** : toucher la barre de statut (ou tirer vers le bas si Réglages rapides est choisi) rouvre le **panneau d'origine du smartphone** (réglages rapides Android), et tirer vers le bas ouvre ses notifications, comme avant la 1.0.48. Le menu Profil / Volume / Wi-Fi / Bluetooth de Meego Update est supprimé entièrement.
- **Le swipe vers le haut ne bascule plus directement sur les Active Frames doigt encore posé** : deux chemins ouvraient avant le relâchement — Android annulant le toucher de la bande basse pour prendre son geste (ouverture immédiate), et le rebond depuis le multitâche Android pendant le glisser-maintenir. Les deux attendent maintenant le relâchement : la fenêtre reste minimisée sous le doigt, redescendre annule toujours, et seul relâcher après le seuil arrive sur les Active Frames. Si Android a volé le flux tactile (plus de relâchement visible pour la bande), l'ouverture attend la fin du toucher signalée par le téléphone, l'arrivée sur l'accueil, ou un court délai après la prise de contrôle système — jamais pendant que le doigt est encore sur la bande.

## 1.0.48-beta — geste Active Frames ralenti, menu statut esprit Nokia N9

- **Le geste Active Frames est beaucoup plus lent et suit le doigt** (vidéo du 31 décembre : « ça va beaucoup trop vite ») : la fenêtre se minimise en douceur sur une course plus longue (380 dp au lieu de 230) avec une courbe qui démarre et finit lentement au lieu de rétrécir d'un coup, le seuil de relâchement monte à 84 dp, et l'arrivée sur les Active Frames prend de 560 à 940 ms selon la vitesse du geste au lieu de 230 à 460 ms. Redescendre avant de relâcher annule toujours et reste dans l'application.
- **Menu statut esprit Nokia N9** : toucher la barre de statut (ou tirer vers le bas si Réglages rapides est choisi) ouvre maintenant le menu de Meego Update au lieu du panneau Android, dans l'esprit de la capture N9 — **Profil** avec le contrôle segmenté **Silencieux / Bip / Sonnerie**, **Volume** avec la barre violette, lignes **Wi-Fi** (nom du réseau, Connecté) et **Bluetooth** — en reprenant les éléments de la capture TCL d'origine : heure et date, lecture en cours, luminosité et Auto, Données mobiles, Mode Avion, Rotation automatique, Emplacement, Wallet, Vibreur, Lampe de poche, Mode sombre, économie d'énergie, Mode Lecture, Correction couleur, lecteur QR, Ne pas déranger, Point d'accès, commandes de contrôle, Confort des yeux, TCL Share et Très sombre, en tuiles rondes sur noir OLED. Ce qu'Android laisse un lanceur changer se change directement (profil, volume, lampe, vibreur, rotation et luminosité si l'autorisation est donnée, Ne pas déranger si l'accès est accordé) ; les autres tuiles ouvrent le réglage système correspondant, Android réservant ces interrupteurs à son propre panneau, et affichent l'état réel quand il est lisible.

## 1.0.47-beta — geste Active Frames : déclenchement corrigé

- **Android ne vole plus le toucher avant le relâchement** : la bande basse déclare maintenant une zone d'exclusion du geste système, donc le geste Android du bord bas n'annule plus le glisser avant le seuil — en 1.0.46, cette annulation faisait que relâcher n'ouvrait jamais les Active Frames. Bande un peu plus haute (44 dp en portrait), seuil de relâchement un peu plus bas (52 dp), bande revérifiée à chaque changement de fenêtre pour ne jamais manquer sur une application, et si Android annule quand même après une montée nette (30 dp), cela compte comme le geste au lieu d'un retour dans l'application. Sémantique inchangée : la fenêtre se minimise sous le doigt, seul le relâchement après le seuil ouvre les Active Frames, redescendre annule et n'ouvre jamais le dock. Le diagnostic du geste montre aussi « bande touchée » quand la bande a été touchée sans déclenchement.

## 1.0.46-beta — Active Frames au doigt, sans libellé Aperçu

- **Plus d’affichage « Aperçu » pendant le multitâche** : ni sur le voile du geste, ni sur le fond noir qui masque le multitâche Android quand il gagne quand même.
- **La fenêtre se minimise doucement sous le doigt** : en glissant depuis le bas dans une application, une image éphémère de la fenêtre (mémoire seulement, jamais enregistrée ni partagée) rétrécit progressivement en suivant le doigt sur fond noir OLED. **Seul le relâchement après le seuil ouvre les Active Frames** ; redescendre avant de relâcher ramène la fenêtre à pleine taille et on reste dans l’application en cours.
- **Dock et Active Frames mieux distingués** : Active Frames = monter depuis le tout bas puis relâcher ; redescendre annule et ne montre jamais le dock. Sur l’accueil, le dock reste le geste aller-retour **vers le bas puis retour vers le haut** ; monter depuis le bas puis redescendre n’ouvre plus le dock.
- **Petite icône discrète en bas de chaque Active Frame**, centrée, sur un fond sombre très léger, pour reconnaître l’application sans charger la tuile.

## 1.0.45-beta — Thème : noir OLED, image du téléphone, jaquette par nom

- **Réglages → Apparence → Thème** (aussi depuis Aujourd’hui → Wallpaper) : **Noir OLED**, **Image du téléphone**, ou **Jaquette ou thème par nom** — film et musique (catalogue iTunes), série (TVmaze), jeu (Steam), image libre (Openverse / Wikimedia Commons). On tape le nom, on touche le résultat, le thème s’applique.
- **Fond actuel noir OLED à l’activation de Meego** : en Noir OLED, l’image est effacée, Now Playing est coupé, et à chaque activation de l’accueil Meego Update vérifie le fond d’écran Android actuel et remet le noir pur s’il a été changé ailleurs (sauf si Multitâche noir est coupé) ; le multitâche Android reste donc noir aussi.
- **Couleurs coordonnées avec l’image** : accent, second accent, fond presque noir teinté et texte secondaire sont extraits de l’image ou de la jaquette ; boutons, interrupteurs, curseurs, sélections, fond des réglages et bord Active Frames les utilisent. Le fond du téléphone suit le thème assombri, ou l’image elle-même avec Phone wallpaper too.

## 1.0.44-beta — Active Frames : le multitâche Android ne reste plus affiché

- **Cause trouvée dans la vidéo** : sur le TCL, le multitâche Android peut arriver sous la classe du lanceur d’origine, sans « Recents » ni « Overview » dans son nom ; la reconnaissance de la 1.0.42/1.0.43 le laissait donc passer et l’écran gris restait affiché. Quand Meego Update est le lanceur par défaut, toute fenêtre du fournisseur de multitâche configuré (ou du lanceur TCL d’origine) est maintenant reconnue et rebondie vers Active Frames.
- **Déclenchement pendant le glisser** : les Active Frames s’ouvrent dès que le glisser depuis le bas est net, doigt encore posé, au lieu d’attendre le relâchement. Si Android annule le toucher de la bande basse pour prendre le geste, cette annulation déclenche aussi l’ouverture quand le doigt avait déjà monté — avant, elle ne faisait rien.
- **Écran gris masqué** : dès que le multitâche Android est reconnu, un voile noir OLED opaque le couvre pendant le rebond, sans rejouer sa transition. Réaction immédiate (plus de délai d’événement d’accessibilité), bande basse un peu plus haute, et rebonds rapprochés non plus avalés par les anciens délais.

## 1.0.43-beta — Active Frames au rythme du geste

- **Vitesse d'apparition des Active Frames adaptée au déclenchement** : la vitesse du doigt au relâchement est mesurée ; un glisser rapide fait arriver les Active Frames vite, un glisser lent et délibéré les pose en douceur, et le rebond depuis le multitâche Android (déjà animé par le système) est le plus court, pour que les deux animations n'en fassent qu'une. Le voile noir termine sa montée en fondu sur les Active Frames au lieu de disparaître d'un coup, et un double déclenchement bande + rebond ne produit plus qu'une seule ouverture.

## 1.0.42-beta — glisser depuis le bas vers Active Frames

- **Glisser depuis le bas vers Active Frames** (Réglages → Aperçu → **Glisser depuis le bas vers Active Frames**, coupé par défaut) : dans n'importe quelle application, glisser depuis le tout bas de l'écran fait monter un voile noir au bord magenta MeeGo sous le doigt ; relâcher après le seuil arrive sur l'Aperçu (Active Frames) avec l'animation habituelle de la fenêtre qui se replie dans sa tuile, redescendre annule. C'est l'équivalent propre à Meego Update du peek BlackBerry 10 — Ripe Powerup ne parle qu'à un vrai Ripe signé par Ripe, il ne peut donc pas être réutilisé ici. Le geste est porté par le service d'accessibilité de Meego Update (fine bande transparente en bas, aucun contenu d'écran lu, masquée sur Meego Update, les Réglages et les dialogues d'autorisation) ; activer l'option active ce service via Shizuku quand Shizuku est autorisé, sinon les Réglages guident vers Accessibilité. Si le multitâche Android gagne quand même le glisser-maintenir, Meego Update reconnaît cette fenêtre et rebondit vers Active Frames. Une ligne **Diagnostic du geste** visible dans le même menu montre l'état du service et le dernier geste. Android reste propriétaire du bord du bas : sur certains téléphones le geste système peut gagner le début du glisser, le rebond est le filet de sécurité, et c'est le test sur le téléphone qui tranche.

## 1.0.41-beta — transparence du dock du bas vers le haut

- **Vague de transparence du dock** : quand le dock MeeGo apparaît, l'effacement de tout le reste part maintenant **du bas de l'écran vers le haut** — un front doux monte avec le dock jusqu'à la barre de statut, jamais depuis les côtés — jusqu'à ne laisser que le dock éclairé sur le noir OLED pur. Le renvoyer fait redescendre la vague : l'accueil réapparaît par le haut, le bas en dernier, pendant que le dock redescend.

## 1.0.40-beta — transparence du dock, feed pleine largeur en paysage

- **Effet de transparence du dock** : quand le dock MeeGo apparaît, tout le reste (panneaux, fond d'écran, barre de statut) s'efface en fondu jusqu'à devenir transparent sur le noir OLED pur, pendant que le dock monte ; le renvoyer fait réapparaître l'accueil en fondu. La petite barre au-dessus du dock, entre Messages et Web, est retirée.
- **Feed et notifications pleine largeur en paysage** : Aujourd'hui utilise toute la largeur de l'écran en paysage, comme en portrait, au lieu d'une colonne centrée.

## 1.0.39-beta — dock sur noir OLED, le reste disparaît

- **Quand le dock MeeGo apparaît, tout le reste disparaît** : les panneaux, le fond d'écran et la barre de statut s'effacent en fondu élégant sous un fond **noir OLED pur**, seules les icônes et les noms du dock restent éclairés. La barre du dock est elle-même en noir OLED pur (plus de dégradé ni de filet), sans raccord visible avec le fond. Le renvoyer (même geste, glisser vers le bas, toucher à côté ou Retour) fait réapparaître l'accueil en fondu pendant que le dock redescend.

## 1.0.38-beta — mode paysage adapté à l'interface

- **Le lanceur tourne avec le téléphone** (selon le réglage de rotation automatique du système), au lieu de rester bloqué en portrait. Les tailles d'icônes et de texte sont exactement celles du portrait : la largeur en plus est utilisée, pas étirée.
- **Applications** : plus de colonnes en paysage (environ 8 au lieu de 4), dossiers compris. **Aperçu (récents)** : mêmes tailles de tuiles, 4 colonnes en grand ou 6 en aperçu, centrées. **Aujourd'hui** et **Réglages** : colonne lisible centrée au lieu de lignes sur toute la largeur ; les Réglages gardent leur page et leurs sous-menus à la rotation, et leurs aperçus épinglés ne mangent plus l'écran court. **Recherche** en feuille centrée, **dock MeeGo** regroupé au centre, éditeur d'accueil (panneaux zoomés) à largeur proche du portrait, marges caméra/barre de gestes latérales respectées.
- **Mode lecture du feed** et **lecteur EPUB** : colonne de lecture centrée en paysage (l'EPUB re-pagine à la nouvelle largeur, même chapitre et même paragraphe). **Game Boy** : écran au centre, croix à gauche, B/A à droite, Select/Start sous l'écran ; tourner le téléphone en pleine partie ne la perd pas. Bibliothèque de jeux centrée aussi.

## 1.0.37-beta — icônes dédiées affectables et dock MeeGo

- **Réglages → Applications → Icônes dédiées** : les icônes **Vidéo, Musique, Mail et Galerie** du lanceur peuvent être données à l’application de ton choix, dans une liste cherchable — par exemple **Melo prend l’icône Musique**. L’application garde son nom, seule son icône change, et l’application qui avait l’icône automatiquement retrouve la sienne et son nom. **Automatique** rend l’icône à l’application habituelle. Une application porte une seule icône dédiée à la fois : la choisir pour une autre la déplace. L’icône affectée reste l’icône N9 dédiée même si les icônes des applications ou un pack d’icônes sont choisis pour le reste.
- **Dock MeeGo en bas** : un **glisser vers le bas puis retour vers le haut (aller-retour)** sur l’accueil fait monter le dock en bas de l’écran (depuis le bas, glisser vers le haut puis retour vers le bas marche aussi) ; le même geste, un glisser vers le bas sur le dock, un toucher à côté ou Retour le renvoie. La recherche au glisser vers le bas s’ouvre maintenant au relâchement du doigt, pour laisser l’aller-retour au dock. **Réglages → Applications → Dock** choisit ses applications avec les petits interrupteurs MeeGo, dans une liste cherchable, **5 au maximum**, dans l’ordre d’activation ; par défaut le dock est automatique : Téléphone, Messages, Web, Mail, Appareil photo, et **Dock automatique** y revient.

## 1.0.36-beta — format des icônes vivantes corrigé

- **Calendrier, Horloge et Maps au même format que les autres icônes** : la découpe précédente laissait les trois icônes vivantes carrées et pleine taille. Elles passent maintenant par le même masque que toutes les icônes façonnées, avec la silhouette exacte d'une icône N9 d'origine (même retrait, même courbe de coins que Contacts, Téléphone, Notes…), mini-icônes des dossiers comprises.

## 1.0.35-beta — correction de compilation des icônes vivantes

- **Erreur de compilation corrigée** : l'ombre de page cornée de l'icône Calendrier vivante appelait `Path.quadraticTo`, qui n'existe pas sur Android ; c'est `Path.quadTo`. Le reste de la 1.0.34 est inchangé : Horloge, GPS et Calendrier vivants découpés dans la forme exacte des autres icônes N9, jour réel sur le Calendrier.

## 1.0.34-beta — Horloge, GPS et Calendrier vivants, forme exacte des autres icônes

- **Même format, même forme que les autres icônes** : l'Horloge (aiguilles à l'heure réelle) et Maps/GPS (aiguille vers le nord réel) étaient dessinées en rectangle arrondi approché, visiblement plus carré que le squircle N9 des icônes voisines. Les trois icônes vivantes sont maintenant découpées avec la silhouette alpha d'une icône N9 d'origine : contour, marge et courbe des coins identiques aux autres icônes, mini-icônes des dossiers comprises.
- **Calendrier au jour réel** : l'icône Calendrier est dessinée en direct avec le vrai jour du mois (bandeau orange, trous de reliure, grand numéro orange), rafraîchie à l'affichage de l'accueil et à minuit quand l'accueil est à l'écran. Les applications calendrier et cartes du téléphone sont reconnues quel que soit leur paquet, pour recevoir aussi les icônes jour / nord vivantes.


## 1.0.33-beta — chaque dossier se renomme

- **Édition du nom des dossiers corrigée** : le mode intelligent créait ses dossiers de famille dans la même milliseconde, ils partageaient donc le même identifiant (l'horodatage) : ouvrir n'importe lequel dans Réglages → Applications → Dossiers éditait toujours le premier, Social, et l'enregistrement (indexé par identifiant) ne gardait que le dernier. Les identifiants de dossier sont maintenant uniques, tout doublon est réparé à l'enregistrement, et une disposition déjà touchée est reconstruite une fois au chargement : dossiers de famille recréés avec les noms courts (Social, Média, Bureau, Outils, Store, GPS, Web, Jeux) et applications re-rangées, pour que chaque catégorie s'ouvre et se renomme séparément.

## 1.0.32-beta — affichage noir corrigé, noms de dossiers courts

- **Bug d'affichage noir corrigé** : après le rangement intelligent (ou une modification de dossier dans les Réglages), la grille pouvait rester assombrie autour d'une boîte de dossier noire et vide, avec un grand vide sous les dossiers. Les dossiers sont maintenant reconnus par leur identifiant (leurs objets sont recréés par le rangement), un dossier ouvert dont le contenu a changé ailleurs se referme proprement, et les opacités reviennent toujours à leur valeur de repos, même si une animation a été interrompue.
- **Noms de dossiers courts et intuitifs** : Social, **Média**, Bureau, Outils, Store, **GPS**, **Web**, Jeux. Les dossiers déjà créés sous les anciens noms longs (Multimédia, Navigation GPS, Navigateurs et Web) sont renommés automatiquement, sans relancer le mode intelligent.

## 1.0.31-beta — dossiers lisibles, sélection par interrupteurs, mode intelligent

- **Nom de dossier lisible** : le champ de saisie (création/renommage dans la grille, et dans le menu) est maintenant blanc opaque avec le texte en noir gras, au lieu de gris sur blanc translucide sur fond noir.
- **Menu options → Applications → Dossiers** : créer un dossier, le renommer, et choisir ses applications dans une liste alphabétique cherchable avec les **petits interrupteurs MeeGo** (icône + nom + interrupteur). Activer range l'application dans le dossier, désactiver la remet dans la grille juste après le dossier.
- **Une application, un seul dossier** : une application déjà rangée ne figure plus dans la liste des autres dossiers. Pour la déplacer, on la désactive d'abord dans son dossier, puis on l'active dans le nouveau (le glisser-déposer dans la grille marche toujours).
- **Mode intelligent des dossiers** (même menu) : crée ou réutilise les dossiers **Social, Multimédia, Bureau, Outils, Store** (boutiques en ligne : Amazon, F-Droid…), **Navigation GPS, Navigateurs et Web, Jeux**, et y range les applications associées (catégorie Android, rôle N9, nom et paquet reconnus), où qu'elles soient. Les applications non reconnues et les dossiers manuels qui les contiennent restent à leur place ; un dossier manuel vidé par le rangement est retiré. C'est un rangement en une fois : ensuite rien ne se re-range tout seul, une application déplacée à la main reste où elle a été mise. La mise en forme actuelle des dossiers (icône, mini-icônes, boîte noire à flèche) est inchangée.

## 1.0.30-beta — effacer les éléments du feed à la croix rouge

- **Appui long sur Today : la petite croix rouge efface aussi les éléments du feed**, comme elle effaçait déjà les notifications. Elle apparaît sur le coin de l'icône de chaque post du feed — notifications des applications cochées (Muse, LinkedIn…), articles et épisodes RSS/podcast, et scores ESPN en direct. Toucher la croix retire l'élément aussitôt, avec la même animation que les notifications.
- **Un élément effacé ne revient pas** : les posts des applications et les articles RSS effacés sont mémorisés comme les articles déjà lus (1 000 derniers), donc ni l'actualisation ni la relecture des notifications actives ne les remettent ; une notification mise à jour (nouvelle heure) peut reposter. Un score ESPN effacé ne revient pas non plus aux actualisations suivantes ; les autres matchs de la compétition restent.
- Les blocs personnels (Citation, Livre EPUB, Horoscope, Jeux) n'ont pas de croix : ils se règlent toujours par leurs options dans le menu Feed.

## 1.0.29-beta — notifications : retour au chemin du projet d'origine

- Comparaison avec le projet AmiiGo d'origine (où les notifications fonctionnent) : l'écouteur n'est plus désactivé/réactivé pour forcer la reconnexion (ajouté en 1.0.18, ce cycle peut faire perdre la liaison, voire l'accès, sur certains téléphones) — seule la reconnexion est demandée, le composant n'est jamais touché.
- `isFeed` / `skip` / `onPosted` reviennent à ceux d'origine (résumés de groupe écartés, notifications filles postées), diagnostic et auto-test conservés, plus un filet : si aucune fille d'un groupe ne devient un post, le résumé poste à la relecture des notifications actives.
- **Bloc Notifications des applications en tête du feed** (migration unique, ordre toujours modifiable), comme dans l'origine juste sous l'en-tête Feed, au lieu d'après citation, EPUB, horoscope, ESPN et jeux.

## 1.0.28-beta — notifications LinkedIn dans le feed

- **Le résumé de groupe LinkedIn n'est plus perdu** : il n'est écarté que si une de ses notifications filles devient réellement un post. Si les filles sont vides ou illisibles pour l'écouteur, le résumé (titres en lignes) poste à leur place — à l'arrivée comme à la relecture des notifications actives. Une erreur d'icône ou d'extras ne perd plus le post en silence, et chaque décision est tracée.
- **Bloc Notifications des applications avant les flux RSS** (migration unique, ordre toujours modifiable) : un post d'application n'est plus enterré sous des dizaines de titres RSS.
- **Ligne de suivi LinkedIn** dans Feed → Notifications des applications, comme Reddit et Amazon : cochée ou non, notifications actives, dernière reçue et ce qu'elle est devenue.

## 1.0.27-beta — correction compilation GameBoyCore

- Correction de l'erreur Kotlin `GameBoyCore.kt:1256` : le `if / else if` dans `runCatching` est maintenant un bloc complet retournant `Unit`, ce qui rétablit la compilation sans changer le comportement de coupure/reprise du son en pause.

## 1.0.26-beta — recherche noire en option, résultats près du clavier

- **Option « Recherche noire, résultats près du clavier »** (Réglages → Apparence, coupée par défaut) : activée, la fenêtre de recherche s'ouvre en noir OLED et les résultats sont ancrés juste au-dessus du clavier, le meilleur résultat en bas, au plus près du pouce — on fait défiler vers le haut pour les suivants. Coupée, la fenêtre claire d'origine, résultats en haut, est inchangée.

## 1.0.25-beta — interface et icônes en français, applications professionnelles

- **Interface en français** quand le téléphone est en français : noms sous les icônes N9 (Téléphone, Recherche, Calendrier, Horloge, Appareil photo, Galerie, Musique, Vidéo, Boutique, Réglages, Calculatrice…), menu Personnaliser Applications (Échelle, Taille du texte, Taille des icônes, Icônes, Forme des icônes), sections des réglages, bouton Terminé, noms des vues (Applications, Aperçu, Aujourd’hui). Les autres applications gardent le nom que le téléphone leur donne déjà en français, et un nom renommé à la main reste prioritaire.
- **Applications professionnelles activables/désactivables** dans le menu Personnaliser Applications (et Réglages → Applications) : interrupteur « Applications professionnelles ». Désactivées, le profil professionnel est mis en pause par Android (mode silencieux du profil : ses applications ne tournent plus et ne notifient plus) et elles quittent la grille, la recherche et l’aperçu ; réactivées, elles reviennent à leur place, dossiers compris (Android peut demander le code du téléphone). Si Android refuse la pause, elles sont seulement masquées dans Meego Update et le menu le dit. L’ordre sauvegardé n’est plus réécrit au rechargement, donc masquer ou mettre en pause ne fait plus perdre leur place aux applications.

## 1.0.24-beta — pause jeu silencieuse, auto-test notifications

- **Pause d'un jeu silencieuse** : l'APU Game Boy gère désormais le volume maître (NR50), le routage gauche/droite (NR51), les compteurs de longueur et les enveloppes — c'est par là que les jeux coupent le son en pause (Tetris) ; une note ne sonne plus indéfiniment. Mettre l'application en arrière-plan arrête aussi la boucle et coupe le son, tampon vidé ; couper le son vide également le tampon.
- **Notifications du feed : auto-test et suivi par application**. Dans Feed → Notifications des applications, « Tester les notifications du feed » envoie une notification que Meego Update s'adresse à lui-même : si l'écouteur la reçoit et l'efface, la chaîne entière fonctionne. Lignes de suivi Reddit et Amazon : cochée ou non pour le feed, notifications actives, dernière reçue et ce qu'elle est devenue (postée, écartée et pourquoi, ou reçue mais non cochée).

## 1.0.23-beta — menu Feed réorganisé, logo MeeGo

- Menu Feed en rubriques claires : **Flux RSS et podcasts**, **Notifications des applications**, **Contenu du feed**, **Sport en direct (ESPN)**, **Ordre du feed**, chacun dans son sous-menu ; flux RSS et notifications d'applications ne sont plus mélangés, ni dans le menu ni dans les blocs du feed (deux blocs distincts dans l'ordre du feed).
- Logo MeeGo « Mee » noir et « Go » magenta sur plaque blanche, en tête du menu Feed, dans À propos et en icône de l'application.

## 1.0.22-beta — icônes vivantes Horloge et Maps, réveil dans la barre

- **Icône Horloge vivante** (icônes N9) : les aiguilles montrent l'heure réelle, trotteuse orange comprise, tant que l'accueil est affiché.
- **Icône Maps vivante** : l'aiguille de la boussole pointe vers le nord réel (magnétique) d'après le capteur d'orientation du téléphone, le « N » suit l'aiguille ; tourner le téléphone laisse l'aiguille sur le nord.
- **Réveil dans la barre de statut** : quand un réveil est activé, son icône figure juste à côté de l'icône vibreur/silence (le vibreur a désormais sa propre icône, distincte du silence). État relu au retour à l'accueil et chaque minute, horloges OEM reconnues aussi.

## 1.0.21-beta — multitâche noir

- L'écran multitâche Android est dessiné par le système du téléphone : son fond clair vient du fond d'écran Android flouté. Fond d'écran Android noir appliqué une fois à la mise à jour (fond choisi très assombri s'il existe), interrupteur « Multitâche noir » dans Customize Today → Wallpaper.

## 1.0.20-beta — icône batterie rentrée, heure vers l'horloge

- **L'icône batterie en haut à gauche n'est plus légèrement coupée** : la rangée de la barre de statut commence plus loin du coin arrondi (même retrait pour l'heure à droite), y compris sur les téléphones qui ne déclarent pas leur rayon de coin.
- **Toucher l'heure ouvre l'horloge** du téléphone (son application horloge, quel que soit son package). Glisser vers le bas ouvre toujours les notifications, toucher ailleurs sur la barre ouvre toujours les réglages rapides.

## 1.0.19-beta — notifications du feed vérifiées, petite croix rouge

- **Notifications des applications cochées vérifiées de bout en bout** : post daté à son heure d'arrivée (plus enterré sous les titres RSS), notifications permanentes/live des applications cochées non filtrées, une notification illisible ne bloque plus les autres, résumé de groupe remplacé par ses filles sans doublon, notification mise à jour remplace son post, icône de secours, relecture des notifications actives au retour sur Today, reconnexion de l'écouteur rejouable, sauvegarde du feed atomique.
- **Diagnostic visible dans les options du feed** (sous Apps in the feed) : accès accordé ou non, écouteur relié ou non, notifications actives dont celles des applications cochées, dernier post reçu.
- **Fermeture du mode lecture plein écran par la petite croix rouge** de la capture, en haut à droite.

## 1.0.18-beta — notifications des applications dans le feed, boutons AmiiGo

- Résumés de groupe seuls gardés comme posts, champs alternatifs lus, écouteur reconnecté si Android l'a dérelié après mise à jour, titres RSS ne pouvant plus évincer les posts d'applications, accès manquant signalé dans les options du feed.
- Boutons du mode lecture plein écran : la vraie barre AmiiGo (Supprimer / Écouter / Original).

## 1.0.17-beta — sections Actualité / Info sport supprimées, un seul ajout de flux RSS

- **Les sections Actualité et Info sport sont supprimées** des options du feed : plus d'interrupteurs ni de listes d'adresses en double, et l'option d'ajout de flux n'apparaît plus qu'**une seule fois**.
- **Une seule liste « Flux RSS »** dans le menu Feed : tous les flux (actualité, info sport, podcasts, dont L'After Foot et les flux OPML) y sont réunis avec leur nom et leur état activé/masqué, migrés automatiquement une fois. Un flux supprimé de cette liste ne revient pas.
- **Un seul ajout** : « Rechercher un podcast ou un flux RSS » (par nom), « Ajouter un flux RSS ou podcast » (par adresse ou compte) et l'import OPML, chacun en un exemplaire. Le dialogue d'ajout ne repropose plus la recherche.
- Les titres arrivent dans le bloc « Flux RSS et applications » du feed (au plus 5 titres non lus par flux), ouverts en mode lecture plein écran comme avant. Le sport en direct ESPN et ses compétitions à suivre restent, en bloc séparé dans l'ordre du feed.

## 1.0.16-beta — mode lecture plein écran, Supprimer, lus masqués

- **Popup du feed en plein écran** : toucher un article d'actualité, d'info sport ou un flux RSS (ou un épisode de podcast) ouvre le mode lecture sur tout l'écran, pour maximiser l'affichage, avec la **croix ✕ en haut à droite** pour fermer.
- **Supprimer en bas à gauche** : l'ancien bouton Fermer du bas est remplacé par **Supprimer** ; la fermeture se fait par la croix du haut.
- **Un flux déjà lu ne se réaffiche pas** : ouvrir un article ou un épisode dans le mode lecture (ou le supprimer) le marque comme lu définitivement — il quitte le feed aussitôt et les actualisations ne le remettent pas, dans Actualité, Info sport et les sources RSS/podcast générales. Les 1 000 derniers éléments lus sont mémorisés.

## 1.0.15-beta — flux cherché visible aussitôt dans le menu

- **Un flux ajouté depuis le moteur de recherche s'affiche ensuite dans le menu** : la fenêtre de recherche se ferme dès l'ajout réussi, le nouveau flux arrive en tête de sa liste (Actualité, Info sport ou Sources générales), le menu défile jusqu'à sa ligne et celle-ci est surlignée.
- Toucher un résultat déjà présent (✓) ouvre aussi le bon menu sur ce flux, au lieu d'un simple message ; les variantes d'une même adresse (http/https, www, slash final) sont reconnues comme le même flux.

## 1.0.14-beta — plus de rubrique Sport, info sport RSS + live ESPN à suivre

- **La rubrique Sport est retirée** : plus de ligne « Sport » à ouvrir dans le feed, plus d'écran Sport séparé.
- **Les flux RSS d'info sport restent** dans le feed (franceinfo, L'Équipe, RMC Sport, L'After Foot…), activables un par un, ouverts en mode lecture, adresses modifiables et recherche podcast/RSS comme avant.
- **ESPN pour le sport en direct, directement dans le feed** : scores en direct, à venir et terminés, rafraîchis toutes les 5 minutes et au bouton Refresh, toucher un match ouvre son détail ESPN.
- **Paramétrable dans le menu** (options du feed) : interrupteur **Sport en direct (ESPN)**, puis **Compétitions ESPN à suivre**, un interrupteur par compétition (Ligue 1, Ligue des champions, Europa, Premier League, Liga, Serie A, Bundesliga, Ligue 2, rugby, F1, UFC, NBA, tennis ATP/WTA, NFL, NHL). Seules les compétitions cochées sont lues ; décocher retire aussitôt ses scores du feed. Au premier lancement, l'ancien choix de la rubrique Sport est repris si c'était une compétition ESPN, sinon Ligue 1 seule.

## 1.0.13-beta — mode lecture du feed et recherche podcast/RSS

- **Mode lecture en fenêtre** : toucher un article d'actualité, de sport ou un flux RSS ouvre une popup avec le texte de l'article seul, sans charger la page du site. Aucun script n'est exécuté : pas de publicité, pas de bandeau cookies et pas d'avertissement par-dessus le texte. Image, source, date, texte défilant et sélectionnable ; boutons **Fermer** et **Original** pour ouvrir quand même la page complète. Si le site ne fournit qu'un aperçu, la fenêtre le dit et garde le bouton Original.
- **Podcasts** : toucher un épisode ouvre sa description en mode lecture, avec bouton **▶ Écouter** pour lancer l'audio.
- **L'After Foot (RMC) ajouté directement** dans Sport, activé, sans adresse à coller ; il est aussi proposé en suggestion directe dans la recherche.
- **Moteur de recherche podcast / RSS** dans les options du feed (Actualité, Sport, Sources et Add a source) : taper un nom suffit, les résultats podcasts (catalogue Apple Podcasts France) et flux RSS (annuaire Feedly) s'ajoutent en un toucher, sans compte, sans clé et sans adresse à connaître. Chaque flux est vérifié avant d'être gardé, et un résultat déjà présent est marqué ✓.

## 1.0.12-beta — L'After Foot accepté

- Collage tolérant des adresses RSS/podcast : un libellé avant l'adresse, des accents graves Markdown ou une ponctuation finale n'empêchent plus l'acceptation (cas « Adresse podcast L'After Foot RMC : https://… »).
- Second essai pour les hébergeurs podcast (Simplecast) avant abandon.
- L'After Foot de RMC (`https://feeds.simplecast.com/VVMraBM_`) est ajouté une fois aux adresses Sport, activé, désactivable par son interrupteur sans suppression.

## 1.0.11-beta — flux activables sans suppression, OPML de Mathieu

- Chaque flux RSS/podcast a un **interrupteur** dans les options du feed (Adresses Actualité, Adresses Sport et Sources générales) : activé, il est lu et visible ; désactivé, ses titres quittent le feed et il n'est plus lu, **sans être supprimé**. La ligne est estompée quand le flux est masqué, et le compteur « x activé(s) sur y » aide à ajuster ce que l'on veut voir.
- Les **12 flux du fichier OPML de Mathieu** sont ajoutés une fois : 20 Minutes High-Tech, People, Économie et À la une + franceinfo titres dans Actualité ; RMC Sport Fil Sport, Boxe, Coupe du Monde, Jeux Olympiques, Ligue 1, Mercato et Premier League dans Sport. Les nouveaux arrivent **désactivés** pour ne pas inonder le feed : à activer un par un selon l'envie. Un flux déjà présent garde son état.
- **Importer un fichier OPML** (options du feed, sous Add a source) : ajoute tous les flux du fichier aux sources générales, sans doublon avec Actualité/Sport, chacun activable ensuite par son interrupteur.

## 1.0.10-beta — gros flux podcast Simplecast corrigés

- Adresse podcast Simplecast (ex. L'After Foot, 2 000 épisodes) acceptée et lue : vérification en une seule lecture, identité de lecteur RSS avec repli navigateur, téléchargement limité aux épisodes récents au lieu de tout l'historique, parseur XML tolérant (caractères/entités abîmés nettoyés, extraction de secours), pochette répétée téléchargée une seule fois.
- Le plus récent titre ou épisode de chaque adresse Actualité/Sport reste visible dans le feed, sans être écrasé par les autres adresses.

## 1.0.9-beta — adresses RSS et podcast modifiables

- Toutes les adresses actuelles du feed sont listées et modifiables dans les options : Actualité (franceinfo titres, Le Monde à la une) et Sport (franceinfo sport, L'Équipe), adresse entière affichée.
- Toucher une adresse pour la modifier ou la supprimer, bouton pour ajouter une adresse RSS ou podcast dans Actualité ou Sport, et retour possible aux adresses d'origine. Chaque adresse est vérifiée avant d'être gardée et les titres sont relus aussitôt.
- Les sources générales du feed (menu **Add a source**) sont aussi modifiables : toucher une source pour changer son adresse RSS/podcast ou la supprimer, articles et épisodes de l'ancienne adresse retirés.

## 1.0.8-beta — retour du feed d'origine pour actualité et sport

- Actualité et sport reviennent en titres directement dans le feed, comme avant la rubrique de la 1.0.7 : titres franceinfo / Le Monde, ligne Sport vers le module complet, titres sport franceinfo / L'Équipe, interrupteurs Actualité et Sport séparés dans les options de la vue.
- Ajout de flux RSS à la main uniquement par le menu d'origine **Add a source** ; l'entrée d'adresse RSS/podcast directe de la 1.0.7 est retirée.
- Image du jeu en cours et ordre du feed modifiable de la 1.0.7 conservés, avec Actualité et Sport comme éléments séparés dans l'ordre.

## 1.0.5-beta — sport, EPUB et jeux dans le feed

- **Sport** : module complet depuis le feed, 12 sports, ligues et compétitions, scores et actualités.
- **Lecteur EPUB intégré** : plein écran, boutons en bas, menu Aa (taille, interligne, marges, thème Papier/Sépia/Nuit OLED, police, alignement), sommaire, reprise de lecture, voix Google en priorité avec choix de la voix et de la vitesse, paragraphe lu surligné, boutons de volume pour tourner les pages et régler le son pendant la lecture.
- **Jeux** : bibliothèque Game Boy / Game Boy Color dans le feed (ajout manuel de ROM .gb/.gbc, appui long pour retirer), console réaliste sur noir OLED, croix à gauche, B/A en diagonale, Select/Start en pastilles inclinées, palettes, son, sauvegarde de partie et état.

## 1.0.7-beta — feed réordonné, rubrique, RSS/podcasts directs, image du jeu

- Image du jeu en cours dans le feed et la bibliothèque : capture de la partie, sinon jaquette dessinée au nom du jeu — plus de carré vert.
- Ordre des éléments du feed modifiable dans les options de la vue (Citation, Livre EPUB, Horoscope, Rubrique, Jeux, Flux), monter/descendre, effet immédiat.
- Actualité et sport retirés des titres du feed et rangés dans une rubrique Actualités & Sport à ouvrir (titres, liens, module sport complet).
- Adresse RSS, Atom ou podcast ajoutable directement dans le feed ; pochette du podcast, durée des épisodes et lecture audio au toucher.

## 1.0.6-beta — lecteur EPUB repris de BookOS

- **Lecteur EPUB exactement comme BookOS** : vrai plein écran, en-tête titre/chapitre/page/progression, dock du bas SOMM / Aa / LIRE / vitesse / PAGES-SCROLL / FERMER, zones tactiles gauche (précédente) et bas-droite (suivante), appui long paragraphe précédent/suivant, centre pour masquer/afficher les commandes.
- **Menu Aa complet** : police de lecture (Livre, Moderne, Épuré, Machine à écrire, Police du lanceur), taille 14–26 pt, interligne, alignement justifié ou à gauche, césure, style de paragraphes, marges latérales, mode Pages/Scroll, touches volume, moteur vocal, vitesse et voix.
- **Thème de lecture au choix : Blanc (papier) ou Noir OLED (Noir pur)** seulement.
- **Voix française de France (fr-FR) uniquement** : les voix fr-CA à l'accent canadien sont exclues du choix et de la lecture automatique ; ancienne voix canadienne mémorisée oubliée à la migration. Paragraphe lu surligné, enchaînement automatique des paragraphes, pages et chapitres, touches volume pour les pages hors lecture vocale et pour le son pendant la lecture.
