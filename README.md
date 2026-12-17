# ItemCustomizer

Plugin Paper pour créer des items personnalisés en jeu, par menus : objets RP, récompenses d'événement, items à pouvoirs.
Il édite aussi les recettes de [TheBrewingProject](https://github.com/BreweryTeam/TheBrewingProject) s'il est installé.

## Ce qu'il fait

- **Éditeur en menus** : nom et description en couleur (MiniMessage ou `&c`), rareté, apparence, têtes, potions,
  enchantements, attributs.
- **Pouvoirs** : actions au clic (messages, effets, commandes...), effets passifs, protections, recharge et nombre
  d'utilisations.
- **Bibliothèque** : items enregistrés, à prendre ou à donner ; `{joueur}`, `{date}`, `{numero}` et `{max}` sont remplacés
  au moment du don. Éditions limitées et certificats d'authenticité.
- **Brassage** (TheBrewingProject) : créer et modifier les recettes en jeu, les garder « en test » pour l'équipe avant de
  les ouvrir aux joueurs, utiliser les items de la bibliothèque comme ingrédients. L'éditeur signale les recettes qui ne
  marcheraient pas.
- **Indices de recettes** (BreweryRecipes) : papiers et livre à donner aux joueurs.

## Installation

| | Version |
|---|---|
| Paper | 26.2 |
| Java | 25 |
| TheBrewingProject (facultatif) | 3.3.3 |
| BreweryRecipes (facultatif, avec TheBrewingProject) | 2.1.0 |

Télécharger le jar dans les [releases](https://github.com/Andarriell/ItemCustomizer/releases) (ou le
[compiler](#compiler)), le mettre dans `plugins/`, en retirant l'ancienne version, et redémarrer le serveur. Au démarrage, un cadre dans la console indique ce qui est chargé.

La commande est `/icustom` (nom complet : `/itemcustomizer`). Le raccourci `/ic` marche aussi, sauf avec CMI, qui le garde
pour lui.

## Permissions

Chaque niveau comprend le précédent.

| Permission | Par défaut | Permet |
|---|---|---|
| `itemcustomizer.utiliser` | tous | profiter des pouvoirs des items reçus |
| `itemcustomizer.animateur` | op | ouvrir la bibliothèque, prendre et donner ses items, sauf ceux qui lancent des commandes |
| `itemcustomizer.staff` | op | créer et modifier les items, éditions limitées, recettes, commandes dans les items |
| `itemcustomizer.admin` | op | supprimer de la bibliothèque, `reload` |

Avec LuckPerms, par exemple : `/lp group <groupe> permission set itemcustomizer.animateur true`.

> **Attention** : `itemcustomizer.staff` équivaut à un accès à la console, puisqu'il permet de créer un item qui lance
> n'importe quelle commande. À réserver aux personnes de confiance.

## Commandes

| Commande | Rôle | Permission |
|---|---|---|
| `/icustom` | éditeur de l'item en main ; bibliothèque pour un animateur | animateur |
| `/icustom biblio`, `/icustom liste` | bibliothèque en menu, liste des identifiants | animateur |
| `/icustom prendre <id> [quantité]` | prendre un item | animateur |
| `/icustom donner <joueur\|@a> <id> [quantité]` | donner un item, aussi depuis la console | animateur |
| `/icustom info` | authenticité et protections de l'item en main | animateur |
| `/icustom creer`, `/icustom nom`, `/icustom lore` | créer un item, changer son nom ou sa description | staff |
| `/icustom sauver <id> [remplacer]` | enregistrer l'item en main | staff |
| `/icustom edition <id> <nombre\|illimitee>` | édition limitée | staff |
| `/icustom recettes` | recettes de TheBrewingProject | staff |
| `/icustom supprimer <id>` | retirer de la bibliothèque | admin |
| `/icustom reload` | recharger les fichiers | admin |
| `/icustom aide` | les commandes auxquelles on a droit | animateur |

## Fichiers (`plugins/ItemCustomizer/`)

| Fichier | Contenu |
|---|---|
| `config.yml` | réglages, commentés dans le fichier |
| `creation.yml` | items proposés par « Créer un objet » |
| `raretes.yml` | paliers de rareté |
| `bibliotheque.yml` | items enregistrés |
| `recettes-en-test.yml` | recettes réservées à l'équipe ; sans ce fichier, elles seraient ouvertes à tous |
| `sauvegardes-recettes/` | les 20 dernières copies de `recipes.yml`, une avant chaque écriture |
| `cle-actions.key` | **clé secrète** qui signe les pouvoirs et les certificats |

`cle-actions.key` ne doit jamais être partagée ni publiée : avec elle, on peut fabriquer un item qui lance des commandes en
console. Si elle est perdue, les pouvoirs des items existants ne fonctionnent plus. La sauvegarder avec `bibliotheque.yml`.

## Compiler

Il faut un JDK 25.

```
./gradlew build
```

Le jar sort dans `build/libs/`. Sous Windows : `gradlew.bat build`.

## Versions

Ce qui change d'une version à l'autre est dans le [journal des changements](CHANGELOG.md).

## Licence

[MIT](LICENSE) : réutilisation et modification libres, en gardant le nom de l'auteur.

`src/test/resources/brewing/recipes.yml` vient de TheBrewingProject (MIT aussi), sa licence est à côté.
