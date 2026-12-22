# Conception — Cobblemon Shiny Race

Version complète, avec l'analyse des vidéos : https://claude.ai/artifact/Qq16oriYZYGRGN8YBeWRbi

## En une phrase
Deux joueurs partent de 0 % de chances de shiny, montent à 100 % par des défis, se disputent les shiny, puis s'affrontent au stade avec ceux qu'ils ont capturés.

## Où est quoi
- `race/Race` : paliers, progression, sacrifice. `race/Challenge` : la liste des 20 défis (4 par palier, 3 tirés).
- `race/ChallengeEvents` : écoute Cobblemon (capture, combat, évolution, pêche…) et fait avancer les défis.
- `race/ShinyChance` : la chance de shiny de chaque joueur.
- `race/ShinySpotter` : son, rayon de lumière, cible de la flèche, et vol.
- `race/FlashChallenge` : défi éclair. `race/Finale` : légendaire shiny. `race/ShinyTeam` : équipe du stade.
- `game/GameManager` : chrono et déroulé. `game/MidDuel` : mini-duel. `game/ArenaStructure`, `game/ArenaBattles` : stade et combat final.
- `game/Show` : tout ce que la partie montre (enseigne, duel, boss, Panthéon, notifications), avec un titre ou un message de Minecraft pour un client sans le mod. `client/Scenes` et `client/Stage` : dessin de ces scènes. `client/PokeArt` : images des Pokémon. `client/Notices` : notifications.
- `client/RaceHud` : HUD, barre du légendaire et repère. `client/SetupScreen` : menu en stand de foire. `client/FairGui` : dessin commun à tous les mods, avec la planche de `tools/art/fairground.py`.

## Pistes pour la suite
- « Intrus » : un Pokémon qui se fait passer pour un shiny.
- Écran de bilan de fin à la place du chat.
- Sauvegarde de la partie si le jeu se ferme.
