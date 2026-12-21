# MultiRX Link

Application Android qui pilote les postes radio amateur de la famille
Sarsat par leur liaison Bluetooth : **un seul programme pour tous les
appareils**, chacun reconnu à sa réponse d'interrogation.

| Modèle annoncé | Poste |
|---|---|
| 1 | RD-55 Pro |
| 2 | RT-950 (poste à trois VFO) |
| 3 | UV-5R Mini |
| 4 | RM-08 (deux VFO) |

Les onglets sont rangés par ordre alphabétique et s'affichent selon ce que
le poste sait faire : les fonctions
propres aux postes à écran reporté (Satellites, HF) restent cachées
ailleurs, la tuile d'alternat et de son par le téléphone n'apparaît que
sur le poste qui la gère, le nombre de VFO suit le modèle.

## Deux langues

L'appli est en français et en anglais (Paramètres → Langue). Sans choix
enregistré, elle suit le téléphone : français s'il est en français, anglais
sinon. Le français est le texte source, écrit dans le code ; l'anglais est
le dictionnaire `En.kt`, rangé par texte français. Tout texte montré passe
par `L("…")` (`I18n.kt`), les parties variables notées `{}` :
`L("Canal {}", n)`. Un texte ajouté sans traduction fait échouer l'essai
`I18nTest`. Les textes que le poste écrit lui-même sur son écran satellites
arrivent en français : `radioText()` traduit ceux que l'appli connaît.

## Ce que l'appli fait

- **Liaison** : module « WX_UART2BLE » du RD-55 ou module « walkie-talkie »
  des autres postes (passé à 115 200 bauds), service FFE0.
- **Choix du poste** : le module du RT-950 et celui du RM-08 annoncent le
  même nom, « walkie-talkie », et ce nom ne peut pas être changé (le poste
  n'a aucune commande pour cela, et la caractéristique du nom est en lecture
  seule dans le module). Chaque poste est donc retenu sous l'adresse de son
  module : son modèle est appris à la première interrogation, il reçoit le
  nom qu'on veut lui donner, et le menu du bouton de connexion laisse viser
  ce poste-là et pas un autre — y compris entre deux postes du même modèle,
  encore inconnus, départagés par la fin de leur adresse. Le modèle se
  corrige à la main si la reconnaissance se trompe.
- **Messages** : écriture, accusés, historique, position.
- **Canaux** : lecture, édition, tri par distance, locator.
- **Écran** : copie de l'écran principal du poste, alternat et son par le
  téléphone (voix en ADPCM sur la liaison de données).
- **Carte** : stations APRS entendues, relais du REF, stations FT8.
- **SSTV** : envoi d'une photo au poste.
- **HF** : récepteur HF du poste, FT8 / FT4 / CW / RTTY, patch SSB du
  SI4732 cherché dans le fichier de mise à jour d'origine (.binX ou .BTF,
  les deux chiffrements sont connus ; le patch appartient à Silicon Labs
  et n'est pas dans ce dépôt).
- **Satellites** : éléments képlériens de CelesTrak (groupe amateur), de
  l'AMSAT et de la base SatNOGS, satellites ajoutables par leur numéro
  NORAD, fréquences de SatNOGS avec le décodeur qui va avec (SSTV, APRS,
  CW), table envoyée au poste.

## Construire

```sh
ANDROID_HOME=~/Android/Sdk ./gradlew :app:testDebugUnitTest   # les tests
ANDROID_HOME=~/Android/Sdk ./gradlew :app:assembleDebug       # l'APK
```

L'APK est signée avec la clé de débogage de la machine, pour que les mises
à jour s'installent par-dessus la précédente sans désinstaller. Elle se
trouve dans `app/build/outputs/apk/debug/app-debug.apk`.

Les tests du patch SSB essaient le vrai firmware si son chemin est donné :
`STOCK_BINX=/chemin/fichier.binX` ou `STOCK_BTF=/chemin/fichier.BTF`.

## Licence

GPL-3.0-or-later, comme les firmwares qu'elle accompagne.
