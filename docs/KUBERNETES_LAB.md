# Laboratoire Kubernetes — crm-lab

Commandes de déploiement et d’exploitation : [guide Kubernetes](DEPLOIEMENT_KUBERNETES.md).

État vérifié le 26 décembre 2026 : CRM et flux Dapr fonctionnels, Eureka retiré du
laboratoire. Contexte `docker-desktop`, Kubernetes 1.36.1, un nœud Ready.
Volumes distincts de Docker Compose. Migration sans Eureka effectuée sans rebuild.

## Architecture actuelle

```mermaid
flowchart LR
    G[Gateway] -->|Services Kubernetes| A[User / Customer / Plan / Contract]
    G -->|Service Kubernetes| B[Billing]
    B -->|localhost:3500| DB[Sidecar Billing]
    DB -->|Invocation / mTLS| DC[Sidecar Contract]
    DC --> C[Contract]
    DB -->|Pub/Sub : crm-email| K[Kafka]
    K --> DN[Sidecar Notification]
    DN -->|CloudEvent + app token| N[Notification]
    N --> R[Redis : déduplication]
    N --> M[Mailpit]
    F[Grafana] --> P[Prometheus]
    P -. métriques .-> DB
    P -. métriques .-> B
```

Les autres appels Feign utilisent les Services Kubernetes. Config Server est conservé.
Docker Compose conserve sa configuration avec Eureka. Les événements statistiques
restent sur Spring Cloud Stream, sans consommateur actif.

## Expériences exécutées

| Expérience | Résultat observé |
|---|---|
| Parcours avec Eureka, Services Kubernetes, puis Dapr | 10 contrôles API et email reçu pour chacune des trois configurations |
| Remplacement Customer, référence Eureka | 4 HTTP 503 sur 15 requêtes |
| Remplacement Customer, Services Kubernetes + drainage | 0 erreur sur 15 requêtes |
| Contract arrêté, référence initiale | Délai client de 20 s ; reprise observée en 58,49 s |
| Contract arrêté, Kubernetes + Dapr | HTTP 503 en 1 072 ms ; reprise observée en 26,47 s |
| Notification arrêtée, avec et sans Dapr | Facture HTTP 201 ; email absent pendant l’arrêt puis reçu après reprise |
| Sécurité Dapr | Notification vers Contract refusé 403 ; réception sans app token refusée 403 |
| Déduplication | Deux livraisons du même CloudEvent acceptées ; un email observé |
| Mise à jour/rollback Billing | v2, retour v1, puis v2 : facture HTTP 201 à chaque étape ; état final v2 |
| Sauvegarde Customer | Archive produite ; restauration dans une base temporaire ; 1 client retrouvé |
| RBAC lecture | Pods autorisés ; Secrets refusés |
| Supervision | Métriques Java/Dapr collectées ; dashboard CRM chargé ; datasource Grafana/Prometheus OK |

Plusieurs paramètres ont changé : découverte, drainage et Dapr. Le gain ne peut
pas être attribué à Dapr seul. Zéro erreur sur 15 sondes ne garantit pas une absence
d’erreurs future. Les pannes injectées donnent des échantillons de reprise, pas
un MTTR représentatif ; MTTF/MTBF ne sont pas estimables sur cette seule séance.
Tests Maven/unitaires non exécutés ; contrôles d’intégration réalisés ci-dessus.

## Indicateurs de fiabilité — campagne complémentaire

Trois pannes injectées sur Contract, lectures via Dapr et trois succès consécutifs
pour confirmer chaque reprise. Résultats : **MTTR expérimental 38,00 s**,
**MTBF expérimental 22,42 s**, moyenne avant première panne de session **22,42 s**
(adaptation pédagogique du MTTF, sans cohorte indépendante de durées de vie).
Ces chiffres décrivent le scénario imposé, pas la fiabilité de production.
Mesures et calculs : [FIABILITE.md](FIABILITE.md).

## Fichiers et preuves

| Fichier | Rôle |
|---|---|
| `scripts/kubernetes/prepare_kubernetes_lab.py` | Socle sans Eureka, profil `dev,kubernetes`, stockage et probes |
| `scripts/kubernetes/Apply-KubernetesServices.ps1` | Application séquentielle pour limiter la mémoire |
| `scripts/kubernetes/prepare_dapr_lab.py` | Variante Dapr : Billing `dapr-v2`, Notification `dapr-v1` |
| `scripts/kubernetes/prepare_operations_lab.py` | Prometheus/Grafana, RBAC, sauvegarde Customer à 02:00 UTC |
| `k8s/lab/dapr/` | mTLS, ACL, résilience, composant Kafka et abonnement |
| `docs/incidents.csv` | Horodatages des pannes |
| `.local/k8s-lab/` | Manifests, Secrets et rapports locaux, exclus de Git et du contexte Docker |

Rapports : `baseline-smoke.json`, `kubernetes-smoke.json`, `dapr-smoke.json`,
`replicas-eureka.json`, `replicas-kubernetes.json`, `experiments-baseline.json`,
`experiments-dapr.json`, `dapr-security.json`, `rollout-experiment.json`,
`grafana-proof.json`, `backup-proof.txt`, `restore-proof.txt`.
Les rapports ne contiennent ni mot de passe ni JWT ; ne pas partager les Secrets.

## Accès et contrôles

```powershell
kubectl --context docker-desktop -n crm-lab get pods,pvc
powershell -ExecutionPolicy Bypass -File scripts/kubernetes/Start-LabPortForwards.ps1
powershell -ExecutionPolicy Bypass -File scripts/kubernetes/Test-KubernetesBaseline.ps1 -Mode dapr
powershell -ExecutionPolicy Bypass -File scripts/kubernetes/Test-KubernetesFailures.ps1 -Mode dapr
powershell -ExecutionPolicy Bypass -File scripts/kubernetes/Test-KubernetesReplicas.ps1 -Discovery kubernetes
powershell -ExecutionPolicy Bypass -File scripts/kubernetes/Test-DaprSecurity.ps1
```

| Interface | URL |
|---|---|
| Gateway | http://127.0.0.1:18080 |
| Mailpit | http://127.0.0.1:18025 |
| Prometheus | http://127.0.0.1:19090 |
| Grafana | http://127.0.0.1:13000 |

Grafana : utilisateur `admin`, mot de passe dans le fichier local ignoré
`.local/k8s-lab/grafana-secret.yaml`. Les scripts créent des données de démonstration
et restaurent les répliques dans `finally`. Le script des accès rétablit les relais
kubectl invalidés par un remplacement de pod et vérifie leur processus avant arrêt.
Le test de rollback attend Billing v1 au départ ; l’état normal termine sur v2.
La différence v2 supprime la journalisation d’un fragment de JWT.

## Limites restantes

- Un nœud, un broker et une instance par base : aucune tolérance à la perte de la machine.
- Kafka en PLAINTEXT : mTLS Dapr ne chiffre pas ce segment.
- Pas d’outbox : perte possible d’événement si la publication après commit échoue.
  Déduplication Redis sur 7 jours, sans garantie exactly-once SMTP.
- Les sidecars Billing/Contract peuvent journaliser un refus sur l’endpoint optionnel
  de souscription ; aucun abonnement applicatif n’est utilisé chez eux.
- Alerte Prometheus après 30 s ; aucun Alertmanager, backend de traces,
  kube-state-metrics ou Metrics Server déployé.
- Sauvegarde Customer uniquement, rétention 7 jours sur PVC local ; externaliser
  les archives et couvrir les autres bases pour un déploiement réel.
- Pas de TLS public ni de NetworkPolicy dont l’application ait été vérifiée.
  Un Secret Kubernetes ne garantit pas seul le chiffrement au repos.
- Désactiver le bootstrap administrateur du laboratoire avant diffusion.
- Bibliothèques Eureka conservées mais inactives sous Kubernetes ; retrait des POM
  possible lors d’une prochaine reconstruction.
