# Règles pour les agents

- Yann décide de l'idée, de la direction artistique et de l'équilibrage (`docs/decisions.md`). Conception : https://claude.ai/artifact/N2UspC2oez29n3DU9PfW68
- Textes du jeu : une clé dans `fr_fr.json` **et** `en_us.json` (les deux en français, choix de Yann). Les noms des éléments sont dans `recipes.json`.
- Équilibrage dans `AlchemyConfig`, jamais de nombre magique. Hasard de jeu : `GameManager.random()`.
- Logique côté serveur (`Workshop` revérifie tout). Jamais de classe `net.minecraft.client.*` dans `src/main`.
- Recettes préparées à l'avance, jamais d'IA pendant la partie. Une même paire donne toujours le même résultat.
- Un nouvel élément : une entrée dans `elements`, au moins une recette (ou `scan_only`), et un Pokémon différent des autres. Un légendaire doit demander un élément `scan_only`. Les tests le vérifient.
- Fichiers non redistribuables (maps, add-ons) jamais dans Git.

## Tests
`python3 tools/ci/check.py`, `./gradlew build` (JUnit : cohérence du livre), `./gradlew runGametest` (atelier et partie entière avec le vrai Cobblemon), `tools/ci/server-smoke.sh`. La CI lance tout ; on ne fusionne que si elle est verte.
