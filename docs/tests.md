# Cahier de tests — Cobblemon Shiny Race

Règle : un test est **OK** seulement avec une preuve (capture d'écran ou ligne de log). Sinon il est **KO** ou **NON TESTÉ**.

## Automatique (`./gradlew runGametest`)
Chance par joueur (0, 30, 100 %), paliers, fabrication, vol, sacrifice, équipe du stade, mini-duel, légendaire, combat sauvage, et une partie entière à deux joueurs simulés.

## En jeu (monde normal neuf, Fabric 1.21.1, Cobblemon 1.8.4)
- A1. `/shiny menu` : réglages lisibles, « Lancer la partie » démarre le chrono et propose le starter.
- A2. Tableau en bas à droite : pourcentages, défis et progression ; H le cache.
- A3. `/shiny debug palier <joueur> 5` : feux d'artifice, puis tout ce qui apparaît autour de lui est shiny.
- A4. Un shiny apparu : son, rayon de lumière, flèche dans la bonne direction, y compris chez le rival.
- A5. Capture du shiny de l'autre : message « VOL ! ».
- B1. `/shiny debug eclair`, `/shiny debug legendaire`, `/shiny debug duel`.
- B2. Relâcher 3 shiny depuis le PC : message de sacrifice, clic sur le défi à valider.
- C1. `/shiny arena` : stade recollé, équipe de shiny niveau 50, combat, bilan.

## À mesurer pendant la première vraie partie
Temps pour atteindre chaque palier, nombre de shiny par minute à 100 %.
