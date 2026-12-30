# Politique de sécurité

## Versions prises en charge

Seule la dernière version publiée (dernier tag `vX.Y.Z` et branche `main`) reçoit des correctifs de
sécurité.

## Signaler une vulnérabilité

Merci de **ne pas** ouvrir d'issue publique pour une vulnérabilité. Utilisez l'onglet
[Security Advisories](../../security/advisories/new) du dépôt GitHub pour un signalement privé :
description du problème, étapes de reproduction, version concernée et impact estimé. Une réponse est
visée sous 7 jours ouvrés ; une correction et une divulgation coordonnée suivent dès que possible.

## Périmètre

- Le code du moteur (`engine/`) et de l'application (`app/`).
- Les workflows GitHub Actions du dépôt (actions épinglées par SHA, permissions minimales).

L'APK publié dans les releases GitHub est signé avec la clé de debug Android : il est destiné aux tests
et ne doit pas être considéré comme une distribution de production. Les données du jeu (sauvegarde de
campagne) restent locales à l'appareil ; l'application ne demande aucune permission et n'effectue aucun
appel réseau.
