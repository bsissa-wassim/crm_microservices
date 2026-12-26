# Scénario de démonstration — crm_microservices

Objectif : déployer le CRM sur Kubernetes, démontrer ses communications Dapr, puis administrer et mesurer son fonctionnement. Ce document reste le plan de soutenance. Les résultats exécutés sont dans [KUBERNETES_LAB.md](KUBERNETES_LAB.md).

## 1. Périmètre et état réel

| Disponible dans le dépôt | Reste à préparer/valider |
|---|---|
| User, Customer, Plan, Contract, Billing, Notification | Déploiement Kubernetes local complet |
| Gateway, Eureka, Config Server natif | Stockage adapté au cluster, Secrets, accès Gateway, SMTP Mailpit Kubernetes |
| Cinq PostgreSQL, Redis, Kafka, Mailpit en Compose | Persistance Kafka et reprise après redémarrage du broker |
| Authentification ADMIN, comptes conseillers | Vérification systématique des autorisations et RBAC Kubernetes |
| Prometheus, Grafana, Actuator et dashboards | Collecte Kubernetes réelle, métriques Dapr, alertes |
| Feign et événements Spring Cloud Stream | Flux pilotes Dapr validés ; extension aux autres communications possible |

Les paiements sont simulés. La démonstration ne doit pas les présenter comme une intégration bancaire. Les anciennes expériences Compose ne prouvent pas le fonctionnement sous Kubernetes.

## 2. Histoire métier utilisée pendant toute la présentation

Un administrateur crée un conseiller. Celui-ci enregistre un client, choisit une offre Internet et une formule, crée un contrat puis une facture. Le client est informé par email, visible dans Mailpit.

Données de démonstration distinctes des données existantes : email unique par session, prix 50, durée 12 mois. Conserver les identifiants retournés ; ne pas figer les UUID d'une ancienne démonstration.

## 3. Architecture cible pour le zoom Dapr

```mermaid
flowchart LR
  Client --> Gateway
  Gateway --> Billing
  Billing --> DB[Sidecar Dapr Billing]
  DB --> DC[Sidecar Dapr Contract]
  DC --> Contract
  DB -. Pub/Sub .-> Kafka
  Kafka -. Pub/Sub .-> DN[Sidecar Dapr Notification]
  DN --> Notification
  Notification --> Mailpit
```

Service Invocation : migrer d'abord l'appel Billing → Contract, en conservant les endpoints métier. Transmettre le JWT et le contexte de corrélation. Les autres appels Feign utilisent désormais les Services Kubernetes ; un sidecar seul ne transforme pas un appel Feign en invocation Dapr.

Pub/Sub : Billing publie l'événement de notification via son sidecar ; un composant Dapr utilise Kafka ; Notification reçoit le message sur un endpoint interne dédié. Préparer Component, Subscription, droits réseau et résilience. Choisir explicitement l'enveloppe CloudEvents ou le mode brut et tester sa compatibilité.

Éviter deux consommateurs simultanés pour le même flux lors de la migration Spring Cloud Stream → Dapr. Ajouter un identifiant d'événement et une stratégie de déduplication persistante. Dapr garantit une livraison au moins une fois : ne pas promettre zéro doublon SMTP. Une outbox ou une solution équivalente reste nécessaire pour garantir la publication liée à une écriture SQL.

Sources : [Service Invocation](https://docs.dapr.io/developing-applications/building-blocks/service-invocation/service-invocation-overview/), [Pub/Sub](https://docs.dapr.io/developing-applications/building-blocks/pubsub/pubsub-overview/).

## 4. Préparation avant la soutenance

1. Stabiliser les images existantes, les identifier avec des tags de version immuables ; conserver le cache Maven. Préparer les images v1 et v2 avant la séance : pas de téléchargement ou de compilation en direct.
2. Adapter les manifests au cluster local : StorageClass et PVC, DNS des bases, Secrets, Config Server, Kafka persistant et Mailpit. Conserver les volumes de données et préparer une sauvegarde.
3. Déployer d'abord le CRM sans Dapr et reproduire le parcours métier. Les échecs doivent être résolus avant d'ajouter une nouvelle couche.
4. Intégrer et valider les deux flux Dapr ciblés. Documenter les chemins, app-id, topics, groupes, délais, reprises et files d'échec réellement utilisés.
5. Activer la collecte Prometheus et les dashboards Grafana, avec application et Dapr ; vérifier les métriques plutôt que présenter seulement une page Grafana vide.
6. Préparer les scénarios de panne, le journal d'incidents et les captures de référence.

## 5. Déroulement de la soutenance — environ 30 minutes

| Séquence | Durée | Action à montrer | Preuve et résultat attendu |
|---|---:|---|---|
| A. Architecture et déploiement | 3 min | Présenter images, namespace, Pods, Services et PVC | Services Ready, images identifiées, stockage lié |
| B. Parcours métier et sécurité | 4 min | Connexion ADMIN, création conseiller, client, offre, contrat et facture | Réponses HTTP, données conservées, email Mailpit |
| C. Dapr synchrone | 4 min | Montrer l'appel Billing → Contract puis rendre Contract indisponible | Appel visible via Dapr ; erreur bornée dans le temps ; rétablissement après reprise |
| D. Dapr asynchrone | 4 min | Arrêter Notification, créer une facture puis reprendre Notification | Facture créée pendant l'arrêt ; email reçu après reprise ; corrélation événement |
| E. Réplicas et auto-réparation | 4 min | Passer Billing à deux réplicas puis retirer un Pod | Recréation du Pod ; comportement HTTP observé ; données partagées cohérentes |
| F. Version et maintenance | 4 min | Déployer une image v2 préparée, observer le rollout et revenir à v1 | Nouvelle version identifiable ; retour arrière et disponibilité mesurée |
| G. Supervision et fiabilité | 4 min | Présenter erreurs, latence, disponibilité et chronologie des pannes | Dashboard, incident enregistré, calculs expliqués |
| H. Planification et sauvegarde | 3 min | Présenter un CronJob de sauvegarde et une restauration isolée préparée | Statut Job, archive datée, données retrouvées dans une base de restauration |

Prévoir une répétition complète et une marge de temps : les délais de readiness et de reprise font partie des mesures.

## 6. Commandes de démonstration à préparer

Ces commandes sont des exemples pour un environnement Kubernetes préparé, pas des commandes à exécuter immédiatement. Vérifier le contexte et l'état souhaité initial ; namespace du laboratoire : `crm-lab`.

```powershell
kubectl config current-context
kubectl -n crm-lab get deployments,pods,services,pvc
kubectl -n crm-lab get events --sort-by=.metadata.creationTimestamp
```

Arrêter/redémarrer un service applicatif et démontrer les communications :

```powershell
kubectl -n crm-lab scale deployment contract-service --replicas=0
kubectl -n crm-lab scale deployment contract-service --replicas=1
kubectl -n crm-lab rollout status deployment/contract-service
kubectl -n crm-lab scale deployment notification-service --replicas=0
kubectl -n crm-lab scale deployment notification-service --replicas=1
```

Avec un Deployment, supprimer un Pod ne constitue pas un arrêt durable du service : Kubernetes le remplace. La suppression d'un Pod sert à démontrer l'auto-réparation ; le passage à zéro réplique sert à démontrer un arrêt administratif.

```powershell
kubectl -n crm-lab scale deployment billing-service --replicas=2
kubectl -n crm-lab get pods -l app=billing-service
```

Choisir ensuite un seul Pod identifié et le supprimer pour l'expérience. Ne pas supprimer la base ou son PVC. Avec un seul nœud, deux réplicas ne protègent pas contre la panne de toute la machine. Une courte erreur transitoire reste possible ; il faut la mesurer, pas promettre une absence d'interruption.

Pour la version : remplacer REGISTRE par la référence réellement préparée avant d'utiliser l'exemple.

```powershell
kubectl -n crm-lab set image deployment/billing-service billing-service=REGISTRE/billing-service:v2
kubectl -n crm-lab rollout status deployment/billing-service
kubectl -n crm-lab rollout history deployment/billing-service
kubectl -n crm-lab rollout undo deployment/billing-service
```

Le rollback d'image n'annule pas une migration SQL. Préparer une v2 compatible avec le schéma existant et une preuve de version visible. Vérifier que requests/limits, readiness, startupProbe et stratégie de rollout sont adaptées.

## 7. Comprendre les pannes synchrones et asynchrones

| Expérience | Observation attendue | Limite à expliquer |
|---|---|---|
| Contract indisponible | La création de facture dépendante échoue avec un statut contrôlé, normalement 503/504 selon l'origine | Dapr ne peut pas fabriquer la réponse d'un service arrêté ; vérifier les timeouts et reprises |
| Notification indisponible, Kafka disponible | Billing crée la facture ; le message reste disponible pour un traitement ultérieur | La reprise exige un topic/groupe et des offsets corrects ; vérifier le contenu réellement reçu |
| Message invalide | Reprises bornées, puis file d'échec configurée ; diagnostic possible | Éviter qu'un message invalide soit silencieusement considéré comme traité |
| Kafka indisponible | Publication échouée ou différée selon le mécanisme réellement implémenté | Dans le code actuel, l'envoi après commit ne fournit pas de stockage durable de l'événement : aucune garantie de rattrapage sans outbox |
| Deux requêtes de paiement concurrentes | Au plus une réussite sur une facture déjà réglée, refus des suivantes | Simulation bancaire ; distinguer cohérence SQL et idempotence des appels externes |

Ne pas ajouter de reprises automatiques sur des écritures non idempotentes sans mécanisme anti-duplication.

## 8. Administration, exploitation, planification et sécurité

| Exigence | Démonstration concrète à préparer |
|---|---|
| Administration | Créer un conseiller avec ADMIN ; montrer qu'un conseiller ne peut pas créer de comptes |
| Exploitation | État Pods/Services, logs applicatifs, événements Kubernetes, arrêt et reprise ciblés |
| Maintenance | Mise à jour v1→v2, retour arrière, sauvegarde et restauration PostgreSQL |
| Planification | CronJob de sauvegarde, conservation limitée des sauvegardes/Jobs, fenêtre de maintenance, ordre de déploiement et retour au nombre normal de réplicas |
| Capacité | Une réplique par défaut, deux pour Billing pendant l'expérience ; calculer la somme des requests avec les sidecars et garder une marge pour les bases et le système |
| Sécurité applicative | Sans JWT : refus ; conseiller : 403 sur création de comptes ; ADMIN : opération autorisée |
| Sécurité infrastructure | Secrets hors Git, compte d'exploitation à droits limités, bases non exposées publiquement, règles réseau compatibles avec les appels nécessaires |
| Sécurité Dapr | Vérifier mTLS, politiques d'accès à Service Invocation et droits des topics ; protéger l'endpoint interne de réception |
| Supervision | Availability, débit HTTP, erreurs, latence p95, mémoire JVM, état/restarts des Pods et échecs d'événements selon les collecteurs installés |

`kubectl top` nécessite Metrics Server. Les métriques de Pods et les redémarrages nécessitent les collecteurs correspondants (par exemple kube-state-metrics pour certains indicateurs) : Prometheus seul ne crée pas ces séries.

La restauration doit viser une base distincte et être préparée hors séance. Un volume persistant n'est pas une sauvegarde. Ne pas augmenter les réplicas PostgreSQL comme s'il s'agissait de réplicas applicatifs stateless.

## 9. MTTF, MTBF et MTTR — convention du rapport

Campagne de démonstration exécutée : [FIABILITE.md](FIABILITE.md), avec données CSV,
calculs et distinction entre indicateurs expérimentaux et estimations de production.

Définir une panne observable : une opération métier attendue échoue, ou son délai dépasse le seuil annoncé. Le retour à la normale doit être confirmé par plusieurs requêtes métier réussies, pas uniquement par un Pod Running. Mesurer la panne du service ciblé séparément de la disponibilité globale du CRM.

| Indicateur | Définition retenue | Usage dans le devoir |
|---|---|---|
| MTTF | Durée moyenne avant première défaillance, généralement pour un élément remplacé plutôt que réparé | Expliquer la notion ; pour le logiciel, présenter au besoin les durées avant première panne de plusieurs expériences indépendantes, en précisant l'adaptation |
| MTBF | Temps cumulé de fonctionnement / nombre de pannes sur une période définie | Calculer sur l'historique des incidents du service réparable |
| MTTR | Somme des durées de restauration / nombre de restaurations terminées | Chronométrer de la première erreur métier à la restauration confirmée ; cette convention inclut détection et intervention |

Exemple pédagogique uniquement : 120 minutes de fonctionnement cumulé et 3 pannes donnent un MTBF de 40 minutes. Des restaurations de 20, 30 et 40 secondes donnent un MTTR de 30 secondes. Ne pas inscrire ces valeurs comme des résultats du CRM.

Un arrêt manuel planifié, une panne injectée et une panne réelle sont des catégories distinctes. Les expériences injectées démontrent le mécanisme de reprise ; elles ne fournissent pas une estimation fiable de la durée de vie réelle du CRM. Sans panne observée, le MTBF ne peut pas être estimé comme une moyenne finie à partir de ce seul échantillon.

Sources : [IBM — MTBF et MTTR](https://www.ibm.com/think/topics/mttr-vs-mtbf), [IBM — MTTF](https://www.ibm.com/think/topics/mttf).

## 10. Dossier de preuves à remettre

- Schéma d'architecture, tableau des services et description des deux flux Dapr.
- Manifests versionnés, configurations sans secrets, images v1/v2 identifiées.
- Requêtes métier reproductibles et résultat attendu de chaque étape.
- Captures : Pods Ready, email Mailpit, erreur synchrone, reprise asynchrone, rollout/rollback, dashboards.
- Journal `docs/incidents.csv`, calculs avec périmètre et unités explicites, distinction mesures réelles/exemples.
- Procédures d'exploitation : démarrage/arrêt, diagnostic, maintenance, sauvegarde/restauration, retour arrière.
- Limites : cluster local à un nœud, broker unique, paiements simulés, durabilité et idempotence des événements selon ce qui aura réellement été implémenté.

Ordre de travail recommandé : Kubernetes fonctionnel → Dapr synchrone → Dapr Pub/Sub → sécurité et supervision → maintenance/mesures → répétition de la soutenance.
