# E-Ink Launcher

Lanceur Android inspiré de MeeGo (Nokia N9) et de Sailfish OS, pensé pour
les écrans E-Ink comme pour les écrans classiques : gestes, cartes de
fenêtres ouvertes, thèmes et interface épurée.

## Gestes

- **Swipe vers le haut** depuis le bas : la fenêtre en cours rétrécit en
  carte en suivant le doigt (façon MeeGo) ; redescendre le doigt annule et
  l'on reste sur la fenêtre en cours.
- **Swipe vers le haut maintenu depuis une application** : ouvre les
  fenêtres E-Ink (cartes verticales) au lieu du multitâche système.
  Réglable dans Paramètres > Navigation.
- **Menu pulley Sailfish** : glisser vers le bas depuis n'importe où quand
  le contenu de la page est en haut ; l'option surlignée suit la distance
  parcourue et ne s'active qu'au relâchement du doigt.
- **Mode « Gestes Sailfish (pulley) »** (Paramètres > Navigation) : masque
  presque tous les boutons pour un écran épuré ; désactiver les réaffiche.

## Thèmes et interface

- Thèmes **MeeGo (Nokia N9)** et **Sailfish OS** : couleurs de leur univers
  et masque d'icônes assorti (squircle brillant / carré arrondi) appliqués
  automatiquement, en plus des thèmes Blanc, Noir, Matrix, Cyberpunk et
  ReThing.
- Masque des icônes réglable dans Paramètres > Apparence.
- Couleurs de l'interface adaptées automatiquement au fond d'écran actif,
  y compris à chaque image du diaporama de fonds d'écran personnel.
- Taille du menu pulley alignée sur la taille de police des pages.

## Configuration

Au premier lancement, un menu de configuration liste tout ce qu'il faut
activer (lanceur par défaut, accessibilité « Active Frames », notifications,
accès d'utilisation, contacts, calendrier, localisation, activité physique)
avec l'état de chaque autorisation. Il se rouvre dans
Paramètres > Système > « Configuration et autorisations ».

## Applications et fenêtres

- Liste des applications sans boutons ⋮ : l'appui long ouvre le menu.
- Rédiger : autocomplétion des destinataires depuis les contacts
  (numéros et e-mails) dès la saisie.
- Fenêtres ouvertes : aperçus réels des applications capturés par le
  service d'accessibilité pendant leur utilisation, cartes ou bulles.

## Compilation

Le projet se compile avec GitHub Actions (JDK 17, Gradle 8.7) :
`gradle assembleDebug`. L'APK est publié en artefact du workflow.

## Historique récent

- v10.18.0 : pulley simplifié (sans Actualiser, Fenêtres ouvertes ni
  Paramètres ; Accueil, Recherche et E-Ink dans le menu), option
  « Dock à la place de la barre du bas » dans Paramètres > Navigation.
- v10.17.0 : bulles du multitâche plus grandes avec l'aperçu Active Frame
  dans la bulle en plus du logo ; jeu du trou : déposer la bulle dans le
  trou « Lancer » pour ouvrir l'application, sinon elle repart sans lancer.
- v10.16.0 : bas de la vue applications épuré (filtres, recherche et
  affichage dans le pulley), « Actualiser » dans le pulley, « Hub » renommé
  centre de notifications dans l'interface.
- v10.15.0 : nettoyage du projet, harmonisation de l'interface et des
  libellés, retrait définitif du diaporama K-Pop de l'interface.
- v10.14.0 : menu de configuration au lancement, mode Gestes Sailfish.
- v10.13.x : swipe MeeGo réversible, pulley activé uniquement au
  relâchement du doigt.
- v10.12.0 : thèmes MeeGo et Sailfish OS, pulley plus facile à déclencher.
- v10.11.0 : animations fluides, masques d'icônes, menu pulley.
- v10.10.x : autocomplétion contacts, aperçus fiabilisés, couleurs
  adaptées au fond d'écran, redirection du multitâche système.
- v10.9.10 : correctifs de chevauchements et bouton Bulles/Cartes visible.
