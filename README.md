# crm_microservices

CRM de gestion des clients, offres, contrats, factures et notifications.
Java 21, Spring Boot, PostgreSQL, Redis et Kafka.
Le laboratoire Kubernetes utilise les Services Kubernetes et Dapr, sans Eureka.

## Organisation

```text
crm-microservices/
├── common/                     Contrats et sécurité partagés
├── *-service/                  Six services métier
├── config-server/              Configuration centralisée
├── gateway-server/             API Gateway
├── discovery-server/           Eureka, conservé pour Docker Compose
├── docker-compose*.yml         Points d’entrée Docker Compose
├── k8s/lab/dapr/               Ressources Dapr utilisées par le laboratoire
├── observability/              Prometheus et provisioning Grafana
├── scripts/kubernetes/         Préparation, déploiement et expériences Kubernetes
├── scripts/reliability/        Mesures et calculs MTTF/MTBF/MTTR
├── docs/                       Documentation, collections API et résultats
├── .local/                     Secrets générés, outils et preuves locales ignorés
└── pom.xml                     Agrégateur Maven
```

| Module | Port | Rôle |
|---|---:|---|
| user-service | 8010 | Comptes, rôles et authentification |
| customer-service | 8020 | Clients |
| contract-service | 8030 | Contrats |
| plan-service | 8040 | Offres et formules |
| billing-service | 8050 | Factures et paiements simulés |
| notification-service | 8090 | Emails |
| config-server | 8070 | Configuration native |
| gateway-server | 8080 | Routage des API |
| discovery-server | 8888 | Découverte pour Compose uniquement |

Packages : `com.crm_microservices.*`. Le module `common` est compilé localement
avec les services ; les Dockerfiles gardent la racine du projet comme contexte.

## Laboratoire Kubernetes

Le parcours métier, les flux Dapr, les pannes/reprises, les réplicas et le rollback
ont été expérimentés. Les résultats et leurs limites sont dans
[le guide du laboratoire](docs/KUBERNETES_LAB.md).

Pour rétablir les accès locaux après remplacement d’un pod :

```powershell
powershell -ExecutionPolicy Bypass -File scripts/kubernetes/Start-LabPortForwards.ps1
```

Gateway : http://127.0.0.1:18080 ; Mailpit : http://127.0.0.1:18025 ;
Prometheus : http://127.0.0.1:19090 ; Grafana : http://127.0.0.1:13000.
Les générateurs requièrent Python et PyYAML ; ils ne déploient rien eux-mêmes.
Voir [les scripts](scripts/README.md) et [les ressources Kubernetes](k8s/README.md).

## Docker Compose

`.env.v1.example` décrit les variables. `.env.v1` contient les valeurs locales et
reste ignoré par Git. Conserver les clés de chiffrement et `COMPOSE_PROJECT_NAME`
pour préserver l’identité des volumes existants.

Démarrer les images déjà construites :

```powershell
docker compose --env-file .env.v1 -f docker-compose.yml -f docker-compose.v1.yml up -d --no-build
```

Activer la supervision Compose si nécessaire :

```powershell
docker compose --env-file .env.v1 -f docker-compose.yml -f docker-compose.v1.yml -f docker-compose.monitoring.yml --profile monitoring up -d --no-build
```

Compose : Gateway sur 8080, Eureka sur 8888, Mailpit sur 8025,
Prometheus sur 9090 et Grafana sur 3000. Éviter les conflits de ports avec un autre
mode de déploiement. Le nettoyage des fichiers n’exige aucune reconstruction.
Si une modification Java nécessite un build, le cache Maven BuildKit partagé
`crm-maven-repository` réutilise les dépendances déjà téléchargées.

## Documentation

- [Déploiement et commandes Kubernetes](docs/DEPLOIEMENT_KUBERNETES.md)
- [Publication GitHub](docs/PUBLICATION_GITHUB.md)
- [Architecture et API](ARCHITECTURE.md)
- [Index de la documentation](docs/README.md)
- [Collections Postman](docs/api/postman/README.md)
- [Fiabilité : mesures, calculs et limites](docs/FIABILITE.md)
- [Scénario de soutenance](docs/SCENARIO_DEMONSTRATION.md)

Les estimations issues des pannes injectées sont des résultats de laboratoire,
pas une garantie de fiabilité en production. La sauvegarde planifiée couvre
actuellement Customer. Le paiement est simulé.
