# MTTF, MTBF et MTTR — expérience CRM

Campagne `20261226103354`, service **Contract**, configuration **Kubernetes/Dapr**.
Nature : **pannes injectées**, 3 sessions ; aucune panne naturelle simulée dans les chiffres.
Opération : lecture authentifiée des détails d’un contrat via le sidecar Dapr Billing.
Aucune écriture métier ni reconstruction d’image. État initial : une réplique,
rétablie à la fin. Les autres services et les sauvegardes ne sont pas modifiés.

## Méthode

1. Vérifier le contrat avec trois lectures réussies.
2. Observer une période de fonctionnement, puis passer Contract à zéro réplique.
3. Détecter la première lecture échouée ; attendre 3 s avant de demander la reprise.
4. Revenir à une réplique et confirmer trois lectures correctes consécutives.
5. Répéter sur la même configuration ; conserver les horodatages et réponses.

Sondage toutes les 1 s, plus le temps de requête ; timeout
4 s. 161 sondes, warmup compris.
Un succès exige HTTP 200 et le bon identifiant de contrat. Un code HTTP 500
provenant de Service Invocation pendant l’arrêt est une erreur attendue du test.

Fenêtre analysée : `2026-12-26T10:34:02.292243+00:00` → `2026-12-26T10:37:03.562532+00:00`.
La première erreur est datée à la fin de la réponse échouée ; la reprise à la fin
de la troisième réponse correcte. Le temps de détection et le drainage sont donc
visibles dans les premières pannes, et les durées sont des estimations observées.

## Mesures réelles

| Session | Avant première erreur, s | Rétablissement, s | Première erreur HTTP | Succès de confirmation |
|---|---:|---:|---:|---:|
| 1 | 22,53 | 41,01 | 500 | 3 |
| 2 | 22,41 | 35,45 | 500 | 3 |
| 3 | 22,32 | 37,54 | 500 | 3 |

| Total | Secondes |
|---|---:|
| Observation continue | 181,27 |
| Indisponibilité détectée cumulée | 114,00 |
| Fonctionnement estimé : observation − indisponibilité | 67,27 |

## Calculs

| Indicateur de laboratoire | Calcul | Résultat |
|---|---|---:|
| MTTF adapté aux sessions | Somme des temps avant première panne / 3 sessions | **22,42 s** |
| MTBF expérimental | 67,27 s de fonctionnement / 3 pannes | **22,42 s** |
| MTTR expérimental | 114,00 s de rétablissement / 3 reprises | **38,00 s** |

**Distinction importante :** le MTTF classique décrit une durée de vie avant
première défaillance, généralement sur des éléments non réparables. Ici, Contract
est réparable : le chiffre MTTF est uniquement une adaptation pédagogique fondée
sur la moyenne des premières erreurs de sessions réinitialisées après reprise.
Ce n’est ni l’âge moyen des pods à leur destruction ni un MTTF de production.
Les sessions successives ne constituent pas une cohorte indépendante d’éléments.

Le MTBF inclut le fonctionnement entre les sessions, contrairement à la moyenne
des premières pannes calculée depuis chaque début de session. Leur proximité dans
ce test résulte du protocole : une seule panne est injectée par session.

## Limites pour la soutenance

Les instants de panne ont été choisis par le script : MTTF/MTBF dépendent donc du
scénario imposé. Allonger artificiellement l’attente ferait monter ces chiffres
sans améliorer le logiciel. Le MTTR comprend l’attente de 3 s, le redémarrage et la
confirmation de reprise. Aucun indicateur n’est présenté comme représentatif de
la production ; ces estimations sont `null` dans le JSON.

Pour obtenir une estimation de fiabilité réelle, observer une configuration stable
sur une période longue, distinguer incidents réels et maintenances, et enregistrer
les observations arrêtées avant panne. Pour un MTTF de durée de vie, définir une
cohorte comparable et traiter les éléments encore fonctionnels comme censurés.

## Preuves et reproduction

- [Sessions horodatées](fiabilite/sessions.csv) : données réelles des 3 cycles.
- [Résultats structurés](fiabilite/resultats.json) : sommes, unités, métriques et limites.
- `docs/incidents.csv` : entrées `fiabilite-dapr-20261226103354-*`.
- `.local/reliability/20261226103354/samples.csv` : détail des sondes, sans JWT.

```powershell
powershell -ExecutionPolicy Bypass -File scripts/reliability/Measure-CrmReliability.ps1
python scripts/reliability/analyse_fiabilite.py
```

Le premier script provoque temporairement l’indisponibilité de Contract et restaure
le nombre initial de répliques dans `finally`. Le second ne modifie aucun service.
Seules les campagnes terminées sont analysées. Les deux pannes historiques ne sont
pas mélangées à cette campagne, car configuration et protocole diffèrent.

Définitions : [IBM — MTBF et MTTR](https://www.ibm.com/think/topics/mttr-vs-mtbf),
[IBM — MTTF](https://www.ibm.com/think/topics/mttf).
