package org.einklauncher.home.tarot

import org.einklauncher.home.R

object TarotDeck {

    val MAJOR_ARCANA: List<TarotCard> = listOf(
        TarotCard(
            0, 0, "", "LE MAT", ArcanaSuit.MAJOR,
            "Liberté • Élan imprévu • Commencement • Instinct",
            "Errance • Fuite • Imprudence • Refus de voir",
            "Une impulsion irrésistible vous pousse hors des sentiers tracés. Le Mat marche vers l'inconnu sans craindre le gouffre : il invite à oser un départ neuf avec confiance et légèreté.",
            "L'élan se disperse en fuite ou en précipitation aveugle. Prenez le temps de regarder où vous posez le pied avant de rompre un équilibre.",
            "Rencontre inattendue ou besoin d'air frais dans le lien. Évitez les promesses hâtives.",
            "Nouvelle voie, reconversion ou idée audacieuse à tester sans rigidité.",
            "Lâcher prise sur le contrôle absolu et écouter l'appel silencieux de l'intuition."
        ),
        TarotCard(
            1, 1, "I", "LE BATELEUR", ArcanaSuit.MAJOR,
            "Initiative • Talent • Potentiel • Commencement",
            "Hésitation • Dispersion • Illusion • Manque d'assurance",
            "Tous les outils reposent déjà devant vous. Le Bateleur annonce le moment exact d'agir, d'improviser avec adresse et de donner forme à une idée neuve.",
            "L'énergie créative reste bloquée ou se perd en artifices. Méfiez-vous des paroles creuses et revenez à un acte concret.",
            "Séduction vive, début d'histoire ou jeu d'esprit. Clarifiez vos intentions.",
            "Lancement de projet, prise d'initiative remarquée, apprentissage rapide.",
            "Vous êtes l'artisan de votre réalité : passez de la pensée à la matière."
        ),
        TarotCard(
            2, 2, "II", "LA PAPESSE", ArcanaSuit.MAJOR,
            "Intuition • Secret • Sagesse silencieuse • Maturation",
            "Non-dit pesant • Isolement • Doute intérieur • Blocage",
            "La vérité se cache sous le voile et ne se livre pas dans le bruit. La Papesse recommande l'observation calme, la discrétion et la confiance en vos pressentiments.",
            "Des secrets ou des réticences émotionnelles freinent la situation. Ne restez pas enfermé dans le silence si un éclaircissement s'impose.",
            "Lien profond, pudique ou platonique. Laissez les sentiments mûrir sans forcer.",
            "Phase d'étude, de préparation discrète ou d'analyse avant toute décision.",
            "Écoutez ce qui murmure dans le calme ; la réponse est déjà inscrite en vous."
        ),
        TarotCard(
            3, 3, "III", "L'IMPÉRATRICE", ArcanaSuit.MAJOR,
            "Créativité • Abondance • Intelligence vive • Expression",
            "Surcharge • Stérilité passagère • Impatience • Excès de contrôle",
            "Une force fertile et lucide anime vos projets. L'Impératrice favorise la parole juste, l'esthétique, la croissance naturelle et la concrétisation des idées.",
            "L'énergie créatrice s'éparpille ou s'étouffe sous trop de sollicitations. Recentrez-vous sur l'essentiel et prenez soin de vous.",
            "Chaleur, charme, dialogue fluide et tendresse grandissante.",
            "Excellente période pour créer, communiquer, négocier ou faire prospérer une activité.",
            "Honorez la beauté et le vivant ; laissez vos projets éclore sans brusquerie."
        ),
        TarotCard(
            4, 4, "IV", "L'EMPEREUR", ArcanaSuit.MAJOR,
            "Structure • Stabilité • Autorité juste • Protection",
            "Rigidité • Entêtement • Abus de contrôle • Instabilité",
            "L'heure est à la construction solide. L'Empereur pose des fondations durables, établit des limites claires et transforme les intentions en résultats tangibles.",
            "Un excès de rigidité ou une lutte d'ego crispe la situation. Assouplissez votre posture ou reprenez les rênes là où le cadre manque.",
            "Besoin de sécurité, d'engagement fiable et de loyauté concrète.",
            "Consolidation, responsabilités assumées, gestion rigoureuse et respectée.",
            "La véritable maîtrise protège et rassure sans jamais écraser."
        ),
        TarotCard(
            5, 5, "V", "LE PAPE", ArcanaSuit.MAJOR,
            "Transmission • Sens • Conseil avisé • Alliance",
            "Dogmatisme • Conformisme • Rupture d'accord • Doute moral",
            "Une référence de sagesse, un mentor ou vos valeurs profondes éclairent la route. Le Pape favorise l'enseignement, les accords sincères et la recherche de cohérence.",
            "Des règles dépassées ou des conseils mal adaptés vous enferment. Osez questionner une tradition qui ne vous correspond plus.",
            "Engagement sérieux, complicité fondée sur des valeurs communes.",
            "Formation, mentorat, contrat officiel ou rôle de médiateur.",
            "Reliez vos actes à votre éthique intérieure plutôt qu'aux apparences."
        ),
        TarotCard(
            6, 6, "VI", "L'AMOUREUX", ArcanaSuit.MAJOR,
            "Choix du cœur • Harmonie • Attraction • Engagement",
            "Indécision • Tiraillement • Doute affectif • Renoncement",
            "Un carrefour décisif se présente. L'Amoureux invite à choisir non par devoir ou par peur, mais par adhésion sincère et alignement profond.",
            "L'hésitation prolonge le malaise ou divise vos forces. Assumez enfin une décision claire au lieu de ménager deux directions opposées.",
            "Élans passionnés, rapprochement décisif ou choix amoureux majeur.",
            "Collaboration harmonieuse ou arbitrage important entre deux orientations.",
            "Tout vrai choix implique un renoncement qui libère."
        ),
        TarotCard(
            7, 7, "VII", "LE CHARIOT", ArcanaSuit.MAJOR,
            "Victoire • Maîtrise • Avancée rapide • Détermination",
            "Emballement • Perte de cap • Retard • Dispersion",
            "Le mouvement s'accélère sous votre conduite. En tenant fermement des forces contraires, vous franchissez un seuil et remportez un succès mérité.",
            "Vouloir aller trop vite risque de faire dévier la trajectoire. Reprenez votre souffle et vérifiez votre cap avant d'accélérer.",
            "Relation dynamique, initiative franche ou projet commun qui avance.",
            "Progression nette, déplacement, réussite d'un défi ambitieux.",
            "Alignez votre volonté et vos émotions pour avancer d'un seul bloc."
        ),
        TarotCard(
            8, 8, "VIII", "LA JUSTICE", ArcanaSuit.MAJOR,
            "Équilibre • Vérité • Lucidité • Décision tranchée",
            "Déséquilibre • Injustice perçue • Déni • Indécision",
            "La balance s'ajuste avec une précision implacable. La Justice demande une honnêteté totale envers vous-même et annonce une décision claire, équitable et définitive.",
            "Un déséquilibre ou une vérité évitée demande réparation. Évitez la sévérité excessive envers vous-même comme envers autrui.",
            "Mise au point franche, recherche de réciprocité et d'équité.",
            "Signature, arbitrage, bilan objectif ou régularisation administrative.",
            "Regardez les faits nus, sans illusion ni complaisance."
        ),
        TarotCard(
            9, 9, "IX", "L'HERMITE", ArcanaSuit.MAJOR,
            "Retrait fécond • Discernement • Patience • Quête intérieure",
            "Isolement subi • Solitude pesante • Refus d'aide • Lenteur",
            "La lanterne n'éclaire que le pas suivant, et cela suffit. L'Hermite invite à ralentir, prendre du recul loin du tumulte et trouver votre propre lumière.",
            "Un repli trop prolongé vous coupe des autres ou fige la situation. Sortez peu à peu de votre coquille et acceptez un regard extérieur.",
            "Besoin d'espace, de sincérité profonde ou de réflexion sur le lien.",
            "Travail de fond autonome, expertise patiente, recherche rigoureuse.",
            "Dans le silence choisi naît la clarté qui survit aux tempêtes."
        ),
        TarotCard(
            10, 10, "X", "LA ROUE DE FORTUNE", ArcanaSuit.MAJOR,
            "Tournant • Cycle nouveau • Opportunité • Mouvement",
            "Résistance au changement • Répétition • Contretemps",
            "La spirale du destin tourne et clôt un cycle. Des événements imprévus ouvrent une brèche : saisissez l'instant propice avec souplesse.",
            "Un schéma répétitif persiste parce que vous résistez à l'évolution nécessaire. Acceptez de rompre la boucle.",
            "Rebondissement, rencontre fortuite ou nouveau chapitre dans la relation.",
            "Changement de rythme, opportunité soudaine, réorganisation à saisir.",
            "Rien ne demeure immobile ; trouvez votre axe calme au centre de la roue."
        ),
        TarotCard(
            11, 11, "XI", "LA FORCE", ArcanaSuit.MAJOR,
            "Courage calme • Maîtrise douce • Vitalité • Persévérance",
            "Doute de soi • Colère contenue • Fatigue • Impulsivité",
            "La vraie puissance ne force rien : elle apprivoise. Vous disposez de l'endurance morale et du sang-froid nécessaires pour surmonter l'épreuve sans brutalité.",
            "La fatigue ou la crainte entament votre assurance, ou une pulsion menace de déborder. Revenez à la douceur ferme.",
            "Passion maîtrisée, fidélité courageuse, capacité d'apaiser une tension.",
            "Tenue exemplaire sous pression, négociation délicate menée avec tact.",
            "Domptez vos ombres en les regardant en face plutôt qu'en les niant."
        ),
        TarotCard(
            12, 12, "XII", "LE PENDU", ArcanaSuit.MAJOR,
            "Suspension • Nouveau regard • Lâcher-prise • Maturation",
            "Blocage stérile • Sacrifice inutile • Impatience",
            "L'action directe est temporairement suspendue pour vous obliger à voir le monde à l'envers. Ce temps d'arrêt révèle une issue invisible dans la précipitation.",
            "Vous restez accroché à une situation qui vous épuise ou vous refusez un changement de perspective. Il est temps de dénouer le lien.",
            "Attente, pause réflexive ou nécessité de comprendre l'autre autrement.",
            "Projet en suspens : utilisez ce délai pour repenser toute votre stratégie.",
            "Quand vous cessez de lutter contre le courant, le sens se retourne et s'éclaire."
        ),
        TarotCard(
            13, 13, "XIII", "L'ARCANE SANS NOM", ArcanaSuit.MAJOR,
            "Transformation radicale • Fin nécessaire • Mue • Renouveau",
            "Peur de lâcher • Stagnation • Deuil inachevé",
            "La faux coupe net ce qui a achevé son temps afin de fertiliser la terre neuve. Cette mue profonde libère un espace indispensable à votre renaissance.",
            "S'accrocher à ce qui est déjà révolu rend le passage plus douloureux. Acceptez de tourner la page pour retrouver de l'air.",
            "Fin d'un ancien fonctionnement, métamorphose du couple ou libération.",
            "Clôture d'un chapitre, restructuration profonde, changement de métier.",
            "Ce qui disparaît fait place à une forme plus vraie de vous-même."
        ),
        TarotCard(
            14, 14, "XIV", "TEMPÉRANCE", ArcanaSuit.MAJOR,
            "Apaisement • Alchimie • Mesure • Guérison",
            "Excès • Impatience • Désaccord • Manque de lien",
            "Deux courants opposés se mêlent avec fluidité. Tempérance apporte la guérison, la diplomatie, le juste tempo et la réconciliation patiente.",
            "Les extrêmes ou la précipitation rompent l'harmonie. Rétablissez la mesure dans vos échanges et votre rythme quotidien.",
            "Tendresse sereine, réconciliation, entente subtile et durable.",
            "Travail d'équipe fluide, compromis intelligent, transition en douceur.",
            "La grâce réside dans la circulation libre entre les contraires."
        ),
        TarotCard(
            15, 15, "XV", "LE DIABLE", ArcanaSuit.MAJOR,
            "Désir puissant • Magnétisme • Lucidité sur l'ombre • Ambition",
            "Libération d'une emprise • Rupture de chaîne • Prise de conscience",
            "Vos pulsions, attaches matérielles ou fascinations demandent à être reconnues sans hypocrisie. Le Diable révèle une énergie brute immense, mais gare aux liens qui asservissent.",
            "Les chaînes se desserrent : vous prenez conscience d'une dépendance ou d'une illusion et commencez à vous en affranchir.",
            "Attraction magnétique intense ; veillez à préserver votre liberté mutuelle.",
            "Forte ambition financière ou pouvoir d'influence : restez intègre.",
            "Votre ombre recèle une force vitale dès lors qu'elle ne vous gouverne plus."
        ),
        TarotCard(
            16, 16, "XVI", "LA MAISON DIEU", ArcanaSuit.MAJOR,
            "Éclair de vérité • Rupture libératrice • Réveil brutal",
            "Secousse retardée • Crainte de l'effondrement • Tension interne",
            "Ce qui reposait sur un mur trop étroit éclate au grand jour. Le choc est vif, mais l'éclair ouvre enfin le toit vers le ciel et brise une prison devenue trop petite.",
            "Vous tentez de contenir une faille déjà visible. Mieux vaut accompagner le changement volontairement que subir l'explosion.",
            "Révélation soudaine ou crise salutaire qui dissipe les faux-semblants.",
            "Bouleversement imprévu qui oblige à reconstruire sur des bases plus saines.",
            "Parfois la foudre détruit seulement ce qui vous empêchait de grandir."
        ),
        TarotCard(
            17, 17, "XVII", "L'ÉTOILE", ArcanaSuit.MAJOR,
            "Espoir • Clarté • Sérénité • Inspiration pure",
            "Découragement • Perte de foi • Sensibilité à vif",
            "Après l'orage, le ciel s'ouvre sur une lumière calme et fidèle. L'Étoile annonce apaisement, protection subtile, authenticité et juste place dans le monde.",
            "Le doute voile momentanément votre horizon. Revenez à des gestes simples et sincères pour retrouver confiance.",
            "Lien lumineux, vulnérabilité partagée, espoir renouvelé.",
            "Vocation claire, créativité inspirée, projet aligné et bien accueilli.",
            "Vous êtes guidé : offrez au monde ce que vous avez de plus vrai."
        ),
        TarotCard(
            18, 18, "XVIII", "LA LUNE", ArcanaSuit.MAJOR,
            "Inconscient • Rêves • Mystère • Sensibilité profonde",
            "Dissipation du brouillard • Vérité révélée • Peur apaisée",
            "Le chemin traverse une nuit où les ombres déforment les contours. La Lune éveille l'imaginaire et les mémoires enfouies, mais demande de ne pas confondre crainte et réalité.",
            "Le brouillard commence à se lever et les malentendus se clarifient. Une angoisse nocturne perd son pouvoir à la lumière du jour.",
            "Émotions intenses, non-dits ou projections à éclaircir avec douceur.",
            "Zone floue ou informations incomplètes : vérifiez les faits avant d'agir.",
            "Explorez vos profondeurs sans vous perdre dans leurs mirages."
        ),
        TarotCard(
            19, 19, "XIX", "LE SOLEIL", ArcanaSuit.MAJOR,
            "Joie • Rayonnement • Réussite claire • Fraternité",
            "Succès retardé • Doute passager • Fatigue solaire",
            "Une clarté franche dissipe les ombres. Le Soleil apporte chaleur, vitalité, reconnaissance sincère et bonheur partagé sans détour.",
            "La lumière est bien là, mais un nuage de réserve ou de fatigue vous empêche d'en profiter pleinement. Autorisez-vous la simplicité.",
            "Entente radieuse, loyauté, complicité chaleureuse et épanouissante.",
            "Réussite visible, collaboration fructueuse, climat de confiance.",
            "Rayonnez sans crainte : la clarté nourrit tout ce qu'elle touche."
        ),
        TarotCard(
            20, 20, "XX", "LE JUGEMENT", ArcanaSuit.MAJOR,
            "Éveil • Appel intérieur • Renaissance • Libération",
            "Auto-jugement sévère • Hésitation à répondre • Regrets",
            "Un appel net résonne et réveille ce qui sommeillait. Le Jugement marque une absolution du passé, une prise de conscience majeure et un passage à un niveau supérieur.",
            "La crainte du regard des autres ou un remords ancien freinent votre envol. Pardonnez-vous et répondez à ce qui vous appelle.",
            "Renouveau décisif, réconciliation profonde ou révélation du cœur.",
            "Vocation affirmée, nouvelle importante, promotion ou bilan libérateur.",
            "Relevez-vous de vos anciennes peaux : une vie plus vaste commence."
        ),
        TarotCard(
            21, 21, "XXI", "LE MONDE", ArcanaSuit.MAJOR,
            "Accomplissement • Plénitude • Ouverture • Couronnement",
            "Cycle presque achevé • Dernier détail • Peur de conclure",
            "La boucle s'accomplit dans l'harmonie totale. Le Monde célèbre la réussite complète, l'ouverture vers l'extérieur et la pleine possession de vos moyens.",
            "Vous touchez au but, mais un dernier fil reste à nouer avant de clore le chapitre. Finalisez ce qui demeure en suspens.",
            "Épanouissement, unité profonde, horizon partagé vers l'extérieur.",
            "Aboutissement d'un grand projet, reconnaissance, ouverture internationale.",
            "Vous êtes entier : chaque étape traversée trouve enfin sa place."
        )
    )

    val FULL_DECK: List<TarotCard> by lazy {
        val list = mutableListOf<TarotCard>()
        list.addAll(MAJOR_ARCANA)
        var nextId = 22
        val suits = listOf(ArcanaSuit.BATONS, ArcanaSuit.COUPES, ArcanaSuit.EPEES, ArcanaSuit.DENIERS)
        for (suit in suits) {
            for (rank in 1..14) {
                list.add(buildMinorCard(nextId++, suit, rank))
            }
        }
        list
    }

    private fun buildMinorCard(id: Int, suit: ArcanaSuit, rank: Int): TarotCard {
        val rankName = when (rank) {
            1 -> "AS"
            11 -> "VALET"
            12 -> "CAVALIER"
            13 -> "REINE"
            14 -> "ROI"
            else -> rank.toString()
        }
        val roman = when (rank) {
            1 -> "I"
            2 -> "II"
            3 -> "III"
            4 -> "IV"
            5 -> "V"
            6 -> "VI"
            7 -> "VII"
            8 -> "VIII"
            9 -> "IX"
            10 -> "X"
            11 -> "V"
            12 -> "C"
            13 -> "D"
            else -> "R"
        }
        val suitPrep = when (suit) {
            ArcanaSuit.BATONS -> "DE BÂTONS"
            ArcanaSuit.COUPES -> "DE COUPES"
            ArcanaSuit.EPEES -> "D'ÉPÉES"
            ArcanaSuit.DENIERS -> "DE DENIERS"
            else -> ""
        }
        val (domain, kwUp, kwRev, descUp, descRev) = when (suit) {
            ArcanaSuit.BATONS -> SuitText(
                "Feu • Volonté & Création",
                "Élan • Passion • Initiative • Courage",
                "Impulsivité • Fatigue • Retard d'action",
                "L'énergie des Bâtons parle de désir, d'action et de feu créateur au degré $rankName : une dynamique vive cherche à s'exprimer.",
                "L'élan se heurte à la dispersion ou à l'impatience. Canalisez votre feu avant d'agir."
            )
            ArcanaSuit.COUPES -> SuitText(
                "Eau • Émotions & Liens",
                "Sensibilité • Affection • Intuition • Partage",
                "Émotion retenue • Susceptibilité • Illusion",
                "L'énergie des Coupes éclaire la vie du cœur, les liens et la réceptivité au degré $rankName : laissez circuler ce que vous ressentez.",
                "Un trop-plein ou une fermeture affective brouille la lecture. Revenez à l'écoute sincère."
            )
            ArcanaSuit.EPEES -> SuitText(
                "Air • Esprit & Décision",
                "Clarté • Analyse • Franchise • Tranchant",
                "Confusion mentale • Tension • Parole vive",
                "L'énergie des Épées renvoie à la lucidité, au verbe et aux défis intellectuels au degré $rankName : tranchez avec justesse.",
                "Les pensées tournent en boucle ou blessent inutilement. Apaisement et recul requis."
            )
            else -> SuitText(
                "Terre • Matière & Résultats",
                "Concret • Prospérité • Patience • Travail",
                "Blocage matériel • Inquiétude • Lenteur",
                "L'énergie des Deniers ancre la situation dans le réel, les ressources et la durée au degré $rankName : bâtissez pas à pas.",
                "Une question pratique ou financière demande de la rigueur et de la patience."
            )
        }
        val rankNuance = when (rank) {
            1 -> "Germe pur et commencement puissant."
            2 -> "Dualité, équilibre ou premier choix."
            3 -> "Expansion, éclosion et premiers fruits."
            4 -> "Stabilité, cadre et pause structurante."
            5 -> "Défi, friction ou mise à l'épreuve."
            6 -> "Harmonie retrouvée et passage fluide."
            7 -> "Persévérance, stratégie et affirmation."
            8 -> "Mouvement soutenu, précision et maîtrise."
            9 -> "Maturation avancée proche de l'aboutissement."
            10 -> "Accomplissement complet d'un cycle."
            11 -> "Curiosité, apprentissage et message neuf."
            12 -> "Action en mouvement, quête et audace."
            13 -> "Maîtrise intérieure, maturité et accueil."
            else -> "Autorité accomplie, responsabilité et rayonnement."
        }
        return TarotCard(
            id = id,
            number = rank,
            roman = roman,
            name = "$rankName $suitPrep",
            suit = suit,
            keywordsUpright = kwUp,
            keywordsReversed = kwRev,
            meaningUpright = "$descUp $rankNuance",
            meaningReversed = "$descRev ($domain).",
            loveAdvice = "Dans le domaine affectif : $rankNuance",
            workAdvice = "Sur le plan concret et professionnel : $domain — $rankNuance",
            spiritualAdvice = "Clé intérieure : accordez votre geste au rythme de l'élément ($domain)."
        )
    }

    private data class SuitText(
        val domain: String,
        val kwUp: String,
        val kwRev: String,
        val descUp: String,
        val descRev: String
    )

    val SPREADS: List<TarotSpread> = listOf(
        TarotSpread(
            id = "daily",
            name = "Lame du Jour",
            subtitle = "Une seule carte pour capter l'énergie essentielle ou répondre à une question simple.",
            layoutType = SpreadLayoutType.SINGLE,
            positions = listOf(
                SpreadPosition(0, "Présence", "L'énergie centrale et le conseil immédiat")
            )
        ),
        TarotSpread(
            id = "three_time",
            name = "Tirage Linéaire (Passé • Présent • Futur)",
            subtitle = "Vision claire de l'évolution d'une situation sur trois temps.",
            layoutType = SpreadLayoutType.LINE_THREE,
            positions = listOf(
                SpreadPosition(0, "Passé", "Les racines et ce qui a mené jusqu'ici"),
                SpreadPosition(1, "Présent", "L'état actuel et l'enjeu vivant"),
                SpreadPosition(2, "Futur", "La tendance naturelle qui se dessine")
            )
        ),
        TarotSpread(
            id = "marseille_cross",
            name = "Tirage en Croix de Marseille",
            subtitle = "Le tirage traditionnel le plus célèbre : Pour, Contre, Conseil, Réponse et Synthèse.",
            layoutType = SpreadLayoutType.MARSEILLE_CROSS,
            positions = listOf(
                SpreadPosition(0, "1. Pour", "Vos atouts, soutiens et forces en présence"),
                SpreadPosition(1, "2. Contre", "Les obstacles, freins ou résistances à affronter"),
                SpreadPosition(2, "3. Conseil", "L'attitude juste et la voie d'action recommandée"),
                SpreadPosition(3, "4. Réponse", "L'issue concrète et la réponse à votre question"),
                SpreadPosition(4, "5. Synthèse", "Le sens profond qui unifie l'ensemble du tirage")
            )
        ),
        TarotSpread(
            id = "two_paths",
            name = "Tirage des Deux Voies (Décision)",
            subtitle = "Compare deux choix distincts pour éclairer une hésitation.",
            layoutType = SpreadLayoutType.TWO_PATHS,
            positions = listOf(
                SpreadPosition(0, "Votre Position", "Votre état d'esprit au seuil du choix"),
                SpreadPosition(1, "Voie A • Dynamique", "Ce que demande la première option"),
                SpreadPosition(2, "Voie B • Dynamique", "Ce que demande la seconde option"),
                SpreadPosition(3, "Voie A • Issue", "Résultat probable de la première option"),
                SpreadPosition(4, "Voie B • Issue", "Résultat probable de la seconde option")
            )
        ),
        TarotSpread(
            id = "relational",
            name = "Tirage Relationnel (Miroir)",
            subtitle = "Explore la dynamique entre deux personnes, un couple ou une collaboration.",
            layoutType = SpreadLayoutType.RELATIONAL,
            positions = listOf(
                SpreadPosition(0, "Vous", "Votre posture, vos attentes et votre ressenti"),
                SpreadPosition(1, "L'Autre", "La posture et les attentes de l'autre personne"),
                SpreadPosition(2, "Le Lien", "Ce qui vous unit réellement au centre"),
                SpreadPosition(3, "Le Défi", "La tension ou le point de vigilance"),
                SpreadPosition(4, "L'Évolution", "La direction vers laquelle évolue la relation")
            )
        ),
        TarotSpread(
            id = "horseshoe",
            name = "Tirage en Fer à Cheval",
            subtitle = "Analyse approfondie en 7 lames incluant les influences cachées et l'entourage.",
            layoutType = SpreadLayoutType.HORSESHOE_SEVEN,
            positions = listOf(
                SpreadPosition(0, "1. Passé", "Événements passés encore actifs"),
                SpreadPosition(1, "2. Présent", "Situation immédiate"),
                SpreadPosition(2, "3. Caché", "Influences souterraines ou inconscientes"),
                SpreadPosition(3, "4. Obstacle", "Principal blocage à dépasser"),
                SpreadPosition(4, "5. Entourage", "Impact des autres et de l'environnement"),
                SpreadPosition(5, "6. Conseil", "Action clé à entreprendre"),
                SpreadPosition(6, "7. Issue", "Aboutissement le plus probable")
            )
        ),
        TarotSpread(
            id = "year_wheel",
            name = "La Roue de l'Année (12 Lames)",
            subtitle = "Un panorama complet mois par mois pour traverser un cycle entier.",
            layoutType = SpreadLayoutType.YEAR_TWELVE,
            positions = listOf(
                SpreadPosition(0, "Mois I", "Janvier / Premier mois du cycle"),
                SpreadPosition(1, "Mois II", "Février / Deuxième mois"),
                SpreadPosition(2, "Mois III", "Mars / Troisième mois"),
                SpreadPosition(3, "Mois IV", "Avril / Quatrième mois"),
                SpreadPosition(4, "Mois V", "Mai / Cinquième mois"),
                SpreadPosition(5, "Mois VI", "Juin / Sixième mois"),
                SpreadPosition(6, "Mois VII", "Juillet / Septième mois"),
                SpreadPosition(7, "Mois VIII", "Août / Huitième mois"),
                SpreadPosition(8, "Mois IX", "Septembre / Neuvième mois"),
                SpreadPosition(9, "Mois X", "Octobre / Dixième mois"),
                SpreadPosition(10, "Mois XI", "Novembre / Onzième mois"),
                SpreadPosition(11, "Mois XII", "Décembre / Clôture du cycle")
            )
        )
    )

    fun computeTheosophicalSynthesis(drawn: List<DrawnCard>): TarotCard? {
        val majorSum = drawn.filter { it.card.isMajor }.sumOf { it.card.number }
        if (majorSum <= 0) return MAJOR_ARCANA[0]
        var n = majorSum
        while (n > 22) {
            var s = 0
            var tmp = n
            while (tmp > 0) {
                s += tmp % 10
                tmp /= 10
            }
            n = s
        }
        return if (n == 22) MAJOR_ARCANA[0] else MAJOR_ARCANA.firstOrNull { it.number == n }
    }
}
