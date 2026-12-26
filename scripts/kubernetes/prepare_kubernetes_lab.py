"""Generate an isolated Kubernetes baseline using Services instead of Eureka. No cluster mutation."""
from pathlib import Path
import json, yaml

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / '.local' / 'k8s-lab'
NAMESPACE = 'crm-lab'
POSTGRES = 'postgres@sha256:a3b48114862b375a73475637947e96ac529f8833eb805f85e9b3c7257e5f03e8'

def obj(kind, name, spec=None, api='v1', **extra):
    result = {'apiVersion': api, 'kind': kind, 'metadata': {'name': name, 'namespace': NAMESPACE}, **extra}
    if spec is not None:
        result['spec'] = spec
    return result

def service(name, port, target=None):
    return obj('Service', name, {'selector': {'app': name}, 'ports': [{'port': port, 'targetPort': target or port}]})

def pvc(name, size):
    return obj('PersistentVolumeClaim', name, {'accessModes': ['ReadWriteOnce'], 'resources': {'requests': {'storage': size}}})

def deploy(name, image, port, env=None, mounts=None, volumes=None, java=False, args=None, fs_group=None):
    c = {'name': name, 'image': image, 'imagePullPolicy': 'IfNotPresent', 'ports': [{'containerPort': port}],
         'resources': {'requests': {'cpu': '100m', 'memory': '128Mi'}, 'limits': {'cpu': '1000m', 'memory': '512Mi'}}}
    if env:
        c['env'] = [{'name': k, 'value': str(v)} for k, v in env.items()]
    if args: c['args'] = args
    if mounts: c['volumeMounts'] = mounts
    if java:
        c['envFrom'] = [{'secretRef': {'name': 'crm-lab-secrets'}}]
        probe = {'httpGet': {'path': '/actuator/health', 'port': port}, 'timeoutSeconds': 5, 'periodSeconds': 5}
        c['startupProbe'] = {**probe, 'failureThreshold': 60}
        c['readinessProbe'] = {**probe, 'httpGet': {'path': '/actuator/health/readiness', 'port': port}, 'failureThreshold': 1}
        c['lifecycle'] = {'preStop': {'exec': {'command': ['/bin/sh', '-c', 'sleep 10']}}}
        c['env'] += [{'name': 'SERVER_SHUTDOWN', 'value': 'graceful'}, {'name': 'SPRING_LIFECYCLE_TIMEOUT_PER_SHUTDOWN_PHASE', 'value': '20s'}, {'name': 'MANAGEMENT_ENDPOINT_HEALTH_PROBES_ENABLED', 'value': 'true'}]
        # Startup + readiness first. Do not restart a healthy JVM solely because a dependency is down.
    pod = {'enableServiceLinks': False, 'containers': [c]}
    if java: pod['terminationGracePeriodSeconds'] = 40
    if volumes: pod['volumes'] = volumes
    if fs_group is not None: pod['securityContext'] = {'fsGroup': fs_group}
    return obj('Deployment', name, {'replicas': 1, 'strategy': {'type': 'Recreate'} if not java else {'type': 'RollingUpdate', 'rollingUpdate': {'maxUnavailable': 0, 'maxSurge': 1}},
               'selector': {'matchLabels': {'app': name}}, 'template': {'metadata': {'labels': {'app': name}}, 'spec': pod}}, api='apps/v1')

def write(name, docs):
    (OUT / name).write_text(yaml.safe_dump_all(docs, sort_keys=False, allow_unicode=True), encoding='utf-8')

OUT.mkdir(parents=True, exist_ok=True)
values = {}
for line in (ROOT / '.env.v1').read_text(encoding='utf-8-sig').splitlines():
    if line.strip() and not line.lstrip().startswith('#') and '=' in line:
        key, value = line.split('=', 1)
        values[key.strip()] = value.strip()
required = ['JWT_SECRET', 'ENCRYPTION_KEY', 'ENCRYPTION_IV', 'CRM_BOOTSTRAP_ADMIN_USERNAME', 'CRM_BOOTSTRAP_ADMIN_EMAIL', 'CRM_BOOTSTRAP_ADMIN_PASSWORD']
if any(not values.get(key) for key in required):
    raise SystemExit('Missing local credentials; complete .env.v1 without changing existing encryption keys.')
secret_values = {key: values[key] for key in required}
secret_values.update({'CRM_BOOTSTRAP_ADMIN_ENABLED': 'true', 'POSTGRES_PASSWORD': values.get('DB_PASSWORD') or 'postgres', 'DB_PASSWORD': values.get('DB_PASSWORD') or 'postgres'})
write('00-namespace.yaml', [{'apiVersion': 'v1', 'kind': 'Namespace', 'metadata': {'name': NAMESPACE}}])
write('01-secrets.yaml', [obj('Secret', 'crm-lab-secrets', type='Opaque', stringData=secret_values)])

infra = []
for suffix in ['user', 'customer', 'plan', 'contract', 'billing']:
    name = 'postgres-' + suffix
    volume = name + '-data'
    infra += [pvc(volume, '2Gi'), service(name, 5432)]
    d = deploy(name, POSTGRES, 5432, {'POSTGRES_USER': 'postgres', 'POSTGRES_DB': suffix},
               [{'name': 'data', 'mountPath': '/var/lib/postgresql'}], [{'name': 'data', 'persistentVolumeClaim': {'claimName': volume}}])
    c = d['spec']['template']['spec']['containers'][0]
    c['env'].append({'name': 'POSTGRES_PASSWORD', 'valueFrom': {'secretKeyRef': {'name': 'crm-lab-secrets', 'key': 'POSTGRES_PASSWORD'}}})
    c['readinessProbe'] = {'exec': {'command': ['pg_isready', '-U', 'postgres', '-d', suffix]}, 'periodSeconds': 5}
    c['resources']['limits']['memory'] = '256Mi'
    infra.append(d)
infra += [pvc('redis-data', '1Gi'), service('redis', 6379), deploy('redis', 'redis:alpine', 6379,
    mounts=[{'name': 'data', 'mountPath': '/data'}], volumes=[{'name': 'data', 'persistentVolumeClaim': {'claimName': 'redis-data'}}], args=['redis-server', '--appendonly', 'yes'])]
kafka_env = {'KAFKA_NODE_ID': '1', 'KAFKA_PROCESS_ROLES': 'broker,controller', 'CLUSTER_ID': 'dF9nRklhS0dQWmV1X3hXNA',
    'KAFKA_LISTENERS': 'PLAINTEXT://:9092,CONTROLLER://:9093', 'KAFKA_ADVERTISED_LISTENERS': 'PLAINTEXT://kafka:9092',
    'KAFKA_LISTENER_SECURITY_PROTOCOL_MAP': 'PLAINTEXT:PLAINTEXT,CONTROLLER:PLAINTEXT', 'KAFKA_CONTROLLER_LISTENER_NAMES': 'CONTROLLER',
    'KAFKA_CONTROLLER_QUORUM_VOTERS': '1@127.0.0.1:9093', 'KAFKA_INTER_BROKER_LISTENER_NAME': 'PLAINTEXT',
    'KAFKA_OFFSETS_TOPIC_REPLICATION_FACTOR': '1', 'KAFKA_TRANSACTION_STATE_LOG_REPLICATION_FACTOR': '1',
    'KAFKA_TRANSACTION_STATE_LOG_MIN_ISR': '1', 'KAFKA_AUTO_CREATE_TOPICS_ENABLE': 'true',
    'KAFKA_LOG_DIRS': '/var/lib/kafka/data', 'KAFKA_HEAP_OPTS': '-Xms256m -Xmx512m'}
kafka = deploy('kafka', 'apache/kafka:3.9.1', 9092, kafka_env,
    [{'name': 'data', 'mountPath': '/var/lib/kafka/data'}], [{'name': 'data', 'persistentVolumeClaim': {'claimName': 'kafka-data'}}], fs_group=1000)
kafka['spec']['template']['spec']['containers'][0]['resources']['limits']['memory'] = '1Gi'
kafka['spec']['template']['spec']['containers'][0]['readinessProbe'] = {'tcpSocket': {'port': 9092}, 'periodSeconds': 5, 'timeoutSeconds': 2, 'initialDelaySeconds': 10}
infra += [pvc('kafka-data', '2Gi'), service('kafka', 9092), kafka, service('mailpit', 8025), deploy('mailpit', 'axllent/mailpit:v1.27.4', 8025)]
infra[-2]['spec']['ports'][0]['name'] = 'web'
infra[-2]['spec']['ports'].append({'name': 'smtp', 'port': 1025, 'targetPort': 1025})
write('02-infrastructure.yaml', infra)

config = {p.name: p.read_text(encoding='utf-8') for p in (ROOT / 'config-server/src/main/resources/configurations').glob('*.yml')}
common = {'SPRING_PROFILES_ACTIVE': 'dev,kubernetes', 'SPRING_CLOUD_CONFIG_PROFILE': 'dev,kubernetes', 'CONFIGURL': 'http://config-server:8070',
    'SPRING_CONFIG_IMPORT': 'configserver:http://config-server:8070', 'EUREKA_CLIENT_ENABLED': 'false', 'SPRING_CLOUD_DISCOVERY_ENABLED': 'false', 'SPRING_CLOUD_SERVICE_REGISTRY_AUTO_REGISTRATION_ENABLED': 'false',
    'MANAGEMENT_ENDPOINTS_WEB_EXPOSURE_INCLUDE': 'health,info,prometheus', 'JAVA_TOOL_OPTIONS': '-Xms64m -Xmx256m'}
applications = [obj('ConfigMap', 'crm-native-config', data=config)]
ports = {'config-server': 8070, 'gateway-server': 8080, 'user-service': 8010, 'customer-service': 8020,
         'plan-service': 8040, 'contract-service': 8030, 'billing-service': 8050, 'notification-service': 8090}
for name, port in ports.items():
    env = dict(common)
    env['SERVER_PORT'] = str(port)
    for suffix in ['user', 'customer', 'plan', 'contract', 'billing']:
        env[suffix.upper() + '_DB_URL'] = f'jdbc:postgresql://postgres-{suffix}:5432/{suffix}'
    if name == 'config-server':
        env = {'SPRING_PROFILES_ACTIVE': 'native', 'CONFIG_SEARCH_LOCATIONS': 'file:/config/', 'SERVER_PORT': str(port),
               'MANAGEMENT_ENDPOINTS_WEB_EXPOSURE_INCLUDE': 'health,info,prometheus', 'JAVA_TOOL_OPTIONS': '-Xms64m -Xmx256m'}
    kwargs = {'mounts': [{'name': 'config', 'mountPath': '/config'}], 'volumes': [{'name': 'config', 'configMap': {'name': 'crm-native-config'}}]} if name == 'config-server' else {}
    applications += [service(name, port), deploy(name, 'crm_microservices/' + name + ':local', port, env, java=True, **kwargs)]
write('03-applications.yaml', applications)
migration = OUT / 'migration'
migration.mkdir(exist_ok=True)
for doc in applications:
    if doc['kind'] in ['Deployment', 'ConfigMap']:
        (migration / (doc['metadata']['name'] + '.yaml')).write_text(yaml.safe_dump(doc, sort_keys=False), encoding='utf-8')

prom = {'global': {'scrape_interval': '10s'}, 'scrape_configs': [{'job_name': name, 'metrics_path': '/actuator/prometheus', 'static_configs': [{'targets': [f'{name}:{port}']}]} for name,port in ports.items()]}
monitor = [obj('ConfigMap','crm-prometheus',data={'prometheus.yml':yaml.safe_dump(prom,sort_keys=False)})]
monitor += [service('prometheus',9090),deploy('prometheus','prom/prometheus:latest',9090,
    mounts=[{'name':'config','mountPath':'/etc/prometheus'}],volumes=[{'name':'config','configMap':{'name':'crm-prometheus'}}])]
write('04-monitoring.yaml',monitor)
summary={'namespace':NAMESPACE,'applications':ports,'manifest_directory':str(OUT),'dapr_integrated':False,
         'notes':['Isolated PVCs; no existing Compose data is used.','Kubernetes profile disables Eureka; Gateway and non-Dapr Feign clients use stable Service URLs.','Credentials only in ignored generated manifests.','Non-Dapr baseline; use the Dapr and operations generators for the full lab.']}
(OUT/'summary.json').write_text(json.dumps(summary,indent=2),encoding='utf-8')
print('Generated isolated baseline in .local/k8s-lab. Secret values not printed. Nothing deployed.')
