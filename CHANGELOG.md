# Changelog

## 1.0.81-beta — 2 January 2027

- **Search history.** App, web and Meego IA searches are remembered
  (20, deduplicated) and shown under the empty search box; tapping
  one refills the box, and **Effacer l'historique** clears them.
  Same package and stable signature, versionCode 326: installs over
  v1.0.80-beta.

## 1.0.80-beta — 2 January 2027

- **Black EPUB reading, one tap.** The reader dock gains a **NOIR**
  key (BLANC when already black): pure black OLED page, white text,
  dock included, choice remembered. The Aa menu keeps the same
  choice. Same package and stable signature, versionCode 325:
  installs over v1.0.79-beta.

## 1.0.79-beta — 2 January 2027

- **Meego IA, an independent app.** Its own **Meego IA** icon in the
  app grid (exact MeeGo icon silhouette, drawn with the blanco mask),
  its own task in Active Frames: open it, close it, come back when
  you want, conversation restored. No search box to go through; the
  feed block opens the app too. Search still offers Demander à
  Meego. Same package and stable signature, versionCode 324:
  installs over v1.0.78-beta.

## 1.0.78-beta — 2 January 2027

- **AI logo cut with the exact MeeGo icon mask.** No more drawn
  approximation: the logo is cut by the same alpha silhouette
  (78/80 tile) as every blanco app icon, the mask already used for
  all application icons. Same package and stable signature,
  versionCode 323: installs over v1.0.77-beta.

## 1.0.77-beta — 2 January 2027

- **Direct access to Meego from the feed.** A **Demander à Meego**
  block joins the Today feed (after app notifications, movable in
  Feed order, switchable in Feed → Contenu du feed): one tap opens
  the AI conversation directly, history restored, no search box to
  go through. Same package and stable signature, versionCode 322:
  installs over v1.0.76-beta.

## 1.0.76-beta — 2 January 2027

- **AI logo in the true MeeGo superellipse.** The tile is now drawn
  as a superellipse (exponent 4.2), the actual curve of the MeeGo
  icons, instead of a rounded rectangle. Same package and stable
  signature, versionCode 321: installs over v1.0.75-beta.

## 1.0.75-beta — 2 January 2027

- **AI logo in the exact MeeGo icon shape.** Full-bleed squircle like
  the Web icon, no white frame: blue gradient to the edges, sparkles
  and Mee/Go inside. Same package and stable signature, versionCode
  320: installs over v1.0.74-beta.

## 1.0.74-beta — 2 January 2027

- **MeeGo-format AI logo, notification when the answer is ready.** The
  Demander à Meego logo now uses the same white squircle mask as the
  other MeeGo icons, blue tile inside. When an answer finishes while
  the search sheet or the conversation is no longer on screen, a
  **Meego a répondu** notification arrives with the start of the
  answer; tapping it returns to Meego Update. Notification permission
  is asked at the first question. Markdown bold markers from the
  model are cleaned from the displayed answer. Same package and
  stable signature, versionCode 319: installs over v1.0.73-beta.

## 1.0.73-beta — 2 January 2027

- **Ask Meego, with its logo.** The search row becomes **Demander à
  Meego** with a small drawn AI logo: rounded MeeGo-blue tile, white
  sparkles, Mee in white and Go in magenta. The same logo sits as an
  avatar beside every AI answer in the conversation. Subtitle
  shortened so it no longer runs off the edge. Same package and
  stable signature, versionCode 318: installs over v1.0.72-beta.

## 1.0.72-beta — 2 January 2027

- **Attachments for the local AI.** A **Fichier** button in the AI
  conversation: pick a ZIP, a code/text file or a screenshot, then ask
  about it. A ZIP is read on the phone (file tree plus README and code
  files first, within the model's context budget, now 4096 tokens);
  a screenshot is read by offline OCR (ML Kit text recognition,
  bundled model) and its text goes to the model. The attachment rides
  with the next question only. Same package and stable signature,
  versionCode 317: installs over v1.0.71-beta, downloaded model kept.

## 1.0.71-beta — 2 January 2027

- **Local AI actually starts, MeeGo blue conversation.** v1.0.70-beta
  showed "L'IA n'a pas pu démarrer" on the phone: libc++_shared.so was
  missing from the APK and the ggml CPU-variant libraries stayed
  compressed inside it, so the native engine could not load. The build
  now passes -DANDROID_STL=c++_shared and extracts the native
  libraries (legacy packaging) so ggml finds its CPU variant by path.
  A failed start now shows its diagnostic in the conversation. The AI
  conversation takes the MeeGo blue accent (question bubble and
  Nouvelle / Modèle / Stop / Résultats buttons, one line). Same
  package and stable signature, versionCode 316: installs over
  v1.0.70-beta, the downloaded model is kept.

## 1.0.70-beta — 2 January 2027

- **On-device AI in search**, mechanism taken from Tessel
  (sylvmrtn/tessel): llama.cpp built into the APK (arm64), a small GGUF
  model downloaded once from Hugging Face into the app's storage, then
  answers happen on the phone itself, even in airplane mode, and
  nothing typed leaves the phone. In search, tap **Demander à l'IA**
  or start the question with **?**: the answer streams into the search
  sheet, the conversation is remembered, Nouvelle conversation /
  Modèle / Stop / Résultats underneath. First use offers the download
  with progress (resumable, Wi-Fi only by default, foreground service),
  model choice advised from the phone's memory: Qwen 3.5 0.8B/2B/4B/9B,
  LFM 2.5 1.2B, Ministral 3 3B, also in Settings > Appearance >
  IA locale. The model loads at the first question and is freed a few
  minutes after the last answer. Same package and stable signature,
  versionCode 315: installs over v1.0.69-beta. Note: the APK is now
  arm64 only and the first build compiles llama.cpp, so it takes
  longer than usual.

## 1.0.69-beta — 2 January 2027

- **Nokia N-Gage section in Jeux.** Under Game Boy and Java J2ME, a new
  NOKIA N-GAGE section opens the N-Gage Web Arcade catalogue
  (analogbits.github.io/ngage): 51 N-Gage games playable in the
  integrated browser with their own touch controls and local saves,
  connection required. Same package and stable signature,
  versionCode 314: installs over v1.0.68-beta, or through
  About > Check for updates.

## 1.0.68-beta — 2 January 2027

- **Game Boy mask in the online JASM catalogue too.** Browsing stays
  full screen with a small top bar (Jeux, Catalogue JASM, Masque auto
  toggle, on by default). As soon as a catalogue game starts, the same
  black OLED Game Boy console appears around it and drives the site
  player: D-pad = directions, A = OK, B = back, SELECT = menu,
  START = pause, Clavier brings back the phone keypad, Catalogue
  returns to the library and the mask folds away. Same package and
  stable signature, versionCode 313: installs over v1.0.67-beta, or
  through About > Check for updates.

## 1.0.67-beta — 2 January 2027

- **Game Boy mask for Java J2ME games** (2 January request: put the
  Game Boy mask on to play). An imported JAR now opens inside the same
  black OLED Game Boy console as the Game Boy library: screen frame,
  D-pad on the left, B and A in diagonal on the right, Select and Start
  tilted pills underneath, portrait and landscape. The mask drives the
  JASM player directly: D-pad = directions, A = OK (fire), B = back
  (right soft key), SELECT = menu (left soft key), START = pause.
  The **Clavier** button in the top bar brings back the JASM phone
  keypad for games that need the number keys or name entry, and
  **Masque** returns to the console. The online catalogue stays full
  screen for browsing. Same package and stable signature,
  versionCode 312: installs over v1.0.66-beta, or through
  About > Check for updates.

## 1.0.66-beta — 2 January 2027

- **Java J2ME games through JASM, inside Jeux** (2 January request:
  add funabab/jasm to Meego). The Jeux library now has Game Boy and
  Java · J2ME sections. **＋ JAR** imports one or several `.jar` games;
  the JASM player 0.1.1 (Apache-2.0, licence and notices included in
  assets) is embedded in the APK and served locally to its WebView, so
  imported games run offline with touch keypad, sound and local saves.
  **Catalogue JASM** opens the online JASM library of 13,745 Internet
  Archive Java games in the same screen; a connection is required for
  the catalogue, and camera/microphone requests from games are refused.
  Same package and stable signature, versionCode 311: installs over
  v1.0.65-beta, or through About > Check for updates.

## 1.0.65-beta — 1 January 2027

- **Active Frames display bugs: orphan close cross fixed** (1 January
  screenshot: an empty slot with only its red close badge, the frame
  itself invisible). The tile hidden for the minimise landing stayed
  invisible when home was reached through the Android Recents redirect
  instead of the landing animation, while edit mode still drew its
  close badge. Arriving via Recents now resets the prepared minimise
  state, a badge is never drawn for an invisible tile (and follows the
  tile's real pivot-aware corner and alpha), an interrupted incoming
  animation always restores its tile, and entering edit mode heals any
  tile left invisible. Same package and stable signature,
  versionCode 310: installs over v1.0.64-beta, or through
  About > Check for updates.

## 1.0.64-beta — 31 December 2026

- **Matrix theme black / white / green filter, icons included** (31
  December request: "mettre un filtre noir blanc vert pour ce thème
  idem sur les icônes"). In the Matrix theme every icon is baked
  through a luminance filter — black, deep green, Matrix green,
  white — app icons whatever their style (N9 art, app icons, icon
  packs, dedicated icons, work-profile badge, live Clock / Maps /
  Calendar, Search), folder and close badges, dock, search results,
  Active Frames mini icons, feed and notification icons with their
  source badges, RSS source icons, status bar and settings graphics.
  The interface follows: notification badges go green with black
  counts, the MeeGo logo's "Go" goes green instead of magenta, checks
  and selection highlights take the theme accent, and search opens on
  a black sheet with green touches (where results anchor stays the
  black-search option's business). Article pictures, book and game
  covers and Active Frames snapshots keep their real colours — the
  filter is for the interface and icons. Icons are rebuilt the moment
  the theme is applied, and leaving Matrix brings every original
  colour straight back. Same package and stable signature,
  versionCode 309: installs over v1.0.63-beta, or through
  About > Check for updates.

## 1.0.63-beta — 31 December 2026

- **Phone wallpapers in the theme search, and a Matrix theme** (31
  December request: search wallpapers adapted to phone screens so they
  do not bug, and a Matrix theme with the screen scrolling). The cover
  search gains a **Fond** kind (Settings → Appearance → Theme → Cover
  or theme by name → Fond): free images searched as wallpapers and
  kept only when really tall portrait (height at least 1.7x the width,
  at least 900 px tall), real dimensions shown on each result, closest
  to a phone ratio first — so the picture fills the screen whole
  instead of being cropped or floating between bands. Openverse first,
  Wikimedia Commons portrait fallback, adult-flagged images filtered.
- **Matrix theme** in the same menu: falling code rain (katakana and
  digits, bright heads, fading green trails, each column its own speed)
  drawn by the wallpaper layer over pure black behind home, green
  accents for buttons, switches and selections, no blur render effect
  on the rain, nothing running when the theme is off. The saved picture
  is kept for switching back; Android's own wallpaper is pure black and
  Now Playing is turned off so music cannot repaint over the rain.
  Same package and stable signature, versionCode 308: installs over
  v1.0.62-beta, or through About > Check for updates.

## 1.0.62-beta — 31 December 2026

- **Kill Bill wallpaper no longer cropped or offset** (31 December
  captures: the cover still came out cut and shifted on Today, and cut in
  the theme preview). The blurred echo behind the fitted picture was the
  picture blown up cover-style and tiled mirrored, so it read as a second
  cropped, offset copy around the whole one; it is gone, the space around
  the whole centred picture is now the plain theme surface. The bitmap
  handed to Android is composed at the size Android asks for
  (desiredMinimumWidth/Height, often wider than the screen) with a
  full-bitmap crop hint, so Android no longer cover-crops and shifts it
  itself; the current picture is re-applied this way on activation
  (signature fit2), no need to search it again. The theme preview is
  taller and adjusts its bounds, whole picture visible. Same package and
  stable signature, versionCode 307: installs over v1.0.61-beta, or
  through About > Check for updates.

## 1.0.61-beta — 31 December 2026

- **Wallpaper picture fitted to the screen, never cropped** (31 December
  report: a wallpaper changed through the cover search came out cropped,
  "je veux qu'elle soit adaptée à l'écran et non coupée"). Home drew the
  picture cover-style, so a poster, album or game capsule lost its sides
  or its top and bottom on the tall screen, and Android cover-cropped it
  again when it was handed over as the phone wallpaper. The whole picture
  is now scaled to fit inside the screen and centred over its own blurred,
  darkened echo filling the space around it; only that echo follows the
  parallax, so no edge of the picture can leave the screen. The bitmap
  handed to Android is composed fitted at the screen's own size (the
  current picture is re-applied fitted on activation), and the theme
  preview and search thumbnails show the whole picture too. Same package
  and stable signature, versionCode 306: installs over v1.0.60-beta, or
  through About > Check for updates.

## 1.0.60-beta — 31 December 2026

- **EPUB page mode no longer asks to scroll** (31 December report: "Le mode
  lecture en epub par page nous demande quand même de scroller"). Pagination
  worked paragraph by paragraph, so a paragraph taller than one screen was
  laid whole on a single page that then had to be scrolled; the spaced-
  paragraph gap was also under-counted and the rendered text carried font
  padding the measurement did not. Pages are now built line by line — long
  paragraphs split across pages — every finished page is re-measured exactly
  as rendered and yields its last line to the next page if it overflows, and
  touches in page mode are consumed so the reader cannot scroll under the
  finger. A page starting mid-paragraph is anchored by paragraph and
  character, so re-renders, rotation and reopening land on the same page.
  Same package and stable signature, versionCode 305: installs over
  v1.0.59-beta, or through About > Check for updates.

## 1.0.59-beta — 31 December 2026

- **Black filter over the panels removed** (31 December photo: status bar
  bright, everything else dark). The dock's black transparency wave could
  freeze mid-dismissal while home was hidden — leaving for an app, rotating,
  or a cancelled fade — and `DockView.show(false)` then no-opped because the
  dock was already hidden, so nothing ever cleared the veil. The wave now
  snaps away whenever the dock is hidden: on pause, on rotation, on every
  resume and on every Home intent, together with any return-from-app fade
  and any launcher-grid opacity left mid-fade. Edit mode and an open folder
  keep their deliberate dimming. Same package and stable signature,
  versionCode 304: installs over v1.0.58-beta, or through About > Check
  for updates.

## 1.0.58-beta — 31 December 2026

- **Visible way back from the Active Frames settings menu** (31 December
  report: no way back from the menu that adjusts Active Frames). The
  Overview / Active Frames settings relied on the Android back gesture
  alone, unlike the Feed, Folders and Theme sub-menus, which all carry a
  visible "‹ …" row. The same row now heads this menu: "‹ Réglages" back
  to the settings list when opened from Settings > Overview, "‹ Retour"
  closing the sheet when opened from the home panel's Customize. The
  Android back action in this menu also cancels any page-slide animation
  first, so it can never be swallowed. Same package and stable signature,
  versionCode 303: installs over v1.0.57-beta, or through About > Check
  for updates.

## 1.0.57-beta — 31 December 2026

- **Active Frames circuit breaker no longer cuts the service in normal use**
  (31 December report: "Le service se coupe"). The v1.0.56-beta breaker counted
  every successful redirect, so testing the multitasking gesture three times
  in twenty seconds switched the option off by itself, and a single refused
  or unconfirmed opening did the same. It now only trips on a real loop
  signature — six redirects in ten seconds with no ordinary app in between
  (an app in the foreground resets the count, so app → gesture → Active
  Frames → app again can repeat forever) — or on three consecutive failed
  openings, with the confirmation wait raised from four to ten seconds and a
  confirmed arrival clearing the failure count. An option the old breaker
  had already switched off is switched back on automatically on update, with
  clean counters. Same package and stable signature, versionCode 302:
  installs over v1.0.56-beta, or through About > Check for updates.

## 1.0.56-beta — 31 December 2026

- **Active Frames access, clean-room and with a circuit breaker.** Inspired by the
  companion-service principle of Ripe / Ripe Powerup, with no copied code: Android keeps
  its bottom gesture, and when its Recents screen comes to the front, Meego Update opens
  its own Active Frames panel instead. Unlike v1.0.42-v1.0.53 there is no accessibility
  overlay, no bottom strip, no touch interception, no screenshot and no window-content
  reading — the service only receives foreground-window changes (package/class names).
  The option is **off by default** in Settings > Overview > "Active Frames instead of
  Android Recents" (also in the Overview home sheet), with a visible diagnostic and a
  "Circuit breaker: stop now" emergency stop. The breaker also trips by itself: three
  redirects in twenty seconds, a launch Android refuses, or an arrival Home does not
  confirm within four seconds switch the option off, leaving Android's Recents usable.
  Broad recognition of the phone's Recents provider (TCL shows Recents from its launcher
  activity) only applies while Meego Update is the default home and the previous window
  was an ordinary app, so opening another launcher deliberately is untouched. Ripe
  Powerup itself cannot be called: it is signature-protected for genuine Ripe builds.
  Same package and stable signature, versionCode 301: installs over v1.0.55-beta, and
  from then on "Check for updates" can install later builds from About.
- **Cover search looks in every kind.** "Breaking Bad" searched as Film found nothing,
  because only the chosen kind's catalogue was queried and Breaking Bad is a series.
  Theme cover search now queries film, series, music, game and free images in parallel,
  the chosen kind first and each result labelled with its real kind; iTunes falls back
  from the FR catalogue to the US one, and series seasons are searched on iTunes too,
  beside TVmaze.

## 1.0.55-beta — 31 December 2026

- **About > Check for updates works from the phone.** It never could before: it only looked at
  GitHub Releases/tags and opened the browser, but the CI workflow only uploaded an Actions
  artifact — the repository had zero releases and zero tags, so there was never anything to
  find (and artifacts need a logged-in browser). The workflow now also publishes each APK as
  a GitHub Release asset (`v<version>` tag, `Meego-Update-v<version>.apk`). The button lists
  the releases, and when a newer APK exists it offers to download and install it in place:
  the download is verified to be this package with a higher versionCode, then handed to
  Android's PackageInstaller, which shows its own confirmation. The first time, Android asks
  once to allow Meego Update to install apps; the button explains and opens that setting.
  Bootstrap note: this v1.0.55-beta itself is installed once from the Actions artifact as
  usual; from then on, every pushed build is installable from this menu. Same package and
  stable signature, versionCode 300.



## 1.0.54-beta — 31 December 2026

- **Safety rollback of the bottom Active Frames gesture (v1.0.42-v1.0.53)**: the accessibility
  overlay (bottom strip, black veil, window screenshot, Recents bounce) is removed entirely
  after v1.0.53 could cover the whole screen and lock the user out. The accessibility service
  is back to double-tap-to-sleep only: it reads nothing, draws nothing over other apps, takes
  no screenshot and never intercepts Android's multitasking. The old gesture preference is
  cleared on first start. Theme by image/cover (v1.0.45), the discreet app icon at the bottom
  of each Active Frame (v1.0.46) and the phone's own quick-settings panel (v1.0.49) are kept.
  Same package and stable signature, versionCode 299: installs over any earlier build, or
  reinstalls cleanly after an uninstall.

## 1.0.53-beta — 31 December 2026

- **Android Recents flash, second attempt** (1.0.52 still "ça ne fonctionne pas"). Three causes: the black cover was only created (addView) when the accessibility event recognised Recents, after the grey screen was already composited, so window creation itself was the flash — the cover window is now pre-created transparent whenever the gesture is on and shown by toggling alpha in the same frame; a thin watcher on Android's own bottom edge now puts that cover up at the first upward moves of an edge slide, before Recents exists at all, and lifts it shortly after the touch ends if no Recents follows; and recognition no longer returns early while the pill finger is down, so a pilfered pill slide is covered and its bounce armed at cancellation instead of leaving grey Recents behind. The black behind the minimising window is now fully opaque within the first 40dp of travel (it ramped over the whole 380dp, so was mostly transparent at the release threshold), the no-capture fallback dims to near-opaque instead of 120/255, and the cover lifts when Home reports Active Frames actually drawn rather than on a fixed 550ms timer that could precede Home's first frame. Recognition is also broadened for TCL: any launcher package coming to the front while Meego Update is Home counts as Recents (plus tlauncher/recents/quickstep packages and Recent/TaskView/Switcher classes), a watchdog bounces a still-front Recents once no touch is active so grey can never persist for seconds, the strip release path bounces too if Recents is already up, and the gesture diagnostic now shows the last front window seen (package/class) so a missed recognition is visible instead of guessed. The screenshot is captured from the first 6dp of travel so the reduced window follows the finger up and back down, and on release upward it keeps shrinking into a card rising into the Active Frames grid, melting in only at the end. Release-only semantics unchanged.


## 1.0.52-beta — 31 December 2026

- **Android Recents no longer flashes through** (31 Dec video: "c'est presque ça mais on voit furtivement l'ancien multitâche apparaître"). The moment Android's own Recents window is recognised, an opaque OLED-black cover (no label) masks it while the bounce still waits for the real finger release; the cover stays up while Active Frames replaces Recents underneath and lifts once the frames are in place. Leaving Recents, turning the gesture off, rotating or a 4-second safety timeout always lift it, so it can never stick as a black screen. On the pill gesture itself, the black behind the minimising window now stays opaque until the very end of the commit instead of fading with the window, so the grey system screen cannot show through the transition either.

## 1.0.51-beta — 31 December 2026

- **Bottom gesture: honest audit, different approach** (after 1.0.50 still "ne marche pas"). Android owns the very bottom edge: no launcher can take it over or stop its Home/Recents gesture pilfering a touch that starts there (systemGestureExclusionRects does not cover that gesture). In 1.0.49/1.0.50 the strip sat on that edge, got cancelled, and an 800ms timer then opened Active Frames while the finger was still down — the reported straight switch. The timer is deleted. The strip now sits just above Android's bottom gesture inset, centred, marked by a discreet accent pill: slide up from the pill and the window minimises under the finger, only releasing past the threshold opens Active Frames, sliding back down stays in the app and never opens the dock. A system cancellation now always returns to the app, never opens. The very edge stays Android's (quick swipe = Home, swipe-and-hold = its Recents, bounced to Active Frames only after the touch ends). The gesture diagnostic shows how far above the edge the pill sits. The no-capture veil fallback is now only a light dim plus accent line, never a rising black block, and the window capture is spent once per real slide instead of on every tap.

## 1.0.50-beta — 31 December 2026

- **Bottom gesture: black screens and panel jumps fixed** (31 December video: whole black frames flashing, landings on Today/Applications then Active Frames). Three causes removed: the opaque black cover put up when Android Recents was recognised (it stayed up when Meego was already in front, since no window-state change came to lift it) is deleted; Home no longer replays its own dimmed (alpha 0.25) minimise underneath the veil — the veil is the one and only animation, and Active Frames are already in place, fully lit, when it fades; and a swipe-up release, which Android also reports as a Home intent, no longer jumps to Applications when it follows bottom-gesture activity. Opening frames never uses a system window transition, asking for frames while already on Active Frames stays exactly put, the takeover settle drops from 1600ms to 800ms, and the veil finish is 420–620ms by finger speed. Semantics unchanged: window minimises under the finger, only releasing past the threshold opens Active Frames, sliding back down stays in the app and never opens the dock.


## 1.0.49-beta — 31 December 2026

- **N9 status menu removed, phone's original panel restored**: tapping the status area (or pull-down when Quick settings is chosen) opens Android's own quick-settings panel again (`expandSettingsPanel`), pulling down opens Android's notification shade, exactly as before 1.0.48. `QuickSettingsActivity`, its manifest entry and its audio-settings permission are deleted.
- **Slide up no longer switches straight to Active Frames with the finger still down** (31 December report): the two paths that opened frames before release are gone — Android cancelling the bottom strip's touch stream to take its own gesture over no longer commits at once, and the Android-Recents bounce no longer fires during our swipe-up-and-hold. The minimised window now stays under the finger, sliding back down still cancels, and only releasing past the threshold opens Active Frames. If Android stole the touch stream so the strip never sees the release, opening waits for a touch-interaction end, Home coming to the front, or a short quiet settle after the takeover — never while the finger is still on the strip. A Recents arriving with no bottom gesture in play (multitasking button) still bounces at once under the black cover.

## 1.0.48-beta — 31 December 2026

- **Active Frames gesture slowed right down** (31 December video: "ça va beaucoup trop vite" — the whole thing was over before it could be seen): the window now minimises over a longer finger travel (380dp instead of 230dp) with a smoothstep curve that starts and ends gently instead of ease-out shrinking fastest at the start, the release threshold rises to 84dp (cancel threshold 52dp), the veil finish takes 560–940ms by finger speed instead of 230–460ms, cancelling grows back over 460ms, and Active Frames settles over 520–960ms instead of 140–500ms, Android-Recents bounce included. Semantics unchanged: only releasing past the threshold opens Active Frames, sliding back down stays in the app and never opens the dock.
- **N9 status menu instead of Android's quick-settings panel**: tapping the status area (or pull-down when Quick settings is chosen) now opens Meego Update's own menu in the spirit of the Nokia N9 capture — **Profil** segmented control **Silencieux / Bip / Sonnerie**, **Volume** with the purple bar, **Wi-Fi** row (network name, Connecté) and **Bluetooth** row — carrying the controls from the TCL capture underneath: clock and date, now playing with transport controls, brightness slider and Auto, Mobile data, Airplane mode, Auto-rotate, Location, Wallet, Vibrate, Torch, Dark mode, Battery saver, Reading mode, Colour correction, QR reader, Do Not Disturb, Hotspot, Home controls, Eye comfort, TCL Share and Extra dim, as round tiles on OLED black. What Android lets a launcher change is changed directly (ringer profile, ring volume, torch, vibrate, rotation and brightness once write-settings is granted, Do Not Disturb once policy access is granted — both guided on first use); the remaining tiles open the matching system settings screen, since Android reserves those switches to SystemUI, and show the real current state whenever it can be read.

## 1.0.47-beta — 31 December 2026

- **Active Frames gesture trigger fixed**: the bottom strip now declares a system-gesture exclusion rect, so Android's own bottom-edge gesture no longer cancels the touch stream before the finger reaches the release threshold — in 1.0.46 that cancellation meant releasing never opened Active Frames. The strip is a little taller (44dp portrait) and the release threshold a little lower (52dp), the strip is re-checked on every window change so a missed event cannot leave it missing over an app, and if Android still cancels the stream after a clear upward travel (30dp) that counts as the gesture instead of a return to the app. Semantics unchanged: window minimises under the finger, only releasing past the threshold opens Active Frames, sliding back down cancels and never opens the dock. The gesture diagnostic now also shows "bande touchée" when the strip was touched but nothing triggered.

## 1.0.46-beta — 31 December 2026

- **No “Overview/Aperçu” label during multitasking**: removed from both the bottom-gesture veil and the plain black cover used when Android Recents still wins.
- **The window minimises gently under the finger**: sliding up from the bottom in an app progressively shrinks an ephemeral in-memory image of the current window (never saved or shared) over OLED black. **Only releasing past the threshold opens Active Frames**; sliding back down before release restores the window and stays in the current app.
- **Dock vs Active Frames kept distinct**: Active Frames is slide up from the very bottom and release; sliding back down cancels and never shows the dock. On Home, the dock remains the down-then-back-up aller-retour; slide up from the bottom then back down no longer opens the dock.
- **Small discreet app icon at the bottom centre of every Active Frame**, over a very light dark backing.

## 1.0.45-beta — 31 December 2026

- **Theme in Settings** (Settings → Appearance → **Theme**, also linked from Today → Wallpaper): **Noir OLED**, **Picture from the phone**, or **Cover or theme by name** — film and music covers (iTunes catalogue), series posters (TVmaze), game capsules (Steam) and free images (Openverse / Wikimedia Commons), searched by the name you type and applied by tapping a result.
- **Current wallpaper is OLED black when Meego activates**: in Noir OLED mode the picture is cleared, Now Playing wallpaper is off, and on every Home activation Meego Update checks Android's current home wallpaper and puts pure black back if something else replaced it (unless Multitâche noir is off), so Android Recents stays black too.
- **Colours follow the picture**: for a chosen picture or cover, the accent, second accent, near-black surface tint and secondary text are extracted from the image itself; buttons, switches, sliders, segments, selections, settings background and the Active Frames edge use them. The phone's own wallpaper follows the theme darkened towards the surface tint, or the picture itself with Phone wallpaper too. Darkness/blur/parallax stay in Today → Wallpaper.

## 1.0.44-beta — 31 December 2026

- **Android Recents no longer stays on screen**: on TCL phones the stock launcher can show Recents from its ordinary Launcher activity, with no "Recents"/"Overview" in the class name, so the 1.0.42/1.0.43 bounce let the grey multitasking screen through (31 December video). While Meego Update is the default Home, any window of the configured Recents provider or a known stock launcher is now recognised and bounced to Active Frames; SystemUI still needs a Recents-shaped class, so the shade is left alone.
- **The gesture fires while sliding**: Active Frames opens as soon as the bottom slide is unmistakable, finger still down, instead of waiting for release. If Android cancels the bottom strip's touch stream to take the gesture over, that cancellation now opens Active Frames too when the finger had already travelled up — previously it did nothing.
- **Grey screen covered**: the moment Android Recents is recognised, an opaque OLED-black cover hides it during the bounce and its transition is not replayed. Accessibility events are delivered with no timeout, the bottom strip is a little taller, and close-together bounces are no longer swallowed by the old throttles.

## 1.0.43-beta — 31 December 2026

- **Active Frames settle at the gesture's pace**: finger speed at release is measured; a fast flick lands on Active Frames quickly, a slow deliberate slide settles gently, and the bounce from Android's own Recents (already animated by the system) is shortest, so the two animations read as one. The black veil finishes rising and fades over the arriving frames instead of vanishing, and a strip-plus-bounce double trigger opens only once.

## 1.0.42-beta — 31 December 2026

- **Slide up from the bottom to Active Frames** (Settings → Overview → **Slide up from the bottom**, off by default): in any app, sliding up from the very bottom edge raises a black veil with a MeeGo magenta edge under the finger; releasing past the threshold lands on Overview (Active Frames) with the usual window-shrinking animation, sliding back down cancels. This is Meego Update's own equivalent of the BlackBerry 10 peek — Ripe Powerup itself only talks to a genuine Ripe signed by Ripe, so it cannot be reused here. The gesture is carried by Meego Update's accessibility service (thin transparent bottom strip, no window content read, hidden over Meego Update, Settings and permission dialogs); turning the option on switches that service on through Shizuku when Shizuku is allowed, otherwise Settings walks through Accessibility. If Android's own Recents still wins the swipe-up-and-hold, Meego Update recognises that window and bounces to Active Frames. A visible **Gesture diagnostic** line in the same menu shows service state and the last gesture. Android still owns the bottom edge, so on some phones the system gesture can win the first part of the slide; the bounce is the safety net, and the phone test is what decides.

## 1.0.41-beta — 30 December 2026

- **Dock transparency wave, bottom to top**: when the MeeGo dock comes up, everything behind it is now erased from the **bottom of the screen towards the top** — a soft front rises with the dock up to the status bar, never in from the sides — until only the dock stays lit on pure OLED black. Dismissing it runs the wave back down: the home reappears from the top, the bottom (where the dock is leaving) last, as the dock slides away.

## 1.0.40-beta — 30 December 2026

- **Dock transparency fade**: when the MeeGo dock comes up, everything behind it (wallpaper, panels, gradient, status bar) now fades out to fully transparent over the pure OLED-black root while the dock fades/slides in, instead of being covered by a black sheet; dismissing it fades the home back in. The little handle bar above the dock (between Messages and Web) is removed.
- **Feed and notifications full width in landscape**: Today now uses the whole screen width in landscape, same left inset as portrait, instead of a centred readable column; the Today settings preview follows.

## 1.0.39-beta — 30 December 2026

- **Dock on pure OLED black**: when the MeeGo dock comes up, everything else — panels, wallpaper, status bar — now fades away elegantly under a pure black backdrop, so only the dock's icons and labels stay lit. The dock bar itself is pure OLED black too (no gradient, no hairline), seamless with the backdrop. Dismissing it (same gesture, swipe down, tap outside, Back) fades the home back in as the dock slides away.

## 1.0.38-beta — 30 December 2026

- **Landscape mode, adapted to the interface**: the whole launcher now rotates with the phone (following the system auto-rotate setting) instead of staying locked in portrait. Icon and text sizes are exactly the portrait ones; the extra width is used, not stretched into.
- **Applications**: more columns in landscape (about 8 on a typical phone instead of 4), folders included. **Recents**: same tile sizes, 4 large or 6 overview columns, centred. **Today** and **Settings**: a readable centred column instead of lines running the whole width; Settings keeps its open page and sub-menus across rotation, and its pinned previews no longer eat the short screen. **Search** is a centred sheet and the **MeeGo dock** groups its apps in the middle. The Home editor's zoomed panels keep a portrait-like width, and the camera/gesture-bar side insets are respected.
- **Feed reader** and **EPUB reader**: centred reading column in landscape (the EPUB re-paginates at the new width, same chapter and paragraph). **Game Boy**: screen in the middle, D-pad on the left, B/A on the right, Select/Start under the screen; rotating mid-game keeps the game running. The games library is centred too.

## 1.0.37-beta — 30 December 2026

- **Dedicated icons can be assigned to chosen apps** (Settings → Applications → Dedicated icons): the launcher's **Video, Music, Mail and Gallery** icons can each be given to any personal app from a searchable list — for example Melo takes the Music icon. The chosen app keeps its own name, only its icon changes, and the app that held the icon automatically gets its own icon and name back. **Automatic** hands the icon back to the usual app. One app carries one dedicated icon at most; choosing it for another icon moves it. An assigned icon stays the dedicated N9 artwork even when app icons or an icon pack are selected for everything else, and the choice is included in backups.
- **MeeGo dock at the bottom**: swiping **down, then back up (aller-retour)** on home brings the dock menu up at the bottom of the screen (from the bottom, swiping up then back down works too); the same gesture, swiping the dock down, tapping outside it or Back sends it away. Pull-down search / quick settings now open on finger release, so coming back up cancels them and shows the dock instead. **Settings → Applications → Dock** chooses its apps with the small MeeGo switches in a searchable list, **5 at most**, in switch-on order; by default the dock is automatic (Phone, Messages, Web, Mail, Camera), and **Automatic dock** restores that. Notification badges follow the badge setting, and dock choices are included in backups.

## 1.0.36-beta — 30 December 2026

- **Live icon shape fixed**: Calendar, Clock and Maps were left square and full-bleed by the previous alpha cut. They now go through the same mask path as every other shaped icon, using the exact silhouette of an original N9 icon (same inset and corner curve as Contacts, Phone, Notes…), folder mini-icons included.

## 1.0.35-beta — 30 December 2026

- **Compilation fix**: the live Calendar icon's page-curl shading called `Path.quadraticTo`, which does not exist on Android; it is `Path.quadTo`. Everything else from 1.0.34 is unchanged (live Clock/Maps/Calendar cut to the exact N9 icon silhouette, real day on Calendar). Verified by compiling all Kotlin sources locally against android.jar (API 34) with kotlinc 1.9.24.

## 1.0.34-beta — 30 December 2026

- **Clock, Maps and Calendar live icons in the exact shape of the other icons**: the live Clock (real hands) and Maps (needle to real north) tiles were approximated rounded rectangles, visibly squarer than the original N9 squircle around them. All three live icons are now cut with the alpha silhouette of an original N9 icon, so outline, inset and corner curve match the neighbouring icons exactly, folder mini-icons included.
- **Live Calendar day**: the Calendar icon is drawn live with the real day of the month (orange header, binder holes, big orange number), refreshed when home is shown and at midnight while home is on screen. The phone's own calendar and maps apps are recognised whatever their package, so they get the live day / north icons too.

## 1.0.33-beta — 30 December 2026

- **Every folder can be renamed again**: the smart sort created its family folders within the same millisecond and they shared one id (the timestamp), so opening any of them in Settings → Applications → Dossiers always edited the first, Social, and the saved store (keyed by id) kept only the last. Folder ids are now unique (UUID), duplicates are repaired whenever the arrangement is saved, and a saved layout already carrying duplicate folder ids is rebuilt once on load — family folders recreated with the short names (Social, Média, Bureau, Outils, Store, GPS, Web, Jeux) and their apps re-filed, so each category opens and renames on its own.

## 1.0.32-beta — 30 December 2026

- **Black display bug fixed**: after the smart sort (or a folder edit in Settings), the grid could stay dimmed around a black, empty folder box with a big void under the folders. Folders are now matched by id (their objects are rebuilt by the sort), an open folder whose contents changed elsewhere closes cleanly, and button opacities always settle back to their resting value even if an animation was interrupted.
- **Short, intuitive smart-folder names**: Social, **Média**, Bureau, Outils, Store, **GPS**, **Web**, Jeux. Folders already created under the long names (Multimédia, Navigation GPS, Navigateurs et Web) are renamed automatically, without re-running the smart sort.

## 1.0.31-beta — 30 December 2026

- **Readable folder names**: the folder name field (creating/renaming in the grid, and in settings) is now opaque white with bold black text, instead of grey on translucent white over the black folder box.
- **Options → Applications → Folders**: create and rename folders, and choose a folder's apps from a searchable alphabetical list with the small MeeGo switches (icon, name, switch). Switching an app on files it in the folder; switching it off puts it back in the grid, just after the folder.
- **One app, one folder**: an app already filed no longer appears in the other folders' lists. To move it, switch it off in its folder first, then on in the new one (dragging in the grid still works).
- **Smart folder mode** (same menu): creates or reuses Social, Multimedia, Office, Tools, Store (online shops: Amazon, F-Droid…), GPS navigation, Browsers and Web, and Games folders, and files the matching apps into them (Android category, N9 role, recognised name/package), wherever they were. Unrecognised apps and manual folders holding them stay put; a manual folder emptied by the sort is removed. It is a one-shot sort: nothing re-sorts by itself afterwards, so an app moved by hand stays where it was put. The current folder look (icon, mini icons, black arrow box) is unchanged.

## 1.0.30-beta — 30 December 2026

- **Feed posts can be erased with the small red cross**: holding Today now shows the same red ✕ badge on every feed post as on notifications — chosen apps' posts, RSS/podcast articles and episodes, and ESPN live scores. Tapping it removes the item at once, with the same slide-out animation.
- **Erased items do not come back**: erased app posts and RSS items are remembered like already-read articles (last 1,000), so neither refresh nor re-reading active notifications brings them back; an updated notification (new time) can post again. An erased ESPN score stays gone across refreshes too, other matches of the competition remain.
- Personal blocks (Quote, EPUB book, Horoscope, Games) get no cross: they are still controlled by their options in the Feed menu.

## 1.0.29-beta — 30 December 2026

- **Feed notifications back to the original AmiiGo path**: compared with the original project (where notifications work), the listener is no longer disabled/re-enabled to force a rebind (added in 1.0.18; on some phones that drops the binding, or the access itself, and chosen apps stop posting) — only `requestRebind` is asked, and the component is never touched. `isFeed`/`skip`/`onPosted` are the original ones again (group summaries excluded, child notifications post), with the diagnostic and self-test kept, plus one safety net: when no child of a group becomes a post, the summary posts instead on re-reading active notifications.
- **App-notifications block first in the feed** (one-time migration, order still editable): as in the original, app posts arrive right under the Feed heading instead of after quote, EPUB, horoscope, ESPN and games, where a LinkedIn post looked like it never arrived.

## 1.0.28-beta — 30 December 2026

- **LinkedIn group notifications reach the feed**: a group summary is only dropped when one of its child notifications actually becomes a feed post; when the children are empty or unreadable to the listener, the summary (its inbox lines carry the headlines) posts instead, both on arrival and when active notifications are re-read. Icon/extras failures no longer silently lose the post, and every decision is recorded for the diagnostic.
- **App-notifications block before RSS** (one-time migration, order still editable): an app post is no longer buried under dozens of RSS headlines.
- **LinkedIn tracking line** in Feed → Notifications des applications, like Reddit and Amazon: chosen or not, active count, last received and what became of it.

## 1.0.25-beta — 30 December 2026

- **French interface and icon names** when the phone is in French: the names under the N9 icons (Téléphone, Recherche, Calendrier, Horloge, Appareil photo, Galerie, Musique, Vidéo, Boutique, Réglages, Calculatrice…), the Customize Applications menu (Échelle, Taille du texte, Taille des icônes, Icônes, Forme des icônes), settings sections, the Terminé button and the view names (Applications, Aperçu, Aujourd’hui), via `values-fr` resources and locale-aware role names. Other apps keep the name the phone already gives them; a hand-renamed app keeps its name.
- **Professional apps switch** in Customize Applications (and Settings → Applications): turning it off pauses the work profile itself through Android quiet mode (its apps stop running and notifying) and takes professional apps out of the grid, search, recents and previews; turning it back on brings them back where they were, folders included (Android may ask for the phone code). If Android refuses the pause, they are only hidden in Meego Update and the menu says so. Reloading no longer rewrites the saved launcher order, so hiding or pausing apps no longer loses their places.

## 1.0.23-beta — 30 December 2026

- **Feed menu reorganised into clear sub-menus**: the one long mixed page is gone. The Feed menu now opens on a short main menu — **Flux RSS et podcasts**, **Notifications des applications**, **Contenu du feed**, **Sport en direct (ESPN)** and **Ordre du feed** — each opening its own sub-menu (Back returns to the main menu). RSS/podcast feeds and app notifications are no longer mixed in the same list: the RSS sub-menu holds the feed list and the single add/search/OPML entries, the app-notifications sub-menu holds access, chosen apps and the diagnostic. A feed added from search opens straight into the RSS sub-menu, highlighted as before. In the feed itself they are now two separate blocks in the feed order too ("Flux RSS et podcasts" and "Notifications des applications", the latter inserted just after the former, keeping the chosen order).
- **MeeGo logo**: "Mee" in black and "Go" in magenta on a white plaque, at the top of the Feed menu and on the About page, and as the app icon.

## 1.0.22-beta — 30 December 2026

- **Live Clock icon**: with the N9 icons, the Clock icon's hands show the real time, orange second hand included, updated while home is on screen.
- **Live Maps icon**: its compass needle points to real (magnetic) north from the phone's orientation sensor, the "N" riding with the needle; rotate the phone and the needle stays on north.
- **Alarm beside the ringer status**: when an alarm is set, its icon sits in the status bar right next to the vibrate/silent icon (vibrate now has its own icon, distinct from silent). Alarm and ringer state are re-read on returning home and every minute, and OEM clocks that only fill NEXT_ALARM_FORMATTED are recognised too.

## 1.0.21-beta — 30 December 2026

- Black Android Recents: the system multitasking backdrop follows the phone wallpaper, so a black system wallpaper is applied once (chosen picture heavily darkened), with a "Multitâche noir" switch in Customize Today.

## 1.0.20-beta — 30 December 2026

- **The battery icon is no longer slightly clipped** at the top left: the status bar row starts further in from the rounded corner (the clock gets the same inset on the right), including on phones that don't report their corner radius.
- **Tapping the time opens the clock**: the phone's own clock app (found by its clock role, whatever its package), instead of the status menu. Pulling down still opens the notification shade, and tapping elsewhere on the bar still opens quick settings.

## 1.0.19-beta — 29 December 2026

- **Feed notifications audited end to end and hardened**: a chosen app's post is now dated by its arrival time (not the app's event time, which could bury it under RSS headlines), ongoing/live notifications from chosen apps are no longer filtered out by the system-notifications setting, one unreadable notification can no longer block the whole batch, a group summary posted before its children is removed when they arrive (no duplicates), an updated notification replaces its previous post, posts without a launcher icon get a fallback icon, active notifications are re-read on returning to Today, the listener reconnect cycle can run again after a later disconnect, and the persistent feed is saved atomically.
- **Visible diagnostic in Feed options**, under Apps in the feed: notification access, whether Android has actually bound the listener, how many active notifications there are (and how many from the chosen apps), and the last app post received — so it can be checked at a glance.
- **The full-screen reader closes with the small red cross** from the screenshot (the N9 red close badge) at the top right, instead of the large dark grey disc.

## 1.0.18-beta — 29 December 2026

- **Chosen apps' notifications reach the feed again**: group summaries with no child notification are kept as feed posts, social notifications that only fill the alternative title/text fields (big title, conversation title, inbox lines) are read, the notification listener is reconnected when access is granted but Android left it unbound after an update, and RSS headlines can no longer evict every app post from the persistent feed.
- **Feed options say when notification access is missing** and offer reconnecting it, instead of silently showing chosen apps that can never post.
- **The full-screen reader uses the real AmiiGo button bar** (the same dark Feed / Settings / Done pills), so Supprimer / Écouter / Original look integrated instead of red and blue buttons.

## 1.0.17-beta — 29 December 2026

- **The News and Sport info sections are removed** from the feed options: no more duplicate switches, address lists, or add/search entries shown twice.
- **One single "Flux RSS" list** in the Feed menu holds every feed (news, sport info, podcasts including L'After Foot and the OPML feeds), migrated once with their names and on/off state; a feed deleted from this list does not come back.
- **One single way to add a feed**: search by name, add by address/account, or OPML import — each appearing once, and the add dialog no longer offers search again.
- Headlines land in the feed's "Flux RSS et applications" block (at most 5 unread items per feed), still opening in the full-screen reader. ESPN live sport and its followed competitions stay, as their own block in the feed order.

## 1.0.16-beta — 29 December 2026

- **The feed reader is now full screen**: tapping a news, sport or RSS article (or a podcast episode) opens the reading popup over the whole display, with the ✕ close cross at the top right.
- **Delete at the bottom left**: the old Close button there is replaced by **Supprimer**; closing is done with the top cross.
- **Already-read feed items are not shown again**: opening an article or episode in the reader (or deleting it) marks it as read for good — it leaves the feed at once and refreshes do not bring it back, in News, Sport info and general RSS/podcast sources alike. The last 1,000 read items are remembered.

## 1.0.15-beta — 29 December 2026

- **A feed added from search now shows in the menu straight away**: the search window closes on success, the new feed goes to the top of its list (News, Sport info or general sources), the menu scrolls to it and its row is highlighted. Tapping a result already present (✓) also opens the right menu on that feed instead of only saying it exists, including when the directory returns a slightly different form of the same address.

## 1.0.14-beta — 29 December 2026

- **The Sport section is removed**: no more "Sport" row to open in the feed and no separate Sport screen.
- **Sport news RSS feeds stay** in the feed (franceinfo, L'Équipe, RMC Sport, L'After Foot…), each switchable, opened in the reader, with editable addresses and podcast/RSS search as before.
- **ESPN live sport, straight in the feed**: live, upcoming and finished scores, refreshed every 5 minutes and on Refresh; tapping a match opens its ESPN detail.
- **Configurable in the menu** (feed options): a **Live sport (ESPN)** switch, then **ESPN competitions to follow**, one switch per competition (Ligue 1, Champions League, Europa, Premier League, Liga, Serie A, Bundesliga, Ligue 2, rugby, F1, UFC, NBA, ATP/WTA tennis, NFL, NHL). Only ticked competitions are fetched; unticking removes its scores from the feed at once. On first launch the old Sport section choice is kept if it was an ESPN competition, otherwise Ligue 1 only.

## 1.0.13-beta — 29 December 2026

- **Feed reader popup**: tapping a news, sport or RSS article opens a reading window with the article text only, without loading the website page. No scripts run, so no ads, cookie banners or page warnings cover the text. Picture, source, date, scrolling selectable text, Close and Original buttons; when a site only provides a preview, the window says so and keeps Original available.
- **Podcasts**: tapping an episode opens its description in the reader, with a Play button for the audio.
- **L'After Foot (RMC) is added directly** to Sport, enabled, with no address to paste, and is also offered as a direct suggestion in search.
- **Podcast / RSS search engine** in the feed options (News, Sport, Sources and Add a source): type a name, then tap a result to add it. Podcast results come from the Apple Podcasts France catalogue and RSS results from the Feedly directory, with no account, key or address to know. Feeds are checked before being kept and ones already present are marked ✓.

## 1.0.12-beta — 29 December 2026

- **Pasted feed addresses are accepted even with a label around them**: text such as “Adresse podcast L'After Foot RMC : https://…” now has the URL extracted, Markdown backticks and trailing punctuation are ignored, and podcast hosts such as Simplecast get a second read attempt before giving up.
- **L'After Foot (RMC) is seeded once in Sport**, enabled, and can be switched off without deleting it.

## 1.0.11-beta — 29 December 2026

- **Every feed can be switched on or off without deleting it**: News addresses, Sport addresses and general sources each get a switch in the feed options. Off, its headlines leave the feed and it is no longer fetched, but it stays listed (dimmed) ready to switch back on; on again, it is re-read straight away. A counter shows how many are on.
- **Mathieu's OPML feeds are seeded once**: 20 Minutes High-Tech, People, Économie and À la une plus franceinfo headlines under News; RMC Sport Fil Sport, Boxe, Coupe du Monde, Jeux Olympiques, Ligue 1, Mercato and Premier League under Sport. New ones start switched off so the feed is not flooded; he turns on the ones he wants to see.
- **Import an OPML file** from the feed options: all its feeds join the general sources (no duplicates with News/Sport), each switchable afterwards.

## 1.0.10-beta — 29 December 2026

- **Large podcast feeds (Simplecast, e.g. L'After Foot) now load**: a pasted RSS/podcast address is read once instead of twice, the app announces itself as an RSS reader with a browser fallback, only the newest episodes are downloaded instead of the whole 2,000-episode history, and the XML parser tolerates stray characters/entities with a loose-extraction fallback. The repeated podcast cover is downloaded once, and the newest item of each News/Sport address stays visible in the feed.

## 1.0.9-beta — 29 December 2026

- **News and sport feed addresses are editable**: the current addresses (franceinfo headlines, Le Monde front page, franceinfo sport, L'Équipe) are listed in full in the feed options; tap one to edit or delete it, add another RSS or podcast address to News or Sport, or restore the original addresses. Addresses are checked before being kept and headlines reload straight away.
- **General feed sources are editable too**: tap a source added through **Add a source** to change its RSS/podcast address or remove it; the old address's posts or episodes leave the feed.

## 1.0.8-beta — 29 December 2026

- **News and sport return to the original feed**: headlines directly in the feed again, with separate News and Sport switches; the 1.0.7 News & Sport section is removed.
- **Manual RSS adding is back to the original menu only** (**Add a source**); the direct RSS/podcast address entry from 1.0.7 is removed.
- Current-game picture and editable feed order from 1.0.7 are kept, with News and Sport as separate orderable blocks.

## 1.0.7-beta — 29 December 2026

- **Current-game picture** in the feed and the games library: a screenshot of the game being played, or a drawn cover with the game's name — no more green square.
- **Feed order is editable** in the view options (Quote, EPUB book, Horoscope, News & Sport section, Games, RSS/podcast/app posts), move up/down with immediate effect.
- **News and sport leave the feed headlines** for a single News & Sport section to open, with headlines, links and the full sport module.
- **RSS, Atom or podcast addresses can be pasted directly** into the feed; podcast cover, episode duration and audio playback on tap.

## 1.0.6-beta — 29 December 2026

- **EPUB reader ported exactly from BookOS**: true full screen, title/chapter/page/progress header, bottom dock SOMM / Aa / LIRE / speed / PAGES-SCROLL / FERMER, left and bottom-right tap zones, long-press previous/next paragraph, centre tap toggles the controls, real StaticLayout pagination and Pages/Scroll modes.
- **Full Aa menu**: reading font, 14–26 pt size, line spacing, justification, hyphenation, paragraph style, side margins, volume-key behaviour, speech engine, speech speed and voice.
- **Reading theme is now only White (paper) or OLED Black (pure black)**.
- **French-from-France voice only (fr-FR)**: fr-CA Canadian-accent voices are excluded from the picker and from automatic selection, and a previously saved Canadian voice is forgotten on migration. Highlighted spoken paragraph with automatic paragraph, page and chapter advance.

## 1.0.5-beta — 29 December 2026

- **Sport in the feed**: full module with 12 sports, leagues, live scores and news.
- **Built-in EPUB reader**: full screen, bottom buttons, Aa layout menu (size, line spacing, margins, Paper/Sepia/OLED night themes, font, alignment), table of contents, reading progress, Google voice first with voice and speed choice, highlighted paragraph, volume keys turn pages and adjust sound while listening.
- **Games in the feed**: Game Boy / Game Boy Color library (manual .gb/.gbc ROM import, long press to remove), realistic console on OLED black, D-pad left, B/A diagonal, tilted Select/Start pills, palettes, sound, battery save and save state.

## 1.0.4-beta — 29 December 2026

### Changed
- **Meego Update replaces MeeGo**: the whole Project AmiiGo 1.0.4-beta codebase now lives in the `Meego_Update` repository instead of the former MeeGo launcher. Displayed app name is **Meego Update**; Android package and stable signing key are kept from MeeGo (versionCode 249) so it installs over the previous launcher without uninstalling.

### Added
- **Personal blocks in the Today feed**, each optional in Customize Today and in the Feed screen: the day's inspirational quote (538 quotes, tap for another), the current EPUB book (choose the file once; cover, title and author are read from the book, tap to open it in your reader), the day's horoscope for your sign, news headlines (franceinfo, Le Monde) and sport headlines (franceinfo, L'Équipe), opened on tap and refreshed with the feed.

### Fixed
- Notification and feed icons are no longer clipped flat at the top: they sit inset inside their box.

## 1.0.3-beta — 19 December 2026

### Added
- **Notification badges** (Customize Applications): a dot or a count on the icons of apps with notifications, and the total on folders. Off by default, as on the N9, which kept notifications in its Events view.
- **Double tap to sleep** (Home settings → Appearance): double tap an empty part of home or the status bar to turn the screen off, as the power key does (fingerprint and face unlock still work). Uses Shizuku when it's allowed, otherwise Harmattan Home's accessibility service, which only turns the screen off.
- **Now Playing wallpaper** (Customize Today → Wallpaper): while music plays, the wallpaper is the artist's photo, cross-fading back to your own picture when it stops. Players only share album art with other apps, so the photo is looked up by artist name on Deezer (no account) and kept on the phone; the album art is used until it arrives, or when Deezer has no photo.
- **First-run tour**: on the first start, a short tour in the style of the N9's own swipe tutorial (its button, dimming and wording): a welcome, where Harmattan Home comes from, a look at the three home screens (flick through them), the main gestures, and the permissions it needs with an Allow button for each one still missing. Take it again from Settings → About → Take the tour.

### Changed
- **App badges on notifications and feed posts** show the app's icon in the N9 shape, hanging off the picture's bottom-right corner, as in Android's notification pop-ups.

## 1.0.2-beta — 29 October 2026

### Added
- **About** (Settings → About): Harmattan Home's icon and version, Create backup, Restore backup and Check for updates (looks for a newer release on GitHub), and these release notes.
- **Search as an app:** the N9 Search has its own icon in Applications, with any icon style. Google's app now shows as itself.
- **Rename apps** (Customize Applications): give any app your own name; "Original name" puts it back.

### Changed
- Recents is now called **Overview**, with its own icon in Home settings.
- **Home settings:** categories slide in and out as N9 pages do; the Appearance icon matches the others.
- **Customize Today** keeps System notifications; the status bar, scroll bars, gesture pill and pull down settings are in Home settings (Status bar and Appearance). Backup and restore moved from Customize Overview to About.
- Holding Today shows **Feed** and **Settings** (the Home editor is a pinch away).
- Customize Applications: **Icons** comes before **Icon shape**, and both are camera-style grids, four to a row, each tile showing the icon it gives.

### Fixed
- Apps that change their own icon (such as Duolingo) no longer jump to the end of Applications or out of their folder when it changes.

## 1.0.1 — 27 October 2026

### Added
- **Search, as the N9's.** A search screen rebuilt from the N9 Search app's own firmware artwork: the light grey sheet with rounded corners, the header strip, and the N9 text field with its blue border (Nokia Pure Light 24 px, prompt in the N9's grey). Results list each app with its icon, name and "Application"; matches at the start of a name come first, then a word inside it, then anywhere. The last row searches the web. Back or Home closes it.
- **Ways into Search:** pull down at the top of any view, or tap the Search icon in Applications (it no longer opens Google's app).
- **Pull down setting** (Customize Today → System): Search (default), Quick settings, or Off.
- **Pinch for the Home editor:** pinch in on Applications or Today. On Recents, pinching in switches to small tiles first, then opens the Home editor.
- **Feed button** beside Home editor when you hold Today, opening the feed's settings on their own page.
- **Dark top switch** (Customize Today → Wallpaper) to turn off the dark shade behind the date and weather.
- **Phone wallpaper too** (Customize Today → Wallpaper): also sets your picture as Android's home wallpaper, so Recents shows the same one. Off by default; the lock screen keeps its own.

- **Backup and restore** (Customize Recents → Backup): saves app positions, folders, hidden apps, sizes and icon settings, the wallpaper and its settings, feed sources and apps, and the weather place to one file you can keep anywhere. Restoring replaces them and restarts home. Recents aren't included.

### Changed
- **Endless parallax:** the wallpaper keeps scrolling the same way as you swipe round the views, a quarter of the screen per view. Every other copy is mirrored so the joins don't show.
- **Dark top** fades in as Today arrives, instead of growing with the swipe, and fades out as you scroll down the feed.
- **Holding Today** dims the whole view, wallpaper and empty space included, with the ✕ buttons drawn on top. The ✕ buttons are smaller and sit on the corner of each notification's icon.
- **Back to top** appears once five posts have scrolled by, and slides up into place (and back down) as it fades. The Done button on Customize sheets slides in the same way.
- **Customize sheets:** settings start further below the preview, and fade out as they scroll up under it instead of being cut off.
- **Customize Today preview** shows the status bar again (N9 or Android style, following the setting), all notifications, then the feed.
- **Feed settings** moved out of Customize Today into the new Feed page.
- **Pull down set to Off:** the top edge now follows your finger at half speed and springs back, as the N9's edges do, instead of a short stiff stretch.

### Fixed
- Black strips at the sides of the wallpaper when swiping into Today.
- A folder could keep its ✕ after leaving edit mode (once an app had been dropped into an empty folder).
- Holding Today while the feed was still moving (or moving under the finger) brought up the toolbar.
- Holding Today left the wallpaper and the area below the notifications undimmed, with a gap at the left edge.
- The Add a source example no longer names a particular website.
- Tapping Done on the Feed page went to Recents instead of back to Today.
- Some photos were saved cut off, with a black lower part (and passed to Android that way). Android's photo picker hands apps a filtered copy that was damaged for some Samsung photos; wallpapers are now chosen with Android's file chooser, and a picture is only swapped in once it's been read and saved whole.

### Battery
- The N9 status bar stops its clock tick and its twice-a-second Wi-Fi activity check while you're in other apps; they used to keep running behind them.

### Notes
- Apps turning half see-through while you rearrange them matches the N9: its stylesheet sets `SwipeLauncherButtonStyle:edit-mode-enabled { opacity: 0.5 }`.
- After swiping up out of an app, home can't be scrolled for a moment. This comes from Android: One UI holds touches back from home until its own swipe-home transition ends (measured on a Galaxy Z Flip7), so it can't be changed from the app.
- New firmware artwork in `app/art/n9-1x/` (upscaled by `tools/hd_assets.py`): `n9_textedit`, `n9_textedit_selected`, `n9_search_header`, `n9_icon_search`.
