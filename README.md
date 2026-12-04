# Анализ тональности текста в Minikube

Я собрал учебный REST API на Java 21 и Spring Boot. Модель обучается при запуске на 32 фразах из `training.tsv`. Приложение возвращает `positive`, `negative` или `neutral` и имя пода. Для пустого текста или текста длиннее 4096 символов я настроил HTTP 400.

## Как я запустил проект

Я использовал macOS, работающий Docker в OrbStack, Minikube, Helm, curl и Python 3. На Mac инструменты можно установить через `brew install minikube helm`. Для другой платформы есть [инструкция Minikube](https://minikube.sigs.k8s.io/docs/start/).

В папке проекта я выполнил:

```bash
mkdir -p .local
export MINIKUBE_HOME="$PWD/.local" KUBECONFIG="$PWD/.local/kubeconfig"
minikube start -p sentiment-final --driver=docker --cpus=2 --memory=2200mb --nodes=2 --kubernetes-version=v1.34.0
minikube addons enable metrics-server -p sentiment-final
minikube addons enable traefik -p sentiment-final
k() { minikube kubectl -p sentiment-final -- "$@"; }

docker build -t sentiment-api:1.0.0 .
minikube image load -p sentiment-final sentiment-api:1.0.0
k create namespace sentiment --dry-run=client -o yaml | k apply -f -
k -n sentiment apply -f k8s/application.yaml
k -n sentiment rollout status deployment/sentiment-api
```

Я измерил распакованные слои OCI-образа. В моём запуске они заняли 99 047 424 байта.

```bash
docker image save sentiment-api:1.0.0 -o .local/sentiment-image.tar
python3 image-size.py .local/sentiment-image.tar
```

## Как я проверил маршрут и HPA

В новом терминале я из папки проекта пробросил порт Traefik:

```bash
export MINIKUBE_HOME="$PWD/.local" KUBECONFIG="$PWD/.local/kubeconfig"
minikube kubectl -p sentiment-final -- -n kube-system port-forward svc/traefik 38088:80
```

Для доступа напрямую через LoadBalancer я отдельно запустил `minikube tunnel -p sentiment-final` с теми же переменными окружения. Minikube назначил Service адрес 127.0.0.1. Через Ingress я запустил проверки:

```bash
curl 'http://127.0.0.1:38088/api/sentiment?text=hello'
python3 check.py smoke
python3 check.py load
```

Во время нагрузки я наблюдал за HPA командой `k -n sentiment get hpa -w`. HPA берёт загрузку CPU из metrics-server и держит от трёх до шести реплик.

## Как я подключил мониторинг

```bash
k create namespace monitoring --dry-run=client -o yaml | k apply -f -
umask 077
openssl rand -hex 18 | tr -d '\n' > .local/grafana-password
k -n monitoring create secret generic sentiment-grafana-admin --from-literal=admin-user=admin --from-file=admin-password=.local/grafana-password --dry-run=client -o yaml | k apply -f -
k -n monitoring create configmap sentiment-dashboard --from-file=sentiment.json=k8s/dashboard.json --dry-run=client -o yaml | k apply -f -
k -n monitoring label configmap sentiment-dashboard grafana_dashboard=1 --overwrite
helm repo add prometheus-community https://prometheus-community.github.io/helm-charts --force-update
helm upgrade --install prometheus prometheus-community/kube-prometheus-stack --version 94.4.2 -n monitoring -f k8s/monitoring-values.yaml --wait --timeout 9m
k -n sentiment apply -f k8s/servicemonitor.yaml
k -n monitoring port-forward svc/prometheus-grafana 34000:80
```

Я открыл [дашборд на localhost](http://127.0.0.1:34000/d/sentiment-final/sentiment-api-minikube) и вошёл под именем `admin`. Пароль находится в локальном файле `.local/grafana-password`. Дашборд показывает частоту запросов, задержку p95, CPU Java и число подов, которые видит Prometheus.

Для проверки целей Prometheus я в отдельном терминале пробросил `svc/prometheus-kube-prometheus-prometheus` на `39091:9090` в пространстве имён `monitoring` и открыл `http://127.0.0.1:39091/targets`.
