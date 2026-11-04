# Integrare cu Wazuh SIEM (etapa 3, punctul 13 din plan)

Aplicația scrie fiecare eveniment de securitate ca o linie JSON în `data/security.log`
(și pe stdout, deci și în `kubectl logs`):

```json
{"ts":"2026-11-04T10:12:01.3+02:00","app":"cloudestorage","event":"LOGIN_FAILURE","userId":null,"ip":"100.101.2.3","detail":"username=demo"}
```

Evenimente: `REGISTER`, `LOGIN_SUCCESS`, `LOGIN_FAILURE`, `LOGIN_LOCKED`, `2FA_FAILURE`, `2FA_ENABLED`,
`2FA_DISABLED`, `NEW_DEVICE_LOGIN`, `LOGOUT`, `LOGOUT_ALL`, `SESSION_REVOKED`, `PASSWORD_CHANGED`,
`PASSWORD_CHANGE_FAILED`, `FILE_UPLOAD`, `FILE_DOWNLOAD`, `FILE_NEW_VERSION`, `FILE_TRASHED`,
`FILE_DELETED_PERMANENTLY`, `SHARE_CREATED`, `SHARE_REVOKED`, `LINK_CREATED`, `LINK_REVOKED`,
`LINK_ACCESS`, `LINK_PASSWORD_FAILED`, `LINK_LOCKED`, `CSRF_BLOCKED`.

## 1. Agentul Wazuh citește log-ul

Pe nodul unde rulează pod-ul, volumul `local-path` e un director pe disc
(`sudo k3s kubectl get pv` → `spec.hostPath`/`local.path`, de obicei `/var/lib/rancher/k3s/storage/pvc-.../`).
În `/var/ossec/etc/ossec.conf` al agentului:

```xml
<localfile>
  <log_format>json</log_format>
  <location>/var/lib/rancher/k3s/storage/pvc-*_cloudestorage_cloudestorage-data/security.log</location>
</localfile>
```

`sudo systemctl restart wazuh-agent`

## 2. Reguli (pe managerul Wazuh — Sony VAIO), `/var/ossec/etc/rules/local_rules.xml`

```xml
<group name="cloudestorage,">
  <rule id="100500" level="3">
    <decoded_as>json</decoded_as>
    <field name="app">cloudestorage</field>
    <description>CloudEStorage: $(event)</description>
  </rule>
  <rule id="100501" level="5">
    <if_sid>100500</if_sid>
    <field name="event">LOGIN_FAILURE|2FA_FAILURE|LINK_PASSWORD_FAILED</field>
    <description>CloudEStorage: autentificare eșuată ($(event)) de la $(ip)</description>
    <group>authentication_failed,</group>
  </rule>
  <rule id="100502" level="10" frequency="8" timeframe="120">
    <if_matched_sid>100501</if_matched_sid>
    <same_field>ip</same_field>
    <description>CloudEStorage: posibil brute-force de la $(ip)</description>
    <group>authentication_failures,</group>
  </rule>
  <rule id="100503" level="8">
    <if_sid>100500</if_sid>
    <field name="event">LOGIN_LOCKED|LINK_LOCKED|CSRF_BLOCKED</field>
    <description>CloudEStorage: $(event) de la $(ip)</description>
  </rule>
  <rule id="100504" level="7">
    <if_sid>100500</if_sid>
    <field name="event">NEW_DEVICE_LOGIN|2FA_DISABLED|PASSWORD_CHANGED</field>
    <description>CloudEStorage: schimbare sensibilă de cont ($(event)), user $(userId)</description>
  </rule>
</group>
```

`sudo systemctl restart wazuh-manager`, apoi testează cu `/var/ossec/bin/wazuh-logtest` lipind o linie din log.

## 3. Demonstrație

Rulează `./scripts/smoke-test.sh` (generează eșecuri de login și un blocaj) și urmărește alertele
în dashboard-ul Wazuh → Threat Hunting, filtru `rule.groups: cloudestorage`.
