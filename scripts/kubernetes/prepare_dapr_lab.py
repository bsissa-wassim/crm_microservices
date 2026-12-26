"""Generate Dapr resources and a separate overlay; leaves baseline manifests unchanged."""
from pathlib import Path
import argparse,copy,secrets,yaml
parser=argparse.ArgumentParser(description=__doc__)
parser.add_argument('--billing-image',default='crm_microservices/billing-service:dapr-v2')
args=parser.parse_args()
ROOT=Path(__file__).resolve().parents[2]
OUT=ROOT/'.local/k8s-lab'
TRACKED=ROOT/'k8s/lab/dapr'
TRACKED.mkdir(parents=True,exist_ok=True)
def resource(kind,name,spec,api='dapr.io/v1alpha1',**extra):
    return {'apiVersion':api,'kind':kind,'metadata':{'name':name,'namespace':'crm-lab'},'spec':spec,**extra}
config=resource('Configuration','crm-lab-dapr',{'mtls':{'enabled':True,'controlPlaneTrustDomain':'cluster.local','sentryAddress':'dapr-sentry.dapr-system.svc.cluster.local:443'},'tracing':{'samplingRate':'1'},
    'accessControl':{'defaultAction':'deny','trustDomain':'public','policies':[{'appId':'billingservice','namespace':'crm-lab','trustDomain':'public','defaultAction':'deny','operations':[{'name':'/api/contracts/**','httpVerb':['GET'],'action':'allow'}]}]}})
pubsub=resource('Component','crm-pubsub',{'type':'pubsub.kafka','version':'v1','metadata':[
    {'name':'brokers','value':'kafka:9092'},{'name':'authType','value':'none'},{'name':'disableTls','value':'true'},
    {'name':'consumerGroup','value':'crm-lab-notification'},{'name':'initialOffset','value':'oldest'},
    {'name':'allowedTopics','value':'crm-email,crm-email-dlq'},
    {'name':'publishingScopes','value':'billingservice=crm-email;notificationservice=crm-email-dlq'},
    {'name':'subscriptionScopes','value':'billingservice=;notificationservice=crm-email'}]},scopes=['billingservice','notificationservice'])
subscription=resource('Subscription','crm-email',{'pubsubname':'crm-pubsub','topic':'crm-email',
    'routes':{'default':'/internal/events/email'},'deadLetterTopic':'crm-email-dlq'},api='dapr.io/v2alpha1',scopes=['notificationservice'])
resiliency=resource('Resiliency','crm-lab-resiliency',{'policies':{'timeouts':{'contractTimeout':'3s'},
    'retries':{'transientRetry':{'policy':'constant','duration':'500ms','maxRetries':2},'subscriberRetry':{'policy':'constant','duration':'1s','maxRetries':3}},
    'circuitBreakers':{'contractBreaker':{'maxRequests':1,'interval':'30s','timeout':'5s','trip':'consecutiveFailures >= 3'}}},
    'targets':{'apps':{'contractservice':{'timeout':'contractTimeout','retry':'transientRetry','circuitBreaker':'contractBreaker'}},
               'components':{'crm-pubsub':{'inbound':{'retry':'subscriberRetry'}}}}},scopes=['billingservice','notificationservice'])
for filename,docs in [('00-configuration.yaml',[config,resiliency]),('01-pubsub.yaml',[pubsub,subscription])]:
    (TRACKED/filename).write_text(yaml.safe_dump_all(docs,sort_keys=False),encoding='utf-8')
secret_path=OUT/'dapr-app-token.yaml'
if not secret_path.exists():
    secret={'apiVersion':'v1','kind':'Secret','metadata':{'name':'notification-app-token','namespace':'crm-lab'},'type':'Opaque','stringData':{'token':secrets.token_urlsafe(32)}}
    secret_path.write_text(yaml.safe_dump(secret,sort_keys=False),encoding='utf-8')
baseline=list(yaml.safe_load_all((OUT/'03-applications.yaml').read_text()))
overlay=[]
for resource_doc in baseline:
    if resource_doc.get('kind')!='Deployment':continue
    name=resource_doc['metadata']['name']
    if name not in ['billing-service','contract-service','notification-service']:continue
    doc=copy.deepcopy(resource_doc)
    appid=name.replace('-','')
    template=doc['spec']['template']
    template['metadata']['annotations']={'dapr.io/enabled':'true','dapr.io/app-id':appid,
        'dapr.io/app-port':str({'billing-service':8050,'contract-service':8030,'notification-service':8090}[name]),
        'dapr.io/config':'crm-lab-dapr','dapr.io/sidecar-cpu-request':'50m','dapr.io/sidecar-memory-request':'64Mi',
        'dapr.io/sidecar-memory-limit':'256Mi','dapr.io/sidecar-listen-addresses':'127.0.0.1'}
    app=template['spec']['containers'][0]
    # Immutable variant tag ensures Kubernetes actually starts the new image instead of cached :local.
    if name=='billing-service':app['image']=args.billing_image
    elif name=='notification-service':app['image']='crm_microservices/notification-service:dapr-v1'
    settings={'CRM_EVENTS_TRANSPORT':'dapr'}
    if name=='billing-service':
        settings['SPRING_CLOUD_OPENFEIGN_CLIENT_CONFIG_CONTRACTSERVICE_URL']='http://127.0.0.1:3500/v1.0/invoke/contractservice/method'
        settings['SPRING_CLOUD_OPENFEIGN_CLIENT_CONFIG_CONTRACTSERVICE_READTIMEOUT']='15000'
    if name=='notification-service':
        settings['SPRING_CLOUD_FUNCTION_DEFINITION']=''
        template['metadata']['annotations']['dapr.io/app-token-secret']='notification-app-token'
        app['env'].append({'name':'APP_API_TOKEN','valueFrom':{'secretKeyRef':{'name':'notification-app-token','key':'token'}}})
    app['env'] = [entry for entry in app['env'] if entry['name'] not in settings]
    app['env'] += [{'name':k,'value':v} for k,v in settings.items()]
    overlay.append(doc)
(OUT/'05-dapr-applications.yaml').write_text(yaml.safe_dump_all(overlay,sort_keys=False),encoding='utf-8')
print('Dapr components/policies tracked under k8s/lab/dapr; token and generated application overlay remain local. Nothing deployed.')
