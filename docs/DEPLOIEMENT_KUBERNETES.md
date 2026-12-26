# Déploiement Kubernetes — commandes PowerShell

Toutes les commandes s’exécutent depuis la racine du projet, dans PowerShell.
Cible : contexte **docker-desktop**, namespace **crm-lab**, applications Linux.
Le laboratoire utilise les Services Kubernetes et Dapr ; Eureka est réservé à Compose.

**Premier déploiement : sections 1 à 7.** Pour un laboratoire déjà installé,
utiliser les commandes d’accès et d’exploitation des sections 7 à 10.
Les commandes ci-dessous sont documentées ; leur rédaction ne lance aucun déploiement.

## 1. Vérifier le poste et le cluster

Prérequis : Docker Desktop démarré avec Kubernetes activé, `kubectl`, Python,
PyYAML et la CLI Dapr. L’environnement expérimenté dispose d’environ 7,6 Gio de
mémoire Docker et d’un nœud. Aucune commande `kind create cluster` n’est nécessaire.

```powershell
Set-Location D:\crm-microservices
kubectl config get-contexts
kubectl config use-context docker-desktop
kubectl --context docker-desktop get nodes
kubectl --context docker-desktop get storageclass
python -c "import yaml; print('PyYAML disponible')"
Test-Path .env.v1
```

Attendre un nœud `Ready` et vérifier la présence d’une StorageClass par défaut.
Si PyYAML manque : `python -m pip install PyYAML`.
Si `.env.v1` manque, copier `.env.v1.example`, puis remplir les valeurs avant de
continuer. Conserver les clés de chiffrement si les bases contiennent déjà des données.
Les identifiants du premier administrateur sont dans `.env.v1` ; ne pas publier ce fichier.

## 2. Vérifier les images existantes

```powershell
docker image ls --format '{{.Repository}}:{{.Tag}}' | Select-String '^crm_microservices/'
```

| Images nécessaires | Utilisation |
|---|---|
| `crm_microservices/config-server:local`, `gateway-server:local` | Services techniques |
| `crm_microservices/user-service:local`, `customer-service:local`, `plan-service:local` | Services métier |
| `crm_microservices/contract-service:local`, `billing-service:local`, `notification-service:local` | Socle sans Dapr |
| `crm_microservices/billing-service:dapr-v2` | Billing avec Dapr |
| `crm_microservices/notification-service:dapr-v1` | Notification avec Dapr |

Le préfixe `crm_microservices/` s’applique à chaque image du tableau.
Ces images doivent être accessibles au runtime du cluster. Leur présence dans
Docker est une première vérification ; contrôler ensuite les événements des pods.
Les images d’infrastructure et de supervision seront téléchargées si elles manquent.

**Uniquement si les images applicatives manquent**, les construire depuis les
sources actuelles, puis nommer les variantes correspondant à ce code :

```powershell
docker compose --env-file .env.v1 -f docker-compose.yml -f docker-compose.v1.yml build config-server gateway-server user-service customer-service plan-service contract-service billing-service notification-service
docker tag crm_microservices/billing-service:local crm_microservices/billing-service:dapr-v2
docker tag crm_microservices/notification-service:local crm_microservices/notification-service:dapr-v1
```

Cette construction est optionnelle sur le poste déjà préparé. Elle réutilise le
cache Maven BuildKit ; Kubernetes ne compile pas le code Java.

## 3. Générer les manifests locaux

```powershell
python scripts/kubernetes/prepare_kubernetes_lab.py
python scripts/kubernetes/prepare_dapr_lab.py
python scripts/kubernetes/prepare_operations_lab.py
```

Cet ordre conserve la configuration complète de supervision. Les fichiers générés
sont dans `.local/k8s-lab/`, exclu de Git :

| Fichier | Contenu |
|---|---|
| `00-namespace.yaml` | Namespace crm-lab |
| `01-secrets.yaml` | Secrets issus de l’environnement local |
| `02-infrastructure.yaml` | PostgreSQL, Redis, Kafka, Mailpit et PVC |
| `03-applications.yaml` | ConfigMap native, Services et Deployments sans Dapr |
| `04-monitoring.yaml` | Prometheus, Grafana, configuration et RBAC |
| `05-dapr-applications.yaml` | Variante Billing/Contract/Notification avec sidecars |
| `06-operations.yaml` | Sauvegarde Customer planifiée |
| `dapr-app-token.yaml`, `grafana-secret.yaml` | Secrets générés localement |

Appliquer les fichiers explicitement : le répertoire contient aussi des preuves
et des expériences qui ne font pas partie du déploiement normal.

## 4. Préparer Dapr

Choisir la CLI locale déjà présente, ou celle installée dans le PATH :

```powershell
$daprExe = if (Test-Path .local/tools/dapr/dapr.exe) { (Resolve-Path .local/tools/dapr/dapr.exe).Path } else { 'dapr' }
& $daprExe --version
kubectl --context docker-desktop -n dapr-system get pods
```

**Seulement si Dapr n’est pas installé**, lancer :

```powershell
& $daprExe init --kubernetes --runtime-version 1.19.3 --set global.scheduler.enabled=false --set global.actors.enabled=false --wait --timeout 300
```

La CLI utilise le contexte courant, sélectionné à la section 1. Cette configuration
active les fonctions nécessaires au CRM sans Actors ni Scheduler.

```powershell
& $daprExe status --kubernetes
kubectl --context docker-desktop -n dapr-system get pods -w
```

Attendre les composants `dapr-operator`, `dapr-sentry`, `dapr-sidecar-injector` prêts.
`Ctrl+C` ferme l’observation, sans arrêter le cluster. Un dépassement du délai
pendant le téléchargement ne signifie pas que toutes les ressources ont été retirées :
vérifier leur état avant de relancer une installation.

## 5. Déployer l’infrastructure puis les applications

```powershell
kubectl --context docker-desktop apply -f .local/k8s-lab/00-namespace.yaml
kubectl --context docker-desktop apply -f .local/k8s-lab/01-secrets.yaml
kubectl --context docker-desktop apply -f .local/k8s-lab/02-infrastructure.yaml
```

Attendre l’infrastructure avant les applications :

```powershell
$infrastructure = @('postgres-user','postgres-customer','postgres-plan','postgres-contract','postgres-billing','redis','kafka','mailpit')
foreach ($service in $infrastructure) {
    kubectl --context docker-desktop -n crm-lab rollout status "deployment/$service" --timeout=180s
    if ($LASTEXITCODE -ne 0) { throw "Infrastructure non prête : $service" }
}
kubectl --context docker-desktop -n crm-lab get pvc
```

Le fichier suivant crée les Services et les Deployments du socle initial :

```powershell
kubectl --context docker-desktop apply -f .local/k8s-lab/03-applications.yaml
kubectl --context docker-desktop -n crm-lab rollout status deployment/config-server --timeout=180s
kubectl --context docker-desktop -n crm-lab get pods -w
```

Attendre les pods applicatifs `1/1`. Des redémarrages peuvent se produire au premier
démarrage si Config Server n’était pas encore disponible ; utiliser les diagnostics
plus bas si le démarrage ne se stabilise pas.

Ce socle ne contient pas les sidecars. Sur un laboratoire Dapr existant, réappliquer
`03-applications.yaml` ou `Apply-KubernetesServices.ps1` remet ces applications au socle
sans Dapr : ne pas utiliser cette opération comme simple commande de reprise.

## 6. Activer Dapr et la supervision

```powershell
kubectl --context docker-desktop apply -f .local/k8s-lab/dapr-app-token.yaml
kubectl --context docker-desktop apply -f k8s/lab/dapr/
kubectl --context docker-desktop apply -f .local/k8s-lab/05-dapr-applications.yaml
kubectl --context docker-desktop -n crm-lab rollout status deployment/contract-service --timeout=180s
kubectl --context docker-desktop -n crm-lab rollout status deployment/billing-service --timeout=180s
kubectl --context docker-desktop -n crm-lab rollout status deployment/notification-service --timeout=180s
```

Les pods Billing, Contract et Notification doivent afficher **2/2** : application
et sidecar. Les autres applications restent à **1/1**.

```powershell
kubectl --context docker-desktop apply -f .local/k8s-lab/grafana-secret.yaml
kubectl --context docker-desktop apply -f .local/k8s-lab/04-monitoring.yaml
kubectl --context docker-desktop apply -f .local/k8s-lab/06-operations.yaml
kubectl --context docker-desktop -n crm-lab rollout status deployment/prometheus --timeout=180s
kubectl --context docker-desktop -n crm-lab rollout status deployment/grafana --timeout=180s
kubectl --context docker-desktop -n crm-lab get deployments,services,pvc
```

Les images de supervision peuvent prendre du temps à télécharger. Le PVC de
sauvegarde peut attendre le premier Job avec la classe `WaitForFirstConsumer`.

## 7. Accéder au CRM et vérifier le parcours

```powershell
powershell -ExecutionPolicy Bypass -File scripts/kubernetes/Start-LabPortForwards.ps1
```

| Interface | URL locale |
|---|---|
| Gateway | http://127.0.0.1:18080 |
| Mailpit | http://127.0.0.1:18025 |
| Prometheus | http://127.0.0.1:19090 |
| Grafana | http://127.0.0.1:13000 |

Administrateur CRM : identifiants `.env.v1`. Grafana : utilisateur `admin`, mot de
passe dans `.local/k8s-lab/grafana-secret.yaml`. Ne pas partager ces valeurs.
Le script rétablit les relais locaux après remplacement des pods ; il ne déploie
pas les services. Pour un relais manuel, garder ce terminal ouvert :

```powershell
kubectl --context docker-desktop -n crm-lab port-forward svc/gateway-server 18080:8080 --address=127.0.0.1
```

Contrôle optionnel du parcours complet ; il crée des données de démonstration :

```powershell
powershell -ExecutionPolicy Bypass -File scripts/kubernetes/Test-KubernetesBaseline.ps1 -Mode dapr
```

## 8. État et diagnostic

```powershell
kubectl --context docker-desktop -n crm-lab get pods -o wide
kubectl --context docker-desktop -n crm-lab describe deployment customer-service
kubectl --context docker-desktop -n crm-lab get events --sort-by=.lastTimestamp
kubectl --context docker-desktop -n crm-lab logs deployment/customer-service --tail=80
kubectl --context docker-desktop -n crm-lab logs deployment/billing-service -c billing-service --tail=80
kubectl --context docker-desktop -n crm-lab logs deployment/billing-service -c daprd --tail=80
kubectl --context docker-desktop -n crm-lab get components,subscriptions,resiliencies
```

| État | Vérification |
|---|---|
| `ImagePullBackOff` | Image/tag accessible au runtime ; événements du pod et connexion au registre |
| `CrashLoopBackOff` | Logs, Config Server, secrets et connexions aux dépendances |
| `Pending` | Ressources disponibles et événements PVC ; un PVC sans consommateur peut attendre normalement |
| `1/2` sur un pod Dapr | Logs de chaque conteneur et disponibilité du plan de contrôle |
| URL locale inaccessible | Rétablir les port-forwards après vérification des pods |

`kubectl top` nécessite Metrics Server, qui n’est pas installé dans ce laboratoire.
Consulter Prometheus/Grafana pour les métriques applicatives disponibles.

## 9. Arrêt, reprise et réplicas

Arrêter uniquement Customer, puis le reprendre en conservant son PVC et sa configuration :

```powershell
kubectl --context docker-desktop -n crm-lab scale deployment/customer-service --replicas=0
kubectl --context docker-desktop -n crm-lab scale deployment/customer-service --replicas=1
kubectl --context docker-desktop -n crm-lab rollout status deployment/customer-service --timeout=180s
```

Tester deux répliques, puis revenir à une :

```powershell
kubectl --context docker-desktop -n crm-lab scale deployment/customer-service --replicas=2
kubectl --context docker-desktop -n crm-lab rollout status deployment/customer-service --timeout=180s
kubectl --context docker-desktop -n crm-lab scale deployment/customer-service --replicas=1
```

Redémarrer un service sans modifier son image :

```powershell
kubectl --context docker-desktop -n crm-lab rollout restart deployment/customer-service
kubectl --context docker-desktop -n crm-lab rollout status deployment/customer-service --timeout=180s
powershell -ExecutionPolicy Bypass -File scripts/kubernetes/Start-LabPortForwards.ps1
```

La suppression d’un pod provoque son remplacement par le Deployment. Le passage à
zéro réplique permet un arrêt durable du service. Ces commandes ne suppriment pas
les volumes ; les réplicas applicatifs ne transforment pas PostgreSQL en cluster répliqué.

## 10. Versions, configuration et sauvegarde

Exemple de déploiement d’une image Billing déjà présente :

```powershell
kubectl --context docker-desktop -n crm-lab set image deployment/billing-service billing-service=crm_microservices/billing-service:dapr-v2
kubectl --context docker-desktop -n crm-lab rollout status deployment/billing-service --timeout=180s
kubectl --context docker-desktop -n crm-lab rollout history deployment/billing-service
```

Retour à la révision précédente, après vérification de l’historique :

```powershell
kubectl --context docker-desktop -n crm-lab rollout undo deployment/billing-service
kubectl --context docker-desktop -n crm-lab rollout status deployment/billing-service --timeout=180s
```

Si `dapr-v2` est déjà en place, la première commande ne crée pas une nouvelle version.
Les tags doivent représenter les bonnes images ; le rollback ne doit pas exiger de
reconstruction. Reporter la version souhaitée dans la configuration déclarative
pour qu’une prochaine application de manifeste conserve ce choix.

Après modification des fichiers natifs de Config Server, régénérer les manifests,
appliquer la ConfigMap et redémarrer Config Server puis les clients concernés :

```powershell
python scripts/kubernetes/prepare_kubernetes_lab.py
python scripts/kubernetes/prepare_dapr_lab.py
python scripts/kubernetes/prepare_operations_lab.py
kubectl --context docker-desktop apply -f .local/k8s-lab/migration/crm-native-config.yaml
kubectl --context docker-desktop -n crm-lab rollout restart deployment/config-server
kubectl --context docker-desktop -n crm-lab rollout status deployment/config-server --timeout=180s
kubectl --context docker-desktop -n crm-lab rollout restart deployment/customer-service
```

Remplacer Customer par les clients concernés. Une ConfigMap modifiée n’actualise
pas automatiquement toutes les configurations Spring déjà chargées.

Consulter et déclencher la sauvegarde **Customer uniquement** :

```powershell
kubectl --context docker-desktop -n crm-lab get cronjobs,jobs
$job = 'customer-backup-' + (Get-Date -Format yyyyMMddHHmmss)
kubectl --context docker-desktop -n crm-lab create job $job --from=cronjob/customer-backup
kubectl --context docker-desktop -n crm-lab wait --for=condition=Complete "job/$job" --timeout=120s
kubectl --context docker-desktop -n crm-lab logs "job/$job"
```

## Compléments

- [Résultats du laboratoire](KUBERNETES_LAB.md)
- [Scripts disponibles](../scripts/README.md)
- [Fiabilité et expériences](FIABILITE.md)
- [Installation de la CLI Dapr](https://docs.dapr.io/getting-started/install-dapr-cli/)
- [Déploiement Dapr sur Kubernetes](https://docs.dapr.io/operations/hosting/kubernetes/kubernetes-deploy/)
- [Référence des commandes kubectl](https://kubernetes.io/docs/reference/kubectl/quick-reference/)
