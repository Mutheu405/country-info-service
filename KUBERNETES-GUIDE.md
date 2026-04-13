# Kubernetes Deployment & Troubleshooting Guide
## Country Info Service

---

## Prerequisites
| Tool       | Version  |
|------------|----------|
| Docker     | 20+      |
| kubectl    | 1.28+    |
| Kubernetes | 1.28+    |
| Java       | 17       |

---

## 1. Build and Push the Docker Image

```bash
# Build the JAR
./gradlew bootJar -x test

# Build the Docker image
docker build -t country-app:latest .

# (Optional) Push to a registry
docker tag country-app:latest <your-registry>/country-app:latest
docker push <your-registry>/country-app:latest
```

---

## 2. Deploy to Kubernetes

Apply all manifests in order:

```bash
# 1. ConfigMap and Secrets
kubectl apply -f k8s/configmap.yaml
kubectl apply -f k8s/secret.yaml

# 2. Deployments (app + MySQL)
kubectl apply -f k8s/deployment.yaml

# 3. Services
kubectl apply -f k8s/service.yaml
```

Verify everything is running:

```bash
kubectl get pods
kubectl get services
kubectl get deployments
```

Wait for pods to be `Running`:

```bash
kubectl wait --for=condition=ready pod -l app=country-app --timeout=120s
```

---

## 3. Access the Application

```bash
# Get the external IP (LoadBalancer)
kubectl get service country-app-service

# Test with curl
curl -X POST http://<EXTERNAL-IP>/api/countries \
  -H "Content-Type: application/json" \
  -d '{"name": "Tanzania"}'

curl http://<EXTERNAL-IP>/api/countries
```

---

## 4. Scale the Application

```bash
# Scale to 3 replicas
kubectl scale deployment country-app --replicas=3

# Verify
kubectl get pods -l app=country-app
```

---

## 5. Update / Rolling Deployment

```bash
# Build and tag new image
docker build -t country-app:v2 .

# Update the deployment image
kubectl set image deployment/country-app country-app=country-app:v2

# Watch rollout
kubectl rollout status deployment/country-app

# Rollback if needed
kubectl rollout undo deployment/country-app
```

---

## 6. Troubleshooting

### 6.1 Check Pod Status

```bash
kubectl get pods
# Look for: Pending, CrashLoopBackOff, Error, OOMKilled
```

### 6.2 View Pod Logs

```bash
# Logs for a specific pod
kubectl logs <pod-name>

# Follow live logs
kubectl logs -f <pod-name>

# Logs for previous crashed container
kubectl logs <pod-name> --previous

# Logs for all app pods
kubectl logs -l app=country-app --all-containers
```

### 6.3 Describe Pod (shows events and errors)

```bash
kubectl describe pod <pod-name>
```

### 6.4 Exec into a Pod

```bash
kubectl exec -it <pod-name> -- /bin/sh

# Inside the pod — test MySQL connectivity
nc -zv mysql-service 3306

# Test the app endpoint
wget -qO- http://localhost:8080/actuator/health
```

### 6.5 Check ConfigMap and Secrets

```bash
kubectl describe configmap country-app-config
kubectl describe secret country-app-secret
```

### 6.6 Common Issues and Fixes

| Symptom | Likely Cause | Fix |
|---|---|---|
| `CrashLoopBackOff` | App fails to start | Check logs: `kubectl logs <pod>` |
| `ImagePullBackOff` | Image not found | Verify image name/registry; use `imagePullPolicy: IfNotPresent` for local |
| `Pending` pod | Not enough resources | `kubectl describe pod` → check Events |
| DB connection refused | MySQL not ready | Check mysql pod logs; add init delay |
| 404 on endpoints | Wrong service port | Verify `targetPort` matches `containerPort` |
| `OOMKilled` | Out of memory | Increase `resources.limits.memory` in deployment.yaml |

### 6.7 View Resource Usage

```bash
kubectl top pods
kubectl top nodes
```

### 6.8 Port-Forward for Local Debugging

```bash
# Forward app port locally
kubectl port-forward deployment/country-app 8080:8080

# Then test locally
curl http://localhost:8080/api/countries
```

### 6.9 Check Application Health Endpoints

```bash
curl http://<pod-ip>:8080/actuator/health
curl http://<pod-ip>:8080/actuator/health/liveness
curl http://<pod-ip>:8080/actuator/health/readiness
```

---

## 7. Cleanup

```bash
kubectl delete -f k8s/
```

