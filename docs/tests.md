# Cahier de tests — Cobblemon Shiny Race

Règle : un test est **OK** seulement avec une preuve (capture d'écran ou ligne de log). Sinon il est **KO** ou **NON TESTÉ**.

## Automatique (`./gradlew runGametest`)
Chance par joueur (0, 30, 100 %), paliers, fabrication, vol, sacrifice, équipe du stade, mini-duel, légendaire, combat sauvage, stade enregistré puis recollé, et une partie entière à deux joueurs simulés.

## En jeu (monde normal neuf, Fabric 1.21.1, Cobblemon 1.8.4)
- A1. `/shiny menu` : réglages lisibles, « Lancer la partie » démarre le chrono et propose le starter.
- A2. En bas à droite : heure, têtes et pourcentages ; Tab montre la feuille des défis, H cache tout.
- A3. `/shiny debug palier <joueur> 5` : feux d'artifice, puis tout ce qui apparaît autour de lui est shiny.
- A4. Un shiny apparu : son, rayon de lumière, étincelle et distance au-dessus de lui, pointe de flèche s'il est hors champ, y compris chez le rival.
- A5. Capture du shiny de l'autre : message « VOL ! ».
- B1. `/shiny debug eclair`, `/shiny debug legendaire`, `/shiny debug duel`.
- B2. Relâcher 3 shiny depuis le PC : message de sacrifice, clic sur le défi à valider.
- C1. `/shiny arena` : stade recollé, équipe de shiny niveau 50, combat, bilan.

## Déjà vu en jeu (2026-12-22, serveur et deux vrais clients dans le cloud)
- Menu, tableau, flèche et rayon, défi éclair, lancement du mini-duel, bilan : OK.
- Chances : 54 shiny sur 54 apparitions à 100 %, 0 sur 50 à 0 %, en même temps.
- Capture avec une vraie Ball et vol du shiny de l'autre, capture du légendaire : OK.
- Sacrifice de 3 shiny depuis un vrai bloc PC, puis clic sur le défi : OK.
- Stade réel (4 556 344 blocs) recollé et combat final lancé dedans, avec un serveur limité à 2 Go : OK. Avant `ArenaFile` (ancien nom : `StadiumFile`), le serveur plantait par manque de mémoire à 2,5 Go.
- Rythme : à 100 %, en se déplaçant sans arrêt (environ 5 blocs par seconde), 108 shiny apparus en 3 min, soit 36 par minute.

NON TESTÉ : vraie partie de 2 h (temps pour atteindre chaque palier, surtout les défis de niveau 30 et 50).
