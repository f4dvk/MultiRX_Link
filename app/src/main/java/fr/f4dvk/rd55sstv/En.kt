package fr.f4dvk.rd55sstv

/**
 * Le dictionnaire anglais : texte français du code -> texte anglais.
 * Chaque texte passé à L() doit y figurer (essai I18nTest).
 */
val EN: Map<String, String> = hashMapOf(
    "Reports vers le PCT, émis et suivis par le poste (destinataire : son réglage MsgTo)." to
        "Reports to the command post, sent and tracked by the radio (addressee: its MsgTo setting).",
    "Liaison coupée : activez-la dans l'onglet Messages (et Service → BT → ON sur le poste)." to
        "Link down: turn it on in the Messages tab (and Service → BT → ON on the radio).",
    "Dernier envoi" to
        "Last message sent",
    "Report balise 121,5 MHz" to
        "121.5 MHz beacon report",
    "Signal 0 = balise non entendue : le report part aussitôt, cap « KO »." to
        "Signal 0 = beacon not heard: the report is sent at once, bearing “KO”.",
    "Cap 0-359" to
        "Bearing 0-359",
    "Balise 406 MHz" to
        "406 MHz beacon",
    "Envoie l'identifiant et la position de la dernière balise décodée par le poste " to
        "Sends the identifier and the position of the last beacon decoded by the radio ",
    "(SARSAT <hex> <lat lon> c<pays>)." to
        "(SARSAT <hex> <lat lon> c<country>).",
    "Envoyer la position SARSAT" to
        "Send the SARSAT position",
    "Trois émissions à 30 s d'intervalle sur le canal APRS, écoute de l'ack pendant " to
        "Three transmissions 30 s apart on the APRS channel, then listening for the ack for ",
    "5 minutes. Le poste doit rester à l'écoute du canal APRS pour entendre l'ack." to
        "5 minutes. The radio must keep listening to the APRS channel to hear the ack.",
    "aucun" to
        "none",
    "aucune" to
        "none",
    "Liaison coupée" to
        "Link down",
    "Lecture…" to
        "Reading…",
    "Canaux non lus" to
        "Channels not read",
    "{} canal(aux) sur {}" to
        "{} channel(s) out of {}",
    "  · lecture…" to
        "  · reading…",
    "Actualiser" to
        "Refresh",
    "Ajouter" to
        "Add",
    "Ce poste ne répond pas à la demande de liste : son firmware ne gère pas encore les canaux par la liaison." to
        "This radio does not answer the list request: its firmware does not handle channels over the link yet.",
    "Lecture des canaux…" to
        "Reading the channels…",
    "Aucun canal." to
        "No channel.",
    "Connectez la liaison (bouton en haut)." to
        "Connect the link (button at the top).",
    "(sans nom)" to
        "(no name)",
    "  RX seul" to
        "  RX only",
    "RX seul" to
        "RX only",
    "Enregistrer" to
        "Save",
    "Nouveau canal" to
        "New channel",
    "Canal APRS (200)" to
        "APRS channel (200)",
    "Canal {}" to
        "Channel {}",
    "Nom (16 caractères)" to
        "Name (16 characters)",
    "Fréquences" to
        "Frequencies",
    "Réception" to
        "Receive",
    "Émission" to
        "Transmit",
    "Étroit 12,5 kHz" to
        "Narrow 12.5 kHz",
    "Large 25 kHz" to
        "Wide 25 kHz",
    "Basse" to
        "Low",
    "Moyenne" to
        "Medium",
    "Haute" to
        "High",
    "Réception seule" to
        "Receive only",
    "Dans la liste de scan" to
        "In the scan list",
    "Tonalités CTCSS" to
        "CTCSS tones",
    "À l'émission (ouvre le relais)" to
        "On transmit (opens the repeater)",
    "À la réception (silencieux)" to
        "On receive (tone squelch)",
    "Ce canal a un code DCS : il est conservé tel quel." to
        "This channel has a DCS code: it is kept as it is.",
    "Position de la station" to
        "Station position",
    "Locator (JN18EU), vide = aucun" to
        "Locator (JN18EU), empty = none",
    "Gardé dans le poste avec le canal : il place le relais sur la carte." to
        "Kept in the radio with the channel: it puts the repeater on the map.",
    "Revenir aux données de la liste" to
        "Back to the data of the list",
    "Confirmer la suppression" to
        "Confirm the deletion",
    "Supprimer ce canal" to
        "Delete this channel",
    "Annuler" to
        "Cancel",
    "−0,6" to
        "−0.6",
    "+0,6" to
        "+0.6",
    "−7,6" to
        "−7.6",
    "+7,6" to
        "+7.6",
    "−1,6" to
        "−1.6",
    "+1,6" to
        "+1.6",
    "−9,4" to
        "−9.4",
    "+9,4" to
        "+9.4",
    "Texte" to
        "Text",
    "Effacer" to
        "Clear",
    "Ce poste n'a pas de récepteur HF." to
        "This radio has no HF receiver.",
    "Le firmware du poste ne connaît pas encore cet écran." to
        "The firmware of the radio does not know this screen yet.",
    "Écran HF fermé sur le poste" to
        "HF screen closed on the radio",
    "Sur le poste : Modes → HF, puis la touche 3 pour choisir le décodeur " to
        "On the radio: Modes → HF, then key 3 to pick the decoder ",
    "aucun décodeur (touche 3 du poste)" to
        "no decoder (key 3 of the radio)",
    " · horloge " to
        " · clock ",
    "manuelle" to
        "manual",
    "à régler (0 sur un créneau :00 :15 :30 :45)" to
        "to be set (0 on a :00 :15 :30 :45 slot)",
    "SSTV : l'image arrive dans l'onglet RX SSTV" to
        "SSTV: the picture comes into the RX SSTV tab",
    "Les locators entendus vont sur la carte." to
        "The locators heard go onto the map.",
    "{} station(s) FT8/FT4 sur la carte" to
        "{} FT8/FT4 station(s) on the map",
    "Vider la carte" to
        "Clear the map",
    "Aucun message FT8 / FT4 pour l'instant." to
        "No FT8 / FT4 message so far.",
    "Le texte décodé par le poste (CW, RTTY, trames APRS) s'affiche ici." to
        "The text decoded by the radio (CW, RTTY, APRS frames) shows here.",
    "Écran" to
        "Screen",
    "Canaux" to
        "Channels",
    "Relais" to
        "Repeaters",
    "Carte" to
        "Map",
    "Trafic" to
        "Traffic",
    "Décodage" to
        "Decoding",
    "Journal" to
        "Log",
    "Poste" to
        "Radio",
    "Plus" to
        "More",
    "Paramètres" to
        "Settings",
    "Photo SSTV" to
        "SSTV photo",
    "APRS et secours" to
        "APRS and rescue",
    "Appli" to
        "App",
    "à %.1f km, cap %d°" to
        "%.1f km away, bearing %d°",
    "Fermer" to
        "Close",
    "Quel poste connecter ?" to
        "Which radio to connect?",
    "Postes déjà connectés" to
        "Radios connected before",
    "Postes vus, encore inconnus" to
        "Radios seen, not known yet",
    "poste" to
        "radio",
    "Connecté" to
        "Connected",
    "Liaison…" to
        "Linking…",
    "Connexion" to
        "Connect",
    "APPARENCE" to
        "APPEARANCE",
    "ANNONCES" to
        "ANNOUNCEMENTS",
    "LANGUE" to
        "LANGUAGE",
    "Fenêtre des trames décodées" to
        "Decoded frame popup",
    "Annonce, par-dessus tous les volets, une trame reçue par le décodeur d'un VFO (hors APRS)." to
        "Announces, on top of every tab, a frame received by the decoder of a VFO (APRS excepted).",
    "Envoie une photo au poste par Bluetooth, pour son émission SSTV." to
        "Sends a photo to the radio over Bluetooth, for its SSTV transmission.",
    "Image envoyée au poste" to
        "Picture sent to the radio",
    "Aucune photo" to
        "No photo",
    "Déplacez la photo au doigt, pincez pour agrandir." to
        "Drag the photo with a finger, pinch to zoom.",
    "Galerie" to
        "Gallery",
    "Appareil photo" to
        "Camera",
    "Définition" to
        "Resolution",
    "Qualité {}" to
        "Quality {}",
    "%d Ko · environ %d s" to
        "%d KB · about %d s",
    "Une qualité plus basse raccourcit le transfert ; le poste accepte 124 Ko au plus." to
        "A lower quality shortens the transfer; the radio takes 124 KB at most.",
    "Envoi : %d %%  (%d / %d Ko)" to
        "Sending: %d %%  (%d / %d KB)",
    "\n%d octets/s · reste %d s" to
        "\n%d bytes/s · %d s left",
    "Recherche du poste…" to
        "Looking for the radio…",
    "Connexion au poste…" to
        "Connecting to the radio…",
    "Envoyer au poste" to
        "Send to the radio",
    "Sur le poste : Service → BT → ON (le Bluetooth reste allumé tant qu'il est sur ON). " to
        "On the radio: Service → BT → ON (Bluetooth stays on as long as it is set to ON). ",
    "L'image se voit ensuite avec View et s'émet avec Send." to
        "The picture is then shown with View and transmitted with Send.",
    "Messages APRS" to
        "APRS messages",
    "Messages APRS reçus par le poste" to
        "APRS messages received by the radio",
    "APRS de {}" to
        "APRS from {}",
    "Cette photo ne peut pas être ouverte." to
        "This photo cannot be opened.",
    "Image dans le poste.\n%d Ko en %.0f s : %d octets/s." to
        "Picture in the radio.\n%d KB in %.0f s: %d bytes/s.",
    "Envoi annulé. L'ancienne image du poste est perdue : renvoyez une photo, ou remettez le logo (Image)." to
        "Transfer cancelled. The previous picture of the radio is lost: send a photo again, or put the logo back (Image).",
    "Ce fichier ne peut pas être lu." to
        "This file cannot be read.",
    "Pas de patch SSB dans ce fichier : choisissez le firmware Radtel " to
        "No SSB patch in this file: pick the original Radtel firmware ",
    "d'origine de votre poste (fichier .binX ou .BTF)." to
        "of your radio (.binX or .BTF file).",
    "Patch SSB installé dans le poste : l'USB et la LSB marchent, " to
        "SSB patch installed in the radio: USB and LSB work, ",
    "et les mises à jour du firmware le gardent." to
        "and firmware updates keep it.",
    "Envoi annulé : le poste n'a plus de patch SSB, recommencez l'installation." to
        "Transfer cancelled: the radio has no SSB patch any more, start the installation again.",
    "Aucun satellite choisi, ou aucune fréquence." to
        "No satellite chosen, or no frequency.",
    "Mise à jour automatique : " to
        "Automatic update: ",
    "{} satellites dans le poste (Modes → Satellites)." to
        "{} satellites in the radio (Modes → Satellites).",
    "Envoi annulé : le poste n'a plus de satellites, renvoyez la table." to
        "Transfer cancelled: the radio has no satellites any more, send the table again.",
    "Le Bluetooth du téléphone est éteint." to
        "The Bluetooth of the phone is off.",
    "Activez la position du téléphone : sur cette version d'Android, la recherche Bluetooth ne voit rien sans elle." to
        "Turn on the location of the phone: on this Android version, the Bluetooth scan sees nothing without it.",
    "La recherche Bluetooth a échoué (code {}). Coupez puis rallumez le Bluetooth du téléphone." to
        "The Bluetooth scan failed (code {}). Turn the Bluetooth of the phone off, then on again.",
    "Le téléphone ne voit aucun appareil Bluetooth : vérifiez l'autorisation « Appareils à proximité » de l'application." to
        "The phone sees no Bluetooth device: check the “Nearby devices” permission of the app.",
    "Poste introuvable ({} autres appareils vus). Sur le poste : Service → BT → ON. Fermez aussi toute autre application connectée au poste." to
        "Radio not found ({} other devices seen). On the radio: Service → BT → ON. Also close any other app connected to the radio.",
    "Échec de l'envoi." to
        "The transfer failed.",
    "Échec de l'envoi : {}." to
        "The transfer failed: {}.",
    "canal {}" to
        "channel {}",
    "Ma position" to
        "My position",
    "◇ Relais" to
        "◇ Repeaters",
    "◆ Relais : liste à télécharger (volet Relais)" to
        "◆ Repeaters: list to download (Repeaters tab)",
    "◆ Relais du poste : poste non connecté" to
        "◆ Repeaters of the radio: radio not connected",
    "◆ Relais du poste {}" to
        "◆ Repeaters of the radio {}",
    "◆ Relais proposés : ouvrez le volet Relais" to
        "◆ Suggested repeaters: open the Repeaters tab",
    "◆ Relais proposés {}" to
        "◆ Suggested repeaters {}",
    "◎ Moi" to
        "◎ Me",
    "◎ Ma position" to
        "◎ My position",
    "Aucune station pour l'instant : les trames à position entendues " to
        "No station so far: the frames with a position heard ",
    "par le poste arrivent ici quand la liaison est établie, et les " to
        "by the radio come here once the link is up, and the ",
    "locators FT8 de son écran HF." to
        "FT8 locators of its HF screen.",
    "par le poste arrivent ici quand la liaison est établie." to
        "by the radio come here once the link is up.",
    "◇ FT8 masqué" to
        "◇ FT8 hidden",
    "   canal {} du poste" to
        "   channel {} of the radio",
    "Écouter dans le téléphone ce que le poste reçoit." to "Listen on the phone to what the radio receives.",
    "Le poste envoie le son." to "The radio is sending audio.",
    "Rien ne vient : décodeur arrêté, le poste est en FM et son squelch est fermé." to
        "Nothing comes: decoder stopped, the radio is in FM and its squelch is closed.",
    "Rien ne vient du poste : haut-parleur coupé (MUET, touche 1) ou squelch fermé." to
        "Nothing comes from the radio: speaker cut (MUTE, key 1) or squelch closed.",
    "Le poste envoie le son, mais Android le joue sur un appareil Bluetooth." to
        "The radio is sending audio, but Android plays it on a Bluetooth device.",
    "Pas de fréquence" to "Frequency step",
    "Puissance d'émission" to "Transmit power",
    "La valeur affichée est celle du poste. Si elle ne bouge pas, le firmware du poste est trop ancien pour ce réglage." to
        "The value shown is the radio's. If it does not move, the radio firmware is too old for this setting.",
    "en marche" to "running",
    "{} trame(s)" to "{} frame(s)",
    "Toucher un décodeur ouvre son écran : mise en marche, fréquence, dernière trame." to
        "Tap a decoder to open its screen: start, frequency, last frame.",
    "Poste non connecté" to "Radio not connected",
    "En marche sur le VFO {}" to "Running on VFO {}",
    "En marche, plein écran du poste" to "Running, full screen on the radio",
    "Arrêté" to "Stopped",
    "Plein écran" to "Full screen",
    "Arrêter" to "Stop",
    "Plein écran : le poste passe sur l'écran du décodeur. VFO : il reste sur ses VFO et décode sur celui choisi." to
        "Full screen: the radio switches to the decoder screen. VFO: it stays on its VFOs and decodes on the chosen one.",
    "Le poste passe sur l'écran du décodeur ; « Arrêter » le ramène en FM." to
        "The radio switches to the decoder screen; “Stop” brings it back to FM.",
    "Autre…" to "Other…",
    "L'image reçue s'affiche dans le volet RX SSTV." to "The received picture is shown in the SSTV RX tab.",
    "en écoute…" to "listening…",
    "Aucune trame de ce décodeur pour l'instant." to "No frame from this decoder yet.",
    "Trames précédentes" to "Earlier frames",
    "À %.1f km du poste, azimut %d°" to "%.1f km from the radio, bearing %d°",
    "Radiosonde · {} · {} trame(s)" to "Radiosonde · {} · {} frame(s)",
    "Message complet : %d blocs" to "Whole message: %d blocks",
    "Texte complet" to "Whole text",
    " — suite attendue" to " — more to come",
    "Copier" to "Copy",
    "%s %s à %s UTC" to "%s %s at %s UTC",
    "croisière moteur" to "engine cruise", "performances en croisière" to "cruise performance",
    "décollage moteur" to "engine take-off", "moteur, à la demande" to "engine, on request",
    "veine gazeuse moteur" to "engine gas path", "mécanique moteur" to "engine mechanical",
    "divergence moteur" to "engine divergence", "démarrage moteur" to "engine start",
    "point fixe moteur" to "engine run-up", "APU, démarrage et ralenti" to "APU start and idle",
    "arrêt de l'APU" to "APU shutdown", "charges à l'atterrissage" to "landing loads",
    "conditionnement d'air" to "air conditioning",
    "Messages précédents" to "Earlier messages",
    "%d blocs" to "%d blocks",
    "suite attendue" to "more to come",
    "corrigé" to "corrected",
    "du téléphone" to "from the phone",
    "Cap et distance : lire la position du téléphone (volet Relais)." to "Bearing and distance: turn on the phone position (Repeaters tab).",
    "Rapport %s · %s" to "Report %s · %s",
    "%s · vol %s · %s → %s" to "%s · flight %s · %s → %s",
    "%s %s 20%s à %s UTC" to "%s %s 20%s at %s UTC",
    "Température totale %s °C · %s ft · Mach %s" to "Total air temperature %s °C · %s ft · Mach %s",
    "Motif : %s" to "Reason: %s",
    "À %.1f km de vous, azimut %d°" to
        "%.1f km from you, azimuth %d°",
    "Distance : activez « Ma position »." to
        "Distance: turn on “My position”.",
    "Placée au centre du carré {} (1° de latitude sur 2° de longitude)." to
        "Placed at the centre of square {} (1° of latitude by 2° of longitude).",
    "%.5f  %.5f   %s · %d trame(s)" to
        "%.5f  %.5f   %s · %d frame(s)",
    "entendue, sans position   %s · %d trame(s)" to
        "heard, no position   %s · %d frame(s)",
    "reçue en direct" to
        "heard direct",
    "à %.1f km du poste, cap %03d°" to
        "%.1f km from the radio, bearing %03d°",
    "route %03d° à %d km/h" to
        "course %03d° at %d km/h",
    "météo : " to
        "weather: ",
    "télémétrie : " to
        "telemetry: ",
    "Rien entendu pour l'instant : le trafic APRS reçu par le poste s'affiche ici." to
        "Nothing heard so far: the APRS traffic received by the radio shows here.",
    "Journal vide : connecte le poste pour voir le trafic." to
        "Empty log: connect the radio to see the traffic.",
    "sans position" to
        "no position",
    "Liaison coupée — bouton « Connexion » en haut, et Service → BT → ON sur le poste." to
        "Link down — “Connect” button at the top, and Service → BT → ON on the radio.",
    "Liaison établie." to
        "Link up.",
    "Liaison perdue ({}), nouvel essai…" to
        "Link lost ({}), trying again…",
    "Destinataire (F1ABC-7)" to
        "Callsign (F1ABC-7)",
    "Texte ({}/67)" to
        "Text ({}/67)",
    "Envoyer le message" to
        "Send the message",
    "Envoyés" to
        "Sent",
    "tout effacer" to
        "clear all",
    "Renvoyer" to
        "Send again",
    "Reçus par le poste" to
        "Received by the radio",
    "rien pour l'instant (les messages adressés à l'indicatif du poste " to
        "nothing so far (the messages addressed to the callsign of the radio ",
    "arrivent ici quand la liaison est établie)" to
        "come here once the link is up)",
    "  ack {} envoyé" to
        "  ack {} sent",
    "Le poste acquitte lui-même les messages reçus et gère les relances et les ack " to
        "The radio itself acknowledges the messages received and handles the retries and the acks ",
    "des envois ; en cas de coupure Bluetooth, l'état est resynchronisé à la reconnexion." to
        "of those sent; after a Bluetooth drop, the state is synchronised again on reconnection.",
    "640 × 496 (PD120 en pleine définition)" to
        "640 × 496 (PD120 at full resolution)",
    "320 × 256 (transfert plus court)" to
        "320 × 256 (shorter transfer)",
    "Récepteur HF : patch SSB" to
        "HF receiver: SSB patch",
    "Installé dans le poste : l'USB et la LSB marchent, les mises à jour du firmware le gardent." to
        "Installed in the radio: USB and LSB work, firmware updates keep it.",
    "Dans le firmware seulement : sa copie dans la mémoire du poste a échoué." to
        "In the firmware only: its copy into the memory of the radio failed.",
    "Absent : pas d'USB ni de LSB (l'AM et la FM marchent sans lui)." to
        "Missing: no USB nor LSB (AM and FM work without it).",
    "Le firmware du poste est trop ancien pour l'installer par Bluetooth." to
        "The firmware of the radio is too old to install it over Bluetooth.",
    "Envoi : %d %%" to
        "Sending: %d %%",
    "Réinstaller depuis le firmware d'origine…" to
        "Reinstall from the original firmware…",
    "Installer depuis le firmware d'origine…" to
        "Install from the original firmware…",
    "Choisissez le fichier de mise à jour Radtel d'origine de votre poste " to
        "Pick the original Radtel update file of your radio ",
    "(.binX ou .BTF). " to
        "(.binX or .BTF). ",
    "Le patch appartient à Silicon Labs : l'appli ne le fournit pas, elle le prend dans votre fichier." to
        "The patch belongs to Silicon Labs: the app does not provide it, it takes it from your file.",
    "Micro du téléphone refusé : l'émission garde le micro du poste." to
        "Phone microphone refused: transmission keeps the microphone of the radio.",
    "Émission coupée d'office après 6 minutes." to
        "Transmission cut off after 6 minutes.",
    "Micro du téléphone refusé : émission par le micro du poste." to
        "Phone microphone refused: transmitting with the microphone of the radio.",
    "Voix : {} blocs envoyés, {} perdus" to
        "Voice: {} blocks sent, {} lost",
    "Voix : aucun bloc (micro du téléphone muet)" to
        "Voice: no block (phone microphone silent)",
    "Son : oui" to
        "Sound: on",
    "Son : non" to
        "Sound: off",
    "ÉMISSION — appui : fin" to
        "TRANSMITTING — tap to stop",
    "Le poste est en mode {}." to
        "The radio is in {} mode.",
    "Retour FM" to
        "Back to FM",
    "Écran satellites du poste. Le suivi se commande sur le poste." to
        "Satellite screen of the radio. Tracking is controlled on the radio.",
    "Appui sur un VFO : le mettre en service. Sur sa fréquence : la changer. Sur son mode : le choisir." to
        "Tap a VFO: make it the active one. Its frequency: change it. Its mode: pick it.",
    "Appui sur la fréquence : la changer. Sur le mode : le choisir." to
        "Tap the frequency: change it. The mode: pick it.",
    "VFO {} : VFO ou mémoire" to
        "VFO {}: VFO or memory",
    "Mémoire" to
        "Memory",
    "Arrêter le scan" to
        "Stop the scan",
    "Scan : pas sur le VFO de l'APRS" to
        "Scan: not on the APRS VFO",
    "Scan : aucun canal coché" to
        "Scan: no channel ticked",
    "Scan des {} canaux cochés" to
        "Scan the {} ticked channels",
    "Canaux mémoire" to
        "Memory channels",
    "Lecture des canaux du poste…" to
        "Reading the channels of the radio…",
    "Aucun canal mémoire dans le poste." to
        "No memory channel in the radio.",
    "Mode du poste" to
        "Mode of the radio",
    "FM large (25 kHz)" to
        "Wide FM (25 kHz)",
    "FM étroite (12,5 kHz)" to
        "Narrow FM (12.5 kHz)",
    "DISC large" to
        "Wide DISC",
    "DISC étroit" to
        "Narrow DISC",
    "Décodeur sur le VFO {}" to
        "Decoder on VFO {}",
    "Aucun" to
        "None",
    "Les trames s'affichent ici et dans Décodage. L'écran d'un décodeur : volet Décodage." to
        "The frames show here and in Decoding. The screen of a decoder: Decoding tab.",
    "Décodeur sur VFO : VFO A ou B seulement." to
        "Decoder on a VFO: VFO A or B only.",
    "Décodeur sur un VFO : mettre le poste en deux VFO (Display → 2 VFO). " to
        "Decoder on a VFO: set the radio to two VFOs (Display → 2 VFO). ",
    "L'écran d'un décodeur : volet Décodage." to
        "The screen of a decoder: Decoding tab.",
    "Décodeurs" to
        "Decoders",
    "Téléchargement… %.1f Mo" to
        "Downloading… %.1f MB",
    "Aucune liste : téléchargez-la (" to
        "No list: download it (",
    "10 Mo" to
        "10 MB",
    "14 Mo" to
        "14 MB",
    "2 Mo" to
        "2 MB",
    "{} fréquences, liste du " to
        "{} frequencies, list of ",
    "{} relais, liste du " to
        "{} repeaters, list of ",
    "Télécharger" to
        "Download",
    "Mettre à jour" to
        "Update",
    "Autour du locator {}" to
        "Around locator {}",
    "Autour du téléphone ({})" to
        "Around the phone ({})",
    "Position du téléphone en attente…" to
        "Waiting for the position of the phone…",
    "Pas de position : activez-la, ou donnez un locator." to
        "No position: turn it on, or give a locator.",
    "118 à 137 MHz, AM. Les canaux créés sont en écoute seule." to
        "118 to 137 MHz, AM. The channels created are receive only.",
    "FM seulement : ce que le poste sait faire" to
        "FM only: what the radio can do",
    "Téléchargez la liste des relais." to
        "Download the repeater list.",
    "Il manque le centre de la recherche." to
        "The centre of the search is missing.",
    "Aucune fréquence aviation à moins de {} km." to
        "No aviation frequency within {} km.",
    "Aucun relais à moins de {} km." to
        "No repeater within {} km.",
    "corrigé" to
        "edited",
    "déjà dans le poste" to
        "already in the radio",
    "AM, écoute seule" to
        "AM, receive only",
    "  CTCSS %.1f (hors table)" to
        "  CTCSS %.1f (not in the table)",
    "Canaux non corrigés :" to
        "Channels not edited:",
    "Connectez le poste pour créer les canaux." to
        "Connect the radio to create the channels.",
    "Ce poste ne donne pas ses canaux par la liaison : son firmware est à mettre à jour." to
        "This radio does not give its channels over the link: its firmware needs updating.",
    "Il ne reste que {} place(s) dans le poste." to
        "Only {} slot(s) left in the radio.",
    "{} canaux créés dans le poste." to
        "{} channels created in the radio.",
    "1 canal créé dans le poste." to
        "1 channel created in the radio.",
    "{} sur {} canaux créés : le poste n'a pas confirmé la suite." to
        "{} of {} channels created: the radio did not confirm the rest.",
    "Création… {} / {}" to
        "Creating… {} / {}",
    "Cochez des fréquences" to
        "Tick some frequencies",
    "Cochez des relais" to
        "Tick some repeaters",
    "Créer {} canaux" to
        "Create {} channels",
    "Créer 1 canal" to
        "Create 1 channel",
    "Relais {}" to
        "Repeater {}",
    " (corrigé)" to
        " (edited)",
    "Garder et cocher" to
        "Keep and tick",
    "Tout" to
        "All",
    "SO" to
        "SW",
    "O" to
        "W",
    "NO" to
        "NW",
    "Lire la position du téléphone" to
        "Read the position of the phone",
    "GPS et réseau. Elle centre la recherche des relais." to
        "GPS and network. It centres the repeater search.",
    "La position est coupée dans les réglages du téléphone." to
        "Location is turned off in the settings of the phone.",
    "En attente d'une position…" to
        "Waiting for a position…",
    "Lecture arrêtée." to
        "Reading stopped.",
    "Réseau" to
        "Network",
    ", précision {} m" to
        ", accuracy {} m",
    "  route {}°" to
        "  course {}°",
    "il y a {} s" to
        "{} s ago",
    "il y a {} min" to
        "{} min ago",
    "il y a {} h" to
        "{} h ago",
    "il y a {} j" to
        "{} d ago",
    "Donner la position au poste" to
        "Give the position to the radio",
    "Pour les postes sans GPS (UV-5R Mini) : leur balise APRS part de là où est le téléphone. " to
        "For radios without GPS (UV-5R Mini): their APRS beacon is sent from where the phone is. ",
    "Envoyée à chaque changement et toutes les 30 s, liaison connectée." to
        "Sent on every change and every 30 s while the link is up.",
    "Liaison coupée : rien n'est envoyé." to
        "Link down: nothing is sent.",
    "Pas encore de position à envoyer." to
        "No position to send yet.",
    "Le poste a pris la position (il y a {} s)." to
        "The radio took the position ({} s ago).",
    "Le poste n'a pas accusé réception : son firmware ne connaît peut-être pas encore cette fonction." to
        "The radio did not acknowledge: its firmware may not know this feature yet.",
    "Nouvelle fréquence" to
        "New frequency",
    "Régler" to
        "Set",
    "Fréquence (MHz)" to
        "Frequency (MHz)",
    "Le poste décode, l'appli affiche. Choisir un mode bascule le poste " to
        "The radio decodes, the app displays. Picking a mode switches the radio ",
    "(écran compris)." to
        "(screen included).",
    "%d trame(s)" to
        "%d frame(s)",
    "En attente de trames décodées…" to
        "Waiting for decoded frames…",
    "Réception SSTV du poste" to
        "SSTV reception of the radio",
    "Image SSTV reçue par le poste" to
        "SSTV picture received by the radio",
    "Aucune image chez le poste" to
        "No picture in the radio",
    "Transfert de l'image entière {} % " to
        "Transferring the whole picture {} % ",
    "Image entière {} x {} " to
        "Whole picture {} x {} ",
    "— rangée dans Images/MultiRX" to
        "— saved in Pictures/MultiRX",
    "Réception {}  ligne {}/{}" to
        "Receiving {}  line {}/{}",
    "Image complète ({}) — {} reçue(s)" to
        "Complete picture ({}) — {} received",
    "Mettez le poste en mode SSTV (ci-dessous) pour recevoir." to
        "Put the radio in SSTV mode (below) to receive.",
    "Mode SSTV sur le poste" to
        "SSTV mode on the radio",
    "Émettre la photo du poste" to
        "Transmit the photo of the radio",
    "La photo émise est celle envoyée par l'onglet Photo ; le poste doit être " to
        "The photo transmitted is the one sent from the Photo tab; the radio must be ",
    "en FM, sur la bonne fréquence." to
        "in FM, on the right frequency.",
    "Émission {} %" to
        "Transmitting {} %",
    "Arrêter l'émission" to
        "Stop transmitting",
    "Émettre maintenant" to
        "Transmit now",
    "Dernière image : envoyée." to
        "Last picture: sent.",
    "Dernière émission arrêtée." to
        "Last transmission stopped.",
    "Émission interdite sur cette fréquence." to
        "Transmission not allowed on this frequency.",
    "Échec de la dernière émission." to
        "The last transmission failed.",
    "inconnu" to
        "unknown",
    "Nom de ce poste" to
        "Name of this radio",
    "{} · adresse {}" to
        "{} · address {}",
    "Étiquette (vide = le modèle)" to
        "Label (empty = the model)",
    "Modèle" to
        "Model",
    "Celui qu'il annonce ({})" to
        "The one it reports ({})",
    "Oublier ce poste" to
        "Forget this radio",
    "jamais" to
        "never",
    "à l'instant" to
        "just now",
    "Choisis ({}/{})" to
        "Chosen ({}/{})",
    "Tous ({})" to
        "All ({})",
    "Chercher (nom ou numéro NORAD)" to
        "Search (name or NORAD number)",
    "Recherche chez CelesTrak…" to
        "Searching CelesTrak…",
    "Ajouter le satellite {} (CelesTrak)" to
        "Add satellite {} (CelesTrak)",
    "Toute la base SatNOGS" to
        "The whole SatNOGS database",
    "météo, observation et étages de lanceur compris" to
        "weather, observation and rocket stages included",
    "ses satellites amateurs seulement" to
        "its amateur satellites only",
    "Éléments képlériens : CelesTrak (groupe amateur), AMSAT et la base SatNOGS, le plus " to
        "Keplerian elements: CelesTrak (amateur group), AMSAT and the SatNOGS database, the most ",
    "récent des trois, mis à jour toutes les 12 h ; plus les satellites ajoutés par leur " to
        "recent of the three, updated every 12 h; plus the satellites added by their ",
    "numéro NORAD, pris chez CelesTrak un par un. " to
        "NORAD number, fetched from CelesTrak one by one. ",
    "Fréquences : SatNOGS DB (CC BY-SA 4.0), chaque semaine. Vos choix et vos fréquences " to
        "Frequencies: SatNOGS DB (CC BY-SA 4.0), every week. Your choices and your frequencies ",
    "passent avant SatNOGS. « Déc. » dit le décodeur qui va avec une fréquence : le poste " to
        "come before SatNOGS. “Dec.” tells the decoder that goes with a frequency: the radio ",
    "gardera jusqu'à quatre émetteurs par satellite, un de chaque genre (voix ou relais, " to
        "will keep up to four transmitters per satellite, one of each kind (voice or repeater, ",
    "APRS, SSTV, télémétrie)." to
        "APRS, SSTV, telemetry).",
    "Éléments {} · fréquences {}" to
        "Elements {} · frequencies {}",
    "Téléchargement de CelesTrak, de l'AMSAT et de SatNOGS…" to
        "Downloading from CelesTrak, AMSAT and SatNOGS…",
    " : les autres sources ou les données d'avant servent." to
        ": the other sources or the earlier data are used.",
    "Poste non connecté : la table partira à la connexion." to
        "Radio not connected: the table will be sent on connection.",
    "Poste non connecté." to
        "Radio not connected.",
    "Ce poste ne gère pas les satellites." to
        "This radio does not handle satellites.",
    "Le firmware du poste ne connaît pas les satellites : mettez-le à jour." to
        "The firmware of the radio does not know satellites: update it.",
    "Poste : aucun satellite." to
        "Radio: no satellite.",
    "Poste : {} satellites, à jour (table du {})." to
        "Radio: {} satellites, up to date (table of {}).",
    "Poste : {} satellites, table du {} : pas la dernière." to
        "Radio: {} satellites, table of {}: not the latest.",
    "Mettre le poste à jour tout seul" to
        "Update the radio automatically",
    "Envoyer ({})" to
        "Send ({})",
    "  · ajouté" to
        "  · added",
    "  · modifié" to
        "  · edited",
    "aucune fréquence reçue par le poste" to
        "no frequency the radio can receive",
    "descente illisible" to
        "downlink unreadable",
    "descente hors de 108-660 MHz" to
        "downlink outside 108-660 MHz",
    "montée illisible" to
        "uplink unreadable",
    "montée hors de 136-174 / 400-520 MHz" to
        "uplink outside 136-174 / 400-520 MHz",
    "CTCSS illisible" to
        "CTCSS unreadable",
    "CTCSS hors de 60-260 Hz" to
        "CTCSS outside 60-260 Hz",
    "Nom" to
        "Name",
    "12,5 kHz" to
        "12.5 kHz",
    "Déc. " to
        "Dec. ",
    "Retirer" to
        "Remove",
    "Autres fréquences de SatNOGS :" to
        "Other SatNOGS frequencies:",
    "Fréquence {} : {}." to
        "Frequency {}: {}.",
    "Clair" to
        "Light",
    "Sombre bleu nuit, cyan et orange" to
        "Dark night blue, cyan and orange",
    "Fond clair, lisible dehors" to
        "Light background, readable outdoors",
    "Noir pur, ambre, chasse fixe" to
        "Pure black, amber, monospace",
    "Données" to
        "Data",
    "Linéaire" to
        "Linear",
    "Autre" to
        "Other",
    "hors portée" to
        "out of reach",
    "{} satellites au plus dans le poste." to
        "{} satellites at most in the radio.",
    "Numéro NORAD incorrect." to
        "Wrong NORAD number.",
    "{} satellites ajoutés à la main au plus." to
        "{} satellites added by hand at most.",
    "CelesTrak ne répond pas ({})." to
        "CelesTrak does not answer ({}).",
    "CelesTrak ne connaît pas le satellite {}." to
        "CelesTrak does not know satellite {}.",
    "réponse inattendue" to
        "unexpected answer",
    "SatNOGS noms ({})" to
        "SatNOGS names ({})",
    "SatNOGS éléments ({})" to
        "SatNOGS elements ({})",
    "SatNOGS fréquences ({})" to
        "SatNOGS frequencies ({})",
    "CelesTrak : {} ajouté(s) non repris" to
        "CelesTrak: {} added one(s) not fetched",
    "Injoignable : " to
        "Unreachable: ",
    "Sortie son du téléphone indisponible." to
        "Phone sound output not available.",
    "Premier poste trouvé" to
        "First radio found",
    "UV-5R Mini / autre" to
        "UV-5R Mini / other",
    "pas de réponse" to
        "no answer",
    "Connexion Bluetooth au poste impossible ({})." to
        "Cannot connect to the radio over Bluetooth ({}).",
    "La liaison Bluetooth s'est coupée ({}, code {})." to
        "The Bluetooth link dropped ({}, code {}).",
    "Le poste ne répond pas ({}{})." to
        "The radio does not answer ({}{}).",
    "lecture des services" to
        "reading the services",
    "Ce n'est pas le module du poste." to
        "This is not the module of the radio.",
    "taille des paquets" to
        "packet size",
    "Liaison Bluetooth fermée." to
        "Bluetooth link closed.",
    "La liaison Bluetooth s'est coupée." to
        "The Bluetooth link dropped.",
    "Écriture Bluetooth impossible." to
        "Bluetooth write failed.",
    "Liaison avec le poste" to
        "Link with the radio",
    "Liaison Bluetooth permanente avec le poste" to
        "Permanent Bluetooth link with the radio",
    "liaison avec le poste…" to
        "linking with the radio…",
    "connecté au {}" to
        "connected to the {}",
    "connecté au poste" to
        "connected to the radio",
    "recherche du poste…" to
        "looking for the radio…",
    "liaison perdue, nouvel essai…" to
        "link lost, trying again…",
    "liaison coupée" to
        "link down",
    "n°%02d → %s, en attente d'émission par le poste" to
        "#%02d → %s, waiting for the radio to transmit",
    "n°%02d envoyé %d/3 → %s, attente d'ack" to
        "#%02d sent %d/3 → %s, waiting for the ack",
    "n°%02d ACQUITTÉ par %s" to
        "#%02d ACKNOWLEDGED by %s",
    "n°%02d sans ack (%s)" to
        "#%02d no ack (%s)",
    "rien d'envoyé" to
        "nothing sent",
    "remis au poste" to
        "handed to the radio",
    "n°%02d, en attente d'émission" to
        "#%02d, waiting to be transmitted",
    "n°%02d émis %d/3, attente d'ack" to
        "#%02d transmitted %d/3, waiting for the ack",
    "n°%02d acquitté" to
        "#%02d acknowledged",
    "refusé par le poste" to
        "refused by the radio",
    "n°%02d sans ack" to
        "#%02d no ack",
    "sans ack" to
        "no ack",
    "photo en cours" to
        "photo transfer in progress",
    "Bluetooth du téléphone éteint" to
        "Bluetooth of the phone is off",
    "Le poste choisi" to
        "The chosen radio",
    "{} introuvable ({} autre(s) poste(s) vu(s))" to
        "{} not found ({} other radio(s) seen)",
    "{} introuvable : son Bluetooth est-il allumé ?" to
        "{} not found: is its Bluetooth on?",
    "poste introuvable : Service → BT → ON ?" to
        "radio not found: Service → BT → ON?",
    "connecté au poste (MTU {}, écritures de {} o)" to
        "connected to the radio (MTU {}, {}-byte writes)",
    "POLL écriture en échec" to
        "POLL write failed",
    "liaison coupée : {}" to
        "link down: {}",
    "Le poste n'a pas confirmé le changement." to
        "The radio did not confirm the change.",
    "Le poste n'a pas pu enregistrer (mémoire pleine ?)." to
        "The radio could not save (memory full?).",
    "le poste a refusé l'envoi : indicatif (Call) réglé ? mode FM ?" to
        "the radio refused the message: callsign (Call) set? FM mode?",
    "pas de photo dans le poste : envoyez-en une (onglet Photo)" to
        "no photo in the radio: send one (Photo tab)",
    "le poste émet déjà une image" to
        "the radio is already transmitting a picture",
    "émission SSTV refusée par le poste" to
        "SSTV transmission refused by the radio",
    "changement de mode refusé par le poste" to
        "mode change refused by the radio",
    "terminé" to
        "done",
    "refusé : la zone image du poste contient d'autres données" to
        "refused: the picture area of the radio holds other data",
    "erreur d'écriture dans la mémoire du poste" to
        "write error in the memory of the radio",
    "l'image n'est pas arrivée intacte" to
        "the picture did not arrive intact",
    "demande refusée par le poste" to
        "request refused by the radio",
    "le poste est en train d'émettre une image" to
        "the radio is transmitting a picture",
    "réponse inconnue ({})" to
        "unknown answer ({})",
    "refusé : la zone du patch dans la mémoire du poste contient d'autres données" to
        "refused: the patch area in the memory of the radio holds other data",
    "le patch n'est pas arrivé intact dans le poste" to
        "the patch did not arrive intact in the radio",
    "le poste est en train de charger le patch : quittez l'écran HF et recommencez" to
        "the radio is loading the patch: leave the HF screen and try again",
    "refusé : la zone des satellites dans la mémoire du poste contient d'autres données" to
        "refused: the satellite area in the memory of the radio holds other data",
    "la table n'est pas arrivée intacte dans le poste" to
        "the table did not arrive intact in the radio",
    "table refusée par le poste (firmware trop ancien ?)" to
        "table refused by the radio (firmware too old?)",
    "Le poste ne répond pas. Vérifiez que BT est sur ON (Modes → SSTV → BT)." to
        "The radio does not answer. Check that BT is ON (Modes → SSTV → BT).",
    "Réponse du poste incomplète." to
        "Incomplete answer from the radio.",
    "Image vide." to
        "Empty picture.",
    "Image trop grande : {} Ko pour {} Ko dans le poste." to
        "Picture too large: {} KB for {} KB in the radio.",
    "La liaison avec le poste est coupée." to
        "The link with the radio is down.",
    "Liste officielle du REF (r-e-f.org), France seulement." to
        "Official list of the REF (r-e-f.org), France only.",
    "hearham (monde)" to
        "hearham (world)",
    "hearham.com, liste mondiale tenue par ses utilisateurs : des erreurs." to
        "hearham.com, worldwide list kept by its users: some errors.",
    "Fréquences des aérodromes (OurAirports, monde) : tour, sol, ATIS, approche… Écoute AM seulement." to
        "Airfield frequencies (OurAirports, world): tower, ground, ATIS, approach… AM receive only.",
    "Téléchargement impossible : {}." to
        "Download failed: {}.",
    "réponse {}" to
        "answer {}",
    "liste incomplète ({} relais)" to
        "incomplete list ({} repeaters)",
    "liste incomplète ({} fréquences)" to
        "incomplete list ({} frequencies)",
    "liste du REF illisible ({} relais) : la page a peut-être changé" to
        "REF list unreadable ({} repeaters): the page may have changed",
)
