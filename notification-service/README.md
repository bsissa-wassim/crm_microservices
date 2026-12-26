# Notification Service

Port 8090. Envoi d’emails via SMTP ; Mailpit capture les messages du laboratoire.

| Mode | Entrée | Transport |
|---|---|---|
| Compose / sans Dapr | Consumer `emailNotificationFunction` | Topic `emailNotification-out-0`, groupe `notification-email-v1` |
| Variante Dapr | `POST /internal/events/email` | Pub/Sub Kafka `crm-email`, composant `crm-pubsub` |

Le consumer Spring Cloud Stream est désactivé en mode Dapr pour éviter deux voies
de consommation simultanées. Le récepteur Dapr exige le jeton applicatif du sidecar.
Redis conserve les identifiants traités pendant 7 jours pour limiter les doublons.
La fenêtre entre envoi SMTP et enregistrement Redis ne garantit pas exactly-once.

Mailpit : http://localhost:8025 sous Compose ; http://127.0.0.1:18025 via les accès
Kubernetes. Aucune route publique Notification n’est exposée par la Gateway.

Paramètres SMTP : `SMTP_HOST`, `SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD`,
`SMTP_AUTH`, `SMTP_STARTTLS`, `SMTP_FROM`. Les valeurs locales ne sont pas versionnées.
Les paiements sont simulés ; seuls les événements de succès produisent l’email associé.

Les reprises, le contrôle du jeton et la déduplication ont été vérifiés dans
[le laboratoire](../docs/KUBERNETES_LAB.md). Les limites de publication après commit
sans outbox restent documentées dans [l’architecture](../ARCHITECTURE.md).
