package fr.allan.zenclient.util;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Lang {
    private static final Map<String, String> FR = new HashMap<>();
    private static final List<Object[]> PATTERNS = List.of(
        new Object[]{Pattern.compile("^Notify: (.+)$"), "Notifier : %s"},
        new Object[]{Pattern.compile("^Message: (.+)$"), "Message : %s"},
        new Object[]{Pattern.compile("^Notify when (.+) finds something new$"), "Notifier quand %s trouve quelque chose"},
        new Object[]{Pattern.compile("^Draw tracers to (.+) targets$"), "Tracers vers les cibles de %s"}
    );
    private static Lang.Language current = Lang.Language.ENGLISH;
    public static boolean autoDetectPending;

    private Lang() {
    }

    public static void autoDetect(String gameLanguageCode) {
        if (autoDetectPending) {
            autoDetectPending = false;
            current = gameLanguageCode != null && gameLanguageCode.startsWith("fr") ? Lang.Language.FRENCH : Lang.Language.ENGLISH;
        }
    }

    public static Lang.Language current() {
        return current;
    }

    public static void set(Lang.Language language) {
        current = language;
    }

    public static void cycle() {
        Lang.Language[] all = Lang.Language.values();
        current = all[(current.ordinal() + 1) % all.length];
    }

    public static String t(String en) {
        if (current == Lang.Language.FRENCH && en != null && !en.isEmpty()) {
            String fr = FR.get(en);
            if (fr != null) {
                return fr;
            }

            for (Object[] p : PATTERNS) {
                Matcher m = ((Pattern)p[0]).matcher(en);
                if (m.matches()) {
                    return String.format((String)p[1], t(m.group(1)));
                }
            }

            return en;
        } else {
            return en;
        }
    }

    public static String f(String enFormat, Object... args) {
        return String.format(t(enFormat), args);
    }

    public static boolean hasFrench(String en) {
        if (en != null && !en.isEmpty() && !FR.containsKey(en)) {
            for (Object[] p : PATTERNS) {
                if (((Pattern)p[0]).matcher(en).matches()) {
                    return true;
                }
            }

            return false;
        } else {
            return true;
        }
    }

    private static void put(String en, String fr) {
        FR.put(en, fr);
    }

    static {
        put("Render", "Rendu");
        put("Camera", "Caméra");
        put("HUD", "HUD");
        put("Training", "Entraînement");
        put("Build", "Construction");
        put("Schematic Builder", "Constructeur de schémas");
        put(
            "Loads a .litematic file, projects it, lists materials and builds it in solo or as operator.",
            "Charge un fichier .litematic, le projette, liste les matériaux et le construit en solo ou en opérateur."
        );
        put("Schematic file", "Fichier de schéma");
        put("Name of a .litematic file in the schematics folder, or a full path", "Nom d'un fichier .litematic du dossier schematics, ou chemin complet");
        put("Load file", "Charger le fichier");
        put("Read the file named above", "Lit le fichier indiqué plus haut");
        put("Place at my position", "Placer à ma position");
        put("Put the schematic's corner where you stand", "Met le coin du schéma là où tu te trouves");
        put("Offset X", "Décalage X");
        put("Move the schematic along X (blocks)", "Déplace le schéma sur X (blocs)");
        put("Offset Y", "Décalage Y");
        put("Move the schematic up or down (blocks)", "Monte ou descend le schéma (blocs)");
        put("Offset Z", "Décalage Z");
        put("Move the schematic along Z (blocks)", "Déplace le schéma sur Z (blocs)");
        put("Only layer", "Une seule couche");
        put("Show only this height layer (0 = every layer)", "N'affiche que cette couche de hauteur (0 = toutes)");
        put("Projection range", "Portée de la projection");
        put("Distance in blocks where the projection is drawn", "Distance en blocs où la projection est dessinée");
        put("Show wrong blocks", "Montrer les mauvais blocs");
        put("Also mark blocks that differ from the schematic", "Marque aussi les blocs différents du schéma");
        put("Missing colour", "Couleur des manquants");
        put("Colour of blocks still to place", "Couleur des blocs à poser");
        put("Wrong colour", "Couleur des erreurs");
        put("Colour of wrong blocks", "Couleur des mauvais blocs");
        put("Materials", "Matériaux");
        put("List the blocks you still need", "Liste les blocs qu'il te manque encore");
        put("Blocks per tick", "Blocs par tick");
        put("Auto-build speed in your solo world", "Vitesse de construction auto dans ton monde solo");
        put("Build now", "Construire");
        put(
            "Place every block for you: directly in your solo world, or with the server's commands if you are operator",
            "Pose tous les blocs pour toi : directement en solo, ou avec les commandes du serveur si tu es opérateur"
        );
        put("Build with server commands", "Construire avec les commandes");
        put(
            "Use the server's own /fill commands (needs operator). Always used on a remote server",
            "Utilise les commandes /fill du serveur (opérateur requis). Toujours utilisé sur un serveur distant"
        );
        put("Commands per tick", "Commandes par tick");
        put(
            "How many /fill commands to send per tick when building with commands. A server may kick you for sending too many",
            "Combien de commandes /fill envoyer par tick en construisant avec les commandes. Un serveur peut t'expulser si tu en envoies trop"
        );
        put("Max projected blocks", "Blocs projetés max.");
        put(
            "Most blocks the projection draws at once, nearest first. High values cost FPS",
            "Nombre maximal de blocs dessinés par la projection, les plus proches d'abord. Les grandes valeurs coûtent des FPS"
        );
        put("Max blocks shown", "Blocs affichés max.");
        put(
            "Most blocks one scan keeps, nearest first. High values cost FPS",
            "Nombre maximal de blocs gardés par scan, les plus proches d'abord. Les grandes valeurs coûtent des FPS"
        );
        put("From %s to %s", "De %s à %s");
        put("Click a slider's number to type an exact value", "Clique sur le nombre d'un curseur pour saisir une valeur exacte");
        put("Click the number to type an exact value", "Clique sur le nombre pour saisir une valeur exacte");
        put(
            "Not enough memory to load this file: give the game more RAM in your launcher",
            "Pas assez de mémoire pour charger ce fichier : donne plus de RAM au jeu dans ton launcher"
        );
        put(
            "Auto-build needs operator rights on this server: it builds with the server's own commands",
            "La construction auto demande les droits d'opérateur sur ce serveur : elle utilise les commandes du serveur"
        );
        put("Stop building", "Arrêter la construction");
        put("Stop the auto-build", "Arrête la construction automatique");
        put("Open folder", "Ouvrir le dossier");
        put("Open the schematics folder", "Ouvre le dossier des schémas");
        put("Allowed servers", "Serveurs autorisés");
        put(
            "Servers whose rules or owner allow automatic building, separated by commas. Walking builds and easy place only run on these",
            "Serveurs dont le règlement ou le propriétaire autorise la construction automatique, séparés par des virgules. La construction à pied et la pose facile ne tournent que sur ceux-là"
        );
        put("Easy place", "Pose facile");
        put("Menu animations", "Animations du menu");
        put(
            "The menu opens with a zoom and a glitch, cards come in one after another, switches bounce",
            "Le menu s'ouvre avec un zoom et un glitch, les cartes arrivent l'une après l'autre, les interrupteurs rebondissent"
        );
        put("Interface sounds", "Sons de l'interface");
        put("Soft clicks and swooshes in the menu", "Clics et souffles discrets dans le menu");
        put("Toggle sounds", "Sons d'activation");
        put(
            "A rising note when a module switches on, a falling one when it switches off",
            "Une note qui monte quand un module s'allume, qui descend quand il s'éteint"
        );
        put("Custom cursor", "Curseur personnalisé");
        put("A neon mouse pointer in the menu", "Un pointeur de souris néon dans le menu");
        put("PROFILES", "PROFILS");
        put("Profile name", "Nom du profil");
        put("Name of the new profile", "Nom du nouveau profil");
        put("SAVE CURRENT", "ENREGISTRER");
        put("COPY CODE", "COPIER LE CODE");
        put("PASTE CODE", "COLLER UN CODE");
        put("click: switch   right click: delete", "clic : charger   clic droit : supprimer");
        put("A share code holds every module and setting, not your keys", "Un code de partage contient tous les modules et réglages, pas tes touches");
        put("Esc: back", "Échap : retour");
        put("Deleted %s", "%s supprimé");
        put("Switched to %s", "Profil %s chargé");
        put("Share code copied", "Code de partage copié");
        put("Setup taken from the share code", "Configuration reprise du code de partage");
        put("The clipboard holds no share code", "Le presse-papiers ne contient pas de code de partage");
        put("type a module, a profile...", "tape un module, un profil...");
        put("ON", "ON");
        put("OFF", "OFF");
        put("profile", "profil");
        put("FAVOURITES", "FAVORIS");
        put("%d starred", "%d en favori");
        put("no favourite yet: star a card", "pas encore de favori : clique sur l'étoile d'une carte");
        put("Show the modules as cards", "Afficher les modules en cartes");
        put("Show the modules as a compact list", "Afficher les modules en liste compacte");
        put(
            "The tabs: each one groups modules. The star tab holds your favourites",
            "Les onglets : chacun regroupe des modules. L'onglet étoile garde tes favoris"
        );
        put(
            "A card is a module. Its switch turns it on, a click opens its settings, a middle click binds a key",
            "Une carte est un module. Son interrupteur l'allume, un clic ouvre ses réglages, un clic molette lui donne une touche"
        );
        put("Type anywhere to search", "Tape n'importe où pour chercher");
        put("Switch everything off, load a profile, or show the modules as a list", "Tout couper, charger un profil, ou afficher les modules en liste");
        put(
            "Themes, language and size of the menu. Drag a card to move it, star it to keep it close",
            "Thèmes, langue et taille du menu. Glisse une carte pour la déplacer, mets-la en favori pour la garder sous la main"
        );
        put("%d / %d  -  click: next   Esc: skip", "%d / %d  -  clic : suivant   Échap : passer");
        put("Style", "Style");
        put("Interface", "Interface");
        put(
            "The start-up screen, the title screen and the look of the game around the modules.",
            "L'écran de démarrage, l'écran titre et l'apparence du jeu autour des modules."
        );
        put("Start-up animation", "Animation de démarrage");
        put("Start-up sound", "Son de démarrage");
        put("A short chime when the title screen first shows", "Un court carillon quand l'écran titre apparaît");
        put("Title screen", "Écran titre");
        put("A synthwave scene and the neon logo on the title screen and the menus", "Une scène synthwave et le logo néon sur l'écran titre et les menus");
        put("Seasonal touches", "Touches de saison");
        put(
            "Snow in winter, embers at Halloween, fireflies in summer on the title screen",
            "Neige l'hiver, braises à Halloween, lucioles l'été sur l'écran titre"
        );
        put("Greeting", "Salutation");
        put("Say hello under the logo, depending on the time of day", "Dit bonjour sous le logo, selon l'heure");
        put("Tips", "Astuces");
        put("Show a tip about ZenClient under the logo", "Affiche une astuce sur ZenClient sous le logo");
        put("What's new", "Quoi de neuf");
        put("After an update, show what changed", "Après une mise à jour, montre ce qui a changé");
        put("Last server button", "Bouton dernier serveur");
        put("Join %s", "Rejoindre %s");
        put("WHAT'S NEW", "QUOI DE NEUF");
        put("Scroll for older versions. Click or Esc to close", "Molette : versions précédentes. Clic ou Échap pour fermer");
        put("Good night, %s", "Bonne nuit, %s");
        put("Good morning, %s", "Bonjour, %s");
        put("Good afternoon, %s", "Bon après-midi, %s");
        put("Good evening, %s", "Bonsoir, %s");
        put("Right Shift opens the ZenClient menu", "Maj droite ouvre le menu de ZenClient");
        put("Click the number of a slider to type an exact value", "Clique sur le nombre d'un curseur pour taper une valeur exacte");
        put("Hold C to zoom, hold Left Alt to look around", "Maintiens C pour zoomer, Alt gauche pour regarder autour");
        put("The ALL OFF button switches every module off at once", "Le bouton TOUT COUPER éteint tous les modules d'un coup");
        put("Block Search and X-Ray share the same list of blocks", "Block Search et X-Ray partagent la même liste de blocs");
        put("Chest Memory remembers what the containers you open hold", "Chest Memory retient ce que contiennent les conteneurs que tu ouvres");
        put("Press B to drop a waypoint where you stand", "Appuie sur B pour poser un waypoint là où tu es");
        put("Easy place: point at a projected block and right-click", "Pose facile : vise un bloc projeté et fais un clic droit");
        put("A stick selects the area to save as a schematic", "Un bâton sélectionne la zone à enregistrer en schéma");
        put("Info HUD shows the server's TPS when Lag Meter is on", "Info HUD affiche les TPS du serveur quand Lag Meter est allumé");
        put("Themes can be edited with the EDIT button of the menu", "Les thèmes se modifient avec le bouton ÉDITER du menu");
        put("End reloads every module without leaving the world", "Fin recharge tous les modules sans quitter le monde");
        put("ALL OFF", "TOUT COUPER");
        put("RESTORE", "RÉTABLIR");
        put("Switch every module off. Click again to switch the same ones back on", "Coupe tous les modules. Un second clic rallume les mêmes");
        put("Switch back on the modules the button switched off", "Rallume les modules que le bouton a coupés");
        put("Lag Meter", "Mesure du lag");
        put(
            "Works out how fast the server runs (TPS, shown in Info HUD) and warns you when it lags.",
            "Calcule la vitesse du serveur (TPS, affichés dans Info HUD) et te prévient quand il rame."
        );
        put(
            "Warn once when the server runs slower than this many ticks per second",
            "Prévient une fois quand le serveur tourne à moins de ce nombre de ticks par seconde"
        );
        put("Freeze warning", "Alerte de blocage");
        put(
            "Show at the top of the screen when the server has not answered for a while",
            "Affiche en haut de l'écran quand le serveur ne répond plus depuis un moment"
        );
        put("TPS: %.1f", "TPS : %.1f");
        put("Server not responding: %.1f s", "Le serveur ne répond plus : %.1f s");
        put("The server is lagging: %.1f TPS", "Le serveur rame : %.1f TPS");
        put("X-Ray", "X-Ray");
        put(
            "Shows the blocks chosen in Block Search as solid blocks through every wall, and darkens the rest.",
            "Montre les blocs choisis dans Block Search comme des blocs pleins à travers tous les murs, et assombrit le reste."
        );
        put("Darken the rest", "Assombrir le reste");
        put("How dark everything else gets, so the blocks stand out", "À quel point tout le reste s'assombrit, pour que les blocs ressortent");
        put("Max blocks", "Blocs max.");
        put("Most blocks drawn at once, the nearest ones", "Nombre maximal de blocs dessinés à la fois, les plus proches");
        put("Cave Finder", "Détecteur de grottes");
        put("Shows the caves around you through the rock.", "Montre les grottes autour de toi à travers la roche.");
        put("Radius", "Rayon");
        put("How far around you caves are looked for (blocks)", "Jusqu'où les grottes sont cherchées autour de toi (blocs)");
        put("Max faces", "Faces max.");
        put(
            "Most cave walls drawn at once, the nearest ones. High values cost FPS",
            "Nombre maximal de parois de grotte dessinées à la fois, les plus proches. Les grandes valeurs coûtent des FPS"
        );
        put("New Chunks", "Nouveaux chunks");
        put(
            "Marks the chunks being generated right now, to tell where nobody has been from where somebody went.",
            "Marque les chunks qui viennent d'être générés, pour distinguer là où personne n'est allé de là où quelqu'un est passé."
        );
        put("Show old chunks", "Montrer les anciens chunks");
        put("Also mark the chunks that were already loaded before", "Marque aussi les chunks qui avaient déjà été chargés");
        put("New colour", "Couleur des nouveaux");
        put("Old colour", "Couleur des anciens");
        put("Logout Spots", "Points de déconnexion");
        put("Marks where players left the server, with their name and the time.", "Marque où des joueurs ont quitté le serveur, avec leur nom et l'heure.");
        put("Show the name and how long ago above each spot", "Affiche le nom et depuis quand au-dessus de chaque point");
        put("just now", "à l'instant");
        put("%d min ago", "il y a %d min");
        put("%d h ago", "il y a %d h");
        put("Radar", "Radar");
        put("A round map of the players, mobs, waypoints and stashes around you.", "Une carte ronde des joueurs, mobs, waypoints et stashs autour de toi.");
        put("Size", "Taille");
        put("Diameter of the radar on screen", "Diamètre du radar à l'écran");
        put("Blocks from the centre to the edge", "Blocs du centre jusqu'au bord");
        put("Where the radar sits on the screen", "Où le radar se place à l'écran");
        put("Players", "Joueurs");
        put("Show players (red)", "Montre les joueurs (en rouge)");
        put("Show hostile mobs (orange)", "Montre les mobs hostiles (en orange)");
        put("Show waypoints, at the edge when they are far", "Montre les waypoints, sur le bord quand ils sont loin");
        put("Stashes", "Stashs");
        put("Show the stashes Stash Finder found", "Montre les stashs trouvés par Stash Finder");
        put("Chest Memory", "Mémoire des coffres");
        put(
            "Remembers what the containers you open hold, and finds an item among them.",
            "Retient ce que contiennent les conteneurs que tu ouvres, et retrouve un objet parmi eux."
        );
        put("Find item", "Chercher un objet");
        put(
            "Name or id of the item to look for (diamond, shulker...). Empty: nothing highlighted",
            "Nom ou identifiant de l'objet à chercher (diamond, shulker...). Vide : rien n'est surligné"
        );
        put("Show all", "Tout montrer");
        put("Highlight every remembered container, holding the item or not", "Surligne tous les conteneurs retenus, qu'ils aient l'objet ou non");
        put("Forget all", "Tout oublier");
        put("Forget every container remembered for this server", "Oublie tous les conteneurs retenus pour ce serveur");
        put("Every remembered container was forgotten", "Tous les conteneurs retenus ont été oubliés");
        put("No Render", "Vue dégagée");
        put(
            "Removes fog, rain, the hurt shake and the overlays that hide the view.",
            "Retire le brouillard, la pluie, la secousse des dégâts et les calques qui cachent la vue."
        );
        put("Fog", "Brouillard");
        put(
            "No fog: not in water, lava or snow, not at the edge of the view distance",
            "Pas de brouillard : ni dans l'eau, la lave ou la neige, ni au bout de la distance de vue"
        );
        put("Weather", "Météo");
        put("No rain and no snow falling", "Ni pluie ni neige qui tombe");
        put("Hurt shake", "Secousse des dégâts");
        put("The view does not shake when you are hit", "La vue ne tremble pas quand tu es touché");
        put("Pumpkin and frost", "Citrouille et givre");
        put("No carved pumpkin view, no powder snow frost on the screen", "Pas de vue à travers la citrouille, pas de givre de la neige poudreuse à l'écran");
        put("Fire overlay", "Flammes à l'écran");
        put("No flames in front of your eyes when you burn", "Pas de flammes devant les yeux quand tu brûles");
        put("Underwater overlay", "Teinte sous l'eau");
        put("No blue tint over the screen under water", "Pas de teinte bleue sur l'écran sous l'eau");
        put("Freelook", "Regard libre");
        put("Hold its key to look around without turning your player.", "Maintiens sa touche pour regarder autour sans tourner ton personnage.");
        put("Third person", "Troisième personne");
        put("Turn around your player from behind, instead of from its eyes", "Tourne autour de ton personnage par derrière, au lieu de depuis ses yeux");
        put("Distance", "Distance");
        put("How far behind your player the camera goes (blocks)", "À quelle distance derrière ton personnage va la caméra (blocs)");
        put("Zoom", "Zoom");
        put("Hold its key to zoom in, like a spyglass.", "Maintiens sa touche pour zoomer, comme une longue-vue.");
        put("How many times closer things look", "Combien de fois plus proches les choses paraissent");
        put("Slower mouse", "Souris plus lente");
        put("Turn slower while zoomed, so aiming stays precise", "Tourne plus lentement en zoomant, pour viser avec précision");
        put("Light Overlay", "Zones d'apparition");
        put(
            "Marks where monsters can appear around you: red at any time, yellow only at night.",
            "Marque où des monstres peuvent apparaître autour de toi : en rouge à tout moment, en jaune seulement la nuit."
        );
        put("How far around you blocks are checked", "Jusqu'où les blocs sont vérifiés autour de toi");
        put("Height", "Hauteur");
        put("How many blocks above and below you are checked", "Combien de blocs au-dessus et en dessous de toi sont vérifiés");
        put("Armor HUD", "HUD d'armure");
        put(
            "Your armour with its durability, your effects with their time, and a warning before a piece breaks.",
            "Ton armure avec sa durabilité, tes effets avec leur durée, et une alerte avant qu'une pièce casse."
        );
        put("Armour", "Armure");
        put("Show your armour and held item with what is left of them", "Montre ton armure et l'objet en main avec ce qu'il leur reste");
        put("Effects", "Effets");
        put("Show your effects with the time left", "Montre tes effets avec le temps restant");
        put("Warn below", "Alerte sous");
        put("Warn once when a piece has less than this percent left", "Alerte une fois quand une pièce a moins que ce pourcentage");
        put("%s is about to break: %d%% left", "%s va casser : il reste %d%%");
        put("Pearl Tracker", "Suivi des perles");
        put("Shows where the ender pearls thrown by other players will land.", "Montre où vont atterrir les perles de l'Ender lancées par les autres joueurs.");
        put("Own pearls", "Mes perles");
        put("Also follow the pearls you throw yourself", "Suit aussi les perles que tu lances toi-même");
        put("someone", "quelqu'un");
        put("Entity ESP", "ESP Entités");
        put("Highlights mobs, animals and vehicles through walls.", "Surligne les mobs, les animaux et les véhicules à travers les murs.");
        put("Hostile mobs", "Mobs hostiles");
        put("Zombies, creepers, skeletons, slimes...", "Zombies, creepers, squelettes, slimes...");
        put("Animals", "Animaux");
        put("Cows, pigs, horses, fish, axolotls...", "Vaches, cochons, chevaux, poissons, axolotls...");
        put("Other mobs", "Autres mobs");
        put("Villagers, golems, bats...", "Villageois, golems, chauves-souris...");
        put("Vehicles", "Véhicules");
        put("Minecarts (with a chest or a hopper too) and boats", "Wagonnets (avec coffre ou entonnoir aussi) et bateaux");
        put("Hostile colour", "Couleur des hostiles");
        put("Animal colour", "Couleur des animaux");
        put("Vehicle colour", "Couleur des véhicules");
        put("Item ESP", "ESP Objets");
        put(
            "Highlights items on the ground through walls, with their name and count.",
            "Surligne les objets au sol à travers les murs, avec leur nom et leur nombre."
        );
        put("Only these items", "Seulement ces objets");
        put(
            "Names or ids separated by commas (diamond, netherite...). Empty: every item",
            "Noms ou identifiants séparés par des virgules (diamond, netherite...). Vide : tous les objets"
        );
        put("Show the name and count above each item", "Affiche le nom et le nombre au-dessus de chaque objet");
        put("Fullbright", "Pleine lumière");
        put(
            "Lights everything up, even in total darkness, as with night vision but without the effect.",
            "Éclaire tout, même dans le noir complet, comme la vision nocturne mais sans l'effet."
        );
        put("Ghost blocks", "Blocs fantômes");
        put("Show the blocks to place as see-through copies of the real blocks", "Affiche les blocs à poser comme des copies transparentes des vrais blocs");
        put("Ghost opacity", "Opacité des fantômes");
        put("How solid the ghost blocks look", "À quel point les blocs fantômes sont opaques");
        put("search a schematic: name or folder...", "chercher un schéma : nom ou dossier...");
        put("No schematic matches this search.", "Aucun schéma ne correspond à cette recherche.");
        put("Click a file to load it. Enter: first one. Esc: back", "Clique un fichier pour le charger. Entrée : le premier. Échap : retour");
        put("Select with a stick", "Sélection au bâton");
        put(
            "Holding a stick: left click sets corner 1 of the area to save, right click sets corner 2",
            "Un bâton en main : le clic gauche fixe le coin 1 de la zone à enregistrer, le clic droit le coin 2"
        );
        put("Corner 1 here", "Coin 1 ici");
        put(
            "First corner of the area to save: the block you look at, or where you stand",
            "Premier coin de la zone à enregistrer : le bloc que tu regardes, ou là où tu te tiens"
        );
        put("Corner 2 here", "Coin 2 ici");
        put(
            "Second corner of the area to save: the block you look at, or where you stand",
            "Deuxième coin de la zone à enregistrer : le bloc que tu regardes, ou là où tu te tiens"
        );
        put("Save name", "Nom de l'enregistrement");
        put("Name of the file the area is saved to", "Nom du fichier où la zone est enregistrée");
        put("Save area", "Enregistrer la zone");
        put(
            "Write the selected area to a .litematic file in the schematics folder",
            "Écrit la zone sélectionnée dans un fichier .litematic du dossier schematics"
        );
        put("Clear selection", "Effacer la sélection");
        put("Forget the two corners", "Oublie les deux coins");
        put("Corner %d set at %d %d %d", "Coin %d fixé en %d %d %d");
        put("Corner %d set at %d %d %d. Area: %d x %d x %d", "Coin %d fixé en %d %d %d. Zone : %d x %d x %d");
        put("Selection cleared", "Sélection effacée");
        put("Set the two corners first", "Fixe d'abord les deux coins");
        put("A save is already running", "Un enregistrement est déjà en cours");
        put("This area is too big for the memory given to the game: %d blocks", "Cette zone est trop grande pour la mémoire donnée au jeu : %d blocs");
        put("Saved %s: %d x %d x %d, %d blocks", "Enregistré %s : %d x %d x %d, %d blocs");
        put("Part of the area was not loaded and was saved as air", "Une partie de la zone n'était pas chargée et a été enregistrée comme de l'air");
        put("Could not save the area: %s", "Impossible d'enregistrer la zone : %s");
        put("Save cancelled: the world changed", "Enregistrement annulé : le monde a changé");
        put(
            "Point at a projected block and press use: the right block goes there, turned the right way, whatever you hold. Solo, LAN or allowed servers",
            "Vise un bloc projeté et fais un clic droit : le bon bloc s'y pose, dans le bon sens, quoi que tu tiennes. Solo, réseau local ou serveurs autorisés"
        );
        put("Easy place is off: this server is not in your Allowed servers list", "Pose facile coupée : ce serveur n'est pas dans tes serveurs autorisés");
        put("Nothing to place it against yet: build next to it first", "Rien contre quoi le poser : construis d'abord à côté");
        put("Place the block next to it first, so it faces the right way", "Pose d'abord le bloc d'à côté, pour qu'il soit dans le bon sens");
        put("Step closer to place it the right way", "Approche-toi pour le poser dans le bon sens");
        put(
            "This server forbids automation: the walking build is never started here",
            "Ce serveur interdit l'automatisation : la construction à pied n'y est jamais lancée"
        );
        put(
            "%s is not in your Allowed servers list. Add it only if its rules or its owner allow automatic building",
            "%s n'est pas dans ta liste de serveurs autorisés. Ajoute-le seulement si son règlement ou son propriétaire autorise la construction automatique"
        );
        put("Walk and place yourself", "Marcher et poser soi-même");
        put(
            "Your character walks and places every block itself, like a player. Solo or LAN world only",
            "Ton personnage marche et pose chaque bloc lui-même, comme un joueur. Monde solo ou réseau local seulement"
        );
        put("Place delay", "Délai de pose");
        put("Ticks the character waits after each block when walking", "Ticks d'attente après chaque bloc en marchant");
        put(
            "Walk and place only works in your own solo or LAN world, never on other servers",
            "Marcher et poser ne marche que dans ton monde solo ou réseau local, jamais sur d'autres serveurs"
        );
        put(
            "This schematic is too big to build by walking: use the instant build",
            "Ce schéma est trop gros pour être construit à pied : utilise la construction instantanée"
        );
        put("%s is being built by your character...", "%s est construit par ton personnage...");
        put("Missing %s: put some in your inventory", "Il manque %s : mets-en dans ton inventaire");
        put("Done: %d blocks placed, %d could not be placed", "Terminé : %d blocs posés, %d n'ont pas pu l'être");
        put("Schematics folder", "Dossier des schémas");
        put(
            "Folder to read schematics from. Leave empty to use the game's schematics folder (the one Litematica uses)",
            "Dossier où lire les schémas. Laisse vide pour utiliser le dossier schematics du jeu (celui de Litematica)"
        );
        put("Browse files", "Parcourir les fichiers");
        put("Pick a .litematic file from your schematics folders", "Choisis un fichier .litematic dans tes dossiers de schémas");
        put("SCHEMATICS", "SCHÉMAS");
        put("%d files", "%d fichiers");
        put("No .litematic file found in these folders.", "Aucun fichier .litematic trouvé dans ces dossiers.");
        put("Click a file to load it. Esc: back", "Clique un fichier pour le charger. Échap : retour");
        put("File not found: %s", "Fichier introuvable : %s");
        put("Could not read the file: %s", "Impossible de lire le fichier : %s");
        put("Loaded %s: %d x %d x %d, %d blocks", "%s chargé : %d x %d x %d, %d blocs");
        put("(%d unknown blocks skipped)", "(%d blocs inconnus ignorés)");
        put("Load a file first", "Charge d'abord un fichier");
        put("Schematic placed at %d %d %d", "Schéma placé en %d %d %d");
        put("Place the schematic first", "Place d'abord le schéma");
        put(
            "Auto-build only works in your own solo world, never on other servers",
            "La construction auto ne marche que dans ton monde solo, jamais sur d'autres serveurs"
        );
        put("Building %s...", "Construction de %s...");
        put("Stopped after %d blocks", "Arrêté après %d blocs");
        put("Done: %d blocks placed", "Terminé : %d blocs posés");
        put("MATERIALS", "MATÉRIAUX");
        put("%d still missing of %d", "%d manquants sur %d");
        put("BLOCK", "BLOC");
        put("NEEDED", "REQUIS");
        put("MISSING", "MANQUE");
        put("Load a schematic first.", "Charge d'abord un schéma.");
        put("Missing counts what your client sees. Esc: back", "Les manquants comptent ce que ton client voit. Échap : retour");
        put("Storage ESP", "ESP Stockage");
        put("Player ESP", "ESP Joueurs");
        put("Block Search", "Recherche de blocs");
        put("Stash Finder", "Chercheur de stash");
        put("Waypoints", "Points de repère");
        put("Tracers", "Tracers");
        put("Trajectories", "Trajectoires");
        put("Freecam", "Caméra libre");
        put("Notifications", "Notifications");
        put("Info HUD", "Infos à l'écran");
        put("Module List", "Liste des modules");
        put("Practice", "Entraînement");
        put("Highlights storage blocks through walls.", "Surligne les blocs de stockage à travers les murs.");
        put("Highlights players and shows their name, health, armour and gear.", "Surligne les joueurs et montre leur nom, vie, armure et équipement.");
        put("Highlights specific blocks through walls (ores, spawners, ...).", "Surligne des blocs précis à travers les murs (minerais, spawners...).");
        put("Finds chunks with many chests, barrels or shulker boxes.", "Trouve les chunks avec beaucoup de coffres, barils ou shulkers.");
        put("Saved positions with labels, beams and tracers, kept per server.", "Positions sauvegardées avec étiquettes, rayons et tracers, par serveur.");
        put("Draws lines from the centre of the screen to ESP targets.", "Trace des lignes du centre de l'écran vers les cibles des ESP.");
        put("Shows where your arrows, pearls and other projectiles will land.", "Montre où tes flèches, perles et autres projectiles vont atterrir.");
        put("Move the camera freely while your player stays in place.", "Déplace la caméra librement pendant que ton joueur reste en place.");
        put("Pop-ups when an ESP module finds something new.", "Bulles quand un ESP trouve quelque chose de nouveau.");
        put("Shows the time and your ping on screen.", "Affiche l'heure et ton ping à l'écran.");
        put("Shows the enabled modules on screen.", "Affiche les modules actifs à l'écran.");
        put("Solo anchor PvP training arena with a dummy and a timer.", "Arène d'entraînement PvP solo avec mannequin et chrono.");
        put("Boxes", "Cadres");
        put("Draw a box around each target", "Dessine un cadre autour de chaque cible");
        put("Range", "Portée");
        put("Maximum distance in blocks", "Distance maximale en blocs");
        put("Highlight distance in blocks", "Distance d'affichage en blocs");
        put("Search distance in blocks", "Distance de recherche en blocs");
        put("Colour", "Couleur");
        put("Remember", "Mémoire");
        put("Keep chests seen earlier even after their chunk unloads", "Garde les coffres déjà vus même quand leur chunk se décharge");
        put("Keep blocks seen earlier even after their chunk unloads", "Garde les blocs déjà vus même quand leur chunk se décharge");
        put("Position", "Position");
        put("Scale", "Taille");
        put("Size of the text", "Taille du texte");
        put("Label scale", "Taille des étiquettes");
        put("Size of the labels", "Taille des étiquettes");
        put("Chests", "Coffres");
        put("Chests and trapped chests", "Coffres et coffres piégés");
        put("Count chests and trapped chests", "Compte les coffres et coffres piégés");
        put("Barrels", "Barils");
        put("Count barrels", "Compte les barils");
        put("Shulker boxes", "Shulkers");
        put("Count shulker boxes", "Compte les shulkers");
        put("Ender chests", "Ender chests");
        put("Other", "Autres");
        put("Furnaces, hoppers, dispensers, brewing stands", "Fours, entonnoirs, distributeurs, alambics");
        put("Hoppers", "Entonnoirs");
        put("Count hoppers (common in farms)", "Compte les entonnoirs (fréquents dans les fermes)");
        put("Furnaces and dispensers", "Fours et distributeurs");
        put("Count furnaces, dispensers and droppers", "Compte les fours, distributeurs et droppers");
        put("Chest colour", "Couleur des coffres");
        put("Barrel colour", "Couleur des barils");
        put("Shulker colour", "Couleur des shulkers");
        put("Ender colour", "Couleur des ender chests");
        put("Other colour", "Couleur des autres");
        put("Minimum storage", "Stockage minimum");
        put("Storage blocks needed in one chunk to count as a stash", "Blocs de stockage requis dans un chunk pour être un stash");
        put("Min distance from spawn", "Distance min. du spawn");
        put("Ignore stashes closer than this to 0,0 (blocks)", "Ignore les stashs plus proches que ça de 0,0 (blocs)");
        put("Scan radius", "Rayon de scan");
        put("Chunks around you to scan", "Chunks autour de toi à scanner");
        put("Auto export CSV", "Export CSV auto");
        put("Keep the CSV file up to date by itself whenever a stash is found", "Met à jour le fichier CSV tout seul à chaque stash trouvé");
        put("Open list", "Ouvrir la liste");
        put("Show the stashes found on this server", "Montre les stashs trouvés sur ce serveur");
        put("Show, hide and delete waypoints", "Afficher, cacher et supprimer les repères");
        put("Export CSV", "Exporter en CSV");
        put("Write the list to a CSV file", "Écrit la liste dans un fichier CSV");
        put("Clear list", "Vider la liste");
        put("Forget every stash saved for this server", "Oublie tous les stashs sauvegardés pour ce serveur");
        put("Sneak colour", "Couleur accroupi");
        put("Use another colour for sneaking players", "Autre couleur pour les joueurs accroupis");
        put("Sneak colour value", "Valeur couleur accroupi");
        put("Show names", "Afficher les noms");
        put("Show the player name and distance above each player", "Affiche le nom et la distance au-dessus de chaque joueur");
        put("Show health", "Afficher la vie");
        put("Show a health bar with the exact value", "Affiche une barre de vie avec la valeur exacte");
        put("Show armour", "Afficher l'armure");
        put("Show the armour level (0 to 20)", "Affiche le niveau d'armure (0 à 20)");
        put("Show gear", "Afficher l'équipement");
        put("Show held items and armour above each player", "Affiche objets tenus et armure au-dessus de chaque joueur");
        put("Distance colours", "Couleurs de distance");
        put("Green when close, yellow, then red when far", "Vert de près, jaune, puis rouge de loin");
        put("Near distance", "Distance proche");
        put("Green up to this distance (blocks)", "Vert jusqu'à cette distance (blocs)");
        put("Far distance", "Distance lointaine");
        put("Red from this distance (blocks)", "Rouge à partir de cette distance (blocs)");
        put("Colour the boxes", "Colorer les cadres");
        put("Also use the distance colour for the ESP boxes and tracers", "Utilise aussi la couleur de distance pour les cadres et tracers");
        put("Box colour when distance colours are off", "Couleur des cadres si les couleurs de distance sont off");
        put("Blocks", "Blocs");
        put("Click to choose the blocks to look for", "Clique pour choisir les blocs à chercher");
        put("Vein size filter", "Filtre de taille de filon");
        put("Only show veins whose size is between the two limits below", "Montre seulement les filons dont la taille est entre les deux limites ci-dessous");
        put("Min vein size", "Taille min. du filon");
        put("Hide veins smaller than this many blocks", "Cache les filons plus petits que ça (en blocs)");
        put("Max vein size", "Taille max. du filon");
        put("Hide veins bigger than this many blocks", "Cache les filons plus gros que ça (en blocs)");
        put("Speed", "Vitesse");
        put("Camera speed", "Vitesse de la caméra");
        put("Sprint boost", "Boost de sprint");
        put("Hold sprint to move faster", "Garde sprint pour aller plus vite");
        put("Off on damage", "Off si dégâts");
        put("Return to the player when it takes damage", "Revient au joueur quand il prend des dégâts");
        put("Block interactions", "Bloquer les interactions");
        put("Ignore attack, use and pick block while in freecam", "Ignore attaque, utilisation et sélection de bloc en caméra libre");
        put("Bow when idle", "Arc au repos");
        put(
            "Show a full-power path while holding a bow (not only while drawing)",
            "Montre une trajectoire pleine puissance avec un arc en main (pas seulement en tirant)"
        );
        put("Max flight time", "Durée de vol max");
        put("Simulated ticks", "Ticks simulés");
        put("Path colour", "Couleur du tracé");
        put("Hit colour", "Couleur d'impact");
        put("Labels", "Étiquettes");
        put("Show the name and distance on screen", "Affiche le nom et la distance à l'écran");
        put("Beams", "Rayons");
        put("Draw a tall vertical line above each waypoint", "Dessine une grande ligne verticale au-dessus de chaque repère");
        put("Death waypoint", "Repère de mort");
        put("Drop a waypoint where you die", "Pose un repère là où tu meurs");
        put("Max distance", "Distance max");
        put("Hide waypoints farther than this (blocks)", "Cache les repères plus loin que ça (blocs)");
        put("Add here", "Ajouter ici");
        put("Save a waypoint at your position", "Sauvegarde un repère à ta position");
        put("Last death", "Dernière mort");
        put("Waypoint added: %s", "Repère ajouté : %s");
        put("Death point saved", "Point de mort sauvegardé");
        put("Sound", "Son");
        put("Play a sound with each notification", "Joue un son à chaque notification");
        put("Sound type", "Type de son");
        put("Which sound to play", "Quel son jouer");
        put("Duration", "Durée");
        put("Seconds a notification stays on screen", "Secondes d'affichage d'une notification");
        put("Max shown", "Max affichées");
        put("Notifications visible at the same time", "Notifications visibles en même temps");
        put("Where notifications appear", "Où apparaissent les notifications");
        put("Also in chat", "Aussi dans le chat");
        put("Also write each notification in your chat (only you see it)", "Écrit aussi chaque notification dans ton chat (toi seul la vois)");
        put("Placeholders: {name} {x} {y} {z} {distance} {type}", "Variables : {name} {x} {y} {z} {distance} {type}");
        put("{name} is {distance}m away", "{name} est à {distance}m");
        put("{name} found at {x} {y} {z} ({distance}m)", "{name} trouvé en {x} {y} {z} ({distance}m)");
        put("Stash found: {name} at {x} {z}", "Stash trouvé : {name} en {x} {z}");
        put("%d new targets found", "%d nouvelles cibles trouvées");
        put("Top right", "Haut droite");
        put("Top left", "Haut gauche");
        put("Bottom right", "Bas droite");
        put("Bottom left", "Bas gauche");
        put("Top centre", "Haut centre");
        put("Pling", "Pling");
        put("Bell", "Cloche");
        put("XP orb", "Orbe d'XP");
        put("Chime", "Carillon");
        put("Villager", "Villageois");
        put("Clock", "Horloge");
        put("Show the real time", "Affiche l'heure réelle");
        put("Seconds", "Secondes");
        put("Show seconds on the clock", "Affiche les secondes sur l'horloge");
        put("Game time", "Heure du jeu");
        put("Show the Minecraft time of day", "Affiche l'heure Minecraft");
        put("Ping", "Ping");
        put("Show your ping to the server", "Affiche ton ping vers le serveur");
        put("FPS", "FPS");
        put("Show the frame rate", "Affiche les images par seconde");
        put("Where the box is drawn", "Où la boîte est dessinée");
        put("Ping: -", "Ping : -");
        put("Ping: solo", "Ping : solo");
        put("Ping: %d ms", "Ping : %d ms");
        put("Game: %02d:%02d", "Jeu : %02d:%02d");
        put("FPS: %d", "FPS : %d");
        put("Background", "Fond");
        put("Draw a dark backdrop behind the names", "Dessine un fond sombre derrière les noms");
        put("Mode", "Mode");
        put("Dummy: a target that stands still. Duel: an opponent that fights back", "Mannequin : une cible immobile. Duel : un adversaire qui se bat");
        put("Dummy", "Mannequin");
        put("Duel", "Duel");
        put("Respawn delay", "Délai de réapparition");
        put("Seconds before a new dummy appears", "Secondes avant l'arrivée d'un nouveau mannequin");
        put("Dummy distance", "Distance du mannequin");
        put("How far from you the dummy appears (blocks)", "À quelle distance le mannequin apparaît (blocs)");
        put("Dummy health", "Vie du mannequin");
        put("Dummy hit points (20 = one player)", "Points de vie du mannequin (20 = un joueur)");
        put("Give items", "Donner les objets");
        put("Give respawn anchors and glowstone", "Donne des ancres de réapparition et de la glowstone");
        put("Duelist health", "Vie de l'adversaire");
        put("Duel: the opponent's hit points", "Duel : les points de vie de l'adversaire");
        put("Duelist damage", "Dégâts de l'adversaire");
        put("Duel: damage of each melee hit", "Duel : dégâts de chaque coup au corps à corps");
        put("Duel blasts", "Explosions du duel");
        put("Duel: primed TNT lands near you now and then, dodge it", "Duel : de la TNT amorcée tombe près de toi, esquive-la");
        put("Blast interval", "Intervalle des explosions");
        put("Duel: seconds between two blasts", "Duel : secondes entre deux explosions");
        put("Mercy health", "Vie de clémence");
        put("Duel: below this health the round is lost and you are healed", "Duel : sous cette vie la manche est perdue et tu es soigné");
        put("Practice only works in a solo world", "L'entraînement ne marche qu'en monde solo");
        put("Could not save your position, Practice cancelled", "Impossible de sauvegarder ta position, entraînement annulé");
        put("Difficulty raised to Normal for the duel (restored when you leave)", "Difficulté passée à Normal pour le duel (restaurée à ton départ)");
        put(
            "Difficulty set to Normal for the duel, so the bot levels stay fair (restored when you leave)",
            "Difficulté mise sur Normal pour le duel, pour que les niveaux du bot restent justes (restaurée à ton départ)"
        );
        put("Practice", "Entraînement");
        put("Practice - Duel", "Entraînement - Duel");
        put("Kills: %d", "Éliminations : %d");
        put("Last: %s", "Dernier : %s");
        put("Best: %s", "Meilleur : %s");
        put("Average: %s", "Moyenne : %s");
        put("Hits: %d   Damage: %d", "Coups : %d   Dégâts : %d");
        put("Dummy incoming...", "Mannequin en approche...");
        put("Dummy HP: %d", "Vie du mannequin : %d");
        put("Wins: %d   Losses: %d", "Victoires : %d   Défaites : %d");
        put("Streak: %d   Best: %d", "Série : %d   Record : %d");
        put("Opponent incoming...", "Adversaire en approche...");
        put("Opponent HP: %d", "Vie de l'adversaire : %d");
        put("Mercy at %d HP: the round is lost, not you", "Clémence à %d PV : tu perds la manche, pas la vie");
        put("Stash list cleared", "Liste des stashs vidée");
        put("Could not write the CSV file", "Impossible d'écrire le fichier CSV");
        put("Exported %d stashes to %s", "%d stashs exportés vers %s");
        put("%d storage blocks", "%d blocs de stockage");
        put("%d chests", "%d coffres");
        put("%d barrels", "%d barils");
        put("%d shulkers", "%d shulkers");
        put("%d hoppers", "%d entonnoirs");
        put("%d other", "%d autres");
        put("%d storage", "%d stockage");
        put("type to search...", "tape pour chercher...");
        put("no module matches", "aucun module trouvé");
        put("SEARCH  -  %d found", "RECHERCHE  -  %d trouvés");
        put("%d / %d on", "%d / %d actifs");
        put("%d ACTIVE", "%d ACTIFS");
        put("THEME", "THÈME");
        put("EDIT", "ÉDITER");
        put("RELOAD", "RECHARGER");
        put("LANG", "LANGUE");
        put("Keybind", "Touche");
        put("none", "aucune");
        put("no key", "pas de touche");
        put("press a key", "appuie sur une touche");
        put("RUN >", "LANCER >");
        put("click", "clic");
        put("Click: settings   Switch: on/off   Middle click: bind key", "Clic : réglages   Interrupteur : on/off   Clic molette : touche");
        put("Click, then press a key. Right click clears it.", "Clique, puis appuie sur une touche. Clic droit pour l'effacer.");
        put("BLOCK SEARCH", "RECHERCHE DE BLOCS");
        put("%d selected", "%d choisis");
        put("%d shown   -   scroll for more   -   Esc: back", "%d affichés   -   molette pour la suite   -   Échap : retour");
        put("search a block: diamond, spawner...", "cherche un bloc : diamond, spawner...");
        put("STASH FINDER", "CHERCHEUR DE STASH");
        put("%d in this dimension", "%d dans cette dimension");
        put("Nothing found yet. Walk around.", "Rien trouvé pour l'instant. Explore.");
        put("L: copy coords   R: forget   Esc: back", "G : copier   D : oublier   Échap : retour");
        put("%d storage   %s", "%d stockage   %s");
        put("WAYPOINTS", "POINTS DE REPÈRE");
        put("%d saved", "%d sauvegardés");
        put("ADD", "AJOUT");
        put("Plant growth", "Pousse des plantes");
        put(
            "Grown kelp, ticked sugar cane and cactus: plants only grow while a player is near",
            "Algues qui ont poussé, canne à sucre et cactus qui ont grandi : les plantes ne poussent que quand un joueur est proche"
        );
        put("Placed blocks", "Blocs posés");
        put("Activated spawners", "Spawners activés");
        put(
            "Spawners whose countdown moved: someone came within 16 blocks",
            "Spawners dont le compte à rebours a bougé : quelqu'un est venu à moins de 16 blocs"
        );
        put("Areas", "Zones");
        put(
            "Group nearby chunks with growth and mark their middle: where someone stayed",
            "Regroupe les chunks proches où des plantes ont poussé et marque leur centre : là où quelqu'un est resté"
        );
        put("Ignore my chunks", "Ignorer mes chunks");
        put(
            "Do not count growth in chunks you kept loaded yourself for 30 seconds or more (counted even while this is off)",
            "Ne compte pas la pousse dans les chunks que tu as gardés chargés toi-même 30 secondes ou plus (compté même quand le module est désactivé)"
        );
        put("Tell you when chunks or an area are found", "Te prévient quand des chunks ou une zone sont trouvés");
        put("Areas and found chunks: where, how far, and why", "Zones et chunks trouvés : où, à quelle distance et pourquoi");
        put("SUS CHUNKS", "CHUNKS SUSPECTS");
        put("Nothing found yet. Travel around with Sus Chunks on.", "Rien trouvé pour l'instant. Voyage avec Sus Chunks activé.");
        put("Someone stayed here?", "Quelqu'un est resté ici ?");
        put("Sus %d", "Suspect %d");
        put("plants grew in %d chunks (%dx%d chunks)", "des plantes ont poussé dans %d chunks (%dx%d chunks)");
        put("Someone stayed around %d %d: plants grew in %d chunks", "Quelqu'un est resté vers %d %d : des plantes ont poussé dans %d chunks");
        put("Sus chunk at %d %d (score %d): %s", "Chunk suspect en %d %d (score %d) : %s");
        put("%d sus chunks found, strongest at %d %d: %s", "%d chunks suspects trouvés, le plus fort en %d %d : %s");
        put("grown kelp", "algues poussées");
        put("ticked plant", "plante qui a grandi");
        put("ticked plants", "plantes qui ont grandi");
        put("activated spawner", "spawner activé");
        put("activated spawners", "spawners activés");
        put("rotated deepslate", "deepslate tournée");
        put("placed leaves", "feuilles posées");
        put("block on the Nether roof", "bloc sur le toit du Nether");
        put("blocks on the Nether roof", "blocs sur le toit du Nether");
        put(
            "Rotated deepslate and blocks on the Nether roof: world generation never makes those",
            "Deepslate tournée et blocs sur le toit du Nether : la génération du monde n'en fait jamais"
        );
        put("Placed leaves", "Feuilles posées");
        put("Show the score and the reasons above the nearest found chunks", "Affiche le score et les raisons au-dessus des chunks trouvés les plus proches");
        put(
            "Seen this session: %d chunks. Kelp tips %d (%d grown), cane/cactus tops %d (%d ticked).",
            "Vu depuis le début de la session : %d chunks. Pointes d'algues %d (%d poussées), sommets de canne/cactus %d (%d qui ont grandi)."
        );
        put(
            "Spawners %d (%d activated, %d too close to judge), rotated deepslate %d, blocks on the Nether roof %d.",
            "Spawners %d (%d activés, %d trop proches pour juger), deepslate tournée %d, blocs sur le toit du Nether %d."
        );
        put(
            "Persistent leaves with no log nearby (hedges, leaf walls); trees never count, even pasted ones",
            "Feuilles persistantes sans bûche à proximité (haies, murs de feuilles) ; les arbres ne comptent jamais, même collés"
        );
        put("Surface traces", "Traces en surface");
        put(
            "Bee nests with honey, picked berry bushes, planted saplings, looted End ships: all visible from the air",
            "Nids d'abeilles avec du miel, buissons à baies cueillis, pousses d'arbres plantées, navires de l'End pillés : tout se voit depuis le ciel"
        );
        put(
            "Bee nests %d (%d with honey), berry bushes %d (%d picked), saplings %d, End ship frames %d (%d empty).",
            "Nids d'abeilles %d (%d avec du miel), buissons à baies %d (%d cueillis), pousses d'arbres %d, cadres de navire de l'End %d (%d vides)."
        );
        put("bee nest with honey", "nid d'abeilles avec du miel");
        put("bee nests with honey", "nids d'abeilles avec du miel");
        put("picked berry bush", "buisson à baies cueilli");
        put("picked berry bushes", "buissons à baies cueillis");
        put("planted sapling", "pousse d'arbre plantée");
        put("planted saplings", "pousses d'arbres plantées");
        put("looted End ship", "navire de l'End pillé");
        put("looted End ships", "navires de l'End pillés");
        put(
            "Marks chunks with traces players leave without building: grown kelp, ticked plants, activated spawners, listed blocks...",
            "Marque les chunks où des joueurs ont laissé des traces sans rien construire : algues poussées, plantes qui ont grandi, spawners activés, blocs de la liste..."
        );
        put(
            "Mark chunks that score at least this much (4 grown kelp, 1 activated spawner or 2 listed blocks is 10)",
            "Marque les chunks qui ont au moins ce score (4 algues poussées, 1 spawner activé ou 2 blocs de la liste font 10)"
        );
        put("Sus blocks", "Blocs suspects");
        put(
            "Blocks that make a chunk sus, like a block list config (click to edit); the default ones are in no vanilla structure",
            "Blocs qui rendent un chunk suspect, comme une config de liste de blocs (clic pour modifier) ; ceux par défaut ne sont dans aucune structure vanilla"
        );
        put("Learn the world", "Apprendre le monde");
        put(
            "Ignore traces this server's own world generation makes (found in many chunks); Forget all starts over",
            "Ignore les traces que la génération du monde de ce serveur fait elle-même (trouvées dans beaucoup de chunks) ; Tout oublier recommence"
        );
        put(
            "What it has seen so far this session, and what it ignores on this server",
            "Ce qu'il a vu depuis le début de la session, et ce qu'il ignore sur ce serveur"
        );
        put(
            "Clear the found chunks and what it learned about this server (your own chunks are kept)",
            "Efface les chunks trouvés et ce qu'il a appris sur ce serveur (tes propres chunks sont gardés)"
        );
        put("This server's world makes these by itself, ignored here from now on: %s", "Le monde de ce serveur fait ça tout seul, ignoré ici désormais : %s");
        put(
            "Chunks with listed blocks %d, chunks with leaves away from any tree %d. Found %d chunks, %d areas.",
            "Chunks avec des blocs de la liste %d, chunks avec des feuilles loin de tout arbre %d. Trouvés : %d chunks, %d zones."
        );
        put("Nothing is ignored on this server.", "Rien n'est ignoré sur ce serveur.");
        put("Ignored on this server (its world makes them): %s", "Ignoré sur ce serveur (son monde les fait) : %s");
        put("listed block", "bloc de la liste");
        put("listed blocks", "blocs de la liste");
        put("name for a waypoint here", "nom du repère ici");
        put(
            "Mace smashes the nearest target every time you fall onto it, with spear reach, stun slams and wind charge launches.",
            "Écrase la cible la plus proche à la masse chaque fois que tu tombes dessus, avec la portée de la lance, les stun slams et les lancements à la charge de vent."
        );
        put("Spear mace", "Lance-masse");
        put(
            "Hold your spear between hits and swap to the mace on the hit (attribute swapping): the smash reaches as far as the spear (4.5 blocks)",
            "Tient ta lance entre les coups et passe à la masse au moment de frapper (échange d'attributs) : le coup écrasant porte aussi loin que la lance (4,5 blocs)"
        );
        put("Lunge dash", "Ruée Fente");
        put(
            "In the air but out of reach, jab with a Lunge spear to dash at the target before the smash",
            "En l'air mais hors de portée, donne un coup de lance Fente pour foncer sur la cible avant de frapper"
        );
        put("Stun slam", "Stun slam");
        put(
            "Hit with an axe first (it disables their shield) and smash with the mace in the same tick. Shield: only when they block. Always: every smash. Needs an axe in your inventory",
            "Frappe d'abord à la hache (elle désactive leur bouclier) puis à la masse dans le même tick. Bouclier : seulement quand ils bloquent. Toujours : à chaque coup. Il faut une hache dans ton inventaire"
        );
        put("Off", "Désactivé");
        put("Shield", "Bouclier");
        put("Always", "Toujours");
        put("Spear lunge", "Fente à la lance");
        put(
            "In the air but out of reach, jab with a Lunge spear to dash at the target, then swap back to the mace for the smash (spear mace)",
            "En l'air mais hors de portée, donne un coup de lance avec Fente pour foncer sur la cible, puis reprend la masse pour frapper (lance-masse)"
        );
        put("Lunge range", "Portée de fente");
        put("Dash at targets up to this far away (blocks; Lunge III carries far)", "Fonce sur les cibles jusqu'à cette distance (blocs ; Fente III porte loin)");
        put(
            "Mace smashes the nearest target every time you fall onto it, and launches you with wind charges to do it again.",
            "Écrase la cible la plus proche à la masse chaque fois que tu tombes dessus, et te relance avec des charges de vent pour recommencer."
        );
        put("Min fall", "Chute min");
        put(
            "Smash once you have fallen at least this far (blocks; vanilla needs more than 1.5, more fall = more damage)",
            "Frappe une fois que tu es tombé d'au moins cette hauteur (blocs ; le jeu demande plus de 1,5, plus de chute = plus de dégâts)"
        );
        put("Auto wind charge", "Charge de vent auto");
        put(
            "Near a target and on the ground, throw a wind charge at your feet to launch yourself for the next smash",
            "Près d'une cible et au sol, lance une charge de vent à tes pieds pour t'envoyer en l'air avant le prochain coup"
        );
        put("Launch range", "Portée de lancement");
        put("Only launch when a target is this close (blocks)", "Se lance seulement quand une cible est à cette distance (blocs)");
        put(
            "Places end crystals next to a nearby target and breaks them, using exact blast damage and keeping you safe.",
            "Pose des cristaux de l'End à côté d'une cible proche et les casse, avec les dégâts d'explosion exacts et en te gardant en sécurité."
        );
        put(
            "Furthest block you place a crystal on (blocks; never more than your reach)",
            "Bloc le plus loin où poser un cristal (blocs ; jamais plus que ta portée)"
        );
        put("Break range", "Portée de casse");
        put("Furthest crystal you hit (blocks; never more than your reach)", "Cristal le plus loin que tu frappes (blocs ; jamais plus que ta portée)");
        put(
            "Only blast if it deals at least this to the target, unless it kills (2 = one heart)",
            "Fait exploser seulement si ça inflige au moins ça à la cible, sauf si ça la tue (2 = un cœur)"
        );
        put(
            "Never blast if it would hurt you more than this (2 = one heart; 100 = no limit)",
            "Ne fait jamais exploser si ça te blesserait plus que ça (2 = un cœur ; 100 = pas de limite)"
        );
        put("Never blast if it would kill you. Turn off only for testing", "Ne fait jamais exploser si ça te tuerait. À désactiver seulement pour tester");
        put("Ticks between two placements (1 = every tick)", "Ticks entre deux poses (1 = à chaque tick)");
        put("Break delay", "Délai de casse");
        put("Ticks between two breaks (1 = every tick)", "Ticks entre deux casses (1 = à chaque tick)");
        put("Wait for cooldown", "Attendre le temps d'invulnérabilité");
        put(
            "Hold fire while the target's hit cooldown would swallow the blast",
            "Attend tant que le temps d'invulnérabilité de la cible annulerait l'explosion"
        );
        put("Break any crystal", "Casser tous les cristaux");
        put(
            "Also break crystals you did not place (the enemy's), when that hurts them enough and you little",
            "Casse aussi les cristaux que tu n'as pas posés (ceux de l'ennemi), quand ça le blesse assez et toi peu"
        );
        put("Auto switch", "Changement auto");
        put(
            "Select end crystals in the hotbar to place them (not needed if they are in your offhand)",
            "Sélectionne les cristaux de l'End de la barre rapide pour les poser (inutile s'ils sont dans ta main secondaire)"
        );
        put("Return to the slot you had once there is no target", "Revient à ton emplacement quand il n'y a plus de cible");
        put("Also target mobs (this includes the Practice duel bot)", "Vise aussi les créatures (y compris le bot de duel de l'Entraînement)");
        put("You need end crystals in your hotbar or offhand", "Il te faut des cristaux de l'End dans ta barre rapide ou ta main secondaire");
        put(
            "Scores loaded chunks on how much they look like a base (storage, frames, lights, activity...) and marks the likely ones.",
            "Note les chunks chargés selon leur ressemblance avec une base (stockage, cadres, lumières, activité...) et marque les plus probables."
        );
        put("Min score", "Score minimum");
        put(
            "Mark chunks that score at least this much (a stash of 3 shulker boxes is 24, a small base 40+)",
            "Marque les chunks qui ont au moins ce score (une planque de 3 boîtes de shulker fait 24, une petite base 40+)"
        );
        put(
            "Scan and show chunks up to this far (blocks; you can only scan what is loaded)",
            "Analyse et montre les chunks jusqu'à cette distance (blocs ; seuls les chunks chargés peuvent être analysés)"
        );
        put("Ignore structures", "Ignorer les structures");
        put(
            "Score villages, mansions, outposts, trial chambers and ancient cities much lower",
            "Note beaucoup plus bas les villages, manoirs, avant-postes, chambres des épreuves et cités antiques"
        );
        put("Player activity", "Activité des joueurs");
        put(
            "Count players there now, players Player Tracker saw there, and logout spots",
            "Compte les joueurs présents, ceux que Player Tracker y a vus, et les lieux de déconnexion"
        );
        put("Keep found chunks after you leave, saved per server", "Garde les chunks trouvés après ton départ, enregistrés par serveur");
        put("Show the score and the reasons above each found chunk", "Affiche le score et les raisons au-dessus de chaque chunk trouvé");
        put("Tell you when a chunk is found", "Te prévient quand un chunk est trouvé");
        put("All found chunks: score, where, how far, and why", "Tous les chunks trouvés : score, où, à quelle distance et pourquoi");
        put("Clear the found chunks of this server", "Efface les chunks trouvés sur ce serveur");
        put("BASE FINDER", "CHERCHEUR DE BASES");
        put("%d found", "%d trouvés");
        put("Nothing found yet. Travel around with Base Finder on.", "Rien trouvé pour l'instant. Voyage avec Base Finder activé.");
        put("Base? %d", "Base ? %d");
        put("Possible base at %d %d (score %d): %s", "Base possible en %d %d (score %d) : %s");
        put("shulker box", "boîte de shulker");
        put("shulker boxes", "boîtes de shulker");
        put("ender chest", "coffre de l'Ender");
        put("ender chests", "coffres de l'Ender");
        put("beacon", "balise");
        put("beacons", "balises");
        put("conduit", "conduit");
        put("conduits", "conduits");
        put("chest", "coffre");
        put("chests", "coffres");
        put("barrel", "tonneau");
        put("barrels", "tonneaux");
        put("hopper", "entonnoir");
        put("hoppers", "entonnoirs");
        put("furnace", "four");
        put("furnaces", "fours");
        put("brewing stand", "alambic");
        put("brewing stands", "alambics");
        put("enchanting table", "table d'enchantement");
        put("enchanting tables", "tables d'enchantement");
        put("sign", "panneau");
        put("signs", "panneaux");
        put("bed", "lit");
        put("beds", "lits");
        put("banner", "bannière");
        put("banners", "bannières");
        put("jukebox", "juke-box");
        put("jukeboxes", "juke-box");
        put("crafter", "fabricateur");
        put("crafters", "fabricateurs");
        put("shelf", "étagère");
        put("shelves", "étagères");
        put("head", "tête");
        put("heads", "têtes");
        put("spawner", "générateur");
        put("spawners", "générateurs");
        put("item frame", "cadre");
        put("item frames", "cadres");
        put("armour stand", "support d'armure");
        put("armour stands", "supports d'armure");
        put("painting", "tableau");
        put("paintings", "tableaux");
        put("end crystal", "cristal de l'End");
        put("end crystals", "cristaux de l'End");
        put("named mob", "créature nommée");
        put("named mobs", "créatures nommées");
        put("tamed pet", "animal apprivoisé");
        put("tamed pets", "animaux apprivoisés");
        put("extra villager", "villageois en plus");
        put("extra villagers", "villageois en plus");
        put("penned animal", "animal parqué");
        put("penned animals", "animaux parqués");
        put("dropped item", "objet au sol");
        put("dropped items", "objets au sol");
        put("leash knot", "nœud de laisse");
        put("leash knots", "nœuds de laisse");
        put("lit section", "section éclairée");
        put("lit sections", "sections éclairées");
        put("glass section", "section avec verre");
        put("glass sections", "sections avec verre");
        put("concrete section", "section avec béton");
        put("concrete sections", "sections avec béton");
        put("valuable block section", "section avec blocs précieux");
        put("valuable block sections", "sections avec blocs précieux");
        put("lit nether portal", "portail du Nether allumé");
        put("lit nether portals", "portails du Nether allumés");
        put("redstone section", "section avec redstone");
        put("redstone sections", "sections avec redstone");
        put("obsidian section", "section avec obsidienne");
        put("obsidian sections", "sections avec obsidienne");
        put("very busy section", "section très chargée");
        put("very busy sections", "sections très chargées");
        put("player here now", "joueur ici maintenant");
        put("players here now", "joueurs ici maintenant");
        put("player seen here", "joueur vu ici");
        put("players seen here", "joueurs vus ici");
        put("logout spot", "lieu de déconnexion");
        put("logout spots", "lieux de déconnexion");
        put(
            "Remembers where every player was last seen, shows coordinates on Player ESP and marks last seen spots.",
            "Se souvient de l'endroit où chaque joueur a été vu pour la dernière fois, affiche les coordonnées sur Player ESP et marque ces endroits."
        );
        put("Coordinates on labels", "Coordonnées sur les étiquettes");
        put(
            "Add the player's coordinates and their direction from you to Player ESP's labels",
            "Ajoute les coordonnées du joueur et sa direction par rapport à toi aux étiquettes de Player ESP"
        );
        put("Last seen markers", "Marqueurs de dernière position");
        put(
            "Mark where players out of range were last seen, with their name and how long ago",
            "Marque où les joueurs hors de portée ont été vus pour la dernière fois, avec leur nom et depuis combien de temps"
        );
        put("Marker range", "Portée des marqueurs");
        put("Only show markers closer than this (blocks)", "Montre seulement les marqueurs plus proches que ça (blocs)");
        put("Colour of the last seen markers", "Couleur des marqueurs de dernière position");
        put(
            "Everyone seen on this server: where, when, how far and which way",
            "Tous les joueurs vus sur ce serveur : où, quand, à quelle distance et dans quelle direction"
        );
        put("%d days ago", "il y a %d jours");
        put("filter by name", "filtrer par nom");
        put("PLAYER TRACKER", "SUIVI DES JOUEURS");
        put("%d seen", "%d vus");
        put("Nobody seen yet on this server.", "Personne vu sur ce serveur pour l'instant.");
        put("in range now", "à portée");
        put("L: waypoint   R: forget   M: copy   Esc: back", "G : repère   D : oublier   M : copier   Échap : retour");
        put("Go to that dimension to make a waypoint there", "Va dans cette dimension pour y créer un repère");
        put(
            "Wears the best armour you carry and swaps out pieces that are about to break.",
            "Porte la meilleure armure que tu as sur toi et remplace les pièces qui vont casser."
        );
        put("Prefer", "Préférer");
        put(
            "Which protection counts more when two pieces are close: Blast for crystal and anchor PvP, Protection for everything else",
            "Quelle protection compte le plus quand deux pièces se valent : Explosion pour le PvP aux cristaux et aux ancres, Protection pour le reste"
        );
        put("Swap at uses left", "Changer à utilisations restantes");
        put(
            "Swap a worn piece for another one when it has this many uses left or fewer (0 = never)",
            "Remplace une pièce portée quand il lui reste ce nombre d'utilisations ou moins (0 = jamais)"
        );
        put("Keep elytra", "Garder les élytres");
        put("Never swap a worn elytra for a chestplate", "Ne remplace jamais des élytres portées par un plastron");
        put("Ticks between two swaps", "Ticks entre deux changements");
        put(
            "Eats food when you are hungry and a golden apple when your health is low, then goes back to your slot.",
            "Mange quand tu as faim et une pomme dorée quand ta vie est basse, puis revient à ton emplacement."
        );
        put("Hunger", "Faim");
        put(
            "Eat food when the hunger bar is at or below this (out of 20; 0 = never eat for hunger)",
            "Mange quand la barre de faim est à cette valeur ou moins (sur 20 ; 0 = ne jamais manger pour la faim)"
        );
        put("Gapple health", "Vie pour pomme dorée");
        put("Eat a golden apple at or below this much health + absorption (0 = never)", "Mange une pomme dorée à cette vie + absorption ou moins (0 = jamais)");
        put("Enchanted first", "Enchantée d'abord");
        put(
            "When health is low, eat an enchanted golden apple before a normal one",
            "Quand la vie est basse, mange une pomme dorée enchantée avant une normale"
        );
        put("Gapples for hunger", "Pommes dorées pour la faim");
        put(
            "Also eat golden apples when only hungry (off: keep them for low health)",
            "Mange aussi les pommes dorées quand tu as seulement faim (désactivé : gardées pour la vie basse)"
        );
        put("Switches to the right tool for the block you are mining, then back.", "Prend le bon outil pour le bloc que tu mines, puis revient.");
        put("Go back to the slot you were on when you stop mining", "Revient à ton emplacement quand tu arrêtes de miner");
        put("Keep uses", "Garder des utilisations");
        put(
            "Do not use a tool with this many uses left or fewer, so it does not break (0 = use it up)",
            "N'utilise pas un outil auquel il reste ce nombre d'utilisations ou moins, pour qu'il ne casse pas (0 = jusqu'au bout)"
        );
        put(
            "Look at a player and see their armour, held items, enchantments and durability, and what is in a shulker box they hold.",
            "Regarde un joueur pour voir son armure, ce qu'il tient, les enchantements et la durabilité, et le contenu d'une boîte de shulker qu'il tient."
        );
        put("Look at a player first", "Regarde d'abord un joueur");
        put("INV SEE", "INV SEE");
        put("Out of sight: last gear seen", "Hors de vue : dernier équipement vu");
        put("Totem in hand", "Totem en main");
        put("No totem in hand", "Pas de totem en main");
        put("Chest", "Torse");
        put("Legs", "Jambes");
        put("Feet", "Pieds");
        put("Main hand", "Main principale");
        put("Offhand", "Main secondaire");
        put("empty", "vide");
        put("Inside", "Dans");
        put("Hover an item for details   Esc: close", "Survole un objet pour les détails   Échap : fermer");
        put(
            "Keeps a totem of undying in your offhand: the next one goes in as soon as one pops.",
            "Garde un totem d'immortalité dans ta main secondaire : le suivant y va dès qu'un totem éclate."
        );
        put(
            "Ticks to wait after the offhand loses its totem before the next one goes in (0 = straight away, 20 = one second)",
            "Ticks à attendre après la perte du totem avant de mettre le suivant (0 = tout de suite, 20 = une seconde)"
        );
        put("Delay", "Délai");
        put("Replace offhand", "Remplacer la main secondaire");
        put(
            "Also swap out what you hold in your offhand (a shield, food...) for a totem. Off: only fill an empty offhand",
            "Échange aussi ce que tu tiens en main secondaire (bouclier, nourriture...) contre un totem. Désactivé : remplit seulement une main secondaire vide"
        );
        put("Below health", "Sous la vie");
        put(
            "Only put a totem in at or below this much health + absorption (20 = always)",
            "Met un totem seulement à cette vie + absorption ou moins (20 = toujours)"
        );
        put("Use hotbar", "Utiliser la barre rapide");
        put(
            "Also take totems from the hotbar. Off: only from the rest of the inventory, so the hotbar ones stay where you put them",
            "Prend aussi les totems de la barre rapide. Désactivé : seulement du reste de l'inventaire, pour que ceux de la barre restent en place"
        );
        put("Alerts", "Alertes");
        put(
            "Tell you when a totem pops and how many are left, and warn you when there are none",
            "Te dit quand un totem éclate et combien il en reste, et te prévient quand il n'y en a plus"
        );
        put("Totem popped, %d left", "Totem éclaté, %d restants");
        put("Totem popped, none left!", "Totem éclaté, plus aucun !");
        put("No totems left!", "Plus de totems !");
        put("X Y Z (empty: here)", "X Y Z (vide : ici)");
        put("not X Y Z", "pas X Y Z");
        put("Type X Y Z or X Z, or leave it empty for here", "Tape X Y Z ou X Z, ou laisse vide pour ici");
        put("Add at coordinates", "Ajouter aux coordonnées");
        put("Type X Y Z (or X Z) and save a waypoint there", "Tape X Y Z (ou X Z) et enregistre un repère à cet endroit");
        put("No waypoints yet. Press B in game.", "Aucun repère. Appuie sur B en jeu.");
        put("L: show/hide   R: delete   M: copy   Esc: back", "G : afficher/cacher   D : supprimer   M : copier   Échap : retour");
        put("(hidden)", "(caché)");
        put("Enter or Esc to save", "Entrée ou Échap pour enregistrer");
        put("THEME EDITOR", "ÉDITEUR DE THÈME");
        put("Accent", "Accent");
        put("Accent 2", "Accent 2");
        put("Panel", "Panneau");
        put("Header", "En-tête");
        put("Card background", "Fond des cartes");
        put("Border", "Bordure");
        put("Text", "Texte");
        put("Text dim", "Texte atténué");
        put("Title text", "Texte du titre");
        put("Hover", "Survol");
        put("Slider track", "Piste des curseurs");
        put("Screen dim", "Voile de l'écran");
        put("alpha, red, green, blue", "alpha, rouge, vert, bleu");
        put("QUICK COLOURS", "COULEURS RAPIDES");
        put("new theme name", "nom du nouveau thème");
        put("NEW", "NOUV.");
        put("SAVE", "SAUVER");
        put("RESET", "RÉINIT.");
        put("DONE", "FERMER");
        put("Saved %s", "%s enregistré");
        put("Saved as %s", "Enregistré sous %s");
        put("Back to the saved colours", "Retour aux couleurs enregistrées");
        put("Type a name for the new theme first", "Tape d'abord un nom pour le nouveau thème");
        put("Menu background", "Fond des menus");
        put("Cyberspace", "Cyberespace");
        put("Interactive background", "Fond interactif");
        put(
            "The background follows the mouse, its points gather around the cursor and a click sends a shock wave",
            "Le fond suit la souris, ses points tournent autour du curseur et un clic envoie une onde de choc"
        );
        put("Loading animation", "Animation de chargement");
        put(
            "A warp tunnel and a progress ring on the loading screens; hold the click to go faster",
            "Un tunnel en hyper-vitesse et un anneau de progression sur les écrans de chargement ; maintiens le clic pour accélérer"
        );
        put(
            "A boot sequence over the game's loading screen: the logo flies together, a boot log types itself, an energy bar fills",
            "Une séquence de démarrage sur l'écran de chargement : le logo s'assemble, un journal s'écrit, une barre d'énergie se remplit"
        );
        put("Hold the click to warp faster", "Maintiens le clic pour accélérer");
        put("Neon buttons", "Boutons néon");
        put("The buttons and sliders of the game in the neon style of the menus", "Les boutons et curseurs du jeu dans le style néon des menus");
        put("Menu transitions", "Transitions des menus");
        put("A scan line uncovers each new menu, with a short glitch", "Une ligne de balayage dévoile chaque nouveau menu, avec un court glitch");
        put("WARP %.1fx", "DISTORSION %.1fx");
        put("LINK ONLINE", "LIAISON ACTIVE");
        put("CORE %.1f°C", "NOYAU %.1f°C");
        put("Cartographer", "Cartographe");
        put("Explore 1000 chunks of one world", "Explore 1000 chunks d'un monde");
        put("Server history", "Historique des serveurs");
        put("SERVER HISTORY", "HISTORIQUE DES SERVEURS");
        put("No server joined yet", "Aucun serveur rejoint pour l'instant");
        put("%s  -  %d visits", "%s  -  %d visites");
        put("Click: join   Right click: forget   Esc: back", "Clic : rejoindre   Clic droit : oublier   Échap : retour");
        put("Leave the world to join a server   Right click: forget", "Quitte le monde pour rejoindre un serveur   Clic droit : oublier");
        put("The servers you joined, with the time spent on each", "Les serveurs que tu as rejoints, avec le temps passé sur chacun");
        put(
            "Buttons on the title screen to join the last server again and to see the servers you joined",
            "Des boutons sur l'écran titre pour rejoindre le dernier serveur et voir les serveurs rejoints"
        );
        put("What is behind the title screen and the menus", "Ce qu'il y a derrière l'écran titre et les menus");
        put("Synthwave", "Synthwave");
        put("Your screenshots", "Tes captures d'écran");
        put("Explored Map", "Carte explorée");
        put("Remembers where you have been; M shows the map of it.", "Retient où tu es allé ; M en affiche la carte.");
        put("MAP  -  %s  -  %d chunks", "CARTE  -  %s  -  %d chunks");
        put("Drag: move   Wheel: zoom   Space: back to you   Esc: close", "Glisser : bouger   Molette : zoom   Espace : revenir sur toi   Échap : fermer");
        put("Discord Presence", "Statut Discord");
        put("Show on your Discord profile that you are playing ZenClient.", "Affiche sur ton profil Discord que tu joues avec ZenClient.");
        put("Application ID", "ID d'application");
        put("Create an application on discord.com/developers and paste its ID here", "Crée une application sur discord.com/developers et colle son ID ici");
        put("Show server", "Montrer le serveur");
        put("Show the name of the server you play on", "Montre le nom du serveur où tu joues");
        put("Show dimension", "Montrer la dimension");
        put("Show whether you are in the Overworld, the Nether or the End", "Montre si tu es à la surface, dans le Nether ou dans l'End");
        put("Image key", "Clé de l'image");
        put(
            "The name of an image uploaded in your application (Rich Presence > Art Assets)",
            "Le nom d'une image envoyée dans ton application (Rich Presence > Art Assets)"
        );
        put("In the menus", "Dans les menus");
        put("Playing singleplayer", "Joue en solo");
        put("Playing on %s", "Joue sur %s");
        put("Playing multiplayer", "Joue en multijoueur");
        put("In the Overworld", "À la surface");
        put("In the Nether", "Dans le Nether");
        put("In the End", "Dans l'End");
        put("no ID", "pas d'ID");
        put("connected", "connecté");
        put("Discord not found", "Discord introuvable");
        put("Achievement unlocked!", "Succès débloqué !");
        put("ACHIEVEMENTS  %d / %d", "SUCCÈS  %d / %d");
        put("Click or Esc to close", "Clic ou Échap pour fermer");
        put("Hello there", "Salut toi");
        put("Open the ZenClient menu", "Ouvre le menu ZenClient");
        put("Customizer", "Décorateur");
        put("Change the menu theme", "Change le thème du menu");
        put("Photographer", "Photographe");
        put("Take a photo in photo mode", "Prends une photo en mode photo");
        put("Rewind", "Retour en arrière");
        put("Watch a replay of yourself", "Regarde un replay de toi");
        put("Globetrotter", "Globe-trotteur");
        put("Travel 10 km in one session", "Parcours 10 km en une session");
        put("Sky high", "Tête dans les nuages");
        put("Go above Y 320", "Monte au-dessus de Y 320");
        put("Rock bottom", "Tout au fond");
        put("Go below Y -60", "Descends sous Y -60");
        put("Speed demon", "Fou du volant");
        put("Move faster than 20 blocks per second", "Va plus vite que 20 blocs par seconde");
        put("Night owl", "Oiseau de nuit");
        put("Play between midnight and 4 in the morning", "Joue entre minuit et 4 heures du matin");
        put("Marathon", "Marathon");
        put("Play 2 hours in one session", "Joue 2 heures en une session");
        put("Hunter", "Chasseur");
        put("Defeat 50 creatures in one session", "Vaincs 50 créatures en une session");
        put("Miner", "Mineur");
        put("Break 500 blocks in one session", "Casse 500 blocs en une session");
        put("Builder", "Bâtisseur");
        put("Place 500 blocks in one session", "Pose 500 blocs en une session");
        put("Phoenix", "Phénix");
        put("Die and come back", "Meurs et reviens");
        put("Ghost", "Fantôme");
        put("Leave your body with Freecam", "Sors de ton corps avec Freecam");
        put("Up up down down", "Haut haut bas bas");
        put("Find the secret code", "Trouve le code secret");
        put("Snake charmer", "Charmeur de serpent");
        put("Score 20 in the hidden game", "Marque 20 points au jeu caché");
        put("SESSION RECAP", "RÉCAP DE LA SESSION");
        put("Time played", "Temps de jeu");
        put("Distance travelled", "Distance parcourue");
        put("Blocks broken", "Blocs cassés");
        put("Blocks placed", "Blocs posés");
        put("Creatures defeated", "Créatures vaincues");
        put("Deaths", "Morts");
        put("Damage taken", "Dégâts reçus");
        put("Top speed", "Vitesse max");
        put("Highest / lowest", "Plus haut / plus bas");
        put("Session recap", "Récap de session");
        put(
            "After you leave a world or a server, show what you did in that session",
            "Quand tu quittes un monde ou un serveur, affiche ce que tu as fait pendant la session"
        );
        put("Achievements", "Succès");
        put("See the ZenClient achievements you have unlocked", "Vois les succès ZenClient que tu as débloqués");
        put("Photo Mode", "Mode photo");
        put(
            "Hide the HUD, add a filter, zoom with the wheel and take a photo with Space.",
            "Cache le HUD, ajoute un filtre, zoome à la molette et prends une photo avec Espace."
        );
        put("Filter", "Filtre");
        put("The colour laid over the picture", "La couleur posée sur l'image");
        put("None", "Aucun");
        put("Warm", "Chaud");
        put("Cold", "Froid");
        put("Noir", "Noir");
        put("Vintage", "Vintage");
        put("Dream", "Rêve");
        put("Vignette", "Vignette");
        put("Darker corners", "Coins plus sombres");
        put("Cinema bars", "Bandes cinéma");
        put("Black bars at the top and the bottom", "Des bandes noires en haut et en bas");
        put("Grid", "Grille");
        put("Lines on the thirds, to place what you shoot (not in the photo)", "Des lignes aux tiers pour cadrer (pas sur la photo)");
        put("Photo saved in the screenshots folder", "Photo enregistrée dans le dossier screenshots");
        put("Filter: %s", "Filtre : %s");
        put("PHOTO", "PHOTO");
        put("Exit", "Quitter");
        put(
            "Wheel: zoom   Right drag: look around   Space: photo   H: hide   Esc: leave",
            "Molette : zoom   Glisser : regarder   Espace : photo   H : cacher   Échap : quitter"
        );
        put("Replay", "Replay");
        put(
            "Keeps your last seconds; Play shows a ghost of you going through them again.",
            "Garde tes dernières secondes ; Lire montre un fantôme de toi qui les refait."
        );
        put("Length", "Durée");
        put("How many seconds are kept", "Combien de secondes sont gardées");
        put("Play", "Lire");
        put("Watch a ghost of you go through the last seconds again", "Regarde un fantôme de toi refaire les dernières secondes");
        put("Stop", "Arrêter");
        put("Stop the replay", "Arrête le replay");
        put("playing", "lecture");
        put("REPLAY %.1f / %.1f s", "REPLAY %.1f / %.1f s");
        put("Score %d   Best %d", "Score %d   Record %d");
        put("GAME OVER", "PERDU");
        put("Space to play again, Esc to leave", "Espace pour rejouer, Échap pour quitter");
        put("Sound pack", "Pack de sons");
        put(
            "How the interface sounds: neon synth, soft tones, 8-bit or the game's own clicks",
            "Le son de l'interface : synthé néon, sons doux, 8-bit ou les clics du jeu"
        );
        put("Neon", "Néon");
        put("Soft", "Doux");
        put("Retro", "Rétro");
        put("Minecraft", "Minecraft");
        put("Menu music", "Musique du menu");
        put(
            "A synthwave loop on the title screen and the menus, in place of the game's menu music",
            "Une boucle synthwave sur l'écran titre et les menus, à la place de la musique du jeu"
        );
        put("Pause screen", "Écran de pause");
        put("The neon logo and a summary of the session on the pause menu", "Le logo néon et un résumé de la session dans le menu pause");
        put("Death screen", "Écran de mort");
        put("Show where you died, with red edges", "Affiche où tu es mort, avec des bords rouges");
        put("Connecting screen", "Écran de connexion");
        put("The logo, a spinner and the time spent while joining a server", "Le logo, une roue qui tourne et le temps écoulé pendant la connexion");
        put("Reconnect button", "Bouton de reconnexion");
        put("A button to join the server again after a disconnection", "Un bouton pour rejoindre le serveur après une déconnexion");
        put("Auto reconnect", "Reconnexion auto");
        put(
            "Join again by itself after a countdown (gives up after 5 tries in a row)",
            "Rejoint tout seul après un compte à rebours (abandonne après 5 essais d'affilée)"
        );
        put("Reconnect delay", "Délai de reconnexion");
        put("Seconds before joining again by itself", "Secondes avant de rejoindre tout seul");
        put("Inventory blur", "Flou des inventaires");
        put("Blur the world behind inventories and chests", "Floute le monde derrière les inventaires et les coffres");
        put("Themed tooltips", "Info-bulles au thème");
        put("Tooltips in the colours of the menu theme", "Des info-bulles aux couleurs du thème du menu");
        put("Rejoin %s (%d s)", "Rejoindre %s (%d s)");
        put("Rejoin %s", "Rejoindre %s");
        put("Session: %s", "Session : %s");
        put("Singleplayer", "Solo");
        put("Server: %s", "Serveur : %s");
        put("Died at %d %d %d", "Mort en %d %d %d");
        put("ESP Look", "Style des ESP");
        put(
            "The look of every ESP: boxes, corners, filled boxes or a glow, and how targets appear.",
            "L'apparence de tous les ESP : boîtes, coins, boîtes remplies ou lueur, et l'arrivée des cibles."
        );
        put("How the targets are drawn", "Comment les cibles sont dessinées");
        put("Box", "Boîte");
        put("Corners", "Coins");
        put("Filled", "Remplie");
        put("Glow", "Lueur");
        put("Fill opacity", "Opacité du remplissage");
        put("How solid the filled boxes and the glow are", "À quel point les boîtes remplies et la lueur sont opaques");
        put("Fade in", "Apparition en fondu");
        put("New targets appear gently instead of all at once", "Les nouvelles cibles apparaissent en douceur au lieu d'un coup");
        put("Gradient tracers", "Traceurs en dégradé");
        put(
            "Tracers start clear at the crosshair and get their colour toward the target",
            "Les traceurs partent transparents du viseur et prennent leur couleur vers la cible"
        );
        put("Cosmetics", "Cosmétiques");
        put(
            "A trail, an aura, a halo and a cape that only you see, and your own hit colour.",
            "Une traînée, une aura, une auréole et une cape que toi seul vois, et ta couleur de coup."
        );
        put("Trail", "Traînée");
        put("A glowing line behind you as you move", "Une ligne lumineuse derrière toi quand tu bouges");
        put("Trail length", "Longueur de la traînée");
        put("How long the trail is (steps)", "La longueur de la traînée (pas)");
        put("Aura", "Aura");
        put("Turning rings around your feet (seen in third person)", "Des anneaux qui tournent autour de tes pieds (visibles en troisième personne)");
        put("Halo", "Auréole");
        put("A glowing ring over your head (seen in third person)", "Un anneau lumineux au-dessus de ta tête (visible en troisième personne)");
        put("Cape", "Cape");
        put("A ZenClient cape on your back (only you see it)", "Une cape ZenClient dans ton dos (toi seul la vois)");
        put("Colour the trail, the aura and the halo with a moving rainbow", "Colore la traînée, l'aura et l'auréole d'un arc-en-ciel qui défile");
        put("Change the colour creatures flash when they are hit", "Change la couleur que prennent les créatures quand elles sont touchées");
        put("Hit flash colour", "Couleur du flash");
        put("Ambience", "Ambiance");
        put(
            "Northern lights at night, a fade between dimensions and a burst when a creature you hit dies.",
            "Des aurores boréales la nuit, un fondu entre les dimensions et un éclat quand une créature que tu frappes meurt."
        );
        put("Aurora", "Aurore boréale");
        put("Northern lights in the night sky of the overworld", "Des aurores boréales dans le ciel de nuit de la surface");
        put("Aurora colour", "Couleur de l'aurore");
        put("Dimension fade", "Fondu de dimension");
        put("Fade in with the name of the dimension when you arrive in one", "Un fondu avec le nom de la dimension quand tu y arrives");
        put("Kill effect", "Effet de victoire");
        put("A burst of light and a chime when a creature you hit dies", "Un éclat de lumière et un carillon quand une créature que tu as frappée meurt");
        put("View Model", "Objet en main");
        put("Move and resize the items in your hands.", "Déplace et redimensionne les objets dans tes mains.");
        put("Sideways", "Côté");
        put("Move the hands toward the edges (+) or the middle (-)", "Écarte les mains vers les bords (+) ou le milieu (-)");
        put("Move the hands up (+) or down (-)", "Monte (+) ou descend (-) les mains");
        put("Depth", "Profondeur");
        put("Move the hands closer (+) or further (-)", "Rapproche (+) ou éloigne (-) les mains");
        put("Item size", "Taille des objets");
        put("How big the items in your hands look", "La taille des objets dans tes mains");
        put("Item Physics", "Physique des objets");
        put("Dropped items lie flat on the ground instead of floating and spinning.", "Les objets au sol sont posés à plat au lieu de flotter et tourner.");
        put("Smooth", "Fluide");
        put("Zoom in and out gradually instead of all at once", "Zoome et dézoome progressivement au lieu d'un coup");
        put("Scroll to adjust", "Molette pour ajuster");
        put("While zoomed, the mouse wheel zooms further in or out", "Pendant le zoom, la molette zoome plus ou moins");
        put("HUD font", "Police du HUD");
        put("A squared pixel font for the text of the HUD elements", "Une police pixel carrée pour les textes du HUD");
        put("Edit HUD layout", "Disposer le HUD");
        put(
            "Move each HUD element with the mouse, resize it with the wheel, right click to put it back",
            "Déplace chaque élément du HUD à la souris, change sa taille avec la molette, clic droit pour le remettre"
        );
        put(
            "Drag to move, scroll to resize, right click to reset. Esc when done",
            "Glisse pour déplacer, molette pour la taille, clic droit pour remettre. Échap pour finir"
        );
        put("Rainbow", "Arc-en-ciel");
        put("Colour the names with a slowly moving rainbow", "Colore les noms d'un arc-en-ciel qui défile doucement");
        put("Animations", "Animations");
        put("Names slide in and out when modules switch on and off", "Les noms glissent quand les modules s'allument et s'éteignent");
        put("Keystrokes", "Touches");
        put("Shows the keys you press and your clicks per second.", "Affiche les touches que tu appuies et tes clics par seconde.");
        put("Compass", "Boussole");
        put("A compass strip at the top of the screen, with your waypoints on it.", "Une bande de boussole en haut de l'écran, avec tes points de passage.");
        put("Show waypoints on the compass, with their distance", "Affiche les points de passage sur la boussole, avec leur distance");
        put("Combat HUD", "HUD de combat");
        put(
            "A red arc where hits come from, and a hit marker when yours land.",
            "Un arc rouge du côté d'où viennent les coups, et une marque quand les tiens touchent."
        );
        put("Damage direction", "Direction des dégâts");
        put("A red arc on the side the last hit came from", "Un arc rouge du côté d'où vient le dernier coup");
        put("Hit markers", "Marques de coup");
        put("A small cross around the crosshair when your hit lands", "Une petite croix autour du viseur quand ton coup touche");
        put("Hit sound", "Son de coup");
        put("A short click with each hit marker", "Un petit clic avec chaque marque de coup");
        put("Crosshair", "Viseur");
        put(
            "Your own crosshair: shape, colour, size, and a gap that opens as you move.",
            "Ton propre viseur : forme, couleur, taille, et un écart qui s'ouvre quand tu bouges."
        );
        put("Shape", "Forme");
        put("What the crosshair looks like", "L'apparence du viseur");
        put("Cross", "Croix");
        put("Cross and dot", "Croix et point");
        put("Dot", "Point");
        put("Circle", "Cercle");
        put("Length of each arm (pixels)", "Longueur de chaque branche (pixels)");
        put("Gap", "Écart");
        put("Space in the middle (pixels)", "Espace au milieu (pixels)");
        put("Thickness", "Épaisseur");
        put("Width of the lines (pixels)", "Largeur des traits (pixels)");
        put("Dynamic", "Dynamique");
        put("The gap opens while you move or jump", "L'écart s'ouvre quand tu bouges ou sautes");
        put("Attack cooldown", "Recharge de l'attaque");
        put("A thin bar under the crosshair while your attack recharges", "Une fine barre sous le viseur pendant que ton attaque se recharge");
        put("Health Bar", "Barre de vie");
        put(
            "A smooth health bar in place of the hearts, and a red warning when you are low.",
            "Une barre de vie fluide à la place des cœurs, et une alerte rouge quand tu es bas."
        );
        put("Numbers", "Chiffres");
        put("Write your health on the bar", "Écrit ta vie sur la barre");
        put("Low health warning", "Alerte vie basse");
        put("The edges of the screen pulse red when your health is low", "Les bords de l'écran battent en rouge quand ta vie est basse");
        put("FPS Graph", "Graphe FPS");
        put(
            "A graph of the frame times, the FPS and your speed in blocks per second.",
            "Un graphe du temps de chaque image, les FPS et ta vitesse en blocs par seconde."
        );
        put("Watermark", "Logo");
        put("The animated ZenClient logo in a corner of the screen.", "Le logo ZenClient animé dans un coin de l'écran.");
        put("Combat", "Combat");
        put("Utility", "Utilitaire");
        put("Aim Assist", "Aide à la visée");
        put("Smoothly nudges your aim towards nearby targets.", "Oriente doucement ta visée vers les cibles proches.");
        put("Maximum distance to a target (blocks)", "Distance maximale à une cible (blocs)");
        put("Max angle", "Angle max");
        put("Targets further than this from your crosshair are ignored (degrees)", "Les cibles plus éloignées que ça de ton viseur sont ignorées (degrés)");
        put("Strength", "Force");
        put("Percent of the remaining angle corrected every tick", "Pourcentage de l'angle restant corrigé à chaque tick");
        put("Max speed", "Vitesse max");
        put("Most it can turn in one tick (degrees)", "Rotation maximale en un tick (degrés)");
        put("Aim at", "Viser");
        put("Hitbox only turns until the crosshair is on the target", "Hitbox : ne tourne que jusqu'à ce que le viseur soit sur la cible");
        put("Priority", "Priorité");
        put("Which target to pick when several are in range", "Quelle cible choisir quand plusieurs sont à portée");
        put("Vertical", "Vertical");
        put("Also adjust up and down", "Ajuste aussi de haut en bas");
        put("Assist towards other players", "Aide à viser les autres joueurs");
        put("Mobs", "Mobs");
        put("Assist towards mobs (this includes the Practice dummy)", "Aide à viser les mobs (le mannequin de l'entraînement compris)");
        put("Ignore team", "Ignorer l'équipe");
        put("Skip players on your scoreboard team", "Ignore les joueurs de ton équipe");
        put("Visible only", "Visibles seulement");
        put("Ignore targets that are behind blocks", "Ignore les cibles cachées derrière des blocs");
        put("Only while attacking", "Seulement en attaquant");
        put("Only assist while the attack button is held", "N'aide que quand le bouton d'attaque est maintenu");
        put("Weapon only", "Arme seulement");
        put(
            "Only with a sword, axe, spear, mace or trident in your main hand",
            "Seulement avec une épée, une hache, une lance, une masse ou un trident en main"
        );
        put("Hitbox", "Hitbox");
        put("Head", "Tête");
        put("Body", "Corps");
        put("Health", "Vie");
        put("Cooldown", "Délai");
        put(
            "Attack once the weapon is charged to this percent (100 = fully charged)",
            "Attaque une fois l'arme chargée à ce pourcentage (100 = chargée à fond)"
        );
        put("Attack players", "Attaque les joueurs");
        put("Attack mobs (this includes the Practice dummy)", "Attaque les mobs (le mannequin de l'entraînement compris)");
        put("Never attack players on your scoreboard team", "N'attaque jamais les joueurs de ton équipe");
        put("Hold attack key", "Maintenir l'attaque");
        put("Only attack while the attack button is held down", "N'attaque que si le bouton d'attaque est maintenu");
        put("Target range", "Portée de la cible");
        put("Only go for targets closer than this (blocks)", "Ne vise que les cibles plus proches que ça (blocs)");
        put("Place range", "Portée de pose");
        put("Furthest block you will place on or click (blocks)", "Bloc le plus loin où poser ou cliquer (blocs)");
        put("Min damage", "Dégâts min");
        put(
            "Only act if the explosion would deal at least this to the target (2 = one heart)",
            "N'agit que si l'explosion inflige au moins ça à la cible (2 = un cœur)"
        );
        put("Max self damage", "Dégâts max sur toi");
        put(
            "Never use a spot that would hurt you more than this (2 = one heart; 100 = no limit)",
            "N'utilise jamais un emplacement qui te ferait plus mal que ça (2 = un cœur ; 100 = aucune limite)"
        );
        put("Suicide guard", "Garde-fou suicide");
        put("Never use a spot that would kill you. Turn off only for testing", "N'utilise jamais un emplacement qui te tuerait. À couper seulement pour tester");
        put("Min health", "Vie min");
        put("Stop while your health (with absorption) is at or below this", "S'arrête quand ta vie (absorption comprise) est à ce niveau ou en dessous");
        put("Action delay", "Délai d'action");
        put("Ticks between placing, charging and detonating", "Ticks entre la pose, la charge et la détonation");
        put("Also target mobs (this includes the Practice dummy)", "Vise aussi les mobs (le mannequin de l'entraînement compris)");
        put("Never target players on your scoreboard team", "Ne vise jamais les joueurs de ton équipe");
        put("Switch back", "Revenir à l'objet");
        put("Return to the hotbar slot you had selected when done", "Revient à la case de barre rapide que tu avais choisie une fois fini");
        put("Respawn anchors do not explode in the Nether", "Les ancres de réapparition n'explosent pas dans le Nether");
        put(
            "Respawn anchors do not explode in the Nether, so Anchor Aura switched off",
            "Les ancres de réapparition n'explosent pas dans le Nether, Anchor Aura s'est donc éteint"
        );
        put("You need respawn anchors and glowstone in your hotbar", "Il te faut des ancres de réapparition et de la pierre lumineuse dans ta barre rapide");
        put("No usable spot near %s: %s", "Aucun emplacement utilisable près de %s : %s");
        put("%s: no spot", "%s : aucun emplacement");
        put(
            "this world is on Peaceful, where respawn anchors do no damage to players (use /difficulty normal)",
            "ce monde est en Pacifique, où les ancres ne font aucun dégât aux joueurs (utilise /difficulty normal)"
        );
        put(
            "no block within reach to place an anchor on next to it (get closer, or raise Place range up to your reach)",
            "aucun bloc à portée pour poser une ancre à côté de la cible (rapproche-toi, ou monte la Portée de pose jusqu'à ta portée)"
        );
        put("the explosion would only deal %d to it (Min damage is %d)", "l'explosion ne lui ferait que %d de dégâts (Dégâts min : %d)");
        put(
            "the safest spot would still deal %d damage to you (Max self damage %d%s); stand behind a wall, wear armour, or raise the limit",
            "l'emplacement le plus sûr te ferait encore %d de dégâts (Dégâts max sur toi : %d%s) ; mets-toi derrière un mur, porte une armure, ou monte la limite"
        );
        put(", Suicide guard on", ", Garde-fou suicide actif");
        put("Repeat", "Répéter");
        put(
            "Keep selling whenever enough items build up. Off = sell once, then switch off",
            "Continue de vendre dès que assez d'objets s'accumulent. Off = vend une fois, puis s'éteint"
        );
        put("Min stacks", "Piles min");
        put("Start a sale once at least this many stacks can be sold", "Lance une vente dès qu'au moins ce nombre de piles est vendable");
        put("Clicks per tick", "Clics par tick");
        put(
            "Items moved into the menu each tick (lower it if the server kicks you)",
            "Objets déplacés dans le menu à chaque tick (baisse-le si le serveur te kick)"
        );
        put("Ticks to wait after a sale before the next one (20 = 1 second)", "Ticks à attendre après une vente avant la suivante (20 = 1 seconde)");
        put("Keep hotbar", "Garder la barre rapide");
        put("Never sell items in your hotbar", "Ne vend jamais les objets de ta barre rapide");
        put("Skip gear", "Ignorer l'équipement");
        put("Never sell tools, weapons and armour (anything with durability)", "Ne vend jamais outils, armes et armures (tout ce qui a de la durabilité)");
        put("Skip items", "Objets à garder");
        put(
            "Item names to keep, comma separated (e.g. totem,elytra,shulker_box)",
            "Noms d'objets à garder, séparés par des virgules (ex. totem,elytra,shulker_box)"
        );
        put("Confirm button", "Bouton de confirmation");
        put(
            "Text on the menu's confirm button. Leave empty if closing the menu already sells",
            "Texte du bouton de confirmation du menu. Laisse vide si fermer le menu vend déjà"
        );
        put("Confirm slot", "Case de confirmation");
        put(
            "Menu slot to click instead of searching by text (-1 = search by text)",
            "Case du menu à cliquer au lieu de chercher par texte (-1 = chercher par texte)"
        );
        put("Server", "Serveur");
        put("Only run on servers whose address contains this (empty = any server)", "Ne tourne que sur les serveurs dont l'adresse contient ça (vide = tous)");
        put("Sell now", "Vendre maintenant");
        put("Sell once right now, then switch off", "Vend une fois tout de suite, puis s'éteint");
        put(
            "This only runs on servers matching \"%s\" (see the Server setting)",
            "Ceci ne tourne que sur les serveurs correspondant à \"%s\" (voir le réglage Serveur)"
        );
        put("selling", "vente");
        put("Nothing to sell", "Rien à vendre");
        put("The /sell menu did not open", "Le menu /sell ne s'est pas ouvert");
        put("The /sell menu took none of the items, so Auto Sell switched off", "Le menu /sell n'a accepté aucun objet, Vente auto s'est donc éteinte");
        put(
            "No button matching \"%s\" in the menu, so it is closed instead (fine if this server pays out on close). Menu: %s",
            "Aucun bouton correspondant à \"%s\" dans le menu, il est donc fermé à la place (normal si ce serveur paie à la fermeture). Menu : %s"
        );
        put("(empty)", "(vide)");
        put("How far to look for holes (blocks)", "Distance de recherche des trous (blocs)");
        put("Vertical range", "Portée verticale");
        put("How far up and down to look (blocks)", "Distance de recherche vers le haut et le bas (blocs)");
        put("Double holes", "Trous doubles");
        put("Also show holes that are two blocks wide", "Montre aussi les trous larges de deux blocs");
        put("Weak holes", "Trous faibles");
        put(
            "Also show holes made of ordinary blocks (stone, netherrack...), not only obsidian and bedrock",
            "Montre aussi les trous en blocs ordinaires (pierre, netherrack...), pas seulement en obsidienne et bedrock"
        );
        put("Flat boxes", "Boîtes plates");
        put("Draw a flat rectangle on the floor instead of a full block", "Dessine un rectangle plat au sol au lieu d'un bloc entier");
        put("Bedrock colour", "Couleur bedrock");
        put("Holes made only of bedrock", "Trous faits uniquement de bedrock");
        put("Obsidian colour", "Couleur obsidienne");
        put("Holes with obsidian or other resistant blocks", "Trous avec de l'obsidienne ou d'autres blocs résistants");
        put("Weak colour", "Couleur faible");
        put("Holes made of ordinary blocks", "Trous faits de blocs ordinaires");
        put("Scan report", "Rapport de scan");
        put(
            "Print in chat what the next scan saw (also done when you switch the module on)",
            "Affiche dans le chat ce que le prochain scan a vu (aussi fait à l'activation du module)"
        );
        put("Bedrock hole", "Trou en bedrock");
        put("Obsidian hole", "Trou en obsidienne");
        put("Weak hole", "Trou faible");
        put(" (double)", " (double)");
        put(
            "scanned %d positions (%d blocks around you, %d up/down): %d usable floors, %d with room to stand, %d walled in on 3 sides, %d on all 4. Showing %d holes (%d bedrock, %d obsidian, %d weak).",
            "%d positions scannées (%d blocs autour de toi, %d en haut/bas) : %d sols utilisables, %d avec la place de se tenir, %d entourés sur 3 côtés, %d sur les 4. %d trous affichés (%d bedrock, %d obsidienne, %d faibles)."
        );
        put(" Nothing nearby is walled in on all sides.", " Rien à proximité n'est entouré de murs sur les 4 côtés.");
        put(
            " A hole needs a floor and walls of obsidian or bedrock; turn on Weak holes to include ordinary blocks.",
            " Un trou demande un sol et des murs en obsidienne ou en bedrock ; active Trous faibles pour inclure les blocs ordinaires."
        );
        put("How far to look for tunnels (blocks)", "Distance de recherche des tunnels (blocs)");
        put("Tunnel height in blocks (2 = the usual one-by-two tunnel)", "Hauteur du tunnel en blocs (2 = le tunnel 1x2 habituel)");
        put("Min length", "Longueur min");
        put("Shortest straight run that counts as a tunnel", "Plus courte ligne droite qui compte comme un tunnel");
        put("Tunnel (%d)", "Tunnel (%d)");
        put(
            "scanned %d positions (%d blocks around you, %d up/down): %d with a solid floor, %d with %d free blocks above, %d also with a solid ceiling, %d with walls on both sides (tunnel cells). Showing %d tunnels of at least %d blocks; the longest straight run is %d.",
            "%d positions scannées (%d blocs autour de toi, %d en haut/bas) : %d avec un sol solide, %d avec %d blocs libres au-dessus, %d avec aussi un plafond solide, %d avec des murs des deux côtés (cases de tunnel). %d tunnels d'au moins %d blocs affichés ; la plus longue ligne droite fait %d."
        );
        put(
            " A tunnel is %d blocks high and one block wide with solid floor, ceiling and walls; try another Height or a shorter Min length.",
            " Un tunnel fait %d blocs de haut et un de large, avec sol, plafond et murs solides ; essaie une autre Hauteur ou une Longueur min plus courte."
        );
        put("Give armour", "Donner l'armure");
        put(
            "Wear a full set of enchanted netherite armour (your own armour is put back afterwards)",
            "Porte une armure en netherite enchantée complète (ton armure est remise ensuite)"
        );
        put("Armour type", "Type d'armure");
        put("Which protection enchantment the armour has", "Quel enchantement de protection a l'armure");
        put("Totems", "Totems");
        put("Totems of undying to give (the first goes in your offhand)", "Totems d'immortalité à donner (le premier va dans ta main secondaire)");
        put("Give extras", "Donner les extras");
        put("Obsidian for walls, golden apples and a netherite sword", "Obsidienne pour les murs, pommes dorées et une épée en netherite");
        put("Blast", "Explosion");
        put("Protection", "Protection");
        put("Could not safely save your armour, so it was left alone", "Impossible de sauvegarder ton armure en sécurité, elle a donc été laissée telle quelle");
        put(
            "Could not read your saved armour. It is kept in practice_gear.json in the ZenClient config folder",
            "Impossible de lire ton armure sauvegardée. Elle est gardée dans practice_gear.json dans le dossier de config ZenClient"
        );
        put("Show your height (Y level)", "Montre ta hauteur (niveau Y)");
        put("Coordinates", "Coordonnées");
        put("Show X, Y and Z instead of just the height", "Montre X, Y et Z au lieu de la hauteur seule");
        put("Gear range", "Portée de l'équipement");
        put(
            "Show gear icons only for players closer than this (blocks)",
            "Montre les icônes d'équipement seulement pour les joueurs plus proches que ça (blocs)"
        );
        put("Gear glint", "Brillance de l'équipement");
        put(
            "Show the enchantment shimmer on gear icons. Shimmering icons are redrawn every frame, which costs FPS",
            "Montre la brillance d'enchantement sur les icônes d'équipement. Les icônes qui brillent sont redessinées à chaque image, ce qui coûte des FPS"
        );
        put(
            "Show the enchantment shimmer on the icons. Shimmering icons are redrawn every frame, which costs FPS",
            "Montre la brillance d'enchantement sur les icônes. Les icônes qui brillent sont redessinées à chaque image, ce qui coûte des FPS"
        );
        put("SAFEGUARDS", "SÉCURITÉS");
        put("SAFE", "SÛR");
        put("Give crystals", "Donner les cristaux");
        put(
            "64 end crystals, for crystal PvP against the duel bot (taken back afterwards)",
            "64 cristaux de l'End, pour le PvP aux cristaux contre le bot de duel (repris ensuite)"
        );
        put(
            "Duel: below this health the round is lost and you are healed (not while you still hold a totem, so you can fight on after a pop)",
            "Duel : sous cette vie la manche est perdue et tu es soigné (pas tant que tu as un totem, pour pouvoir continuer après un éclatement)"
        );
        put("Bot level", "Niveau du bot");
        put(
            "Duel: how strong the opponent is. Rookie, Fighter, Veteran, Elite and Nightmare set its gear, totems and how well it plays crystal PvP (Nightmare plays above top-ranked level); Custom uses the settings below",
            "Duel : la force de l'adversaire. Débutant, Combattant, Vétéran, Élite et Cauchemar règlent son équipement, ses totems et son niveau de jeu aux cristaux (Cauchemar joue au-dessus du niveau des meilleurs joueurs classés) ; Perso utilise les réglages plus bas"
        );
        put("Adaptive level", "Niveau adaptatif");
        put(
            "Duel: the bot gets one level stronger after 3 wins in a row and one weaker after 2 losses in a row",
            "Duel : le bot monte d'un niveau après 3 victoires de suite et descend d'un niveau après 2 défaites de suite"
        );
        put("Bot totems", "Totems du bot");
        put("Duel, Custom level: totems the opponent pops before it dies", "Duel, niveau Perso : totems que l'adversaire fait éclater avant de mourir");
        put("Duel, Custom level: the opponent's hit points", "Duel, niveau Perso : les points de vie de l'adversaire");
        put(
            "Duel, Custom level: damage of each melee hit, on top of the sword it holds",
            "Duel, niveau Perso : les dégâts de chaque coup, en plus de l'épée qu'il tient"
        );
        put("Rookie", "Débutant");
        put("Fighter", "Combattant");
        put("Veteran", "Vétéran");
        put("Elite", "Élite");
        put("Nightmare", "Cauchemar");
        put("Custom", "Perso");
        put("Bot: %s   Totems: %d left, %d popped", "Bot : %s   Totems : %d restants, %d éclatés");
        put("The opponent popped a totem (%d left)", "L'adversaire a fait éclater un totem (%d restants)");
        put("Bot level: %s", "Niveau du bot : %s");
        put("Styled HUD", "HUD stylisé");
        put(
            "The chat, the player list, the scoreboard, boss bars, the experience bar and the pop-ups in the neon style",
            "Le chat, la liste des joueurs, le tableau des scores, les barres de boss, la barre d'expérience et les notifications dans le style néon"
        );
        put("ZenClient V%d is ready: it installs when you close the game", "ZenClient V%d est prêt : il s'installe quand tu fermes le jeu");
        put("Styled widgets", "Éléments stylisés");
        put(
            "Lists, text boxes, check boxes, tabs and scroll bars in the neon style, in every menu",
            "Listes, champs de texte, cases à cocher, onglets et barres de défilement dans le style néon, dans tous les menus"
        );
        put("Menu backdrop", "Fond des menus");
        put(
            "The dark tinted backdrop with scan lines and a grid behind the menus you open in a world (options, advancements, statistics...)",
            "Le fond sombre teinté avec des lignes de balayage et une grille derrière les menus que tu ouvres dans un monde (options, progrès, statistiques...)"
        );
        put("Pause backdrop", "Fond de la pause");
        put(
            "A dark tinted backdrop with scan lines, a grid and drifting lights, and a glass panel with running lights behind the pause menu",
            "Un fond sombre teinté avec des lignes de balayage, une grille et des lumières qui dérivent, et un panneau de verre aux lumières qui courent derrière le menu pause"
        );
        put("Auto update", "Mise à jour auto");
        put(
            "When a newer ZenClient jar appears in the update folder, install it when you close the game",
            "Quand un jar ZenClient plus récent apparaît dans le dossier de mise à jour, l'installe à la fermeture du jeu"
        );
        put("Update folder", "Dossier de mise à jour");
        put(
            "Folders to watch for a newer ZenClient jar, separated by ; (%USERPROFILE% works)",
            "Dossiers où chercher un jar ZenClient plus récent, séparés par ; (%USERPROFILE% fonctionne)"
        );
        put("Check for update", "Chercher une mise à jour");
        put("Look in the update folder now", "Cherche dans le dossier de mise à jour maintenant");
        put("ZenClient V%d is ready. It installs when you close the game", "ZenClient V%d est prêt. Il s'installe quand tu fermes le jeu");
        put("ZenClient is up to date (V%d)", "ZenClient est à jour (V%d)");
        put("The update folder does not exist: %s", "Le dossier de mise à jour n'existe pas : %s");
        put("Update check failed: %s", "La recherche de mise à jour a échoué : %s");
        put(
            "The running ZenClient is not a jar (development run), so it cannot update itself",
            "ZenClient ne tourne pas depuis un jar (lancement de développement), il ne peut donc pas se mettre à jour"
        );
        put("Updating itself is only set up for Windows", "La mise à jour automatique n'est prévue que pour Windows");
        put("Neon hotbar", "Barre rapide néon");
        put("A glass hotbar whose selection frame slides from slot to slot", "Une barre rapide de verre dont le cadre de sélection glisse d'une case à l'autre");
        put("Animated inventory", "Inventaire animé");
        put(
            "In inventories and chests the highlight glides from slot to slot, and a scan line uncovers the screen when it opens",
            "Dans les inventaires et les coffres, la surbrillance glisse d'une case à l'autre, et une ligne de balayage dévoile l'écran à son ouverture"
        );
        put("Loading hold", "Maintien du chargement");
        put(
            "Least seconds the loading animation keeps playing once the world is ready. It then goes on (3 seconds at most) until the game stops stuttering, flashes, and reveals the world (0 = off)",
            "Secondes minimum pendant lesquelles l'animation de chargement continue une fois le monde prêt. Elle continue ensuite (3 secondes au plus) tant que le jeu saccade, fait un flash, puis révèle le monde (0 = désactivé)"
        );
        put(
            "Turn OFF the modules' own safety limits (self-damage, kept items, server lock)",
            "Coupe les limites de sécurité propres aux modules (dégâts sur toi, objets gardés, verrou serveur)"
        );
        put("Safety limits are OFF. Click to turn them back on", "Les limites de sécurité sont COUPÉES. Clique pour les remettre");
        put("Leak Finder", "Détecteur de fuites");
        put(
            "Shows what the server still gives away about places it hides: hidden lights, sounds, opened chests, broken and placed blocks.",
            "Montre ce que le serveur laisse encore filer sur les endroits qu'il cache : lumières cachées, sons, coffres ouverts, blocs cassés et posés."
        );
        put("Hidden lights", "Lumières cachées");
        put(
            "Light the server sends from blocks it hides: a lit spot with no torch, lantern or glowstone you can see means a hidden one",
            "La lumière que le serveur envoie depuis des blocs qu'il cache : un endroit éclairé sans torche, lanterne ni pierre lumineuse visible en cache une"
        );
        put("Min light", "Lumière min");
        put(
            "Only hidden lights at least this bright (torch 14, lantern and glowstone 15, soul torch 10, redstone torch 7)",
            "Seulement les lumières cachées au moins aussi fortes (torche 14, lanterne et pierre lumineuse 15, torche des âmes 10, torche de redstone 7)"
        );
        put("Ignore lava pools", "Ignorer les lacs de lave");
        put(
            "A bright spot next to another one just as bright is taken for lava and skipped",
            "Un point lumineux à côté d'un autre tout aussi fort est pris pour de la lave et ignoré"
        );
        put("Nether and End lights", "Lumières du Nether et de l'End");
        put(
            "Also look for hidden lights in the Nether and the End, where many lights are natural",
            "Cherche aussi les lumières cachées dans le Nether et l'End, où beaucoup de lumières sont naturelles"
        );
        put("Sounds", "Sons");
        put(
            "Sounds the server sends from where they happen: chests, doors, pistons, anvils, placed blocks, players eating or swapping armour",
            "Les sons que le serveur envoie depuis l'endroit où ils ont lieu : coffres, portes, pistons, enclumes, blocs posés, joueurs qui mangent ou changent d'armure"
        );
        put("Mob sounds", "Sons des mobs");
        put(
            "Also mob sounds (many in one spot underground can be a mob farm)",
            "Aussi les sons des mobs (beaucoup au même endroit sous terre, c'est peut-être une ferme à mobs)"
        );
        put("Block events", "Événements de blocs");
        put(
            "Chests and shulker boxes opened, pistons moving, note blocks, bells and active spawners, with the real block named",
            "Coffres et boîtes de Shulker ouverts, pistons qui bougent, blocs musicaux, cloches et spawners actifs, avec le vrai bloc nommé"
        );
        put("Blocks broken", "Blocs cassés");
        put("Blocks other players break, with the real block named", "Les blocs que les autres joueurs cassent, avec le vrai bloc nommé");
        put("Blocks changed", "Blocs modifiés");
        put(
            "Blocks other players place or switch (doors, levers, lamps, redstone), as the server sends them",
            "Les blocs que les autres joueurs posent ou actionnent (portes, leviers, lampes, redstone), tels que le serveur les envoie"
        );
        put("Server-wide events", "Événements du serveur");
        put(
            "Wither spawns, end portals opening and dragon deaths anywhere on the server, at their coordinates",
            "Wither invoqués, portails de l'End ouverts et dragons tués n'importe où sur le serveur, à leurs coordonnées"
        );
        put("Ignore near you", "Ignorer près de toi");
        put(
            "Skip what happens within this many blocks of you (your own doing)",
            "Ignore ce qui se passe à moins de ce nombre de blocs de toi (ce que tu fais toi-même)"
        );
        put("Keep for", "Garder");
        put(
            "Seconds a sound or event mark stays (hidden lights stay while you are in the world)",
            "Secondes pendant lesquelles une marque de son ou d'événement reste (les lumières cachées restent tant que tu es dans le monde)"
        );
        put(
            "Show marks up to this far (blocks); server-wide events always show",
            "Affiche les marques jusqu'à cette distance (blocs) ; les événements du serveur s'affichent toujours"
        );
        put("Name what was heard or seen above each mark", "Nomme ce qui a été entendu ou vu au-dessus de chaque marque");
        put("Tell you when something new turns up", "Te prévient quand quelque chose de nouveau apparaît");
        put("Clear every mark", "Efface toutes les marques");
        put("Wither spawned", "Wither invoqué");
        put("Dragon killed", "Dragon tué");
        put("End portal opened", "Portail de l'End ouvert");
        put("%s broken", "%s : cassé");
        put("%s opened", "%s : ouvert");
        put("%s closed", "%s : fermé");
        put("%s moved", "%s : a bougé");
        put("%s played", "%s : a joué");
        put("%s rang", "%s : a sonné");
        put("%s spawning", "%s : fait apparaître");
        put("%s lit", "%s : allumé");
        put("%s went out", "%s : éteint");
        put("%s switched", "%s : actionné");
        put("%s placed", "%s : posé");
        put("%s revealed", "%s : révélé");
        put("anvil used", "enclume utilisée");
        put("grindstone used", "meule utilisée");
        put("smithing table used", "table de forgeron utilisée");
        put("potion brewed", "potion préparée");
        put("dispenser fired", "distributeur déclenché");
        put("crafter used", "fabricateur utilisé");
        put("composter filled", "composteur rempli");
        put("bone meal used", "poudre d'os utilisée");
        put("jukebox playing", "jukebox en marche");
        put("redstone clock", "horloge de redstone");
        put("eye of ender placed", "œil de l'Ender posé");
        put("copper worked", "cuivre travaillé");
        put("lantern, glowstone or lava?", "lanterne, pierre lumineuse ou lave ?");
        put("torch?", "torche ?");
        put("lit furnace?", "fourneau allumé ?");
        put("soul torch or lantern?", "torche ou lanterne des âmes ?");
        put("redstone torch?", "torche de redstone ?");
        put("Hidden light %d", "Lumière cachée %d");
        put("%s at %d %d %d", "%s en %d %d %d");
        put("%s (+%d more)", "%s (+%d autres)");
        put("Reveal Probe", "Sonde de révélation");
        put(
            "Learns how the server hides blocks: when it shows the real ones, whether it sends decoy ores, and remembers every valuable block it reveals.",
            "Apprend comment le serveur cache les blocs : quand il montre les vrais, s'il envoie de faux minerais, et retient chaque bloc précieux qu'il révèle."
        );
        put(
            "Keep every valuable block the server reveals (ores, storage, spawners), saved per server, and mark it when it is hidden again",
            "Garde chaque bloc précieux que le serveur révèle (minerais, rangements, spawners), enregistré par serveur, et le marque quand il est caché à nouveau"
        );
        put("Show all remembered", "Tout afficher");
        put(
            "Also mark remembered blocks the game shows right now, not only hidden or unloaded ones",
            "Marque aussi les blocs retenus que le jeu montre en ce moment, pas seulement ceux cachés ou non chargés"
        );
        put(
            "Mark remembered blocks up to this far from the camera (blocks), so Freecam shows them anywhere",
            "Marque les blocs retenus jusqu'à cette distance de la caméra (blocs), pour que la caméra libre les montre partout"
        );
        put("Spot decoy ores", "Repérer les faux minerais");
        put(
            "Watch loaded chunks for ores the world never makes (wrong height, far too many): a sign the server sends fake ones",
            "Surveille les chunks chargés à la recherche de minerais que le monde ne crée jamais (mauvaise hauteur, beaucoup trop) : signe que le serveur en envoie des faux"
        );
        put("Report", "Rapport");
        put(
            "Tell in chat how this server hides and reveals blocks, from what was seen so far",
            "Dit dans le chat comment ce serveur cache et révèle les blocs, d'après ce qui a été vu jusqu'ici"
        );
        put("Reset report", "Remettre le rapport à zéro");
        put("Start the report over", "Recommence le rapport");
        // V154
        put("Chunk Memory", "Mémoire des chunks");
        put(
            "Remembers every chest, shulker, spawner, ore and base marker from every chunk the server streams, saved per server, and marks them even after the chunk unloads.",
            "Retient chaque coffre, shulker, spawner, minerai et marqueur de base de chaque chunk que le serveur envoie, enregistré par serveur, et les marque même après le déchargement du chunk."
        );
        put(
            "Mark remembered blocks up to this far from the camera (blocks), so Freecam shows what you flew past",
            "Marque les blocs retenus jusqu'à cette distance de la caméra (blocs), pour que la caméra libre montre ce que tu as survolé"
        );
        put("Show loaded too", "Afficher aussi les chargés");
        put(
            "Also mark remembered blocks in chunks the game has loaded right now, not only the unloaded ones",
            "Marque aussi les blocs retenus dans les chunks chargés en ce moment, pas seulement ceux déchargés"
        );
        put("Storage only", "Rangements seulement");
        put(
            "Remember only block entities (chests, shulkers, spawners, furnaces...), not ores and mineral blocks",
            "Ne retenir que les blocs-entités (coffres, shulkers, spawners, fours...), pas les minerais ni les blocs de minerai"
        );
        put("Max marks", "Marques max");
        put("Most blocks marked at once, the nearest ones", "Nombre max de blocs marqués à la fois, les plus proches");
        put("Tell in chat how much is remembered on this server", "Dit dans le chat combien est retenu sur ce serveur");
        put("Clear the remembered blocks of this server", "Efface les blocs retenus de ce serveur");
        put("Reveal Ping", "Ping de révélation");
        put(
            "Prods the server to reveal anti-xray-hidden blocks (ores, obsidian) by sending a dig-start then an immediate abort, rate-limited. Reveal Probe / Chunk Memory mark what shows up.",
            "Pousse le serveur à révéler les blocs cachés par l'anti-xray (minerais, obsidienne) en envoyant un début de minage puis un arrêt immédiat, à débit limité. Sonde de révélation / Mémoire des chunks marquent ce qui apparaît."
        );
        put(
            "Only prod blocks within this distance of your eyes (the server ignores digs past about 6)",
            "Ne sonder que les blocs à cette distance de tes yeux (le serveur ignore les minages au-delà d'environ 6)"
        );
        put("Probes per second", "Sondes par seconde");
        put(
            "How many dig-start/abort pairs to send each second. Keep it low: this is visible to anti-cheat",
            "Combien de paires début/arrêt de minage envoyer par seconde. Garde-le bas : c'est visible par l'anti-triche"
        );
        put("Sweep nearby", "Balayer autour");
        put(
            "Also prod exposed stone around you, not only the block your crosshair is on (more reveals, more visible)",
            "Sonde aussi la pierre exposée autour de toi, pas seulement le bloc visé (plus de révélations, plus visible)"
        );
        put("Re-probe delay", "Délai avant re-sondage");
        put("Seconds before the same block may be prodded again", "Secondes avant qu'un même bloc puisse être re-sondé");
        // V156
        put("Stasis Chamber", "Chambre de stase");
        put(
            "Remembers your pearl stasis chambers per server, marks them, and releases the nearest one with a click.",
            "Retient tes chambres de stase à perle par serveur, les marque, et libère la plus proche d'un clic."
        );
        put("Mark chambers up to this far from the camera (blocks)", "Marque les chambres jusqu'à cette distance de la caméra (blocs)");
        put("Add here", "Ajouter ici");
        put("Save the block your crosshair is on as a stasis chamber", "Enregistre le bloc visé comme chambre de stase");
        put("Release nearest", "Libérer la plus proche");
        put("Open the nearest saved chamber's trapdoor in reach to drop its pearl", "Ouvre la trappe de la chambre la plus proche à portée pour lâcher sa perle");
        put("Clear the saved chambers of this server", "Efface les chambres enregistrées de ce serveur");
        put("Bedrock Breaker", "Casseur de bedrock");
        put(
            "Breaks the bedrock you aim at with the piston method (needs a piston, a redstone block and a pickaxe). Version- and server-dependent.",
            "Casse la bedrock visée avec la méthode du piston (nécessite un piston, un bloc de redstone et une pioche). Dépend de la version et du serveur."
        );
        put("Ticks between placing, powering and mining", "Ticks entre poser, alimenter et miner");
        put("Allow sticky", "Autoriser collant");
        put("Use a sticky piston if that is what you have", "Utilise un piston collant si c'est ce que tu as");
        put("Dupe", "Dupe");
        put(
            "Rapid shift-clicks the hovered container slot to exploit a desyncing server (experimental; most servers are patched).",
            "Shift-clique rapidement le slot survolé d'un conteneur pour exploiter un serveur désynchronisé (expérimental ; la plupart des serveurs sont corrigés)."
        );
        put("Clicks per tick", "Clics par tick");
        put("How many shift-clicks to send each tick on the hovered slot", "Combien de shift-clics envoyer par tick sur le slot survolé");
        put("Only run on a server whose address contains this (Safeguards). Leave as is if unsure", "N'agir que sur un serveur dont l'adresse contient ceci (Sécurités). Laisse tel quel en cas de doute");
        put("Only while holding the key", "Seulement en tenant la touche");
        put("Only click while this module's keybind is held", "Ne clique que tant que la touche de ce module est tenue");
        put("Clear the remembered blocks of this server", "Efface les blocs retenus de ce serveur");
        put(
            "Reveals seen: %d (%d around blocks you broke or placed, %d from coming closer)",
            "Révélations vues : %d (%d autour de blocs que tu as cassés ou posés, %d en t'approchant)"
        );
        put(
            "Coming closer: blocks showed at about %d blocks, up to %d; %d%% were in your line of sight",
            "En t'approchant : les blocs sont apparus à environ %d blocs, jusqu'à %d ; %d%% étaient dans ton champ de vision"
        );
        put(
            "It reveals what you can see: blocks show once you have a clear line of sight, up to about %d blocks.",
            "Il révèle ce que tu peux voir : les blocs apparaissent dès que tu as une ligne de vue dégagée, jusqu'à environ %d blocs."
        );
        put(
            "It reveals everything within about %d blocks, seen or not: passing that close to a spot is enough.",
            "Il révèle tout à environ %d blocs, vu ou non : passer aussi près d'un endroit suffit."
        );
        put("It only reveals the blocks around the ones you break or place.", "Il ne révèle que les blocs autour de ceux que tu casses ou poses.");
        put(
            "Nothing revealed yet: go underground near hidden blocks (or mine a little) with this module on, then ask again.",
            "Rien de révélé pour l'instant : va sous terre près de blocs cachés (ou mine un peu) avec ce module activé, puis redemande."
        );
        put("%d%% of revealed blocks touched air", "%d%% des blocs révélés touchaient l'air");
        put(
            "Decoy ores: %d ores where the world never makes them (%s) and %d sections packed with ores. Only trust ores that touch air or were revealed.",
            "Faux minerais : %d minerais là où le monde n'en crée jamais (%s) et %d sections bourrées de minerais. Ne fais confiance qu'aux minerais qui touchent l'air ou qui ont été révélés."
        );
        put(
            "No decoy ores in %d sections with ores: hidden blocks come as plain stone.",
            "Aucun faux minerai dans %d sections avec des minerais : les blocs cachés arrivent en simple pierre."
        );
        put("%d decoy ores turned into stone when the server revealed them.", "%d faux minerais sont devenus de la pierre quand le serveur les a révélés.");
        put(
            "%d remembered blocks were hidden again after their chunk reloaded (still marked from memory).",
            "%d blocs retenus ont été cachés à nouveau après le rechargement de leur chunk (toujours marqués de mémoire)."
        );
        put("Remembered: %d valuable blocks on this server.", "Retenus : %d blocs précieux sur ce serveur.");
        put("Snapshots", "Captures");
        put(
            "Save the blocks around each stash, so you can look at it later from anywhere with Freecam (middle click in the list)",
            "Enregistre les blocs autour de chaque stash, pour le regarder plus tard de n'importe où avec la caméra libre (clic molette dans la liste)"
        );
        put("Snapshot margin", "Marge de capture");
        put("Blocks saved around the storage on each side", "Blocs enregistrés autour du stockage, de chaque côté");
        put("Hide natural blocks", "Cacher les blocs naturels");
        put(
            "Leave stone, dirt, deepslate, water and the like out of the snapshot view, so the build and its storage show",
            "Laisse la pierre, la terre, l'ardoise des abîmes, l'eau et compagnie hors de la capture, pour que la construction et son stockage se voient"
        );
        put("Snapshot opacity", "Opacité de la capture");
        put("How solid the saved blocks look", "À quel point les blocs enregistrés paraissent pleins");
        put("snapshot", "capture");
        put("L: copy   M: view in Freecam   R: forget", "G : copier   M : voir en caméra libre   D : oublier");
        put("Seed World", "Monde de la seed");
        put(
            "Shows ores and structures anywhere from a singleplayer world made with the server's seed, even where the server hides them.",
            "Montre les minerais et les structures n'importe où grâce à un monde solo créé avec la seed du serveur, même là où le serveur les cache."
        );
        put("Seed world", "Monde de la seed");
        put(
            "Folder name of a singleplayer world made with this server's seed, in your saves folder (or a full path)",
            "Nom du dossier d'un monde solo créé avec la seed de ce serveur, dans ton dossier saves (ou un chemin complet)"
        );
        put("Blocks to show", "Blocs à montrer");
        put(
            "Blocks to mark where the seed world has them (click to edit): ores, spawners, budding amethyst...",
            "Blocs à marquer là où le monde de la seed en a (clique pour modifier) : minerais, spawners, améthyste bourgeonnante..."
        );
        put("Block range", "Portée des blocs");
        put("Mark blocks up to this far from the camera (blocks)", "Marque les blocs jusqu'à cette distance de la caméra (blocs)");
        put("Most blocks marked at once, nearest first", "Nombre maximum de blocs marqués en même temps, les plus proches d'abord");
        put("Hide mined", "Cacher les minés");
        put(
            "Skip blocks the loaded world shows as air: someone already dug them out",
            "Ignore les blocs que le monde chargé montre comme de l'air : quelqu'un les a déjà minés"
        );
        put("Structures", "Structures");
        put(
            "Mark trial chambers, ancient cities, strongholds and the other structures, with their names",
            "Marque les chambres des épreuves, les cités antiques, les forts et les autres structures, avec leur nom"
        );
        put("Structure range", "Portée des structures");
        put("Mark structures up to this far from the camera (blocks)", "Marque les structures jusqu'à cette distance de la caméra (blocs)");
        put("Small structures", "Petites structures");
        put(
            "Also mineshafts, ruined portals, shipwrecks, ocean ruins and buried treasure (there are many)",
            "Aussi les mines abandonnées, portails en ruine, épaves, ruines sous-marines et trésors enfouis (il y en a beaucoup)"
        );
        put("Name each structure and how far it is", "Nomme chaque structure et sa distance");
        put("Check seed", "Vérifier la seed");
        put(
            "Compare the loaded world with the seed world and tell how well the ground matches",
            "Compare le monde chargé avec le monde de la seed et dit à quel point le sol correspond"
        );
        put("Reload seed world", "Recharger le monde de la seed");
        put("Read the seed world again, after you generated more of it", "Relit le monde de la seed, après en avoir généré davantage");
        put(
            "Set Seed world to the folder name of your seed world first",
            "Mets d'abord dans Monde de la seed le nom du dossier de ton monde de la seed"
        );
        put("Seed world not found: %s", "Monde de la seed introuvable : %s");
        put("Turn Seed World on first", "Active d'abord Monde de la seed");
        put("Comparing %d chunks with the seed world...", "Comparaison de %d chunks avec le monde de la seed...");
        put(
            "Nothing to compare: the seed world has none of the loaded chunks. Open it and fly over this area first.",
            "Rien à comparer : le monde de la seed n'a aucun des chunks chargés. Ouvre-le et survole d'abord cette zone."
        );
        put(
            "%d%% of %d ground columns match the seed world (%d chunks compared).",
            "%d%% des %d colonnes de sol correspondent au monde de la seed (%d chunks comparés)."
        );
        put(
            "%d loaded chunks are not in the seed world yet: open it and fly over this area to add them.",
            "%d chunks chargés ne sont pas encore dans le monde de la seed : ouvre-le et survole cette zone pour les ajouter."
        );
        put("It matches: what Seed World shows here is the real layout.", "Ça correspond : ce que montre Monde de la seed ici est la vraie disposition.");
        put(
            "It partly matches: the ground was changed a lot here, or part of the world was made by another version.",
            "Ça correspond en partie : le sol a beaucoup été modifié ici, ou une partie du monde a été faite par une autre version."
        );
        put(
            "It does not match: wrong world, another seed, or another Minecraft version.",
            "Ça ne correspond pas : mauvais monde, autre seed ou autre version de Minecraft."
        );
        put("no world", "aucun monde");
        put("Seed Predictor", "Prédiction de seed");
        put("Type the server's world seed and the blocks you want: it works out where the seed puts them, even where the server hides them.", "Entre la seed du monde du serveur et les blocs voulus : il calcule où la seed les place, même là où le serveur les cache.");
        put("Click and type the server's world seed (the number, or the text it came from), or use /predictseed <seed> in chat. Empty in singleplayer: that world's seed", "Clique et écris la seed du monde du serveur (le nombre, ou le texte d'où elle vient), ou utilise /predictseed <seed> dans le chat. Vide en solo : la seed de ce monde");
        put("click to type", "clique pour écrire");
        put("[click here to type it]", "[clique ici pour l'écrire]");
        put("Type the server's world seed in Seed, or in chat with /predictseed <seed>", "Entre la seed du monde du serveur dans Seed, ou dans le chat avec /predictseed <seed>");
        put("Seed is %s. To change it: /predictseed <seed>", "La seed est %s. Pour la changer : /predictseed <seed>");
        put("not set", "pas définie");
        put("Seed set to %s", "Seed définie : %s");
        put("Seed set to %s (number %s)", "Seed définie : %s (nombre %s)");
        put("Blocks to find", "Blocs à trouver");
        put("What to predict (click to edit): only the blocks picked here are shown. Deep ores are the deepslate kind (Deepslate Diamond Ore), a block of its own", "Ce qu'il faut prédire (clique pour modifier) : seuls les blocs choisis ici sont montrés. Les minerais profonds sont la version en ardoise des abîmes (Minerai de diamant des abîmes), un bloc à part");
        put("Predict blocks up to this far from the camera (blocks)", "Prédit les blocs jusqu'à cette distance de la caméra (blocs)");
        put("Simulate caves", "Simuler les grottes");
        put("Rebuild the seed's caves, water, lava and bedrock, so ores the game could not have placed there are left out and the next veins stay exact (more CPU)", "Reconstruit les grottes, l'eau, la lave et la bedrock de la seed, pour écarter les minerais que le jeu n'a pas pu placer là et garder les filons suivants exacts (plus de CPU)");
        put("Skip blocks the loaded world shows as air: dug out already, or a cave the prediction missed", "Ignore les blocs que le monde chargé montre en air : déjà minés, ou une grotte que la prédiction a ratée");
        put("Name the nearest veins and how far they are", "Nomme les filons les plus proches et leur distance");
        put("Tell whether this is the server's seed: compares the biomes around you, and the seed hash the server sent", "Dit si c'est bien la seed du serveur : compare les biomes autour de toi, et l'empreinte de seed envoyée par le serveur");
        put("Nearest in chat", "Les plus proches dans le chat");
        put("Write where the 5 nearest veins are in chat", "Écrit dans le chat où sont les 5 filons les plus proches");
        put("loading", "chargement");
        put("no seed", "pas de seed");
        put("error", "erreur");
        put("This dimension has no ores the seed can predict", "Cette dimension n'a pas de minerais que la seed peut prédire");
        put("Could not start: %s", "Impossible de démarrer : %s");
        put("%s is not made by any ore here, so the seed cannot place it (ores, gravel, tuff... and with Simulate caves the big iron and copper veins)", "%s n'est fait par aucun minerai ici, la seed ne peut donc pas le placer (minerais, gravier, tuf... et avec Simuler les grottes les grands filons de fer et de cuivre)");
        put("Nothing predicted near you yet", "Rien de prédit près de toi pour l'instant");
        put("Turn Seed Predictor on first", "Active d'abord Prédiction de seed");
        put("%s x%d at %d %d %d (%d m)", "%s x%d en %d %d %d (%d m)");
        put("Still loading the seed, try again in a few seconds", "La seed charge encore, réessaie dans quelques secondes");
        put("No loaded chunks to compare yet", "Pas encore de chunks chargés à comparer");
        put("The seed matches: %d%% of the biomes around you are the seed's.", "La seed correspond : %d%% des biomes autour de toi sont ceux de la seed.");
        put("It partly matches (%d%% of the biomes): the seed is likely right but the server changed its world generation, or this part was made by another Minecraft version.", "Ça correspond en partie (%d%% des biomes) : la seed est sûrement la bonne mais le serveur a changé sa génération du monde, ou cette partie a été faite par une autre version de Minecraft.");
        put("The seed does not match (%d%% of the biomes): wrong seed, or the server makes its world another way.", "La seed ne correspond pas (%d%% des biomes) : mauvaise seed, ou le serveur génère son monde autrement.");
        put("The seed hash the server sent matches too.", "L'empreinte de seed envoyée par le serveur correspond aussi.");
        put("The seed hash the server sent is different (many servers hide it, so the biomes are what counts).", "L'empreinte de seed envoyée par le serveur est différente (beaucoup de serveurs la cachent, ce sont donc les biomes qui comptent).");
        put("Seed Diff", "Diff de seed");
        put(
            "Compares the loaded world with the seed world: every block world generation did not make was placed, dug or mined by a player.",
            "Compare le monde chargé avec le monde de la seed : chaque bloc que la génération n'a pas créé a été posé, creusé ou miné par un joueur."
        );
        put(
            "Mark chunks that score at least this much: each placed block counts 1, each mined ore 3, each dug block 0.25",
            "Marque les chunks qui ont au moins ce score : chaque bloc posé compte 1, chaque minerai miné 3, chaque bloc creusé 0,25"
        );
        put("Dug out", "Creusé");
        put(
            "Count natural ground that is now air (tunnels, rooms, mining) and structure blocks taken away",
            "Compte le sol naturel devenu de l'air (tunnels, salles, minage) et les blocs de structures retirés"
        );
        put("Show blocks", "Montrer les blocs");
        put(
            "Outline each changed block near the camera: placed (green), dug out (orange), mined ore (cyan)",
            "Entoure chaque bloc modifié près de la caméra : posé (vert), creusé (orange), minerai miné (cyan)"
        );
        put("Show found chunks up to this far from the camera (blocks)", "Affiche les chunks trouvés jusqu'à cette distance de la caméra (blocs)");
        put("Show the counts above each found chunk", "Affiche les nombres au-dessus de chaque chunk trouvé");
        put(
            "Tell in chat what was compared so far: chunks, chunks missing from the seed world, sections the server hid",
            "Dit dans le chat ce qui a été comparé jusqu'ici : chunks, chunks absents du monde de la seed, sections cachées par le serveur"
        );
        put(
            "Set the seed world in Seed World first (Seed Diff uses the same one)",
            "Choisis d'abord le monde de la seed dans Monde de la seed (Diff de seed utilise le même)"
        );
        put("Player-made at %d %d: %d placed, %d dug, %d ores mined", "Fait par un joueur en %d %d : %d posés, %d creusés, %d minerais minés");
        put("Player-made %d", "Fait par un joueur %d");
        put("Player-made %d: %d placed, %d dug, %d mined", "Fait par un joueur %d : %d posés, %d creusés, %d minés");
        put(
            "Compared %d chunks; %d are not in the seed world and %d are not fully generated there; %d sections looked hidden by the server (not counted). %d player-made chunks found.",
            "%d chunks comparés ; %d ne sont pas dans le monde de la seed et %d n'y sont pas entièrement générés ; %d sections semblaient cachées par le serveur (non comptées). %d chunks faits par des joueurs trouvés."
        );
        put("Auction Flipper", "Achat-revente HDV");
        put(
            "Finds auction listings cheaper than a buy order pays, buys them and delivers them to the order.",
            "Trouve les offres de l'HDV moins chères que ce que paie une commande, les achète et les livre à la commande."
        );
        put(
            "Scan only lists the deals in chat. Buy and sell buys them and delivers them to the order",
            "Scan seul liste les affaires dans le chat. Achat et vente les achète et les livre à la commande"
        );
        put("Scan only", "Scan seul");
        put("Buy and sell", "Achat et vente");
        put("Items to flip", "Objets à revendre");
        put(
            "Item ids to check, comma separated (e.g. diamond,netherite_ingot,elytra)",
            "Ids d'objets à vérifier, séparés par des virgules (ex. diamond,netherite_ingot,elytra)"
        );
        put("Min profit", "Profit min");
        put("Smallest profit a flip must make (e.g. 2K)", "Profit minimum d'une revente (ex. 2K)");
        put("Min margin", "Marge min");
        put("Smallest profit a flip must make, in % of what it costs", "Profit minimum d'une revente, en % de ce qu'elle coûte");
        put("Max margin", "Marge max");
        put("Skip deals that look too good, in %: usually a misread price or a trap", "Ignore les affaires trop belles, en % : souvent un prix mal lu ou un piège");
        put("Max price", "Prix max");
        put("Never pay more than this for one listing", "Ne jamais payer plus que ça pour une offre");
        put("Budget", "Budget");
        put(
            "Stop buying after spending this much (counts again from 0 each time it is switched on)",
            "Arrête d'acheter après avoir dépensé autant (repart de 0 à chaque activation)"
        );
        put("Order fee", "Frais de commande");
        put("Cut the server takes from order payments, in %", "Part que prend le serveur sur les paiements de commande, en %");
        put("Auction pages", "Pages de l'HDV");
        put("Auction pages to read per item", "Pages de l'HDV à lire par objet");
        put("Ticks between clicks and commands (raise it if the server kicks you)", "Ticks entre les clics et les commandes (augmente-le si le serveur t'expulse)");
        put("Cycle delay", "Délai entre objets");
        put("Seconds to wait before checking the next item", "Secondes d'attente avant de vérifier l'objet suivant");
        put("Price word", "Mot du prix");
        put("Word on the auction lore line that has the price", "Mot sur la ligne de description de l'offre qui porte le prix");
        put("Order price word", "Mot du prix de commande");
        put("Word on the order lore line that has the price per item", "Mot sur la ligne de la commande qui porte le prix à l'unité");
        put("Text on the menus' confirm button", "Texte du bouton de confirmation des menus");
        put("Next page button", "Bouton page suivante");
        put("Text on the auction menu's next page button", "Texte du bouton page suivante du menu de l'HDV");
        put("Save menus", "Enregistrer les menus");
        put(
            "Write every menu it reads to config/zenclient/flipper/menus.txt (send it over if prices are misread)",
            "Écrit chaque menu lu dans config/zenclient/flipper/menus.txt (envoie-le si les prix sont mal lus)"
        );
        put("Show what it bought, sold and still holds", "Montre ce qu'il a acheté, vendu et garde encore");
        put("Set a Budget first (e.g. 500K)", "Règle d'abord un Budget (ex. 500K)");
        put(
            "You still hold %d items it bought; switch it back on to deliver them, or Report for the list",
            "Tu as encore %d objets qu'il a achetés ; réactive-le pour les livrer, ou Rapport pour la liste"
        );
        put("scan", "scan");
        put("Add item ids to Items to flip", "Ajoute des ids d'objets dans Objets à revendre");
        put("%s: no buy orders", "%s : aucune commande");
        put(
            "The confirm menu shows a different item or price, so the purchase was cancelled",
            "Le menu de confirmation montre un autre objet ou un autre prix, l'achat est annulé"
        );
        put(
            "No button matching \"%s\" in the confirm menu, so the purchase was cancelled",
            "Aucun bouton « %s » dans le menu de confirmation, l'achat est annulé"
        );
        put("Bought %d %s for %s (about %s profit once delivered)", "Acheté %d %s pour %s (environ %s de profit une fois livré)");
        put("The purchase did not go through (sold already, or not enough money)", "L'achat n'est pas passé (déjà vendu, ou pas assez d'argent)");
        put(
            "Holding %d %s: no order pays at least what they cost (%s each)",
            "%d %s gardés : aucune commande ne paie au moins leur prix d'achat (%s l'unité)"
        );
        put("The order did not open a delivery menu", "La commande n'a pas ouvert de menu de livraison");
        put("The order took none of the %s", "La commande n'a pris aucun %s");
        put("Delivered %d %s for %s (%s profit)", "Livré %d %s pour %s (%s de profit)");
        put("%s did not open a menu", "%s n'a pas ouvert de menu");
        put("%s: no auction listings an order would take", "%s : aucune offre de l'HDV qu'une commande prendrait");
        put(
            "%s: best order %s each (%s left), cheapest listing %s each",
            "%s : meilleure commande %s l'unité (%s restants), offre la moins chère %s l'unité"
        );
        put("no deals", "aucune affaire");
        put("%d for %s → %s profit (%d%%)", "%d pour %s → %s de profit (%d%%)");
        put("(price word not found, would not buy)", "(mot du prix introuvable, n'achèterait pas)");
        put("and %d more", "et %d de plus");
        put("%d flips, %s earned, %s profit, %s spent since switched on", "%d reventes, %s gagnés, %s de profit, %s dépensés depuis l'activation");
        put("Holding %d %s, cost %s", "%d %s gardés, coût %s");
        put(
            "Flips auction items: fills buy orders with cheaper listings, or snipes listings well under the rest and relists them.",
            "Revend des objets de l'HDV : remplit les commandes avec des offres moins chères, ou achète les offres bien sous les autres et les remet en vente."
        );
        put(
            "Scan only lists deals in chat. Fill orders buys listings cheaper than a buy order pays and delivers them. Snipe and relist buys the cheapest listing when it is well under the next one and sells it again just under that",
            "Scan seul liste les affaires dans le chat. Remplir les commandes achète les offres moins chères que ce que paie une commande et les livre. Sniper et revendre achète l'offre la moins chère quand elle est bien sous la suivante et la remet en vente juste en dessous"
        );
        put("Fill orders", "Remplir les commandes");
        put("Snipe and relist", "Sniper et revendre");
        put("Undercut", "Sous-cotation");
        put("Snipe and relist: how far under the next cheapest listing it relists, in %", "Sniper et revendre : de combien il remet en vente sous l'offre suivante la moins chère, en %");
        put("Max listings", "Offres max");
        put(
            "Snipe and relist: stop sniping while this many of its items are still on the auction",
            "Sniper et revendre : arrête de sniper tant qu'autant de ses objets sont encore en vente"
        );
        put("Auction fee", "Frais de l'HDV");
        put("Cut the server takes when an auction listing sells, in %", "Part que prend le serveur quand une offre de l'HDV est vendue, en %");
        put("Bought %d %s for %s (about %s profit once resold)", "Acheté %d %s pour %s (environ %s de profit une fois revendu)");
        put("Can't tell the %s it bought from yours, so it won't relist them", "Impossible de distinguer les %s achetés des tiens, ils ne seront pas remis en vente");
        put(
            "Holding %d %s: the auction now sells them under what they cost (%s each)",
            "%d %s gardés : l'HDV les vend maintenant sous leur prix d'achat (%s l'unité)"
        );
        put("Could not get the %s into your hand to sell it", "Impossible de mettre les %s en main pour les vendre");
        put("Listed %d %s for %s (bought for %s)", "Mis en vente %d %s pour %s (acheté %s)");
        put(
            "The listing did not go through (listing limit reached, or the server uses another command)",
            "La mise en vente n'est pas passée (limite d'offres atteinte, ou le serveur utilise une autre commande)"
        );
        put("Sold %d %s for %s (%s profit)", "Vendu %d %s pour %s (%s de profit)");
        put("%d of your auction listings expired: take them back in /ah, Your Items", "%d de tes offres de l'HDV ont expiré : récupère-les dans /ah, Your Items");
        put("%s: under 3 listings to compare, no snipe", "%s : moins de 3 offres à comparer, pas de snipe");
        put(
            "%s snipe: %d for %s, next cheapest %s each, relist for %s → %s profit (%d%%)",
            "%s snipe : %d pour %s, suivante la moins chère %s l'unité, revente à %s → %s de profit (%d%%)"
        );
        put(
            "The auction isn't sorted by Lowest Price, so sniping is paused: set the Filter in /ah to Lowest Price",
            "L'HDV n'est pas trié par prix le plus bas, donc le snipe est en pause : mets le Filtre de /ah sur Lowest Price"
        );
        put("On the auction: %d %s for %s (cost %s)", "En vente : %d %s pour %s (coût %s)");
        put(
            "Scan only lists deals in chat. Fill orders buys listings cheaper than a buy order pays and delivers them. Snipe and relist buys the cheapest listing when it is well under the next one and sells it again just under that. Buy and sell does both",
            "Scan seul liste les affaires dans le chat. Remplir les commandes achète les offres moins chères que ce que paie une commande et les livre. Sniper et revendre achète l'offre la moins chère quand elle est bien sous la suivante et la remet en vente juste en dessous. Achat et vente fait les deux"
        );
        put("Fill orders only", "Remplir les commandes seulement");
        put("Companion", "Compagnon");
        put(
            "Runs a dashboard window next to the game: Auction Flipper live, every module and setting, and a map of stashes, Seed Diff finds and waypoints.",
            "Ouvre une fenêtre de tableau de bord à côté du jeu : l'Achat-revente HDV en direct, tous les modules et réglages, et une carte des stashs, des trouvailles du Diff de seed et des points de passage."
        );
        put("Port", "Port");
        put(
            "Local port the companion window connects to (it tries the next ones if this one is taken)",
            "Port local auquel la fenêtre compagnon se connecte (il essaie les suivants si celui-ci est pris)"
        );
        put("Allow control", "Autoriser le contrôle");
        put(
            "Let the window switch modules and change settings (off: it only shows things)",
            "Laisse la fenêtre activer des modules et changer les réglages (désactivé : elle ne fait qu'afficher)"
        );
        put("Open window", "Ouvrir la fenêtre");
        put("Open the companion window next to the game", "Ouvre la fenêtre compagnon à côté du jeu");
        put("Couldn't start the companion server: %s", "Impossible de démarrer le serveur compagnon : %s");
        put("Allow control is off in the Companion module", "Autoriser le contrôle est désactivé dans le module Compagnon");
        put("Switch the Companion off in the game, not from its own window", "Désactive le Compagnon dans le jeu, pas depuis sa propre fenêtre");
        put("Singleplayer", "Solo");
        put("Find deals in", "Chercher les affaires dans");
        put(
            "Recent listings watches the newest auction listings of every item and only looks closer at ones that seem cheap (fast). Items to flip checks the items in that list one by one",
            "Offres récentes surveille les dernières offres de l'HDV pour tous les objets et ne regarde de plus près que celles qui semblent pas chères (rapide). Objets à revendre vérifie les objets de cette liste un par un"
        );
        put("Recent listings", "Offres récentes");
        put("%s: %d listed for %s, about %s under the others; checking", "%s : %d en vente pour %s, environ %s sous les autres ; vérification");
        put(
            "Can't tell or change which auction Filter is on: set it to %s by hand in /ah",
            "Impossible de savoir ou de changer le Filtre de l'HDV : mets-le sur %s à la main dans /ah"
        );
        put("%d %s it bought are no longer in your inventory, so it stops counting them", "%d %s qu'il a achetés ne sont plus dans ton inventaire, il arrête de les compter");
        put(
            "The %s it bought stacked together with yours, so it can't tell how many to relist; split them off by hand",
            "Les %s qu'il a achetés se sont empilés avec les tiens, il ne sait pas combien remettre en vente ; sépare-les à la main"
        );
        put("(above the cheapest ones, which are under what it paid)", "(au-dessus des moins chères, qui sont sous son prix d'achat)");
        put(
            "The listing did not go through and the server said nothing (it retries next round)",
            "La mise en vente n'est pas passée et le serveur n'a rien dit (nouvel essai au prochain tour)"
        );
        put(
            "The listing did not go through, the server said: %s (it retries next round)",
            "La mise en vente n'est pas passée, le serveur a dit : %s (nouvel essai au prochain tour)"
        );
        put("Snipe and relist only", "Sniper et revendre seulement");
        put("Price memory", "Mémoire des prix");
        put(
            "How long the prices it has seen count, in hours. They are saved, so it starts with them next time",
            "Combien de temps comptent les prix qu'il a vus, en heures. Ils sont enregistrés, il repart donc avec la prochaine fois"
        );
        put("Remembers prices of %d items from earlier", "Se souvient des prix de %d objets d'avant");
        put("Start-up intro", "Intro au démarrage");
        put(
            "A short warp-tunnel intro with ZenClient's start-up report before the title screen first shows (click to skip)",
            "Une courte intro en tunnel avec le rapport de démarrage de ZenClient avant le premier écran titre (clic pour passer)"
        );
        put("%d modules loaded", "%d modules chargés");
        put("%d switched on", "%d activés");
        put("Theme: %s", "Thème : %s");
        put("Companion on port %s", "Compagnon sur le port %s");
        put("Settings loaded", "Réglages chargés");
        put("Click to skip", "Clic pour passer");
        put("Menu style", "Style du menu");
        put(
            "Which menu Right Shift opens: the classic one, or the Library (module cards and a settings panel, like the Companion window). Tab switches between them",
            "Le menu qu'ouvre Maj droite : le classique, ou la Bibliothèque (cartes de modules et panneau de réglages, comme la fenêtre Compagnon). Tab passe de l'un à l'autre"
        );
        put("Classic", "Classique");
        put("Library", "Bibliothèque");
        put("LIBRARY", "BIBLIOTHÈQUE");
        put("CLIENT", "CLIENT");
        put("CATEGORIES", "CATÉGORIES");
        put("All modules", "Tous les modules");
        put("Enabled", "Activés");
        put("Favorites", "Favoris");
        put("All", "Tous");
        put("Modules", "Modules");
        put("MODULE LIBRARY", "BIBLIOTHÈQUE DE MODULES");
        put("%d modules · %d enabled", "%d modules · %d activés");
        put("%d found", "%d trouvés");
        put("Type to search modules or settings", "Tape pour chercher un module ou un réglage");
        put("No favorites yet: click a card's star to add it here", "Pas encore de favoris : clique sur l'étoile d'une carte pour l'ajouter ici");
        put("No module matches", "Aucun module ne correspond");
        put("No settings", "Aucun réglage");
        put("1 setting", "1 réglage");
        put("%d settings", "%d réglages");
        put("Classic menu", "Menu classique");
        put("Open the classic menu (Tab)", "Ouvrir le menu classique (Tab)");
        put("In the menus", "Dans les menus");
        put("Not in a world", "Pas dans un monde");
        put("Client active", "Client actif");
        put("%d modules enabled", "%d modules activés");
        put("Click: settings · middle click: keybind", "Clic : réglages · clic molette : touche");
        put("Press a key to bind it, Escape clears", "Appuie sur une touche pour l'assigner, Échap l'efface");
        put("Click, then press a key. Escape clears it", "Clique, puis appuie sur une touche. Échap l'efface");
        put("right click resets", "clic droit pour réinitialiser");
        put("Run", "Lancer");
        put("Fly", "Vol");
        put(
            "Fly outside creative. Servers that don't allow flight kick you after a few seconds in the air and anticheats flag it; the fall still counts when you land.",
            "Vole hors du mode créatif. Les serveurs qui n'autorisent pas le vol t'expulsent après quelques secondes en l'air et les anticheats le repèrent ; la chute compte quand même à l'atterrissage."
        );
        put(
            "Creative uses the game's own creative flight; Velocity moves you at a fixed speed and stops as soon as you let go",
            "Créatif utilise le vol créatif du jeu ; Vitesse fixe te déplace à vitesse constante et s'arrête dès que tu lâches les touches"
        );
        put("Creative", "Créatif");
        put("Velocity", "Vitesse fixe");
        put("Horizontal speed in blocks per second (creative flight is about 11)", "Vitesse horizontale en blocs par seconde (le vol créatif fait environ 11)");
        put("Vertical speed", "Vitesse verticale");
        put("Velocity mode: blocks per second up (jump) and down (sneak)", "Mode Vitesse fixe : blocs par seconde vers le haut (saut) et vers le bas (accroupi)");
        put(
            "Servers that don't allow flight kick you after a few seconds in the air, and anticheats flag flying",
            "Les serveurs qui n'autorisent pas le vol t'expulsent après quelques secondes en l'air, et les anticheats repèrent le vol"
        );
        put("Sound Detector", "Détecteur de sons");
        put(
            "Everything you can hear, shown where it came from: a radar, a list with arrows and distances, and pings in the world, naming the player or mob that made it.",
            "Tout ce que tu entends, montré d'où ça vient : un radar, une liste avec flèches et distances, et des repères dans le monde, avec le joueur ou le mob qui l'a fait."
        );
        put("What players do: eating, armour, hits, bows, pearls, totems", "Ce que font les joueurs : manger, armure, coups, arcs, perles, totems");
        put("Footsteps", "Bruits de pas");
        put(
            "Steps of players and mobs: busy, but shows who is walking up to you (sneaking makes none)",
            "Les pas des joueurs et des mobs : ça fait du monde, mais ça montre qui s'approche (accroupi, il n'y en a pas)"
        );
        put("Zombies, skeletons, creepers hissing and the like", "Zombies, squelettes, creepers qui sifflent et compagnie");
        put("Animals and items", "Animaux et objets");
        put(
            "Animals, plus thrown items and arrows, which the game files with them",
            "Les animaux, plus les objets lancés et les flèches, que le jeu range avec eux"
        );
        put(
            "Doors, chests, pistons, blocks broken and placed, note blocks, jukeboxes",
            "Portes, coffres, pistons, blocs cassés et posés, blocs musicaux, jukebox"
        );
        put("A round map with a dot for each sound, turned with your view", "Une carte ronde avec un point par son, tournée avec ta vue");
        put("List", "Liste");
        put(
            "The last sounds, each with an arrow to where it came from and how far",
            "Les derniers sons, chacun avec une flèche vers d'où il vient et à quelle distance"
        );
        put("Name each sound in the world where it happened", "Nomme chaque son dans le monde là où il a eu lieu");
        put("Show for", "Afficher pendant");
        put("Seconds a sound stays shown", "Secondes pendant lesquelles un son reste affiché");
        put("Radar range", "Portée du radar");
        put(
            "Blocks from the radar's centre to its edge (farther sounds sit on the edge)",
            "Blocs du centre du radar à son bord (les sons plus loin restent sur le bord)"
        );
        put("Radar size", "Taille du radar");
        put("Diameter of the radar on screen", "Diamètre du radar à l'écran");
        put("List lines", "Lignes de la liste");
        put("How many sounds the list shows", "Combien de sons la liste affiche");
        put("Skip sounds within this many blocks of you (your own)", "Ignore les sons à moins de ce nombre de blocs de toi (les tiens)");
        put("Where the radar and the list sit on the screen", "Où le radar et la liste se placent à l'écran");
        put("Listening…", "À l'écoute…");
        put("Structure Detector", "Détecteur de structures");
        put(
            "Finds the structures you pick in the chunks around you by the blocks they are made of, and marks them. Underground ones a server hides stay hidden.",
            "Trouve les structures choisies dans les chunks autour de toi grâce aux blocs qui les composent, et les marque. Celles qu'un serveur cache sous terre restent cachées."
        );
        put("Show structures up to this far (blocks)", "Affiche les structures jusqu'à cette distance (blocs)");
        put("Name each structure above it", "Nomme chaque structure au-dessus d'elle");
        put("Tell you when a new one turns up", "Te prévient quand une nouvelle apparaît");
        put("Rescan", "Relire");
        put("Read every loaded chunk again", "Relit tous les chunks chargés");
        put("Clear every structure found", "Efface toutes les structures trouvées");
        put("%s found at %d %d %d", "%s trouvé(e) en %d %d %d");
        put("Trial Chamber", "Chambre des épreuves");
        put("Trial spawners and vaults, or lots of tuff bricks with waxed copper", "Générateurs d'épreuves et coffres-forts, ou beaucoup de briques de tuf avec du cuivre ciré");
        put("Ancient City", "Cité antique");
        put(
            "Reinforced deepslate, or deepslate tiles with soul lanterns, grey wool or shriekers",
            "Ardoise des abîmes renforcée, ou carreaux d'ardoise avec lanternes des âmes, laine grise ou hurleurs"
        );
        put("Stronghold", "Fort");
        put(
            "End portal frames or infested stone bricks, or stone bricks with iron bars and doors",
            "Cadres de portail de l'End ou briques de pierre infestées, ou briques de pierre avec barreaux et portes en fer"
        );
        put("Mineshaft", "Mine abandonnée");
        put("Rails with wooden fences or cobwebs", "Rails avec barrières en bois ou toiles d'araignée");
        put("Dungeon", "Donjon");
        put("A mob spawner in mossy cobblestone", "Un générateur de monstres dans de la pierre moussue");
        put("Desert Pyramid", "Temple du désert");
        put("Blue and orange terracotta with chiseled or cut sandstone", "Terre cuite bleue et orange avec du grès sculpté ou taillé");
        put("Jungle Temple", "Temple de la jungle");
        put("Chiseled stone bricks and mossy cobblestone with its trap parts", "Briques de pierre sculptées et pierre moussue avec les pièces de ses pièges");
        put("Ocean Monument", "Monument sous-marin");
        put("Wet sponges, or prismarine bricks, dark prismarine and sea lanterns", "Éponges mouillées, ou briques de prismarine, prismarine sombre et lanternes aquatiques");
        put("Woodland Mansion", "Manoir");
        put(
            "Lots of dark oak planks with dark oak logs and cobblestone (a dark oak base looks the same)",
            "Beaucoup de planches de chêne noir avec des bûches de chêne noir et de la pierre (une base en chêne noir y ressemble)"
        );
        put("Pillager Outpost", "Avant-poste de pillards");
        put("Dark oak logs, birch planks and cobblestone together", "Bûches de chêne noir, planches de bouleau et pierre ensemble");
        put("Village", "Village");
        put("A village bell", "Une cloche de village");
        put("Trail Ruins", "Ruines de sentier");
        put("Suspicious gravel with mud bricks or terracotta", "Gravier suspect avec briques de boue ou terre cuite");
        put("Ruined Portal", "Portail en ruine");
        put("Crying obsidian with obsidian", "Obsidienne pleureuse avec obsidienne");
        put("Geode", "Géode");
        put("Budding amethyst, or amethyst with calcite", "Améthyste bourgeonnante, ou améthyste avec calcite");
        put("Fossil", "Fossile");
        put("Bone blocks together", "Blocs d'os ensemble");
        put("Nether Fortress", "Forteresse du Nether");
        put("Nether bricks with nether brick fences", "Briques du Nether avec barrières en briques du Nether");
        put("Bastion Remnant", "Vestiges de bastion");
        put("Gilded blackstone, or lots of polished blackstone bricks", "Pierre noire dorée, ou beaucoup de briques de pierre noire polie");
        put("End City", "Cité de l'End");
        put("From the seed", "Depuis la seed");
        put(
            "Also mark where the world seed (Seed Predictor's Seed) puts them, even ones the server hides. Worked out from the placement rules and biomes without terrain, so a few may not really be there",
            "Marque aussi où la seed du monde (la Seed de Seed Predictor) les place, même celles que le serveur cache. Calculé à partir des règles de placement et des biomes sans le terrain, donc quelques-unes peuvent ne pas exister"
        );
        put("seed", "seed");
        put("Could not work out the seed's structures: %s", "Impossible de calculer les structures de la seed : %s");
        put("Raid Check", "Vérif de raid");
        put(
            "Tells whether the bases Base Finder and Stash Finder show have been raided: raid signs, containers or spawners gone since you last saw them, dropped items, lava or fire.",
            "Dit si les bases montrées par Base Finder et Stash Finder ont été raidées : panneaux de raid, coffres ou générateurs disparus depuis ta dernière visite, objets au sol, lave ou feu."
        );
        put("Bases", "Bases");
        put("Check the bases Base Finder found", "Vérifie les bases trouvées par Base Finder");
        put("Check the stashes Stash Finder found", "Vérifie les stashs trouvés par Stash Finder");
        put("Margin", "Marge");
        put("Also look this many blocks around each base", "Regarde aussi ce nombre de blocs autour de chaque base");
        put("Dropped items", "Objets au sol");
        put("This many items on the ground there counts as raid debris", "Autant d'objets au sol compte comme des restes de raid");
        put("Show the verdict above each base", "Affiche le verdict au-dessus de chaque base");
        put("Tell you when a base turns out raided", "Te prévient quand une base s'avère raidée");
        put("Forget counts", "Oublier les comptes");
        put("Forget the container counts remembered for this server", "Oublie les nombres de coffres retenus pour ce serveur");
        put("Raided", "Raidée");
        put("Likely raided", "Sûrement raidée");
        put("Signs of a raid", "Traces de raid");
        put("Looks intact", "Semble intacte");
        put("sign: \"%s\"", "panneau : « %s »");
        put("%d containers and %d spawners gone since you last saw it", "%d coffres et %d générateurs disparus depuis ta dernière visite");
        put("no containers left, and debris or lava/fire", "plus aucun coffre, et des restes ou de la lave/du feu");
        put("%d lava or fire blocks inside", "%d blocs de lave ou de feu dedans");
        put("%d dropped items lying there", "%d objets traînent au sol");
        put("%d containers, %d spawners", "%d coffres, %d générateurs");
        put("%s at %d %d: %s (%s)", "%s en %d %d : %s (%s)");
        put("Base", "Base");
        put("Stash", "Stash");
        // V130
        put("Interface style", "Style de l'interface");
        put("The whole look of this menu: Zen, Aurora Glass, Terminal, Daylight or Ember", "Tout le look de ce menu : Zen, Aurora Glass, Terminal, Daylight ou Ember");
        put("Zen", "Zen");
        put("Aurora Glass", "Verre aurore");
        put("Terminal", "Terminal");
        put("Daylight", "Jour");
        put("Ember", "Braise");
        put("The whole look of this menu: click to try the next style", "Tout le look de ce menu : clique pour essayer le style suivant");
        put("Nebula", "Nébuleuse");
        put("Sakura", "Sakura");
        put("Forest", "Forêt");
        put("Ocean", "Océan");
        put("Mono", "Mono");
        put("Synthwave", "Synthwave");
        put("Crimson", "Cramoisi");
        put("Velvet", "Velours");
        put("Halo", "Halo");
        put("Silk", "Soie");
        put("Frost", "Givre");
        put("Obsidian", "Obsidienne");
        put("Lumen", "Lumen");
        // V153 Old Chunks, Map Wall Finder, Trail Finder, Portal Math, Danger HUD, Combat Tag, Kill Effects, Chest Steal, Chat Waypoints, Mending Reminder, Streamer Mode
        put("Old Chunks", "Vieux chunks");
        put("Marks overworld chunks generated before 1.18 on upgraded servers: old areas hold old bases.", "Marque les chunks de l'overworld générés avant la 1.18 sur les serveurs mis à jour : les vieilles zones cachent de vieilles bases.");
        put("Show marked chunks up to this far (blocks); chunks you already passed stay marked", "Affiche les chunks marqués jusqu'à cette distance (blocs) ; ceux que tu as déjà croisés restent marqués");
        put("Min confidence", "Confiance min.");
        put("How sure (0-100) the chunk checks must be before a chunk is marked old; several signs have to agree to reach 70", "Niveau de certitude (0-100) requis pour marquer un chunk comme vieux ; plusieurs indices doivent concorder pour atteindre 70");
        put("Show new chunks too", "Montrer aussi les chunks récents");
        put("Also outline the chunks that are surely 1.18 or newer, in blue", "Entoure aussi en bleu les chunks sûrement en 1.18 ou plus récents");
        put("Fill", "Remplissage   (probably already exists)");
        put("Draw each chunk as a 1-block slab so the fill of your ESP look shows, instead of a flat outline", "Dessine chaque chunk comme une dalle d'un bloc pour que le remplissage de ton style ESP se voie, au lieu d'un simple contour plat");
        put("Draw at", "Dessiner à");
        put("Surface follows the ground of each chunk; Fixed uses the Height setting", "Surface suit le sol de chaque chunk ; Fixe utilise le réglage Hauteur");
        put("Surface", "Surface");
        put("Fixed", "Fixe");
        put("Y of the outline in Fixed mode", "Y du contour en mode Fixe");
        put("Tell you when old chunks turn up", "Te prévient quand des vieux chunks apparaissent");
        put("Forget every chunk result and check them again", "Oublie tous les résultats et revérifie chaque chunk");
        put("Old chunk at %d %d (%d%% sure)", "Vieux chunk en %d %d (sûr à %d%%)");
        put("Old chunk %d%%", "Vieux chunk %d%%");
        put("New chunk", "Chunk récent");
        put("Map Wall Finder", "Détecteur de murs de cartes");
        put("Flags groups of item frames holding maps or many items: map art walls and display rooms mean a base.", "Repère les groupes de cadres contenant des cartes ou beaucoup d'objets : un mur de cartes ou une salle d'expo, c'est une base.");
        put("Min frames", "Cadres min.");
        put("A group of at least this many frames close together (5 blocks apart at most) counts as a find", "Un groupe d'au moins ce nombre de cadres proches (5 blocs d'écart max) compte comme une trouvaille");
        put("Count non-map items", "Compter les objets hors cartes");
        put("Frames holding other items count too (display rooms, item walls), not only maps", "Les cadres avec d'autres objets comptent aussi (salles d'expo, murs d'objets), pas seulement les cartes");
        put("Show finds up to this far (blocks); finds you walked away from stay marked", "Affiche les trouvailles jusqu'à cette distance (blocs) ; celles que tu as quittées restent marquées");
        put("Write the number of maps and items above each find", "Écrit le nombre de cartes et d'objets au-dessus de chaque trouvaille");
        put("Tell you when a new find turns up", "Te prévient quand une nouvelle trouvaille apparaît");
        put("%d maps / %d items", "%d cartes / %d objets");
        put("Trail Finder", "Chercheur de pistes");
        put("Finds ice roads, nether highways, torch lines, paths, rails and bridges in the loaded chunks and draws them: a highway leads to a base.", "Trouve les routes de glace, autoroutes du Nether, lignes de torches, chemins, rails et ponts dans les chunks chargés et les dessine : une autoroute mène à une base.");
        put("Ice roads", "Routes de glace");
        put("Runs of packed ice or blue ice, 1 to 3 wide, on the surface", "Suites de glace compactée ou de glace bleue, larges de 1 à 3, en surface");
        put("Nether highways", "Autoroutes du Nether");
        put("Long straight cleared tunnels, 2 to 4 wide and tall, in the Nether (slower to scan)", "Longs tunnels droits dégagés, larges et hauts de 2 à 4, dans le Nether (scan plus lent)");
        put("Torch lines", "Lignes de torches");
        put("Torches or lanterns spaced regularly along a line", "Torches ou lanternes espacées régulièrement le long d'une ligne");
        put("Paths", "Chemins");
        put("Dirt path lines that are not part of a village", "Lignes de chemins de terre qui ne font pas partie d'un village");
        put("Rails", "Rails");
        put("Rail lines that are not part of a mineshaft", "Lignes de rails qui ne font pas partie d'une mine abandonnée");
        put("Bridges", "Ponts");
        put("Straight runs of cobblestone, obsidian or bricks over water, lava or air", "Suites droites de pierre, d'obsidienne ou de briques au-dessus de l'eau, de la lave ou du vide");
        put("Shortest route to show (blocks)", "Plus courte route à afficher (blocs)");
        put("Only show routes closer than this (blocks)", "Affiche seulement les routes plus proches que ça (blocs)");
        put("Name, length and heading above each route", "Nom, longueur et direction au-dessus de chaque route");
        put("Tell me when a new route is found", "Te prévient quand une nouvelle route est trouvée");
        put("Point along", "Flèche de suite");
        put("Draw an arrow where a route reaches the edge of the loaded chunks, showing where it continues", "Dessine une flèche là où une route atteint le bord des chunks chargés, pour montrer où elle continue");
        put("Ice road", "Route de glace");
        put("Nether highway", "Autoroute du Nether");
        put("Torch line", "Ligne de torches");
        put("Path", "Chemin");
        put("Bridge", "Pont");
        put("%s, %d m, heading %s", "%s, %d m, direction %s");
        put("at %d %d", "en %d %d");
        put("Portal Math", "Maths des portails");
        put("Shows the matching coordinates in the other dimension on nether portals and for your own position.", "Affiche les coordonnées correspondantes dans l'autre dimension sur les portails du Nether et pour ta position.");
        put("Show the matching coordinates in the other dimension on each nether portal in range", "Affiche les coordonnées correspondantes dans l'autre dimension sur chaque portail du Nether à portée");
        put("Own position line", "Ligne de ta position");
        put("Know your own matching coordinates in the other dimension (shown in the module list and the Info HUD)", "Connais tes coordonnées correspondantes dans l'autre dimension (dans la liste des modules et l'Info HUD)");
        put("Nether: %d %d", "Nether : %d %d");
        put("Overworld: %d %d", "Overworld : %d %d");
        put("Danger HUD", "HUD de danger");
        put("Shows how much damage the nearest crystal or charged anchor would do to you right now.", "Montre les dégâts que le cristal ou l'ancre chargée la plus proche te ferait là, maintenant.");
        put("Danger crystals", "Cristaux (danger)");
        put("Count end crystals within 12 blocks", "Compte les cristaux de l'End à moins de 12 blocs");
        put("Danger anchors", "Ancres (danger)");
        put("Count charged respawn anchors within 8 blocks (not in the Nether, where they do not explode)", "Compte les ancres de réapparition chargées à moins de 8 blocs (pas dans le Nether, où elles n'explosent pas)");
        put("Warn sound", "Son d'alerte");
        put("Play a sound once when the danger turns red", "Joue un son une fois quand le danger passe au rouge");
        put("Danger always show", "Danger toujours visible");
        put("Keep the box visible even with nothing nearby", "Garde la boîte visible même sans rien autour");
        put("Anchor", "Ancre");
        put("Crystal", "Cristal");
        put("Would pop a totem", "Ferait péter un totem");
        put("LETHAL", "MORTEL");
        put("Dangerous", "Dangereux");
        put("Safe", "Sûr");
        put("Danger: none nearby", "Danger : rien autour");
        put("%s %.1f m: %.1f dmg", "%s %.1f m : %.1f dégâts");
        put("HP %.1f | Totems %d | %s", "PV %.1f | Totems %d | %s");
        put("Combat Tag", "Étiquette de combat");
        put("A timer while you are in a fight with a player, and a confirmation before you disconnect during it.", "Un minuteur pendant un combat contre un joueur, et une confirmation avant de te déconnecter.");
        put("Tag time", "Durée du combat");
        put("Seconds you count as in combat after hitting or being hit by a player", "Secondes où tu es en combat après avoir frappé un joueur ou en avoir reçu un coup");
        put("Confirm disconnect", "Confirmer la déconnexion");
        put("Ask first when you press Disconnect or Save and Quit while tagged", "Demande d'abord quand tu cliques sur Se déconnecter ou Sauvegarder et quitter en combat");
        put("Tag timer", "Minuteur de combat");
        put("Show a small timer while tagged", "Affiche un petit minuteur pendant le combat");
        put("In combat: %ds", "En combat : %ds");
        put("You are in combat", "Tu es en combat");
        put("You fought a player %d seconds ago. Leave anyway?", "Tu te bats contre un joueur (encore %d s). Partir quand même ?");
        put("Leave", "Partir");
        put("Kill Effects", "Effets de kill");
        put("Lightning, particles or a chime that only you see when something you hit dies.", "Éclair, particules ou carillon que toi seul vois quand ce que tu as frappé meurt.");
        put("What plays when your target dies", "Ce qui se joue quand ta cible meurt");
        put("Kill mobs too", "Aussi les mobs");
        put("Also play it for mobs, not only players", "Joue aussi pour les mobs, pas seulement les joueurs");
        put("Lightning", "Éclair");
        put("Particles", "Particules");
        put("Chest Steal", "Vider le coffre");
        put("Steal and Dump buttons on chests, barrels, shulkers and hoppers: shift-clicks everything out of (or into) the container a few slots per tick.", "Boutons Prendre et Vider sur coffres, tonneaux, shulkers et entonnoirs : fait un shift-clic sur tout ce qui sort du conteneur (ou y entre), quelques cases par tick.");
        put("Slots moved each tick (lower it if the server kicks you)", "Cases déplacées à chaque tick (baisse-le si le serveur te kick)");
        put("Include hotbar", "Inclure la barre d'action");
        put("Dump also moves your hotbar items", "Remplir déplace aussi les objets de ta barre d'action");
        put("Dump keeps these items (comma separated item ids, e.g. totem_of_undying,elytra)", "Remplir garde ces objets (ids séparés par des virgules, ex. totem_of_undying,elytra)");
        put("Steal", "Prendre");
        put("Dump", "Vider");
        put("This menu is not a plain container (Safeguards is on), so it was left alone", "Ce menu n'est pas un vrai conteneur (Garde-fous activés), donc je n'y touche pas");
        put("Chat Waypoints", "Waypoints du chat");
        put("Spots coordinates in chat and adds a clickable [Add waypoint] line after the message.", "Repère les coordonnées dans le chat et ajoute une ligne cliquable [Ajouter un waypoint] après le message.");
        put("Also y-less coordinates", "Aussi les coordonnées sans Y");
        put("Also catch \"100 -200\" (x z) when the message has a word like at, coords or base; the waypoint then uses your current height", "Détecte aussi \"100 -200\" (x z) quand le message contient un mot comme at, coords ou base ; le waypoint prend alors ta hauteur actuelle");
        put("Add waypoint", "Ajouter un waypoint");
        put("Save this spot as a waypoint", "Enregistrer cet endroit comme waypoint");
        put("Mending Reminder", "Rappel de Raccommodage");
        put("Warns when armour or the item in your hand is nearly broken, and tells you if it has Mending.", "Te prévient quand une armure ou l'objet en main est presque cassé, et te dit s'il a Raccommodage.");
        put("Warn at %", "Avertir à %");
        put("Warn when an item's durability falls under this percentage", "Avertit quand la durabilité d'un objet passe sous ce pourcentage");
        put("Also unenchanted", "Aussi sans enchantement");
        put("Also warn about items with no enchantments at all", "Avertit aussi pour les objets sans aucun enchantement");
        put("HUD list", "Liste HUD");
        put("List the items under the threshold on screen", "Affiche à l'écran les objets sous le seuil");
        put("Mending", "Raccommodage");
        put("%s is at %s%%", "%s est à %s%%");
        put("it has Mending: keep XP orbs coming", "il a Raccommodage : ramasse des orbes d'XP");
        put("no Mending: repair or replace it", "pas de Raccommodage : répare-le ou remplace-le");
        put("Hide coordinates", "Masquer les coordonnées");
        put("Your own position shows as ??? (F3 screen, Info HUD, chat lines that contain your coordinates)", "Ta position s'affiche en ??? (écran F3, HUD d'infos, lignes de chat contenant tes coordonnées)");
        put("Hide server address", "Masquer l'adresse du serveur");
        put("The address of the server you are on shows as \"server\" everywhere it is drawn", "L'adresse du serveur sur lequel tu es s'affiche « server » partout où elle est dessinée");
        put("Streamer mode: hides your name (and others you list), optionally your coordinates and the server address, everywhere on your screen. Good for recording.", "Mode streamer : cache ton pseudo (et ceux que tu listes), et en option tes coordonnées et l'adresse du serveur, partout sur ton écran. Idéal pour enregistrer.");
        put("XYZ: ???", "XYZ : ???");
        put("Y: ???", "Y : ???");
        // V152 Anti Bot, Anchor Macro, Pearl Key / Aim, Dive Bomb, Auto Clicker, Target HUD, Item Counter, Fast Place, Eagle, GG Anywhere, swings
        put("Anti Bot", "Anti-bot");
        put("Makes combat modules ignore fake players (not on the tab list, invalid names, optional team colours).", "Les modules de combat ignorent les faux joueurs (absents de la liste des joueurs, pseudos invalides, couleurs d'équipe en option).");
        put("Not in tab list", "Absent de la liste");
        put("Skip players that are not on the tab list (server NPCs)", "Ignore les joueurs absents de la liste des joueurs (PNJ du serveur)");
        put("No ping", "Sans ping");
        put("Skip players with 0 ping that have no game mode or have never moved", "Ignore les joueurs à 0 ping sans mode de jeu ou immobiles");
        put("Invalid name", "Pseudo invalide");
        put("Skip players whose name is not a valid Minecraft name (3-16 letters, digits, _)", "Ignore les joueurs dont le pseudo n'est pas valide (3-16 lettres, chiffres, _)");
        put("Teams", "Équipes");
        put("Treat players with your name colour or your dyed chestplate colour as teammates", "Considère comme alliés les joueurs avec ta couleur de pseudo ou de plastron teint");
        put("Name colour", "Couleur du pseudo");
        put("Armour colour", "Couleur de l'armure");
        put("Check", "Vérifier");
        put("Print, for players within 16 blocks, whether each is filtered and why", "Affiche, pour les joueurs à moins de 16 blocs, s'ils sont filtrés et pourquoi");
        put("not filtered", "non filtré");
        put("filtered", "filtré");
        put("No other players within 16 blocks", "Aucun autre joueur à moins de 16 blocs");
        put("Anti Bot is off, so nothing is actually filtered", "Anti-bot est désactivé, donc rien n'est réellement filtré");
        put("## 5. French (English", "French)");
        put("Anchor Macro", "Macro d'ancre");
        put("Place, charge and detonate a respawn anchor on the block under your crosshair, from one key (anchor tech).", "Pose, charge et fait exploser une ancre de réapparition sur le bloc visé, avec une seule touche (tech ancre).");
        put("Stop sneaking: a sneaking click would not charge the anchor", "Arrête de t'accroupir : un clic accroupi ne chargerait pas l'ancre");
        put("Aim at a block", "Vise un bloc");
        put("You need a respawn anchor and glowstone in your hotbar", "Il te faut une ancre de réapparition et de la glowstone dans ta barre rapide");
        put("No room for an anchor there", "Pas de place pour une ancre ici");
        put("Too close: the blast would hit you (Safeguards)", "Trop près : l'explosion te toucherait (Sécurités)");
        put("The anchor could not be placed there", "L'ancre n'a pas pu être posée ici");
        put("Pearl Key", "Touche perle");
        put("Throws an ender pearl from your hotbar where you look, from one key, and swaps back (pearl tech).", "Lance une perle d'Ender de ta barre rapide là où tu regardes, avec une touche, puis revient (tech perle).");
        put("Go back to the slot you held after the throw", "Retourne au slot que tu tenais après le lancer");
        put("No ender pearl in your hotbar", "Pas de perle d'Ender dans ta barre rapide");
        put("The pearl is still on cooldown", "La perle est encore en recharge");
        put("Pearl Aim", "Visée de perle");
        put("Aims and throws an ender pearl to land at the feet of the enemy in front of you, from one key (pearl tech).", "Vise et lance une perle d'Ender pour tomber aux pieds de l'ennemi devant toi, avec une touche (tech perle).");
        put("Max degrees your head turns per tick to aim the pearl", "Degrés max dont ta tête tourne par tick pour viser la perle");
        put("Land beside", "Atterrir à côté");
        put("Aim one block short of them (towards you) so you do not land in their hole", "Vise un bloc avant eux (vers toi) pour ne pas atterrir dans leur trou");
        put("Out of pearl range, or blocks in the way", "Hors de portée de perle, ou des blocs gênent");
        put("Timed out", "Délai dépassé");
        put("No pearl ready", "Aucune perle prête");
        put("Dive Bomb", "Bombe en piqué");
        put("While gliding with an elytra, turns towards a target below you and smashes it with the mace.", "En vol plané avec des élytres, se tourne vers une cible en dessous de toi et l'écrase avec la masse.");
        put("Dive at targets up to this far away (blocks)", "Plonge sur les cibles jusqu'à cette distance (blocs)");
        put("Most degrees your head turns towards the target each tick (a real, visible turn)", "Degrés maximum dont ta tête tourne vers la cible à chaque tick (rotation réelle et visible)");
        put("Rockets", "Fusées");
        put("Fire a firework rocket from your hotbar to speed up while the target is far", "Tire une fusée de ta barre d'action pour accélérer quand la cible est loin");
        put("Rocket delay", "Délai des fusées");
        put("Minimum ticks between two rockets", "Ticks minimum entre deux fusées");
        put("Return to the slot you had after the hit", "Revient au slot que tu avais après le coup");
        put("Also dive at hostile mobs; never animals, villagers or pets", "Plonge aussi sur les mobs hostiles ; jamais les animaux, villageois ou familiers");
        put("Auto Clicker", "Auto-clic");
        put("Holding the attack button clicks at a fixed rate you choose.", "Maintenir le bouton d'attaque clique à une cadence fixe que tu choisis.");
        put("CPS", "CPS");
        put("Clicks per second while you hold the attack button (fixed rate, 1-20)", "Clics par seconde quand tu maintiens le bouton d'attaque (cadence fixe, 1-20)");
        put("Only with a sword, axe, spear, mace or trident in your main hand", "Seulement avec une épée, hache, lance, masse ou trident en main principale");
        put("Charged hits", "Coups chargés");
        put("Only click once your weapon is charged to 90% (friendly to the 1.9+ combat)", "Ne clique que quand ton arme est chargée à 90 % (adapté au combat 1.9+)");
        put("Target HUD", "HUD de la cible");
        put("A small card with the health, armour and distance of who you are fighting.", "Une petite carte avec la vie, l'armure et la distance de ton adversaire.");
        put("Target armour", "Armure de la cible");
        put("Show the target's armour and held item", "Affiche l'armure et l'objet en main de la cible");
        put("Totem pops", "Totems utilisés");
        put("Count the totems the target has popped", "Compte les totems que la cible a fait péter");
        put("Target gear glint", "Brillance de l'équipement de la cible");
        put("Show the enchantment shimmer on the icons. Shimmering icons are redrawn every frame, which costs FPS", "Affiche la brillance des enchantements sur les icônes. Les icônes brillantes sont redessinées à chaque image, ce qui coûte des FPS");
        put("Pops: %d", "Totems : %d");
        put("%.1f m", "%.1f m");
        put("Item Counter", "Compteur d'objets");
        put("Icons with the number of totems, crystals, pearls, apples, potions and more you carry.", "Des icônes avec le nombre de totems, cristaux, perles, pommes, potions et plus que tu portes.");
        put("Count totems of undying", "Compte les totems d'immortalité");
        put("Crystals", "Cristaux");
        put("Count end crystals", "Compte les cristaux de l'End");
        put("Pearls", "Perles");
        put("Count ender pearls", "Compte les perles d'Ender");
        put("Golden apples", "Pommes dorées");
        put("Count golden apples (normal and enchanted)", "Compte les pommes dorées (normales et enchantées)");
        put("Healing potions", "Potions de soin");
        put("Count splash potions of Healing", "Compte les potions de soin jetables");
        put("Count obsidian", "Compte l'obsidienne");
        put("XP bottles", "Fioles d'XP");
        put("Count experience bottles", "Compte les fioles d'expérience");
        put("Hide zero", "Cacher à zéro");
        put("Hide an item when you have none", "Cache un objet quand tu n'en as aucun");
        put("Layout", "Disposition");
        put("Icons in a row or in a column", "Icônes en ligne ou en colonne");
        put("Horizontal", "Horizontale");
        put("Show your horizontal speed in blocks per second", "Affiche ta vitesse horizontale en blocs par seconde");
        put("Speed: %.1f b/s", "Vitesse : %.1f b/s");
        put("Fast Place", "Placement rapide");
        put("Places blocks faster by shortening the wait between right-clicks.", "Pose les blocs plus vite en raccourcissant l'attente entre deux clics droits.");
        put("Ticks between two right-clicks (vanilla: 4)", "Ticks entre deux clics droits (vanilla : 4)");
        put("Only while you hold a block (off: any item except crystals)", "Seulement quand tu tiens un bloc (désactivé : n'importe quel objet sauf les cristaux)");
        put("Eagle", "Eagle");
        put("Sneaks for you at the edge of a block while you hold blocks, so you can bridge without falling.", "Te fait t'accroupir au bord d'un bloc quand tu tiens des blocs, pour pouvoir faire du bridge sans tomber.");
        put("Only while you hold a block", "Seulement quand tu tiens un bloc");
        put("Only backwards", "Seulement en arrière");
        put("Only when you are not pressing forward (bridging backwards)", "Seulement quand tu n'avances pas (bridge en reculant)");
        put("GG Anywhere", "GG partout");
        put("Says gg in chat once when a server message says the game is over, on any server.", "Dit gg dans le chat quand un message du serveur annonce la fin de la partie, sur n'importe quel serveur.");
        put("Message", "Message");
        put("Triggers", "Déclencheurs");
        put("Words in a server message that mean the game ended, separated by commas", "Mots d'un message du serveur qui signalent la fin de la partie, séparés par des virgules");
        put("5. French (English", "French):");
        put("Spin", "Tournoyer");
        put("Chop", "Coup de hache");
        put("Push", "Poussée");
        put("Swing speed", "Vitesse du coup");
        put("How fast the hit swing looks (look only, the real swing timing does not change)", "La vitesse visuelle du coup (visuel seulement, le vrai délai du coup ne change pas)");
        put("Rotate X", "Rotation X");
        put("Tilt the items up or down (degrees)", "Incline les objets vers le haut ou le bas (degrés)");
        put("Rotate Y", "Rotation Y");
        put("Turn the items left or right (degrees)", "Tourne les objets à gauche ou à droite (degrés)");
        put("Rotate Z", "Rotation Z");
        put("Roll the items (degrees)", "Fait rouler les objets (degrés)");
        put("Main hand only", "Main principale seulement");
        put("Only change the main hand, leave the off hand alone", "Ne change que la main principale, laisse l'autre main tranquille");
        put("Skip players whose name is not a valid Minecraft name (3-16 letters, digits, _). Off by default: Bedrock players (names starting with .) would be skipped", "Ignore les joueurs dont le pseudo n'est pas un pseudo Minecraft valide (3-16 lettres, chiffres, _). Désactivé par défaut : les joueurs Bedrock (pseudos commençant par .) seraient ignorés");
        put("No free hotbar slot or other item to set the anchor off with", "Aucun slot libre ni autre objet dans la barre pour faire exploser l'ancre");
        // V151 Activity Finder, Sus Chunks farms, cart / totem / web techs, pot refill, hover totem, NameProtect, looks, Liquid Glass
        put("Activity Finder", "Détecteur d'activité");
        put("Flags underground spots where light or redstone changes right now: someone mining, a farm running, a door opening. Reads only what the server already sends you.", "Signale les endroits sous terre où la lumière ou la redstone change en ce moment : quelqu'un qui mine, une ferme qui tourne, une porte qui s'ouvre. Lit seulement ce que le serveur t'envoie déjà.");
        put("Max height", "Hauteur max");
        put("Only watch below this Y (deepslate starts at 0; bases hide there)", "Surveille seulement sous ce Y (la deepslate commence à 0 ; les bases s'y cachent)");
        put("Light changes", "Changements de lumière");
        put("A light placed, broken or uncovered somewhere underground", "Une lumière posée, cassée ou découverte quelque part sous terre");
        put("Redstone components switching (clocks, doors, farms, pistons)", "Des composants de redstone qui changent d'état (horloges, portes, fermes, pistons)");
        put("Skip changes within this many blocks of you (your own torches)", "Ignore les changements à moins de ce nombre de blocs de toi (tes propres torches)");
        put("Settle time", "Temps de stabilisation");
        put("Seconds to ignore a chunk after it loads (the server is still lighting it)", "Secondes pendant lesquelles un chunk est ignoré après son chargement (le serveur l'éclaire encore)");
        put("Show marks up to this far (blocks)", "Affiche les marques jusqu'à cette distance (blocs)");
        put("Minutes a mark stays after its last change", "Minutes pendant lesquelles une marque reste après son dernier changement");
        put("Say what changed above each mark", "Dit ce qui a changé au-dessus de chaque marque");
        put("Tell you when activity turns up", "Te prévient quand de l'activité apparaît");
        put("A bell when activity turns up (5 s apart at most)", "Une cloche quand de l'activité apparaît (au plus toutes les 5 s)");
        put("Light changed", "Lumière changée");
        put("Redstone: %s", "Redstone : %s");
        put("Farms", "Fermes");
        put("Kelp cut flat under the surface, 30+ vines not hanging from a tree, bamboo stacked taller than 16", "Algues coupées à plat sous la surface, 30+ lianes qui ne pendent pas d'un arbre, bambou empilé à plus de 16");
        put("kelp farm (cut flat)", "ferme d'algues (coupée à plat)");
        put("kelp farms (cut flat)", "fermes d'algues (coupées à plat)");
        put("long vine column", "longue colonne de lianes");
        put("long vine columns", "longues colonnes de lianes");
        put("bamboo stacked over 16", "bambou empilé à plus de 16");
        put("bamboo stalks stacked over 16", "tiges de bambou empilées à plus de 16");
        put("Auto Cart", "Wagonnet auto");
        put("Rail, TNT minecart and a Flame arrow on the enemy in front of you, from one key (cart tech).", "Rail, wagonnet de TNT et flèche Flamme sur l'ennemi devant toi, en une touche (tech wagonnet).");
        put("Bow charge", "Charge de l'arc");
        put("Ticks to draw the bow (more = straighter, slower shot)", "Ticks pour bander l'arc (plus = tir plus droit, plus lent)");
        put("Turn speed", "Vitesse de rotation");
        put("Max degrees your head turns per tick to aim the shot", "Degrés max que ta tête tourne par tick pour viser le tir");
        put("Go back to the slot you held at the end", "Revient au slot que tu tenais à la fin");
        put("No enemy in front of you", "Aucun ennemi devant toi");
        put("They are not standing on a floor a rail can go on", "Il n'est pas sur un sol où un rail peut aller");
        put("Too close: the blast would hit you too (Safeguards)", "Trop près : l'explosion te toucherait aussi (Sécurités)");
        put("Needs rails, a TNT minecart and a Flame bow in your hotbar, and arrows", "Il faut des rails, un wagonnet de TNT et un arc Flamme dans ta barre, et des flèches");
        put("Totem Hit", "Frappe post-totem");
        put("Right after an enemy's totem pops, lands a fully charged hit the instant their hurt immunity ends (sword tech).", "Juste après qu'un ennemi a sauté un totem, place un coup chargé à fond à l'instant où son immunité aux dégâts se termine (tech épée).");
        put("Only players this close, in blocks", "Seulement les joueurs à cette distance, en blocs");
        put("Window", "Fenêtre");
        put("Seconds after the pop to land the hit", "Secondes après le totem pour placer le coup");
        put("Best weapon", "Meilleure arme");
        put("Hit with the strongest sword or axe in your hotbar", "Frappe avec l'épée ou la hache la plus forte de ta barre");
        put("Stun Web", "Toile d'étourdissement");
        put("A cobweb lands under the enemy right after you disable their shield or mace-smash them, so they can't walk away (UHC / mace tech).", "Une toile tombe sous l'ennemi juste après que tu désactives son bouclier ou que tu l'écrases à la masse : il ne peut pas s'enfuir (tech UHC / masse).");
        put("Ticks after the stun to place the web", "Ticks après l'étourdissement pour poser la toile");
        put("After shield break", "Après bouclier cassé");
        put("Web after your axe disables a shield", "Toile après que ta hache désactive un bouclier");
        put("After mace smash", "Après coup de masse");
        put("Web after a mace hit from a fall of 1.5+ blocks", "Toile après un coup de masse depuis une chute de 1,5+ bloc");
        put("Also hostile mobs (the Practice dummy)", "Aussi les mobs hostiles (le mannequin Practice)");
        put("Pot Refill", "Recharge de potions");
        put("Between fights, moves splash potions from your inventory into empty hotbar slots: Healing first, then buffs (SMP kit).", "Entre les combats, met les potions jetables de ton inventaire dans les slots vides de ta barre : Soin d'abord, puis les buffs (kit SMP).");
        put("Healing in hotbar", "Soin dans la barre");
        put("Keep this many Healing splash stacks in the hotbar", "Garde ce nombre de piles de potions de Soin jetables dans la barre");
        put("Also keep one Strength, Speed and Fire Resistance splash in the hotbar", "Garde aussi une potion jetable de Force, Vitesse et Résistance au feu dans la barre");
        put("Enemy distance", "Distance ennemie");
        put("Only refill with no enemy closer than this, in blocks (inventory open: always)", "Recharge seulement sans ennemi plus proche que ça, en blocs (inventaire ouvert : toujours)");
        put("Ticks between two moves", "Ticks entre deux déplacements");
        put("Hover Totem", "Totem au survol");
        put("In your inventory, hovering a totem puts it in your offhand (and a hotbar slot if you want): fast manual refills.", "Dans ton inventaire, survoler un totem le met dans ta seconde main (et un slot de barre si tu veux) : recharges manuelles rapides.");
        put("Ticks the mouse must rest on the totem first", "Ticks pendant lesquels la souris doit rester sur le totem");
        put("Hotbar slot", "Slot de barre");
        put("Also keep a totem in this hotbar slot once the offhand has one (0 = off)", "Garde aussi un totem dans ce slot de barre une fois la seconde main remplie (0 = désactivé)");
        put("Hides your name (and others you list) everywhere on your screen: chat, tab list, nametags. Good for recording.", "Cache ton pseudo (et ceux que tu listes) partout sur ton écran : chat, liste des joueurs, pseudos. Pratique pour enregistrer.");
        put("Shown instead of your name", "Affiché à la place de ton pseudo");
        put("Also hide", "Cacher aussi");
        put("More names to hide (friends on stream), comma separated; they show as \"Player\"", "D'autres pseudos à cacher (amis en stream), séparés par des virgules ; ils s'affichent comme \"Player\"");
        put("Jump Circles", "Cercles de saut");
        put("A ring spreads out on the ground where you jump. Only you see it.", "Un anneau s'étale au sol là où tu sautes. Toi seul le vois.");
        put("How wide the ring spreads, in blocks", "Jusqu'où l'anneau s'étale, en blocs");
        put("How long a ring lasts, in seconds", "Combien de temps dure un anneau, en secondes");
        put("On landing", "À l'atterrissage");
        put("Also a ring where you land", "Aussi un anneau là où tu atterris");
        put("Two softer rings around the main one", "Deux anneaux plus doux autour du principal");
        put("Rainbow colours instead of the theme's", "Couleurs arc-en-ciel au lieu de celles du thème");
        put("Target Glow", "Halo de cible");
        put("A glowing ring around the enemy you are fighting. Only you see it.", "Un anneau lumineux autour de l'ennemi que tu combats. Toi seul le vois.");
        put("Wave: a ring sliding up and down with a trail. Ring: a still ring at their feet. Pulse: rings spreading out", "Vague : un anneau qui monte et descend avec une traînée. Anneau : un anneau fixe à ses pieds. Pulsation : des anneaux qui s'étalent");
        put("Wave", "Vague");
        put("Ring", "Anneau");
        put("Nearest", "Le plus proche");
        put("With no fight going on, ring the closest enemy", "Sans combat en cours, entoure l'ennemi le plus proche");
        put("Only targets this close, in blocks", "Seulement les cibles à cette distance, en blocs");
        put("How fast the ring moves", "Vitesse de l'anneau");
        put("Sword Block", "Blocage à l'épée");
        put("The 1.8 sword block pose when you hold right click with a sword, and other hit swings. A look only.", "La pose de blocage 1.8 quand tu maintiens le clic droit avec une épée, et d'autres animations de coup. Visuel seulement.");
        put("Block pose", "Pose de blocage");
        put("Hold right click with a sword to show the 1.8 block pose", "Maintiens le clic droit avec une épée pour la pose de blocage 1.8");
        put("Swing", "Coup");
        put("Vanilla, Slide (the sword slides down and back like 1.7) or Stab (a short push forward)", "Vanilla, Glissé (l'épée glisse vers le bas et revient comme en 1.7) ou Estoc (une courte poussée en avant)");
        put("Slide", "Glissé");
        put("Stab", "Estoc");
        put("Liquid Glass", "Verre liquide");
        // V150 Base Hunt config
        put("Base Hunt config loaded", "Config Base Hunt chargée");
        put("Base finds, sus chunks, stashes; a clean screen", "Bases trouvées, chunks suspects, stashs ; un écran dégagé");
        put("Base Hunt", "Chasse aux bases");
        // V149 Insane Crystals
        put("Insane Crystals", "Cristaux insensés");
        put("Manual crystal PvP at full speed: instant break on your screen, no place delay, auto break and place on your crosshair.", "Crystal PvP manuel à pleine vitesse : cassage instantané à l'écran, pas de délai de pose, cassage et pose auto sur ton viseur.");
        put("A crystal you hit vanishes on your screen at once, so the next one goes on the same block right away", "Un cristal que tu frappes disparaît tout de suite de ton écran : le suivant se pose aussitôt sur le même bloc");
        put("Ticks between two crystal right-clicks (vanilla: 4)", "Ticks entre deux clics droits de cristal (vanilla : 4)");
        put("Auto break", "Cassage auto");
        put("Hits a crystal under your crosshair the tick it appears", "Frappe un cristal sous ton viseur au tick où il apparaît");
        put("Auto place", "Pose auto");
        put("Places a crystal on the obsidian or bedrock under your crosshair while you hold crystals", "Pose un cristal sur l'obsidienne ou la bedrock sous ton viseur quand tu tiens des cristaux");
        put("Only in a fight", "Seulement en combat");
        put("Auto break / place only with an enemy within 12 blocks", "Cassage / pose auto seulement avec un ennemi à moins de 12 blocs");
        put("Hostile mobs (monsters, the Practice dummy) count as a fight; never animals, villagers or pets", "Les mobs hostiles (monstres, le mannequin Practice) comptent comme un combat ; jamais les animaux, villageois ou animaux de compagnie");
        put("Auto break skips a crystal that would hurt you more than this (Safeguards)", "Le cassage auto ignore un cristal qui te ferait plus de dégâts que ça (Sécurités)");
        put("Auto break never leaves you under this much health (Safeguards; absorption counts)", "Le cassage auto ne te laisse jamais sous ces PV (Sécurités ; l'absorption compte)");
        // V148 named techs
        put("valid target", "cible valide");
        put("skipped", "ignoré");
        put("No player within 16 blocks. Mobs: only hostile ones are targeted, with each module's Mobs setting on.", "Aucun joueur à moins de 16 blocs. Mobs : seuls les hostiles sont ciblés, avec le réglage Mobs de chaque module activé.");
        put("Double Pop", "Double Pop");
        put("The instant an enemy's totem pops, a second crystal lands before their next totem is in hand (Crystal tech).", "Dès que le totem d'un ennemi saute, un second cristal tombe avant que son totem suivant soit en main (tech Crystal).");
        put("Only on enemies this close, in blocks", "Seulement sur les ennemis à cette distance, en blocs");
        put("Safe Anchor", "Ancre sûre");
        put("Puts a glowstone block between you and a charged anchor so its blast hits them, not you (Crystal tech).", "Pose un bloc de glowstone entre toi et une ancre chargée : l'explosion le touche lui, pas toi (tech Crystal).");
        put("Shield charged anchors this close to you, in blocks", "Protège les ancres chargées à cette distance de toi, en blocs");
        put("Double Hand", "Double main");
        put("When you are low with an enemy around, holds a totem in your main hand too, so a double pop does not kill you (Crystal, SMP tech).", "Quand tu es bas avec un ennemi autour, tient aussi un totem en main principale : un double pop ne te tue pas (tech Crystal, SMP).");
        put("Hold a second totem under this much health (absorption counts)", "Tient un second totem sous ces PV (l'absorption compte)");
        put("Only with an enemy this close, in blocks", "Seulement avec un ennemi à cette distance, en blocs");
        put("Instant Lunge", "Lunge instantané");
        put("Swaps to your Lunge spear, stabs and swaps back in one tick: the dash with your mace already in hand (Spear Mace tech).", "Passe à ta lance Lunge, frappe et revient en un seul tick : la ruée avec ta masse déjà en main (tech Spear Mace).");
        put("Lunge by itself at an enemy 4 to 9 blocks ahead of you", "Lunge tout seul vers un ennemi de 4 à 9 blocs devant toi");
        put("Auto: seconds between two lunges", "Auto : secondes entre deux lunges");
        put("Instant lunge needs a spear with Lunge in your hotbar", "Le lunge instantané demande une lance avec Lunge dans ta barre");
        put("Instant lunge needs more food (vanilla's lunge does)", "Le lunge instantané demande plus de nourriture (comme le lunge vanilla)");
        put("Lava Drain", "Drain de lave");
        put("Pours lava on the enemy's feet and picks it straight back up: they burn, no lava stays (UHC tech).", "Verse de la lave aux pieds de l'ennemi et la reprend aussitôt : il brûle, aucune lave ne reste (tech UHC).");
        put("Drain after", "Drainer après");
        put("Ticks between the pour and the pick-up (1-2: they catch fire, no lava stays)", "Ticks entre le versement et la reprise (1-2 : il prend feu, aucune lave ne reste)");
        put("Seconds between two drains", "Secondes entre deux drains");
        put("Web Clutch", "Clutch toile");
        put("Places a cobweb under you just before you land a big fall: the web cancels the fall damage (UHC tech).", "Pose une toile sous toi juste avant d'atterrir d'une grande chute : la toile annule les dégâts de chute (tech UHC).");
        // V147 UHC techniques
        put("Bow Aim", "Visée à l'arc");
        put("While you draw your bow, aims for the arrow's drop and the enemy's movement, then lets go at full draw (UHC).", "Pendant que tu bandes ton arc, vise en tenant compte de la chute de la flèche et du mouvement de l'ennemi, puis tire à pleine charge (UHC).");
        put("How much of the way to the target it turns each tick, in %", "Part du chemin vers la cible faite à chaque tick, en %");
        put("Degrees it may turn per tick", "Degrés qu'il peut tourner par tick");
        put("Only targets this close to your crosshair, in degrees", "Seulement les cibles aussi proches de ton viseur, en degrés");
        put("Auto release", "Tir auto");
        put("Let the arrow go at full draw once it is on target", "Lâche la flèche à pleine charge une fois sur la cible");
        put("Auto Crossbow", "Arbalète auto");
        put("Fires your loaded crossbow at the enemy on your crosshair at range, then back to your weapon; reloads when safe (UHC).", "Tire avec ton arbalète chargée sur l'ennemi dans ton viseur à distance, puis revient à ton arme ; recharge quand c'est calme (UHC).");
        put("Only beyond this distance, in blocks", "Seulement au-delà de cette distance, en blocs");
        put("Reload the crossbow when no enemy is within 10 blocks", "Recharge l'arbalète quand aucun ennemi n'est à moins de 10 blocs");
        put("Auto Shield", "Bouclier auto");
        put("Raises the shield in your offhand when an arrow is flying at you, then lowers it (UHC).", "Lève le bouclier de ta seconde main quand une flèche arrive sur toi, puis le baisse (UHC).");
        put("Warning time", "Temps d'alerte");
        put("Raise the shield this many ticks before the arrow arrives", "Lève le bouclier ce nombre de ticks avant que la flèche arrive");
        put("Hold", "Tenir");
        put("Keep it up this many ticks after the last arrow", "Le garde levé ce nombre de ticks après la dernière flèche");
        put("Auto Lava", "Lave auto");
        put("Pours your lava bucket on the closest enemy's feet, then scoops it back up (UHC).", "Verse ton seau de lave aux pieds de l'ennemi le plus proche, puis la reprend (UHC).");
        put("Pick up after", "Reprendre après");
        put("Ticks before taking the lava back (0 = leave it)", "Ticks avant de reprendre la lave (0 = la laisser)");
        put("Seconds between two pours", "Secondes entre deux versements");
        put("Web Breaker", "Coupe-toile");
        put("When you are stuck in a cobweb, swaps to your sword and cuts it, then back to your weapon (UHC).", "Quand tu es pris dans une toile d'araignée, prend ton épée et la coupe, puis revient à ton arme (UHC).");
        // V146 sword / SMP techniques
        put("Jump Reset", "Jump reset");
        put("Jumps the instant you get hit, cancelling most of the knockback so you stay in the fight (Sword, SMP).", "Saute à l'instant où tu prends un coup, ce qui annule l'essentiel du recul pour rester dans le combat (Sword, SMP).");
        put("Chance", "Chance");
        put("How often it jumps on a hit, in %", "À quelle fréquence il saute sur un coup, en %");
        put("Only when an enemy or hostile mob is this close, in blocks", "Seulement quand un ennemi ou un monstre hostile est à cette distance, en blocs");
        put("S-Tap", "S-tap");
        put("Taps back for a moment after each of your hits, to keep your spacing while your swing recharges (Sword, SMP).", "Recule un instant après chacun de tes coups, pour garder ta distance pendant que ton coup se recharge (Sword, SMP).");
        put("Ticks", "Ticks");
        put("How long the back key is held after a hit", "Combien de temps la touche reculer est tenue après un coup");
        put("Ticks after the hit before tapping back", "Ticks après le coup avant de reculer");
        put("Auto Strafe", "Strafe auto");
        put("Circles the enemy you fight by holding left or right and switching sides, so their aim has to chase you (Sword, SMP).", "Tourne autour de l'ennemi en tenant gauche ou droite et en changeant de côté, pour que sa visée doive te poursuivre (Sword, SMP).");
        put("Swap every", "Changer toutes les");
        put("Ticks before switching sides (a little random on top)", "Ticks avant de changer de côté (un peu d'aléatoire en plus)");
        put("Also around hostile mobs (monsters, the Practice dummy); never animals, villagers or pets", "Aussi autour des monstres hostiles (et du mannequin) ; jamais les animaux, villageois ni animaux apprivoisés");
        put("Pearl Escape", "Fuite à la perle");
        put("Out of totems and nearly dead with an enemy on you: throws a pearl away from them to get out (SMP).", "Plus de totems et presque mort avec un ennemi sur toi : lance une perle à l'opposé pour t'échapper (SMP).");
        put("Only without totems", "Seulement sans totem");
        put("Only once you have no totem left (a totem saves you anyway)", "Seulement quand tu n'as plus de totem (un totem te sauve de toute façon)");
        put("Throw angle", "Angle de lancer");
        put("How far up the pearl is thrown, in degrees above level (20-30 goes furthest)", "À quel point la perle est lancée vers le haut, en degrés (20-30 va le plus loin)");
        // V145 pearl catch
        put("Pearl Catch", "Pearl catch");
        put("Diagonal Pearl Catch", "Pearl catch en diagonale");
        put("Pearl straight up, wind charge at your feet: you fly into your own pearl for a huge height and mace smash (Mace kits).", "Perle vers le haut, charge de vent à tes pieds : tu montes dans ta propre perle pour une énorme hauteur et un écrasement à la masse (kits Mace).");
        put("Pearl forward at an angle, wind charge behind you: you fly into your own pearl and launch at the enemy (Mace kits).", "Perle vers l'avant en biais, charge de vent derrière toi : tu files dans ta propre perle et fonces sur l'ennemi (kits Mace).");
        put("Do it by itself in fights (Pearl Catch: an enemy in melee range; Diagonal: an enemy 8 to 20 blocks ahead of you)", "Le fait tout seul en combat (Pearl catch : un ennemi au corps à corps ; Diagonale : un ennemi de 8 à 20 blocs devant toi)");
        put("Angle", "Angle");
        put("Diagonal only: how far up the pearl goes, in degrees above level", "Diagonale seulement : à quel point la perle monte, en degrés au-dessus de l'horizontale");
        put("Wind delay", "Délai du vent");
        put("Ticks between the pearl and the wind charge (1-2 catches best)", "Ticks entre la perle et la charge de vent (1-2 rattrape le mieux)");
        put("Auto: seconds between two catches", "Auto : secondes entre deux catches");
        put("Auto: also hostile mobs (monsters, the Practice dummy); never animals, villagers or pets", "Auto : aussi les monstres hostiles (et le mannequin) ; jamais les animaux, villageois ni animaux apprivoisés");
        put("Pearl catch needs an ender pearl and a wind charge in your hotbar", "Le pearl catch demande une perle de l'Ender et une charge de vent dans ta barre");
        put("Pearl catch: stand on the ground with your pearl and wind charge ready", "Pearl catch : reste au sol avec ta perle et ta charge de vent prêtes");
        // V144 mace / spear / crystal techniques
        put("Breach Swap", "Breach swap");
        put("Your sword hit lands with your Breach mace swapped in the same tick: sword damage plus Breach (Mace kits).", "Ton coup d'épée part avec ta masse Percée échangée dans le même tick : dégâts de l'épée plus Percée (kits Mace).");
        put("Also on hostile mobs (monsters, the Practice dummy); never animals, villagers or pets", "Aussi sur les monstres hostiles (et le mannequin) ; jamais les animaux, villageois ni animaux apprivoisés");
        put("Any mace", "N'importe quelle masse");
        put("Use a mace without Breach too (its smash bonus when you fall)", "Utilise aussi une masse sans Percée (son bonus d'écrasement quand tu tombes)");
        put("Wind Landing", "Atterrissage au vent");
        put("Throws a wind charge at the ground just before you land a big fall: the burst cancels the fall damage (Mace kits).", "Lance une charge de vent au sol juste avant d'atterrir d'une grosse chute : la rafale annule les dégâts de chute (kits Mace).");
        put("Only for falls at least this high, in blocks", "Seulement pour les chutes d'au moins cette hauteur, en blocs");
        put("Slam range", "Portée d'écrasement");
        put("Leave the landing to your mace when an enemy is this close, in blocks (0 = never)", "Laisse l'atterrissage à ta masse quand un ennemi est à cette distance, en blocs (0 = jamais)");
        put("Wind Escape", "Fuite au vent");
        put("When you are low with an enemy on you, a wind charge at your feet launches you out of reach (Mace kits).", "Quand tu es bas avec un ennemi sur toi, une charge de vent à tes pieds te propulse hors de portée (kits Mace).");
        put("Escape under this much health (absorption counts)", "Fuit sous cette vie (l'absorption compte)");
        put("Seconds between two escapes", "Secondes entre deux fuites");
        put("Spear Poke", "Coup de lance");
        put("Swaps to your spear and jabs enemies just past sword reach, then back to your weapon (Spear Mace kit).", "Prend ta lance et frappe les ennemis juste hors de portée d'épée, puis revient à ton arme (kit Spear Mace).");
        put("Attack charge needed, in %", "Charge d'attaque nécessaire, en %");
        put("Hole Filler", "Bouche-trou");
        put("Fills the safe holes next to the enemy with obsidian so they cannot hide from your crystals (Crystal kit).", "Bouche à l'obsidienne les trous sûrs à côté de l'ennemi pour qu'il ne puisse pas s'y cacher de tes cristaux (kit Crystal).");
        put("Only with an enemy this close to you, in blocks", "Seulement avec un ennemi à cette distance de toi, en blocs");
        put("Around enemy", "Autour de l'ennemi");
        put("Fill holes this close to the enemy, in blocks", "Bouche les trous à cette distance de l'ennemi, en blocs");
        put("Ticks between two fills", "Ticks entre deux remplissages");
        put("Auto City", "City auto");
        put("Mines a wall of the enemy's hole or surround and crystals them through the gap (Crystal kit).", "Mine un mur du trou ou du surround de l'ennemi et le cristallise par la brèche (kit Crystal).");
        put("Skip a gap whose crystal would hurt you more than this", "Ignore une brèche dont le cristal te ferait plus de dégâts que ça");
        // V143 PvP techniques
        put("Hit Crystal", "Hit crystal");
        put("After your hit on a player, places a crystal by their feet and pops it at once (obsidian first if needed). Crystal kit.", "Après ton coup sur un joueur, pose un cristal à ses pieds et le fait exploser aussitôt (obsidienne d'abord si besoin). Kit Crystal.");
        put("Only spots that deal at least this much to them", "Seulement les endroits qui lui font au moins autant de dégâts");
        put("Skip spots that would hurt you more than this", "Ignore les endroits qui te feraient plus de dégâts que ça");
        put("Place obsidian", "Poser de l'obsidienne");
        put("Put obsidian down first when there is no obsidian or bedrock to use", "Pose d'abord de l'obsidienne quand il n'y a ni obsidienne ni bedrock à utiliser");
        put("Also after hits on hostile mobs (monsters, the Practice dummy); never animals, villagers or pets", "Aussi après un coup sur un monstre hostile (et le mannequin) ; jamais les animaux, villageois ni animaux apprivoisés");
        put("Back to your weapon when the combo is done", "Revient à ton arme quand le combo est fini");
        put("Surround", "Surround");
        put("Puts obsidian on the four sides of your feet when you stop to fight, and back after it is blown up (Crystal kit).", "Pose de l'obsidienne sur les quatre côtés de tes pieds quand tu t'arrêtes pour combattre, et la remet après une explosion (kit Crystal).");
        put("Only when still", "Seulement immobile");
        put("Only while you stand still (moving keeps your hands free)", "Seulement quand tu ne bouges pas (en mouvement tes mains restent libres)");
        put("Enemy range", "Portée ennemi");
        put("Only with an enemy this close, in blocks (0 = always)", "Seulement avec un ennemi à cette distance, en blocs (0 = toujours)");
        put("How many sides it may place each tick", "Combien de côtés il peut poser par tick");
        put("Sprint Reset", "Reset de sprint");
        put("W-taps for you: sprints again right after each hit, so every hit gets the sprint knockback.", "Fait le W-tap pour toi : resprinte juste après chaque coup, pour que chaque coup ait le recul du sprint.");
        put("Ticks without sprint after a hit (1 = a quick W-tap)", "Ticks sans sprint après un coup (1 = un W-tap rapide)");
        put("Crit Jump", "Saut critique");
        put("Jumps when an enemy is in reach and your swing is almost charged, so you hit on the way down for a critical.", "Saute quand un ennemi est à portée et ton coup presque chargé, pour frapper en retombant et faire un critique.");
        put("Jump once the swing is this charged, in % (the fall takes ~6 ticks)", "Saute quand le coup est chargé à ce point, en % (la chute dure ~6 ticks)");
        put("Only with the enemy this close, in blocks", "Seulement avec l'ennemi à cette distance, en blocs");
        put("Also for hostile mobs (monsters, the Practice dummy); never animals, villagers or pets", "Aussi pour les monstres hostiles (et le mannequin) ; jamais les animaux, villageois ni animaux apprivoisés");
        put("Auto Rod", "Canne auto");
        put("Casts your fishing rod at the enemy you look at when they are a few blocks away, then back to your sword (UHC kit).", "Lance ta canne à pêche sur l'ennemi que tu regardes quand il est à quelques blocs, puis revient à ton épée (kit UHC).");
        put("Min distance", "Distance min");
        put("Only beyond this distance (closer, the sword is better), in blocks", "Seulement au-delà de cette distance (plus près, l'épée est meilleure), en blocs");
        put("How close to your crosshair they must be, in degrees", "À quel point il doit être proche de ton viseur, en degrés");
        put("Ticks between two casts", "Ticks entre deux lancers");
        put("Also hostile mobs (monsters, the Practice dummy); never animals, villagers or pets", "Aussi les monstres hostiles (et le mannequin) ; jamais les animaux, villageois ni animaux apprivoisés");
        put("Crits only", "Critiques seulement");
        put("In the air, wait for the fall so the hit is a critical (x1.5); with Crit Jump on, it also waits for the jump", "En l'air, attend la chute pour que le coup soit critique (x1,5) ; avec Saut critique, attend aussi le saut");
        // V142 mobs
        put("Also assist towards hostile mobs (monsters, the Practice dummy); never animals, villagers or pets", "Aide aussi à viser les monstres hostiles (et le mannequin d'entraînement) ; jamais les animaux, villageois ni animaux apprivoisés");
        put("Also hit hostile mobs (monsters, the Practice dummy); never animals, villagers or pets", "Frappe aussi les monstres hostiles (et le mannequin d'entraînement) ; jamais les animaux, villageois ni animaux apprivoisés");
        put("Also target hostile mobs (monsters, the Practice duel bot); never animals, villagers or pets", "Vise aussi les monstres hostiles (et le bot de duel d'entraînement) ; jamais les animaux, villageois ni animaux apprivoisés");
        put("Also target hostile mobs (monsters, the Practice dummy); never animals, villagers or pets", "Vise aussi les monstres hostiles (et le mannequin d'entraînement) ; jamais les animaux, villageois ni animaux apprivoisés");
        put("Also web hostile mobs (monsters, the Practice dummy); never animals, villagers or pets", "Pose aussi des toiles sur les monstres hostiles (et le mannequin) ; jamais les animaux, villageois ni animaux apprivoisés");
        // V141 Kit Giver
        put("Kit Giver", "Donneur de kit");
        put("Gives you a full Sword, Crystal, Mace, Spear Mace, SMP or UHC kit (singleplayer, or servers where you are op).", "Te donne un kit Sword, Crystal, Mace, Spear Mace, SMP ou UHC complet (solo, ou serveurs où tu es op).");
        put("Which kit Give kit hands out", "Le kit que Donner le kit distribue");
        put("Clear first", "Vider d'abord");
        put("Empty your inventory before giving the kit", "Vide ton inventaire avant de donner le kit");
        put("Load config", "Charger la config");
        put("Also load the matching Kit config", "Charge aussi la config de kit correspondante");
        put("Give kit", "Donner le kit");
        put("Give the chosen kit now", "Donne le kit choisi maintenant");
        put("%s kit given", "Kit %s donné");
        put("%s kit given, but %d item(s) failed (see the game log)", "Kit %s donné, mais %d objet(s) ont échoué (voir le journal du jeu)");
        put("%s kit sent to the server (it only works if you are op here)", "Kit %s envoyé au serveur (ça ne marche que si tu es op ici)");
        put("No kit called %s (Sword, Crystal, Mace, Spear Mace, SMP, UHC)", "Aucun kit nommé %s (Sword, Crystal, Mace, Spear Mace, SMP, UHC)");
        // V140 kit modules in fights
        put("Double below", "Double sous");
        put("Throw two Healing splashes in a row under this much health", "Lance deux potions de soin d'affilée sous cette vie");
        put("Re-apply Strength, Speed and Fire Resistance when they wear off", "Remet Force, Vitesse et Résistance au feu quand elles s'arrêtent");
        put("Re-apply a buff when it has this many seconds left", "Remet un bonus quand il lui reste ce nombre de secondes");
        put("Drink buffs", "Boire les bonus");
        put("Drink buff potions too, when no enemy is close", "Boit aussi les potions de bonus, quand aucun ennemi n'est proche");
        put("Drink safe distance", "Distance pour boire");
        put("Only drink with no enemy closer than this, in blocks", "Ne boit que si aucun ennemi n'est plus proche que ça, en blocs");
        put("Attack charge needed before the axe hit, in % (0 = at once: any axe hit disables the shield)", "Charge d'attaque avant le coup de hache, en % (0 = tout de suite : n'importe quel coup de hache désactive le bouclier)");
        put("Only within this distance, in blocks", "Seulement à cette distance, en blocs");
        put("Only when they rush", "Seulement s'il fonce");
        put("Only web enemies moving towards you (or standing in reach)", "Ne pose une toile que sur les ennemis qui foncent vers toi (ou immobiles à portée)");
        put("Leave the hands to healing under this much health", "Laisse les mains au soin sous cette vie");
        // V139 Auto Kit
        put("Auto Kit", "Kit auto");
        put("Sees which PvP kit is in your inventory (Sword, Crystal, Mace, Spear Mace, SMP, UHC) and loads its config by itself.", "Voit quel kit PvP est dans ton inventaire (Sword, Crystal, Mace, Spear Mace, SMP, UHC) et charge sa config tout seul.");
        put("Announce", "Annoncer");
        put("Say in chat which kit config was loaded", "Dit dans le chat quelle config de kit a été chargée");
        put("%s detected: its config is loaded", "%s détecté : sa config est chargée");
        put("%s detected, but the config \"%s\" is missing", "%s détecté, mais la config « %s » n'existe pas");
        // V138 kit configs + kit modules
        put("Auto Pot", "Potions auto");
        put("Throws Healing splashes when you are low and keeps Strength, Speed and Fire Resistance up (SMP kit).", "Lance des potions de soin quand tu es bas et garde Force, Vitesse et Résistance au feu actives (kit SMP).");
        put("Heal below", "Soigner sous");
        put("Throw a Healing splash under this much health (20 = full)", "Lance une potion de soin sous cette vie (20 = pleine)");
        put("Buffs", "Bonus");
        put("Re-throw Strength, Speed and Fire Resistance when they wear off", "Relance Force, Vitesse et Résistance au feu quand elles s'arrêtent");
        put("Refresh at", "Relancer à");
        put("Re-throw a buff when it has this many seconds left", "Relance un bonus quand il lui reste ce nombre de secondes");
        put("Ticks between two throws", "Ticks entre deux lancers");
        put("Go back to the slot you held", "Revient à l'emplacement que tu tenais");
        put("Shield Breaker", "Brise-bouclier");
        put("Swaps to your axe and hits when the player you aim at blocks with a shield, disabling it for 5 seconds.", "Prend ta hache et frappe quand le joueur visé bloque avec un bouclier, ce qui le désactive 5 secondes.");
        put("Go back to your weapon after the hit", "Revient à ton arme après le coup");
        put("Charge", "Charge");
        put("Attack charge needed before hitting, in % (axes need a full swing to stun)", "Charge d'attaque nécessaire avant de frapper, en % (la hache doit être chargée pour assommer le bouclier)");
        put("Auto XP", "XP auto");
        put("Throws XP bottles at your feet to repair Mending armour when it is worn down and nobody is close (SMP kit).", "Lance des fioles d'XP à tes pieds pour réparer l'armure Raccommodage quand elle est usée et que personne n'est proche (kit SMP).");
        put("Repair below", "Réparer sous");
        put("Start when a Mending armour piece is under this durability, in %", "Commence quand une pièce Raccommodage passe sous cette durabilité, en %");
        put("Safe distance", "Distance de sécurité");
        put("Only while no enemy is closer than this, in blocks", "Seulement si aucun ennemi n'est plus proche que ça, en blocs");
        put("Bottles per tick", "Fioles par tick");
        put("How fast to throw", "Vitesse de lancer");
        put("MLG Water", "MLG eau");
        put("Places your water bucket just before you hit the ground on a big fall, then picks it back up (UHC kit).", "Pose ton seau d'eau juste avant de toucher le sol lors d'une grosse chute, puis le reprend (kit UHC).");
        put("Only for falls at least this high, in blocks (3 already hurts)", "Seulement pour les chutes d'au moins cette hauteur, en blocs (3 fait déjà mal)");
        put("Pick back up", "Reprendre");
        put("Take the water back into the bucket after landing", "Reprend l'eau dans le seau après l'atterrissage");
        put("Put out fire", "Éteindre le feu");
        put("Also use the water when you burn (not with Fire Resistance)", "Utilise aussi l'eau quand tu brûles (pas avec Résistance au feu)");
        put("Auto Web", "Toile auto");
        put("Places a cobweb on the closest enemy's feet when they come in reach (UHC kit).", "Pose une toile d'araignée aux pieds de l'ennemi le plus proche quand il est à portée (kit UHC).");
        put("Reach to the enemy's feet, in blocks", "Portée jusqu'aux pieds de l'ennemi, en blocs");
        put("Ticks between two webs", "Ticks entre deux toiles");
        // V137 Koan
        put("Koan", "Koan");
        put("ZenClient's AI assistant: ask anything about what you are doing. It goes through the Prismatica hub, like ARCHI.", "L'assistant IA de ZenClient : demande-lui n'importe quoi sur ce que tu fais. Il passe par le hub Prismatica, comme ARCHI.");
        put("What the assistant is called (the AI uses it too)", "Le nom de l'assistant (l'IA l'utilise aussi)");
        put("Hub", "Hub");
        put("Hub address (host:port). Empty: the same hub as Prismatica", "Adresse du hub (hôte:port). Vide : le même hub que Prismatica");
        put("Voice", "Voix");
        put("Answers are spoken with the hub's voice", "Les réponses sont lues avec la voix du hub");
        put("Copy to chat", "Copier dans le chat");
        put("Also write each answer in your chat (only you see it)", "Écrit aussi chaque réponse dans ton chat (toi seul la vois)");
        put("Ask", "Demander");
        put("Open the question box", "Ouvre la boîte de question");
        put("%s can't reach the hub at %s. Is Hub Prismatica running?", "%s n'arrive pas à joindre le hub à %s. Hub Prismatica est-il lancé ?");
        put("The hub turned you away (%s)", "Le hub t'a refusé (%s)");
        put("other protocol version", "autre version du protocole");
        put("No answer from the hub in time", "Pas de réponse du hub à temps");
        put("The hub has no AI key (gemini_api_key in hub.properties)", "Le hub n'a pas de clé IA (gemini_api_key dans hub.properties)");
        put("The hub's local AI (Ollama) does not answer", "L'IA locale du hub (Ollama) ne répond pas");
        put("Too many questions: wait a few minutes", "Trop de questions : attends quelques minutes");
        put("%s is still thinking about your last question", "%s réfléchit encore à ta dernière question");
        put("The AI is busy right now: try again in a moment", "L'IA est très demandée : réessaie dans un instant");
        put("%s would rather not answer that", "%s préfère ne pas répondre à ça");
        put("Something went wrong with the answer", "Un problème est survenu avec la réponse");
        put("thinking", "réfléchit");
        put("Answers show here", "Les réponses s'affichent ici");
        put("Ask %s anything...", "Demande n'importe quoi à %s...");
        put("Linked to the hub (%s)", "Relié au hub (%s)");
        put("Linked to the hub through Prismatica", "Relié au hub par Prismatica");
        put("Waiting for Prismatica's hub link...", "En attente du lien de Prismatica avec le hub...");
        put("Prismatica's hub link is switched off in Prismatica's settings", "Le lien avec le hub est coupé dans les réglages de Prismatica");
        put("Linking to the hub...", "Connexion au hub...");
        put("The hub refused this account (%s)", "Le hub a refusé ce compte (%s)");
        put("Hub not reachable at %s", "Hub injoignable à %s");
        // V136
        put("Auto Bridge", "Pont auto");
        put("Places blocks under you as you walk off edges, so you bridge just by walking. Anticheats flag it.", "Pose des blocs sous toi quand tu marches dans le vide : tu fais un pont rien qu'en marchant. Les anticheats le détectent.");
        put("Switch to blocks", "Prendre des blocs");
        put("Pick a block stack from your hotbar when your hand holds something else", "Prend une pile de blocs de ta barre quand ta main tient autre chose");
        put("Tower", "Tour");
        put("Hold jump while standing still to build straight up", "Maintiens saut sans bouger pour monter tout droit");
        put("Only while sneaking", "Seulement accroupi");
        put("Only bridge while you hold sneak", "Ne fait le pont que quand tu t'accroupis");
        put("How many blocks it may place each tick (2 keeps up with sprinting)", "Combien de blocs il peut poser par tick (2 suit le sprint)");
        put("No blocks in your hotbar", "Pas de blocs dans ta barre");
        // V135 Bed Wars
        put("Bed Wars", "Bed Wars");
        put("Bed ESP", "ESP des lits");
        put("Every bed in its team colour through walls, with its distance. Yours is marked.", "Chaque lit dans la couleur de son équipe à travers les murs, avec sa distance. Le tien est marqué.");
        put("Team and distance above each bed", "Équipe et distance au-dessus de chaque lit");
        put("Show yours", "Afficher le tien");
        put("Also box your own bed", "Encadre aussi ton propre lit");
        put("YOUR BED", "TON LIT");
        put("%s bed", "Lit %s");
        put("Team ESP", "ESP des équipes");
        put("Every player boxed in their team colour, so you can tell teams apart at a glance.", "Chaque joueur encadré dans la couleur de son équipe, pour distinguer les équipes d'un coup d'œil.");
        put("Teammates", "Coéquipiers");
        put("Also box your own team", "Encadre aussi ta propre équipe");
        put("Name, health and distance", "Nom, vie et distance");
        put("Generator ESP", "ESP des générateurs");
        put("Diamond and emerald generators through walls, with tier and seconds until the next drop.", "Générateurs de diamants et d'émeraudes à travers les murs, avec le niveau et les secondes avant le prochain drop.");
        put("Resource ESP", "ESP des ressources");
        put("Dropped iron, gold, diamonds and emeralds, with how many are in each pile.", "Fer, or, diamants et émeraudes au sol, avec la quantité de chaque tas.");
        put("Show dropped iron", "Afficher le fer au sol");
        put("Show dropped gold", "Afficher l'or au sol");
        put("Fireball Warning", "Alerte boule de feu");
        put("Boxes every fireball and warns you, with a sound, when one is flying at you.", "Encadre chaque boule de feu et t'avertit, avec un son, quand une fonce sur toi.");
        put("A ping when a fireball heads your way", "Un son quand une boule de feu arrive vers toi");
        put("FIREBALL", "BOULE DE FEU");
        put("FIREBALL INCOMING · %dm", "BOULE DE FEU EN APPROCHE · %dm");
        put("TNT Warning", "Alerte TNT");
        put("Lit TNT with its fuse time, and a warning when one is close enough to blow you up.", "La TNT allumée avec son temps de mèche, et une alerte quand elle est assez proche pour te faire exploser.");
        put("Danger range", "Distance de danger");
        put("Warn when lit TNT is this close, in blocks", "Alerte quand la TNT allumée est à cette distance, en blocs");
        put("A ping when lit TNT lands near you", "Un son quand de la TNT allumée tombe près de toi");
        put("TNT %ss · %dm · MOVE", "TNT %ss · %dm · BOUGE");
        put("Invis Detector", "Détecteur d'invisibles");
        put("Boxes enemies who drank invisibility and tells you when one is near.", "Encadre les ennemis qui ont bu une potion d'invisibilité et te prévient quand l'un d'eux est proche.");
        put("INVISIBLE %s", "INVISIBLE %s");
        put("Invisible enemy", "Ennemi invisible");
        put("%s is invisible, %dm away", "%s est invisible, à %dm");
        put("Bed Defense", "Défense du lit");
        put("Shows what your bed is covered with (wool, wood, end stone, obsidian...) and how many sides are still open.", "Montre de quoi ton lit est recouvert (laine, bois, pierre de l'End, obsidienne...) et combien de côtés sont encore ouverts.");
        put("GONE", "DÉTRUIT");
        put("not found yet", "pas encore trouvé");
        put("Open sides", "Côtés ouverts");
        put("Wool", "Laine");
        put("Clay", "Argile");
        put("Wood", "Bois");
        put("End stone", "Pierre de l'End");
        put("Glass", "Verre");
        put("Bed Alarm", "Alarme du lit");
        put("Rings and warns you when an enemy gets close to your bed.", "Sonne et te prévient quand un ennemi s'approche de ton lit.");
        put("How close to your bed an enemy must be, in blocks", "Distance à ton lit à partir de laquelle un ennemi déclenche l'alarme, en blocs");
        put("%s IS AT YOUR BED · %dm", "%s EST À TON LIT · %dm");
        put("%s is %dm from your bed", "%s est à %dm de ton lit");
        put("Enemy Gear", "Équipement ennemi");
        put("Lists the closest enemies with their armour tier and weapon.", "Liste les ennemis les plus proches avec leur niveau d'armure et leur arme.");
        put("How many enemies to list", "Nombre d'ennemis à lister");
        put("Enemies", "Ennemis");
        put("No enemy near", "Aucun ennemi proche");
        put("hand", "main");
        put("sword", "épée");
        put("axe", "hache");
        put("Leather", "Cuir");
        put("Chain", "Mailles");
        put("Iron", "Fer");
        put("Diamond", "Diamant");
        put("Netherite", "Netherite");
        put("Resource Counter", "Compteur de ressources");
        put("Your iron, gold, diamonds and emeralds on screen, so you never open your inventory to count.", "Ton fer, ton or, tes diamants et tes émeraudes à l'écran, sans ouvrir ton inventaire pour compter.");
        put("Resources", "Ressources");
        put("Gold", "Or");
        put("Diamonds", "Diamants");
        put("Emeralds", "Émeraudes");
        put("Emerald", "Émeraude");
        put("Generator Timers", "Minuteurs des générateurs");
        put("Seconds until the nearest diamond and emerald drops, and when the generators upgrade.", "Secondes avant le prochain diamant et la prochaine émeraude, et quand les générateurs s'améliorent.");
        put("Generators", "Générateurs");
        put("No generator in sight", "Aucun générateur en vue");
        put("Team Status", "État des équipes");
        put("Every team's bed and players left, read from the sidebar, in one small panel.", "Le lit et les joueurs restants de chaque équipe, lus dans le tableau latéral, dans un petit panneau.");
        put("bed alive", "lit intact");
        put("no bed · %s left", "sans lit · %s restants");
        put("out", "éliminée");
        put("you", "toi");
        put("No teams on the sidebar", "Aucune équipe dans le tableau");
        put("Teams · %d in", "Équipes · %d en jeu");
        put("Red", "Rouge");
        put("Blue", "Bleu");
        put("Green", "Vert");
        put("Yellow", "Jaune");
        put("Aqua", "Cyan");
        put("White", "Blanc");
        put("Pink", "Rose");
        put("Gray", "Gris");
        put("Kill Tracker", "Suivi des kills");
        put("Your kills, final kills, deaths and beds broken this game, from the chat.", "Tes kills, kills finaux, morts et lits détruits pendant la partie, d'après le chat.");
        put("This game", "Cette partie");
        put("Kills", "Kills");
        put("Final kills", "Kills finaux");
        put("Shop Calculator", "Calculateur de boutique");
        put("How many wool, swords, armour, fireballs, TNT and pearls your resources can buy right now.", "Combien de laine, d'épées, d'armures, de boules de feu, de TNT et de perles tu peux acheter maintenant.");
        put("You can buy", "Tu peux acheter");
        put("Nothing yet: go farm", "Rien pour l'instant : va farmer");
        put("Wool x16", "Laine x16");
        put("End stone x12", "Pierre de l'End x12");
        put("Wood x16", "Bois x16");
        put("Obsidian x4", "Obsidienne x4");
        put("Stone sword", "Épée en pierre");
        put("Iron sword", "Épée en fer");
        put("Diamond sword", "Épée en diamant");
        put("Chain armour", "Armure en mailles");
        put("Iron armour", "Armure en fer");
        put("Diamond armour", "Armure en diamant");
        put("Golden apple", "Pomme dorée");
        put("Ender pearl", "Perle de l'Ender");
        put("Upgrade Tracker", "Suivi des améliorations");
        put("Your team's upgrades and traps this game, and who bought them.", "Les améliorations et pièges de ton équipe pendant la partie, et qui les a achetés.");
        put("Team upgrades", "Améliorations d'équipe");
        put("No upgrade yet", "Aucune amélioration");
        put("Game Timer", "Chrono de partie");
        put("Time since the game started and the next event from the sidebar (upgrades, bed gone, sudden death).", "Temps depuis le début de la partie et le prochain événement du tableau (améliorations, lits détruits, mort subite).");
        put("Game", "Partie");
        put("Auto GG", "GG auto");
        put("Says gg in chat once when the game ends.", "Écrit gg dans le chat une fois à la fin de la partie.");
        put("What to say when the game ends", "Ce qu'il faut écrire à la fin de la partie");
        put("Seconds after the end before sending it", "Secondes après la fin avant de l'envoyer");
        put("Hotbar Refill", "Recharge de la barre");
        put("When the blocks in your hand run out, the same blocks from your inventory slide into that slot.", "Quand les blocs en main sont épuisés, les mêmes blocs de ton inventaire prennent leur place.");
        put("Blocks only", "Blocs seulement");
        put("Only refill blocks (wool, end stone, wood...)", "Ne recharge que les blocs (laine, pierre de l'End, bois...)");
        put("Low Blocks Warning", "Alerte blocs bas");
        put("Warns you when you are about to run out of blocks.", "Te prévient quand tu vas manquer de blocs.");
        put("Warn when you have fewer blocks than this", "Alerte quand tu as moins de blocs que ça");
        put("Low on blocks", "Peu de blocs");
        put("%d blocks left", "%d blocs restants");
        put("Bridge Assist", "Aide au pont");
        put("You can't walk off the edge while holding blocks and looking down, so bridging is safe at full speed.", "Impossible de tomber du bord en tenant des blocs et en regardant en bas : les ponts se font en sécurité à pleine vitesse.");
        put("Look down", "Regard vers le bas");
        put("How far down you must look (degrees) for it to work", "À quel point tu dois regarder vers le bas (degrés) pour que ça marche");
        put("Void Warning", "Alerte vide");
        put("Warns you with a sound when you are falling into, or running towards, the void.", "Te prévient avec un son quand tu tombes dans le vide ou cours vers lui.");
        put("Edge warning", "Alerte de bord");
        put("Also warn while you sprint towards the void", "Alerte aussi quand tu sprintes vers le vide");
        put("VOID BELOW YOU", "VIDE SOUS TOI");
        put("VOID AHEAD", "VIDE DEVANT");
        put("Respawn Timer", "Chrono de réapparition");
        put("A big countdown on screen while you wait to respawn.", "Un grand compte à rebours à l'écran pendant que tu attends de réapparaître.");
        put("Respawning in %s", "Réapparition dans %s");
        // V134
        put("%s hit an error and was switched off (%s). Details are in the game log.", "%s a eu une erreur et s'est éteint (%s). Détails dans le journal du jeu.");
        put("%s has no key now", "%s n'a plus de touche");
        put("No saved config yet: /zen config save <name>", "Aucune config enregistrée : /zen config save <nom>");
        put("Configs: %s", "Configs : %s");
        put("No config called %s", "Aucune config nommée %s");
        put("Config code copied (%d characters). Send it to a friend: they use /zen code paste", "Code de config copié (%d caractères). Envoie-le à un ami : il utilise /zen code paste");
        put("Checking for a newer ZenClient...", "Recherche d'un ZenClient plus récent...");
        put("is on", "est activé");
        put("is off", "est désactivé");
        put("No module called %s (/zen list shows them all)", "Aucun module nommé %s (/zen list les montre tous)");
        put("Unknown key %s (examples: r, f6, rshift, kp.1)", "Touche inconnue %s (exemples : r, f6, rshift, kp.1)");
        put("%s is now on %s", "%s est maintenant sur %s");
        put("%d on: %s", "%d actifs : %s");
        put("%d modules: %s", "%d modules : %s");
        put("Config code applied", "Code de config appliqué");
        put("That is not a ZenClient config code (they start with ZEN1:)", "Ce n'est pas un code de config ZenClient (ils commencent par ZEN1:)");
        put("Copy your whole setup as a code to send to a friend", "Copie toute ta config en code à envoyer à un ami");
        put("Apply a config code a friend sent you (from the clipboard)", "Applique un code de config envoyé par un ami (depuis le presse-papiers)");
        put("Could not make a code", "Impossible de créer le code");
        put("Config code copied: paste it to a friend", "Code de config copié : colle-le à un ami");
        put("No config code in the clipboard (they start with ZEN1:)", "Pas de code de config dans le presse-papiers (ils commencent par ZEN1:)");
        put("added to Favourites", "ajouté aux favoris");
        put("removed from Favourites", "retiré des favoris");
        put("Recent", "Récents");
        put("Recently", "Récemment");
        put("Switched", "Changés");
        put("Nothing switched yet this session.", "Rien n'a encore été changé cette session.");
        put("No favourites yet: click the star on a module to pin it here.", "Pas encore de favoris : clique sur l'étoile d'un module pour l'épingler ici.");
        put("No favourite matches that search.", "Aucun favori ne correspond à cette recherche.");
        put("No recent module matches that search.", "Aucun module récent ne correspond à cette recherche.");
        put("Remove from Favourites", "Retirer des favoris");
        put("Add to Favourites", "Ajouter aux favoris");
        put("HUD layout", "Disposition du HUD");
        put("Drag, resize and snap every HUD element on screen", "Déplace, redimensionne et aligne chaque élément du HUD");
        put("Install a newer ZenClient from the update folder when you close the game", "Installe un ZenClient plus récent depuis le dossier de mise à jour quand tu fermes le jeu");
        put("Updates", "Mises à jour");
        put("You run V%d. Looks in the update folder for a newer jar", "Tu utilises la V%d. Cherche un jar plus récent dans le dossier de mise à jour");
        put("Check now", "Vérifier");
        put("Checking the update folder... the answer shows in chat", "Vérification du dossier de mise à jour... la réponse s'affiche dans le chat");
        put("V%d ready · installs when you close the game", "V%d prête · s'installe quand tu fermes le jeu");
        put("Reset all", "Tout réinitialiser");
        put("No HUD element is on: switch some on in the HUD category, then come back", "Aucun élément du HUD n'est actif : allumes-en dans la catégorie HUD, puis reviens");
        put("Drag to move (Shift: no snapping) · wheel to resize · right click resets · arrows nudge · Esc when done", "Glisse pour déplacer (Maj : sans aimant) · molette pour la taille · clic droit pour réinitialiser · flèches pour ajuster · Échap pour finir");
        put("Movement", "Mouvement");
        put("Auto Sprint", "Sprint auto");
        put("Sprints for you whenever you walk forwards, so you never have to hold the sprint key.", "Sprinte pour toi dès que tu avances, plus besoin de tenir la touche de sprint.");
        put("Keep while eating", "Garder en mangeant");
        put("Stay sprinting while you eat, drink or block (vanilla stops you)", "Continue de sprinter en mangeant, buvant ou bloquant (le jeu normal t'arrête)");
        put("Step", "Marche");
        put("Walk up full blocks without jumping. The server sees you rise without a jump, so anticheats flag it.", "Monte des blocs entiers sans sauter. Le serveur te voit monter sans saut, donc les anticheats le détectent.");
        put("How high you can walk up without jumping, in blocks (vanilla 0.6)", "Hauteur que tu peux monter sans sauter, en blocs (normal : 0,6)");
        put("Not while sneaking", "Pas en s'accroupissant");
        put("Sneak to walk normally (handy at edges)", "Accroupis-toi pour marcher normalement (pratique au bord)");
        put("Safe Walk", "Marche sûre");
        put("You can't walk off edges, like when sneaking, but at full speed. Great for bridging.", "Impossible de tomber des bords, comme accroupi, mais à pleine vitesse. Idéal pour construire des ponts.");
        put("Elytra Boost", "Boost d'élytres");
        put("Fires a firework rocket from your hotbar when your elytra flight slows down.", "Tire une fusée de ta barre d'action quand ton vol en élytres ralentit.");
        put("Min speed", "Vitesse min");
        put("Use a rocket when you fly slower than this, in blocks per second", "Utilise une fusée quand tu voles moins vite que ça, en blocs par seconde");
        put("Seconds to wait between two rockets", "Secondes d'attente entre deux fusées");
        put("Only holding forward", "Seulement en avançant");
        put("Only boost while you hold the forward key", "Booste seulement quand tu tiens la touche avancer");
        // V133 signature styles
        put("Orbit", "Orbite");
        put("Deck", "Paquet");
        put("Pulse", "Pouls");
        put("Presets", "Préréglages");
        put("Spotlight Tilt", "Projecteur");
        put("Live Preview", "Aperçu en direct");
        put("Island", "Île");
        put("Focus", "Focus");
        put("%d modules on", "%d modules actifs");
        put("PvP", "PvP");
        put("Mining", "Minage");
        put("Base hunt", "Chasse aux bases");
        put("AFK farm", "Farm AFK");
        put("Totem, crystals, anchors, armour and safe holes", "Totem, cristaux, ancres, armure et trous sûrs");
        put("Find ores, keep your tools and food topped up", "Trouve les minerais, garde outils et nourriture à jour");
        put("Stashes, tracers, new chunks and base finds", "Stashs, traceurs, nouveaux chunks et bases trouvées");
        put("Sell your farm loot, eat and stay alive", "Vend le butin de ta farm, mange et reste en vie");
        put("already loaded", "déjà chargé");
        put("%d modules switched", "%d modules changés");
        put("LIVE PREVIEW", "APERÇU EN DIRECT");
        put("bedrock", "bedrock");
        put("Click to switch it on or off", "Clique pour l'allumer ou l'éteindre");
        put("Running", "Actif");
        put("Switch on", "Allumer");
        put("Arrow keys: next / previous module", "Flèches : module suivant / précédent");
        // V120
        put("Release", "Version");
        put("Modules", "Modules");
        put("General", "Général");
        put("Settings", "Réglages");
        put("Theme", "Thème");
        put("Configs", "Configs");
        put("Friends", "Amis");
        put("Keybinds", "Touches");
        put("Search modules", "Chercher un module");
        put("Search", "Recherche");
        put("Client", "Client");
        put("Your", "Ton");
        put("Saved", "Sauvé");
        put("All", "Tous");
        put("Enabled", "Actifs");
        put("%d modules · %d enabled", "%d modules · %d actifs");
        put("How ZenClient behaves", "Comment ZenClient se comporte");
        put("Colours and look of the menu", "Couleurs et look du menu");
        put("%d saved · click Load to switch", "%d sauvées · clique Charger pour changer");
        put("%d friends · never targeted by combat modules", "%d amis · jamais visés par les modules de combat");
        put("%d keys bound · click one, then press a key (Esc clears)", "%d touches · clique, puis appuie sur une touche (Échap efface)");
        put("Nothing on here yet. Flip a switch under All.", "Rien d'actif ici. Active un module dans Tous.");
        put("No module matches that search.", "Aucun module ne correspond.");
        put("Press a key...", "Appuie sur une touche...");
        put("None", "Aucune");
        put("Run", "Lancer");
        put("Language", "Langue");
        put("Language of the menus and messages", "Langue des menus et des messages");
        put("Menu size", "Taille du menu");
        put("Size of this menu on your screen", "Taille de ce menu à l'écran");
        put("Small", "Petit");
        put("Normal", "Normal");
        put("Large", "Grand");
        put("Huge", "Énorme");
        put("Everything in the menu moves smoothly (off: instant)", "Tout bouge en douceur dans le menu (off : instantané)");
        put("Safeguards", "Sécurités");
        put("Self-protection checks in Auto Sell, Anchor Aura and Crystal Aura", "Protections dans Auto Sell, Anchor Aura et Crystal Aura");
        put("Safeguards ON", "Sécurités ON");
        put("Safeguards OFF: be careful", "Sécurités OFF : attention");
        put("Module list", "Liste des modules");
        put("List the modules that are on, at the top right of the screen", "Liste les modules actifs en haut à droite de l'écran");
        put("Reload", "Recharger");
        put("Reload ZenClient's files (themes, lists, waypoints)", "Recharge les fichiers de ZenClient (thèmes, listes, points)");
        put("Reloaded", "Rechargé");
        put("Panel opacity", "Opacité du panneau");
        put("How much of the game shows through the menu", "À quel point on voit le jeu à travers le menu");
        put("Theme preset", "Thème de base");
        put("Switch between the saved themes", "Passe d'un thème sauvé à l'autre");
        put("Edit colours", "Modifier les couleurs");
        put("Change every colour of the current theme", "Change chaque couleur du thème actuel");
        put("Open", "Ouvrir");
        put("Accent colour", "Couleur d'accent");
        put("Used for highlights, switches, sliders and the glow", "Pour les surlignages, interrupteurs, curseurs et la lueur");
        put("Electric", "Électrique");
        put("Sky", "Ciel");
        put("Periwinkle", "Pervenche");
        put("Mint", "Menthe");
        put("Rose", "Rose");
        put("Amber", "Ambre");
        put("Save current", "Sauver l'actuelle");
        put("Share...", "Partager...");
        put("Copy a config as a code, or paste one from a friend", "Copie une config en code, ou colle celle d'un ami");
        put("Name a new config", "Nomme une nouvelle config");
        put("Loaded this session", "Chargée cette session");
        put("Saved config", "Config sauvée");
        put("Load", "Charger");
        put("Active", "Active");
        put("No config saved yet. Name one above and press Save current.", "Aucune config sauvée. Nomme-en une et appuie sur Sauver l'actuelle.");
        put("Add friend", "Ajouter");
        put("Player name", "Pseudo du joueur");
        put("Never targeted · green in Player ESP", "Jamais visé · en vert dans Player ESP");
        put("No friends yet. Add one above, or type /friend add <name> in chat.", "Pas encore d'amis. Ajoute-en un, ou tape /friend add <pseudo> dans le chat.");
        put("Modules restored", "Modules rallumés");
        put("All modules off. RESTORE brings them back", "Tout est éteint. RÉTABLIR les rallume");
        put("Loaded", "Chargée :");
        put("Could not load", "Impossible de charger");
        put("Deleted", "Supprimée :");
        // V119
        put("RESTORED", "RÉTABLI");
        put("SEARCH", "RECHERCHE");
        put("%d modules  -  %d on", "%d modules  -  %d actifs");
        put("Switch everything off, or show the modules as a list", "Tout éteindre, ou afficher les modules en liste");
        put("Profiles, themes, language and size of the menu. Drag a card to move it, star it to keep it close", "Profils, thèmes, langue et taille du menu. Glisse une carte pour la déplacer, étoile-la pour la garder sous la main");
        // V118
        put("Optimizer", "Optimiseur");
        put("More FPS: turns down the video settings that cost the most (yours come back when you switch it off), lowers the render distance by itself when the FPS is low, and Lag check finds a slow module.", "Plus de FPS : baisse les réglages vidéo qui coûtent le plus (les tiens reviennent quand tu l'éteins), baisse seul la distance d'affichage quand les FPS chutent, et Test de lag trouve un module lent.");
        put("Level", "Niveau");
        put("How much to turn down (Potato for very weak PCs)", "À quel point baisser (Patate pour les PC très faibles)");
        put("Light", "Léger");
        put("Strong", "Fort");
        put("Potato", "Patate");
        put("Chunks to render while the Optimizer is on", "Chunks affichés tant que l'Optimiseur est actif");
        put("Adaptive distance", "Distance adaptative");
        put("Lower the render distance by itself when the FPS stays under Target FPS, raise it back when it's fine", "Baisse seul la distance d'affichage quand les FPS restent sous les FPS visés, la remonte quand ça va");
        put("Target FPS", "FPS visés");
        put("FPS the adaptive distance aims for", "FPS visés par la distance adaptative");
        put("Pause heavy modules", "Pause modules lourds");
        put("While on, turn off ZenClient's world-scanning modules (Block Search, X-Ray, Base Finder, Sus Chunks...) and turn them back on after", "Tant qu'il est actif, éteint les modules qui scannent le monde (Block Search, X-Ray, Base Finder, Sus Chunks...) et les rallume après");
        put("Lag check", "Test de lag");
        put("Times the game and every ZenClient module for 5 seconds and tells you what is slow", "Mesure le jeu et chaque module ZenClient pendant 5 secondes et te dit ce qui est lent");
        put("Optimizer on (%s). Switch it off to get your settings back.", "Optimiseur actif (%s). Éteins-le pour retrouver tes réglages.");
        put("Tip: Sodium (on Modrinth) gives far more FPS than any setting; ZenClient works with it.", "Astuce : Sodium (sur Modrinth) donne bien plus de FPS que n'importe quel réglage ; ZenClient marche avec.");
        put("Could not put all your video settings back; check them in Options.", "Impossible de remettre tous tes réglages vidéo ; vérifie-les dans Options.");
        put("Lag check: play normally for 5 seconds...", "Test de lag : joue normalement pendant 5 secondes...");
        put("Lag check: %d FPS. ZenClient used %.0f ms per second (%.1f%%).", "Test de lag : %d FPS. ZenClient a pris %.0f ms par seconde (%.1f %%).");
        put("ZenClient is not what makes it slow.", "Ce n'est pas ZenClient qui ralentit le jeu.");
        put("Turn off %s (or lower its range) for more FPS.", "Éteins %s (ou baisse sa portée) pour plus de FPS.");
        put("Memory given to the game: %d MB. Graphics: %s", "Mémoire donnée au jeu : %d Mo. Graphismes : %s");
        put("Give the game 4 GB of memory in the launcher (Java settings / RAM), under 2.5 GB it stutters a lot.", "Donne 4 Go de mémoire au jeu dans le launcher (réglages Java / RAM), sous 2,5 Go ça saccade beaucoup.");
        put("The game is on a weak or fallback graphics chip. If the PC has an NVIDIA/AMD card, set javaw.exe to it in Windows Graphics settings, and update the graphics driver.", "Le jeu tourne sur une puce graphique faible ou de secours. Si le PC a une carte NVIDIA/AMD, mets javaw.exe dessus dans les paramètres Graphiques de Windows, et mets à jour le pilote graphique.");
        put("No Sodium: add Sodium (and Lithium, FerriteCore) from Modrinth for 2-5x FPS.", "Pas de Sodium : ajoute Sodium (et Lithium, FerriteCore) depuis Modrinth pour 2 à 5x plus de FPS.");
        // V106
        put("Spawner Finder", "Détecteur de générateurs");
        put("Spawners in the chunks around you, with the mob they spawn and their stack size when the server shows it.", "Les générateurs dans les chunks autour de toi, avec leur mob et leur taille de pile quand le serveur l'affiche.");
        put("Name the mob and stack size above each spawner", "Nomme le mob et la taille de pile au-dessus de chaque générateur");
        put("Tell you when a new spawner turns up", "Te prévient quand un nouveau générateur apparaît");
        put("Empty", "Vide");
        put("%s spawner at %d %d %d", "Générateur de %s en %d %d %d");
        put(" (+%d more)", " (+%d autres)");
        put("Shulker ESP", "ESP Shulker");
        put("Shulker boxes placed and dropped; dropped ones show how full they are and what they are worth.", "Boîtes de shulker posées et au sol ; celles au sol montrent leur remplissage et leur valeur.");
        put("Placed boxes", "Boîtes posées");
        put("Shulker boxes placed in the world", "Les boîtes de shulker posées dans le monde");
        put("Dropped boxes", "Boîtes au sol");
        put("Shulker boxes lying on the ground, with what is inside and its worth", "Les boîtes de shulker au sol, avec leur contenu et sa valeur");
        put("Name each box (dropped ones with their contents and worth)", "Nomme chaque boîte (celles au sol avec contenu et valeur)");
        put("empty", "vide");
        put("%d stacks", "%d piles");
        put("Item Value ESP", "ESP valeur des objets");
        put("Dropped items labelled with what they are worth at AH prices, shulker boxes with all their contents.", "Les objets au sol avec leur valeur au prix de l'HDV, les boîtes de shulker avec tout leur contenu.");
        put("Min value", "Valeur min");
        put("Only items worth at least this much (e.g. 10K)", "Seulement les objets valant au moins ça (ex. 10K)");
        put("Unpriced items", "Objets sans prix");
        put("Also show items it has no AH price for yet", "Montre aussi les objets sans prix d'HDV connu");
        put("Blocks around you", "Blocs autour de toi");
        put("AH Price Tracker", "Suivi des prix HDV");
        put("Learns AH prices from every auction page you open, keeps their history (chart in the Companion) and shows prices in tooltips, shulker boxes with what is inside.", "Apprend les prix de l'HDV sur chaque page ouverte, garde leur historique (graphique dans le Compagnon) et affiche les prix dans les infobulles, les shulkers avec leur contenu.");
        put("Menu word", "Mot du menu");
        put("Word in the auction menu's title", "Mot dans le titre du menu de l'HDV");
        put("Tooltips", "Infobulles");
        put("Show the AH price in item tooltips", "Affiche le prix de l'HDV dans les infobulles");
        put("Shulker worth", "Valeur des shulkers");
        put("Show what a shulker box's contents are worth in its tooltip", "Affiche la valeur du contenu d'une shulker dans son infobulle");
        put("AH ≈ %s each", "HDV ≈ %s pièce");
        put("Inside ≈ %s", "Contenu ≈ %s");
        put(" (%d items without a price)", " (%d objets sans prix)");
        put("Spawner Profit", "Gain des générateurs");
        put("What the spawners around you earn per hour at AH prices, per mob type and in total.", "Ce que rapportent les générateurs autour de toi par heure au prix de l'HDV, par mob et au total.");
        put("Kills per hour", "Mobs par heure");
        put("Mobs one spawner gives per hour (vanilla is about 360; set your server's rate)", "Mobs donnés par un générateur par heure (environ 360 en vanilla ; mets le rythme de ton serveur)");
        put("Count spawners this many blocks around you", "Compte les générateurs à ce nombre de blocs autour de toi");
        put("Where the panel sits on the screen", "Où le panneau se place à l'écran");
        put("/h", "/h");
        put("Spawners: %s/h", "Générateurs : %s/h");
        put("Villager Trade Scanner", "Scanner d'échanges villageois");
        put("Labels villagers with their job and level and, once you have opened one, its best trades (enchanted books first, gold for Mending), remembered per server.", "Affiche le métier et le niveau des villageois et, une fois ouverts, leurs meilleurs échanges (livres enchantés d'abord, en doré pour Raccommodage), retenus par serveur.");
        put("Label villagers this many blocks around you", "Affiche les villageois à ce nombre de blocs autour de toi");
        put("Only opened ones", "Seulement ceux ouverts");
        put("Only label villagers whose trades you have seen", "N'affiche que les villageois dont tu as vu les échanges");
        put("Novice", "Novice");
        put("Apprentice", "Apprenti");
        put("Journeyman", "Compagnon");
        put("Expert", "Expert");
        put("Master", "Maître");
        put("Trade Scam Checker", "Anti-arnaque d'échange");
        put("Warns in trade menus when items are swapped or taken out at the last moment, or renamed to look like something else, and shows the trade's AH worth.", "Prévient dans les menus d'échange quand des objets sont changés ou retirés au dernier moment, ou renommés pour ressembler à autre chose, et affiche la valeur HDV de l'échange.");
        put("Word in the trade menu's title", "Mot dans le titre du menu d'échange");
        put("Every menu", "Tous les menus");
        put("Check every chest menu, not just trades (renamed items in the AH too)", "Vérifie tous les menus, pas seulement les échanges (objets renommés dans l'HDV aussi)");
        put("nothing", "rien");
        put("⚠ Items changed %.1f s ago, without your click: check again before accepting", "⚠ Objets changés il y a %.1f s, sans ton clic : revérifie avant d'accepter");
        put("⚠ Renamed: \"%s\" is really %s", "⚠ Renommé : « %s » est en fait %s");
        put("✔ Trade check: nothing suspicious", "✔ Vérif d'échange : rien de suspect");
        put("Items in this menu ≈ %s at AH prices", "Objets dans ce menu ≈ %s au prix de l'HDV");
        put("Base Alarm", "Alarme de base");
        put("Rings when a player who isn't your friend comes near your base. Set the base with Set base here.", "Sonne quand un joueur qui n'est pas ton ami s'approche de ta base. Définis la base avec Base ici.");
        put("x y z and dimension of your base (set it with Set base here)", "x y z et dimension de ta base (avec Base ici)");
        put("Set base here", "Base ici");
        put("Use where you stand as the base", "Utilise ta position comme base");
        put("Radius", "Rayon");
        put("Ring when a player comes this close to the base (blocks)", "Sonne quand un joueur s'approche à ce nombre de blocs de la base");
        put("Sound", "Son");
        put("Ring a bell, not just a message", "Fait sonner une cloche, pas seulement un message");
        put("Repeat after", "Répéter après");
        put("Minutes before the same player rings again", "Minutes avant que le même joueur refasse sonner");
        put("Base set to %s", "Base définie en %s");
        put("%s is %d blocks from your base (%d %d %d)", "%s est à %d blocs de ta base (%d %d %d)");
        put("Auto Sort", "Tri auto");
        put("A Sort button on chests, barrels, ender chests and shulker boxes: groups items by type, empty slots last.", "Un bouton Trier sur les coffres, tonneaux, coffres de l'Ender et shulkers : regroupe les objets par type, cases vides à la fin.");
        put("Sort on open", "Trier à l'ouverture");
        put("Sort every chest as soon as you open it", "Trie chaque coffre dès que tu l'ouvres");
        put("Swaps per tick", "Échanges par tick");
        put("Raise for faster sorting (too fast can get you kicked)", "Augmente pour trier plus vite (trop vite peut te faire expulser)");
        put("Sort", "Trier");
        put("Sorted", "Trié");
        put("Friends", "Amis");
        put("Friends are never targeted by Aim Assist, Trigger Bot, Crystal Aura, Anchor Aura or Auto Mace, show green in Player ESP and don't set off Base Alarm. /friend add, remove, list.", "Les amis ne sont jamais ciblés par Aim Assist, Trigger Bot, Crystal Aura, Anchor Aura ou Auto Mace, sont en vert dans Player ESP et ne déclenchent pas l'Alarme de base. /friend add, remove, list.");
        put("Names", "Noms");
        put("Your friends' names, comma separated (or use /friend add <name> in chat)", "Les noms de tes amis, séparés par des virgules (ou /friend add <nom> dans le chat)");
        put("%s is now a friend", "%s est maintenant un ami");
        put("%s was already a friend", "%s était déjà un ami");
        put("%s is no longer a friend", "%s n'est plus un ami");
        put("%s was not a friend", "%s n'était pas un ami");
        put("No friends yet: /friend add <name>", "Pas encore d'amis : /friend add <nom>");
        put("Friends: %s", "Amis : %s");
        put("Pet", "Familier");
        put("A buff mini iron golem only you can see that follows you around and flexes. Named Fable 5.2 Σ by default.", "Un mini golem de fer musclé que toi seul vois, qui te suit et frime. S'appelle Fable 5.2 Σ par défaut.");
        put("What the pet is called", "Le nom du familier");
        put("Size", "Taille");
        put("Pet size (1 = a full iron golem)", "Taille du familier (1 = un vrai golem de fer)");
        put("Flex", "Frimer");
        put("Detached: modules off, hooks removed. /zen reattach puts it back", "Détaché : modules coupés, hooks retirés. /zen reattach le remet");
        put("Nothing to detach (not injected, or already detached)", "Rien à détacher (pas injecté, ou déjà détaché)");
        put("Re-attached: hooks back in, your modules are on again", "Rattaché : hooks remis, tes modules sont rallumés");
        put("Nothing to re-attach (not detached)", "Rien à rattacher (pas détaché)");
        put("ZenClient V%d injected: %s of %s hooks", "ZenClient V%d injecté : %s hooks sur %s");
        put("not applied: %s", "non appliqués : %s");
        put("Not applied: %s", "Non appliqués : %s");
        put("Kind", "Espèce");
        put("Which animal it is (Flex and Flower are the golem's own)", "Quel animal c'est (Frimer et Fleur sont propres au golem)");
        put("Level", "Niveau");
        put("Show its level after its name: it grows with the time it spends with you", "Affiche son niveau après son nom : il grandit avec le temps passé avec toi");
        put("Trick", "Tour");
        put("Make it do a trick now (a jump and a spin; the golem flexes too)", "Lui fait faire un tour maintenant (un saut et une pirouette ; le golem frime aussi)");
        put("Lv %d", "Niv %d");
        put("Level %d!", "Niveau %d !");
        put("Iron golem", "Golem de fer");
        put("Wolf", "Loup");
        put("Fox", "Renard");
        put("Cat", "Chat");
        put("Allay", "Allay");
        put("2048! You win", "2048 ! Gagné");
        put("Adds Snake and 2048 to the pause menu. On a server the game keeps running while you play, so play somewhere safe.", "Ajoute Snake et 2048 au menu pause. Sur un serveur, le jeu continue pendant que tu joues, alors joue en lieu sûr.");
        put("Chat Tools", "Outils du chat");
        put("Timestamps on chat messages, hide messages with words you choose, and a sound when someone mentions you.", "L'heure sur les messages du chat, cache les messages avec les mots que tu choisis, et un son quand quelqu'un te mentionne.");
        put("Timestamps", "Heure");
        put("Show the time in front of each message", "Affiche l'heure devant chaque message");
        put("Hide words", "Mots à cacher");
        put("Hide messages containing any of these words, comma separated (e.g. vote, discord.gg)", "Cache les messages contenant un de ces mots, séparés par des virgules (ex. vote, discord.gg)");
        put("Highlight words", "Mots à signaler");
        put("Besides your name, words that make a sound and mark the message, comma separated", "En plus de ton pseudo, les mots qui font un son et marquent le message, séparés par des virgules");
        put("Mention sound", "Son de mention");
        put("Play a sound when a message mentions you", "Joue un son quand un message te mentionne");
        put("Auto Respawn", "Réapparition auto");
        put("Respawns for you after a short wait when you die, and tells you where you died.", "Réapparaît pour toi après un court délai quand tu meurs, et te dit où tu es mort.");
        put("Delay", "Délai");
        put("Seconds on the death screen before respawning", "Secondes sur l'écran de mort avant de réapparaître");
        put("Death coordinates", "Coordonnées de mort");
        put("Write where you died in chat", "Écrit où tu es mort dans le chat");
        put("You died at %d %d %d (%s)", "Tu es mort en %d %d %d (%s)");
        put("Friend Alerts", "Alertes amis");
        put("A message and a sound when one of your friends joins or leaves the server.", "Un message et un son quand un de tes amis rejoint ou quitte le serveur.");
        put("Leaves too", "Départs aussi");
        put("Also tell when a friend leaves", "Dit aussi quand un ami part");
        put("Sound", "Son");
        put("%s joined", "%s s'est connecté");
        put("%s left", "%s est parti");
        put("Hotbar Presets", "Préréglages de barre");
        put("Save up to 3 hotbar layouts and put one back in a click: items are swapped in from your inventory.", "Enregistre jusqu'à 3 dispositions de barre et remets-en une en un clic : les objets sont échangés depuis ton inventaire.");
        put("Preset %d saved", "Préréglage %d enregistré");
        put("Preset %d is empty: use Save %d first", "Le préréglage %d est vide : utilise d'abord Save %d");
        put("Hotbar arranged", "Barre rangée");
        put("Elytra HUD", "HUD élytres");
        put("While you glide: speed, height, climb rate, pitch, elytra durability and fireworks left.", "Pendant que tu planes : vitesse, hauteur, montée, inclinaison, usure des élytres et fusées restantes.");
        put("Speed", "Vitesse");
        put("Climb", "Montée");
        put("Pitch", "Inclinaison");
        put("Elytra", "Élytres");
        put("Fireworks", "Fusées");
        put("AFK Warning", "Alerte AFK");
        put("Rings and writes in chat when you have been still for a while (before an AFK kick), and when you get hurt while away.", "Sonne et écrit dans le chat quand tu n'as pas bougé depuis un moment (avant une exclusion AFK), et quand tu prends des dégâts en étant absent.");
        put("After", "Après");
        put("Minutes without moving before the warning", "Minutes sans bouger avant l'alerte");
        put("Hurt alarm", "Alarme dégâts");
        put("Ring when something hurts you while you are away", "Sonne quand quelque chose te blesse pendant ton absence");
        put("You have been still for %d minutes", "Tu n'as pas bougé depuis %d minutes");
        put("You are being hurt while away!", "Tu prends des dégâts pendant ton absence !");
        put("Selection Tool", "Outil de sélection");
        put("Hold a stick: left click a block for corner A, right click for corner B. Shows the size, volume and distance, and can count the blocks inside.", "Tiens un bâton : clic gauche sur un bloc pour le coin A, clic droit pour le coin B. Montre la taille, le volume et la distance, et peut compter les blocs à l'intérieur.");
        put("Count blocks", "Compter les blocs");
        put("List the blocks inside the selection in chat", "Liste les blocs de la sélection dans le chat");
        put("Clear selection", "Effacer la sélection");
        put("Forget both corners", "Oublie les deux coins");
        put("Corner A set at %s", "Coin A placé en %s");
        put("Corner B set at %s", "Coin B placé en %s");
        put("%d x %d x %d = %d blocks, %.1f m corner to corner", "%d x %d x %d = %d blocs, %.1f m d'un coin à l'autre");
        put("Set both corners first (left and right click with a stick)", "Place d'abord les deux coins (clic gauche et droit avec un bâton)");
        put("Too big to count (%d blocks, %d at most)", "Trop grand pour compter (%d blocs, %d au maximum)");
        put("%d blocks (without air), %d kinds:", "%d blocs (sans l'air), %d sortes :");
        put("Build Stats", "Stats de construction");
        put("Blocks placed, blocks per minute and a build timer that only runs while you are placing.", "Blocs posés, blocs par minute et un chrono qui ne tourne que pendant que tu poses.");
        put("Pause after", "Pause après");
        put("Seconds without placing after which the timer pauses", "Secondes sans poser après lesquelles le chrono se met en pause");
        put("Reset", "Réinitialiser");
        put("Start counting from zero", "Recommence à zéro");
        put("Placed", "Posés");
        put("Per minute", "Par minute");
        put("Building for", "Construction depuis");
        put("Build", "Construction");
        put("Build Grid", "Grille de construction");
        put("A grid of block lines on the ground around you, with a brighter line every few blocks, to plan builds.", "Une grille de lignes de blocs au sol autour de toi, avec une ligne plus vive tous les quelques blocs, pour planifier tes constructions.");
        put("Blocks of grid around you", "Blocs de grille autour de toi");
        put("Major lines", "Lignes principales");
        put("A brighter line every this many blocks (0 = none)", "Une ligne plus vive tous les X blocs (0 = aucune)");
        put("Major colour", "Couleur principale");
        put("PvP Stats", "Stats PvP");
        put("Counts crystals you place and break and the totems you and the players around you pop, with a chat line for each pop.", "Compte les cristaux que tu poses et casses et les totems utilisés par toi et les joueurs autour, avec un message pour chaque totem.");
        put("Pop messages", "Messages de totem");
        put("Say in chat (only to you) when a player pops a totem", "Dit dans le chat (à toi seul) quand un joueur utilise un totem");
        put("Show panel", "Afficher le panneau");
        put("The stats panel on the HUD", "Le panneau de stats à l'écran");
        put("%s popped a totem (%d)", "%s a utilisé un totem (%d)");
        put("Crystals placed", "Cristaux posés");
        put("Crystals broken", "Cristaux cassés");
        put("Your totems used", "Tes totems utilisés");
        put("Enemy pops", "Totems ennemis");
        put("Damage Numbers", "Nombres de dégâts");
        put("Numbers float up from entities when they take damage (and heal, if you want), so you see each hit.", "Des nombres s'élèvent des entités quand elles prennent des dégâts (et se soignent, si tu veux), pour voir chaque coup.");
        put("Show numbers for entities up to this far (blocks)", "Montre les nombres pour les entités jusqu'à cette distance (blocs)");
        put("Healing", "Soins");
        put("Also show health gained, in green", "Montre aussi la vie regagnée, en vert");
        put("Your own", "Les tiens");
        put("Also show numbers on yourself", "Montre aussi les nombres sur toi");
        put("Combat Cooldowns", "Recharges de combat");
        put("Your attack charge, item cooldowns (pearls, chorus...) and a warning when your shield is disabled, under the crosshair.", "La charge de ton attaque, les recharges d'objets (perles, chorus...) et une alerte quand ton bouclier est désactivé, sous le viseur.");
        put("Attack charge", "Charge d'attaque");
        put("A bar that fills as your next hit charges", "Une barre qui se remplit pendant que ton prochain coup se charge");
        put("Item cooldowns", "Recharges d'objets");
        put("Hotbar items on cooldown, with how long is left", "Objets de la barre en recharge, avec le temps restant");
        put("Shield warning", "Alerte bouclier");
        put("Warn when your shield is disabled (by an axe)", "Alerte quand ton bouclier est désactivé (par une hache)");
        put("SHIELD DISABLED", "BOUCLIER DÉSACTIVÉ");
        put("Low Health", "Vie basse");
        put("The screen edges glow red and pulse when your health is low, faster the lower it gets.", "Les bords de l'écran rougissent et pulsent quand ta vie est basse, plus vite quand elle baisse.");
        put("Under", "Sous");
        put("Health (in hearts) under which the edges turn red", "Vie (en cœurs) sous laquelle les bords deviennent rouges");
        put("Strength", "Intensité");
        put("How strong the red gets", "L'intensité du rouge");
        put("Potion Timers", "Minuteurs de potions");
        put("Your potion effects with their level and time left, the shortest first.", "Tes effets de potion avec leur niveau et le temps restant, les plus courts d'abord.");
        put("Warn under", "Alerter sous");
        put("Seconds left at which an effect turns red", "Secondes restantes à partir desquelles un effet passe en rouge");
        put("Effects", "Effets");
        put("CPS Counter", "Compteur de CPS");
        put("Clicks per second for both mouse buttons, and your best this session.", "Clics par seconde pour les deux boutons de la souris, et ton record de la session.");
        put("Inventory Preview", "Aperçu de l'inventaire");
        put("Your main inventory (the 27 slots above the hotbar) shown on the HUD.", "Ton inventaire principal (les 27 cases au-dessus de la barre) affiché à l'écran.");
        put("Hide when empty", "Cacher si vide");
        put("Show nothing while the main inventory is empty", "N'affiche rien tant que l'inventaire principal est vide");
        put("Session HUD", "HUD de session");
        put("Time played this session and on this server, your kills and deaths, and your combo of hits in a row.", "Temps de jeu de la session et sur ce serveur, tes kills et morts, et ton combo de coups d'affilée.");
        put("Play time", "Temps de jeu");
        put("Time played this session and on this server", "Temps joué cette session et sur ce serveur");
        put("Kills and deaths", "Kills et morts");
        put("Players you killed and your deaths this session", "Joueurs tués et tes morts cette session");
        put("Combo", "Combo");
        put("Hits in a row without being hurt, and your best", "Coups d'affilée sans être touché, et ton record");
        put("Session", "Session");
        put("On this server", "Sur ce serveur");
        put("Kills / deaths", "Kills / morts");
        put("best", "record");
        put("Chunk Borders", "Bordures de chunks");
        put("Shows the edges of chunks around you, with a ring every 16 blocks (sections), like F3+G but lighter.", "Montre les bords des chunks autour de toi, avec un anneau tous les 16 blocs (sections), comme F3+G en plus léger.");
        put("Neighbours", "Voisins");
        put("Also outline this many chunks around yours", "Entoure aussi ce nombre de chunks autour du tien");
        put("Height", "Hauteur");
        put("Blocks above and below you to draw", "Blocs à dessiner au-dessus et en dessous de toi");
        put("Your chunk", "Ton chunk");
        put("Neighbour colour", "Couleur des voisins");
        put("The chunks around it", "Les chunks autour");
        put("Breadcrumbs", "Fil d'Ariane");
        put("Draws the path you walked as a line, fading with age, so you can find your way back.", "Dessine le chemin parcouru sous forme de ligne qui s'efface avec le temps, pour retrouver ta route.");
        put("Length", "Longueur");
        put("How many points of the path it keeps (one every half block)", "Nombre de points du chemin gardés (un tous les demi-blocs)");
        put("Clear path", "Effacer le chemin");
        put("Forget the path walked so far", "Oublie le chemin parcouru");
        put("Portal ESP", "ESP Portails");
        put("Boxes nether portals, end portals and end gateways in the loaded chunks, through walls.", "Encadre les portails du Nether, de l'End et les passerelles de l'End dans les chunks chargés, à travers les murs.");
        put("Nether portals", "Portails du Nether");
        put("End portals", "Portails de l'End");
        put("End portals and their frames, and end gateways", "Portails de l'End, leurs cadres, et passerelles de l'End");
        put("Nether colour", "Couleur Nether");
        put("End colour", "Couleur End");
        put("Nether portal", "Portail du Nether");
        put("End gateway", "Passerelle de l'End");
        put("End portal", "Portail de l'End");
        put("Player Info", "Infos joueurs");
        put("Tags above other players with their health, ping and how worn their armour is.", "Étiquettes au-dessus des autres joueurs avec leur vie, leur ping et l'usure de leur armure.");
        put("Players up to this far get a tag (blocks)", "Les joueurs jusqu'à cette distance ont une étiquette (blocs)");
        put("Health", "Vie");
        put("Ping", "Ping");
        put("Armour", "Armure");
        put("The most worn piece of armour, in % left", "La pièce d'armure la plus usée, en % restant");
        put("Max tags", "Étiquettes max");
        put("Most tags at once, nearest first", "Nombre max d'étiquettes, les plus proches d'abord");
        put("Time Changer", "Changeur d'heure");
        put("Pick the time of day and the weather you see. Only on your screen: the server's are unchanged.", "Choisis l'heure et la météo que tu vois. Seulement sur ton écran : celles du serveur ne changent pas.");
        put("Time", "Heure");
        put("Time of day you see", "Heure de la journée que tu vois");
        put("Weather", "Météo");
        put("Weather you see", "Météo que tu vois");
        put("Real", "Réelle");
        put("Sunrise", "Lever du soleil");
        put("Morning", "Matin");
        put("Noon", "Midi");
        put("Sunset", "Coucher du soleil");
        put("Night", "Nuit");
        put("Midnight", "Minuit");
        put("Clear", "Dégagé");
        put("Rain", "Pluie");
        put("Thunder", "Orage");
        put("AH Helper", "Aide AH");
        put("In /ah, colours listings green when cheap and red when overpriced compared with the going price, and alerts you when an item you watch is listed cheap.", "Dans /ah, colore les annonces en vert quand elles sont bon marché et en rouge quand elles sont trop chères par rapport au prix courant, et t'alerte quand un objet surveillé est mis en vente pas cher.");
        put("Highlight deals", "Surligner les affaires");
        put("Green listings are under the going price, red ones over it", "Vert : sous le prix courant, rouge : au-dessus");
        put("Cheap under", "Pas cher sous");
        put("A listing is a deal when it costs this % under the going price", "Une annonce est une affaire quand elle coûte ce % sous le prix courant");
        put("Dear over", "Cher au-dessus de");
        put("A listing is overpriced when it costs this % over the going price", "Une annonce est trop chère quand elle coûte ce % au-dessus du prix courant");
        put("Price alerts", "Alertes de prix");
        put("Items to alert you about when one is listed under the going price", "Objets pour lesquels t'alerter quand l'un est mis en vente sous le prix courant");
        put("Alert under", "Alerter sous");
        put("Alert when a watched item is this % under its going price", "Alerte quand un objet surveillé est à ce % sous son prix courant");
        put("Alert sound", "Son d'alerte");
        put("Play a sound with each alert", "Joue un son à chaque alerte");
        put("%s x%d for %s: %d%% under the going price", "%s x%d pour %s : %d%% sous le prix courant");
        put("Wallet", "Portefeuille");
        put("Your balance from the sidebar, money made this session and per hour, a daily goal, and what your inventory is worth at AH prices.", "Ton solde lu dans la barre latérale, l'argent gagné cette session et par heure, un objectif du jour, et la valeur de ton inventaire aux prix de l'AH.");
        put("Balance", "Solde");
        put("Read your balance from the server's sidebar and show how it changes", "Lit ton solde dans la barre latérale du serveur et montre comment il évolue");
        put("Balance word", "Mot du solde");
        put("Word on the sidebar line that has your money", "Mot sur la ligne de la barre latérale qui contient ton argent");
        put("Daily goal", "Objectif du jour");
        put("Money to gain today, e.g. 5M (empty: no goal)", "Argent à gagner aujourd'hui, ex. 5M (vide : pas d'objectif)");
        put("Inventory worth", "Valeur de l'inventaire");
        put("What your inventory is worth at AH prices", "Ce que vaut ton inventaire aux prix de l'AH");
        put("This session", "Cette session");
        put("Per hour", "Par heure");
        put("Today", "Aujourd'hui");
        put("Inventory", "Inventaire");
        put("Export CSV", "Exporter en CSV");
        put("Write every price it knows for this server, day by day, to config/zenclient/prices/<server>.csv", "Écrit tous les prix connus pour ce serveur, jour par jour, dans config/zenclient/prices/<serveur>.csv");
        put("Prices written to %s", "Prix écrits dans %s");
        put("Server Profiles", "Profils par serveur");
        put("Each server gets its own modules and settings: save them once on a server and they switch in when you join it, and back when you leave.", "Chaque serveur a ses propres modules et réglages : enregistre-les une fois sur un serveur, ils s'activent quand tu le rejoins et reviennent en arrière quand tu le quittes.");
        put("Save for this server", "Enregistrer pour ce serveur");
        put("Remember every module and setting as they are now for the server you are on", "Retient tous les modules et réglages actuels pour le serveur où tu es");
        put("Forget this server", "Oublier ce serveur");
        put("Stop switching setups on the server you are on", "Arrête de changer de configuration sur ce serveur");
        put("Switched to the setup saved for %s", "Configuration enregistrée pour %s activée");
        put("Join a server first", "Rejoins d'abord un serveur");
        put("Saved: this setup now switches in whenever you join %s", "Enregistré : cette configuration s'active chaque fois que tu rejoins %s");
        put("Forgot the setup for %s", "Configuration de %s oubliée");
        put("Config Sync", "Synchro des réglages");
        put("Same modules and settings on all your PCs, through a shared folder such as OneDrive: pulled when the game starts, pushed when it closes.", "Les mêmes modules et réglages sur tous tes PC, via un dossier partagé comme OneDrive : récupérés au lancement du jeu, envoyés à sa fermeture.");
        put("Sync folder", "Dossier de synchro");
        put("A folder both PCs see, like one in OneDrive (%OneDrive% and other %VARIABLES% work)", "Un dossier que les deux PC voient, par exemple dans OneDrive (%OneDrive% et les autres %VARIABLES% marchent)");
        put("Auto", "Auto");
        put("Take newer settings from the folder when the game starts, and put yours there when it closes", "Prend les réglages plus récents du dossier au lancement du jeu, et y met les tiens à sa fermeture");
        put("Push now", "Envoyer maintenant");
        put("Put this PC's settings in the sync folder", "Met les réglages de ce PC dans le dossier de synchro");
        put("Pull now", "Récupérer maintenant");
        put("Take the settings from the sync folder", "Prend les réglages du dossier de synchro");
        put("never", "jamais");
        put("Settings pushed to %s", "Réglages envoyés vers %s");
        put("Could not push to %s: %s", "Impossible d'envoyer vers %s : %s");
        put("Nothing to pull yet in %s: push from your other PC first", "Rien à récupérer dans %s : envoie d'abord depuis ton autre PC");
        put("Took the settings pushed from %s", "Réglages récupérés depuis %s");
        put("Could not pull from %s: %s", "Impossible de récupérer depuis %s : %s");
        put("ZenClient V%d, %s", "ZenClient V%d, %s");
        put("injected", "injecté");
        put("installed in the mods folder", "installé dans le dossier mods");
        put("Detached: modules off, hooks removed", "Détaché : modules coupés, hooks retirés");
        put("Hooks: %s of %s applied", "Hooks : %s sur %s appliqués");
        put("Modules on: %d of %d", "Modules actifs : %d sur %d");
        put("Server: singleplayer", "Serveur : solo");
        put("Server: %s%s", "Serveur : %s%s");
        put(" (its own setup)", " (sa propre configuration)");
        put("Config sync: last %s", "Synchro : dernière %s");
        put("%s: too many tries, moving on", "%s : trop d'essais, on passe à la suite");
        put("Stuck at %s, so it closed the menu and will try again", "Bloqué à %s : menu fermé, nouvel essai bientôt");
        put("Something went wrong (%s), it paused and will try again", "Un problème est survenu (%s) : pause, puis nouvel essai");
        put("search an item: diamond, elytra...", "cherche un objet : diamant, élytres...");
        put("ITEM SEARCH", "RECHERCHE D'OBJETS");
        put("Click to choose the items to check", "Clique pour choisir les objets à vérifier");
        put("Click to choose the items to keep (Shulker Box keeps every colour)", "Clique pour choisir les objets à garder (Boîte de Shulker garde toutes les couleurs)");
        put("Click to choose the items to show. None picked: every item", "Clique pour choisir les objets à montrer. Aucun choisi : tous les objets");
        put("Follow distance", "Distance de suivi");
        put("How far you can walk before it follows you (blocks)", "Jusqu'où tu peux marcher avant qu'il te suive (blocs)");
        put("How fast it catches up", "À quelle vitesse il te rattrape");
        put("Stay", "Rester");
        put("Sit where it is and stop following (it comes back if you go more than 48 blocks away)", "Reste sur place et ne suit plus (il revient si tu t'éloignes de plus de 48 blocs)");
        put("Hover", "Flotter");
        put("Float a little above the ground, bobbing up and down", "Flotte un peu au-dessus du sol en montant et descendant");
        put("Glow", "Contour");
        put("Outline it so you can see it through walls", "Le détoure pour le voir à travers les murs");
        put("Rainbow name", "Nom arc-en-ciel");
        put("Its name cycles through the colours", "Son nom passe par toutes les couleurs");
        put("Flower", "Fleur");
        put("Crouch next to it: it holds out a poppy and shows hearts", "Accroupis-toi à côté : il tend un coquelicot et montre des cœurs");
        put("Trail", "Traînée");
        put("Leave sparkles behind when it walks", "Laisse des étincelles derrière lui quand il marche");
        put("Reactions", "Réactions");
        put("Says a few words above its head when you get hurt, are low on health or food, and at nightfall", "Dit quelques mots au-dessus de sa tête quand tu prends des dégâts, as peu de vie ou de nourriture, et à la tombée de la nuit");
        put("A buff mini iron golem only you can see that follows you around, flexes, gives you a poppy and reacts to what happens to you. Named Fable 5.2 Σ by default.", "Un mini golem de fer musclé que toi seul vois : il te suit, frime, t'offre un coquelicot et réagit à ce qui t'arrive. Nommé Fable 5.2 Σ par défaut.");
        put("Hi!", "Salut !");
        put("For you!", "Pour toi !");
        put("Ouch!", "Aïe !");
        put("Careful, you're low!", "Attention, tu as peu de vie !");
        put("Eat something!", "Mange quelque chose !");
        put("Night is falling...", "La nuit tombe...");
        put("Raise its arms every few seconds", "Lève les bras toutes les quelques secondes");
        put("Minigames", "Mini-jeux");
        put("Adds Snake to the pause menu. On a server the game keeps running while you play, so play somewhere safe.", "Ajoute Snake au menu pause. Sur un serveur le jeu continue pendant que tu joues, joue donc à l'abri.");
        put("Snake", "Snake");
        put("Purpur with end stone bricks, or the end ship's dragon head", "Purpur avec briques de pierre de l'End, ou la tête de dragon du navire de l'End");
    }

    public enum Language {
        ENGLISH("English", "EN"),
        FRENCH("Français", "FR");

        public final String label;
        public final String code;

        Language(String label, String code) {
            this.label = label;
            this.code = code;
        }
    }
}
