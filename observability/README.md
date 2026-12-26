# Observabilité

| Répertoire | Utilisation |
|---|---|
| `prometheus/prometheus.yml` | Collecte des services pour Docker Compose |
| `grafana/provisioning/datasources/` | Connexion Grafana vers Prometheus |
| `grafana/provisioning/dashboards/` | Fournisseur et dashboards conservés |

Les chemins de montage Compose pointent vers ce répertoire. Les chemins à
l’intérieur des conteneurs restent `/etc/prometheus` et `/etc/grafana/provisioning`.

Pour Kubernetes, `scripts/kubernetes/prepare_operations_lab.py` génère une
configuration Prometheus avec découverte des pods et réutilise le dashboard CRM
pour les ConfigMaps Grafana. Les ressources générées sont dans `.local/k8s-lab/`.
La configuration Kubernetes ne dépend pas d’un montage direct de ce répertoire.

Accès et résultats : [laboratoire Kubernetes](../docs/KUBERNETES_LAB.md).
