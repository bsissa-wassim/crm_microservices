# Architecture — crm_microservices

État vérifié : Kubernetes sans Eureka, parcours métier et deux flux Dapr validés.
Résultats : [docs/KUBERNETES_LAB.md](docs/KUBERNETES_LAB.md).
Docker Compose conserve ses profils historiques. Tests Maven non exécutés.

```mermaid
flowchart LR
  Client --> Gateway
  Gateway --> User
  Gateway --> Customer
  Gateway --> Plan
  Gateway --> Contract
  Gateway --> Billing
  Customer --> Contract
  Customer --> Billing
  Contract --> Customer
  Contract --> Plan
  Billing --> Contract
  Billing --> Customer
  Billing -. email .-> Kafka
  Kafka -. email .-> Notification
  Notification --> Mailpit
  Services[Applications Spring] --> Config[Config Server / fichiers locaux]
  Services -. Compose uniquement .-> Eureka
  Services --> Redis
  Services --> PG[(5 bases PostgreSQL isolées)]
  Prometheus --> Services
  Grafana --> Prometheus
```

| Service | Port | Responsabilité / persistance |
|---|---:|---|
| User | 8010 | Comptes, rôles, JWT ; PostgreSQL user |
| Customer | 8020 | Clients et agrégation ; PostgreSQL customer |
| Contract | 8030 | Client + formule, dates, activité ; PostgreSQL contract |
| Plan | 8040 | BasicPlan + Plan ; PostgreSQL plan |
| Billing | 8050 | Factures et paiements simulés ; PostgreSQL billing |
| Notification | 8090 | Emails Kafka vers SMTP/Mailpit ; sans base métier |
| Config Server | 8070 | Backend native ; configurations embarquées ou montées |
| Eureka | 8888 | Découverte pour Compose ; retiré de crm-lab |
| Gateway | 8080 | Routage des API publiques |

Packages : `com.crm_microservices.<user|customer|contract|plan|billing|notification|config|discovery|gateway>`.
Module partagé local : `com.crm_microservices.common`, coordonnée Maven
`com.crm_microservices:crm-common:1.0-SNAPSHOT`.

| API | Opérations principales |
|---|---|
| `/api/auth` | POST login, login-with-email, register (ADMIN), logout ; GET validate |
| `/api/users` | GET liste/id/me/rôles ; PUT id ; DELETE id ; POST id/restore |
| `/api/customers` | GET/POST collection ; GET/PUT/DELETE id ; GET id/bills et id/contracts |
| `/api/basic-plans`, `/api/plans` | CRUD ; recherche de formules par nom/durée |
| `/api/contracts` | POST ; GET/PUT/DELETE id ; GET id/detailed et customer/customerId |
| `/api/billings` | POST customerId/contractId ; GET liste/id/customer ; PUT/DELETE id |
| `/api/payments` | POST billId ; GET liste/id/paymentByBill/status/method |

Appels synchrones : Compose utilise Eureka ; Kubernetes utilise les Services.
La variante Dapr fait passer Billing→Contract par Service Invocation. Les API métier sont conservées.
Événements via StreamBridge/Kafka ; email sur `emailNotification-out-0`, groupe
`notification-email-v1`, DLQ `notification-email-v1-dlq`. Les événements statistiques
restent produits mais sans consommateur actif. SMTP peut être livré plusieurs fois
en cas de reprise. Pas d'outbox transactionnelle ; la variante Dapr déduplique les
CloudEvents de Notification dans Redis pendant 7 jours, sans garantie exactly-once SMTP.

Infrastructure : Docker Compose, cinq volumes PostgreSQL, Redis, broker Kafka unique,
Mailpit local. Prometheus/Grafana sont conservés en profil monitoring, avec un override
d'exposition des métriques. Kubernetes conserve les templates de stockage et monitoring.

Dapr validé dans crm-lab : Service Invocation Billing→Contract et Pub/Sub
Billing→Notification sur Kafka, topic crm-email. JWT conserve les autorisations métier.

Limites : paiement simulé, un nœud, stockage local, Kafka sans TLS et absence d’outbox.
Supervision Java/Dapr validée ; couverture métrique métier à compléter.
