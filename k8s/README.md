# Kubernetes — laboratoire CRM

Guide pas à pas : [déploiement et commandes Kubernetes](../docs/DEPLOIEMENT_KUBERNETES.md).

Environnement utilisé : contexte `docker-desktop`, namespace `crm-lab`.
Le CRM fonctionne avec les Services Kubernetes ; Eureka reste réservé à Compose.

| Emplacement | Contenu |
|---|---|
| `lab/dapr/00-configuration.yaml` | Configuration mTLS, ACL et résilience |
| `lab/dapr/01-pubsub.yaml` | Composant Kafka et abonnement email |
| `../scripts/kubernetes/` | Générateurs, application et expériences |
| `../.local/k8s-lab/` | Manifests générés, Secrets et preuves locales ignorés |

Les anciens templates AWS/Eureka et les variantes de stockage non utilisées ont
été retirés. Les ressources actives de supervision sont conservées dans les
générateurs et les sources [observability](../observability/README.md).

## Génération

Depuis la racine, avec Python et PyYAML :

```powershell
python scripts/kubernetes/prepare_kubernetes_lab.py
python scripts/kubernetes/prepare_dapr_lab.py
python scripts/kubernetes/prepare_operations_lab.py
```

Ces commandes génèrent les fichiers sans déployer de ressources. Les Secrets sont
issus de `.env.v1` et restent locaux. Les images doivent être accessibles au cluster.
L’application du socle sans Dapr et de la variante Dapr sont distinctes.
Ne pas appliquer globalement `.local/k8s-lab/`, qui contient aussi des expériences
et des sauvegardes d’états précédents.

Scripts : [préparation et déploiement](../scripts/README.md).
Résultats et accès : [laboratoire](../docs/KUBERNETES_LAB.md).
