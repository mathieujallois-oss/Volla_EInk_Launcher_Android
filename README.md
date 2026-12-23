# E-Ink Launcher v4.0 (Springboard E-Ink)

## Nouveautés v10.13.0
- Swipe vers le haut façon MeeGo : la fenêtre en cours rétrécit en carte en suivant le doigt vers la grille des fenêtres, réversible en redescendant avant de relâcher.
- Arrivée sur les fenêtres depuis une autre application : les cartes se posent en cascade.

## Nouveautés v10.12.0
- Thèmes MeeGo (Nokia N9) et Sailfish OS dans le choix du thème : couleurs de leur univers, masque d'icônes assorti appliqué automatiquement.
- Menu pulley plus facile à déclencher : départ n'importe où quand la page est en haut, seuil réduit, annulation de l'appui long, activation en gardant le doigt arrêté sur l'option ou en relâchant.
- Menu pulley dimensionné selon la taille de police des pages.

## Nouveautés v10.11.0
- Animations fluides façon MeeGo/Sailfish : transitions de pages en fondu/glissement, swipe vers le haut qui suit le doigt avec parallaxe vers les fenêtres ouvertes.
- Masque des icônes dans Paramètres > Apparence : Aucun, MeeGo (squircle brillant du Nokia N9) ou Sailfish OS (carré arrondi dégradé).
- Menu « pulley » Sailfish : glisser vers le bas depuis le haut de la page, l'option surlignée suit la distance, relâcher active l'option où l'on s'arrête. Options adaptées à chaque page.

## Nouveautés v10.10.1
- Swipe vers le haut maintenu depuis une application : ouvre les fenêtres E-Ink Launcher (cartes verticales) au lieu du multitâche système horizontal. Réglable dans Paramètres > Navigation.

## Nouveautés v10.10.0
- Liste des applications : suppression des boutons ⋮, l'appui long ouvre le même menu.
- Rédiger : autocomplétion des destinataires depuis les contacts (numéros et e-mails) dès la saisie.
- Aperçus des applications en cours : détection du service d'accessibilité fiabilisée, capture dès la connexion, dernier aperçu conservé au retour à l'accueil, aide d'activation détaillée.
- Paramètres : retrait du diaporama K-Pop, le diaporama de fonds d'écran personnel est conservé.
- Couleurs intelligentes : toute l'interface suit le fond d'écran actif, y compris à chaque image du diaporama.

## Correctifs v10.9.10
- **Tiroir du Hub** : la liste démarre désormais sous la bande heure/date redessinée en foreground, donc plus de chevauchement avec Notifications/Messages.
- **Page multitâche (Active Frames)** : le bouton **Bulles/Cartes** en haut à droite est de nouveau visible (alignement des baselines désactivé, contour forcé, titre déplacé sous l'en-tête).

## Nouveautés de la version 4.0
- **Contacts dans la Bulle Rouge (`●`)** : l'onglet *Contacts* a été retiré de *Collections* (qui ne conserve que *Notes* et *Actualités*) et déplacé dans le menu rapide de la Bulle Rouge (`●`). Le raccourci `@nom` reste actif sur le Springboard.
- **Lecteur EPUB : boutons Volume +/- & choix Pages / Scroll** :
  - Découpage automatique par pages adaptées à l'écran (`Pages`) ou défilement continu (`Scroll`), commutable à la volée dans le lecteur ou dans les *Paramètres*.
  - Navigation matérielle avec **Volume -** (page suivante) et **Volume +** (page précédente) activable en option, plus zones tactiles gauche/droite.
  - Synthèse vocale Google (TTS) synchronisée avec les pages.
- **Applications : texte seul, masquage, packs d'icônes, grilles & pages** :
  - Mode **Sans icônes (texte seul)** activable en un clic.
  - **Masquage d'applications** via appui long sur une appli ou depuis *Paramètres > Applications masquées*.
  - Support des **packs d'icônes** Android tiers (ADW / Nova / Apex / Go).
  - 3 modes d'affichage : **Liste verticale A–Z**, **Grille en colonnes (Scroll)**, et **Grille paginée horizontale (Pages)** réglable de 3×4 à 5×6.
- **2e bouton de raccourcis optionnel (`◆`)** : activable/désactivable dans les paramètres, avec sélection libre de vos applications favorites.
- **Raccourci Lecteur de musique sur l'écran d'accueil** : accès direct à votre lecteur musical + boutons `⏮ ⏯ ⏭` universels.
- **Interface uniformisée & personnalisation complète** :
  - Style **Sans contours (uniforme)** par défaut (suppression du cadre autour de la météo et des blocs).
  - Couleurs libres (accentuation, texte, fond uni) par préréglages ou code `#RRGGBB`.
  - **Fond d'écran image** avec niveau de **flou réglable** (`Aucun / Léger / Moyen / Fort`) ou couleur unie.
- **Thèmes Matrix & Cyberpunk + polices assorties** :
  - *Sobre Clair*, *Sobre Sombre*, *Matrix (Terminal Vert + pluie numérique désactivable)*, *Cyberpunk (Néon + grille synthwave)* et *Personnalisé*.
  - Polices *Moderne*, *Serif*, *Monospace*, *Matrix (Terminal / Code)* et *Cyberpunk (Futuriste)*.

## Compiler l'APK sur GitHub (sans PC)
1. Créez ou ouvrez votre dépôt GitHub et importez tous les fichiers contenus dans cette archive (en conservant bien le dossier `.github/workflows/build.yml`).
2. Allez dans l'onglet **Actions** de votre dépôt : le workflow **Build E-Ink Launcher v4.0 APK** démarre automatiquement (ou cliquez sur **Run workflow**).
3. Une fois terminé (environ 2 minutes), téléchargez l'artefact **`EInk-Launcher-v4.0-APK`** et installez `app-debug.apk`.


## Personnalisation de l’écran d’accueil — Tarot
- Suppression du bloc Tarot isolé dans la section des modules.
- Ajout de deux zones de tirage sous l’horoscope : **1 carte** et **3 cartes (Passé · Présent · Futur)**.
- Les cartes révélées et leurs interprétations restent affichées après le tirage et sont conservées au redémarrage du launcher, jusqu’au prochain tirage du même format.
- Interprétations reformulées dans un style contemporain, orienté réflexion et action.
