# Publication GitHub

Le projet se prépare depuis sa racine. Les fichiers locaux et Secrets restent
exclus par `.gitignore`. Les modèles `.env.*.example` peuvent être publiés.
Les contrôles de préparation portent sur les fichiers actuels ; l’historique Git
existant est conservé.

## Vérifier les changements préparés

```powershell
git status
git diff --cached --stat
git diff --cached --name-only
```

`.env.v1`, `.local/`, `.maven-test-cache/`, les JAR et les répertoires `target/`
ne doivent pas apparaître dans les fichiers à publier. Le modèle d’environnement
contient uniquement des valeurs à remplacer ; les valeurs locales ne sont pas changées.

## Choisir le dépôt distant

Créer un dépôt GitHub vide, par exemple `crm_microservices`, puis utiliser son URL.
Remplacer `VOTRE_COMPTE` dans la commande suivante. Le remote existant désigne
encore le dépôt d’origine ; il n’a pas été modifié automatiquement.

```powershell
git remote set-url origin https://github.com/VOTRE_COMPTE/crm_microservices.git
```

Si aucun remote `origin` n’existe, utiliser `git remote add origin` avec cette URL.
Cette opération conserve l’historique ; ne pas utiliser de push forcé pour résoudre
un conflit avec un dépôt distant déjà initialisé.

## Commit et push

Après revue des fichiers préparés :

```powershell
git commit -m "Prepare CRM Kubernetes and Dapr project"
git push -u origin main
```

Utiliser l’authentification GitHub du poste ; ne pas enregistrer de jeton dans
l’URL du remote ou dans un fichier du projet.

## Construction des images

Le workflow `build-images.yml` est **manuel** (`workflow_dispatch`) : un push
ne déclenche pas les constructions. Pour l’utiliser, configurer dans GitHub
Actions les secrets `DOCKERHUB_USERNAME` et `DOCKERHUB_TOKEN`, puis lancer le workflow.
Le déploiement local peut continuer à utiliser les images déjà construites.

[Déploiement Kubernetes](DEPLOIEMENT_KUBERNETES.md) · [Documentation](README.md)
