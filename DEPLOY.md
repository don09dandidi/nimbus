# Deploy pe clusterul K3s (HP EliteBook + Sony VAIO)

## 0. Verifică local întâi

Vezi README → „Pornire locală”. Rulează `./scripts/smoke-test.sh` — trebuie să termine cu `0 FAIL`.

## 1. Build imagine Docker (pe HP EliteBook, în WSL2)

```bash
docker build -t cloudestorage:latest .
```
Build-ul rulează și testele unitare; dacă un test pică, imaginea nu se construiește.

## 2. Import în containerd-ul K3s (fără registry)

```bash
docker save cloudestorage:latest -o cloudestorage.tar
sudo k3s ctr images import cloudestorage.tar
sudo k3s ctr images list | grep cloudestorage
```

## 3. Aplică manifestele

```bash
sudo k3s kubectl apply -f k8s/
sudo k3s kubectl get pods -n cloudestorage -w
sudo k3s kubectl logs -n cloudestorage -l app=cloudestorage --follow
```

## 4. Acces prin HTTPS (recomandat): `tailscale serve`

Cookie-ul de sesiune e `Secure`, deci aplicația trebuie accesată prin HTTPS. Tailscale emite automat
un certificat valid pentru numele mașinii din tailnet:

```bash
# pe HP EliteBook (Windows PowerShell sau WSL, unde rulează tailscale)
tailscale serve --bg http://localhost:30070
tailscale serve status        # afișează https://<masina>.<tailnet>.ts.net
```

Deschide `https://<masina>.<tailnet>.ts.net` de pe orice dispozitiv din tailnet.
`TRUST_PROXY=true` (din ConfigMap) face ca IP-ul real al clientului să fie citit din `X-Forwarded-For`
setat de Tailscale — necesar pentru rate limiting și pentru jurnalul de securitate.

### Variantă doar pentru test: http direct pe NodePort

```bash
sudo k3s kubectl -n cloudestorage patch configmap cloudestorage-config \
  --type merge -p '{"data":{"COOKIE_SECURE":"false","TRUST_PROXY":"false"}}'
sudo k3s kubectl -n cloudestorage rollout restart deployment/cloudestorage
```
Apoi `http://<IP_TAILSCALE_HP>:30070`. Nu folosi această variantă în prezentare ca „producție”.

## 5. Redeploy după modificări

```bash
docker build -t cloudestorage:latest . && docker save cloudestorage:latest -o cloudestorage.tar
sudo k3s ctr images import cloudestorage.tar
sudo k3s kubectl rollout restart deployment/cloudestorage -n cloudestorage
```

## 6. Backup

Tot ce contează e în volumul `/app/data` (SQLite + `master.key` + `files/`). Copiază-le **împreună**:

```bash
POD=$(sudo k3s kubectl -n cloudestorage get pod -l app=cloudestorage -o name | head -1)
sudo k3s kubectl -n cloudestorage exec $POD -- tar czf - -C /app data > backup-$(date +%F).tgz
```
Păstrează backup-ul criptat / offline: conține cheia master.

## 7. Jurnal de securitate → Wazuh

Vezi [docs/WAZUH.md](docs/WAZUH.md).

## Nodul pe care rulează

PVC-ul `local-path` leagă pod-ul de un nod. Pentru a-l fixa pe HP EliteBook, în `03-deployment.yaml`:
```yaml
nodeSelector:
  kubernetes.io/hostname: desktop-029m8cn
```
