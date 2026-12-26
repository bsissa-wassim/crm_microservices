"""Compute experimental reliability metrics from a completed CRM measurement campaign."""
import argparse
import csv
import json
import re
import shutil
from datetime import datetime
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--campaign', type=Path, help='Path to a completed report.json; default: latest completed campaign')
args = parser.parse_args()
if args.campaign:
    report_path = args.campaign.resolve()
else:
    candidates = sorted((ROOT / '.local/reliability').glob('*/report.json'), reverse=True)
    report_path = next((p for p in candidates if json.loads(p.read_text(encoding='utf-8-sig')).get('complete')), None)
    if report_path is None:
        raise SystemExit('No completed campaign. Run Measure-CrmReliability.ps1 first.')
report = json.loads(report_path.read_text(encoding='utf-8-sig'))
if not report.get('complete'):
    raise SystemExit('Incomplete campaigns are excluded from the metrics.')
sessions = report['sessions']
if len(sessions) < 2:
    raise SystemExit('At least two sessions are required for this demonstration.')
def utc(value):
    # PowerShell timestamps have 100 ns precision; Python stores microseconds.
    normalized = re.sub(r'(\.\d{6})\d+', r'\1', value)
    dt = datetime.fromisoformat(normalized.replace('Z', '+00:00'))
    if dt.tzinfo is None:
        raise ValueError('Timezone missing from measurement')
    return dt
previous_end = None
for session in sessions:
    start, fault, failure, repair, end = (utc(session[k]) for k in ['start_utc','fault_requested_utc','first_failure_utc','repair_requested_utc','recovered_utc'])
    if not (start <= fault <= failure <= repair <= end):
        raise ValueError('Invalid timestamp order')
    if previous_end and start < previous_end:
        raise ValueError('Overlapping sessions')
    if session['recovery_confirmations'] < 3 or session['category'] != 'panne-injectee':
        raise ValueError('Incompatible campaign data')
    session['ttff_seconds'] = (failure - start).total_seconds()
    session['restoration_seconds'] = (end - failure).total_seconds()
    previous_end = end
start = utc(sessions[0]['start_utc'])
end = utc(sessions[-1]['recovered_utc'])
observed = (end - start).total_seconds()
downtime = sum(s['restoration_seconds'] for s in sessions)
uptime = observed - downtime
if uptime <= 0:
    raise ValueError('Invalid operating duration')
n = len(sessions)
metrics = {
    'mttf_session_adapted_seconds': sum(s['ttff_seconds'] for s in sessions) / n,
    'mtbf_experimental_seconds': uptime / n,
    'mttr_experimental_seconds': downtime / n,
}
result = {
    'campaign_id': report['runId'], 'service': report['service'],
    'configuration': report['configuration'], 'category': 'panne-injectee',
    'measurement': report['operation'], 'started_utc': start.isoformat(), 'ended_utc': end.isoformat(),
    'failures': n, 'observation_seconds': observed, 'detected_downtime_seconds': downtime,
    'estimated_uptime_seconds': uptime, 'sample_count': report['sampleCount'],
    'interval_seconds': report['intervalSeconds'], 'request_timeout_seconds': report['requestTimeoutSeconds'],
    'metrics': metrics, 'production_estimates': {'mttf': None, 'mtbf': None, 'mttr': None},
    'limits': [
        'Failures are deliberately injected; their timing determines the experimental MTTF/MTBF.',
        'MTTF session adaptation is mean time from healthy observation to first injected failure, not physical asset lifetime.',
        'Sessions are sequential service periods, not an independent lifetime cohort; initial pod age is excluded.',
        'Downtime is measured from first observed failed response to third consecutive correct response.',
        'Observed uptime is an estimate from periodic probes; timeouts and sampling affect boundaries.',
        'A short campaign on one node does not estimate production reliability.',
    ],
}
output = ROOT / 'docs/fiabilite'
output.mkdir(parents=True, exist_ok=True)
(output / 'resultats.json').write_text(json.dumps(result, indent=2, ensure_ascii=False) + '\n', encoding='utf-8')
shutil.copyfile(report_path.parent / 'sessions.csv', output / 'sessions.csv')
with (output / 'sessions.csv').open(encoding='utf-8-sig', newline='') as stream:
    if len(list(csv.DictReader(stream))) != n:
        raise ValueError('Sessions CSV and report disagree')
def num(value):
    return f'{value:.2f}'.replace('.', ',')
rows = '\n'.join(f"| {s['session']} | {num(s['ttff_seconds'])} | {num(s['restoration_seconds'])} | {s['first_failure_status']} | 3 |" for s in sessions)
text = f'''# MTTF, MTBF et MTTR — expérience CRM

Campagne `{report['runId']}`, service **Contract**, configuration **Kubernetes/Dapr**.
Nature : **pannes injectées**, {n} sessions ; aucune panne naturelle simulée dans les chiffres.
Opération : lecture authentifiée des détails d’un contrat via le sidecar Dapr Billing.
Aucune écriture métier ni reconstruction d’image. État initial : une réplique,
rétablie à la fin. Les autres services et les sauvegardes ne sont pas modifiés.

## Méthode

1. Vérifier le contrat avec trois lectures réussies.
2. Observer une période de fonctionnement, puis passer Contract à zéro réplique.
3. Détecter la première lecture échouée ; attendre 3 s avant de demander la reprise.
4. Revenir à une réplique et confirmer trois lectures correctes consécutives.
5. Répéter sur la même configuration ; conserver les horodatages et réponses.

Sondage toutes les {report['intervalSeconds']} s, plus le temps de requête ; timeout
{report['requestTimeoutSeconds']} s. {report['sampleCount']} sondes, warmup compris.
Un succès exige HTTP 200 et le bon identifiant de contrat. Un code HTTP 500
provenant de Service Invocation pendant l’arrêt est une erreur attendue du test.

Fenêtre analysée : `{start.isoformat()}` → `{end.isoformat()}`.
La première erreur est datée à la fin de la réponse échouée ; la reprise à la fin
de la troisième réponse correcte. Le temps de détection et le drainage sont donc
visibles dans les premières pannes, et les durées sont des estimations observées.

## Mesures réelles

| Session | Avant première erreur, s | Rétablissement, s | Première erreur HTTP | Succès de confirmation |
|---|---:|---:|---:|---:|
{rows}

| Total | Secondes |
|---|---:|
| Observation continue | {num(observed)} |
| Indisponibilité détectée cumulée | {num(downtime)} |
| Fonctionnement estimé : observation − indisponibilité | {num(uptime)} |

## Calculs

| Indicateur de laboratoire | Calcul | Résultat |
|---|---|---:|
| MTTF adapté aux sessions | Somme des temps avant première panne / {n} sessions | **{num(metrics['mttf_session_adapted_seconds'])} s** |
| MTBF expérimental | {num(uptime)} s de fonctionnement / {n} pannes | **{num(metrics['mtbf_experimental_seconds'])} s** |
| MTTR expérimental | {num(downtime)} s de rétablissement / {n} reprises | **{num(metrics['mttr_experimental_seconds'])} s** |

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

- [Sessions horodatées](fiabilite/sessions.csv) : données réelles des {n} cycles.
- [Résultats structurés](fiabilite/resultats.json) : sommes, unités, métriques et limites.
- `docs/incidents.csv` : entrées `fiabilite-dapr-{report['runId']}-*`.
- `.local/reliability/{report['runId']}/samples.csv` : détail des sondes, sans JWT.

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
'''
(ROOT / 'docs/FIABILITE.md').write_text(text, encoding='utf-8')
print(f"Campaign {report['runId']}: {n} injected failures; MTTF session adaptation {metrics['mttf_session_adapted_seconds']:.2f}s; experimental MTBF {metrics['mtbf_experimental_seconds']:.2f}s; experimental MTTR {metrics['mttr_experimental_seconds']:.2f}s.")
print('Production estimates remain unavailable. Report: docs/FIABILITE.md')
