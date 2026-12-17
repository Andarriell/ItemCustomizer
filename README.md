# ItemCustomizer

Plugin Paper pour créer des items personnalisés en jeu, par menus : objets RP, récompenses d'événement, items à pouvoirs.
Les items d'autres plugins se personnalisent aussi, et les boissons de
[TheBrewingProject](https://github.com/BreweryTeam/TheBrewingProject) sont proposées directement dans les menus.

## Ce qu'il fait

- **Éditeur en menus** : nom et description en couleur (MiniMessage ou `&c`), rareté, apparence, têtes, potions,
  enchantements, attributs.
- **Pouvoirs** : actions au clic (messages, effets, commandes...), effets passifs, protections, recharge et nombre
  d'utilisations.
- **Bibliothèque** : items enregistrés, à prendre ou à donner ; `{joueur}`, `{date}`, `{numero}` et `{max}` sont remplacés
  au moment du don. Éditions limitées et certificats d'authenticité.
- **Items des autres plugins** : leur plugin d'origine est reconnu et sert de filtre dans la bibliothèque. Avec
  TheBrewingProject, les boissons se prennent depuis « Créer un objet », par recette et par qualité, scellées ou non, avec
  une bouteille souvenir si on veut. Un tonneau ou un alambic ne peut pas effacer une boisson personnalisée.

## Installation

| | Version |
|---|---|
| Paper | 26.2 |
| Java | 25 |
| TheBrewingProject (facultatif) | 3.3.3 |

Télécharger le jar dans les [releases](https://github.com/Andarriell/ItemCustomizer/releases) (ou le
[compiler](#compiler)), le mettre dans `plugins/`, en retirant l'ancienne version, et redémarrer le serveur. Au démarrage,
un cadre dans la console indique ce qui est chargé.

La commande est `/icustom` (nom complet : `/itemcustomizer`). Le raccourci `/ic` marche aussi, sauf avec CMI, qui le garde
pour lui.

## Permissions

Chaque niveau comprend le précédent.

| Permission | Par défaut | Permet |
|---|---|---|
| `itemcustomizer.utiliser` | tous | profiter des pouvoirs des items reçus |
| `itemcustomizer.animateur` | op | ouvrir la bibliothèque, prendre et donner ses items, sauf ceux qui lancent des commandes |
| `itemcustomizer.staff` | op | créer et modifier les items, éditions limitées, commandes dans les items (celles que `config.yml` permet) |
| `itemcustomizer.admin` | op | supprimer de la bibliothèque, `reload` |

Avec LuckPerms, par exemple : `/lp group <groupe> permission set itemcustomizer.animateur true`.

### Commandes lancées par les items

Dans le menu « Actions » d'un item, « Commande console » ouvre une fenêtre où l'écrire, comme celle du bloc de commande. Un clic
droit sur une commande déjà dans l'item la modifie.

C'est la console qui les lance, donc elles marchent même pour un joueur qui n'en a pas la permission. Écrire `{joueur}` à la
place du pseudo de celui qui utilise l'item : `give {joueur} diamond 3`, `spawn {joueur}`.

Un item ne peut lancer que les commandes listées dans `config.yml`, une par ligne, juste leur nom. Au départ :

```yaml
commandes-permises:
  - give
  - effect
  - xp
  - spawn
  - home
  - warp
```

Pour en ajouter une : écrire son nom dans la liste, puis `/icustom reload`. Ça ne se fait pas en jeu, exprès : un compte de
l'équipe volé ne peut pas s'en servir pour devenir opérateur.

> **Attention** : n'ajouter que des commandes sans danger.
> `op` est toujours refusée. Les autres commandes trop puissantes (`lp`, `execute`, `sudo`...) doivent être écrites en entier,
> par exemple `lp user {joueur} parent addtemp vip 1d` : seule cette commande exacte est alors permise.

## Commandes

| Commande | Rôle | Permission |
|---|---|---|
| `/icustom` | éditeur de l'item en main ; bibliothèque pour un animateur | animateur |
| `/icustom biblio`, `/icustom liste` | bibliothèque en menu, liste des identifiants | animateur |
| `/icustom prendre <id> [quantité]` | prendre un item | animateur |
| `/icustom donner <joueur\|@a> <id> [quantité]` | donner un item, aussi depuis la console | animateur (pour `@a`, aussi `minecraft.command.selector`) |
| `/icustom info` | authenticité et protections de l'item en main | animateur |
| `/icustom creer`, `/icustom nom`, `/icustom lore` | créer un item, changer son nom ou sa description | staff |
| `/icustom sauver <id> [remplacer]` | enregistrer l'item en main | staff |
| `/icustom edition <id> <nombre\|illimitee>` | édition limitée | staff |
| `/icustom supprimer <id>` | retirer de la bibliothèque | admin |
| `/icustom reload` | recharger les fichiers | admin |
| `/icustom aide` | les commandes auxquelles on a droit | animateur |

## Fichiers (`plugins/ItemCustomizer/`)

| Fichier | Contenu |
|---|---|
| `config.yml` | réglages et commandes permises aux items, commentés dans le fichier |
| `creation.yml` | items proposés par « Créer un objet » |
| `raretes.yml` | paliers de rareté |
| `bibliotheque.yml` | items enregistrés |
| `cle-actions.key` | **clé secrète** qui signe les pouvoirs et les certificats |

`cle-actions.key` ne doit jamais être partagée ni publiée : avec elle, on peut fabriquer un item qui lance les commandes
permises, ou une fausse récompense. Si elle est perdue, les pouvoirs des items existants ne fonctionnent plus. La sauvegarder
avec `bibliotheque.yml`.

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
